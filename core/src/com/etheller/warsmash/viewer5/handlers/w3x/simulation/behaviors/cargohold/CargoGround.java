package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.cargohold;

import java.util.Arrays;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/**
 * All cells a unit can go to from where it stands. They are kept until the ground changes: a group ordered aboard a
 * ship asks for the same water and the same land once for each of its units.
 */
public final class CargoGround {
	private boolean[] reached = new boolean[0];
	/** The cells reached, in the order they were found. */
	private int[] cells = new int[1024];
	private int count;
	private int version;
	private MovementType movementType;
	private float collisionSize;
	private int start;
	private boolean startOpen;

	/** Looks from the cell of the unit, unless the cells known are the ones it would find from there. */
	void look(final PathingGrid grid, final CUnit unit) {
		final int cell = cellOf(grid, unit);
		// The cells found from an open one are the same from each of them.
		if (!isOf(grid, unit) || ((cell != this.start) && !(this.startOpen && this.reached[cell]))) {
			flood(grid, unit, cell);
		}
	}

	boolean contains(final int cell) {
		return this.reached[cell];
	}

	/**
	 * The cell nearest to the goal, of several as near the one found first from the unit's own cell; -1 when none is
	 * nearer than the unit itself.
	 */
	int nearest(final PathingGrid grid, final CUnit unit, final float goalX, final float goalY) {
		look(grid, unit);
		final int width = grid.getWidth();
		double bestDistance = distanceSquared(unit.getX(), unit.getY(), goalX, goalY);
		int best = -1;
		boolean several = false;
		for (int i = 0; i < this.count; i++) {
			final int cell = this.cells[i];
			final double distance = distanceSquared(grid.getWorldX(cell % width), grid.getWorldY(cell / width), goalX,
					goalY);
			if (distance < bestDistance) {
				bestDistance = distance;
				best = cell;
				several = false;
			}
			else if ((distance == bestDistance) && (best >= 0)) {
				several = true;
			}
		}
		final int cell = cellOf(grid, unit);
		if (several && (cell != this.start)) {
			flood(grid, unit, cell);
			return nearest(grid, unit, goalX, goalY);
		}
		return best;
	}

	private boolean isOf(final PathingGrid grid, final CUnit unit) {
		return (this.count > 0) && (this.version == grid.getOverlayVersion())
				&& (this.movementType == unit.getMovementType())
				&& (this.collisionSize == unit.getUnitType().getCollisionSize());
	}

	private static int cellOf(final PathingGrid grid, final CUnit unit) {
		return (grid.getCellY(unit.getY()) * grid.getWidth()) + grid.getCellX(unit.getX());
	}

	private void flood(final PathingGrid grid, final CUnit unit, final int from) {
		final int width = grid.getWidth();
		final int height = grid.getHeight();
		if (this.reached.length != (width * height)) {
			this.reached = new boolean[width * height];
		}
		else {
			for (int i = 0; i < this.count; i++) {
				this.reached[this.cells[i]] = false;
			}
		}
		this.version = grid.getOverlayVersion();
		this.movementType = unit.getMovementType();
		this.collisionSize = unit.getUnitType().getCollisionSize();
		this.start = from;
		this.startOpen = grid.isCellPathable(from % width, from / width, this.movementType, this.collisionSize);
		this.reached[from] = true;
		this.cells[0] = from;
		this.count = 1;
		for (int head = 0; head < this.count; head++) {
			final int cellX = this.cells[head] % width;
			final int cellY = this.cells[head] / width;
			for (int i = 0; i < CargoReach.NEIGHBOR_X.length; i++) {
				final int nextX = cellX + CargoReach.NEIGHBOR_X[i];
				final int nextY = cellY + CargoReach.NEIGHBOR_Y[i];
				if ((nextX < 0) || (nextY < 0) || (nextX >= width) || (nextY >= height)) {
					continue;
				}
				final int next = (nextY * width) + nextX;
				if (!this.reached[next] && grid.isCellPathable(nextX, nextY, this.movementType, this.collisionSize)) {
					this.reached[next] = true;
					if (this.count == this.cells.length) {
						this.cells = Arrays.copyOf(this.cells, this.count * 2);
					}
					this.cells[this.count++] = next;
				}
			}
		}
	}

	static double distanceSquared(final float x, final float y, final float goalX, final float goalY) {
		final double dx = goalX - x;
		final double dy = goalY - y;
		return (dx * dx) + (dy * dy);
	}
}
