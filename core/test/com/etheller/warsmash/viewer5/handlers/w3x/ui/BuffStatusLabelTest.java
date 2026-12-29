package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UnitDetailsModel;

/** The "Status:" label of the info panel: 1.29 draws it for a unit without buffs too. */
class BuffStatusLabelTest {
	private static boolean shown(final boolean allowed, final boolean building) {
		final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
		final MeleeUIInfoPanel panel = new MeleeUIInfoPanel(ui);
		TestObjects.set(ui, "infoPanel", panel);
		final StringFrame label = TestObjects.allocate(StringFrame.class);
		TestObjects.set(panel, "smashBuffStatusBar", label);
		TestObjects.set(panel, "buffStatusAllowed", allowed);
		final UnitDetailsModel unit = TestObjects.allocate(UnitDetailsModel.class);
		unit.building = building;
		panel.hideBuffStatus();
		new MeleeUICommands(ui).showBuffs(unit);
		return label.isVisible();
	}

	@Test
	void aUnitWithoutBuffsHasTheLabel() {
		assertEquals(true, shown(true, false));
	}

	@Test
	void aBuildingOrAGroupHasNone() {
		assertEquals(false, shown(true, true));
		assertEquals(false, shown(false, false));
	}
}
