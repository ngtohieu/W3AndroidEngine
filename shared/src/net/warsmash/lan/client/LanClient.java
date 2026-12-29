package net.warsmash.lan.client;

import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;

import net.warsmash.lan.LanGameSetup;
import net.warsmash.lan.RejoinKey;
import net.warsmash.lan.TurnArchive;
import net.warsmash.lan.host.LanHost;
import net.warsmash.lan.maps.LanMapIndex;
import net.warsmash.lan.protocol.LanData;
import net.warsmash.lan.protocol.LanData.CmdEntry;
import net.warsmash.lan.protocol.LanData.TurnData;
import net.warsmash.lan.protocol.LanMessage;
import net.warsmash.lan.protocol.LanMessages;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.protocol.LanProtocolException;
import net.warsmash.lan.protocol.LanTimings;
import net.warsmash.lan.transport.LanConnection;
import net.warsmash.lan.transport.LanDiscovery;
import net.warsmash.lan.transport.LanLog;
import net.warsmash.lan.transport.LanLoop;

/**
 * A participant's side: lobby copy, map check and download, turn intake and the command queue with sequence numbers.
 * A command stays
 * pending until a turn contains its sequence number, so a command is never lost and never executed twice, even over
 * a cut and a reconnect. Turns are exposed through {@link #pollTurn()} for the game thread.
 * <p>
 * With {@link Config#mapIndex} set, every announced map is looked up on this device and downloaded from the host if
 * missing; the host is told the outcome and does not accept READY before {@link #MAP_READY}.
 */
public final class LanClient {
	/** Map states reported to {@link Listener#onMapState}. */
	public static final int MAP_CHECKING = 0;
	public static final int MAP_DOWNLOADING = 1;
	public static final int MAP_VERIFYING = 2;
	public static final int MAP_READY = 3;
	public static final int MAP_FAILED = 4;

	/** The reason the client's disconnect event carries when the player left on purpose. */
	public static final String LEFT_REASON = "left";

	/** What the player sees when a download fails; the cause is in the failure code. */
	public static final String MAP_FAILED_TEXT = "Map download failed";

	/** A timed command that never comes back in a turn (the host refused it) is given up after this. */
	private static final long COMMAND_TIMING_EXPIRY_NANOS = 10_000_000_000L;

	/** Event sink; override what you need. Delivered through the configured executor. */
	public abstract static class Listener {
		public void onWelcome(final LanMessages.Welcome welcome) {
		}

		public void onLobby(final LanMessages.LobbyState lobby) {
		}

		public void onChat(final LanMessages.Chat chat) {
		}

		public void onReject(final LanMessages.Reject reject) {
		}

		public void onKicked(final String reason) {
		}

		public void onCountdown(final int seconds) {
		}

		public void onCountdownCancel() {
		}

		public void onStart(final LanGameSetup setup) {
		}

		public void onLoadProgress(final int participant, final int percent) {
		}

		public void onGo() {
		}

		public void onTurn(final TurnData turn) {
		}

		public void onLag(final List<LanData.LagEntry> entries) {
		}

		public void onLagEnd() {
		}

		public void onDesync(final LanMessages.Desync desync) {
		}

		public void onPlayerState(final int participant, final int controlScheme) {
		}

		/** The delay in ms of each participant's link to the host in a running game, 0 where it is not known. */
		public void onDelays(final Map<Integer, Integer> delays) {
		}

		public void onGameEnd(final int reason) {
		}

		/** The host answered a rejoin: {@code total} archived turns will be replayed from {@code from}. */
		public void onRejoin(final LanGameSetup setup, final int from, final int total) {
		}

		public void onCaughtUp() {
		}

		/**
		 * The game this client plays must start over: {@code kind} is a {@code LanProtocol.RESYNC_} value ({@code
		 * RESYNC_DESYNC} with the step the sums first differed at, {@code RESYNC_TURNS} when the turns it holds are not
		 * the game's, {@code RESYNC_GIVE_UP} when it cannot stay in sync and takes no more part). The turns of the
		 * game come from the first one again; the engine plays them in a new game, then {@link #resumeTurns} runs.
		 */
		public void onResync(final int kind, final int tick) {
		}

		/** The link of a running game broke; the client keeps trying to get back for a while. */
		public void onReconnecting() {
		}

		/** The game answered again after {@link #onReconnecting}. */
		public void onReconnected() {
		}

		public void onDisconnected(final String reason) {
		}

		/** The host is gone and the game looks for a new one; {@link #onHostChanged} says when it has one. */
		public void onMigrating() {
		}

		/** Another participant is the host now; the turns go on from {@code firstTurn} (0 in a lobby). */
		public void onHostChanged(final int newHost, final int firstTurn) {
		}

		/** This client became the host: the game it plays goes on with the host given here, in this process. */
		public void onPromoted(final LanHost host) {
		}

		/**
		 * The state of the lobby map on this device. {@code file} is set in {@link LanClient#MAP_READY} (null when
		 * no index is configured), {@code failure} (a {@link MapDownload} FAIL_ code) in {@link LanClient#MAP_FAILED}.
		 */
		public void onMapState(final int state, final LanData.MapInfo map, final File file, final int failure) {
		}

		/** Bytes received so far (first call: what an earlier attempt left); at most about ten times a second. */
		public void onMapProgress(final long done, final int total) {
		}
	}

	public static final class Config {
		public String engineVersion = "";
		public String buildCommit = "";
		public boolean officialBuild;
		public long dataChecksum;
		public String playerName = "Player";
		public String portrait = "";
		public int listenPort;
		public int controlScheme;
		public int wantedRole = LanProtocol.ROLE_PLAYER;
		/** Acknowledge each turn as soon as it arrives; the engine turns this off and calls {@link #turnProcessed}. */
		public boolean autoAck = true;
		/**
		 * Tell the listener of each turn; the engine takes the turns with {@link #pollTurn} only, and an event of every
		 * turn of a long game would keep them all in memory until its next frame.
		 */
		public boolean turnEvents = true;
		/** Report LOADED right after START; the engine turns this off and calls {@link #loaded}. */
		public boolean autoLoad;
		/** Where events go; null runs them on the network thread. */
		public Executor events;
		/** Finds maps on this device and receives downloads; null leaves maps to the caller (reported as present). */
		public LanMapIndex mapIndex;
		/** The key of a running game this client comes back to after the app restarted; null for a new join. */
		public RejoinKey rejoinKey;
		/**
		 * Report CAUGHT_UP as soon as the archived turns have arrived; the engine turns this off and calls
		 * {@link #caughtUp} once it has played them.
		 */
		public boolean autoCaughtUp = true;
		/** How long a lost link of a running game is retried before the loss is reported; 0 reports it at once. */
		public int reconnectMs;
		/** A map download with no data for this long fails (its part file is kept for a retry). */
		public int mapStallMs = 15000;
		/**
		 * What a host made by this client is like (version, data, validator, turn length, ...). Set, the client listens
		 * for the others and takes the game over when the host is gone and it is next in the order; null never hosts.
		 */
		public LanHost.Config hostTemplate;
		/**
		 * The same for the player of the machine that hosts, from when its host has left the game to another one: from
		 * then on it is a guest like the others. The host's own settings and no copy: they follow the lobby's map.
		 */
		public LanHost.Config templateOnceGuest;
		/** The host this machine runs, whose packed turns this client holds too instead of its own; null for none. */
		public LanHost ownHost;
		/** Whether this machine may become a host now (it has a network); null for always. */
		public java.util.function.BooleanSupplier canHost;
		/** The routers of the network this machine is on (see {@code LanNetwork.routers}); null when nothing tells. */
		public java.util.function.Supplier<List<InetSocketAddress>> routers;
		/**
		 * What hears the games announced on the network, made for the given loop and not opened yet; null when nothing
		 * does. A game whose host is lost is looked for there too: its host may have another address now.
		 */
		public java.util.function.Function<LanLoop, LanDiscovery> discovery;
	}

	/**
	 * Turns of the game so far that are only in the history until the game takes them: a player who comes back to a long
	 * game takes many minutes to play it through, and the turns of six hours unpacked are more than a phone has room for.
	 */
	private static final class KeptTurns {
		final TurnArchive history;
		final int to;
		/** The next one the game takes; the game thread's. */
		int next;

		KeptTurns(final TurnArchive history, final int from, final int to) {
			this.history = history;
			this.next = from;
			this.to = to;
		}
	}

	private final LanLoop loop;
	private final Config config;
	private final Listener listener;
	/** What the game has not taken yet, in order: a {@link TurnData}, or {@link KeptTurns} for turns sent together. */
	private final ConcurrentLinkedQueue<Object> turns = new ConcurrentLinkedQueue<Object>();
	/** The steps of the turns in {@link #turns}: released by the host and not yet taken by the game. */
	private final AtomicInteger queuedSteps = new AtomicInteger();
	private final Map<Integer, byte[]> pending = new LinkedHashMap<Integer, byte[]>();
	private final Object cmdLock = new Object();
	private int nextSeq;
	/** Commands the game has given and the network loop has not taken yet, oldest first; under {@link #cmdLock}. */
	private final ArrayDeque<byte[]> given = new ArrayDeque<byte[]>();
	/** The highest number of a command sent over the link there is now; the host has or gets all up to it. */
	private int sentSeq;
	/** The last number a turn of the game held here carried: a new host may still be given that turn. */
	private int carriedSeq;
	/** How many commands sent over this link no turn has carried yet; never more than the host queues. */
	private int inFlight;
	/**
	 * Commands that went with a dropped game, by their number. The host may have some of them all the same, which come in
	 * a turn before the one that counts this player in again; the others are given to {@link #unsentListener} then.
	 */
	private final Map<Integer, byte[]> dropped = new LinkedHashMap<Integer, byte[]>();
	/** Told, on the network loop, of each command that reached no turn and never will by itself. */
	private volatile java.util.function.Consumer<byte[]> unsentListener = command -> {
	};
	/** Commands wait here for the ones before them to be carried. */
	private boolean heldBack;
	/** On a new link of a running game no command goes ahead of the ones that wait for the host's answer. */
	private boolean commandsWait;
	// Fields below are written on the network loop only; the game thread reads them without asking the loop.
	private volatile LanConnection conn;
	private volatile InetSocketAddress lastAddress;
	private volatile boolean welcomed;
	private volatile int participantId = LanProtocol.NO_PARTICIPANT;
	private volatile int mySlot = LanProtocol.NO_SLOT;
	private byte[] token;
	private long gameId;
	/** The key to store for a later rejoin, made again where the token, the game or the address change. */
	private volatile RejoinKey keptKey;
	private volatile LanGameSetup setup;
	private volatile int lastTurn = -1;
	private volatile boolean inGame;
	private volatile boolean leaving;
	private int leaveReason;
	private Runnable afterLeaving;
	private volatile boolean catchingUp;
	private volatile int catchUpTotal;
	private volatile long catchUpSteps;
	private volatile long catchUpTarget;
	private volatile boolean runningJoin;
	/** The game is played again from its first turn and has not reached the present yet. */
	private volatile boolean playingAgain;
	/** It has come back to a running game and does not hold all the turns there were when it came. */
	private boolean lacksTheGame;
	/** After a resync: no turns go to the game that is being dropped, and none of its sums or acknowledgments to the host. */
	private volatile boolean held;
	/** Whether the game has taken any turn from {@link #pollTurn}; turns nobody has played yet are free to keep. */
	private volatile boolean polled;
	private volatile int resyncKind = -1;
	/** After a RESYNC and before the REJOIN that answers it: turns still on their way are the dropped game's. */
	private boolean awaitingRejoin;
	private volatile int resyncTick = -1;
	private boolean rejoinAttempt;
	private long reconnectUntil;
	private boolean rejectedWhileReconnecting;
	private boolean userClosed;
	private int ackedSentTo = -1;
	/**
	 * The last turn the game has played every step of, whether or not the host heard of it: a reconnecting client
	 * tells the host this, not the turns it holds.
	 */
	private int doneTurn = -1;
	/** A command of this player being timed from its sending to the turn that applies it; 0 for none. */
	private volatile int timedSeq;
	private volatile long timedSince;
	private volatile TurnArchive history;
	/**
	 * The sums this client reported, by step: a host that takes the game over compares what comes after it with them,
	 * as the host it replaces compared with its own log.
	 */
	private final java.util.TreeMap<Integer, LanMessages.Checksum> reportedSums =
			new java.util.TreeMap<Integer, LanMessages.Checksum>();
	/** The differences the hosts told of, one for a step. */
	private final java.util.TreeMap<Integer, LanMessages.Desync> desyncs =
			new java.util.TreeMap<Integer, LanMessages.Desync>();
	private final Map<Integer, Integer> presence = new java.util.HashMap<Integer, Integer>();
	private volatile int hostId = LanProtocol.NO_PARTICIPANT;
	private int phase = LanProtocol.STATE_LOBBY;
	private LanMessages.LobbyState lastLobby;
	/** Where the others of a running game listen now, as far as that is not where they did at its start. */
	private final Map<Integer, LanData.MemberInfo> movedTo = new java.util.HashMap<Integer, LanData.MemberInfo>();
	/**
	 * The seat as last asked for. It is kept once it is shown too: the host may have been gone before the next one
	 * heard of it.
	 */
	private LanMessages.SlotRequest wish;
	/** The host has decided on the wish: what its lobby shows is what the player has, a refused choice ends there. */
	private boolean wishHeard;
	private int wishNumber;
	/** The last seat request as it was made, to tell which choice the next one takes back. */
	private LanMessages.SlotRequest lastAsked;
	/** The lobby's map the wish was made on; {@link #mapInfo} does not tell, every new link begins without one. */
	private LanData.MapInfo wishMap;
	private boolean welcomedOnce;
	private boolean ended;
	private boolean loadedSent;
	private boolean simPausedNow;
	private volatile boolean migrating;
	/** What hears the games announced while the host is looked for; null for nothing. */
	private LanDiscovery listening;
	/** Where the game is announced and has not been asked for yet, or null; asked once a round. */
	private InetSocketAddress announcedAt;
	private boolean askedWhereAnnounced;
	private boolean attempting;
	private String lostReason = "";
	private volatile String disconnectReason;
	private long migrateDeadline;
	private int candidateIndex;
	private LanStandby standby;
	private volatile int ownListenPort;
	private volatile LanHost promotedHost;
	private LanLoop.Timer candidateTimer;
	/** Where the game of this machine's own host went on, for a client that was not connected when it did. */
	private InetSocketAddress ownHostWentTo;
	/** Where the host was that this client last played with. */
	private InetSocketAddress hostAddress;
	/** Nothing listens where the host was: it is gone for sure, and not only out of this client's reach. */
	private boolean hostRefused;
	/** When the lost host was last asked for again during the search, -1 before that. */
	private long hostAskedAt = -1;
	/** When the router last answered since the host was lost, -1 while it has not: this machine's own link works. */
	private long routerAnsweredAt = -1;
	private int routerQuestion;
	/** When the last attempt to get the link to the host back began. */
	private long hostTriedAt = -1;
	/** The search is at a participant that comes after this one in the order of the hosts. */
	private boolean askingLater;
	private LanData.MapInfo mapInfo;
	private volatile int mapState = -1;
	private volatile File mapFile;
	private MapDownload download;
	private int mapGeneration;
	private long lastMapEvent;
	private long lastMapStatus;

	public LanClient(final LanLoop loop, final Config config, final Listener listener) {
		this.loop = loop;
		this.config = config;
		this.listener = listener;
		this.history = newHistory();
		loop.addShutdownHook(new Runnable() {
			@Override
			public void run() {
				cancelDownload(false);
			}
		});
	}



	// -------------------------------------------------------------- connecting

	/** Connects and sends HELLO; the outcome arrives as onWelcome / onReject / onDisconnected. */
	public void connect(final InetSocketAddress address) {
		final RejoinKey key = this.config.rejoinKey;
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				openStandby();
				LanClient.this.wish = null;
				LanClient.this.wishMap = null;
				if (key != null) {
					LanClient.this.token = key.token();
					LanClient.this.gameId = key.gameId;
					publishKey();
				}
			}
		});
		connect(address, key != null);
	}

	/**
	 * The host has left the game to the one at that address. Until that one has said so itself, who it is matters if it
	 * is lost too: this client's own seat, or that of the former host, is then one of those that may take over.
	 */
	private void goesOnAt(final InetSocketAddress address) {
		this.hostAddress = address;
		becomeGuest();
		if (this.setup == null || this.phase == LanProtocol.STATE_LOBBY) {
			return;
		}
		int other = LanProtocol.NO_PARTICIPANT;
		for (final LanData.ParticipantInfo p : this.setup.participants) {
			final Integer state = this.presence.get(p.id);
			if (p.id == this.hostId || (state != null && state == LanProtocol.PRESENCE_LEFT)) {
				continue;
			}
			if (address.equals(candidateAddress(p.id))) {
				this.hostId = p.id;
				return;
			}
			if (other == LanProtocol.NO_PARTICIPANT) {
				other = p.id;
			}
		}
		if (this.hostId == this.participantId && other != LanProtocol.NO_PARTICIPANT) {
			// It has another address since. This client hosts nothing any more, whichever of the others does.
			this.hostId = other;
		}
	}

	/** This machine's own host has left the game to another one. */
	private void becomeGuest() {
		if (this.config.hostTemplate == null && this.config.templateOnceGuest != null) {
			this.config.hostTemplate = this.config.templateOnceGuest;
			openStandby();
		}
	}

	private void openStandby() {
		if (this.config.hostTemplate == null || this.standby != null) {
			return;
		}
		final LanStandby s = new LanStandby(this.loop, new LanStandby.Owner() {
			@Override
			public boolean hostAlive() {
				return LanClient.this.conn != null && LanClient.this.welcomed && !LanClient.this.migrating;
			}

			@Override
			public InetSocketAddress hostAddress() {
				return LanClient.this.lastAddress;
			}

			@Override
			public boolean searching() {
				return (LanClient.this.conn == null || !LanClient.this.welcomed)
						&& (reconnecting() || LanClient.this.migrating);
			}

			@Override
			public boolean lacksTheGame() {
				return onlyPartOfTheGame();
			}

			@Override
			public void someoneWaits() {
				// Whoever came relies on this one: nobody after it is asked any more.
				if (LanClient.this.migrating && LanClient.this.askingLater) {
					LanClient.this.candidateIndex = Math.max(0,
							candidates().indexOf(LanClient.this.participantId));
					if (LanClient.this.conn != null && !LanClient.this.welcomed) {
						LanClient.this.conn.close("asked here meanwhile");
					}
				}
			}
		});
		try {
			this.ownListenPort = s.open(this.config.hostTemplate.port, this.config.hostTemplate.portTries);
			this.standby = s;
			this.loop.addShutdownHook(new Runnable() {
				@Override
				public void run() {
					s.close();
				}
			});
		}
		catch (final IOException e) {
			LanLog.warn("cannot listen for a host change; this machine will not take the game over", e);
		}
	}

	/**
	 * Comes back to the running game from its first turn after the engine started over (the graphics were lost, say):
	 * the turns already received are dropped, since the new game has applied none of them.
	 */
	public void rejoinFromStart() {
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				LanClient.this.turns.clear();
				LanClient.this.queuedSteps.set(0);
				LanClient.this.lastTurn = -1;
				LanClient.this.ackedSentTo = -1;
				LanClient.this.doneTurn = -1;
				dropCommands();
				LanClient.this.runningJoin = false;
				LanClient.this.lacksTheGame = true;
				LanClient.this.held = false;
				resetHistory();
				final InetSocketAddress a = LanClient.this.lastAddress;
				if (a != null) {
					connect(a, true);
				}
			}
		});
	}

	/** Reconnects to the same game with the stored key, asking only for the turns this client lacks. */
	public void reconnect() {
		final InetSocketAddress a = this.lastAddress;
		if (a == null) {
			throw new IllegalStateException("never connected");
		}
		connect(a, true);
	}

	public void reconnect(final InetSocketAddress address) {
		connect(address, true);
	}

	private void connect(final InetSocketAddress address, final boolean rejoin) {
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				// A new link starts a new stay: an earlier leave must not make this one look like a leave.
				LanClient.this.leaving = false;
				LanClient.this.userClosed = false;
				open(address, rejoin);
			}
		});
	}

	/** As {@link #connect}, for the link looked for again: a player who left meanwhile comes only to say so. */
	private void open(final InetSocketAddress address, final boolean rejoin) {
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				if (LanClient.this.conn != null) {
					final LanConnection old = LanClient.this.conn;
					LanClient.this.conn = null;
					old.close("reconnecting");
				}
				LanClient.this.rejectedWhileReconnecting = false;
				LanClient.this.ended = false;
				LanClient.this.disconnectReason = null;
				LanClient.this.lastAddress = address;
				LanClient.this.hostTriedAt = LanLoop.nowMs();
				publishKey();
				LanClient.this.loop.connect(address, LanClient.this.loop.timings().connectTimeoutMs,
						new LanLoop.ConnectCallback() {
							@Override
							public void onConnected(final LanConnection c) {
								attach(c, rejoin);
							}

							@Override
							public void onFailed(final IOException error) {
								// One that starts over may be the first to find the host gone.
								if (reconnecting() || (rejoin && onlyPartOfTheGame() && mayReconnect())) {
									if (migrationEnabled() && LanLoop.refused(error)) {
										// nothing listens where the host was: it is gone, no need to wait for it
										LanClient.this.hostRefused = address.equals(LanClient.this.hostAddress);
										startMigration("connect failed: " + error.getMessage());
										return;
									}
									retryLater("connect failed: " + error.getMessage());
									return;
								}
								disconnected("connect failed: " + error.getMessage());
							}
						});
			}
		});
	}

	private void attach(final LanConnection c, final boolean rejoin) {
		attach(c, rejoin, false);
	}

	/** @param migrate sends MIGRATE_HELLO, which a candidate for the new host takes in place of a HELLO */
	private void attach(final LanConnection c, final boolean rejoin, final boolean migrate) {
		this.conn = c;
		this.sentSeq = 0;
		this.commandsWait = this.inGame;
		this.welcomed = false;
		// A lobby has no game to play through: coming back to one is a join with the old seat.
		final boolean lobbyBack = this.welcomedOnce && this.phase == LanProtocol.STATE_LOBBY;
		this.rejoinAttempt = rejoin && !lobbyBack;
		// the new session starts with no map status at the host, so the map is judged again on WELCOME
		cancelDownload(false);
		this.mapInfo = null;
		c.setListener(new LanConnection.Listener() {
			@Override
			public void onMessage(final LanConnection connection, final LanMessage m) {
				if (connection == LanClient.this.conn) {
					handle(m);
				}
			}

			@Override
			public void onClosed(final LanConnection connection, final String reason) {
				if (connection == LanClient.this.conn) {
					LanClient.this.conn = null;
					cancelDownload(false);
					if (LanClient.this.migrating) {
						nextCandidate();
						return;
					}
					if (mayReconnect() || leaveUnheard()) {
						retryLater(reason);
						return;
					}
					LanClient.this.catchingUp = false;
					LanClient.this.reconnectUntil = 0;
					disconnected(LanClient.this.leaving ? LEFT_REASON : reason);
				}
			}
		});
		final LanMessages.Hello h = new LanMessages.Hello();
		h.engineVersion = this.config.engineVersion;
		h.buildCommit = this.config.buildCommit;
		h.officialBuild = this.config.officialBuild;
		h.dataChecksum = this.config.dataChecksum;
		h.playerName = this.config.playerName;
		h.portrait = this.config.portrait;
		h.listenPort = this.ownListenPort != 0 ? this.ownListenPort : this.config.listenPort;
		h.controlScheme = this.config.controlScheme;
		h.wantedRole = this.config.wantedRole;
		if ((migrate || lobbyBack) && rejoin && this.token != null && this.participantId != LanProtocol.NO_PARTICIPANT) {
			final LanMessages.MigrateHello hello = new LanMessages.MigrateHello(this.participantId, this.token,
					this.inGame ? this.lastTurn : -1, this.inGame ? Math.min(this.doneTurn, this.lastTurn) : -1,
					new ArrayList<CmdEntry>(), h.listenPort);
			hello.digest = this.inGame ? heldDigest(this.lastTurn + 1) : 0;
			c.send(hello);
			return;
		}
		if (rejoin && this.token != null) {
			h.rejoin = new RejoinKey(this.gameId, this.token).toRejoinData(this.lastTurn + 1,
					Math.min(this.doneTurn, this.lastTurn));
			h.rejoin.digest = heldDigest(this.lastTurn + 1);
		}
		c.send(h);
	}

	/** Tells a host whether the first turns held here are those of its game, whoever made them. */
	private long heldDigest(final int turns) {
		try {
			return this.history.digest(turns);
		}
		catch (final LanProtocolException e) {
			LanLog.warn("the turns held cannot be told", e);
			return 0;
		}
	}

	// -------------------------------------------------------------- reconnecting

	private boolean reconnecting() {
		return this.reconnectUntil != 0;
	}

	/**
	 * Whether a link that just closed is worth trying to get back: a running game, not left, not refused, and not
	 * closed because this device could not get the map (it would only load it once more).
	 */
	private boolean mayReconnect() {
		return this.config.reconnectMs > 0 && (this.inGame || (this.welcomedOnce && migrationEnabled()))
				&& this.token != null && !this.leaving && !this.userClosed && !this.ended
				&& !this.rejectedWhileReconnecting && this.mapState != MAP_FAILED && this.lastAddress != null;
	}

	/** Whether the player left while the link was looked for and this try broke before the host could be told. */
	private boolean leaveUnheard() {
		return this.leaving && reconnecting() && !this.welcomed && !this.userClosed
				&& !this.rejectedWhileReconnecting;
	}

	private boolean migrationEnabled() {
		return this.config.hostTemplate != null && this.standby != null && this.config.reconnectMs > 0;
	}

	/** Waits a moment and tries again, until the time for it is up; then the loss is reported. */
	private void retryLater(final String reason) {
		final long now = LanLoop.nowMs();
		if (this.reconnectUntil == 0) {
			this.reconnectUntil = now + (migrationEnabled() ? this.loop.timings().hostGoneMs
					: this.config.reconnectMs);
			this.routerAnsweredAt = -1;
			fire(new Runnable() {
				@Override
				public void run() {
					LanClient.this.listener.onReconnecting();
				}
			});
		}
		if (migrationEnabled() && now >= this.reconnectUntil && !this.rejectedWhileReconnecting) {
			startMigration(reason);
			return;
		}
		if (now >= this.reconnectUntil || this.rejectedWhileReconnecting) {
			this.reconnectUntil = 0;
			this.catchingUp = false;
			disconnected(this.leaving ? LEFT_REASON : reason);
			return;
		}
		askRouter();
		this.loop.schedule(this.loop.timings().reconnectRetryMs, new Runnable() {
			@Override
			public void run() {
				if (reconnecting() && LanClient.this.conn == null) {
					if (LanClient.this.userClosed) {
						LanClient.this.reconnectUntil = 0;
						LanClient.this.catchingUp = false;
						disconnected("closed by client");
						return;
					}
					if (LanClient.this.ownHostWentTo != null) {
						goesOnAt(LanClient.this.ownHostWentTo);
						LanClient.this.lastAddress = LanClient.this.ownHostWentTo;
						LanClient.this.ownHostWentTo = null;
						LanClient.this.reconnectUntil = LanLoop.nowMs() + LanClient.this.config.reconnectMs;
					}
					open(LanClient.this.lastAddress, true);
				}
			}
		});
	}

	/**
	 * The host of this machine, at {@code was}, has left its game to the one at {@code now}. Its players are told over
	 * their links; this one hears it here as well, since its own link may have just been broken and nothing listens at
	 * the old address any more.
	 */
	public void ownHostWent(final InetSocketAddress was, final InetSocketAddress now) {
		this.loop.execute(new Runnable() {
			@Override
			public void run() {
				if (was.equals(LanClient.this.lastAddress)) {
					if (LanClient.this.migrating) {
						goesOnAt(now);
						return;
					}
					LanClient.this.ownHostWentTo = now;
				}
			}
		});
	}

	/** The host took the client back (REJOIN, or START of a game still loading). */
	private void reconnected() {
		if (this.reconnectUntil != 0) {
			this.reconnectUntil = 0;
			fire(new Runnable() {
				@Override
				public void run() {
					LanClient.this.listener.onReconnected();
				}
			});
		}
		// a host that has just taken over does not know the game stands still
		if (this.simPausedNow && this.conn != null) {
			this.conn.send(new LanMessages.AppState(LanProtocol.SIM_PAUSED));
		}
	}

	private void fire(final Runnable r) {
		final Executor e = this.config.events;
		if (e == null) {
			r.run();
		}
		else {
			e.execute(r);
		}
	}

	// ---------------------------------------------------------------- incoming

	private void handle(final LanMessage m) {
		switch (m.type()) {
		case LanProtocol.WELCOME: {
			final LanMessages.Welcome w = (LanMessages.Welcome) m;
			this.welcomed = true;
			this.welcomedOnce = true;
			this.participantId = w.participantId;
			this.token = w.slotToken;
			this.gameId = w.gameId;
			publishKey();
			this.hostId = w.ownerId;
			if (this.migrating || this.migrateDeadline != 0) {
				if (this.migrating && w.ownerId != this.participantId && this.lastAddress.equals(this.hostAddress)) {
					// the old host after all: this was a link that broke, not a change of the host
					this.reconnectUntil = LanLoop.nowMs() + this.loop.timings().hostGoneMs;
				}
				endMigration();
			}
			this.hostAddress = this.lastAddress;
			this.ownHostWentTo = null;
			this.hostRefused = false;
			if (this.leaving) {
				this.conn.send(new LanMessages.Leave(this.leaveReason));
				this.conn.closeAfterFlush(LEFT_REASON);
				return;
			}
			if (this.phase != LanProtocol.STATE_IN_GAME) {
				this.phase = w.gameState;
				this.lacksTheGame = w.gameState == LanProtocol.STATE_IN_GAME;
			}
			this.lastLobby = w.lobby;
			keepAddresses(w.lobby);
			seatShown(w.lobby);
			for (final LanData.SlotInfo s : w.lobby.slots) {
				if (s.participantId == w.participantId && s.kind == LanProtocol.SLOT_HUMAN) {
					this.mySlot = s.index;
				}
			}
			LanLog.info("joined as participant " + w.participantId + ", slot " + this.mySlot + ", state "
					+ w.gameState);
			// A client coming back to a running game has no lobby to show; a link that only broke has nothing new.
			if (!this.rejoinAttempt || this.reconnectUntil == 0) {
				fire(new Runnable() {
					@Override
					public void run() {
						LanClient.this.listener.onWelcome(w);
					}
				});
			}
			if (!this.rejoinAttempt) {
				fire(new Runnable() {
					@Override
					public void run() {
						LanClient.this.listener.onLobby(w.lobby);
					}
				});
			}
			checkMap(w.lobby.map);
			if (w.gameState == LanProtocol.STATE_LOBBY || (w.gameState == LanProtocol.STATE_LOADING && this.inGame)) {
				reconnected();
			}
			if (w.gameState == LanProtocol.STATE_LOBBY && this.conn != null) {
				sendWish(w.lobby);
			}
			if (w.gameState == LanProtocol.STATE_LOADING && this.loadedSent && this.conn != null) {
				// a host that took the game over while it loaded has to hear it again
				this.conn.send(new LanMessages.Loaded());
			}
			return;
		}
		case LanProtocol.REJECT: {
			final LanMessages.Reject r = (LanMessages.Reject) m;
			if (this.migrating) {
				// that candidate does not take this client: the next one is tried when its connection closes
				if (this.conn != null) {
					this.conn.close("rejected: " + r.text);
				}
				return;
			}
			if (reconnecting()) {
				this.rejectedWhileReconnecting = true;
			}
			fire(new Runnable() {
				@Override
				public void run() {
					LanClient.this.listener.onReject(r);
				}
			});
			return;
		}
		case LanProtocol.LOBBY_STATE: {
			final LanMessages.LobbyState ls = (LanMessages.LobbyState) m;
			keepAddresses(ls);
			if (this.phase != LanProtocol.STATE_LOBBY) {
				// nothing else of the lobby counts once the game has started
				if (this.phase == LanProtocol.STATE_IN_GAME) {
					delaysChanged(ls);
				}
				return;
			}
			this.lastLobby = ls;
			seatShown(ls);
			if (this.wishHeard) {
				wishDecided();
			}
			final int previousSlot = this.mySlot;
			this.mySlot = LanProtocol.NO_SLOT;
			for (final LanData.SlotInfo s : ls.slots) {
				if (s.participantId == this.participantId && s.kind == LanProtocol.SLOT_HUMAN) {
					this.mySlot = s.index;
				}
			}
			if (this.mySlot != previousSlot) {
				LanLog.info("own slot " + previousSlot + " -> " + this.mySlot);
			}
			fire(new Runnable() {
				@Override
				public void run() {
					LanClient.this.listener.onLobby(ls);
				}
			});
			checkMap(ls.map);
			return;
		}
		case LanProtocol.MAP_CHUNK: {
			final MapDownload d = this.download;
			// a chunk still on its way after the download was dropped or replaced is harmless
			if (d != null && !d.onChunk((LanMessages.MapChunk) m) && this.conn != null) {
				this.conn.close("bad map data");
			}
			return;
		}
		case LanProtocol.CHAT: {
			final LanMessages.Chat c = (LanMessages.Chat) m;
			fire(new Runnable() {
				@Override
				public void run() {
					LanClient.this.listener.onChat(c);
				}
			});
			return;
		}
		case LanProtocol.KICKED: {
			final String reason = ((LanMessages.Kicked) m).reason;
			fire(new Runnable() {
				@Override
				public void run() {
					LanClient.this.listener.onKicked(reason);
				}
			});
			return;
		}
		case LanProtocol.COUNTDOWN: {
			final int s = ((LanMessages.Countdown) m).seconds;
			fire(new Runnable() {
				@Override
				public void run() {
					LanClient.this.listener.onCountdown(s);
				}
			});
			return;
		}
		case LanProtocol.COUNTDOWN_CANCEL:
			fire(new Runnable() {
				@Override
				public void run() {
					LanClient.this.listener.onCountdownCancel();
				}
			});
			return;
		case LanProtocol.START: {
			final LanGameSetup s = ((LanMessages.Start) m).setup;
			LanLog.info("start, seed " + s.seed + ", " + s.slots.size() + " slots");
			reconnected();
			if (this.phase == LanProtocol.STATE_LOBBY) {
				this.phase = LanProtocol.STATE_LOADING;
			}
			resetHistory();
			this.lacksTheGame = false;
			onSetup(s);
			fire(new Runnable() {
				@Override
				public void run() {
					LanClient.this.listener.onStart(s);
				}
			});
			if (this.config.autoLoad) {
				this.loadedSent = true;
				loaded();
			}
			return;
		}
		case LanProtocol.LOAD_PROGRESS: {
			final LanMessages.LoadProgress lp = (LanMessages.LoadProgress) m;
			fire(new Runnable() {
				@Override
				public void run() {
					LanClient.this.listener.onLoadProgress(lp.participant, lp.percent);
				}
			});
			return;
		}
		case LanProtocol.GO:
			this.inGame = true;
			this.phase = LanProtocol.STATE_IN_GAME;
			// A host that took the game over while it loaded answers a player already let go with this, not a REJOIN.
			this.commandsWait = false;
			this.playingAgain = false;
			this.lacksTheGame = false;
			resendPending();
			fire(new Runnable() {
				@Override
				public void run() {
					LanClient.this.listener.onGo();
				}
			});
			return;
		case LanProtocol.TURN:
			onTurn(((LanMessages.Turn) m).turn);
			return;
		case LanProtocol.TURN_BLOCK:
			onTurns(((LanMessages.TurnBlock) m).turns);
			return;
		case LanProtocol.REJOIN: {
			final LanMessages.Rejoin r = (LanMessages.Rejoin) m;
			this.awaitingRejoin = false;
			// A game that has played none of the turns held (it loaded after the host let the others go) has nothing to
			// drop: they are the host's own, and the ones that come again are skipped as seen.
			final boolean keepHeld = r.turnsFrom == 0 && this.lastTurn >= 0 && !this.held && !this.polled;
			if (r.turnsFrom == 0 && this.lastTurn >= 0 && !this.held && !keepHeld) {
				// The host has none of what this client holds beyond its own turns (a game handed over to a new host).
				startOver(LanProtocol.RESYNC_TURNS, -1);
			}
			if (r.turnsFrom == 0 && !keepHeld) {
				resetHistory();
			}
			onSetup(r.setup);
			this.welcomed = true;
			this.inGame = true;
			this.phase = LanProtocol.STATE_IN_GAME;
			this.catchUpTotal = r.totalTurns;
			this.catchUpSteps = 0;
			this.catchUpTarget = r.totalSteps;
			if (r.turnsFrom == 0 && !keepHeld) {
				this.playingAgain = true;
			}
			this.catchingUp = true;
			this.runningJoin = r.turnsFrom == 0 && !keepHeld;
			this.lacksTheGame = (this.lacksTheGame || this.runningJoin) && this.lastTurn < r.totalTurns - 1;
			// The host remembers the commands of the seat; a client that started over numbers its own after them.
			closeCommandGap(r.lastSeq);
			this.commandsWait = false;
			// The last ones may have been lost with the old link, or be for a host that never compared them.
			for (final LanMessages.Checksum sum : lastSums()) {
				this.conn.send(sum);
			}
			reconnected();
			checkMap(r.setup.map);
			fire(new Runnable() {
				@Override
				public void run() {
					LanClient.this.listener.onRejoin(r.setup, r.turnsFrom, r.totalTurns);
				}
			});
			checkCaughtUp();
			return;
		}
		case LanProtocol.RESYNC: {
			final LanMessages.Resync rs = (LanMessages.Resync) m;
			if (rs.kind == LanProtocol.RESYNC_GIVE_UP) {
				this.userClosed = true;
				this.held = true;
				fire(new Runnable() {
					@Override
					public void run() {
						LanClient.this.listener.onResync(rs.kind, rs.tick);
					}
				});
				if (this.conn != null) {
					this.conn.close("cannot stay in sync");
				}
			}
			else if (rs.kind != LanProtocol.RESYNC_ACK) {
				startOver(rs.kind, rs.tick);
				this.awaitingRejoin = true;
			}
			return;
		}
		case LanProtocol.LAG: {
			final List<LanData.LagEntry> entries = ((LanMessages.Lag) m).entries;
			fire(new Runnable() {
				@Override
				public void run() {
					LanClient.this.listener.onLag(entries);
				}
			});
			return;
		}
		case LanProtocol.LAG_END:
			fire(new Runnable() {
				@Override
				public void run() {
					LanClient.this.listener.onLagEnd();
				}
			});
			return;
		case LanProtocol.DESYNC: {
			final LanMessages.Desync d = (LanMessages.Desync) m;
			if (this.desyncs.containsKey(d.tick)) {
				// a player who comes back is told again
				return;
			}
			this.desyncs.put(d.tick, d);
			fire(new Runnable() {
				@Override
				public void run() {
					LanClient.this.listener.onDesync(d);
				}
			});
			return;
		}
		case LanProtocol.PLAYER_STATE: {
			final LanMessages.PlayerState ps = (LanMessages.PlayerState) m;
			fire(new Runnable() {
				@Override
				public void run() {
					LanClient.this.listener.onPlayerState(ps.participant, ps.controlScheme);
				}
			});
			return;
		}
		case LanProtocol.HOST_CHANGED: {
			final LanMessages.HostChanged hc = (LanMessages.HostChanged) m;
			this.hostId = hc.newHost;
			fire(new Runnable() {
				@Override
				public void run() {
					LanClient.this.listener.onHostChanged(hc.newHost, hc.firstTurn);
				}
			});
			return;
		}
		case LanProtocol.REDIRECT:
			onRedirect((LanMessages.Redirect) m);
			return;
		case LanProtocol.CMD_LEFT_OUT:
			onLeftOut(((LanMessages.CmdLeftOut) m).seq);
			return;
		case LanProtocol.TURN_FILL_REQUEST:
			onFillRequest((LanMessages.TurnFillRequest) m);
			return;
		case LanProtocol.GAME_END: {
			this.ended = true;
			final int reason = ((LanMessages.GameEnd) m).reason;
			fire(new Runnable() {
				@Override
				public void run() {
					LanClient.this.listener.onGameEnd(reason);
				}
			});
			return;
		}
		default:
			LanLog.warn("unexpected message from host: " + m.type());
			if (this.conn != null) {
				this.conn.close("unexpected message " + m.type());
			}
		}
	}

	/**
	 * The game being played has to be dropped: what the client holds of it is not the game's. The turns come again
	 * from the first; until {@link #resumeTurns} (the new game exists) none goes to the old one.
	 */
	private void startOver(final int kind, final int tick) {
		this.turns.clear();
		this.queuedSteps.set(0);
		this.lastTurn = -1;
		this.ackedSentTo = -1;
		this.doneTurn = -1;
		dropCommands();
		this.lacksTheGame = true;
		this.held = true;
		this.polled = false;
		this.resyncKind = kind;
		this.resyncTick = tick;
		resetHistory();
		if (this.conn != null) {
			// Everything the old game sent before this is ahead of the answer on the link.
			this.conn.send(new LanMessages.Resync(LanProtocol.RESYNC_ACK, tick));
		}
		fire(new Runnable() {
			@Override
			public void run() {
				LanClient.this.listener.onResync(kind, tick);
			}
		});
	}

	/** The {@code RESYNC_} kind that made the game being played start over, or -1 when it did not. */
	public int resyncKind() {
		return this.resyncKind;
	}

	/** The step the sums differed at, or -1. */
	public int resyncTick() {
		return this.resyncTick;
	}

	/** The game after a resync exists and takes the turns now. */
	public void resumeTurns() {
		// In the order of the sums the game sent before: those are held back while the turns are.
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				LanClient.this.held = false;
				LanClient.this.resyncKind = -1;
				LanClient.this.resyncTick = -1;
			}
		});
	}

	private List<LanMessages.Checksum> lastSums() {
		final java.util.LinkedList<LanMessages.Checksum> last = new java.util.LinkedList<LanMessages.Checksum>();
		for (final LanMessages.Checksum sum : this.reportedSums.descendingMap().values()) {
			if (last.size() == LanHost.SUMS_GIVEN_AGAIN) {
				break;
			}
			last.addFirst(sum);
		}
		return last;
	}

	private void resetHistory() {
		this.history = newHistory();
		this.reportedSums.clear();
		this.presence.clear();
		this.carriedSeq = 0;
	}

	private TurnArchive newHistory() {
		return new TurnArchive(new java.util.function.Supplier<TurnArchive>() {
			@Override
			public TurnArchive get() {
				final LanHost here = LanClient.this.promotedHost != null ? LanClient.this.promotedHost
						: LanClient.this.config.ownHost;
				return here == null ? null : here.archive();
			}
		});
	}

	/** Every turn of the game received so far. */
	public TurnArchive history() {
		return this.history;
	}

	private void onSetup(final LanGameSetup s) {
		this.setup = s;
		for (final LanData.ParticipantInfo p : s.participants) {
			if (!this.presence.containsKey(p.id)) {
				this.presence.put(p.id, LanProtocol.PRESENCE_PLAYING);
			}
		}
		final LanData.ParticipantInfo me = s.participant(this.participantId);
		if (me != null) {
			this.mySlot = s.commandSlot(this.participantId);
		}
	}

	private void onTurn(final TurnData t) {
		if (receive(t)) {
			this.turns.add(t);
			received(t);
			checkCaughtUp();
		}
	}

	private void onTurns(final List<TurnData> block) {
		final int from = this.lastTurn + 1;
		final List<TurnData> fresh = new ArrayList<TurnData>(block.size());
		for (final TurnData t : block) {
			if (receive(t)) {
				fresh.add(t);
			}
		}
		if (fresh.isEmpty()) {
			return;
		}
		this.turns.add(new KeptTurns(this.history, from, from + fresh.size()));
		for (final TurnData t : fresh) {
			received(t);
		}
		checkCaughtUp();
	}

	/** Takes in the turn if it is the next one; the caller gives it to the game. */
	private boolean receive(final TurnData t) {
		if (t.n <= this.lastTurn || this.awaitingRejoin) {
			return false;
		}
		if (t.n != this.lastTurn + 1) {
			if (this.conn != null) {
				this.conn.close("turn gap: expected " + (this.lastTurn + 1) + " got " + t.n);
			}
			return false;
		}
		try {
			this.history.append(t);
		}
		catch (final LanProtocolException e) {
			LanLog.warn("cannot keep a turn for a host change", e);
		}
		boolean back = false;
		for (final LanData.PresenceEntry e : t.presence) {
			this.presence.put(e.participant, e.state);
			back |= e.participant == this.participantId && e.state == LanProtocol.PRESENCE_PLAYING
					&& t.n >= this.catchUpTotal;
		}
		this.lastTurn = t.n;
		if (t.n >= this.catchUpTotal - 1) {
			this.lacksTheGame = false;
		}
		if (this.catchingUp && t.n < this.catchUpTotal) {
			this.catchUpSteps += t.steps;
		}
		for (final CmdEntry c : t.cmds) {
			if (c.slot == this.mySlot) {
				settleUpTo(c.seq);
				this.carriedSeq = Math.max(this.carriedSeq, c.seq);
				if (java.util.Arrays.equals(this.dropped.get(c.seq), c.bytes)) {
					this.dropped.remove(c.seq);
				}
			}
		}
		if (back) {
			this.dropped.values().forEach(this.unsentListener);
			this.dropped.clear();
		}
		sendHeldBack();
		this.queuedSteps.addAndGet(t.steps);
		return true;
	}

	private void onLeftOut(final int seq) {
		final byte[] command = seq <= this.sentSeq ? this.pending.remove(seq) : null;
		if (command != null) {
			this.inFlight--;
			this.unsentListener.accept(command);
			sendHeldBack();
		}
	}

	public void setUnsentListener(final java.util.function.Consumer<byte[]> listener) {
		this.unsentListener = listener;
	}

	private void sendHeldBack() {
		if (this.heldBack && this.conn != null && this.welcomed && this.inGame && !this.catchingUp && !this.commandsWait) {
			sendPending(this.sentSeq);
		}
	}

	/** The host takes the commands in their order: those before one a turn carries that no turn carried were left out. */
	private void settleUpTo(final int seq) {
		final Iterator<Integer> waiting = this.pending.keySet().iterator();
		while (waiting.hasNext()) {
			final int number = waiting.next();
			if (number > seq) {
				return;
			}
			waiting.remove();
			if (number <= this.sentSeq && this.inFlight > 0) {
				this.inFlight--;
			}
		}
	}

	private void received(final TurnData t) {
		if (this.config.autoAck) {
			sendAck(t.n);
		}
		if (this.config.turnEvents) {
			fire(new Runnable() {
				@Override
				public void run() {
					LanClient.this.listener.onTurn(t);
				}
			});
		}
	}

	private void sendAck(final int n) {
		if (n > this.doneTurn) {
			this.doneTurn = n;
		}
		if (this.conn != null && n > this.ackedSentTo) {
			this.ackedSentTo = n;
			this.conn.send(new LanMessages.TurnDone(n));
		}
	}

	private void checkCaughtUp() {
		if (this.config.autoCaughtUp && this.lastTurn >= this.catchUpTotal - 1) {
			finishCatchUp();
		}
	}

	private void finishCatchUp() {
		// On a new link the host first says from where the game is to be played through.
		if (this.catchingUp && this.conn != null && !this.commandsWait) {
			this.catchingUp = false;
			this.playingAgain = false;
			this.conn.send(new LanMessages.CaughtUp(Math.max(0, this.lastTurn), 0));
			resendPending();
			fire(new Runnable() {
				@Override
				public void run() {
					LanClient.this.listener.onCaughtUp();
				}
			});
		}
	}

	/**
	 * The engine has played every archived turn (checking the sums as it went) and is within a few turns of the live
	 * game: the host counts the player in again. Only for clients without {@link Config#autoCaughtUp}.
	 */
	public void caughtUp() {
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				// The game that is dropped has played as far as the turns that come again for the new one.
				if (!LanClient.this.held) {
					finishCatchUp();
				}
			}
		});
	}

	/** Whether the client was given the game so far and its owner has not yet played it through. */
	public boolean isCatchingUp() {
		return this.catchingUp;
	}

	/**
	 * Whether the game does again what it did before, from its first turn: a cut after that does not change it. A game
	 * that only went on without this client for a moment makes up for turns it never played.
	 */
	public boolean isPlayingAgain() {
		return this.playingAgain;
	}

	/** The number of archived turns being played through (the turns after them are live ones). */
	public int catchUpTotal() {
		return this.catchUpTotal;
	}

	/**
	 * The steps of the archived turns the host said there were, which is how far the game has to be played through;
	 * the steps received so far when it said none.
	 */
	public long catchUpSteps() {
		return Math.max(this.catchUpTarget, this.catchUpSteps);
	}

	/** Whether the host has started the game (GO, or a rejoin's answer) and this client has not left it. */
	public boolean isInGame() {
		return this.inGame && !this.leaving;
	}

	/** Whether this client entered a game that had started without it (it plays the whole game from the first turn). */
	public boolean isRunningJoin() {
		return this.runningJoin;
	}

	/** Sends every command no turn has carried yet, oldest first; the host drops the ones it already holds. */
	private void resendPending() {
		this.inFlight = 0;
		sendPending(0);
	}

	/** Sends the commands after {@code seq} the host has room for; the rest follows as turns carry these. */
	private void sendPending(final int seq) {
		this.heldBack = false;
		for (final Map.Entry<Integer, byte[]> e : this.pending.entrySet()) {
			if (e.getKey() > seq) {
				sendCmd(e.getKey(), e.getValue());
				if (this.heldBack) {
					return;
				}
			}
		}
	}

	/** The commands of a game that is dropped go with it. */
	private void dropCommands() {
		this.dropped.putAll(this.pending);
		this.pending.clear();
		synchronized (this.cmdLock) {
			int number = this.nextSeq - this.given.size();
			for (final byte[] command : this.given) {
				this.dropped.put(++number, command);
			}
			this.given.clear();
		}
	}

	/**
	 * The host has the commands up to {@code hostSeq} and gets those sent over this link. It closes the link at a
	 * number that does not follow, so the numbers after them move where some never reach it: they went with a dropped
	 * game, an earlier host left them out, or it had them and was gone before a turn carried them.
	 */
	private void closeCommandGap(final int hostSeq) {
		synchronized (this.cmdLock) {
			final int last = Math.max(Math.max(hostSeq, this.carriedSeq), this.sentSeq);
			final List<byte[]> waiting = new ArrayList<byte[]>();
			for (final Map.Entry<Integer, byte[]> e : this.pending.entrySet()) {
				if (e.getKey() > last) {
					waiting.add(e.getValue());
				}
			}
			final int follows = last + waiting.size() + this.given.size();
			if (this.nextSeq == follows) {
				return;
			}
			this.pending.keySet().removeIf(number -> number > last);
			int number = last;
			for (final byte[] command : waiting) {
				this.pending.put(++number, command);
			}
			this.nextSeq = follows;
			this.timedSeq = 0;
		}
	}

	private void sendCmd(final int seq, final byte[] command) {
		if (this.heldBack || this.inFlight >= LanProtocol.MAX_QUEUED_COMMANDS) {
			this.heldBack = true;
			return;
		}
		this.inFlight++;
		this.sentSeq = Math.max(this.sentSeq, seq);
		this.conn.send(new LanMessages.Cmd(seq, command));
	}

	// --------------------------------------------------------------------- map

	private static boolean sameMap(final LanData.MapInfo a, final LanData.MapInfo b) {
		return a.name.equals(b.name) && a.size == b.size && a.crc32 == b.crc32
				&& java.util.Arrays.equals(a.sha256, b.sha256);
	}

	private void checkMap(final LanData.MapInfo info) {
		if (this.wishMap != null && !sameMap(this.wishMap, info)) {
			// The seats of another map: what was asked for on the last one is no wish for this one.
			this.wish = null;
			this.lastAsked = null;
		}
		this.wishMap = info;
		if (this.mapInfo != null && sameMap(this.mapInfo, info) && this.mapState != MAP_FAILED) {
			return;
		}
		cancelDownload(false);
		this.mapInfo = info;
		this.mapFile = null;
		final int generation = ++this.mapGeneration;
		final LanMapIndex index = this.config.mapIndex;
		if (index == null || info.size == 0 && info.name.isEmpty()) {
			mapReady(null);
			return;
		}
		setMapState(MAP_CHECKING, 0);
		final Thread t = new Thread(new Runnable() {
			@Override
			public void run() {
				File found = null;
				try {
					found = index.find(info);
				}
				catch (final IOException | RuntimeException e) {
					LanLog.warn("map search failed", e);
				}
				final File result = found;
				LanClient.this.loop.execute(new Runnable() {
					@Override
					public void run() {
						if (generation != LanClient.this.mapGeneration) {
							return;
						}
						if (result != null) {
							mapReady(result);
						}
						else {
							startDownload(info);
						}
					}
				});
			}
		}, "lan-map-search");
		t.setDaemon(true);
		t.start();
	}

	private void startDownload(final LanData.MapInfo info) {
		final int generation = this.mapGeneration;
		final MapDownload d = new MapDownload(this.loop, info, this.config.mapIndex.downloadDir(),
				this.config.mapStallMs, new MapDownload.Callback() {
					@Override
					public void onProgress(final long done, final int total) {
						if (generation != LanClient.this.mapGeneration) {
							return;
						}
						final long now = LanLoop.nowMs();
						if (now - LanClient.this.lastMapEvent >= 100) {
							LanClient.this.lastMapEvent = now;
							fire(new Runnable() {
								@Override
								public void run() {
									LanClient.this.listener.onMapProgress(done, total);
								}
							});
						}
						if (now - LanClient.this.lastMapStatus >= 250) {
							LanClient.this.lastMapStatus = now;
							sendMapStatus(LanProtocol.MAP_STATUS_DOWNLOADING, (int) (done * 100 / total));
						}
					}

					@Override
					public void onVerifying() {
						if (generation == LanClient.this.mapGeneration) {
							fire(new Runnable() {
								@Override
								public void run() {
									LanClient.this.listener.onMapProgress(info.size, info.size);
								}
							});
							setMapState(MAP_VERIFYING, 100);
						}
					}

					@Override
					public void onFinished(final File file, final byte[] sha256, final int crc32) {
						if (generation == LanClient.this.mapGeneration) {
							LanClient.this.config.mapIndex.remember(file, sha256, crc32);
							mapReady(file);
						}
					}

					@Override
					public void onFailed(final int reason, final String detail) {
						if (generation == LanClient.this.mapGeneration) {
							mapFailed(reason, detail);
						}
					}
				});
		this.download = d;
		final int offset = d.begin();
		if (offset >= 0 && this.download == d && this.mapState != MAP_FAILED) {
			final long resumed = d.received();
			fire(new Runnable() {
				@Override
				public void run() {
					LanClient.this.listener.onMapProgress(resumed, info.size);
				}
			});
			setMapState(MAP_DOWNLOADING, (int) (resumed * 100 / info.size));
			if (this.conn != null) {
				this.conn.send(new LanMessages.MapRequest(offset));
			}
		}
	}

	private void cancelDownload(final boolean deletePart) {
		if (this.download != null) {
			this.download.abort(deletePart);
			this.download = null;
		}
	}

	private void mapReady(final File file) {
		this.download = null;
		this.mapFile = file;
		LanLog.info("map ready: " + (file == null ? "-" : file.getName()));
		this.mapState = MAP_READY;
		sendMapStatus(LanProtocol.MAP_STATUS_HAVE, 100);
		fireMapState(0);
	}

	private void mapFailed(final int reason, final String detail) {
		LanLog.warn(MAP_FAILED_TEXT + ": " + detail);
		this.download = null;
		this.mapState = MAP_FAILED;
		sendMapStatus(LanProtocol.MAP_STATUS_FAILED, 0);
		fireMapState(reason);
		if (this.conn != null) {
			this.conn.closeAfterFlush(MAP_FAILED_TEXT);
		}
	}

	private void setMapState(final int state, final int percent) {
		if (state != this.mapState && this.mapInfo != null) {
			if (state == MAP_DOWNLOADING) {
				LanLog.info("map download started: " + this.mapInfo.name + " (" + this.mapInfo.size + " bytes), "
						+ percent + "% already there");
			}
			else if (state == MAP_VERIFYING) {
				LanLog.info("map download complete, verifying");
			}
		}
		this.mapState = state;
		if (state == MAP_DOWNLOADING || state == MAP_VERIFYING) {
			sendMapStatus(LanProtocol.MAP_STATUS_DOWNLOADING, percent);
		}
		fireMapState(0);
	}

	private void sendMapStatus(final int status, final int percent) {
		if (this.conn != null) {
			this.conn.send(new LanMessages.MapStatus(status, Math.max(0, Math.min(100, percent))));
		}
	}

	private void fireMapState(final int failure) {
		final int state = this.mapState;
		final LanData.MapInfo info = this.mapInfo;
		final File file = this.mapFile;
		fire(new Runnable() {
			@Override
			public void run() {
				LanClient.this.listener.onMapState(state, info, file, failure);
			}
		});
	}

	// ---------------------------------------------------------------- host change

	/**
	 * The link to the host is lost and the host does not answer. The participants come to the first of them that is
	 * playing (the order the start gave, the lobby's seats in a lobby); that one makes itself the host
	 * ({@link LanHost#LanHost(LanLoop, LanHost.Config, LanHost.Takeover)}) once it has found out for itself that the
	 * host is gone. In a running game a participant nobody comes to may be the one that is cut off, while the others
	 * play on with the host: see {@link #mayTakeOver}.
	 */
	private void startMigration(final String reason) {
		this.reconnectUntil = 0;
		this.lostReason = reason;
		if (!this.migrating) {
			this.migrating = true;
			this.candidateIndex = 0;
			this.hostAskedAt = -1;
			if (this.migrateDeadline == 0) {
				this.migrateDeadline = LanLoop.nowMs() + this.loop.timings().migrateGiveUpMs;
			}
			listenForTheGame();
			fire(new Runnable() {
				@Override
				public void run() {
					LanClient.this.listener.onMigrating();
				}
			});
		}
		nextCandidate();
	}

	/** Until the game is found, or given up. */
	private void listenForTheGame() {
		this.announcedAt = null;
		this.askedWhereAnnounced = false;
		if (this.config.discovery == null) {
			return;
		}
		final LanDiscovery heard = this.config.discovery.apply(this.loop);
		heard.setListener(new LanDiscovery.Listener() {
			@Override
			public void onGameFound(final LanDiscovery.Found game) {
				if (game.info.gameId == LanClient.this.gameId) {
					announcedElsewhere(new InetSocketAddress(game.address, game.info.tcpPort));
				}
			}

			@Override
			public void onGameLost(final long gameId) {
			}
		});
		try {
			heard.open();
		}
		catch (final IOException e) {
			LanLog.warn("cannot listen for the game", e);
			return;
		}
		heard.search();
		this.listening = heard;
	}

	private void stopListening() {
		this.announcedAt = null;
		if (this.listening != null) {
			this.listening.close();
			this.listening = null;
		}
	}

	/** This game is announced at that address: while its host is looked for, it is asked there too, once a round. */
	public void announcedElsewhere(final InetSocketAddress address) {
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				if (LanClient.this.migrating && !address.equals(LanClient.this.hostAddress)) {
					LanClient.this.announcedAt = address;
					if (LanClient.this.conn == null && !LanClient.this.attempting) {
						nextCandidate();
					}
				}
			}
		});
	}

	/** Whether the player left a running game while its next host is looked for: that one is still to hear it. */
	private boolean leavesDuringTheSearch() {
		return this.leaving && this.migrating && this.promotedHost == null && this.phase != LanProtocol.STATE_LOBBY
				&& this.setup != null && !this.userClosed && !this.ended;
	}

	/** Who leaves does not take the game over: the others find nobody here and go on to the one after it. */
	private void stopStandingBy() {
		if (this.standby != null) {
			this.standby.turnAway();
			this.standby.close();
			this.standby = null;
		}
	}

	private void nextCandidate() {
		if (!this.migrating) {
			return;
		}
		this.attempting = false;
		this.askingLater = false;
		if (this.candidateTimer != null) {
			this.candidateTimer.cancel();
			this.candidateTimer = null;
		}
		if (leavesDuringTheSearch()) {
			stopStandingBy();
		}
		else if (this.leaving || this.userClosed || this.ended) {
			// the player is gone from the game, or the game is over: nothing to look for
			this.migrating = false;
			stopListening();
			this.migrateDeadline = 0;
			if (this.leaving) {
				disconnected(LEFT_REASON);
			}
			return;
		}
		if (LanLoop.nowMs() >= this.migrateDeadline) {
			failMigration();
			return;
		}
		if (this.announcedAt != null && !this.askedWhereAnnounced) {
			this.askedWhereAnnounced = true;
			final InetSocketAddress there = this.announcedAt;
			this.announcedAt = null;
			ask(there, this.loop.timings().hostProbeMs, this.loop.timings().hostProbeMs);
			return;
		}
		final List<Integer> order = candidates();
		if (order.isEmpty()) {
			failMigration();
			return;
		}
		if (this.candidateIndex >= order.size()) {
			// nobody took the game over this round; it is looked for again until the time is up
			this.candidateIndex = 0;
			this.askedWhereAnnounced = false;
			askRouter();
			this.loop.schedule(this.loop.timings().reconnectRetryMs, new Runnable() {
				@Override
				public void run() {
					if (LanClient.this.migrating && LanClient.this.conn == null && !LanClient.this.attempting) {
						nextCandidate();
					}
				}
			});
			return;
		}
		final int who = order.get(this.candidateIndex);
		if (who == this.participantId && !mayTakeOver()) {
			if (this.hostAskedAt == -1 || this.hostAskedAt < this.standby.waitingSince()) {
				this.hostAskedAt = LanLoop.nowMs();
				ask(this.hostAddress, this.loop.timings().hostProbeMs, this.loop.timings().hostProbeMs);
				return;
			}
			// the next round asks the host again
			this.hostAskedAt = -1;
			this.candidateIndex++;
			nextCandidate();
			return;
		}
		this.candidateIndex++;
		if (who == this.participantId) {
			promote();
			return;
		}
		final InetSocketAddress address = candidateAddress(who);
		if (address == null) {
			nextCandidate();
		}
		else if (order.indexOf(this.participantId) >= 0 && order.indexOf(this.participantId) < this.candidateIndex) {
			this.askingLater = true;
			ask(address, this.loop.timings().hostProbeMs, this.loop.timings().hostProbeMs);
		}
		else {
			ask(address, this.loop.timings().connectTimeoutMs,
					this.loop.timings().hostGoneMs + this.loop.timings().migrateWaitMs);
		}
	}

	/**
	 * Whether this client, whose turn it is, makes itself the host. In a running game a client that reaches nobody
	 * cannot tell a host that is gone from its own link being down, and two hosts make two games of one: so it takes
	 * over when nothing listens where the host was, when somebody else has lost the host too and it has been tried
	 * once more since, or when it has been alone for as long as the others wait before they may go on without someone.
	 * Where there is nobody else to ask, the router's answer stands for theirs: its own link works, so the host is
	 * gone or its link is down, which nothing here can tell apart. When it was the link, the two hosts find each other
	 * afterwards ({@code LanHost.lookForOtherHost}).
	 */
	private boolean mayTakeOver() {
		if (onlyPartOfTheGame()) {
			return false;
		}
		if (this.promotedHost != null || this.hostRefused || this.hostAddress == null || this.setup == null
				|| this.phase == LanProtocol.STATE_LOBBY) {
			return true;
		}
		final long waiting = this.standby.waitingSince();
		if (waiting != -1 && this.hostAskedAt >= waiting) {
			return true;
		}
		if (this.routerAnsweredAt != -1 && Math.max(this.hostTriedAt, this.hostAskedAt) >= this.routerAnsweredAt
				&& candidates().size() == 1) {
			return true;
		}
		final LanTimings t = this.loop.timings();
		return LanLoop.nowMs() >= this.migrateDeadline - t.migrateGiveUpMs
				+ Math.min(t.continueAfterMs, t.migrateGiveUpMs / 2);
	}

	/**
	 * Whether the host was lost before it had sent this client the game from the first turn: as the host it would let
	 * everybody begin again somewhere in the past.
	 */
	private boolean onlyPartOfTheGame() {
		return this.lacksTheGame && this.phase != LanProtocol.STATE_LOBBY;
	}

	/** Asks the router for a sign of life, in place of the last one: that was from before the link may have broken. */
	private void askRouter() {
		if (this.config.routers == null || this.phase == LanProtocol.STATE_LOBBY || !migrationEnabled()) {
			return;
		}
		final int question = ++this.routerQuestion;
		for (final InetSocketAddress router : this.config.routers.get()) {
			if (this.hostAddress != null && router.getAddress().equals(this.hostAddress.getAddress())) {
				// The host's phone is the hotspot: its silence and the network's are one.
				continue;
			}
			this.loop.connect(router, this.loop.timings().hostProbeMs, new LanLoop.ConnectCallback() {
				@Override
				public void onConnected(final LanConnection c) {
					c.close("only a question");
					answered();
				}

				@Override
				public void onFailed(final IOException error) {
					if (LanLoop.refused(error)) {
						answered();
					}
				}

				private void answered() {
					if (question == LanClient.this.routerQuestion && LanClient.this.conn == null) {
						LanClient.this.routerAnsweredAt = LanLoop.nowMs();
					}
				}
			});
		}
	}

	/** The participants that may take the game over, in the order they do; this client's own id is among them. */
	private List<Integer> candidates() {
		final List<int[]> keyed = new ArrayList<int[]>();
		if (this.phase == LanProtocol.STATE_LOBBY || this.setup == null) {
			if (this.lastLobby != null) {
				for (final LanData.SlotInfo s : this.lastLobby.slots) {
					if (s.kind == LanProtocol.SLOT_HUMAN && s.participantId != this.hostId) {
						keyed.add(new int[] { s.index, s.participantId });
					}
				}
				for (final LanData.ObserverInfo o : this.lastLobby.observers) {
					if (o.participantId != this.hostId) {
						keyed.add(new int[] { LanProtocol.hostKey(o.role, LanProtocol.NO_SLOT, o.participantId),
								o.participantId });
					}
				}
			}
		}
		else {
			for (final LanData.ParticipantInfo p : this.setup.participants) {
				final Integer state = this.presence.get(p.id);
				if (p.id == this.hostId || (state != null && state != LanProtocol.PRESENCE_PLAYING)) {
					continue;
				}
				keyed.add(new int[] { LanProtocol.hostKey(p.role, p.slot, p.id), p.id });
			}
			final Integer mine = this.presence.get(this.participantId);
			if (keyed.isEmpty() && this.participantId != this.hostId && this.setup.participant(this.participantId) != null
					&& (mine == null || mine != LanProtocol.PRESENCE_LEFT)) {
				// It has only just come back, and the host was gone before a turn said so: nobody else has the game.
				keyed.add(new int[] { 0, this.participantId });
			}
		}
		java.util.Collections.sort(keyed, new java.util.Comparator<int[]>() {
			@Override
			public int compare(final int[] a, final int[] b) {
				return a[0] != b[0] ? (a[0] < b[0] ? -1 : 1) : (a[1] < b[1] ? -1 : (a[1] == b[1] ? 0 : 1));
			}
		});
		final List<Integer> ids = new ArrayList<Integer>();
		for (final int[] k : keyed) {
			if (k[1] != this.participantId || this.standby != null) {
				ids.add(k[1]);
			}
		}
		return ids;
	}

	private void delaysChanged(final LanMessages.LobbyState lobby) {
		final Map<Integer, Integer> delays = new HashMap<Integer, Integer>();
		for (final LanData.SlotInfo s : lobby.slots) {
			if (s.kind == LanProtocol.SLOT_HUMAN) {
				delays.put(s.participantId, s.pingMs);
			}
		}
		for (final LanData.ObserverInfo o : lobby.observers) {
			delays.put(o.participantId, o.pingMs);
		}
		fire(new Runnable() {
			@Override
			public void run() {
				LanClient.this.listener.onDelays(delays);
			}
		});
	}

	private void keepAddresses(final LanMessages.LobbyState lobby) {
		for (final LanData.MemberInfo m : lobby.members) {
			// the owner is on the host's own machine, whose address there is no use to anybody else
			if (m.participantId != lobby.ownerId) {
				this.movedTo.put(m.participantId, m);
			}
		}
	}

	private InetSocketAddress candidateAddress(final int who) {
		String address = null;
		int port = 0;
		if (this.phase == LanProtocol.STATE_LOBBY || this.setup == null) {
			if (this.lastLobby != null) {
				for (final LanData.MemberInfo m : this.lastLobby.members) {
					if (m.participantId == who) {
						address = m.address;
						port = m.listenPort;
					}
				}
			}
		}
		else {
			final LanData.MemberInfo now = this.movedTo.get(who);
			final LanData.ParticipantInfo p = this.setup.participant(who);
			if (now != null) {
				address = now.address;
				port = now.listenPort;
			}
			else if (p != null) {
				address = p.address;
				port = p.listenPort;
			}
		}
		if (address == null || address.isEmpty() || port == 0) {
			return null;
		}
		try {
			return new InetSocketAddress(java.net.InetAddress.getByName(address), port);
		}
		catch (final java.net.UnknownHostException e) {
			return null;
		}
	}

	/** Asks for the game there; without a welcome in time the search goes on. */
	private void ask(final InetSocketAddress address, final int connectMs, final int answerMs) {
		this.attempting = true;
		this.loop.connect(address, connectMs, new LanLoop.ConnectCallback() {
			@Override
			public void onConnected(final LanConnection c) {
				if (!LanClient.this.migrating || LanClient.this.conn != null) {
					c.close("not needed");
					return;
				}
				LanClient.this.lastAddress = address;
				publishKey();
				attach(c, true, true);
				LanClient.this.candidateTimer = LanClient.this.loop.schedule(answerMs, new Runnable() {
					@Override
					public void run() {
						if (LanClient.this.conn == c && !LanClient.this.welcomed) {
							c.close("the candidate does not answer");
						}
					}
				});
			}

			@Override
			public void onFailed(final IOException error) {
				if (LanClient.this.migrating && LanClient.this.conn == null) {
					if (address.equals(LanClient.this.hostAddress)) {
						LanClient.this.hostRefused = LanLoop.refused(error);
					}
					nextCandidate();
				}
			}
		});
	}

	/** A host (this one's own, or another's) has taken this client; the search is over. */
	private void endMigration() {
		this.migrating = false;
		stopListening();
		this.attempting = false;
		this.migrateDeadline = 0;
		if (this.candidateTimer != null) {
			this.candidateTimer.cancel();
			this.candidateTimer = null;
		}
		if (this.standby != null && this.promotedHost == null) {
			this.standby.hostFound();
		}
	}

	private void failMigration() {
		this.migrating = false;
		stopListening();
		this.attempting = false;
		this.migrateDeadline = 0;
		this.reconnectUntil = 0;
		this.catchingUp = false;
		disconnected(this.leaving ? LEFT_REASON : this.lostReason);
	}

	/** The link is gone and is not looked for any more. */
	private void disconnected(final String reason) {
		this.disconnectReason = reason;
		fire(new Runnable() {
			@Override
			public void run() {
				LanClient.this.listener.onDisconnected(reason);
			}
		});
		if (this.afterLeaving != null) {
			this.afterLeaving.run();
			this.afterLeaving = null;
		}
	}

	/** This client is the next one: it makes the host, and then comes to it like the others. */
	private void promote() {
		if (this.promotedHost != null) {
			connectToOwnHost();
			return;
		}
		if (this.config.canHost != null && !this.config.canHost.getAsBoolean()) {
			// With no network this machine would only host itself: it keeps looking until the time is up.
			this.candidateIndex--;
			this.loop.schedule(this.loop.timings().reconnectRetryMs, new Runnable() {
				@Override
				public void run() {
					if (LanClient.this.migrating && LanClient.this.conn == null) {
						nextCandidate();
					}
				}
			});
			return;
		}
		final LanHost.Config hosting = this.config.hostTemplate.copy();
		final LanHost.Takeover takeover = buildTakeover();
		if (this.config.hostTemplate == this.config.templateOnceGuest && takeover.lobby != null
				&& !sameMap(hosting.map, takeover.lobby.map)) {
			// What it knows of the seats is of the map it last hosted itself, and the other host has changed the map.
			hosting.seats = null;
		}
		final LanHost host = new LanHost(this.loop, hosting, takeover);
		host.attachServer(this.standby.server());
		host.setOnGaveWay(new Runnable() {
			@Override
			public void run() {
				LanClient.this.promotedHost = null;
				LanClient.this.standby.demoted();
				if (host.wentTo() != null) {
					ownHostWent(new InetSocketAddress("127.0.0.1", LanClient.this.standby.port()), host.wentTo());
				}
			}
		});
		this.standby.promoted(host);
		this.promotedHost = host;
		fire(new Runnable() {
			@Override
			public void run() {
				LanClient.this.listener.onPromoted(host);
			}
		});
		connectToOwnHost();
	}

	private void connectToOwnHost() {
		final InetSocketAddress own = new InetSocketAddress("127.0.0.1", this.standby.port());
		this.attempting = true;
		this.loop.connect(own, this.loop.timings().connectTimeoutMs, new LanLoop.ConnectCallback() {
			@Override
			public void onConnected(final LanConnection c) {
				if (LanClient.this.conn != null) {
					c.close("not needed");
					return;
				}
				LanClient.this.lastAddress = own;
				publishKey();
				attach(c, true, true);
			}

			@Override
			public void onFailed(final IOException error) {
				if (LanClient.this.migrating && LanClient.this.conn == null) {
					nextCandidate();
				}
			}
		});
	}

	private LanHost.Takeover buildTakeover() {
		final LanHost.Takeover t = new LanHost.Takeover();
		t.gameId = this.gameId;
		t.selfId = this.participantId;
		t.selfToken = this.token;
		t.previousHost = this.hostId;
		t.previousAddress = this.hostAddress;
		t.mapFile = this.mapFile;
		t.presence = new java.util.HashMap<Integer, Integer>(this.presence);
		if (this.phase == LanProtocol.STATE_LOBBY || this.setup == null) {
			t.gameState = LanProtocol.STATE_LOBBY;
			t.lobby = this.lastLobby;
		}
		else {
			t.gameState = this.inGame || this.phase == LanProtocol.STATE_IN_GAME ? LanProtocol.STATE_IN_GAME
					: LanProtocol.STATE_LOADING;
			t.setup = this.setup;
			t.movedTo = new java.util.HashMap<Integer, LanData.MemberInfo>(this.movedTo);
			t.archive = this.history.snapshot();
			t.checksums = new java.util.TreeMap<Integer, LanMessages.Checksum>(this.reportedSums);
			t.desyncs = new ArrayList<LanMessages.Desync>(this.desyncs.values());
		}
		return t;
	}

	/**
	 * A participant that still sees the host says so: the connection is not the host's to lose, so it goes back. Or the
	 * host itself says that the game goes on at another one, which hosted a part of it.
	 */
	private void onRedirect(final LanMessages.Redirect r) {
		if (!this.migrating && (!this.welcomed || (this.setup == null && this.phase != LanProtocol.STATE_LOBBY))) {
			return;
		}
		final InetSocketAddress address;
		try {
			address = new InetSocketAddress(java.net.InetAddress.getByName(r.host), r.port);
		}
		catch (final java.net.UnknownHostException e) {
			return;
		}
		if (!this.migrating) {
			goesOnAt(address);
		}
		this.migrating = false;
		stopListening();
		this.attempting = false;
		if (this.candidateTimer != null) {
			this.candidateTimer.cancel();
			this.candidateTimer = null;
		}
		final LanConnection old = this.conn;
		this.conn = null;
		if (old != null) {
			old.close("redirected");
		}
		this.reconnectUntil = LanLoop.nowMs() + this.loop.timings().hostGoneMs;
		open(address, true);
	}

	/** The new host is missing turns this client holds: it hands over the ones asked for. */
	private void onFillRequest(final LanMessages.TurnFillRequest r) {
		final List<TurnData> list = new ArrayList<TurnData>();
		int bytes = 0;
		try {
			for (int n = r.from; n < r.to && n <= this.lastTurn && list.size() < 512; n++) {
				final TurnData t = this.history.get(n);
				final int size = t.toBytes().length;
				if (!list.isEmpty() && bytes + size > 56000) {
					break;
				}
				bytes += size;
				list.add(t);
			}
		}
		catch (final LanProtocolException e) {
			LanLog.warn("cannot hand over turns", e);
		}
		if (this.conn != null) {
			this.conn.send(new LanMessages.TurnFill(list, heldDigest(r.from)));
		}
	}

	// ---------------------------------------------------------------- outgoing

	private void send(final LanMessage m) {
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				if (LanClient.this.conn != null) {
					LanClient.this.conn.send(m);
				}
			}
		});
	}

	public void slotRequest(final int slot, final int race, final int team, final int color, final int handicap) {
		final LanMessages.SlotRequest request = new LanMessages.SlotRequest(slot, race, team, color, handicap);
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				if (LanClient.this.phase != LanProtocol.STATE_LOBBY) {
					return;
				}
				LanClient.this.wish = together(LanClient.this.wish, LanClient.this.lastAsked, request,
						ownSeat(LanClient.this.lastLobby));
				LanClient.this.wishHeard = false;
				LanClient.this.wishNumber++;
				LanClient.this.lastAsked = request;
				if (LanClient.this.conn != null && LanClient.this.welcomed) {
					sendSeat(request);
				}
			}
		});
	}

	private void sendSeat(final LanMessages.SlotRequest request) {
		final int number = this.wishNumber;
		final LanConnection c = this.conn;
		c.send(request);
		c.whenHandled(new Runnable() {
			@Override
			public void run() {
				if (c == LanClient.this.conn && number == LanClient.this.wishNumber) {
					LanClient.this.wishHeard = true;
					wishDecided();
				}
			}
		});
	}

	private void wishDecided() {
		final LanData.SlotInfo seat = ownSeat(this.lastLobby);
		if (seat != null) {
			this.wish = new LanMessages.SlotRequest(seat.index, seat.race, seat.team, seat.color, seat.handicap);
		}
		else if (this.wish != null && !shows(this.lastLobby, this.wish)) {
			this.wish = null;
		}
	}

	private LanData.SlotInfo ownSeat(final LanMessages.LobbyState lobby) {
		if (lobby != null) {
			for (final LanData.SlotInfo s : lobby.slots) {
				if (s.participantId == this.participantId && s.kind == LanProtocol.SLOT_HUMAN) {
					return s;
				}
			}
		}
		return null;
	}

	/**
	 * A request names every choice of the seat as the lobby shows them, and the lobby may not show the requests before
	 * it yet, or without a host cannot: what this one leaves as it is shown stays as it was wished before. One that names the whole
	 * seat as it is shown sets a choice back; it does not say which, so it is taken for the one asked for last.
	 */
	private static LanMessages.SlotRequest together(final LanMessages.SlotRequest before,
			final LanMessages.SlotRequest last, final LanMessages.SlotRequest now, final LanData.SlotInfo shown) {
		if (shown == null || watching(now)) {
			return now;
		}
		if (before == null || watching(before)) {
			return now;
		}
		final boolean setBack = now.slot == shown.index && now.race == shown.race && now.team == shown.team
				&& now.color == shown.color && now.handicap == shown.handicap;
		if (setBack && last != null && !watching(last)) {
			return new LanMessages.SlotRequest(last.slot == shown.index ? before.slot : shown.index,
					last.race == shown.race ? before.race : shown.race,
					last.team == shown.team ? before.team : shown.team,
					last.color == shown.color ? before.color : shown.color,
					last.handicap == shown.handicap ? before.handicap : shown.handicap);
		}
		return new LanMessages.SlotRequest(now.slot == shown.index ? before.slot : now.slot,
				now.race == shown.race ? before.race : now.race, now.team == shown.team ? before.team : now.team,
				now.color == shown.color ? before.color : now.color,
				now.handicap == shown.handicap ? before.handicap : now.handicap);
	}

	private static boolean watching(final LanMessages.SlotRequest r) {
		return r.slot == LanProtocol.REQUEST_OBSERVER || r.slot == LanProtocol.REQUEST_REFEREE;
	}

	/** What the map decides of the seat is not wished otherwise: a fixed race or team, and the team of a new seat. */
	private void seatShown(final LanMessages.LobbyState lobby) {
		final LanMessages.SlotRequest r = this.wish;
		final LanData.SlotInfo seat = ownSeat(lobby);
		if (r == null || seat == null || r.slot != seat.index) {
			return;
		}
		final boolean moved = this.mySlot != seat.index;
		this.wish = new LanMessages.SlotRequest(r.slot,
				(seat.fixed & LanData.SlotInfo.FIXED_RACE) != 0 ? seat.race : r.race,
				moved || (seat.fixed & LanData.SlotInfo.FIXED_TEAM) != 0 ? seat.team : r.team, r.color, r.handicap);
	}

	/** Whether the lobby has the client where and as the request asks for. */
	private boolean shows(final LanMessages.LobbyState lobby, final LanMessages.SlotRequest r) {
		if (watching(r)) {
			final int role = r.slot == LanProtocol.REQUEST_OBSERVER ? LanProtocol.ROLE_OBSERVER
					: LanProtocol.ROLE_REFEREE;
			for (final LanData.ObserverInfo o : lobby.observers) {
				if (o.participantId == this.participantId) {
					return o.role == role;
				}
			}
			return false;
		}
		final LanData.SlotInfo seat = ownSeat(lobby);
		return seat != null && r.slot == seat.index && r.race == seat.race && r.team == seat.team
				&& r.color == seat.color && r.handicap == seat.handicap;
	}

	/** The seat asked for goes to a host that does not show it, unless its lobby has no such seat to give. */
	private void sendWish(final LanMessages.LobbyState lobby) {
		final LanMessages.SlotRequest r = this.wish;
		if (r == null || shows(lobby, r)) {
			return;
		}
		if (!watching(r)) {
			final LanData.SlotInfo seat = r.slot < lobby.slots.size() ? lobby.slots.get(r.slot) : null;
			if (seat == null || (seat.kind != LanProtocol.SLOT_OPEN && seat != ownSeat(lobby))) {
				this.wish = null;
				return;
			}
		}
		this.wishHeard = false;
		sendSeat(r);
		final LanData.SlotInfo own = ownSeat(lobby);
		if (own != null && own.ready && !watching(r)) {
			// a request takes the ready mark away, which was given after the choice
			this.conn.send(new LanMessages.Ready(true));
		}
	}

	public void setReady(final boolean ready) {
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				// the host would refuse it anyway; keeping it here means the UI never shows a false checkmark
				if (!ready || LanClient.this.config.mapIndex == null || LanClient.this.mapState == MAP_READY) {
					send(new LanMessages.Ready(ready));
				}
			}
		});
	}

	public void chat(final int channel, final String text) {
		send(new LanMessages.Chat(channel, 0, text));
	}

	public void hostSlot(final int slot, final int action, final int level) {
		send(new LanMessages.HostSlot(slot, action, level));
	}

	/** The host sets a computer's race, team, color and handicap. */
	public void hostSetup(final int slot, final int race, final int team, final int color, final int handicap) {
		send(new LanMessages.HostSetup(slot, race, team, color, handicap));
	}

	public void hostOptions(final LanData.Options options) {
		send(new LanMessages.HostOptions(options));
	}

	public void requestStart() {
		send(new LanMessages.StartRequest());
	}

	public void cancelCountdown() {
		send(new LanMessages.CountdownCancel());
	}

	public void playerState(final int controlScheme) {
		send(new LanMessages.PlayerState(0, controlScheme));
	}

	public void loadProgress(final int percent) {
		send(new LanMessages.LoadProgress(0, percent));
	}

	public void loaded() {
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				LanClient.this.loadedSent = true;
			}
		});
		send(new LanMessages.Loaded());
	}

	public void checksum(final int tick, final int crc) {
		checksum(tick, crc, new int[0]);
	}

	/** @param parts the sums of the parts the checksum is made of, in the order every player has them in */
	public void checksum(final int tick, final int crc, final int[] parts) {
		final LanMessages.Checksum sum = new LanMessages.Checksum(tick, crc, parts);
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				if (!LanClient.this.held && (LanClient.this.reportedSums.size() < LanHost.MAX_CHECKSUM_LOG
						|| LanClient.this.reportedSums.containsKey(tick))) {
					LanClient.this.reportedSums.put(tick, sum);
				}
				if (!LanClient.this.held && LanClient.this.conn != null) {
					LanClient.this.conn.send(sum);
				}
			}
		});
	}

	public void appState(final int state) {
		send(new LanMessages.AppState(state));
	}

	/** The game's simulation stands still or runs again; the host stops giving it steps meanwhile. */
	public void simPaused(final boolean paused) {
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				LanClient.this.simPausedNow = paused;
			}
		});
		appState(paused ? LanProtocol.SIM_PAUSED : LanProtocol.SIM_RESUMED);
	}

	public void vote(final int vote) {
		send(new LanMessages.Vote(vote));
	}

	/** Tells the host that turn {@code n} was applied; only needed when autoAck is off. */
	public void turnProcessed(final int n) {
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				if (LanClient.this.held) {
					return;
				}
				sendAck(n);
			}
		});
	}

	/**
	 * Turn {@code n} was applied, but the host need not hear of it now (a game being played through tells it every
	 * few turns); a reconnect still reports it.
	 */
	public void turnExecuted(final int n) {
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				if (!LanClient.this.held && n > LanClient.this.doneTurn) {
					LanClient.this.doneTurn = n;
				}
			}
		});
	}

	/**
	 * Queues a command for the next turn and returns its sequence number, or -1 for a command too long to travel.
	 * Safe from any thread.
	 */
	public int sendCommand(final byte[] command) {
		if (command.length > LanProtocol.MAX_COMMAND_BYTES) {
			// Its number would never reach the host, which closes the link at the gap the next command leaves.
			LanLog.warn("command of " + command.length + " bytes not sent");
			return -1;
		}
		final int seq;
		synchronized (this.cmdLock) {
			seq = ++this.nextSeq;
			this.given.add(command);
			final long now = System.nanoTime();
			if (this.timedSeq == 0 || now - this.timedSince > COMMAND_TIMING_EXPIRY_NANOS) {
				this.timedSince = now;
				this.timedSeq = seq;
			}
			this.loop.execute(new Runnable() {
				@Override
				public void run() {
					final int number;
					final byte[] next;
					synchronized (LanClient.this.cmdLock) {
						if (LanClient.this.given.isEmpty()) {
							// it went with a game that was dropped
							return;
						}
						// the newest one given has the last number
						number = (LanClient.this.nextSeq - LanClient.this.given.size()) + 1;
						next = LanClient.this.given.poll();
					}
					LanClient.this.pending.put(number, next);
					if (LanClient.this.conn != null && LanClient.this.welcomed && LanClient.this.inGame
							&& !LanClient.this.catchingUp && !LanClient.this.commandsWait) {
						sendCmd(number, next);
					}
				}
			});
		}
		return seq;
	}

	/** Leaves for good (LEAVE, then close). */
	public void leave(final int reason) {
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				LanClient.this.leaving = true;
				LanClient.this.leaveReason = reason;
				// While the link is looked for, the host hears it when there is one again: see WELCOME.
				if (leavesDuringTheSearch()) {
					stopStandingBy();
				}
				else if (LanClient.this.conn != null && (LanClient.this.welcomed || !reconnecting())) {
					LanClient.this.conn.send(new LanMessages.Leave(reason));
					LanClient.this.conn.closeAfterFlush(LEFT_REASON);
				}
			}
		});
	}

	/**
	 * Whether the player left while the link to the host was being looked for, so that the host does not know yet;
	 * {@code told} runs on the loop thread once it does, or the search is over.
	 */
	public boolean leaveWaits(final Runnable told) {
		return query(new Callable<Boolean>() {
			@Override
			public Boolean call() {
				if (!LanClient.this.leaving || !(reconnecting() || leavesDuringTheSearch())) {
					return false;
				}
				LanClient.this.afterLeaving = told;
				return true;
			}
		});
	}

	/** Drops the link without telling the host (a crash, seen from the host). */
	public void close() {
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				LanClient.this.userClosed = true;
				if (LanClient.this.conn != null) {
					LanClient.this.conn.close("closed by client");
				}
			}
		});
	}

	// --------------------------------------------------------------- accessors

	public LanTimings timings() {
		return this.loop.timings();
	}

	/** Next received turn for the game thread, or null. */
	public TurnData pollTurn() {
		if (this.held) {
			return null;
		}
		final Object head = this.turns.peek();
		final TurnData t;
		if (head instanceof KeptTurns) {
			final KeptTurns kept = (KeptTurns) head;
			try {
				t = kept.history.get(kept.next);
			}
			catch (final LanProtocolException e) {
				throw new IllegalStateException("turn " + kept.next + " received and not kept", e);
			}
			if (++kept.next == kept.to) {
				this.turns.remove(kept);
			}
		}
		else {
			// Only what was looked at: the network loop may have added turns sent together, or dropped all, since.
			t = head != null && this.turns.remove(head) ? (TurnData) head : null;
		}
		if (t != null) {
			this.polled = true;
			this.queuedSteps.addAndGet(-t.steps);
		}
		return t;
	}

	/** The steps of the turns received and not yet taken by {@link #pollTurn()}. */
	public int queuedSteps() {
		return this.held ? 0 : Math.max(0, this.queuedSteps.get());
	}

	/** The round trip to the host of the last answered keepalive in milliseconds, -1 when unknown. */
	public int rttMs() {
		final LanConnection c = this.conn;
		return c == null ? -1 : c.rttMs();
	}

	/**
	 * How long ago this player sent the command being timed, when the turn about to be applied holds it (and the
	 * timing ends); -1 otherwise. Game thread.
	 */
	public long commandDelayNanos(final TurnData turn) {
		final int seq = this.timedSeq;
		if (seq == 0) {
			return -1;
		}
		final int slot = this.mySlot;
		final List<CmdEntry> cmds = turn.cmds;
		for (int i = 0, n = cmds.size(); i < n; i++) {
			final CmdEntry c = cmds.get(i);
			if (c.slot == slot && c.seq == seq) {
				final long delay = System.nanoTime() - this.timedSince;
				this.timedSeq = 0;
				return delay;
			}
		}
		return -1;
	}

	public int lastTurn() {
		return this.lastTurn;
	}

	public int participantId() {
		return this.participantId;
	}

	public boolean isConnected() {
		return this.conn != null && this.welcomed;
	}

	/** One of the {@code MAP_*} states, or -1 before the first lobby arrived. */
	public int mapState() {
		return this.mapState;
	}

	/** The verified map file once {@link #MAP_READY}; null while missing or when no index is configured. */
	public File mapFile() {
		return this.mapFile;
	}

	public int pendingCommands() {
		return query(new Callable<Integer>() {
			@Override
			public Integer call() {
				return LanClient.this.pending.size();
			}
		});
	}

	/** The key to store for a later rejoin, or null before WELCOME. */
	public RejoinKey rejoinKey() {
		return this.keptKey;
	}

	/** On the network loop: makes the key to store again from the token, the game and the address now. */
	private void publishKey() {
		if (this.token == null) {
			this.keptKey = null;
			return;
		}
		final InetSocketAddress a = this.lastAddress;
		// A host on this very machine goes with its process: there is nothing to look for later.
		final String host = a == null || a.getAddress() == null || a.getAddress().isLoopbackAddress() ? null
				: a.getAddress().getHostAddress() + ":" + a.getPort();
		this.keptKey = new RejoinKey(this.gameId, this.token, host);
	}

	/** Why the link is gone for good, or null while there is one or it is looked for. */
	public String disconnectReason() {
		return this.disconnectReason;
	}

	/** The participant that is the host now, or {@link LanProtocol#NO_PARTICIPANT} before WELCOME. */
	public int hostId() {
		return this.hostId;
	}

	/** The port this client listens on for the others to come to it when the host is gone; 0 when it does not. */
	public int standbyPort() {
		return this.ownListenPort;
	}

	/** The host this client made of itself when the host was gone, or null. */
	public LanHost promotedHost() {
		return this.promotedHost;
	}

	/** Whether the game has lost its host and is looking for a new one. */
	public boolean isMigrating() {
		return this.migrating;
	}

	public LanGameSetup setup() {
		return this.setup;
	}

	private <T> T query(final Callable<T> c) {
		try {
			return this.loop.call(c);
		}
		catch (final Exception e) {
			throw new IllegalStateException(e);
		}
	}
}
