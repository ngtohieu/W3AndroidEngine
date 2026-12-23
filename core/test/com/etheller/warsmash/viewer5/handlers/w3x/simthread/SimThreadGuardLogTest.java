package com.etheller.warsmash.viewer5.handlers.w3x.simthread;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;

import org.junit.jupiter.api.Test;

/**
 * A build without the thread checks names the first wrong hold of each kind in the log and stays quiet after it. The
 * flags hold for the whole run, so both kinds are in one test.
 */
class SimThreadGuardLogTest {
	@Test
	void eachKindIsLoggedOncePerRun() throws Exception {
		final PrintStream before = System.err;
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		System.setErr(new PrintStream(bytes, true, "UTF-8"));
		try {
			SimThreadGuard.logDrawnTooEarly("first draw");
			SimThreadGuard.logDrawnTooEarly("second draw");
			SimThreadGuard.logHoldOnSimulationThread("first hold");
			SimThreadGuard.logHoldOnSimulationThread("second hold");
		}
		finally {
			System.setErr(before);
		}
		final String[] lines = bytes.toString("UTF-8").trim().split("\\R");
		assertEquals(2, lines.length, String.join("|", lines));
		assertTrue(lines[0].contains("first draw"), lines[0]);
		assertTrue(lines[1].contains("first hold"), lines[1]);
	}
}
