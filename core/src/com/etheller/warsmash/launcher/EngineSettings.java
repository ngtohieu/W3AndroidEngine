package com.etheller.warsmash.launcher;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.GraphicsSettings;
import com.etheller.warsmash.input.touch.MouseDirection;
import com.etheller.warsmash.input.touch.ArenaSetting;
import com.etheller.warsmash.input.touch.ArenaSettings;
import com.etheller.warsmash.input.touch.ControlScheme;
import com.etheller.warsmash.input.touch.TouchHudLayout;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.input.touch.TouchSettings;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.AtomicFileWrite;
import com.etheller.warsmash.util.KeptFile;
import com.etheller.warsmash.util.ProgramLock;
import com.etheller.warsmash.util.StringBundle;

/**
 * The engine's own settings as the launcher's Options page changes them, kept where the engine reads them: the Options
 * menu values in Options.dat of the current profile (the file and format of GameOptions, below Gdx.files.local), and
 * the touch thresholds and the in-game graphics in the [Touch] and [Graphics] sections of warsmash.ini, the game
 * language in [Language] and the player's content folder in [CustomContent].
 */
public class EngineSettings {
	private static final String PART = ".part";
	private static final String TOUCH = "Touch";
	/** Every byte is a character of this set, so a text read and written with it stays as it was. */
	private static final Charset BYTES = StandardCharsets.ISO_8859_1;
	private static final String BYTE_ORDER_MARK = new String("\uFEFF".getBytes(StandardCharsets.UTF_8), BYTES);
	/** The sections the launcher writes, which a new configuration for other game data keeps. */
	private static final String[] OWN_SECTIONS = { TOUCH, GraphicsSettings.SECTION, CustomContent.SECTION,
			GameLanguage.SECTION };
	/** Those of them that go into a backup: the content folder is a place on this device. */
	private static final String[] BACKUP_SECTIONS = { TOUCH, GraphicsSettings.SECTION, GameLanguage.SECTION };

	private final File options;
	private final File ini;
	private final OptionsFile optionsFile;
	private final Map<String, Integer> values;
	/** The configuration as last read; null after a change. */
	private DataTable table;
	private GraphicsSet played;

	/**
	 * @param saves   the engine's Save folder
	 * @param profile the current profile, whose Options.dat the engine reads
	 * @param ini     the engine configuration
	 */
	public EngineSettings(final File saves, final String profile, final File ini) {
		this.options = new File(Profiles.folder(saves, profile), "Options.dat");
		this.ini = ini;
		this.optionsFile = new OptionsFile(this.options);
		this.values = this.optionsFile.read();
	}

	/** Whether the engine runs on a phone or tablet, where some defaults spare the GPU. */
	public boolean mobile() {
		return false;
	}

	/** Defaults are the engine's own, for a value the player never set. */
	public int number(final String key, final int fallback) {
		final Integer value = this.values.get(key);
		return value == null ? fallback : value;
	}

	public boolean flag(final String key, final boolean fallback) {
		final Integer value = this.values.get(key);
		return value == null ? fallback : value != 0;
	}

	public void setNumber(final String key, final int value) {
		this.values.put(key, value);
		save();
	}

	public void setFlag(final String key, final boolean value) {
		setNumber(key, value ? 1 : 0);
	}

	private void save() {
		try {
			AtomicFileWrite.sweep(this.options, PART);
			this.optionsFile.save(this.values);
		}
		catch (final IOException e) {
			LauncherLog.e("Unable to write " + this.options, e);
		}
	}

	/** A [Touch] value of warsmash.ini, or the fallback when the file leaves it out. */
	public String touch(final String key, final String fallback) {
		return iniValue(TOUCH, key, fallback);
	}

	/** Sets a [Touch] value of warsmash.ini, adding the section if the file has none. */
	public void setTouch(final String key, final String value) {
		setIniValue(TOUCH, key, value);
	}

	/** @param platformScheme what the platform plays with when the file names no scheme */
	public ControlScheme controlScheme(final ControlScheme platformScheme) {
		final String named = touch("ControlScheme", "");
		if (named.isEmpty() && "Off".equalsIgnoreCase(touch("TouchControls", ""))) {
			return ControlScheme.MOUSE_KEYBOARD;
		}
		return ControlScheme.parse(named, platformScheme);
	}

	public void setControlScheme(final ControlScheme scheme) {
		setTouch("ControlScheme", scheme.iniValue);
	}

	public TouchLayout touchLayout() {
		return TouchLayout.parse(touch("TouchLayout", ""), TouchLayout.DEFAULT, experimentalControls());
	}

	/** Whether the controls still in testing are offered ([Touch] ExperimentalControls). */
	public boolean experimentalControls() {
		return "On".equalsIgnoreCase(touch("ExperimentalControls", ""));
	}

	/** Turning them off puts a player of an experimental scheme back on Smart, so the game never starts on a hidden one. */
	public void setExperimentalControls(final boolean on) {
		setTouch("ExperimentalControls", on ? "On" : "Off");
		if (!on) {
			final TouchLayout stored = TouchLayout.parse(touch("TouchLayout", ""), TouchLayout.CLASSIC, true);
			if (stored.experimental) {
				setTouchLayout(TouchLayout.SMART);
			}
		}
	}

	public void setTouchLayout(final TouchLayout layout) {
		setTouch("TouchLayout", layout.iniValue);
	}

	/** Whether the Hero Arena scheme shows the multiboards ([Touch] ArenaMultiboard); off when the file leaves it out. */
	public boolean arenaMultiboard() {
		return "On".equalsIgnoreCase(touch("ArenaMultiboard", ""));
	}

	public void setArenaMultiboard(final boolean shown) {
		setArena(ArenaSetting.MULTIBOARD, shown ? 1 : 0);
	}

	/** The Hero Arena scheme's settings as stored, with the scheme's own behaviour for those never set. */
	public ArenaSettings arenaSettings() {
		return ArenaSettings.parse(key -> touch(key, ""));
	}

	public int arena(final ArenaSetting setting) {
		return setting.parse(touch(setting.key, ""));
	}

	public void setArena(final ArenaSetting setting, final int value) {
		setTouch(setting.key, setting.format(value));
	}

	/** How long a finger rests before moving it draws a selection box, in milliseconds. */
	public long boxHoldMs() {
		return TouchSettings.milliseconds(touch("BoxHoldMs", ""), TouchSettings.DEFAULT_BOX_HOLD_MS);
	}

	/** The game interface's size in percent, from 100 to the most the engine draws; steps of {@link TouchSettings#HUD_STEP_PERCENT}. */
	public int hudScalePercent() {
		final int percent = Math.round(TouchSettings.number(touch("HudScale", ""), 1) * 100);
		return Math.max(TouchSettings.MIN_HUD_PERCENT, Math.min(Math.round(TouchSettings.MAX_HUD_SCALE * 100), percent));
	}

	public void setHudScalePercent(final int percent) {
		setTouch("HudScale", Float.toString(percent / 100f));
	}

	/** The size of the control group buttons in percent of the usual one, never smaller than that. */
	public int groupButtonPercent() {
		return TouchSettings.groupButtonPercent(touch("GroupButtonScale", ""));
	}

	public void setGroupButtonPercent(final int percent) {
		setTouch("GroupButtonScale", Float.toString(percent / 100f));
	}

	/** Whether the captured mouse's pointer goes the other way across the screen. */
	public boolean mouseInvertedX() {
		return MouseDirection.inverted(touch(MouseDirection.INVERT_X_KEY, ""), touch(MouseDirection.KEY, ""));
	}

	/** Whether the captured mouse's pointer goes the other way up and down the screen. */
	public boolean mouseInvertedY() {
		return MouseDirection.inverted(touch(MouseDirection.INVERT_Y_KEY, ""), touch(MouseDirection.KEY, ""));
	}

	public void setMouseInverted(final boolean x, final boolean y) {
		setTouch(MouseDirection.INVERT_X_KEY, x ? "1" : "0");
		setTouch(MouseDirection.INVERT_Y_KEY, y ? "1" : "0");
	}

	public void setMouseDirection(final MouseDirection direction) {
		// The removed "upside down" direction is now the two switches, which this choice must not forget.
		setMouseInverted(mouseInvertedX(), mouseInvertedY());
		setTouch(MouseDirection.KEY, direction.name());
	}

	/** Where the touch buttons of the game interface sit, as the editor left them. */
	public TouchHudLayout touchHudLayout() {
		return TouchHudLayout.parse(touch("HudLayout", ""));
	}

	/** Stores the layout for the next game and puts it in force in this process. */
	public void setTouchHudLayout(final TouchHudLayout layout) {
		setTouch("HudLayout", layout.toIni());
		TouchHudLayout.install(layout);
	}

	/** How far from a unit a tap still takes it, in dp; 0 turns the tap magnet off. */
	public int magnetTapDp() {
		final int dp = Math.round(TouchSettings.number(touch("MagnetTapDp", ""), TouchSettings.DEFAULT_MAGNET_TAP_DP));
		return Math.max(0, Math.min(TouchSettings.MAX_MAGNET_TAP_DP, dp));
	}

	public void setMagnetTapDp(final int dp) {
		setTouch("MagnetTapDp", Integer.toString(dp));
	}

	/** The in-game graphics a game would have: those the launcher found, else those the configuration names. */
	public GraphicsSet graphicsSet() {
		return this.played != null ? this.played : GraphicsSet.fromIniName(graphics(GraphicsSettings.KEY_SET, ""));
	}

	/** For a launcher that keeps the choice itself, or knows that the game data lacks the chosen graphics. */
	public void setGraphicsSet(final GraphicsSet set) {
		this.played = set;
	}

	/** A [Graphics] value of warsmash.ini, or the fallback when the file leaves it out. */
	public String graphics(final String key, final String fallback) {
		return iniValue(GraphicsSettings.SECTION, key, fallback);
	}

	public void setGraphics(final String key, final String value) {
		setIniValue(GraphicsSettings.SECTION, key, value);
	}

	/** The game language warsmash.ini chooses, empty when it leaves the choice to the data. */
	public String language() {
		return GameLanguage.canonical(iniValue(GameLanguage.SECTION, GameLanguage.KEY_LOCALE, ""));
	}

	public void setLanguage(final String locale) {
		setIniValue(GameLanguage.SECTION, GameLanguage.KEY_LOCALE, GameLanguage.canonical(locale));
	}

	/** The player's content folder, or null when none is chosen. */
	public File customFolder() {
		return CustomContent.parse(iniValue(CustomContent.SECTION, CustomContent.KEY_FOLDER, ""));
	}

	/** Names the content folder in warsmash.ini; null leaves none. */
	public void setCustomFolder(final File folder) {
		setIniValue(CustomContent.SECTION, CustomContent.KEY_FOLDER, folder == null ? "" : folder.getAbsolutePath());
	}

	/** The value as the game reads it, comments, letter case and repeated lines included. */
	private String iniValue(final String name, final String key, final String fallback) {
		if (this.table == null) {
			this.table = readTable();
		}
		final Element section = this.table.get(name);
		if (section == null) {
			return fallback;
		}
		return section.hasField(key) || section.isBlankField(key) ? section.getField(key).trim() : fallback;
	}

	private DataTable readTable() {
		final DataTable read = new DataTable(StringBundle.EMPTY);
		try {
			final byte[] bytes = KeptFile.readEditedText(this.ini);
			if (bytes != null) {
				read.readTXT(new ByteArrayInputStream(bytes), true);
			}
		}
		catch (final IOException e) {
			LauncherLog.w("Unable to read " + this.ini, e);
		}
		return read;
	}

	/**
	 * The rest of the file is kept byte for byte, whatever character set it was saved in: a file edited by hand can have
	 * notes that are no UTF-8.
	 */
	private void setIniValue(final String name, final String key, final String value) {
		this.table = null;
		try (ProgramLock lock = KeptFile.lock(this.ini)) {
			final byte[] before = KeptFile.readEditedText(this.ini);
			final List<String> lines = iniLines(before);
			final String end = lineEnd(before);
			setValue(lines, name, key, value);
			AtomicFileWrite.sweep(this.ini, PART);
			KeptFile.writeEditedText(this.ini, (String.join(end, lines) + end).getBytes(BYTES));
		}
		catch (final IOException e) {
			// Written without being read, the file would have lost the game data's place and every other setting.
			LauncherLog.e("Unable to change " + this.ini, e);
		}
	}

	private static void setValue(final List<String> lines, final String name, final String key, final String value) {
		final String entry = new String((key + "=" + value).getBytes(StandardCharsets.UTF_8), BYTES);
		boolean inside = false;
		boolean replaced = false;
		int end = -1;
		for (int i = 0; i < lines.size(); i++) {
			final String line = i == 0 ? withoutMark(lines.get(i)) : lines.get(i);
			final String header = header(line);
			if (header != null) {
				inside = header.equalsIgnoreCase(name);
			}
			else if (inside && isEntry(line, key)) {
				lines.set(i, entry);
				replaced = true;
			}
			if (inside) {
				end = i + 1;
			}
		}
		if (end < 0) {
			lines.add("");
			lines.add("[" + name + "]");
			lines.add(entry);
		}
		else if (!replaced) {
			while (lines.get(end - 1).trim().isEmpty()) {
				end--;
			}
			lines.add(end, entry);
		}
	}

	/** The first line without the byte order mark some editors put before it. */
	private static String withoutMark(final String line) {
		return line.startsWith(BYTE_ORDER_MARK) ? line.substring(BYTE_ORDER_MARK.length()) : line;
	}

	/** The name of the section a line opens, by the rule the game reads it with; null for any other line. */
	private static String header(final String line) {
		final int end = line.indexOf(']');
		return line.startsWith("[") && (end > 0) ? line.substring(1, end) : null;
	}

	private static boolean isEntry(final String line, final String key) {
		final int equals = line.indexOf('=');
		return (equals > 0) && line.substring(0, equals).trim().equalsIgnoreCase(key);
	}

	private static boolean isOneOf(final String[] names, final String header) {
		for (final String name : names) {
			if (name.equalsIgnoreCase(header)) {
				return true;
			}
		}
		return false;
	}

	/** The line end the file has; a new file gets the platform's. */
	private static String lineEnd(final byte[] bytes) {
		for (int i = 0; (bytes != null) && (i < bytes.length); i++) {
			if (bytes[i] == '\n') {
				return (i > 0) && (bytes[i - 1] == '\r') ? "\r\n" : "\n";
			}
		}
		return System.lineSeparator();
	}

	/** One character for each byte: a path another program wrote in its own character set stays as it is. */
	private static List<String> iniLines(final byte[] bytes) throws IOException {
		if (bytes == null) {
			return new ArrayList<>();
		}
		final List<String> lines = new ArrayList<>();
		final BufferedReader reader = new BufferedReader(
				new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.ISO_8859_1));
		String line;
		while ((line = reader.readLine()) != null) {
			lines.add(line);
		}
		return lines;
	}

	/** An engine configuration to read, or its copy when it is damaged. */
	public static InputStream open(final File ini) throws IOException {
		final byte[] bytes = KeptFile.readEditedText(ini);
		if (bytes == null) {
			throw new FileNotFoundException(ini.getPath());
		}
		return new ByteArrayInputStream(bytes);
	}

	/** Replaces an engine configuration by one for other game data, which keeps the sections the launcher writes. */
	public static void replaceConfiguration(final File ini, final String configuration) throws IOException {
		replaceConfiguration(ini, ini, configuration);
	}

	/** The same with the sections of the configuration in use, which can be the one the launcher comes with. */
	public static void replaceConfiguration(final File ini, final File used, final String configuration)
			throws IOException {
		try (ProgramLock lock = KeptFile.lock(ini)) {
			final String own = ownSections(used);
			KeptFile.writeEditedText(ini,
					(own.isEmpty() ? configuration : configuration + "\n" + own).getBytes(StandardCharsets.UTF_8));
		}
	}

	/** The [Touch] and [Graphics] sections of an engine configuration, so that a new configuration can keep them. */
	public static String ownSections(final File ini) throws IOException {
		final byte[] bytes = KeptFile.readEditedText(ini);
		if (bytes == null) {
			return "";
		}
		return new String(sections(new String(bytes, BYTES), OWN_SECTIONS).getBytes(BYTES), StandardCharsets.UTF_8);
	}

	/** The sections of a configuration that go into a backup, a character for each byte. */
	static String backupSections(final File ini) throws IOException {
		final byte[] bytes = KeptFile.readEditedText(ini);
		return bytes == null ? "" : sections(new String(bytes, BYTES), BACKUP_SECTIONS);
	}

	/** Puts the sections of a backup in the place of the configuration's; whatever else the text holds is left out. */
	static void replaceBackupSections(final File ini, final String text) throws IOException {
		try (ProgramLock lock = KeptFile.lock(ini)) {
			final byte[] before = KeptFile.readEditedText(ini);
			if (before == null) {
				return;
			}
			final List<String> lines = new ArrayList<>();
			boolean inside = false;
			for (final String line : iniLines(before)) {
				final String header = header(lines.isEmpty() ? withoutMark(line) : line);
				if (header != null) {
					inside = isOneOf(BACKUP_SECTIONS, header);
				}
				if (!inside) {
					lines.add(line);
				}
			}
			for (final String line : sections(text, BACKUP_SECTIONS).split("\n")) {
				if (!line.isEmpty()) {
					lines.add(line);
				}
			}
			final String end = lineEnd(before);
			AtomicFileWrite.sweep(ini, PART);
			KeptFile.writeEditedText(ini, (String.join(end, lines) + end).getBytes(BYTES));
		}
	}

	private static String sections(final String text, final String[] names) {
		final StringBuilder section = new StringBuilder();
		boolean inside = false;
		boolean first = true;
		for (final String read : text.split("\r\n|\r|\n")) {
			final String line = first ? withoutMark(read) : read;
			first = false;
			final String header = header(line);
			if (header != null) {
				inside = isOneOf(names, header);
			}
			if (inside && !line.trim().isEmpty()) {
				section.append(line).append('\n');
			}
		}
		return section.toString();
	}
}
