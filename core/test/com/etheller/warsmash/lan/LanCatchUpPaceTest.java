package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

import net.warsmash.lan.protocol.LanData.CmdEntry;
import net.warsmash.lan.protocol.LanData.PresenceEntry;
import net.warsmash.lan.protocol.LanData.TurnData;

/**
 * A client's frames against a host that releases a two step turn every 100 ms over a network with jitter: how far the
 * game is behind, how long it stands still for a turn that is not there yet, and how evenly it plays.
 */
class LanCatchUpPaceTest {
	private static final long MILLI = 1_000_000L;
	private static final long FRAME = 16_666_667L;
	private static final double STEP = 50.0 * MILLI;
	private static final int SECONDS = 60;

	/** One game: the real turn manager, with the frame loop of the viewer around it. */
	private static final class Client implements LockstepTurnManager.Turns, LockstepTurnManager.Game {
		private final boolean threaded;
		private final double pace;
		private final int jitterMillis;
		private final Random random;
		private final ArrayDeque<TurnData> arrived = new ArrayDeque<>();
		private final ArrayDeque<Long> dueTimes = new ArrayDeque<>();
		private final LockstepTurnManager manager = new LockstepTurnManager(this, this, 100, () -> this.now);
		private long now;
		private long lastArrival;
		private int turnsSent;
		private int turnsArrived;
		private int tick;
		private double time;
		private int credits;

		private final double[] delayOfSecond = new double[SECONDS];
		private final int[] framesOfSecond = new int[SECONDS];
		private final int[] waitOfSecond = new int[SECONDS];
		private final long[] stepTimes = new long[SECONDS * 40];

		/**
		 * @param threaded whether the steps are made on the simulation's own thread, which asks for extra steps after
		 *                 each step instead of once a frame
		 * @param pace     the steps the device's frames make due, as a share of real time
		 */
		Client(final boolean threaded, final double pace, final int jitterMillis, final int seed) {
			this.random = new Random(seed);
			this.threaded = threaded;
			this.pace = pace;
			this.jitterMillis = jitterMillis;
			// with the turn released as the game starts, six steps wait
			for (int i = 0; i < 2; i++) {
				this.arrived.add(turn(this.turnsArrived++));
				this.turnsSent++;
			}
		}

		private static TurnData turn(final int n) {
			return new TurnData(n, 2, new ArrayList<CmdEntry>(), new ArrayList<PresenceEntry>());
		}

		Client play() {
			long nextTurn = 0;
			for (; this.now < (SECONDS * 1000L * MILLI); this.now += FRAME) {
				while (nextTurn <= this.now) {
					final long arrival = nextTurn + (this.jitterMillis == 0 ? 0
							: (long) (this.random.nextDouble() * this.jitterMillis * MILLI));
					// the connection keeps the order: a late turn holds up those behind it
					this.lastArrival = Math.max(this.lastArrival, arrival);
					this.dueTimes.add(this.lastArrival);
					this.turnsSent++;
					nextTurn += 100 * MILLI;
				}
				while (!this.dueTimes.isEmpty() && (this.dueTimes.peek() <= this.now)) {
					this.dueTimes.remove();
					this.arrived.add(turn(this.turnsArrived++));
				}
				this.time += FRAME * this.pace;
				final boolean waited = this.threaded ? threadedFrame() : frame();
				final int second = (int) (this.now / (1000 * MILLI));
				this.framesOfSecond[second]++;
				this.delayOfSecond[second] += ((this.turnsSent * 2) - this.tick) * 50.0;
				this.waitOfSecond[second] += waited ? 1 : 0;
			}
			return this;
		}

		/** As the viewer makes a frame's steps on the render thread. */
		private boolean frame() {
			boolean waited = false;
			while (this.time >= STEP) {
				if (this.manager.getLatestCompletedTurn() < this.tick) {
					waited = true;
					break;
				}
				this.time -= STEP;
				step();
			}
			if (this.time > (STEP * 3)) {
				this.time = 0;
			}
			for (int extra = this.manager.extraSteps(); extra > 0; extra--) {
				if (this.manager.getLatestCompletedTurn() < this.tick) {
					break;
				}
				step();
			}
			return waited;
		}

		/** As the simulation's own thread makes the steps the frame granted. */
		private boolean threadedFrame() {
			final int due = (int) (this.time / STEP);
			this.time -= due * STEP;
			this.credits = Math.min(20, this.credits + due);
			while (this.credits > 0) {
				if (this.manager.getLatestCompletedTurn() < this.tick) {
					if (this.credits > 3) {
						this.credits = 0;
					}
					return true;
				}
				step();
				if (this.credits <= 1) {
					this.credits += this.manager.extraSteps();
				}
				this.credits--;
			}
			return false;
		}

		private void step() {
			this.stepTimes[this.tick] = this.now;
			this.tick++;
			this.manager.turnCompleted(this.tick);
		}

		double delay(final int fromSecond, final int toSecond) {
			double sum = 0;
			int frames = 0;
			for (int i = fromSecond; i < toSecond; i++) {
				sum += this.delayOfSecond[i];
				frames += this.framesOfSecond[i];
			}
			return sum / frames;
		}

		/** How long the game stood still for a turn, in milliseconds. */
		long waited(final int fromSecond, final int toSecond) {
			long frames = 0;
			for (int i = fromSecond; i < toSecond; i++) {
				frames += this.waitOfSecond[i];
			}
			return (frames * FRAME) / MILLI;
		}

		/** The most steps played within any 200 ms; an even game plays four or five. */
		int mostStepsIn200Millis(final int fromSecond) {
			int most = 0;
			for (int i = 0, first = 0; i < this.tick; i++) {
				while ((this.stepTimes[i] - this.stepTimes[first]) >= (200 * MILLI)) {
					first++;
				}
				if (this.stepTimes[first] >= (fromSecond * 1000L * MILLI)) {
					most = Math.max(most, (i - first) + 1);
				}
			}
			return most;
		}

		@Override
		public TurnData poll() {
			return this.arrived.poll();
		}

		@Override
		public int queuedSteps() {
			return this.arrived.size() * 2;
		}

		@Override
		public void processed(final int turn) {
		}

		@Override
		public void checksum(final int tick, final int crc) {
		}

		@Override
		public void leave() {
		}

		@Override
		public int tick() {
			return this.tick;
		}

		@Override
		public int checksum() {
			return 0;
		}

		@Override
		public boolean ended() {
			return false;
		}

		@Override
		public CPlayerUnitOrderListener player(final int slot) {
			return null;
		}

		@Override
		public int slotOf(final int participant) {
			return -1;
		}
	}

	/** The same sixty seconds on twenty networks, half of the games with the simulation on its own thread. */
	private static List<Client> games(final double pace, final int jitterMillis) {
		final List<Client> games = new ArrayList<>();
		for (int seed = 0; seed < 20; seed++) {
			games.add(new Client((seed & 1) == 0, pace, jitterMillis, seed).play());
		}
		return games;
	}

	@Test
	void aClientSixStepsBehindGetsTwoStepsOfDelayBackWithoutHurryingOrWaiting() {
		for (final int jitter : new int[] { 0, 20, 60 }) {
			for (final Client game : games(1.0, jitter)) {
				assertTrue(game.delay(0, 1) > 200, "it starts behind");
				final double delay = game.delay(20, SECONDS);
				assertTrue(delay < 170, "delay " + delay + " ms with a jitter of " + jitter);
				assertTrue(game.waited(0, SECONDS) == 0, "waits with a jitter of " + jitter);
				final int most = game.mostStepsIn200Millis(0);
				assertTrue(most <= 5, most + " steps in 200 ms with a jitter of " + jitter);
			}
		}
	}

	@Test
	void aStrongJitterKeepsTheStepsItNeeds() {
		double delay = 0;
		long waited = 0;
		final List<Client> games = games(1.0, 150);
		for (final Client game : games) {
			delay += game.delay(20, SECONDS);
			waited += game.waited(0, SECONDS);
			final int most = game.mostStepsIn200Millis(0);
			assertTrue(most <= 5, most + " steps in 200 ms");
		}
		assertTrue((delay / games.size()) < 230, "delay " + (delay / games.size()));
		assertTrue((waited / games.size()) < 50, "waited " + (waited / games.size()) + " ms of a minute");
	}

	@Test
	void aClientATenthTooSlowKeepsUpEvenly() {
		for (final int jitter : new int[] { 0, 20, 60 }) {
			for (final Client game : games(0.9, jitter)) {
				final double delay = game.delay(20, SECONDS);
				assertTrue(delay < 270, "delay " + delay + " ms with a jitter of " + jitter);
				assertTrue(game.waited(0, SECONDS) == 0, "waits with a jitter of " + jitter);
				// it starts at the limit of the fast catch-up, which the first second may still use
				final int most = game.mostStepsIn200Millis(1);
				assertTrue(most <= 6, most + " steps in 200 ms with a jitter of " + jitter);
			}
		}
	}

	@Test
	void aClientATenthTooSlowPlaysEvenlyOnANetworkWithStrongJitter() {
		double delay = 0;
		final List<Client> games = games(0.9, 150);
		for (final Client game : games) {
			delay += game.delay(20, SECONDS);
			assertTrue(game.waited(0, SECONDS) < 100, "waited " + game.waited(0, SECONDS) + " ms of a minute");
			final int most = game.mostStepsIn200Millis(1);
			assertTrue(most <= 6, most + " steps in 200 ms");
		}
		assertTrue((delay / games.size()) < 310, "delay " + (delay / games.size()));
	}
}
