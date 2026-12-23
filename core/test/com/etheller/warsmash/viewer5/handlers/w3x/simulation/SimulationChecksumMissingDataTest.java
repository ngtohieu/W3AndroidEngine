package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemHeal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/** A unit with no type, no order or an ability without an id is hashed and its cooldown asked like any other. */
class SimulationChecksumMissingDataTest {
	private static CUnit bareUnit(final List<CAbility> abilities) {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "abilities", abilities);
		for (final java.lang.reflect.Field field : CUnit.class.getDeclaredFields()) {
			final Class<?> type = field.getType();
			if (!field.getName().equals("abilities") && (type.getPackage() == CUnit.class.getPackage())
					&& !type.isInterface() && !java.lang.reflect.Modifier.isAbstract(type.getModifiers())
					&& !type.isEnum()) {
				try {
					final java.lang.reflect.Constructor<?> constructor = type.getDeclaredConstructor();
					constructor.setAccessible(true);
					TestObjects.set(unit, field.getName(), constructor.newInstance());
				}
				catch (final ReflectiveOperationException noPlainState) {
					// not a state holder the unit starts with
				}
			}
		}
		TestObjects.set(unit, "rawcodeToCooldownExpireTime", new com.badlogic.gdx.utils.IntIntMap());
		TestObjects.set(unit, "rawcodeToCooldownStartTime", new com.badlogic.gdx.utils.IntIntMap());
		TestObjects.set(unit, "ownCooldowns", new ArrayList<>());
		return unit;
	}

	@Test
	void aCooldownOfAnAbilityWithoutAnIdIsNone() {
		final CUnit unit = bareUnit(new ArrayList<>());
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		assertEquals(0, unit.getCooldownRemainingTicks(game, (War3ID) null));
		assertEquals(0, unit.getCooldownLengthDisplayTicks(game, (War3ID) null));
		assertDoesNotThrow(() -> unit.beginCooldown(game, null, 5f));
	}

	@Test
	void aUnitWithoutTypeOrderAndAbilityIdsIsHashed() {
		final List<CAbility> abilities = new ArrayList<>();
		final CBuff buff = TestObjects.allocate(ABBuffStun.class);
		TestObjects.set(buff, "expiry", new com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CExactExpiry());
		abilities.add((CAbility) buff);
		final CUnit unit = bareUnit(abilities);
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(game, "gameTurnTick", 10);
		assertDoesNotThrow(() -> new SimulationChecksum().unitRow(game, unit));
	}

	private static int unitChecksum(final CSimulation game, final CUnit unit) throws IOException {
		final SimulationChecksum checksum = new SimulationChecksum();
		checksum.plainRow(unit, (rows, key) -> rows.unitRow(game, (CUnit) key));
		return checksum.checksumSoFar();
	}

	@Test
	void theCooldownOfOneItemIsHashed() throws IOException {
		final CAbilityItemHeal heal = new CAbilityItemHeal(7, CAbilityItemHeal.CODE, CAbilityItemHeal.CODE, 100, 20, 0);
		final CUnit unit = bareUnit(new ArrayList<>(List.of(heal)));
		TestObjects.set(unit, "stateNotifier", new CUnitStateListener.CUnitStateNotifier());
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(game, "players", new ArrayList<>(List.of(TestObjects.allocate(CPlayer.class))));
		final int ready = unitChecksum(game, unit);
		unit.beginOwnCooldown(game, heal, CAbilityItemHeal.CODE, 5f);
		final int cooling = unitChecksum(game, unit);
		assertNotEquals(ready, cooling);
		TestObjects.set(game, "gameTurnTick", 1);
		assertNotEquals(cooling, unitChecksum(game, unit));
	}

	private static int itemChecksum(final CSimulation game) {
		final SimulationChecksum checksum = new SimulationChecksum();
		TestObjects.call(checksum, "hashItems", new Class<?>[] { CSimulation.class }, game);
		return checksum.checksumSoFar();
	}

	@Test
	void theLastUseOfAnItemIsHashed() {
		final CItem item = new CItem(2, 0, 0, 75, CAbilityItemHeal.CODE, TestObjects.allocate(CItemType.class));
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(game, "items", new ArrayList<>(List.of(item)));
		final int plain = itemChecksum(game);
		item.setCharges(1);
		item.setChargesByScript(0);
		assertNotEquals(plain, itemChecksum(game));
	}

	/** An item's ability cools down under the group of its item or the code it is made from, not under its own id. */
	@Test
	void theCooldownOfAnItemsAbilityIsHashed() throws IOException {
		final War3ID alias = War3ID.fromString("AIh1");
		final CAbilityItemHeal heal = new CAbilityItemHeal(7, alias, alias, 100, 20, 0);
		final CItemType type = TestObjects.allocate(CItemType.class);
		heal.setItemAbility(new CItem(2, 0, 0, 75, War3ID.fromString("phea"), type), 0);
		final CUnit unit = bareUnit(new ArrayList<>(List.of(heal)));
		TestObjects.set(unit, "stateNotifier", new CUnitStateListener.CUnitStateNotifier());
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(game, "players", new ArrayList<>(List.of(TestObjects.allocate(CPlayer.class))));
		final int ready = unitChecksum(game, unit);
		unit.beginCooldown(game, CAbilityItemHeal.CODE, 5f);
		final int cooling = unitChecksum(game, unit);
		assertNotEquals(ready, cooling);
		TestObjects.set(game, "gameTurnTick", 1);
		assertNotEquals(cooling, unitChecksum(game, unit));

		TestObjects.set(type, "cooldownGroup", War3ID.fromString("AIgr"));
		assertEquals(ready, unitChecksum(game, unit));
		unit.beginCooldown(game, War3ID.fromString("AIgr"), 5f);
		assertNotEquals(ready, unitChecksum(game, unit));
	}
}
