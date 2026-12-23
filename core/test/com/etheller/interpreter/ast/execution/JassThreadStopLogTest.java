package com.etheller.interpreter.ast.execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.StringReader;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.CodeJassValue;
import com.etheller.interpreter.ast.value.InstructionCodeJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;

import net.warsmash.parsers.jass.SmashJassParser;

/**
 * A script that stops its own thread at the same place over and over (the DotA AI map does it on every attack) writes
 * the first stop of a place and every tenfold count after it, not one line each; the thread stops every time.
 */
class JassThreadStopLogTest {
	private static final String SCRIPT = String.join("\n", //
			"globals", //
			"    integer zero = 0", //
			"    integer sink = 0", //
			"endglobals", //
			"function Unset takes nothing returns nothing", //
			"    local integer i", //
			"    set sink = i + 1", //
			"endfunction", //
			"function Divide takes nothing returns nothing", //
			"    set sink = 7 / zero", //
			"endfunction", //
			"");

	private static final String WAIT_SCRIPT = String.join("\n", //
			"native TriggerSleepAction takes real seconds returns nothing", //
			"globals", //
			"    integer after = 0", //
			"endglobals", //
			"function Inner takes nothing returns nothing", //
			"    call TriggerSleepAction(1.0)", //
			"    set after = after + 1", //
			"endfunction", //
			"function Outer takes nothing returns nothing", //
			"    call Inner()", //
			"endfunction", //
			"function Check takes nothing returns boolean", //
			"    call TriggerSleepAction(0.0)", //
			"    return true", //
			"endfunction", //
			"");

	private static int count(final String text, final String needle) {
		int found = 0;
		for (int at = text.indexOf(needle); at >= 0; at = text.indexOf(needle, at + 1)) {
			found++;
		}
		return found;
	}

	@Test
	void repeatedStopsAtOnePlaceLogOnceAndAtTenfoldCounts() throws Exception {
		final JassProgram program = new JassProgram();
		new SmashJassParser(new StringReader(SCRIPT)).scanAndParse("test.j", program);
		program.initialize();
		final PrintStream previous = System.err;
		final ByteArrayOutputStream captured = new ByteArrayOutputStream();
		System.setErr(new PrintStream(captured, true));
		int halted = 0;
		try {
			for (int run = 0; run < 120; run++) {
				for (final String function : new String[] { "Unset", "Divide" }) {
					final JassThread thread = program.getGlobalScope().createThread(function,
							Collections.emptyList(), TriggerExecutionScope.EMPTY);
					program.getGlobalScope().runThreadUntilCompletion(thread);
					if (thread.isHalted()) {
						halted++;
					}
				}
			}
		}
		finally {
			System.setErr(previous);
		}
		final String log = captured.toString();
		assertEquals(240, halted);
		assertEquals(3, count(log, "read of a local that was never set"), log);
		assertEquals(3, count(log, "division by zero"), log);
		assertTrue(log.contains("(stop number 100 at this place)"), log);
		assertTrue(log.contains("(stop number 10 at this place)"), log);
		assertEquals(0, count(log, "(stop number 11 "), log);
	}

	private static final String NESTED_SCRIPT = String.join("\n", //
			"native Take takes integer a, integer b returns nothing", //
			"globals", //
			"    integer never", //
			"    integer sink = 0", //
			"endglobals", //
			"function Inner takes nothing returns nothing", //
			"    call Take(1, never)", //
			"endfunction", //
			"function OuterGlobal takes nothing returns nothing", //
			"    call Inner()", //
			"endfunction", //
			"function Second takes integer a, integer b returns nothing", //
			"endfunction", //
			"function InnerLocal takes nothing returns nothing", //
			"    local integer i", //
			"    call Second(1, i)", //
			"endfunction", //
			"function OuterLocal takes nothing returns nothing", //
			"    call InnerLocal()", //
			"endfunction", //
			"");

	/** Named as at the operation limit: the function and the ones that called it, also from within the arguments. */
	@Test
	void readsOfUnsetVariablesAreLoggedWithTheCallStack() throws Exception {
		final JassProgram program = new JassProgram();
		program.getJassNativeManager().createNative("Take", (arguments, scope, triggerScope) -> null);
		new SmashJassParser(new StringReader(NESTED_SCRIPT)).scanAndParse("nested.j", program);
		program.initialize();
		final GlobalScope scope = program.getGlobalScope();
		for (final String[] stop : new String[][] {
				{ "OuterGlobal", "read of a global that was never set: never in Inner (nested.j:8) <- OuterGlobal "
						+ "(nested.j:11) at line 7" },
				{ "OuterLocal", "read of a local that was never set: slot 0 in InnerLocal (nested.j:17) <- OuterLocal "
						+ "(nested.j:20) at line 16" } }) {
			final String log = logOf(() -> {
				for (int run = 0; run < 120; run++) {
					final JassThread thread = scope.createThread(stop[0], Collections.emptyList(),
							TriggerExecutionScope.EMPTY);
					scope.runThreadUntilCompletion(thread);
					assertTrue(thread.isHalted());
				}
			});
			assertEquals(3, count(log, stop[1]), log);
			assertEquals(3, count(log, "JASS thread stopped"), log);
			assertTrue(log.contains("(stop number 100 at this place)"), log);
		}
	}

	private static JassProgram waitProgram() throws Exception {
		final JassProgram program = new JassProgram();
		program.getJassNativeManager().createNative("TriggerSleepAction", (arguments, scope, triggerScope) -> {
			scope.getCurrentThread().setSleeping(true);
			return null;
		});
		new SmashJassParser(new StringReader(WAIT_SCRIPT)).scanAndParse("wait.j", program);
		program.initialize();
		return program;
	}

	private static String logOf(final Runnable script) {
		final PrintStream previous = System.err;
		final ByteArrayOutputStream captured = new ByteArrayOutputStream();
		System.setErr(new PrintStream(captured, true));
		try {
			script.run();
		}
		finally {
			System.setErr(previous);
		}
		return captured.toString();
	}

	@Test
	void waitInACallbackIsLoggedWithTheCallStack() throws Exception {
		final GlobalScope scope = waitProgram().getGlobalScope();
		final String log = logOf(() -> {
			for (int run = 0; run < 12; run++) {
				scope.runThreadUntilCompletion(
						scope.createThread("Outer", Collections.emptyList(), TriggerExecutionScope.EMPTY));
			}
		});
		assertEquals(2, count(log, "wait in a thread that cannot wait"), log);
		assertTrue(log.contains("wait in a thread that cannot wait in Inner (wait.j:8) <- Outer (wait.j:11) at line 6"),
				log);
		assertTrue(log.contains("(stop number 10 at this place)"), log);
		assertEquals(0, scope.getGlobal("after").visit(IntegerJassValueVisitor.getInstance()));
	}

	@Test
	void waitInAConditionIsLoggedAndReadsAsTheDefault() throws Exception {
		final GlobalScope scope = waitProgram().getGlobalScope();
		final CodeJassValue check = new InstructionCodeJassValue(scope.getUserFunctionInstructionPtr("Check"));
		final boolean[] result = { true };
		final String log = logOf(() -> result[0] = check
				.callAndExecuteCapturingReturnValue(scope, TriggerExecutionScope.EMPTY, "test", BooleanJassValue.FALSE)
				.visit(BooleanJassValueVisitor.getInstance()));
		assertEquals(false, result[0]);
		assertEquals(1, count(log, "wait in a thread that cannot wait in Check (wait.j:15) at line 13"), log);
	}

	@Test
	void waitOfAThreadThatIsResumedIsNotLogged() throws Exception {
		final GlobalScope scope = waitProgram().getGlobalScope();
		final JassThread thread = scope.createThread("Outer", Collections.emptyList(), TriggerExecutionScope.EMPTY);
		final String log = logOf(() -> {
			assertTrue(scope.runThreadUntilSleep(thread));
			thread.setSleeping(false);
			scope.runThreads();
		});
		assertEquals("", log);
		assertEquals(1, scope.getGlobal("after").visit(IntegerJassValueVisitor.getInstance()));
	}
}
