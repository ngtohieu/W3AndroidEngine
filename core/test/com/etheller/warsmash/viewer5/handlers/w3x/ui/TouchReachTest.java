package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;

class TouchReachTest {
	/** Two buttons beside each other with a gap of 20 pixels between them, x 100..200 and 220..320, y 100..200. */
	private static final TouchReach.Clickable BUTTONS = (x, y) -> (y >= 100) && (y < 200)
			&& (((x >= 100) && (x < 200)) || ((x >= 220) && (x < 320)));

	@Test
	void theRadiusGrowsWithTheDensity() {
		assertEquals(6, TouchReach.radius(1));
		assertEquals(18, TouchReach.radius(3));
	}

	@Test
	void aTapInTheGapGoesToTheNearerButton() {
		final TouchReach reach = new TouchReach();
		reach.press(204, 150, 18, BUTTONS);
		assertEquals(199, reach.x(204));
		assertEquals(150, reach.y(150));
		reach.press(215, 150, 18, BUTTONS);
		assertEquals(220, reach.x(215));
	}

	@Test
	void aTapOffTheCornerFindsTheButton() {
		final TouchReach reach = new TouchReach();
		reach.press(94, 94, 18, BUTTONS);
		assertTrue(BUTTONS.at(reach.x(94), reach.y(94)));
	}

	@Test
	void aTapFartherThanTheReachStaysWhereItIs() {
		final TouchReach reach = new TouchReach();
		reach.press(204, 150, 18, BUTTONS);
		reach.press(150, 219, 18, BUTTONS);
		assertEquals(150, reach.x(150));
		assertEquals(219, reach.y(219));
		reach.press(150, 217, 18, BUTTONS);
		assertEquals(199, reach.y(217));
	}

	@Test
	void theReleaseIsMovedAsThePressWas() {
		final TouchReach reach = new TouchReach();
		reach.press(204, 150, 18, BUTTONS);
		assertEquals(199, reach.x(204));
		// a finger that slides far off lets go of the button
		assertEquals(395, reach.x(400));
		reach.clear();
		assertEquals(204, reach.x(204));
	}

	@Test
	void noReachAsksNothing() {
		final TouchReach reach = new TouchReach();
		reach.press(204, 150, 0, (x, y) -> fail("asked for " + x + "," + y));
		assertEquals(204, reach.x(204));
	}
}
