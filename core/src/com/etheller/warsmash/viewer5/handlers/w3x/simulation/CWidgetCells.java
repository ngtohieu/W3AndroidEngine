package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;

import com.badlogic.gdx.math.Rectangle;

/**
 * The items or the destructables by the cell of the map their middle is in, for the script searches of a rectangle:
 * these go by the cells units are searched by ({@link CUnitCells}), row by row from the south, in a row from the west,
 * and in a cell the one that came into it last first.
 */
final class CWidgetCells<W extends CWidget> {
	private final Rectangle map;
	private final int columns;
	private final int rows;
	/** By {@link CUnitCells#cellOf}, the one that came in last at the end; null for a cell nothing was ever in. */
	private final List<W>[] cells;
	private final BitSet occupied;
	/** The order in which they came in; of those that came in with the same number the newer have the higher handles. */
	private final Comparator<W> entered;
	/** How far the largest of them reaches from its middle. */
	private float reachX;
	private float reachY;

	@SuppressWarnings("unchecked")
	CWidgetCells(final Rectangle map, final ToLongFunction<W> cellEntry) {
		this.map = map;
		this.columns = (int) Math.ceil(map.width / CUnitCells.CELL_WIDTH);
		this.rows = (int) Math.ceil(map.height / CUnitCells.CELL_HEIGHT);
		this.cells = new List[this.columns * this.rows];
		this.occupied = new BitSet(this.cells.length);
		this.entered = Comparator.comparingLong(cellEntry).thenComparingInt(CWidget::getHandleId);
	}

	/** One outside the map is in no cell, as it is in no tree. */
	void add(final W widget, final Rectangle bounds) {
		if ((bounds.x > (this.map.x + this.map.width)) || ((bounds.x + bounds.width) < this.map.x)
				|| (bounds.y > (this.map.y + this.map.height)) || ((bounds.y + bounds.height) < this.map.y)) {
			return;
		}
		final int index = cellOf(bounds);
		List<W> cell = this.cells[index];
		if (cell == null) {
			cell = new ArrayList<>(4);
			this.cells[index] = cell;
		}
		int at = cell.size();
		while ((at > 0) && (this.entered.compare(cell.get(at - 1), widget) > 0)) {
			at--;
		}
		cell.add(at, widget);
		this.occupied.set(index);
		this.reachX = Math.max(this.reachX, bounds.width / 2);
		this.reachY = Math.max(this.reachY, bounds.height / 2);
	}

	void remove(final W widget, final Rectangle bounds) {
		final int index = cellOf(bounds);
		final List<W> cell = this.cells[index];
		if (cell == null) {
			return;
		}
		for (int i = cell.size() - 1; i >= 0; i--) {
			if (cell.get(i) == widget) {
				cell.remove(i);
				if (cell.isEmpty()) {
					this.occupied.clear(index);
				}
				return;
			}
		}
	}

	private int cellOf(final Rectangle bounds) {
		return CUnitCells.cellOf(this.map, bounds.x + (bounds.width / 2), bounds.y + (bounds.height / 2));
	}

	/** Adds those that the test takes to the found ones, in the order of the search. */
	void collect(final Rectangle rect, final Predicate<W> test, final List<W> found) {
		final int first = CUnitCells.cellOf(this.map, rect.x - this.reachX, rect.y - this.reachY);
		final int last = CUnitCells.cellOf(this.map, rect.x + rect.width + this.reachX,
				rect.y + rect.height + this.reachY);
		final int firstColumn = first % this.columns;
		final int lastColumn = last % this.columns;
		for (int row = first / this.columns; row <= (last / this.columns); row++) {
			final int end = (row * this.columns) + lastColumn;
			for (int index = this.occupied.nextSetBit((row * this.columns) + firstColumn); (index >= 0)
					&& (index <= end); index = this.occupied.nextSetBit(index + 1)) {
				final List<W> cell = this.cells[index];
				for (int i = cell.size() - 1; i >= 0; i--) {
					final W widget = cell.get(i);
					if (test.test(widget)) {
						found.add(widget);
					}
				}
			}
		}
	}
}
