package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;

/**
 * Both searches against a plain one written straight from the rules: a list that is gone through for the lowest cost,
 * the last of equal ones, and squares worked out from the cells each time.
 */
class PlainSearchComparisonTest {
	private static final class Node {
		int x;
		int y;
		int size;
		int placeX;
		int placeY;
		int cost;
		Node parent;
	}

	private abstract static class PlainSearch {
		final Map<Integer, Node> nodes = new LinkedHashMap<>();
		final List<Node> open = new ArrayList<>();
		int goalX;
		int goalY;
		int taken;

		abstract int measure(int dx, int dy);

		abstract int estimate(int dx, int dy);

		abstract void neighbours(Node node);

		/** The node a place is part of, or null when there is no room. */
		abstract Node nodeAt(int x, int y);

		void enter(final Node from, final int x, final int y) {
			final Node at = nodeAt(x, y);
			if (at == null) {
				return;
			}
			final int key = (at.y * 1000) + at.x;
			Node node = this.nodes.get(key);
			if (node == null) {
				node = at;
				node.placeX = x;
				node.placeY = y;
				node.cost = Integer.MAX_VALUE;
				this.nodes.put(key, node);
			}
			final int cost = from == null ? 0
					: from.cost + measure(node.placeX - from.placeX, node.placeY - from.placeY);
			if (cost < node.cost) {
				node.cost = cost;
				node.parent = from;
				this.open.remove(node);
				this.open.add(node);
			}
		}

		String search(final int startX, final int startY, final int limit) {
			Node nearest = null;
			long nearestDistance = Long.MAX_VALUE;
			Node end = null;
			while (!this.open.isEmpty() && (this.taken < limit) && (end == null)) {
				Node best = null;
				for (final Node node : this.open) {
					if ((best == null) || (total(node) <= total(best))) {
						best = node;
					}
				}
				this.open.remove(best);
				this.taken++;
				if ((nodeAt(this.goalX, this.goalY) != null) && (this.goalX >= best.x) && (this.goalY >= best.y)
						&& (this.goalX < (best.x + best.size)) && (this.goalY < (best.y + best.size))) {
					end = best;
				}
				final long dx = best.placeX - this.goalX;
				final long dy = best.placeY - this.goalY;
				if (((dx * dx) + (dy * dy)) < nearestDistance) {
					nearestDistance = (dx * dx) + (dy * dy);
					nearest = best;
				}
				if (end == null) {
					neighbours(best);
				}
			}
			final StringBuilder way = new StringBuilder();
			for (Node node = end != null ? end : nearest; node != null; node = node.parent) {
				way.insert(0, node.placeX + "," + node.placeY + " ");
			}
			return way + "after " + this.taken + (end != null ? " reached" : "");
		}

		private int total(final Node node) {
			return node.cost + estimate(node.placeX - this.goalX, node.placeY - this.goalY);
		}
	}

	private static final class PlainLongSearch extends PlainSearch {
		private final PathingGrid grid;
		private final int room;

		PlainLongSearch(final PathingGrid grid, final boolean wide) {
			this.grid = grid;
			this.room = wide ? 4 : 2;
		}

		@Override
		int measure(final int dx, final int dy) {
			return (int) Math.floor(Math.sqrt((576 * dx * dx) + (576 * dy * dy)));
		}

		@Override
		int estimate(final int dx, final int dy) {
			return measure(dx, dy);
		}

		private boolean open(final int x, final int y) {
			for (int i = 0; i < (this.room * this.room); i++) {
				if (!MovementType.FOOT.isPathable(
						this.grid.getCellPathing((x * 2) + (i % this.room), (y * 2) + (i / this.room)))) {
					return false;
				}
			}
			return true;
		}

		@Override
		Node nodeAt(final int x, final int y) {
			for (int size = 8; size > 0; size /= 2) {
				final Node node = new Node();
				node.x = Math.floorDiv(x, size) * size;
				node.y = Math.floorDiv(y, size) * size;
				node.size = size;
				boolean open = true;
				for (int i = 0; (i < (size * size)) && open; i++) {
					open = open(node.x + (i % size), node.y + (i / size));
				}
				if (open) {
					return node;
				}
			}
			return null;
		}

		@Override
		void neighbours(final Node node) {
			final int endX = node.x + node.size;
			final int endY = node.y + node.size;
			for (int i = 0; i < node.size; i++) {
				enter(node, node.x + i, node.y - 1);
			}
			for (int i = 0; i < node.size; i++) {
				enter(node, endX, node.y + i);
			}
			for (int i = 0; i < node.size; i++) {
				enter(node, node.x + i, endY);
			}
			for (int i = 0; i < node.size; i++) {
				enter(node, node.x - 1, node.y + i);
			}
			corner(node, endX, node.y - 1, -1, 1);
			corner(node, endX, endY, -1, -1);
			corner(node, node.x - 1, endY, 1, -1);
			corner(node, node.x - 1, node.y - 1, 1, 1);
		}

		private void corner(final Node node, final int x, final int y, final int inX, final int inY) {
			if (open(x + inX, y) && open(x, y + inY)) {
				enter(node, x, y);
			}
		}
	}

	private static final class PlainLocalSearch extends PlainSearch {
		private static final int[][] STEPS = { { -1, -1 }, { 0, -1 }, { 1, -1 }, { -1, 0 }, { 1, 0 }, { -1, 1 },
				{ 0, 1 }, { 1, 1 } };
		private final PathingGrid grid;
		private final int cells;

		PlainLocalSearch(final PathingGrid grid, final int cells) {
			this.grid = grid;
			this.cells = cells;
		}

		@Override
		int measure(final int dx, final int dy) {
			return (dx != 0) && (dy != 0) ? 21 : 15;
		}

		@Override
		int estimate(final int dx, final int dy) {
			return LocalSearch.estimate(dx, dy);
		}

		@Override
		Node nodeAt(final int x, final int y) {
			for (int i = 0; i < (this.cells * this.cells); i++) {
				if (!MovementType.FOOT.isPathable(this.grid.getCellPathing((x - (this.cells / 2)) + (i % this.cells),
						(y - (this.cells / 2)) + (i / this.cells)))) {
					return null;
				}
			}
			final Node node = new Node();
			node.x = x;
			node.y = y;
			node.size = 1;
			return node;
		}

		@Override
		void neighbours(final Node node) {
			for (final int[] step : STEPS) {
				if ((step[0] == 0) || (step[1] == 0) || ((nodeAt(node.x + step[0], node.y) != null)
						&& (nodeAt(node.x, node.y + step[1]) != null))) {
					enter(node, node.x + step[0], node.y + step[1]);
				}
			}
		}
	}

	@Test
	void longWaysAreThoseOfThePlainSearch() {
		final Random random = new Random(31L);
		int compared = 0;
		for (int map = 0; map < 600; map++) {
			final int size = 16 + random.nextInt(48);
			final PathingGrid grid = SearchMaps.grid(size, size, SearchMaps.random(random, size, size));
			final boolean wide = random.nextInt(4) == 0;
			final TerrainSquares squares = new TerrainSquares(grid, MovementType.FOOT, wide);
			final int count = size / 2;
			final PlainLongSearch plain = new PlainLongSearch(grid, wide);
			final int startX = random.nextInt(count);
			final int startY = random.nextInt(count);
			plain.goalX = random.nextInt(count);
			plain.goalY = random.nextInt(count);
			if (!squares.isOpen(startX, startY) || ((startX == plain.goalX) && (startY == plain.goalY))) {
				continue;
			}
			final int limit = random.nextInt(3) == 0 ? 1 + random.nextInt(60) : 5000;
			plain.enter(null, startX, startY);
			final LongSearch search = new LongSearch();
			search.search(squares, startX, startY, plain.goalX, plain.goalY, limit, null);
			final StringBuilder way = new StringBuilder();
			for (int i = 0; i < search.getWayLength(); i++) {
				way.append(search.getPlaceX(i)).append(',').append(search.getPlaceY(i)).append(' ');
			}
			assertEquals(plain.search(startX, startY, limit),
					way + "after " + search.getNodesTaken() + (search.isReached() ? " reached" : ""), "map " + map);
			compared++;
		}
		assertEquals(true, compared > 200, "compared " + compared);
	}

	@Test
	void localWaysAreThoseOfThePlainSearch() {
		final Random random = new Random(32L);
		int compared = 0;
		for (int map = 0; map < 400; map++) {
			final int size = 10 + random.nextInt(25);
			final PathingGrid grid = SearchMaps.grid(size, size, SearchMaps.random(random, size, size));
			final float radius = 8f + (random.nextInt(4) * 16f);
			final UnitField field = new UnitField();
			field.set(grid, null, MovementType.FOOT, radius, null, null, 0);
			final PlainLocalSearch plain = new PlainLocalSearch(grid, PathFootprint.cells(radius));
			final int startX = random.nextInt(size);
			final int startY = random.nextInt(size);
			plain.goalX = random.nextInt(size);
			plain.goalY = random.nextInt(size);
			if (!field.isFree(startX, startY)) {
				continue;
			}
			final int limit = random.nextBoolean() ? 1 + random.nextInt(60) : 700;
			plain.enter(null, startX, startY);
			final LocalSearch search = new LocalSearch();
			search.search(field, size, size, startX, startY, plain.goalX, plain.goalY, limit);
			final StringBuilder way = new StringBuilder();
			for (int i = 0; i < search.getWayLength(); i++) {
				way.append(search.getWayX(i)).append(',').append(search.getWayY(i)).append(' ');
			}
			assertEquals(plain.search(startX, startY, limit),
					way + "after " + search.getNodesTaken() + (search.isReached() ? " reached" : ""), "map " + map);
			compared++;
		}
		assertEquals(true, compared > 150, "compared " + compared);
	}
}
