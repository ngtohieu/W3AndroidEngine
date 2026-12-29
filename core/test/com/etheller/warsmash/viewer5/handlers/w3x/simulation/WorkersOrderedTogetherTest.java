package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;

/** Workers of one player that reach their sites in the same step: whose building is begun first. */
class WorkersOrderedTogetherTest extends BuildingTestWorld {
	private static final float APART = 512;

	private final List<Integer> begun = new ArrayList<>();
	private final List<Integer> beginTicks = new ArrayList<>();

	@Override
	void onEvent(final String name, final CUnit unit) {
		final int site = Math.round((unit.getY() - SITE_Y) / APART);
		// the listeners of all players are told
		if (name.equals("construct_start") && !this.begun.contains(site)) {
			this.begun.add(site);
			this.beginTicks.add(this.game.getGameTurnTick());
		}
	}

	/** Each on ground of its own: a building of the one before may still stand. */
	private float siteX = SITE_X - 1500;

	private void begin(final Race race, final int[] orders, final int stepsBetween) {
		prepare();
		this.siteX += 700;
		this.begun.clear();
		this.beginTicks.clear();
		final CUnit[] workers = new CUnit[orders.length];
		for (int i = 0; i < workers.length; i++) {
			workers[i] = unit(race.worker, OWNER, this.siteX - 400, SITE_Y + (i * APART));
		}
		run(2);
		for (final int i : orders) {
			assertTrue(workers[i].order(this.game, race.building.getValue(),
					new AbilityPointTarget(this.siteX, SITE_Y + (i * APART))));
			run(stepsBetween);
		}
		run(5 * SECOND);
	}

	private void lastOrderedFirst(final Race race) {
		begin(race, new int[] { 0, 1 }, 0);
		assertEquals(List.of(1, 0), this.begun);
		assertEquals(this.beginTicks.get(0) + 1, this.beginTicks.get(1));
		begin(race, new int[] { 1, 0 }, 0);
		assertEquals(List.of(0, 1), this.begun);
		begin(race, new int[] { 1, 0, 2 }, 0);
		assertEquals(List.of(2, 0, 1), this.begun);
		assertEquals(this.beginTicks.get(0) + 2, this.beginTicks.get(2));
	}

	@Test
	void theLastOrderedPeasantBeginsFirst() {
		lastOrderedFirst(Race.HUMAN);
	}

	@Test
	void theLastOrderedPeonBeginsFirst() {
		lastOrderedFirst(Race.ORC);
	}

	@Test
	void theLastOrderedWispBeginsFirst() {
		lastOrderedFirst(Race.NIGHT_ELF);
	}

	@Test
	void theLastOrderedAcolyteBeginsFirst() {
		lastOrderedFirst(Race.UNDEAD);
	}

	@Test
	void thoseOrderedInOtherStepsBeginAsTheyArrive() {
		begin(Race.HUMAN, new int[] { 1, 0 }, 1);
		assertEquals(List.of(1, 0), this.begun);
		assertEquals(this.beginTicks.get(0) + 1, this.beginTicks.get(1));
	}
}
