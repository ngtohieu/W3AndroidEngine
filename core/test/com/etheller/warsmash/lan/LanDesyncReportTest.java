package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ChecksumSteps;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

import net.warsmash.lan.client.LanClient;
import net.warsmash.lan.host.LanHost;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.protocol.LanTimings;

/** What the session logs of the players say when their games are no longer the same. */
class LanDesyncReportTest {
	private final List<LanSession> sessions = new ArrayList<>();
	private final ConcurrentLinkedQueue<Runnable> posted = new ConcurrentLinkedQueue<>();

	@AfterEach
	void tearDown() {
		for (final LanSession session : this.sessions) {
			session.close();
		}
	}

	/** A game that is its step count and the sums of the parts of its state. */
	private static final class Game implements LockstepTurnManager.Game {
		private int tick;
		private final int[] parts = new int[SimulationChecksum.partNames().length];

		@Override
		public int tick() {
			return this.tick;
		}

		@Override
		public int checksum() {
			return java.util.Arrays.hashCode(this.parts);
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

		@Override
		public ChecksumSteps checksumSteps(final int interval) {
			return new ChecksumSteps() {
				@Override
				public boolean afterStep(final CSimulation unused) {
					return (Game.this.tick % interval) == 0;
				}

				@Override
				public int startTick() {
					return Game.this.tick;
				}

				@Override
				public int value() {
					return checksum();
				}

				@Override
				public int[] parts() {
					return Game.this.parts.clone();
				}
			};
		}
	}

	private LanSession session() {
		final LanSession session = new LanSession(new LanTimings());
		this.sessions.add(session);
		return session;
	}

	private LanClient connect(final LanSession session, final int port, final String name) throws Exception {
		final LanClient.Config c = new LanClient.Config();
		c.engineVersion = "test";
		c.buildCommit = "abc";
		c.playerName = name;
		c.events = this.posted::add;
		final LanClient client = session.connect(c, new InetSocketAddress("127.0.0.1", port));
		run(() -> client.participantId() != LanProtocol.NO_PARTICIPANT);
		return client;
	}

	private void run(final BooleanSupplier until) throws Exception {
		for (final long end = System.nanoTime() + 60_000_000_000L; !until.getAsBoolean();) {
			assertTrue(System.nanoTime() < end, "waited in vain");
			final Runnable r = this.posted.poll();
			if (r == null) {
				Thread.sleep(1);
			}
			else {
				r.run();
			}
		}
	}

	private static void play(final LockstepTurnManager manager, final Game game, final boolean changes) {
		while (manager.getLatestCompletedTurn() >= game.tick) {
			game.tick++;
			if (changes && (game.tick == 130)) {
				game.parts[2] = 0xabc;
				game.parts[7] = 5;
			}
			manager.turnCompleted(game.tick);
		}
	}

	private static int count(final String text, final String wanted) {
		int n = 0;
		for (int at = text.indexOf(wanted); at >= 0; at = text.indexOf(wanted, at + 1)) {
			n++;
		}
		return n;
	}

	@Test
	void everyPlayersLogNamesTheStepThePlayersAndThePartsThatDiffer() throws Exception {
		final LanHost.Config hc = new LanHost.Config();
		hc.engineVersion = "test";
		hc.buildCommit = "abc";
		hc.map.name = "Test.w3x";
		hc.map.size = 1000;
		hc.maxSlots = 2;
		hc.countdownMs = 0;
		hc.turnIntervalMs = 2;
		final LanSession first = session();
		final int port = first.openHost(hc);
		final LanClient one = connect(first, port, "Secret One");
		final LanClient two = connect(session(), port, "Secret Two");
		one.setReady(true);
		two.setReady(true);
		run(() -> {
			one.requestStart();
			return (one.setup() != null) && (two.setup() != null);
		});
		one.loaded();
		two.loaded();
		run(() -> one.isInGame() && two.isInGame());
		final Game gameOne = new Game();
		final Game gameTwo = new Game();
		final LockstepTurnManager managerOne = new LockstepTurnManager(LanStorm.turnsOf(one), gameOne, 60);
		final LockstepTurnManager managerTwo = new LockstepTurnManager(LanStorm.turnsOf(two), gameTwo, 60);
		final ByteArrayOutputStream log = new ByteArrayOutputStream();
		final PrintStream before = System.err;
		System.setErr(new PrintStream(log, true, "UTF-8"));
		try {
			run(() -> {
				play(managerOne, gameOne, false);
				play(managerTwo, gameTwo, true);
				return count(log.toString(), "the players' games differ") == 2;
			});
		}
		finally {
			System.setErr(before);
		}
		final String text = log.toString("UTF-8");
		assertEquals(2, count(text, "found at the checksum of step 180 (0:09)"),
				text);
		assertEquals(2, count(text, "different: players (00000000, 00000abc)")
				+ count(text, "different: players (00000abc, 00000000)"), text);
		assertEquals(2, count(text, "different: random ("), text);
		assertEquals(4, count(text, "different: "), text);
		assertEquals(1, count(text, "this is player 1"), text);
		assertEquals(1, count(text, "this is player 2"), text);
		assertEquals(0, count(text, "Secret"), text);
	}
}
