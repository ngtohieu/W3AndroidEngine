package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.seawitch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame.Target;

/** The waits between the bolts of a Monsoon on one unit: the interval less a random second, then 0.1 to 1.1 seconds. */
class MonsoonRhythmTest {
	private static final float ROUNDING = 1e-3f;

	@Test
	void theRandomPartOfAWaitIsASecondWhateverTheInterval() {
		final AreaSpellGame world = new AreaSpellGame();
		final Target caster = world.unit(3000);
		final Target[] targets = new Target[40];
		for (int i = 0; i < targets.length; i++) {
			targets[i] = world.unit(10 * i);
		}
		world.cast(new CAbilityMonsoon(1, War3ID.fromString("ANmo")), caster,
				"DataA1=30\nDataB1=3\nDataC1=0.35\nArea1=1000\nDur1=60\nBuffID1=BNmo\n");
		world.run(61);
		float total = 0;
		int gaps = 0;
		for (final Target target : targets) {
			final float first = target.hitTimes.get(0);
			assertTrue((first >= (2.1f - ROUNDING)) && (first <= (5.1f + ROUNDING)), "first " + first);
			for (int i = 1; i < target.hitTimes.size(); i++) {
				final float gap = target.hitTimes.get(i) - target.hitTimes.get(i - 1);
				assertTrue((gap >= (2.1f - ROUNDING)) && (gap <= (4.1f + ROUNDING)), "gap " + gap);
				total += gap;
				gaps++;
			}
			assertEquals(30f, target.hits.get(0));
		}
		assertEquals(3.1f, total / gaps, 0.06f);
		assertNotEquals(targets[0].hitTimes, targets[1].hitTimes);
	}
}
