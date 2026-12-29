package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import java.lang.ref.SoftReference;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.Set;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.KeptBetweenGames;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedAddedFields;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;

public class CPathfindingProcessor implements SavedAddedFields {
	/** The flags of a cell any movement type reads. */
	private static final int PATHING_FLAGS_MASK = PathingGrid.PathingFlags.UNWALKABLE
			| PathingGrid.PathingFlags.UNFLYABLE | PathingGrid.PathingFlags.UNSWIMABLE;
	private static final int CROSSINGS = 64;
	/** For each movement type whether a cell is pathable for it, by the flags of the cell it reads. */
	private static final boolean[][] MOVEMENT_PATHABLE = new boolean[MovementType.values().length][];
	static {
		for (final MovementType movementType : MovementType.values()) {
			final boolean[] pathable = new boolean[PATHING_FLAGS_MASK + 1];
			for (int flags = 0; flags <= PATHING_FLAGS_MASK; flags++) {
				pathable[flags] = movementType.isPathable((short) flags);
			}
			MOVEMENT_PATHABLE[movementType.ordinal()] = pathable;
		}
	}
	private final Rectangle tempRect = new Rectangle();
	private final Rectangle segmentRect = new Rectangle();
	private int footprintCells = 1;
	/** Where the line segmentClearOfTerrain found clear comes to an edge of a cell, and its end. */
	private float[] crossings = new float[CROSSINGS];
	private int crossingCount;
	private int gameTurnTick;
	private final PathingGrid pathingGrid;
	private final CWorldCollision worldCollision;
	private final LinkedList<PathfindingJob> moveQueue = new LinkedList<>();
	/**
	 * Measured on 1.29: a unit waiting for its path among many of its owner's keeps its turn when it gets the same
	 * order again. Here a new order takes the unit's search out of the queue and its next update asks again, so a
	 * search asked again within a couple of updates goes back to the place the old one had.
	 */
	private final Map<CBehaviorMove, int[]> withdrawnTurns = new IdentityHashMap<>();
	private int nextTurn = 0;
	private final SharedGraph graph;
	// things with modified state per current job:
	private final int[] goalCells = new int[9];
	private final float[] goalCellX = new float[9];
	private final float[] goalCellY = new float[9];
	private int goals = 0;
	private int pathfindJobId = 0;
	/**
	 * Measured on 1.29: a small unit (collision 16) ordered into a wood walks to the free point nearest the order point
	 * even when that is round the far side, which rings a whole cell apart often tie and miss; a larger one (a Footman
	 * in a group, a Paladin onto a Circle of Power) stops where rings a whole cell apart put it.
	 */
	private static final float NEAREST_PATHABLE_FINE_STEP = 16f;
	private static final float NEAREST_PATHABLE_STEP = 32f;
	private static final float NEAREST_PATHABLE_RADIUS = 1024f;
	private static final int MAX_NEAREST_RINGS = (int) (NEAREST_PATHABLE_RADIUS / NEAREST_PATHABLE_FINE_STEP);
	private static final float BESIDE_UNIT_CELL = 32f;
	private static final float BESIDE_GOAL_REACH = 48f;
	/**
	 * Measured on 1.29: round a wall that scripts have made unwalkable a unit finds its way only as far as such a
	 * search goes, about max(2048, 4 * cells^2) steps (cells = the straight distance in cells): a wall of 1056 is
	 * walked round, a wall of 2112 or a cup is not, though the way round exists, and the unit stops at the point nearest
	 * to its target that it found. Over terrain and destructables the search goes on much further.
	 */
	private static final int MIN_SEARCH_ITERATIONS = 4096;
	private static final int MIN_SCRIPTED_SEARCH_ITERATIONS = 2048;
	private static final int SCRIPTED_TERRAIN_CELLS = 3;
	private static final int SCRIPTED_GOAL_CELLS = 8;
	/**
	 * Measured on 1.29: a unit of Neutral Passive that has had Wander (a Sheep, a Peasant given Wander, also once
	 * Wander is removed again) ordered behind a wood stops in the first corner it walks into on the way, where any
	 * other unit, a Player's Sheep too, walks the long way round. Its search looks only a few steps around where it
	 * stands and it walks to the point of that search nearest the target, sliding along what stands in its way.
	 */
	private static final int SHORT_SEARCH_ITERATIONS = 16;
	/**
	 * Measured on 1.29: ordered onto blocked ground (a wood), a unit walks round to the free point nearest the order point
	 * only when the nearest it can get on its own side is more than sqrt(2) times as far from it, or no nearer than where
	 * it stands (a unit already at the edge walks round); otherwise it stops on its own side, at the point nearest the
	 * order point that the first steps of its search reached. A free point those first steps already get to (a doodad
	 * in open ground) is simply walked to. Only for a move a player or a script ordered: a unit running from an
	 * attacker keeps to the nearest free point.
	 */
	private static final int NEAR_SIDE_ITERATIONS = 512;
	private static final double NEAR_SIDE_RATIO = StrictMath.sqrt(2);
	private static final float NEAR_SIDE_MIN_GAIN = 32f;
	private static final float SLIDE_STEP = 4f;
	private static final int SLIDE_STEPS = 64;
	private static final int WITHDRAWN_TURN_UPDATES = 2;
	private static final int DETOUR_ITERATION_FACTOR = 16;
	/**
	 * A goal that standing units close off cannot be reached, however far the search looks: the original walks to the
	 * ring and stops there. Such a pocket is found by a small fill from the goal; the search then ends once it has got
	 * to the ring and has looked a little way beyond the straight line, instead of filling the map for a way in.
	 */
	private static final int ENCLOSED_POCKET_CELLS = 1024;
	private static final float ENCLOSED_STOP_MARGIN = 192f;
	private static final double ENCLOSED_FLOOD_MARGIN = 1024;
	/** A free line this many cells long from the goal means the ground round it is open: no fill is needed. */
	private static final int ENCLOSED_OPEN_REACH = 12;
	@SavedTransient
	private int[] enclosedSeen;
	@SavedTransient
	private int[] enclosedQueue;
	/** The cells of the queue still to look at by their distance from the unit: the last of each, and the one before. */
	private static final int ENCLOSED_DISTANCES = 128;
	@SavedTransient
	private int[] enclosedAt;
	@SavedTransient
	private int[] enclosedNext;
	/** Stamp and pathable epoch of the warm-up search; a real search's are counted up from one, so never these. */
	private static final int WARM_UP_STAMP = Integer.MAX_VALUE;
	private static final int WARM_UP_EPOCH = Integer.MAX_VALUE - 1;
	private static final int WARM_UP_ITERATIONS = 6000;
	/** What settling a region of the region graph's search is worth, in iterations of the fine one (measured: about 3 to 4). */
	private static final int REGION_POP_COST = 4;
	/**
	 * Iterations one tick may spend on searches. A search that has already used that much in earlier ticks is given as
	 * much again each tick, up to the maximum, so a long one ends in a few ticks while a short one costs what it did.
	 * It follows from the search's own count, so it is the same on every machine. While other searches wait behind it,
	 * a search under way may spend the maximum: a unit of a crowd given a new order otherwise stood some seconds for the
	 * searches of the units queued before it. A new search still starts only within the plain budget, so the other
	 * players' searches get their turn as before.
	 */
	private static final int TICK_ITERATIONS = 1500;
	private static final int TICK_ITERATIONS_MAX = 4000;
	/**
	 * What the searches of several players may cost together in a step, however many the players are: a step of a battle
	 * then costs no more than one of two players. Each player's turn is an equal part of it, but no less than the least
	 * share. With much less than this the units of two computer players wait twice as long for their ways.
	 */
	private static final int STEP_ITERATIONS = 4200;
	/** How near a standing unit may keep a search from the point it is sent to. */
	private static final float UNITS_AROUND_AIM = 256;
	/** What it costs to begin and answer a search, in iterations: many short ones cost more than their points. */
	private static final int SEARCH_COST = 150;
	private static final int LEAST_SHARE = 100;
	/** Ticks a computer player's search may keep waiting for the shared graph while human orders go before it. */
	private static final int HUMAN_PRIORITY_MAX_WAIT = 200;
	/** Ticks after which a computer player whose searches wait gets a turn among those of the humans. */
	private static final int COMPUTER_TURN_WAIT = 40;
	private static final double DETOUR_MIN_DISTANCE = 1024;
	/** How far from a goal that units have taken the way through them is looked for, in points. */
	private static final int RING_REACH = 16;
	private static final int RING_SIZE = (2 * RING_REACH) + 1;
	private static final int RING_POINTS_PER_ITERATION = 4;
	/**
	 * Whether a search can still meet terrain a script changed, which every blocked step it looks at tells it: then
	 * none is left out.
	 */
	@SavedTransient
	private boolean meetsScriptedTerrain;
	/** The open gates the job being worked on may take, null for none. */
	@SavedTransient
	private WayGateEdges wayGates;
	/** The same ones when only they lead to the goal of the job, else null. */
	@SavedTransient
	private WayGateEdges gatesToGoal;
	/** Set by tests that compare searches with the ones of a build that has no chain of clusters. */
	@SavedTransient
	boolean regionCorridorsOff;
	/**
	 * The region graph whose chain of clusters the search under way keeps to, and the search and pathing version that
	 * was decided for. A saved search decides again, to the same answer.
	 */
	@SavedTransient
	private RegionGraph regionCorridor;
	/**
	 * With a chain of clusters: the gates it leads through, and how far on, with the straight way left counted in, a
	 * search over the whole map would have reached the goal on foot before it comes to a gate.
	 */
	@SavedTransient
	private boolean[] chainedGates;
	@SavedTransient
	private double gatesEnd;
	@SavedTransient
	private int regionCorridorJob;
	@SavedTransient
	private int regionCorridorVersion;
	@SavedTransient
	private int[] corridorGoalX;
	@SavedTransient
	private int[] corridorGoalY;
	@SavedTransient
	private int[] corridorStartX;
	@SavedTransient
	private int[] corridorStartY;
	/** What the terrain test of the job being worked on reads: set by prepareTerrain. */
	@SavedTransient
	private int[] terrainColumns;
	@SavedTransient
	private int[] terrainRows;
	@SavedTransient
	private boolean[] terrainPathable;
	/**
	 * The parts of the map for the size and movement of the job, which keep the answer for each point; null when the
	 * cache has none. Only held during an update, so that the cache can still give them up.
	 */
	@SavedTransient
	private Reachability terrainKnown;
	@SavedTransient
	private FootprintUnits footprintUnits;
	/** The points of the way a search found, from its end to its start, while the path is made of them. */
	@SavedTransient
	private int[] chain;
	/** The columns and rows of the points looked at for a free one near a goal. */
	@SavedTransient
	private int[] ringColumns;
	@SavedTransient
	private int[] ringRows;
	/** The search from a goal that units have taken: what each point costs, whether it is done with or waits, and the next ones. */
	@SavedTransient
	private double[] ringFound;
	@SavedTransient
	private boolean[] ringDone;
	@SavedTransient
	private boolean[] ringWaiting;
	@SavedTransient
	private int[] ringStack;
	private int totalIterations = 0;
	/** The tick the player's last search ended in. */
	@SavedDefault("0")
	private int lastAnswerTick;
	private long jobNanos;
	private final int pathingGridCellCount;

	@Override
	public void initAddedFields(final Set<String> fieldNames) {
		if (fieldNames.contains("crossings")) {
			this.crossings = new float[CROSSINGS];
		}
	}

	public CPathfindingProcessor(final PathingGrid pathingGrid, final CWorldCollision worldCollision,
			final SharedGraph graph) {
		this.pathingGrid = pathingGrid;
		this.worldCollision = worldCollision;
		this.graph = graph;
		this.pathingGridCellCount = pathingGrid.getWidth() * pathingGrid.getHeight();
	}

	/**
	 * One search state for all players' processors: a state per player filled during long cross-map searches ran the
	 * device out of memory. A search may pause between ticks with its state in the arrays, so only one processor at a
	 * time holds a started search; the others wait, and the first one that waited goes next.
	 */
	public static final class SharedGraph {
		/** Searches are counted up from one. */
		private static final int NO_JOB = 0;
		private SearchGrid cells;
		private SearchGrid corners;
		@SavedTransient
		private SearchGrid unsavedCells;
		@SavedTransient
		private SearchGrid unsavedCorners;
		private int lastJobId = 0;
		/** Counts the combinations of search and tick the pathable tests were made in; a test holds for one of them. */
		private int pathableEpoch;
		private int epochJobId;
		private int epochTick;
		private CPathfindingProcessor owner;
		private CPathfindingProcessor reservedFor;
		/** The player whose searches go first in the next tick: the first one the last tick had nothing left for. */
		@SavedDefault("0")
		private int firstPlayer;

		public int getFirstPlayer() {
			return this.firstPlayer;
		}
		/**
		 * The cache's entries, held softly: an entry is some 7 MB on a big map, and one the collector takes when the
		 * heap runs short is only found again by the next question that wants it, with the same answers.
		 */
		@SavedTransient
		private SoftReference<Reachability>[] reachability;
		/**
		 * The region graphs of the ground sizes searched on, held outright: what a search is charged and how far it
		 * looks depend on them, so they must be there whatever the heap is (some five bytes for each point once all is made).
		 */
		@SavedTransient
		private RegionGraph[] regionGraphs;
		/**
		 * The heap the sizing of the cache and of the prewarm looks at. Everything it decides is between ways of
		 * finding the same answers, so no path or reachability answer may depend on it (a LAN game or a replay runs on
		 * devices with other heaps); a test makes it tight or roomy to check that.
		 */
		@SavedTransient
		private Heap heap;
		/** The points a fill still has to visit; a ring, since a fill's frontier is small beside the map. */
		@SavedTransient
		private IntRing fillQueue;
		@SavedTransient
		private boolean searchWarmed;
		/** Set while a map's first steps are still to come: the parts are then found after them, see prewarmParts. */
		@SavedTransient
		private boolean partsDeferred;

		/**
		 * The arrays of a search are made when one needs them: most maps are searched with one of the two kinds of
		 * point only, and a game that is not searching has no use for them.
		 */
		private SearchGrid searchGrid(final PathingGrid pathingGrid, final boolean corner) {
			SearchGrid grid = corner ? this.corners : this.cells;
			if (grid == null) {
				final SearchGrid other = corner ? this.cells : this.corners;
				if (other != null) {
					// one from a save has to unpack its arrays before they are shared
					other.ensureRegularity(pathingGrid);
				}
				grid = new SearchGrid(pathingGrid, corner, other);
				if (corner) {
					this.corners = grid;
				}
				else {
					this.cells = grid;
				}
			}
			// also a new one: the other it shares arrays with may just have been loaded, without its places
			grid.ensureRegularity(pathingGrid);
			return grid;
		}

		private void trimSearchPages() {
			if (this.owner == null) {
				final SearchGrid grid = this.cells != null ? this.cells : this.corners;
				if (grid != null) {
					grid.trimPages();
				}
			}
		}

		private int pathableEpoch(final int jobId, final int tick) {
			if ((jobId != this.epochJobId) || (tick != this.epochTick)) {
				this.epochJobId = jobId;
				this.epochTick = tick;
				this.pathableEpoch++;
			}
			return this.pathableEpoch << 1;
		}

		/**
		 * Sets the search arrays aside until {@link #endSave}, so that a saved game does not hold them. A search that was
		 * never finished keeps the points it has touched: its open set is in them.
		 */
		public void beginSave() {
			this.unsavedCells = this.cells;
			this.unsavedCorners = this.corners;
			final PathfindingJob running = this.owner == null ? null : this.owner.moveQueue.peek();
			final SearchGrid used = running == null ? null : running.searchGrid;
			if (this.cells != used) {
				this.cells = null;
			}
			if (this.corners != used) {
				this.corners = null;
			}
			for (final SearchGrid grid : new SearchGrid[] { this.unsavedCells, this.unsavedCorners }) {
				if (grid != null) {
					grid.beginSave(grid == used ? this.owner.pathfindJobId : SharedGraph.NO_JOB);
				}
			}
		}

		public void endSave() {
			this.cells = this.unsavedCells;
			this.corners = this.unsavedCorners;
			this.unsavedCells = null;
			this.unsavedCorners = null;
			if (this.cells != null) {
				this.cells.endSave();
			}
			if (this.corners != null) {
				this.corners.endSave();
			}
		}

		/**
		 * Whether a unit standing at a point can walk to within a reach of another point, ignoring other units: some open
		 * grid point within that reach lies in the same part of the map as the grid points under the unit.
		 */
		public boolean canReach(final PathingGrid pathingGrid, final MovementType movementType,
				final float collisionSize, final float fromX, final float fromY, final float toX, final float toY,
				final float reach) {
			if (!PathingProfile.ENABLED) {
				return canReachBetween(pathingGrid, movementType, collisionSize, fromX, fromY, toX, toY, reach);
			}
			PathingProfile.enterExternal(PathingProfile.Part.CAN_REACH);
			PathingProfile.count(PathingProfile.Count.CAN_REACH_CALLS);
			try {
				return canReachBetween(pathingGrid, movementType, collisionSize, fromX, fromY, toX, toY, reach);
			}
			finally {
				PathingProfile.exitExternal();
			}
		}

		private boolean canReachBetween(final PathingGrid pathingGrid, final MovementType movementType,
				final float collisionSize, final float fromX, final float fromY, final float toX, final float toY,
				final float reach) {
			final Reachability parts = reachability(pathingGrid, movementType, collisionSize, false);
			final int startX = pathingGrid.getCellX(fromX);
			final int startY = pathingGrid.getCellY(fromY);
			if (parts == null) {
				return canReachWithoutCache(pathingGrid, movementType, collisionSize, startX, startY,
						pathingGrid.getCellX(toX - reach), pathingGrid.getCellX(toX + reach),
						pathingGrid.getCellY(toY - reach), pathingGrid.getCellY(toY + reach));
			}
			final int[] startParts = new int[9];
			int startPartCount = 0;
			for (int x = startX - 1; x <= (startX + 1); x++) {
				for (int y = startY - 1; y <= (startY + 1); y++) {
					final int part = parts.part(this, pathingGrid, x, y);
					if (part != 0) {
						startParts[startPartCount++] = part;
					}
				}
			}
			if (startPartCount == 0) {
				return true;
			}
			final int minX = pathingGrid.getCellX(toX - reach);
			final int maxX = pathingGrid.getCellX(toX + reach);
			final int minY = pathingGrid.getCellY(toY - reach);
			final int maxY = pathingGrid.getCellY(toY + reach);
			boolean anyOpen = false;
			for (int x = minX; x <= maxX; x++) {
				for (int y = minY; y <= maxY; y++) {
					final int part = parts.part(this, pathingGrid, x, y);
					if (contains(startParts, startPartCount, part)) {
						return true;
					}
					anyOpen |= part != 0;
				}
			}
			// a target walled in by trees or buildings has no open point to judge by
			return !anyOpen;
		}

		/**
		 * canReach for a heap with no room for the parts of the whole map: the points the start can walk to are found
		 * without being kept, and the answer is the same as the parts give.
		 */
		private boolean canReachWithoutCache(final PathingGrid pathingGrid, final MovementType movementType,
				final float collisionSize, final int startX, final int startY, final int minX, final int maxX,
				final int minY, final int maxY) {
			final LocalParts local = new LocalParts(pathingGrid, Reachability.ground(movementType), collisionSize, false);
			final IntRing queue = fillQueue();
			int startPartCount = 0;
			for (int x = startX - 1; x <= (startX + 1); x++) {
				for (int y = startY - 1; y <= (startY + 1); y++) {
					if (!local.open(pathingGrid, x, y)) {
						continue;
					}
					startPartCount++;
					if (!local.visited(x, y) && local.flood(pathingGrid, queue, x, y, minX, maxX, minY, maxY)) {
						return true;
					}
				}
			}
			if (startPartCount == 0) {
				return true;
			}
			boolean anyOpen = false;
			for (int x = minX; x <= maxX; x++) {
				for (int y = minY; y <= maxY; y++) {
					if (local.visited(x, y)) {
						return true;
					}
					anyOpen |= local.open(pathingGrid, x, y);
				}
			}
			return !anyOpen;
		}

		IntRing fillQueue() {
			if (this.fillQueue == null) {
				this.fillQueue = new IntRing();
			}
			this.fillQueue.clear();
			return this.fillQueue;
		}

		/**
		 * Makes what the first search of a unit size would otherwise make in its first step: the search arrays and the
		 * parts of the map the unit can walk between, all found. Parts are only told apart by number, so finding them
		 * all ahead gives the searches the same answers.
		 */
		public void prewarm(final PathingGrid pathingGrid, final CWorldCollision worldCollision,
				final MovementType movementType, final float collisionSize) {
			if ((movementType == MovementType.FLY) || (movementType == MovementType.DISABLED)) {
				return;
			}
			final boolean corner = isCollisionSizeBetterSuitedForCorners(collisionSize);
			if (!this.searchWarmed && (this.owner == null) && searchArraysFit(pathingGrid)) {
				this.searchWarmed = true;
				final SearchGrid grid = searchGrid(pathingGrid, corner);
				new CPathfindingProcessor(pathingGrid, worldCollision, this).warmSearch(grid, movementType,
						collisionSize, corner);
			}
			if (!this.partsDeferred) {
				prewarmParts(pathingGrid, movementType, collisionSize);
			}
		}

		/** Maps with more points than this make arrays big enough to ask the heap before the game needs them. */
		private static final int HEAP_CHECK_POINTS = 400_000;
		private static final int SEARCH_BYTES_PER_POINT = 32;
		/** Two for the part number; the changes list and the rows are small beside them. */
		private static final int REACH_BYTES_PER_POINT = 2;
		/** A byte for the region of each point; the regions and their links are the rest, in arrays that double. */
		private static final int REGION_BYTES_PER_POINT = 6;
		/** The regions are held as long as the game, so with them made this share of the heap's limit must be free. */
		private static final int REGION_FREE_SHARE = 3;
		/** The entries together may take this share of the heap's limit. */
		private static final int REACH_CACHE_SHARE = 8;
		/** The cache leaves this share of the heap's limit free for the rest of the game. */
		private static final int REACH_RESERVE_SHARE = 16;

		/**
		 * Whether the heap has room for what a prewarm makes ahead of need, with an eighth of it left over. What a
		 * prewarm skips is made by the first search that wants it, when the loading's own memory is gone, so the paths
		 * found are the same; only that search takes longer. Small maps always have the room.
		 */
		private boolean heapFits(final long points, final long bytesPerPoint) {
			if (points < HEAP_CHECK_POINTS) {
				return true;
			}
			final Heap heap = heap();
			final long max = heap.max();
			final long free = max - heap.used();
			return free > ((points * bytesPerPoint) + (max / 8));
		}

		private boolean regionsFit(final long points) {
			final Heap heap = heap();
			final long max = heap.max();
			return ((max - heap.used()) - (points * REGION_BYTES_PER_POINT)) > (max / REGION_FREE_SHARE);
		}

		/** The heap's limit and what is in use of it. */
		interface Heap {
			Heap RUNTIME = new Heap() {
				@Override
				public long max() {
					return Runtime.getRuntime().maxMemory();
				}

				@Override
				public long used() {
					final Runtime runtime = Runtime.getRuntime();
					return runtime.totalMemory() - runtime.freeMemory();
				}
			};

			long max();

			long used();
		}

		/** Null after a load, as the other transient fields are. */
		private Heap heap() {
			return (this.heap != null) ? this.heap : Heap.RUNTIME;
		}

		void useHeap(final Heap heap) {
			this.heap = heap;
		}

		private boolean searchArraysFit(final PathingGrid pathingGrid) {
			if ((this.cells != null) || (this.corners != null)) {
				return true;
			}
			final long points = (long) (pathingGrid.getWidth() + 1) * (pathingGrid.getHeight() + 1);
			// a map of more points makes pages of the arrays as a search reaches them
			return (points > SearchGrid.FLAT_POINTS) || heapFits(points, SEARCH_BYTES_PER_POINT);
		}

		/**
		 * Leaves finding the parts of the map to {@link #prewarmParts}, called once the map's script has made its
		 * first changes to the pathing: a map that places thousands of trees or buildings in its first step has the
		 * parts found before it changed again, and the first search of each size found them all again.
		 */
		public void deferParts() {
			this.partsDeferred = true;
		}

		/** Finds the parts of the map for a unit size (the same as prewarm does when they are not deferred). */
		public void prewarmParts(final PathingGrid pathingGrid, final MovementType movementType,
				final float collisionSize) {
			if ((movementType == MovementType.FLY) || (movementType == MovementType.DISABLED)) {
				return;
			}
			final boolean corner = isCollisionSizeBetterSuitedForCorners(collisionSize);
			final long points = (long) (pathingGrid.getWidth() + 1) * (pathingGrid.getHeight() + 1);
			if (!heapFits(points, REACH_BYTES_PER_POINT)) {
				return;
			}
			findAllParts(pathingGrid, reachability(pathingGrid, movementType, collisionSize, corner));
			if (corner && (reachabilities() < (REACHABILITY_CACHE - 2)) && heapFits(points, REACH_BYTES_PER_POINT)) {
				// canReach asks about the cell points of every size; room is left for what the first orders ask
				findAllParts(pathingGrid, reachability(pathingGrid, movementType, collisionSize, false));
			}
			if (regionsFit(points)) {
				final RegionGraph regions = regionGraph(pathingGrid, movementType, collisionSize, corner);
				if (!regions.isUntouched() || !keepsGround(points, REGION_BYTES_PER_POINT)) {
					regions.makeAll(pathingGrid);
					return;
				}
				final byte[] ground = groundOf(pathingGrid, regions);
				final String name = "regions " + regions.kind();
				final RegionGraph.Made known = KeptBetweenGames.find(name, ground, RegionGraph.Made.class);
				if (known != null) {
					regions.take(known);
				}
				else {
					regions.makeAll(pathingGrid);
					KeptBetweenGames.keep(name, ground, regions.made());
				}
			}
		}

		/**
		 * Whether what is made ahead of the first searches is kept for the next game on the same ground. On a big map
		 * that is only done with half the heap still free: the other games of a phone need it more.
		 */
		private boolean keepsGround(final long points, final long bytesPerPoint) {
			if (points < HEAP_CHECK_POINTS) {
				return true;
			}
			final Heap heap = heap();
			final long max = heap.max();
			return ((max - heap.used()) - (points * bytesPerPoint)) > (max / 2);
		}

		/** All that the parts and regions of the points come from. */
		private static byte[] groundOf(final PathingGrid pathingGrid, final PointGrid points) {
			return KeptBetweenGames.digest(pathingGrid.getMovementCells(points.movementType),
					bytes(points.firstColumns), bytes(points.firstRows),
					bytes(pathingGrid.getWidth(), pathingGrid.getHeight()));
		}

		private static byte[] bytes(final int... values) {
			final ByteBuffer bytes = ByteBuffer.allocate(values.length * 4);
			bytes.asIntBuffer().put(values);
			return bytes.array();
		}

		int reachabilities() {
			int count = 0;
			for (int i = 0; i < REACHABILITY_CACHE; i++) {
				if (entry(i) != null) {
					count++;
				}
			}
			return count;
		}

		private void findAllParts(final PathingGrid pathingGrid, final Reachability parts) {
			if (parts == null) {
				return;
			}
			if (!parts.isUntouched()
					|| !keepsGround((long) parts.width * parts.height, REACH_BYTES_PER_POINT)) {
				findEach(pathingGrid, parts);
				return;
			}
			final byte[] ground = groundOf(pathingGrid, parts);
			final String name = "parts " + parts.kind();
			final Reachability.Found known = KeptBetweenGames.find(name, ground, Reachability.Found.class);
			if (known != null) {
				parts.take(known);
			}
			else {
				findEach(pathingGrid, parts);
				KeptBetweenGames.keep(name, ground, new Reachability.Found(parts));
			}
		}

		private void findEach(final PathingGrid pathingGrid, final Reachability parts) {
			for (int y = 0; y < parts.height; y++) {
				for (int x = 0; x < parts.width; x++) {
					parts.part(this, pathingGrid, x, y);
				}
			}
		}

		private Reachability reachability(final PathingGrid pathingGrid, final MovementType movementType,
				final float collisionSize, final boolean corners) {
			final MovementType ground = Reachability.ground(movementType);
			final int footprintCells = PathingGrid.getFootprintCells(collisionSize);
			for (int i = 0; i < REACHABILITY_CACHE; i++) {
				final Reachability entry = entry(i);
				if ((entry != null) && (entry.movementType == ground) && (entry.footprintCells == footprintCells)
						&& (entry.corners == corners)) {
					entry.lastUse = this.lastJobId;
					if (PathingProfile.ENABLED) {
						PathingProfile.enter(PathingProfile.Part.GRAPH_UPDATE);
					}
					entry.validate(this, pathingGrid);
					if (PathingProfile.ENABLED) {
						PathingProfile.exit();
					}
					return entry;
				}
			}
			final long points = (long) (pathingGrid.getWidth() + 1) * (pathingGrid.getHeight() + 1);
			final long entryBytes = points * REACH_BYTES_PER_POINT;
			// A big map's entry is some 7 MB, and a game that asks for many sizes would fill a phone's heap with
			// them: the ones used longest ago make room, to be found again if they are asked for. What the cache may
			// hold depends on the heap, so a question the cache has no room for is answered without it (callers get
			// null); the answers are the same, only found again by the next question.
			final Heap heap = heap();
			final long max = heap.max();
			while (true) {
				long room = max / REACH_CACHE_SHARE;
				if (points >= HEAP_CHECK_POINTS) {
					final long free = max - heap.used();
					room = Math.min(room, (free + reachabilityBytes()) - (max / REACH_RESERVE_SHARE));
				}
				if ((reachabilityBytes() + entryBytes) <= room) {
					break;
				}
				if (!evictOldest()) {
					return null;
				}
			}
			final int slot = freeSlot();
			if (PathingProfile.ENABLED) {
				PathingProfile.enter(PathingProfile.Part.GRAPH_UPDATE);
				PathingProfile.count(PathingProfile.Count.GRAPH_BUILDS);
			}
			final Reachability entry = new Reachability(pathingGrid, ground, collisionSize, corners);
			if (PathingProfile.ENABLED) {
				PathingProfile.exit();
			}
			entry.lastUse = this.lastJobId;
			entries()[slot] = new SoftReference<>(entry);
			return entry;
		}

		/** The entry of a footprint and movement when the cache holds it, brought up to date, else null. */
		private Reachability knownReachability(final PathingGrid pathingGrid, final MovementType movementType,
				final int footprintCells, final boolean corners) {
			final MovementType ground = Reachability.ground(movementType);
			for (int i = 0; i < REACHABILITY_CACHE; i++) {
				final Reachability entry = entry(i);
				if ((entry != null) && (entry.movementType == ground) && (entry.footprintCells == footprintCells)
						&& (entry.corners == corners)) {
					entry.validate(this, pathingGrid);
					return entry;
				}
			}
			return null;
		}

		/** The same, for a question about the ground alone: the parts for either kind of point tell of it. */
		private Reachability knownReachability(final PathingGrid pathingGrid, final MovementType movementType,
				final int footprintCells) {
			final Reachability cells = knownReachability(pathingGrid, movementType, footprintCells, false);
			return (cells != null) ? cells : knownReachability(pathingGrid, movementType, footprintCells, true);
		}

		/** The region graph of a ground size, brought up to date with the pathing; the one used longest ago makes room. */
		RegionGraph regionGraph(final PathingGrid pathingGrid, final MovementType movementType,
				final float collisionSize, final boolean corners) {
			if (this.regionGraphs == null) {
				this.regionGraphs = new RegionGraph[REGION_GRAPH_CACHE];
			}
			final MovementType ground = Reachability.ground(movementType);
			final int footprintCells = PathingGrid.getFootprintCells(collisionSize);
			int free = -1;
			int oldest = 0;
			for (int i = 0; i < REGION_GRAPH_CACHE; i++) {
				final RegionGraph entry = this.regionGraphs[i];
				if (entry == null) {
					if (free < 0) {
						free = i;
					}
					continue;
				}
				if ((entry.movementType == ground) && (entry.footprintCells == footprintCells)
						&& (entry.corners == corners)) {
					entry.lastUse = this.lastJobId;
					entry.validate(pathingGrid);
					return entry;
				}
				if ((this.regionGraphs[oldest] == null) || (entry.lastUse < this.regionGraphs[oldest].lastUse)) {
					oldest = i;
				}
			}
			final RegionGraph made = new RegionGraph(pathingGrid, ground, collisionSize, corners);
			made.lastUse = this.lastJobId;
			this.regionGraphs[(free >= 0) ? free : oldest] = made;
			return made;
		}

		private long reachabilityBytes() {
			long bytes = 0;
			for (int i = 0; i < REACHABILITY_CACHE; i++) {
				final Reachability entry = entry(i);
				if (entry != null) {
					bytes += entry.bytes();
				}
			}
			return bytes;
		}

		/** Lets go of the entry used longest ago; false when there is none. */
		private boolean evictOldest() {
			int oldest = -1;
			int oldestUse = 0;
			for (int i = 0; i < REACHABILITY_CACHE; i++) {
				final Reachability entry = entry(i);
				if ((entry != null) && ((oldest == -1) || (entry.lastUse < oldestUse))) {
					oldest = i;
					oldestUse = entry.lastUse;
				}
			}
			if (oldest == -1) {
				return false;
			}
			entries()[oldest] = null;
			return true;
		}

		/** The slot to put a new entry in: the first empty one, else the one used longest ago. */
		private int freeSlot() {
			for (int i = 0; i < REACHABILITY_CACHE; i++) {
				if (entry(i) == null) {
					return i;
				}
			}
			// every slot is taken: the one used longest ago goes, or one the collector has emptied meanwhile
			int oldest = 0;
			int oldestUse = Integer.MAX_VALUE;
			for (int i = 0; i < REACHABILITY_CACHE; i++) {
				final Reachability entry = entry(i);
				if (entry == null) {
					return i;
				}
				if (entry.lastUse < oldestUse) {
					oldest = i;
					oldestUse = entry.lastUse;
				}
			}
			return oldest;
		}

		@SuppressWarnings("unchecked")
		private SoftReference<Reachability>[] entries() {
			if (this.reachability == null) {
				this.reachability = new SoftReference[REACHABILITY_CACHE];
			}
			return this.reachability;
		}

		private Reachability entry(final int slot) {
			final SoftReference<Reachability> held = entries()[slot];
			return held == null ? null : held.get();
		}
	}

	// A melee game asks for four walking sizes, each on cell points (reachability checks) and, for the sizes that
	// path on corners, on corner points too, plus the naval and amphibious sizes; with fewer entries they pushed each
	// other out and every search rebuilt one over the whole map. Entries are only allocated when asked for.
	private static final int REACHABILITY_CACHE = 8;
	private static final int REGION_GRAPH_CACHE = 6;

	/** The grid points of a search graph for one kind of unit: their number, where they are, and whether a unit fits. */
	abstract static class PointGrid {
		final MovementType movementType;
		final float collisionSize;
		final boolean corners;
		final int width;
		final int height;
		/**
		 * The first footprint column and row (PathingGrid.getFootprintCellX) of the grid points of each column and
		 * row, worked out once.
		 */
		final int footprintCells;
		final int[] firstColumns;
		final int[] firstRows;

		PointGrid(final PathingGrid grid, final MovementType movementType, final float collisionSize,
				final boolean corners) {
			this.movementType = movementType;
			this.collisionSize = collisionSize;
			this.corners = corners;
			this.width = grid.getWidth() + (corners ? 1 : 0);
			this.height = grid.getHeight() + (corners ? 1 : 0);
			this.footprintCells = PathingGrid.getFootprintCells(collisionSize);
			this.firstColumns = new int[this.width];
			for (int x = 0; x < this.width; x++) {
				this.firstColumns[x] = grid.getFootprintCellX(worldX(grid, x), this.footprintCells);
			}
			this.firstRows = new int[this.height];
			for (int y = 0; y < this.height; y++) {
				this.firstRows[y] = grid.getFootprintCellY(worldY(grid, y), this.footprintCells);
			}
		}

		/** What the points are for, apart from the ground. */
		final String kind() {
			return this.movementType + " " + this.footprintCells + (this.corners ? " corners" : " cells");
		}

		/** PathingGrid.isPathable at a grid point, by the footprint cells worked out up front. */
		final boolean samplesPathable(final PathingGrid grid, final int x, final int y) {
			return grid.isFootprintPathable(this.firstColumns[x], this.firstRows[y], this.footprintCells,
					this.movementType);
		}

		final float worldX(final PathingGrid grid, final int x) {
			return this.corners ? grid.getWorldXFromCorner(x) : grid.getWorldX(x);
		}

		final float worldY(final PathingGrid grid, final int y) {
			return this.corners ? grid.getWorldYFromCorner(y) : grid.getWorldY(y);
		}
	}

	/** A queue of grid points that grows with a fill's frontier, not with the map. */
	static final class IntRing {
		private int[] items = new int[1 << 12];
		private int head;
		private int size;

		void clear() {
			this.head = 0;
			this.size = 0;
		}

		boolean isEmpty() {
			return this.size == 0;
		}

		void add(final int value) {
			if (this.size == this.items.length) {
				final int[] grown = new int[this.items.length * 2];
				final int tailPart = this.items.length - this.head;
				System.arraycopy(this.items, this.head, grown, 0, tailPart);
				System.arraycopy(this.items, 0, grown, tailPart, this.head);
				this.items = grown;
				this.head = 0;
			}
			this.items[(this.head + this.size) & (this.items.length - 1)] = value;
			this.size++;
		}

		int poll() {
			final int value = this.items[this.head];
			this.head = (this.head + 1) & (this.items.length - 1);
			this.size--;
			return value;
		}
	}

	/**
	 * The parts of the map as far as one question needs them, kept as a bit for each point instead of a part number:
	 * the points a fill from the start reaches. It answers as {@link Reachability} does, for a heap with no room for
	 * that.
	 */
	static final class LocalParts extends PointGrid {
		private final long[] tested;
		private final long[] open;
		private final long[] visited;

		LocalParts(final PathingGrid grid, final MovementType movementType, final float collisionSize,
				final boolean corners) {
			super(grid, movementType, collisionSize, corners);
			final int words = (int) ((((long) this.width * this.height) + 63) >>> 6);
			this.tested = new long[words];
			this.open = new long[words];
			this.visited = new long[words];
		}

		boolean open(final PathingGrid grid, final int x, final int y) {
			if ((x < 0) || (y < 0) || (x >= this.width) || (y >= this.height)) {
				return false;
			}
			final int index = (y * this.width) + x;
			final int word = index >>> 6;
			final long bit = 1L << (index & 63);
			if ((this.tested[word] & bit) == 0) {
				this.tested[word] |= bit;
				if (samplesPathable(grid, x, y)) {
					this.open[word] |= bit;
					return true;
				}
				return false;
			}
			return (this.open[word] & bit) != 0;
		}

		boolean visited(final int x, final int y) {
			if ((x < 0) || (y < 0) || (x >= this.width) || (y >= this.height)) {
				return false;
			}
			final int index = (y * this.width) + x;
			return (this.visited[index >>> 6] & (1L << (index & 63))) != 0;
		}

		/** Starts another question over the same ground. */
		void forgetVisited() {
			Arrays.fill(this.visited, 0);
		}

		private void visit(final int index) {
			this.visited[index >>> 6] |= 1L << (index & 63);
		}

		/**
		 * Visits the part of the map an open point is in, as Reachability.part does; stops and returns true as soon as
		 * a point inside the given range of points is visited.
		 */
		boolean flood(final PathingGrid grid, final IntRing queue, final int startX, final int startY, final int minX,
				final int maxX, final int minY, final int maxY) {
			queue.clear();
			visit((startY * this.width) + startX);
			if ((startX >= minX) && (startX <= maxX) && (startY >= minY) && (startY <= maxY)) {
				return true;
			}
			queue.add((startY * this.width) + startX);
			while (!queue.isEmpty()) {
				final int index = queue.poll();
				final int cx = index % this.width;
				final int cy = index / this.width;
				for (final Direction direction : Direction.VALUES) {
					final int nx = cx + direction.xOffset;
					final int ny = cy + direction.yOffset;
					if (!open(grid, nx, ny) || visited(nx, ny) || !open(grid, cx, ny) || !open(grid, nx, cy)) {
						continue;
					}
					visit((ny * this.width) + nx);
					if ((nx >= minX) && (nx <= maxX) && (ny >= minY) && (ny <= maxY)) {
						return true;
					}
					queue.add((ny * this.width) + nx);
				}
			}
			return false;
		}
	}

	/** The ground met so far by the question a search asks before it starts; other units are left aside. */
	private final class ReachedGround {
		private final Reachability reach;
		/** Without room for the parts of the whole map, the points reached are found for the one job: a bit each. */
		private final LocalParts local;
		private final PointGrid points;
		private final int[] parts;
		private int partCount;

		ReachedGround(final PathfindingJob job, final int gates) {
			final boolean corners = job.searchGrid == CPathfindingProcessor.this.graph.corners;
			this.reach = CPathfindingProcessor.this.graph.reachability(CPathfindingProcessor.this.pathingGrid,
					job.movementType, job.collisionSize, corners);
			this.local = (this.reach != null) ? null
					: new LocalParts(CPathfindingProcessor.this.pathingGrid, Reachability.ground(job.movementType),
							job.collisionSize, corners);
			this.points = (this.reach != null) ? this.reach : this.local;
			this.parts = new int[9 + gates];
		}

		void forget() {
			this.partCount = 0;
			if (this.local != null) {
				this.local.forgetVisited();
			}
		}

		boolean isOpen(final int x, final int y) {
			return (this.reach != null)
					? (this.reach.part(CPathfindingProcessor.this.graph, CPathfindingProcessor.this.pathingGrid, x, y) != 0)
					: this.local.open(CPathfindingProcessor.this.pathingGrid, x, y);
		}

		/** Adds all the ground an open point is part of; true, with only some of it added, once that meets the area. */
		boolean add(final int x, final int y, final int minX, final int minY, final int maxX, final int maxY) {
			if (contains(x, y)) {
				return false;
			}
			if (this.reach != null) {
				this.parts[this.partCount++] = this.reach.label(x, y);
				return contains(minX, minY, maxX, maxY);
			}
			return this.local.flood(CPathfindingProcessor.this.pathingGrid,
					CPathfindingProcessor.this.graph.fillQueue(), x, y, minX, maxX, minY, maxY);
		}

		boolean contains(final int x, final int y) {
			return (this.reach != null)
					? CPathfindingProcessor.contains(this.parts, this.partCount, this.reach.label(x, y))
					: this.local.visited(x, y);
		}

		boolean contains(final int minX, final int minY, final int maxX, final int maxY) {
			for (int x = minX; x <= maxX; x++) {
				for (int y = minY; y <= maxY; y++) {
					if (contains(x, y)) {
						return true;
					}
				}
			}
			return false;
		}
	}

	/**
	 * Which grid points of a search graph a unit can walk between, ignoring other units: the parts of the map apart
	 * from each other, found once and kept until buildings or destructables change the pathing. A search for a point in
	 * another part than the unit's walked every point the unit could reach before it gave up, and a few such searches
	 * at once held up the paths of all other units for many seconds.
	 */
	static final class Reachability extends PointGrid {
		private static final int UNKNOWN = 0;
		private static final int BLOCKED = 1;
		/** An open point whose part is not found yet; one of a part has its number and this. */
		private static final int OPEN = 2;
		/**
		 * One of the three above or the part of each point, as 16 bits (read unsigned) until a map has more parts than
		 * fit; then {@link #part32}.
		 */
		private short[] part16;
		private int[] part32;
		private int parts;
		/** Whether {@link #testAll} has run since everything was forgotten; what changed after it is tested point by point. */
		private boolean allTested;
		private int version;
		private int lastUse;
		/** The cells changed since the version, as the grid hands them out; a longer list finds everything again. */
		private final int[] changes = new int[MAX_CHANGES * 4];

		Reachability(final PathingGrid grid, final MovementType movementType, final float collisionSize,
				final boolean corners) {
			super(grid, movementType, collisionSize, corners);
			this.part16 = new short[this.width * this.height];
			this.version = grid.getOverlayVersion();
		}

		/** All the parts of one ground, for another game on it. */
		static final class Found {
			private final short[] part16;
			private final int[] part32;
			private final int parts;
			private final boolean allTested;

			Found(final Reachability from) {
				this.part16 = from.part16 == null ? null : from.part16.clone();
				this.part32 = from.part32 == null ? null : from.part32.clone();
				this.parts = from.parts;
				this.allTested = from.allTested;
			}
		}

		/** Whether no part was found yet, so that finding all numbers them as in any other game on the ground. */
		boolean isUntouched() {
			return (this.parts == 0) && !this.allTested;
		}

		void take(final Found found) {
			this.part16 = found.part16 == null ? null : found.part16.clone();
			this.part32 = found.part32 == null ? null : found.part32.clone();
			this.parts = found.parts;
			this.allTested = found.allTested;
		}

		/**
		 * Movement types that read the same pathing flag (PathingGrid.MovementType) reach the same parts, so they
		 * share one entry: a melee game's walking units, horses and hovering units then fit in the cache together.
		 */
		private static MovementType ground(final MovementType movementType) {
			switch (movementType) {
			case FOOT_NO_COLLISION:
			case HORSE:
			case HOVER:
				return MovementType.FOOT;
			default:
				return movementType;
			}
		}

		void validate(final SharedGraph graph, final PathingGrid grid) {
			final int current = grid.getOverlayVersion();
			if (this.version == current) {
				return;
			}
			final int count = grid.collectOverlayChanges(this.version, this.changes);
			this.version = current;
			if ((count < 0) || !repair(graph, grid, count)) {
				if (PathingProfile.ENABLED) {
					PathingProfile.count(PathingProfile.Count.GRAPH_FULL);
				}
				if (this.part16 != null) {
					Arrays.fill(this.part16, (short) UNKNOWN);
				}
				else {
					Arrays.fill(this.part32, UNKNOWN);
				}
				this.parts = 0;
				this.allTested = false;
			}
			else if (PathingProfile.ENABLED) {
				PathingProfile.count(PathingProfile.Count.GRAPH_REPAIRS);
			}
		}

		private static final int MAX_CHANGES = 32;
		/** Rectangles of changed points this close (in points) are repaired as one. */
		private static final int MERGE_GAP = 3;
		/** Repairs only look this far past the changed points, and no larger a patch than this. */
		private static final int WINDOW = 6;
		private static final int MAX_PATCH_POINTS = 4096;
		/** Points of a part filled from which on the rest of the map is tested at once; a small pocket never needs it. */
		private static final int TEST_ALL_FROM = 2048;

		/**
		 * Brings the points near changed cells up to date and keeps the parts found so far where the change cannot have
		 * altered them, instead of finding every part again: a part (every point of one is labelled at once) that no
		 * changed point is next to is the same part as before. Returns false when the change is not one of the cases
		 * handled below, and everything is to be found again.
		 */
		private boolean repair(final SharedGraph graph, final PathingGrid grid, final int count) {
			// the points whose test reads a changed cell, as rectangles merged into patches
			int patches = 0;
			final int[] patch = new int[MAX_CHANGES * 4];
			for (int i = 0; i < count; i++) {
				final int minCellX = this.changes[i * 4];
				final int minCellY = this.changes[(i * 4) + 1];
				final int maxCellX = this.changes[(i * 4) + 2];
				final int maxCellY = this.changes[(i * 4) + 3];
				final int firstX = firstPoint(this.firstColumns, minCellX, maxCellX);
				final int firstY = firstPoint(this.firstRows, minCellY, maxCellY);
				if ((firstX < 0) || (firstY < 0)) {
					continue;
				}
				patch[patches * 4] = firstX;
				patch[(patches * 4) + 1] = firstY;
				patch[(patches * 4) + 2] = lastPoint(this.firstColumns, minCellX, maxCellX);
				patch[(patches * 4) + 3] = lastPoint(this.firstRows, minCellY, maxCellY);
				patches++;
			}
			boolean merged = true;
			while (merged && (patches > 1)) {
				merged = false;
				for (int a = 0; (a < patches) && !merged; a++) {
					for (int b = a + 1; (b < patches) && !merged; b++) {
						if ((patch[a * 4] <= (patch[(b * 4) + 2] + MERGE_GAP))
								&& (patch[b * 4] <= (patch[(a * 4) + 2] + MERGE_GAP))
								&& (patch[(a * 4) + 1] <= (patch[(b * 4) + 3] + MERGE_GAP))
								&& (patch[(b * 4) + 1] <= (patch[(a * 4) + 3] + MERGE_GAP))) {
							patch[a * 4] = Math.min(patch[a * 4], patch[b * 4]);
							patch[(a * 4) + 1] = Math.min(patch[(a * 4) + 1], patch[(b * 4) + 1]);
							patch[(a * 4) + 2] = Math.max(patch[(a * 4) + 2], patch[(b * 4) + 2]);
							patch[(a * 4) + 3] = Math.max(patch[(a * 4) + 3], patch[(b * 4) + 3]);
							System.arraycopy(patch, (patches - 1) * 4, patch, b * 4, 4);
							patches--;
							merged = true;
						}
					}
				}
			}
			int labelledCount = 0;
			final int[] labelled = new int[patches];
			for (int i = 0; i < patches; i++) {
				if (touchesLabelled(patch, i)) {
					labelled[labelledCount++] = i;
				}
				else {
					// no part found is next to it: its points are tested again when asked for
					for (int y = patch[(i * 4) + 1]; y <= patch[(i * 4) + 3]; y++) {
						fill((y * this.width) + patch[i * 4], (y * this.width) + patch[(i * 4) + 2] + 1, UNKNOWN);
					}
				}
			}
			if (labelledCount > 1) {
				// each patch is repaired as if it were the only change, on the state the one before it left; the
				// points of the others not tested yet count as closed until their turn
				for (int n = 0; n < labelledCount; n++) {
					final int i = labelled[n];
					for (int y = patch[(i * 4) + 1]; y <= patch[(i * 4) + 3]; y++) {
						for (int x = patch[i * 4]; x <= patch[(i * 4) + 2]; x++) {
							if (state((y * this.width) + x) == UNKNOWN) {
								setState((y * this.width) + x, BLOCKED);
							}
						}
					}
				}
			}
			for (int n = 0; n < labelledCount; n++) {
				final int i = labelled[n];
				repairPatch(graph, grid, patch[i * 4], patch[(i * 4) + 1], patch[(i * 4) + 2], patch[(i * 4) + 3]);
			}
			return true;
		}

		/** The lowest point whose footprint reaches cells minCell..maxCell, or -1; firsts rise with the point. */
		private int firstPoint(final int[] firsts, final int minCell, final int maxCell) {
			for (int i = 0; i < firsts.length; i++) {
				if (((firsts[i] + this.footprintCells) > minCell) && (firsts[i] <= maxCell)) {
					return i;
				}
			}
			return -1;
		}

		private int lastPoint(final int[] firsts, final int minCell, final int maxCell) {
			for (int i = firsts.length - 1; i >= 0; i--) {
				if (((firsts[i] + this.footprintCells) > minCell) && (firsts[i] <= maxCell)) {
					return i;
				}
			}
			return -1;
		}

		/** Whether a point of the patch or next to it has a part found. */
		private boolean touchesLabelled(final int[] patch, final int index) {
			final int minX = Math.max(patch[index * 4] - 1, 0);
			final int maxX = Math.min(patch[(index * 4) + 2] + 1, this.width - 1);
			final int minY = Math.max(patch[(index * 4) + 1] - 1, 0);
			final int maxY = Math.min(patch[(index * 4) + 3] + 1, this.height - 1);
			for (int y = minY; y <= maxY; y++) {
				for (int x = minX; x <= maxX; x++) {
					if (partAt((y * this.width) + x) != 0) {
						return true;
					}
				}
			}
			return false;
		}

		private boolean step(final PathingGrid grid, final int cx, final int cy, final int nx, final int ny) {
			return open(grid, nx, ny) && open(grid, cx, ny) && open(grid, nx, cy);
		}

		/**
		 * The one patch with parts found next to it. Points that stop being open are taken out of their part, which
		 * is still the same part when the points of it next to the patch can still walk to each other through the
		 * points around the patch; points that become open join the part they are next to when that is the only one
		 * and no unlabelled point is next to them. Else the parts next to the patch are forgotten, found again when
		 * asked for.
		 */
		private void repairPatch(final SharedGraph graph, final PathingGrid grid, final int patchMinX,
				final int patchMinY, final int patchMaxX, final int patchMaxY) {
			final int minX = Math.max(patchMinX - 1, 0);
			final int maxX = Math.min(patchMaxX + 1, this.width - 1);
			final int minY = Math.max(patchMinY - 1, 0);
			final int maxY = Math.min(patchMaxY + 1, this.height - 1);
			// the parts found next to the patch, before anything changes
			int[] touched = new int[4];
			int touchedCount = 0;
			for (int y = minY; y <= maxY; y++) {
				for (int x = minX; x <= maxX; x++) {
					final int found = partAt((y * this.width) + x);
					if ((found != 0) && !contains(touched, touchedCount, found)) {
						if (touchedCount == touched.length) {
							touched = Arrays.copyOf(touched, touchedCount * 2);
						}
						touched[touchedCount++] = found;
					}
				}
			}
			boolean anyLost = false;
			boolean anyGained = false;
			for (int y = patchMinY; y <= patchMaxY; y++) {
				for (int x = patchMinX; x <= patchMaxX; x++) {
					final int index = (y * this.width) + x;
					final int before = state(index);
					if (!samplesPathable(grid, x, y)) {
						setState(index, BLOCKED);
						anyLost |= before > OPEN;
					}
					else if (before < OPEN) {
						setState(index, OPEN);
						anyGained = true;
					}
				}
			}
			boolean kept = true;
			if (anyLost && anyGained) {
				kept = false;
			}
			else if (anyLost) {
				if (((maxX - minX) + 1) * ((maxY - minY) + 1) > MAX_PATCH_POINTS) {
					kept = false;
				}
				else {
					kept = stillConnected(grid, touched, touchedCount, minX, minY, maxX, maxY);
				}
			}
			else if (anyGained) {
				kept = growParts(graph, grid, minX, minY, maxX, maxY);
			}
			if (!kept) {
				final int points = this.width * this.height;
				for (int i = 0; i < points; i++) {
					final int found = partAt(i);
					if ((found != 0) && contains(touched, touchedCount, found)) {
						setState(i, OPEN);
					}
				}
			}
		}

		/**
		 * Whether every part that was next to the patch is still one part: its points in the area around the patch
		 * walk to each other through points of the part within a few points more around. The rest of a part reaches
		 * that area without crossing the patch, so that is all that has to hold.
		 */
		private boolean stillConnected(final PathingGrid grid, final int[] touched, final int touchedCount,
				final int minX, final int minY, final int maxX, final int maxY) {
			final int windowMinX = Math.max(minX - WINDOW, 0);
			final int windowMaxX = Math.min(maxX + WINDOW, this.width - 1);
			final int windowMinY = Math.max(minY - WINDOW, 0);
			final int windowMaxY = Math.min(maxY + WINDOW, this.height - 1);
			final int windowWidth = (windowMaxX - windowMinX) + 1;
			final int[] queue = new int[windowWidth * ((windowMaxY - windowMinY) + 1)];
			for (int t = 0; t < touchedCount; t++) {
				final int label = touched[t];
				int remaining = 0;
				int seed = -1;
				for (int y = minY; y <= maxY; y++) {
					for (int x = minX; x <= maxX; x++) {
						if (partAt((y * this.width) + x) == label) {
							remaining++;
							seed = (y * this.width) + x;
						}
					}
				}
				if (remaining == 0) {
					continue;
				}
				final boolean[] seen = new boolean[queue.length];
				int head = 0;
				int tail = 0;
				queue[tail++] = seed;
				seen[(((seed / this.width) - windowMinY) * windowWidth) + ((seed % this.width) - windowMinX)] = true;
				remaining--;
				while ((head < tail) && (remaining > 0)) {
					final int index = queue[head++];
					final int cx = index % this.width;
					final int cy = index / this.width;
					for (final Direction direction : Direction.VALUES) {
						final int nx = cx + direction.xOffset;
						final int ny = cy + direction.yOffset;
						if ((nx < windowMinX) || (nx > windowMaxX) || (ny < windowMinY) || (ny > windowMaxY)) {
							continue;
						}
						final int next = (ny * this.width) + nx;
						final int seenAt = ((ny - windowMinY) * windowWidth) + (nx - windowMinX);
						if (seen[seenAt] || (partAt(next) != label) || !step(grid, cx, cy, nx, ny)) {
							continue;
						}
						seen[seenAt] = true;
						queue[tail++] = next;
						if ((nx >= minX) && (nx <= maxX) && (ny >= minY) && (ny <= maxY)) {
							remaining--;
						}
					}
				}
				if (remaining > 0) {
					return false;
				}
			}
			return true;
		}

		/**
		 * Labels the points that became open, and whatever open points not yet in a part they lead to, with the part
		 * they step from. A part found whole stays whole this way: a point it now steps to that has no part is in no
		 * part found, so all of the points it leads to are too. Returns false when a step now joins two parts found.
		 */
		private boolean growParts(final SharedGraph graph, final PathingGrid grid, final int minX, final int minY,
				final int maxX, final int maxY) {
			final IntRing queue = graph.fillQueue();
			for (int y = minY; y <= maxY; y++) {
				for (int x = minX; x <= maxX; x++) {
					final int index = (y * this.width) + x;
					if (partAt(index) != 0) {
						queue.add(index);
					}
				}
			}
			while (!queue.isEmpty()) {
				final int index = queue.poll();
				final int label = partAt(index);
				final int cx = index % this.width;
				final int cy = index / this.width;
				for (final Direction direction : Direction.VALUES) {
					final int nx = cx + direction.xOffset;
					final int ny = cy + direction.yOffset;
					if (!step(grid, cx, cy, nx, ny)) {
						continue;
					}
					final int next = (ny * this.width) + nx;
					final int other = partAt(next);
					if (other == label) {
						continue;
					}
					if (other != 0) {
						return false;
					}
					setPart(next, label);
					queue.add(next);
				}
			}
			return true;
		}

		/** No grid point has the footprint. */
		private static final int NO_POINT = -2;

		/**
		 * The column of points whose footprints have the same columns of cells as one at x, -1 when they are not all
		 * inside the map, NO_POINT when no point has them.
		 */
		private int column(final PathingGrid grid, final float x) {
			return point(this.firstColumns, grid.getFootprintCellX(x, this.footprintCells), grid.getWidth());
		}

		private int row(final PathingGrid grid, final float y) {
			return point(this.firstRows, grid.getFootprintCellY(y, this.footprintCells), grid.getHeight());
		}

		private int point(final int[] firsts, final int first, final int cells) {
			if ((first < 0) || ((first + this.footprintCells) > cells)) {
				return -1;
			}
			// the first cells rise by one from point to point
			final int point = first - firsts[0];
			return ((point >= 0) && (point < firsts.length) && (firsts[point] == first)) ? point : NO_POINT;
		}

		private boolean open(final PathingGrid grid, final int x, final int y) {
			if ((x < 0) || (y < 0) || (x >= this.width) || (y >= this.height)) {
				return false;
			}
			final int index = (y * this.width) + x;
			return openAt(grid, x, y, index);
		}

		/** open for a grid point inside the arrays, at its index. */
		private boolean openAt(final PathingGrid grid, final int x, final int y, final int index) {
			int value = state(index);
			if (value == UNKNOWN) {
				value = samplesPathable(grid, x, y) ? OPEN : BLOCKED;
				setState(index, value);
			}
			return value != BLOCKED;
		}

		long bytes() {
			return (long) this.width * this.height * (this.part16 != null ? 2 : 4);
		}

		/** The number of the point's part, 0 while it has none. */
		private int partAt(final int index) {
			return Math.max(state(index) - OPEN, 0);
		}

		private void setPart(final int index, final int id) {
			setState(index, id + OPEN);
		}

		private int state(final int index) {
			final short[] narrow = this.part16;
			return (narrow != null) ? (narrow[index] & 0xFFFF) : this.part32[index];
		}

		private void setState(final int index, final int state) {
			final short[] narrow = this.part16;
			if (narrow != null) {
				narrow[index] = (short) state;
			}
			else {
				this.part32[index] = state;
			}
		}

		private void fill(final int from, final int to, final int state) {
			if (this.part16 != null) {
				Arrays.fill(this.part16, from, to, (short) state);
			}
			else {
				Arrays.fill(this.part32, from, to, state);
			}
		}

		/** A map with over 65533 parts needs the numbers in full; that is rare, so the entry starts with 16 bits. */
		private void widen() {
			final int[] wide = new int[this.part16.length];
			for (int i = 0; i < wide.length; i++) {
				wide[i] = this.part16[i] & 0xFFFF;
			}
			this.part32 = wide;
			this.part16 = null;
		}

		/** The part already found for a grid point (every point of a part is found at once), else 0. */
		int label(final int x, final int y) {
			if ((x < 0) || (y < 0) || (x >= this.width) || (y >= this.height)) {
				return 0;
			}
			return partAt((y * this.width) + x);
		}

		/** The part of the map a grid point is in (by the steps the search takes), 0 for a point no unit fits on. */
		int part(final SharedGraph graph, final PathingGrid grid, final int x, final int y) {
			if (!open(grid, x, y)) {
				return 0;
			}
			final int start = (y * this.width) + x;
			final int found = partAt(start);
			if (found != 0) {
				return found;
			}
			if (PathingProfile.ENABLED) {
				PathingProfile.enter(PathingProfile.Part.REACH_FILL);
				PathingProfile.count(PathingProfile.Count.FILLS);
			}
			final int id = ++this.parts;
			if (((id + OPEN) > 0xFFFF) && (this.part16 != null)) {
				widen();
			}
			// A diagonal step needs both straight ones beside it, so the points of a part are the ones straight steps
			// lead to, and a run of open points along a row is filled at once: each run asks the rows beside it.
			final IntRing queue = graph.fillQueue();
			queue.add(start);
			int filled = 0;
			final int width = this.width;
			while (!queue.isEmpty()) {
				final int index = queue.poll();
				if (partAt(index) != 0) {
					continue;
				}
				final int row = index / width;
				final int rowStart = row * width;
				int first = index - rowStart;
				int last = first;
				while ((first > 0) && joins(grid, first - 1, row, (rowStart + first) - 1)) {
					first--;
				}
				while ((last < (width - 1)) && joins(grid, last + 1, row, rowStart + last + 1)) {
					last++;
				}
				for (int column = first; column <= last; column++) {
					setPart(rowStart + column, id);
				}
				filled += (last - first) + 1;
				if (!this.allTested && (filled > TEST_ALL_FROM)) {
					testAll(grid);
				}
				if (row > 0) {
					addRuns(grid, queue, first, last, row - 1);
				}
				if (row < (this.height - 1)) {
					addRuns(grid, queue, first, last, row + 1);
				}
			}
			if (PathingProfile.ENABLED) {
				PathingProfile.count(PathingProfile.Count.FILL_POINTS, filled);
				PathingProfile.exit();
			}
			return id;
		}

		/** Whether a point is open and in no part yet. */
		private boolean joins(final PathingGrid grid, final int x, final int y, final int index) {
			final int state = state(index);
			return (state == OPEN) || ((state == UNKNOWN) && openAt(grid, x, y, index));
		}

		/** Queues the first point of each run of points to fill between two columns of a row. */
		private void addRuns(final PathingGrid grid, final IntRing queue, final int first, final int last,
				final int row) {
			final int rowStart = row * this.width;
			boolean inRun = false;
			for (int column = first; column <= last; column++) {
				final boolean joins = joins(grid, column, row, rowStart + column);
				if (joins && !inRun) {
					queue.add(rowStart + column);
				}
				inRun = joins;
			}
		}

		/**
		 * samplesPathable for every point at once, reading each cell of the map a single time: a part that spans the
		 * map has nearly all of its points tested, each of them by all the cells of its footprint.
		 */
		private void testAll(final PathingGrid grid) {
			this.allTested = true;
			final boolean[] pathableFlags = MOVEMENT_PATHABLE[this.movementType.ordinal()];
			final int cells = this.footprintCells;
			final int gridWidth = grid.getWidth();
			final int gridHeight = grid.getHeight();
			// by the first cell column of a footprint: the rows in a row, up to the last read, its cells are all open in
			final int[] openRows = new int[gridWidth];
			int nextRow = 0;
			for (int y = 0; y < this.height; y++) {
				final int firstY = this.firstRows[y];
				final int point = y * this.width;
				if ((firstY < 0) || ((firstY + cells) > gridHeight)) {
					fill(point, point + this.width, BLOCKED);
					continue;
				}
				for (; nextRow < (firstY + cells); nextRow++) {
					int openCells = 0;
					for (int cellX = gridWidth - 1; cellX >= 0; cellX--) {
						openCells = pathableFlags[grid.getCellPathingInside(cellX, nextRow) & PATHING_FLAGS_MASK]
								? (openCells + 1) : 0;
						openRows[cellX] = (openCells >= cells) ? (openRows[cellX] + 1) : 0;
					}
				}
				for (int x = 0; x < this.width; x++) {
					final int firstX = this.firstColumns[x];
					final boolean open = (firstX >= 0) && ((firstX + cells) <= gridWidth)
							&& (openRows[firstX] >= cells);
					if (!open) {
						setState(point + x, BLOCKED);
					}
					else if (state(point + x) == UNKNOWN) {
						setState(point + x, OPEN);
					}
				}
			}
		}
	}

	private boolean staysOnNearSide(final PathfindingJob job) {
		job.nearSideDecided = true;
		if ((job.nearSideCell < 0) || (job.nearSideDistance > (NEAR_SIDE_RATIO
				* StrictMath.hypot(job.goalX - job.goal.x, job.goalY - job.goal.y)))) {
			return false;
		}
		job.nearSideStays = job.nearSideDistance >= (StrictMath.hypot(job.startX - job.goal.x,
				job.startY - job.goal.y) - NEAR_SIDE_MIN_GAIN);
		// at the edge already: a new order walks round, a search on the way (the unit has come to the edge) stops
		return !job.nearSideStays || !job.queueItem.isFirstSearch();
	}

	private void finishOnNearSide(final PathfindingJob job, final int epoch, final CSimulation simulation) {
		final LinkedList<CPathPoint> path;
		if (job.nearSideStays) {
			path = new LinkedList<>();
			path.add(new CPathPoint(job.startX, job.startY));
		}
		else {
			path = buildPath(job, epoch, job.nearSideCell, false);
		}
		finishJob();
		job.queueItem.pathFound(job.goal, path, false, simulation);
	}

	/**
	 * What a step costs that is not free. The way to a point that units have taken may lead through units, those can be
	 * gone by then, but not through ground the unit cannot cross.
	 */
	private float weightOfStep(final PathfindingJob job, final float fromX, final float fromY, final float x,
			final float y) {
		if (job.groundIsWall && !(this.pathingGrid.isPathable(x, y, job.movementType, job.collisionSize)
				&& this.pathingGrid.isPathable(fromX, y, job.movementType, job.collisionSize)
				&& this.pathingGrid.isPathable(x, fromY, job.movementType, job.collisionSize))) {
			return 1E9f;
		}
		return job.weightForHittingWalls;
	}

	/** Whether the way found, for want of a free one, leads through a unit that is held up on its own way. */
	private boolean crossesHeldUpUnit(final PathfindingJob job, final int end) {
		final SearchGrid grid = job.searchGrid;
		if (grid.g(end) < job.weightForHittingWalls) {
			return false;
		}
		int steps = 0;
		for (int node = end; (grid.cameFrom(node) >= 0) && (steps <= this.pathingGridCellCount);) {
			steps++;
			final int from = grid.cameFrom(node);
			if ((grid.g(node) - grid.g(from)) >= job.weightForHittingWalls) {
				final float nodeX = grid.xs[node % grid.width];
				final float nodeY = grid.ys[node / grid.width];
				if (isHeldUpUnitAt(job, nodeX, nodeY) || isHeldUpUnitAt(job, grid.xs[from % grid.width], nodeY)
						|| isHeldUpUnitAt(job, nodeX, grid.ys[from / grid.width])) {
					return true;
				}
			}
			node = from;
		}
		return false;
	}

	private boolean isHeldUpUnitAt(final PathfindingJob job, final float x, final float y) {
		this.worldCollision.leaveOutHeldUpUnits(false);
		isPathableDynamically(x, y, job.ignoreIntersectionsWithThisUnit, secondUnitAt(job, x, y), job.movementType);
		final boolean met = this.worldCollision.hasMetHeldUpUnit();
		if (!met) {
			return false;
		}
		this.worldCollision.leaveOutHeldUpUnits(true);
		final boolean free = isPathableDynamically(x, y, job.ignoreIntersectionsWithThisUnit, secondUnitAt(job, x, y),
				job.movementType);
		this.worldCollision.leaveOutHeldUpUnits(false);
		return free && !isPathableDynamically(x, y, job.ignoreIntersectionsWithThisUnit, secondUnitAt(job, x, y),
				job.movementType);
	}

	private boolean mayLeadThroughHeldUp(final CSimulation simulation, final PathfindingJob job) {
		job.metHeldUp |= this.worldCollision.hasMetHeldUpUnit();
		return !job.throughHeldUp && job.metHeldUp && !job.shortSearch
				&& (job.queueItem != null) && job.queueItem.waitsBehindOthers(simulation);
	}

	private void searchThroughHeldUp(final PathfindingJob job) {
		job.throughHeldUp = true;
		job.regionOff = false;
		job.jobStarted = false;
		this.regionCorridor = null;
		this.regionCorridorJob = 0;
	}

	private void finishJob() {
		this.lastAnswerTick = this.gameTurnTick;
		if (PathingProfile.ENABLED) {
			final PathfindingJob job = this.moveQueue.peek();
			if ((job != null) && (job.profile != null)) {
				PathingProfile.jobDone(job.profile, this.gameTurnTick, this.totalIterations,
						(float) StrictMath.hypot(job.goal.x - job.startX, job.goal.y - job.startY),
						job.movementType.name(), job.collisionSize,
						(job.shortSearch ? PathingProfile.F_SHORT : 0) | (job.humanOrder ? PathingProfile.F_HUMAN : 0)
								| ((job.gridMapping == GridMapping.CORNERS) ? PathingProfile.F_CORNERS : 0)
								| (job.goalMoved ? PathingProfile.F_MOVED : 0)
								| ((job.enclosedGoalRadius > 0) ? PathingProfile.F_ENCLOSED : 0)
								| (job.limitExtended ? PathingProfile.F_DETOUR : 0)
								| (job.metScriptedTerrain ? PathingProfile.F_SCRIPTED : 0)
								| (job.goalNodesBlocked ? PathingProfile.F_BLOCKED : 0));
			}
		}
		final PathfindingJob job = this.moveQueue.poll();
		if ((job != null) && (job.queueItem != null)) {
			job.queueItem.pathLeadsBehindOthers(job.throughHeldUp);
			// one that began anew has taken more nodes than were counted last
			job.queueItem.searchTook(job.beginnings > 1 ? Integer.MAX_VALUE : job.regionNodes + this.totalIterations);
		}
		this.regionCorridor = null;
		this.regionCorridorJob = 0;
		if (this.graph.owner == this) {
			this.graph.owner = null;
		}
		this.graph.trimSearchPages();
	}

	/**
	 * Finds the path to a point using a naive, slow, and unoptimized algorithm.
	 * Does not have optimizations yet, do this for a bunch of units and it will
	 * probably lag like a walrus. The implementation here was created by reading
	 * the wikipedia article on A* to jog my memory from data structures class back
	 * in college, and is meant only as a first draft to get things working.
	 *
	 * @param collisionSize
	 *
	 *
	 * @param start
	 * @param goal
	 * @param playerIndex
	 * @param queueItem
	 * @return
	 */
	public void findNaiveSlowPath(final CUnit ignoreIntersectionsWithThisUnit,
			final CUnit ignoreIntersectionsWithThisSecondUnit, final float startX, final float startY,
			final CPathPoint goal, final PathingGrid.MovementType movementType, final float collisionSize,
			final boolean allowSmoothing, final CBehaviorMove queueItem) {
		findNaiveSlowPath(ignoreIntersectionsWithThisUnit, ignoreIntersectionsWithThisSecondUnit, startX, startY, goal,
				movementType, collisionSize, allowSmoothing, queueItem, false);
	}

	/**
	 * @param humanOrder whether the unit belongs to a human player: its search does not wait behind a computer
	 *                   player's long one
	 */
	public void findNaiveSlowPath(final CUnit ignoreIntersectionsWithThisUnit,
			final CUnit ignoreIntersectionsWithThisSecondUnit, final float startX, final float startY,
			final CPathPoint goal, final PathingGrid.MovementType movementType, final float collisionSize,
			final boolean allowSmoothing, final CBehaviorMove queueItem, final boolean humanOrder) {
		final PathfindingJob job = new PathfindingJob(ignoreIntersectionsWithThisUnit,
				ignoreIntersectionsWithThisSecondUnit, startX, startY, goal, movementType, collisionSize, allowSmoothing,
				queueItem);
		job.humanOrder = humanOrder;
		job.queuedTick = this.gameTurnTick;
		if (PathingProfile.ENABLED) {
			job.profile = PathingProfile.newJob(this.gameTurnTick);
		}
		final int[] withdrawn = this.withdrawnTurns.remove(queueItem);
		if (withdrawn == null) {
			job.turn = this.nextTurn++;
			this.moveQueue.offer(job);
			return;
		}
		job.turn = withdrawn[0];
		final ListIterator<PathfindingJob> iterator = this.moveQueue.listIterator();
		while (iterator.hasNext()) {
			final PathfindingJob queued = iterator.next();
			// a search under way keeps the shared graph's nodes; nothing goes before it
			if (!queued.jobStarted && (queued.turn > job.turn)) {
				iterator.previous();
				break;
			}
		}
		iterator.add(job);
	}

	/** The searches waiting for their turn, the one running first. */
	public List<PathfindingJob> getMoveQueue() {
		return Collections.unmodifiableList(this.moveQueue);
	}

	public int getNextTurn() {
		return this.nextTurn;
	}

	public int getPathfindJobId() {
		return this.pathfindJobId;
	}

	/** Searches queued for this player and not answered yet, the one under way included. */
	public int queueLength() {
		return this.moveQueue.size();
	}

	/** Returns whether a search of the unit was in the queue. */
	public boolean removeFromPathfindingQueue(final CBehaviorMove behaviorMove) {
		// TODO because of silly java things, this remove is O(N) for now,
		// we could do some refactors to make it O(1) but do we care?
		boolean removed = false;
		final Iterator<PathfindingJob> iterator = this.moveQueue.iterator();
		while (iterator.hasNext()) {
			final PathfindingJob job = iterator.next();
			if (job.queueItem == behaviorMove) {
				removed = true;
				this.withdrawnTurns.put(behaviorMove, new int[] { job.turn, WITHDRAWN_TURN_UPDATES });
				iterator.remove();
			}
		}
		return removed;
	}

	private boolean pathableBetween(final CUnit ignoreIntersectionsWithThisUnit,
			final CUnit ignoreIntersectionsWithThisSecondUnit, final float startX, final float startY,
			final PathingGrid.MovementType movementType, final float collisionSize, final float x, final float y) {
		return this.pathingGrid.isPathable(x, y, movementType, collisionSize)
				&& this.pathingGrid.isPathable(startX, y, movementType, collisionSize)
				&& this.pathingGrid.isPathable(x, startY, movementType, collisionSize)
				&& isPathableDynamically(x, y, ignoreIntersectionsWithThisUnit, ignoreIntersectionsWithThisSecondUnit,
						movementType)
				&& isPathableDynamically(x, startY, ignoreIntersectionsWithThisUnit,
						ignoreIntersectionsWithThisSecondUnit, movementType)
				&& isPathableDynamically(startX, y, ignoreIntersectionsWithThisUnit,
						ignoreIntersectionsWithThisSecondUnit, movementType);
	}

	private boolean isPathableDynamically(final float x, final float y, final CUnit ignoreIntersectionsWithThisUnit,
			final CUnit ignoreIntersectionsWithThisSecondUnit, final PathingGrid.MovementType movementType) {
		if (usesFootprint(movementType)) {
			return !this.worldCollision.intersectsFootprintOtherThan(this.pathingGrid, x, y, this.footprintCells,
					ignoreIntersectionsWithThisUnit, ignoreIntersectionsWithThisSecondUnit, movementType,
					this.gameTurnTick);
		}
		return !this.worldCollision.intersectsStandingUnitOtherThan(tempRect.setCenter(x, y),
				ignoreIntersectionsWithThisUnit, ignoreIntersectionsWithThisSecondUnit, movementType, this.gameTurnTick);
	}

	/**
	 * isPathableDynamically for a point of the search at the given epoch, for a ground unit from the units gathered for
	 * that search and tick.
	 */
	private boolean isPathableDynamically(final PathfindingJob job, final int epoch, final float x, final float y) {
		if (usesFootprint(job.movementType)) {
			if (this.footprintUnits == null) {
				this.footprintUnits = new FootprintUnits();
			}
			this.footprintUnits.prepare(this.pathingGrid, this.worldCollision, epoch, this.gameTurnTick,
					this.footprintCells, job.movementType);
			return !this.footprintUnits.intersects(x, y, job.ignoreIntersectionsWithThisUnit, secondUnitAt(job, x, y));
		}
		return isPathableDynamically(x, y, job.ignoreIntersectionsWithThisUnit, secondUnitAt(job, x, y),
				job.movementType);
	}

	/** Ground units are compared by the pathing cells they stand on, as their movement does. */
	private static boolean usesFootprint(final PathingGrid.MovementType movementType) {
		return (movementType == PathingGrid.MovementType.FOOT) || (movementType == PathingGrid.MovementType.HORSE)
				|| (movementType == PathingGrid.MovementType.HOVER)
				|| (movementType == PathingGrid.MovementType.AMPHIBIOUS);
	}

	/**
	 * Tells apart the kinds of unit whose first search makes data of its own (the parts of the map they walk between);
	 * -1 for one that needs none.
	 */
	public static int groundKind(final MovementType movementType, final float collisionSize) {
		if ((movementType == MovementType.FLY) || (movementType == MovementType.DISABLED)) {
			return -1;
		}
		return (Reachability.ground(movementType).ordinal() * 8) + PathingGrid.getFootprintCells(collisionSize);
	}

	/** A footprint of an even number of cells has its middle on a cell corner. */
	public static boolean isCollisionSizeBetterSuitedForCorners(final float collisionSize) {
		return (PathingGrid.getFootprintCells(collisionSize) % 2) == 0;
	}

	/**
	 * Gives the points next to a point their scores through it, and opens the ones that got nearer. A step is free when
	 * the three points it reads (the one it goes to and the two beside it, as the unit would pass them) are; those are
	 * among the nine points round the point being expanded, so each is looked up once for its eight steps.
	 */
	private void relaxNeighbors(final PathfindingJob job, final SearchGrid grid, final int epoch, final int current,
			final int gridX, final int gridY, final double currentG) {
		// the points round this one whose test was asked for, and those of them that are free, a bit each
		int asked = 0;
		int free = 0;
		final int costs = grid.direction(current) << 3;
		final boolean[] insideX = grid.insideX;
		final boolean[] insideY = grid.insideY;
		final boolean inner = insideX[gridX] && insideX[gridX + 2] && insideY[gridY] && insideY[gridY + 2];
		final RegionGraph corridor = this.regionCorridor;
		final boolean throughRing = job.ringCosts != null;
		final int width = grid.width;
		final int pageShift = grid.pageShift;
		final int pageMask = grid.pageMask;
		final int jobId = this.pathfindJobId;
		int page = current >> pageShift;
		int[] states = grid.statePage(current);
		double[] scores = grid.scorePage(current);
		for (int d = 0; d < 8; d++) {
			final int neighborX = gridX + STEP_X[d];
			final int neighborY = gridY + STEP_Y[d];
			if (!inner && (!insideX[neighborX + 1] || !insideY[neighborY + 1])) {
				continue;
			}
			if ((corridor != null) && !corridor.inCorridor(neighborX, neighborY)) {
				continue;
			}
			double tentativeScore = currentG + STEP_COSTS[costs + d];
			final int neighbor = (neighborY * width) + neighborX;
			if ((neighbor >> pageShift) != page) {
				page = neighbor >> pageShift;
				states = grid.statePage(neighbor);
				scores = grid.scorePage(neighbor);
			}
			// touch, g, setCameFrom and setScores in one, with one look for the pages of the point
			final int stateAt = (neighbor & pageMask) << 2;
			final int scoreAt = (neighbor & pageMask) << 1;
			if (states[stateAt] != jobId) {
				scores[scoreAt] = Float.POSITIVE_INFINITY;
				scores[scoreAt + 1] = Float.POSITIVE_INFINITY;
				states[stateAt] = jobId;
				states[stateAt + 1] = -1;
				states[stateAt + 2] = 0;
			}
			else if ((tentativeScore >= scores[scoreAt]) && !this.meetsScriptedTerrain) {
				// not a better way to the point even if the step is free
				continue;
			}
			final int needed = STEP_NEEDS[d];
			boolean blocked = (needed & asked & ~free) != 0;
			for (int open = needed & ~asked; !blocked && (open != 0); open &= open - 1) {
				final int slot = Integer.numberOfTrailingZeros(open);
				asked |= 1 << slot;
				if (nodePathableAt(job, grid, epoch, (gridX + (slot & 3)) - 1, (gridY + (slot >> 2)) - 1)) {
					free |= 1 << slot;
				}
				else {
					blocked = true;
				}
			}
			if (blocked) {
				tentativeScore += STEP_LENGTH[d] * weightOfStep(job, grid.xs[gridX], grid.ys[gridY],
						grid.xs[neighborX], grid.ys[neighborY]);
				if (this.meetsScriptedTerrain && !job.metScriptedTerrain && this.pathingGrid.isTerrainScripted(
						grid.xs[neighborX], grid.ys[neighborY], SCRIPTED_TERRAIN_CELLS)) {
					job.metScriptedTerrain = true;
				}
			}
			if (tentativeScore < scores[scoreAt]) {
				final int above = states[stateAt + 2] & SearchGrid.OPEN_FLAG;
				double f = tentativeScore
						+ hSearch(corridor, grid.xs[neighborX], grid.ys[neighborY], neighborX, neighborY);
				if (throughRing) {
					f += job.costThroughRing(neighborX, neighborY);
				}
				states[stateAt + 1] = current;
				states[stateAt + 2] = above | (d + 1);
				scores[scoreAt] = tentativeScore;
				scores[scoreAt + 1] = f;
				if (above == 0) {
					openAdd(grid, neighbor);
				}
				else if (throughRing) {
					grid.rescoreInOrder(neighbor, f);
				}
				else {
					grid.rescore(neighbor, f);
				}
			}
		}
	}

	/** relaxNeighbors for search arrays whose points do not lie exactly one step apart. */
	private void relaxNeighborsAnywhere(final PathfindingJob job, final SearchGrid grid, final int epoch,
			final int current, final float currentX, final float currentY, final double currentG) {
		final int currentDirection = grid.direction(current);
		final int currentMappedX = job.gridMapping.getX(this.pathingGrid, currentX);
		final int currentMappedY = job.gridMapping.getY(this.pathingGrid, currentY);
		for (final Direction direction : Direction.VALUES) {
			final float x = currentX + (direction.xOffset * 32);
			final float y = currentY + (direction.yOffset * 32);
			if (this.pathingGrid.contains(x, y)) {
				double turnCost;
				if ((currentDirection != 0) && ((direction.ordinal() + 1) != currentDirection)) {
					turnCost = 0.25;
				}
				else {
					turnCost = 0;
				}
				double tentativeScore = currentG + ((direction.length + turnCost) * 32);
				final int neighborX = job.gridMapping.getX(this.pathingGrid, x);
				final int neighborY = job.gridMapping.getY(this.pathingGrid, y);
				final int neighbor = (neighborY * grid.width) + neighborX;
				if (!nodePathable(job, grid, epoch, neighbor, x, y)
						|| !nodePathable(job, grid, epoch, (neighborY * grid.width) + currentMappedX, currentX,
								y)
						|| !nodePathable(job, grid, epoch, (currentMappedY * grid.width) + neighborX, x,
								currentY)) {
					tentativeScore += (direction.length) * weightOfStep(job, currentX, currentY, x, y);
					if (!job.metScriptedTerrain
							&& this.pathingGrid.isTerrainScripted(x, y, SCRIPTED_TERRAIN_CELLS)) {
						job.metScriptedTerrain = true;
					}
				}
				grid.touch(neighbor, this.pathfindJobId);
				if (tentativeScore < grid.g(neighbor)) {
					grid.setCameFrom(neighbor, current, direction.ordinal() + 1);
					grid.setScores(neighbor, tentativeScore,
							tentativeScore + hSearch(null, grid.xs[neighborX], grid.ys[neighborY], neighborX, neighborY));
					if (!grid.isOpen(neighbor)) {
						openAdd(grid, neighbor);
					}
				}
			}
		}
	}

	/** A point in the area of a gate has one more neighbour: the point where the gate leads. */
	private void relaxWayGates(final PathfindingJob job, final SearchGrid grid, final int current, final float currentX,
			final float currentY, final double currentG) {
		int edge = this.wayGates.edgeAt(this.pathingGrid, currentX, currentY, 0);
		while (edge >= 0) {
			relaxWayGate(job, grid, current, currentX, currentY, currentG, edge);
			edge = this.wayGates.edgeAt(this.pathingGrid, currentX, currentY, edge + 1);
		}
	}

	private void relaxWayGate(final PathfindingJob job, final SearchGrid grid, final int current, final float currentX,
			final float currentY, final double currentG, final int edge) {
		if ((this.regionCorridor != null) && (!this.chainedGates[edge]
				|| ((currentG + h(currentX, currentY)) >= this.gatesEnd))) {
			return;
		}
		final int far = farEnd(job, grid, edge);
		final int farX = far % grid.width;
		final int farY = far / grid.width;
		final double tentativeScore = currentG + WayGateEdges.COST;
		grid.touch(far, this.pathfindJobId);
		if (tentativeScore < grid.g(far)) {
			grid.setCameFrom(far, current, 0);
			grid.setScores(far, tentativeScore,
					tentativeScore + hSearch(this.regionCorridor, grid.xs[farX], grid.ys[farY], farX, farY));
			if (!grid.isOpen(far)) {
				openAdd(grid, far);
			}
		}
	}

	/** The grid point a gate leads to. */
	private int farEnd(final PathfindingJob job, final SearchGrid grid, final int edge) {
		final int x = Math.min(Math.max(0, job.gridMapping.getX(this.pathingGrid, job.wayGates.toX[edge])),
				grid.width - 1);
		final int y = Math.min(Math.max(0, job.gridMapping.getY(this.pathingGrid, job.wayGates.toY[edge])),
				grid.height - 1);
		return (y * grid.width) + x;
	}

	/** The point at which the way found enters the gate that leads to a grid point, though it may be gone by now. */
	private CPathPoint gatePoint(final PathfindingJob job, final float x, final float y, final int far) {
		int edge = 0;
		while (!job.wayGates.isInArea(edge, x, y) || (farEnd(job, job.searchGrid, edge) != far)) {
			edge++;
		}
		return job.wayGates.point(edge, x, y);
	}

	private WayGateEdges openGates(final PathfindingJob job, final CSimulation simulation) {
		if (job.shortSearch || ((job.queueItem != null) && !job.queueItem.mayTakeWayGates())) {
			return null;
		}
		return WayGateEdges.of(simulation.getWayGates(), this.pathingGrid, job.movementType, job.goalX, job.goalY);
	}

	/**
	 * Whether only gates join the start with the goal. Where nothing joins them, a goal on ground nobody reaches (the
	 * free point nearest a building may lie between the points of the search, or be walled in) moves to the nearest
	 * point the gates lead to, if that is nearer than all the start can walk to.
	 */
	private boolean isReachedOnlyThroughGates(final PathfindingJob job, final ReachedGround ground) {
		final WayGateEdges gates = job.wayGates;
		if (gates == null) {
			return false;
		}
		final int startX = job.gridMapping.getX(this.pathingGrid, job.startX);
		final int startY = job.gridMapping.getY(this.pathingGrid, job.startY);
		final int goalX = job.gridMapping.getX(this.pathingGrid, job.goalX);
		final int goalY = job.gridMapping.getY(this.pathingGrid, job.goalY);
		for (int x = startX - 1; x <= (startX + 1); x++) {
			for (int y = startY - 1; y <= (startY + 1); y++) {
				if (ground.isOpen(x, y) && ground.add(x, y, goalX - 1, goalY - 1, goalX + 1, goalY + 1)) {
					return false;
				}
			}
		}
		// by the grid points the search goes from and to: a unit may start from those round it, but a gate leads to one
		final SearchGrid grid = job.searchGrid;
		final int minGoalX = nearestPoint(grid.xs, job.goalX, true);
		final int minGoalY = nearestPoint(grid.ys, job.goalY, true);
		final int maxGoalX = nearestPoint(grid.xs, job.goalX, false);
		final int maxGoalY = nearestPoint(grid.ys, job.goalY, false);
		final boolean[] entered = new boolean[gates.count];
		boolean leadsOn = false;
		double onFoot = 0;
		int partsOnFoot = 0;
		boolean more = true;
		while (more) {
			more = false;
			for (int i = 0; i < gates.count; i++) {
				if (entered[i] || !ground.contains(firstPoint(grid.xs, gates.minX[i]),
						firstPoint(grid.ys, gates.minY[i]), lastPoint(grid.xs, gates.maxX[i]),
						lastPoint(grid.ys, gates.maxY[i]))) {
					continue;
				}
				entered[i] = true;
				more = true;
				final int far = farEnd(job, grid, i);
				final int farX = far % grid.width;
				final int farY = far / grid.width;
				if (!ground.isOpen(farX, farY) || ground.contains(farX, farY)) {
					continue;
				}
				if (!leadsOn) {
					leadsOn = true;
					partsOnFoot = ground.partCount;
					if (ground.reach == null) {
						onFoot = findNearestReached(job, ground);
					}
				}
				if (ground.add(farX, farY, minGoalX, minGoalY, maxGoalX, maxGoalY)) {
					return true;
				}
			}
		}
		if (!leadsOn) {
			return false;
		}
		if (ground.reach != null) {
			// only a gate that does not lead to the goal itself is compared with the way on foot
			final int partsReached = ground.partCount;
			ground.partCount = partsOnFoot;
			onFoot = findNearestReached(job, ground);
			ground.partCount = partsReached;
		}
		if (findNearestReached(job, ground) >= onFoot) {
			return false;
		}
		aimAt(job, ground);
		return true;
	}

	/** The first of the columns or rows that is not before a place. */
	private static int firstPoint(final float[] points, final float from) {
		int point = 0;
		while ((point < points.length) && (points[point] < from)) {
			point++;
		}
		return point;
	}

	private static int lastPoint(final float[] points, final float to) {
		int point = points.length - 1;
		while ((point >= 0) && (points[point] > to)) {
			point--;
		}
		return point;
	}

	/** The column or row nearest to a place; the lower or the upper one of two that are as near. */
	private static int nearestPoint(final float[] points, final float place, final boolean lower) {
		final int before = Math.max(0, lastPoint(points, place));
		final int after = Math.min(before + 1, points.length - 1);
		final float past = place - points[before];
		final float left = points[after] - place;
		return ((past < left) || (lower && (past == left))) ? before : after;
	}

	/**
	 * The tables the terrain test of a job on a search grid reads (the footprint cells under each column and row), none
	 * for a unit too big for them, which PathingGrid.isPathable tests itself.
	 */
	private void prepareTerrain(final PathfindingJob job, final SearchGrid grid) {
		this.terrainKnown = grid.regular
				? this.graph.knownReachability(this.pathingGrid, job.movementType, this.footprintCells,
						grid == this.graph.corners)
				: null;
		if (grid.regular && (this.footprintCells <= SearchGrid.MAX_FOOTPRINT_CELLS)) {
			this.terrainColumns = grid.footprintColumns(this.pathingGrid, this.footprintCells);
			this.terrainRows = grid.footprintRows(this.pathingGrid, this.footprintCells);
			this.terrainPathable = MOVEMENT_PATHABLE[job.movementType.ordinal()];
		}
		else {
			this.terrainColumns = null;
		}
	}

	/** PathingGrid.isPathable at a grid point of the job's search grid, from the cells under it. */
	private boolean terrainPathable(final PathfindingJob job, final SearchGrid grid, final int column, final int row) {
		if (this.terrainKnown != null) {
			return this.terrainKnown.openAt(this.pathingGrid, column, row, (row * grid.width) + column);
		}
		if (this.terrainColumns == null) {
			return this.pathingGrid.isPathable(grid.xs[column], grid.ys[row], job.movementType, job.collisionSize);
		}
		final int cells = this.footprintCells;
		final int firstX = this.terrainColumns[column];
		final int firstY = this.terrainRows[row];
		if ((firstX < 0) || (firstY < 0) || (firstX > (this.pathingGrid.getWidth() - cells))
				|| (firstY > (this.pathingGrid.getHeight() - cells))) {
			return false;
		}
		final boolean[] pathable = this.terrainPathable;
		final PathingGrid pathingGrid = this.pathingGrid;
		for (int cellY = firstY; cellY < (firstY + cells); cellY++) {
			for (int cellX = firstX; cellX < (firstX + cells); cellX++) {
				if (!pathable[pathingGrid.getCellPathingInside(cellX, cellY) & PATHING_FLAGS_MASK]) {
					return false;
				}
			}
		}
		return true;
	}

	/** nodePathable for a point of a regular search grid, given by its column and row. */
	private boolean nodePathableAt(final PathfindingJob job, final SearchGrid grid, final int epoch, final int column,
			final int row) {
		final int index = (row * grid.width) + column;
		final int[] states = grid.statePage(index);
		final int cachedAt = ((index & grid.pageMask) << 2) + 3;
		final int cached = states[cachedAt];
		if (PathingProfile.ENABLED) {
			PathingProfile.count(PathingProfile.Count.NODE_TESTS);
		}
		if ((cached & ~1) != epoch) {
			final float x = grid.xs[column];
			final float y = grid.ys[row];
			final boolean pathable;
			if (PathingProfile.ENABLED) {
				PathingProfile.count(PathingProfile.Count.NODE_MISSES);
			}
			if (PathingProfile.FINE) {
				PathingProfile.enter(PathingProfile.Part.TERRAIN_TEST);
				boolean free = terrainPathable(job, grid, column, row);
				PathingProfile.exit();
				if (free) {
					PathingProfile.enter(PathingProfile.Part.UNIT_TEST);
					free = isPathableDynamically(job, epoch, x, y);
					PathingProfile.exit();
				}
				pathable = free;
			}
			else {
				pathable = terrainPathable(job, grid, column, row) && isPathableDynamically(job, epoch, x, y);
			}
			states[cachedAt] = epoch | (pathable ? 1 : 0);
			return pathable;
		}
		return (cached & 1) != 0;
	}

	/**
	 * Whether the job's unit fits at a grid point, the same test pathableBetween makes for each of its three points. A
	 * point is tested by up to eight of its neighbors, so the answer is kept for the rest of the job's work in this
	 * tick (units do not move within a tick, so it cannot change).
	 */
	private boolean nodePathable(final PathfindingJob job, final SearchGrid grid, final int epoch, final int index,
			final float x, final float y) {
		if ((x < grid.xs[0]) || (y < grid.ys[0])) {
			// A point just below the map truncates to the first row or column: it shares that node with the point
			// inside, which would let the answer depend on which of the two a tick happened to test first.
			return this.pathingGrid.isPathable(x, y, job.movementType, job.collisionSize)
					&& isPathableDynamically(job, epoch, x, y);
		}
		final int cached = grid.pathable(index);
		if (PathingProfile.ENABLED) {
			PathingProfile.count(PathingProfile.Count.NODE_TESTS);
		}
		if ((cached & ~1) != epoch) {
			final boolean pathable;
			if (PathingProfile.ENABLED) {
				PathingProfile.count(PathingProfile.Count.NODE_MISSES);
			}
			if (PathingProfile.FINE) {
				PathingProfile.enter(PathingProfile.Part.TERRAIN_TEST);
				boolean free = this.pathingGrid.isPathable(x, y, job.movementType, job.collisionSize);
				PathingProfile.exit();
				if (free) {
					PathingProfile.enter(PathingProfile.Part.UNIT_TEST);
					free = isPathableDynamically(job, epoch, x, y);
					PathingProfile.exit();
				}
				pathable = free;
			}
			else {
				pathable = this.pathingGrid.isPathable(x, y, job.movementType, job.collisionSize)
						&& isPathableDynamically(job, epoch, x, y);
			}
			grid.setPathable(index, epoch | (pathable ? 1 : 0));
			return pathable;
		}
		return (cached & 1) != 0;
	}

	private static void openAdd(final SearchGrid grid, final int index) {
		if (PathingProfile.ENABLED) {
			PathingProfile.count(PathingProfile.Count.OPEN_ADDS);
		}
		grid.setOpen(index, true);
		grid.add(index);
	}

	private boolean isGoal(final int index) {
		for (int i = 0; i < this.goals; i++) {
			if (index == this.goalCells[i]) {
				return true;
			}
		}
		return false;
	}

	private static double distance(final float x, final float y, final float px, final float py) {
		final double dx = (double) px - x;
		final double dy = (double) py - y;
		return Math.sqrt((dx * dx) + (dy * dy));
	}

	/** The estimate of the distance left to the goal points from a point; it always overestimates. */
	private float h(final float x, final float y) {
		// The root is taken once, of the largest square: the same value as the largest of the roots.
		final float[] goalCellX = this.goalCellX;
		final float[] goalCellY = this.goalCellY;
		double farthest = 0;
		for (int i = 0, n = this.goals; i < n; i++) {
			final double dx = (double) goalCellX[i] - x;
			final double dy = (double) goalCellY[i] - y;
			final double squared = (dx * dx) + (dy * dy);
			if (squared > farthest) {
				farthest = squared;
			}
		}
		return (float) Math.sqrt(farthest);
	}

	/** Only for a goal that nothing but a gate leads to, where the straight line tells nothing. */
	private float hThroughGates(final float straight, final float x, final float y) {
		return (float) Math.min(straight, this.gatesToGoal.estimate(x, y));
	}

	/** The estimate of the distance left: the straight one, or the region graph's when that is larger. */
	private float hSearch(final RegionGraph corridor, final float x, final float y, final int gridX,
			final int gridY) {
		final float straight = h(x, y);
		if (corridor == null) {
			return (this.gatesToGoal == null) ? straight : hThroughGates(straight, x, y);
		}
		final double regional = corridor.estimate(gridX, gridY);
		return ((regional > straight) || (corridor.isJoined() && (regional > 0))) ? (float) regional : straight;
	}

	/**
	 * Decides whether the search at hand keeps to the chain of clusters the region graph finds, and finds it. Only a
	 * search that cannot cross walls and whose straight way is blocked by the terrain gains from it. What is decided
	 * follows from the search and the pathing alone, so one that was saved and loaded decides the same, and a change
	 * of the pathing decides again. Returns the work it took, in iterations.
	 */
	private int refreshRegionCorridor(final PathfindingJob job) {
		this.regionCorridorJob = this.pathfindJobId;
		this.regionCorridorVersion = this.pathingGrid.getOverlayVersion();
		this.regionCorridor = null;
		final SearchGrid grid = job.searchGrid;
		if (job.throughGates || job.regionOff || this.regionCorridorsOff || (job.weightForHittingWalls < 1E9f) || job.shortSearch || !grid.regular
				|| (this.footprintCells > SearchGrid.MAX_FOOTPRINT_CELLS) || (this.goals == 0)
				|| (job.movementType == MovementType.FLY) || (job.movementType == MovementType.DISABLED)) {
			return 0;
		}
		// These searches end by what the first nodes they expand meet (a wall a script made, units round the goal, a
		// goal on blocked ground), which a search led by the region bound would not meet in the same order.
		if (job.goalOnBlockedGround || job.goalNodesBlocked || (job.enclosedGoalRadius > 0)) {
			return 0;
		}
		final float reachAround = (float) (job.straightCells * 16) + 256f;
		if (this.pathingGrid.isTerrainScriptedBetween(Math.min(job.startX, job.goalX) - reachAround,
				Math.min(job.startY, job.goalY) - reachAround, Math.max(job.startX, job.goalX) + reachAround,
				Math.max(job.startY, job.goalY) + reachAround)) {
			return 0;
		}
		// A near goal is cheap for the search alone, and the chain would only change which of several equal ways it takes.
		if (job.straightCells * 32 < DETOUR_MIN_DISTANCE) {
			return 0;
		}
		if (segmentClearOfTerrain(job, job.startX, job.startY, job.goalX - job.startX, job.goalY - job.startY)) {
			return 0;
		}
		if (PathingProfile.ENABLED) {
			PathingProfile.enter(PathingProfile.Part.REGION_FIELD);
		}
		final RegionGraph regions = this.graph.regionGraph(this.pathingGrid, job.movementType, job.collisionSize,
				grid == this.graph.corners);
		if (this.corridorGoalX == null) {
			this.corridorGoalX = new int[9];
			this.corridorGoalY = new int[9];
		}
		for (int i = 0; i < this.goals; i++) {
			this.corridorGoalX[i] = this.goalCells[i] % grid.width;
			this.corridorGoalY[i] = this.goalCells[i] / grid.width;
		}
		if (this.corridorStartX == null) {
			this.corridorStartX = new int[4];
			this.corridorStartY = new int[4];
		}
		int starts = 0;
		for (int cellX = job.startGridMinX; cellX <= job.startGridMaxX; cellX++) {
			for (int cellY = job.startGridMinY; cellY <= job.startGridMaxY; cellY++) {
				if ((cellX >= 0) && (cellX < this.pathingGrid.getWidth()) && (cellY >= 0)
						&& (cellY < this.pathingGrid.getHeight())) {
					this.corridorStartX[starts] = cellX;
					this.corridorStartY[starts] = cellY;
					starts++;
				}
			}
		}
		final int pops = regions.corridor(this.pathingGrid, this.corridorGoalX, this.corridorGoalY, this.goals,
				this.corridorStartX, this.corridorStartY, starts, (job.startX - grid.xs[0]) / 32.0,
				(job.startY - grid.ys[0]) / 32.0);
		if (PathingProfile.ENABLED) {
			PathingProfile.exit();
			PathingProfile.count(PathingProfile.Count.FIELD_BUILDS);
			PathingProfile.count(PathingProfile.Count.FIELD_POPS, Math.max(pops, 0));
		}
		if (pops < 0) {
			return 0;
		}
		final int gatePops = (job.wayGates == null) ? 0 : joinChainsThroughGates(job, grid, regions, starts);
		this.regionCorridor = regions;
		return (pops + gatePops) * REGION_POP_COST;
	}

	/** A way through gates may be this much longer than the one on foot, by the chains, to be looked at all the same. */
	private static final double GATE_CHAIN_SLACK = 1.1;

	/**
	 * Adds the chains that lead through gates to the one on foot, where a search over the whole map would come to a gate
	 * before the goal and the way through it is not clearly the longer one. Returns the regions looked at for it.
	 */
	private int joinChainsThroughGates(final PathfindingJob job, final SearchGrid grid, final RegionGraph regions,
			final int starts) {
		final WayGateEdges gates = job.wayGates;
		int start = 0;
		double onFoot = 0;
		for (int i = 0; i < starts; i++) {
			final double length = regions.estimate(this.corridorStartX[i], this.corridorStartY[i]);
			if (length > onFoot) {
				onFoot = length;
				start = i;
			}
		}
		this.gatesEnd = onFoot * GATE_CHAIN_SLACK;
		final boolean[] behind = new boolean[gates.count];
		this.chainedGates = behind;
		int pops = 0;
		double[] toGate = null;
		boolean any = false;
		for (int i = 0; i < gates.count; i++) {
			if (gates.mayShorten(i, job.startX, job.startY, job.goalX, job.goalY, onFoot)) {
				if (toGate == null) {
					toGate = new double[gates.count];
					Arrays.fill(toGate, RegionGraph.NO_WAY);
					regions.joinFirst();
				}
				toGate[i] = legToGate(grid, regions, gates, this.corridorStartX[start], this.corridorStartY[start], i,
						onFoot - gates.distanceToArea(i, job.goalX, job.goalY));
				pops += regions.settled();
				if ((toGate[i] + gates.distanceToArea(i, job.goalX, job.goalY)) < onFoot) {
					any = true;
				}
				else {
					toGate[i] = RegionGraph.NO_WAY;
				}
			}
		}
		if (!any) {
			return pops;
		}
		final double most = (onFoot * GATE_CHAIN_SLACK) + 32;
		// the least it takes to come to each gate, through others too
		final double[] reach = toGate.clone();
		boolean nearer = true;
		while (nearer) {
			nearer = false;
			for (int i = 0; i < gates.count; i++) {
				for (int to = 0; (reach[i] < most) && (to < gates.count); to++) {
					final double length = reach[i] + WayGateEdges.COST
							+ gates.distanceToArea(to, gates.toX[i], gates.toY[i]);
					if ((length < reach[to]) && ((length + gates.distanceToArea(to, job.goalX, job.goalY)) < onFoot)) {
						reach[to] = length;
						nearer = true;
					}
				}
			}
		}
		// what is left to the goal from behind each gate and the gate it leads through next, the nearest one first
		final double[] rest = new double[gates.count];
		final int[] next = new int[gates.count];
		final boolean[] settled = new boolean[gates.count];
		for (int i = 0; i < gates.count; i++) {
			next[i] = -1;
			rest[i] = RegionGraph.NO_WAY;
			if ((reach[i] + WayGateEdges.COST + gates.estimateBehind(i)) < most) {
				rest[i] = legToGoal(job, grid, regions, i, most - reach[i] - WayGateEdges.COST);
				pops += regions.settled();
			}
			else {
				settled[i] = true;
			}
		}
		while (true) {
			int nearest = -1;
			for (int i = 0; i < gates.count; i++) {
				if (!settled[i] && (rest[i] < ((nearest < 0) ? most : rest[nearest]))) {
					nearest = i;
				}
			}
			if (nearest < 0) {
				break;
			}
			settled[nearest] = true;
			final double through = WayGateEdges.COST + rest[nearest];
			final double goalFromNearest = gates.distanceToArea(nearest, job.goalX, job.goalY);
			for (int i = 0; i < gates.count; i++) {
				if (settled[i]) {
					continue;
				}
				final double behindGate = reach[i] + WayGateEdges.COST;
				// a search over the whole map comes to the nearest gate before the goal, and by a way worth it
				final double longest = Math.min(Math.min(rest[i], most - behindGate) - through,
						onFoot - goalFromNearest - behindGate);
				if (gates.distanceToArea(nearest, gates.toX[i], gates.toY[i]) >= longest) {
					continue;
				}
				final int far = farEnd(job, grid, i);
				final double length = legToGate(grid, regions, gates, far % grid.width, far / grid.width, nearest,
						longest);
				pops += regions.settled();
				if (length < longest) {
					rest[i] = length + through;
					next[i] = nearest;
				}
			}
		}
		for (int first = 0; first < gates.count; first++) {
			if ((toGate[first] + WayGateEdges.COST + rest[first]) >= most) {
				continue;
			}
			for (int i = first; (i >= 0) && !behind[i]; i = next[i]) {
				behind[i] = true;
				if (next[i] < 0) {
					legToGoal(job, grid, regions, i, rest[i]);
					regions.join(0);
				}
				else {
					final int far = farEnd(job, grid, i);
					legToGate(grid, regions, gates, far % grid.width, far / grid.width, next[i], rest[i]);
					regions.join(WayGateEdges.COST + rest[next[i]]);
				}
				pops += regions.settled();
			}
			legToGate(grid, regions, gates, this.corridorStartX[start], this.corridorStartY[start], first,
					toGate[first]);
			pops += regions.settled();
			regions.join(WayGateEdges.COST + rest[first]);
		}
		return pops;
	}

	private double legToGate(final SearchGrid grid, final RegionGraph regions, final WayGateEdges gates, final int fromX,
			final int fromY, final int gate, final double longest) {
		final int minX = firstPoint(grid.xs, gates.minX[gate]);
		final int minY = firstPoint(grid.ys, gates.minY[gate]);
		return regions.leg(this.pathingGrid, fromX, fromY, minX, minY, lastPoint(grid.xs, gates.maxX[gate]) - minX,
				lastPoint(grid.ys, gates.maxY[gate]) - minY, longest);
	}

	private double legToGoal(final PathfindingJob job, final SearchGrid grid, final RegionGraph regions,
			final int gate, final double longest) {
		final int far = farEnd(job, grid, gate);
		return regions.leg(this.pathingGrid, far % grid.width, far / grid.width, this.corridorGoalX[0],
				this.corridorGoalY[0], 0, 0, longest);
	}

	/**
	 * The search state of one kind of grid point (cell centers or cell corners), kept in arrays indexed by
	 * y * width + x, and the open set of the search: the binary heap of java.util.PriorityQueue (same order of equal
	 * points, so the same paths) over those indices, ordered by their current f. Entries whose stamp is not the
	 * search's are from an earlier search and are reset when the search first touches them.
	 */
	static final class SearchGrid {
		private static final int MAX_FOOTPRINT_CELLS = 32;
		private static final int DIRECTION_MASK = 15;
		private static final int OPEN_FLAG = 16;
		private final int width;
		private final int height;
		/** The world position of each column and row of points. */
		private final float[] xs;
		private final float[] ys;
		/** The g and f of each point, side by side. */
		private double[][] scores;
		/**
		 * Four ints for each point, so that what a search reads of a point is in one cache line: the search it was last
		 * touched by, the point it was reached from (-1 for none), the step to it as the ordinal of the direction plus
		 * one (0 for none) with the open set flag above, and the epoch of its pathable test (shifted left by one) with
		 * the result in bit 0. Entries whose stamp is not the search's are from an earlier search and are reset when
		 * the search first touches them.
		 */
		private int[][] state;
		/**
		 * The scores and state are kept in pages of points made when a search first reaches one: a search of a big map
		 * walks a small part of it, and arrays for all of its points were more than the heap of a phone could hold. A
		 * map of up to {@link #FLAT_POINTS} points has one page, which is the arrays it always had.
		 */
		private static final int FLAT_POINTS = 1 << 20;
		private static final int PAGE_SHIFT = 12;
		private static final int SAVED_PAGE_SHIFT = 6;
		private static final int FLAT_SHIFT = 30;
		private static final int KEPT_PAGES = 64;
		private int pageShift;
		private int pageMask;
		private int pageLength;
		/** The arrays of the game while a save is written from shorter ones. */
		@SavedTransient
		private double[][] unsavedScores;
		@SavedTransient
		private int[][] unsavedState;
		@SavedTransient
		private int unsavedPageLength;
		@SavedTransient
		private int unsavedPageShift;
		private int[] heap = new int[64];
		/**
		 * The f of each point of the heap as the bits of the number, so that keeping the order does not look for them
		 * all over the map. A score is never negative (it is a sum of lengths), so the bits compare as Double.compare
		 * does, a NaN after all numbers.
		 */
		@SavedTransient
		private long[] heapKeys = new long[64];
		/** Where in the heap each point is that is in it, in pages as the scores are; for others it says nothing. */
		@SavedTransient
		private int[][] places;
		private int heapSize;
		/**
		 * Whether every point's eight neighbours are the points beside it in the arrays, at exactly the positions the
		 * steps of the search work out, and whether a point is inside the map is told by its column and row alone: then
		 * the search reads them off the arrays instead of working positions and cells out again for each step.
		 */
		@SavedTransient
		private boolean regular;
		/** Whether the column or row (one more than its index, so that the step off the arrays has a place) is in the map. */
		@SavedTransient
		private boolean[] insideX;
		@SavedTransient
		private boolean[] insideY;

		/** The first footprint column and row (PathingGrid.getFootprintCellX) of each column and row, by footprint cells. */
		@SavedTransient
		private int[][] footprintColumns = new int[MAX_FOOTPRINT_CELLS + 1][];
		@SavedTransient
		private int[][] footprintRows = new int[MAX_FOOTPRINT_CELLS + 1][];

		private int[] footprintColumns(final PathingGrid pathingGrid, final int cells) {
			int[] columns = this.footprintColumns[cells];
			if (columns == null) {
				columns = new int[this.width];
				for (int x = 0; x < this.width; x++) {
					columns[x] = pathingGrid.getFootprintCellX(this.xs[x], cells);
				}
				this.footprintColumns[cells] = columns;
			}
			return columns;
		}

		private int[] footprintRows(final PathingGrid pathingGrid, final int cells) {
			int[] rows = this.footprintRows[cells];
			if (rows == null) {
				rows = new int[this.height];
				for (int y = 0; y < this.height; y++) {
					rows[y] = pathingGrid.getFootprintCellY(this.ys[y], cells);
				}
				this.footprintRows[cells] = rows;
			}
			return rows;
		}

		/**
		 * The arrays are sized for the larger kind of point and shared by both kinds: only one search holds the graph
		 * at a time, and a point is reset by the first touch of a search, so a search of the other kind leaves nothing
		 * a later one reads. A map of a million points then holds one set of arrays, not two.
		 */
		private SearchGrid(final PathingGrid pathingGrid, final boolean corner, final SearchGrid shared) {
			this.width = pathingGrid.getWidth() + (corner ? 1 : 0);
			this.height = pathingGrid.getHeight() + (corner ? 1 : 0);
			this.xs = new float[this.width];
			this.ys = new float[this.height];
			for (int x = 0; x < this.width; x++) {
				this.xs[x] = corner ? pathingGrid.getWorldXFromCorner(x) : pathingGrid.getWorldX(x);
			}
			for (int y = 0; y < this.height; y++) {
				this.ys[y] = corner ? pathingGrid.getWorldYFromCorner(y) : pathingGrid.getWorldY(y);
			}
			final int count = (pathingGrid.getWidth() + 1) * (pathingGrid.getHeight() + 1);
			if (shared != null) {
				this.scores = shared.scores;
				this.places = shared.places;
				this.state = shared.state;
				this.pageShift = shared.pageShift;
				this.pageMask = shared.pageMask;
				this.pageLength = shared.pageLength;
			}
			else {
				setPages(count);
				this.places = new int[this.state.length][];
			}
			if (PathingProfile.ENABLED) {
				Log.info("PATHPROF grid " + this.width + "x" + this.height + " points " + count + " pageShift "
						+ this.pageShift + " corner " + corner);
			}
			deriveRegularity(pathingGrid, corner);
		}

		/** Works out what is told of the points' positions; a grid that was loaded has to do it again. */
		private void deriveRegularity(final PathingGrid pathingGrid, final boolean corner) {
			final GridMapping mapping = corner ? GridMapping.CORNERS : GridMapping.CELLS;
			boolean regular = true;
			this.insideX = new boolean[this.width + 2];
			this.insideY = new boolean[this.height + 2];
			for (int x = 0; x < this.width; x++) {
				regular &= mapping.getX(pathingGrid, this.xs[x]) == x;
				regular &= (x == 0) || (((this.xs[x - 1] + 32f) == this.xs[x]) && ((this.xs[x] + -32f) == this.xs[x - 1]));
				final int cell = pathingGrid.getCellX(this.xs[x]);
				this.insideX[x + 1] = (cell >= 0) && (cell < pathingGrid.getWidth());
			}
			for (int y = 0; y < this.height; y++) {
				regular &= mapping.getY(pathingGrid, this.ys[y]) == y;
				regular &= (y == 0) || (((this.ys[y - 1] + 32f) == this.ys[y]) && ((this.ys[y] + -32f) == this.ys[y - 1]));
				final int cell = pathingGrid.getCellY(this.ys[y]);
				this.insideY[y + 1] = (cell >= 0) && (cell < pathingGrid.getHeight());
			}
			regular &= !pathingGrid.contains(this.xs[0] + -32f, this.ys[0]) && !pathingGrid.contains(this.xs[this.width - 1] + 32f, this.ys[0])
					&& !pathingGrid.contains(this.xs[0], this.ys[0] + -32f) && !pathingGrid.contains(this.xs[0], this.ys[this.height - 1] + 32f);
			this.regular = regular;
		}

		private void ensureRegularity(final PathingGrid pathingGrid) {
			if (this.insideX == null) {
				this.footprintColumns = new int[MAX_FOOTPRINT_CELLS + 1][];
				this.footprintRows = new int[MAX_FOOTPRINT_CELLS + 1][];
				unpackSavedPages((pathingGrid.getWidth() + 1) * (pathingGrid.getHeight() + 1));
				deriveRegularity(pathingGrid, this.width != pathingGrid.getWidth());
			}
			// a grid made beside one that was just loaded has keys, but the other had no places to share yet
			if ((this.heapKeys == null) || (this.places == null)) {
				deriveHeapKeys();
			}
		}

		/**
		 * Puts short pages with only the points the search has touched in place of the arrays: the rest is from earlier
		 * searches, or how a point tested in the step before, and is worked out anew either way.
		 */
		private void beginSave(final int pathfindJobId) {
			this.unsavedScores = this.scores;
			this.unsavedState = this.state;
			this.unsavedPageLength = this.pageLength;
			this.unsavedPageShift = this.pageShift;
			final int points = this.state.length * this.pageLength;
			final int length = 1 << SAVED_PAGE_SHIFT;
			setPages(points, SAVED_PAGE_SHIFT, length);
			for (int first = 0; (first < points) && (pathfindJobId != SharedGraph.NO_JOB); first += length) {
				final int[] fromState = this.unsavedState[first >> this.unsavedPageShift];
				if (fromState == null) {
					continue;
				}
				final int offset = first % this.unsavedPageLength;
				final int end = Math.min(offset + length, this.unsavedPageLength);
				for (int from = offset; from < end; from++) {
					if (fromState[from << 2] == pathfindJobId) {
						final int index = first + (from - offset);
						final int to = index & this.pageMask;
						System.arraycopy(fromState, from << 2, statePage(index), to << 2, 4);
						System.arraycopy(this.unsavedScores[first >> this.unsavedPageShift], from << 1, scorePage(index),
								to << 1, 2);
					}
				}
			}
		}

		private void endSave() {
			if (this.unsavedState != null) {
				setPages(1, this.unsavedPageShift, this.unsavedPageLength);
				this.scores = this.unsavedScores;
				this.state = this.unsavedState;
				this.unsavedScores = null;
				this.unsavedState = null;
			}
		}

		private void setPages(final int points, final int pageShift, final int pageLength) {
			this.pageShift = pageShift;
			this.pageMask = (1 << pageShift) - 1;
			this.pageLength = pageLength;
			final int pages = ((points - 1) >> pageShift) + 1;
			this.scores = new double[pages][];
			this.state = new int[pages][];
		}

		/** Puts what a save has in short pages into those of the game. */
		private void unpackSavedPages(final int points) {
			if (this.pageShift != SAVED_PAGE_SHIFT) {
				return;
			}
			final int[][] savedState = this.state;
			final double[][] savedScores = this.scores;
			final int length = this.pageLength;
			setPages(points);
			for (int page = 0; page < savedState.length; page++) {
				if (savedState[page] != null) {
					final int index = page * length;
					final int to = index & this.pageMask;
					final int count = Math.min(length, points - index);
					System.arraycopy(savedState[page], 0, statePage(index), to << 2, count << 2);
					System.arraycopy(savedScores[page], 0, scorePage(index), to << 1, count << 1);
				}
			}
		}

		private void setPages(final int points) {
			final boolean flat = points <= FLAT_POINTS;
			setPages(points, flat ? FLAT_SHIFT : PAGE_SHIFT, flat ? points : 1 << PAGE_SHIFT);
		}

		/**
		 * Lets go of the pages when more than a few were made, so that one long search over a big map does not keep the
		 * memory of what it walked: what a page holds is reset by the first touch of the next search anyway.
		 */
		private void trimPages() {
			if (this.pageShift == FLAT_SHIFT) {
				return;
			}
			int live = 0;
			for (final int[] page : this.state) {
				if (page != null) {
					live++;
				}
			}
			if (live > KEPT_PAGES) {
				if (PathingProfile.ENABLED) {
					PathingProfile.count(PathingProfile.Count.PAGES_TRIMMED, live);
				}
				Arrays.fill(this.state, null);
				Arrays.fill(this.scores, null);
				// those of a loaded game are made when the next search begins
				if (this.places != null) {
					Arrays.fill(this.places, null);
				}
			}
		}

		/** The page of the index, made at its first use; a page starts as zeros, as the arrays did. */
		private int[] statePage(final int index) {
			final int page = index >> this.pageShift;
			int[] values = this.state[page];
			if (values == null) {
				if (PathingProfile.ENABLED) {
					PathingProfile.count(PathingProfile.Count.PAGES_MADE);
				}
				values = new int[this.pageLength << 2];
				this.state[page] = values;
			}
			return values;
		}

		private double[] scorePage(final int index) {
			final int page = index >> this.pageShift;
			double[] values = this.scores[page];
			if (values == null) {
				values = new double[this.pageLength << 1];
				this.scores[page] = values;
			}
			return values;
		}

		private double g(final int index) {
			return scorePage(index)[(index & this.pageMask) << 1];
		}

		private double f(final int index) {
			return scorePage(index)[((index & this.pageMask) << 1) + 1];
		}

		private void setScores(final int index, final double g, final double f) {
			final double[] page = scorePage(index);
			final int at = (index & this.pageMask) << 1;
			page[at] = g;
			page[at + 1] = f;
			rescore(index, f);
		}

		private int cameFrom(final int index) {
			return statePage(index)[((index & this.pageMask) << 2) + 1];
		}

		private int direction(final int index) {
			return statePage(index)[((index & this.pageMask) << 2) + 2] & DIRECTION_MASK;
		}

		private void setCameFrom(final int index, final int from, final int direction) {
			final int[] page = statePage(index);
			final int at = (index & this.pageMask) << 2;
			page[at + 1] = from;
			page[at + 2] = (page[at + 2] & OPEN_FLAG) | direction;
		}

		private boolean isOpen(final int index) {
			return (statePage(index)[((index & this.pageMask) << 2) + 2] & OPEN_FLAG) != 0;
		}

		private void setOpen(final int index, final boolean open) {
			final int[] page = statePage(index);
			final int at = ((index & this.pageMask) << 2) + 2;
			final int flags = page[at];
			page[at] = open ? (flags | OPEN_FLAG) : (flags & DIRECTION_MASK);
		}

		private int pathable(final int index) {
			return statePage(index)[((index & this.pageMask) << 2) + 3];
		}

		private void setPathable(final int index, final int value) {
			statePage(index)[((index & this.pageMask) << 2) + 3] = value;
		}

		private void touch(final int index, final int pathfindJobId) {
			final int[] states = statePage(index);
			final int at = (index & this.pageMask) << 2;
			if (pathfindJobId != states[at]) {
				final double[] scoreValues = scorePage(index);
				final int scoreAt = (index & this.pageMask) << 1;
				scoreValues[scoreAt] = Float.POSITIVE_INFINITY;
				scoreValues[scoreAt + 1] = Float.POSITIVE_INFINITY;
				states[at] = pathfindJobId;
				states[at + 1] = -1;
				states[at + 2] = 0;
			}
		}

		private void clearOpen() {
			this.heapSize = 0;
		}

		private boolean isEmpty() {
			return this.heapSize == 0;
		}

		private void add(final int index) {
			if (this.heapSize >= this.heap.length) {
				this.heap = Arrays.copyOf(this.heap, this.heap.length * 2);
				this.heapKeys = Arrays.copyOf(this.heapKeys, this.heap.length);
			}
			makePlaces(index);
			moveUp(this.heapSize++, index, key(f(index)));
		}

		private void moveUp(final int place, final int index, final long key) {
			final int[] heap = this.heap;
			final long[] keys = this.heapKeys;
			int k = place;
			while (k > 0) {
				final int parent = (k - 1) >>> 1;
				final long above = keys[parent];
				if (key >= above) {
					break;
				}
				final int e = heap[parent];
				heap[k] = e;
				keys[k] = above;
				setPlace(e, k);
				k = parent;
			}
			heap[k] = index;
			keys[k] = key;
			setPlace(index, k);
		}

		private static long key(final double f) {
			return Double.doubleToLongBits(f);
		}

		private void setPlace(final int index, final int place) {
			this.places[index >> this.pageShift][index & this.pageMask] = place;
		}

		private void makePlaces(final int index) {
			final int page = index >> this.pageShift;
			if (this.places[page] == null) {
				this.places[page] = new int[this.pageLength];
			}
		}

		/**
		 * A point got another score. One that is in the heap keeps its place, as in java.util.PriorityQueue, but is
		 * compared by the new score from now on.
		 */
		private void rescore(final int index, final double f) {
			final int[] page = this.places[index >> this.pageShift];
			if (page == null) {
				return;
			}
			final int place = page[index & this.pageMask];
			if ((place < this.heapSize) && (this.heap[place] == index)) {
				this.heapKeys[place] = key(f);
			}
		}

		/** The same for a point that got a smaller one, and moves up to the place that is due to it. */
		private void rescoreInOrder(final int index, final double f) {
			moveUp(this.places[index >> this.pageShift][index & this.pageMask], index, key(f));
		}

		/** Works out what the heap keeps beside its points, for a search that was loaded. */
		private void deriveHeapKeys() {
			this.heapKeys = new long[this.heap.length];
			this.places = new int[this.scores.length][];
			for (int k = 0; k < this.heapSize; k++) {
				this.heapKeys[k] = key(f(this.heap[k]));
				makePlaces(this.heap[k]);
				setPlace(this.heap[k], k);
			}
		}

		private int poll() {
			final int[] heap = this.heap;
			final long[] keys = this.heapKeys;
			final int result = heap[0];
			final int n = --this.heapSize;
			if (n > 0) {
				final int x = heap[n];
				final long key = keys[n];
				// the last place is empty now, and must not look like the smaller of two
				keys[n] = Long.MAX_VALUE;
				final int half = n >>> 1;
				int k = 0;
				while (k < half) {
					int child = (k << 1) + 1;
					final long left = keys[child];
					final long right = keys[child + 1];
					// no key is negative, so the top bit of the difference is set when the right one is smaller
					child += (int) ((right - left) >>> 63);
					final long least = Math.min(left, right);
					if (least >= key) {
						break;
					}
					final int c = heap[child];
					heap[k] = c;
					keys[k] = least;
					setPlace(c, k);
					k = child;
				}
				heap[k] = x;
				keys[k] = key;
				setPlace(x, k);
			}
			return result;
		}
	}

	/** Kept empty so that saved games with a search under way from before the arrays still load; their fields are skipped. */
	static final class Node {
	}

	/** See Node. */
	static final class OpenSet {
	}

	/** The steps of Direction.VALUES: the offsets, the length of the step and its score with and without a turn. */
	private static final int[] STEP_X = new int[8];
	private static final int[] STEP_Y = new int[8];
	private static final double[] STEP_LENGTH = new double[8];
	/** For each direction a point was reached in (as its state holds it, 0 for none) the score of the eight steps. */
	private static final double[] STEP_COSTS = new double[9 * 8];
	/** The points a step reads, as bits of those round the point it leaves: four for each row, from below and the left. */
	private static final int[] STEP_NEEDS = new int[8];
	static {
		for (final Direction direction : Direction.VALUES) {
			final int d = direction.ordinal();
			STEP_X[d] = direction.xOffset;
			STEP_Y[d] = direction.yOffset;
			STEP_LENGTH[d] = direction.length;
			STEP_NEEDS[d] = stepBit(direction.xOffset, direction.yOffset) | stepBit(0, direction.yOffset)
					| stepBit(direction.xOffset, 0);
			for (int from = 0; from <= 8; from++) {
				STEP_COSTS[(from << 3) + d] = (direction.length + (((from == 0) || (from == (d + 1))) ? 0.0 : 0.25)) * 32;
			}
		}
	}

	private static int stepBit(final int offsetX, final int offsetY) {
		return 1 << (((offsetY + 1) << 2) + offsetX + 1);
	}

	private static enum Direction {
		NORTH_WEST(-1, 1), NORTH(0, 1), NORTH_EAST(1, 1), EAST(1, 0), SOUTH_EAST(1, -1), SOUTH(0, -1),
		SOUTH_WEST(-1, -1), WEST(-1, 0);

		public static final Direction[] VALUES = values();

		private final int xOffset;
		private final int yOffset;
		private final double length;

		private static Direction of(final float dx, final float dy) {
			final int xOffset = (int) Math.signum(dx);
			final int yOffset = (int) Math.signum(dy);
			for (final Direction direction : VALUES) {
				if ((direction.xOffset == xOffset) && (direction.yOffset == yOffset)) {
					return direction;
				}
			}
			return null;
		}

		private Direction(final int xOffset, final int yOffset) {
			this.xOffset = xOffset;
			this.yOffset = yOffset;
			final double sqrt = Math.sqrt((xOffset * xOffset) + (yOffset * yOffset));
			this.length = sqrt;
		}
	}

	public static interface GridMapping {
		int getX(PathingGrid grid, float worldX);

		int getY(PathingGrid grid, float worldY);

		public static final GridMapping CELLS = new GridMapping() {
			@Override
			public int getX(final PathingGrid grid, final float worldX) {
				return grid.getCellX(worldX);
			}

			@Override
			public int getY(final PathingGrid grid, final float worldY) {
				return grid.getCellY(worldY);
			}

		};

		public static final GridMapping CORNERS = new GridMapping() {
			@Override
			public int getX(final PathingGrid grid, final float worldX) {
				return grid.getCornerX(worldX);
			}

			@Override
			public int getY(final PathingGrid grid, final float worldY) {
				return grid.getCornerY(worldY);
			}

		};
	}

	/**
	 * One tick of all players' searches, an array slot for each player. With searches of one player alone that is his
	 * {@link #update}. With several, all of them share the work of one step, in equal turns, round after round, the players
	 * in the order of their numbers from the one that had to wait. There is one search state, so a search under way is
	 * taken on to its end, over as many steps as it needs, before the next player's turn.
	 */
	public static void updateAll(final CPathfindingProcessor[] processors, final CSimulation simulation) {
		final int players = processors.length;
		int waiting = 0;
		SharedGraph graph = null;
		for (final CPathfindingProcessor processor : processors) {
			if ((processor != null) && !processor.moveQueue.isEmpty()) {
				waiting++;
				graph = processor.graph;
			}
		}
		if (waiting < 2) {
			for (final CPathfindingProcessor processor : processors) {
				if (processor != null) {
					processor.update(simulation);
				}
			}
			return;
		}
		boolean humanWaits = false;
		for (final CPathfindingProcessor processor : processors) {
			if (processor != null) {
				processor.gameTurnTick = simulation.getGameTurnTick();
				processor.beginTick();
				final PathfindingJob head = processor.moveQueue.peek();
				humanWaits |= (head != null) && head.humanOrder && !head.jobStarted;
			}
		}
		final boolean interrupts = humanWaits && (graph.owner != null)
				&& graph.owner.moveQueue.peek().givesWayToHumans();
		// The search under way goes first, as no other can begin before its end, unless a player's order interrupts it;
		// then the players' orders and those that have waited too long behind them, then the rest, all in turn.
		final CPathfindingProcessor[] order = new CPathfindingProcessor[waiting];
		int count = 0;
		for (int pass = 0; pass < 3; pass++) {
			for (int i = 0; i < players; i++) {
				final CPathfindingProcessor processor = processors[(graph.firstPlayer + i) % players];
				if ((processor == null) || processor.moveQueue.isEmpty()) {
					continue;
				}
				final PathfindingJob head = processor.moveQueue.peek();
				final int rank = (processor == graph.owner) && !interrupts ? 0
						: !head.jobStarted && (head.humanOrder || processor.isTurnDue(head)) ? 1 : 2;
				if (rank == pass) {
					order[count++] = processor;
				}
			}
		}
		graph.reservedFor = null;
		final int budget = STEP_ITERATIONS;
		final int share = Math.max(LEAST_SHARE, budget / waiting);
		int spent = 0;
		int next = 0;
		// until the step's work is done or nobody has a search left that may begin
		for (int idle = 0; (spent < budget) && (idle < count); next = (next + 1) % count) {
			final CPathfindingProcessor processor = order[next];
			final int work = processor.moveQueue.isEmpty() ? 0
					: processor.timedUpdate(simulation, budget - spent, share);
			spent += work;
			idle = work == 0 ? idle + 1 : 0;
			if (graph.owner == processor) {
				break;
			}
		}
		graph.firstPlayer = 0;
		for (int i = 0; i < players; i++) {
			if (processors[i] == order[next]) {
				graph.firstPlayer = i;
			}
		}
		if ((graph.reservedFor != null) && graph.reservedFor.moveQueue.isEmpty()) {
			graph.reservedFor = null;
		}
	}

	private boolean isTurnDue(final PathfindingJob head) {
		return ((this.gameTurnTick - head.queuedTick) >= HUMAN_PRIORITY_MAX_WAIT)
				|| ((this.gameTurnTick - Math.max(head.queuedTick, this.lastAnswerTick)) >= COMPUTER_TURN_WAIT);
	}

	public void update(final CSimulation simulation) {
		this.gameTurnTick = simulation.getGameTurnTick();
		beginTick();
		timedUpdate(simulation, Integer.MAX_VALUE, 0);
	}

	/** Returns the work done, in iterations. */
	private int timedUpdate(final CSimulation simulation, final int allowed, final int share) {
		if (PathingProfile.ENABLED) {
			PathingProfile.beginUpdate(simulation.getGameTurnTick());
			try {
				return guardedUpdate(simulation, allowed, share);
			}
			finally {
				PathingProfile.endUpdate();
			}
		}
		return guardedUpdate(simulation, allowed, share);
	}

	private int guardedUpdate(final CSimulation simulation, final int allowed, final int share) {
		try {
			return countedUpdate(simulation, allowed, share);
		}
		finally {
			this.worldCollision.leaveOutHeldUpUnits(false);
		}
	}

	private int countedUpdate(final CSimulation simulation, final int allowed, final int share) {
		if (!PerfStats.ENABLED) {
			final int work = update0(simulation, allowed, share);
			this.terrainKnown = null;
			return work;
		}
		final long start = System.nanoTime();
		final int work = update0(simulation, allowed, share);
		this.terrainKnown = null;
		this.jobNanos += System.nanoTime() - start;
		return work;
	}

	/** What a tick does whether the player's searches get a turn in it or not. */
	private void beginTick() {
		if (!this.withdrawnTurns.isEmpty()) {
			final Iterator<int[]> withdrawn = this.withdrawnTurns.values().iterator();
			while (withdrawn.hasNext()) {
				if (--withdrawn.next()[1] <= 0) {
					withdrawn.remove();
				}
			}
		}
		final SharedGraph graph = this.graph;
		if ((graph.owner == this) && (this.moveQueue.isEmpty() || !this.moveQueue.peek().jobStarted)) {
			graph.owner = null;
			graph.trimSearchPages();
		}
		if ((graph.reservedFor == this) && this.moveQueue.isEmpty()) {
			graph.reservedFor = null;
		}
	}

	private int update0(final CSimulation simulation, final int allowed, final int share) {
		final SharedGraph graph = this.graph;
		final PathfindingJob head = this.moveQueue.peek();
		if ((head != null) && head.humanOrder && !head.jobStarted) {
			// A human player's order does not wait behind a computer player's: it takes the reservation, and a
			// search of theirs that has paused between ticks starts over later (once, so it cannot starve).
			if ((graph.reservedFor != null) && (graph.reservedFor != this)) {
				final PathfindingJob reservedHead = graph.reservedFor.moveQueue.peek();
				if ((reservedHead == null) || (!reservedHead.humanOrder
						&& ((this.gameTurnTick - reservedHead.queuedTick) < HUMAN_PRIORITY_MAX_WAIT))) {
					graph.reservedFor = this;
				}
			}
			if ((graph.owner != null) && (graph.owner != this)) {
				final PathfindingJob ownerHead = graph.owner.moveQueue.peek();
				if ((ownerHead != null) && ownerHead.givesWayToHumans()) {
					ownerHead.preempted = true;
					PathingProfile.count(PathingProfile.Count.PREEMPTIONS);
					if (PathingProfile.ENABLED) {
						PathingProfile.count(PathingProfile.Count.PREEMPT_WASTED_ITERATIONS,
								graph.owner.totalIterations);
					}
					if (PerfStats.ENABLED) {
						PerfStats.pathDiscarded(graph.owner.totalIterations, graph.owner.jobNanos);
					}
					ownerHead.jobStarted = false;
					ownerHead.searchGrid = null;
					graph.owner = null;
					graph.reservedFor = this;
				}
			}
		}
		if ((graph.owner != null) && (graph.owner != this)) {
			if (PathingProfile.ENABLED && !this.moveQueue.isEmpty()) {
				PathingProfile.count(PathingProfile.Count.WAIT_OWNER);
			}
			if (!this.moveQueue.isEmpty() && (graph.reservedFor == null)) {
				graph.reservedFor = this;
			}
			return 0;
		}
		int workIterations = 0;
		JobsLoop: while (!this.moveQueue.isEmpty()) {
			final PathfindingJob job = this.moveQueue.peek();
			if (PathingProfile.ENABLED) {
				if (job.profile == null) {
					job.profile = PathingProfile.newJob(job.queuedTick);
				}
				PathingProfile.mark(PathingProfile.Part.BOOKKEEPING);
				PathingProfile.setJob(job.profile);
				PathingProfile.jobWorked(job.profile);
			}
			// with others waiting, a search is not begun on a spent turn only to pause at once
			if ((share > 0) && !job.jobStarted && (graph.owner != this) && (workIterations >= share)) {
				break;
			}
			final int tickBudget = !job.jobStarted ? TICK_ITERATIONS
					: (this.moveQueue.size() > 1) ? TICK_ITERATIONS_MAX
							: Math.min(TICK_ITERATIONS_MAX, Math.max(TICK_ITERATIONS, this.totalIterations));
			if (job.jobStarted && (job.searchGrid == null)) {
				// a search saved before its state moved into the shared arrays starts again
				job.jobStarted = false;
			}
			this.tempRect.set(0, 0, job.collisionSize * 2, job.collisionSize * 2);
			this.footprintCells = PathingGrid.getFootprintCells(job.collisionSize);
			if (!job.jobStarted && (job.queueItem != null) && job.queueItem.isKnownBehindOthers()) {
				job.throughHeldUp = true;
			}
			this.worldCollision.leaveOutHeldUpUnits(job.throughHeldUp);
			if (!job.jobStarted) {
				job.metHeldUp = false;
				if ((graph.reservedFor != null) && (graph.reservedFor != this)) {
					PathingProfile.count(PathingProfile.Count.WAIT_RESERVED);
					break JobsLoop;
				}
				graph.owner = this;
				graph.reservedFor = null;
				this.pathfindJobId = ++graph.lastJobId;
				this.totalIterations = 0;
				this.jobNanos = 0;
				job.beginnings++;
				job.regionNodes = 0;
				job.jobStarted = true;
				PerfStats.pathJob();
				if (PathingProfile.ENABLED) {
					PathingProfile.jobStarted(job.profile);
				}
				workIterations += share > 0 ? SEARCH_COST : 5; // setup of job predicted cost
				job.goalX = job.goal.x;
				job.goalY = job.goal.y;
				job.goalMoved = false;
				job.goalBesideUnit = false;
				if (!job.throughHeldUp && (job.besideBlocker != null)) {
					// a search begun again asks anew who stands on its goal
					job.ignoreIntersectionsWithThisSecondUnit = null;
				}
				job.besideBlocker = null;
				job.goalOutOfReach = false;
				job.goalOnBlockedGround = false;
				job.weightForHittingWalls = 1E9f;
				job.groundIsWall = false;
				job.bestCell = -1;
				job.bestDistance = Float.MAX_VALUE;
				job.bestGLimit = Double.MAX_VALUE;
				job.limitExtended = false;
				job.metScriptedTerrain = false;
				job.nearSideCell = -1;
				job.nearSideDistance = Float.MAX_VALUE;
				job.shortSearch = searchesShort(simulation, job.ignoreIntersectionsWithThisUnit);
				if (!job.shortSearch) {
					if (!this.pathingGrid.isPathable(job.goalX, job.goalY, job.movementType, job.collisionSize)) {
						if (PathingProfile.ENABLED) {
							PathingProfile.enter(PathingProfile.Part.GOAL_NEAREST);
						}
						if (!moveGoalToNearest(job, true)) {
							moveGoalToNearest(job, false);
						}
						if (PathingProfile.ENABLED) {
							PathingProfile.exit();
						}
						job.goalOnBlockedGround = job.goalMoved;
					}
					else if (!isPathableDynamically(job.goalX, job.goalY, job.ignoreIntersectionsWithThisUnit,
							job.ignoreIntersectionsWithThisSecondUnit, job.movementType)) {
						if (PathingProfile.ENABLED) {
							PathingProfile.enter(PathingProfile.Part.GOAL_BESIDE);
						}
						if (!moveGoalBesideStandingUnit(job)) {
							moveGoalToNearest(job, true);
						}
						if (PathingProfile.ENABLED) {
							PathingProfile.exit();
						}
					}
				}
				if (!job.shortSearch && !job.onlyFreeWays && (!this.pathingGrid.isPathable(job.goalX, job.goalY,
						job.movementType, job.collisionSize)
						|| !isPathableDynamically(job.goalX, job.goalY, job.ignoreIntersectionsWithThisUnit,
								job.ignoreIntersectionsWithThisSecondUnit, job.movementType))) {
					job.weightForHittingWalls = 5E2f;
					job.groundIsWall = this.pathingGrid.isPathable(job.goalX, job.goalY, job.movementType,
							job.collisionSize);
				}
				if ((job.startX == job.goalX) && (job.startY == job.goalY)) {
					if (PathingProfile.ENABLED) {
						PathingProfile.outcome(job.profile, PathingProfile.Outcome.SAME_POINT);
						PathingProfile.enter(PathingProfile.Part.CALLBACK);
					}
					finishJob();
					job.queueItem.pathFound(job.goal, new LinkedList<>(), !job.goalMoved || job.goalBesideUnit,
							simulation);
					if (PathingProfile.ENABLED) {
						PathingProfile.exit();
					}
					continue JobsLoop;
				}
				if (!job.shortSearch && (job.queueItem != null) && !job.goalMoved) {
					if (PathingProfile.ENABLED) {
						PathingProfile.enter(PathingProfile.Part.APPROACH);
					}
					final CPathPoint cell = job.queueItem.approachCell(simulation, job.startX, job.startY);
					final boolean approach = (cell != null) && this.pathingGrid.isPathable(cell.x, cell.y,
							job.movementType, job.collisionSize)
							&& segmentClear(job,
									graph.pathableEpoch(this.pathfindJobId, simulation.getGameTurnTick()), job.startX,
									job.startY, cell.x, cell.y);
					if (PathingProfile.ENABLED) {
						PathingProfile.exit();
					}
					if (approach) {
						if (PathingProfile.ENABLED) {
							PathingProfile.outcome(job.profile, PathingProfile.Outcome.APPROACH_CELL);
							PathingProfile.enter(PathingProfile.Part.CALLBACK);
						}
						finishJob();
						job.queueItem.pathFoundToApproachCell(job.goal, cell, simulation);
						if (PathingProfile.ENABLED) {
							PathingProfile.exit();
						}
						continue JobsLoop;
					}
				}
				// Measured: an attack on a standing unit keeps to the rows of cell centers, as 1.29 does
				if (isCollisionSizeBetterSuitedForCorners(job.collisionSize) && !((job.queueItem != null)
						&& job.queueItem.walksRowsToStandingTarget(simulation))) {
					job.searchGrid = graph.searchGrid(this.pathingGrid, true);
					job.gridMapping = GridMapping.CORNERS;
				}
				else {
					job.searchGrid = graph.searchGrid(this.pathingGrid, false);
					job.gridMapping = GridMapping.CELLS;
				}
				final boolean keepsToReachable = (job.weightForHittingWalls >= 1E9f) && !job.shortSearch
						&& !this.pathingGrid.isTerrainScripted(job.goalX, job.goalY, SCRIPTED_GOAL_CELLS);
				job.wayGates = openGates(job, simulation);
				final ReachedGround ground = keepsToReachable
						? new ReachedGround(job, (job.wayGates == null) ? 0 : job.wayGates.count) : null;
				job.throughGates = keepsToReachable && isReachedOnlyThroughGates(job, ground);
				if (job.throughGates && job.goalOutOfReach) {
					// The goal moved: what is left behind each gate is counted from the new one.
					job.wayGates = openGates(job, simulation);
				}
				this.wayGates = job.wayGates;
				this.gatesToGoal = job.throughGates ? job.wayGates : null;
				if (keepsToReachable && !job.throughGates && !aimAtReachablePartProfiled(job, ground)) {
					// Measured: the original walks to the reachable point nearest the target and stops there; with no
					// such point nearer than where it stands, it stays.
					final LinkedList<CPathPoint> stay = new LinkedList<>();
					stay.add(new CPathPoint(job.startX, job.startY));
					if (PathingProfile.ENABLED) {
						PathingProfile.outcome(job.profile, PathingProfile.Outcome.AIM_STAY);
						PathingProfile.enter(PathingProfile.Part.CALLBACK);
					}
					finishJob();
					job.queueItem.pathFound(job.goal, stay, false, simulation);
					if (PathingProfile.ENABLED) {
						PathingProfile.exit();
					}
					continue JobsLoop;
				}
				final double straightCells = StrictMath.hypot(job.goalX - job.startX, job.goalY - job.startY) / 32;
				job.straightCells = straightCells;
				job.nearSideDecided = job.shortSearch || job.throughGates || !job.goalOnBlockedGround || (job.queueItem == null)
						|| !job.queueItem.isOrderedPointMove();
				job.iterationLimit = job.shortSearch ? SHORT_SEARCH_ITERATIONS
						: (int) Math.min(this.pathingGridCellCount,
								Math.max(MIN_SEARCH_ITERATIONS, 4 * straightCells * straightCells));
				if (job.throughGates) {
					// the straight way tells nothing of the one through a gate
					job.limitExtended = true;
					job.iterationLimit = (int) Math.min(this.pathingGridCellCount,
							(long) job.iterationLimit * DETOUR_ITERATION_FACTOR);
				}
				final SearchGrid grid = job.searchGrid;
				final int goalCellY = Math.min(Math.max(0, job.gridMapping.getY(this.pathingGrid, job.goalY)),
						grid.height - 1);
				final int goalCellX = Math.min(Math.max(0, job.gridMapping.getX(this.pathingGrid, job.goalX)),
						grid.width - 1);
				final int mostLikelyGoal = (goalCellY * grid.width) + goalCellX;
				grid.touch(mostLikelyGoal, this.pathfindJobId);
				final double bestGoalDistance = distance(grid.xs[goalCellX], grid.ys[goalCellY], job.goalX,
						job.goalY);
				this.goals = 0;
				for (int i = goalCellX - 1; i <= (goalCellX + 1); i++) {
					for (int j = goalCellY - 1; j <= (goalCellY + 1); j++) {
						if ((j >= 0) && (j < grid.height)) {
							if ((i >= 0) && (i < grid.width)) {
								final int possibleGoal = (j * grid.width) + i;
								grid.touch(possibleGoal, this.pathfindJobId);
								if (distance(grid.xs[i], grid.ys[j], job.goalX, job.goalY) <= bestGoalDistance) {
									this.goalCells[this.goals] = possibleGoal;
									this.goalCellX[this.goals] = grid.xs[i];
									this.goalCellY[this.goals] = grid.ys[j];
									this.goals++;
								}
							}
						}
					}
				}
				job.goalNodesBlocked = false;
				if (job.weightForHittingWalls >= 1E9f) {
					// no node the search could end on is free: it can only get near the goal, however far it looks
					final int goalEpoch = graph.pathableEpoch(this.pathfindJobId, simulation.getGameTurnTick());
					job.goalNodesBlocked = true;
					for (int i = 0; i < this.goals; i++) {
						final int goalCell = this.goalCells[i];
						if (nodePathable(job, grid, goalEpoch, goalCell, this.goalCellX[i], this.goalCellY[i])) {
							job.goalNodesBlocked = false;
							break;
						}
					}
				}
				// a unit a script has put off the map searches from the nearest grid point instead of past the arrays
				final int startGridY = Math.min(Math.max(0, job.gridMapping.getY(this.pathingGrid, job.startY)),
						grid.height - 1);
				final int startGridX = Math.min(Math.max(0, job.gridMapping.getX(this.pathingGrid, job.startX)),
						grid.width - 1);
				job.enclosedGoalRadius = 0;
				if ((job.weightForHittingWalls >= 1E9f) && !job.goalNodesBlocked && !job.shortSearch) {
					if (PathingProfile.ENABLED) {
						PathingProfile.enter(PathingProfile.Part.ENCLOSED_FILL);
						PathingProfile.count(PathingProfile.Count.ENCLOSED_CALLS);
					}
					grid.ensureRegularity(this.pathingGrid);
					prepareTerrain(job, grid);
					job.enclosedGoalRadius = enclosedGoalRadius(job, grid,
							graph.pathableEpoch(this.pathfindJobId, simulation.getGameTurnTick()),
							(startGridY * grid.width) + startGridX);
					if (PathingProfile.ENABLED) {
						PathingProfile.exit();
					}
				}
				grid.clearOpen();

				final int startCell = (startGridY * grid.width) + startGridX;
				grid.touch(startCell, this.pathfindJobId);
				final float startPointX = grid.xs[startGridX];
				final float startPointY = grid.ys[startGridY];
				if (job.startX > startPointX) {
					job.startGridMinX = startGridX;
					job.startGridMaxX = startGridX + 1;
				}
				else if (job.startX < startPointX) {
					job.startGridMinX = startGridX - 1;
					job.startGridMaxX = startGridX;
				}
				else {
					job.startGridMinX = startGridX;
					job.startGridMaxX = startGridX;
				}
				if (job.startY > startPointY) {
					job.startGridMinY = startGridY;
					job.startGridMaxY = startGridY + 1;
				}
				else if (job.startY < startPointY) {
					job.startGridMinY = startGridY - 1;
					job.startGridMaxY = startGridY;
				}
				else {
					job.startGridMinY = startGridY;
					job.startGridMaxY = startGridY;
				}
				job.regionNodes = refreshRegionCorridor(job);
				workIterations += job.regionNodes;
				job.ringCosts = null;
				if (job.groundIsWall && !job.shortSearch && (job.wayGates == null) && job.nearSideDecided
						&& ((job.straightCells * 32) >= DETOUR_MIN_DISTANCE) && hasFreeStart(job, grid)) {
					// a nearer goal keeps the search that is cut short: it decides whether the unit walks round a crowd
					grid.ensureRegularity(this.pathingGrid);
					// how far a search goes round what a script made unwalkable is measured in points it looks at
					if (grid.regular && !this.pathingGrid.isTerrainScriptedBetween(grid.xs[0], grid.ys[0],
							grid.xs[grid.width - 1], grid.ys[grid.height - 1])) {
						prepareTerrain(job, grid);
						workIterations += findRingCosts(job, grid,
								graph.pathableEpoch(this.pathfindJobId, simulation.getGameTurnTick()), startGridX,
								startGridY, goalCellX, goalCellY) / RING_POINTS_PER_ITERATION;
					}
				}
				job.startClosed = true;
				for (int cellX = job.startGridMinX; cellX <= job.startGridMaxX; cellX++) {
					for (int cellY = job.startGridMinY; cellY <= job.startGridMaxY; cellY++) {
						if ((cellX >= 0) && (cellX < this.pathingGrid.getWidth()) && (cellY >= 0)
								&& (cellY < this.pathingGrid.getHeight())) {
							final int possibleNode = (cellY * grid.width) + cellX;
							grid.touch(possibleNode, this.pathfindJobId);
							final float x = grid.xs[cellX];
							final float y = grid.ys[cellY];
							if (pathableBetween(job.ignoreIntersectionsWithThisUnit,
									job.ignoreIntersectionsWithThisSecondUnit, job.startX, job.startY, job.movementType,
									job.collisionSize, x, y)) {

								job.startClosed = false;
								final double tentativeScore = distance(x, y, job.startX, job.startY);
								job.bestGLimit = Math.min(job.bestGLimit, tentativeScore + job.weightForHittingWalls);
								grid.setScores(possibleNode, tentativeScore,
										tentativeScore + hSearch(this.regionCorridor, x, y, cellX, cellY)
												+ job.costThroughRing(cellX, cellY));
								openAdd(grid, possibleNode);

							}
							else {
								final double tentativeScore = weightOfStep(job, job.startX, job.startY, x, y);
								// A unit squeezed among others at its start still looks for the nearest point it
								// can walk to.
								job.bestGLimit = Math.min(job.bestGLimit, tentativeScore + job.weightForHittingWalls);
								grid.setScores(possibleNode, tentativeScore,
										tentativeScore + hSearch(this.regionCorridor, x, y, cellX, cellY)
												+ job.costThroughRing(cellX, cellY));
								openAdd(grid, possibleNode);

							}
						}
					}
				}
			}

			final WayGateEdges gates = job.wayGates;
			this.wayGates = gates;
			this.gatesToGoal = job.throughGates ? gates : null;
			final SearchGrid grid = job.searchGrid;
			grid.ensureRegularity(this.pathingGrid);
			if ((this.regionCorridorJob != this.pathfindJobId)
					|| (this.regionCorridorVersion != this.pathingGrid.getOverlayVersion())) {
				refreshRegionCorridor(job);
			}
			final int epoch = graph.pathableEpoch(this.pathfindJobId, simulation.getGameTurnTick());
			prepareTerrain(job, grid);
			this.meetsScriptedTerrain = !job.metScriptedTerrain
					&& this.pathingGrid.isTerrainScriptedBetween(grid.xs[0], grid.ys[0], grid.xs[grid.width - 1],
							grid.ys[grid.height - 1]);
			if (PathingProfile.ENABLED) {
				PathingProfile.mark(PathingProfile.Part.SEARCH);
			}
			while (!grid.isEmpty()) {
				final int current = grid.poll();
				grid.touch(current, this.pathfindJobId);
				grid.setOpen(current, false);
				if (isGoal(current)) {
					if (crossesBlockedGroundProfiled(job, current)) {
						// Measured on 1.29: a target walled off by destructables (a ship before gates across its
						// river) cannot be reached; the unit goes to the reachable point nearest to it, not to the wall.
						if (job.groundIsWall) {
							// no way even through the units on the target: that point is looked for with both as walls
							job.onlyFreeWays = true;
							job.regionOff = false;
							job.jobStarted = false;
							this.regionCorridor = null;
							this.regionCorridorJob = 0;
							continue JobsLoop;
						}
						break;
					}
					if (mayLeadThroughHeldUp(simulation, job) && (job.startClosed || crossesHeldUpUnit(job, current))) {
						searchThroughHeldUp(job);
						continue JobsLoop;
					}
					if (PathingProfile.ENABLED) {
						PathingProfile.mark(PathingProfile.Part.BUILD_PATH);
					}
					final LinkedList<CPathPoint> totalPath = buildPath(job, epoch, current, true);
					final boolean reachesGoal = (!job.goalMoved || job.goalBesideUnit) && !job.goalOutOfReach;
					if (PathingProfile.ENABLED) {
						PathingProfile.outcome(job.profile, PathingProfile.Outcome.GOAL);
						PathingProfile.mark(PathingProfile.Part.CALLBACK);
					}
					finishJob();
					job.queueItem.pathFound(job.goal, totalPath, reachesGoal, simulation);
					continue JobsLoop;
				}
				final int currentGridY = current / grid.width;
				final int currentGridX = current - (currentGridY * grid.width);
				final float currentX = grid.xs[currentGridX];
				final float currentY = grid.ys[currentGridY];
				final double currentG = grid.g(current);
				trackBest(job, current, currentX, currentY, currentG);
				if (grid.regular) {
					relaxNeighbors(job, grid, epoch, current, currentGridX, currentGridY, currentG);
				}
				else {
					relaxNeighborsAnywhere(job, grid, epoch, current, currentX, currentY, currentG);
				}
				if (gates != null) {
					relaxWayGates(job, grid, current, currentX, currentY, currentG);
				}
				workIterations++;
				this.totalIterations++;
				PerfStats.pathIteration();
				if (PathingProfile.ENABLED) {
					PathingProfile.count(PathingProfile.Count.ITERATIONS);
				}
				if (!job.nearSideDecided
						&& (this.totalIterations >= Math.max(NEAR_SIDE_ITERATIONS, job.iterationLimit / 8))
						&& staysOnNearSide(job)) {
					finishOnNearSide(job, epoch, simulation);
					continue JobsLoop;
				}
				// Measured: the original walks across a whole melee map; a fixed cap stopped such paths after a few
				// steps. A short chase into a crowd of units has no way through and searched the whole map each time
				// a unit in a fight moved, so the limit grows with the distance instead.
				if (job.metScriptedTerrain && (this.totalIterations > Math.min(job.iterationLimit,
						Math.max(MIN_SCRIPTED_SEARCH_ITERATIONS, 4 * job.straightCells * job.straightCells)))) {
					break;
				}
				if ((job.enclosedGoalRadius > 0)
						&& (job.bestDistance <= (job.enclosedGoalRadius + ENCLOSED_STOP_MARGIN))
						&& ((currentG + h(currentX, currentY)) > ((job.straightCells * 32) + ENCLOSED_FLOOD_MARGIN))) {
					break;
				}
				if (this.totalIterations > job.iterationLimit) {
					// Measured on 1.29: a unit ordered to a point behind a long wall walks out and round it, even when
					// that way is many times the straight distance. Such a search (a far goal, or one that has not got
					// any nearer to the goal) goes on once, with a much larger limit; short chases keep the cheap one. So does one to
					// the free point nearest a goal on blocked ground (a grove): the original walks the whole way round to it.
					// A search that has met terrain changed by a script does not, nor one whose goal nodes are all
					// blocked: it can only end near the goal, so looking further for a way in finds nothing.
					if (!job.limitExtended && !job.shortSearch && !job.metScriptedTerrain && !job.goalNodesBlocked && ((StrictMath.hypot(job.goalX - job.startX,
							job.goalY - job.startY) >= DETOUR_MIN_DISTANCE) || job.goalOnBlockedGround || !nearerThanStart(job))) {
						job.limitExtended = true;
						job.iterationLimit = (int) Math.min(this.pathingGridCellCount,
								(long) job.iterationLimit * DETOUR_ITERATION_FACTOR);
					}
					else {
						break;
					}
				}
				if ((workIterations >= allowed) || ((share == 0) && (workIterations >= tickBudget))) {
					// breaking jobs loop will implicitly exit without calling pathFound() below
					if (PathingProfile.ENABLED) {
						PathingProfile.count(PathingProfile.Count.BUDGET_PAUSES);
					}
					job.metHeldUp |= this.worldCollision.hasMetHeldUpUnit();
					break JobsLoop;
				}
			}
			if (this.regionCorridor != null) {
				// A way the chain of clusters did not give is looked for over the whole map: a search that ends short of the goal
				// here ends short for a reason that holds on the map as it is, and units in a gap may leave the chain.
				job.regionOff = true;
				job.jobStarted = false;
				this.regionCorridor = null;
				this.regionCorridorJob = 0;
				continue JobsLoop;
			}
			if (mayLeadThroughHeldUp(simulation, job)) {
				// the units before a gap are no wall: the way leads on behind them
				searchThroughHeldUp(job);
				continue JobsLoop;
			}
			if (PathingProfile.ENABLED) {
				PathingProfile.mark(PathingProfile.Part.PARTIAL_PATH);
			}
			// Measured: the original walks to the reachable point nearest the target and stops there.
			final LinkedList<CPathPoint> partialPath;
			if (nearerThanStart(job)) {
				partialPath = buildPath(job, epoch, job.bestCell, false);
				final float bestX = job.searchGrid.xs[job.bestCell % job.searchGrid.width];
				final float bestY = job.searchGrid.ys[job.bestCell / job.searchGrid.width];
				if (job.shortSearch && ((job.bestEndX != bestX) || (job.bestEndY != bestY))) {
					final List<CPathPoint> slide = new ArrayList<>();
					slideTowardGoal(job, bestX, bestY, slide);
					slide.add(new CPathPoint(job.bestEndX, job.bestEndY));
					// The slide is tested in steps; a leg of it that clips a cell corner between them ends it there.
					float legX = bestX;
					float legY = bestY;
					for (final CPathPoint point : slide) {
						if (!segmentClearOfTerrain(job, legX, legY, point.x - legX, point.y - legY)) {
							break;
						}
						partialPath.add(point);
						legX = point.x;
						legY = point.y;
					}
					if (job.allowSmoothing) {
						final CUnit unit = job.ignoreIntersectionsWithThisUnit;
						float anchorX = unit == null ? job.startX : unit.getX();
						float anchorY = unit == null ? job.startY : unit.getY();
						final ListIterator<CPathPoint> points = partialPath.listIterator();
						while (points.hasNext()) {
							final CPathPoint point = points.next();
							if (points.hasNext()) {
								final CPathPoint next = partialPath.get(points.nextIndex());
								if (segmentClear(job, epoch, anchorX, anchorY, next.x, next.y)) {
									points.remove();
									continue;
								}
							}
							anchorX = point.x;
							anchorY = point.y;
						}
					}
				}
			}
			else {
				partialPath = new LinkedList<>();
				partialPath.add(new CPathPoint(job.startX, job.startY));
			}
			if (PathingProfile.ENABLED) {
				PathingProfile.outcome(job.profile, nearerThanStart(job) ? PathingProfile.Outcome.PARTIAL
						: PathingProfile.Outcome.STAY);
				PathingProfile.mark(PathingProfile.Part.CALLBACK);
			}
			finishJob();
			job.queueItem.pathFound(job.goal, partialPath, false, simulation);
		}
		return workIterations;
	}

	/**
	 * Runs the search loop over a stretch of open ground on stamps no real search has, so that its code has been
	 * compiled by the time the first real search runs (a phone runs code it has not compiled yet some tens of times
	 * slower, and a crowd's first searches are such). It changes nothing a search reads: the points it touches are
	 * reset by the first search that does.
	 */
	private void warmSearch(final SearchGrid grid, final MovementType movementType, final float collisionSize,
			final boolean corner) {
		final int startCellX = grid.width / 2;
		final int startCellY = grid.height / 2;
		final int goalCellX = Math.min(grid.width - 1, startCellX + 70);
		final int goalCellY = Math.min(grid.height - 1, startCellY + 50);
		final PathfindingJob job = new PathfindingJob(null, null, grid.xs[startCellX], grid.ys[startCellY],
				new CPathPoint(grid.xs[goalCellX], grid.ys[goalCellY]), movementType, collisionSize, true, null);
		job.searchGrid = grid;
		job.gridMapping = corner ? GridMapping.CORNERS : GridMapping.CELLS;
		job.goalX = job.goal.x;
		job.goalY = job.goal.y;
		job.weightForHittingWalls = 5E2f;
		job.bestGLimit = Double.MAX_VALUE;
		job.bestDistance = Float.MAX_VALUE;
		job.nearSideDecided = true;
		this.pathfindJobId = WARM_UP_STAMP;
		this.footprintCells = PathingGrid.getFootprintCells(collisionSize);
		this.tempRect.set(0, 0, collisionSize * 2, collisionSize * 2);
		final int goalCell = (goalCellY * grid.width) + goalCellX;
		this.goals = 1;
		this.goalCells[0] = goalCell;
		this.goalCellX[0] = grid.xs[goalCellX];
		this.goalCellY[0] = grid.ys[goalCellY];
		prepareTerrain(job, grid);
		grid.clearOpen();
		final int startCell = (startCellY * grid.width) + startCellX;
		grid.touch(startCell, WARM_UP_STAMP);
		grid.setScores(startCell, 0, h(grid.xs[startCellX], grid.ys[startCellY]));
		openAdd(grid, startCell);
		for (int i = 0; (i < WARM_UP_ITERATIONS) && !grid.isEmpty(); i++) {
			final int current = grid.poll();
			grid.touch(current, WARM_UP_STAMP);
			grid.setOpen(current, false);
			if (isGoal(current)) {
				break;
			}
			final int currentRow = current / grid.width;
			final float currentX = grid.xs[current - (currentRow * grid.width)];
			final float currentY = grid.ys[currentRow];
			final double currentG = grid.g(current);
			trackBest(job, current, currentX, currentY, currentG);
			if (grid.regular) {
				relaxNeighbors(job, grid, WARM_UP_EPOCH, current, current - (currentRow * grid.width), currentRow,
						currentG);
			}
			else {
				relaxNeighborsAnywhere(job, grid, WARM_UP_EPOCH, current, currentX, currentY, currentG);
			}
		}
		grid.clearOpen();
	}

	/** The nearest point to the goal the search has reached, kept for a search that ends without reaching it. */
	private void trackBest(final PathfindingJob job, final int current, final float currentX, final float currentY,
			final double currentG) {
		if (currentG < job.bestGLimit) {
			if (job.shortSearch) {
				if (PathingProfile.ENABLED) {
					PathingProfile.enter(PathingProfile.Part.SLIDE);
					PathingProfile.count(PathingProfile.Count.SLIDES);
				}
				slideTowardGoal(job, currentX, currentY, null);
				if (PathingProfile.ENABLED) {
					PathingProfile.exit();
				}
				final float distanceToGoal = (float) StrictMath.hypot(job.goalX - this.slideX,
						job.goalY - this.slideY);
				if (distanceToGoal < (job.bestDistance - 1)) {
					job.bestDistance = distanceToGoal;
					job.bestCell = current;
					job.bestEndX = this.slideX;
					job.bestEndY = this.slideY;
				}
			}
			else {
				if (!job.nearSideDecided) {
					final float distanceToTarget = (float) distance(currentX, currentY, job.goal.x, job.goal.y);
					if (distanceToTarget < job.nearSideDistance) {
						job.nearSideDistance = distanceToTarget;
						job.nearSideCell = current;
					}
				}
				final double goalDX = (double) job.goalX - currentX;
				final double goalDY = (double) job.goalY - currentY;
				final double squared = (goalDX * goalDX) + (goalDY * goalDY);
				if (squared > ((double) job.bestDistance * job.bestDistance * 1.000001)) {
					// clearly farther than the best, whatever the root is rounded to
					return;
				}
				final float distanceToGoal = (float) Math.sqrt(squared);
				// Measured on 1.29: of two points equally near the goal (a unit-ringed goal has such pairs) the one
				// on the higher row is the end of the partial path, whichever the search met first. Behind ground a
				// script has changed it is the one met first (a boxed goal behind a wall: the side by the gap).
				if ((distanceToGoal < job.bestDistance)
						|| ((distanceToGoal == job.bestDistance) && (current > job.bestCell)
								&& !this.pathingGrid.isTerrainScripted(job.goalX, job.goalY, SCRIPTED_GOAL_CELLS))) {
					job.bestDistance = distanceToGoal;
					job.bestCell = current;
				}
			}
		}
	}

	/**
	 * Whether a straight line of free points leaves the goal cell for a good way in some direction, so the ground round
	 * it cannot be a pocket and the fill (which most jobs would pay for in full on open ground) is skipped.
	 */
	private boolean openAround(final PathfindingJob job, final SearchGrid grid, final int epoch, final int goalCell) {
		final int goalX = goalCell % grid.width;
		final int goalY = goalCell / grid.width;
		for (final Direction direction : Direction.VALUES) {
			int step = 1;
			for (; step <= ENCLOSED_OPEN_REACH; step++) {
				final int x = goalX + (direction.xOffset * step);
				final int y = goalY + (direction.yOffset * step);
				if ((x < 0) || (y < 0) || (x >= grid.width) || (y >= grid.height)
						|| !pointFree(job, grid, epoch, x, y)) {
					break;
				}
			}
			if (step > ENCLOSED_OPEN_REACH) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Whether the job's unit fits at a grid point. On a regular grid the search tests the very same points, so it goes
	 * on with the answers found here; on another its answers are kept by cell for other points of it.
	 */
	private boolean pointFree(final PathfindingJob job, final SearchGrid grid, final int epoch, final int column,
			final int row) {
		if (grid.regular) {
			return nodePathableAt(job, grid, epoch, column, row);
		}
		final float x = grid.xs[column];
		final float y = grid.ys[row];
		return this.pathingGrid.isPathable(x, y, job.movementType, job.collisionSize)
				&& isPathableDynamically(job, epoch, x, y);
	}

	/** Whether the unit can step on one of the points round it: one squeezed in pays more for its first step than for any ring. */
	private boolean hasFreeStart(final PathfindingJob job, final SearchGrid grid) {
		for (int cellX = job.startGridMinX; cellX <= job.startGridMaxX; cellX++) {
			for (int cellY = job.startGridMinY; cellY <= job.startGridMaxY; cellY++) {
				if ((cellX >= 0) && (cellX < grid.width) && (cellY >= 0) && (cellY < grid.height)
						&& pathableBetween(job.ignoreIntersectionsWithThisUnit, job.ignoreIntersectionsWithThisSecondUnit,
								job.startX, job.startY, job.movementType, job.collisionSize, grid.xs[cellX], grid.ys[cellY])) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * Finds what it costs to get through the units round a goal they have taken, for the points near it: a search from
	 * the goal that counts nothing but the steps through units. Every way pays that at its end, and a search that does
	 * not know it looks first at all the ground a detour that costs as much leads over. It ends at the first point at
	 * the edge of the square, or at the start: the points not reached by then cost no less. Returns how many points it
	 * looked at.
	 */
	private int findRingCosts(final PathfindingJob job, final SearchGrid grid, final int epoch, final int startX,
			final int startY, final int goalX, final int goalY) {
		final int points = RING_SIZE * RING_SIZE;
		if (this.ringFound == null) {
			this.ringFound = new double[points];
			this.ringDone = new boolean[points];
			this.ringWaiting = new boolean[points];
			this.ringStack = new int[points * 2];
		}
		final double[] found = this.ringFound;
		final boolean[] done = this.ringDone;
		final boolean[] waiting = this.ringWaiting;
		final int[] stack = this.ringStack;
		Arrays.fill(found, Double.MAX_VALUE);
		Arrays.fill(done, false);
		Arrays.fill(waiting, false);
		final int minX = goalX - RING_REACH;
		final int minY = goalY - RING_REACH;
		int size = 0;
		for (int i = 0; i < this.goals; i++) {
			final int at = (((this.goalCells[i] / grid.width) - minY) * RING_SIZE)
					+ ((this.goalCells[i] % grid.width) - minX);
			found[at] = 0;
			stack[size++] = at;
		}
		int looked = 0;
		double cost = 0;
		while (true) {
			while (size > 0) {
				final int at = stack[--size];
				if (done[at]) {
					continue;
				}
				done[at] = true;
				looked++;
				final int column = at % RING_SIZE;
				final int row = at / RING_SIZE;
				final int x = minX + column;
				final int y = minY + row;
				if ((column == 0) || (row == 0) || (column == (RING_SIZE - 1)) || (row == (RING_SIZE - 1))
						|| ((x == startX) && (y == startY))) {
					if (cost > 0) {
						job.ringCosts = new double[points];
						for (int i = 0; i < points; i++) {
							job.ringCosts[i] = Math.min(found[i], cost);
						}
						job.ringCost = cost;
						job.ringMinX = minX;
						job.ringMinY = minY;
					}
					return looked;
				}
				for (int d = 0; d < 8; d++) {
					final int fromX = x + STEP_X[d];
					final int fromY = y + STEP_Y[d];
					final int from = at + (STEP_Y[d] * RING_SIZE) + STEP_X[d];
					if ((fromX < 0) || (fromY < 0) || (fromX >= grid.width) || (fromY >= grid.height) || done[from]) {
						continue;
					}
					double fromCost = cost;
					if (!nodePathableAt(job, grid, epoch, x, y) || !nodePathableAt(job, grid, epoch, fromX, y)
							|| !nodePathableAt(job, grid, epoch, x, fromY)) {
						final float weight = weightOfStep(job, grid.xs[fromX], grid.ys[fromY], grid.xs[x], grid.ys[y]);
						if (weight > job.weightForHittingWalls) {
							continue;
						}
						fromCost += STEP_LENGTH[d] * weight;
					}
					if (fromCost < found[from]) {
						found[from] = fromCost;
						if (fromCost == cost) {
							stack[size++] = from;
						}
						else {
							waiting[from] = true;
						}
					}
				}
			}
			cost = Double.MAX_VALUE;
			for (int i = 0; i < points; i++) {
				if (waiting[i] && !done[i] && (found[i] < cost)) {
					cost = found[i];
				}
			}
			if (cost == Double.MAX_VALUE) {
				return looked;
			}
			for (int i = 0; i < points; i++) {
				if (!done[i] && (found[i] == cost)) {
					stack[size++] = i;
				}
			}
		}
	}

	/**
	 * The distance from the goal to the farthest point of the free ground round it, when standing units close that
	 * ground off completely within a few cells; 0 when it is open to the rest of the map, or holds the unit itself.
	 */
	private float enclosedGoalRadius(final PathfindingJob job, final SearchGrid grid, final int epoch,
			final int startCell) {
		int goalCell = -1;
		for (int i = 0; i < this.goals; i++) {
			if (nodePathable(job, grid, epoch, this.goalCells[i], this.goalCellX[i], this.goalCellY[i])) {
				goalCell = this.goalCells[i];
				break;
			}
		}
		if (goalCell < 0) {
			return 0;
		}
		if (PathingProfile.ENABLED) {
			PathingProfile.enter(PathingProfile.Part.OPEN_AROUND);
		}
		final boolean open = openAround(job, grid, epoch, goalCell);
		if (PathingProfile.ENABLED) {
			PathingProfile.exit();
			if (open) {
				PathingProfile.count(PathingProfile.Count.ENCLOSED_OPEN_SKIPS);
			}
		}
		if (open) {
			return 0;
		}
		final int seenSize = ENCLOSED_POCKET_CELLS * 4;
		if (this.enclosedSeen == null) {
			this.enclosedSeen = new int[seenSize];
			this.enclosedQueue = new int[ENCLOSED_POCKET_CELLS];
		}
		else {
			Arrays.fill(this.enclosedSeen, 0);
		}
		if (this.enclosedNext == null) {
			this.enclosedNext = new int[ENCLOSED_POCKET_CELLS];
			this.enclosedAt = new int[ENCLOSED_DISTANCES];
		}
		// The cells nearest the unit come first: in most crowds the ground of the goal is the unit's own too, and the
		// way to it is short. The answer is that of any order.
		final int[] seen = this.enclosedSeen;
		final int[] queue = this.enclosedQueue;
		final int[] next = this.enclosedNext;
		final int[] at = this.enclosedAt;
		Arrays.fill(at, -1);
		final int startX = startCell % grid.width;
		final int startY = startCell / grid.width;
		int tail = 0;
		int waiting = 1;
		int nearest = enclosedDistance(goalCell % grid.width, goalCell / grid.width, startX, startY);
		next[tail] = -1;
		at[nearest] = tail;
		queue[tail++] = goalCell;
		seen[(goalCell * 31) % seenSize] = goalCell + 1;
		float radius = 0;
		boolean unitsInRing = false;
		while (waiting > 0) {
			while (at[nearest] < 0) {
				nearest++;
			}
			final int place = at[nearest];
			at[nearest] = next[place];
			waiting--;
			final int cell = queue[place];
			if (cell == startCell) {
				return 0;
			}
			final int cellX = cell % grid.width;
			final int cellY = cell / grid.width;
			radius = Math.max(radius,
					(float) distance(grid.xs[cellX], grid.ys[cellY], job.goalX, job.goalY));
			for (final Direction direction : Direction.VALUES) {
				final int nextX = cellX + direction.xOffset;
				final int nextY = cellY + direction.yOffset;
				if ((nextX < 0) || (nextY < 0) || (nextX >= grid.width) || (nextY >= grid.height)) {
					continue;
				}
				final int neighbor = (nextY * grid.width) + nextX;
				int slot = (neighbor * 31) % seenSize;
				boolean known = false;
				while (seen[slot] != 0) {
					if (seen[slot] == (neighbor + 1)) {
						known = true;
						break;
					}
					slot = (slot + 1) % seenSize;
				}
				if (known) {
					continue;
				}
				if (!pointFree(job, grid, epoch, nextX, nextY)) {
					unitsInRing = unitsInRing || terrainPathable(job, grid, nextX, nextY);
					continue;
				}
				if (tail >= ENCLOSED_POCKET_CELLS) {
					return 0;
				}
				seen[slot] = neighbor + 1;
				final int distance = enclosedDistance(nextX, nextY, startX, startY);
				next[tail] = at[distance];
				at[distance] = tail;
				queue[tail++] = neighbor;
				waiting++;
				nearest = Math.min(nearest, distance);
			}
		}
		if (PathingProfile.ENABLED) {
			PathingProfile.count(PathingProfile.Count.ENCLOSED_FILL_CELLS, tail);
		}
		// A pocket that terrain alone closes off is left to the full search, as before.
		return unitsInRing ? radius : 0;
	}

	private static int enclosedDistance(final int x, final int y, final int startX, final int startY) {
		return Math.min(ENCLOSED_DISTANCES - 1, Math.max(Math.abs(x - startX), Math.abs(y - startY)));
	}

	/**
	 * Whether the search reached its (pathable) goal only by a step through terrain or destructables the unit cannot
	 * cross. Steps through standing units do not count: those move away.
	 */
	private boolean crossesBlockedGround(final PathfindingJob job, final int end) {
		final SearchGrid grid = job.searchGrid;
		if (((job.weightForHittingWalls < 1E9f) && !job.groundIsWall) || (grid.g(end) < 1E9f)) {
			return false;
		}
		int steps = 0;
		for (int node = end; (grid.cameFrom(node) >= 0) && (steps <= this.pathingGridCellCount); node = grid.cameFrom(node)) {
			steps++;
			final int from = grid.cameFrom(node);
			final float nodeX = grid.xs[node % grid.width];
			final float nodeY = grid.ys[node / grid.width];
			final float fromX = grid.xs[from % grid.width];
			final float fromY = grid.ys[from / grid.width];
			if (((grid.g(node) - grid.g(from)) >= 1E9f) && (!this.pathingGrid.isPathable(nodeX,
					nodeY, job.movementType, job.collisionSize)
					|| !this.pathingGrid.isPathable(fromX, nodeY, job.movementType, job.collisionSize)
					|| !this.pathingGrid.isPathable(nodeX, fromY, job.movementType, job.collisionSize))) {
				return true;
			}
		}
		return false;
	}

	/**
	 * When no grid point next to the job's goal can be reached from its start (ignoring units), moves the goal to the
	 * reachable point nearest to it. Returns false when that point is no nearer to the goal than the start.
	 */
	private boolean aimAtReachablePartProfiled(final PathfindingJob job, final ReachedGround ground) {
		if (!PathingProfile.ENABLED) {
			return aimAtReachablePart(job, ground);
		}
		PathingProfile.enter(PathingProfile.Part.REACH_AIM);
		try {
			return aimAtReachablePart(job, ground);
		}
		finally {
			PathingProfile.exit();
		}
	}

	private boolean crossesBlockedGroundProfiled(final PathfindingJob job, final int end) {
		if (!PathingProfile.ENABLED) {
			return crossesBlockedGround(job, end);
		}
		PathingProfile.enter(PathingProfile.Part.CROSSES);
		try {
			return crossesBlockedGround(job, end);
		}
		finally {
			PathingProfile.exit();
		}
	}

	private boolean aimAtReachablePart(final PathfindingJob job, final ReachedGround ground) {
		ground.forget();
		final int startX = job.gridMapping.getX(this.pathingGrid, job.startX);
		final int startY = job.gridMapping.getY(this.pathingGrid, job.startY);
		final int goalX = job.gridMapping.getX(this.pathingGrid, job.goalX);
		final int goalY = job.gridMapping.getY(this.pathingGrid, job.goalY);
		boolean anyStart = false;
		for (int x = startX - 1; x <= (startX + 1); x++) {
			for (int y = startY - 1; y <= (startY + 1); y++) {
				final float worldX = ground.points.worldX(this.pathingGrid, x);
				final float worldY = ground.points.worldY(this.pathingGrid, y);
				if ((Math.abs(worldX - job.startX) >= 32) || (Math.abs(worldY - job.startY) >= 32)) {
					continue;
				}
				if (ground.isOpen(x, y)
						&& this.pathingGrid.isPathable(worldX, job.startY, job.movementType, job.collisionSize)
						&& this.pathingGrid.isPathable(job.startX, worldY, job.movementType, job.collisionSize)) {
					anyStart = true;
					if (ground.add(x, y, goalX - 1, goalY - 1, goalX + 1, goalY + 1)) {
						return true;
					}
				}
			}
		}
		if (!anyStart) {
			// squeezed in among obstacles: the search finds its own way out
			return true;
		}
		final double nearest = findNearestReached(job, ground);
		if (nearest == Double.MAX_VALUE) {
			return true;
		}
		if (nearest >= (StrictMath.hypot(job.goalX - job.startX, job.goalY - job.startY) - 16)) {
			return false;
		}
		aimAt(job, ground);
		return true;
	}

	private int nearestReachedX;
	private int nearestReachedY;

	/** Finds the point of the ground nearest to the goal and returns how far it is from it. */
	private double findNearestReached(final PathfindingJob job, final ReachedGround ground) {
		final PointGrid points = ground.points;
		final int goalX = job.gridMapping.getX(this.pathingGrid, job.goalX);
		final int goalY = job.gridMapping.getY(this.pathingGrid, job.goalY);
		double bestDistance = Double.MAX_VALUE;
		float bestNorthEast = 0;
		float bestOffsetX = 0;
		final int maxRing = Math.max(points.width, points.height);
		for (int ring = 0; (ring <= maxRing) && (((ring - 1) * 32) <= bestDistance); ring++) {
			for (int i = -ring; i <= ring; i++) {
				// Only the cells of the ring itself: the whole row on its two sides, the two ends in between.
				final int jStep = (Math.abs(i) == ring) ? 1 : Math.max(1, 2 * ring);
				for (int j = -ring; j <= ring; j += jStep) {
					final int x = goalX + i;
					final int y = goalY + j;
					if ((x < 0) || (y < 0) || (x >= points.width) || (y >= points.height)) {
						continue;
					}
					final float offsetX = points.worldX(this.pathingGrid, x) - job.goalX;
					final float offsetY = points.worldY(this.pathingGrid, y) - job.goalY;
					// hypot is exact to within an ulp, so a square clearly above the best cannot be nearer
					if (((double) offsetX * offsetX) + ((double) offsetY * offsetY) > (bestDistance * bestDistance
							* 1.0000001)) {
						continue;
					}
					if (!ground.contains(x, y)) {
						continue;
					}
					final double distance = StrictMath.hypot(offsetX, offsetY);
					// Measured: of points equally near a goal in a closed ring of trees one on its east or north is taken, never
					// one on its west or south.
					final float northEast = offsetX + offsetY;
					if ((distance < bestDistance) || ((distance == bestDistance) && ((northEast > bestNorthEast)
							|| ((northEast == bestNorthEast) && (offsetX > bestOffsetX))) && isPlainGround(job, points, x, y)
							&& isPlainGround(job, points, this.nearestReachedX, this.nearestReachedY))) {
						bestDistance = distance;
						bestNorthEast = northEast;
						bestOffsetX = offsetX;
						this.nearestReachedX = x;
						this.nearestReachedY = y;
					}
				}
			}
		}
		return bestDistance;
	}

	/**
	 * Where standing units or ground a script changed are near, a search may end short of the point it is sent to, and of
	 * two points as near to the goal the one then leads farther than the other.
	 */
	private boolean isPlainGround(final PathfindingJob job, final PointGrid points, final int x, final int y) {
		final float worldX = points.worldX(this.pathingGrid, x);
		final float worldY = points.worldY(this.pathingGrid, y);
		final Rectangle around = new Rectangle(worldX - UNITS_AROUND_AIM, worldY - UNITS_AROUND_AIM, 2 * UNITS_AROUND_AIM,
				2 * UNITS_AROUND_AIM);
		return !this.pathingGrid.isTerrainScripted(worldX, worldY, SCRIPTED_GOAL_CELLS)
				&& !this.worldCollision.intersectsStandingUnitOtherThan(around, job.ignoreIntersectionsWithThisUnit,
						job.ignoreIntersectionsWithThisSecondUnit, job.movementType, this.gameTurnTick);
	}

	private void aimAt(final PathfindingJob job, final ReachedGround ground) {
		job.goalX = ground.points.worldX(this.pathingGrid, this.nearestReachedX);
		job.goalY = ground.points.worldY(this.pathingGrid, this.nearestReachedY);
		job.goalMoved = true;
		job.goalOutOfReach = true;
	}

	private float slideX;
	private float slideY;

	/**
	 * Walks from a point straight toward the job's goal, sliding along what blocks it, as far as it gets nearer. With
	 * turns given, the points where the slide changes direction are added to it, so the unit can follow the slide.
	 */
	private void slideTowardGoal(final PathfindingJob job, final float fromX, final float fromY,
			final List<CPathPoint> turns) {
		float x = fromX;
		float y = fromY;
		int lastMove = 0;
		for (int i = 0; i < SLIDE_STEPS; i++) {
			final float dx = job.goalX - x;
			final float dy = job.goalY - y;
			final double distance = StrictMath.hypot(dx, dy);
			if (distance <= SLIDE_STEP) {
				break;
			}
			final float stepX = (float) ((dx * SLIDE_STEP) / distance);
			final float stepY = (float) ((dy * SLIDE_STEP) / distance);
			final int move;
			if (slidePathable(job, x + stepX, y + stepY)) {
				move = 1;
			}
			else if ((Math.abs(stepX) >= Math.abs(stepY)) && slidePathable(job, x + stepX, y)) {
				move = 2;
			}
			else if (slidePathable(job, x, y + stepY)) {
				move = 3;
			}
			else if ((Math.abs(stepX) < Math.abs(stepY)) && slidePathable(job, x + stepX, y)) {
				move = 2;
			}
			else {
				break;
			}
			if ((turns != null) && (lastMove != 0) && (move != lastMove)) {
				turns.add(new CPathPoint(x, y));
			}
			lastMove = move;
			if (move != 3) {
				x += stepX;
			}
			if (move != 2) {
				y += stepY;
			}
		}
		this.slideX = x;
		this.slideY = y;
	}

	private boolean slidePathable(final PathfindingJob job, final float x, final float y) {
		return this.pathingGrid.isPathable(x, y, job.movementType, job.collisionSize) && isPathableDynamically(x, y,
				job.ignoreIntersectionsWithThisUnit, job.ignoreIntersectionsWithThisSecondUnit, job.movementType);
	}

	public static boolean searchesShort(final CSimulation simulation, final CUnit unit) {
		return (unit != null) && simulation.isNeutralPassive(unit.getPlayerIndex()) && unit.isWanderer();
	}

	private static boolean contains(final int[] values, final int count, final int value) {
		if (value == 0) {
			return false;
		}
		for (int i = 0; i < count; i++) {
			if (values[i] == value) {
				return true;
			}
		}
		return false;
	}

	private static boolean nearerThanStart(final PathfindingJob job) {
		return (job.bestCell >= 0)
				&& (job.bestDistance < (StrictMath.hypot(job.goalX - job.startX, job.goalY - job.startY) - 16));
	}

	/**
	 * Measured: the original cuts straight across a stretch of path of 1229, but not one of 2034; the cap on one cut is
	 * in between.
	 */
	private static final float MAX_SMOOTHED_SEGMENT = 1536f;

	/**
	 * The path from the start through the searched nodes to endNode (and on to the goal when it was reached). With
	 * smoothing, a node is skipped whenever the unit can walk straight past it, so units walk any-angle lines instead
	 * of the grid's zigzag.
	 */
	private LinkedList<CPathPoint> buildPath(final PathfindingJob job, final int epoch, final int endNode,
			final boolean reachedGoal) {
		final SearchGrid grid = job.searchGrid;
		int nodes = 0;
		for (int node = endNode; node >= 0; node = grid.cameFrom(node)) {
			if (nodes > this.pathingGridCellCount) {
				Log.error(new IllegalStateException("PATHING SYSTEM ERROR: cycle in the path near " + pointAt(grid, endNode)
						+ ", unit " + CUnit.maybeMeaningfulName(job.ignoreIntersectionsWithThisUnit)));
				return new LinkedList<>();
			}
			if ((this.chain == null) || (nodes == this.chain.length)) {
				this.chain = (this.chain == null) ? new int[256] : Arrays.copyOf(this.chain, nodes * 2);
			}
			this.chain[nodes++] = node;
		}
		final CPathPoint end = !reachedGoal ? null : job.goalMoved ? new CPathPoint(job.goalX, job.goalY) : job.goal;
		// from the start on, the nodes and then the goal; the chain has the last node first
		final int points = nodes + (reachedGoal ? 1 : 0);
		final LinkedList<CPathPoint> path = new LinkedList<>();
		float anchorX = job.startX;
		float anchorY = job.startY;
		final CUnit unit = job.ignoreIntersectionsWithThisUnit;
		if (job.allowSmoothing && (unit != null) && ((unit.getX() != job.startX) || (unit.getY() != job.startY))
				&& (points > 0)) {
			// The unit walked on toward its target while the search waited its turn. The path is smoothed from where
			// it stands now; when the first point cannot be walked to straight from there, it goes back to where the
			// search started.
			final float firstX = (nodes > 0) ? grid.xs[this.chain[nodes - 1] % grid.width] : end.x;
			final float firstY = (nodes > 0) ? grid.ys[this.chain[nodes - 1] / grid.width] : end.y;
			if (segmentClear(job, epoch, unit.getX(), unit.getY(), firstX, firstY)) {
				anchorX = unit.getX();
				anchorY = unit.getY();
			}
			else if (segmentClear(job, epoch, unit.getX(), unit.getY(), job.startX, job.startY)) {
				path.add(new CPathPoint(job.startX, job.startY));
			}
		}
		Direction lastDirection = null;
		for (int i = 0; i < points; i++) {
			final int node = (i < nodes) ? this.chain[nodes - 1 - i] : -1;
			final float x = (node >= 0) ? grid.xs[node % grid.width] : end.x;
			final float y = (node >= 0) ? grid.ys[node / grid.width] : end.y;
			final int nextNode = (i < (nodes - 1)) ? this.chain[nodes - 2 - i] : -1;
			if ((nextNode >= 0) && (grid.direction(nextNode) == 0)) {
				final CWayGatePoint gate = (CWayGatePoint) gatePoint(job, x, y, nextNode);
				path.add(gate);
				anchorX = gate.toX;
				anchorY = gate.toY;
				lastDirection = null;
				continue;
			}
			if (i < (points - 1)) {
				final float nextX = (nextNode >= 0) ? grid.xs[nextNode % grid.width] : end.x;
				final float nextY = (nextNode >= 0) ? grid.ys[nextNode / grid.width] : end.y;
				if (job.allowSmoothing) {
					if ((distance(nextX, nextY, anchorX, anchorY) <= MAX_SMOOTHED_SEGMENT)
							&& segmentClear(job, epoch, anchorX, anchorY, nextX, nextY)) {
						continue;
					}
				}
				else {
					final Direction direction = Direction.of(nextX - x, nextY - y);
					if ((direction != null) && (direction == lastDirection)) {
						lastDirection = direction;
						continue;
					}
					lastDirection = direction;
				}
			}
			path.add((node >= 0) ? new CPathPoint(x, y) : end);
			anchorX = x;
			anchorY = y;
		}
		return path;
	}

	private static CPathPoint pointAt(final SearchGrid grid, final int node) {
		return new CPathPoint(grid.xs[node % grid.width], grid.ys[node / grid.width]);
	}

	/** Whether the job's unit can walk the straight line between two points: the same tests its movement makes. */
	private boolean segmentClear(final PathfindingJob job, final int epoch, final float x0, final float y0,
			final float x1, final float y1) {
		final float dx = x1 - x0;
		final float dy = y1 - y0;
		if (!segmentClearOfTerrain(job, x0, y0, dx, dy)) {
			return false;
		}
		final int steps = Math.max(1, (int) Math.ceil(StrictMath.hypot(dx, dy) / 8));
		if (steps > 2) {
			// with no standing unit near the line, none can stand on a point of it
			final float half = job.collisionSize + (usesFootprint(job.movementType) ? 32f : 0f);
			this.segmentRect.set(Math.min(x0, x1) - half, Math.min(y0, y1) - half, Math.abs(dx) + (2 * half),
					Math.abs(dy) + (2 * half));
			if (!this.worldCollision.intersectsStandingUnitOtherThan(this.segmentRect,
					job.ignoreIntersectionsWithThisUnit,
					(job.besideBlocker != null) ? null : job.ignoreIntersectionsWithThisSecondUnit,
					job.movementType, this.gameTurnTick)) {
				return true;
			}
		}
		if (usesFootprint(job.movementType)) {
			return segmentClearOfFootprints(job, epoch, x0, y0, dx, dy);
		}
		for (int step = 1; step <= steps; step++) {
			final float x = x0 + ((dx * step) / steps);
			final float y = y0 + ((dy * step) / steps);
			if (!isPathableDynamically(job, epoch, x, y)) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Without gaps, as segmentClearOfTerrain, whose crossings of the same line it goes by: with fixed steps a line could
	 * pass the corner of a standing unit's cells between two of them, and the unit was held up on its way round it.
	 */
	private boolean segmentClearOfFootprints(final PathfindingJob job, final int epoch, final float x0, final float y0,
			final float dx, final float dy) {
		float previous = 0f;
		int testedX = Integer.MIN_VALUE;
		int testedY = Integer.MIN_VALUE;
		for (int k = 0; k < this.crossingCount; k++) {
			final float t = this.crossings[k];
			if (t <= previous) {
				continue;
			}
			for (int half = 1; half <= 2; half++) {
				final float at = half == 1 ? (previous + t) / 2 : t;
				final float x = x0 + (dx * at);
				final float y = y0 + (dy * at);
				final int cellX = this.pathingGrid.getFootprintCellX(x, this.footprintCells);
				final int cellY = this.pathingGrid.getFootprintCellY(y, this.footprintCells);
				if ((cellX == testedX) && (cellY == testedY) && (job.besideBlocker == null)) {
					continue;
				}
				if (!isPathableDynamically(job, epoch, x, y)) {
					return false;
				}
				testedX = cellX;
				testedY = cellY;
			}
			previous = t;
		}
		return true;
	}

	/** The unit to the side of which a goal was set stops blocking only close to that goal, so paths lead around it. */
	private static CUnit secondUnitAt(final PathfindingJob job, final float x, final float y) {
		if ((job.besideBlocker != null) && (job.ignoreIntersectionsWithThisSecondUnit == job.besideBlocker)
				&& (StrictMath.hypot(x - job.goalX, y - job.goalY) > BESIDE_GOAL_REACH)) {
			return null;
		}
		return job.ignoreIntersectionsWithThisSecondUnit;
	}

	/**
	 * The ground test of segmentClear, without gaps: the cells under the unit (PathingGrid.getFootprintCells) change
	 * only where its position crosses a cell edge, so the line is tested at every such crossing and once between each
	 * two. Fixed steps missed the corners of cells that stick into the line (diagonal fences, rows of crates and
	 * trees); the unit then walked into one, stopped and searched again.
	 */
	private boolean segmentClearOfTerrain(final PathfindingJob job, final float x0, final float y0, final float dx,
			final float dy) {
		if (!this.pathingGrid.contains(x0 + dx, y0 + dy)) {
			// Nothing stands outside the map; the edges on the way to a far point there would be without number.
			return false;
		}
		final PathingGrid grid = this.pathingGrid;
		final MovementType movementType = job.movementType;
		final float collisionSize = job.collisionSize;
		final float x1 = x0 + dx;
		final float y1 = y0 + dy;
		// The edges of the columns and those of the rows, each in the order the line comes to them.
		final int stepX = (dx < 0f) ? -1 : 1;
		final int stepY = (dy < 0f) ? -1 : 1;
		int cornerX = grid.getCornerX(x0);
		int cornerY = grid.getCornerY(y0);
		int leftX = (dx == 0f) ? 0 : (((grid.getCornerX(x1) - cornerX) * stepX) + 1);
		int leftY = (dy == 0f) ? 0 : (((grid.getCornerY(y1) - cornerY) * stepY) + 1);
		float nextX = 0f;
		float nextY = 0f;
		float previous = 0f;
		this.crossingCount = 0;
		final int cells = PathingGrid.getFootprintCells(collisionSize);
		int testedX = 0;
		int testedY = 0;
		boolean tested = false;
		while (true) {
			while ((nextX <= previous) && (leftX > 0)) {
				nextX = (grid.getWorldXFromCorner(cornerX) - x0) / dx;
				cornerX += stepX;
				leftX--;
			}
			while ((nextY <= previous) && (leftY > 0)) {
				nextY = (grid.getWorldYFromCorner(cornerY) - y0) / dy;
				cornerY += stepY;
				leftY--;
			}
			float t = 1f;
			if ((nextX > previous) && (nextX < t)) {
				t = nextX;
			}
			if ((nextY > previous) && (nextY < t)) {
				t = nextY;
			}
			final float middle = (previous + t) / 2;
			for (int i = 0; i < 2; i++) {
				final float at = (i == 0) ? middle : t;
				final int firstX = grid.getFootprintCellX(x0 + (dx * at), cells);
				final int firstY = grid.getFootprintCellY(y0 + (dy * at), cells);
				if (tested && (firstX == testedX) && (firstY == testedY)) {
					continue;
				}
				if (!grid.isFootprintPathable(firstX, firstY, cells, movementType)) {
					return false;
				}
				tested = true;
				testedX = firstX;
				testedY = firstY;
			}
			if (this.crossingCount == this.crossings.length) {
				this.crossings = Arrays.copyOf(this.crossings, this.crossingCount * 2);
			}
			this.crossings[this.crossingCount++] = t;
			if (t == 1f) {
				return true;
			}
			previous = t;
		}
	}

	/**
	 * Measured: ordered onto ground it cannot stand on, or onto a point other units stand on, the original walks to the
	 * free point nearest the target (around a wall of units if that is where it is). Searching toward the blocked point
	 * itself explored nearly the whole map, or made walls of units cheap to cross so the unit stopped in front of them.
	 * A point counts as free of units when no standing unit's collision square overlaps the mover's; the stricter cell
	 * test the search and the walk make would put the point a cell or two farther out and the unit on a detour to it.
	 */
	private boolean moveGoalToNearest(final PathfindingJob job, final boolean freeOfUnits) {
		float bestX = 0;
		float bestY = 0;
		double bestDistance = Double.MAX_VALUE;
		double bestStartDistance = Double.MAX_VALUE;
		int foundRing = -1;
		final boolean toBuilding = (job.ignoreIntersectionsWithThisSecondUnit != null)
				&& job.ignoreIntersectionsWithThisSecondUnit.isBuilding();
		final float step = job.collisionSize > NEAREST_PATHABLE_FINE_STEP ? NEAREST_PATHABLE_STEP
				: NEAREST_PATHABLE_FINE_STEP;
		final int rings = (int) (NEAREST_PATHABLE_RADIUS / step);
		// Most points of a wide stretch of blocked ground are told by the parts of the map, a byte each.
		Reachability terrain = this.graph.knownReachability(this.pathingGrid, job.movementType, this.footprintCells);
		if (terrain != null) {
			if (this.ringColumns == null) {
				this.ringColumns = new int[(2 * MAX_NEAREST_RINGS) + 1];
				this.ringRows = new int[(2 * MAX_NEAREST_RINGS) + 1];
			}
			for (int i = -rings; (i <= rings) && (terrain != null); i++) {
				final int column = terrain.column(this.pathingGrid, job.goalX + (i * step));
				final int row = terrain.row(this.pathingGrid, job.goalY + (i * step));
				this.ringColumns[i + rings] = column;
				this.ringRows[i + rings] = row;
				if ((column == Reachability.NO_POINT) || (row == Reachability.NO_POINT)) {
					terrain = null;
				}
			}
		}
		for (int ring = 1; ring <= rings; ring++) {
			// a point on the next rings can still be nearer than the corners of this one, its footprint (and so the
			// distance measured) up to half a cell off the point
			if ((foundRing != -1) && (ring > (foundRing + 2))) {
				break;
			}
			for (int i = -ring; i <= ring; i++) {
				// only the points of the ring itself: the whole row on its two sides, the two ends in between
				final int jStep = (Math.abs(i) == ring) ? 1 : (2 * ring);
				for (int j = -ring; j <= ring; j += jStep) {
					if ((terrain != null) && !terrain.open(this.pathingGrid, this.ringColumns[i + rings],
							this.ringRows[j + rings])) {
						continue;
					}
					final float x = job.goalX + (i * step);
					final float y = job.goalY + (j * step);
					// measured from the middle of the unit's footprint: by the point itself, a unit beside a building
					// would be a cell nearer on its south and west sides and always walk round to them
					final double distanceX = this.pathingGrid.getFootprintCenterX(x, job.collisionSize) - job.goalX;
					final double distanceY = this.pathingGrid.getFootprintCenterY(y, job.collisionSize) - job.goalY;
					// toward a building every spot of its first free ring is as near, a corner of it too: the one
					// nearest the start is chosen, so a unit coming diagonally stops at the corner
					// hypot is exact to within an ulp, so a square clearly above the best cannot be nearer
					if (!toBuilding && (((distanceX * distanceX) + (distanceY * distanceY)) > (bestDistance
							* bestDistance * 1.0000001))) {
						continue;
					}
					final double distance = toBuilding ? Math.max(Math.abs(distanceX), Math.abs(distanceY))
							: StrictMath.hypot(distanceX, distanceY);
					if (distance > bestDistance) {
						continue;
					}
					final boolean tie = distance == bestDistance;
					double startDistance = 0;
					if (tie) {
						startDistance = StrictMath.hypot(x - job.startX, y - job.startY);
						if (startDistance >= bestStartDistance) {
							continue;
						}
					}
					if (((terrain != null) || (this.pathingGrid.contains(x, y)
							&& this.pathingGrid.isPathable(x, y, job.movementType, job.collisionSize)))
							// toward a building the spot must be one the walk can stand on: units beside it take a cell
							// footprint, so a gap between two of them that only the collision squares allow is no spot
							&& (!freeOfUnits || !(toBuilding && usesFootprint(job.movementType)
									? !isPathableDynamically(x, y, job.ignoreIntersectionsWithThisUnit,
											job.ignoreIntersectionsWithThisSecondUnit, job.movementType)
									: this.worldCollision.intersectsStandingUnitOtherThan(
											this.tempRect.setCenter(x, y), job.ignoreIntersectionsWithThisUnit,
											job.ignoreIntersectionsWithThisSecondUnit, job.movementType,
											this.gameTurnTick)))) {
						if (!tie) {
							startDistance = StrictMath.hypot(x - job.startX, y - job.startY);
						}
						bestDistance = distance;
						bestStartDistance = startDistance;
						bestX = x;
						bestY = y;
						if (foundRing == -1) {
							foundRing = ring;
						}
					}
				}
			}
		}
		if (foundRing == -1) {
			return false;
		}
		job.goalX = bestX;
		job.goalY = bestY;
		job.goalMoved = true;
		return true;
	}

	/**
	 * Measured: ordered onto a point a unit stands on, the original sends the mover to one of the four pathing cells
	 * straight north, west, east or south of the cell that unit stands in, as many whole cells out as the two collision
	 * sizes together need, the one the fewest cells across and up from where the mover starts (ties: the nearer one as it
	 * would be walked), and stops short of it as of any point it walks to.
	 */
	private boolean moveGoalBesideStandingUnit(final PathfindingJob job) {
		switch (job.movementType) {
		case FOOT:
		case HORSE:
		case HOVER:
		case AMPHIBIOUS:
			break;
		default:
			return false;
		}
		final CUnit[] blocker = new CUnit[1];
		final float goalX = job.goalX;
		final float goalY = job.goalY;
		this.worldCollision.enumUnitsInRect(this.tempRect.setCenter(goalX, goalY), (unit) -> {
			if (blocksBeside(unit, job, null) && !unit.isBuilding() && ((blocker[0] == null) || (StrictMath
					.hypot(unit.getX() - goalX, unit.getY() - goalY) < StrictMath.hypot(blocker[0].getX() - goalX,
							blocker[0].getY() - goalY)))) {
				blocker[0] = unit;
			}
			return false;
		});
		if (blocker[0] == null) {
			return false;
		}
		final float cellX = ((float) Math.floor(blocker[0].getX() / BESIDE_UNIT_CELL) * BESIDE_UNIT_CELL)
				+ (BESIDE_UNIT_CELL / 2);
		final float cellY = ((float) Math.floor(blocker[0].getY() / BESIDE_UNIT_CELL) * BESIDE_UNIT_CELL)
				+ (BESIDE_UNIT_CELL / 2);
		final float distance = BESIDE_UNIT_CELL
				* ((float) Math.floor((job.collisionSize + blocker[0].getUnitType().getCollisionSize())
						/ BESIDE_UNIT_CELL) + 1);
		float bestX = 0;
		float bestY = 0;
		final int startCellX = (int) Math.floor(job.startX / BESIDE_UNIT_CELL);
		final int startCellY = (int) Math.floor(job.startY / BESIDE_UNIT_CELL);
		final boolean moverAligned = isCellAligned(job.collisionSize);
		final boolean blockerAligned = isCellAligned(blocker[0].getUnitType().getCollisionSize());
		// Measured: a mover whose size is a whole number of cells goes north of a target that is not one, whatever its
		// start; between two such sizes, or when the sum reaches an odd number of cells, the side by the east / west
		// wins ties, but an odd number of cells out from a start south of the target further than eight cells away the
		// south side does; a whole-cell target seen by a smaller mover is never approached from north or east (a hero
		// target measured on move orders only).
		final boolean northFirst = moverAligned && !blockerAligned;
		final boolean oddRing = (((int) (distance / BESIDE_UNIT_CELL)) & 1) == 1;
		final boolean noNorthEast = blockerAligned && !moverAligned && !oddRing
				&& (!blocker[0].isHero() || ((job.queueItem != null) && job.queueItem.isMoveOrder()))
				&& ((job.ignoreIntersectionsWithThisUnit == null) || !job.ignoreIntersectionsWithThisUnit.isHero());
		final int startRing = Math.max(Math.abs(startCellX - (int) Math.floor(cellX / BESIDE_UNIT_CELL)),
				Math.abs(startCellY - (int) Math.floor(cellY / BESIDE_UNIT_CELL)));
		// up to nine cells out the round tie is ignored for a start south of the target; from twelve cells out the nearer
		// side by cell centres wins
		final boolean startSouth = (job.startY < cellY) && (startRing <= 10);
		final boolean southFirst = oddRing && (job.startY < cellY) && (startRing > 8);
		final boolean startEast = job.startX > cellX;
		final boolean ignoreRoundTie = oddRing || noNorthEast || startSouth;
		int bestPriority = Integer.MAX_VALUE;
		int bestStartCells = Integer.MAX_VALUE;
		double bestTieDistance = Double.MAX_VALUE;
		int bestRank = Integer.MAX_VALUE;
		for (int pass = 0; (pass < 2) && (bestStartCells == Integer.MAX_VALUE); pass++) {
			// north, west, east, south
			for (int side = 0; side < 4; side++) {
				if (noNorthEast && (pass == 0) && ((side == 0) || (side == 2))) {
					continue;
				}
				final float x = cellX + ((side == 1 ? -1 : side == 2 ? 1 : 0) * distance);
				final float y = cellY + ((side == 0 ? 1 : side == 3 ? -1 : 0) * distance);
				final int priority = (northFirst && (side == 0)) ? 0 : 1;
				final int startCells = Math.abs((int) Math.floor(x / BESIDE_UNIT_CELL) - startCellX)
						+ Math.abs((int) Math.floor(y / BESIDE_UNIT_CELL) - startCellY);
				if ((priority > bestPriority) || ((priority == bestPriority) && (startCells > bestStartCells))
						|| !this.pathingGrid.contains(x, y)
						|| !this.pathingGrid.isPathable(x, y, job.movementType, job.collisionSize)
						|| !isFreeBeside(x, y, job, blocker[0])) {
					continue;
				}
				// equal cell counts: the side nearer by whole-cell centres, a side behind blocked ground counts as farther
				double tieDistance = ignoreRoundTie ? 0
						: StrictMath.hypot(x - ((startCellX * BESIDE_UNIT_CELL) + (BESIDE_UNIT_CELL / 2)),
								y - ((startCellY * BESIDE_UNIT_CELL) + (BESIDE_UNIT_CELL / 2)));
				if (!straightLineWalkable(job, x, y)) {
					tieDistance += 1e6;
				}
				final int rank = southFirst ? (side == 3 ? 0 : 1 + side)
						: besideSideRank(side, oddRing, noNorthEast, startSouth, startEast);
				if ((priority < bestPriority) || (startCells < bestStartCells)
						|| (tieDistance < (bestTieDistance - 1e-3))
						|| ((tieDistance <= (bestTieDistance + 1e-3)) && (rank < bestRank))) {
					bestPriority = priority;
					bestStartCells = startCells;
					bestTieDistance = tieDistance;
					bestRank = rank;
					bestX = x;
					bestY = y;
				}
			}
		}
		if (bestStartCells == Integer.MAX_VALUE) {
			return false;
		}
		job.goalX = bestX;
		job.goalY = bestY;
		job.goalMoved = true;
		job.goalBesideUnit = true;
		if (job.ignoreIntersectionsWithThisSecondUnit == null) {
			// its square reaches over the side cells the original counts as free
			job.ignoreIntersectionsWithThisSecondUnit = blocker[0];
			job.besideBlocker = blocker[0];
		}
		return true;
	}

	private static boolean isCellAligned(final float collisionSize) {
		return (collisionSize > 0) && ((collisionSize % BESIDE_UNIT_CELL) == 0);
	}

	/** Order among sides tied on cells and distance: lower wins. Sides are north, west, east, south. */
	private static int besideSideRank(final int side, final boolean oddRing, final boolean noNorthEast,
			final boolean startSouth, final boolean startEast) {
		if (noNorthEast) {
			return startEast ? (side == 3 ? 0 : 1) : (side == 1 ? 0 : 1);
		}
		if (oddRing || startSouth) {
			return (side == 1) || (side == 2) ? side : 4 + side;
		}
		return side;
	}

	private boolean straightLineWalkable(final PathfindingJob job, final float x, final float y) {
		final float length = (float) StrictMath.hypot(x - job.startX, y - job.startY);
		final int steps = (int) Math.ceil(length / (BESIDE_UNIT_CELL / 2));
		for (int step = 1; step < steps; step++) {
			final float px = job.startX + (((x - job.startX) * step) / steps);
			final float py = job.startY + (((y - job.startY) * step) / steps);
			if (!this.pathingGrid.contains(px, py)
					|| !this.pathingGrid.isPathable(px, py, job.movementType, job.collisionSize)) {
				return false;
			}
		}
		return true;
	}

	private boolean isFreeBeside(final float x, final float y, final PathfindingJob job, final CUnit blocker) {
		final boolean[] taken = new boolean[1];
		this.worldCollision.enumUnitsInRect(this.tempRect.setCenter(x, y), (unit) -> {
			taken[0] = blocksBeside(unit, job, blocker);
			return taken[0];
		});
		return !taken[0];
	}

	private boolean blocksBeside(final CUnit unit, final PathfindingJob job, final CUnit blocker) {
		return (unit != job.ignoreIntersectionsWithThisUnit) && (unit != job.ignoreIntersectionsWithThisSecondUnit)
				&& (unit != blocker) && !unit.isNoUnitCollision() && !unit.isWalking(this.gameTurnTick)
				&& (unit.getMovementType() != MovementType.FLY)
				&& (unit.getMovementType() != MovementType.FOOT_NO_COLLISION);
	}

	public static final class PathfindingJob {
		private final CUnit ignoreIntersectionsWithThisUnit;
		private CUnit ignoreIntersectionsWithThisSecondUnit;
		private final float startX;
		private final float startY;
		private final CPathPoint goal;
		private final MovementType movementType;
		private final float collisionSize;
		private final boolean allowSmoothing;
		private final CBehaviorMove queueItem;
		private boolean jobStarted;
		private boolean humanOrder;
		private boolean preempted;
		PathingProfile.Job profile;
		float enclosedGoalRadius;
		private int queuedTick;
		private int turn;
		public float goalY;
		public float goalX;
		public float weightForHittingWalls;
		/** Steps through ground the unit cannot cross keep the full weight where those through units have a small one. */
		boolean groundIsWall;
		boolean onlyFreeWays;
		int iterationLimit;
		boolean limitExtended;
		boolean metScriptedTerrain;
		double straightCells;
		boolean shortSearch;
		float bestEndX;
		float bestEndY;
		boolean goalMoved;
		boolean goalBesideUnit;
		CUnit besideBlocker;
		boolean goalOutOfReach;
		boolean goalOnBlockedGround;
		boolean goalNodesBlocked;
		/** Set when the search that kept to a chain of clusters found no way in it: it then goes by the whole map. */
		boolean regionOff;
		/** What is left to pay for steps through units from each point near a goal they have taken, null for nothing. */
		double[] ringCosts;
		/** The same from anywhere else. */
		@SavedDefault("0")
		double ringCost;
		@SavedDefault("0")
		int ringMinX;
		@SavedDefault("0")
		int ringMinY;
		/** Set when only units that are held up on their way themselves close the way: it then leads through them. */
		boolean throughHeldUp;
		boolean metHeldUp;
		/** Set when the unit can step on none of the points round it. */
		boolean startClosed;
		/** Set when the ground does not join start and goal, but the gates do. */
		boolean throughGates;
		/** How often the search has begun. */
		int beginnings;
		/** What finding the chain of clusters took, in nodes. */
		int regionNodes;
		/** The open gates the search may take, null for none. */
		WayGateEdges wayGates;
		int bestCell;
		float bestDistance;
		double bestGLimit;
		boolean nearSideDecided;
		int nearSideCell;
		float nearSideDistance;
		boolean nearSideStays;
		SearchGrid searchGrid;
		GridMapping gridMapping;
		int startGridMinX;
		int startGridMinY;
		int startGridMaxX;
		int startGridMaxY;

		public PathfindingJob(final CUnit ignoreIntersectionsWithThisUnit,
				final CUnit ignoreIntersectionsWithThisSecondUnit, final float startX, final float startY,
				final CPathPoint goal, final PathingGrid.MovementType movementType, final float collisionSize,
				final boolean allowSmoothing, final CBehaviorMove queueItem) {
			this.ignoreIntersectionsWithThisUnit = ignoreIntersectionsWithThisUnit;
			this.ignoreIntersectionsWithThisSecondUnit = ignoreIntersectionsWithThisSecondUnit;
			this.startX = startX;
			this.startY = startY;
			this.goal = goal;
			this.movementType = movementType;
			this.collisionSize = collisionSize;
			this.allowSmoothing = allowSmoothing;
			this.queueItem = queueItem;
			this.jobStarted = false;
		}

		double costThroughRing(final int gridX, final int gridY) {
			if (this.ringCosts == null) {
				return 0;
			}
			final int column = gridX - this.ringMinX;
			final int row = gridY - this.ringMinY;
			return ((column < 0) || (row < 0) || (column >= RING_SIZE) || (row >= RING_SIZE)) ? this.ringCost
					: this.ringCosts[(row * RING_SIZE) + column];
		}

		public CUnit getIgnoreIntersectionsWithThisUnit() {
			return this.ignoreIntersectionsWithThisUnit;
		}

		public float getStartX() {
			return this.startX;
		}

		public float getStartY() {
			return this.startY;
		}

		public int getTurn() {
			return this.turn;
		}

		/** Whether a human player's order interrupts the search: a computer player's one, once. */
		private boolean givesWayToHumans() {
			return this.jobStarted && !this.humanOrder && !this.preempted;
		}

		public boolean isJobStarted() {
			return this.jobStarted;
		}
	}
}
