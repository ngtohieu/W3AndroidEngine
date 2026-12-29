package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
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
 * Ground units on the footprint stand in the way as well as the pathing map (the builder left at a removed building
 * site moves a new hall off its place); items and flyers do not.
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
	private final int playerIndex;
	private final ArgbImage footprint;
	private final List<CUnit> minesToAvoid;
	private int startLayer;
	private float placeX;
	private float placeY;
	private final Rectangle footprintArea = new Rectangle();
	private boolean unitFound;
	/** The places for a tree: up to four cells of the rings stand for the same one. */
	private final Set<Vector2> lookedAt = new HashSet<>();

	private CBuildingPlaceSearch(final CSimulation simulation, final CUnitType unitType, final int playerIndex) {
		this.simulation = simulation;
		this.playerIndex = playerIndex;
		this.grid = simulation.getPathingGrid();
		this.unitType = unitType;
		final ArgbImage ownFootprint = unitType.getBuildingPathingPixelMap();
		this.footprint = ownFootprint != null ? ownFootprint
				: AbstractCAbilityBuild.collisionSquare(unitType.getCollisionSize());
		this.minesToAvoid = minesToAvoid(simulation, unitType);
	}

	/** The place for a building asked for at a point of the map. */
	static Vector2 find(final CSimulation simulation, final CUnitType unitType, final int playerIndex, final float x,
			final float y) {
		return new CBuildingPlaceSearch(simulation, unitType, playerIndex).find(x, y);
	}

	private Vector2 find(final float x, final float y) {
		final float startX = snap(x, this.footprint.getWidth());
		final float startY = snap(y, this.footprint.getHeight());
		this.startLayer = layer(startX, startY);
		final Vector2 place = walkRings(startX, startY, this::accepts);
		return place == null ? new Vector2(startX, startY) : place;
	}

	/** Looks at a candidate and leaves the grid point it stands for in placeX and placeY. */
	private interface Candidates {
		boolean accepts(float x, float y);
	}

	/** The grid point of the first candidate that is accepted, from the start outwards; null when none is. */
	private Vector2 walkRings(final float startX, final float startY, final Candidates candidates) {
		if (candidates.accepts(startX, startY)) {
			return new Vector2(this.placeX, this.placeY);
		}
		final float cellX = (float) Math.floor(startX / CELL) * CELL;
		final float cellY = (float) Math.floor(startY / CELL) * CELL;
		for (int ring = 1; ring <= RINGS; ring++) {
			for (int i = -ring + 1; i <= ring; i++) {
				if (candidates.accepts(cellX + (i * CELL), cellY - (ring * CELL))) {
					return new Vector2(this.placeX, this.placeY);
				}
			}
			for (int i = -ring + 1; i <= ring; i++) {
				if (candidates.accepts(cellX + (ring * CELL), cellY + (i * CELL))) {
					return new Vector2(this.placeX, this.placeY);
				}
			}
			for (int i = ring - 1; i >= -ring; i--) {
				if (candidates.accepts(cellX + (i * CELL), cellY + (ring * CELL))) {
					return new Vector2(this.placeX, this.placeY);
				}
			}
			for (int i = ring - 1; i >= -ring; i--) {
				if (candidates.accepts(cellX - (ring * CELL), cellY + (i * CELL))) {
					return new Vector2(this.placeX, this.placeY);
				}
			}
		}
		return null;
	}

	/**
	 * Where a tree takes root to reach a gold mine within the range; null when there is no place. Measured on 1.29: it
	 * walks the rings of a building made by a script from the point 640 from the mine on the side of the tree, and takes
	 * the first place in range that is free of buildings and other players' units. Its own units do not count, as they
	 * step aside, but a paused one on the place found ends the order. A hall keeps away from every other mine, but not
	 * from the one it is to take: the range ends nearer to it.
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
		final CBuildingPlaceSearch search = new CBuildingPlaceSearch(simulation, type, tree.getPlayerIndex());
		final List<CUnit> mines = minesToAvoidBesides(simulation, type, mine);
		// whole steps of the grid from the mine: rounded on the map, the start would be out of reach on two of its sides
		final Vector2 place = search.walkRings(mine.getX() + wholeSteps(dx * part), mine.getY() + wholeSteps(dy * part),
				(x, y) -> search.acceptsRoot(tree, mine, reach, mines, x, y));
		if ((place == null) || search.isPausedUnitOnFootprint(tree)) {
			return null;
		}
		return new AbilityPointTarget(place.x, place.y);
	}

	private static float wholeSteps(final double offset) {
		return (int) (offset / BUILD_GRID) * BUILD_GRID;
	}

	/** Not cut towards the middle of the map as a script's point is: the measured places do not mirror there. */
	private static float nearestStep(final float value, final int cells) {
		final float offset = AbstractCAbilityBuild.roundToBuildGrid(0, cells);
		return ((float) Math.floor(((value - offset) / BUILD_GRID) + 0.5f) * BUILD_GRID) + offset;
	}

	private boolean acceptsRoot(final CUnit tree, final CUnit mine, final double reach, final List<CUnit> mines,
			final float candidateX, final float candidateY) {
		final AbilityPointTarget place = new AbilityPointTarget(nearestStep(candidateX, this.footprint.getWidth()),
				nearestStep(candidateY, this.footprint.getHeight()));
		AbstractCAbilityBuild.roundTargetPoint(place, this.unitType);
		this.placeX = place.x;
		this.placeY = place.y;
		final double dx = place.x - mine.getX();
		final double dy = place.y - mine.getY();
		return (((dx * dx) + (dy * dy)) <= (reach * reach)) && this.lookedAt.add(place) && this.grid.contains(place.x, place.y)
				&& !isMineNear(mines, place.x, place.y)
				&& !AbstractCAbilityBuild.isBuildGroundObstructed(this.simulation, this.unitType, this.footprint, false,
						place.x, place.y, tree, null, false)
				&& this.simulation.canWalkBetween(tree, tree.getX(), tree.getY(), place.x, place.y);
	}

	/** Only units of the tree's own side can stand on a place it was given. */
	private boolean isPausedUnitOnFootprint(final CUnit tree) {
		setFootprintArea();
		return this.simulation.getWorldCollision().intersectsGroundOrSeaUnit(this.footprintArea,
				(unit) -> (unit != tree) && unit.isPaused() && !unit.isBuilding() && !unit.isHidden());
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
		return !isMineNear(this.minesToAvoid, this.placeX, this.placeY) && groundTakesFootprint() && !isUnitOnFootprint();
	}

	private void setFootprintArea() {
		final float width = this.footprint.getWidth() * CELL;
		final float height = this.footprint.getHeight() * CELL;
		this.footprintArea.set(this.placeX - (width / 2), this.placeY - (height / 2), width, height);
	}

	private boolean isUnitOnFootprint() {
		setFootprintArea();
		this.unitFound = false;
		this.simulation.getWorldCollision().enumUnitsInRect(this.footprintArea, (unit) -> {
			final MovementType movementType = unit.getMovementType();
			this.unitFound = !unit.isBuilding() && !unit.isDead() && !unit.isHidden() && (movementType != null)
					&& (movementType != MovementType.FLY) && (movementType != MovementType.DISABLED)
					&& this.footprintArea.contains(unit.getX(), unit.getY())
					&& (!isCritterBesideShop(unit) || blocksWalkingAt(unit));
			return this.unitFound;
		});
		return this.unitFound;
	}

	/**
	 * Measured: a building's footprint is larger than what it closes, and a critter in the open rim moves the Town Hall or
	 * Barracks of a player, but not a neutral shop, which has the same owner as the critter.
	 */
	private boolean isCritterBesideShop(final CUnit unit) {
		return this.simulation.isNeutralPassive(this.playerIndex) && this.simulation.isNeutralPassive(unit.getPlayerIndex());
	}

	/** Whether the unit stands on a cell of the footprint that closes the ground, not in its open rim. */
	private boolean blocksWalkingAt(final CUnit unit) {
		final int column = Math.min(this.footprint.getWidth() - 1, (int) ((unit.getX() - this.footprintArea.x) / CELL));
		final int row = Math.min(this.footprint.getHeight() - 1, (int) ((unit.getY() - this.footprintArea.y) / CELL));
		return PathingGrid.textureBlocksWalking(this.footprint.getRGB(column, this.footprint.getHeight() - 1 - row));
	}

	/** The gold mines a building that takes gold keeps away from, none for any other; see {@link #isMineNear}. */
	public static List<CUnit> minesToAvoid(final CSimulation simulation, final CUnitType unitType) {
		return keepsAwayFromMines(simulation, unitType) ? liveMines(simulation) : Collections.emptyList();
	}

	private static List<CUnit> minesToAvoidBesides(final CSimulation simulation, final CUnitType unitType,
			final CUnit taken) {
		final List<CUnit> mines = minesToAvoid(simulation, unitType);
		if (!mines.contains(taken)) {
			return mines;
		}
		final List<CUnit> others = new ArrayList<>(mines);
		others.remove(taken);
		return others;
	}

	/** Whether the tree can take root there now to take the mine. */
	public static boolean isFreeForRoot(final CSimulation simulation, final CUnit tree, final CUnit mine, final float x,
			final float y) {
		final CUnitType type = tree.getUnitType();
		return !isMineNear(minesToAvoidBesides(simulation, type, mine), x, y) && !AbstractCAbilityBuild
				.isBuildGroundObstructed(simulation, type, type.getBuildingPathingPixelMap(), false, x, y, tree, null, false);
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

	/** The cliff layer, that of a bridge where one lies over it. */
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
