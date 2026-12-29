package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;

/** The buff of an area ends with the area also on a unit that a script has paused in it. */
class PausedInAreaTest {
	private static final War3ID BUFF = War3ID.fromString("Bx09");

	private static void ends(final int order, final String spell, final String... fields) throws Exception {
		final SpellStage stage = new SpellStage(spell).ability("Ax09", spell, fields)
				.unitType("u001", "abilList=Ax09").unitType("u002", "race=human").start();
		final CUnit caster = stage.place("u001", 0, 1000, 1000);
		final CUnit victim = stage.place("u002", 1, 1400, 1000);
		stage.orders.add(() -> caster.order(stage.game.game, order, new AbilityPointTarget(1400, 1000)));
		for (int i = 0; (i < 100) && !has(victim); i++) {
			stage.play(1);
		}
		assertTrue(has(victim));
		victim.pauseByScript(true, stage.game.game);
		stage.play(20);
		assertTrue(has(victim));
		stage.play(140);
		assertFalse(has(victim));
		assertTrue(victim.isPaused());
		stage.game.close();
	}

	private static boolean has(final CUnit unit) {
		for (final CAbility ability : unit.getAbilities()) {
			if (BUFF.equals(ability.getAlias())) {
				return true;
			}
		}
		return false;
	}

	@Test
	void flameStrike() throws Exception {
		ends(OrderIds.flamestrike, "AHfs", "Area1=200", "Rng1=800", "Dur1=5", "HeroDur1=3", "Cast1=0.5", "DataA1=5",
				"DataB1=0.33", "DataC1=2", "DataD1=1", "DataE1=1", "DataF1=9000", "BuffID1=Bx09", "EfctID1=Xx01",
				"targs1=ground,structure,debris,enemy,neutral");
	}

	@Test
	void earthquake() throws Exception {
		ends(OrderIds.earthquake, "AOeq", "Area1=250", "Rng1=1000", "Dur1=5", "HeroDur1=5", "DataA1=0.5", "DataB1=50",
				"DataC1=0.75", "DataD1=250", "BuffID1=Bx09", "EfctID1=Xx01", "targs1=ground,structure,enemy,neutral");
	}

	@Test
	void clusterRockets() throws Exception {
		ends(OrderIds.clusterrockets, "ANcs", "Area1=200", "Rng1=800", "Dur1=4", "HeroDur1=4", "DataA1=5", "DataB1=0.5",
				"DataC1=10", "DataD1=9000", "DataE1=1", "DataF1=2", "BuffID1=Bx09",
				"targs1=ground,structure,enemy,neutral");
	}
}
