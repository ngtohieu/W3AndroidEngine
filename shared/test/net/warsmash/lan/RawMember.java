package net.warsmash.lan;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import net.warsmash.lan.protocol.LanData;
import net.warsmash.lan.protocol.LanMessage;
import net.warsmash.lan.protocol.LanMessages;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.protocol.LanProtocolException;
import net.warsmash.lan.transport.LanConnection;
import net.warsmash.lan.transport.LanLoop;

/** A member of a game whose client is not this engine's: it plays along as it must, and sends whatever a test says. */
final class RawMember implements LanConnection.Listener {
	final List<String> closed = new CopyOnWriteArrayList<String>();
	final List<LanMessage> heard = new CopyOnWriteArrayList<LanMessage>();
	final AtomicInteger frames = new AtomicInteger();
	volatile LanMessages.Welcome welcome;
	volatile LanMessages.Reject reject;
	volatile LanGameSetup setup;
	volatile boolean go;
	volatile int lastTurn = -1;
	volatile LanConnection conn;
	/** Whether it reports the turns it was given as played. */
	volatile boolean acknowledges = true;
	final LanLoop loop;
	private final int role;
	private final LanMessage greeting;

	RawMember(final LanTestSupport env, final String name, final int role) throws IOException {
		this(env, name, role, null);
	}

	/** @param greeting what it says first, or null for the greeting of someone who joins */
	RawMember(final LanTestSupport env, final String name, final int role, final LanMessage greeting)
			throws IOException {
		this.role = role;
		this.greeting = greeting != null ? greeting : hello(name, role);
		this.loop = env.newLoop("raw-" + name);
		this.loop.connect(new InetSocketAddress("127.0.0.1", env.port), 2000, new LanLoop.ConnectCallback() {
			@Override
			public void onConnected(final LanConnection connection) {
				connection.setListener(RawMember.this);
				RawMember.this.conn = connection;
				connection.send(RawMember.this.greeting);
			}

			@Override
			public void onFailed(final IOException error) {
				RawMember.this.closed.add("not connected: " + error);
			}
		});
	}

	static LanMessages.Hello hello(final String name, final int role) {
		final LanMessages.Hello h = new LanMessages.Hello();
		h.engineVersion = LanTestSupport.VERSION;
		h.buildCommit = "abc";
		h.dataChecksum = LanTestSupport.DATA;
		h.playerName = name;
		h.wantedRole = role;
		return h;
	}

	RawMember joined() {
		LanTestSupport.waitFor("welcome", () -> this.welcome != null || this.reject != null || !this.closed.isEmpty());
		return this;
	}

	void send(final LanMessage m) {
		this.conn.send(m);
	}

	void command(final int seq, final byte... bytes) {
		send(new LanMessages.Cmd(seq, bytes));
	}

	@Override
	public void onMessage(final LanConnection c, final LanMessage m) {
		this.frames.incrementAndGet();
		switch (m.type()) {
		case LanProtocol.WELCOME:
			this.welcome = (LanMessages.Welcome) m;
			if (this.role == LanProtocol.ROLE_PLAYER) {
				c.send(new LanMessages.Ready(true));
			}
			break;
		case LanProtocol.REJECT:
			this.reject = (LanMessages.Reject) m;
			break;
		case LanProtocol.START:
			this.setup = ((LanMessages.Start) m).setup;
			c.send(new LanMessages.Loaded());
			break;
		case LanProtocol.GO:
			this.go = true;
			break;
		case LanProtocol.TURN:
			this.lastTurn = ((LanMessages.Turn) m).turn.n;
			if (this.acknowledges) {
				c.send(new LanMessages.TurnDone(this.lastTurn));
			}
			break;
		case LanProtocol.TURN_BLOCK:
			try {
				final List<LanData.TurnData> turns = ((LanMessages.TurnBlock) m).unpack();
				this.lastTurn = turns.get(turns.size() - 1).n;
			}
			catch (final LanProtocolException e) {
				throw new IllegalStateException(e);
			}
			c.send(new LanMessages.TurnDone(this.lastTurn));
			break;
		case LanProtocol.LOBBY_STATE:
			break;
		default:
			this.heard.add(m);
			break;
		}
	}

	@Override
	public void onClosed(final LanConnection c, final String reason) {
		this.closed.add(reason);
	}
}
