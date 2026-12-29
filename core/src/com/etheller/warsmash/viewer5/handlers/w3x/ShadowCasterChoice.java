package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.Arrays;

/**
 * Which scenery casts its shadow when there is more in view than may: that whose shadow falls on nothing but other
 * scenery, where it is hardly seen, comes last. It is found with a grid over the scenery in view and keeps its memory.
 */
final class ShadowCasterChoice {
	private static final int MAX_SIDE = 64;

	private float[] x = new float[256];
	private float[] y = new float[256];
	private float[] reach = new float[256];
	private float[] halfWidth = new float[256];
	/** The next one of the same cell, or -1. */
	private int[] next = new int[256];
	private final int[] first = new int[MAX_SIDE * MAX_SIDE];
	private int count;
	private float minX;
	private float minY;
	private float maxX;
	private float maxY;
	private float widest;
	private float cell;
	private int columns;
	private int rows;

	void clear() {
		this.count = 0;
		this.minX = Float.MAX_VALUE;
		this.minY = Float.MAX_VALUE;
		this.maxX = -Float.MAX_VALUE;
		this.maxY = -Float.MAX_VALUE;
		this.widest = 0;
	}

	/** Adds one in view: its place, how high it is, and half its width. */
	void add(final float x, final float y, final float height, final float halfWidth) {
		if (this.count == this.x.length) {
			final int size = this.count * 2;
			this.x = Arrays.copyOf(this.x, size);
			this.y = Arrays.copyOf(this.y, size);
			this.reach = Arrays.copyOf(this.reach, size);
			this.halfWidth = Arrays.copyOf(this.halfWidth, size);
			this.next = new int[size];
		}
		final int i = this.count++;
		this.x[i] = x;
		this.y[i] = y;
		this.reach[i] = height;
		this.halfWidth[i] = halfWidth;
		this.minX = Math.min(this.minX, x);
		this.minY = Math.min(this.minY, y);
		this.maxX = Math.max(this.maxX, x);
		this.maxY = Math.max(this.maxY, y);
		this.widest = Math.max(this.widest, halfWidth);
	}

	/** Has to be called once all are added, before {@link #isCovered}. */
	void arrange() {
		// A cell at least as wide as anything reaches: what covers a point is in its cell or one beside it.
		this.cell = Math.max(Math.max(this.widest, 1),
				Math.max(this.maxX - this.minX, this.maxY - this.minY) / (MAX_SIDE - 1));
		this.columns = (int) ((this.maxX - this.minX) / this.cell) + 1;
		this.rows = (int) ((this.maxY - this.minY) / this.cell) + 1;
		Arrays.fill(this.first, 0, this.columns * this.rows, -1);
		for (int i = 0; i < this.count; i++) {
			final int at = ((int) ((this.y[i] - this.minY) / this.cell) * this.columns)
					+ (int) ((this.x[i] - this.minX) / this.cell);
			this.next[i] = this.first[at];
			this.first[at] = i;
		}
	}

	/**
	 * Whether the middle and the end of the shadow of one, counted as they were added, both lie under others.
	 *
	 * @param shadowX how far a shadow reaches for each unit of height
	 */
	boolean isCovered(final int i, final float shadowX, final float shadowY) {
		final float dx = shadowX * this.reach[i];
		final float dy = shadowY * this.reach[i];
		return isUnderAnother(i, this.x[i] + dx, this.y[i] + dy)
				&& isUnderAnother(i, this.x[i] + (dx * 0.5f), this.y[i] + (dy * 0.5f));
	}

	private boolean isUnderAnother(final int self, final float x, final float y) {
		final int column = (int) Math.floor((x - this.minX) / this.cell);
		final int row = (int) Math.floor((y - this.minY) / this.cell);
		for (int r = Math.max(0, row - 1), lastRow = Math.min(this.rows - 1, row + 1); r <= lastRow; r++) {
			for (int c = Math.max(0, column - 1), lastColumn = Math.min(this.columns - 1, column + 1); c <= lastColumn; c++) {
				for (int i = this.first[(r * this.columns) + c]; i != -1; i = this.next[i]) {
					final float dx = this.x[i] - x;
					final float dy = this.y[i] - y;
					if ((i != self) && (((dx * dx) + (dy * dy)) <= (this.halfWidth[i] * this.halfWidth[i]))) {
						return true;
					}
				}
			}
		}
		return false;
	}
}
