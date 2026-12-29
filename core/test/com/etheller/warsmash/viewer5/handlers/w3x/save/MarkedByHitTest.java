package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A unit hurt by a Lightning Shield has its buff right after the hit, one hurt by Permanent Immolation does not. */
class MarkedByHitTest {
	private static final War3ID BUFF = War3ID.fromString("Bx01");

	@Test
	void lightningShield() throws Exception {
		final SpellStage stage = new SpellStage()
				.ability("Ax01", "Alsh", "DataA1=20", "Area1=300", "Rng1=600", "Dur1=5", "HeroDur1=5", "BuffID1=Bx01",
						"targs1=ground,air,friend,enemy,self")
				.unitType("u001", "abilList=Ax01").unitType("u002").start();
		final CUnit caster = stage.place("u001", 0, 1000, 1000);
		final CUnit shielded = stage.place("u002", 0, 1300, 1000);
		final CUnit foe = stage.place("u002", 1, 1450, 1000);
		stage.order(caster, "Ax01", OrderIds.lightningshield, shielded);
		final float life = foe.getLife();
		while (foe.getLife() == life) {
			stage.play(1);
			assertTrue(stage.now() < 100);
		}
		assertEquals(1, buffs(foe));
		stage.play(150);
		assertEquals(0, buffs(foe));
		assertEquals(0, buffs(shielded));
		stage.game.close();
	}

	@Test
	void permanentImmolation() throws Exception {
		final SpellStage stage = new SpellStage()
				.ability("Ax01", "Apig", "DataA1=10", "Area1=200", "Dur1=1", "HeroDur1=1", "BuffID1=Bx01",
						"targs1=ground,enemy")
				.unitType("u001", "abilList=Ax01").unitType("u002").start();
		stage.place("u002", 1, 1100, 1000);
		final CUnit burning = stage.place("u001", 0, 1000, 1000);
		final CUnit foe = stage.place("u002", 1, 1000, 1100);
		final float life = foe.getLife();
		stage.play(3);
		assertEquals(0, buffs(foe));
		stage.play(50);
		assertEquals(0, buffs(foe));
		assertEquals(1, buffs(burning));
		assertTrue(foe.getLife() < life);
		stage.game.close();
	}

	private static int buffs(final CUnit unit) {
		int count = 0;
		for (final CAbility ability : unit.getAbilities()) {
			if (BUFF.equals(ability.getAlias())) {
				count++;
			}
		}
		return count;
	}
}
