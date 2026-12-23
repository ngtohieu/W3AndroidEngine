package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.NoSurvivedErrors;
import com.etheller.warsmash.lua.LuaRandomSource;
import com.etheller.warsmash.parsers.lua.LuaEnvironment;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadRunner;

import net.warsmash.parsers.jass.SmashJassParser;

/**
 * A function that runs itself again through ExecuteFunc, TriggerExecute or TriggerEvaluate has to
 * end at the same count on every device, whatever the size of the thread's stack.
 */
class NestedThreadTest {
	private static final String NATIVES = String.join("\n", //
			"type boolexpr extends handle", //
			"type conditionfunc extends boolexpr", //
			"native CreateTrigger takes nothing returns trigger", //
			"native TriggerAddCondition takes trigger t, boolexpr c returns triggercondition", //
			"native TriggerAddAction takes trigger t, code f returns triggeraction", //
			"native TriggerEvaluate takes trigger t returns boolean", //
			"native TriggerExecute takes trigger t returns nothing", //
			"native Condition takes code f returns conditionfunc", //
			"native ExecuteFunc takes string f returns nothing", //
			"");
	private static final String SCRIPT = String.join("\n", //
			"globals", //
			"    integer started = 0", //
			"    integer finished = 0", //
			"    trigger acting = null", //
			"    trigger checking = null", //
			"endglobals", //
			"function Func takes nothing returns nothing", //
			"    set started = started + 1", //
			"    call ExecuteFunc(\"Func\")", //
			"    set finished = finished + 1", //
			"endfunction", //
			"function Twice takes nothing returns nothing", //
			"    set started = started + 1", //
			"    call ExecuteFunc(\"Twice\")", //
			"    call ExecuteFunc(\"Twice\")", //
			"    set finished = finished + 1", //
			"endfunction", //
			"function Act takes nothing returns nothing", //
			"    set started = started + 1", //
			"    call TriggerExecute(acting)", //
			"    set finished = finished + 1", //
			"endfunction", //
			"function Check takes nothing returns boolean", //
			"    set started = started + 1", //
			"    call TriggerEvaluate(checking)", //
			"    set finished = finished + 1", //
			"    return true", //
			"endfunction", //
			"function RunAct takes nothing returns nothing", //
			"    call TriggerExecute(acting)", //
			"endfunction", //
			"function RunCheck takes nothing returns nothing", //
			"    call TriggerEvaluate(checking)", //
			"endfunction", //
			"function Start takes nothing returns nothing", //
			"    set acting = CreateTrigger()", //
			"    call TriggerAddAction(acting, function Act)", //
			"    set checking = CreateTrigger()", //
			"    call TriggerAddCondition(checking, Condition(function Check))", //
			"endfunction", //
			"");

	/** A quarter of what the threads that play the game have, and four times as much. */
	private static final long SMALL_STACK = SimThreadRunner.STACK_BYTES / 4;
	private static final long LARGE_STACK = SimThreadRunner.STACK_BYTES * 4;

	private JassProgram program;
	private GlobalScope scope;
	private String printed;

	private void load() throws Exception {
		this.program = NativeNullHandlesTest.registerNatives();
		new SmashJassParser(new StringReader(NATIVES + SCRIPT)).scanAndParse("test.j", this.program);
		this.program.initialize();
		this.scope = this.program.getGlobalScope();
		run("Start");
	}

	private void run(final String function) {
		this.scope.runThreadUntilCompletion(
				this.scope.createThread(function, Collections.emptyList(), TriggerExecutionScope.EMPTY));
	}

	private int read(final String global) {
		return this.scope.getGlobal(global).visit(IntegerJassValueVisitor.getInstance());
	}

	private static void onStack(final long stackSize, final Runnable work) throws Exception {
		final Thread thread = new Thread(null, work, "game", stackSize);
		thread.start();
		thread.join();
	}

	/** How often the function started and finished. */
	private String count(final String function, final long stackSize) throws Exception {
		load();
		onStack(stackSize, () -> run(function));
		return read("started") + " " + read("finished");
	}

	/** What the script prints. */
	private String countLua(final String script, final long stackSize) throws Exception {
		load();
		this.printed = "";
		onStack(stackSize, () -> {
			try (LuaEnvironment lua = new LuaEnvironment(this.scope, host())) {
				lua.runNow(lua.loadChunk(script.getBytes(StandardCharsets.UTF_8), "test"));
			}
		});
		return this.printed;
	}

	private LuaEnvironment.Host host() {
		return new LuaEnvironment.Host() {
			@Override
			public LuaRandomSource random() {
				return () -> 4;
			}

			@Override
			public void print(final String text) {
				NestedThreadTest.this.printed += text.trim();
			}

			@Override
			public double gameSeconds() {
				return 0;
			}

			@Override
			public long startTimeSeconds() {
				return 1_000_000;
			}
		};
	}

	private void assertSameCount(final String expected, final String function) throws Exception {
		assertEquals(expected, count(function, SMALL_STACK), "small stack");
		assertEquals(expected, count(function, LARGE_STACK), "large stack");
	}

	private String countLua(final String calls) throws Exception {
		final String script = "n = 0 function F() n = n + 1 " + calls + " return true end t = CreateTrigger()"
				+ " TriggerAddAction(t, F) c = CreateTrigger() TriggerAddCondition(c, Condition(F)) F() print(n)";
		final String small = countLua(script, SMALL_STACK);
		assertEquals(small, countLua(script, LARGE_STACK), "large stack");
		return small;
	}

	@Test
	void aFunctionThatRunsItselfEndsAtTheSameCountOnEveryStack() throws Exception {
		assertSameCount("1000 1000", "Func");
	}

	@Test
	void theEndOfTheChainIsLoggedWithTheFunctionThatWaits() throws Exception {
		final java.io.PrintStream previous = System.err;
		final java.io.ByteArrayOutputStream captured = new java.io.ByteArrayOutputStream();
		System.setErr(new java.io.PrintStream(captured, true));
		try {
			count("Func", LARGE_STACK);
		}
		finally {
			System.setErr(previous);
		}
		assertTrue(captured.toString().contains("Script not run: 1000 threads wait for one another in Func (test.j:"),
				captured.toString());
	}

	/** The thread that starts the chain is one of the thousand. */
	@Test
	void aTriggerThatRunsItselfEndsAtTheSameCountOnEveryStack() throws Exception {
		assertSameCount("999 999", "RunAct");
		assertSameCount("999 999", "RunCheck");
	}

	/** Two calls in each would double the threads at every level. */
	@Test
	void aFunctionThatRunsItselfTwiceEndsToo() throws Exception {
		final String count = count("Twice", SMALL_STACK);
		assertEquals(count, count("Twice", LARGE_STACK), "large stack");
		assertTrue(read("started") < 100000, "started and finished " + count);
		assertEquals(read("started"), read("finished"));
	}

	/** Lua itself allows 200 calls into the game inside of one another. */
	@Test
	@NoSurvivedErrors.Expected("Lua's own limit of nested calls")
	void luaEndsAtTheSameCountOnEveryStack() throws Exception {
		assertEquals("199", countLua("ExecuteFunc('F')"));
		assertEquals("199", countLua("TriggerExecute(t)"));
		assertEquals("199", countLua("TriggerEvaluate(c)"));
		assertTrue(Integer.parseInt(countLua("ExecuteFunc('F') ExecuteFunc('F')")) < 100000);
	}

	@Test
	void theNextCallStartsANewChain() throws Exception {
		count("Twice", LARGE_STACK);
		final int before = read("started");
		onStack(LARGE_STACK, () -> run("Func"));
		assertEquals(before + 1000, read("started"));
	}
}
