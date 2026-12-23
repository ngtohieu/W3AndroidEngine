package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build;

import java.util.EnumSet;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.AbstractCBehaviorRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.CBehaviorHumanRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Repair that also helps build (power build) a building another Peasant is building. */
public class CAbilityHumanRepair extends AbstractCAbilityRepair {
	private float powerBuildCostRatio;
	private float powerBuildTimeRatio;

	public CAbilityHumanRepair(final int handleId, final War3ID code, final War3ID alias,
			final EnumSet<CTargetType> targetsAllowed, final float navalRangeBonus, final float powerBuildCostRatio,
			final float powerBuildTimeRatio, final float repairCostRatio, final float repairTimeRatio,
			final float castRange) {
		super(handleId, code, alias, targetsAllowed, navalRangeBonus, repairCostRatio, repairTimeRatio, castRange);
		this.powerBuildCostRatio = powerBuildCostRatio;
		this.powerBuildTimeRatio = powerBuildTimeRatio;
	}

	@Override
	protected AbstractCBehaviorRepair createBehavior(final CUnit unit) {
		return new CBehaviorHumanRepair(unit, this);
	}

	@Override
	protected boolean canHelpToBuild(final CUnit target) {
		return target.isConstructingPaused() && (this.powerBuildTimeRatio != 0);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.repair;
	}

	@Override
	public int getAutoCastOnOrderId() {
		return OrderIds.repairon;
	}

	@Override
	public int getAutoCastOffOrderId() {
		return OrderIds.repairoff;
	}

	public float getPowerBuildCostRatio() {
		return this.powerBuildCostRatio;
	}

	public float getPowerBuildTimeRatio() {
		return this.powerBuildTimeRatio;
	}

	public void setPowerBuildCostRatio(final float powerBuildCostRatio) {
		this.powerBuildCostRatio = powerBuildCostRatio;
	}

	public void setPowerBuildTimeRatio(final float powerBuildTimeRatio) {
		this.powerBuildTimeRatio = powerBuildTimeRatio;
	}
}
