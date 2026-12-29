package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

public class CBuffSlow extends CBuffTimed {

	private final NonStackingStatBuff attackSpeedDebuff;
	private final NonStackingStatBuff moveSpeedDebuff;

	public CBuffSlow(final int handleId, final War3ID alias, final float duration, final float attackSpeedReductionPercent, final float moveSpeedReductionPercent) {
		super(handleId, alias, alias, duration);
		// One key with the other slows (1.29): the strongest of them counts, they do not add up.
		this.attackSpeedDebuff = new NonStackingStatBuff(NonStackingStatBuffType.ATKSPD, "genericSlow",
				-attackSpeedReductionPercent);
		this.moveSpeedDebuff = new NonStackingStatBuff(NonStackingStatBuffType.MVSPDPCT, "genericSlow",
				-moveSpeedReductionPercent);
	}

	@Override
	public void onDeath(CSimulation game, CUnit cUnit) {
		super.onDeath(game, cUnit);
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		unit.addNonStackingStatBuff(game, this.attackSpeedDebuff);
		unit.addNonStackingStatBuff(game, this.moveSpeedDebuff);
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		unit.removeNonStackingStatBuff(game, this.attackSpeedDebuff);
		unit.removeNonStackingStatBuff(game, this.moveSpeedDebuff);
	}

	@Override
	public boolean isTimedLifeBar() {
		return false;
	}
	
	@Override
	public boolean isPositive() {
		return false;
	}

	@Override
	public boolean isDispellable() {
		return true;
	}

	@Override
	public boolean isMagic() {
		return true;
	}

	/** Measured on 1.29: the slow of Frost Nova is neither magic nor auto dispel to scripts. */
	@Override
	public boolean isCountedAsMagic() {
		return false;
	}

	@Override
	public boolean isAutoDispelled() {
		return false;
	}
}
