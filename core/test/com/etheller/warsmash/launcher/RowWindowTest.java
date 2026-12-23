package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

class RowWindowTest {
	/** The list makes the rows of the page in view and of half a page on either side. */
	@Test
	void everyRowInSightIsMadeAndNeverMoreThanTwoScreensOfThem() {
		final int[] heights = new int[500];
		Arrays.fill(heights, 96);
		final RowWindow rows = new RowWindow(heights);
		assertEquals(48000, rows.height());
		for (int top = 0; top <= (48000 - 700); top += 13) {
			final int first = rows.firstBelow(top - 350);
			final int end = rows.endAbove(top + 700 + 350);
			assertTrue((first <= (top / 96)) && (end > ((top + 699) / 96)), "at " + top);
			assertTrue((end - first) <= ((1400 / 96) + 2), "at " + top);
		}
	}

	@Test
	void theRowsInViewAreThoseThatTouchIt() {
		final int[] heights = new int[5000];
		for (int i = 0; i < heights.length; i++) {
			heights[i] = (i % 7) == 0 ? 40 : (i % 11) == 0 ? 0 : 96;
		}
		final RowWindow rows = new RowWindow(heights);
		assertEquals(5000, rows.rows());
		for (int from = -900; from < (rows.height() + 900); from += 377) {
			final int to = from + 800;
			int first = 0;
			while ((first < 5000) && ((rows.top(first) + heights[first]) <= from)) {
				first++;
			}
			int end = 5000;
			while ((end > 0) && (rows.top(end - 1) >= to)) {
				end--;
			}
			assertEquals(first, rows.firstBelow(from), "from " + from);
			assertEquals(end, rows.endAbove(to), "to " + to);
		}
		final RowWindow none = new RowWindow(new int[0]);
		assertEquals(0, none.height() + none.firstBelow(0) + none.endAbove(100));
	}
}
