package com.etheller.warsmash.parsers.fdf;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.utils.viewport.FitViewport;
import com.badlogic.gdx.utils.viewport.Viewport;

class FontSizeTest {
	private static int pixels(final float fdfHeight, final int lines) {
		final Viewport viewport = new FitViewport((lines * 4f) / 3f, lines);
		return GameUI.fontPixelSize(GameUI.convertY(viewport, fdfHeight));
	}

	@Test
	void theSizeIsTheNearestWholePixel() {
		assertEquals(23, pixels(0.013f, 1080));
		assertEquals(27, pixels(0.015f, 1080));
		assertEquals(20, pixels(0.011f, 1080));
		assertEquals(10, pixels(0.010f, 600));
	}

	@Test
	void aLargeTitleKeepsItsOwnSize() {
		assertEquals(72, pixels(0.04f, 1080));
		assertEquals(107, pixels(0.04f, 1600));
	}

	@Test
	void theSmallestTextHasTwoPixels() {
		assertEquals(2, pixels(0.0002f, 1080));
		assertEquals(0, pixels(0, 1080));
	}
}
