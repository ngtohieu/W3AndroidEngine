package com.etheller.interpreter.ast.execution.instruction;

import com.etheller.interpreter.ast.execution.JassThread;

public class LocalReferenceInstruction implements JassInstruction {
	private final int localId;

	public LocalReferenceInstruction(final int localId) {
		this.localId = localId;
	}

	@Override
	public void run(final JassThread thread) {
		if (thread.stackFrame.isUninitialized(this.localId)) {
			// The original game silently stops a thread that reads a variable with no value; the game goes on.
			thread.logUnsetLocalStop(this.localId);
			thread.halt();
			return;
		}
		thread.stackFrame.push(thread.stackFrame.contents.get(this.localId));
	}

	@Override
	public int opCost() {
		return 1;
	}
}
