package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import com.etheller.warsmash.parsers.jass.ai.ComputerPlayersEconomyTest.Match;
import com.etheller.warsmash.parsers.jass.ai.ComputerPlayersEconomyTest.Side;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;

/**
 * Matches of 8 and 12 computer players, each with an economy and an army. With -Dendurance.manyPlayers=10
 * they are measured: time and garbage per step, and a checksum over the whole match to compare two builds by.
 */
class ManyComputerPlayersTest {
	private static final int SECOND = ComputerPlayersEnduranceTest.SECOND;

	@Test
	void twelvePlayersMineAndTheMatchRepeats() throws Exception {
		final Match first = new Match(0, false, 12);
		final Match second = new Match(0, false, 12);
		for (int i = 1; i <= (90 * SECOND); i++) {
			first.step();
			second.step();
			if ((i % (10 * SECOND)) == 0) {
				assertEquals(SimulationChecksum.compute(first.game), SimulationChecksum.compute(second.game),
						"after " + (i / SECOND) + " s");
			}
		}
		SimulationChecksum.gameClosed(first.game);
		SimulationChecksum.gameClosed(second.game);
		for (final Side side : first.sides) {
			assertTrue(side.ai.harvestJobs.size() >= 5, "player " + side.player + " has " + side.ai.harvestJobs.size() + " workers at work");
		}
	}

	@Test
	@EnabledIfSystemProperty(named = "endurance.manyPlayers", matches = "\\d+")
	void measure() throws Exception {
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long id = Thread.currentThread().getId();
		final int steps = Integer.getInteger("endurance.manyPlayers") * 60 * SECOND;
		for (final int players : new int[] { 8, 12 }) {
			final Match match = new Match(0, false, players);
			long checksum = 0;
			long time = 0;
			long bytes = 0;
			long worst = 0;
			for (int i = 1; i <= steps; i++) {
				match.scriptStep();
				final long bytesBefore = threads.getThreadAllocatedBytes(id);
				final long before = System.nanoTime();
				match.game.update();
				final long took = System.nanoTime() - before;
				bytes += threads.getThreadAllocatedBytes(id) - bytesBefore;
				time += took;
				worst = Math.max(worst, took);
				if ((i % 100) == 0) {
					checksum = (checksum * 31) + SimulationChecksum.compute(match.game);
				}
			}
			SimulationChecksum.gameClosed(match.game);
			System.out.println("MANYPLAYERS " + players + ": " + (time / steps / 1000) + " us and " + (bytes / steps)
					+ " B a step, longest " + (worst / 1000000) + " ms, checksum " + Long.toHexString(checksum));
		}
	}
}
