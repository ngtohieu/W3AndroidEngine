package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A Flare takes the time of its data to go up, whoever fires it, and gives its sight at once then. */
class FlareTimeTest {
	@Test
	void theSightComesWithTheEffect() throws Exception {
		final SpellStage stage = new SpellStage()
				.ability("Ax01", "Afla", "DataA1=3", "DataB1=0.8", "Area1=600", "Rng1=9000", "Dur1=15", "HeroDur1=15")
				.unitType("u001", "abilList=Ax01", "castpt=0.2", "castbsw=1", "sight=300", "nsight=300").start();
		final CUnit caster = stage.place("u001", 0, 500, 500);
		stage.play(5);
		stage.order(caster, "Ax01", OrderIds.flare, 3500, 3500);
		int seen = 0;
		for (int i = 0; i < 80; i++) {
			stage.play(1);
			if ((seen == 0) && stage.game.game.getPlayer(0).getFogOfWar().isVisible(stage.game.game,
					stage.game.game.getPathingGrid(), 3500, 3500)) {
				seen = stage.now();
			}
		}
		assertEquals(0.8, stage.seconds(caster, SpellStage.CHANNEL, SpellStage.EFFECT), 0.051);
		assertEquals(stage.steps(caster, SpellStage.EFFECT).get(0), seen, 8);
		stage.game.close();
	}
}
