package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.input.touch.TouchHudEditor;
import com.etheller.warsmash.input.touch.TouchHudGeometry;
import com.etheller.warsmash.input.touch.TouchHudLayout;
import com.etheller.warsmash.input.touch.TouchHudLayout.Element;
import com.etheller.warsmash.input.touch.TouchHudPicture;
import com.etheller.warsmash.testing.TestObjects;

/** The launcher's picture of the screen has every button at the share of the screen where the game has it. */
class TouchHudPictureTest {
	static {
		GdxNativesLoader.load();
	}

	private static final Element[] BUTTONS = { Element.GROUPS, Element.SHIFT, Element.IDLE, Element.HEROES };

	@Test
	void theButtonsAreWhereTheGameHasThem() {
		final TouchHudLayout moved = new TouchHudLayout();
		moved.set(Element.GROUPS, -0.06f, 0.02f, 0.8f);
		moved.set(Element.SHIFT, 0.1f, 0.05f, 1.3f);
		moved.set(Element.HEROES, 0.2f, -0.03f, 0.9f);
		for (final int[] size : new int[][] { { 2400, 1080 }, { 1920, 1080 }, { 2048, 1536 }, { 2208, 1840 },
				{ 1080, 1080 }, { 1080, 1200 } }) {
			for (final int percent : new int[] { 80, 100, 150 }) {
				for (final TouchHudLayout layout : new TouchHudLayout[] { new TouchHudLayout(), moved }) {
					compare(size[0], size[1], percent / 100f, layout);
				}
			}
		}
	}

	/** The stick and the block of round buttons, with both kinds of graphics, as the game's own editor has them. */
	@Test
	void theStickAndTheRoundButtonsAreWhereTheGameHasThem() throws IOException {
		final TouchHudLayout moved = new TouchHudLayout();
		moved.set(Element.STICK, 0.1f, 0.05f, 1.2f);
		moved.set(Element.ABILITIES, -0.1f, 0.05f, 0.9f);
		for (final HudStage.Data data : new HudStage.Data[] { HudStage.Data.WIDE, HudStage.Data.PACKAGES }) {
			for (final int[] size : HudPartsTest.SCREENS) {
				for (final int percent : new int[] { 80, 100, 150 }) {
					try (HudStage hud = new HudStage(size[0], size[1], percent, data, true, 3)) {
						final HeroArenaHud console = (HeroArenaHud) TestObjects.get(hud.stage.ui, "arenaHud");
						if (data.reforged) {
							((Texture[]) TestObjects.get(console, "raceNine"))[ArenaFrameRace.HUMAN] = TestObjects
									.allocate(Texture.class);
						}
						final float[] screen = new float[HudScreen.SIZE];
						HudScreen.bounds(hud.stage.viewport, data.reforged, screen);
						final float[] stick = new float[4];
						final ThumbRingView ring = TestObjects.allocate(ThumbRingView.class);
						TestObjects.set(ring, "uiViewport", hud.stage.viewport);
						ring.usualRect(hud.stage.viewport.getChosenScale(), screen, stick);
						final float[] block = new float[4];
						console.editorBlockUsual(block);
						for (final TouchHudLayout layout : new TouchHudLayout[] { new TouchHudLayout(), moved }) {
							final TouchHudEditor game = new TouchHudEditor(layout, screen[0], screen[1], screen[2], screen[3],
									screen[4]);
							game.setUsual(Element.STICK, stick[0], stick[1], stick[2], stick[3]);
							game.setUsual(Element.ABILITIES, block[0], block[1], block[2], block[3]);
							game.setDivider(console.divider());
							final TouchHudPicture picture = new TouchHudPicture(size[0] / (float) size[1], percent / 100f,
									data.reforged);
							final TouchHudEditor editor = picture.editor(layout);
							final HeroArenaPlaces places = new HeroArenaPlaces(picture, editor, size[0], size[1],
									Gdx.graphics.getPpiY(), Gdx.graphics.getDensity(), data.reforged);
							final String where = " at " + size[0] + "x" + size[1] + ", " + percent + " %, " + data;
							assertArrayEquals(game.rect(Element.STICK).clone(), editor.rect(Element.STICK), 0.0005f,
									"the stick" + where);
							assertArrayEquals(game.rect(Element.ABILITIES).clone(), editor.rect(Element.ABILITIES), 0.0005f,
									"the round buttons" + where);
							final float[] circle = new float[3];
							places.button(0, circle);
							final ArenaHudLayout inGame = console.hudLayout();
							assertEquals(inGame.attack[2] / inGame.block[2], circle[2], 0.001f, "Attack" + where);
							assertEquals((inGame.attack[0] - inGame.block[0]) / inGame.block[2], circle[0], 0.001f,
									"Attack" + where);
						}
					}
				}
			}
		}
	}

	private static void compare(final int width, final int height, final float scale, final TouchHudLayout layout) {
		final String where = width + "x" + height + " at " + scale;
		final HudViewport viewport = new HudViewport(1.6f, 1.2f, new OrthographicCamera());
		viewport.setRequestedScale(scale);
		final Graphics graphicsBefore = Gdx.graphics;
		final GL20 glBefore = Gdx.gl;
		Gdx.graphics = HudStage.screenOf(width, height);
		Gdx.gl = InterfaceStage.nothing(GL20.class);
		try {
			viewport.update(width, height, false);
		}
		finally {
			Gdx.graphics = graphicsBefore;
			Gdx.gl = glBefore;
		}
		viewport.centerOnDesign(viewport.getCamera());
		final float[] screen = new float[HudScreen.SIZE];
		HudScreen.bounds(viewport, false, screen);
		final TouchHudEditor game = new TouchHudEditor(layout, screen[0], screen[1], screen[2], screen[3], screen[4]);

		final TouchHudPicture picture = new TouchHudPicture(width / (float) height, scale, false);
		picture.fit(30, 50, 700, 400);
		assertTrue((picture.left() >= 29.99f) && (picture.right() <= 730.01f) && (picture.top() >= 49.99f)
				&& (picture.bottom() <= 450.01f), where);
		final float shownWidth = picture.right() - picture.left();
		final float shownHeight = picture.bottom() - picture.top();
		assertEquals(width / (float) height, shownWidth / shownHeight, 0.001f, where);
		final TouchHudEditor editor = picture.editor(layout);
		for (final Element element : BUTTONS) {
			final float[] in = game.rect(element);
			final float[] at = editor.rect(element);
			final String what = element + " on " + where;
			assertEquals((in[0] - screen[0]) / (screen[1] - screen[0]), (picture.x(at[0]) - picture.left()) / shownWidth,
					0.001f, what);
			assertEquals((screen[6] - in[1]) / (screen[6] - screen[5]), (picture.y(at[1]) - picture.top()) / shownHeight,
					0.001f, what);
			assertEquals(in[3] / (screen[6] - screen[5]), (at[3] * picture.unit()) / shownHeight, 0.001f, what);
			assertEquals(at[0], picture.designX(picture.x(at[0])), 0.0001f, what);
			assertEquals(at[1], picture.designY(picture.y(at[1])), 0.0001f, what);
		}
		assertEquals((screen[6] - TouchHudGeometry.freeBottom(false)) / (screen[6] - screen[5]),
				(picture.consoleTop() - picture.top()) / shownHeight, 0.001f, where);
	}
}
