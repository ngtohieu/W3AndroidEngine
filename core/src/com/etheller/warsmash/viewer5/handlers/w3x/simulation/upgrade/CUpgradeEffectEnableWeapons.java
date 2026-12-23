package com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

public class CUpgradeEffectEnableWeapons implements CUpgradeEffect {
	private final int attackBits;
	/** All units with the upgrade share it. */
	private final StateModBuff enablingBuff;

	public CUpgradeEffectEnableWeapons(final int attackBits) {
		this.attackBits = attackBits;
		this.enablingBuff = new StateModBuff(StateModBuffType.ENABLE_ATTACK, attackBits);
	}

	@Override
	public void apply(final CSimulation simulation, final CUnit unit, final int level) {
		if (this.attackBits == 0) {
			return;
		}
		unit.addStateModBuff(this.enablingBuff);
		unit.computeUnitState(simulation, StateModBuffType.ENABLE_ATTACK);
	}

	@Override
	public void unapply(final CSimulation simulation, final CUnit unit, final int level) {
		if (this.attackBits == 0) {
			return;
		}
		unit.removeStateModBuffOrAlike(this.enablingBuff);
		unit.computeUnitState(simulation, StateModBuffType.ENABLE_ATTACK);
	}
}
