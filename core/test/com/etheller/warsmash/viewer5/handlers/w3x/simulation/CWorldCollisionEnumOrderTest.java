package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;

/**
 * The enumeration scripts use meets each unit once, in the order of the walk of the tree, and a unit hidden or
 * removed while the callbacks run is treated as the enumeration always did.
 */
class CWorldCollisionEnumOrderTest {
	private static final float SIZE = 2048f;

	private static CUnit unit(final float x, final float y) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "collisionSize", 16f);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "life", 100f);
		TestObjects.set(unit, "placement", new CUnitPlacementState());
		TestObjects.set(unit, "death", new CUnitDeathState());
		TestObjects.set(unit, "movement", new CUnitMovementState());
		TestObjects.set(unit, "moveBehavior", TestObjects.allocate(CBehaviorMove.class));
		unit.setX(x);
		unit.setY(y);
		return unit;
	}

	private static List<CUnit> fill(final CWorldCollision collision, final int count) {
		final Random random = new Random(11);
		final List<CUnit> units = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			final boolean stacked = (i % 3) == 0;
			final float x = stacked ? 300 + (random.nextInt(4) * 450) : random.nextFloat() * SIZE;
			final float y = stacked ? 400 + (random.nextInt(3) * 500) : random.nextFloat() * SIZE;
			final CUnit unit = unit(x, y);
			units.add(unit);
			collision.addUnit(unit);
		}
		return units;
	}

	private static int[] order(final CWorldCollision collision, final List<CUnit> units, final Rectangle rect) {
		final List<Integer> found = new ArrayList<>();
		collision.enumUnitsInRect(rect, (unit) -> {
			found.add(units.indexOf(unit));
			return false;
		});
		return found.stream().mapToInt(Integer::intValue).toArray();
	}

	private static int[] scriptOrder(final CWorldCollision collision, final List<CUnit> units, final Rectangle rect) {
		final List<Integer> found = new ArrayList<>();
		collision.enumUnitsOrCorpsesInRect(rect, (unit) -> {
			found.add(units.indexOf(unit));
			return false;
		});
		return found.stream().mapToInt(Integer::intValue).toArray();
	}

	/** The search of a script, spelled out: cell by cell, all units looked at for each. */
	private static int[] byCells(final Rectangle map, final List<CUnit> units, final List<Integer> entered,
			final Rectangle rect) {
		final List<Integer> found = new ArrayList<>();
		final float width = CUnitCells.CELL_WIDTH;
		final float height = CUnitCells.CELL_HEIGHT;
		for (float south = 0; south < map.height; south += height) {
			for (float west = 0; west < map.width; west += width) {
				if ((west > (rect.x + rect.width)) || ((west + width) <= rect.x) || (south > (rect.y + rect.height))
						|| ((south + height) <= rect.y)) {
					continue;
				}
				for (int i = entered.size() - 1; i >= 0; i--) {
					final Rectangle bounds = units.get(entered.get(i)).getCollisionRectangle();
					if (bounds.overlaps(rect) && ((bounds.x + bounds.width) >= west) && (bounds.x < (west + width))
							&& ((bounds.y + bounds.height) >= south) && (bounds.y < (south + height))
							&& !found.contains(entered.get(i))) {
						found.add(entered.get(i));
					}
				}
			}
		}
		return found.stream().mapToInt(Integer::intValue).toArray();
	}

	/** The sides of the cells are not measured: with others only this layout changes. */
	@Test
	void aScriptSearchGoesFromSouthToNorthAndFromWestToEast() {
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, SIZE, SIZE), 64f);
		final float cell = CUnitCells.CELL_WIDTH;
		final List<CUnit> units = new ArrayList<>();
		for (final float[] at : new float[][] { { 3.5f, 3.5f }, { 1.4f, 1.5f }, { 1.6f, 1.5f }, { 3.5f, 1.5f },
				{ 1.5f, 3.5f }, { 1.5f, 1.6f } }) {
			units.add(unit(at[0] * cell, at[1] * CUnitCells.CELL_HEIGHT));
			collision.addUnit(units.get(units.size() - 1));
		}
		assertArrayEquals(new int[] { 5, 2, 1, 3, 4, 0 }, scriptOrder(collision, units, new Rectangle(0, 0, SIZE, SIZE)));
		// a step inside the cell changes nothing, one out and back makes the unit the last to come in
		collision.translate(units.get(1), 2, 0);
		assertArrayEquals(new int[] { 5, 2, 1, 3, 4, 0 }, scriptOrder(collision, units, new Rectangle(0, 0, SIZE, SIZE)));
		collision.translate(units.get(1), cell, 0);
		collision.translate(units.get(1), -cell, 0);
		assertArrayEquals(new int[] { 1, 5, 2, 3, 4, 0 }, scriptOrder(collision, units, new Rectangle(0, 0, SIZE, SIZE)));
	}

	private static final float[][] PLACES = { { 3.5f, 3.5f }, { 1.4f, 1.5f }, { 1.6f, 1.5f }, { 3.5f, 1.5f },
			{ 1.5f, 3.5f }, { 1.5f, 1.6f } };

	private static CItem item(final float x, final float y) {
		final CItem item = TestObjects.allocate(CItem.class);
		TestObjects.set(item, "life", 1f);
		item.setX(x);
		item.setY(y);
		return item;
	}

	private static int[] itemOrder(final CWorldCollision collision, final List<CItem> items) {
		final List<Integer> found = new ArrayList<>();
		collision.enumItemsByCells(new Rectangle(0, 0, SIZE, SIZE), (item) -> {
			found.add(items.indexOf(item));
			return false;
		});
		return found.stream().mapToInt(Integer::intValue).toArray();
	}

	/** Items and trees are searched by the cells units are searched by. */
	@Test
	void aScriptSearchOfItemsAndTreesGoesTheSameWay() {
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, SIZE, SIZE), 64f);
		final CDestructableType tree = TestObjects.allocate(CDestructableType.class);
		final List<CItem> items = new ArrayList<>();
		final List<CDestructable> trees = new ArrayList<>();
		for (final float[] at : PLACES) {
			final float x = at[0] * CUnitCells.CELL_WIDTH;
			final float y = at[1] * CUnitCells.CELL_HEIGHT;
			final CItem item = item(x, y);
			items.add(item);
			collision.addItem(item);
			final CDestructable destructable = TestObjects.allocate(CDestructable.class);
			TestObjects.set(destructable, "destType", tree);
			destructable.setX(x);
			destructable.setY(y);
			trees.add(destructable);
			collision.addDestructable(destructable);
		}
		final List<Integer> found = new ArrayList<>();
		collision.enumDestructablesByCells(new Rectangle(0, 0, SIZE, SIZE), (destructable) -> {
			found.add(trees.indexOf(destructable));
			return false;
		});
		assertEquals(List.of(5, 2, 1, 3, 4, 0), found);
		assertArrayEquals(new int[] { 5, 2, 1, 3, 4, 0 }, itemOrder(collision, items));
		// a step inside the cell changes nothing, one out and back makes the item the last to come in
		collision.translate(items.get(1), 2, 0);
		assertArrayEquals(new int[] { 5, 2, 1, 3, 4, 0 }, itemOrder(collision, items));
		collision.translate(items.get(1), CUnitCells.CELL_WIDTH, 0);
		collision.translate(items.get(1), -CUnitCells.CELL_WIDTH, 0);
		assertArrayEquals(new int[] { 1, 5, 2, 3, 4, 0 }, itemOrder(collision, items));
	}

	/** The search spelled out: those the walk of the tree finds, sorted by their cell and their coming into it. */
	private static List<CItem> sortedByCells(final CWorldCollision collision, final Rectangle map,
			final Rectangle rect) {
		final List<CItem> found = new ArrayList<>();
		collision.enumItemsInRect(rect, (item) -> {
			found.add(item);
			return false;
		});
		found.sort(Comparator.comparingInt((CItem item) -> CUnitCells.cellOf(map, item.getX(), item.getY()))
				.thenComparing(Comparator.comparingLong((CItem item) -> item.cellEntry).reversed()));
		return found;
	}

	@Test
	void scriptSearchesOfMovingItemsKeepToTheCellsAlsoAfterALoad() {
		final Rectangle map = new Rectangle(-1000, -1000, 3000, 2500);
		final CWorldCollision collision = new CWorldCollision(map, 64f);
		final Random random = new Random(5);
		final List<CItem> items = new ArrayList<>();
		for (int i = 0; i < 200; i++) {
			// some of them off the map
			items.add(item(random.nextInt(3200) - 1100, random.nextInt(2700) - 1100));
			collision.addItem(items.get(i));
		}
		for (int step = 0; step < 300; step++) {
			for (int i = 0; i < 10; i++) {
				final CItem item = items.get(random.nextInt(items.size()));
				if (random.nextInt(5) == 0) {
					collision.removeItem(item);
					collision.addItem(item);
				}
				else {
					item.setX(item.getX() + random.nextInt(161) - 80, collision);
					item.setY(item.getY() + random.nextInt(161) - 80, collision);
				}
			}
			if ((step % 20) == 0) {
				// what a save leaves out
				TestObjects.set(collision, "itemCells", null);
			}
			final Rectangle rect = new Rectangle(random.nextInt(2500) - 1000, random.nextInt(2000) - 1000,
					1 + random.nextInt(step % 2 == 0 ? 500 : 3000), 1 + random.nextInt(1500));
			final List<CItem> found = new ArrayList<>();
			collision.enumItemsByCells(rect, (item) -> {
				found.add(item);
				return false;
			});
			assertEquals(sortedByCells(collision, map, rect), found);
		}
	}

	/** Custom maps search all trees of the map in timers: that a search sorts none of them shows in its time. */
	@Test
	void aSearchOfAllTreesTakesNoLongerThanTheWalkOfTheTree() {
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, 16384, 16384), 64f);
		final Random random = new Random(3);
		final CDestructableType type = TestObjects.allocate(CDestructableType.class);
		for (int i = 0; i < 4000; i++) {
			final CDestructable tree = TestObjects.allocate(CDestructable.class);
			TestObjects.set(tree, "destType", type);
			tree.setX(random.nextFloat() * 16384);
			tree.setY(random.nextFloat() * 16384);
			collision.addDestructable(tree);
		}
		final Rectangle all = new Rectangle(0, 0, 16384, 16384);
		long walk = Long.MAX_VALUE;
		long byCells = Long.MAX_VALUE;
		for (int i = 0; i < 2000; i++) {
			final long start = System.nanoTime();
			collision.enumDestructablesInRect(all, (tree) -> false);
			final long middle = System.nanoTime();
			collision.enumDestructablesByCells(all, (tree) -> false);
			walk = Math.min(walk, middle - start);
			byCells = Math.min(byCells, System.nanoTime() - middle);
		}
		assertTrue(byCells < (walk * 1.5), byCells + " ns by the cells, " + walk + " ns by the tree");
	}

	@Test
	void scriptSearchesOfMovingUnitsKeepToTheCellsAlsoAfterALoad() {
		searchesOfMovingUnits(new Rectangle(0, 0, SIZE, SIZE), 900);
	}

	/** More than 64 cells in a row, and searches over most of them. */
	@Test
	void scriptSearchesKeepToTheCellsOnAWideMapToo() {
		searchesOfMovingUnits(new Rectangle(0, 0, 20000, 1000), 15000);
	}

	private static void searchesOfMovingUnits(final Rectangle map, final int widest) {
		final CWorldCollision collision = new CWorldCollision(map, 64f);
		final List<CUnit> units = new ArrayList<>();
		final Random places = new Random(11);
		for (int i = 0; i < 150; i++) {
			final CUnit unit = unit(20 + (places.nextFloat() * (map.width - 40)),
					20 + (places.nextFloat() * (map.height - 40)));
			units.add(unit);
			collision.addUnit(unit);
		}
		final List<Integer> entered = new ArrayList<>();
		for (int i = 0; i < units.size(); i++) {
			entered.add(i);
		}
		final Random random = new Random(5);
		for (int step = 0; step < 300; step++) {
			for (int i = 0; i < 10; i++) {
				final int moved = random.nextInt(units.size());
				final CUnit unit = units.get(moved);
				if (random.nextInt(10) == 0) {
					collision.removeUnit(unit);
					collision.addUnit(unit);
					entered.remove((Integer) moved);
					entered.add(moved);
					continue;
				}
				final long entry = unit.placement.cellEntry;
				final float x = Math.max(20, Math.min(map.width - 20, (unit.getX() + random.nextInt(161)) - 80));
				final float y = Math.max(20, Math.min(map.height - 20, (unit.getY() + random.nextInt(161)) - 80));
				final float dx = x - unit.getX();
				final float dy = y - unit.getY();
				unit.setX(x);
				unit.setY(y);
				collision.translate(unit, dx, dy);
				if (unit.placement.cellEntry != entry) {
					entered.remove((Integer) moved);
					entered.add(moved);
				}
			}
			final Rectangle rect = new Rectangle(random.nextInt((int) (map.width * 0.75f)),
					random.nextInt((int) (map.height * 0.75f)), 1 + random.nextInt(widest), 1 + random.nextInt(900));
			final int[] expected = byCells(map, units, entered, rect);
			assertArrayEquals(expected, scriptOrder(collision, units, rect));
			if ((step % 20) == 0) {
				// what a save leaves out
				TestObjects.set(collision, "cells", null);
				assertArrayEquals(expected, scriptOrder(collision, units, rect));
			}
		}
	}

	@Test
	void everyUnitIsMetOnceAndInTheOrderOfTheReadOnlyWalk() {
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, SIZE, SIZE), 64f);
		final List<CUnit> units = fill(collision, 400);
		final Rectangle all = new Rectangle(-100, -100, SIZE + 200, SIZE + 200);
		final int[] actual = order(collision, units, all);
		assertEquals(units.size(), actual.length);
		assertEquals(units.size(), java.util.Arrays.stream(actual).distinct().count());
		final List<Integer> walk = new ArrayList<>();
		collision.enumUnitsInRectReadOnly(all, (unit) -> {
			walk.add(units.indexOf(unit));
			return false;
		}, 0);
		assertArrayEquals(walk.stream().mapToInt(Integer::intValue).toArray(), actual);
		for (int i = 0; i < 25; i++) {
			final Random random = new Random(i);
			final Rectangle rect = new Rectangle(random.nextFloat() * SIZE, random.nextFloat() * SIZE,
					20 + (random.nextFloat() * 1200), 20 + (random.nextFloat() * 1200));
			final List<Integer> part = new ArrayList<>();
			collision.enumUnitsInRectReadOnly(rect, (unit) -> {
				part.add(units.indexOf(unit));
				return false;
			}, 0);
			assertArrayEquals(part.stream().mapToInt(Integer::intValue).toArray(), order(collision, units, rect));
		}
	}

	@Test
	void theOrderOfAFixedLayoutStaysWhatItWas() {
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, SIZE, SIZE), 64f);
		final List<CUnit> units = fill(collision, 40);
		assertArrayEquals(ORDER_ALL_40, order(collision, units, new Rectangle(0, 0, SIZE, SIZE)));
		assertArrayEquals(ORDER_PART_40, order(collision, units, new Rectangle(300, 400, 900, 900)));
	}

	@Test
	void aUnitHiddenBeforeItsTurnIsSkippedButOneRemovedMeanwhileIsStillMet() {
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, SIZE, SIZE), 64f);
		final List<CUnit> units = fill(collision, 40);
		final Rectangle all = new Rectangle(0, 0, SIZE, SIZE);
		final int[] normal = scriptOrder(collision, units, all);
		final CUnit first = units.get(normal[0]);
		final CUnit hiddenOnly = units.get(normal[1]);
		final CUnit removed = units.get(normal[2]);
		final CUnit last = units.get(normal[normal.length - 1]);
		final List<Integer> met = new ArrayList<>();
		collision.enumUnitsOrCorpsesInRect(all, (unit) -> {
			met.add(units.indexOf(unit));
			if (unit == first) {
				// Hidden, still in the tree: not met. Removed (hidden and out of the tree): met all the same.
				TestObjects.set(hiddenOnly, "hidden", true);
				TestObjects.set(removed, "hidden", true);
				collision.removeUnit(removed);
				TestObjects.set(last, "unenumerable", true);
			}
			return false;
		});
		final List<Integer> expected = new ArrayList<>();
		for (final int index : normal) {
			if ((units.get(index) != hiddenOnly) && (units.get(index) != last)) {
				expected.add(index);
			}
		}
		assertEquals(expected, met);
	}

	private static final int[] ORDER_ALL_40 = { 16, 29, 31, 35, 7, 11, 0, 14, 37, 23, 34, 3, 5, 10, 12, 6, 17, 19, 33, 4, 28, 18,
			26, 1, 8, 24, 27, 30, 36, 39, 13, 25, 32, 2, 15, 38, 21, 22, 9, 20 };
	private static final int[] ORDER_PART_40 = { 17, 19, 33, 4, 28, 18, 1, 8, 24, 27, 30, 36, 39, 15, 21 };
}
