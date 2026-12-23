package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.condition.unit;

import java.util.Map;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.idcallbacks.ABIDCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABUnitCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCondition;

/** True when the unit carries the buff and another unit than the caster put it there. */
public class ABConditionDoesUnitHaveBuffOfOtherCaster extends ABCondition {

	private ABUnitCallback unit;
	private ABIDCallback id;

	@Override
	public Boolean callback(CSimulation game, CUnit caster, Map<String, Object> localStore, final int castId) {
		final CUnit theUnit = unit.callback(game, caster, localStore, castId);
		final War3ID buffId = id.callback(game, caster, localStore, castId);
		if ((theUnit != null) && (buffId != null)) {
			for (CAbility ability : theUnit.getAbilities()) {
				if (ability instanceof CBuff) {
					if (buffId.equals(((CBuff) ability).getAlias())
							&& (((CBuff) ability).getSourceUnit() != caster)) {
						return true;
					}
				}
			}
		}
		return false;
	}

}
