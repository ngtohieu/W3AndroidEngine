package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.QuestionLayout;

class MapFactsTest {
	/** Letters half as wide as they are high, as digits are. */
	private static final QuestionLayout.Measure LETTERS = new QuestionLayout.Measure() {
		@Override
		public float width(final String text, final float size) {
			return text.length() * size * 0.5f;
		}

		@Override
		public float height(final String text, final float width, final float size) {
			return (float) Math.ceil(width(text, size) / width) * size * 1.2f;
		}
	};

	@Test
	void theSizeOfAMapIsReadableInTheSmallestWindow() {
		final LauncherBoard board = LauncherBoard.window(1280, 720, LauncherBoard.autoScale(720));
		final float size = LauncherScreen.mapFactSize(LETTERS, "128 x 128", board);
		assertTrue(LETTERS.width("128 x 128", size) <= LauncherScreen.mapFactRoom(board));
	}

	@Test
	void inALargeWindowItKeepsItsSize() {
		assertEquals(30, LauncherScreen.mapFactSize(LETTERS, "128 x 128", LauncherBoard.window(1920, 1080, 100)));
	}

	/** The author of the map writes it, as long as they like. */
	@Test
	void theSuggestedPlayersOfAMapGetLinesOfTheirOwn() {
		final LauncherBoard board = LauncherBoard.window(1280, 720, LauncherBoard.autoScale(720));
		final String players = "2 players or more";
		final float row = LauncherScreen.mapFactRow(LETTERS, players, board);
		assertTrue(row > LauncherScreen.MAP_FACT_ROW);
		assertTrue(LETTERS.height(players, LauncherScreen.MAP_FACT_X + LauncherScreen.mapFactRoom(board),
				LauncherScreen.MAP_FACT_WRAPPED) <= (row - LauncherScreen.MAP_FACT_ROW));
		assertEquals(LauncherScreen.MAP_FACT_ROW, LauncherScreen.mapFactRow(LETTERS, "128 x 128", board));
		assertEquals(LauncherScreen.MAP_FACT_ROW,
				LauncherScreen.mapFactRow(LETTERS, "2v2", LauncherBoard.window(1920, 1080, 100)));
	}

	@Test
	void fifteenWideLettersOfANameFitTheRowOfTheSmallestWindow() {
		final QuestionLayout.Measure wide = new QuestionLayout.Measure() {
			@Override
			public float width(final String text, final float size) {
				return text.length() * size;
			}

			@Override
			public float height(final String text, final float width, final float size) {
				return size;
			}
		};
		final String name = "\u9b54\u7378\u722d\u9738\u9b54\u7378\u722d\u9738\u9b54\u7378\u722d\u9738\u9b54\u7378\u722d";
		assertTrue(wide.width(name, Gui.nameSize(wide, name, 420, 38)) <= 420);
		assertEquals(38, Gui.nameSize(wide, name, 600, 38));
	}
}
