package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.structural;

import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.booleancallbacks.ABBooleanCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.stringcallbacks.ABStringCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;

/** Forgets a value of storeValueLocally that nothing reads any more. */
public class ABActionDeleteStoredValue implements ABAction {

	private ABStringCallback key;
	private ABBooleanCallback instanceValue;

	@Override
	public void runAction(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		localStore.remove(getStoreKey(game, caster, localStore, castId));
	}

	public String getStoreKey(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		final String theKey = this.key.callback(game, caster, localStore, castId);
		if ((this.instanceValue == null) || this.instanceValue.callback(game, caster, localStore, castId)) {
			return ABLocalStoreKeys.combineUserInstanceKey(theKey, castId);
		}
		return ABLocalStoreKeys.combineUserKey(theKey, castId);
	}
}
