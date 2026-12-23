package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;

class WorldViewRectTest {
	private static final float SIDE = (1.0666667f - 0.8f) / 2;
	private static final Rectangle WIDE_VIEW = new Rectangle(-SIDE, 0, 1.0666667f, 0.6f);

	@Test
	void frameOverTheWholeWideViewIsTheWholeScreen() {
		assertEquals(new Rectangle(0, 0, 1600, 900),
				WorldViewRect.ofFrame(-SIDE, 0.8f + SIDE, 0, 0.6f, WIDE_VIEW, 1600, 900,
				new Rectangle()));
	}

	@Test
	void frameOverTheDesignStandsInTheMiddleOfAWideScreen() {
		assertEquals(new Rectangle(200, 0, 1200, 900), WorldViewRect.ofFrame(0, 0.8f, 0, 0.6f, WIDE_VIEW, 1600, 900,
				new Rectangle()));
	}

	@Test
	void frameOverTheEdgeIsCutAtTheScreen() {
		assertEquals(new Rectangle(0, 300, 800, 600), WorldViewRect.ofFrame(-1, 0.4f, 0.2f, 2, WIDE_VIEW, 1600, 900,
				new Rectangle()));
	}

	@Test
	void screenTallerThanTheDesignCountsFromTheViewsBottom() {
		final Rectangle tall = new Rectangle(0, -0.1f, 0.8f, 0.8f);
		assertEquals(new Rectangle(0, 100, 800, 600), WorldViewRect.ofFrame(0, 0.8f, 0, 0.6f, tall, 800, 800,
				new Rectangle()));
	}

	@Test
	void emptyFrameOrOneOutsideIsTheWholeScreen() {
		final Rectangle whole = new Rectangle(0, 0, 1600, 900);
		assertEquals(whole, WorldViewRect.ofFrame(0.4f, 0.4f, 0, 0.6f, WIDE_VIEW, 1600, 900,
				new Rectangle()));
		assertEquals(whole, WorldViewRect.ofFrame(2, 3, 0, 0.6f, WIDE_VIEW, 1600, 900,
				new Rectangle()));
	}

	@Test
	void pointOverTheConsoleIsNotInTheView() {
		// a view that ends 190 pixels over the bottom of the screen, where the console begins
		final Rectangle view = new Rectangle(0, 190, 1600, 710);
		assertTrue(WorldViewRect.contains(view, 900, 800, 0));
		assertTrue(WorldViewRect.contains(view, 900, 800, 710));
		assertFalse(WorldViewRect.contains(view, 900, 800, 711));
		assertFalse(WorldViewRect.contains(view, 900, 800, -1));
	}

	@Test
	void pointBesideAViewNarrowerThanTheScreenIsNotInIt() {
		final Rectangle view = new Rectangle(200, 100, 1200, 700);
		assertFalse(WorldViewRect.contains(view, 900, 199, 400));
		assertTrue(WorldViewRect.contains(view, 900, 200, 400));
		assertTrue(WorldViewRect.contains(view, 900, 1400, 800));
		assertFalse(WorldViewRect.contains(view, 900, 1401, 400));
		assertFalse(WorldViewRect.contains(view, 900, 800, 99));
		assertFalse(WorldViewRect.contains(view, 900, 800, 801));
	}
}
