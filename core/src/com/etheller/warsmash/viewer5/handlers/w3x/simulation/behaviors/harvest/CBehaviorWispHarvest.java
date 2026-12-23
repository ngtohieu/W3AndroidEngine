package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.harvest;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityWispHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetStillAliveVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CAbstractRangedBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;

public class CBehaviorWispHarvest extends CAbstractRangedBehavior {
	private static final int MAX_RETARGETS = 4;
	private int lastIncomeTick;
	private int retargets;
	/** The trees it found closed in since its order or its last harvest, or null; it does not walk to them again. */
	private List<CDestructable> closedInTrees;
	private final CAbilityWispHarvest abilityWispHarvest;
	private boolean harvesting = false;
	private SimulationRenderComponent spellEffectOverDestructable;

	public CBehaviorWispHarvest(final CUnit unit, final CAbilityWispHarvest abilityWispHarvest) {
		super(unit);
		this.abilityWispHarvest = abilityWispHarvest;
	}

	public CBehavior reset(final CSimulation game, final CWidget target) {
		this.retargets = 0;
		this.closedInTrees = null;
		if (this.harvesting && (target != this.target)) {
			// The tree left behind is only known until the new target takes its place.
			onStopHarvesting(game);
			this.harvesting = false;
		}
		return innerReset(game, target, false);
	}

	private CBehavior retarget(final CSimulation game, final CDestructable tree) {
		this.retargets++;
		return innerReset(game, tree, false);
	}

	/**
	 * Measured: a Wisp sent onto a tree closed in by other trees harvests a free tree beside the end of its path
	 * instead; pushing on toward the closed in tree kept it searching paths forever.
	 *
	 * @return the behavior to continue with, or null when the move should go on as for any target
	 */
	public CBehavior onPathEnd(final CSimulation simulation) {
		if (!(this.target instanceof CDestructable) || isWithinRange(simulation)) {
			return null;
		}
		if (this.retargets >= MAX_RETARGETS) {
			return this.unit.pollNextOrderBehavior(simulation);
		}
		if (this.closedInTrees == null) {
			this.closedInTrees = new ArrayList<>();
		}
		this.closedInTrees.add((CDestructable) this.target);
		CDestructable next = nearestFreeTree(simulation, true);
		if (next == null) {
			next = nearestFreeTree(simulation, false);
		}
		if (next == null) {
			return this.unit.pollNextOrderBehavior(simulation);
		}
		return retarget(simulation, next);
	}

	private CDestructable nearestFreeTree(final CSimulation simulation, final boolean withinReachOnly) {
		CDestructable nearest = null;
		double nearestDistance = this.abilityWispHarvest.getCastRange() * this.abilityWispHarvest.getCastRange();
		for (final CDestructable tree : simulation.getDestructables()) {
			final double distance = tree.distanceSquaredNoCollision(this.unit);
			// Measured on 1.29: of two trees equally near, the Wisp takes the southern one.
			if (((distance < nearestDistance)
					|| ((distance == nearestDistance) && (nearest != null) && (tree.getY() < nearest.getY())))
					&& (tree != this.target) && !tree.isDead() && !simulation.isTreeOwned(tree)
					&& tree.canBeTargetedBy(simulation, this.unit, CAbilityWispHarvest.TREE_ALIVE_TYPE_ONLY)
					&& (withinReachOnly ? this.unit.canReach(tree, 0) : !this.closedInTrees.contains(tree))) {
				nearestDistance = distance;
				nearest = tree;
			}
		}
		return nearest;
	}

	@Override
	protected CBehavior update(final CSimulation simulation, final boolean withinFacingWindow) {
		if ((this.target.getX() != this.unit.getX()) || (this.target.getY() != this.unit.getY())) {
			this.unit.setX(this.target.getX(), simulation.getWorldCollision(), simulation.getRegionManager());
			this.unit.setY(this.target.getY(), simulation.getWorldCollision(), simulation.getRegionManager());
			simulation.unitRepositioned(this.unit); // dont interpolate, instant jump
		}
		final int gameTurnTick = simulation.getGameTurnTick();
		if (!this.harvesting) {
			// Measured on 1.29: the first lumber comes one whole interval after the Wisp starts on the tree.
			this.lastIncomeTick = gameTurnTick;
		}
		if ((gameTurnTick - this.lastIncomeTick) >= this.abilityWispHarvest.getPeriodicIntervalLengthTicks()) {
			this.lastIncomeTick = gameTurnTick;
			final CPlayer player = simulation.getPlayer(this.unit.getPlayerIndex());
			final CBehavior behaviorBefore = this.unit.getCurrentBehavior();
			final COrder orderBefore = this.unit.getCurrentOrder();
			player.addHarvestedLumber(simulation, this.abilityWispHarvest.getLumberPerInterval());
			simulation.unitGainResourceEvent(this.unit, player.getId(), ResourceType.LUMBER,
					abilityWispHarvest.getLumberPerInterval());
			if ((this.unit.getCurrentBehavior() != behaviorBefore) || (this.unit.getCurrentOrder() != orderBefore)) {
				// A trigger on the payment killed the Wisp or gave it another order.
				return this.unit.getCurrentBehavior();
			}
			this.unit.fireBehaviorChangeEvent(simulation, this, true);
		}
		if (!this.harvesting) {
			onStartHarvesting(simulation);
			this.harvesting = true;
			this.retargets = 0;
			this.closedInTrees = null;
		}
		return this;
	}

	private void onStartHarvesting(final CSimulation simulation) {
		if (this.unit.getUnitAnimationListener().addSecondaryTag(AnimationTokens.SecondaryTag.LUMBER)) {
			this.unit.getUnitAnimationListener().forceResetCurrentAnimation();
		}
		simulation.unitLoopSoundEffectEvent(this.unit, this.abilityWispHarvest.getAlias());
		// TODO maybe use visitor instead of cast
		this.spellEffectOverDestructable = simulation.createSpellEffectOverDestructable(this.unit,
				(CDestructable) this.target, this.abilityWispHarvest.getAlias(),
				this.abilityWispHarvest.getArtAttachmentHeight());
		simulation.tagTreeOwned((CDestructable) this.target);
	}

	private void onStopHarvesting(final CSimulation simulation) {
		if (this.unit.getUnitAnimationListener().removeSecondaryTag(AnimationTokens.SecondaryTag.LUMBER)) {
			this.unit.getUnitAnimationListener().forceResetCurrentAnimation();
		}
		simulation.unitStopSoundEffectEvent(this.unit, this.abilityWispHarvest.getAlias());
		simulation.untagTreeOwned((CDestructable) this.target);
		// TODO maybe use visitor instead of cast
		if (this.spellEffectOverDestructable != null) {
			this.spellEffectOverDestructable.remove();
			this.spellEffectOverDestructable = null;
		}
	}

	@Override
	protected CBehavior updateOnInvalidTarget(final CSimulation simulation) {
		if (this.target instanceof CDestructable) {
			// wood
			if (this.harvesting) {
				onStopHarvesting(simulation);
				this.harvesting = false;
			}
			final CDestructable nearestTree = this.abilityWispHarvest.isLost() ? null
					: findNearestTree(this.unit, this.abilityWispHarvest, simulation, this.unit);
			if (nearestTree != null) {
				return retarget(simulation, nearestTree);
			}
		}
		return this.unit.pollNextOrderBehavior(simulation);
	}

	@Override
	public boolean isTargetTaken(final CSimulation simulation) {
		return this.abilityWispHarvest.isLost();
	}

	@Override
	protected boolean checkTargetStillValid(final CSimulation simulation) {
		if (this.abilityWispHarvest.isLost()) {
			return false;
		}
		if (this.target instanceof CDestructable) {
			if (!this.harvesting && simulation.isTreeOwned((CDestructable) this.target)) {
				return false;
			}
		}
		return this.target.visit(AbilityTargetStillAliveVisitor.INSTANCE);
	}

	@Override
	protected void resetBeforeMoving(final CSimulation simulation) {
		if (this.harvesting) {
			onStopHarvesting(simulation);
			this.harvesting = false;
		}
	}

	@Override
	public boolean isWithinRange(final CSimulation simulation) {
		return this.unit.canReach(this.target, 0);
	}

	@Override
	public void endMove(final CSimulation game, final boolean interrupted) {

	}

	@Override
	public void begin(final CSimulation game) {

	}

	@Override
	public boolean endsOnRemoval() {
		return true;
	}

	@Override
	public void end(final CSimulation game, final boolean interrupted) {
		if (this.harvesting) {
			onStopHarvesting(game);
			this.harvesting = false;
		}
	}

	@Override
	public int getHighlightOrderId() {
		return OrderIds.wispharvest;
	}

	public static CDestructable findNearestTree(final CUnit worker, final CAbilityWispHarvest abilityHarvest,
			final CSimulation simulation, final CWidget toObject) {
		CDestructable nearestMine = null;
		double nearestMineDistance = abilityHarvest.getCastRange() * abilityHarvest.getCastRange();
		for (final CDestructable unit : simulation.getDestructables()) {
			final double distance = unit.distanceSquaredNoCollision(toObject);
			if ((distance < nearestMineDistance) && !unit.isDead() && !simulation.isTreeOwned(unit)
					&& unit.canBeTargetedBy(simulation, worker, CAbilityWispHarvest.TREE_ALIVE_TYPE_ONLY)) {
				nearestMineDistance = distance;
				nearestMine = unit;
			}
		}
		return nearestMine;
	}

	@Override
	public boolean interruptable() {
		return true;
	}

	@Override
	public CBehaviorCategory getBehaviorCategory() {
		return CBehaviorCategory.SPELL;
	}
}
