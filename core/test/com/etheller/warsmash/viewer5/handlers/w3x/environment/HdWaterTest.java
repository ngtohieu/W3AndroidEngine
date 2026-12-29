package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HdWaterTest {
	private static final int[] HARBOR = { 0, 102, 51, 1, 20, 10, 80, 40, 5, 50, 20, 50 };

	@Test
	void theColorComesFromTheMapAndTheOpacityFromTheDepth() {
		final float[] out = new float[4];
		HdWater.color(HARBOR, false, out);
		assertArrayEquals(new float[] { 0, 0.4f, 0.2f, 0.1f }, out, 1e-5f);
		HdWater.color(HARBOR, true, out);
		assertArrayEquals(new float[] { 0, 0.4f, 0.2f, 0.8f }, out, 1e-5f);
		assertEquals(0.2f, HdWater.reflection(HARBOR), 1e-5f);
		assertEquals(0.05f, HdWater.emission(HARBOR), 1e-5f);
	}

	@Test
	void aMapThatSetsNothingKeepsTheWaterOfItsTileset() {
		assertFalse(HdWater.overrides(HdWater.defaults()));
		assertEquals(HdWater.COUNT, HdWater.defaults().length);
		assertTrue(HdWater.overrides(HARBOR));
	}

	@Test
	void valuesOutsideTheRangeAreCut() {
		final int[] water = HARBOR.clone();
		water[HdWater.GREEN] = 300;
		water[HdWater.MAX_OPACITY] = 140;
		water[HdWater.REFLECTIVITY] = -5;
		final float[] out = new float[4];
		HdWater.color(water, true, out);
		assertEquals(1f, out[1]);
		assertEquals(1f, out[3]);
		assertEquals(0f, HdWater.reflection(water));
	}
}