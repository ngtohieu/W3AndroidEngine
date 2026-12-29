package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.AutocastType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorPatrol;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderGenericActive;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/** When a caster looks for a target of its autocast: 20 steps are a second, the units of the field are made at step 100. */
class AutocastRhythmTest {
	private static final int MADE = 100;
	private static final int FIRST_LOOK = MADE + 1;
	private static final int IDLE_PERIOD = 60;

	private final AutocastRig rig = new AutocastRig();

	private AutocastRig.Unit priest(final float x) {
		return this.rig.unit(0, x, 0, AutocastRig.type(600, 0.4f, 0.67f));
	}

	/** An ally no healing fills. */
	private AutocastRig.Unit wounded(final float x) {
		final AutocastRig.Unit ally = this.rig.unit(0, x, 1);
		ally.setMaximumLife(1000000);
		ally.setLife(this.rig.game, 100);
		return ally;
	}

	private static List<Integer> steps(final AutocastRig.Unit caster) {
		return caster.casts().stream().map(cast -> Integer.valueOf(cast.split(" ")[0])).collect(Collectors.toList());
	}

	private CAbilityAbilityBuilderGenericActive spell(final AutocastRig.Unit caster, final float cooldown) {
		return this.rig.give(caster, "humanUnitActives", "Ahea", 250, cooldown,
				EnumSet.of(CTargetType.GROUND, CTargetType.FRIEND, CTargetType.SELF));
	}

	@Test
	void aCasterCastsAgainAfterItsCastPointAndTheLongerOfBackswingAndCooldown() {
		final float[][] setups = { { 0.4f, 0.67f, 1.1f, 30 }, { 0.45f, 1.08f, 1, 31 }, { 0.6f, 1.4f, 1, 40 },
				{ 0, 0, 0, 20 } };
		for (final float[] setup : setups) {
			final AutocastRig field = new AutocastRig();
			final AutocastRig.Unit caster = field.unit(0, 0, 0, AutocastRig.type(600, setup[0], setup[1]));
			field.give(caster, "undeadUnitActives", "Acrs", 600, setup[2],
					EnumSet.of(CTargetType.GROUND, CTargetType.ENEMIES));
			// the enemies fight one of the caster's units; each is cursed once
			final AutocastRig.Unit victim = field.unit(0, 0, 400, AutocastRig.type(0, 0, 0));
			for (int i = 0; i < 4; i++) {
				field.fight(field.unit(1, 100 + (i * 40), 0, AutocastRig.type(0, 0, 0)), victim);
			}
			field.step(130);
			final List<Integer> steps = steps(caster);
			assertEquals(4, steps.size());
			assertEquals(FIRST_LOOK, steps.get(0));
			for (int i = 1; i < 4; i++) {
				// a look on the very step the cast ends comes a step later
				final int period = steps.get(i) - steps.get(i - 1);
				assertTrue((period == setup[3]) || (period == (setup[3] + 1)), "period " + period + " of " + setup[3]);
			}
		}
	}

	@Test
	void aHealerHealsAWoundedAllyEveryOneAndAHalfSeconds() {
		final AutocastRig.Unit priest = priest(0);
		spell(priest, 1.1f);
		wounded(100);
		this.rig.step(95);
		assertEquals(List.of(FIRST_LOOK, FIRST_LOOK + 30, FIRST_LOOK + 60, FIRST_LOOK + 90), steps(priest));
	}

	@Test
	void anIdleCasterLooksAtOnceAndThenEveryThreeSeconds() {
		final AutocastRig.Unit priest = priest(0);
		spell(priest, 1);
		this.rig.step(20);
		wounded(100);
		this.rig.step(100);
		assertEquals(FIRST_LOOK + IDLE_PERIOD, steps(priest).get(0));
	}

	/**
	 * Measured on 1.29: a blow that hits a wounded ally in range is healed 0.04 to 0.09 s later. A blow out of range, one
	 * of a friend and one while the autocast is off leave the clock as it is.
	 */
	@Test
	void aBlowOnAWoundedAllyInRangeIsHealedAtOnce() {
		assertEquals(MADE + 22, firstHealAfterBlow(100, 1, true));
		assertEquals(0, firstHealAfterBlow(700, 1, true));
		assertEquals(FIRST_LOOK + IDLE_PERIOD, firstHealAfterBlow(100, 0, true));
		assertEquals(FIRST_LOOK + IDLE_PERIOD, firstHealAfterBlow(100, 1, false));
	}

	/** These units have no armor and no damage tables, so the life the blow leaves is given. */
	private static void blow(final AutocastRig field, final CUnit attacker, final CUnit ally, final float lifeLeft) {
		ally.setLife(field.game, lifeLeft);
		ally.damage(field.game, attacker, new CGenericDamageFlags(true, false), CAttackType.NORMAL, CDamageType.NORMAL, "", 0);
	}

	/** The step of the first heal on an ally hit in step 21 by a unit of that player. */
	private static int firstHealAfterBlow(final float x, final int player, final boolean on) {
		final AutocastRig field = new AutocastRig();
		final AutocastRig.Unit priest = field.unit(0, 0, 0, AutocastRig.type(600, 0.4f, 0.67f));
		final CAbilityAbilityBuilderGenericActive heal = field.heal(priest);
		final AutocastRig.Unit ally = field.unit(0, x, 1);
		final AutocastRig.Unit attacker = field.unit(player, x + 50, 1);
		heal.setAutoCastOn(field.game, priest, on, true);
		field.step(21);
		blow(field, attacker, ally, 50);
		field.step(5);
		heal.setAutoCastOn(field.game, priest, true, true);
		field.step(IDLE_PERIOD);
		return priest.casts().isEmpty() ? 0 : steps(priest).get(0);
	}

	/** The clock goes on from where it was when the look at a blow finds nobody to heal. */
	@Test
	void aBlowThatLeavesNobodyToHealDoesNotMoveTheClock() {
		final AutocastRig.Unit priest = priest(0);
		spell(priest, 1);
		final AutocastRig.Unit ally = this.rig.unit(0, 100, 1);
		final AutocastRig.Unit attacker = this.rig.unit(1, 150, 1);
		this.rig.step(21);
		blow(this.rig, attacker, ally, 99.5f);
		this.rig.step(10);
		assertEquals(List.of(), steps(priest));
		ally.setLife(this.rig.game, 50);
		this.rig.step(IDLE_PERIOD);
		assertEquals(FIRST_LOOK + IDLE_PERIOD, steps(priest).get(0));
	}

	@Test
	void theLookComesWhenTheCooldownEndsAndMeanwhileEveryThreeSeconds() {
		for (final float cooldown : new float[] { 1.5f, 4 }) {
			final AutocastRig field = new AutocastRig();
			final AutocastRig.Unit priest = field.unit(0, 0, 0, AutocastRig.type(600, 0.4f, 0.67f));
			final CAbilityAbilityBuilderGenericActive heal = field.heal(priest);
			field.unit(0, 100, 0.5f);
			priest.beginCooldown(field.game, heal.getAlias(), cooldown);
			field.step(100);
			assertEquals(MADE + Math.round(cooldown * 20), steps(priest).get(0));
		}
	}

	@Test
	void aCooldownThatIsAFewStepsLateDoesNotCostAWholeBeat() {
		for (int late = 1; late <= 4; late++) {
			final AutocastRig field = new AutocastRig();
			final AutocastRig.Unit priest = field.unit(0, 0, 0, AutocastRig.type(600, 0.4f, 0.67f));
			final CAbilityAbilityBuilderGenericActive heal = field.heal(priest);
			field.unit(0, 100, 0.1f);
			field.step(20);
			final int next = steps(priest).get(0) + 28 + late;
			priest.beginCooldown(field.game, heal.getAlias(), (next - field.tick()) / 20f);
			field.step(40);
			assertEquals(next, steps(priest).get(1), late + " steps late");
		}
	}

	@Test
	void aWorkerGoesOnWithTheNextDamagedBuildingAtOnce() {
		for (final boolean ordered : new boolean[] { false, true }) {
			final AutocastRig field = new AutocastRig();
			final AutocastRig.Unit worker = field.unit(0, 0, 0, AutocastRig.type(600, 0, 0));
			field.repair(worker);
			final AutocastRig.Unit[] buildings = new AutocastRig.Unit[2];
			for (int i = 0; i < 2; i++) {
				final CUnitType type = AutocastRig.type(0, 0, 0);
				TestObjects.set(type, "repairTime", 10);
				TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND, CTargetType.REPAIRABLE));
				buildings[i] = field.unit(0, 60 + (i * 20), 0, type);
				buildings[i].setLife(field.game, 80);
			}
			if (ordered) {
				worker.order(field.game, OrderIds.repair, buildings[0]);
			}
			int whole = 0;
			int next = 0;
			for (int i = 0; (i < 200) && (next == 0); i++) {
				field.step(1);
				if ((whole == 0) && (buildings[0].getLife() >= 100)) {
					whole = field.tick();
				}
				if (buildings[1].getLife() > 80) {
					next = field.tick();
				}
			}
			assertTrue((whole > 0) && (next > 0) && ((next - whole) <= 3), "whole at " + whole + ", next at " + next);
		}
	}

	@Test
	void aMoonWellFillsOneAfterTheOtherWithoutAPause() {
		final AutocastRig.Unit well = this.rig.unit(0, 0, 0, AutocastRig.type(0, 0, 0));
		well.setMoveBehavior(null);
		well.setMaximumMana(5000);
		well.setMana(5000);
		this.rig.moonWell(well);
		final AutocastRig.Unit[] wounded = { halfDead(100), halfDead(200), halfDead(300) };
		this.rig.step(3);
		for (final AutocastRig.Unit unit : wounded) {
			assertEquals(100, unit.getLife());
		}
	}

	private AutocastRig.Unit halfDead(final float x) {
		return this.rig.unit(0, x, 0.5f);
	}

	@Test
	void aCastWhoseTargetIsLostOnTheWayDoesNotWaitForACooldownThatNeverBegan() {
		final AutocastRig.Unit caster = priest(0);
		TestObjects.set(this.rig.web(caster, 100), "cooldown", 12f);
		final AutocastRig.Unit first = this.rig.unit(1, 400, 1);
		this.rig.unit(1, 500, 1);
		this.rig.step(4);
		first.setHidden(true);
		this.rig.step(60);
		assertEquals(1, caster.casts().size());
		assertTrue(caster.casts().get(0).endsWith(" 4"), caster.casts().get(0));
	}

	@Test
	void turningTheAutocastOnDoesNotStartALookOfItsOwn() {
		for (final int onAfter : new int[] { 10, 30, 50 }) {
			final AutocastRig field = new AutocastRig();
			final AutocastRig.Unit priest = field.unit(0, 0, 0, AutocastRig.type(600, 0.4f, 0.67f));
			final CAbilityAbilityBuilderGenericActive heal = field.heal(priest);
			heal.setAutoCastOn(field.game, priest, false, true);
			field.unit(0, 100, 0.5f);
			field.step(onAfter);
			heal.setAutoCastOn(field.game, priest, true, true);
			field.step(70);
			assertEquals(FIRST_LOOK + IDLE_PERIOD, steps(priest).get(0), "turned on after " + onAfter + " steps");
		}
	}

	@Test
	void castersMadeTogetherLookTogether() {
		final AutocastRig.Unit first = priest(0);
		final AutocastRig.Unit second = priest(-1000);
		spell(first, 1);
		spell(second, 1);
		this.rig.step(20);
		wounded(100);
		wounded(-900);
		this.rig.step(100);
		assertEquals(steps(first), steps(second));
		assertEquals(FIRST_LOOK + IDLE_PERIOD, steps(first).get(0));
	}

	@Test
	void theLookComesAtOnceWhenAnOrderedCastEnds() {
		final AutocastRig.Unit priest = priest(0);
		final CAbilityAbilityBuilderGenericActive heal = spell(priest, 0);
		final AutocastRig.Unit ally = this.rig.unit(0, 100, 0.9f);
		heal.setAutoCastOn(this.rig.game, priest, false, true);
		this.rig.step(5);
		assertTrue(priest.order(this.rig.game, OrderIds.heal, ally));
		wounded(150);
		heal.setAutoCastOn(this.rig.game, priest, true, true);
		this.rig.step(40);
		// the heal takes effect after 0.4 s and the ally is whole
		assertEquals(List.of(MADE + 5, MADE + 14), steps(priest).subList(0, 2));
	}

	@Test
	void theLookComesAtOnceWhenAFightEnds() {
		final AutocastRig.Unit priest = priest(0);
		spell(priest, 1);
		this.rig.step(5);
		final CBehaviorAttack attack = new CBehaviorAttack(priest) {
			@Override
			public void begin(final CSimulation game) {
			}

			@Override
			public void end(final CSimulation game, final boolean interrupted) {
			}
		};
		priest.beginBehavior(this.rig.game, attack);
		wounded(100);
		priest.performDefaultBehavior(this.rig.game);
		this.rig.step(3);
		assertEquals(List.of(MADE + 6), steps(priest));
	}

	@Test
	void anAbilityAUnitGetsLaterLooksAtOnce() {
		final AutocastRig.Unit priest = priest(0);
		wounded(100);
		this.rig.step(17);
		spell(priest, 1);
		this.rig.step(3);
		assertEquals(List.of(MADE + 18), steps(priest));
	}

	@Test
	void aPatrollingCasterLooksOnItsOwnBeatWhateverStepThePatrolBeganOn() {
		for (int phase = 0; phase < 10; phase++) {
			final AutocastRig field = new AutocastRig();
			final AutocastRig.Unit priest = field.unit(0, 0, 0, AutocastRig.type(600, 0.4f, 0.67f));
			field.heal(priest);
			field.step(1 + phase);
			final CBehaviorPatrol patrol = new CBehaviorPatrol(priest);
			final AbilityPointTarget end = new AbilityPointTarget(3000, 0);
			patrol.reset(end);
			priest.beginBehavior(field.game, priest.getMoveBehavior().reset(end, patrol, false));
			field.unit(0, 1200, 0.5f);
			field.step(IDLE_PERIOD);
			assertEquals(FIRST_LOOK + IDLE_PERIOD, steps(priest).get(0), "patrol from step " + phase);
		}
	}

	@Test
	void aMoonWellWithoutManaLooksAgainAfterThreeSeconds() {
		final AutocastRig.Unit well = this.rig.unit(0, 0, 0, AutocastRig.type(0, 0, 0));
		well.setMoveBehavior(null);
		well.setMaximumMana(5000);
		well.setMana(0);
		this.rig.moonWell(well);
		final AutocastRig.Unit wounded = halfDead(100);
		this.rig.step(1);
		well.setMana(5000);
		this.rig.step(IDLE_PERIOD - 1);
		assertEquals(50, wounded.getLife());
		this.rig.step(1);
		assertEquals(100, wounded.getLife());
	}

	@Test
	void replenishTurnedOnAfterTheUnitsOwnUpdateLooksOnTheNextStep() {
		for (final boolean afterOwnUpdate : new boolean[] { false, true }) {
			final AutocastRig field = new AutocastRig();
			final AutocastRig.Unit wagon = field.unit(0, 0, 0, AutocastRig.type(600, 0, 0));
			final AtomicInteger looks = new AtomicInteger();
			field.step(20);
			TestObjects.set(wagon.acquisition, "nextIdleAutocastScanTick", field.tick() + 37);
			final CAutocastAbility replenish = (CAutocastAbility) Proxy.newProxyInstance(
					CAutocastAbility.class.getClassLoader(), new Class<?>[] { CAutocastAbility.class },
					(proxy, method, args) -> {
						switch (method.getName()) {
						case "getBaseOrderId":
							return OrderIds.replenish;
						case "getAutocastType":
							looks.incrementAndGet();
							return AutocastType.NONE;
						case "equals":
							return proxy == args[0];
						default:
							return method.getReturnType() == boolean.class ? false : null;
						}
					});
			if (afterOwnUpdate) {
				wagon.setAutocastAbility(field.game, replenish);
				field.step(1);
			}
			else {
				TestObjects.set(field.game, "gameTurnTick", field.tick() + 1);
				wagon.setAutocastAbility(field.game, replenish);
				wagon.autoAcquireIdleTargets(field.game, false);
			}
			assertTrue(looks.get() > 0, "turned on after the unit's own update: " + afterOwnUpdate);
		}
	}
}
