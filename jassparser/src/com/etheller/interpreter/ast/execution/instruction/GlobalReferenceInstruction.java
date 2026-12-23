package com.etheller.interpreter.ast.execution.instruction;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.scope.GlobalScopeAssignable;

public class GlobalReferenceInstruction implements JassInstruction {
	private final int globalId;

	public GlobalReferenceInstruction(final int globalId) {
		this.globalId = globalId;
	}

	@Override
	public void run(final JassThread thread) {
		final GlobalScopeAssignable global = thread.globalScope.getAssignableGlobalById(this.globalId);
		if (global.isUninitialized()) {
			// The original game silently stops a thread that reads a variable with no value; the game goes on.
			thread.logUnsetGlobalStop(this.globalId);
			thread.halt();
			return;
		}
		thread.stackFrame.push(global.getValue());
	}

	@Override
	public int opCost() {
		return 1;
	}
}
