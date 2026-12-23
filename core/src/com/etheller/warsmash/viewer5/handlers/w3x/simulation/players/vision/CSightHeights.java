package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision;

import java.util.Arrays;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.RemovablePathingMapInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CTerrainData;

/**
 * How high each cell of the fog of war stands in the way of sight, in cliff levels, and what a viewer sees over it.
 * All of it follows from the terrain and the sight blockers in the pathing grid, so a save leaves it out.
 */
public final class CSightHeights {
	private static final int CHANGES = 64;
	private static final byte OPEN = 0;
	/** Seen, but it hides what is behind it. */
	private static final byte HIGHER = 1;
	private static final byte HIDDEN = 2;
	/** The bit of the viewer's column in a row of up to {@link #ROW_RADIUS} cells each way. */
	private static final int MIDDLE = 31;
	private static final int ROW_RADIUS = 31;
	private static final long VIEWER = 1L << MIDDLE;
	private static final long LEFT = VIEWER - 1;
	private static final long RIGHT = -1L << (MIDDLE + 1);

	private final PathingGrid pathingGrid;
	private final int columns;
	private final int rows;
	/** The cells of a row of the fog of war, which has one more than the map. */
	private final int stride;
	private final byte[] terrainLevels;
	/** The terrain's level, or the top of the highest sight blocker that stands on the cell. */
	private byte[] levels;
	/** For each level a viewer has looked from, a bit for every cell of the fog of war that is higher. */
	private final long[][] higherThan = new long[Byte.MAX_VALUE + 1][];
	private final int[] changes = new int[CHANGES * 4];
	private int overlayVersion;
	private int version;
	/** What the walk of one viewer found of each cell. */
	private byte[] marks;
	/** The heights of the cells the viewer stands on, while it looks. */
	private byte[] ownLevels = new byte[16];
	/** By radius: the cells of the circle in each row out from the viewer. */
	private final long[][] circles = new long[ROW_RADIUS + 1][];
	private int[] firstCells = new int[64];
	private long[] masks = new long[64];
	private int count;

	public CSightHeights(final PathingGrid pathingGrid, final CTerrainData terrain) {
		this.pathingGrid = pathingGrid;
		this.columns = pathingGrid.getWidth() / CPlayerFogOfWar.PATHING_RATIO;
		this.rows = pathingGrid.getHeight() / CPlayerFogOfWar.PATHING_RATIO;
		this.stride = this.columns + 1;
		this.terrainLevels = new byte[this.columns * this.rows];
		for (int y = 0; y < this.rows; y++) {
			for (int x = 0; x < this.columns; x++) {
				this.terrainLevels[(y * this.columns) + x] = (byte) terrain.getHighestLevel(x, y);
			}
		}
		this.overlayVersion = pathingGrid.getOverlayVersion();
		this.levels = collectLevels();
		for (final byte level : this.terrainLevels) {
			getHigherThan(level);
		}
	}

	/** Changes whenever the height of a cell does. */
	public int update() {
		final int current = this.pathingGrid.getOverlayVersion();
		if (current != this.overlayVersion) {
			final int count = this.pathingGrid.collectOverlayChanges(this.overlayVersion, this.changes);
			this.overlayVersion = current;
			boolean changed = false;
			if (count < 0) {
				final byte[] collected = collectLevels();
				if (!Arrays.equals(collected, this.levels)) {
					this.levels = collected;
					Arrays.fill(this.higherThan, null);
					changed = true;
				}
			}
			for (int i = 0; i < count; i++) {
				changed |= updateLevels(this.changes[i * 4] / CPlayerFogOfWar.PATHING_RATIO,
						this.changes[(i * 4) + 1] / CPlayerFogOfWar.PATHING_RATIO,
						Math.min(this.changes[(i * 4) + 2] / CPlayerFogOfWar.PATHING_RATIO, this.columns - 1),
						Math.min(this.changes[(i * 4) + 3] / CPlayerFogOfWar.PATHING_RATIO, this.rows - 1));
			}
			if (changed) {
				this.version++;
			}
		}
		return this.version;
	}

	/**
	 * Changes whenever what this viewer sees may do. One that blocks sight itself looks through its own cells, where
	 * another blocker can come or go without a change of the cell's height.
	 */
	public int updateFor(final RemovablePathingMapInstance own) {
		final int heights = update();
		return (own != null) && own.isSightBlocker() ? this.overlayVersion : heights;
	}

	private byte[] collectLevels() {
		final byte[] collected = new byte[this.terrainLevels.length];
		this.pathingGrid.collectOccluderLevels(collected, this.columns);
		for (int i = 0; i < collected.length; i++) {
			collected[i] = (byte) Math.min(this.terrainLevels[i] + collected[i], Byte.MAX_VALUE);
		}
		return collected;
	}

	private boolean updateLevels(final int minX, final int minY, final int maxX, final int maxY) {
		boolean changed = false;
		for (int y = minY; y <= maxY; y++) {
			for (int x = minX; x <= maxX; x++) {
				final byte level = levelOf(x, y, null);
				if (level != this.levels[(y * this.columns) + x]) {
					setLevel(x, y, level);
					changed = true;
				}
			}
		}
		return changed;
	}

	private void setLevel(final int x, final int y, final byte level) {
		this.levels[(y * this.columns) + x] = level;
		final int cell = (y * this.stride) + x;
		for (int i = 0; i < this.higherThan.length; i++) {
			final long[] higher = this.higherThan[i];
			if (higher != null) {
				if (level > i) {
					higher[cell >>> 6] |= 1L << cell;
				}
				else {
					higher[cell >>> 6] &= ~(1L << cell);
				}
			}
		}
	}

	private byte levelOf(final int x, final int y, final RemovablePathingMapInstance without) {
		return (byte) Math.min(this.terrainLevels[(y * this.columns) + x]
				+ this.pathingGrid.getOccluderLevels(x, y, without), Byte.MAX_VALUE);
	}

	private long[] getHigherThan(final int level) {
		long[] higher = this.higherThan[level];
		if (higher == null) {
			// One word more than the cells need, so that a row of a viewer at the last of them can be read whole.
			higher = new long[((this.stride * (this.rows + 1)) >>> 6) + 2];
			final byte[] levels = this.levels;
			for (int y = 0; y < this.rows; y++) {
				final int row = y * this.columns;
				int cell = y * this.stride;
				long word = higher[cell >>> 6];
				for (int x = 0; x < this.columns; x++) {
					// The sign bit of the difference: set where the cell is higher.
					word |= ((long) (level - levels[row + x]) >>> 63) << cell;
					cell++;
					if ((cell & 63) == 0) {
						higher[(cell >>> 6) - 1] = word;
						word = 0;
					}
				}
				higher[cell >>> 6] |= word;
			}
			this.higherThan[level] = higher;
		}
		return higher;
	}

	/**
	 * Works out the cells a viewer sees: {@link #getFirstCells()} has a cell of the fog of war for each part and
	 * {@link #getMasks()} the 64 cells from it on, a bit for each one seen, all of one row. Measured: a cell is hidden
	 * when the cell before it on the way out, straight or diagonal, is hidden itself or higher than the viewer, so the
	 * first higher cell is seen and those behind it are not.
	 *
	 * @param viewerLevel the cliff level the viewer looks from
	 * @param flying      sees the whole circle
	 * @param own         what the viewer itself blocks, which is not in its own way, or null
	 * @return the number of parts
	 */
	public int look(final int indexX, final int indexY, final int sightCells, final int viewerLevel,
			final boolean flying, final RemovablePathingMapInstance own) {
		this.count = 0;
		final int viewerX = Math.max(0, Math.min(indexX, this.columns - 1));
		final int viewerY = Math.max(0, Math.min(indexY, this.rows - 1));
		final int radius = Math.min(sightCells, this.columns + this.rows);
		if (flying || (radius <= 2)) {
			addCircle(viewerX, viewerY, radius);
		}
		else {
			update();
			if ((own == null) || !own.isSightBlocker()) {
				walk(viewerX, viewerY, radius, viewerLevel);
			}
			else {
				walkWithout(own, viewerX, viewerY, radius, viewerLevel);
			}
		}
		return this.count;
	}

	public int[] getFirstCells() {
		return this.firstCells;
	}

	public long[] getMasks() {
		return this.masks;
	}

	/** Measured: the two smallest circles are the cells around the viewer, the second with one more each way. */
	private static int reachOf(final int y, final int before, final int radius) {
		if (radius <= 2) {
			return y == 0 ? radius : y == 1 ? 1 : 0;
		}
		int reach = before;
		while (!CPlayerFogOfWar.isInSight(reach, y, radius)) {
			reach--;
		}
		return reach;
	}

	private void addCircle(final int viewerX, final int viewerY, final int radius) {
		int reach = radius;
		for (int y = 0; y <= radius; y++) {
			reach = reachOf(y, reach, radius);
			final int fromX = Math.max(viewerX - reach, 0);
			final int toX = Math.min(viewerX + reach, this.columns - 1);
			if ((viewerY + y) < this.rows) {
				addSpan(fromX, toX, viewerY + y);
			}
			if ((y > 0) && (viewerY >= y)) {
				addSpan(fromX, toX, viewerY - y);
			}
		}
	}

	private void addSpan(final int fromX, final int toX, final int y) {
		for (int x = fromX; x <= toX; x += 64) {
			add((y * this.stride) + x, bits(0, Math.min(toX - x, 63)));
		}
	}

	private void add(final int firstCell, final long mask) {
		if (this.count >= this.masks.length) {
			this.firstCells = Arrays.copyOf(this.firstCells, this.count * 2);
			this.masks = Arrays.copyOf(this.masks, this.count * 2);
		}
		this.firstCells[this.count] = firstCell;
		this.masks[this.count] = mask;
		this.count++;
	}

	/** The bits from one to another, both included. */
	private static long bits(final int from, final int to) {
		return (-1L >>> (63 - to)) & (-1L << from);
	}

	private void walkWithout(final RemovablePathingMapInstance own, final int viewerX, final int viewerY,
			final int radius, final int viewerLevel) {
		final int[] cells = own.getCells();
		final int minX = Math.max(cells[0], 0) / CPlayerFogOfWar.PATHING_RATIO;
		final int minY = Math.max(cells[1], 0) / CPlayerFogOfWar.PATHING_RATIO;
		final int count = Math.min(cells[2] / CPlayerFogOfWar.PATHING_RATIO, this.columns - 1) + 1 - minX;
		final int maxY = Math.min(cells[3] / CPlayerFogOfWar.PATHING_RATIO, this.rows - 1);
		if ((count <= 0) || (maxY < minY)) {
			walk(viewerX, viewerY, radius, viewerLevel);
			return;
		}
		final int needed = count * ((maxY - minY) + 1);
		if (this.ownLevels.length < needed) {
			this.ownLevels = new byte[needed];
		}
		for (int y = minY; y <= maxY; y++) {
			System.arraycopy(this.levels, (y * this.columns) + minX, this.ownLevels, (y - minY) * count, count);
			for (int x = 0; x < count; x++) {
				setLevel(minX + x, y, levelOf(minX + x, y, own));
			}
		}
		walk(viewerX, viewerY, radius, viewerLevel);
		for (int y = minY; y <= maxY; y++) {
			for (int x = 0; x < count; x++) {
				setLevel(minX + x, y, this.ownLevels[((y - minY) * count) + x]);
			}
		}
	}

	private void walk(final int viewerX, final int viewerY, final int radius, final int viewerLevel) {
		if (radius <= ROW_RADIUS) {
			walkRows(viewerX, viewerY, radius, getHigherThan(viewerLevel));
		}
		else {
			walkCells(viewerX, viewerY, radius, viewerLevel);
		}
	}

	private long[] getCircle(final int radius) {
		long[] circle = this.circles[radius];
		if (circle == null) {
			circle = new long[radius + 1];
			int reach = radius;
			for (int y = 0; y <= radius; y++) {
				reach = reachOf(y, reach, radius);
				circle[y] = bits(MIDDLE - reach, MIDDLE + reach);
			}
			this.circles[radius] = circle;
		}
		return circle;
	}

	/** The walk with a row of cells at a time, a bit for each, the viewer's column in the middle. */
	private void walkRows(final int viewerX, final int viewerY, final int radius, final long[] higher) {
		final long[] circle = getCircle(radius);
		final long inMap = bits(Math.max(0, MIDDLE - viewerX),
				Math.min(MIDDLE + ROW_RADIUS, (MIDDLE + this.columns) - 1 - viewerX));
		final long cells = circle[0] & inMap;
		final int start = ((viewerY * this.stride) + viewerX) - MIDDLE;
		final long free = cells & ~rowOf(higher, start);
		final long openRight = openFrom(MIDDLE + 1, free);
		final long openLeft = openBefore(MIDDLE, free);
		addRow(start, cells & (VIEWER | (VIEWER << 1) | (VIEWER >>> 1) | openRight | (openRight << 1) | openLeft
				| (openLeft >>> 1)));
		final long open = VIEWER | openRight | openLeft;
		walkRowsOut(viewerY, start, radius, 1, circle, inMap, higher, open);
		walkRowsOut(viewerY, start, radius, -1, circle, inMap, higher, open);
	}

	/** From the row of the viewer up or down, for as long as one row leaves the next something to see. */
	private void walkRowsOut(final int viewerY, final int viewerStart, final int radius, final int direction,
			final long[] circle, final long inMap, final long[] higher, final long viewersRow) {
		long open = viewersRow;
		int start = viewerStart;
		final int last = Math.min(radius, direction > 0 ? this.rows - 1 - viewerY : viewerY);
		for (int y = 1; (y <= last) && (open != 0); y++) {
			start += direction * this.stride;
			final long cells = circle[y] & inMap;
			final long free = ~rowOf(higher, start);
			// Those whose cell before them on the diagonal is open.
			final long diagonal = cells & (((open << 1) & RIGHT) | ((open >>> 1) & LEFT));
			final int right = MIDDLE + y;
			final int left = MIDDLE - y;
			// Up to the diagonals the other cell before one is across the row, past them along it.
			long seen = (cells & open & VIEWER) | (diagonal & ((1L << right) | (1L << left)));
			if (y > 1) {
				seen |= diagonal & open & bits(left + 1, right - 1);
			}
			if (((seen & free) & (1L << right)) != 0) {
				final long along = openFrom(right + 1, diagonal & free);
				seen |= diagonal & (along | (along << 1) | ((1L << right) << 1));
			}
			if (((seen & free) & (1L << left)) != 0) {
				final long along = openBefore(left, diagonal & free);
				seen |= diagonal & (along | (along >>> 1) | ((1L << left) >>> 1));
			}
			addRow(start, seen);
			open = seen & free;
		}
	}

	/** The unbroken run of set bits from one up. */
	private static long openFrom(final int bit, final long bits) {
		if (bit > 63) {
			return 0;
		}
		final long shifted = bits >>> bit;
		return (shifted & ~(shifted + 1)) << bit;
	}

	/** The unbroken run of set bits right below one, down. */
	private static long openBefore(final int bit, final long bits) {
		if (bit == 0) {
			return 0;
		}
		final int run = Math.min(bit, Long.numberOfLeadingZeros(~(bits << (64 - bit))));
		return run == 0 ? 0 : bits(bit - run, bit - 1);
	}

	/** The 64 cells from one on; it can lie before the first cell, while the bits before that are not used. */
	private static long rowOf(final long[] higher, final int start) {
		if (start < 0) {
			return higher[0] << -start;
		}
		final int shift = start & 63;
		return shift == 0 ? higher[start >>> 6]
				: (higher[start >>> 6] >>> shift) | (higher[(start >>> 6) + 1] << (64 - shift));
	}

	private void addRow(final int start, final long seen) {
		if (seen != 0) {
			add(Math.max(start, 0), start < 0 ? seen >>> -start : seen);
		}
	}

	private void walkCells(final int viewerX, final int viewerY, final int radius, final int viewerLevel) {
		if (this.marks == null) {
			this.marks = new byte[this.levels.length];
		}
		walkRow(viewerX, viewerY, 0, 0, radius, viewerLevel);
		int reach = radius;
		for (int y = 1; (y <= radius) && ((viewerY + y) < this.rows); y++) {
			reach = reachOf(y, reach, radius);
			walkRow(viewerX, viewerY, y, 1, reach, viewerLevel);
		}
		reach = radius;
		for (int y = 1; (y <= radius) && (viewerY >= y); y++) {
			reach = reachOf(y, reach, radius);
			walkRow(viewerX, viewerY, y, -1, reach, viewerLevel);
		}
	}

	/**
	 * One row, from the viewer's column out to both sides; the row before it, nearer to the viewer, is done. The way out
	 * to a cell farther along the row than the row is from the viewer goes along the row, to the others across it.
	 */
	private void walkRow(final int viewerX, final int viewerY, final int y, final int direction, final int reach,
			final int viewerLevel) {
		final int row = (viewerY + (y * direction)) * this.columns;
		final int middle = row + viewerX;
		final int inward = -direction * this.columns;
		final byte[] levels = this.levels;
		final byte[] marks = this.marks;
		// The viewer's own cell never stands in the way.
		marks[middle] = y == 0 ? OPEN
				: (y > 1) && (marks[middle + inward] != OPEN) ? HIDDEN : levels[middle] > viewerLevel ? HIGHER : OPEN;
		final int left = Math.min(reach, viewerX);
		final int right = Math.min(reach, this.columns - 1 - viewerX);
		for (int side = -1; side <= 1; side += 2) {
			final int count = side < 0 ? left : right;
			for (int x = 1; x <= count; x++) {
				final int index = middle + (side * x);
				boolean hidden = false;
				if ((x > 1) || (y > 1)) {
					hidden = (y > 0) && (marks[(index - side) + inward] != OPEN);
					if (x > y) {
						hidden |= marks[index - side] != OPEN;
					}
					else if (x < y) {
						hidden |= marks[index + inward] != OPEN;
					}
				}
				marks[index] = hidden ? HIDDEN : levels[index] > viewerLevel ? HIGHER : OPEN;
			}
		}
		int x = viewerX - left;
		while (x <= (viewerX + right)) {
			if (marks[row + x] == HIDDEN) {
				x++;
				continue;
			}
			final int from = x;
			do {
				x++;
			}
			while ((x <= (viewerX + right)) && (marks[row + x] != HIDDEN));
			addSpan(from, x - 1, viewerY + (y * direction));
		}
	}
}
