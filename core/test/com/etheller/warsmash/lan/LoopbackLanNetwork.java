package com.etheller.warsmash.lan;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Collections;
import java.util.List;

import net.warsmash.lan.transport.DefaultLanNetwork;

/**
 * A network whose discovery stays on this machine and in this process: it is sent to loopback only, where every socket
 * on the port hears it, on a port of this process alone. Two runs of the tests do not find each other's games, nor
 * those of a real network.
 */
public class LoopbackLanNetwork extends DefaultLanNetwork {
	private static final int PORT = freePort();

	private static int freePort() {
		try (DatagramSocket socket = new DatagramSocket(0)) {
			return socket.getLocalPort();
		}
		catch (final IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	@Override
	public boolean isNetworkAvailable() {
		return true;
	}

	@Override
	public int discoveryPort() {
		return PORT;
	}

	@Override
	public List<InetAddress> broadcastAddresses() {
		try {
			return Collections.singletonList(InetAddress.getByAddress(new byte[] { 127, -1, -1, -1 }));
		}
		catch (final UnknownHostException e) {
			throw new AssertionError(e);
		}
	}
}
