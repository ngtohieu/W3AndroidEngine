package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.jass;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import com.etheller.interpreter.ast.execution.ScriptWatch;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.trigger.TriggerBooleanExpression;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCondition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.AskedScriptLog;

public class ABConditionJass extends ABCondition {
	private final TriggerBooleanExpression boolExpr;

	public ABConditionJass(final TriggerBooleanExpression boolExpr) {
		this.boolExpr = boolExpr;
	}

	@Override
	public Boolean callback(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		final GlobalScope globalScope = game.getGlobalScope();
		final AskedScriptLog log = game.getAskedScriptLog();
		if (log == null) {
			return this.boolExpr.evaluate(globalScope,
					CommonTriggerExecutionScope.abilityBuilder(caster, localStore, castId));
		}
		final ScriptWatch before = log.asked(globalScope);
		try {
			return this.boolExpr.evaluate(globalScope,
					CommonTriggerExecutionScope.abilityBuilder(caster, localStore, castId));
		}
		finally {
			log.answered(globalScope, before);
		}
	}

	public static List<ABCondition> wrap(final TriggerBooleanExpression jassFunction) {
		if (jassFunction == null) {
			return Collections.emptyList();
		}
		else {
			return Arrays.asList(new ABConditionJass(jassFunction));
		}
	}

}
