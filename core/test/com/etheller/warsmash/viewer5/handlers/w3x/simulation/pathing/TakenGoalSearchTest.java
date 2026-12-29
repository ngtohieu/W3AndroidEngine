package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;

/** The way to a point in the middle of a crowd is found without looking at all the ground round it. */
class TakenGoalSearchTest {
	private static final int CELLS = 200;
	private static final float GOAL_X = 5136;
	private static final float GOAL_Y = 3216;

	private final short[] pathing = new short[CELLS * CELLS];
	private int lookedAt;
	private CPathfindingEquivalenceTest.Result result;

	private void search(final int side, final float startX, final float startY) throws Exception {
		final PathingGrid grid = CPathfindingEquivalenceTest.grid(CELLS, CELLS, this.pathing);
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, CELLS * 32f, CELLS * 32f), 64f);
		for (int i = 0; i < (side * side); i++) {
			collision.addUnit(CPathfindingCrowdEquivalenceTest.unit(GOAL_X + (((i % side) - (side / 2)) * 34f),
					GOAL_Y + (((i / side) - (side / 2)) * 34f), 16f, MovementType.FOOT));
		}
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "units", new ArrayList<CUnit>());
		TestObjects.set(simulation, "players", new ArrayList<Object>(Collections.nCopies(16, null)));
		final CPathfindingProcessor processor = new CPathfindingProcessor(grid, collision,
				new CPathfindingProcessor.SharedGraph());
		this.result = new CPathfindingEquivalenceTest.Result();
		processor.findNaiveSlowPath(null, null, startX, startY, new CPathPoint(GOAL_X, GOAL_Y), MovementType.FOOT, 16f,
				true, new CPathfindingEquivalenceTest.RecordingMove(this.result));
		// a unit made here counts as walking in the first ticks
		for (int tick = 100; processor.queueLength() > 0; tick++) {
			TestObjects.set(simulation, "gameTurnTick", tick);
			processor.update(simulation);
		}
		this.lookedAt = PathBenchWorld.LOOKED_AT.getInt(processor);
	}

	private double endToGoal() {
		final CPathPoint end = this.result.waypoints.get(this.result.waypoints.size() - 1);
		return StrictMath.hypot(end.x - GOAL_X, end.y - GOAL_Y);
	}

	private double length(final float startX, final float startY) {
		double length = 0;
		float x = startX;
		float y = startY;
		for (final CPathPoint point : this.result.waypoints) {
			length += StrictMath.hypot(point.x - x, point.y - y);
			x = point.x;
			y = point.y;
		}
		return length;
	}

	/** The ends and lengths are those of the search that looked at all of it. */
	@Test
	void aCrowdOnTheGoalCostsNoMoreThanAFreeOneOnOpenGround() throws Exception {
		search(0, 500, 2000);
		final int free = this.lookedAt;
		final double[][] answers = { { 3, 81.6, 4975.8 }, { 5, 113.1, 4950.5 }, { 7, 144.9, 4925.2 },
				{ 9, 176.7, 4900.4 } };
		for (final double[] answer : answers) {
			search((int) answer[0], 500, 2000);
			assertTrue(this.lookedAt <= free, answer[0] + " units a side: " + this.lookedAt + " points, " + free
					+ " without them");
			assertEquals(answer[1], endToGoal(), 0.1, answer[0] + " units a side");
			assertEquals(answer[2], length(500, 2000), 0.1, answer[0] + " units a side");
		}
	}

	@Test
	void theWayRoundAWallToACrowdIsFoundWithHalfTheWork() throws Exception {
		for (int y = 50; y < 132; y++) {
			this.pathing[(y * CELLS) + 90] = PathingFlags.UNWALKABLE;
			this.pathing[(y * CELLS) + 91] = PathingFlags.UNWALKABLE;
		}
		search(5, 700, 3216);
		assertTrue(this.lookedAt < 8000, this.lookedAt + " points");
		assertEquals(112, endToGoal(), 0.1);
		assertEquals(5078.6, length(700, 3216), 0.1);
	}
}
