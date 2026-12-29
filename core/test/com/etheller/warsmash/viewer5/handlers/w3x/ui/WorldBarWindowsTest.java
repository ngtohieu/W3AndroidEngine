package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;

/** Unit bars are not drawn where a dialog stands: what is left of the strip the world is seen in. */
class WorldBarWindowsTest {
	private static final Rectangle SCREEN = new Rectangle(0, 0, 100, 60);

	private static float area(final List<Rectangle> parts) {
		float area = 0;
		for (final Rectangle part : parts) {
			area += part.width * part.height;
		}
		return area;
	}

	@Test
	void aDialogIsLeftOutAndEverythingElseIsCovered() {
		final Rectangle dialog = new Rectangle(30, 20, 40, 30);
		final List<Rectangle> parts = MeleeUITooltips.outside(SCREEN, Collections.singletonList(dialog));
		for (final Rectangle part : parts) {
			assertFalse(part.overlaps(dialog), part.toString());
		}
		assertEquals((100 * 60) - (40 * 30), area(parts), 0.001f);
	}

	@Test
	void twoWindowsThatOverlapAreBothLeftOut() {
		final Rectangle first = new Rectangle(10, 10, 30, 30);
		final Rectangle second = new Rectangle(30, 30, 30, 20);
		final List<Rectangle> parts = MeleeUITooltips.outside(SCREEN, Arrays.asList(first, second));
		for (final Rectangle part : parts) {
			assertFalse(part.overlaps(first) || part.overlaps(second), part.toString());
		}
		assertEquals((100 * 60) - (30 * 30) - (30 * 20) + (10 * 10), area(parts), 0.001f);
	}

	@Test
	void awayFromTheAreaAWindowCutsNothing() {
		final List<Rectangle> parts = MeleeUITooltips.outside(SCREEN,
				Collections.singletonList(new Rectangle(200, 0, 10, 10)));
		assertTrue((parts.size() == 1) && parts.get(0).equals(SCREEN));
	}
}
