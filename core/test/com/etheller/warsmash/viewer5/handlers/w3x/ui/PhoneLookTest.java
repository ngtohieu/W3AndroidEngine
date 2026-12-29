package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class PhoneLookTest {
	@Test
	void theWorkersOfAMineAreCountedInsideItsCircle() {
		final float top = MeleeUITooltips.mineCounterTop(100, 40);
		assertTrue((top < 100) && (top > 60), "between the mine and the lower edge of its circle");
		assertEquals(80, top, 0.001f);
	}

	@Test
	void anAimEndsWithTheAbilityItWasFor() {
		final Object spell = new Object();
		assertTrue(ArenaCastGuide.lost(spell, List.of()));
		assertFalse(ArenaCastGuide.lost(spell, List.of(spell)));
		assertFalse(ArenaCastGuide.lost(null, List.of()), "an aim that is not one of the hero's abilities");
	}
}
