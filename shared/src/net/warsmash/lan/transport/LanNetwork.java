package net.warsmash.lan.transport;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.Collections;
import java.util.List;

import net.warsmash.lan.protocol.LanProtocol;

/** What the platform contributes to LAN play: addresses, reachability and the power/radio locks that keep a session alive. */
public interface LanNetwork {
	boolean isNetworkAvailable();

	/** Own site-local addresses, for display and for telling other participants where to reach this one. */
	List<InetAddress> localAddresses();

	/** Destinations for discovery datagrams (limited broadcast plus the broadcast address of every interface). */
	List<InetAddress> broadcastAddresses();

	/** The port games are announced and searched on. */
	default int discoveryPort() {
		return LanProtocol.DEFAULT_PORT;
	}

	/**
	 * Changes whenever the networks the phone is on change (Wi-Fi switch, VPN up or down). Sockets opened earlier keep
	 * the old network, so whoever holds one compares this with the value it was opened under and reopens it.
	 */
	default int networkRevision() {
		return 0;
	}

	/**
	 * Where a router of the network this machine is on answers, if only by refusing: from an answer a machine that hears
	 * nobody else knows that its own link works. Empty where the platform does not tell the router.
	 */
	default List<InetSocketAddress> routers() {
		return Collections.emptyList();
	}

	/** Held while searching or announcing (Android MulticastLock). */
	void acquireDiscoveryLock();

	void releaseDiscoveryLock();

	/** Held from lobby to the end of the session (Android WifiLock and foreground service). */
	void acquireSessionLock();

	void releaseSessionLock();
}
