package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PortraitPressTest {
	@Test
	void thePortraitLeadsOnlyToAUnitWhosePlaceIsKnown() {
		assertTrue(MeleeUIInput.portraitLeadsTo(false, false, true));
		assertFalse(MeleeUIInput.portraitLeadsTo(false, false, false), "an enemy that left sight");
		assertFalse(MeleeUIInput.portraitLeadsTo(true, false, true), "a dead hero");
		assertFalse(MeleeUIInput.portraitLeadsTo(false, true, true), "a unit out of the world");
	}
}
