package com.etheller.warsmash.input.touch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MouseDirectionTest {
	private static void turns(final MouseDirection direction, final float dx, final float dy, final float x,
			final float y) {
		// Adding zero makes a negative zero a plain one.
		assertEquals(x, direction.x(dx, dy) + 0f, direction + " x");
		assertEquals(y, direction.y(dx, dy) + 0f, direction + " y");
	}

	@Test
	void eachDirectionTurnsTheMotionByItsQuarters() {
		turns(MouseDirection.AUTOMATIC, 3, 0, 3, 0);
		turns(MouseDirection.AUTOMATIC, 0, 5, 0, 5);
		turns(MouseDirection.TURNED_LEFT, 3, 0, 0, -3);
		turns(MouseDirection.TURNED_LEFT, 0, 5, 5, 0);
		turns(MouseDirection.TURNED_RIGHT, 3, 0, 0, 3);
		turns(MouseDirection.TURNED_RIGHT, 0, 5, -5, 0);
	}

	@Test
	void whoNeverChoseOneKeepsTheMotionOfTheSystem() {
		assertEquals(MouseDirection.AUTOMATIC, MouseDirection.parse(null));
		assertEquals(MouseDirection.AUTOMATIC, MouseDirection.parse(""));
		assertEquals(MouseDirection.AUTOMATIC, MouseDirection.parse("sideways"));
		for (final MouseDirection direction : MouseDirection.values()) {
			assertEquals(direction, MouseDirection.parse(" " + direction.name().toLowerCase() + " "));
		}
	}

	@Test
	void theRemovedUpsideDownIsBothSwitchesUntilTheyAreSet() {
		assertEquals(MouseDirection.AUTOMATIC, MouseDirection.parse("UPSIDE_DOWN"));
		assertTrue(MouseDirection.inverted("", "UPSIDE_DOWN"));
		assertTrue(MouseDirection.inverted(null, " upside_down "));
		assertFalse(MouseDirection.inverted("0", "UPSIDE_DOWN"));
		assertTrue(MouseDirection.inverted("1", "TURNED_LEFT"));
		assertFalse(MouseDirection.inverted("", "TURNED_LEFT"));
		assertFalse(MouseDirection.inverted(null, null));
	}
}
