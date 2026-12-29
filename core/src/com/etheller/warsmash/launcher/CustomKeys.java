package com.etheller.warsmash.launcher;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import com.badlogic.gdx.Gdx;
import com.etheller.warsmash.util.KeptFile;
import com.etheller.warsmash.util.ProgramLock;
import com.etheller.warsmash.util.SafeParse;

/**
 * The player's own hotkeys, in the game's CustomKeys.txt format: sections by rawcode or command name with the fields
 * Hotkey, Researchhotkey (Learn) and Unhotkey (turn off). Only the keys the player changed are written, into the file
 * as it is; they are laid over the game data. The grid layout gives each command the key of its button's place
 * (Q W E R / A S D F / Z X C V) unless the player set one.
 */
public final class CustomKeys {
	public static final String FILE = "CustomKeys.txt";
	/** In the engine's preferences: "grid" for the grid layout, else the keys of the game data. */
	public static final String KEY_LAYOUT = "hotkeyLayout";
	public static final String LAYOUT_GRID = "grid";
	private static final String LAYOUT_CLASSIC = "classic";
	public static final String LAYOUT_FILE = "CustomKeys.layout";
	public static final String HOTKEY = "Hotkey";
	public static final String RESEARCH = "Researchhotkey";
	public static final String OFF = "Unhotkey";
	private static final String[] GRID = { "QWER", "ASDF", "ZXCV" };
	private static final String KEY_COLOUR = "|cffffcc00";
	/** Tells a file whose last keys the player took out by hand from one that was cut off there. */
	private static final String END = "// End";

	private final Map<String, Map<String, String>> sections = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
	/** What was set, or taken away with null, since the keys were last written. */
	private final Map<String, Map<String, String>> changes = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
	/** All keys of the file go before the changes. */
	private boolean cleared;
	private static volatile File earlier;
	private static volatile File twin;
	private boolean grid;

	public CustomKeys(final boolean grid) {
		this.grid = grid;
	}

	/**
	 * Where the player's file is: beside the engine, or in the preferences folder a run was given instead, so that
	 * automated runs never take the player's own keys.
	 */
	public static File playerFile() {
		return playerFile(Gdx.files.local(FILE).file());
	}

	/**
	 * @param ownFolderFile the file in the application's own storage, which the keys are kept in unless the platform
	 *                      named a folder for the player's files; there they lie beside the profiles
	 */
	public static File playerFile(final File ownFolderFile) {
		final String preferences = System.getProperty("warsmash.prefs");
		if ((preferences != null) && !preferences.isEmpty()) {
			return new File(preferences, FILE);
		}
		final File root = StorageRoot.root();
		return root == null ? ownFolderFile : new File(root, FILE);
	}

	/** The file that keeps the layout beside the keys, so that both stay where the player's files are. */
	public static File layoutFile(final File keysFile) {
		return new File(keysFile.getAbsoluteFile().getParentFile(), LAYOUT_FILE);
	}

	/**
	 * Whether the grid layout is chosen: the layout file beside the keys, else the engine's preference of an earlier
	 * version, which is then copied to the file.
	 *
	 * @param preference the value of {@link #KEY_LAYOUT} in the engine's preferences, empty when it was never set
	 */
	public static boolean gridLayout(final File keysFile, final String preference) {
		final File file = layoutFile(keysFile);
		if (file.isFile()) {
			final String layout = new String(KeptFile.readText(file, CustomKeys::isLayout), StandardCharsets.UTF_8).trim();
			if (LAYOUT_GRID.equals(layout) || LAYOUT_CLASSIC.equals(layout)) {
				return LAYOUT_GRID.equals(layout);
			}
		}
		else if ((preference != null) && !preference.isEmpty()) {
			writeLayout(keysFile, LAYOUT_GRID.equals(preference));
		}
		return LAYOUT_GRID.equals(preference);
	}

	private static boolean isLayout(final byte[] text) {
		final String layout = new String(text, StandardCharsets.UTF_8).trim();
		return LAYOUT_GRID.equals(layout) || LAYOUT_CLASSIC.equals(layout);
	}

	/** Keeps the layout beside the keys; false when the file cannot be written. */
	public static boolean writeLayout(final File keysFile, final boolean grid) {
		final File file = layoutFile(keysFile);
		try {
			KeptFile.writeText(file, (grid ? LAYOUT_GRID : LAYOUT_CLASSIC).getBytes(StandardCharsets.UTF_8),
					CustomKeys::isLayout);
			followWith(keysFile);
			return true;
		}
		catch (final IOException e) {
			LauncherLog.w("Unable to write " + file, e);
			return false;
		}
	}

	/**
	 * The file an earlier version kept the keys in, read while the file in the player's folder is not there and the
	 * copy could not be made; null when the keys were copied or never were in the application's own storage.
	 */
	public static void setEarlierFile(final File file) {
		earlier = file;
	}

	/**
	 * A second place of the keys that is kept like the one written: the application's own storage while the keys are in
	 * the player's folder, so that no older keys are found there once the folder is left. Null for none.
	 */
	public static void setTwinFile(final File file) {
		twin = file;
	}

	/** A copy the twin cannot take costs no key: the file written is the one that is read. */
	private static void followWith(final File written) {
		final File follower = twin;
		if ((follower != null) && !follower.getAbsoluteFile().equals(written.getAbsoluteFile())) {
			try {
				replaceText(written, follower);
				replaceText(layoutFile(written), layoutFile(follower));
			}
			catch (final IOException e) {
				LauncherLog.w("Unable to write " + follower, e);
			}
		}
	}

	/**
	 * Makes the keys and the layout of one folder those of another, a missing file included: the keys were reset there.
	 * What is replaced or removed is first kept in the conflicts folder.
	 *
	 * @return false when not all of it could be done; nothing is lost then
	 */
	public static boolean takeOver(final File from, final File to, final File conflicts) {
		boolean ok = takeOverText(from, to, new File(conflicts, FILE));
		ok &= takeOverText(layoutFile(from), layoutFile(to), new File(conflicts, LAYOUT_FILE));
		return ok;
	}

	private static boolean takeOverText(final File from, final File to, final File apart) {
		if (to.isFile() && !Arrays.equals(KeptFile.readText(to), KeptFile.readText(from))
				&& !ProfileStorage.copyOne(to, apart, apart).ok()) {
			return false;
		}
		try {
			replaceText(from, to);
			return true;
		}
		catch (final IOException e) {
			LauncherLog.w("Unable to write " + to, e);
			return false;
		}
	}

	private static void replaceText(final File from, final File to) throws IOException {
		final byte[] bytes = KeptFile.readText(from);
		if (bytes == null) {
			if (to.isFile() && !KeptFile.deleteText(to)) {
				throw new IOException("Unable to delete " + to);
			}
		}
		else if (!Arrays.equals(bytes, KeptFile.readText(to))) {
			KeptFile.writeText(to, bytes);
		}
	}

	private static File source(final File file) {
		return (file != null) && !file.isFile() && (earlier != null) && earlier.isFile() ? earlier : file;
	}

	/** The player's file, or no keys of their own when there is none. */
	public static CustomKeys read(final File file, final boolean grid) {
		final CustomKeys keys = new CustomKeys(grid);
		final File source = source(file);
		if ((source != null) && source.isFile()) {
			keys.take(new CustomKeysText(bytesOf(source)));
		}
		return keys;
	}

	private static byte[] bytesOf(final File file) {
		final byte[] bytes = KeptFile.readText(file);
		return bytes == null ? new byte[0] : bytes;
	}

	private void take(final CustomKeysText text) {
		text.read((section, field, key) -> this.sections
				.computeIfAbsent(section, name -> new TreeMap<>(String.CASE_INSENSITIVE_ORDER)).put(field, key));
	}

	/**
	 * Writes the keys changed since the last time into the file as it is now, which another program can have changed
	 * meanwhile; everything else in it stays. With nothing left the file is removed.
	 */
	public void write(final File file) throws IOException {
		// Held from reading to writing, so that no key another program sets between them is lost.
		try (ProgramLock lock = KeptFile.lock(file)) {
			final CustomKeysText text = new CustomKeysText(bytesOf(source(file)));
			text.removeLine(END);
			if (this.cleared) {
				text.removeAll();
			}
			text.apply(this.changes);
			// Without the empty file the keys of the earlier one would come back.
			if (text.isEmpty() && ((earlier == null) || !earlier.isFile())) {
				if (!KeptFile.deleteText(file)) {
					throw new IOException("Unable to delete " + file);
				}
			}
			else {
				text.addLine(END);
				KeptFile.writeText(file, text.bytes());
			}
			this.cleared = false;
			this.changes.clear();
			this.sections.clear();
			take(text);
			followWith(file);
		}
	}

	private static String canonical(final String field) {
		return RESEARCH.equalsIgnoreCase(field) ? RESEARCH : OFF.equalsIgnoreCase(field) ? OFF : HOTKEY;
	}

	public boolean grid() {
		return this.grid;
	}

	public void setGrid(final boolean grid) {
		this.grid = grid;
	}

	public boolean isEmpty() {
		return this.sections.isEmpty();
	}

	/** The player's own key of a command, or null. */
	public String own(final String section, final String field) {
		final Map<String, String> fields = this.sections.get(section);
		return fields == null ? null : fields.get(canonical(field));
	}

	public void set(final String section, final String field, final String key) {
		this.sections.computeIfAbsent(section, name -> new TreeMap<>(String.CASE_INSENSITIVE_ORDER))
				.put(canonical(field), key);
		change(section, field, key);
	}

	private void change(final String section, final String field, final String key) {
		this.changes.computeIfAbsent(section, name -> new TreeMap<>()).put(canonical(field), key);
	}

	public void remove(final String section, final String field) {
		final Map<String, String> fields = this.sections.get(section);
		if (fields != null) {
			fields.remove(canonical(field));
			if (fields.isEmpty()) {
				this.sections.remove(section);
			}
		}
		change(section, field, null);
	}

	/** Takes all keys away, also those another program sets until this is written. */
	public void clear() {
		this.sections.clear();
		this.changes.clear();
		this.cleared = true;
	}

	/** Whether the player set a key of their own for the command. */
	public boolean isOwn(final String section, final String field) {
		return own(section, field) != null;
	}

	/**
	 * The key a command uses: the player's own, else in the grid layout the key of its button's place, else the game
	 * data's. Escape and keys of buttons outside the card stay as they are.
	 */
	public String key(final String section, final String field, final String dataKey, final int x, final int y) {
		final String own = section == null ? null : own(section, field);
		return own != null ? own : defaultKey(dataKey, x, y);
	}

	/** The key a command has without a key of the player's own: its place's key in the grid layout, else the data's. */
	public String defaultKey(final String dataKey, final int x, final int y) {
		if (this.grid && (dataKey != null) && !dataKey.isEmpty() && !keyCode(dataKey)) {
			final String place = gridKey(x, y);
			if (place != null) {
				return place;
			}
		}
		return dataKey;
	}

	/** The key of a command card place in the grid layout, or null outside the card. */
	public static String gridKey(final int x, final int y) {
		if ((y < 0) || (y >= GRID.length) || (x < 0) || (x >= GRID[y].length())) {
			return null;
		}
		return String.valueOf(GRID[y].charAt(x));
	}

	/** A key given by its number, as the game data gives Escape (512, or 27 in later data). */
	private static boolean keyCode(final String key) {
		if (key.length() < 2) {
			return false;
		}
		for (int i = 0; i < key.length(); i++) {
			if (!Character.isDigit(key.charAt(i))) {
				return false;
			}
		}
		return true;
	}

	/** How a key is shown: Escape by name, letters as capitals. */
	public static String shown(final String key) {
		if ((key == null) || key.isEmpty()) {
			return "";
		}
		if (keyCode(key)) {
			final int code = SafeParse.parseInt(key, 0);
			// A number that is no character is no key, in the game too.
			return (code <= 0) || (code > Character.MAX_VALUE) ? "" : (code == 512) || (code == 27) ? "ESC" : String.valueOf((char) code).toUpperCase(Locale.ROOT);
		}
		return key.substring(0, 1).toUpperCase(Locale.ROOT);
	}

	/** The place of the code in the text, whatever its case; a text in lower case can be longer than the text itself. */
	private static int indexOf(final String text, final String code, final int from) {
		for (int i = from; i <= (text.length() - code.length()); i++) {
			if (text.regionMatches(true, i, code, 0, code.length())) {
				return i;
			}
		}
		return -1;
	}

	/** Translated titles can have the brackets around the key in full width. */
	private static boolean isBracket(final char c, final char plain, final char fullWidth) {
		return (c == plain) || (c == fullWidth);
	}

	/**
	 * A tooltip title with the command's key in it changed: the coloured key in brackets, "(|cffffcc00T|r)", gets the
	 * new key; a coloured letter inside the name, the older way, loses its colour and the new key follows the name in
	 * brackets. Other coloured parts, such as the level, stay.
	 */
	public static String retip(final String tip, final String dataKey, final String key) {
		if ((tip == null) || tip.isEmpty() || (key == null) || key.isEmpty() || shown(key).equals(shown(dataKey))) {
			return tip;
		}
		final String old = shown(dataKey);
		final String marker = KEY_COLOUR;
		int at = indexOf(tip, marker, 0);
		while (at >= 0) {
			final int start = at + marker.length();
			final int end = indexOf(tip, "|r", start);
			if (end < 0) {
				break;
			}
			final String coloured = tip.substring(start, end);
			if (!old.isEmpty() && coloured.equalsIgnoreCase(old)) {
				final boolean bracketed = (at > 0) && ((end + 2) < tip.length())
						&& isBracket(tip.charAt(at - 1), '(', '\uFF08')
						&& isBracket(tip.charAt(end + 2), ')', '\uFF09');
				if (bracketed) {
					return tip.substring(0, start) + shown(key) + tip.substring(end);
				}
				final String plain = tip.substring(0, at) + coloured + tip.substring(end + 2);
				final int level = plain.indexOf(" - [");
				final int cut = level >= 0 ? level : plain.length();
				return plain.substring(0, cut) + " (" + marker + shown(key) + "|r)" + plain.substring(cut);
			}
			at = indexOf(tip, marker, end);
		}
		return tip;
	}

	/**
	 * A tooltip title with its key: titles of later game data name no key, and the game shows it after the name, as
	 * "Holy Light (|cffffcc00T|r) - [Level 1]"; titles that mark their key keep their own.
	 */
	public static String titled(final String tip, final String dataKey, final String key) {
		if ((tip == null) || tip.isEmpty() || (key == null) || key.isEmpty()) {
			return tip;
		}
		final String old = shown(dataKey);
		int at = indexOf(tip, KEY_COLOUR, 0);
		while (at >= 0) {
			final int start = at + KEY_COLOUR.length();
			final int end = indexOf(tip, "|r", start);
			if (end < 0) {
				break;
			}
			if (tip.substring(start, end).equalsIgnoreCase(old)) {
				return retip(tip, dataKey, key);
			}
			at = indexOf(tip, KEY_COLOUR, end);
		}
		final int level = tip.indexOf(" - [");
		final int cut = level >= 0 ? level : tip.length();
		return tip.substring(0, cut) + " (" + KEY_COLOUR + shown(key) + "|r)" + tip.substring(cut);
	}
}
