package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.ImageUtils.RgbaImage;

class CliffPicturesTest {
	private static ByteBuffer picture(final int width, final int height, final int... grey) {
		final ByteBuffer pixels = ByteBuffer.allocateDirect(width * height * 4);
		for (final int value : grey) {
			pixels.put((byte) value).put((byte) value).put((byte) value).put((byte) 255);
		}
		pixels.flip();
		return pixels;
	}

	private static int grey(final ByteBuffer pixels, final int size, final int x, final int y) {
		return pixels.get(((y * size) + x) * 4) & 0xFF;
	}

	@Test
	void aSmallerPictureFillsTheWholeLayer() {
		final ByteBuffer stretched = CliffPictures.stretched(picture(2, 2, 0, 200, 100, 240), 2, 2, 8);
		assertEquals(8 * 8 * 4, stretched.remaining());
		assertEquals(0, grey(stretched, 8, 0, 0));
		assertEquals(200, grey(stretched, 8, 7, 0));
		assertEquals(100, grey(stretched, 8, 0, 7));
		assertEquals(240, grey(stretched, 8, 7, 7));
		assertEquals(25, grey(stretched, 8, 2, 0));
		for (int i = 3; i < stretched.remaining(); i += 4) {
			assertEquals(255, stretched.get(i) & 0xFF);
		}
	}

	@Test
	void aPictureOfTheRightSizeIsTakenAsItIs() {
		final ByteBuffer pixels = picture(2, 2, 1, 2, 3, 4);
		assertSame(pixels, CliffPictures.stretched(pixels, 2, 2, 2));
	}

	@Test
	void onlyAPictureWithNothingToSeeIsInvisible() {
		final ByteBuffer clear = ByteBuffer.allocateDirect(2 * 2 * 4);
		assertTrue(CliffPictures.isInvisible(new RgbaImage(2, 2, clear, false)));
		clear.put(7, (byte) 1);
		assertFalse(CliffPictures.isInvisible(new RgbaImage(2, 2, clear, false)));
	}
}
