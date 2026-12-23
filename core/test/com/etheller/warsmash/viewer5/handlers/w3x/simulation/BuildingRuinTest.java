package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static com.etheller.warsmash.viewer5.handlers.w3x.simulation.ProductionTestGame.TOWN_HALL;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityOverlayedMinableMine;

/** How long a dead building stays in the game, and its handle with it. */
class BuildingRuinTest {
	private ProductionTestGame game;
	private CUnit building;

	@BeforeEach
	void buildGame() {
		this.game = ProductionTestGame.create();
		TestObjects.set(this.game.getGameplayConstants(), "structureDecayTime", 30f);
		TestObjects.set(this.game.getGameplayConstants(), "decayTime", 2f);
		this.building = this.game.addBuilding(TOWN_HALL);
		TestObjects.set(this.building, "structure", true);
		TestObjects.set(this.building.getUnitType(), "deathTime", 3f);
		this.building.setDecays(true);
	}

	/** Seconds from the death to the update that asks for the removal. */
	private float secondsAfterDeath() {
		this.building.kill(this.game);
		for (int steps = 1; steps < 2000; steps++) {
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			if (this.building.update(this.game)) {
				return steps * WarsmashConstants.SIMULATION_STEP_TIME;
			}
		}
		return Float.POSITIVE_INFINITY;
	}

	@Test
	void aRuinStaysThirtySecondsAfterTheDeath() {
		assertEquals(33, secondsAfterDeath(), 0.3f);
	}

	@Test
	void aBuildingThatMayStandOnAnotherLeavesARuinToo() {
		TestObjects.set(this.building.getUnitType(), "canBeBuiltOnThem", true);
		assertEquals(33, secondsAfterDeath(), 0.3f);
	}

	@Test
	void aMineOnTopOfAGoldMineIsGoneWithItsDeath() {
		this.building.add(this.game, new CAbilityOverlayedMinableMine(77, War3ID.fromString("Aenc"),
				War3ID.fromString("Aenc"), 100, 1, 1));
		assertEquals(3, secondsAfterDeath(), 0.15f);
	}
}
