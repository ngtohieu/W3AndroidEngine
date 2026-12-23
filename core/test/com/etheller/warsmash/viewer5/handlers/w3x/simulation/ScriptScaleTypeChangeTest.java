package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static com.etheller.warsmash.viewer5.handlers.w3x.simulation.ProductionTestGame.KEEP;
import static com.etheller.warsmash.viewer5.handlers.w3x.simulation.ProductionTestGame.TOWN_HALL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The scale a script gave a unit is that of its picture and goes with the picture when the type changes. */
class ScriptScaleTypeChangeTest {
	private ProductionTestGame game;
	private CUnit townHall;

	@BeforeEach
	void makeScaledTownHall() {
		this.game = ProductionTestGame.create();
		this.townHall = this.game.addBuilding(TOWN_HALL);
		this.townHall.setScalingOverride(3f);
	}

	@Test
	void aFinishedUpgradeHasTheScaleOfItsOwnType() {
		this.townHall.beginUpgrade(this.game, KEEP);
		this.game.update(this.townHall, ProductionTestGame.BUILD_SECONDS / 2);
		assertEquals(3f, this.townHall.getScalingOverride());
		this.game.update(this.townHall, ProductionTestGame.BUILD_SECONDS);
		assertEquals(KEEP, this.townHall.getTypeId());
		assertNull(this.townHall.getScalingOverride());
	}

	@Test
	void theSameTypeAgainKeepsTheScale() {
		this.townHall.setTypeId(this.game, TOWN_HALL, true);
		assertEquals(3f, this.townHall.getScalingOverride());
	}
}
