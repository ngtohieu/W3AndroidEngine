package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;

/** Brilliance Aura and its kinds go on units with mana only; other auras on any. */
class ManaAuraTest {
	private static void buffs(final String aura, final String code, final boolean withoutMana) throws Exception {
		final SpellStage stage = new SpellStage(code)
				.ability(aura, code, "Area1=900", "DataA1=0.75", "DataB1=0", "BuffID1=Bx09",
						"targs1=ground,air,friend,self,vuln,invu")
				.unitType("u001", "abilList=" + aura, "manaN=100", "mana0=100").unitType("u002", "manaN=100", "mana0=100")
				.unitType("u003", "manaN=0", "mana0=0").start();
		stage.place("u001", 0, 1000, 1000);
		final CUnit caster = stage.place("u002", 0, 1200, 1000);
		final CUnit soldier = stage.place("u003", 0, 1000, 1200);
		stage.play(60);
		assertEquals(0, soldier.getMaximumMana());
		assertEquals(true, has(caster), aura);
		assertEquals(withoutMana, has(soldier), aura);
		stage.game.close();
	}

	private static boolean has(final CUnit unit) {
		for (final CAbility ability : unit.getAbilities()) {
			if (War3ID.fromString("Bx09").equals(ability.getAlias())) {
				return true;
			}
		}
		return false;
	}

	@Test
	void theManaAura() throws Exception {
		buffs("AHab", "AHab", false);
	}

	@Test
	void theItemsManaAura() throws Exception {
		buffs("AIba", "AHab", false);
	}

	@Test
	void anArmorAura() throws Exception {
		buffs("AHad", "AHad", true);
	}
}
