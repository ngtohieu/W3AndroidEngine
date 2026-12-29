package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The places of the options radio choices on the device boards and in a narrow window. */
class LauncherBoardTest {
	private static float rowWidth(final LauncherBoard board) {
		return board.contentW - (2 * board.pageFrame);
	}

	private static void assertInside(final LauncherBoard board, final LauncherBoard.RadioPlaces places,
			final float[] names) {
		final float end = rowWidth(board);
		for (int i = 0; i < names.length; i++) {
			assertTrue(places.x[i] + places.w[i] <= end, "choice " + i + " ends inside the row");
			if (i > 0) {
				assertTrue(places.x[i] >= places.x[i - 1] + places.w[i - 1], "choice " + i + " after the one before");
			}
		}
	}

	@Test
	void shortNamesKeepTheDesignSpacing() {
		final LauncherBoard tablet = new LauncherBoard(true);
		final LauncherBoard.RadioPlaces places = tablet.radioPlaces(new float[] { 60, 70, 60 }, rowWidth(tablet));
		assertFalse(places.ownLine);
		assertEquals(tablet.controlX - tablet.pageFrame, places.x[0], 0.01f);
		assertEquals(340, places.x[1] - places.x[0], 0.01f);
		assertEquals(tablet.rowH, places.height, 0.01f);
	}

	@Test
	void lockedGraphicsSetsFitTheTablet() {
		// "SD", "HD 🔒", "DE 🔒" in the 32 px body font.
		final LauncherBoard tablet = new LauncherBoard(true);
		final float[] names = { 40, 100, 100 };
		final LauncherBoard.RadioPlaces places = tablet.radioPlaces(names, rowWidth(tablet));
		assertFalse(places.ownLine);
		for (int i = 0; i < names.length; i++) {
			assertTrue(places.w[i] >= tablet.control + LauncherBoard.RADIO_NAME_GAP + names[i], "name " + i + " whole");
		}
		assertInside(tablet, places, names);
	}

	@Test
	void shortGraphicsSetsStayInTheControlColumnOnAPhone() {
		final LauncherBoard phone = new LauncherBoard(false);
		final float[] names = { 36, 90, 90 };
		final LauncherBoard.RadioPlaces places = phone.radioPlaces(names, rowWidth(phone));
		assertFalse(places.ownLine);
		assertEquals(phone.controlX - phone.pageFrame, places.x[0], 0.01f);
		assertInside(phone, places, names);
	}

	@Test
	void fourShortChoicesStartInTheControlColumnWithAnEvenStep() {
		// Four short names in the 32 px and the 28 px body font.
		final LauncherBoard tablet = new LauncherBoard(true);
		final float[] tabletNames = { 70, 55, 62, 72 };
		final LauncherBoard.RadioPlaces tabletPlaces = tablet.radioPlaces(tabletNames, rowWidth(tablet));
		assertFalse(tabletPlaces.ownLine);
		assertEquals(tablet.controlX - tablet.pageFrame, tabletPlaces.x[0], 0.01f);
		assertEquals(tabletPlaces.x[1] - tabletPlaces.x[0], tabletPlaces.x[3] - tabletPlaces.x[2], 0.01f);
		assertInside(tablet, tabletPlaces, tabletNames);
		final LauncherBoard phone = new LauncherBoard(false);
		final float[] phoneNames = { 62, 48, 55, 63 };
		final LauncherBoard.RadioPlaces phonePlaces = phone.radioPlaces(phoneNames, rowWidth(phone));
		assertFalse(phonePlaces.ownLine);
		assertEquals(phone.controlX - phone.pageFrame, phonePlaces.x[0], 0.01f);
		assertInside(phone, phonePlaces, phoneNames);
	}

	@Test
	void longGraphicsSetsMoveUnderTheLabelOnAPhone() {
		// Names of that length (a long translation, say) in the 28 px body font of the 1600 x 720 phone board.
		final LauncherBoard phone = new LauncherBoard(false);
		final float[] names = { 96, 218, 218 };
		final LauncherBoard.RadioPlaces places = phone.radioPlaces(names, rowWidth(phone));
		assertTrue(places.ownLine);
		assertEquals(phone.labelX, places.x[0], 0.01f);
		assertTrue(places.height > phone.rowH);
		assertEquals(phone.rowH, places.height - places.choicesY, 0.01f);
		for (int i = 0; i < names.length; i++) {
			assertTrue(places.w[i] >= phone.control + LauncherBoard.RADIO_NAME_GAP + names[i], "name " + i + " whole");
		}
		assertInside(phone, places, names);
	}

	@Test
	void namesTooLongForAnyLineShareIt() {
		final LauncherBoard phone = new LauncherBoard(false);
		final float[] names = { 600, 600, 600 };
		final LauncherBoard.RadioPlaces places = phone.radioPlaces(names, rowWidth(phone));
		assertTrue(places.ownLine);
		assertInside(phone, places, names);
	}

	@Test
	void narrowWindowFollowsThePhoneRules() {
		final LauncherBoard window = LauncherBoard.window(1600, 900, 150);
		assertFalse(window.tablet);
		final float[] names = { 96, 218, 218 };
		final LauncherBoard.RadioPlaces places = window.radioPlaces(names, rowWidth(window));
		assertTrue(places.ownLine);
		assertInside(window, places, names);
	}

	@Test
	void aFactsValueStartsAfterItsWholeLabel() {
		// "Aufgezeichnet:" at the phone's size, in the narrow column beside the map's picture
		assertEquals(150, LauncherBoard.factLabelWidth(150, 330), 0.01f);
		assertEquals(40, LauncherBoard.factLabelWidth(40, 330), 0.01f);
		assertTrue(LauncherBoard.factLabelWidth(500, 330) < 300);
	}

	@Test
	void aRowsHoverPlateStartsClearOfItsArrow() {
		// The plate's bevelled end is under a fifth of the row's height; the arrow stands at the row's left edge.
		for (final float rowH : new float[] { 60, 96, 140 }) {
			assertTrue(LauncherBoard.rowReach(rowH) >= rowH * 0.2f);
		}
	}

	@Test
	void aWindowsProfilePortraitStandsAtTheRightEdgeAtEverySize() {
		for (final int[] size : new int[][] { { 3440, 1369 }, { 1920, 1080 }, { 1280, 720 }, { 2560, 1080 } }) {
			final LauncherBoard board = LauncherBoard.window(size[0], size[1], LauncherBoard.autoScale(size[1]));
			final float right = board.chipPortraitX() + board.chipH;
			assertEquals(board.chipRight(), right, 0.01f);
			assertTrue(board.width - right <= 40, size[0] + "x" + size[1]);
		}
	}

	@Test
	void aWindowShowsASceneEnlargedOnlyAsFarAsItMustToCover() {
		for (final int[] size : new int[][] { { 3440, 1369 }, { 1920, 1080 }, { 1280, 720 } }) {
			final LauncherBoard board = LauncherBoard.window(size[0], size[1], LauncherBoard.autoScale(size[1]));
			for (final String scene : new String[] { "roc_prologue", "roc_human", "tft_undead_sd" }) {
				final ScenePlacement placed = ScenePlacement.onBoard(scene, board, 16f / 9f);
				final float cover = Math.max(board.width - board.railW, (board.height * 16f) / 9f);
				assertEquals(cover, placed.w, 0.5f, scene + " " + size[0]);
				assertTrue((placed.x <= (board.railW + 0.01f)) && ((placed.x + placed.w) >= (board.width - 0.01f)));
			}
		}
		// A tablet's own screen keeps its placement.
		final LauncherBoard tablet = LauncherBoard.device(2960, 1848);
		final ScenePlacement placed = ScenePlacement.onBoard("roc_prologue", tablet, 16f / 9f);
		assertTrue(placed.w > (Math.max(tablet.width - tablet.railW, (tablet.height * 16f) / 9f) * 1.05f));
	}

	@Test
	void onlyTheShadowedEditBoxArtLosesItsMargins() {
		assertArrayEquals(new int[] { 12, 2, 12, 21 }, SkinArt.frameMargins(SkinArt.EDIT_BORDER, 800, 120));
		assertArrayEquals(new int[4], SkinArt.frameMargins(SkinArt.EDIT_BORDER, 192, 64));
		assertArrayEquals(new int[4], SkinArt.frameMargins(SkinArt.ROW_HIGHLIGHT, 800, 120));
	}

	@Test
	void aLargerInterfaceLeavesThePagesTheirWidthInANarrowWindow() {
		for (final int[] size : new int[][] { { 1280, 720 }, { 1280, 800 }, { 1280, 1024 }, { 1024, 700 }, { 1680, 1050 } }) {
			for (int percent = 80; percent <= LauncherBoard.UI_TABLET_MAX; percent += 5) {
				final LauncherBoard board = LauncherBoard.window(size[0], size[1], percent);
				// What a 16:9 window has at the largest scale of this layout.
				assertTrue(board.width >= 2839, size[0] + "x" + size[1] + " at " + percent + " %: " + board.width);
			}
		}
	}

	@Test
	void theDifficultyBoxOfTheCustomCampaignsEndsAboveTheirImportButton() {
		for (final int percent : new int[] { 100, 115, 125, 150 }) {
			final LauncherBoard board = LauncherBoard.window(1280, 720, percent);
			assertTrue(board.difficultyBottom(true) <= board.backY, percent + " %");
			assertTrue(board.difficultyBottom(false) <= board.height, percent + " %");
		}
	}
}
