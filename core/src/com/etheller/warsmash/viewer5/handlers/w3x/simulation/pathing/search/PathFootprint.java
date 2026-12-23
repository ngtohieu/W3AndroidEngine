package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;

/** The square of pathing cells a unit takes up in the path search, by its collision radius. */
public final class PathFootprint {
	private PathFootprint() {
	}

	public static int cells(final float collisionRadius) {
		return PathingGrid.getFootprintCells(collisionRadius);
	}

	/** The first cell of a footprint on an axis, whose unit stands in the given cell; an even one lies to the low side. */
	public static int firstCell(final int cell, final int cells) {
		return cell - (cells / 2);
	}

	/** Whether the unit needs two by two squares in the long search. */
	public static boolean isWide(final float collisionRadius) {
		return collisionRadius >= PathSearchConstants.WIDE_RADIUS;
	}
}
