package com.etheller.warsmash.parsers.jass.triggers;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.scope.trigger.TriggerBooleanExpression;
import com.etheller.interpreter.ast.util.AllocatedHandle;

/**
 * One condition of a trigger. The trigger holds it and not its expression, which other conditions may share: one that
 * was removed already takes none of those away.
 */
public class TriggerCondition extends AllocatedHandle implements TriggerBooleanExpression {
	private final TriggerBooleanExpression boolexpr;
	private final Trigger trigger;
	private final int conditionIndex;
	/** False for one from an older save, whose trigger holds the expression itself. */
	private final boolean heldByTrigger;

	public TriggerCondition(final TriggerBooleanExpression boolexpr, final Trigger trigger, final int index) {
		this.boolexpr = boolexpr;
		this.trigger = trigger;
		this.conditionIndex = index;
		this.heldByTrigger = true;
	}

	@Override
	public boolean evaluate(final GlobalScope globalScope, final TriggerExecutionScope triggerScope) {
		// A null boolexpr evaluates false.
		return (this.boolexpr != null) && this.boolexpr.evaluate(globalScope, triggerScope);
	}

	/** What stands for it in the trigger's list. */
	public TriggerBooleanExpression getEntry() {
		return this.heldByTrigger ? this : this.boolexpr;
	}

	public TriggerBooleanExpression getBoolexpr() {
		return this.boolexpr;
	}

	public Trigger getTrigger() {
		return this.trigger;
	}

	public int getConditionIndex() {
		return this.conditionIndex;
	}
}
