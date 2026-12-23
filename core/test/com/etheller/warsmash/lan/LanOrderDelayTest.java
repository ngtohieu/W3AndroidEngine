package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.etheller.warsmash.lan.LanStorm.Machine;

/**
 * What a player feels of the network: the time from an order to the step it is in, and how long the game stands still.
 * The times are the game's; {@code JAVA_TOOL_OPTIONS="-Dlan.storm.speed=1 -Dlan.delay.table=true"} writes the whole
 * table, measured at the game's own pace.
 */
class LanOrderDelayTest {
	private static final int SPEED = LanStorm.SPEED;

	private static final class Felt {
		final String name;
		final double middle;
		final double late;
		final double still;
		final double backlog;
		final double stepsPerTurn;

		Felt(final Machine m, final long from, final long frames, final long backlog, final double seconds,
				final double stepsPerTurn) {
			final List<Long> all = new ArrayList<Long>(m.orderDelays);
			Collections.sort(all);
			this.name = m.name;
			this.middle = (all.get(all.size() / 2) * (double) SPEED) / 1e6;
			this.late = (all.get((all.size() * 95) / 100) * (double) SPEED) / 1e6;
			this.still = ((m.stoodStillNanos - from) * (double) SPEED) / 1e6 / seconds;
			this.backlog = (m.backlogSeen - backlog) / (double) Math.max(1, m.framesSeen - frames);
			this.stepsPerTurn = stepsPerTurn;
		}

		@Override
		public String toString() {
			return String.format(Locale.ROOT,
					"%s: order %4.0f ms, one in twenty later than %4.0f, stands still %3.0f ms a second, backlog %.1f, "
							+ "%.2f steps a turn",
					this.name, this.middle, this.late, this.still, this.backlog, this.stepsPerTurn);
		}
	}

	/** One game with a guest link of so many ms there and back and jitter each way; the last guest may be slow. */
	private static List<Felt> game(final int players, final int roundTrip, final int jitter, final double loss,
			final double slowStepMillis, final int seconds) throws Exception {
		try (LanStorm storm = new LanStorm((roundTrip * 1000L) + jitter + players)) {
			storm.join(players, 0, 0, 0);
			for (int i = 1; i < players; i++) {
				storm.net.quality(i, roundTrip / 2 / SPEED, jitter / SPEED, loss);
			}
			storm.start();
			storm.awaitSteps(60, 20000);
			if (slowStepMillis > 0) {
				storm.machines.get(players - 1).stepNanos = (long) ((slowStepMillis * 1e6) / SPEED);
				storm.awaitSteps(100, 30000);
			}
			final long[] still = new long[players];
			final long[] frames = new long[players];
			final long[] backlog = new long[players];
			for (int i = 0; i < players; i++) {
				final Machine m = storm.machines.get(i);
				m.orderDelays.clear();
				still[i] = m.stoodStillNanos;
				frames[i] = m.framesSeen;
				backlog[i] = m.backlogSeen;
			}
			final long begun = System.nanoTime();
			final int turns = storm.machines.get(0).session.client().lastTurn();
			final int tick = storm.machines.get(0).tick;
			storm.sleep((seconds * 1000) / SPEED);
			final double passed = ((System.nanoTime() - begun) * (double) SPEED) / 1e9;
			final double stepsPerTurn = (storm.machines.get(0).tick - tick)
					/ (double) (storm.machines.get(0).session.client().lastTurn() - turns);
			final List<Felt> all = new ArrayList<Felt>();
			for (int i = 0; i < players; i++) {
				all.add(new Felt(storm.machines.get(i), still[i], frames[i], backlog[i], passed, stepsPerTurn));
			}
			assertTrue(storm.failures.isEmpty(), () -> storm.failures.toString());
			return all;
		}
	}

	private static void row(final String what, final List<Felt> felt) {
		for (final Felt f : felt) {
			System.out.println("DELAY " + what + "; " + f);
		}
	}

	/** Turns of two steps cost everybody 30 ms more, and those who wait for a slow player stood still in between. */
	@Test
	@Timeout(120)
	void aTurnIsOneStepAndASlowPlayerDoesNotMakeTheOthersStandStill() throws Exception {
		final List<Felt> felt = game(3, 10, 0, 0, 65, 100);
		for (final Felt f : felt) {
			assertTrue(f.stepsPerTurn < 1.1, f.toString());
		}
		assertTrue(felt.get(0).still < 100, felt.toString());
		assertTrue(felt.get(1).still < 100, felt.toString());
	}

	@Test
	@Timeout(1200)
	void table() throws Exception {
		if (!Boolean.getBoolean("lan.delay.table")) {
			return;
		}
		for (final int roundTrip : new int[] { 4, 20, 50, 100, 200, 400 }) {
			for (final int jitter : new int[] { 0, 20, 60, 150 }) {
				row("rtt " + roundTrip + " jitter " + jitter, game(2, roundTrip, jitter, 0, 0, 12));
			}
		}
		row("rtt 20 jitter 10 loss 2%", game(2, 20, 10, 0.02, 0, 12));
		for (final double slow : new double[] { 0, 40, 48, 55, 65, 80 }) {
			row("3 players, one makes a step in " + slow + " ms", game(3, 10, 5, 0, slow, 15));
		}
	}
}
