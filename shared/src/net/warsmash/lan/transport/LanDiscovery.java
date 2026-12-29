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
		/**
		 * The picture of the game's map ({@link net.warsmash.lan.maps.MapPicture}) once {@link #requestPicture} has
		 * brought it whole; empty when the host has none, null until then.
		 */
		public final byte[] picture;
		long lastSeen;

		Found(final GameInfo info, final InetAddress address, final byte[] picture, final long lastSeen) {
			this.info = info;
			this.address = address;
			this.picture = picture;
			this.lastSeen = lastSeen;
		}
	}

	/** Called on the loop thread. */
	public interface Listener {
		void onGameFound(Found game);

		void onGameLost(long gameId);
	}

	/** A picture on its way from a host. */
	private static final class Fetch {
		final int mapCrc32;
		int pictureCrc32;
		/** Null until the first part tells how many there are. */
		byte[][] parts;
		int missing;
		/** Rounds of questions without an answer. */
		int silent;

		Fetch(final int mapCrc32) {
			this.mapCrc32 = mapCrc32;
		}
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
	/** The same for the parts of a picture, so that those who ask for them do not take the answers to searches. */
	private final Allowance pictureAnswers = new Allowance(48, 100);
	/** Pictures asked for; those that were given up stay, so that a host that does not know the question is left alone. */
	private final Map<Long, Fetch> fetches = new HashMap<Long, Fetch>();
	private volatile Picture picture;
	/** The last address {@link #isThisMachine} was asked about, and what it said. */
	private InetAddress lastAsked;
	private boolean lastIsHere;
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

	private static final int PICTURE_PARTS_AT_ONCE = 8;
	private static final int FIRST_PART_MS = 500;
	private static final int NEXT_PARTS_MS = 100;
	private static final int MAX_SILENT = 20;

	/** The picture of the map announced here. */
	private static final class Picture {
		final int mapCrc32;
		final int crc32;
		final byte[] bytes;

		Picture(final int mapCrc32, final byte[] bytes) {
			this.mapCrc32 = mapCrc32;
			this.bytes = bytes;
			this.crc32 = crcOf(bytes);
		}
	}

	private static int crcOf(final byte[] bytes) {
		final java.util.zip.CRC32 crc = new java.util.zip.CRC32();
		crc.update(bytes, 0, bytes.length);
		return (int) crc.getValue();
	}

	public LanDiscovery(final LanLoop loop, final LanNetwork network, final int bindPort, final int targetPort) {
		this.loop = loop;
		this.network = network;
		this.bindPort = bindPort;
		this.targetPort = targetPort;
	}

	public LanDiscovery(final LanLoop loop, final LanNetwork network) {
		this(loop, network, network.discoveryPort(), network.discoveryPort());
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

	/**
	 * The picture of the map with this sum, for those who ask while that map is announced; empty when it has none.
	 */
	public void setPicture(final int mapCrc32, final byte[] bytes) {
		if (bytes.length > LanProtocol.MAX_PICTURE_PARTS * LanProtocol.PICTURE_PART_BYTES) {
			throw new IllegalArgumentException("picture of " + bytes.length + " bytes");
		}
		this.picture = new Picture(mapCrc32, bytes);
	}

	/** Asks the host of a known game for its map's picture, once for each map; see {@link Found#picture}. */
	public void requestPicture(final long gameId) {
		this.loop.run(new Runnable() {
			@Override
			public void run() {
				final Found f = LanDiscovery.this.games.get(gameId);
				if (f == null || f.picture != null) {
					return;
				}
				final Fetch before = LanDiscovery.this.fetches.get(gameId);
				if (before == null || before.mapCrc32 != f.info.mapCrc32) {
					final Fetch fetch = new Fetch(f.info.mapCrc32);
					LanDiscovery.this.fetches.put(gameId, fetch);
					askForParts(gameId, fetch);
				}
			}
		});
	}

	private void askForParts(final long gameId, final Fetch fetch) {
		final Found f = this.games.get(gameId);
		if (!this.opened || f == null || this.fetches.get(gameId) != fetch || f.picture != null
				|| ++fetch.silent > MAX_SILENT) {
			return;
		}
		int asked = 0;
		final int parts = fetch.parts == null ? 1 : fetch.parts.length;
		for (int i = 0; i < parts && asked < PICTURE_PARTS_AT_ONCE; i++) {
			if ((fetch.parts == null || fetch.parts[i] == null) && this.channel != null) {
				asked++;
				send(new LanCodec.PictureRequest(gameId, i), new InetSocketAddress(f.address, this.targetPort));
			}
		}
		this.loop.schedule(fetch.parts == null ? FIRST_PART_MS : NEXT_PARTS_MS, new Runnable() {
			@Override
			public void run() {
				askForParts(gameId, fetch);
			}
		});
	}

	private void send(final LanCodec.Datagram d, final InetSocketAddress to) {
		if (isThisMachine(to.getAddress())) {
			// Host and searcher share the port here, and only one of them gets what is sent to the address alone.
			sendToAll(d);
			return;
		}
		try {
			sendTo(LanCodec.encodeDatagram(d), to);
		}
		catch (final LanProtocolException e) {
			LanLog.warn("cannot encode datagram", e);
		}
	}

	private boolean isThisMachine(final InetAddress address) {
		if (!address.equals(this.lastAsked)) {
			this.lastAsked = address;
			try {
				this.lastIsHere = java.net.NetworkInterface.getByInetAddress(address) != null;
			}
			catch (final java.net.SocketException e) {
				this.lastIsHere = false;
			}
		}
		return this.lastIsHere;
	}

	private void answerPictureRequest(final LanCodec.PictureRequest request, final InetSocketAddress from) {
		final Picture p = this.picture;
		if (this.announced == null || request.gameId != this.announced.gameId || p == null
				|| p.mapCrc32 != this.announced.mapCrc32) {
			return;
		}
		final int parts = (p.bytes.length + LanProtocol.PICTURE_PART_BYTES - 1) / LanProtocol.PICTURE_PART_BYTES;
		if (request.part >= Math.max(1, parts) || !this.pictureAnswers.take()) {
			return;
		}
		final int start = request.part * LanProtocol.PICTURE_PART_BYTES;
		send(new LanCodec.PicturePart(request.gameId, p.mapCrc32, p.crc32, request.part, parts, java.util.Arrays
				.copyOfRange(p.bytes, start, Math.min(p.bytes.length, start + LanProtocol.PICTURE_PART_BYTES))), from);
	}

	private void takePicturePart(final LanCodec.PicturePart p, final InetAddress from) {
		final Found f = this.games.get(p.gameId);
		final Fetch fetch = this.fetches.get(p.gameId);
		if (f == null || f.picture != null || fetch == null || !f.address.equals(from)
				|| p.mapCrc32 != fetch.mapCrc32 || p.part >= Math.max(1, p.parts)) {
			return;
		}
		if (p.parts == 0) {
			pictureCame(f, new byte[0]);
			return;
		}
		if (p.part < p.parts - 1 ? p.bytes.length != LanProtocol.PICTURE_PART_BYTES : p.bytes.length == 0) {
			return;
		}
		if (fetch.parts == null || fetch.parts.length != p.parts || fetch.pictureCrc32 != p.pictureCrc32) {
			fetch.parts = new byte[p.parts][];
			fetch.missing = p.parts;
			fetch.pictureCrc32 = p.pictureCrc32;
		}
		if (fetch.parts[p.part] != null) {
			return;
		}
		fetch.parts[p.part] = p.bytes;
		fetch.silent = 0;
		if (--fetch.missing > 0) {
			return;
		}
		final java.io.ByteArrayOutputStream whole = new java.io.ByteArrayOutputStream();
		for (final byte[] part : fetch.parts) {
			whole.write(part, 0, part.length);
		}
		final byte[] bytes = whole.toByteArray();
		// what does not add up is as good as no picture
		pictureCame(f, crcOf(bytes) == fetch.pictureCrc32 ? bytes : new byte[0]);
	}

	private void pictureCame(final Found f, final byte[] bytes) {
		this.fetches.remove(f.info.gameId);
		final Found shown = new Found(f.info, f.address, bytes, f.lastSeen);
		this.games.put(f.info.gameId, shown);
		if (this.listener != null) {
			this.listener.onGameFound(shown);
		}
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
		this.fetches.clear();
	}

	private void broadcast(final LanCodec.Datagram d) {
		rebindIfNetworkChanged();
		sendToAll(d);
	}

	private void sendToAll(final LanCodec.Datagram d) {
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
			final byte[] shown = known != null && known.info.mapCrc32 == info.mapCrc32 ? known.picture : null;
			final Found f = new Found(info, from.getAddress(), shown, LanLoop.nowMs());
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
				final Found nf = new Found(updated, f.address, f.picture, f.lastSeen);
				this.games.put(p.gameId, nf);
				if (this.listener != null) {
					this.listener.onGameFound(nf);
				}
			}
		}
		else if (d instanceof LanCodec.PictureRequest) {
			answerPictureRequest((LanCodec.PictureRequest) d, from);
		}
		else if (d instanceof LanCodec.PicturePart) {
			takePicturePart((LanCodec.PicturePart) d, from.getAddress());
		}
		else if (d instanceof LanCodec.GameGone) {
			final long id = ((LanCodec.GameGone) d).gameId;
			final Found f = this.games.get(id);
			// another host that has taken the game over meanwhile goes on with it
			if (f == null || !f.address.equals(from.getAddress())) {
				return;
			}
			this.games.remove(id);
			this.fetches.remove(id);
			this.gone.remove(id);
			this.gone.put(id, new Found(f.info, f.address, null, LanLoop.nowMs()));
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
				this.fetches.remove(e.getKey());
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
