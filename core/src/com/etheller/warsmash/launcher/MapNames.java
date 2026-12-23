package com.etheller.warsmash.launcher;

import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.units.custom.WTS;

/** What the lists of maps and campaigns call an entry, and which map information is one at all. */
public final class MapNames {
	private MapNames() {
	}

	/**
	 * Whether the file is a map: its information names a player, or it has a script. A file cut short while it was
	 * copied can keep its length and hold zeros, which read as information without a name and without players; a
	 * protected map can have its information cleared the same way and still plays by its script.
	 */
	public static boolean isMap(final War3Map map, final War3MapW3i info) {
		return !info.getPlayers().isEmpty() || map.hasJassScript() || map.hasLuaScript();
	}

	/**
	 * The map's name on one line. Where that is only its file's, as on many campaign maps, or cannot be read, it is the
	 * title of its loading screen, or the file's name without one.
	 */
	public static String nameOf(final War3MapW3i info, final WTS strings, final String path) {
		final String name = shown(GameCatalog.trigStr(strings, info.getName()), path);
		final String file = MapSections.fileName(path);
		final int dot = file.lastIndexOf('.');
		if (name.equalsIgnoreCase(file) || ((dot > 0) && name.equalsIgnoreCase(file.substring(0, dot)))) {
			return shown(GameCatalog.trigStr(strings, info.getLoadingScreenTitle()), name);
		}
		return name;
	}

	/** A name on one line, or the file's name for a name nothing of which can be read. */
	public static String shown(final String name, final String path) {
		final String line = name == null ? "" : name.replaceAll("[\\t\\r\\n]+", " ").trim();
		return readable(line, path);
	}

	/** The name as it is, or the file's name for a name nothing of which can be read. */
	public static String readable(final String name, final String path) {
		return isReadable(name) ? name : MapSections.fileName(path);
	}

	private static boolean isReadable(final String name) {
		if (name.startsWith(WTS.KEY_PREFIX)) {
			// A key the map's string table does not have.
			return false;
		}
		final String text = name.replaceAll("(?i)\\|c[0-9a-f]{8}|\\|[rn]", "");
		for (int i = 0; i < text.length(); i++) {
			final char c = text.charAt(i);
			// U+FFFD stands for bytes that are no text.
			if (!Character.isWhitespace(c) && !Character.isSpaceChar(c) && !Character.isISOControl(c)
					&& (Character.getType(c) != Character.FORMAT) && (c != '\uFFFD')) {
				return true;
			}
		}
		return false;
	}
}
