package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackNormal;

/** A ranged weapon measures to the centre of a destructable, a melee one to its pathing. */
class RangedReachOfDestructableTest extends SimulationTestWorld {

	private static final float X = 2048;

	private boolean reaches(final CWeaponType weapon, final float distance) throws Exception {
		final CDestructable gate = TestObjects.allocate(CDestructable.class);
		TestObjects.set(gate, "x", X);
		TestObjects.set(gate, "y", 2048f);
		TestObjects.set(gate, "destType", TestObjects.allocate(CDestructableType.class));
		final CUnit archer = create(GNOLL, OWNER, X + distance, 2048);
		final CUnitAttack attack = TestObjects.allocate(CUnitAttackNormal.class);
		TestObjects.set(attack, "weaponType", weapon);
		TestObjects.set(attack, "range", 500);
		final CBehaviorAttack behavior = new CBehaviorAttack(archer);
		TestObjects.set(behavior, "unitAttack", attack);
		TestObjects.set(behavior, "target", gate);
		return behavior.isWithinRange(this.game);
	}

	@Test
	void aRangedWeaponReachesARangeAndACellFromTheCentre() throws Exception {
		assertTrue(reaches(CWeaponType.MISSILE, 531));
		assertFalse(reaches(CWeaponType.INSTANT, 533));
		assertFalse(reaches(CWeaponType.NORMAL, 531), "a melee weapon keeps to range and the pathing");
	}
}
