package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

public class SkinChoiceTest {
	@Test
	void withoutAChoiceTheSkinFollowsTheData() {
		assertEquals(SkinArt.REFORGED_SKIN, SkinChoice.resolve(null, true));
		assertEquals(SkinArt.CLASSIC_SKIN, SkinChoice.resolve(null, false));
		assertEquals(SkinArt.CLASSIC_SKIN, SkinChoice.resolve("", false));
	}

	@Test
	void aClassicChoiceWinsOverReforgedData() {
		assertEquals(SkinArt.CLASSIC_SKIN, SkinChoice.resolve(SkinArt.CLASSIC_SKIN, true));
		assertEquals(SkinArt.CLASSIC_SKIN, SkinChoice.resolve(SkinArt.CLASSIC_SKIN, false));
	}

	@Test
	void aReforgedChoiceNeedsTheReforgedInterfaceInTheData() {
		assertEquals(SkinArt.REFORGED_SKIN, SkinChoice.resolve(SkinArt.REFORGED_SKIN, true));
		assertEquals(SkinArt.CLASSIC_SKIN, SkinChoice.resolve(SkinArt.REFORGED_SKIN, false));
	}

	@Test
	void onlySkinNamesCountAsChosen() {
		assertTrue(SkinChoice.isChosen(SkinArt.CLASSIC_SKIN));
		assertTrue(SkinChoice.isChosen(SkinArt.REFORGED_SKIN));
		assertFalse(SkinChoice.isChosen(null));
		assertFalse(SkinChoice.isChosen("auto"));
	}

	@Test
	void aForsakenKingdomChoiceNeedsItsArtAndFallsBackToReforged() {
		assertTrue(SkinChoice.isChosen(SkinArt.FORSAKEN_SKIN));
		assertEquals(SkinArt.FORSAKEN_SKIN, SkinChoice.resolve(SkinArt.FORSAKEN_SKIN, true, true));
		assertEquals(SkinArt.REFORGED_SKIN, SkinChoice.resolve(SkinArt.FORSAKEN_SKIN, true, false));
		assertEquals(SkinArt.CLASSIC_SKIN, SkinChoice.resolve(SkinArt.FORSAKEN_SKIN, false, false));
	}

	@Test
	void dataWithTheForsakenKingdomArtChangesNoOtherChoice() {
		assertEquals(SkinArt.REFORGED_SKIN, SkinChoice.resolve(null, true, true));
		assertEquals(SkinArt.REFORGED_SKIN, SkinChoice.resolve(SkinArt.REFORGED_SKIN, true, true));
		assertEquals(SkinArt.CLASSIC_SKIN, SkinChoice.resolve(SkinArt.CLASSIC_SKIN, true, true));
	}

	@Test
	void theGameIsGivenReforgedForTheForsakenKingdomSkin() {
		assertEquals(SkinArt.REFORGED_SKIN, SkinArt.gameSkin(SkinArt.FORSAKEN_SKIN));
		assertEquals(SkinArt.CLASSIC_SKIN, SkinArt.gameSkin(SkinArt.CLASSIC_SKIN));
	}

	@Test
	void aFrameHardlyWiderThanItsCornersLeavesTheOrnamentOut() {
		assertTrue(SkinArt.middleCut(83, 28.5f));
		assertTrue(SkinArt.middleCut(60, 30));
		assertFalse(SkinArt.middleCut(120, 30));
		assertFalse(SkinArt.middleCut(188, 28.5f));
	}
}
