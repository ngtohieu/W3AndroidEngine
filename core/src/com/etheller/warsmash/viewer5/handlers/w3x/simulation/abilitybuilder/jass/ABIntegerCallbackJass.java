package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.jass;

import java.util.Map;

import com.etheller.interpreter.ast.scope.trigger.TriggerIntegerExpression;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.integercallbacks.ABIntegerCallback;

public class ABIntegerCallbackJass extends ABIntegerCallback {
	private final TriggerIntegerExpression intExpr;

	public ABIntegerCallbackJass(final TriggerIntegerExpression intExpr) {
		this.intExpr = intExpr;
	}

	@Override
	public Integer callback(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		return this.intExpr.evaluate(game.getGlobalScope(),
				CommonTriggerExecutionScope.abilityBuilder(caster, localStore, castId));
	}

}
