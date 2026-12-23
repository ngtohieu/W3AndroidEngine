package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderGenericActive;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.BehaviorTargetUnitVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAbilityProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAbilityProjectileListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** Which unit a caster takes for its autocast and which it leaves alone. Casters and targets have a collision of 16. */
class AutocastTargetTest {
	private static final EnumSet<CTargetType> FRIENDS = EnumSet.of(CTargetType.GROUND, CTargetType.FRIEND,
			CTargetType.SELF);
	private static final EnumSet<CTargetType> ENEMIES = EnumSet.of(CTargetType.GROUND, CTargetType.ENEMIES);

	private final AutocastRig rig = new AutocastRig();
	private CUnit near;
	private CUnit far;

	private AutocastRig.Unit caster(final float acquisition) {
		return this.rig.unit(0, 0, 0, AutocastRig.type(acquisition, 0.4f, 0.67f));
	}

	private AutocastRig.Unit healer(final float range) {
		final AutocastRig.Unit healer = caster(600);
		this.rig.give(healer, "humanUnitActives", "Ahea", range, 1, FRIENDS);
		return healer;
	}

	private AutocastRig.Unit ally(final float x, final float lifeShare) {
		return this.rig.unit(0, x, lifeShare);
	}

	private AutocastRig.Unit fighting(final int player, final float x, final CUnit victim) {
		final AutocastRig.Unit unit = this.rig.unit(player, x, 1);
		this.rig.fight(unit, victim);
		return unit;
	}

	private AutocastRig.Unit slower(final float acquisition, final String always) {
		final AutocastRig.Unit caster = caster(acquisition);
		this.rig.give(caster, "humanUnitActives", "Aslo", 700, 1, ENEMIES, "0.1", "0.1", always, "0");
		return caster;
	}

	private AutocastRig.Unit innerFire() {
		final AutocastRig.Unit caster = caster(600);
		this.rig.give(caster, "humanUnitActives", "Ainf", 500, 1, FRIENDS);
		return caster;
	}

	/** Whom the caster takes at its first look, 0 for nobody. */
	private int taken(final AutocastRig.Unit caster) {
		this.rig.step(1);
		CBehavior behavior = caster.getCurrentBehavior();
		if (behavior instanceof CBehaviorMove) {
			behavior = ((CBehaviorMove) behavior).getRangedBehavior();
		}
		final CUnit target = behavior.visit(BehaviorTargetUnitVisitor.INSTANCE);
		return target == null ? 0 : target.getHandleId();
	}

	@Test
	void healTakesTheLowestLifeShareInCastRange() {
		final AutocastRig.Unit healer = healer(350);
		ally(100, 0.6f);
		final CUnit worse = ally(300, 0.2f);
		assertEquals(worse.getHandleId(), taken(healer));
	}

	@Test
	void healPrefersAnyWoundedUnitInCastRangeToOneOutside() {
		final AutocastRig.Unit healer = healer(350);
		final CUnit near = ally(100, 0.9f);
		ally(450, 0.1f);
		assertEquals(near.getHandleId(), taken(healer));
	}

	@Test
	void outsideTheCastRangeHealTakesTheNearest() {
		final AutocastRig.Unit healer = healer(250);
		ally(500, 0.1f);
		final CUnit nearer = ally(400, 0.9f);
		assertEquals(nearer.getHandleId(), taken(healer));
	}

	@Test
	void aHealerHealsItselfOnlyWhenNobodyElseIsWounded() {
		final AutocastRig.Unit healer = healer(250);
		healer.setLife(this.rig.game, 10);
		final CUnit other = ally(500, 0.9f);
		assertEquals(other.getHandleId(), taken(healer));

		final AutocastRig alone = new AutocastRig();
		final AutocastRig.Unit second = alone.unit(0, 0, 0, AutocastRig.type(600, 0.4f, 0.67f));
		alone.heal(second);
		second.setLife(alone.game, 10);
		alone.step(1);
		assertEquals(1, second.casts().size());
	}

	@Test
	void twoHealersOfOnePlayerTakeDifferentUnits() {
		final AutocastRig.Unit first = healer(350);
		final AutocastRig.Unit second = healer(350);
		ally(100, 0.6f);
		ally(200, 0.2f);
		// the first is still walking when the second looks
		this.rig.place(first, -200, 0);
		final AutocastRig.Unit third = healer(350);
		this.rig.step(40);
		assertFalse(first.casts().get(0).endsWith(second.casts().get(0).split(" ")[1]));
		assertTrue(third.casts().stream().noneMatch(cast -> cast.startsWith("101 ")));
	}

	private CUnit takenWhileAMissileFlies(final String missileOf) {
		final AutocastRig.Unit first = slower(600, "1");
		final AutocastRig.Unit second = slower(600, "1");
		this.near = this.rig.unit(1, 100, 1);
		this.far = this.rig.unit(1, 200, 1);
		final int order = first.autocastAbility.getBaseOrderId();
		first.autocastAbility.setAutoCastOn(this.rig.game, first, false,
				true);
		first.getAbilities().add(0, (CAbility) Proxy.newProxyInstance(CAutocastAbility.class.getClassLoader(),
				new Class<?>[] { CAbility.class, CAutocastAbility.class }, (proxy, method, arguments) -> {
					if (method.getName().equals("getBaseOrderId")) {
						return order;
					}
					// one without a rawcode
					return method.getReturnType() == boolean.class ? (Object) false
							: method.getReturnType() == int.class ? (Object) 0 : null;
				}));
		final CAbilityProjectile missile = new CAbilityProjectile(0, 0, 100, this.near, true, first,
				CAbilityProjectileListener.DO_NOTHING);
		missile.setSpellAlias(War3ID.fromString(missileOf));
		this.rig.game.getProjectiles().add(missile);
		return taken(second) == this.near.getHandleId() ? this.near : this.far;
	}

	@Test
	void aSpellMissileOnItsWayClaimsItsTarget() {
		final CUnit taken = takenWhileAMissileFlies("Aslo");
		assertSame(this.far, taken);
	}

	@Test
	void theMissileOfAnotherSpellClaimsNothing() {
		final CUnit taken = takenWhileAMissileFlies("AHtb");
		assertSame(this.near, taken);
	}

	@Test
	void theHealBuffOfAnotherHealerRefusesAnyHeal() {
		this.rig.ally(0, 2, CAllianceType.PASSIVE, CAllianceType.SHARED_SPELLS);
		this.rig.ally(2, 0, CAllianceType.PASSIVE, CAllianceType.SHARED_SPELLS);
		healer(350);
		final AutocastRig.Unit other = this.rig.unit(2, -100, 0, AutocastRig.type(600, 0.4f, 0.67f));
		final CAbilityAbilityBuilderGenericActive heal = this.rig.give(other, "humanUnitActives", "Ahea", 350, 1,
				FRIENDS);
		heal.setAutoCastOn(this.rig.game, other, false, true);
		final AutocastRig.Unit wounded = ally(100, 0.1f);
		this.rig.step(12);
		assertTrue(wounded.getLife() > 30);
		assertFalse(other.order(this.rig.game, OrderIds.heal, wounded));
		for (final CAbility ability : new ArrayList<>(wounded.getAbilities())) {
			if (ability instanceof CBuff) {
				wounded.remove(this.rig.game, ability);
			}
		}
		assertTrue(other.order(this.rig.game, OrderIds.heal, wounded));
	}

	@Test
	void aUnitThatMissesLessThanOneLifeIsNotHealedOnOrderEither() {
		final AutocastRig.Unit healer = healer(350);
		final AutocastRig.Unit scratched = ally(100, 0.995f);
		assertFalse(healer.order(this.rig.game, OrderIds.heal, scratched));
		scratched.setLife(this.rig.game, 99);
		assertTrue(healer.order(this.rig.game, OrderIds.heal, scratched));
	}

	@Test
	void anAutocastHealChoosesAnewWhileAnOrderedOneRepeats() {
		final AutocastRig.Unit healer = healer(350);
		final AutocastRig.Unit first = ally(100, 0.2f);
		final AutocastRig.Unit second = ally(200, 0.3f);
		this.rig.step(40);
		assertTrue(healer.casts().get(0).endsWith(" " + first.getHandleId()));
		assertTrue(healer.casts().get(1).endsWith(" " + second.getHandleId()));

		final AutocastRig field = new AutocastRig();
		final AutocastRig.Unit ordered = field.unit(0, 0, 0, AutocastRig.type(600, 0.4f, 0.67f));
		field.heal(ordered).setAutoCastOn(field.game, ordered, false, true);
		final AutocastRig.Unit worse = field.unit(0, 100, 0.1f);
		field.unit(0, 200, 0.05f);
		ordered.order(field.game, OrderIds.heal, worse);
		field.step(40);
		assertEquals(2, ordered.casts().size());
		assertTrue(ordered.casts().get(1).endsWith(" " + worse.getHandleId()));
	}

	@Test
	void anAllyIsTakenWithAndWithoutSharedSpells() {
		for (final boolean shared : new boolean[] { false, true }) {
			final AutocastRig field = new AutocastRig();
			field.ally(0, 2, shared ? new CAllianceType[] { CAllianceType.PASSIVE, CAllianceType.SHARED_SPELLS }
					: new CAllianceType[] { CAllianceType.PASSIVE });
			final AutocastRig.Unit caster = field.unit(0, 0, 0, AutocastRig.type(600, 0.4f, 0.67f));
			field.give(caster, "humanUnitActives", "Aslo", 700, 1, EnumSet.of(CTargetType.GROUND, CTargetType.NOTSELF), "0.1", "0.1", "1",
					"0");
			field.unit(2, 100, 1);
			field.step(1);
			assertEquals(1, caster.casts().size());
		}
	}

	@Test
	void everyCasterLooks600FarWhateverItsAcquisitionRange() {
		for (final float acquisition : new float[] { 0, 300, 1000 }) {
			for (final float x : new float[] { 631, 633 }) {
				final AutocastRig field = new AutocastRig();
				final AutocastRig.Unit caster = field.unit(0, 0, 0, AutocastRig.type(acquisition, 0.4f, 0.67f));
				field.give(caster, "humanUnitActives", "Aslo", 700, 1, ENEMIES, "0.1", "0.1", "1", "0");
				field.unit(1, x, 1);
				field.step(1);
				assertEquals(x < 632 ? 1 : 0, caster.casts().size(), "range " + acquisition + ", target at " + x);
			}
		}
	}

	@Test
	void aCasterHoldingItsPositionTakesTargetsWithin300BetweenTheCentres() {
		for (final float size : new float[] { 16, 32 }) {
			for (final float x : new float[] { 295, 300 }) {
				final AutocastRig field = new AutocastRig();
				final AutocastRig.Unit healer = field.unit(0, 0, 0, AutocastRig.type(600, 0.4f, 0.67f));
				field.heal(healer);
				final CUnitType type = AutocastRig.type(600, 0, 0);
				TestObjects.set(type, "collisionSize", size);
				field.unit(0, x, 0, type).setLife(field.game, 50);
				assertEquals(x < 300, CUnitAcquisition.autoAcquireAutocastTargets(healer, field.game, true),
						"size " + size + " at " + x);
			}
		}
	}

	@Test
	void aCasterMadeAfterTheFirstLookClaimsItsTargetToo() {
		final AutocastRig.Unit first = healer(350);
		final AutocastRig.Unit worst = ally(100, 0.2f);
		final AutocastRig.Unit other = ally(200, 0.6f);
		this.rig.step(1);
		final AutocastRig.Unit second = this.rig.unit(0, -20, 0, AutocastRig.type(600, 0.4f, 0.67f));
		this.rig.give(second, "humanUnitActives", "Ahea", 350, 1, FRIENDS);
		this.rig.step(1);
		final AutocastRig.Unit third = this.rig.unit(0, -40, 0, AutocastRig.type(600, 0.4f, 0.67f));
		this.rig.give(third, "humanUnitActives", "Ahea", 350, 1, FRIENDS);
		this.rig.step(1);
		assertTrue(first.casts().get(0).endsWith(" " + worst.getHandleId()));
		assertTrue(second.casts().get(0).endsWith(" " + other.getHandleId()));
		assertTrue(third.casts().isEmpty());
	}

	@Test
	void aCasterThatCannotMoveLooksNoFartherThanItCasts() {
		for (final float x : new float[] { 281, 283 }) {
			final AutocastRig field = new AutocastRig();
			final AutocastRig.Unit healer = field.unit(0, 0, 0, AutocastRig.type(600, 0.4f, 0.67f));
			field.heal(healer);
			healer.setMoveBehavior(null);
			field.unit(0, x, 0.5f);
			field.step(1);
			assertEquals(x < 282 ? 1 : 0, healer.casts().size(), "at " + x);
		}
	}

	@Test
	void innerFireTakesTheFarthestFightingAllyInCastRange() {
		final AutocastRig.Unit priest = innerFire();
		final CUnit enemy = this.rig.unit(1, 200, 1);
		fighting(0, 150, enemy);
		final CUnit farthest = fighting(0, 400, enemy);
		fighting(0, 590, enemy);
		assertEquals(farthest.getHandleId(), taken(priest));
	}

	@Test
	void innerFireLeavesIdleUnits() {
		final AutocastRig.Unit priest = innerFire();
		ally(100, 1);
		assertEquals(0, taken(priest));
	}

	@Test
	void innerFireTakesAKnightWith100LifeLeft() {
		final AutocastRig.Unit priest = innerFire();
		final CUnit knight = fighting(0, 150, this.rig.unit(1, 200, 1));
		knight.setMaximumLife(835);
		knight.setLife(this.rig.game, 100);
		assertEquals(knight.getHandleId(), taken(priest));
	}

	@Test
	void bloodlustLeavesTheBadlyWounded() {
		for (final float life : new float[] { 30, 31 }) {
			final AutocastRig field = new AutocastRig();
			final AutocastRig.Unit caster = field.unit(0, 0, 0, AutocastRig.type(600, 0.4f, 0.67f));
			field.give(caster, "activeBuffs", "Ablo", 500, 1, FRIENDS);
			final AutocastRig.Unit fighter = field.unit(0, 150, life / 100);
			field.fight(fighter, field.unit(1, 200, 1));
			field.step(1);
			assertEquals(life > 30 ? 1 : 0, caster.casts().size(), "life " + life);
		}
	}

	@Test
	void bloodlustTakesTheFarthestAndFrostArmorTheNearest() {
		for (final String[] spell : new String[][] { { "Ablo", "400" }, { "AUfu", "150" } }) {
			final AutocastRig field = new AutocastRig();
			final AutocastRig.Unit caster = field.unit(0, 0, 0, AutocastRig.type(600, 0.4f, 0.67f));
			field.give(caster, "activeBuffs", spell[0], 500, 1, FRIENDS);
			final CUnit enemy = field.unit(1, 200, 1);
			for (final float x : new float[] { 400, 150, 300 }) {
				field.fight(field.unit(0, x, 1), enemy);
			}
			field.step(1);
			final int target = Integer.parseInt(caster.casts().get(0).split(" ")[1]);
			assertEquals(Float.parseFloat(spell[1]), field.game.getUnit(target).getX(), spell[0]);
		}
	}

	@Test
	void slowTakesTheNearestAttackerAndLeavesOneThatSleeps() {
		final AutocastRig.Unit caster = slower(600, "0");
		final AutocastRig.Unit victim = ally(300, 1);
		this.rig.unit(1, 100, 1);
		fighting(1, 500, victim);
		final AutocastRig.Unit near = fighting(1, 200, victim);
		final AutocastRig.Unit asleep = fighting(1, 150, victim);
		asleep.addStateModBuff(new StateModBuff(StateModBuffType.SLEEPING, 1));
		asleep.computeUnitState(this.rig.game, StateModBuffType.SLEEPING);
		final AutocastRig.Unit rooted = fighting(1, 120, victim);
		rooted.setMoveBehavior(null);
		assertEquals(near.getHandleId(), taken(caster));
	}

	@Test
	void slowTakesIdleEnemiesWhenItsDataSaysAlways() {
		final AutocastRig.Unit caster = slower(600, "1");
		final CUnit idle = this.rig.unit(1, 100, 1);
		assertEquals(idle.getHandleId(), taken(caster));
	}

	@Test
	void faerieFireLeavesTheDying() {
		final AutocastRig.Unit caster = caster(600);
		this.rig.give(caster, "nightElfUnitActives", "Afae", 700, 1, ENEMIES, "4", "1", "0", "0");
		this.rig.unit(1, 100, 0.1f);
		final CUnit other = this.rig.unit(1, 200, 0.11f);
		assertEquals(other.getHandleId(), taken(caster));
	}

	@Test
	void webLeavesWhatIsBoundOrAsleep() {
		final AutocastRig.Unit caster = caster(600);
		this.rig.web(caster, 600);
		int x = 100;
		for (final StateModBuffType state : new StateModBuffType[] { StateModBuffType.SNARED,
				StateModBuffType.SLEEPING }) {
			final AutocastRig.Unit held = this.rig.unit(1, x, 1);
			held.addStateModBuff(new StateModBuff(state, 1));
			held.computeUnitState(this.rig.game, state);
			x += 50;
		}
		final CUnit free = this.rig.unit(1, 300, 1);
		assertEquals(free.getHandleId(), taken(caster));
	}

	@Test
	void aBadlyWoundedUnitDoesNotGoIntoAFrenzy() {
		for (final float life : new float[] { 30, 31 }) {
			final AutocastRig field = new AutocastRig();
			final AutocastRig.Unit unit = field.unit(0, 0, 0, AutocastRig.type(600, 0, 0));
			field.give(unit, "activeBuffs", "Afzy", 0, 1, EnumSet.noneOf(CTargetType.class));
			unit.setLife(field.game, life);
			field.fight(unit, field.unit(1, 100, 1));
			field.step(1);
			CUnitAcquisition.autoAcquireAutocastTargets(unit, field.game, false);
			assertEquals(life > 30 ? 1 : 0, unit.casts().size(), "life " + life);
		}
	}
}
