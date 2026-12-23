package com.etheller.warsmash.desktop.launcher;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.launcher.LauncherImages;
import com.etheller.warsmash.launcher.LauncherLog;
import com.etheller.warsmash.util.DataSourceFileHandle;

/** A small file of the game data that was read already, for a sound made on the window's thread. */
final class BytesFile extends FileHandle {
	private final byte[] bytes;

	private BytesFile(final String path, final byte[] bytes) {
		super(path);
		this.bytes = bytes;
	}

	/** The file whole, or null when the data has none. */
	static BytesFile read(final DataSource data, final String path) {
		final DataSourceFileHandle file = new DataSourceFileHandle(data, path);
		try (InputStream in = file.read()) {
			return in == null ? null : new BytesFile(file.path(), LauncherImages.bytes(in));
		}
		catch (final IOException | RuntimeException e) {
			LauncherLog.w("Unable to read " + path, e);
			return null;
		}
	}

	@Override
	public InputStream read() {
		return new ByteArrayInputStream(this.bytes);
	}

	@Override
	public long length() {
		return this.bytes.length;
	}
}
