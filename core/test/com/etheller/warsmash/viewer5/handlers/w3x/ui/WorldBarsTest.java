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

import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UnitFrameState;

/** The bars over units. */
class WorldBarsTest {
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

	@Test
	void aBarKeepsItsSizeAgainstTheWorldWhenTheWindowChangesShape() {
		// The design is as high as the window was when the game began: in a 16:9 window the widths are as before.
		assertEquals((108f * 1920) / 2560, MeleeUITooltips.worldBarWidth(108, 1080), 0.001f);
		final HudViewport viewport = new HudViewport(1440, 1080, new OrthographicCamera() {
			@Override
			public void update(final boolean updateFrustum) {
				// The matrices need the native library.
			}
		});
		final float[][] windows = { { 1920, 1080 }, { 1440, 1080 }, { 2520, 1080 }, { 3440, 1369 } };
		for (final float[] window : windows) {
			viewport.update((int) window[0], (int) window[1], false);
			final float pixels = window[1] / viewport.getWorldHeight();
			// The world is as large in pixels as the window is high.
			assertEquals((108f * window[1]) / 1440,
					MeleeUITooltips.worldBarWidth(108, viewport.getMinWorldHeight()) * pixels, 0.01f);
			assertEquals((MeleeUITooltips.heroBarWidth(1080) * window[1]) / 1080,
					MeleeUITooltips.heroBarWidth(viewport.getMinWorldHeight()) * pixels, 0.01f);
		}
	}

	@Test
	void anIllusionHasTheHeroBarForThoseWhoCannotKnowItIsOne() {
		assertTrue(UnitFrameState.showsHeroBar(true, false, true));
		assertTrue(UnitFrameState.showsHeroBar(true, false, false));
		assertTrue(UnitFrameState.showsHeroBar(true, true, false));
		assertFalse(UnitFrameState.showsHeroBar(true, true, true));
		assertFalse(UnitFrameState.showsHeroBar(false, true, false));
	}
}
