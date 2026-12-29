package com.etheller.warsmash.parsers.jass;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.launcher.StorageRoot;
import com.etheller.warsmash.util.KeptFile;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.StoredName;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;

/**
 * The files a map writes with PreloadGenEnd and reads back with Preloader (its save codes). They live in the folder of
 * the player's own files, so that the player sees them and an uninstall does not take them.
 */
public final class PreloadFiles {
	public static final String FOLDER = "CustomMapData";

	/** What the scripts wrote and the disk does not have yet, by the file. */
	private static final Map<String, byte[]> UNWRITTEN = new ConcurrentHashMap<>();

	private PreloadFiles() {
	}

	/** The game runs only files of these two endings. */
	static boolean isPreloadName(final String name) {
		final String lower = name.toLowerCase(Locale.ROOT);
		return lower.endsWith(".pld") || lower.endsWith(".txt");
	}

	/** The path below the preload folder that a name stands for, or null when the name leaves the folder. */
	public static String path(final String name) {
		if (name == null) {
			return null;
		}
		final String path = name.replace('\\', '/');
		if (path.startsWith("/") || path.contains(":")) {
			return null;
		}
		for (final String part : path.split("/", -1)) {
			if (part.isEmpty() || "..".equals(part) || ".".equals(part)) {
				return null;
			}
		}
		return path;
	}

	/** The file a name given to PreloadGenEnd or Preloader stands for, or null when it is not a name inside the folder. */
	public static FileHandle file(final String name) {
		final String path = path(name);
		return path == null ? null : stored(path);
	}

	private static FileHandle stored(final String path) {
		return StorageRoot.local(FOLDER + "/" + StoredName.of(StorageRoot.local(FOLDER).file(), path));
	}

	/**
	 * Some maps write dozens of files at once, and each waits for the disk, and maybe for another program. A script
	 * reads what it wrote also before it is in the file, and when it never gets there.
	 *
	 * @return false when the name leaves the folder
	 */
	static boolean writeInBackground(final String name, final String text) {
		final String path = path(name);
		if (path == null) {
			return false;
		}
		final byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
		final String key = key(path);
		UNWRITTEN.put(key, bytes);
		CSaveStorage.writeSmallInBackground(() -> {
			try {
				write(stored(path).file(), text);
				UNWRITTEN.remove(key, bytes);
			}
			catch (final IOException e) {
				Log.error("PreloadGenEnd(\"" + name + "\") failed!");
				Log.error(e);
			}
		});
		return true;
	}

	/** Names are found in any case, as on the original's disks. */
	private static String key(final String path) {
		return stored("").file().getAbsolutePath() + "/" + path.toLowerCase(Locale.ROOT);
	}

	/** Replaces the file whole: it is a player's save code, and the one before must outlive a full disk. */
	static void write(final File file, final String text) throws IOException {
		KeptFile.writeText(file, text.getBytes(StandardCharsets.UTF_8));
	}

	/**
	 * The path of the existing file Preloader reads for a name: the file the same name wrote, else, for a name that starts with the
	 * folder's own name, the file below the folder (the form in which the working folder was a data source).
	 */
	private static String existing(final String name) {
		final String path = path(name);
		if (path == null) {
			return null;
		}
		if (isThere(path)) {
			return path;
		}
		final String inside = withoutFolder(path);
		return (inside != null) && isThere(inside) ? inside : null;
	}

	private static boolean isThere(final String path) {
		if (UNWRITTEN.containsKey(key(path))) {
			return true;
		}
		final FileHandle file = stored(path);
		return file.exists() && !file.isDirectory();
	}

	/** The path without a leading folder name, or null when it has none. */
	static String withoutFolder(final String path) {
		final int length = FOLDER.length();
		return path.regionMatches(true, 0, FOLDER + "/", 0, length + 1) && (path.length() > (length + 1))
				? path.substring(length + 1) : null;
	}

	public static boolean exists(final String name) {
		return existing(name) != null;
	}

	/**
	 * The bytes of the player's own file a script reads (a map's save codes), or null when the game data have the file
	 * or nobody has. A replay reads the file the recording player had.
	 */
	static byte[] playersFile(final DataSource dataSource, final War3MapViewer viewer, final String name) {
		return dataSource.graphicsIndependent().has(name) ? null : viewer.replayedLocalFile(read(name));
	}

	/** The bytes of the file a name stands for, or null when there is none. */
	public static byte[] read(final String name) {
		final String path = existing(name);
		if (path == null) {
			return null;
		}
		final byte[] unwritten = UNWRITTEN.get(key(path));
		return unwritten != null ? unwritten : KeptFile.readText(stored(path).file());
	}
}
