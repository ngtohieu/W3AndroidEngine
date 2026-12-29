package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABTimedTransformationBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/** Dead Militia lies there as the Peasant it was, whether it still had the buff of its form or not. */
class MilitiaCorpseTest {
	private static void dies(final boolean withoutBuff) throws Exception {
		final SpellStage stage = new SpellStage("Amil", "Amic").with("Amil", "Dur1=60", "HeroDur1=60").start();
		final CUnit peasant = stage.place(BehaviorSpells.caster("Amil"), 0, 1000, 1000);
		final CUnit hall = stage.place(BehaviorSpells.caster("Amic"), 0, 1000, 1150);
		final War3ID type = peasant.getTypeId();
		final CPlayer player = stage.game.game.getPlayer(0);
		final int living = player.getTechtreeUnlocked(type);
		stage.orders.add(() -> BehaviorSpells.order(stage.game, peasant, "Amil", hall, false));
		for (int i = 0; (i < 100) && peasant.getTypeId().equals(type); i++) {
			stage.play(1);
		}
		final War3ID militia = peasant.getTypeId();
		assertTrue(!militia.equals(type));
		if (withoutBuff) {
			for (final CAbility ability : new ArrayList<>(peasant.getAbilities())) {
				if (ability instanceof ABTimedTransformationBuff) {
					peasant.remove(stage.game.game, ability);
				}
			}
			assertEquals(militia, peasant.getTypeId());
		}
		stage.play(5);
		peasant.kill(stage.game.game);
		stage.play(5);
		assertTrue(peasant.isDead());
		assertEquals(type, peasant.getTypeId());
		assertEquals(0, player.getTechtreeUnlocked(militia));
		assertEquals(living - 1, player.getTechtreeUnlocked(type));
		peasant.resurrect(stage.game.game);
		stage.play(5);
		assertEquals(type, peasant.getTypeId());
		assertEquals(living, player.getTechtreeUnlocked(type));
		stage.game.close();
	}

	@Test
	void withItsBuff() throws Exception {
		dies(false);
	}

	@Test
	void withItsBuffTakenAway() throws Exception {
		dies(true);
	}
}
