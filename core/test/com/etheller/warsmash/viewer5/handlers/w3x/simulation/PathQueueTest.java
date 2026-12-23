package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttackMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;

/** Which path searches wait in the queues, and whose turn it is. */
class PathQueueTest {
	private static final int CELLS = 200;

	/** Lanes between long walls with the gaps at their ends, so that a way through all of them is a long search. */
	private static WalkingWorld windingWorld() throws IOException {
		final short wall = (short) (PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE);
		final short[] cells = new short[CELLS * CELLS];
		for (int x = 20; x < CELLS; x += 20) {
			for (int y = 0; y < CELLS; y++) {
				if (((x / 20) % 2) == 0 ? (y >= 8) : (y < (CELLS - 8))) {
					cells[(y * CELLS) + x] = wall;
				}
			}
		}
		return new WalkingWorld(CELLS, cells);
	}

	private static CUnit unit(final WalkingWorld world, final int side, final int place) {
		return world.unit(side, 100 + ((place % 8) * 60), 400 + ((place / 8) * 60) + (side * 1200), 0, 270, 16f, 0.6f, 1f);
	}

	private static void orderFar(final WalkingWorld world, final CUnit unit) {
		world.order(unit, new AbilityPointTarget((CELLS * 32) - 200, 1000 + (unit.getHandleId() * 40)));
	}

	private static int queued(final WalkingWorld world, final int side) {
		final CPathfindingProcessor processor = world.simulation.getPathfindingProcessors()[side];
		return processor == null ? 0 : processor.queueLength();
	}

	@Test
	void theSearchOfAUnitThatNoLongerWalksLeavesTheQueue() throws IOException {
		final WalkingWorld world = windingWorld();
		final List<CUnit> units = new ArrayList<>();
		for (int i = 0; i < 8; i++) {
			units.add(unit(world, 0, i));
			orderFar(world, units.get(i));
		}
		world.step();
		final int before = queued(world, 0);
		assertTrue(before >= 6, "queued " + before);
		for (int i = 2; i < 8; i++) {
			world.halt(units.get(i));
		}
		assertEquals(before - 6, queued(world, 0));
	}

	@Test
	void theSearchOfAUnitTakenOutOfTheGameLeavesTheQueue() throws IOException {
		final WalkingWorld world = windingWorld();
		final List<CUnit> units = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			units.add(unit(world, 0, i));
			orderFar(world, units.get(i));
		}
		world.step();
		final int before = queued(world, 0);
		TestObjects.set(world.simulation.getPlayer(0), "foodWaiters", new HashMap<>());
		TestObjects.set(units.get(3), "life", 0f);
		units.get(3).onRemove(world.simulation);
		assertEquals(before - 1, queued(world, 0));
	}

	@Test
	void aSearchAskedForByAnEarlierOwnerLeavesItsQueue() throws IOException {
		final WalkingWorld world = windingWorld();
		final List<CUnit> units = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			units.add(unit(world, 0, i));
			orderFar(world, units.get(i));
		}
		world.step();
		final int before = queued(world, 0);
		TestObjects.set(units.get(5), "playerIndex", 1);
		world.order(units.get(5), new AbilityPointTarget(1200, 5000));
		world.step();
		assertTrue(world.simulation.getPathfindingProcessors()[0].getMoveQueue().stream()
				.noneMatch(job -> job.getIgnoreIntersectionsWithThisUnit() == units.get(5)));
		assertTrue(queued(world, 0) < before);
	}

	/** A move order given again and again (a player clicking on) lets the search under way go on. */
	@Test
	void theSameOrderGivenAgainDoesNotStartTheSearchOver() throws IOException {
		final WalkingWorld world = windingWorld();
		final CUnit unit = unit(world, 0, 0);
		orderFar(world, unit);
		world.step();
		final CPathfindingProcessor.PathfindingJob job = world.simulation.getPathfindingProcessors()[0].getMoveQueue()
				.get(0);
		unit.getMoveBehavior().reset(OrderIds.move,
				new AbilityPointTarget((CELLS * 32) - 200, 1000 + (unit.getHandleId() * 40)));
		unit.beginBehavior(world.simulation, unit.getMoveBehavior(), true);
		world.step();
		assertTrue(world.simulation.getPathfindingProcessors()[0].getMoveQueue().contains(job));
	}

	/** The same for an attack-move, unless the unit finds somebody to fight at the second order. */
	@Test
	void theSameAttackMoveGivenAgainDoesNotStartTheSearchOver() throws IOException {
		for (final boolean fights : new boolean[] { false, true }) {
			final WalkingWorld world = windingWorld();
			final CUnit unit = unit(world, 0, 0);
			orderFar(world, unit);
			final CBehaviorAttackMove attackMove = new CBehaviorAttackMove(unit);
			attackMove.reset(new AbilityPointTarget((CELLS * 32) - 200, 1000));
			WalkingWorld.setBehavior(unit, attackMove.update(world.simulation));
			world.step();
			final CPathfindingProcessor.PathfindingJob job = world.simulation.getPathfindingProcessors()[0]
					.getMoveQueue().get(0);
			attackMove.reset(new AbilityPointTarget((CELLS * 32) - 200, 1000));
			unit.beginBehavior(world.simulation, attackMove, true);
			if (fights) {
				unit.beginBehavior(world.simulation, unit.orders.defaultBehavior, true);
				assertEquals(0, queued(world, 0));
				continue;
			}
			WalkingWorld.setBehavior(unit, attackMove.update(world.simulation));
			world.step();
			assertTrue(world.simulation.getPathfindingProcessors()[0].getMoveQueue().contains(job));
		}
	}

	@Test
	void aWalkBegunAgainAtOnceKeepsItsPlace() throws IOException {
		final WalkingWorld world = windingWorld();
		final List<CUnit> units = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			units.add(unit(world, 0, i));
			orderFar(world, units.get(i));
		}
		world.step();
		world.halt(units.get(2));
		orderFar(world, units.get(2));
		world.step();
		final List<CPathfindingProcessor.PathfindingJob> queue = world.simulation.getPathfindingProcessors()[0]
				.getMoveQueue();
		int place = -1;
		int next = -1;
		for (int i = 0; i < queue.size(); i++) {
			place = queue.get(i).getIgnoreIntersectionsWithThisUnit() == units.get(2) ? i : place;
			next = queue.get(i).getIgnoreIntersectionsWithThisUnit() == units.get(3) ? i : next;
		}
		assertTrue((place >= 0) && (place < next), place + " before " + next);
	}

	/** One side's crowd does not hold up the others: each waits for a search of every other side at most. */
	@Test
	void theFloodOfOneSideDoesNotStarveTheOthers() throws IOException {
		final WalkingWorld world = windingWorld();
		for (int i = 0; i < 40; i++) {
			orderFar(world, unit(world, 0, i));
		}
		final CUnit[] single = new CUnit[4];
		for (int side = 1; side < 4; side++) {
			single[side] = unit(world, side, 0);
			orderFar(world, single[side]);
		}
		world.step();
		final int crowd = queued(world, 0);
		for (int step = 0; (step < 400)
				&& ((queued(world, 1) + queued(world, 2) + queued(world, 3)) > 0); step++) {
			world.step();
		}
		assertEquals(0, queued(world, 1) + queued(world, 2) + queued(world, 3));
		assertTrue((crowd - queued(world, 0)) <= 4, "the crowd got " + (crowd - queued(world, 0)));
		assertTrue(queued(world, 0) > 30);
	}
}
