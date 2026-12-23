package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

import net.warsmash.lan.LanGameSetup;
import net.warsmash.lan.RejoinKey;
import net.warsmash.lan.TurnArchive;
import net.warsmash.lan.client.LanClient;
import net.warsmash.lan.host.LanHost;
import net.warsmash.lan.protocol.LanData.CmdEntry;
import net.warsmash.lan.protocol.LanData.ParticipantInfo;
import net.warsmash.lan.protocol.LanData.PresenceEntry;
import net.warsmash.lan.protocol.LanData.SlotInfo;
import net.warsmash.lan.protocol.LanData.TurnData;
import net.warsmash.lan.protocol.LanMessage;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.transport.LanConnection;
import net.warsmash.lan.transport.LanLoop;

/**
 * A player who comes back to a long game of eight, each of whom gives two hundred commands a minute: the host's log, the
 * way over the network and the turn manager are the engine's own, the game is a number and a step that takes a while.
 * <p>
 * {@code -Dlan.long.minutes=30,60 -Dlan.long.stepMicros=1000,5000} prints the times for games of that length and steps
 * of that cost.
 */
class LanLongGameTest {
	private static final int PLAYERS = 8;
	private static final int COMMANDS_PER_MINUTE = 200;
	private static final int TURNS_PER_MINUTE = 600;

	/** What the players of such a game did: orders to groups of twelve, which stay the same for some time, selections and
	 * orders to one unit. */
	private static TurnArchive played(final int minutes) throws Exception {
		final TurnArchive archive = new TurnArchive();
		final Random random = new Random(7);
		final int[] seq = new int[PLAYERS];
		final byte[][] given = new byte[1][];
		final LanCommandSender sender = new LanCommandSender(bytes -> given[0] = bytes);
		final int[][] units = new int[PLAYERS][12];
		final int[][] abilities = new int[PLAYERS][12];
		final float[] xs = new float[12];
		final float[] ys = new float[12];
		for (int n = 0; n < (minutes * TURNS_PER_MINUTE); n++) {
			final List<CmdEntry> commands = new ArrayList<CmdEntry>();
			for (int slot = 0; slot < PLAYERS; slot++) {
				if (random.nextInt(TURNS_PER_MINUTE) >= COMMANDS_PER_MINUTE) {
					continue;
				}
				if (random.nextInt(8) == 0) {
					// another group from here on
					for (int i = 0; i < 12; i++) {
						units[slot][i] = 0x100000 + random.nextInt(4000);
						abilities[slot][i] = 0x100000 + random.nextInt(4000);
					}
				}
				final float x = random.nextInt(16000) - 8000 + random.nextFloat();
				final float y = random.nextInt(16000) - 8000 + random.nextFloat();
				for (int i = 0; i < 12; i++) {
					xs[i] = x + (64 * (i % 4));
					ys[i] = y + (64 * (i / 4));
				}
				final int kind = random.nextInt(10);
				if (kind < 5) {
					sender.issueGroupPointOrder(units[slot], abilities[slot], 851971, xs, ys, false);
				}
				else if (kind < 8) {
					sender.selectUnits(new int[0], units[slot]);
				}
				else {
					sender.issueImmediateOrder(units[slot][0], abilities[slot][0], 852000 + random.nextInt(200), false);
				}
				commands.add(new CmdEntry(slot, ++seq[slot], given[0]));
			}
			archive.append(new TurnData(n, 2, commands, new ArrayList<PresenceEntry>()));
		}
		return archive;
	}

	private static byte[] token(final int id) {
		final byte[] token = new byte[LanProtocol.TOKEN_BYTES];
		token[0] = (byte) id;
		return token;
	}

	private static LanClient.Config config(final String name) {
		final LanClient.Config c = new LanClient.Config();
		c.engineVersion = "test";
		c.buildCommit = "abc";
		c.playerName = name;
		return c;
	}

	/** The host's own player, whose turns must go on coming in time while somebody else is given the game. */
	private static final class Watch extends LanClient.Listener {
		private long last;
		private long longest;
		private int turns;
		private boolean lag;

		@Override
		public synchronized void onTurn(final TurnData turn) {
			final long now = System.nanoTime();
			if (this.last != 0) {
				this.longest = Math.max(this.longest, now - this.last);
				this.turns++;
			}
			this.last = now;
		}

		@Override
		public synchronized void onLag(final List<net.warsmash.lan.protocol.LanData.LagEntry> entries) {
			this.lag = true;
		}

		synchronized int turns() {
			return this.turns;
		}

		synchronized void from() {
			this.last = 0;
			this.longest = 0;
			this.turns = 0;
		}
	}

	private static final class World implements LockstepTurnManager.Game {
		private final long stepNanos;
		private long state = 1;
		private int tick;
		private final CPlayerUnitOrderListener orders = (CPlayerUnitOrderListener) Proxy.newProxyInstance(
				LanLongGameTest.class.getClassLoader(), new Class<?>[] { CPlayerUnitOrderListener.class },
				(proxy, method, args) -> {
					mix(Arrays.deepHashCode(args));
					return null;
				});

		World(final long stepNanos) {
			this.stepNanos = stepNanos;
		}

		private void mix(final long value) {
			this.state = ((this.state ^ value) * 0x9E3779B97F4A7C15L) + 0x632BE5ABL;
		}

		void step() {
			mix(this.tick++);
			for (final long end = System.nanoTime() + this.stepNanos; System.nanoTime() < end;) {
				Thread.onSpinWait();
			}
		}

		@Override
		public int tick() {
			return this.tick;
		}

		@Override
		public int checksum() {
			return (int) (this.state ^ (this.state >>> 32));
		}

		@Override
		public boolean ended() {
			return false;
		}

		@Override
		public CPlayerUnitOrderListener player(final int slot) {
			return this.orders;
		}

		@Override
		public int slotOf(final int participant) {
			return participant - 1;
		}
	}

	private static final class Result {
		private double seconds;
		private double sentSeconds;
		private double longestTurnMillis;
		private double turnsPerSecond;
		private long logBytes;
		private boolean lag;
		private int waiting;
		private long ownLogBytes;
		private long ownBytesBeside;
	}

	private static int waiting(final LanClient client) throws Exception {
		final java.lang.reflect.Field turns = LanClient.class.getDeclaredField("turns");
		turns.setAccessible(true);
		return ((java.util.Collection<?>) turns.get(client)).size();
	}

	private static Result comesBack(final TurnArchive archive, final long stepNanos) throws Exception {
		final Result result = new Result();
		result.logBytes = archive.bytes();
		final LanHost.Takeover game = new LanHost.Takeover();
		game.gameId = 77;
		game.gameState = LanProtocol.STATE_IN_GAME;
		game.selfId = 1;
		game.selfToken = token(1);
		game.archive = archive;
		game.setup = new LanGameSetup();
		game.setup.gameId = game.gameId;
		for (int id = 1; id <= PLAYERS; id++) {
			final SlotInfo s = new SlotInfo();
			s.index = id - 1;
			s.kind = LanProtocol.SLOT_HUMAN;
			s.participantId = id;
			game.setup.slots.add(s);
			final ParticipantInfo p = new ParticipantInfo();
			p.id = id;
			p.name = "P" + id;
			p.slot = id - 1;
			p.address = "127.0.0.1";
			p.tokenHash = RejoinKey.hash(token(id));
			game.setup.participants.add(p);
			game.presence.put(id, id == 1 ? LanProtocol.PRESENCE_PLAYING : LanProtocol.PRESENCE_ABSENT);
		}
		game.setup.hostOrder = new int[] { 1, 2, 3, 4, 5, 6, 7, 8 };
		final LanHost.Config hostConfig = new LanHost.Config();
		hostConfig.engineVersion = "test";
		hostConfig.buildCommit = "abc";
		final LanLoop hostLoop = new LanLoop();
		hostLoop.start();
		final LanLoop clientLoop = new LanLoop();
		clientLoop.start();
		final LanLoop ownLoop = new LanLoop();
		ownLoop.start();
		try {
			final LanHost[] host = new LanHost[1];
			final LanLoop.ServerHandle server = hostLoop.listen(0, 1,
					c -> c.setListener(new LanConnection.Listener() {
						@Override
						public void onMessage(final LanConnection connection, final LanMessage m) {
							host[0].adopt(c, m);
						}

						@Override
						public void onClosed(final LanConnection connection, final String reason) {
						}
					}));
			host[0] = hostLoop.call(() -> new LanHost(hostLoop, hostConfig, game));
			host[0].attachServer(server);
			final InetSocketAddress address = new InetSocketAddress("127.0.0.1", server.port());
			final Watch watch = new Watch();
			final LanClient.Config ownConfig = rejoining(config("P1"), 1);
			ownConfig.ownHost = host[0];
			final LanClient own = new LanClient(ownLoop, ownConfig, watch);
			own.connect(address);
			await(() -> own.isInGame() && !own.isCatchingUp());
			watch.from();
			await(() -> watch.turns() > 5);
			watch.from();

			final LanClient.Config c = rejoining(config("P2"), 2);
			c.autoAck = false;
			c.autoLoad = false;
			c.autoCaughtUp = false;
			final int archived = archive.size();
			final long steps = archive.totalSteps();
			final long begun = System.nanoTime();
			final LanClient client = new LanClient(clientLoop, c, new LanClient.Listener() {
			});
			client.connect(address);
			await(client::isInGame);
			if (stepNanos == 0) {
				await(() -> client.lastTurn() >= (archived - 1));
				result.waiting = waiting(client);
			}
			final World world = new World(stepNanos);
			final LockstepTurnManager manager = new LockstepTurnManager(LanStorm.turnsOf(client), world, 100);
			while (client.isCatchingUp()) {
				// a frame as the viewer makes it while it skips ahead
				final long frame = System.nanoTime();
				while (((System.nanoTime() - frame) < LanRejoin.FRAME_NANOS) && client.isCatchingUp()) {
					if (manager.getLatestCompletedTurn() < world.tick) {
						break;
					}
					world.step();
					manager.turnCompleted(world.tick);
				}
				if ((result.sentSeconds == 0) && (client.lastTurn() >= (archived - 1))) {
					result.sentSeconds = (System.nanoTime() - begun) / 1e9;
				}
				final long refresh = 1_000_000_000L / 60;
				final long left = refresh - ((System.nanoTime() - frame) % refresh);
				Thread.sleep(left / 1_000_000L, (int) (left % 1_000_000L));
			}
			result.seconds = (System.nanoTime() - begun) / 1e9;
			synchronized (watch) {
				result.longestTurnMillis = watch.longest / 1e6;
				result.turnsPerSecond = watch.turns / result.seconds;
				result.lag = watch.lag;
			}
			result.ownLogBytes = own.history().bytes();
			result.ownBytesBeside = own.history().bytesBeside(host[0].archive());
			assertTrue(world.tick >= (steps - 20), "steps of the turns it was given");
		}
		finally {
			clientLoop.shutdown();
			ownLoop.shutdown();
			hostLoop.shutdown();
		}
		return result;
	}

	private static LanClient.Config rejoining(final LanClient.Config config, final int id) {
		config.rejoinKey = new RejoinKey(77, token(id));
		return config;
	}

	private static void await(final java.util.function.BooleanSupplier condition) throws Exception {
		for (final long end = System.nanoTime() + 60_000_000_000L; !condition.getAsBoolean();) {
			assertTrue(System.nanoTime() < end, "waited in vain");
			Thread.sleep(1);
		}
	}

	@Test
	void theLogOfAnHourIsSmallAndSentWhileTheOthersPlayOn() throws Exception {
		final Result r = comesBack(played(60), 0);
		System.out.printf("60 min: log %d KB, sent in %.2f s, played in %.2f s, longest turn %.0f ms, %.1f turns/s%n",
				r.logBytes >> 10, r.sentSeconds, r.seconds, r.longestTurnMillis, r.turnsPerSecond);
		assertTrue(!r.lag, "the others wait");
		assertTrue(r.longestTurnMillis < 1000, "turns of the others " + r.longestTurnMillis + " ms apart");
		assertTrue(r.logBytes < (4L << 20), "a log of " + r.logBytes + " bytes");
		assertTrue(r.ownLogBytes > (r.logBytes / 2), "the host's own player has the game: " + r.ownLogBytes);
		assertTrue(r.ownBytesBeside == 0, "bytes the host's machine holds twice: " + r.ownBytesBeside);
		// 36000 turns came in blocks and stay packed until the game takes them
		assertTrue(r.waiting < 500, r.waiting + " things wait for the game");
	}

	@Test
	void measures() throws Exception {
		final String minutes = System.getProperty("lan.long.minutes");
		org.junit.jupiter.api.Assumptions.assumeTrue(minutes != null);
		for (final String m : minutes.split(",")) {
			for (final String micros : System.getProperty("lan.long.stepMicros", "0").split(",")) {
				final Result r = comesBack(played(Integer.parseInt(m)), Integer.parseInt(micros) * 1000L);
				System.out.printf(
						"%s min, %s us a step: log %d bytes a minute, sent in %.2f s, played in %.1f s, longest turn "
								+ "%.0f ms, %.1f turns/s, lag %s%n",
						m, micros, r.logBytes / Integer.parseInt(m), r.sentSeconds, r.seconds, r.longestTurnMillis,
						r.turnsPerSecond, r.lag);
			}
		}
	}
}
