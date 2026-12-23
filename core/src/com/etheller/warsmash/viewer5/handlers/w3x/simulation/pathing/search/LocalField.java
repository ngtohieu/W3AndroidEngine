package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

/** What the local search asks about a unit's place on the 32 unit cells. */
public interface LocalField {
	/** Whether the unit can stand in the cell with its whole footprint; never outside the map. */
	boolean isFree(int cellX, int cellY);

	/** Whether the unit, standing in the cell, touches the unit it is going to. */
	boolean isAtTarget(int cellX, int cellY);
}
