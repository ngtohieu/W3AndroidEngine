package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** The change of a phoenix egg back into the phoenix is told as the order of that change. */
class PhoenixEggOrderTest {
	@Test
	void theEggTellsOfItsChange() throws Exception {
		final SpellStage stage = new SpellStage("Aphx")
				.ability("Ax09", "Aphx", "DataA1=u001", "DataB1=0", "UnitID1=u002", "Dur1=0.5", "HeroDur1=3")
				.unitType("u001", "abilList=Ax09").unitType("u002", "abilList=Ax09").start();
		final CUnit phoenix = stage.place("u001", 0, 1000, 1000);
		stage.play(10);
		stage.orders.add(() -> phoenix.kill(stage.game.game));
		stage.play(30);
		assertEquals(War3ID.fromString("u002"), phoenix.getTypeId());
		stage.play(80);
		assertEquals(War3ID.fromString("u001"), phoenix.getTypeId());
		assertEquals(List.of(OrderIds.phoenixmorph), stage.orders(phoenix, SpellStage.ORDER));
		stage.game.close();
	}
}
