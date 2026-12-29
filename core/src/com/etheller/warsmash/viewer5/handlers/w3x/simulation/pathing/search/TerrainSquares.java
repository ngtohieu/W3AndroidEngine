package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import java.util.Arrays;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.WayGateEdges;

/**
 * The map as the long search sees it for one kind of movement: squares of 64 units, open when the terrain, buildings
 * and trees leave all of the square free, joined in fours to squares of 128, 256 and 512 while all of these are open.
 * An open square of any size is one node, named by its lowest square. For wide units a square stands for the two by
 * two squares it is the lowest of.
 */
public final class TerrainSquares {
	private static final int LARGEST = PathSearchConstants.LARGEST_SQUARE;
	private static final int MAX_CHANGES = 64;

	private final PathingGrid grid;
	private final MovementType movementType;
	private final int room;
	private final int width;
	private final int height;
	/** The side of the largest open square each square is part of, zero for one that is not open. */
	private final byte[] sizes;
	private final int[] changes = new int[MAX_CHANGES * 4];
	private int version;

	public TerrainSquares(final PathingGrid grid, final MovementType movementType, final boolean wide) {
		this.grid = grid;
		this.movementType = movementType;
		this.room = (wide ? 2 : 1) * PathSearchConstants.SQUARE_CELLS;
		this.width = ((grid.getWidth() + PathSearchConstants.SQUARE_CELLS) - 1) / PathSearchConstants.SQUARE_CELLS;
		this.height = ((grid.getHeight() + PathSearchConstants.SQUARE_CELLS) - 1) / PathSearchConstants.SQUARE_CELLS;
		this.sizes = new byte[this.width * this.height];
		rebuild(0, 0, this.width - 1, this.height - 1);
		this.version = grid.getOverlayVersion();
	}

	/** The square a unit in a cell counts as standing in; the lowest of its two by two for a wide one. */
	int getSquareX(final int cell) {
		return squareOf(cell, this.width);
	}

	int getSquareY(final int cell) {
		return squareOf(cell, this.height);
	}

	private int squareOf(final int cell, final int count) {
		final int square = (cell - (this.room > PathSearchConstants.SQUARE_CELLS ? 1 : 0))
				/ PathSearchConstants.SQUARE_CELLS;
		return Math.max(0, Math.min(square, count - 1));
	}

	/** Whether a unit in the node can stand in the area of a way gate. */
	boolean touchesGate(final int node, final WayGateEdges gates, final int gate) {
		final int size = getNodeSize(node);
		final int x = node % this.width;
		final int y = node / this.width;
		return (getSquareX(gates.getMinCellX(gate)) < (x + size)) && (getSquareY(gates.getMinCellY(gate)) < (y + size))
				&& (getSquareX(gates.getMaxCellX(gate)) >= x) && (getSquareY(gates.getMaxCellY(gate)) >= y);
	}

	boolean hasScripted() {
		return this.grid.isTerrainScriptedBetween(this.grid.getWorldX(0), this.grid.getWorldY(0),
				this.grid.getWorldX(this.grid.getWidth() - 1), this.grid.getWorldY(this.grid.getHeight() - 1));
	}

	/** Whether a script has changed the ground a unit would need in the square, or right beside it. */
	boolean isScripted(final int x, final int y) {
		if (!isInside(x, y)) {
			return false;
		}
		final int middle = this.room / 2;
		return this.grid.isTerrainScripted(this.grid.getWorldX((x * PathSearchConstants.SQUARE_CELLS) + middle),
				this.grid.getWorldY((y * PathSearchConstants.SQUARE_CELLS) + middle), middle + 1);
	}

	/** Takes over what changed on the map since the last call. */
	public void refresh() {
		if (this.version == this.grid.getOverlayVersion()) {
			return;
		}
		final int count = this.grid.collectOverlayChanges(this.version, this.changes);
		if (count < 0) {
			rebuild(0, 0, this.width - 1, this.height - 1);
		}
		for (int i = 0; i < count; i++) {
			// a change also closes the squares before it that ask for this one as part of their room
			final int before = this.room - 1;
			rebuild(Math.max(this.changes[i * 4] - before, 0) / PathSearchConstants.SQUARE_CELLS,
					Math.max(this.changes[(i * 4) + 1] - before, 0) / PathSearchConstants.SQUARE_CELLS,
					this.changes[(i * 4) + 2] / PathSearchConstants.SQUARE_CELLS,
					this.changes[(i * 4) + 3] / PathSearchConstants.SQUARE_CELLS);
		}
		this.version = this.grid.getOverlayVersion();
	}

	private void rebuild(final int minX, final int minY, final int maxX, final int maxY) {
		for (int y = (minY / LARGEST) * LARGEST; y <= maxY; y += LARGEST) {
			for (int x = (minX / LARGEST) * LARGEST; x <= maxX; x += LARGEST) {
				rebuildLargest(x, y);
			}
		}
	}

	private void rebuildLargest(final int minX, final int minY) {
		final int endX = Math.min(minX + LARGEST, this.width);
		final int endY = Math.min(minY + LARGEST, this.height);
		for (int y = minY; y < endY; y++) {
			for (int x = minX; x < endX; x++) {
				this.sizes[(y * this.width) + x] = (byte) (hasRoom(x, y) ? 1 : 0);
			}
		}
		for (int size = 2; size <= LARGEST; size *= 2) {
			final int half = size / 2;
			for (int y = minY; (y + size) <= endY; y += size) {
				for (int x = minX; (x + size) <= endX; x += size) {
					if ((sizeAt(x, y) == half) && (sizeAt(x + half, y) == half) && (sizeAt(x, y + half) == half)
							&& (sizeAt(x + half, y + half) == half)) {
						for (int row = y; row < (y + size); row++) {
							Arrays.fill(this.sizes, (row * this.width) + x, (row * this.width) + x + size, (byte) size);
						}
					}
				}
			}
		}
	}

	private boolean hasRoom(final int x, final int y) {
		final int firstX = x * PathSearchConstants.SQUARE_CELLS;
		final int firstY = y * PathSearchConstants.SQUARE_CELLS;
		if (((firstX + this.room) > this.grid.getWidth()) || ((firstY + this.room) > this.grid.getHeight())) {
			return false;
		}
		for (int cellY = firstY; cellY < (firstY + this.room); cellY++) {
			for (int cellX = firstX; cellX < (firstX + this.room); cellX++) {
				if (!this.movementType.isPathable(this.grid.getCellPathingInside(cellX, cellY))) {
					return false;
				}
			}
		}
		return true;
	}

	private int sizeAt(final int x, final int y) {
		return this.sizes[(y * this.width) + x];
	}

	public int getWidth() {
		return this.width;
	}

	public int getHeight() {
		return this.height;
	}

	public boolean isInside(final int x, final int y) {
		return (x >= 0) && (y >= 0) && (x < this.width) && (y < this.height);
	}

	public boolean isOpen(final int x, final int y) {
		return isInside(x, y) && (sizeAt(x, y) != 0);
	}

	/** The side of the node, in smallest squares; one for a square that is not open. */
	public int getNodeSize(final int node) {
		return Math.max(this.sizes[node], 1);
	}

	/** The node a square inside the map is part of; one that is not open is a node of its own. */
	public int getNode(final int x, final int y) {
		final int size = Math.max(sizeAt(x, y), 1);
		return ((y & -size) * this.width) + (x & -size);
	}
}
