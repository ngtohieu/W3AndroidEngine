package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.input.touch.ScreenEdges;
import com.etheller.warsmash.input.touch.TouchHudEditor;
import com.etheller.warsmash.input.touch.TouchHudLayout;
import com.etheller.warsmash.input.touch.TouchHudLayout.Element;
import com.etheller.warsmash.input.touch.TouchHudPicture;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.testing.TestObjects;

/** Nothing of the interface lies under a cut-out or a rounded corner. */
class ScreenEdgesInGameTest {
	/** Width, height, corner radius, then a cut-out in one turn; the other turn is the same turned round. */
	private static final int[][] SCREENS = { { 2400, 1080, 90, 0, 490, 100, 590 }, { 2340, 1080, 0, 2240, 300, 2340, 780 },
			{ 2560, 1600, 60, 0, 0, 0, 0 }, { 2048, 1536, 40, 0, 0, 0, 0 }, { 2208, 1840, 80, 2090, 40, 2160, 110 } };

	@AfterEach
	void close() {
		ScreenEdges.show(ScreenEdges.NONE);
	}

	private static int[] turned(final int[] s) {
		return new int[] { s[0], s[1], s[2], s[0] - s[5], s[1] - s[6], s[0] - s[3], s[1] - s[4] };
	}

	/** Whether the rectangle, in pixels with y down, is clear of the cut-out and of the four corners. */
	private static void assertClear(final int[] s, final float x0, final float y0, final float x1, final float y1,
			final String what) {
		assertClear(s, x0, y0, x1, y1, 0, what);
	}

	/** @param rim how far from its top and bottom, in pixels, the rectangle shows nothing that a cut-out may not hide */
	private static void assertClear(final int[] s, final float x0, final float y0, final float x1, final float y1,
			final float rim, final String what) {
		final float slack = 0.6f;
		assertTrue((x0 >= -slack) && (x1 <= (s[0] + slack)), what + " leaves the screen: " + x0 + " to " + x1);
		assertFalse(((x0 + slack) < s[5]) && ((x1 - slack) > s[3]) && ((y0 + rim + slack) < s[6])
				&& ((y1 - rim - slack) > s[4]),
				what + " is under the cut-out: " + x0 + "," + y0 + " to " + x1 + "," + y1);
		for (final float x : new float[] { Math.max(0, x0), Math.max(0, s[0] - x1) }) {
			for (final float y : new float[] { Math.max(0, y0), Math.max(0, s[1] - y1) }) {
				if ((x < s[2]) && (y < s[2])) {
					assertTrue(Math.hypot(s[2] - x, s[2] - y) <= (s[2] + slack), what + " is under a corner: " + x + "," + y);
				}
			}
		}
	}

	private static void show(final int[] s) {
		ScreenEdges.show(ScreenEdges.of(s[0], s[1], s[2], s[3], s[4], s[5], s[6]));
	}

	/** As the viewport does it, whose matrices need the native library; y up. */
	private static Vector2 project(final HudViewport viewport, final float x, final float y) {
		final float left = viewport.getCamera().position.x - (viewport.getWorldWidth() / 2);
		final float bottom = viewport.getCamera().position.y - (viewport.getWorldHeight() / 2);
		return new Vector2(((x - left) * viewport.getScreenWidth()) / viewport.getWorldWidth(),
				((y - bottom) * viewport.getScreenHeight()) / viewport.getWorldHeight());
	}

	private static void inPixels(final HudViewport viewport, final int[] s, final float x, final float y, final float w,
			final float h, final float rim, final String what) {
		final Vector2 low = project(viewport, x, y);
		final Vector2 high = project(viewport, x + w, y + h);
		assertClear(s, low.x, s[1] - high.y, high.x, s[1] - low.y, rim, what);
	}

	@Test
	void theConsoleTheTouchButtonsAndTheArenaAreClear() throws IOException {
		for (final int[] screen : SCREENS) {
			for (final int[] s : new int[][] { screen, turned(screen) }) {
				for (final int percent : new int[] { 100, 125, 150 }) {
					for (final HudStage.Data data : new HudStage.Data[] { HudStage.Data.WIDE, HudStage.Data.PACKAGES }) {
						show(s);
						try (HudStage hud = new HudStage(s[0], s[1], percent, data, true, 3)) {
							check(hud, s, " at " + s[0] + "x" + s[1] + " from " + s[3] + ", " + percent + " %, " + data);
						}
					}
				}
			}
		}
	}

	private static void check(final HudStage hud, final int[] s, final String where) {
		final HudViewport viewport = hud.stage.viewport;
		final float[] screen = new float[HudScreen.SIZE];
		HudScreen.bounds(viewport, false, screen);
		final float shown = Math.min(viewport.getMinWorldHeight(), viewport.getWorldHeight());
		// The frame along its top and bottom is all that a cut-out no deeper than 2 % of the screen hides.
		inPixels(viewport, s, 0, 0, viewport.getMinWorldWidth(), shown, 0.02f * s[1], "the console and the bars" + where);
		final TouchHudEditor editor = new TouchHudEditor(new TouchHudLayout(), screen[7], screen[8], screen[2], screen[3],
				screen[4]);
		for (final Element element : new Element[] { Element.HEROES, Element.GROUPS, Element.IDLE, Element.SHIFT }) {
			final float[] r = editor.rect(element);
			inPixels(viewport, s, GameUI.convertX(viewport, r[0]), GameUI.convertY(viewport, r[1]),
					GameUI.convertX(viewport, r[2]), GameUI.convertY(viewport, r[3]), 0, element + where);
		}
		final HeroArenaHud console = (HeroArenaHud) TestObjects.get(hud.stage.ui, "arenaHud");
		final ArenaHudLayout arena = console.hudLayout();
		final float[][] boxes = { arena.minimap, arena.portrait, arena.hp, arena.inventory[0], arena.inventory[5] };
		for (int i = 0; i < boxes.length; i++) {
			final float[] b = boxes[i];
			assertClear(s, b[0], s[1] - b[1] - b[3], b[0] + b[2], s[1] - b[1], "arena box " + i + where);
		}
		for (final float[] c : new float[][] { arena.attack, arena.deny, arena.abilities[0], arena.abilities[3] }) {
			// The square inside the circle: a round button does not reach into its box's corners.
			final float half = c[2] * 0.7071f;
			assertClear(s, c[0] - half, s[1] - c[1] - half, c[0] + half, s[1] - c[1] + half, "a round button" + where);
			assertTrue(((c[0] + c[2]) <= (s[0] - arena.side)) && ((c[0] - c[2]) >= arena.side), "a round button" + where);
		}
		final TouchHudPicture picture = new TouchHudPicture(s[0] / (float) s[1], viewport.getChosenScale(), false);
		final float[] inPicture = picture.visible();
		assertEquals(screen[7], inPicture[7], 0.001f, "the launcher's picture" + where);
		assertEquals(screen[0], inPicture[0], 0.001f, "the launcher's picture" + where);
	}

	@Test
	void theInterfaceIsFittedAgainWhenTheEdgesChange() {
		try (InterfaceStage stage = new InterfaceStage(2400, 1080, 1.5f)) {
			assertFalse(stage.viewport.isOutdated());
			show(SCREENS[0]);
			assertTrue(stage.viewport.isOutdated());
			stage.viewport.update(2400, 1080);
			assertFalse(stage.viewport.isOutdated());
			assertEquals(100f / 2400, stage.viewport.getSideShare(), 0.0001f);
		}
	}

	/** The menus and the loading screen hang from the sides of the screen. */
	@Test
	void whatHangsFromTheSidesOfAMenuIsClear() {
		show(SCREENS[0]);
		try (InterfaceStage stage = new InterfaceStage(2400, 1080, 1)) {
			stage.viewport.centerOnDesign(stage.viewport.getCamera());
			stage.root.setWideRootInset(HudScreen.corner(stage.viewport));
			stage.root.setWideRoot(true);
			final Rectangle root = stage.root.getRenderBounds();
			inPixels(stage.viewport, SCREENS[0], root.x, root.y, root.width, root.height, 0, "the menu");
		}
	}
}
