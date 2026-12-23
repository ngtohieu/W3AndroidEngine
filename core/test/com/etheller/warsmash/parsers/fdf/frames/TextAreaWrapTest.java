package com.etheller.warsmash.parsers.fdf.frames;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.testing.TestObjects;

/** The lines a text area makes of its text, in a font whose letters are all ten wide. */
class TextAreaWrapTest {
	private static final String RED = "|cffff0000";
	private static final String FACE = "\uD83D\uDE00";

	private final GameUI gameUI = TestObjects.allocate(GameUI.class);
	private final TextAreaFrame area = new TextAreaFrame("Area", null, null);

	TextAreaWrapTest() {
		TestObjects.set(this.gameUI, "glyphLayout", new GlyphLayout());
		this.area.setFrameFont(new LetterFont().font());
		this.area.setLineHeight(LetterFont.LINE);
		this.area.setScrollBarFrame(new ScrollBarFrame("Bar", this.area, true));
	}

	@SuppressWarnings("unchecked")
	private List<String> lines(final String text, final float letters) {
		this.area.getRenderBounds().width = letters * LetterFont.LETTER;
		this.area.setText(text, this.gameUI, null);
		return (List<String>) TestObjects.get(this.area, "listItems");
	}

	@Test
	void wordWiderThanTheLineIsCut() {
		assertEquals(Arrays.asList("abcde", "fghij", "kl"), lines("abcdefghijkl", 5));
		assertEquals(Arrays.asList("abcde", "fghij"), lines("abcdefghij", 5));
		assertEquals(Arrays.asList("xx", "abcde", "fg xx"), lines("xx abcdefg xx", 5));
		assertEquals(Arrays.asList("a", "b"), lines("ab", 0.5f));
	}

	@Test
	void surrogatePairIsNeverCut() {
		assertEquals(Arrays.asList("abcd", FACE + "ef"), lines("abcd" + FACE + "ef", 5));
		assertEquals(Arrays.asList(FACE, FACE), lines(FACE + FACE, 1));
	}

	@Test
	void colorGoesOnInEveryLineOfTheWord() {
		assertEquals(Arrays.asList(RED + "abcde", RED + "fghij", RED + "kl|r x"),
				lines(RED + "abcdefghijkl|r x", 5));
		assertEquals(Arrays.asList("abc" + RED + "de", RED + "fgh"), lines("abc" + RED + "defgh", 5));
	}

	@Test
	void colorCodeIsNeverCut() {
		assertEquals(Arrays.asList("abcde", RED + "fgh"), lines("abcde" + RED + "fgh", 5));
		assertEquals(Arrays.asList(RED + "abcde", RED + "|rfgh"), lines(RED + "abcde|rfgh", 5));
		assertEquals(Arrays.asList(RED + "abcde|r"), lines(RED + "abcde|r", 5));
	}

	@Test
	void twoBarsAreOneLetter() {
		// they stay two in the lines, which are read once more when they are shown
		assertEquals(Arrays.asList("a||bcd", "e"), lines("a||bcde", 5));
		assertEquals(Arrays.asList("||||||||||", "||"), lines("||||||||||||", 5));
		assertEquals(Arrays.asList("ab||n", "||rcd"), lines("ab||n ||rcd", 5));
		assertEquals(Arrays.asList(RED + "a||rbc", RED + "d"), lines(RED + "a||rbc d", 5));
	}

	@Test
	void textThatFitsBreaksWhereItDid() {
		assertEquals(Arrays.asList("ab cd", "ef"), lines("ab cd ef", 5));
		assertEquals(Arrays.asList("abcde", "fg"), lines("abcde|nfg", 5));
		assertEquals(Arrays.asList("ab", "", "cd"), lines("ab|n|ncd", 5));
		assertEquals(Arrays.asList("\u4F60\u597D", "\u4E16\u754C"), lines("\u4F60\u597D\u4E16\u754C", 2));
	}

	@Test
	void areaWithoutAPlaceYetKeepsItsWordsWhole() {
		assertEquals(Arrays.asList("abc", "def"), lines("abc def", 0));
	}

	@Test
	void colorCodesAtTheEdgeTakeNoRoom() {
		assertEquals(Arrays.asList("ab c" + RED + "d|r"), lines("ab c" + RED + "d|r", 5));
		assertEquals(Arrays.asList("ab", "c" + RED + "de|rf"), lines("ab c" + RED + "de|rf", 5));
		assertEquals(Arrays.asList("abcde |r"), lines("abcde |r", 5));
		assertEquals(Arrays.asList("abcde " + RED, RED + "fg"), lines("abcde " + RED + " fg", 5));
		assertEquals(Arrays.asList("\u4F60", "\u597D" + RED + "|r\u3002"), lines("\u4F60\u597D" + RED + "|r\u3002", 2));
	}

	@Test
	void closingMarkIsNotLeftAloneByACut() {
		assertEquals(Arrays.asList("abcd", "e. xx"), lines("abcde. xx", 5));
		assertEquals(Arrays.asList(RED + "abcd", RED + "e|r."), lines(RED + "abcde|r.", 5));
		assertEquals(Arrays.asList("abcde", "fg."), lines("abcdefg.", 5));
	}
}
