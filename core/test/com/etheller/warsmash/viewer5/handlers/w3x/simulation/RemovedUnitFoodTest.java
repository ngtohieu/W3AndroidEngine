package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.LongMap;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** Measured on 1.29: the food a removed unit uses and the food it makes count until the step takes it out. */
class RemovedUnitFoodTest {
	private static final class NoUnitTypes extends CUnitData {
		private NoUnitTypes() {
			super(null, null, null, null, null, 0, 1);
		}

		@Override
		public CUnitType getUnitType(final War3ID rawcode) {
			return null;
		}
	}

	private static final int BASE_CAP = 12;
	private static final int FARM_FOOD = 6;
	private static final int FOOTMAN_FOOD = 2;

	private CSimulation game;
	private CPlayer player;
	private CPlayer other;
	private CUnit farm;
	private CUnit footman;

	@BeforeEach
	void buildSimulation() {
		this.game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.game, "unitSlots", new CUnitSlots());
		for (final String list : new String[] { "units", "newUnits", "removedUnits" }) {
			TestObjects.set(this.game, list, new ArrayList<>());
		}
		for (final String map : new String[] { "handleIdToUnit", "handleIdToAbility" }) {
			TestObjects.set(this.game, map, new HashMap<>());
		}
		TestObjects.set(this.game, "sharedVisions", new LongMap<>());
		TestObjects.set(this.game, "flyHeightChanges", new HashMap<>());
		TestObjects.set(this.game, "facingTurns", new HashMap<>());
		TestObjects.set(this.game, "unitInRangeEvents", new ArrayList<>());
		TestObjects.set(this.game, "gameTurnTick", 100);
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		TestObjects.set(this.game, "postUpdateCallbacks", new ArrayList<>());
		TestObjects.set(this.game, "queuedRequirementUpdates", new HashMap<>());
		TestObjects.set(this.game, "gameplayConstants", TestObjects.allocate(CGameplayConstants.class));
		TestObjects.set(this.game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.game, "unitData", new NoUnitTypes());
		TestObjects.set(this.game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(new Rectangle(0, 0, 1024, 1024), 32));
		TestObjects.set(this.game, "simulationRenderController",
				Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { SimulationRenderController.class },
						(proxy, method, args) -> null));
		this.player = new CPlayer(null, new float[2], new War3MapConfigPlayer(0, 1), null);
		this.other = new CPlayer(null, new float[2], new War3MapConfigPlayer(1, 1), null);
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(this.player, this.other)));
		this.player.setFoodCap(BASE_CAP);
		this.farm = unit(1, "hhou");
		this.footman = unit(2, "hfoo");
		this.player.setUnitFoodMade(this.farm, FARM_FOOD);
		this.player.setUnitFoodUsed(this.footman, FOOTMAN_FOOD);
		assertFood(BASE_CAP + FARM_FOOD, FOOTMAN_FOOD);
	}

	private CUnit unit(final int handleId, final String typeId) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "typeId", War3ID.fromString(typeId));
		final CUnit unit = new CUnit(handleId, 0, 0f, 0f, 100f, War3ID.fromString(typeId), 0f, 0f, 100, 0f, 0, 0, 522,
				0, type);
		unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		this.game.getUnits().add(unit);
		return unit;
	}

	private void endStep() {
		TestObjects.call(this.game, "finishAddingNewUnits", new Class<?>[0]);
	}

	private void assertFood(final int cap, final int used) {
		assertEquals(cap, this.player.getFoodCap(), "food cap");
		assertEquals(used, this.player.getFoodUsed(), "food used");
	}

	@Test
	void theFoodAFarmMakesGoesWithItAtTheEndOfTheStep() {
		this.game.removeUnit(this.farm);
		assertTrue(this.farm.isHidden());
		assertFood(BASE_CAP + FARM_FOOD, FOOTMAN_FOOD);
		endStep();
		assertFood(BASE_CAP, FOOTMAN_FOOD);
	}

	@Test
	void theFoodAUnitUsesIsFreeAtTheEndOfTheStep() {
		this.game.removeUnit(this.footman);
		assertFood(BASE_CAP + FARM_FOOD, FOOTMAN_FOOD);
		endStep();
		assertFood(BASE_CAP + FARM_FOOD, 0);
	}

	@Test
	void aFarmRemovedTwiceTakesItsFoodBackOnce() {
		this.game.removeUnit(this.farm);
		this.game.removeUnit(this.farm);
		assertFood(BASE_CAP + FARM_FOOD, FOOTMAN_FOOD);
		endStep();
		assertFood(BASE_CAP, FOOTMAN_FOOD);
		this.game.removeUnit(this.farm);
		endStep();
		assertFood(BASE_CAP, FOOTMAN_FOOD);
	}

	@Test
	void aFarmKilledAfterItsRemovalTakesItsFoodBackOnce() {
		this.game.removeUnit(this.farm);
		assertFood(BASE_CAP + FARM_FOOD, FOOTMAN_FOOD);
		this.farm.kill(this.game);
		assertFood(BASE_CAP, FOOTMAN_FOOD);
		endStep();
		assertFood(BASE_CAP, FOOTMAN_FOOD);
	}

	@Test
	void aFarmAlreadyGoneAtTheEndOfTheStepStillTakesItsFoodBack() {
		this.game.removeUnit(this.farm);
		TestObjects.set(this.farm, "removedFromGame", true);
		assertFood(BASE_CAP + FARM_FOOD, FOOTMAN_FOOD);
		endStep();
		assertFood(BASE_CAP, FOOTMAN_FOOD);
	}

	@Test
	void theFoodIsTakenFromTheOwnerAtTheEndOfTheStep() {
		this.game.removeUnit(this.farm);
		this.player.setUnitFoodMade(this.farm, 0);
		TestObjects.set(this.farm, "playerIndex", 1);
		this.other.setUnitFoodMade(this.farm, FARM_FOOD);
		endStep();
		assertFood(BASE_CAP, FOOTMAN_FOOD);
		assertEquals(0, this.other.getFoodCap());
	}
}
