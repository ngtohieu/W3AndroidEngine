package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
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
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor.SharedGraph;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor.SharedGraph.Heap;

/**
 * The paths and reachability answers of a game may not depend on the heap of the device it runs on (LAN games and
 * replays run on several devices): the same orders on a heap too small for the cache or the prewarm, on a roomy one,
 * and on the real one must give the same paths, however the map changes in between.
 */
class CPathfindingHeapIndependenceTest {
	private static final float CELL = 32f;
	private static final float[] COLLISIONS = { 8f, 16f, 32f };

	private static Heap heap(final long max, final long used) {
		return new Heap() {
			@Override
			public long max() {
				return max;
			}

			@Override
			public long used() {
				return used;
			}
		};
	}

	private static final class Result {
		List<CPathPoint> waypoints;
		boolean reachesGoal;
	}

	private static final class RecordingMove extends CBehaviorMove {
		private final Result result;

		RecordingMove(final Result result) {
			super(null);
			this.result = result;
		}

		@Override
		public void pathFound(final CPathPoint searchedGoal, final List<CPathPoint> waypoints,
				final boolean reachesGoal, final CSimulation simulation) {
			this.result.waypoints = new ArrayList<>(waypoints);
			this.result.reachesGoal = reachesGoal;
		}
	}

	private static PathingGrid grid(final int size) throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = size;
		wpm.getSize()[1] = size;
		final short[] pathing = new short[size * size];
		final short blocked = (short) (PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE);
		// a wall a quarter of the way in with a gap, a second one three quarters in without, and scattered blocks
		for (int y = 0; y < size; y++) {
			if ((y < ((size / 2) - 2)) || (y > ((size / 2) + 2))) {
				pathing[(y * size) + (size / 4)] = blocked;
			}
			pathing[(y * size) + ((size * 3) / 4)] = blocked;
		}
		for (int i = 0; i < ((size * size) / 40); i++) {
			final int x = (int) (((i * 2654435761L) >>> 3) % size);
			final int y = (int) (((i * 40503L * 7919L) >>> 2) % size);
			pathing[(y * size) + x] = blocked;
		}
		wpm.setPathing(pathing);
		return new PathingGrid(wpm, new float[] { 0, 0 });
	}

	private static Result search(final CPathfindingProcessor processor, final CSimulation simulation, final int turn,
			final float startX, final float startY, final float goalX, final float goalY, final float collision) {
		final Result result = new Result();
		processor.findNaiveSlowPath(null, null, startX, startY, new CPathPoint(goalX, goalY), MovementType.FOOT,
				collision, true, new RecordingMove(result));
		for (int i = 0; (i < 400) && (result.waypoints == null); i++) {
			TestObjects.set(simulation, "gameTurnTick", turn + i);
			processor.update(simulation);
		}
		assertNotNull(result.waypoints, "search did not finish");
		return result;
	}

	/** Everything the game could see of the orders below, in one text. */
	private static String play(final int size, final Heap heap, final boolean prewarm) throws IOException {
		final PathingGrid grid = grid(size);
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "wayGates", new CWayGates());
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, size * CELL, size * CELL), 64f);
		final SharedGraph graph = new SharedGraph();
		graph.useHeap(heap);
		final CPathfindingProcessor processor = new CPathfindingProcessor(grid, collision, graph);
		final StringBuilder out = new StringBuilder();
		if (prewarm) {
			for (final float size2 : COLLISIONS) {
				graph.prewarm(grid, collision, MovementType.FOOT, size2);
			}
		}
		final float far = size * CELL;
		final float[][] orders = { { far * 0.15f, far * 0.5f, far * 0.45f, far * 0.55f },
				{ far * 0.45f, far * 0.55f, far * 0.9f, far * 0.5f }, { far * 0.15f, far * 0.2f, far * 0.2f, far * 0.8f },
				{ far * 0.3f, far * 0.5f, far * 0.5f, far * 0.5f } };
		int turn = 0;
		for (int round = 0; round < 3; round++) {
			for (final float c : COLLISIONS) {
				for (final float[] order : orders) {
					final Result result = search(processor, simulation, turn, order[0], order[1], order[2],
							order[3], c);
					turn += 400;
					out.append(round).append(' ').append(c).append(' ').append(result.reachesGoal);
					for (final CPathPoint point : result.waypoints) {
						out.append(' ').append(point.x).append(',').append(point.y);
					}
					out.append('\n');
					out.append("reach ").append(graph.canReach(grid, MovementType.FOOT, c, order[0], order[1],
							order[2], order[3], 64f)).append(' ').append(graph.canReach(grid, MovementType.FOOT, c,
									order[0], order[1], far * 0.95f, far * 0.5f, 64f))
							.append('\n');
				}
			}
			// the map changes: the gap in the first wall is closed, then opened again, and the second wall is broken
			final int gapCell = (size / 2);
			final float gapX = ((size / 4) * CELL) + 16;
			if (round == 0) {
				for (int y = gapCell - 2; y <= (gapCell + 2); y++) {
					grid.setTerrainFlag(gapX, (y * CELL) + 16, PathingFlags.UNWALKABLE, true);
				}
			}
			else if (round == 1) {
				for (int y = gapCell - 2; y <= (gapCell + 2); y++) {
					grid.setTerrainFlag(gapX, (y * CELL) + 16, PathingFlags.UNWALKABLE, false);
				}
				grid.setTerrainFlag((((size * 3) / 4) * CELL) + 16, (gapCell * CELL) + 16, PathingFlags.UNWALKABLE,
						false);
			}
		}
		return out.toString();
	}

	private static void sameOnEveryHeap(final int size) throws IOException {
		final String real = play(size, Heap.RUNTIME, false);
		final String roomy = play(size, heap(1L << 40, 0), true);
		// no room for the cache, nor for what the prewarm makes ahead
		final String tight = play(size, heap(1L << 20, 1L << 20), true);
		final String tightWithoutPrewarm = play(size, heap(1L << 20, 1L << 20), false);
		// room for the cache of one entry at most, and the prewarm refused
		final String narrow = play(size, heap(64L << 20, 63L << 20), true);
		assertEquals(real, roomy);
		assertEquals(real, tight);
		assertEquals(real, tightWithoutPrewarm);
		assertEquals(real, narrow);
	}

	@Test
	void smallMapGivesTheSameAnswersOnAnyHeap() throws IOException {
		sameOnEveryHeap(48);
	}

	@Test
	void bigMapGivesTheSameAnswersOnAnyHeap() throws IOException {
		sameOnEveryHeap(640);
	}

	@Test
	void theHeapChoosesOnlyWhatIsKept() throws IOException {
		final PathingGrid grid = grid(48);
		final SharedGraph tight = new SharedGraph();
		tight.useHeap(heap(1L << 10, 0));
		tight.canReach(grid, MovementType.FOOT, 16f, 100, 100, 900, 900, 64f);
		assertEquals(0, tight.reachabilities());
		final SharedGraph roomy = new SharedGraph();
		roomy.useHeap(heap(1L << 40, 0));
		roomy.canReach(grid, MovementType.FOOT, 16f, 100, 100, 900, 900, 64f);
		assertTrue(roomy.reachabilities() > 0);
	}
}
