package com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UTFDataFormatException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.CheckedInputStream;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;
import java.util.zip.ZipException;

/**
 * A recorded game: how it started, every player command with the step it was applied after, the game's checksum at
 * regular steps, what it read from the disk and what its scripts read from the recording player's own program.
 * <p>
 * The file, big-endian as {@link java.io.DataOutputStream} writes it:
 *
 * <pre>
 * int  magic "WSRP", int format version
 * header (uncompressed, so a replay list reads it without the body): see {@link CReplayHeader}
 * int  format 12 on, the CRC-32 of the file so far
 * body: a deflate stream of records, each a type byte, a varint step (format 12 on: how much more than the step of
 * the record before it, the sign in the lowest bit; what a step's scripts read comes before the commands given ahead
 * of it) and then
 *   COMMAND    byte player, varint length, the command's bytes (CPlayerCommandCodec)
 *   CHECKSUM   int checksum of the game; format 8 on, the one made in the steps up to that step
 *              format 12 on, int CRC-32 of all the body's records so far
 *   CACHE      varint length + 1 (0: no file), the bytes the game caches were read from
 *   LOCAL      float: a value only this player's program has (the camera) as a script read it
 *   FINAL      int checksum of the whole game at that step; format 11 on, the last checksum of a game that
 *              ended after a step, written just before END (the game's end is rarely a multiple of the interval)
 *   LOCAL_INT  varint, the sign in its lowest bit: a whole number or a flag only this player's program has (a key)
 *   LOCAL_TEXT varint length + 1, UTF-8: a text only this player's program has (typed into an edit box)
 *   LOCAL_FILE varint length + 1 (0: no file), the bytes of a file of the player's a script read
 *   END        the step the game ended at; format 12 on, int CRC-32 as with CHECKSUM
 * </pre>
 *
 * A step number is the count of steps the game had made. The body is flushed at every checksum, so the replay of a
 * game that was cut off (a crash, a killed process, a power loss that left zeros at its end) still plays up to the last
 * checksum it wrote.
 */
public final class CReplay {
	public static final int MAGIC = ('W' << 24) | ('S' << 16) | ('R' << 8) | 'P';
	/** A replay of another format version is refused rather than played wrong. */
	public static final int FORMAT_VERSION = 12;
	/**
	 * The rules a recorded game is played back by. It goes up by one with every change that makes the simulation play
	 * the same commands differently; a replay of another one, or of a format before 9 that does not tell it, desyncs
	 * and is never played.
	 */
	public static final int SIMULATION_VERSION = 7;
	/**
	 * Format 4 has no keyboard and mouse mask in its header, formats before 6 no authorship line, formats before 7 no campaign game mark (the map's folder tells), and the checksums of formats before 8 are made
	 * all at once at their step, not spread over the steps before it; formats before 9 do not tell their simulation
	 * version, formats before 10 the game's start time (their scripts' dates started from the same one every time), formats
	 * before 11 the final checksum, formats before 12 only the camera of what is the recording player's own, and nothing
	 * that tells a changed file.
	 * The rest is the same, so they are still read.
	 */
	static final int OLDEST_FORMAT_VERSION = 4;
	/** From this format on every local read of the scripts is in the replay, and the file checks itself. */
	private static final int CHECKED_FORMAT_VERSION = 12;
	private static final int MAX_RECORD_BYTES = 1 << 26;
	/** What the records of a replay may take in memory: days of an eight-player game, and never all a phone has. */
	private static final long MAX_BODY_BYTES = 1L << 27;
	private static final int RECORD_OVERHEAD = 48;

	static final int END = 0;
	static final int COMMAND = 1;
	static final int CHECKSUM = 2;
	static final int CACHE = 3;
	static final int LOCAL = 4;
	static final int FINAL = 5;
	static final int LOCAL_INT = 6;
	static final int LOCAL_TEXT = 7;
	static final int LOCAL_FILE = 8;

	private final CReplayHeader header;
	private final List<Command> commands;
	private final List<Checksum> checksums;
	private final List<CacheRead> cacheReads;
	private final Ints localValues;
	private final Ints localInts;
	private final List<String> localTexts;
	private final List<CacheRead> localFiles;
	private final int endTick;
	private final int lastTick;
	private final Checksum finalChecksum;

	private CReplay(final CReplayHeader header, final Body body) {
		this.header = header;
		this.commands = Collections.unmodifiableList(body.commands);
		this.checksums = Collections.unmodifiableList(body.checksums);
		this.cacheReads = Collections.unmodifiableList(body.cacheReads);
		this.localValues = body.localValues;
		this.localInts = body.localInts;
		this.localTexts = body.localTexts;
		this.localFiles = body.localFiles;
		this.endTick = body.endTick;
		this.lastTick = body.lastTick();
		this.finalChecksum = body.finalChecksum;
	}

	/** A summary: nothing of what was played. */
	private CReplay(final CReplayHeader header, final int endTick, final int lastTick) {
		this.header = header;
		this.commands = Collections.emptyList();
		this.checksums = Collections.emptyList();
		this.cacheReads = Collections.emptyList();
		this.localValues = new Ints();
		this.localInts = new Ints();
		this.localTexts = Collections.emptyList();
		this.localFiles = Collections.emptyList();
		this.endTick = endTick;
		this.lastTick = lastTick;
		this.finalChecksum = null;
	}

	public CReplayHeader getHeader() {
		return this.header;
	}

	public List<Command> getCommands() {
		return this.commands;
	}

	public List<Checksum> getChecksums() {
		return this.checksums;
	}

	/** The checksum of the whole game at the step it ended at, or null when the replay has none. */
	public Checksum getFinalChecksum() {
		return this.finalChecksum;
	}

	public List<CacheRead> getCacheReads() {
		return this.cacheReads;
	}

	public int getLocalValueCount() {
		return this.localValues.size;
	}

	/** The values of the recording player's program (the camera) the scripts read, in their order. */
	public float getLocalValue(final int index) {
		return Float.intBitsToFloat(this.localValues.values[index]);
	}

	int localIntCount() {
		return this.localInts.size;
	}

	/** The whole numbers and flags the scripts read from the recording player's program, in their order. */
	int localInt(final int index) {
		return this.localInts.values[index];
	}

	List<String> getLocalTexts() {
		return this.localTexts;
	}

	/** The files of the recording player's the scripts read, in their order. */
	List<CacheRead> getLocalFiles() {
		return this.localFiles;
	}

	/** Whether the game was recorded to its end, not cut off. */
	public boolean isComplete() {
		return this.endTick >= 0;
	}

	/** The step a playback goes to: the end of the game, or the last one the replay knows of. */
	public int getLastTick() {
		return this.lastTick;
	}

	/** Reads only the header, for a list of replays. */
	public static CReplayHeader readHeader(final InputStream input) throws IOException {
		return readHeader(new DataInputStream(input));
	}

	private static CReplayHeader readHeader(final DataInputStream input) throws IOException {
		final CRC32 crc = new CRC32();
		final DataInputStream in = new DataInputStream(new CheckedInputStream(input, crc));
		try {
			if (in.readInt() != MAGIC) {
				throw new CReplayException("not a replay file");
			}
			final int formatVersion = in.readInt();
			if ((formatVersion < OLDEST_FORMAT_VERSION) || (formatVersion > FORMAT_VERSION)) {
				throw new CReplayFormatException(formatVersion);
			}
			final CReplayHeader header = CReplayHeader.read(in, formatVersion);
			if (formatVersion >= CHECKED_FORMAT_VERSION) {
				final int counted = (int) crc.getValue();
				if (in.readInt() != counted) {
					throw new CReplayException(DAMAGED);
				}
			}
			if (header.getChecksumInterval() <= 0) {
				throw new CReplayException(DAMAGED);
			}
			return header;
		}
		catch (final EOFException | UTFDataFormatException e) {
			throw new CReplayException(DAMAGED);
		}
	}

	/** The header, the length and whether the game was recorded to its end, without the memory the records take. */
	public static CReplay readSummary(final InputStream input) throws IOException {
		return read(input, false);
	}

	/** What {@link #readSummary} found, without the game caches of the header, to be kept beside a list. */
	public byte[] toSummaryBytes() throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final DataOutputStream out = new DataOutputStream(bytes);
		out.writeInt(this.endTick);
		out.writeInt(this.lastTick);
		this.header.write(out, null);
		return bytes.toByteArray();
	}

	/** The summary of {@link #toSummaryBytes()} of this same format version. */
	public static CReplay ofSummaryBytes(final DataInputStream in) throws IOException {
		final int endTick = in.readInt();
		final int lastTick = in.readInt();
		return new CReplay(CReplayHeader.read(in, FORMAT_VERSION), endTick, lastTick);
	}

	public static CReplay read(final InputStream input) throws IOException {
		return read(input, true);
	}

	private static CReplay read(final InputStream input, final boolean records) throws IOException {
		final DataInputStream headerIn = new DataInputStream(new BufferedInputStream(input));
		final CReplayHeader header = readHeader(headerIn);
		final Body body = new Body(header, records);
		final Inflater inflater = new Inflater();
		try (InputStream in = new BufferedInputStream(new InflaterInputStream(new WrittenPart(headerIn), inflater))) {
			body.read(in);
		}
		finally {
			inflater.end();
		}
		return new CReplay(header, body);
	}

	private static final String DAMAGED = "the replay is damaged";

	/**
	 * The records as they are read. Those of a checked format count once a checksum of the records says that they are
	 * whole, so a replay that was cut off, or changed, never gives a command that nobody made.
	 */
	private static final class Body {
		private final boolean checked;
		private final int checksumInterval;
		private final boolean records;
		private final CRC32 crc = new CRC32();
		private final byte[] buffer = new byte[READ_CHUNK];
		private final List<Command> commands = new ArrayList<>();
		private final List<Checksum> checksums = new ArrayList<>();
		private final List<CacheRead> cacheReads = new ArrayList<>();
		private final Ints localValues = new Ints();
		private final Ints localInts = new Ints();
		private final List<String> localTexts = new ArrayList<>();
		private final List<CacheRead> localFiles = new ArrayList<>();
		private final int[] whole = new int[7];
		private Checksum finalChecksum;
		private int endTick = -1;
		private int tick;
		private int lastCommandTick = -1;
		private int lastChecksumTick;
		private int wholeCommandTick = -1;
		private int wholeChecksumTick;
		private long bytes;

		private Body(final CReplayHeader header, final boolean records) {
			this.checked = header.getFormatVersion() >= CHECKED_FORMAT_VERSION;
			this.checksumInterval = header.getChecksumInterval();
			this.records = records;
		}

		private int lastTick() {
			// A command is applied after its step, so the next step is the first to show it.
			return this.endTick >= 0 ? this.endTick : Math.max(this.lastChecksumTick, this.lastCommandTick + 1);
		}

		private void read(final InputStream input) throws IOException {
			final InputStream counted = this.checked ? new CheckedInputStream(input, this.crc) : input;
			final DataInputStream in = new DataInputStream(counted);
			boolean reading = true;
			try {
				while (reading) {
					final int type = in.read();
					reading = (type >= 0) && readRecord(type, in);
				}
				// The end of the stream has a checksum of its own.
				if ((this.endTick >= 0) && (input.read() >= 0)) {
					throw new CReplayException(DAMAGED);
				}
			}
			catch (final EOFException e) {
				// Cut off: what came before still plays.
			}
			catch (final ZipException e) {
				// A power loss can leave zeros at the end: what the last checksum vouches for still plays.
				if (!this.checked || (this.endTick >= 0) || (this.wholeChecksumTick == 0)) {
					throw new CReplayException(DAMAGED);
				}
			}
			if (this.endTick < 0) {
				if (this.checked) {
					dropUnchecked();
				}
				else if (this.tick > (this.lastChecksumTick + (2L * this.checksumInterval))) {
					// Nothing else tells a changed step of an older file, whose playback would go on for days.
					throw new CReplayException(DAMAGED);
				}
			}
		}

		/** @return whether more records can follow */
		private boolean readRecord(final int type, final DataInputStream in) throws IOException {
			if ((type < END) || (type > (this.checked ? LOCAL_FILE : FINAL))) {
				throw new CReplayException("unknown record " + type);
			}
			final int step = readVarInt(in);
			this.tick = this.checked ? this.tick + signed(step) : step;
			if (this.tick < 0) {
				throw new CReplayException(DAMAGED);
			}
			this.bytes += RECORD_OVERHEAD;
			switch (type) {
			case COMMAND: {
				final int player = in.readUnsignedByte();
				final byte[] command = readRecordBytes(in, readVarInt(in));
				this.lastCommandTick = this.tick;
				if (this.records) {
					this.commands.add(new Command(this.tick, player, command));
				}
				break;
			}
			case CHECKSUM: {
				final Checksum checksum = new Checksum(this.tick, in.readInt());
				if (this.records) {
					this.checksums.add(checksum);
				}
				this.lastChecksumTick = this.tick;
				check(in);
				break;
			}
			case CACHE: {
				final byte[] file = readFile(in);
				if (this.records) {
					this.cacheReads.add(new CacheRead(this.tick, file));
				}
				break;
			}
			case LOCAL: {
				final int value = in.readInt();
				// Kept as bare numbers, unlike the others: a script may ask for the camera or a key in every step.
				this.bytes += Integer.BYTES - RECORD_OVERHEAD;
				if (this.records) {
					this.localValues.add(value);
				}
				break;
			}
			case LOCAL_INT: {
				final int value = readVarInt(in);
				this.bytes += Integer.BYTES - RECORD_OVERHEAD;
				if (this.records) {
					this.localInts.add(signed(value));
				}
				break;
			}
			case LOCAL_TEXT: {
				final byte[] text = readFile(in);
				if (text == null) {
					throw new CReplayException("broken length");
				}
				if (this.records) {
					this.localTexts.add(new String(text, StandardCharsets.UTF_8));
				}
				break;
			}
			case LOCAL_FILE: {
				final byte[] file = readFile(in);
				if (this.records) {
					this.localFiles.add(new CacheRead(this.tick, file));
				}
				break;
			}
			case FINAL:
				this.finalChecksum = new Checksum(this.tick, in.readInt());
				break;
			default:
				check(in);
				this.endTick = this.tick;
				return false;
			}
			if (this.bytes > MAX_BODY_BYTES) {
				throw new CReplayException("the replay is too long to be played");
			}
			return true;
		}

		private void check(final DataInputStream in) throws IOException {
			if (!this.checked) {
				return;
			}
			final int counted = (int) this.crc.getValue();
			if (in.readInt() != counted) {
				throw new CReplayException(DAMAGED);
			}
			final int[] sizes = sizes();
			System.arraycopy(sizes, 0, this.whole, 0, sizes.length);
			this.wholeCommandTick = this.lastCommandTick;
			this.wholeChecksumTick = this.lastChecksumTick;
		}

		private static int signed(final int value) {
			return (value >>> 1) ^ -(value & 1);
		}

		private int[] sizes() {
			return new int[] { this.commands.size(), this.checksums.size(), this.cacheReads.size(),
					this.localValues.size, this.localInts.size, this.localTexts.size(), this.localFiles.size() };
		}

		private void dropUnchecked() {
			cut(this.commands, this.whole[0]);
			cut(this.checksums, this.whole[1]);
			cut(this.cacheReads, this.whole[2]);
			this.localValues.size = this.whole[3];
			this.localInts.size = this.whole[4];
			cut(this.localTexts, this.whole[5]);
			cut(this.localFiles, this.whole[6]);
			this.finalChecksum = null;
			this.lastCommandTick = this.wholeCommandTick;
			this.lastChecksumTick = this.wholeChecksumTick;
		}

		private static void cut(final List<?> list, final int size) {
			list.subList(size, list.size()).clear();
		}

		/** The bytes, or null when there was no file. */
		private byte[] readFile(final DataInputStream in) throws IOException {
			final int length = readVarInt(in) - 1;
			if (length == -1) {
				return null;
			}
			return readRecordBytes(in, length);
		}

		private byte[] readRecordBytes(final DataInputStream in, final int length) throws IOException {
			this.bytes += recordLength(length);
			if (this.records) {
				return readBytes(in, length);
			}
			for (int left = length; left > 0;) {
				final int n = Math.min(left, this.buffer.length);
				in.readFully(this.buffer, 0, n);
				left -= n;
			}
			return this.buffer;
		}
	}

	private static final class Ints {
		private int[] values = new int[16];
		private int size;

		private void add(final int value) {
			if (this.size == this.values.length) {
				this.values = Arrays.copyOf(this.values, this.size * 2);
			}
			this.values[this.size++] = value;
		}
	}

	/** A damaged length must not become an allocation of that size; nothing a game records comes near this. */
	private static int recordLength(final int length) throws CReplayException {
		if ((length < 0) || (length > MAX_RECORD_BYTES)) {
			throw new CReplayException("broken record length " + length);
		}
		return length;
	}

	private static final int READ_CHUNK = 1 << 16;

	/** The next {@code length} bytes; a damaged length runs out of data instead of asking for that much memory. */
	static byte[] readBytes(final DataInputStream in, final int length) throws IOException {
		if (length < 0) {
			throw new CReplayException("broken length");
		}
		if (length <= READ_CHUNK) {
			final byte[] bytes = new byte[length];
			in.readFully(bytes);
			return bytes;
		}
		final ByteArrayOutputStream out = new ByteArrayOutputStream(READ_CHUNK);
		final byte[] buffer = new byte[READ_CHUNK];
		int left = length;
		while (left > 0) {
			final int n = Math.min(left, READ_CHUNK);
			in.readFully(buffer, 0, n);
			out.write(buffer, 0, n);
			left -= n;
		}
		return out.toByteArray();
	}

	static int readVarInt(final DataInputStream in) throws IOException {
		int value = 0;
		for (int shift = 0; shift < 35; shift += 7) {
			final int b = in.readUnsignedByte();
			value |= (b & 0x7F) << shift;
			if ((b & 0x80) == 0) {
				return value;
			}
		}
		throw new CReplayException("broken number");
	}

	static <T> T enumValue(final T[] values, final int ordinal) throws CReplayException {
		if ((ordinal < 0) || (ordinal >= values.length)) {
			throw new CReplayException("unknown value " + ordinal);
		}
		return values[ordinal];
	}

	public static final class Command {
		private final int tick;
		private final int playerIndex;
		private final byte[] bytes;

		public Command(final int tick, final int playerIndex, final byte[] bytes) {
			this.tick = tick;
			this.playerIndex = playerIndex;
			this.bytes = bytes;
		}

		public int getTick() {
			return this.tick;
		}

		public int getPlayerIndex() {
			return this.playerIndex;
		}

		public byte[] getBytes() {
			return this.bytes.clone();
		}

		byte[] bytes() {
			return this.bytes;
		}
	}

	public static final class Checksum {
		private final int tick;
		private final int value;

		public Checksum(final int tick, final int value) {
			this.tick = tick;
			this.value = value;
		}

		public int getTick() {
			return this.tick;
		}

		public int getValue() {
			return this.value;
		}
	}

	public static final class CacheRead {
		private final int tick;
		private final byte[] bytes;

		public CacheRead(final int tick, final byte[] bytes) {
			this.tick = tick;
			this.bytes = bytes;
		}

		public int getTick() {
			return this.tick;
		}

		/** The file's bytes, or null when there was no file. */
		public byte[] getBytes() {
			return this.bytes == null ? null : this.bytes.clone();
		}
	}
}
