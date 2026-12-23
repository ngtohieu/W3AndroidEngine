package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action;

import java.util.Map;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.booleancallbacks.ABBooleanCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.stringcallbacks.ABStringCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;

public class ABActionDeleteStoredKey implements ABAction {

	private ABStringCallback key;
	private ABBooleanCallback instanceValue;
	
	@Override
	public void runAction(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		final String theKey = this.key.callback(game, caster, localStore, castId);
		if ((this.instanceValue == null) || this.instanceValue.callback(game, caster, localStore, castId)) {
			localStore.remove(ABLocalStoreKeys.combineUserInstanceKey(theKey, castId));
		}
		else {
			localStore.remove(ABLocalStoreKeys.combineUserKey(theKey, castId));
		}
	}
}
