package com.etheller.interpreter.ast.execution;

import java.util.ArrayList;
import java.util.Arrays;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProfiler;
import com.etheller.interpreter.ast.value.CodeJassValue;

/**
 * Threads that run one function to its return value (a filter or condition): a thread that finished normally is set
 * back to the state of a new one and used for the next call, so a filter does not allocate a thread and two frames
 * every time. A call nested in a running one takes another thread, as a thread leaves the pool while it runs.
 * <p>
 * The frames of finished function and native calls are used again the same way.
 */
public final class CapturingThreadPool {
	/** Enough for ordinary call depths; the frames of a deep recursion are left to the garbage collector. */
	private static final int MAX_IDLE_FRAMES = 64;
	/**
	 * After this many calls new frames are made. Writing to an object the garbage collector has moved to its old
	 * generation costs more than to a new one, enough to make a short call slower than with a new frame each time.
	 */
	private static final int CALLS_PER_GENERATION = 4096;

	private final ArrayList<JassThread> idle = new ArrayList<>();
	/** Idle up to idleFrameCount; what is above it is in use or gone. */
	private final JassStackFrame[] idleFrames = new JassStackFrame[MAX_IDLE_FRAMES];
	private int idleFrameCount;
	private int callsLeft = CALLS_PER_GENERATION;

	public JassThread take(final GlobalScope globalScope, final CodeJassValue code,
			final TriggerExecutionScope triggerScope) {
		final int last = this.idle.size() - 1;
		if (last < 0) {
			return globalScope.createThreadCapturingReturnValue(code, triggerScope);
		}
		final JassThread thread = this.idle.remove(last);
		thread.resetForCapturing(globalScope, triggerScope);
		code.startOn(thread);
		return thread;
	}

	/** Takes the thread back after its call returned; one that slept, stopped or has other work stays out. */
	public void give(final JassThread thread) {
		if (JassProfiler.ENABLED || !thread.isReusable()) {
			return;
		}
		this.idle.add(thread);
	}

	/** The frame for a call the function of the caller's frame makes, with the arguments taken from that frame. */
	public JassStackFrame beginCall(final JassStackFrame caller, final int argumentCount,
			final int returnAddressInstructionPtr) {
		if (--this.callsLeft == 0) {
			this.callsLeft = CALLS_PER_GENERATION;
			this.idleFrameCount = 0;
			Arrays.fill(this.idleFrames, null);
		}
		final JassStackFrame frame = this.idleFrameCount == 0 ? new JassStackFrame(argumentCount)
				: this.idleFrames[--this.idleFrameCount];
		frame.beginCall(caller, argumentCount, returnAddressInstructionPtr);
		return frame;
	}

	/**
	 * Takes back the frame of a call that returned. A frame that returns to nowhere is a thread's first one: it belongs
	 * to whoever made the thread.
	 */
	public void endCall(final JassStackFrame frame) {
		if (JassProfiler.ENABLED || (frame.returnAddressInstructionPtr < 0)
				|| (this.idleFrameCount == MAX_IDLE_FRAMES)) {
			return;
		}
		frame.resetForReuse();
		if (this.idleFrames[this.idleFrameCount] != frame) {
			this.idleFrames[this.idleFrameCount] = frame;
		}
		this.idleFrameCount++;
	}
}
