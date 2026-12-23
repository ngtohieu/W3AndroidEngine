package com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade;

import java.util.HashMap;
import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

public class CUpgradeEffectAttackSpeed implements CUpgradeEffect {
	private final float base;
	private final float mod;

	private final String stackingKey;
	/** One buff for each level: units of players at different levels hold them at the same time. */
	private final Map<Integer, NonStackingStatBuff> levelToBuff = new HashMap<>();

	public CUpgradeEffectAttackSpeed(final float base, final float mod, final String stackingKey) {
		this.base = base;
		this.mod = mod;
		this.stackingKey = stackingKey;
	}

	private NonStackingStatBuff getBuff(final int level) {
		NonStackingStatBuff levelBuff = this.levelToBuff.get(level);
		if (levelBuff == null) {
			levelBuff = new NonStackingStatBuff(NonStackingStatBuffType.ATKSPD, this.stackingKey,
					base + mod * level);
			this.levelToBuff.put(level, levelBuff);
		}
		return levelBuff;
	}

	@Override
	public void apply(final CSimulation simulation, final CUnit unit, final int level) {
		unit.addNonStackingStatBuff(simulation, getBuff(level));
		unit.notifyAttacksChanged(); // rebuild <min> - <max> ui for selected unit maybe
	}

	@Override
	public void unapply(final CSimulation simulation, final CUnit unit, final int level) {
		unit.removeNonStackingStatBuffOrAlike(simulation, getBuff(level));
		unit.notifyAttacksChanged(); // rebuild <min> - <max> ui for selected unit maybe
	}
}
