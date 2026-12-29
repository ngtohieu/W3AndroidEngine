package com.etheller.warsmash.util;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.concurrent.ConcurrentLinkedDeque;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.LayeredDataSource;

/**
 * The newer game mixes half transparent interface pictures with what is behind them in linear light; this engine blends
 * the stored values. Instead of another render pass, the dark half transparent texels of an interface picture get the
 * alpha and colour with which ordinary blending comes closest to the linear result over the usual backgrounds.
 */
public final class UiLinearAlpha {
	/** Texels up to this brightest channel are rewritten whole, fading out to none at {@link #UNCHANGED_FROM}. */
	private static final int DARK = 64;
	private static final int UNCHANGED_FROM = 96;
	/** The brightest background the fit is made for; brighter ones are rarely behind the interface. */
	private static final int BACKGROUND_MAX = 160;
	private static final int BACKGROUND_STEP = 8;
	private static final int SAMPLES = (BACKGROUND_MAX / BACKGROUND_STEP) + 1;
	private static final int CACHE_BITS = 16;
	private static final int PAIRS = UNCHANGED_FROM << 8;
	private static final float[] LINEAR = new float[256];
	/**
	 * What was worked out for earlier pictures. A picture takes the tables last used and gives them back, so two threads
	 * never share them and one thread after the other goes on with the same ones.
	 */
	private static final ConcurrentLinkedDeque<UiLinearAlpha> IDLE = new ConcurrentLinkedDeque<>();

	/*
	 * What is known of the pairs of a dark channel value and an alpha (their index is value << 8 | alpha) is kept in
	 * plain arrays: an object with arrays of its own for each of the thousands of pairs a set of pictures has made the
	 * collector run through most of a loading screen.
	 */
	/** The linear blends over the sampled backgrounds, a row for each channel value met, one alpha after the other. */
	private final float[][] blends = new float[UNCHANGED_FROM][];
	/** The drawn alpha that is best for the channel alone, plus one; 0 until the pair is met. */
	private final short[] bests = new short[PAIRS];
	/** For a pair and a drawn alpha the largest difference that stays and what the channel should add. */
	private final int[] fits = new int[1 << CACHE_BITS];
	private final float[] worsts = new float[1 << CACHE_BITS];
	private final float[] addeds = new float[1 << CACHE_BITS];
	/** Texels already worked out, as the picture has them (alpha highest): the given and the drawn; none given is 0. */
	private final int[] given = new int[1 << CACHE_BITS];
	private final int[] drawn = new int[1 << CACHE_BITS];

	static {
		for (int i = 0; i < 256; i++) {
			final double v = i / 255.0;
			LINEAR[i] = (float) (v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4));
		}
	}

	private UiLinearAlpha() {
	}

	/** Whether the pictures of an interface drawn from these data are to be rewritten. */
	public static boolean isFor(final DataSource dataSource) {
		return LayeredDataSource.graphicsOf(dataSource) != GraphicsSet.CLASSIC;
	}

	/** Lets go of what is kept for further pictures: megabytes, and few pictures come after an interface's setup. */
	static void dropTables() {
		IDLE.clear();
	}

	/** Rewrites the RGBA texels from the buffer's position on; from any thread. */
	public static void apply(final ByteBuffer rgba, final int width, final int height) {
		// Whole rows are copied into an array: reading a picture of a megapixel byte by byte costs a phone tens of
		// milliseconds even where nothing in it changes. Read in this order, alpha is in the highest byte.
		final IntBuffer texels = rgba.duplicate().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer();
		final int[] row = new int[width];
		UiLinearAlpha tables = null;
		for (int y = 0; y < height; y++) {
			texels.position(y * width);
			texels.get(row);
			final int first = firstToRewrite(row);
			if (first < width) {
				if (tables == null) {
					tables = borrow();
				}
				tables.rewrite(row, first);
				texels.position(y * width);
				texels.put(row);
			}
		}
		if (tables != null) {
			IDLE.addFirst(tables);
		}
	}

	private static int firstToRewrite(final int[] row) {
		int x = 0;
		while ((x < row.length) && isKept(row[x])) {
			x++;
		}
		return x;
	}

	/** Whether the texel is clear, opaque or has a channel from {@link #UNCHANGED_FROM} (bit 7, or bits 6 and 5) on. */
	private static boolean isKept(final int texel) {
		// alpha 0 and 255 are the two values that adding 1 leaves at 0 or 1
		return (((texel + 0x01000000) & 0xFE000000) == 0)
				|| (((texel | ((texel << 1) & (texel << 2))) & 0x808080) != 0);
	}

	private void rewrite(final int[] row, final int first) {
		int last = 0;
		int lastDrawn = 0;
		for (int x = first; x < row.length; x++) {
			final int texel = row[x];
			if (texel != last) {
				if (isKept(texel)) {
					continue;
				}
				last = texel;
				lastDrawn = cached(texel);
			}
			row[x] = lastDrawn;
		}
	}

	private int cached(final int texel) {
		final int slot = (texel * 0x9E3779B1) >>> (32 - CACHE_BITS);
		if (this.given[slot] != texel) {
			this.drawn[slot] = Integer.reverseBytes(
					fit(texel & 0xFF, (texel >>> 8) & 0xFF, (texel >>> 16) & 0xFF, texel >>> 24));
			this.given[slot] = texel;
		}
		return this.drawn[slot];
	}

	/** The texel to draw in place of the given one, as 0xRRGGBBAA. */
	static int remap(final int r, final int g, final int b, final int alpha) {
		final UiLinearAlpha tables = borrow();
		final int texel = tables.fit(r, g, b, alpha);
		IDLE.addFirst(tables);
		return texel;
	}

	private static UiLinearAlpha borrow() {
		final UiLinearAlpha idle = IDLE.pollFirst();
		return idle != null ? idle : new UiLinearAlpha();
	}

	private int fit(final int r, final int g, final int b, final int alpha) {
		final int brightest = Math.max(r, Math.max(g, b));
		if ((alpha == 0) || (alpha == 255) || (brightest >= UNCHANGED_FROM)) {
			return (r << 24) | (g << 16) | (b << 8) | alpha;
		}
		// one alpha for the three channels, the one whose worst channel is closest; the error is convex in it, so it is
		// smallest between the alphas that would be best for each channel alone
		final int red = pair(r, alpha);
		final int green = pair(g, alpha);
		final int blue = pair(b, alpha);
		final int best = leastWorst(red, green, blue, Math.min(best(red), Math.min(best(green), best(blue))),
				Math.max(best(red), Math.max(best(green), best(blue))));
		final float weight = brightest <= DARK ? 1f : (UNCHANGED_FROM - brightest) / (float) (UNCHANGED_FROM - DARK);
		final int outAlpha = Math.round(alpha + (weight * (best - alpha)));
		return (mixed(r, fitted(red, best), weight) << 24) | (mixed(g, fitted(green, best), weight) << 16)
				| (mixed(b, fitted(blue, best), weight) << 8) | outAlpha;
	}

	private static int mixed(final int channel, final float fitted, final float weight) {
		return Math.max(0, Math.min(255, Math.round(channel + (weight * (fitted - channel)))));
	}

	/** The index of the pair of a channel value and the alpha the picture has, worked out when first met. */
	private int pair(final int value, final int alpha) {
		final int pair = (value << 8) | alpha;
		if (this.bests[pair] == 0) {
			float[] row = this.blends[value];
			if (row == null) {
				row = new float[256 * SAMPLES];
				this.blends[value] = row;
			}
			for (int i = 0; i < SAMPLES; i++) {
				row[(alpha * SAMPLES) + i] = linearBlend(value, alpha / 255f, i * BACKGROUND_STEP);
			}
			this.bests[pair] = (short) (leastWorst(pair, pair, pair, 0, alpha) + 1);
		}
		return pair;
	}

	private int best(final int pair) {
		return this.bests[pair] - 1;
	}

	/** The drawn alpha from low to high with the smallest difference in the worst of three channels. */
	private int leastWorst(final int red, final int green, final int blue, final int from, final int to) {
		int low = from;
		int high = to;
		while ((high - low) > 2) {
			final int step = (high - low) / 3;
			if (worst(red, green, blue, low + step) <= worst(red, green, blue, high - step)) {
				high -= step;
			}
			else {
				low += step;
			}
		}
		int best = low;
		for (int candidate = low + 1; candidate <= high; candidate++) {
			if (worst(red, green, blue, candidate) < worst(red, green, blue, best)) {
				best = candidate;
			}
		}
		return best;
	}

	private float worst(final int red, final int green, final int blue, final int alpha) {
		return Math.max(this.worsts[fitSlot(red, alpha)],
				Math.max(this.worsts[fitSlot(green, alpha)], this.worsts[fitSlot(blue, alpha)]));
	}

	/**
	 * Finds what the channel of a pair should add to the background to come closest to the wanted blend with the drawn
	 * alpha, and returns where that is kept, until the slot is taken by another.
	 */
	private int fitSlot(final int pair, final int alpha) {
		final int key = ((pair << 8) | alpha) + 1;
		final int slot = (key * 0x9E3779B1) >>> (32 - CACHE_BITS);
		if (this.fits[slot] != key) {
			final float a = alpha / 255f;
			final float[] row = this.blends[pair >>> 8];
			final int first = (pair & 0xFF) * SAMPLES;
			float low = Float.MAX_VALUE;
			float high = -Float.MAX_VALUE;
			for (int i = 0; i < SAMPLES; i++) {
				final float rest = row[first + i] - ((1 - a) * i * BACKGROUND_STEP);
				low = Math.min(low, rest);
				high = Math.max(high, rest);
			}
			final float added = Math.max(0, Math.min(255 * a, (low + high) / 2));
			this.addeds[slot] = added;
			this.worsts[slot] = Math.max(0, Math.max(high - added, added - low));
			this.fits[slot] = key;
		}
		return slot;
	}

	/** The channel value to draw with the alpha. */
	private float fitted(final int pair, final int alpha) {
		final int slot = fitSlot(pair, alpha);
		return alpha == 0 ? 0 : this.addeds[slot] / (alpha / 255f);
	}

	/** What a blend in linear light of a source over a background shows, in stored values 0 to 255. */
	static float linearBlend(final int source, final float alpha, final int background) {
		final double v = (alpha * LINEAR[source]) + ((1 - alpha) * LINEAR[background]);
		return (float) (255 * (v <= 0.0031308 ? v * 12.92 : (1.055 * Math.pow(v, 1 / 2.4)) - 0.055));
	}
}
