package com.etheller.warsmash.viewer5.handlers.w3x.camera;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;

class QuickPositionsTest {
	private long now = 5000;

	private static QuickPositions places(final int count) {
		final QuickPositions places = new QuickPositions();
		for (int i = 1; i <= count; i++) {
			places.add(i, -i);
		}
		return places;
	}

	private int[] presses(final QuickPositions places, final int count, final long apart) {
		final int[] seen = new int[count];
		for (int i = 0; i < count; i++) {
			final int place = places.press(this.now);
			seen[i] = (int) places.x(place);
			assertEquals(-seen[i], places.y(place));
			this.now += apart;
		}
		return seen;
	}

	@Test
	void quickPressesGoBackThroughTheLastEightPlacesAndRoundAgain() {
		assertArrayEquals(new int[] { 10, 9, 8, 7, 6, 5, 4, 3, 10 }, presses(places(10), 9, 150));
	}

	@Test
	void onlyFilledPlacesAreVisited() {
		assertArrayEquals(new int[] { 3, 2, 1, 3, 2 }, presses(places(3), 5, 1000));
		assertEquals(-1, new QuickPositions().press(0));
	}

	@Test
	void aPauseOrANewPlaceBeginsAtTheNewest() {
		final QuickPositions places = places(4);
		assertArrayEquals(new int[] { 4, 4, 4 }, presses(places, 3, 1001));
		assertArrayEquals(new int[] { 4, 3 }, presses(places, 2, 100));
		places.add(5, -5);
		assertArrayEquals(new int[] { 5, 4 }, presses(places, 2, 100));
	}

	@Test
	void theCameraKeepsAScriptsPlaceBesideTheAlertsAndCutsThemToItsBounds() {
		final GameCameraManager manager = new GameCameraManager(new CameraPreset[0], new CameraRates(0, 0, 0, 0, 1, 1));
		manager.target = new Vector3();
		assertFalse(manager.jumpToQuickPosition());
		manager.setCameraBounds(new Rectangle(-500, -500, 1000, 1000));
		manager.setQuickPosition(100, 200);
		manager.setQuickPosition(900, -900);
		assertTrue(manager.jumpToQuickPosition());
		assertEquals(500, manager.target.x);
		assertEquals(-500, manager.target.y);
		assertTrue(manager.jumpToQuickPosition());
		assertEquals(100, manager.target.x);
		assertEquals(200, manager.target.y);
	}
}
