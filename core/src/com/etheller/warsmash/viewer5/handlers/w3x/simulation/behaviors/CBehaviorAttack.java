package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetStillAliveAndTargetableVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitAttackModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitAttackSettings;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CExactExpiry;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.IgnoringAbilityTargetCheckReceiver;

public class CBehaviorAttack extends CAbstractRangedBehavior {
	private static final double TIME_EPSILON = 1e-9;

	private int highlightOrderId;
	private final AbilityTargetStillAliveAndTargetableVisitor abilityTargetStillAliveVisitor;

	public CBehaviorAttack(final CUnit unit) {
		super(unit);
		this.abilityTargetStillAliveVisitor = new AbilityTargetStillAliveAndTargetableVisitor();
	}

	private CUnitAttack unitAttack;
	private int damagePointLaunchTime;
	private final CExactExpiry damagePoint = new CExactExpiry();
	private int backSwingTime;
	/** Null in games saved before the backswing ended at its exact time; those end on backSwingTime's step. */
	private CExactExpiry backswing;
	private int thisOrderCooldownEndTime;
	private int cooldownEndTimeBeforeSwing;
	/** Game time the cooldown of the last swing ends; 0 in games saved before swings started at exact times. */
	private double cooldownReadyTime;
	private double cooldownReadyTimeBeforeSwing;
	/** The cooldown length the ready time of the last swing was made with. */
	private float swingCooldownTime;
	/** The attack speed the running times of the last swing were made with; 0 in games saved before it was kept. */
	private float swingSpeed;
	/** Game time an attack order's first swing may start (1.29: after a random wait); 0 for none. */
	private double firstSwingTime;
	/** The first swing still waits its random time, counted once the unit stands in range and faces its target. */
	private boolean firstSwingWaitPending;
	/** The random wait of the first swing, drawn when the order or the target was taken. */
	private double firstSwingWait;
	private double firstSwingOrderTime;
	/** Whether the unit has stood in range and facing its target since the order, so its wait runs from the order. */
	private boolean firstSwingReadyAtOrder;
	private float firstSwingOrderX;
	private double firstSwingOrigin = -1;
	private float firstSwingOrderY;
	/** Game time until which the unit stands before walking to its target; 0 for none. */
	private double holdUntil;
	/** The unit waited before walking, so its first swing starts on the first unit tick once it stands ready. */
	private boolean firstSwingOnArrival;
	/** Null until a swing waits for a time inside a step. */
	private CExactExpiry swingReady;
	private double swingReadyTime;
	private boolean lastWithinFacingWindow;
	private CBehaviorAttackListener attackListener;
	private CUnitAttackModifier forcedModifier;
	private CUnitAttackSettings settings;
	private boolean throughFog;
	private boolean autoAcquired;

	private float orderX;
	private float orderY;
	private boolean besideAtOrder;
	/** Where the target stood when the unit last had it in range and sight; nowhere yet while targetSeen is false. */
	private boolean targetSeen;
	private float targetSeenX;
	private float targetSeenY;
	/** Set while the unit walks to the last sighting of a target that went out of sight during the attack. */
	private AbilityPointTarget lastSighting;

	public CUnitAttack getUnitAttack() {
		return this.unitAttack;
	}

	public CBehavior reset(final CSimulation game, final int highlightOrderId, final CUnitAttack unitAttack,
			final AbilityTarget target, final boolean disableMove, final CBehaviorAttackListener attackListener) {
		this.highlightOrderId = highlightOrderId;
		this.attackListener = attackListener;
		this.throughFog = false;
		this.autoAcquired = false;
		this.targetSeen = false;
		this.lastSighting = null;

		dropSwing(game);
		if (unitAttack != this.unitAttack) {
			// the cooldown running from the other weapon stands; only a later change of the attack speed alters it
			followAttackSpeed(game);
			if (this.swingCooldownTime > 0) {
				this.swingCooldownTime = unitAttack.getCooldownTime();
				this.swingSpeed = unitAttack.getTotalAttackSpeedPercent();
			}
		}
		this.unitAttack = unitAttack;
		this.damagePointLaunchTime = 0;
		this.damagePoint.cancel(game);
		cancelBackswing(game);
		this.thisOrderCooldownEndTime = 0;
		this.firstSwingTime = 0;
		this.firstSwingWaitPending = false;
		this.firstSwingWait = 0;
		this.holdUntil = 0;
		this.firstSwingOnArrival = false;
		cancelSwingReady(game);
		setDisableMove(disableMove);
		this.orderX = this.unit.getX();
		this.orderY = this.unit.getY();
		this.besideAtOrder = true;
		return super.innerReset(game, target);
	}

	/**
	 * Measured on 1.29: an attack order on the target of the swing under way, given before the damage point, leaves
	 * the swing alone (its hit lands on time and its cooldown stands) when the swing came from an order; a swing the
	 * unit started on a target it took itself is dropped and begun again, costing no cooldown.
	 */
	public boolean continuesSwing(final CUnitAttack attack, final AbilityTarget target) {
		return (this.damagePointLaunchTime != 0) && (this.unit.getCurrentBehavior() == this) && (this.unitAttack == attack)
				&& (this.target == target)
				&& ((this.highlightOrderId == OrderIds.attack) || (this.highlightOrderId == OrderIds.attackonce))
				&& (this.forcedModifier == null)
				&& !this.autoAcquired
				&& !this.unit.isDead();
	}

	/** Whether the unit is in its attack, between two swings too, and not still on its way or waiting for the first swing. */
	public boolean isAttackBegun() {
		return (this.unit.getCurrentBehavior() == this) && (this.thisOrderCooldownEndTime != 0);
	}

	/** The swing goes on as the unit's own order now: nothing is left of what it was started for. */
	public void continueSwing() {
		this.attackListener = CBehaviorAttackListener.DO_NOTHING;
		setDisableMove(false);
		this.throughFog = false;
	}

	/**
	 * Measured on 1.29: the first swing of an attack order (also smart, attack-move and auto-acquired targets) starts
	 * on the first unit tick after a random wait of up to 0.25 s, even when the target is already in range and in
	 * front; later swings follow the cooldown. The wait runs from the order when the unit stands ready at once, else
	 * from the moment it has walked into range and turned to its target. The wait is drawn here, once per order or
	 * taken target, uniform on [0, ReactionDelay); later swings draw nothing.
	 */
	public void delayFirstSwing(final CSimulation game) {
		this.firstSwingTime = 0;
		this.firstSwingWaitPending = true;
		this.firstSwingWait = game.getCombatRandom().nextFloat() * game.getGameplayConstants().getReactionDelay();
		this.firstSwingOrderTime = this.firstSwingOrigin >= 0 ? this.firstSwingOrigin : CTimer.currentTime(game);
		this.firstSwingReadyAtOrder = true;
		this.firstSwingOrderX = this.unit.getX();
		this.firstSwingOrderY = this.unit.getY();
	}

	/**
	 * {@link #delayFirstSwing(CSimulation)} for an order that has just been reset to {@code next}. Measured on 1.29:
	 * a unit that has to walk to its target first stands for its random wait at the order and walks only then (0.06 to
	 * 0.26 s from an attack order or an acquired target to the first step, a move order 0.05 s), and swings without a
	 * second wait on the first unit tick it stands ready. Returns the behavior to begin.
	 */
	public CBehavior delayFirstSwing(final CSimulation game, final CBehavior next) {
		delayFirstSwing(game);
		if ((next == null) || (next == this) || (next != this.unit.getMoveBehavior())) {
			return next;
		}
		this.firstSwingWaitPending = false;
		this.firstSwingOnArrival = true;
		this.firstSwingTime = this.firstSwingOrderTime + this.firstSwingWait;
		// the step whose update finds the hold over begins the walk, which moves the unit on the next step
		this.holdUntil = Math.max(this.firstSwingTime - WarsmashConstants.SIMULATION_STEP_TIME, TIME_EPSILON);
		return this;
	}

	@Override
	protected boolean holdsBeforeMoving(final CSimulation simulation) {
		if (this.holdUntil == 0) {
			return false;
		}
		if (this.holdUntil > (CTimer.currentTime(simulation) + TIME_EPSILON)) {
			return true;
		}
		this.holdUntil = 0;
		return false;
	}

	/**
	 * The walk the unit stands before goes on to an ordered target that the fog hides, as the walk itself does (see
	 * CBehaviorMove); only a target the unit picked itself is dropped at once.
	 */
	@Override
	protected boolean holdsForLostTarget(final CSimulation simulation) {
		return (this.holdUntil != 0) && (this.unit.getCurrentOrder() instanceof COrderTargetWidget)
				&& !isWithinRange(simulation);
	}

	/**
	 * Makes the next first swing count its wait from an earlier order time (an attack-move whose first look for
	 * targets came a step after the order); negative for none.
	 */
	public void setFirstSwingOrigin(final double orderTime) {
		this.firstSwingOrigin = orderTime;
	}

	private void startFirstSwingWait(final CSimulation game) {
		this.firstSwingWaitPending = false;
		final boolean readyAtOrder = this.firstSwingReadyAtOrder
				&& (this.unit.distance(this.firstSwingOrderX, this.firstSwingOrderY) < 1);
		final double now = CTimer.currentTime(game);
		final double from = readyAtOrder ? this.firstSwingOrderTime : now;
		// a wait that ran out before this update still starts the swing on a unit tick
		this.firstSwingTime = Math.max(nextUnitTick(game, from + this.firstSwingWait), nextUnitTick(game, now));
	}

	public CBehavior reset(final CSimulation game, final int highlightOrderId, final CUnitAttack unitAttack,
			final AbilityTarget target, final boolean disableMove, final CBehaviorAttackListener attackListener, CUnitAttackModifier forcedModifier) {
		this.forcedModifier = forcedModifier;
		return this.reset(game, highlightOrderId, unitAttack, target, disableMove, attackListener);
	}

	@Override
	public int getHighlightOrderId() {
		return this.highlightOrderId;
	}

	@Override
	public boolean isWithinRange(final CSimulation simulation) {
		if (this.lastSighting != null) {
			return isFoundAgain(simulation);
		}
		float range = this.unitAttack.getRange();
		// Measured on 1.29: the motion buffer only keeps a target already reached; a new one is approached during cooldown.
		if (isWasInRange() && (simulation.getGameTurnTick() < this.unit.getCooldownEndTime())) {
			range += this.unitAttack.getRangeMotionBuffer();
		}
		// Measured on 1.29: a building is attacked from range plus both collision sizes off its centre in every
		// direction; a unit that already stands with its footprint touching its pathing when ordered (at a corner
		// too) attacks from there, while one walking up stops only in range.
		final CUnit targetUnit = this.target.visit(AbilityTargetVisitor.UNIT);
		final double distance = this.unit.distance(this.target);
		final boolean reached;
		if ((targetUnit != null) && targetUnit.isBuilding()) {
			reached = (distance <= range)
					|| (this.besideAtOrder && isAtOrderPoint() && this.unit.isBesideBuilding(targetUnit));
		}
		else if ((this.target instanceof CDestructable) && this.unitAttack.getWeaponType().isRanged()) {
			reached = reachesDestructable((CDestructable) this.target, range);
		}
		else {
			reached = this.unit.canReach(this.target, range);
		}
		return reached && (distance >= this.unit.getMinimumAttackRange()) && !isStillLookingForTarget(simulation);
	}

	/**
	 * Measured on 1.29: a ranged weapon reaches a destructable from its range and a cell off the centre, whatever the
	 * size of the attacker, not from the edge of its pathing, which for a gate lies far further out.
	 */
	private boolean reachesDestructable(final CDestructable destructable, final float range) {
		final double reach = range + 32f;
		return (this.unit.distanceSquaredNoCollision(destructable.getX(), destructable.getY()) <= (reach * reach))
				|| this.unit.isFootprintBeside(destructable);
	}

	/**
	 * An enemy in range that the owner has not seen since the order does not end the order: in 1.29 the unit keeps it and
	 * walks on, here until it sees the enemy.
	 */
	private boolean isStillLookingForTarget(final CSimulation simulation) {
		if (this.targetSeen || this.throughFog || isDisableMove() || this.unit.isMovementDisabled()
				|| !(this.target instanceof CUnit) || !isOrderedOntoTarget(simulation)) {
			return false;
		}
		final CUnit targetUnit = (CUnit) this.target;
		final CBehaviorMove walk = this.unit.getMoveBehavior();
		return (walk != null) && !walk.hasSightedFollowedUnit() && !targetUnit.isDead() && !targetUnit.isHidden()
				&& !targetUnit.isRemovedFromGame() && (targetUnit.getInvisLevels() == 0)
				&& !targetUnit.isVisible(simulation, this.unit.getPlayerIndex());
	}

	private boolean isAtOrderPoint() {
		return StrictMath.hypot(this.unit.getX() - this.orderX, this.unit.getY() - this.orderY) < 1;
	}

	/**
	 * The target was taken by the unit's own acquisition, so a better ranked enemy that shows up can replace it. The
	 * chase goes on when the fog hides the target; only the guard limits end it.
	 */
	public void markAutoAcquired() {
		this.autoAcquired = true;
		this.throughFog = true;
	}

	boolean isThroughFog() {
		return this.throughFog;
	}

	/** A chase that keeps its target while the fog hides it (attacking back an unseen attacker). */
	public void setThroughFog(final boolean throughFog) {
		this.throughFog = throughFog;
	}

	@Override
	protected boolean checkTargetStillValid(final CSimulation simulation) {
		if (this.unit.isDisableAttacks()) {
			return false;
		}
		final CUnit targetUnit = this.throughFog ? this.target.visit(AbilityTargetVisitor.UNIT) : null;
		if (targetUnit != null) {
			// a unit never takes an ally by itself, so a target that becomes one is lost; an order may name an ally
			return !targetUnit.isDead() && !targetUnit.isHidden()
					&& !simulation.getPlayer(this.unit.getPlayerIndex()).hasAlliance(targetUnit.getPlayerIndex(),
							CAllianceType.PASSIVE)
					&& targetUnit.canBeTargetedBy(simulation, this.unit,
					true, this.unitAttack.getTargetsAllowed(),
					IgnoringAbilityTargetCheckReceiver.<CWidget>getInstance(), true);
		}
		return this.target.visit(
				this.abilityTargetStillAliveVisitor.reset(simulation, this.unit, this.unitAttack.getTargetsAllowed()));
	}

	@Override
	protected void resetBeforeMoving(final CSimulation simulation) {
		this.damagePointLaunchTime = 0;
		this.damagePoint.cancel(simulation);
		this.thisOrderCooldownEndTime = 0;
	}

	@Override
	protected CBehavior updateOnInvalidTarget(final CSimulation simulation) {
		if (this.damagePointLaunchTime != 0) {
			dropSwing(simulation);
			return afterLostTarget(simulation);
		}
		if ((this.backSwingTime != 0) && !backswingOver(simulation)) {
			return this;
		}
		this.backSwingTime = 0;
		return afterLostTarget(simulation);
	}

	/**
	 * A unit ordered to attack does not stop where it stands when the target goes out of its owner's sight during the
	 * attack: it walks on to where it saw the target last, as it does when that happens on the way to the target.
	 */
	private CBehavior afterLostTarget(final CSimulation simulation) {
		this.lastSighting = null;
		if (this.targetSeen && !this.unit.isDisableAttacks() && !isDisableMove() && !this.unit.isMovementDisabled()
				&& (this.unit.getMoveBehavior() != null) && isOrderedOntoTarget(simulation)) {
			final CUnit targetUnit = this.target.visit(AbilityTargetVisitor.UNIT);
			if ((targetUnit != null) && !targetUnit.isDead() && !targetUnit.isHidden() && !targetUnit.isRemovedFromGame()
					&& !targetUnit.isVisible(simulation, this.unit.getPlayerIndex())) {
				this.targetSeen = false;
				this.lastSighting = new AbilityPointTarget(this.targetSeenX, this.targetSeenY);
				return this.unit.getMoveBehavior().reset(this.lastSighting, this, false);
			}
		}
		return this.attackListener.onFinish(simulation, this.unit);
	}

	private boolean isOrderedOntoTarget(final CSimulation simulation) {
		final COrder order = this.unit.getCurrentOrder();
		return (order instanceof COrderTargetWidget) && (order.getTarget(simulation) == this.target);
	}

	/** Seen again close enough for the unit's own look, as for a target lost on the way to it. */
	private boolean isFoundAgain(final CSimulation simulation) {
		final CUnit targetUnit = this.target.visit(AbilityTargetVisitor.UNIT);
		return (targetUnit != null) && !targetUnit.isDead() && !targetUnit.isRemovedFromGame()
				&& (this.unit.distance(targetUnit) <= this.unit.getAcquisitionRange())
				&& checkTargetStillValid(simulation);
	}

	/**
	 * Measured on 1.29: a swing dropped before its damage point (the target lost, or another attack order) is gone at
	 * once and costs no cooldown; after the damage point the backswing still plays out.
	 */
	private void dropSwing(final CSimulation simulation) {
		if (this.damagePointLaunchTime == 0) {
			return;
		}
		this.unit.setCooldownEndTime(this.cooldownEndTimeBeforeSwing);
		this.cooldownReadyTime = this.cooldownReadyTimeBeforeSwing;
		this.damagePointLaunchTime = 0;
		this.damagePoint.cancel(simulation);
		cancelBackswing(simulation);
	}

	private void cancelBackswing(final CSimulation simulation) {
		this.backSwingTime = 0;
		if (this.backswing != null) {
			this.backswing.cancel(simulation);
		}
	}

	private boolean backswingOver(final CSimulation simulation) {
		if (this.backswing == null) {
			return simulation.getGameTurnTick() >= this.backSwingTime;
		}
		return this.backswing.check(simulation, CBehaviorAttack::endBackswingInStep, this);
	}

	/**
	 * Measured on 1.29: the backswing ends at its exact time (damage point + backswing after the swing start, not on a
	 * step), and the unit goes on with its next order then.
	 */
	private void endBackswingInStep(final CSimulation simulation) {
		if ((this.backSwingTime == 0) || (this.damagePointLaunchTime != 0) || (this.unit.getCurrentBehavior() != this)
				|| this.unit.isDead()) {
			return;
		}
		this.backSwingTime = 0;
		final CBehavior next = checkTargetStillValid(simulation) ? this.attackListener.onFirstUpdateAfterBackswing(this)
				: afterLostTarget(simulation);
		if (next != this) {
			this.unit.beginBehavior(simulation, next);
		}
	}

	private void launch(final CSimulation simulation) {
		final int damage = this.unitAttack.roll(simulation.getCombatRandom());
		this.settings.setBaseDamage(damage);
		final AbilityTarget target = this.target;
		if ((this.forcedModifier != null)
				&& this.forcedModifier.checkApplication(simulation, this.unit, target, this.unitAttack, this.settings)) {
			this.forcedModifier.applyModification(simulation, this.unit, target, this.unitAttack, this.settings, null);
		}
		else {
			this.settings = this.unit.checkForAttackModification(simulation, target, this.unitAttack, this.settings);
		}
		this.forcedModifier = null;
		this.unitAttack.launch(simulation, this.unit, target, damage, this.attackListener);
		this.damagePointLaunchTime = 0;
	}

	/**
	 * A damage point inside a step lands at its exact time (1.29: 0.433 s after the swing starts, not on a step), if
	 * the swing is still on then.
	 */
	private void launchAtDamagePoint(final CSimulation simulation) {
		if ((this.damagePointLaunchTime != 0) && (this.unit.getCurrentBehavior() == this) && !this.unit.isDead()
				&& !this.unit.isPaused() && checkTargetStillValid(simulation)) {
			launch(simulation);
		}
	}

	/**
	 * A change of the attack speed reaches a swing under way at once, whatever the unit does by then: the time left of
	 * the cooldown, to the damage point and of the backswing all change by the same factor.
	 */
	public void followAttackSpeed(final CSimulation simulation) {
		if (this.unitAttack == null) {
			return;
		}
		rescaleCooldown(simulation);
		final float speed = this.unitAttack.getTotalAttackSpeedPercent();
		if (speed == this.swingSpeed) {
			return;
		}
		if (this.swingSpeed > 0) {
			final double factor = (double) this.swingSpeed / speed;
			if (this.damagePointLaunchTime != 0) {
				this.damagePoint.startRemaining(simulation, this.damagePoint.getRemaining(simulation) * factor);
			}
			if ((this.backSwingTime != 0) && (this.backswing != null)) {
				this.backswing.startRemaining(simulation, this.backswing.getRemaining(simulation) * factor);
			}
		}
		this.swingSpeed = speed;
	}

	/**
	 * Measured on 1.29: when the attack speed changes while the unit cools down (an attack speed ability added or
	 * removed), the time still left of the cooldown changes by the same factor, so a faster unit swings again at once
	 * and a slower one waits longer.
	 */
	private void rescaleCooldown(final CSimulation simulation) {
		final float cooldownTime = this.unitAttack.getCooldownTime();
		if ((this.swingCooldownTime <= 0) || (cooldownTime == this.swingCooldownTime)) {
			return;
		}
		final double now = CTimer.currentTime(simulation);
		if (this.cooldownReadyTime > (now + TIME_EPSILON)) {
			this.cooldownReadyTime = now + (((this.cooldownReadyTime - now) * cooldownTime) / this.swingCooldownTime);
			final int cooldownEndTick = Math.max(simulation.getGameTurnTick() + 1, (int) StrictMath
					.ceil((this.cooldownReadyTime / WarsmashConstants.SIMULATION_STEP_TIME) - TIME_EPSILON) - 1);
			this.unit.setCooldownEndTime(cooldownEndTick);
			this.thisOrderCooldownEndTime = cooldownEndTick;
		}
		this.swingCooldownTime = cooldownTime;
	}

	/** True when a swing may start now; a start inside the coming step is left to a timer at that time. */
	private boolean swingReadyNow(final CSimulation simulation) {
		final double readyTime = Math.max(this.firstSwingTime, this.cooldownReadyTime);
		final double now = CTimer.currentTime(simulation);
		if (readyTime <= (now + TIME_EPSILON)) {
			return true;
		}
		if (this.swingReady == null) {
			this.swingReady = new CExactExpiry();
		}
		if (this.swingReadyTime != readyTime) {
			this.swingReadyTime = readyTime;
			this.swingReady.startRemaining(simulation, readyTime - now);
		}
		return this.swingReady.check(simulation, CBehaviorAttack::swingInStep, this);
	}

	private void cancelSwingReady(final CSimulation simulation) {
		this.swingReadyTime = 0;
		if (this.swingReady != null) {
			this.swingReady.cancel(simulation);
		}
	}

	private void swingInStep(final CSimulation simulation) {
		this.swingReadyTime = 0;
		if ((this.unit.getCurrentBehavior() != this) || this.unit.isDead() || this.unit.isPaused()
				|| (this.damagePointLaunchTime != 0) || (this.backSwingTime != 0) || !this.lastWithinFacingWindow
				|| !checkTargetStillValid(simulation) || !isWithinRange(simulation)
				|| this.unit.isWhirlingAttackSuppressed()) {
			return;
		}
		startSwing(simulation);
	}

	private void startSwing(final CSimulation simulation) {
		final int currentTurnTick = simulation.getGameTurnTick();
		final float cooldownTime = this.unitAttack.getCooldownTime();
		final float animationDamagePoint = this.unitAttack.getAnimationDamagePoint();
		final float animationBackswingPoint = this.unitAttack.getAnimationBackswingPoint();
		final int a1DamagePointSteps = Math.max(1, CTimer.ceilSteps(animationDamagePoint));
		this.cooldownEndTimeBeforeSwing = this.unit.getCooldownEndTime();
		this.cooldownReadyTimeBeforeSwing = this.cooldownReadyTime;
		// The next swing may start at the exact end of the cooldown; the unit counts as cooling down until the
		// update before it.
		final double now = CTimer.currentTime(simulation);
		this.swingCooldownTime = cooldownTime;
		this.swingSpeed = this.unitAttack.getTotalAttackSpeedPercent();
		this.cooldownReadyTime = CTimer.timeAfter(now, cooldownTime);
		final int cooldownEndTick = Math.max(currentTurnTick + 1, (int) StrictMath
				.ceil((this.cooldownReadyTime / WarsmashConstants.SIMULATION_STEP_TIME) - TIME_EPSILON) - 1);
		this.unit.setCooldownEndTime(cooldownEndTick);
		this.thisOrderCooldownEndTime = cooldownEndTick;
		this.firstSwingTime = 0;
		this.firstSwingWaitPending = false;
		this.damagePointLaunchTime = currentTurnTick + a1DamagePointSteps;
		this.damagePoint.start(simulation, animationDamagePoint);
		this.backSwingTime = currentTurnTick + Math.max(a1DamagePointSteps,
				CTimer.ceilSteps(animationDamagePoint + animationBackswingPoint));
		if (this.backswing == null) {
			this.backswing = new CExactExpiry();
		}
		this.backswing.start(simulation, animationDamagePoint + animationBackswingPoint);
		this.settings = this.unitAttack.initialSettings();
		if (this.forcedModifier != null && this.forcedModifier.checkPreLaunchApplication(simulation, this.unit, target, this.unitAttack,
				this.settings)) {
			this.forcedModifier.applyPreLaunchModification(simulation, this.unit, target, this.unitAttack, this.settings, null);
		} else {
			this.settings = this.unit.checkForAttackPreLaunchModification(simulation, target, unitAttack, this.settings);
		}
		this.unit.getUnitAnimationListener().playAnimationWithDuration(true, PrimaryTag.ATTACK,
				this.settings.getAnimationNames(), animationBackswingPoint + animationDamagePoint, true);
		// Measured: the attacked unit's owner gets the event when each swing starts.
		final CUnit attackedUnit = this.target.visit(AbilityTargetVisitor.UNIT);
		if (attackedUnit != null) {
			attackedUnit.fireAttackedEvents(simulation, this.unit);
		}
		// Measured: every swing counts as an attack for effects that end when the unit attacks, so a unit that keeps
		// swinging stays visible (Permanent Invisibility fades only after a gap in its attacks).
		this.unit.fireBehaviorChangeEvent(simulation, this, true);
		this.unit.getUnitAnimationListener().queueAnimation(PrimaryTag.STAND, SequenceUtils.READY, false);
		if ((this.damagePointLaunchTime != 0)
				&& this.damagePoint.check(simulation, CBehaviorAttack::launchAtDamagePoint, this)) {
			launch(simulation);
		}
	}

	@Override
	public CBehavior update(final CSimulation simulation, final boolean withinFacingWindow) {
		if (this.lastSighting != null) {
			this.lastSighting = null;
			return innerReset(simulation, this.target);
		}
		this.targetSeen = true;
		this.targetSeenX = this.target.getX();
		this.targetSeenY = this.target.getY();
		final int cooldownEndTime = this.unit.getCooldownEndTime();
		final int currentTurnTick = simulation.getGameTurnTick();
		this.lastWithinFacingWindow = withinFacingWindow;
		if (this.autoAcquired && withinFacingWindow && (this.damagePointLaunchTime == 0) && (this.backSwingTime == 0)) {
			final CUnit targetUnit = this.target.visit(AbilityTargetVisitor.UNIT);
			if ((targetUnit != null) && this.unit.reacquireBetterTarget(simulation, targetUnit, this.unit.isMovementDisabled())) {
				return this.unit.getCurrentBehavior();
			}
		}
		if (withinFacingWindow) {
			if (this.damagePointLaunchTime != 0) {
				if (this.damagePoint.check(simulation, CBehaviorAttack::launchAtDamagePoint, this)) {
					launch(simulation);
				}
			}
			else {
				if (this.firstSwingWaitPending) {
					startFirstSwingWait(simulation);
				}
				else if (this.firstSwingOnArrival) {
					this.firstSwingOnArrival = false;
					this.holdUntil = 0;
					this.firstSwingTime = Math.max(nextUnitTick(simulation, this.firstSwingTime),
							nextUnitTick(simulation, CTimer.currentTime(simulation)));
				}
				if ((currentTurnTick >= cooldownEndTime) && !this.unit.isWhirlingAttackSuppressed()
						&& swingReadyNow(simulation)) {
					startSwing(simulation);
				}
				else if (currentTurnTick >= this.thisOrderCooldownEndTime) {
					this.unit.getUnitAnimationListener().playAnimation(false, PrimaryTag.STAND, SequenceUtils.READY,
							1.0f, false);
				}
			}
		}
		else {
			this.firstSwingReadyAtOrder = false;
			this.unit.getUnitAnimationListener().playAnimation(false, PrimaryTag.STAND, SequenceUtils.READY, 1.0f,
					false);
		}
		if ((this.backSwingTime != 0) && (this.damagePointLaunchTime == 0) && backswingOver(simulation)) {
			this.backSwingTime = 0;
			return this.attackListener.onFirstUpdateAfterBackswing(this);
		}
		return this;
	}

	@Override
	public void begin(final CSimulation game) {
		if (this.unit.isMovementDisabled()) {
			this.unit.getUnitAnimationListener().lockTurretFacing(this.target);
		}
	}

	@Override
	public void end(final CSimulation game, final boolean interrupted) {
		if (this.unit.isMovementDisabled()) {
			this.unit.getUnitAnimationListener().clearTurretFacing();
		}
	}

	@Override
	public void endMove(final CSimulation game, final boolean interrupted) {
		this.lastSighting = null;
	}

	@Override
	public boolean interruptable() {
		return true;
	}

	@Override
	public CBehaviorCategory getBehaviorCategory() {
		return CBehaviorCategory.ATTACK;
	}

}
