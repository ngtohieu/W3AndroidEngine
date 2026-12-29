package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;

/** The target cursor over the world, as the attack button and as a spell aimed with the wheel show it. */
class ArenaAimMarkTest {
	static {
		GdxNativesLoader.load();
	}

	/** Notes the colour each picture is drawn in. */
	private static final class ColorLog extends SpriteBatch {
		private Color now;
		private List<Color> drawn;

		private ColorLog() {
		}

		@Override
		public void setColor(final Color color) {
			this.now = new Color(color);
		}

		@Override
		public void draw(final Texture texture, final float x, final float y, final float width, final float height,
				final float u, final float v, final float u2, final float v2) {
			this.drawn.add(this.now);
		}
	}

	private static Color drawnBy(final HeroArenaHud hud, final String method) {
		final ColorLog log = TestObjects.allocate(ColorLog.class);
		log.drawn = new ArrayList<>();
		TestObjects.call(hud, method, new Class<?>[] { SpriteBatch.class }, log);
		assertEquals(1, log.drawn.size(), method);
		return log.drawn.get(0);
	}

	@Test
	void aSpellsMarkIsAsBrightAsTheAttackButtonsWithAndWithoutATarget() throws IOException {
		try (HudStage stage = new HudStage(2400, 1080, 100, HudStage.Data.WIDE, true, 3)) {
			final HeroArenaHud hud = stage.arenaHud();
			TestObjects.set(hud, "cursor", TestObjects.allocate(Texture.class));
			TestObjects.set(stage.stage.viewer.worldScene, "camera", new Camera());
			final Terrain terrain = TestObjects.allocate(Terrain.class);
			TestObjects.set(terrain, "centerOffset", new float[2]);
			TestObjects.set(terrain, "mapSize", new int[2]);
			TestObjects.set(stage.stage.viewer, "terrain", terrain);
			final Object cast = TestObjects.get(hud, "cast");
			final Color attack = drawnBy(hud, "renderAim");
			for (final boolean fitting : new boolean[] { true, false }) {
				TestObjects.set(cast, "takesPoint", fitting);
				assertEquals(attack, drawnBy(hud, "renderCastTarget"), "a fitting target: " + fitting);
			}
		}
	}
}
