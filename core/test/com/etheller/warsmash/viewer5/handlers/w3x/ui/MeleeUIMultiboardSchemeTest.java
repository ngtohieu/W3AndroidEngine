package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.launcher.EngineSettings;

/** The multiboards are held back in the Hero Arena scheme until the player turns them on, and nowhere else. */
class MeleeUIMultiboardSchemeTest {
	@Test
	void heroArenaHidesTheBoardsByDefault() {
		assertTrue(MeleeUIMultiboard.hiddenByScheme(TouchLayout.HERO_ARENA, false));
	}

	@Test
	void theChoiceShowsThemInHeroArena() {
		assertFalse(MeleeUIMultiboard.hiddenByScheme(TouchLayout.HERO_ARENA, true));
	}

	@Test
	void otherSchemesAlwaysShowThem() {
		for (final TouchLayout layout : TouchLayout.values()) {
			if (layout != TouchLayout.HERO_ARENA) {
				assertFalse(MeleeUIMultiboard.hiddenByScheme(layout, false), layout.name());
				assertFalse(MeleeUIMultiboard.hiddenByScheme(layout, true), layout.name());
			}
		}
	}

	@Test
	void theChoiceIsKeptInTheIni() throws IOException {
		final File dir = Files.createTempDirectory("arenaboard").toFile();
		final File ini = new File(dir, "warsmash.ini");
		assertFalse(new EngineSettings(dir, "", ini).arenaMultiboard());
		new EngineSettings(dir, "", ini).setArenaMultiboard(true);
		assertTrue(new EngineSettings(dir, "", ini).arenaMultiboard());
		new EngineSettings(dir, "", ini).setArenaMultiboard(false);
		assertEquals(false, new EngineSettings(dir, "", ini).arenaMultiboard());
	}

	@Test
	void theButtonOfAMinimizedBoardTakesThePicturesThatOpenIt() {
		assertEquals("MultiboardMaximizeButton", MeleeUIMultiboard.arrowSkin(true));
		assertEquals("MultiboardMinimizeButton", MeleeUIMultiboard.arrowSkin(false));
	}

	@Test
	void onlyHeroArenaNarrowsTheBoard() {
		for (final TouchLayout layout : TouchLayout.values()) {
			assertEquals(layout == TouchLayout.HERO_ARENA, MeleeUIMultiboard.narrowedByScheme(layout), layout.name());
		}
	}

	@Test
	void anEmptyTrailingColumnLosesItsWidth() {
		final float[] widths = { 0.1f, 0.05f, 0.08f };
		MeleeUIMultiboard.narrowColumns(widths, new float[] { 0.1f, 0.04f, 0f }, 0.005f);
		assertEquals(0.1f, widths[0], 1e-6f);
		assertEquals(0.045f, widths[1], 1e-6f);
		assertEquals(0f, widths[2]);
	}

	@Test
	void aColumnShrinksToItsContentAndNeverGrows() {
		final float[] widths = { 0.12f, 0.03f };
		MeleeUIMultiboard.narrowColumns(widths, new float[] { 0.04f, 0.05f }, 0.005f);
		assertEquals(0.045f, widths[0], 1e-6f);
		assertEquals(0.03f, widths[1], 1e-6f);
	}

	@Test
	void anEmptyColumnBeforeContentKeepsOnlyThePadding() {
		final float[] widths = { 0.05f, 0.05f, 0.05f };
		MeleeUIMultiboard.narrowColumns(widths, new float[] { 0.02f, 0f, 0.03f }, 0.005f);
		assertEquals(0.025f, widths[0], 1e-6f);
		assertEquals(0.005f, widths[1], 1e-6f);
		assertEquals(0.035f, widths[2], 1e-6f);
	}

	@Test
	void aBoardWiderThanTheLimitIsSqueezedByTheSameShareInEveryColumn() {
		final float[] widths = { 0.2f, 0.1f, 0.2f };
		MeleeUIMultiboard.squeezeColumns(widths, 0.25f);
		assertEquals(0.1f, widths[0], 1e-6f);
		assertEquals(0.05f, widths[1], 1e-6f);
		assertEquals(0.1f, widths[2], 1e-6f);
	}

	@Test
	void aBoardWithinTheLimitIsLeftAlone() {
		final float[] widths = { 0.1f, 0.1f };
		MeleeUIMultiboard.squeezeColumns(widths, 0.28f);
		assertEquals(0.1f, widths[0], 0f);
		assertEquals(0.1f, widths[1], 0f);
		MeleeUIMultiboard.squeezeColumns(new float[2], 0.28f);
	}

	@Test
	void aBoardWithNoContentHasNoWidth() {
		final float[] widths = { 0.05f, 0.05f };
		MeleeUIMultiboard.narrowColumns(widths, new float[2], 0.005f);
		assertEquals(0f, widths[0]);
		assertEquals(0f, widths[1]);
	}

	@Test
	void aBoardThatFitsRightOfTheEnemyHeroesStandsLevelWithTheBar() {
		assertEquals(0.58f, MeleeUIMessages.arenaBoardTop(0.58f, 0.5f, 0.004f, 0.6f, 0.004f, 0.8f, 0.15f), 0f);
	}

	@Test
	void aBoardThatWouldCoverTheEnemyHeroesDropsBelowTheBar() {
		assertEquals(0.5f - 0.004f, MeleeUIMessages.arenaBoardTop(0.58f, 0.5f, 0.004f, 0.6f, 0.004f, 0.8f, 0.25f), 1e-6f);
	}

	@Test
	void aBoardThatJustTouchesTheGapStillDrops() {
		assertEquals(0.5f - 0.004f, MeleeUIMessages.arenaBoardTop(0.58f, 0.5f, 0.004f, 0.6f, 0.004f, 0.8f, 0.197f), 1e-6f);
		assertEquals(0.58f, MeleeUIMessages.arenaBoardTop(0.58f, 0.5f, 0.004f, 0.6f, 0.004f, 0.8f, 0.195f), 0f);
	}
}
