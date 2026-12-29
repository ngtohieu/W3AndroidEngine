package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;

/**
 * From how far a cast begins on a unit that walks, in a whole small game. A caster with a speed of 270 walks after it and
 * goes by the place it read of it last, so each distance measured on 1.29 comes out for some start of the chase.
 */
class FollowedCastRangeTest {
	private static final float X = 3000;
	private static final float Y = 3000;
	/** How near the distances measured are met. */
	private static final float CLOSE = 15;

	/**
	 * A heal of the ability files and a bolt of the engine; how far apart the middles of these units and of those measured
	 * may be for it.
	 */
	private enum Spell {
		HEAL("xHea", OrderIds.heal, 0, 282, 290), BOLT("xBlt", OrderIds.thunderbolt, 1, 632, 663);

		private final War3ID id;
		private final int order;
		private final int target;
		private final float reach;
		private final float standing;

		Spell(final String id, final int order, final int target, final float reach, final float standing) {
			this.id = War3ID.fromString(id);
			this.order = order;
			this.target = target;
			this.reach = reach;
			this.standing = standing;
		}
	}

	private final StepBenchWorld world;

	FollowedCastRangeTest() throws IOException {
		this.world = new StepBenchWorld("xShd", String.join("\n", "[xHea]", "code=Ahea", "levels=1", "Rng1=250",
				"Cost1=1", "Cool1=0", "DataA1=25", "targs1=ground,friend", //
				"[xBlt]", "code=AHtb", "levels=1", "Rng1=600", "Dur1=1", "HeroDur1=1", "Cost1=1", "Cool1=0", "DataA1=1",
				"Missilespeed=1000", "MissileHoming=1", "targs1=ground,enemy", "BuffID1=BPSE", ""));
		this.world.game.getPlayer(1).setAlliance(0, CAllianceType.SHARED_VISION, true);
	}

	/**
	 * @param ahead how far off the target is when the order is given
	 * @param aside how far to the side it is then
	 * @return the distance at which the cast begins
	 */
	private float begins(final Spell spell, final float ahead, final float aside, final float speed, final float toX,
			final float toY) {
		final CSimulation game = this.world.game;
		final CUnit caster = this.world.unit(StepBenchWorld.SOLDIER, 0, X, Y);
		final CUnit target = this.world.unit(StepBenchWorld.RUNNER, spell.target, X + ahead, Y + aside);
		target.setLife(game, 100);
		caster.setMaximumMana(100);
		caster.setMana(100);
		final CAbility ability = game.getAbilityData().createAbility(spell.id, game.getHandleIdAllocator().createId());
		caster.add(game, ability);
		for (int i = 0; i < 3; i++) {
			this.world.step();
		}
		if (speed > 0) {
			target.setSpeed(speed);
			assertTrue(target.order(game, OrderIds.move, new AbilityPointTarget(toX, toY)));
			for (int i = 0; i < 10; i++) {
				this.world.step();
			}
		}
		assertTrue(caster.order(game, spell.order, target));
		for (int i = 0; caster.getCurrentBehavior() instanceof CBehaviorMove; i++) {
			assertTrue(i < 1000, "it never casts");
			this.world.step();
		}
		final float distance = (float) StrictMath.hypot(target.getX() - caster.getX(), target.getY() - caster.getY());
		game.removeUnit(caster);
		game.removeUnit(target);
		this.world.step();
		return distance;
	}

	/** Every start of a chase gives a distance near or between the two; the one measured is among them. */
	private void comesOut(final Spell spell, final float measured, final float least, final float most,
			final float ahead, final float aside, final float speed, final float toX, final float toY) {
		float nearest = Float.MAX_VALUE;
		for (int more = 0; more < 220; more += 13) {
			final float begun = begins(spell, spell.reach + ahead + more, aside, speed, toX, toY) - spell.reach;
			assertTrue((begun > (least - CLOSE)) && (begun < (most + CLOSE)),
					() -> spell + " at " + speed + " begins " + begun + " past its reach");
			nearest = Math.min(nearest, Math.abs(begun - (measured - spell.standing)));
		}
		assertTrue(nearest <= CLOSE, spell + " misses " + measured + " by " + nearest);
	}

	/** It is read again at least every 0.5 s, and gains no more than the way of its target in that time. */
	private void walksAway(final Spell spell, final float speed, final float... measured) {
		for (final float distance : measured) {
			comesOut(spell, distance, (speed * 0.5f * speed) / 270, speed * 0.5f, 20, 0, speed, 12000, Y);
		}
	}

	@Test
	void aStandingTargetIsReachedFromTheRange() {
		for (final Spell spell : Spell.values()) {
			assertEquals(spell.reach, begins(spell, spell.reach + 300, 0, 0, 0, 0), CLOSE);
			assertEquals(spell.reach - 5, begins(spell, spell.reach - 5, 0, 0, 0, 0), 1);
		}
	}

	@Test
	void aTargetThatWalksAwayIsReachedFromFartherOff() {
		walksAway(Spell.HEAL, 150, 359);
		walksAway(Spell.HEAL, 220, 387, 399);
		walksAway(Spell.HEAL, 250, 408);
		walksAway(Spell.BOLT, 220, 764);
	}

	@Test
	void aCastOrderedWithinReachBeginsAtOnce() {
		assertEquals(661 - Spell.BOLT.standing, begins(Spell.BOLT, Spell.BOLT.reach - 45, 0, 220, 12000, Y)
				- Spell.BOLT.reach, CLOSE);
	}

	@Test
	void aTargetThatComesNearerIsReachedLater() {
		comesOut(Spell.BOLT, 556, -245, 0, 150, 0, 220, 0, Y);
	}

	@Test
	void aTargetThatComesNearerFromTheSide() {
		comesOut(Spell.HEAL, 297, -75, 0, 20, 400, 150, X + 400, 0);
	}
}
