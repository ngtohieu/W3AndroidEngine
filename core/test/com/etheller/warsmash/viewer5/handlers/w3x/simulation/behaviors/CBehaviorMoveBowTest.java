package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.WalkingWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegion;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionTriggerEnter;

/** A unit that turns while it walks leaves the line its search found free. That must not stop it at a wall. */
class CBehaviorMoveBowTest {
	private static final int CELLS = 128;
	private static final short WALL = (short) 0xFFFE;

	/** Five walls across the way, their gaps by turns further up and further down. */
	private static short[] walls(final int gap) {
		final short[] pathing = new short[CELLS * CELLS];
		for (int wall = 0; wall < 5; wall++) {
			final int from = 56 + ((wall % 2) * 12);
			for (int y = 0; y < CELLS; y++) {
				if ((y < from) || (y >= (from + gap))) {
					pathing[(y * CELLS) + 40 + (wall * 8)] = WALL;
				}
			}
		}
		return pathing;
	}

	private static short[] block() {
		final short[] pathing = new short[CELLS * CELLS];
		for (int y = 40; y < 90; y++) {
			for (int x = 50; x < 70; x++) {
				pathing[(y * CELLS) + x] = WALL;
			}
		}
		return pathing;
	}

	private static CUnit unit(final WalkingWorld world, final float x, final float y, final float facing,
			final MovementType movementType, final int speed, final float turnRate, final float window) {
		final CUnit unit = world.unit(x, y, facing, speed, 31f, turnRate, window);
		TestObjects.set(unit.getUnitType(), "movementType", movementType);
		return unit;
	}

	/** One search is the way itself, and a second one is the most a unit may need. */
	private static void walksThere(final short[] pathing, final MovementType movementType, final int speed,
			final float turnRate, final float window) throws IOException {
		for (int i = 0; i < 24; i++) {
			final WalkingWorld world = new WalkingWorld(CELLS, pathing);
			final CUnit unit = unit(world, 900f + (i * 7), 1700f + ((i * 397) % 900), i * 15f, movementType, speed,
					turnRate, window);
			final float goalX = 2700f + ((i * 131) % 300);
			final float goalY = 1700f + ((i * 211) % 900);
			world.order(unit, new AbilityPointTarget(goalX, goalY));
			for (int step = 0; (step < 600) && world.isWalking(unit); step++) {
				world.step();
			}
			assertEquals(0, StrictMath.hypot(unit.getX() - goalX, unit.getY() - goalY), 16.5, "unit " + i);
			assertTrue(world.searches() <= 2, "unit " + i + " searched " + world.searches() + " times");
		}
	}

	@ParameterizedTest
	@CsvSource({ "FOOT, 270, 0.5, 1.05", "FOOT, 220, 0.1, 1.05", "FLOAT, 270, 0.2, 1.05", "FLY, 350, 0.1, 1.05" })
	void aUnitGetsThroughNarrowGaps(final MovementType movementType, final int speed, final float turnRate,
			final float window) throws IOException {
		walksThere(walls(3), movementType, speed, turnRate, window);
		walksThere(walls(4), movementType, speed, turnRate, window);
	}

	@ParameterizedTest
	@CsvSource({ "FOOT, 270, 0.5, 1.05", "FOOT, 220, 0.1, 1.05", "FLOAT, 270, 0.2, 1.05", "FLY, 350, 0.1, 1.05" })
	void aUnitGetsRoundCorners(final MovementType movementType, final int speed, final float turnRate,
			final float window) throws IOException {
		walksThere(block(), movementType, speed, turnRate, window);
	}

	/** Side by side from facing across their way, over open ground: nobody has to look for another way. */
	@ParameterizedTest
	@CsvSource({ "FOOT, 270, 0.5, 400, 150", "FOOT, 220, 0.1, 400, 180", "FLOAT, 270, 0.2, 0, 130", "FLY, 350, 0.1, 0, 105" })
	void aCrowdOf24TurnsAndWalksWithoutFurtherSearches(final MovementType movementType, final int speed,
			final float turnRate, final float up, final int mostSteps) throws IOException {
		final WalkingWorld world = new WalkingWorld(CELLS, new short[CELLS * CELLS]);
		final List<CUnit> units = new ArrayList<>();
		for (int i = 0; i < 24; i++) {
			units.add(unit(world, 1000f + ((i % 4) * 128), 1700f + ((i / 4) * 128), 90f, movementType, speed, turnRate,
					1.05f));
		}
		for (final CUnit unit : units) {
			world.order(unit, new AbilityPointTarget(unit.getX() + 1700, unit.getY() + up));
		}
		int steps = 0;
		while ((world.step() > 0) && (steps < 1000)) {
			steps++;
		}
		for (int i = 0; i < 24; i++) {
			assertEquals(2700f + ((i % 4) * 128), units.get(i).getX(), 16.5f);
			assertEquals(1700f + up + ((i / 4) * 128), units.get(i).getY(), 16.5f);
		}
		assertEquals(24, world.searches());
		assertTrue(steps <= mostSteps, "steps " + steps);
	}

	/**
	 * A unit comes into a region where its way bends, and the trigger puts another unit next to it, on the way it goes
	 * on in the same step: it does not walk into that unit.
	 */
	@Test
	void aUnitPutBesideItInTheMiddleOfAStepIsInTheWay() throws IOException {
		int putInTheMiddle = 0;
		for (int i = 0; i < 400; i++) {
			final WalkingWorld world = new WalkingWorld(CELLS, new short[CELLS * CELLS]);
			final CUnit unit = unit(world, 1000f + i, 1722f, 0f, MovementType.FOOT, 520, 3f, 1.05f);
			final CUnit other = unit(world, 3000f, 3000f, 0f, MovementType.FOOT, 270, 0.5f, 1.05f);
			final CRegionManager regions = world.simulation.getRegionManager();
			final CRegion region = new CRegion();
			region.addRect(new Rectangle(1504f, 1504f, 480f, 480f), regions);
			final float[] put = new float[2];
			region.add(new CRegionTriggerEnter(null, null, null) {
				@Override
				public void fire(final CUnit entering, final CRegion entered) {
					if (entering == other) {
						return;
					}
					put[0] = entering.getX();
					put[1] = entering.getY();
					other.setPoint(entering.getX(), entering.getY() + 64f, world.simulation.getWorldCollision(), regions);
				}
			});
			world.order(unit, new AbilityPointTarget(1600f, 2300f));
			world.step();
			world.step();
			// a bend just inside the region, from walking right to walking up
			final List<CPathPoint> path = new ArrayList<>();
			path.add(new CPathPoint(1510f, 1722f));
			path.add(new CPathPoint(1510f, 2300f));
			TestObjects.set(unit.getMoveBehavior(), "path", path);
			for (int step = 0; (step < 60) && (put[0] == 0); step++) {
				world.step();
			}
			assertTrue(put[0] != 0, "unit " + i + " did not get to the region");
			putInTheMiddle += (unit.getX() != put[0]) || (unit.getY() != put[1]) ? 1 : 0;
			assertTrue((Math.abs(cell(unit.getX()) - cell(other.getX())) >= 2)
					|| (Math.abs(cell(unit.getY()) - cell(other.getY())) >= 2), "unit " + i + " walked into the other");
		}
		assertTrue(putInTheMiddle > 0, "never put in the middle of a step");
	}

	private static int cell(final float coordinate) {
		return (int) Math.floor(coordinate / 32f);
	}
}
