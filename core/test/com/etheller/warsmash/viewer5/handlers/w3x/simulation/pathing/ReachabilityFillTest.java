package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.util.ArrayDeque;
import java.util.Random;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor.Reachability;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor.SharedGraph;

/**
 * The parts of the map are found by runs of points and by one test of the whole map; they must be the ones a walk from
 * point to point finds, by the eight steps a search takes and by PathingGrid.isPathable, with the same numbers.
 */
class ReachabilityFillTest {
	private static final com.sun.management.ThreadMXBean THREADS = (com.sun.management.ThreadMXBean) ManagementFactory
			.getThreadMXBean();
	private static final float[] COLLISIONS = { 0f, 16f, 31f, 32f, 47f, 48f, 72f };
	private static final MovementType[] MOVEMENTS = { MovementType.FOOT, MovementType.FLOAT, MovementType.AMPHIBIOUS };

	private static final class CountingGrid extends PathingGrid {
		private long reads;

		CountingGrid(final War3MapWpm wpm) {
			super(wpm, new float[] { -640, 320 });
		}

		@Override
		public short getCellPathing(final int cellX, final int cellY) {
			this.reads++;
			return super.getCellPathing(cellX, cellY);
		}

		@Override
		public short getCellPathingInside(final int cellX, final int cellY) {
			this.reads++;
			return super.getCellPathingInside(cellX, cellY);
		}
	}

	private static CountingGrid grid(final Random random, final int width, final int height, final double density)
			throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = width;
		wpm.getSize()[1] = height;
		final short[] pathing = new short[width * height];
		for (int i = 0; i < pathing.length; i++) {
			if (random.nextDouble() < density) {
				pathing[i] |= PathingFlags.UNWALKABLE;
			}
			if (random.nextDouble() < density) {
				pathing[i] |= PathingFlags.UNSWIMABLE;
			}
		}
		wpm.setPathing(pathing);
		return new CountingGrid(wpm);
	}

	/** The numbers of the parts, the points asked about in the order given. */
	private static int[] walked(final PathingGrid grid, final MovementType movementType, final float collision,
			final boolean corners, final int[] asked) {
		final int width = grid.getWidth() + (corners ? 1 : 0);
		final int height = grid.getHeight() + (corners ? 1 : 0);
		final boolean[] open = new boolean[width * height];
		for (int i = 0; i < open.length; i++) {
			final int x = i % width;
			final int y = i / width;
			open[i] = grid.isPathable(corners ? grid.getWorldXFromCorner(x) : grid.getWorldX(x),
					corners ? grid.getWorldYFromCorner(y) : grid.getWorldY(y), movementType, collision);
		}
		final int[] parts = new int[open.length];
		int count = 0;
		final ArrayDeque<Integer> queue = new ArrayDeque<>();
		for (final int start : asked) {
			if (!open[start] || (parts[start] != 0)) {
				continue;
			}
			parts[start] = ++count;
			queue.add(start);
			while (!queue.isEmpty()) {
				final int index = queue.poll();
				final int cx = index % width;
				final int cy = index / width;
				for (int dy = -1; dy <= 1; dy++) {
					for (int dx = -1; dx <= 1; dx++) {
						final int nx = cx + dx;
						final int ny = cy + dy;
						if ((nx < 0) || (ny < 0) || (nx >= width) || (ny >= height)) {
							continue;
						}
						final int next = (ny * width) + nx;
						if ((parts[next] == 0) && open[next] && open[(ny * width) + cx] && open[(cy * width) + nx]) {
							parts[next] = count;
							queue.add(next);
						}
					}
				}
			}
		}
		return parts;
	}

	private static void assertSameParts(final PathingGrid grid, final Reachability reach, final SharedGraph graph,
			final MovementType movementType, final float collision, final boolean corners, final int[] asked,
			final String what) {
		final int width = grid.getWidth() + (corners ? 1 : 0);
		for (final int point : asked) {
			reach.part(graph, grid, point % width, point / width);
		}
		final int[] found = new int[width * (grid.getHeight() + (corners ? 1 : 0))];
		for (int i = 0; i < found.length; i++) {
			found[i] = reach.label(i % width, i / width);
		}
		assertArrayEquals(walked(grid, movementType, collision, corners, asked), found, what);
	}

	@Test
	void findsThePartsAWalkFromPointToPointFinds() throws IOException {
		final Random random = new Random(5);
		int big = 0;
		for (int round = 0; round < 1500; round++) {
			final boolean small = (round % 3) != 0;
			final int width = 1 + random.nextInt(small ? 12 : 110);
			final int height = 1 + random.nextInt(small ? 12 : 110);
			final double density = random.nextInt(4) == 0 ? 0 : random.nextDouble() * (random.nextBoolean() ? .02 : .4);
			final PathingGrid grid = grid(random, width, height, density);
			final MovementType movementType = MOVEMENTS[random.nextInt(MOVEMENTS.length)];
			final float collision = COLLISIONS[random.nextInt(COLLISIONS.length)];
			final boolean corners = random.nextBoolean();
			final SharedGraph graph = new SharedGraph();
			final Reachability reach = new Reachability(grid, movementType, collision, corners);
			final int points = (width + (corners ? 1 : 0)) * (height + (corners ? 1 : 0));
			big += points > 4000 ? 1 : 0;
			final int[] asked = random.ints(1 + random.nextInt(20), 0, points).toArray();
			assertSameParts(grid, reach, graph, movementType, collision, corners, asked, "round " + round);
			// too many changes to mend: all is found again, and what is built then is in it
			for (int i = 0; i < 40; i++) {
				grid.blitRemovablePathingOverlayTexture(grid.getWorldX(random.nextInt(width)),
						grid.getWorldY(random.nextInt(height)), 0,
						new ArgbImage(2, 2, new int[] { 0xFFFF0000, 0xFFFF0000, 0, 0xFFFF0000 }));
			}
			reach.validate(graph, grid);
			assertSameParts(grid, reach, graph, movementType, collision, corners, asked, "changed, round " + round);
		}
		assertTrue(big > 50, "big maps " + big);
	}

	@Test
	void aPartThatSpansTheMapReadsEachCellOnce() throws IOException {
		final CountingGrid grid = grid(new Random(1), 256, 256, 0);
		final Reachability reach = new Reachability(grid, MovementType.FOOT, 48f, false);
		grid.reads = 0;
		assertEquals(1, reach.part(new SharedGraph(), grid, 100, 100));
		final int cells = 256 * 256;
		assertTrue(grid.reads < (cells * 2L), grid.reads + " reads of " + cells + " cells");
		// more changes than are mended one by one
		for (int i = 0; i < 40; i++) {
			grid.setCellPathing(5 + (i * 6), 50, PathingFlags.UNWALKABLE);
		}
		final SharedGraph graph = new SharedGraph();
		reach.validate(graph, grid);
		grid.reads = 0;
		assertEquals(1, reach.part(graph, grid, 100, 100));
		assertTrue(grid.reads < (cells * 2L), grid.reads + " reads of " + cells + " cells, found again");
	}

	@Test
	void aPocketDoesNotTestTheMap() throws IOException {
		final CountingGrid grid = grid(new Random(1), 256, 256, 0);
		for (int i = 0; i < 12; i++) {
			grid.setCellPathing(20 + i, 20, PathingFlags.UNWALKABLE);
			grid.setCellPathing(20 + i, 31, PathingFlags.UNWALKABLE);
			grid.setCellPathing(20, 20 + i, PathingFlags.UNWALKABLE);
			grid.setCellPathing(31, 20 + i, PathingFlags.UNWALKABLE);
		}
		final Reachability reach = new Reachability(grid, MovementType.FOOT, 16f, false);
		grid.reads = 0;
		assertEquals(1, reach.part(new SharedGraph(), grid, 25, 25));
		assertTrue(grid.reads < 1000, grid.reads + " reads");
	}

	@Test
	void aPointTakesTwoBytes() throws IOException {
		final PathingGrid grid = grid(new Random(1), 512, 512, .01);
		final SharedGraph graph = new SharedGraph();
		new Reachability(grid, MovementType.FOOT, 16f, true).part(graph, grid, 100, 100);
		final long before = THREADS.getThreadAllocatedBytes(Thread.currentThread().getId());
		final Reachability reach = new Reachability(grid, MovementType.FOOT, 16f, true);
		reach.part(graph, grid, 100, 100);
		final long bytes = THREADS.getThreadAllocatedBytes(Thread.currentThread().getId()) - before;
		assertTrue(bytes < ((513 * 513 * 2) + 60000), bytes + " bytes");
		assertEquals(513 * 513 * 2, reach.bytes());
	}

	@Test
	void morePartsThanSixteenBitsHold() throws IOException {
		final int size = 530;
		final PathingGrid grid = grid(new Random(1), size, size, 0);
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				if (((x & 1) + (y & 1)) != 0) {
					grid.setCellPathing(x, y, PathingFlags.UNWALKABLE);
				}
			}
		}
		final SharedGraph graph = new SharedGraph();
		final Reachability reach = new Reachability(grid, MovementType.FOOT, 0f, false);
		final int[] asked = IntStream.range(0, size * size).toArray();
		assertSameParts(grid, reach, graph, MovementType.FOOT, 0f, false, asked, "single cells");
		assertEquals((size * size) / 4, reach.label(size - 2, size - 2));
		grid.setCellPathing(11, 10, (short) 0);
		reach.validate(graph, grid);
		assertEquals(reach.part(graph, grid, 10, 10), reach.part(graph, grid, 12, 10));
		grid.setCellPathing(20, 20, PathingFlags.UNWALKABLE);
		reach.validate(graph, grid);
		assertEquals(0, reach.part(graph, grid, 20, 20));
		assertEquals((size * size) / 4, reach.label(size - 2, size - 2));
	}
}
