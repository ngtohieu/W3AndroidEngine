package com.etheller.interpreter.ast.execution.instruction;

import com.etheller.interpreter.ast.execution.JassStackFrame;
import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.execution.ThreadStopLog;
import com.etheller.interpreter.ast.expression.ArithmeticSign;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.visitor.ArithmeticJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ArithmeticLeftHandNullJassValueVisitor;
import com.etheller.warsmash.util.Log;

public class ArithmeticInstruction implements JassInstruction {
	private final ArithmeticSign arithmeticSign;
	private final int opCost;

	public ArithmeticInstruction(final ArithmeticSign arithmeticSign) {
		this.arithmeticSign = arithmeticSign;
		// The original game's and / or take one operation less than the other binary operators.
		this.opCost = (arithmeticSign.getShortCircuitValue() != null) ? 1 : 3;
	}

	@Override
	public void run(final JassThread thread) {
		final JassStackFrame frame = thread.stackFrame;
		final JassValue rightValue = frame.pop();
		final JassValue leftValue = frame.peek();
		JassValue result;
		try {
			if ((leftValue instanceof IntegerJassValue) && (rightValue instanceof IntegerJassValue)) {
				// The visitors' own dispatch for the common number pairs, without going through them.
				result = this.arithmeticSign.apply((IntegerJassValue) leftValue, (IntegerJassValue) rightValue);
			}
			else if ((leftValue instanceof RealJassValue) && (rightValue instanceof RealJassValue)) {
				result = this.arithmeticSign.apply((RealJassValue) leftValue, (RealJassValue) rightValue);
			}
			else if ((leftValue instanceof IntegerJassValue) && (rightValue instanceof RealJassValue)) {
				result = this.arithmeticSign.apply((IntegerJassValue) leftValue, (RealJassValue) rightValue);
			}
			else if ((leftValue instanceof RealJassValue) && (rightValue instanceof IntegerJassValue)) {
				result = this.arithmeticSign.apply((RealJassValue) leftValue, (IntegerJassValue) rightValue);
			}
			else {
				frame.pop();
				if (leftValue != null) {
					result = leftValue
							.visit(ArithmeticJassValueVisitor.INSTANCE.reset(rightValue, this.arithmeticSign));
				}
				else if (rightValue != null) {
					result = rightValue
							.visit(ArithmeticLeftHandNullJassValueVisitor.INSTANCE.reset(this.arithmeticSign));
				}
				else {
					result = this.arithmeticSign.apply((String) null, (String) null);
				}
				frame.push(result);
				return;
			}
		}
		catch (final ArithmeticException exception) {
			// The original game silently stops a thread that divides by zero; the game and other threads go on.
			final int total = thread.globalScope.getThreadStopLog().count(thread.stackFrame.functionNameMetaData,
					ThreadStopLog.DIVISION_BY_ZERO, thread.stackFrame.debugLineNo, 0);
			if (total != 0) {
				Log.error("JASS thread stopped: division by zero in " + thread.describeCallStack() + " at line "
						+ thread.stackFrame.debugLineNo + ThreadStopLog.suffix(total));
			}
			thread.halt();
			return;
		}
		frame.replaceTop(result);
	}

	@Override
	public int opCost() {
		return this.opCost;
	}
}
