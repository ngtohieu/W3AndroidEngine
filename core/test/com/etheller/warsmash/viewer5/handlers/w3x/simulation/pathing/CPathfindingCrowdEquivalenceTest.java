package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWayGates;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;

/**
 * The searches of the processor with its units gathered once per square and of the main build's processor, which asks
 * the collision trees for every point, end with the same path when units stand on the map: crowds on a few points, single
 * blockers, units of every size, units a search ignores, and units that moved between two rounds.
 */
class CPathfindingCrowdEquivalenceTest {
	private static final float CELL = CPathfindingEquivalenceTest.CELL;

	private static Object state(final String name) {
		try {
			final java.lang.reflect.Constructor<?> constructor = Class
					.forName("com.etheller.warsmash.viewer5.handlers.w3x.simulation." + name).getDeclaredConstructor();
			constructor.setAccessible(true);
			return constructor.newInstance();
		}
		catch (final ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static void place(final CUnit unit, final float x, final float y) {
		TestObjects.set(unit, "x", x);
		TestObjects.set(unit, "y", y);
	}

	static CUnit unit(final float x, final float y, final float size, final MovementType movement) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "collisionSize", size);
		TestObjects.set(type, "movementType", movement);
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "life", 100f);
		TestObjects.set(unit, "placement", state("CUnitPlacementState"));
		TestObjects.set(unit, "death", state("CUnitDeathState"));
		TestObjects.set(unit, "movement", state("CUnitMovementState"));
		TestObjects.set(unit, "orders", state("CUnitOrderState"));
		TestObjects.set(unit, "moveBehavior", TestObjects.allocate(CBehaviorMove.class));
		TestObjects.set(unit, "playerIndex", 0);
		place(unit, x, y);
		return unit;
	}

	@Test
	void unitsOnTheMapDoNotChangeWhatASearchFinds() throws IOException {
		final Random random = new Random(20261203L);
		int paths = 0;
		int blocked = 0;
		for (int map = 0; map < 40; map++) {
			final int width = 16 + random.nextInt(50);
			final int height = 16 + random.nextInt(50);
			final PathingGrid grid = CPathfindingEquivalenceTest.grid(width, height,
					CPathfindingEquivalenceTest.terrain(random, width, height));
			final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, width * CELL, height * CELL),
					64f);
			final List<CUnit> units = new ArrayList<>();
			final int crowds = random.nextInt(4);
			final int count = 5 + random.nextInt(60);
			for (int i = 0; i < count; i++) {
				final boolean stacked = (crowds > 0) && random.nextBoolean();
				final float cx = stacked ? (1 + (random.nextInt(crowds) * 7)) * CELL : 0;
				final float cy = stacked ? (1 + (random.nextInt(crowds) * 5)) * CELL : 0;
				final float x = stacked ? cx + (random.nextFloat() * 3 * CELL) : random.nextFloat() * width * CELL;
				final float y = stacked ? cy + (random.nextFloat() * 3 * CELL) : random.nextFloat() * height * CELL;
				final CUnit unit = unit(Math.min(x, (width * CELL) - 1), Math.min(y, (height * CELL) - 1),
						CPathfindingEquivalenceTest.COLLISIONS[random.nextInt(CPathfindingEquivalenceTest.COLLISIONS.length)],
						random.nextInt(8) == 0 ? MovementType.FLY : MovementType.FOOT);
				units.add(unit);
				collision.addUnit(unit);
			}
			final CSimulation simulation = TestObjects.allocate(CSimulation.class);
			TestObjects.set(simulation, "wayGates", new CWayGates());
			TestObjects.set(simulation, "players", new ArrayList<Object>(java.util.Collections.nCopies(16, null)));
			final CPathfindingProcessor.SharedGraph graph = new CPathfindingProcessor.SharedGraph();
			final MainPathfindingProcessor.SharedGraph referenceGraph = new MainPathfindingProcessor.SharedGraph();
			final CPathfindingProcessor processor = new CPathfindingProcessor(grid, collision, graph);
			processor.regionCorridorsOff = true;
			final MainPathfindingProcessor reference = new MainPathfindingProcessor(grid, collision, referenceGraph);
			int tick = 0;
			for (int round = 0; round < 3; round++) {
				final int jobs = 1 + random.nextInt(5);
				final List<CPathfindingEquivalenceTest.Result> results = new ArrayList<>();
				final List<CPathfindingEquivalenceTest.Result> referenceResults = new ArrayList<>();
				for (int job = 0; job < jobs; job++) {
					final float startX = random.nextFloat() * width * CELL;
					final float startY = random.nextFloat() * height * CELL;
					final CPathPoint goal = new CPathPoint(random.nextFloat() * width * CELL,
							random.nextFloat() * height * CELL);
					final float size = CPathfindingEquivalenceTest.COLLISIONS[random
							.nextInt(CPathfindingEquivalenceTest.COLLISIONS.length)];
					final MovementType movement = CPathfindingEquivalenceTest.MOVEMENTS[random
							.nextInt(CPathfindingEquivalenceTest.MOVEMENTS.length)];
					final boolean smoothing = random.nextBoolean();
					final CUnit ignored = random.nextInt(3) == 0 ? units.get(random.nextInt(units.size())) : null;
					final CUnit ignoredSecond = (ignored != null) && random.nextBoolean()
							? units.get(random.nextInt(units.size()))
							: null;
					final CPathfindingEquivalenceTest.Result result = new CPathfindingEquivalenceTest.Result();
					final CPathfindingEquivalenceTest.Result referenceResult = new CPathfindingEquivalenceTest.Result();
					results.add(result);
					referenceResults.add(referenceResult);
					processor.findNaiveSlowPath(ignored, ignoredSecond, startX, startY, goal, movement, size, smoothing,
							new CPathfindingEquivalenceTest.RecordingMove(result));
					reference.findNaiveSlowPath(ignored, ignoredSecond, startX, startY, goal, movement, size, smoothing,
							new CPathfindingEquivalenceTest.RecordingMove(referenceResult));
				}
				for (int i = 0; i < 4000; i++) {
					TestObjects.set(simulation, "gameTurnTick", tick++);
					boolean done = true;
					for (int j = 0; j < jobs; j++) {
						done &= (results.get(j).waypoints != null) && (referenceResults.get(j).waypoints != null);
					}
					if (done) {
						break;
					}
					processor.update(simulation);
					reference.update(simulation);
				}
				for (int j = 0; j < jobs; j++) {
					final CPathfindingEquivalenceTest.Result expected = referenceResults.get(j);
					final CPathfindingEquivalenceTest.Result actual = results.get(j);
					assertNotNull(expected.waypoints, "search did not finish");
					assertNotNull(actual.waypoints, "search did not finish");
					assertEquals(expected.reachesGoal, actual.reachesGoal, "map " + map + " round " + round + " job " + j);
					assertEquals(expected.waypoints.size(), actual.waypoints.size(),
							"map " + map + " round " + round + " job " + j);
					for (int p = 0; p < expected.waypoints.size(); p++) {
						assertEquals(Float.floatToIntBits(expected.waypoints.get(p).x),
								Float.floatToIntBits(actual.waypoints.get(p).x), "map " + map + " job " + j);
						assertEquals(Float.floatToIntBits(expected.waypoints.get(p).y),
								Float.floatToIntBits(actual.waypoints.get(p).y), "map " + map + " job " + j);
					}
					paths++;
					if (!expected.reachesGoal) {
						blocked++;
					}
				}
				// some units move before the next round: the gathered squares must not outlive the step
				for (int m = 0; m < 1 + random.nextInt(8); m++) {
					final CUnit unit = units.get(random.nextInt(units.size()));
					final float x = Math.max(1,
							Math.min((width * CELL) - 1, unit.getX() + (random.nextFloat() * 3 * CELL) - CELL));
					final float y = Math.max(1,
							Math.min((height * CELL) - 1, unit.getY() + (random.nextFloat() * 3 * CELL) - CELL));
					final float prevX = unit.getX();
					final float prevY = unit.getY();
					place(unit, x, y);
					collision.translate(unit, x - prevX, y - prevY);
				}
			}
		}
		System.out.println("crowd equivalence: " + paths + " paths, " + blocked + " do not reach the goal");
	}
}
