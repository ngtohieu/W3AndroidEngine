package com.etheller.warsmash.viewer5.handlers.blp;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.tga.TgaFile;

/** Whole pictures of the kinds custom maps bring, each pixel compared with what was put in. */
class UnusualPicturesTest {
	private static final int[][] SIZES = { { 1, 1 }, { 1, 7 }, { 5, 1 }, { 3, 5 }, { 13, 9 }, { 64, 64 }, { 130, 3 },
			{ 300, 170 } };

	/** A pixel of the picture all tests draw: opaque and half transparent ones, in runs of three. */
	private static int argb(final int x, final int y) {
		final int step = x / 3;
		return ((((step + y) % 2) == 0 ? 0xFF : 0) << 24) | ((step * 8) & 0xF8) << 16 | ((y * 8) & 0xF8) << 8
				| (((step + y) * 8) & 0xF8);
	}

	private static int expected(final int x, final int y, final int bits, final boolean alpha) {
		final int argb = argb(x, y);
		if (bits == 8) {
			final int grey = argb & 0xFF;
			return 0xFF000000 | (grey << 16) | (grey << 8) | grey;
		}
		int color = argb & 0xFFFFFF;
		if (bits == 16) {
			color |= (color >> 5) & 0x070707;
		}
		return alpha ? (argb & 0xFF000000) | color : 0xFF000000 | color;
	}

	@Test
	void everyTgaIsReadPixelForPixel() throws IOException {
		for (final int[] size : SIZES) {
			for (final int bits : new int[] { 8, 16, 24, 32 }) {
				for (final boolean packed : new boolean[] { false, true }) {
					for (int origin = 0; origin < 4; origin++) {
						for (final boolean alpha : bits == 16 ? new boolean[] { false, true }
								: new boolean[] { bits == 32 }) {
							final String what = size[0] + "x" + size[1] + ", " + bits + " bits, packed " + packed
									+ ", origin " + origin + ", alpha " + alpha;
							final byte[] file = tga(size[0], size[1], bits, packed, origin, alpha);
							final ArgbImage image = TgaFile.readTGAPixels(what, new ByteArrayInputStream(file));
							final BufferedImage awt = TgaFile.readTGA(what, new ByteArrayInputStream(file));
							for (int y = 0; y < size[1]; y++) {
								for (int x = 0; x < size[0]; x++) {
									final int pixel = expected(x, y, bits, alpha);
									assertEquals(Integer.toHexString(pixel), Integer.toHexString(image.getRGB(x, y)),
											what + " at " + x + "," + y);
									assertEquals(pixel, awt.getRGB(x, y), what);
								}
							}
						}
					}
				}
			}
		}
	}

	@Test
	void everyPalettedBlpIsReadPixelForPixel() throws IOException {
		for (final int[] size : SIZES) {
			for (final int alphaBits : new int[] { 0, 1, 4, 8 }) {
				// one level, all of them, and a header that speaks of more levels than there are or of none
				for (final int[] levels : new int[][] { { 1, 0 }, { 1, 1 }, { 16, 1 }, { 16, 0 }, { 2, 1 } }) {
					final int stored = Math.min(levels[0], MipLevels.levelCount(size[0], size[1]));
					final String what = size[0] + "x" + size[1] + ", alpha " + alphaBits + ", levels " + stored + ", flag "
							+ levels[1];
					final BlpDecoder blp = BlpDecoder.decode(blp(size[0], size[1], alphaBits, stored, levels[1]), 0, true);
					assertEquals(levels[1] == 0 ? 1 : stored, blp.getLevels().count(), what);
					for (int level = 0; level < blp.getLevels().count(); level++) {
						final int width = Math.max(1, size[0] >> level);
						final int height = Math.max(1, size[1] >> level);
						assertEquals(width, blp.getLevels().getWidth(level), what);
						assertEquals(height, blp.getLevels().getHeight(level), what);
						final ByteBuffer rgba = blp.getLevels().getRgba(level);
						for (int i = 0; i < (width * height); i++) {
							final int index = (i + level) & 0xFF;
							final int alpha = alphaBits == 0 ? 0xFF
									: alphaBits == 8 ? i & 0xFF : alphaBits == 4 ? (i & 0xF) * 17 : (i & 1) * 0xFF;
							assertArrayEquals(new byte[] { (byte) index, (byte) (index + 1), (byte) (index + 2), (byte) alpha },
									new byte[] { rgba.get(i * 4), rgba.get((i * 4) + 1), rgba.get((i * 4) + 2),
											rgba.get((i * 4) + 3) },
									what + ", level " + level + ", pixel " + i);
						}
					}
				}
			}
		}
	}

	@Test
	void aJpegBlpOfAnySizeIsRead() throws IOException {
		for (final int[] size : SIZES) {
			final BufferedImage grey = new BufferedImage(size[0], size[1], BufferedImage.TYPE_BYTE_GRAY);
			for (int i = 0; i < (size[0] * size[1]); i++) {
				grey.getRaster().setSample(i % size[0], i / size[0], 0, 0x60);
			}
			final ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
			ImageIO.write(grey, "jpg", jpeg);
			final ByteBuffer file = header(size[0], size[1], 0, 0, 0, 160 + jpeg.size());
			file.putInt(0);
			level(file, 0, jpeg.toByteArray());
			file.flip();
			final BlpDecoder blp = BlpDecoder.decode(file, 0, true);
			assertEquals(size[0], blp.getWidth());
			assertEquals(size[1], blp.getHeight());
			final ByteBuffer rgba = blp.getRgba();
			for (int i = 0; i < (size[0] * size[1]); i++) {
				assertEquals(0x60, rgba.get(i * 4) & 0xFF, 2, size[0] + "x" + size[1] + ", pixel " + i);
				assertEquals(0xFF, rgba.get((i * 4) + 3) & 0xFF);
			}
		}
	}

	/** The picture in the order the origin bits give (1 from the right, 2 from the top), after an ID text. */
	private static byte[] tga(final int width, final int height, final int bits, final boolean packed, final int origin,
			final boolean alpha) {
		final ByteArrayOutputStream out = new ByteArrayOutputStream();
		final int bytes = bits / 8;
		final byte[] header = new byte[18];
		header[0] = 5;
		header[2] = (byte) ((bits == 8 ? 3 : 2) + (packed ? 8 : 0));
		header[12] = (byte) width;
		header[13] = (byte) (width >> 8);
		header[14] = (byte) height;
		header[15] = (byte) (height >> 8);
		header[16] = (byte) bits;
		header[17] = (byte) ((origin << 4) | (alpha ? (bits == 16 ? 1 : 8) : 0));
		out.writeBytes(header);
		out.writeBytes(new byte[5]);
		final byte[][] samples = new byte[width * height][];
		for (int i = 0; i < samples.length; i++) {
			final int x = (origin & 1) == 0 ? i % width : width - 1 - (i % width);
			final int y = (origin & 2) != 0 ? i / width : height - 1 - (i / width);
			samples[i] = sample(argb(x, y), bits);
		}
		if (!packed) {
			for (final byte[] sample : samples) {
				out.writeBytes(sample);
			}
			return out.toByteArray();
		}
		// Runs go on over the end of a row, as many programs write them; single pixels are kept as they are.
		int at = 0;
		while (at < samples.length) {
			int run = 1;
			while (((at + run) < samples.length) && (run < 128) && java.util.Arrays.equals(samples[at], samples[at + run])) {
				run++;
			}
			if (run > 1) {
				out.write(0x80 | (run - 1));
				out.writeBytes(samples[at]);
			}
			else {
				out.write(0);
				out.write(samples[at], 0, bytes);
			}
			at += run;
		}
		// Programs put a footer behind the picture.
		out.writeBytes(new byte[8]);
		out.writeBytes("TRUEVISION-XFILE.\0".getBytes());
		return out.toByteArray();
	}

	private static byte[] sample(final int argb, final int bits) {
		switch (bits) {
		case 8:
			return new byte[] { (byte) argb };
		case 16: {
			final int value = ((argb >>> 31) << 15) | (((argb >> 19) & 0x1F) << 10) | (((argb >> 11) & 0x1F) << 5)
					| ((argb >> 3) & 0x1F);
			return new byte[] { (byte) value, (byte) (value >> 8) };
		}
		case 24:
			return new byte[] { (byte) argb, (byte) (argb >> 8), (byte) (argb >> 16) };
		default:
			return new byte[] { (byte) argb, (byte) (argb >> 8), (byte) (argb >> 16), (byte) (argb >> 24) };
		}
	}

	private static ByteBuffer blp(final int width, final int height, final int alphaBits, final int levels,
			final int mipFlag) {
		final ByteBuffer file = header(width, height, 1, alphaBits, mipFlag, 156 + 1024 + (width * height * 4) + 64);
		for (int i = 0; i < 256; i++) {
			file.put((byte) (i + 2)).put((byte) (i + 1)).put((byte) i).put((byte) 0);
		}
		for (int level = 0; level < levels; level++) {
			final int pixels = Math.max(1, width >> level) * Math.max(1, height >> level);
			final byte[] data = new byte[pixels + (((pixels * alphaBits) + 7) / 8)];
			for (int i = 0; i < pixels; i++) {
				data[i] = (byte) (i + level);
				if (alphaBits > 0) {
					data[pixels + ((i * alphaBits) / 8)] |= (i & ((1 << alphaBits) - 1)) << ((i * alphaBits) % 8);
				}
			}
			level(file, level, data);
		}
		file.flip();
		return file;
	}

	private static ByteBuffer header(final int width, final int height, final int content, final int alphaBits,
			final int mipFlag, final int size) {
		final ByteBuffer file = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
		file.putInt(0x31504C42).putInt(content).putInt(alphaBits).putInt(width).putInt(height).putInt(4).putInt(mipFlag);
		file.position(156);
		return file;
	}

	private static void level(final ByteBuffer file, final int level, final byte[] data) {
		file.putInt(28 + (level * 4), file.position()).putInt(92 + (level * 4), data.length);
		file.put(data);
	}
}
