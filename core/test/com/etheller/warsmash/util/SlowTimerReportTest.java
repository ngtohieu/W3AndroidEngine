package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

public class SlowTimerReportTest {
	private static final long MILLISECOND = 1_000_000L;

	@Test
	public void aSlowActionIsToldOfOnceInFiveSeconds() {
		final long now = Long.MAX_VALUE / 2;
		assertNull(PerfStats.slowTimerReport(30 * MILLISECOND, now));
		assertEquals("Slow timer action, 31 ms: ", PerfStats.slowTimerReport(31 * MILLISECOND, now));
		assertNull(PerfStats.slowTimerReport(90 * MILLISECOND, now + (4_999 * MILLISECOND)));
		assertEquals("Slow timer action, 90 ms: ",
				PerfStats.slowTimerReport(90 * MILLISECOND, now + (5_000 * MILLISECOND)));
	}
}
