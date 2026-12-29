package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.etheller.warsmash.input.touch.ControlScheme;
import com.etheller.warsmash.input.touch.PointerEvent;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.testing.TestObjects;

/** The ring where a finger goes down, from the platform's event to the picture. */
class TouchMarkerTest {
	private static final int WIDTH = 2400;
	private static final int HEIGHT = 1080;
	private static final long LATER = 390_000_000L;

	@TempDir
	Path saves;

	private static final class Rings extends SpriteBatch {
		private List<float[]> drawn;
		private float alpha;

		@Override
		public void draw(final Texture texture, final float x, final float y, final float width, final float height) {
			this.drawn.add(new float[] { x + (width / 2), y + (height / 2), width, height, this.alpha });
		}

		@Override
		public void setColor(final float r, final float g, final float b, final float a) {
			this.alpha = a;
		}

		@Override
		public void setColor(final com.badlogic.gdx.graphics.Color color) {
			this.alpha = color.a;
		}
	}

	private OwnOptions options;

	@BeforeEach
	void ownOptions() {
		this.options = new OwnOptions();
	}

	@AfterEach
	void optionsAsBefore() {
		this.options.close();
	}

	private static void option(final boolean on) {
		GameOptions.get().setShowTouchPoint(on);
	}

	private GameFingers fingers(final TouchLayout layout) throws IOException {
		final GameFingers fingers = new GameFingers(new GameWindows(new HudStage(WIDTH, HEIGHT, 100,
				HudStage.Data.values()[0], layout == TouchLayout.HERO_ARENA, 3, WindowFrames.all(0.4f)), 24, this.saves),
				layout);
		TestObjects.set(fingers.ui, "touchMarker", new TouchMarker());
		return fingers;
	}

	private static List<float[]> rings(final GameFingers fingers, final long after) {
		final Rings batch = TestObjects.allocate(Rings.class);
		batch.drawn = new ArrayList<>();
		((TouchMarker) TestObjects.get(fingers.ui, "touchMarker")).draw(batch, fingers.windows.hud.stage.viewport,
				TestObjects.allocate(Texture.class), System.nanoTime() + after);
		return batch.drawn;
	}

	/** A place with the world alone under it. */
	private static float[] ground(final GameFingers fingers) {
		final float[] at = { WIDTH / 2f, HEIGHT * 0.4f };
		assertEquals(null, fingers.under(at[0], at[1]));
		return at;
	}

	@Test
	void theRingStandsWhereTheFingerWentDownAndIsGoneSoon() throws IOException {
		try (GameFingers fingers = fingers(TouchLayout.CLASSIC)) {
			option(true);
			final float[] at = ground(fingers);
			fingers.down(1, at);
			fingers.move(1, new float[] { at[0] + 300, at[1] });
			final List<float[]> rings = rings(fingers, 0);
			assertFalse(rings.isEmpty());
			for (final float[] ring : rings) {
				final float[] shown = fingers.pixels(ring[0], ring[1]);
				assertEquals(at[0], shown[0], 1);
				assertEquals(at[1], shown[1], 1);
				final float[] edge = fingers.pixels(ring[0] + (ring[2] / 2), ring[1] + (ring[3] / 2));
				assertEquals(edge[0] - shown[0], shown[1] - edge[1], 0.5f, "a circle on the screen");
				assertTrue(ring[4] > 0.5f);
			}
			assertTrue(rings(fingers, LATER).get(0)[4] < 0.3f);
			assertTrue(rings(fingers, TouchMarker.SHOWN_NANOS).isEmpty());
			fingers.up(1, at);
			assertTrue(rings(fingers, 0).isEmpty(), "the lift shows none");
		}
	}

	@Test
	void aFingerUnderTheMouseSchemeShowsOneAPenDoesNot() throws IOException {
		try (GameFingers fingers = fingers(TouchLayout.CLASSIC)) {
			option(true);
			TouchInputRouter.installedRouter().setScheme(ControlScheme.MOUSE_KEYBOARD);
			fingers.pass(16);
			fingers.down(1, ground(fingers));
			assertFalse(rings(fingers, 0).isEmpty());
			fingers.up(1, ground(fingers));
			rings(fingers, TouchMarker.SHOWN_NANOS);
			fingers.tool = PointerEvent.Tool.STYLUS;
			fingers.down(1, ground(fingers));
			assertTrue(rings(fingers, 0).isEmpty());
		}
	}

	@Test
	void noneOnTheButtonsAndNoneUnlessChosen() throws IOException {
		for (final TouchLayout layout : new TouchLayout[] { TouchLayout.CLASSIC, TouchLayout.SMART,
				TouchLayout.HERO_ARENA }) {
			try (GameFingers fingers = fingers(layout)) {
				fingers.down(1, ground(fingers));
				fingers.up(1, ground(fingers));
				assertTrue(rings(fingers, 0).isEmpty(), "off as it comes");
				option(true);
				if (layout != TouchLayout.HERO_ARENA) {
					fingers.useGroups();
				}
				int buttons = 0;
				for (int x = 20; x < WIDTH; x += 40) {
					for (int y = 20; y < HEIGHT; y += 40) {
						final Object under = fingers.under(x, y);
						if ((under == null) || under.equals("the minimap")) {
							continue;
						}
						buttons++;
						fingers.down(1, new float[] { x, y });
						fingers.up(1, new float[] { x, y });
						assertTrue(rings(fingers, 0).isEmpty(), layout + ": a ring on " + under);
					}
				}
				assertTrue(buttons > 20, layout + ": " + buttons);
			}
		}
	}
}
