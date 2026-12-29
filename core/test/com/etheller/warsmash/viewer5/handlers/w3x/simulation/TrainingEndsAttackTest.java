package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/** Measured (1.29) with an Ancient of War: what a building that attacks is told to train ends its attack. */
class TrainingEndsAttackTest extends SimulationTestWorld {
	private static final War3ID WAR = War3ID.fromString("eaow");

	private CUnit ancient;
	private CUnit enemy;

	@Override
	void addAbilities(final CSimulation simulation, final CUnit unit, final War3ID typeId) {
		if (typeId.equals(WAR)) {
			unit.add(simulation, new CAbilityQueue(simulation.getHandleIdAllocator().createHandleId(), List.of(WISP),
					List.of()));
		}
	}

	private void attacking(final float acquisition) throws IOException {
		type(WAR, true, 0, acquisition, 700);
		TestObjects.set(this.types.get(WISP), "goldCost", 100);
		TestObjects.set(this.types.get(GIANT), "maxLife", 100000);
		makeGame();
		final CPlayer owner = this.game.getPlayer(OWNER);
		owner.setGold(150);
		owner.setFoodCap(100);
		TestObjects.set(this.game.getGameplayConstants(), "foodCeiling", 100);
		this.ancient = create(WAR, OWNER, 2560, 2560);
		this.enemy = create(GIANT, OWNER + 1, 2860, 2560);
		this.enemy.setPaused(true, this.game);
		run(1);
		assertTrue(this.ancient.order(this.game, OrderIds.attack, this.enemy));
		run(2 * SECOND);
		assertTrue(this.enemy.getLife() < this.enemy.getMaximumLife());
	}

	@Test
	void anAcceptedOrderToTrainEndsTheAttack() throws IOException {
		for (final float acquisition : new float[] { 0, 700 }) {
			attacking(acquisition);
			assertTrue(this.ancient.order(this.game, WISP.getValue(), null));
			assertEquals(0, this.ancient.getCurrentOrderId());
			final float life = this.enemy.getLife();
			run(10 * SECOND);
			assertEquals(life, this.enemy.getLife());
			assertEquals(0, this.ancient.getCurrentOrderId());
		}
	}

	@Test
	void aRefusedOneChangesNothing() throws IOException {
		attacking(700);
		this.game.getPlayer(OWNER).setGold(0);
		assertFalse(this.ancient.order(this.game, WISP.getValue(), null));
		assertEquals(OrderIds.attack, this.ancient.getCurrentOrderId());
		final float life = this.enemy.getLife();
		run(5 * SECOND);
		assertTrue(this.enemy.getLife() < life);
	}
}
