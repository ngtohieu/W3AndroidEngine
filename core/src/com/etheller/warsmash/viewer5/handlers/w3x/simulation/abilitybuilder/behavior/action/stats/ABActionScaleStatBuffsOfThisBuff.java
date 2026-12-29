package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.stats;

import java.util.Map;

import com.etheller.warsmash.parsers.jass.JassTextGenerator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.floatcallbacks.ABFloatCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABTimedBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABSingleAction;

/** For the tick actions of a buff: its bonuses and maluses become the given part of what they are. */
public class ABActionScaleStatBuffsOfThisBuff implements ABSingleAction {

	private ABFloatCallback factor;

	@Override
	public void runAction(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		((ABTimedBuff) localStore.get(ABLocalStoreKeys.BUFF)).scaleStatBuffs(game, caster,
				this.factor.callback(game, caster, localStore, castId));
	}

	@Override
	public String generateJassEquivalent(final JassTextGenerator jassTextGenerator) {
		return "ScaleStatBuffsOfThisBuffAU(" + jassTextGenerator.getTriggerLocalStore() + ", "
				+ this.factor.generateJassEquivalent(jassTextGenerator) + ")";
	}
}
