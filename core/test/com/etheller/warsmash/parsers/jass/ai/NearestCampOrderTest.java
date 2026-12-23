package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

public class NearestCampOrderTest {
	/** The walk of each camp, counting how often each is asked for. */
	private static final class Walks implements AIMapKnowledge.CampWalk {
		private final float[] walks;
		private final int[] asked;
		private int calls;

		Walks(final float... walks) {
			this.walks = walks;
			this.asked = new int[walks.length];
		}

		@Override
		public float to(final int index) {
			this.calls++;
			this.asked[index]++;
			return this.walks[index];
		}
	}

	private static int fullScan(final float[] walks) {
		int best = -1;
		for (int i = 0; i < walks.length; i++) {
			if ((walks[i] >= 0) && ((best < 0) || (walks[i] < walks[best]))) {
				best = i;
			}
		}
		return best;
	}

	/** In list order, passing over the camps whose bound is beyond the best walk so far. */
	private static int listOrderScan(final float[] bounds, final Walks walks) {
		int best = -1;
		float bestDistance = Float.MAX_VALUE;
		for (int i = 0; i < bounds.length; i++) {
			if (bounds[i] > (bestDistance + 1f)) {
				continue;
			}
			final float d = walks.to(i);
			if ((d >= 0) && (d < bestDistance)) {
				bestDistance = d;
				best = i;
			}
		}
		return best;
	}

	@Test
	public void sameCampAsAFullScanWithNoMoreWalks() {
		final Random random = new Random(84);
		int ordered = 0;
		int listed = 0;
		int ties = 0;
		for (int round = 0; round < 1000; round++) {
			final int count = random.nextInt(40);
			final float[] bounds = new float[count];
			final float[] walks = new float[count];
			// Every other round has coarse distances, so that equal walks and equal bounds are common.
			final boolean coarse = (round % 2) == 0;
			for (int i = 0; i < count; i++) {
				final float straight = coarse ? 1000 * random.nextInt(8) : random.nextFloat() * 16000;
				final float detour = coarse ? 1000 * random.nextInt(3) : random.nextFloat() * 4000;
				bounds[i] = AIMapKnowledge.leastWalk(straight);
				walks[i] = random.nextInt(8) == 0 ? -1 : straight + detour;
			}
			final int expected = fullScan(walks);
			for (int i = expected + 1; (expected >= 0) && (i < count); i++) {
				if (walks[i] == walks[expected]) {
					ties++;
					break;
				}
			}
			final Walks asked = new Walks(walks);
			assertEquals(expected, AIMapKnowledge.nearest(bounds, asked), "round " + round);
			for (final int times : asked.asked) {
				assertTrue(times <= 1, "round " + round);
			}
			final Walks askedInListOrder = new Walks(walks);
			assertEquals(expected, listOrderScan(bounds, askedInListOrder), "round " + round);
			assertTrue(asked.calls <= askedInListOrder.calls,
					"round " + round + ": " + asked.calls + " > " + askedInListOrder.calls);
			ordered += asked.calls;
			listed += askedInListOrder.calls;
		}
		assertTrue(ties > 100, "ties " + ties);
		assertTrue(ordered < listed, ordered + " walks, " + listed + " in list order");
	}

	/** The search began at another spot than the town's present one, and both ends are open cells some way off. */
	@Test
	public void aWalkMuchShorterThanTheStraightDistanceIsFound() {
		final float[] bounds = { AIMapKnowledge.leastWalk(3000), AIMapKnowledge.leastWalk(2200) };
		assertEquals(0, AIMapKnowledge.nearest(bounds, new Walks(2100, 2200)));
	}

	@Test
	public void theBoundCoversTheFarthestEndsOfAWalk() {
		// The town moved 256 on each axis, its open cell 8 cells off, the creep's 3, both places in a corner of their cell.
		final double farthest = (256 + (11 * 32) + 32) * Math.sqrt(2);
		final double slack = 5000 - AIMapKnowledge.leastWalk(5000);
		assertTrue(slack >= farthest, slack + " < " + farthest);
	}

	@Test
	public void farCampsListedFirstAreNotWalkedTo() {
		final Walks walks = new Walks(9000, 7000, 5000, 1000);
		assertEquals(3, AIMapKnowledge.nearest(new float[] { 8400, 6400, 4400, 400 }, walks));
		assertEquals(1, walks.calls);
	}

	@Test
	public void theFirstInTheListWinsAmongEqualWalks() {
		// The later camp has the lower bound and is walked to first.
		assertEquals(1, AIMapKnowledge.nearest(new float[] { 2000, 1900, 400, 1900 },
				new Walks(2500, 2000, 2000, 2000)));
		assertEquals(0, AIMapKnowledge.nearest(new float[] { 400, 400, 400 }, new Walks(1000, 1000, 1000)));
		// Rounding may put a bound a little above its own walk.
		assertEquals(0, AIMapKnowledge.nearest(new float[] { 2001, 400 }, new Walks(2000, 2000)));
	}

	@Test
	public void noCampWithoutAWay() {
		final Walks walks = new Walks(-1, -1, -1);
		assertEquals(-1, AIMapKnowledge.nearest(new float[] { 300, -600, 9000 }, walks));
		assertEquals(3, walks.calls);
		assertEquals(-1, AIMapKnowledge.nearest(new float[0], new Walks()));
		assertEquals(1, AIMapKnowledge.nearest(new float[] { -600, 9000 }, new Walks(-1, 12000)));
	}
}
