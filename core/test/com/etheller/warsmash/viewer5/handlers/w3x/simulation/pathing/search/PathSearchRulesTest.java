package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWayGates;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.neutral.CAbilityWayGate;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.WayGateEdges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.WayGateSearchTest;

/** The rules of both stages one by one, on small maps. */
class PathSearchRulesTest {
	private static final int MOVE = PathSearchConstants.LONG_LIMIT_MOVE;
	private static final int LOCAL = PathSearchConstants.LOCAL_LIMIT;

	private static LongSearch longSearch(final PathingGrid grid, final boolean wide, final int startX,
			final int startY, final int goalX, final int goalY, final int limit) {
		final LongSearch search = new LongSearch();
		search.search(new TerrainSquares(grid, MovementType.FOOT, wide), startX, startY, goalX, goalY, limit, null);
		return search;
	}

	private static String places(final LongSearch search) {
		final StringBuilder places = new StringBuilder();
		for (int i = 0; i < search.getWayLength(); i++) {
			places.append(search.getPlaceX(i)).append(',').append(search.getPlaceY(i)).append(' ');
		}
		return places.toString().trim();
	}

	private static String cells(final LocalSearch search) {
		final StringBuilder cells = new StringBuilder();
		for (int i = 0; i < search.getWayLength(); i++) {
			cells.append(search.getWayX(i)).append(',').append(search.getWayY(i)).append(' ');
		}
		return cells.toString().trim();
	}

	private static UnitField field(final PathingGrid grid, final float radius) {
		final UnitField field = new UnitField();
		field.set(grid, null, MovementType.FOOT, radius, null, null, 0);
		return field;
	}

	private static LocalSearch localSearch(final PathingGrid grid, final float radius, final int startX,
			final int startY, final int goalX, final int goalY) {
		final LocalSearch search = new LocalSearch();
		search.search(field(grid, radius), grid.getWidth(), grid.getHeight(), startX, startY, goalX, goalY, LOCAL);
		return search;
	}

	private static PathingGrid openMap(final int cells) {
		return SearchMaps.grid(cells, cells, new short[cells * cells]);
	}

	@Test
	void footprintsOfUnits() {
		final float[] radii = { 15, 16, 31, 32, 47, 48, 72 };
		final int[] cells = { 1, 2, 2, 3, 3, 4, 4 };
		final int[] first = { 1, 0, 0, 0, 0, -1, -1 };
		final int cell = openMap(8).getCellX(40f);
		for (int i = 0; i < radii.length; i++) {
			assertEquals(cells[i], PathFootprint.cells(radii[i]), "radius " + radii[i]);
			assertEquals(first[i], PathFootprint.firstCell(cell, PathFootprint.cells(radii[i])), "radius " + radii[i]);
		}
		assertFalse(PathFootprint.isWide(31));
		assertTrue(PathFootprint.isWide(32));
	}

	@Test
	void costsOfTheLongSearch() {
		assertEquals(24, LongSearch.measure(1, 0));
		assertEquals(33, LongSearch.measure(1, 1));
		assertEquals(53, LongSearch.measure(2, 1));
		assertEquals(53, LongSearch.measure(-1, 2));
	}

	@Test
	void estimateOfTheLocalSearch() {
		assertEquals(15, LocalSearch.estimate(1, 0));
		assertEquals(20, LocalSearch.estimate(1, 1));
		assertEquals(48, LocalSearch.estimate(3, 1));
		assertEquals(150, LocalSearch.estimate(10, 2));
		assertEquals(48, LocalSearch.estimate(-1, -3));
	}

	@Test
	void ofEqualCostsTheNewestIsTakenFirst() {
		final OpenList list = new OpenList();
		list.clear(8);
		for (int i = 0; i < 5; i++) {
			list.forget(i);
		}
		list.put(0, 10);
		list.put(1, 10);
		list.put(2, 10);
		assertEquals(2, list.take());
		list.put(3, 9);
		list.put(4, 11);
		list.put(4, 10);
		assertEquals(3, list.take());
		assertEquals(4, list.take());
		assertEquals(1, list.take());
		assertEquals(0, list.take());
		assertTrue(list.isEmpty());
	}

	@Test
	void openSquaresAreJoinedInFours() {
		final short[] pathing = new short[32 * 32];
		pathing[(17 * 32) + 3] = SearchMaps.WALL;
		final PathingGrid grid = SearchMaps.grid(32, 32, pathing);
		final TerrainSquares squares = new TerrainSquares(grid, MovementType.FOOT, false);
		assertEquals(0, squares.getNode(7, 7));
		assertEquals(8, squares.getNodeSize(0));
		assertFalse(squares.isOpen(1, 8));
		assertEquals(1, squares.getNodeSize(squares.getNode(0, 8)));
		assertEquals(2, squares.getNodeSize(squares.getNode(3, 9)));
		assertEquals(4, squares.getNodeSize(squares.getNode(7, 8)));
		assertEquals((12 * 16) + 4, squares.getNode(7, 15));

		grid.setTerrainFlag(3 * 32f, 17 * 32f, (short) PathingFlags.UNWALKABLE, false);
		grid.setTerrainFlag(3 * 32f, 3 * 32f, (short) PathingFlags.UNWALKABLE, true);
		squares.refresh();
		assertEquals(8, squares.getNodeSize(squares.getNode(1, 8)));
		assertFalse(squares.isOpen(1, 1));
	}

	@Test
	void aWideUnitNeedsTwoByTwoSquares() {
		final PathingGrid grid = SearchMaps.drawnSquares(
				"######",
				"#....#",
				"#....#",
				"#.##.#",
				"#....#",
				"######");
		assertTrue(longSearch(grid, false, 1, 1, 4, 4, MOVE).isReached());
		assertEquals("1,3", places(longSearch(grid, true, 1, 3, 1, 3, MOVE)));
		assertTrue(longSearch(grid, true, 1, 3, 3, 3, MOVE).isReached());
		assertFalse(longSearch(grid, true, 1, 3, 1, 1, MOVE).isReached());
	}

	@Test
	void aDiagonalOfTheLongSearchNeedsBothSides() {
		assertEquals("0,0 1,0 1,1", places(longSearch(SearchMaps.drawnSquares("#.", ".."), false, 0, 0, 1, 1, MOVE)));
		assertEquals("0,0 0,1 1,1", places(longSearch(SearchMaps.drawnSquares("..", ".#"), false, 0, 0, 1, 1, MOVE)));
		// four open squares in the middle, which are no node of their own
		final PathingGrid both = SearchMaps.drawnSquares("####", "#..#", "#..#", "####");
		final LongSearch diagonal = longSearch(both, false, 1, 1, 2, 2, MOVE);
		assertEquals("1,1 2,2", places(diagonal));
		assertEquals(33, diagonal.getCost());
	}

	@Test
	void theWayGoesThroughTheFirstSquareEntered() {
		// a big square is entered once and left from the place it was entered through
		final short[] pathing = new short[48 * 16];
		SearchMaps.fill(pathing, 48, 16, 16, 0, 2, 14, SearchMaps.WALL);
		final LongSearch search = longSearch(SearchMaps.grid(48, 16, pathing), false, 0, 0, 23, 0, MOVE);
		assertTrue(search.isReached());
		int cost = 0;
		for (int i = 1; i < search.getWayLength(); i++) {
			cost += LongSearch.measure(search.getPlaceX(i) - search.getPlaceX(i - 1),
					search.getPlaceY(i) - search.getPlaceY(i - 1));
		}
		assertEquals(cost, search.getCost());
		assertTrue(places(search).contains("8,7"), places(search));
	}

	@Test
	void pointsOfTheLongWay() {
		final PathingGrid grid = SearchMaps.drawnSquares(
				"....#...",
				"..#.#...",
				"..#.....",
				"..#.####");
		final TwoStageSearch search = new TwoStageSearch(grid);
		search.findLongWay(MovementType.FOOT, 16f, 10f, 20f, 500f, 250f, MOVE, null);
		assertTrue(search.getLongSearch().isReached());
		final SearchPath way = search.getLongWay();
		assertEquals(10f, way.getX(0));
		assertEquals(20f, way.getY(0));
		assertEquals(500f, way.getX(way.size() - 1));
		assertEquals(250f, way.getY(way.size() - 1));
		assertTrue(way.size() > 2);
		for (int i = 1; i < (way.size() - 1); i++) {
			assertEquals(48f, way.getX(i) % 64f);
			assertEquals(48f, way.getY(i) % 64f);
		}
		final short[] pathing = new short[32 * 32];
		SearchMaps.fill(pathing, 32, 32, 14, 0, 2, 20, SearchMaps.WALL);
		final TwoStageSearch wide = new TwoStageSearch(SearchMaps.grid(32, 32, pathing));
		wide.findLongWay(MovementType.FOOT, 32f, 100f, 100f, 900f, 100f, MOVE, null);
		assertTrue(wide.getLongSearch().isReached());
		for (int i = 1; i < (wide.getLongWay().size() - 1); i++) {
			assertEquals((wide.getLongSearch().getPlaceX(i) * 64f) + 80f, wide.getLongWay().getX(i));
			assertEquals((wide.getLongSearch().getPlaceY(i) * 64f) + 80f, wide.getLongWay().getY(i));
		}
	}

	@Test
	void aGoalInTheSameSquareNeedsNoSearch() {
		final LongSearch search = longSearch(SearchMaps.drawnSquares(".#", "#."), false, 0, 1, 0, 1, MOVE);
		assertTrue(search.isReached());
		assertEquals(0, search.getNodesTaken());
	}

	@Test
	void theLongSearchStopsAtItsLimit() {
		final short[] pathing = SearchMaps.maze(new java.util.Random(5), 128);
		final PathingGrid grid = SearchMaps.grid(128, 128, pathing);
		final LongSearch search = longSearch(grid, false, 0, 0, 62, 62, 40);
		assertFalse(search.isReached());
		assertEquals(40, search.getNodesTaken());
		assertTrue(longSearch(grid, false, 0, 0, 62, 62, MOVE).isReached());
	}

	@Test
	void aWayGateIsAStepOfItsOwn() {
		final PathingGrid grid = SearchMaps.drawnSquares(
				"...#...",
				"...#...",
				"...#...");
		final TerrainSquares squares = new TerrainSquares(grid, MovementType.FOOT, false);
		final CWayGates kept = new CWayGates();
		final CAbilityWayGate gate = WayGateSearchTest.add(kept, 96f, 96f, 352f, 96f, 60f);
		final WayGateEdges gates = WayGateEdges.of(kept, grid, MovementType.FOOT, 416f, 160f);
		final LongSearch search = new LongSearch();
		search.search(squares, 0, 0, 6, 2, MOVE, gates);
		assertTrue(search.isReached());
		int through = 0;
		for (int i = 0; i < search.getWayLength(); i++) {
			if (search.isThroughGate(i)) {
				through++;
				assertEquals(5, search.getPlaceX(i));
				assertEquals(1, search.getPlaceY(i));
			}
		}
		assertEquals(1, through);
		gate.setGateEnabled(false);
		assertNull(WayGateEdges.of(kept, grid, MovementType.FOOT, 416f, 160f));
		search.search(squares, 0, 0, 6, 2, MOVE, null);
		assertFalse(search.isReached());
	}

	@Test
	void aWayGateIsEnteredFromAnySquareOfItsArea() {
		final PathingGrid grid = SearchMaps.drawnSquares(
				"........#...",
				"........#...",
				"........#...",
				"........#...");
		final CWayGates kept = new CWayGates();
		// 256 wide and high round the middle of the left part: squares 2 to 5, all four rows
		WayGateSearchTest.add(kept, 256f, 128f, 656f, 48f, 254f);
		for (final boolean wide : new boolean[] { false, true }) {
			final WayGateEdges gates = WayGateEdges.of(kept, grid, MovementType.FOOT, 672f, 160f);
			assertEquals(4, gates.getMinCellX(0));
			assertEquals(11, gates.getMaxCellX(0));
			assertEquals(20, gates.getToCellX(0));
			final LongSearch search = new LongSearch();
			search.search(new TerrainSquares(grid, MovementType.FOOT, wide), 0, 0, 10, 2, MOVE, gates);
			assertTrue(search.isReached());
			int through = 0;
			while (!search.isThroughGate(through)) {
				through++;
			}
			assertEquals(wide ? 9 : 10, search.getPlaceX(through));
		}
	}

	@Test
	void theFirstOfTwoEquallyNearSquaresReplacesAClosedGoal() {
		// 3,3 is closed; 2,3 and 4,3 lie one square from it, and from 3,1 the search goes both ways
		final PathingGrid fork = SearchMaps.drawnSquares(
				"#######",
				"#..#..#",
				"#.###.#",
				"#.....#",
				"#######");
		final LongSearch search = longSearch(fork, false, 3, 1, 3, 3, MOVE);
		assertFalse(search.isReached());
		assertEquals(firstTaken(fork, 3, 1, 3, 3), places(search).substring(places(search).lastIndexOf(' ') + 1));
	}

	/** Which of the two ends of the fork is looked at first, seen by letting the search take one node more each time. */
	private static String firstTaken(final PathingGrid grid, final int startX, final int startY, final int goalX,
			final int goalY) {
		for (int limit = 1; limit < 40; limit++) {
			final LongSearch search = longSearch(grid, false, startX, startY, goalX, goalY, limit);
			final int last = search.getWayLength() - 1;
			if ((search.getPlaceY(last) == goalY) && (Math.abs(search.getPlaceX(last) - goalX) == 1)) {
				return search.getPlaceX(last) + "," + search.getPlaceY(last);
			}
		}
		return null;
	}

	@Test
	void aUnitWalksToTheReplacedGoalOnceAndStays() {
		final PathingGrid grid = SearchMaps.drawnSquares(
				"#######",
				"#..#..#",
				"#.###.#",
				"#.....#",
				"#######");
		final TwoStageSearch search = new TwoStageSearch(grid);
		final UnitField field = field(grid, 16f);
		search.findWay(field, MovementType.FOOT, 16f, 3.5f * 64f, 1.5f * 64f, 3.5f * 64f, 3.5f * 64f, MOVE);
		assertFalse(search.isReached());
		final SearchPath way = search.getWay();
		assertTrue(way.size() > 1);
		final float endX = way.getX(way.size() - 1);
		final float endY = way.getY(way.size() - 1);
		assertTrue((endX == ((2 * 64f) + 48f)) || (endX == ((4 * 64f) + 48f)), "ends at " + endX);
		assertEquals((3 * 64f) + 48f, endY);
		search.findWay(field, MovementType.FOOT, 16f, endX, endY, 3.5f * 64f, 3.5f * 64f, MOVE);
		assertFalse(search.isReached());
		assertEquals(1, search.getWay().size());
	}

	@Test
	void aUnitAlreadyNearestDoesNotMove() {
		final PathingGrid grid = SearchMaps.drawnSquares("...#.", "...#.", "...#.");
		final TwoStageSearch search = new TwoStageSearch(grid);
		search.findWay(field(grid, 16f), MovementType.FOOT, 16f, 170f, 110f, 280f, 110f, MOVE);
		assertFalse(search.isReached());
		assertEquals(1, search.getWay().size());
		assertEquals(170f, search.getWay().getX(0));
	}

	/**
	 * Round a closed square both ways cost the same. The neighbour put in later is looked at first, so the other one's
	 * next square is the newer: each further corner turns the choice round.
	 */
	@Test
	void equalWaysAreChosenByTheOrderOfTheNeighbours() {
		final PathingGrid round = SearchMaps.drawnSquares(
				"#####",
				"#...#",
				"#.#.#",
				"#...#",
				"#####");
		// south, east, north, west: from the middle of a side west comes after east and north after south
		assertEquals("2,1 1,1 1,2 1,3 2,3", places(longSearch(round, false, 2, 1, 2, 3, MOVE)));
		assertEquals("2,3 1,3 1,2 1,1 2,1", places(longSearch(round, false, 2, 3, 2, 1, MOVE)));
		assertEquals("1,2 1,3 2,3 3,3 3,2", places(longSearch(round, false, 1, 2, 3, 2, MOVE)));
		// from the corners south comes before east, east before north and north before west
		assertEquals("1,3 1,2 1,1 2,1 3,1", places(longSearch(round, false, 1, 3, 3, 1, MOVE)));
		assertEquals("1,1 2,1 3,1 3,2 3,3", places(longSearch(round, false, 1, 1, 3, 3, MOVE)));
		assertEquals("3,1 3,2 3,3 2,3 1,3", places(longSearch(round, false, 3, 1, 1, 3, MOVE)));
	}

	@Test
	void aLocalDiagonalNeedsTheSweptCorner() {
		assertEquals("1,0 2,0 2,1", cells(localSearch(SearchMaps.drawn("...", ".#.", "..."), 15f, 1, 0, 2, 1)));
		// both side cells open: one diagonal step
		assertEquals("0,0 1,1", cells(localSearch(openMap(4), 15f, 0, 0, 1, 1)));
		// two by two cells: from cells 2-3 to 3-4 the footprint sweeps over 2,4 and 4,2
		final short[] pathing = new short[8 * 8];
		pathing[(2 * 8) + 4] = SearchMaps.WALL;
		final LocalSearch wide = localSearch(SearchMaps.grid(8, 8, pathing), 16f, 3, 3, 4, 4);
		assertEquals("3,3 3,4 4,4", cells(wide));
	}

	@Test
	void theLocalSearchStopsAtItsLimitAndEndsNearest() {
		final int size = 128;
		final short[] pathing = new short[size * size];
		SearchMaps.fill(pathing, size, size, 60, 60, 9, 9, SearchMaps.WALL);
		SearchMaps.fill(pathing, size, size, 62, 62, 5, 5, (short) 0);
		final LocalSearch search = localSearch(SearchMaps.grid(size, size, pathing), 15f, 40, 64, 64, 64);
		assertFalse(search.isReached());
		assertEquals(LOCAL, search.getNodesTaken());
		assertEquals("59,64", search.getWayX(search.getWayLength() - 1) + "," + search.getWayY(search.getWayLength() - 1));
	}

	@Test
	void aGoalRingedByUnits() {
		final PathingGrid grid = openMap(128);
		final CWorldCollision collision = SearchMaps.collision(grid);
		final float startX = 1008f;
		final float startY = 2000f;
		final float goalX = startX + 1000f;
		for (int i = -3; i <= 3; i++) {
			for (int j = -3; j <= 3; j++) {
				if (Math.max(Math.abs(i), Math.abs(j)) == 3) {
					collision.addUnit(SearchMaps.unit(goalX + (i * 32f), startY + (j * 32f), 16f));
				}
			}
		}
		final CUnit walker = SearchMaps.unit(startX, startY, 16f);
		collision.addUnit(walker);
		final UnitField field = new UnitField();
		field.set(grid, collision, MovementType.FOOT, 16f, walker, null, 100);
		final TwoStageSearch search = new TwoStageSearch(grid);
		search.findWay(field, MovementType.FOOT, 16f, startX, startY, goalX, startY, MOVE);
		assertTrue(search.getLongSearch().isReached());
		assertFalse(search.isReached());
		assertTrue(search.getMostLocalNodes() <= LOCAL);
		final SearchPath way = search.getWay();
		final float gap = goalX - way.getX(way.size() - 1);
		assertTrue((gap > (3 * 32f)) && (gap <= (6 * 32f)), "ends " + gap + " before the goal");
		assertTrue(Math.abs(way.getY(way.size() - 1) - startY) <= (3 * 32f));
	}

	@Test
	void aSearchForAUnitEndsWhenItIsTouched() {
		final PathingGrid grid = openMap(64);
		final CWorldCollision collision = SearchMaps.collision(grid);
		final CUnit walker = SearchMaps.unit(336f, 1008f, 16f);
		final CUnit target = SearchMaps.unit(1008f, 1008f, 48f);
		collision.addUnit(walker);
		collision.addUnit(target);
		final UnitField field = new UnitField();
		field.set(grid, collision, MovementType.FOOT, 16f, walker, target, 100);
		final TwoStageSearch search = new TwoStageSearch(grid);
		search.findWay(field, MovementType.FOOT, 16f, 336f, 1008f, 1008f, 1008f, MOVE);
		assertTrue(search.isReached());
		assertTrue(search.getLocalSearch().isAtTarget());
		// the target takes up cells 29-32, the walker its own and the one below it: 29 touches first
		assertEquals((29 * 32f) + 16f, search.getWay().getX(search.getWay().size() - 1));
	}

	@Test
	void localPointsAreCellCentresWithExactEnds() {
		final PathingGrid grid = SearchMaps.drawn("......", ".####.", ".####.", "......");
		final TwoStageSearch search = new TwoStageSearch(grid);
		search.findLocalWay(field(grid, 15f), 40f, 20f, 50f, 120f);
		final SearchPath way = search.getLocalWay();
		assertEquals(40f, way.getX(0));
		assertEquals(20f, way.getY(0));
		assertEquals(50f, way.getX(way.size() - 1));
		assertEquals(120f, way.getY(way.size() - 1));
		for (int i = 1; i < (way.size() - 1); i++) {
			assertEquals(16f, way.getX(i) % 32f);
			assertEquals(16f, way.getY(i) % 32f);
		}
	}

	/** Units of an even number of cells as well, which stand on the corner of four cells. */
	@Test
	void theLocalWayStartsInTheCellOfTheUnitForEverySize() {
		final short[] pathing = new short[32 * 32];
		SearchMaps.fill(pathing, 32, 32, 14, 0, 2, 20, SearchMaps.WALL);
		final PathingGrid grid = SearchMaps.grid(32, 32, pathing);
		for (final float radius : new float[] { 8, 16, 32, 48 }) {
			final TwoStageSearch search = new TwoStageSearch(grid);
			search.findLocalWay(field(grid, radius), 193f, 223f, 800f, 200f);
			assertTrue(search.getLocalSearch().isReached());
			assertEquals("6,6", search.getLocalSearch().getWayX(0) + "," + search.getLocalSearch().getWayY(0));
			final SearchPath way = search.getLocalWay();
			for (int i = 1; i < (way.size() - 1); i++) {
				assertEquals(16f, way.getX(i) % 32f);
				assertEquals(16f, way.getY(i) % 32f);
			}
		}
	}

	@Test
	void pointsBeforeTheFarthestInLineAreLeftOut() {
		final PathingGrid grid = SearchMaps.drawn(
				"..........",
				".....#....",
				".....#....",
				".....#....",
				"..........");
		final UnitField field = field(grid, 15f);
		final TwoStageSearch search = new TwoStageSearch(grid);
		search.findLocalWay(field, 16f, 48f, 304f, 80f);
		final SearchPath way = search.getLocalWay();
		assertTrue(way.size() > 5);
		final int farthest = WayStraightener.farthestInLine(grid, field, 16f, 48f, way, 1);
		assertTrue(farthest > 1);
		assertTrue(farthest < (way.size() - 1));
		assertTrue(WayStraightener.isLineFree(grid, field, 16f, 48f, way.getX(farthest), way.getY(farthest)));
		for (int i = farthest + 1; i < way.size(); i++) {
			assertFalse(WayStraightener.isLineFree(grid, field, 16f, 48f, way.getX(i), way.getY(i)));
		}
	}
}
