package com.etheller.warsmash.util;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.ClosedByInterruptException;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Keeps a file or a folder to one writer, in this program and among several that run at once. The system holds the
 * lock on a file beside it, {@code <name>.lock}, and lets go of it when the program ends in whatever way; the file is
 * removed with the lock, and one that a killed program left holds nothing. The thread that has the lock may take it
 * again.
 * <p>
 * A folder that takes no such file, or a file system without locks, leaves the lock to this program alone.
 */
public final class ProgramLock implements Closeable {
	private static final String SUFFIX = ".lock";
	private static final long LOOK_AGAIN_MILLIS = 10;
	private static final int MOST_TRIES = 100;
	private static final int MOST_DENIED = 10;
	/** The mark on a file that is to be removed takes no more than the first block of the disk. */
	private static final int MOST_LENGTH = 4096;
	/** What this program holds, by the path of the lock file. */
	private static final Map<String, ProgramLock> HELD = new HashMap<>();

	private final Path file;
	private final Thread owner;
	private FileChannel channel;
	private int taken = 1;

	private ProgramLock(final Path file) {
		this.file = file;
		this.owner = Thread.currentThread();
	}

	private static Path lockFile(final File file) {
		final File absolute = file.getAbsoluteFile();
		final String name = absolute.getName() + SUFFIX;
		try {
			// One folder may have several paths; a lock file opened by a second one would let go of the lock on Linux.
			return absolute.getParentFile().toPath().toRealPath().resolve(name);
		}
		catch (final IOException e) {
			return new File(absolute.getParentFile(), name).toPath().normalize();
		}
	}

	/** Takes the lock of a file or folder, which need not be there; null when another thread or program has it. */
	public static ProgramLock tryTake(final File file) {
		final Path path = lockFile(file);
		synchronized (HELD) {
			final ProgramLock held = HELD.get(path.toString());
			if (held != null) {
				if (held.owner != Thread.currentThread()) {
					return null;
				}
				held.taken++;
				return held;
			}
			final ProgramLock lock = new ProgramLock(path);
			if (!lock.lockFile()) {
				return null;
			}
			HELD.put(path.toString(), lock);
			return lock;
		}
	}

	/** As {@link #tryTake}, waiting for the other to be done; for what is written in a moment. */
	public static ProgramLock take(final File file, final long waitMillis) throws IOException {
		final long start = System.nanoTime();
		while (true) {
			final ProgramLock lock = tryTake(file);
			if (lock != null) {
				return lock;
			}
			if (((System.nanoTime() - start) / 1_000_000L) >= waitMillis) {
				throw new IOException(file + " is in use by another program");
			}
			try {
				Thread.sleep(LOOK_AGAIN_MILLIS);
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new IOException("Interrupted while waiting for " + file, e);
			}
		}
	}

	/** Whether another program has the lock now. */
	public static boolean isHeldElsewhere(final File file) {
		final Path path = lockFile(file);
		synchronized (HELD) {
			if (HELD.containsKey(path.toString()) || !Files.isRegularFile(path)) {
				return false;
			}
			final ProgramLock lock = new ProgramLock(path);
			if (!lock.lockFile()) {
				return true;
			}
			lock.unlockFile();
			return false;
		}
	}

	/**
	 * Whoever has the lock writes to the file before removing it. A lock on an empty file is therefore a lock on the one
	 * that has the name; the file's identity does not tell, since a file system gives a removed file's number to the
	 * next. No other descriptor of the file may be opened here: closing one lets go of this program's lock on Linux.
	 *
	 * @return false when another program has the lock
	 */
	private boolean lockFile() {
		// A channel closes, and with it the lock is gone, when the thread that uses it is interrupted.
		boolean interrupted = Thread.interrupted();
		try {
			int denied = 0;
			for (int i = 0; i < MOST_TRIES; i++) {
				FileChannel opened = null;
				try {
					opened = FileChannel.open(this.file, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
					if (opened.tryLock() == null) {
						close(opened);
						return false;
					}
					if ((opened.size() == 0) || isLeftOver(opened)) {
						this.channel = opened;
						return true;
					}
					close(opened);
				}
				catch (final NoSuchFileException e) {
					close(opened);
					if (!Files.isDirectory(this.file.getParent())) {
						return true;
					}
				}
				catch (final AccessDeniedException e) {
					close(opened);
					if (!Files.isWritable(this.file.getParent())) {
						return true;
					}
					// Windows answers so while the one before removes its file, for a moment only.
					if (++denied == MOST_DENIED) {
						return Files.exists(this.file) && !Files.isWritable(this.file);
					}
					pause();
				}
				catch (final OverlappingFileLockException e) {
					close(opened);
					// Held by this program under another spelling of the path.
					return false;
				}
				catch (final ClosedByInterruptException e) {
					close(opened);
					interrupted = Thread.interrupted();
				}
				catch (final IOException e) {
					close(opened);
					Log.warn("No lock between programs for " + this.file + ": " + e);
					return true;
				}
			}
			// Others took it and let go of it each time.
			return false;
		}
		finally {
			if (interrupted) {
				Thread.currentThread().interrupt();
			}
		}
	}

	/**
	 * Whether a locked file that was to be removed still has the name, since its program ended before it was: a new
	 * length given to the one is then the length of the other.
	 */
	private boolean isLeftOver(final FileChannel opened) throws IOException {
		if (length() != opened.size()) {
			return false;
		}
		final int length = 2 + ThreadLocalRandom.current().nextInt(MOST_LENGTH - 1);
		try {
			opened.truncate(1);
			mark(opened, length - 1);
		}
		catch (final IOException e) {
			Log.warn("A lock file was not written: " + e);
			return false;
		}
		return length() == opened.size();
	}

	private static void mark(final FileChannel file, final int at) throws IOException {
		file.write(ByteBuffer.wrap(new byte[] { 1 }), at);
	}

	/** The length of the file that has the name; -1 when there is none. */
	private long length() throws IOException {
		try {
			return Files.size(this.file);
		}
		catch (final NoSuchFileException | AccessDeniedException e) {
			return -1;
		}
	}

	private static void pause() {
		try {
			Thread.sleep(1);
		}
		catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private void unlockFile() {
		if (this.channel != null) {
			final boolean interrupted = Thread.interrupted();
			boolean removed = false;
			try {
				mark(this.channel, 0);
				removed = this.file.toFile().delete();
			}
			catch (final IOException e) {
				// Not removed, it holds nothing; whoever takes the lock next removes it.
				Log.warn("A lock file was not removed: " + e);
			}
			if (removed) {
				closeRemoved(this.channel);
			}
			else {
				close(this.channel);
			}
			this.channel = null;
			if (interrupted) {
				Thread.currentThread().interrupt();
			}
		}
	}

	/**
	 * Android's shared storage answers the close of a removed file with an input/output error, every time; the
	 * descriptor and the lock are let go of all the same, and nothing that was written is of use any more. The file must
	 * be removed while it is still locked, so the two cannot change places.
	 */
	private static void closeRemoved(final FileChannel channel) {
		try {
			channel.close();
		}
		catch (final IOException e) {
			// As above: there is nothing to tell.
		}
	}

	private static void close(final FileChannel channel) {
		if (channel != null) {
			try {
				channel.close();
			}
			catch (final IOException e) {
				Log.warn("A lock file was not closed: " + e);
			}
		}
	}

	@Override
	public void close() {
		synchronized (HELD) {
			if (--this.taken == 0) {
				HELD.remove(this.file.toString());
				unlockFile();
			}
		}
	}
}
