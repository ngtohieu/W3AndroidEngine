package com.etheller.warsmash.util;

import java.util.Arrays;

/**
 * Sorts the places of a list by a number each, lowest first and equal ones as they were added. For what is sorted every
 * frame: it keeps its memory, where the sorts of the JDK make new arrays, and does nothing for a list already in order.
 */
public final class IndexSorter {
	/** Runs this short are sorted by insertion before they are merged. */
	private static final int RUN = 16;

	/** The number in the high bits, so that the longs are ordered by it, and the place among the added in the low ones. */
	private long[] keys = new long[64];
	private long[] merged = new long[64];
	private int count;

	public void clear() {
		this.count = 0;
	}

	public int size() {
		return this.count;
	}

	public void add(final int key) {
		if (this.count == this.keys.length) {
			this.keys = Arrays.copyOf(this.keys, this.count * 2);
			this.merged = new long[this.count * 2];
		}
		this.keys[this.count] = ((long) key << 32) | this.count;
		this.count++;
	}

	/** The place, counted as they were added, of what comes at the position. */
	public int get(final int position) {
		return (int) this.keys[position];
	}

	/** A key in the order of Float.compare, with the largest first: every NaN, then the numbers, 0 before -0. */
	public static int descending(final float value) {
		final int bits = Float.floatToIntBits(value);
		return ~(bits ^ ((bits >> 31) & 0x7fffffff));
	}

	/** Whether anything changed its position. */
	public boolean sort() {
		final int count = this.count;
		long[] from = this.keys;
		int ordered = 1;
		while ((ordered < count) && (from[ordered - 1] < from[ordered])) {
			ordered++;
		}
		if (ordered >= count) {
			return false;
		}
		for (int start = 0; start < count; start += RUN) {
			final int end = Math.min(start + RUN, count);
			for (int i = start + 1; i < end; i++) {
				final long key = from[i];
				int j = i - 1;
				while ((j >= start) && (from[j] > key)) {
					from[j + 1] = from[j];
					j--;
				}
				from[j + 1] = key;
			}
		}
		long[] to = this.merged;
		for (int width = RUN; width < count; width *= 2) {
			for (int start = 0; start < count; start += 2 * width) {
				final int middle = Math.min(start + width, count);
				final int end = Math.min(start + (2 * width), count);
				if ((middle == end) || (from[middle - 1] < from[middle])) {
					System.arraycopy(from, start, to, start, end - start);
					continue;
				}
				int left = start;
				int right = middle;
				for (int i = start; i < end; i++) {
					if ((right == end) || ((left < middle) && (from[left] < from[right]))) {
						to[i] = from[left++];
					}
					else {
						to[i] = from[right++];
					}
				}
			}
			final long[] swap = from;
			from = to;
			to = swap;
		}
		this.keys = from;
		this.merged = to;
		return true;
	}
}
