package com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.util.Random;

import org.junit.jupiter.api.Test;

/** Summing the buffs of a unit, which each aura that reaches or leaves it does anew. */
class NonStackingStatBuffsCostTest {
	private static final int BUFFS = 200;

	@Test
	void eachKeyCountsWithItsLargestAndTheStackingOneWithAll() {
		final Random random = new Random(3);
		for (int round = 0; round < 200; round++) {
			final NonStackingStatBuffs buffs = new NonStackingStatBuffs();
			final float[] values = new float[1 + random.nextInt(8)];
			float largest = 0;
			float all = 0;
			for (int i = 0; i < values.length; i++) {
				values[i] = (random.nextInt(41) - 20) / 7f;
				buffs.add(new NonStackingStatBuff(NonStackingStatBuffType.DEF, "aura", values[i]));
				buffs.add(new NonStackingStatBuff(NonStackingStatBuffType.HPGEN, NonStackingStatBuff.ALLOW_STACKING_KEY, values[i]));
				// Of two as large the later one counts.
				largest = (i == 0) || (Math.abs(values[i]) >= Math.abs(largest)) ? values[i] : largest;
				all = i == 0 ? values[i] : all + values[i];
			}
			assertEquals(1 + largest, buffs.sum(NonStackingStatBuffType.DEF, 1));
			assertEquals(1 + (largest * 3), buffs.sum(NonStackingStatBuffType.DEF, 1, 3));
			assertEquals(1 + all, buffs.sum(NonStackingStatBuffType.HPGEN, 1));
		}
	}

	@Test
	void sumsMakeNoGarbageForEachBuff() {
		final NonStackingStatBuffs buffs = new NonStackingStatBuffs();
		for (int i = 0; i < BUFFS; i++) {
			buffs.add(new NonStackingStatBuff(NonStackingStatBuffType.DEF, "aura", i));
		}
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
		final long thread = Thread.currentThread().getId();
		final long before = threads.getThreadAllocatedBytes(thread);
		float sum = 0;
		for (int i = 0; i < 1000; i++) {
			sum += buffs.sum(NonStackingStatBuffType.DEF, 0);
		}
		final long each = (threads.getThreadAllocatedBytes(thread) - before) / 1000;
		assertEquals(1000f * (BUFFS - 1), sum);
		assertTrue(each < (4 * BUFFS), each + " bytes for a sum of " + BUFFS + " buffs");
	}
}
