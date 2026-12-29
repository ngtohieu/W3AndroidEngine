package com.etheller.warsmash.android;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.launcher.Vp9Profile;
import com.etheller.warsmash.launcher.YuvMatrix;

import android.graphics.Bitmap;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.view.Surface;

/**
 * The launcher's own VP9 decoder (libvpx), for the recordings whose profile no decoder of the device takes. One thread
 * uses it: a packet goes in, and the picture it gave is drawn before the next one.
 */
final class Vp9Decoder implements AutoCloseable {
	private static boolean loaded;

	private long handle;
	private final int[] picture = new int[5];
	private int[] factors;

	Vp9Decoder() throws IOException {
		load();
		this.handle = create(Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors())));
		if (this.handle == 0) {
			throw new IOException("The VP9 decoder did not start");
		}
	}

	private static synchronized void load() {
		if (!loaded) {
			System.loadLibrary("w3avpx");
			loaded = true;
		}
	}

	/** Whether the recording the extractor stands at the start of needs this decoder; the position is kept. */
	static boolean needed(final MediaExtractor extractor, final MediaFormat format) {
		if (!MediaFormat.MIMETYPE_VIDEO_VP9.equals(format.getString(MediaFormat.KEY_MIME))) {
			return false;
		}
		final ByteBuffer first = packetBuffer(format);
		if (extractor.readSampleData(first, 0) <= 0) {
			return false;
		}
		final int profile = Vp9Profile.of(first.get(0));
		return (profile > 0) && Vp9Profile.needsOwnDecoder(profile, deviceProfiles());
	}

	static ByteBuffer packetBuffer(final MediaFormat format) {
		// No compressed frame takes a byte for every pixel of its picture.
		return ByteBuffer.allocateDirect(
				format.getInteger(MediaFormat.KEY_WIDTH) * format.getInteger(MediaFormat.KEY_HEIGHT));
	}

	private static List<Integer> deviceProfiles() {
		final List<Integer> profiles = new ArrayList<>();
		for (final MediaCodecInfo codec : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
			if (codec.isEncoder()) {
				continue;
			}
			for (final String type : codec.getSupportedTypes()) {
				if (MediaFormat.MIMETYPE_VIDEO_VP9.equalsIgnoreCase(type)) {
					for (final MediaCodecInfo.CodecProfileLevel level : codec
							.getCapabilitiesForType(type).profileLevels) {
						profiles.add(level.profile);
					}
				}
			}
		}
		return profiles;
	}

	/** The first picture of a recording that needs this decoder, or null when the device's decoders take it. */
	static Bitmap firstPicture(final File recording) throws IOException {
		final MediaExtractor extractor = new MediaExtractor();
		try {
			extractor.setDataSource(recording.getAbsolutePath());
			for (int track = 0; track < extractor.getTrackCount(); track++) {
				final MediaFormat format = extractor.getTrackFormat(track);
				final String mime = format.getString(MediaFormat.KEY_MIME);
				if ((mime == null) || !mime.startsWith("video/")) {
					continue;
				}
				extractor.selectTrack(track);
				return needed(extractor, format) ? decodeFirst(extractor, format) : null;
			}
			return null;
		}
		finally {
			extractor.release();
		}
	}

	private static Bitmap decodeFirst(final MediaExtractor extractor, final MediaFormat format) throws IOException {
		final ByteBuffer packet = packetBuffer(format);
		try (Vp9Decoder decoder = new Vp9Decoder()) {
			int size = extractor.readSampleData(packet, 0);
			while (size >= 0) {
				if (decoder.decode(packet, size)) {
					final Bitmap bitmap = Bitmap.createBitmap(decoder.width(), decoder.height(),
							Bitmap.Config.ARGB_8888);
					if (!drawBitmap(decoder.handle, bitmap, decoder.factors)) {
						throw new IOException("The first picture could not be drawn");
					}
					return bitmap;
				}
				size = extractor.advance() ? extractor.readSampleData(packet, 0) : -1;
			}
			throw new IOException("The recording gives no picture");
		}
	}

	/** @return whether the packet gave a picture */
	boolean decode(final ByteBuffer packet, final int size) throws IOException {
		final int result = decode(this.handle, packet, size);
		if (result < 0) {
			throw new IOException("VP9 decoding failed with libvpx error " + -result);
		}
		if (result == 0) {
			return false;
		}
		describe(this.handle, this.picture);
		if (this.factors == null) {
			this.factors = YuvMatrix.factors(this.picture[3], this.picture[4] != 0, this.picture[2]);
		}
		return true;
	}

	int width() {
		return this.picture[0];
	}

	int height() {
		return this.picture[1];
	}

	/** Draws the last picture, scaled to the size given; false when the surface takes no more. */
	boolean draw(final Surface surface, final int width, final int height) {
		return drawSurface(this.handle, surface, width, height, this.factors);
	}

	@Override
	public void close() {
		if (this.handle != 0) {
			destroy(this.handle);
			this.handle = 0;
		}
	}

	private static native long create(int threads);

	private static native int decode(long handle, ByteBuffer packet, int size);

	private static native void describe(long handle, int[] picture);

	private static native boolean drawSurface(long handle, Surface surface, int width, int height, int[] factors);

	private static native boolean drawBitmap(long handle, Bitmap bitmap, int[] factors);

	private static native void destroy(long handle);
}
