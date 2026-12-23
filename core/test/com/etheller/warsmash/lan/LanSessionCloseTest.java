package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import net.warsmash.lan.RejoinKey;
import net.warsmash.lan.RejoinStore;
import net.warsmash.lan.client.LanClient;
import net.warsmash.lan.host.LanHost;
import net.warsmash.lan.protocol.LanMessages;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.protocol.LanTimings;

/** What a closed session still holds, and what it still does with the client's last word. */
class LanSessionCloseTest {
	private final LanSession session = new LanSession(new LanTimings());
	private final BlockingQueue<Runnable> posted = new LinkedBlockingQueue<>();

	@AfterEach
	void tearDown() {
		this.session.close();
	}

	private static Object field(final LanSession session, final String name) throws Exception {
		final Field f = LanSession.class.getDeclaredField(name);
		f.setAccessible(true);
		return f.get(session);
	}

	@Test
	void theHostsPlayerWouldHostAgainWithTheMapTheLobbyWasChangedTo() throws Exception {
		final LanHost.Config hc = new LanHost.Config();
		hc.engineVersion = "test";
		hc.buildCommit = "abc";
		hc.map.name = "Test.w3x";
		hc.map.size = 1000;
		hc.maxSlots = 2;
		hc.port = 0;
		final int port = this.session.openHost(hc);
		final LanClient.Config config = new LanClient.Config();
		config.engineVersion = "test";
		config.buildCommit = "abc";
		config.playerName = "Host";
		config.events = this.posted::add;
		this.session.connect(config, new java.net.InetSocketAddress("127.0.0.1", port));
		final net.warsmash.lan.protocol.LanData.MapInfo next = new net.warsmash.lan.protocol.LanData.MapInfo();
		next.name = "Next.w3x";
		next.size = 2000;
		final net.warsmash.lan.maps.MapSeats seats = new net.warsmash.lan.maps.MapSeats();
		assertTrue(this.session.host().changeMap(next, null, 4, 0, seats, false));
		assertEquals("Next.w3x", config.templateOnceGuest.map.name);
		assertSame(seats, config.templateOnceGuest.seats);
	}

	private static void assertHoldsNoGame(final LanSession session) throws Exception {
		assertNull(field(session, "catchUp"));
		assertTrue(((List<?>) field(session, "listeners")).isEmpty());
	}

	@Test
	void theHostsOwnPlayerSharesTheHostsTurnsAndIsNotToldOfEachOfThem() throws Exception {
		final LanClient client = hostAndJoin();
		final Field f = LanClient.class.getDeclaredField("config");
		f.setAccessible(true);
		final LanClient.Config config = (LanClient.Config) f.get(client);
		assertSame(this.session.host(), config.ownHost);
		assertFalse(config.turnEvents);
	}

	private LanClient hostAndJoin() throws Exception {
		final LanHost.Config hc = new LanHost.Config();
		hc.engineVersion = "test";
		hc.buildCommit = "abc";
		hc.map.name = "Test.w3x";
		hc.map.size = 1000;
		hc.maxSlots = 2;
		hc.port = 0;
		hc.countdownMs = 0;
		final int port = this.session.openHost(hc);
		final LanClient.Config c = new LanClient.Config();
		c.engineVersion = "test";
		c.buildCommit = "abc";
		c.playerName = "Thrall";
		c.events = this.posted::add;
		return this.session.connect(c, new InetSocketAddress("127.0.0.1", port));
	}

	private void runPostedUntil(final java.util.function.BooleanSupplier condition) throws Exception {
		while (!condition.getAsBoolean()) {
			final Runnable r = this.posted.poll(30, TimeUnit.SECONDS);
			assertNotNull(r, "no further event");
			r.run();
		}
	}

	@Test
	void aClosedSessionHoldsNeitherTheGameNorItsListeners() throws Exception {
		final LanClient client = hostAndJoin();
		final LanHost host = this.session.host();
		this.session.setCatchUp(() -> {
		});
		this.session.addListener(new LanClient.Listener() {
		});
		this.session.close();
		assertHoldsNoGame(this.session);
		// These are asked for after the end (what the session was, the last leave).
		assertSame(client, this.session.client());
		assertSame(host, this.session.host());
	}

	@Test
	void aGameThatIsLateDoesNotHangOnToAClosedSession() throws Exception {
		this.session.close();
		this.session.setCatchUp(() -> {
		});
		this.session.addListener(new LanClient.Listener() {
		});
		assertHoldsNoGame(this.session);
	}

	@Test
	void theKeyOfALeftGameIsDroppedAlsoWhenTheLastWordComesAfterTheClose() throws Exception {
		final AtomicLong saved = new AtomicLong();
		final AtomicLong cleared = new AtomicLong();
		this.session.setRejoinStore(new RejoinStore() {
			@Override
			public RejoinKey load(final long gameId) {
				return null;
			}

			@Override
			public void save(final RejoinKey key) {
				saved.set(key.gameId);
			}

			@Override
			public void clear(final long gameId) {
				cleared.set(gameId);
			}
		});
		final boolean[] lobby = new boolean[1];
		this.session.addListener(new LanClient.Listener() {
			@Override
			public void onLobby(final LanMessages.LobbyState state) {
				lobby[0] = true;
			}
		});
		final LanClient client = hostAndJoin();
		runPostedUntil(() -> lobby[0]);
		client.requestStart();
		runPostedUntil(() -> saved.get() != 0);
		client.leave(LanProtocol.LEAVE_NORMAL);
		this.session.close();
		assertFalse(cleared.get() == saved.get());
		runPostedUntil(() -> cleared.get() == saved.get());
	}
}
