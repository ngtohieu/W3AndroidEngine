package com.etheller.warsmash.util;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import net.warsmash.util.FileReplace;

/**
 * Replaces a file whole: the content goes to a temporary file beside it, which then takes its place. Every write has a
 * temporary name of its own, since two engines can share a folder and a shared name lets one move or overwrite what the
 * other is still writing.
 */
public final class AtomicFileWrite {
	/** Older than this, a temporary file is what a stopped process left and not one being written. */
	private static final long LEFTOVER_MILLIS = 24L * 60 * 60 * 1000;
	/** The longest file name of the usual file systems, in bytes. */
	private static final int MAX_NAME_BYTES = 255;
	private static final int UUID_LENGTH = 36;
	private static final Pattern UUID_TEXT = Pattern
			.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

	private AtomicFileWrite() {
	}

	/** Writes the content of a file; what it buffers it must flush, the stream is closed for it. */
	public interface Content {
		void writeTo(OutputStream out) throws IOException;
	}

	/** Replaces the file by one with these bytes; the folder must exist. The file stays as it was when this throws. */
	public static void write(final File file, final byte[] bytes) throws IOException {
		write(file, out -> out.write(bytes));
	}

	/** As above, with the bytes on the disk before the file is replaced, so that a power loss cannot take both. */
	public static void writeSynced(final File file, final byte[] bytes) throws IOException {
		writeSynced(file, out -> out.write(bytes));
	}

	private static void writeSynced(final File file, final Content content) throws IOException {
		write(file, out -> {
			content.writeTo(out);
			((FileOutputStream) out).getFD().sync();
		});
	}

	/** As above for a content too large to be held as bytes a second time. The stream is not buffered. */
	public static void write(final File file, final Content content) throws IOException {
		final File partial = temporary(file, ".tmp");
		boolean moved = false;
		try {
			try (OutputStream out = new FileOutputStream(partial)) {
				content.writeTo(out);
			}
			replace(partial, file);
			moved = true;
		}
		finally {
			if (!moved) {
				partial.delete();
			}
		}
	}

	/** Copies a file, whose bytes then take the place of whatever has the other name, or leave it as it was. */
	public static void copy(final File from, final File to) throws IOException {
		final File target = to.getAbsoluteFile();
		target.getParentFile().mkdirs();
		sweep(target, ".tmp");
		writeSynced(target, out -> Files.copy(from.toPath(), out));
	}

	/** A name beside the file that no other write has, {@code <name>.<uuid><suffix>}; nothing is made there yet. */
	public static File temporary(final File file, final String suffix) {
		// The system's clock and thread ids can be the same in two processes, so the name is random.
		return new File(file.getParentFile(),
				shortened(file.getName(), suffix) + "." + UUID.randomUUID() + suffix);
	}

	/** Deletes the temporary files that stopped processes left of this file; for before a write, now and then. */
	public static void sweep(final File file, final String suffix) {
		sweep(file.getAbsoluteFile().getParentFile(), Collections.singleton(file.getName()), suffix);
	}

	/** The same for many files of one folder, which is listed once. */
	public static void sweep(final File folder, final Collection<String> names, final String suffix) {
		for (final File left : leftovers(folder, names, suffix)) {
			if (left.isFile()) {
				left.delete();
			}
		}
	}

	/**
	 * Deletes what stopped processes left in a folder, of whatever file: a map that failed to arrive is not always
	 * tried again under its name. For the start of the launcher.
	 */
	public static void sweepFolder(final File folder) {
		final File[] listed = folder.listFiles();
		if (listed == null) {
			return;
		}
		final long limit = System.currentTimeMillis() - LEFTOVER_MILLIS;
		for (final File file : listed) {
			final String name = file.getName();
			if (isTemporary(name) && (file.lastModified() < limit)
					&& file.isFile()) {
				file.delete();
			}
		}
	}

	/** Whether a file is one that is being written, or that a stopped process left. */
	public static boolean isTemporary(final String name) {
		return isTemporary(name, ".tmp") || isTemporary(name, ".part");
	}

	/** Whether {@link #temporary} makes such names. */
	private static boolean isTemporary(final String name, final String suffix) {
		final int uuid = name.length() - suffix.length() - UUID_LENGTH;
		return (uuid >= 2) && name.endsWith(suffix) && (name.charAt(uuid - 1) == '.')
				&& UUID_TEXT.matcher(name.substring(uuid, uuid + UUID_LENGTH)).matches();
	}

	/** What {@link #temporary} named for these files of the folder and no process can still be writing. */
	public static List<File> leftovers(final File folder, final Collection<String> names, final String suffix) {
		final Set<String> wanted = new HashSet<>();
		for (final String name : names) {
			wanted.add(shortened(name, suffix));
		}
		final List<File> found = leftovers(folder, suffix);
		found.removeIf(file -> !wanted.contains(nameBefore(file.getName(), suffix)));
		return found;
	}

	/** The name of the file that {@link #temporary} made this name for, cut short when it was a long one. */
	public static String nameBefore(final String temporary, final String suffix) {
		return temporary.substring(0, temporary.length() - suffix.length() - UUID_LENGTH - 1);
	}

	/** What {@link #temporary} named for any file of the folder and no process can still be writing. */
	public static List<File> leftovers(final File folder, final String suffix) {
		final List<File> found = new ArrayList<>();
		final String[] listed = folder.list();
		if (listed == null) {
			return found;
		}
		final long limit = System.currentTimeMillis() - LEFTOVER_MILLIS;
		for (final String name : listed) {
			if (!isTemporary(name, suffix)) {
				continue;
			}
			final File file = new File(folder, name);
			if (file.lastModified() < limit) {
				found.add(file);
			}
		}
		return found;
	}

	/** The name, or as much of it as leaves room for what is added: a long name is legal, a longer one is not. */
	private static String shortened(final String name, final String suffix) {
		final int room = MAX_NAME_BYTES - 1 - UUID_LENGTH - suffix.length();
		String kept = name;
		while (kept.getBytes(StandardCharsets.UTF_8).length > room) {
			kept = kept.substring(0, kept.offsetByCodePoints(kept.length(), -1));
		}
		return kept;
	}

	/** See {@link FileReplace#replace}. */
	public static void replace(final File partial, final File file) throws IOException {
		FileReplace.replace(partial, file);
	}
}
