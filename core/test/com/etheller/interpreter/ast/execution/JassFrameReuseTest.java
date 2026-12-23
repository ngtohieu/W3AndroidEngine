package com.etheller.interpreter.ast.execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.CAllocatedHandle;
import com.etheller.interpreter.ast.util.HandleWait;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.NoSurvivedErrors;

import net.warsmash.parsers.jass.SmashJassParser;

/** A call that runs in the frame of an earlier one must not see anything of that one. */
class JassFrameReuseTest {
	private static final class Handle implements CAllocatedHandle {
		private int references;
		private HandleWait handleWait;
		private boolean kept;

		@Override
		public int getHandleId() {
			return 1;
		}

		@Override
		public void setHandleId(final int handleId) {
		}

		@Override
		public boolean releaseHandle() {
			return false;
		}

		@Override
		public boolean isHandleReleased() {
			return false;
		}

		@Override
		public void keepHandleId() {
			this.kept = true;
		}

		@Override
		public boolean isHandleIdKept() {
			return this.kept;
		}

		@Override
		public int changeReferenceCount(final int delta) {
			return this.references += delta;
		}

		@Override
		public int getReferenceCount() {
			return this.references;
		}

		@Override
		public void setHandleWait(final HandleWait wait) {
			this.handleWait = wait;
		}

		@Override
		public HandleWait getHandleWait() {
			return this.handleWait;
		}
	}

	private static final String SCRIPT = String.join("\n", //
			"type agent extends handle", //
			"native Make takes nothing returns agent", //
			"native Sleep takes nothing returns integer", //
			"native Fail takes nothing returns nothing", //
			"globals", //
			"    integer gStep = 0", //
			"    integer gSum = 0", //
			"    agent gH = null", //
			"endglobals", //
			"function Clears takes agent a returns nothing", //
			"    set a = null", //
			"endfunction", //
			"function Parameters takes nothing returns nothing", //
			"    set gH = Make()", //
			"    call Clears(gH)", //
			"    call Clears(gH)", //
			"    call Clears(gH)", //
			"endfunction", //
			"function SetsOnlyFirst takes boolean first returns integer", //
			"    local integer n", //
			"    if first then", //
			"        set n = 5", //
			"    endif", //
			"    return n", //
			"endfunction", //
			"function Unset takes nothing returns nothing", //
			"    set gStep = SetsOnlyFirst(true)", //
			"    set gStep = 6 + SetsOnlyFirst(false)", //
			"    set gStep = 7", //
			"endfunction", //
			"function LeavesUnset takes nothing returns nothing", //
			"    local integer n", //
			"    local integer m", //
			"endfunction", //
			"function Reads takes integer a, integer b returns integer", //
			"    return a * 10 + b", //
			"endfunction", //
			"function Set takes nothing returns nothing", //
			"    call LeavesUnset()", //
			"    set gSum = Reads(3, 4)", //
			"endfunction", //
			"function Waits takes integer a, agent b returns integer", //
			"    local agent h = gH", //
			"    local integer n = a + Sleep() + a", //
			"    set h = null", //
			"    return n + Reads(a, a)", //
			"endfunction", //
			"function WaitsTwice takes nothing returns nothing", //
			"    set gH = Make()", //
			"    set gSum = Waits(1, gH) * 100 + Waits(2, gH)", //
			"    call Clears(gH)", //
			"endfunction", //
			"function Fails takes integer a, integer b returns nothing", //
			"    call Fail()", //
			"endfunction", //
			"function RunFails takes nothing returns nothing", //
			"    call Fails(8, 9)", //
			"endfunction", //
			"");

	private final Handle handle = new Handle();
	private final GlobalScope scope;

	JassFrameReuseTest() throws Exception {
		final JassProgram program = new JassProgram();
		this.scope = program.getGlobalScope();
		final HandleJassType[] agent = new HandleJassType[1];
		program.getJassNativeManager().createNative("Make",
				(arguments, globalScope, triggerScope) -> new HandleJassValue(agent[0], this.handle));
		program.getJassNativeManager().createNative("Sleep", (arguments, globalScope, triggerScope) -> {
			globalScope.getCurrentThread().setSleeping(true);
			return IntegerJassValue.ZERO;
		});
		program.getJassNativeManager().createNative("Fail", (arguments, globalScope, triggerScope) -> {
			throw new IllegalArgumentException("on purpose");
		});
		new SmashJassParser(new StringReader(SCRIPT)).scanAndParse("test.j", program);
		program.initialize();
		agent[0] = this.scope.getHandleType("agent");
	}

	private JassThread thread(final String function) {
		return this.scope.createThread(function, Collections.emptyList(), TriggerExecutionScope.EMPTY);
	}

	private int global(final String name) {
		return this.scope.getGlobal(name).visit(IntegerJassValueVisitor.getInstance());
	}

	@Test
	void theFrameOfAFinishedCallIsUsedAgain() {
		final CapturingThreadPool pool = this.scope.getCapturingThreads();
		final JassStackFrame caller = new JassStackFrame();
		caller.push(IntegerJassValue.of(1));
		caller.push(IntegerJassValue.of(2));
		final JassStackFrame first = pool.beginCall(caller, 1, 5);
		assertEquals(1, caller.contents.size());
		assertEquals(Collections.singletonList(IntegerJassValue.of(2)), first.contents);
		final JassStackFrame nested = pool.beginCall(first, 0, 6);
		assertNotSame(first, nested);
		pool.endCall(nested);
		first.debugLineNo = 9;
		pool.endCall(first);
		final JassStackFrame again = pool.beginCall(caller, 1, 7);
		assertSame(first, again);
		assertSame(caller, again.stackBase);
		assertEquals(7, again.returnAddressInstructionPtr);
		assertEquals(0, again.debugLineNo);
		assertEquals(Collections.singletonList(IntegerJassValue.of(1)), again.contents);
		assertSame(nested, pool.beginCall(again, 0, 8));
	}

	@Test
	void aThreadsFirstFrameIsNotTaken() {
		final CapturingThreadPool pool = this.scope.getCapturingThreads();
		final JassThread thread = thread("LeavesUnset");
		final JassStackFrame first = thread.stackFrame;
		this.scope.runThreadUntilCompletion(thread);
		assertNotSame(first, pool.beginCall(new JassStackFrame(), 0, 5));
	}

	@Test
	void referencesOfAnEarlierCallAreNotTakenOffAgain() {
		this.scope.runThreadUntilCompletion(thread("Parameters"));
		// Only gH points at the handle.
		assertEquals(1, this.handle.references);
		assertEquals(false, this.handle.kept);
	}

	@Test
	void aLocalOfAnEarlierCallDoesNotCountAsSet() {
		final JassThread thread = thread("Unset");
		this.scope.runThreadUntilCompletion(thread);
		assertTrue(thread.isHalted());
		assertEquals(5, global("gStep"));
	}

	@Test
	void anUnsetLocalOfAnEarlierCallDoesNotStopThisOne() {
		this.scope.runThreadUntilCompletion(thread("Set"));
		assertEquals(34, global("gSum"));
	}

	@Test
	void framesOfAWaitingThreadStayItsOwn() {
		final JassThread waiting = thread("WaitsTwice");
		this.scope.queueThread(waiting);
		this.scope.runThreads();
		for (int i = 0; i < 2; i++) {
			assertTrue(waiting.isSleeping());
			this.scope.runThreadUntilCompletion(thread("Parameters"));
			this.scope.runThreadUntilCompletion(thread("Set"));
			waiting.setSleeping(false);
			this.scope.runThreads();
		}
		assertEquals(false, waiting.isSleeping());
		assertEquals(((2 + 11) * 100) + (4 + 22), global("gSum"));
		assertEquals(1, this.handle.references);
	}

	@Test
	@NoSurvivedErrors.Expected("A native that fails on purpose")
	void aFailedCallLeavesNothingBehind() {
		final JassThread failing = thread("RunFails");
		this.scope.runThreadUntilCompletion(failing);
		assertTrue(failing.isHalted());
		this.scope.runThreadUntilCompletion(thread("Set"));
		assertEquals(34, global("gSum"));
		this.scope.runThreadUntilCompletion(thread("Parameters"));
		assertEquals(1, this.handle.references);
	}
}
