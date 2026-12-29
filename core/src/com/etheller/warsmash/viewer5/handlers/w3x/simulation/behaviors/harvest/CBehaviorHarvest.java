package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.harvest;

import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMinable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetStillAliveVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CAbstractRangedBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttackListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;

public class CBehaviorHarvest extends CAbstractRangedBehavior
		implements AbilityTargetVisitor<CBehavior>, CBehaviorAttackListener {
	private final CAbilityHarvest abilityHarvest;
	private CSimulation simulation;
	private int popoutFromMineTurnTick = 0;
	private boolean poppedOut;

	public CBehaviorHarvest(final CUnit unit, final CAbilityHarvest abilityHarvest) {
		super(unit);
		this.abilityHarvest = abilityHarvest;
	}

	public CBehavior reset(final CSimulation game, final CWidget target) {
		this.abilityHarvest.setLastHarvestTarget(target);
		this.abilityHarvest.setCycleForgotten(false);
		this.poppedOut = false;
		if (!(target instanceof CUnit) || (this.abilityHarvest.isArrivalCounted()
				&& ((target != this.target) || !isWithinRange(game)))) {
			// Also a worker that left a mine's line, for another mine or away and back: its next arrival is a first one.
			this.abilityHarvest.resetMineSpeed(game, this.unit);
		}
		if (this.popoutFromMineTurnTick != 0) {
			// TODO this check is probably only for debug and should be removed after
			// extensive testing
			throw new IllegalStateException("A unit took action while within a gold mine.");
		}
		return innerReset(game, target, target instanceof CUnit);
	}

	@Override
	public boolean isWithinRange(final CSimulation simulation) {
		if (isInsideMine()) {
			return true;
		}
		if (this.target instanceof CUnit) {
			// Measured: a worker enters the gold mine right next to its pathing, not at the tree attack range. One
			// extra cell keeps five workers at the measured ten gold per second; at zero they crowd the entrance.
			return this.unit.canReach(this.target, 32);
		}
		return this.unit.canReach(this.target, this.abilityHarvest.getTreeAttack().getRange());
	}

	@Override
	public int getHighlightOrderId() {
		return OrderIds.harvest;
	}

	@Override
	protected CBehavior update(final CSimulation simulation, final boolean withinFacingWindow) {
		this.simulation = simulation;
		return this.target.visit(this);
	}

	@Override
	public CBehavior accept(final AbilityPointTarget target) {
		return CBehaviorHarvest.this.unit.pollNextOrderBehavior(this.simulation);
	}

	@Override
	public CBehavior accept(final CUnit target) {
		if (this.popoutFromMineTurnTick != 0) {
			return this; // stay in mine
		}
		if (this.poppedOut) {
			this.poppedOut = false;
			// An order given while inside the mine waits in the queue; the worker takes it on leaving.
			if (!this.unit.getOrderQueue().isEmpty()) {
				return this.unit.pollNextOrderBehavior(this.simulation);
			}
		}
		if ((this.abilityHarvest.getCarriedResourceAmount() == 0)
				|| (this.abilityHarvest.getCarriedResourceType() != ResourceType.GOLD)) {
			for (final CAbility ability : target.getAbilities()) {
				if (ability instanceof CAbilityGoldMinable) {
					final CAbilityGoldMinable abilityGoldMine = (CAbilityGoldMinable) ability;
					this.abilityHarvest.onMineArrival(this.simulation, this.unit,
							abilityGoldMine.getMiningDuration());
					if (abilityGoldMine.getActiveMinerCount() < abilityGoldMine.getMiningCapacity()) {
						enterMine(this.simulation, abilityGoldMine);
					}
					else {
						abilityGoldMine.waitForPlace(this);
						// we are stuck waiting to mine, let's make sure we play stand animation
						this.unit.getUnitAnimationListener().playAnimation(false, PrimaryTag.STAND, SequenceUtils.EMPTY,
								1.0f, true);
					}
					return this;
				}
			}
			// weird invalid target and we have no resources, consider harvesting done
			if (this.abilityHarvest.getCarriedResourceAmount() == 0) {
				return this.unit.pollNextOrderBehavior(this.simulation);
			}
			else {
				return this.abilityHarvest.getBehaviorReturnResources().reset(this.simulation);
			}
		}
		else {
			// we have some GOLD and we're not in a mine (?) lets do a return resources
			// order
			return this.abilityHarvest.getBehaviorReturnResources().reset(this.simulation);
		}
	}

	private void enterMine(final CSimulation game, final CAbilityGoldMinable mine) {
		this.unit.fireBehaviorChangeEvent(game, this, true);
		mine.addMiner(this);
		this.unit.setHidden(true);
		this.unit.setInvulnerableSource(game, CUnit.INSIDE_INVULNERABLE, true);
		this.popoutFromMineTurnTick = game.getGameTurnTick() + CTimer.wholeSteps(mine.getMiningDuration());
	}

	/**
	 * Measured: the first worker of the waiting line goes in at the moment another one comes out. Those who have left
	 * the line in the meantime are dropped from it.
	 */
	public static void enterFromLine(final CSimulation game, final CUnit mineUnit, final CAbilityGoldMinable mine,
			final List<CBehaviorHarvest> line) {
		while (!line.isEmpty() && (mine.getActiveMinerCount() < mine.getMiningCapacity())) {
			final CBehaviorHarvest first = line.remove(0);
			if (first.isWaitingAt(game, mineUnit)) {
				first.enterMine(game, mine);
			}
		}
	}

	private boolean isWaitingAt(final CSimulation game, final CUnit mineUnit) {
		return (this.unit.getCurrentBehavior() == this) && (this.target == mineUnit)
				&& (this.popoutFromMineTurnTick == 0) && !this.unit.isDead() && !this.unit.isPaused()
				&& !isRemovedFrom(game) && isWithinRange(game);
	}

	/** The mine is gone, or another building took it: whoever is inside comes out with what they came with. */
	public static void letAllOut(final CSimulation game, final List<CBehaviorHarvest> miners) {
		for (int i = miners.size() - 1; i >= 0; i--) {
			final CBehaviorHarvest miner = miners.remove(i);
			if (!miner.isRemovedFrom(game)) {
				miner.comeOut(game);
				game.unitRepositioned(miner.unit);
				miner.abilityHarvest.onMineExit();
			}
		}
	}

	/**
	 * A worker that died in the mine or lost its harvest ability there takes no gold and holds no place; it comes out
	 * as it is.
	 */
	public boolean hasStoppedInMine(final CSimulation game) {
		if (isRemovedFrom(game)) {
			return true;
		}
		if (!this.unit.isDead() && !this.abilityHarvest.isLost()) {
			return false;
		}
		comeOut(game);
		game.unitRepositioned(this.unit);
		this.abilityHarvest.onMineExit();
		return true;
	}

	private void comeOut(final CSimulation game) {
		this.popoutFromMineTurnTick = 0;
		this.poppedOut = true;
		this.unit.setHidden(false);
		this.unit.endInsideInvulnerable(game);
	}

	public void popoutFromMine(final int goldMined) {
		comeOut(this.simulation);
		dropResources();
		this.abilityHarvest.setCarriedResources(ResourceType.GOLD, goldMined);
		if ((goldMined > 0) && this.unit.getUnitAnimationListener().addSecondaryTag(SecondaryTag.GOLD)) {
			this.unit.getUnitAnimationListener().forceResetCurrentAnimation();
		}
		this.simulation.unitRepositioned(this.unit);
		this.abilityHarvest.onMineExit();
	}

	@Override
	public CBehavior accept(final CDestructable target) {
		if ((this.abilityHarvest.getCarriedResourceType() != ResourceType.LUMBER)
				|| (this.abilityHarvest.getCarriedResourceAmount() < this.abilityHarvest.getLumberCapacity())) {
			return this.abilityHarvest.getBehaviorTreeAttack().reset(this.simulation, getHighlightOrderId(),
					this.abilityHarvest.getTreeAttack(), target, false, this);
		}
		else {
			// we have some LUMBER and we can't carry any more, time to return resources
			return this.abilityHarvest.getBehaviorReturnResources().reset(this.simulation);
		}
	}

	@Override
	public void onHit(final AbilityTarget target, final float damage) {
		if (this.abilityHarvest.getCarriedResourceType() != ResourceType.LUMBER) {
			dropResources();
		}
		this.abilityHarvest.setCarriedResources(ResourceType.LUMBER,
				Math.min(this.abilityHarvest.getCarriedResourceAmount() + this.abilityHarvest.getDamageToTree(),
						this.abilityHarvest.getLumberCapacity()));
		if (this.unit.getUnitAnimationListener().addSecondaryTag(SecondaryTag.LUMBER)) {
			this.unit.getUnitAnimationListener().forceResetCurrentAnimation();
		}
		if (target instanceof CDestructable) {
			if (this.unit.getUnitType().getClassifications().contains(CUnitClassification.UNDEAD)) {
				((CDestructable) target).setBlighted(simulation, true);
			}
		}
	}

	@Override
	public void onLaunch() {

	}

	@Override
	public CBehavior onFirstUpdateAfterBackswing(final CBehaviorAttack currentAttackBehavior) {
		if (this.abilityHarvest.isLost()) {
			return this.unit.pollNextOrderBehavior(this.simulation);
		}
		if (this.abilityHarvest.getCarriedResourceAmount() >= this.abilityHarvest.getLumberCapacity()) {
			return this.abilityHarvest.getBehaviorReturnResources().reset(this.simulation);
		}
		return currentAttackBehavior;
	}

	@Override
	public CBehavior onFinish(final CSimulation game, final CUnit finishingUnit) {
		if (!this.abilityHarvest.isLost()
				&& (this.abilityHarvest.getCarriedResourceAmount() >= this.abilityHarvest.getLumberCapacity())) {
			return this.abilityHarvest.getBehaviorReturnResources().reset(this.simulation);
		}
		return updateOnInvalidTarget(game);
	}

	@Override
	public CBehavior accept(final CItem target) {
		return this.unit.pollNextOrderBehavior(this.simulation);
	}

	@Override
	protected boolean checkTargetStillValid(final CSimulation simulation) {
		// the mine lets out who is inside, also when it ends
		return isInsideMine()
				|| (!this.abilityHarvest.isLost() && this.target.visit(AbilityTargetStillAliveVisitor.INSTANCE));
	}

	private boolean isInsideMine() {
		return this.popoutFromMineTurnTick != 0;
	}

	@Override
	public boolean isTargetTaken(final CSimulation simulation) {
		return this.abilityHarvest.isLost();
	}

	@Override
	protected CBehavior updateOnInvalidTarget(final CSimulation simulation) {
		if (!this.abilityHarvest.isLost() && (this.target instanceof CDestructable)) {
			// wood
			final CDestructable nearestTree = CBehaviorReturnResources.findNearestTree(this.unit, this.abilityHarvest,
					simulation, this.unit);
			if (nearestTree != null) {
				return reset(simulation, nearestTree);
			}
		}
		return this.unit.pollNextOrderBehavior(simulation);
	}

	/**
	 * The tree it was sent to cannot be walked up to: a worker that stopped where another tree is in reach cuts that
	 * one. None is walked to from here, so that a worker shut off from the trees does not search again and again.
	 */
	@Override
	public void onWalkGivenUp(final CSimulation game) {
		final CDestructable tree = otherTreeInReach(game);
		if (tree != null) {
			this.unit.order(game, new COrderTargetWidget(this.unit.getPlayerIndex(), this.abilityHarvest.getHandleId(),
					OrderIds.harvest, tree.getHandleId(), true), true);
		}
	}

	/** Another tree than the one it was sent to that can be cut from where the worker stands, or null. */
	public CDestructable otherTreeInReach(final CSimulation game) {
		if (!(this.target instanceof CDestructable) || this.abilityHarvest.isLost()
				|| !this.unit.getOrderQueue().isEmpty()) {
			return null;
		}
		final CDestructable tree = CBehaviorReturnResources.findNearestTree(this.unit, this.abilityHarvest, game,
				this.unit);
		return (tree != null) && (tree != this.target)
				&& this.unit.canReach(tree, this.abilityHarvest.getTreeAttack().getRange()) ? tree : null;
	}

	@Override
	protected void resetBeforeMoving(final CSimulation simulation) {

	}

	@Override
	public void begin(final CSimulation game) {
	}

	@Override
	public void end(final CSimulation game, final boolean interrupted) {
	}

	public int getPopoutFromMineTurnTick() {
		return this.popoutFromMineTurnTick;
	}

	public boolean isRemovedFrom(final CSimulation game) {
		return game.getUnit(this.unit.getHandleId()) != this.unit;
	}

	public int getGoldCapacity() {
		return this.abilityHarvest.getGoldCapacity();
	}

	private void dropResources() {
		final ResourceType carriedResourceType = this.abilityHarvest.getCarriedResourceType();
		if ((carriedResourceType != null) && (this.abilityHarvest.getCarriedResourceAmount() > 0)) {
			SecondaryTag removedTag = null;
			switch (carriedResourceType) {
			case GOLD:
				removedTag = SecondaryTag.GOLD;
				break;
			case LUMBER:
				removedTag = SecondaryTag.LUMBER;
				break;
			default:
				break;
			}
			if (removedTag == null) {
				throw new IllegalStateException(
						"Unit used Harvest skill to carry " + carriedResourceType + " resource!");
			}
			if (this.unit.getUnitAnimationListener().removeSecondaryTag(removedTag)) {
				this.unit.getUnitAnimationListener().forceResetCurrentAnimation();
			}
		}
		this.abilityHarvest.setCarriedResources(null, 0);
	}

	@Override
	public void endMove(final CSimulation game, final boolean interrupted) {

	}

	@Override
	public boolean interruptable() {
		return this.popoutFromMineTurnTick == 0;
	}

	@Override
	public CBehaviorCategory getBehaviorCategory() {
		return CBehaviorCategory.SPELL;
	}

}
