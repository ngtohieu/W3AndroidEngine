package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;

/** A negative mana amount in the data means none, or every button of the unit costs more than it has. */
class NegativeManaTest extends SimulationTestWorld {
	@Test
	void negativeAmountsAreNone() {
		final CUnitType type = type(War3ID.fromString("ncir"), false, 0, 0, 0);
		TestObjects.set(type, "manaMaximum", -1000000);
		TestObjects.set(type, "manaInitial", -1000000);

		assertEquals(0, type.getManaMaximum());
		assertEquals(0, type.getManaInitial());
	}
}
