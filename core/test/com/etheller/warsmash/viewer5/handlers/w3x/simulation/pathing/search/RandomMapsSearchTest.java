package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;

/** Both stages on a thousand random maps: the ways can be walked, and the same question has the same answer. */
class RandomMapsSearchTest {
	private static final float[] RADII = { 8f, 16f, 31f, 32f, 47f, 48f, 72f };

	@Test
	void waysOnRandomMaps() {
		final Random random = new Random(20261222L);
		int reached = 0;
		int stopped = 0;
		int stayed = 0;
		int withUnits = 0;
		for (int map = 0; map < 1000; map++) {
			final int width = 16 + random.nextInt(60);
			final int height = 16 + random.nextInt(60);
			final short[] pathing = SearchMaps.random(random, width, height);
			final PathingGrid grid = SearchMaps.grid(width, height, pathing);
			final CWorldCollision collision = SearchMaps.collision(grid);
			final float radius = RADII[random.nextInt(RADII.length)];
			// mostly where the unit has room
			final float[] places = { 0, 0, 0, 0 };
			final UnitField empty = new UnitField();
			empty.set(grid, null, MovementType.FOOT, radius, null, null, 0);
			for (int i = 0; i < places.length; i += 2) {
				for (int attempt = 0; attempt < 6; attempt++) {
					places[i] = random.nextFloat() * width * 32f;
					places[i + 1] = random.nextFloat() * height * 32f;
					if (empty.isFree(grid.getCellX(places[i]), grid.getCellY(places[i + 1]))) {
						break;
					}
				}
			}
			final float startX = places[0];
			final float startY = places[1];
			final CUnit walker = SearchMaps.unit(startX, startY, radius);
			final int units = random.nextBoolean() ? random.nextInt(40) : 0;
			for (int i = 0; i < units; i++) {
				collision.addUnit(SearchMaps.unit(random.nextFloat() * ((width * 32f) - 1),
						random.nextFloat() * ((height * 32f) - 1), 16f));
			}
			final UnitField field = new UnitField();
			field.set(grid, collision, MovementType.FOOT, radius, walker, null, 100);
			final float goalX = places[2];
			final float goalY = places[3];
			final TwoStageSearch search = new TwoStageSearch(grid);
			search.findWay(field, MovementType.FOOT, radius, startX, startY, goalX, goalY,
					PathSearchConstants.LONG_LIMIT_MOVE);
			final String name = "map " + map;
			checkLongWay(name, search, grid, PathFootprint.isWide(radius), startX, startY, goalX, goalY);
			checkWay(name, search, grid, field, startX, startY, goalX, goalY);
			final float[] first = points(search.getWay());
			final boolean firstReached = search.isReached();

			// the same search object after another search, and a new one
			search.findWay(field, MovementType.FOOT, radius, goalX, goalY, startX, startY,
					PathSearchConstants.LONG_LIMIT_MOVE);
			search.findWay(field, MovementType.FOOT, radius, startX, startY, goalX, goalY,
					PathSearchConstants.LONG_LIMIT_MOVE);
			assertTrue(Arrays.equals(first, points(search.getWay())), name);
			assertEquals(firstReached, search.isReached(), name);
			final TwoStageSearch other = new TwoStageSearch(grid);
			other.findWay(field, MovementType.FOOT, radius, startX, startY, goalX, goalY,
					PathSearchConstants.LONG_LIMIT_MOVE);
			assertTrue(Arrays.equals(first, points(other.getWay())), name);

			if (firstReached) {
				reached++;
				withUnits += units > 0 ? 1 : 0;
			}
			else if (first.length > 2) {
				stopped++;
			}
			else {
				stayed++;
			}
		}
		assertTrue((reached > 200) && (stopped > 100) && (stayed > 20) && (withUnits > 50),
				reached + " reached, " + stopped + " ended short, " + stayed + " stayed, " + withUnits + " with units");
	}

	private static float[] points(final SearchPath way) {
		final float[] points = new float[way.size() * 2];
		for (int i = 0; i < way.size(); i++) {
			points[i * 2] = way.getX(i);
			points[(i * 2) + 1] = way.getY(i);
		}
		return points;
	}

	/** Compares with a plain flood over the squares: whether there is a way, and which node is nearest. */
	private static void checkLongWay(final String name, final TwoStageSearch both, final PathingGrid grid,
			final boolean wide, final float startX, final float startY, final float goalX, final float goalY) {
		final TerrainSquares squares = both.getSquares(MovementType.FOOT, wide);
		final LongSearch search = both.getLongSearch();
		final int width = squares.getWidth();
		final int height = squares.getHeight();
		final int start = squareAt(grid, startX, startY, squares);
		final int goal = squareAt(grid, goalX, goalY, squares);
		final boolean[] seen = new boolean[width * height];
		final ArrayDeque<Integer> queue = new ArrayDeque<>();
		seen[start] = true;
		queue.add(start);
		while (!queue.isEmpty()) {
			final int at = queue.poll();
			final int x = at % width;
			final int y = at / width;
			for (int i = 0; i < 4; i++) {
				final int nx = x + (i == 0 ? 1 : i == 1 ? -1 : 0);
				final int ny = y + (i == 2 ? 1 : i == 3 ? -1 : 0);
				if (squares.isOpen(nx, ny) && !seen[(ny * width) + nx]) {
					seen[(ny * width) + nx] = true;
					queue.add((ny * width) + nx);
				}
			}
		}
		assertEquals(seen[goal], search.isReached(), name);
		for (int i = 0; i < search.getWayLength(); i++) {
			assertTrue(seen[(search.getPlaceY(i) * width) + search.getPlaceX(i)], name);
			if (i > 0) {
				assertTrue(touch(squares, search.getWayNode(i - 1), search.getWayNode(i)), name);
			}
		}
	}

	private static int squareAt(final PathingGrid grid, final float x, final float y,
			final TerrainSquares squares) {
		return (squares.getSquareY(grid.getCellY(y)) * squares.getWidth()) + squares.getSquareX(grid.getCellX(x));
	}

	private static boolean touch(final TerrainSquares squares, final int one, final int other) {
		final int width = squares.getWidth();
		final int size = squares.getNodeSize(one);
		final int otherSize = squares.getNodeSize(other);
		final int dx = (other % width) - (one % width);
		final int dy = (other / width) - (one / width);
		return (dx <= size) && (dy <= size) && (-dx <= otherSize) && (-dy <= otherSize);
	}

	/** Every point of the way but the start has room for the unit, and so has the line to it, looked at cell by cell. */
	private static void checkWay(final String name, final TwoStageSearch search, final PathingGrid grid,
			final UnitField field, final float startX, final float startY, final float goalX, final float goalY) {
		final SearchPath way = search.getWay();
		assertEquals(startX, way.getX(0), name);
		assertEquals(startY, way.getY(0), name);
		for (int i = 1; i < way.size(); i++) {
			final float dx = way.getX(i) - way.getX(i - 1);
			final float dy = way.getY(i) - way.getY(i - 1);
			final double length = Math.hypot(dx, dy);
			assertTrue(field.isFree(grid.getCellX(way.getX(i)), grid.getCellY(way.getY(i))), name);
			for (double at = 32; at < length; at += 32) {
				final double part = at / length;
				final double x = way.getX(i - 1) + (dx * part);
				final double y = way.getY(i - 1) + (dy * part);
				// a point on the line between cells may count to either; the start may stand where there is no room
				final boolean inStartCell = (Math.floor(x / 32) == Math.floor(startX / 32))
						&& (Math.floor(y / 32) == Math.floor(startY / 32));
				assertTrue(inStartCell || isFree(field, x + 0.01, y + 0.01) || isFree(field, x - 0.01, y + 0.01)
						|| isFree(field, x + 0.01, y - 0.01) || isFree(field, x - 0.01, y - 0.01), name + " point " + i);
			}
		}
		if (search.isReached()) {
			assertEquals(goalX, way.getX(way.size() - 1), name);
			assertEquals(goalY, way.getY(way.size() - 1), name);
		}
		assertTrue(search.getMostLocalNodes() <= PathSearchConstants.LOCAL_LIMIT, name);
		assertTrue(search.getLongSearch().getNodesTaken() <= PathSearchConstants.LONG_LIMIT_MOVE, name);
	}

	private static boolean isFree(final UnitField field, final double x, final double y) {
		return field.isFree((int) Math.floor(x / 32), (int) Math.floor(y / 32));
	}

	/** The local way on its own, before it is straightened: neighbouring cells, no corner cut. */
	@Test
	void localWaysOnRandomMaps() {
		final Random random = new Random(99L);
		int reached = 0;
		for (int map = 0; map < 1000; map++) {
			final int size = 12 + random.nextInt(40);
			final PathingGrid grid = SearchMaps.grid(size, size, SearchMaps.random(random, size, size));
			final UnitField field = new UnitField();
			field.set(grid, null, MovementType.FOOT, RADII[random.nextInt(RADII.length)], null, null, 0);
			final int startX = random.nextInt(size);
			final int startY = random.nextInt(size);
			final LocalSearch search = new LocalSearch();
			search.search(field, size, size, startX, startY, random.nextInt(size), random.nextInt(size),
					PathSearchConstants.LOCAL_LIMIT);
			reached += search.isReached() ? 1 : 0;
			assertEquals(startX, search.getWayX(0));
			assertEquals(startY, search.getWayY(0));
			for (int i = 1; i < search.getWayLength(); i++) {
				final int x = search.getWayX(i);
				final int y = search.getWayY(i);
				final int beforeX = search.getWayX(i - 1);
				final int beforeY = search.getWayY(i - 1);
				assertEquals(1, Math.max(Math.abs(x - beforeX), Math.abs(y - beforeY)), "map " + map);
				assertTrue(field.isFree(x, y), "map " + map);
				if ((x != beforeX) && (y != beforeY)) {
					// the start itself may stand where there is no room, but never beside a step past a corner
					assertTrue(field.isFree(x, beforeY) && field.isFree(beforeX, y), "map " + map);
				}
			}
		}
		assertTrue(reached > 200, "reached " + reached);
	}

	/** Squares brought up to date with every change are the ones made anew. */
	@Test
	void changedSquaresAreLikeNewOnes() {
		final Random random = new Random(7L);
		for (int map = 0; map < 60; map++) {
			final int width = 16 + random.nextInt(50);
			final int height = 16 + random.nextInt(50);
			final PathingGrid grid = SearchMaps.grid(width, height, SearchMaps.random(random, width, height));
			final TerrainSquares narrow = new TerrainSquares(grid, MovementType.FOOT, false);
			final TerrainSquares wide = new TerrainSquares(grid, MovementType.FOOT, true);
			for (int round = 0; round < 6; round++) {
				final int changes = random.nextInt(8) == 0 ? 400 : random.nextInt(20);
				for (int i = 0; i < changes; i++) {
					grid.setTerrainFlag(random.nextInt(width) * 32f, random.nextInt(height) * 32f,
							(short) PathingFlags.UNWALKABLE, random.nextBoolean());
				}
				narrow.refresh();
				wide.refresh();
				compare(new TerrainSquares(grid, MovementType.FOOT, false), narrow);
				compare(new TerrainSquares(grid, MovementType.FOOT, true), wide);
			}
		}
	}

	private static void compare(final TerrainSquares expected, final TerrainSquares actual) {
		for (int y = 0; y < expected.getHeight(); y++) {
			for (int x = 0; x < expected.getWidth(); x++) {
				assertEquals(expected.isOpen(x, y), actual.isOpen(x, y));
				assertEquals(expected.getNode(x, y), actual.getNode(x, y));
			}
		}
	}
}
