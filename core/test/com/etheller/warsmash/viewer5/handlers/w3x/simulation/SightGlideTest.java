package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SightGlideTest extends SimulationTestWorld {
	@Test
	void changesOfTheSightRadiusRunOverThreeSecondsAndAddUp() {
		final CUnit unit = create(GNOLL, OWNER, 1000, 1000);
		run(5);
		final float before = unit.getCurrentSightRadius(this.game);
		unit.addSightBonus(this.game, 600);
		assertEquals(before, unit.getCurrentSightRadius(this.game), 0.01f);
		run(SECOND);
		assertEquals(before + 200, unit.getCurrentSightRadius(this.game), 0.01f);
		unit.addSightBonus(this.game, -300);
		run(SECOND);
		assertEquals(before + 300, unit.getCurrentSightRadius(this.game), 0.01f);
		run(2 * SECOND);
		assertEquals(before + 300, unit.getCurrentSightRadius(this.game), 0.01f);
	}
}
