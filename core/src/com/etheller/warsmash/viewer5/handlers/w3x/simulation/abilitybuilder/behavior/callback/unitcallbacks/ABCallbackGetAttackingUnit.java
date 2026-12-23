package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks;

import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABInstanceKey;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;

public class ABCallbackGetAttackingUnit extends ABUnitCallback {
	@SavedTransient
	private transient ABInstanceKey key;

	@Override
	public CUnit callback(CSimulation game, CUnit caster, Map<String, Object> localStore, final int castId) {
		final ABInstanceKey key = ABInstanceKey.of(this.key, ABLocalStoreKeys.ATTACKINGUNIT, castId);
		this.key = key;
		return (CUnit) localStore.get(key.toString());
	}

}
