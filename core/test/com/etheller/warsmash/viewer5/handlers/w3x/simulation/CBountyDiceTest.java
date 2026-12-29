package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.Random;

import org.junit.jupiter.api.Test;

/** The dice of a bounty give what throwing them one by one gives, and leave the random stream where that leaves it. */
class CBountyDiceTest {
	private static int thrown(final Random random, final int base, final int dice, final int sides) {
		int sum = base;
		for (int i = 0; i < dice; i++) {
			sum += (sides <= 0 ? 0 : random.nextInt(sides)) + 1;
		}
		return sum;
	}

	@Test
	void asManyAsWouldBeThrown() {
		for (final int dice : new int[] { -5, 0, 1, 3, 1000, 99999, 100000, 100001, 100002, 131071, 131072, 1234567 }) {
			for (final int sides : new int[] { -2, 0, 1, 2, 6, 7, 1000, Integer.MAX_VALUE }) {
				for (final long seed : new long[] { 0, 7, -1, 123456789012345L }) {
					final Random random = new Random(seed);
					final Random other = new Random(seed);
					final String what = dice + " dice of " + sides + " sides, seed " + seed;
					assertEquals(thrown(other, 12, dice, sides), CBountyDice.roll(random, 12, dice, sides), what);
					for (int i = 0; i < 5; i++) {
						assertEquals(other.nextInt(), random.nextInt(), what);
					}
				}
			}
		}
	}

	@Test
	void billionsThatNeedNoThrowTakeNoTime() {
		assertTimeoutPreemptively(Duration.ofSeconds(30), () -> {
			final Random random = new Random(7);
			for (int i = 0; i < 20; i++) {
				assertEquals(Integer.MIN_VALUE + 9, CBountyDice.roll(random, 10, Integer.MAX_VALUE, 0));
				assertEquals(Integer.MIN_VALUE + 9, CBountyDice.roll(random, 10, Integer.MAX_VALUE, 1));
			}
		});
	}

	@Test
	void skippingInPartsIsSkippingAtOnce() {
		final Random random = new Random(99);
		final Random other = new Random(99);
		CBountyDice.skipDraws(random, Integer.MAX_VALUE);
		CBountyDice.skipDraws(other, 2000000000);
		CBountyDice.skipDraws(other, Integer.MAX_VALUE - 2000000000 - 3);
		other.nextInt();
		other.nextInt(1);
		other.nextInt(8);
		assertEquals(other.nextLong(), random.nextLong());
	}
}
