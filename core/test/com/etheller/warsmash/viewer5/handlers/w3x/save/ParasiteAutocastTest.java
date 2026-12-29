package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** Parasite cast by itself goes on enemies only, whoever stands farther. */
class ParasiteAutocastTest {
	private static boolean casts(final int ownerOfTheOther) throws Exception {
		final SpellStage stage = new SpellStage("ANpa").unitType("u001", "acquire=600", "weapsOn=0", "abilList=ANpa", "auto=ANpa").start();
		final CUnit caster = stage.place("u001", 0, 1000, 1000);
		stage.place(BehaviorSpells.PLAIN, ownerOfTheOther, 1000, 1300);
		stage.play(100);
		final boolean cast = !stage.steps(caster, SpellStage.EFFECT).isEmpty();
		stage.game.close();
		return cast;
	}

	@Test
	void onEnemiesOnly() throws Exception {
		assertTrue(casts(1));
		assertFalse(casts(0));
	}
}
