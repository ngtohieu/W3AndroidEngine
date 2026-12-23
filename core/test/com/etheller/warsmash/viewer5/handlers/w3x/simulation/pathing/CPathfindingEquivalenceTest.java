package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWayGates;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;

/**
 * Runs the searches of this build's processor and of the main build's, kept as a test copy, side by side over random
 * terrain: the same search must end with the same path, point for point. The searches among units are the crowd test's.
 */
class CPathfindingEquivalenceTest {
	static final float CELL = 32f;
	static final float[] COLLISIONS = { 0f, 8f, 16f, 24f, 32f, 48f, 64f };
	static final MovementType[] MOVEMENTS = { MovementType.FOOT, MovementType.FOOT, MovementType.FOOT,
			MovementType.FLOAT, MovementType.FLY, MovementType.AMPHIBIOUS };

	static final class Result {
		List<CPathPoint> waypoints;
		boolean reachesGoal;
		float startX;
		float startY;
	}

	static final class RecordingMove extends CBehaviorMove {
		private final Result result;

		RecordingMove(final Result result) {
			super(null);
			this.result = result;
		}

		@Override
		public void pathFound(final CPathPoint searchedGoal, final List<CPathPoint> waypoints,
				final boolean reachesGoal, final CSimulation simulation) {
			this.result.waypoints = new ArrayList<>(waypoints);
			this.result.reachesGoal = reachesGoal;
		}
	}

	static PathingGrid grid(final int width, final int height, final short[] pathing) throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = width;
		wpm.getSize()[1] = height;
		wpm.setPathing(pathing);
		return new PathingGrid(wpm, new float[] { 0, 0 });
	}

	static short[] terrain(final Random random, final int width, final int height) {
		final short[] pathing = new short[width * height];
		final double density = random.nextDouble() * 0.4;
		for (int i = 0; i < pathing.length; i++) {
			if (random.nextDouble() < density) {
				pathing[i] = (short) (PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE);
			}
			else if (random.nextDouble() < density) {
				pathing[i] = PathingFlags.UNSWIMABLE;
			}
			else if (random.nextDouble() < (density / 4)) {
				pathing[i] = PathingFlags.UNFLYABLE;
			}
		}
		final int walls = random.nextInt(6);
		for (int wall = 0; wall < walls; wall++) {
			final boolean vertical = random.nextBoolean();
			final int at = random.nextInt(vertical ? width : height);
			final int gap = random.nextInt(vertical ? height : width);
			final int gapSize = 1 + random.nextInt(4);
			for (int i = 0; i < (vertical ? height : width); i++) {
				if ((i < gap) || (i >= (gap + gapSize))) {
					pathing[vertical ? ((i * width) + at) : ((at * width) + i)] = (short) (PathingFlags.UNWALKABLE
							| PathingFlags.UNBUILDABLE);
				}
			}
		}
		return pathing;
	}

	@Test
	void searchesLikeTheMainBuild() throws IOException {
		compare(false);
	}

	/** With the chain of clusters a search looks at less, and may take another way of about the same length. */
	@Test
	void searchesWithTheChainOfClustersFindAboutAsShortWays() throws IOException {
		compare(true);
	}

	private static double length(final float startX, final float startY, final List<CPathPoint> waypoints) {
		double total = 0;
		double x = startX;
		double y = startY;
		for (final CPathPoint point : waypoints) {
			total += Math.hypot(point.x - x, point.y - y);
			x = point.x;
			y = point.y;
		}
		return total;
	}

	private void compare(final boolean corridors) throws IOException {
		final Random random = new Random(20261113L);
		int paths = 0;
		int reached = 0;
		int multiTick = 0;
		for (int map = 0; map < 120; map++) {
			final int width = 12 + random.nextInt(70);
			final int height = 12 + random.nextInt(70);
			final PathingGrid grid = grid(width, height, terrain(random, width, height));
			final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, width * CELL, height * CELL),
					64f);
			final CSimulation simulation = TestObjects.allocate(CSimulation.class);
			TestObjects.set(simulation, "wayGates", new CWayGates());
			final CPathfindingProcessor.SharedGraph graph = new CPathfindingProcessor.SharedGraph();
			final MainPathfindingProcessor.SharedGraph referenceGraph = new MainPathfindingProcessor.SharedGraph();
			final CPathfindingProcessor[] processors = { new CPathfindingProcessor(grid, collision, graph),
					new CPathfindingProcessor(grid, collision, graph) };
			for (final CPathfindingProcessor each : processors) {
				each.regionCorridorsOff = !corridors;
			}
			final MainPathfindingProcessor[] reference = { new MainPathfindingProcessor(grid, collision, referenceGraph),
					new MainPathfindingProcessor(grid, collision, referenceGraph) };
			for (int round = 0; round < 3; round++) {
				final int jobs = 1 + random.nextInt(6);
				final List<Result> results = new ArrayList<>();
				final List<Result> referenceResults = new ArrayList<>();
				for (int job = 0; job < jobs; job++) {
					final float startX = random.nextFloat() * width * CELL;
					final float startY = random.nextFloat() * height * CELL;
					final float goalX = random.nextFloat() * width * CELL;
					final float goalY = random.nextFloat() * height * CELL;
					final float collisionSize = COLLISIONS[random.nextInt(COLLISIONS.length)];
					final MovementType movement = MOVEMENTS[random.nextInt(MOVEMENTS.length)];
					final boolean smoothing = random.nextBoolean();
					final int processor = random.nextInt(2);
					final Result result = new Result();
					final Result referenceResult = new Result();
					result.startX = startX;
					result.startY = startY;
					results.add(result);
					referenceResults.add(referenceResult);
					processors[processor].findNaiveSlowPath(null, null, startX, startY,
							new CPathPoint(goalX, goalY), movement, collisionSize, smoothing,
							new RecordingMove(result));
					reference[processor].findNaiveSlowPath(null, null, startX, startY, new CPathPoint(goalX, goalY),
							movement, collisionSize, smoothing, new RecordingMove(referenceResult));
				}
				final int[] referenceDone = new int[jobs];
				final int[] oursDone = new int[jobs];
				int tick = 0;
				for (; tick < 4000; tick++) {
					TestObjects.set(simulation, "gameTurnTick", tick);
					boolean done = true;
					for (int i = 0; i < jobs; i++) {
						done &= (results.get(i).waypoints != null) && (referenceResults.get(i).waypoints != null);
					}
					if (done) {
						break;
					}
					processors[0].update(simulation);
					reference[0].update(simulation);
					processors[1].update(simulation);
					reference[1].update(simulation);
					for (int i = 0; i < jobs; i++) {
						if (corridors) {
							if ((referenceResults.get(i).waypoints != null) && (referenceDone[i] == 0)) {
								referenceDone[i] = tick + 1;
							}
							if ((results.get(i).waypoints != null) && (oursDone[i] == 0)) {
								oursDone[i] = tick + 1;
							}
						}
						else {
							assertTrue((referenceResults.get(i).waypoints == null) || (results.get(i).waypoints != null),
									"map " + map + " round " + round + " job " + i
											+ " finished later than the one-budget search");
						}
					}
				}
				if (corridors) {
					// The chain of clusters is paid for in steps, and a search it sends back to the whole map pays twice.
					long ours = 0;
					long theirs = 0;
					for (int i = 0; i < jobs; i++) {
						ours += oursDone[i];
						theirs += referenceDone[i];
					}
					assertTrue(ours <= (theirs * 1.25) + jobs, "map " + map + " round " + round + " ticks " + ours
							+ " against " + theirs);
				}
				if (tick > 1) {
					multiTick++;
				}
				for (int i = 0; i < jobs; i++) {
					final Result expected = referenceResults.get(i);
					final Result actual = results.get(i);
					assertNotNull(expected.waypoints, "search did not finish");
					assertNotNull(actual.waypoints, "search did not finish");
					if (corridors) {
						// A search that looks at less gets further on the same step limit, so it may reach a goal the
						// limited one stops short of; the other way round is a miss.
						assertTrue(actual.reachesGoal || !expected.reachesGoal, "map " + map + " job " + i);
					}
					else {
						assertEquals(expected.reachesGoal, actual.reachesGoal, "map " + map + " job " + i);
					}
					if (corridors) {
						if (!expected.reachesGoal) {
							paths++;
							continue;
						}
						final double best = length(actual.startX, actual.startY, expected.waypoints);
						final double found = length(actual.startX, actual.startY, actual.waypoints);
						assertTrue(found <= (best * 1.15) + (2 * CELL), "map " + map + " job " + i + " way " + found
								+ " against " + best);
					}
					else {
						assertEquals(expected.waypoints.size(), actual.waypoints.size(), "map " + map + " job " + i);
						for (int p = 0; p < expected.waypoints.size(); p++) {
							assertEquals(Float.floatToIntBits(expected.waypoints.get(p).x),
									Float.floatToIntBits(actual.waypoints.get(p).x), "map " + map + " job " + i);
							assertEquals(Float.floatToIntBits(expected.waypoints.get(p).y),
									Float.floatToIntBits(actual.waypoints.get(p).y), "map " + map + " job " + i);
						}
					}
					paths++;
					if (expected.reachesGoal) {
						reached++;
					}
				}
				if (random.nextInt(4) == 0) {
					graph.beginSave();
					graph.endSave();
				}
			}
		}
		System.out.println("equivalence: " + paths + " paths, " + reached + " reach the goal, " + multiTick
				+ " rounds over several ticks");
	}
}
