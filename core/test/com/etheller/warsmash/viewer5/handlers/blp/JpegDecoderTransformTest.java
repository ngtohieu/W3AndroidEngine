package com.etheller.warsmash.viewer5.handlers.blp;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Random;

import org.junit.jupiter.api.Test;

/** The decoder leaves out what adds nothing; its samples stay those of the whole transform, to the last bit. */
class JpegDecoderTransformTest {
	private static final int BLOCKS = 24;
	private static final int[] ZIGZAG = { 0, 1, 8, 16, 9, 2, 3, 10, 17, 24, 32, 25, 18, 11, 4, 5, 12, 19, 26, 33, 40, 48,
			41, 34, 27, 20, 13, 6, 7, 14, 21, 28, 35, 42, 49, 56, 57, 50, 43, 36, 29, 22, 15, 23, 30, 37, 44, 51, 58,
			59, 52, 45, 38, 31, 39, 46, 53, 60, 61, 54, 47, 55, 62, 63 };

	@Test
	void theSamplesAreThoseOfTheWholeTransform() throws IOException {
		final Random random = new Random(7);
		for (int image = 0; image < 40; image++) {
			final int[] quantization = new int[64];
			for (int i = 0; i < 64; i++) {
				quantization[i] = 1 + random.nextInt(40);
			}
			final int[][] blocks = new int[BLOCKS * BLOCKS][64];
			for (final int[] block : blocks) {
				block[0] = random.nextInt(400) - 200;
				for (int count = random.nextInt(1 + (image * 2)); count > 0; count--) {
					block[random.nextInt(64)] = random.nextInt(60) - 30;
				}
			}
			assertArrayEquals(transform(blocks, quantization), JpegDecoder.decode(encode(blocks, quantization))
					.getComponents());
		}
	}

	private static byte[] transform(final int[][] blocks, final int[] quantization) {
		final int size = BLOCKS * 8;
		final byte[] samples = new byte[size * size];
		for (int b = 0; b < blocks.length; b++) {
			final float[] rows = new float[64];
			for (int y = 0; y < 8; y++) {
				for (int x = 0; x < 8; x++) {
					float sum = 0;
					for (int u = 0; u < 8; u++) {
						sum += cosine(x, u) * blocks[b][(y * 8) + u] * quantization[(y * 8) + u];
					}
					rows[(y * 8) + x] = sum;
				}
			}
			for (int y = 0; y < 8; y++) {
				for (int x = 0; x < 8; x++) {
					float sum = 0;
					for (int v = 0; v < 8; v++) {
						sum += cosine(y, v) * rows[(v * 8) + x];
					}
					samples[((((b / BLOCKS) * 8) + y) * size) + ((b % BLOCKS) * 8) + x] = (byte) Math.max(0,
							Math.min(255, Math.round(sum + 128)));
				}
			}
		}
		return samples;
	}

	private static float cosine(final int x, final int u) {
		final double scale = u == 0 ? Math.sqrt(0.5) : 1.0;
		return (float) (scale * Math.cos(((2 * x) + 1) * u * Math.PI / 16) / 2);
	}

	/** One gray component; its tables have codes of 4 bits and of 9, a DC symbol being its code. */
	private static byte[] encode(final int[][] blocks, final int[] quantization) {
		final ByteArrayOutputStream out = new ByteArrayOutputStream();
		write(out, 0xFF, 0xD8, 0xFF, 0xDB, 0, 67, 0);
		for (int i = 0; i < 64; i++) {
			out.write(quantization[ZIGZAG[i]]);
		}
		final int size = BLOCKS * 8;
		write(out, 0xFF, 0xC0, 0, 11, 8, size >> 8, size & 0xFF, size >> 8, size & 0xFF, 1, 1, 0x11, 0);
		write(out, 0xFF, 0xC4, 0, 19 + 12, 0x00, 0, 0, 0, 12, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
		for (int i = 0; i < 12; i++) {
			out.write(i);
		}
		write(out, 0xFF, 0xC4, (19 + 256) >> 8, (19 + 256) & 0xFF, 0x10, 0, 0, 0, 8, 0, 0, 0, 0, 248, 0, 0, 0, 0, 0, 0,
				0);
		for (int i = 0; i < 256; i++) {
			out.write(i);
		}
		write(out, 0xFF, 0xDA, 0, 8, 1, 1, 0, 0, 63, 0);
		final Bits bits = new Bits(out);
		int previous = 0;
		for (final int[] block : blocks) {
			final int difference = block[0] - previous;
			previous = block[0];
			bits.put(length(difference), 4);
			bits.putValue(difference);
			int run = 0;
			for (int k = 1; k < 64; k++) {
				final int value = block[ZIGZAG[k]];
				if (value == 0) {
					run++;
					continue;
				}
				for (; run > 15; run -= 16) {
					bits.putAc(0xF0);
				}
				bits.putAc((run << 4) | length(value));
				bits.putValue(value);
				run = 0;
			}
			if (run > 0) {
				bits.putAc(0);
			}
		}
		bits.put(0x7F, 7);
		write(out, 0xFF, 0xD9);
		return out.toByteArray();
	}

	private static int length(final int value) {
		return 32 - Integer.numberOfLeadingZeros(Math.abs(value));
	}

	private static void write(final ByteArrayOutputStream out, final int... bytes) {
		for (final int value : bytes) {
			out.write(value);
		}
	}

	private static final class Bits {
		private final ByteArrayOutputStream out;
		private int buffer;
		private int count;

		Bits(final ByteArrayOutputStream out) {
			this.out = out;
		}

		void put(final int value, final int length) {
			for (int i = length - 1; i >= 0; i--) {
				this.buffer = (this.buffer << 1) | ((value >> i) & 1);
				if (++this.count == 8) {
					this.out.write(this.buffer);
					if (this.buffer == 0xFF) {
						this.out.write(0);
					}
					this.buffer = 0;
					this.count = 0;
				}
			}
		}

		void putAc(final int symbol) {
			if (symbol < 8) {
				put(symbol, 4);
			}
			else {
				put(256 + symbol - 8, 9);
			}
		}

		void putValue(final int value) {
			final int length = length(value);
			put(value < 0 ? (value + (1 << length)) - 1 : value, length);
		}
	}
}
