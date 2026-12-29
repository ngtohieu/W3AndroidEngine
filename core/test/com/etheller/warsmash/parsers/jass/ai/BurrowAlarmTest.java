package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** What keeps a computer player's workers in its burrow, and what does not. */
class BurrowAlarmTest {
	private static final int SECOND = 20;
	private static final float X = 6000;
	private static final float Y = 6900;

	private AIPlayersWorld world;
	private CUnit burrow;

	private void start() throws Exception {
		this.world = AIPlayersWorld.withScripts("function main takes nothing returns nothing\nendfunction\n", null);
		for (final CUnit unit : new ArrayList<>(this.world.game.getUnitsIncludingNew())) {
			if (this.world.game.isNeutralAggressive(unit.getPlayerIndex())) {
				this.world.game.removeUnit(unit);
			}
		}
		this.burrow = this.world.game.createUnit(War3ID.fromString("xBur"), 0, X, Y, 270);
		for (int i = 0; i < 4; i++) {
			this.world.game.createUnit(AIPlayersWorld.id('a', "Wor"), 0, X - 300, Y + (i * 40), 0);
		}
		seconds(2, null);
	}

	private CUnit holdingEnemy(final float distance) {
		final CUnit enemy = this.world.game.createUnit(AIPlayersWorld.id('b', "Foo"), 1, X + distance, Y, 0);
		enemy.order(this.world.game, OrderIds.holdposition, null);
		return enemy;
	}

	/** The enemy outlives the shots of the burrow. */
	private void seconds(final int seconds, final CUnit enemy) {
		for (int i = 0; i < (seconds * SECOND); i++) {
			this.world.game.update();
			if (enemy != null) {
				enemy.setLife(this.world.game, enemy.getMaximumLife());
			}
		}
	}

	private int inside() {
		return this.burrow.getCargoData().getCargoCount();
	}

	@Test
	void theBurrowsOwnShotsAtAnEnemyThatHoldsItsPositionDoNotKeepTheWorkersInside() throws Exception {
		start();
		final CUnit enemy = holdingEnemy(400);
		seconds(6, enemy);
		assertEquals(4, inside());
		seconds(8, enemy);
		assertEquals(0, inside());
	}

	@Test
	void anEnemyThatHitsTheBurrowKeepsThemInside() throws Exception {
		start();
		final CUnit enemy = holdingEnemy(100);
		seconds(10, enemy);
		assertTrue(this.burrow.getLife() < this.burrow.getMaximumLife());
		seconds(30, enemy);
		assertEquals(4, inside());
	}

	@Test
	void anEnemyStoppedInTheMiddleOfItsAttackDoesNot() throws Exception {
		start();
		final CUnit enemy = holdingEnemy(100);
		seconds(6, enemy);
		assertEquals(4, inside());
		enemy.setPaused(true, this.world.game);
		assertTrue(enemy.getCurrentBehavior() instanceof CBehaviorAttack);
		seconds(15, enemy);
		assertEquals(0, inside());
	}
}
