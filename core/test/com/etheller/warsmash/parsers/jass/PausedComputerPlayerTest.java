package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerSleepAction;

/** When a computer player's script that waits goes on after PauseCompAI. */
class PausedComputerPlayerTest {
	private static final int COMPUTER = 1;

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private JassAIEnvironment script;
	private int tick;

	@BeforeEach
	void makeGame() {
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < GameDataConstants.current().getMaxPlayers(); i++) {
			players.add(TestObjects.allocate(CPlayer.class));
		}
		TestObjects.set(this.game, "players", players);
		TestObjects.set(this.game, "gameData", GameDataConstants.current());
		TestObjects.set(this.game, "addedTimers", new ArrayList<CTimer>());
		TestObjects.set(this.game, "timerQueue", new CTimerQueue());
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		final JassProgram program = new JassProgram();
		program.getGlobalScope().registerHandleType("unit");
		this.script = new JassAIEnvironment(program, null, null, null, this.game, COMPUTER, null);
		TestObjects.set(players.get(COMPUTER), "aiScript", this.script);
	}

	private JassThread sleep(final GlobalScope scope, final float seconds) {
		final JassThread thread = TestObjects.allocate(JassThread.class);
		thread.globalScope = scope;
		thread.setSleeping(true);
		final CTimerSleepAction timer = new CTimerSleepAction(thread);
		timer.setTimeoutTime(seconds);
		timer.start(this.game);
		return thread;
	}

	private void runTo(final double seconds) {
		while (this.tick < Math.round(seconds * 20)) {
			this.tick++;
			TestObjects.set(this.game, "gameTurnTick", this.tick);
			TestObjects.call(this.game, "fireDueTimers", new Class<?>[0]);
		}
	}

	/** The time the thread goes on at. */
	private double wokenAt(final JassThread thread) {
		while (thread.isSleeping() && (this.tick < 1000)) {
			runTo((this.tick + 1) / 20.0);
		}
		return this.tick / 20.0;
	}

	@Test
	void aWaitThatEndsInThePauseIsAskedAgainEverySecond() {
		final JassThread thread = sleep(this.script.getGlobalScope(), 5);
		runTo(1);
		this.script.setPaused(true);
		runTo(7.5);
		this.script.setPaused(false);
		assertEquals(8.0, wokenAt(thread), 0.051);
	}

	@Test
	void aWaitLongerThanThePauseEndsWhenItWould() {
		final JassThread thread = sleep(this.script.getGlobalScope(), 5);
		this.script.setPaused(true);
		runTo(4);
		this.script.setPaused(false);
		assertEquals(5.0, wokenAt(thread), 0.001);
	}

	@Test
	void theMapScriptWaitsOnUnmoved() {
		final JassThread thread = sleep(new GlobalScope(), 5);
		this.script.setPaused(true);
		assertEquals(5.0, wokenAt(thread), 0.001);
	}
}
