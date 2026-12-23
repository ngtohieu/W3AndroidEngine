package com.etheller.warsmash.input.touch;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** What is told of the keyboard where the platform only gives the visible part of the screen, as Android 8 to 10 do. */
class OnscreenKeyboardTest {
	private static final int SCREEN = 2400;
	private static final int BAR = 120;
	private static final int KEYBOARD = 900;

	@Test
	void theWholeScreen() {
		assertEquals(0, OnscreenKeyboard.coveredHeight(0, SCREEN, SCREEN, BAR), "no bars, no keyboard");
		assertEquals(0, OnscreenKeyboard.coveredHeight(0, SCREEN, SCREEN - BAR, BAR), "the bars");
		assertEquals(KEYBOARD, OnscreenKeyboard.coveredHeight(0, SCREEN, SCREEN - KEYBOARD, BAR), "the keyboard");
	}

	@Test
	void theUpperHalfOfASplitScreen() {
		assertEquals(0, OnscreenKeyboard.coveredHeight(0, 1180, 1180, 0), "the other half is no keyboard");
		assertEquals(1180 - 1000, OnscreenKeyboard.coveredHeight(0, 1180, 1000, 0), "a keyboard that reaches into it");
	}

	@Test
	void theLowerHalfOfASplitScreen() {
		final int top = 1220;
		final int height = SCREEN - top;
		assertEquals(0, OnscreenKeyboard.coveredHeight(top, height, SCREEN - BAR, BAR), "the bars");
		assertEquals(KEYBOARD, OnscreenKeyboard.coveredHeight(top, height, SCREEN - KEYBOARD, BAR), "the keyboard");
		assertEquals(height, OnscreenKeyboard.coveredHeight(top, height, top - 100, BAR), "never more than the window");
	}
}
