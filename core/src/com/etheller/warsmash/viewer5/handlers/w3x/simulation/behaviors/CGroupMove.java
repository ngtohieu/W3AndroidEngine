package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathPoint;

/**
 * A point order given to several units at once. Measured on 1.29: the units do not all head for the clicked point;
 * each gets a slot of a formation centred on it, rows across the way from the group's centre to the point. The
 * formation has ceil(sqrt(n)) lanes (n lanes up to 3 units), lanes 4 * collision + 60 apart and rows 2 * collision
 * + 78 apart for the largest collision in the group. Units with a lower formation rank take the front rows, then the
 * units already nearest the front; within a row they keep their order from left to right. A group move
 * walks at the speed of its slowest unit still on the way, and a script group order reaches at most 12 units.
 * <p>
 * Every rank begins a row of its own, a row with fewer units than lanes is spread evenly over the whole width with a
 * single unit in the middle, and the mean of all the slots, not the middle of the rows, lies on the point. Units that
 * stand far apart make formations of their own, all on the same point.
 */
public final class CGroupMove {
	public static final int MAX_SCRIPT_GROUP_ORDER_UNITS = 12;
	private static final float LEVEL_ACROSS = 16f;
	/** A unit goes in one formation with those it can walk to over at most this many cells. */
	private static final int FORMATION_CELLS = 40;
	/** A slot further than this from the point, as a unit walks, is not taken. */
	private static final int SLOT_CELLS = 20;
	private static final int SLOT_SEARCH_CELLS = 30;

	private final List<CUnit> members;
	/** Ordered with the formation button on: the slowest unit sets the pace whatever happens to the others. */
	private boolean keepsPace;

	private CGroupMove(final List<CUnit> members, final boolean keepsPace) {
		this.members = members;
		this.keepsPace = keepsPace;
	}

	public static boolean usesFormation(final int orderId) {
		return (orderId == OrderIds.move) || (orderId == OrderIds.smart) || (orderId == OrderIds.attack)
				|| (orderId == OrderIds.AImove);
	}

	public static boolean canTakeSlot(final CUnit unit) {
		return !unit.isMovementDisabled() && !unit.isBuilding() && (unit.getSpeed() > 0);
	}

	/**
	 * The speed the unit walks with in its group. A group ordered without the formation button (by a script or a
	 * computer player) keeps to its slowest unit only while nothing holds up any of its units: with one of them blocked
	 * or in a fight the others walk at their own speed.
	 */
	public float limitSpeed(final CUnit unit, final float speed) {
		float limited = speed;
		for (final CUnit member : this.members) {
			// aboard a transport or taken out of the game a unit keeps the order it had, but is not on the way any more
			if (member.isDead() || member.isLoaded() || member.isRemovedFromGame()
					|| (member.getMoveBehavior() == null)) {
				continue;
			}
			final CBehaviorMove move = member.getMoveBehavior();
			if ((move.getGroup() == this) && (member.getCurrentBehavior() == move)) {
				if (!this.keepsPace && move.isHeldUp()) {
					return speed;
				}
				final float memberSpeed = member.getSpeed();
				if ((member != unit) && (memberSpeed > 0)) {
					limited = Math.min(limited, memberSpeed);
				}
			}
			else if (!this.keepsPace && isFighting(member)) {
				return speed;
			}
		}
		return limited;
	}

	/** Whether the unit left the group's way for a target it met on the attack-move. */
	private boolean isFighting(final CUnit member) {
		final CBehaviorAttackMove attackMove = member.getAttackMoveBehavior();
		return (attackMove != null) && (attackMove.getGroup() == this)
				&& ((member.getCurrentBehavior() instanceof CBehaviorAttack)
						|| ((member.getCurrentBehavior() == member.getMoveBehavior())
								&& (member.getMoveBehavior().getRangedBehavior() instanceof CBehaviorAttack)));
	}

	/**
	 * Links the units whose order just started a plain move, so they walk together. Queued orders and units that are
	 * already doing something else keep their own speed.
	 */
	public static void linkMoving(final List<CUnit> units, final boolean keepsPace) {
		final List<CUnit> moving = new ArrayList<>();
		for (final CUnit unit : units) {
			if (((unit.getMoveBehavior() != null) && (unit.getCurrentBehavior() == unit.getMoveBehavior()))
					|| (unit.getCurrentBehavior() instanceof CBehaviorAttackMove)) {
				moving.add(unit);
			}
		}
		if (moving.size() < 2) {
			return;
		}
		final CGroupMove group = new CGroupMove(moving, keepsPace);
		float pointX = 0;
		float pointY = 0;
		int pointWalkers = 0;
		for (final CUnit unit : moving) {
			final CPathPoint goal = pointGoal(unit);
			if (goal != null) {
				pointX += goal.x;
				pointY += goal.y;
				pointWalkers++;
			}
		}
		for (final CUnit unit : moving) {
			final CPathPoint goal = pointGoal(unit);
			final boolean lane = (goal != null) && (pointWalkers > 1);
			final float laneX = lane ? goal.x - (pointX / pointWalkers) : 0;
			final float laneY = lane ? goal.y - (pointY / pointWalkers) : 0;
			if (unit.getCurrentBehavior() instanceof CBehaviorAttackMove) {
				((CBehaviorAttackMove) unit.getCurrentBehavior()).joinGroup(group, laneX, laneY);
				continue;
			}
			final CBehaviorMove move = unit.getMoveBehavior();
			move.setGroup(group);
			move.setLane(laneX, laneY);
		}
	}

	private static CPathPoint pointGoal(final CUnit unit) {
		if (unit.getCurrentBehavior() instanceof CBehaviorAttackMove) {
			final AbilityTarget target = ((CBehaviorAttackMove) unit.getCurrentBehavior()).getTarget();
			return target == null ? null : new CPathPoint(target.getX(), target.getY());
		}
		return unit.getMoveBehavior().getPointGoal();
	}

	/** Slot of each unit as x, y pairs in the order of the list. */
	public static float[] slots(final CSimulation simulation, final List<CUnit> units, final float targetX,
			final float targetY) {
		final float[] result = new float[units.size() * 2];
		final boolean[] placed = new boolean[units.size()];
		for (int i = 0; i < placed.length; i++) {
			if (placed[i]) {
				continue;
			}
			final List<Integer> formation = formationOf(simulation, units, i, placed);
			final List<CUnit> members = new ArrayList<>(formation.size());
			for (final int member : formation) {
				members.add(units.get(member));
			}
			final float[] slots = formationSlots(simulation, members, targetX, targetY);
			for (int k = 0; k < formation.size(); k++) {
				result[formation.get(k) * 2] = slots[k * 2];
				result[(formation.get(k) * 2) + 1] = slots[(k * 2) + 1];
			}
		}
		return result;
	}

	/** The units that go in one formation with the first: those near enough to it, or to another one of them. */
	private static List<Integer> formationOf(final CSimulation simulation, final List<CUnit> units, final int first,
			final boolean[] placed) {
		final List<Integer> formation = new ArrayList<>();
		formation.add(first);
		placed[first] = true;
		for (int k = 0; (k < formation.size()) && (formation.size() < units.size()); k++) {
			final CUnit member = units.get(formation.get(k));
			final MovementType movementType = member.getMovementType();
			final float collisionSize = member.getUnitType().getCollisionSize();
			WalkDistances distances = null;
			for (int i = 0; i < placed.length; i++) {
				final CUnit other = units.get(i);
				if (placed[i] || (StrictMath.hypot(other.getX() - member.getX(),
						other.getY() - member.getY()) > (FORMATION_CELLS * 32f))) {
					continue;
				}
				boolean near = !walksOnGround(movementType) || WalkDistances.isLineFree(simulation.getPathingGrid(),
						movementType, collisionSize, member.getX(), member.getY(), other.getX(), other.getY());
				if (!near) {
					if (distances == null) {
						distances = new WalkDistances(simulation.getPathingGrid(), movementType, collisionSize,
								member.getX(), member.getY(), FORMATION_CELLS);
					}
					near = distances.reachesNear(other.getX(), other.getY());
				}
				if (near) {
					formation.add(i);
					placed[i] = true;
				}
			}
		}
		formation.sort(null);
		return formation;
	}

	private static boolean walksOnGround(final MovementType movementType) {
		return (movementType != null) && (movementType != MovementType.FLY) && (movementType != MovementType.DISABLED);
	}

	private static float[] formationSlots(final CSimulation simulation, final List<CUnit> units, final float targetX,
			final float targetY) {
		final int n = units.size();
		final float[] result = new float[n * 2];
		if (n == 1) {
			result[0] = targetX;
			result[1] = targetY;
			return result;
		}
		float centerX = 0;
		float centerY = 0;
		float maxCollision = 0;
		for (final CUnit unit : units) {
			centerX += unit.getX();
			centerY += unit.getY();
			maxCollision = Math.max(maxCollision, unit.getUnitType().getCollisionSize());
		}
		centerX /= n;
		centerY /= n;
		float dirX = targetX - centerX;
		float dirY = targetY - centerY;
		final float length = (float) StrictMath.hypot(dirX, dirY);
		if (length < 1) {
			final double facing = StrictMath.toRadians(units.get(0).getFacing());
			dirX = (float) StrictMath.cos(facing);
			dirY = (float) StrictMath.sin(facing);
		}
		else {
			dirX /= length;
			dirY /= length;
		}
		final float leftX = -dirY;
		final float leftY = dirX;
		final float[] along = new float[n];
		final float[] side = new float[n];
		final int[] rank = new int[n];
		final Integer[] order = new Integer[n];
		for (int i = 0; i < n; i++) {
			final CUnit unit = units.get(i);
			final float offsetX = unit.getX() - centerX;
			final float offsetY = unit.getY() - centerY;
			along[i] = (offsetX * dirX) + (offsetY * dirY);
			side[i] = (offsetX * leftX) + (offsetY * leftY);
			rank[i] = simulation.getUnitData().getFormationRank(unit.getTypeId());
			order[i] = i;
		}
		Arrays.sort(order, (a, b) -> {
			if (rank[a] != rank[b]) {
				return Integer.compare(rank[a], rank[b]);
			}
			return Float.compare(along[b], along[a]);
		});
		final boolean far = length >= CBehaviorMove.SHARED_ROUTE_MIN_DISTANCE;
		final int lanes = n <= 3 ? n : (int) Math.ceil(Math.sqrt(n));
		final float laneSpacing = (4 * maxCollision) + 60;
		final float rowSpacing = (2 * maxCollision) + 78;
		int widest = 0;
		for (int from = 0; from < n; from = rankEnd(order, rank, from)) {
			widest = Math.max(widest, Math.min(lanes, rankEnd(order, rank, from) - from));
		}
		final float width = (widest - 1) * laneSpacing;
		final float[] alongOffset = new float[n];
		final float[] sideOffset = new float[n];
		float rowsWalked = 0;
		int row = 0;
		for (int rankStart = 0; rankStart < n; rankStart = rankEnd(order, rank, rankStart)) {
			final int rankEnd = rankEnd(order, rank, rankStart);
			for (int from = rankStart; from < rankEnd; from += lanes) {
				final int to = Math.min(rankEnd, from + lanes);
				final int count = to - from;
				Arrays.sort(order, from, to, (a, b) -> Float.compare(side[b], side[a]));
				if (far) {
					frontFirstWithinReach(order, from, to, side, along);
				}
				for (int k = 0; k < count; k++) {
					final int index = order[from + k];
					alongOffset[index] = -row * rowSpacing;
					sideOffset[index] = count == 1 ? 0 : (width / 2f) - ((k * width) / (count - 1));
				}
				rowsWalked += row * count;
				row++;
			}
		}
		final float middle = (rowsWalked / n) * rowSpacing;
		for (int i = 0; i < n; i++) {
			final float ahead = alongOffset[i] + middle;
			result[i * 2] = targetX + (dirX * ahead) + (leftX * sideOffset[i]);
			result[(i * 2) + 1] = targetY + (dirY * ahead) + (leftY * sideOffset[i]);
		}
		keepWithinWalk(simulation, units, targetX, targetY, result);
		return result;
	}

	/** Where the units of the rank that begins at this place of the order end. */
	private static int rankEnd(final Integer[] order, final int[] rank, final int from) {
		int end = from + 1;
		while ((end < order.length) && (rank[order[end]] == rank[order[from]])) {
			end++;
		}
		return end;
	}

	/**
	 * A slot in a wall or behind one: a unit that cannot walk there from the point takes the nearest place it can walk
	 * to, and one that would have to go a long way round takes the point itself.
	 */
	private static void keepWithinWalk(final CSimulation simulation, final List<CUnit> units, final float targetX,
			final float targetY, final float[] slots) {
		final PathingGrid grid = simulation.getPathingGrid();
		// one for each kind of walker, since all of them ask from the same point
		final List<WalkDistances> fromPoint = new ArrayList<>();
		for (int i = 0; i < units.size(); i++) {
			final MovementType movementType = units.get(i).getMovementType();
			final float collisionSize = units.get(i).getUnitType().getCollisionSize();
			final float x = slots[i * 2];
			final float y = slots[(i * 2) + 1];
			if (!walksOnGround(movementType) || !grid.isPathable(targetX, targetY, movementType, collisionSize)) {
				continue;
			}
			final boolean lineFree = WalkDistances.isLineFree(grid, movementType, collisionSize, targetX, targetY, x, y);
			if (lineFree && (StrictMath.hypot(x - targetX, y - targetY) <= (SLOT_CELLS * 32f))) {
				continue;
			}
			WalkDistances distances = null;
			for (final WalkDistances known : fromPoint) {
				if (known.isFor(movementType, collisionSize)) {
					distances = known;
				}
			}
			if (distances == null) {
				distances = new WalkDistances(grid, movementType, collisionSize, targetX, targetY, SLOT_SEARCH_CELLS);
				fromPoint.add(distances);
			}
			final float cells = distances.cellsTo(x, y);
			if (cells <= SLOT_CELLS) {
				continue;
			}
			final float[] instead = cells == Float.POSITIVE_INFINITY ? distances.nearestReached(x, y)
					: new float[] { targetX, targetY };
			slots[i * 2] = instead[0];
			slots[(i * 2) + 1] = instead[1];
		}
	}

	/**
	 * Measured: on a long way units standing within a few steps of each other across the way count as level, and the
	 * one further ahead takes the lane to the left.
	 */
	private static void frontFirstWithinReach(final Integer[] order, final int from, final int to, final float[] side,
			final float[] along) {
		int start = from;
		while (start < to) {
			int end = start + 1;
			while ((end < to) && ((side[order[end - 1]] - side[order[end]]) < LEVEL_ACROSS)) {
				end++;
			}
			Arrays.sort(order, start, end, (a, b) -> Float.compare(along[b], along[a]));
			start = end;
		}
	}

	public interface PointOrderAction {
		boolean order(CUnit unit, float x, float y);
	}

	/**
	 * Orders the units to the point as one group: units that can walk take formation slots for a move or attack-move,
	 * the rest get the point itself.
	 */
	public static boolean order(final CSimulation simulation, final List<CUnit> units, final int orderId,
			final float x, final float y, final PointOrderAction action) {
		final List<CUnit> walkers = new ArrayList<>();
		if (usesFormation(orderId)) {
			for (final CUnit unit : units) {
				if (canTakeSlot(unit)) {
					walkers.add(unit);
				}
			}
		}
		final float[] slots = slots(simulation, walkers, x, y);
		boolean accepted = false;
		for (final CUnit unit : units) {
			final int index = walkers.indexOf(unit);
			if (index >= 0) {
				accepted |= action.order(unit, slots[index * 2], slots[(index * 2) + 1]);
			}
			else {
				accepted |= action.order(unit, x, y);
			}
		}
		linkMoving(walkers, false);
		return units.isEmpty() || accepted;
	}
}
