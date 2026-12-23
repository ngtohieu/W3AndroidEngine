package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.launcher.lan.LanBrowser;

import net.warsmash.lan.LanGameSetup;
import net.warsmash.lan.client.LanClient;
import net.warsmash.lan.protocol.LanData;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.protocol.LanTimings;
import net.warsmash.lan.transport.DefaultLanNetwork;
import net.warsmash.lan.transport.LanLoop;

/** What a game that still loads hears of its session: the loading screen ends whatever happens to the host. */
class LanGameStartTest {
	private static LanGameStart start() throws IOException {
		final LanGameSetup setup = new LanGameSetup();
		for (int id = 1; id <= 2; id++) {
			final LanData.ParticipantInfo p = new LanData.ParticipantInfo();
			p.id = id;
			p.name = "P" + id;
			p.slot = id - 1;
			p.role = LanProtocol.ROLE_PLAYER;
			setup.participants.add(p);
		}
		final LanLoop loop = new LanLoop("test-start", new LanTimings());
		final LanClient client = new LanClient(loop, new LanClient.Config(), new LanClient.Listener() {
		});
		loop.shutdown();
		return new LanGameStart(client, setup, "Test.w3x");
	}

	@Test
	void theHostsGoEndsTheLoadingScreen() throws Exception {
		final LanGameStart start = start();
		final LanClient.Listener listener = start.listener();
		assertFalse(start.isGo());
		listener.onGo();
		assertTrue(start.isGo());
	}

	@Test
	void aPlayerWhoComesBackToAGameThatStartedMeanwhileWaitsForNoGo() throws Exception {
		final LanGameStart start = start();
		start.listener().onRejoin(null, 0, 40);
		assertTrue(start.isGo());
	}

	/** A device sets its clock when it is on the network again: what the players wait for must not jump. */
	@Test
	void theWaitsInTheGameAndTheSearchForGamesGoByAClockThatIsNeverSet() throws Exception {
		final java.lang.reflect.Field clock = LanPlay.class.getDeclaredField("clock");
		clock.setAccessible(true);
		final long now = ((java.util.function.LongSupplier) clock.get(start().play())).getAsLong();
		assertEquals(LanLoop.nowMs(), now, 10000);
		final LanBrowser browser = new LanBrowser(new DefaultLanNetwork(), new LanTimings(), 0, 9);
		browser.start();
		try {
			final java.lang.reflect.Field lastSearch = LanBrowser.class.getDeclaredField("lastSearch");
			lastSearch.setAccessible(true);
			assertEquals(LanLoop.nowMs(), lastSearch.getLong(browser), 10000);
		}
		finally {
			browser.close();
		}
	}

	@Test
	void aHostLostWhileTheGameLoadsIsKnownToTheGame() throws Exception {
		final LanGameStart start = start();
		start.listener().onDisconnected("closed by host");
		assertTrue(start.isGo());
		assertTrue(start.play().window().hostLost);
	}

	@Test
	void aHostChangeWhileTheGameLoadsIsKnownToTheGame() throws Exception {
		final LanGameStart start = start();
		start.listener().onHostChanged(2, 0);
		assertFalse(start.isGo());
		assertEquals(2, start.play().currentHost());
	}

	@Test
	void leavingWhileTheGameLoadsStartsNothing() throws Exception {
		final LanGameStart start = start();
		start.listener().onDisconnected(LanClient.LEFT_REASON);
		assertFalse(start.isGo());
	}
}
