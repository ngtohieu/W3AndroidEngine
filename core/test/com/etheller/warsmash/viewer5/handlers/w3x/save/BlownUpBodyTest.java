package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** A machine that can blow itself up is gone when its death animation ends; another one decays. */
class BlownUpBodyTest {
	private static void body(final String abilities, final boolean decays) throws Exception {
		final SpellStage stage = new SpellStage().ability("Asdg", "Asds", "DataA1=100", "DataB1=100")
				.ability("Asd3", "Asds", "DataA1=100", "DataB1=100")
				.unitType("u001", "deathType=2", "death=2.5", "abilList=" + abilities).start();
		final CUnit goblin = stage.place("u001", 0, 1000, 1000);
		stage.play(5);
		stage.orders.add(() -> goblin.kill(stage.game.game));
		stage.play(48);
		assertEquals(false, goblin.isRemovedFromGame());
		stage.play(8);
		assertEquals(!decays, goblin.isRemovedFromGame());
		stage.game.close();
	}

	@Test
	void theClockwerkGoblinIsGone() throws Exception {
		body("Asdg", false);
		body("Asd3", false);
	}

	@Test
	void theSteamTankDecays() throws Exception {
		body("_", true);
	}
}
