package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unit;

import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.idcallbacks.ABCallbackGetUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.idcallbacks.ABIDCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.integercallbacks.ABIntegerCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABUnitCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;

public class ABActionSetSpeed implements ABAction {

	private ABUnitCallback unit;
	/** Left out: the unit gets back the speed it had before the form. */
	private ABIntegerCallback value;
	/** A form that keeps the unit's own type but moves like another (Polymorph): the other type's minimum speed holds. */
	private ABIDCallback minSpeedOfType;

	@Override
	public void runAction(CSimulation game, CUnit caster, Map<String, Object> localStore, final int castId) {
		final CUnit targetUnit = this.unit.callback(game, caster, localStore, castId);
		boolean hasForm = true;
		if (this.minSpeedOfType != null) {
			final CUnitType formType = game.getUnitData()
					.getUnitType(this.minSpeedOfType.callback(game, caster, localStore, castId));
			// a map may name a type that is none: the unit keeps its own speed
			hasForm = formType != null;
			if (hasForm) {
				float minSpeed = formType.getMinSpeed();
				if (minSpeed == 0) {
					minSpeed = formType.isBuilding() ? game.getGameplayConstants().getMinBldgSpeed()
							: game.getGameplayConstants().getMinUnitSpeed();
				}
				targetUnit.setMinSpeed(minSpeed);
			}
		}
		// The end action a save from before the unit's own speed was kept holds still has a value: the unit's own type's.
		if ((this.value == null) || (this.minSpeedOfType instanceof ABCallbackGetUnitType)) {
			targetUnit.endFormSpeed();
		}
		else if (this.minSpeedOfType != null) {
			targetUnit.startFormSpeed(
					hasForm ? this.value.callback(game, caster, localStore, castId) : targetUnit.getBaseSpeed());
		}
		else {
			targetUnit.setSpeed(this.value.callback(game, caster, localStore, castId));
		}
	}

}
