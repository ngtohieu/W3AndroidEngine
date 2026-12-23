package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class BlobShadowColorTest {
	/** The ground under a texel of the shadow picture, as {@link SplatModel} blends it. */
	private static float shaded(final float ground, final float red, final float alpha, final float[] color) {
		final float source = red * color[0];
		final float sourceAlpha = alpha * color[3];
		return (source * sourceAlpha) + (ground * (1 - sourceAlpha));
	}

	@Test
	void aFullShadowLeavesAThirdOfTheGroundWhateverThePicturesOwnColour() {
		final float[] color = MapViewerUnits.blobShadowColor(false);
		assertArrayEquals(new float[] { 0, 0, 0, 170 / 255f }, color);
		assertEquals(1 / 3f, shaded(1, 0, 1, color), 1e-5);
		assertEquals(1 / 3f, shaded(1, 0.4f, 1, color), 1e-5);
		assertEquals(1 / 9f, shaded(shaded(1, 0, 1, color), 0, 1, color), 1e-5, "two shadows on one another");
	}

	@Test
	void theShadowOfThePackagesKeepsItsHalf() {
		assertArrayEquals(new float[] { 1, 1, 1, 0.5f }, MapViewerUnits.blobShadowColor(true));
	}
}
