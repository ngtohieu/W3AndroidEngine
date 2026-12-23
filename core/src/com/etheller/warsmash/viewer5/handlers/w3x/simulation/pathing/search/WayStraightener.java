package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;

/** Lets a unit that has come to a point of its local way leave out the points it can walk past in a straight line. */
public final class WayStraightener {
	private WayStraightener() {
	}

	/**
	 * The farthest point of the way, looked for from its end back to the given next one, that the unit can walk to
	 * straight from x, y; the next one when there is none.
	 */
	public static int farthestInLine(final PathingGrid grid, final LocalField field, final float x, final float y,
			final SearchPath way, final int next) {
		for (int i = way.size() - 1; i > next; i--) {
			if (isLineFree(grid, field, x, y, way.getX(i), way.getY(i))) {
				return i;
			}
		}
		return next;
	}

	/** Whether the unit can stand at every point of the line one cell apart and at its end. */
	public static boolean isLineFree(final PathingGrid grid, final LocalField field, final float fromX,
			final float fromY, final float toX, final float toY) {
		final float dx = toX - fromX;
		final float dy = toY - fromY;
		final float length = (float) Math.sqrt((dx * dx) + (dy * dy));
		final int steps = (int) (length / PathSearchConstants.CELL_SIZE);
		for (int i = 1; i <= steps; i++) {
			final float part = (i * PathSearchConstants.CELL_SIZE) / length;
			if (!field.isFree(grid.getCellX(fromX + (dx * part)), grid.getCellY(fromY + (dy * part)))) {
				return false;
			}
		}
		return field.isFree(grid.getCellX(toX), grid.getCellY(toY));
	}
}
