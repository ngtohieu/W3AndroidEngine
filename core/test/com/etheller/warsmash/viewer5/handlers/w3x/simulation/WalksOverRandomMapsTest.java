package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Units of three players ordered about on random maps: moves, attack-moves, follows, fights, orders onto blocked and
 * walled off ground, terrain that changes meanwhile. With the two-stage search off each place of each unit in each step
 * is what it was before that search was built into the walk, but for the chasers, which since then search again at once
 * after a cheap search, for units shut in by standing ones, which no longer take themselves for a unit that holds
 * them up, for units sent far to a point that others have taken, which find a way as good with fewer points, and for
 * the turns the searches of the three players take; the number stands for all of them.
 */
class WalksOverRandomMapsTest extends SimulationTestWorld {
	private static final int MAPS = 60;
	private static final int UNITS = 45;
	private static final int STEPS = 360;
	private static final long PLACES = 1378892564857160513L;

	private void randomMap(final Random random) {
		final int blocks = 100 + random.nextInt(400);
		for (int i = 0; i < blocks; i++) {
			final int x = random.nextInt(CELLS - 8);
			final int y = random.nextInt(CELLS - 8);
			trees(x, y, x + random.nextInt(7), y + random.nextInt(7));
		}
		for (int i = random.nextInt(4); i > 0; i--) {
			final int at = 20 + random.nextInt(CELLS - 40);
			final int gap = random.nextInt(CELLS - 12);
			for (int cell = 0; cell < CELLS; cell++) {
				if ((cell < gap) || (cell > (gap + 5))) {
					this.grid.setCellPathing(at, cell, PathingFlags.UNWALKABLE);
				}
			}
		}
	}

	private long walk(final int seed) throws Exception {
		setUp();
		TestObjects.set(this.types.get(GIANT), "collisionSize", 32f);
		final Random random = new Random(seed);
		randomMap(random);
		final List<CUnit> units = new ArrayList<>();
		for (int i = 0; i < UNITS; i++) {
			units.add(create((i % 4) == 3 ? GIANT : MURLOC, i % 3, 400 + random.nextInt((int) SIZE - 800),
					400 + random.nextInt((int) SIZE - 800)));
		}
		long sum = 1;
		for (int step = 0; step < STEPS; step++) {
			if ((step % 60) == 0) {
				final float x = 300 + random.nextInt((int) SIZE - 600);
				final float y = 300 + random.nextInt((int) SIZE - 600);
				for (final CUnit unit : units) {
					if (unit.isDead()) {
						continue;
					}
					switch (random.nextInt(6)) {
					case 0:
						unit.order(this.game, OrderIds.move, units.get(random.nextInt(UNITS)));
						break;
					case 1:
						unit.order(this.game, OrderIds.attack, units.get(random.nextInt(UNITS)));
						break;
					case 2:
						unit.order(this.game, OrderIds.attack, new AbilityPointTarget(x, y));
						break;
					case 3:
						break;
					default:
						unit.order(this.game, OrderIds.move,
								new AbilityPointTarget(x + random.nextInt(400), y + random.nextInt(400)));
						break;
					}
				}
			}
			if ((step % 90) == 45) {
				final int x = random.nextInt(CELLS - 8);
				final int y = random.nextInt(CELLS - 8);
				trees(x, y, x + 5, y + 5);
			}
			this.game.update();
			for (final CUnit unit : units) {
				sum = (sum * 1_000_003L) ^ Float.floatToIntBits(unit.getX());
				sum = (sum * 1_000_003L) ^ Float.floatToIntBits(unit.getY());
			}
		}
		return sum;
	}

	@Test
	void switchedOffTheWalksAreThoseOfBefore() throws Exception {
		long sum = 1;
		for (int seed = 0; seed < MAPS; seed++) {
			sum = (sum * 1_000_003L) ^ walk(seed);
		}
		assertEquals(PLACES, sum);
	}
}
