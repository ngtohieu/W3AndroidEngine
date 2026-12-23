package com.etheller.warsmash.viewer5.handlers.w3x.environment;

/**
 * The surface flying units keep their flying height above, built once when the map loads (MiscData [FlyerMap]): the
 * highest of ground, water surface and destructable fly-over heights on the pathing cells, each cell raised to the
 * highest within MaximizeRadius cells, then averaged down SmoothLevels times. Fliers so cross ravines and tree lines
 * on a smooth path instead of following every dip of the ground.
 */
public final class FlyerHeightMap {
	private final float[] heights;
	private final int width;
	private final int height;
	private final float cellSize;
	private final float originX;
	private final float originY;
	/** The map before its last halving, or null for the finest. */
	private final FlyerHeightMap finer;

	private FlyerHeightMap(final float[] heights, final int width, final int height, final float cellSize,
			final float originX, final float originY, final FlyerHeightMap finer) {
		this.finer = finer;
		this.heights = heights;
		this.width = width;
		this.height = height;
		this.cellSize = cellSize;
		this.originX = originX;
		this.originY = originY;
	}

	/**
	 * @param cells      the highest surface of each pathing cell, row by row from the map's lower left corner; the array is
	 *                   used for the work
	 * @param cellSize   world size of one of those cells
	 * @param originX    world X of the lower left corner of the first cell
	 * @param originY    world Y of the lower left corner of the first cell
	 * @param radius     cells around each cell whose highest surface it takes
	 * @param smoothings times the grid is halved by averaging 2x2 cells
	 */
	public static FlyerHeightMap build(final float[] cells, int width, int height, float cellSize,
			final float originX, final float originY, final int radius, final int smoothings) {
		maximize(cells, width, height, Math.max(0, radius));
		float[] grid = cells;
		FlyerHeightMap map = new FlyerHeightMap(grid, width, height, cellSize, originX, originY, null);
		for (int level = 0; (level < smoothings) && (width >= 2) && (height >= 2); level++) {
			final int halfWidth = width / 2;
			final int halfHeight = height / 2;
			final float[] half = new float[halfWidth * halfHeight];
			for (int j = 0; j < halfHeight; j++) {
				final int row0 = (2 * j) * width;
				final int row1 = row0 + width;
				for (int i = 0; i < halfWidth; i++) {
					half[(j * halfWidth) + i] = (grid[row0 + (2 * i)] + grid[row0 + (2 * i) + 1] + grid[row1 + (2 * i)]
							+ grid[row1 + (2 * i) + 1]) * 0.25f;
				}
			}
			grid = half;
			width = halfWidth;
			height = halfHeight;
			cellSize *= 2;
			map = new FlyerHeightMap(grid, width, height, cellSize, originX, originY, map);
		}
		return map;
	}

	/** The map halved that many times, or this one when it was not halved as often. */
	public FlyerHeightMap getLevel(final int smoothings) {
		int above = -smoothings;
		for (FlyerHeightMap map = this.finer; map != null; map = map.finer) {
			above++;
		}
		FlyerHeightMap level = this;
		for (; above > 0; above--) {
			level = level.finer;
		}
		return level;
	}

	/**
	 * Raises each cell to the highest of its square neighbourhood. That is separable: first along rows, then along
	 * columns. The cells are taken in groups as long as a neighbourhood, which so is the end of one group and the
	 * start of the next: the higher of two running maxima, however wide it is. The work is done in the array of the
	 * cells, as a second one is as big as anything a map holds: a group's maxima are taken before its first row is
	 * overwritten.
	 */
	private static void maximize(final float[] cells, final int width, final int height, final int radius) {
		final int span = (2 * radius) + 1;
		final float[] fromStart = new float[width];
		final float[] toEnd = new float[width];
		for (int j = 0; j < height; j++) {
			final int row = j * width;
			for (int start = 0; start < width; start += span) {
				final int last = Math.min(start + span, width) - 1;
				float highest = cells[row + start];
				fromStart[start] = highest;
				for (int i = start + 1; i <= last; i++) {
					highest = Math.max(highest, cells[row + i]);
					fromStart[i] = highest;
				}
				highest = cells[row + last];
				toEnd[last] = highest;
				for (int i = last - 1; i >= start; i--) {
					highest = Math.max(highest, cells[row + i]);
					toEnd[i] = highest;
				}
			}
			final int whole = width - (2 * radius);
			if (whole > 0) {
				higher(toEnd, 0, fromStart, 2 * radius, cells, row + radius, whole);
			}
			for (int i = 0; i < width; i++) {
				if ((i == radius) && (whole > 0)) {
					i += whole;
					if (i == width) {
						break;
					}
				}
				// a neighbourhood cut short by an edge begins or ends with its group and is one of the two alone
				final int from = Math.max(0, i - radius);
				final int to = Math.min(width - 1, i + radius);
				if ((from / span) != (to / span)) {
					cells[row + i] = Math.max(toEnd[from], fromStart[to]);
				}
				else {
					cells[row + i] = (from % span) == 0 ? fromStart[to] : toEnd[from];
				}
			}
		}
		float[] groupToEnd = new float[Math.min(span, height) * width];
		float[] lastGroupToEnd = height > span ? new float[groupToEnd.length] : groupToEnd;
		int reached = -1;
		for (int j = 0; j < height; j++) {
			final int from = Math.max(0, j - radius);
			final int to = Math.min(height - 1, j + radius);
			while (reached < to) {
				reached++;
				if ((reached % span) == 0) {
					System.arraycopy(cells, reached * width, fromStart, 0, width);
				}
				else {
					higher(fromStart, 0, cells, reached * width, fromStart, 0, width);
				}
			}
			if ((j % span) == 0) {
				final float[] free = lastGroupToEnd;
				lastGroupToEnd = groupToEnd;
				groupToEnd = free;
				final int last = Math.min(span, height - j) - 1;
				System.arraycopy(cells, (j + last) * width, groupToEnd, last * width, width);
				for (int k = last - 1; k >= 0; k--) {
					higher(groupToEnd, (k + 1) * width, cells, (j + k) * width, groupToEnd, k * width, width);
				}
			}
			final float[] ofFrom = (from / span) == (j / span) ? groupToEnd : lastGroupToEnd;
			final int fromInGroup = from % span;
			if ((to / span) != (from / span)) {
				higher(ofFrom, fromInGroup * width, fromStart, 0, cells, j * width, width);
			}
			else if (fromInGroup == 0) {
				System.arraycopy(fromStart, 0, cells, j * width, width);
			}
			else {
				System.arraycopy(ofFrom, fromInGroup * width, cells, j * width, width);
			}
		}
	}

	private static void higher(final float[] a, final int aStart, final float[] b, final int bStart, final float[] out,
			final int outStart, final int length) {
		for (int i = 0; i < length; i++) {
			out[outStart + i] = Math.max(a[aStart + i], b[bStart + i]);
		}
	}

	/** Bilinear between the cell centres; outside the outer centres the edge value holds. */
	public float getHeight(final float x, final float y) {
		final float u = clamp(((x - this.originX) / this.cellSize) - 0.5f, this.width - 1);
		final float v = clamp(((y - this.originY) / this.cellSize) - 0.5f, this.height - 1);
		final int i = Math.min((int) u, Math.max(0, this.width - 2));
		final int j = Math.min((int) v, Math.max(0, this.height - 2));
		final int i1 = Math.min(i + 1, this.width - 1);
		final int j1 = Math.min(j + 1, this.height - 1);
		final float fu = u - i;
		final float fv = v - j;
		final float bottom = this.heights[(j * this.width) + i]
				+ ((this.heights[(j * this.width) + i1] - this.heights[(j * this.width) + i]) * fu);
		final float top = this.heights[(j1 * this.width) + i]
				+ ((this.heights[(j1 * this.width) + i1] - this.heights[(j1 * this.width) + i]) * fu);
		return bottom + ((top - bottom) * fv);
	}

	private static float clamp(final float value, final int max) {
		return Math.max(0, Math.min(max, value));
	}

	public int getColumns() {
		return this.width;
	}

	public int getRows() {
		return this.height;
	}

	public float getCellSize() {
		return this.cellSize;
	}
}
