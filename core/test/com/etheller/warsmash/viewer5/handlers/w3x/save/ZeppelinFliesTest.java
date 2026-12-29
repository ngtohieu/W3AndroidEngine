package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CBuffEnsnare;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;

/** A type that moves through the air is a flying unit for a script, also where it is not named as an air target. */
class ZeppelinFliesTest {
	@Test
	void aliveAndDead() throws Exception {
		final SpellStage stage = new SpellStage().unitType("u001", "movetp=fly", "targType=mechanical")
				.unitType("u002", "movetp=foot").start();
		final CUnit zeppelin = stage.place("u001", 0, 1000, 1000);
		assertTrue(CBuffEnsnare.isScriptUnitType(zeppelin, CUnitTypeJass.FLYING));
		assertFalse(CBuffEnsnare.isScriptUnitType(stage.place("u002", 0, 1300, 1000), CUnitTypeJass.FLYING));
		zeppelin.kill(stage.game.game);
		stage.play(5);
		assertTrue(CBuffEnsnare.isScriptUnitType(zeppelin, CUnitTypeJass.FLYING));
		stage.game.close();
	}
}
