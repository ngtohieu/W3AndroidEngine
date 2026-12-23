package com.etheller.interpreter.ast.execution;

import com.etheller.interpreter.ast.execution.instruction.JassInstruction;

/** Looks at what scripts do while they answer a question; it runs their instructions, and changes nothing of them. */
public interface ScriptWatch {
	void run(JassInstruction instruction, JassThread thread);

	/** Before a native that Lua calls; {@link #run} sees those of the other scripts itself. Its result goes back after. */
	long beforeNative();

	void afterNative(String function, String nativeName, long before);
}
