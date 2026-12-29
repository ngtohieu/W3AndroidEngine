package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;

/** Who of a computer player's group joins the fight that one of its members is in. */
class GroupFightJoinTest {
	private static final float X = 3000;
	private static final float Y = 6900;

	private AIPlayersWorld world;
	private AIController ai;
	private CUnit enemy;

	@BeforeEach
	void setUp() throws Exception {
		this.world = AIPlayersWorld.withScripts(
				"function main takes nothing returns nothing\ncall StopGathering()\nendfunction\n", null);
		for (final CUnit unit : new ArrayList<>(this.world.game.getUnitsIncludingNew())) {
			this.world.game.removeUnit(unit);
		}
		this.world.game.update();
		this.ai = this.world.ai.get(0).getController();
		final CUnit fighter = member(X);
		this.enemy = this.world.game.createUnit(War3ID.fromString("aFoo"), 1, X + 60, Y, 0);
		this.world.game.update();
		fighter.order(this.world.game, OrderIds.attack, this.enemy);
		for (int i = 0; i < 3; i++) {
			this.world.game.update();
		}
	}

	private CUnit member(final float x) {
		final CUnit unit = this.world.game.createUnit(War3ID.fromString("aFoo"), 0, x, Y, 0);
		this.ai.attackCaptain.addMember(unit);
		return unit;
	}

	private CUnit marching(final float away) {
		final CUnit unit = member(X + away);
		this.world.game.update();
		unit.order(this.world.game, OrderIds.attack, new AbilityPointTarget(X + away + 2000, Y));
		this.world.game.update();
		assertTrue(away > unit.getAcquisitionRange(), "farther off than it would find the enemy");
		return unit;
	}

	@Test
	void aMemberWithTheGroupJoinsFromBeyondItsSight() {
		final CUnit marcher = marching(700);
		AIAttack.focusFire(this.ai);
		assertSame(this.enemy, marcher.getCurrentOrder().getTarget(this.world.game));
	}

	@Test
	void aMemberFarBehindKeepsMarching() {
		final CUnit marcher = marching(1100);
		AIAttack.focusFire(this.ai);
		assertNotSame(this.enemy, marcher.getCurrentOrder().getTarget(this.world.game));
	}

	private void run(final int steps) {
		for (int i = 0; i < steps; i++) {
			this.world.game.update();
		}
	}

	private static final float GOAL_X = 7500;

	private void sendAway() {
		this.ai.attackCaptain.setHome(X - 700, Y);
		final CUnit goal = this.world.game.createUnit(War3ID.fromString("aFoo"), 1, GOAL_X, Y, 0);
		this.world.game.update();
		this.ai.attackMoveKill(goal);
	}

	@Test
	void aFightFromBeforeItWasSentDoesNotCallTheGroupBack() {
		assertTrue(AIAttack.isEngaged(this.ai));
		sendAway();
		this.enemy.setLife(this.world.game, 0);
		run(4 * 20);
		assertFalse(this.ai.attackCaptain.isRetreating());
		assertTrue(this.ai.attackCaptain.hasGoal());
		assertTrue(this.ai.attackCaptain.getCenterX() > (X + 300), "on its way");
	}

	@Test
	void aFightOnItsWayStillSendsTheGroupHome() {
		sendAway();
		this.enemy.setMaximumLife(20000);
		this.enemy.setLife(this.world.game, 20000);
		run(3 * 20);
		assertTrue(AIAttack.isEngaged(this.ai));
		this.enemy.setLife(this.world.game, 0);
		run(3 * 20);
		assertTrue(this.ai.attackCaptain.isRetreating());
	}

	@Test
	void anEnemyNobodyCanHurtDoesNotCallAPassingGroupBack() {
		this.enemy.setLife(this.world.game, 0);
		final CUnit shielded = this.world.game.createUnit(War3ID.fromString("aFoo"), 1, X + 600, Y + 120, 0);
		shielded.setInvulnerable(this.world.game, true);
		shielded.setPaused(true, this.world.game);
		this.ai.attackCaptain.addMember(this.world.game.createUnit(War3ID.fromString("AHer"), 0, X, Y - 150, 0));
		sendAway();
		run(8 * 20);
		assertFalse(this.ai.attackCaptain.isRetreating());
		assertTrue(this.ai.attackCaptain.getCenterX() > (X + 1000), "went by");
	}
}
