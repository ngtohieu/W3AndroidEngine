package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unit;

import java.util.List;
import java.util.Map;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.booleancallbacks.ABBooleanCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.idcallbacks.ABIDCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABUnitCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.handler.TransformationHandler;

public class ABActionTransformedUnitAbilityRemove implements ABAction {

	private ABUnitCallback unit;
	private ABIDCallback baseUnitId;
	private ABIDCallback alternateUnitId;

	private ABBooleanCallback keepRatios;

	private ABBooleanCallback permanent;

	private List<ABAction> onUntransformActions;

	@Override
	public void runAction(CSimulation game, CUnit caster, Map<String, Object> localStore, final int castId) {
		boolean perm = false;
		if (permanent != null) {
			perm = permanent.callback(game, caster, localStore, castId);
		}
		if (!perm) {
			CUnit u1 = caster;
			if (unit != null) {
				u1 = unit.callback(game, caster, localStore, castId);
			}
			War3ID baseId = baseUnitId.callback(game, caster, localStore, castId);
			War3ID altId = alternateUnitId.callback(game, caster, localStore, castId);
			AbilityBuilderAbility abil = (AbilityBuilderAbility) localStore.get(ABLocalStoreKeys.ABILITY);

			if (TransformationHandler.dropBonuses(game, localStore, u1, this.onUntransformActions, castId)) {
				TransformationHandler.dropTimedForm(game, u1, abil);
				return;
			}
			TransformationHandler.dropHeightChange(game, localStore, u1);
			if (baseId == null || altId == null) {
				return;
			}

			if (!altId.equals(u1.getTypeId())) {
				if (!baseId.equals(u1.getTypeId())) {
					// Something else has given the unit in the form another type.
					runUntransformActions(game, u1, localStore, castId);
					TransformationHandler.dropTimedForm(game, u1, abil);
				}
				return;
			}

			boolean isKeepRatios = true;
			if (keepRatios != null) {
				isKeepRatios = keepRatios.callback(game, caster, localStore, castId);
			}
			CUnitType baseType = game.getUnitData().getUnitType(baseId);
			if (baseType == null) {
				// Nothing to turn back into.
				return;
			}

			runUntransformActions(game, u1, localStore, castId);
			TransformationHandler.setUnitID(game, localStore, u1, baseType, isKeepRatios, perm, null, abil, true);
			TransformationHandler.dropTimedForm(game, u1, abil);
		}
	}

	private void runUntransformActions(final CSimulation game, final CUnit unit, final Map<String, Object> localStore,
			final int castId) {
		if (this.onUntransformActions != null) {
			for (final ABAction action : this.onUntransformActions) {
				action.runAction(game, unit, localStore, castId);
			}
		}
	}

}
