package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.jass;

import java.util.Map;

import com.etheller.interpreter.ast.scope.trigger.TriggerBooleanExpression;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.booleancallbacks.ABBooleanCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;

/**
 * An ability asks some of its yes or no settings (instant cast, castless) without handing over the game; the local
 * store of an ability on a unit has it.
 */
public class ABBooleanCallbackJass extends ABBooleanCallback {
	private final TriggerBooleanExpression boolExpr;

	public ABBooleanCallbackJass(final TriggerBooleanExpression boolExpr) {
		this.boolExpr = boolExpr;
	}

	@Override
	public Boolean callback(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		final CSimulation simulation = game != null ? game : (CSimulation) localStore.get(ABLocalStoreKeys.GAME);
		return this.boolExpr.evaluate(simulation.getGlobalScope(),
				CommonTriggerExecutionScope.abilityBuilder(caster, localStore, castId));
	}

}
