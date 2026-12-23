package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.RemovablePathingMapInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CSightHeights;

/**
 * The cells a unit sees, kept while it stands in the same fog cell with the same sight and nothing that cuts sight has
 * changed.
 */
final class CUnitVisionStamp {
	private int cellX;
	private int cellY;
	private int sightCells = -1;
	private int level;
	private boolean flying;
	private int heightsVersion;
	private RemovablePathingMapInstance own;
	/** The cells, as {@link CSightHeights#look} gives them. */
	private int[] firstCells = new int[0];
	private long[] masks = new long[0];
	private int count;

	/** Works the cells out again unless they were seen under the same conditions. */
	void look(final CSightHeights heights, final int cellX, final int cellY, final int sightCells, final int level,
			final boolean flying, final RemovablePathingMapInstance own) {
		final int version = heights.updateFor(own);
		if ((this.sightCells == sightCells) && (this.cellX == cellX) && (this.cellY == cellY)
				&& (this.flying == flying)
				&& (flying || ((this.level == level) && (this.heightsVersion == version) && (this.own == own)))) {
			return;
		}
		this.cellX = cellX;
		this.cellY = cellY;
		this.sightCells = sightCells;
		this.level = level;
		this.flying = flying;
		this.heightsVersion = version;
		this.own = own;
		this.count = heights.look(cellX, cellY, sightCells, level, flying, own);
		if (this.masks.length < this.count) {
			this.firstCells = new int[this.count];
			this.masks = new long[this.count];
		}
		System.arraycopy(heights.getFirstCells(), 0, this.firstCells, 0, this.count);
		System.arraycopy(heights.getMasks(), 0, this.masks, 0, this.count);
	}

	int[] getFirstCells() {
		return this.firstCells;
	}

	long[] getMasks() {
		return this.masks;
	}

	int getCount() {
		return this.count;
	}
}
