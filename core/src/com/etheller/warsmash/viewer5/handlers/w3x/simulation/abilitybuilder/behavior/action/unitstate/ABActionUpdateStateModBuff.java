
package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unitstate;

import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.longcallbacks.ABLongCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.statemodcallbacks.ABStateModBuffCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABUnitCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;

public class ABActionUpdateStateModBuff implements ABAction {

	private ABStateModBuffCallback buff;
	private ABLongCallback value;
	private ABUnitCallback targetUnit;

	@Override
	public void runAction(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		final StateModBuff buffObj = this.buff.callback(game, caster, localStore, castId);
		final long newValue = this.value.callback(game, caster, localStore, castId);
		if (newValue == buffObj.getValue()) {
			return;
		}
		buffObj.setValue(newValue);
		if (this.targetUnit != null) {
			this.targetUnit.callback(game, caster, localStore, castId).computeUnitState(game, buffObj.getBuffType());
		}
	}

}