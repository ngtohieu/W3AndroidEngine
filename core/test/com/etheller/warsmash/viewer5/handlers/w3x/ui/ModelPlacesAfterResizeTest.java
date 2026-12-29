package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Scene;

/** The portrait's model is drawn in window pixels: its place follows a window that changes while the game runs. */
class ModelPlacesAfterResizeTest {
	/** A resized window, a phone that is unfolded, turned and shared with another app. */
	private static final int[][] SHAPES = { { 1920, 1080 }, { 1480, 924 }, { 2208, 1840 }, { 1080, 2400 }, { 1200, 1080 },
			{ 1920, 1080 } };

	@Test
	void thePortraitStaysInItsSlot() throws IOException {
		GdxNativesLoader.load();
		try (HudStage hud = new HudStage(1920, 1080, 200, HudStage.Data.WIDE, false, 0)) {
			final OrthographicCamera camera = new OrthographicCamera();
			hud.stage.viewport.setCamera(camera);
			hud.resize(1920, 1080);
			// as every frame drawn does
			camera.update();
			for (final int[] shape : SHAPES) {
				hud.resize(shape[0], shape[1]);
				final Rectangle slot = hud.stage.ui.infoPanel.defaultPortraitBounds(new Rectangle());
				final Rectangle screen = hud.stage.screen();
				final float pixels = shape[0] / screen.width;
				// a screen higher than 4:3 shows the design in its middle
				final float bottom = Math.min(0, (1200 - screen.height) / 2);
				final Rectangle model = ((Scene) TestObjects.get(hud.stage.ui.portrait, "portraitScene")).camera.rect;
				final String at = " at " + shape[0] + "x" + shape[1];
				assertEquals(hud.stage.viewport.getScreenX() + ((slot.x - screen.x) * pixels), model.x, 1.5f, "left" + at);
				assertEquals(hud.stage.viewport.getScreenY() + ((slot.y - bottom) * pixels), model.y, 1.5f, "bottom" + at);
				assertEquals(slot.width * pixels, model.width, 1.5f, "width" + at);
				assertEquals(slot.height * pixels, model.height, 1.5f, "height" + at);
				camera.update();
			}
		}
	}
}
