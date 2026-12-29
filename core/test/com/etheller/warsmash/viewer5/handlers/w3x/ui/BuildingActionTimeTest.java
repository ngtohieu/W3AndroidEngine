package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.SimpleStatusBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UnitDetailsModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** The word over the bar of a building that trains, builds or researches, and the seconds behind it. */
class BuildingActionTimeTest {
	private static final int BUILDING = 100;

	private static SimpleStatusBarFrame bar(final InterfaceStage stage, final boolean shown) {
		final SimpleStatusBarFrame bar = new SimpleStatusBarFrame("Bar", stage.root, false, false, 0);
		bar.setWidth(GameUI.convertX(stage.viewport, 0.10538f));
		bar.setVisible(shown);
		return bar;
	}

	private static StringFrame label(final InterfaceStage stage) {
		return stage.root.createStringFrame("Label", stage.root, Color.WHITE, TextJustify.CENTER, TextJustify.MIDDLE, 0.011f);
	}

	private static void say(final MeleeUI ui, final StringFrame label, final String key, final UnitDetailsModel d) {
		TestObjects.call(ui.infoPanel, "showAction",
				new Class<?>[] { StringFrame.class, String.class, UnitDetailsModel.class }, label, key, d);
	}

	@Test
	void theSecondsFollowTheWordAndGoWhileTheWorkStands() throws IOException {
		try (HudStage hud = new HudStage(1600, 1200, 100, HudStage.Data.OLD, false, 3)) {
			hud.setHeroes(1);
			final MeleeUI ui = hud.stage.ui;
			hud.stage.root.getTemplates().putOverride("TRAINING", "Training");
			final CUnit building = TestObjects.allocate(CUnit.class);
			TestObjects.set(building, "handleId", BUILDING);
			final RenderUnit shown = TestObjects.allocate(RenderUnit.class);
			TestObjects.set(shown, "simulationUnit", building);
			ui.selectedUnit = shown;
			ui.goldIcon = bar(hud.stage, false);
			ui.simpleBuildTimeIndicator = bar(hud.stage, false);
			ui.simpleProgressIndicator = bar(hud.stage, false);
			ui.simpleBuildingBuildTimeIndicator = bar(hud.stage, true);
			ui.simpleBuildingBuildingActionLabel = label(hud.stage);
			final UiFrameState state = new UiFrameState();
			state.activeUnit = BUILDING;
			state.active.unitHandle = BUILDING;
			TestObjects.set(ui.infoPanel, "shownActiveUnit", BUILDING);
			TestObjects.set(ui.infoPanel, "shownLayoutVersion", state.commandCard.layoutVersion);
			final UiFrameSource source = (UiFrameSource) TestObjects.get(ui.commands, "frames");
			final StringFrame label = ui.simpleBuildingBuildingActionLabel;
			say(ui, label, "TRAINING", state.active);
			assertEquals("Training", label.getText());
			final float[] left = { 18.2f, 18.01f, 18, 0.4f, 0 };
			final String[] texts = { "Training (19s)", "Training (19s)", "Training (18s)", "Training (1s)", "Training" };
			for (int i = 0; i < left.length; i++) {
				state.active.queueSecondsLeft = left[i];
				source.present(state);
				final String before = label.getText();
				ui.infoPanel.updateBuildTimeIndicators();
				assertEquals(texts[i], label.getText());
				if (texts[i].equals(before)) {
					assertSame(before, label.getText(), "made again");
				}
			}
		}
	}

	@Test
	void aLongWordWithItsSecondsStaysOverTheBar() throws IOException {
		try (HudStage hud = new HudStage(1600, 1200, 100, HudStage.Data.OLD, false, 3)) {
			final MeleeUI ui = hud.stage.ui;
			hud.stage.root.getTemplates().putOverride("CONSTRUCTING", "Wird gerade ausgebaut");
			ui.simpleBuildTimeIndicator = bar(hud.stage, true);
			final StringFrame label = label(hud.stage);
			final UnitDetailsModel d = new UnitDetailsModel();
			say(ui, label, "CONSTRUCTING", d);
			assertSame(label.getOwnFont(), label.getFrameFont(), "the word alone is as it was");
			d.queueSecondsLeft = 119.5f;
			say(ui, label, "CONSTRUCTING", d);
			assertEquals("Wird gerade ausgebaut (120s)", label.getText());
			assertTrue(label.getPredictedViewportWidth() <= ui.simpleBuildTimeIndicator.getAssignedWidth());
			d.queueSecondsLeft = 0;
			say(ui, label, "CONSTRUCTING", d);
			assertSame(label.getOwnFont(), label.getFrameFont());
		}
	}
}
