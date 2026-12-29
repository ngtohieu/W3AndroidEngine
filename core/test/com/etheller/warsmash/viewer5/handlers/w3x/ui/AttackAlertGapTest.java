package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** How soon a player hears again that something of theirs is attacked. */
class AttackAlertGapTest {
	private static boolean due(final float since, final float away, final boolean own) {
		return MeleeUIMinimapPanel.isAlertDue(since, away, 0, 30, own);
	}

	@Test
	void theSamePlaceWaitsLongerThanAnother() {
		assertEquals(false, due(17.5f, 0, true));
		assertEquals(true, due(18.1f, 0, true));
		assertEquals(false, due(17.5f, 300, true));
		assertEquals(false, due(13.5f, 800, true));
		assertEquals(true, due(14, 800, true));
		assertEquals(true, due(14, 4800, true));
	}

	@Test
	void anAllysPlaceWaitsTwiceAsLong() {
		assertEquals(false, due(35.5f, 0, false));
		assertEquals(true, due(36.1f, 0, false));
	}
}
