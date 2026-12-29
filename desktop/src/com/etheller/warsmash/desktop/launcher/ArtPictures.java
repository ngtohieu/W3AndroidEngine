package com.etheller.warsmash.desktop.launcher;

import java.io.IOException;
import java.util.HashSet;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import com.badlogic.gdx.graphics.Pixmap;
import com.etheller.warsmash.launcher.FrameGeometry;
import com.etheller.warsmash.launcher.LauncherLog;

/**
 * Reads and decodes the launcher's pictures beside the window, the ones asked for last first: a page that was left does
 * not hold up the one that is open. The window's thread takes the finished ones and makes textures of them.
 */
final class ArtPictures {
	private static final int THREADS = 3;

	/** Reads a picture; null when the game data has none. */
	interface Reader {
		Picture read() throws IOException;
	}

	/** A decoded picture, or none. */
	static final class Picture {
		String key;
		final Pixmap pixmap;
		/** Where its frame lies, for a picture that was measured, or null. */
		final FrameGeometry geometry;

		Picture(final Pixmap pixmap, final FrameGeometry geometry) {
			this.pixmap = pixmap;
			this.geometry = geometry;
		}
	}

	private final ThreadPoolExecutor readers = new ThreadPoolExecutor(THREADS, THREADS, 5, TimeUnit.SECONDS,
			new LinkedBlockingDeque<Runnable>() {
				@Override
				public boolean offer(final Runnable asked) {
					return offerFirst(asked);
				}
			}, runnable -> {
				final Thread thread = new Thread(runnable, "LauncherArt");
				thread.setDaemon(true);
				return thread;
			});
	/** What was asked for and not taken yet; the window's thread only. */
	private final Set<String> awaited = new HashSet<>();
	private final Queue<Picture> read = new ConcurrentLinkedQueue<>();
	private volatile boolean closed;

	ArtPictures() {
		this.readers.allowCoreThreadTimeOut(true);
	}

	/** Asks for a picture unless it is on its way. */
	void ask(final String key, final Reader reader) {
		if (this.closed || !this.awaited.add(key)) {
			return;
		}
		this.readers.execute(() -> {
			Picture picture = null;
			try {
				picture = this.closed ? null : reader.read();
			}
			catch (final IOException | RuntimeException e) {
				if (!this.closed) {
					LauncherLog.w("Unable to read " + key, e);
				}
			}
			if (picture == null) {
				picture = new Picture(null, null);
			}
			picture.key = key;
			this.read.add(picture);
			if (this.closed) {
				letGo();
			}
		});
	}

	/** The next finished picture, or null when none is ready. */
	Picture take() {
		final Picture picture = this.read.poll();
		if (picture != null) {
			this.awaited.remove(picture.key);
		}
		return picture;
	}

	boolean awaits(final String key) {
		return this.awaited.contains(key);
	}

	boolean closed() {
		return this.closed;
	}

	/** The pictures on their way are let go when they arrive; the window does not wait for them. */
	void close() {
		this.closed = true;
		// Not interrupted: that closes the game data's files under everyone who reads them.
		this.readers.getQueue().clear();
		this.readers.shutdown();
		letGo();
	}

	private void letGo() {
		Picture picture;
		while ((picture = this.read.poll()) != null) {
			if (picture.pixmap != null) {
				picture.pixmap.dispose();
			}
		}
	}
}
