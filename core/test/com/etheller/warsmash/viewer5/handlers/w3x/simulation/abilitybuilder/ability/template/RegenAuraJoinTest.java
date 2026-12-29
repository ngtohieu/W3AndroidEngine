package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.template;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

class RegenAuraJoinTest {
	private static CAbilityAbilityBuilderStatAuraTemplate aura(final String code) {
		final CAbilityTypeAbilityBuilderLevelData level = new CAbilityTypeAbilityBuilderLevelData(
				EnumSet.noneOf(CTargetType.class), 0, 0, 0, 0, 0, 0, Collections.<War3ID>emptyList(),
				Collections.<War3ID>emptyList(), 0, Collections.singletonList("0.01"), null, Collections.emptyList());
		return new CAbilityAbilityBuilderStatAuraTemplate(1, War3ID.fromString(code), War3ID.fromString("ANre"),
				Collections.singletonList(level), new HashMap<>(), Collections.emptyList(), null);
	}

	private static CUnit unit(final float life, final float mana) throws Exception {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "life", life);
		final Object stats = TestObjects
				.allocate(Class.forName("com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitStatsState"));
		TestObjects.set(stats, "maximumLife", 100);
		TestObjects.set(stats, "mana", mana);
		TestObjects.set(stats, "maximumMana", 100);
		TestObjects.set(unit, "stats", stats);
		return unit;
	}

	private static boolean takes(final CAbilityAbilityBuilderStatAuraTemplate aura, final CUnit unit) {
		TestObjects.set(aura, "targetMelee", true);
		TestObjects.set(aura, "targetRange", true);
		return aura.canJoin(unit);
	}

	@Test
	void theRegenerationAurasTakeOnlyAUnitThatLacksWhatTheyRestore() throws Exception {
		assertFalse(takes(aura("Aoar"), unit(100, 10)));
		assertTrue(takes(aura("Aoar"), unit(50, 100)));
		assertFalse(takes(aura("Aarm"), unit(50, 100)));
		assertTrue(takes(aura("Aarm"), unit(100, 10)));
		// any other aura takes a full unit too
		assertTrue(takes(aura("AHad"), unit(100, 100)));
	}

	@Test
	void theManaAuraHasItsBuffThoughTheDataNamesNone() throws Exception {
		final Field buff = CAbilityAbilityBuilderStatAuraTemplate.class.getDeclaredField("buffId");
		buff.setAccessible(true);
		assertEquals(War3ID.fromString("Barm"), buff.get(aura("Aarm")));
	}
}
