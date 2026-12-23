package com.etheller.warsmash.util;

import java.io.File;

/**
 * Finds a file by its name as the original game does, whose file system does not tell upper from lower case. The
 * shared storage of a phone does not either; its private storage and a Linux disk do.
 */
public final class StoredName {
	private StoredName() {
	}

	/**
	 * The path below the folder as it is on the disk: a part that is not there as it is spelled is taken as one there
	 * that differs in case alone, and a part that is not there at all stays as it is.
	 *
	 * @param path separated by /
	 */
	public static String of(final File folder, final String path) {
		if (new File(folder, path).exists()) {
			return path;
		}
		final StringBuilder stored = new StringBuilder();
		File at = folder;
		for (final String part : path.split("/")) {
			String name = part;
			if (!new File(at, part).exists()) {
				final String[] listed = at.list();
				String found = null;
				if (listed != null) {
					for (final String other : listed) {
						// The first by name, not by the order of the folder.
						if (other.equalsIgnoreCase(part) && ((found == null) || (other.compareTo(found) < 0))) {
							found = other;
						}
					}
				}
				if (found != null) {
					name = found;
				}
			}
			stored.append(stored.length() == 0 ? "" : "/").append(name);
			at = new File(at, name);
		}
		return stored.toString();
	}
}
