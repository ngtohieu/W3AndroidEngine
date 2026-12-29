package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Queue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;

/** A search of a computer player that a human's order puts back begins again; it finds the way it would have found. */
class SearchBegunAgainTest {
	private static final int CELLS = 256;

	/** The way to a point on which another unit stands, round a wall so long that the search takes some steps. */
	private static List<CPathPoint> way(final boolean putBack) throws Exception {
		final short[] pathing = new short[CELLS * CELLS];
		for (int y = 40; y < 250; y++) {
			pathing[(y * CELLS) + 100] = (short) 0xFF;
		}
		final WalkingWorld world = new WalkingWorld(CELLS, pathing);
		final CUnit walker = world.unit(0, 1000f, 4000f, 0f, 270, 31f, 0.6f, 1.05f);
		world.unit(1, 5000f, 4000f, 0f, 0, 31f, 0.6f, 1.05f);
		world.order(walker, new AbilityPointTarget(5000f, 4000f));
		world.step();
		final CPathfindingProcessor processor = world.simulation.getPathfindingProcessors()[0];
		final Object job = ((Queue<?>) TestObjects.get(processor, "moveQueue")).peek();
		assertEquals(true, TestObjects.get(job, "jobStarted"), "the search is under way");
		if (putBack) {
			TestObjects.set(job, "preempted", true);
			TestObjects.set(job, "jobStarted", false);
			TestObjects.set(job, "searchGrid", null);
			TestObjects.set(TestObjects.get(processor, "graph"), "owner", null);
		}
		for (int i = 0; i < 100; i++) {
			world.step();
			@SuppressWarnings("unchecked")
			final List<CPathPoint> path = (List<CPathPoint>) TestObjects.get(walker.getMoveBehavior(), "path");
			if (path != null) {
				return path;
			}
		}
		throw new AssertionError("no way found");
	}

	@Test
	void theWayStillEndsBesideTheUnitOnItsGoal() throws Exception {
		final List<CPathPoint> undisturbed = way(false);
		final CPathPoint end = undisturbed.get(undisturbed.size() - 1);
		assertTrue(Math.hypot(end.x - 5000, end.y - 4000) > 31, "beside the unit");
		final List<CPathPoint> begunAgain = way(true);
		assertEquals(end.x, begunAgain.get(begunAgain.size() - 1).x);
		assertEquals(end.y, begunAgain.get(begunAgain.size() - 1).y);
	}
}
