package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A unit with all its life refuses Cannibalize; one that lacks some eats. */
class CannibalizeAtFullLifeTest {
	private static void eats(final boolean hurt) throws Exception {
		final SpellStage stage = new SpellStage("Acan").with("Acan", "DataA1=5", "DataB1=800", "Rng1=64", "Dur1=33",
				"targs1=ground,dead,organic,friend,enemy,neutral,self")
				.unitType("u002", "race=human").start();
		final CUnit ghoul = stage.place(BehaviorSpells.caster("Acan"), 0, 1000, 1000);
		final CUnit dead = stage.place("u002", 1, 1100, 1000);
		dead.kill(stage.game.game);
		if (hurt) {
			ghoul.setLife(stage.game.game, ghoul.getMaximumLife() / 2);
		}
		stage.play(80);
		final boolean[] taken = new boolean[1];
		stage.orders.add(() -> {
			if (!hurt) {
				ghoul.setLife(stage.game.game, ghoul.getMaximumLife());
			}
			taken[0] = ghoul.order(stage.game.game, OrderIds.cannibalize, null);
		});
		stage.play(2);
		assertEquals(hurt, taken[0]);
		final float life = ghoul.getLife();
		stage.play(60);
		assertEquals(hurt, ghoul.getLife() > (life + 5));
		stage.game.close();
	}

	@Test
	void atFullLifeItRefuses() throws Exception {
		eats(false);
	}

	@Test
	void hurtItEats() throws Exception {
		eats(true);
	}
}
