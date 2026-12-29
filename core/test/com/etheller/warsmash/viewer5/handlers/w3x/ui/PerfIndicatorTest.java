package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.TimeZone;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Array;
import com.etheller.warsmash.launcher.LauncherOptions;
import com.etheller.warsmash.util.FrameSampler;

class PerfIndicatorTest {
	private static FrameSampler sampled() {
		final FrameSampler sampler = new FrameSampler();
		long now = 1_000_000_000L;
		sampler.frame(now);
		while (!sampler.frame(now += 16_000_000L)) {
			// until the first figures
		}
		return sampler;
	}

	@Test
	void fpsModeIsOneShortLine() {
		final String text = PerfIndicator.format(LauncherOptions.PERF_FPS, sampled(), null, new StringBuilder()).toString();
		assertTrue(text.matches("FPS: [0-9]+"), text);
	}

	@Test
	void fullModeAddsFrameTimesAndMemory() {
		final String text = PerfIndicator.format(LauncherOptions.PERF_FULL, sampled(), null, new StringBuilder()).toString();
		assertTrue(text.contains("Frame: 16.0 ms (max 16.0)"), text);
		assertTrue(text.contains("Heap: "), text);
		assertFalse(text.contains("Temp"), text);
		assertFalse(text.contains("Native"), text);
	}

	@Test
	void fullModeShowsWhatThePlatformKnows() {
		final PerfIndicator.Probe hot = new PerfIndicator.Probe() {
			@Override
			public float temperatureC() {
				return 41.5f;
			}

			@Override
			public int thermalStatus() {
				return 3;
			}

			@Override
			public long nativeBytes() {
				return 300L << 20;
			}
		};
		final String text = PerfIndicator.format(LauncherOptions.PERF_FULL, sampled(), hot, new StringBuilder()).toString();
		assertTrue(text.contains("Temp: 41.5 C (thermal 3)"), text);
		assertTrue(text.contains("Native: 300 MB"), text);
	}

	@Test
	void textStandsUnderTheBarsAtTheTop() {
		assertEquals(792, PerfIndicator.top(800, Double.NaN, 8));
		assertEquals(752, PerfIndicator.top(800, 760, 8));
		assertEquals(792, PerfIndicator.top(800, 900, 8));
	}

	@Test
	void textGoesBesideTheHeroButtons() {
		final Rectangle heroes = new Rectangle(10, 500, 60, 250);
		assertEquals(78, PerfIndicator.beside(8, 100, 752, 20, heroes, 8));
		// over the column, at the other side of the screen, and without buttons
		assertEquals(8, PerfIndicator.beside(8, 100, 792, 20, heroes, 8));
		assertEquals(8, PerfIndicator.beside(8, 100, 752, 20, new Rectangle(900, 500, 60, 250), 8));
		assertEquals(8, PerfIndicator.beside(8, 100, 752, 20, null, 8));
	}

	/** Letters ten wide; keeps where the last text was drawn. */
	private static class LetterFont extends BitmapFont {
		private static int asked;
		private float top;
		private int draws;

		LetterFont() {
			super(new BitmapFontData() {
				@Override
				public Glyph getGlyph(final char ch) {
					asked++;
					final Glyph glyph = new Glyph();
					glyph.id = ch;
					glyph.width = 10;
					glyph.xadvance = 10;
					return glyph;
				}
			}, Array.with(new TextureRegion()), true);
		}

		@Override
		public void draw(final Batch batch, final GlyphLayout layout, final float x, final float y) {
			this.top = y;
			this.draws++;
			final int color = layout.colors.isEmpty() ? 0 : layout.colors.get(1);
			assertEquals(Color.YELLOW.toIntBits(), color);
		}
	}

	private static float drawnTop(final float left, final float barsLeft, final double barsBottom) {
		final PerfIndicator indicator = new PerfIndicator();
		final LetterFont font = new LetterFont();
		for (long now = 1_000_000_000L; now < 4_000_000_000L; now += 16_000_000L) {
			indicator.draw(null, font, now, left, 1200, barsLeft, barsBottom, 8);
		}
		return font.top;
	}

	@Test
	void theTextGoesUnderTheBarsOnlyWhereItReachesThem() throws Exception {
		final Field current = GameOptions.class.getDeclaredField("current");
		current.setAccessible(true);
		final Object saved = current.get(null);
		final Constructor<GameOptions> constructor = GameOptions.class.getDeclaredConstructor();
		constructor.setAccessible(true);
		final GameOptions options = constructor.newInstance();
		options.setPerfIndicator(LauncherOptions.PERF_FPS);
		current.set(null, options);
		try {
			checkPlaces();
			checkLayouts();
		}
		finally {
			current.set(null, saved);
		}
	}

	private static void checkPlaces() {
		// a screen of the design's own shape leaves no room beside the menu buttons, a wide one does
		assertEquals(1142, drawnTop(8, 0, 1150));
		assertEquals(1192, drawnTop(-258, 0, 1150));
		assertEquals(1142, drawnTop(-60, 0, 1150));
		assertEquals(1192, drawnTop(8, Float.POSITIVE_INFINITY, Double.NaN));
	}

	private static void checkLayouts() {
		final PerfIndicator indicator = new PerfIndicator();
		final LetterFont font = new LetterFont();
		int laidOut = 0;
		for (long now = 1_000_000_000L; now < 11_000_000_000L; now += 16_000_000L) {
			LetterFont.asked = 0;
			indicator.draw(null, font, now, 0, 1200, 0, Double.NaN, 8);
			laidOut += LetterFont.asked > 0 ? 1 : 0;
		}
		assertTrue(font.draws > 500, font.draws + " frames");
		assertTrue(laidOut <= 40, laidOut + " layouts in " + font.draws + " frames");
	}

	@Test
	void unknownTemperatureIsLeftOut() {
		final PerfIndicator.Probe unknown = new PerfIndicator.Probe() {
			@Override
			public float temperatureC() {
				return Float.NaN;
			}

			@Override
			public int thermalStatus() {
				return -1;
			}

			@Override
			public long nativeBytes() {
				return -1;
			}
		};
		final String text = PerfIndicator.format(LauncherOptions.PERF_FULL, sampled(), unknown, new StringBuilder()).toString();
		assertFalse(text.contains("Temp"), text);
		assertEquals(-1, text.indexOf("Native"), text);
	}

	/** Writes down each text it is made to lay out. */
	private static final class TextFont extends LetterFont {
		private String drawn;

		@Override
		public void draw(final Batch batch, final GlyphLayout layout, final float x, final float y) {
			final StringBuilder text = new StringBuilder();
			for (final GlyphLayout.GlyphRun run : layout.runs) {
				for (final Glyph glyph : run.glyphs) {
					text.append((char) glyph.id);
				}
				text.append('|');
			}
			this.drawn = text.toString();
		}
	}

	private static String shown(final PerfIndicator indicator, final long from) {
		final TextFont font = new TextFont();
		for (long now = from; now < (from + 2_000_000_000L); now += 16_000_000L) {
			indicator.draw(null, font, now, 0, 1200, 0, Double.NaN, 8);
		}
		return font.drawn;
	}

	@Test
	void theClockAndTheActionsStandInTheFrameRatesPlace() {
		final ActionRate rate = new ActionRate();
		final long start = 100_000_000_000L;
		for (int i = 0; i < 12; i++) {
			rate.acted(i, start);
		}
		try (OwnOptions own = new OwnOptions()) {
			final GameOptions options = GameOptions.get();
			assertFalse(options.isShowClock());
			assertFalse(options.isShowActions());
			assertTrue(shown(new PerfIndicator(rate), start).matches("FPS: *[0-9]+\\|"));
			options.setShowClock(true);
			options.setShowActions(true);
			final PerfIndicator game = new PerfIndicator(rate);
			String text = shown(game, start);
			assertTrue(text.matches("FPS: *[0-9]+ *[0-2][0-9]:[0-5][0-9] *APM: *12\\|"), text);
			options.setPerfIndicator(LauncherOptions.PERF_FULL);
			text = shown(game, start + 3_000_000_000L);
			assertTrue(text.matches("FPS.*\\|Heap.*\\|[0-2][0-9]:[0-5][0-9] *APM: *12\\|"), text);
			options.setPerfIndicator(LauncherOptions.PERF_OFF);
			text = shown(game, start + 6_000_000_000L);
			assertTrue(text.matches("[0-2][0-9]:[0-5][0-9] *APM: *12\\|"), text);
			options.setShowClock(false);
			text = shown(game, start + 9_000_000_000L);
			assertTrue(text.matches("APM: *12\\|"), text);
			assertEquals(null, shown(new PerfIndicator(), start), "the menus have no actions to show");
			options.setShowActions(false);
			assertEquals(null, shown(game, start + 12_000_000_000L));
		}
	}

	@Test
	void theClockIsTheTimeOfTheZone() {
		final long noon = 1_700_000_000_000L - (1_700_000_000_000L % 86_400_000L) + (12 * 3_600_000L);
		assertEquals(12 * 60, PerfIndicator.minuteOfDay(noon, TimeZone.getTimeZone("UTC")));
		assertEquals((17 * 60) + 30, PerfIndicator.minuteOfDay(noon, TimeZone.getTimeZone("GMT+5:30")));
		assertEquals(60, PerfIndicator.minuteOfDay(noon, TimeZone.getTimeZone("GMT+13")));
		final StringBuilder text = new StringBuilder();
		PerfIndicator.appendExtras(text, false, 5, -1);
		assertEquals("00:05", text.toString());
	}
}
