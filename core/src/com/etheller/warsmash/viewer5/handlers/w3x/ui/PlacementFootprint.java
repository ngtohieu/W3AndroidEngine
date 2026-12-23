package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.Arrays;
import java.util.function.Consumer;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CBuildingPlaceSearch;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CPlacementGhostUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.BuildOnBuildingIntersector;

/**
 * Which cells under a building that is being placed keep it off the ground. The render thread asks where the building
 * stands now and never waits: the thread of the simulation reads the cells between two steps, one reading at a time.
 */
final class PlacementFootprint {
	/** The cells at one place, column by column from the lower left one. */
	static final class Reading {
		final float x;
		final float y;
		final boolean[] blocked;

		Reading(final float x, final float y, final boolean[] blocked) {
			this.x = x;
			this.y = y;
			this.blocked = blocked;
		}
	}

	private final CSimulation game;
	private final int localPlayer;
	private final Consumer<Runnable> simulationSide;
	private final StepGate gate = new StepGate();
	private float askedX;
	private float askedY;
	private boolean asked;
	private volatile Reading read;
	// Simulation side.
	private final Rectangle area = new Rectangle();
	private final BuildOnBuildingIntersector buildOnBuilding = new BuildOnBuildingIntersector();
	private final CPlacementGhostUnits ghostUnits = new CPlacementGhostUnits();

	/** @param simulationSide runs the job between two steps, without the caller waiting for it */
	PlacementFootprint(final CSimulation game, final int localPlayer, final Consumer<Runnable> simulationSide) {
		this.game = game;
		this.localPlayer = localPlayer;
		this.simulationSide = simulationSide;
	}

	/** Every frame: asks for the cells when the place or the step is a new one; returns a reading once it is there. */
	Reading at(final CUnitType type, final CUnit worker, final float x, final float y, final int tick, final long now) {
		if (!this.asked && ((x != this.askedX) || (y != this.askedY) || this.gate.isDue(tick, now))) {
			this.askedX = x;
			this.askedY = y;
			this.gate.passed(tick, now);
			this.asked = true;
			this.simulationSide.accept(() -> this.read = new Reading(x, y, read(type, worker, x, y)));
		}
		final Reading reading = this.read;
		if (reading != null) {
			this.read = null;
			this.asked = false;
		}
		return reading;
	}

	private boolean[] read(final CUnitType type, final CUnit worker, final float x, final float y) {
		final ArgbImage pathingMap = type.getBuildingPathingPixelMap();
		final int width = pathingMap.getWidth();
		final int height = pathingMap.getHeight();
		final boolean[] blocked = new boolean[width * height];
		final PathingGrid grid = this.game.getPathingGrid();
		final CWorldCollision collision = this.game.getWorldCollision();
		final int cellX = grid.getCellX(x);
		final int cellY = grid.getCellY(y);
		boolean blockAll = (cellX < (width / 2)) || (cellX > (grid.getWidth() - (width / 2))) || (cellY < (height / 2))
				|| (cellY > (grid.getHeight() - (height / 2)));
		if (type.isCanBeBuiltOnThem()) {
			collision.enumBuildingsAtPoint(x, y, this.buildOnBuilding.reset(x, y));
			blockAll = this.buildOnBuilding.getUnitToBuildOn() == null;
		}
		else if (CBuildingPlaceSearch.isTooNearToMine(this.game, type, x, y)) {
			blockAll = true;
		}
		if (blockAll) {
			Arrays.fill(blocked, true);
			return blocked;
		}
		if (type.isCanBeBuiltOnThem()) {
			return blocked;
		}
		// The units that keep the building off the ground are looked up per cell only when one stands in the footprint.
		final CPlacementGhostUnits units = this.ghostUnits.reset(this.game, worker, this.localPlayer);
		final float left = x - (width * 16);
		final float bottom = y - (height * 16);
		final boolean unitsInFootprint = units.getPathing(this.area.set(left, bottom, width * 32, height * 32),
				collision) != 0;
		for (int i = 0; i < width; i++) {
			for (int j = 0; j < height; j++) {
				final float cellMinX = (x + (i * 32)) - (width * 16);
				final float cellMinY = (y + (j * 32)) - (height * 16);
				final boolean marked = PathingGrid.isMarkedCell(pathingMap, i, j);
				short pathing = marked ? grid.getPathing(cellMinX, cellMinY) : 0;
				if (unitsInFootprint) {
					pathing |= units.getPathing(this.area.set(cellMinX, cellMinY, 32, 32), collision);
				}
				blocked[(i * height) + j] = isBlocked(type, pathing, marked);
			}
		}
		return blocked;
	}

	private static boolean isBlocked(final CUnitType type, final short pathing, final boolean marked) {
		for (final CBuildingPathingType prevented : type.getPreventedPathingTypes()) {
			if (PathingFlags.isPathingFlag(pathing, prevented)) {
				return true;
			}
		}
		if (!marked) {
			return false;
		}
		for (final CBuildingPathingType required : type.getRequiredPathingTypes()) {
			if (!PathingFlags.isPathingFlag(pathing, required)) {
				return true;
			}
		}
		return false;
	}
}
