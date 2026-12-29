package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A new Avatar of Vengeance lets three seconds pass before it calls its first spirits. */
class AvatarFirstLookTest {
	@Test
	void itWaitsThreeSeconds() throws Exception {
		final SpellStage stage = new SpellStage("Avng")
				.ability("Ax09", "Avng", "DataA1=1", "DataB1=0", "DataC1=u003", "DataD1=u003", "DataE1=6", "DataF1=1",
						"Dur1=50", "HeroDur1=50", "Rng1=500", "Area1=500", "BuffID1=Bx09",
						"targs1=ground,dead,organic,enemy,friend,neutral")
				.unitType("u001", "abilList=Ax09", "auto=Ax09", "acquire=600").unitType("u002").unitType("u003").start();
		for (int i = 0; i < 2; i++) {
			stage.place("u002", 1, 1100 + (i * 60), 1000).kill(stage.game.game);
		}
		stage.play(100);
		final CUnit avatar = stage.place("u001", 0, 1000, 1000);
		final int made = stage.now();
		stage.play(100);
		// Before it the unit is told of its autocast being on.
		final int first = stage.steps(avatar, SpellStage.ORDER)
				.get(stage.orders(avatar, SpellStage.ORDER).indexOf(OrderIds.vengeance));
		assertEquals(made + 60, first, 2);
		stage.game.close();
	}
}
