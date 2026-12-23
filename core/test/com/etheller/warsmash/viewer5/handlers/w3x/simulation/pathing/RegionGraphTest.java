package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.RemovablePathingMapInstance;

/**
 * The chain of clusters the region graph finds must hold a way that is about as short as the best one, be the same
 * whatever was asked before and whether the graph was kept over changes of the pathing or made again, and be absent
 * when there is nothing to gain.
 */
class RegionGraphTest {
	private static final int SIZE = 160;
	private static final short WALL = (short) (PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE);
	private static final int[] STEP_X = { -1, 0, 1, 1, 1, 0, -1, -1 };
	private static final int[] STEP_Y = { 1, 1, 1, 0, -1, -1, -1, 0 };

	private static PathingGrid grid(final short[] pathing) throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = SIZE;
		wpm.getSize()[1] = SIZE;
		wpm.setPathing(pathing);
		return new PathingGrid(wpm, new float[] { 0, 0 });
	}

	private static short[] wallWithGap(final int column, final int gapStart, final int gapEnd) {
		final short[] pathing = new short[SIZE * SIZE];
		for (int y = 0; y < SIZE; y++) {
			if ((y < gapStart) || (y > gapEnd)) {
				pathing[(y * SIZE) + column] = WALL;
			}
		}
		return pathing;
	}

	/** The length of the shortest walk between two points over the points the filter lets through, by the search's steps. */
	private static double shortest(final PathingGrid grid, final RegionGraph points, final int fromX, final int fromY,
			final int toX, final int toY, final RegionGraph corridor) {
		final int width = points.width;
		final int height = points.height;
		final double[] distance = new double[width * height];
		Arrays.fill(distance, Double.MAX_VALUE);
		final PriorityQueue<double[]> queue = new PriorityQueue<>((a, b) -> Double.compare(a[0], b[0]));
		distance[(fromY * width) + fromX] = 0;
		queue.add(new double[] { 0, (fromY * width) + fromX });
		while (!queue.isEmpty()) {
			final double[] top = queue.poll();
			final int index = (int) top[1];
			if (top[0] > distance[index]) {
				continue;
			}
			final int x = index % width;
			final int y = index / width;
			if ((x == toX) && (y == toY)) {
				return top[0];
			}
			for (int d = 0; d < 8; d++) {
				final int nx = x + STEP_X[d];
				final int ny = y + STEP_Y[d];
				if ((nx < 0) || (ny < 0) || (nx >= width) || (ny >= height) || !points.samplesPathable(grid, nx, ny)
						|| !points.samplesPathable(grid, x, ny) || !points.samplesPathable(grid, nx, y)) {
					continue;
				}
				if ((corridor != null) && !corridor.inCorridor(nx, ny)) {
					continue;
				}
				final double next = top[0] + ((STEP_X[d] != 0) && (STEP_Y[d] != 0) ? Math.sqrt(2) * 32 : 32);
				if (next < distance[(ny * width) + nx]) {
					distance[(ny * width) + nx] = next;
					queue.add(new double[] { next, (ny * width) + nx });
				}
			}
		}
		return Double.MAX_VALUE;
	}

	/** What a fine search would see of the chain: for each point whether it is in it, and its estimate. */
	private static List<Double> corridorPoints(final RegionGraph graph) {
		final List<Double> points = new ArrayList<>();
		for (int y = 0; y < graph.height; y++) {
			for (int x = 0; x < graph.width; x++) {
				points.add(graph.inCorridor(x, y) ? graph.estimate(x, y) : Double.valueOf(-2));
			}
		}
		return points;
	}

	private static int corridor(final PathingGrid grid, final RegionGraph graph, final int goalX, final int goalY,
			final int startX, final int startY) {
		return graph.corridor(grid, new int[] { goalX }, new int[] { goalY }, 1, new int[] { startX },
				new int[] { startY }, 1, startX, startY);
	}

	@Test
	void theChainHoldsAWayAboutAsShortAsTheBestRoundAWall() throws IOException {
		final PathingGrid grid = grid(wallWithGap(80, 20, 22));
		final RegionGraph graph = new RegionGraph(grid, MovementType.FOOT, 16f, false);
		final int pops = corridor(grid, graph, 140, 100, 20, 100);
		assertTrue(pops > 0, "no chain round the wall");
		final double best = shortest(grid, graph, 20, 100, 140, 100, null);
		final double inChain = shortest(grid, graph, 20, 100, 140, 100, graph);
		assertTrue(inChain < Double.MAX_VALUE, "no way inside the chain");
		assertTrue(inChain <= (best * 1.05), "way in the chain " + inChain + " against " + best);
		// a search that keeps to the chain does not look at all of the map (the wall sends it a long way round)
		assertTrue(graph.corridorRegions() < ((SIZE / 8) * (SIZE / 8) * 3 / 4), "chain of " + graph.corridorRegions());
	}

	@Test
	void randomWallsAndPairsKeepTheWayShort() throws IOException {
		final Random random = new Random(7);
		for (int round = 0; round < 40; round++) {
			final short[] pathing = new short[SIZE * SIZE];
			for (int i = 0; i < pathing.length; i++) {
				if (random.nextDouble() < 0.08) {
					pathing[i] = WALL;
				}
			}
			for (int wall = 0; wall < 3; wall++) {
				final boolean vertical = random.nextBoolean();
				final int at = 10 + random.nextInt(SIZE - 20);
				final int gap = random.nextInt(SIZE - 4);
				for (int i = 0; i < SIZE; i++) {
					if ((i < gap) || (i >= (gap + 3))) {
						pathing[vertical ? ((i * SIZE) + at) : ((at * SIZE) + i)] = WALL;
					}
				}
			}
			final PathingGrid grid = grid(pathing);
			final float collision = (round % 2) == 0 ? 16f : 32f;
			final RegionGraph graph = new RegionGraph(grid, MovementType.FOOT, collision, (round % 2) == 1);
			for (int pair = 0; pair < 6; pair++) {
				final int startX = random.nextInt(graph.width);
				final int startY = random.nextInt(graph.height);
				final int goalX = random.nextInt(graph.width);
				final int goalY = random.nextInt(graph.height);
				if (!graph.samplesPathable(grid, startX, startY) || !graph.samplesPathable(grid, goalX, goalY)) {
					continue;
				}
				final double best = shortest(grid, graph, startX, startY, goalX, goalY, null);
				if (best == Double.MAX_VALUE) {
					continue;
				}
				if (corridor(grid, graph, goalX, goalY, startX, startY) < 0) {
					continue;
				}
				final double inChain = shortest(grid, graph, startX, startY, goalX, goalY, graph);
				assertTrue(inChain < Double.MAX_VALUE, "no way inside the chain, round " + round + " pair " + pair);
				assertTrue(inChain <= (best * 1.25) + 64,
						"way in the chain " + inChain + " against " + best + ", round " + round + " pair " + pair);
			}
		}
	}

	@Test
	void theChainIsTheSameWhateverWasAskedBeforeAndWhetherKeptOrMadeAgain() throws IOException {
		final Random random = new Random(11);
		for (int seed = 0; seed < 20; seed++) {
			final short[] pathing = new short[SIZE * SIZE];
			for (int i = 0; i < pathing.length; i++) {
				if (random.nextDouble() < 0.06) {
					pathing[i] = WALL;
				}
			}
			final int at = 20 + random.nextInt(SIZE - 40);
			final int gap = random.nextInt(SIZE - 6);
			for (int i = 0; i < SIZE; i++) {
				if ((i < gap) || (i >= (gap + 2))) {
					pathing[(i * SIZE) + at] = WALL;
				}
			}
			final PathingGrid grid = grid(pathing);
			final RegionGraph kept = new RegionGraph(grid, MovementType.FOOT, 16f, false);
			final List<RemovablePathingMapInstance> built = new ArrayList<>();
			for (int round = 0; round < 12; round++) {
				// ask about other places first, so that the clusters are made in another order
				for (int i = 0; i < 4; i++) {
					corridor(grid, kept, random.nextInt(SIZE), random.nextInt(SIZE), random.nextInt(SIZE),
							random.nextInt(SIZE));
				}
				final int changes = 1 + random.nextInt(3);
				for (int change = 0; change < changes; change++) {
					if (built.isEmpty() || (random.nextInt(3) != 0)) {
						final int[] pixels = new int[16];
						Arrays.fill(pixels, 0xFFFF0000);
						built.add(grid.blitRemovablePathingOverlayTexture((random.nextInt(SIZE) * 32f) + 16f,
								(random.nextInt(SIZE) * 32f) + 16f, 0, new ArgbImage(4, 4, pixels)));
					}
					else {
						built.remove(random.nextInt(built.size())).remove();
					}
				}
				final int goalX = random.nextInt(SIZE);
				final int goalY = random.nextInt(SIZE);
				final int startX = random.nextInt(SIZE);
				final int startY = random.nextInt(SIZE);
				final int keptPops = corridor(grid, kept, goalX, goalY, startX, startY);
				final List<Double> keptClusters = corridorPoints(kept);
				final RegionGraph fresh = new RegionGraph(grid, MovementType.FOOT, 16f, false);
				final int freshPops = corridor(grid, fresh, goalX, goalY, startX, startY);
				assertEquals(freshPops, keptPops, "regions settled, seed " + seed + " round " + round);
				if (freshPops >= 0) {
					assertEquals(corridorPoints(fresh), keptClusters, "chain, seed " + seed + " round " + round);
				}
			}
		}
	}

	/** A loading map makes all of it; searches before and after changes of the ground must not be able to tell. */
	@Test
	void aGraphMadeAheadFindsTheSameChainsAtTheSameCost() throws IOException {
		final Random random = new Random(17);
		int chains = 0;
		for (int seed = 0; seed < 20; seed++) {
			final short[] pathing = new short[SIZE * SIZE];
			for (int i = 0; i < pathing.length; i++) {
				if (random.nextDouble() < 0.1) {
					pathing[i] = WALL;
				}
			}
			final PathingGrid grid = grid(pathing);
			final float collision = (seed % 2) == 0 ? 16f : 32f;
			final RegionGraph asked = new RegionGraph(grid, MovementType.FOOT, collision, (seed % 2) == 1);
			final RegionGraph ahead = new RegionGraph(grid, MovementType.FOOT, collision, (seed % 2) == 1);
			ahead.makeAll(grid);
			for (int round = 0; round < 20; round++) {
				final int goalX = random.nextInt(SIZE);
				final int goalY = random.nextInt(SIZE);
				final int startX = random.nextInt(SIZE);
				final int startY = random.nextInt(SIZE);
				final int pops = corridor(grid, asked, goalX, goalY, startX, startY);
				final String where = "seed " + seed + " round " + round;
				assertEquals(pops, corridor(grid, ahead, goalX, goalY, startX, startY), "regions settled, " + where);
				assertEquals(asked.outcome, ahead.outcome, where);
				if (pops >= 0) {
					chains++;
					assertEquals(corridorPoints(asked), corridorPoints(ahead), "chain, " + where);
				}
				final int[] pixels = new int[36];
				Arrays.fill(pixels, 0xFFFF0000);
				final RemovablePathingMapInstance building = grid.blitRemovablePathingOverlayTexture(
						(random.nextInt(SIZE) * 32f) + 16f, (random.nextInt(SIZE) * 32f) + 16f, 0,
						new ArgbImage(6, 6, pixels));
				if (random.nextBoolean()) {
					building.remove();
				}
			}
		}
		assertTrue(chains > 60, "chains: " + chains);
	}

	private static CPathfindingProcessor.SharedGraph.Heap heap(final long max, final long used) {
		return new CPathfindingProcessor.SharedGraph.Heap() {
			@Override
			public long max() {
				return max;
			}

			@Override
			public long used() {
				return used;
			}
		};
	}

	@Test
	void theLoadingMapLeavesTheGraphToTheSearchesWhenAThirdOfTheHeapWouldNotStayFree() throws IOException {
		final PathingGrid grid = grid(wallWithGap(80, 20, 22));
		final CPathfindingProcessor.SharedGraph graph = new CPathfindingProcessor.SharedGraph();
		graph.useHeap(heap(300_000_000, 200_000_000));
		graph.prewarmParts(grid, MovementType.FOOT, 16f);
		assertTrue(graph.regionGraph(grid, MovementType.FOOT, 16f, true).clustersToMake() > 0);
	}

	@Test
	void theLoadingMapMakesAllOfTheGraphOfAUnitSize() throws IOException {
		final PathingGrid grid = grid(wallWithGap(80, 20, 22));
		final CPathfindingProcessor.SharedGraph graph = new CPathfindingProcessor.SharedGraph();
		graph.useHeap(heap(300_000_000, 190_000_000));
		graph.prewarmParts(grid, MovementType.FOOT, 16f);
		assertEquals(0, graph.regionGraph(grid, MovementType.FOOT, 16f, true).clustersToMake());
		assertEquals(441, new RegionGraph(grid, MovementType.FOOT, 16f, true).clustersToMake());
	}

	@Test
	void noChainWhenTheStartAndTheGoalAreInOneRegionOrOneIsClosed() throws IOException {
		final PathingGrid grid = grid(wallWithGap(80, 20, 22));
		final RegionGraph graph = new RegionGraph(grid, MovementType.FOOT, 16f, false);
		assertEquals(-1, corridor(grid, graph, 10, 10, 12, 11));
		assertEquals(-1, corridor(grid, graph, 80, 100, 20, 100));
		assertEquals(-1, corridor(grid, graph, 20, 100, 80, 100));
	}

	@Test
	void noChainToAGoalInAnotherPartOfTheMap() throws IOException {
		final short[] pathing = new short[SIZE * SIZE];
		for (int i = 0; i < SIZE; i++) {
			pathing[(i * SIZE) + 80] = WALL;
		}
		final PathingGrid grid = grid(pathing);
		final RegionGraph graph = new RegionGraph(grid, MovementType.FOOT, 16f, false);
		assertEquals(-1, corridor(grid, graph, 140, 100, 20, 100));
	}
}
