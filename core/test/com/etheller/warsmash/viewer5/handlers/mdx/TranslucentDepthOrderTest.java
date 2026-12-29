package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

public class TranslucentDepthOrderTest {
	@Test
	public void aNearerGlowIsDrawnAfterTheSmokeAndAFartherGeosetBeforeIt() {
		// The fixed order: blended geoset, additive glow, modulating smoke.
		final float[] nearness = { -20f, 40f, 10f };
		final int[] order = { 0, 1, 2 };
		TranslucentDepthOrder.sort(order, 3, new int[3], nearness);
		assertEquals(Arrays.toString(new int[] { 0, 2, 1 }), Arrays.toString(order));
	}

	@Test
	public void thePriorityPlaneComesBeforeTheDepthAndEqualsKeepTheirPlaces() {
		final int[] order = { 0, 1, 2, 3 };
		TranslucentDepthOrder.sort(order, 4, new int[] { 1, 0, 0, 0 }, new float[] { -5f, 7f, 7f, 3f });
		assertEquals(Arrays.toString(new int[] { 3, 1, 2, 0 }), Arrays.toString(order));
	}

	@Test
	public void whatIsLeftOutStaysOutOfTheOrder() {
		// Only the first two places are of shown items; the third holds what an instance before left there.
		final int[] order = { 3, 1, 0 };
		TranslucentDepthOrder.sort(order, 2, new int[4], new float[] { -9f, 5f, 0f, 8f });
		assertEquals(Arrays.toString(new int[] { 1, 3, 0 }), Arrays.toString(order));
	}

	@Test
	public void neighboursOfOneKindMakeARun() {
		final int[] kinds = { 0, 1, 0, 1, 3 };
		final int[] order = { 0, 2, 3, 1, 4 };
		assertEquals(2, TranslucentDepthOrder.runEnd(order, 0, 5, kinds));
		assertEquals(4, TranslucentDepthOrder.runEnd(order, 2, 5, kinds));
		assertEquals(5, TranslucentDepthOrder.runEnd(order, 4, 5, kinds));
		assertEquals(3, TranslucentDepthOrder.runEnd(order, 2, 3, kinds));
	}
}
