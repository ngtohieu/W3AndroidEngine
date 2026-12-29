package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerSleepAction;

import net.warsmash.parsers.jass.SmashJassParser;

/** When a waiting thread of a computer player's script goes on: after a run that is too long, and after a pause. */
class ComputerScriptWaitTest {
	private static final int STEPS_PER_SECOND = 20;
	/** More operations than one run may take. */
	private static final int TURNS = 1000000;
	private static final String SCRIPT = String.join("\n", //
			"native Sleep takes real seconds returns nothing", //
			"native Nested takes nothing returns nothing", //
			"globals", //
			"    integer count = 0", //
			"    integer sum = 0", //
			"    integer done = 0", //
			"endglobals", //
			"function Count takes integer from returns integer", //
			"    local integer i = from", //
			"    loop", //
			"        exitwhen i >= " + TURNS, //
			"        set i = i + 1", //
			"        set count = count + 1", //
			"        if i > 0 then", //
			"            set sum = sum + 2 * 3 - 5", //
			"        endif", //
			"    endloop", //
			"    return i", //
			"endfunction", //
			"function Long takes nothing returns nothing", //
			"    set done = Count(0)", //
			"endfunction", //
			"function CallsNested takes nothing returns nothing", //
			"    call Nested()", //
			"    set done = 1", //
			"endfunction", //
			"function Loops takes nothing returns nothing", //
			"    loop", //
			"        call Sleep(0.33)", //
			"        set done = done + 1", //
			"        exitwhen done >= 100", //
			"    endloop", //
			"endfunction", //
			"function Sleeps takes nothing returns nothing", //
			"    call Sleep(5)", //
			"    set done = 1", //
			"endfunction", //
			"");

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final JassProgram program = new JassProgram();
	private final GlobalScope scope = this.program.getGlobalScope();
	private final JassAIEnvironment ai;

	ComputerScriptWaitTest() throws IOException {
		TestObjects.set(this.game, "addedTimers", new ArrayList<>());
		TestObjects.set(this.game, "timerQueue", new CTimerQueue());
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		final CPlayer player = TestObjects.allocate(CPlayer.class);
		TestObjects.set(this.game, "players", new ArrayList<>(Collections.singletonList(player)));
		this.scope.registerHandleType("unit");
		this.ai = new JassAIEnvironment(this.program, null, null, null, this.game, 0, null);
		player.setAiScript(this.ai);
		this.program.getJassNativeManager().createNative("Sleep", (arguments, globalScope, triggerScope) -> {
			CTimerSleepAction.sleep(this.game, globalScope.getCurrentThread(),
					arguments.get(0).visit(RealJassValueVisitor.getInstance()).floatValue());
			return null;
		});
		this.program.getJassNativeManager().createNative("Nested", (arguments, globalScope, triggerScope) -> {
			globalScope.runThreadUntilCompletion(
					globalScope.createThread("Long", Collections.emptyList(), TriggerExecutionScope.EMPTY));
			return null;
		});
		new SmashJassParser(new StringReader(SCRIPT)).scanAndParse("test.ai", this.program);
		this.program.initialize();
	}

	private void start(final String function) {
		this.scope.queueThread(this.scope.createThread(function, Collections.emptyList(), TriggerExecutionScope.EMPTY));
	}

	private void steps(final int count) {
		for (int i = 0; i < count; i++) {
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			this.game.fireDueTimers();
			if (!this.ai.isPaused()) {
				this.scope.runThreads();
			}
		}
	}

	private int read(final String global) {
		return this.scope.getGlobal(global).visit(IntegerJassValueVisitor.getInstance());
	}

	@Test
	void aThreadThatRunsTooLongGoesOnASecondLater() {
		start("Long");
		steps(1);
		final int first = read("count");
		assertTrue((first > 0) && (first < TURNS), "turns of the first run: " + first);
		steps(STEPS_PER_SECOND - 1);
		assertEquals(first, read("count"));
		steps(1);
		assertTrue(read("count") > first);
		steps(20 * STEPS_PER_SECOND);
		// No turn is lost or done twice where the runs were cut.
		assertEquals(TURNS, read("count"));
		assertEquals(TURNS, read("sum"));
		assertEquals(TURNS, read("done"));
		assertTrue(this.scope.getThreads().isEmpty());
	}

	/** Its caller waits for it on the stack, so it cannot go on later. */
	@Test
	void aThreadThatRunsTooLongInsideOfAnotherEnds() {
		start("CallsNested");
		steps(1);
		final int first = read("count");
		assertEquals(1, read("done"));
		steps(2 * STEPS_PER_SECOND);
		assertEquals(first, read("count"));
	}

	/** A wait is the exact time, and the next one counts from when the last was due. */
	@Test
	void aHundredShortWaitsTakeTheirSumOfTime() {
		start("Loops");
		steps(1);
		// The first wait starts at the first step; 100 of 0.33 s are 660 steps.
		steps(659);
		assertEquals(99, read("done"));
		steps(1);
		assertEquals(100, read("done"));
	}

	@Test
	void aThreadDueDuringThePauseIsAskedAgainEverySecond() {
		start("Sleeps");
		steps(1);
		this.ai.setPaused(true);
		// Due 5 s after the start; the pause ends 7.5 s after it.
		steps((7 * STEPS_PER_SECOND) + 10);
		this.ai.setPaused(false);
		steps(9);
		assertEquals(0, read("done"));
		steps(1);
		assertEquals(1, read("done"));
	}

	@Test
	void aPauseThatEndsBeforeTheThreadIsDueChangesNothing() {
		start("Sleeps");
		steps(1);
		this.ai.setPaused(true);
		steps(2 * STEPS_PER_SECOND);
		this.ai.setPaused(false);
		steps((3 * STEPS_PER_SECOND) - 1);
		assertEquals(0, read("done"));
		steps(1);
		assertEquals(1, read("done"));
	}
}
