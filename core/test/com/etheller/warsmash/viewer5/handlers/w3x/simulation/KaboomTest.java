package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.sappers.CAbilityKaboom;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;

/** Whom a sapper hurts how much, when it goes off, and what it goes for by itself. */
class KaboomTest extends SpellCastWorld {
	private static final float X = 2000;
	private static final float Y = 2500;
	private static final float SIZE = 31;

	@BeforeEach
	void makeSapper() throws Exception {
		setUp();
		learn("Asds", false);
		TestObjects.set(this.game.getGameplayConstants(), "maxCollisionRadius", 64f);
		put("fullDamageRadius", 100f);
		put("fullDamageAmount", 250f);
		put("partialDamageRadius", 250f);
		put("partialDamageAmount", 100f);
		put("buildingDamageFactor", 3f);
		put("explodesOnDeath", true);
		put("castRange", 0f);
		put("duration", 0.1f);
		this.friend.setPoint(X, Y + 1500, this.game.getWorldCollision(), this.game.getRegionManager());
	}

	private void put(final String field, final Object value) {
		TestObjects.set(this.ability, field, value);
	}

	private CUnit at(final float dx, final float size) {
		final CUnit unit = soldier(ENEMY, X + dx, Y);
		TestObjects.set(unit.getUnitType(), "collisionSize", size);
		return unit;
	}

	private float lost(final CUnit unit) {
		return 90000 - unit.getLife();
	}

	@Test
	void twoCirclesWithNothingBetweenThem() {
		final CUnit fullAtLimit = at(100 + SIZE, SIZE);
		final CUnit past = at(101 + SIZE, SIZE);
		final CUnit partialAtLimit = at(250 + SIZE, SIZE);
		final CUnit outside = at(251 + SIZE, SIZE);
		this.caster.kill(this.game);
		final float partial = lost(partialAtLimit);
		assertTrue(partial > 0);
		assertEquals(partial, lost(past), 0.1);
		assertEquals(partial * 2.5f, lost(fullAtLimit), 0.1);
		assertEquals(0, lost(outside));
	}

	@Test
	void theBiggerTheTargetTheFartherItIsReached() {
		final CUnit small = at(-240, 8);
		final CUnit smallPast = at(-259, 8);
		final CUnit big = at(-297, 48);
		this.caster.kill(this.game);
		assertTrue(lost(small) > 0);
		assertEquals(0, lost(smallPast));
		assertEquals(lost(small), lost(big), 0.1);
	}

	@Test
	void whatStandsBesideTheSapperTakesAllOfItAndABuildingThreeTimes() {
		final CUnit beside = soldier(ENEMY, X - 256, Y);
		final int width = 14;
		final int[] walls = new int[width * width];
		Arrays.fill(walls, 0xFFFF0000);
		final ArgbImage pathing = new ArgbImage(width, width, walls);
		TestObjects.set(beside.getUnitType(), "collisionSize", 0f);
		TestObjects.set(beside.getUnitType(), "buildingPathingPixelMap", pathing);
		TestObjects.set(beside, "structure", true);
		final CUnit common = at(100, SIZE);
		assertTrue(beside.isBuilding());
		this.caster.kill(this.game);
		assertEquals(lost(common) * 3, lost(beside), 0.1);
	}

	@Test
	void itGoesOffTheDurationAfterItReachedItsTarget() throws Exception {
		put("explodesOnDeath", false);
		final CUnit target = at(60, SIZE);
		order(target);
		int began = -1;
		int died = -1;
		for (int i = 0; (i < 100) && (died < 0); i++) {
			steps(1);
			if ((began < 0) && this.caster.getCurrentBehavior().isChanneling()) {
				began = this.game.getGameTurnTick();
			}
			if (this.caster.isDead()) {
				// the step it died in has just counted on
				died = this.game.getGameTurnTick() - 1;
			}
		}
		assertTrue(began >= 0);
		assertEquals(2, died - began);
		assertTrue(lost(target) > 0);
	}

	@Test
	void killedItGoesOffOnlyIfTheDataSaysSo() {
		put("explodesOnDeath", false);
		final CUnit near = at(60, SIZE);
		this.caster.kill(this.game);
		assertEquals(0, lost(near));
	}

	@Test
	void sentOntoAPointItExplodesThereThoughItHasNoReachAtAll() throws Exception {
		put("explodesOnDeath", false);
		final CUnit near = at(200, SIZE);
		order(new AbilityPointTarget(X + 100, Y - 40));
		for (int i = 0; (i < 100) && !this.caster.isDead(); i++) {
			steps(1);
			for (final CPathfindingProcessor processor : this.game.getPathfindingProcessors()) {
				if (processor != null) {
					processor.update(this.game);
				}
			}
		}
		assertTrue(this.caster.isDead());
		assertTrue(lost(near) > 0);
	}

	/** What the sapper would go for by itself, with an enemy at that distance. */
	private boolean goesFor(final int owner, final float distance) throws Exception {
		makeSapper();
		this.enemy.setPoint(X, Y - 1500, this.game.getWorldCollision(), this.game.getRegionManager());
		((CUnit) TestObjects.get(this.world, "chooser")).setPoint(X, Y - 1500, this.game.getWorldCollision(), this.game.getRegionManager());
		put("castRange", 200f);
		TestObjects.set(this.caster, "playerIndex", owner);
		TestObjects.set(this.caster.getUnitType(), "defaultAcquisitionRange", 500f);
		TestObjects.set(this.caster.getUnitType(), "collisionSize", 32f);
		((CAbilityKaboom) this.ability).setAutoCastOn(this.game, this.caster, true, true);
		at(distance, SIZE);
		return CUnitAcquisition.autoAcquireAutocastTargets(this.caster, this.game, false);
	}

	@Test
	void byItselfItGoesForAnEnemyFarOutOfItsCastRange() throws Exception {
		assertTrue(goesFor(OWN, 563));
		assertEquals(OrderIds.selfdestruct, this.caster.getCurrentOrderId());
		assertFalse(goesFor(OWN, 564));
	}

	@Test
	void aHostileOneGoesForAnEnemyFartherOff() throws Exception {
		final int hostile = this.game.getNeutralPassivePlayerIndex() - 3;
		assertTrue(this.game.isNeutralAggressive(hostile));
		assertTrue(goesFor(hostile, 660));
		assertFalse(goesFor(hostile, 670));
	}
}
