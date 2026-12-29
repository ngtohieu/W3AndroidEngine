package com.etheller.warsmash.parsers.jass.ai;

import static com.etheller.warsmash.parsers.jass.ai.AIUnits.distance;
import static com.etheller.warsmash.parsers.jass.ai.AIUnits.distanceToSegment;

import java.util.Iterator;
import java.util.List;

import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CBuildingPlaceSearch;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.BuildOnBuildingIntersector;

/**
 * Structures the computer player builds: choosing the worker, finding the place in a town and following the worker
 * until the structure is laid down.
 */
final class AIConstruction {
	private static final float BUILDING_GAP = 96f;
	private static final int BUILD_JOB_TIMEOUT_TICKS = CTimer.wholeSteps(90);
	private static final int BUILD_JOB_GRACE_TICKS = CTimer.wholeSteps(2);

	/** Fewer open cells than this are no room for even the smallest structure and the search for its place. */
	private static final int ROOM_CELLS = 64;
	private static final int ROOM_REACH = 12;
	private static final float EXPANSION_HALL_LONG = 576f;
	private static final float EXPANSION_HALL_SHORT = 512f;

	private AIConstruction() {
	}

	/**
	 * @param type null for any worker that can build
	 * @param byDistance whether the nearest worker wins, or the first in the order units are claimed in
	 */
	static CUnit findBuilder(final AIController ai, final CUnitType type, final float x, final float y,
			final int preferredTown, final boolean byDistance) {
		CUnit best = null;
		float bestScore = Float.MAX_VALUE;
		for (final CUnit unit : AIUnits.inClaimOrder(ai)) {
			if (!ai.isOurs(unit) || unit.isHidden() || ai.isBuildJobWorker(unit) || AIUnits.isBuilding(unit)
					|| ai.attackCaptain.isMember(unit)) {
				continue;
			}
			final AbstractCAbilityBuild build = AIUnits.getBuildAbility(unit);
			if ((build == null) || ((type != null) && !build.getStructuresBuilt().contains(type.getTypeId()))) {
				continue;
			}
			float score = byDistance ? distance(x, y, unit.getX(), unit.getY()) : 0;
			final int[] job = ai.harvestJobs.get(unit);
			if (job == null) {
				score -= 4000;
			}
			else if (job[0] == AIHarvest.WOOD) {
				score -= 2000;
			}
			if ((preferredTown != -1) && (AITowns.townOf(ai, unit.getX(), unit.getY()) != preferredTown)) {
				score += 3000;
			}
			if ((score < bestScore) && !isWalledIn(ai, unit)) {
				bestScore = score;
				best = unit;
			}
		}
		return best;
	}

	/**
	 * A worker that structures laid down around it have shut in never gets to a site: chosen again after each failed
	 * way, it would keep the player from building anything.
	 */
	private static boolean isWalledIn(final AIController ai, final CUnit worker) {
		final PathingGrid grid = ai.simulation.getPathingGrid();
		final MovementType movement = worker.getMovementType();
		final int left = grid.getCellX(worker.getX()) - ROOM_REACH;
		final int top = grid.getCellY(worker.getY()) - ROOM_REACH;
		if (!isOpen(grid, movement, left + ROOM_REACH, top + ROOM_REACH)) {
			// a Wisp in its tree or an Acolyte at its mine stands on blocked ground and leaves it when ordered
			return false;
		}
		final int size = (2 * ROOM_REACH) + 1;
		final boolean[] seen = new boolean[size * size];
		final int[] cells = new int[ROOM_CELLS];
		cells[0] = (ROOM_REACH * size) + ROOM_REACH;
		seen[cells[0]] = true;
		int found = 1;
		for (int i = 0; i < found; i++) {
			final int x = cells[i] % size;
			final int y = cells[i] / size;
			if ((x == 0) || (y == 0) || (x == (size - 1)) || (y == (size - 1))) {
				return false;
			}
			for (int side = 0; side < 4; side++) {
				final int nx = x + (side == 0 ? 1 : side == 1 ? -1 : 0);
				final int ny = y + (side == 2 ? 1 : side == 3 ? -1 : 0);
				final int cell = (ny * size) + nx;
				if (seen[cell] || !isOpen(grid, movement, left + nx, top + ny)) {
					continue;
				}
				if (found == ROOM_CELLS) {
					return false;
				}
				seen[cell] = true;
				cells[found++] = cell;
			}
		}
		return true;
	}

	private static boolean isOpen(final PathingGrid grid, final MovementType movement, final int x, final int y) {
		return (x >= 0) && (y >= 0) && (x < grid.getWidth()) && (y < grid.getHeight())
				&& movement.isPathable(grid.getCellPathing(x, y));
	}

	static boolean buildStructures(final AIController ai, final int qty, final CUnitType type, final int townId) {
		if (!AIProduction.requirementsMet(ai, type)) {
			return false;
		}
		// Measured: one builder at a time; until it has laid its structure down, another structure is refused.
		if (AIProduction.canAfford(ai, type) && hasBuilderOnTheWay(ai)) {
			return false;
		}
		int started = 0;
		for (int i = 0; i < qty; i++) {
			if (!AIProduction.canAfford(ai, type)) {
				// Measured: short of money it is still true, with nothing started.
				return true;
			}
			AITown town = AITowns.getTown(ai, townId == -1 ? 0 : townId);
			if (type.isCanBeBuiltOnThem() && (townId == -1)) {
				town = AITowns.townNeedingOverlay(ai);
			}
			if (town == null) {
				break;
			}
			final CUnit builder = findBuilder(ai, type, town.getCenterX(), town.getCenterY(), town.getId(), false);
			if (builder == null) {
				break;
			}
			final AbilityPointTarget location;
			if (type.isCanBeBuiltOnThem() || (type.getClassifications().contains(CUnitClassification.TOWNHALL)
					&& !AITowns.townHasHall(ai, town.getId()))) {
				location = findTownStructureLocation(ai, type, builder, town);
			}
			else {
				location = findBuildLocation(ai, type, builder, town);
			}
			if ((location == null) || !orderBuild(ai, builder, type, location, town.getId())) {
				break;
			}
			started++;
		}
		return started > 0;
	}

	static boolean orderBuild(final AIController ai, final CUnit builder, final CUnitType type,
			final AbilityPointTarget location, final int town) {
		if (!builder.order(ai.simulation, type.getTypeId().getValue(), location)) {
			return false;
		}
		ai.harvestJobs.remove(builder);
		ai.buildJobs.add(
				new AIBuildJob(builder, type, location.x, location.y, town, ai.simulation.getGameTurnTick()));
		ai.countCache.clear();
		return true;
	}

	static boolean isLaidDown(final AIController ai, final AIBuildJob job) {
		for (final CUnit unit : ai.simulation.getUnits()) {
			if (ai.isOurs(unit) && unit.getTypeId().equals(job.getTypeId())
					&& (distance(unit.getX(), unit.getY(), job.getX(), job.getY()) < 64)) {
				return true;
			}
		}
		return false;
	}

	private static boolean hasBuilderOnTheWay(final AIController ai) {
		updateBuildJobs(ai);
		return !ai.buildJobs.isEmpty();
	}

	static boolean isBuilderOnTheWayTo(final AIController ai, final AITown town) {
		for (final AIBuildJob job : ai.buildJobs) {
			if (job.getTown() == town.getId()) {
				return true;
			}
		}
		return false;
	}

	static boolean canBeBuiltByUs(final AIController ai, final CUnitType type) {
		for (final CUnit unit : ai.simulation.getUnits()) {
			if (ai.isOurs(unit)) {
				final AbstractCAbilityBuild build = AIUnits.getBuildAbility(unit);
				if ((build != null) && build.getStructuresBuilt().contains(type.getTypeId())) {
					return true;
				}
			}
		}
		return false;
	}

	static void updateBuildJobs(final AIController ai) {
		final int tick = ai.simulation.getGameTurnTick();
		for (final Iterator<AIBuildJob> iterator = ai.buildJobs.iterator(); iterator.hasNext();) {
			final AIBuildJob job = iterator.next();
			final CUnit worker = job.getWorker();
			boolean finished = !ai.isOurs(worker) || isLaidDown(ai, job)
					|| ((tick - job.getIssuedTick()) > BUILD_JOB_TIMEOUT_TICKS);
			if (!finished && ((tick - job.getIssuedTick()) > BUILD_JOB_GRACE_TICKS)) {
				final COrder order = worker.getCurrentOrder();
				finished = (order == null) || (order.getOrderId() != job.getTypeId().getValue());
				finished &= !AIUnits.isBuilding(worker);
			}
			if (finished) {
				iterator.remove();
			}
		}
	}

	private static int halfWidth(final CUnitType type) {
		final ArgbImage map = type.getBuildingPathingPixelMap();
		return map == null ? 64 : (map.getWidth() * 16);
	}

	private static int halfHeight(final CUnitType type) {
		final ArgbImage map = type.getBuildingPathingPixelMap();
		return map == null ? 64 : (map.getHeight() * 16);
	}

	private static boolean isObstructed(final AIController ai, final CUnitType type, final CUnit builder,
			final float x, final float y) {
		return AbstractCAbilityBuild.isBuildLocationObstructed(ai.simulation, type, type.getBuildingPathingPixelMap(),
				type.isCanBeBuiltOnThem(), x, y, builder, BuildOnBuildingIntersector.INSTANCE.reset(x, y));
	}

	/** The same without the distance to gold mines. */
	private static boolean isGroundObstructed(final AIController ai, final CUnitType type, final CUnit builder,
			final float x, final float y) {
		return AbstractCAbilityBuild.isBuildGroundObstructed(ai.simulation, type, type.getBuildingPathingPixelMap(),
				type.isCanBeBuiltOnThem(), x, y, builder, BuildOnBuildingIntersector.INSTANCE.reset(x, y), false);
	}

	private static boolean overlapsBuildJob(final AIController ai, final CUnitType type, final float x,
			final float y) {
		for (final AIBuildJob job : ai.buildJobs) {
			if ((Math.abs(job.getX() - x) < (halfWidth(type) + halfWidth(job.getType()) + 64))
					&& (Math.abs(job.getY() - y) < (halfHeight(type) + halfHeight(job.getType()) + 64))) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Haunted mines go on the gold mine, town halls at a mining distance from it; the start town's hall goes back
	 * to the start location.
	 */
	static AbilityPointTarget findTownStructureLocation(final AIController ai, final CUnitType type,
			final CUnit builder, final AITown town) {
		if (type.isCanBeBuiltOnThem()) {
			return town.getMine() == null ? null : new AbilityPointTarget(town.getMine().getX(), town.getMine().getY());
		}
		if (town.getId() == 0) {
			final AbilityPointTarget start = new AbilityPointTarget(town.getX(), town.getY());
			AbstractCAbilityBuild.roundTargetPoint(start, type);
			if (!isObstructed(ai, type, builder, start.x, start.y)) {
				return start;
			}
		}
		final CUnit mine = town.getMine();
		if (mine == null) {
			return null;
		}
		final float minRadius = halfWidth(mine.getUnitType()) + halfWidth(type) + 160;
		final float middleX = mapCenterX(ai) - mine.getX();
		final float middleY = mapCenterY(ai) - mine.getY();
		float awayAngle = (float) StrictMath.atan2(middleY, middleX);
		if (town.getId() != 0) {
			// Measured: an expansion's hall stands on a diagonal from its mine, in the quarter towards the map's middle.
			// Which of the two offsets is the longer one is not measured: here the one along the longer way to the middle.
			final boolean wide = Math.abs(middleX) >= Math.abs(middleY);
			final float offsetX = (wide ? EXPANSION_HALL_LONG : EXPANSION_HALL_SHORT) * ((middleX < 0) ? -1 : 1);
			final float offsetY = (wide ? EXPANSION_HALL_SHORT : EXPANSION_HALL_LONG) * ((middleY < 0) ? -1 : 1);
			final AbilityPointTarget diagonal = new AbilityPointTarget(mine.getX() + offsetX, mine.getY() + offsetY);
			AbstractCAbilityBuild.roundTargetPoint(diagonal, type);
			if (isSiteFree(ai, type, builder, CBuildingPlaceSearch.minesToAvoid(ai.simulation, type), diagonal)) {
				return diagonal;
			}
			awayAngle = (float) StrictMath.atan2(offsetY, offsetX);
		}
		return searchLocation(ai, type, builder, mine.getX(), mine.getY(), minRadius, minRadius + 384, awayAngle,
				null);
	}

	/** Whether nothing stands there, nobody is about to build there and a cell of room is left around it. */
	private static boolean isSiteFree(final AIController ai, final CUnitType type, final CUnit builder,
			final List<CUnit> minesToAvoid, final AbilityPointTarget point) {
		return (type.isCanBeBuiltOnThem() || !CBuildingPlaceSearch.isMineNear(minesToAvoid, point.x, point.y))
				&& !overlapsBuildJob(ai, type, point.x, point.y)
				&& !isGroundObstructed(ai, type, builder, point.x, point.y)
				&& (type.isCanBeBuiltOnThem() || (!isGroundObstructed(ai, type, builder, point.x + BUILDING_GAP, point.y)
						&& !isGroundObstructed(ai, type, builder, point.x - BUILDING_GAP, point.y)
						&& !isGroundObstructed(ai, type, builder, point.x, point.y + BUILDING_GAP)
						&& !isGroundObstructed(ai, type, builder, point.x, point.y - BUILDING_GAP)));
	}

	private static float mapCenterX(final AIController ai) {
		final PathingGrid grid = ai.simulation.getPathingGrid();
		return (grid.getWorldX(0) + grid.getWorldX(grid.getWidth() - 1)) / 2;
	}

	private static float mapCenterY(final AIController ai) {
		final PathingGrid grid = ai.simulation.getPathingGrid();
		return (grid.getWorldY(0) + grid.getWorldY(grid.getHeight() - 1)) / 2;
	}

	private static AbilityPointTarget findBuildLocation(final AIController ai, final CUnitType type,
			final CUnit builder, final AITown town) {
		final float cx = town.getCenterX();
		final float cy = town.getCenterY();
		final CUnit mine = town.getMine();
		float preferredAngle = (float) StrictMath.atan2(mapCenterY(ai) - cy, mapCenterX(ai) - cx);
		if (mine != null) {
			preferredAngle = (float) StrictMath.atan2(cy - mine.getY(), cx - mine.getX());
		}
		final float minRadius = Math.max(256f, 160f + halfWidth(type) + 128f);
		return searchLocation(ai, type, builder, cx, cy, minRadius, 1800f, preferredAngle, mine);
	}

	/**
	 * Rings outward from the center, starting each ring at the preferred angle, for the first spot that is free
	 * with a cell of room around it, keeps clear of the gold mine and of the path between mine and hall, and is
	 * not taken by another worker's pending building. A hall keeps the distance to gold mines that an order asks for,
	 * from its own place, not from the room around it.
	 */
	private static AbilityPointTarget searchLocation(final AIController ai, final CUnitType type,
			final CUnit builder, final float cx, final float cy, final float minRadius, final float maxRadius,
			final float preferredAngle, final CUnit avoidMine) {
		final AbilityPointTarget point = new AbilityPointTarget(0, 0);
		final List<CUnit> minesToAvoid = CBuildingPlaceSearch.minesToAvoid(ai.simulation, type);
		final float size = Math.max(halfWidth(type), halfHeight(type));
		for (float radius = minRadius; radius <= maxRadius; radius += 64f) {
			final int steps = Math.max(8, (int) ((2 * Math.PI * radius) / 96f));
			for (int step = 0; step < steps; step++) {
				final int side = ((step & 1) == 0) ? 1 : -1;
				final double angle = preferredAngle + (side * ((step + 1) / 2) * ((2 * Math.PI) / steps));
				point.x = cx + (float) (StrictMath.cos(angle) * radius);
				point.y = cy + (float) (StrictMath.sin(angle) * radius);
				AbstractCAbilityBuild.roundTargetPoint(point, type);
				if (avoidMine != null) {
					final float mineDistance = distance(point.x, point.y, avoidMine.getX(), avoidMine.getY());
					if ((mineDistance < (size + 320f))
							|| (distanceToSegment(point.x, point.y, cx, cy, avoidMine.getX(), avoidMine.getY()) < (size
									+ 160f))) {
						continue;
					}
				}
				if (ai.attackCaptain.isHomeSet() && (distance(point.x, point.y, ai.attackCaptain.getHomeX(),
						ai.attackCaptain.getHomeY()) < (size + 400f))) {
					continue;
				}
				if (!isSiteFree(ai, type, builder, minesToAvoid, point)) {
					continue;
				}
				return new AbilityPointTarget(point.x, point.y);
			}
		}
		return null;
	}
}
