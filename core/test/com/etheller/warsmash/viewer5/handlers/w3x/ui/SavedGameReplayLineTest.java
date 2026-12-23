package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SavedGameReplayLineTest {
	@Test
	void theLineUnderTheReplaysNamesTheProblem() {
		assertEquals("", SavedGameDialog.replayLine(null, true, false, "Try?"));
		assertEquals("Try?", SavedGameDialog.replayLine("map gone", true, false, "Try?"));
		assertEquals("map gone", SavedGameDialog.replayLine("map gone", true, true, "Try?"));
		assertEquals("damaged", SavedGameDialog.replayLine("damaged", false, false, "Try?"));
	}
}
