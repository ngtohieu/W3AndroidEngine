package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CRangedBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A ghost without a weapon that stands idle goes for the enemies it finds by itself. */
class IdleGhostTest {
	private static final int SECOND = 20;
	private static final int SIZES = 16 + 16;
	private static final float X = 6000;
	private static final float Y = 6900;

	private AIPlayersWorld world;

	@BeforeEach
	void setUp() throws Exception {
		this.world = AIPlayersWorld.withScripts(
				"function main takes nothing returns nothing\ncall StopGathering()\nendfunction\n", null);
		for (final CUnit unit : new ArrayList<>(this.world.game.getUnitsIncludingNew())) {
			this.world.game.removeUnit(unit);
		}
		this.world.game.update();
	}

	private CUnit unit(final String type, final int player, final float x) {
		final CUnit unit = this.world.game.createUnit(War3ID.fromString(type), player, x, Y, 0);
		assertNotNull(unit);
		return unit;
	}

	private void steps(final int steps) {
		for (int i = 0; i < steps; i++) {
			this.world.game.update();
		}
	}

	private static boolean isWalking(final CUnit unit) {
		return unit.getCurrentBehavior() instanceof CBehaviorMove;
	}

	private static AbilityTarget targetOf(final CUnit unit) {
		final CBehavior behavior = unit.getCurrentBehavior();
		return (behavior instanceof CBehaviorMove ? ((CBehaviorMove) behavior).getRangedBehavior()
				: (CRangedBehavior) behavior).getTarget();
	}

	@Test
	void itWalksUpToAnEnemyWithinItsRange() throws Exception {
		final CUnit shade = unit("xSha", 0, X);
		final CUnit enemy = unit("aFoo", 1, X + 500);
		steps(SECOND);
		assertTrue(isWalking(shade));
		steps(3 * SECOND);
		assertTrue(shade.distance(enemy) < 16, "left " + shade.distance(enemy));
		final long before = WayGateWaveTest.looked();
		steps(5 * SECOND);
		assertTrue((WayGateWaveTest.looked() - before) < 10_000, "looked at " + (WayGateWaveTest.looked() - before));
		assertNull(shade.getCurrentOrder());
	}

	@Test
	void toldByAScriptToGoForNobodyItStays() {
		final CUnit shade = unit("xSha", 0, X);
		shade.setGhostApproachOff(true);
		unit("aFoo", 1, X + 300);
		steps(2 * SECOND);
		assertFalse(isWalking(shade));
		assertEquals(X, shade.getX());
	}

	@Test
	void anEnemyBeyondItsRangeIsLeftAlone() {
		final CUnit shade = unit("xSha", 0, X);
		unit("aFoo", 1, X + 500 + SIZES + 10);
		steps(2 * SECOND);
		assertFalse(isWalking(shade));
		assertEquals(X, shade.getX());
	}

	@Test
	void withoutTheFieldOfItsAbilityItStaysPassive() {
		final CUnit shade = unit("xShp", 0, X);
		unit("aFoo", 1, X + 300);
		steps(2 * SECOND);
		assertEquals(X, shade.getX());
	}

	@Test
	void toldToHoldItsPositionItStays() {
		final CUnit shade = unit("xSha", 0, X);
		shade.order(this.world.game, OrderIds.holdposition, null);
		unit("aFoo", 1, X + 300);
		steps(2 * SECOND);
		assertEquals(X, shade.getX());
	}

	@Test
	void itDoesNotGoForAWard() {
		final CUnit shade = unit("xSha", 0, X);
		unit("xWar", 1, X + 300);
		steps(2 * SECOND);
		assertFalse(isWalking(shade));
	}

	@Test
	void anotherUnitWithoutAWeaponStays() {
		final CUnit balloon = unit("nzep", 0, X);
		unit("aFoo", 1, X + 300);
		steps(2 * SECOND);
		assertFalse(isWalking(balloon));
	}

	/** How many steps after its making a Shade beside an enemy sets out. */
	@Test
	void theFirstLookComesAtARandomMomentOfHalfASecond() {
		unit("aFoo", 1, X + 300);
		final Set<Integer> first = new HashSet<>();
		for (int i = 0; i < 40; i++) {
			final CUnit shade = unit("xSha", 0, X);
			int step = 0;
			while (!isWalking(shade)) {
				steps(1);
				step++;
				assertTrue(step <= ((SECOND / 2) + 1), "after " + step);
			}
			first.add(step);
			this.world.game.removeUnit(shade);
			steps(1);
		}
		assertTrue(first.size() > 5, "moments " + first);
	}

	@Test
	void itLooksEveryHalfSecondWithoutATargetAndEverySecondWithOne() {
		final CUnit shade = unit("xSha", 0, X);
		steps(SECOND);
		final CUnit far = unit("aFoo", 1, X + 450);
		int waited = 0;
		while (!isWalking(shade) && (waited < (2 * SECOND))) {
			steps(1);
			waited++;
		}
		assertTrue(waited <= ((SECOND / 2) + 1), "found after " + waited);
		steps(1);
		final CUnit near = unit("aFoo", 1, X + 270);
		waited = 1;
		while ((targetOf(shade) == far) && (waited < (2 * SECOND))) {
			steps(1);
			waited++;
		}
		assertSame(near, targetOf(shade));
		assertEquals(SECOND, waited, 1);
	}

	@Test
	void itStandsIdleAgainWhenItsTargetIsGone() {
		final CUnit shade = unit("xSha", 0, X);
		final CUnit enemy = unit("aFoo", 1, X + 450);
		steps(SECOND);
		assertTrue(isWalking(shade));
		this.world.game.removeUnit(enemy);
		steps(3);
		assertFalse(isWalking(shade));
		assertSame(shade.getStopBehavior(), shade.getCurrentBehavior());
	}

	@Test
	void anEnemyItHasNoWayToCostsNoSearchWithoutEnd() throws Exception {
		this.world.hedge(Y - 200);
		steps(1);
		final CUnit shade = unit("xSha", 0, X);
		this.world.game.createUnit(War3ID.fromString("aFoo"), 1, X, Y - 400, 0);
		steps(5 * SECOND);
		final long before = WayGateWaveTest.looked();
		steps(10 * SECOND);
		assertTrue((WayGateWaveTest.looked() - before) < 60_000, "looked at " + (WayGateWaveTest.looked() - before));
		assertTrue(shade.getY() > (Y - 200));
	}
}
