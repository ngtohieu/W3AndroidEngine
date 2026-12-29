package net.warsmash.lan;

import static net.warsmash.lan.LanTestSupport.waitFor;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import net.warsmash.lan.protocol.LanCodec;
import net.warsmash.lan.protocol.LanMessage;
import net.warsmash.lan.protocol.LanMessages;
import net.warsmash.lan.client.LanClient;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.transport.DefaultLanNetwork;
import net.warsmash.lan.transport.LanDiscovery;
import net.warsmash.lan.transport.LanConnection;
import net.warsmash.lan.transport.LanLoop;
import net.warsmash.lan.transport.LanNetwork;

class LanDiscoveryTest {
	private final LanTestSupport env = new LanTestSupport();

	@AfterEach
	void tearDown() throws Exception {
		this.env.close();
		waitFor("network threads to end", 3000, () -> LanTestSupport.liveLanThreads().isEmpty());
	}

	private static int freeUdpPort() throws Exception {
		try (DatagramSocket s = new DatagramSocket(0)) {
			return s.getLocalPort();
		}
	}

	/** Pretends the only network is loopback, so "broadcast" reaches the other test node. */
	private static final class LoopbackNetwork extends DefaultLanNetwork {
		int acquired;
		int released;

		void changeNetwork() {
			networkChanged();
		}

		@Override
		public List<InetAddress> broadcastAddresses() {
			try {
				return Arrays.asList(InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 }));
			}
			catch (final java.net.UnknownHostException e) {
				throw new AssertionError(e);
			}
		}

		@Override
		public synchronized void acquireDiscoveryLock() {
			this.acquired++;
		}

		@Override
		public synchronized void releaseDiscoveryLock() {
			this.released++;
		}
	}

	private static final class Listener implements LanDiscovery.Listener {
		final List<LanDiscovery.Found> found = new CopyOnWriteArrayList<LanDiscovery.Found>();
		final List<Long> lost = new CopyOnWriteArrayList<Long>();

		@Override
		public void onGameFound(final LanDiscovery.Found game) {
			this.found.add(game);
		}

		@Override
		public void onGameLost(final long gameId) {
			this.lost.add(gameId);
		}
	}

	@Test
	void socketIsReopenedAfterANetworkChangeAndStillAnnouncesAndSearches() throws Exception {
		final int hostUdp = freeUdpPort();
		final int searchUdp = freeUdpPort();
		this.env.startHost();
		final LanLoop searchLoop = this.env.newLoop("searcher");
		final LoopbackNetwork hostNet = new LoopbackNetwork();
		final LoopbackNetwork searchNet = new LoopbackNetwork();
		final LanDiscovery hostDisc = new LanDiscovery(this.env.hostLoop, hostNet, hostUdp, searchUdp);
		final LanDiscovery searchDisc = new LanDiscovery(searchLoop, searchNet, searchUdp, hostUdp);
		final Listener l = new Listener();
		searchDisc.setListener(l);
		hostDisc.open();
		searchDisc.open();
		this.env.host.setDiscovery(hostDisc);
		waitFor("announcement", () -> !l.found.isEmpty());
		assertEquals(1, hostDisc.bindCount());
		assertEquals(1, searchDisc.bindCount());

		hostNet.changeNetwork();
		searchNet.changeNetwork();
		// the next send (or the periodic check) replaces the sockets on the same ports
		final int before = l.found.size();
		searchDisc.search();
		waitFor("host socket reopened", () -> hostDisc.bindCount() == 2);
		waitFor("searcher socket reopened", () -> searchDisc.bindCount() == 2);
		assertEquals(hostUdp, hostDisc.boundPort());
		assertEquals(searchUdp, searchDisc.boundPort());
		waitFor("announcement from the new socket", () -> l.found.size() > before + 1);
		searchDisc.search();
		searchDisc.searchAt(InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 }));

		// no change, no new socket; the lock is taken once and kept
		Thread.sleep(300);
		assertEquals(2, hostDisc.bindCount());
		assertEquals(1, hostNet.acquired);
		assertEquals(0, hostNet.released);
		searchDisc.close();
		hostDisc.close();
		waitFor("locks released", () -> searchNet.released == 1 && hostNet.released == 1);
	}

	@Test
	void hostIsFoundBySearchAndAnnouncementAndDisappears() throws Exception {
		final int hostUdp = freeUdpPort();
		final int searchUdp = freeUdpPort();
		this.env.startHost();
		final LanLoop searchLoop = this.env.newLoop("searcher");
		final LoopbackNetwork hostNet = new LoopbackNetwork();
		final LoopbackNetwork searchNet = new LoopbackNetwork();
		final LanDiscovery hostDisc = new LanDiscovery(this.env.hostLoop, hostNet, hostUdp, searchUdp);
		final LanDiscovery searchDisc = new LanDiscovery(searchLoop, searchNet, searchUdp, hostUdp);
		final Listener l = new Listener();
		searchDisc.setListener(l);
		hostDisc.open();
		searchDisc.open();
		assertEquals(hostUdp, hostDisc.boundPort());
		assertEquals(1, hostNet.acquired);

		this.env.host.setDiscovery(hostDisc);
		waitFor("announcement", () -> !l.found.isEmpty());
		final LanDiscovery.Found f = l.found.get(0);
		assertEquals(this.env.host.gameId(), f.info.gameId);
		assertEquals("Test Game", f.info.gameName);
		assertEquals(this.env.port, f.info.tcpPort);
		assertEquals(LanProtocol.STATE_LOBBY, f.info.state);
		assertTrue(f.address.isLoopbackAddress());

		// lobby changes are announced right away
		final LanTestSupport.Node p = this.env.joinAndWait("Thrall");
		waitFor("host name", () -> {
			for (final LanDiscovery.Found g : searchDisc.games()) {
				if (g.info.hostName.equals("Thrall") && g.info.players == 1) {
					return true;
				}
			}
			return false;
		});
		assertEquals(1, searchDisc.games().size());

		// a SEARCH is answered even by a host that is not due to announce
		final int before = l.found.size();
		searchDisc.search();
		waitFor("reply to search", () -> l.found.size() > before);

		// a search sent to the host's own address is answered the same way
		final int beforeDirect = l.found.size();
		searchDisc.searchAt(InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 }));
		waitFor("reply to a search at the host's address", () -> l.found.size() > beforeDirect);

		// and the client can join the discovered game
		final LanTestSupport.Node viaDiscovery = this.env.join("Jaina");
		waitFor("welcome", () -> viaDiscovery.rec.welcome != null);
		assertEquals(p.rec.welcome.gameId, f.info.gameId);

		this.env.host.close();
		waitFor("game gone", () -> l.lost.contains(f.info.gameId));
		assertTrue(searchDisc.games().isEmpty());
		searchDisc.close();
		hostDisc.close();
		waitFor("locks released", () -> searchNet.released == 1 && hostNet.released == 1);
	}

	private static final class Pair implements AutoCloseable {
		final LanDiscovery host;
		final LanDiscovery searcher;
		final Listener l = new Listener();

		Pair(final LanTestSupport env, final LanDiscovery host, final int hostUdp, final int searchUdp)
				throws Exception {
			this.host = host;
			this.searcher = new LanDiscovery(env.newLoop("searcher"), new LoopbackNetwork(), searchUdp, hostUdp);
			this.searcher.setListener(this.l);
			this.searcher.open();
		}

		LanDiscovery.Found game() {
			final List<LanDiscovery.Found> games = this.searcher.games();
			return games.isEmpty() ? null : games.get(0);
		}

		@Override
		public void close() {
			this.searcher.close();
			if (this.host != null) {
				this.host.close();
			}
		}
	}

	private Pair announced(final int mapCrc32, final byte[] picture) throws Exception {
		final int hostUdp = freeUdpPort();
		final int searchUdp = freeUdpPort();
		this.env.startHost();
		final LanDiscovery host = new LanDiscovery(this.env.hostLoop, new LoopbackNetwork(), hostUdp, searchUdp);
		host.open();
		if (picture != null) {
			host.setPicture(mapCrc32, picture);
		}
		final Pair pair = new Pair(this.env, host, hostUdp, searchUdp);
		this.env.host.setDiscovery(host);
		waitFor("announcement", () -> pair.game() != null);
		return pair;
	}

	private static byte[] noise(final int length) {
		final byte[] bytes = new byte[length];
		new java.util.Random(length).nextBytes(bytes);
		return bytes;
	}

	@Test
	void thePictureOfTheMapComesInPartsWhenAskedFor() throws Exception {
		final int crc = LanTestSupport.hostConfig().map.crc32;
		final byte[] picture = noise(20000);
		try (Pair pair = announced(crc, picture)) {
			assertEquals(null, pair.game().picture, "nobody asked");
			final long start = System.nanoTime();
			pair.searcher.requestPicture(pair.game().info.gameId);
			waitFor("the picture", () -> pair.game().picture != null);
			System.out.println("picture of 20000 bytes after " + ((System.nanoTime() - start) / 1000000) + " ms");
			assertArrayEquals(picture, pair.game().picture);
			// it stays while the same map is announced
			final int before = pair.l.found.size();
			pair.searcher.search();
			waitFor("another announcement", () -> pair.l.found.size() > before);
			assertArrayEquals(picture, pair.game().picture);
		}
	}

	@Test
	void aMapWithoutAPictureIsAnsweredToo() throws Exception {
		try (Pair pair = announced(LanTestSupport.hostConfig().map.crc32, new byte[0])) {
			pair.searcher.requestPicture(pair.game().info.gameId);
			waitFor("the answer", () -> pair.game().picture != null);
			assertEquals(0, pair.game().picture.length);
		}
	}

	@Test
	void thePictureOfAnotherMapIsNotGiven() throws Exception {
		try (Pair pair = announced(LanTestSupport.hostConfig().map.crc32 + 1, noise(3000))) {
			pair.searcher.requestPicture(pair.game().info.gameId);
			Thread.sleep(700);
			assertEquals(null, pair.game().picture);
		}
	}

	/** A host written by hand: what it says to each question, and how often it was asked. */
	private static final class RawHost implements AutoCloseable {
		final DatagramSocket socket;
		final java.util.concurrent.atomic.AtomicInteger asked = new java.util.concurrent.atomic.AtomicInteger();

		RawHost(final DatagramSocket socket, final net.warsmash.lan.protocol.LanData.GameInfo info,
				final java.util.function.Function<LanCodec.PictureRequest, LanCodec.PicturePart[]> answer) {
			this.socket = socket;
			final Thread t = new Thread(() -> {
				final byte[] buf = new byte[2048];
				try {
					while (true) {
						final java.net.DatagramPacket p = new java.net.DatagramPacket(buf, buf.length);
						socket.receive(p);
						final LanCodec.Datagram d = LanCodec.decodeDatagram(buf, 0, p.getLength());
						if (d instanceof LanCodec.Search) {
							send(new LanCodec.GameAnnounce(info), p);
						}
						else if (d instanceof LanCodec.PictureRequest) {
							this.asked.incrementAndGet();
							for (final LanCodec.PicturePart part : answer.apply((LanCodec.PictureRequest) d)) {
								send(part, p);
							}
						}
					}
				}
				catch (final java.io.IOException | net.warsmash.lan.protocol.LanProtocolException e) {
					// closed
				}
			}, "raw-host");
			t.setDaemon(true);
			t.start();
		}

		private void send(final LanCodec.Datagram d, final java.net.DatagramPacket to)
				throws java.io.IOException, net.warsmash.lan.protocol.LanProtocolException {
			final byte[] b = LanCodec.encodeDatagram(d);
			this.socket.send(new java.net.DatagramPacket(b, b.length, to.getSocketAddress()));
		}

		@Override
		public void close() {
			this.socket.close();
		}
	}

	private Pair searching(final DatagramSocket host) throws Exception {
		this.env.timings.gameExpiryMs = 60000;
		final Pair pair = new Pair(this.env, null, host.getLocalPort(), freeUdpPort());
		pair.searcher.search();
		waitFor("announcement", () -> pair.game() != null);
		return pair;
	}

	private static net.warsmash.lan.protocol.LanData.GameInfo info() {
		final net.warsmash.lan.protocol.LanData.GameInfo info = new net.warsmash.lan.protocol.LanData.GameInfo();
		info.gameId = 77;
		info.mapCrc32 = 5;
		info.tcpPort = 6113;
		info.state = LanProtocol.STATE_LOBBY;
		return info;
	}

	@Test
	void aHostThatDoesNotKnowTheQuestionIsLeftAloneAfterAWhile() throws Exception {
		final DatagramSocket socket = new DatagramSocket(0);
		try (RawHost host = new RawHost(socket, info(), r -> new LanCodec.PicturePart[0]);
				Pair pair = searching(socket)) {
			for (int i = 0; i < 10; i++) {
				pair.searcher.requestPicture(77);
			}
			Thread.sleep(1300);
			assertTrue(host.asked.get() >= 2 && host.asked.get() <= 4, "asked " + host.asked);
			assertEquals(null, pair.game().picture);
		}
	}

	@Test
	void partsThatDoNotAddUpAreNotShown() throws Exception {
		final DatagramSocket socket = new DatagramSocket(0);
		final byte[] whole = new byte[LanProtocol.PICTURE_PART_BYTES];
		try (RawHost host = new RawHost(socket, info(), r -> new LanCodec.PicturePart[] {
				// of another map, a short one in the middle, one behind the end, then all of them with a wrong sum
				new LanCodec.PicturePart(77, 6, 1, 0, 1, whole), new LanCodec.PicturePart(77, 5, 1, 0, 2, new byte[9]),
				new LanCodec.PicturePart(77, 5, 1, 3, 2, whole), new LanCodec.PicturePart(77, 5, 1, 0, 2, whole),
				new LanCodec.PicturePart(77, 5, 1, 1, 2, whole) }); Pair pair = searching(socket)) {
			pair.searcher.requestPicture(77);
			waitFor("the end", () -> pair.game().picture != null);
			assertEquals(0, pair.game().picture.length);
		}
	}

	@Test
	void lostPartsAreAskedForAgain() throws Exception {
		final DatagramSocket socket = new DatagramSocket(0);
		final byte[] picture = noise(9000);
		final java.util.zip.CRC32 crc = new java.util.zip.CRC32();
		crc.update(picture);
		final java.util.concurrent.atomic.AtomicInteger n = new java.util.concurrent.atomic.AtomicInteger();
		try (RawHost host = new RawHost(socket, info(), r -> n.incrementAndGet() % 3 != 0 ? new LanCodec.PicturePart[0]
				: new LanCodec.PicturePart[] { new LanCodec.PicturePart(77, 5, (int) crc.getValue(), r.part, 9,
						Arrays.copyOfRange(picture, r.part * 1024, Math.min(9000, (r.part + 1) * 1024))) });
				Pair pair = searching(socket)) {
			pair.searcher.requestPicture(77);
			waitFor("the picture", () -> pair.game().picture != null);
			assertArrayEquals(picture, pair.game().picture);
		}
	}

	@Test
	void aHostThatGaveWayTakesItsGameBackAndAnnouncesNoOther() throws Exception {
		final int hostUdp = freeUdpPort();
		final int searchUdp = freeUdpPort();
		this.env.timings.hostGoneMs = 60000;
		this.env.startHost();
		final LanTestSupport.Node own = this.env.joinAndWait("Host");
		final LanTestSupport.Node a = this.env.joinAndWait("A");
		final LanTestSupport.Node b = this.env.joinAndWait("B");
		this.env.startGame(own, a, b);
		final LanLoop searchLoop = this.env.newLoop("searcher");
		final LanDiscovery hostDisc = new LanDiscovery(this.env.hostLoop, new LoopbackNetwork(), hostUdp, searchUdp);
		final LanDiscovery searchDisc = new LanDiscovery(searchLoop, new LoopbackNetwork(), searchUdp, hostUdp);
		final Listener l = new Listener();
		searchDisc.setListener(l);
		hostDisc.open();
		searchDisc.open();
		this.env.host.setDiscovery(hostDisc);
		waitFor("announcement", () -> !l.found.isEmpty());
		a.loop.shutdown();
		b.loop.shutdown();
		waitFor("the loss of both", () -> !this.env.host.hasOtherPlayersInGame());

		// B has taken the game over for A and itself
		final int id = b.client.participantId();
		own.loop.connect(new java.net.InetSocketAddress("127.0.0.1", this.env.port), 2000,
				new LanLoop.ConnectCallback() {
					@Override
					public void onConnected(final LanConnection c) {
						c.setListener(new LanConnection.Listener() {
							@Override
							public void onMessage(final LanConnection connection, final LanMessage m) {
								c.send(m);
							}

							@Override
							public void onClosed(final LanConnection connection, final String reason) {
							}
						});
						c.send(new LanMessages.HostChanged(id, 1));
						c.send(new LanMessages.Presence(own.client.participantId(), LanProtocol.PRESENCE_ABSENT));
						c.send(new LanMessages.Presence(a.client.participantId(), LanProtocol.PRESENCE_PLAYING));
						c.send(new LanMessages.Presence(id, LanProtocol.PRESENCE_PLAYING));
						c.send(new LanMessages.MigrateHello(id, b.rec.welcome.slotToken, 1,
								new java.util.ArrayList<net.warsmash.lan.protocol.LanData.CmdEntry>()));
					}

					@Override
					public void onFailed(final java.io.IOException error) {
					}
				});
		waitFor("the host gives way", () -> this.env.host.hasGivenWay());
		waitFor("the game is taken back", () -> l.lost.contains(this.env.host.gameId()));
		final int before = l.found.size();
		searchDisc.search();
		Thread.sleep(400);
		assertEquals(before, l.found.size(), "a dead game is announced");
		assertTrue(l.found.stream().allMatch(f -> f.info.tcpPort != 0));
		searchDisc.close();
		hostDisc.close();
	}

	@Test
	void aHostThatGaveWayGoesOnWhenTheOtherHostIsGoneBeforeItsPlayerGetsThere() throws Exception {
		this.env.startHost();
		final net.warsmash.lan.client.LanClient.Config config = LanTestSupport.clientConfig("Host");
		config.templateOnceGuest = LanTestSupport.hostConfig();
		config.reconnectMs = 20000;
		final java.util.concurrent.atomic.AtomicReference<net.warsmash.lan.host.LanHost> made = new java.util.concurrent.atomic.AtomicReference<net.warsmash.lan.host.LanHost>();
		final LanTestSupport.Node own = this.env.joinAt(config, new LanTestSupport.Recorder() {
			@Override
			public void onPromoted(final net.warsmash.lan.host.LanHost host) {
				made.set(host);
			}
		}, this.env.address());
		waitFor("the host's player", () -> own.rec.welcome != null);
		final LanTestSupport.Node a = this.env.joinAndWait("A");
		final LanTestSupport.Node b = this.env.joinAndWait("B");
		this.env.startGame(own, a, b);
		waitFor("some turns", () -> own.client.lastTurn() > 20);
		a.loop.shutdown();
		b.loop.shutdown();
		waitFor("the loss of both", () -> !this.env.host.hasOtherPlayersInGame());

		// A has taken the game over for B and itself, and both are gone as soon as this host has given way to it
		final int id = a.client.participantId();
		final java.net.ServerSocket nobody = new java.net.ServerSocket(0);
		final int port = nobody.getLocalPort();
		nobody.close();
		own.loop.connect(new java.net.InetSocketAddress("127.0.0.1", this.env.port), 2000,
				new LanLoop.ConnectCallback() {
					@Override
					public void onConnected(final LanConnection c) {
						c.setListener(new LanConnection.Listener() {
							@Override
							public void onMessage(final LanConnection connection, final LanMessage m) {
								c.send(m);
							}

							@Override
							public void onClosed(final LanConnection connection, final String reason) {
							}
						});
						c.send(new LanMessages.HostChanged(id, 1));
						c.send(new LanMessages.Presence(own.client.participantId(), LanProtocol.PRESENCE_ABSENT));
						c.send(new LanMessages.Presence(b.client.participantId(), LanProtocol.PRESENCE_PLAYING));
						c.send(new LanMessages.Presence(id, LanProtocol.PRESENCE_PLAYING));
						c.send(new LanMessages.MigrateHello(id, a.rec.welcome.slotToken, 1, 1,
								new java.util.ArrayList<net.warsmash.lan.protocol.LanData.CmdEntry>(), port));
					}

					@Override
					public void onFailed(final java.io.IOException error) {
					}
				});
		waitFor("the host gives way", () -> this.env.host.hasGivenWay());
		waitFor("a host again", () -> made.get() != null);
		final int from = own.client.lastTurn();
		waitFor("turns", () -> own.client.lastTurn() > from + 10);
		assertEquals(own.client.participantId(), own.client.hostId());
	}

	@Test
	void aHostThatMissesAPlayerAsksWhoeverAnnouncesItsGameToo() throws Exception {
		this.env.timings.hostGoneMs = 300;
		final int hostUdp = freeUdpPort();
		final int otherUdp = freeUdpPort();
		this.env.startHost();
		final LanTestSupport.Node own = this.env.joinAndWait("Host");
		final net.warsmash.lan.client.LanClient.Config config = LanTestSupport.clientConfig("A");
		config.hostTemplate = LanTestSupport.hostConfig();
		config.reconnectMs = 20000;
		final LanTestSupport.Node a = this.env.join(config);
		waitFor("A in the lobby", () -> a.rec.lobby != null && a.rec.lobby.members.size() > 0);
		final int listenPort = listenPortOf(a, a.client.participantId());
		this.env.startGame(own, a);
		final LanDiscovery hostDisc = new LanDiscovery(this.env.hostLoop, new LoopbackNetwork(), hostUdp, otherUdp);
		final LanDiscovery otherDisc = new LanDiscovery(this.env.newLoop("other"), new LoopbackNetwork(), otherUdp,
				hostUdp);
		hostDisc.open();
		otherDisc.open();
		this.env.host.setDiscovery(hostDisc);
		try (java.net.ServerSocket elsewhere = new java.net.ServerSocket(0)) {
			final net.warsmash.lan.protocol.LanData.GameInfo info = new net.warsmash.lan.protocol.LanData.GameInfo();
			info.gameId = this.env.host.gameId();
			info.hostId = a.client.participantId();
			info.tcpPort = elsewhere.getLocalPort();
			otherDisc.announce(info);
			elsewhere.setSoTimeout(500);
			org.junit.jupiter.api.Assertions.assertThrows(java.net.SocketTimeoutException.class, elsewhere::accept,
					"asked though everybody is here");
			a.loop.shutdown();
			elsewhere.setSoTimeout((int) LanTestSupport.scaled(5000));
			elsewhere.accept().close();
			// where the player was known to listen it may be found again as well
			try (java.net.ServerSocket known = new java.net.ServerSocket(listenPort)) {
				known.setSoTimeout((int) LanTestSupport.scaled(5000));
				known.accept().close();
				elsewhere.accept().close();
			}
		}
		hostDisc.close();
		otherDisc.close();
	}

	@Test
	void nobodyWhereALobbyIsAnnouncedDoesNotCostAnotherPlayerItsSeat() throws Exception {
		this.env.timings.hostGoneMs = 300;
		this.env.startHost();
		this.env.joinAndWait("Host");
		final net.warsmash.lan.client.LanClient.Config config = LanTestSupport.clientConfig("A");
		config.hostTemplate = LanTestSupport.hostConfig();
		final LanTestSupport.Node a = this.env.join(config);
		waitFor("A in the lobby", () -> a.rec.lobby != null && a.rec.lobby.members.size() > 0);
		final int id = a.client.participantId();
		final int listenPort = listenPortOf(a, id);
		a.loop.shutdown();
		// the machine is there and does not say anything, so A may still come back
		try (java.net.ServerSocket known = new java.net.ServerSocket(listenPort)) {
			final java.net.ServerSocket nobody = new java.net.ServerSocket(0);
			final java.net.InetSocketAddress announced = new java.net.InetSocketAddress("127.0.0.1",
					nobody.getLocalPort());
			nobody.close();
			for (int i = 0; i < 15; i++) {
				this.env.host.announcedElsewhere(announced);
				Thread.sleep(100);
			}
			final LanTestSupport.Node back = this.env.join("X");
			waitFor("X", () -> back.rec.welcome != null);
			final java.util.concurrent.BlockingQueue<LanMessage> heard = new java.util.concurrent.LinkedBlockingQueue<LanMessage>();
			back.loop.connect(this.env.address(), 2000, new LanLoop.ConnectCallback() {
				@Override
				public void onConnected(final LanConnection c) {
					c.setListener(new LanConnection.Listener() {
						@Override
						public void onMessage(final LanConnection connection, final LanMessage m) {
							heard.add(m);
						}

						@Override
						public void onClosed(final LanConnection connection, final String reason) {
						}
					});
					c.send(new LanMessages.MigrateHello(id, a.rec.welcome.slotToken, -1,
							new java.util.ArrayList<net.warsmash.lan.protocol.LanData.CmdEntry>()));
				}

				@Override
				public void onFailed(final java.io.IOException error) {
				}
			});
			final LanMessage answer = heard.poll(5, java.util.concurrent.TimeUnit.SECONDS);
			assertTrue(answer instanceof LanMessages.Welcome, "its seat is kept: " + answer);
		}
	}

	private static int listenPortOf(final LanTestSupport.Node n, final int id) {
		for (final net.warsmash.lan.protocol.LanData.MemberInfo m : n.rec.lobby.members) {
			if (m.participantId == id) {
				return m.listenPort;
			}
		}
		throw new AssertionError("no member " + id);
	}

	@Test
	void hostsThatStopAnnouncingWithoutGoodbyeExpire() throws Exception {
		final int searchUdp = freeUdpPort();
		final LanLoop searchLoop = this.env.newLoop("s");
		final LanDiscovery searchDisc = new LanDiscovery(searchLoop, new LoopbackNetwork(), searchUdp, searchUdp);
		final Listener l = new Listener();
		searchDisc.setListener(l);
		searchDisc.open();
		final net.warsmash.lan.protocol.LanData.GameInfo info = new net.warsmash.lan.protocol.LanData.GameInfo();
		info.gameId = 42;
		info.gameName = "Gone quiet";
		info.tcpPort = 1234;
		final byte[] announce = net.warsmash.lan.protocol.LanCodec.encodeDatagram(
				new net.warsmash.lan.protocol.LanCodec.GameAnnounce(info));
		try (DatagramSocket s = new DatagramSocket()) {
			s.send(new DatagramPacket(announce, announce.length, InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 }),
					searchUdp));
		}
		waitFor("found", () -> !l.found.isEmpty());
		assertEquals(1234, l.found.get(0).info.tcpPort);
		waitFor("expired", 5000, () -> l.lost.contains(42L));
		assertTrue(searchDisc.games().isEmpty());
	}

	@Test
	void anAnnouncementOvertakenByTheEndOfTheGameDoesNotBringItBackAndTheOldHostDoesNotEndTheNewOnesGame()
			throws Exception {
		final int searchUdp = freeUdpPort();
		this.env.timings.announceMs = 4000;
		this.env.timings.gameExpiryMs = 60000;
		final LanDiscovery searchDisc = new LanDiscovery(this.env.newLoop("s"), new LoopbackNetwork(), searchUdp,
				searchUdp);
		searchDisc.open();
		final net.warsmash.lan.protocol.LanData.GameInfo info = new net.warsmash.lan.protocol.LanData.GameInfo();
		info.gameId = 42;
		info.gameName = "Late";
		info.tcpPort = 1234;
		final byte[] first = net.warsmash.lan.protocol.LanCodec.encodeDatagram(
				new net.warsmash.lan.protocol.LanCodec.GameAnnounce(info));
		info.tcpPort = 5678;
		final byte[] second = net.warsmash.lan.protocol.LanCodec.encodeDatagram(
				new net.warsmash.lan.protocol.LanCodec.GameAnnounce(info));
		final byte[] gone = net.warsmash.lan.protocol.LanCodec.encodeDatagram(
				new net.warsmash.lan.protocol.LanCodec.GameGone(42));
		final InetAddress here = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
		final InetAddress there = InetAddress.getByAddress(new byte[] { 127, 0, 0, 2 });
		try (DatagramSocket old = new DatagramSocket(0, here); DatagramSocket next = new DatagramSocket(0, there)) {
			for (final byte[] data : new byte[][] { first, first, gone, gone, first }) {
				old.send(new DatagramPacket(data, data.length, here, searchUdp));
			}
			Thread.sleep(200);
			assertTrue(searchDisc.games().isEmpty(), "a game that is gone is listed");
			next.send(new DatagramPacket(second, second.length, here, searchUdp));
			old.send(new DatagramPacket(gone, gone.length, here, searchUdp));
			Thread.sleep(200);
			assertEquals(1, searchDisc.games().size(), "the game goes on at another host");
			assertEquals(5678, searchDisc.games().get(0).info.tcpPort);
			next.send(new DatagramPacket(gone, gone.length, here, searchUdp));
			waitFor("the end", () -> searchDisc.games().isEmpty());
		}
	}

	/** A player with nothing of the game left, who knows only an address the host has no more. */
	@Test
	void aGameWhoseHostHasAnotherAddressIsFoundByItsAnnouncement() throws Exception {
		final int hostUdp = freeUdpPort();
		final int playerUdp = freeUdpPort();
		this.env.startHost();
		final LanDiscovery hostDisc = new LanDiscovery(this.env.hostLoop, new LoopbackNetwork(), hostUdp, playerUdp);
		hostDisc.open();
		this.env.host.setDiscovery(hostDisc);
		final LanTestSupport.Node a = this.env.join("A");
		waitFor("the first player", () -> a.rec.welcome != null);
		final LanClient.Config config = LanTestSupport.clientConfig("B");
		config.hostTemplate = LanTestSupport.hostConfig();
		config.reconnectMs = 20000;
		final LoopbackNetwork network = new LoopbackNetwork();
		config.discovery = loop -> new LanDiscovery(loop, network, playerUdp, hostUdp);
		final LanTestSupport.Node b = this.env.join(config);
		waitFor("the second player", () -> b.rec.welcome != null);
		this.env.startGame(a, b);
		waitFor("some turns", () -> b.client.lastTurn() > 10);
		b.loop.call(() -> {
			for (final String name : new String[] { "lastAddress", "hostAddress" }) {
				final java.lang.reflect.Field address = LanClient.class.getDeclaredField(name);
				address.setAccessible(true);
				address.set(b.client, new InetSocketAddress("127.0.0.1", 1));
			}
			return null;
		});
		b.client.rejoinFromStart();
		waitFor("the game", () -> b.rec.rejoins > 0);
		waitFor("the end of the search", () -> network.released == 1);
		assertEquals(1, network.acquired);
	}

	@Test
	void theAnnouncementCarriesTheHostsPortrait() throws Exception {
		final int hostUdp = freeUdpPort();
		final int searchUdp = freeUdpPort();
		this.env.startHost();
		final LanLoop searchLoop = this.env.newLoop("searcher");
		final LanDiscovery hostDisc = new LanDiscovery(this.env.hostLoop, new LoopbackNetwork(), hostUdp, searchUdp);
		final LanDiscovery searchDisc = new LanDiscovery(searchLoop, new LoopbackNetwork(), searchUdp, hostUdp);
		hostDisc.open();
		searchDisc.open();
		this.env.host.setDiscovery(hostDisc);
		final net.warsmash.lan.client.LanClient.Config config = LanTestSupport.clientConfig("Thrall");
		config.portrait = "c:BTNArthas";
		final LanTestSupport.Node owner = this.env.join(config);
		waitFor("welcome", () -> owner.rec.welcome != null);
		waitFor("the host's portrait", () -> {
			for (final LanDiscovery.Found g : searchDisc.games()) {
				if (g.info.hostName.equals("Thrall") && g.info.portrait.equals("c:BTNArthas")) {
					return true;
				}
			}
			return false;
		});
	}

	@Test
	void aFloodOfSearchesAndGamesIsAnsweredAndKeptWithinLimits() throws Exception {
		final int udp = freeUdpPort();
		this.env.timings.announceMs = 60000;
		this.env.timings.gameExpiryMs = 120000;
		final LanLoop loop = this.env.newLoop("s");
		final LanDiscovery d = new LanDiscovery(loop, new LoopbackNetwork(), udp, freeUdpPort());
		d.open();
		final net.warsmash.lan.protocol.LanData.GameInfo own = new net.warsmash.lan.protocol.LanData.GameInfo();
		own.gameId = 1;
		d.announce(own);
		final InetAddress here = InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 });
		final byte[] search = net.warsmash.lan.protocol.LanCodec.encodeDatagram(
				new net.warsmash.lan.protocol.LanCodec.Search(LanProtocol.PROTOCOL_VERSION));
		try (DatagramSocket s = new DatagramSocket(0, here); DatagramSocket other = new DatagramSocket(0,
				InetAddress.getByAddress(new byte[] { 127, 0, 0, 2 }))) {
			s.setSoTimeout(300);
			for (int i = 0; i < 5000; i++) {
				s.send(new DatagramPacket(search, search.length, here, udp));
				if (i % 50 == 0) {
					Thread.sleep(1);
				}
			}
			int answers = 0;
			try {
				while (true) {
					s.receive(new DatagramPacket(new byte[2000], 2000));
					answers++;
				}
			}
			catch (final java.net.SocketTimeoutException e) {
				// no more
			}
			assertTrue(answers >= 2 && answers <= 400, "answers: " + answers);
			// one machine fills the list, and takes it back, over and over
			for (int i = 0; i < 5000; i++) {
				final net.warsmash.lan.protocol.LanData.GameInfo info = new net.warsmash.lan.protocol.LanData.GameInfo();
				info.gameId = 100 + i;
				info.tcpPort = 1;
				final byte[] game = net.warsmash.lan.protocol.LanCodec.encodeDatagram(
						new net.warsmash.lan.protocol.LanCodec.GameAnnounce(info));
				final byte[] gone = net.warsmash.lan.protocol.LanCodec.encodeDatagram(
						new net.warsmash.lan.protocol.LanCodec.GameGone(info.gameId));
				s.send(new DatagramPacket(game, game.length, here, udp));
				if (i < 4000) {
					s.send(new DatagramPacket(gone, gone.length, here, udp));
				}
				if (i % 20 == 0) {
					Thread.sleep(1);
				}
			}
			final net.warsmash.lan.protocol.LanData.GameInfo sound = new net.warsmash.lan.protocol.LanData.GameInfo();
			sound.gameId = 7;
			final byte[] game = net.warsmash.lan.protocol.LanCodec.encodeDatagram(
					new net.warsmash.lan.protocol.LanCodec.GameAnnounce(sound));
			waitFor("another machine's game", 2000, () -> {
				try {
					other.send(new DatagramPacket(game, game.length, here, udp));
				}
				catch (final java.io.IOException e) {
					throw new AssertionError(e);
				}
				return d.games().stream().anyMatch(g -> g.info.gameId == 7);
			});
			assertTrue(d.games().size() <= 64);
			final java.lang.reflect.Field kept = LanDiscovery.class.getDeclaredField("gone");
			kept.setAccessible(true);
			final int gone = loop.call(() -> ((java.util.Map<?, ?>) kept.get(d)).size());
			assertTrue(gone <= 64, "gone games kept: " + gone);
		}
	}

	@Test
	void foreignAndBrokenDatagramsAreIgnored() throws Exception {
		final int udp = freeUdpPort();
		final LanLoop loop = this.env.newLoop("s");
		final LanDiscovery d = new LanDiscovery(loop, new LoopbackNetwork(), udp, udp);
		final Listener l = new Listener();
		d.setListener(l);
		d.open();
		final List<byte[]> junk = new ArrayList<byte[]>();
		junk.add(new byte[] { 1, 2, 3 });
		junk.add("GET / HTTP/1.1\r\n\r\n".getBytes("US-ASCII"));
		final byte[] almost = net.warsmash.lan.protocol.LanCodec.encodeDatagram(
				new net.warsmash.lan.protocol.LanCodec.GameGone(1));
		junk.add(Arrays.copyOf(almost, almost.length - 3));
		junk.add(new byte[1500]);
		try (DatagramSocket s = new DatagramSocket()) {
			for (final byte[] b : junk) {
				s.send(new DatagramPacket(b, b.length, InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 }), udp));
			}
		}
		Thread.sleep(200);
		assertTrue(d.games().isEmpty());
		assertTrue(l.found.isEmpty());
		// still alive afterwards
		final byte[] good = net.warsmash.lan.protocol.LanCodec.encodeDatagram(new net.warsmash.lan.protocol.LanCodec.Search(1));
		try (DatagramSocket s = new DatagramSocket()) {
			s.send(new DatagramPacket(good, good.length, InetAddress.getByAddress(new byte[] { 127, 0, 0, 1 }), udp));
		}
		Thread.sleep(50);
		assertTrue(d.games().isEmpty());
	}

	@Test
	void defaultNetworkListsBroadcastTargets() {
		final LanNetwork n = new DefaultLanNetwork();
		final List<InetAddress> b = n.broadcastAddresses();
		assertTrue(b.size() >= 1);
		assertEquals("255.255.255.255", b.get(0).getHostAddress());
	}
}
