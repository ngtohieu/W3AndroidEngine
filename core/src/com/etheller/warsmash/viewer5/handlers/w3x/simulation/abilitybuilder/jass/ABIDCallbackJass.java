package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.jass;

import java.util.Map;

import com.etheller.interpreter.ast.scope.trigger.TriggerIntegerExpression;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.idcallbacks.ABIDCallback;

public class ABIDCallbackJass extends ABIDCallback {
	private final TriggerIntegerExpression intExpr;

	public ABIDCallbackJass(final TriggerIntegerExpression intExpr) {
		this.intExpr = intExpr;
	}

	@Override
	public War3ID callback(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		return new War3ID(this.intExpr.evaluate(game.getGlobalScope(),
				CommonTriggerExecutionScope.abilityBuilder(caster, localStore, castId)));
	}

}
