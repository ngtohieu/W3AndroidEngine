package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.lich;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame.Target;

/** A Death and Decay hurts each unit once a second, from a random moment in the first second it is in the area. */
class DeathAndDecayRhythmTest {
	private static final float ROUNDING = 1e-3f;
	private static final String DATA = "DataA1=0.04\nDataB1=0.5\nArea1=1000\nDur1=35\n";

	private final AreaSpellGame world = new AreaSpellGame();
	private final Target caster = this.world.unit(3000);

	private void cast() {
		this.world.cast(new CAbilityDeathAndDecay(1, War3ID.fromString("AUdd")), this.caster, DATA);
	}

	private static void assertEverySecond(final Target target, final float entered) {
		final float first = target.hitTimes.get(0) - entered;
		assertTrue((first >= 0) && (first <= (1 + ROUNDING)), "first " + first);
		for (int i = 1; i < target.hitTimes.size(); i++) {
			assertEquals(1f, target.hitTimes.get(i) - target.hitTimes.get(i - 1), ROUNDING);
		}
	}

	@Test
	void theFirstHitsAreSpreadOverASecondAndTheOthersAreASecondApart() {
		final Target[] targets = new Target[20];
		for (int i = 0; i < targets.length; i++) {
			targets[i] = this.world.unit(10 * i);
		}
		targets[1].building = true;
		cast();
		this.world.run(36);
		final Set<Float> firsts = new HashSet<>();
		for (final Target target : targets) {
			assertEverySecond(target, 0);
			firsts.add(target.hitTimes.get(0));
			assertEquals(35f, target.hits.size(), 1f);
		}
		assertTrue(firsts.size() > 5, "first hits " + firsts);
		assertEquals(4f, targets[0].hits.get(0), 1e-4f);
		assertEquals(2f, targets[1].hits.get(0), 1e-4f);
	}

	@Test
	void aUnitsSecondStartsWhenItEnters() {
		final Target[] targets = new Target[20];
		for (int i = 0; i < targets.length; i++) {
			targets[i] = this.world.unit(2000 + (10 * i));
		}
		cast();
		this.world.run(10);
		for (int i = 0; i < targets.length; i++) {
			assertEquals(0, targets[i].hits.size());
			this.world.place(targets[i], 10 * i);
		}
		this.world.run(3);
		final Set<Float> firsts = new HashSet<>();
		for (final Target target : targets) {
			assertEverySecond(target, 10);
			firsts.add(target.hitTimes.get(0));
		}
		assertTrue(firsts.size() > 5, "first hits " + firsts);
	}
}
