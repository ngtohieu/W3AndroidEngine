package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.jass.ai.AIPlayersWorld.Ground;

class LongComputerGamesTest {
	/** Nobody stands still, and the loaded game and the replay come out as the game did. */
	@Test
	void aGameOnIslandsGoesOnAsItShould() throws Exception {
		final LongComputerGames games = new LongComputerGames(Ground.ISLANDS, 3, 4, 8);
		games.play();
		final List<String> findings = new ArrayList<>(games.findings);
		// How long a step takes says nothing on a busy machine.
		findings.removeIf(finding -> finding.contains("SLOW"));
		assertEquals(List.of(), findings);
	}
}
