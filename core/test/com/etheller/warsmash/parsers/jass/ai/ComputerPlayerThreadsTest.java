package com.etheller.warsmash.parsers.jass.ai;

import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.playing;
import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.run;
import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.values;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.Script;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerSleepAction;

/**
 * The threads of a computer player: how they sleep, end and fail, what the map tells them, and how they are stopped.
 */
class ComputerPlayerThreadsTest {
	private static final int SECOND = ComputerPlayersEnduranceTest.SECOND;

	private static List<Integer> ticks(final Script script, final int value) {
		final List<Integer> ticks = new ArrayList<>();
		for (final String line : script.log) {
			if (line.endsWith(" " + value)) {
				ticks.add(Integer.parseInt(line.substring(0, line.indexOf(' '))));
			}
		}
		return ticks;
	}

	private static String function(final String name, final String... lines) {
		return "function " + name + " takes nothing returns nothing\n" + String.join("\n", lines) + "\nendfunction\n";
	}

	@Test
	void aSleepingLoopKeepsItsTime() throws Exception {
		final Script script = playing(function("Fast", "local integer i = 0", "loop", "exitwhen i == 10", "call Sleep(0.1)",
				"set i = i + 1", "endloop", "call Log(2)")
				+ function("main", "call Log(0)", "call StartThread(function Fast)", "loop", "call Sleep(1.0)", "call Log(1)",
						"endloop"));
		run(script.game, 101 * SECOND);
		final int start = ticks(script, 0).get(0);
		final List<Integer> loop = ticks(script, 1);
		assertEquals(100, loop.size());
		for (int i = 0; i < loop.size(); i++) {
			assertEquals(start + ((i + 1) * SECOND), loop.get(i), 1.0, "pass " + i);
		}
		assertEquals(start + SECOND, ticks(script, 2).get(0), 1.0);
	}

	@Test
	void aLoopThatSleepsNoTimeAtAllLeavesTheOthersTheirStep() throws Exception {
		final Script script = playing(function("Other", "loop", "call Log(2)", "call Sleep(1.0)", "endloop")
				+ function("main", "call StartThread(function Other)", "loop", "call Log(1)", "call Sleep(0)", "endloop"));
		run(script.game, 3 * SECOND);
		assertTrue(ticks(script, 1).size() <= (3 * SECOND), "one pass a step");
		assertEquals(3, ticks(script, 2).size());
	}

	@Test
	void aThreadThatEndsFailsOrNeverSleepsStopsAlone() throws Exception {
		final Script script = playing(function("Ends", "call Log(1)")
				+ function("Fails", "local integer i = 0", "call Log(2)", "set i = 1 / i", "call Log(99)")
				+ function("Runs", "local integer i = 0", "call Log(3)", "loop", "set i = i + 1", "endloop")
				+ function("main", "call StartThread(function Ends)", "call StartThread(function Fails)",
						"call StartThread(function Runs)", "call CreateCaptains()", "loop", "call Log(4)", "call Sleep(1.0)",
						"endloop"));
		run(script.game, 5 * SECOND);
		for (int value = 1; value <= 3; value++) {
			assertEquals(1, ticks(script, value).size(), "thread " + value);
		}
		assertEquals(5, ticks(script, 4).size());
		assertEquals(0, script.errors());
		assertEquals(5 * SECOND, script.ai.ticks, "the groups and workers are led on");
	}

	@Test
	void commandsOfTheMapReachTheScriptInTheSameStep() throws Exception {
		final Script script = playing(function("main", "loop", "loop", "exitwhen CommandsWaiting() == 0",
				"call Log(CommandsWaiting())", "call Log(GetLastCommand())", "call Log(GetLastData())", "call PopLastCommand()",
				"endloop", "call Sleep(0.05)", "endloop"));
		run(script.game, SECOND);
		assertEquals(Collections.emptyList(), script.log);
		script.environment.command(7, 70);
		script.environment.command(8, 80);
		run(script.game, 2);
		assertEquals(Arrays.asList("2", "8", "80", "1", "7", "70"), values(script), "the newest first, each with its own data");
		assertEquals(1, new TreeSet<>(Arrays.asList(script.log.get(0).split(" ")[0], script.log.get(5).split(" ")[0])).size());
		// With none waiting there is nothing to read and nothing to take away.
		assertEquals(0, script.ai.getLastCommand());
		assertEquals(0, script.ai.getLastData());
		script.ai.popLastCommand();
		assertEquals(0, script.ai.getCommandsWaiting());
	}

	@Test
	void commandsNobodyReadsAreCountedButNotAllKept() throws Exception {
		final Script script = playing(function("main"));
		final int sent = AIController.MAX_COMMANDS + 1000;
		for (int i = 1; i <= sent; i++) {
			script.environment.command(i, -i);
		}
		assertEquals(AIController.MAX_COMMANDS, ((Collection<?>) TestObjects.get(script.ai, "commands")).size());
		// A script that begins to read after all finds as many as were sent, the newest with their data.
		for (int i = sent; i > 0; i--) {
			assertEquals(i, script.ai.getCommandsWaiting());
			assertEquals(i > 1000 ? i : 0, script.ai.getLastCommand());
			assertEquals(i > 1000 ? -i : 0, script.ai.getLastData());
			script.ai.popLastCommand();
		}
		script.ai.popLastCommand();
		assertEquals(0, script.ai.getCommandsWaiting());
		script.environment.command(3, 4);
		assertEquals(1, script.ai.getCommandsWaiting());
		assertEquals(3, script.ai.getLastCommand());
	}

	@Test
	void moreCommandsThanAreKeptFromAnOlderSaveAreCounted() throws Exception {
		final Script script = playing(function("main"));
		@SuppressWarnings("unchecked")
		final Deque<int[]> commands = (Deque<int[]>) TestObjects.get(script.ai, "commands");
		for (int i = 1; i <= (AIController.MAX_COMMANDS + 5); i++) {
			commands.addLast(new int[] { i, -i });
		}
		script.environment.command(7, 8);
		assertEquals(AIController.MAX_COMMANDS, commands.size());
		assertEquals(AIController.MAX_COMMANDS + 6, script.ai.getCommandsWaiting());
		assertEquals(7, script.ai.getLastCommand());
	}

	@Test
	void aPausedScriptDoesNothingAndGoesOnWhereItWas() throws Exception {
		final Script script = playing(function("main", "call CreateCaptains()", "loop", "call Log(CommandsWaiting())",
				"call Sleep(1.0)", "endloop"));
		run(script.game, 3 * SECOND);
		final int passes = script.log.size();
		final int looks = script.ai.ticks;
		script.environment.setPaused(true);
		script.environment.command(1, 1);
		run(script.game, 10 * SECOND);
		assertEquals(passes, script.log.size());
		assertEquals(looks, script.ai.ticks);
		script.environment.setPaused(false);
		run(script.game, 3 * SECOND);
		assertTrue((script.log.size() - passes) >= 3, "one pass each second, none made up for");
		assertTrue((script.log.size() - passes) <= 4, "one pass each second, none made up for");
		assertTrue(script.log.get(script.log.size() - 1).endsWith(" 1"), "the command of the pause is there");
	}

	@Test
	void theScriptBeforeTheSecondOneIsHeardNoMore() throws Exception {
		final String source = function("Side", "loop", "call Log(2)", "call Sleep(0.5)", "endloop")
				+ function("main", "call StartThread(function Side)", "loop", "call Log(1)", "call Sleep(1.0)", "endloop");
		final Script first = playing(source);
		run(first.game, 3 * SECOND);
		final int passes = first.log.size();
		assertEquals(2, sleepers(first));
		final Script second = new Script(first.game, 0).start(source);
		run(first.game, 5 * SECOND);
		assertEquals(passes, first.log.size());
		assertEquals(5, ticks(second, 1).size());
		assertEquals(10, ticks(second, 2).size());
		assertEquals(0, sleepers(first), "no timer of the first is left");
		assertEquals(2, sleepers(second));
	}

	private static int sleepers(final Script script) {
		int sleepers = 0;
		for (final CTimer timer : script.game.getActiveTimers()) {
			sleepers += (timer instanceof CTimerSleepAction)
					&& (((CTimerSleepAction) timer).getSleepingThread().globalScope == script.program.getGlobalScope()) ? 1 : 0;
		}
		return sleepers;
	}
}
