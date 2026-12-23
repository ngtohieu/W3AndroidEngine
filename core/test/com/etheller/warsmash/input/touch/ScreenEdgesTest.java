package com.etheller.warsmash.input.touch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ScreenEdgesTest {
	@AfterEach
	void close() {
		ScreenEdges.show(ScreenEdges.NONE);
	}

	@Test
	void aCutOutCountsAlikeInBothTurns() {
		final float aspect = 2400 / 1080f;
		final ScreenEdges left = ScreenEdges.of(2400, 1080, 0, 0, 500, 100, 580);
		final ScreenEdges right = ScreenEdges.of(2400, 1080, 0, 2300, 500, 2400, 580);
		for (final ScreenEdges edges : new ScreenEdges[] { left, right }) {
			assertEquals(100 / 1080f, edges.side(aspect, 0.03f), 0.0001f);
			assertEquals(2200 / 2400f, edges.clearSize(aspect, aspect, 1), 0.0001f);
		}
		ScreenEdges.show(left);
		ScreenEdges.show(right);
		assertSame(left, ScreenEdges.current(), "the turn moves nothing");
	}

	@Test
	void theDesignTouchesARoundedCornerAtMost() {
		final int w = 2048;
		final int h = 1536;
		final float r = 60;
		final float size = ScreenEdges.of(w, h, r).clearSize(w / (float) h, w / (float) h, 1);
		final float x = (w - (size * w)) / 2;
		final float y = (h - (size * h)) / 2;
		assertTrue(x < r, "no more than needed: " + x);
		assertEquals(r, Math.hypot(r - x, r - y), 0.5f);
	}

	@Test
	void whatIsNarrowerThanTheScreenLosesNothing() {
		final ScreenEdges edges = ScreenEdges.of(2400, 1080, 100, 0, 500, 100, 580);
		assertEquals(1, edges.clearSize(2400 / 1080f, 4 / 3f, 1));
		assertEquals(1, ScreenEdges.NONE.clearSize(2f, 2f, 1));
		assertEquals(0, ScreenEdges.NONE.side(2f, 0));
	}

	@Test
	void aHoleAtTheTopMovesNothingAtTheSides() {
		final ScreenEdges edges = ScreenEdges.of(2400, 1080, 0, 1160, 0, 1240, 60);
		assertEquals(0, edges.side(2400 / 1080f, 0.03f));
		final float size = edges.clearSize(2400 / 1080f, 4 / 3f, 1);
		assertEquals(60, (1080 - (size * 1080)) / 2, 0.5f);
	}

	@Test
	void aPageOnlyShrinksForWhatReachesPastItsMargins() {
		final float aspect = 1600 / 720f;
		final ScreenEdges camera = ScreenEdges.of(1600, 720, 30, 0, 342, 64, 378);
		assertEquals(1, camera.pageSize(aspect, aspect, 1, 66 / 720f, 30 / 720f, 6 / 720f, 18 / 720f), 0.0001f);
		final ScreenEdges notch = ScreenEdges.of(1600, 720, 30, 0, 260, 90, 460);
		final float size = notch.pageSize(aspect, aspect, 1, 66 / 720f, 30 / 720f, 6 / 720f, 18 / 720f);
		assertEquals(90, (1600 - (size * 1468)) / 2, 0.5f);
		final ScreenEdges above = ScreenEdges.of(2960, 1848, 26, 1393, 0, 1567, 28);
		final float tablet = 2960 / 1848f;
		assertEquals(1, above.pageSize(tablet, tablet, 1, 66 / 1848f, 30 / 1848f, 6 / 1848f, 18 / 1848f), 0.0001f);
		final ScreenEdges round = ScreenEdges.of(1600, 720, 120);
		assertTrue(round.pageSize(aspect, aspect, 1, 66 / 720f, 30 / 720f, 6 / 720f, 18 / 720f) < 1);
	}

	@Test
	void aShallowCameraAboveTheInterfaceCostsItNoSize() {
		final float tablet = 2960 / 1848f;
		final float whole = TouchHudGeometry.fittingScale(tablet);
		ScreenEdges.show(ScreenEdges.of(2960, 1848, 26, 1393, 0, 1567, 28));
		assertEquals(whole, TouchHudGeometry.fittingScale(tablet), 0.025f, "only the corners count");
		ScreenEdges.show(ScreenEdges.of(2960, 1848, 26, 1393, 0, 1567, 100));
		assertTrue(TouchHudGeometry.fittingScale(tablet) < 1);
	}
}
