package com.etheller.warsmash.viewer5.handlers.blp;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ForkJoinPool;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/**
 * How long the ETC2 encoder takes for the kinds of pictures textures are made of, without a phone that has the format.
 * Runs only with the environment variable WARSMASH_ETC2_BENCH=true, as the build hands no system properties on to the
 * tests; a repeated run needs Gradle's --rerun. The numbers compare formats and pictures on one machine, not phones.
 */
@EnabledIfEnvironmentVariable(named = "WARSMASH_ETC2_BENCH", matches = "true")
class Etc2EncodeBenchmarkTest {
	private static final int[] SIZES = { 256, 512, 1024 };
	private static final String[] PICTURES = { "flat", "gradient", "noise", "mask" };
	private static final String[] FORMATS = { "RGB", "RGBA", "RG" };
	private static final int[] KINDS = { Etc2Encoder.KIND_RGB, Etc2Encoder.KIND_RGBA, Etc2Encoder.KIND_RG };
	private static final int[] BLOCK_BYTES = { 8, 16, 16 };
	private static final long WARM_UP_NANOS = 3_000_000_000L;
	private static final int RUNS = 15;

	@Test
	void encodingTimes() {
		warmUp();
		final StringBuilder table = new StringBuilder(String.format(Locale.ROOT,
				"ETC2 encoding, median of %d runs, %d cores, %d helper threads%n%-9s %5s %-5s %10s %8s %12s %8s%n", RUNS,
				Runtime.getRuntime().availableProcessors(), ForkJoinPool.getCommonPoolParallelism(), "picture", "size",
				"kind", "image ms", "MP/s", "mip chain ms", "MP/s"));
		for (final String picture : PICTURES) {
			for (final int size : SIZES) {
				final Chain chain = new Chain(picture(picture, size), size);
				for (int format = 0; format < FORMATS.length; format++) {
					final int of = format;
					final double image = medianMillis(() -> encodeImage(chain, of));
					final double mips = medianMillis(() -> encodeChain(chain, of));
					table.append(String.format(Locale.ROOT, "%-9s %5d %-5s %10.3f %8.1f %12.3f %8.1f%n", picture, size,
							FORMATS[format], image, (size * size) / (image * 1000), mips, chain.pixels / (mips * 1000)));
				}
			}
		}
		System.out.println(table);
	}

	/** Every format on every picture, by turns, so that no format is compiled for one kind of picture only. */
	private static void warmUp() {
		final List<Chain> chains = new ArrayList<>();
		for (final String picture : PICTURES) {
			chains.add(new Chain(picture(picture, 256), 256));
		}
		final long start = System.nanoTime();
		while ((System.nanoTime() - start) < WARM_UP_NANOS) {
			for (final Chain chain : chains) {
				for (int format = 0; format < FORMATS.length; format++) {
					encodeImage(chain, format);
					encodeChain(chain, format);
				}
			}
		}
	}

	private static double medianMillis(final Runnable encoding) {
		final long[] nanos = new long[RUNS];
		for (int run = 0; run < RUNS; run++) {
			final long start = System.nanoTime();
			encoding.run();
			nanos[run] = System.nanoTime() - start;
		}
		Arrays.sort(nanos);
		return nanos[RUNS / 2] / 1e6;
	}

	private static void encodeImage(final Chain chain, final int format) {
		final byte[] rgba = chain.levels[0];
		final int size = chain.sizes[0];
		final byte[] blocks;
		switch (KINDS[format]) {
		case Etc2Encoder.KIND_RGB:
			blocks = Etc2Encoder.encodeRgb(rgba, size, size);
			break;
		case Etc2Encoder.KIND_RGBA:
			blocks = Etc2Encoder.encodeRgba(rgba, size, size);
			break;
		default:
			blocks = Etc2Encoder.encodeRg(rgba, size, size);
			break;
		}
		assertEquals(Etc2Encoder.byteCount(size, size, BLOCK_BYTES[format]), blocks.length);
	}

	private static void encodeChain(final Chain chain, final int format) {
		final byte[][] blocks = Etc2Encoder.encodeLevels(chain.levels, chain.sizes, chain.sizes, BLOCK_BYTES[format],
				KINDS[format]);
		assertEquals(chain.levels.length, blocks.length);
		for (int level = 0; level < blocks.length; level++) {
			assertEquals(Etc2Encoder.byteCount(chain.sizes[level], chain.sizes[level], BLOCK_BYTES[format]),
					blocks[level].length);
		}
	}

	private static byte[] picture(final String name, final int size) {
		final byte[] rgba = new byte[size * size * 4];
		final Random random = new Random(size);
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				final int at = ((y * size) + x) * 4;
				switch (name) {
				case "flat":
					put(rgba, at, 200, 90, 33, 255);
					break;
				case "noise":
					put(rgba, at, random.nextInt(256), random.nextInt(256), random.nextInt(256), random.nextInt(256));
					break;
				case "mask": {
					// Leaves on a branch: smooth color cut out by discs that are either there or not.
					final int dx = (x % 32) - 16;
					final int dy = (y % 32) - 16;
					put(rgba, at, 40 + ((x * 60) / size), 90 + ((y * 100) / size), 30,
							((dx * dx) + (dy * dy)) < 150 ? 255 : 0);
					break;
				}
				default:
					put(rgba, at, (x * 255) / size, (y * 255) / size, ((x + y) * 255) / (2 * size),
							255 - ((x * 255) / size));
					break;
				}
			}
		}
		return rgba;
	}

	private static void put(final byte[] rgba, final int at, final int r, final int g, final int b, final int a) {
		rgba[at] = (byte) r;
		rgba[at + 1] = (byte) g;
		rgba[at + 2] = (byte) b;
		rgba[at + 3] = (byte) a;
	}

	/** A square image and its mip levels down to one pixel, each the average of the one before. */
	private static final class Chain {
		private final byte[][] levels;
		private final int[] sizes;
		private final int pixels;

		private Chain(final byte[] top, final int size) {
			final int count = 32 - Integer.numberOfLeadingZeros(size);
			this.levels = new byte[count][];
			this.sizes = new int[count];
			int sum = 0;
			for (int level = 0; level < count; level++) {
				this.sizes[level] = size >> level;
				this.levels[level] = level == 0 ? top : half(this.levels[level - 1], this.sizes[level]);
				sum += this.sizes[level] * this.sizes[level];
			}
			this.pixels = sum;
		}

		private static byte[] half(final byte[] from, final int size) {
			final byte[] to = new byte[size * size * 4];
			final int fromRow = size * 2 * 4;
			for (int y = 0; y < size; y++) {
				for (int x = 0; x < size; x++) {
					final int at = (y * 2 * fromRow) + (x * 2 * 4);
					for (int c = 0; c < 4; c++) {
						to[(((y * size) + x) * 4) + c] = (byte) (((from[at + c] & 0xFF) + (from[at + 4 + c] & 0xFF)
								+ (from[at + fromRow + c] & 0xFF) + (from[at + fromRow + 4 + c] & 0xFF) + 2) / 4);
					}
				}
			}
			return to;
		}
	}
}
