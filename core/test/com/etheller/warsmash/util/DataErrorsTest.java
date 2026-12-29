package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A problem of the data is one warning in a game, however often it occurs, and its count is in the report. */
class DataErrorsTest {
	private final PrintStream systemErr = System.err;
	private final ByteArrayOutputStream log = new ByteArrayOutputStream();

	@BeforeEach
	void listen() {
		DataErrors.clear();
		System.setErr(new PrintStream(this.log, true));
	}

	@AfterEach
	void stopListening() {
		System.setErr(this.systemErr);
		DataErrors.clear();
	}

	private static void miss(final String file) {
		DataErrors.report(DataErrors.MISSING_SOUND, file, "no sound " + file);
	}

	private int lines(final String text) {
		return this.log.toString().split(text, -1).length - 1;
	}

	@Test
	void aProblemThatOccursAgainIsCountedAndNotLoggedAgain() {
		for (int i = 0; i < 1000; i++) {
			miss("a.wav");
		}
		miss("b.wav");
		assertEquals(1, lines("no sound a.wav"));
		assertEquals(1, lines("no sound b.wav"));
		DataErrors.logReport("map end");
		assertEquals(1, lines("missing sound: a.wav \\(x1000\\)"));
	}

	@Test
	void theReportOfTheMapStartLetsNothingBeLoggedAgainInTheSameGame() {
		miss("a.wav");
		DataErrors.logReport("map start");
		miss("a.wav");
		miss("a.wav");
		assertEquals(1, lines("no sound a.wav"));
		DataErrors.logReport("map end");
		assertEquals(1, lines("missing sound: a.wav \\(x2\\)"));
	}

	@Test
	void theNextGameLogsItsProblemsAnew() {
		miss("a.wav");
		DataErrors.clear();
		miss("a.wav");
		assertEquals(2, lines("no sound a.wav"));
	}
}
