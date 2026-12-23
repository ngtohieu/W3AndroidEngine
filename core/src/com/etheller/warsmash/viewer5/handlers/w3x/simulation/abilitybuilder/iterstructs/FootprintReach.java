package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.iterstructs;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/**
 * Reach between two units counted from the edges of their pathing footprints. Measured: a Necromancer that looks 600
 * far raises a Footman's corpse 660 away and none 670 away; both stand on 2 x 2 pathing cells.
 */
public final class FootprintReach {
	private static final float HALF_CELL = 16f;

	private FootprintReach() {
	}

	private static float halfWidth(final CUnit unit) {
		return PathingGrid.getFootprintCells(unit.getUnitType().getCollisionSize()) * HALF_CELL;
	}

	/** Half the side of a square around the unit that touches the bounds of everything it reaches. */
	public static float searchHalfWidth(final CUnit unit, final float range) {
		// A unit's bounds are its collision size, which its footprint exceeds by half a cell at most.
		return range + halfWidth(unit) + HALF_CELL;
	}

	public static boolean canReach(final CUnit unit, final CUnit target, final float range) {
		final double dx = target.getX() - unit.getX();
		final double dy = target.getY() - unit.getY();
		final double reach = range + halfWidth(unit) + halfWidth(target);
		return ((dx * dx) + (dy * dy)) <= (reach * reach);
	}
}
