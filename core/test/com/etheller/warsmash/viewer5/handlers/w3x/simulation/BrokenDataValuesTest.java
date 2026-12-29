package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.CBehaviorRepair;

/** Values a custom map's data can have and the game's data does not. */
public class BrokenDataValuesTest {
	@Test
	public void aSpellWithNoEffectToTakeItsMissileFromHasAMissileOfNoSpeed() {
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		final Class<?>[] alias = { War3ID.class };
		assertEquals(0f, TestObjects.call(game, "abilityMissileSpeed", alias, (Object) null));
		assertEquals(false, TestObjects.call(game, "abilityMissileHoming", alias, (Object) null));
	}

	@Test
	public void aRepairTimeOfNothingOrLessRepairsNothingAndCostsNothing() {
		for (final int repairTime : new int[] { 0, -10 }) {
			final CDestructableType type = TestObjects.allocate(CDestructableType.class);
			TestObjects.set(type, "repairTime", repairTime);
			TestObjects.set(type, "goldRepairCost", 100);
			final CDestructable target = TestObjects.allocate(CDestructable.class);
			TestObjects.set(target, "destType", type);
			final CBehaviorRepair repair = TestObjects.allocate(CBehaviorRepair.class);
			TestObjects.call(repair, "setRates", new Class<?>[] { CWidget.class }, target);
			assertEquals(0f, TestObjects.get(repair, "hpPerUpdate"));
			assertEquals(0f, TestObjects.get(repair, "goldPerUpdate"));
			assertEquals(0f, TestObjects.get(repair, "lumberPerUpdate"));
		}
	}
}
