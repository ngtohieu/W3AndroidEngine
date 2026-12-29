package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class KeyMarksTest {
	private static void goes(final String shown, final String name) {
		assertEquals(shown, KeyMarks.without(name));
	}

	private static void stays(final String name) {
		assertEquals(name, KeyMarks.without(name));
	}

	@Test
	void theKeyAtTheEndOfAName() {
		goes("Move", "Move (M)");
		goes("Slot", "Slot (7)");
		goes("Cancel", "Cancel (ESC)");
		goes("Cancel", "Cancel (Esc)");
		goes("Menu", "Menu (F10)");
		goes("Menu", "Menu (|cfffed312F10|r)");
		goes("Menu|r", "Menu |cffffcc00(F10)|r");
		goes("|cffffcc00Menu|r", "|cffffcc00Menu (F10)|r");
		goes("Easy", "Easy|n(E)");
	}

	@Test
	void theFullWidthForm() {
		goes("\u79FB\u52A8", "\u79FB\u52A8\uFF08M\uFF09");
		goes("\u79FB\u52A8", "\u79FB\u52A8\uFF08\uFF2D\uFF09");
		goes("\u79FB\u52A8", "\u79FB\u52A8\uFF08|cffffcc00M|r\uFF09");
		goes("\u83DC\u5355", "\u83DC\u5355\uFF08F10\uFF09");
	}

	@Test
	void theKeyBeforeTheLevelOfASkill() {
		goes("Bolt - [Level 1]", "Bolt (T) - [Level 1]");
		goes("Bolt - [|cffffcc00Level 1|r]", "Bolt (|cffffcc00T|r) - [|cffffcc00Level 1|r]");
	}

	@Test
	void otherTextInBracketsStays() {
		stays("Bolt (Level 2)");
		stays("Bolt (12)");
		stays("Guard (North)");
		stays("Bolt (F13)");
		stays("(C) Bolt");
		stays("Bolt (C) of Tests");
		stays("(C)");
		stays("\u6218\u5F79\uFF08\u4E0A\uFF09");
		stays("|cffffcc00M|rove");
		stays("");
		stays(null);
	}
}
