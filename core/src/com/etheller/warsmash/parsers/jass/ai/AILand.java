package com.etheller.warsmash.parsers.jass.ai;

import java.util.Arrays;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/**
 * The land masses of the map as the computer player plans routes for amphibious units it has not been told to take
 * through water: walkable cells that are not water, shallow water included. The map is worked through a few thousand
 * cells per game step from the time the group has an amphibious unit, and a question that comes sooner finishes it.
 */
final class AILand {
	private static final int NONE = -1;
	/** Cells looked at or filled per game step of a computer player (every {@link #WARM_PERIOD}th). */
	private static final int WARM_CELLS = 800;
	private static final int WARM_PERIOD = 4;
	private static final int CHECK_PERIOD = 40;

	private final PathingGrid grid;
	private final int width;
	private final int height;
	private final float[] worldX;
	private final float[] worldY;
	/** 0 not yet looked at, -1 not land, otherwise the land mass number plus one. */
	@SavedTransient
	private int[] masses;
	@SavedTransient
	private int[] queue;
	private int scan;
	private int head;
	private int tail;
	private int mass;
	/** What a save keeps of the arrays, only there while one is written or read: runs of equal cells, length and mass. */
	private int[] savedRuns;
	private int[] savedQueue;

	AILand(final PathingGrid grid) {
		this.grid = grid;
		this.width = grid.getWidth();
		this.height = grid.getHeight();
		this.masses = new int[this.width * this.height];
		this.queue = new int[this.masses.length];
		this.worldX = new float[this.width];
		this.worldY = new float[this.height];
		for (int x = 0; x < this.width; x++) {
			this.worldX[x] = grid.getWorldX(x);
		}
		for (int y = 0; y < this.height; y++) {
			this.worldY[y] = grid.getWorldY(y);
		}
	}

	void beginSave() {
		int[] runs = new int[256];
		int size = 0;
		for (int cell = 0; cell < this.masses.length;) {
			final int start = cell;
			final int value = this.masses[start];
			while ((cell < this.masses.length) && (this.masses[cell] == value)) {
				cell++;
			}
			if (size == runs.length) {
				runs = Arrays.copyOf(runs, size * 2);
			}
			runs[size++] = cell - start;
			runs[size++] = value;
		}
		this.savedRuns = Arrays.copyOf(runs, size);
		this.savedQueue = Arrays.copyOfRange(this.queue, this.head, this.tail);
	}

	void endSave() {
		this.savedRuns = null;
		this.savedQueue = null;
	}

	/** Whether the save held this map; those of 0.6.29 have none of what {@link #finishLoad} reads. */
	boolean isPacked() {
		return this.savedRuns != null;
	}

	void finishLoad() {
		this.masses = new int[this.width * this.height];
		this.queue = new int[this.masses.length];
		int cell = 0;
		for (int i = 0; i < this.savedRuns.length; i += 2) {
			Arrays.fill(this.masses, cell, cell + this.savedRuns[i], this.savedRuns[i + 1]);
			cell += this.savedRuns[i];
		}
		System.arraycopy(this.savedQueue, 0, this.queue, this.head, this.savedQueue.length);
		endSave();
	}

	private boolean done() {
		return this.scan >= this.masses.length;
	}

	/** Works through up to the number of cells; a land mass is filled from its first cell on to its end before the next. */
	private void step(final int cells) {
		int work = 0;
		while ((work < cells) && !done()) {
			if (this.head < this.tail) {
				work++;
				final int cell = this.queue[this.head++];
				final int x = cell % this.width;
				final int y = cell / this.width;
				for (int step = 0; step < 4; step++) {
					final int nx = x + ((step == 0) ? 1 : (step == 1) ? -1 : 0);
					final int ny = y + ((step == 2) ? 1 : (step == 3) ? -1 : 0);
					if ((nx < 0) || (ny < 0) || (nx >= this.width) || (ny >= this.height)) {
						continue;
					}
					final int neighbor = (ny * this.width) + nx;
					if (this.masses[neighbor] == 0) {
						if (isLand(nx, ny)) {
							this.masses[neighbor] = this.mass;
							this.queue[this.tail++] = neighbor;
						}
						else {
							this.masses[neighbor] = NONE;
						}
					}
				}
				continue;
			}
			final int start = this.scan++;
			work++;
			if (this.masses[start] != 0) {
				continue;
			}
			if (!isLand(start % this.width, start / this.width)) {
				this.masses[start] = NONE;
				continue;
			}
			this.mass++;
			this.head = 0;
			this.tail = 0;
			this.queue[this.tail++] = start;
			this.masses[start] = this.mass;
		}
	}

	private static AILand of(final AIController ai, final PathingGrid grid) {
		if ((ai.land == null) || (ai.land.grid != grid)) {
			ai.land = new AILand(grid);
		}
		return ai.land;
	}

	static AILand of(final AIController ai) {
		final AILand land = of(ai, ai.simulation.getPathingGrid());
		land.step(Integer.MAX_VALUE);
		return land;
	}

	/** Called every game step of a computer player: works ahead once its group has an amphibious unit. */
	static void warm(final AIController ai) {
		if (ai.amphibious || (((ai.ticks + ai.playerIndex) % WARM_PERIOD) != 0)) {
			return;
		}
		final PathingGrid grid = ai.simulation.getPathingGrid();
		if (grid == null) {
			return;
		}
		AILand land = ai.land;
		if ((land == null) || (land.grid != grid)) {
			if ((((ai.ticks + ai.playerIndex) % CHECK_PERIOD) != 0) || !hasAmphibiousMember(ai)) {
				return;
			}
			land = of(ai, grid);
		}
		land.step(WARM_CELLS);
	}

	private static boolean hasAmphibiousMember(final AIController ai) {
		for (final CUnit unit : ai.attackCaptain.getMembers()) {
			if (unit.getUnitType().getMovementType() == MovementType.AMPHIBIOUS) {
				return true;
			}
		}
		return false;
	}

	private boolean isLand(final int x, final int y) {
		final short pathing = this.grid.getTerrainPathing(this.worldX[x], this.worldY[y]);
		return !PathingFlags.isPathingFlag(pathing, PathingFlags.UNWALKABLE)
				&& PathingFlags.isPathingFlag(pathing, PathingFlags.UNSWIMABLE);
	}

	/**
	 * @return the land mass of the nearest land cell within the radius, or -1
	 */
	int massNear(final float x, final float y, final float radius) {
		final int cx = this.grid.getCellX(x);
		final int cy = this.grid.getCellY(y);
		final int cells = (int) Math.ceil(radius / 32f);
		int best = NONE;
		int bestDistance = Integer.MAX_VALUE;
		for (int dy = -cells; dy <= cells; dy++) {
			for (int dx = -cells; dx <= cells; dx++) {
				final int nx = cx + dx;
				final int ny = cy + dy;
				final int d = (dx * dx) + (dy * dy);
				if ((nx < 0) || (ny < 0) || (nx >= this.width) || (ny >= this.height) || (d >= bestDistance)
						|| (d > (cells * cells))) {
					continue;
				}
				final int mass = this.masses[(ny * this.width) + nx];
				if (mass != NONE) {
					best = mass;
					bestDistance = d;
				}
			}
		}
		return best;
	}
}
