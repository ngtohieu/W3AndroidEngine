package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWayGates;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;

/** How the searches of several players share a tick. */
class CPathfindingTurnsTest {
	private static final int SIZE = 96;
	private static final float CELL = 32f;

	private static final class RecordingMove extends CBehaviorMove {
		private final int[] tick;
		private final int[] answered;
		private final int index;

		RecordingMove(final int[] tick, final int[] answered, final int index) {
			super(null);
			this.tick = tick;
			this.answered = answered;
			this.index = index;
		}

		@Override
		public void pathFound(final CPathPoint searchedGoal, final List<CPathPoint> waypoints,
				final boolean reachesGoal, final CSimulation simulation) {
			this.answered[this.index] = this.tick[0];
		}
	}

	private static PathingGrid twoWalls() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = SIZE;
		wpm.getSize()[1] = SIZE;
		final short[] pathing = new short[SIZE * SIZE];
		for (int y = 0; y < (SIZE - 6); y++) {
			pathing[(y * SIZE) + 30] = (short) (PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE);
			pathing[((SIZE - 1 - y) * SIZE) + 60] = (short) (PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE);
		}
		wpm.setPathing(pathing);
		return new PathingGrid(wpm, new float[] { 0, 0 });
	}

	/** Players with searches round two long walls; the tick each search was answered in. */
	private static int[][] run(final int[] searches, final boolean together) throws IOException {
		final PathingGrid grid = twoWalls();
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, SIZE * CELL, SIZE * CELL), 64f);
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "wayGates", new CWayGates());
		final CPathfindingProcessor.SharedGraph graph = new CPathfindingProcessor.SharedGraph();
		final CPathfindingProcessor[] processors = new CPathfindingProcessor[searches.length];
		final int[] tick = { 0 };
		final int[][] answered = new int[searches.length][];
		for (int player = 0; player < searches.length; player++) {
			answered[player] = new int[searches[player]];
			Arrays.fill(answered[player], -1);
			if (searches[player] == 0) {
				continue;
			}
			processors[player] = new CPathfindingProcessor(grid, collision, graph);
			for (int i = 0; i < searches[player]; i++) {
				processors[player].findNaiveSlowPath(null, null, 40 + ((i % 4) * 20), 40 + ((i / 4) * 8),
						new CPathPoint(SIZE * CELL * 0.95f, 80), MovementType.FOOT, 8f, true,
						new RecordingMove(tick, answered[player], i));
			}
		}
		for (tick[0] = 1; tick[0] < 2000; tick[0]++) {
			TestObjects.set(simulation, "gameTurnTick", tick[0]);
			if (together) {
				CPathfindingProcessor.updateAll(processors, simulation);
			}
			else {
				for (final CPathfindingProcessor processor : processors) {
					if (processor != null) {
						processor.update(simulation);
					}
				}
			}
		}
		for (final int[] player : answered) {
			for (final int search : player) {
				assertTrue(search > 0, "every search is answered");
			}
		}
		return answered;
	}

	private static int last(final int[] ticks) {
		return Arrays.stream(ticks).max().getAsInt();
	}

	private static int lastOfAll(final int players) throws IOException {
		final int[] searches = new int[players];
		Arrays.fill(searches, 16);
		return Arrays.stream(run(searches, true)).mapToInt(CPathfindingTurnsTest::last).max().getAsInt();
	}

	@Test
	void aStepCostsTheSameHoweverManyPlayersSearch() throws IOException {
		final int two = lastOfAll(2);
		for (final int players : new int[] { 8, 11, 24 }) {
			final int ticks = lastOfAll(players);
			final double times = players / 2.0;
			assertTrue((ticks >= (two * times * 0.9)) && (ticks <= (two * times * 1.1)),
					"two players' searches took " + two + " ticks, those of " + players + " took " + ticks);
		}
	}

	@Test
	void aLonePlayerIsSearchedForAsBefore() throws IOException {
		final int[][] before = run(new int[] { 0, 12, 0 }, false);
		final int[][] now = run(new int[] { 0, 12, 0 }, true);
		assertEquals(Arrays.toString(before[1]), Arrays.toString(now[1]));
	}

	@Test
	void theTurnsAreTheSameEveryTime() throws IOException {
		final int[] players = { 6, 3, 9, 1, 5 };
		assertEquals(Arrays.deepToString(run(players, true)), Arrays.deepToString(run(players, true)));
	}

	/**
	 * Human players whose units never stop asking, and one search of a computer player, the last one: the longest time
	 * each player went without an answer.
	 */
	private static int[] longestWaits(final int humans, final float goalX) throws IOException {
		final PathingGrid grid = twoWalls();
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, SIZE * CELL, SIZE * CELL), 64f);
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "wayGates", new CWayGates());
		final CPathfindingProcessor.SharedGraph graph = new CPathfindingProcessor.SharedGraph();
		final CPathfindingProcessor[] processors = new CPathfindingProcessor[humans + 1];
		final int[] tick = { 0 };
		final int[] answered = new int[humans + 1];
		final int[] longest = new int[humans + 1];
		for (int player = 0; player <= humans; player++) {
			processors[player] = new CPathfindingProcessor(grid, collision, graph);
		}
		order(processors[humans], new RecordingMove(tick, answered, humans), goalX, false);
		for (tick[0] = 1; tick[0] <= 1000; tick[0]++) {
			TestObjects.set(simulation, "gameTurnTick", tick[0]);
			for (int player = 0; player < humans; player++) {
				while (processors[player].getMoveQueue().size() < 12) {
					order(processors[player], new RecordingMove(tick, answered, player), goalX, true);
				}
			}
			CPathfindingProcessor.updateAll(processors, simulation);
			for (int player = 0; player <= humans; player++) {
				if ((player < humans) || (answered[player] == 0)) {
					longest[player] = Math.max(longest[player], tick[0] - answered[player]);
				}
			}
		}
		return longest;
	}

	private static void order(final CPathfindingProcessor processor, final CBehaviorMove move, final float goalX,
			final boolean human) {
		processor.findNaiveSlowPath(null, null, 40, 40, new CPathPoint(goalX, 80), MovementType.FOOT, 8f, true, move, human);
	}

	@Test
	void noPlayerIsLeftOutHoweverManyOrdersTheOthersGive() throws IOException {
		for (int humans = 1; humans <= 11; humans++) {
			final int[] waits = longestWaits(humans, SIZE * CELL * 0.95f);
			for (int player = 0; player < humans; player++) {
				assertTrue(waits[player] <= (humans + 2), "of " + humans + " humans: " + Arrays.toString(waits));
			}
			// a computer player's search waits for those of the humans, but not for much longer than 40 ticks
			assertTrue(waits[humans] <= 65, "behind " + humans + " humans: " + Arrays.toString(waits));
		}
	}

	@Test
	void aHumanWithShortWaysWaitsNoLongerThanFourTicks() throws IOException {
		for (final int humans : new int[] { 2, 8, 11 }) {
			final int[] waits = longestWaits(humans, 800);
			for (int player = 0; player < humans; player++) {
				assertTrue(waits[player] <= 4, "of " + humans + " humans: " + Arrays.toString(waits));
			}
		}
	}
}
