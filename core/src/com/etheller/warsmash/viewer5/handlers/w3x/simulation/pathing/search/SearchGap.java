package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

/** When a unit that has a way may search again: for a target that moves, or because something stopped it. */
public final class SearchGap {
	private SearchGap() {
	}

	/** Whether enough walk ticks have gone by since the unit's last search of the kind, or that one was a cheap one. */
	public static boolean isOver(final int ticksSinceLast, final boolean lastWasCheap) {
		return lastWasCheap || (ticksSinceLast >= PathSearchConstants.SEARCH_GAP_TICKS);
	}

	/** Whether the target has come into another square of the map since the unit searched for it. */
	public static boolean isInOtherSquare(final int searchedCellX, final int searchedCellY, final int cellX,
			final int cellY) {
		final int cells = PathSearchConstants.SQUARE_CELLS;
		return (Math.floorDiv(searchedCellX, cells) != Math.floorDiv(cellX, cells))
				|| (Math.floorDiv(searchedCellY, cells) != Math.floorDiv(cellY, cells));
	}

	public static boolean wasCheapLong(final int nodesTaken) {
		return nodesTaken < PathSearchConstants.CHEAP_LONG_NODES;
	}

	public static boolean isLocalCheap(final int playerLocalNodesUsed) {
		return playerLocalNodesUsed < PathSearchConstants.CHEAP_LOCAL_USED;
	}
}
