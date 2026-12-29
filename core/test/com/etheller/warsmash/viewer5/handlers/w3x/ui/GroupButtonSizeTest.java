package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.input.touch.ControlScheme;
import com.etheller.warsmash.input.touch.TouchHudLayout;
import com.etheller.warsmash.input.touch.TouchHudLayout.Element;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CLeaderboard;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog;

/** The chosen size of the control group buttons: they grow as far as they lie over nothing else, and so do their taps. */
class GroupButtonSizeTest {
	private static final int GROUPS = 10;
	private static final float[] SIZES = { 1.1f, 1.3f, 1.6f, 2 };

	@TempDir
	Path saves;

	private interface Check {
		void on(HudStage hud, String at);
	}

	private static void everywhere(final Check check) throws IOException {
		for (final boolean arena : new boolean[] { false, true }) {
			for (final HudStage.Data data : HudStage.Data.values()) {
				for (final int[] screen : HudPartsTest.SCREENS) {
					for (final int size : new int[] { 100, 125, 150 }) {
						try (HudStage hud = new HudStage(screen[0], screen[1], size, data, arena, 7)) {
							check.on(hud, " at " + screen[0] + "x" + screen[1] + ", " + size + " %, " + data
									+ (arena ? ", Hero Arena" : ""));
						}
					}
				}
			}
		}
	}

	private static TouchHudLayout[] layouts(final boolean arena) {
		final TouchHudLayout usual = new TouchHudLayout();
		if (arena) {
			return new TouchHudLayout[] { usual };
		}
		final TouchHudLayout mirrored = new TouchHudLayout();
		mirrored.setMirrored(true);
		final TouchHudLayout besideHeroes = new TouchHudLayout();
		besideHeroes.set(Element.GROUPS, -0.6f, 0, 1);
		final TouchHudLayout small = new TouchHudLayout();
		small.set(Element.GROUPS, -0.1f, -0.03f, 0.7f);
		return new TouchHudLayout[] { usual, mirrored, besideHeroes, small };
	}

	/** What the group buttons lie over, and which of them are not whole on the screen. */
	private static Set<String> faults(final HudStage hud, final String at) {
		final Set<String> faults = new TreeSet<>();
		for (int group = 0; group < GROUPS; group++) {
			final HudStage.Part button = hud.part("group " + group);
			if (HudPartsTest.outside(hud.screen(), button.at) > HudPartsTest.SLACK) {
				faults.add(button.name + " off the screen" + at);
			}
			for (final HudStage.Part other : hud.parts()) {
				if ((other != button) && !other.name.equals("FPS text")
						&& (hud.overlap(button, other) > HudPartsTest.SLACK)) {
					faults.add(button.name + " over " + other.name + at);
				}
			}
		}
		return faults;
	}

	@Test
	void largerButtonsStayOnTheScreenAndClearOfEverythingElse() throws IOException {
		final Set<String> faults = new TreeSet<>();
		everywhere((hud, at) -> {
			for (final TouchHudLayout layout : layouts(hud.arena)) {
				hud.setGroupButtons(1, layout);
				final Set<String> usual = faults(hud, at);
				for (final float size : SIZES) {
					hud.setGroupButtons(size, layout);
					final Set<String> larger = faults(hud, at);
					larger.removeAll(usual);
					faults.addAll(larger);
				}
			}
		});
		HudPartsTest.none(faults);
	}

	@Test
	void theButtonsGrowWithTheChosenSizeAndStandInMoreColumnsWhereOneHasNoRoom() throws IOException {
		everywhere((hud, at) -> {
			final Rectangle usual = hud.part("group 0").at;
			float before = usual.height;
			for (final float size : SIZES) {
				hud.setGroupButtons(size, new TouchHudLayout());
				final Rectangle now = hud.part("group 0").at;
				assertTrue(now.height >= (before - 1e-6f), size + at);
				before = now.height;
				if (!hud.arena) {
					assertEquals(usual.height * size, now.height, 1e-5f, size + at);
				}
			}
			assertTrue(before > (usual.height * 1.2f), before + " from " + usual.height + at);
			if (!hud.arena) {
				assertTrue(hud.part("group 9").at.x < (hud.part("group 0").at.x - usual.width), at);
			}
			hud.setGroupButtons(1, new TouchHudLayout());
			assertEquals(usual, hud.part("group 0").at, at);
			assertEquals(usual.x, hud.part("group 9").at.x, 0, at);
		});
	}

	@Test
	void aTapAnywhereOnALargerButtonIsItsOwn() throws IOException {
		for (final TouchLayout layout : new TouchLayout[] { TouchLayout.SMART, TouchLayout.HERO_ARENA }) {
			final boolean arena = layout == TouchLayout.HERO_ARENA;
			for (final boolean mirrored : arena ? new boolean[] { false } : new boolean[] { false, true }) {
				final HudStage hud = new HudStage(2400, 1080, 100, HudStage.Data.WIDE, arena, 3, WindowFrames.all(0.4f));
				try (GameFingers fingers = new GameFingers(new GameWindows(hud, 4, this.saves), layout)) {
					final TouchHudLayout places = new TouchHudLayout();
					places.setMirrored(mirrored);
					hud.setGroupButtons(1.6f, places);
					assertEquals(1.6f, TouchInputRouter.groupButtonScale());
					fingers.useGroups();
					final ControlGroupBar bar = fingers.ui.groups.getControlGroupBar();
					for (int group = 0; group < GROUPS; group++) {
						final Rectangle at = hud.part("group " + group).at;
						for (final float x : new float[] { 0.04f, 0.5f, 0.96f }) {
							for (final float y : new float[] { 0.04f, 0.5f, 0.96f }) {
								final float[] point = fingers.point(at, x, y);
								final int px = Math.round(point[0]);
								final int py = Math.round(point[1]);
								assertEquals(group, bar.slotAt(px, py), layout + " " + mirrored);
								assertTrue(bar.overColumn(px, py), layout + " " + mirrored);
							}
						}
					}
					final Rectangle first = hud.part("group 0").at;
					final float[] beside = fingers.point(first, mirrored ? -0.3f : 1.3f, 0.5f);
					assertFalse(bar.overColumn(Math.round(beside[0]), Math.round(beside[1])));
				}
			}
		}
	}

	@Test
	void theBoardsStandBesideTheInnermostColumn() throws IOException {
		try (HudStage hud = new HudStage(2400, 1080, 100, HudStage.Data.WIDE, false, 3, WindowFrames.all(0.4f));
				GameFingers fingers = new GameFingers(new GameWindows(hud, 4, this.saves), TouchLayout.SMART)) {
			fingers.useGroups();
			final float usual = fingers.ui.groups.getControlGroupBar().columnLeft();
			hud.setGroupButtons(2, new TouchHudLayout());
			fingers.useGroups();
			final float now = fingers.ui.groups.getControlGroupBar().columnLeft();
			assertTrue(now < usual, now + " " + usual);
			final float inner = hud.part("group 9").at.x;
			assertTrue(now < com.etheller.warsmash.parsers.fdf.GameUI.convertX(hud.stage.viewport, inner));
		}
	}

	private static CTimerDialog timer(final InterfaceStage stage) {
		final CTimerDialog dialog = stage.messages.createTimerDialog(null);
		dialog.setTitle("Wave", Runnable::run);
		dialog.setVisible(true, Runnable::run);
		return dialog;
	}

	private static Rectangle bounds(final CTimerDialog dialog) {
		return ((AbstractRenderableFrame) dialog.getFrame()).getRenderBounds();
	}

	private static float topButton(final ControlGroupBar bar) {
		bar.columnLeft();
		return (float) TestObjects.call(bar, "columnTop", new Class<?>[0]);
	}

	@Test
	void withMouseAndKeyboardTheTimersHaveTheCornerAndTheButtonsStartBelowThem() throws IOException {
		try (HudStage hud = new HudStage(1280, 720, 100, HudStage.Data.WIDE, false, 3, WindowFrames.all(0.4f));
				GameFingers fingers = new GameFingers(new GameWindows(hud, 4, this.saves), TouchLayout.SMART)) {
			TouchInputRouter.installedRouter().setScheme(ControlScheme.MOUSE_KEYBOARD);
			fingers.useGroups();
			final InterfaceStage stage = hud.stage;
			final ControlGroupBar bar = stage.ui.groups.getControlGroupBar();
			final float usualTop = topButton(bar);
			stage.frame();
			assertEquals(usualTop, topButton(bar));
			final CTimerDialog first = timer(stage);
			final CTimerDialog second = timer(stage);
			stage.frame();
			final Rectangle screen = stage.screen();
			final Rectangle right = bounds(first);
			// 1280 pixels are 1.0667 of the interface's units wide: 7 pixels to the edge.
			assertEquals(7, ((screen.x + screen.width) - (right.x + right.width)) * 1280 / screen.width, 0.5f);
			assertTrue((bounds(second).x + bounds(second).width) < right.x);
			assertTrue(topButton(bar) < right.y, topButton(bar) + " " + right);
			assertTrue(topButton(bar) > (right.y - (0.1f * screen.height)), topButton(bar) + " " + right);
			first.setVisible(false, Runnable::run);
			second.setVisible(false, Runnable::run);
			stage.frame();
			assertEquals(usualTop, topButton(bar));
		}
	}

	private static void leaderboard(final InterfaceStage stage, final int rows) {
		final CLeaderboard board = new CLeaderboard();
		board.setLabel("Leaders");
		for (int i = 0; i < rows; i++) {
			board.addItem("Name " + i, i, -2 - i);
		}
		stage.messages.setLeaderboard(board);
	}

	@Test
	void withMouseAndKeyboardALeaderboardHasTheCornerUnderTheTimers() throws IOException {
		try (HudStage hud = new HudStage(1280, 720, 100, HudStage.Data.WIDE, false, 3, WindowFrames.all(0.4f));
				GameFingers fingers = new GameFingers(new GameWindows(hud, 4, this.saves), TouchLayout.SMART)) {
			fingers.useGroups();
			final InterfaceStage stage = hud.stage;
			final ControlGroupBar bar = stage.ui.groups.getControlGroupBar();
			final Rectangle screen = stage.screen();
			final float pixel = screen.height / 720;
			leaderboard(stage, 3);
			stage.frame();
			final Rectangle board = ((AbstractRenderableFrame) stage.root.getFrameByName("Leaderboard", 0))
					.getRenderBounds();
			assertEquals(bar.columnLeft(), board.x + board.width, 0.1f, "touch");
			TouchInputRouter.installedRouter().setScheme(ControlScheme.MOUSE_KEYBOARD);
			stage.frame();
			final float corner = board.x + board.width;
			final float top = board.y + board.height;
			assertEquals(7, ((screen.x + screen.width) - corner) / pixel, 0.5f);
			assertTrue(topButton(bar) < board.y, topButton(bar) + " " + board);
			final CTimerDialog dialog = timer(stage);
			stage.frame();
			assertEquals(corner, bounds(dialog).x + bounds(dialog).width, 0.1f);
			assertEquals(top, bounds(dialog).y + bounds(dialog).height, 0.1f);
			assertEquals(corner, board.x + board.width, 0.1f);
			assertEquals(38, (top - (board.y + board.height)) / pixel, 0.5f);
			assertTrue(topButton(bar) < board.y, topButton(bar) + " " + board);
			leaderboard(stage, 24);
			stage.frame();
			stage.frame();
			assertEquals(bar.columnLeft(), board.x + board.width, 0.1f, "a long one leaves the buttons no room");
		}
	}

	@Test
	void underTheTouchSchemeTheTimersStandBesideTheButtons() throws IOException {
		try (HudStage hud = new HudStage(1280, 720, 100, HudStage.Data.WIDE, false, 3, WindowFrames.all(0.4f));
				GameFingers fingers = new GameFingers(new GameWindows(hud, 4, this.saves), TouchLayout.SMART)) {
			fingers.useGroups();
			final ControlGroupBar bar = hud.stage.ui.groups.getControlGroupBar();
			final float usualTop = topButton(bar);
			final CTimerDialog dialog = timer(hud.stage);
			hud.stage.frame();
			final Rectangle at = bounds(dialog);
			assertEquals(bar.columnLeft(), at.x + at.width, 0.1f);
			assertEquals(usualTop, topButton(bar));
		}
	}
}
