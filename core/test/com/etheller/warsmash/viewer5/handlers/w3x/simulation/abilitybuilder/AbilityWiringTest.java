package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.BuilderBench.BenchUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveFlexTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.listener.ABAttackPreDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.listener.ABDamageTakenListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackInstant;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackEffectListenerStacking;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerDamageModResult;

/** Abilities of the behavior files that give back or end what they started. */
class AbilityWiringTest {
	private final BuilderBench bench = new BuilderBench();
	private final BenchUnit caster = this.bench.unit(100, 100);
	private final BenchUnit target = this.bench.unit(400, 100);

	private void target(final BenchUnit unit) {
		this.bench.store.put(ABLocalStoreKeys.ABILITYTARGETEDUNIT + BuilderBench.CAST_ID, unit);
	}

	/** Runs game steps in which the unit ticks its buffs. */
	private void tick(final BenchUnit unit, final int steps) {
		for (int i = 0; i < steps; i++) {
			this.bench.steps(1);
			for (final CAbility ability : new ArrayList<>(unit.getAbilities())) {
				if (unit.getAbilities().contains(ability)) {
					ability.onTick(this.bench.game, unit);
				}
			}
		}
	}

	@Test
	void aSecondPoisoningDoesNotMakeUpForTheTimeSinceTheFirst() {
		this.bench.ability("Aliq", 0, 2, "8", "0.5", "0.5", "0");
		this.bench.store.put(ABLocalStoreKeys.ATTACKTARGET + BuilderBench.CAST_ID, this.target);
		this.bench.run(this.bench.config.getReuseActions().get("setup"), this.caster);
		this.bench.run(this.bench.config.getReuseActions().get("onHit"), this.caster);
		tick(this.target, 200);
		final int damages = this.target.damageSteps.size();
		assertTrue(damages > 0);
		this.bench.run(this.bench.config.getReuseActions().get("onHit"), this.caster);
		tick(this.target, 100);
		assertEquals(2 * damages, this.target.damageSteps.size(), this.target.damageSteps::toString);
	}

	@Test
	void shadowStrikeSlowsItsTargetBesidesDamagingIt() {
		this.bench.ability("AEsh", 0, 15, "10", "0.5", "0.4", "3", "75");
		target(this.target);
		final float speed = this.target.getSpeed();
		this.bench.run(this.bench.config.getOnEndCasting(), this.caster);
		assertEquals(1, this.target.damageSteps.size());
		assertEquals(speed * 0.5f, this.target.getSpeed(), 1f);
		tick(this.target, 400);
		assertEquals(speed, this.target.getSpeed(), 1f);
	}

	@Test
	void onlyTheHitOfAShadowStrikeIsAnswered() {
		this.bench.ability("AEsh", 0, 3, "10", "0.5", "0.4", "3", "75");
		target(this.target);
		this.bench.run(this.bench.config.getOnEndCasting(), this.caster);
		tick(this.target, 100);
		assertEquals(List.of(75f, 10f, 10f), this.target.damages);
		assertEquals(List.of(false, true, true), this.target.unanswered);
	}

	private static long damageListeners(final BenchUnit unit) {
		return ((List<?>) TestObjects.get(unit, "damageTakenListeners")).stream()
				.filter(ABDamageTakenListener.class::isInstance).count();
	}

	@Test
	void sleepThatEndsByTimeNoLongerWaitsForDamage() {
		this.bench.ability("AUsl", 0, 5, "1");
		target(this.target);
		this.bench.run(this.bench.config.getOnAddAbility(), this.caster);
		this.bench.run(this.bench.config.getOnEndCasting(), this.caster);
		assertEquals(1, damageListeners(this.target));
		tick(this.target, 120);
		assertEquals(0, damageListeners(this.target));
	}

	@Test
	void regenerationThatEndsByTimeNoLongerWaitsForDamage() {
		this.bench.ability("AIrg", 0, 5, "100", "0", "3", "0", "1");
		final CAbilityAbilityBuilderActiveFlexTarget flex = TestObjects
				.allocate(CAbilityAbilityBuilderActiveFlexTarget.class);
		TestObjects.set(flex, "targetedSpell", true);
		this.bench.store.put(ABLocalStoreKeys.ISFLEXABILITY, flex);
		target(this.target);
		this.bench.run(this.bench.config.getOnEndCasting(), this.caster);
		assertEquals(1, damageListeners(this.target));
		tick(this.target, 120);
		assertEquals(0, damageListeners(this.target));
	}

	@Test
	void aBlockedLeashDoesNotHoldItsTarget() {
		this.bench.ability("Amls", 0, 3, "30");
		target(this.target);
		this.target.blocksSpells = true;
		this.bench.run(this.bench.config.getOnAddDisabledAbility(), this.caster);
		this.bench.run(this.bench.config.getOnBeginCasting(), this.caster);
		this.bench.run(this.bench.config.getOnEndCasting(), this.caster);
		assertEquals(0, stateMods(this.target));
		this.target.blocksSpells = false;
		this.bench.run(this.bench.config.getOnBeginCasting(), this.caster);
		this.bench.run(this.bench.config.getOnEndCasting(), this.caster);
		assertEquals(1, stateMods(this.target));
	}

	private static int stateMods(final BenchUnit unit) {
		return ((List<?>) TestObjects.get(unit, "stateModBuffs")).size();
	}

	@Test
	void unitsOfTheSecondVengeanceTypeDieWhenTheirTimeIsUp() {
		this.bench.ability("Avng", 0, 3, "1", "1", "hfoo", "hfoo", "0", "0");
		target(this.target);
		this.bench.run(this.bench.config.getOnAddDisabledAbility(), this.caster);
		this.bench.run(this.bench.config.getOnAddAbility(), this.caster);
		this.bench.run(this.bench.config.getOnEndCasting(), this.caster);
		assertEquals(2, this.bench.created.size());
		for (final BenchUnit unit : this.bench.created) {
			assertFalse(unit.killed);
			tick(unit, 80);
			assertTrue(unit.killed);
		}
	}

	/** The units alive after a cast that calls one unit of each kind. */
	private long called(final String id, final String allowed) {
		this.bench.ability(id, 0, 3, "1", "1", "hfoo", "hfoo", allowed, "0");
		this.bench.created.clear();
		target(this.target);
		this.bench.run(this.bench.config.getOnAddDisabledAbility(), this.caster);
		this.bench.run(this.bench.config.getOnAddAbility(), this.caster);
		this.bench.run(this.bench.config.getOnEndCasting(), this.caster);
		return this.bench.created.stream().filter(unit -> !unit.killed).count();
	}

	@Test
	void aNegativeNumberOfAllowedUnitsIsNoLimitAsZeroIs() {
		assertTimeoutPreemptively(Duration.ofSeconds(30), () -> {
			for (final String id : new String[] { "AUcb", "Avng" }) {
				assertEquals(2, called(id, "0"), id);
				assertEquals(2, called(id, "-1"), id);
			}
		});
	}

	private static int deathEffects(final BenchUnit unit) {
		int count = 0;
		for (final Object effects : ((Map<?, ?>) TestObjects.get(unit, "deathReplacementEffects")).values()) {
			count += ((List<?>) effects).size();
		}
		return count;
	}

	@Test
	void aRemovedRaisingAbilityNoLongerWaitsForTheDeathOfItsUnit() {
		for (final String id : new String[] { "AUcb", "Avng" }) {
			this.bench.ability(id, 0, 3, "1", "1", "hfoo", "hfoo", "0", "0");
			this.bench.run(this.bench.config.getOnAddAbility(), this.caster);
			assertEquals(1, deathEffects(this.caster), id);
			if (this.bench.config.getOnRemoveAbility() != null) {
				this.bench.run(this.bench.config.getOnRemoveAbility(), this.caster);
			}
			assertEquals(0, deathEffects(this.caster), id);
		}
	}

	@Test
	void aRemovedArrowAbilityNoLongerChangesTheAttacks() {
		this.bench.ability("AEpa", 0, 3, "1", "1", "0.1", "0.1", "0");
		this.bench.run(this.bench.config.getOnAddDisabledAbility(), this.caster);
		this.bench.store.put(ABLocalStoreKeys.ISAUTOCASTON, true);
		this.bench.run(this.bench.config.getOnChangeAutoCast(), this.caster);
		this.bench.store.remove(ABLocalStoreKeys.ISAUTOCASTON);
		final List<?> modifiers = (List<?>) TestObjects.get(this.caster, "attackModifiers");
		assertEquals(1, modifiers.size());
		if (this.bench.config.getOnRemoveDisabledAbility() != null) {
			this.bench.run(this.bench.config.getOnRemoveDisabledAbility(), this.caster);
		}
		assertEquals(0, modifiers.size());
	}

	@Test
	void invisibilityCastAgainStaysOneInvisibility() {
		for (final String id : new String[] { "Aivs", "AIvi" }) {
			final BenchUnit unit = this.bench.unit(700, 100);
			this.bench.ability(id, 0, 30, "0");
			target(unit);
			this.bench.run(this.bench.config.getOnAddDisabledAbility(), unit);
			this.bench.run(this.bench.config.getOnEndCasting(), unit);
			tick(unit, 60);
			this.bench.run(this.bench.config.getOnEndCasting(), unit);
			assertEquals(1, ((List<?>) TestObjects.get(unit, "behaviorChangeListeners")).size(), id);
			assertEquals(0.5f, unit.getShownVertexColor()[3], id);
			tick(unit, 600);
			assertEquals(0, stateMods(unit), id);
			assertEquals(1f, unit.getShownVertexColor()[3], id);
			assertEquals(0, ((List<?>) TestObjects.get(unit, "behaviorChangeListeners")).size(), id);
		}
	}

	@Test
	void anAttackOfAFlakCannonOnATreeOrTheGroundHasNoFlak() {
		this.bench.ability("Aflk", 100, 0, "150", "200", "10", "7", "5");
		this.bench.run(this.bench.config.getOnAddDisabledAbility(), this.caster);
		final ABAttackPreDamageListener listener = (ABAttackPreDamageListener) this.bench.store
				.get(ABLocalStoreKeys.LASTCREATEDAPrDL);
		final CUnitAttackInstant attack = TestObjects.allocate(CUnitAttackInstant.class);
		TestObjects.set(attack, "weaponType", CWeaponType.INSTANT);
		final CUnitAttackEffectListenerStacking stacking = listener.onAttack(this.bench.game, this.caster,
				new AbilityPointTarget(400, 100), new AbilityPointTarget(400, 100), attack, null,
				new CUnitAttackPreDamageListenerDamageModResult(10));
		assertFalse(stacking.isAllowStacking());
		assertEquals(Arrays.asList(), this.target.damageSteps);
	}
}
