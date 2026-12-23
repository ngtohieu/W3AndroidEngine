package com.etheller.warsmash.parsers.jass;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.TriggerBooleanExpression;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/**
 * The filter of one enumeration of units. The units are asked one after the other, so they share what the filter can
 * read of the event the enumeration is in, which has room for every kind of event.
 */
final class UnitFilter {
	private final TriggerBooleanExpression filter;
	private final GlobalScope globalScope;
	private final TriggerExecutionScope triggerScope;
	private CommonTriggerExecutionScope filterScope;

	/** @param filter null to accept every unit */
	UnitFilter(final TriggerBooleanExpression filter, final GlobalScope globalScope,
			final TriggerExecutionScope triggerScope) {
		this.filter = filter;
		this.globalScope = globalScope;
		this.triggerScope = triggerScope;
	}

	boolean accepts(final CUnit unit) {
		if (this.filter == null) {
			return true;
		}
		this.filterScope = CommonTriggerExecutionScope.nextFilterScope(this.filterScope, this.triggerScope, unit);
		return this.filter.evaluate(this.globalScope, this.filterScope);
	}
}
