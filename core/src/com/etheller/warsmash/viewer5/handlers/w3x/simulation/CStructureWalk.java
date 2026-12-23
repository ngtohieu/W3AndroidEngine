package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;

/**
 * Whether the walk between a creep and a structure is short enough for the creep to care about it. Other units do not
 * stand in the way of that walk, only terrain, trees and buildings do. Measured on 1.29 on open ground, where the limit
 * lies between 1472 and 1535 by where the two stand in the squares: a Gnoll went for one 1353 and 1499 away, not for one
 * 1481 (by day) and 1542 away.
 */
final class CStructureWalk {
	/** The longest walk, in pathing squares of 64. */
	static final int MAX_SQUARES = 23;
	private static final int SQUARE = 64;
	private static final int CELL = 32;
	/** A walk this long is one whole square too many. */
	private static final double TOO_LONG = (MAX_SQUARES + 1) * SQUARE;
	/** A clear line this long is short enough by the cells too, which only go straight and diagonally (up to 8% more). */
	private static final float SURE_FROM_CELLS = 1350f;
	private static final double DIAGONAL_CELL = CELL * StrictMath.sqrt(2);
	/** No cell farther from the creep than this is part of a walk that is short enough. */
	private static final int WINDOW = (int) (TOO_LONG / CELL);
	private static final int WINDOW_SIZE = (WINDOW * 2) + 1;
	private static final float LINE_STEP = 16f;
	/** As many as the grid remembers. */
	private static final int CHANGES = 256;

	/**
	 * What was found for the structures around one creep, good until the creep or the pathing near it changes. A save keeps
	 * it: which answers are still to be worked out decides when a creep gets its answer, see {@link CStructureLooks}.
	 */
	static final class Answers {
		private int cellX;
		private int cellY;
		private MovementType movementType;
		private float collisionSize;
		private int overlayVersion;
		/** By the exact place of the structure, see {@link #placeOf}. */
		private final Map<Long, Boolean> byStructurePlace = new HashMap<>();
		/** One bit for each cell round the creep, set where a unit stands near enough; null until a unit asked for it. */
		private long[] unitCells;
		/** The ground has changed since {@link #unitCells} was searched. */
		private boolean unitCellsOld;
		/** Set where the straight line to a unit was found blocked, good until the ways are searched the next time; null if none was. */
		private long[] blockedLines;
		/** The point of the last blocked line to a unit; the next one is likely blocked there too, so it is asked first. */
		private int blockedPoint;
	}

	private static final byte OPEN = 1;
	private static final byte BLOCKED = 2;
	/** In place of the way to a cell the creep cannot stand on: less than any, so that none is tried. */
	private static final double NO_WAY = -1;

	/** Whether the creep fits on each cell round it, as far as a search has asked; 0 where none has. */
	private final byte[] openCells = new byte[WINDOW_SIZE * WINDOW_SIZE];
	private static final int[] STEP_X = { 1, -1, 0, 0, 1, 1, -1, -1 };
	private static final int[] STEP_Y = { 0, 0, 1, -1, 1, -1, 1, -1 };
	/** One bit for each step, all of them where the walk starts. */
	private static final int ALL_STEPS = 0xFF;
	/** The steps to go on with after each step; any other one ends where another way leads that is no longer. */
	private static final int[] NEXT_STEPS = { 1, 2, 4, 8, 1 | 4 | 16, 1 | 8 | 32, 2 | 4 | 64, 2 | 8 | 128 };
	/**
	 * After a straight step also these, first the ones to the side of STEP_X or STEP_Y 1, then those to the other side, if
	 * the creep could not have gone there right away because the cell beside the one it comes from is blocked.
	 */
	private static final int[] STEPS_PAST_A_CORNER = { 4 | 16, 8 | 32, 4 | 64, 8 | 128, 1 | 16, 2 | 64, 1 | 32, 2 | 128 };
	/** The bits of {@link #queueCells} for the cell, above them those for the steps to take from there. */
	private static final int CELL_BITS = 16;
	/** The rows or columns of cells beside a cell that the widest footprint counts for, and the cell's own. */
	private static final int BESIDE = 6;
	/** How far the middle of one cell is from that of another so many rows (times {@link #BESIDE}) and columns away. */
	private final double[] besideLengths = new double[BESIDE * BESIDE];
	private final boolean[] pathable = new boolean[WINDOW_SIZE * WINDOW_SIZE];
	private final long[] reached = new long[((WINDOW_SIZE * WINDOW_SIZE) + 63) >> 6];
	private final double[] walked = new double[WINDOW_SIZE * WINDOW_SIZE];
	private final double[] queueKeys = new double[WINDOW_SIZE * WINDOW_SIZE * 8];
	private final int[] queueCells = new int[WINDOW_SIZE * WINDOW_SIZE * 8];
	private final int[] changes = new int[CHANGES * 4];

	private PathingGrid grid;
	private MovementType movementType;
	private float collisionSize;
	private int goalMinX;
	private int goalMinY;
	private int goalMaxX;
	private int goalMaxY;
	private float goalX;
	private float goalY;
	/** The cells and points asked about since {@link #takeWork}. */
	private int work;
	/** Which point of the last line that was not clear was blocked. */
	private int blockedPoint;

	CStructureWalk() {
		for (int i = 0; i < this.besideLengths.length; i++) {
			final double dx = (i % BESIDE) * CELL;
			final double dy = (i / BESIDE) * CELL;
			this.besideLengths[i] = StrictMath.sqrt((dx * dx) + (dy * dy));
		}
	}

	/** Null if this takes a search and none may be made now. */
	Boolean isShort(final PathingGrid grid, final CUnit creep, final CUnit structure, final boolean maySearch) {
		final int cellX = grid.getCellX(creep.getX());
		final int cellY = grid.getCellY(creep.getY());
		final int structureCellX = grid.getCellX(structure.getX());
		final int structureCellY = grid.getCellY(structure.getY());
		final int squaresX = (cellX >> 1) - (structureCellX >> 1);
		final int squaresY = (cellY >> 1) - (structureCellY >> 1);
		if (((squaresX * squaresX) + (squaresY * squaresY)) > (MAX_SQUARES * MAX_SQUARES)) {
			return false;
		}
		final Answers answers = answersFor(grid, creep, cellX, cellY);
		final Long key = placeOf(structure);
		Boolean answer = answers.byStructurePlace.get(key);
		if ((answer == null) && maySearch) {
			setWalker(grid, answers);
			setGoal(structure, structureCellX, structureCellY);
			// From the middle of the cell, as the answer holds for every place in it.
			answer = isLineClear(grid.getWorldX(cellX), grid.getWorldY(cellY)) || isWayShort(cellX, cellY);
			answers.byStructurePlace.put(key, answer);
		}
		return answer;
	}

	/** Units walk about, so the ways to all the ground around the creep are searched at once instead of one by one. */
	boolean isShortToUnit(final PathingGrid grid, final CUnit creep, final CUnit unit) {
		return isShortToUnit(grid, answersFor(grid, creep), unit);
	}

	private boolean isShortToUnit(final PathingGrid grid, final Answers answers, final CUnit unit) {
		final int cell = windowCell(grid, answers, unit);
		if (cell < 0) {
			return false;
		}
		if (answers.unitCells != null) {
			if (isSet(answers.unitCells, cell)) {
				return true;
			}
			if (isTooLongByCells(grid, answers, unit)) {
				return false;
			}
		}
		if ((answers.blockedLines != null) && isSet(answers.blockedLines, cell)) {
			return false;
		}
		setWalker(grid, answers);
		setGoal(unit, grid.getCellX(unit.getX()), grid.getCellY(unit.getY()));
		final float x = grid.getWorldX(answers.cellX);
		final float y = grid.getWorldY(answers.cellY);
		final boolean clear = !isLineBlockedAt(x, y, answers.blockedPoint) && isLineClear(x, y);
		this.work = 0;
		if (!clear) {
			answers.blockedPoint = this.blockedPoint;
			if (answers.blockedLines == null) {
				answers.blockedLines = new long[((WINDOW_SIZE * WINDOW_SIZE) + 63) >> 6];
			}
			answers.blockedLines[cell >> 6] |= 1L << (cell & 63);
		}
		return clear;
	}

	/** What the creep knows, for a look at everything round it during which it stays where it is. */
	Answers answersFor(final PathingGrid grid, final CUnit creep) {
		return answersFor(grid, creep, grid.getCellX(creep.getX()), grid.getCellY(creep.getY()));
	}

	/** Whether {@link #isShort} is known to say no. */
	static boolean isKnownTooLongToStructure(final Answers answers, final CUnit structure) {
		return !answers.byStructurePlace.isEmpty()
				&& Boolean.FALSE.equals(answers.byStructurePlace.get(placeOf(structure)));
	}

	/** Whether the ways that are searched tell already; those the ground has changed since only while the creep waits. */
	static boolean isKnownTooLong(final PathingGrid grid, final Answers answers, final CUnit unit, final boolean waits) {
		final int cell = windowCell(grid, answers, unit);
		if (cell < 0) {
			return true;
		}
		if (answers.unitCells == null) {
			return waits && (answers.blockedLines != null) && isSet(answers.blockedLines, cell);
		}
		return (waits || !answers.unitCellsOld) && (!isSet(answers.unitCells, cell) && isTooLongByCells(grid, answers, unit));
	}

	/** Whether it can be told that the walk to the unit is not short enough without a search or a turn to wait for. */
	boolean isTooLong(final PathingGrid grid, final Answers answers, final CUnit unit, final boolean waits) {
		return (waits || ((answers.unitCells != null) && !answers.unitCellsOld)) && !isShortToUnit(grid, answers, unit);
	}

	/** Whether the unit is near enough for the ways to matter and they are not known, or no longer. */
	boolean needsUnitWays(final PathingGrid grid, final CUnit creep, final CUnit unit) {
		final Answers answers = answersFor(grid, creep, grid.getCellX(creep.getX()), grid.getCellY(creep.getY()));
		return ((answers.unitCells == null) || answers.unitCellsOld) && (windowCell(grid, answers, unit) >= 0)
				&& !((answers.unitCells == null) && isShortToUnit(grid, creep, unit));
	}

	/** Searches the ways round the creep; returns how much was asked of the pathing grid. */
	int searchUnitWays(final PathingGrid grid, final CUnit creep) {
		final Answers answers = answersFor(grid, creep, grid.getCellX(creep.getX()), grid.getCellY(creep.getY()));
		setWalker(grid, answers);
		answers.unitCells = searchAllWays(answers.cellX, answers.cellY);
		answers.unitCellsOld = false;
		answers.blockedLines = null;
		return takeWork();
	}

	/**
	 * Whether a unit whose own cell is not set is out of reach for certain: a clear line to it would have set the cells it
	 * passes, as far as {@link #SURE_FROM_CELLS}.
	 */
	private static boolean isTooLongByCells(final PathingGrid grid, final Answers answers, final CUnit unit) {
		final float x = grid.getWorldX(answers.cellX);
		final float y = grid.getWorldY(answers.cellY);
		final float dx = unit.getX() - x;
		final float dy = unit.getY() - y;
		final float squared = (dx * dx) + (dy * dy);
		if (squared < (SURE_FROM_CELLS * SURE_FROM_CELLS)) {
			return true;
		}
		final float part = SURE_FROM_CELLS / (float) StrictMath.sqrt(squared);
		final int windowX = (grid.getCellX(x + (dx * part)) - answers.cellX) + WINDOW;
		final int windowY = (grid.getCellY(y + (dy * part)) - answers.cellY) + WINDOW;
		return !isSet(answers.unitCells, (windowY * WINDOW_SIZE) + windowX);
	}

	/** The unit's place among the cells round the creep, or -1 if it is too far even in a straight line. */
	private static int windowCell(final PathingGrid grid, final Answers answers, final CUnit unit) {
		final int unitCellX = grid.getCellX(unit.getX());
		final int unitCellY = grid.getCellY(unit.getY());
		final int squaresX = (answers.cellX >> 1) - (unitCellX >> 1);
		final int squaresY = (answers.cellY >> 1) - (unitCellY >> 1);
		return ((squaresX * squaresX) + (squaresY * squaresY)) > (MAX_SQUARES * MAX_SQUARES) ? -1
				: ((((unitCellY - answers.cellY) + WINDOW) * WINDOW_SIZE) + (unitCellX - answers.cellX) + WINDOW);
	}

	private static boolean isSet(final long[] bits, final int index) {
		return (bits[index >> 6] & (1L << (index & 63))) != 0;
	}

	private void setWalker(final PathingGrid grid, final Answers answers) {
		this.grid = grid;
		this.movementType = answers.movementType;
		this.collisionSize = answers.collisionSize;
	}

	/** The cells beside which a walk that is short enough ends. */
	private long[] searchAllWays(final int startX, final int startY) {
		final long[] near = new long[((WINDOW_SIZE * WINDOW_SIZE) + 63) >> 6];
		final int beside = PathingGrid.getFootprintCells(this.collisionSize);
		final double farthestBeside = (beside + 1) * DIAGONAL_CELL;
		final double[] walked = this.walked;
		final double[] keys = this.queueKeys;
		final int[] cells = this.queueCells;
		this.grid.findPathableCells(startX - WINDOW, startY - WINDOW, WINDOW_SIZE, this.movementType, this.collisionSize,
				this.pathable);
		for (int cell = 0; cell < walked.length; cell++) {
			walked[cell] = this.pathable[cell] ? Double.MAX_VALUE : NO_WAY;
		}
		final long[] reached = this.reached;
		Arrays.fill(reached, 0);
		// Two lines instead of a heap: what comes by a straight step and what comes by a diagonal one is each in order.
		final int diagonals = cells.length / 2;
		int straightHead = 0;
		int straightTail = 0;
		int diagonalHead = diagonals;
		int diagonalTail = diagonals;
		final int first = (WINDOW * WINDOW_SIZE) + WINDOW;
		walked[first] = 0;
		keys[straightTail] = 0;
		cells[straightTail++] = first | (ALL_STEPS << CELL_BITS);
		while ((straightHead < straightTail) || (diagonalHead < diagonalTail)) {
			final int head = (diagonalHead == diagonalTail)
					|| ((straightHead < straightTail) && (keys[straightHead] <= keys[diagonalHead])) ? straightHead++
							: diagonalHead++;
			final double walkedHere = keys[head];
			final int cell = cells[head] & ((1 << CELL_BITS) - 1);
			final int steps = cells[head] >> CELL_BITS;
			if (walkedHere > walked[cell]) {
				continue;
			}
			if (!this.pathable[cell]) {
				// It stands where it could not walk to, and no way leads past there.
				walked[cell] = NO_WAY;
			}
			this.work++;
			if ((walkedHere + farthestBeside) < TOO_LONG) {
				reached[cell >> 6] |= 1L << (cell & 63);
			}
			else {
				setBeside(near, cell % WINDOW_SIZE, cell / WINDOW_SIZE, beside, walkedHere);
			}
			// A walk that is short enough does not come to the edge of the window, so its neighbours are inside.
			final double straight = walkedHere + CELL;
			if (straight < TOO_LONG) {
				for (int side = 0; side < 4; side++) {
					if ((steps & (1 << side)) == 0) {
						continue;
					}
					final int next = cell + STEP_X[side] + (STEP_Y[side] * WINDOW_SIZE);
					if (straight < walked[next]) {
						walked[next] = straight;
						int nextSteps = NEXT_STEPS[side];
						final int across = side < 2 ? WINDOW_SIZE : 1;
						if (walked[cell + across] == NO_WAY) {
							nextSteps |= STEPS_PAST_A_CORNER[side * 2];
						}
						if (walked[cell - across] == NO_WAY) {
							nextSteps |= STEPS_PAST_A_CORNER[(side * 2) + 1];
						}
						keys[straightTail] = straight;
						cells[straightTail++] = next | (nextSteps << CELL_BITS);
					}
				}
			}
			final double diagonal = walkedHere + DIAGONAL_CELL;
			if ((diagonal < TOO_LONG) && (steps >= (1 << 4))) {
				for (int side = 4; side < 8; side++) {
					if ((steps & (1 << side)) == 0) {
						continue;
					}
					final int sideX = cell + STEP_X[side];
					final int sideY = cell + (STEP_Y[side] * WINDOW_SIZE);
					final int next = sideX + (sideY - cell);
					if ((diagonal < walked[next]) && (walked[sideX] != NO_WAY) && (walked[sideY] != NO_WAY)) {
						walked[next] = diagonal;
						keys[diagonalTail] = diagonal;
						cells[diagonalTail++] = next | (NEXT_STEPS[side] << CELL_BITS);
					}
				}
			}
		}
		setBesideReached(near, beside);
		return near;
	}

	/** As in setGoal for a unit of one cell: its place may be this many cells and one more up and to the right of the way. */
	private void setBeside(final long[] near, final int windowX, final int windowY, final int beside,
			final double walkedHere) {
		for (int y = Math.max(0, windowY - beside - 1); y <= Math.min(WINDOW_SIZE - 1, windowY + beside); y++) {
			final int lengths = Math.abs(y - windowY) * BESIDE;
			int reach = beside + 1;
			while ((reach >= 0) && ((walkedHere + this.besideLengths[lengths + reach]) >= TOO_LONG)) {
				reach--;
			}
			if (reach >= 0) {
				final int row = y * WINDOW_SIZE;
				final int firstCell = row + Math.max(0, windowX - reach);
				final int cells = ((row + Math.min(WINDOW_SIZE - 1, windowX + Math.min(reach, beside))) - firstCell) + 1;
				final long bits = (1L << cells) - 1;
				near[firstCell >> 6] |= bits << (firstCell & 63);
				if (((firstCell & 63) + cells) > 64) {
					near[(firstCell >> 6) + 1] |= bits >>> (64 - (firstCell & 63));
				}
			}
		}
	}

	/**
	 * The same for all the cells whose whole surroundings are near enough: first along the rows, then along the columns.
	 * Their surroundings are inside the window, so nothing gets from one row into the next.
	 */
	private void setBesideReached(final long[] near, final int beside) {
		final long[] reached = this.reached;
		spread(reached, 1, beside);
		spread(reached, WINDOW_SIZE, beside);
		for (int i = 0; i < near.length; i++) {
			near[i] |= reached[i];
		}
	}

	/** Sets also what is up to beside + 1 steps before and up to beside steps after what is set. */
	private static void spread(final long[] bits, final int step, final int beside) {
		for (int i = 0; i < beside; i++) {
			orShiftedUp(bits, step);
		}
		for (int i = 0; i <= beside; i++) {
			orShiftedDown(bits, step);
		}
	}

	private static void orShiftedUp(final long[] bits, final int by) {
		final int words = by >> 6;
		final int rest = by & 63;
		for (int i = bits.length - 1; i > words; i--) {
			bits[i] |= (bits[i - words] << rest) | (bits[i - words - 1] >>> (64 - rest));
		}
		bits[words] |= bits[0] << rest;
	}

	private static void orShiftedDown(final long[] bits, final int by) {
		final int words = by >> 6;
		final int rest = by & 63;
		final int last = bits.length - 1 - words;
		for (int i = 0; i < last; i++) {
			bits[i] |= (bits[i + words] >>> rest) | (bits[i + words + 1] << (64 - rest));
		}
		bits[last] |= bits[bits.length - 1] >>> rest;
	}

	/** How much was asked of the pathing grid since the last call. */
	int takeWork() {
		final int work = this.work;
		this.work = 0;
		return work;
	}

	private static long placeOf(final CUnit structure) {
		return ((long) Float.floatToIntBits(structure.getX()) << 32)
				| (Float.floatToIntBits(structure.getY()) & 0xFFFFFFFFL);
	}

	private Answers answersFor(final PathingGrid grid, final CUnit creep, final int cellX, final int cellY) {
		Answers answers = creep.acquisition.structureWalks;
		if (answers == null) {
			answers = new Answers();
			creep.acquisition.structureWalks = answers;
		}
		final MovementType movementType = creep.getMovementType();
		final float collisionSize = creep.getUnitType().getCollisionSize();
		if ((answers.cellX != cellX) || (answers.cellY != cellY) || (answers.movementType != movementType)
				|| (answers.collisionSize != collisionSize)) {
			answers.byStructurePlace.clear();
			answers.unitCells = null;
			answers.unitCellsOld = false;
			answers.blockedLines = null;
			answers.cellX = cellX;
			answers.cellY = cellY;
			answers.movementType = movementType;
			answers.collisionSize = collisionSize;
		}
		else if (answers.overlayVersion != grid.getOverlayVersion()) {
			dropAnswers(grid, answers);
		}
		answers.overlayVersion = grid.getOverlayVersion();
		return answers;
	}

	/** Drops what the ground that has changed can make different. */
	private void dropAnswers(final PathingGrid grid, final Answers answers) {
		final int count = grid.collectOverlayChanges(answers.overlayVersion, this.changes);
		if (count < 0) {
			answers.byStructurePlace.clear();
			answers.unitCellsOld = answers.unitCells != null;
			return;
		}
		final int footprint = PathingGrid.getFootprintCells(answers.collisionSize);
		for (int i = 0; i < count; i++) {
			// where the creep's footprint covers some of that ground
			final int minX = this.changes[i * 4] - ((footprint - 1) / 2);
			final int minY = this.changes[(i * 4) + 1] - ((footprint - 1) / 2);
			final int maxX = this.changes[(i * 4) + 2] + (footprint / 2);
			final int maxY = this.changes[(i * 4) + 3] + (footprint / 2);
			if ((minX > (answers.cellX + WINDOW)) || (maxX < (answers.cellX - WINDOW)) || (minY > (answers.cellY + WINDOW))
					|| (maxY < (answers.cellY - WINDOW))) {
				continue;
			}
			if (!answers.byStructurePlace.isEmpty()) {
				final boolean opened = isAnyOpen(grid, answers, minX, minY, maxX, maxY);
				// Each is looked at by itself, so the order makes no difference.
				answers.byStructurePlace.entrySet().removeIf((answer) -> answer.getValue() || (opened
						&& leadsPast(grid, answers, answer.getKey(), minX - 1, minY - 1, maxX + 1, maxY + 1)));
			}
			if ((answers.unitCells != null) && !answers.unitCellsOld) {
				if (isAnySet(answers.unitCells, (minX - 1 - answers.cellX) + WINDOW, (minY - 1 - answers.cellY) + WINDOW,
						(maxX + 1 - answers.cellX) + WINDOW, (maxY + 1 - answers.cellY) + WINDOW)) {
					answers.unitCellsOld = true;
				}
				else {
					// No way leads there, but a line longer than the ways may.
					answers.blockedLines = null;
				}
			}
		}
	}

	private static boolean isAnyOpen(final PathingGrid grid, final Answers answers, final int minX, final int minY,
			final int maxX, final int maxY) {
		for (int y = minY; y <= maxY; y++) {
			for (int x = minX; x <= maxX; x++) {
				if (grid.isPathable(grid.getWorldX(x), grid.getWorldY(y), answers.movementType, answers.collisionSize)) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * Whether a short enough walk to the structure, or the straight line to it, can come by these cells. They reach one
	 * farther than what has changed, as a diagonal step needs the cells beside it too.
	 */
	private static boolean leadsPast(final PathingGrid grid, final Answers answers, final long structurePlace,
			final int minX, final int minY, final int maxX, final int maxY) {
		final float x = grid.getWorldX(answers.cellX);
		final float y = grid.getWorldY(answers.cellY);
		final float structureX = Float.intBitsToFloat((int) (structurePlace >> 32));
		final float structureY = Float.intBitsToFloat((int) structurePlace);
		final float left = grid.getWorldX(minX);
		final float bottom = grid.getWorldY(minY);
		final float right = grid.getWorldX(maxX);
		final float top = grid.getWorldY(maxY);
		return (distance(x, y, left, bottom, right, top) + distance(structureX, structureY, left, bottom, right, top)) <= Math
				.max(TOO_LONG, distance(x, y, structureX, structureY, structureX, structureY));
	}

	/** From a point to the nearest one of a rectangle. */
	private static double distance(final float x, final float y, final float left, final float bottom, final float right,
			final float top) {
		final double dx = Math.max(0, Math.max(left - x, x - right));
		final double dy = Math.max(0, Math.max(bottom - y, y - top));
		return StrictMath.sqrt((dx * dx) + (dy * dy));
	}

	private static boolean isAnySet(final long[] bits, final int minX, final int minY, final int maxX, final int maxY) {
		for (int y = Math.max(0, minY); y <= Math.min(WINDOW_SIZE - 1, maxY); y++) {
			for (int x = Math.max(0, minX); x <= Math.min(WINDOW_SIZE - 1, maxX); x++) {
				if (isSet(bits, (y * WINDOW_SIZE) + x)) {
					return true;
				}
			}
		}
		return false;
	}

	/** The cells beside the structure, where the walk ends; what is left of its length is the way to the middle. */
	private void setGoal(final CUnit structure, final int structureCellX, final int structureCellY) {
		final ArgbImage pathing = structure.getUnitType().getBuildingPathingPixelMap();
		final int width = pathing == null ? 1 : pathing.getWidth();
		final int height = pathing == null ? 1 : pathing.getHeight();
		final int beside = PathingGrid.getFootprintCells(this.collisionSize);
		this.goalMinX = structureCellX - (width / 2) - beside;
		this.goalMinY = structureCellY - (height / 2) - beside;
		this.goalMaxX = this.goalMinX + width + (beside * 2);
		this.goalMaxY = this.goalMinY + height + (beside * 2);
		this.goalX = structure.getX();
		this.goalY = structure.getY();
	}

	private boolean isGoal(final int cellX, final int cellY) {
		return (cellX >= this.goalMinX) && (cellX <= this.goalMaxX) && (cellY >= this.goalMinY)
				&& (cellY <= this.goalMaxY);
	}

	private int linePoints(final float dx, final float dy) {
		return (int) (StrictMath.sqrt((dx * dx) + (dy * dy)) / LINE_STEP) + 1;
	}

	/** Whether the line is not clear because of this one of its points; one beside the goal is no longer part of it. */
	private boolean isLineBlockedAt(final float x, final float y, final int point) {
		final float dx = this.goalX - x;
		final float dy = this.goalY - y;
		final int points = linePoints(dx, dy);
		if ((point == 0) || (point > points)) {
			return false;
		}
		final float pointX = x + ((dx * point) / points);
		final float pointY = y + ((dy * point) / points);
		if (isGoal(this.grid.getCellX(pointX), this.grid.getCellY(pointY)) || isGoal(this.grid.getCellX(x), this.grid.getCellY(y))
				|| this.grid.isPathable(pointX, pointY, this.movementType, this.collisionSize)) {
			return false;
		}
		this.blockedPoint = point;
		return true;
	}

	private boolean isLineClear(final float x, final float y) {
		final float dx = this.goalX - x;
		final float dy = this.goalY - y;
		final int steps = linePoints(dx, dy);
		int lastCellX = Integer.MIN_VALUE;
		int lastCellY = Integer.MIN_VALUE;
		for (int i = 1; i <= steps; i++) {
			final float pointX = x + ((dx * i) / steps);
			final float pointY = y + ((dy * i) / steps);
			final int cellX = this.grid.getCellX(pointX);
			final int cellY = this.grid.getCellY(pointY);
			if ((cellX == lastCellX) && (cellY == lastCellY)) {
				continue;
			}
			if (isGoal(cellX, cellY)) {
				return true;
			}
			lastCellX = cellX;
			lastCellY = cellY;
			this.work++;
			if (!this.grid.isPathable(pointX, pointY, this.movementType, this.collisionSize)) {
				this.blockedPoint = i;
				return false;
			}
		}
		return true;
	}

	/** Looks for a way round what stands in the line, over the cells that can be part of a walk that is short enough. */
	private boolean isWayShort(final int startX, final int startY) {
		if (isGoal(startX, startY)) {
			return true;
		}
		final double[] walked = this.walked;
		final double[] keys = this.queueKeys;
		final int[] cells = this.queueCells;
		Arrays.fill(walked, Double.MAX_VALUE);
		Arrays.fill(this.openCells, (byte) 0);
		// Two lines, as in searchAllWays.
		final int diagonals = cells.length / 2;
		int straightHead = 0;
		int straightTail = 0;
		int diagonalHead = diagonals;
		int diagonalTail = diagonals;
		final int first = (WINDOW * WINDOW_SIZE) + WINDOW;
		walked[first] = 0;
		keys[straightTail] = 0;
		cells[straightTail++] = first | (ALL_STEPS << CELL_BITS);
		while ((straightHead < straightTail) || (diagonalHead < diagonalTail)) {
			final int head = (diagonalHead == diagonalTail)
					|| ((straightHead < straightTail) && (keys[straightHead] <= keys[diagonalHead])) ? straightHead++
							: diagonalHead++;
			final double walkedHere = keys[head];
			final int cell = cells[head] & ((1 << CELL_BITS) - 1);
			final int steps = cells[head] >> CELL_BITS;
			if (walkedHere > walked[cell]) {
				continue;
			}
			this.work++;
			final int x = (startX + (cell % WINDOW_SIZE)) - WINDOW;
			final int y = (startY + (cell / WINDOW_SIZE)) - WINDOW;
			// A walk that is short enough does not come to the edge of the window, so its neighbours are inside.
			for (int side = 0; side < 8; side++) {
				if ((steps & (1 << side)) == 0) {
					continue;
				}
				final int dx = STEP_X[side];
				final int dy = STEP_Y[side];
				final boolean diagonal = side >= 4;
				final int next = cell + dx + (dy * WINDOW_SIZE);
				final double walkedThere = walkedHere + (diagonal ? DIAGONAL_CELL : CELL);
				if ((walkedThere >= walked[next]) || ((walkedThere + distanceToGoal(x + dx, y + dy)) >= TOO_LONG)
						|| (diagonal && (!isOpen(cell + dx, x + dx, y) || !isOpen(cell + (dy * WINDOW_SIZE), x, y + dy)))) {
					continue;
				}
				if (isGoal(x + dx, y + dy)) {
					return true;
				}
				if (isOpen(next, x + dx, y + dy)) {
					walked[next] = walkedThere;
					int nextSteps = NEXT_STEPS[side];
					if (diagonal) {
						keys[diagonalTail] = walkedThere;
						cells[diagonalTail++] = next | (nextSteps << CELL_BITS);
					}
					else {
						final int acrossX = 1 - Math.abs(dx);
						final int acrossY = 1 - acrossX;
						if (!isOpen(cell + acrossX + (acrossY * WINDOW_SIZE), x + acrossX, y + acrossY)) {
							nextSteps |= STEPS_PAST_A_CORNER[side * 2];
						}
						if (!isOpen(cell - acrossX - (acrossY * WINDOW_SIZE), x - acrossX, y - acrossY)) {
							nextSteps |= STEPS_PAST_A_CORNER[(side * 2) + 1];
						}
						keys[straightTail] = walkedThere;
						cells[straightTail++] = next | (nextSteps << CELL_BITS);
					}
				}
			}
		}
		return false;
	}

	private boolean isOpen(final int cell, final int cellX, final int cellY) {
		if (this.openCells[cell] == 0) {
			this.work++;
			this.openCells[cell] = this.grid.isPathable(this.grid.getWorldX(cellX), this.grid.getWorldY(cellY),
					this.movementType, this.collisionSize) ? OPEN : BLOCKED;
		}
		return this.openCells[cell] == OPEN;
	}

	private double distanceToGoal(final int cellX, final int cellY) {
		final double dx = this.goalX - this.grid.getWorldX(cellX);
		final double dy = this.goalY - this.grid.getWorldY(cellY);
		return StrictMath.sqrt((dx * dx) + (dy * dy));
	}
}
