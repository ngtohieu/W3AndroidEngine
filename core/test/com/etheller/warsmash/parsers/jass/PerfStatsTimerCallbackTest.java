package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.StringReader;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.execution.SlowCallbackLog;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.InstructionCodeJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerJass;

import net.warsmash.parsers.jass.SmashJassParser;

/**
 * What a script timer's callback and a trigger's actions write to the log: the slow ones by name while the performance
 * log is on, and the wait that ends a callback.
 */
class PerfStatsTimerCallbackTest {
	private static final String SCRIPT = String.join("\n", //
			"native TriggerSleepAction takes real seconds returns nothing", //
			"native Work takes nothing returns nothing", //
			"globals", //
			"    integer runs = 0", //
			"    integer after = 0", //
			"endglobals", //
			"function Tick takes nothing returns nothing", //
			"    set runs = runs + 1", //
			"    call Work()", //
			"endfunction", //
			"function Waits takes nothing returns nothing", //
			"    call TriggerSleepAction(1.0)", //
			"    set after = after + 1", //
			"endfunction", //
			"native ExecuteSlow takes nothing returns nothing", //
			"native Pause takes nothing returns nothing", //
			"function Slow takes nothing returns nothing", //
			"    call Work()", //
			"endfunction", //
			"function Quick takes nothing returns nothing", //
			"    set runs = runs + 1", //
			"endfunction", //
			"function WorkWaitWork takes nothing returns nothing", //
			"    call Work()", //
			"    call Pause()", //
			"    call Work()", //
			"    call Work()", //
			"endfunction", //
			"function RunSlow takes nothing returns nothing", //
			"    call ExecuteSlow()", //
			"endfunction", //
			"");

	private boolean enabledBefore;
	private long now;
	private long workNanos;
	private int clockCalls;

	@BeforeEach
	void keepSwitch() {
		this.enabledBefore = PerfStats.ENABLED;
	}

	@AfterEach
	void restoreSwitch() {
		PerfStats.ENABLED = this.enabledBefore;
	}

	private GlobalScope newGame() throws Exception {
		final JassProgram program = new JassProgram();
		program.getJassNativeManager().createNative("TriggerSleepAction", (arguments, scope, triggerScope) -> {
			CommonNatives.scriptWait(null, scope,
					arguments.get(0).visit(RealJassValueVisitor.getInstance()).floatValue());
			return null;
		});
		program.getJassNativeManager().createNative("Work", (arguments, scope, triggerScope) -> {
			this.now += this.workNanos;
			return null;
		});
		program.getJassNativeManager().createNative("Pause", (arguments, scope, triggerScope) -> {
			scope.getCurrentThread().setSleeping(true);
			return null;
		});
		program.getJassNativeManager().createNative("ExecuteSlow", (arguments, scope, triggerScope) -> {
			trigger(scope, "Slow").execute(scope, TriggerExecutionScope.EMPTY);
			return null;
		});
		new SmashJassParser(new StringReader(SCRIPT)).scanAndParse("timer.j", program);
		program.initialize();
		TestObjects.set(program.getGlobalScope(), "slowCallbackLog", new SlowCallbackLog(() -> {
			this.clockCalls++;
			return this.now;
		}));
		return program.getGlobalScope();
	}

	private static String fire(final GlobalScope scope, final String function, final int times) {
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		simulation.setGlobalScope(scope);
		final CTimerJass timer = new CTimerJass(1);
		timer.setHandlerFunc(new InstructionCodeJassValue(scope.getUserFunctionInstructionPtr(function)));
		final PrintStream previous = System.err;
		final ByteArrayOutputStream captured = new ByteArrayOutputStream();
		System.setErr(new PrintStream(captured, true));
		try {
			for (int i = 0; i < times; i++) {
				timer.onFire(simulation);
			}
		}
		finally {
			System.setErr(previous);
		}
		return captured.toString();
	}

	private static Trigger trigger(final GlobalScope scope, final String... actions) {
		final Trigger trigger = new Trigger();
		for (final String action : actions) {
			trigger.addAction(new InstructionCodeJassValue(scope.getUserFunctionInstructionPtr(action)));
		}
		return trigger;
	}

	private static JassThread execute(final GlobalScope scope, final String... actions) {
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		simulation.setGlobalScope(scope);
		return trigger(scope, actions).execute(scope, TriggerExecutionScope.EMPTY);
	}

	private static String logOf(final Runnable work) {
		final PrintStream previous = System.err;
		final ByteArrayOutputStream captured = new ByteArrayOutputStream();
		System.setErr(new PrintStream(captured, true));
		try {
			work.run();
		}
		finally {
			System.setErr(previous);
		}
		return captured.toString().trim();
	}

	private static int lines(final String log) {
		return log.isEmpty() ? 0 : log.split("\n").length;
	}

	private static int global(final GlobalScope scope, final String name) {
		return scope.getGlobal(name).visit(IntegerJassValueVisitor.getInstance());
	}

	@Test
	void theClockIsNotReadWhileTheLogIsOff() throws Exception {
		PerfStats.ENABLED = false;
		this.workNanos = 45_000_000L;
		final GlobalScope scope = newGame();
		assertEquals("", fire(scope, "Tick", 3));
		assertEquals(3, global(scope, "runs"));
		assertEquals(0, this.clockCalls);
	}

	@Test
	void aCallbackOverTheThresholdIsNamedOnce() throws Exception {
		PerfStats.ENABLED = true;
		final GlobalScope scope = newGame();
		this.workNanos = 30_000_000L;
		assertEquals("", fire(scope, "Tick", 1));
		this.workNanos = 45_000_000L;
		final String log = fire(scope, "Tick", 1);
		assertEquals("Slow timer callback: Tick (timer.j:10) took 45 ms", log.trim());
		assertEquals(4, this.clockCalls);
		assertEquals(2, global(scope, "runs"));
	}

	@Test
	void eachGameLogsItsFirstTwenty() throws Exception {
		PerfStats.ENABLED = true;
		this.workNanos = 45_000_000L;
		final GlobalScope scope = newGame();
		final String log = fire(scope, "Tick", 50);
		assertEquals(20, lines(log), log);
		assertTrue(log.trim().endsWith("(further ones of this game are not logged)"), log);
		assertEquals(50, global(scope, "runs"));
		assertEquals(1, lines(fire(newGame(), "Tick", 1)));
	}

	@Test
	void aWaitInATimerCallbackIsLogged() throws Exception {
		PerfStats.ENABLED = false;
		final GlobalScope scope = newGame();
		final String log = fire(scope, "Waits", 3);
		assertEquals("JASS thread stopped: wait in a thread that cannot wait in Waits (timer.j:14) at line 12",
				log.trim());
		assertEquals(0, global(scope, "after"));
	}

	@Test
	void aSlowTriggerActionIsNamedAndTheOthersOfItsTriggerAreNot() throws Exception {
		PerfStats.ENABLED = true;
		final GlobalScope scope = newGame();
		this.workNanos = 45_000_000L;
		assertEquals("Slow trigger action: Slow (timer.j:19) took 45 ms",
				logOf(() -> execute(scope, "Quick", "Slow", "Quick")));
		assertEquals(2, global(scope, "runs"));
		this.workNanos = 30_000_000L;
		assertEquals("", logOf(() -> execute(scope, "Slow", "Slow")));
	}

	@Test
	void theClockIsNotReadForActionsWhileTheLogIsOff() throws Exception {
		PerfStats.ENABLED = false;
		final GlobalScope scope = newGame();
		this.workNanos = 45_000_000L;
		assertEquals("", logOf(() -> execute(scope, "Slow", "Quick")));
		assertEquals(0, this.clockCalls);
	}

	/** The time from one wait to the next holds up a step, the wait itself does not. */
	@Test
	void anActionThatWaitedIsTimedAgainWhenItGoesOn() throws Exception {
		PerfStats.ENABLED = true;
		final GlobalScope scope = newGame();
		this.workNanos = 20_000_000L;
		final JassThread[] thread = new JassThread[1];
		assertEquals("", logOf(() -> thread[0] = execute(scope, "WorkWaitWork")));
		assertTrue(thread[0].isSleeping());
		this.now += 1_000_000_000L;
		thread[0].setSleeping(false);
		scope.queueThread(thread[0]);
		assertEquals("Slow trigger action: WorkWaitWork (timer.j:28) took 40 ms", logOf(() -> scope.runThreads()));
	}

	@Test
	void anActionInsideOfAnotherIsNamedFirst() throws Exception {
		PerfStats.ENABLED = true;
		final GlobalScope scope = newGame();
		this.workNanos = 45_000_000L;
		assertEquals("Slow trigger action: Slow (timer.j:19) took 45 ms\n"
				+ "Slow trigger action: RunSlow (timer.j:31) took 45 ms", logOf(() -> execute(scope, "RunSlow")).replace("\r", ""));
	}

	@Test
	void callbacksAndActionsShareTheTwentyLinesOfAGame() throws Exception {
		PerfStats.ENABLED = true;
		final GlobalScope scope = newGame();
		this.workNanos = 45_000_000L;
		assertEquals(15, lines(fire(scope, "Tick", 15)));
		final String log = logOf(() -> {
			for (int i = 0; i < 15; i++) {
				execute(scope, "Slow");
			}
		});
		assertEquals(5, lines(log), log);
		assertTrue(log.endsWith("(further ones of this game are not logged)"), log);
	}
}
