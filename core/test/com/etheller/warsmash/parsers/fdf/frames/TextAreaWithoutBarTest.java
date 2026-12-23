package com.etheller.warsmash.parsers.fdf.frames;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
