package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.utils.viewport.FitViewport;
import com.etheller.warsmash.parsers.fdf.GameUI;

class TextTagSizeTest {
	@Test
	void aTagsHeightIsAPartOfTheScreens() {
		assertEquals(24.84f, GameUI.convertY(new FitViewport(1440, 1080), MeleeUI.textTagSize(0.023f)), 0.001f);
	}
}
