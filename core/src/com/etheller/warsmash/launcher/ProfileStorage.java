package com.etheller.warsmash.launcher;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.etheller.warsmash.parsers.jass.PreloadFiles;
import com.etheller.warsmash.util.AtomicFileWrite;

/**
 * Where the profiles of a player are kept so that they outlive the application: a folder of its own in the shared
 * storage, and the copying that moves the profiles there without ever losing a file.
 */
public final class ProfileStorage {
	/** The folder below the shared storage, with Save, Replay and the manifest of the profile list. */
	public static final String SHARED_PATH = "WC3-Android/Profiles";
	public static final String CONFLICTS = "Conflicts";
	/** The folders of the engine's own storage that go with the profiles (CustomMapData holds the maps' save codes). */
	public static final String[] FOLDERS = { "Save", "Replay", PreloadFiles.FOLDER };
	private static final String PART = ".part";
	private static final int FAILED = 0;
	private static final int COPIED = 1;
	private static final int SAME = 2;
	/** One copy at a time: two runs over the same files would share the temporary name and race on the final move. */
	private static final Object COPY_LOCK = new Object();

	private ProfileStorage() {
	}

	public static File sharedFolder(final File sharedStorage) {
		return new File(sharedStorage, SHARED_PATH);
	}

	/**
	 * The folder the engine's player files go to: the shared one when the player wants it and it can be used, else
	 * null for the application's own storage.
	 */
	public static File choose(final boolean wanted, final File sharedFolder, final boolean usable) {
		return wanted && usable && (sharedFolder != null) ? sharedFolder : null;
	}

	/** Whether files can be made in the folder (made if need be). */
	public static boolean writable(final File folder) {
		if ((folder == null) || (!folder.isDirectory() && !folder.mkdirs())) {
			return false;
		}
		final File probe = new File(folder, ".probe");
		try {
			Files.write(probe.toPath(), new byte[] { 1 });
			return probe.delete() || !probe.exists();
		}
		catch (final IOException | RuntimeException e) {
			return false;
		}
	}

	/** Whether any profile folder under the root holds a file, that is, whether a copy has anything to move. */
	public static boolean hasFiles(final File root) {
		for (final String name : FOLDERS) {
			if (anyFile(new File(root, name))) {
				return true;
			}
		}
		return false;
	}

	private static boolean anyFile(final File file) {
		if (file.isFile()) {
			return true;
		}
		final File[] children = file.listFiles();
		if (children != null) {
			for (final File child : children) {
				if (anyFile(child)) {
					return true;
				}
			}
		}
		return false;
	}

	/** What a copy did. */
	public static final class Result {
		public int copied;
		public int skipped;
		public int conflicts;
		public final List<String> failed = new ArrayList<>();
		public final List<String> unverified = new ArrayList<>();

		public boolean ok() {
			return this.failed.isEmpty() && this.unverified.isEmpty();
		}
	}

	/**
	 * Copies the tree below one folder into another. Nothing at the target is overwritten and nothing at the source is
	 * deleted: a file that is not there is copied (through a temporary name, so that an interrupted copy leaves no
	 * half file), an identical one is left, and a different one is kept in the conflicts folder. Running it again
	 * continues where an interrupted run stopped. Every source file is compared with its copy at the end.
	 *
	 * @param conflicts where files that differ from the target's go
	 */
	public static Result copyTree(final File from, final File to, final File conflicts) {
		final Result result = new Result();
		if (!from.isDirectory()) {
			return result;
		}
		synchronized (COPY_LOCK) {
			copy(from, to, conflicts, result);
			verify(from, to, conflicts, result);
			pruneEmpty(conflicts);
		}
		return result;
	}

	/**
	 * Copies one file the way {@link #copyTree} copies a folder's files: a missing target is made, an equal one is
	 * left, a different one stays and the source is kept apart in the conflicts file. The source is never touched.
	 */
	public static Result copyOne(final File from, final File to, final File conflict) {
		final Result result = new Result();
		if (!from.isFile()) {
			return result;
		}
		synchronized (COPY_LOCK) {
			if (!to.exists()) {
				AtomicFileWrite.sweep(to, PART);
				count(copyFile(from, to), from, result, false);
			}
			else if (to.isFile() && sameContent(from, to)) {
				result.skipped++;
			}
			else {
				final File other = conflictFor(from, conflict);
				if (sameContent(from, other)) {
					result.skipped++;
				}
				else {
					count(copyFile(from, other), from, result, true);
				}
			}
			pruneEmpty(conflict.getParentFile());
		}
		return result;
	}

	private static void count(final int outcome, final File from, final Result result, final boolean apart) {
		if (outcome == FAILED) {
			result.failed.add(from.getPath());
		}
		else if (outcome == SAME) {
			result.skipped++;
		}
		else if (apart) {
			result.conflicts++;
		}
		else {
			result.copied++;
		}
	}

	/**
	 * Where a source that differs from its target is kept apart: the conflicts name itself, or the first of its numbered
	 * variants that is free or already holds this very file, so that an earlier different copy is never overwritten.
	 */
	private static File conflictFor(final File child, final File other) {
		File candidate = other;
		for (int i = 1; candidate.exists() && !sameContent(child, candidate) && i < 1000; i++) {
			candidate = new File(other.getPath() + "." + i);
		}
		return candidate;
	}

	private static boolean keptApart(final File child, final File other) {
		if (sameContent(child, other)) {
			return true;
		}
		for (int i = 1; i < 1000; i++) {
			final File candidate = new File(other.getPath() + "." + i);
			if (!candidate.exists()) {
				return false;
			}
			if (sameContent(child, candidate)) {
				return true;
			}
		}
		return false;
	}

	/** Removes the folders under this one that hold no file, and this one when nothing is left; files stay. */
	public static void pruneEmpty(final File folder) {
		final File[] children = (folder == null) ? null : folder.listFiles();
		if (children == null) {
			return;
		}
		for (final File child : children) {
			if (child.isDirectory()) {
				pruneEmpty(child);
			}
		}
		final String[] left = folder.list();
		if ((left != null) && (left.length == 0)) {
			folder.delete();
		}
	}

	private static void copy(final File from, final File to, final File conflicts, final Result result) {
		final File[] children = from.listFiles();
		if (children == null) {
			result.failed.add(from.getPath());
			return;
		}
		Arrays.sort(children);
		final List<String> names = new ArrayList<>();
		for (final File child : children) {
			names.add(child.getName());
		}
		AtomicFileWrite.sweep(to, names, PART);
		for (final File child : children) {
			final File target = new File(to, child.getName());
			final File other = new File(conflicts, child.getName());
			if (child.isDirectory()) {
				if (!target.isDirectory() && !target.mkdirs()) {
					result.failed.add(target.getPath());
					continue;
				}
				copy(child, target, other, result);
			}
			else if (child.getName().endsWith(PART)) {
				continue;
			}
			else if (!target.exists()) {
				count(copyFile(child, target), child, result, false);
			}
			else if (target.isFile() && sameContent(child, target)) {
				result.skipped++;
			}
			else if (keptApart(child, other)) {
				result.conflicts++;
			}
			else {
				count(copyFile(child, conflictFor(child, other)), child, result, true);
			}
		}
	}

	private static void verify(final File from, final File to, final File conflicts, final Result result) {
		final File[] children = from.listFiles();
		if (children == null) {
			return;
		}
		for (final File child : children) {
			final File target = new File(to, child.getName());
			final File other = new File(conflicts, child.getName());
			if (child.isDirectory()) {
				verify(child, target, other, result);
			}
			else if (!child.getName().endsWith(PART) && !sameContent(child, target) && !keptApart(child, other)) {
				result.unverified.add(child.getPath());
			}
		}
	}

	/** Copies a file that is not at the target yet; a target that turns out to hold the same bytes is not an error. */
	private static int copyFile(final File from, final File to) {
		if (to.isFile() && sameContent(from, to)) {
			return SAME;
		}
		final File part = AtomicFileWrite.temporary(to, PART);
		try {
			to.getParentFile().mkdirs();
			Files.copy(from.toPath(), part.toPath(), StandardCopyOption.REPLACE_EXISTING);
			if (part.length() != from.length()) {
				part.delete();
				return FAILED;
			}
			part.setLastModified(from.lastModified());
			try {
				Files.move(part.toPath(), to.toPath());
			}
			catch (final FileAlreadyExistsException exists) {
				part.delete();
				if (sameContent(from, to)) {
					return SAME;
				}
				throw exists;
			}
			return COPIED;
		}
		catch (final IOException | RuntimeException e) {
			part.delete();
			LauncherLog.w("Unable to copy " + from + " to " + to, e);
			return FAILED;
		}
	}

	private static boolean sameContent(final File a, final File b) {
		if (!a.isFile() || !b.isFile() || (a.length() != b.length())) {
			return false;
		}
		final byte[] first = new byte[8192];
		final byte[] second = new byte[8192];
		try (InputStream in = Files.newInputStream(a.toPath()); InputStream other = Files.newInputStream(b.toPath())) {
			while (true) {
				final int read = readFully(in, first);
				if (read != readFully(other, second)) {
					return false;
				}
				if (read <= 0) {
					return true;
				}
				for (int i = 0; i < read; i++) {
					if (first[i] != second[i]) {
						return false;
					}
				}
			}
		}
		catch (final IOException | RuntimeException e) {
			return false;
		}
	}

	private static int readFully(final InputStream in, final byte[] buffer) throws IOException {
		int total = 0;
		while (total < buffer.length) {
			final int read = in.read(buffer, total, buffer.length - total);
			if (read < 0) {
				break;
			}
			total += read;
		}
		return total;
	}

	/** Writes a file so that a reader sees the old one or the whole new one. */
	static boolean writeAtomically(final File file, final byte[] data) {
		final File part = AtomicFileWrite.temporary(file, PART);
		try {
			file.getParentFile().mkdirs();
			AtomicFileWrite.sweep(file, PART);
			try (FileOutputStream out = new FileOutputStream(part)) {
				out.write(data);
				out.getFD().sync();
			}
		}
		catch (final IOException | RuntimeException e) {
			part.delete();
			LauncherLog.w("Unable to write " + file, e);
			return false;
		}
		try {
			Files.move(part.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING,
					StandardCopyOption.ATOMIC_MOVE);
		}
		catch (final IOException | RuntimeException e) {
			try {
				Files.move(part.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
			}
			catch (final IOException | RuntimeException again) {
				part.delete();
				LauncherLog.w("Unable to write " + file, again);
				return false;
			}
		}
		return true;
	}
}
