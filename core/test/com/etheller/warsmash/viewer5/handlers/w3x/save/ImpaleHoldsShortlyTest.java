package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A caster is free 0.4 s after its Impale, however long its own backswing is. */
class ImpaleHoldsShortlyTest {
	@Test
	void theCasterIsFreeSoon() throws Exception {
		final SpellStage stage = new SpellStage("AUim").with("AUim", "Cast1=0", "targs1=ground,enemy")
				.unitType("u001", "abilList=AUim", "castpt=0.5", "castbsw=2.5").start();
		final CUnit caster = stage.place("u001", 0, 1000, 1000);
		stage.order(caster, "AUim", OrderIds.impale, 1300, 1000);
		stage.play(80);
		assertEquals(0.5, stage.seconds(caster, SpellStage.CHANNEL, SpellStage.EFFECT), 0.051);
		assertEquals(0.4, stage.seconds(caster, SpellStage.EFFECT, SpellStage.ENDCAST), 0.051);
		assertEquals(0, caster.getCurrentOrderId());
		stage.game.close();
	}
}
