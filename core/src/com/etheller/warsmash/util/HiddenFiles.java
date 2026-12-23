package com.etheller.warsmash.util;

/**
 * Files other programs keep beside the player's: Android's half-copied (.pending-) and deleted (.trashed-) files and
 * the attributes macOS writes on foreign disks (._). They end like the file they belong to and are none of the
 * player's, whose own names may begin with a dot too.
 */
public final class HiddenFiles {
	private static final String[] PREFIXES = { "._", ".pending-", ".trashed-" };

	private HiddenFiles() {
	}

	/** Whether the file of a path, by either separator, is a hidden one; its folders do not count. */
	public static boolean isHidden(final String path) {
		final int name = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\')) + 1;
		for (final String prefix : PREFIXES) {
			if (path.startsWith(prefix, name)) {
				return true;
			}
		}
		return false;
	}
}
