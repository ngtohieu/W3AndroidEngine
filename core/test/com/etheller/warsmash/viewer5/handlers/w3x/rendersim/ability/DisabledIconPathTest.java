package com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.ImageUtils;

class DisabledIconPathTest {
	private static final String PREFIX = "ReplaceableTextures\\CommandButtonsDisabled\\";

	@Test
	void anIconGetsTheDisabledArtOfTheSameName() {
		assertEquals(PREFIX + "DISBTNFootman.blp",
				AbilityDataUI.disable("ReplaceableTextures\\CommandButtons\\BTNFootman.blp", PREFIX));
	}

	@Test
	void dataWithoutArtShowsThePlaceholder() {
		assertEquals(ImageUtils.DEFAULT_ICON_PATH, AbilityDataUI.orTemp(""));
		assertEquals("own.blp", AbilityDataUI.orTemp("own.blp"));
	}

	@Test
	void anAbilityWithoutArtHasNoDisabledArt() {
		assertEquals("", AbilityDataUI.disable("", PREFIX));
	}
}
