package com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import java.util.zip.CheckedOutputStream;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

/**
 * Writes a replay file as the game goes, in the format {@link CReplay} describes. The records are put together in
 * memory; at every checksum they are packed and written, on a thread of their own when the replay is
 * {@link #inBackground}, so that a slow disk never holds up the game.
 */
public final class CReplayWriter implements Closeable {
	/** Records without a checksum among them are not kept in memory beyond this. */
	private static final int CHUNK_BYTES = 1 << 16;
	private static final long CLOSE_WAIT_MILLIS = 10_000;

	private final OutputStream output;
	private final Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION);
	private final DeflaterOutputStream packed;
	private final Chunk chunk = new Chunk();
	private final DataOutputStream body = new DataOutputStream(this.chunk);
	private final CRC32 written = new CRC32();
	private final BackgroundOutput background;
	private int lastTick;
	private boolean closed;

	/** A writer that writes in the thread that calls it. */
	public CReplayWriter(final OutputStream output, final CReplayHeader header) throws IOException {
		this(output, header, false);
	}

	/** A writer whose packing and writing are done by a thread of its own; only {@link #isWritten} waits for them. */
	public static CReplayWriter inBackground(final OutputStream output, final CReplayHeader header)
			throws IOException {
		return new CReplayWriter(output, header, true);
	}

	private CReplayWriter(final OutputStream output, final CReplayHeader header, final boolean inBackground)
			throws IOException {
		this.output = output;
		this.packed = new DeflaterOutputStream(output, this.deflater, 4096, true);
		try {
			final CRC32 crc = new CRC32();
			final DataOutputStream headerOut = new DataOutputStream(new CheckedOutputStream(output, crc));
			headerOut.writeInt(CReplay.MAGIC);
			headerOut.writeInt(CReplay.FORMAT_VERSION);
			header.write(headerOut);
			headerOut.writeInt((int) crc.getValue());
			headerOut.flush();
		}
		catch (final IOException | RuntimeException e) {
			this.deflater.end();
			output.close();
			throw e;
		}
		this.background = inBackground ? new BackgroundOutput(this::writePacked, this::closePacked) : null;
	}

	private void record(final int type, final int tick) throws IOException {
		if (this.chunk.size() >= CHUNK_BYTES) {
			writeChunk();
		}
		this.body.writeByte(type);
		writeSigned(tick - this.lastTick);
		this.lastTick = tick;
	}

	public void command(final int tick, final int playerIndex, final byte[] command) throws IOException {
		record(CReplay.COMMAND, tick);
		this.body.writeByte(playerIndex);
		writeVarInt(command.length);
		this.body.write(command);
	}

	public void checksum(final int tick, final int checksum) throws IOException {
		record(CReplay.CHECKSUM, tick);
		this.body.writeInt(checksum);
		mark();
		writeChunk();
	}

	public void finalChecksum(final int tick, final int checksum) throws IOException {
		record(CReplay.FINAL, tick);
		this.body.writeInt(checksum);
	}

	public void cacheRead(final int tick, final byte[] bytes) throws IOException {
		record(CReplay.CACHE, tick);
		writeFile(bytes);
	}

	public void localValue(final int tick, final float value) throws IOException {
		record(CReplay.LOCAL, tick);
		this.body.writeFloat(value);
	}

	public void localInt(final int tick, final int value) throws IOException {
		record(CReplay.LOCAL_INT, tick);
		writeSigned(value);
	}

	public void localText(final int tick, final String text) throws IOException {
		record(CReplay.LOCAL_TEXT, tick);
		writeFile(text.getBytes(StandardCharsets.UTF_8));
	}

	public void localFile(final int tick, final byte[] bytes) throws IOException {
		record(CReplay.LOCAL_FILE, tick);
		writeFile(bytes);
	}

	public void end(final int tick) throws IOException {
		record(CReplay.END, tick);
		mark();
	}

	private void writeFile(final byte[] bytes) throws IOException {
		if (bytes == null) {
			writeVarInt(0);
		}
		else {
			writeVarInt(bytes.length + 1);
			this.body.write(bytes);
		}
	}

	/** The checksum of every record so far, by which a reader knows that they are whole. */
	private void mark() throws IOException {
		this.chunk.addTo(this.written);
		this.body.writeInt((int) this.written.getValue());
	}

	private void writeChunk() throws IOException {
		if (this.chunk.size() == 0) {
			return;
		}
		this.chunk.addTo(this.written);
		final byte[] bytes = this.chunk.toByteArray();
		this.chunk.reset();
		if (this.background != null) {
			this.background.write(bytes);
		}
		else {
			writePacked(bytes);
		}
	}

	private void writePacked(final byte[] bytes) throws IOException {
		this.packed.write(bytes);
		this.packed.flush();
	}

	private void writeSigned(final int value) throws IOException {
		writeVarInt((value << 1) ^ (value >> 31));
	}

	private void writeVarInt(int value) throws IOException {
		while ((value & ~0x7F) != 0) {
			this.body.writeByte((value & 0x7F) | 0x80);
			value >>>= 7;
		}
		this.body.writeByte(value);
	}

	/** Writes what is left; a writer in the background is only told to, see {@link #isWritten}. */
	@Override
	public void close() throws IOException {
		if (this.closed) {
			return;
		}
		this.closed = true;
		try {
			writeChunk();
		}
		finally {
			if (this.background != null) {
				this.background.close();
			}
			else {
				closePacked();
			}
		}
	}

	/**
	 * Whether every record given before {@link #close} is in the file. Waits for the writer in the background, and gives
	 * it up when it is not done after a while.
	 */
	public boolean isWritten() {
		return (this.background == null) || this.background.finished(CLOSE_WAIT_MILLIS);
	}

	private void closePacked() throws IOException {
		try {
			this.packed.close();
		}
		finally {
			// A deflater given to the stream is not ended by it; its native memory would stay until finalization.
			this.deflater.end();
			this.output.close();
		}
	}

	/** The records of the chunk, of which the first ones may be in the checksum already. */
	private static final class Chunk extends ByteArrayOutputStream {
		private int counted;

		private Chunk() {
			super(1 << 12);
		}

		private void addTo(final CRC32 crc) {
			crc.update(this.buf, this.counted, this.count - this.counted);
			this.counted = this.count;
		}

		@Override
		public synchronized void reset() {
			super.reset();
			this.counted = 0;
		}
	}
}
