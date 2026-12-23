package com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;

/** A new time counts at once, shortened by the attack speed the attack already has. */
class CUnitAttackTimeSettersTest {
	@Test
	void everyTimeSetterCountsAtOnce() {
		final CUnitAttack attack = new CUnitAttackNormal(0.6f, 0.4f, CAttackType.NORMAL, 1.5f, 10, 1, 6, 1, 90, 250f,
				true, EnumSet.of(CTargetType.GROUND), "sound", CWeaponType.NORMAL, EnumSet.noneOf(SecondaryTag.class));
		attack.setAttackSpeedBonus(0.25f);
		attack.setAnimationBackswingPoint(1f);
		assertEquals(1f, attack.getAnimationBackswingPointBase(), 0f);
		assertEquals(0.8f, attack.getAnimationBackswingPoint(), 0f);
		assertEquals(0.4f / 1.25f, attack.getAnimationDamagePoint(), 0f);
		attack.setAnimationDamagePoint(0.5f);
		assertEquals(0.5f, attack.getAnimationDamagePointBase(), 0f);
		assertEquals(0.4f, attack.getAnimationDamagePoint(), 0f);
		attack.setCooldownTime(2f);
		assertEquals(1.6f, attack.getCooldownTime(), 0f);
	}
}
