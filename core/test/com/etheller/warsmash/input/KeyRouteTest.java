package com.etheller.warsmash.input;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class KeyRouteTest {
	private static final int A = 29;
	private static final int ENTER = 66;

	private final KeyRoute route = new KeyRoute();

	@Test
	void hotkeysPassTheInputMethodAndTextDoesNot() {
		assertTrue(this.route.isForGame(A, true, false, false));
		assertTrue(this.route.isForGame(A, false, false, false));
		assertFalse(this.route.isForGame(A, true, false, true));
		assertFalse(this.route.isForGame(A, false, false, true));
	}

	@Test
	void aKeyIsLetGoWhereItWasPressed() {
		// Enter opens the line, and is held for a moment
		assertTrue(this.route.isForGame(ENTER, true, false, false));
		assertTrue(this.route.isForGame(ENTER, true, true, true));
		assertTrue(this.route.isForGame(ENTER, false, false, true));
		// and closes it
		assertFalse(this.route.isForGame(ENTER, true, false, true));
		assertFalse(this.route.isForGame(ENTER, true, true, false));
		assertFalse(this.route.isForGame(ENTER, false, false, false));
		assertTrue(this.route.isForGame(ENTER, true, false, false));
	}

	@Test
	void aReleaseThatNeverCameKeepsNoKey() {
		assertFalse(this.route.isForGame(A, true, false, true));
		assertTrue(this.route.isForGame(A, true, false, false));
	}
}
