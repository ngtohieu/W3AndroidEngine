package com.etheller.warsmash.lan;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.StandardSocketOptions;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;

import net.warsmash.lan.protocol.LanCodec;
import net.warsmash.lan.protocol.LanMessage;
import net.warsmash.lan.protocol.LanMessages;
import net.warsmash.lan.protocol.LanProtocol;

/**
 * The network between the machines of a {@link LanStorm}: every TCP link from one machine to another goes through it.
 * A machine's connection to the network has a delay, a jitter and a loss (which TCP turns into a longer delay, the
 * order stays), can stand still for a while, lose one direction, and break. What is on its way while the network
 * stands still arrives afterwards, as TCP sends it again; a close is on its way like everything else, so the other
 * end of a broken link does not hear of it at once.
 * <p>
 * Machines find each other by the ports they name in their first message; the network puts its own in their place, so
 * a new host is reached through it too. All sockets are on loopback. One thread.
 */
final class SimulatedNetwork implements AutoCloseable {
	/** One machine's connection to the network. */
	private static final class Uplink {
		int delayMs;
		int jitterMs;
		double loss;
		/** What a link of the machine carries in a millisecond, 0 for no limit. */
		int bytesPerMs;
		long stalledUntil;
		long sendsNothingUntil;
		long hearsNothingUntil;
	}

	private static final int EOF = 1;
	private static final int RESET = 2;

	private static final class Packet {
		final byte[] data;
		final int end;
		final long due;

		Packet(final byte[] data, final int end, final long due) {
			this.data = data;
			this.end = end;
			this.due = due;
		}
	}

	/** One direction of a link. */
	private static final class Pipe {
		final ArrayDeque<Packet> packets = new ArrayDeque<Packet>();
		long lastDue;
		ByteBuffer writing;
		boolean done;
	}

	private final class Link {
		int from = -1;
		final int to;
		SocketChannel source;
		SocketChannel target;
		final Pipe out = new Pipe();
		final Pipe back = new Pipe();
		byte[] first = new byte[0];
		/** Broken for good, without either end hearing of it. */
		boolean dead;
		final int targetPort;

		Link(final SocketChannel source, final int to, final int targetPort) {
			this.source = source;
			this.to = to;
			this.targetPort = targetPort;
		}
	}

	private final class Door {
		final ServerSocketChannel channel;
		final int machine;
		final int targetPort;
		/** The machine is not at this address any more: who comes here gets no answer. */
		boolean left;

		Door(final int machine, final int targetPort) throws IOException {
			this.machine = machine;
			this.targetPort = targetPort;
			this.channel = ServerSocketChannel.open();
			this.channel.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0));
			this.channel.configureBlocking(false);
			this.channel.register(SimulatedNetwork.this.selector, SelectionKey.OP_ACCEPT, this);
		}

		int port() {
			return this.channel.socket().getLocalPort();
		}
	}

	private static final int CHUNK = 16 * 1024;
	/** What TCP waits before it sends a lost packet again, at the pace of the test's clock. */
	private static final int RESEND_MS = 200 / LanStorm.SPEED;

	private final Random random;
	private final Selector selector;
	private final Thread thread;
	private final Map<Integer, Uplink> uplinks = new HashMap<Integer, Uplink>();
	private final Map<Integer, Door> doors = new HashMap<Integer, Door>();
	private final Map<String, Integer> machineOfName = new HashMap<String, Integer>();
	private final Map<Integer, Integer> machineOfParticipant = new HashMap<Integer, Integer>();
	private final List<Link> links = new ArrayList<Link>();
	private final ConcurrentLinkedQueue<Runnable> tasks = new ConcurrentLinkedQueue<Runnable>();
	private final ByteBuffer buffer = ByteBuffer.allocate(CHUNK);
	private java.util.Set<Integer> otherHalf = java.util.Collections.emptySet();
	private long splitUntil;
	private volatile boolean closed;
	private volatile Throwable failure;

	SimulatedNetwork(final long seed) throws IOException {
		this.random = new Random(seed);
		this.selector = Selector.open();
		this.thread = new Thread(this::run, "sim-net");
		this.thread.setDaemon(true);
		this.thread.start();
	}

	private static long now() {
		return System.nanoTime() / 1_000_000L;
	}

	private void later(final Runnable task) {
		this.tasks.add(task);
		this.selector.wakeup();
	}

	private Uplink uplink(final int machine) {
		return this.uplinks.computeIfAbsent(machine, m -> new Uplink());
	}

	// ------------------------------------------------------------------ the network's shape

	void machine(final int machine, final String playerName) {
		later(() -> this.machineOfName.put(playerName, machine));
	}

	void participant(final int participant, final int machine) {
		later(() -> this.machineOfParticipant.put(participant, machine));
	}

	/** The port the others reach that machine's port through. */
	int open(final int machine, final int targetPort) throws Exception {
		final java.util.concurrent.FutureTask<Integer> f = new java.util.concurrent.FutureTask<Integer>(
				() -> door(machine, targetPort));
		later(f);
		return f.get();
	}

	private int door(final int machine, final int targetPort) throws IOException {
		Door d = this.doors.get(targetPort);
		if ((d == null) || (d.machine != machine) || !d.channel.isOpen()) {
			d = new Door(machine, targetPort);
			this.doors.put(targetPort, d);
		}
		return d.port();
	}

	void quality(final int machine, final int delayMs, final int jitterMs, final double loss) {
		later(() -> {
			final Uplink u = uplink(machine);
			u.delayMs = delayMs;
			u.jitterMs = jitterMs;
			u.loss = loss;
		});
	}

	void bandwidth(final int machine, final int bytesPerMs) {
		later(() -> uplink(machine).bytesPerMs = bytesPerMs);
	}

	/** Nothing passes to or from the machine for a while; then all of it does. */
	void stall(final int machine, final long ms) {
		later(() -> uplink(machine).stalledUntil = now() + ms);
	}

	/** Nothing the machine sends arrives for a while. */
	void mute(final int machine, final long ms) {
		later(() -> uplink(machine).sendsNothingUntil = now() + ms);
	}

	/** Nothing sent to the machine arrives for a while. */
	void deafen(final int machine, final long ms) {
		later(() -> uplink(machine).hearsNothingUntil = now() + ms);
	}

	/** Every link of the machine is reset at both ends and the network is away for that long. */
	void cut(final int machine, final long ms) {
		later(() -> {
			for (final Link l : new ArrayList<Link>(this.links)) {
				if ((l.from == machine) || (l.to == machine)) {
					reset(l);
				}
			}
			uplink(machine).stalledUntil = now() + ms;
		});
	}

	/** The machine's links carry nothing any more and neither end is told; new links work. */
	void halfOpen(final int machine) {
		later(() -> {
			for (final Link l : this.links) {
				if ((l.from == machine) || (l.to == machine)) {
					l.dead = true;
				}
			}
		});
	}

	/** The network falls into two for a while: nothing passes between the machines given and the others. */
	void split(final java.util.Set<Integer> half, final long ms) {
		later(() -> {
			this.otherHalf = half;
			this.splitUntil = now() + ms;
		});
	}

	/**
	 * The machine gets another address: its own sockets fail at once, the others' stay open and hear nothing, and
	 * where it listened nobody answers.
	 */
	void move(final int machine) {
		later(() -> {
			for (final Link l : new ArrayList<Link>(this.links)) {
				if ((l.from == machine) || (l.to == machine)) {
					l.dead = true;
					l.out.packets.clear();
					l.back.packets.clear();
					final SocketChannel own = l.from == machine ? l.source : l.target;
					reset(own);
					if ((l.source == null || !l.source.isOpen()) && (l.target == null || !l.target.isOpen())) {
						this.links.remove(l);
					}
				}
			}
			for (final java.util.Iterator<Door> it = this.doors.values().iterator(); it.hasNext();) {
				final Door d = it.next();
				if (d.machine == machine) {
					d.left = true;
					it.remove();
				}
			}
		});
	}

	/** The machine is back on the network after {@link #unplug}. */
	void plugIn(final int machine) {
		later(() -> uplink(machine).stalledUntil = 0);
	}

	int openLinks() {
		final java.util.concurrent.FutureTask<Integer> f = new java.util.concurrent.FutureTask<Integer>(
				() -> this.links.size());
		later(f);
		try {
			return f.get();
		}
		catch (final Exception e) {
			throw new IllegalStateException(e);
		}
	}

	/** Whether the machine's own link to the network stands still. */
	boolean standsStill(final int machine) {
		final java.util.concurrent.FutureTask<Boolean> f = new java.util.concurrent.FutureTask<Boolean>(
				() -> uplink(machine).stalledUntil > now());
		later(f);
		try {
			return f.get();
		}
		catch (final Exception e) {
			throw new IllegalStateException(e);
		}
	}

	/** The machine is switched off: no end of its links hears a word, and who connects gets no answer. */
	void unplug(final int machine) {
		later(() -> uplink(machine).stalledUntil = Long.MAX_VALUE);
	}

	// ------------------------------------------------------------------ the thread

	private void run() {
		try {
			while (!this.closed) {
				Runnable task;
				while ((task = this.tasks.poll()) != null) {
					task.run();
				}
				boolean busy = false;
				for (final Link l : new ArrayList<Link>(this.links)) {
					deliver(l, l.out, l.from, l.to);
					deliver(l, l.back, l.to, l.from);
					if (l.out.done && l.back.done) {
						closeQuietly(l.source);
						closeQuietly(l.target);
						this.links.remove(l);
					}
					busy |= !l.out.packets.isEmpty() || !l.back.packets.isEmpty();
				}
				this.selector.select(busy ? 1 : 20);
				final java.util.Iterator<SelectionKey> it = this.selector.selectedKeys().iterator();
				while (it.hasNext()) {
					final SelectionKey key = it.next();
					it.remove();
					if (!key.isValid()) {
						continue;
					}
					if (key.attachment() instanceof Door) {
						accept((Door) key.attachment());
					}
					else {
						read((Link) key.attachment(), (SocketChannel) key.channel());
					}
				}
			}
		}
		catch (final Throwable t) {
			this.failure = t;
		}
		finally {
			for (final SelectionKey key : this.selector.keys()) {
				closeQuietly(key.channel());
			}
			for (final Link l : this.links) {
				closeQuietly(l.source);
				closeQuietly(l.target);
			}
			closeQuietly(this.selector);
		}
	}

	private static void closeQuietly(final java.io.Closeable c) {
		try {
			if (c != null) {
				c.close();
			}
		}
		catch (final IOException e) {
			// it is gone either way
		}
	}

	private void accept(final Door door) throws IOException {
		final SocketChannel c = door.channel.accept();
		if (c == null) {
			return;
		}
		if (door.left) {
			c.configureBlocking(false);
			final Link l = new Link(c, door.machine, door.targetPort);
			l.dead = true;
			this.links.add(l);
			c.register(this.selector, SelectionKey.OP_READ, l);
			return;
		}
		if (!listens(door.targetPort)) {
			// The machine's program is gone: from now on its port refuses, as it does without this network.
			reset(c);
			closeQuietly(door.channel);
			return;
		}
		c.configureBlocking(false);
		c.setOption(StandardSocketOptions.TCP_NODELAY, true);
		final Link l = new Link(c, door.machine, door.targetPort);
		this.links.add(l);
		c.register(this.selector, SelectionKey.OP_READ, l);
	}

	private static boolean listens(final int port) {
		try (java.net.ServerSocket probe = new java.net.ServerSocket()) {
			probe.setReuseAddress(true);
			probe.bind(new InetSocketAddress(port));
			return false;
		}
		catch (final IOException e) {
			return true;
		}
	}

	private void read(final Link l, final SocketChannel c) {
		final Pipe pipe = c == l.source ? l.out : l.back;
		final int sender = c == l.source ? l.from : l.to;
		final int receiver = c == l.source ? l.to : l.from;
		this.buffer.clear();
		final int n;
		try {
			n = c.read(this.buffer);
		}
		catch (final IOException e) {
			if (l.dead) {
				hungUp(l, c);
				return;
			}
			c.keyFor(this.selector).cancel();
			send(l, pipe, sender, receiver, null, RESET);
			return;
		}
		if (n < 0) {
			if (l.dead) {
				hungUp(l, c);
				return;
			}
			c.keyFor(this.selector).cancel();
			send(l, pipe, sender, receiver, null, EOF);
			return;
		}
		if ((n == 0) || l.dead) {
			return;
		}
		byte[] data = Arrays.copyOf(this.buffer.array(), n);
		if ((c == l.source) && (l.from < 0)) {
			l.first = Arrays.copyOf(l.first, l.first.length + data.length);
			System.arraycopy(data, 0, l.first, l.first.length - data.length, data.length);
			data = introduce(l);
			if (data == null) {
				return;
			}
			send(l, pipe, l.from, l.to, data, 0);
			return;
		}
		send(l, pipe, sender, receiver, data, 0);
	}

	/** One end of a dead link is closed, of which the other one never hears. */
	private void hungUp(final Link l, final SocketChannel c) {
		closeQuietly(c);
		if (!l.source.isOpen() && ((l.target == null) || !l.target.isOpen())) {
			this.links.remove(l);
		}
	}

	/** The first message names the sender and the port it can be reached at: that becomes one of this network's. */
	private byte[] introduce(final Link l) {
		final byte[] all = l.first;
		int start = 0;
		while (all.length >= (start + LanProtocol.FRAME_HEADER)) {
			final int length = ByteBuffer.wrap(all).getInt(start + 1);
			final int end = start + LanProtocol.FRAME_HEADER + length;
			if (all.length < end) {
				return null;
			}
			try {
				LanMessage m = LanCodec.decodeBody(all[start] & 0xFF, all, start + LanProtocol.FRAME_HEADER, length);
				if (m instanceof LanMessages.Hello) {
					final LanMessages.Hello h = (LanMessages.Hello) m;
					l.from = this.machineOfName.get(h.playerName);
					if (h.listenPort != 0) {
						h.listenPort = door(l.from, h.listenPort);
					}
				}
				else if (m instanceof LanMessages.MigrateHello) {
					final LanMessages.MigrateHello h = (LanMessages.MigrateHello) m;
					l.from = this.machineOfParticipant.get(h.participantId);
					if (h.listenPort != 0) {
						final LanMessages.MigrateHello via = new LanMessages.MigrateHello(h.participantId, h.token, h.lastTurn,
								h.doneTurn, h.pending, door(l.from, h.listenPort));
						via.digest = h.digest;
						m = via;
					}
				}
				else {
					// a host that asks for another one of its game says what it has before it says who it is
					start = end;
					continue;
				}
				final byte[] frame = LanCodec.encodeFrame(m);
				final byte[] data = Arrays.copyOf(all, start + frame.length + all.length - end);
				System.arraycopy(frame, 0, data, start, frame.length);
				System.arraycopy(all, end, data, start + frame.length, all.length - end);
				return data;
			}
			catch (final Exception e) {
				throw new IllegalStateException(e);
			}
		}
		return null;
	}

	private void send(final Link l, final Pipe pipe, final int from, final int to, final byte[] data, final int end) {
		long wait = 0;
		for (final int machine : new int[] { from, to }) {
			if (machine < 0) {
				continue;
			}
			final Uplink u = uplink(machine);
			wait += u.delayMs + (u.jitterMs == 0 ? 0 : this.random.nextInt(u.jitterMs + 1));
			for (int resend = RESEND_MS; (u.loss > 0) && (this.random.nextDouble() < u.loss); resend *= 2) {
				wait += resend;
			}
		}
		int bytesPerMs = Integer.MAX_VALUE;
		for (final int machine : new int[] { from, to }) {
			if ((machine >= 0) && (uplink(machine).bytesPerMs > 0)) {
				bytesPerMs = Math.min(bytesPerMs, uplink(machine).bytesPerMs);
			}
		}
		pipe.lastDue = Math.max(pipe.lastDue, now() + wait) + ((data == null ? 0 : data.length) / bytesPerMs);
		pipe.packets.add(new Packet(data, end, pipe.lastDue));
	}

	private boolean passes(final Link l, final int from, final int to, final long now) {
		if (l.dead || ((from >= 0) && (to >= 0) && (this.splitUntil > now)
				&& (this.otherHalf.contains(from) != this.otherHalf.contains(to)))) {
			return false;
		}
		if (from >= 0) {
			final Uplink u = uplink(from);
			if ((u.stalledUntil > now) || (u.sendsNothingUntil > now)) {
				return false;
			}
		}
		if (to >= 0) {
			final Uplink u = uplink(to);
			if ((u.stalledUntil > now) || (u.hearsNothingUntil > now)) {
				return false;
			}
		}
		return true;
	}

	private void deliver(final Link l, final Pipe pipe, final int from, final int to) {
		final long now = now();
		while (!pipe.done && !pipe.packets.isEmpty() && (pipe.packets.peek().due <= now)
				&& passes(l, from, to, now)) {
			final Packet p = pipe.packets.peek();
			if ((pipe == l.out) && (l.target == null)) {
				if (p.end != 0) {
					pipe.done = true;
					l.back.done = true;
					return;
				}
				try {
					l.target = SocketChannel.open();
					l.target.socket().connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), l.targetPort), 20);
					l.target.configureBlocking(false);
					l.target.setOption(StandardSocketOptions.TCP_NODELAY, true);
					l.target.register(this.selector, SelectionKey.OP_READ, l);
				}
				catch (final java.net.SocketTimeoutException e) {
					// a frozen machine takes no more links: who asks gets no answer
					l.dead = true;
					return;
				}
				catch (final IOException e) {
					reset(l);
					return;
				}
			}
			final SocketChannel c = pipe == l.out ? l.target : l.source;
			try {
				if (p.end == EOF) {
					c.shutdownOutput();
					pipe.done = true;
				}
				else if (p.end == RESET) {
					reset(l);
				}
				else {
					if (pipe.writing == null) {
						pipe.writing = ByteBuffer.wrap(p.data);
					}
					c.write(pipe.writing);
					if (pipe.writing.hasRemaining()) {
						return;
					}
					pipe.writing = null;
				}
			}
			catch (final IOException e) {
				// that end is closed already, which its own direction reports
				pipe.done = true;
			}
			pipe.packets.poll();
		}
	}

	private void reset(final Link l) {
		reset(l.source);
		reset(l.target);
		this.links.remove(l);
		l.out.done = true;
		l.back.done = true;
	}

	private static void reset(final SocketChannel c) {
		if (c == null) {
			return;
		}
		try {
			c.setOption(StandardSocketOptions.SO_LINGER, 0);
		}
		catch (final IOException e) {
			// closed already
		}
		closeQuietly(c);
	}

	@Override
	public void close() throws Exception {
		this.closed = true;
		this.selector.wakeup();
		this.thread.join(5000);
		if (this.failure != null) {
			throw new IllegalStateException("the simulated network failed", this.failure);
		}
	}
}
