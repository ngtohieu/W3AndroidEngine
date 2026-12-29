package com.etheller.warsmash.launcher;

import java.io.File;

/**
 * A folder of files the launcher reads again for as long as it lives, so it may not be one of the cache folder's: the
 * system empties that one while the app runs when the storage gets full.
 */
public final class KeptFolder {
	private KeptFolder() {
	}

	/**
	 * The folder of a name under the kept files. One that earlier versions left in the cache folder is moved there, or
	 * dropped where there is a kept one already or it cannot be moved, so that it takes no room twice.
	 */
	public static synchronized File of(final File kept, final File cache, final String name) {
		final File folder = new File(kept, name);
		final File old = new File(cache, name);
		if (old.exists()) {
			kept.mkdirs();
			if (folder.exists() || !old.renameTo(folder)) {
				delete(old);
			}
		}
		return folder;
	}

	private static void delete(final File file) {
		final File[] children = file.listFiles();
		if (children != null) {
			for (final File child : children) {
				delete(child);
			}
		}
		file.delete();
	}
}
