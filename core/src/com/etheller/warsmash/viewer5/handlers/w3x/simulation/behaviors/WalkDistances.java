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
	/** How many units have been given a place on or beside each cell, null while nobody asks. */
	private int[] taken;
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

	/** The middle of the cell in reach that lies nearest to the point, the first one row by row of several. */
	float[] nearestReached(final float x, final float y) {
		final int pointX = this.grid.getCellX(x) - this.firstX;
		final int pointY = this.grid.getCellY(y) - this.firstY;
		int nearest = -1;
		double nearestDistance = Double.POSITIVE_INFINITY;
		// the middle of a cell of a ring is at least so many cells away, less the half cell the point may be off its own
		for (int ring = 0; ((ring - 0.5) * (ring - 0.5) * 1024 <= nearestDistance) || (ring == 0); ring++) {
			final int toY = Math.min(this.side - 1, pointY + ring);
			for (int cy = Math.max(0, pointY - ring); cy <= toY; cy++) {
				final int step = (Math.abs(cy - pointY) == ring) || (ring == 0) ? 1 : 2 * ring;
				for (int cx = pointX - ring; cx <= (pointX + ring); cx += step) {
					if (cost(cx, cy) == UNREACHED) {
						continue;
					}
					final double deltaX = this.grid.getWorldX(this.firstX + cx) - x;
					final double deltaY = this.grid.getWorldY(this.firstY + cy) - y;
					final double distance = (deltaX * deltaX) + (deltaY * deltaY);
					final int cell = (cy * this.side) + cx;
					if ((distance < nearestDistance) || ((distance == nearestDistance) && (cell < nearest))) {
						nearestDistance = distance;
						nearest = cell;
					}
				}
			}
		}
		return new float[] { this.grid.getWorldX(this.firstX + (nearest % this.side)),
				this.grid.getWorldY(this.firstY + (nearest / this.side)) };
	}

	float getCollisionSize() {
		return this.collisionSize;
	}

	/** Counts one more, or one less, that takes the cells whose middle is less than this far from the point on both axes. */
	void take(final float x, final float y, final float apart, final int more) {
		if (this.taken == null) {
			this.taken = new int[this.costs.length];
		}
		final int toX = Math.min(this.side - 1, this.grid.getCellX(x + apart) - this.firstX);
		final int toY = Math.min(this.side - 1, this.grid.getCellY(y + apart) - this.firstY);
		for (int cy = Math.max(0, this.grid.getCellY(y - apart) - this.firstY); cy <= toY; cy++) {
			for (int cx = Math.max(0, this.grid.getCellX(x - apart) - this.firstX); cx <= toX; cx++) {
				if ((Math.abs(this.grid.getWorldX(this.firstX + cx) - x) < apart)
						&& (Math.abs(this.grid.getWorldY(this.firstY + cy) - y) < apart)) {
					this.taken[(cy * this.side) + cx] += more;
				}
			}
		}
	}

	/** The place, or the nearest one in reach that is not taken with nothing in the way there when there is one. */
	float[] nearestFree(final float[] place) {
		final int placeX = this.grid.getCellX(place[0]) - this.firstX;
		final int placeY = this.grid.getCellY(place[1]) - this.firstY;
		if (this.taken[(placeY * this.side) + placeX] == 0) {
			return place;
		}
		// the nearest one is nearly always in sight, which spares looking along the line to each that is nearer than the last
		int nearest = nearestFree(place, placeX, placeY, false);
		if ((nearest >= 0) && !isInSight(place, nearest)) {
			nearest = nearestFree(place, placeX, placeY, true);
		}
		return nearest < 0 ? place
				: new float[] { this.grid.getWorldX(this.firstX + (nearest % this.side)),
						this.grid.getWorldY(this.firstY + (nearest / this.side)) };
	}

	private int nearestFree(final float[] place, final int placeX, final int placeY, final boolean inSight) {
		int nearest = -1;
		int nearestDistance = Integer.MAX_VALUE;
		for (int ring = 1; (ring < this.side) && ((ring * ring) < nearestDistance); ring++) {
			final int toY = Math.min(this.side - 1, placeY + ring);
			final int toX = Math.min(this.side - 1, placeX + ring);
			for (int y = Math.max(0, placeY - ring); y <= toY; y++) {
				final int step = Math.abs(y - placeY) == ring ? 1 : 2 * ring;
				for (int x = (step == 1) || (placeX >= ring) ? Math.max(0, placeX - ring) : placeX + ring; x <= toX; x += step) {
					final int cell = (y * this.side) + x;
					if ((this.taken[cell] != 0) || (this.costs[cell] == UNREACHED)) {
						continue;
					}
					final int distance = ((x - placeX) * (x - placeX)) + ((y - placeY) * (y - placeY));
					if ((distance < nearestDistance) && (!inSight || isInSight(place, cell))) {
						nearestDistance = distance;
						nearest = cell;
					}
				}
			}
		}
		return nearest;
	}

	private boolean isInSight(final float[] place, final int cell) {
		return isLineFree(this.grid, this.movementType, this.collisionSize, place[0], place[1],
				this.grid.getWorldX(this.firstX + (cell % this.side)),
				this.grid.getWorldY(this.firstY + (cell / this.side)));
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
