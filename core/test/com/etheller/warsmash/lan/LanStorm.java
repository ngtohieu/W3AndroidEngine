package com.etheller.warsmash.lan;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

import net.warsmash.lan.LanGameSetup;
import net.warsmash.lan.RejoinKey;
import net.warsmash.lan.client.LanClient;
import net.warsmash.lan.host.LanHost;
import net.warsmash.lan.maps.LanMapIndex;
import net.warsmash.lan.protocol.LanData;
import net.warsmash.lan.protocol.LanData.LagEntry;
import net.warsmash.lan.protocol.LanData.ParticipantInfo;
import net.warsmash.lan.protocol.LanData.SlotInfo;
import net.warsmash.lan.protocol.LanMessages;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.protocol.LanTimings;
import net.warsmash.lan.transport.LanLoop;
import net.warsmash.lan.transport.LanNetwork;

/**
 * One LAN game of several machines in this process over a {@link SimulatedNetwork}. Each machine has the engine's own
 * session (host, client), turn manager, waiting window and command sender, and a thread that makes frames; only the
 * world the turns are played in is a small one of numbers. Everything runs {@link #SPEED} times faster than a game:
 * the time limits are the protocol's, divided by it. What is done to the network and by the players comes from the
 * seed.
 */
final class LanStorm implements AutoCloseable {
	static final int SPEED = Integer.getInteger("lan.storm.speed", 10);
	/** The time between two frames of a game played at its own pace. */
	private static final int FRAME_MILLIS = SPEED == 1 ? 16 : 1;
	private static final long STEP_NANOS = 50_000_000L / SPEED;

	static LanTimings timings() {
		final LanTimings t = new LanTimings();
		t.connectTimeoutMs /= SPEED;
		t.helloTimeoutMs /= SPEED;
		t.keepaliveMs /= SPEED;
		t.silenceMs /= SPEED;
		t.loadTimeoutMs = 3000;
		t.lagAfterMs /= SPEED;
		t.absentAfterMs /= SPEED;
		t.continueAfterMs /= SPEED;
		t.claimAfterMs /= SPEED;
		t.reconnectMs /= SPEED;
		t.reconnectRetryMs /= SPEED;
		t.hostGoneMs /= SPEED;
		t.hostProbeMs /= SPEED;
		t.migrateWaitMs /= SPEED;
		t.migrateGiveUpMs /= SPEED;
		t.gameExpiryMs /= SPEED;
		return t;
	}

	private final class Radio implements LanNetwork {
		private final int machine;

		Radio(final int machine) {
			this.machine = machine;
		}

		/** The router is this side of the machine's own link: silent with it, and only with it. */
		@Override
		public List<InetSocketAddress> routers() {
			return LanStorm.this.net.standsStill(this.machine) ? Collections.<InetSocketAddress>emptyList()
					: Collections.singletonList(new InetSocketAddress("127.0.0.2", 1));
		}

		volatile boolean available = true;
		volatile int sessionLocks;

		@Override
		public boolean isNetworkAvailable() {
			return this.available;
		}

		@Override
		public List<InetAddress> localAddresses() {
			return Collections.emptyList();
		}

		@Override
		public List<InetAddress> broadcastAddresses() {
			return Collections.emptyList();
		}

		@Override
		public void acquireDiscoveryLock() {
		}

		@Override
		public void releaseDiscoveryLock() {
		}

		@Override
		public synchronized void acquireSessionLock() {
			this.sessionLocks++;
		}

		@Override
		public synchronized void releaseSessionLock() {
			this.sessionLocks--;
		}
	}

	// ------------------------------------------------------------------ the world

	/** The game: every order and every step changes one number, so the smallest difference stays to be seen. */
	private final class World implements LockstepTurnManager.Game {
		private final LanGameSetup setup;
		private final Map<Integer, CPlayerUnitOrderListener> appliers = new HashMap<Integer, CPlayerUnitOrderListener>();
		private final int[] pausesUsed = new int[32];
		/** The number of the last order of each player: the players number theirs. */
		private final int[] lastOrder = new int[32];
		private final boolean[] left = new boolean[32];
		private long state;
		private int tick;
		private boolean paused;
		private int refusedPauses;
		private final int[] ordersLost = new int[32];
		private int ordersDoubled;
		/** Orders of a player that are not in the game though later ones are: player, first, last. */
		private final List<int[]> gaps = new CopyOnWriteArrayList<int[]>();

		World(final LanGameSetup setup) {
			this.setup = setup;
			this.state = setup.seed;
		}

		private void mix(final long value) {
			this.state = ((this.state ^ value) * 0x9E3779B97F4A7C15L) + 0x632BE5ABL;
			this.state ^= this.state >>> 29;
		}

		void step() {
			this.tick++;
			mix(this.tick);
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
			if ((LanStorm.this.endsAt > 0) && (this.tick >= LanStorm.this.endsAt)) {
				return true;
			}
			int playing = 0;
			for (final ParticipantInfo p : this.setup.participants) {
				playing += this.left[p.slot] ? 0 : 1;
			}
			return playing < 2;
		}

		@Override
		public boolean simPaused() {
			return this.paused;
		}

		@Override
		public int slotOf(final int participant) {
			final ParticipantInfo p = this.setup.participant(participant);
			return p == null ? -1 : p.slot;
		}

		@Override
		public CPlayerUnitOrderListener player(final int slot) {
			return this.appliers.computeIfAbsent(slot, s -> (CPlayerUnitOrderListener) Proxy.newProxyInstance(
					LanStorm.class.getClassLoader(), new Class<?>[] { CPlayerUnitOrderListener.class },
					new InvocationHandler() {
						@Override
						public Object invoke(final Object proxy, final Method method, final Object[] args) {
							apply(s, method.getName(), args == null ? new Object[0] : args);
							return null;
						}
					}));
		}

		private void apply(final int slot, final String order, final Object[] args) {
			mix(slot);
			mix(order.hashCode());
			mix(Arrays.deepHashCode(args));
			if (order.equals("leaveGame")) {
				this.left[slot] = true;
			}
			else if (order.equals("setGamePaused")) {
				pause(slot, (Boolean) args[0]);
			}
			else if (order.equals("issuePointOrder")) {
				final int number = (Integer) args[2];
				if (number <= this.lastOrder[slot]) {
					this.ordersDoubled++;
				}
				if (number > (this.lastOrder[slot] + 1)) {
					this.gaps.add(new int[] { slot, this.lastOrder[slot] + 1, number - 1 });
					// the player's own game says when it was, unless it plays the past through
					if (!excused(slot, number - 1)) {
						LanStorm.this.log.add(((System.nanoTime() - LanStorm.this.begun) / 1_000_000L)
								+ " step " + this.tick + ": player " + slot + " lacks the orders "
								+ (this.lastOrder[slot] + 1) + " to " + (number - 1));
					}
				}
				this.ordersLost[slot] += Math.max(0, number - this.lastOrder[slot] - 1);
				this.lastOrder[slot] = number;
			}
		}

		/** The interface's rule: a player pauses a running game so many times, anyone lets it run again. */
		private void pause(final int slot, final boolean pause) {
			if (pause && !this.paused) {
				if (this.pausesUsed[slot] >= LanPlay.PAUSES_PER_PLAYER) {
					this.refusedPauses++;
					return;
				}
				this.pausesUsed[slot]++;
			}
			this.paused = pause;
		}
	}

	// ------------------------------------------------------------------ a machine

	final class Machine {
		final int number;
		final String name;
		final Radio radio;
		final LanSession session;
		private final ConcurrentLinkedQueue<Runnable> posted = new ConcurrentLinkedQueue<Runnable>();
		private final Random random;
		private final Thread thread;
		private LanGameStart start;
		private LockstepTurnManager manager;
		private World world;
		private LanPlay play;
		private CPlayerUnitOrderListener orders;
		private boolean ready;
		private long launchedAt;
		private long loadedAt;
		private long time;
		private long lastFrame = System.nanoTime();
		private long nextOrder;
		private int ordersGiven;
		private boolean corrupt;
		private volatile long leavesAt;
		/** What this machine's thread told last: the others read it. */
		volatile int tick;
		volatile int ticksMade;
		volatile long steppedAt = System.nanoTime();
		volatile boolean inGame;
		volatile boolean paused;
		volatile boolean loading;
		volatile int refusedPauses;
		volatile int ordersDoubled;
		volatile int ordersLost;
		volatile int ownOrders;
		volatile int ordersSent;
		volatile int restarts;
		volatile int pausesUsed;
		/** Set when the machine's part is over, with how it ended for the player. */
		volatile String end;
		/** The game came to its end for this machine, which is when it records how it went. */
		volatile boolean won;
		volatile boolean quitting;
		volatile boolean giving = true;
		/** The time from the host's start to the engine's, which then loads the game. */
		volatile int launchMillis = 5;
		volatile int loadMillis = 20;
		volatile boolean votes;
		volatile boolean claims = true;
		volatile int hostChanges;
		/** What the device needs for a step, 0 for a fast one. */
		volatile long stepNanos;
		private volatile long sleepsUntil;
		/** The seat's key a program that is started again comes back with. */
		private RejoinKey key;
		/** How long the player looks at the game that is over before leaving it. */
		volatile int looksOnMillis = 20;
		private volatile long awayUntil;
		/** Whom this machine's window names, with why, and what its message area said. */
		volatile Map<Integer, Integer> waitsFor = Collections.emptyMap();
		final List<String> told = new CopyOnWriteArrayList<String>();

		/** What this machine's player sees of the lobby. */
		volatile LanMessages.LobbyState lobby;
		volatile boolean mapReady;
		volatile int mapPercent;
		/** How much of the map it had when the transfer began, -1 before that. */
		volatile long mapHad = -1;
		volatile LanGameSetup setup;
		/** Where its downloaded maps are; one who comes back has what it had. */
		File downloads;
		/** A folder of its player's own maps, or null. */
		File ownMaps;

		Machine(final int number) {
			this.number = number;
			this.name = "P" + number;
			this.radio = new Radio(number);
			this.session = new LanSession(timings(), this.radio);
			this.random = new Random((LanStorm.this.seed * 31) + number);
			this.thread = new Thread(this::run, "sim-game-" + number);
			this.thread.setDaemon(true);
		}

		void post(final Runnable task) {
			this.posted.add(task);
		}

		private void log(final String text) {
			LanStorm.this.log.add(((System.nanoTime() - LanStorm.this.begun) / 1_000_000L) + " " + this.name + "@"
					+ this.tick + " order " + this.ordersGiven + ": " + text);
		}

		void begin(final boolean hosting) throws Exception {
			LanStorm.this.net.machine(this.number, this.name);
			this.session.addListener(new Events());
			final InetSocketAddress address;
			if (hosting) {
				final int port = this.session.openHost(hostConfig(true));
				LanStorm.this.hostPort = LanStorm.this.net.open(this.number, port);
				address = new InetSocketAddress("127.0.0.1", port);
			}
			else {
				this.session.setHostTemplate(hostConfig(false));
				address = new InetSocketAddress("127.0.0.1", LanStorm.this.hostPort);
			}
			final LanClient.Config c = new LanClient.Config();
			c.engineVersion = "test";
			c.buildCommit = "abc";
			c.playerName = this.name;
			c.events = this::post;
			c.rejoinKey = this.key;
			if (LanStorm.this.map != null) {
				if (this.downloads == null) {
					this.downloads = new File(LanStorm.this.map.getParentFile(), "machine" + this.number);
				}
				c.mapIndex = new LanMapIndex(null, this.downloads);
				if (this.ownMaps != null) {
					c.mapIndex.addRoot(this.ownMaps);
				}
				if (hosting) {
					c.mapIndex.addRoot(LanStorm.this.map.getParentFile());
				}
			}
			this.session.connect(c, address);
			this.thread.start();
		}

		private LanHost.Config hostConfig(final boolean first) throws java.io.IOException {
			final LanHost.Config hc = new LanHost.Config();
			hc.engineVersion = "test";
			hc.buildCommit = "abc";
			hc.map.name = "Test.w3x";
			hc.map.size = 1000;
			hc.maxSlots = LanStorm.this.slots;
			hc.port = 0;
			hc.countdownMs = LanStorm.this.countdownMs;
			if (first && (LanStorm.this.map != null)) {
				hc.map = new LanMapIndex(null, null).describe(LanStorm.this.map);
				hc.mapFile = LanStorm.this.map;
			}
			hc.turnIntervalMs /= SPEED;
			hc.commandValidator = new LanCommandValidator();
			return hc;
		}

		private void run() {
			try {
				while (this.end == null) {
					if (this.awayUntil != 0) {
						Thread.sleep(1);
						continue;
					}
					Runnable task;
					while ((task = this.posted.poll()) != null) {
						task.run();
					}
					final long asleep = this.sleepsUntil - System.nanoTime();
					if ((this.sleepsUntil != 0) && (asleep > 0)) {
						Thread.sleep(asleep / 1_000_000L);
					}
					frame();
					Thread.sleep(FRAME_MILLIS);
				}
			}
			catch (final Throwable t) {
				final java.io.StringWriter trace = new java.io.StringWriter();
				t.printStackTrace(new java.io.PrintWriter(trace));
				LanStorm.this.failures.add(this.name + " failed: " + trace);
				this.end = "failed";
			}
		}

		// ---------------------------------------------------------------- frames

		private void frame() {
			final long now = System.nanoTime();
			final long passed = now - this.lastFrame;
			this.lastFrame = now;
			if ((this.leavesAt != 0) && (now >= this.leavesAt)) {
				endSession("left");
				return;
			}
			if ((this.launchedAt != 0) && (now >= this.launchedAt)) {
				this.launchedAt = 0;
				load();
			}
			if (this.start == null) {
				return;
			}
			if (this.manager == null) {
				if (now < this.loadedAt) {
					return;
				}
				this.start.loaded();
				if (!this.start.isGo()) {
					return;
				}
				enterGame();
			}
			if (LanStorm.this.playerActs) {
				act(now);
			}
			if (this.manager == null) {
				return;
			}
			final LockstepTurnManager m = this.manager;
			if (this.world.paused) {
				this.time = 0;
				m.whilePaused();
				if (m != this.manager) {
					return;
				}
				tell();
				watch();
				return;
			}
			this.time += passed;
			this.framesSeen++;
			this.backlogSeen += m.backlogSteps();
			final boolean catchingUp = this.session.client().isCatchingUp();
			int most = catchingUp ? 2000 : 20;
			while ((catchingUp || (this.time >= STEP_NANOS)) && (most-- > 0) && !this.world.paused) {
				final int latest = m.getLatestCompletedTurn();
				if (m != this.manager) {
					// it was told to start over
					return;
				}
				if (latest < this.world.tick) {
					break;
				}
				this.time -= STEP_NANOS;
				step(m);
				if (this.world.ended()) {
					break;
				}
			}
			if ((this.time > (STEP_NANOS * 3)) || (this.time < 0)) {
				this.time = 0;
			}
			for (int extra = m.extraSteps(); (extra > 0) && !this.world.paused && !this.world.ended(); extra--) {
				final int latest = m.getLatestCompletedTurn();
				if (m != this.manager) {
					return;
				}
				if (latest < this.world.tick) {
					break;
				}
				step(m);
			}
			tell();
			watch();
			for (int number = this.applied + 1; number <= this.ownOrders; number++) {
				final Long at = this.givenAt.remove(number);
				if (at != null) {
					this.orderDelays.add(System.nanoTime() - at);
				}
			}
			this.applied = this.ownOrders;
		}

		/** From an order to the frame that shows its step, in nanoseconds; the orders are told by their numbers. */
		final List<Long> orderDelays = new CopyOnWriteArrayList<Long>();
		private final Map<Integer, Long> givenAt = new HashMap<Integer, Long>();
		private int applied;
		volatile long framesSeen;
		volatile long backlogSeen;
		/** How long the game has stood still so far, counted where it waits longer than two steps. */
		volatile long stoodStillNanos;

		private void step(final LockstepTurnManager m) {
			if ((this.stepNanos > 0) && !this.session.client().isCatchingUp()) {
				java.util.concurrent.locks.LockSupport.parkNanos(this.stepNanos);
			}
			final long pause = System.nanoTime() - this.steppedAt;
			if ((this.steppedAt != 0) && !this.session.client().isCatchingUp() && (pause > (3 * STEP_NANOS))) {
				this.stoodStillNanos += pause - STEP_NANOS;
			}
			this.world.step();
			if (this.corrupt) {
				this.corrupt = false;
				this.world.mix(12345);
				this.diverged = true;
			}
			final Integer sum = this.world.checksum();
			this.sumsMade.put(this.world.tick, sum);
			if (!this.diverged && !LanStorm.this.split) {
				if (!LanStorm.this.isTheSame(this, this.world.tick, sum) && !this.reported) {
					this.reported = true;
					LanStorm.this.failures.add(this.name + " differs at step " + this.world.tick);
				}
			}
			this.ticksMade++;
			this.steppedAt = System.nanoTime();
			m.turnCompleted(this.world.tick);
		}

		/** The sums of the game this machine plays now, from its first step. */
		private final Map<Integer, Integer> sumsMade = new ConcurrentHashMap<Integer, Integer>();
		private boolean diverged;
		private boolean reported;

		private void tell() {
			this.tick = this.world.tick;
			this.paused = this.world.paused;
			this.refusedPauses = this.world.refusedPauses;
			this.ordersDoubled = this.world.ordersDoubled;
			final int slot = this.start.localSlot();
			this.ordersLost = this.world.ordersLost[slot];
			this.ownOrders = this.world.lastOrder[slot];
			this.pausesUsed = this.world.pausesUsed[slot];
		}

		/** What a player does who sees the game's windows, and what the engine does once the game is over. */
		private void watch() {
			final LanPlay.Window w = this.play.window();
			final Map<Integer, Integer> rows = new HashMap<Integer, Integer>();
			if (w != null) {
				for (final LanPlay.Row r : w.rows) {
					rows.put(r.participant, r.reason);
				}
			}
			this.waitsFor = rows;
			for (String line; (line = this.play.pollMessage()) != null;) {
				log("reads: " + line);
				this.told.add(line);
			}
			if (this.leavesAt != 0) {
				return;
			}
			if (this.world.ended()) {
				log("the game is over");
				this.won = true;
				this.leavesAt = System.nanoTime() + (this.looksOnMillis * 1_000_000L);
				return;
			}
			if ((w != null) && (w.hostLost || w.cannotSync)) {
				log(w.hostLost ? "the host is lost: " + this.play.hostLostReason() : "cannot stay in sync");
				quitNow();
				return;
			}
			if ((w != null) && this.votes) {
				if (w.canClaim() && this.claims) {
					this.play.claimVictory();
				}
				else if (w.canContinue()) {
					this.play.continueWithout();
				}
			}
		}

		private void act(final long now) {
			if (!this.giving || (now < this.nextOrder) || this.session.client().isCatchingUp()
					|| (this.leavesAt != 0)) {
				return;
			}
			this.nextOrder = now + ((5 + this.random.nextInt(40)) * 1_000_000L);
			this.ordersGiven++;
			this.ordersSent = this.ordersGiven;
			this.givenAt.put(this.ordersGiven, now);
			this.orders.issuePointOrder(this.random.nextInt(50), 7, this.ordersGiven, this.random.nextFloat() * 1000,
					this.random.nextFloat() * 1000, false);
		}

		private void enterGame() {
			this.world = new World(this.start.setup());
			this.manager = this.start.prepare(new LockstepTurnManager(turnsOf(this.session.client()), this.world,
					this.start.checksumInterval() / 10, () -> System.nanoTime() * SPEED));
			this.play = this.start.play();
			this.orders = this.start.commandSender();
			this.time = 0;
			this.inGame = true;
			this.loading = false;
			this.steppedAt = System.nanoTime();
		}

		private void load() {
			this.manager = null;
			this.world = null;
			this.play = null;
			this.inGame = false;
			this.loading = true;
			this.diverged = false;
			this.sumsMade.clear();
			this.start = new LanGameStart(this.session.client(), this.session.client().setup(), "Test.w3x");
			this.start.setRestarter(() -> {
				log("starts the game over");
				this.restarts++;
				ordersEnd();
				load();
			});
			this.session.setGameListener(this.start.listener());
			this.loadedAt = System.nanoTime() + (this.loadMillis * 1_000_000L);
		}

		// ---------------------------------------------------------------- the player

		/**
		 * The app goes to the background for a while: no frame is made, the sockets live and the network threads run
		 * on, but get the processor only now and then, or ({@code frozen}) not at all.
		 */
		void background(final long ms, final boolean frozen) {
			log("goes to the background" + (frozen ? " and is frozen" : ""));
			this.awayUntil = System.nanoTime() + (ms * 1_000_000L);
			this.session.appState(true);
			final Thread clock = new Thread(() -> {
				final Random waits = new Random(this.number + LanStorm.this.seed);
				if (frozen) {
					// the word that it goes is on its way
					LanStorm.this.sleep(20);
				}
				while ((System.nanoTime() < this.awayUntil) && (this.end == null)) {
					for (final String name : new String[] { "hostLoop", "clientLoop" }) {
						hold(name, frozen ? this.awayUntil - System.nanoTime() : (waits.nextInt(8) == 0 ? 100 : 20) * 1_000_000L);
					}
					LanStorm.this.sleep(frozen ? Math.max(1, (this.awayUntil - System.nanoTime()) / 1_000_000L) : 5 + waits.nextInt(40));
				}
				this.session.appState(false);
				log("is back from the background");
				this.awayUntil = 0;
			}, "sim-background-" + this.number);
			clock.setDaemon(true);
			clock.start();
		}

		/** The thread of that loop does nothing for so long, or until the test is over. */
		private void hold(final String loop, final long nanos) {
			try {
				final java.lang.reflect.Field f = LanSession.class.getDeclaredField(loop);
				f.setAccessible(true);
				final net.warsmash.lan.transport.LanLoop l = (net.warsmash.lan.transport.LanLoop) f.get(this.session);
				if (l != null) {
					final java.util.concurrent.CountDownLatch over = new java.util.concurrent.CountDownLatch(1);
					l.execute(() -> {
						for (final long until = System.nanoTime() + nanos; (System.nanoTime() < until) && (this.end == null);) {
							LanStorm.this.sleep(1);
						}
						over.countDown();
					});
					if (nanos < 1_000_000_000L) {
						over.await(1, java.util.concurrent.TimeUnit.SECONDS);
					}
				}
			}
			catch (final ReflectiveOperationException | InterruptedException e) {
				throw new IllegalStateException(e);
			}
		}

		/** Leaves the game from its menu. */
		void quit() {
			this.quitting = true;
			post(() -> {
				if (this.leavesAt == 0) {
					quitNow();
				}
			});
		}

		private void quitNow() {
			this.quitting = true;
			log("quits");
			if (this.orders != null) {
				this.orders.leaveGame();
			}
			this.leavesAt = System.nanoTime() + 5_000_000L;
		}

		/** The engine's end of a session (see {@link LanSessions#end}). */
		private void endSession(final String how) {
			final boolean retires = this.session.retire();
			if (!retires) {
				this.session.close();
			}
			log("session over" + (retires ? ", hands the game over" : ""));
			this.end = how;
		}

		/** The process dies: its sockets close, nothing more is said. */
		void crash() {
			this.quitting = true;
			log("crashes");
			this.key = this.session.client().rejoinKey();
			this.end = "crashed";
			this.session.close();
		}

		private void ordersEnd() {
			if (this.start != null) {
				LanStorm.this.endsOfOrders.computeIfAbsent(this.start.localSlot(), s -> ConcurrentHashMap.newKeySet())
						.add(this.ordersGiven);
			}
		}

		/** The device sleeps: its threads stand still, the network keeps what comes. */
		void sleep(final long ms) {
			log("sleeps for " + ms + " ms");
			this.sleepsUntil = System.nanoTime() + (ms * 1_000_000L);
			for (final String name : new String[] { "clientLoop", "hostLoop" }) {
				final LanLoop loop = (LanLoop) field(this.session, name);
				if (loop != null) {
					loop.execute(() -> LanStorm.this.sleep(ms));
				}
			}
		}

		/** The player's side of the device stands still, the host's goes on. */
		void sleepPlayer(final long ms) {
			((LanLoop) field(this.session, "clientLoop")).execute(() -> LanStorm.this.sleep(ms));
		}

		/** The device goes to another address. */
		void move() {
			log("gets another address");
			LanStorm.this.net.move(this.number);
		}

		/** What the network side holds that has to stay small in a game however long, by its name. */
		Map<String, Integer> buffers() {
			final Map<String, Integer> sizes = new java.util.TreeMap<String, Integer>();
			final LanClient c = this.session.client();
			for (final String name : new String[] { "pending", "given", "turns", "movedTo" }) {
				sizes.put("client." + name, sizeOf(field(c, name)));
			}
			final LanHost h = this.session.host();
			if (h != null) {
				for (final String name : new String[] { "incoming", "pendingPresence", "checksums", "heldCommands", "away",
						"connections", "toldOf", "fillOutstanding" }) {
					sizes.put("host." + name, sizeOf(field(h, name)));
				}
			}
			return sizes;
		}

		private volatile boolean off;

		/** The steps whose sums the host has not from everyone, and how many steps it has compared. */
		String sumsHeld() {
			final LanHost h = this.session.host();
			return h == null ? "" : this.name + ((Map<?, ?>) field(h, "checksums")) + " compared "
					+ ((Map<?, ?>) field(h, "checksumLog")).size();
		}

		/** The device is switched off. */
		void powerOff() {
			this.off = true;
			LanStorm.this.net.unplug(this.number);
			crash();
		}

		/** Asks for a saved game, which a LAN game does not have. */
		void save() {
			post(() -> {
				if (this.orders != null) {
					this.orders.saveGame("storm");
				}
			});
		}

		void pause(final boolean pause) {
			post(() -> {
				if (this.orders != null) {
					this.orders.setGamePaused(pause);
				}
			});
		}

		/** The graphics are lost: the engine starts over and plays the game through again. */
		void loseGraphics() {
			post(() -> {
				log("starts over inside the process");
				this.restarts++;
				ordersEnd();
				this.start = null;
				this.manager = null;
				this.world = null;
				this.inGame = false;
				this.loading = true;
				this.session.rejoinInPlace(this::load, () -> {
					log("could not start over");
					endSession("lost");
				});
			});
		}

		/** This machine's game goes its own way from now on. */
		void corrupt() {
			post(() -> this.corrupt = true);
		}

		// ---------------------------------------------------------------- what the session says

		private final class Events extends LanClient.Listener {
			@Override
			public void onWelcome(final LanMessages.Welcome w) {
				LanStorm.this.net.participant(w.participantId, Machine.this.number);
				log("welcome as " + w.participantId);
			}

			@Override
			public void onReject(final LanMessages.Reject r) {
				log("rejected: " + r.text);
			}

			@Override
			public void onLobby(final LanMessages.LobbyState lobby) {
				Machine.this.lobby = lobby;
				if (LanStorm.this.countdownMs != 0) {
					return;
				}
				int humans = 0;
				int readies = 0;
				for (final SlotInfo s : lobby.slots) {
					if (s.kind == LanProtocol.SLOT_HUMAN) {
						humans++;
						readies += s.ready ? 1 : 0;
					}
				}
				if (!Machine.this.ready) {
					Machine.this.ready = true;
					Machine.this.session.client().setReady(true);
				}
				if ((lobby.ownerId == Machine.this.session.client().participantId()) && LanStorm.this.startWhenReady
						&& (readies == humans) && (humans == LanStorm.this.machines.size())) {
					Machine.this.session.client().requestStart();
				}
			}

			@Override
			public void onMapState(final int state, final LanData.MapInfo map, final File file, final int failure) {
				Machine.this.mapReady = state == LanClient.MAP_READY;
				if ((state == LanClient.MAP_DOWNLOADING) || (state == LanClient.MAP_FAILED)) {
					log("map " + (state == LanClient.MAP_FAILED ? "failed " + failure : "is being loaded"));
				}
			}

			@Override
			public void onMapProgress(final long done, final int total) {
				if (Machine.this.mapHad < 0) {
					Machine.this.mapHad = done;
					log("has " + done + " of " + total);
				}
				Machine.this.mapPercent = (int) ((done * 100) / total);
			}

			@Override
			public void onCountdown(final int seconds) {
				log("countdown");
			}

			@Override
			public void onCountdownCancel() {
				log("countdown cancelled");
			}

			@Override
			public void onPromoted(final LanHost host) {
				try {
					LanStorm.this.hostPort = LanStorm.this.net.open(Machine.this.number, host.port());
				}
				catch (final Exception e) {
					throw new IllegalStateException(e);
				}
			}

			@Override
			public void onStart(final LanGameSetup setup) {
				Machine.this.setup = setup;
				begun("start");
			}

			@Override
			public void onRejoin(final LanGameSetup setup, final int from, final int total) {
				begun("rejoin from " + from + " of " + total);
			}

			private void begun(final String how) {
				log(how);
				if ((Machine.this.start == null) && !Machine.this.loading) {
					Machine.this.loading = true;
					Machine.this.launchedAt = System.nanoTime() + (Machine.this.launchMillis * 1_000_000L);
				}
			}

			@Override
			public void onGo() {
				log("go");
			}

			@Override
			public void onLag(final List<LagEntry> entries) {
				final StringBuilder who = new StringBuilder("waits for");
				for (final LagEntry e : entries) {
					who.append(' ').append(e.participant).append('/').append(e.reason);
				}
				log(who.toString());
			}

			@Override
			public void onDisconnected(final String reason) {
				log("disconnected: " + reason);
				if (Machine.this.setup == null) {
					// the launcher goes back to the list of games
					endSession("out of the lobby");
				}
			}

			@Override
			public void onReconnecting() {
				log("reconnecting");
			}

			@Override
			public void onReconnected() {
				log("reconnected");
			}

			@Override
			public void onResync(final int kind, final int tick) {
				log("resync " + kind + " at " + tick);
			}

			@Override
			public void onMigrating() {
				log("looks for a new host");
			}

			@Override
			public void onHostChanged(final int newHost, final int firstTurn) {
				Machine.this.hostChanges++;
				log("host is " + newHost + " from turn " + firstTurn);
			}

			@Override
			public void onCaughtUp() {
				log("caught up");
			}

			@Override
			public void onGameEnd(final int reason) {
				log("game end");
			}
		}
	}

	/** The turns as the engine takes them from its client. */
	static LockstepTurnManager.Turns turnsOf(final LanClient client) {
		try {
			final Constructor<?> c = Class.forName(LockstepTurnManager.class.getName() + "$ClientTurns")
					.getDeclaredConstructor(LanClient.class);
			c.setAccessible(true);
			return (LockstepTurnManager.Turns) c.newInstance(client);
		}
		catch (final ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	// ------------------------------------------------------------------ the game

	final long seed;
	final Random random;
	final SimulatedNetwork net;
	final List<Machine> machines = new ArrayList<Machine>();
	final List<String> log = Collections.synchronizedList(new ArrayList<String>());
	final List<String> failures = new CopyOnWriteArrayList<String>();
	private final Map<Integer, Integer> sums = new ConcurrentHashMap<Integer, Integer>();
	/** Who made the sum of a step last, by the step. */
	private final Map<Integer, Machine> sumsBy = new java.util.HashMap<Integer, Machine>();

	private final long begun = System.nanoTime();
	volatile int hostPort;
	int delayMs;
	int jitterMs;
	double loss;
	/** The numbers of the last orders of players whose game or program ended then: what was on its way may be lost. */
	private final Map<Integer, java.util.Set<Integer>> endsOfOrders = new ConcurrentHashMap<Integer, java.util.Set<Integer>>();
	private volatile boolean startWhenReady = true;
	/** The map the host shares; null for a game without files. */
	File map;
	/** With one, the lobby is acted in by the test and not by the machines themselves. */
	int countdownMs;
	int slots = 8;
	volatile boolean playerActs = true;
	/** The network falls into two in this game: the halves may play on apart until it is one again. */
	volatile boolean split;
	/** Whether the devices hear the games announced around them all the time, as real ones do. */
	volatile boolean announced;
	/** The step the game is won and lost at, 0 for never. */
	volatile int endsAt;

	LanStorm(final long seed) throws Exception {
		this.seed = seed;
		this.random = new Random(seed);
		this.net = new SimulatedNetwork(seed);
	}

	/** Machine 0 hosts. All links have this quality. */
	void join(final int players, final int delayMs, final int jitterMs, final double loss) throws Exception {
		this.startWhenReady = false;
		for (int i = 0; i < players; i++) {
			this.net.quality(i, delayMs / 2, jitterMs / 2, loss / 2);
			final Machine m = new Machine(i);
			this.machines.add(m);
			m.begin(i == 0);
			await("P" + i + " in the lobby", 3000, () -> m.session.client().isConnected());
		}
	}

	/** Whether the players go on without those they wait for, as soon as they may; nobody claims the game. */
	void goOnWithout(final boolean votes) {
		for (final Machine m : this.machines) {
			m.votes = votes;
			m.claims = !votes;
		}
	}

	// ------------------------------------------------------------------ the lobby

	/** Somebody comes to the lobby, a {@code former} one with the part of the map it had. */
	Machine comes(final Machine former) throws Exception {
		return comes(former, null);
	}

	/** {@code prepared} sees the machine before it goes to the lobby. */
	Machine comes(final Machine former, final java.util.function.Consumer<Machine> prepared) throws Exception {
		final Machine m = new Machine(this.machines.size());
		this.net.quality(m.number, this.delayMs / 2, this.jitterMs / 2, this.loss / 2);
		if (former != null) {
			former.thread.join(2000);
			former.session.close();
			m.downloads = former.downloads;
		}
		if (prepared != null) {
			prepared.accept(m);
		}
		this.machines.add(m);
		m.begin(this.machines.size() == 1);
		return m;
	}

	/** The player starts the program again, with the key it kept, and looks for the game where it is now. */
	Machine startAgain(final Machine former) throws Exception {
		former.thread.join(5000);
		former.session.close();
		former.ordersEnd();
		final Machine m = new Machine(former.number);
		m.key = former.key;
		m.restarts = former.restarts + 1;
		m.votes = former.votes;
		m.claims = former.claims;
		m.ordersGiven = former.ordersGiven;
		m.ordersSent = former.ordersGiven;
		m.giving = former.giving;
		m.start = null;
		this.machines.set(former.number, m);
		this.net.plugIn(m.number);
		for (final Machine other : this.machines) {
			final LanHost h = other.end == null && other.session.client() != null ? other.session.host() : null;
			final int port = h == null ? 0 : portOf(h);
			if ((port != 0) && (h.state() == LanProtocol.STATE_IN_GAME)) {
				this.hostPort = this.net.open(other.number, port);
			}
		}
		m.log("is started again");
		m.begin(false);
		return m;
	}

	/** The announcements of the hosts, which in a game reach every device of the network that hears anything. */
	void announcementsAreHeard() {
		for (final Machine one : present()) {
			for (final Machine other : present()) {
				final LanHost a = one.session.host();
				final LanHost b = other.session.host();
				final int port = b == null ? 0 : portOf(b);
				if ((one != other) && (port != 0) && !this.net.standsStill(one.number)
						&& !this.net.standsStill(other.number)) {
					try {
						final InetSocketAddress there = new InetSocketAddress("127.0.0.1",
								this.net.open(other.number, port));
						if (a != null) {
							a.announcedElsewhere(there);
						}
						one.session.client().announcedElsewhere(there);
					}
					catch (final Exception e) {
						throw new IllegalStateException(e);
					}
				}
			}
		}
	}

	/** Everyone plays one game, with one host, and it goes on. */
	boolean oneGame() {
		int host = -1;
		for (final Machine m : this.machines) {
			if ((m.end != null) || !m.inGame || m.loading || !m.session.client().isConnected()
					|| m.session.client().isCatchingUp()) {
				return false;
			}
			final int its = m.session.client().hostId();
			if ((host >= 0) && (its != host)) {
				return false;
			}
			host = its;
		}
		return true;
	}

	/** Every order is in the game once, but those that were on their way when their player's game or program ended. */
	void checkEveryOrder() {
		for (final Machine m : this.machines) {
			m.giving = false;
		}
		for (final Machine m : this.machines) {
			await("the last order of " + m.name + " (" + m.ordersSent + ")", 8000,
					() -> (m.ownOrders == m.ordersSent) || excused(m.start.localSlot(), m.ordersSent));
			if (m.ordersDoubled != 0) {
				this.failures.add(m.name + " has " + m.ordersDoubled + " orders twice");
			}
			for (final int[] gap : m.world.gaps) {
				if (!excused(gap[0], gap[2])) {
					this.failures.add(m.name + " lacks the orders " + gap[1] + " to " + gap[2] + " of player " + gap[0]);
				}
			}
		}
		for (final Machine m : this.machines) {
			m.giving = true;
		}
	}

	/** A game that is dropped may still be given a few orders before its player sees that it is. */
	private boolean excused(final int slot, final int last) {
		for (final int end : this.endsOfOrders.getOrDefault(slot, java.util.Collections.<Integer>emptySet())) {
			if ((last <= end) && (last >= (end - 5))) {
				return true;
			}
		}
		return false;
	}

	private static Object field(final Object owner, final String name) {
		try {
			final java.lang.reflect.Field f = owner.getClass().getDeclaredField(name);
			f.setAccessible(true);
			return f.get(owner);
		}
		catch (final ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Where the host listens, 0 when it has just stopped. */
	private static int portOf(final LanHost host) {
		final LanLoop.ServerHandle server = (LanLoop.ServerHandle) field(host, "server");
		return server == null ? 0 : server.port();
	}

	private static int sizeOf(final Object held) {
		return held instanceof Map ? ((Map<?, ?>) held).size() : ((java.util.Collection<?>) held).size();
	}

	/** Somebody new comes to the lobby at the machine of one that is gone. */
	Machine comesInPlaceOf(final Machine former) throws Exception {
		former.thread.join(5000);
		former.session.close();
		final Machine m = new Machine(former.number);
		this.machines.set(former.number, m);
		m.begin(false);
		return m;
	}

	List<Machine> present() {
		final List<Machine> list = new ArrayList<Machine>();
		for (final Machine m : this.machines) {
			if ((m.end == null) && !m.quitting) {
				list.add(m);
			}
		}
		return list;
	}

	/** Who may start the game, as its own lobby says; null while nobody does. */
	Machine owner() {
		for (final Machine m : present()) {
			if ((m.lobby != null) && m.session.client().isConnected()
					&& (m.lobby.ownerId == m.session.client().participantId())) {
				return m;
			}
		}
		return null;
	}

	static SlotInfo seatOf(final Machine m, final LanMessages.LobbyState lobby) {
		if (lobby != null) {
			for (final SlotInfo s : lobby.slots) {
				if ((s.kind == LanProtocol.SLOT_HUMAN) && (s.participantId == m.session.client().participantId())) {
					return s;
				}
			}
		}
		return null;
	}

	static String choices(final Machine m, final LanMessages.LobbyState lobby) {
		final SlotInfo s = seatOf(m, lobby);
		return s == null ? "none" : "seat " + s.index + " race " + s.race + " team " + s.team + " color " + s.color
				+ " handicap " + s.handicap;
	}

	private static String seats(final List<SlotInfo> slots) {
		final StringBuilder b = new StringBuilder();
		for (final SlotInfo s : slots) {
			b.append(s.index).append(':').append(s.kind);
			if ((s.kind == LanProtocol.SLOT_HUMAN) || (s.kind == LanProtocol.SLOT_COMPUTER)) {
				b.append('/').append(s.kind == LanProtocol.SLOT_HUMAN ? s.participantId : -1).append('/').append(s.race)
						.append('/').append(s.team).append('/').append(s.color).append('/').append(s.handicap);
			}
			b.append(' ');
		}
		return b.toString();
	}

	/** Everyone present is in the lobby of everyone present, with the map, and nobody else is. */
	private boolean settled() {
		final Machine owner = owner();
		if (owner == null) {
			return false;
		}
		final List<Machine> all = present();
		int humans = 0;
		for (final SlotInfo s : owner.lobby.slots) {
			humans += s.kind == LanProtocol.SLOT_HUMAN ? 1 : 0;
		}
		for (final Machine m : all) {
			if ((m.lobby == null) || !m.mapReady || !m.session.client().isConnected()
					|| (seatOf(m, owner.lobby) == null) || !seats(m.lobby.slots).equals(seats(owner.lobby.slots))) {
				return false;
			}
		}
		return humans == all.size();
	}

	void settle() {
		await("one lobby", 8000, this::settled);
	}

	private boolean started() {
		return present().stream().anyMatch(m -> m.setup != null);
	}

	void everyoneReady() {
		await("everyone ready", 5000, () -> {
			if (started()) {
				return true;
			}
			final Machine owner = owner();
			if ((owner == null) || !settled()) {
				return false;
			}
			boolean all = true;
			for (final Machine m : present()) {
				if ((m != owner) && !seatOf(m, owner.lobby).ready) {
					m.session.client().setReady(true);
					all = false;
				}
			}
			return all;
		});
	}

	/** What the machines start is one game, that of the lobby each of them saw last. */
	void startFromLobby() {
		await("the start", 5000, () -> {
			everyoneReady();
			final Machine owner = owner();
			if (owner != null) {
				owner.session.client().requestStart();
				sleep(this.countdownMs / 2);
			}
			return started();
		});
		await("the start for everyone", 3000, () -> present().stream().allMatch(m -> m.setup != null));
		String first = null;
		for (final Machine m : present()) {
			final String seats = seats(m.setup.slots) + m.setup.participants.size() + "/" + m.setup.seed + "/"
					+ Arrays.toString(m.setup.hostOrder);
			first = first == null ? seats : first;
			if (!seats.equals(first)) {
				this.failures.add(m.name + " starts " + seats + ", another one " + first);
			}
			if (!seats(m.lobby.slots).equals(seats(m.setup.slots))) {
				this.failures.add(m.name + " saw " + seats(m.lobby.slots) + ", starts " + seats(m.setup.slots));
			}
			if (!m.mapReady) {
				this.failures.add(m.name + " starts without the map");
			}
			final java.util.Set<Integer> colors = new java.util.HashSet<Integer>();
			for (final SlotInfo s : m.lobby.slots) {
				if ((s.kind == LanProtocol.SLOT_HUMAN) || (s.kind == LanProtocol.SLOT_COMPUTER)) {
					if (!colors.add(s.color)) {
						this.failures.add("two players of one color");
					}
				}
				if ((s.kind == LanProtocol.SLOT_HUMAN) && !s.ready) {
					this.failures.add("the game starts though " + s.name + " is not ready");
				}
			}
		}
	}

	void start() {
		this.startWhenReady = true;
		final Machine host = this.machines.get(0);
		await("the game's start", 5000, () -> {
			host.session.client().requestStart();
			return host.session.client().setup() != null;
		});
	}

	void startAndPlay(final int steps) {
		start();
		awaitSteps(steps, 6000);
	}

	/** Until every machine that still plays has made so many more steps. */
	void awaitSteps(final int steps, final long ms) {
		final Map<Machine, Integer> from = new HashMap<Machine, Integer>();
		for (final Machine m : this.machines) {
			from.put(m, m.ticksMade);
		}
		await(steps + " more steps by everyone", ms, () -> {
			for (final Machine m : this.machines) {
				if ((m.end == null) && !m.quitting && ((m.ticksMade - from.get(m)) < steps)) {
					return false;
				}
			}
			return true;
		});
	}

	/** Every machine but the one given is through with the session, however it ended. */
	void awaitAllEnded(final long ms) {
		await("an end for everyone", ms, () -> {
			for (final Machine m : this.machines) {
				if (m.end == null) {
					return false;
				}
			}
			return true;
		});
	}

	Machine guest() {
		return this.machines.get(1 + this.random.nextInt(this.machines.size() - 1));
	}

	void sleep(final long ms) {
		try {
			Thread.sleep(ms);
		}
		catch (final InterruptedException e) {
			throw new IllegalStateException(e);
		}
	}

	boolean await(final String what, final long ms, final BooleanSupplier done) {
		final long end = System.nanoTime() + (ms * 1_000_000L);
		while (!done.getAsBoolean()) {
			if (System.nanoTime() > end) {
				final StringBuilder at = new StringBuilder();
				for (final Machine m : this.machines) {
					at.append(' ').append(m.name).append(m.end != null ? ":" + m.end
							: "@" + m.tick + (m.paused ? " paused" : "") + (m.loading ? " loading" : ""));
					if (m.end == null) {
						at.append(" (orders ").append(m.ownOrders).append(" of ").append(m.ordersSent).append(", ")
								.append(m.buffers()).append(')');
					}
				}
				throw new AssertionError("waited in vain for " + what + ":" + at);
			}
			if (this.announced) {
				announcementsAreHeard();
			}
			sleep(2);
		}
		return true;
	}

	/** The machines that still play agree who the host is and what happened: the game did not fall apart into several. */
	void checkOneGame() {
		int host = -1;
		final Map<Integer, Integer> made = new HashMap<Integer, Integer>();
		for (final Machine m : this.machines) {
			if (m.end != null) {
				continue;
			}
			for (final Map.Entry<Integer, Integer> e : m.sumsMade.entrySet()) {
				final Integer other = made.putIfAbsent(e.getKey(), e.getValue());
				if ((other != null) && !other.equals(e.getValue())) {
					this.failures.add(m.name + " has another step " + e.getKey() + " in its game");
					break;
				}
			}
			final int its = m.session.client().hostId();
			if ((host >= 0) && (its != host)) {
				this.failures.add("several games: " + m.name + " plays with host " + its + ", others with " + host);
			}
			host = its;
		}
	}

	/** Every order a player gave (and that was sent) is in the game once and in order. */
	void checkOrders() {
		for (final Machine m : this.machines) {
			m.giving = false;
		}
		for (final Machine m : this.machines) {
			if (m.end == null) {
				await("the last order of " + m.name + " (" + m.ordersSent + ")", 8000,
						() -> (m.ownOrders == m.ordersSent) || excused(m.start.localSlot(), m.ordersSent));
				// what was ordered in a game that is dropped may go with it
				if ((m.ordersDoubled != 0) || ((m.ordersLost != 0) && (m.restarts == 0))) {
					this.failures.add(m.name + ": " + m.ordersLost + " of its orders lost, " + m.ordersDoubled
							+ " of all twice");
				}
			}
		}
	}

	String story() {
		final StringBuilder s = new StringBuilder();
		synchronized (this.log) {
			for (final String line : this.log) {
				s.append("    ").append(line).append('\n');
			}
		}
		return s.toString();
	}

	@Override
	public void close() throws Exception {
		for (final Machine m : this.machines) {
			if (m.end == null) {
				m.end = "closed by the test";
			}
		}
		for (final Machine m : this.machines) {
			m.thread.join(2000);
			if (m.end.equals("left") && (m.session.host() != null)) {
				// a host that hands its game over closes by itself
				m.session.awaitClosed(3000);
			}
			m.session.close();
			if (m.radio.sessionLocks != 0) {
				this.failures.add(m.name + " still holds the radio");
			}
		}
		this.net.close();
		if (this.map != null) {
			try (java.util.stream.Stream<java.nio.file.Path> files = java.nio.file.Files
					.walk(this.map.getParentFile().toPath())) {
				files.sorted(java.util.Comparator.reverseOrder()).forEach(f -> f.toFile().delete());
			}
		}
	}

	/**
	 * Whether the sum of the step is that of the others. A host that is switched off may have played a turn that was
	 * still on its way to the others; its game ended with it, and the others go on without that turn.
	 */
	private boolean isTheSame(final Machine machine, final int step, final Integer sum) {
		synchronized (this.sumsBy) {
			final Integer other = this.sums.get(step);
			final boolean same = (other == null) || other.equals(sum) || this.sumsBy.get(step).off
					|| (this.sumsBy.get(step).end != null);
			if (same) {
				this.sums.put(step, sum);
				this.sumsBy.put(step, machine);
			}
			return same;
		}
	}
}
