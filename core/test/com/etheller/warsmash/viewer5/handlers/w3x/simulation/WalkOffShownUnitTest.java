package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;

/**
 * A unit on its way that has just stepped onto the place of a hidden one, which is then shown there: a unit called by
 * Dark Summoning is hidden while its missile flies.
 */
class WalkOffShownUnitTest {
	private static final int CELLS = 64;

	@Test
	void aUnitOnItsWayWalksOffTheOneThatIsShownWhereItStands() throws IOException {
		final List<String> stuck = new ArrayList<>();
		int covered = 0;
		for (final float collision : new float[] { 16, 32, 48 }) {
			for (int dx = -64; dx <= 64; dx += 32) {
				for (int dy = -64; dy <= 64; dy += 32) {
					final WalkingWorld world = new WalkingWorld(CELLS, new short[CELLS * CELLS]);
					final CUnit walker = world.unit(1000, 1000, 217, 270, collision, 0.6f, 1f);
					world.order(walker, new AbilityPointTarget(600, 700));
					for (int step = 0; step < 6; step++) {
						world.step();
					}
					final CUnit shown = world.unit(walker.getX() + dx, walker.getY() + dy, 270, 270, collision, 0.6f, 1f);
					shown.setHidden(true);
					world.step();
					shown.setHidden(false);
					int shared = shared(world, walker, shown, collision);
					covered += shared > 0 ? 1 : 0;
					double apart = walker.distance(shown);
					for (int step = 0; (step < 200) && world.isWalking(walker); step++) {
						world.step();
						final int now = shared(world, walker, shown, collision);
						assertTrue((now <= shared) || (walker.distance(shown) >= apart), "it never walks further onto the other");
						shared = now;
						apart = walker.distance(shown);
					}
					if (walker.distance(600, 700) > 20) {
						stuck.add(collision + ": " + dx + " " + dy + " at " + walker.getX() + " " + walker.getY());
					}
				}
			}
		}
		assertTrue(covered > 20, "covered " + covered);
		assertEquals(List.of(), stuck);
	}

	/** The pathing cells both stand on. */
	private static int shared(final WalkingWorld world, final CUnit one, final CUnit other, final float collision) {
		final PathingGrid grid = world.simulation.getPathingGrid();
		final int cells = PathingGrid.getFootprintCells(collision);
		final int x = cells - Math.abs(grid.getFootprintCellX(one.getX(), cells) - grid.getFootprintCellX(other.getX(), cells));
		final int y = cells - Math.abs(grid.getFootprintCellY(one.getY(), cells) - grid.getFootprintCellY(other.getY(), cells));
		return Math.max(0, x) * Math.max(0, y);
	}
}
