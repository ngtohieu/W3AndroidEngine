package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CGroupMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search.TwoStagePathing;

/** Units that walk with the two-stage path search switched on. */
class TwoStageWalkTest extends SimulationTestWorld {
	private static final War3ID WIDE = War3ID.fromString("hkni");

	private void switchedOn() throws Exception {
		setUp();
		TestObjects.set(type(WIDE, false, 1, 0, 0), "collisionSize", 32f);
		switchOn();
	}

	private void switchOn() {
		TestObjects.set(this.game, "twoStagePathing",
				new TwoStagePathing(this.grid, this.game.getWorldCollision(), PLAYERS));
	}

	private CUnit walker(final int owner, final float x, final float y) {
		return create(WISP, owner, x, y);
	}

	private void send(final CUnit unit, final float x, final float y) {
		assertTrue(unit.order(this.game, OrderIds.move, new AbilityPointTarget(x, y)));
	}

	private static boolean walks(final CUnit unit) {
		return unit.getCurrentBehavior() == unit.getMoveBehavior();
	}

	private int runUntilStopped(final CUnit unit, final int most) {
		run(1);
		int steps = 1;
		while (walks(unit) && (steps < most)) {
			run(1);
			steps++;
		}
		assertFalse(walks(unit), describe(unit) + " still walks");
		return steps;
	}

	private static double distance(final CUnit unit, final float x, final float y) {
		return StrictMath.hypot(unit.getX() - x, unit.getY() - y);
	}

	private static int longTick(final CUnit unit) {
		return (Integer) TestObjects.get(unit.getMoveBehavior().getLongWay(), "longTick");
	}

	private static int localTick(final CUnit unit) {
		return (Integer) TestObjects.get(unit.getMoveBehavior().getLongWay(), "localTick");
	}

	@Test
	void aLongWayRoundWallsIsWalkedInOneGo() throws Exception {
		for (final War3ID type : new War3ID[] { WISP, WIDE }) {
			switchedOn();
			trees(80, 0, 83, 200);
			trees(140, 60, 143, 255);
			final CUnit unit = create(type, OWNER, 1000, 1000);
			send(unit, 7000, 1500);
			final List<Integer> searches = new ArrayList<>();
			double walked = 0;
			int stood = 0;
			for (int step = 0; (step < 2000) && ((step == 0) || walks(unit)); step++) {
				final float x = unit.getX();
				final float y = unit.getY();
				run(1);
				if (!searches.contains(localTick(unit))) {
					searches.add(localTick(unit));
				}
				final double length = distance(unit, x, y);
				walked += length;
				if (walks(unit) && (length == 0)) {
					stood++;
				}
			}
			assertFalse(walks(unit));
			assertTrue(distance(unit, 7000, 1500) < 16, describe(unit));
			assertTrue(searches.size() > 10, searches.toString());
			assertTrue(stood <= 6, "stood for " + stood);
			assertTrue(walked < 20000, "walked " + walked);
		}
	}

	@Test
	void toAClosedYardAUnitWalksOnceAndStops() throws Exception {
		switchedOn();
		trees(100, 100, 121, 101);
		trees(100, 120, 121, 121);
		trees(100, 100, 101, 121);
		trees(120, 100, 121, 121);
		final CUnit unit = walker(OWNER, 1200, 111 * 32);
		send(unit, 105 * 32, 111 * 32);
		run(2);
		final int search = longTick(unit);
		final Set<Integer> pieces = new TreeSet<>();
		for (int step = 0; walks(unit); step++) {
			assertTrue(step < 400);
			pieces.add(localTick(unit));
			run(1);
		}
		assertEquals(search, longTick(unit));
		// four pieces of 512 at most, and no local search from the end of the last
		assertEquals(4, pieces.size());
		assertTrue(pieces.contains(localTick(unit)));
		// the middle of the last open squares before the wall
		assertEquals((98 * 32) + 16f, unit.getX(), 16f);
		assertEquals(111 * 32, unit.getY(), 64f);
		final float x = unit.getX();
		run(100);
		assertEquals(x, unit.getX());
		assertFalse(walks(unit));
	}

	private List<Float> secondPlayersWalk(final int othersSearches) throws Exception {
		switchedOn();
		trees(128, 0, 129, 120);
		for (int i = 0; i < othersSearches; i++) {
			// far away from the other player's unit, each with a search over the whole map
			send(walker(0, 300 + ((i % 25) * 100), 6000 + ((i / 25) * 100)), 6000 + ((i % 25) * 60), 300);
		}
		final CUnit unit = walker(1, 1000, 1000);
		send(unit, 3000, 2000);
		final List<Float> places = new ArrayList<>();
		for (int step = 0; step < 120; step++) {
			run(1);
			places.add(unit.getX());
			places.add(unit.getY());
		}
		assertFalse(walks(unit) && (distance(unit, 3000, 2000) > 1500), describe(unit));
		return places;
	}

	@Test
	void aPlayerDoesNotWaitForTheSearchesOfAnother() throws Exception {
		assertEquals(secondPlayersWalk(0), secondPlayersWalk(100));
	}

	private void crowd(final List<CUnit> units) {
		final Random random = new Random(3);
		for (int i = 0; i < 150; i++) {
			final int x = 40 + random.nextInt(CELLS - 90);
			final int y = random.nextInt(CELLS - 8);
			trees(x, y, x + random.nextInt(7), y + random.nextInt(7));
		}
		for (int i = 0; i < 60; i++) {
			units.add(create((i % 5) == 0 ? WIDE : WISP, i % 2, 200 + ((i % 6) * 120), 2000 + ((i / 6) * 120)));
		}
		for (int i = 0; i < 60; i++) {
			if ((i % 7) == 6) {
				assertTrue(units.get(i).order(this.game, OrderIds.move, units.get(i - 1)));
			}
			else {
				send(units.get(i), 7000 + ((i % 6) * 120), 3000 + ((i / 6) * 120));
			}
		}
	}

	private long sumOfWalk(final int saveAt) throws Exception {
		switchedOn();
		final List<CUnit> units = new ArrayList<>();
		crowd(units);
		long sum = 1;
		for (int step = 0; step < 700; step++) {
			if (step == saveAt) {
				assertTrue(this.game.getPathfindingQueueLength(0) > 0, "no search waits");
				saveAndLoad();
				assertNotNull(TestObjects.get(this.game, "twoStagePathing"));
			}
			this.game.update();
			for (final CUnit unit : this.game.getUnits()) {
				sum = (sum * 1_000_003L) ^ Float.floatToIntBits(unit.getX());
				sum = (sum * 1_000_003L) ^ Float.floatToIntBits(unit.getY());
			}
		}
		int across = 0;
		for (final CUnit unit : this.game.getUnits()) {
			across += unit.getX() > 5000 ? 1 : 0;
		}
		assertTrue(across > 55, across + " across");
		return sum;
	}

	@Test
	void theSameHappensAgainAndAfterASaveInTheMiddleOfTheSearches() throws Exception {
		final long sum = sumOfWalk(-1);
		assertEquals(sum, sumOfWalk(-1));
		assertEquals(sum, sumOfWalk(3));
	}

	@Test
	void aSaveFromBeforeTheSearchHasNoLongWay() throws Exception {
		setUp();
		final CUnit unit = walker(OWNER, 1000, 1000);
		send(unit, 3000, 1000);
		run(5);
		assertNull(TestObjects.get(unit.getMoveBehavior(), "longWay"));
		assertNull(TestObjects.get(this.game, "twoStagePathing"));
		// such a game goes on when the search is switched on for it
		switchOn();
		runUntilStopped(unit, 400);
		assertTrue(distance(unit, 3000, 1000) < 16);
	}

	@Test
	void aChaserSearchesTheLongWayAnewOnlyForAnotherSquare() throws Exception {
		switchedOn();
		final CUnit target = walker(OWNER, 5000, 3000);
		final CUnit unit = walker(OWNER, 1000, 1000);
		trees(60, 0, 61, 120);
		assertTrue(unit.order(this.game, OrderIds.move, target));
		run(3);
		final int first = longTick(unit);
		run(60);
		assertEquals(first, longTick(unit));
		send(target, 5000, 6500);
		int last = first;
		int squares = 0;
		for (int step = 0; step < 100; step++) {
			final boolean cheap = (Boolean) TestObjects.get(unit.getMoveBehavior().getLongWay(), "longWasCheap");
			run(1);
			if (longTick(unit) != last) {
				assertTrue(cheap || ((longTick(unit) - last) >= 10), last + " and " + longTick(unit));
				last = longTick(unit);
				squares++;
			}
		}
		assertTrue((squares >= 12) && (squares <= 25), squares + " searches");
	}

	private boolean isLeftToTheOtherSearch(final CUnit unit, final float x, final float y) {
		send(unit, x, y);
		run(2);
		final CPathfindingProcessor[] processors = (CPathfindingProcessor[]) TestObjects.get(this.game,
				"pathfindingProcessors");
		return processors[unit.getPlayerIndex()] != null;
	}

	@Test
	void whatWasMeasuredIsLeftToTheOtherSearch() throws Exception {
		switchedOn();
		trees(100, 100, 110, 110);
		assertFalse(isLeftToTheOtherSearch(walker(OWNER, 1000, 1000), 5000, 5000));
		assertTrue(isLeftToTheOtherSearch(walker(1, 1000, 1000), 105 * 32, 105 * 32), "blocked ground");
		walker(3, 2000, 2000);
		run(10);
		assertTrue(isLeftToTheOtherSearch(walker(2, 1000, 3000), 2000, 2000), "a place that is taken");
		final CUnit wanderer = walker(PLAYERS - 1, 6000, 1000);
		TestObjects.set(TestObjects.get(wanderer, "aggro"), "wanderer", true);
		assertTrue(isLeftToTheOtherSearch(wanderer, 6000, 5000), "a wandering neutral unit");
		for (int y = 100; y < 130; y++) {
			this.grid.setTerrainFlag((200 * 32) + 16, (y * 32) + 16, PathingFlags.UNWALKABLE, true);
		}
		assertTrue(isLeftToTheOtherSearch(walker(4, 199 * 32 - 500, 115 * 32), 7000, 115 * 32), "a wall a script made");
	}

	@Test
	void aBuildingOnTheWayIsWalkedRound() throws Exception {
		switchedOn();
		trees(90, 0, 91, 110);
		trees(90, 119, 91, 230);
		final CUnit unit = walker(OWNER, 1000, 115 * 32);
		send(unit, 5000, 115 * 32);
		run(20);
		final int search = longTick(unit);
		trees(90, 100, 91, 125);
		runUntilStopped(unit, 1200);
		assertTrue(distance(unit, 5000, 115 * 32) < 16, describe(unit));
		assertTrue(longTick(unit) > search);
	}

	@Test
	void aGroupSharesItsWayInLanes() throws Exception {
		switchedOn();
		trees(128, 0, 129, 150);
		final List<CUnit> units = new ArrayList<>();
		for (int i = 0; i < 12; i++) {
			units.add(walker(OWNER, 500 + ((i % 4) * 60), 1000 + ((i / 4) * 60)));
		}
		for (int i = 0; i < 12; i++) {
			send(units.get(i), 7000 + ((i % 4) * 110), 1000 + ((i / 4) * 124));
		}
		CGroupMove.linkMoving(units, true);
		run(1200);
		for (int i = 0; i < 12; i++) {
			assertTrue(distance(units.get(i), 7000 + ((i % 4) * 110), 1000 + ((i / 4) * 124)) < 40,
					describe(units.get(i)));
		}
	}

	/** On random maps as many units come to where they are sent as with the switch off. */
	@Test
	void unitsArriveOnRandomMaps() throws Exception {
		final int[] arrived = new int[2];
		for (int map = 0; map < 16; map++) {
			for (int on = 0; on < 2; on++) {
				setUp();
				if (on == 1) {
					switchOn();
				}
				final Random random = new Random(map);
				for (int i = 0; i < 300; i++) {
					final int x = 24 + random.nextInt(CELLS - 56);
					final int y = random.nextInt(CELLS - 8);
					trees(x, y, x + random.nextInt(7), y + random.nextInt(7));
				}
				final List<CUnit> units = new ArrayList<>();
				for (int i = 0; i < 40; i++) {
					units.add(walker(i % 2, 150 + ((i / 20) * 200), 700 + ((i % 20) * 330)));
				}
				final float[] goals = new float[80];
				for (int i = 0; i < 40; i++) {
					goals[i * 2] = SIZE - 150 - ((i / 20) * 200);
					goals[(i * 2) + 1] = 700 + (random.nextInt(20) * 330) + ((i / 20) * 100);
					send(units.get(i), goals[i * 2], goals[(i * 2) + 1]);
				}
				run(1100);
				for (int i = 0; i < 40; i++) {
					arrived[on] += distance(units.get(i), goals[i * 2], goals[(i * 2) + 1]) < 200 ? 1 : 0;
				}
			}
		}
		assertTrue(arrived[1] >= (arrived[0] - 6), arrived[1] + " arrived, " + arrived[0] + " with the switch off");
		assertTrue(arrived[1] > 600, arrived[1] + " arrived");
	}

	@Test
	void anotherOrderInTheMiddleOfAPieceIsWalkedToItsEnd() throws Exception {
		switchedOn();
		final CUnit unit = walker(OWNER, 1000, 1000);
		send(unit, 7000, 1000);
		run(12);
		assertTrue(unit.getMoveBehavior().getLongWay().goesOn());
		send(unit, 1500, 3000);
		runUntilStopped(unit, 400);
		assertTrue(distance(unit, 1500, 3000) < 16, describe(unit));
		send(unit, 7000, 3000);
		run(12);
		unit.setPathingDisabled(true);
		send(unit, 2500, 1000);
		runUntilStopped(unit, 400);
		assertTrue(distance(unit, 2500, 1000) < 16, describe(unit));
	}
}
