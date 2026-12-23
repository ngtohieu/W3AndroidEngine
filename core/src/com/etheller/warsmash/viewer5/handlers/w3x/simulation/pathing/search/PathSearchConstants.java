package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

/**
 * The numbers of the two-stage path search. Those marked "Assumed" are not measured: they are stand-ins that make the
 * search work and have to be replaced once the real values are known.
 */
public final class PathSearchConstants {
	/** The side of a cell of the local search. */
	public static final float CELL_SIZE = 32f;

	/** Assumed: the side of the smallest square of the long search, in cells (64 units), worked out from the offsets. */
	public static final int SQUARE_CELLS = 2;
	/** Assumed: the side of the largest square of the long search, in smallest squares (512 units; 128 and 256 between). */
	public static final int LARGEST_SQUARE = 8;
	/** From this collision radius on a unit needs two by two squares in the long search. */
	public static final float WIDE_RADIUS = 32f;
	/** How far into its square a point of the long way lies, in cells: 48 units, and 80 for a wide unit. */
	public static final int WAY_POINT_CELL = 1;
	public static final int WIDE_WAY_POINT_CELL = 2;

	/** Measure of one square of the long search: a straight step costs 24, a diagonal one 33. */
	public static final int SQUARE_COST = 24;
	public static final int WAY_GATE_COST = 1;
	public static final int LONG_LIMIT_MOVE = 5000;

	public static final int LOCAL_STRAIGHT_COST = 15;
	public static final int LOCAL_DIAGONAL_COST = 21;
	public static final int LOCAL_LIMIT = 700;

	/** Assumed: how far ahead on the long way the local search aims. */
	public static final float WALK_AHEAD = 512f;

	/** A walk tick is 0.03 seconds; the least time between two searches of a kind by one unit. */
	public static final int SEARCH_GAP_TICKS = 10;
	/** A long search of fewer nodes than this does not make its unit wait for the gap. */
	public static final int CHEAP_LONG_NODES = 32;
	/** Nor does a local one while the player has used fewer local nodes than this. */
	public static final int CHEAP_LOCAL_USED = 64;

	/** Assumed: a long search that may look at no more nodes than this counts as a cheap one. */
	public static final int CHEAP_LONG_LIMIT = 400;
	/** Assumed: the nodes a player may use up in each queue before its next searches wait. */
	public static final int LOCAL_BUDGET = 7000;
	public static final int CHEAP_LONG_BUDGET = 2000;
	public static final int LONG_BUDGET = 10000;
	public static final int LONG_TARGET_BUDGET = 10000;
	/** Assumed: after how many ticks the used nodes are set back to zero. */
	public static final int BUDGET_RESET_TICKS = 1;

	private PathSearchConstants() {
	}
}
