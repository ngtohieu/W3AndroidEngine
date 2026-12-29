package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Raise Dead takes a body once its death animation is over. */
class RaiseFallenOnlyTest {
	@Test
	void aFallingBodyIsRefused() throws Exception {
		final SpellStage stage = new SpellStage("Arai")
				.with("Arai", "DataA1=1", "DataB1=0", "DataC1=u002", "DataD1=u002", "Area1=600", "Rng1=600",
						"targs1=ground,dead,organic,enemy,friend,neutral")
				.unitType("u001", "abilList=Arai").unitType("u002", "death=2").start();
		final CUnit caster = stage.place("u001", 0, 1000, 1000);
		final CUnit body = stage.place("u002", 0, 1200, 1000);
		stage.play(5);
		body.kill(stage.game.game);
		stage.play(20);
		assertFalse(raises(stage, caster, body));
		stage.play(15);
		assertFalse(raises(stage, caster, body));
		stage.play(10);
		assertTrue(raises(stage, caster, body));
		stage.play(60);
		assertTrue(body.isRemovedFromGame());
		stage.game.close();
	}

	private static boolean raises(final SpellStage stage, final CUnit caster, final CUnit body) {
		return caster.order(stage.game.game, OrderIds.raisedead, body, false);
	}
}
