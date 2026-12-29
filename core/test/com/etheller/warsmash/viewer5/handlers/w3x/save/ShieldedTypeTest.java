package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;

/** A script finds a unit under Divine Shield or the invulnerability potion magic immune, for as long as it lasts. */
class ShieldedTypeTest {
	private static void shields(final String id) throws Exception {
		final SpellStage stage = new SpellStage(id).with(id, "Dur1=3", "HeroDur1=3").start();
		final CUnit caster = stage.place(BehaviorSpells.caster(id), 0, 1000, 1000);
		assertEquals(false, caster.isUnitType(CUnitTypeJass.MAGIC_IMMUNE));
		for (int cast = 0; cast < 2; cast++) {
			stage.orders.add(() -> BehaviorSpells.order(stage.game, caster, id, caster, false));
			stage.play(20);
			assertEquals(true, caster.isInvulnerable());
			assertEquals(true, caster.isUnitType(CUnitTypeJass.MAGIC_IMMUNE));
			assertEquals(false, caster.isMagicImmune());
			stage.play(100);
			assertEquals(false, caster.isInvulnerable());
			assertEquals(false, caster.isUnitType(CUnitTypeJass.MAGIC_IMMUNE));
		}
		stage.game.close();
	}

	@Test
	void divineShield() throws Exception {
		shields("AHds");
	}

	@Test
	void theInvulnerabilityPotion() throws Exception {
		shields("AIvu");
	}
}
