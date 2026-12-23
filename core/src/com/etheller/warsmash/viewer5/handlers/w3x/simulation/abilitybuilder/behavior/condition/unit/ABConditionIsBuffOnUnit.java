package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.condition.unit;

import java.util.Map;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.buffcallbacks.ABBuffCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABUnitCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCondition;

/** True when the unit carries this very buff, not only one like it: a stronger one may have kept it off the unit. */
public class ABConditionIsBuffOnUnit extends ABCondition {

	private ABUnitCallback unit;
	private ABBuffCallback buff;

	@Override
	public Boolean callback(CSimulation game, CUnit caster, Map<String, Object> localStore, final int castId) {
		final CUnit theUnit = unit.callback(game, caster, localStore, castId);
		final CBuff theBuff = buff.callback(game, caster, localStore, castId);
		if (theUnit != null) {
			for (CAbility ability : theUnit.getAbilities()) {
				if (ability == theBuff) {
					return true;
				}
			}
		}
		return false;
	}

}
