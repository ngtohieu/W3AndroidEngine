package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.structural;

import java.util.List;
import java.util.Map;

import com.etheller.warsmash.parsers.jass.JassTextGenerator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.booleancallbacks.ABBooleanCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.stringcallbacks.ABStringCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABSingleAction;

public class ABActionRunSubroutine implements ABSingleAction {

	private ABStringCallback name;
	private ABBooleanCallback instanceValue;

	/** What the subroutine of this name does now, null when there is none. */
	@SuppressWarnings("unchecked")
	public List<ABAction> getActions(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		final String key = this.name.callback(game, caster, localStore, castId);
		if ((this.instanceValue == null) || this.instanceValue.callback(game, caster, localStore, castId)) {
			return (List<ABAction>) localStore.get(ABLocalStoreKeys.combineSubroutineInstanceKey(key, castId));
		}
		return (List<ABAction>) localStore.get(ABLocalStoreKeys.combineSubroutineKey(key, castId));
	}

	@Override
	public void runAction(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		final List<ABAction> actions = getActions(game, caster, localStore, castId);
		if (actions != null) {
			for (final ABAction action : actions) {
				action.runAction(game, caster, localStore, castId);
			}
		}
	}

	@Override
	public String generateJassEquivalent(JassTextGenerator jassTextGenerator) {
		String instanceValueExpression = "true";
		if (this.instanceValue != null) {
			instanceValueExpression = this.instanceValue.generateJassEquivalent(jassTextGenerator);
		}

		return "RunSubroutineAU(" + jassTextGenerator.getCaster() + ", " + jassTextGenerator.getTriggerLocalStore()
				+ ", " + jassTextGenerator.getCastId() + ", " + this.name.generateJassEquivalent(jassTextGenerator)
				+ ", " + instanceValueExpression + ")";
	}

}
