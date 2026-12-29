package net.warsmash.lan.maps;

import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** A map's small picture as a host sends it to who looks for games: its size, then its pixels in 16 bits, deflated. */
public final class MapPicture {
	/** The longest side a picture is sent with. */
	public static final int MAX_SIDE = 128;
	/** A picture that takes more is sent with half of the side: one of 64 always takes less. */
	public static final int MAX_BYTES = 24 * 1024;

	public final int width;
	public final int height;
	/** Opaque ARGB, rows from the top. */
	public final int[] pixels;

	private MapPicture(final int width, final int height, final int[] pixels) {
		this.width = width;
		this.height = height;
		this.pixels = pixels;
	}

	/** Null when it takes more than {@link #MAX_BYTES}. */
	public static byte[] encode(final int width, final int height, final int[] argb) {
		if (width < 1 || height < 1 || width > MAX_SIDE || height > MAX_SIDE || argb.length != width * height) {
			throw new IllegalArgumentException(width + " x " + height);
		}
		final byte[] raw = new byte[argb.length * 2];
		for (int i = 0; i < argb.length; i++) {
			final int c = argb[i];
			final int a = c >>> 24;
			final int r = ((c >> 16 & 0xFF) * a / 255) >> 3;
			final int g = ((c >> 8 & 0xFF) * a / 255) >> 2;
			final int b = ((c & 0xFF) * a / 255) >> 3;
			final int packed = r << 11 | g << 5 | b;
			raw[i] = (byte) (packed >> 8);
			raw[argb.length + i] = (byte) packed;
		}
		final Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION);
		try {
			deflater.setInput(raw);
			deflater.finish();
			final byte[] out = new byte[MAX_BYTES];
			out[0] = (byte) width;
			out[1] = (byte) height;
			final int n = deflater.deflate(out, 2, out.length - 2);
			return deflater.finished() ? java.util.Arrays.copyOf(out, 2 + n) : null;
		}
		finally {
			deflater.end();
		}
	}

	/** Null when these bytes are no picture. Never makes more than a picture of the longest sides needs. */
	public static MapPicture decode(final byte[] data) {
		if (data == null || data.length < 3 || data.length > MAX_BYTES) {
			return null;
		}
		final int width = data[0] & 0xFF;
		final int height = data[1] & 0xFF;
		if (width < 1 || height < 1 || width > MAX_SIDE || height > MAX_SIDE) {
			return null;
		}
		final int count = width * height;
		// one byte more shows a picture that is too long
		final byte[] raw = new byte[count * 2 + 1];
		final Inflater inflater = new Inflater();
		try {
			inflater.setInput(data, 2, data.length - 2);
			int got = 0;
			while (got < raw.length && !inflater.finished()) {
				final int n = inflater.inflate(raw, got, raw.length - got);
				if (n == 0 && !inflater.finished()) {
					return null;
				}
				got += n;
			}
			if (got != count * 2) {
				return null;
			}
		}
		catch (final DataFormatException e) {
			return null;
		}
		finally {
			inflater.end();
		}
		final int[] pixels = new int[count];
		for (int i = 0; i < count; i++) {
			final int packed = (raw[i] & 0xFF) << 8 | raw[count + i] & 0xFF;
			final int r = packed >> 11;
			final int g = packed >> 5 & 63;
			final int b = packed & 31;
			pixels[i] = 0xFF000000 | (r << 3 | r >> 2) << 16 | (g << 2 | g >> 4) << 8 | b << 3 | b >> 2;
		}
		return new MapPicture(width, height, pixels);
	}
}
