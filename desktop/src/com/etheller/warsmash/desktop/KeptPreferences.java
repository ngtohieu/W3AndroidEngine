package com.etheller.warsmash.desktop;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.function.Function;

import com.badlogic.gdx.Preferences;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.etheller.warsmash.util.KeptFile;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.ProgramLock;

/**
 * Preferences in the file and format of the libGDX desktop backend, which writes over its file in place: a stop in
 * the middle loses all of them. Here the file is replaced in one step and has a copy, and two programs that have it
 * open (a second launcher, a game started beside it) each write only what they changed themselves.
 */
public final class KeptPreferences implements Preferences {
	private final File file;
	private final Properties properties;
	/** What the file held when it was last read or written here. */
	private Map<Object, Object> known;

	public KeptPreferences(final File file) {
		this.file = file;
		this.properties = load();
		this.known = new HashMap<>(this.properties);
	}

	private Properties load() {
		final byte[] bytes = KeptFile.readText(this.file, text -> parse(text) != null);
		final Properties found = bytes == null ? null : parse(bytes);
		return found == null ? new Properties() : found;
	}

	private static Properties parse(final byte[] xml) {
		final Properties found = new Properties();
		try {
			found.loadFromXML(new ByteArrayInputStream(xml));
			return found;
		}
		catch (final IOException e) {
			return null;
		}
	}

	@Override
	public synchronized void flush() {
		try (ProgramLock lock = KeptFile.lock(this.file)) {
			final Map<Object, Object> mine = new HashMap<>(this.properties);
			final Properties merged = load();
			final boolean there = this.file.isFile();
			final Map<Object, Object> before = new HashMap<>(merged);
			for (final Object key : keys(this.known, mine)) {
				final Object value = mine.get(key);
				if (Objects.equals(value, this.known.get(key))) {
					continue;
				}
				if (value == null) {
					merged.remove(key);
				}
				else {
					merged.put(key, value);
				}
			}
			if (!there || !merged.equals(before)) {
				final ByteArrayOutputStream xml = new ByteArrayOutputStream();
				merged.storeToXML(xml, null);
				KeptFile.writeText(this.file, xml.toByteArray(), text -> parse(text) != null);
			}
			this.known = new HashMap<>(merged);
			takeOver(mine, merged);
		}
		catch (final IOException e) {
			throw new GdxRuntimeException("Error writing preferences: " + this.file, e);
		}
	}

	/** Puts in what others have changed, but for a value set here while the file was written. */
	private void takeOver(final Map<Object, Object> mine, final Map<Object, Object> merged) {
		for (final Object key : keys(mine, merged)) {
			final Object old = mine.get(key);
			final Object value = merged.get(key);
			if (Objects.equals(old, value)) {
				continue;
			}
			if (old == null) {
				this.properties.putIfAbsent(key, value);
			}
			else if (value == null) {
				this.properties.remove(key, old);
			}
			else {
				this.properties.replace(key, old, value);
			}
		}
	}

	private static Set<Object> keys(final Map<Object, Object> a, final Map<Object, Object> b) {
		final Set<Object> keys = new HashSet<>(a.keySet());
		keys.addAll(b.keySet());
		return keys;
	}

	@Override
	public Preferences putBoolean(final String key, final boolean val) {
		return putString(key, Boolean.toString(val));
	}

	@Override
	public Preferences putInteger(final String key, final int val) {
		return putString(key, Integer.toString(val));
	}

	@Override
	public Preferences putLong(final String key, final long val) {
		return putString(key, Long.toString(val));
	}

	@Override
	public Preferences putFloat(final String key, final float val) {
		return putString(key, Float.toString(val));
	}

	@Override
	public Preferences putString(final String key, final String val) {
		this.properties.put(key, val);
		return this;
	}

	@Override
	public Preferences put(final Map<String, ?> vals) {
		for (final Map.Entry<String, ?> val : vals.entrySet()) {
			putString(val.getKey(), val.getValue().toString());
		}
		return this;
	}

	@Override
	public boolean getBoolean(final String key) {
		return getBoolean(key, false);
	}

	@Override
	public int getInteger(final String key) {
		return getInteger(key, 0);
	}

	@Override
	public long getLong(final String key) {
		return getLong(key, 0);
	}

	@Override
	public float getFloat(final String key) {
		return getFloat(key, 0);
	}

	@Override
	public String getString(final String key) {
		return getString(key, "");
	}

	@Override
	public boolean getBoolean(final String key, final boolean defValue) {
		return Boolean.parseBoolean(getString(key, Boolean.toString(defValue)));
	}

	@Override
	public int getInteger(final String key, final int defValue) {
		return number(key, Integer::valueOf, defValue);
	}

	@Override
	public long getLong(final String key, final long defValue) {
		return number(key, Long::valueOf, defValue);
	}

	@Override
	public float getFloat(final String key, final float defValue) {
		return number(key, Float::valueOf, defValue);
	}

	/** A number that cannot be read, in a damaged file without a copy, costs its own setting. */
	private <T> T number(final String key, final Function<String, T> reader, final T fallback) {
		final String text = getString(key, null);
		if (text == null) {
			return fallback;
		}
		try {
			return reader.apply(text);
		}
		catch (final NumberFormatException e) {
			Log.warn(this.file + " has no number for " + key + ": " + text);
			return fallback;
		}
	}

	@Override
	public String getString(final String key, final String defValue) {
		return this.properties.getProperty(key, defValue);
	}

	@Override
	public Map<String, ?> get() {
		final Map<String, Object> all = new HashMap<>();
		for (final Map.Entry<Object, Object> entry : this.properties.entrySet()) {
			all.put((String) entry.getKey(), entry.getValue());
		}
		return all;
	}

	@Override
	public boolean contains(final String key) {
		return this.properties.containsKey(key);
	}

	@Override
	public void clear() {
		this.properties.clear();
	}

	@Override
	public void remove(final String key) {
		this.properties.remove(key);
	}
}
