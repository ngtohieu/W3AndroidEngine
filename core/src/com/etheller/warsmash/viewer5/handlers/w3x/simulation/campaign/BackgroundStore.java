package com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign;

import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import com.etheller.warsmash.util.KeptFile;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.ProgramLock;

/**
 * A file of the profile that the running game changes and other programs may change as well. The game hands over its
 * whole content and goes on; a thread beside it writes, under the file's lock, only what differs from the content
 * this program last knew. What could not be written stays part of what this program reads and goes along with the
 * next write, so whether and when a write succeeds never shows in a game.
 */
final class BackgroundStore {
	/** Puts the changes that lead from one content to another into a third one. */
	interface Merge {
		byte[] merge(byte[] known, byte[] own, byte[] current) throws IOException;
	}

	private static final class Content {
		private final File file;
		/** The file's content as this program last read or wrote it; meaningless until then. */
		private byte[] known;
		private boolean isKnown;
		/** What is still to be written, or null. */
		private byte[] own;
		/** Counts the writes that got to the disk. */
		private int writes;

		private Content(final File file) {
			this.file = file;
		}
	}

	private final String name;
	private final KeptFile.Reader<byte[]> reader;
	private final Merge merge;
	/** By path: another profile's file is another content, and what is left to write of the last one stays. */
	private final Map<String, Content> contents = new HashMap<>();

	/** @param reader checks the content and returns its bytes */
	BackgroundStore(final String name, final KeptFile.Reader<byte[]> reader, final Merge merge) {
		this.name = name;
		this.reader = reader;
		this.merge = merge;
	}

	private Content content() {
		final File file = CSaveStorage.profileFile(this.name).file();
		return this.contents.computeIfAbsent(file.getAbsolutePath(), path -> new Content(file));
	}

	/** What the file holds, with this program's changes that are not written yet; null when there is neither. */
	byte[] read() {
		final Content content;
		int writes;
		synchronized (this) {
			content = content();
			writes = content.writes;
		}
		while (true) {
			final byte[] current = KeptFile.read(content.file, this.reader);
			synchronized (this) {
				if (content.writes == writes) {
					if (content.own != null) {
						content.own = merged(content, content.own, current);
					}
					content.known = current;
					content.isKnown = true;
					return content.own != null ? content.own : current;
				}
				// What was read may be from before the write that ended meanwhile, whose changes are no longer in own.
				writes = content.writes;
			}
		}
	}

	/** Has the content written beside the game. */
	void write(final byte[] bytes) {
		final Content content;
		synchronized (this) {
			content = content();
			content.own = bytes;
		}
		CSaveStorage.writeSmallInBackground(() -> writeOwn(content));
	}

	/** Tries again what could not be written. */
	void writeLeftOver() {
		synchronized (this) {
			for (final Content content : this.contents.values()) {
				if (content.own != null) {
					CSaveStorage.writeSmallInBackground(() -> writeOwn(content));
				}
			}
		}
	}

	/** The folder of a profile that is renamed or deleted would be made again by a write that is tried later. */
	synchronized void forget(final String folder) {
		this.contents.values()
				.removeIf(content -> folder.equals(content.file.getAbsoluteFile().getParentFile().getName()));
	}

	private void writeOwn(final Content content) {
		synchronized (this) {
			if (content.own == null) {
				return; // Went along with another write.
			}
		}
		try (ProgramLock lock = KeptFile.lock(content.file)) {
			final byte[] current = KeptFile.read(content.file, this.reader);
			final byte[] own;
			final byte[] written;
			synchronized (this) {
				own = content.own;
				written = merged(content, own, current);
			}
			KeptFile.write(content.file, written, this.reader);
			synchronized (this) {
				content.known = own;
				content.isKnown = true;
				content.writes++;
				if (content.own == own) {
					content.own = null;
				}
			}
		}
		catch (final IOException e) {
			Log.error(content.file + " could not be written, its changes are kept for the next time: " + e);
		}
	}

	private byte[] merged(final Content content, final byte[] own, final byte[] current) {
		if ((current == null) || !content.isKnown || Arrays.equals(current, content.known)) {
			return own;
		}
		try {
			return this.merge.merge(content.known, own, current);
		}
		catch (final IOException e) {
			// Each of the three was read or written by this build before.
			throw new IllegalStateException(e);
		}
	}

	/** Reads the content whole and gives its bytes, without what follows it in the file. */
	static byte[] bytesOf(final DataInputStream in, final CSaveStorage.Reader reader) throws IOException {
		in.mark(Integer.MAX_VALUE);
		reader.read(in);
		final int rest = in.available();
		in.reset();
		final byte[] bytes = new byte[in.available() - rest];
		in.readFully(bytes);
		return bytes;
	}
}
