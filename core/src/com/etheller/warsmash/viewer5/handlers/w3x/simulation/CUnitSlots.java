package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.Arrays;

/**
 * The places units have in the table of game objects; a unit group keeps the units of one type in the order of their
 * places. The place of a removed unit goes to the next unit made, the one freed last first. Without a freed place the
 * units a map is loaded with count upwards. Measured: units made later then stand before them, the newest first, so
 * those count downwards. Not a script handle id, which has a table of its own.
 */
public final class CUnitSlots {
	private int highest;
	private int lowest;
	private int[] freed = new int[16];
	private int freedCount;

	public int take(final boolean mapLoading) {
		if (this.freedCount > 0) {
			return this.freed[--this.freedCount];
		}
		return mapLoading ? ++this.highest : --this.lowest;
	}

	public void free(final int slot) {
		if (this.freedCount == this.freed.length) {
			this.freed = Arrays.copyOf(this.freed, this.freedCount * 2);
		}
		this.freed[this.freedCount++] = slot;
	}
}
