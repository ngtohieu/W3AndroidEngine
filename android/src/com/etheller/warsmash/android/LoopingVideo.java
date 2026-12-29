package com.etheller.warsmash.android;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import android.media.MediaCodec;
import android.media.MediaCodecList;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.SystemClock;
import android.util.Log;
import android.view.Surface;

/**
 * Plays a silent recording over and over on a surface without a gap: the decoder keeps running and the extractor
 * goes back to the first frame, so no player restart (and no held or blank frame) shows between the last frame and the
 * first. A few recordings end in black frames or in frames past the point where the animation meets its beginning;
 * those are left out of the loop. A recording of a profile the device has no decoder for is decoded by the
 * launcher's own ({@link Vp9Decoder}), slower than recorded where the device cannot keep up.
 */
final class LoopingVideo extends Thread {
	private static final String TAG = "Warsmash";
	private static final long POLL_MICROS = 5000;
	private static final long RESYNC_MILLIS = 250;

	/**
	 * Recordings of the game data whose tail is not part of the loop: name, the number of frames the file has, and the
	 * number of frames that are played. Another file under the same name plays whole.
	 */
	private static final Map<String, int[]> LOOP_FRAMES = new HashMap<>();
	static {
		// 24 black frames at the end
		LOOP_FRAMES.put("roc_nightelf_sd", new int[] { 296, 272 });
		// one black frame, one repeated frame and three frames of the next turn of the animation
		LOOP_FRAMES.put("mainmenu", new int[] { 302, 297 });
	}

	interface Listener {
		/** On the decoder thread: the first frame was handed to the surface. */
		void started();

		/** On the decoder thread: the recording cannot be played. */
		void failed(Exception e);
	}

	private final File file;
	private final Surface surface;
	private final Listener listener;
	/** The size the picture is shown at, in pixels: the own decoder draws no more than that. */
	private final int shownWidth;
	private final int shownHeight;
	private volatile boolean cancelled;
	private int width;
	private int height;

	LoopingVideo(final File file, final Surface surface, final int shownWidth, final int shownHeight,
			final Listener listener) {
		super("BackdropVideo");
		this.file = file;
		this.surface = surface;
		this.listener = listener;
		this.shownWidth = shownWidth;
		this.shownHeight = shownHeight;
		setDaemon(true);
	}

	int width() {
		return this.width;
	}

	int height() {
		return this.height;
	}

	/** Stops the decoder and waits for it to let go of the surface. */
	void cancel() {
		this.cancelled = true;
		interrupt();
		if (Thread.currentThread() != this) {
			try {
				join(1000);
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		}
	}

	@Override
	public void run() {
		MediaExtractor extractor = new MediaExtractor();
		MediaCodec codec = null;
		try {
			extractor.setDataSource(this.file.getAbsolutePath());
			int track = -1;
			MediaFormat format = null;
			for (int i = 0; i < extractor.getTrackCount(); i++) {
				final MediaFormat candidate = extractor.getTrackFormat(i);
				final String mime = candidate.getString(MediaFormat.KEY_MIME);
				if ((mime != null) && mime.startsWith("video/")) {
					track = i;
					format = candidate;
					break;
				}
			}
			if (format == null) {
				throw new IOException("No video track in " + this.file.getName());
			}
			extractor.selectTrack(track);
			this.width = format.getInteger(MediaFormat.KEY_WIDTH);
			this.height = format.getInteger(MediaFormat.KEY_HEIGHT);
			final long[] times = sampleTimes(extractor);
			if (times.length < 2) {
				throw new IOException("Too few frames in " + this.file.getName());
			}
			final long frameMicros = (times[times.length - 1] - times[0]) / (times.length - 1);
			long endMicros = times[times.length - 1] + frameMicros;
			final String name = this.file.getName().replaceFirst("[.]webm$", "");
			final int[] trim = LOOP_FRAMES.get(name);
			if ((trim != null) && (trim[0] == times.length)) {
				endMicros = times[trim[1]];
			}
			extractor.seekTo(0, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);

			if (Vp9Decoder.needed(extractor, format)) {
				decodeHere(extractor, format, endMicros);
				return;
			}
			format.removeKey(MediaFormat.KEY_FRAME_RATE);
			final String decoder = new MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(format);
			if (decoder == null) {
				throw new IOException("No decoder for " + format);
			}
			codec = MediaCodec.createByCodecName(decoder);
			codec.configure(format, this.surface, null, 0);
			codec.start();
			loop(extractor, codec, endMicros);
		}
		catch (final InterruptedException e) {
			// stopped
		}
		catch (final IOException | RuntimeException e) {
			if (!this.cancelled) {
				this.listener.failed(e);
			}
		}
		finally {
			if (codec != null) {
				try {
					codec.stop();
				}
				catch (final RuntimeException e) {
					Log.w(TAG, "Unable to stop the backdrop decoder", e);
				}
				codec.release();
			}
			extractor.release();
		}
	}

	/** The same loop with the launcher's own decoder: every frame is decoded, a slow device only shows them later. */
	private void decodeHere(final MediaExtractor extractor, final MediaFormat format, final long loopMicros)
			throws IOException, InterruptedException {
		final ByteBuffer packet = Vp9Decoder.packetBuffer(format);
		final int drawWidth = Math.max(1, Math.min(this.width, this.shownWidth));
		final int drawHeight = Math.max(1, Math.min(this.height, this.shownHeight));
		long offset = 0;
		long startedAt = -1;
		long frames = 0;
		long decoding = 0;
		long drawing = 0;
		final long began = SystemClock.elapsedRealtime();
		try (Vp9Decoder decoder = new Vp9Decoder()) {
			while (!this.cancelled) {
				long time = extractor.getSampleTime();
				if ((time < 0) || (time >= loopMicros)) {
					extractor.seekTo(0, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
					offset += loopMicros;
					time = extractor.getSampleTime();
				}
				final int size = extractor.readSampleData(packet, 0);
				if (size < 0) {
					throw new IOException("No frame to read in " + this.file.getName());
				}
				final long start = System.nanoTime();
				final boolean picture = decoder.decode(packet, size);
				final long decoded = System.nanoTime();
				decoding += decoded - start;
				extractor.advance();
				if (!picture) {
					continue;
				}
				final long millis = (time + offset) / 1000;
				long now = SystemClock.elapsedRealtime();
				if ((startedAt < 0) || ((startedAt + millis) < now)) {
					startedAt = now - millis;
				}
				if ((startedAt + millis) > now) {
					Thread.sleep((startedAt + millis) - now);
				}
				if (this.cancelled) {
					break;
				}
				final long draw = System.nanoTime();
				if (!decoder.draw(this.surface, drawWidth, drawHeight)) {
					throw new IOException("The surface takes no picture");
				}
				drawing += System.nanoTime() - draw;
				if (frames++ == 0) {
					this.listener.started();
				}
			}
		}
		finally {
			if (frames > 0) {
				Log.i(TAG, String.format(Locale.ROOT,
						"Backdrop %s, own VP9 decoder, %dx%d: %d frames in %.1f s, decode %.1f ms, draw %.1f ms",
						this.file.getName(), drawWidth, drawHeight, frames,
						(SystemClock.elapsedRealtime() - began) / 1000.0, decoding / 1e6 / frames,
						drawing / 1e6 / frames));
			}
		}
	}

	private static long[] sampleTimes(final MediaExtractor extractor) {
		long[] times = new long[512];
		int count = 0;
		while (extractor.getSampleTime() >= 0) {
			if (count == times.length) {
				times = Arrays.copyOf(times, count * 2);
			}
			times[count++] = extractor.getSampleTime();
			if (!extractor.advance()) {
				break;
			}
		}
		return Arrays.copyOf(times, count);
	}

	private void loop(final MediaExtractor extractor, final MediaCodec codec, final long loopMicros)
			throws InterruptedException {
		final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
		long offset = 0;
		long startedAt = -1;
		boolean shown = false;
		int pendingInput = -1;
		while (!this.cancelled) {
			if (pendingInput < 0) {
				pendingInput = codec.dequeueInputBuffer(POLL_MICROS);
			}
			if (pendingInput >= 0) {
				long time = extractor.getSampleTime();
				if ((time < 0) || (time >= loopMicros)) {
					extractor.seekTo(0, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
					offset += loopMicros;
					time = extractor.getSampleTime();
				}
				final ByteBuffer buffer = codec.getInputBuffer(pendingInput);
				final int size = extractor.readSampleData(buffer, 0);
				if (size < 0) {
					extractor.seekTo(0, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
					offset += loopMicros;
				}
				else {
					codec.queueInputBuffer(pendingInput, 0, size, time + offset, 0);
					pendingInput = -1;
					extractor.advance();
				}
			}
			final int out = codec.dequeueOutputBuffer(info, POLL_MICROS);
			if (out < 0) {
				continue;
			}
			if (info.size <= 0) {
				codec.releaseOutputBuffer(out, false);
				continue;
			}
			final long now = SystemClock.elapsedRealtime();
			if ((startedAt < 0) || ((startedAt + (info.presentationTimeUs / 1000)) < (now - RESYNC_MILLIS))) {
				startedAt = now - (info.presentationTimeUs / 1000);
			}
			final long wait = (startedAt + (info.presentationTimeUs / 1000)) - now;
			if (wait > 0) {
				Thread.sleep(wait);
			}
			codec.releaseOutputBuffer(out, true);
			if (!shown) {
				shown = true;
				this.listener.started();
			}
		}
	}
}
