package com.etheller.warsmash.launcher.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.input.touch.ControlScheme;
import com.etheller.warsmash.lan.LanSession;
import com.etheller.warsmash.lan.LoopbackLanNetwork;
import com.etheller.warsmash.lan.LanSessions;
import com.etheller.warsmash.launcher.GameCatalog;
import com.etheller.warsmash.launcher.LaunchGuard;
import com.etheller.warsmash.launcher.LaunchRequest;
import com.etheller.warsmash.launcher.MapIssue;
import com.etheller.warsmash.util.ArgbImage;

import net.warsmash.lan.LanGameSetup;
import net.warsmash.lan.RejoinKey;
import net.warsmash.lan.RejoinStore;
import net.warsmash.lan.client.LanClient;
import net.warsmash.lan.host.LanHost;
import net.warsmash.lan.maps.LanMapIndex;
import net.warsmash.lan.maps.MapSeats;
import net.warsmash.lan.protocol.LanData;
import net.warsmash.lan.protocol.LanMessage;
import net.warsmash.lan.protocol.LanMessages;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.protocol.LanTimings;
import net.warsmash.lan.transport.LanConnection;
import net.warsmash.lan.transport.LanLoop;
import net.warsmash.lan.transport.LanNetwork;

/** The LAN pages' model hosting a game over loopback, with a plain client as the other player. */
class LanLauncherModelTest {
	@TempDir
	Path tmp;

	private final BlockingQueue<Runnable> posted = new LinkedBlockingQueue<>();
	private final List<LaunchRequest> launched = new CopyOnWriteArrayList<>();
	private LanSession guest;
	private volatile MapIssue mapIssueAnswer = MapIssue.NONE;
	private volatile boolean askedAboutNoMap;
	private final List<java.util.function.Consumer<MapSeats>> seatQuestions = new CopyOnWriteArrayList<>();
	private LanLauncherModel model;

	private final LanNetwork network = new LoopbackLanNetwork();

	private final RejoinStore keys = new RejoinStore() {
		private final java.util.Map<Long, RejoinKey> held = new java.util.concurrent.ConcurrentHashMap<>();

		@Override
		public RejoinKey load(final long gameId) {
			return this.held.get(gameId);
		}

		@Override
		public void save(final RejoinKey key) {
			this.held.put(key.gameId, key);
		}

		@Override
		public void clear(final long gameId) {
			this.held.remove(gameId);
		}
	};

	private final LanLauncherModel.Env env = new LanLauncherModel.Env() {
		private LanMapIndex index;

		@Override
		public LanNetwork network() {
			return LanLauncherModelTest.this.network;
		}

		@Override
		public synchronized LanMapIndex mapIndex() {
			if (this.index == null) {
				this.index = new LanMapIndex(null, LanLauncherModelTest.this.tmp.resolve("dl").toFile());
			}
			return this.index;
		}

		@Override
		public String playerName() {
			return "Thrall";
		}

		@Override
		public String portrait() {
			return "5";
		}

		@Override
		public int controlScheme() {
			return LanProtocol.CONTROL_TOUCH;
		}

		@Override
		public String engineVersion() {
			return "test";
		}

		@Override
		public String buildCommit() {
			return "abc";
		}

		@Override
		public boolean official() {
			return false;
		}

		@Override
		public long dataChecksum() {
			return 7;
		}

		@Override
		public Executor ui() {
			return LanLauncherModelTest.this.posted::add;
		}

		@Override
		public void launch(final LaunchRequest request) {
			LanLauncherModelTest.this.launched.add(request);
		}

		@Override
		public void mapIssue(final File map, final java.util.function.Consumer<MapIssue> done) {
			final MapIssue answer = LanLauncherModelTest.this.mapIssueAnswer;
			if (map == null) {
				LanLauncherModelTest.this.askedAboutNoMap = true;
			}
			LanLauncherModelTest.this.posted.add(() -> done.accept(answer));
		}

		@Override
		public void mapSeats(final File map, final java.util.function.Consumer<MapSeats> done) {
			LanLauncherModelTest.this.seatQuestions.add(done);
		}

		@Override
		public void hostedMap(final File map, final java.util.function.Consumer<LanLauncherModel.CreateSettings> done) {
			LanLauncherModelTest.this.posted.add(() -> {
				try {
					final LanLauncherModel.CreateSettings s = new LanLauncherModel.CreateSettings();
					s.mapFile = map;
					s.map = mapIndex().describe(map);
					s.maxSlots = 4;
					if (LanLauncherModelTest.this.writesLeft > 0) {
						LanLauncherModelTest.this.writesLeft--;
						Files.write(map.toPath(), new byte[100], java.nio.file.StandardOpenOption.APPEND);
					}
					done.accept(LanLauncherModelTest.this.unreadable ? null : s);
				}
				catch (final Exception e) {
					throw new IllegalStateException(e);
				}
			});
		}

		@Override
		public void mapPicture(final File map, final java.util.function.Consumer<ArgbImage> done) {
			LanLauncherModelTest.this.picturesRead.add(map);
			LanLauncherModelTest.this.posted.add(() -> done.accept(LanLauncherModelTest.this.pictureInMap));
		}

		@Override
		public boolean hasMapNamed(final String name) {
			return true;
		}

		@Override
		public RejoinStore rejoinStore() {
			return LanLauncherModelTest.this.keys;
		}

		@Override
		public boolean hostMigration() {
			return false;
		}
	};

	private final List<File> picturesRead = new CopyOnWriteArrayList<>();
	private final ArgbImage pictureInMap = picture(256);

	private static ArgbImage picture(final int side) {
		final int[] pixels = new int[side * side];
		for (int i = 0; i < pixels.length; i++) {
			pixels[i] = (i % side) < (side / 2) ? 0xFFFF0000 : 0xFF0000FF;
		}
		return new ArgbImage(side, side, pixels);
	}

	@AfterEach
	void tearDown() {
		if (this.guest != null) {
			this.guest.close();
		}
		if (this.model != null) {
			this.model.leave();
			this.model.pageHidden();
		}
	}

	/** Runs what is posted to the page's thread as it comes, until the condition holds. */
	private void until(final String what, final BooleanSupplier condition) throws Exception {
		final long start = System.nanoTime();
		Runnable r = null;
		do {
			while (r != null) {
				r.run();
				r = this.posted.poll();
			}
			if (condition.getAsBoolean()) {
				return;
			}
			// a condition on the guest's side changes without anything being posted
			r = this.posted.poll(5, TimeUnit.MILLISECONDS);
		}
		while ((System.nanoTime() - start) < TimeUnit.SECONDS.toNanos(30));
		throw new AssertionError("timed out waiting for " + what);
	}

	/**
	 * The row of this host's game, or null. Every process on the network that plays or tests LAN games answers the
	 * search, so the first row can be somebody else's game.
	 */
	private LanLauncherModel.GameRow rowOf(final LanSession host) {
		for (final LanLauncherModel.GameRow row : this.model.games()) {
			if (row.found.info.tcpPort == host.host().port()) {
				return row;
			}
		}
		return null;
	}

	private File map() throws Exception {
		final byte[] bytes = new byte[2048];
		bytes[0] = 'H';
		bytes[1] = 'M';
		bytes[2] = '3';
		bytes[3] = 'W';
		bytes[512] = 'M';
		bytes[513] = 'P';
		bytes[514] = 'Q';
		bytes[515] = 0x1A;
		bytes[516] = 32;
		final File file = this.tmp.resolve("maps").resolve("Echo.w3x").toFile();
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), bytes);
		return file;
	}

	private LanLauncherModel.CreateSettings settings() throws Exception {
		final LanLauncherModel.CreateSettings s = new LanLauncherModel.CreateSettings();
		s.mapFile = map();
		s.map = this.env.mapIndex().describe(s.mapFile);
		s.maxSlots = 4;
		s.gameName = "Thrall's Game";
		s.port = 0;
		s.countdownMs = 300;
		return s;
	}

	private final List<LanMessages.LobbyState> guestLobbies = new CopyOnWriteArrayList<>();
	private final List<LanMessages.Chat> guestChats = new CopyOnWriteArrayList<>();
	private volatile LanGameSetup guestStart;
	private volatile String guestKicked;
	private volatile LanClient guestClient;

	private void joinGuest(final int port) throws Exception {
		this.guest = new LanSession(new LanTimings(), this.network);
		this.guest.addListener(new LanClient.Listener() {
			@Override
			public void onLobby(final LanMessages.LobbyState lobby) {
				LanLauncherModelTest.this.guestLobbies.add(lobby);
			}

			@Override
			public void onChat(final LanMessages.Chat chat) {
				LanLauncherModelTest.this.guestChats.add(chat);
			}

			@Override
			public void onStart(final LanGameSetup setup) {
				LanLauncherModelTest.this.guestStart = setup;
			}

			@Override
			public void onKicked(final String reason) {
				LanLauncherModelTest.this.guestKicked = reason;
			}
		});
		final LanClient.Config c = new LanClient.Config();
		c.engineVersion = "test";
		c.buildCommit = "abc";
		c.dataChecksum = 7;
		c.playerName = "Jaina";
		c.events = Runnable::run;
		c.mapIndex = new LanMapIndex(null, this.tmp.resolve("guest").toFile()).addRoot(this.tmp.resolve("maps").toFile());
		this.guestClient = this.guest.connect(c, new InetSocketAddress("127.0.0.1", port));
	}

	private LanMessages.LobbyState lastGuestLobby() {
		return this.guestLobbies.isEmpty() ? null : this.guestLobbies.get(this.guestLobbies.size() - 1);
	}

	/** The network had fallen into two, and the other part of this lobby is the greater one: its host is ours too. */
	@Test
	void isAGuestAgainWhenTheOtherHalfsLobbyGoesOn() throws Exception {
		this.model = new LanLauncherModel(this.env);
		assertNull(this.model.create(settings()));
		until("the lobby", () -> this.model.mode() == LanLauncherModel.Mode.LOBBY && this.model.lobby() != null);
		final LanMessages.Welcome other = new LanMessages.Welcome();
		other.gameId = this.model.session().host().gameId();
		other.ownerId = 2;
		other.participantId = 2;
		other.lobby.ownerId = 2;
		for (int i = 0; i < 3; i++) {
			final LanData.SlotInfo s = new LanData.SlotInfo();
			s.index = i;
			s.kind = LanProtocol.SLOT_HUMAN;
			s.participantId = i + 1;
			s.name = i == 0 ? "Thrall" : "Orc " + i;
			other.lobby.slots.add(s);
		}
		final LanLoop loop = new LanLoop();
		loop.start();
		try {
			final LanLoop.ServerHandle server = loop.listen(0, 1, c -> c.setListener(new LanConnection.Listener() {
				@Override
				public void onMessage(final LanConnection connection, final LanMessage m) {
					if (m instanceof LanMessages.MigrateHello) {
						final LanMessages.Welcome w = other;
						w.participantId = ((LanMessages.MigrateHello) m).participantId;
						c.send(w);
						c.send(new LanMessages.HostChanged(2, 0));
					}
				}

				@Override
				public void onClosed(final LanConnection connection, final String reason) {
				}
			}));
			loop.connect(new InetSocketAddress("127.0.0.1", this.model.session().host().port()), 2000,
					new LanLoop.ConnectCallback() {
						@Override
						public void onConnected(final LanConnection c) {
							c.setListener(new LanConnection.Listener() {
								@Override
								public void onMessage(final LanConnection connection, final LanMessage m) {
									if (m instanceof LanMessages.HostChanged) {
										c.send(m);
									}
								}

								@Override
								public void onClosed(final LanConnection connection, final String reason) {
								}
							});
							c.send(new LanMessages.HostChanged(2, 0));
							c.send(other);
							c.send(new LanMessages.MigrateHello(2, new byte[LanProtocol.TOKEN_BYTES], -1,
									new ArrayList<>(), server.port()));
						}

						@Override
						public void onFailed(final java.io.IOException error) {
						}
					});
			until("the other lobby", () -> this.model.lobby() != null && this.model.lobby().humans == 3);
			until("being a guest", () -> !this.model.isHosting());
			assertEquals(LanLauncherModel.Mode.LOBBY, this.model.mode());
			assertFalse(this.model.lobby().iAmHost);
			assertNull(this.model.session().host());
		}
		finally {
			loop.shutdown();
		}
	}

	@Test
	void hostsALobbyAndStartsTheGame() throws Exception {
		this.model = new LanLauncherModel(this.env);
		this.model.showCreate();
		assertEquals(LanLauncherModel.Mode.CREATE, this.model.mode());
		assertNull(this.model.create(settings()));
		assertTrue(this.model.isHosting());
		until("the lobby", () -> this.model.mode() == LanLauncherModel.Mode.LOBBY && this.model.lobby() != null);
		assertTrue(this.model.lobby().iAmHost);
		assertEquals("Thrall's Game", this.model.lobby().options.gameName);
		assertEquals(4, this.model.lobby().rows.size());
		until("the host's map", () -> this.model.mapReady());
		// The host is ready by being the host: alone in the lobby it can start at once.
		assertEquals(1, this.model.lobby().readyHumans);
		assertTrue(this.model.lobby().mine.ready);
		assertTrue(this.model.lobby().canStart());
		assertEquals(LanLobbyView.HostAction.START, this.model.lobby().hostAction());
		assertEquals(LanLauncherModel.Mode.LOBBY, this.model.mode());

		// While the lobby stands no other game starts, and the lobby's own game does.
		final LaunchRequest custom = new LaunchRequest();
		custom.customMap = "x";
		final LaunchGuard.Blocked blocked = LaunchGuard.check(custom);
		assertNotNull(blocked);
		assertTrue(blocked.hosting());
		assertSame(this.model.session(), blocked.lanSession);

		joinGuest(this.model.session().host().port());
		until("the guest in the lobby", () -> this.model.lobby().humans == 2);
		assertTrue(this.model.chat().stream().anyMatch(l -> l.system && l.text.equals("Jaina has joined the game.")));
		assertFalse(this.model.lobby().canStart());

		until("the guest's map", () -> this.guestClient != null && this.guestClient.mapState() == LanClient.MAP_READY);
		assertEquals(2, this.model.lobby().humans);
		assertEquals(1, this.model.lobby().readyHumans);
		assertEquals(LanLobbyView.HostAction.WAIT, this.model.lobby().hostAction());
		this.model.hostPrimary();
		assertEquals(LanLauncherModel.Mode.LOBBY, this.model.mode());
		this.guestClient.setReady(true);
		until("everybody ready", () -> this.model.lobby().canStart());
		assertEquals(2, this.model.lobby().readyHumans);
		assertEquals(LanLobbyView.HostAction.START, this.model.lobby().hostAction());
		this.guestClient.setReady(false);
		until("the guest not ready", () -> !this.model.lobby().canStart());
		assertEquals(LanLobbyView.HostAction.WAIT, this.model.lobby().hostAction());
		// The host cannot take its own mark away.
		this.model.setReady(false);
		this.guestClient.setReady(true);
		until("everybody ready again", () -> this.model.lobby().canStart());
		assertTrue(this.model.lobby().mine.ready);
		assertTrue(lastGuestLobby().slots.stream().filter(sl -> sl.participantId == lastGuestLobby().ownerId)
				.allMatch(sl -> sl.ready));

		this.guestClient.chat(LanProtocol.CHAT_ALL, "glhf");
		until("the chat", () -> this.model.chat().stream().anyMatch(l -> !l.system && l.text.equals("glhf")));
		assertEquals("Jaina", this.model.chat().get(this.model.chat().size() - 1).from);

		this.model.startGame();
		until("the countdown", () -> this.model.mode() == LanLauncherModel.Mode.COUNTDOWN
				|| this.model.mode() == LanLauncherModel.Mode.LOADING);
		until("the loading", () -> this.model.mode() == LanLauncherModel.Mode.LOADING);
		until("the engine call", () -> !this.launched.isEmpty());
		final LaunchRequest request = this.launched.get(0);
		assertEquals(LaunchRequest.SOURCE_LAN, request.source());
		assertTrue(request.mapFile.endsWith("Echo.w3x"));
		assertNull(LaunchGuard.check(request));
		until("the guest's start", () -> this.guestStart != null);
		assertEquals(2, LanLauncherModel.slotsOf(this.model.setup()).split(";").length);
		assertTrue(LanLauncherModel.slotsOf(this.model.setup()).startsWith("0:USER:"));
	}

	@Test
	void theHostRemovesAnotherPlayerAndNeverItself() throws Exception {
		this.model = new LanLauncherModel(this.env);
		this.model.kickPlayer(2);
		assertNull(this.model.create(settings()));
		until("the lobby", () -> this.model.mode() == LanLauncherModel.Mode.LOBBY && this.model.lobby() != null);
		joinGuest(this.model.session().host().port());
		until("the guest in the lobby", () -> this.model.lobby().humans == 2);
		final LanLobbyView.Row row = this.model.lobby().rows.stream().filter(r -> "Jaina".equals(r.name)).findFirst()
				.get();
		assertTrue(row.kickable);
		assertFalse(this.model.lobby().mine.kickable);
		this.model.kickPlayer(this.model.lobby().mine.participantId);
		this.model.kickPlayer(row.participantId);
		until("the seat free again", () -> this.model.lobby().humans == 1);
		assertEquals(LanLobbyView.OPEN, this.model.lobby().rows.get(row.slot).kind);
		assertNotNull(this.model.lobby().mine);
		until("the guest told", () -> this.guestKicked != null);
		// The player asked about has left meanwhile, and nobody else is removed for it.
		this.model.kickPlayer(row.participantId);
		assertEquals(LanLauncherModel.Mode.LOBBY, this.model.mode());
	}

	@Test
	void theHostSetsAComputerAndChangesTheMapInTheLobby() throws Exception {
		this.model = new LanLauncherModel(this.env);
		final LanLauncherModel.CreateSettings first = settings();
		first.map.title = "Echo Isles";
		assertNull(this.model.create(first));
		until("the lobby", () -> this.model.lobby() != null);
		assertEquals("Echo Isles", this.model.lobby().mapLabel());
		assertTrue(this.model.lobby().title().contains("Echo Isles"));

		this.model.hostSlot(2, LanProtocol.ACTION_COMPUTER, 1);
		until("the computer", () -> this.model.lobby().rows.get(2).kind == LanLobbyView.COMPUTER);
		final LanLobbyView.Row computer = this.model.lobby().rows.get(2);
		assertTrue(computer.editable, "the host edits a computer's row");
		this.model.lobby().choose(this.model, computer, 3, 1, 9, 80);
		until("the setup", () -> this.model.lobby().rows.get(2).race == 3);
		assertEquals(9, this.model.lobby().rows.get(2).color);
		assertEquals(80, this.model.lobby().rows.get(2).handicap);

		final LanLauncherModel.CreateSettings second = settings();
		second.map.name = "Six.w3x";
		second.map.title = "";
		second.maxSlots = 6;
		second.syncWarning = true;
		assertNull(this.model.changeMap(second));
		until("six slots", () -> this.model.lobby().rows.size() == 6);
		assertEquals("Six.w3x", this.model.lobby().mapLabel(), "without its own name the file's shows");
		assertTrue(this.model.lobby().syncWarning);
		assertEquals(LanLobbyView.COMPUTER, this.model.lobby().rows.get(2).kind);

		final LanLauncherModel.CreateSettings none = new LanLauncherModel.CreateSettings();
		assertEquals(LanText.mapChangeFailed(), this.model.changeMap(none));
	}

	private boolean unreadable;
	/** How often the map file grows while it is read. */
	private int writesLeft;

	@Test
	void aGameDoesNotStartOnAMapFileThatHasChangedSinceItWasAnnounced() throws Exception {
		this.model = new LanLauncherModel(this.env);
		final LanLauncherModel.CreateSettings first = settings();
		assertNull(this.model.create(first));
		until("the lobby", () -> (this.model.lobby() != null) && this.model.mapReady());
		joinGuest(this.model.session().host().port());
		until("the guest", () -> (lastGuestLobby() != null) && (this.guestClient.mapState() == LanClient.MAP_READY));
		this.guestClient.setReady(true);
		until("a lobby that can start", () -> this.model.hostCanStart());

		final byte[] changed = java.nio.file.Files.readAllBytes(first.mapFile.toPath());
		changed[changed.length - 1]++;
		java.nio.file.Files.write(first.mapFile.toPath(), changed);
		first.mapFile.setLastModified(first.mapFile.lastModified() + 5000);
		this.unreadable = true;
		this.model.startGame();
		until("a word about it", () -> this.model.chat().stream().anyMatch(l -> l.text.equals(LanText.mapChangeFailed())));
		this.unreadable = false;
		this.writesLeft = 3;
		this.model.startGame();
		until("the map as it is now", () -> lastGuestLobby().map.crc32 != first.map.crc32);
		assertEquals(0, this.writesLeft);
		assertEquals(changed.length + 300, lastGuestLobby().map.size);
		assertEquals(LanLauncherModel.Mode.LOBBY, this.model.mode());
		assertTrue(this.launched.isEmpty());
	}

	@Test
	void aGameThatCannotBeCreatedIsToldInTheLaunchersWords() throws Exception {
		this.model = new LanLauncherModel(this.env);
		final LanLauncherModel.CreateSettings taken = settings();
		final List<ServerSocket> others = new ArrayList<>();
		try {
			taken.port = takePorts(others);
			assertEquals("The game cannot be created: no network port could be opened for it.", this.model.create(taken));
		}
		finally {
			for (final ServerSocket other : others) {
				other.close();
			}
		}
		assertFalse(this.model.inSession());

		final LanLauncherModel.CreateSettings unknown = settings();
		unknown.map = null;
		assertEquals("The game cannot be created.", this.model.create(unknown));
		assertFalse(this.model.inSession());
		assertNull(LanSessions.current());
	}

	/** Takes every port a host that starts at the answered one tries. */
	private static int takePorts(final List<ServerSocket> taken) throws Exception {
		for (int first = 20000; first < 30000; first += LanProtocol.PORT_TRIES) {
			try {
				for (int i = 0; i < LanProtocol.PORT_TRIES; i++) {
					taken.add(new ServerSocket(first + i));
				}
				return first;
			}
			catch (final java.net.BindException e) {
				for (final ServerSocket socket : taken) {
					socket.close();
				}
				taken.clear();
			}
		}
		throw new AssertionError("no free ports to take");
	}

	@Test
	void aRefusalWithoutAReasonOfItsOwnIsNotToldInTheHostsWords() {
		for (final int reason : new int[] { LanProtocol.REJECT_BAD_HELLO, LanProtocol.REJECT_NOT_HOST, 99 }) {
			assertEquals("The host refused the connection",
					LanText.reject(new LanMessages.Reject(reason, "Unknown rejoin key")));
		}
	}

	@Test
	void aLobbyIsNotMadeOnAMapTheEngineCannotPlay() throws Exception {
		this.model = new LanLauncherModel(this.env);
		final LanLauncherModel.CreateSettings lua = settings();
		lua.issue = MapIssue.LUA;
		assertEquals("This map uses a Lua script, and the Lua library is not available on this system.", this.model.create(lua));
		assertFalse(this.model.inSession());
		assertNull(LanSessions.current());

		assertNull(this.model.create(settings()));
		until("the lobby", () -> this.model.lobby() != null);
		final LanLauncherModel.CreateSettings sealed = settings();
		sealed.issue = MapIssue.PROTECTED;
		assertEquals(LanText.mapIssue(MapIssue.PROTECTED), this.model.changeMap(sealed));
		assertEquals(LanLauncherModel.Mode.LOBBY, this.model.mode());
	}

	@Test
	void aPlayerCannotReadyOnAMapTheEngineCannotPlay() throws Exception {
		this.mapIssueAnswer = MapIssue.LUA;
		this.model = new LanLauncherModel(this.env);
		assertNull(this.model.create(settings()));
		until("the map's issue", () -> this.model.mapIssue() == MapIssue.LUA);
		assertTrue(this.model.mapReady());
		assertFalse(this.model.canReady());
		assertTrue(this.model.chat().stream()
				.anyMatch(l -> l.system && l.text.equals(LanText.mapIssue(MapIssue.LUA))));
		assertEquals(LanText.mapIssue(MapIssue.LUA), this.model.takeMapFailure());
		assertEquals(LanText.mapIssueTitle(), this.model.mapFailureTitle());
		assertNull(this.model.takeMapFailure());
		this.model.setReady(true);
		this.model.hostPrimary();
		this.model.startGame();
		assertFalse(this.model.hostCanStart());
		assertEquals(LanLauncherModel.Mode.LOBBY, this.model.mode());
		assertTrue(this.launched.isEmpty());
	}

	@Test
	void aReadyMapWithoutAFileIsNotAskedAbout() throws Exception {
		this.model = new LanLauncherModel(this.env);
		assertNull(this.model.create(settings()));
		until("the lobby", () -> this.model.lobby() != null);
		final java.lang.reflect.Field field = LanLauncherModel.class.getDeclaredField("listener");
		field.setAccessible(true);
		final LanClient.Listener listener = (LanClient.Listener) field.get(this.model);
		listener.onMapState(LanClient.MAP_DOWNLOADING, null, null, 0);
		this.askedAboutNoMap = false;
		listener.onMapState(LanClient.MAP_READY, null, null, 0);
		until("the posted answers", () -> this.posted.isEmpty());
		assertFalse(this.askedAboutNoMap);
		assertEquals(MapIssue.NONE, this.model.mapIssue());
	}

	@Test
	void aMapCheckThatGetsNoAnswerKeepsThePlayerFromReadyingWithAMessage() throws Exception {
		this.mapIssueAnswer = null;
		this.model = new LanLauncherModel(this.env);
		assertNull(this.model.create(settings()));
		final String text = LanText.mapFailed(net.warsmash.lan.client.MapDownload.FAIL_IO);
		until("the refusal", () -> this.model.chat().stream().anyMatch(l -> l.system && l.text.equals(text)));
		assertFalse(this.model.canReady());
		assertEquals(text, this.model.takeMapFailure());
		assertEquals(LanText.mapFailedTitle(), this.model.mapFailureTitle());
	}

	@Test
	void aMapTheLauncherRefusesLeavesTheLobbyWithItsReason() throws Exception {
		this.model = new LanLauncherModel(this.env);
		assertNull(this.model.create(settings()));
		until("the lobby", () -> this.model.lobby() != null);
		this.model.launchRefused(MapIssue.LUA);
		assertFalse(this.model.inSession());
		assertNull(LanSessions.current());
		assertEquals(LanText.mapIssue(MapIssue.LUA), this.model.takeError());
	}

	@Test
	void aMapIsToldFromTheHostByItsContent() throws Exception {
		final File file = map();
		final LanData.MapInfo info = this.env.mapIndex().describe(file);
		assertFalse(info.sha256.length == 0);
		this.env.mapIndex().addRoot(file.getParentFile());
		assertNotNull(this.env.mapIndex().find(info));
		final LanData.MapInfo other = new LanData.MapInfo();
		other.name = info.name;
		other.size = info.size;
		other.sha256 = new byte[32];
		other.crc32 = 5;
		assertNull(this.env.mapIndex().find(other), "a map of the same name and another content is not the map");
	}

	@Test
	void theControlSchemeReachesTheOthersAtOnce() throws Exception {
		this.model = new LanLauncherModel(this.env);
		assertNull(this.model.create(settings()));
		until("the lobby", () -> this.model.lobby() != null);
		joinGuest(this.model.session().host().port());
		until("the guest sees the lobby", () -> lastGuestLobby() != null && lastGuestLobby().slots.get(1).kind
				== LanProtocol.SLOT_HUMAN);
		assertEquals(LanProtocol.CONTROL_TOUCH, lastGuestLobby().slots.get(0).controlScheme);
		LanSessions.onControlSchemeChanged(ControlScheme.MOUSE_KEYBOARD);
		until("the host's mark", () -> lastGuestLobby().slots.get(0).controlScheme == LanProtocol.CONTROL_KBM);
		until("the model's own view", () -> this.model.lobby().rows.get(0).keyboardAndMouse);
		assertTrue(this.model.chat().stream().anyMatch(l -> l.text.equals("Thrall now uses keyboard and mouse.")));
	}

	@Test
	void changesWhileAnotherPageIsShownMakeTheButtonFlash() throws Exception {
		this.model = new LanLauncherModel(this.env);
		assertNull(this.model.create(settings()));
		until("the lobby", () -> this.model.lobby() != null);
		this.model.pageShown();
		this.model.pageHidden();
		assertFalse(this.model.attention().isUnseen());
		joinGuest(this.model.session().host().port());
		until("the guest", () -> this.model.lobby().humans == 2);
		assertTrue(this.model.attention().isUnseen());
		this.model.pageShown();
		assertFalse(this.model.attention().isUnseen());
	}

	@Test
	void theJoinListRedrawsWhenTheSameGameIsFoundAgainAfterLeaving() throws Exception {
		final LanSession other = new LanSession(new LanTimings(), this.network);
		try {
			final net.warsmash.lan.host.LanHost.Config hc = new net.warsmash.lan.host.LanHost.Config();
			hc.engineVersion = "test";
			hc.buildCommit = "abc";
			hc.dataChecksum = 7;
			hc.options.gameName = "Other Game";
			hc.map = this.env.mapIndex().describe(map());
			hc.mapFile = map();
			hc.maxSlots = 4;
			hc.port = 0;
			hc.commandValidator = new com.etheller.warsmash.lan.LanCommandValidator();
			other.openHost(hc);
			other.announce();

			this.model = new LanLauncherModel(this.env);
			this.model.showJoin();
			until("the game in the list", () -> {
				this.model.update(0);
				return rowOf(other) != null;
			});
			// the list settles: the game's map is checked in the background and its row changes once
			until("the list settled", () -> {
				this.model.update(0);
				return (rowOf(other) != null) && rowOf(other).mapFromHost;
			});
			// What leaving a lobby does to the list: the search stops, and starts again with the page showing nothing.
			this.model.pageHidden();
			assertTrue(this.model.games().isEmpty());
			final int shown = this.model.version();
			this.model.pageShown();
			// on a quick network the host has answered before the page's first look at the list
			final java.lang.reflect.Field field = LanLauncherModel.class.getDeclaredField("browser");
			field.setAccessible(true);
			final LanBrowser browser = (LanBrowser) field.get(this.model);
			final int port = other.host().port();
			until("the host's answer", () -> browser.games().stream().anyMatch(g -> g.info.tcpPort == port));
			until("the game in the list again", () -> {
				this.model.update(0);
				return rowOf(other) != null;
			});
			assertTrue(this.model.version() != shown, "the page is told that the list changed");
		}
		finally {
			other.close();
		}
	}

	private LanSession hostElsewhere() throws Exception {
		final LanSession other = new LanSession(new LanTimings(), this.network);
		final net.warsmash.lan.host.LanHost.Config hc = new net.warsmash.lan.host.LanHost.Config();
		hc.engineVersion = "test";
		hc.buildCommit = "abc";
		hc.dataChecksum = 7;
		hc.options.gameName = "Other Game";
		hc.map = new LanMapIndex(null, this.tmp.resolve("other").toFile()).describe(map());
		hc.mapFile = map();
		hc.maxSlots = 4;
		hc.port = 0;
		hc.commandValidator = new com.etheller.warsmash.lan.LanCommandValidator();
		other.openHost(hc);
		other.announce();
		return other;
	}

	/** The picture the list shows of the other host's game, once there is one. */
	private ArgbImage pictureInTheList(final LanSession other) throws Exception {
		this.model = new LanLauncherModel(this.env);
		this.model.showJoin();
		until("the picture", () -> {
			this.model.update(0);
			return (rowOf(other) != null) && (this.model.picture(rowOf(other)) != null);
		});
		return this.model.picture(rowOf(other));
	}

	@Test
	void theListShowsThePictureOfAMapOfThePlayersOwn() throws Exception {
		final LanSession other = hostElsewhere();
		try {
			this.env.mapIndex().addRoot(map().getParentFile());
			assertSame(this.pictureInMap, pictureInTheList(other));
			assertEquals(List.of(map()), this.picturesRead);
			assertNull(rowOf(other).found.picture, "the host was not asked");
		}
		finally {
			other.close();
		}
	}

	@Test
	void theListShowsThePictureOfAMapInTheGameData() throws Exception {
		final LanSession other = hostElsewhere();
		try {
			final File file = map();
			this.env.mapIndex().setVirtualMaps(new LanMapIndex.VirtualMaps() {
				@Override
				public List<String> pathsNamed(final String fileName) {
					return fileName.equals("Echo.w3x") ? List.of("Maps\\Echo.w3x") : List.of();
				}

				@Override
				public List<String> pathsOfSize(final long size) {
					return List.of();
				}

				@Override
				public File extract(final String path) {
					return file;
				}

				@Override
				public long stamp() {
					return 1;
				}
			});
			assertSame(this.pictureInMap, pictureInTheList(other));
			assertEquals(List.of(file), this.picturesRead);
		}
		finally {
			other.close();
		}
	}

	@Test
	void theListShowsThePictureTheHostSendsOfAnUnknownMap() throws Exception {
		final LanSession other = hostElsewhere();
		try {
			final ArgbImage sent = picture(64);
			other.setMapPicture(this.env.mapIndex().describe(map()).crc32, net.warsmash.lan.maps.MapPicture.encode(64, 64,
					com.etheller.warsmash.launcher.LauncherImages.pixels(sent)));
			final ArgbImage shown = pictureInTheList(other);
			assertEquals(64, shown.getWidth());
			assertEquals(0xFFFF0000, shown.getRGB(0, 0));
			assertEquals(0xFF0000FF, shown.getRGB(63, 63));
			assertTrue(this.picturesRead.isEmpty());
			final int version = this.model.version();
			assertSame(shown, this.model.picture(rowOf(other)));
			assertEquals(version, this.model.version(), "the page is not redrawn again and again");
		}
		finally {
			other.close();
		}
	}

	@Test
	void aHostGivesThePictureOfItsMapToWhoAsks() throws Exception {
		this.model = new LanLauncherModel(this.env);
		assertNull(this.model.create(settings()));
		until("the lobby", () -> this.model.lobby() != null);
		final int port = this.model.session().host().port();
		final LanBrowser browser = new LanBrowser(this.network, new LanTimings());
		try {
			browser.start();
			final java.util.function.Supplier<net.warsmash.lan.transport.LanDiscovery.Found> game = () -> {
				for (final net.warsmash.lan.transport.LanDiscovery.Found g : browser.games()) {
					if (g.info.tcpPort == port) {
						return g;
					}
				}
				return null;
			};
			until("the game", () -> game.get() != null);
			browser.requestPicture(game.get().info.gameId);
			until("the picture", () -> (game.get() != null) && (game.get().picture != null));
			final net.warsmash.lan.maps.MapPicture got = net.warsmash.lan.maps.MapPicture.decode(game.get().picture);
			assertEquals(128, got.width);
			assertEquals(0xFFFF0000, got.pixels[0]);
			assertEquals(1, this.picturesRead.size());
		}
		finally {
			browser.close();
		}
	}

	@Test
	void leavingEndsTheSessionAndFreesTheGuard() throws Exception {
		this.model = new LanLauncherModel(this.env);
		assertNull(this.model.create(settings()));
		until("the lobby", () -> this.model.lobby() != null);
		assertNotNull(LanSessions.current());
		this.model.leave();
		assertNull(LanSessions.current());
		assertFalse(this.model.inSession());
		assertEquals(LanLauncherModel.Mode.JOIN, this.model.mode());
	}

	@Test
	void anOpenLobbyEndsWithTheLauncher() throws Exception {
		this.model = new LanLauncherModel(this.env);
		assertNull(this.model.create(settings()));
		until("the lobby", () -> this.model.lobby() != null);
		this.model.launcherClosed();
		assertNull(LanSessions.current());
		assertFalse(this.model.inSession());
		this.model.launcherClosed();
		assertEquals(LanLauncherModel.Mode.JOIN, this.model.mode());
	}

	@Test
	void leavingDoesNotHangOnTheLateDisconnect() throws Exception {
		this.model = new LanLauncherModel(this.env);
		assertNull(this.model.create(settings()));
		until("the lobby", () -> (this.model.lobby() != null) && (this.model.lobby().mine != null));
		assertEquals(5, this.model.lobby().mine.portrait);
		this.model.leave();
		// the closed session's last word reaches the page's thread after the loop has stopped
		org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(5), () -> {
			Runnable r;
			while ((r = this.posted.poll()) != null) {
				r.run();
			}
		});
	}

	@Test
	void aRefusedJoinFromTheListIsSaidOnThePage() throws Exception {
		final LanSession other = new LanSession(new LanTimings(), this.network);
		try {
			final net.warsmash.lan.host.LanHost.Config hc = new net.warsmash.lan.host.LanHost.Config();
			hc.engineVersion = "test";
			hc.buildCommit = "abc";
			hc.dataChecksum = 8;
			hc.options.gameName = "Other Data";
			hc.map = this.env.mapIndex().describe(map());
			hc.mapFile = map();
			hc.maxSlots = 4;
			hc.port = 0;
			hc.commandValidator = new com.etheller.warsmash.lan.LanCommandValidator();
			other.openHost(hc);
			other.announce();

			this.model = new LanLauncherModel(this.env);
			this.model.showJoin();
			until("the game in the list", () -> {
				this.model.update(0);
				return rowOf(other) != null;
			});
			this.model.join(rowOf(other));
			until("the refusal", () -> !this.model.inSession());
			final String refused = LanText.reject(new LanMessages.Reject(LanProtocol.REJECT_DATA, ""));
			assertEquals(refused, this.model.takeError());
			assertEquals(LanLauncherModel.Mode.JOIN, this.model.mode());

			// From the Join by IP dialog the refusal stays in the dialog.
			this.model.joinByIp("127.0.0.1:" + other.host().port());
			until("the refusal by address", () -> !this.model.inSession() && this.model.ipError() != null);
			assertEquals(refused, this.model.ipError());
			assertNull(this.model.takeError());
		}
		finally {
			other.close();
		}
	}

	/** Seats 0 and 1 against seats 2 and 3. */
	private static MapSeats twoForces() {
		final MapSeats seats = new MapSeats();
		seats.customForces = true;
		for (int id = 0; id < 4; id++) {
			seats.team[id] = id / 2;
		}
		return seats;
	}

	/** A game on this machine for the model to join as the second player. */
	private LanSession otherHost() throws Exception {
		return otherHost(twoForces());
	}

	private LanSession otherHost(final MapSeats seats) throws Exception {
		final LanSession other = new LanSession(new LanTimings(), this.network);
		final LanHost.Config hc = new LanHost.Config();
		hc.engineVersion = "test";
		hc.buildCommit = "abc";
		hc.dataChecksum = 7;
		hc.options.gameName = "Other Game";
		// An index of its own, as on another device, that knows the map: with the launcher's both would download it into
		// the same file.
		final LanMapIndex index = new LanMapIndex(null, this.tmp.resolve("other").toFile())
				.addRoot(this.tmp.resolve("maps").toFile());
		hc.mapFile = map();
		hc.map = index.describe(hc.mapFile);
		hc.maxSlots = 4;
		hc.seats = seats;
		hc.port = 0;
		hc.commandValidator = new com.etheller.warsmash.lan.LanCommandValidator();
		other.openHost(hc);
		final LanClient.Config c = new LanClient.Config();
		c.engineVersion = "test";
		c.buildCommit = "abc";
		c.dataChecksum = 7;
		c.playerName = "Host";
		c.events = Runnable::run;
		c.mapIndex = index;
		final LanClient client = other.connect(c, new InetSocketAddress("127.0.0.1", other.host().port()));
		until("the host's own player", () -> client.participantId() != LanProtocol.NO_PARTICIPANT);
		return other;
	}

	@Test
	void aPlayerWhoMovesToAFreeSeatHasItsTeamAndColor() throws Exception {
		final LanSession other = otherHost(null);
		try {
			this.model = new LanLauncherModel(this.env);
			this.model.joinByIp("127.0.0.1:" + other.host().port());
			until("the lobby", () -> this.model.mapReady() && (this.model.lobby() != null)
					&& (this.model.lobby().mine != null));
			final int before = this.model.lobby().mine.slot;
			this.model.slotRequest(before, 2, before, before, 80);
			until("the choices", () -> this.model.lobby().mine.handicap == 80);
			this.model.takeSlot(3);
			until("the other seat", () -> this.model.lobby().mine.slot == 3);
			final LanLobbyView.Row mine = this.model.lobby().mine;
			assertEquals(3, mine.team);
			assertEquals(3, mine.color);
			assertEquals(2, mine.race);
			assertEquals(80, mine.handicap);
		}
		finally {
			other.close();
		}
	}

	@Test
	void aPlayerWhoTakesTheLobbyOverKnowsTheForcesOfItsMap() throws Exception {
		final LanSession other = otherHost();
		try {
			this.model = new LanLauncherModel(this.env);
			this.model.joinByIp("127.0.0.1:" + other.host().port());
			until("the map", () -> this.model.mapReady() && (this.model.lobby() != null));
			assertEquals(1, this.seatQuestions.size(), "the file is read once");
			this.seatQuestions.get(0).accept(twoForces());
		}
		finally {
			other.close();
		}
		final LanClient client = this.model.session().client();
		final LanMessages.LobbyState[] lobby = new LanMessages.LobbyState[1];
		final boolean[] welcomed = new boolean[1];
		this.model.session().addListener(new LanClient.Listener() {
			@Override
			public void onWelcome(final LanMessages.Welcome welcome) {
				// The last lobby of the host that left names the new owner too, before there is a connection to its host.
				lobby[0] = null;
				welcomed[0] = true;
			}

			@Override
			public void onLobby(final LanMessages.LobbyState state) {
				lobby[0] = state;
			}
		});
		until("the lobby taken over", () -> this.model.isHosting() && welcomed[0] && (lobby[0] != null)
				&& (lobby[0].ownerId == client.participantId())
				&& (lobby[0].slots.get(1).participantId == client.participantId()));
		// The lobby asks for a seat with the team the player had.
		client.slotRequest(3, 0, 0, 1, 100);
		until("the other seat", () -> lobby[0].slots.get(3).participantId == client.participantId());
		assertEquals(1, lobby[0].slots.get(3).team);
		assertEquals(0, lobby[0].slots.get(1).team);
		assertEquals(1, this.seatQuestions.size(), "the file is read once");
	}

	@Test
	void theForcesOfAMapAreForgottenWhenTheLobbyChangesTheMap() throws Exception {
		final LanSession other = otherHost();
		try {
			this.model = new LanLauncherModel(this.env);
			this.model.joinByIp("127.0.0.1:" + other.host().port());
			until("the map", () -> this.model.mapReady());
			final LanHost.Config next = (LanHost.Config) field("template").get(this.model);
			final LanClient.Listener listener = (LanClient.Listener) field("listener").get(this.model);
			final MapSeats first = twoForces();
			this.seatQuestions.get(0).accept(first);
			assertSame(first, next.seats);

			// The map found again after a reconnection is the same one.
			final LanData.MapInfo map = this.env.mapIndex().describe(map());
			listener.onMapState(LanClient.MAP_CHECKING, map, null, 0);
			listener.onMapState(LanClient.MAP_READY, map, map(), 0);
			assertSame(first, next.seats);
			assertEquals(1, this.seatQuestions.size());

			final LanData.MapInfo changed = new LanData.MapInfo();
			changed.name = "Other.w3x";
			listener.onMapState(LanClient.MAP_CHECKING, changed, null, 0);
			assertNull(next.seats);
			listener.onMapState(LanClient.MAP_READY, changed, map(), 0);
			assertEquals(2, this.seatQuestions.size());
			// The answer about the map before comes late.
			this.seatQuestions.get(0).accept(first);
			assertNull(next.seats);
			// A map without forces leaves the freed seats on the teams they have, as when nothing is known of it.
			this.seatQuestions.get(1).accept(new MapSeats());
			assertNull(next.seats);
			final MapSeats second = twoForces();
			this.seatQuestions.get(1).accept(second);
			assertSame(second, next.seats);
		}
		finally {
			other.close();
		}
	}

	private static java.lang.reflect.Field field(final String name) throws Exception {
		final java.lang.reflect.Field field = LanLauncherModel.class.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}

	private static byte[] mapInfoWithTwoForces() throws Exception {
		final java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
		final com.google.common.io.LittleEndianDataOutputStream out = new com.google.common.io.LittleEndianDataOutputStream(
				bytes);
		out.writeInt(18);
		out.writeInt(1);
		out.writeInt(6034);
		// name, author, description, recommended players
		out.write(new byte[4]);
		// camera bounds, their complements, playable size
		out.write(new byte[(8 + 4 + 2) * 4]);
		out.writeInt(com.etheller.warsmash.parsers.w3x.w3i.War3MapW3iFlags.USE_CUSTOM_FORCES);
		out.write('L');
		out.writeInt(-1);
		// loading screen texts, data set, prologue texts
		out.write(new byte[3 + 4 + 3]);
		out.writeInt(2);
		for (final int player : new int[] { 1, 4 }) {
			out.writeInt(player);
			out.writeInt(1);
			out.writeInt(1);
			out.writeInt(0);
			out.write(0);
			// start place, ally priorities
			out.write(new byte[4 * 4]);
		}
		out.writeInt(2);
		for (final int player : new int[] { 1, 4 }) {
			out.writeInt(0);
			out.writeInt(1 << player);
			out.write(0);
		}
		return bytes.toByteArray();
	}

	@Test
	void theCatalogReadsTheSeatsOfAMapFile() throws Exception {
		final File data = Files.createDirectories(this.tmp.resolve("data")).toFile();
		final File map = Files.createDirectories(this.tmp.resolve("Forces.w3x")).toFile();
		Files.write(new File(map, "war3map.w3i").toPath(), mapInfoWithTwoForces());
		final com.etheller.warsmash.units.DataTable ini = new com.etheller.warsmash.units.DataTable(
				com.etheller.warsmash.util.StringBundle.EMPTY);
		ini.readTXT(new java.io.ByteArrayInputStream(("[DataSources]\nType00=Folder\nPath00=" + data.getPath() + "\n")
				.getBytes(java.nio.charset.StandardCharsets.UTF_8)), true);
		final GameCatalog catalog = new GameCatalog(ini, GameCatalog.dataKey(ini), this.tmp.resolve("Save").toFile(),
				() -> "Player", this.tmp.resolve("maps.txt").toFile(), this.posted::add,
				new com.etheller.warsmash.datasources.FolderDataSource(data.toPath()));
		try {
			final List<java.util.Optional<MapSeats>> answers = new ArrayList<>();
			catalog.mapSeats(map.getAbsolutePath(), seats -> answers.add(java.util.Optional.ofNullable(seats)));
			until("the seats", () -> answers.size() == 1);
			assertTrue(answers.get(0).get().customForces);
			assertEquals(0, answers.get(0).get().team[1]);
			assertEquals(1, answers.get(0).get().team[4]);
			catalog.mapSeats(this.tmp.resolve("Gone.w3x").toString(),
					seats -> answers.add(java.util.Optional.ofNullable(seats)));
			until("the answer about no map", () -> answers.size() == 2);
			assertFalse(answers.get(1).isPresent());
		}
		finally {
			catalog.close();
		}
	}

	@Test
	void addressesAreParsed() {
		assertEquals(new InetSocketAddress("192.168.1.40", 6112), LanLauncherModel.parseAddress("192.168.1.40"));
		assertEquals(new InetSocketAddress("192.168.1.40", 7000), LanLauncherModel.parseAddress(" 192.168.1.40:7000 "));
		assertNull(LanLauncherModel.parseAddress("192.168.1"));
		assertNull(LanLauncherModel.parseAddress("192.168.1.256"));
		assertNull(LanLauncherModel.parseAddress("192.168.1.4:0"));
		assertNull(LanLauncherModel.parseAddress("192.168.1.4:70000"));
		assertNull(LanLauncherModel.parseAddress("host.local"));
		assertNull(LanLauncherModel.parseAddress(null));
	}

	@Test
	void aBadAddressIsSaidInTheDialog() {
		this.model = new LanLauncherModel(this.env);
		this.model.joinByIp("nonsense");
		assertEquals(LanText.badAddress(), this.model.ipError());
		assertFalse(this.model.inSession());
	}

	@Test
	void textsMatchTheMockup() {
		assertEquals("Thrall's Game", LanText.defaultGameName("Thrall"));
		assertEquals(31, LanText.defaultGameName("AVeryLongProfileNameIndeed12345").length());
		assertEquals("Map from host · 63 % · 1.9 / 3.1 MB",
				LanText.mapProgress((long) (1.95 * 1024 * 1024), (int) (3.1 * 1024 * 1024)));
		final LanMessages.Reject version = new LanMessages.Reject(LanProtocol.REJECT_VERSION, "");
		version.hostVersion = "v0.4.3";
		assertEquals("Different version (host v0.4.3)", LanText.reject(version));
		version.hostVersion = LanText.buildLabel("0.5.132", "b078ced+");
		assertEquals("Different version (host 0.5.132 (b078ced+))", LanText.reject(version));
		assertEquals("0.5.132", LanText.buildLabel("0.5.132", ""));
		assertEquals("Game is full", LanText.reject(new LanMessages.Reject(LanProtocol.REJECT_FULL, "")));
		assertEquals("Game has started", LanText.reject(new LanMessages.Reject(LanProtocol.REJECT_STARTED, "")));
		assertEquals("Thrall has left. Jaina is now the host.", LanText.newHost("Thrall", "Jaina"));
		assertEquals("You are in a LAN lobby. Leave the lobby first.", LanText.blockText(false));
		assertEquals("You are hosting a LAN game. Leave the lobby first.", LanText.blockText(true));
		final List<String> lines = new ArrayList<>();
		lines.add(LanText.tag(true, false, false, null));
		lines.add(LanText.tag(false, true, false, null));
		lines.add(LanText.tag(false, false, true, "v0.4.1"));
		assertEquals("↻ in progress · Rejoin", lines.get(0));
		assertEquals("⇩ map from host", lines.get(1));
		assertEquals("other version (v0.4.1)", lines.get(2));
		final LanData.Options o = new LanData.Options();
		assertEquals("None", LanText.observers(o.observers));
	}
}
