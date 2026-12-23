package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import java.util.Arrays;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;

/**
 * How far a unit walks from a point to the pathing cells round it, other units left out, up to a number of cells. Made
 * for one order, so nothing of it is kept.
 */
final class WalkDistances {
	private static final int STRAIGHT = 10;
	private static final int DIAGONAL = 14;
	private static final int UNREACHED = Integer.MAX_VALUE;
	private static final float LINE_STEP = 16f;

	private final PathingGrid grid;
	private final int firstX;
	private final int firstY;
	private final int side;
	private final int[] costs;
	private final MovementType movementType;
	private final float collisionSize;

	WalkDistances(final PathingGrid grid, final MovementType movementType, final float collisionSize, final float fromX,
			final float fromY, final int maxCells) {
		this.grid = grid;
		this.movementType = movementType;
		this.collisionSize = collisionSize;
		this.side = (2 * maxCells) + 1;
		this.firstX = grid.getCellX(fromX) - maxCells;
		this.firstY = grid.getCellY(fromY) - maxCells;
		this.costs = new int[this.side * this.side];
		Arrays.fill(this.costs, UNREACHED);
		final int maxCost = maxCells * STRAIGHT;
		// 0 not asked yet, 1 open, 2 blocked
		final byte[] open = new byte[this.costs.length];
		// the cells waiting at each cost; a cell found again on a shorter way waits twice
		final int[] first = new int[maxCost + 1];
		Arrays.fill(first, -1);
		int[] cellOf = new int[1024];
		int[] nextOf = new int[1024];
		int waiting = 0;
		final int start = (maxCells * this.side) + maxCells;
		this.costs[start] = 0;
		cellOf[0] = start;
		nextOf[0] = -1;
		first[0] = waiting++;
		for (int cost = 0; cost <= maxCost; cost++) {
			while (first[cost] >= 0) {
				final int entry = first[cost];
				first[cost] = nextOf[entry];
				final int cell = cellOf[entry];
				if (this.costs[cell] != cost) {
					continue;
				}
				final int x = cell % this.side;
				final int y = cell / this.side;
				for (int dy = -1; dy <= 1; dy++) {
					for (int dx = -1; dx <= 1; dx++) {
						final boolean diagonal = (dx != 0) && (dy != 0);
						final int nextCost = cost + (diagonal ? DIAGONAL : STRAIGHT);
						if (((dx == 0) && (dy == 0)) || (nextCost > maxCost)
								|| !isOpen(open, x + dx, y + dy, movementType, collisionSize)
								|| (diagonal && !(isOpen(open, x + dx, y, movementType, collisionSize)
										&& isOpen(open, x, y + dy, movementType, collisionSize)))) {
							continue;
						}
						final int next = ((y + dy) * this.side) + x + dx;
						if (nextCost < this.costs[next]) {
							this.costs[next] = nextCost;
							if (waiting == cellOf.length) {
								cellOf = Arrays.copyOf(cellOf, waiting * 2);
								nextOf = Arrays.copyOf(nextOf, waiting * 2);
							}
							cellOf[waiting] = next;
							nextOf[waiting] = first[nextCost];
							first[nextCost] = waiting++;
						}
					}
				}
			}
		}
	}

	private boolean isOpen(final byte[] open, final int x, final int y, final MovementType movementType,
			final float collisionSize) {
		if ((x < 0) || (y < 0) || (x >= this.side) || (y >= this.side)) {
			return false;
		}
		final int cell = (y * this.side) + x;
		if (open[cell] == 0) {
			open[cell] = this.grid.isCellPathable(this.firstX + x, this.firstY + y, movementType, collisionSize)
					? (byte) 1
					: (byte) 2;
		}
		return open[cell] == 1;
	}

	boolean isFor(final MovementType movementType, final float collisionSize) {
		return (this.movementType == movementType) && (this.collisionSize == collisionSize);
	}

	/** Whether the cell of the point, or one beside it when a unit stands partly in something there, is in reach. */
	boolean reachesNear(final float x, final float y) {
		final int cellX = this.grid.getCellX(x) - this.firstX;
		final int cellY = this.grid.getCellY(y) - this.firstY;
		for (int cy = cellY - 1; cy <= (cellY + 1); cy++) {
			for (int cx = cellX - 1; cx <= (cellX + 1); cx++) {
				if (cost(cx, cy) != UNREACHED) {
					return true;
				}
			}
		}
		return false;
	}

	/** The cells walked to the cell of the point, or more than any number of cells when it is not in reach. */
	float cellsTo(final float x, final float y) {
		final int cost = cost(this.grid.getCellX(x) - this.firstX, this.grid.getCellY(y) - this.firstY);
		return cost == UNREACHED ? Float.POSITIVE_INFINITY : cost / (float) STRAIGHT;
	}

	private int cost(final int x, final int y) {
		return (x < 0) || (y < 0) || (x >= this.side) || (y >= this.side) ? UNREACHED : this.costs[(y * this.side) + x];
	}

	/** The middle of the cell in reach that lies nearest to the point. */
	float[] nearestReached(final float x, final float y) {
		final float[] nearest = new float[2];
		double nearestDistance = Double.POSITIVE_INFINITY;
		for (int cy = 0; cy < this.side; cy++) {
			for (int cx = 0; cx < this.side; cx++) {
				if (cost(cx, cy) == UNREACHED) {
					continue;
				}
				final float worldX = this.grid.getWorldX(this.firstX + cx);
				final float worldY = this.grid.getWorldY(this.firstY + cy);
				final double deltaX = worldX - x;
				final double deltaY = worldY - y;
				final double distance = (deltaX * deltaX) + (deltaY * deltaY);
				if (distance < nearestDistance) {
					nearestDistance = distance;
					nearest[0] = worldX;
					nearest[1] = worldY;
				}
			}
		}
		return nearest;
	}

	/** Whether nothing is in the way on the straight line. */
	static boolean isLineFree(final PathingGrid grid, final MovementType movementType, final float collisionSize,
			final float fromX, final float fromY, final float toX, final float toY) {
		final int steps = (int) Math.ceil(StrictMath.hypot(toX - fromX, toY - fromY) / LINE_STEP);
		for (int i = 1; i <= steps; i++) {
			final float part = i / (float) steps;
			if (!grid.isPathable(fromX + ((toX - fromX) * part), fromY + ((toY - fromY) * part), movementType,
					collisionSize)) {
				return false;
			}
		}
		return true;
	}
}
