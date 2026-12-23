package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

class ScriptWaitTest {
	@Test
	void aWaitTakesItsTimeAndAFixedDelay() {
		assertEquals(4, CommonNatives.scriptWaitSteps(-5));
		assertEquals(4, CommonNatives.scriptWaitSteps(0));
		assertEquals(23, CommonNatives.scriptWaitSteps(1));
		assertEquals(72003, CommonNatives.scriptWaitSteps(3600));
	}

	@Test
	void aWaitForEverDoesNotEndAtOnce() {
		for (final float seconds : new float[] { 1e8f, 1.0737418e8f, 999999999f, Float.MAX_VALUE }) {
			final int steps = CommonNatives.scriptWaitSteps(seconds);
			assertTrue(steps > (1 << 29), seconds + " s: " + steps + " steps");
			final int afterADay = 24 * 3600 * 20;
			final int end = afterADay + CTimer.wholeSteps(steps * WarsmashConstants.SIMULATION_STEP_TIME);
			assertTrue(end > afterADay, seconds + " s: ends at step " + end);
		}
	}
}
