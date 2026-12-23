package net.warsmash.util;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.StandardOpenOption;

/**
 * A file that this program alone writes for a while, although other running programs share its folder. The system
 * gives the claim back when the program ends, however it ends, so what a stopped program left is free again.
 */
public final class FileClaim implements Closeable {
	private static final String EXTENSION = ".lock";

	private final File lockFile;
	private final FileChannel channel;

	private FileClaim(final File lockFile, final FileChannel channel) {
		this.lockFile = lockFile;
		this.channel = channel;
	}

	/**
	 * The claim is on a file beside it: closing any stream of a locked file gives the lock back on Linux and Android.
	 * On a file system without locks nobody can tell, and every program gets the file.
	 *
	 * @return null when another writer has the file
	 * @throws IOException when nothing can be written there
	 */
	public static FileClaim take(final File file) throws IOException {
		final File lockFile = new File(file.getPath() + EXTENSION);
		final FileChannel channel = FileChannel.open(lockFile.toPath(), StandardOpenOption.CREATE,
				StandardOpenOption.WRITE);
		boolean taken;
		try {
			taken = channel.tryLock() == null;
		}
		catch (final OverlappingFileLockException e) {
			taken = true;
		}
		catch (final IOException e) {
			taken = false;
		}
		if (taken) {
			channel.close();
			return null;
		}
		return new FileClaim(lockFile, channel);
	}

	@Override
	public void close() throws IOException {
		this.channel.close();
		this.lockFile.delete();
	}
}
