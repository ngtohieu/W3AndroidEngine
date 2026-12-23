package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Array;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.ArenaRosterModel;

/** The heroes killed by the two teams stand under the clock, between the heroes of the teams. */
class HeroArenaScoreTest {
	private static final int[] TEAMS = { 1, 5, 7, ArenaRosterModel.MAX_SLOTS };
	private static final int[] KILLS = { 1, 88, 8888, 88888888 };

	/** Digits half as wide as the font is high; keeps the coloured texts drawn. */
	private static final class Digits extends BitmapFont {
		private final List<String> texts = new ArrayList<>();
		private final List<Rectangle> places = new ArrayList<>();
		private final List<Color> colors = new ArrayList<>();

		private Digits(final float size) {
			super(new BitmapFontData() {
				@Override
				public Glyph getGlyph(final char ch) {
					final Glyph glyph = new Glyph();
					glyph.id = ch;
					glyph.width = Math.round(size / 2);
					glyph.xadvance = Math.round(size / 2);
					return glyph;
				}
			}, Array.with(new TextureRegion()), false);
			getData().capHeight = 0.75f * size;
			getData().lineHeight = size;
		}

		@Override
		public GlyphLayout draw(final Batch batch, final CharSequence text, final float x, final float y) {
			final GlyphLayout layout = new GlyphLayout(this, text);
			if (!getColor().equals(Color.BLACK) && !"?".contentEquals(text)) {
				this.texts.add(text.toString());
				this.places.add(new Rectangle(x, y - layout.height, layout.width, layout.height));
				this.colors.add(new Color(getColor()));
			}
			return layout;
		}
	}

	private static final class NoBatch extends SpriteBatch {
		@Override
		public void setColor(final Color tint) {
			// draws nothing
		}

		@Override
		public void draw(final Texture texture, final float x, final float y, final float width, final float height) {
			// draws nothing
		}
	}

	private static HeroArenaBar bar(final HudStage hud) {
		return (HeroArenaBar) TestObjects.get(hud.stage.ui, "arenaBar");
	}

	private static HeroArenaRoster roster(final HudStage hud) {
		return (HeroArenaRoster) TestObjects.get(hud.stage.ui, "arenaRoster");
	}

	private static Digits draw(final HudStage hud, final int allies, final int enemies, final int allyKills,
			final int enemyKills) {
		final Digits font = new Digits(GameUI.convertY(hud.stage.viewport, 0.011f));
		final HeroArenaBar bar = bar(hud);
		TestObjects.set(bar, "font", font);
		TestObjects.set(bar, "glyphLayout", new GlyphLayout());
		TestObjects.set(bar, "color", new Color());
		if (TestObjects.get(bar, "allyScoreText") == null) {
			TestObjects.set(bar, "allyScoreText", "0");
			TestObjects.set(bar, "enemyScoreText", "0");
		}
		final ArenaRosterModel model = new ArenaRosterModel();
		model.allyCount = allies;
		model.enemyCount = enemies;
		model.allyKills = allyKills;
		model.enemyKills = enemyKills;
		roster(hud).readFrom(model);
		bar.render(TestObjects.allocate(NoBatch.class), roster(hud), (type, dead) -> null, 0, -1);
		assertEquals(1, font.getData().scaleX);
		return font;
	}

	@Test
	void theScoreStandsBetweenTheTeamsUnderTheClockOnEveryScreen() throws IOException {
		for (final HudStage.Data data : HudStage.Data.values()) {
			for (final int[] screen : HudPartsTest.SCREENS) {
				for (int size = 80; size <= 150; size += 10) {
					try (HudStage hud = new HudStage(screen[0], screen[1], size, data, true, 1)) {
						Rectangle clock = null;
						for (final HudStage.Part part : hud.parts()) {
							clock = part.name.equals("clock") ? part.at : clock;
						}
						for (final int team : TEAMS) {
							for (final int kills : KILLS) {
								check(hud, clock, team, kills, screen[0] + "x" + screen[1] + ", " + size + " %, " + data
										+ ", " + team + " heroes, " + kills);
							}
						}
					}
				}
			}
		}
	}

	private static void check(final HudStage hud, final Rectangle clock, final int team, final int kills,
			final String at) {
		final Digits font = draw(hud, team, team, kills, 0);
		assertEquals(List.of(Integer.toString(kills), "0"), font.texts, at);
		final HudViewport viewport = hud.stage.viewport;
		final HeroArenaBar bar = bar(hud);
		final float middle = viewport.getMinWorldWidth() / 2;
		final float enemies = (float) TestObjects.get(bar, "enemyLeft");
		final Rectangle own = font.places.get(0);
		final Rectangle others = font.places.get(1);
		assertTrue((own.x + own.width) < middle, at);
		assertTrue(others.x > middle, at);
		assertTrue(own.x > ((2 * middle) - enemies), at + ": " + own);
		assertTrue((others.x + others.width) < enemies, at + ": " + others);
		final float clockBottom = GameUI.convertY(viewport, clock.y);
		assertTrue((own.y + own.height) < clockBottom, at + ": " + own + " under " + clockBottom);
		assertTrue(own.y >= bar.bottom(roster(hud)), at + ": " + own);
		assertEquals(own.y, others.y, 0.01f, at);
	}

	@Test
	void theScoreIsOnlyThereForTwoTeamsAfterTheFirstKill() throws IOException {
		try (HudStage hud = new HudStage(1920, 1080, 100, HudStage.Data.WIDE, true, 1)) {
			assertTrue(draw(hud, 5, 5, 0, 0).texts.isEmpty());
			assertTrue(draw(hud, 5, 0, 3, 0).texts.isEmpty());
			assertEquals(List.of("0", "2"), draw(hud, 5, 5, 0, 2).texts);
			final Digits both = draw(hud, 5, 5, 11, 7);
			assertEquals(List.of("11", "7"), both.texts);
			assertFalse(both.colors.get(0).equals(both.colors.get(1)));
		}
	}

	@Test
	void anUnchangedScoreMakesNoNewText() throws IOException {
		try (HudStage hud = new HudStage(1920, 1080, 100, HudStage.Data.WIDE, true, 1)) {
			draw(hud, 5, 5, 1234, 0);
			final Object text = TestObjects.get(bar(hud), "allyScoreText");
			draw(hud, 5, 5, 1234, 1);
			assertSame(text, TestObjects.get(bar(hud), "allyScoreText"));
		}
	}
}
