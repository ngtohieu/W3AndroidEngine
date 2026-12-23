package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.bloodmage.phoenix;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissileSplash;

/** The missile the fire flies on is made from the unit's attack as its data has it. */
class PhoenixFireMissileTest {
	private static final War3ID ALIAS = War3ID.fromString("Apxf");

	@Test
	void theFiresMissileTakesTheBaseTimesOfAHastedAttack() {
		final EnumSet<CTargetType> targets = EnumSet.of(CTargetType.GROUND);
		final CUnitAttack attack = new CUnitAttackMissileSplash(0.64f, 0.36f, CAttackType.MAGIC, 1.4f, 60, 1, 13, 1, 600,
				250f, true, targets, "sound", CWeaponType.MSPLASH, EnumSet.noneOf(SecondaryTag.class), 0f, "art", true,
				900, 50, 100, 150, targets, 0.5f, 0.25f, false);
		attack.setAttackSpeedBonus(0.4f);
		final CAbilityPhoenixFire ability = new CAbilityPhoenixFire(1, ALIAS, ALIAS, 0f, 1f, 600f, 1f, 3f, ALIAS,
				targets);
		final CUnitAttackMissile missile = (CUnitAttackMissile) TestObjects.call(ability, "missileFor",
				new Class<?>[] { CUnitAttack.class }, attack);
		assertEquals(CUnitAttackMissile.class, missile.getClass());
		assertEquals(0.64f, missile.getAnimationBackswingPointBase(), 0f);
		assertEquals(0.36f, missile.getAnimationDamagePointBase(), 0f);
		assertEquals(1.4f, missile.getCooldownTimeBase(), 0f);
		assertEquals(900, missile.getProjectileSpeed());
	}
}
