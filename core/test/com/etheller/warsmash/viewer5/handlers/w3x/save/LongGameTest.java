package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/**
 * Sixty minutes of a game whose script makes and takes away units, items, trees, effects, timers, triggers and all else:
 * what the game holds after them is what it held after the first ones.
 */
class LongGameTest {
	private static final int[] MINUTES = { 20, 40, 60 };
	private static final ReachableObjects[] HELD = new ReachableObjects[MINUTES.length];
	private static final long[] MEMORY = new long[MINUTES.length];
	private static LongGame game;
	private static Map<String, Integer> gone;

	@BeforeAll
	static void play() throws Exception {
		game = new LongGame();
		int played = 0;
		for (int i = 0; i < MINUTES.length; i++) {
			game.playMinutes(MINUTES[i] - played);
			played = MINUTES[i];
			MEMORY[i] = memory();
			HELD[i] = game.reachable();
			gone = HELD[i].ways(CUnit.class, CUnit::isRemovedFromGame);
			HELD[i].forgetObjects();
		}
	}

	@AfterAll
	static void end() {
		game = null;
		gone = null;
		java.util.Arrays.fill(HELD, null);
	}

	private static long memory() {
		for (int i = 0; i < 4; i++) {
			System.gc();
		}
		return (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1024;
	}

	private static void assertSteady(final String field) {
		final int[] sizes = new int[MINUTES.length];
		for (int i = 0; i < sizes.length; i++) {
			sizes[i] = HELD[i].held.getOrDefault(field, 0);
		}
		assertTrue(sizes[2] <= ((sizes[0] * 1.25f) + 20), field + " holds " + java.util.Arrays.toString(sizes));
	}

	@Test
	void theScriptRunsToTheEnd() {
		assertEquals(30 * 60, game.global("cycles"));
		for (final String counter : new String[] { "deaths", "woken", "entered", "treesDown", "dyingHandled", "said" }) {
			assertTrue(game.global(counter) > 600, counter + " " + game.global(counter));
		}
		assertTrue(game.global("built") > 200, "built " + game.global("built"));
		assertTrue(game.global("cast") > 600, "cast " + game.global("cast"));
	}

	@Test
	void unitsRemovedWhileTheyAttackLeaveNoSightOfThemBehind() {
		assertSteady("CPlayer.fogModifiers");
	}

	@Test
	void theComputerPlayerForgetsUnitsThatWereRemovedAlive() {
		assertSteady("AIController.guardPositions");
	}

	@Test
	void aTriggerForAllUnitsLetsGoOfThoseThatAreGone() {
		assertSteady("Trigger.events");
		assertSteady("CSimulation.unitInRangeEvents");
	}

	@Test
	void slowTurnsAndClimbsEndWithTheUnit() {
		assertSteady("CSimulation.flyHeightChanges");
		assertSteady("CSimulation.facingTurns");
	}

	@Test
	void groundSpellsEndWithoutAComputerPlayerToWalkOutOfThem() {
		assertSteady("CHarmfulAreas.areas");
	}

	@Test
	void unitsThatAreGoneDoNotKeepEachOther() {
		final int count = gone.values().stream().mapToInt(Integer::intValue).sum();
		assertTrue(count < 60, count + " units gone from the game are held: " + gone);
	}

	@Test
	void nothingGrowsWithTheLengthOfTheGame() {
		final Map<String, String> growing = new TreeMap<>();
		growing(growing, HELD[0].instances, HELD[1].instances, HELD[2].instances);
		growing(growing, HELD[0].held, HELD[1].held, HELD[2].held);
		// Made for a part of the map when a building first stands there; there are no more than the map has parts.
		growing.keySet().removeIf((name) -> name.contains("Bucket"));
		// One number is one box or many as the machine likes; what holds the numbers is counted above.
		growing.remove("java.lang.Integer");
		// Weak references, swept whenever a thousand more were made.
		growing.remove("BufferingRenderController.projectilesById");
		assertTrue(growing.isEmpty(), growing.toString());
		assertTrue(MEMORY[2] < (MEMORY[1] + 4000), java.util.Arrays.toString(MEMORY) + " KB after 20, 40, 60 minutes");
	}

	private static void growing(final Map<String, String> growing, final Map<String, Integer> first,
			final Map<String, Integer> second, final Map<String, Integer> third) {
		for (final Map.Entry<String, Integer> entry : third.entrySet()) {
			final int a = first.getOrDefault(entry.getKey(), 0);
			final int b = second.getOrDefault(entry.getKey(), 0);
			final int c = entry.getValue();
			if ((a < b) && (b < c) && (c > ((a * 1.1f) + 12))) {
				growing.put(entry.getKey(), a + " " + b + " " + c);
			}
		}
	}
}
