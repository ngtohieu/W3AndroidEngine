package com.etheller.warsmash.parsers.w3x;

import java.io.BufferedOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

import com.etheller.warsmash.util.AtomicFileWrite;

/**
 * Turns the bytes {@link UnpackedMapBytes} makes of a map kept as separate files back into the files, so that a map
 * received over the network is kept the way the host has it. An archive is never taken for such bytes: the stream has
 * to be made of names, lengths and contents from its first byte to its last, and an archive is not.
 */
public final class UnpackedMapRestore {
	/** What the name of the folder ends with that a map is unpacked into before it takes the map's place. */
	public static final String STAGING = ".unpack";
	private static final int MAX_NAME = 512;
	private static final int MAX_FILES = 100000;
	private static final String ILLEGAL = "/:*?\"<>|";

	private UnpackedMapRestore() {
	}

	private static final class Entry {
		final String name;
		final long start;
		final long length;

		Entry(final String name, final long start, final long length) {
			this.name = name;
			this.start = start;
			this.length = length;
		}
	}

	/**
	 * Replaces the file by the folder of the same name that holds the files its bytes stand for, when it holds such
	 * bytes. The file stays as it was when this returns false or throws.
	 *
	 * @return false when the file is not the bytes of a map of separate files (an archive, say)
	 */
	public static boolean restoreInPlace(final File file) throws IOException {
		if (!file.isFile()) {
			return false;
		}
		final List<Entry> entries;
		try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
			entries = scan(in);
			if (entries == null) {
				return false;
			}
			final File staging = AtomicFileWrite.temporary(file, STAGING);
			for (final File left : AtomicFileWrite.leftovers(file.getAbsoluteFile().getParentFile(),
					Collections.singleton(file.getName()), STAGING)) {
				deleteTree(left);
			}
			try {
				extract(in, entries, staging);
				in.close();
				Files.delete(file.toPath());
			}
			catch (final IOException | RuntimeException e) {
				deleteTree(staging);
				throw e;
			}
			Files.move(staging.toPath(), file.toPath());
		}
		return true;
	}

	/** The files in the bytes, or null when the bytes are not the files of a map. */
	private static List<Entry> scan(final RandomAccessFile in) throws IOException {
		final long size = in.length();
		final List<Entry> entries = new ArrayList<>();
		final Set<String> seen = new HashSet<>();
		long position = 0;
		while (position < size) {
			if (entries.size() >= MAX_FILES) {
				return null;
			}
			in.seek(position);
			final String name = readName(in);
			if (name == null) {
				return null;
			}
			final long start = in.getFilePointer() + 8;
			if (start > size) {
				return null;
			}
			final long length = in.readLong();
			if ((length < 0) || (length > (size - start)) || !seen.add(name)) {
				return null;
			}
			entries.add(new Entry(name, start, length));
			position = start + length;
		}
		return entries.isEmpty() ? null : entries;
	}

	/** The name up to its zero byte, or null when what is there is no name of a file of a map. */
	private static String readName(final RandomAccessFile in) throws IOException {
		final byte[] bytes = new byte[MAX_NAME];
		int length = 0;
		try {
			while (true) {
				final int b = in.read();
				if (b == 0) {
					break;
				}
				if ((b < 0) || (b < 32) || (b == 127) || (length == MAX_NAME)) {
					return null;
				}
				bytes[length++] = (byte) b;
			}
		}
		catch (final EOFException e) {
			return null;
		}
		final String name = new String(bytes, 0, length, StandardCharsets.UTF_8);
		return isFileName(name) ? name : null;
	}

	/** The names are lower case with backslashes, as the bytes are made; anything leaving the folder is no name. */
	private static boolean isFileName(final String name) {
		if (name.isEmpty() || !name.equals(name.toLowerCase(Locale.ROOT))) {
			return false;
		}
		for (final String part : name.split("\\\\", -1)) {
			if (part.isEmpty() || part.equals(".") || part.equals("..") || part.startsWith(" ") || part.endsWith(" ")
					|| part.endsWith(".")) {
				return false;
			}
			for (int i = 0; i < part.length(); i++) {
				if (ILLEGAL.indexOf(part.charAt(i)) >= 0) {
					return false;
				}
			}
		}
		return true;
	}

	private static void extract(final RandomAccessFile in, final List<Entry> entries, final File folder)
			throws IOException {
		final Path root = folder.toPath().toAbsolutePath().normalize();
		Files.createDirectories(root);
		final byte[] buffer = new byte[64 * 1024];
		for (final Entry entry : entries) {
			final Path target = root.resolve(entry.name.replace('\\', File.separatorChar)).normalize();
			if (!target.startsWith(root)) {
				throw new IOException("A file of the map lies outside its folder: " + entry.name);
			}
			Files.createDirectories(target.getParent());
			in.seek(entry.start);
			long left = entry.length;
			try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(target))) {
				while (left > 0) {
					final int read = in.read(buffer, 0, (int) Math.min(buffer.length, left));
					if (read < 0) {
						throw new EOFException(entry.name);
					}
					out.write(buffer, 0, read);
					left -= read;
				}
			}
		}
	}

	private static void deleteTree(final File root) throws IOException {
		if (!root.exists()) {
			return;
		}
		try (Stream<Path> walk = Files.walk(root.toPath())) {
			final List<Path> paths = new ArrayList<>();
			walk.forEach(paths::add);
			paths.sort(Comparator.reverseOrder());
			for (final Path path : paths) {
				Files.delete(path);
			}
		}
	}
}
