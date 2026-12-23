package com.etheller.warsmash.launcher;

/** Which rows of a long list are in view: the rows' places by their heights, and the rows a part of the list shows. */
public final class RowWindow {
	/** The top of every row, then the height of them all. */
	private final int[] tops;

	public RowWindow(final int[] heights) {
		this.tops = new int[heights.length + 1];
		for (int i = 0; i < heights.length; i++) {
			this.tops[i + 1] = this.tops[i] + heights[i];
		}
	}

	public int rows() {
		return this.tops.length - 1;
	}

	public int top(final int row) {
		return this.tops[row];
	}

	/** The height of all rows. */
	public int height() {
		return this.tops[rows()];
	}

	/** The first row that reaches below this place, {@link #rows()} when none does. */
	public int firstBelow(final int y) {
		int low = 0;
		int high = rows();
		while (low < high) {
			final int middle = (low + high) >>> 1;
			if (this.tops[middle + 1] > y) {
				high = middle;
			}
			else {
				low = middle + 1;
			}
		}
		return low;
	}

	/** The row after the last one that begins above this place. */
	public int endAbove(final int y) {
		int low = 0;
		int high = rows();
		while (low < high) {
			final int middle = (low + high) >>> 1;
			if (this.tops[middle] < y) {
				low = middle + 1;
			}
			else {
				high = middle;
			}
		}
		return low;
	}
}
