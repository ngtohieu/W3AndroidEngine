package com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;

public class CTimerNativeEvent extends CTimer {
	private final GlobalScope jassGlobalScope;
	private final Trigger trigger;
	// The same at each expiry of a periodic event and only read.
	@SavedTransient
	private transient CommonTriggerExecutionScope triggerScope;

	public CTimerNativeEvent(final GlobalScope jassGlobalScope, final Trigger trigger) {
		this.jassGlobalScope = jassGlobalScope;
		this.trigger = trigger;
	}

	@Override
	public void onFire(final CSimulation simulation) {
		CommonTriggerExecutionScope triggerScope = this.triggerScope;
		if ((triggerScope == null) || triggerScope.isChanged()) {
			triggerScope = CommonTriggerExecutionScope.timerEventScope(this.trigger);
			if (isRepeats()) {
				this.triggerScope = triggerScope;
			}
		}
		this.jassGlobalScope.queueTrigger(null, null, this.trigger, triggerScope, triggerScope);
	}

	@Override
	protected boolean isExactTiming() {
		return true;
	}

}
