package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UnitDetailsModel;

class PortraitLifeTextTest {
	private static String text(final boolean building, final boolean invulnerable) {
		final UnitDetailsModel model = new UnitDetailsModel();
		model.building = building;
		model.invulnerable = invulnerable;
		model.hp = 420;
		model.maxHp = 420;
		return MeleeUIInfoPanel.lifeText(model);
	}

	@Test
	void thePortraitTakesTheColourTheUnitIsDrawnWith() {
		final RenderUnit unit = TestObjects.allocate(RenderUnit.class);
		unit.playerIndex = 0;
		TestObjects.set(unit, "shownTeamColor", 1);
		assertEquals(1, MeleeUIInfoPanel.portraitTeamColor(unit));
	}

	@Test
	void anInvulnerableBuildingShowsNone() {
		assertEquals("", text(true, true));
	}

	@Test
	void anInvulnerableUnitAndAnOrdinaryBuildingShowIt() {
		assertEquals("420 / 420", text(false, true));
		assertEquals("420 / 420", text(true, false));
	}
}
