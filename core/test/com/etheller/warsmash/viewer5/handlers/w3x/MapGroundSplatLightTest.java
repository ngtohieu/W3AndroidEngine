package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.GL20;

/** A crater lies in the light of the hour like the ground; an added glow and the Reforged marks do not. */
class MapGroundSplatLightTest {
	@Test
	void aClassicCraterTakesTheLightOfTheHour() {
		assertFalse(MapGroundSplats.keepsOwnLight(false, GL20.GL_ONE_MINUS_SRC_ALPHA));
		assertTrue(MapGroundSplats.keepsOwnLight(false, GL20.GL_ONE));
		assertTrue(MapGroundSplats.keepsOwnLight(true, GL20.GL_ONE_MINUS_SRC_ALPHA));
	}
}