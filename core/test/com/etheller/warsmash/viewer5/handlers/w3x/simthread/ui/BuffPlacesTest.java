package com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.ui.MeleeUI;

/** Which buffs of a unit get a place in the bar under its state. */
class BuffPlacesTest {
	private static UnitDetailsModel shown(final int... buffIds) {
		final UnitDetailsModel shown = new UnitDetailsModel();
		for (final int buffId : buffIds) {
			shown.buffIds[shown.buffCount++] = buffId;
		}
		return shown;
	}

	@Test
	void aSecondBuffOfOneTypeTakesNoPlace() {
		assertTrue(CommandCardModelBuilder.takesBuffPlace(shown(1, 2), 3, "icon"));
		assertFalse(CommandCardModelBuilder.takesBuffPlace(shown(1, 2), 1, "icon"));
	}

	@Test
	void aBuffWithoutAnIconTakesNoPlace() {
		assertFalse(CommandCardModelBuilder.takesBuffPlace(shown(), 1, ""));
		assertFalse(CommandCardModelBuilder.takesBuffPlace(shown(), 1, null));
	}

	@Test
	void aLeftOverIdOfAnEarlierUnitDoesNotCount() {
		final UnitDetailsModel shown = shown(1);
		shown.buffCount = 0;
		assertTrue(CommandCardModelBuilder.takesBuffPlace(shown, 1, "icon"));
	}

	@Test
	void theBarHasEightPlaces() throws ReflectiveOperationException {
		final Field places = MeleeUI.class.getDeclaredField("BUFF_DISPLAY_MAX");
		places.setAccessible(true);
		assertEquals(8, places.getInt(null));
	}
}
