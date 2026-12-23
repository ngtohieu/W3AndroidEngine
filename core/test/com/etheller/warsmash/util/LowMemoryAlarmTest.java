package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class LowMemoryAlarmTest {
	private static final long START = 7_000_000;
	private static final int SECONDS_APART = 5;

	/** The seconds at which memory is given back; each letter is a reading, L for low. */
	private static List<Integer> raised(final String readings) {
		final LowMemoryAlarm alarm = new LowMemoryAlarm();
		final List<Integer> seconds = new ArrayList<>();
		for (int i = 0; i < readings.length(); i++) {
			final int second = i * SECONDS_APART;
			if (alarm.read(readings.charAt(i) == 'L', START + (second * 1000L))) {
				seconds.add(second);
			}
		}
		return seconds;
	}

	@Test
	void nothingHappensWhileThereIsEnough() {
		assertEquals(Arrays.asList(), raised("--------------------"));
	}

	@Test
	void theFirstLowReadingCountsAlsoWhenItIsTheFirstOfAll() {
		assertEquals(Arrays.asList(0), raised("LLL"));
		assertEquals(Arrays.asList(10), raised("--LLL"));
	}

	@Test
	void aShortageThatStaysIsAnsweredOnceAMinute() {
		assertEquals(Arrays.asList(5, 65, 125), raised("-LLLLLLLLLLLLLLLLLLLLLLLLLL"));
	}

	@Test
	void aShortageThatCameBackIsAnsweredAtOnce() {
		assertEquals(Arrays.asList(5, 15, 75), raised("-L-LLLLLLLLLLLLL"));
	}

	@Test
	void aLongPauseBetweenTwoLowReadingsIsAnswered() {
		final LowMemoryAlarm alarm = new LowMemoryAlarm();
		assertEquals(true, alarm.read(true, START));
		assertEquals(false, alarm.read(true, START + 59_999));
		assertEquals(true, alarm.read(true, START + 60_000));
	}
}
