package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.input.touch.TouchHudGeometry;
import com.etheller.warsmash.testing.TestObjects;

/**
 * Every part of the interface together, at every screen shape, interface size and kind of interface files, with the
 * usual console and with the Hero Arena one: all of it is on the screen, and no button lies over another one.
 */
class HudPartsTest {
	/** An upright window of half a screen, a square one, an unfolded phone, 4:3, 16:10, 16:9, 19.5:9, 20:9, 21:9. */
	static final int[][] SCREENS = { { 1080, 1200 }, { 1080, 1080 }, { 2208, 1840 }, { 2048, 1536 }, { 2560, 1600 },
			{ 1920, 1080 }, { 2340, 1080 }, { 2400, 1080 }, { 2520, 1080 } };
	/** Less than a pixel of any of them. */
	static final float SLACK = 0.0003f;
	/** The least a finger needs: the height the replay card's controls have on the design on a phone, in inches. */
	static final float TOUCH_INCHES = (0.031f / 0.6f) * HudStage.PHONE_INCHES;
	private static final int ALL_HEROES = 7;

	private interface Check {
		void on(HudStage hud, int size, String at);
	}

	private static void everywhere(final int heroes, final Check check) throws IOException {
		for (final boolean arena : new boolean[] { false, true }) {
			for (final HudStage.Data data : HudStage.Data.values()) {
				for (final int[] screen : SCREENS) {
					for (int size = 80; size <= 150; size += 10) {
						try (HudStage hud = new HudStage(screen[0], screen[1], size, data, arena, heroes)) {
							check.on(hud, size, " at " + screen[0] + "x" + screen[1] + ", " + size + " %, " + data
									+ (arena ? ", Hero Arena" : ""));
						}
					}
				}
			}
		}
	}

	static float outside(final Rectangle screen, final Rectangle at) {
		return Math.max(Math.max(screen.x - at.x, (at.x + at.width) - (screen.x + screen.width)),
				Math.max(screen.y - at.y, (at.y + at.height) - (screen.y + screen.height)));
	}

	static void none(final Set<String> faults) {
		assertTrue(faults.isEmpty(), () -> faults.size() + ":\n" + String.join("\n", faults));
	}

	@Test
	void everyPartIsWholeOnTheScreen() throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (final int heroes : new int[] { 3, ALL_HEROES }) {
			everywhere(heroes, (hud, size, at) -> {
				for (final HudStage.Part part : hud.parts()) {
					if (outside(hud.screen(), part.at) > SLACK) {
						faults.add(part.name + at);
					}
				}
			});
		}
		none(faults);
	}

	@Test
	void noButtonLiesOverAnotherOne() throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (final int heroes : new int[] { 3, ALL_HEROES }) {
			everywhere(heroes, (hud, size, at) -> {
				final List<HudStage.Part> parts = hud.parts();
				for (int i = 0; i < parts.size(); i++) {
					for (int j = 0; j < i; j++) {
						final HudStage.Part a = parts.get(j);
						final HudStage.Part b = parts.get(i);
						if (a.touchable && b.touchable && (hud.overlap(a, b) > SLACK)) {
							faults.add(a.name + " and " + b.name + at);
						}
					}
				}
			});
		}
		none(faults);
	}

	@Test
	void theFrameRateLiesOverNoMenuButtonNoHeroButtonAndNoOtherTextOfTheTopBar() throws IOException {
		final Set<String> faults = new TreeSet<>();
		everywhere(3, (hud, size, at) -> frameRateOver(hud, hud.part("FPS text"), at, faults));
		none(faults);
	}

	@Test
	void theClockAndTheActionsBehindTheFrameRateLieOverNothing() throws IOException {
		final Set<String> faults = new TreeSet<>();
		final int letters = "FPS: 120  12:34  APM: 240".length();
		everywhere(3, (hud, size, at) -> {
			final HudStage.Part text = new HudStage.Part("text", hud.fpsText(letters), false, false);
			frameRateOver(hud, text, at, faults);
			if (outside(hud.screen(), text.at) > SLACK) {
				faults.add("off the screen" + at);
			}
			for (final HudStage.Part part : hud.parts()) {
				if (part.touchable && (hud.overlap(text, part) > 0)) {
					faults.add(part.name + at);
				}
			}
		});
		none(faults);
	}

	private static void frameRateOver(final HudStage hud, final HudStage.Part text, final String at,
			final Set<String> faults) {
		for (final HudStage.Part part : hud.parts()) {
			if ((part.name.startsWith("menu button") || part.name.startsWith("hero button") || part.name.equals("resource bar") || part.name.equals("clock"))
					&& (hud.overlap(text, part) > 0)) {
				faults.add(part.name + at);
			}
		}
	}

	@Test
	void toolTipsAndWindowsAreWholeOnTheScreen() throws IOException {
		final StringBuilder text = new StringBuilder();
		for (int line = 0; line < 12; line++) {
			text.append("A line of text about as long as the box.|n");
		}
		final Set<String> faults = new TreeSet<>();
		everywhere(3, (hud, size, at) -> {
			final Rectangle card = hud.toolTip(true, "Name", text.toString(), hud.stage.ui.commandCard[0][3]);
			// the box is measured to end half a thousandth right of the design
			if (outside(hud.screen(), card) > (0.0005f + SLACK)) {
				faults.add("tool tip " + card + at);
			}
			final Rectangle name = hud.toolTip(false, "A name of some length", "", hud.stage.ui.commandCard[0][3]);
			if (outside(hud.screen(), name) > SLACK) {
				faults.add("name " + name + at);
			}
			// as large as the largest window of the game data may be on a 4:3 screen
			final Rectangle window = hud.window(0.78f, 0.58f);
			if (outside(hud.screen(), window) > SLACK) {
				faults.add("window " + window + at);
			}
		});
		none(faults);
	}

	@Test
	void theStickStandsOnTheConsoleOnScreensOfEveryShape() throws IOException {
		everywhere(3, (hud, size, at) -> {
			if (hud.arena) {
				assertEquals(TouchHudGeometry.STICK_BOTTOM, hud.part("arena stick").at.y, 0.001f, at);
			}
		});
	}

	/** Unfolded, turned, given half the screen and back, with heroes that come and go: as if started like that. */
	@Test
	void aRunningGameHasItsPartsWhereAFreshOneHasThem() throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (final boolean arena : new boolean[] { false, true }) {
			for (final HudStage.Data data : HudStage.Data.values()) {
				for (final int size : new int[] { 100, 150 }) {
					for (int from = 0; from < SCREENS.length; from++) {
						for (int to = 0; to < SCREENS.length; to++) {
							final int[] a = SCREENS[from];
							final int[] b = SCREENS[to];
							final int heroes = 1 + ((from + to) % ALL_HEROES);
							final String at = " at " + b[0] + "x" + b[1] + ", " + size + " %, " + data + " from " + a[0] + "x"
									+ a[1] + " with " + heroes + (arena ? ", Hero Arena" : "");
							final List<HudStage.Part> fresh;
							try (HudStage hud = new HudStage(b[0], b[1], size, data, arena, heroes)) {
								hud.setHeroes(heroes);
								fresh = new ArrayList<>(hud.parts());
							}
							try (HudStage hud = new HudStage(a[0], a[1], size, data, arena, ALL_HEROES + 1 - heroes)) {
								hud.setHeroes(ALL_HEROES + 1 - heroes);
								hud.resize(b[0], b[1]);
								hud.setHeroes(heroes);
								compare(fresh, hud.parts(), at, faults);
							}
							try (HudStage hud = new HudStage(a[0], a[1], size, data, arena, heroes)) {
								hud.setHeroes(heroes);
								hud.resize(b[0], b[1]);
								compare(fresh, hud.parts(), " resized only" + at, faults);
							}
						}
					}
				}
			}
		}
		none(faults);
	}

	private static void compare(final List<HudStage.Part> fresh, final List<HudStage.Part> now, final String at,
			final Set<String> faults) {
		assertEquals(fresh.size(), now.size(), at);
		for (int i = 0; i < fresh.size(); i++) {
			final Rectangle a = fresh.get(i).at;
			final Rectangle b = now.get(i).at;
			final float off = Math.max(Math.max(Math.abs(a.x - b.x), Math.abs(a.y - b.y)),
					Math.max(Math.abs(a.width - b.width), Math.abs(a.height - b.height)));
			if (off > SLACK) {
				faults.add(fresh.get(i).name + " " + off + " off" + at);
			}
		}
	}

	@Test
	void theButtonsOfASelectedBuildingAreClearOfTheRest() throws IOException {
		final Set<String> faults = new TreeSet<>();
		everywhere(ALL_HEROES, (hud, size, at) -> {
			if (!hud.arena) {
				return;
			}
			final List<HudStage.Part> grid = hud.buildingGrid();
			for (final HudStage.Part square : grid) {
				for (final HudStage.Part other : grid) {
					if ((other != square) && (hud.overlap(square, other) > SLACK)) {
						faults.add(square.name + " over " + other.name + at);
					}
				}
				if (square.at.height < hud.inches(TOUCH_INCHES)) {
					faults.add(square.name + " only " + square.at.height + " high" + at);
				}
				if (outside(hud.screen(), square.at) > SLACK) {
					faults.add(square.name + " off the screen" + at);
				}
				for (final HudStage.Part part : hud.parts()) {
					// the round buttons are away while a building is selected
					final boolean round = part.name.matches("arena (attack|deny|attribute|spell .*|minion .*)");
					if (part.touchable && !round && (hud.overlap(square, part) > SLACK)) {
						faults.add(square.name + " over " + part.name + " by " + hud.overlap(square, part) + at);
					}
				}
			}
		});
		none(faults);
	}

	@Test
	void heroButtonsShrinkOnlyWhereThereIsNoRoomForAllOfThem() throws IOException {
		everywhere(3, (hud, size, at) -> {
			final float height = hud.part("hero button 2").at.height;
			if (size < 150) {
				assertEquals(0.038f, height, 1e-5f, at);
			}
			else {
				// The bars under the third button would reach into the idle worker's; it stays large enough to touch.
				assertTrue((height <= 0.03801f) && (height > 0.031f), height + at);
			}
		});
		everywhere(ALL_HEROES, (hud, size, at) -> {
			final float height = hud.part("hero button 6").at.height;
			if (hud.stage.viewport.getScale() == 1) {
				assertTrue((height < 0.038f) && (height > 0.033f), height + at);
			}
			else {
				assertTrue((height < 0.038f) && (height > 0.01f), height + at);
			}
		});
		everywhere(ALL_HEROES - 1, (hud, size, at) -> {
			if (hud.stage.viewport.getScale() == 1) {
				assertEquals(0.038f, hud.part("hero button 5").at.height, 1e-5f, "six fit at the usual size" + at);
			}
		});
	}

	@Test
	void aSizeTheScreenCannotShowLeavesTheStickAtTheOneItShows() throws IOException {
		final float usual = stickAt(1920, 1080, 100);
		assertEquals(usual * (4 / 3f), stickAt(1920, 1080, 150), 1e-3f);
		assertEquals(usual * (4 / 3f), stickAt(1920, 1080, 140), 1e-3f);
		assertEquals(usual * 1.2f, stickAt(1920, 1080, 120), 1e-3f);
	}

	@Test
	void aToolTipOfAnyHeightKeepsItsTopOnTheScreen() throws IOException {
		final StringBuilder text = new StringBuilder();
		for (int line = 0; line < 20; line++) {
			text.append("A line of text about as long as the box.|n");
		}
		everywhere(3, (hud, size, at) -> {
			final Rectangle card = hud.toolTip(true, "Name", text.toString(), hud.stage.ui.commandCard[0][3]);
			final Rectangle screen = hud.screen();
			assertTrue(card.height > 0.437f, card + at);
			assertTrue((card.height > screen.height) || ((card.y + card.height) <= (screen.height + SLACK)), card + at);
		});
	}

	@Test
	void aToolTipOfAnyNameIsWholeOnTheScreen() throws IOException {
		final StringBuilder name = new StringBuilder("|cffffcc00Name");
		for (int word = 0; word < 60; word++) {
			name.append(" of many words");
		}
		final StringBuilder lines = new StringBuilder("Name");
		for (int line = 0; line < 30; line++) {
			lines.append("|nline");
		}
		final Set<String> faults = new TreeSet<>();
		everywhere(3, (hud, size, at) -> {
			for (final boolean enhanced : new boolean[] { true, false }) {
				for (final String title : new String[] { name.toString(), lines.toString() }) {
					final Rectangle box = hud.toolTip(enhanced, title, "", hud.stage.ui.commandCard[0][3]);
					if (outside(hud.screen(), box) > (0.0005f + SLACK)) {
						faults.add((enhanced ? "box " : "name ") + box + at);
					}
				}
				final Rectangle usual = hud.toolTip(enhanced, "Name", "", hud.stage.ui.commandCard[0][3]);
				if (usual.width > 0.23f) {
					faults.add("a long name leaves the next box wide " + usual + at);
				}
			}
		});
		none(faults);
	}

	@Test
	void theChosenSizeStaysWhileAWindowIsOpen() throws IOException {
		try (HudStage hud = new HudStage(1920, 1080, 150, HudStage.Data.WIDE, true, 3)) {
			assertEquals(4 / 3f, hud.stage.ui.chosenSize(), 1e-4f);
			hud.stage.viewport.setUnscaled(true);
			assertEquals(1, hud.stage.viewport.getScale());
			assertEquals(4 / 3f, hud.stage.ui.chosenSize(), 1e-4f);
		}
	}

	private static final class Drawings extends SpriteBatch {
		private Matrix4 transform;
		private List<Rectangle> drawn;

		@Override
		public Matrix4 getTransformMatrix() {
			return this.transform;
		}

		@Override
		public void setTransformMatrix(final Matrix4 to) {
			this.transform = new Matrix4(to);
		}

		@Override
		public void setColor(final Color tint) {
		}

		@Override
		public void draw(final Texture texture, final float x, final float y, final float width, final float height) {
			final Vector3 from = new Vector3(x, y, 0).mul(this.transform);
			final Vector3 to = new Vector3(x + width, y + height, 0).mul(this.transform);
			this.drawn.add(new Rectangle(from.x, from.y, to.x - from.x, to.y - from.y));
		}
	}

	@Test
	void theStickIsDrawnRoundWhereItIsTouched() throws IOException {
		everywhere(3, (hud, size, at) -> {
			if (hud.stage.ui.arenaHudOn()) {
				final Drawings batch = TestObjects.allocate(Drawings.class);
				batch.transform = new Matrix4();
				batch.drawn = new ArrayList<>();
				((ThumbRingView) TestObjects.get(hud.stage.ui, "ringView")).render(batch, false, 0, 0, null, false, 0, 0, 0);
				final Rectangle ring = hud.toDesign(batch.drawn.get(0));
				final Rectangle knob = hud.toDesign(batch.drawn.get(1));
				final Rectangle touched = hud.part("arena stick").at;
				assertEquals(touched.width, ring.width, 1e-3f, at);
				assertEquals(touched.height, ring.height, 1e-3f, at);
				// the stage's camera does not look anywhere, so the middle is where it says the stick's one is
				final float[] stick = new float[3];
				((ThumbRingView) TestObjects.get(hud.stage.ui, "ringView")).box(stick);
				final Vector2 middle = hud.stage.viewport.unproject(new Vector2(stick[0], stick[1]));
				final Vector2 drawn = batch.drawn.get(0).getCenter(new Vector2());
				assertEquals(middle.x, drawn.x, 0.5f, at);
				assertEquals(middle.y, drawn.y, 0.5f, at);
				assertEquals(ring.x + (ring.width / 2), knob.x + (knob.width / 2), 1e-3f, at);
				assertEquals(new Matrix4().toString(), batch.transform.toString(), "what is drawn after it is as before");
			}
		});
	}

	/** The stick's height as a part of the screen's. */
	private static float stickAt(final int width, final int height, final int size) throws IOException {
		try (HudStage hud = new HudStage(width, height, size, HudStage.Data.WIDE, true, 3)) {
			return hud.part("arena stick").at.height / hud.screen().height;
		}
	}

	@Test
	void groupButtonsAboveHighRoundButtonsEndUnderTheTopBar() throws IOException {
		everywhere(3, (hud, size, at) -> {
			for (int row = 0; row < 10; row++) {
				assertTrue(hud.overlap(hud.part("group " + row), hud.part("resource bar")) <= SLACK, "group " + row + at);
			}
		});
	}
}
