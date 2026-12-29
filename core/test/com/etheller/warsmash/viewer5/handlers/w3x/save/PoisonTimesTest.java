package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Damage over time is taken when the buff comes and then once a second. */
class PoisonTimesTest {
	private static List<Integer> losses(final SpellStage stage, final CUnit unit, final int from) {
		final List<Integer> losses = new ArrayList<>();
		float life = unit.getLife();
		for (int i = 0; i < 140; i++) {
			stage.play(1);
			if (unit.getLife() < life) {
				losses.add((stage.now() - 1) - from);
			}
			life = unit.getLife();
		}
		return losses;
	}

	@Test
	void unholyFrenzyBeginsWithItsEffect() throws Exception {
		final SpellStage stage = new SpellStage("Auhf").with("Auhf", "DataA1=0.5", "DataB1=4", "Dur1=5", "HeroDur1=5")
				.start();
		final CUnit caster = stage.place(BehaviorSpells.caster("Auhf"), 0, 1000, 1000);
		final CUnit target = stage.place("x001", 0, 1000, 1200);
		stage.order(caster, "Auhf", OrderIds.unholyfrenzy, target);
		final List<Integer> losses = losses(stage, target, 0);
		final int effect = stage.steps(caster, SpellStage.EFFECT).get(0);
		losses.replaceAll(step -> step - effect);
		assertEquals(Arrays.asList(1, 21, 41, 61, 81), losses);
		stage.game.close();
	}

	/** Blows 1.2 s apart renew the poison and leave its beat alone. */
	@Test
	void slowPoisonBeginsWithTheBlow() throws Exception {
		final SpellStage stage = new SpellStage("Aspo").with("Aspo", "DataA1=4", "DataB1=0", "DataC1=0", "DataD1=0", "Dur1=5")
				.unitType("u001", "abilList=Aspo", "cool1=1.2", "dmgplus1=100", "acquire=600").start();
		stage.place("u001", 0, 1000, 1000);
		final CUnit target = stage.place("x001", 1, 1000, 1080);
		final List<Integer> losses = losses(stage, target, 0);
		assertEquals(1, losses.get(1) - losses.get(0), losses.toString());
		int beats = 0;
		for (final int step : losses) {
			beats += ((step - losses.get(1)) % 20) == 0 ? 1 : 0;
		}
		assertEquals(((losses.get(losses.size() - 1) - losses.get(1)) / 20) + 1, beats, losses.toString());
		stage.game.close();
	}
}
