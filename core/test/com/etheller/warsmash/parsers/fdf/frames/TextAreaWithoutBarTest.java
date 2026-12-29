package com.etheller.warsmash.parsers.fdf.frames;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.testing.TestObjects;

/** A text area without a scroll bar shows the lines that fit in it from the first on. */
class TextAreaWithoutBarTest {
	private final GameUI gameUI = TestObjects.allocate(GameUI.class);
	private final TextAreaFrame area = new TextAreaFrame("Area", null, null);

	TextAreaWithoutBarTest() {
		TestObjects.set(this.gameUI, "glyphLayout", new GlyphLayout());
		this.area.setFrameFont(new LetterFont().font());
		this.area.getRenderBounds().set(0, 0, 10 * LetterFont.LETTER, 3.5f * LetterFont.LINE);
	}

	@SuppressWarnings("unchecked")
	private List<String> shown() {
		final List<String> shown = new ArrayList<>();
		for (final StringFrame frame : (List<StringFrame>) TestObjects.get(this.area, "stringFrames")) {
			shown.add(frame.getText());
		}
		return shown;
	}

	@Test
	void showsTheLinesThatFit() {
		this.area.setLineHeight(LetterFont.LINE);
		this.area.setText("a|nb", this.gameUI, null);
		assertEquals(Arrays.asList("a", "b", ""), shown());
		this.area.setText("a|nb|nc|nd", this.gameUI, null);
		assertEquals(Arrays.asList("a", "b", "c"), shown());
	}

	@Test
	void linesWithoutAHeightAreAsHighAsTheFont() {
		this.area.setText("a|nb|nc|nd", this.gameUI, null);
		assertEquals(Arrays.asList("a", "b", "c"), shown());
	}

	@Test
	void tellsTheTextItWasGiven() {
		this.area.setMaxLines(3);
		assertEquals("", this.area.getText());
		this.area.setText("abc def ghi|cffff0000j", this.gameUI, null);
		assertEquals("abc def ghi|cffff0000j", this.area.getText());
		this.area.addItem("x", this.gameUI, null);
		assertEquals("abc def ghi|cffff0000j|nx", this.area.getText());
		this.area.addItem("y", this.gameUI, null);
		assertEquals(Arrays.asList("ghi|cffff0000j", "x", "y"), shown());
		assertEquals("ghi|cffff0000j|nx|ny", this.area.getText());
	}

	/** A script gives the text before the area has its place; it is broken again once the width is known. */
	@Test
	void breaksItsTextForTheWidthItGets() {
		this.area.setParent(new SimpleFrame("Parent", null));
		this.area.setMaxLines(5);
		this.area.setHeight(3.5f * LetterFont.LINE);
		this.area.getRenderBounds().width = 0;
		this.area.setText("ab cd ef gh", this.gameUI, null);
		this.area.addItem("x", this.gameUI, null);
		this.area.setWidth(5 * LetterFont.LETTER);
		this.area.positionBounds(this.gameUI, null);
		assertEquals(Arrays.asList("ab cd", "ef gh", "x"), shown());
	}

	/** The game's own template for a text area names no number of lines. */
	@Test
	void anAreaWithoutALimitKeepsEveryTextAddedAndBreaksIt() {
		this.area.setText("a", this.gameUI, null);
		this.area.addItem("ab cd ef gh ij", this.gameUI, null);
		assertEquals(Arrays.asList("a", "ab cd ef", "gh ij"), shown());
		this.area.addItem("k", this.gameUI, null);
		assertEquals("a|nab cd ef gh ij|nk", this.area.getText());
		assertEquals(Arrays.asList("ab cd ef gh ij", "k"), this.area.getAddedLines());
	}

	@Test
	void addedTextIsBrokenAgainForAnotherWidth() {
		this.area.setParent(new SimpleFrame("Parent", null));
		this.area.setHeight(3.5f * LetterFont.LINE);
		this.area.getRenderBounds().width = 0;
		this.area.addItem("ab cd ef", this.gameUI, null);
		this.area.setWidth(5 * LetterFont.LETTER);
		this.area.positionBounds(this.gameUI, null);
		assertEquals(Arrays.asList("ab cd", "ef", ""), shown());
	}

	@Test
	void theBarFollowsTheTextAddedAndTheLinesShownStay() {
		final ScrollBarFrame bar = new ScrollBarFrame("Bar", this.area, true);
		this.area.setScrollBarFrame(bar);
		for (int i = 0; i < 3; i++) {
			this.area.addItem("l" + i, this.gameUI, null);
		}
		assertFalse(bar.isVisible());
		for (int i = 3; i < 300; i++) {
			this.area.addItem("l" + i, this.gameUI, null);
		}
		assertTrue(bar.isVisible());
		assertEquals(Arrays.asList("l0", "l1", "l2"), shown());
		assertEquals(100, bar.getValue());
		this.area.scrollLines(this.gameUI, null, 100);
		assertEquals(Arrays.asList("l100", "l101", "l102"), shown());
		for (int i = 300; i < 400; i++) {
			this.area.addItem("l" + i, this.gameUI, null);
		}
		assertEquals(Arrays.asList("l100", "l101", "l102"), shown());
		assertEquals(75, bar.getValue());
		bar.setValue(this.gameUI, null, 0);
		assertEquals(Arrays.asList("l397", "l398", "l399"), shown());
		this.area.setAutoScroll(true);
		this.area.addItem("last", this.gameUI, null);
		assertEquals(Arrays.asList("l398", "l399", "last"), shown());
	}
}
