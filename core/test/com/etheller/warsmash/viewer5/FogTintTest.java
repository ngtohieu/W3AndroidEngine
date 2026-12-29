package com.etheller.warsmash.viewer5;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Ground in fog is bluish in both graphics, not only where the Reforged cover is laid. */
class FogTintTest {
	@Test
	void theFogTintDoesNotHangOnTheReforgedCover() {
		assertTrue(Shaders.GROUND_SHADE.contains("towardsMask * fog * (1.0 - shadow.g) * (1.0 - u_noMaskTint));"));
	}
}