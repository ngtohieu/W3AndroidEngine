package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The lips of a cliff keep the model's normals, which darkens the edge away from the sun; only HD levels them. */
class CliffLightTest {
	@Test
	void onlyTheReforgedGroundLevelsTheCliffLips() {
		final String vert = TerrainShaders.Cliffs.vert();
		assertTrue(vert.contains("uniform float u_tileLips;"));
		assertTrue(vert.contains("if (u_tileLips > 0.5 && (vUV.y >= 0.5"));
	}
}