package com.etheller.warsmash.launcher;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.channels.Channels;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.nikoltu.w3prep.FolderAccess;

/**
 * The game version of Classic data that names none, read from the version history the game ships ("patch-tft.txt",
 * "patch-roc.txt"): its newest "Patch 1.21b" heading, or the like in another language. The history ends with 1.26, so a game of 1.27 or later is shown as
 * "1.26+" rather than as a version it is not.
 */
public final class PatchNotesVersion {
	/**
	 * A line of nothing but one word and a version. The word is the language's own: it begins with a capital or, in
	 * whatever encoding, with a letter beyond ASCII, which prose broken before "patch 1.03" does not.
	 */
	private static final Pattern HEADING = Pattern
			.compile("^[A-Z\\x80-\\xFF][^\\s\\d.,:;()]*[ \\t\\xA0]+(1\\.(\\d+)([a-z]?))\\s*$");
	private static final int LAST_NOTED_MINOR = 26;
	private static final Pattern VERSION = Pattern.compile("^(1\\.(\\d+)([a-z]?))$");

	private PatchNotesVersion() {
	}

	private static String[] files() {
		return new String[] { "patch-tft.txt", "patch-roc.txt" };
	}

	/** Whether the file name is one of the history files. */
	public static boolean isNotes(final String name) {
		for (final String file : files()) {
			if (file.equalsIgnoreCase(name)) {
				return true;
			}
		}
		return false;
	}

	/** Whether the text of a manifest says nothing about the version. */
	public static boolean isUnknown(final String version) {
		return (version == null) || version.isEmpty() || "unknown".equalsIgnoreCase(version);
	}

	/** The newest version a history names, or the best of {@code best} and it; empty when it names none. */
	public static String newest(final InputStream notes, final String best) throws IOException {
		int bestMinor = -1;
		String bestSuffix = "";
		String bestText = best == null ? "" : best;
		final Matcher known = VERSION.matcher(bestText);
		if (known.matches()) {
			bestMinor = Integer.parseInt(known.group(2));
			bestSuffix = known.group(3);
		}
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(notes, StandardCharsets.ISO_8859_1))) {
			for (String line = reader.readLine(); line != null; line = reader.readLine()) {
				final Matcher matcher = HEADING.matcher(line);
				if (!matcher.matches()) {
					continue;
				}
				final int minor = Integer.parseInt(matcher.group(2));
				final String suffix = matcher.group(3);
				if ((minor > bestMinor) || ((minor == bestMinor) && (suffix.compareTo(bestSuffix) > 0))) {
					bestMinor = minor;
					bestSuffix = suffix;
					bestText = matcher.group(1);
				}
			}
		}
		return bestText;
	}

	/** The text shown for a newest heading: the last history ends at 1.26, later games carry it unchanged. */
	public static String shown(final String newest) {
		final Matcher matcher = HEADING.matcher("Patch " + (newest == null ? "" : newest));
		if (matcher.matches() && (Integer.parseInt(matcher.group(2)) >= LAST_NOTED_MINOR)) {
			return "1." + LAST_NOTED_MINOR + "+";
		}
		return newest == null ? "" : newest;
	}

	/** The history files of an install folder: the ones a package carries, and the "Patch.txt" an old install has. */
	private static String[] installFiles() {
		return new String[] { "patch-tft.txt", "patch-roc.txt", "patch.txt" };
	}

	/** The version a game folder read through the folder access layer names; empty when it has none. */
	public static String ofInstall(final FolderAccess folder) {
		String best = "";
		for (final String name : installFiles()) {
			try {
				final FolderAccess.Child child = folder.child(name);
				if ((child == null) || child.isFolder()) {
					continue;
				}
				try (InputStream in = Channels.newInputStream(folder.open(child.getName()))) {
					best = newest(in, best);
				}
			}
			catch (final IOException | RuntimeException e) {
				// An unreadable history says nothing; the version stays unknown.
			}
		}
		return shown(best);
	}

	/** The version a folder's history files name; empty when it has none. */
	public static String ofFolder(final File folder) {
		String best = "";
		for (final String name : files()) {
			final File file = new File(folder, name);
			if (file.isFile()) {
				try (InputStream in = new FileInputStream(file)) {
					best = newest(in, best);
				}
				catch (final IOException e) {
					// An unreadable history says nothing; the version stays unknown.
				}
			}
		}
		return shown(best);
	}
}
