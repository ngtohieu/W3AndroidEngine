package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.locationcallbacks;

import java.util.Map;

import com.etheller.warsmash.parsers.jass.JassTextGenerator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABUnitCallback;

/** The place of a unit, null without one: a map may name a type that is none, and then the cast has made no unit. */
public class ABCallbackGetUnitLocation extends ABLocationCallback {

	private ABUnitCallback unit;

	@Override
	public AbilityPointTarget callback(CSimulation game, CUnit caster, Map<String, Object> localStore,
			final int castId) {
		final CUnit theUnit = this.unit.callback(game, caster, localStore, castId);

		return theUnit == null ? null : new AbilityPointTarget(theUnit.getX(), theUnit.getY());
	}

	@Override
	public String generateJassEquivalent(JassTextGenerator jassTextGenerator) {
		return "GetUnitLoc(" + this.unit.generateJassEquivalent(jassTextGenerator) + ")";
	}

}
