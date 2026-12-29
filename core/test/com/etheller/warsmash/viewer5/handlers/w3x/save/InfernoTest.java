package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;


import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** The infernal comes when the delay of the data is over, not at the effect of Inferno, and strikes the ground itself. */
class InfernoTest {
	private static CUnit infernal(final SpellStage stage) {
		CUnit found = null;
		for (final CUnit unit : stage.game.game.getUnits()) {
			if (unit.getTypeId().equals(War3ID.fromString("uinf"))) {
				found = unit;
			}
		}
		return found;
	}

	@Test
	void theInfernalComesAfterTheDelayAndStrikes() throws Exception {
		final SpellStage stage = new SpellStage("AUin")
				.with("AUin", "DataA1=50", "DataB1=20", "DataC1=1", "UnitID1=uinf", "targs1=ground,enemy")
				.unitType("uinf", "weapsOn=0").start();
		final CUnit caster = stage.place(BehaviorSpells.caster("AUin"), 0, 1000, 1000);
		final CUnit foe = stage.place("x001", 1, 1000, 1400);
		foe.setPaused(true, stage.game.game);
		stage.order(caster, "AUin", OrderIds.dreadlordinferno, 1000, 1400);
		while (stage.steps(caster, SpellStage.EFFECT).isEmpty()) {
			stage.play(1);
		}
		final int effect = stage.steps(caster, SpellStage.EFFECT).get(0);
		final List<CUnit> sources = new ArrayList<>();
		foe.addDamageTakenListener((game, attacker, target, flags, type, damage, bonus, trueDamage) -> sources.add(attacker));
		final float life = foe.getLife();
		stage.play(10);
		assertNull(infernal(stage));
		assertEquals(life, foe.getLife(), 0);
		while (foe.getLife() == life) {
			stage.play(1);
		}
		assertEquals(20, stage.now() - 1 - effect, 1);
		// one made in this step is listed from the next
		stage.play(1);
		final CUnit infernal = infernal(stage);
		assertNotNull(infernal);
		assertEquals(Collections.singletonList(infernal), sources);
		stage.play(40);
		assertSame(infernal, infernal(stage));
		stage.game.close();
	}
}
