package com.etheller.warsmash.parsers.fdf.frames;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.etheller.warsmash.testing.TestObjects;

/** Where a word of world text that is wider than its line is cut, in a font whose letters are all ten wide. */
class ColorCodedTextCutTest {
	private static final String FACE = "\uD83D\uDE00";

	private final ColorCodedText text = new ColorCodedText();

	/** The lines of the text that many letters wide, a "/" where the color changes. */
	private List<String> lines(final String shown, final float letters) {
		this.text.set(shown, new LetterFont().font(), new GlyphLayout(), LetterFont.LINE, letters * LetterFont.LETTER);
		final List<String> lines = new ArrayList<>();
		for (final Object piece : (List<?>) TestObjects.get(this.text, "pieces")) {
			final int line = (Integer) TestObjects.get(piece, "line");
			final String part = (String) TestObjects.get(piece, "text");
			if (line < lines.size()) {
				lines.set(line, lines.get(line) + "/" + part);
			}
			else {
				lines.add(part);
			}
		}
		assertEquals(LetterFont.LINE * lines.size(), this.text.getHeight());
		return lines;
	}

	@Test
	void pairAtTheEdgeMovesWhole() {
		assertEquals(Arrays.asList("abcd", FACE + "ef"), lines("abcd" + FACE + "ef", 5));
		assertEquals(Arrays.asList("ab", FACE + "c", "d"), lines("ab" + FACE + "cd", 3));
	}

	@Test
	void pairWiderThanTheLineStaysWhole() {
		assertEquals(Arrays.asList(FACE), lines(FACE, 1));
		assertEquals(Arrays.asList(FACE, FACE), lines(FACE + FACE, 1));
		assertEquals(Arrays.asList("a", FACE, "b"), lines("a" + FACE + "b", 1));
		assertEquals(Arrays.asList(FACE, "b"), lines(FACE + " b", 1));
	}

	@Test
	void twoBarsAreOne() {
		assertEquals(Arrays.asList("a|b|"), lines("a||b|", 9));
		assertEquals(Arrays.asList("|n|r|cffff0000x"), lines("||n||r||cffff0000x", 30));
	}

	@Test
	void colorOfAPairMovesWithIt() {
		assertEquals(Arrays.asList("ab", FACE + "/c"), lines("ab|cffff0000" + FACE + "|rc", 3));
	}

	@Test
	void textWithoutPairsBreaksWhereItDid() {
		assertEquals(Arrays.asList("abcde", "fghij", "kl"), lines("abcdefghijkl", 5));
		assertEquals(Arrays.asList("ab cd", "ef"), lines("ab cd ef", 5));
		assertEquals(Arrays.asList("a", "b"), lines("ab", 0.5f));
		assertEquals(Arrays.asList("\u4F60\u597D", "\u4E16\u754C"), lines("\u4F60\u597D\u4E16\u754C", 2));
	}

	@Test
	void colorCodesAtTheEdgeTakeNoRoom() {
		assertEquals(Arrays.asList("ab c/d"), lines("ab c|cffff0000d|r", 5));
		assertEquals(Arrays.asList("ab", "c/de/f"), lines("ab c|cffff0000de|rf", 5));
	}

	@Test
	void closingMarkIsNotLeftAloneByACut() {
		assertEquals(Arrays.asList("abcd", "e. xx"), lines("abcde. xx", 5));
		assertEquals(Arrays.asList("abcd", "e/."), lines("abcd|cffff0000e|r.", 5));
		assertEquals(Arrays.asList("xx", "abcd", "e.)"), lines("xx abcde.)", 6));
		assertEquals(Arrays.asList("abcde", "fg."), lines("abcdefg.", 5));
	}
}
