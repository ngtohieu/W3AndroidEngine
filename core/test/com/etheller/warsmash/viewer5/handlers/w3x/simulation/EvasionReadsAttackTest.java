package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.jass.JassTextGenerator;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unitlisteners.internalCallbacks.ABCallbackGetTriggeringAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unitlisteners.internalCallbacks.ABCallbackGetTriggeringDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unitlisteners.internalConditions.ABConditionIsTriggeringDamageRanged;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCondition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.listener.ABAttackEvasionListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackInstant;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackNormal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerDamageModResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitDefaultAccuracyCheckListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/** An evasion written in a behaviour file sees the attack it may dodge as it is. */
class EvasionReadsAttackTest {
	private static class FlatGame extends CSimulation {
		private FlatGame() {
			super(null, 0, 0, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
		}

		@Override
		public int getTerrainHeight(final float x, final float y) {
			return 0;
		}
	}

	private final Map<String, Object> store = new HashMap<>();
	private final List<Object> seen = new ArrayList<>();

	private boolean attack(final CUnitAttack attack, final boolean dodges) throws IOException {
		final CUnitTargetChoiceTest world = new CUnitTargetChoiceTest();
		world.setUp();
		final CUnit attacker = world.unitAt(CUnitTargetChoiceTest.OWN, 2000, 2000, CTargetType.GROUND, attack, true);
		final CUnit target = world.unitAt(CUnitTargetChoiceTest.ENEMY, 2100, 2000, CTargetType.GROUND, null, true);
		target.addEvasionListener(new ABAttackEvasionListener(this.store, List.of(new ABCondition() {
			@Override
			public Boolean callback(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
					final int castId) {
				EvasionReadsAttackTest.this.seen
						.add(new ABConditionIsTriggeringDamageRanged().callback(game, caster, localStore, castId));
				EvasionReadsAttackTest.this.seen
						.add(new ABCallbackGetTriggeringAttackType().callback(game, caster, localStore, castId));
				EvasionReadsAttackTest.this.seen
						.add(new ABCallbackGetTriggeringDamageType().callback(game, caster, localStore, castId));
				return dodges;
			}

			@Override
			public String generateJassEquivalent(final JassTextGenerator jassTextGenerator) {
				return null;
			}
		}), 0, false));
		final CUnitAttackPreDamageListenerDamageModResult result = new CUnitAttackPreDamageListenerDamageModResult(10);
		new CUnitDefaultAccuracyCheckListener().onAttack(TestObjects.allocate(FlatGame.class), attacker, target, null,
				attack, attack.initialSettings(), result);
		assertTrue(this.store.isEmpty());
		return result.isMiss();
	}

	@Test
	void ofASword() throws IOException {
		assertFalse(attack(new CUnitAttackNormal(0.5f, 0.5f, CAttackType.NORMAL, 1.35f, 10, 2, 6, 1, 90, 250f, true,
				EnumSet.of(CTargetType.GROUND), "sound", CWeaponType.NORMAL, EnumSet.noneOf(SecondaryTag.class)), false));
		assertEquals(List.of(false, CAttackType.NORMAL, CDamageType.NORMAL), this.seen);
	}

	@Test
	void ofAGun() throws IOException {
		assertTrue(attack(new CUnitAttackInstant(0.5f, 0.5f, CAttackType.PIERCE, 1.35f, 10, 2, 6, 1, 600, 250f, true,
				EnumSet.of(CTargetType.GROUND), "sound", CWeaponType.INSTANT, EnumSet.noneOf(SecondaryTag.class), "art"),
				true));
		assertEquals(List.of(true, CAttackType.PIERCE, CDamageType.NORMAL), this.seen);
	}
}
