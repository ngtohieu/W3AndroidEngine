package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerGameResult;

class MeleeUILeaveTest {
	@Test
	void aPlayerWhoLeavesALanGameIsNotKeptWaitingForTheTurnThatNeverComes() {
		assertTrue(MeleeUI.opensAfterLeave(true, false, 1));
		assertFalse(MeleeUI.opensAfterLeave(false, false, 1));
		assertTrue(MeleeUI.opensAfterLeave(false, true, 1));
		assertTrue(MeleeUI.opensAfterLeave(false, false, 300));
	}

	@Test
	void theScoreScreenOfAPlayerWhoLeftANetworkGameShowsADefeat() {
		assertEquals(CPlayerGameResult.DEFEAT, MeleeScoreScreen.ownResult(null, true));
		assertEquals(CPlayerGameResult.VICTORY, MeleeScoreScreen.ownResult(CPlayerGameResult.VICTORY, true));
		assertNull(MeleeScoreScreen.ownResult(null, false));
	}
}
