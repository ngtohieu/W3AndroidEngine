package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The key marks a touch screen leaves out of the titles. */
class CommandCardIconKeyMarkTest {
	@Test
	void aTouchScreenShowsNoKeyMark() {
		assertEquals("Move", CommandCardIcon.hotkeyTip("Move (|cffffcc00M|r)", 'M', true));
		assertEquals("Move", CommandCardIcon.hotkeyTip("|cffffcc00M|rove", 'M', true));
	}

	@Test
	void norOneWrittenInCapitalsOrFullWidthBrackets() {
		assertEquals("Move", CommandCardIcon.hotkeyTip("Move (|CFFFFCC00M|R)", 'M', true));
		assertEquals("Move", CommandCardIcon.hotkeyTip("|CFFFFCC00M|Rove", 'M', true));
		assertEquals("\u79FB\u52A8", CommandCardIcon.hotkeyTip("\u79FB\u52A8\uFF08|cffffcc00M|r\uFF09", 'M', true));
	}
}
