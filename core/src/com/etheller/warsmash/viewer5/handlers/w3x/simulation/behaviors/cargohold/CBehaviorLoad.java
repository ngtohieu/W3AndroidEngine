package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.cargohold;

import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetStillAliveAndTargetableVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CRangedBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * A transport taking a unit aboard. Measured on 1.29 (transport ship and footman): the transport and the unit get
 * paired orders, load on the transport and board on the unit, whichever of them was ordered; the transport heads
 * for the point it can reach nearest to the unit and stays put when it is already there (a ship by the shore does
 * not move for a footman walking up); the unit goes aboard once it is within the cargo hold range (edge to edge) of
 * the transport. Ordering either of them elsewhere ends the other's order too. A footman standing in the shallows
 * the ship can sail to does not move: the ship sails up to it, looking whether it is within range every half second.
 */
public class CBehaviorLoad implements CRangedBehavior {
	// The transport heads off again when the unit it waits for has walked this far.
	private static final float FOLLOW_AGAIN_DISTANCE = 128f;
	// A ship sailing to a unit standing in the shallows looks whether it is within range only this often.
	private static final int RANGE_CHECK_TICKS = 10;
	// The ship heads a little past the point where it stops, so that it does not slow down before it.
	private static final float APPROACH_OVERSHOOT = 32f;
	// How often the two look for a way to each other again when both stand still out of range.
	private static final int MOST_TRIES = 5;

	private final CUnit unit;
	private final CAbilityLoad ability;
	private final AbilityTargetStillAliveAndTargetableVisitor stillAliveVisitor;
	private CUnit target;
	private AbilityPointTarget meetingPoint;
	private float shoreX;
	private float shoreY;
	private double targetToShore;
	private boolean sailingToTarget;
	private int startTick;
	@SavedDefault("0")
	private int tries;

	public CBehaviorLoad(final CUnit unit, final CAbilityLoad ability) {
		this.unit = unit;
		this.ability = ability;
		this.stillAliveVisitor = new AbilityTargetStillAliveAndTargetableVisitor();
	}

	public CBehavior reset(final CSimulation game, final CWidget target) {
		this.target = (CUnit) target;
		this.meetingPoint = null;
		this.sailingToTarget = false;
		this.tries = 0;
		this.startTick = game.getGameTurnTick();
		if (isWithinCargoRange()) {
			return this;
		}
		if (!this.ability.isMovingTransport()) {
			// A transport that cannot move (Entangled Gold Mine) only takes in units already at it.
			return this.unit.pollNextOrderBehavior(game);
		}
		CBehaviorBoard.pair(game, this.target, this.unit, this.ability);
		return plan(game);
	}

	private CBehavior plan(final CSimulation game) {
		return plan(game, false);
	}

	private CBehavior plan(final CSimulation game, final boolean comesNearer) {
		final float castRange = this.unit.getCargoData().getCastRange();
		// Measured on 1.29: the footman heads for the ground near water the ship can sail to that is nearest the
		// ship, looking around itself only; from 8000 away the ship then sails round the map to it.
		final float[] shore = CargoReach.nearestShore(game, this.target, this.unit, castRange);
		this.shoreX = shore[0];
		this.shoreY = shore[1];
		this.targetToShore = StrictMath.hypot(this.target.getX() - shore[0], this.target.getY() - shore[1]);
		final boolean sailsToTarget = (shore[0] == this.target.getX()) && (shore[1] == this.target.getY());
		this.sailingToTarget = sailsToTarget;
		if (sailsToTarget) {
			// Measured on 1.29: a footman standing in the shallows does not move; the ship sails to it and takes it
			// aboard at the first look, every half second, that finds it within range.
			final float[] nearest = CargoReach.nearestReachable(game, this.unit, shore[0], shore[1]);
			this.meetingPoint = new AbilityPointTarget(nearest[0], nearest[1]);
			if (isAtMeetingPoint()) {
				return this;
			}
			return this.unit.getMoveBehavior().reset(this.meetingPoint, this, false);
		}
		if (!comesNearer && isInReachFrom(shore, castRange)) {
			// Measured on 1.29: a ship the footman can walk into range of stays where it is.
			this.meetingPoint = new AbilityPointTarget(this.unit.getX(), this.unit.getY());
			return this;
		}
		// Measured on 1.29: a ship far out heads for that ground and stops once it is within the cargo hold range of
		// the ship's centre, not as near the shore as the ship could go.
		final double toShore = StrictMath.hypot(this.unit.getX() - shore[0], this.unit.getY() - shore[1]);
		if (toShore <= 0) {
			this.meetingPoint = new AbilityPointTarget(this.unit.getX(), this.unit.getY());
			return this;
		}
		final float approach = castRange - APPROACH_OVERSHOOT;
		final float goalX = (float) (shore[0] + (((this.unit.getX() - shore[0]) * approach) / toShore));
		final float goalY = (float) (shore[1] + (((this.unit.getY() - shore[1]) * approach) / toShore));
		final float[] nearest = CargoReach.nearestReachable(game, this.unit, goalX, goalY);
		this.meetingPoint = new AbilityPointTarget(nearest[0], nearest[1]);
		if (isAtMeetingPoint()) {
			return this;
		}
		return this.unit.getMoveBehavior().reset(this.meetingPoint, this, false);
	}

	public AbilityPointTarget getMeetingPoint() {
		return this.meetingPoint;
	}

	private boolean isRangeCheckTick(final CSimulation game) {
		final int ticks = game.getGameTurnTick() - this.startTick;
		return (ticks > 0) && ((ticks % RANGE_CHECK_TICKS) == 0);
	}

	private boolean isAtMeetingPoint() {
		if (this.meetingPoint == null) {
			return true;
		}
		if (this.sailingToTarget) {
			return this.unit.distance(this.meetingPoint.x, this.meetingPoint.y) <= 0;
		}
		if (isAtShore()) {
			return true;
		}
		// Within its own collision size of the point.
		return this.unit.distance(this.meetingPoint.x, this.meetingPoint.y) <= 0;
	}

	private boolean isAtShore() {
		return StrictMath.hypot(this.unit.getX() - this.shoreX, this.unit.getY() - this.shoreY) <= this.unit
				.getCargoData().getCastRange();
	}

	/** Whether the target is within range of the ship once it stands on the shore. */
	private boolean isInReachFrom(final float[] shore, final float castRange) {
		return (this.unit.distance(shore[0], shore[1]) - this.target.getUnitType().getCollisionSize()) <= castRange;
	}

	private boolean isWithinCargoRange() {
		final CAbilityCargoHold cargoData = this.unit.getCargoData();
		if ((cargoData != null) && !this.ability.isMovingTransport()) {
			return CAbilityLoad.isAtStandingTransport(this.unit, this.target);
		}
		return (cargoData != null) && this.unit.canReach(this.target, cargoData.getCastRange());
	}

	private boolean targetMovedOn() {
		// Measured on 1.29: the meeting point stays while the unit walks to it, though nearer ground would be
		// found from where it walked to.
		return this.ability.isMovingTransport() && (StrictMath.hypot(this.target.getX() - this.shoreX,
				this.target.getY() - this.shoreY) > (this.targetToShore + FOLLOW_AGAIN_DISTANCE));
	}

	@Override
	public boolean isWithinRange(final CSimulation simulation) {
		return !checkTargetStillValid(simulation)
				|| (isWithinCargoRange() && (!this.sailingToTarget || isRangeCheckTick(simulation)))
				|| isAtMeetingPoint() || targetMovedOn();
	}

	@Override
	public CBehavior update(final CSimulation simulation) {
		if (!checkTargetStillValid(simulation)) {
			return this.unit.pollNextOrderBehavior(simulation);
		}
		if (isWithinCargoRange() && (!this.sailingToTarget || isRangeCheckTick(simulation) || isAtMeetingPoint())) {
			CAbilityLoad.loadUnit(simulation, this.unit, this.target, false);
			return this.unit.pollNextOrderBehavior(simulation);
		}
		if (targetMovedOn() || ((this.meetingPoint != null) && !isAtMeetingPoint())) {
			return plan(simulation);
		}
		if (isRangeCheckTick(simulation) && (this.unit.getMovementType() == MovementType.FLOAT)
				&& CBehaviorBoard.standsAtWalkEnd(this.target, this.unit)) {
			if (this.tries == MOST_TRIES) {
				final CBehavior next = this.unit.pollNextOrderBehavior(simulation);
				CBehaviorBoard.unpair(simulation, this.target, this.unit);
				return next;
			}
			this.tries++;
			final float[] shore = CargoReach.nearestShore(simulation, this.target, this.unit,
					this.unit.getCargoData().getCastRange());
			if ((shore[0] != this.shoreX) || (shore[1] != this.shoreY)) {
				return plan(simulation);
			}
			if (!isAtShore() && isInReachFrom(shore, this.unit.getCargoData().getCastRange())) {
				// It stopped a little short of the shore, among others as a rule, and is not in range from there.
				return plan(simulation, true);
			}
		}
		this.unit.getUnitAnimationListener().playAnimation(false, PrimaryTag.STAND, SequenceUtils.EMPTY, 1.0f, false);
		return this;
	}

	private boolean checkTargetStillValid(final CSimulation simulation) {
		if (this.target.isHidden() || this.target.isDead() || !CAbilityCargoHold.canCarry(this.unit)) {
			return false;
		}
		return this.target
				.visit(this.stillAliveVisitor.reset(simulation, this.unit, this.unit.getCargoData().getTargetsAllowed()));
	}

	@Override
	public AbilityTarget getTarget() {
		return this.target;
	}

	@Override
	public void begin(final CSimulation game) {
	}

	@Override
	public void end(final CSimulation game, final boolean interrupted) {
		onInterrupted(game, interrupted);
	}

	@Override
	public void endMove(final CSimulation game, final boolean interrupted) {
		onInterrupted(game, interrupted);
	}

	private void onInterrupted(final CSimulation game, final boolean interrupted) {
		if (!interrupted || (this.target == null)) {
			return;
		}
		final COrder order = this.unit.getCurrentOrder();
		if ((order != null) && (order.getOrderId() == OrderIds.load)) {
			return;
		}
		// Measured on 1.29: a transport ordered elsewhere (hold position) leaves the unit standing too.
		CBehaviorBoard.unpair(game, this.target, this.unit);
	}

	@Override
	public int getHighlightOrderId() {
		return OrderIds.load;
	}

	@Override
	public boolean interruptable() {
		return true;
	}

	@Override
	public CBehaviorCategory getBehaviorCategory() {
		return CBehaviorCategory.SPELL;
	}

	@Override
	public <T> T visit(final CBehaviorVisitor<T> visitor) {
		return visitor.accept(this);
	}
}
