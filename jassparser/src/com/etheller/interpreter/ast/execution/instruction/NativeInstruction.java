package com.etheller.interpreter.ast.execution.instruction;

import java.util.List;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.function.NativeJassFunction;
import com.etheller.interpreter.ast.util.JassProfiler;
import com.etheller.interpreter.ast.value.JassValue;

public class NativeInstruction implements JassInstruction {
	private final int nativeId;
	/** Part of what a saved game hashes of the function. */
	private final int argumentCount;

	public NativeInstruction(final int nativeId, final int argumentCount) {
		this.nativeId = nativeId;
		this.argumentCount = argumentCount;
	}

	public int getNativeId() {
		return this.nativeId;
	}

	@Override
	public void run(final JassThread thread) {
		final NativeJassFunction nativeFromId = thread.globalScope.getNativeById(this.nativeId);
		// The call moved the arguments, and nothing else, into a frame of their own, which nobody uses until the return.
		final List<JassValue> arguments = thread.stackFrame.contents;
		if (JassProfiler.ENABLED) {
			JassProfiler.enterNative(thread, nativeFromId.getName(), arguments);
		}
		final JassValue nativeReturnValue = nativeFromId.call(arguments, thread.globalScope, thread.triggerScope);
		if (JassProfiler.ENABLED) {
			JassProfiler.exitNative(thread);
		}
		thread.stackFrame.push(nativeReturnValue);
		ReturnInstruction.INSTANCE.run(thread);

	}
}
