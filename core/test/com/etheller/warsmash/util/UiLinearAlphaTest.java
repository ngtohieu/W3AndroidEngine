package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;

public class UiLinearAlphaTest {
	/** The mean texel of the human tooltip background. */
	private static final int[] TOOLTIP = { 24, 34, 49, 195 };

	private static int channel(final int texel, final int index) {
		return (texel >>> (24 - (8 * index))) & 0xFF;
	}

	private static float drawn(final int texel, final int index, final int background) {
		final float a = channel(texel, 3) / 255f;
		return (a * channel(texel, index)) + ((1 - a) * background);
	}

	@Test
	public void aTooltipOverBlackShowsTheColourTheGameShows() {
		final int texel = UiLinearAlpha.remap(TOOLTIP[0], TOOLTIP[1], TOOLTIP[2], TOOLTIP[3]);
		final int[] shown = { 20, 30, 42 };
		for (int c = 0; c < 3; c++) {
			assertEquals(shown[c], drawn(texel, c, 0), 7f);
		}
	}

	@Test
	public void darkTexelsStayCloseToTheLinearBlendOverTheUsualBackgrounds() {
		for (final int source : new int[] { 0, 20, 40 }) {
			for (int alpha = 1; alpha < 255; alpha++) {
				final int texel = UiLinearAlpha.remap(source, source, source, alpha);
				for (int background = 0; background <= 160; background++) {
					assertEquals(UiLinearAlpha.linearBlend(source, alpha / 255f, background),
							drawn(texel, 0, background), 6.5f, source + " " + alpha + " " + background);
				}
			}
		}
	}

	@Test
	public void opaqueClearAndBrightTexelsAreKept() {
		final byte[] texels = { 24, 34, 49, -1, 24, 34, 49, 0, (byte) 200, (byte) 180, 40, 100, 24, 34, 49, -61 };
		final ByteBuffer buffer = ByteBuffer.wrap(texels.clone());
		UiLinearAlpha.apply(buffer, 4, 1);
		for (int i = 0; i < 12; i++) {
			assertEquals(texels[i], buffer.get(i));
		}
		assertEquals(UiLinearAlpha.remap(24, 34, 49, 195) & 0xFF, buffer.get(15) & 0xFF);
		assertEquals(true, (buffer.get(15) & 0xFF) < 180);
	}

	/** The definition written out: the drawn alpha whose worst channel is closest over the backgrounds 0 to 160. */
	private static int byDefinition(final int[] channels, final int alpha) {
		final int brightest = Math.max(channels[0], Math.max(channels[1], channels[2]));
		int low = 0;
		int high = alpha;
		while ((high - low) > 2) {
			final int step = (high - low) / 3;
			if (worst(channels, alpha, low + step) <= worst(channels, alpha, high - step)) {
				high -= step;
			}
			else {
				low += step;
			}
		}
		int best = low;
		for (int candidate = low + 1; candidate <= high; candidate++) {
			if (worst(channels, alpha, candidate) < worst(channels, alpha, best)) {
				best = candidate;
			}
		}
		final float weight = brightest <= 64 ? 1f : (96 - brightest) / 32f;
		int texel = Math.round(alpha + (weight * (best - alpha)));
		for (int c = 0; c < 3; c++) {
			final float a = best / 255f;
			final float fitted = best == 0 ? 0 : added(channels[c], alpha, a)[0] / a;
			final int mixed = Math.round(channels[c] + (weight * (fitted - channels[c])));
			texel |= Math.max(0, Math.min(255, mixed)) << (24 - (8 * c));
		}
		return texel;
	}

	private static float worst(final int[] channels, final int alpha, final int drawn) {
		float worst = 0;
		for (final int channel : channels) {
			worst = Math.max(worst, added(channel, alpha, drawn / 255f)[1]);
		}
		return worst;
	}

	/** What a channel drawn with an alpha adds to the background at best, and the largest difference that stays. */
	private static float[] added(final int channel, final int alpha, final float a) {
		float low = Float.MAX_VALUE;
		float high = -Float.MAX_VALUE;
		for (int i = 0; i <= 20; i++) {
			final float rest = BLENDS[channel][alpha][i] - ((1 - a) * i * 8);
			low = Math.min(low, rest);
			high = Math.max(high, rest);
		}
		final float added = Math.max(0, Math.min(255 * a, (low + high) / 2));
		return new float[] { added, Math.max(0, Math.max(high - added, added - low)) };
	}

	private static final float[][][] BLENDS = new float[96][256][21];

	/** Every alpha with dark, fading and bright colours, a row of each alpha, rows without such texels between. */
	private static ByteBuffer picture(final long seed, final ByteOrder order) {
		final Random random = new Random(seed);
		final ByteBuffer picture = ByteBuffer.allocateDirect(4 * WIDTH * 512).order(order);
		for (int y = 0; y < 512; y++) {
			final int limit = new int[] { 1, 40, 96, 130 }[random.nextInt(4)];
			for (int x = 0; x < WIDTH; x++) {
				for (int c = 0; c < 3; c++) {
					picture.put((byte) random.nextInt(limit));
				}
				picture.put((byte) ((y % 2) == 0 ? y / 2 : random.nextInt(2) * 255));
			}
		}
		picture.flip();
		return picture;
	}

	private static final int WIDTH = 24;

	private static ByteBuffer expected(final ByteBuffer picture) {
		final ByteBuffer expected = ByteBuffer.allocate(picture.remaining());
		for (int i = 0; i < picture.limit(); i += 4) {
			final int[] channels = { picture.get(i) & 0xFF, picture.get(i + 1) & 0xFF, picture.get(i + 2) & 0xFF };
			final int alpha = picture.get(i + 3) & 0xFF;
			final boolean kept = (alpha == 0) || (alpha == 255)
					|| (Math.max(channels[0], Math.max(channels[1], channels[2])) >= 96);
			expected.putInt(kept ? picture.duplicate().order(ByteOrder.BIG_ENDIAN).getInt(i) : byDefinition(channels, alpha));
		}
		expected.flip();
		return expected;
	}

	private static void makeBlends() {
		for (int channel = 0; channel < 96; channel++) {
			for (int alpha = 0; alpha < 256; alpha++) {
				for (int i = 0; i <= 20; i++) {
					BLENDS[channel][alpha][i] = UiLinearAlpha.linearBlend(channel, alpha / 255f, i * 8);
				}
			}
		}
	}

	@Test
	public void everyAlphaIsRewrittenByTheDefinition() {
		makeBlends();
		for (final ByteOrder order : new ByteOrder[] { ByteOrder.LITTLE_ENDIAN, ByteOrder.BIG_ENDIAN }) {
			final ByteBuffer picture = picture(7, order);
			final ByteBuffer expected = expected(picture);
			UiLinearAlpha.apply(picture, WIDTH, 512);
			assertEquals(expected, picture);
		}
	}

	@Test
	public void picturesRewrittenAtTheSameTimeComeOutAsOneAfterTheOther() throws Exception {
		final ExecutorService threads = Executors.newFixedThreadPool(4);
		try {
			UiLinearAlpha.dropTables();
			final List<Future<ByteBuffer>> together = new ArrayList<>();
			for (int i = 0; i < 24; i++) {
				final int seed = i % 6;
				together.add(threads.submit(() -> {
					final ByteBuffer picture = picture(seed, ByteOrder.nativeOrder());
					UiLinearAlpha.apply(picture, WIDTH, 512);
					return picture;
				}));
			}
			for (int i = 0; i < together.size(); i++) {
				final ByteBuffer alone = picture(i % 6, ByteOrder.nativeOrder());
				UiLinearAlpha.apply(alone, WIDTH, 512);
				assertEquals(alone, together.get(i).get());
			}
		}
		finally {
			threads.shutdownNow();
		}
	}

	@Test
	public void theTablesOfAllDarkPairsTakeFewMegabytes() {
		final ByteBuffer picture = ByteBuffer.allocateDirect(4 * 96 * 254).order(ByteOrder.nativeOrder());
		for (int alpha = 1; alpha < 255; alpha++) {
			for (int value = 0; value < 96; value++) {
				picture.put((byte) value).put((byte) value).put((byte) value).put((byte) alpha);
			}
		}
		picture.flip();
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory
				.getThreadMXBean();
		UiLinearAlpha.dropTables();
		final long before = threads.getThreadAllocatedBytes(Thread.currentThread().getId());

		UiLinearAlpha.apply(picture, 96, 254);

		final long taken = threads.getThreadAllocatedBytes(Thread.currentThread().getId()) - before;
		UiLinearAlpha.dropTables();
		assertTrue(taken < (6L << 20), "bytes " + taken);
	}
}
