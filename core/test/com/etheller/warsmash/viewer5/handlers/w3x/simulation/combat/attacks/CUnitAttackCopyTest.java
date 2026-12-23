package com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;

/** A copy of an attack starts from the times of the data, not from the ones the attack speed shortened. */
class CUnitAttackCopyTest {
	private static final float BACKSWING = 0.63f;
	private static final float DAMAGE_POINT = 0.37f;
	private static final float COOLDOWN = 1.35f;
	private static final EnumSet<CTargetType> TARGETS = EnumSet.of(CTargetType.GROUND);
	private static final EnumSet<SecondaryTag> TAGS = EnumSet.noneOf(SecondaryTag.class);

	/** One attack of every class. */
	private static List<CUnitAttack> attacks() {
		return List.of(
				new CUnitAttackNormal(BACKSWING, DAMAGE_POINT, CAttackType.NORMAL, COOLDOWN, 10, 2, 6, 1, 90, 250f, true,
						TARGETS, "sound", CWeaponType.NORMAL, TAGS),
				new CUnitAttackInstant(BACKSWING, DAMAGE_POINT, CAttackType.PIERCE, COOLDOWN, 10, 2, 6, 1, 600, 250f,
						true, TARGETS, "sound", CWeaponType.INSTANT, TAGS, "art"),
				new CUnitAttackMissile(BACKSWING, DAMAGE_POINT, CAttackType.PIERCE, COOLDOWN, 10, 2, 6, 1, 600, 250f,
						true, TARGETS, "sound", CWeaponType.MISSILE, TAGS, 0.1f, "art", true, 900),
				new CUnitAttackMissileBounce(BACKSWING, DAMAGE_POINT, CAttackType.PIERCE, COOLDOWN, 10, 2, 6, 1, 600,
						250f, true, TARGETS, "sound", CWeaponType.MBOUNCE, TAGS, 0.1f, "art", true, 900, 0.3f, 3, 250,
						TARGETS),
				new CUnitAttackMissileLine(BACKSWING, DAMAGE_POINT, CAttackType.PIERCE, COOLDOWN, 10, 2, 6, 1, 600,
						250f, true, TARGETS, "sound", CWeaponType.MLINE, TAGS, 0.1f, "art", true, 900, 200f, 50f, false),
				new CUnitAttackMissileSplash(BACKSWING, DAMAGE_POINT, CAttackType.SIEGE, COOLDOWN, 10, 2, 6, 1, 600,
						250f, true, TARGETS, "sound", CWeaponType.MSPLASH, TAGS, 0.1f, "art", true, 900, 50, 100, 150,
						TARGETS, 0.5f, 0.25f, false));
	}

	private static void assertBase(final CUnitAttack attack) {
		final String name = attack.getClass().getSimpleName();
		assertEquals(BACKSWING, attack.getAnimationBackswingPointBase(), 0f, name);
		assertEquals(DAMAGE_POINT, attack.getAnimationDamagePointBase(), 0f, name);
		assertEquals(COOLDOWN, attack.getCooldownTimeBase(), 0f, name);
	}

	private static void assertSameTimes(final CUnitAttack expected, final CUnitAttack actual) {
		final String name = expected.getClass().getSimpleName();
		assertEquals(expected.getAnimationBackswingPoint(), actual.getAnimationBackswingPoint(), 0f, name);
		assertEquals(expected.getAnimationDamagePoint(), actual.getAnimationDamagePoint(), 0f, name);
		assertEquals(expected.getCooldownTime(), actual.getCooldownTime(), 0f, name);
	}

	@Test
	void theCopyOfAnAttackWithAttackSpeedKeepsTheBaseTimes() {
		for (final CUnitAttack attack : attacks()) {
			attack.setAttackSpeedBonus(0.4f);
			attack.setAgilityAttackSpeedBonus(0.26f);
			attack.setAttackSpeedModifier(-0.1f);
			assertNotEquals(COOLDOWN, attack.getCooldownTime());

			final CUnitAttack copy = attack.copy();
			assertSame(attack.getClass(), copy.getClass());
			assertBase(copy);

			// the same speed gives the copy the times of the attack, not faster ones
			copy.setAttackSpeedBonus(0.4f);
			copy.setAgilityAttackSpeedBonus(0.26f);
			copy.setAttackSpeedModifier(-0.1f);
			assertSameTimes(attack, copy);
		}
	}

	@Test
	void theCopyOfAnUnchangedAttackHasItsTimes() {
		for (final CUnitAttack attack : attacks()) {
			final CUnitAttack copy = attack.copy();
			assertBase(copy);
			assertSameTimes(attack, copy);
			assertEquals(COOLDOWN, copy.getCooldownTime(), 0f);
		}
	}
}
