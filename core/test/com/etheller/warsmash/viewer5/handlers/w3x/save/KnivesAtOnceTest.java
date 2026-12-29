package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Fan of Knives has no cast point. */
class KnivesAtOnceTest {
	@Test
	void theKnivesFlyAtOnce() throws Exception {
		final SpellStage stage = new SpellStage()
				.ability("Ax01", "AEfk", "DataA1=75", "DataB1=300", "DataC1=0", "Area1=400",
						"targs1=ground,enemy,air")
				.unitType("u001", "abilList=Ax01", "castpt=0.5", "castbsw=1").unitType("u002").start();
		final CUnit caster = stage.place("u001", 0, 1000, 1000);
		final CUnit foe = stage.place("u002", 1, 1200, 1000);
		final float life = foe.getLife();
		stage.play(5);
		stage.order(caster, "Ax01", OrderIds.fanofknives);
		stage.play(60);
		assertTrue(foe.getLife() < life);
		assertEquals(0, stage.seconds(caster, SpellStage.CHANNEL, SpellStage.EFFECT), 0.051);
		assertEquals(1, stage.seconds(caster, SpellStage.EFFECT, SpellStage.ENDCAST), 0.051);
		stage.game.close();
	}
}
