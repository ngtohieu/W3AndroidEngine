package net.warsmash.lan.host;

import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.Callable;

import net.warsmash.lan.Allowance;
import net.warsmash.lan.LanGameSetup;
import net.warsmash.lan.RejoinKey;
import net.warsmash.lan.TurnArchive;
import net.warsmash.lan.maps.MapRules;
import net.warsmash.lan.maps.MapSeats;
import net.warsmash.lan.protocol.LanData;
import net.warsmash.lan.protocol.LanDelay;
import net.warsmash.lan.protocol.LanData.ChecksumGroup;
import net.warsmash.lan.protocol.LanData.CmdEntry;
import net.warsmash.lan.protocol.LanData.GameInfo;
import net.warsmash.lan.protocol.LanData.LagEntry;
import net.warsmash.lan.protocol.LanData.PresenceEntry;
import net.warsmash.lan.protocol.LanData.SlotInfo;
import net.warsmash.lan.protocol.LanData.TurnData;
import net.warsmash.lan.protocol.LanMessage;
import net.warsmash.lan.protocol.LanMessages;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.protocol.LanProtocolException;
import net.warsmash.lan.transport.LanConnection;
import net.warsmash.lan.transport.LanDiscovery;
import net.warsmash.lan.transport.LanLog;
import net.warsmash.lan.transport.LanLoop;

/**
 * The authority of one game: lobby, START / GO, the turn clock and its sync limit, presence, checksum comparison.
 * Everything runs on the loop thread; the host's own player joins like any other participant through a loopback
 * connection. Participants fetch the map from here ({@link MapServer}) and may not be ready before they have it,
 * verified. When the host is gone a participant takes the game over with {@link #LanHost(LanLoop, Config, Takeover)}.
 */
public final class LanHost {
	public interface CommandValidator {
		/**
		 * Returns false for bytes that must never reach the simulation. The slot is the player's seat, or, from a
		 * referee, {@link LanProtocol#WATCHER_SLOT_BASE} and up: only what a referee may give is then to be accepted.
		 */
		boolean accept(int slot, byte[] command);

		/**
		 * Whether an accepted command still goes to the others, or is one too many of a kind that shows or sounds on
		 * their machines, and is left out without a word.
		 */
		default boolean pass(final int slot, final byte[] command) {
			return true;
		}
	}

	/** Callbacks on the loop thread. */
	public interface Listener {
		void onStateChanged(int state);

		void onDesync(int tick, List<ChecksumGroup> groups);

		/**
		 * A participant's game is played again ({@code RESYNC_DESYNC}, {@code RESYNC_TURNS}) or the participant is
		 * dropped ({@code RESYNC_GIVE_UP}).
		 */
		default void onResync(final int participant, final int kind, final int tick) {
		}
	}

	/** Callbacks on the loop thread about map transfers, for the host's lobby UI. */
	public interface MapListener {
		/** Bytes handed to the participant's connection so far. */
		void onMapSending(int participantId, long sent, int total);

		/** What the participant reported: a {@code MAP_STATUS_*} value and its percentage. */
		void onMapStatus(int participantId, int status, int percent);

		/**
		 * The lobby's map file has changed since it was announced (on the loop thread, maybe several times for one
		 * change). True when it will be read again and announced with {@link LanHost#changeMap}; until then nobody
		 * gets it and the game does not start.
		 */
		default boolean onMapFileChanged(final File file) {
			return false;
		}
	}

	public static final class Config {
		public String engineVersion = "";
		public String buildCommit = "";
		public boolean officialBuild;
		public long dataChecksum;
		public LanData.Options options = new LanData.Options();
		public LanData.MapInfo map = new LanData.MapInfo();
		/** The file behind {@link #map}, served to participants that lack it; null serves nothing. */
		public File mapFile;
		public boolean syncWarning;
		public int maxSlots = 4;
		/**
		 * The slots (player numbers) the map defines, bit by bit; the others are never offered. 0 offers every slot,
		 * which is what a map numbering its players from 0 without a gap needs.
		 */
		public int playerMask;
		/**
		 * What the map says of its seats (teams, races, computers); null when it says nothing. Volatile because a
		 * guest's template learns it when the map is there, while the network thread may already copy the template.
		 */
		public volatile MapSeats seats;
		public int port = LanProtocol.DEFAULT_PORT;
		public int portTries = LanProtocol.PORT_TRIES;
		/** One step a turn: an order waits for the next turn, and a turn is played no sooner than it is whole. */
		public int turnSteps = 1;
		/** How many turns the slowest player may be behind: a second of the game. */
		public int syncLimit = 20;
		/** Wall time of one turn: a step at normal speed. */
		public int turnIntervalMs = 50;
		public int countdownMs = 5000;
		public CommandValidator commandValidator;
		/** The opaque replay header fields of the game, made when the game starts; null for none. */
		public java.util.function.Supplier<byte[]> header;
		/** Where the turn archive is mirrored; null keeps it in memory only. */
		public File archiveFile;
		public SecureRandom random = new SecureRandom();

		/** A copy to make another host from: the lobby's own settings are copied, the rest is shared. */
		public Config copy() {
			final Config c = new Config();
			c.engineVersion = this.engineVersion;
			c.buildCommit = this.buildCommit;
			c.officialBuild = this.officialBuild;
			c.dataChecksum = this.dataChecksum;
			c.options = this.options.copy();
			c.map = this.map;
			c.mapFile = this.mapFile;
			c.syncWarning = this.syncWarning;
			c.maxSlots = this.maxSlots;
			c.playerMask = this.playerMask;
			c.seats = this.seats;
			c.port = this.port;
			c.portTries = this.portTries;
			c.turnSteps = this.turnSteps;
			c.syncLimit = this.syncLimit;
			c.turnIntervalMs = this.turnIntervalMs;
			c.countdownMs = this.countdownMs;
			c.commandValidator = this.commandValidator;
			c.header = this.header;
			c.random = this.random;
			return c;
		}
	}

	private static final class Participant {
		int id;
		byte[] token;
		/** SHA-256 of the token, when the token itself is not known (a host that took the game over). */
		byte[] tokenHash;
		String name;
		String portrait;
		int role;
		int slot = LanProtocol.NO_SLOT;
		int controlScheme;
		String address;
		int listenPort;
		LanConnection conn;
		boolean ready;
		boolean loaded;
		/** The highest percent it reported since it came, -1 before the first. */
		int loadPercent = -1;
		long loadProgressMs;
		int state = LanProtocol.PRESENCE_PLAYING;
		int appState;
		/** Last MAP_STATUS value, -1 until the participant reported one for the current map. */
		int mapStatus = -1;
		int mapPercent;
		int ackTurn = -1;
		int lastSeq;
		int queuedCommands;
		int strikes;
		long lastPlayerState;
		final ArrayDeque<Long> chatTimes = new ArrayDeque<Long>();
		/** What it asks and tells of the map, and answers to it alone; its client does so four times a second. */
		final Allowance requests = new Allowance(40, 20);
		/** Its coming back to a running game, which its client tries once a second. */
		final Allowance comingBack = new Allowance(10, 1);
		LanLoop.Timer absentTimer;
		/** The next archived turn to send to a participant being brought up to date, or -1 when none is. */
		int streamNext = -1;
		LanConnection streamConn;
		LanLoop.Timer streamTimer;
		/** Set when the participant came back from the start and plays the archive through before it counts again. */
		boolean rejoinStarted;
		/** Sums a rejoining participant reported for steps the others had not reported yet. */
		final TreeMap<Integer, LanMessages.Checksum> rejoinChecks = new TreeMap<Integer, LanMessages.Checksum>();
		/** Whether it knows that the game it plays through differs: the first step where it does is what matters. */
		boolean toldOfDifference;
		/** The last turn the participant said it holds when it came; it is not sent the ones up to it again. */
		int holdsThrough = -1;
		/** Whether this host has had a connection of the participant since it took the game over. */
		boolean sawHost;
		/** The number of turns the game had when it fell into two, for a participant that played on in the other part. */
		int apartFrom = Integer.MAX_VALUE;
		boolean fillAsked;
		/** The delay the others were told last, and the link that heard it: a new one has heard nothing yet. */
		int delayTold;
		LanConnection delaysHeardOn;
		/** Set when the old host had let it go while this one still loads: it holds turns of a start nobody else has. */
		boolean startedBefore;
		boolean connectedSinceTakeover;
		/** Whether it has heard that this host took the game over; one who comes after that was said is told by itself. */
		boolean knowsHost;
		/** Whether a host that took the game over waits for this participant to come before it goes on. */
		boolean awaited;
		/** Its sums are ignored until it answers a resync: they are those of a game it has dropped. */
		boolean awaitAck;
		long awaitAckSince;
		/** Playing the game again after its sums differed; a difference in that run means it cannot stay in sync. */
		boolean recovering;
		int resyncs;
		int lastResyncTick = -1;
	}

	/** Somebody who was in the lobby and may come back to it, with the seat and what was chosen for it. */
	private static final class Away {
		/** Null when not known, as in every lobby that was taken over: the first one shown counts. */
		byte[] token;
		String name;
		String portrait;
		int role;
		int controlScheme;
		String address = "";
		int listenPort;
		/** Null for one who watches. */
		SlotInfo seat;
	}

	/**
	 * What a participant that becomes the host has of the game it takes over: the client's copy of the lobby, or of the
	 * start and every turn so far. The others come to the new host one by one; see {@link #finishTakeover}.
	 */
	public static final class Takeover {
		public long gameId;
		public int gameState;
		public int selfId;
		public byte[] selfToken;
		/** The participant that was the host. */
		public int previousHost = LanProtocol.NO_PARTICIPANT;
		/** Where that host was, which its own entry in the start does not tell; null when not known. */
		public InetSocketAddress previousAddress;
		public LanMessages.LobbyState lobby;
		/** The start of a running game, null in a lobby. */
		public LanGameSetup setup;
		/** Where the participants of a running game listen now, by their number, as far as the client was told. */
		public Map<Integer, LanData.MemberInfo> movedTo = new HashMap<Integer, LanData.MemberInfo>();
		/** Every turn of the game so far, as the taking client received them. */
		public TurnArchive archive;
		/** The sums the taking client reported, which stand for the old host's log of the steps compared so far. */
		public TreeMap<Integer, LanMessages.Checksum> checksums = new TreeMap<Integer, LanMessages.Checksum>();
		/** The differences the taking client was told of. */
		public List<LanMessages.Desync> desyncs = new ArrayList<LanMessages.Desync>();
		/** What each participant's presence was in the last turn this participant got. */
		public Map<Integer, Integer> presence = new HashMap<Integer, Integer>();
		/** The file the map is served from, or null when it is not served. */
		public File mapFile;
	}

	private static final int STREAM_RETRY_MS = 5;
	private static final int LOBBY_TOGETHER_MS = 50;
	/** Sums a participant may have given of steps the others have not reported yet. */
	private static final int MAX_SUMS_WAITING = 32;
	public static final int MAX_CHECKSUM_LOG = 200000;
	private static final int RESYNC_ACK_MS = 30000;
	/** The last sums a host that took the game over compares itself, which the old one may not have come to. */
	private static final int SUMS_COMPARED_AGAIN = 8;
	/** The last sums a player gives again over a new link: as many, for one who is a little behind the others too. */
	public static final int SUMS_GIVEN_AGAIN = SUMS_COMPARED_AGAIN + 4;
	private static final int MAX_DESYNCS_KEPT = 32;
	/** A participant that differs this many times is not brought back into step any more. */
	private static final int MAX_RESYNCS = 3;

	/** Wall time of one simulation step at normal speed, which the turns of a start are as long as. */
	private static final int STEP_MS = 50;
	/** The shortest wall time between the turns of a game that stands still. */
	private static final int PAUSED_TURN_MS = 100;

	private final class Handler implements LanConnection.Listener {
		Participant participant;
		LanLoop.Timer helloTimer;
		/** Set when this is another host of the same game (see {@link #askOtherHost}), with whom it plays. */
		LanMessages.HostChanged otherHost;
		/** Its lobby, when that is what it hosts. */
		LanMessages.Welcome otherLobby;
		final Map<Integer, Integer> otherPresence = new HashMap<Integer, Integer>();

		@Override
		public void onMessage(final LanConnection c, final LanMessage m) {
			if (this.participant == null) {
				if (m instanceof LanMessages.Hello) {
					if (this.helloTimer != null) {
						this.helloTimer.cancel();
					}
					onHello(c, this, (LanMessages.Hello) m);
				}
				else if (m instanceof LanMessages.MigrateHello) {
					if (this.helloTimer != null) {
						this.helloTimer.cancel();
					}
					if (this.otherLobby != null) {
						onOtherLobby(c, (LanMessages.MigrateHello) m, this.otherHost, this.otherLobby);
					}
					else if (this.otherHost != null) {
						onOtherHost(c, (LanMessages.MigrateHello) m, this.otherHost, this.otherPresence);
					}
					else {
						onMigrateHello(c, this, (LanMessages.MigrateHello) m);
					}
				}
				else if (m instanceof LanMessages.HostChanged && this.otherHost == null) {
					this.otherHost = (LanMessages.HostChanged) m;
				}
				else if (m instanceof LanMessages.Welcome && this.otherHost != null) {
					this.otherLobby = (LanMessages.Welcome) m;
				}
				else if (m instanceof LanMessages.Presence && this.otherHost != null) {
					final LanMessages.Presence p = (LanMessages.Presence) m;
					this.otherPresence.put(p.participant, p.state);
				}
				else {
					c.close("expected HELLO");
				}
				return;
			}
			if (this.participant.conn != c) {
				return;
			}
			try {
				onParticipantMessage(this.participant, c, m);
			}
			catch (final LanProtocolException e) {
				c.close("protocol violation: " + e.getMessage());
			}
		}

		@Override
		public void onClosed(final LanConnection c, final String reason) {
			if (this.helloTimer != null) {
				this.helloTimer.cancel();
			}
			LanHost.this.connections.remove(c);
			LanHost.this.unknown.remove(c);
			if (this.participant != null && this.participant.conn == c) {
				onDisconnected(this.participant, reason);
			}
		}
	}

	private final LanLoop loop;
	private final Config config;
	private long gameId;
	private final Set<LanConnection> connections = new HashSet<LanConnection>();
	/** The connections that have not said yet who they are, the oldest first. */
	private final Set<LanConnection> unknown = new LinkedHashSet<LanConnection>();
	private final Map<Integer, Participant> participants = new TreeMap<Integer, Participant>();
	private final List<SlotInfo> slots = new ArrayList<SlotInfo>();
	private final Set<String> kickedAddresses = new HashSet<String>();
	private final ArrayDeque<CmdEntry> incoming = new ArrayDeque<CmdEntry>();
	private final List<PresenceEntry> pendingPresence = new ArrayList<PresenceEntry>();
	private final Map<Integer, Map<Integer, LanMessages.Checksum>> checksums =
			new TreeMap<Integer, Map<Integer, LanMessages.Checksum>>();
	private boolean settling;
	/** What the players were told of differences: one who was away then is told when it is back. */
	private final List<LanMessages.Desync> desyncs = new ArrayList<LanMessages.Desync>();
	private final TreeSet<Integer> reportedDesync = new TreeSet<Integer>();
	/** The sum the players reported for each checked step, kept for the whole game to verify a rejoining player. */
	private final TreeMap<Integer, LanMessages.Checksum> checksumLog = new TreeMap<Integer, LanMessages.Checksum>();
	private LanLoop.ServerHandle server;
	private LanDiscovery discovery;
	private Listener listener;
	private MapListener mapListener;
	private final MapServer maps;
	/** Written on the network loop only; the player of this machine, on another one, shares its packed turns. */
	private volatile TurnArchive archive;
	private LanGameSetup setup;
	private int state = LanProtocol.STATE_LOBBY;
	private int rev;
	private int ownerId = LanProtocol.NO_PARTICIPANT;
	private int nextId = 1;
	private int nextTurn;
	private LanLoop.Timer countdownTimer;
	private LanLoop.Timer loadTimer;
	private long loadStartedMs;
	private static final int LOAD_HARD_LIMIT_FACTOR = 5;
	private LanLoop.Timer turnTimer;
	private boolean countingDown;
	private final Allowance lobbyBroadcasts = new Allowance(20, 20);
	/** Set while a change of the lobby waits to be told. */
	private LanLoop.Timer lobbyTimer;
	private LanLoop.Timer delaysTimer;
	private long nextTurnDue;
	private long stalledSince;
	private long lastLagBroadcast;
	private boolean lagActive;
	/** Whoever said that its game stands still; see {@link #standsStill}. */
	private final Set<Integer> simPausedBy = new HashSet<Integer>();
	private final Set<Integer> continueVotes = new HashSet<Integer>();
	/** True from the moment this host took a game over until the others had a moment to come (see finishTakeover). */
	private boolean migrating;
	private LanLoop.Timer migrationTimer;
	/** The number of turns this host had when it began making turns itself; turns beyond it that someone holds are not its. */
	private int migrationBase = Integer.MAX_VALUE;
	private int previousHost = LanProtocol.NO_PARTICIPANT;
	/** When this host took the game over. */
	private long tookOverAt;
	private final List<Object[]> heldCommands = new ArrayList<Object[]>();
	private final Set<Integer> fillOutstanding = new HashSet<Integer>();
	private File takenMapFile;
	private boolean retired;
	private int filled;
	private LanLoop.Timer otherHostTimer;
	/** The participant whose host is being asked for, and the connection for it. */
	private int askedForHost = LanProtocol.NO_PARTICIPANT;
	private final Set<Integer> toldOf = new HashSet<Integer>();
	private LanConnection otherHostConn;
	private InetSocketAddress seenElsewhere;
	private long seenElsewhereAt;
	/** The lobby the other host told of, until both agree. */
	private LanMessages.LobbyState otherLobby;
	/** Those the lobby lost without a word, and those of its other part who are on their way here, by their number. */
	private final TreeMap<Integer, Away> away = new TreeMap<Integer, Away>();
	/** Whether the listening socket is somebody else's, who goes on using it when this host is done. */
	private boolean borrowedServer;
	private volatile boolean gaveWay;
	private volatile InetSocketAddress wentTo;
	/** Set by the session while the host already runs. */
	private volatile Runnable onGaveWay;

	public LanHost(final LanLoop loop, final Config config) {
		this.loop = loop;
		this.config = config;
		this.gameId = config.random.nextLong();
		this.maps = new MapServer(loop, new MapServer.Listener() {
			@Override
			public void onSending(final int participantId, final long sent, final int total) {
				final MapListener l = LanHost.this.mapListener;
				if (l != null) {
					l.onMapSending(participantId, sent, total);
				}
			}

			@Override
			public boolean onChanged() {
				return announcesMapAgain();
			}
		});
		if (config.mapFile != null) {
			this.maps.setMap(config.mapFile, config.map.size);
		}
		final int n = Math.max(1, Math.min(config.maxSlots, LanProtocol.MAX_SLOTS));
		for (int i = 0; i < n; i++) {
			final SlotInfo s = new SlotInfo();
			s.index = i;
			s.color = i;
			s.kind = !defined(config.playerMask, i) ? LanProtocol.SLOT_UNUSED : LanProtocol.SLOT_OPEN;
			seat(s, config.playerMask, config.seats, true);
			this.slots.add(s);
		}
	}

	/**
	 * Puts the map's seat on a lobby slot: the team (the seat's force on a map that groups its players), the race and
	 * what the map fixes. {@code fresh} is a slot that was not offered before: it is also made the computer the map
	 * makes of it.
	 */
	private static void seat(final SlotInfo s, final int playerMask, final MapSeats seats, final boolean fresh) {
		s.team = seats == null ? rank(playerMask, s.index) : seats.teamOf(s.index, rank(playerMask, s.index));
		s.fixed = 0;
		if ((seats == null) || !defined(playerMask, s.index)) {
			return;
		}
		final int race = seats.fixedRaceOf(s.index);
		if (race != 0) {
			s.race = race;
			s.fixed |= SlotInfo.FIXED_RACE;
		}
		if (seats.fixed) {
			s.fixed |= SlotInfo.FIXED_TEAM;
		}
		if (seats.computer(s.index)) {
			if (fresh && (s.kind == LanProtocol.SLOT_OPEN)) {
				s.kind = LanProtocol.SLOT_COMPUTER;
				s.computerLevel = 1;
				s.name = "Computer";
			}
			if (seats.fixed && (s.kind == LanProtocol.SLOT_COMPUTER)) {
				s.fixed |= SlotInfo.FIXED_CONTROLLER;
			}
		}
	}

	private static boolean defined(final int playerMask, final int slot) {
		return (playerMask == 0) || ((playerMask & (1 << slot)) != 0);
	}

	/** The place of a slot among the slots the map defines: a team is named by a number up to their count. */
	private static int rank(final int playerMask, final int slot) {
		return playerMask == 0 ? slot : Integer.bitCount(playerMask & ((1 << slot) - 1));
	}

	/** How many slots the lobby offers. */
	private int offeredSlots() {
		int offered = 0;
		for (final SlotInfo s : this.slots) {
			if (s.kind != LanProtocol.SLOT_UNUSED) {
				offered++;
			}
		}
		return offered;
	}

	/** The slots the lobby offers, as {@link Config#playerMask} names them; 0 when it offers all. */
	private int definedSlots() {
		int mask = 0;
		boolean all = true;
		for (final SlotInfo s : this.slots) {
			if (s.kind == LanProtocol.SLOT_UNUSED) {
				all = false;
			}
			else {
				mask |= 1 << s.index;
			}
		}
		return all ? 0 : mask;
	}

	public void setListener(final Listener listener) {
		this.listener = listener;
	}

	public void setMapListener(final MapListener listener) {
		this.mapListener = listener;
	}

	/**
	 * Changes the lobby's map: the new one is announced, running transfers stop and everybody has to report again
	 * (and get ready again) for it. {@code file} is served to those who lack it.
	 */
	public void setMap(final LanData.MapInfo info, final File file) {
		changeMap(info, file, this.config.maxSlots, this.config.playerMask, this.config.seats,
				this.config.syncWarning);
	}

	/**
	 * Changes the lobby's map after it was made: the slots follow the new map's player count (players in the slots
	 * that go move to open ones), the new map is announced, running transfers stop and everybody has to report again
	 * (and get ready again) for it. Returns false, and changes nothing, when the lobby is no longer one or the players
	 * would not fit.
	 */
	public boolean changeMap(final LanData.MapInfo info, final File file, final int maxSlots,
			final boolean syncWarning) {
		return changeMap(info, file, maxSlots, 0, syncWarning);
	}

	/** As above, for a map that defines only the slots of {@code playerMask} (see {@link Config#playerMask}). */
	public boolean changeMap(final LanData.MapInfo info, final File file, final int maxSlots, final int playerMask,
			final boolean syncWarning) {
		return changeMap(info, file, maxSlots, playerMask, null, syncWarning);
	}

	/** As above, for a map that says what its seats are like (see {@link MapSeats}). */
	public boolean changeMap(final LanData.MapInfo info, final File file, final int maxSlots, final int playerMask,
			final MapSeats seats, final boolean syncWarning) {
		if (file != null && file.length() != info.size) {
			throw new IllegalArgumentException("map file does not have the announced size");
		}
		if (file != null && MapRules.checkInfo(info) != null) {
			throw new IllegalArgumentException("map cannot be shared: " + MapRules.checkInfo(info));
		}
		return query(new Callable<Boolean>() {
			@Override
			public Boolean call() {
				if (LanHost.this.state != LanProtocol.STATE_LOBBY) {
					return false;
				}
				if (file != null && sameMap(LanHost.this.config.map, info)) {
					// Everyone keeps it, and would not report again for it.
					LanHost.this.config.mapFile = file;
					LanHost.this.maps.sameContent(file);
					return true;
				}
				final int count = Math.max(1, Math.min(maxSlots, LanProtocol.MAX_SLOTS));
				if (!resizeSlots(count, playerMask, seats)) {
					return false;
				}
				LanHost.this.config.map = info;
				LanHost.this.config.mapFile = file;
				LanHost.this.config.maxSlots = count;
				LanHost.this.config.playerMask = playerMask;
				LanHost.this.config.seats = seats;
				LanHost.this.config.syncWarning = syncWarning;
				LanHost.this.maps.setMap(file, info.size);
				for (final Participant p : LanHost.this.participants.values()) {
					p.mapStatus = -1;
					p.mapPercent = 0;
					p.ready = false;
				}
				if (LanHost.this.countingDown) {
					cancelCountdown();
				}
				LanHost.this.rev++;
				broadcastLobby();
				return true;
			}
		});
	}

	/**
	 * Gives the lobby this many slots, those of {@code mask} defined by the map; the players of the slots that go move
	 * to open ones. False when they do not fit.
	 */
	private boolean resizeSlots(final int count, final int mask, final MapSeats seats) {
		int moving = 0;
		for (final SlotInfo s : this.slots) {
			if (s.kind == LanProtocol.SLOT_HUMAN
					&& !(s.index < count && defined(mask, s.index) && !computerKept(mask, seats, s.index))) {
				moving++;
			}
		}
		int spare = 0;
		for (int i = 0; i < count; i++) {
			final boolean offeredBefore = (i < this.slots.size()) && (this.slots.get(i).kind != LanProtocol.SLOT_UNUSED);
			if (defined(mask, i) && (i >= this.slots.size() || this.slots.get(i).kind == LanProtocol.SLOT_OPEN
					|| this.slots.get(i).kind == LanProtocol.SLOT_UNUSED) && !computerKept(mask, seats, i)
					&& (offeredBefore || (seats == null) || !seats.computer(i))) {
				spare++;
			}
		}
		if (moving > spare) {
			return false;
		}
		final int before = this.slots.size();
		while (this.slots.size() < count) {
			final SlotInfo s = new SlotInfo();
			s.index = this.slots.size();
			s.color = colorFree(s.index, null);
			s.team = rank(mask, s.index);
			this.slots.add(s);
		}
		final List<SlotInfo> free = new ArrayList<SlotInfo>();
		for (int i = 0; i < count; i++) {
			final SlotInfo s = this.slots.get(i);
			if (defined(mask, i) && ((i >= before) || (s.kind == LanProtocol.SLOT_UNUSED))) {
				s.kind = LanProtocol.SLOT_OPEN;
			}
			// A seat the map makes a computer is one from the start; with fixed settings it stays one.
			if (defined(mask, i) && (seats != null) && seats.computer(i)) {
				if (computerKept(mask, seats, i) && (s.kind == LanProtocol.SLOT_CLOSED)) {
					s.kind = LanProtocol.SLOT_OPEN;
				}
				if (s.kind == LanProtocol.SLOT_OPEN) {
					seat(s, mask, seats, true);
				}
			}
			if (defined(mask, i) && s.kind == LanProtocol.SLOT_OPEN) {
				free.add(s);
			}
		}
		for (int i = 0; i < Math.max(before, count); i++) {
			final SlotInfo gone = this.slots.get(i);
			final boolean kept = (i < count) && defined(mask, i);
			if (kept && !computerKept(mask, seats, i)) {
				continue;
			}
			final boolean person = gone.kind == LanProtocol.SLOT_HUMAN;
			if (person) {
				final SlotInfo to = free.remove(0);
				to.kind = LanProtocol.SLOT_HUMAN;
				to.participantId = gone.participantId;
				to.race = gone.race;
				to.team = Math.min(gone.team, count - 1);
				to.handicap = gone.handicap;
				to.color = colorFree(gone.color, to);
				final Participant p = this.participants.get(gone.participantId);
				if (p != null) {
					p.slot = to.index;
				}
			}
			if (kept && !person) {
				continue;
			}
			if (i < count) {
				gone.kind = kept ? LanProtocol.SLOT_OPEN : LanProtocol.SLOT_UNUSED;
				gone.participantId = LanProtocol.NO_PARTICIPANT;
				gone.name = "";
				gone.ready = false;
				if (kept) {
					seat(gone, mask, seats, true);
				}
			}
		}
		while (this.slots.size() > count) {
			this.slots.remove(this.slots.size() - 1);
		}
		// The map's teams and races go on every seat of the new map; a map that says nothing leaves the players'
		// and computers' own, and fixes nothing.
		for (final SlotInfo s : this.slots) {
			if (seats == null) {
				s.fixed = 0;
			}
			else {
				seat(s, mask, seats, false);
			}
		}
		// A team is named by a number up to the slot count; the computers keep theirs through the change.
		final int teams = Math.max(1, offeredSlots());
		for (final SlotInfo s : this.slots) {
			s.team = Math.min(s.team, teams - 1);
		}
		return true;
	}

	/** A seat the map makes a computer and fixes as one: a person cannot sit there and the host cannot change it. */
	private static boolean computerKept(final int mask, final MapSeats seats, final int seat) {
		return (seats != null) && seats.fixed && seats.computer(seat) && defined(mask, seat);
	}

	/**
	 * The wanted color when no other slot in play has it, else the lowest one nobody has; the colors of those who may
	 * come back are left to them while there are others.
	 */
	private int colorFree(final int wanted, final SlotInfo except) {
		for (int pass = 0; pass < 2; pass++) {
			for (int k = 0; k <= LanProtocol.MAX_SLOTS; k++) {
				final int c = k == 0 ? wanted : k - 1;
				if ((k > 0) && (c == wanted)) {
					continue;
				}
				boolean taken = false;
				for (final SlotInfo s : this.slots) {
					if (s != except && s.kind != LanProtocol.SLOT_OPEN && s.kind != LanProtocol.SLOT_CLOSED
							&& s.kind != LanProtocol.SLOT_UNUSED && s.color == c) {
						taken = true;
					}
				}
				for (final Away a : this.away.values()) {
					if (pass == 0 && a.seat != null && a.seat.color == c) {
						taken = true;
					}
				}
				if (!taken) {
					return c;
				}
			}
		}
		return wanted;
	}

	/** The first open seat, of those somebody may come back to the last; null when none is open. */
	private SlotInfo openSeat() {
		final Set<Integer> wanted = new HashSet<Integer>();
		for (final Away a : this.away.values()) {
			if (a.seat != null) {
				wanted.add(a.seat.index);
			}
		}
		SlotInfo open = null;
		for (final SlotInfo s : this.slots) {
			if (s.kind == LanProtocol.SLOT_OPEN
					&& (open == null || (wanted.contains(open.index) && !wanted.contains(s.index)))) {
				open = s;
			}
		}
		return open;
	}

	/** The participant's last reported {@code MAP_STATUS_*}, or -1. */
	public int mapStatusOf(final int participantId) {
		return query(new Callable<Integer>() {
			@Override
			public Integer call() {
				final Participant p = LanHost.this.participants.get(participantId);
				return p == null ? -1 : p.mapStatus;
			}
		});
	}

	/** Announces the game through the given discovery for as long as the host lives. */
	public void setDiscovery(final LanDiscovery discovery) {
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				LanHost.this.discovery = discovery;
				if (discovery != null) {
					discovery.setOtherHostListener(new LanDiscovery.OtherHostListener() {
						@Override
						public void onSameGame(final LanData.GameInfo info, final InetAddress address) {
							announcedElsewhere(new InetSocketAddress(address, info.tcpPort));
						}
					});
				}
				updateAnnouncement();
			}
		});
	}

	/**
	 * Another host announces this game at that address: it is asked there next, since those who are out of reach may
	 * listen somewhere else than this host knows.
	 */
	public void announcedElsewhere(final InetSocketAddress address) {
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				LanHost.this.seenElsewhere = address;
				LanHost.this.seenElsewhereAt = LanLoop.nowMs();
			}
		});
	}

	public long gameId() {
		return this.gameId;
	}

	/** Starts listening; returns the TCP port actually bound. */
	public int open() throws IOException {
		this.server = this.loop.listen(this.config.port, this.config.portTries, new LanLoop.AcceptListener() {
			@Override
			public void onAccept(final LanConnection c) {
				accepted(c);
			}
		});
		this.loop.addShutdownHook(new Runnable() {
			@Override
			public void run() {
				closeOnLoop();
			}
		});
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				scheduleDelays();
			}
		});
		return this.server.port();
	}

	public int port() {
		return this.server.port();
	}

	public void close() {
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				closeOnLoop();
			}
		});
	}

	/** Snapshot helpers for tests and UI, evaluated on the loop thread. */
	public int state() {
		return query(new Callable<Integer>() {
			@Override
			public Integer call() {
				return LanHost.this.state;
			}
		});
	}

	public int participantCount() {
		return query(new Callable<Integer>() {
			@Override
			public Integer call() {
				return LanHost.this.participants.size();
			}
		});
	}

	/** Whether a player other than the host's own is in the running game, connected. */
	public boolean hasOtherPlayersInGame() {
		return query(new Callable<Boolean>() {
			@Override
			public Boolean call() {
				if (LanHost.this.state != LanProtocol.STATE_IN_GAME && LanHost.this.state != LanProtocol.STATE_LOADING) {
					return false;
				}
				for (final Participant p : LanHost.this.participants.values()) {
					if (p.id != LanHost.this.ownerId && p.role == LanProtocol.ROLE_PLAYER && p.conn != null
							&& (p.state == LanProtocol.PRESENCE_PLAYING || p.state == LanProtocol.PRESENCE_REJOINING)) {
						return true;
					}
				}
				return false;
			}
		});
	}

	public int presenceOf(final int participantId) {
		return query(new Callable<Integer>() {
			@Override
			public Integer call() {
				final Participant p = LanHost.this.participants.get(participantId);
				return p == null ? -1 : p.state;
			}
		});
	}

	public TurnArchive archive() {
		return this.archive;
	}

	private <T> T query(final Callable<T> c) {
		try {
			return this.loop.call(c);
		}
		catch (final Exception e) {
			throw new IllegalStateException(e);
		}
	}

	// ---------------------------------------------------------------- takeover

	/**
	 * A host made from what a participant knows of the game its host has left (see {@link Takeover}); it runs on the
	 * participant's own network thread. The others come to it (MIGRATE_HELLO), the turns only some of them hold are
	 * handed over, and then it makes the turns: see {@link #finishTakeover}.
	 */
	public LanHost(final LanLoop loop, final Config config, final Takeover from) {
		this(loop, config);
		takeOver(from);
	}

	private void takeOver(final Takeover t) {
		this.gameId = t.gameId;
		this.state = t.gameState;
		this.previousHost = t.previousHost;
		this.ownerId = t.selfId;
		this.takenMapFile = t.mapFile;
		this.slots.clear();
		this.migrating = true;
		int highest = 0;
		if (t.gameState == LanProtocol.STATE_LOBBY) {
			final LanMessages.LobbyState l = t.lobby;
			for (final SlotInfo s : l.slots) {
				final SlotInfo c = s.copy();
				if (c.kind == LanProtocol.SLOT_HUMAN && c.participantId == t.previousHost) {
					freeSeat(c);
				}
				this.slots.add(c);
				if (c.kind == LanProtocol.SLOT_HUMAN) {
					final Participant p = new Participant();
					p.id = c.participantId;
					p.name = c.name;
					p.portrait = l.portraits.getOrDefault(c.participantId, "");
					p.role = LanProtocol.ROLE_PLAYER;
					p.slot = c.index;
					p.controlScheme = c.controlScheme;
					p.ready = c.ready;
					p.address = "";
					this.participants.put(p.id, p);
					highest = Math.max(highest, p.id);
				}
			}
			for (final LanData.ObserverInfo o : l.observers) {
				if (o.participantId == t.previousHost) {
					continue;
				}
				final Participant p = new Participant();
				p.id = o.participantId;
				p.name = o.name;
				p.portrait = l.portraits.getOrDefault(o.participantId, "");
				p.role = o.role;
				p.controlScheme = o.controlScheme;
				p.address = "";
				this.participants.put(p.id, p);
				highest = Math.max(highest, p.id);
			}
			this.config.options = l.options.copy();
			this.config.map = l.map;
			this.config.syncWarning = l.syncWarning;
			this.config.maxSlots = Math.max(1, this.slots.size());
			this.config.playerMask = definedSlots();
			this.config.mapFile = t.mapFile;
			if (t.mapFile != null) {
				this.maps.setMap(t.mapFile, l.map.size);
			}
			this.rev = l.rev + 1;
			remember(l, t.previousHost, t.previousAddress);
			this.away.remove(t.selfId);
		}
		else {
			this.setup = t.setup;
			this.archive = t.archive;
			this.checksumLog.putAll(t.checksums);
			// Nobody knows whether the old host had compared the last ones: every player brings its own again.
			for (int i = 0; i < SUMS_COMPARED_AGAIN; i++) {
				this.checksumLog.pollLastEntry();
			}
			this.desyncs.addAll(t.desyncs);
			this.config.options = t.setup.options.copy();
			this.config.map = t.setup.map;
			this.config.mapFile = t.mapFile;
			this.config.maxSlots = Math.max(1, t.setup.slots.size());
			// The running game's turns are as long as its start says; this machine's own settings are for games it makes.
			this.config.turnSteps = t.setup.turnSteps;
			this.config.turnIntervalMs = t.setup.turnSteps * STEP_MS;
			this.config.playerMask = definedSlots();
			if (t.mapFile != null) {
				this.maps.setMap(t.mapFile, t.setup.map.size);
			}
			for (final SlotInfo s : t.setup.slots) {
				this.slots.add(s.copy());
			}
			for (final LanData.ParticipantInfo pi : t.setup.participants) {
				final Participant p = new Participant();
				p.id = pi.id;
				p.name = pi.name;
				p.portrait = "";
				p.role = pi.role;
				p.slot = pi.slot;
				p.controlScheme = pi.controlScheme;
				p.address = pi.address;
				p.listenPort = pi.listenPort;
				p.tokenHash = pi.tokenHash;
				final LanData.MemberInfo now = t.movedTo.get(pi.id);
				if (now != null) {
					p.address = now.address;
					p.listenPort = now.listenPort;
				}
				if (pi.id == t.previousHost && t.previousAddress != null) {
					p.address = t.previousAddress.getAddress().getHostAddress();
					p.listenPort = t.previousAddress.getPort();
				}
				if (pi.id == t.selfId) {
					p.token = t.selfToken.clone();
				}
				final Integer known = t.presence.get(pi.id);
				p.state = known == null ? LanProtocol.PRESENCE_PLAYING : known;
				p.loaded = false;
				this.participants.put(p.id, p);
				highest = Math.max(highest, p.id);
			}
			final int size = this.archive.size();
			this.nextTurn = size;
			try {
				for (int n = 0; n < size; n++) {
					for (final CmdEntry e : this.archive.get(n).cmds) {
						final Participant p = participantInSlot(e.slot);
						if (p != null && e.seq > p.lastSeq) {
							p.lastSeq = e.seq;
						}
					}
				}
			}
			catch (final LanProtocolException e) {
				LanLog.warn("turn archive unreadable at takeover", e);
			}
			for (final Participant p : this.participants.values()) {
				p.ackTurn = size - 1;
			}
		}
		this.nextId = highest + 1;
		for (final Participant p : this.participants.values()) {
			p.awaited = p.id != t.previousHost
					&& (t.gameState == LanProtocol.STATE_LOBBY || p.state == LanProtocol.PRESENCE_PLAYING);
		}
		if (t.gameState == LanProtocol.STATE_LOBBY) {
			this.participants.remove(t.previousHost);
		}
		this.migrationTimer = this.loop.schedule(this.loop.timings().migrateWaitMs, new Runnable() {
			@Override
			public void run() {
				LanHost.this.migrationTimer = null;
				finishTakeover();
			}
		});
	}

	/** Uses a listening socket the process already has; its connections come in through {@link #adopt}. */
	public void attachServer(final LanLoop.ServerHandle handle) {
		this.server = handle;
		this.borrowedServer = true;
		this.loop.addShutdownHook(new Runnable() {
			@Override
			public void run() {
				closeOnLoop();
			}
		});
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				scheduleDelays();
			}
		});
	}

	/** A connection somebody else accepted whose first message is already read. Loop thread. */
	public void adopt(final LanConnection c, final LanMessage first) {
		this.connections.add(c);
		final Handler h = new Handler();
		c.setListener(h);
		h.onMessage(c, first);
	}

	/** The start with the addresses the players have now: a host that took over knows them better than the start. */
	private LanGameSetup currentSetup() {
		if (this.previousHost == LanProtocol.NO_PARTICIPANT || this.setup == null) {
			return this.setup;
		}
		final LanGameSetup g = new LanGameSetup();
		g.gameId = this.setup.gameId;
		g.seed = this.setup.seed;
		g.turnSteps = this.setup.turnSteps;
		g.syncLimit = this.setup.syncLimit;
		g.options = this.setup.options;
		g.map = this.setup.map;
		g.slots.addAll(this.setup.slots);
		g.hostOrder = this.setup.hostOrder;
		g.header = this.setup.header;
		for (final LanData.ParticipantInfo old : this.setup.participants) {
			final Participant p = this.participants.get(old.id);
			if (p == null || p.address == null || p.address.isEmpty()) {
				g.participants.add(old);
				continue;
			}
			final LanData.ParticipantInfo pi = new LanData.ParticipantInfo();
			pi.id = old.id;
			pi.name = old.name;
			pi.role = old.role;
			pi.slot = old.slot;
			pi.address = p.address;
			pi.listenPort = p.listenPort;
			pi.controlScheme = p.controlScheme;
			pi.tokenHash = old.tokenHash;
			g.participants.add(pi);
		}
		return g;
	}

	/** Asks the participant for the turns it holds and this host lacks. */
	private void askFill(final Participant p) {
		if (p.conn == null || this.archive == null || p.holdsThrough < this.archive.size()) {
			return;
		}
		p.fillAsked = true;
		this.fillOutstanding.add(p.id);
		p.conn.send(new LanMessages.TurnFillRequest(this.archive.size(), p.holdsThrough + 1));
	}

	/** Whether the old host can have made this turn: what it would have refused is not in it. */
	private boolean soundTurn(final TurnData t) {
		if (t.steps != 0 && t.steps != this.setup.turnSteps) {
			return false;
		}
		for (final CmdEntry e : t.cmds) {
			final LanData.ParticipantInfo who = this.setup.commandSender(e.slot);
			if (who == null || who.role == LanProtocol.ROLE_OBSERVER || (this.config.commandValidator != null
					&& !this.config.commandValidator.accept(e.slot, e.bytes))) {
				return false;
			}
		}
		for (final PresenceEntry e : t.presence) {
			final Participant q = this.participants.get(e.participant);
			if (q == null || (e.state == LanProtocol.PRESENCE_LEFT && q.id == this.ownerId)) {
				return false;
			}
		}
		return true;
	}

	/** Whether the turns handed over follow those held here, some of which another player may have brought meanwhile. */
	private boolean goesOnFromHere(final LanMessages.TurnFill fill) throws LanProtocolException {
		if (fill.digest == 0 || fill.turns.isEmpty() || fill.turns.get(0).n > this.archive.size()) {
			return true;
		}
		long digest = fill.digest;
		int n = fill.turns.get(0).n;
		for (final TurnData t : fill.turns) {
			if (t.n != n || n >= this.archive.size()) {
				break;
			}
			digest = TurnArchive.digest(digest, t);
			n++;
		}
		return digest == this.archive.digest(n);
	}

	private void onFill(final Participant p, final LanMessages.TurnFill fill) throws LanProtocolException {
		if (!p.fillAsked || !this.migrating) {
			// Not asked for, or too late: this host makes the turns itself now.
			return;
		}
		p.fillAsked = false;
		this.fillOutstanding.remove(p.id);
		if (this.archive == null || this.state != LanProtocol.STATE_IN_GAME) {
			return;
		}
		if (!goesOnFromHere(fill)) {
			LanLog.info("the turns of " + p.id + " are of another game");
			p.holdsThrough = -1;
			startOver(p);
			maybeFinishTakeover();
			return;
		}
		boolean grew = false;
		for (final TurnData t : fill.turns) {
			if (t.n < this.archive.size()) {
				continue;
			}
			if (t.n != this.archive.size() || t.n > p.holdsThrough) {
				break;
			}
			if (!soundTurn(t)) {
				throw new LanProtocolException("a turn no host made");
			}
			try {
				this.archive.append(t);
			}
			catch (final LanProtocolException e) {
				LanLog.warn("cannot archive handed over turn", e);
				break;
			}
			this.nextTurn = this.archive.size();
			this.filled++;
			grew = true;
			for (final CmdEntry e : t.cmds) {
				final Participant q = participantInSlot(e.slot);
				if (q != null && e.seq > q.lastSeq) {
					q.lastSeq = e.seq;
				}
			}
			for (final PresenceEntry e : t.presence) {
				final Participant q = this.participants.get(e.participant);
				if (q != null) {
					q.state = e.state;
					if (e.state == LanProtocol.PRESENCE_LEFT || e.state == LanProtocol.PRESENCE_ABSENT) {
						this.simPausedBy.remove(q.id);
					}
					if (e.state == LanProtocol.PRESENCE_LEFT && q.conn != null) {
						// The old host had let it go, which it has not heard: as for one who comes after this turn.
						this.fillOutstanding.remove(q.id);
						reject(q.conn, new LanMessages.Reject(LanProtocol.REJECT_BAD_HELLO, "Unknown participant"));
					}
				}
			}
			broadcastTurn(new LanMessages.Turn(t));
		}
		if (grew && p.state != LanProtocol.PRESENCE_LEFT) {
			askFill(p);
		}
		maybeFinishTakeover();
	}

	/** The others have come, or the time for it is up, and every turn anyone brought is in: the game goes on. */
	private void maybeFinishTakeover() {
		if (!this.migrating || !this.fillOutstanding.isEmpty()) {
			return;
		}
		for (final Participant p : this.participants.values()) {
			if (p.awaited && p.conn == null) {
				return;
			}
		}
		finishTakeover();
	}

	private void finishTakeover() {
		if (!this.migrating) {
			return;
		}
		this.migrating = false;
		this.tookOverAt = LanLoop.nowMs();
		if (this.migrationTimer != null) {
			this.migrationTimer.cancel();
			this.migrationTimer = null;
		}
		if (this.archive != null) {
			this.migrationBase = this.archive.size();
			for (final Participant p : new ArrayList<Participant>(this.participants.values())) {
				if (p.conn != null && this.state == LanProtocol.STATE_IN_GAME && p.holdsThrough >= this.migrationBase) {
					// It did not hand over the turns it says it has. They are nobody's now: it comes back and starts over.
					p.sawHost = false;
					p.conn.close("turns not handed over");
				}
			}
		}
		if (this.state == LanProtocol.STATE_LOBBY) {
			for (final Participant p : new ArrayList<Participant>(this.participants.values())) {
				if (p.conn == null) {
					removeFromLobby(p);
				}
			}
			this.rev++;
			broadcast(new LanMessages.HostChanged(this.ownerId, 0));
			broadcast(new LanMessages.CountdownCancel());
			broadcastLobby();
			lookForOtherHost();
			return;
		}
		final Participant gone = this.participants.get(this.previousHost);
		// back already, with its program started again, it plays on like the others
		if (gone != null && gone.conn == null
				&& (gone.state == LanProtocol.PRESENCE_PLAYING || gone.state == LanProtocol.PRESENCE_REJOINING)) {
			setPresence(gone, LanProtocol.PRESENCE_ABSENT);
		}
		for (final Participant p : this.participants.values()) {
			if (p.conn == null && p.state == LanProtocol.PRESENCE_PLAYING && p.absentTimer == null) {
				startAbsentTimer(p);
			}
			else if (p.conn == null && p.state == LanProtocol.PRESENCE_REJOINING) {
				// it was coming back to the old host and did not come to this one: as when its link breaks meanwhile
				setPresence(p, LanProtocol.PRESENCE_ABSENT);
			}
		}
		final List<Object[]> held = new ArrayList<Object[]>(this.heldCommands);
		this.heldCommands.clear();
		for (final Object[] h : held) {
			final Participant p = (Participant) h[0];
			if (p.conn == null) {
				continue;
			}
			try {
				onCommand(p, p.conn, (LanMessages.Cmd) h[1]);
			}
			catch (final LanProtocolException e) {
				p.conn.close("protocol violation: " + e.getMessage());
			}
		}
		broadcast(new LanMessages.HostChanged(this.ownerId, this.archive.size()));
		for (final Participant p : this.participants.values()) {
			if (p.conn != null) {
				p.conn.whenHandled(() -> p.knowsHost = true);
			}
		}
		lookForOtherHost();
		if (this.state == LanProtocol.STATE_IN_GAME) {
			this.nextTurnDue = LanLoop.nowMs() + this.config.turnIntervalMs;
			scheduleTurn();
		}
		else if (this.state == LanProtocol.STATE_LOADING) {
			startLoadTimer();
			maybeGo();
		}
		updateAnnouncement();
	}

	// -------------------------------------------------------------- two hosts of one game

	/**
	 * A network that falls into two parts for long leaves a host in each, and both games go on. While a participant is
	 * out of reach it is asked now and then whether it has a host of its own; the two of them then agree which of the
	 * games goes on (see {@link #onOtherHost}), and the players of the other one come over.
	 */
	private void lookForOtherHost() {
		if (this.otherHostTimer != null || this.retired) {
			return;
		}
		this.otherHostTimer = this.loop.schedule(this.loop.timings().hostGoneMs, new Runnable() {
			private int last = -1;
			private boolean askedElsewhere;

			@Override
			public void run() {
				LanHost.this.otherHostTimer = null;
				if (LanHost.this.retired || LanHost.this.state == LanProtocol.STATE_ENDED) {
					return;
				}
				final TreeMap<Integer, InetSocketAddress> outOfReach = outOfReach();
				if (outOfReach.isEmpty()) {
					return;
				}
				if ((LanHost.this.state == LanProtocol.STATE_IN_GAME || LanHost.this.state == LanProtocol.STATE_LOBBY)
						&& !LanHost.this.migrating && LanHost.this.askedForHost == LanProtocol.NO_PARTICIPANT) {
					// by turns with the known addresses: the one announced may be out of this host's reach
					this.askedElsewhere = !this.askedElsewhere && LanHost.this.seenElsewhere != null && LanLoop.nowMs()
							- LanHost.this.seenElsewhereAt <= LanHost.this.loop.timings().gameExpiryMs;
					if (!this.askedElsewhere) {
						final Integer next = outOfReach.higherKey(this.last);
						this.last = next == null ? outOfReach.firstKey() : next;
					}
					LanHost.this.askedForHost = this.askedElsewhere ? outOfReach.firstKey() : this.last;
					askOtherHost(this.askedElsewhere ? LanHost.this.seenElsewhere : outOfReach.get(this.last), true);
				}
				LanHost.this.otherHostTimer = LanHost.this.loop.schedule(LanHost.this.loop.timings().hostGoneMs, this);
			}
		});
	}

	/** Where those listen who belong to the game or the lobby and are not connected. */
	private TreeMap<Integer, InetSocketAddress> outOfReach() {
		final TreeMap<Integer, InetSocketAddress> found = new TreeMap<Integer, InetSocketAddress>();
		if (this.state == LanProtocol.STATE_LOBBY) {
			for (final Map.Entry<Integer, Away> e : this.away.entrySet()) {
				final Away a = e.getValue();
				if (a.listenPort != 0 && !a.address.isEmpty()) {
					found.put(e.getKey(), new InetSocketAddress(a.address, a.listenPort));
				}
			}
			return found;
		}
		for (final Participant p : this.participants.values()) {
			if (p.conn == null && p.state != LanProtocol.PRESENCE_LEFT && p.listenPort != 0 && p.id != this.ownerId
					&& p.address != null && !p.address.isEmpty()) {
				found.put(p.id, new InetSocketAddress(p.address, p.listenPort));
			}
		}
		return found;
	}

	/** The number of turns the game had when this host took it over; those before are the same in every part of it. */
	private int ownTurnsFrom() {
		return this.previousHost == LanProtocol.NO_PARTICIPANT ? Integer.MAX_VALUE
				: this.migrationBase == Integer.MAX_VALUE ? 0 : this.migrationBase;
	}

	private void otherHostAsked() {
		this.askedForHost = LanProtocol.NO_PARTICIPANT;
		this.otherHostConn = null;
		this.otherLobby = null;
	}

	/**
	 * Says there who plays with this host; whoever listens is a host of this game, or a player who names its host
	 * ({@code follow}), or closes.
	 */
	private void askOtherHost(final InetSocketAddress address, final boolean follow) {
		final int asked = this.askedForHost;
		final boolean lobby = this.state == LanProtocol.STATE_LOBBY;
		this.loop.connect(address, this.loop.timings().hostProbeMs, new LanLoop.ConnectCallback() {
			@Override
			public void onFailed(final IOException error) {
				if (LanHost.this.askedForHost == asked && LanHost.this.otherHostConn == null) {
					otherHostAsked();
					if (lobby && follow && LanLoop.refused(error) && address.equals(outOfReach().get(asked))) {
						// The machine is there and the lobby is closed on it: that player has left.
						LanHost.this.away.remove(asked);
					}
				}
			}

			@Override
			public void onConnected(final LanConnection c) {
				final Participant me = LanHost.this.participants.get(LanHost.this.ownerId);
				if (LanHost.this.askedForHost != asked || LanHost.this.otherHostConn != null || LanHost.this.retired
						|| me == null || me.token == null || lobby != (LanHost.this.state == LanProtocol.STATE_LOBBY)) {
					if (LanHost.this.askedForHost == asked && LanHost.this.otherHostConn == null) {
						otherHostAsked();
					}
					c.close("not needed");
					return;
				}
				LanHost.this.otherHostConn = c;
				LanHost.this.toldOf.clear();
				final LanLoop.Timer timer = LanHost.this.loop.schedule(LanHost.this.loop.timings().hostProbeMs,
						new Runnable() {
							@Override
							public void run() {
								c.close("no other host answers");
							}
						});
				c.setListener(new LanConnection.Listener() {
					@Override
					public void onMessage(final LanConnection connection, final LanMessage m) {
						if (LanHost.this.otherHostConn != c) {
							return;
						}
						if (lobby != (LanHost.this.state == LanProtocol.STATE_LOBBY)) {
							c.close("the game has started");
							return;
						}
						onOtherHostAnswers(c, address, m, follow);
					}

					@Override
					public void onClosed(final LanConnection connection, final String reason) {
						timer.cancel();
						if (LanHost.this.otherHostConn == c) {
							otherHostAsked();
						}
					}
				});
				c.send(new LanMessages.HostChanged(me.id, ownTurnsFrom()));
				if (lobby) {
					c.send(welcomeFor(me));
				}
				else {
					for (final Participant p : LanHost.this.participants.values()) {
						c.send(new LanMessages.Presence(p.id, p.conn != null || p.state == LanProtocol.PRESENCE_LEFT
								? p.state : LanProtocol.PRESENCE_ABSENT));
					}
				}
				c.send(new LanMessages.MigrateHello(me.id, me.token, LanHost.this.nextTurn - 1,
						LanHost.this.nextTurn - 1, new ArrayList<CmdEntry>(), LanHost.this.server.port()));
			}
		});
	}

	private void onOtherHostAnswers(final LanConnection c, final InetSocketAddress address, final LanMessage m,
			final boolean follow) {
		if (m instanceof LanMessages.Redirect) {
			final LanMessages.Redirect r = (LanMessages.Redirect) m;
			otherHostAsked();
			c.close("answered");
			if (r.port == 0) {
				giveWay(address);
			}
			else if (follow) {
				this.askedForHost = this.ownerId;
				askOtherHost(new InetSocketAddress(r.host, r.port), false);
			}
		}
		else if (m instanceof LanMessages.Presence) {
			this.toldOf.add(((LanMessages.Presence) m).participant);
		}
		else if (m instanceof LanMessages.Welcome && ((LanMessages.Welcome) m).gameId == this.gameId) {
			this.otherLobby = ((LanMessages.Welcome) m).lobby;
		}
		else if (m instanceof LanMessages.HostChanged && ((LanMessages.HostChanged) m).newHost == this.ownerId) {
			// The other one gives way once it hears that this one knows of its players.
			if (this.state == LanProtocol.STATE_LOBBY) {
				if (this.otherLobby == null) {
					c.close("no other lobby");
					return;
				}
				remember(this.otherLobby, this.otherLobby.ownerId, address);
			}
			else {
				playedApart(this.toldOf, ((LanMessages.HostChanged) m).firstTurn);
			}
			c.send(m);
			c.closeAfterFlush("answered");
		}
		else if (m instanceof LanMessages.Resync && ((LanMessages.Resync) m).kind == LanProtocol.RESYNC_GIVE_UP) {
			c.close("answered");
			dropGame();
		}
		else {
			c.close("no other host");
		}
	}

	/**
	 * Another host of this game, with the players {@code presence} says are with it. The game of the greater number of
	 * players goes on; of two equal ones that of the host that did not take it over, else of the first participant.
	 * Where the players of one part have already been taken out of the other, or that is over, it has been decided
	 * without them: their game ends, so that it does not end a second time with another result. Fewer players do not
	 * decide it for more, though: then it is the part that is over which is dropped.
	 */
	private void onOtherHost(final LanConnection c, final LanMessages.MigrateHello hello,
			final LanMessages.HostChanged from, final Map<Integer, Integer> presence) {
		final Participant other = this.participants.get(hello.participantId);
		if (other == null || other.id == this.ownerId || other.conn != null || this.setup == null || this.migrating
				|| (other.token == null && other.tokenHash == null) || !tokenMatches(other, hello.token)) {
			c.close("no part of this game");
			return;
		}
		if (askedThere(c, hello)) {
			return;
		}
		int here = 0;
		int hereGone = 0;
		int there = 0;
		int thereGone = 0;
		for (final Participant p : this.participants.values()) {
			if (p.role != LanProtocol.ROLE_PLAYER) {
				continue;
			}
			final Integer its = presence.get(p.id);
			if (p.conn != null
					&& (p.state == LanProtocol.PRESENCE_PLAYING || p.state == LanProtocol.PRESENCE_REJOINING)) {
				here++;
				hereGone += its != null && its == LanProtocol.PRESENCE_LEFT ? 1 : 0;
			}
			else if (its != null && (its == LanProtocol.PRESENCE_PLAYING || its == LanProtocol.PRESENCE_REJOINING)) {
				there++;
				thereGone += p.state == LanProtocol.PRESENCE_LEFT ? 1 : 0;
			}
			else if (this.state == LanProtocol.STATE_ENDED && its != null && its == LanProtocol.PRESENCE_ABSENT) {
				// played this part to its end and has left it since
				here++;
			}
		}
		final boolean overHere = this.state == LanProtocol.STATE_ENDED || (there > 0 && thereGone == there);
		final boolean overThere = here > 0 && hereGone == here;
		if (overHere || overThere) {
			if (overHere ? there <= here : there < here) {
				c.send(new LanMessages.Resync(LanProtocol.RESYNC_GIVE_UP, -1));
				c.closeAfterFlush("the game is over");
				return;
			}
			c.close("the game is over");
			if (this.state != LanProtocol.STATE_ENDED) {
				dropGame();
			}
			return;
		}
		final boolean stays = this.state == LanProtocol.STATE_IN_GAME && (here != there ? here > there
				: ownTurnsFrom() == Integer.MAX_VALUE
						|| (from.firstTurn != Integer.MAX_VALUE && !before(hello)));
		if (stays) {
			final Set<Integer> its = new HashSet<Integer>();
			for (final Map.Entry<Integer, Integer> e : presence.entrySet()) {
				if (e.getValue() == LanProtocol.PRESENCE_PLAYING || e.getValue() == LanProtocol.PRESENCE_REJOINING) {
					its.add(e.getKey());
				}
			}
			playedApart(its, from.firstTurn);
			c.send(new LanMessages.Redirect("0.0.0.0", 0));
			c.closeAfterFlush("this game goes on");
			return;
		}
		giveWayOnceKnown(c, hello);
		for (final Participant p : this.participants.values()) {
			if (p.conn != null) {
				c.send(new LanMessages.Presence(p.id, p.state));
			}
		}
		c.send(new LanMessages.HostChanged(other.id, ownTurnsFrom()));
	}

	/** Both hosts ask each other: one answer has to do, or each could give way to the other. */
	private boolean askedThere(final LanConnection c, final LanMessages.MigrateHello hello) {
		if (this.askedForHost == LanProtocol.NO_PARTICIPANT) {
			return false;
		}
		if (before(hello)) {
			c.close("asked there");
			return true;
		}
		final LanConnection own = this.otherHostConn;
		otherHostAsked();
		if (own != null) {
			own.close("asked here");
		}
		return false;
	}

	/** An order of two hosts both see alike: by their numbers, which in two parts of a lobby can be the same. */
	private boolean before(final LanMessages.MigrateHello other) {
		if (other.participantId != this.ownerId) {
			return other.participantId < this.ownerId;
		}
		final byte[] own = this.participants.get(this.ownerId).token;
		for (int i = 0; i < own.length; i++) {
			if (own[i] != other.token[i]) {
				return (other.token[i] & 0xFF) < (own[i] & 0xFF);
			}
		}
		return false;
	}

	/** This host's players go over as soon as the other host says that it knows of them. */
	private void giveWayOnceKnown(final LanConnection c, final LanMessages.MigrateHello hello) {
		final InetSocketAddress address = new InetSocketAddress(c.remoteAddress().getAddress(), hello.listenPort);
		final int then = this.state;
		c.setListener(new LanConnection.Listener() {
			@Override
			public void onMessage(final LanConnection connection, final LanMessage m) {
				if (m instanceof LanMessages.HostChanged && !LanHost.this.retired && LanHost.this.state == then) {
					c.close("the other game goes on");
					giveWay(address);
				}
			}

			@Override
			public void onClosed(final LanConnection connection, final String reason) {
				LanHost.this.connections.remove(c);
			}
		});
	}

	/**
	 * Another host of this lobby: a network that fell into two before the start left one in each part. The lobby of the
	 * greater number of people goes on; of two equal ones that of the host that did not take it over. Those of the other
	 * one come over with their seats ({@link #comeBack}).
	 */
	private void onOtherLobby(final LanConnection c, final LanMessages.MigrateHello hello,
			final LanMessages.HostChanged from, final LanMessages.Welcome its) {
		final Participant me = this.participants.get(this.ownerId);
		if (this.state != LanProtocol.STATE_LOBBY || this.migrating || this.retired || its.gameId != this.gameId
				|| me == null || me.token == null || RejoinKey.tokenEquals(me.token, hello.token)) {
			c.close("no part of this lobby");
			return;
		}
		if (askedThere(c, hello)) {
			return;
		}
		int here = 0;
		for (final Participant p : this.participants.values()) {
			here += p.conn != null ? 1 : 0;
		}
		int there = its.lobby.observers.size();
		for (final SlotInfo s : its.lobby.slots) {
			there += s.kind == LanProtocol.SLOT_HUMAN ? 1 : 0;
		}
		final boolean stays = here != there ? here > there
				: ownTurnsFrom() == Integer.MAX_VALUE || (from.firstTurn != Integer.MAX_VALUE && !before(hello));
		if (stays) {
			remember(its.lobby, its.lobby.ownerId,
					new InetSocketAddress(c.remoteAddress().getAddress(), hello.listenPort));
			c.send(new LanMessages.Redirect("0.0.0.0", 0));
			c.closeAfterFlush("this lobby goes on");
			return;
		}
		giveWayOnceKnown(c, hello);
		c.send(welcomeFor(me));
		c.send(new LanMessages.HostChanged(hello.participantId, ownTurnsFrom()));
	}

	/** Those of a lobby may come to this one, with their seats; its host names only itself by another address. */
	private void remember(final LanMessages.LobbyState lobby, final int host, final InetSocketAddress hostAddress) {
		for (final SlotInfo s : lobby.slots) {
			if (s.kind == LanProtocol.SLOT_HUMAN) {
				final Away a = new Away();
				a.name = s.name;
				a.role = LanProtocol.ROLE_PLAYER;
				a.controlScheme = s.controlScheme;
				a.seat = s.copy();
				this.away.put(s.participantId, a);
			}
		}
		for (final LanData.ObserverInfo o : lobby.observers) {
			final Away a = new Away();
			a.name = o.name;
			a.role = o.role;
			a.controlScheme = o.controlScheme;
			this.away.put(o.participantId, a);
		}
		for (final Map.Entry<Integer, Away> e : this.away.entrySet()) {
			if (e.getValue().portrait == null) {
				e.getValue().portrait = lobby.portraits.getOrDefault(e.getKey(), "");
			}
		}
		for (final LanData.MemberInfo m : lobby.members) {
			final Away a = this.away.get(m.participantId);
			if (a != null) {
				a.address = m.address;
				a.listenPort = m.listenPort;
			}
		}
		final Away a = this.away.get(host);
		if (a != null && hostAddress != null) {
			a.address = hostAddress.getAddress().getHostAddress();
			a.listenPort = hostAddress.getPort();
		}
		for (final Participant p : this.participants.values()) {
			// The other host has not noticed yet that this one came here.
			final Away own = p.conn == null ? null : this.away.get(p.id);
			if (own != null && own.listenPort == p.listenPort && own.address.equals(p.address)) {
				this.away.remove(p.id);
			}
		}
		lookForOtherHost();
	}

	/** The link of somebody in the lobby broke: the seat is free for others, and is given back if it still is then. */
	private void remember(final Participant p) {
		final Away a = new Away();
		a.token = p.token;
		a.name = p.name;
		a.portrait = p.portrait;
		a.role = p.role;
		a.controlScheme = p.controlScheme;
		a.address = p.address;
		a.listenPort = p.listenPort;
		a.seat = p.slot == LanProtocol.NO_SLOT ? null : this.slots.get(p.slot).copy();
		this.away.put(p.id, a);
		lookForOtherHost();
	}

	/** Whether a link ended without either side having ended it. */
	private static boolean broke(final String reason) {
		return reason.equals("timeout") || reason.equals("closed by peer") || reason.startsWith("io error")
				|| reason.startsWith("write failed");
	}

	/** Somebody who was in this lobby, or in its other part, gets the seat and the choices it had, not the mark. */
	private void comeBack(final LanConnection c, final Handler h, final int was, final Away a, final byte[] token,
			final String address, final int listenPort) {
		if (this.kickedAddresses.contains(address)) {
			reject(c, new LanMessages.Reject(LanProtocol.REJECT_KICKED, "You were kicked from the game"));
			return;
		}
		SlotInfo seat = null;
		if (a.role == LanProtocol.ROLE_PLAYER) {
			seat = a.seat.index < this.slots.size() && this.slots.get(a.seat.index).kind == LanProtocol.SLOT_OPEN
					? this.slots.get(a.seat.index) : openSeat();
		}
		final boolean room = a.role == LanProtocol.ROLE_PLAYER ? seat != null
				: observerRoleAllowed(a.role) && watchSlotFree()
						&& this.participants.size() + openSlots() < LanProtocol.MAX_PARTICIPANTS;
		if (!room || this.participants.size() >= LanProtocol.MAX_PARTICIPANTS) {
			reject(c, new LanMessages.Reject(LanProtocol.REJECT_FULL, "Game is full"));
			return;
		}
		this.away.remove(was);
		final Participant p = new Participant();
		p.id = this.participants.containsKey(was) ? newParticipantId() : was;
		this.nextId = Math.max(this.nextId, p.id + 1);
		p.token = token.clone();
		p.name = a.name;
		p.portrait = a.portrait;
		p.role = a.role;
		p.controlScheme = a.controlScheme;
		p.listenPort = a.listenPort;
		this.participants.put(p.id, p);
		if (seat != null) {
			seat.kind = LanProtocol.SLOT_HUMAN;
			seat.participantId = p.id;
			p.slot = seat.index;
			final MapSeats seats = this.config.seats;
			final int team = seat.index == a.seat.index || seats == null ? a.seat.team
					: seats.teamOf(seat.index, a.seat.team);
			applySetup(seat, a.seat.race, team, a.seat.color, a.seat.handicap);
		}
		bind(c, h, p, address, listenPort);
		this.rev++;
		c.send(welcomeFor(p));
		c.send(new LanMessages.HostChanged(this.ownerId, 0));
		broadcastLobby();
	}

	/** These come over from the other part of the game, whose host took it over ({@code from}), or this one did. */
	private void playedApart(final Set<Integer> players, final int from) {
		for (final Participant p : this.participants.values()) {
			if (players.contains(p.id) || p.conn == null) {
				p.apartFrom = Math.min(ownTurnsFrom(), from);
			}
		}
	}

	/** This host's players go to the other host of the game, whose turns are the game's from now on. */
	private void giveWay(final InetSocketAddress address) {
		this.wentTo = address;
		LanLog.info("the game goes on at another host, " + this.ownerId + " gives way");
		broadcast(new LanMessages.Redirect(address.getAddress().getHostAddress(), address.getPort()));
		stopHosting("the game goes on at another host");
	}

	/** The other part of the game is over: there is nothing left to play for in this one, and it gets no result. */
	private void dropGame() {
		LanLog.info("the game is over at another host, " + this.ownerId + " drops it");
		broadcast(new LanMessages.Resync(LanProtocol.RESYNC_GIVE_UP, -1));
		stopHosting("the game is over");
	}

	private void stopHosting(final String reason) {
		this.retired = true;
		for (final Participant p : this.participants.values()) {
			p.conn = null;
		}
		cancelTimers();
		if (this.server != null && !this.borrowedServer) {
			this.server.close();
		}
		this.server = null;
		for (final LanConnection c : new ArrayList<LanConnection>(this.connections)) {
			c.closeAfterFlush(reason);
		}
		this.maps.cancelAll();
		if (this.discovery != null) {
			// The other host announces the same game.
			this.discovery.stopAnnouncing();
			this.discovery = null;
		}
		setState(LanProtocol.STATE_ENDED);
		this.gaveWay = true;
		final Runnable gaveWay = this.onGaveWay;
		if (gaveWay != null) {
			gaveWay.run();
		}
	}

	/** Runs on the loop thread when this host has left the game to another one: whoever made it is a guest again. */
	public void setOnGaveWay(final Runnable onGaveWay) {
		this.onGaveWay = onGaveWay;
	}

	/** Where the game goes on that this host has left to another one, null when it goes on nowhere. */
	public InetSocketAddress wentTo() {
		return this.wentTo;
	}

	/** Whether this host has left its game to another host of the same game, and hosts nothing any more. */
	public boolean hasGivenWay() {
		return this.gaveWay;
	}

	/** How many turns were handed to this host by participants that had them (a host that took the game over). */
	public int filledTurns() {
		return query(new Callable<Integer>() {
			@Override
			public Integer call() {
				return LanHost.this.filled;
			}
		});
	}

	public int ownerId() {
		return query(new Callable<Integer>() {
			@Override
			public Integer call() {
				return LanHost.this.ownerId;
			}
		});
	}

	/**
	 * The host's own player is done and the game goes on without it: its leaving goes into a turn that everybody gets,
	 * then the connections are closed, which is what sends the others to the next host. {@code done} runs after that,
	 * on the loop thread.
	 */
	public void retire(final Runnable done) {
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				final Participant me = LanHost.this.participants.get(LanHost.this.ownerId);
				if (me != null && LanHost.this.state == LanProtocol.STATE_IN_GAME
						&& me.state != LanProtocol.PRESENCE_LEFT) {
					setPresence(me, LanProtocol.PRESENCE_LEFT);
				}
				retireWhenSent(done, LanLoop.nowMs() + 1500);
			}
		});
	}

	private void retireWhenSent(final Runnable done, final long deadline) {
		boolean busy = !this.pendingPresence.isEmpty() && this.state == LanProtocol.STATE_IN_GAME;
		for (final LanConnection c : this.connections) {
			if (c.pendingBytes() > 0) {
				busy = true;
			}
		}
		if (busy && LanLoop.nowMs() < deadline) {
			this.loop.schedule(10, new Runnable() {
				@Override
				public void run() {
					retireWhenSent(done, deadline);
				}
			});
			return;
		}
		// nobody may come back to a host that has left: the others go to the next one
		this.retired = true;
		if (this.server != null) {
			this.server.close();
			this.server = null;
		}
		for (final LanConnection c : new ArrayList<LanConnection>(this.connections)) {
			c.closeAfterFlush("host left");
		}
		this.loop.schedule(200, done);
	}

	// ------------------------------------------------------------- connections

	private void accepted(final LanConnection c) {
		if (this.retired) {
			c.close("host left");
			return;
		}
		if (this.connections.size() >= LanProtocol.MAX_CONNECTIONS && !makeRoom()) {
			reject(c, new LanMessages.Reject(LanProtocol.REJECT_FULL, "Too many connections"));
			return;
		}
		this.connections.add(c);
		this.unknown.add(c);
		final Handler h = new Handler();
		c.setListener(h);
		h.helloTimer = this.loop.schedule(this.loop.timings().helloTimeoutMs, new Runnable() {
			@Override
			public void run() {
				if (h.participant == null) {
					c.close("hello timeout");
				}
			}
		});
	}

	/**
	 * Closes the oldest connection that has not said who it is, of the address that has most of them: a client says so
	 * at once, so whoever opens connections and keeps quiet makes room for the next one.
	 */
	private boolean makeRoom() {
		final LanConnection oldest = LanConnection.oldestOfTheMost(this.unknown);
		if (oldest == null) {
			return false;
		}
		oldest.close("too many connections");
		return true;
	}

	private static String addressOf(final LanConnection c) {
		return c.remoteAddress() == null ? "" : c.remoteAddress().getAddress().getHostAddress();
	}

	private void reject(final LanConnection c, final LanMessages.Reject r) {
		final String commit = this.config.buildCommit;
		r.hostVersion = (r.reason == LanProtocol.REJECT_VERSION) && (commit != null) && !commit.isEmpty()
				? this.config.engineVersion + " (" + commit + ")"
				: this.config.engineVersion;
		c.send(r);
		c.closeAfterFlush("rejected");
	}

	private void onHello(final LanConnection c, final Handler h, final LanMessages.Hello hello) {
		if (hello.protocolVersion != LanProtocol.PROTOCOL_VERSION) {
			reject(c, new LanMessages.Reject(LanProtocol.REJECT_VERSION, "Different protocol version"));
			return;
		}
		if (!hello.engineVersion.equals(this.config.engineVersion)
				|| !hello.buildCommit.equals(this.config.buildCommit)) {
			reject(c, new LanMessages.Reject(LanProtocol.REJECT_VERSION, "Different version"));
			return;
		}
		if (hello.dataChecksum != this.config.dataChecksum) {
			reject(c, new LanMessages.Reject(LanProtocol.REJECT_DATA, "Different game data"));
			return;
		}
		if (hello.playerName.trim().isEmpty()) {
			reject(c, new LanMessages.Reject(LanProtocol.REJECT_BAD_NAME, "Invalid name"));
			return;
		}
		final String address = addressOf(c);
		if (hello.rejoin != null) {
			onRejoinHello(c, h, hello, address);
			return;
		}
		if (this.kickedAddresses.contains(address)) {
			reject(c, new LanMessages.Reject(LanProtocol.REJECT_KICKED, "You were kicked from the game"));
			return;
		}
		if (this.state != LanProtocol.STATE_LOBBY) {
			reject(c, new LanMessages.Reject(LanProtocol.REJECT_STARTED, "Game has started"));
			return;
		}
		if (this.participants.size() >= LanProtocol.MAX_PARTICIPANTS) {
			reject(c, new LanMessages.Reject(LanProtocol.REJECT_FULL, "Game is full"));
			return;
		}
		int role = hello.wantedRole;
		SlotInfo free = null;
		if (role == LanProtocol.ROLE_PLAYER) {
			free = openSeat();
			if (free == null) {
				reject(c, new LanMessages.Reject(LanProtocol.REJECT_FULL, "Game is full"));
				return;
			}
		}
		else if (!observerRoleAllowed(role)) {
			reject(c, new LanMessages.Reject(LanProtocol.REJECT_FULL, "Observers not allowed"));
			return;
		}
		else if (this.participants.size() + openSlots() >= LanProtocol.MAX_PARTICIPANTS || !watchSlotFree()) {
			// the open seats stay for the players, and a watcher needs a seat of the game's players that is not taken
			reject(c, new LanMessages.Reject(LanProtocol.REJECT_FULL, "Game is full"));
			return;
		}
		final Participant p = new Participant();
		p.id = newParticipantId();
		p.token = new byte[LanProtocol.TOKEN_BYTES];
		this.config.random.nextBytes(p.token);
		p.name = hello.playerName;
		p.portrait = hello.portrait;
		p.role = role;
		p.controlScheme = hello.controlScheme;
		p.address = address;
		p.listenPort = hello.listenPort;
		p.conn = c;
		h.participant = p;
		c.attachment = p;
		this.unknown.remove(c);
		this.participants.put(p.id, p);
		if (free != null) {
			free.kind = LanProtocol.SLOT_HUMAN;
			free.participantId = p.id;
			free.color = colorFree(free.color, free);
			p.slot = free.index;
		}
		if (this.ownerId == LanProtocol.NO_PARTICIPANT) {
			this.ownerId = p.id;
		}
		this.rev++;
		final LanMessages.Welcome w = new LanMessages.Welcome();
		w.participantId = p.id;
		w.slotToken = p.token.clone();
		w.gameId = this.gameId;
		w.ownerId = this.ownerId;
		w.gameState = this.state;
		w.lobby = lobbyState();
		c.send(w);
		broadcastLobby();
	}

	/** The game watches from a player seat no one has: there is one unless every seat of the largest game is taken. */
	private boolean watchSlotFree() {
		if (this.slots.size() < LanProtocol.MAX_SLOTS) {
			return true;
		}
		for (final SlotInfo s : this.slots) {
			if (s.kind == LanProtocol.SLOT_OPEN || s.kind == LanProtocol.SLOT_CLOSED) {
				return true;
			}
		}
		return false;
	}

	private int openSlots() {
		int open = 0;
		for (final SlotInfo s : this.slots) {
			if (s.kind == LanProtocol.SLOT_OPEN) {
				open++;
			}
		}
		return open;
	}

	/** The next number, or, when a long lobby has used up those the messages can hold, the lowest one free. */
	private int newParticipantId() {
		if (this.nextId < 250) {
			return this.nextId++;
		}
		for (int id = 0; id < 250; id++) {
			if (!this.participants.containsKey(id)) {
				return id;
			}
		}
		throw new IllegalStateException("no participant number is free");
	}

	private boolean observerRoleAllowed(final int role) {
		final int mode = this.config.options.observers;
		return (role == LanProtocol.ROLE_OBSERVER && mode >= LanProtocol.OBSERVERS_OBSERVERS)
				|| (role == LanProtocol.ROLE_REFEREE && mode >= LanProtocol.OBSERVERS_REFEREES);
	}

	private static boolean tokenMatches(final Participant p, final byte[] token) {
		if (p.token != null) {
			return RejoinKey.tokenEquals(p.token, token);
		}
		if (p.tokenHash != null && java.security.MessageDigest.isEqual(RejoinKey.hash(token), p.tokenHash)) {
			p.token = token.clone();
			return true;
		}
		return false;
	}

	private void onRejoinHello(final LanConnection c, final Handler h, final LanMessages.Hello hello,
			final String address) {
		if (this.state != LanProtocol.STATE_LOADING && this.state != LanProtocol.STATE_IN_GAME) {
			reject(c, new LanMessages.Reject(LanProtocol.REJECT_BAD_HELLO, "No game to rejoin"));
			return;
		}
		Participant found = null;
		if (hello.rejoin.gameId == this.gameId) {
			for (final Participant p : this.participants.values()) {
				if (tokenMatches(p, hello.rejoin.token)) {
					found = p;
				}
			}
		}
		if (found == null || found.state == LanProtocol.PRESENCE_LEFT) {
			reject(c, new LanMessages.Reject(LanProtocol.REJECT_BAD_HELLO, "Unknown rejoin key"));
			return;
		}
		if (!found.comingBack.take()) {
			c.close("comes back too often");
			return;
		}
		resumeInGame(c, h, found, address, hello.listenPort, hello.controlScheme, hello.rejoin.haveTurns,
				hello.rejoin.doneTurn, hello.rejoin.digest, true);
	}

	/**
	 * A participant of a game (or of a lobby, for a host that took it over) comes to this host without a HELLO: it was
	 * playing with the host that is gone, or is being moved to this one. Only the participants the lobby or the start
	 * named can; a token this host never saw is taken on the first time it is shown, or checked against the hash the
	 * start carried.
	 */
	private void onMigrateHello(final LanConnection c, final Handler h, final LanMessages.MigrateHello m) {
		final Participant p = this.participants.get(m.participantId);
		final String address = addressOf(c);
		final boolean checkable = p != null && (p.token != null || p.tokenHash != null);
		if (this.state == LanProtocol.STATE_LOBBY && (p == null || (checkable && !tokenMatches(p, m.token)))) {
			final Away a = this.away.get(m.participantId);
			if (a != null && (a.token == null || RejoinKey.tokenEquals(a.token, m.token))) {
				comeBack(c, h, m.participantId, a, m.token, address, m.listenPort);
				return;
			}
		}
		if (p == null || this.state == LanProtocol.STATE_ENDED
				|| (checkable ? !tokenMatches(p, m.token) : this.state != LanProtocol.STATE_LOBBY)) {
			reject(c, new LanMessages.Reject(LanProtocol.REJECT_BAD_HELLO, "Unknown participant"));
			return;
		}
		if (p.token == null) {
			p.token = m.token.clone();
		}
		if (this.state == LanProtocol.STATE_LOBBY) {
			resumeInLobby(c, h, p, address, m.listenPort);
			return;
		}
		if (p.state == LanProtocol.PRESENCE_LEFT) {
			reject(c, new LanMessages.Reject(LanProtocol.REJECT_BAD_HELLO, "Unknown participant"));
			return;
		}
		if (!p.comingBack.take()) {
			c.close("comes back too often");
			return;
		}
		resumeInGame(c, h, p, address, m.listenPort, p.controlScheme, Math.min(m.lastTurn, Integer.MAX_VALUE - 1) + 1,
				m.doneTurn, m.digest, false);
	}

	/** Gives the participant this connection, closing the one it had. */
	private void bind(final LanConnection c, final Handler h, final Participant p, final String address,
			final int listenPort) {
		if (p.conn != null) {
			p.conn.attachment = null;
			this.maps.cancel(p.id);
			final LanConnection old = p.conn;
			p.conn = null;
			old.close("replaced by new connection");
		}
		stopStream(p);
		if (p.absentTimer != null) {
			p.absentTimer.cancel();
			p.absentTimer = null;
		}
		p.conn = c;
		p.awaitAck = false;
		p.address = address;
		if (listenPort != 0) {
			p.listenPort = listenPort;
		}
		p.sawHost = true;
		p.loadPercent = -1;
		// what was held of the old link comes again over this one
		this.heldCommands.removeIf(held -> held[0] == p);
		h.participant = p;
		c.attachment = p;
		this.unknown.remove(c);
	}

	private LanMessages.Welcome welcomeFor(final Participant p) {
		final LanMessages.Welcome w = new LanMessages.Welcome();
		w.participantId = p.id;
		w.slotToken = p.token.clone();
		w.gameId = this.gameId;
		w.ownerId = this.ownerId;
		w.gameState = this.state;
		w.lobby = lobbyState();
		return w;
	}

	private void resumeInLobby(final LanConnection c, final Handler h, final Participant p, final String address,
			final int listenPort) {
		bind(c, h, p, address, listenPort);
		this.away.remove(p.id);
		c.send(welcomeFor(p));
		p.connectedSinceTakeover = true;
		if (this.migrating) {
			maybeFinishTakeover();
		}
		else {
			this.rev++;
			broadcastLobby();
		}
	}

	/**
	 * @param startedAgain it comes with the key it kept and not from the old host, so that it may know nothing of the
	 *                     start: its program may be a new one
	 */
	private void resumeInGame(final LanConnection c, final Handler h, final Participant p, final String address,
			final int listenPort, final int controlScheme, final int requestedHave, final int done,
			final long digest, final boolean startedAgain) {
		final boolean loading = this.state == LanProtocol.STATE_LOADING;
		// Turns beyond this host's own that a participant holds are the old host's, unless they were handed over
		// while this host was gathering them: a player that never came meanwhile starts over.
		int haveTurns = requestedHave;
		// Outside of a hand-over this host has made every turn there is: more of them are nobody's.
		// Where the game fell into two only counts for turns that cannot be told by their digest.
		final boolean told = this.state == LanProtocol.STATE_IN_GAME && digest != 0 && haveTurns <= this.archive.size();
		final boolean holdsStrangeTurns = told ? !sameTurns(haveTurns, digest)
				: (!p.sawHost && haveTurns > this.migrationBase) || haveTurns > p.apartFrom
						|| (!this.migrating && this.state == LanProtocol.STATE_IN_GAME
								&& haveTurns > this.archive.size());
		final boolean wasApart = p.apartFrom != Integer.MAX_VALUE;
		if (holdsStrangeTurns) {
			haveTurns = 0;
		}
		final boolean moved = !address.equals(p.address) || (listenPort != 0 && listenPort != p.listenPort);
		// A resync that got lost with the old link is said again, or the player goes on in the game it should drop.
		final boolean unheard = p.awaitAck && p.recovering && haveTurns > 0;
		if (unheard) {
			haveTurns = 0;
		}
		bind(c, h, p, address, listenPort);
		if (moved) {
			tellNewAddress(p);
		}
		p.controlScheme = controlScheme;
		p.holdsThrough = haveTurns - 1;
		p.connectedSinceTakeover = true;
		c.send(welcomeFor(p));
		if (wasApart) {
			c.send(new LanMessages.HostChanged(this.ownerId, this.nextTurn));
			c.whenHandled(() -> p.knowsHost = true);
		}
		else if (this.migrationBase != Integer.MAX_VALUE && !this.migrating && !p.knowsHost) {
			c.send(new LanMessages.HostChanged(this.ownerId, this.migrationBase));
			c.whenHandled(() -> p.knowsHost = true);
		}
		if (unheard && !holdsStrangeTurns && !loading) {
			final boolean differed = p.lastResyncTick >= 0;
			c.send(new LanMessages.Resync(differed ? LanProtocol.RESYNC_DESYNC : LanProtocol.RESYNC_TURNS,
					p.lastResyncTick));
			awaitAck(p);
		}
		if (holdsStrangeTurns && !loading) {
			// Its game has applied turns nobody else has: that game is dropped and the real one played from the start.
			c.send(new LanMessages.Resync(LanProtocol.RESYNC_TURNS, -1));
			awaitAck(p);
			forgetSums(p);
			p.recovering = true;
			if (this.listener != null) {
				this.listener.onResync(p.id, LanProtocol.RESYNC_TURNS, -1);
			}
		}
		if (loading) {
			// nothing to catch up yet: it just loads again
			p.loaded = false;
			p.startedBefore = requestedHave > 0;
			if (this.previousHost == LanProtocol.NO_PARTICIPANT || (startedAgain && requestedHave == 0)) {
				c.send(new LanMessages.Start(currentSetup()));
			}
			maybeFinishTakeover();
			return;
		}
		final int size = this.archive == null ? 0 : this.archive.size();
		final int have = Math.min(haveTurns, size);
		// A link that only broke (the client kept its turns) is a short wait for the others, not an absence; a client
		// that starts over, or was already absent, plays the game from the first turn while the others go on.
		final boolean cold = have == 0 || (p.state != LanProtocol.PRESENCE_PLAYING
				&& p.state != LanProtocol.PRESENCE_REJOINING);
		if (cold) {
			setPresence(p, LanProtocol.PRESENCE_REJOINING);
			p.rejoinStarted = true;
		}
		p.rejoinChecks.clear();
		p.toldOfDifference = false;
		// Only the turns its game has played count: turns it merely holds would let this host run up to the whole
		// sync window ahead of it, and its commands would come that much later for the rest of the game. What it has
		// played beyond this host's turns it already acknowledged to the host it came from.
		p.ackTurn = Math.min(Math.max(have, haveTurns) - 1, done);
		sendCatchUp(p, have);
		for (final LanMessages.Desync d : this.desyncs) {
			c.send(d);
		}
		if (haveTurns > size && this.state == LanProtocol.STATE_IN_GAME) {
			askFill(p);
		}
		maybeFinishTakeover();
	}

	/**
	 * Whether these are the turns of this host's game. A player cut off from the others can have played on alone, which
	 * a host that takes the game over afterwards has not been told; what it holds beyond this host's turns is looked at
	 * when it hands them over ({@link #onFill}).
	 */
	private boolean sameTurns(final int have, final long digest) {
		if (digest == 0 || have > this.archive.size()) {
			return true;
		}
		try {
			return this.archive.digest(have) == digest;
		}
		catch (final LanProtocolException e) {
			LanLog.warn("turn archive unreadable", e);
			return true;
		}
	}

	/** The participant's game is not the one played here: it drops it and plays this one from the first turn. */
	private void startOver(final Participant p) {
		p.recovering = true;
		for (final Object[] held : this.heldCommands) {
			if (held[0] == p) {
				p.lastSeq = Math.max(p.lastSeq, ((LanMessages.Cmd) held[1]).seq);
			}
		}
		this.heldCommands.removeIf(held -> held[0] == p);
		startOver(p, LanProtocol.RESYNC_TURNS, -1);
	}

	private void forgetSums(final Participant p) {
		for (final Map<Integer, LanMessages.Checksum> sums : this.checksums.values()) {
			sums.remove(p.id);
		}
		p.rejoinChecks.clear();
	}

	/** The others would look for this participant where it was at the start, should it be the next host. */
	private void tellNewAddress(final Participant moved) {
		final LanMessages.LobbyState now = lobbyState();
		for (final Participant p : this.participants.values()) {
			if (p != moved && p.conn != null) {
				p.conn.send(now);
			}
		}
	}

	/** REJOIN, then the archived turns from {@code from} in paced, compressed blocks; live turns follow them. */
	private void sendCatchUp(final Participant p, final int from) {
		final int total = this.archive.size();
		p.conn.send(new LanMessages.Rejoin(currentSetup(), from, total, p.lastSeq,
				(int) Math.min(Integer.MAX_VALUE, this.archive.totalSteps())));
		p.streamNext = from;
		p.streamConn = p.conn;
		streamMore(p);
	}

	private void stopStream(final Participant p) {
		p.streamNext = -1;
		p.streamConn = null;
		if (p.streamTimer != null) {
			p.streamTimer.cancel();
			p.streamTimer = null;
		}
	}

	/**
	 * Sends the next blocks while the connection's queue is short, so a long game never piles up in memory and small
	 * messages never wait behind it. The turns made meanwhile are not broadcast to the participant (see
	 * {@link #broadcastTurn}); the last block is cut at the archive's end at that moment, and from then on it is live.
	 */
	private void streamMore(final Participant p) {
		p.streamTimer = null;
		final LanConnection c = p.streamConn;
		if (p.streamNext < 0 || c == null || p.conn != c || !c.isOpen()) {
			stopStream(p);
			return;
		}
		try {
			// What is sent here waits on the link only when the loop comes to it.
			long waiting = c.pendingBytes();
			while (waiting <= LanConnection.DRAIN_LEVEL && p.streamNext < this.archive.size()) {
				final LanMessages.TurnBlock block = this.archive.block(p.streamNext);
				if (block != null) {
					c.send(block);
					waiting += block.packedLength();
					p.streamNext += block.count();
				}
				else {
					final byte[] turn = LanConnection.encode(new LanMessages.Turn(this.archive.get(p.streamNext)));
					c.sendFrame(turn);
					waiting += turn.length;
					p.streamNext++;
				}
			}
		}
		catch (final LanProtocolException e) {
			stopStream(p);
			c.close("archive unreadable");
			return;
		}
		if (p.streamNext >= this.archive.size()) {
			p.streamNext = -1;
			p.streamConn = null;
			return;
		}
		p.streamTimer = this.loop.schedule(c.pendingBytes() <= LanConnection.DRAIN_LEVEL ? 0 : STREAM_RETRY_MS,
				new Runnable() {
					@Override
					public void run() {
						streamMore(p);
					}
				});
	}

	private void onDisconnected(final Participant p, final String reason) {
		p.conn = null;
		stopStream(p);
		this.maps.cancel(p.id);
		p.fillAsked = false;
		this.fillOutstanding.remove(p.id);
		if (this.state == LanProtocol.STATE_LOBBY) {
			if (this.migrating) {
				// still expected: the lobby waits for it until the time for coming is up
				return;
			}
			if (broke(reason)) {
				remember(p);
			}
			removeFromLobby(p);
			return;
		}
		if (p.state == LanProtocol.PRESENCE_LEFT || p.state == LanProtocol.PRESENCE_ABSENT) {
			return;
		}
		if (p.state == LanProtocol.PRESENCE_REJOINING) {
			setPresence(p, LanProtocol.PRESENCE_ABSENT);
			lookForOtherHost();
			return;
		}
		if (putOut(reason)) {
			// It was not the network: nobody waits for it, and it may come back as one who was away.
			setPresence(p, LanProtocol.PRESENCE_ABSENT);
			if (this.state == LanProtocol.STATE_LOADING) {
				maybeGo();
			}
			maybeFinishTakeover();
			return;
		}
		startAbsentTimer(p);
		lookForOtherHost();
		if (this.state == LanProtocol.STATE_LOADING) {
			maybeGo();
		}
		maybeFinishTakeover();
	}

	/** Whether this host ended the link because of what came over it. */
	private static boolean putOut(final String reason) {
		return reason.startsWith("protocol ") || reason.startsWith("unexpected message") || reason.equals("handler failed");
	}

	private void startAbsentTimer(final Participant p) {
		if (p.absentTimer != null) {
			p.absentTimer.cancel();
		}
		p.absentTimer = this.loop.schedule(this.loop.timings().absentAfterMs, new Runnable() {
			@Override
			public void run() {
				if (p.conn == null && p.state == LanProtocol.PRESENCE_PLAYING) {
					setPresence(p, LanProtocol.PRESENCE_ABSENT);
				}
			}
		});
	}

	// ------------------------------------------------------------------- lobby

	private void removeFromLobby(final Participant p) {
		this.participants.remove(p.id);
		freeSlot(p);
		if (this.ownerId == p.id) {
			this.ownerId = nextOwner();
		}
		if (this.countingDown) {
			cancelCountdown();
		}
		this.rev++;
		broadcastLobby();
	}

	/** The lobby's next owner: the first player by seat, then the watchers; the order the game's hosts go in too. */
	private int nextOwner() {
		int best = LanProtocol.NO_PARTICIPANT;
		int bestKey = Integer.MAX_VALUE;
		for (final Participant q : this.participants.values()) {
			final int key = LanProtocol.hostKey(q.role, q.slot, q.id);
			if (key < bestKey) {
				bestKey = key;
				best = q.id;
			}
		}
		return best;
	}

	private LanMessages.LobbyState lobbyState() {
		final LanMessages.LobbyState ls = new LanMessages.LobbyState();
		ls.rev = this.rev;
		ls.ownerId = this.ownerId;
		for (final SlotInfo s : this.slots) {
			final SlotInfo c = s.copy();
			final Participant p = s.kind == LanProtocol.SLOT_HUMAN ? this.participants.get(s.participantId) : null;
			if (p != null) {
				c.name = p.name;
				c.ready = isReady(p);
				c.pingMs = delayOf(p);
				c.controlScheme = p.controlScheme;
			}
			ls.slots.add(c);
		}
		for (final Participant p : this.participants.values()) {
			if (p.role != LanProtocol.ROLE_PLAYER) {
				final LanData.ObserverInfo o = new LanData.ObserverInfo();
				o.participantId = p.id;
				o.name = p.name;
				o.role = p.role;
				o.controlScheme = p.controlScheme;
				o.pingMs = delayOf(p);
				ls.observers.add(o);
			}
		}
		for (final Participant p : this.participants.values()) {
			if ((p.portrait != null) && !p.portrait.isEmpty()) {
				ls.portraits.put(p.id, p.portrait);
			}
		}
		for (final Participant p : this.participants.values()) {
			if (p.listenPort != 0 && p.address != null && !p.address.isEmpty() && p.conn != null) {
				ls.members.add(new LanData.MemberInfo(p.id, p.address, p.listenPort));
			}
		}
		ls.options = this.config.options.copy();
		ls.map = this.config.map;
		ls.syncWarning = this.config.syncWarning;
		return ls;
	}

	private static int delayOf(final Participant p) {
		return p.conn == null ? 0 : LanDelay.told(p.conn.rttMs());
	}

	private void scheduleDelays() {
		if (this.server == null) {
			return;
		}
		this.delaysTimer = this.loop.schedule(this.loop.timings().delaysMs, new Runnable() {
			@Override
			public void run() {
				tellDelays();
				scheduleDelays();
			}
		});
	}

	/**
	 * The players' delays reach the others in the lobby's state, in a running game too: clients take it there for the
	 * others' addresses, and one that knows nothing of delays leaves the rest of it alone.
	 */
	private void tellDelays() {
		if (this.migrating || (this.state != LanProtocol.STATE_LOBBY && this.state != LanProtocol.STATE_IN_GAME)) {
			return;
		}
		boolean news = false;
		for (final Participant p : this.participants.values()) {
			news |= LanDelay.changed(p.delayTold, delayOf(p)) || (p.conn != null && p.conn != p.delaysHeardOn);
		}
		if (!news) {
			return;
		}
		for (final Participant p : this.participants.values()) {
			p.delayTold = delayOf(p);
			p.delaysHeardOn = p.conn;
		}
		if (this.state == LanProtocol.STATE_LOBBY) {
			broadcastLobby();
		}
		else {
			broadcast(lobbyState());
		}
	}

	/** Tells everyone, but not each of many changes at once: what comes too fast is told together a moment later. */
	private void broadcastLobby() {
		if (this.lobbyTimer != null) {
			return;
		}
		if (this.lobbyBroadcasts.take()) {
			tellLobby();
			return;
		}
		this.lobbyTimer = this.loop.schedule(LOBBY_TOGETHER_MS, new Runnable() {
			@Override
			public void run() {
				LanHost.this.lobbyTimer = null;
				if (LanHost.this.state == LanProtocol.STATE_LOBBY) {
					tellLobby();
				}
			}
		});
	}

	private void tellLobby() {
		broadcast(lobbyState());
		updateAnnouncement();
	}

	/** The lobby as it is, for a client that shows a choice this host has not taken. */
	private void answerWithLobby(final Participant p) {
		if (p.requests.take()) {
			p.conn.send(lobbyState());
		}
	}

	private void broadcast(final LanMessage m) {
		final byte[] frame = LanConnection.encode(m);
		for (final Participant p : this.participants.values()) {
			if (p.conn != null) {
				p.conn.sendFrame(frame);
			}
		}
	}

	/** A turn goes to everyone except those still being sent the archive, who get it from there. */
	private void broadcastTurn(final LanMessages.Turn turn) {
		final byte[] frame = LanConnection.encode(turn);
		for (final Participant p : this.participants.values()) {
			if (p.conn != null && p.streamNext < 0 && turn.turn.n > p.holdsThrough) {
				p.conn.sendFrame(frame);
			}
		}
	}

	/** A map that clients can verify is announced, so nobody is ready before reporting that they have it. */
	private boolean mapRequired() {
		return this.config.map.size > 0 && this.config.map.sha256.length == LanProtocol.SHA256_BYTES;
	}

	private static boolean sameMap(final LanData.MapInfo a, final LanData.MapInfo b) {
		return a.name.equals(b.name) && a.size == b.size && a.crc32 == b.crc32 && Arrays.equals(a.sha256, b.sha256);
	}

	private boolean announcesMapAgain() {
		final MapListener l = this.mapListener;
		return this.state == LanProtocol.STATE_LOBBY && l != null && l.onMapFileChanged(this.config.mapFile);
	}

	private void onMapRequest(final Participant p, final LanConnection c, final LanMessages.MapRequest r) {
		if (!p.requests.take()) {
			return;
		}
		if (r.offset >= this.config.map.size || !this.maps.serve(p.id, c, r.offset)) {
			c.close("map request refused");
		}
	}

	private void onMapStatus(final Participant p, final LanConnection c, final LanMessages.MapStatus s) {
		if (!p.requests.take()) {
			return;
		}
		p.mapStatus = s.status;
		p.mapPercent = s.percent;
		if (s.status != LanProtocol.MAP_STATUS_DOWNLOADING) {
			this.maps.cancel(p.id);
		}
		if (s.status == LanProtocol.MAP_STATUS_FAILED) {
			c.closeAfterFlush("map download failed");
		}
		if (s.status != LanProtocol.MAP_STATUS_HAVE && p.ready) {
			p.ready = false;
			this.rev++;
			broadcastLobby();
		}
		final MapListener l = this.mapListener;
		if (l != null) {
			l.onMapStatus(p.id, s.status, s.percent);
		}
	}

	/** The host counts as ready always; the others by their own mark. */
	private boolean isReady(final Participant p) {
		return p.ready || (p.id == this.ownerId);
	}

	private void clearReady() {
		for (final Participant p : this.participants.values()) {
			p.ready = false;
		}
	}

	private void onParticipantMessage(final Participant p, final LanConnection c, final LanMessage m)
			throws LanProtocolException {
		switch (m.type()) {
		case LanProtocol.PLAYER_STATE: {
			final long now = LanLoop.nowMs();
			if (now - p.lastPlayerState < 1000 && p.lastPlayerState != 0) {
				return;
			}
			p.lastPlayerState = now;
			p.controlScheme = ((LanMessages.PlayerState) m).controlScheme;
			if (this.state == LanProtocol.STATE_LOBBY) {
				this.rev++;
				broadcastLobby();
			}
			else {
				broadcast(new LanMessages.PlayerState(p.id, p.controlScheme));
			}
			return;
		}
		case LanProtocol.CHAT:
			onChat(p, (LanMessages.Chat) m);
			return;
		case LanProtocol.LEAVE:
			onLeave(p, c, (LanMessages.Leave) m);
			return;
		case LanProtocol.MAP_REQUEST:
			onMapRequest(p, c, (LanMessages.MapRequest) m);
			return;
		case LanProtocol.MAP_STATUS:
			onMapStatus(p, c, (LanMessages.MapStatus) m);
			return;
		default:
			break;
		}
		if (this.state == LanProtocol.STATE_LOBBY) {
			onLobbyMessage(p, m);
		}
		else if (this.state == LanProtocol.STATE_LOADING || this.state == LanProtocol.STATE_IN_GAME) {
			onGameMessage(p, c, m);
		}
	}

	private void onLobbyMessage(final Participant p, final LanMessage m) {
		switch (m.type()) {
		case LanProtocol.SLOT_REQUEST:
			onSlotRequest(p, (LanMessages.SlotRequest) m);
			return;
		case LanProtocol.READY:
			if (((LanMessages.Ready) m).ready && mapRequired() && p.mapStatus != LanProtocol.MAP_STATUS_HAVE) {
				// sent back so its UI drops a checkmark the host will not honour
				answerWithLobby(p);
				return;
			}
			if (p.id == this.ownerId) {
				// the host is always ready; its own mark is not a choice
				answerWithLobby(p);
				return;
			}
			p.ready = ((LanMessages.Ready) m).ready;
			this.rev++;
			broadcastLobby();
			return;
		case LanProtocol.HOST_SLOT:
			if (p.id == this.ownerId) {
				onHostSlot((LanMessages.HostSlot) m);
			}
			return;
		case LanProtocol.HOST_SETUP:
			if (p.id == this.ownerId) {
				onHostSetup((LanMessages.HostSetup) m);
			}
			return;
		case LanProtocol.HOST_OPTIONS:
			if (p.id == this.ownerId) {
				final LanData.Options o = ((LanMessages.HostOptions) m).options;
				this.config.options = o;
				clearReady();
				this.rev++;
				broadcastLobby();
			}
			return;
		case LanProtocol.START_REQUEST:
			if (p.id == this.ownerId && !this.countingDown) {
				requestStart();
			}
			return;
		case LanProtocol.COUNTDOWN_CANCEL:
			if (p.id == this.ownerId && this.countingDown) {
				cancelCountdown();
			}
			return;
		default:
			p.conn.close("unexpected message " + m.type());
		}
	}

	private void onSlotRequest(final Participant p, final LanMessages.SlotRequest r) {
		if (r.slot == LanProtocol.REQUEST_OBSERVER || r.slot == LanProtocol.REQUEST_REFEREE) {
			final int role = r.slot == LanProtocol.REQUEST_OBSERVER ? LanProtocol.ROLE_OBSERVER
					: LanProtocol.ROLE_REFEREE;
			if (!observerRoleAllowed(role)) {
				answerRefusedSeat(p);
				return;
			}
			freeSlot(p);
			p.role = role;
			p.ready = false;
		}
		else if (r.slot < this.slots.size()) {
			final SlotInfo target = this.slots.get(r.slot);
			final boolean own = target.participantId == p.id && target.kind == LanProtocol.SLOT_HUMAN;
			if (!own) {
				if (target.kind != LanProtocol.SLOT_OPEN) {
					answerRefusedSeat(p);
					return;
				}
				freeSlot(p);
				target.kind = LanProtocol.SLOT_HUMAN;
				target.participantId = p.id;
				p.slot = target.index;
				p.role = LanProtocol.ROLE_PLAYER;
			}
			// A player who moves to a seat of a map that groups its players takes the seat's team.
			final MapSeats seats = this.config.seats;
			final int team = own || (seats == null) ? r.team : seats.teamOf(target.index, r.team);
			applySetup(target, r.race, team, r.color, r.handicap);
			p.ready = false;
		}
		else {
			answerRefusedSeat(p);
			return;
		}
		this.rev++;
		broadcastLobby();
	}

	/** The lobby as it stands shows the client that its request was heard and refused. */
	private void answerRefusedSeat(final Participant p) {
		p.conn.send(lobbyState());
	}

	private void applySetup(final SlotInfo target, final int requestedRace, final int requestedTeam, final int color,
			final int handicap) {
		// What the map fixes of a seat is not the player's to choose.
		final int race = (target.fixed & SlotInfo.FIXED_RACE) != 0 ? target.race : requestedRace;
		final int team = (target.fixed & SlotInfo.FIXED_TEAM) != 0 ? target.team : requestedTeam;
		boolean colorTaken = false;
		for (final SlotInfo s : this.slots) {
			if (s != target && s.kind != LanProtocol.SLOT_OPEN && s.kind != LanProtocol.SLOT_CLOSED
					&& s.kind != LanProtocol.SLOT_UNUSED && s.color == color) {
				colorTaken = true;
			}
		}
		target.race = race;
		target.team = Math.min(team, Math.max(1, offeredSlots()) - 1);
		if (!colorTaken) {
			target.color = color;
		}
		else {
			// Two players asking for one color in the same moment: the first request got it; the other keeps its
			// own, or gets the lowest free one when that was taken in between.
			target.color = colorFree(target.color, target);
		}
		target.handicap = Math.max(50, Math.min(100, handicap));
	}

	/** The host decides a computer's race, team, color and handicap; the choices of the players are their own. */
	private void onHostSetup(final LanMessages.HostSetup a) {
		if (a.slot >= this.slots.size() || this.slots.get(a.slot).kind != LanProtocol.SLOT_COMPUTER) {
			return;
		}
		applySetup(this.slots.get(a.slot), a.race, a.team, a.color, a.handicap);
		this.rev++;
		broadcastLobby();
	}

	private void freeSlot(final Participant p) {
		if (p.slot != LanProtocol.NO_SLOT) {
			freeSeat(this.slots.get(p.slot));
			p.slot = LanProtocol.NO_SLOT;
		}
	}

	/** Opens a player's seat as the lobby first had it: the choices go with the player, what the map fixes stays. */
	private void freeSeat(final SlotInfo s) {
		s.kind = LanProtocol.SLOT_OPEN;
		s.participantId = LanProtocol.NO_PARTICIPANT;
		s.name = "";
		s.ready = false;
		s.color = s.index;
		s.handicap = 100;
		if ((s.fixed & SlotInfo.FIXED_RACE) == 0) {
			s.race = 0;
		}
		final MapSeats seats = this.config.seats;
		// A host that took the lobby over does not know the map's forces: the seat keeps the team it has.
		final boolean teamKnown = (seats != null) || (this.previousHost == LanProtocol.NO_PARTICIPANT);
		if (((s.fixed & SlotInfo.FIXED_TEAM) == 0) && teamKnown) {
			final int own = rank(this.config.playerMask, s.index);
			s.team = seats == null ? own : seats.teamOf(s.index, own);
		}
	}

	private void onHostSlot(final LanMessages.HostSlot a) {
		if (a.action == LanProtocol.ACTION_KICK_WATCHER) {
			final Participant victim = this.participants.get(a.slot);
			if (victim != null && victim.id != this.ownerId && victim.role != LanProtocol.ROLE_PLAYER) {
				kick(victim);
			}
			return;
		}
		if (a.slot >= this.slots.size()) {
			return;
		}
		final SlotInfo s = this.slots.get(a.slot);
		if (((s.fixed & SlotInfo.FIXED_CONTROLLER) != 0) && (a.action != LanProtocol.ACTION_KICK)) {
			return;
		}
		switch (a.action) {
		case LanProtocol.ACTION_OPEN:
			if (s.kind == LanProtocol.SLOT_CLOSED || s.kind == LanProtocol.SLOT_COMPUTER) {
				s.kind = LanProtocol.SLOT_OPEN;
				s.name = "";
			}
			break;
		case LanProtocol.ACTION_CLOSE:
			if (s.kind == LanProtocol.SLOT_OPEN || s.kind == LanProtocol.SLOT_COMPUTER) {
				s.kind = LanProtocol.SLOT_CLOSED;
				s.name = "";
			}
			break;
		case LanProtocol.ACTION_COMPUTER:
			if (s.kind == LanProtocol.SLOT_OPEN || s.kind == LanProtocol.SLOT_CLOSED
					|| s.kind == LanProtocol.SLOT_COMPUTER) {
				s.kind = LanProtocol.SLOT_COMPUTER;
				s.computerLevel = a.level;
				s.name = "Computer";
				s.color = colorFree(s.color, s);
			}
			break;
		case LanProtocol.ACTION_KICK: {
			final Participant victim = s.kind == LanProtocol.SLOT_HUMAN ? this.participants.get(s.participantId)
					: null;
			if (victim != null && victim.id != this.ownerId) {
				kick(victim);
			}
			return;
		}
		default:
			return;
		}
		clearReady();
		this.rev++;
		broadcastLobby();
	}

	private void kick(final Participant victim) {
		if (victim.address != null) {
			this.kickedAddresses.add(victim.address);
		}
		if (victim.conn != null) {
			victim.conn.send(new LanMessages.Kicked("You were kicked from the game"));
			victim.conn.closeAfterFlush("kicked");
		}
	}

	private void onChat(final Participant p, final LanMessages.Chat chat) {
		final long now = LanLoop.nowMs();
		while (!p.chatTimes.isEmpty() && now - p.chatTimes.peek() > 5000) {
			p.chatTimes.poll();
		}
		if (p.chatTimes.size() >= 10) {
			return;
		}
		p.chatTimes.add(now);
		// An observer is heard by the observers only; a referee, like a player, by whom it chooses.
		final int channel = p.role == LanProtocol.ROLE_OBSERVER ? LanProtocol.CHAT_OBSERVERS : chat.channel;
		final byte[] frame = LanConnection.encode(new LanMessages.Chat(channel, p.id, chat.text));
		for (final Participant q : this.participants.values()) {
			if (q.conn == null) {
				continue;
			}
			if (channel == LanProtocol.CHAT_OBSERVERS && q.role == LanProtocol.ROLE_PLAYER) {
				continue;
			}
			if (channel == LanProtocol.CHAT_ALLIES && q.role == LanProtocol.ROLE_PLAYER
					&& p.role == LanProtocol.ROLE_PLAYER && p.slot != LanProtocol.NO_SLOT
					&& q.slot != LanProtocol.NO_SLOT && this.slots.get(q.slot).team != this.slots.get(p.slot).team) {
				continue;
			}
			q.conn.sendFrame(frame);
		}
	}

	private void onLeave(final Participant p, final LanConnection c, final LanMessages.Leave leave) {
		if (this.state == LanProtocol.STATE_LOBBY) {
			c.close("left");
			return;
		}
		if (p.state != LanProtocol.PRESENCE_LEFT) {
			setPresence(p, LanProtocol.PRESENCE_LEFT);
		}
		p.awaited = false;
		c.close("left");
		maybeFinishTakeover();
		maybeGo();
	}

	// ------------------------------------------------------------ start and load

	private boolean mayStart() {
		boolean anyPlayer = false;
		for (final Participant p : this.participants.values()) {
			if (p.role == LanProtocol.ROLE_PLAYER) {
				anyPlayer = true;
				if (!isReady(p)) {
					return false;
				}
			}
		}
		return anyPlayer && (!hasWatchers() || watchSlotFree());
	}

	private void requestStart() {
		if (!mayStart() || (this.maps.changed() && announcesMapAgain())) {
			return;
		}
		if (this.config.countdownMs <= 0) {
			beginLoading();
			return;
		}
		this.countingDown = true;
		broadcast(new LanMessages.Countdown((this.config.countdownMs + 999) / 1000));
		this.countdownTimer = this.loop.schedule(this.config.countdownMs, new Runnable() {
			@Override
			public void run() {
				LanHost.this.countdownTimer = null;
				if (!mayStart() || (LanHost.this.maps.changed() && announcesMapAgain())) {
					// Somebody has come meanwhile, maybe without the map, or is not ready any more, or the map changed.
					cancelCountdown();
					return;
				}
				LanHost.this.countingDown = false;
				beginLoading();
			}
		});
	}

	private boolean hasWatchers() {
		for (final Participant p : this.participants.values()) {
			if (p.role != LanProtocol.ROLE_PLAYER) {
				return true;
			}
		}
		return false;
	}

	private void cancelCountdown() {
		this.countingDown = false;
		if (this.countdownTimer != null) {
			this.countdownTimer.cancel();
			this.countdownTimer = null;
		}
		broadcast(new LanMessages.CountdownCancel());
	}

	private void beginLoading() {
		if (this.lobbyTimer != null) {
			this.lobbyTimer.cancel();
			this.lobbyTimer = null;
			tellLobby();
		}
		this.away.clear();
		final LanGameSetup g = new LanGameSetup();
		g.gameId = this.gameId;
		g.seed = this.config.random.nextLong();
		g.turnSteps = this.config.turnSteps;
		g.syncLimit = this.config.syncLimit;
		g.options = this.config.options.copy();
		g.map = this.config.map;
		if (this.config.header != null) {
			g.header = this.config.header.get();
		}
		for (final SlotInfo s : this.slots) {
			final SlotInfo c = s.copy();
			final Participant p = s.kind == LanProtocol.SLOT_HUMAN ? this.participants.get(s.participantId) : null;
			if (p != null) {
				c.name = p.name;
				c.controlScheme = p.controlScheme;
			}
			c.ready = false;
			g.slots.add(c);
		}
		final List<Integer> order = new ArrayList<Integer>();
		final TreeMap<Integer, Integer> byKey = new TreeMap<Integer, Integer>();
		for (final Participant p : this.participants.values()) {
			byKey.put(LanProtocol.hostKey(p.role, p.slot, p.id), p.id);
		}
		order.addAll(byKey.values());
		g.hostOrder = new int[order.size()];
		for (int i = 0; i < g.hostOrder.length; i++) {
			g.hostOrder[i] = order.get(i);
		}
		for (final Participant p : this.participants.values()) {
			final LanData.ParticipantInfo pi = new LanData.ParticipantInfo();
			pi.id = p.id;
			pi.name = p.name;
			pi.role = p.role;
			pi.slot = p.slot;
			pi.address = p.address;
			pi.listenPort = p.listenPort;
			pi.controlScheme = p.controlScheme;
			pi.tokenHash = RejoinKey.hash(p.token);
			g.participants.add(pi);
		}
		this.setup = g;
		try {
			this.archive = this.config.archiveFile != null ? TurnArchive.create(this.config.archiveFile)
					: new TurnArchive();
		}
		catch (final IOException e) {
			LanLog.warn("cannot create turn archive file, keeping turns in memory", e);
			this.archive = new TurnArchive();
		}
		setState(LanProtocol.STATE_LOADING);
		broadcast(new LanMessages.Start(g));
		startLoadTimer();
		maybeGo();
	}

	/**
	 * The load timeout counts the time without progress: a participant that still reports a rising load percentage
	 * (a cold Reforged load takes minutes) is waited for, up to a hard limit, instead of being sent on as absent.
	 */
	private void startLoadTimer() {
		final long now = LanLoop.nowMs();
		this.loadStartedMs = now;
		for (final Participant p : this.participants.values()) {
			p.loadProgressMs = now;
		}
		scheduleLoadTimer();
	}

	private void scheduleLoadTimer() {
		final int timeout = this.loop.timings().loadTimeoutMs;
		this.loadTimer = this.loop.schedule(timeout, new Runnable() {
			@Override
			public void run() {
				LanHost.this.loadTimer = null;
				if (LanHost.this.state != LanProtocol.STATE_LOADING) {
					return;
				}
				final long now = LanLoop.nowMs();
				if (now - LanHost.this.loadStartedMs < LOAD_HARD_LIMIT_FACTOR * (long) timeout) {
					for (final Participant p : LanHost.this.participants.values()) {
						if (p.conn != null && !p.loaded && p.state == LanProtocol.PRESENCE_PLAYING
								&& now - p.loadProgressMs < timeout) {
							scheduleLoadTimer();
							return;
						}
					}
				}
				go();
			}
		});
	}

	private void maybeGo() {
		// A host that took the game over first waits for the others, who may have played turns it never heard of.
		if (this.state != LanProtocol.STATE_LOADING || this.migrating) {
			return;
		}
		for (final Participant p : this.participants.values()) {
			if (p.conn != null && !p.loaded && p.state == LanProtocol.PRESENCE_PLAYING) {
				return;
			}
		}
		go();
	}

	private void go() {
		if (this.state != LanProtocol.STATE_LOADING) {
			return;
		}
		if (this.loadTimer != null) {
			this.loadTimer.cancel();
			this.loadTimer = null;
		}
		setState(LanProtocol.STATE_IN_GAME);
		for (final Participant p : this.participants.values()) {
			if (!p.loaded && p.state == LanProtocol.PRESENCE_PLAYING) {
				// not loaded in time: it enters later through the rejoin path, nobody waits for it
				setPresence(p, LanProtocol.PRESENCE_ABSENT);
			}
		}
		final byte[] go = LanConnection.encode(new LanMessages.Go());
		for (final Participant p : this.participants.values()) {
			if (p.startedBefore) {
				// The turns of this start have the numbers of those it holds, and are others.
				// Should its link break before it knows, or be broken now, it comes back with those.
				p.apartFrom = 0;
			}
			if (p.conn != null && p.startedBefore && p.state != LanProtocol.PRESENCE_LEFT) {
				startOver(p);
			}
			else if (p.conn != null) {
				p.conn.sendFrame(go);
			}
		}
		this.nextTurnDue = LanLoop.nowMs() + this.config.turnIntervalMs;
		scheduleTurn();
	}

	private void setState(final int s) {
		this.state = s;
		updateAnnouncement();
		if (this.listener != null) {
			this.listener.onStateChanged(s);
		}
	}

	// -------------------------------------------------------------------- game

	private void onGameMessage(final Participant p, final LanConnection c, final LanMessage m)
			throws LanProtocolException {
		if (p.state == LanProtocol.PRESENCE_LEFT && m.type() != LanProtocol.CMD) {
			// It was let go and may not have heard of it: nothing it says of its game brings it back.
			return;
		}
		switch (m.type()) {
		case LanProtocol.LOAD_PROGRESS:
			final int percent = ((LanMessages.LoadProgress) m).percent;
			// A loader repeats its percent while it works through a long step, so any report counts as progress.
			p.loadProgressMs = LanLoop.nowMs();
			if (percent > p.loadPercent) {
				p.loadPercent = percent;
				broadcast(new LanMessages.LoadProgress(p.id, percent));
			}
			return;
		case LanProtocol.LOADED:
			p.loaded = true;
			if (this.state == LanProtocol.STATE_LOADING) {
				maybeGo();
			}
			else if (!p.rejoinStarted
					&& (p.state == LanProtocol.PRESENCE_ABSENT || p.state == LanProtocol.PRESENCE_REJOINING)) {
				setPresence(p, LanProtocol.PRESENCE_REJOINING);
				p.rejoinStarted = true;
				p.ackTurn = -1;
				sendCatchUp(p, 0);
			}
			return;
		case LanProtocol.CMD:
			if (this.state == LanProtocol.STATE_IN_GAME) {
				if (this.migrating && !p.awaitAck) {
					// numbered against turns that may still be handed over
					int held = 0;
					for (final Object[] h : this.heldCommands) {
						held += h[0] == p ? 1 : 0;
					}
					if (held >= LanProtocol.MAX_QUEUED_COMMANDS) {
						throw new LanProtocolException("command flood");
					}
					this.heldCommands.add(new Object[] { p, m });
				}
				else {
					onCommand(p, c, (LanMessages.Cmd) m);
				}
			}
			return;
		case LanProtocol.TURN_FILL:
			onFill(p, (LanMessages.TurnFill) m);
			return;
		case LanProtocol.TURN_DONE: {
			final int n = ((LanMessages.TurnDone) m).turn;
			if (p.awaitAck) {
				// of the game it has not heard yet that it is dropped
				return;
			}
			if (n >= this.nextTurn) {
				if (n <= p.holdsThrough) {
					// turns a taking-over host is still being handed
					return;
				}
				throw new LanProtocolException("ack for a turn that was never sent");
			}
			// It plays this host's turns; a greeting alone may be one that was on its way since before the split.
			p.apartFrom = Integer.MAX_VALUE;
			if (n > p.ackTurn) {
				p.ackTurn = n;
			}
			return;
		}
		case LanProtocol.CAUGHT_UP:
			if (p.state == LanProtocol.PRESENCE_REJOINING && p.streamNext < 0) {
				setPresence(p, LanProtocol.PRESENCE_PLAYING);
				p.rejoinStarted = false;
				p.recovering = false;
				// Sums for steps the others had not reached when the player reported them are compared now.
				final List<LanMessages.Checksum> late = new ArrayList<LanMessages.Checksum>(p.rejoinChecks.values());
				p.rejoinChecks.clear();
				for (final LanMessages.Checksum cs : late) {
					onChecksum(p, cs);
				}
			}
			return;
		case LanProtocol.CHECKSUM:
			onChecksum(p, (LanMessages.Checksum) m);
			return;
		case LanProtocol.RESYNC:
			if (((LanMessages.Resync) m).kind == LanProtocol.RESYNC_ACK) {
				p.awaitAck = false;
				// The game it played alone is dropped: what it holds from here on are this host's turns.
				p.apartFrom = Integer.MAX_VALUE;
			}
			return;
		case LanProtocol.STATE: {
			final int reported = ((LanMessages.AppState) m).state;
			if (reported == LanProtocol.SIM_PAUSED) {
				// The others do not stand still for a game that is played through: it says how it is when it is there.
				if (p.state == LanProtocol.PRESENCE_PLAYING) {
					this.simPausedBy.add(p.id);
				}
			}
			else if (reported == LanProtocol.SIM_RESUMED) {
				this.simPausedBy.remove(p.id);
			}
			else {
				p.appState = reported;
			}
			return;
		}
		case LanProtocol.SLOT_REQUEST:
		case LanProtocol.READY:
		case LanProtocol.HOST_SLOT:
		case LanProtocol.HOST_SETUP:
		case LanProtocol.HOST_OPTIONS:
		case LanProtocol.START_REQUEST:
		case LanProtocol.COUNTDOWN_CANCEL:
			// lobby traffic that was in flight when the game started
			return;
		case LanProtocol.VOTE:
			onVote(p, ((LanMessages.Vote) m).vote);
			return;
		default:
			c.close("unexpected message " + m.type());
		}
	}

	private void onCommand(final Participant p, final LanConnection c, final LanMessages.Cmd cmd)
			throws LanProtocolException {
		// A referee has no seat: its commands go under a number above the seats, and the validator takes only those
		// a referee may give (the pause).
		final int slot = this.setup == null ? LanProtocol.NO_SLOT : this.setup.commandSlot(p.id);
		if (p.state == LanProtocol.PRESENCE_LEFT || slot == LanProtocol.NO_SLOT
				|| (p.role == LanProtocol.ROLE_PLAYER && p.slot != slot)
				|| (p.role == LanProtocol.ROLE_REFEREE && this.config.commandValidator == null)) {
			throw new LanProtocolException("commands only from active players");
		}
		if (p.awaitAck) {
			// of the game it drops when it hears of it; its next ones are numbered after them
			p.lastSeq = Math.max(p.lastSeq, cmd.seq);
			return;
		}
		if (cmd.seq <= p.lastSeq) {
			// sent again over a new link; the word that it was left out may have been lost with the old one
			if (p.queuedCommands == 0 || !waits(slot, cmd.seq)) {
				c.send(new LanMessages.CmdLeftOut(cmd.seq));
			}
			return;
		}
		if (cmd.seq != p.lastSeq + 1) {
			throw new LanProtocolException("command sequence gap");
		}
		if (this.config.commandValidator != null && !this.config.commandValidator.accept(slot, cmd.bytes)) {
			if (++p.strikes >= 3) {
				throw new LanProtocolException("repeated invalid commands");
			}
			p.lastSeq = cmd.seq;
			c.send(new LanMessages.CmdLeftOut(cmd.seq));
			return;
		}
		if (p.queuedCommands >= LanProtocol.MAX_QUEUED_COMMANDS
				|| (this.config.commandValidator != null && !this.config.commandValidator.pass(slot, cmd.bytes))) {
			// More than any client sends ahead of the turns: only its sender hears of it, and the others play on.
			p.lastSeq = cmd.seq;
			c.send(new LanMessages.CmdLeftOut(cmd.seq));
			return;
		}
		p.lastSeq = cmd.seq;
		p.queuedCommands++;
		this.incoming.add(new CmdEntry(slot, cmd.seq, cmd.bytes));
	}

	private boolean waits(final int slot, final int seq) {
		for (final CmdEntry e : this.incoming) {
			if (e.slot == slot && e.seq == seq) {
				return true;
			}
		}
		return false;
	}

	private void setPresence(final Participant p, final int newState) {
		if (p.state == newState) {
			return;
		}
		p.state = newState;
		if (newState != LanProtocol.PRESENCE_PLAYING) {
			this.simPausedBy.remove(p.id);
			settleLater();
		}
		if (newState == LanProtocol.PRESENCE_LEFT || newState == LanProtocol.PRESENCE_ABSENT) {
			this.continueVotes.remove(p.id);
		}
		if (p.absentTimer != null) {
			p.absentTimer.cancel();
			p.absentTimer = null;
		}
		if (this.state == LanProtocol.STATE_IN_GAME || this.state == LanProtocol.STATE_LOADING) {
			// A turn tells how somebody is, not every change since the last one: there is room for that however long
			// the game waited.
			this.pendingPresence.removeIf(e -> e.participant == p.id);
			this.pendingPresence.add(new PresenceEntry(p.id, newState));
		}
	}

	private void scheduleTurn() {
		final long delay = Math.max(0, this.nextTurnDue - LanLoop.nowMs());
		this.turnTimer = this.loop.schedule(delay, new Runnable() {
			@Override
			public void run() {
				turnTick();
			}
		});
	}

	private void turnTick() {
		this.turnTimer = null;
		if (this.state != LanProtocol.STATE_IN_GAME) {
			return;
		}
		final long now = LanLoop.nowMs();
		if (canRelease(this.nextTurn)) {
			emitTurn();
			if (this.lagActive) {
				this.lagActive = false;
				this.continueVotes.clear();
				broadcast(new LanMessages.LagEnd());
			}
			this.stalledSince = 0;
			// A game that stands still needs turns only for the commands that end the stop.
			this.nextTurnDue += standsStill() ? Math.max(this.config.turnIntervalMs, PAUSED_TURN_MS)
					: this.config.turnIntervalMs;
			if (now - this.nextTurnDue > 4L * this.config.turnIntervalMs) {
				this.nextTurnDue = now + this.config.turnIntervalMs;
			}
		}
		else {
			if (this.stalledSince == 0) {
				this.stalledSince = now;
			}
			if (now - this.stalledSince >= this.loop.timings().lagAfterMs && now - this.lastLagBroadcast >= 1000) {
				this.lastLagBroadcast = now;
				this.lagActive = true;
				broadcast(new LanMessages.Lag(lagEntries(now)));
			}
			this.nextTurnDue = now + Math.min(this.config.turnIntervalMs, 20);
		}
		if (this.state == LanProtocol.STATE_IN_GAME) {
			scheduleTurn();
		}
	}

	private boolean canRelease(final int n) {
		for (final Participant p : this.participants.values()) {
			if (p.role == LanProtocol.ROLE_PLAYER && p.state == LanProtocol.PRESENCE_PLAYING
					&& p.ackTurn < n - this.setup.syncLimit) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Whether the game stands still, and turns carry no steps. Every machine plays the same pause, so what most of the
	 * players say is so, or the host's own player when they are even: one client's word neither stops the others' game
	 * nor lets the steps of a pause pile up. Without a player there, whoever is.
	 */
	private boolean standsStill() {
		if (this.simPausedBy.isEmpty()) {
			return false;
		}
		int stopped = 0;
		int running = 0;
		for (final Participant p : this.participants.values()) {
			if (p.role != LanProtocol.ROLE_PLAYER || p.state != LanProtocol.PRESENCE_PLAYING || p.conn == null) {
				continue;
			}
			if (this.simPausedBy.contains(p.id)) {
				stopped++;
			}
			else {
				running++;
			}
		}
		if (stopped != running) {
			return stopped > running;
		}
		return stopped == 0 || this.simPausedBy.contains(this.ownerId);
	}

	private List<LagEntry> lagEntries(final long now) {
		final List<LagEntry> list = new ArrayList<LagEntry>();
		final int waited = (int) Math.min(Integer.MAX_VALUE, now - this.stalledSince);
		for (final Participant p : this.participants.values()) {
			if (isLaggard(p)) {
				final int reason = p.conn == null ? LanProtocol.LAG_RECONNECTING
						: (p.appState == LanProtocol.APP_BACKGROUND ? LanProtocol.LAG_BACKGROUND
								: LanProtocol.LAG_LAGGING);
				list.add(new LagEntry(p.id, reason, waited));
			}
		}
		return list;
	}

	private boolean isLaggard(final Participant p) {
		return p.role == LanProtocol.ROLE_PLAYER && p.state == LanProtocol.PRESENCE_PLAYING
				&& p.ackTurn < this.nextTurn - this.setup.syncLimit;
	}

	private void onVote(final Participant p, final int vote) {
		if (this.state != LanProtocol.STATE_IN_GAME || p.role != LanProtocol.ROLE_PLAYER
				|| p.state != LanProtocol.PRESENCE_PLAYING) {
			return;
		}
		if (vote == LanProtocol.VOTE_CONTINUE_WITHOUT) {
			if (!this.lagActive || isLaggard(p)
					|| LanLoop.nowMs() - this.stalledSince < this.loop.timings().continueAfterMs) {
				return;
			}
			this.continueVotes.add(p.id);
			if (p.id == this.ownerId || continueMajority()) {
				continueWithoutLaggards();
			}
		}
		else if (vote == LanProtocol.VOTE_CLAIM_VICTORY) {
			claimVictory(p);
		}
	}

	/** The host decides alone; the others by more than half of the players who are not waited for. */
	private boolean continueMajority() {
		int voters = 0;
		int votes = 0;
		for (final Participant q : this.participants.values()) {
			if (q.role == LanProtocol.ROLE_PLAYER && q.state == LanProtocol.PRESENCE_PLAYING && q.conn != null
					&& !isLaggard(q)) {
				voters++;
				if (this.continueVotes.contains(q.id)) {
					votes++;
				}
			}
		}
		return votes * 2 > voters;
	}

	/**
	 * The opponents of the claimant are all gone (absent, or waited for longer than the claim time): they leave the
	 * game, and the map's rules give the claimant the win. A computer opponent plays on, so nothing is claimed then.
	 * The host whose game this one took over is absent from the first turn on, without anybody having waited for it.
	 */
	private void claimVictory(final Participant claimant) {
		if (claimant.slot == LanProtocol.NO_SLOT || claimant.slot >= this.slots.size()) {
			return;
		}
		final int team = this.slots.get(claimant.slot).team;
		for (final SlotInfo s : this.slots) {
			if (s.kind == LanProtocol.SLOT_COMPUTER && s.team != team) {
				return;
			}
		}
		final List<Participant> opponents = new ArrayList<Participant>();
		for (final Participant q : this.participants.values()) {
			if (q != claimant && q.role == LanProtocol.ROLE_PLAYER && q.slot != LanProtocol.NO_SLOT
					&& q.slot < this.slots.size() && q.state != LanProtocol.PRESENCE_LEFT
					&& this.slots.get(q.slot).team != team) {
				opponents.add(q);
			}
		}
		if (opponents.isEmpty()) {
			return;
		}
		final long waited = this.lagActive ? LanLoop.nowMs() - this.stalledSince : 0;
		for (final Participant q : opponents) {
			final boolean absent = q.state == LanProtocol.PRESENCE_ABSENT && (q.id != this.previousHost
					|| LanLoop.nowMs() - this.tookOverAt >= this.loop.timings().claimAfterMs);
			final boolean gone = absent || (this.lagActive && isLaggard(q)
					&& waited >= this.loop.timings().claimAfterMs);
			if (!gone) {
				return;
			}
		}
		for (final Participant q : opponents) {
			setPresence(q, LanProtocol.PRESENCE_LEFT);
		}
	}

	private void continueWithoutLaggards() {
		for (final Participant p : new ArrayList<Participant>(this.participants.values())) {
			if (isLaggard(p)) {
				setPresence(p, LanProtocol.PRESENCE_ABSENT);
			}
		}
	}

	/**
	 * The commands that go into the next turn, in the order they came. Each player has a part of the turn that is its
	 * own, so that the many of some do not keep the few of another waiting; what is left of the turn is for whoever
	 * came first.
	 */
	private void takeCommands(final List<CmdEntry> cmds, final List<CmdEntry> leftover) {
		final CmdEntry[] all = this.incoming.toArray(new CmdEntry[0]);
		this.incoming.clear();
		final boolean[] taken = new boolean[all.length];
		final Map<Integer, int[]> usage = new HashMap<Integer, int[]>();
		int estimated = 32 + this.pendingPresence.size() * 2;
		for (int pass = 0; pass < 2; pass++) {
			final int most = pass == 0 ? LanProtocol.MAX_TURN_BODY / (LanProtocol.MAX_PARTICIPANTS + 1)
					: LanProtocol.MAX_COMMAND_BYTES_PER_TURN;
			final Set<Integer> blocked = new HashSet<Integer>();
			for (int i = 0; i < all.length; i++) {
				final CmdEntry e = all[i];
				if (taken[i] || blocked.contains(e.slot)) {
					continue;
				}
				final int[] u = usage.computeIfAbsent(e.slot, slot -> new int[2]);
				final int size = 7 + e.bytes.length;
				if (u[0] >= LanProtocol.MAX_COMMANDS_PER_TURN || u[1] + (pass == 0 ? size : e.bytes.length) > most
						|| estimated + size > LanProtocol.MAX_TURN_BODY) {
					blocked.add(e.slot);
					continue;
				}
				u[0]++;
				u[1] += e.bytes.length;
				estimated += size;
				taken[i] = true;
			}
		}
		for (int i = 0; i < all.length; i++) {
			(taken[i] ? cmds : leftover).add(all[i]);
		}
	}

	private List<CmdEntry> nextCommands() {
		final List<CmdEntry> cmds = new ArrayList<CmdEntry>();
		final List<CmdEntry> leftover = new ArrayList<CmdEntry>();
		takeCommands(cmds, leftover);
		for (final CmdEntry e : leftover) {
			final Participant p = participantInSlot(e.slot);
			if (p != null && p.state == LanProtocol.PRESENCE_LEFT) {
				// This turn says that the player left; it commands nothing in a later one.
				p.queuedCommands--;
			}
			else {
				this.incoming.add(e);
			}
		}
		for (final CmdEntry e : cmds) {
			final Participant p = participantInSlot(e.slot);
			if (p != null && p.queuedCommands > 0) {
				p.queuedCommands--;
			}
		}
		return cmds;
	}

	private void emitTurn() {
		// Most turns carry none.
		final List<CmdEntry> cmds = this.incoming.isEmpty() ? Collections.<CmdEntry>emptyList() : nextCommands();
		final TurnData t = new TurnData(this.nextTurn, standsStill() ? 0 : this.setup.turnSteps, cmds,
				new ArrayList<PresenceEntry>(this.pendingPresence));
		this.pendingPresence.clear();
		try {
			this.archive.append(t);
		}
		catch (final LanProtocolException e) {
			LanLog.warn("cannot archive turn", e);
			endGame();
			return;
		}
		this.nextTurn++;
		broadcastTurn(new LanMessages.Turn(t));
		checkEnd();
	}

	private Participant participantInSlot(final int slot) {
		if (slot >= LanProtocol.WATCHER_SLOT_BASE) {
			final LanData.ParticipantInfo who = this.setup == null ? null : this.setup.commandSender(slot);
			return who == null ? null : this.participants.get(who.id);
		}
		for (final Participant p : this.participants.values()) {
			if (p.slot == slot) {
				return p;
			}
		}
		return null;
	}

	private void checkEnd() {
		for (final Participant p : this.participants.values()) {
			if (p.state == LanProtocol.PRESENCE_PLAYING || p.state == LanProtocol.PRESENCE_REJOINING
					|| p.state == LanProtocol.PRESENCE_ABSENT) {
				return;
			}
		}
		endGame();
	}

	private void endGame() {
		if (this.turnTimer != null) {
			this.turnTimer.cancel();
			this.turnTimer = null;
		}
		broadcast(new LanMessages.GameEnd(0));
		setState(LanProtocol.STATE_ENDED);
	}

	/** A rejoining player's sums are checked against what the players reported when the step was played. */
	private void verifyRejoining(final Participant p, final LanMessages.Checksum cs) {
		final LanMessages.Checksum known = this.checksumLog.get(cs.tick);
		if (known == null) {
			if (p.rejoinChecks.size() < 4096) {
				p.rejoinChecks.put(cs.tick, cs);
			}
			return;
		}
		if (known.crc != cs.crc) {
			LanLog.warn("rejoining participant " + p.id + " differs at step " + cs.tick);
			if (p.recovering) {
				// The same game from its first turn gave a different state again: no second try will do better.
				giveUp(p, cs.tick);
				return;
			}
			if (p.conn != null && !p.toldOfDifference) {
				p.toldOfDifference = true;
				p.conn.send(difference(known, p, cs));
			}
		}
	}

	/** The participant's sum of a step the others agreed on before is another one. */
	private LanMessages.Desync difference(final LanMessages.Checksum known, final Participant p,
			final LanMessages.Checksum cs) {
		final List<ChecksumGroup> groups = new ArrayList<ChecksumGroup>();
		groups.add(new ChecksumGroup(known.crc, new int[] { this.ownerId }, known.parts));
		groups.add(new ChecksumGroup(cs.crc, new int[] { p.id }, cs.parts));
		return new LanMessages.Desync(cs.tick, groups);
	}

	/** Everyone hears the same of a difference, also who comes back later. */
	private void reportDesync(final LanMessages.Desync d) {
		if (this.desyncs.size() < MAX_DESYNCS_KEPT) {
			this.desyncs.add(d);
		}
		broadcast(d);
		if (this.listener != null) {
			this.listener.onDesync(d.tick, d.groups);
		}
	}

	private void awaitAck(final Participant p) {
		p.awaitAck = true;
		p.awaitAckSince = LanLoop.nowMs();
	}

	private void onChecksum(final Participant p, final LanMessages.Checksum cs) {
		if (p.awaitAck) {
			// A participant that never answers a resync (an older build, a lost message) must not be ignored for good.
			if (LanLoop.nowMs() - p.awaitAckSince < RESYNC_ACK_MS) {
				return;
			}
			p.awaitAck = false;
		}
		if (p.state == LanProtocol.PRESENCE_REJOINING) {
			verifyRejoining(p, cs);
			return;
		}
		if (this.reportedDesync.contains(cs.tick)) {
			// The step the participant was out of step at, again, in the game it played anew.
			final LanMessages.Checksum agreed = this.checksumLog.get(cs.tick);
			if (p.resyncs > 0 && p.lastResyncTick == cs.tick && agreed != null && agreed.crc != cs.crc) {
				giveUp(p, cs.tick);
			}
			return;
		}
		Map<Integer, LanMessages.Checksum> byParticipant = this.checksums.get(cs.tick);
		final LanMessages.Checksum settled = byParticipant == null ? this.checksumLog.get(cs.tick) : null;
		if (settled != null) {
			// given again over a new link, or for the first time when the link broke before it was heard
			if (settled.crc != cs.crc) {
				this.reportedDesync.add(cs.tick);
				reportDesync(difference(settled, p, cs));
				resync(p, cs.tick);
			}
			return;
		}
		if (byParticipant == null) {
			byParticipant = new TreeMap<Integer, LanMessages.Checksum>();
			this.checksums.put(cs.tick, byParticipant);
		}
		byParticipant.put(p.id, cs);
		settle(cs.tick);
		dropOldestSum(p);
		while (this.reportedDesync.size() > 100) {
			this.reportedDesync.pollFirst();
		}
	}

	/** Somebody whose sums were waited for does not play any more: the others' are compared without them. */
	private void settleLater() {
		if (this.settling || this.checksums.isEmpty()) {
			return;
		}
		this.settling = true;
		this.loop.execute(new Runnable() {
			@Override
			public void run() {
				LanHost.this.settling = false;
				for (final Integer tick : new ArrayList<Integer>(LanHost.this.checksums.keySet())) {
					settle(tick);
				}
			}
		});
	}

	/** Compares the sums of the step once everyone who plays has reported one. */
	private void settle(final int tick) {
		settle(tick, false);
	}

	/** @param anyway not to wait for those who have reported none */
	private void settle(final int tick, final boolean anyway) {
		final Map<Integer, LanMessages.Checksum> byParticipant = this.checksums.get(tick);
		if (byParticipant == null || byParticipant.isEmpty()) {
			return;
		}
		for (final Participant q : this.participants.values()) {
			if (!anyway && q.state == LanProtocol.PRESENCE_PLAYING && !byParticipant.containsKey(q.id)) {
				return;
			}
		}
		final Map<Integer, List<Integer>> groups = new TreeMap<Integer, List<Integer>>();
		final Map<Integer, LanMessages.Checksum> sums = new HashMap<Integer, LanMessages.Checksum>();
		for (final Map.Entry<Integer, LanMessages.Checksum> e : byParticipant.entrySet()) {
			final int crc = e.getValue().crc;
			List<Integer> g = groups.get(crc);
			if (g == null) {
				g = new ArrayList<Integer>();
				groups.put(crc, g);
				sums.put(crc, e.getValue());
			}
			g.add(e.getKey());
		}
		this.checksums.remove(tick);
		final int agreed = groups.size() > 1 ? majority(groups) : groups.keySet().iterator().next();
		// A rejoining player's run is held against what most of the players had, not against who reported first.
		if (this.checksumLog.size() < MAX_CHECKSUM_LOG || this.checksumLog.containsKey(tick)) {
			this.checksumLog.put(tick, sums.get(agreed));
		}
		for (final Participant q : this.participants.values()) {
			final LanMessages.Checksum waiting = q.rejoinChecks.remove(tick);
			if (waiting != null && waiting.crc != agreed && q.conn != null) {
				verifyRejoining(q, waiting);
			}
		}
		if (groups.size() > 1) {
			this.reportedDesync.add(tick);
			final List<ChecksumGroup> list = new ArrayList<ChecksumGroup>();
			for (final Map.Entry<Integer, List<Integer>> e : groups.entrySet()) {
				final int[] ids = new int[e.getValue().size()];
				for (int i = 0; i < ids.length; i++) {
					ids[i] = e.getValue().get(i);
				}
				list.add(new ChecksumGroup(e.getKey(), ids, sums.get(e.getKey()).parts));
			}
			LanLog.warn("the players differ at step " + tick + ": " + groups);
			reportDesync(new LanMessages.Desync(tick, list));
			for (final Map.Entry<Integer, List<Integer>> e : groups.entrySet()) {
				if (e.getKey().intValue() == agreed) {
					continue;
				}
				for (final int id : e.getValue()) {
					final Participant q = this.participants.get(id);
					if (q != null) {
						resync(q, tick);
					}
				}
			}
		}
	}

	/**
	 * The sum most of the players have; players count, watchers only follow. A tie goes to the group of the host (the
	 * game's authority), else to the one with the lowest participant.
	 */
	private int majority(final Map<Integer, List<Integer>> groups) {
		int best = 0;
		int bestWeight = -1;
		boolean bestHasOwner = false;
		int bestLowest = Integer.MAX_VALUE;
		for (final Map.Entry<Integer, List<Integer>> e : groups.entrySet()) {
			int weight = 0;
			int lowest = Integer.MAX_VALUE;
			boolean hasOwner = false;
			for (final int id : e.getValue()) {
				final Participant q = this.participants.get(id);
				if (q != null && q.role == LanProtocol.ROLE_PLAYER) {
					weight++;
				}
				hasOwner |= id == this.ownerId;
				lowest = Math.min(lowest, id);
			}
			final boolean better = weight > bestWeight
					|| (weight == bestWeight && ((hasOwner && !bestHasOwner)
							|| (hasOwner == bestHasOwner && lowest < bestLowest)));
			if (better) {
				best = e.getKey();
				bestWeight = weight;
				bestHasOwner = hasOwner;
				bestLowest = lowest;
			}
		}
		return best;
	}

	/**
	 * The participant's game is not the majority's: it drops its game and plays the archive from the first turn, while
	 * the others go on. The same difference at the same step again, or too many in all, drops the participant.
	 */
	private void resync(final Participant p, final int tick) {
		if (p.conn == null || p.state != LanProtocol.PRESENCE_PLAYING) {
			return;
		}
		if (p.resyncs >= MAX_RESYNCS || (p.lastResyncTick >= 0 && tick <= p.lastResyncTick)) {
			giveUp(p, tick);
			return;
		}
		p.resyncs++;
		p.lastResyncTick = tick;
		p.recovering = true;
		LanLog.warn("participant " + p.id + " is out of step at " + tick + ": playing the game again");
		startOver(p, LanProtocol.RESYNC_DESYNC, tick);
		if (this.listener != null) {
			this.listener.onResync(p.id, LanProtocol.RESYNC_DESYNC, tick);
		}
	}

	/** Tells the participant to drop its game and sends it every archived turn, as for a player who comes back. */
	private void startOver(final Participant p, final int kind, final int tick) {
		p.conn.send(new LanMessages.Resync(kind, tick));
		awaitAck(p);
		forgetSums(p);
		setPresence(p, LanProtocol.PRESENCE_REJOINING);
		p.rejoinStarted = true;
		p.toldOfDifference = false;
		p.holdsThrough = -1;
		p.ackTurn = -1;
		stopStream(p);
		sendCatchUp(p, 0);
	}

	private void giveUp(final Participant p, final int tick) {
		LanLog.warn("participant " + p.id + " cannot stay in sync (step " + tick + ")");
		p.recovering = false;
		awaitAck(p);
		setPresence(p, LanProtocol.PRESENCE_ABSENT);
		stopStream(p);
		for (final Map<Integer, LanMessages.Checksum> sums : this.checksums.values()) {
			sums.remove(p.id);
		}
		if (p.conn != null) {
			p.conn.send(new LanMessages.Resync(LanProtocol.RESYNC_GIVE_UP, tick));
			p.conn.closeAfterFlush("cannot stay in sync");
		}
		if (this.listener != null) {
			this.listener.onResync(p.id, LanProtocol.RESYNC_GIVE_UP, tick);
		}
	}

	/**
	 * The participant is far past the oldest step it gave a sum of that is not compared yet. Most of the others have
	 * reported that one too, or it is a step only this one knows of: it pushes out no sum of anybody else.
	 */
	private void dropOldestSum(final Participant p) {
		int waiting = 0;
		Integer oldest = null;
		for (final Map.Entry<Integer, Map<Integer, LanMessages.Checksum>> e : this.checksums.entrySet()) {
			if (e.getValue().containsKey(p.id)) {
				waiting++;
				oldest = oldest == null ? e.getKey() : oldest;
			}
		}
		if (waiting > MAX_SUMS_WAITING) {
			final Map<Integer, LanMessages.Checksum> sums = this.checksums.get(oldest);
			int playing = 0;
			for (final Participant q : this.participants.values()) {
				playing += q.state == LanProtocol.PRESENCE_PLAYING ? 1 : 0;
			}
			if (sums.size() * 2 > playing) {
				settle(oldest, true);
				return;
			}
			sums.remove(p.id);
			if (sums.isEmpty()) {
				this.checksums.remove(oldest);
			}
		}
	}

	// ----------------------------------------------------------- announcement

	private void updateAnnouncement() {
		if (this.discovery == null) {
			return;
		}
		final GameInfo g = new GameInfo();
		g.gameId = this.gameId;
		g.engineVersion = this.config.engineVersion;
		g.buildCommit = this.config.buildCommit;
		final Participant owner = this.participants.get(this.ownerId);
		g.hostName = owner == null ? "" : owner.name;
		g.portrait = (owner == null) || (owner.portrait == null) ? "" : owner.portrait;
		g.gameName = this.config.options.gameName;
		g.mapName = this.config.map.name;
		g.mapTitle = this.config.map.title;
		g.mapSize = this.config.map.size;
		g.mapWidth = this.config.map.playableWidth;
		g.mapHeight = this.config.map.playableHeight;
		g.mapSha256 = this.config.map.sha256;
		g.mapCrc32 = this.config.map.crc32;
		g.observers = this.config.options.observers;
		g.lockTeams = this.config.options.lockTeams;
		g.teamsTogether = this.config.options.teamsTogether;
		g.fullSharedControl = this.config.options.fullSharedControl;
		g.randomRaces = this.config.options.randomRaces;
		int humans = 0;
		int open = 0;
		for (final SlotInfo s : this.slots) {
			if (s.kind == LanProtocol.SLOT_HUMAN || s.kind == LanProtocol.SLOT_COMPUTER) {
				humans++;
			}
			if (s.kind != LanProtocol.SLOT_CLOSED && s.kind != LanProtocol.SLOT_UNUSED) {
				open++;
			}
		}
		g.players = humans;
		g.maxPlayers = open;
		g.state = this.state;
		g.hostId = this.ownerId;
		g.tcpPort = this.server == null ? 0 : this.server.port();
		g.speed = this.config.options.speed;
		this.discovery.announce(g);
	}

	// ----------------------------------------------------------------- closing

	private void cancelTimers() {
		if (this.otherHostTimer != null) {
			this.otherHostTimer.cancel();
		}
		if (this.turnTimer != null) {
			this.turnTimer.cancel();
		}
		if (this.delaysTimer != null) {
			this.delaysTimer.cancel();
		}
		if (this.countdownTimer != null) {
			this.countdownTimer.cancel();
		}
		if (this.loadTimer != null) {
			this.loadTimer.cancel();
		}
		if (this.migrationTimer != null) {
			this.migrationTimer.cancel();
		}
		for (final Participant p : this.participants.values()) {
			if (p.absentTimer != null) {
				p.absentTimer.cancel();
			}
			stopStream(p);
		}
	}

	private void closeOnLoop() {
		cancelTimers();
		if (this.discovery != null) {
			this.discovery.stopAnnouncing();
			this.discovery = null;
		}
		if (this.server != null) {
			this.server.close();
			this.server = null;
		}
		this.maps.cancelAll();
		this.reportedDesync.clear();
		this.checksums.clear();
		for (final LanConnection c : new ArrayList<LanConnection>(this.connections)) {
			c.close("host closed");
		}
		if (this.archive != null) {
			this.archive.close();
		}
	}

}
