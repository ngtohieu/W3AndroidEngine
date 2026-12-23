package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

public class CEventListsTest {
	@Test
	public void registrationMadeWhileFiringWaitsForTheNextEvent() {
		final List<String> registered = new ArrayList<>(Arrays.asList("a", "b"));
		final List<String> fired = new ArrayList<>();
		for (final String event : CEventLists.firing(registered)) {
			fired.add(event);
			if (event.equals("a")) {
				registered.add("late");
			}
		}
		assertEquals(Arrays.asList("a", "b"), fired);

		fired.clear();
		for (final String event : CEventLists.firing(registered)) {
			fired.add(event);
		}
		assertEquals(Arrays.asList("a", "b", "late"), fired);
	}

	@Test
	public void registrationRemovedWhileFiringDoesNotFire() {
		final List<String> registered = new ArrayList<>(Arrays.asList("a", "b", "c"));
		final List<String> fired = new ArrayList<>();
		for (final String event : CEventLists.firing(registered)) {
			fired.add(event);
			if (event.equals("a")) {
				registered.remove("b");
			}
		}
		assertEquals(Arrays.asList("a", "c"), fired);
	}

	@Test
	public void handlerRemovingSeveralRegistrationsDoesNotBreakTheWalk() {
		final List<String> registered = new ArrayList<>(Arrays.asList("a", "b", "c", "d"));
		final List<String> fired = new ArrayList<>();
		for (final String event : CEventLists.firing(registered)) {
			fired.add(event);
			if (event.equals("a")) {
				registered.remove("a");
				registered.remove("b");
				registered.remove("c");
			}
		}
		assertEquals(Arrays.asList("a", "d"), fired);
	}

	@Test
	public void newestFirstWalkSkipsRegistrationsRemovedWhileFiring() {
		final List<String> registered = new ArrayList<>(Arrays.asList("a", "b", "c", "d"));
		final List<String> fired = new ArrayList<>();
		for (final String event : CEventLists.firingNewestFirst(registered)) {
			fired.add(event);
			if (event.equals("d")) {
				registered.remove("d");
				registered.remove("b");
				registered.remove("a");
			}
		}
		assertEquals(Arrays.asList("d", "c"), fired);
	}

	private static final class Counted {
		private static int compared;

		@Override
		public boolean equals(final Object other) {
			compared++;
			return this == other;
		}

		@Override
		public int hashCode() {
			return 0;
		}
	}

	@Test
	void aLongListIsNotSearchedForEachRegistration() {
		final List<Counted> registered = new ArrayList<>();
		for (int i = 0; i < 2000; i++) {
			registered.add(new Counted());
		}
		Counted.compared = 0;
		int ran = 0;
		for (final Counted event : CEventLists.firingNewestFirst(registered)) {
			assertSame(registered.get(registered.size() - 1 - ran), event);
			ran++;
		}
		assertEquals(2000, ran);
		assertEquals(0, Counted.compared);
	}
}
