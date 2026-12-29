package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;

/** Lets a unit that has come to a point of its local way leave out the points it can walk past in a straight line. */
public final class WayStraightener {
	private static final float HALF_CELL = PathSearchConstants.CELL_SIZE / 2;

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

	/**
	 * Whether the unit can walk the line: it can stand in every cell the line comes through. Points a fixed length
	 * apart would leave out a corner of a cell that sticks into the line, and the unit would be stopped there.
	 */
	public static boolean isLineFree(final PathingGrid grid, final LocalField field, final float fromX,
			final float fromY, final float toX, final float toY) {
		final int endX = grid.getCellX(toX);
		final int endY = grid.getCellY(toY);
		if (!field.isFree(endX, endY)) {
			return false;
		}
		int cellX = grid.getCellX(fromX);
		int cellY = grid.getCellY(fromY);
		final int stepX = Integer.signum(endX - cellX);
		final int stepY = Integer.signum(endY - cellY);
		final double dx = Math.abs((double) toX - fromX);
		final double dy = Math.abs((double) toY - fromY);
		// how far the line has come at the next edge of a column and of a row, times dx * dy
		double nextX = Math.abs((grid.getWorldX(cellX) + (stepX * HALF_CELL)) - (double) fromX) * dy;
		double nextY = Math.abs((grid.getWorldY(cellY) + (stepY * HALF_CELL)) - (double) fromY) * dx;
		while ((cellX != endX) || (cellY != endY)) {
			final boolean acrossX = (cellY == endY) || ((cellX != endX) && (nextX <= nextY));
			final boolean acrossY = (cellX == endX) || ((cellY != endY) && (nextY <= nextX));
			if (acrossX && acrossY && (!field.isFree(cellX + stepX, cellY) || !field.isFree(cellX, cellY + stepY))) {
				return false;
			}
			if (acrossX) {
				cellX += stepX;
				nextX += PathSearchConstants.CELL_SIZE * dy;
			}
			if (acrossY) {
				cellY += stepY;
				nextY += PathSearchConstants.CELL_SIZE * dx;
			}
			if (!field.isFree(cellX, cellY)) {
				return false;
			}
		}
		return true;
	}
}
