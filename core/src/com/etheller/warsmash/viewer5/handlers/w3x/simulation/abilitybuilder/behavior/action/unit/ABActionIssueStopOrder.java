package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unit;

import java.util.Map;

import com.etheller.warsmash.parsers.jass.JassTextGenerator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.CBehaviorAbilityBuilderBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABUnitCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABSingleAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;

public class ABActionIssueStopOrder implements ABSingleAction {

	private ABUnitCallback unit;

	@Override
	public void runAction(CSimulation game, CUnit caster, Map<String, Object> localStore, final int castId) {
		final CUnit targetUnit = this.unit.callback(game, caster, localStore, castId);
		if (!targetUnit.isDead() && isOnItsWayTo(targetUnit, caster)) {
			targetUnit.performDefaultBehavior(game);
		}
	}

	/** A partner that has gone on to its next order meanwhile is left alone. */
	private static boolean isOnItsWayTo(final CUnit partner, final CUnit caster) {
		CBehavior behavior = partner.getCurrentBehavior();
		if ((behavior != null) && (behavior == partner.getMoveBehavior())) {
			behavior = partner.getMoveBehavior().getRangedBehavior();
		}
		return (behavior instanceof CBehaviorAbilityBuilderBase)
				&& (((CBehaviorAbilityBuilderBase) behavior).getTarget() == caster);
	}

	@Override
	public String generateJassEquivalent(JassTextGenerator jassTextGenerator) {
		return "DoStopOrder(" + this.unit.generateJassEquivalent(jassTextGenerator) + ")";
	}

}
