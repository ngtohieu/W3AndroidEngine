package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;

/**
 * How much of the ground's brightness the fog of war leaves, by the map's "masked areas are partially visible" flag and
 * the fog and mask settings of the game.
 */
class FogBrightnessTest {
	private static final float FOGGED = 85 / 255f;

	private static float brightness(final long mapFlags, final boolean fogEnabled, final boolean fogMaskEnabled,
			final CFogState state) {
		final War3MapW3i map = TestObjects.allocate(War3MapW3i.class);
		TestObjects.set(map, "flags", mapFlags);
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		viewer.lastLoadedMapInformation = map;
		viewer.simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(viewer.simulation, "fogEnabled", fogEnabled);
		TestObjects.set(viewer.simulation, "fogMaskEnabled", fogMaskEnabled);
		final CFogState[] states = new CFogState[256];
		final byte[] shades = new byte[256];
		MapViewerVision.fillFogTables(viewer, states, shades);
		return (255 - (shades[state.getMask() & 0xFF] & 0xFF)) / 255f;
	}

	@Test
	void fogLeavesAThird() {
		assertEquals(1, brightness(0x10, true, true, CFogState.VISIBLE));
		assertEquals(FOGGED, brightness(0x10, true, true, CFogState.FOGGED));
		assertEquals(FOGGED, brightness(0, true, true, CFogState.FOGGED));
	}

	@Test
	void theMaskLeavesATenthOnlyWithTheMapsFlag() {
		assertEquals(0.098f, brightness(0x10, true, true, CFogState.MASKED), 0.0005f);
		assertEquals(0, brightness(0, true, true, CFogState.MASKED));
		assertEquals(0, brightness(~0x10L, true, true, CFogState.MASKED));
	}

	@Test
	void theFogSettingDoesNotChooseTheMask() {
		assertEquals(0.098f, brightness(0x10, false, true, CFogState.MASKED), 0.0005f);
		assertEquals(0, brightness(0, false, true, CFogState.MASKED));
	}

	@Test
	void maskedGroundIsFoggedWithoutTheMaskAndExploredGroundVisibleWithoutTheFog() {
		assertEquals(FOGGED, brightness(0x10, true, false, CFogState.MASKED));
		assertEquals(FOGGED, brightness(0, true, false, CFogState.MASKED));
		assertEquals(1, brightness(0x10, false, true, CFogState.FOGGED));
		assertEquals(1, brightness(0, false, false, CFogState.MASKED));
	}
}
