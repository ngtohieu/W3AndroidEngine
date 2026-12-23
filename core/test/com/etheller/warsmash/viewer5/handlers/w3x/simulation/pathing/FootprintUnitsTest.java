package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;

class FootprintUnitsTest {
	private static final float CELL = CPathfindingEquivalenceTest.CELL;

	private static Object state(final String name) throws ReflectiveOperationException {
		final java.lang.reflect.Constructor<?> constructor = Class
				.forName("com.etheller.warsmash.viewer5.handlers.w3x.simulation." + name).getDeclaredConstructor();
		constructor.setAccessible(true);
		return constructor.newInstance();
	}

	private static CUnit unit(final float x, final float y) throws ReflectiveOperationException {
		return unit(x, y, 16f);
	}

	private static CUnit unit(final float x, final float y, final float collisionSize)
			throws ReflectiveOperationException {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "collisionSize", collisionSize);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "life", 100f);
		TestObjects.set(unit, "placement", state("CUnitPlacementState"));
		TestObjects.set(unit, "death", state("CUnitDeathState"));
		TestObjects.set(unit, "movement", state("CUnitMovementState"));
		TestObjects.set(unit, "orders", state("CUnitOrderState"));
		TestObjects.set(unit, "moveBehavior", TestObjects.allocate(CBehaviorMove.class));
		TestObjects.set(unit, "playerIndex", 0);
		TestObjects.set(unit, "x", x);
		TestObjects.set(unit, "y", y);
		return unit;
	}

	@Test
	void theUnitsOfASearchAreLetGoWhenTheNextSearchStartsAfresh() throws Exception {
		final int size = 32;
		final PathingGrid grid = CPathfindingEquivalenceTest.grid(size, size, new short[size * size]);
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, size * CELL, size * CELL), 64f);
		final CUnit unit = unit(10 * CELL, 12 * CELL);
		collision.addUnit(unit);
		final int cells = PathingGrid.getFootprintCells(16f);
		final FootprintUnits footprints = new FootprintUnits();
		// Ticks after the first few, as a unit counts as walking for two ticks after its last step.
		footprints.prepare(grid, collision, 1, 100, cells, MovementType.FOOT);
		assertTrue(footprints.intersects(unit.getX(), unit.getY(), null, null));
		assertFalse(footprints.intersects(unit.getX(), unit.getY(), unit, null));
		assertTrue(holds(footprints, unit));

		// The next tick: the unit died and left the collision trees, and this search never reaches its square.
		collision.removeUnit(unit);
		footprints.prepare(grid, collision, 1, 101, cells, MovementType.FOOT);
		assertFalse(holds(footprints, unit));
		assertFalse(footprints.intersects(unit.getX(), unit.getY(), null, null));
	}

	private static boolean holds(final FootprintUnits footprints, final CUnit unit) throws Exception {
		final Field bucketsField = FootprintUnits.class.getDeclaredField("buckets");
		bucketsField.setAccessible(true);
		for (final Object bucket : (Object[]) bucketsField.get(footprints)) {
			if (bucket == null) {
				continue;
			}
			final Field unitsField = bucket.getClass().getDeclaredField("units");
			unitsField.setAccessible(true);
			final CUnit[] units = (CUnit[]) unitsField.get(bucket);
			if (units == null) {
				continue;
			}
			for (final CUnit held : units) {
				if (held == unit) {
					return true;
				}
			}
		}
		return false;
	}

	@Test
	void anEmptySquareIsLetGoToo() throws Exception {
		final int size = 32;
		final PathingGrid grid = CPathfindingEquivalenceTest.grid(size, size, new short[size * size]);
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, size * CELL, size * CELL), 64f);
		final FootprintUnits footprints = new FootprintUnits();
		footprints.prepare(grid, collision, 1, 0, 1, MovementType.FOOT);
		assertFalse(footprints.intersects(5 * CELL, 5 * CELL, null, null));
		footprints.prepare(grid, collision, 1, 1, 1, MovementType.FOOT);
		assertFalse(footprints.intersects(5 * CELL, 5 * CELL, null, null));
	}

	@Test
	void theAnswersAreThoseOfTheTrees() throws Exception {
		final Random random = new Random(5);
		int blocked = 0;
		int asked = 0;
		for (int round = 0; round < 60; round++) {
			final int size = 40;
			final PathingGrid grid = CPathfindingEquivalenceTest.grid(size, size, new short[size * size]);
			final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, size * CELL, size * CELL), 64f);
			final List<CUnit> units = new ArrayList<>();
			for (int i = random.nextInt(90); i >= 0; i--) {
				final CUnit unit = unit(place(random, size), place(random, size), COLLISIONS[random.nextInt(
						COLLISIONS.length)]);
				units.add(unit);
				collision.addUnit(unit);
			}
			final FootprintUnits footprints = new FootprintUnits();
			for (int search = 0; search < 6; search++) {
				final int cells = 1 + random.nextInt(4);
				final int tick = 100 + search;
				footprints.prepare(grid, collision, 1, tick, cells, MovementType.FOOT);
				for (int i = 0; i < 1500; i++) {
					final CUnit near = units.get(random.nextInt(units.size()));
					final boolean close = random.nextBoolean();
					final float x = close ? near.getX() + (random.nextInt(161) - 80) : place(random, size);
					final float y = close ? near.getY() + (random.nextInt(161) - 80) : place(random, size);
					if ((x < 0) || (y < 0) || (x > (size * CELL)) || (y > (size * CELL))) {
						continue; // the trees end at the edge of the map
					}
					final CUnit first = random.nextInt(3) == 0 ? null : near;
					final CUnit second = random.nextInt(3) == 0 ? units.get(random.nextInt(units.size())) : null;
					final boolean expected = collision.intersectsFootprintOtherThan(grid, x, y, cells, first, second,
							MovementType.FOOT, tick);
					assertEquals(expected, footprints.intersects(x, y, first, second), x + ", " + y);
					blocked += expected ? 1 : 0;
					asked++;
				}
				final CUnit moved = units.get(random.nextInt(units.size()));
				collision.removeUnit(moved);
				collision.addUnit(moved);
			}
		}
		assertTrue((blocked > (asked / 10)) && (blocked < (asked - (asked / 10))), blocked + " of " + asked);
	}

	private static final float[] COLLISIONS = { 0f, 8f, 16f, 24f, 31f, 32f, 48f, 64f };

	/** On an edge of a cell as often as not, where the rounding matters. */
	private static float place(final Random random, final int size) {
		final float cell = random.nextInt(size + 2) * CELL;
		return random.nextBoolean() ? cell : cell + (random.nextInt(320) / 10f);
	}
}
