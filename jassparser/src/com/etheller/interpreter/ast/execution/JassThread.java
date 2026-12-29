package com.etheller.interpreter.ast.execution;

import com.etheller.interpreter.ast.execution.instruction.BeginFunctionInstruction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassSettings;
import com.etheller.interpreter.ast.value.CodeJassValue;
import com.etheller.warsmash.util.Log;

public class JassThread {
	private static final int MAX_STACK_LOG = 6;
	public JassStackFrame stackFrame;
	public GlobalScope globalScope;
	public TriggerExecutionScope triggerScope;
	public int instructionPtr;
	public boolean sleeping = false;
	/**
	 * The time the wait that just ended was due, 0 for none. Read by the next wait of the same step's run, so it never
	 * outlives a step and is not saved.
	 */
	public transient double wakeTime;
	/**
	 * Operations since the thread started or last waited, counted as in the original game (see
	 * {@link com.etheller.interpreter.ast.util.JassSettings#OP_LIMIT}).
	 */
	public int opCount;
	public JassThread parent;
	private boolean sleepEndsThread;
	private boolean halted;
	private ThreadContinuation continuation;
	/** For a thread made to run one function to its return value: the frame the function runs in, and its caller. */
	private JassStackFrame callFrame;
	private JassStackFrame baseFrame;

	public JassThread(final JassStackFrame stackFrame, final GlobalScope globalScope,
			final TriggerExecutionScope triggerScope, final int instructionPtr) {
		this.stackFrame = stackFrame;
		this.globalScope = globalScope;
		this.triggerScope = triggerScope;
		if (triggerScope != null) {
			triggerScope.keep();
		}
		this.instructionPtr = instructionPtr;
	}

	/** Marks a thread made by {@code createThreadCapturingReturnValue}, whose two frames can be used again. */
	public void rememberCapturingFrames() {
		this.callFrame = this.stackFrame;
		this.baseFrame = this.stackFrame.stackBase;
	}

	/** Whether the thread ran its function to the return, or its continuation to the end, and holds nothing else. */
	boolean isReusable() {
		return (this.callFrame != null) && (this.instructionPtr == -1) && !this.sleeping && !this.halted
				&& (this.continuation == null)
				&& ((this.stackFrame == this.baseFrame) || (this.stackFrame == this.callFrame))
				&& (this.baseFrame.stackBase == null) && (this.callFrame.stackBase == this.baseFrame);
	}

	/** Back to the state {@code createThreadCapturingReturnValue} makes; the caller then starts the function. */
	void resetForCapturing(final GlobalScope globalScope, final TriggerExecutionScope triggerScope) {
		this.baseFrame.resetForReuse();
		this.callFrame.resetForReuse();
		this.callFrame.stackBase = this.baseFrame;
		this.stackFrame = this.callFrame;
		this.globalScope = globalScope;
		this.triggerScope = triggerScope;
		this.instructionPtr = -1;
		this.sleeping = false;
		this.sleepEndsThread = false;
		this.wakeTime = 0;
		this.opCount = 0;
		this.parent = null;
	}

	/** The trigger action the thread is in, null for a thread that runs none. */
	public CodeJassValue getRunningAction() {
		return null;
	}

	public void setSleeping(final boolean sleeping) {
		this.sleeping = sleeping;
		if (sleeping) {
			this.opCount = 0;
			for (JassStackFrame frame = this.stackFrame; frame != null; frame = frame.stackBase) {
				frame.countLocalStartingValues();
			}
		}
	}

	/**
	 * Counts the instruction's operations and stops the thread when it goes over the limit, as the original game
	 * does: silently, while the game and other threads, also the one that started this one, go on. A thread of a
	 * computer player's script only waits and then goes on with this instruction.
	 *
	 * @return false if the thread was stopped and the instruction must not run
	 */
	public boolean countOps(final int opCost) {
		if ((this.opCount += opCost) >= JassSettings.OP_LIMIT) {
			final BeginFunctionInstruction function = this.stackFrame.functionNameMetaData;
			final int total = this.globalScope.getThreadStopLog().count(function, ThreadStopLog.OPERATION_LIMIT,
					this.stackFrame.debugLineNo, 0);
			if (total != 0) {
				Log.warn("JASS thread stopped: operation limit in " + describeCallStack() + ThreadStopLog.suffix(total));
			}
			if (this.globalScope.suspendAtOperationLimit(this)) {
				this.instructionPtr--;
			}
			else {
				halt();
			}
			return false;
		}
		return true;
	}

	/**
	 * Goes on to the next instruction, of this cost, without going back to the interpreter.
	 *
	 * @return false if that would reach the operation limit: the interpreter then takes the instruction itself
	 */
	public boolean takeNext(final int opCost) {
		final int opCount = this.opCount + opCost;
		if (opCount >= JassSettings.OP_LIMIT) {
			return false;
		}
		this.opCount = opCount;
		this.instructionPtr++;
		return true;
	}

	/**
	 * Logs that a wait ends this thread: in the map's main function, timer callbacks, conditions and the callbacks of
	 * ForGroup and the like nothing resumes it, so the rest of the function never runs.
	 */
	public void logWaitStop() {
		logStop(ThreadStopLog.WAIT, 0);
	}

	/** Logs that the running function reads a local that was never set, which ends the thread. */
	public void logUnsetLocalStop(final int localId) {
		logStop(ThreadStopLog.UNSET_LOCAL, localId);
	}

	/** Logs that the running function reads a global that was never set, which ends the thread. */
	public void logUnsetGlobalStop(final int globalId) {
		logStop(ThreadStopLog.UNSET_GLOBAL, globalId);
	}

	/**
	 * The frame of the function that runs: while arguments are collected or a native runs, the innermost frame only
	 * holds those.
	 */
	private JassStackFrame runningFrame() {
		JassStackFrame frame = this.stackFrame;
		while ((frame.functionNameMetaData == null) && (frame.stackBase != null)) {
			frame = frame.stackBase;
		}
		return frame;
	}

	/** The name of the running function, or null when the thread runs no JASS function. */
	public String getRunningFunctionName() {
		final BeginFunctionInstruction function = this.stackFrame == null ? null : runningFrame().functionNameMetaData;
		return function == null ? null : function.getName();
	}

	/** The line of the running function the thread is at. */
	public int getRunningLine() {
		return runningFrame().debugLineNo;
	}

	private void logStop(final int kind, final int slot) {
		final JassStackFrame frame = runningFrame();
		final int line = frame.debugLineNo;
		final int total = this.globalScope.getThreadStopLog().count(frame.functionNameMetaData, kind, line, slot);
		if (total != 0) {
			Log.error("JASS thread stopped: " + stopReason(kind, slot) + " in " + describeCallStack() + " at line " + line
					+ ThreadStopLog.suffix(total));
		}
	}

	private String stopReason(final int kind, final int slot) {
		switch (kind) {
		case ThreadStopLog.UNSET_LOCAL:
			return "read of a local that was never set: slot " + slot;
		case ThreadStopLog.UNSET_GLOBAL:
			return "read of a global that was never set: " + this.globalScope.getGlobalName(slot);
		default:
			return "wait in a thread that cannot wait";
		}
	}

	/** The running function and the ones that called it, innermost first; built only when a thread is stopped. */
	public String describeCallStack() {
		final StringBuilder stack = new StringBuilder();
		int shown = 0;
		for (JassStackFrame frame = this.stackFrame; frame != null; frame = frame.stackBase) {
			final BeginFunctionInstruction function = frame.functionNameMetaData;
			if (function == null) {
				continue;
			}
			if (shown == MAX_STACK_LOG) {
				stack.append(" <- ...");
				break;
			}
			if (shown++ > 0) {
				stack.append(" <- ");
			}
			stack.append(function.getName()).append(" (").append(function.getSourceFile()).append(':')
					.append(function.getLineNo()).append(')');
		}
		return shown == 0 ? "<unknown function>" : stack.toString();
	}

	public boolean isSleeping() {
		return this.sleeping;
	}

	/**
	 * Called when the current function returns; a thread that runs several functions in a row starts the next one
	 * here.
	 *
	 * @return true if the thread has more to run
	 */
	public boolean advance() {
		return resumeContinuation();
	}

	/** The code this thread runs in place of instructions (Lua), or null. */
	public ThreadContinuation getContinuation() {
		return this.continuation;
	}

	public void setContinuation(final ThreadContinuation continuation) {
		this.continuation = continuation;
	}

	/**
	 * Runs the continuation up to its end or to the next sleep.
	 *
	 * @return true if it is not finished
	 */
	protected final boolean resumeContinuation() {
		final ThreadContinuation current = this.continuation;
		if (current == null) {
			return false;
		}
		final boolean more;
		try {
			more = current.resume(this);
		}
		catch (final RuntimeException | Error e) {
			this.continuation = null;
			throw e;
		}
		if (!more && (this.continuation == current)) {
			this.continuation = null;
		}
		return more;
	}

	public void setSleepEndsThread(final boolean sleepEndsThread) {
		this.sleepEndsThread = sleepEndsThread;
	}

	/**
	 * The map's main function and timer callbacks cannot wait: a sleep in them stops the thread for good.
	 */
	public boolean isSleepEndsThread() {
		return this.sleepEndsThread;
	}

	public void halt() {
		this.halted = true;
		this.sleeping = true;
	}

	public boolean isHalted() {
		return this.halted;
	}
}
