package net.warsmash.lan.transport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A connection that comes when nobody wants it any more is closed by whoever is handed it. */
class LanLoopUnwantedTest {
	private final List<String> log = new CopyOnWriteArrayList<>();
	private LanLoop loop;

	@BeforeEach
	void aLoop() throws Exception {
		LanLog.setSink((warning, message, error) -> {
			if (warning) {
				this.log.add(message + ": " + error);
			}
		});
		this.loop = new LanLoop();
		this.loop.start();
	}

	@AfterEach
	void end() {
		this.loop.shutdown();
		LanLog.setSink(null);
	}

	/** What was asked of the loop before has been done. */
	private void settled() throws Exception {
		for (int i = 0; i < 3; i++) {
			this.loop.call(() -> null);
		}
	}

	@Test
	void oneWeAskedForClosesWithoutAWord() throws Exception {
		try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
			final CountDownLatch up = new CountDownLatch(1);
			final LanConnection[] made = new LanConnection[1];
			this.loop.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), server.getLocalPort()), 3000,
					new LanLoop.ConnectCallback() {
						@Override
						public void onConnected(final LanConnection connection) {
							made[0] = connection;
							connection.close("not needed");
							up.countDown();
						}

						@Override
						public void onFailed(final java.io.IOException error) {
							LanLoopUnwantedTest.this.log.add("failed: " + error);
							up.countDown();
						}
					});
			try (Socket peer = server.accept()) {
				peer.setSoTimeout(5000);
				assertEquals(-1, peer.getInputStream().read());
			}
			assertTrue(up.await(3, TimeUnit.SECONDS));
			settled();
			assertFalse(made[0].isOpen());
			assertEquals(List.of(), this.log);
		}
	}

	@Test
	void oneThatCameToUsClosesWithoutAWord() throws Exception {
		final LanLoop.ServerHandle server = this.loop.listen(0, 1, connection -> connection.close("not needed"));
		try (Socket peer = new Socket(InetAddress.getLoopbackAddress(), server.port())) {
			peer.setSoTimeout(5000);
			assertEquals(-1, peer.getInputStream().read());
		}
		settled();
		assertEquals(List.of(), this.log);
	}
}
