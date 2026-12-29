package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

import com.etheller.warsmash.util.ImageUtils.RgbaImage;

/** The pictures of the cliff types of a map, which share one texture array and so one size. */
final class CliffPictures {
	private CliffPictures() {
	}

	/**
	 * The picture at the size of the array. The types of one map come in different sizes, and one put into the corner
	 * of a larger layer leaves the rest of it, where the ledges are, black.
	 */
	static ByteBuffer stretched(final ByteBuffer pixels, final int width, final int height, final int size) {
		if ((width == size) && (height == size)) {
			return pixels;
		}
		final IntBuffer from = pixels.duplicate().order(pixels.order()).asIntBuffer();
		final ByteBuffer stretched = ByteBuffer.allocateDirect(size * size * 4).order(pixels.order());
		final IntBuffer to = stretched.asIntBuffer();
		final int[] source = new int[width];
		int[] above = new int[size];
		int[] below = new int[size];
		final int[] row = new int[size];
		int aboveRow = -1;
		int belowRow = -1;
		for (int y = 0; y < size; y++) {
			final int at = placeIn(height, y, size);
			final int top = at >> 8;
			final int bottom = Math.min(top + 1, height - 1);
			if (top != aboveRow) {
				if (top == belowRow) {
					final int[] kept = above;
					above = below;
					below = kept;
					belowRow = -1;
				}
				else {
					widenRow(from, top, source, above);
				}
				aboveRow = top;
			}
			if (bottom != belowRow) {
				widenRow(from, bottom, source, below);
				belowRow = bottom;
			}
			for (int x = 0; x < size; x++) {
				row[x] = mix(above[x], below[x], at & 0xFF);
			}
			to.put(row);
		}
		return stretched;
	}

	private static void widenRow(final IntBuffer pixels, final int y, final int[] source, final int[] row) {
		pixels.position(y * source.length);
		pixels.get(source);
		for (int x = 0; x < row.length; x++) {
			final int at = placeIn(source.length, x, row.length);
			final int left = at >> 8;
			row[x] = mix(source[left], source[Math.min(left + 1, source.length - 1)], at & 0xFF);
		}
	}

	/** Where a pixel of the stretched picture lies between those of the picture, in 256ths of one. */
	private static int placeIn(final int length, final int pixel, final int size) {
		final long at = ((((2L * pixel) + 1) * length * 128) / size) - 128;
		return (int) Math.max(0, Math.min(at, (length - 1) * 256L));
	}

	/** Mixes the four channels of two pixels, two at a time. */
	private static int mix(final int first, final int second, final int part) {
		final int even = ((first & 0xFF00FF) * (256 - part)) + ((second & 0xFF00FF) * part) + 0x800080;
		final int odd = (((first >>> 8) & 0xFF00FF) * (256 - part)) + (((second >>> 8) & 0xFF00FF) * part) + 0x800080;
		return ((even >>> 8) & 0xFF00FF) | (odd & 0xFF00FF00);
	}
	/** Whether nothing of the picture shows: the type a map cuts holes with, whose cliffs are not to be seen. */
	static boolean isInvisible(final RgbaImage image) {
		final ByteBuffer pixels = image.getPixels();
		for (int i = 3, end = image.getWidth() * image.getHeight() * 4; i < end; i += 4) {
			if (pixels.get(i) != 0) {
				return false;
			}
		}
		return true;
	}
}
