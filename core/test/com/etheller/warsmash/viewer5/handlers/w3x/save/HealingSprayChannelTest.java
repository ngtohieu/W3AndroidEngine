package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Healing Spray keeps its caster busy until its last wave. */
class HealingSprayChannelTest {
	@Test
	void theCasterIsBusyUntilTheLastWave() throws Exception {
		final SpellStage stage = new SpellStage()
				.ability("ANhs", "ANhs", "Rng1=800", "Cool1=1", "Cost1=5", "DataA1=30", "DataB1=1", "DataC1=0",
						"DataD1=9999", "DataF1=5", "Area1=250", "Missilespeed=1000", "targs1=air,ground,friend,self")
				.unitType("u001", "abilList=ANhs").start();
		final CUnit caster = stage.place("u001", 0, 1000, 1000);
		final CUnit hurt = stage.place("x001", 0, 1000, 1500);
		hurt.setLife(stage.game.game, 100);
		stage.order(caster, "ANhs", OrderIds.healingspray, 1000, 1500);
		int last = 0;
		float life = hurt.getLife();
		int waves = 0;
		for (int i = 0; i < 140; i++) {
			stage.play(1);
			if (hurt.getLife() > (life + 20)) {
				last = stage.now() - 1;
				waves++;
			}
			life = hurt.getLife();
		}
		assertEquals(5, waves);
		assertEquals(last, stage.steps(caster, SpellStage.ENDCAST).get(0), 1);
		assertEquals(last, stage.steps(caster, SpellStage.FINISH).get(0), 1);
		stage.game.close();
	}
}
