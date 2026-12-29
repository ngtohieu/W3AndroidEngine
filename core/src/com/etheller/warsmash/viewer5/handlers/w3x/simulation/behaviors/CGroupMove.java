package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathPoint;

/**
 * A point order given to several units at once. Measured on 1.29: the units do not all head for the clicked point;
 * each gets a slot of a formation centred on it, rows across the way from the group's centre to the point. The
 * formation has ceil(sqrt(n)) lanes (n lanes up to 3 units); a rank of four takes one row where there are three.
 * Units with a lower formation rank take the front rows, then the units already nearest the front; within a row they
 * keep their order from left to right. A group move walks at the speed of its slowest unit still on the way, and a
 * script group order reaches at most 12 units.
 * <p>
 * Every rank begins a row of its own and is spaced by the largest of its units alone, F being the width of the cells
 * that one covers: lanes 2 * F + 64 apart, its rows F + 80 apart, and 176 to the next rank whatever the sizes. A row
 * of two units or more is spread so that its outer edges are level with those of the widest rank, a single unit is in
 * the middle, and the mean of all the slots, not the middle of the rows, lies on the point. Units that stand far
 * apart make formations of their own, all on the same point.
 */
public final class CGroupMove {
	public static final int MAX_SCRIPT_GROUP_ORDER_UNITS = 12;
	private static final float LEVEL_ACROSS = 16f;
	private static final float CELL = 32f;
	private static final float LANE_GAP = 64f;
	private static final float ROW_GAP = 80f;
	private static final float RANK_GAP = 176f;
	/** A unit goes in one formation with those it can walk to over at most this many cells. */
	private static final int FORMATION_CELLS = 40;
	/** A slot further than this from the point, as a unit walks, is not taken. */
	private static final int SLOT_CELLS = 20;
	private static final int SLOT_SEARCH_CELLS = 30;
	/** Slots further apart than this along the way are in different rows. */
	private static final float SAME_ROW = 16f;

	private final List<CUnit> members;
	/** Ordered with the formation button on: the slowest unit sets the pace whatever happens to the others. */
	private boolean keepsPace;
	/** The way from the middle of the units to the middle of their slots, of length 1; 0 in a save from before this was kept. */
	@SavedDefault("0")
	private float directionX;
	@SavedDefault("0")
	private float directionY;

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

	/**
	 * Whether a unit of a row further to the front stands before this one, where it would walk into it, and has yet to
	 * set out. One that something holds up is not waited for.
	 */
	boolean hasOneBefore(final CUnit unit, final CBehaviorMove move) {
		final float slot = move.getSlotAlong(this.directionX, this.directionY) + SAME_ROW;
		for (final CUnit member : this.members) {
			if ((member == unit) || member.isDead() || member.isLoaded() || member.isRemovedFromGame()
					|| !CBehaviorMove.isUnderWay(member)) {
				continue;
			}
			final CBehaviorMove other = (CBehaviorMove) member.getCurrentBehavior();
			if ((other.getGroup() != this) || !other.isYetToSetOut() || other.isHeldUp()
					|| (other.getSlotAlong(this.directionX, this.directionY) <= slot)) {
				continue;
			}
			final float x = member.getX() - unit.getX();
			final float y = member.getY() - unit.getY();
			if ((((x * this.directionX) + (y * this.directionY)) > 0)
					&& (Math.abs((x * this.directionY) - (y * this.directionX)) < (unit.getUnitType().getCollisionSize()
							+ member.getUnitType().getCollisionSize()))) {
				return true;
			}
		}
		return false;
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
		float wayX = 0;
		float wayY = 0;
		int pointWalkers = 0;
		for (final CUnit unit : moving) {
			final CPathPoint goal = pointGoal(unit);
			if (goal != null) {
				pointX += goal.x;
				pointY += goal.y;
				wayX += goal.x - unit.getX();
				wayY += goal.y - unit.getY();
				pointWalkers++;
			}
		}
		final float length = (float) Math.sqrt((wayX * wayX) + (wayY * wayY));
		if (length > 0) {
			group.directionX = wayX / length;
			group.directionY = wayY / length;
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
		for (final CUnit unit : units) {
			centerX += unit.getX();
			centerY += unit.getY();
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
		float halfWidth = 0;
		for (int from = 0; from < n; from = rankEnd(order, rank, from)) {
			final int end = rankEnd(order, rank, from);
			final float footprint = footprint(units, order, from, end);
			final int inRow = inRow(end - from, lanes);
			halfWidth = Math.max(halfWidth, (((inRow - 1) * laneSpacing(footprint)) + footprint) / 2);
		}
		final float[] alongOffset = new float[n];
		final float[] sideOffset = new float[n];
		float along0 = 0;
		float alongSum = 0;
		for (int rankStart = 0; rankStart < n; rankStart = rankEnd(order, rank, rankStart)) {
			final int rankEnd = rankEnd(order, rank, rankStart);
			final float footprint = footprint(units, order, rankStart, rankEnd);
			final int inRow = inRow(rankEnd - rankStart, lanes);
			final float half = halfWidth - (footprint / 2);
			for (int from = rankStart; from < rankEnd; from += inRow) {
				final int to = Math.min(rankEnd, from + inRow);
				final int count = to - from;
				if (from > 0) {
					along0 -= from == rankStart ? RANK_GAP : footprint + ROW_GAP;
				}
				Arrays.sort(order, from, to, (a, b) -> Float.compare(side[b], side[a]));
				if (far) {
					frontFirstWithinReach(order, from, to, side, along);
				}
				for (int k = 0; k < count; k++) {
					final int index = order[from + k];
					alongOffset[index] = along0;
					sideOffset[index] = count == 1 ? 0 : half - ((k * 2 * half) / (count - 1));
				}
				alongSum += along0 * count;
			}
		}
		for (int i = 0; i < n; i++) {
			final float ahead = alongOffset[i] - (alongSum / n);
			result[i * 2] = targetX + (dirX * ahead) + (leftX * sideOffset[i]);
			result[(i * 2) + 1] = targetY + (dirY * ahead) + (leftY * sideOffset[i]);
		}
		keepWithinWalk(simulation, units, targetX, targetY, result);
		return result;
	}

	private static int inRow(final int rankSize, final int lanes) {
		return (rankSize == 4) && (lanes == 3) ? 4 : Math.min(lanes, rankSize);
	}

	/** The width of the cells the largest of these units covers. */
	private static float footprint(final List<CUnit> units, final Integer[] order, final int from, final int to) {
		float collision = 0;
		for (int i = from; i < to; i++) {
			collision = Math.max(collision, units.get(order[i]).getUnitType().getCollisionSize());
		}
		return footprint(collision);
	}

	private static float footprint(final float collision) {
		return (float) StrictMath.ceil((2 * collision) / CELL) * CELL;
	}

	private static float laneSpacing(final float footprint) {
		return (2 * footprint) + LANE_GAP;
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
	 * to, and one that would have to go a long way round takes the point itself. A group larger than any the
	 * original orders at once would crowd there: its slots may lie further off where nothing is in the way, and each of its
	 * units that cannot have its slot takes the nearest place nobody else has been given.
	 */
	private static void keepWithinWalk(final CSimulation simulation, final List<CUnit> units, final float targetX,
			final float targetY, final float[] slots) {
		final PathingGrid grid = simulation.getPathingGrid();
		// one for each kind of walker, since all of them ask from the same point
		final List<WalkDistances> fromPoint = new ArrayList<>();
		final boolean large = units.size() > MAX_SCRIPT_GROUP_ORDER_UNITS;
		for (int i = 0; i < units.size(); i++) {
			final MovementType movementType = units.get(i).getMovementType();
			final float collisionSize = units.get(i).getUnitType().getCollisionSize();
			final float x = slots[i * 2];
			final float y = slots[(i * 2) + 1];
			if (!walksOnGround(movementType) || !grid.isPathable(targetX, targetY, movementType, collisionSize)) {
				continue;
			}
			final boolean lineFree = WalkDistances.isLineFree(grid, movementType, collisionSize, targetX, targetY, x, y);
			if (lineFree && (large || (StrictMath.hypot(x - targetX, y - targetY) <= (SLOT_CELLS * 32f)))) {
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
				for (int k = 0; large && (k < units.size()); k++) {
					distances.take(slots[k * 2], slots[(k * 2) + 1], apart(units.get(k), distances), 1);
				}
			}
			final float cells = distances.cellsTo(x, y);
			if (cells <= SLOT_CELLS) {
				continue;
			}
			float[] instead = cells == Float.POSITIVE_INFINITY ? distances.nearestReached(x, y)
					: new float[] { targetX, targetY };
			if (large) {
				for (final WalkDistances known : fromPoint) {
					known.take(x, y, apart(units.get(i), known), -1);
				}
				instead = distances.nearestFree(instead);
				for (final WalkDistances known : fromPoint) {
					known.take(instead[0], instead[1], apart(units.get(i), known), 1);
				}
			}
			slots[i * 2] = instead[0];
			slots[(i * 2) + 1] = instead[1];
		}
	}

	/** Where a unit would stand in the place of the other one, or without a cell between them. */
	private static float apart(final CUnit unit, final WalkDistances distances) {
		return ((footprint(distances.getCollisionSize()) + footprint(unit.getUnitType().getCollisionSize())) / 2) + CELL;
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
