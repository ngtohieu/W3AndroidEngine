package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Vector3;

/** How dark the model shadows on the ground are. */
class ShadowStrengthTest {
	@Test
	void theStrengthIsTheDirectPartOfTheLightOnAScreensScale() {
		assertEquals(0.60f, ShadowStrength.of(1.3f, 0.2f, 1), 0.005f);
		assertEquals(0.56f, ShadowStrength.of(1.3f, 0.2f, 0.8f), 0.005f);
		assertEquals(0.53f, ShadowStrength.of(1.3f, 0.2f, 0.65f), 0.005f);
	}

	@Test
	void theStrengthGrowsWithTheSunUpToALimit() {
		assertEquals(0, ShadowStrength.of(0, 0.2f, 0.8f));
		assertEquals(0, ShadowStrength.of(0, 0, 0.8f));
		assertEquals(0, ShadowStrength.of(1, 0.2f, -0.1f));
		float last = 0;
		for (float sun = 0.05f; sun < 2; sun += 0.05f) {
			final float strength = ShadowStrength.of(sun, 0.2f, 0.8f);
			assertTrue((strength > last) && (strength < 0.75f));
			last = strength;
		}
		assertEquals(0.75f, ShadowStrength.of(100, 0.2f, 1));
		assertEquals(0.75f, ShadowStrength.of(1, 0, 1));
	}

	@Test
	void onlyTheReforgedLightSetsTheStrength() {
		final DynamicShadowManager shadows = new DynamicShadowManager();
		final Vector3 sun = new Vector3(0.6f, 0, 0.8f);
		shadows.setSunLight(sun, 0.5f);
		assertEquals(0.6f, shadows.groundShadowStrength(), 0.0001f);
		shadows.setSunLight(sun, 0);
		assertEquals(0.5f, shadows.groundShadowStrength(), 0.0001f);
		shadows.setReforgedLight(1.3f, 0.2f);
		assertEquals(ShadowStrength.of(1.3f, 0.2f, 0.8f), shadows.groundShadowStrength());
		shadows.setSunLight(sun, 0.5f);
		assertEquals(ShadowStrength.of(1.3f, 0.2f, 0.8f), shadows.groundShadowStrength());
	}
}
