package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.etheller.warsmash.lan.LanStorm.Machine;

/**
 * Long games of 2, 4, 8 and 12 machines with one trouble after the other, some of them two at once: bad links, silence,
 * a slow device, one that sleeps, one that gets another address, programs that die (the host's too, in the lobby, while
 * the game loads and in the game) and come back. After each one everybody plays one game again, with the same steps and
 * every order once, and what the network side holds has not grown.
 * <p>
 * A minute of the game's time each; {@code JAVA_TOOL_OPTIONS=-Dlan.endurance.minutes=60} plays an hour,
 * {@code -Dlan.endurance.seed=} another one, {@code -Dlan.endurance.players=} only the game of so many.
 */
class LanEnduranceTest {
	private static final int STEPS_PER_MINUTE = 1200;
	/** What a queue of the network side may hold in a game that runs well, however long it has run. */
	private static final int MOST_HELD = 60;

	private static int s(final double seconds) {
		return (int) ((seconds * 1000) / LanStorm.SPEED);
	}

	private static final class Endurance {
		private final LanStorm storm;
		private final Random random;
		private final int players;
		private final int steps;
		private final Map<String, Integer> troubles = new TreeMap<String, Integer>();
		private final Map<String, Integer> most = new TreeMap<String, Integer>();
		private int longest;

		Endurance(final long seed, final int players, final int minutes) throws Exception {
			this.storm = new LanStorm(seed);
			this.random = this.storm.random;
			this.players = players;
			this.steps = minutes * STEPS_PER_MINUTE;
		}

		void play() throws Exception {
			this.storm.slots = 12;
			this.storm.split = true;
			this.storm.announced = true;
			lobby();
			load();
			settle("the start");
			while (this.storm.machines.get(0).tick < this.steps) {
				final StringBuilder what = new StringBuilder();
				final int first = this.random.nextInt(this.players);
				what.append(trouble(first));
				if (this.random.nextInt(3) == 0) {
					this.storm.sleep(this.random.nextInt(s(4)));
					what.append(" and ").append(trouble((first + 1 + this.random.nextInt(this.players - 1)) % this.players));
				}
				settle(what.toString());
				for (final Machine m : this.storm.machines) {
					m.stepNanos = 0;
				}
			}
			this.storm.checkEveryOrder();
		}

		/** The host's program dies before the start; who is left gets the lobby and somebody new comes for it. */
		private void lobby() throws Exception {
			this.storm.join(this.players, 2, 4, 0.01);
			if (this.players > 2) {
				this.storm.machines.get(0).crash();
				this.storm.await("a new owner of the lobby", s(80), () -> this.storm.owner() != null
						&& (this.storm.owner().session.host() != null)
						&& this.storm.present().stream().allMatch(m -> m.session.client().isConnected()));
				// the one that comes takes the place of the machine that is gone
				final Machine former = this.storm.machines.get(0);
				this.storm.hostPort = this.storm.net.open(this.storm.owner().number,
						this.storm.owner().session.host().port());
				this.storm.comesInPlaceOf(former);
				this.storm.await("the new one", s(80), () -> this.storm.machines.get(0).session.client().isConnected());
			}
			this.storm.goOnWithout(true);
		}

		private void load() throws Exception {
			for (final Machine m : this.storm.machines) {
				m.loadMillis = 30 + this.random.nextInt(60);
			}
			this.storm.await("the start", s(80), () -> {
				final Machine owner = this.storm.owner();
				if (owner != null) {
					for (final Machine m : this.storm.machines) {
						m.session.client().setReady(true);
					}
					owner.session.client().requestStart();
				}
				this.storm.sleep(20);
				return this.storm.machines.stream().allMatch(m -> m.setup != null);
			});
			if (this.players > 2) {
				count("the host dies while the game loads");
				this.storm.machines.get(host()).crash();
			}
		}

		private int host() {
			for (final Machine m : this.storm.machines) {
				if ((m.end == null) && (m.session.host() != null)) {
					return m.number;
				}
			}
			return 0;
		}

		private void count(final String what) {
			this.troubles.merge(what, 1, Integer::sum);
		}

		/** Whether somebody else holds the whole game: with the last one it is gone, whatever anybody does. */
		private boolean mayGo(final int who) {
			for (final Machine m : this.storm.machines) {
				if ((m.number != who) && (m.end == null) && m.inGame && !m.loading && !m.session.client().isCatchingUp()) {
					return true;
				}
			}
			return false;
		}

		private String trouble(final int who) throws Exception {
			final Machine m = this.storm.machines.get(who);
			if (!mayGo(who) || !mayGo(host()) || (m.end != null)) {
				return "nothing";
			}
			final int ms = s(1 + (29 * this.random.nextDouble()));
			String what;
			switch (this.random.nextInt(14)) {
			case 0:
			case 1:
				what = "a new link quality";
				this.storm.net.quality(who, (5 + this.random.nextInt(396)) / LanStorm.SPEED / 2, this.random.nextInt(15),
						this.random.nextInt(4) / 100.0);
				this.storm.sleep(s(5));
				break;
			case 2:
				what = "a burst of loss";
				this.storm.net.quality(who, 2, 2, 0.4);
				this.storm.sleep(s(1 + (4 * this.random.nextDouble())));
				this.storm.net.quality(who, 2, 2, 0);
				break;
			case 3:
				what = "silence";
				this.storm.net.stall(who, ms);
				this.storm.sleep(ms);
				break;
			case 4:
				what = "silence of the host";
				this.storm.net.stall(host(), ms);
				this.storm.sleep(ms);
				break;
			case 5:
				what = "a slow device";
				m.stepNanos = 5_200_000L + this.random.nextInt(2_000_000);
				this.storm.sleep(s(20));
				break;
			case 6:
			case 7:
				what = "sleep";
				m.sleep(ms);
				this.storm.sleep(ms);
				break;
			case 8:
				what = "another address";
				m.move();
				break;
			case 9:
				what = "another address of the host";
				this.storm.machines.get(host()).move();
				break;
			case 10:
				what = "a program that dies";
				m.crash();
				this.storm.sleep(this.random.nextInt(ms));
				break;
			case 11:
				what = "a device that goes off";
				m.powerOff();
				this.storm.sleep(this.random.nextInt(ms));
				break;
			case 12:
				what = "a host's program that dies";
				this.storm.machines.get(host()).crash();
				this.storm.sleep(this.random.nextInt(ms));
				break;
			default:
				what = "lost graphics";
				if (m.inGame) {
					m.loseGraphics();
				}
				break;
			}
			count(what);
			return what + " (P" + who + ")";
		}

		private void settle(final String after) throws Exception {
			final long begun = System.nanoTime();
			this.storm.await("one game after " + after, s(240), () -> {
				if (this.storm.oneGame()) {
					return true;
				}
				for (final Machine m : this.storm.machines) {
					if (m.end != null) {
						if (!m.end.equals("crashed") && !m.end.equals("out of the lobby")) {
							throw new AssertionError(m.name + " is out of the game after " + after + ": " + m.end);
						}
						again(m);
						return false;
					}
				}
				return false;
			});
			this.longest = Math.max(this.longest, (int) ((System.nanoTime() - begun) / 1_000_000L) * LanStorm.SPEED);
			this.storm.awaitSteps(30, s(90));
			if (this.storm.oneGame()) {
				this.storm.checkOneGame();
			}
			final long until = System.nanoTime() + (s(60) * 1_000_000L);
			for (Map<String, Integer> held = held(); !held.isEmpty(); held = held()) {
				if (System.nanoTime() > until) {
					throw new AssertionError("after " + after + " this does not get less: " + held + sums());
				}
				this.storm.sleep(5);
			}
			if (!this.storm.failures.isEmpty()) {
				throw new AssertionError("after " + after + ": " + this.storm.failures);
			}
		}

		private void again(final Machine m) {
			try {
				this.storm.startAgain(m);
				this.storm.sleep(s(3));
			}
			catch (final Exception e) {
				throw new IllegalStateException(e);
			}
		}

		private String sums() {
			final StringBuilder b = new StringBuilder();
			for (final Machine m : this.storm.machines) {
				b.append(' ').append(m.sumsHeld());
			}
			return b.toString();
		}

		/** What holds more than it should, and is empty for a moment at least while the game runs well. */
		private Map<String, Integer> held() {
			final Map<String, Integer> all = new TreeMap<String, Integer>();
			for (final Machine m : this.storm.machines) {
				for (final Map.Entry<String, Integer> e : m.buffers().entrySet()) {
					all.merge(e.getKey(), e.getValue(), Math::max);
				}
			}
			all.put("links", this.storm.net.openLinks());
			final Map<String, Integer> large = new TreeMap<String, Integer>();
			for (final Map.Entry<String, Integer> e : all.entrySet()) {
				if (e.getValue() > MOST_HELD) {
					large.put(e.getKey(), e.getValue());
				}
				else {
					this.most.merge(e.getKey(), e.getValue(), Math::max);
				}
			}
			return large;
		}
	}

	private static String play(final int players, final long seed, final int minutes) {
		final long begun = System.nanoTime();
		String wrong = null;
		final Endurance game;
		try {
			game = new Endurance(seed, players, minutes);
		}
		catch (final Exception e) {
			return e.toString();
		}
		try {
			game.play();
		}
		catch (final Throwable t) {
			wrong = String.valueOf(t.getMessage() == null ? t : t.getMessage());
		}
		final int tick = game.storm.machines.get(0).tick;
		try {
			game.storm.close();
		}
		catch (final Exception e) {
			wrong = wrong + "; " + e;
		}
		if ((wrong == null) && !game.storm.failures.isEmpty()) {
			wrong = game.storm.failures.toString();
		}
		System.out.println(players + " players, seed " + seed + ": " + tick + " steps in "
				+ ((System.nanoTime() - begun) / 1_000_000_000L) + " s, " + game.troubles + ", longest way back "
				+ game.longest + " ms of the game's time, most held " + game.most);
		if (wrong == null) {
			return null;
		}
		// a program that finds no game is started again and again
		final String[] story = game.storm.story().replaceAll(
				"(.*is started again|.*@0 order \\\\d+: disconnected.*|.*@0 order \\\\d+: session over)\n(?=.*is started again)", "").split("\n");
		final StringBuilder end = new StringBuilder();
		for (int i = Math.max(0, story.length - Integer.getInteger("lan.endurance.story", 800)); i < story.length; i++) {
			end.append(story[i]).append('\n');
		}
		return players + " players, -Dlan.endurance.seed=" + seed + " -Dlan.endurance.minutes=" + minutes + ", step "
				+ tick + ": " + wrong + "\n" + end;
	}

	@Test
	@Timeout(3 * 3600)
	void longGamesOnBadNetworksStayOneGame() throws Exception {
		final int minutes = Integer.getInteger("lan.endurance.minutes", 1);
		final long seed = Long.getLong("lan.endurance.seed", 1);
		final int only = Integer.getInteger("lan.endurance.players", 0);
		final ExecutorService pool = Executors.newFixedThreadPool(Integer.getInteger("lan.endurance.games", 4));
		final List<Future<String>> games = new ArrayList<Future<String>>();
		for (final int players : new int[] { 12, 8, 4, 2 }) {
			if ((only == 0) || (only == players)) {
				games.add(pool.submit(() -> play(players, seed, minutes)));
			}
		}
		final StringBuilder wrong = new StringBuilder();
		for (final Future<String> game : games) {
			if (game.get() != null) {
				wrong.append(game.get()).append('\n');
			}
		}
		pool.shutdown();
		assertTrue(wrong.length() == 0, () -> wrong.toString());
		final long end = System.nanoTime() + 5_000_000_000L;
		while (!LanBadNetworkTest.networkThreads().isEmpty() && (System.nanoTime() < end)) {
			Thread.sleep(10);
		}
		assertEquals(new ArrayList<String>(), LanBadNetworkTest.networkThreads(), "threads left");
	}
}
