package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.moonpriestess;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame.Channel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame.Target;

/** Every unit under a Starfall is hit on a clock of its own. */
class StarfallRhythmTest {
	private static final String DATA = "DataA1=50\nDataB1=1.5\nDataC1=0.35\nArea1=1000\nDur1=45\nBuffID1=BEsf\n";
	private static final float ROUNDING = 1e-3f;

	private final AreaSpellGame world = new AreaSpellGame();
	private final Target caster = this.world.unit(0);

	private Channel cast() {
		return this.world.cast(new CAbilityStarfall(1, War3ID.fromString("AEsf")), this.caster, DATA);
	}

	private static float assertGaps(final List<Float> times) {
		for (int i = 1; i < times.size(); i++) {
			final float gap = times.get(i) - times.get(i - 1);
			assertTrue((gap >= (0.6f - ROUNDING)) && (gap <= (2.6f + ROUNDING)), "gap " + gap);
		}
		return times.get(times.size() - 1) - times.get(0);
	}

	@Test
	void theGapsAreIrregularAndTheirMeanIsTheIntervalAndTheShortestFall() {
		final Target[] targets = new Target[40];
		for (int i = 0; i < targets.length; i++) {
			targets[i] = this.world.unit(10 * i);
		}
		final Channel channel = cast();
		this.world.run(46);
		assertFalse(channel.isRunning());
		float total = 0;
		int gaps = 0;
		int hits = 0;
		for (final Target target : targets) {
			final float first = target.hitTimes.get(0);
			assertTrue((first >= (0.6f - ROUNDING)) && (first <= (3.6f + ROUNDING)), "first " + first);
			total += assertGaps(target.hitTimes);
			gaps += target.hitTimes.size() - 1;
			hits += target.hitTimes.size();
			assertEquals(50f, target.hits.get(0));
		}
		assertEquals(1.6f, total / gaps, 0.05f);
		assertEquals(27.5f, hits / (float) targets.length, 0.7f);
		assertNotEquals(targets[0].hitTimes, targets[1].hitTimes);
	}

	@Test
	void aUnitsClockStartsWhenItEntersAndEndsWhenItLeaves() {
		final Target target = this.world.unit(3000);
		cast();
		this.world.run(10);
		assertEquals(List.of(), target.hitTimes);
		this.world.place(target, 100);
		this.world.run(8);
		final float first = target.hitTimes.get(0) - 10;
		assertTrue((first >= (0.6f - ROUNDING)) && (first <= (3.6f + ROUNDING)), "first " + first);
		assertGaps(target.hitTimes);

		this.world.place(target, 3000);
		this.world.run(5);
		target.hitTimes.clear();
		this.world.place(target, 100);
		this.world.run(0.6f);
		assertEquals(List.of(), target.hitTimes);
	}

	@Test
	void aBuildingTakesItsShare() {
		final Target target = this.world.unit(100);
		target.building = true;
		cast();
		this.world.run(5);
		assertEquals(17.5f, target.hits.get(0), 1e-4f);
	}
}
