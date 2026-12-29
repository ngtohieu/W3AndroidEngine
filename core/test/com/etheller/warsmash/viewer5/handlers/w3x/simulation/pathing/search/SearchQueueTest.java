package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search.PlayerSearches.Kind;

/** Which search goes when, and how soon a unit searches again. */
class SearchQueueTest {
	private static List<Integer> tick(final SearchPot<Integer> pot, final int nodes) {
		pot.reset();
		final List<Integer> ran = new ArrayList<>();
		for (Integer next = pot.takeNext(); next != null; next = pot.takeNext()) {
			ran.add(next);
			pot.use(nodes);
		}
		return ran;
	}

	@Test
	void unitsWaitForTheBudgetInTheirOrder() {
		final SearchPot<Integer> pot = new SearchPot<>(299);
		for (int unit = 1; unit <= 12; unit++) {
			pot.put(unit, unit);
		}
		assertEquals(Arrays.asList(1, 2, 3), tick(pot, 100));
		assertEquals(Arrays.asList(4, 5, 6), tick(pot, 100));
		assertEquals(6, pot.size());
	}

	@Test
	void aSearchStartsWhileThePotIsNotOverItsLimit() {
		final SearchPot<Integer> pot = new SearchPot<>(300);
		for (int unit = 1; unit <= 6; unit++) {
			pot.put(unit, unit);
		}
		assertEquals(Arrays.asList(1, 2, 3, 4), tick(pot, 100));
	}

	private static String startsIn(final Kind kind, final int nodes) {
		final PlayerSearches<Integer> searches = new PlayerSearches<>();
		for (int unit = 0; unit < 9; unit++) {
			searches.get(kind).put(unit, unit);
		}
		final StringBuilder starts = new StringBuilder();
		for (int tick = 6; tick < 12; tick++) {
			searches.beginTick(tick);
			int count = 0;
			while (searches.get(kind).takeNext() != null) {
				searches.get(kind).use(nodes);
				count++;
			}
			starts.append(count);
		}
		return starts.toString();
	}

	@Test
	void eachPotHasItsLimitAndIsEmptiedAfterItsTicks() {
		assertEquals("222210", startsIn(Kind.LOCAL, 1100));
		assertEquals("202020", startsIn(Kind.CHEAP_LONG, 900));
		assertEquals("202020", startsIn(Kind.LONG_TO_UNIT, 300));
		assertEquals("200200", startsIn(Kind.LONG, 800));
	}

	@Test
	void aSearchThatHasBegunRunsToItsEnd() {
		final SearchPot<Integer> pot = new SearchPot<>(300);
		pot.put(1, 1);
		pot.put(2, 2);
		assertEquals(Arrays.asList(1), tick(pot, 5000));
		assertEquals(5000, pot.getUsed());
		assertNull(pot.takeNext());
	}

	@Test
	void aUnitOrderedAgainKeepsItsPlace() {
		final SearchPot<String> pot = new SearchPot<>(1);
		pot.put("A", "A");
		pot.put("B", "B");
		pot.put("C", "C");
		pot.put("B", "B again");
		assertEquals("A", pot.takeNext());
		assertEquals("B again", pot.takeNext());
		// taken back and ordered again before its turn: the same place
		pot.put("D", "D");
		pot.withdraw("C");
		assertEquals(1, pot.size());
		pot.put("C", "C again");
		assertEquals("C again", pot.takeNext());
		// taken back for good: nothing of it runs
		pot.withdraw("D");
		assertNull(pot.takeNext());
	}

	@Test
	void playersDoNotWaitForEachOther() {
		final PlayerSearches<Integer> first = new PlayerSearches<>();
		final PlayerSearches<Integer> second = new PlayerSearches<>();
		for (int unit = 0; unit < 100; unit++) {
			first.putLong(Kind.LONG, unit, unit);
		}
		first.beginTick(1);
		first.get(Kind.LONG).takeNext();
		first.get(Kind.LONG).use(1000000);
		assertNull(first.get(Kind.LONG).takeNext());
		second.putLong(Kind.LONG, 200, 200);
		second.beginTick(1);
		assertEquals(200, second.get(Kind.LONG).takeNext());
	}

	@Test
	void theQueueOfALongSearch() {
		assertEquals(Kind.LONG, PlayerSearches.longKind(PathSearchConstants.LONG_LIMIT_MOVE, false));
		assertEquals(Kind.LONG_TO_UNIT, PlayerSearches.longKind(PathSearchConstants.LONG_LIMIT_MOVE, true));
		assertEquals(Kind.CHEAP_LONG, PlayerSearches.longKind(150, true));
		final PlayerSearches<Integer> searches = new PlayerSearches<>();
		searches.putLong(Kind.LONG, 1, 1);
		searches.putLong(Kind.LONG_TO_UNIT, 1, 2);
		assertEquals(0, searches.get(Kind.LONG).size());
		assertEquals(2, searches.get(Kind.LONG_TO_UNIT).takeNext());
	}

	/** Ticks of the searches of a unit that chases a target whose cell is given for each tick. */
	private static List<Integer> chase(final int[] targetCells, final int nodes) {
		final List<Integer> searches = new ArrayList<>();
		int searchedCell = targetCells[0];
		int lastTick = 0;
		for (int tick = 1; tick < targetCells.length; tick++) {
			if (SearchGap.isInOtherSquare(searchedCell, 0, targetCells[tick], 0)
					&& SearchGap.isOver(tick - lastTick, SearchGap.wasCheapLong(nodes))) {
				searches.add(tick);
				searchedCell = targetCells[tick];
				lastTick = tick;
			}
		}
		return searches;
	}

	@Test
	void aChaserSearchesAgainWhenTheTargetComesIntoAnotherSquare() {
		final int[] inside = new int[67];
		for (int tick = 0; tick < inside.length; tick++) {
			inside[tick] = 4 + (tick % 2);
		}
		assertTrue(chase(inside, 100).isEmpty());

		final int[] crossing = new int[40];
		Arrays.fill(crossing, 0, 5, 5);
		Arrays.fill(crossing, 5, 40, 6);
		assertEquals(Arrays.asList(10), chase(crossing, 100));
		// the last search was a cheap one: at once
		assertEquals(Arrays.asList(5), chase(crossing, 31));

		final int[] running = new int[41];
		for (int tick = 0; tick < running.length; tick++) {
			running[tick] = (tick / 7) * 2;
		}
		assertEquals(Arrays.asList(10, 20, 30, 40), chase(running, 100));
	}

	@Test
	void aStoppedUnitStandsUntilTheGapIsOver() {
		int waited = 0;
		while (!SearchGap.isOver(3 + waited, SearchGap.isLocalCheap(500))) {
			waited++;
		}
		assertEquals(7, waited);
		assertTrue(SearchGap.isOver(3, SearchGap.isLocalCheap(63)));
		assertFalse(SearchGap.isLocalCheap(64));
		assertFalse(SearchGap.wasCheapLong(32));
	}
}
