package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitDefaultThornsListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/** What a unit gives back to the one that hits it: a fixed amount or a part of the damage, and nothing for zero. */
class ReturnedDamageTest {
	private static float returned(final boolean percentage, final float amount, final boolean ranged,
			final int targetOwner) throws Exception {
		final StepBenchWorld world = new StepBenchWorld();
		final CUnit attacker = world.unit(StepBenchWorld.SOLDIER, 0, 3000, 3000);
		final CUnit target = world.unit(StepBenchWorld.SOLDIER, targetOwner, 3100, 3000);
		world.game.update();
		final float before = attacker.getLife();
		new CUnitDefaultThornsListener(percentage, amount).onDamage(world.game, attacker, target,
				new CGenericDamageFlags(true, ranged), CDamageType.NORMAL, 40, 0, 0);
		return before - attacker.getLife();
	}

	@Test
	void anAmountOrAPartOfTheDamageGoesBack() throws Exception {
		final float fixed = returned(false, 10, false, 1);
		assertEquals(true, fixed > 0);
		assertEquals(fixed * 2, returned(true, 0.5f, false, 1), 0.01f);
	}

	@Test
	void nothingGoesBackForZeroOrARangedHitOrToAFriend() throws Exception {
		assertEquals(0, returned(false, 0, false, 1));
		assertEquals(0, returned(true, 0, false, 1));
		assertEquals(0, returned(false, 10, true, 1));
		assertEquals(0, returned(false, 10, false, 0));
	}
}
