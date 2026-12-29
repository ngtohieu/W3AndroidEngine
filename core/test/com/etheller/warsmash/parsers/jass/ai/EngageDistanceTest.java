package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimedLife;

/** How near an enemy must be to a member of a computer player's group for the group to take it on. */
class EngageDistanceTest {
	private static final float X = 6000;
	private static final float Y = 6900;
	private static final int BOTH_SIZES = 16 + 16;

	private AIPlayersWorld world;
	private AIController ai;

	@BeforeEach
	void setUp() throws Exception {
		this.world = AIPlayersWorld.withScripts(
				"function main takes nothing returns nothing\ncall StopGathering()\nendfunction\n", null);
		for (final CUnit unit : new ArrayList<>(this.world.game.getUnitsIncludingNew())) {
			this.world.game.removeUnit(unit);
		}
		this.world.game.update();
		this.ai = this.world.ai.get(0).getController();
	}

	private CUnit member(final String type) {
		final CUnit unit = this.world.game.createUnit(War3ID.fromString(type), 0, X, Y, 0);
		this.ai.attackCaptain.addMember(unit);
		return unit;
	}

	private boolean takesOn(final float away) {
		return takesOn(away, 1);
	}

	private boolean takesOn(final float away, final int player) {
		return takesOn(away, player, "aFoo");
	}

	private boolean takesOn(final float away, final int player, final String type) {
		final CUnit enemy = this.world.game.createUnit(War3ID.fromString(type), player, X + 1500, Y, 0);
		enemy.setPoint(X + away, Y, this.world.game.getWorldCollision(), this.world.game.getRegionManager());
		this.world.game.update();
		enemy.setPoint(X + away, Y, this.world.game.getWorldCollision(), this.world.game.getRegionManager());
		final boolean engaged = AIAttack.isEnemyBeside(this.ai, true);
		assertEquals(engaged, AIAttack.isEngaged(this.ai));
		this.world.game.removeUnit(enemy);
		this.world.game.update();
		return engaged;
	}

	private void limitIs(final float distance) {
		for (final CUnit unit : this.ai.attackCaptain.getMembers()) {
			assertEquals(distance, AIAttack.engageDistance(unit), 0.001f);
		}
		assertTrue(takesOn(distance + BOTH_SIZES), "the limit itself");
		assertFalse(takesOn(distance + BOTH_SIZES + 0.5f), "beyond it");
	}

	@Test
	void aFighterGoesByItsRange() {
		member("aFoo");
		limitIs((0.6f * 90) + 70);
	}

	@Test
	void aShooterGoesByItsLongerRange() {
		member("aSho");
		limitIs((0.6f * 500) + 70);
	}

	/** On the way as far as the group is concerned, though its members stand still for the look. */
	private void march() {
		this.ai.attackCaptain.setGoal(null, X - 3000, Y);
		for (final CUnit unit : this.ai.attackCaptain.getMembers()) {
			unit.setPaused(true, this.world.game);
		}
	}

	/** On the left, where the fog ends farther off than this. */
	@Test
	void onTheMarchAMemberGoesByItsAcquisitionRange() {
		member("aFoo");
		assertFalse(takesOn(400));
		march();
		assertTrue(takesOn(-(500 + BOTH_SIZES)), "the limit itself");
		assertFalse(takesOn(-(500 + BOTH_SIZES + 0.5f)), "beyond it");
	}

	@Test
	void onTheMarchTheSizeOfTheGroupDoesNotMatter() {
		for (int i = 0; i < 12; i++) {
			member("aFoo");
		}
		march();
		assertTrue(takesOn(-(500 + BOTH_SIZES)));
		assertFalse(takesOn(-(500 + BOTH_SIZES + 0.5f)));
	}

	/** A group that called it a fight would turn back once it is past. */
	@Test
	void onTheMarchWhatNoMemberCanHitIsNoFight() {
		member("aFoo");
		march();
		assertFalse(takesOn(400, 1, "nzep"));
	}

	/** As a burrowed Crypt Fiend: the behavior of its attack stays with it, the attack itself does not. */
	@Test
	void onTheMarchAMemberInAFormWithoutWeaponsTakesNothingOn() {
		final CUnit unit = member("aFoo");
		unit.setTypeId(this.world.game, War3ID.fromString("nzep"), false);
		unit.setAcquisitionRange(500);
		march();
		assertFalse(takesOn(-(500 + BOTH_SIZES)));
	}

	@Test
	void onTheMarchAWorkerTakesNothingOnByItself() {
		final CUnit unit = member("aFoo");
		unit.getClassifications().add(CUnitClassification.PEON);
		march();
		assertFalse(takesOn(-(500 + BOTH_SIZES)));
	}

	@Test
	void aHeroHasSixHundredAtLeast() {
		final CUnit hero = member("AHer");
		assertEquals(600, AIAttack.engageDistance(hero), 0);
	}

	@Test
	void aUnitWithLimitedLifeKeepsNearWhateverItsRange() {
		final CUnit unit = member("aSho");
		unit.add(this.world.game, new CBuffTimedLife(this.world.game.getHandleIdAllocator().createId(),
				War3ID.fromString("BTLF"), 60, false));
		limitIs(50);
	}

	@Test
	void aCreepCampIsTakenOnFromFartherOff() {
		member("aFoo");
		int creeps = 0;
		while (!this.world.game.isNeutralAggressive(creeps)) {
			creeps++;
		}
		assertTrue(takesOn(500, creeps));
		assertFalse(takesOn(620, creeps));
		assertFalse(takesOn(500, 1));
	}

	@Test
	void anUnarmedUnitHasThreeHundred() {
		assertEquals(300, AIAttack.engageDistance(this.world.game.createUnit(War3ID.fromString("xWel"), 0, X, Y, 0)), 0);
	}
}
