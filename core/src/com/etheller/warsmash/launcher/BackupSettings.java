package com.etheller.warsmash.launcher;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.Properties;

/**
 * The settings in a backup: the launcher's choices and the layout of the hotkeys, which are good on every device, and
 * the controls, the graphics and the language of the game, which are only put back on the kind of device they are from.
 * Where the game data and the maps are, and what was asked and shown already, stays the device's own.
 */
final class BackupSettings {
	private static final String[] CHOICES = { LauncherLanguage.KEY, LauncherKeys.KEY_EDITION, LauncherKeys.KEY_SKIN,
			LauncherKeys.KEY_MUSIC, LauncherKeys.KEY_ANIMATED, LauncherKeys.KEY_UPDATE_CHECK,
			LauncherKeys.KEY_DIFFICULTY, LauncherKeys.KEY_OPTIONS };
	private static final String[] DEVICE_CHOICES = { LauncherKeys.KEY_GRAPHICS, LauncherKeys.KEY_TEXTURE_SIZE,
			LauncherKeys.KEY_RENDER_SCALE };
	private static final String LAUNCHER = "l.";
	private static final String KEY_LAYOUT = "e." + CustomKeys.KEY_LAYOUT;
	private static final String PLATFORM = "platform";
	private static final String CONFIGURATION = "configuration";

	private BackupSettings() {
	}

	static byte[] content(final LauncherStore launcher, final LauncherStore engine, final File ini,
			final String platform) throws IOException {
		final Properties properties = new Properties();
		properties.setProperty(PLATFORM, platform);
		write(properties, launcher, CHOICES);
		write(properties, launcher, DEVICE_CHOICES);
		properties.setProperty(KEY_LAYOUT, engine.getString(CustomKeys.KEY_LAYOUT, ""));
		properties.setProperty(CONFIGURATION, EngineSettings.backupSections(ini));
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		properties.store(bytes, null);
		return bytes.toByteArray();
	}

	private static void write(final Properties properties, final LauncherStore launcher, final String[] keys) {
		for (final String key : keys) {
			final Object value = launcher.get(key);
			if (value instanceof String) {
				properties.setProperty(LAUNCHER + key, "s" + value);
			}
			else if (value instanceof Integer) {
				properties.setProperty(LAUNCHER + key, "i" + value);
			}
			else if (value instanceof Boolean) {
				properties.setProperty(LAUNCHER + key, "b" + value);
			}
		}
	}

	/** The settings of a text, or null when it holds none. */
	static Properties read(final byte[] text) {
		final Properties properties = new Properties();
		try {
			properties.load(new ByteArrayInputStream(text));
		}
		catch (final IOException | IllegalArgumentException e) {
			return null;
		}
		return properties.getProperty(PLATFORM) == null ? null : properties;
	}

	static void apply(final Properties properties, final LauncherStore launcher, final LauncherStore engine,
			final File ini, final String platform) throws IOException {
		final LauncherStore.Edit edit = launcher.edit();
		apply(properties, edit, CHOICES);
		final boolean sameKind = platform.equals(properties.getProperty(PLATFORM));
		if (sameKind) {
			apply(properties, edit, DEVICE_CHOICES);
		}
		edit.commit();
		engine.edit().putString(CustomKeys.KEY_LAYOUT, properties.getProperty(KEY_LAYOUT, "")).commit();
		if (sameKind) {
			EngineSettings.replaceBackupSections(ini, properties.getProperty(CONFIGURATION, ""));
		}
	}

	/** A choice that was never made there is taken away, so that it is the usual one here too. */
	private static void apply(final Properties properties, final LauncherStore.Edit edit, final String[] keys) {
		for (final String key : keys) {
			final String text = properties.getProperty(LAUNCHER + key, "");
			final String value = text.isEmpty() ? "" : text.substring(1);
			if (text.startsWith("s")) {
				edit.putString(key, value);
			}
			else if (text.matches("i-?[0-9]{1,9}")) {
				edit.putInt(key, Integer.parseInt(value));
			}
			else if (text.startsWith("b")) {
				edit.putBoolean(key, Boolean.parseBoolean(value));
			}
			else {
				edit.remove(key);
			}
		}
	}
}
