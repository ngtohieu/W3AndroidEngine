package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.etheller.warsmash.input.touch.TouchHudGeometry;
import com.etheller.warsmash.input.touch.TouchSettings;

class HudViewportTest {
	private GL20 oldGl;
	private Graphics oldGraphics;

	@BeforeEach
	void screen() {
		this.oldGl = Gdx.gl;
		this.oldGraphics = Gdx.graphics;
		Gdx.gl = stub(GL20.class);
		Gdx.graphics = stub(Graphics.class);
	}

	@AfterEach
	void restore() {
		Gdx.gl = this.oldGl;
		Gdx.graphics = this.oldGraphics;
	}

	private static <T> T stub(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method,
				args) -> {
			final Class<?> result = method.getReturnType();
			return result == int.class ? (Object) 0 : result == boolean.class ? (Object) false
					: result == float.class ? (Object) 0f : null;
		}));
	}

	private static HudViewport viewport(final boolean stretched, final float requested, final int width,
			final int height) {
		final HudViewport viewport = new HudViewport(1600, 1200, new OrthographicCamera() {
			@Override
			public void update(final boolean updateFrustum) {
				// The matrices need the native library.
			}
		});
		viewport.setStretched(stretched);
		viewport.setRequestedScale(requested);
		viewport.update(width, height, false);
		return viewport;
	}

	/** The stretched console is as wide as the screen at its own size, so a larger one would lose both its sides. */
	@Test
	void theWholeStretchedConsoleStaysOnTheScreen() {
		for (final int[] screen : new int[][] { { 1600, 720 }, { 1920, 1080 }, { 1024, 768 } }) {
			for (final float requested : new float[] { 1, 1.2f, 1.5f }) {
				final HudViewport viewport = viewport(true, requested, screen[0], screen[1]);
				assertEquals(1600, viewport.getWorldWidth(), 0.01f);
				assertEquals(1200, viewport.getWorldHeight(), 0.01f);
				assertEquals(1, viewport.getScale(), 0.0001f);
			}
		}
	}

	@Test
	void theCenteredConsoleGrowsAsFarAsTheScreenIsWide() {
		assertEquals(1.2f, viewport(false, 1.2f, 1600, 720).getScale(), 0.0001f);
		assertEquals(1, viewport(false, 1.2f, 1024, 768).getScale(), 0.0001f);
		assertTrue(viewport(false, 1.5f, 1920, 1080).getWorldWidth() >= 1600);
	}

	private static float wideness(final float aspect) {
		return aspect / (4f / 3f);
	}

	@Test
	void stretchedDesignIsNeverEnlarged() {
		assertEquals(1, HudViewport.scaleFor(true, 1.5f, wideness(16f / 9f)));
		assertEquals(1, HudViewport.scaleFor(true, 1, wideness(16f / 9f)));
	}

	@Test
	void theSizesOfferedEndAtTheFirstThatFillsTheScreen() {
		assertEquals(100, TouchHudGeometry.largestPercent(4f / 3f));
		assertEquals(100, TouchHudGeometry.largestPercent(1.25f));
		assertEquals(120, TouchHudGeometry.largestPercent(1.6f));
		assertEquals(135, TouchHudGeometry.largestPercent(16f / 9f));
		assertEquals(150, TouchHudGeometry.largestPercent(20f / 9f));
		for (float aspect = 1.2f; aspect < 2.5f; aspect += 0.01f) {
			final int largest = TouchHudGeometry.largestPercent(aspect);
			final float most = HudViewport.scaleFor(false, TouchSettings.MAX_HUD_SCALE, wideness(aspect));
			assertEquals(most, HudViewport.scaleFor(false, largest / 100f, wideness(aspect)), 0.001f, "at " + aspect);
			for (int percent = TouchSettings.MIN_HUD_PERCENT; percent < largest; percent += TouchSettings.HUD_STEP_PERCENT) {
				assertTrue(HudViewport.scaleFor(false, percent / 100f, wideness(aspect)) < most,
						percent + " is not the largest yet at " + aspect);
			}
		}
	}

	@Test
	void aScreenTooNarrowForTheLargestSizeIsToldSo() {
		assertTrue(TouchHudGeometry.endsEarly(1.6f));
		assertTrue(TouchHudGeometry.endsEarly(16f / 9f));
		assertTrue(TouchHudGeometry.endsEarly(4f / 3f));
		assertFalse(TouchHudGeometry.endsEarly(20f / 9f));
	}

	@Test
	void theSliderTellsTheSizeShownAndKeepsALargerWish() {
		final float wide = 16f / 9f;
		assertEquals(133, TouchHudGeometry.shownPercent(wide, 135));
		assertEquals(130, TouchHudGeometry.shownPercent(wide, 130));
		assertEquals(150, TouchHudGeometry.shownPercent(20f / 9f, 150));
		assertEquals(100, TouchHudGeometry.shownPercent(1.25f, 150));
		assertEquals(150, TouchHudGeometry.keptPercent(wide, 150, 135), "let go where it stood");
		assertEquals(120, TouchHudGeometry.keptPercent(wide, 150, 120));
		assertEquals(135, TouchHudGeometry.keptPercent(wide, 110, 135));
	}

	@Test
	void designIsNeverWiderThanTheScreen() {
		assertEquals(1.2f, HudViewport.scaleFor(false, 1.5f, wideness(1.6f)), 0.0001f);
		assertEquals(1.25f, HudViewport.scaleFor(false, 1.25f, wideness(16f / 9f)), 0.0001f);
	}

	@Test
	void screenNarrowerThanTheDesignKeepsTheNormalSize() {
		assertEquals(1, HudViewport.scaleFor(false, 1.5f, wideness(1.25f)));
	}
}
