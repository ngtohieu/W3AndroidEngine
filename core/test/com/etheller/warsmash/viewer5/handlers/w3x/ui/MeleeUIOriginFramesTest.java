package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.testing.TestObjects;

class MeleeUIOriginFramesTest {
	@Test
	void theLabelOfTheBuffBarIsNumberTwentyTwo() {
		final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
		TestObjects.set(ui, "rootFrame", TestObjects.allocate(GameUI.class));
		final MeleeUIInfoPanel panel = new MeleeUIInfoPanel(ui);
		TestObjects.set(ui, "infoPanel", panel);
		final StringFrame label = TestObjects.allocate(StringFrame.class);
		TestObjects.set(panel, "smashBuffStatusBar", label);
		final MeleeUIOriginFrames frames = new MeleeUIOriginFrames(ui);
		assertSame(label, frames.get(22, 0));
		assertNull(frames.get(23, 0));
	}
}
