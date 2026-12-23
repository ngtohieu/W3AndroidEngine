package com.etheller.interpreter.ast.scope;

import com.etheller.interpreter.ast.scope.trigger.Trigger;

public class TriggerExecutionScope {
	public static final TriggerExecutionScope EMPTY = new TriggerExecutionScope(null);

	private final Trigger triggeringTrigger;

	public TriggerExecutionScope(final Trigger triggeringTrigger) {
		this.triggeringTrigger = triggeringTrigger;
	}

	public Trigger getTriggeringTrigger() {
		return this.triggeringTrigger;
	}

	/**
	 * Said for whatever holds the scope for longer than the call it was given for (a thread, a command that runs
	 * later): what the scope says must stay as it is.
	 */
	public void keep() {
	}

}
