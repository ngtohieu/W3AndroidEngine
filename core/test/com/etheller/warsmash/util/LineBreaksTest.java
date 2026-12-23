package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Where lines of Chinese, Japanese and mixed text break; Latin text still breaks at spaces only. */
class LineBreaksTest {
	/** Full width characters take two units, the rest one; color codes take none. */
	private static float width(final String text) {
		float width = 0;
		final String shown = text.replaceAll("\\|[cC][0-9a-fA-F]{8}|\\|[rR]", "");
		for (int i = 0; i < shown.length(); i++) {
			width += LineBreaks.isBreakable(shown.charAt(i)) ? 2 : 1;
		}
		return width;
	}

	private static List<String> wrap(final String text, final float width) {
		return LineBreaks.wrap(text, width, LineBreaksTest::width);
	}

	@Test
	void breaksBetweenIdeographs() {
		assertEquals(Arrays.asList("\u4F60\u597D\u4E16", "\u754C\u518D\u89C1"),
				wrap("\u4F60\u597D\u4E16\u754C\u518D\u89C1", 6));
	}

	@Test
	void closingMarkNeverStartsALine() {
		// Width 8 holds four characters; the comma would be the fifth and goes down with its character.
		assertEquals(Arrays.asList("\u4F60\u597D\u4E16", "\u754C\uFF0C\u518D\u89C1"),
				wrap("\u4F60\u597D\u4E16\u754C\uFF0C\u518D\u89C1", 8));
		assertFalse(LineBreaks.canBreakBetween('\u597D', '\u3002'));
		assertFalse(LineBreaks.canBreakBetween('\u597D', '\uFF1B'));
		assertFalse(LineBreaks.canBreakBetween('\u597D', '\uFF1A'));
		assertFalse(LineBreaks.canBreakBetween('\u597D', '\u300D'));
		assertFalse(LineBreaks.canBreakBetween('\u597D', ','));
	}

	@Test
	void openingMarkNeverEndsALine() {
		assertFalse(LineBreaks.canBreakBetween('\u300C', '\u597D'));
		assertFalse(LineBreaks.canBreakBetween('\uFF08', '\u597D'));
		assertTrue(LineBreaks.canBreakBetween('\u597D', '\u300C'));
		assertEquals(Arrays.asList("\u4F60\u597D", "\u300C\u4E16\u754C"), wrap("\u4F60\u597D\u300C\u4E16\u754C", 6));
	}

	@Test
	void latinWordsStayWholeAndBreakAtSpaces() {
		assertFalse(LineBreaks.canBreakBetween('a', 'b'));
		assertFalse(LineBreaks.canBreakBetween('a', ','));
		assertEquals(Arrays.asList("hello", "world foo"), wrap("hello world foo", 9));
		assertEquals(Arrays.asList("unbreakable"), LineBreaks.pieces("unbreakable"));
	}

	@Test
	void mixedLatinAndCjk() {
		assertTrue(LineBreaks.canBreakBetween('\u597D', 'a'));
		assertTrue(LineBreaks.canBreakBetween('a', '\u597D'));
		assertEquals(Arrays.asList("\u4F7F\u7528Attack", "\u653B\u51FB"), wrap("\u4F7F\u7528Attack\u653B\u51FB", 11));
	}

	@Test
	void colorCodesTakeNoRoomAndDecideNothing() {
		assertEquals(Arrays.asList("|cffff0000\u4F60", "\u597D|r", "\u4E16", "\u754C"),
				LineBreaks.pieces("|cffff0000\u4F60\u597D|r\u4E16\u754C"));
		assertEquals(10f, width("|cffff0000\u4F60\u597D|r\u4E16\u754C|cff00ff00ab|r"));
		// A closing mark after a color end still stays with its character, and |r stays on the character before.
		assertEquals(Arrays.asList("\u597D|r\uFF0C", "\u4E16"), LineBreaks.pieces("\u597D|r\uFF0C\u4E16"));
		assertEquals(Arrays.asList("\u597D", "|cff00ff00\u4E16|r"), LineBreaks.pieces("\u597D|cff00ff00\u4E16|r"));
	}

	@Test
	void hardBreaksAndEmptyLines() {
		assertEquals(Arrays.asList("\u4F60\u597D", "", "\u4E16\u754C"), wrap("\u4F60\u597D\n\n\u4E16\u754C", 20));
	}

	@Test
	void surrogatePairIsNeverCut() {
		assertEquals(Arrays.asList("ab", "\uD83D\uDE00c", "d"), wrap("ab\uD83D\uDE00cd", 3));
		assertEquals(Arrays.asList("\uD83D\uDE00", "\uD83D\uDE00"), wrap("\uD83D\uDE00\uD83D\uDE00", 1));
	}

	@Test
	void hangulKeepsItsWords() {
		assertFalse(LineBreaks.canBreakBetween('\uAC00', '\uB098'));
	}

	@Test
	void aColorTakenBackAtOnceSplitsNothing() {
		assertEquals(Arrays.asList("\u4F60", "\u597D|cffff0000|r\u3002"),
				LineBreaks.pieces("\u4F60\u597D|cffff0000|r\u3002"));
		assertEquals(Arrays.asList("ab|cffff0000|rcd"), LineBreaks.pieces("ab|cffff0000|rcd"));
	}

	@Test
	void textExactlyAsWideAsTheLineFitsWhateverTheRounding() {
		assertFalse(LineBreaks.overflows(Math.nextUp(365f), 365f));
		assertTrue(LineBreaks.overflows(365.1f, 365f));
		assertTrue(LineBreaks.overflows(1, 0));
		assertFalse(LineBreaks.overflows(0, 0));
	}

	@Test
	void aClosingMarkIsNotLeftAloneByACut() {
		assertEquals(Arrays.asList("abcd", "e."), wrap("abcde.", 5));
		assertEquals(Arrays.asList("abcde", "fg."), wrap("abcdefg.", 5));
		assertEquals(Arrays.asList("abcd", "e.) xx"), wrap("abcde.) xx", 6));
		assertEquals(Arrays.asList("ab", "\uD83D\uDE00!"), wrap("ab\uD83D\uDE00!", 4));
		// where the character does not fit with its marks, or none would stay
		assertEquals(Arrays.asList("abc", "..."), wrap("abc...", 3));
		assertEquals(Arrays.asList("a", "."), wrap("a.", 1));
	}

	@Test
	void aWordExactlyAsWideAsTheLineStaysOnIt() {
		assertEquals(Arrays.asList("ab cde", "f"), wrap("ab cde f", 6));
		assertEquals(Arrays.asList("abcde.", "f"), wrap("abcde. f", 6));
	}
}
