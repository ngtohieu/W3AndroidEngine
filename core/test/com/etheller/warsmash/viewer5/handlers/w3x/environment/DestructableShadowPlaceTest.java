package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** A gate's or tree's shadow image lies centred on it; a building's lies to the side. */
class DestructableShadowPlaceTest {
	@Test
	void theImageOfADestructableIsCentred() {
		assertEquals(10, Terrain.shadowAnchorX(20, true));
		assertEquals(10, Terrain.shadowAnchorY(20, true));
		assertEquals(6, Terrain.shadowAnchorX(20, false));
		assertEquals(14, Terrain.shadowAnchorY(20, false));
	}
}