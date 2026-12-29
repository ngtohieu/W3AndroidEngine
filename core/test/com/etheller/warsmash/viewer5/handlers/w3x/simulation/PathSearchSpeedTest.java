package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search.TwoStagePathing;

/** Prints the time a step takes while 200 units cross a map of 256 x 256 cells with obstacles. */
class PathSearchSpeedTest extends SimulationTestWorld {
	private static final int ROUNDS = 8;
	private static final int STEPS = 900;

	private void cross(final String name, final boolean on) throws Exception {
		for (int round = 0; round < ROUNDS; round++) {
			setUp();
			if (on) {
				TestObjects.set(this.game, "twoStagePathing",
						new TwoStagePathing(this.grid, this.game.getWorldCollision(), PLAYERS));
			}
			final Random random = new Random(5);
			for (int i = 0; i < 350; i++) {
				final int x = 24 + random.nextInt(CELLS - 56);
				final int y = random.nextInt(CELLS - 8);
				trees(x, y, x + random.nextInt(7), y + random.nextInt(7));
			}
			final List<CUnit> units = new ArrayList<>();
			for (int i = 0; i < 200; i++) {
				units.add(create(MURLOC, i % 2, 100 + ((i / 50) * 100), 700 + ((i % 50) * 130)));
			}
			for (int i = 0; i < 200; i++) {
				units.get(i).order(this.game, OrderIds.move,
						new AbilityPointTarget(SIZE - 100 - ((i / 50) * 100), 700 + (((i * 7) % 50) * 130)));
			}
			final long[] times = new long[STEPS];
			for (int step = 0; step < STEPS; step++) {
				final long start = System.nanoTime();
				this.game.update();
				times[step] = System.nanoTime() - start;
			}
			long all = 0;
			long most = 0;
			for (final long time : times) {
				all += time;
				most = Math.max(most, time);
			}
			int arrived = 0;
			for (final CUnit unit : units) {
				arrived += unit.getX() > (SIZE - 600) ? 1 : 0;
			}
			System.out.printf("%s round %d: %.1f us a step, longest %.2f ms, %d across%n", name, round,
					all / 1e3 / STEPS, most / 1e6, arrived);
		}
	}

	@Test
	void switchedOff() throws Exception {
		cross("off", false);
	}

	@Test
	void switchedOn() throws Exception {
		cross("on", true);
	}
}
