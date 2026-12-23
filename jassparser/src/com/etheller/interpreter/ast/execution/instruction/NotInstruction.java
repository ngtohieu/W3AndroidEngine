package com.etheller.interpreter.ast.execution.instruction;

import com.etheller.interpreter.ast.execution.JassStackFrame;
import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.visitor.NotJassValueVisitor;

public class NotInstruction implements JassInstruction {

	@Override
	public void run(final JassThread thread) {
		final JassStackFrame frame = thread.stackFrame;
		final JassValue value = frame.peek();
		if (value instanceof BooleanJassValue) {
			frame.replaceTop(BooleanJassValue.inverse((BooleanJassValue) value));
			return;
		}
		thread.stackFrame.push(thread.stackFrame.pop().visit(NotJassValueVisitor.getInstance()));
	}

	@Override
	public int opCost() {
		return 1;
	}
}
