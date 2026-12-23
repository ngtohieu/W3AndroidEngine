package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.io.IOException;
import java.util.Arrays;

/**
 * Works out which cells of the corner grid hold a cliff and which a ramp, from the cliff levels, the ramp flags and
 * the ramp models the cliff types have. The game reads the result (ramps, the height of ramp entrances) and the drawn
 * terrain places its cliff and ramp models from the same walk, so both always agree.
 */
public final class CCliffLayout {
	// The original never finished height 3 ramps: a few of their models exist, but they do not fit.
	private static final boolean DISALLOW_HEIGHT_3_RAMPS = true;

	private CCliffLayout() {
	}

	/** The cliff types of a map: where each one keeps its ramp models, and whether a model file exists. */
	public interface CliffTypes {
		CliffTypes NONE = new CliffTypes() {
			@Override
			public String getRampModelDir(final int cliffType) {
				return null;
			}

			@Override
			public boolean has(final String path) {
				return false;
			}
		};

		String getRampModelDir(int cliffType);

		boolean has(String path);
	}

	/**
	 * Told about each cliff and ramp model the walk places. A cell places one at most; its index is that in the order
	 * of the walk, which is the order of the models.
	 */
	public interface Listener {
		Listener NONE = new Listener() {
			@Override
			public void clear(final int index) {
			}

			@Override
			public void ramp(final int index, final String path, final int column, final int row, final int cliffType) {
			}

			@Override
			public void cliff(final int index, final int column, final int row, final int base, final int cliffType) {
			}
		};

		/** The walk takes the cell anew: the model it placed is no more. Told of all such cells before any is placed. */
		void clear(int index);

		/** A ramp model goes at the cell, in place of any model there. */
		void ramp(int index, String path, int column, int row, int cliffType) throws IOException;

		/** The cell is a cliff of the given type rising from the base level, not a ramp. */
		void cliff(int index, int column, int row, int base, int cliffType) throws IOException;
	}

	/**
	 * The cells the walk can change or place a model at, in its order (column by column): those with a cliff, the ones
	 * around them, which a ramp may reach over, across the corner too where it rises both ways, and the corners flagged
	 * as ramps. Cliffs are marked once and ramp flags
	 * are only ever dropped, so the cells hold for the whole game.
	 * <p>
	 * A cell reads and changes nothing further than two cells away, so cells that no chain of such steps joins are
	 * groups apart. A group whose last walk changed nothing the next one reads, and none of whose cells was hidden
	 * since, would come out the same and is left as it is.
	 * <p>
	 * Where cells of such a group were hidden, a walk only leaves them out and changes nothing the next one reads, so
	 * the walks after each of several hidings can be left for one after the last ({@link CCliffLayout#updateWaiting}).
	 * A walk over a hidden corner that is flagged as a ramp may show it again to the next walk, so groups with one are
	 * walked each time.
	 */
	public static final class Cells {
		private static final int REACH = 2;

		private final int rows;
		private final int[] cells;
		/** The first cell of the group of each. */
		private final int[] groups;
		/** The next cell of the same group, -1 after its last. */
		private final int[] next;
		private final boolean[] settled;
		private int[] unsettled = new int[64];
		private int unsettledCount;
		/** The settled groups with hidden cells that no walk has left out yet, some of which a walk may have done since. */
		private final boolean[] waiting;
		private int[] waitingGroups = new int[64];
		private int waitingCount;
		/** The groups in which a corner flagged as a ramp was hidden. */
		private final boolean[] rampHidden;

		private Cells(final int[] cells, final int rows) {
			this.rows = rows;
			this.cells = cells;
			this.groups = new int[cells.length];
			// the last cells of this column and the ones within reach before it, by row
			final int[][] near = new int[REACH + 1][rows];
			for (int k = 0; k < cells.length; k++) {
				final int column = cells[k] / rows;
				final int row = cells[k] % rows;
				this.groups[k] = k;
				near[column % near.length][row] = k;
				for (int i = Math.max(0, column - REACH); i <= column; i++) {
					for (int j = Math.max(0, row - REACH); j <= Math.min(rows - 1, row + REACH); j++) {
						final int other = near[i % near.length][j];
						if ((other < k) && (cells[other] == ((i * rows) + j))) {
							join(other, k);
						}
					}
				}
			}
			this.next = new int[cells.length];
			this.settled = new boolean[cells.length];
			this.waiting = new boolean[cells.length];
			this.rampHidden = new boolean[cells.length];
			final int[] last = new int[cells.length];
			for (int k = 0; k < cells.length; k++) {
				final int first = firstOf(k);
				this.groups[k] = first;
				this.next[k] = -1;
				if (first == k) {
					this.settled[k] = true;
					walkAgain(k);
				}
				else {
					this.next[last[first]] = k;
				}
				last[first] = k;
			}
		}

		private void join(final int a, final int b) {
			final int first = firstOf(a);
			final int second = firstOf(b);
			this.groups[Math.max(first, second)] = Math.min(first, second);
		}

		private int firstOf(int k) {
			while (this.groups[k] != k) {
				this.groups[k] = this.groups[this.groups[k]];
				k = this.groups[k];
			}
			return k;
		}

		public int size() {
			return this.cells.length;
		}

		/** To be told of each corner that is hidden from the layout. */
		public void hidden(final int column, final int row, final boolean ramp) {
			final int k = Arrays.binarySearch(this.cells, (column * this.rows) + row);
			if (k < 0) {
				return;
			}
			final int group = this.groups[k];
			this.rampHidden[group] |= ramp;
			if (this.rampHidden[group]) {
				walkAgain(group);
			}
			else if (this.settled[group] && !this.waiting[group]) {
				this.waiting[group] = true;
				if (this.waitingCount == this.waitingGroups.length) {
					this.waitingGroups = Arrays.copyOf(this.waitingGroups, this.waitingCount * 2);
				}
				this.waitingGroups[this.waitingCount++] = group;
			}
		}

		private void walkAgain(final int group) {
			if (this.settled[group]) {
				this.settled[group] = false;
				if (this.unsettledCount == this.unsettled.length) {
					this.unsettled = Arrays.copyOf(this.unsettled, this.unsettledCount * 2);
				}
				this.unsettled[this.unsettledCount++] = group;
			}
		}

		/** The cells of the groups to walk, in the order of the walk; the groups count as settled from here on. */
		private int[] takeUnsettled() {
			for (int i = 0; i < this.unsettledCount; i++) {
				this.settled[this.unsettled[i]] = true;
				this.waiting[this.unsettled[i]] = false;
			}
			final int[] taken = cellsOf(this.unsettled, this.unsettledCount);
			this.unsettledCount = 0;
			return taken;
		}

		/** The cells of the groups whose walk was left for later, in the order of the walk. */
		private int[] takeWaiting() {
			int count = 0;
			for (int i = 0; i < this.waitingCount; i++) {
				final int group = this.waitingGroups[i];
				if (this.waiting[group]) {
					this.waiting[group] = false;
					this.waitingGroups[count++] = group;
				}
			}
			this.waitingCount = 0;
			return cellsOf(this.waitingGroups, count);
		}

		private int[] cellsOf(final int[] groupsTaken, final int groupCount) {
			int count = 0;
			for (int i = 0; i < groupCount; i++) {
				for (int k = groupsTaken[i]; k != -1; k = this.next[k]) {
					count++;
				}
			}
			final int[] taken = new int[count];
			count = 0;
			for (int i = 0; i < groupCount; i++) {
				for (int k = groupsTaken[i]; k != -1; k = this.next[k]) {
					taken[count++] = k;
				}
			}
			if (groupCount > 1) {
				Arrays.sort(taken);
			}
			return taken;
		}
	}

	/** The corners of a terrain, by column and row. */
	public interface Corners {
		int getLayerHeight(int column, int row);

		int getCliffTexture(int column, int row);

		void setCliffTexture(int column, int row, int cliffTexture);

		boolean isRamp(int column, int row);

		void clearRamp(int column, int row);

		/** See {@link CTerrainCorner} for what these stand for. */
		boolean isCliff(int column, int row);

		void setCliff(int column, int row, boolean cliff);

		boolean isRomp(int column, int row);

		void setRomp(int column, int row, boolean romp);

		boolean isHideCliff(int column, int row);

		void setHideCliff(int column, int row, boolean hideCliff);

		void setOpenCliff(int column, int row, boolean openCliff);
	}

	/** The corners the simulation has, an object each; indexed [column][row]. */
	static final class CornerObjects implements Corners {
		private final CTerrainCorner[][] corners;

		CornerObjects(final CTerrainCorner[][] corners) {
			this.corners = corners;
		}

		@Override
		public int getLayerHeight(final int column, final int row) {
			return this.corners[column][row].getLayerHeight();
		}

		@Override
		public int getCliffTexture(final int column, final int row) {
			return this.corners[column][row].getCliffTexture();
		}

		@Override
		public void setCliffTexture(final int column, final int row, final int cliffTexture) {
			this.corners[column][row].setCliffTexture(cliffTexture);
		}

		@Override
		public boolean isRamp(final int column, final int row) {
			return this.corners[column][row].isRamp();
		}

		@Override
		public void clearRamp(final int column, final int row) {
			this.corners[column][row].setRamp(0);
		}

		@Override
		public boolean isCliff(final int column, final int row) {
			return this.corners[column][row].cliff;
		}

		@Override
		public void setCliff(final int column, final int row, final boolean cliff) {
			this.corners[column][row].cliff = cliff;
		}

		@Override
		public boolean isRomp(final int column, final int row) {
			return this.corners[column][row].romp;
		}

		@Override
		public void setRomp(final int column, final int row, final boolean romp) {
			this.corners[column][row].romp = romp;
		}

		@Override
		public boolean isHideCliff(final int column, final int row) {
			return this.corners[column][row].hideCliff;
		}

		@Override
		public void setHideCliff(final int column, final int row, final boolean hideCliff) {
			this.corners[column][row].hideCliff = hideCliff;
		}

		@Override
		public void setOpenCliff(final int column, final int row, final boolean openCliff) {
			this.corners[column][row].openCliff = openCliff;
		}
	}

	/** Marks the cells that span more than one cliff level. */
	public static void markCliffs(final Corners corners, final int columns, final int rows) {
		for (int i = 0; i < (columns - 1); i++) {
			for (int j = 0; j < (rows - 1); j++) {
				corners.setCliff(i, j, (corners.getLayerHeight(i, j) != corners.getLayerHeight(i + 1, j))
						|| (corners.getLayerHeight(i, j) != corners.getLayerHeight(i, j + 1))
						|| (corners.getLayerHeight(i, j) != corners.getLayerHeight(i + 1, j + 1)));
			}
		}
	}

	public static Cells findCells(final Corners corners, final int columns, final int rows) {
		int[] cells = new int[1024];
		int count = 0;
		for (int i = 0; i < (columns - 1); i++) {
			for (int j = 0; j < (rows - 1); j++) {
				if (corners.isRamp(i, j) || isCliffNear(corners, i, j)) {
					if (count == cells.length) {
						cells = Arrays.copyOf(cells, count * 2);
					}
					cells[count++] = (i * rows) + j;
				}
			}
		}
		return new Cells(Arrays.copyOf(cells, count), rows);
	}

	/** Whether the cell or one of the eight around it is a cliff. */
	private static boolean isCliffNear(final Corners corners, final int column, final int row) {
		for (int i = Math.max(0, column - 1); i <= (column + 1); i++) {
			for (int j = Math.max(0, row - 1); j <= (row + 1); j++) {
				if (corners.isCliff(i, j)) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * Lays the cliffs and ramps of the map out again; {@code cells} are those of {@link #findCells}. The walk settles
	 * the cliff type of cells that have none and drops the ramp flag of corners on ramps too high to have a model, as
	 * the drawn terrain always did. Cliffs with cells hidden since that a later walk leaves out just as well are left
	 * for {@link #updateWaiting}.
	 */
	public static void update(final Corners corners, final int columns, final int rows, final Cells layout,
			final CliffTypes cliffTypes, final Listener listener) throws IOException {
		walk(corners, columns, rows, layout, layout.takeUnsettled(), cliffTypes, listener);
	}

	/** Lays the cliffs out that {@link #update} left waiting; the others stay as its last walk had them. */
	public static void updateWaiting(final Corners corners, final int columns, final int rows, final Cells layout,
			final CliffTypes cliffTypes, final Listener listener) throws IOException {
		walk(corners, columns, rows, layout, layout.takeWaiting(), cliffTypes, listener);
	}

	private static void walk(final Corners corners, final int columns, final int rows, final Cells layout,
			final int[] walked, final CliffTypes cliffTypes, final Listener listener) throws IOException {
		final int[] cells = layout.cells;
		for (final int k : walked) {
			listener.clear(k);
			corners.setRomp(cells[k] / rows, cells[k] % rows, false);
			corners.setOpenCliff(cells[k] / rows, cells[k] % rows, false);
		}

		for (final int k : walked) {
			final int group = layout.groups[k];
			final int cell = cells[k];
			final int i = cell / rows;
			final int j = cell % rows;
			if (corners.isCliff(i, j) && !corners.isHideCliff(i, j)) {
				final int bottomLeftLayer = corners.getLayerHeight(i, j);
				final int bottomRightLayer = corners.getLayerHeight(i + 1, j);
				final int topLeftLayer = corners.getLayerHeight(i, j + 1);
				final int topRightLayer = corners.getLayerHeight(i + 1, j + 1);
				final int base = Math.min(Math.min(bottomLeftLayer, bottomRightLayer),
						Math.min(topLeftLayer, topRightLayer));

				final boolean facingDown = (topLeftLayer >= bottomLeftLayer)
						&& (topRightLayer >= bottomRightLayer);
				final boolean facingLeft = (bottomRightLayer >= bottomLeftLayer)
						&& (topRightLayer >= topLeftLayer);

				int bottomLeftCliffTex = corners.getCliffTexture(i, j);
				if (bottomLeftCliffTex == 15) {
					boolean foundTexture = false;
					final int topLeftCliffTex = corners.getCliffTexture(i, j + 1);
					if (topLeftCliffTex == 15) {
						final int topRightCliffTex = corners.getCliffTexture(i + 1, j + 1);
						if (topRightCliffTex == 15) {
							final int bottomRightCliffTex = corners.getCliffTexture(i + 1, j);
							if (bottomRightCliffTex == 15) {
								bottomLeftCliffTex -= 14;
							}
							else {
								bottomLeftCliffTex = bottomRightCliffTex;
								foundTexture = true;
							}
						}
						else {
							bottomLeftCliffTex = topRightCliffTex;
							foundTexture = true;
						}
					}
					else {
						bottomLeftCliffTex = topLeftCliffTex;
						foundTexture = true;
					}
					if (foundTexture) {
						layout.walkAgain(group);
						corners.setCliffTexture(i, j, bottomLeftCliffTex);
					}
				}
				if (!(facingDown && (j == 0)) && !(!facingDown && (j >= (rows - 2))) && !(facingLeft && (i == 0))
						&& !(!facingLeft && (i >= (columns - 2)))) {
					final boolean bottomLeftRamp = corners.isRamp(i, j);
					final boolean bottomRightRamp = corners.isRamp(i + 1, j);
					final boolean topLeftRamp = corners.isRamp(i, j + 1);
					final boolean topRightRamp = corners.isRamp(i + 1, j + 1);
					final boolean verticalRamp = (bottomLeftRamp != bottomRightRamp)
							&& (topLeftRamp != topRightRamp);

					final boolean horizontalRamp = (bottomLeftRamp != topLeftRamp)
							&& (bottomRightRamp != topRightRamp);

					if (verticalRamp || horizontalRamp) {
						final boolean rampBlockedByCliff = (verticalRamp
								&& corners.isCliff(i, j + (facingDown ? -1 : 1)))
								|| (horizontalRamp && corners.isCliff(i + (facingLeft ? -1 : 1), j));
						final int topLeftHeight = topLeftLayer - base;
						final int topRightHeight = topRightLayer - base;
						final int bottomRightHeight = bottomRightLayer - base;
						final int bottomLeftHeight = bottomLeftLayer - base;
						boolean invalidRamp = false;
						if (DISALLOW_HEIGHT_3_RAMPS) {
							if (rampBlockedByCliff) {
								invalidRamp = true;
							}
							else if (topLeftHeight > 1) {
								invalidRamp = true;
								if (topLeftRamp) {
									layout.walkAgain(group);
								}
								corners.clearRamp(i, j + 1);
							}
							else if (topRightHeight > 1) {
								invalidRamp = true;
								if (topRightRamp) {
									layout.walkAgain(group);
								}
								corners.clearRamp(i + 1, j + 1);
							}
							else if (bottomRightHeight > 1) {
								invalidRamp = true;
								if (bottomRightRamp) {
									layout.walkAgain(group);
								}
								corners.clearRamp(i + 1, j);
							}
							else if (bottomLeftHeight > 1) {
								invalidRamp = true;
								if (bottomLeftRamp) {
									layout.walkAgain(group);
								}
								corners.clearRamp(i, j);
							}
						}
						if (!invalidRamp) {
							final String rampModelDir = cliffTypes.getRampModelDir(bottomLeftCliffTex);
							final String fileName = "Doodads\\Terrain\\" + rampModelDir + "\\" + rampModelDir
									+ getRampLetter(topLeftHeight, topLeftRamp)
									+ getRampLetter(topRightHeight, topRightRamp)
									+ getRampLetter(bottomRightHeight, bottomRightRamp)
									+ getRampLetter(bottomLeftHeight, bottomLeftRamp) + "0.mdx";

							if (cliffTypes.has(fileName)) {
								listener.ramp(k, fileName, i + ((horizontalRamp ? 1 : 0) * (facingLeft ? -1 : 0)),
										j - ((verticalRamp ? 1 : 0) * (facingDown ? 1 : 0)), bottomLeftCliffTex);
								corners.setRomp(i, j, true);
								final int acrossColumn = i + ((facingLeft ? -1 : 1) * (horizontalRamp ? 1 : 0));
								final int acrossRow = j + ((facingDown ? -1 : 1) * (verticalRamp ? 1 : 0));
								if ((corners.getCliffTexture(i, j) != bottomLeftCliffTex)
										|| (corners.getCliffTexture(i + 1, j) != bottomLeftCliffTex)
										|| (corners.getCliffTexture(i, j + 1) != bottomLeftCliffTex)
										|| (corners.getCliffTexture(i + 1, j + 1) != bottomLeftCliffTex)
										|| (corners.getCliffTexture(acrossColumn, acrossRow) != bottomLeftCliffTex)) {
									layout.walkAgain(group);
								}
								corners.setCliffTexture(i, j, bottomLeftCliffTex);
								corners.setCliffTexture(i + 1, j, bottomLeftCliffTex);
								corners.setCliffTexture(i, j + 1, bottomLeftCliffTex);
								corners.setCliffTexture(i + 1, j + 1, bottomLeftCliffTex);
								corners.setCliffTexture(acrossColumn, acrossRow, bottomLeftCliffTex);
								corners.setRomp(acrossColumn, acrossRow, true);

								continue;
							}
						}
					}
				}

				if (isCornerRampEntrance(corners, columns, rows, i, j)) {
					continue;
				}

				if (touchesRampSlope(corners, columns, rows, i, j)) {
					corners.setOpenCliff(i, j, true);
					continue;
				}

				listener.cliff(k, i, j, base, bottomLeftCliffTex);
			}
		}
		for (final int k : walked) {
			final int i = cells[k] / rows;
			final int j = cells[k] % rows;
			if (corners.isRamp(i, j) && !corners.isRomp(i, j)) {
				if (corners.isHideCliff(i, j)) {
					layout.walkAgain(layout.groups[k]);
				}
				corners.setHideCliff(i, j, false);
			}
		}
	}

	private static boolean touchesRampSlope(final Corners corners, final int columns, final int rows,
			final int x, final int y) {
		return (rampHeight(corners, columns, rows, x, y) != 0f) || (rampHeight(corners, columns, rows, x + 1, y) != 0f)
				|| (rampHeight(corners, columns, rows, x, y + 1) != 0f)
				|| (rampHeight(corners, columns, rows, x + 1, y + 1) != 0f);
	}

	/** Whether the cell is the slope of a ramp: all four corners flagged ramp, not split diagonally. */
	public static boolean isCornerRampEntrance(final Corners corners, final int columns, final int rows,
			final int x, final int y) {
		if ((x == columns) || (y == rows)) {
			return false;
		}

		return corners.isRamp(x, y) && corners.isRamp(x, y + 1) && corners.isRamp(x + 1, y)
				&& corners.isRamp(x + 1, y + 1)
				&& !((corners.getLayerHeight(x, y) == corners.getLayerHeight(x + 1, y + 1))
						&& (corners.getLayerHeight(x, y + 1) == corners.getLayerHeight(x + 1, y)));
	}

	/**
	 * Ramp height a corner adds to its cliff level: half a level where it is the lowest corner of a ramp slope cell
	 * next to it.
	 */
	public static float rampHeight(final Corners corners, final int columns, final int rows, final int i,
			final int j) {
		if (!corners.isRamp(i, j)) {
			// All four corners of a slope are flagged ramp.
			return 0f;
		}
		for (int xOffset = -1; xOffset <= 0; xOffset++) {
			for (int yOffset = -1; yOffset <= 0; yOffset++) {
				if (((i + xOffset) >= 0) && ((i + xOffset) < (columns - 1)) && ((j + yOffset) >= 0)
						&& ((j + yOffset) < (rows - 1))) {
					final int column = i + xOffset;
					final int row = j + yOffset;
					final int base = Math.min(
							Math.min(corners.getLayerHeight(column, row), corners.getLayerHeight(column + 1, row)),
							Math.min(corners.getLayerHeight(column, row + 1), corners.getLayerHeight(column + 1, row + 1)));
					if (corners.getLayerHeight(i, j) != base) {
						continue;
					}

					if (isCornerRampEntrance(corners, columns, rows, i + xOffset, j + yOffset)) {
						return 0.5f;
					}
				}
			}
		}
		return 0f;
	}

	private static char getRampLetter(final int layerHeightOffset, final boolean isRamp) {
		if (isRamp) {
			switch (layerHeightOffset) {
			case 0:
				return 'L';
			case 1:
				return 'H';
			case 2:
				return 'X';
			default:
				throw new IllegalArgumentException("Invalid ramp");
			}
		}
		else {
			return (char) ('A' + layerHeightOffset);
		}
	}
}
