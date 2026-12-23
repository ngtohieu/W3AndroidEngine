package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;

/** A straight stretch of a way that was found leads past standing units, never over a corner of the cells they hold. */
class StraightWayPastUnitsTest {
	private static final int CELLS = 40;
	private static final float SIZE = CELLS * 32f;

	@Test
	void noStretchCrossesTheCellsOfAStandingUnit() throws IOException {
		final Random random = new Random(20261223L);
		final List<String> crossed = new ArrayList<>();
		int stretches = 0;
		for (int map = 0; map < 300; map++) {
			final PathingGrid grid = CPathfindingEquivalenceTest.grid(CELLS, CELLS, new short[CELLS * CELLS]);
			final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, SIZE, SIZE), 64f);
			final List<CUnit> units = new ArrayList<>();
			for (int i = 0; i < 12; i++) {
				final CUnit unit = CPathfindingCrowdEquivalenceTest.unit(300 + (random.nextFloat() * 680),
						300 + (random.nextFloat() * 680), 16f, MovementType.FOOT);
				units.add(unit);
				collision.addUnit(unit);
			}
			final CSimulation simulation = TestObjects.allocate(CSimulation.class);
			TestObjects.set(simulation, "units", new ArrayList<CUnit>());
			TestObjects.set(simulation, "players", new ArrayList<Object>(java.util.Collections.nCopies(16, null)));
			final CPathfindingProcessor processor = new CPathfindingProcessor(grid, collision,
					new CPathfindingProcessor.SharedGraph());
			final CPathfindingEquivalenceTest.Result result = new CPathfindingEquivalenceTest.Result();
			final float startX = 100 + (random.nextFloat() * 100);
			final float startY = 100 + (random.nextFloat() * 1000);
			processor.findNaiveSlowPath(null, null, startX, startY,
					new CPathPoint(1080 + (random.nextFloat() * 100), 100 + (random.nextFloat() * 1000)),
					MovementType.FOOT, 16f, true, new CPathfindingEquivalenceTest.RecordingMove(result));
			// a unit made here counts as walking in the first ticks
			for (int tick = 100; (tick < 500) && (result.waypoints == null); tick++) {
				TestObjects.set(simulation, "gameTurnTick", tick);
				processor.update(simulation);
			}
			assertTrue(result.reachesGoal, "map " + map);
			float x = startX;
			float y = startY;
			for (final CPathPoint point : result.waypoints) {
				if (crosses(grid, units, x, y, point.x, point.y)) {
					crossed.add("map " + map + ": " + x + "," + y + " to " + point.x + "," + point.y);
				}
				stretches++;
				x = point.x;
				y = point.y;
			}
		}
		assertTrue(stretches > 400, stretches + " stretches");
		assertEquals(List.of(), crossed);
	}

	private static boolean crosses(final PathingGrid grid, final List<CUnit> units, final float x0, final float y0,
			final float x1, final float y1) {
		final int steps = (int) (StrictMath.hypot(x1 - x0, y1 - y0) * 4) + 1;
		for (int step = 1; step <= steps; step++) {
			final int cellX = grid.getFootprintCellX(x0 + (((x1 - x0) * step) / steps), 2);
			final int cellY = grid.getFootprintCellY(y0 + (((y1 - y0) * step) / steps), 2);
			for (final CUnit unit : units) {
				if ((Math.abs(cellX - grid.getFootprintCellX(unit.getX(), 2)) < 2)
						&& (Math.abs(cellY - grid.getFootprintCellY(unit.getY(), 2)) < 2)) {
					return true;
				}
			}
		}
		return false;
	}
}
