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
	void aGoldLevelInBracketsIsNoKey() {
		assertEquals("Bolt (Level 2)", CommandCardIcon.hotkeyTip("Bolt (|cffffcc00Level 2|r)", 'T', true));
		assertEquals("Bolt (Level 2)",
				CommandCardIcon.hotkeyTip("Bolt (|cffffcc00T|r) (|cffffcc00Level 2|r)", 'T', true));
		assertEquals("Cancel", CommandCardIcon.hotkeyTip("Cancel (|cffffcc00ESC|r)", '~', true));
	}

	@Test
	void norOneWithoutAColor() {
		assertEquals("Move", CommandCardIcon.hotkeyTip("Move (M)", 'M', true));
		assertEquals("\u79FB\u52A8", CommandCardIcon.hotkeyTip("\u79FB\u52A8\uFF08M\uFF09", 'M', true));
		assertEquals("Move (M)", CommandCardIcon.hotkeyTip("Move (M)", '\0', false));
	}

	@Test
	void norOneWrittenInCapitalsOrFullWidthBrackets() {
		assertEquals("Move", CommandCardIcon.hotkeyTip("Move (|CFFFFCC00M|R)", 'M', true));
		assertEquals("Move", CommandCardIcon.hotkeyTip("|CFFFFCC00M|Rove", 'M', true));
		assertEquals("\u79FB\u52A8", CommandCardIcon.hotkeyTip("\u79FB\u52A8\uFF08|cffffcc00M|r\uFF09", 'M', true));
	}
}
