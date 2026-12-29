package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** The spirits of a Brewmaster are summoned units, the last listed one first. */
class SplitSummonsTest {
	@Test
	void theLastListedSpiritComesFirst() throws Exception {
		final SpellStage stage = new SpellStage()
				.ability("Ax09", "ANef", "DataA1=u002,u003,u004", "Area1=100", "Dur1=3", "HeroDur1=3", "BuffID1=Bx09")
				.unitType("u001", "abilList=Ax09").unitType("u002").unitType("u003").unitType("u004").start();
		final CUnit caster = stage.place("u001", 0, 1000, 1000);
		stage.order(caster, "Ax09", OrderIds.elementalfury);
		stage.play(40);
		final List<String> made = new ArrayList<>();
		for (final CUnit unit : stage.game.game.getUnitsIncludingNew()) {
			if (unit != caster) {
				made.add(unit.getTypeId().toString());
				assertEquals(1, stage.steps(unit, SpellStage.SUMMON).size());
			}
		}
		assertEquals(List.of("u004", "u002", "u003"), made);
		stage.game.close();
	}
}
