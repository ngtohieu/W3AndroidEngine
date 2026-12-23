package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

/** What the steps of a fight allocate: units that have their buffs, stand and shoot make next to nothing. */
class FightGarbageTest {
	private static final int SETTLE = 260;
	private static final int STEPS = 200;

	private static long[] sortedBytesOfSteps(final String kind) throws IOException {
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long thread = Thread.currentThread().getId();
		final FightScenes scene = new FightScenes(kind);
		for (int i = 0; i < SETTLE; i++) {
			scene.order();
			scene.game.update();
		}
		final long[] bytes = new long[STEPS];
		for (int i = 0; i < STEPS; i++) {
			scene.order();
			final long before = threads.getThreadAllocatedBytes(thread);
			scene.game.update();
			bytes[i] = threads.getThreadAllocatedBytes(thread) - before;
		}
		Arrays.sort(bytes);
		return bytes;
	}

	@Test
	void stepInWhichNothingIsShotOrHitMakesNextToNoGarbage() throws IOException {
		final long least = sortedBytesOfSteps("missiles")[0];
		assertTrue(least < 1000, least + " bytes");
	}

	@Test
	void buffsThatTickMakeLittleGarbage() throws IOException {
		final long median = sortedBytesOfSteps("buffs")[STEPS / 2];
		assertTrue(median < 25000, median + " bytes");
	}

	@Test
	void fightMakesLittleGarbage() throws IOException {
		final long median = sortedBytesOfSteps("siege")[STEPS / 2];
		assertTrue(median < 20000, median + " bytes");
	}
}
