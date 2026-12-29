package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;

/** A script that hides the interface hides all of it, in every touch layout, and nothing of it takes a press then. */
class HiddenInterfaceTest {
	private static final int STEP = 12;

	@TempDir
	Path saves;

	private GameFingers fingers(final HudStage.Data data, final TouchLayout layout) throws IOException {
		final HudStage hud = new HudStage(2400, 1080, 100, data, layout == TouchLayout.HERO_ARENA, 3,
				WindowFrames.all(0.4f));
		final GameFingers fingers = new GameFingers(new GameWindows(hud, 4, this.saves), layout);
		fingers.windows.cinematic();
		final SpriteFrame clock = TestObjects.allocate(SpriteFrame.class);
		TestObjects.set(clock, "childFrames", new ArrayList<>());
		TestObjects.set(fingers.ui, "timeIndicator", clock);
		fingers.ui.cinematics.enableUserUI(true);
		fingers.ui.cinematics.showInterface(true, 0);
		fingers.useGroups();
		return fingers;
	}

	private static Set<String> pressable(final GameFingers fingers) {
		final Set<String> found = new TreeSet<>();
		for (int x = STEP / 2; x < Gdx.graphics.getWidth(); x += STEP) {
			for (int y = STEP / 2; y < Gdx.graphics.getHeight(); y += STEP) {
				final Object under = fingers.under(x, y);
				if ((under != null) && !under.toString().startsWith("SLOT")) {
					found.add(under instanceof UIFrame ? ((UIFrame) under).getName() : under.toString());
				}
			}
		}
		return found;
	}

	private static List<TouchLayout> layouts() {
		return Arrays.asList(TouchLayout.values());
	}

	@Test
	void noButtonOfAHiddenInterfaceTakesAPress() throws IOException {
		for (final HudStage.Data data : HudStage.Data.values()) {
			for (final TouchLayout layout : layouts()) {
				if (layout == TouchLayout.HERO_ARENA) {
					continue;
				}
				try (GameFingers fingers = fingers(data, layout)) {
					final Set<String> before = pressable(fingers);
					assertTrue(before.contains("group or Shift 0"), before.toString());
					assertTrue(before.contains("the minimap"), before.toString());
					fingers.ui.cinematics.showInterface(false, 0);
					assertEquals(new TreeSet<>(), pressable(fingers), data + " " + layout);
					fingers.ui.cinematics.showInterface(true, 0);
					assertEquals(before, pressable(fingers), data + " " + layout);
				}
			}
		}
	}

	@Test
	void theGroupButtonsTakeNoPressFromTheCallThatHidesThem() throws IOException {
		for (final TouchLayout layout : layouts()) {
			try (GameFingers fingers = fingers(HudStage.Data.WIDE, layout)) {
				final float[] group = fingers.middle(fingers.windows.hud.part("group 0").at);
				final int x = Math.round(group[0]);
				final int y = Math.round(group[1]);
				assertTrue(fingers.ui.touchOverlaySlotAt(x, y) >= 0, layout.toString());
				fingers.ui.cinematics.showInterface(false, 2);
				assertEquals(-1, fingers.ui.touchOverlaySlotAt(x, y), layout.toString());
				if (TouchInputRouter.shiftShown()) {
					final float[] shift = fingers.middle(fingers.windows.hud.part("shift").at);
					assertEquals(-1, fingers.ui.touchOverlaySlotAt(Math.round(shift[0]), Math.round(shift[1])));
				}
				fingers.ui.cinematics.showInterface(true, 2);
				fingers.ui.cinematics.updateInterfaceFade(0.1f);
				assertTrue(fingers.ui.touchOverlaySlotAt(x, y) >= 0, layout.toString());
			}
		}
	}

	@Test
	void aGroupDraggedWhenACinematicBeginsIsKept() throws IOException {
		try (GameFingers fingers = fingers(HudStage.Data.WIDE, TouchLayout.SMART)) {
			final List<RenderUnit> group = new ArrayList<>();
			final RenderUnit unit = TestObjects.allocate(RenderUnit.class);
			TestObjects.set(unit, "simulationUnit", TestObjects.allocate(CUnit.class));
			group.add(unit);
			final List<List<RenderUnit>> groups = new ArrayList<>();
			for (int i = 0; i < ControlGroupBar.SLOT_COUNT; i++) {
				groups.add(group);
			}
			TestObjects.set(fingers.ui, "controlGroups", groups);
			fingers.ui.cinematics.showInterface(false, 0.5f);
			fingers.ui.dragControlGroupSlot(0, 10, 10, true);
			assertFalse(group.isEmpty());
		}
	}

	@Test
	void whatAScriptHidStaysAwayWhenItGivesThePlayerTheInterface() throws IOException {
		try (GameFingers fingers = fingers(HudStage.Data.WIDE, TouchLayout.SMART)) {
			final ScriptUiState state = fingers.ui.war3MapViewer.scriptUiState;
			final UIFrame[] hidden = { fingers.ui.consoleUI, fingers.ui.timeIndicator, fingers.ui.smashSimpleInfoPanel,
					fingers.ui.smashCommandButtons, fingers.ui.heroBar };
			state.setOriginFramesHidden(true);
			fingers.ui.cinematics.enableUserUI(true);
			fingers.ui.cinematics.showInterface(true, 0);
			for (final UIFrame frame : hidden) {
				assertFalse(frame.isVisible(), frame.getName());
			}
			assertFalse(fingers.ui.meleeUIMinimap.isVisible());
			fingers.ui.cinematics.showInterface(false, 0);
			state.setOriginFramesHidden(false);
			fingers.ui.originFramesShown();
			assertFalse(fingers.ui.consoleUI.isVisible(), "a cinematic keeps the console away");
			state.setOriginFramesHidden(true);
			fingers.ui.cinematics.showInterface(true, 0);
			state.setOriginFramesHidden(false);
			fingers.ui.originFramesShown();
			for (final UIFrame frame : hidden) {
				assertTrue(frame.isVisible(), frame.getName());
			}
		}
	}

	@Test
	void everyPartOfTheInterfaceIsOffTheScreen() throws IOException {
		for (final TouchLayout layout : layouts()) {
			for (final float fade : new float[] { 0, 0.5f }) {
				try (GameFingers fingers = fingers(HudStage.Data.WIDE, layout)) {
					fingers.ui.cinematics.showInterface(false, fade);
					fingers.ui.cinematics.updateInterfaceFade(1);
					assertEquals(0, fingers.ui.cinematics.getGameInterfaceAlpha());
					final String at = layout + " " + fade;
					for (final UIFrame frame : new UIFrame[] { fingers.ui.consoleUI, fingers.ui.resourceBar,
							fingers.ui.timeIndicator, fingers.ui.minimapButtonBar, fingers.ui.smashSimpleInfoPanel,
							fingers.ui.smashCommandButtons, fingers.ui.upperButtonBar, fingers.ui.heroBar }) {
						assertFalse(frame.isVisible(), frame.getName() + " " + at);
					}
					assertFalse(fingers.ui.meleeUIMinimap.isVisible(), at);
					assertTrue(fingers.ui.cinematicPanel.isVisible(), at);
				}
			}
		}
	}
}
