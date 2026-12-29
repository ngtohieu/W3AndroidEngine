package com.etheller.warsmash.launcher;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.w3x.War3Map;

/**
 * Finds the file of a map that is named by a path of the device storage rather than by a path of the game data: the
 * -loadfile argument, a map of a shared folder.
 */
public final class MapFiles {
	private static String[] externalRoots() {
		return new String[] { "/sdcard/", "/storage/emulated/0/", "/storage/self/primary/", "/mnt/sdcard/",
				"/mnt/user/0/primary/" };
	}

	/** The folders beside the app's caches that maps of the game data are extracted to; emptied between runs. */
	private static String[] extractFolders() {
		return new String[] { "/warsmash-casc/", "/rmsextract/" };
	}

	private MapFiles() {
	}

	/**
	 * A map's path to be remembered in a replay, a save or a match: a copy extracted from the game data is gone after
	 * the next start, so it is named as the game data name it; any other path stays as it is.
	 */
	public static String dataName(final String path) {
		if (path == null) {
			return null;
		}
		final String file = path.replace('\\', '/');
		final String lower = file.toLowerCase(Locale.ROOT);
		for (final String folder : extractFolders()) {
			final int at = lower.lastIndexOf(folder);
			if (at < 0) {
				continue;
			}
			int start = at + folder.length();
			// The storage's own folders stand before the name: war3.w3mod/_locales/enus.w3mod/maps/...
			for (final String storage : new String[] { ".w3mod/", ".mpq/" }) {
				final int end = lower.lastIndexOf(storage);
				if (end >= start) {
					start = end + storage.length();
				}
			}
			if (lower.endsWith(".w3m") || lower.endsWith(".w3x")) {
				return file.substring(start).replace('/', '\\');
			}
		}
		return path;
	}

	/** Whether the path names a file of the device rather than of the game data. */
	public static boolean isAbsolute(final String path) {
		return (path != null) && (path.startsWith("/") || path.startsWith("file:/") || new File(path).isAbsolute());
	}

	/** Whether the path is one of a file system, this device's or another's (a drive letter), not of the game data. */
	public static boolean isPlaceOnADevice(final String path) {
		return isAbsolute(path) || ((path != null) && path.matches("[A-Za-z]:[\\\\/].*"));
	}

	/** The maps of the game data, archives and folders, with the file name of this path; in the order of their paths. */
	public static Collection<String> sameNamed(final DataSource data, final String path) {
		final String folded = path.replace('/', '\\');
		final String name = folded.substring(folded.lastIndexOf('\\') + 1);
		final Set<String> found = new TreeSet<>();
		if (name.isEmpty()) {
			return found;
		}
		found.addAll(data.getListfile(DataSource.PathFilter.endingWith(name)));
		found.addAll(War3Map.unpackedMaps(data));
		found.removeIf(map -> {
			final int start = map.length() - name.length();
			return (start < 0) || !map.regionMatches(true, start, name, 0, name.length())
					|| ((start > 0) && !DataSource.isSeparator(map.charAt(start - 1)));
		});
		return found;
	}

	/** The map file the path names, or null when none of the names the storage goes by has one. */
	public static File find(final String path) {
		for (final String candidate : candidates(path)) {
			final File file = new File(candidate);
			if (file.exists()) {
				return file;
			}
		}
		return null;
	}

	/** Why {@link #find} found nothing, for the log: a missing file and a folder the app may not read look alike. */
	public static String describeMissing(final String path) {
		final File file = new File(candidates(path).get(0));
		final File parent = file.getParentFile();
		final boolean folderExists = (parent != null) && parent.exists();
		final boolean folderReadable = (parent != null) && parent.canRead();
		return "No map file " + file + " (folder exists " + folderExists + ", readable " + folderReadable
				+ "); on Android the shared storage needs All files access";
	}

	static List<String> candidates(final String path) {
		final List<String> found = new ArrayList<>();
		String name = path.trim();
		if (name.startsWith("file://")) {
			name = name.substring("file://".length());
		}
		else if (name.startsWith("file:/")) {
			name = name.substring("file:".length());
		}
		found.add(name);
		final String[] roots = externalRoots();
		for (final String root : roots) {
			if (name.startsWith(root)) {
				for (final String other : roots) {
					if (!other.equals(root)) {
						found.add(other + name.substring(root.length()));
					}
				}
				break;
			}
		}
		return found;
	}
}
