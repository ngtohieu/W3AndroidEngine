package com.etheller.warsmash.viewer5.handlers.w3x.simulation.region;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.OwnTime;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;

class CRegionManagerTest {
	private static final int SIZE = 64;

	private static CRegionManager manager() throws IOException {
		return manager(SIZE);
	}

	private static CRegionManager manager(final int size) throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = size;
		wpm.getSize()[1] = size;
		wpm.setPathing(new short[size * size]);
		final float extent = size * 32f;
		return new CRegionManager(new Rectangle(0, 0, extent, extent), new PathingGrid(wpm, new float[] { 0, 0 }));
	}

	private static Rectangle rect(final Random random) {
		return new Rectangle(random.nextInt(SIZE - 1) * 32f, random.nextInt(SIZE - 1) * 32f, random.nextInt(30) * 32f,
				random.nextInt(30) * 32f);
	}

	private static float center(final int cell) {
		return (cell * 32f) + 16f;
	}

	/** Cells share their lists; each must still hold the regions it was given, in the order it was given them. */
	@Test
	@SuppressWarnings("unchecked")
	void cellsHoldTheirOwnRegionsInOrder() throws IOException {
		final CRegionManager manager = manager();
		final List<CRegion>[][] expected = new List[SIZE][SIZE];
		final CRegion[] regions = new CRegion[8];
		for (int i = 0; i < regions.length; i++) {
			regions[i] = new CRegion();
		}
		for (final List<CRegion>[] row : expected) {
			for (int x = 0; x < SIZE; x++) {
				row[x] = new ArrayList<>();
			}
		}
		final Random random = new Random(5);
		for (int step = 0; step < 600; step++) {
			final CRegion region = regions[random.nextInt(regions.length)];
			final Rectangle rect = rect(random);
			final boolean add = random.nextInt(3) > 0;
			final boolean oneCell = random.nextBoolean();
			final int x0 = (int) (rect.x / 32f);
			final int y0 = (int) (rect.y / 32f);
			final int x1 = oneCell ? x0 : Math.min(SIZE - 1, (int) ((rect.x + rect.width) / 32f));
			final int y1 = oneCell ? y0 : Math.min(SIZE - 1, (int) ((rect.y + rect.height) / 32f));
			if (oneCell) {
				if (add) {
					manager.addComplexRegionCell(region, center(x0), center(y0), new Rectangle(rect));
				}
				else {
					manager.clearComplexRegionCell(region, center(x0), center(y0), new Rectangle(rect));
				}
			}
			else if (add) {
				manager.addComplexRegionCells(region, rect);
			}
			else {
				manager.removeComplexRegionCells(region, rect);
			}
			for (int y = y0; y <= y1; y++) {
				for (int x = x0; x <= x1; x++) {
					if (!add) {
						expected[y][x].remove(region);
					}
					else if (!expected[y][x].contains(region)) {
						expected[y][x].add(region);
					}
				}
			}
			if ((step % 20) == 0) {
				assertEquals(expected, manager);
			}
		}
		assertEquals(expected, manager);
	}

	private static void assertEquals(final List<CRegion>[][] expected, final CRegionManager manager) {
		final List<CRegion>[][] cells = cells(manager);
		for (int y = 0; y < SIZE; y++) {
			for (int x = 0; x < SIZE; x++) {
				final List<CRegion> cell = cells[y] == null ? null : cells[y][x];
				org.junit.jupiter.api.Assertions.assertEquals(expected[y][x],
						cell == null ? Collections.emptyList() : cell);
			}
		}
	}

	@SuppressWarnings("unchecked")
	private static List<CRegion>[][] cells(final CRegionManager manager) {
		try {
			final Field field = CRegionManager.class.getDeclaredField("cellRegions");
			field.setAccessible(true);
			return (List<CRegion>[][]) field.get(manager);
		}
		catch (final ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	@Test
	void theCellsOfARegionShareOneList() throws IOException {
		final CRegionManager manager = manager();
		manager.addComplexRegionCells(new CRegion(), new Rectangle(0, 0, 40 * 32f, 40 * 32f));
		final Set<Object> lists = Collections.newSetFromMap(new IdentityHashMap<>());
		for (final List<CRegion>[] row : cells(manager)) {
			if (row != null) {
				for (final List<CRegion> cell : row) {
					if (cell != null) {
						lists.add(cell);
					}
				}
			}
		}
		org.junit.jupiter.api.Assertions.assertEquals(1, lists.size());
	}

	@Test
	void boundsShrinkToTheCellsThatAreLeft() throws IOException {
		final CRegionManager manager = manager();
		final Random random = new Random(3);
		for (int round = 0; round < 400; round++) {
			final CRegion region = new CRegion();
			int minX = SIZE;
			int minY = SIZE;
			int maxX = -1;
			int maxY = -1;
			for (int i = random.nextInt(5); i > 0; i--) {
				final int x = random.nextInt(SIZE);
				final int y = random.nextInt(SIZE);
				manager.addComplexRegionCell(region, center(x), center(y), new Rectangle());
				minX = Math.min(minX, x);
				minY = Math.min(minY, y);
				maxX = Math.max(maxX, x);
				maxY = Math.max(maxY, y);
			}
			final Rectangle bounds = new Rectangle(3, 5, (SIZE * 32f) - 10, (SIZE * 32f) - 10);
			manager.computeNewMinimumComplexRegionBounds(region, bounds);
			org.junit.jupiter.api.Assertions.assertEquals(maxX < 0 ? new Rectangle(3, 5, 0, 0)
					: new Rectangle(minX * 32f, minY * 32f, ((maxX - minX) * 32f) + 31, ((maxY - minY) * 32f) + 31), bounds);
		}
	}

	/** A script takes the border out of a region of the whole map cell by cell. */
	@Test
	void clearingCellsAtTheEdgeOfAHugeRegionLooksOnlyAtTheEdge() throws IOException {
		final int size = 1024;
		final CRegionManager manager = manager(size);
		final CRegion region = region(manager, new Rectangle(0, 0, (size * 32f) - 1, (size * 32f) - 1));
		final long start = OwnTime.nanos();
		for (int y = 0; y < 6; y++) {
			for (int x = 0; x < size; x++) {
				region.clearCell(center(x), center(y), manager);
			}
		}
		org.junit.jupiter.api.Assertions.assertTrue((OwnTime.nanos() - start) < 3_000_000_000L);
		org.junit.jupiter.api.Assertions.assertFalse(region.contains(center(0), center(5), manager));
		org.junit.jupiter.api.Assertions.assertTrue(region.contains(center(0), center(6), manager));
	}

	private static final float EDGE = SIZE * 32f;

	private static CRegion region(final CRegionManager manager, final Rectangle... rects) {
		final CRegion region = new CRegion();
		for (final Rectangle rect : rects) {
			region.addRect(rect, manager);
		}
		return region;
	}

	/** The cells the region has, as "x,y", with the walk over the regions of a point agreeing with the region itself. */
	private static Set<String> cellsOf(final CRegion region, final CRegionManager manager) {
		final Set<String> cells = new TreeSet<>();
		for (int y = -3; y < (SIZE + 3); y++) {
			for (int x = -3; x < (SIZE + 3); x++) {
				final boolean contains = region.contains(center(x), center(y), manager);
				final List<CRegion> found = regionsAt(manager, center(x), center(y));
				org.junit.jupiter.api.Assertions.assertEquals(contains, found.contains(region), x + "," + y);
				if (contains) {
					cells.add(x + "," + y);
				}
			}
		}
		return cells;
	}

	private static List<CRegion> regionsAt(final CRegionManager manager, final float x, final float y) {
		final List<CRegion> found = new ArrayList<>();
		manager.checkRegionsAt(x, y, region -> {
			found.add(region);
			return false;
		});
		return found;
	}

	private static Set<String> cellRange(final int minX, final int minY, final int maxX, final int maxY) {
		final Set<String> cells = new TreeSet<>();
		for (int y = minY; y <= maxY; y++) {
			for (int x = minX; x <= maxX; x++) {
				cells.add(x + "," + y);
			}
		}
		return cells;
	}

	private static void assertCells(final Set<String> expected, final CRegion region, final CRegionManager manager) {
		org.junit.jupiter.api.Assertions.assertEquals(expected, cellsOf(region, manager));
	}

	@Test
	void aPointOutsideTheMapIsInNoRegion() throws IOException {
		final Rectangle all = new Rectangle(0, 0, EDGE, EDGE);
		for (final boolean complex : new boolean[] { false, true }) {
			final CRegionManager manager = manager();
			final CRegion region = complex ? region(manager, all, new Rectangle(0, 0, 64, 64)) : region(manager, all);
			org.junit.jupiter.api.Assertions.assertEquals(complex, region.isComplexRegion());
			final float middle = center(SIZE / 2);
			final float[][] outside = { { -1, middle }, { center(-1), middle }, { EDGE, middle },
					{ center(SIZE), middle }, { middle, -1 }, { middle, center(-1) }, { middle, EDGE },
					{ middle, center(SIZE) }, { -5000, -5000 }, { 9000, 9000 } };
			for (final float[] point : outside) {
				final String at = complex + " " + point[0] + "," + point[1];
				assertFalse(region.contains(point[0], point[1], manager), at);
				assertTrue(regionsAt(manager, point[0], point[1]).isEmpty(), at);
			}
			assertCells(cellRange(0, 0, SIZE - 1, SIZE - 1), region, manager);
		}
	}

	@Test
	void aRectangleEndingOnTheEdgeTakesTheLastCell() throws IOException {
		final Rectangle corner = new Rectangle(EDGE - 32, EDGE - 32, 32, 32);
		final Set<String> last = cellRange(SIZE - 1, SIZE - 1, SIZE - 1, SIZE - 1);
		final CRegionManager manager = manager();
		assertCells(last, region(manager, corner), manager);
		assertCells(last, region(manager, corner, corner), manager);
	}

	@Test
	void aRectangleReachingOverTheEdgeIsCutToTheMap() throws IOException {
		final CRegionManager manager = manager();
		assertCells(cellRange(0, 0, 1, SIZE - 1), region(manager, new Rectangle(-500, -500, 540, 4000)), manager);
	}

	private static List<Rectangle> rectanglesWithoutCells() {
		return Arrays.asList(new Rectangle(-200, 64, 100, 64), new Rectangle(EDGE, 64, 100, 64),
				new Rectangle(64, -200, 64, 100), new Rectangle(64, EDGE + 40, 64, 100),
				new Rectangle(-300, -300, 100, 100),
				// inverted by more than a cell, on each axis
				new Rectangle(100, 64, -40, 64), new Rectangle(64, 100, 64, -40));
	}

	@Test
	void aRectangleWithoutCellsLeavesAnEmptyRegionUsable() throws IOException {
		for (final Rectangle nothing : rectanglesWithoutCells()) {
			final CRegionManager manager = manager();
			final CRegion region = region(manager, nothing);
			assertCells(Collections.emptySet(), region, manager);
			region.clearRect(nothing, manager);
			region.addRect(new Rectangle(64, 64, 40, 40), manager);
			assertFalse(region.isComplexRegion());
			assertCells(cellRange(2, 2, 3, 3), region, manager);
		}
	}

	@Test
	void aRectangleWithoutCellsLeavesARegionAsItWas() throws IOException {
		final Rectangle first = new Rectangle(0, 0, 100, 100);
		final Rectangle second = new Rectangle(EDGE - 64, 0, 64, 64);
		for (final Rectangle nothing : rectanglesWithoutCells()) {
			final CRegionManager manager = manager();
			final CRegion simple = region(manager, first);
			final CRegion complex = region(manager, first, second);
			final Set<String> complexCells = cellsOf(complex, manager);
			for (final CRegion region : Arrays.asList(simple, complex)) {
				region.addRect(nothing, manager);
				region.clearRect(nothing, manager);
			}
			assertFalse(simple.isComplexRegion());
			assertCells(cellRange(0, 0, 3, 3), simple, manager);
			assertCells(complexCells, complex, manager);
		}
	}

	@Test
	void aRectangleInvertedInsideOneCellTakesThatCell() throws IOException {
		final CRegionManager manager = manager();
		final Rectangle inverted = new Rectangle(90, 90, -10, -10);
		final CRegion region = region(manager, inverted);
		assertCells(cellRange(2, 2, 2, 2), region, manager);
		region.clearRect(inverted, manager);
		assertCells(Collections.emptySet(), region, manager);
	}

	@Test
	void clearingARectangleHalfOutsideTakesTheInsideHalf() throws IOException {
		final CRegionManager manager = manager();
		final CRegion region = region(manager, new Rectangle(0, 0, 100, 100));
		region.clearRect(new Rectangle(-320, 0, 330, 1000), manager);
		assertCells(cellRange(1, 0, 3, 3), region, manager);
		region.clearRect(new Rectangle(-320, -320, 1000, 330), manager);
		assertCells(cellRange(1, 1, 3, 3), region, manager);
	}

	@Test
	void aCellOutsideTheMapIsNeitherAddedNorCleared() throws IOException {
		final float[][] outside = { { -1, 16 }, { 16, -1 }, { EDGE, 16 }, { 16, EDGE } };
		for (final float[] point : outside) {
			final CRegionManager manager = manager();
			final CRegion empty = new CRegion();
			empty.addCell(point[0], point[1], manager);
			assertCells(Collections.emptySet(), empty, manager);
			empty.addRect(new Rectangle(64, 64, 0, 0), manager);
			assertFalse(empty.isComplexRegion());
			assertCells(cellRange(2, 2, 2, 2), empty, manager);

			final Rectangle all = new Rectangle(0, 0, EDGE, EDGE);
			for (final CRegion region : Arrays.asList(region(manager, all), region(manager, all, all))) {
				final boolean complex = region.isComplexRegion();
				region.addCell(point[0], point[1], manager);
				region.clearCell(point[0], point[1], manager);
				org.junit.jupiter.api.Assertions.assertEquals(complex, region.isComplexRegion());
				assertCells(cellRange(0, 0, SIZE - 1, SIZE - 1), region, manager);
			}
		}
	}
}
