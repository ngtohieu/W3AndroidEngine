package com.etheller.warsmash.desktop.launcher;

import java.util.concurrent.atomic.AtomicBoolean;

import com.badlogic.gdx.Preferences;
import com.etheller.warsmash.launcher.DiskWork;
import com.etheller.warsmash.launcher.LauncherStore;

/**
 * The launcher's stores on the desktop: libGDX preferences, as the engine keeps its own. The engine runs in this
 * program and reads the same values, so what is committed needs no file either before it shows: the file is written
 * beside the window, once for all the changes that wait for it.
 */
final class DesktopStore implements LauncherStore {
	private final Preferences preferences;
	private final DiskWork disk;
	private final AtomicBoolean asked = new AtomicBoolean();

	/** @param disk writes the file */
	DesktopStore(final Preferences preferences, final DiskWork disk) {
		this.preferences = preferences;
		this.disk = disk;
	}

	/** A store whose changes are written before they return. */
	DesktopStore(final Preferences preferences) {
		this(preferences, null);
	}

	/** Has the changes made so far written. */
	void write() {
		if (this.disk == null) {
			this.preferences.flush();
		}
		else if (this.asked.compareAndSet(false, true)) {
			this.disk.run(() -> {
				this.asked.set(false);
				// What another program keeps from being written stays a change and goes along with the next write.
				this.preferences.flush();
			});
		}
	}

	@Override
	public String getString(final String key, final String fallback) {
		return this.preferences.contains(key) ? this.preferences.getString(key) : fallback;
	}

	@Override
	public int getInt(final String key, final int fallback) {
		return this.preferences.getInteger(key, fallback);
	}

	@Override
	public long getLong(final String key, final long fallback) {
		return this.preferences.getLong(key, fallback);
	}

	@Override
	public boolean getBoolean(final String key, final boolean fallback) {
		return this.preferences.getBoolean(key, fallback);
	}

	@Override
	public boolean contains(final String key) {
		return this.preferences.contains(key);
	}

	@Override
	public Object get(final String key) {
		return this.preferences.get().get(key);
	}

	@Override
	public Edit edit() {
		return new Edit() {
			@Override
			public Edit putString(final String key, final String value) {
				// As on Android, no value is no setting.
				if (value == null) {
					DesktopStore.this.preferences.remove(key);
				}
				else {
					DesktopStore.this.preferences.putString(key, value);
				}
				return this;
			}

			@Override
			public Edit putInt(final String key, final int value) {
				DesktopStore.this.preferences.putInteger(key, value);
				return this;
			}

			@Override
			public Edit putLong(final String key, final long value) {
				DesktopStore.this.preferences.putLong(key, value);
				return this;
			}

			@Override
			public Edit putBoolean(final String key, final boolean value) {
				DesktopStore.this.preferences.putBoolean(key, value);
				return this;
			}

			@Override
			public Edit remove(final String key) {
				DesktopStore.this.preferences.remove(key);
				return this;
			}

			@Override
			public void commit() {
				write();
			}

			@Override
			public void apply() {
				write();
			}
		};
	}
}
