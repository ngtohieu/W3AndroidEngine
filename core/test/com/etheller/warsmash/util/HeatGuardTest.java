package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HeatGuardTest {
	private static final long SECOND = 1_000_000_000L;

	private final HeatGuard guard = new HeatGuard();

	@Test
	void severeAndAboveStartIt() {
		for (int status = -1; status < 3; status++) {
			assertFalse(new HeatGuard().report(status, 0), "status " + status);
		}
		for (int status = 3; status <= 6; status++) {
			assertTrue(new HeatGuard().report(status, 0), "status " + status);
		}
	}

	@Test
	void itEndsOnlyWhenTheDeviceStaysCool() {
		assertTrue(this.guard.report(3, 0));
		assertTrue(this.guard.report(2, 100 * SECOND));
		assertTrue(this.guard.report(1, 200 * SECOND));
		assertTrue(this.guard.report(0, 229 * SECOND));
		// warmer once more: the time starts again
		assertTrue(this.guard.report(2, 230 * SECOND));
		assertTrue(this.guard.report(1, 231 * SECOND));
		assertTrue(this.guard.report(1, 260 * SECOND));
		assertFalse(this.guard.report(1, 261 * SECOND));
		assertFalse(this.guard.report(2, 262 * SECOND));
		assertTrue(this.guard.report(3, 263 * SECOND));
	}

	@Test
	void aHotDeviceDrawsOneStepSmallerAndAtMostThirtyFrames() {
		assertEquals(85, HeatGuard.renderScale(100));
		assertEquals(70, HeatGuard.renderScale(85));
		assertEquals(50, HeatGuard.renderScale(70));
		assertEquals(50, HeatGuard.renderScale(50));
		assertEquals(30, HeatGuard.frameCap(0));
		assertEquals(30, HeatGuard.frameCap(60));
		assertEquals(20, HeatGuard.frameCap(20));
	}
}
