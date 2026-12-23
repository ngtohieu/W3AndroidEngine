package com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import com.etheller.interpreter.ast.util.AllocatedHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedAddedFields;

/**
 * Multiboard contents: a title over a grid of items, each with a value text, an icon and a width. The row and column
 * counts, their limits and what a new board and a new item hold are measured against 1.29.
 */
public final class CMultiboard extends AllocatedHandle implements SavedAddedFields {
	public static final float DEFAULT_ITEM_WIDTH = 0.03f;
	/** Each cell is an object, so a board a script makes billions of rows or columns long ends here. */
	private static final int MOST_LINES = 8192;
	private static final int MOST_CELLS = 1 << 17;

	private final List<List<Item>> rows = new ArrayList<>();
	private int columnCount;
	private String title = "";
	private int titleColor = -1;
	// Opaque white is -1 too, so whether a color was set is kept apart from the color.
	private boolean titleColorSet;
	private volatile boolean displayed;
	private boolean minimized;
	private volatile int version;

	/**
	 * Goes up with every change, so that a drawn board knows when to lay itself out again. A script that writes what the
	 * board holds already, as maps do many times a second, changes nothing.
	 */
	public int getVersion() {
		return this.version;
	}

	private void changed() {
		this.version++;
	}

	private void changedIf(final boolean changed) {
		if (changed) {
			changed();
		}
	}

	public int getRowCount() {
		return this.rows.size();
	}

	public int getColumnCount() {
		return this.columnCount;
	}

	public void setRowCount(final int count) {
		// 1.29 takes 300 rows and columns as they are; a negative count stops it, here it empties the board.
		final int rowCount = limited(count, this.columnCount);
		if (rowCount == this.rows.size()) {
			return;
		}
		while (this.rows.size() > rowCount) {
			this.rows.remove(this.rows.size() - 1);
		}
		while (this.rows.size() < rowCount) {
			final List<Item> row = new ArrayList<>();
			for (int i = 0; i < this.columnCount; i++) {
				row.add(new Item());
			}
			this.rows.add(row);
		}
		changed();
	}

	private static int limited(final int count, final int across) {
		return Math.max(0, Math.min(count, Math.min(MOST_LINES, MOST_CELLS / Math.max(1, across))));
	}

	public void setColumnCount(final int count) {
		final int limited = limited(count, this.rows.size());
		if (limited == this.columnCount) {
			return;
		}
		this.columnCount = limited;
		for (final List<Item> row : this.rows) {
			while (row.size() > this.columnCount) {
				row.remove(row.size() - 1);
			}
			while (row.size() < this.columnCount) {
				row.add(new Item());
			}
		}
		changed();
	}

	/** The item at the cell, or null outside the grid. */
	public Item getItem(final int row, final int column) {
		if ((row < 0) || (row >= this.rows.size()) || (column < 0) || (column >= this.columnCount)) {
			return null;
		}
		return this.rows.get(row).get(column);
	}

	public List<List<Item>> getRows() {
		return this.rows;
	}

	/** MultiboardClear: the grid is emptied, the title stays. */
	public void clear() {
		final boolean changed = !this.rows.isEmpty() || (this.columnCount != 0);
		this.rows.clear();
		this.columnCount = 0;
		changedIf(changed);
	}

	public String getTitle() {
		return this.title;
	}

	public void setTitle(final String title) {
		final String newTitle = title == null ? "" : title;
		final boolean changed = !newTitle.equals(this.title);
		this.title = newTitle;
		changedIf(changed);
	}

	public int getTitleColor() {
		return this.titleColor;
	}

	public boolean isTitleColorSet() {
		return this.titleColorSet;
	}

	public void setTitleColor(final int titleColor) {
		final boolean changed = !this.titleColorSet || (this.titleColor != titleColor);
		this.titleColor = titleColor;
		this.titleColorSet = true;
		changedIf(changed);
	}

	public boolean isDisplayed() {
		return this.displayed;
	}

	public void setDisplayed(final boolean displayed) {
		final boolean changed = this.displayed != displayed;
		this.displayed = displayed;
		changedIf(changed);
	}

	public boolean isMinimized() {
		return this.minimized;
	}

	public void setMinimized(final boolean minimized) {
		final boolean changed = this.minimized != minimized;
		this.minimized = minimized;
		changedIf(changed);
	}

	public void setItemsStyle(final boolean showValue, final boolean showIcon) {
		boolean changed = false;
		for (final List<Item> row : this.rows) {
			for (final Item item : row) {
				changed |= item.setStyle(showValue, showIcon);
			}
		}
		changedIf(changed);
	}

	public void setItemsValue(final String value) {
		boolean changed = false;
		for (final List<Item> row : this.rows) {
			for (final Item item : row) {
				changed |= item.setValue(value);
			}
		}
		changedIf(changed);
	}

	public void setItemsValueColor(final int color) {
		boolean changed = false;
		for (final List<Item> row : this.rows) {
			for (final Item item : row) {
				changed |= item.setValueColor(color);
			}
		}
		changedIf(changed);
	}

	public void setItemsWidth(final float width) {
		boolean changed = false;
		for (final List<Item> row : this.rows) {
			for (final Item item : row) {
				changed |= item.setWidth(width);
			}
		}
		changedIf(changed);
	}

	public void setItemsIcon(final String icon) {
		boolean changed = false;
		for (final List<Item> row : this.rows) {
			for (final Item item : row) {
				changed |= item.setIcon(icon);
			}
		}
		changedIf(changed);
	}

	/** Lets the board know one of its items changed through a multiboarditem handle. */
	public void itemChanged() {
		changed();
	}

	@Override
	public void initAddedFields(final Set<String> fieldNames) {
		this.titleColorSet = this.titleColor != -1;
	}

	public static final class Item {
		public String value = "";
		public int valueColor = -1;
		public String icon = "";
		public boolean showValue = true;
		public boolean showIcon = true;
		public float width = DEFAULT_ITEM_WIDTH;

		// The setters tell whether the item has changed.
		public boolean setValue(final String value) {
			final boolean changed = !Objects.equals(this.value, value);
			this.value = value;
			return changed;
		}

		public boolean setValueColor(final int valueColor) {
			final boolean changed = this.valueColor != valueColor;
			this.valueColor = valueColor;
			return changed;
		}

		public boolean setIcon(final String icon) {
			final boolean changed = !Objects.equals(this.icon, icon);
			this.icon = icon;
			return changed;
		}

		public boolean setWidth(final float width) {
			final boolean changed = this.width != width;
			this.width = width;
			return changed;
		}

		public boolean setStyle(final boolean showValue, final boolean showIcon) {
			final boolean changed = (this.showValue != showValue) || (this.showIcon != showIcon);
			this.showValue = showValue;
			this.showIcon = showIcon;
			return changed;
		}
	}

	/**
	 * What MultiboardGetItem returns: a handle of its own on one cell. Each call makes a new one, which the script
	 * gives back with MultiboardReleaseItem.
	 */
	public static final class ItemHandle extends AllocatedHandle {
		private final CMultiboard board;
		private final int row;
		private final int column;

		public ItemHandle(final CMultiboard board, final int row, final int column) {
			this.board = board;
			this.row = row;
			this.column = column;
		}

		/** The cell it points at, or null once the grid no longer has it. */
		public Item getItem() {
			return this.board.getItem(this.row, this.column);
		}

		public CMultiboard getBoard() {
			return this.board;
		}
	}
}
