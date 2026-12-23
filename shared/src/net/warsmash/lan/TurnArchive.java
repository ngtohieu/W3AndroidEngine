package net.warsmash.lan;

import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import net.warsmash.lan.protocol.LanData.TurnData;
import net.warsmash.lan.protocol.LanMessages.TurnBlock;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.protocol.LanProtocolException;
import net.warsmash.lan.transport.LanLog;

/**
 * Every turn of a game in order, in memory and optionally appended to disk (record = i32 length + turn body).
 * Used for rejoin, host migration and replay. Disk writes happen on a separate {@code lan-io} thread so the network
 * thread never waits for storage.
 * <p>
 * All but the last turns are kept packed, in the blocks they are sent in to a participant who comes back; a game is
 * held for as long as it lasts, so that it can be played through from its first turn.
 */
public final class TurnArchive {
	/** So many bytes of turns are packed at a time: a pause for the network thread that nobody notices. */
	private static final int PART_RAW = 96 * 1024;

	/** The digest of no turns at all; the others are made from it as FNV-1a makes them. */
	private static final long NO_TURNS = 0xcbf29ce484222325L;
	private static final long DIGEST_PRIME = 0x100000001b3L;

	/** Turns that are not added to any more. */
	private static final class Part {
		final int from;
		final int count;
		/** Null for a single turn too large for a block. */
		final TurnBlock block;
		final byte[] body;

		Part(final int from, final TurnBlock block, final byte[] body) {
			this.from = from;
			this.count = block == null ? 1 : block.count();
			this.block = block;
			this.body = body;
		}

		int bytes() {
			return this.block != null ? this.block.packedLength() : this.body.length;
		}

		boolean sameAs(final Part other) {
			return this.from == other.from && this.count == other.count && (this.block == null) == (other.block == null)
					&& (this.block != null ? this.block.samePacked(other.block) : Arrays.equals(this.body, other.body));
		}

		List<TurnData> turns() throws LanProtocolException {
			return this.block != null ? this.block.unpack() : Collections.singletonList(TurnData.fromBytes(this.body));
		}
	}

	private final List<Part> parts = new ArrayList<Part>();
	/** The turns after those of the parts, each encoded. */
	private final List<byte[]> tail = new ArrayList<byte[]>();
	private int tailFrom;
	private int tailBytes;
	/** The part unpacked last: turns are mostly asked for one after the other. */
	private Part unpacked;
	private List<TurnData> unpackedTurns;
	private final File file;
	private OutputStream out;
	private ExecutorService io;
	private volatile IOException diskError;
	private long steps;
	/** The digest of the turns before each part, and before the tail; a part itself may be another archive's. */
	private long[] partDigests = new long[16];
	private long tailDigest = NO_TURNS;
	/** The archive of the host on this machine, which the packed turns are held together with; null for none. */
	private final Supplier<TurnArchive> beside;

	public TurnArchive() {
		this(null);
	}

	/**
	 * An archive in memory whose packed turns are the very objects another one on this machine holds, wherever that one
	 * has the same turns: a host and its own player each keep the whole game. {@code beside} may give null, or another
	 * archive later on.
	 */
	public TurnArchive(final Supplier<TurnArchive> beside) {
		this.file = null;
		this.beside = beside;
	}

	private TurnArchive(final File file, final boolean append) throws IOException {
		this.beside = null;
		this.file = file;
		this.out = new BufferedOutputStream(new FileOutputStream(file, append));
	}

	/** Starts an empty archive that mirrors every appended turn to the file (replacing it). */
	public static TurnArchive create(final File file) throws IOException {
		return new TurnArchive(file, false);
	}

	/**
	 * Reloads an archive from disk and keeps appending to it. A damaged or truncated tail (crash while writing) is
	 * cut off; everything before it is kept.
	 */
	public static TurnArchive recover(final File file) throws IOException {
		final List<byte[]> loaded = new ArrayList<byte[]>();
		long good = 0;
		long recoveredSteps = 0;
		if (file.isFile()) {
			final DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(new FileInputStream(file)));
			try {
				for (;;) {
					final int len;
					try {
						len = in.readInt();
					}
					catch (final EOFException e) {
						break;
					}
					if (len < 0 || len > LanProtocol.MAX_FRAME_BODY) {
						break;
					}
					final byte[] body = new byte[len];
					final int turnSteps;
					try {
						in.readFully(body);
						final TurnData t = TurnData.fromBytes(body);
						if (t.n != loaded.size()) {
							break;
						}
						turnSteps = t.steps;
					}
					catch (final EOFException e) {
						break;
					}
					catch (final LanProtocolException e) {
						break;
					}
					loaded.add(body);
					recoveredSteps += turnSteps;
					good += 4 + len;
				}
			}
			finally {
				in.close();
			}
			final java.io.RandomAccessFile raf = new java.io.RandomAccessFile(file, "rw");
			try {
				raf.setLength(good);
			}
			finally {
				raf.close();
			}
		}
		final TurnArchive a = new TurnArchive(file, true);
		for (final byte[] body : loaded) {
			a.add(body);
		}
		a.steps = recoveredSteps;
		return a;
	}

	/** A copy in memory only, which goes on by itself: the turns now held are the same, later ones are not shared. */
	public synchronized TurnArchive snapshot() {
		final TurnArchive a = new TurnArchive();
		a.parts.addAll(this.parts);
		a.tail.addAll(this.tail);
		a.tailFrom = this.tailFrom;
		a.tailBytes = this.tailBytes;
		a.steps = this.steps;
		a.partDigests = this.partDigests.clone();
		a.tailDigest = this.tailDigest;
		return a;
	}

	/** Number of turns held; the next turn to append has this number. */
	public synchronized int size() {
		return this.tailFrom + this.tail.size();
	}

	/** Bytes the turns take in memory, without the few of each part's own objects. */
	public synchronized long bytes() {
		long n = this.tailBytes;
		for (final Part p : this.parts) {
			n += p.bytes();
		}
		return n;
	}

	/** The simulation steps of all the turns held. */
	public synchronized long totalSteps() {
		return this.steps;
	}

	public synchronized void append(final TurnData t) throws LanProtocolException {
		if (t.n != size()) {
			throw new LanProtocolException("turn " + t.n + " is not next (" + size() + ")");
		}
		final byte[] body = t.toBytes();
		add(body);
		this.steps += t.steps;
		if (this.out != null) {
			writeAsync(body);
		}
	}

	private void add(final byte[] body) {
		this.tail.add(body);
		this.tailBytes += body.length;
		if (this.tailBytes >= PART_RAW || this.tail.size() >= LanProtocol.MAX_BLOCK_TURNS) {
			pack(this.tail);
			this.tail.clear();
			this.tailBytes = 0;
		}
	}

	/** Makes parts of these turns, which are the next ones: one, or more when they do not fit a block together. */
	private void pack(final List<byte[]> bodies) {
		final TurnBlock block = blockOf(bodies);
		if (block != null || bodies.size() == 1) {
			final Part part = new Part(this.tailFrom, block, block == null ? bodies.get(0) : null);
			final TurnArchive other = this.beside == null ? null : this.beside.get();
			if (this.parts.size() == this.partDigests.length) {
				this.partDigests = Arrays.copyOf(this.partDigests, this.partDigests.length * 2);
			}
			this.partDigests[this.parts.size()] = this.tailDigest;
			this.tailDigest = digest(this.tailDigest, bodies);
			this.parts.add(other == null ? part : other.held(part));
			this.tailFrom += bodies.size();
			return;
		}
		pack(bodies.subList(0, bodies.size() / 2));
		pack(bodies.subList(bodies.size() / 2, bodies.size()));
	}

	/** This archive's own part with the turns of that one, or that one itself. */
	private synchronized Part held(final Part part) {
		if (!this.parts.isEmpty()) {
			final Part own = partOf(part.from);
			if (own.sameAs(part)) {
				return own;
			}
		}
		return part;
	}

	/** Bytes of the packed turns which the other archive does not hold too, as {@link #bytes} counts them. */
	public long bytesBeside(final TurnArchive other) {
		final java.util.Set<Part> theirs = java.util.Collections
				.newSetFromMap(new java.util.IdentityHashMap<Part, Boolean>());
		synchronized (other) {
			theirs.addAll(other.parts);
		}
		synchronized (this) {
			long n = 0;
			for (final Part p : this.parts) {
				n += theirs.contains(p) ? 0 : p.bytes();
			}
			return n;
		}
	}

	private static long digest(final long before, final List<byte[]> bodies) {
		long digest = before;
		for (final byte[] body : bodies) {
			for (final byte b : body) {
				digest = (digest ^ (b & 0xFF)) * DIGEST_PRIME;
			}
		}
		return digest;
	}

	/** The digest of the turns {@code digest} is of and this one after them. */
	public static long digest(final long digest, final TurnData next) throws LanProtocolException {
		return digest(digest, Collections.singletonList(next.toBytes()));
	}

	/**
	 * A number that the first {@code count} turns of two games have in common only when they are the same turns, for
	 * all that matters here.
	 */
	public synchronized long digest(final int count) throws LanProtocolException {
		if (count < 0 || count > size()) {
			throw new LanProtocolException("not so many turns: " + count);
		}
		if (count >= this.tailFrom) {
			return digest(this.tailDigest, this.tail.subList(0, count - this.tailFrom));
		}
		final Part p = partOf(count);
		long digest = this.partDigests[this.parts.indexOf(p)];
		for (int n = p.from; n < count; n++) {
			digest = digest(digest, turn(n));
		}
		return digest;
	}

	private static TurnBlock blockOf(final List<byte[]> bodies) {
		int length = 0;
		for (final byte[] b : bodies) {
			length += b.length;
		}
		final byte[] raw = new byte[length];
		int at = 0;
		for (final byte[] b : bodies) {
			System.arraycopy(b, 0, raw, at, b.length);
			at += b.length;
		}
		return TurnBlock.pack(bodies.size(), raw);
	}

	/** The part turn {@code n} is in, which is not one of the tail. */
	private Part partOf(final int n) {
		int low = 0;
		int high = this.parts.size() - 1;
		while (low < high) {
			final int middle = (low + high + 1) >>> 1;
			if (this.parts.get(middle).from <= n) {
				low = middle;
			}
			else {
				high = middle - 1;
			}
		}
		return this.parts.get(low);
	}

	private TurnData turn(final int n) throws LanProtocolException {
		if (n >= this.tailFrom) {
			return TurnData.fromBytes(this.tail.get(n - this.tailFrom));
		}
		if (this.unpacked == null || n < this.unpacked.from || n >= this.unpacked.from + this.unpacked.count) {
			final Part p = partOf(n);
			this.unpackedTurns = p.turns();
			this.unpacked = p;
		}
		return this.unpackedTurns.get(n - this.unpacked.from);
	}

	/**
	 * The turns from {@code from} on as they are sent, as many as go into one block, or null when that turn alone is too
	 * large for one.
	 */
	public synchronized TurnBlock block(final int from) throws LanProtocolException {
		if (from < 0 || from >= size()) {
			throw new LanProtocolException("no such turn " + from);
		}
		List<byte[]> bodies;
		if (from >= this.tailFrom) {
			bodies = this.tail.subList(from - this.tailFrom, this.tail.size());
		}
		else {
			final Part p = partOf(from);
			if (p.from == from) {
				return p.block;
			}
			bodies = new ArrayList<byte[]>();
			for (int n = from; n < p.from + p.count; n++) {
				bodies.add(turn(n).toBytes());
			}
		}
		TurnBlock block = blockOf(bodies);
		while (block == null && bodies.size() > 1) {
			bodies = bodies.subList(0, bodies.size() / 2);
			block = blockOf(bodies);
		}
		return block;
	}

	private void writeAsync(final byte[] body) {
		if (this.io == null) {
			this.io = Executors.newSingleThreadExecutor(new ThreadFactory() {
				@Override
				public Thread newThread(final Runnable r) {
					final Thread th = new Thread(r, "lan-io");
					th.setDaemon(true);
					return th;
				}
			});
		}
		final OutputStream o = this.out;
		this.io.execute(new Runnable() {
			@Override
			public void run() {
				try {
					o.write(new byte[] { (byte) (body.length >>> 24), (byte) (body.length >>> 16),
							(byte) (body.length >>> 8), (byte) body.length });
					o.write(body);
					o.flush();
				}
				catch (final IOException e) {
					TurnArchive.this.diskError = e;
					LanLog.warn("turn archive write failed", e);
				}
			}
		});
	}

	public synchronized TurnData get(final int n) throws LanProtocolException {
		if (n < 0 || n >= size()) {
			throw new LanProtocolException("no such turn " + n);
		}
		return turn(n);
	}

	/** Turns {@code from} (inclusive) to {@code to} (exclusive), clipped to what is held. */
	public synchronized List<TurnData> range(final int from, final int to) throws LanProtocolException {
		final List<TurnData> list = new ArrayList<TurnData>();
		for (int i = Math.max(0, from); i < Math.min(to, size()); i++) {
			list.add(turn(i));
		}
		return list;
	}

	public IOException diskError() {
		return this.diskError;
	}

	public File file() {
		return this.file;
	}

	/** Flushes pending writes and releases the file and thread. */
	public void close() {
		final ExecutorService e;
		final OutputStream o;
		synchronized (this) {
			e = this.io;
			o = this.out;
			this.io = null;
			this.out = null;
		}
		if (e != null) {
			e.shutdown();
			try {
				e.awaitTermination(5, TimeUnit.SECONDS);
			}
			catch (final InterruptedException ex) {
				Thread.currentThread().interrupt();
			}
		}
		if (o != null) {
			try {
				o.close();
			}
			catch (final IOException ex) {
				LanLog.warn("closing turn archive", ex);
			}
		}
	}
}
