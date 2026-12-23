package com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Random;

import org.junit.jupiter.api.Test;

class CUnitClockTest {
	@Test
	void ticksFollowTheFloatCountingOfATimerOfTheSameLength() {
		final CUnitClock clock = new CUnitClock();
		double expected = 0;
		for (int k = 1; k <= 20000; k++) {
			expected = CTimer.timeAfter(expected, CUnitClock.PERIOD);
			assertEquals(k, clock.indexAt(expected), "tick " + k);
			assertEquals(expected, clock.nextTickAfter(Math.nextDown(expected)), 0, "tick " + k);
		}
	}

	@Test
	void aTimeOnATickIsAtThatTickAndTheNextIsAfterIt() {
		final CUnitClock clock = new CUnitClock();
		final double tick = clock.nextTickAfter(5.0);
		assertTrue(tick > 5.0);
		assertEquals(clock.indexAt(tick), clock.indexAt(tick + 1e-9));
		assertTrue(clock.nextTickAfter(tick) > tick);
		assertEquals(clock.indexAt(tick) + 1, clock.indexAt(clock.nextTickAfter(tick)));
	}

	@Test
	void theTicksDriftAheadOfWholeMultiplesAndQueriesInAnyOrderAgree() {
		final CUnitClock clock = new CUnitClock();
		final double late = clock.nextTickAfter(200.0);
		final int index = clock.indexAt(late);
		assertTrue(late <= (index * 0.03) + 1e-9);
		assertEquals(index, clock.indexAt(late));
		assertEquals(5.1, clock.nextTickAfter(5.09), 1e-4);
		assertEquals(index, clock.indexAt(late));
	}

	@Test
	void timesBeyondTheCountedSpanAreWholeMultiples() {
		final CUnitClock clock = new CUnitClock();
		final double length = CUnitClock.PERIOD;
		assertEquals(length * 500001, clock.nextTickAfter((length * 500000) + 0.001), 1e-6);
		assertEquals(0, clock.indexAt(Double.NaN));
	}

	@Test
	void aLongGameHoldsOnlyTheTicksAroundNow() throws ReflectiveOperationException {
		final CUnitClock clock = new CUnitClock();
		final double[] times = new double[370000];
		for (int k = 1; k < times.length; k++) {
			times[k] = CTimer.timeAfter(times[k - 1], CUnitClock.PERIOD);
			assertEquals(times[k], clock.nextTickAfter(times[k - 1]), 0, "tick " + k);
		}
		int held = 0;
		for (final Field field : CUnitClock.class.getDeclaredFields()) {
			field.setAccessible(true);
			held += Modifier.isStatic(field.getModifiers()) ? 0 : numbersIn(field.get(clock));
		}
		assertTrue(held < 10000, held + " numbers held after three hours");

		final Random random = new Random(5);
		for (int i = 0; i < 300; i++) {
			final int k = random.nextInt(times.length - 1);
			assertEquals(k, clock.indexAt(times[k]), "tick " + k);
			assertEquals(times[k + 1], clock.nextTickAfter(times[k]), 0, "tick " + k);
		}
	}

	private static int numbersIn(final Object value) {
		if (value instanceof Object[]) {
			int sum = 0;
			for (final Object part : (Object[]) value) {
				sum += numbersIn(part);
			}
			return sum;
		}
		return (value != null) && value.getClass().isArray() ? Array.getLength(value) : 1;
	}
}
