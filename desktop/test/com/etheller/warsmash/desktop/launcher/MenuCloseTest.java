package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MenuCloseTest {
	@Test
	void theReleaseThatOpenedAMenuLeavesItOpen() {
		assertFalse(Gui.closesMenu(true, false, true, false));
	}

	@Test
	void aLaterReleaseElsewhereClosesIt() {
		assertTrue(Gui.closesMenu(false, false, true, false));
		assertFalse(Gui.closesMenu(false, false, true, true));
		assertFalse(Gui.closesMenu(false, false, false, false));
	}

	@Test
	void aListTakesNoMoreRowsThanItsSideOfTheButtonHolds() {
		assertEquals(5, Gui.rowsThatFit(9, 328, 60, 8));
		assertEquals(3, Gui.rowsThatFit(3, 328, 60, 8));
		assertEquals(1, Gui.rowsThatFit(3, 20, 60, 8));
	}
}
