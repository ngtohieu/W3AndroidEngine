package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * How far a spell reaches while it is cast. The caster stands at 0 with a range of 600, both units have a collision of
 * 16 and the cast point is 0.5 s: the cast begins within 632 and takes effect within 932.
 */
class SpellCastRangeTest {
	private static final int ORDERED = 101;

	private final boolean[] natives = { false, true };
	private AutocastRig rig;
	private AutocastRig.Unit caster;
	private AutocastRig.Unit target;

	private void begin(final boolean nativeSpell, final float range, final float x) {
		this.rig = new AutocastRig();
		this.caster = this.rig.unit(0, 0, 0, AutocastRig.type(600, 0.5f, 0.5f));
		this.target = this.rig.unit(1, x, 0, AutocastRig.type(600, 0, 0));
		if (nativeSpell) {
			this.rig.web(this.caster, range).setAutoCastOn(this.rig.game, this.caster, false, true);
		}
		else {
			this.rig.give(this.caster, "undeadUnitActives", "Acrs", range, 1,
					EnumSet.of(CTargetType.GROUND, CTargetType.ENEMIES))
					.setAutoCastOn(this.rig.game, this.caster, false, true);
		}
		this.rig.step(1);
		assertTrue(this.caster.order(this.rig.game, nativeSpell ? OrderIds.web : OrderIds.curse, this.target));
	}

	private long count(final String event) {
		return this.caster.log.stream().filter(line -> line.startsWith(event + "@")).count();
	}

	@Test
	void aTargetThatGetsAwayLessThanTheAllowanceIsStillHit() {
		for (final boolean nativeSpell : this.natives) {
			begin(nativeSpell, 600, 600);
			this.rig.step(3);
			this.rig.place(this.target, 930, 0);
			this.rig.step(15);
			assertEquals(1, count("CHANNEL"));
			assertEquals(1, count("EFFECT"));
			assertTrue(this.caster.getMana() < 100);
		}
	}

	@Test
	void aTargetThatGetsFartherAwayIsFollowedAndTheCastBeginsAnew() {
		for (final boolean nativeSpell : this.natives) {
			begin(nativeSpell, 600, 600);
			this.rig.step(3);
			this.rig.place(this.target, 940, 0);
			this.rig.step(9);
			assertEquals(0, count("EFFECT"));
			assertEquals(1, count("ENDCAST"));
			assertEquals(0, count("FINISH"));
			assertEquals(100, this.caster.getMana());
			assertTrue(this.caster.getCurrentBehavior() instanceof CBehaviorMove);
			this.rig.step(40);
			assertEquals(2, count("CHANNEL"));
			assertEquals(1, count("EFFECT"));
			assertTrue(this.caster.getMana() < 100);
			assertEquals(320, this.caster.getX(), 20);
		}
	}

	@Test
	void onlyWhereTheTargetIsAtTheEndOfTheCastPointCounts() {
		for (final boolean nativeSpell : this.natives) {
			begin(nativeSpell, 600, 600);
			this.rig.step(3);
			this.rig.place(this.target, 1500, 0);
			this.rig.step(3);
			this.rig.place(this.target, 900, 0);
			this.rig.step(12);
			assertEquals(1, count("CHANNEL"));
			assertEquals(1, count("EFFECT"));
		}
	}

	@Test
	void theBackswingGoesOnWhenTheTargetIsFarAwayAfterTheEffect() {
		begin(false, 600, 600);
		this.rig.step(12);
		assertEquals(1, count("EFFECT"));
		this.rig.place(this.target, 3000, 0);
		this.rig.step(3);
		assertEquals(0, count("ENDCAST"));
		this.rig.step(10);
		assertEquals(1, count("ENDCAST"));
	}

	@Test
	void aCasterThatCannotMoveEndsItsCastInstead() {
		for (final boolean nativeSpell : this.natives) {
			for (final float x : new float[] { 930, 940 }) {
				begin(nativeSpell, 600, 600);
				this.caster.setMoveBehavior(null);
				this.rig.step(3);
				this.rig.place(this.target, x, 0);
				this.rig.step(30);
				assertEquals(1, count("CHANNEL"));
				assertEquals(x < 932 ? 1 : 0, count("EFFECT"), nativeSpell + " " + x);
				assertEquals(1, count("ENDCAST"));
				assertFalse(this.caster.getCurrentBehavior() instanceof CBehaviorMove);
			}
		}
	}

	@Test
	void aTargetThatIsGoneAtTheEndOfTheCastPointTakesNoEffectAndCostsNothing() {
		for (final boolean nativeSpell : this.natives) {
			begin(nativeSpell, 600, 600);
			this.rig.step(3);
			this.target.setHidden(true);
			this.rig.step(30);
			assertEquals(1, count("CHANNEL"));
			assertEquals(0, count("EFFECT"));
			assertEquals(100, this.caster.getMana());
		}
	}

	@Test
	void aSpellOfRangeZeroBeginsWhenTheCirclesTouch() {
		for (final boolean nativeSpell : this.natives) {
			begin(nativeSpell, 0, 32);
			assertEquals(ORDERED + " " + this.target.getHandleId(), this.caster.casts().get(0));
			begin(nativeSpell, 0, 300);
			assertEquals(0, count("CHANNEL"));
			this.rig.step(20);
			assertEquals(1, count("CHANNEL"));
			// or, a little earlier, when the footprints do
			assertEquals(254, this.caster.getX(), 14);
		}
	}

	@Test
	void unitsWithoutASizeReachEachOtherFromHalfACell() {
		for (final float x : new float[] { 15, 16.5f }) {
			final AutocastRig field = new AutocastRig();
			final CUnitType point = AutocastRig.type(600, 0, 0);
			TestObjects.set(point, "collisionSize", 0f);
			final AutocastRig.Unit first = field.unit(0, 0, 0, point);
			assertEquals(x < 16, first.canCastReach(field.unit(1, x, 0, point), 0));
		}
	}
}
