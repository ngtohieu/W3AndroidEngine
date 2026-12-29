package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

/**
 * The seam search stops reading a candidate once it cannot beat the best one; the courses it picks must be exactly
 * those of a search that reads every candidate to its end.
 */
class ConsoleSideFillTest {
	private static final int WINDOW = 2;
	private static final float MIN_REPEAT = 0.3f;
	private static final float JOINT_DARKNESS = 0.12f;
	private static final int MIN_COURSE_ROWS = 6;

	@Test
	void stoppedSearchPicksTheCoursesOfTheFullSearch() {
		for (int seed = 1; seed <= 12; seed++) {
			final int width = 48 + (seed * 17);
			final byte[][] columns = brickWall(new Random(seed), width, 72, 7 + (seed % 5));
			for (final boolean leftEdge : new boolean[] { true, false }) {
				assertSame(reference(columns, 18, 72, leftEdge), ConsoleSideFill.courses(columns, 18, 72, leftEdge));
				assertSame(reference(columns, 0, 9, leftEdge), ConsoleSideFill.courses(columns, 0, 9, leftEdge));
			}
		}
	}

	@Test
	void aBarThatEndsBeforeTheEdgeOfItsPictureGoesOnFromItsOwnEnd() {
		final int width = 160;
		final int rows = 9;
		for (final int[] art : new int[][] { { 40, width }, { 0, 120 }, { 0, width } }) {
			final byte[][] columns = brickWall(new Random(5), width, rows, rows);
			final ByteBuffer pixels = ByteBuffer.allocate(width * rows * 4);
			for (int x = 0; x < width; x++) {
				for (int y = 0; y < rows; y++) {
					if ((x < art[0]) || (x >= art[1])) {
						columns[x][(y * 4) + 3] = 0;
					}
					pixels.put((((y * width) + x) * 4) + 3, columns[x][(y * 4) + 3]);
				}
			}
			assertArrayEquals(art, ConsoleSideFill.artColumns(pixels, width, rows));
			for (final boolean leftEdge : new boolean[] { true, false }) {
				for (final ConsoleSideFill.Course course : ConsoleSideFill.coursesWithin(columns, 0, rows, leftEdge,
						art[0], art[1])) {
					assertTrue((course.start >= art[0]) && (course.end <= art[1]) && (course.start < course.end));
					assertTrue((course.first >= course.start) && (course.first <= course.end));
				}
			}
		}
		assertArrayEquals(new int[] { 0, 8 }, ConsoleSideFill.artColumns(ByteBuffer.allocate(8 * 4 * 4), 8, 4));
	}

	private static void assertSame(final List<int[]> expected, final List<ConsoleSideFill.Course> actual) {
		assertEquals(expected.size(), actual.size());
		for (int i = 0; i < expected.size(); i++) {
			final int[] e = expected.get(i);
			final ConsoleSideFill.Course a = actual.get(i);
			assertEquals(e[0], a.fromRow);
			assertEquals(e[1], a.toRow);
			assertEquals(e[2], a.start);
			assertEquals(e[3], a.end);
			assertEquals(e[4], a.first);
		}
	}

	/** Courses of bricks with a joint row between them, each course repeating by a length of its own, plus noise. */
	private static byte[][] brickWall(final Random random, final int width, final int height, final int courseRows) {
		final byte[][] columns = new byte[width][height * 4];
		final int[] lengths = new int[(height / courseRows) + 1];
		for (int i = 0; i < lengths.length; i++) {
			lengths[i] = 20 + random.nextInt(30);
		}
		for (int x = 0; x < width; x++) {
			for (int y = 0; y < height; y++) {
				final int course = y / courseRows;
				final boolean joint = (y % courseRows) == 0;
				final int phase = (x + (course * 7)) % lengths[course];
				final int value = joint ? 20 : 120 + ((phase * 3) % 90) + random.nextInt(6);
				columns[x][y * 4] = (byte) value;
				columns[x][(y * 4) + 1] = (byte) (value - 10);
				columns[x][(y * 4) + 2] = (byte) (value - 20);
				columns[x][(y * 4) + 3] = (byte) 255;
			}
		}
		return columns;
	}

	// The search as it was before it stopped early: every candidate read to its end, in floats.

	private static List<int[]> reference(final byte[][] bytes, final int rowFrom, final int rowTo,
			final boolean leftEdge) {
		final int width = bytes.length;
		final float[][] columns = new float[width][];
		for (int x = 0; x < width; x++) {
			columns[x] = new float[bytes[x].length];
			for (int i = 0; i < bytes[x].length; i++) {
				columns[x][i] = bytes[x][i] & 0xFF;
			}
		}
		final int count = rowTo - rowFrom;
		final float[] brightness = new float[count];
		for (int y = 0; y < count; y++) {
			float sum = 0;
			for (int x = 0; x < width; x++) {
				final float[] column = columns[x];
				final int at = (rowFrom + y) * 4;
				sum += ((column[at] + column[at + 1] + column[at + 2]) / 3) * (column[at + 3] / 255f);
			}
			brightness[y] = sum / width;
		}
		final List<Integer> cuts = new ArrayList<>();
		cuts.add(0);
		final int reach = 6;
		for (int y = reach; y < (count - reach); y++) {
			float around = 0;
			boolean lowest = true;
			for (int k = -reach; k <= reach; k++) {
				around += brightness[y + k];
				if ((k != 0) && (Math.abs(k) <= 2) && (brightness[y + k] < brightness[y])) {
					lowest = false;
				}
			}
			around /= (2 * reach) + 1;
			if (lowest && ((around - brightness[y]) > (JOINT_DARKNESS * around))
					&& ((y - cuts.get(cuts.size() - 1)) >= MIN_COURSE_ROWS)) {
				cuts.add(y);
			}
		}
		cuts.add(count);
		final List<int[]> result = new ArrayList<>();
		for (int i = 0; i < (cuts.size() - 1); i++) {
			result.add(seam(columns, rowFrom + cuts.get(i), rowFrom + cuts.get(i + 1), leftEdge));
		}
		return result;
	}

	private static int[] seam(final float[][] columns, final int fromRow, final int toRow, final boolean leftEdge) {
		final int width = columns.length;
		final int stride = Math.max(1, width / 256);
		final int minimum = Math.max(2 * WINDOW, Math.round(width * MIN_REPEAT));
		float best = Float.MAX_VALUE;
		int bestStart = 0;
		int bestEnd = width;
		for (int start = WINDOW; start < (width - minimum - WINDOW); start += stride) {
			for (int end = start + minimum; end < (width - WINDOW); end += stride) {
				float difference = 0;
				for (int k = -WINDOW; k <= WINDOW; k++) {
					difference += difference(columns[start + k], columns[end + k], fromRow, toRow);
				}
				if (difference < best) {
					best = difference;
					bestStart = start;
					bestEnd = end;
				}
			}
		}
		float junction = Float.MAX_VALUE;
		int first = leftEdge ? bestEnd : bestStart;
		if (leftEdge) {
			for (int candidate = bestStart + (2 * WINDOW); candidate <= bestEnd; candidate++) {
				float difference = 0;
				for (int k = 0; k <= WINDOW; k++) {
					difference += difference(columns[Math.min(width - 1, candidate + k)], columns[k], fromRow, toRow);
				}
				if (difference < junction) {
					junction = difference;
					first = candidate;
				}
			}
		}
		else {
			for (int candidate = bestStart; candidate <= (bestEnd - (2 * WINDOW)); candidate++) {
				float difference = 0;
				for (int k = 1; k <= (WINDOW + 1); k++) {
					difference += difference(columns[Math.max(0, candidate - k)], columns[width - k], fromRow, toRow);
				}
				if (difference < junction) {
					junction = difference;
					first = candidate;
				}
			}
		}
		return new int[] { fromRow, toRow, bestStart, bestEnd, first };
	}

	private static float difference(final float[] a, final float[] b, final int fromRow, final int toRow) {
		float sum = 0;
		for (int i = fromRow * 4; i < (toRow * 4); i++) {
			sum += Math.abs(a[i] - b[i]);
		}
		return sum / Math.max(1, toRow - fromRow);
	}
}
