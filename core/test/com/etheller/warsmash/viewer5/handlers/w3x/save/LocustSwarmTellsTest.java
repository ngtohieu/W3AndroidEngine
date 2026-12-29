package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** What a script hears of a Locust Swarm. */
class LocustSwarmTellsTest {
	private static final float BACKSWING = 1.5f;

	@Test
	void theCastIsToldOverWhileTheSwarmFliesOn() throws Exception {
		final SpellStage stage = new SpellStage()
				.ability("Ax09", "AUls", "DataA1=3", "DataB1=0.2", "DataC1=5", "DataD1=0.75", "DataE1=20", "Dur1=9",
						"HeroDur1=9", "Area1=800", "UnitID1=u003", "targs1=ground,enemy,neutral")
				.unitType("u001", "abilList=Ax09", "castpt=0.5", "castbsw=" + BACKSWING).unitType("u002")
				.unitType("u003", "movetp=fly", "collision=0", "weapsOn=1").start();
		final CUnit caster = stage.place("u001", 0, 1000, 1000);
		final CUnit victim = stage.place("u002", 1, 1300, 1000);
		stage.order(caster, "Ax09", OrderIds.locustswarm);
		stage.play(160);
		final int cast = stage.steps(caster, SpellStage.CAST).get(0);
		assertEquals(1, stage.steps(caster, SpellStage.FINISH).size());
		assertEquals(cast + 40, stage.steps(caster, SpellStage.FINISH).get(0), 1);
		assertEquals(stage.steps(caster, SpellStage.FINISH), stage.steps(caster, SpellStage.ENDCAST));
		assertEquals(OrderIds.locustswarm, caster.getCurrentOrderId());
		final Set<Integer> flights = new TreeSet<>();
		final Set<Integer> attacks = new TreeSet<>();
		int locusts = 0;
		for (final CUnit unit : stage.game.game.getUnitsIncludingNew()) {
			if ((unit != caster) && (unit != victim)) {
				locusts++;
				flights.addAll(stage.orders(unit, SpellStage.POINT_ORDER));
				attacks.addAll(stage.orders(unit, SpellStage.TARGET_ORDER));
				assertTrue(List.of(OrderIds._locustwander, OrderIds.attackonce).contains(unit.getCurrentOrderId()));
			}
		}
		assertEquals(3, locusts);
		assertEquals(Set.of(OrderIds._locustwander), flights);
		assertEquals(Set.of(OrderIds.attackonce), attacks);
		assertTrue(victim.getLife() < victim.getMaximumLife());
		stage.play(80);
		assertEquals(1, stage.steps(caster, SpellStage.ENDCAST).size());
		stage.game.close();
	}
}
