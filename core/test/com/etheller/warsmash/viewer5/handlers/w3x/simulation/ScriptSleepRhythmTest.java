package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerSleepAction;

/** A script that sleeps again and again keeps time. */
class ScriptSleepRhythmTest {
	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final JassThread thread = TestObjects.allocate(JassThread.class);

	/** @return the steps the thread runs in, the first one being step 0 */
	private int[] runs(final int count, final float seconds) {
		TestObjects.set(this.game, "timerQueue", new CTimerQueue());
		TestObjects.set(this.game, "addedTimers", new ArrayList<>());
		final int[] runs = new int[count];
		int step = 0;
		for (int run = 0; run < count; step++) {
			TestObjects.set(this.game, "gameTurnTick", step);
			this.game.fireDueTimers();
			if (!this.thread.isSleeping()) {
				runs[run++] = step;
				this.thread.setSleeping(true);
				final CTimerSleepAction timer = new CTimerSleepAction(this.thread);
				timer.setRepeats(false);
				timer.setTimeoutTime(seconds);
				timer.start(this.game);
			}
		}
		return runs;
	}

	@Test
	void aLoopOfWholeSecondsDoesNotDrift() {
		final int[] runs = runs(101, 1f);
		for (int i = 0; i < runs.length; i++) {
			assertEquals(i * 20, runs[i]);
		}
	}

	@Test
	void tenTenthsAreASecond() {
		assertEquals(20, runs(11, 0.1f)[10]);
	}

	@Test
	void noSleepAtAllStillGoesOn() {
		assertEquals(99, runs(100, 0f)[99], 1);
	}
}
