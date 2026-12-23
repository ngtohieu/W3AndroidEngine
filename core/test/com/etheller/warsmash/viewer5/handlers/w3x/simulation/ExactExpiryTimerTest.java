package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CExactExpiry;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/** An expiry takes the same timer for one end after the other; each end still comes once and at its own time. */
class ExactExpiryTimerTest {
	private final List<Double> ends = new ArrayList<>();
	private final CExactExpiry expiry = new CExactExpiry();
	private CSimulation game;
	private int restarts;

	private void end(final CSimulation simulation) {
		this.ends.add(CTimer.currentTime(simulation));
		if (this.restarts > 0) {
			this.restarts--;
			this.expiry.start(simulation, 0.03f);
			this.expiry.check(simulation, ExactExpiryTimerTest::end, this);
		}
		else {
			this.expiry.never(simulation);
		}
	}

	private void steps(final int count) {
		for (int i = 0; i < count; i++) {
			if (this.expiry.check(this.game, ExactExpiryTimerTest::end, this)) {
				end(this.game);
			}
			this.game.update();
		}
	}

	@Test
	void eachEndComesOnceAndAtItsTime() throws Exception {
		this.game = new StepBenchWorld(0).game;
		final double from = CTimer.currentTime(this.game);
		this.expiry.start(this.game, 0.13f);
		steps(3);
		assertEquals(1, this.ends.size());
		assertEquals(from + 0.13, this.ends.get(0), 1e-4);

		// ended early while its timer waits in the queue, and begun again
		this.expiry.start(this.game, 0.02f);
		this.expiry.check(this.game, ExactExpiryTimerTest::end, this);
		this.expiry.cancel(this.game);
		final double again = CTimer.currentTime(this.game);
		this.expiry.start(this.game, 0.08f);
		steps(4);
		assertEquals(2, this.ends.size());
		assertEquals(again + 0.08, this.ends.get(1), 1e-4);

		// begun again by its own end, within the same step
		this.restarts = 2;
		final double chain = CTimer.currentTime(this.game);
		this.expiry.start(this.game, 0.01f);
		steps(4);
		assertEquals(5, this.ends.size());
		assertEquals(chain + 0.01, this.ends.get(2), 1e-4);
		assertEquals(chain + 0.04, this.ends.get(3), 1e-4);
		assertEquals(chain + 0.07, this.ends.get(4), 1e-4);
	}
}
