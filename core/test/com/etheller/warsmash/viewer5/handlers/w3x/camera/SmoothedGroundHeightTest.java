package com.etheller.warsmash.viewer5.handlers.w3x.camera;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SmoothedGroundHeightTest {
	/** A lake bed 240 deep to the right of x = 0. */
	private final GameCameraManager.GroundHeight lake = (x, y) -> Math.max(-240, Math.min(0, (-x * 240) / 128f));

	@Test
	void overAWideLakeTheCameraFollowsTheBed() {
		assertEquals(-240, new SmoothedGroundHeight(this.lake).at(2560, 0), 0.5f);
	}

	@Test
	void theShoreIsBlurred() {
		final SmoothedGroundHeight height = new SmoothedGroundHeight(this.lake);
		assertEquals(0, height.at(-1280, 0), 3);
		assertEquals(-86, height.at(-128, 0), 15);
		assertEquals(-175, height.at(384, 0), 15);
	}
}
