package com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.etheller.interpreter.ast.util.EventLists;
import com.etheller.interpreter.ast.debug.JassException;
import com.etheller.interpreter.ast.execution.CapturingThreadPool;
import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.util.CAllocatedHandle;
import com.etheller.interpreter.ast.util.GoneFromGame;
import com.etheller.interpreter.ast.util.CExtensibleHandle;
import com.etheller.interpreter.ast.util.HandleWait;
import com.etheller.interpreter.ast.value.CodeJassValue;
import com.etheller.interpreter.ast.value.StructJassValue;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;

public class CTimerJass extends CTimerJassBase implements CExtensibleHandle, CAllocatedHandle, GoneFromGame {
	private int handleId;
	private boolean handleReleased;
	private boolean handleIdKept;
	private int referenceCount;
	private HandleWait handleWait;
	private StructJassValue structJassValue;
	private CodeJassValue handlerFunc;
	private final List<Trigger> eventTriggers = new ArrayList<>();
	// What the callback and the triggers of the timer are told is the same at each expiry, until a script changes it.
	@SavedTransient
	private transient CommonTriggerExecutionScope handlerScope;
	@SavedTransient
	private transient CommonTriggerExecutionScope eventScope;

	public CTimerJass(final int handleId) {
		this.handleId = handleId;
	}

	@Override
	public StructJassValue getStructValue() {
		return this.structJassValue;
	}

	@Override
	public void setStructValue(final StructJassValue value) {
		this.structJassValue = value;
	}

	@Override
	public void setHandlerFunc(final CodeJassValue handlerFunc) {
		this.handlerFunc = handlerFunc;
	}

	@Override
	public Object getHandlerKey() {
		return this.handlerFunc == null ? null : this.handlerFunc.getBoolExprKey();
	}

	@Override
	protected boolean firesAgainAfterResume() {
		return this.handlerFunc != null;
	}

	@Override
	public void onFire(final CSimulation simulation) {
		// Snapshotting these values at the top... This is leaky and later I should make
		// a better solution, but I was having a problem with bj_stockUpdateTimer where
		// it would
		// modify its own state while firing, and I put this in as an ideological
		// safeguard so that
		// the handler func cannot append more triggers to ourself or change our
		// behavior when we
		// are only halfway done firing.
		final CodeJassValue handlerFunc = this.handlerFunc;
		final Iterable<Trigger> eventTriggers = this.eventTriggers.isEmpty() ? Collections.<Trigger>emptyList()
				: EventLists.firing(this.eventTriggers);
		final GlobalScope globalScope = simulation.getGlobalScope();
		// 1.29: the expire-event triggers run before the timer's own callback.
		for (final Trigger trigger : eventTriggers) {
			final CommonTriggerExecutionScope executionScope = eventScope(trigger);
			globalScope.queueTrigger(null, null, trigger, executionScope, executionScope);
		}
		try {
			if (handlerFunc != null) {
				final CapturingThreadPool threads = globalScope.getCapturingThreads();
				final JassThread timerThread = threads.take(globalScope, handlerFunc, handlerScope());
				timerThread.setSleepEndsThread(true);
				if (PerfStats.ENABLED) {
					final long start = globalScope.getSlowCallbackLog().start();
					globalScope.runThreadUntilSleep(timerThread);
					globalScope.getSlowCallbackLog().end(start, handlerFunc, globalScope.getInstructions());
				}
				else {
					globalScope.runThreadUntilSleep(timerThread);
				}
				threads.give(timerThread);
			}
		}
		catch (final Exception e) {
			throw new JassException(globalScope, "Exception during jass timer fire", e);
		}
	}

	private CommonTriggerExecutionScope handlerScope() {
		this.handlerScope = CommonTriggerExecutionScope.nextExpiringTimer(this.handlerScope, this);
		return this.handlerScope;
	}

	private CommonTriggerExecutionScope eventScope(final Trigger trigger) {
		if ((this.eventScope != null) && (this.eventScope.getTriggeringTrigger() == trigger)
				&& !this.eventScope.isChanged()) {
			return this.eventScope;
		}
		final CommonTriggerExecutionScope scope = CommonTriggerExecutionScope.expiringTimer(trigger, this);
		if (isRepeats()) {
			this.eventScope = scope;
		}
		return scope;
	}

	@Override
	public void addEvent(final Trigger trigger) {
		this.eventTriggers.add(trigger);
	}

	@Override
	public void removeEvent(final Trigger trigger) {
		this.eventTriggers.remove(trigger);
	}

	@Override
	public int getHandleId() {
		return this.handleId;
	}

	@Override
	public void setHandleId(final int handleId) {
		this.handleId = handleId;
	}

	@Override
	public boolean releaseHandle() {
		if (this.handleReleased) {
			return false;
		}
		this.handleReleased = true;
		return true;
	}

	@Override
	public boolean isHandleReleased() {
		return this.handleReleased;
	}

	@Override
	public boolean isGoneFromGame() {
		return this.handleReleased;
	}

	@Override
	public void keepHandleId() {
		this.handleIdKept = true;
	}

	@Override
	public boolean isHandleIdKept() {
		return this.handleIdKept;
	}

	@Override
	public int changeReferenceCount(final int delta) {
		this.referenceCount += delta;
		return this.referenceCount;
	}

	@Override
	public int getReferenceCount() {
		return this.referenceCount;
	}

	@Override
	public void setHandleWait(final HandleWait wait) {
		this.handleWait = wait;
	}

	@Override
	public HandleWait getHandleWait() {
		return this.handleWait;
	}

}
