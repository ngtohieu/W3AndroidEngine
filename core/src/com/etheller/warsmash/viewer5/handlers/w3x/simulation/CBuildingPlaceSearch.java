package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.RemovablePathingMapInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.impl.CAbilityTypeReturnResources;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;

/**
 * Where a building made by a script stands. Measured: the asked point is put on the build grid; if the building cannot
 * stand there, square rings of 32 unit cells round that point are walked and the first cell whose own grid point takes
 * the building wins. When none does, the building stays on the grid point it was asked for, even on top of another.
 * Only the pathing map counts: units and items do not stand in the way.
 */
public final class CBuildingPlaceSearch {
	private static final int RINGS = 31;
	private static final float CELL = 32f;
	private static final float BUILD_GRID = 64f;
	private static final float HALL_MINE_DISTANCE = 750f;
	/** Necropolis, Halls of the Dead, Black Citadel: they take gold but may stand near a mine. */
	private static final Set<War3ID> HALLS_NEAR_MINES = new HashSet<>(Arrays.asList(War3ID.fromString("unpl"), War3ID.fromString("unp1"),
			War3ID.fromString("unp2")));

	private final CSimulation simulation;
	private final PathingGrid grid;
	private final CUnitType unitType;
	private final ArgbImage footprint;
	private final List<CUnit> minesToAvoid;
	private int startLayer;
	private float placeX;
	private float placeY;

	private CBuildingPlaceSearch(final CSimulation simulation, final CUnitType unitType) {
		this.simulation = simulation;
		this.grid = simulation.getPathingGrid();
		this.unitType = unitType;
		this.footprint = unitType.getBuildingPathingPixelMap();
		this.minesToAvoid = minesToAvoid(simulation, unitType);
	}

	/** The place for a building asked for at a point of the map. */
	static Vector2 find(final CSimulation simulation, final CUnitType unitType, final float x, final float y) {
		return new CBuildingPlaceSearch(simulation, unitType).find(x, y);
	}

	private Vector2 find(final float x, final float y) {
		final float startX = snap(x, this.footprint.getWidth());
		final float startY = snap(y, this.footprint.getHeight());
		this.startLayer = layer(startX, startY);
		if (accepts(startX, startY)) {
			return new Vector2(startX, startY);
		}
		final float cellX = (float) Math.floor(startX / CELL) * CELL;
		final float cellY = (float) Math.floor(startY / CELL) * CELL;
		for (int ring = 1; ring <= RINGS; ring++) {
			for (int i = -ring + 1; i <= ring; i++) {
				if (accepts(cellX + (i * CELL), cellY - (ring * CELL))) {
					return new Vector2(this.placeX, this.placeY);
				}
			}
			for (int i = -ring + 1; i <= ring; i++) {
				if (accepts(cellX + (ring * CELL), cellY + (i * CELL))) {
					return new Vector2(this.placeX, this.placeY);
				}
			}
			for (int i = ring - 1; i >= -ring; i--) {
				if (accepts(cellX + (i * CELL), cellY + (ring * CELL))) {
					return new Vector2(this.placeX, this.placeY);
				}
			}
			for (int i = ring - 1; i >= -ring; i--) {
				if (accepts(cellX - (ring * CELL), cellY + (i * CELL))) {
					return new Vector2(this.placeX, this.placeY);
				}
			}
		}
		return new Vector2(startX, startY);
	}

	/**
	 * Where a tree takes root to reach a gold mine within the range, looking from the side of the mine it stands on:
	 * the first grid point in range, in square rings round the nearest one, that takes the tree and that it can walk
	 * to. Null when there is none.
	 */
	public static AbilityPointTarget findRootPlace(final CSimulation simulation, final CUnit tree, final CUnit mine,
			final float range) {
		final RemovablePathingMapInstance ownGround = tree.placement.pathingInstance;
		if (ownGround == null) {
			return searchRootPlace(simulation, tree, mine, range);
		}
		// The ground the tree closes now is open once it has torn itself out.
		ownGround.remove();
		final AbilityPointTarget place = searchRootPlace(simulation, tree, mine, range);
		ownGround.add();
		return place;
	}

	private static AbilityPointTarget searchRootPlace(final CSimulation simulation, final CUnit tree, final CUnit mine,
			final float range) {
		final CUnitType type = tree.getUnitType();
		final double reach = range + type.getCollisionSize() + mine.getUnitType().getCollisionSize();
		final double dx = tree.getX() - mine.getX();
		final double dy = tree.getY() - mine.getY();
		final double distance = StrictMath.sqrt((dx * dx) + (dy * dy));
		final double part = distance == 0 ? 0 : reach / distance;
		final AbilityPointTarget start = new AbilityPointTarget((float) (mine.getX() + (dx * part)),
				(float) (mine.getY() + (dy * part)));
		AbstractCAbilityBuild.roundTargetPoint(start, type);
		final List<CUnit> mines = minesToAvoid(simulation, type);
		final int rings = (int) StrictMath.ceil((2 * reach) / BUILD_GRID) + 1;
		for (int ring = 0; ring <= rings; ring++) {
			for (int row = -ring; row <= ring; row++) {
				final boolean wholeRow = (row == -ring) || (row == ring);
				for (int column = -ring; column <= ring; column += wholeRow ? 1 : 2 * ring) {
					final AbilityPointTarget place = new AbilityPointTarget(start.x + (column * BUILD_GRID),
							start.y + (row * BUILD_GRID));
					AbstractCAbilityBuild.roundTargetPoint(place, type);
					if (isRootPlace(simulation, tree, mine, reach, mines, place)) {
						return place;
					}
				}
			}
		}
		return null;
	}

	private static boolean isRootPlace(final CSimulation simulation, final CUnit tree, final CUnit mine,
			final double reach, final List<CUnit> mines, final AbilityPointTarget place) {
		final double dx = place.x - mine.getX();
		final double dy = place.y - mine.getY();
		return (((dx * dx) + (dy * dy)) <= (reach * reach)) && simulation.getPathingGrid().contains(place.x, place.y)
				&& !isMineNear(mines, place.x, place.y)
				&& !AbstractCAbilityBuild.isBuildGroundObstructed(simulation, tree.getUnitType(),
						tree.getUnitType().getBuildingPathingPixelMap(), false, place.x, place.y, tree, null, false)
				&& simulation.canWalkBetween(tree, tree.getX(), tree.getY(), place.x, place.y);
	}

	private static float snap(final float value, final int cells) {
		return AbstractCAbilityBuild.roundToBuildGrid((int) value, cells);
	}

	/** Whether the building can stand on the grid point of the candidate, which is left in placeX and placeY. */
	private boolean accepts(final float candidateX, final float candidateY) {
		this.placeX = snap(candidateX, this.footprint.getWidth());
		this.placeY = snap(candidateY, this.footprint.getHeight());
		if (!this.grid.contains(this.placeX, this.placeY) || (layer(candidateX, candidateY) != this.startLayer)) {
			return false;
		}
		return !isMineNear(this.minesToAvoid, this.placeX, this.placeY) && groundTakesFootprint();
	}

	/** The gold mines a building that takes gold keeps away from, none for any other; see {@link #isMineNear}. */
	public static List<CUnit> minesToAvoid(final CSimulation simulation, final CUnitType unitType) {
		return keepsAwayFromMines(simulation, unitType) ? liveMines(simulation) : Collections.emptyList();
	}

	public static boolean isMineNear(final List<CUnit> mines, final float x, final float y) {
		for (final CUnit mine : mines) {
			final float dx = mine.getX() - x;
			final float dy = mine.getY() - y;
			if (((dx * dx) + (dy * dy)) <= (HALL_MINE_DISTANCE * HALL_MINE_DISTANCE)) {
				return true;
			}
		}
		return false;
	}

	/** Whether a building that takes gold would stand too near to a gold mine there. */
	public static boolean isTooNearToMine(final CSimulation simulation, final CUnitType unitType, final float x,
			final float y) {
		return isMineNear(minesToAvoid(simulation, unitType), x, y);
	}

	/** The cliff layer; the simulation knows no layer of its own for walkable bridges. */
	private int layer(final float x, final float y) {
		return this.simulation.getTerrainData().getNearestLayerHeight(x, y);
	}

	/** Only the cells the footprint marks as unwalkable or unbuildable need fitting ground. */
	private boolean groundTakesFootprint() {
		final int width = this.footprint.getWidth();
		final int height = this.footprint.getHeight();
		final int minX = this.grid.getCellX(this.placeX) - (width / 2);
		final int minY = this.grid.getCellY(this.placeY) - (height / 2);
		for (int j = 0; j < height; j++) {
			for (int i = 0; i < width; i++) {
				final boolean marked = PathingGrid.isMarkedCell(this.footprint, i, j);
				final int x = minX + i;
				final int y = minY + j;
				if (!marked) {
					continue;
				}
				if ((x < 0) || (y < 0) || (x >= this.grid.getWidth()) || (y >= this.grid.getHeight())) {
					return false;
				}
				final short pathing = this.grid.getCellPathing(x, y);
				for (final CBuildingPathingType prevented : this.unitType.getPreventedPathingTypes()) {
					if (PathingGrid.PathingFlags.isPathingFlag(pathing, prevented)) {
						return false;
					}
				}
				for (final CBuildingPathingType required : this.unitType.getRequiredPathingTypes()) {
					if (!PathingGrid.PathingFlags.isPathingFlag(pathing, required)) {
						return false;
					}
				}
			}
		}
		return true;
	}

	private static boolean keepsAwayFromMines(final CSimulation simulation, final CUnitType unitType) {
		if (HALLS_NEAR_MINES.contains(unitType.getTypeId())) {
			return false;
		}
		for (final War3ID abilityId : unitType.getAbilityList()) {
			final CAbilityType<?> abilityType = simulation.getAbilityData().getAbilityType(abilityId);
			if ((abilityType instanceof CAbilityTypeReturnResources)
					&& ((CAbilityTypeReturnResources) abilityType).isAcceptsGold()) {
				return true;
			}
		}
		return false;
	}

	private static List<CUnit> liveMines(final CSimulation simulation) {
		final List<CUnit> mines = new ArrayList<>();
		for (final CUnit unit : simulation.viewUnitsIncludingNew()) {
			if (!unit.isDead() && !unit.isRemovedFromGame() && !unit.isHidden()
					&& (unit.getFirstAbilityOfType(CAbilityGoldMine.class) != null)) {
				mines.add(unit);
			}
		}
		return mines;
	}
}
