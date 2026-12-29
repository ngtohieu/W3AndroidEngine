package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.Arrays;
import java.util.List;

import com.badlogic.gdx.math.Rectangle;

/**
 * The units by the cells of the map their collision squares touch, for the script searches of a rectangle or a range:
 * these offer the units row by row from the south, in a row from the west, each unit at the first cell of the search
 * that holds it, and in a cell the one that came into it last first.
 */
final class CUnitCells {
	/** The sides of a cell. Not measured: the original's are not known. */
	static final float CELL_WIDTH = 128f;
	static final float CELL_HEIGHT = 128f;
	private static final int FIRST_CAPACITY = 4;

	private final Rectangle map;
	private final int columns;
	private final int rows;
	private final int wordsPerRow;
	/**
	 * By row, then column: null, the one unit that a cell holds, or an array of several, of which the one that came in
	 * last is the first, and nulls fill the end.
	 */
	private final Object[] cells;
	/** How many of the units of a cell have none to the south or to the west that they touch. */
	private final int[] beginning;
	/** A bit for every cell that holds a unit, by row: a wide search passes over the empty ones. */
	private final long[] occupied;
	/** The same for the cells in which a unit begins; only at the edges of a search others can offer new units. */
	private final long[] begun;

	CUnitCells(final Rectangle map) {
		this.map = map;
		this.columns = (int) Math.ceil(map.width / CELL_WIDTH);
		this.rows = (int) Math.ceil(map.height / CELL_HEIGHT);
		this.wordsPerRow = (this.columns + 63) >>> 6;
		this.cells = new Object[this.columns * this.rows];
		this.beginning = new int[this.columns * this.rows];
		this.occupied = new long[this.wordsPerRow * this.rows];
		this.begun = new long[this.wordsPerRow * this.rows];
	}

	/** The cell of an offset from the map's edge: -1 before the map, one more than the last behind it. */
	private static int cell(final float offset, final float extent, final float side) {
		if (offset <= 0) {
			return -1;
		}
		return offset >= extent ? (int) Math.ceil(extent / side) : (int) (offset * (1f / side));
	}

	/** The number of the cell a point is in, counted in the order a search goes; of the nearest one from outside. */
	static int cellOf(final Rectangle map, final float x, final float y) {
		final int columns = (int) Math.ceil(map.width / CELL_WIDTH);
		final int rows = (int) Math.ceil(map.height / CELL_HEIGHT);
		final int column = Math.max(0, Math.min(columns - 1, cell(x - map.x, map.width, CELL_WIDTH)));
		final int row = Math.max(0, Math.min(rows - 1, cell(y - map.y, map.height, CELL_HEIGHT)));
		return (row * columns) + column;
	}

	private int firstColumn(final float x) {
		return Math.max(0, cell(x - this.map.x, this.map.width, CELL_WIDTH));
	}

	private int lastColumn(final float x) {
		return Math.min(this.columns - 1, cell(x - this.map.x, this.map.width, CELL_WIDTH));
	}

	private int firstRow(final float y) {
		return Math.max(0, cell(y - this.map.y, this.map.height, CELL_HEIGHT));
	}

	private int lastRow(final float y) {
		return Math.min(this.rows - 1, cell(y - this.map.y, this.map.height, CELL_HEIGHT));
	}

	/** Whether a square of this size touches other cells at one place than at the other. */
	static boolean cellsDiffer(final Rectangle map, final float x1, final float y1, final float x2, final float y2,
			final float width, final float height) {
		return ((x1 != x2) && cellsDiffer(x1 - map.x, x2 - map.x, (x1 + width) - map.x, (x2 + width) - map.x,
				map.width, CELL_WIDTH))
				|| ((y1 != y2) && cellsDiffer(y1 - map.y, y2 - map.y, (y1 + height) - map.y, (y2 + height) - map.y,
						map.height, CELL_HEIGHT));
	}

	private static boolean cellsDiffer(final float low1, final float low2, final float high1, final float high2,
			final float extent, final float side) {
		if ((low1 > 0) && (low2 > 0) && (high1 < extent) && (high2 < extent)) {
			return ((int) (low1 * (1f / side)) != (int) (low2 * (1f / side)))
					|| ((int) (high1 * (1f / side)) != (int) (high2 * (1f / side)));
		}
		return (cell(low1, extent, side) != cell(low2, extent, side))
				|| (cell(high1, extent, side) != cell(high2, extent, side));
	}

	/** A square outside the map touches no cell. */
	void add(final CUnit unit, final float x, final float y, final float width, final float height) {
		final int firstColumn = firstColumn(x);
		final int lastColumn = lastColumn(x + width);
		final int firstRow = firstRow(y);
		final int lastRow = lastRow(y + height);
		boolean there = false;
		for (int row = firstRow; row <= lastRow; row++) {
			for (int column = firstColumn; column <= lastColumn; column++) {
				there |= putFirst(unit, row, column);
			}
		}
		if (!there && (firstRow <= lastRow) && (firstColumn <= lastColumn)) {
			begin(firstRow, firstColumn);
		}
	}

	void remove(final CUnit unit, final float x, final float y, final float width, final float height) {
		final int firstColumn = firstColumn(x);
		final int lastColumn = lastColumn(x + width);
		final int firstRow = firstRow(y);
		final int lastRow = lastRow(y + height);
		boolean found = false;
		for (int row = firstRow; row <= lastRow; row++) {
			for (int column = firstColumn; column <= lastColumn; column++) {
				found |= takeOut(unit, row, column);
			}
		}
		if (found) {
			end(firstRow, firstColumn);
		}
	}

	/** Takes a unit out where it was and puts it in where it is, which makes it the first in every cell it touches. */
	void move(final CUnit unit, final float oldX, final float oldY, final float x, final float y, final float width,
			final float height) {
		final int oldFirstColumn = firstColumn(oldX);
		final int oldLastColumn = lastColumn(oldX + width);
		final int oldFirstRow = firstRow(oldY);
		final int oldLastRow = lastRow(oldY + height);
		final int firstColumn = firstColumn(x);
		final int lastColumn = lastColumn(x + width);
		final int firstRow = firstRow(y);
		final int lastRow = lastRow(y + height);
		boolean found = false;
		for (int row = oldFirstRow; row <= oldLastRow; row++) {
			for (int column = oldFirstColumn; column <= oldLastColumn; column++) {
				if ((row < firstRow) || (row > lastRow) || (column < firstColumn) || (column > lastColumn)) {
					found |= takeOut(unit, row, column);
				}
			}
		}
		for (int row = firstRow; row <= lastRow; row++) {
			for (int column = firstColumn; column <= lastColumn; column++) {
				found |= putFirst(unit, row, column);
			}
		}
		if ((firstRow <= lastRow) && (firstColumn <= lastColumn)) {
			begin(firstRow, firstColumn);
		}
		if (found) {
			end(oldFirstRow, oldFirstColumn);
		}
	}

	/** Puts a unit in front of the others of a cell, and tells whether it was among them. */
	private boolean putFirst(final CUnit unit, final int row, final int column) {
		final int index = (row * this.columns) + column;
		final Object held = this.cells[index];
		if (held == null) {
			this.cells[index] = unit;
			this.occupied[(row * this.wordsPerRow) + (column >>> 6)] |= 1L << column;
			return false;
		}
		if (held == unit) {
			return true;
		}
		if (held instanceof CUnit) {
			final CUnit[] both = new CUnit[FIRST_CAPACITY];
			both[0] = unit;
			both[1] = (CUnit) held;
			this.cells[index] = both;
			return false;
		}
		final CUnit[] units = (CUnit[]) held;
		CUnit moved = unit;
		for (int i = 0; i < units.length; i++) {
			final CUnit next = units[i];
			units[i] = moved;
			if (next == unit) {
				return true;
			}
			if (next == null) {
				return false;
			}
			moved = next;
		}
		final CUnit[] more = Arrays.copyOf(units, units.length * 2);
		more[units.length] = moved;
		this.cells[index] = more;
		return false;
	}

	private boolean takeOut(final CUnit unit, final int row, final int column) {
		final int index = (row * this.columns) + column;
		final Object held = this.cells[index];
		if (held == unit) {
			this.cells[index] = null;
			this.occupied[(row * this.wordsPerRow) + (column >>> 6)] &= ~(1L << column);
			return true;
		}
		if (!(held instanceof CUnit[])) {
			return false;
		}
		final CUnit[] units = (CUnit[]) held;
		int at = 0;
		while ((at < units.length) && (units[at] != unit)) {
			at++;
		}
		if (at == units.length) {
			return false;
		}
		while ((at < (units.length - 1)) && (units[at] != null)) {
			units[at] = units[at + 1];
			at++;
		}
		units[at] = null;
		if (units[1] == null) {
			this.cells[index] = units[0];
		}
		return true;
	}

	private void begin(final int row, final int column) {
		if (this.beginning[(row * this.columns) + column]++ == 0) {
			this.begun[(row * this.wordsPerRow) + (column >>> 6)] |= 1L << column;
		}
	}

	private void end(final int row, final int column) {
		if (--this.beginning[(row * this.columns) + column] == 0) {
			this.begun[(row * this.wordsPerRow) + (column >>> 6)] &= ~(1L << column);
		}
	}

	/**
	 * Adds the units in sight of scripts whose squares reach into the rectangle, in the order of the search. A unit that
	 * begins in none of the cells of the search is new in one of the first row or column only.
	 */
	void collect(final Rectangle rect, final long stamp, final List<CUnit> found) {
		final int firstColumn = firstColumn(rect.x);
		final int lastColumn = lastColumn(rect.x + rect.width);
		final int firstRow = firstRow(rect.y);
		final int lastRow = lastRow(rect.y + rect.height);
		if (firstColumn > lastColumn) {
			return;
		}
		for (int row = firstRow; row <= lastRow; row++) {
			final long[] offering = row == firstRow ? this.occupied : this.begun;
			final boolean edgeRow = (row == firstRow) || (row == lastRow);
			final int firstWord = row * this.wordsPerRow;
			for (int from = firstColumn; from <= lastColumn; from += 64) {
				// the next 64 columns of the search
				final int word = firstWord + (from >>> 6);
				long bits = offering[word] >>> from;
				if (((from & 63) != 0) && ((from | 63) < lastColumn)) {
					bits |= offering[word + 1] << -from;
				}
				if (from == firstColumn) {
					bits |= (this.occupied[word] >>> from) & 1;
				}
				if ((lastColumn - from) < 63) {
					bits &= (2L << (lastColumn - from)) - 1;
				}
				while (bits != 0) {
					final int column = from + Long.numberOfTrailingZeros(bits);
					bits &= bits - 1;
					// what touches a cell away from the edges reaches into the rectangle
					final Rectangle checked = edgeRow || (column == firstColumn) || (column == lastColumn) ? rect : null;
					final Object held = this.cells[(row * this.columns) + column];
					if (held instanceof CUnit) {
						offer((CUnit) held, checked, stamp, found);
					}
					else {
						for (final CUnit unit : (CUnit[]) held) {
							if (unit == null) {
								break;
							}
							offer(unit, checked, stamp, found);
						}
					}
				}
			}
		}
	}

	private static void offer(final CUnit unit, final Rectangle rect, final long stamp, final List<CUnit> found) {
		if ((unit.enumStamp != stamp) && ((rect == null) || unit.placement.collisionRectangle.overlaps(rect))
				&& !unit.isHidden() && !unit.isUnenumerable()) {
			unit.enumStamp = stamp;
			found.add(unit);
		}
	}
}
