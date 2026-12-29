package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FittedLineTest {
	/** Letters drawn for whole pixels, so that they do not get narrower in step with the size. */
	private static final QuestionLayout.Measure MEASURE = new QuestionLayout.Measure() {
		@Override
		public float height(final String text, final float width, final float size) {
			return (float) Math.ceil(width(text, size) / width) * size * 1.3f;
		}

		@Override
		public float width(final String text, final float size) {
			return text.length() * Math.round(size * 0.5f);
		}
	};

	@Test
	void whatFitsKeepsItsSize() {
		assertEquals(28, FittedLine.line(MEASURE, "Karten", 84, 28).size);
		assertEquals(28, FittedLine.lines(MEASURE, "Karten", 84, 52, 28).size);
	}

	@Test
	void aLongerLineFitsEvenWhereTheLettersAreRoundedUp() {
		for (int room = 170; room < 280; room++) {
			final float size = FittedLine.line(MEASURE, "Campanhas da casa ok", room, 28).size;
			assertTrue(MEASURE.width("Campanhas da casa ok", size) <= room, room + " " + size);
			assertTrue(size >= (28 * 0.6f));
		}
	}

	@Test
	void aMuchLongerLineGoesOnTwoAndOnlyThenIsCut() {
		final String text = "Se leen de tus propios archivos";
		final FittedLine two = FittedLine.lines(MEASURE, text, 220, 52, 28);
		assertTrue(two.wrapped);
		assertTrue(MEASURE.height(text, 220, two.size) <= 52);
		final FittedLine one = FittedLine.lines(MEASURE, text, 220, 30, 28);
		assertFalse(one.wrapped);
		assertEquals(28 * 0.6f, one.size);
	}

	@Test
	void theWordsAtTheEndOfALineKeepTheRoomTheyNeedUpToHalfOfIt() {
		assertEquals(70, FittedLine.ending(70, 300));
		assertEquals(150, FittedLine.ending(200, 300));
		// The longest reason a map list gives, in a row of a phone: smaller, but whole.
		final String reason = "\u00b7 Carte absente des donn\u00e9es";
		final float room = FittedLine.ending(MEASURE.width(reason, 28), 560);
		assertTrue(MEASURE.width(reason, FittedLine.line(MEASURE, reason, room, 28).size) <= room);
	}

	@Test
	void aLongTabTakesTheRoomTheOthersHaveToSpare() {
		assertArrayEquals(new float[] { 100, 100, 100 }, FittedLine.tabs(new float[] { 20, 100, 60 }, 300));
		assertArrayEquals(new float[] { 60, 160, 80 }, FittedLine.tabs(new float[] { 40, 140, 60 }, 300), 0.001f);
		assertArrayEquals(new float[] { 75, 150, 75 }, FittedLine.tabs(new float[] { 100, 200, 100 }, 300), 0.001f);
	}

	@Test
	void aLongNameIsCutAtItsFullSizeAndKeepsTheWordsAtItsEnd() {
		final String name = "Die Verteidigung der Hauptstadt";
		assertEquals(name.length(), FittedLine.kept(MEASURE, name, "", 31 * 14, 28));
		final int alone = FittedLine.kept(MEASURE, name, "", 280, 28);
		assertEquals("Die Verteidigung", name.substring(0, alone));
		final int kept = FittedLine.kept(MEASURE, name, " (LAN)", 280, 28);
		assertEquals("Die Verteid", name.substring(0, kept));
		assertTrue(MEASURE.width(name.substring(0, kept) + FittedLine.ELLIPSIS + " (LAN)", 28) <= 280);
		assertEquals(0, FittedLine.kept(MEASURE, name, " (LAN)", 10, 28));
	}
}
