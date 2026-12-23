package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackNormal;

/** A burrow attacks as many times faster as it has workers inside, on top of its own attack speed and not twice. */
class BurrowCooldownTest {
	private static final War3ID ALIAS = War3ID.fromString("Abun");
	private static final float COOLDOWN = 2.4f;

	private static CUnit unit(final int handleId) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		return new CUnit(handleId, 0, 0f, 0f, 100f, War3ID.fromString("otrb"), 0f, 0f, 100, 0f, 0, 0, 522, 0, type);
	}

	private static CAbilityCargoHoldBurrow hold() {
		return new CAbilityCargoHoldBurrow(9, ALIAS, ALIAS, 4, 0f, 100f, EnumSet.noneOf(CTargetType.class));
	}

	private static CUnitAttack attackOf(final CUnit burrow) {
		final CUnitAttack attack = new CUnitAttackNormal(0.6f, 0.4f, CAttackType.PIERCE, COOLDOWN, 20, 1, 5, 0, 700,
				250f, true, EnumSet.of(CTargetType.GROUND), "sound", CWeaponType.NORMAL,
				EnumSet.noneOf(SecondaryTag.class));
		burrow.setUnitSpecificAttacks(List.of(attack));
		return attack;
	}

	@Test
	void aBurrowHastedWhenItGetsTheHoldIsNotHastedTwice() {
		final CUnit burrow = unit(1);
		final CUnitAttack attack = attackOf(burrow);
		attack.setAttackSpeedModifier(0.5f);
		final CAbilityCargoHoldBurrow hold = hold();
		hold.onAdd(null, burrow);
		assertTrue(burrow.isDisableAttacks());

		hold.addUnit(burrow, unit(2));
		assertEquals(COOLDOWN, attack.getCooldownTimeBase(), 0f);
		assertEquals(COOLDOWN / 1.5f, attack.getCooldownTime(), 0f);
		hold.addUnit(burrow, unit(3));
		assertEquals(COOLDOWN / 2, attack.getCooldownTimeBase(), 0f);
		assertEquals((COOLDOWN / 2) / 1.5f, attack.getCooldownTime(), 0f);

		// without the bonus it is as fast as one that never had it
		attack.setAttackSpeedModifier(0f);
		assertEquals(COOLDOWN / 2, attack.getCooldownTime(), 0f);
	}

	@Test
	void theBaseIsBackWhenTheBurrowIsEmptiedAndLosesTheHoldAgainAndAgain() {
		final CUnit burrow = unit(1);
		final CUnitAttack attack = attackOf(burrow);
		attack.setAttackSpeedModifier(0.5f);
		final CAbilityCargoHoldBurrow hold = hold();
		for (int i = 0; i < 3; i++) {
			hold.onAdd(null, burrow);
			hold.addUnit(burrow, unit(2));
			hold.addUnit(burrow, unit(3));
			hold.removeUnitAtIndex(burrow, 1);
			hold.removeUnitAtIndex(burrow, 0);
			hold.onRemove(null, burrow);
			assertEquals(COOLDOWN, attack.getCooldownTimeBase(), 0f);
		}
	}

	@Test
	void aBurrowThatLosesTheHoldWithWorkersInsideCanAttack() {
		final CUnit burrow = unit(1);
		final CUnitAttack attack = attackOf(burrow);
		final CAbilityCargoHoldBurrow hold = new CAbilityCargoHoldBurrow(9, ALIAS, ALIAS, 4, 0f, 100f,
				EnumSet.noneOf(CTargetType.class)) {
			/** Puts nobody down: there is no map to stand on. */
			@Override
			public void unloadAllInstant(final CSimulation game, final CUnit caster) {
				while (!isEmpty()) {
					removeUnitAtIndex(caster, getCargoCount() - 1);
				}
			}
		};
		hold.onAdd(null, burrow);
		hold.addUnit(burrow, unit(2));
		hold.addUnit(burrow, unit(3));
		hold.onRemove(null, burrow);
		assertTrue(hold.isEmpty());
		assertFalse(burrow.isDisableAttacks());
		assertEquals(COOLDOWN, attack.getCooldownTimeBase(), 0f);
	}

	@Test
	void aWorkerRemovedFromTheGameInsideNoLongerCounts() {
		final CUnit burrow = unit(1);
		final CUnitAttack attack = attackOf(burrow);
		final CAbilityCargoHoldBurrow hold = hold();
		hold.onAdd(null, burrow);
		final CUnit first = unit(2);
		final CUnit second = unit(3);
		hold.addUnit(burrow, first);
		hold.addUnit(burrow, second);
		assertEquals(COOLDOWN / 2, attack.getCooldownTime(), 0f);
		hold.removeUnit(first);
		assertEquals(COOLDOWN, attack.getCooldownTime(), 0f);
		assertFalse(burrow.isDisableAttacks());
		hold.removeUnit(second);
		assertTrue(burrow.isDisableAttacks());
	}
}
