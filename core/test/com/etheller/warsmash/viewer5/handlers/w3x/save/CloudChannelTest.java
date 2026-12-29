package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A Dragonhawk Rider channels its Cloud. */
class CloudChannelTest {
	@Test
	void theCasterChannelsAsLongAsTheCloudLasts() throws Exception {
		final SpellStage stage = new SpellStage()
				.ability("Ax09", "Aclf", "DataA1=1", "Dur1=5", "HeroDur1=5", "Rng1=800", "Area1=300", "BuffID1=Bx09",
						"targs1=ground,structure,enemy")
				.unitType("u001", "abilList=Ax09", "castpt=0.3", "castbsw=0.5").start();
		final CUnit caster = stage.place("u001", 0, 1000, 1000);
		stage.order(caster, "Ax09", OrderIds.cloudoffog, 1200, 1000);
		stage.play(90);
		assertEquals(OrderIds.cloudoffog, caster.getCurrentOrderId());
		assertTrue(stage.steps(caster, SpellStage.ENDCAST).isEmpty());
		stage.play(60);
		assertEquals(0, caster.getCurrentOrderId());
		assertEquals(stage.steps(caster, SpellStage.EFFECT).get(0) + 100, stage.steps(caster, SpellStage.ENDCAST).get(0),
				2);
		stage.game.close();
	}
}
