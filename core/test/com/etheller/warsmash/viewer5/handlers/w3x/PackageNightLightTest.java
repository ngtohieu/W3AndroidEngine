package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.FloatBuffer;

import org.junit.jupiter.api.Test;

class PackageNightLightTest {
	/** The DE files' Lordaeron sun at midnight, with its own weak ambient part, as it is bound. */
	private static FloatBuffer light(final float intensity) {
		final FloatBuffer light = FloatBuffer.allocate(16);
		final float[] values = { 1f, 0.514f, 0.298f, intensity, 0f, 0f, 1f, 0.1f };
		for (int i = 0; i < values.length; i++) {
			light.put(8 + i, values[i]);
		}
		return light;
	}

	/** What the light gives a surface that faces it, per channel. */
	private static float given(final FloatBuffer light, final int channel) {
		return (light.get(8 + channel) * light.get(11)) + (light.get(12 + channel) * light.get(15));
	}

	@Test
	void theGroundOfADeNightIsLiftedAndPaled() {
		final FloatBuffer light = light(0.7f);
		W3xSceneWorldLightManager.adjustNightLight(light, 0, false, true, 1f);
		for (int channel = 0; channel < 3; channel++) {
			assertTrue(given(light, channel) > given(light(0.7f), channel));
		}
		assertTrue(given(light, 1) > (1.7f * given(light(0.7f), 1)));
		assertTrue((given(light, 0) / given(light, 2)) < 1.4f);
	}

	@Test
	void theDayModelsAndACaveStayAsTheFilesHaveThem() {
		final Object[][] untouched = { { light(0.7f), true, 0f }, { light(0.7f), false, 1f },
				{ light(0.05f), true, 1f } };
		for (final Object[] each : untouched) {
			final FloatBuffer light = (FloatBuffer) each[0];
			final float[] before = light.array().clone();
			W3xSceneWorldLightManager.adjustNightLight(light, 0, false, (Boolean) each[1], (Float) each[2]);
			assertArrayEquals(before, light.array());
		}
	}
}
