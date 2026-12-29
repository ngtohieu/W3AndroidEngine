package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Reforged maps leave ground out with a tile type whose picture is transparent all over. */
class GroundHoleTest {
	@Test
	void theSeeThroughTileIsFoundAmongTheTilesOfAMap() {
		final Map<String, Integer> tiles = new HashMap<>();
		tiles.put("Ldrt", 0);
		assertEquals(-1, GroundBanks.holeImage(tiles));
		tiles.put("Maph", 1);
		assertEquals(1, GroundBanks.holeImage(tiles));
	}

	@Test
	void theGroundIsLeftOutWhereNothingCoversTheHole() {
		final String shader = TerrainShaders.Terrain.fragWithHoles;
		final int cover = shader.indexOf("color.a = cover;");
		assertTrue(shader.contains("discard;"));
		assertTrue(cover > shader.indexOf("vec4(color.xyz * (1.0 - shadow), 1.0)"),
				"the lit color is opaque, so the hole has to come after it");
	}

	@Test
	void theGroundOfAMapWithoutHolesNeverDiscards() {
		final String shader = TerrainShaders.Terrain.frag;
		assertFalse(shader.contains("discard"));
		assertFalse(shader.contains("u_holeImage"));
		assertFalse(shader.contains("color.a = "));
	}
}