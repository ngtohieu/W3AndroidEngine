package net.warsmash.lan.transport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import net.warsmash.lan.protocol.LanMessage;
import net.warsmash.lan.protocol.LanMessages;

/** Whoever asks for answers and never reads them is owed no more than one. */
class LanConnectionPingTest {
	@Test
	void answersNobodyReadsDoNotPileUp() throws Exception {
		final LanLoop loop = new LanLoop();
		loop.start();
		try {
			final AtomicReference<LanConnection> accepted = new AtomicReference<LanConnection>();
			final AtomicReference<String> closed = new AtomicReference<String>();
			final LanLoop.ServerHandle server = loop.listen(0, 1, c -> {
				accepted.set(c);
				c.setListener(new LanConnection.Listener() {
					@Override
					public void onMessage(final LanConnection connection, final LanMessage message) {
					}

					@Override
					public void onClosed(final LanConnection connection, final String reason) {
						closed.set(reason);
					}
				});
			});
			try (Socket socket = new Socket()) {
				socket.setReceiveBufferSize(4096);
				socket.connect(new InetSocketAddress("127.0.0.1", server.port()));
				// The system takes the connection before the loop does.
				while (accepted.get() == null) {
					Thread.sleep(1);
				}
				final byte[] ping = LanConnection.encode(new LanMessages.Ping(1));
				final byte[] many = new byte[ping.length * 10000];
				for (int i = 0; i < many.length; i++) {
					many[i] = ping[i % ping.length];
				}
				final OutputStream out = socket.getOutputStream();
				long most = 0;
				for (int i = 0; i < 100; i++) {
					out.write(many);
					most = Math.max(most, loop.call(() -> accepted.get().pendingBytes()));
				}
				assertTrue(closed.get() == null, "closed: " + closed.get());
				assertTrue(most <= 1000, "bytes waiting: " + most);
			}
		}
		finally {
			loop.shutdown();
		}
	}

	@Test
	void everythingAskedAtOnceIsToldWhenItIsHandled() throws Exception {
		final LanLoop loop = new LanLoop();
		final LanLoop other = new LanLoop();
		loop.start();
		other.start();
		try {
			final LanConnection.Listener quiet = new LanConnection.Listener() {
				@Override
				public void onMessage(final LanConnection connection, final LanMessage message) {
				}

				@Override
				public void onClosed(final LanConnection connection, final String reason) {
				}
			};
			final LanLoop.ServerHandle server = other.listen(0, 1, c -> c.setListener(quiet));
			final AtomicReference<LanConnection> made = new AtomicReference<LanConnection>();
			loop.connect(new InetSocketAddress("127.0.0.1", server.port()), 3000, new LanLoop.ConnectCallback() {
				@Override
				public void onConnected(final LanConnection connection) {
					connection.setListener(quiet);
					made.set(connection);
				}

				@Override
				public void onFailed(final IOException error) {
				}
			});
			while (made.get() == null) {
				Thread.sleep(1);
			}
			final List<Integer> told = new CopyOnWriteArrayList<Integer>();
			for (int round = 0; round < 3; round++) {
				final int first = round * 20;
				loop.call(() -> {
					for (int i = 0; i < 20; i++) {
						final int number = first + i;
						made.get().whenHandled(() -> told.add(number));
					}
					return null;
				});
				final long end = System.nanoTime() + 3_000_000_000L;
				while ((told.size() < (first + 20)) && (System.nanoTime() < end)) {
					Thread.sleep(1);
				}
			}
			assertEquals(IntStream.range(0, 60).boxed().collect(Collectors.toList()), told);
		}
		finally {
			loop.shutdown();
			other.shutdown();
		}
	}
}
