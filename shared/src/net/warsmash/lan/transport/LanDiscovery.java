package net.warsmash.lan.transport;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.net.StandardSocketOptions;
import java.nio.ByteBuffer;
import java.nio.channels.DatagramChannel;
import java.nio.channels.SelectionKey;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.warsmash.lan.Allowance;
import net.warsmash.lan.protocol.LanCodec;
import net.warsmash.lan.protocol.LanData.GameInfo;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.protocol.LanProtocolException;

/**
 * UDP discovery on the loop thread: hosts announce every few seconds and answer SEARCH, searchers keep a table of
 * games that expires entries nobody refreshed. Datagrams with a foreign magic are ignored without a trace.
 */
public final class LanDiscovery implements LanLoop.Handler {
	public static final class Found {
		public final GameInfo info;
		/** Address of the announcing host; the game is reachable at this address and {@code info.tcpPort}. */
		public final InetAddress address;
		long lastSeen;

		Found(final GameInfo info, final InetAddress address, final long lastSeen) {
			this.info = info;
			this.address = address;
			this.lastSeen = lastSeen;
		}
	}

	/** Called on the loop thread. */
	public interface Listener {
		void onGameFound(Found game);

		void onGameLost(long gameId);
	}

	/** Called on the loop thread. */
	public interface OtherHostListener {
		/** Another host announces the game announced here. */
		void onSameGame(GameInfo info, InetAddress address);
	}

	private final LanLoop loop;
	private final LanNetwork network;
	private final int bindPort;
	private final int targetPort;
	/** Games kept from announcements; a network flooded with made-up games cannot grow the list without end. */
	private static final int MAX_GAMES = 64;

	/** Of these from one address: a machine hosts one game, or a few when it is shared or behind a router. */
	private static final int MAX_GAMES_OF_ONE = 8;

	private final Map<Long, Found> games = new HashMap<Long, Found>();
	/** Games whose host said lately that they are gone, with that time: an announcement may arrive after it. */
	private final Map<Long, Found> gone = new LinkedHashMap<Long, Found>();
	/** Searches still answered: an answer is longer than the question, and goes to whoever the question names. */
	private final Allowance answers = new Allowance(50, 50);
	private DatagramChannel channel;
	private SelectionKey key;
	private Listener listener;
	private volatile OtherHostListener otherHostListener;
	private GameInfo announced;
	private LanLoop.Timer announceTimer;
	private LanLoop.Timer expiryTimer;
	private boolean lockHeld;
	/** Open from {@link #open()} to {@link #close()}, also while the socket is being replaced. */
	private boolean opened;
	private int boundRevision;
	private volatile int binds;

	public LanDiscovery(final LanLoop loop, final LanNetwork network, final int bindPort, final int targetPort) {
		this.loop = loop;
		this.network = network;
		this.bindPort = bindPort;
		this.targetPort = targetPort;
	}

	public LanDiscovery(final LanLoop loop, final LanNetwork network) {
		this(loop, network, LanProtocol.DEFAULT_PORT, LanProtocol.DEFAULT_PORT);
	}

	public void setListener(final Listener listener) {
		this.listener = listener;
	}

	public void setOtherHostListener(final OtherHostListener listener) {
		this.otherHostListener = listener;
	}

	public void open() throws IOException {
		try {
			this.loop.call(new java.util.concurrent.Callable<Void>() {
				@Override
				public Void call() throws IOException {
					openOnLoop();
					return null;
				}
			});
		}
		catch (final IOException e) {
			throw e;
		}
		catch (final Exception e) {
			throw new IOException(e);
		}
	}

	private void openOnLoop() throws IOException {
		if (this.opened) {
			return;
		}
		this.network.acquireDiscoveryLock();
		this.lockHeld = true;
		try {
			bindChannel();
		}
		catch (final IOException e) {
			releaseLock();
			throw e;
		}
		this.opened = true;
		this.loop.addShutdownHook(new Runnable() {
			@Override
			public void run() {
				closeOnLoop();
			}
		});
		scheduleExpiry();
	}

	private void bindChannel() throws IOException {
		// read first: a change during the bind is then seen as a change at the next check
		final int revision = this.network.networkRevision();
		final DatagramChannel ch = DatagramChannel.open();
		try {
			ch.setOption(StandardSocketOptions.SO_REUSEADDR, Boolean.TRUE);
			ch.setOption(StandardSocketOptions.SO_BROADCAST, Boolean.TRUE);
			ch.bind(new InetSocketAddress(this.bindPort));
			ch.configureBlocking(false);
			this.key = ch.register(this.loop.selector(), SelectionKey.OP_READ, this);
		}
		catch (final IOException e) {
			ch.close();
			throw e;
		}
		this.channel = ch;
		this.boundRevision = revision;
		this.binds++;
	}

	private void closeChannel() {
		if (this.key != null) {
			this.key.cancel();
			this.key = null;
		}
		if (this.channel != null) {
			try {
				this.channel.close();
			}
			catch (final IOException e) {
				LanLog.warn("closing discovery socket", e);
			}
			this.channel = null;
		}
	}

	/**
	 * A socket keeps the network it was opened on, so after a Wi-Fi switch or a VPN coming up it sends and hears
	 * nothing useful. It is replaced when the network revision moved, and again at the next check if that failed.
	 */
	private void rebindIfNetworkChanged() {
		if (!this.opened || (this.channel != null && this.boundRevision == this.network.networkRevision())) {
			return;
		}
		closeChannel();
		try {
			bindChannel();
		}
		catch (final IOException e) {
			LanLog.warn("cannot reopen discovery socket", e);
		}
	}

	/** How many sockets this discovery has opened: one, plus one for every network change it followed. */
	public int bindCount() {
		return this.binds;
	}

	public int boundPort() {
		return this.channel == null ? -1 : ((InetSocketAddress) this.channel.socket().getLocalSocketAddress()).getPort();
	}

	private void releaseLock() {
		if (this.lockHeld) {
			this.lockHeld = false;
			this.network.releaseDiscoveryLock();
		}
	}

	/** Broadcasts a SEARCH; announcing hosts answer with their GAME_INFO. */
	public void search() {
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				broadcast(new LanCodec.Search(LanProtocol.PROTOCOL_VERSION));
			}
		});
	}

	/** Sends a SEARCH to one address: a host there answers if it has a game, whatever the broadcasts do. */
	public void searchAt(final InetAddress address) {
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				rebindIfNetworkChanged();
				if (LanDiscovery.this.channel == null) {
					return;
				}
				try {
					sendTo(LanCodec.encodeDatagram(new LanCodec.Search(LanProtocol.PROTOCOL_VERSION)),
							new InetSocketAddress(address, LanDiscovery.this.targetPort));
				}
				catch (final LanProtocolException e) {
					LanLog.warn("cannot encode datagram", e);
				}
			}
		});
	}

	/** Starts (or updates) announcing a game: sent now and every {@code announceMs}. */
	public void announce(final GameInfo info) {
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				LanDiscovery.this.announced = info;
				if (LanDiscovery.this.announceTimer == null) {
					announceTick();
				}
				else {
					broadcastAnnouncement(info);
				}
			}
		});
	}

	public void stopAnnouncing() {
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				stopAnnouncingOnLoop();
			}
		});
	}

	private void stopAnnouncingOnLoop() {
		if (this.announced != null) {
			broadcast(new LanCodec.GameGone(this.announced.gameId));
		}
		this.announced = null;
		if (this.announceTimer != null) {
			this.announceTimer.cancel();
			this.announceTimer = null;
		}
	}

	private void announceTick() {
		this.announceTimer = null;
		if (this.announced == null || !this.opened) {
			return;
		}
		broadcastAnnouncement(this.announced);
		this.announceTimer = this.loop.schedule(this.loop.timings().announceMs, new Runnable() {
			@Override
			public void run() {
				announceTick();
			}
		});
	}

	private void broadcastAnnouncement(final GameInfo info) {
		broadcast(new LanCodec.GameAnnounce(info));
		broadcast(new LanCodec.GamePortrait(info.gameId, info.portrait));
	}

	/** Snapshot of the known games. */
	public List<Found> games() {
		try {
			return this.loop.call(new java.util.concurrent.Callable<List<Found>>() {
				@Override
				public List<Found> call() {
					return new ArrayList<Found>(LanDiscovery.this.games.values());
				}
			});
		}
		catch (final Exception e) {
			return new ArrayList<Found>();
		}
	}

	public void close() {
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				closeOnLoop();
			}
		});
	}

	private void closeOnLoop() {
		stopAnnouncingOnLoop();
		if (this.expiryTimer != null) {
			this.expiryTimer.cancel();
			this.expiryTimer = null;
		}
		closeChannel();
		this.opened = false;
		releaseLock();
		this.games.clear();
		this.gone.clear();
	}

	private void broadcast(final LanCodec.Datagram d) {
		rebindIfNetworkChanged();
		if (this.channel == null) {
			return;
		}
		final byte[] data;
		try {
			data = LanCodec.encodeDatagram(d);
		}
		catch (final LanProtocolException e) {
			LanLog.warn("cannot encode datagram", e);
			return;
		}
		for (final InetAddress a : this.network.broadcastAddresses()) {
			sendTo(data, new InetSocketAddress(a, this.targetPort));
		}
	}

	private void sendTo(final byte[] data, final SocketAddress to) {
		try {
			this.channel.send(ByteBuffer.wrap(data), to);
		}
		catch (final IOException e) {
			// no route on this interface; other targets may still work
		}
	}

	@Override
	public void onKey(final SelectionKey k) throws IOException {
		final byte[] buf = new byte[2048];
		for (int i = 0; i < 32 && this.channel != null; i++) {
			final ByteBuffer bb = ByteBuffer.wrap(buf);
			final SocketAddress from = this.channel.receive(bb);
			if (from == null) {
				return;
			}
			handle(buf, bb.position(), (InetSocketAddress) from);
		}
	}

	private void handle(final byte[] buf, final int len, final InetSocketAddress from) {
		final LanCodec.Datagram d;
		try {
			d = LanCodec.decodeDatagram(buf, 0, len);
		}
		catch (final LanProtocolException e) {
			return;
		}
		if (d == null) {
			return;
		}
		if (d instanceof LanCodec.Search) {
			if (this.announced != null && this.answers.take()) {
				try {
					sendTo(LanCodec.encodeDatagram(new LanCodec.GameAnnounce(this.announced)), from);
					sendTo(LanCodec.encodeDatagram(
							new LanCodec.GamePortrait(this.announced.gameId, this.announced.portrait)), from);
				}
				catch (final LanProtocolException e) {
					LanLog.warn("cannot encode announcement", e);
				}
			}
		}
		else if (d instanceof LanCodec.GameAnnounce) {
			final GameInfo info = ((LanCodec.GameAnnounce) d).info;
			if (this.announced != null && info.gameId == this.announced.gameId) {
				// its own broadcast comes back too
				final OtherHostListener l = this.otherHostListener;
				if (l != null && (info.hostId != this.announced.hostId || info.tcpPort != this.announced.tcpPort)) {
					l.onSameGame(info, from.getAddress());
				}
				return;
			}
			final Found left = this.gone.get(info.gameId);
			if (left != null && left.address.equals(from.getAddress()) && left.info.tcpPort == info.tcpPort
					&& LanLoop.nowMs() - left.lastSeen < this.loop.timings().announceMs / 2) {
				return;
			}
			final Found known = this.games.get(info.gameId);
			if (known == null && (this.games.size() >= MAX_GAMES || gamesFrom(from.getAddress()) >= MAX_GAMES_OF_ONE)) {
				return;
			}
			if (known != null) {
				// the portrait travels in its own datagram; keep what it told us between announcements
				info.portrait = known.info.portrait;
			}
			final Found f = new Found(info, from.getAddress(), LanLoop.nowMs());
			this.games.put(info.gameId, f);
			if (this.listener != null) {
				this.listener.onGameFound(f);
			}
		}
		else if (d instanceof LanCodec.GamePortrait) {
			final LanCodec.GamePortrait p = (LanCodec.GamePortrait) d;
			final Found f = this.games.get(p.gameId);
			if (f != null && !p.portrait.equals(f.info.portrait)) {
				// the listener holds the old Found; hand it a new one instead of changing it under the reader
				final GameInfo updated = f.info.copy();
				updated.portrait = p.portrait;
				final Found nf = new Found(updated, f.address, f.lastSeen);
				this.games.put(p.gameId, nf);
				if (this.listener != null) {
					this.listener.onGameFound(nf);
				}
			}
		}
		else if (d instanceof LanCodec.GameGone) {
			final long id = ((LanCodec.GameGone) d).gameId;
			final Found f = this.games.get(id);
			// another host that has taken the game over meanwhile goes on with it
			if (f == null || !f.address.equals(from.getAddress())) {
				return;
			}
			this.games.remove(id);
			this.gone.remove(id);
			this.gone.put(id, new Found(f.info, f.address, LanLoop.nowMs()));
			if (this.gone.size() > MAX_GAMES) {
				this.gone.remove(this.gone.keySet().iterator().next());
			}
			if (this.listener != null) {
				this.listener.onGameLost(id);
			}
		}
	}

	private int gamesFrom(final InetAddress address) {
		int from = 0;
		for (final Found f : this.games.values()) {
			from += f.address.equals(address) ? 1 : 0;
		}
		return from;
	}

	private void scheduleExpiry() {
		this.expiryTimer = this.loop.schedule(Math.max(50, this.loop.timings().announceMs / 2), new Runnable() {
			@Override
			public void run() {
				expire();
			}
		});
	}

	private void expire() {
		rebindIfNetworkChanged();
		final long limit = LanLoop.nowMs() - this.loop.timings().gameExpiryMs;
		this.gone.values().removeIf(f -> f.lastSeen < limit);
		final Iterator<Map.Entry<Long, Found>> it = this.games.entrySet().iterator();
		while (it.hasNext()) {
			final Map.Entry<Long, Found> e = it.next();
			if (e.getValue().lastSeen < limit) {
				it.remove();
				if (this.listener != null) {
					this.listener.onGameLost(e.getKey());
				}
			}
		}
		if (this.opened) {
			scheduleExpiry();
		}
	}
}
