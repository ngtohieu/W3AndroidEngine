package com.etheller.warsmash.android;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.List;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.RouteInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.PowerManager;
import android.util.Log;

import net.warsmash.lan.transport.DefaultLanNetwork;
import net.warsmash.lan.transport.LanAddressFilter;
import net.warsmash.lan.transport.LanLog;

/**
 * LAN play on Android: the multicast lock for the game search, the Wi-Fi and CPU locks and the foreground service for
 * the length of a session, and the addresses of the networks the phone is on. A phone that is the hotspot has no
 * Network of its own for it, so the interfaces are read too: its access point interface is where the other players
 * are, and its broadcast address is where the search has to go.
 */
public final class AndroidLanNetwork extends DefaultLanNetwork {
	private static final String TAG = "WarsmashLan";

	private final Context context;
	private WifiManager.MulticastLock multicastLock;
	private WifiManager.WifiLock wifiLock;
	private PowerManager.WakeLock cpuLock;
	private int discoveryHolds;
	private int sessionHolds;
	private ConnectivityManager.NetworkCallback networkCallback;

	public AndroidLanNetwork(final Context context) {
		this.context = context.getApplicationContext();
		LanLog.setSink((warning, message, error) -> {
			if (warning) {
				Log.w(TAG, message, error);
			}
			else {
				Log.i(TAG, message);
			}
		});
	}

	@Override
	protected boolean acceptInterface(final NetworkInterface ni) {
		return !LanAddressFilter.isMobileData(ni.getName());
	}

	@Override
	protected boolean acceptAddress(final NetworkInterface ni, final InetAddress address) {
		return LanAddressFilter.isLanAddress(ni.getName(), address);
	}

	@Override
	protected boolean acceptBroadcast(final NetworkInterface ni, final InetAddress address) {
		return !LanAddressFilter.isOverlay(ni.getName()) || LanAddressFilter.isLanAddress(ni.getName(), address);
	}

	@Override
	public List<InetAddress> localAddresses() {
		final List<InetAddress> result = super.localAddresses();
		for (final Link link : links()) {
			final InetAddress address = link.address.getAddress();
			if (LanAddressFilter.isLanAddress(link.interfaceName, address) && !result.contains(address)) {
				result.add(address);
			}
		}
		return result;
	}

	@Override
	public List<InetAddress> broadcastAddresses() {
		final List<InetAddress> result = super.broadcastAddresses();
		for (final Link link : links()) {
			final InetAddress address = link.address.getAddress();
			if (LanAddressFilter.isOverlay(link.interfaceName) && !LanAddressFilter.isLanAddress(link.interfaceName, address)) {
				continue;
			}
			final InetAddress broadcast = broadcastOf(address, link.address.getPrefixLength());
			if ((broadcast != null) && !result.contains(broadcast)) {
				result.add(broadcast);
			}
		}
		return result;
	}

	/** The router's name service and its own page: nearly every router has one of them, or refuses at once. */
	private static final int[] ROUTER_PORTS = { 53, 80 };

	@SuppressWarnings("deprecation")
	@Override
	public List<InetSocketAddress> routers() {
		final List<InetSocketAddress> result = new ArrayList<InetSocketAddress>();
		try {
			final ConnectivityManager manager = this.context.getSystemService(ConnectivityManager.class);
			for (final Network network : manager.getAllNetworks()) {
				final NetworkCapabilities capabilities = manager.getNetworkCapabilities(network);
				final LinkProperties properties = manager.getLinkProperties(network);
				if ((capabilities == null) || (properties == null)
						|| capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
						|| !(capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
								|| capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))) {
					continue;
				}
				for (final RouteInfo route : properties.getRoutes()) {
					final InetAddress gateway = route.getGateway();
					if (route.isDefaultRoute() && (gateway instanceof Inet4Address) && !gateway.isAnyLocalAddress()) {
						for (final int port : ROUTER_PORTS) {
							result.add(new InetSocketAddress(gateway, port));
						}
					}
				}
			}
		}
		catch (final RuntimeException e) {
			Log.w(TAG, "Cannot read the routers", e);
		}
		return result;
	}

	private static final class Link {
		final LinkAddress address;
		final String interfaceName;

		Link(final LinkAddress address, final String interfaceName) {
			this.address = address;
			this.interfaceName = interfaceName == null ? "" : interfaceName;
		}
	}

	/** The IPv4 addresses of the Wi-Fi, Ethernet and VPN networks the system routes through. */
	@SuppressWarnings("deprecation")
	private List<Link> links() {
		final List<Link> result = new ArrayList<Link>();
		try {
			final ConnectivityManager manager = this.context.getSystemService(ConnectivityManager.class);
			for (final Network network : manager.getAllNetworks()) {
				final NetworkCapabilities capabilities = manager.getNetworkCapabilities(network);
				final LinkProperties properties = manager.getLinkProperties(network);
				if ((capabilities == null) || (properties == null)
						|| !(capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
								|| capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
								|| capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN))) {
					continue;
				}
				for (final LinkAddress link : properties.getLinkAddresses()) {
					if (link.getAddress() instanceof Inet4Address) {
						result.add(new Link(link, properties.getInterfaceName()));
					}
				}
			}
		}
		catch (final RuntimeException e) {
			Log.w(TAG, "Cannot read the networks", e);
		}
		return result;
	}

	/**
	 * Watches every network, VPNs included, for as long as a search, announcement or session is going. Any change bumps
	 * the revision the discovery socket is compared against, so it is reopened on the network that is now in use.
	 */
	private void startWatching() {
		if (this.networkCallback != null) {
			return;
		}
		try {
			final ConnectivityManager manager = this.context.getSystemService(ConnectivityManager.class);
			final ConnectivityManager.NetworkCallback callback = new ConnectivityManager.NetworkCallback() {
				@Override
				public void onAvailable(final Network network) {
					networkChanged();
				}

				@Override
				public void onLost(final Network network) {
					networkChanged();
				}

				@Override
				public void onLinkPropertiesChanged(final Network network, final LinkProperties properties) {
					networkChanged();
				}
			};
			// A request is made without VPNs unless it says otherwise.
			final NetworkRequest request = new NetworkRequest.Builder()
					.removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build();
			manager.registerNetworkCallback(request, callback);
			this.networkCallback = callback;
		}
		catch (final RuntimeException e) {
			Log.w(TAG, "Cannot watch the networks", e);
		}
	}

	private void stopWatchingIfIdle() {
		if ((this.discoveryHolds > 0) || (this.sessionHolds > 0) || (this.networkCallback == null)) {
			return;
		}
		try {
			this.context.getSystemService(ConnectivityManager.class).unregisterNetworkCallback(this.networkCallback);
		}
		catch (final RuntimeException e) {
			Log.w(TAG, "Cannot stop watching the networks", e);
		}
		this.networkCallback = null;
	}

	@Override
	public synchronized void acquireDiscoveryLock() {
		startWatching();
		if (this.discoveryHolds++ == 0) {
			try {
				final WifiManager wifi = this.context.getSystemService(WifiManager.class);
				this.multicastLock = wifi.createMulticastLock("warsmash:lan-search");
				this.multicastLock.setReferenceCounted(false);
				this.multicastLock.acquire();
			}
			catch (final RuntimeException e) {
				Log.w(TAG, "Cannot take the multicast lock", e);
			}
		}
	}

	@Override
	public synchronized void releaseDiscoveryLock() {
		if ((this.discoveryHolds > 0) && (--this.discoveryHolds == 0) && (this.multicastLock != null)) {
			if (this.multicastLock.isHeld()) {
				this.multicastLock.release();
			}
			this.multicastLock = null;
		}
		stopWatchingIfIdle();
	}

	@SuppressWarnings("deprecation")
	@Override
	public synchronized void acquireSessionLock() {
		startWatching();
		if (this.sessionHolds++ > 0) {
			return;
		}
		try {
			// Low latency counts only while the app is on the screen; the lock is the best the system offers there.
			final int mode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ? WifiManager.WIFI_MODE_FULL_LOW_LATENCY
					: WifiManager.WIFI_MODE_FULL_HIGH_PERF;
			this.wifiLock = this.context.getSystemService(WifiManager.class).createWifiLock(mode, "warsmash:lan-game");
			this.wifiLock.setReferenceCounted(false);
			this.wifiLock.acquire();
			this.cpuLock = this.context.getSystemService(PowerManager.class)
					.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "warsmash:lan-game");
			this.cpuLock.setReferenceCounted(false);
			this.cpuLock.acquire();
		}
		catch (final RuntimeException e) {
			Log.w(TAG, "Cannot take the Wi-Fi or CPU lock", e);
		}
		try {
			LanSessionService.start(this.context);
		}
		catch (final RuntimeException e) {
			// Android 12+ refuses it when the app is not on the screen; the game still plays.
			Log.w(TAG, "Cannot start the session service", e);
		}
	}

	/** Whether a network game or its lobby is open. */
	synchronized boolean inSession() {
		return this.sessionHolds > 0;
	}

	@Override
	public synchronized void releaseSessionLock() {
		if ((this.sessionHolds == 0) || (--this.sessionHolds > 0)) {
			return;
		}
		stopWatchingIfIdle();
		if ((this.wifiLock != null) && this.wifiLock.isHeld()) {
			this.wifiLock.release();
		}
		if ((this.cpuLock != null) && this.cpuLock.isHeld()) {
			this.cpuLock.release();
		}
		this.wifiLock = null;
		this.cpuLock = null;
		LanSessionService.stop(this.context);
	}
}
