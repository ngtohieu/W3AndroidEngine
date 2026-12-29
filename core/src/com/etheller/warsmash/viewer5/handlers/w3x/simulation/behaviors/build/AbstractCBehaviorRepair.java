package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build;

import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetStillAliveAndTargetableVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CAbstractRangedBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CExactExpiry;

/**
 * Repairing a unit or destructable: the cost is paid step by step while the life goes up, and the work stops when the
 * player cannot pay.
 */
public abstract class AbstractCBehaviorRepair extends CAbstractRangedBehavior {
	/** Keeps the rounding of many small steps from reaching the next whole unit before the work is over. */
	private static final float COST_ROUNDING = 1e-3f;

	private final AbstractCAbilityRepair ability;
	private final AbilityTargetStillAliveAndTargetableVisitor stillAliveVisitor;

	private int nextNotifyTick = 0;

	private float totalGoldCharged = 0;
	private float totalLumberCharged = 0;
	/** The work done on a destroyed destructable so far. */
	@SavedDefault("0")
	private float rebuiltLife;

	protected float goldPerUpdate = 0;
	protected float lumberPerUpdate = 0;
	protected float hpPerUpdate = 0;
	/** Whether the rates are those of helping to build. False in older saves, which count them again when they build. */
	private boolean buildRates;
	private boolean autoOrder;
	/** The worker has yet to play its cast point. False in games saved before there was one: those work already. */
	private boolean waitsForWork;
	private boolean castPointStarted;
	/** Null until the first cast point, also in games saved before there was one. */
	private CExactExpiry castPoint;

	public AbstractCBehaviorRepair(final CUnit unit, final AbstractCAbilityRepair ability) {
		super(unit);
		this.ability = ability;
		this.stillAliveVisitor = new AbilityTargetStillAliveAndTargetableVisitor();
	}

	public CBehavior reset(final CSimulation game, final CWidget target) {
		return reset(game, target, false);
	}

	public CBehavior reset(final CSimulation game, final CWidget target, final boolean autoOrder) {
		if (isWorking()) {
			// The same behavior goes on with the new order, so nothing else ends the work on the old target.
			leaveWork();
		}
		cancelCastPoint(game);
		this.waitsForWork = true;
		this.autoOrder = autoOrder;
		this.nextNotifyTick = 0;
		this.totalGoldCharged = 0;
		this.totalLumberCharged = 0;
		this.rebuiltLife = 0;
		setRates(target);
		return innerReset(game, target, false);
	}

	private void setRates(final CWidget target) {
		if (target instanceof CUnit) {
			final CUnit taru = (CUnit) target;
			this.buildRates = setBuildRates(taru);
			if (!this.buildRates) {
				if (taru.getUnitType().getRepairTime() <= 0) {
					noRates();
					return;
				}
				this.goldPerUpdate = taru.getUnitType().getGoldRepairCost()
						* (WarsmashConstants.SIMULATION_STEP_TIME / taru.getUnitType().getRepairTime())
						* this.ability.getRepairCostRatio() / this.ability.getRepairTimeRatio();
				this.lumberPerUpdate = taru.getUnitType().getLumberRepairCost()
						* (WarsmashConstants.SIMULATION_STEP_TIME / taru.getUnitType().getRepairTime())
						* this.ability.getRepairCostRatio() / this.ability.getRepairTimeRatio();
				this.hpPerUpdate = taru.getMaxLife()
						* (WarsmashConstants.SIMULATION_STEP_TIME / taru.getUnitType().getRepairTime())
						/ this.ability.getRepairTimeRatio();
			}
		}
		else if (target instanceof CDestructable) {
			final CDestructable tard = (CDestructable) target;
			if (tard.getDestType().getRepairTime() <= 0) {
				noRates();
				return;
			}
			this.goldPerUpdate = tard.getDestType().getGoldRepairCost()
					* (WarsmashConstants.SIMULATION_STEP_TIME / tard.getDestType().getRepairTime())
					* this.ability.getRepairCostRatio() / this.ability.getRepairTimeRatio();
			this.lumberPerUpdate = tard.getDestType().getLumberRepairCost()
					* (WarsmashConstants.SIMULATION_STEP_TIME / tard.getDestType().getRepairTime())
					* this.ability.getRepairCostRatio() / this.ability.getRepairTimeRatio();
			this.hpPerUpdate = tard.getMaxLife()
					* (WarsmashConstants.SIMULATION_STEP_TIME / tard.getDestType().getRepairTime())
					/ this.ability.getRepairTimeRatio();
		}
		else {
			noRates();
		}
	}

	private void noRates() {
		this.goldPerUpdate = 0;
		this.lumberPerUpdate = 0;
		this.hpPerUpdate = 0;
	}

	/** A building that is finished after the order was given is repaired at the speed and the price of a repair. */
	private void keepRates(final CUnit targetUnit, final boolean building) {
		if ((targetUnit != null) && (building != this.buildRates)) {
			setRates(targetUnit);
		}
	}

	/**
	 * For the worker that has just started the target building. Measured on 1.29: it builds from the start, with no cast
	 * point before it.
	 */
	public void workAtOnce() {
		this.waitsForWork = false;
		if (isWorking()) {
			// A trigger of the construction start event ordered the repair already: this behavior does not begin again.
			joinWork();
		}
	}

	private boolean isWorking() {
		return !this.waitsForWork && (this.unit.getCurrentBehavior() == this);
	}

	protected AbstractCAbilityRepair getAbility() {
		return this.ability;
	}

	/** Sets the rates for helping to build the target instead of repairing it; false when this is a repair. */
	protected boolean setBuildRates(final CUnit target) {
		return false;
	}

	/** Whole gold or lumber paid for a running repair cost: the first at the start, the next once that one is used up. */
	static int chargedSoFar(final float cost) {
		return Math.max(1, (int) Math.ceil(cost - COST_ROUNDING));
	}

	@Override
	public boolean isWithinRange(final CSimulation simulation) {
		float castRange = this.ability.getCastRange();
		if (this.target instanceof CUnit) {
			final CUnit unitTarget = (CUnit) this.target;
			if (unitTarget.getMovementType() == PathingGrid.MovementType.FLOAT) {
				castRange += this.ability.getNavalRangeBonus();
			}
		}
		return this.unit.canReach(this.target, castRange);
	}

	@Override
	protected CBehavior update(final CSimulation simulation, final boolean withinFacingWindow) {
		if (this.waitsForWork) {
			return updateCastPoint(simulation, withinFacingWindow);
		}
		final CUnit targetUnit = this.target.visit(AbilityTargetVisitor.UNIT);
		final boolean building = isBuildTarget(targetUnit);
		if (!building && isUndamaged()) {
			return this.unit.pollNextOrderBehavior(simulation);
		}
		keepRates(targetUnit, building);
		playWorkAnimation();
		if ((this.nextNotifyTick == 0) || (simulation.getGameTurnTick() >= this.nextNotifyTick)) {
			if (this.nextNotifyTick == 0) {
				this.nextNotifyTick = simulation.getGameTurnTick()
						+ WarsmashConstants.ONGOING_BEHAVIOR_NOTIFICATION_TICKS;
			}
			else {
				this.unit.fireBehaviorChangeEvent(simulation, this, true);
			}
		}
		if (building) {
			if (buildStep(simulation, targetUnit)) {
				return this;
			}
		}
		else if ((this.target instanceof CDestructable) && ((CDestructable) this.target).isDead()) {
			// 1.29: it has no life until this worker's work is complete, and a new order starts over
			final CDestructable broken = (CDestructable) this.target;
			this.rebuiltLife += this.hpPerUpdate;
			if (this.rebuiltLife >= broken.getMaxLife()) {
				broken.setLife(simulation, broken.getMaxLife());
				return this.unit.pollNextOrderBehavior(simulation);
			}
		}
		else if (this.target instanceof CWidget) {
			final CWidget targetWidget = (CWidget) this.target;
			float newLifeValue = targetWidget.getLife() + this.hpPerUpdate;
			final boolean done = newLifeValue >= targetWidget.getMaxLife();
			if (done) {
				newLifeValue = targetWidget.getMaxLife();
			}
			targetWidget.setLife(simulation, newLifeValue);
			if (done) {
				return this.unit.pollNextOrderBehavior(simulation);
			}
		}
		if ((!building || (targetUnit.getWorker() != this.unit)) && !payStep(simulation, targetUnit)) {
			return this.unit.pollNextOrderBehavior(simulation);
		}
		return this;
	}

	/** Pays what is due of the running cost; false when the player cannot. */
	private boolean payStep(final CSimulation simulation, final CUnit targetUnit) {
		final float ng = this.totalGoldCharged + this.goldPerUpdate + extraCharge(targetUnit, this.goldPerUpdate);
		final float nl = this.totalLumberCharged + this.lumberPerUpdate
				+ extraCharge(targetUnit, this.lumberPerUpdate);
		final int gdx = chargedSoFar(ng) - chargedSoFar(this.totalGoldCharged);
		final int ldx = chargedSoFar(nl) - chargedSoFar(this.totalLumberCharged);
		this.totalGoldCharged = ng;
		this.totalLumberCharged = nl;
		return ((gdx == 0) && (ldx == 0)) || pay(simulation, gdx, ldx);
	}

	/** Measured on 1.29: every payment, also one of gold alone, needs one of each that the work costs. */
	private boolean pay(final CSimulation simulation, final int gold, final int lumber) {
		final CPlayer player = simulation.getPlayer(this.unit.getPlayerIndex());
		if (((this.goldPerUpdate > 0) && (player.getGold() < 1))
				|| ((this.lumberPerUpdate > 0) && (player.getLumber() < 1))) {
			return false;
		}
		return player.charge(gold, lumber);
	}

	/** Measured on 1.29: the work starts one cast point of the worker after it reached and faced the target. */
	private CBehavior updateCastPoint(final CSimulation simulation, final boolean withinFacingWindow) {
		if (!this.castPointStarted) {
			if (isTurningToCast(withinFacingWindow)) {
				return this;
			}
			this.castPointStarted = true;
			if (this.castPoint == null) {
				this.castPoint = new CExactExpiry();
			}
			this.castPoint.start(simulation, this.unit.getCastPoint());
		}
		playWorkAnimation();
		if (this.castPoint.isDue(simulation) && this.castPoint.check(simulation, this::startWorkInStep)) {
			return startWork(simulation);
		}
		return this;
	}

	private void startWorkInStep(final CSimulation simulation) {
		if (!this.waitsForWork || !this.castPointStarted || (this.unit.getCurrentBehavior() != this)
				|| this.unit.isDead() || this.unit.isPaused() || !checkTargetStillValid(simulation)
				|| !isWithinRange(simulation)) {
			return;
		}
		final CBehavior next = startWork(simulation);
		if (next != this) {
			this.unit.beginBehavior(simulation, next);
		}
	}

	private CBehavior startWork(final CSimulation simulation) {
		final CUnit targetUnit = this.target.visit(AbilityTargetVisitor.UNIT);
		final boolean building = isBuildTarget(targetUnit);
		if (!building && isUndamaged()) {
			return this.unit.pollNextOrderBehavior(simulation);
		}
		keepRates(targetUnit, building);
		// A worker that comes to a building without a builder takes it over for free.
		final boolean takesOver = building
				&& ((targetUnit.getWorker() == null) || (targetUnit.getWorker() == this.unit));
		if (!takesOver
				&& !pay(simulation, this.goldPerUpdate > 0 ? 1 : 0, this.lumberPerUpdate > 0 ? 1 : 0)) {
			return this.unit.pollNextOrderBehavior(simulation);
		}
		stopOthersRebuilding(simulation);
		this.waitsForWork = false;
		if (isWorking()) {
			joinWork();
		}
		// else the worker has just arrived, and joins when its walk hands over to this behavior
		return this;
	}

	/** Measured on 1.29: a broken bridge has one worker; the next to start on it stops the one before. */
	private void stopOthersRebuilding(final CSimulation simulation) {
		if (!(this.target instanceof CDestructable) || !((CDestructable) this.target).isDead()) {
			return;
		}
		for (final CUnit worker : simulation.getUnits()) {
			if ((worker != this.unit) && (worker.getCurrentBehavior() instanceof AbstractCBehaviorRepair)) {
				final AbstractCBehaviorRepair work = (AbstractCBehaviorRepair) worker.getCurrentBehavior();
				if ((work.target == this.target) && !work.waitsForWork) {
					worker.beginBehavior(simulation, worker.pollNextOrderBehavior(simulation));
				}
			}
		}
	}

	/** Measured on 1.29: work on a target at full life ends without a payment. */
	private boolean isUndamaged() {
		if (!(this.target instanceof CWidget)) {
			return false;
		}
		final CWidget targetWidget = (CWidget) this.target;
		return targetWidget.getLife() >= targetWidget.getMaxLife();
	}

	private void cancelCastPoint(final CSimulation simulation) {
		this.castPointStarted = false;
		if (this.castPoint != null) {
			this.castPoint.cancel(simulation);
		}
	}

	private void playWorkAnimation() {
		this.unit.getUnitAnimationListener().playAnimation(false, AnimationTokens.PrimaryTag.STAND, SequenceUtils.WORK,
				1.0f, true);
	}

	@Override
	public boolean showsWork() {
		return !this.waitsForWork || this.castPointStarted;
	}

	@Override
	protected boolean usesCastTurn() {
		return this.waitsForWork && (this.unit.getUnitType().getTurnRate() > 0) && !this.unit.isBuilding();
	}

	@Override
	protected boolean isFacingLocked() {
		return this.waitsForWork && this.castPointStarted;
	}

	/** The worker is at work on the target from now on. */
	protected void joinWork() {
	}

	/** The worker that was at work on the target no longer is. */
	protected void leaveWork() {
	}

	/** Whether the target is a building this worker helps to build rather than repairs. */
	protected boolean isBuildTarget(final CUnit targetUnit) {
		return false;
	}

	/** What a step costs on top of the repair rate. */
	protected float extraCharge(final CUnit targetUnit, final float perUpdate) {
		return 0;
	}

	/** One step of helping to build the target; true when it is built. */
	protected boolean buildStep(final CSimulation simulation, final CUnit targetUnit) {
		return false;
	}

	@Override
	protected CBehavior updateOnInvalidTarget(final CSimulation simulation) {
		return this.unit.pollNextOrderBehavior(simulation);
	}

	@Override
	protected boolean checkTargetStillValid(final CSimulation simulation) {
		final CDestructable destructable = this.target.visit(AbilityTargetVisitor.DESTRUCTABLE);
		if (destructable != null) {
			// dead or not: the ability's targets say which
			return destructable.canBeTargetedBy(simulation, this.unit, this.ability.getTargetsAllowed());
		}
		return this.target.visit(this.stillAliveVisitor.reset(simulation, this.unit, this.ability.getTargetsAllowed()));
	}

	@Override
	protected void resetBeforeMoving(final CSimulation simulation) {
		cancelCastPoint(simulation);
	}

	@Override
	public void begin(final CSimulation game) {
		if (!this.waitsForWork) {
			joinWork();
		}
	}

	@Override
	public boolean endsOnRemoval() {
		return true;
	}

	@Override
	public void end(final CSimulation game, final boolean interrupted) {
		cancelCastPoint(game);
		if (!this.waitsForWork) {
			leaveWork();
		}
	}

	@Override
	public void endMove(final CSimulation game, final boolean interrupted) {
	}

	@Override
	public int getHighlightOrderId() {
		return this.ability.getBaseOrderId();
	}

	@Override
	public boolean isAutoOrder() {
		return this.autoOrder;
	}

	@Override
	public boolean interruptable() {
		return true;
	}

	@Override
	public CBehaviorCategory getBehaviorCategory() {
		return CBehaviorCategory.BUILD;
	}
}
