package com.etheller.warsmash.viewer5.handlers.w3x;

import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.IndependentStream;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.SoundFileDuration;

/**
 * Reads the lengths of sound files beside the game: that takes reading the whole of a compressed file, which held up
 * the frame of its first play for milliseconds.
 */
final class SoundLengths {
	private static final ThreadPoolExecutor READER = new ThreadPoolExecutor(1, 1, 5, TimeUnit.SECONDS,
			new LinkedBlockingQueue<>(), runnable -> {
				final Thread thread = new Thread(runnable, "sound-lengths");
				thread.setDaemon(true);
				thread.setPriority(Thread.NORM_PRIORITY - 1);
				return thread;
			});

	static {
		READER.allowCoreThreadTimeOut(true);
	}

	private SoundLengths() {
	}

	/** Starts reading the length of the file; null when its data source is read by the calling thread only. */
	static Future<Float> readLater(final DataSource dataSource, final String path) {
		final IndependentStream.Opener opener = dataSource.opener(path);
		return opener == null ? null : READER.submit(() -> {
			try (InputStream stream = opener.open()) {
				if (stream == null) {
					throw new IOException("Not opened: " + path);
				}
				return SoundFileDuration.read(stream);
			}
		});
	}

	/** The length when it is read by now, else null, and the caller reads it: that is no longer than a wait would be. */
	static Float take(final Future<Float> reading) {
		if ((reading == null) || !reading.isDone()) {
			if (reading != null) {
				reading.cancel(false);
			}
			return null;
		}
		try {
			return reading.get();
		}
		catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
			return null;
		}
		catch (final ExecutionException e) {
			// Read again by the caller, which knows what the length of an unreadable file is.
			return null;
		}
	}
}
