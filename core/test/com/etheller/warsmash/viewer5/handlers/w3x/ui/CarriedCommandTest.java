package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;

class CarriedCommandTest {
	private static final int ORDER = 851983;

	private static CAbility ability(final String alias, final boolean usable) {
		return (CAbility) Proxy.newProxyInstance(CAbility.class.getClassLoader(), new Class<?>[] { CAbility.class },
				(proxy, method, arguments) -> {
					switch (method.getName()) {
					case "getAlias":
						return War3ID.fromString(alias);
					case "checkCanUse":
						final AbilityActivationReceiver receiver = (AbilityActivationReceiver) arguments[5];
						if (usable && (((Integer) arguments[3]) == ORDER)) {
							receiver.useOk();
						}
						else {
							receiver.disabled();
						}
						return null;
					case "equals":
						return proxy == arguments[0];
					default:
						throw new UnsupportedOperationException(method.getName());
					}
				});
	}

	private static CUnit unit(final CAbility... abilities) {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "abilities", new ArrayList<>(Arrays.asList(abilities)));
		return unit;
	}

	@Test
	void theCommandStaysWithItsUnitWhenAnotherLeavesTheSelection() {
		final CAbility attack = ability("Aatk", true);
		final CUnit first = unit(ability("Aatk", true));
		final CUnit giver = unit(attack);
		final CarriedCommand carried = CarriedCommand.find(null, Arrays.asList(first, giver), giver, attack,
				ORDER, 0, unit -> true);
		assertEquals(1, carried.unitIndex);
		assertSame(attack, carried.ability);
	}

	@Test
	void theCommandGoesToTheFirstUnitThatCanGiveTheOrder() {
		final CAbility attack = ability("Aatk", true);
		final CAbility others = ability("Aatk", true);
		final CUnit dead = unit(attack);
		final CarriedCommand carried = CarriedCommand.find(null,
				Arrays.asList(unit(ability("Aatk", false)), unit(ability("Amov", true), others)), dead, attack,
				ORDER, 0, unit -> true);
		assertEquals(1, carried.unitIndex);
		assertSame(others, carried.ability);
	}

	@Test
	void theCommandClosesWhenNobodyCanGiveTheOrder() {
		final CAbility heal = ability("Ahea", true);
		final CUnit priest = unit(heal);
		assertNull(CarriedCommand.find(null, Collections.singletonList(unit(ability("Aatk", true))), priest, heal,
				ORDER, 0, unit -> true));
		assertNull(CarriedCommand.find(null, Collections.emptyList(), priest, heal, ORDER, 0, unit -> true));
		final CAbility spent = ability("Ahea", false);
		final CUnit tired = unit(spent);
		assertNull(CarriedCommand.find(null, Collections.singletonList(tired), tired, spent, ORDER, 0, unit -> true));
	}

	@Test
	void anItemIsUsedOnlyByTheUnitThatCarriesIt() {
		final CAbilityInventory bag = TestObjects.allocate(CAbilityInventory.class);
		final CUnit hero = unit(bag);
		assertNull(CarriedCommand.find(null, Collections.singletonList(unit(TestObjects.allocate(CAbilityInventory.class))),
				hero, bag, ORDER, 0, unit -> true));
	}

	@Test
	void onlyAUnitThePlayerMayOrderTakesTheCommand() {
		final CAbility attack = ability("Aatk", true);
		final CUnit stranger = unit(ability("Aatk", true));
		final CUnit own = unit(ability("Aatk", true));
		final CarriedCommand carried = CarriedCommand.find(null, Arrays.asList(stranger, own), unit(attack), attack,
				ORDER, 0, unit -> unit != stranger);
		assertEquals(1, carried.unitIndex);
		assertNull(CarriedCommand.find(null, Collections.singletonList(stranger), stranger,
				stranger.getAbilities().get(0), ORDER, 0, unit -> unit != stranger));
	}
}
