package com.etheller.warsmash.parsers.jass.ai;

import java.util.Arrays;
import java.util.BitSet;

import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;

/**
 * How far a ground unit has to walk from the computer player's town to a place. One search through the pathing cells
 * runs outward from the town; a question carries it on as far as the place asked about, and between questions a few
 * cells per game step are settled ahead (warm), so that a question seldom finds work left to do and no game step pays
 * for a whole map. The terrain is read again after a while, as trees fall and buildings rise: the new search is
 * made ahead in the background and takes over when it is complete.
 */
final class AIWalking {
	static final float CELL = 32f;
	/** dx, dy and the cells a step passes through, which all have to be open. */
	private static final int[][] STEPS = { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 }, { 1, 1, 1, 0, 0, 1 },
			{ 1, -1, 1, 0, 0, -1 }, { -1, 1, -1, 0, 0, 1 }, { -1, -1, -1, 0, 0, -1 }, { 2, 1, 1, 0, 1, 1 },
			{ 2, -1, 1, 0, 1, -1 }, { -2, 1, -1, 0, -1, 1 }, { -2, -1, -1, 0, -1, -1 }, { 1, 2, 0, 1, 1, 1 },
			{ 1, -2, 0, -1, 1, -1 }, { -1, 2, 0, 1, -1, 1 }, { -1, -2, 0, -1, -1, -1 } };
	/** The first steps pass through no other cell. */
	private static final int STRAIGHT_STEPS = 4;
	private static final float[] STEP_COSTS = new float[STEPS.length];
	private static final int[] STEP_COLUMNS = new int[STEPS.length];
	private static final int[] STEP_ROWS = new int[STEPS.length];
	static {
		for (int i = 0; i < STEPS.length; i++) {
			STEP_COLUMNS[i] = STEPS[i][0];
			STEP_ROWS[i] = STEPS[i][1];
			STEP_COSTS[i] = CELL * (float) StrictMath.hypot(STEPS[i][0], STEPS[i][1]);
		}
	}
	private static final int START = 31;
	private static final int SETTLED = 32;
	static final int NEAREST_OPEN_CELLS = 3;
	/** Cells settled between two looks for a way to a building. */
	private static final int BESIDE_CELLS = 500;
	/** A place shut in with no more open cells than this is found cut off without searching the rest of the map. */
	private static final int POCKET_CELLS = 4000;
	/** A town stands on blocked cells, the walk starts at the open cell nearest its centre. */
	static final int HOME_OPEN_CELLS = 8;

	/** A town that moved less than this has the same walking distances for every purpose of the computer player. */
	static final float HOME_SLACK = 256f;
	private static final int REFRESH_TICKS = (int) (60f / WarsmashConstants.SIMULATION_STEP_TIME);
	/** Cells one background step settles, and how many game steps lie between the steps of one computer player. */
	private static final int WARM_CELLS = 1000;
	private static final int WARM_PERIOD = 4;
	/** The first search is made ahead from this step on (a computer player later for each player index, so that they do not start together), and a refresh this long before the old search is due. */
	private static final int WARM_START_TICKS = 600;
	private static final int WARM_LEAD_TICKS = 400;
	/** The first slices of a search are small (the code is not yet compiled), growing by this much up to {@link #WARM_CELLS}. */
	private static final int WARM_RAMP = 100;
	/** Before the first search starts, cells of a throwaway search that make the code hot, and the cells cleaned per step after it. */
	private static final int BURN_CELLS = 24000;
	private static final int BURN_SLICE = 250;
	private static final int CLEAN_CELLS = 100000;
	/** Searches from other places that are kept, so that looks round one town after another do not begin each anew. */
	private static final int ELSEWHERE_SEARCHES = 3;

	private final PathingGrid grid;
	private float homeX;
	private float homeY;
	private final int width;
	private final int height;
	private int builtTick;
	/** The overlay version when the search began; what changed after it is in the grid's change log. */
	private int builtVersion;
	private int startCell;
	/** The last step a question was asked in; a search nobody asks for is not refreshed. */
	private int askedTick;
	private int slices;
	/** Cells before this index hold the unreached state, the rest may still hold a finished search. */
	private int cleanFrom;
	/** The first and the last cell the search has reached; the arrays hold nothing outside them. */
	private int lowest;
	private int highest;
	private int burnLeft;
	/** By cell; the distance of a settled cell has its sign bit set, so that every later way to it is no nearer. */
	@SavedTransient
	private float[] distances;
	@SavedTransient
	private Heap heap;
	/**
	 * What a save keeps of the search, only there while one is written or read: per cell the step it was reached by
	 * ({@link #STEPS} index plus one, {@link #START} for the first cell) and whether it is final, and the cells still
	 * to go on from. The distances follow from the steps.
	 */
	private byte[] savedCells;
	private float[] savedCosts;
	private int[] savedHeap;
	/** The next in the row of searches from other places, the last one asked for first (see {@link #elsewhere}). */
	private AIWalking older;
	/** Set until the first question: the arrays still hold the search before (see {@link #startOver}). */
	private boolean waiting;
	/** The cells looked at for a pocket, kept from one question to the next. */
	@SavedTransient
	private int[] pocket;
	@SavedTransient
	private BitSet seen;

	/** The search from another place that was asked for before this one, or null. */
	AIWalking older() {
		return this.older;
	}

	private AIWalking(final PathingGrid grid, final float homeX, final float homeY, final int tick,
			final AIWalking previous) {
		this.grid = grid;
		this.homeX = homeX;
		this.homeY = homeY;
		this.builtTick = tick;
		this.askedTick = tick;
		this.width = grid.getWidth();
		this.height = grid.getHeight();
		final boolean reuse = (previous != null) && (previous.grid == grid)
				&& (previous.distances.length == (this.width * this.height));
		this.distances = reuse ? previous.distances : new float[this.width * this.height];
		final int from = reuse ? Math.max(previous.cleanFrom, previous.lowest) : 0;
		final int to = reuse ? Math.max(from, previous.highest + 1) : this.distances.length;
		Arrays.fill(this.distances, from, to, Float.MAX_VALUE);
		this.heap = reuse ? previous.heap : new Heap(heapCapacity(this.width, this.height));
		this.builtVersion = grid.getOverlayVersion();
		begin();
	}

	private void begin() {
		this.heap.size = 0;
		final int start = nearestOpen(this.grid.getCellX(this.homeX), this.grid.getCellY(this.homeY), HOME_OPEN_CELLS);
		this.startCell = start;
		this.lowest = Math.max(start, 0);
		this.highest = start;
		if (start >= 0) {
			this.distances[start] = 0;
			this.heap.push(0, start);
		}
	}

	/** Arrays for a search that is not yet wanted; they are made clean and hot ahead of it (see {@link #prepare}). */
	private AIWalking(final PathingGrid grid, final int tick) {
		this.grid = grid;
		this.builtTick = tick;
		this.askedTick = tick;
		this.width = grid.getWidth();
		this.height = grid.getHeight();
		this.distances = new float[this.width * this.height];
		this.highest = this.distances.length - 1;
		this.heap = new Heap(heapCapacity(this.width, this.height));
	}

	/**
	 * Makes this the search from another place or of the changed terrain. The work is left for the first question, as
	 * most of the looks round a town find nobody to ask about.
	 */
	private void startOver(final float x, final float y, final int tick) {
		this.homeX = x;
		this.homeY = y;
		this.builtTick = tick;
		this.builtVersion = this.grid.getOverlayVersion();
		this.waiting = true;
	}

	private void beginIfWaiting() {
		if (this.waiting) {
			this.waiting = false;
			if (this.highest >= 0) {
				Arrays.fill(this.distances, this.lowest, this.highest + 1, Float.MAX_VALUE);
			}
			begin();
		}
	}

	private static int heapCapacity(final int width, final int height) {
		return Math.max(1024, 8 * (width + height));
	}

	void beginSave() {
		final float[] distances = this.distances;
		final byte[] cells = new byte[distances.length];
		for (int cell = this.lowest; cell <= this.highest; cell++) {
			if (distances[cell] != Float.MAX_VALUE) {
				cells[cell] = (byte) (isSettled(cell) ? stepTo(cell) | SETTLED : stepTo(cell));
			}
		}
		this.savedCells = cells;
		this.savedCosts = new float[this.heap.size];
		this.savedHeap = new int[this.heap.size];
		for (int i = 0; i < this.heap.size; i++) {
			this.savedCosts[i] = Float.intBitsToFloat((int) (this.heap.entries[i] >>> 32));
			this.savedHeap[i] = (int) this.heap.entries[i];
		}
	}

	void endSave() {
		this.savedCells = null;
		this.savedCosts = null;
		this.savedHeap = null;
	}

	/** The step that gave the cell its distance: from a final cell exactly that much nearer. */
	private int stepTo(final int cell) {
		final int x = cell % this.width;
		final int y = cell / this.width;
		for (int i = 0; i < STEPS.length; i++) {
			final int fromX = x - STEPS[i][0];
			final int fromY = y - STEPS[i][1];
			if ((fromX >= 0) && (fromY >= 0) && (fromX < this.width) && (fromY < this.height)) {
				final int from = (fromY * this.width) + fromX;
				if (isSettled(from) && ((STEP_COSTS[i] - this.distances[from]) == Math.abs(this.distances[cell]))) {
					return i + 1;
				}
			}
		}
		return START;
	}

	/** Whether the save held this search; those of 0.6.29 have none of what {@link #finishLoad} reads. */
	boolean isPacked() {
		return this.savedCells != null;
	}

	void finishLoad() {
		final byte[] cells = this.savedCells;
		this.distances = new float[cells.length];
		Arrays.fill(this.distances, Float.MAX_VALUE);
		int[] way = new int[256];
		for (int i = 0; i < cells.length; i++) {
			int length = 0;
			int cell = i;
			while ((cells[cell] != 0) && (this.distances[cell] == Float.MAX_VALUE)) {
				final int step = cells[cell] & START;
				if (step == START) {
					this.distances[cell] = 0;
					break;
				}
				if (length == way.length) {
					way = Arrays.copyOf(way, length * 2);
				}
				way[length++] = cell;
				cell -= (STEPS[step - 1][1] * this.width) + STEPS[step - 1][0];
			}
			while (length > 0) {
				final int next = way[--length];
				this.distances[next] = this.distances[cell] + STEP_COSTS[(cells[next] & START) - 1];
				cell = next;
			}
		}
		for (int i = 0; i < cells.length; i++) {
			if ((cells[i] & SETTLED) != 0) {
				this.distances[i] = -this.distances[i];
			}
		}
		this.heap = new Heap(Math.max(heapCapacity(this.width, this.height), this.savedHeap.length));
		for (int i = 0; i < this.savedHeap.length; i++) {
			this.heap.entries[i] = ((long) Float.floatToRawIntBits(this.savedCosts[i]) << 32) | this.savedHeap[i];
		}
		this.heap.size = this.savedHeap.length;
		endSave();
	}

	private boolean near(final float x, final float y) {
		return (Math.abs(this.homeX - x) <= HOME_SLACK) && (Math.abs(this.homeY - y) <= HOME_SLACK);
	}

	private boolean complete() {
		return this.heap.size == 0;
	}

	/** The search made ahead takes the place of the one in use. */
	private static void takeOver(final AIController ai, final AIWalking next) {
		ai.walkingSpare = ai.walking;
		ai.walking = next;
		ai.walkingNext = null;
	}

	/** Arrays of a search nobody uses any more, or new ones. */
	private static AIWalking spare(final AIController ai, final PathingGrid grid) {
		final AIWalking spare = ai.walkingSpare;
		ai.walkingSpare = null;
		return (spare != null) && (spare.grid == grid) ? spare : null;
	}

	static AIWalking of(final AIController ai, final float homeX, final float homeY) {
		final PathingGrid grid = ai.simulation.getPathingGrid();
		final int tick = ai.simulation.getGameTurnTick();
		if (isElsewhere(ai, homeX, homeY)) {
			return elsewhere(ai, grid, homeX, homeY, tick);
		}
		ai.walkingAsked = true;
		AIWalking walking = ai.walking;
		final AIWalking next = ai.walkingNext;
		if ((next != null) && (next.grid == grid) && next.near(homeX, homeY)
				&& ((walking == null) || (walking.grid != grid) || !walking.near(homeX, homeY)
						|| (((tick - walking.builtTick) > REFRESH_TICKS) && next.complete()))) {
			takeOver(ai, next);
			walking = next;
		}
		if ((walking == null) || (walking.grid != grid) || !walking.near(homeX, homeY)
				|| ((tick - walking.builtTick) > (2 * REFRESH_TICKS))) {
			if ((walking != null) && (walking.grid == grid) && walking.revalidate(tick, homeX, homeY)) {
				walking.askedTick = tick;
				return walking;
			}
			final AIWalking spare = spare(ai, grid);
			ai.walking = new AIWalking(grid, homeX, homeY, tick, spare != null ? spare : walking);
			if (spare != null) {
				ai.walkingSpare = walking;
			}
			walking = ai.walking;
		}
		walking.askedTick = tick;
		return walking;
	}

	private static boolean isElsewhere(final AIController ai, final float x, final float y) {
		final AICaptain captain = ai.attackCaptain;
		return captain.isHomeSet() && ((Math.abs(captain.getHomeX() - x) > HOME_SLACK)
				|| (Math.abs(captain.getHomeY() - y) > HOME_SLACK));
	}

	/**
	 * A search from a town hall and the like must not take the place of the one from the captain's home, which is made
	 * ahead over many steps. It is kept until something is built or felled.
	 */
	private static AIWalking elsewhere(final AIController ai, final PathingGrid grid, final float x, final float y,
			final int tick) {
		final AIWalking last = ai.walkingElsewhere;
		if ((last != null) && (last.grid != grid)) {
			ai.walkingElsewhere = null;
		}
		else if ((last != null) && last.near(x, y) && (last.builtVersion == grid.getOverlayVersion())) {
			return last;
		}
		AIWalking free = null;
		AIWalking beforeFree = null;
		AIWalking before = null;
		int kept = 0;
		for (AIWalking walking = ai.walkingElsewhere; walking != null; walking = walking.older) {
			final boolean stands = !walking.waiting && (walking.builtVersion == grid.getOverlayVersion());
			if (stands && (walking.homeX == x) && (walking.homeY == y)) {
				first(ai, walking, before);
				return walking;
			}
			if (!stands) {
				free = walking;
				beforeFree = before;
			}
			kept++;
			if ((walking.older == null) && (free == null) && (kept >= ELSEWHERE_SEARCHES)) {
				free = walking;
				beforeFree = before;
			}
			before = walking;
		}
		if (free == null) {
			free = new AIWalking(grid, x, y, tick, null);
			free.older = ai.walkingElsewhere;
			ai.walkingElsewhere = free;
		}
		else {
			free.startOver(x, y, tick);
			first(ai, free, beforeFree);
		}
		return free;
	}

	/** Puts a search at the head of the row it stands in behind another, or already at the head when before is null. */
	private static void first(final AIController ai, final AIWalking walking, final AIWalking before) {
		if (before != null) {
			before.older = walking.older;
			walking.older = ai.walkingElsewhere;
			ai.walkingElsewhere = walking;
		}
	}

	/**
	 * Called every game step of a computer player: settles a few cells of the search ahead of the questions, and
	 * starts the search that will replace the one in use when the town has moved or the terrain is due to be read again.
	 */
	static void warm(final AIController ai) {
		if (((ai.ticks + ai.playerIndex) % WARM_PERIOD) != 0) {
			return;
		}
		final PathingGrid grid = ai.simulation.getPathingGrid();
		if (grid == null) {
			return;
		}
		prepare(ai, grid);
		if (((ai.ticks < (WARM_START_TICKS + (20 * ai.playerIndex))) && !ai.walkingAsked)
				|| !ai.attackCaptain.isHomeSet()) {
			return;
		}
		final int tick = ai.simulation.getGameTurnTick();
		final float homeX = ai.attackCaptain.getHomeX();
		final float homeY = ai.attackCaptain.getHomeY();
		final AIWalking walking = ai.walking;
		final AIWalking next = ai.walkingNext;
		if ((walking == null) || (walking.grid != grid)) {
			ai.walking = new AIWalking(grid, homeX, homeY, tick, spare(ai, grid));
			ai.walking.settle(ai.walking.nextSlice());
		}
		else if ((next != null) && (next.grid == grid)) {
			next.settle(next.nextSlice());
			if (next.complete() && next.near(homeX, homeY)
					&& (!walking.near(homeX, homeY) || ((tick - walking.builtTick) > REFRESH_TICKS))) {
				takeOver(ai, next);
			}
		}
		else if (!walking.near(homeX, homeY) || (((tick - walking.builtTick) >= (REFRESH_TICKS - WARM_LEAD_TICKS))
				&& ((tick - walking.askedTick) < (2 * REFRESH_TICKS)))) {
			if (walking.revalidate(tick, homeX, homeY)) {
				return;
			}
			ai.walkingNext = new AIWalking(grid, homeX, homeY, tick, spare(ai, grid));
			ai.walkingNext.settle(ai.walkingNext.nextSlice());
		}
		else if (!walking.complete()) {
			walking.settle(walking.nextSlice());
		}
	}

	private int nextSlice() {
		this.slices++;
		return Math.min(WARM_CELLS, WARM_RAMP * this.slices);
	}

	/**
	 * Keeps arrays ready for the next search, a little each step: made and cleaned, for the first search also run through
	 * a few thousand cells of a throwaway search so that the code is compiled by the time it counts. A retired search's
	 * arrays are cleaned the same way.
	 */
	private static void prepare(final AIController ai, final PathingGrid grid) {
		AIWalking spare = ai.walkingSpare;
		if (spare == null) {
			if (ai.walkingNext == null) {
				ai.walkingSpare = new AIWalking(grid, ai.simulation.getGameTurnTick());
				ai.walkingSpare.burnLeft = (ai.walking == null) ? -1 : 0;
			}
			return;
		}
		if (spare.grid != grid) {
			ai.walkingSpare = null;
			return;
		}
		if (spare.burnLeft > 0) {
			spare.ensureFresh();
			final int cells = Math.min(BURN_SLICE, spare.burnLeft);
			spare.settle(cells);
			spare.burnLeft = spare.heap.size == 0 ? 0 : spare.burnLeft - cells;
			spare.cleanFrom = 0;
		}
		else if (spare.cleanFrom < spare.distances.length) {
			final int end = Math.min(spare.distances.length, spare.cleanFrom + CLEAN_CELLS);
			Arrays.fill(spare.distances, spare.cleanFrom, end, Float.MAX_VALUE);
			spare.cleanFrom = end;
			spare.heap.size = 0;
		}
		else if (spare.burnLeft < 0) {
			spare.burnLeft = spare.seedBurn();
		}
	}

	/** Starts a throwaway search at an open cell of the map's middle parts, if there is one. @return its cell budget */
	private int seedBurn() {
		// The middle of the map, then its four inner corners (in quarters).
		final int[] quarters = { 2, 2, 1, 1, 3, 1, 1, 3, 3, 3 };
		for (int i = 0; i < quarters.length; i += 2) {
			final int start = nearestOpen((this.width * quarters[i]) / 4, (this.height * quarters[i + 1]) / 4,
					HOME_OPEN_CELLS);
			if (start >= 0) {
				this.distances[start] = 0;
				this.heap.push(0, start);
				this.cleanFrom = 0;
				return BURN_CELLS;
			}
		}
		return 0;
	}

	private boolean open(final int cx, final int cy) {
		return (cx >= 0) && (cy >= 0) && (cx < this.width) && (cy < this.height)
				&& ((this.grid.getCellPathing(cx, cy) & PathingFlags.UNWALKABLE) == 0);
	}

	/**
	 * Whether the step from a cell two or more from the edge is free, with the overlay already read up to date
	 * ({@link #ensureFresh}).
	 */
	private boolean isOpenStep(final int cell, final int neighbor, final int stepIndex) {
		if (!openInside(neighbor)) {
			return false;
		}
		if (stepIndex < STRAIGHT_STEPS) {
			return true;
		}
		final int[] step = STEPS[stepIndex];
		return openInside(cell + (step[3] * this.width) + step[2]) && openInside(cell + (step[5] * this.width) + step[4]);
	}

	private boolean openInside(final int cell) {
		return (this.grid.getCellPathingInside(cell) & PathingFlags.UNWALKABLE) == 0;
	}

	/** The grid lays its overlay down again on the first read after a removal: once here, not at every cell. */
	private void ensureFresh() {
		if ((this.width > 0) && (this.height > 0)) {
			this.grid.getCellPathing(0, 0);
		}
	}

	private boolean isSettled(final int cell) {
		return Float.floatToRawIntBits(this.distances[cell]) < 0;
	}

	/** Carries the search on until the cell is final or nothing is left to reach. */
	private void advanceTo(final int target) {
		ensureFresh();
		while (!isSettled(target) && settleNext()) {
			// next cell
		}
	}

	/**
	 * A search from another place than the town, made in the arrays kept ready for the town's next one. It goes no
	 * farther than the limit and has to be given back with {@link #giveBack}.
	 */
	static AIWalking borrow(final AIController ai, final float x, final float y) {
		final PathingGrid grid = ai.simulation.getPathingGrid();
		final AIWalking spare = spare(ai, grid);
		final AIWalking walking = new AIWalking(grid, x, y, ai.simulation.getGameTurnTick(), spare);
		walking.burnLeft = (spare != null) && (spare.burnLeft != 0) ? -1 : 0;
		return walking;
	}

	/** Cleans the cells a search up to the limit can have reached. */
	static void giveBack(final AIController ai, final AIWalking walking, final float limit) {
		if (walking.startCell >= 0) {
			final int reach = (int) (limit / CELL) + 3;
			final int x = walking.startCell % walking.width;
			final int y = walking.startCell / walking.width;
			final int from = Math.max(0, x - reach);
			final int to = Math.min(walking.width, x + reach + 1);
			for (int row = Math.max(0, y - reach); row <= Math.min(walking.height - 1, y + reach); row++) {
				final int line = row * walking.width;
				Arrays.fill(walking.distances, line + from, line + to, Float.MAX_VALUE);
			}
		}
		walking.heap.size = 0;
		walking.cleanFrom = walking.distances.length;
		ai.walkingSpare = walking;
	}

	/** @return the walking distance as {@link #distanceTo(float, float)}, or -1 where it is longer than the limit */
	float distanceWithin(final float x, final float y, final float limit) {
		final int cell = nearestOpen(this.grid.getCellX(x), this.grid.getCellY(y), NEAREST_OPEN_CELLS);
		if (cell < 0) {
			return -1;
		}
		ensureFresh();
		while (!isSettled(cell) && (this.heap.size > 0) && (this.heap.topCost() <= limit)) {
			settleNext();
		}
		return isSettled(cell) ? -this.distances[cell] : -1;
	}

	/** Carries the search on by up to the number of cells. */
	private void settle(final int cells) {
		ensureFresh();
		for (int i = 0; (i < cells) && settleNext(); i++) {
			// next cell
		}
	}

	/** @return false when nothing is left to reach */
	private boolean settleNext() {
		final float[] distances = this.distances;
		final Heap heap = this.heap;
		final int width = this.width;
		while (heap.size > 0) {
			final float cost = heap.topCost();
			final int cell = heap.pop();
			if (cost > distances[cell]) {
				continue;
			}
			distances[cell] = -cost;
			final int x = cell % width;
			final int y = cell / width;
			// Two cells from the edge every cell a step looks at is inside the map.
			final boolean inside = (x >= 2) && (y >= 2) && (x < (width - 2)) && (y < (this.height - 2));
			if (inside) {
				for (int stepIndex = 0; stepIndex < STEPS.length; stepIndex++) {
					final int neighbor = cell + (STEP_ROWS[stepIndex] * width) + STEP_COLUMNS[stepIndex];
					// A cell already reached as near is no change, however the rest of the step reads.
					final float next = cost + STEP_COSTS[stepIndex];
					if ((next < distances[neighbor]) && isOpenStep(cell, neighbor, stepIndex)) {
						distances[neighbor] = next;
						if (neighbor < this.lowest) {
							this.lowest = neighbor;
						}
						else if (neighbor > this.highest) {
							this.highest = neighbor;
						}
						heap.push(next, neighbor);
					}
				}
				return true;
			}
			for (int stepIndex = 0; stepIndex < STEPS.length; stepIndex++) {
				final int[] step = STEPS[stepIndex];
				final int nx = x + step[0];
				final int ny = y + step[1];
				if ((nx < 0) || (ny < 0) || (nx >= width) || (ny >= this.height)) {
					continue;
				}
				final float next = cost + STEP_COSTS[stepIndex];
				final int neighbor = (ny * width) + nx;
				// A cell already reached as near is no change, however the rest of the step reads.
				if (next >= distances[neighbor]) {
					continue;
				}
				if (!open(nx, ny)) {
					continue;
				}
				boolean clear = true;
				for (int i = 2; (i < step.length) && clear; i += 2) {
					clear = open(x + step[i], y + step[i + 1]);
				}
				if (!clear) {
					continue;
				}
				distances[neighbor] = next;
				if (neighbor < this.lowest) {
					this.lowest = neighbor;
				}
				else if (neighbor > this.highest) {
					this.highest = neighbor;
				}
				heap.push(next, neighbor);
			}
			return true;
		}
		return false;
	}

	/**
	 * A finished search stands, as if made again at this step, when nothing in the grid has changed since it began and
	 * the town's open cell is the same. (A change anywhere near the town, a building or a felled tree, shifts the
	 * distances of the cells behind it, so any change makes the search new.)
	 */
	private boolean revalidate(final int tick, final float homeX, final float homeY) {
		if (!complete() || (this.grid.getOverlayVersion() != this.builtVersion)
				|| (nearestOpen(this.grid.getCellX(homeX), this.grid.getCellY(homeY), HOME_OPEN_CELLS) != this.startCell)) {
			return false;
		}
		this.builtTick = tick;
		this.homeX = homeX;
		this.homeY = homeY;
		return true;
	}

	private int nearestOpen(final int cx, final int cy, final int radius) {
		int best = -1;
		int bestDistance = Integer.MAX_VALUE;
		for (int dy = -radius; dy <= radius; dy++) {
			for (int dx = -radius; dx <= radius; dx++) {
				final int d = (dx * dx) + (dy * dy);
				if ((d < bestDistance) && open(cx + dx, cy + dy)) {
					bestDistance = d;
					best = ((cy + dy) * this.width) + cx + dx;
				}
			}
		}
		return best;
	}

	/**
	 * @return the walking distance to the open cell nearest the place, or -1 where no way leads there
	 */
	float distanceTo(final float x, final float y) {
		return distanceTo(x, y, NEAREST_OPEN_CELLS);
	}

	/** @return the same for the open cell nearest the place within radius cells; 0 asks for the place's own cell */
	float distanceTo(final float x, final float y, final int radius) {
		beginIfWaiting();
		final int cell = nearestOpen(this.grid.getCellX(x), this.grid.getCellY(y), radius);
		if (cell < 0) {
			return -1;
		}
		if (!isSettled(cell) && isShutIn(cell)) {
			return -1;
		}
		advanceTo(cell);
		return isSettled(cell) ? -this.distances[cell] : -1;
	}

	/**
	 * Whether the open cell lies in a small pocket the search has not come to, and so never will. Without this a unit on
	 * a ledge beside the town would cost a search of the whole map.
	 */
	private boolean isShutIn(final int cell) {
		if (complete()) {
			return true;
		}
		ensureFresh();
		if (this.pocket == null) {
			this.pocket = new int[POCKET_CELLS];
			this.seen = new BitSet(this.distances.length);
		}
		final int[] pocket = this.pocket;
		final BitSet seen = this.seen;
		seen.clear();
		pocket[0] = cell;
		seen.set(cell);
		int found = 1;
		for (int i = 0; i < found; i++) {
			if (this.distances[pocket[i]] != Float.MAX_VALUE) {
				return false;
			}
			final int x = pocket[i] % this.width;
			final int y = pocket[i] / this.width;
			// A diagonal step needs both cells beside it open, so the four straight ones reach every cell.
			for (int side = 0; side < 4; side++) {
				final int nx = x + STEPS[side][0];
				final int ny = y + STEPS[side][1];
				final int neighbor = (ny * this.width) + nx;
				if (!open(nx, ny) || seen.get(neighbor)) {
					continue;
				}
				if (found == POCKET_CELLS) {
					return false;
				}
				seen.set(neighbor);
				pocket[found++] = neighbor;
			}
		}
		return true;
	}

	/**
	 * @return the walking distance to the nearest cell within so many cells of the place on each axis, for a place in the
	 *         middle of a building that may have ground on one side only, or -1 where no way leads there
	 */
	float distanceBeside(final float x, final float y, final int cells) {
		beginIfWaiting();
		final int cx = this.grid.getCellX(x);
		final int cy = this.grid.getCellY(y);
		while (true) {
			// Cells are settled from near to far, so the nearest is among the first ones settled there.
			float best = -1;
			for (int ny = Math.max(cy - cells, 0); (ny <= (cy + cells)) && (ny < this.height); ny++) {
				for (int nx = Math.max(cx - cells, 0); (nx <= (cx + cells)) && (nx < this.width); nx++) {
					final int cell = (ny * this.width) + nx;
					if (isSettled(cell) && ((best < 0) || (-this.distances[cell] < best))) {
						best = -this.distances[cell];
					}
				}
			}
			if ((best >= 0) || complete()) {
				return best;
			}
			settle(BESIDE_CELLS);
		}
	}

	/** A binary heap of cells ordered by cost: the bits of the cost (never below 0) above the cell. */
	private static final class Heap {
		private long[] entries;
		int size;

		Heap(final int capacity) {
			this.entries = new long[Math.max(capacity, 16)];
		}

		float topCost() {
			return Float.intBitsToFloat((int) (this.entries[0] >>> 32));
		}

		void push(final float cost, final int cell) {
			if (this.size == this.entries.length) {
				this.entries = Arrays.copyOf(this.entries, this.size * 2);
			}
			final long[] entries = this.entries;
			final int bits = Float.floatToRawIntBits(cost);
			int i = this.size++;
			while (i > 0) {
				final int parent = (i - 1) >> 1;
				final long above = entries[parent];
				if ((int) (above >>> 32) <= bits) {
					break;
				}
				entries[i] = above;
				i = parent;
			}
			entries[i] = ((long) bits << 32) | cell;
		}

		/**
		 * The gap at the top goes down to the bottom by the nearer cells, then the last entry goes up from there to
		 * below the first nearer one: the same place as going down from the top, with a comparison less a level.
		 */
		int pop() {
			final long[] entries = this.entries;
			final int top = (int) entries[0];
			final int size = --this.size;
			final long last = entries[size];
			final int bits = (int) (last >>> 32);
			int i = 0;
			int child = 1;
			while ((child + 1) < size) {
				final long left = entries[child];
				final long right = entries[child + 1];
				if ((int) (right >>> 32) < (int) (left >>> 32)) {
					child++;
					entries[i] = right;
				}
				else {
					entries[i] = left;
				}
				i = child;
				child = (2 * i) + 1;
			}
			if (child < size) {
				entries[i] = entries[child];
				i = child;
			}
			while (i > 0) {
				final int parent = (i - 1) >> 1;
				final long above = entries[parent];
				if ((int) (above >>> 32) < bits) {
					break;
				}
				entries[i] = above;
				i = parent;
			}
			entries[i] = last;
			return top;
		}
	}
}
