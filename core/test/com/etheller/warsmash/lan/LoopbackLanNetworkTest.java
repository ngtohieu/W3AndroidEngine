package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetAddress;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.launcher.lan.LanBrowser;

import net.warsmash.lan.protocol.LanData.GameInfo;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.protocol.LanTimings;
import net.warsmash.lan.transport.LanDiscovery;
import net.warsmash.lan.transport.LanLoop;

/** The discovery of the tests is heard by every socket of this process and by nobody else. */
class LoopbackLanNetworkTest {
	private final LoopbackLanNetwork network = new LoopbackLanNetwork();

	@Test
	void discoveryStaysOnThisMachineAndOffThePortOfTheGame() {
		assertNotEquals(LanProtocol.DEFAULT_PORT, this.network.discoveryPort());
		for (final InetAddress address : this.network.broadcastAddresses()) {
			assertTrue(address.isLoopbackAddress(), address.toString());
		}
	}

	@Test
	void everySearcherOfThisProcessFindsAGameAnnouncedOnIt() throws Exception {
		final LanTimings timings = new LanTimings();
		final LanLoop loop = new LanLoop("lan-net-announcer", timings);
		loop.start();
		final LanBrowser first = new LanBrowser(this.network, timings);
		final LanBrowser second = new LanBrowser(this.network, timings);
		try {
			first.start();
			second.start();
			final LanDiscovery announcer = new LanDiscovery(loop, this.network);
			announcer.open();
			assertEquals(this.network.discoveryPort(), announcer.boundPort());
			final GameInfo info = new GameInfo();
			info.gameId = 77;
			info.gameName = "On this machine";
			announcer.announce(info);
			for (final LanBrowser browser : new LanBrowser[] { first, second }) {
				final long end = System.nanoTime() + 5_000_000_000L;
				while (browser.games().isEmpty() && (System.nanoTime() < end)) {
					Thread.sleep(10);
				}
				assertEquals(1, browser.games().size());
				assertEquals(77, browser.games().get(0).info.gameId);
			}
		}
		finally {
			first.close();
			second.close();
			loop.shutdown();
		}
	}
}
