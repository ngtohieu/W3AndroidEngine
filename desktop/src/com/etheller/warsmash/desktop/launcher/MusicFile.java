package com.etheller.warsmash.desktop.launcher;

import java.io.IOException;
import java.io.InputStream;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.launcher.LauncherLog;

/**
 * The menu music, opened beside the window: the player opens its file again each time the music starts over, so the
 * next opening is made while the last one plays.
 */
final class MusicFile extends FileHandle {
	private final FileHandle file;
	private InputStream next;
	private boolean closed;

	/** Opens the file, so not on the window's thread. */
	MusicFile(final FileHandle file) {
		super(file.path());
		this.file = file;
		open();
	}

	private void open() {
		final InputStream opened = this.file.read();
		synchronized (this) {
			if (!this.closed && (this.next == null)) {
				this.next = opened;
				return;
			}
		}
		close(opened);
	}

	@Override
	public InputStream read() {
		final InputStream taken;
		synchronized (this) {
			taken = this.next;
			this.next = null;
		}
		if (taken == null) {
			return this.file.read();
		}
		final Thread thread = new Thread(this::open, "LauncherMusic");
		thread.setDaemon(true);
		thread.start();
		return taken;
	}

	/** Lets go of the opening nobody took. */
	void close() {
		final InputStream left;
		synchronized (this) {
			this.closed = true;
			left = this.next;
			this.next = null;
		}
		close(left);
	}

	private static void close(final InputStream stream) {
		if (stream != null) {
			try {
				stream.close();
			}
			catch (final IOException e) {
				LauncherLog.w("The menu music was not closed", e);
			}
		}
	}
}
