package net.warsmash.lan;

import static net.warsmash.lan.LanTestSupport.waitFor;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import net.warsmash.lan.LanTestSupport.Node;
import net.warsmash.lan.LanTestSupport.Recorder;
import net.warsmash.lan.client.LanClient;
import net.warsmash.lan.protocol.LanData;
import net.warsmash.lan.protocol.LanDelay;
import net.warsmash.lan.protocol.LanMessages;
import net.warsmash.lan.transport.LanFaultInjector;

/** Every player hears how slow each player's link to the host is, in the lobby and in the running game. */
class LanDelayTest {
	private final LanTestSupport env = new LanTestSupport();

	private static final class Listening extends Recorder {
		volatile Map<Integer, Integer> delays;
		final AtomicInteger lobbies = new AtomicInteger();

		@Override
		public void onLobby(final LanMessages.LobbyState l) {
			super.onLobby(l);
			this.lobbies.incrementAndGet();
		}

		@Override
		public void onDelays(final Map<Integer, Integer> now) {
			this.delays = now;
		}

		int inLobby(final int participant) {
			for (final LanData.SlotInfo s : this.lobby.slots) {
				if (s.participantId == participant) {
					return s.pingMs;
				}
			}
			return -1;
		}
	}

	@AfterEach
	void tearDown() throws Exception {
		this.env.close();
		waitFor("network threads to end", 3000, () -> LanTestSupport.liveLanThreads().isEmpty());
	}

	@Test
	void theStepsAreGoodToEightyAndFairToTwoHundred() {
		assertEquals(LanDelay.UNKNOWN, LanDelay.step(0));
		assertEquals(LanDelay.GOOD, LanDelay.step(1));
		assertEquals(LanDelay.GOOD, LanDelay.step(80));
		assertEquals(LanDelay.FAIR, LanDelay.step(81));
		assertEquals(LanDelay.FAIR, LanDelay.step(200));
		assertEquals(LanDelay.POOR, LanDelay.step(201));
	}

	@Test
	void onlyAChangeThatSaysSomethingIsTold() {
		assertTrue(LanDelay.changed(0, 1));
		assertTrue(LanDelay.changed(40, 0));
		assertFalse(LanDelay.changed(3, 9));
		assertTrue(LanDelay.changed(3, 13));
		assertFalse(LanDelay.changed(200, 230));
		assertTrue(LanDelay.changed(200, 240));
	}

	@Test
	void aSlowLinkIsShownToEveryoneInTheLobbyAndInTheGame() throws Exception {
		this.env.timings.delaysMs = 100;
		this.env.startHost();
		final Listening a = new Listening();
		final Node first = this.env.join(LanTestSupport.clientConfig("A"), a);
		waitFor("A", () -> a.welcome != null);
		final Listening b = new Listening();
		final Node second = this.env.join(LanTestSupport.clientConfig("B"), b);
		waitFor("B", () -> b.welcome != null);
		final int slow = second.client.participantId();
		waitFor("a delay for everyone", () -> a.inLobby(slow) > 0 && b.inLobby(first.client.participantId()) > 0);
		final LanFaultInjector f = new LanFaultInjector(5);
		f.setDelay(150, 0);
		second.loop.setFaultInjector(f);
		waitFor("the slow link in the lobby", () -> LanDelay.step(a.inLobby(slow)) == LanDelay.POOR);
		assertEquals(LanDelay.GOOD, LanDelay.step(b.inLobby(first.client.participantId())));

		this.env.startGame(first, second);
		waitFor("the slow link in the game", () -> a.delays != null && b.delays != null
				&& LanDelay.step(a.delays.get(slow)) == LanDelay.POOR);
		second.loop.setFaultInjector(null);
		waitFor("the link has got better", () -> LanDelay.step(a.delays.get(slow)) == LanDelay.GOOD);
	}

	private static LanClient.Config nextHost(final String name) {
		final LanClient.Config c = LanTestSupport.clientConfig(name);
		c.hostTemplate = LanTestSupport.hostConfig();
		c.reconnectMs = 20000;
		return c;
	}

	@Test
	void theNextHostTellsTheDelaysToo() throws Exception {
		this.env.timings.delaysMs = 100;
		this.env.timings.hostGoneMs = 300;
		this.env.timings.migrateWaitMs = 1500;
		this.env.timings.reconnectRetryMs = 30;
		this.env.startHost();
		final Node hostPlayer = this.env.joinAndWait("Host");
		final Listening a = new Listening();
		final Node first = this.env.join(nextHost("A"), a);
		waitFor("A in the lobby", () -> a.welcome != null);
		final Listening b = new Listening();
		final Node second = this.env.join(nextHost("B"), b);
		waitFor("B in the lobby", () -> b.welcome != null);
		this.env.startGame(hostPlayer, first, second);
		final int slow = second.client.participantId();
		waitFor("the delays in the game", () -> a.delays != null && LanDelay.step(a.delays.get(slow)) == LanDelay.GOOD);
		hostPlayer.loop.shutdown();
		this.env.hostLoop.shutdown();
		waitFor("the next host", 15000, () -> second.client.hostId() == first.client.participantId());
		final LanFaultInjector f = new LanFaultInjector(5);
		f.setDelay(150, 0);
		second.loop.setFaultInjector(f);
		waitFor("the slow link at the next host", () -> LanDelay.step(a.delays.get(slow)) == LanDelay.POOR);
	}

	@Test
	void linksThatStayAsTheyAreAreNotToldAgain() throws Exception {
		this.env.timings.delaysMs = 50;
		this.env.startHost();
		final Listening a = new Listening();
		final Node node = this.env.join(LanTestSupport.clientConfig("A"), a);
		waitFor("the delay", () -> a.lobby != null && a.inLobby(node.client.participantId()) > 0);
		Thread.sleep(300);
		final int heard = a.lobbies.get();
		Thread.sleep(1000);
		assertTrue(a.lobbies.get() <= heard + 2, (a.lobbies.get() - heard) + " more in a second");
	}
}
