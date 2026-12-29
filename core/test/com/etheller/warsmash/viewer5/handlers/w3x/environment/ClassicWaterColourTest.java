package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Classic water takes the table's deep colours as they are and limits the light on the colour, not before it. */
class ClassicWaterColourTest {
	@Test
	void theReforgedWaterAloneIsKeptFromGettingDarkerThanDmin() {
		final float[] min = { 0.5f, 0.5f, 0.8f, 1 };
		final float[] max = { 0.4f, 0.6f, 0.7f, 1 };
		Terrain.raiseToShallower(min, max);
		assertArrayEquals(new float[] { 0.5f, 0.6f, 0.8f, 1 }, max);
	}

	@Test
	void theLightIsLimitedOnTheWatersColour() {
		assertTrue(TerrainShaders.Water.vert().contains("u_objectFog > 0.5 ? max(lightFactor, 0.0)"));
		assertTrue(TerrainShaders.Water.frag.contains("min(vertexColor.rgb * shadeColor, 1.0)"));
	}
}