package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Set;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedAddedFields;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.neutral.CAbilityWayGate;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.ABBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.harvest.CBehaviorWispHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.skills.CBehaviorTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.harvest.CBehaviorHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CWayGatePoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search.LongWay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search.PathSearchConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search.SearchGap;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search.SearchPath;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search.TwoStagePathing;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CUnitClock;

public class CBehaviorMove implements CBehavior, SavedAddedFields {
	/** Degrees the heading turns in one simulation step when turning to attack or cast; turnRate is per unit tick. */
	public static float getTurnStep(final CUnit unit) {
		return (float) StrictMath.toDegrees(unit.getTurnRate())
				* (WarsmashConstants.SIMULATION_STEP_TIME / CUnitClock.PERIOD);
	}
	/** Ticks a unit waits behind walking units before it searches a way around them. */
	private static final int WAIT_FOR_WALKERS_TICKS = 10;
	/**
	 * Measured on 1.29: a unit stopped next to its target by a unit standing beside its way, with the point itself free,
	 * walks round it to the point; only when the point is taken does the move end there. A few new searches are made
	 * for that, so a crowd round a point does not search every tick.
	 */
	private static final int FREE_TARGET_SEARCHES = 1;
	private static final int WALK_KEEP_WAIT_TICKS = 2;
	/** Read in the original: a chaser searches again at the soonest 0.3 s after its last search, unless that was cheap. */
	private static final int CHASE_SEARCH_TICKS = CTimer.wholeSteps(0.3f);
	/** The pathing cells along one side of the squares of 64 units its target has to leave for that. */
	private static final int CHASE_SQUARE_CELLS = 2;
	private static final float MAX_DETOUR_AROUND_UNITS = 320f;
	private static final float GIVE_UP_NEAR_TARGET = 384f;
	private static final int START_TICKS = 4;
	/**
	 * Measured on 1.29: a unit of an attack-moving crowd blocked next to the point keeps its order for a while (the
	 * crowd packs round the point over a few seconds) before it stops there.
	 */
	private static final int BLOCKED_NEAR_TARGET_TICKS = 50;
	// Read in the original: a move to a point ends once the unit is within this distance of it (0.49 of a pathing cell),
	// after a whole step of 0.03 s of walking. Measured on 1.29: between 14.43 and 15.71.
	static final float MOVE_END_DISTANCE = 15.68f;
	/** The heading may be this far off the point for the move to end there; further off the unit turns first. */
	private static final float MOVE_END_ANGLE = (float) StrictMath.toDegrees(0.2);
	/** No unit walks further than this in one unit tick, or it could step over the end of its way. */
	private static final float MAX_WALK_SPEED = MOVE_END_DISTANCE / CUnitClock.PERIOD;
	/**
	 * The points on the way are walked up to themselves, since the way found leads past the walls from there; this is
	 * room for float rounding.
	 */
	private static final float ON_POINT_DISTANCE = 0.05f;
	/** Float rounding may carry a unit this far off the straight line to its point before its heading is set anew. */
	private static final float STRAIGHT_LINE_MISS = 0.02f;
	private static final int APPROACH_SEARCH_CELLS = 65536;
	private static final int UNREACHABLE_TARGET_SEARCHES = 3;
	private static final int SHUT_IN_SEARCHES = 2;
	/** The searches a unit makes from one place in the middle of its long way that is closed by standing units. */
	private static final int HELD_UP_SEARCHES = 5;
	private static final float SHUT_IN_STEP = 16f;
	/** A unit that waits behind others on their way looks this often whether there is another way by now. */
	private static final int QUEUE_SEARCH_TICKS = CTimer.wholeSteps(5);
	private static final int RING_LOOK_TICKS = CTimer.wholeSteps(0.5f);
	private static final int MOST_IN_RING = 64;
	private static final int STEP_ASIDE_TICKS = CTimer.wholeSteps(8);
	/** One that has gone out of the way of others leaves them this long to walk past. */
	private static final int LET_PAST_TICKS = CTimer.wholeSteps(3);
	/** In the crowd round a place that is taken a unit that has not come on for so long stays where it is. */
	private static final int CROWD_TICKS = CTimer.wholeSteps(10);
	/** The same for one that has walked meanwhile, but only round the others. */
	private static final int CIRCLE_TICKS = CTimer.wholeSteps(5);
	private static final float CROWD_STEP = 128f;
	private static final int SHUT_IN_PATROL_SEARCH_TICKS = CTimer.wholeSteps(0.5f);
	/**
	 * Measured on 1.29: a group order over a long way takes its lanes within about a thousand units and then walks one
	 * path side by side, instead of every unit finding its own way to its own far slot.
	 */
	static final float SHARED_ROUTE_MIN_DISTANCE = 1350f;
	private static final float CARRY_WAY_MAX_SHIFT = 1024f;
	/** The walk to a standing attack target is only a grid row from this distance on. */
	private static final float ROW_PATH_MIN_DISTANCE = 256f;
	private static final float LANE_FORM_DISTANCE = 1000f;

	private static final int HEAD_ON_RECENT_TICKS = 12;
	private static final Rectangle tempRect = new Rectangle();
	private static final int NOT_A_TICK = Integer.MIN_VALUE;
	/** Searches of the same player queued before a first one that make its unit wait for its way instead of walking. */
	private static final int CROWD_SEARCHES_AHEAD = 4;
	private final CUnit unit;
	private int highlightOrderId;
	private final TargetVisitingResetter targetVisitingResetter;

	public CBehaviorMove(final CUnit unit) {
		this.unit = unit;
		this.targetVisitingResetter = new TargetVisitingResetter();
	}

	private boolean wasWithinPropWindow = false;
	private List<CPathPoint> path = null;
	private CPathPoint target;
	private CPathPoint approachCell;
	private int searchCycles = 0;
	/** The searches made before the unit was last put somewhere else; they say nothing of the way from there. */
	private int searchCyclesBeforePlaced;
	private CUnit followUnit;
	/** The followed unit of an ordered attack, a follow or a cast was seen by the owner since the order, and where last. */
	private boolean followSeen;
	private float followSeenX;
	private float followSeenY;
	/** The ordered target that left the owner's sight; the walk goes on to where it was last seen. */
	private CUnit unseenTarget;
	/** The unseen target was not seen at all since the order; the walk goes to where it stood when the walk began. */
	@SavedDefault("false")
	private boolean unseenTargetNeverSighted;
	private CRangedBehavior rangedBehavior;
	private boolean firstUpdate = true;
	private double movedDistance;
	private boolean disableCollision = false;
	private boolean pathfindingActive = false;
	/**
	 * The search still queued was asked for the order this one replaced. Left in the queue it would run to its end
	 * before the new order's search could even start, the unit standing the while.
	 */
	private boolean staleSearch;
	private boolean firstPathfindJob = false;
	private int firstSearchTick = NOT_A_TICK;
	private int firstSearchQueuedBehind;
	private int lastSearchTick = NOT_A_TICK;
	/** The last search looked at so few nodes that the next one need not wait. */
	private boolean lastSearchCheap;
	/** The square of the fixed grid the followed unit was in at the last search. */
	private int searchedSquareX;
	private int searchedSquareY;
	private boolean pathfindingFailedGiveUp;
	private int giveUpUntilTurnTick;
	private float prevSpeed = 0;
	private boolean pathReachesGoal = true;
	private boolean followSearch = false;
	private int waitForWalkersTicks = 0;
	private boolean searchAfterBlock = false;
	private double pathLengthWhenBlocked;
	private double pathStartDistance;
	/** Where the unit stood then; a save from before this was kept has the corner of the map. */
	private float pathStartX;
	private float pathStartY;
	private CGroupMove group;
	private CDestructable approachTarget;
	private final int[] approachWindow = new int[4];
	private int resetCount;
	private boolean takenOver;
	private int blockedNearTargetTicks;
	/** The way found leads through units that are held up on their own way: this one waits behind them for its turn. */
	private boolean behindOthers;
	private boolean knownBehindOthers;
	/** The unit on its way that is before this one while it waits so. */
	private CUnit heldBy;
	/** The path leads off the way of another unit, not to the target. */
	private boolean steppingAside;
	private int stepAsideTick;
	private float asideFromX;
	private float asideFromY;
	/** The unit that steps aside and needs the place this one stands on. */
	private CUnit askedAsideBy;
	private int ringLookTick;
	private int pathFoundTick;
	/** Where and since when the unit has not come on. */
	private float stayX;
	private float stayY;
	private int stayTick;
	private float laneX;
	private float laneY;
	private CPathPoint sharedGoal;
	private boolean sharedRouteOff;
	/**
	 * The walk goes on along the way found for the point this order replaced until the search for the new point
	 * brings its own.
	 */
	private boolean replacingPath;
	private boolean carryPath;
	/** What the unit took up at its last unit tick, in units a second; it walks on so until the next one. */
	private float velocityX;
	private float velocityY;
	/** Its heading was not yet turned onto the point it walks to. */
	private boolean velocityOffCourse;
	/** The speed and the facing it walks straight at its point with, a speed of 0 when it does not. */
	private float straightSpeed;
	private float straightFacing;
	/** The game step the velocity was last walked in: after a step without this move the unit stood. */
	private int velocityStep = NOT_A_TICK;
	/** The game time of the unit's next tick on the unit clock. */
	private double nextWalkTick;
	/** The game time at which it comes onto the point it walks to, when that is before its next tick, or 0. */
	private double onPointTime;
	/** Degrees it may still turn before its next tick. */
	private float turnLeft;
	/** The square of pathing cells found without another unit in this step, no cells when none was. */
	@SavedTransient
	private int clearX;
	@SavedTransient
	private int clearY;
	@SavedTransient
	private int clearCells;
	private boolean heldUp;
	/** What the two-stage path search found, null unless that is switched on. */
	private LongWay longWay;
	/** With the two-stage search: how many walk ticks the unit waits for one that is to go round it, 0 for none. */
	@SavedDefault("0")
	private int letsRoundTicks;
	/** The unit was put somewhere else since its last step. */
	@SavedDefault("false")
	private boolean pushed;
	/** The walk ticks before which it does not search again, and at which its order ends, 0 for none. */
	@SavedDefault("0")
	private int noSearchBeforeTick;
	@SavedDefault("0")
	private int letGoTick;

	public CBehaviorMove reset(final int highlightOrderId, final AbilityTarget target) {
		if (!continuesSameMove(highlightOrderId, target)) {
			this.carryPath = continuesWayToNearbyPoint(highlightOrderId, target);
			target.visit(this.targetVisitingResetter.reset(highlightOrderId));
			this.carryPath = false;
		}
		this.rangedBehavior = null;
		this.group = null;
		this.laneX = 0;
		this.laneY = 0;
		resetDisableCollision(false);
		this.resetCount++;
		return this;
	}

	/**
	 * Measured on 1.29: a unit given the same move order again and again (a player clicking on, a script repeating its
	 * order) walks on along its way. Here a long path search spans many ticks, so starting it over threw away the path
	 * and walked the unit straight at the target, into the nearest pocket, at every repeat.
	 */
	private boolean continuesSameMove(final int highlightOrderId, final AbilityTarget target) {
		if (!(target instanceof AbilityPointTarget) || (this.unit.getCurrentBehavior() != this)
				|| (this.rangedBehavior != null) || (this.followUnit != null) || (this.target == null)
				|| (highlightOrderId != this.highlightOrderId) || this.pathfindingFailedGiveUp) {
			return false;
		}
		return isUnderwayTo((AbilityPointTarget) target);
	}

	/**
	 * Measured on 1.29: a crowd re-ordered to points a little apart (a player clicking on) keeps walking along its
	 * way, where here the search for each new point takes its turn in the queue and a unit with no way walks straight
	 * at the point, into the trees on its side. The way found for the earlier point still leads the right way, so the
	 * unit walks it until the new one is found.
	 */
	private boolean continuesWayToNearbyPoint(final int highlightOrderId, final AbilityTarget target) {
		if (!(target instanceof AbilityPointTarget) || (this.unit.getCurrentBehavior() != this)
				|| (this.rangedBehavior != null) || (this.followUnit != null) || (this.target == null)
				|| (highlightOrderId != this.highlightOrderId) || this.pathfindingFailedGiveUp || (this.path == null)
				|| (this.path.size() < 2) || !this.pathReachesGoal || this.unit.isPathingDisabled()) {
			return false;
		}
		final AbilityPointTarget point = (AbilityPointTarget) target;
		return StrictMath.hypot(point.x - this.target.x, point.y - this.target.y) <= CARRY_WAY_MAX_SHIFT;
	}

	/**
	 * Whether an attack-move given again to the same point can walk on along this move (see continuesSameMove).
	 */
	public boolean continuesAttackMove(final CBehaviorAttackMove attackMove, final AbilityPointTarget point) {
		return (this.rangedBehavior == attackMove) && (this.followUnit == null) && (this.target != null)
				&& !this.pathfindingFailedGiveUp && isUnderwayTo(point);
	}

	/** The point the order named when its goal was pulled inside the map, else NaN. */
	@SavedDefault("NaN")
	private float pulledFromX = Float.NaN;
	@SavedDefault("NaN")
	private float pulledFromY = Float.NaN;

	/** No walk heads nearer than this to the edge of the pathing map. */
	private static final float GOAL_EDGE_MARGIN = 128f;

	/** An order cannot take a unit out of the map, with its pathing on or off. */
	private void pullGoalInside(final PathingGrid pathingGrid) {
		final float x = Math.max(pathingGrid.getWorldXFromCorner(0) + GOAL_EDGE_MARGIN,
				Math.min(pathingGrid.getWorldXFromCorner(pathingGrid.getWidth()) - GOAL_EDGE_MARGIN, this.target.x));
		final float y = Math.max(pathingGrid.getWorldYFromCorner(0) + GOAL_EDGE_MARGIN,
				Math.min(pathingGrid.getWorldYFromCorner(pathingGrid.getHeight()) - GOAL_EDGE_MARGIN, this.target.y));
		if ((x != this.target.x) || (y != this.target.y)) {
			this.pulledFromX = this.target.x;
			this.pulledFromY = this.target.y;
			this.target.x = x;
			this.target.y = y;
		}
	}

	private boolean isUnderwayTo(final AbilityPointTarget point) {
		if (((point.x != this.target.x) || (point.y != this.target.y))
				&& ((point.x != this.pulledFromX) || (point.y != this.pulledFromY))) {
			return false;
		}
		return this.pathfindingActive || ((this.path != null) && !this.path.isEmpty() && this.pathReachesGoal);
	}

	/**
	 * Copies the next points of the way being walked, nearest first, as x/y pairs into out starting at offset; returns
	 * how many points were copied. Only reads.
	 */
	public int copyPathPoints(final float[] out, final int offset, final int maxPoints) {
		final List<CPathPoint> points = this.path;
		if (points == null) {
			return 0;
		}
		final int count = Math.min(maxPoints, points.size());
		for (int i = 0; i < count; i++) {
			final CPathPoint point = points.get(i);
			out[offset + (i * 2)] = point.x;
			out[offset + (i * 2) + 1] = point.y;
		}
		return count;
	}

	public CBehaviorMove reset(final AbilityTarget target, final CRangedBehavior rangedBehavior,
			final boolean disableCollision) {
		final int highlightOrderId = rangedBehavior.getHighlightOrderId();
		target.visit(this.targetVisitingResetter.reset(highlightOrderId));
		this.rangedBehavior = rangedBehavior;
		this.group = null;
		this.laneX = 0;
		this.laneY = 0;
		resetDisableCollision(disableCollision);
		this.resetCount++;
		return this;
	}

	public int getResetCount() {
		return this.resetCount;
	}

	/**
	 * The walk this behaviour was on was replaced by an order that set it up for itself and does not walk now (its
	 * target is already in reach). Ending it then is not an interruption of that order.
	 */
	public void takenOver() {
		this.takenOver = true;
	}

	public CGroupMove getGroup() {
		return this.group;
	}

	public void setGroup(final CGroupMove group) {
		this.group = group;
	}

	/** Whether the unit walks or waits to walk on, so that the place it stands on becomes free. */
	public static boolean isUnderWay(final CUnit unit) {
		return (unit.getCurrentBehavior() instanceof CBehaviorMove) && !unit.isPaused() && !unit.isMovementDisabled();
	}

	private boolean leadsHardlyNearer(final List<CPathPoint> way) {
		if (way.isEmpty()) {
			return true;
		}
		final CPathPoint end = way.get(way.size() - 1);
		return (this.unit.distance(this.target.x, this.target.y)
				- end.distance(this.target.x, this.target.y)) < GIVE_UP_NEAR_TARGET;
	}

	/**
	 * Whether the unit has only gone round the ones that stand about the point it goes to: neither it nor the end of its
	 * way is nearer to the point than it was.
	 */
	private boolean circlesCrowd(final CSimulation simulation, final List<CPathPoint> way) {
		final float nearer = (float) StrictMath.hypot(this.stayX - this.target.x, this.stayY - this.target.y)
				- CROWD_STEP;
		return isPlainMove() && (this.unit.distance(this.target.x, this.target.y) > nearer)
				&& (way.isEmpty() || (way.get(way.size() - 1).distance(this.target.x, this.target.y) > nearer))
				&& isPointTaken(simulation, this.unit.getMovementType(), this.unit.getUnitType().getCollisionSize());
	}

	/** Whether the unit has not come on since a search found that there is no way but through the ones before it. */
	public boolean isKnownBehindOthers() {
		return this.knownBehindOthers;
	}

	/** Whether a way that only others on their way close is waited for; not in the crowd round a point that is taken. */
	public boolean waitsBehindOthers(final CSimulation simulation) {
		if (!isPlainMove()) {
			return false;
		}
		final MovementType movementType = this.unit.getMovementType();
		return (this.unit.distance(this.target.x, this.target.y) > GIVE_UP_NEAR_TARGET)
				|| !blockedByUnit(simulation.getWorldCollision(), simulation.getPathingGrid(), this.target.x,
						this.target.y, movementType, this.unit.getUnitType().getCollisionSize(), NOT_A_TICK);
	}

	/** What the search just answered took, in nodes. */
	public void searchTook(final int nodes) {
		this.lastSearchCheap = SearchGap.wasCheapLong(nodes);
	}

	public void pathLeadsBehindOthers(final boolean behind) {
		this.behindOthers = behind;
	}

	/** Whether something was in the way when the unit last tried to walk on. */
	boolean isHeldUp() {
		return this.heldUp;
	}

	/** Whether it is on its way to a place out of the way of another unit. */
	boolean isSteppingAside() {
		return this.steppingAside;
	}

	/** The point this walk heads for, when it is a plain walk to a point (a slot of a group order). */
	CPathPoint getPointGoal() {
		return walksToPoint() ? this.target : null;
	}

	/** A walk to a point, or an attack-move to one: the walk of the latter is the same until an enemy turns up. */
	private boolean walksToPoint() {
		return (this.followUnit == null)
				&& ((this.rangedBehavior == null) || (this.rangedBehavior instanceof CBehaviorAttackMove));
	}

	/** Where the unit's slot lies from the point its group was sent to. */
	void setLane(final float laneX, final float laneY) {
		this.laneX = laneX;
		this.laneY = laneY;
	}

	/**
	 * The goal a path is searched for: a unit of a group walking a long way takes the group's point, so that the
	 * units share their way and step aside into their lanes along it.
	 */
	private CPathPoint searchGoal() {
		if ((this.group == null) || this.sharedRouteOff || !walksToPoint()) {
			return this.target;
		}
		if (this.sharedGoal == null) {
			if (this.unit.distance(this.target.x, this.target.y) < SHARED_ROUTE_MIN_DISTANCE) {
				this.sharedRouteOff = true;
				return this.target;
			}
			this.sharedGoal = new CPathPoint(this.target.x - this.laneX, this.target.y - this.laneY);
		}
		return this.sharedGoal;
	}

	/**
	 * Moves the waypoints of the path to the group's point over to the unit's lane: the lane is taken up over the first
	 * thousand units of the way, and the path ends at the unit's own slot. Points the lane would put into terrain stay
	 * on the shared path. A path that stops short of the group's point (a search cut off by its limit, or a point that
	 * lies in terrain) is shifted the same way and ends on its lane; the unit searches on from there. Returns null when
	 * the slot itself cannot be walked to.
	 */
	private List<CPathPoint> shiftToLane(final List<CPathPoint> waypoints, final boolean reachesGoal,
			final CSimulation simulation) {
		final PathingGrid pathingGrid = simulation.getPathingGrid();
		MovementType movementType = this.unit.getMovementType();
		if (movementType == null) {
			movementType = MovementType.DISABLED;
		}
		final float collisionSize = this.unit.getUnitType().getCollisionSize();
		final List<CPathPoint> shifted = new ArrayList<>(waypoints.size() + 1);
		float rawX = this.unit.getX();
		float rawY = this.unit.getY();
		float fromX = rawX;
		float fromY = rawY;
		float walked = 0;
		for (int i = 0; i < waypoints.size(); i++) {
			final CPathPoint point = waypoints.get(i);
			final boolean last = (i == (waypoints.size() - 1)) && reachesGoal;
			final float segment = (float) StrictMath.hypot(point.x - rawX, point.y - rawY);
			if (!last && (walked < LANE_FORM_DISTANCE) && ((walked + segment) > LANE_FORM_DISTANCE)) {
				final float t = (LANE_FORM_DISTANCE - walked) / segment;
				final float laneStartX = rawX + ((point.x - rawX) * t) + this.laneX;
				final float laneStartY = rawY + ((point.y - rawY) * t) + this.laneY;
				if (pathingGrid.isPathable(laneStartX, laneStartY, movementType, collisionSize)
						&& pathingGrid.isPathableFrom(fromX, fromY, laneStartX, laneStartY, movementType, collisionSize)) {
					shifted.add(new CPathPoint(laneStartX, laneStartY));
					fromX = laneStartX;
					fromY = laneStartY;
				}
			}
			walked += segment;
			rawX = point.x;
			rawY = point.y;
			if (point instanceof CWayGatePoint) {
				shifted.add(point);
				rawX = ((CWayGatePoint) point).toX;
				rawY = ((CWayGatePoint) point).toY;
				fromX = rawX;
				fromY = rawY;
				continue;
			}
			if (last) {
				final float endX = point.x + this.laneX;
				final float endY = point.y + this.laneY;
				if (!pathingGrid.isPathable(endX, endY, movementType, collisionSize)) {
					return null;
				}
				shifted.add(new CPathPoint(this.target.x, this.target.y));
				break;
			}
			final float formed = Math.min(1f, walked / LANE_FORM_DISTANCE);
			float chosenX = point.x;
			float chosenY = point.y;
			for (final float scale : new float[] { formed, formed / 2 }) {
				final float candidateX = point.x + (this.laneX * scale);
				final float candidateY = point.y + (this.laneY * scale);
				if (pathingGrid.isPathable(candidateX, candidateY, movementType, collisionSize) && pathingGrid
						.isPathableFrom(fromX, fromY, candidateX, candidateY, movementType, collisionSize)) {
					chosenX = candidateX;
					chosenY = candidateY;
					break;
				}
			}
			shifted.add(new CPathPoint(chosenX, chosenY));
			fromX = chosenX;
			fromY = chosenY;
		}
		return shifted;
	}

	private void resetDisableCollision(final boolean disableCollision) {
		final boolean previousCollisionState = this.disableCollision;
		this.disableCollision = disableCollision;
		if ((previousCollisionState != this.disableCollision) && (this.unit.getCurrentBehavior() == this)) {
			// begin() / end() are sometimes not called on behavior when it resets
			// while it was already the active behavior. Until that design is fixed,
			// need to ensure we can't leave unit stuck in "no collision" mode here
			this.unit.setNoCollisionMovementType(this.disableCollision);
		}
	}

	private void internalResetMove(final int highlightOrderId, final float targetX, final float targetY) {
		this.highlightOrderId = highlightOrderId;
		this.wasWithinPropWindow = false;
		this.staleSearch = this.pathfindingActive;
		this.target = new CPathPoint(targetX, targetY);
		this.pulledFromX = Float.NaN;
		this.pulledFromY = Float.NaN;
		this.sharedGoal = null;
		this.sharedRouteOff = false;
		this.replacingPath = this.carryPath && (this.path != null);
		if (!this.replacingPath) {
			this.path = null;
			stand();
		}
		this.searchCycles = 0;
		this.searchCyclesBeforePlaced = 0;
		this.followUnit = null;
		this.firstUpdate = true;
		this.unseenTarget = null;
		this.movedDistance = 0;
		this.pathfindingFailedGiveUp = false;
		this.giveUpUntilTurnTick = 0;
		this.followSearch = false;
		this.waitForWalkersTicks = 0;
		this.blockedNearTargetTicks = 0;
		this.behindOthers = false;
		this.knownBehindOthers = false;
		this.heldBy = null;
		this.askedAsideBy = null;
		this.steppingAside = false;
		this.stepAsideTick = 0;
		this.stayTick = 0;
		this.heldUp = false;
		this.searchAfterBlock = false;
		this.approachTarget = null;
		this.letsRoundTicks = 0;
		this.pushed = false;
		this.noSearchBeforeTick = 0;
		this.letGoTick = 0;
	}

	/** Before that, a walk to a unit not seen yet did not keep where the unit stood. */
	@Override
	public void initAddedFields(final Set<String> fieldNames) {
		if (fieldNames.contains("unseenTargetNeverSighted") && (this.followUnit != null) && !this.followSeen) {
			this.followSeenX = this.followUnit.getX();
			this.followSeenY = this.followUnit.getY();
		}
	}

	private void internalResetMove(final int highlightOrderId, final CUnit followUnit) {
		this.highlightOrderId = highlightOrderId;
		this.wasWithinPropWindow = false;
		this.staleSearch = this.pathfindingActive;
		this.target = new CPathPoint(followUnit.getX(), followUnit.getY());
		this.sharedGoal = null;
		this.sharedRouteOff = false;
		this.replacingPath = false;
		this.path = null;
		stand();
		this.searchCycles = 0;
		this.searchCyclesBeforePlaced = 0;
		this.followUnit = followUnit;
		this.approachCell = null;
		this.followSeen = false;
		this.followSeenX = followUnit.getX();
		this.followSeenY = followUnit.getY();
		this.unseenTarget = null;
		this.firstUpdate = true;
		this.movedDistance = 0;
		this.pathfindingFailedGiveUp = false;
		this.giveUpUntilTurnTick = 0;
		this.followSearch = false;
		this.waitForWalkersTicks = 0;
		this.blockedNearTargetTicks = 0;
		this.behindOthers = false;
		this.knownBehindOthers = false;
		this.heldBy = null;
		this.askedAsideBy = null;
		this.steppingAside = false;
		this.stepAsideTick = 0;
		this.stayTick = 0;
		this.heldUp = false;
		this.searchAfterBlock = false;
		this.approachTarget = null;
		this.letsRoundTicks = 0;
		this.pushed = false;
		this.noSearchBeforeTick = 0;
		this.letGoTick = 0;
	}

	/** For a unit gone from the game: the walk no longer holds what it led to. A search still queued asks for it. */
	public void forgetTargets() {
		if (this.pathfindingActive) {
			return;
		}
		this.followUnit = null;
		this.unseenTarget = null;
		this.approachTarget = null;
	}

	@Override
	public int getHighlightOrderId() {
		return this.highlightOrderId;
	}

	/**
	 * The last leg of a path to a followed unit heads for the unit itself, which may have moved on. A Way Gate does
	 * not move and its last path point already lies by its edge: heading for its centre instead runs the unit into the
	 * gate's own pathing, and it stands there until it paths again (1.29 walks on into the gate without a stop). The
	 * same holds for any building when the path ends short of it: the last point is the free spot nearest to it, and a
	 * unit that stands by a corner of the building would only be sent into its wall. So would a creep whose enemy stands
	 * behind a closed wall.
	 */
	private boolean isLastLegToFollowedUnit(final CSimulation simulation) {
		return (this.followUnit != null) && (this.path.size() == 1) && !wayGoesOn()
				&& (this.pathReachesGoal || !(this.followUnit.isBuilding() || isSpellOnUnit()
						|| (this.unit.isGuarding() && isAttackOnStandingUnit(simulation))))
				&& !((this.approachCell != null) && (this.path.get(0) == this.approachCell))
				&& !((this.rangedBehavior instanceof CBehaviorMoveThroughWayGate) && this.followUnit.isBuilding());
	}

	@Override
	public CBehavior update(final CSimulation simulation) {
		if (this.staleSearch) {
			this.staleSearch = false;
			if (this.pathfindingActive) {
				// withdrawn, the search asked below takes its place in the queue
				simulation.removeFromPathfindingQueue(this);
				this.pathfindingActive = false;
			}
		}
		if ((this.rangedBehavior != null) && !isWalkPastUnseenTarget()
				&& (this.rangedBehavior.isWithinRange(simulation) || isUnorderedChaseOfLostTarget(simulation))) {
			if (this.pathfindingActive) {
				simulation.removeFromPathfindingQueue(this);
				this.pathfindingActive = false;
			}
			return this.unit.finishMoveBehavior(simulation, this.rangedBehavior);
		}
		if ((this.rangedBehavior != null) && this.rangedBehavior.isTargetTaken(simulation)) {
			if (this.pathfindingActive) {
				simulation.removeFromPathfindingQueue(this);
				this.pathfindingActive = false;
			}
			onMoveGiveUp(simulation);
			return this.unit.pollNextOrderBehavior(simulation);
		}
		if (isUnorderedChaseInsideMinimumRange()) {
			if (this.pathfindingActive) {
				simulation.removeFromPathfindingQueue(this);
				this.pathfindingActive = false;
			}
			onMoveGiveUp(simulation);
			return this.unit.pollNextOrderBehavior(simulation);
		}
		if ((this.followUnit != null) || (this.unseenTarget != null)) {
			walkOnToLastSightingOfOrderedTarget(simulation);
		}
		if (this.firstUpdate && isAshore(simulation)) {
			onMoveGiveUp(simulation);
			return this.unit.pollNextOrderBehavior(simulation);
		}
		if (this.firstUpdate) {
			// when units start moving, if they're on top of other units, maybe push them to
			// the side
			this.unit.placeToWalk(simulation);
			this.firstUpdate = false;
			this.pushed = false;
			// a unit about to walk off is no obstacle for the paths of the others ordered with it
			this.unit.markWalked(simulation.getGameTurnTick() + START_TICKS);
		}
		if (this.pathfindingFailedGiveUp) {
			onMoveGiveUp(simulation);
			return this.unit.pollNextOrderBehavior(simulation);
		}
		if ((this.path != null) && !this.path.isEmpty() && (this.path.get(0) instanceof CWayGatePoint)
				&& !enterWayGate(simulation, (CWayGatePoint) this.path.get(0))) {
			return this.unit.getCurrentBehavior();
		}
		if ((this.letGoTick != 0) && !endsWaitInGroup(simulation)) {
			standWhileBlocked();
			return this;
		}
		if (this.pathfindingFailedGiveUp) {
			onMoveGiveUp(simulation);
			return this.unit.pollNextOrderBehavior(simulation);
		}
		final float prevX = this.unit.getX();
		final float prevY = this.unit.getY();

		MovementType movementType = this.unit.getMovementType();
		if (movementType == null) {
			movementType = MovementType.DISABLED;
		}
		else if ((movementType == MovementType.FOOT) && this.disableCollision) {
			movementType = MovementType.FOOT_NO_COLLISION;
		}
		if (this.pushed) {
			this.pushed = false;
			if ((this.path != null) && walksByTwoStageRules(simulation, movementType)) {
				dropPath(simulation);
				stand();
				this.steppingAside = false;
				this.noSearchBeforeTick = walkTick(simulation) + PathSearchConstants.SEARCH_GAP_TICKS;
			}
		}
		final PathingGrid pathingGrid = simulation.getPathingGrid();
		final CWorldCollision worldCollision = simulation.getWorldCollision();
		final float collisionSize = this.unit.getUnitType().getCollisionSize();
		final float startFloatingX = prevX;
		final float startFloatingY = prevY;
		if (this.approachTarget != null) {
			if ((this.rangedBehavior instanceof CBehaviorAttack) && (this.path == null) && !this.pathfindingActive) {
				aimAtApproachCell(simulation, this.approachTarget, pathingGrid, movementType, collisionSize);
			}
			this.approachTarget = null;
		}
		final boolean walkThrough = this.unit.isPathingDisabled() && (this.followUnit == null);
		if (this.followUnit == null) {
			pullGoalInside(pathingGrid);
		}
		if (this.path == null) {
			if (walkThrough) {
				// Measured on 1.29: a unit with its pathing turned off walks the straight line, through buildings and
				// off a blocked start.
				this.path = new ArrayList<>();
				this.path.add(new CPathPoint(this.target.x, this.target.y));
				this.pathReachesGoal = true;
				if (this.longWay != null) {
					this.longWay.leave();
				}
			}
			else if (!this.pathfindingActive && !isTooSoonToSearch(simulation)) {
				if (this.followUnit != null) {
					this.target.x = this.followUnit.getX();
					this.target.y = this.followUnit.getY();
					if (isAttackOnStandingUnit(simulation) && this.unit.isKnownUnreachable(simulation, this.followUnit)) {
						onMoveGiveUp(simulation);
						return this.unit.pollNextOrderBehavior(simulation);
					}
				}
				this.firstSearchQueuedBehind = simulation.getPathfindingQueueLength(this.unit.getPlayerIndex());
				rememberSearch(simulation);
				simulation.findNaiveSlowPath(this.unit, this.followUnit, startFloatingX, startFloatingY, searchGoal(),
						movementType, collisionSize, smoothsPath(simulation), this);
				this.pathfindingActive = true;
				this.firstPathfindJob = true;
				this.firstSearchTick = simulation.getGameTurnTick();
			}
		}
		else if (this.replacingPath && !this.pathfindingActive) {
			rememberSearch(simulation);
			simulation.findNaiveSlowPath(this.unit, null, startFloatingX, startFloatingY, searchGoal(), movementType,
					collisionSize, smoothsPath(simulation), this);
			this.pathfindingActive = true;
			this.followSearch = true;
		}
		else if ((this.followUnit != null) && ((this.path.size() > 1) || wayGoesOn()) && !this.pathfindingActive
				&& mayChaseAnew(simulation)
				&& hasLeftSearchedSquare(this.followUnit, pathingGrid)) {
			this.target.x = this.followUnit.getX();
			this.target.y = this.followUnit.getY();
			rememberSearch(simulation);
			simulation.findNaiveSlowPath(this.unit, this.followUnit, startFloatingX, startFloatingY, this.target,
					movementType, collisionSize, this.searchCycles < 4, this);
			this.pathfindingActive = true;
			this.followSearch = true;
		}
		else if (wayGoesOn() && !this.pathfindingActive && isAtEndOfPiece()) {
			this.longWay.pieceWalked();
			simulation.findNaiveSlowPath(this.unit, this.followUnit, startFloatingX, startFloatingY,
					this.longWay.getGoal(), movementType, collisionSize, smoothsPath(simulation), this);
			this.pathfindingActive = true;
			this.followSearch = true;
		}
		if ((this.path != null) && this.path.isEmpty() && !this.pathReachesGoal && !this.pathfindingActive) {
			return endOfPartialPath(simulation, movementType, collisionSize);
		}
		return walk(simulation, movementType, collisionSize, walkThrough);
	}

	/** A creep at the wall its enemy stands behind keeps its place there while it looks for a way again. */
	private boolean standsWhereItFoundNoWay() {
		return (this.followUnit != null) && this.unit.isGuarding() && (this.rangedBehavior instanceof CBehaviorAttack)
				&& this.unit.hasFoundNoWayTo(this.followUnit);
	}

	/** Whether the unit walks a piece of its long way that another one follows. */
	private boolean wayGoesOn() {
		return (this.longWay != null) && this.longWay.goesOn() && (this.path != null) && !this.steppingAside;
	}

	/** Whether the unit walks on past the end of its piece within the next step, so that it needs the one behind it. */
	private boolean isAtEndOfPiece() {
		if (this.path.isEmpty()) {
			return true;
		}
		final CPathPoint end = this.path.get(0);
		return (this.path.size() == 1) && !(end instanceof CWayGatePoint) && (this.unit.distance(end.x,
				end.y) <= (2 * WarsmashConstants.SIMULATION_STEP_TIME * Math.min(this.unit.getSpeed(), MAX_WALK_SPEED)));
	}

	private boolean mayChaseAnew(final CSimulation simulation) {
		return this.longWay == null
				? this.lastSearchCheap || (simulation.getGameTurnTick() >= (this.lastSearchTick + CHASE_SEARCH_TICKS))
				: this.longWay.isLongGapOver(TwoStagePathing.walkTick(simulation, simulation.getGameTurnTick()));
	}

	/**
	 * Walks the unit through one game step. Read in the original: the heading, the speed and the arrival are decided only
	 * at the unit's own ticks of 0.03 s, and in between it goes on as it did. Measured on 1.29: it turns by its turn rate
	 * every 0.03 s. The game step is walked in those parts: first
	 * the rest of the tick the last step ended in, then the ticks that lie in this step, the last of them as far as the
	 * step's end. What is walked on one leg of the way is put onto the map at once.
	 */
	private CBehavior walk(final CSimulation simulation, final MovementType movementType, final float collisionSize,
			final boolean walkThrough) {
		final float prevX = this.unit.getX();
		final float prevY = this.unit.getY();
		final int step = simulation.getGameTurnTick();
		final double stepStart = step * (double) WarsmashConstants.SIMULATION_STEP_TIME;
		final double stepEnd = (step + 1) * (double) WarsmashConstants.SIMULATION_STEP_TIME;
		if ((this.velocityStep != (step - 1)) || (this.nextWalkTick < stepStart)) {
			stand();
			this.nextWalkTick = simulation.getUnitClock().nextTickAfter(stepStart);
		}
		this.velocityStep = step;
		this.clearCells = 0;

		final float turnRate = (float) StrictMath.toDegrees(this.unit.getTurnRate());
		final float propulsionWindow = this.unit.getPropWindow();
		final float speed = this.group == null ? this.unit.getSpeed()
				: this.group.limitSpeed(this.unit, this.unit.getSpeed());
		final boolean speedChange = speed != prevSpeed;
		this.prevSpeed = speed;
		final float walkSpeed = Math.min(speed, MAX_WALK_SPEED);
		// While a first path or a new path toward a moving target is searched, the unit keeps walking toward the target
		// or along its old path (1.29 starts walking at once; the search takes a tick). A first search queued behind
		// several searches of its own player's units and still waiting after that tick leaves the unit standing:
		// measured on 1.29, a unit of a crowd waits for its way (one ordered after 120 others did not move for 15 s),
		// and walking the straight line meanwhile took it into the trees or cliffs its way goes round. A few units
		// ordered at once (an AI wave of three, units leaving a Flame Strike) all walk at once.
		final boolean twoStage = walksByTwoStageRules(simulation, movementType);
		final boolean walkWhileSearching = this.pathfindingActive && ((this.path == null)
				? (!twoStage && this.firstPathfindJob && ((this.firstSearchQueuedBehind < CROWD_SEARCHES_AHEAD)
						|| (this.firstSearchTick == step)) && !standsWhereItFoundNoWay())
				: (this.followSearch && !this.path.isEmpty()));
		final boolean mayWalk = (step >= this.giveUpUntilTurnTick) && ((this.path != null) || walkWhileSearching)
				&& (!this.pathfindingActive || walkWhileSearching)
				&& !(twoStage && isYetToSetOut() && this.group.hasOneBefore(this.unit, this));

		final CBehavior behavior = this.unit.getCurrentBehavior();
		final int resets = this.resetCount;
		float x = prevX;
		float y = prevY;
		double time = stepStart;
		boolean headed = false;
		boolean waiting = false;
		while (true) {
			final double tickOrEnd = Math.min(this.nextWalkTick, stepEnd);
			final boolean comesOntoPoint = (this.onPointTime > 0) && (this.onPointTime < tickOrEnd);
			final double until = comesOntoPoint ? this.onPointTime : tickOrEnd;
			if ((this.velocityX != 0) || (this.velocityY != 0)) {
				x += (float) (this.velocityX * (until - time));
				y += (float) (this.velocityY * (until - time));
			}
			time = until;
			if (!comesOntoPoint) {
				if (this.nextWalkTick >= stepEnd) {
					break;
				}
				this.nextWalkTick = CTimer.timeAfter(this.nextWalkTick, CUnitClock.PERIOD);
				this.turnLeft = turnRate;
			}
			this.onPointTime = 0;
			boolean walked = (this.velocityX != 0) || (this.velocityY != 0);
			while (true) {
				final float pointX;
				final float pointY;
				if ((this.path == null) || this.path.isEmpty()) {
					pointX = (this.followUnit != null) ? this.followUnit.getX() : this.target.x;
					pointY = (this.followUnit != null) ? this.followUnit.getY() : this.target.y;
				}
				else if (isLastLegToFollowedUnit(simulation)) {
					pointX = this.followUnit.getX();
					pointY = this.followUnit.getY();
				}
				else {
					final CPathPoint nextPathElement = this.path.get(0);
					pointX = nextPathElement.x;
					pointY = nextPathElement.y;
				}
				final float deltaX = pointX - x;
				final float deltaY = pointY - y;
				final double distance = Math.sqrt((deltaX * deltaX) + (deltaY * deltaY));
				final boolean endOfMove = endsWithinReach(walkThrough);
				final boolean near = distance <= (endOfMove ? MOVE_END_DISTANCE : ON_POINT_DISTANCE);
				if (mayWalk && near && !endOfMove) {
					x = pointX;
					y = pointY;
					if (!walkTo(x, y, movementType, collisionSize, walkThrough, simulation, true)) {
						return onBlocked(x, y, prevX, prevY, movementType, collisionSize, simulation);
					}
					if (hasNewOrder(behavior, resets)) {
						return this.unit.getCurrentBehavior();
					}
					if (walked && hasWalkedSinceSearch()) {
						// if we're making headway along the path then it's OK to start thinking fast
						// again
						this.searchCycles = 0;
						this.searchCyclesBeforePlaced = 0;
						walked = false;
					}
					if ((this.path == null) || (this.path.isEmpty() && this.pathReachesGoal)) {
						// reached the target, perhaps before the first search finished. What walked here for something
						// else does it now, also one with no reach at all (a sapper ordered to blow up a point).
						if ((this.rangedBehavior != null) && this.rangedBehavior.isWithinRangeAtEndOfWay(simulation)) {
							if (this.pathfindingActive) {
								simulation.removeFromPathfindingQueue(this);
								this.pathfindingActive = false;
							}
							return this.unit.finishMoveBehavior(simulation, this.rangedBehavior);
						}
						return endMove(simulation);
					}
					if (this.path.isEmpty()) {
						stand();
						return endOfPartialPath(simulation, movementType, collisionSize);
					}
					if (this.replacingPath && (this.path.size() == 1)) {
						// the way found for the earlier point is walked to its end: the unit waits for the new one
						stand();
						standWhileBlocked();
						return this;
					}
					if (this.path.get(0) instanceof CWayGatePoint) {
						// the next update takes the unit through the gate
						stand();
						return this;
					}
					this.path.remove(0);
					stand();
					waiting = false;
					if (this.path.isEmpty() && wayGoesOn()) {
						standWhileBlocked();
						return this;
					}
					if (this.path.isEmpty() && !this.pathReachesGoal) {
						return endOfPartialPath(simulation, movementType, collisionSize);
					}
					if ((this.unit.getX() != x) || (this.unit.getY() != y)) {
						// the trigger of a region put it elsewhere: it goes on from there in the next step
						return this;
					}
					continue;
				}
				final boolean lastStep = !endOfMove && (distance <= (walkSpeed * (this.nextWalkTick - time)));
				final float facing = this.unit.getFacing();
				if (mayWalk ? (!near && !lastStep && (propulsionWindow > 0) && (walkSpeed == this.straightSpeed)
						&& (facing == this.straightFacing) && leadsTo(deltaX, deltaY)) : waiting) {
					// on the straight line to its point, or standing turned to it: the heading and the speed stay
					headed = mayWalk;
					break;
				}
				float goalAngle = (float) StrictMath.toDegrees(StrictMath.atan2(deltaY, deltaX));
				if (goalAngle < 0) {
					goalAngle += 360;
				}
				float delta = goalAngle - facing;
				if (delta < -180) {
					delta = 360 + delta;
				}
				if (delta > 180) {
					delta = -360 + delta;
				}
				final float absDelta = Math.abs(delta);
				if (mayWalk && near && ((absDelta <= MOVE_END_ANGLE) || (distance == 0) || (turnRate <= 0))) {
					if (!walkTo(x, y, movementType, collisionSize, walkThrough, simulation, false)) {
						return onBlocked(x, y, prevX, prevY, movementType, collisionSize, simulation);
					}
					if (hasNewOrder(behavior, resets)) {
						return this.unit.getCurrentBehavior();
					}
					return endMove(simulation);
				}
				final boolean offCourse = absDelta > this.turnLeft;
				if (offCourse) {
					this.unit.setFacing(facing + (Math.signum(delta) * this.turnLeft));
					this.turnLeft = 0;
				}
				else if (delta != 0) {
					this.unit.setFacing(goalAngle);
					this.turnLeft -= absDelta;
				}
				headed = mayWalk && !near && (absDelta < propulsionWindow);
				waiting = !offCourse && !mayWalk;
				stand();
				if (!headed || (walkSpeed <= 0)) {
					break;
				}
				if (lastStep) {
					// it comes onto the point before its next tick and goes on from there at once
					this.velocityX = (float) ((deltaX / distance) * walkSpeed);
					this.velocityY = (float) ((deltaY / distance) * walkSpeed);
					this.onPointTime = time + (distance / walkSpeed);
				}
				else if (offCourse && turnsOntoPoint(distance, delta, turnRate, walkSpeed)
						&& walksBow(simulation, x, y, pointX, pointY, walkSpeed, movementType, collisionSize, walkThrough,
								time)) {
					this.velocityOffCourse = turnRate > 0;
				}
				else {
					this.velocityX = (float) ((deltaX / distance) * walkSpeed);
					this.velocityY = (float) ((deltaY / distance) * walkSpeed);
					if (!offCourse) {
						this.straightSpeed = walkSpeed;
						this.straightFacing = this.unit.getFacing();
					}
				}
				break;
			}
		}
		if (!walkTo(x, y, movementType, collisionSize, walkThrough, simulation, false)) {
			return onBlocked(x, y, prevX, prevY, movementType, collisionSize, simulation);
		}
		if (hasNewOrder(behavior, resets)) {
			return this.unit.getCurrentBehavior();
		}
		if (headed) {
			this.unit.markWalked(step);
			if (this.unit.isScriptAnimationHeld()) {
				this.unit.getUnitAnimationListener().replayEndedAnimation();
			}
			else if (speed > 0) {
				this.unit.getUnitAnimationListener().playWalkAnimation(speedChange, speed, true);
			}
			else {
				playStandAnimation();
			}
			this.wasWithinPropWindow = true;
		}
		else {
			// If this happens, the unit is facing the wrong way, and has to turn before
			// moving.
			standWhileBlocked();
		}
		return this;
	}

	/** The unit stands until its next tick. */
	private void stand() {
		this.velocityX = 0;
		this.velocityY = 0;
		this.velocityOffCourse = false;
		this.straightSpeed = 0;
		this.onPointTime = 0;
	}

	/**
	 * Whether the unit comes onto its point when it walks on along its heading and turns the while. A point within the
	 * circle it would walk is never reached so, nor any by a unit a script has stopped from turning.
	 */
	private static boolean turnsOntoPoint(final double distance, final float delta, final float turnRate,
			final float walkSpeed) {
		if (turnRate <= 0) {
			return false;
		}
		final double radius = (walkSpeed * CUnitClock.PERIOD) / StrictMath.toRadians(turnRate);
		return (distance >= (2 * radius))
				|| (distance >= (2 * radius * Math.abs(StrictMath.sin(StrictMath.toRadians(delta)))));
	}

	/**
	 * Whether a unit that still turns goes along its new heading. That takes it off the line the search found free, so it
	 * stays on that line when it could not stand where the bow takes it, or not walk straight to its point from there.
	 */
	private boolean walksBow(final CSimulation simulation, final float x, final float y, final float pointX,
			final float pointY, final float walkSpeed, final MovementType movementType, final float collisionSize,
			final boolean walkThrough, final double time) {
		final double heading = StrictMath.toRadians(this.unit.getFacing());
		final double cos = StrictMath.cos(heading);
		final double sin = StrictMath.sin(heading);
		if (!walkThrough) {
			final PathingGrid pathingGrid = simulation.getPathingGrid();
			final float length = (float) (walkSpeed * (this.nextWalkTick - time));
			final float bowX = x + (float) (cos * length);
			final float bowY = y + (float) (sin * length);
			if (!isLineFree(pathingGrid, x, y, bowX, bowY, movementType, collisionSize)
					|| !isLineFree(pathingGrid, bowX, bowY, pointX, pointY, movementType, collisionSize)
					|| isTaken(simulation.getWorldCollision(), pathingGrid, bowX, bowY, movementType, collisionSize,
							true)) {
				return false;
			}
		}
		this.velocityX = (float) (cos * walkSpeed);
		this.velocityY = (float) (sin * walkSpeed);
		return true;
	}

	/**
	 * Whether another unit is in the way at the point. A step with a bend asks for places close together: the first
	 * asks for the cells round its own as well, and where nobody is in them the others need no look at the units.
	 */
	private boolean isTaken(final CWorldCollision worldCollision, final PathingGrid pathingGrid, final float x,
			final float y, final MovementType movementType, final float collisionSize, final boolean more) {
		if (usesFootprint(movementType) && (more || (this.clearCells > 0))) {
			final int cells = PathingGrid.getFootprintCells(collisionSize);
			final int cellX = pathingGrid.getFootprintCellX(x, cells);
			final int cellY = pathingGrid.getFootprintCellY(y, cells);
			if ((cellX >= this.clearX) && (cellY >= this.clearY) && ((cellX + cells) <= (this.clearX + this.clearCells))
					&& ((cellY + cells) <= (this.clearY + this.clearCells))) {
				return false;
			}
			if (more) {
				final int around = cells + 2;
				if (!worldCollision.intersectsFootprintOtherThan(pathingGrid,
						pathingGrid.getWorldX((cellX - 1) + (around / 2)), pathingGrid.getWorldY((cellY - 1) + (around / 2)),
						around, this.unit, null, movementType, NOT_A_TICK)) {
					this.clearX = cellX - 1;
					this.clearY = cellY - 1;
					this.clearCells = around;
					return false;
				}
			}
		}
		if (usesFootprint(movementType)) {
			return worldCollision.intersectsFootprintFrom(pathingGrid, this.unit.getX(), this.unit.getY(), x, y,
					PathingGrid.getFootprintCells(collisionSize), this.unit, movementType);
		}
		return blockedByUnit(worldCollision, pathingGrid, x, y, movementType, collisionSize, NOT_A_TICK);
	}

	private static boolean usesFootprint(final MovementType movementType) {
		return (movementType == MovementType.FOOT) || (movementType == MovementType.HORSE)
				|| (movementType == MovementType.HOVER) || (movementType == MovementType.AMPHIBIOUS);
	}

	/** Whether a unit can stand in every pathing cell the straight line goes through. */
	private static boolean isLineFree(final PathingGrid pathingGrid, final float fromX, final float fromY,
			final float toX, final float toY, final MovementType movementType, final float collisionSize) {
		// asked for the lowest cell of the footprint; a unit without one stands on the cell of its point
		final int cells = PathingGrid.getFootprintCells(collisionSize);
		final int below = cells / 2;
		int cellX = pathingGrid.getCellX(fromX);
		int cellY = pathingGrid.getCellY(fromY);
		final int endX = pathingGrid.getCellX(toX);
		final int endY = pathingGrid.getCellY(toY);
		int left = Math.abs(endX - cellX) + Math.abs(endY - cellY);
		if (left == 0) {
			return true;
		}
		final double deltaX = toX - fromX;
		final double deltaY = toY - fromY;
		final int stepX = deltaX > 0 ? 1 : -1;
		final int stepY = deltaY > 0 ? 1 : -1;
		// the part of the line at which it enters the next column and the next row
		final double perColumn = deltaX == 0 ? Double.POSITIVE_INFINITY : 32 / Math.abs(deltaX);
		final double perRow = deltaY == 0 ? Double.POSITIVE_INFINITY : 32 / Math.abs(deltaY);
		double nextColumn = deltaX == 0 ? Double.POSITIVE_INFINITY
				: ((pathingGrid.getWorldX(cellX) + (stepX * 16)) - fromX) / deltaX;
		double nextRow = deltaY == 0 ? Double.POSITIVE_INFINITY
				: ((pathingGrid.getWorldY(cellY) + (stepY * 16)) - fromY) / deltaY;
		for (; left > 0; left--) {
			if (nextColumn < nextRow) {
				cellX += stepX;
				nextColumn += perColumn;
			}
			else {
				cellY += stepY;
				nextRow += perRow;
			}
			if (collisionSize == 0f ? !pathingGrid.isCellPathable(cellX, cellY, movementType, collisionSize)
					: !pathingGrid.isFootprintPathable(cellX - below, cellY - below, cells, movementType)) {
				return false;
			}
		}
		return true;
	}

	/** Whether the straight line the unit walks on still meets the point that lies this far from it. */
	private boolean leadsTo(final float deltaX, final float deltaY) {
		return (((this.velocityX * deltaX) + (this.velocityY * deltaY)) > 0) && (Math
				.abs((this.velocityX * deltaY) - (this.velocityY * deltaX)) <= (STRAIGHT_LINE_MISS * this.straightSpeed));
	}

	/** Whether the last leg of the way ends near its point; other moves walk up to the point itself. */
	private boolean endsWithinReach(final boolean walkThrough) {
		return (this.path == null ? !walkThrough : ((this.path.size() == 1) && this.pathReachesGoal)) && isPlainMove()
				&& (this.group == null) && !this.replacingPath && !wayGoesOn();
	}

	private void rememberSearch(final CSimulation simulation) {
		this.lastSearchTick = simulation.getGameTurnTick();
		this.lastSearchCheap = false;
		if (this.followUnit != null) {
			this.searchedSquareX = chaseSquare(simulation.getPathingGrid().getCellX(this.followUnit.getX()));
			this.searchedSquareY = chaseSquare(simulation.getPathingGrid().getCellY(this.followUnit.getY()));
		}
	}

	private boolean hasLeftSearchedSquare(final CUnit target, final PathingGrid pathingGrid) {
		return (chaseSquare(pathingGrid.getCellX(target.getX())) != this.searchedSquareX)
				|| (chaseSquare(pathingGrid.getCellY(target.getY())) != this.searchedSquareY);
	}

	private static int chaseSquare(final int cell) {
		return Math.floorDiv(cell, CHASE_SQUARE_CELLS);
	}

	private CBehavior endMove(final CSimulation simulation) {
		if (this.pathfindingActive) {
			simulation.removeFromPathfindingQueue(this);
			this.pathfindingActive = false;
		}
		onMoveGiveUp(simulation);
		return this.unit.pollNextOrderBehavior(simulation);
	}

	/**
	 * Puts the unit where its way has brought it, unless terrain or another unit is in the way there; with more when it
	 * may walk on in this step.
	 */
	private boolean walkTo(final float x, final float y, final MovementType movementType, final float collisionSize,
			final boolean walkThrough, final CSimulation simulation, final boolean more) {
		final float fromX = this.unit.getX();
		final float fromY = this.unit.getY();
		if ((x == fromX) && (y == fromY)) {
			return true;
		}
		final PathingGrid pathingGrid = simulation.getPathingGrid();
		if (!walkThrough && (!pathingGrid.isPathableFrom(fromX, fromY, x, y, movementType, collisionSize)
				|| isTaken(simulation.getWorldCollision(), pathingGrid, x, y, movementType, collisionSize, more))) {
			return false;
		}
		this.movedDistance += StrictMath.hypot(x - fromX, y - fromY);
		final int unitChanges = simulation.getWorldCollision().getUnitChanges();
		this.unit.walkTo(x, y, simulation.getWorldCollision(), simulation.getRegionManager(),
				simulation.getGameTurnTick());
		if (((simulation.getWorldCollision().getUnitChanges() - unitChanges) != 1) || !this.unit.staysInItsRegions()) {
			// a trigger of a region ran and may have put, moved or shown units here
			this.clearCells = 0;
		}
		this.unit.markWalked(simulation.getGameTurnTick());
		this.waitForWalkersTicks = 0;
		this.letsRoundTicks = 0;
		this.blockedNearTargetTicks = 0;
		this.heldUp = false;
		return true;
	}

	/** Whether a trigger of a region the unit has come into gave it another order. */
	private boolean hasNewOrder(final CBehavior behavior, final int resets) {
		return (this.resetCount != resets) || (this.unit.getCurrentBehavior() != behavior);
	}

	/** The way to the place the unit was to walk to in this step is not free. */
	private CBehavior onBlocked(final float nextX, final float nextY, final float startFloatingX,
			final float startFloatingY, final MovementType movementType, final float collisionSize,
			final CSimulation simulation) {
		final PathingGrid pathingGrid = simulation.getPathingGrid();
		final CWorldCollision worldCollision = simulation.getWorldCollision();
		final boolean offCourse = this.velocityOffCourse;
		stand();
		this.heldUp = true;
		if (offCourse) {
			// its way is not blocked, only the bow the unit makes while it turns onto it: it turns on where it is
			if (++this.waitForWalkersTicks > WALK_KEEP_WAIT_TICKS) {
				standWhileBlocked();
			}
			return this;
		}
		// As in 1.29, a unit stopped by group-mates walking across its way waits for them instead of
		// searching a way around units that will have moved on.
		final boolean twoStage = walksByTwoStageRules(simulation, movementType);
		if (twoStage ? waitsForWalker(simulation, movementType, nextX, nextY, collisionSize)
				: ((this.waitForWalkersTicks < WAIT_FOR_WALKERS_TICKS)
						&& pathingGrid.isPathable(nextX, nextY, movementType, collisionSize)
						&& !blockedByUnit(worldCollision, pathingGrid, nextX, nextY, movementType, collisionSize,
								simulation.getGameTurnTick()))) {
			this.waitForWalkersTicks += twoStage
					? walkTick(simulation) - TwoStagePathing.walkTick(simulation, simulation.getGameTurnTick() - 1)
					: 1;
			// a tick or two of waiting between steps keeps the walk; a longer wait stands
			if (this.waitForWalkersTicks > WALK_KEEP_WAIT_TICKS) {
				standWhileBlocked();
			}
			return this;
		}
		this.waitForWalkersTicks = 0;
		this.letsRoundTicks = 0;
		if (this.steppingAside) {
			if ((simulation.getGameTurnTick() < (this.stepAsideTick + STEP_ASIDE_TICKS))
					&& isHeldByUnitUnderWay(worldCollision, pathingGrid, movementType, nextX, nextY, collisionSize)) {
				if (this.heldBy != null) {
					((CBehaviorMove) this.heldBy.getCurrentBehavior()).askedAsideBy = this.unit;
				}
				standWhileBlocked();
				return this;
			}
			this.path.clear();
			return endOfPartialPath(simulation, movementType, collisionSize);
		}
		if (this.followUnit != null) {
			this.target.x = this.followUnit.getX();
			this.target.y = this.followUnit.getY();
			// Measured on 1.29: a unit following a target it was ordered to attack but cannot hit (a
			// Paladin on a flyer) stops once it stands blocked next to it, as a move to a taken point
			// does.
			if ((this.rangedBehavior == null) && (this.highlightOrderId == OrderIds.attack)
					&& (this.unit.distance(this.target.x, this.target.y) <= Math.max(128f,
							collisionSize * 4))) {
				onMoveGiveUp(simulation);
				return this.unit.pollNextOrderBehavior(simulation);
			}
			if (isSpellOnUnreachableUnit()) {
				onMoveGiveUp(simulation);
				return this.unit.pollNextOrderBehavior(simulation);
			}
			if (isAttackOnUnreachableUnit(simulation)) {
				this.unit.rememberUnreachable(simulation, this.followUnit);
				onMoveGiveUp(simulation);
				return this.unit.pollNextOrderBehavior(simulation);
			}
		}
		// A point taken by other units is never reached; arriving next to it ends the move, otherwise
		// the unit searches a path every tick and starves the pathfinding queue of other units. A plain
		// move to a free point searches once more first: standing units beside the way are walked round.
		else if (((this.rangedBehavior == null) || (this.rangedBehavior instanceof CBehaviorAttackMove)
					|| isSpellAtPoint() || isWalkToLastSighting())
				&& (this.unit.distance(this.target.x, this.target.y) <= Math.max(128f, collisionSize * 4))
				&& ((this.rangedBehavior != null) || this.unit.isWanderer()
						|| ((this.searchCycles >= FREE_TARGET_SEARCHES) && !triesOnInGroup(simulation))
						|| isPointTaken(simulation, movementType, collisionSize))) {
			if ((this.rangedBehavior != null) && (this.blockedNearTargetTicks < BLOCKED_NEAR_TARGET_TICKS)) {
				this.blockedNearTargetTicks++;
				standWhileBlocked();
				return this;
			}
			onMoveGiveUp(simulation);
			return this.unit.pollNextOrderBehavior(simulation);
		}
		if ((this.longWay != null) && hasWalkedSinceSearch()) {
			// a piece of its way, or the straight walk to a unit it follows, has no points on it that would tell
			this.searchCycles = 0;
			this.searchCyclesBeforePlaced = 0;
		}
		boolean waitsItsTurn = false;
		if ((this.behindOthers || (searchesFromHere() > SHUT_IN_SEARCHES)) && !this.pathfindingActive
				&& waitsBehindOthers(simulation)) {
			if (hasWalkedSinceSearch()) {
				this.searchCycles = 0;
				this.searchCyclesBeforePlaced = 0;
			}
			waitsItsTurn = isHeldByUnitUnderWay(worldCollision, pathingGrid, movementType, nextX, nextY, collisionSize);
			if (waitsItsTurn && (stepsAside(simulation)
					|| (simulation.getGameTurnTick() < (this.pathFoundTick + QUEUE_SEARCH_TICKS)))) {
				standWhileBlocked();
				return this;
			}
		}
		if (!this.pathfindingActive && isMoveShutIn(simulation, worldCollision, pathingGrid, movementType, nextX, nextY,
				collisionSize)) {
			onMoveGiveUp(simulation);
			return this.unit.pollNextOrderBehavior(simulation);
		}
		// the way a search found round what stands there led no nearer
		if (!this.pathfindingActive && (this.rangedBehavior != null) && (this.searchCycles > 0)
				&& gotNoNearer() && this.rangedBehavior.actsWhereHeldUp(simulation)) {
			return this.unit.finishMoveBehavior(simulation, this.rangedBehavior);
		}
		if (!this.pathfindingActive && !twoStage
				&& meetsHeadOn(simulation, worldCollision, pathingGrid, movementType, nextX, nextY, collisionSize)
				&& worldCollision.getFootprintBlocker().isOrderedAfter(this.unit)) {
			// Measured: of two units sent through each other in the same instant the one ordered second turns aside first.
			standWhileBlocked();
			return this;
		}
		if (!this.pathfindingActive) {
			if ((this.followUnit == null) && (this.rangedBehavior instanceof CBehaviorAttack)
					&& (this.rangedBehavior.getTarget() instanceof CDestructable)) {
				aimAtApproachCell(simulation, (CDestructable) this.rangedBehavior.getTarget(), pathingGrid,
						movementType, collisionSize);
			}
			rememberSearch(simulation);
			simulation.findNaiveSlowPath(this.unit, this.followUnit, startFloatingX, startFloatingY,
					this.target, movementType, collisionSize, smoothsPath(simulation) && (this.searchCycles < 4),
					this);
			this.pathfindingActive = true;
			this.searchAfterBlock = true;
			// Measured on 1.29: of two units that block each other head-on only the one that searches
			// first goes round; the other keeps waiting for it to walk off instead of searching the same
			// way.
			if (meetsHeadOn(simulation, worldCollision, pathingGrid, movementType, nextX, nextY, collisionSize)) {
				this.unit.markWalked(simulation.getGameTurnTick());
				if (twoStage) {
					letsRound(worldCollision.getFootprintBlocker());
				}
			}
			// The way the unit was on is the way around the terrain; only what the units add to it counts as
			// a detour.
			this.pathLengthWhenBlocked = (this.path == null) ? 0 : pathLength(this.path);
			this.knownBehindOthers = waitsItsTurn && this.behindOthers && !hasWalkedSinceSearch();
			if (!waitsItsTurn) {
				this.searchCycles++;
			}
			standWhileBlocked();
			return this;
		}
		// The search is under way and the unit is blocked: it waits for the result instead of retrying the
		// same step again and again within this tick.
		standWhileBlocked();
		return this;
	}

	private static boolean walksByTwoStageRules(final CSimulation simulation, final MovementType movementType) {
		return simulation.usesTwoStagePathing() && TwoStagePathing.handles(movementType);
	}

	private static int walkTick(final CSimulation simulation) {
		return TwoStagePathing.walkTick(simulation, simulation.getGameTurnTick());
	}

	/** Whether the unit was pushed off its way a moment ago. */
	private boolean isTooSoonToSearch(final CSimulation simulation) {
		return (this.noSearchBeforeTick != 0) && (walkTick(simulation) < this.noSearchBeforeTick);
	}

	/**
	 * With the two-stage search a unit waits a little behind a walker that goes the same way or is not slower. A slower
	 * one that comes from elsewhere stands for longer, and this one goes round it when it is still there in the next step.
	 */
	private boolean waitsForWalker(final CSimulation simulation, final MovementType movementType, final float x,
			final float y, final float collisionSize) {
		final PathingGrid pathingGrid = simulation.getPathingGrid();
		final CWorldCollision worldCollision = simulation.getWorldCollision();
		if (!pathingGrid.isPathable(x, y, movementType, collisionSize)) {
			return false;
		}
		if (blockedByUnit(worldCollision, pathingGrid, x, y, movementType, collisionSize, simulation.getGameTurnTick())
				&& !isUnderWay(worldCollision.getFootprintBlocker())) {
			return false;
		}
		if (!isBehindWalker(worldCollision, pathingGrid, movementType, x, y, collisionSize)) {
			return false;
		}
		final CUnit walker = worldCollision.getFootprintBlocker();
		int ticks = PathSearchConstants.WAIT_BEHIND_WALKER_TICKS;
		if (!goesTheSameWay(walker) && (walker.getSpeed() < this.unit.getSpeed())) {
			letsRound(walker);
			ticks = 1;
		}
		return this.waitForWalkersTicks < Math.max(ticks, this.letsRoundTicks);
	}

	private boolean isBehindWalker(final CWorldCollision worldCollision, final PathingGrid pathingGrid,
			final MovementType movementType, final float x, final float y, final float collisionSize) {
		return blockedByUnit(worldCollision, pathingGrid, x, y, movementType, collisionSize, NOT_A_TICK)
				&& isUnderWay(worldCollision.getFootprintBlocker());
	}

	private static void letsRound(final CUnit walker) {
		((CBehaviorMove) walker.getCurrentBehavior()).letsRoundTicks = PathSearchConstants.LET_ROUND_TICKS;
	}

	private boolean goesTheSameWay(final CUnit walker) {
		final float turn = Math.abs(walker.getFacing() - this.unit.getFacing()) % 360f;
		return (turn < 90f) || (turn > 270f);
	}

	/** Whether the unit stands where it was when it was ordered to go with its group. */
	boolean isYetToSetOut() {
		return (this.group != null) && (this.movedDistance == 0) && !this.replacingPath && walksToPoint();
	}

	/** How far to the front the unit's slot lies in its group. */
	float getSlotAlong(final float directionX, final float directionY) {
		return (this.laneX * directionX) + (this.laneY * directionY);
	}

	/** Whether a unit of a group that others are in the way of searches again, until it has done so often enough. */
	private boolean triesOnInGroup(final CSimulation simulation) {
		return (this.group != null) && walksToPoint()
				&& walksByTwoStageRules(simulation, this.unit.getMovementType());
	}

	/** Whether another unit has the place this one goes to; for one that tries on, one that will walk off has not. */
	private boolean isPointTaken(final CSimulation simulation, final MovementType movementType,
			final float collisionSize) {
		return blockedByUnit(simulation.getWorldCollision(), simulation.getPathingGrid(), this.target.x, this.target.y,
				movementType, collisionSize, simulation.getGameTurnTick())
				&& !(triesOnInGroup(simulation) && isUnderWay(simulation.getWorldCollision().getFootprintBlocker()));
	}

	/** Whether the unit waits for its order to end instead of searching once more: one of a group others leave no way. */
	private boolean waitsToBeLetGo(final CSimulation simulation) {
		if (!triesOnInGroup(simulation)) {
			return false;
		}
		this.letGoTick = walkTick(simulation) + PathSearchConstants.LET_GO_TICKS;
		return true;
	}

	private boolean endsWaitInGroup(final CSimulation simulation) {
		if ((walkTick(simulation) < this.letGoTick)
				&& (this.unit.distance(this.target.x, this.target.y) > GIVE_UP_NEAR_TARGET)) {
			return false;
		}
		this.pathfindingFailedGiveUp = true;
		return true;
	}

	/**
	 * Measured on 1.29: a move order of a unit that others stand all around ends a moment after the unit stands, and
	 * the idle unit then fights the enemies beside it. One held up by units that are on their way themselves (the
	 * middle of a group that sets out) waits for them.
	 */
	private boolean isMoveShutIn(final CSimulation simulation, final CWorldCollision worldCollision,
			final PathingGrid pathingGrid, final MovementType movementType, final float x, final float y,
			final float collisionSize) {
		if (!isPlainMove() || (searchesFromHere() < SHUT_IN_SEARCHES) || !gotNoNearer()
				|| hasWalkedSinceSearch() || triesOnInGroup(simulation)) {
			return false;
		}
		final int footprintCells = PathingGrid.getFootprintCells(collisionSize);
		// a unit set down onto another one where it stands walks off it; it is not shut in by it
		return isHeldByStandingUnit(worldCollision, pathingGrid, movementType, x, y, footprintCells)
				&& !isHeldByStandingUnit(worldCollision, pathingGrid, movementType, this.unit.getX(), this.unit.getY(),
						footprintCells);
	}

	private boolean isHeldByUnitUnderWay(final CWorldCollision worldCollision, final PathingGrid pathingGrid,
			final MovementType movementType, final float x, final float y, final float collisionSize) {
		this.heldBy = null;
		if (!usesFootprint(movementType)) {
			return blockedByUnit(worldCollision, pathingGrid, x, y, movementType, collisionSize, NOT_A_TICK);
		}
		if (blockedByUnit(worldCollision, pathingGrid, x, y, movementType, collisionSize, NOT_A_TICK)) {
			final CUnit blocker = worldCollision.getFootprintBlocker();
			this.heldBy = isUnderWay(blocker) ? blocker : null;
		}
		return this.heldBy != null;
	}

	/**
	 * Units before a gap may stand so that each needs the place of the next one, round to the first: none of them would
	 * ever walk on. One of the smallest of them then goes out of the way of the one it holds up, and comes back.
	 */
	private boolean stepsAside(final CSimulation simulation) {
		final int step = simulation.getGameTurnTick();
		if (this.askedAsideBy != null) {
			final CUnit asking = this.askedAsideBy;
			this.askedAsideBy = null;
			if (isUnderWay(asking)) {
				final CBehaviorMove move = (CBehaviorMove) asking.getCurrentBehavior();
				if (move.steppingAside && (move.heldBy == this.unit)) {
					return stepAsideFor(simulation, asking, move, move.asideFromX, move.asideFromY);
				}
			}
		}
		if ((this.heldBy == null) || (step < (this.ringLookTick + RING_LOOK_TICKS)) || !mayStepAside(step)) {
			return false;
		}
		this.ringLookTick = step;
		CUnit behind = this.unit;
		CUnit held = this.heldBy;
		for (int i = 0; held != this.unit; i++) {
			if ((held == null) || (i == MOST_IN_RING) || !isUnderWay(held)) {
				return false;
			}
			final CBehaviorMove move = (CBehaviorMove) held.getCurrentBehavior();
			if (!move.heldUp || (move.mayStepAside(step) && stepsAsideBefore(held, this.unit))) {
				return false;
			}
			behind = held;
			held = move.heldBy;
		}
		final CBehaviorMove waiting = (CBehaviorMove) behind.getCurrentBehavior();
		return (waiting.path != null) && !waiting.path.isEmpty()
				&& stepAsideFor(simulation, behind, waiting, waiting.path.get(0).x, waiting.path.get(0).y);
	}

	private boolean stepAsideFor(final CSimulation simulation, final CUnit other, final CBehaviorMove move,
			final float awayFromX, final float awayFromY) {
		this.stepAsideTick = simulation.getGameTurnTick();
		final List<CPathPoint> aside = StepAside.find(simulation, this.unit, other, move.path, awayFromX, awayFromY);
		if (aside == null) {
			return false;
		}
		// while it turns the other one waits for it instead of stepping aside as well
		this.heldUp = false;
		this.heldBy = null;
		this.asideFromX = awayFromX;
		this.asideFromY = awayFromY;
		this.path = aside;
		this.pathReachesGoal = false;
		this.steppingAside = true;
		return true;
	}

	private boolean mayStepAside(final int step) {
		return !this.steppingAside && ((this.stepAsideTick == 0) || (step >= (this.stepAsideTick + STEP_ASIDE_TICKS)));
	}

	private static boolean stepsAsideBefore(final CUnit unit, final CUnit other) {
		final int cells = PathingGrid.getFootprintCells(unit.getUnitType().getCollisionSize());
		final int otherCells = PathingGrid.getFootprintCells(other.getUnitType().getCollisionSize());
		return (cells < otherCells) || ((cells == otherCells) && (unit.getHandleId() > other.getHandleId()));
	}

	/**
	 * Whether no side of the unit is free and a unit that is to walk off itself stands at one of them: the middle of a
	 * group that sets out, which waits for the others as in {@link #isMoveShutIn}. Or, when not on all sides, whether
	 * such a unit stands beside this one at all.
	 */
	private boolean isShutInByUnitsOnTheirWay(final CSimulation simulation, final MovementType movementType,
			final float collisionSize, final boolean onAllSides) {
		final PathingGrid pathingGrid = simulation.getPathingGrid();
		final CWorldCollision worldCollision = simulation.getWorldCollision();
		final int footprintCells = PathingGrid.getFootprintCells(collisionSize);
		boolean waitsForWalker = false;
		for (int side = 0; side < 4; side++) {
			final float x = this.unit.getX() + (side == 0 ? 32f : side == 1 ? -32f : 0f);
			final float y = this.unit.getY() + (side == 2 ? 32f : side == 3 ? -32f : 0f);
			if (!pathingGrid.isPathable(x, y, movementType, collisionSize)) {
				continue;
			}
			worldCollision.intersectsFootprintOtherThan(pathingGrid, x, y, footprintCells, this.unit, null, movementType,
					NOT_A_TICK);
			final CUnit blocker = worldCollision.getFootprintBlocker();
			if (blocker == null) {
				if (onAllSides) {
					return false;
				}
				continue;
			}
			waitsForWalker |= blocker.getCurrentBehavior() instanceof CBehaviorMove;
		}
		return waitsForWalker;
	}

	private boolean isHeldByStandingUnit(final CWorldCollision worldCollision, final PathingGrid pathingGrid,
			final MovementType movementType, final float x, final float y, final int footprintCells) {
		worldCollision.intersectsFootprintOtherThan(pathingGrid, x, y, footprintCells, this.unit, null, movementType,
				NOT_A_TICK);
		final CUnit blocker = worldCollision.getFootprintBlocker();
		return (blocker != null) && !(blocker.getCurrentBehavior() instanceof CBehaviorMove);
	}

	/** The unit was put somewhere else (SetUnitX): whether others leave it a way is judged anew from there. */
	public void onPlacedElsewhere() {
		this.searchCyclesBeforePlaced = this.searchCycles;
		if (this.longWay != null) {
			this.longWay.forget();
		}
		this.pushed = true;
	}

	private int searchesFromHere() {
		return this.searchCycles - Math.min(this.searchCycles, this.searchCyclesBeforePlaced);
	}

	/**
	 * Whether the unit got nowhere since its last search. A search takes a way through standing units when there is no
	 * other, so the length of the way found does not tell.
	 */
	private boolean gotNoNearer() {
		return Math.abs(this.unit.distance(this.target.x, this.target.y) - this.pathStartDistance) <= SHUT_IN_STEP;
	}

	private void notePathStart() {
		this.pathStartDistance = this.unit.distance(this.target.x, this.target.y);
		this.pathStartX = this.unit.getX();
		this.pathStartY = this.unit.getY();
	}

	/** A unit on its way round others comes no nearer to its goal for a while, but it is not shut in by them. */
	private boolean hasWalkedSinceSearch() {
		return StrictMath.hypot(this.unit.getX() - this.pathStartX, this.unit.getY() - this.pathStartY) > SHUT_IN_STEP;
	}

	/** Whether the unit that holds this one up is a walker that came the other way and was stopped lately. */
	private boolean meetsHeadOn(final CSimulation simulation, final CWorldCollision worldCollision,
			final PathingGrid pathingGrid, final MovementType movementType, final float x, final float y,
			final float collisionSize) {
		worldCollision.intersectsFootprintOtherThan(pathingGrid, x, y, PathingGrid.getFootprintCells(collisionSize),
				this.unit, null, movementType, NOT_A_TICK);
		final CUnit blocker = worldCollision.getFootprintBlocker();
		if ((blocker == null) || ((simulation.getGameTurnTick() - blocker.getLastWalkTick()) > HEAD_ON_RECENT_TICKS)) {
			return false;
		}
		float turn = Math.abs(blocker.getFacing() - this.unit.getFacing()) % 360f;
		if (turn > 180f) {
			turn = 360f - turn;
		}
		return (turn > 135f) && headsTheOtherWay(blocker);
	}

	/**
	 * Whether the blocker heads for a goal the opposite way to this unit's: in a crowd walking to the same place a unit
	 * that turned to go round faces back for a moment, but it is not coming the other way.
	 */
	private boolean headsTheOtherWay(final CUnit blocker) {
		final CBehavior behavior = blocker.getCurrentBehavior();
		if (!(behavior instanceof CBehaviorMove) || (this.target == null)) {
			return false;
		}
		final CPathPoint blockerGoal = ((CBehaviorMove) behavior).target;
		if (blockerGoal == null) {
			return false;
		}
		final double dot = ((blockerGoal.x - blocker.getX()) * (this.target.x - this.unit.getX()))
				+ ((blockerGoal.y - blocker.getY()) * (this.target.y - this.unit.getY()));
		return dot < 0;
	}

	/** A unit that is held up does not walk on the spot: it stands until it moves again. */
	private void standWhileBlocked() {
		if (this.wasWithinPropWindow) {
			playStandAnimation();
		}
		this.wasWithinPropWindow = false;
	}

	private void playStandAnimation() {
		if (this.unit.isScriptAnimationHeld()) {
			this.unit.getUnitAnimationListener().replayEndedAnimation();
		}
		else {
			this.unit.getUnitAnimationListener().playAnimation(false, PrimaryTag.STAND, SequenceUtils.EMPTY, 1.0f,
					true);
		}
	}

	/**
	 * Measured on 1.29: a unit chasing a target it picked itself (acquired, attacked back)
	 * drops the chase as soon as the target dies or is removed, while one ordered onto the target walks on to where it
	 * was and stops there.
	 */
	private boolean isUnorderedChaseOfLostTarget(final CSimulation simulation) {
		if (!(this.rangedBehavior instanceof CBehaviorAttack)) {
			return false;
		}
		final COrder order = this.unit.getCurrentOrder();
		if (order instanceof COrderTargetWidget) {
			return false;
		}
		return !((CBehaviorAttack) this.rangedBehavior).checkTargetStillValid(simulation);
	}

	/**
	 * Measured on 1.29: a unit ordered to attack a destructable whose middle cannot be reached (a gate standing in a
	 * forest) walks to the free spot next to the destructable that is nearest by its way there, and attacks from
	 * there; it does not walk to the free spot nearest the middle and give up. The footprint is the destructable's
	 * pathing map as the attack range check sees it. A group spreads along the destructable: a spot where another
	 * unit already stands is passed over, and a unit stopped by the others on its way picks the next free spot.
	 */
	private void aimAtApproachCell(final CSimulation simulation, final CDestructable dest,
			final PathingGrid pathingGrid, final MovementType movementType, final float collisionSize) {
		if (pathingGrid.isPathable(dest.getX(), dest.getY(), movementType, collisionSize)) {
			return;
		}
		final ArgbImage pathingMap = dest.isDead() ? dest.getDestType().getPathingDeathPixelMap()
				: dest.getDestType().getPathingPixelMap();
		if (pathingMap == null) {
			return;
		}
		final float reach = collisionSize + 32f;
		final boolean[] nearFootprint = approachFootprint(pathingGrid, dest, pathingMap, reach);
		final int[] nearWindow = this.approachWindow;
		final int width = pathingGrid.getWidth();
		final int height = pathingGrid.getHeight();
		final int startX = pathingGrid.getCellX(this.unit.getX());
		final int startY = pathingGrid.getCellY(this.unit.getY());
		if ((startX < 0) || (startY < 0) || (startX >= width) || (startY >= height)) {
			return;
		}
		final BitSet seen = new BitSet(width * height);
		final int[] queue = new int[APPROACH_SEARCH_CELLS];
		int head = 0;
		int tail = 0;
		queue[tail++] = (startY * width) + startX;
		seen.set((startY * width) + startX);
		while (head < tail) {
			final int cell = queue[head++];
			final int cellX = cell % width;
			final int cellY = cell / width;
			final float worldX = pathingGrid.getWorldX(cellX);
			final float worldY = pathingGrid.getWorldY(cellY);
			final int windowX = cellX - nearWindow[0];
			final int windowY = cellY - nearWindow[1];
			if ((windowX >= 0) && (windowY >= 0) && (windowX < nearWindow[2]) && (windowY < nearWindow[3])
					&& nearFootprint[(windowY * nearWindow[2]) + windowX]
					&& !isSpotTaken(simulation, worldX, worldY, movementType, collisionSize)) {
				this.target = new CPathPoint(worldX, worldY);
				return;
			}
			for (int direction = 0; direction < 4; direction++) {
				final int nextX = cellX + ((direction == 0) ? 1 : (direction == 1) ? -1 : 0);
				final int nextY = cellY + ((direction == 2) ? 1 : (direction == 3) ? -1 : 0);
				if ((nextX < 0) || (nextY < 0) || (nextX >= width) || (nextY >= height)) {
					continue;
				}
				final int next = (nextY * width) + nextX;
				if (seen.get(next)) {
					continue;
				}
				seen.set(next);
				if ((tail < queue.length) && pathingGrid.isPathable(pathingGrid.getWorldX(nextX),
						pathingGrid.getWorldY(nextY), movementType, collisionSize)) {
					queue[tail++] = next;
				}
			}
		}
	}

	/**
	 * The cells within reach of the destructable's pathing as the grid holds it (a diagonal gate is a band of cells,
	 * not the box around it), in a window of the grid whose origin and size are left in approachWindow.
	 */
	private boolean[] approachFootprint(final PathingGrid pathingGrid, final CDestructable dest,
			final ArgbImage pathingMap, final float reach) {
		final int rotation = (dest.getPathingRotation() + 450) % 360;
		final boolean turned = (rotation % 180) != 0;
		final int divW = turned ? pathingMap.getHeight() : pathingMap.getWidth();
		final int divH = turned ? pathingMap.getWidth() : pathingMap.getHeight();
		final int originX = pathingGrid.getCellX(dest.getX()) - (divW / 2);
		final int originY = pathingGrid.getCellY(dest.getY()) - (divH / 2);
		final int margin = (int) Math.ceil(reach / 32f) + 1;
		final int windowWidth = divW + (2 * margin);
		final int windowHeight = divH + (2 * margin);
		this.approachWindow[0] = originX - margin;
		this.approachWindow[1] = originY - margin;
		this.approachWindow[2] = windowWidth;
		this.approachWindow[3] = windowHeight;
		final boolean[] near = new boolean[windowWidth * windowHeight];
		final float reachSquare = reach * reach;
		for (int j = 0; j < pathingMap.getHeight(); j++) {
			for (int i = 0; i < pathingMap.getWidth(); i++) {
				if (!PathingGrid.textureBlocksWalking(pathingMap.getRGB(i, pathingMap.getHeight() - 1 - j))) {
					continue;
				}
				// the same layout PathingGrid.blitPathingOverlayTexture gives the texture
				final int x;
				final int y;
				switch (rotation) {
				case 90:
					x = pathingMap.getHeight() - 1 - j;
					y = i;
					break;
				case 180:
					x = pathingMap.getWidth() - 1 - i;
					y = pathingMap.getHeight() - 1 - j;
					break;
				case 270:
					x = j;
					y = pathingMap.getWidth() - 1 - i;
					break;
				default:
					x = i;
					y = j;
				}
				for (int offsetY = -margin; offsetY <= margin; offsetY++) {
					final float outY = Math.max(0f, (Math.abs(offsetY) * 32f) - 16f);
					for (int offsetX = -margin; offsetX <= margin; offsetX++) {
						final float outX = Math.max(0f, (Math.abs(offsetX) * 32f) - 16f);
						if (((outX * outX) + (outY * outY)) <= reachSquare) {
							near[((y + offsetY + margin) * windowWidth) + x + offsetX + margin] = true;
						}
					}
				}
			}
		}
		return near;
	}

	private boolean isSpotTaken(final CSimulation simulation, final float x, final float y,
			final MovementType movementType, final float collisionSize) {
		return blockedByUnit(simulation.getWorldCollision(), simulation.getPathingGrid(), x, y, movementType,
				collisionSize, simulation.getGameTurnTick());
	}

	/**
	 * Whether another unit is in the way of this one at the point. Units on the ground are in the way when they share a
	 * pathing cell of the footprint the unit stands on, others when their collision squares overlap; with a
	 * tick, units that walk at that tick are left out.
	 */
	private boolean blockedByUnit(final CWorldCollision worldCollision, final PathingGrid pathingGrid, final float x,
			final float y, final MovementType movementType, final float collisionSize, final int gameTurnTick) {
		if (usesFootprint(movementType)) {
			return worldCollision.intersectsFootprintOtherThan(pathingGrid, x, y,
					PathingGrid.getFootprintCells(collisionSize), this.unit, null, movementType, gameTurnTick);
		}
		if (this.unit.getCollisionRectangle() != null) {
			tempRect.set(this.unit.getCollisionRectangle());
		}
		else {
			tempRect.set(x, y, 0, 0);
		}
		tempRect.setCenter(x, y);
		if ((movementType == MovementType.FLY) && (this.unit.getCollisionRectangle() != null)) {
			return worldCollision.intersectsAirUnitOtherThan(tempRect, this.unit.getCollisionRectangle(), this.unit,
					gameTurnTick);
		}
		if (gameTurnTick == NOT_A_TICK) {
			return worldCollision.intersectsAnythingOtherThan(tempRect, this.unit, movementType, false);
		}
		return worldCollision.intersectsStandingUnitOtherThan(tempRect, this.unit, null, movementType, gameTurnTick);
	}

	/**
	 * Measured on 1.29: a unit ordered to attack a target that leaves its owner's sight (out in the fog, or invisible)
	 * does not keep up with it; it walks on to the spot where the target was last seen and stops there, as it does
	 * when the target dies. A unit that follows or walks up for a cast does the same. An attack ordered on a target
	 * never seen walks to where that stood at the order, and ends there.
	 */
	private void walkOnToLastSightingOfOrderedTarget(final CSimulation simulation) {
		if (this.unseenTarget != null) {
			// Found again where the walk ends (close enough for the unit's own look), the target is followed on; sighted by
			// the owner's other units far away it is not.
			if (this.unseenTarget.isDead() || this.unseenTarget.isRemovedFromGame()
					|| (this.unseenTarget.isVisible(simulation, this.unit.getPlayerIndex())
							&& (isWalkPastUnseenTarget()
									|| (this.unit.distance(this.unseenTarget) <= this.unit.getAcquisitionRange())))) {
				final CUnit again = this.unseenTarget;
				this.unseenTarget = null;
				if (!again.isDead() && !again.isRemovedFromGame()) {
					cancelSearchForNewPath(simulation);
					this.followUnit = again;
					this.followSeen = true;
					this.followSeenX = again.getX();
					this.followSeenY = again.getY();
					this.target = new CPathPoint(again.getX(), again.getY());
				}
			}
			return;
		}
		if (!losesUnseenTarget() || this.followUnit.isDead() || this.followUnit.isRemovedFromGame()) {
			return;
		}
		if (this.followUnit.isVisible(simulation, this.unit.getPlayerIndex())) {
			this.followSeen = true;
			this.followSeenX = this.followUnit.getX();
			this.followSeenY = this.followUnit.getY();
		}
		else if (this.followSeen || isOrderedAttackOnUnseen()) {
			cancelSearchForNewPath(simulation);
			this.unseenTargetNeverSighted = !this.followSeen;
			this.unseenTarget = this.followUnit;
			this.followUnit = null;
			this.followSeen = false;
			this.target = new CPathPoint(this.followSeenX, this.followSeenY);
		}
	}

	/** Not a chase that the fog does not end, as when an unseen attacker is answered. */
	private boolean isOrderedAttackOnUnseen() {
		return (this.rangedBehavior instanceof CBehaviorAttack)
				&& !((CBehaviorAttack) this.rangedBehavior).isThroughFog();
	}

	private boolean losesUnseenTarget() {
		if (this.rangedBehavior instanceof CBehaviorAttack) {
			return this.unit.getCurrentOrder() instanceof COrderTargetWidget;
		}
		// a player always knows where his own units are, also one that sees nothing
		return ((this.rangedBehavior instanceof CBehaviorFollow) || isSpellOnUnit())
				&& (this.followUnit.getPlayerIndex() != this.unit.getPlayerIndex());
	}

	/** Whether the owner has seen the unit walked after since this walk began, or is walking to where it was seen. */
	boolean hasSightedFollowedUnit() {
		return this.followSeen || ((this.unseenTarget != null) && !this.unseenTargetNeverSighted);
	}

	/** Coming near the unseen target must not end a follow or start a cast: the unit does not know that it is there. */
	private boolean isWalkPastUnseenTarget() {
		return (this.unseenTarget != null) && !(this.rangedBehavior instanceof CBehaviorAttack);
	}

	/** The walk to where a unit was last seen that went out of sight while this one stood beside it. */
	CBehaviorMove resetToLastSighting(final CUnit unseen, final float x, final float y,
			final CRangedBehavior rangedBehavior) {
		reset(new AbilityPointTarget(x, y), rangedBehavior, false);
		this.unseenTarget = unseen;
		this.unseenTargetNeverSighted = false;
		return this;
	}

	/** Where the unit about to be followed stands, seen by the owner. */
	void setFollowSeenAt(final float x, final float y) {
		this.followSeen = true;
		this.followSeenX = x;
		this.followSeenY = y;
	}

	/**
	 * The way goes on through a Way Gate: the unit is moved as soon as it is in the gate's area. A gate that has been
	 * switched off, removed or given another destination since the way was found makes the unit look for a new one.
	 *
	 * @return false when a trigger of a region at the other side gave the unit another order
	 */
	private boolean enterWayGate(final CSimulation simulation, final CWayGatePoint point) {
		final CAbilityWayGate wayGate = point.gate.getFirstAbilityOfType(CAbilityWayGate.class);
		if ((wayGate == null) || !wayGate.isOpenTo(simulation.getPathingGrid(), point.gate, this.unit.getMovementType())
				|| (wayGate.getDestination().x != point.toX) || (wayGate.getDestination().y != point.toY)
				|| !wayGate.isInArea(point.gate, point.x, point.y)) {
			dropPath(simulation);
			return true;
		}
		final CBehavior behavior = this.unit.getCurrentBehavior();
		final int resets = this.resetCount;
		if (wayGate.isInArea(point.gate, this.unit.getX(), this.unit.getY())
				&& wayGate.teleport(simulation, point.gate, this.unit)) {
			if (hasNewOrder(behavior, resets)) {
				return false;
			}
			stand();
			this.pushed = false;
			if (this.pathfindingActive) {
				// asked from the near side of the gate
				simulation.removeFromPathfindingQueue(this);
				this.pathfindingActive = false;
				this.followSearch = false;
			}
			this.path.remove(0);
			stand();
			notePathStart();
		}
		return true;
	}

	/** Whether the way may lead through Way Gates; an order on a gate has rules of its own for that. */
	public boolean mayTakeWayGates() {
		return !(this.rangedBehavior instanceof CBehaviorMoveThroughWayGate);
	}

	private void dropPath(final CSimulation simulation) {
		if (this.pathfindingActive) {
			simulation.removeFromPathfindingQueue(this);
			this.pathfindingActive = false;
		}
		this.path = null;
		this.replacingPath = false;
		if (this.longWay != null) {
			this.longWay.forget();
		}
	}

	private void cancelSearchForNewPath(final CSimulation simulation) {
		dropPath(simulation);
		this.searchCycles = 0;
		this.searchCyclesBeforePlaced = 0;
	}

	/**
	 * Measured on 1.29: a unit that swims and stands on land takes a move order, but stays where it is and the order
	 * ends.
	 */
	private boolean isAshore(final CSimulation simulation) {
		return (this.unit.getMovementType() == MovementType.FLOAT) && (this.followUnit == null)
				&& (this.rangedBehavior == null) && !this.unit.isPathingDisabled()
				&& !MovementType.FLOAT.isPathable(
						simulation.getPathingGrid().getTerrainPathing(this.unit.getX(), this.unit.getY()));
	}

	private void onMoveGiveUp(final CSimulation simulation) {
		// the order is over, so a script finds the unit at the place it stopped at
		this.unit.clearStepDistance();
		// An attack-move whose point cannot be reached ends where the walk ended (1.29), instead of starting again
		// as the unit's default behaviour.
		if ((this.rangedBehavior instanceof CBehaviorAttackMove)
				|| ((this.rangedBehavior instanceof CBehaviorFollow) && (this.unseenTarget != null))) {
			this.unit.setDefaultBehavior(this.unit.getStopBehavior());
		}
		else if (isAttackOnStandingUnit(simulation)) {
			this.unit.delayNextIdleLook(simulation, this.movedDistance > 0);
		}
		else if (isSpellOnUnit() && isAutoOrder()) {
			// Otherwise a healer's next look, a moment later, sends it to the same ally again without end.
			this.unit.rememberCastGivenUp(simulation, this.followUnit);
		}
		if (this.rangedBehavior != null) {
			this.rangedBehavior.onWalkGivenUp(simulation);
			this.rangedBehavior.endMove(simulation, true);
		}
	}

	private final class TargetVisitingResetter implements AbilityTargetVisitor<Void> {
		private int highlightOrderId;

		private TargetVisitingResetter reset(final int highlightOrderId) {
			this.highlightOrderId = highlightOrderId;
			return this;
		}

		@Override
		public Void accept(final AbilityPointTarget target) {
			internalResetMove(this.highlightOrderId, target.x, target.y);
			return null;
		}

		@Override
		public Void accept(final CUnit target) {
			internalResetMove(this.highlightOrderId, target);
			return null;
		}

		@Override
		public Void accept(final CDestructable target) {
			internalResetMove(this.highlightOrderId, target.getX(), target.getY());
			CBehaviorMove.this.approachTarget = target;
			return null;
		}

		@Override
		public Void accept(final CItem target) {
			internalResetMove(this.highlightOrderId, target.getX(), target.getY());
			return null;
		}
	}

	@Override
	public void begin(final CSimulation game) {
		this.takenOver = false;
		if (this.disableCollision) {
			this.unit.setNoCollisionMovementType(true);
		}
	}

	@Override
	public void end(final CSimulation game, final boolean interrupted) {
		if (this.disableCollision) {
			this.unit.setNoCollisionMovementType(false);
		}
		if ((this.rangedBehavior != null) && !this.takenOver) {
			this.rangedBehavior.endMove(game, interrupted);
		}
		this.takenOver = false;
		if (!((this.rangedBehavior instanceof CBehaviorAttackMove)
				&& ((CBehaviorAttackMove) this.rangedBehavior).isGivenAgain())) {
			withdrawSearch(game);
		}
	}

	/**
	 * Takes the search of a unit that no longer walks (it died, stopped, began to fight, was removed) out of the queue, so
	 * that the searches behind it do not wait for a way nobody walks. A walk that begins right after has its place.
	 */
	public void withdrawSearch(final CSimulation simulation) {
		if (this.pathfindingActive) {
			simulation.removeFromPathfindingQueue(this);
			this.pathfindingActive = false;
			this.followSearch = false;
		}
	}

	public CUnit getUnit() {
		return this.unit;
	}

	public CRangedBehavior getRangedBehavior() {
		return this.rangedBehavior;
	}

	@Override
	public boolean isAutoOrder() {
		return (this.rangedBehavior != null) && this.rangedBehavior.isAutoOrder();
	}

	/**
	 * A search started for an earlier target (the order was replaced while it ran) brings nothing: the unit asks for
	 * a path to its current target on its next update. Measured on 1.29: a new move order given right after a long
	 * one goes straight to the new point.
	 */
	public void pathFound(final CPathPoint searchedGoal, final List<CPathPoint> waypoints, final boolean reachesGoal,
			final CSimulation simulation) {
		if ((searchedGoal != this.target) && ((searchedGoal != this.sharedGoal) || (this.sharedGoal == null))) {
			this.pathfindingActive = false;
			this.followSearch = false;
			return;
		}
		if (searchedGoal == this.sharedGoal) {
			final List<CPathPoint> lanePath = !waypoints.isEmpty() ? shiftToLane(waypoints, reachesGoal, simulation)
					: null;
			if (lanePath == null) {
				// the slot or the shared way is no good: this unit finds its own way to its slot
				this.sharedRouteOff = true;
				this.pathfindingActive = false;
				this.followSearch = false;
				this.replacingPath = false;
				this.path = null;
				return;
			}
			pathFound(lanePath, reachesGoal, simulation);
			return;
		}
		pathFound(waypoints, reachesGoal, simulation);
	}

	public LongWay getLongWay() {
		if (this.longWay == null) {
			this.longWay = new LongWay();
		}
		return this.longWay;
	}

	private boolean isSearchedGoal(final CPathPoint searchedGoal) {
		return (searchedGoal == this.target) || ((searchedGoal == this.sharedGoal) && (this.sharedGoal != null));
	}

	/**
	 * The first stage of a two-stage search is done: a way to the group's point is moved over to the unit's lane.
	 * Returns false when nobody walks the way and there is nothing more to search for it.
	 */
	public boolean longWayFound(final CPathPoint searchedGoal, final SearchPath way, final boolean reachesGoal,
			final CSimulation simulation) {
		if (isSearchedGoal(searchedGoal)) {
			if (searchedGoal == this.target) {
				return true;
			}
			final List<CPathPoint> lanePath = way.size() == 0 ? null
					: shiftToLane(way.toList(), reachesGoal, simulation);
			if (lanePath != null) {
				way.copy(lanePath);
				return true;
			}
			this.sharedRouteOff = true;
			this.replacingPath = false;
			this.path = null;
		}
		this.pathfindingActive = false;
		this.followSearch = false;
		return false;
	}

	/** The next piece of the long way of a two-stage search; it is in the unit's lane already. */
	public void wayPieceFound(final CPathPoint searchedGoal, final List<CPathPoint> waypoints,
			final boolean reachesGoal, final CSimulation simulation) {
		if (!isSearchedGoal(searchedGoal)) {
			this.pathfindingActive = false;
			this.followSearch = false;
			return;
		}
		this.behindOthers = false;
		pathFound(waypoints, reachesGoal, simulation);
	}

	public void pathFound(final List<CPathPoint> waypoints, final boolean reachesGoal,
			final CSimulation simulation) {
		if (this.longWay != null) {
			this.longWay.leave();
		}
		this.pathfindingActive = false;
		this.followSearch = false;
		this.replacingPath = false;
		this.path = waypoints;
		this.pathReachesGoal = reachesGoal;
		this.steppingAside = false;
		this.knownBehindOthers = false;
		this.pathFoundTick = simulation.getGameTurnTick();
		if ((this.stayTick == 0) || ((this.unit.distance(this.stayX, this.stayY) > CROWD_STEP)
				&& (reachesGoal || !circlesCrowd(simulation, waypoints)))) {
			this.stayX = this.unit.getX();
			this.stayY = this.unit.getY();
			this.stayTick = this.pathFoundTick;
		}
		else if (!reachesGoal && isPlainMove() && (this.pathFoundTick >= (this.stayTick
				+ (this.unit.distance(this.stayX, this.stayY) > CROWD_STEP ? CIRCLE_TICKS : CROWD_TICKS)))
				&& leadsHardlyNearer(waypoints)) {
			this.pathfindingFailedGiveUp = true;
		}
		final boolean searchedAfterBlock = this.searchAfterBlock;
		this.searchAfterBlock = false;
		if (searchedAfterBlock && isPlainMove()
				&& (this.unit.distance(this.target.x, this.target.y) <= GIVE_UP_NEAR_TARGET) && !waypoints.isEmpty()
				&& (!triesOnInGroup(simulation) || isPointTaken(simulation, this.unit.getMovementType(),
						this.unit.getUnitType().getCollisionSize()))
				&& (pathLength(waypoints) > ((2 * Math.max(this.pathLengthWhenBlocked,
						waypoints.get(waypoints.size() - 1).distance(this.unit.getX(), this.unit.getY())))
						+ MAX_DETOUR_AROUND_UNITS))) {
			// As in 1.29, a unit stopped by standing units on its way to a taken point stops near it instead of
			// walking far around them.
			this.pathfindingFailedGiveUp = true;
		}
		final boolean gotNowhere = searchedAfterBlock && gotNoNearer();
		notePathStart();
		if (!reachesGoal && isAttackOnStandingUnit(simulation) && endsNoNearer(waypoints)) {
			// as near as it gets already: more searches would find the same
			this.pathfindingFailedGiveUp = true;
			this.unit.rememberUnreachable(simulation, this.followUnit);
		}
		if (this.firstPathfindJob) {
			this.firstPathfindJob = false;
		}
		else if (this.searchCycles > 6) {
			if ((this.rangedBehavior instanceof CBehaviorPatrol) && gotNowhere) {
				// Measured on 1.29: a patrol goes on as soon as the units round it are gone.
				this.giveUpUntilTurnTick = simulation.getGameTurnTick() + SHUT_IN_PATROL_SEARCH_TICKS;
			}
			else if (waitsToBeLetGo(simulation)) {
				return;
			}
			else if (this.searchCycles > 9) {
				this.pathfindingFailedGiveUp = true;
			}
			else {
				this.giveUpUntilTurnTick = simulation.getGameTurnTick()
						+ CTimer.wholeSteps(5);
			}
		}
	}

	private boolean smoothsPath(final CSimulation simulation) {
		return !walksRowsToStandingTarget(simulation);
	}

	/**
	 * Measured: the way of an attack to a standing unit, from further away than a short walk, is not smoothed and runs
	 * on the cell centres (1.29 walks the grid row of its start up to the target); a short walk, a creep target the
	 * unit was not ordered to attack, spell approaches, work orders and the way to a walking unit are unchanged.
	 */
	public boolean walksRowsToStandingTarget(final CSimulation simulation) {
		return (this.followUnit != null) && (this.rangedBehavior instanceof CBehaviorAttack)
				&& !this.followUnit.isBuilding()
				&& !this.followUnit.isWalking(simulation.getGameTurnTick())
				&& (StrictMath.hypot(this.unit.getX() - this.followUnit.getX(),
						this.unit.getY() - this.followUnit.getY()) > ROW_PATH_MIN_DISTANCE)
				&& (!simulation.isNeutralAggressive(this.followUnit.getPlayerIndex())
						|| isOrderedAgainstFollowUnit(simulation));
	}

	/** An attack ordered on this very unit, not one taken up on the way of an attack-move or by acquisition. */
	private boolean isOrderedAgainstFollowUnit(final CSimulation simulation) {
		final COrder order = this.unit.getCurrentOrder();
		return (order != null) && (order.getTarget(simulation) == this.followUnit);
	}

	/**
	 * Measured: an attack on a standing unit from further away than a short walk, ordered or taken up by an idle unit,
	 * goes straight from where the unit stands to the centre of a cell on the near side of the target: two cells toward
	 * the unit along the axis the target lies on (a diagonal one: two on both axes). Across that axis it is the cell next
	 * to the target's toward the unit, but the unit keeps its own row (or column) while the target is less than two cells
	 * across toward higher coordinates or less than three toward lower ones. Returns null when the order does not walk
	 * that way.
	 */
	public CPathPoint approachCell(final CSimulation simulation, final float fromX, final float fromY) {
		if (!walksRowsToStandingTarget(simulation)
				|| (!isOrderedAgainstFollowUnit(simulation) && (this.unit.getCurrentOrder() != null))) {
			return null;
		}
		final float targetX = this.followUnit.getX();
		final float targetY = this.followUnit.getY();
		final float ax = Math.abs(targetX - fromX);
		final float ay = Math.abs(targetY - fromY);
		final boolean alongX = ay <= (1.2f * ax);
		final boolean alongY = ax <= (1.2f * ay);
		return new CPathPoint(approachCoordinate(targetX, fromX, alongX), approachCoordinate(targetY, fromY, alongY));
	}

	private static float approachCoordinate(final float target, final float from, final boolean along) {
		final int fromCell = (int) StrictMath.floor(from / 32f);
		int targetCell = (int) StrictMath.floor(target / 32f);
		final int cell;
		if (along) {
			cell = targetCell - (2 * Integer.signum(targetCell - fromCell));
		}
		else {
			if ((targetCell > fromCell) && ((targetCell * 32f) == target)) {
				// a target right on a cell line counts in the cell on the unit's side
				targetCell--;
			}
			final int cells = targetCell - fromCell;
			cell = ((cells >= 2) || (cells <= -3)) ? targetCell - Integer.signum(cells) : fromCell;
		}
		return (cell * 32f) + 16f;
	}

	public void pathFoundToApproachCell(final CPathPoint searchedGoal, final CPathPoint cell,
			final CSimulation simulation) {
		this.approachCell = cell;
		final List<CPathPoint> waypoints = new ArrayList<>();
		waypoints.add(cell);
		pathFound(searchedGoal, waypoints, true, simulation);
	}

	private static boolean isMoveId(final int orderId) {
		return (orderId == OrderIds.move) || (orderId == OrderIds.smart) || (orderId == OrderIds._locustwander);
	}

	/** A move order given to the unit itself (not one an AI or a group march issues on its way). */
	public boolean isMoveOrder() {
		final COrder order = this.unit.getCurrentOrder();
		return (this.followUnit == null) && (this.rangedBehavior == null) && (order != null)
				&& isMoveId(order.getOrderId());
	}

	/**
	 * A move to a point that a player or a script ordered: not a flight from an attacker, an approach for an attack or
	 * a spell, or a follow.
	 */
	public boolean isOrderedPointMove() {
		return (this.followUnit == null) && (this.rangedBehavior == null)
				&& isMoveId(this.highlightOrderId)
				&& !this.unit.isFleeing();
	}

	/** Whether the search under way is the first one of this move, not one made on the way. */
	public boolean isFirstSearch() {
		return this.firstPathfindJob;
	}

	private boolean isPlainMove() {
		return (this.followUnit == null)
				&& ((this.rangedBehavior == null) || (this.rangedBehavior instanceof CBehaviorAttackMove));
	}

	private double pathLength(final List<CPathPoint> waypoints) {
		double length = 0;
		float x = this.unit.getX();
		float y = this.unit.getY();
		for (final CPathPoint point : waypoints) {
			length += point.distance(x, y);
			final boolean throughGate = point instanceof CWayGatePoint;
			x = throughGate ? ((CWayGatePoint) point).toX : point.x;
			y = throughGate ? ((CWayGatePoint) point).toY : point.y;
		}
		return length;
	}

	/**
	 * A cast on a unit.
	 */
	private boolean isSpellOnUnit() {
		return ((this.rangedBehavior instanceof ABBehavior) || (this.rangedBehavior instanceof CBehaviorTargetSpellBase))
				&& (this.followUnit != null);
	}

	/** The way of an ordered attack or a follow to where its target was last seen. */
	private boolean isWalkToLastSighting() {
		return ((this.rangedBehavior instanceof CBehaviorAttack) || (this.rangedBehavior instanceof CBehaviorFollow))
				&& (this.followUnit == null) && (this.rangedBehavior.getTarget() instanceof CUnit);
	}

	/**
	 * A cast on a point. Measured on 1.29: when the way to the point ends short of it (a unit standing beside it, walls
	 * round it) the order ends where the unit stands, as a move to such a point does.
	 */
	private boolean isSpellAtPoint() {
		return ((this.rangedBehavior instanceof ABBehavior) || (this.rangedBehavior instanceof CBehaviorTargetSpellBase))
				&& (this.followUnit == null);
	}

	/**
	 * A cast on a unit that cannot be reached (a building, a unit ringed by others): the searches bring the unit no
	 * nearer, so the order ends where the unit stands, as on 1.29.
	 */
	private boolean isSpellOnUnreachableUnit() {
		return isSpellOnUnit() && (this.searchCycles > UNREACHABLE_TARGET_SEARCHES)
				&& (this.unit.distance(this.target.x, this.target.y) > (this.pathStartDistance - 64));
	}

	/**
	 * Measured: a patrol to a point no way leads to, inside a closed ring, goes on to its next point when it stands as near
	 * as it gets. One that has not come away from where it began waits: it would turn in every step.
	 */
	private boolean isPatrolNoNearer() {
		return (this.rangedBehavior instanceof CBehaviorPatrol) && (this.movedDistance > SHUT_IN_STEP)
				&& (this.unit.distance(this.target.x, this.target.y) > (this.pathStartDistance - SHUT_IN_STEP));
	}

	/** A worker that came no nearer its tree while another stands in reach of it. */
	private boolean isHarvestNoNearer(final CSimulation simulation) {
		return (this.rangedBehavior instanceof final CBehaviorHarvest harvest)
				&& (this.unit.distance(this.target.x, this.target.y) > (this.pathStartDistance - 64))
				&& (harvest.otherTreeInReach(simulation) != null);
	}

	/**
	 * An attack on a unit that stands where others leave no way to it. Measured on 1.29: the attack, ordered or taken by
	 * the unit itself, ends soon after the unit stands as near as it gets, and the idle unit looks for a target anew.
	 */
	private boolean isAttackOnStandingUnit(final CSimulation simulation) {
		return (this.rangedBehavior instanceof CBehaviorAttack) && (this.followUnit != null)
				&& !this.followUnit.isBuilding() && !this.followUnit.isWalking(simulation.getGameTurnTick());
	}

	/**
	 * Measured on 1.29: a siege unit does not walk up to an enemy it took itself that has come nearer than its minimum
	 * range; it goes on with what it did (a Glaive Thrower on an attack-move walks on to the point).
	 */
	private boolean isUnorderedChaseInsideMinimumRange() {
		return (this.rangedBehavior instanceof CBehaviorAttack) && (this.followUnit != null)
				&& !(this.unit.getCurrentOrder() instanceof COrderTargetWidget)
				&& (this.unit.distance(this.followUnit) < this.unit.getMinimumAttackRange());
	}

	private boolean endsNoNearer(final List<CPathPoint> waypoints) {
		return waypoints.isEmpty() || ((waypoints.get(waypoints.size() - 1).distance(this.target.x, this.target.y)
				- this.unit.getUnitType().getCollisionSize()) > (this.pathStartDistance - 64));
	}

	private boolean isAttackOnUnreachableUnit(final CSimulation simulation) {
		return (searchesFromHere() > UNREACHABLE_TARGET_SEARCHES) && isAttackOnStandingUnit(simulation)
				&& (this.unit.distance(this.target.x, this.target.y) > (this.pathStartDistance - 64));
	}

	/**
	 * Measured: a unit whose target cannot be reached walks to the reachable point nearest to it and stops. A search
	 * cut short by its iteration limit also ends at such a point, so the unit searches again from there while that
	 * brought it closer; at a wall that scripts have made it stops. A unit on its way to act on something (attack a
	 * building, harvest, build) heads on toward it instead, since its own range decides when it has arrived.
	 */
	private CBehavior endOfPartialPath(final CSimulation simulation, final MovementType movementType,
			final float collisionSize) {
		// The last point of a way that stops short of its goal may be within reach, at the corner of a building:
		// asked before the way is judged, or a walk of a few steps ends the order there
		if ((this.rangedBehavior != null) && !isWalkPastUnseenTarget()
				&& this.rangedBehavior.isWithinRangeAtEndOfWay(simulation)) {
			return this.unit.finishMoveBehavior(simulation, this.rangedBehavior);
		}
		final boolean plainMove = (this.rangedBehavior == null)
				|| (this.rangedBehavior instanceof CBehaviorAttackMove)
				|| ((this.rangedBehavior instanceof CBehaviorMoveThroughWayGate)
						&& ((CBehaviorMoveThroughWayGate) this.rangedBehavior).walksUpToGate());
		// A cast on a unit that cannot be reached ends where the way ends (1.29: a tick or two after the unit stops),
		// so such a way is judged like a plain move's: one more search, and no nearer than before ends the order.
		if (!plainMove && !isSpellOnUnit() && !isSpellAtPoint() && !isAttackOnStandingUnit(simulation)) {
			if (this.rangedBehavior instanceof CBehaviorWispHarvest) {
				final CBehavior next = ((CBehaviorWispHarvest) this.rangedBehavior).onPathEnd(simulation);
				if (next != null) {
					return next;
				}
			}
			// Measured on 1.29: a worker whose way comes no nearer its tree cuts another in reach a second later.
			if (isSpellOnUnreachableUnit() || isHarvestNoNearer(simulation)) {
				onMoveGiveUp(simulation);
				return this.unit.pollNextOrderBehavior(simulation);
			}
			if (this.rangedBehavior.actsWhereHeldUp(simulation) || isPatrolNoNearer()) {
				return this.unit.finishMoveBehavior(simulation, this.rangedBehavior);
			}
			this.pathReachesGoal = true;
			return this;
		}
		final double distance = this.unit.distance(this.target.x, this.target.y);
		boolean waitsItsTurn = false;
		if (this.steppingAside) {
			this.steppingAside = false;
			this.knownBehindOthers = this.behindOthers;
			this.giveUpUntilTurnTick = simulation.getGameTurnTick() + LET_PAST_TICKS;
		}
		else if ((this.searchCycles <= 9) && isPlainMove() && !hasWalkedSinceSearch()
				&& isShutInByUnitsOnTheirWay(simulation, movementType, collisionSize, true)) {
			if (this.waitForWalkersTicks < WAIT_FOR_WALKERS_TICKS) {
				this.waitForWalkersTicks++;
				standWhileBlocked();
				return this;
			}
			this.waitForWalkersTicks = 0;
		}
		else if ((this.longWay != null) && this.longWay.isHeldUp() && ((this.searchCycles < HELD_UP_SEARCHES)
				|| isShutInByUnitsOnTheirWay(simulation, movementType, collisionSize, false))) {
			// one that only waits for others to walk on may do so for longer than one that finds no way
			waitsItsTurn = isShutInByUnitsOnTheirWay(simulation, movementType, collisionSize, false);
		}
		else if (((distance > (this.pathStartDistance - 64)) && !triesOnInGroup(simulation)) || (this.searchCycles > 9)
				|| ((this.longWay != null) && this.longWay.endsForGood())
				|| simulation.getPathingGrid().isTerrainScripted(this.unit.getX(), this.unit.getY(), 4)) {
			if (this.unit.isGuarding() && isAttackOnStandingUnit(simulation)) {
				this.unit.rememberUnreachable(simulation, this.followUnit);
			}
			onMoveGiveUp(simulation);
			return this.unit.pollNextOrderBehavior(simulation);
		}
		if (this.followUnit != null) {
			this.target.x = this.followUnit.getX();
			this.target.y = this.followUnit.getY();
		}
		rememberSearch(simulation);
		simulation.findNaiveSlowPath(this.unit, this.followUnit, this.unit.getX(), this.unit.getY(), this.target,
				movementType, collisionSize, smoothsPath(simulation), this);
		this.pathfindingActive = true;
		if (!waitsItsTurn) {
			this.searchCycles++;
		}
		return this;
	}

	public boolean isPathfindingActive() {
		return this.pathfindingActive;
	}

	/** For the movement trace: what the path search and the walk along the path are doing. */
	public String traceSummary() {
		final StringBuilder summary = new StringBuilder();
		summary.append(this.pathfindingActive ? "search" : "walk");
		if (this.path != null) {
			summary.append(" nodes=").append(this.path.size());
			if (!this.path.isEmpty()) {
				final CPathPoint next = this.path.get(0);
				summary.append(" next=").append(next.x).append(',').append(next.y);
			}
			summary.append(this.pathReachesGoal ? " reaches" : " partial");
		}
		if (this.target != null) {
			summary.append(" goal=").append(this.target.x).append(',').append(this.target.y);
		}
		return summary.toString().replace(' ', '|');
	}

	@Override
	public boolean interruptable() {
		return true;
	}

	@Override
	public <T> T visit(final CBehaviorVisitor<T> visitor) {
		return visitor.accept(this);
	}

	@Override
	public CBehaviorCategory getBehaviorCategory() {
		return CBehaviorCategory.MOVEMENT;
	}
	
	public AbilityTarget getTarget() {
		if (this.rangedBehavior != null) {
			return this.rangedBehavior.getTarget();
		} else if (this.followUnit != null) {
			return this.followUnit;
		}
		return new AbilityPointTarget(this.target.x, this.target.y);
	}
}
