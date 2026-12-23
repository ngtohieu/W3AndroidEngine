package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWayGates;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;

/** Time of the two-stage search and of the one the game uses, on a maze and on an open map of 256 x 256 cells. */
class TwoStageSearchSpeedTest {
	private static final int SIZE = 256;
	private static final int SEARCHES = 60;
	private static final int ROUNDS = 15;

	private static final class AnsweredMove extends CBehaviorMove {
		private boolean answered;
		private boolean reached;

		AnsweredMove(final CUnit unit) {
			super(unit);
		}

		@Override
		public void pathFound(final CPathPoint searchedGoal, final List<CPathPoint> waypoints,
				final boolean reachesGoal, final CSimulation simulation) {
			this.answered = true;
			this.reached = reachesGoal;
		}
	}

	private static long allocated() {
		return ((com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean())
				.getThreadAllocatedBytes(Thread.currentThread().getId());
	}

	/** Places in the lower left corner of a room of the maze, open on both maps. */
	private static float place(final Random random) {
		return (random.nextInt(SIZE / 4) * 128f) + 48f;
	}

	private static void compare(final String name, final short[] pathing) {
		final PathingGrid grid = SearchMaps.grid(SIZE, SIZE, pathing);
		final CWorldCollision collision = SearchMaps.collision(grid);
		final CUnit unit = SearchMaps.unit(48f, 48f, 16f);
		final float[] places = new float[SEARCHES * 4];
		final Random random = new Random(4L);
		for (int i = 0; i < places.length; i++) {
			places[i] = place(random);
		}

		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "wayGates", new CWayGates());
		TestObjects.set(simulation, "players", new java.util.ArrayList<Object>(java.util.Collections.nCopies(16, null)));
		final CPathfindingProcessor processor = new CPathfindingProcessor(grid, collision,
				new CPathfindingProcessor.SharedGraph());
		long oldNanos = Long.MAX_VALUE;
		int oldReached = 0;
		for (int round = 0; round < ROUNDS; round++) {
			oldReached = 0;
			final long start = System.nanoTime();
			for (int i = 0; i < SEARCHES; i++) {
				final AnsweredMove move = new AnsweredMove(unit);
				processor.findNaiveSlowPath(unit, null, places[i * 4], places[(i * 4) + 1],
						new CPathPoint(places[(i * 4) + 2], places[(i * 4) + 3]), MovementType.FOOT, 16f, true, move);
				while (!move.answered) {
					processor.update(simulation);
				}
				oldReached += move.reached ? 1 : 0;
			}
			oldNanos = Math.min(oldNanos, System.nanoTime() - start);
		}

		final UnitField field = new UnitField();
		field.set(grid, collision, MovementType.FOOT, 16f, unit, null, 100);
		final TwoStageSearch search = new TwoStageSearch(grid);
		long newNanos = Long.MAX_VALUE;
		long longNanos = Long.MAX_VALUE;
		int newReached = 0;
		int longReached = 0;
		long longNodes = 0;
		long localNodes = 0;
		long bytes = 0;
		for (int round = 0; round < ROUNDS; round++) {
			longReached = 0;
			longNodes = 0;
			final long start = System.nanoTime();
			for (int i = 0; i < SEARCHES; i++) {
				search.findLongWay(MovementType.FOOT, 16f, places[i * 4], places[(i * 4) + 1], places[(i * 4) + 2],
						places[(i * 4) + 3], PathSearchConstants.LONG_LIMIT_MOVE, null);
				longReached += search.getLongSearch().isReached() ? 1 : 0;
				longNodes += search.getLongSearch().getNodesTaken();
			}
			longNanos = Math.min(longNanos, System.nanoTime() - start);
			newReached = 0;
			localNodes = 0;
			final long before = allocated();
			final long startBoth = System.nanoTime();
			for (int i = 0; i < SEARCHES; i++) {
				search.findWay(field, MovementType.FOOT, 16f, places[i * 4], places[(i * 4) + 1], places[(i * 4) + 2],
						places[(i * 4) + 3], PathSearchConstants.LONG_LIMIT_MOVE);
				newReached += search.isReached() ? 1 : 0;
				localNodes += search.getLocalNodes();
			}
			newNanos = Math.min(newNanos, System.nanoTime() - startBoth);
			bytes = allocated() - before;
		}
		System.out.printf(
				"path search, %s, per search: now %.0f us (%d of %d reached); long stage %.0f us, %d nodes (%d reached); "
						+ "long stage and all local ones %.0f us, %d local nodes (%d reached), %d bytes%n",
				name, oldNanos / 1e3 / SEARCHES, oldReached, SEARCHES, longNanos / 1e3 / SEARCHES,
				longNodes / SEARCHES, longReached, newNanos / 1e3 / SEARCHES, localNodes / SEARCHES, newReached,
				bytes / SEARCHES);
		assertTrue(bytes < (SEARCHES * 64L), "a search allocates " + (bytes / SEARCHES) + " bytes");
	}

	@Test
	void openMap() {
		compare("open map", new short[SIZE * SIZE]);
	}

	@Test
	void maze() {
		compare("maze", SearchMaps.maze(new Random(1L), SIZE));
	}
}
