package com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.scope.variableevent.CLimitOp;
import com.etheller.interpreter.ast.scope.variableevent.VariableEvent;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;

/** The event of a script variable, whose trigger can tell which event it runs for. */
public class CVariableEvent extends VariableEvent {
	public CVariableEvent(final Trigger trigger, final CLimitOp limitOp, final double doubleValue) {
		super(trigger, limitOp, doubleValue);
	}

	@Override
	public void fire(final GlobalScope globalScope) {
		final CommonTriggerExecutionScope scope = CommonTriggerExecutionScope
				.gameEventScope(JassGameEventsWar3.EVENT_GAME_VARIABLE_LIMIT, getTrigger());
		globalScope.queueTrigger(null, null, getTrigger(), scope, scope);
	}
}
