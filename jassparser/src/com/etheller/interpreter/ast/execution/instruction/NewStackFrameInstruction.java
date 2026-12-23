package com.etheller.interpreter.ast.execution.instruction;

import com.etheller.interpreter.ast.execution.JassThread;

/** Moves the arguments to a frame for the call, which is the next instruction; the call returns to the one after it. */
public class NewStackFrameInstruction implements JassInstruction {
	private final int argumentCount;
	private final int opCost;

	public NewStackFrameInstruction(final int argumentCount, final int opCost) {
		this.argumentCount = argumentCount;
		this.opCost = opCost;
	}

	@Override
	public void run(final JassThread thread) {
		thread.stackFrame = thread.globalScope.getCapturingThreads().beginCall(thread.stackFrame, this.argumentCount,
				thread.instructionPtr + 1);
	}

	@Override
	public int opCost() {
		return this.opCost;
	}
}
