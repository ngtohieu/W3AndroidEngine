package com.etheller.warsmash.viewer5.gl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

public class UniformCacheTest {
	@Test
	public void sameIntIsSkippedAfterTheFirstSend() {
		final UniformCache cache = new UniformCache();
		assertTrue(cache.changed(3, 0));
		assertFalse(cache.changed(3, 0));
		assertTrue(cache.changed(3, 1));
		assertFalse(cache.changed(3, 1));
		assertTrue(cache.changed(4, 1));
	}

	@Test
	public void floatsCompareEveryComponent() {
		final UniformCache cache = new UniformCache();
		assertTrue(cache.changed(1, 0f));
		assertFalse(cache.changed(1, 0f));
		assertTrue(cache.changed(1, -0f));
		assertTrue(cache.changed(2, 1f, 2f));
		assertFalse(cache.changed(2, 1f, 2f));
		assertTrue(cache.changed(2, 1f, 3f));
		assertTrue(cache.changed(5, 1f, 2f, 3f));
		assertFalse(cache.changed(5, 1f, 2f, 3f));
		assertTrue(cache.changed(5, 1f, 2f, 4f));
		assertTrue(cache.changed(6, 1f, 2f, 3f, 4f));
		assertFalse(cache.changed(6, 1f, 2f, 3f, 4f));
		assertTrue(cache.changed(6, 0f, 2f, 3f, 4f));
	}

	@Test
	public void arraysCompareOnlyTheRequestedRange() {
		final UniformCache cache = new UniformCache();
		final float[] values = { 9, 1, 2, 3, 4, 9 };
		assertTrue(cache.changed(7, values, 1, 4));
		assertFalse(cache.changed(7, values, 1, 4));
		values[0] = 5;
		values[5] = 5;
		assertFalse(cache.changed(7, values, 1, 4));
		values[4] = 8;
		assertTrue(cache.changed(7, values, 1, 4));
		assertFalse(cache.changed(7, values, 1, 4));
		assertTrue(cache.changed(7, values, 1, 2));
	}

	/** All values lie in one array: none may reach into those of another location. */
	@Test
	public void manyLocationsOfAllLengthsKeepTheirOwnValues() {
		final UniformCache cache = new UniformCache();
		final Map<Integer, String> sent = new HashMap<>();
		final Random random = new Random(5);
		int skipped = 0;
		for (int i = 0; i < 200000; i++) {
			final int location = random.nextInt(300);
			if (random.nextInt(50) == 0) {
				cache.forget(location);
				sent.remove(location);
				continue;
			}
			if (random.nextInt(50000) == 0) {
				cache.clear();
				sent.clear();
			}
			final float[] values = new float[1 + random.nextInt(random.nextBoolean() ? 2 : UniformCache.MAX_CACHED_LENGTH)];
			for (int k = 0; k < values.length; k++) {
				values[k] = random.nextInt(10) == 0 ? 1 : 0;
			}
			final boolean changed;
			switch (random.nextBoolean() ? values.length : 0) {
			case 1:
				changed = cache.changed(location, values[0]);
				break;
			case 2:
				changed = cache.changed(location, values[0], values[1]);
				break;
			case 3:
				changed = cache.changed(location, values[0], values[1], values[2]);
				break;
			case 4:
				changed = cache.changed(location, values[0], values[1], values[2], values[3]);
				break;
			default:
				changed = cache.changed(location, values, 0, values.length);
				break;
			}
			final String asText = Arrays.toString(values);
			assertEquals(!asText.equals(sent.put(location, asText)), changed);
			skipped += changed ? 0 : 1;
		}
		assertTrue(skipped > 10000, skipped + " skipped");
	}

	@Test
	public void nanIsSkippedOnlyWhenItsBitsMatch() {
		final UniformCache cache = new UniformCache();
		assertTrue(cache.changed(1, Float.NaN));
		assertFalse(cache.changed(1, Float.NaN));
	}

	@Test
	public void clearForgetsEverything() {
		final UniformCache cache = new UniformCache();
		cache.changed(1, 5);
		cache.changed(2, 5f);
		cache.changed(3, new float[] { 1, 2 }, 0, 2);
		cache.clear();
		assertTrue(cache.changed(1, 5));
		assertTrue(cache.changed(2, 5f));
		assertTrue(cache.changed(3, new float[] { 1, 2 }, 0, 2));
	}

	@Test
	public void forgetDropsOneLocation() {
		final UniformCache cache = new UniformCache();
		cache.changed(1, 5f);
		cache.changed(2, 5f);
		cache.forget(1);
		assertTrue(cache.changed(1, 5f));
		assertFalse(cache.changed(2, 5f));
	}

	@Test
	public void missingLocationIsNeverSent() {
		final UniformCache cache = new UniformCache();
		assertFalse(cache.changed(-1, 1));
		assertFalse(cache.changed(-1, 1f));
		assertFalse(cache.changed(-1, new float[] { 1 }, 0, 1));
	}

	@Test
	public void longArraysAreAlwaysSent() {
		final UniformCache cache = new UniformCache();
		final float[] values = new float[UniformCache.MAX_CACHED_LENGTH + 1];
		assertTrue(cache.changed(1, values, 0, values.length));
		assertTrue(cache.changed(1, values, 0, values.length));
	}

	@Test
	public void locationsBeyondTheInitialCapacityGrowTheCache() {
		final UniformCache cache = new UniformCache();
		assertTrue(cache.changed(500, 1));
		assertFalse(cache.changed(500, 1));
		assertTrue(cache.changed(900, 1f));
		assertFalse(cache.changed(900, 1f));
		assertFalse(cache.changed(500, 1));
	}
}
