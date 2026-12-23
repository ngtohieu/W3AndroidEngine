package com.etheller.interpreter.ast.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

/**
 * Values measured in the original game (1.29): string natives work on UTF-8 bytes.
 */
class JassStringsTest {
	@Test
	void lengthCountsBytes() {
		assertEquals(2, JassStrings.length("\u0105"));
		assertEquals(4, JassStrings.length("a\u0105b"));
		assertEquals(3, JassStrings.length("\u20AC"));
		assertEquals(6, JassStrings.length("\u65E5\u672C"));
		assertEquals(0, JassStrings.length(null));
	}

	@Test
	void substringUsesByteOffsets() {
		final String s = "a\u0105b";
		assertEquals("\u0105", JassStrings.substring(s, 1, 3));
		assertEquals("b", JassStrings.substring(s, 3, 4));
		assertEquals(1, JassStrings.length(JassStrings.substring(s, 1, 2)));
		assertEquals("abc", JassStrings.substring("abc", -2, 99));
	}

	@Test
	void cutHalvesJoinBack() {
		for (final String c : new String[] { "\u0105", "\u20AC", "\u65E5", "\uD83D\uDE00" }) {
			final int n = JassStrings.length(c);
			for (int cut = 1; cut < n; cut++) {
				final String joined = JassStrings.concat(JassStrings.substring(c, 0, cut),
						JassStrings.substring(c, cut, n));
				assertEquals(c, joined);
			}
		}
	}

	@Test
	void caseChangesAsciiOnly() {
		assertEquals("A\u0105B", JassStrings.changeCase("a\u0105b", true));
		assertEquals("a\u0104b", JassStrings.changeCase("A\u0104B", false));
	}

	@Test
	void nullStringStaysNull() {
		assertNull(JassStrings.substring(null, 0, 3));
		assertNull(JassStrings.changeCase(null, true));
	}

	@Test
	void substringEndingBeforeItsStartReadsToTheEnd() {
		assertEquals("lo", JassStrings.substring("hello", 3, 1));
		assertEquals("hello", JassStrings.substring("hello", 0, -1));
		assertEquals("o", JassStrings.substring("hello", 4, 3));
		assertEquals("c", JassStrings.substring("abc", 2, -1));
		assertEquals("", JassStrings.substring("hello", 2, 2));
		assertEquals("", JassStrings.substring("hello", 5, 1));
		assertEquals("", JassStrings.substring("hello", 9, 3));
		assertEquals("", JassStrings.substring("hello", -5, -2));
	}

	@Test
	void aStringDoubledInALoopStopsGrowing() {
		String doubled = "ab";
		for (int i = 0; i < 40; i++) {
			doubled = JassStrings.concat(doubled, doubled);
		}
		assertEquals(JassStrings.LONGEST, doubled.length());
		assertSame(doubled, JassStrings.concat(doubled, "c"));
		assertEquals("cab", JassStrings.concat("c", doubled).substring(0, 3));
		assertEquals(JassStrings.LONGEST, JassStrings.concat("c", doubled).length());
		// a character of two halves is not cut in the middle
		String faces = "a";
		for (int i = 0; i < 40; i++) {
			faces = JassStrings.concat(faces, "\uD83D\uDE00" + (i == 0 ? "" : faces.substring(1)));
		}
		assertEquals(JassStrings.LONGEST - 1, faces.length());
		final String most = doubled.substring(1);
		assertEquals(most + "c", JassStrings.concat(most, "c"));
	}
}
