package com.etheller.interpreter.ast.execution;

import java.util.List;
import java.util.function.LongSupplier;

import com.etheller.interpreter.ast.execution.instruction.BeginFunctionInstruction;
import com.etheller.interpreter.ast.execution.instruction.JassInstruction;
import com.etheller.interpreter.ast.value.CodeJassValue;
import com.etheller.warsmash.util.Log;

/**
 * Names the script timer callbacks and trigger actions that hold a simulation step up, only while the performance log
 * is on. A map with a slow periodic timer would write a line several times a second, so each game logs its first ones.
 * The times only go into the log; the script and the game never see them.
 */
public final class SlowCallbackLog {
	static final long SLOW_NANOS = 30_000_000L;
	static final int MAX_LINES = 20;

	private final LongSupplier clock;
	private int lines;
	/** The trigger actions that run inside of one another, the innermost first. */
	private RunningAction running;

	private static final class RunningAction {
		private final JassThread thread;
		private final RunningAction outer;
		private CodeJassValue action;
		private long start;

		private RunningAction(final JassThread thread, final RunningAction outer) {
			this.thread = thread;
			this.outer = outer;
		}
	}

	public SlowCallbackLog(final LongSupplier clock) {
		this.clock = clock;
	}

	public long start() {
		return this.clock.getAsLong();
	}

	public void end(final long start, final CodeJassValue callback, final List<JassInstruction> instructions) {
		report("timer callback", this.clock.getAsLong() - start, callback, instructions);
	}

	/** The thread of a trigger's actions starts this one, or goes on with it after a wait; its previous one is done. */
	public void startAction(final JassThread thread, final CodeJassValue action,
			final List<JassInstruction> instructions) {
		final long now = this.clock.getAsLong();
		if ((this.running != null) && (this.running.thread == thread)) {
			report("trigger action", now - this.running.start, this.running.action, instructions);
		}
		else {
			this.running = new RunningAction(thread, this.running);
		}
		this.running.action = action;
		this.running.start = now;
	}

	/** The thread waits or is done; nothing if no action of it was started. */
	public void endAction(final JassThread thread, final List<JassInstruction> instructions) {
		final RunningAction ended = this.running;
		if ((ended != null) && (ended.thread == thread)) {
			this.running = ended.outer;
			report("trigger action", this.clock.getAsLong() - ended.start, ended.action, instructions);
		}
	}

	private void report(final String kind, final long nanos, final CodeJassValue callback,
			final List<JassInstruction> instructions) {
		if ((nanos <= SLOW_NANOS) || (this.lines >= MAX_LINES)) {
			return;
		}
		this.lines++;
		Log.warn("Slow " + kind + ": " + describe(callback, instructions) + " took " + (nanos / 1_000_000) + " ms"
				+ (this.lines == MAX_LINES ? " (further ones of this game are not logged)" : ""));
	}

	private static String describe(final CodeJassValue callback, final List<JassInstruction> instructions) {
		final Integer pointer = callback.getUserFunctionInstructionPtr();
		if (pointer == null) {
			return "script function " + callback.toInteger();
		}
		if ((pointer >= 0) && (pointer < instructions.size())
				&& (instructions.get(pointer) instanceof BeginFunctionInstruction)) {
			final BeginFunctionInstruction function = (BeginFunctionInstruction) instructions.get(pointer);
			return function.getName() + " (" + function.getSourceFile() + ':' + function.getLineNo() + ')';
		}
		return "function at " + pointer;
	}
}
