package com.etheller.warsmash.viewer5;

import java.util.ArrayList;

import com.badlogic.gdx.math.Vector3;

public class Grid {
	private final float x;
	private final float y;
	private final int width;
	private final int depth;
	private final int cellWidth;
	private final int cellDepth;
	private final int columns;
	private final int rows;
	final GridCell[] cells;

	public Grid(final float x, final float y, final int width, final int depth, final int cellWidth,
			final int cellDepth) {
		// Rounded up: a remainder narrower than a cell still needs its own column, or instances there would be dropped.
		final int columns = Math.max(1, (width + cellWidth - 1) / cellWidth);
		final int rows = Math.max(1, (depth + cellDepth - 1) / cellDepth);

		this.x = x;
		this.y = y;
		this.width = width;
		this.depth = depth;
		this.cellWidth = cellWidth;
		this.cellDepth = cellDepth;
		this.columns = columns;
		this.rows = rows;
		this.cells = new GridCell[rows * columns];

		for (int row = 0; row < rows; row++) {
			for (int column = 0; column < columns; column++) {
				final float left = x + (column * cellWidth);
				final float right = left + cellWidth;
				final float bottom = y + (row * cellDepth);
				final float top = bottom + cellDepth;

				this.cells[(row * columns) + column] = new GridCell(left, right, bottom, top);
			}
		}
	}

	public void add(final ModelInstance instance) {
		final int left = instance.left;
		final int right = instance.right + 1;
		final int bottom = instance.bottom;
		final int top = instance.top + 1;

		if (left != -1) {
			for (int y = bottom; y < top; y++) {
				for (int x = left; x < right; x++) {
					this.cells[(y * this.columns) + x].add(instance);
				}
			}
		}
	}

	public void remove(final ModelInstance instance) {
		final int left = instance.left;
		final int right = instance.right + 1;
		final int bottom = instance.bottom;
		final int top = instance.top + 1;

		if (left != -1) {
			instance.left = -1;

			for (int y = bottom; y < top; y++) {
				for (int x = left; x < right; x++) {
					this.cells[(y * this.columns) + x].remove(instance);
				}
			}
		}
	}

	public void moved(final ModelInstance instance, final float upcomingX, final float upcomingY) {
		if (instance.parent != null) {
			return;
		}
		final Bounds bounds = instance.model.bounds;
		final float x = (upcomingX + bounds.x) - this.x;
		final float y = (upcomingY + bounds.y) - this.y;
		final float r = bounds.r;
		final Vector3 s = instance.worldScale;
		final int left = cellAt(x - (r * s.x), this.cellWidth, this.columns);
		final int right = cellAt(x + (r * s.x), this.cellWidth, this.columns);
		final int bottom = cellAt(y - (r * s.y), this.cellDepth, this.rows);
		final int top = cellAt(y + (r * s.y), this.cellDepth, this.rows);

		// If the values actually changed, update the cells.
		if ((left != instance.left) || (right != instance.right) || (bottom != instance.bottom)
				|| (top != instance.top)) {
			this.remove(instance);

			instance.left = left;
			instance.right = right;
			instance.bottom = bottom;
			instance.top = top;

			this.add(instance);
		}
	}

	/**
	 * Clamped, so that it is in the grid; an instance beyond the edge stays in the nearest cells instead of dropping
	 * out of the scene.
	 */
	private static int cellAt(final float offset, final int cellSize, final int cells) {
		return Math.max(0, Math.min((int) (Math.floor(offset / cellSize)), cells - 1));
	}

	/** Puts it into the cells its instance would be in. */
	void add(final UnmadeInstance unmade, final Bounds bounds, final float worldX, final float worldY,
			final float scaleX, final float scaleY) {
		final float x = (worldX + bounds.x) - this.x;
		final float y = (worldY + bounds.y) - this.y;
		final int right = cellAt(x + (bounds.r * scaleX), this.cellWidth, this.columns);
		final int top = cellAt(y + (bounds.r * scaleY), this.cellDepth, this.rows);
		for (int row = cellAt(y - (bounds.r * scaleY), this.cellDepth, this.rows); row <= top; row++) {
			for (int column = cellAt(x - (bounds.r * scaleX), this.cellWidth, this.columns); column <= right; column++) {
				final GridCell cell = this.cells[(row * this.columns) + column];
				if (cell.unmade == null) {
					cell.unmade = new ArrayList<>();
				}
				cell.unmade.add(unmade);
			}
		}
	}

	public void clear() {
		for (final GridCell cell : this.cells) {
			cell.clear();
		}
	}
}
