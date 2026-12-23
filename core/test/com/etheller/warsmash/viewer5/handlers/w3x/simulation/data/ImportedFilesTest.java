package com.etheller.warsmash.viewer5.handlers.w3x.simulation.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.SoundFileDuration;

/**
 * What the simulation reads from the files a map brings: the cells of a pathing texture and the length of a sound. Two
 * machines with the same bytes get the same, however damaged these are and however their storage hands them out.
 */
class ImportedFilesTest {
	private static final int[] NUMBERS = { Integer.MAX_VALUE, Integer.MIN_VALUE, -1, 0x00010001, 0 };

	private static byte[] tga(final int kind, final byte[] pixels) {
		final ByteBuffer file = ByteBuffer.allocate(18 + pixels.length).order(ByteOrder.LITTLE_ENDIAN);
		file.put(2, (byte) kind).putShort(12, (short) 4).putShort(14, (short) 4).put(16, (byte) 24);
		file.position(18);
		return file.put(pixels).array();
	}

	private static byte[] blp() {
		final int first = 156 + 1024;
		final ByteBuffer file = ByteBuffer.allocate(first + 16).order(ByteOrder.LITTLE_ENDIAN);
		file.put("BLP1".getBytes()).putInt(1).putInt(0).putInt(4).putInt(4).putInt(5).putInt(0);
		file.putInt(28, first).putInt(92, 16);
		for (int i = 0; i < 256; i++) {
			file.putInt(156 + (i * 4), i * 0x010203);
		}
		for (int i = 0; i < 16; i++) {
			file.put(first + i, (byte) (i * 16));
		}
		return file.array();
	}

	private static byte[] wav() {
		final ByteBuffer file = ByteBuffer.allocate(44 + 100).order(ByteOrder.LITTLE_ENDIAN);
		file.put("RIFF".getBytes()).putInt(136).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1)
				.putShort((short) 1).putInt(100).putInt(100).putShort((short) 1).putShort((short) 8);
		return file.put("data".getBytes()).putInt(100).array();
	}

	private static byte[] mp3() {
		final byte[] file = new byte[417 * 3];
		for (int i = 0; i < 3; i++) {
			file[i * 417] = (byte) 0xFF;
			file[(i * 417) + 1] = (byte) 0xFB;
			file[(i * 417) + 2] = (byte) 0x90;
		}
		return file;
	}

	private static byte[] flac() {
		final ByteBuffer file = ByteBuffer.allocate(60);
		file.put(new byte[] { 'f', 'L', 'a', 'C', (byte) 0x80, 0, 0, 34 });
		return file.putLong(18, (44100L << 44) | (15L << 36) | 88200).array();
	}

	private static void damaged(final byte[] file, final Consumer<byte[]> check) {
		check.accept(file);
		for (int cut = 0; cut < file.length; cut += cut < 200 ? 1 : 7) {
			check.accept(Arrays.copyOf(file, cut));
		}
		for (int at = 0; at <= Math.min(200, file.length - 4); at++) {
			for (final int number : NUMBERS) {
				final byte[] other = file.clone();
				ByteBuffer.wrap(other).order(ByteOrder.LITTLE_ENDIAN).putInt(at, number);
				check.accept(other);
			}
		}
	}

	/** The file as an archive hands it out, or in small pieces as a compressed one does. */
	private static InputStream stream(final byte[] file, final boolean pieces) {
		return !pieces ? new ByteArrayInputStream(file) : new ByteArrayInputStream(file) {
			@Override
			public synchronized int read(final byte[] b, final int off, final int len) {
				return super.read(b, off, Math.min(len, 3));
			}

			@Override
			public synchronized long skip(final long n) {
				return super.skip(Math.min(n, 5));
			}

			@Override
			public synchronized int available() {
				return 0;
			}
		};
	}

	private static String cells(final String path, final byte[] file, final boolean pieces) {
		final ArgbImage texture = new CPathingTextures(new OneFile(file, pieces)).getFootprint(path);
		assertNotNull(texture);
		assertTrue((texture.getWidth() * (long) texture.getHeight()) <= (1 << 26), "size of " + path);
		final StringBuilder cells = new StringBuilder(texture.getWidth() + "x" + texture.getHeight());
		for (int y = 0; y < Math.min(16, texture.getHeight()); y++) {
			for (int x = 0; x < Math.min(16, texture.getWidth()); x++) {
				cells.append(' ').append(texture.getRGB(x, y));
			}
		}
		return cells.toString();
	}

	@Test
	void theCellsOfAPathingTexture() {
		final byte[] pixels = new byte[48];
		Arrays.fill(pixels, 9, 40, (byte) 0xFF);
		for (final byte[] file : List.of(tga(2, pixels), tga(10, new byte[] { (byte) 0x87, 1, 2, 3, (byte) 0x87, 4, 5, 6 }))) {
			assertTrue(cells("a.tga", file, false).startsWith("4x4 "));
			damaged(file, bytes -> assertEquals(cells("a.tga", bytes, false), cells("a.tga", bytes, true)));
		}
		assertTrue(cells("a.blp", blp(), false).startsWith("4x4 "));
		damaged(blp(), bytes -> assertEquals(cells("a.blp", bytes, false), cells("a.blp", bytes, true)));
	}

	/** Some platforms have a decoder for these and others have none, so that the cells would differ. */
	@Test
	void aPathingTextureOfAnotherKindIsNoneOnEveryPlatform() throws IOException {
		for (final String kind : new String[] { "png", "bmp", "gif", "jpg" }) {
			final ByteArrayOutputStream file = new ByteArrayOutputStream();
			assertTrue(ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), kind, file));
			for (final String path : new String[] { "a.blp", "a.tga", "a." + kind }) {
				assertNull(new CPathingTextures(new OneFile(file.toByteArray(), false)).get(path), kind + " as " + path);
			}
		}
		assertNull(new CPathingTextures(new OneFile(new byte[0], false)).get("a.blp"));
	}

	private static float length(final byte[] file, final boolean pieces) {
		return SoundFileDuration.read(new OneFile(file, pieces), "a.wav");
	}

	@Test
	void theLengthOfASound() {
		assertEquals(1, length(wav(), false));
		assertEquals(2, length(flac(), false));
		for (final byte[] file : List.of(wav(), mp3(), flac())) {
			assertTrue(length(file, false) > 0);
			damaged(file, bytes -> {
				final float length = length(bytes, false);
				assertTrue((length >= 0) && (length < Float.POSITIVE_INFINITY));
				assertEquals(length, length(bytes, true));
			});
		}
	}

	private static final class OneFile implements DataSource {
		private final byte[] file;
		private final boolean pieces;

		OneFile(final byte[] file, final boolean pieces) {
			this.file = file;
			this.pieces = pieces;
		}

		@Override
		public InputStream getResourceAsStream(final String filepath) {
			return stream(this.file, this.pieces);
		}

		@Override
		public File getFile(final String filepath) {
			return null;
		}

		@Override
		public File getDirectory(final String filepath) {
			return null;
		}

		@Override
		public ByteBuffer read(final String path) {
			return ByteBuffer.wrap(this.file);
		}

		@Override
		public boolean has(final String filepath) {
			return true;
		}

		@Override
		public Collection<String> getListfile() {
			return List.of();
		}

		@Override
		public void close() {
		}
	}
}
