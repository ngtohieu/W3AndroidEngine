package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CWayGatePoint;

/**
 * What the last long search of a unit found, and how far along it the unit is. The unit walks the pieces the local
 * searches find to a point some way ahead on it, one after the other.
 */
public final class LongWay {
	private static final int NEVER = Integer.MIN_VALUE / 2;

	private CPathPoint goal;
	private float goalX;
	private float goalY;
	private CUnit targetUnit;
	private MovementType movementType;
	private float collisionRadius;
	/** The points after the start. */
	private final SearchPath points = new SearchPath();
	private boolean reached;
	private int terrainVersion;
	/** The long way does not hold any more, whatever the goal. */
	private boolean stale = true;

	/** The point ahead: the point of the way it lies before, its place, and the gate it lies in. */
	private int next;
	private float aheadX;
	private float aheadY;
	private CWayGatePoint gate;
	/** The last piece leads to the point ahead, and the unit has walked it. */
	private boolean comesToAhead;
	private boolean walked;
	/** Another piece follows the one the unit walks. */
	private boolean goesOn;
	private boolean endsForGood;
	private boolean heldUp;

	private int longTick = NEVER;
	private boolean longWasCheap;
	private int localTick = NEVER;
	private boolean localWasCheap;

	/** What the way was searched for. */
	void setGoal(final CPathPoint searchedGoal, final CUnit target, final MovementType type, final float radius,
			final int version) {
		this.goal = searchedGoal;
		this.goalX = searchedGoal.x;
		this.goalY = searchedGoal.y;
		this.targetUnit = target;
		this.movementType = type;
		this.collisionRadius = radius;
		this.terrainVersion = version;
		this.stale = false;
	}

	SearchPath getPoints() {
		return this.points;
	}

	/** The points are those of a new way from the given place. */
	void begin(final boolean reachesGoal, final float startX, final float startY) {
		this.reached = reachesGoal;
		this.next = 0;
		this.aheadX = startX;
		this.aheadY = startY;
		this.gate = null;
		this.comesToAhead = true;
		this.walked = true;
	}

	/** Whether the way was searched for this goal, and the goal has not left the square it was in then. */
	boolean leadsTo(final PathingGrid grid, final CPathPoint to, final CUnit target, final MovementType type,
			final float radius) {
		return !this.stale && (this.goal == to) && (this.targetUnit == target) && (this.movementType == type)
				&& (this.collisionRadius == radius) && !SearchGap.isInOtherSquare(grid.getCellX(this.goalX),
						grid.getCellY(this.goalY), grid.getCellX(to.x), grid.getCellY(to.y));
	}

	/** The way ends at its goal, also when that has moved a little. */
	private void followGoal() {
		if ((this.goal.x == this.goalX) && (this.goal.y == this.goalY)) {
			return;
		}
		this.goalX = this.goal.x;
		this.goalY = this.goal.y;
		if (this.reached) {
			this.points.setLast(this.goalX, this.goalY);
			if ((this.next == this.points.size()) && (this.gate == null)) {
				this.aheadX = this.goalX;
				this.aheadY = this.goalY;
			}
		}
	}

	/** Moves the point ahead on when the unit has come to it. */
	void aim(final PathingGrid grid, final UnitField field) {
		followGoal();
		if (this.walked && this.comesToAhead && hasMore()) {
			goAhead(grid, field);
		}
		this.walked = false;
	}

	/**
	 * Moves the point ahead on along the way, to the next bend when the unit has no room where it ends up, and no
	 * further than into a way gate.
	 */
	void goAhead(final PathingGrid grid, final UnitField field) {
		if (this.gate != null) {
			this.aheadX = this.gate.toX;
			this.aheadY = this.gate.toY;
			this.gate = null;
		}
		float left = PathSearchConstants.WALK_AHEAD;
		while (this.next < this.points.size()) {
			final float pointX = this.points.getX(this.next);
			final float pointY = this.points.getY(this.next);
			final float dx = pointX - this.aheadX;
			final float dy = pointY - this.aheadY;
			final float length = (float) Math.sqrt((dx * dx) + (dy * dy));
			if (length > left) {
				final float x = this.aheadX + (dx * (left / length));
				final float y = this.aheadY + (dy * (left / length));
				if (field.isTerrainFree(grid.getCellX(x), grid.getCellY(y))) {
					this.aheadX = x;
					this.aheadY = y;
					return;
				}
				left = 0;
			}
			this.aheadX = pointX;
			this.aheadY = pointY;
			this.gate = this.points.getGate(this.next);
			this.next++;
			if (this.gate != null) {
				return;
			}
			left -= length;
			if (left <= 0) {
				return;
			}
		}
	}

	/** Whether the way goes on behind the point ahead. */
	boolean hasMore() {
		return (this.gate != null) || (this.next < this.points.size());
	}

	float getAheadX() {
		return this.aheadX;
	}

	float getAheadY() {
		return this.aheadY;
	}

	/** The gate the point ahead lies in, or null. */
	CWayGatePoint getGate() {
		return this.gate;
	}

	/** Whether the way leads to the goal, not to the nearest place found. */
	boolean isReached() {
		return this.reached;
	}

	int getTerrainVersion() {
		return this.terrainVersion;
	}

	void setPiece(final boolean toAhead, final boolean more, final boolean lastOfAll, final boolean comesNoFurther) {
		this.comesToAhead = toAhead;
		this.goesOn = more;
		this.endsForGood = lastOfAll;
		this.heldUp = comesNoFurther;
	}

	void longSearched(final int tick, final int nodes) {
		this.longTick = tick;
		this.longWasCheap = SearchGap.wasCheapLong(nodes);
	}

	void localSearched(final int tick, final int playerLocalNodesUsed) {
		this.localTick = tick;
		this.localWasCheap = SearchGap.isLocalCheap(playerLocalNodesUsed);
	}

	public boolean isLongGapOver(final int tick) {
		return SearchGap.isOver(tick - this.longTick, this.longWasCheap);
	}

	boolean isLocalGapOver(final int tick) {
		return SearchGap.isOver(tick - this.localTick, this.localWasCheap);
	}

	public CPathPoint getGoal() {
		return this.goal;
	}

	public boolean goesOn() {
		return this.goesOn;
	}

	/** Whether the unit walks to the place nearest to a goal it cannot reach: there is no further search for that. */
	public boolean endsForGood() {
		return this.endsForGood;
	}

	/** Whether other units leave no way on to a unit that still has some of its long way before it. */
	public boolean isHeldUp() {
		return this.heldUp;
	}

	/** The unit has walked its piece of the way. */
	public void pieceWalked() {
		this.walked = true;
	}

	/** The unit walks on along something else than a piece of this way. */
	public void leave() {
		this.goesOn = false;
		this.endsForGood = false;
		this.heldUp = false;
	}

	/** The unit stands somewhere else than the way has brought it: the next search is a long one. */
	public void forget() {
		this.stale = true;
	}
}
