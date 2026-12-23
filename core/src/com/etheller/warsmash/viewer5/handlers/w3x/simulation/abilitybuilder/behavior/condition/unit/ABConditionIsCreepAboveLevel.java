package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.condition.unit;

import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.integercallbacks.ABIntegerCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABUnitCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCondition;

/** Whether the unit is a creep of a higher level than the given one; a level of zero sets no limit. */
public class ABConditionIsCreepAboveLevel extends ABCondition {

	private ABUnitCallback unit;
	private ABIntegerCallback level;

	@Override
	public Boolean callback(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		final CUnit theUnit = this.unit.callback(game, caster, localStore, castId);
		if (theUnit == null) {
			// cast at something that is no unit
			return false;
		}
		final int highest = this.level.callback(game, caster, localStore, castId);
		return (highest > 0) && game.isNeutralAggressive(theUnit.getPlayerIndex())
				&& (theUnit.getUnitType().getLevel() > highest);
	}

}
