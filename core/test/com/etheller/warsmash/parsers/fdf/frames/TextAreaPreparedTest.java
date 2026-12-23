package com.etheller.warsmash.parsers.fdf.frames;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.testing.TestObjects;

/** A log that grows by a line has that line broken, not all the lines before it again. */
class TextAreaPreparedTest {
	private static final String LINE = "|cffff0000some words of a message that go on for|r more than one line";

	private final GameUI gameUI = TestObjects.allocate(GameUI.class);
	private final LetterFont letters = new LetterFont();
	private final TextAreaFrame area = area(this.letters);

	TextAreaPreparedTest() {
		TestObjects.set(this.gameUI, "glyphLayout", new GlyphLayout());
	}

	private static TextAreaFrame area(final LetterFont letters) {
		final TextAreaFrame area = new TextAreaFrame("Area", null, null);
		area.setFrameFont(letters.font());
		area.getRenderBounds().set(0, 0, 20 * LetterFont.LETTER, 3.5f * LetterFont.LINE);
		area.setMaxLines(1000);
		return area;
	}

	private static String log(final int lines) {
		final StringBuilder text = new StringBuilder();
		for (int i = 0; i < lines; i++) {
			text.append(i).append(' ').append(LINE).append('\n');
		}
		return text.toString();
	}

	private int askedFor(final Runnable work) {
		final int before = this.letters.asked;
		work.run();
		return this.letters.asked - before;
	}

	private static List<?> lines(final TextAreaFrame area) {
		return (List<?>) TestObjects.get(area, "listItems");
	}

	@Test
	void aLineMoreMeasuresOnlyThatLine() {
		final int all = askedFor(() -> this.area.setText(log(100), this.gameUI, null));
		final int more = askedFor(() -> this.area.setText(log(101), this.gameUI, null));
		assertTrue(more < (all / 10), more + " letters after " + all);
	}

	@Test
	void aPreparedTextIsShownAsItWouldBeOtherwise() {
		this.area.prepareText(log(40), this.gameUI);
		assertTrue(lines(this.area).isEmpty(), "nothing shown yet");
		final int shown = askedFor(() -> this.area.setText(log(40), this.gameUI, null));
		final TextAreaFrame other = area(new LetterFont());
		other.setText(log(40), this.gameUI, null);
		assertEquals(lines(other), lines(this.area));
		assertTrue(shown < 400, "only the letters on the screen: " + shown);
	}

	@Test
	void anotherWidthBreaksTheTextAgain() {
		this.area.setText(log(3), this.gameUI, null);
		final int wide = lines(this.area).size();
		this.area.getRenderBounds().width = 10 * LetterFont.LETTER;
		this.area.setText(log(3), this.gameUI, null);
		assertTrue(lines(this.area).size() > wide);
	}
}
