package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build;

import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityHumanRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/**
 * Repair that also helps build: the Peasant that started a building builds it at the normal rate for free, every
 * other one adds the power build rate and pays the power build cost.
 */
public class CBehaviorHumanRepair extends AbstractCBehaviorRepair {
	private boolean built;
	/** The worker has just started the building, and the spell events of its start are yet to come. */
	private boolean startsOwnBuilding;
	/** Those have come, and the ones of the end are yet to come. */
	private boolean ownBuildingTold;

	public CBehaviorHumanRepair(final CUnit unit, final CAbilityHumanRepair ability) {
		super(unit, ability);
	}

	private CAbilityHumanRepair humanAbility() {
		return (CAbilityHumanRepair) getAbility();
	}

	private static boolean isPowerBuildable(final CUnit target) {
		return target.isConstructing() && target.isConstructingPaused();
	}

	@Override
	protected boolean setBuildRates(final CUnit taru) {
		if (!isPowerBuildable(taru)) {
			return false;
		}
		final CAbilityHumanRepair ability = humanAbility();
		this.goldPerUpdate = (taru.getUnitType().getGoldRepairCost() * ability.getPowerBuildCostRatio()
				* WarsmashConstants.SIMULATION_STEP_TIME) / (taru.getUnitType().getBuildTime());
		this.lumberPerUpdate = (taru.getUnitType().getLumberRepairCost() * ability.getPowerBuildCostRatio()
				* WarsmashConstants.SIMULATION_STEP_TIME) / (taru.getUnitType().getBuildTime());
		this.hpPerUpdate = taru.getMaxLife()
				* (WarsmashConstants.SIMULATION_STEP_TIME / taru.getUnitType().getBuildTime())
				* (1.0f - WarsmashConstants.BUILDING_CONSTRUCT_START_LIFE) * ability.getPowerBuildTimeRatio();
		return true;
	}

	@Override
	protected boolean isBuildTarget(final CUnit targetUnit) {
		return (targetUnit != null) && isPowerBuildable(targetUnit);
	}

	@Override
	protected float extraCharge(final CUnit targetUnit, final float perUpdate) {
		// Repairing a destructable (a gate) or a finished unit has no power builders to pay for.
		if (!isBuildTarget(targetUnit)) {
			return 0;
		}
		return perUpdate * humanAbility().getPowerBuildTimeRatio() * targetUnit.getPowerWorkers();
	}

	@Override
	protected boolean buildStep(final CSimulation simulation, final CUnit targetUnit) {
		final int buildTime = targetUnit.getUnitType().getBuildTime();
		final float speed = ((targetUnit.getWorker() != null ? 1 : 0)
				+ (humanAbility().getPowerBuildTimeRatio() * targetUnit.getPowerWorkers())) * simulation.getCheatBuildSpeed();
		if (targetUnit.getWorker() == this.unit) {
			targetUnit.advanceConstruction(simulation,
					WarsmashConstants.SIMULATION_STEP_TIME * simulation.getCheatBuildSpeed(), speed);
			final float healthGain = ((WarsmashConstants.SIMULATION_STEP_TIME * simulation.getCheatBuildSpeed())
					/ buildTime) * (targetUnit.getMaximumLife() * (1.0f - WarsmashConstants.BUILDING_CONSTRUCT_START_LIFE));
			targetUnit.setLife(simulation, Math.min(targetUnit.getLife() + healthGain, targetUnit.getMaximumLife()));
		}
		else {
			targetUnit.advanceConstruction(simulation, WarsmashConstants.SIMULATION_STEP_TIME
					* humanAbility().getPowerBuildTimeRatio() * simulation.getCheatBuildSpeed(), speed);
			targetUnit.setLife(simulation, Math.min(
					targetUnit.getLife() + (this.hpPerUpdate * simulation.getCheatBuildSpeed()),
					targetUnit.getMaximumLife()));
		}
		if (targetUnit.getConstructionProgress() >= buildTime) {
			// Measured on 1.29: the worker still holds the repair order while the building's finish events run.
			this.built = true;
		}
		return this.built;
	}

	@Override
	protected CBehavior update(final CSimulation simulation, final boolean withinFacingWindow) {
		if (this.built) {
			return this.unit.pollNextOrderBehavior(simulation);
		}
		if (this.startsOwnBuilding) {
			this.startsOwnBuilding = false;
			this.ownBuildingTold = true;
			if (isTakenFromStart(simulation, JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL)
					|| isTakenFromStart(simulation, JassGameEventsWar3.EVENT_UNIT_SPELL_CAST)
					|| isTakenFromStart(simulation, JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT)) {
				return this.unit.getCurrentBehavior();
			}
		}
		return super.update(simulation, withinFacingWindow);
	}

	@Override
	public CBehavior reset(final CSimulation game, final CWidget target, final boolean autoOrder) {
		this.startsOwnBuilding = false;
		endOwnBuilding(game, false);
		this.built = false;
		return super.reset(game, target, autoOrder);
	}

	/** Measured: the work on a building of its own is a cast of the repair ability, with all five spell events. */
	@Override
	public void workAtOnce() {
		this.startsOwnBuilding = true;
		super.workAtOnce();
	}

	/** Whether a script took the worker off its building in that event. */
	private boolean isTakenFromStart(final CSimulation simulation, final JassGameEventsWar3 event) {
		this.unit.fireSpellEvents(simulation, event, getAbility(), this.target);
		return !this.ownBuildingTold || (this.unit.getCurrentBehavior() != this) || this.unit.isDead();
	}

	private void endOwnBuilding(final CSimulation simulation, final boolean finished) {
		if (this.ownBuildingTold) {
			this.ownBuildingTold = false;
			if (finished) {
				this.unit.fireSpellEvents(simulation, JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, getAbility(),
						this.target);
			}
			this.unit.fireSpellEvents(simulation, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST, getAbility(),
					this.target);
		}
	}

	@Override
	public void end(final CSimulation game, final boolean interrupted) {
		this.startsOwnBuilding = false;
		final CUnit building = this.target.visit(AbilityTargetVisitor.UNIT);
		final boolean finished = !interrupted && (building != null) && !building.isDead()
				&& (this.built || !building.isConstructing());
		super.end(game, interrupted);
		endOwnBuilding(game, finished);
	}

	@Override
	protected void joinWork() {
		if (this.target instanceof CUnit) {
			final CUnit taru = (CUnit) this.target;
			if (isPowerBuildable(taru)) {
				if (taru.getWorker() == null) {
					taru.setWorker(this.unit, false);
				}
				else {
					taru.addPowerWorker();
				}
			}
		}
	}

	@Override
	protected void leaveWork() {
		this.built = false;
		if (this.target instanceof CUnit) {
			final CUnit taru = (CUnit) this.target;
			if (isPowerBuildable(taru)) {
				if (taru.getWorker() == this.unit) {
					taru.setWorker(null, false);
				}
				else {
					taru.removePowerWorker();
				}
			}
		}
	}
}
