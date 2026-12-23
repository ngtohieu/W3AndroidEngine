package com.etheller.interpreter.ast.execution;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.lang.management.ManagementFactory;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.InstructionCodeJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;

import net.warsmash.parsers.jass.SmashJassParser;

/**
 * What the instructions map scripts run most cost in time and memory. The bytes are the same on every run and are held
 * to a limit; the time is only printed.
 */
class JassSpeedTest {
	private static final int LOOPS = 2000;

	private static final String GLOBALS = String.join("\n", //
			"type agent extends handle", //
			"native Nop takes integer a, integer b returns integer", //
			"globals", //
			"    integer gSum = 0", //
			"    integer gA = 5000", //
			"    real gR = 0.0", //
			"    string gS = \"\"", //
			"    agent gH = null", //
			"    integer array gInts", //
			"    real array gReals", //
			"    agent array gHandles", //
			"endglobals", //
			"");

	private static String function(final String name, final String locals, final String body) {
		return String.join("\n", //
				"function " + name + " takes nothing returns nothing", //
				"    local integer i = 0", //
				locals, //
				"    loop", //
				"        exitwhen i == " + LOOPS, //
				body, //
				"        set i = i + 1", //
				"    endloop", //
				"endfunction", //
				"");
	}

	private static final String FUNCTIONS = String.join("\n", //
			"function F0 takes nothing returns nothing", //
			"endfunction", //
			"function F1 takes integer a returns integer", //
			"    return a", //
			"endfunction", //
			"function F4 takes integer a, integer b, real c, agent d returns integer", //
			"    return b", //
			"endfunction", //
			"function FLocals takes integer a, integer b returns integer", //
			"    local integer x = a", //
			"    local integer y = b", //
			"    local integer z", //
			"    local agent h = gH", //
			"    local agent h2 = null", //
			"    local boolean t = true", //
			"    set z = x", //
			"    set h = null", //
			"    return z", //
			"endfunction", //
			"function Recurse takes integer n returns integer", //
			"    local integer below = 0", //
			"    if n > 0 then", //
			"        set below = Recurse(n - 1)", //
			"    endif", //
			"    return below + n", //
			"endfunction", //
			"function Short takes nothing returns nothing", //
			"    local integer a = 1", //
			"    set gSum = F1(a)", //
			"endfunction", //
			"function Filter takes nothing returns boolean", //
			"    local integer a = 1", //
			"    return F1(a) == 1", //
			"endfunction", //
			"");

	private enum Scenario {
		CALLS_0("", "        call F0()"), //
		CALLS_1("", "        call F1(7)"), //
		CALLS_4("", "        call F4(1, 2, 3.0, null)"), //
		CALLS_LOCALS("", "        call FLocals(1, 2)"), //
		CALLS_DEEP("", "        set gSum = Recurse(9)"), //
		NATIVE("", "        call Nop(1, 2)"), //
		INTEGERS("    local integer x = 3000", "        set x = x * 3 - i / 7\n        set gA = gA + x"), //
		REALS("    local real x = 1.5", "        set x = x * 0.5 + 3.25\n        set gR = x - gR / 2.0"), //
		ARRAYS("", "        set gInts[i] = 1\n        set gReals[i] = 0.5\n        set gSum = gInts[i]"
				+ "\n        set gR = gReals[i]\n        set gHandles[i] = gH"), //
		STRINGS("", "        set gS = \"ab\" + I2SLike(i)"), //
		THREADS(null, null), //
		FILTERS(null, null);

		private final String locals;
		private final String body;

		Scenario(final String locals, final String body) {
			this.locals = locals;
			this.body = body;
		}
	}

	private static String script() {
		final StringBuilder script = new StringBuilder(GLOBALS).append(FUNCTIONS);
		script.append("function I2SLike takes integer i returns string\n    return \"cd\"\nendfunction\n");
		for (final Scenario scenario : Scenario.values()) {
			if (scenario.body != null) {
				script.append(function("Run" + scenario.name(), scenario.locals, scenario.body));
			}
		}
		return script.toString();
	}

	private final GlobalScope scope;

	JassSpeedTest() throws Exception {
		final JassProgram program = new JassProgram();
		program.getJassNativeManager().createNative("Nop",
				(arguments, globalScope, triggerScope) -> IntegerJassValue.ZERO);
		new SmashJassParser(new StringReader(script())).scanAndParse("speed.j", program);
		program.initialize();
		this.scope = program.getGlobalScope();
	}

	private InstructionCodeJassValue code(final String function) {
		return new InstructionCodeJassValue(this.scope.getUserFunctionInstructionPtr(function));
	}

	/** Runs the scenario's operation {@link #LOOPS} times. */
	void run(final Scenario scenario) {
		if (scenario == Scenario.THREADS) {
			final InstructionCodeJassValue code = code("Short");
			for (int i = 0; i < LOOPS; i++) {
				this.scope.runThreadUntilCompletion(this.scope.createThread(code, TriggerExecutionScope.EMPTY));
			}
		}
		else if (scenario == Scenario.FILTERS) {
			final InstructionCodeJassValue code = code("Filter");
			for (int i = 0; i < LOOPS; i++) {
				code.callAndExecuteCapturingReturnValue(this.scope, TriggerExecutionScope.EMPTY, "test",
						BooleanJassValue.FALSE);
			}
		}
		else {
			final JassThread thread = this.scope.createThread(code("Run" + scenario.name()),
					TriggerExecutionScope.EMPTY);
			this.scope.runThreadUntilCompletion(thread);
			assertEquals(false, thread.isHalted(), scenario.name());
		}
	}

	private static long allocatedBytes() {
		return ((com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean())
				.getThreadAllocatedBytes(Thread.currentThread().getId());
	}

	double bytesPerOperation(final Scenario scenario) {
		run(scenario);
		final long before = allocatedBytes();
		run(scenario);
		return (allocatedBytes() - before) / (double) LOOPS;
	}

	double nanosPerOperation(final Scenario scenario, final int rounds) {
		long best = Long.MAX_VALUE;
		for (int round = 0; round < rounds; round++) {
			final long start = System.nanoTime();
			run(scenario);
			best = Math.min(best, System.nanoTime() - start);
		}
		return best / (double) LOOPS;
	}

	String report(final int rounds) {
		final StringBuilder report = new StringBuilder();
		for (final Scenario scenario : Scenario.values()) {
			report.append(String.format("%-13s %8.1f ns %8.1f bytes%n", scenario, nanosPerOperation(scenario, rounds),
					bytesPerOperation(scenario)));
		}
		return report.toString();
	}

	/** Best of a few runs: the first ones also pay for loading classes and growing arrays. */
	private void assertAtMost(final Scenario scenario, final int limit) {
		double bytes = bytesPerOperation(scenario);
		for (int i = 0; i < 3; i++) {
			bytes = Math.min(bytes, bytesPerOperation(scenario));
		}
		assertTrue(bytes <= limit, scenario + " allocates " + bytes + " bytes per operation, more than " + limit);
	}

	@Test
	void printsTimeAndMemory() {
		System.out.print(report(50));
	}

	@Test
	void finishedCallsGiveTheirFramesToTheNextOnes() {
		assertAtMost(Scenario.CALLS_0, 32);
		assertAtMost(Scenario.CALLS_1, 32);
		assertAtMost(Scenario.CALLS_4, 32);
		assertAtMost(Scenario.CALLS_LOCALS, 32);
		assertAtMost(Scenario.CALLS_DEEP, 64);
		assertAtMost(Scenario.NATIVE, 32);
		// The joined text.
		assertAtMost(Scenario.STRINGS, 100);
		// The thread and its first frame.
		assertAtMost(Scenario.THREADS, 320);
		assertAtMost(Scenario.FILTERS, 32);
	}

	@Test
	void numbersAndArraysAllocateOnlyTheValuesTheyMake() {
		assertAtMost(Scenario.INTEGERS, 80);
		assertAtMost(Scenario.REALS, 128);
		assertAtMost(Scenario.ARRAYS, 32);
	}
}
