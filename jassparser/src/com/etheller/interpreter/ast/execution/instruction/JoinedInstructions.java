package com.etheller.interpreter.ast.execution.instruction;

import java.util.List;

import com.etheller.interpreter.ast.execution.JassThread;

/**
 * Two instructions that often follow each other as one, so that the interpreter fetches, counts and calls once. The
 * thread is after each half where it would be with the two of them: the second is taken with
 * {@link JassThread#takeNext}, and left to the interpreter when it would reach the operation limit. Joined
 * instructions are only what runs; the program and saved games know the single ones, each at its place, and a thread
 * that goes on at the second one finds that there.
 */
public final class JoinedInstructions {
	private JoinedInstructions() {
	}

	/** @return what runs for the instruction at this place: itself, or it and the next ones in one */
	public static JassInstruction at(final List<JassInstruction> program, final int place) {
		final JassInstruction first = program.get(place);
		if ((place + 1) >= program.size()) {
			return first;
		}
		final JassInstruction second = program.get(place + 1);
		if (first instanceof SetDebugLineNoInstruction) {
			if (second instanceof LocalReferenceInstruction) {
				return new LineThenLocal((SetDebugLineNoInstruction) first, (LocalReferenceInstruction) second);
			}
			else if (second instanceof GlobalReferenceInstruction) {
				return new LineThenGlobal((SetDebugLineNoInstruction) first, (GlobalReferenceInstruction) second);
			}
			else if (second instanceof PushLiteralInstruction) {
				return new LineThenLiteral((SetDebugLineNoInstruction) first, (PushLiteralInstruction) second);
			}
		}
		else if (first instanceof TypeCheckInstruction) {
			if (second instanceof LocalAssignmentInstruction) {
				return new CheckThenSetLocal((TypeCheckInstruction) first, (LocalAssignmentInstruction) second);
			}
			else if (second instanceof GlobalAssignmentInstruction) {
				return new CheckThenSetGlobal((TypeCheckInstruction) first, (GlobalAssignmentInstruction) second);
			}
		}
		else if (first instanceof HandleIdAsIntegerInstruction) {
			if (second instanceof ReturnInstruction) {
				return new HandleIdThenReturn((HandleIdAsIntegerInstruction) first, (ReturnInstruction) second);
			}
		}
		else if (first instanceof IntegerAsHandleInstruction) {
			if (second instanceof ReturnInstruction) {
				return new HandleThenReturn((IntegerAsHandleInstruction) first, (ReturnInstruction) second);
			}
		}
		else if (first instanceof IntegerBitsAsRealInstruction) {
			if (second instanceof ReturnInstruction) {
				return new RealBitsThenReturn((IntegerBitsAsRealInstruction) first, (ReturnInstruction) second);
			}
		}
		else if (first instanceof NewStackFrameInstruction) {
			if (second instanceof BranchInstruction) {
				final int target = ((BranchInstruction) second).getNewInstructionPointer();
				if ((target < program.size()) && (program.get(target) instanceof BeginFunctionInstruction)) {
					return new Call((NewStackFrameInstruction) first, (BranchInstruction) second,
							(BeginFunctionInstruction) program.get(target));
				}
			}
			else if (second instanceof NativeInstruction) {
				return new FrameThenNative((NewStackFrameInstruction) first, (NativeInstruction) second);
			}
		}
		return first;
	}

	private static final class LineThenLocal implements JassInstruction {
		private final SetDebugLineNoInstruction first;
		private final LocalReferenceInstruction second;

		LineThenLocal(final SetDebugLineNoInstruction first, final LocalReferenceInstruction second) {
			this.first = first;
			this.second = second;
		}

		@Override
		public void run(final JassThread thread) {
			this.first.run(thread);
			if (thread.takeNext(this.second.opCost())) {
				this.second.run(thread);
			}
		}

		@Override
		public int opCost() {
			return this.first.opCost();
		}
	}

	private static final class LineThenGlobal implements JassInstruction {
		private final SetDebugLineNoInstruction first;
		private final GlobalReferenceInstruction second;

		LineThenGlobal(final SetDebugLineNoInstruction first, final GlobalReferenceInstruction second) {
			this.first = first;
			this.second = second;
		}

		@Override
		public void run(final JassThread thread) {
			this.first.run(thread);
			if (thread.takeNext(this.second.opCost())) {
				this.second.run(thread);
			}
		}

		@Override
		public int opCost() {
			return this.first.opCost();
		}
	}

	private static final class LineThenLiteral implements JassInstruction {
		private final SetDebugLineNoInstruction first;
		private final PushLiteralInstruction second;

		LineThenLiteral(final SetDebugLineNoInstruction first, final PushLiteralInstruction second) {
			this.first = first;
			this.second = second;
		}

		@Override
		public void run(final JassThread thread) {
			this.first.run(thread);
			if (thread.takeNext(this.second.opCost())) {
				this.second.run(thread);
			}
		}

		@Override
		public int opCost() {
			return this.first.opCost();
		}
	}

	private static final class CheckThenSetLocal implements JassInstruction {
		private final TypeCheckInstruction first;
		private final LocalAssignmentInstruction second;

		CheckThenSetLocal(final TypeCheckInstruction first, final LocalAssignmentInstruction second) {
			this.first = first;
			this.second = second;
		}

		@Override
		public void run(final JassThread thread) {
			this.first.run(thread);
			if (thread.takeNext(this.second.opCost())) {
				this.second.run(thread);
			}
		}

		@Override
		public int opCost() {
			return this.first.opCost();
		}
	}

	private static final class CheckThenSetGlobal implements JassInstruction {
		private final TypeCheckInstruction first;
		private final GlobalAssignmentInstruction second;

		CheckThenSetGlobal(final TypeCheckInstruction first, final GlobalAssignmentInstruction second) {
			this.first = first;
			this.second = second;
		}

		@Override
		public void run(final JassThread thread) {
			this.first.run(thread);
			if (thread.takeNext(this.second.opCost())) {
				this.second.run(thread);
			}
		}

		@Override
		public int opCost() {
			return this.first.opCost();
		}
	}

	private static final class HandleIdThenReturn implements JassInstruction {
		private final HandleIdAsIntegerInstruction first;
		private final ReturnInstruction second;

		HandleIdThenReturn(final HandleIdAsIntegerInstruction first, final ReturnInstruction second) {
			this.first = first;
			this.second = second;
		}

		@Override
		public void run(final JassThread thread) {
			this.first.run(thread);
			if (thread.takeNext(this.second.opCost())) {
				this.second.run(thread);
			}
		}

		@Override
		public int opCost() {
			return this.first.opCost();
		}
	}

	private static final class HandleThenReturn implements JassInstruction {
		private final IntegerAsHandleInstruction first;
		private final ReturnInstruction second;

		HandleThenReturn(final IntegerAsHandleInstruction first, final ReturnInstruction second) {
			this.first = first;
			this.second = second;
		}

		@Override
		public void run(final JassThread thread) {
			this.first.run(thread);
			if (thread.takeNext(this.second.opCost())) {
				this.second.run(thread);
			}
		}

		@Override
		public int opCost() {
			return this.first.opCost();
		}
	}

	private static final class RealBitsThenReturn implements JassInstruction {
		private final IntegerBitsAsRealInstruction first;
		private final ReturnInstruction second;

		RealBitsThenReturn(final IntegerBitsAsRealInstruction first, final ReturnInstruction second) {
			this.first = first;
			this.second = second;
		}

		@Override
		public void run(final JassThread thread) {
			this.first.run(thread);
			if (thread.takeNext(this.second.opCost())) {
				this.second.run(thread);
			}
		}

		@Override
		public int opCost() {
			return this.first.opCost();
		}
	}

	private static final class FrameThenNative implements JassInstruction {
		private final NewStackFrameInstruction first;
		private final NativeInstruction second;

		FrameThenNative(final NewStackFrameInstruction first, final NativeInstruction second) {
			this.first = first;
			this.second = second;
		}

		@Override
		public void run(final JassThread thread) {
			this.first.run(thread);
			if (thread.takeNext(this.second.opCost())) {
				this.second.run(thread);
			}
		}

		@Override
		public int opCost() {
			return this.first.opCost();
		}
	}

	/** A call of a function of the script up to its first statement. */
	private static final class Call implements JassInstruction {
		private final NewStackFrameInstruction first;
		private final BranchInstruction second;
		private final BeginFunctionInstruction third;

		Call(final NewStackFrameInstruction first, final BranchInstruction second,
				final BeginFunctionInstruction third) {
			this.first = first;
			this.second = second;
			this.third = third;
		}

		@Override
		public void run(final JassThread thread) {
			this.first.run(thread);
			if (thread.takeNext(this.second.opCost())) {
				this.second.run(thread);
				if (thread.takeNext(this.third.opCost())) {
					this.third.run(thread);
				}
			}
		}

		@Override
		public int opCost() {
			return this.first.opCost();
		}
	}
}
