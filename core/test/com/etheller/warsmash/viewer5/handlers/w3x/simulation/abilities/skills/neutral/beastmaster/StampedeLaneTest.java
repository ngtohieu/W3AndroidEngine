package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.beastmaster;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;

class StampedeLaneTest {
	@Test
	void theMiddleLaneComesFirstAndEveryLaneOncePerRound() {
		final CAbilityStampede stampede = new CAbilityStampede(1, War3ID.fromString("ANst"));
		final Random random = new Random(3);
		for (int cast = 0; cast < 20; cast++) {
			stampede.startLanes();
			final int[] taken = new int[5];
			final int first = stampede.takeLane(random);
			assertEquals(2, first);
			taken[first]++;
			for (int i = 1; i < 10; i++) {
				taken[stampede.takeLane(random)]++;
				if (i == 4) {
					assertArrayEquals(new int[] { 1, 1, 1, 1, 1 }, taken);
				}
			}
			assertArrayEquals(new int[] { 2, 2, 2, 2, 2 }, taken);
		}
	}
}
