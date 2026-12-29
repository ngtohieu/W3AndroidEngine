package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.archmage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame.Channel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame.Target;

/** When the waves of a Blizzard hurt, how much, and what a second Blizzard on the same units adds. */
class BlizzardRhythmTest {
	private static final String DATA = "DataB1=30\nDataC1=6\nDataD1=0.5\nDataF1=150\nArea1=200\nBuffID1=BHbd,BHbz\n";
	private static final String STOCK = DATA + "DataA1=6\nCast1=1\n";

	private final AreaSpellGame world = new AreaSpellGame();
	private final Target caster = this.world.unit(3000);
	private final Target target = this.world.unit(0);

	private Channel cast(final int handleId, final String data) {
		return this.world.cast(new CAbilityBlizzard(handleId, War3ID.fromString("AHbz")), this.caster, data);
	}

	private void assertHits(final Target unit, final float damage, final double... times) {
		assertEquals(times.length, unit.hitTimes.size(), "hits at " + unit.hitTimes);
		for (int i = 0; i < times.length; i++) {
			assertEquals((float) times[i], unit.hitTimes.get(i), 1e-3f);
			assertEquals(damage, unit.hits.get(i));
		}
	}

	@Test
	void eachWaveHurtsAMomentAfterItFell() {
		final Channel channel = cast(1, STOCK);
		this.world.run(10);
		assertHits(this.target, 30, 0.9, 1.9, 2.9, 3.9, 4.9, 5.9);
		assertFalse(channel.isRunning());
	}

	@Test
	void theMaximumOfAWaveIsSharedAndABuildingTakesItsPartOfTheShare() {
		final Target[] others = new Target[5];
		for (int i = 0; i < others.length; i++) {
			others[i] = this.world.unit(10 * i);
		}
		others[0].building = true;
		cast(1, STOCK);
		this.world.run(1);
		assertHits(this.target, 25, 0.9);
		assertHits(others[1], 25, 0.9);
		assertHits(others[0], 12.5f, 0.9);
	}

	@Test
	void twoBlizzardsHurtNoMoreThanOne() {
		cast(1, STOCK);
		this.world.run(0.3f);
		cast(2, STOCK);
		this.world.run(10);
		assertHits(this.target, 30, 0.9, 1.9, 2.9, 3.9, 4.9, 5.9);
	}

	@Test
	void aSecondBlizzardCannotSlipInJustBeforeTheNextWave() {
		cast(1, STOCK);
		this.world.run(0.95f);
		cast(2, STOCK);
		this.world.run(10);
		assertHits(this.target, 30, 0.9, 1.9, 2.9, 3.9, 4.9, 5.9);
	}

	@Test
	void wavesThatFallFasterThanTheyHurtAllHurt() {
		cast(1, DATA + "DataA1=4\nCast1=0.5\n");
		this.world.run(10);
		assertHits(this.target, 30, 0.9, 1.4, 1.9, 2.4);
	}

	@Test
	void aPartOfAStepBetweenWavesCountsAsAWholeOne() {
		cast(1, DATA + "DataA1=3\nCast1=0.52\n");
		this.world.run(10);
		assertHits(this.target, 30, 0.9, 1.45, 2.0);
	}

	@Test
	void theWavesThatFellBeforeAStopStillHurt() {
		final Channel channel = cast(1, DATA + "DataA1=4\nCast1=0.5\n");
		this.world.run(0.8f);
		channel.end(true);
		this.world.run(10);
		assertHits(this.target, 30, 0.9, 1.4);
	}

	@Test
	void thereIsAtLeastOneWave() {
		cast(1, DATA + "DataA1=0\nCast1=1\n");
		this.world.run(10);
		assertHits(this.target, 30, 0.9);
	}
}
