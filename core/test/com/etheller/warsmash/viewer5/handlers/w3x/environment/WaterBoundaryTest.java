package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WaterBoundaryTest {
	@Test
	void theWaterPastThePlayableAreaIsDarkOnlyWhileTheBoundaryIsOn() {
		assertTrue(TerrainShaders.Water.frag.contains("max(clamp(min(d2.x, d2.y) / 64.0 + 1.0, 0.0, 1.0), 1.0 - u_worldFogBoundary)"));
	}
}
