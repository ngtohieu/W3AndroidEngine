package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;

class ScriptDialogDimTest {
	/** The defeat dialog a game was left from stays open; the dim under it must not reach the score screen. */
	@Test
	void theScoreScreenIsNotDimmedForADialogLeftOpen() {
		final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
		final CScriptDialog dialog = TestObjects.allocate(CScriptDialog.class);
		TestObjects.set(dialog, "visible", true);
		final List<CScriptDialog> dialogs = new ArrayList<>();
		dialogs.add(dialog);
		TestObjects.set(ui, "scriptDialogs", dialogs);
		final MeleeScoreScreen scoreScreen = TestObjects.allocate(MeleeScoreScreen.class);
		TestObjects.set(ui, "scoreScreen", scoreScreen);
		final MeleeUICinematics cinematics = TestObjects.allocate(MeleeUICinematics.class);
		TestObjects.set(cinematics, "ui", ui);
		TestObjects.set(cinematics, "interfaceShown", true);
		assertTrue(cinematics.isScriptDialogDim());
		TestObjects.set(scoreScreen, "frame", new SimpleFrame("ScoreScreenFrame", null));
		assertFalse(cinematics.isScriptDialogDim());
	}

	@Test
	void theFirstButtonIsMarked() {
		try (InterfaceStage stage = new InterfaceStage(1280, 720, 1)) {
			final CScriptDialog dialog = stage.messages.createScriptDialog(null);
			for (int time = 0; time < 2; time++) {
				final List<Color> colors = new ArrayList<>();
				for (int i = 0; i < 3; i++) {
					final GlueTextButtonFrame button = stage.messages
							.createScriptDialogButton(dialog, "Button " + i, (char) 0).getButtonFrame();
					button.mouseEnter(null, null);
					button.mouseExit(null, null);
					colors.add(((StringFrame) button.getButtonText()).getColor());
				}
				final Color plain = new Color(0.99f, 0.827f, 0.0705f, 1);
				assertEquals(List.of(Color.WHITE, plain, plain), colors);
				stage.messages.clearDialog(dialog);
			}
		}
	}

	@Test
	void theClockIsDimmedWithTheButtons() {
		final List<Color> colors = new ArrayList<>();
		final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
		TestObjects.set(ui, "timeIndicator", new SpriteFrame("clock", null, null, null) {
			@Override
			public void setVertexColor(final Color color) {
				colors.add(color);
			}
		});
		for (final boolean dim : new boolean[] { false, true, true, false }) {
			TestObjects.call(ui, "dimClock", new Class<?>[] { boolean.class }, dim);
		}
		assertEquals(List.of(new Color(0.47f, 0.47f, 0.47f, 1), Color.WHITE), colors);
	}
}
