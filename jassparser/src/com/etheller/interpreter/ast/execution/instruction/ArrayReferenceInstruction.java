package com.etheller.interpreter.ast.execution.instruction;

import com.etheller.interpreter.ast.execution.JassStackFrame;
import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.value.ArrayJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.visitor.ArrayJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;

public class ArrayReferenceInstruction implements JassInstruction {

	@Override
	public void run(final JassThread thread) {
		final JassStackFrame frame = thread.stackFrame;
		final JassValue indexValue = frame.pop();
		final JassValue referencedValue = frame.peek();
		if ((referencedValue instanceof ArrayJassValue) && (indexValue instanceof IntegerJassValue)) {
			frame.replaceTop(((ArrayJassValue) referencedValue).get(((IntegerJassValue) indexValue).getValue()));
			return;
		}
		frame.pop();
		if (referencedValue == null) {
			throw new RuntimeException("Unable to use subscript on uninitialized variable");
		}
		final ArrayJassValue arrayValue = referencedValue.visit(ArrayJassValueVisitor.getInstance());
		if (arrayValue != null) {
			thread.stackFrame.push(arrayValue.get(indexValue.visit(IntegerJassValueVisitor.getInstance())));
		}
		else {
			throw new RuntimeException("Not an array");
		}
	}

}
