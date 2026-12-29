package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathPoint;

/**
 * The way to the nearest place where a unit is not in the way of another one any more, for units before a gap that hold
 * each other up in a ring.
 */
final class StepAside {
	private static final int REACH = 14;
	private static final int SIZE = (2 * REACH) + 1;
	/** This much of the way of the other unit is left free. */
	private static final float WAY_LENGTH = 512f;
	private static final int NOT_A_TICK = Integer.MIN_VALUE;
	private static final int[] STEP_X = { 1, 0, -1, 0 };
	private static final int[] STEP_Y = { 0, 1, 0, -1 };

	private StepAside() {
	}

	/**
	 * Null when there is no such place near. Among units on their way that leave no free one it is a place such a unit
	 * stands on, further from the given point: that one goes out of the way in turn, and none back towards the first. The
	 * place of a unit that goes out of the way already is none: each would wait for the place of the next one, round to
	 * the first.
	 */
	static List<CPathPoint> find(final CSimulation simulation, final CUnit unit, final CUnit other,
			final List<CPathPoint> wayOfOther, final float awayFromX, final float awayFromY) {
		final PathingGrid grid = simulation.getPathingGrid();
		final int cells = PathingGrid.getFootprintCells(unit.getUnitType().getCollisionSize());
		final int firstX = grid.getFootprintCellX(unit.getX(), cells) - REACH;
		final int firstY = grid.getFootprintCellY(unit.getY(), cells) - REACH;
		final boolean[] needed = cellsOnTheWay(grid, other, wayOfOther, firstX, firstY, SIZE + cells);
		final CWorldCollision worldCollision = simulation.getWorldCollision();
		final List<CPathPoint> way = find(simulation, unit, other, cells, firstX, firstY, needed, null, NOT_A_TICK,
				0, 0, 0);
		if (way != null) {
			return way;
		}
		worldCollision.leaveOutHeldUpUnits(true);
		try {
			return find(simulation, unit, other, cells, firstX, firstY, needed,
					cellsOfUnitsSteppingAside(simulation, unit, firstX, firstY, SIZE + cells), simulation.getGameTurnTick(),
					awayFromX, awayFromY, 16 + StrictMath.hypot(unit.getX() - awayFromX, unit.getY() - awayFromY));
		}
		finally {
			worldCollision.leaveOutHeldUpUnits(false);
		}
	}

	private static List<CPathPoint> find(final CSimulation simulation, final CUnit unit, final CUnit other,
			final int cells, final int firstX, final int firstY, final boolean[] needed, final boolean[] closed,
			final int walkingTick, final float awayFromX, final float awayFromY, final double leastAway) {
		final PathingGrid grid = simulation.getPathingGrid();
		final CWorldCollision worldCollision = simulation.getWorldCollision();
		final MovementType movementType = unit.getMovementType();
		final int otherCells = PathingGrid.getFootprintCells(other.getUnitType().getCollisionSize());
		final int otherX = grid.getFootprintCellX(other.getX(), otherCells) - firstX;
		final int otherY = grid.getFootprintCellY(other.getY(), otherCells) - firstY;
		final int[] from = new int[SIZE * SIZE];
		final int[] queue = new int[SIZE * SIZE];
		final int start = (REACH * SIZE) + REACH;
		from[start] = start + 1;
		queue[0] = start;
		int count = 1;
		for (int next = 0; next < count; next++) {
			final int current = queue[next];
			final int column = current % SIZE;
			final int row = current / SIZE;
			if ((current != start) && isClear(needed, column, row, cells)
					&& (StrictMath.hypot(middleX(grid, firstX + column, cells) - awayFromX,
							middleY(grid, firstY + row, cells) - awayFromY) >= leastAway)) {
				return wayTo(grid, from, current, start, firstX, firstY, cells);
			}
			for (int i = 0; i < STEP_X.length; i++) {
				final int x = column + STEP_X[i];
				final int y = row + STEP_Y[i];
				if ((x < 0) || (y < 0) || (x >= SIZE) || (y >= SIZE) || ((x < (otherX + otherCells))
						&& (otherX < (x + cells)) && (y < (otherY + otherCells)) && (otherY < (y + cells)))) {
					continue;
				}
				final int neighbor = (y * SIZE) + x;
				if ((from[neighbor] == 0) && ((closed == null) || isClear(closed, x, y, cells))
						&& grid.isFootprintPathable(firstX + x, firstY + y, cells, movementType)
						&& !worldCollision.intersectsFootprintOtherThan(grid, middleX(grid, firstX + x, cells),
								middleY(grid, firstY + y, cells), cells, unit, null, movementType, walkingTick)) {
					from[neighbor] = current + 1;
					queue[count++] = neighbor;
				}
			}
		}
		return null;
	}

	private static List<CPathPoint> wayTo(final PathingGrid grid, final int[] from, final int end, final int start,
			final int firstX, final int firstY, final int cells) {
		final List<CPathPoint> way = new ArrayList<>();
		int step = 0;
		for (int at = end; at != start; at = from[at] - 1) {
			// only the corners of the way
			if ((at - (from[at] - 1)) != step) {
				step = at - (from[at] - 1);
				way.add(new CPathPoint(middleX(grid, firstX + (at % SIZE), cells),
						middleY(grid, firstY + (at / SIZE), cells)));
			}
		}
		// off the straight line between two of its cells the unit could touch a third
		way.add(new CPathPoint(middleX(grid, firstX + REACH, cells), middleY(grid, firstY + REACH, cells)));
		Collections.reverse(way);
		return way;
	}

	private static boolean[] cellsOnTheWay(final PathingGrid grid, final CUnit other, final List<CPathPoint> way,
			final int firstX, final int firstY, final int size) {
		final boolean[] needed = new boolean[size * size];
		final int cells = PathingGrid.getFootprintCells(other.getUnitType().getCollisionSize());
		float x = other.getX();
		float y = other.getY();
		mark(needed, size, grid.getFootprintCellX(x, cells) - firstX, grid.getFootprintCellY(y, cells) - firstY, cells);
		float left = WAY_LENGTH;
		for (int i = 0; (i < way.size()) && (left > 0); i++) {
			final CPathPoint point = way.get(i);
			final double length = point.distance(x, y);
			final int steps = (int) (Math.min(length, left) / 8) + 1;
			for (int step = 1; step <= steps; step++) {
				final float part = (float) (Math.min(length, left) * step / steps / Math.max(length, 1));
				mark(needed, size, grid.getFootprintCellX(x + ((point.x - x) * part), cells) - firstX,
						grid.getFootprintCellY(y + ((point.y - y) * part), cells) - firstY, cells);
			}
			left -= length;
			x = point.x;
			y = point.y;
		}
		return needed;
	}

	private static boolean[] cellsOfUnitsSteppingAside(final CSimulation simulation, final CUnit unit,
			final int firstX, final int firstY, final int size) {
		final PathingGrid grid = simulation.getPathingGrid();
		final boolean[] closed = new boolean[size * size];
		final float width = size * 32f;
		simulation.getWorldCollision().enumUnitsInRect(
				new Rectangle(grid.getWorldX(firstX) - 16f, grid.getWorldY(firstY) - 16f, width, width), found -> {
					if ((found != unit) && (found.getCurrentBehavior() instanceof CBehaviorMove)
							&& ((CBehaviorMove) found.getCurrentBehavior()).isSteppingAside()) {
						final int cells = PathingGrid.getFootprintCells(found.getUnitType().getCollisionSize());
						mark(closed, size, grid.getFootprintCellX(found.getX(), cells) - firstX,
								grid.getFootprintCellY(found.getY(), cells) - firstY, cells);
					}
					return false;
				});
		return closed;
	}

	private static void mark(final boolean[] needed, final int size, final int column, final int row, final int cells) {
		for (int y = Math.max(0, row); y < Math.min(size, row + cells); y++) {
			for (int x = Math.max(0, column); x < Math.min(size, column + cells); x++) {
				needed[(y * size) + x] = true;
			}
		}
	}

	private static boolean isClear(final boolean[] needed, final int column, final int row, final int cells) {
		final int size = SIZE + cells;
		for (int y = row; y < (row + cells); y++) {
			for (int x = column; x < (column + cells); x++) {
				if (needed[(y * size) + x]) {
					return false;
				}
			}
		}
		return true;
	}

	private static float middleX(final PathingGrid grid, final int cellX, final int cells) {
		return (grid.getWorldX(cellX) - 16f) + (cells * 16f);
	}

	private static float middleY(final PathingGrid grid, final int cellY, final int cells) {
		return (grid.getWorldY(cellY) - 16f) + (cells * 16f);
	}
}
