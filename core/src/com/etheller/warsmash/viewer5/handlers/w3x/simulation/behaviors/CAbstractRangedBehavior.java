package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CExactExpiry;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

public abstract class CAbstractRangedBehavior implements CRangedBehavior {
	/**
	 * Measured on 1.29: a unit turns towards what it acts on, starts an attack swing or a cast only on ticks every 0.03
	 * s of game time.
	 */
	private static final double UNIT_TICK = 0.03;
	/** Measured on 1.29: a cast starts once the caster's heading is within 0.2 rad of its target. */
	private static final float CAST_HALF_ANGLE = (float) StrictMath.toDegrees(0.2);
	private static final double TIME_EPSILON = 1e-6;
	/**
	 * Measured on 1.29: a caster that walks after a unit judges its cast range against the place it last read of the unit,
	 * about every 0.5 s. A Heal that reaches 290 on a standing unit begins at 359 on one walking away at 150 and at 387 to
	 * 408 at 220 to 250; a Storm Bolt at 764 on one walking away and at 556 on one coming nearer.
	 */
	private static final int TARGET_READ_TICKS = CTimer.wholeSteps(0.5f);

	protected final CUnit unit;

	public CAbstractRangedBehavior(final CUnit unit) {
		this.unit = unit;
	}

	protected AbilityTarget target;
	private boolean wasWithinPropWindow = false;
	private boolean wasInRange = false;
	private boolean disableMove = false;
	private boolean disableCollision = false;
	private CBehaviorMove moveBehavior;
	private boolean turningToCast = false;
	/** Null in games saved before casts started on the 1.29 turn ticks; those start on the step the turn ends. */
	private CExactExpiry castTurnDone;
	private float castTurnStartFacing;
	/** Turn ticks of the current cast turn; 0 in games saved before the heading kept its last tick's turn. */
	private int castTurnTicks;
	/** When the place of the unit walked after is read next; 0 while the caster has not walked after it. */
	@SavedDefault("0")
	private int nextTargetReadTick;
	@SavedDefault("0")
	private float targetReadX;
	@SavedDefault("0")
	private float targetReadY;

	protected final CBehavior innerReset(CSimulation game, final AbilityTarget target) {
		return innerReset(game, target, false);
	}

	protected final CBehavior innerReset(CSimulation game, final AbilityTarget target, final boolean disableCollision) {
		this.target = target;
		this.wasWithinPropWindow = false;
		this.wasInRange = false;
		this.nextTargetReadTick = 0;
		cancelCastTurn(game);
		this.disableCollision = disableCollision;
		CBehaviorMove moveBehavior;
		if (!this.unit.isMovementDisabled()) {
			moveBehavior = this.unit.getMoveBehavior().reset(this.target, this, disableCollision);
		}
		else {
			moveBehavior = null;
		}
		this.moveBehavior = moveBehavior;
		if (!isWithinRange(game)) {
			if ((this.moveBehavior == null) || this.disableMove) {
				return this.unit.pollNextOrderBehavior(game);
			}
			this.wasInRange = false;
			resetBeforeMoving(game);
			beginFollowing(game);
			return this.moveBehavior;
		}
		return this;
	}

	/** For a unit gone from the game: only the place of the unit, item or tree it last acted on is kept. */
	public final void forgetTarget() {
		if (this.target instanceof CWidget) {
			this.target = new AbilityPointTarget(this.target.getX(), this.target.getY());
		}
	}

	/**
	 * The behavior that walks this one to its target, or null when the unit cannot walk any more (its move ability was
	 * taken away): the order then ends where the unit stands. A move ability put back in the meantime came with a new
	 * behavior that knows nothing of this order, so it is given the order's target first.
	 */
	private CBehaviorMove walkBehavior() {
		final CBehaviorMove current = this.unit.getMoveBehavior();
		if (current == null) {
			return null;
		}
		if (current != this.moveBehavior) {
			this.moveBehavior = current.reset(this.target, this, this.disableCollision);
		}
		return this.moveBehavior;
	}

	/** Ends the walk that brought the unit into range when all was done in that one step, so that this ends as usual. */
	protected final void endWalk(final CSimulation game) {
		final CBehaviorMove walk = this.unit.getMoveBehavior();
		if ((walk != null) && (this.unit.getCurrentBehavior() == walk) && (walk.getRangedBehavior() == this)) {
			this.unit.beginBehavior(game, this);
		}
	}

	protected abstract CBehavior update(CSimulation simulation, boolean withinFacingWindow);

	protected abstract CBehavior updateOnInvalidTarget(CSimulation simulation);

	protected abstract boolean checkTargetStillValid(CSimulation simulation);

	protected abstract void resetBeforeMoving(CSimulation simulation);

	/** True while the unit still stands before walking to a target out of its range. */
	protected boolean holdsBeforeMoving(final CSimulation simulation) {
		return false;
	}

	/** True while the unit stands before walking to a target out of its range that the walk would still go to. */
	protected boolean holdsForLostTarget(final CSimulation simulation) {
		return false;
	}

	@Override
	public final CBehavior update(final CSimulation simulation) {
		if (!checkTargetStillValid(simulation) && !holdsForLostTarget(simulation)) {
			return updateOnInvalidTarget(simulation);
		}
		if (!isWithinRange(simulation)) {
			if ((this.moveBehavior == null) || this.disableMove) {
				return this.unit.pollNextOrderBehavior(simulation);
			}
			if (holdsBeforeMoving(simulation)) {
				return this;
			}
			final CBehaviorMove walk = walkBehavior();
			if (walk == null) {
				return this.unit.pollNextOrderBehavior(simulation);
			}
			this.wasInRange = false;
			cancelCastTurn(simulation);
			resetBeforeMoving(simulation);
			beginFollowing(simulation);
			return walk;
		}
		this.wasInRange = true;
		if (isFacingLocked()) {
			this.wasWithinPropWindow = true;
		}
		else if (usesCastTurn() && (this.unit.getUnitType().getTurnRate() > 0) && !this.unit.isBuilding()) {
			this.wasWithinPropWindow = updateCastTurn(simulation);
		}
		else if (!this.unit.isMovementDisabled() && !isAtTarget()) {
			final float prevX = this.unit.getX();
			final float prevY = this.unit.getY();
			final float deltaX = this.target.getX() - prevX;
			final float deltaY = this.target.getY() - prevY;
			final double goalAngleRad = StrictMath.atan2(deltaY, deltaX);
			float goalAngle = (float) StrictMath.toDegrees(goalAngleRad);
			if (goalAngle < 0) {
				goalAngle += 360;
			}
			float facing = this.unit.getFacing();
			float delta = goalAngle - facing;
			final float propulsionWindow = simulation.getGameplayConstants().getAttackHalfAngle();
			final float turnStep = CBehaviorMove.getTurnStep(this.unit);

			if (delta < -180) {
				delta = 360 + delta;
			}
			if (delta > 180) {
				delta = -360 + delta;
			}
			final float absDelta = Math.abs(delta);

			if ((absDelta <= 1.0) && (absDelta != 0)) {
				this.unit.setFacing(goalAngle);
			}
			else {
				float angleToAdd = Math.signum(delta) * turnStep;
				if (absDelta < Math.abs(angleToAdd)) {
					angleToAdd = delta;
				}
				facing += angleToAdd;
				this.unit.setFacing(facing);
			}
			if (absDelta < propulsionWindow) {
				this.wasWithinPropWindow = true;
			}
			else {
				// If this happens, the unit is facing the wrong way, and has to turn before
				// moving.
				this.wasWithinPropWindow = false;
			}
		}
		else {
			this.wasWithinPropWindow = true;
		}

		return update(simulation, this.wasWithinPropWindow);
	}

	/**
	 * A cast that begins in the step its walk ends takes the walk's place first: all of it may happen inside this step, and
	 * only the behavior a unit is in is told how it ended.
	 */
	protected final void endWalkToTarget(final CSimulation simulation) {
		this.nextTargetReadTick = 0;
		final CBehavior current = this.unit.getCurrentBehavior();
		if ((current instanceof CBehaviorMove) && (((CBehaviorMove) current).getRangedBehavior() == this)) {
			this.unit.beginBehavior(simulation, this);
		}
	}

	/**
	 * Not measured is where in the 0.5 s a reading falls: they are counted from the moment the order begins to move the
	 * caster, which reads the first place.
	 */
	private void beginFollowing(final CSimulation simulation) {
		if ((this.nextTargetReadTick == 0) && usesCastTurn() && (this.target instanceof CUnit)) {
			this.nextTargetReadTick = simulation.getGameTurnTick() + TARGET_READ_TICKS;
			this.targetReadX = this.target.getX();
			this.targetReadY = this.target.getY();
		}
	}

	/** Whether the caster has walked after its target for this cast, which has not begun yet. */
	protected final boolean isFollowingTarget() {
		return this.nextTargetReadTick != 0;
	}

	/** Whether a cast reaches its target, for a caster that follows a unit where it last read the unit to be. */
	protected final boolean reachesTarget(final CSimulation simulation, final float range) {
		if (isFollowingTarget()) {
			final int late = simulation.getGameTurnTick() - this.nextTargetReadTick;
			if (late >= 0) {
				this.nextTargetReadTick += ((late / TARGET_READ_TICKS) + 1) * TARGET_READ_TICKS;
				this.targetReadX = this.target.getX();
				this.targetReadY = this.target.getY();
			}
			if ((this.targetReadX != this.target.getX()) || (this.targetReadY != this.target.getY())) {
				return this.unit.canCastReachAt((CUnit) this.target, this.targetReadX, this.targetReadY, range);
			}
		}
		return this.unit.canCastReach(this.target, range);
	}

	/** The cast under way is dropped, and begins anew after a walk to the target. */
	protected final CBehavior walkAgain(final CSimulation simulation) {
		final CBehavior walk = update(simulation);
		if (walk != this) {
			this.unit.beginBehavior(simulation, walk, true);
		}
		return this.unit.getCurrentBehavior();
	}

	/**
	 * Measured on 1.29: a caster within 0.2 rad of its target casts at once without turning. Otherwise its heading
	 * turns by its turn rate on each unit tick after the order and the cast starts on the first tick that finds the
	 * heading within 0.2 rad. While it casts it no longer turns after the target.
	 */
	private boolean updateCastTurn(final CSimulation simulation) {
		if (isAtTarget()) {
			// Measured on 1.29: a caster that targets itself keeps its facing.
			return true;
		}
		final float goalAngle = goalAngle();
		final float delta = angleDelta(goalAngle, this.unit.getFacing());
		final float absDelta = Math.abs(delta);
		if (!this.turningToCast) {
			if (absDelta <= CAST_HALF_ANGLE) {
				return true;
			}
			this.turningToCast = true;
			final double now = CTimer.currentTime(simulation);
			final double turnTicks = Math.ceil(((absDelta - CAST_HALF_ANGLE) / getTurnRateDegrees()) - TIME_EPSILON);
			this.castTurnStartFacing = this.unit.getFacing();
			this.castTurnTicks = (int) turnTicks;
			if (this.castTurnDone == null) {
				this.castTurnDone = new CExactExpiry();
			}
			this.castTurnDone.startRemaining(simulation, (nextUnitTick(simulation, now) + (turnTicks * UNIT_TICK)) - now);
		}
		turnTowards(goalAngle, delta, CBehaviorMove.getTurnStep(this.unit));
		if ((this.castTurnDone != null) && !(this.castTurnDone.isDue(simulation)
				&& this.castTurnDone.check(simulation, this::castTurnDoneInStep))) {
			return false;
		}
		this.turningToCast = false;
		this.unit.setFacing(castTurnEndFacing(goalAngle));
		return true;
	}

	private void castTurnDoneInStep(final CSimulation simulation) {
		if (!this.turningToCast || (this.unit.getCurrentBehavior() != this) || this.unit.isDead()
				|| this.unit.isRemovedFromGame()
				|| this.unit.isPaused() || !checkTargetStillValid(simulation) || !isWithinRange(simulation)) {
			return;
		}
		this.turningToCast = false;
		this.unit.setFacing(castTurnEndFacing(goalAngle()));
		this.wasWithinPropWindow = true;
		final CBehavior next = update(simulation, true);
		if (next != this) {
			this.unit.beginBehavior(simulation, next);
		}
	}

	/**
	 * Measured on 1.29: the heading turns by the turn rate on each turn tick and stops where the last tick leaves it,
	 * up to 0.2 rad short of the target (a caster 40 degrees away ends up 6 degrees off it, one 180 degrees away 8).
	 */
	private float castTurnEndFacing(final float goalAngle) {
		if (this.castTurnTicks <= 0) {
			return goalAngle;
		}
		final float delta = angleDelta(goalAngle, this.castTurnStartFacing);
		final float maxTurn = this.castTurnTicks * getTurnRateDegrees();
		if (Math.abs(delta) <= maxTurn) {
			return goalAngle;
		}
		float facing = this.castTurnStartFacing + (Math.signum(delta) * maxTurn);
		if (facing < 0) {
			facing += 360;
		}
		else if (facing >= 360) {
			facing -= 360;
		}
		return facing;
	}

	private void cancelCastTurn(final CSimulation simulation) {
		this.turningToCast = false;
		if (this.castTurnDone != null) {
			this.castTurnDone.cancel(simulation);
		}
	}

	private float getTurnRateDegrees() {
		return (float) StrictMath.toDegrees(this.unit.getTurnRate());
	}

	private float goalAngle() {
		final double goalAngleRad = StrictMath.atan2(this.target.getY() - this.unit.getY(),
				this.target.getX() - this.unit.getX());
		float goalAngle = (float) StrictMath.toDegrees(goalAngleRad);
		if (goalAngle < 0) {
			goalAngle += 360;
		}
		return goalAngle;
	}

	private static float angleDelta(final float goalAngle, final float facing) {
		float delta = goalAngle - facing;
		if (delta < -180) {
			delta = 360 + delta;
		}
		if (delta > 180) {
			delta = -360 + delta;
		}
		return delta;
	}

	private void turnTowards(final float goalAngle, final float delta, final float turnStep) {
		final float absDelta = Math.abs(delta);
		if (absDelta <= turnStep) {
			this.unit.setFacing(goalAngle);
		}
		else {
			this.unit.setFacing(this.unit.getFacing() + (Math.signum(delta) * turnStep));
		}
	}

	/**
	 * The first unit tick after the given game time. The ticks count from the start of the map script, which is game
	 * time 0.
	 */
	protected static double nextUnitTick(final CSimulation simulation, final double time) {
		return simulation.getUnitClock().nextTickAfter(time);
	}

	/** True for casts, which turn and start as {@link #updateCastTurn} measures. */
	protected boolean usesCastTurn() {
		return false;
	}

	/** True while the unit keeps its heading instead of turning after its target. */
	protected boolean isFacingLocked() {
		return false;
	}

	private boolean isAtTarget() {
		return (this.target.getX() == this.unit.getX()) && (this.target.getY() == this.unit.getY());
	}

	/**
	 * Measured on 1.29: a caster turns towards its target before the cast starts (a Paladin facing away from it
	 * starts Holy Light about 0.16 s later, a creep turned 90 degrees away from an ally Bloodlust 0.1 s later).
	 */
	protected boolean isTurningToCast(final boolean withinFacingWindow) {
		if (usesCastTurn()) {
			return !withinFacingWindow;
		}
		return !withinFacingWindow && (this.unit.getUnitType().getTurnRate() > 0) && !this.unit.isBuilding();
	}

	protected boolean isWasInRange() {
		return this.wasInRange;
	}

	protected boolean isDisableMove() {
		return this.disableMove;
	}

	public void setDisableMove(final boolean disableMove) {
		this.disableMove = disableMove;
	}

	@Override
	public AbilityTarget getTarget() {
		return this.target;
	}

	@Override
	public <T> T visit(final CBehaviorVisitor<T> visitor) {
		return visitor.accept(this);
	}

}
