package net.warsmash.util;

import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.CopyOption;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.StandardCopyOption;

/** Puts a finished file in the place of another. */
public final class FileReplace {
	/** A third of a second in all, on Windows only. */
	private static final int TRIES = 60;
	private static final long PAUSE_MILLIS = 5;

	private FileReplace() {
	}

	interface Move {
		void move(File partial, File file, CopyOption... options) throws IOException;
	}

	/**
	 * Puts a finished file of the same folder in the place of another, or where none is yet. Without the atomic move
	 * Java deletes the target first, and another writer or a reader finds it missing.
	 */
	public static void replace(final File partial, final File file) throws IOException {
		replace(partial, file, (from, to, options) -> Files.move(from.toPath(), to.toPath(), options),
				File.separatorChar == '\\');
	}

	static void replace(final File partial, final File file, final Move move, final boolean windows)
			throws IOException {
		try {
			moveOver(partial, file, move, windows);
		}
		catch (final AtomicMoveNotSupportedException e) {
			move.move(partial, file, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	/** Windows refuses it while anything else (a virus scanner, a list of the folder) has either open for a moment. */
	private static void moveOver(final File partial, final File file, final Move move, final boolean windows)
			throws IOException {
		for (int left = TRIES - 1;; left--) {
			try {
				move.move(partial, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
				return;
			}
			catch (final AtomicMoveNotSupportedException | NoSuchFileException e) {
				throw e;
			}
			catch (final FileSystemException e) {
				// "in use by another process" has no exception of its own
				if ((left == 0) || !windows || file.isDirectory()) {
					throw e;
				}
			}
			try {
				Thread.sleep(PAUSE_MILLIS);
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new InterruptedIOException(file + " was not replaced");
			}
		}
	}
}
