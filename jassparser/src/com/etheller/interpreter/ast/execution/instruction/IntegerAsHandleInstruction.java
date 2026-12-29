package com.etheller.interpreter.ast.execution.instruction;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.scope.HandleIdSource;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;

/**
 * A function that returns a handle type may return an integer: the original game reads it as the id of a handle,
 * which maps use to get handles back out of integer tables. A handle returned as another kind of handle (a game cache
 * as a trigger) goes the same way: it is the handle that has this id among those of the kind asked for.
 */
public final class IntegerAsHandleInstruction implements JassInstruction {
	private final HandleJassType type;

	public IntegerAsHandleInstruction(final HandleJassType type) {
		this.type = type;
	}

	public HandleJassType getType() {
		return this.type;
	}

	@Override
	public void run(final JassThread thread) {
		final JassValue value = thread.stackFrame.peek();
		if (value instanceof IntegerJassValue) {
			thread.stackFrame.pop();
			thread.stackFrame.push(handleOf(value.visit(IntegerJassValueVisitor.getInstance()), thread));
		}
		else if ((value instanceof HandleJassValue)
				&& !this.type.isAssignableFrom(((HandleJassValue) value).getType())) {
			thread.stackFrame.pop();
			thread.stackFrame.push(handleOf(HandleIdAsIntegerInstruction.idOf((HandleJassValue) value, thread), thread));
		}
	}

	private HandleJassValue handleOf(final int handleId, final JassThread thread) {
		final HandleIdSource ids = thread.globalScope.getHandleIdSource();
		return new HandleJassValue(this.type, ids == null ? null : ids.handleOfId(handleId, this.type.getName()));
	}

	@Override
	public int opCost() {
		return 0;
	}
}
