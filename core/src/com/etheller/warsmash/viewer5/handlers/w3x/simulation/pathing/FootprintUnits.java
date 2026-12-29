package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;

/**
 * The units a footprint test of a search can meet, gathered from the collision trees once for each square of the
 * map the search reaches and kept in arrays: the same answer as CWorldCollision.intersectsFootprintOtherThan, without
 * a walk of the trees for each of the thousands of points of a search. Valid for one search in one tick (units do
 * not move within it); anything that changed the units since, or a different kind of footprint, starts it afresh.
 */
final class FootprintUnits {
	private static final int BUCKET_CELL_BITS = 3;
	private static final int BUCKET_CELLS = 1 << BUCKET_CELL_BITS;
	private static final float CELL = 32f;
	private static final float BUCKET = BUCKET_CELLS * CELL;
	/** More than the float rounding of the test area can move its edge. */
	private static final float MARGIN = 2f;
	private static final boolean CHECK = Boolean.getBoolean("warsmash.footprintUnitsCheck");

	/** Most squares of a map never have a unit, so the arrays are made for the first one. */
	private static final class Bucket {
		private int stamp;
		private int count;
		private CUnit[] units;
		/** The square of each unit (x, y, width, height), then its first footprint cell and cell count (x, y, cells). */
		private float[] squares;
		private int[] cells;
		/** A bit for each cell of the square: a footprint around a point in it shares a cell with some unit. */
		private long blocked;
		/** For each such cell, one of these units, counted from 1; 0 when none of them surely is in reach too. */
		private byte[] blockers;
	}

	private final List<CUnit> found = new ArrayList<>();
	private final Rectangle gatherArea = new Rectangle();
	private Bucket[] buckets = new Bucket[0];
	/** The squares filled for the current search, whose units are let go when the next one starts afresh. */
	private int[] filled = new int[16];
	private int filledCount;
	private int columns;
	private int rows;
	private float originX;
	private float originY;
	private PathingGrid grid;
	private CWorldCollision collision;
	private int stamp;
	private int epoch = -1;
	private int tick;
	private int footprintCells;
	private MovementType movementType;
	private int unitChanges;
	private float reach;

	void prepare(final PathingGrid pathingGrid, final CWorldCollision worldCollision, final int searchEpoch,
			final int gameTurnTick, final int cells, final MovementType type) {
		final int changes = worldCollision.getUnitChanges();
		if ((pathingGrid == this.grid) && (worldCollision == this.collision) && (searchEpoch == this.epoch)
				&& (gameTurnTick == this.tick) && (cells == this.footprintCells) && (type == this.movementType)
				&& (changes == this.unitChanges)) {
			return;
		}
		release();
		if ((pathingGrid != this.grid) || (this.buckets.length == 0)) {
			this.columns = ((pathingGrid.getWidth() * 32) / (int) BUCKET) + 2;
			this.rows = ((pathingGrid.getHeight() * 32) / (int) BUCKET) + 2;
			this.buckets = new Bucket[this.columns * this.rows];
			this.originX = pathingGrid.getWorldX(0) - 16f;
			this.originY = pathingGrid.getWorldY(0) - 16f;
			this.stamp = 0;
		}
		this.grid = pathingGrid;
		this.collision = worldCollision;
		this.epoch = searchEpoch;
		this.tick = gameTurnTick;
		this.footprintCells = cells;
		this.movementType = type;
		this.unitChanges = changes;
		this.reach = worldCollision.footprintCandidateReach(cells);
		this.stamp++;
	}

	/**
	 * A square is only filled again when a search reaches it, so without this the units of squares no search reaches
	 * any more stayed held long after they died: hundreds of units in a long game, and in its saves.
	 */
	private void release() {
		for (int i = 0; i < this.filledCount; i++) {
			final Bucket bucket = this.buckets[this.filled[i]];
			if (bucket.count > 0) {
				java.util.Arrays.fill(bucket.units, 0, bucket.count, null);
				bucket.count = 0;
			}
		}
		this.filledCount = 0;
	}

	/** Whether a unit other than the two given stands where a footprint at the point would be blocked by it. */
	boolean intersects(final float x, final float y, final CUnit firstToIgnore, final CUnit secondToIgnore) {
		final boolean answer = lookUp(x, y, firstToIgnore, secondToIgnore);
		if (CHECK) {
			final boolean expected = this.collision.intersectsFootprintOtherThan(this.grid, x, y, this.footprintCells,
					firstToIgnore, secondToIgnore, this.movementType, this.tick);
			if (expected != answer) {
				throw new IllegalStateException("footprint units differ at " + x + ", " + y + ": " + answer);
			}
		}
		return answer;
	}

	private boolean lookUp(final float x, final float y, final CUnit firstToIgnore, final CUnit secondToIgnore) {
		final float cellColumn = (x - this.originX) / CELL;
		final float cellRow = (y - this.originY) / CELL;
		if (!(cellColumn >= 0f) || !(cellRow >= 0f) || (cellColumn >= (this.columns * BUCKET_CELLS))
				|| (cellRow >= (this.rows * BUCKET_CELLS))) {
			return this.collision.intersectsFootprintOtherThan(this.grid, x, y, this.footprintCells, firstToIgnore,
					secondToIgnore, this.movementType, this.tick);
		}
		final int cellX = (int) cellColumn;
		final int cellY = (int) cellRow;
		final int bucketX = cellX >> BUCKET_CELL_BITS;
		final int bucketY = cellY >> BUCKET_CELL_BITS;
		final int slot = (bucketY * this.columns) + bucketX;
		Bucket bucket = this.buckets[slot];
		if (bucket == null) {
			bucket = new Bucket();
			this.buckets[slot] = bucket;
		}
		if (bucket.stamp != this.stamp) {
			fill(bucket, bucketX, bucketY, firstToIgnore);
			if (this.filledCount == this.filled.length) {
				this.filled = java.util.Arrays.copyOf(this.filled, this.filledCount * 2);
			}
			this.filled[this.filledCount++] = slot;
		}
		if (bucket.count == 0) {
			return false;
		}
		final int cell = ((cellY & (BUCKET_CELLS - 1)) << BUCKET_CELL_BITS) | (cellX & (BUCKET_CELLS - 1));
		if ((bucket.blocked & (1L << cell)) == 0) {
			return false;
		}
		final int blocker = bucket.blockers[cell];
		if (blocker != 0) {
			final CUnit unit = bucket.units[blocker - 1];
			if ((unit != firstToIgnore) && (unit != secondToIgnore)) {
				return true;
			}
		}
		return lookThrough(bucket, x, y, firstToIgnore, secondToIgnore);
	}

	private boolean lookThrough(final Bucket bucket, final float x, final float y, final CUnit firstToIgnore,
			final CUnit secondToIgnore) {
		final int cells = this.footprintCells;
		final int firstX = this.grid.getFootprintCellX(x, cells);
		final int firstY = this.grid.getFootprintCellY(y, cells);
		final float areaX = x - this.reach;
		final float areaY = y - this.reach;
		final float areaSize = this.reach * 2;
		final float[] squares = bucket.squares;
		final int[] others = bucket.cells;
		final CUnit[] units = bucket.units;
		for (int i = 0; i < bucket.count; i++) {
			final int at = i * 4;
			final float squareX = squares[at];
			final float squareY = squares[at + 1];
			if ((squareX < (areaX + areaSize)) && ((squareX + squares[at + 2]) > areaX)
					&& (squareY < (areaY + areaSize)) && ((squareY + squares[at + 3]) > areaY)) {
				final int otherAt = i * 3;
				final int otherX = others[otherAt];
				final int otherY = others[otherAt + 1];
				final int otherCells = others[otherAt + 2];
				if ((otherX < (firstX + cells)) && (firstX < (otherX + otherCells)) && (otherY < (firstY + cells))
						&& (firstY < (otherY + otherCells)) && (units[i] != firstToIgnore)
						&& (units[i] != secondToIgnore)) {
					return true;
				}
			}
		}
		return false;
	}

	private void fill(final Bucket bucket, final int bucketX, final int bucketY, final CUnit mover) {
		final float span = this.reach + MARGIN;
		this.gatherArea.set((this.originX + (bucketX * BUCKET)) - span, (this.originY + (bucketY * BUCKET)) - span,
				BUCKET + (span * 2), BUCKET + (span * 2));
		this.found.clear();
		this.collision.collectFootprintCandidates(this.gatherArea,
				this.movementType == MovementType.AMPHIBIOUS, this.tick, mover, this.found);
		bucket.stamp = this.stamp;
		bucket.count = 0;
		bucket.blocked = 0L;
		for (int i = 0; i < this.found.size(); i++) {
			final CUnit unit = this.found.get(i);
			final float collisionSize = unit.getUnitType().getCollisionSize();
			if (collisionSize <= 0f) {
				continue;
			}
			boolean seen = false;
			for (int j = 0; j < bucket.count; j++) {
				if (bucket.units[j] == unit) {
					seen = true;
					break;
				}
			}
			if (seen) {
				continue;
			}
			final int n = bucket.count++;
			if (bucket.units == null) {
				bucket.units = new CUnit[8];
				bucket.squares = new float[32];
				bucket.cells = new int[24];
				bucket.blockers = new byte[BUCKET_CELLS * BUCKET_CELLS];
			}
			else if (n == bucket.units.length) {
				bucket.units = java.util.Arrays.copyOf(bucket.units, n * 2);
				bucket.squares = java.util.Arrays.copyOf(bucket.squares, n * 8);
				bucket.cells = java.util.Arrays.copyOf(bucket.cells, n * 6);
			}
			final Rectangle square = unit.getCollisionRectangle();
			final int cells = PathingGrid.getFootprintCells(collisionSize);
			bucket.units[n] = unit;
			bucket.squares[n * 4] = square.x;
			bucket.squares[(n * 4) + 1] = square.y;
			bucket.squares[(n * 4) + 2] = square.width;
			bucket.squares[(n * 4) + 3] = square.height;
			bucket.cells[n * 3] = this.grid.getFootprintCellX(unit.getX(), cells);
			bucket.cells[(n * 3) + 1] = this.grid.getFootprintCellY(unit.getY(), cells);
			bucket.cells[(n * 3) + 2] = cells;
			block(bucket, n, bucketX * BUCKET_CELLS, bucketY * BUCKET_CELLS);
		}
		this.found.clear();
	}

	/** Marks the cells of the square around whose points a footprint shares a cell with the unit. */
	private void block(final Bucket bucket, final int n, final int bucketCellX, final int bucketCellY) {
		final int half = this.footprintCells / 2;
		final int unitX = (bucket.cells[n * 3] + half) - bucketCellX;
		final int unitY = (bucket.cells[(n * 3) + 1] + half) - bucketCellY;
		final int unitCells = bucket.cells[(n * 3) + 2];
		final int firstX = Math.max(0, (unitX - this.footprintCells) + 1);
		final int firstY = Math.max(0, (unitY - this.footprintCells) + 1);
		final int lastX = Math.min(BUCKET_CELLS - 1, (unitX + unitCells) - 1);
		final int lastY = Math.min(BUCKET_CELLS - 1, (unitY + unitCells) - 1);
		if ((firstX > lastX) || (firstY > lastY)) {
			return;
		}
		final int at = n * 4;
		final boolean inReach = (n < Byte.MAX_VALUE)
				&& inReach(this.originX, bucketCellX + firstX, bucketCellX + lastX, bucket.squares[at],
						bucket.squares[at + 2])
				&& inReach(this.originY, bucketCellY + firstY, bucketCellY + lastY, bucket.squares[at + 1],
						bucket.squares[at + 3]);
		for (int y = firstY; y <= lastY; y++) {
			for (int x = firstX; x <= lastX; x++) {
				final int cell = (y << BUCKET_CELL_BITS) | x;
				if ((bucket.blocked & (1L << cell)) == 0) {
					bucket.blocked |= 1L << cell;
					bucket.blockers[cell] = 0;
				}
				if (inReach) {
					bucket.blockers[cell] = (byte) (n + 1);
				}
			}
		}
	}

	/** Whether the unit's square overlaps the area around every point of the cells, however the area is rounded. */
	private boolean inReach(final float origin, final int firstCell, final int lastCell, final float square,
			final float size) {
		final float safeReach = this.reach - MARGIN;
		return (square < ((origin + (firstCell * CELL)) + safeReach))
				&& ((square + size) > ((origin + ((lastCell + 1) * CELL)) - safeReach));
	}
}
