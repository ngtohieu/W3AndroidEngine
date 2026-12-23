package net.warsmash.lan;

import static net.warsmash.lan.LanTestSupport.waitFor;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.Socket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import net.warsmash.lan.LanTestSupport.Node;
import net.warsmash.lan.LanTestSupport.Recorder;
import net.warsmash.lan.host.LanHost;
import net.warsmash.lan.protocol.LanData.CmdEntry;
import net.warsmash.lan.protocol.LanData.TurnData;
import net.warsmash.lan.protocol.LanMessage;
import net.warsmash.lan.protocol.LanMessages;
import net.warsmash.lan.protocol.LanProtocol;

/** Members that send far more than anybody plays with: the others' turns come in time and nothing piles up. */
class LanFloodTest {
	private final LanTestSupport env = new LanTestSupport();

	/** Also when each turn came and how many messages did. */
	private static final class Watch extends Recorder {
		final List<Long> times = Collections.synchronizedList(new ArrayList<Long>());
		volatile int lobbies;
		volatile int progress;

		@Override
		public void onTurn(final TurnData t) {
			super.onTurn(t);
			this.times.add(System.nanoTime());
		}

		@Override
		public void onLobby(final LanMessages.LobbyState l) {
			super.onLobby(l);
			this.lobbies++;
		}

		@Override
		public void onLoadProgress(final int participant, final int percent) {
			this.progress++;
		}

		/** The longest time without a turn since that many had come, in milliseconds. */
		long longestGap(final int from) {
			long longest = 0;
			synchronized (this.times) {
				for (int i = Math.max(1, from); i < this.times.size(); i++) {
					longest = Math.max(longest, this.times.get(i) - this.times.get(i - 1));
				}
			}
			return longest / 1000000;
		}
	}

	@AfterEach
	void tearDown() throws Exception {
		this.env.close();
		waitFor("network threads to end", 3000, () -> LanTestSupport.liveLanThreads().isEmpty());
	}

	private Node watching(final String name) throws Exception {
		final Node n = this.env.join(LanTestSupport.clientConfig(name), new Watch());
		waitFor("welcome of " + name, () -> n.rec.welcome != null);
		return n;
	}

	private void start(final Node owner, final RawMember... members) {
		owner.client.setReady(true);
		waitFor("the start", () -> {
			owner.client.requestStart();
			return owner.rec.go;
		});
		for (final RawMember m : members) {
			waitFor("the member's start", () -> m.go);
		}
		waitFor("turns", () -> owner.client.lastTurn() > 10);
	}

	/** Sends at a pace of ten thousand a second for that many milliseconds. */
	private static void flood(final int ms, final java.util.function.IntConsumer send) throws Exception {
		final long start = System.nanoTime();
		int sent = 0;
		while (sent < ms * 10) {
			final long due = (System.nanoTime() - start) / 100000L;
			while (sent < Math.min(due, ms * 10)) {
				send.accept(++sent);
			}
			Thread.sleep(1);
		}
	}

	/** The turn the command of that player came in, or -1. */
	private static int turnWith(final Node node, final int slot, final byte first) {
		for (final TurnData t : node.rec.turns) {
			for (final CmdEntry e : t.cmds) {
				if (e.slot == slot && e.bytes[0] == first) {
					return t.n;
				}
			}
		}
		return -1;
	}

	@Test
	void tenThousandOrdersASecondOfOneMemberDelayNobody() throws Exception {
		this.env.startHost();
		final Node a = watching("A");
		final RawMember b = new RawMember(this.env, "B", LanProtocol.ROLE_PLAYER).joined();
		start(a, b);
		final int from = a.rec.turns.size();
		final byte[] order = new byte[30];
		flood(1500, i -> b.send(new LanMessages.Cmd(i, order)));
		assertTrue(b.closed.isEmpty(), "nobody has to wait for the member: " + b.closed);
		final int asked = a.client.lastTurn();
		a.client.sendCommand(new byte[] { 77 });
		waitFor("the other's order", () -> turnWith(a, LanTestSupport.slotOf(a), (byte) 77) >= 0);
		final int came = turnWith(a, LanTestSupport.slotOf(a), (byte) 77);
		assertTrue(came - asked <= 20, "order of turn " + asked + " in turn " + came);
		assertEquals(0, a.rec.lagEvents);
		assertTrue(((Watch) a.rec).longestGap(from) < LanTestSupport.scaled(100), "a gap of " + ((Watch) a.rec).longestGap(from));
		for (final TurnData t : a.rec.turns) {
			assertTrue(t.cmds.size() <= LanProtocol.MAX_COMMANDS_PER_TURN + 1);
		}
	}

	/** The lines and signals the host leaves out come back in no turn; the player's orders after them still go out. */
	@Test
	void commandsLeftOutByTheHostDoNotStopThePlayersOrders() throws Exception {
		final LanHost.Config config = LanTestSupport.hostConfig();
		config.commandValidator = new LanHost.CommandValidator() {
			@Override
			public boolean accept(final int slot, final byte[] command) {
				return true;
			}

			@Override
			public boolean pass(final int slot, final byte[] command) {
				return command[0] != 2;
			}
		};
		this.env.startHost(config);
		final Node a = watching("A");
		start(a);
		for (int round = 0; round < 3; round++) {
			for (int i = 0; i < 500; i++) {
				a.client.sendCommand(new byte[] { 2 });
			}
			final byte order = (byte) (70 + round);
			a.client.sendCommand(new byte[] { order });
			waitFor("order " + order, () -> turnWith(a, LanTestSupport.slotOf(a), order) >= 0);
		}
	}

	/** More of them in a row than a player may have on their way, with no command between that a turn carries. */
	@Test
	void aPlayerWhoseCommandsAreAllLeftOutCanStillGiveOrders() throws Exception {
		final LanHost.Config config = LanTestSupport.hostConfig();
		config.commandValidator = new LanHost.CommandValidator() {
			@Override
			public boolean accept(final int slot, final byte[] command) {
				return true;
			}

			@Override
			public boolean pass(final int slot, final byte[] command) {
				return command[0] != 2;
			}
		};
		this.env.startHost(config);
		final Node a = watching("A");
		final RawMember b = new RawMember(this.env, "B", LanProtocol.ROLE_PLAYER).joined();
		start(a, b);
		for (int i = 0; i < 3 * LanProtocol.MAX_QUEUED_COMMANDS; i++) {
			a.client.sendCommand(new byte[] { 2 });
		}
		a.client.sendCommand(new byte[] { 71 });
		waitFor("the order", () -> turnWith(a, LanTestSupport.slotOf(a), (byte) 71) >= 0);
		// The host says it again when the command comes again, as it does over a new link.
		b.command(1, (byte) 2);
		b.command(1, (byte) 2);
		waitFor("the word of it", () -> b.heard.stream().filter(m -> m.type() == LanProtocol.CMD_LEFT_OUT).count() == 2);
	}

	/** Nothing is made for the commands of a turn that has none, as most have. */
	@Test
	void aTurnWithoutCommandsIsMadeOfLittle() throws Exception {
		this.env.startHost(LanTestSupport.hostConfig());
		start(watching("A"));
		final java.lang.reflect.Method emit = LanHost.class.getDeclaredMethod("emitTurn");
		emit.setAccessible(true);
		final long bytes = this.env.hostLoop.call(() -> {
			final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory
					.getThreadMXBean();
			for (int i = 0; i < 2000; i++) {
				emit.invoke(this.env.host);
			}
			final long before = threads.getThreadAllocatedBytes(Thread.currentThread().getId());
			for (int i = 0; i < 1000; i++) {
				emit.invoke(this.env.host);
			}
			return (threads.getThreadAllocatedBytes(Thread.currentThread().getId()) - before) / 1000;
		});
		// 623 on JDK 17; the arrays, the map and the sets of the commands were 160 more
		assertTrue(bytes < 700, "bytes of a turn without commands: " + bytes);
	}

	@Test
	void manyMembersWithLongOrdersLeaveRoomForAnothersOrder() throws Exception {
		final LanHost.Config config = LanTestSupport.hostConfig();
		config.maxSlots = 12;
		this.env.startHost(config);
		final Node a = watching("A");
		final RawMember[] members = new RawMember[11];
		for (int i = 0; i < members.length; i++) {
			members[i] = new RawMember(this.env, "M" + i, LanProtocol.ROLE_PLAYER).joined();
		}
		start(a, members);
		// orders of a length that leaves no room in a full turn
		final byte[] order = new byte[121];
		for (int i = 1; i <= 1000; i++) {
			for (final RawMember m : members) {
				m.send(new LanMessages.Cmd(i, order));
			}
		}
		waitFor("full turns", () -> {
			int bytes = 0;
			for (final CmdEntry e : a.rec.turns.get(a.rec.turns.size() - 1).cmds) {
				bytes += e.bytes.length + 7;
			}
			return bytes > 40000;
		});
		Thread.sleep(50);
		final int asked = a.client.lastTurn();
		final byte[] group = new byte[398];
		group[0] = 77;
		a.client.sendCommand(group);
		waitFor("the other's order", () -> turnWith(a, LanTestSupport.slotOf(a), (byte) 77) >= 0);
		final int came = turnWith(a, LanTestSupport.slotOf(a), (byte) 77);
		assertTrue(came - asked <= 8, "order of turn " + asked + " in turn " + came);
		// every order in its order
		waitFor("the orders", () -> {
			int last = 0;
			for (final TurnData t : a.rec.turns) {
				last += t.cmds.size();
			}
			return last == 11001;
		});
		final int[] seq = new int[LanProtocol.MAX_SLOTS];
		for (final TurnData t : a.rec.turns) {
			for (final CmdEntry e : t.cmds) {
				assertEquals(++seq[e.slot], e.seq);
			}
		}
	}

	@Test
	void aMemberOutsideThePlayDoesNotHoldTheOthersUp() throws Exception {
		// bytes no client makes: the host ends the link, and nobody waits for who was put out
		this.env.startHost();
		final Node a = watching("A");
		final RawMember b = new RawMember(this.env, "B", LanProtocol.ROLE_PLAYER).joined();
		start(a, b);
		b.command(500, (byte) 1);
		waitFor("the link to end", () -> !b.closed.isEmpty());
		final int from = a.client.lastTurn();
		waitFor("the game to go on", 1000, () -> a.client.lastTurn() > from + 100);
		assertEquals(0, a.rec.lagEvents);
	}

	@Test
	void oneMembersWordDoesNotStopTheGame() throws Exception {
		this.env.startHost();
		final Node a = watching("A");
		final RawMember b = new RawMember(this.env, "B", LanProtocol.ROLE_PLAYER).joined();
		final RawMember watcher = new RawMember(this.env, "W", LanProtocol.ROLE_OBSERVER).joined();
		start(a, b, watcher);
		b.send(new LanMessages.AppState(LanProtocol.SIM_PAUSED));
		watcher.send(new LanMessages.AppState(LanProtocol.SIM_PAUSED));
		Thread.sleep(100);
		final int from = a.rec.turns.size();
		waitFor("turns", () -> a.rec.turns.size() > from + 30);
		for (int i = from; i < from + 30; i++) {
			assertTrue(a.rec.turns.get(i).steps > 0, "turn " + i);
		}
		// a pause of the game is one every client tells of
		a.client.simPaused(true);
		waitFor("the stop", () -> a.rec.turns.get(a.rec.turns.size() - 1).steps == 0);
		a.client.simPaused(false);
		waitFor("the end of it", () -> a.rec.turns.get(a.rec.turns.size() - 1).steps > 0);
		// nor does a client that keeps quiet about a pause let the steps pile up
		b.send(new LanMessages.AppState(LanProtocol.SIM_RESUMED));
		a.client.simPaused(true);
		waitFor("the stop", () -> a.rec.turns.get(a.rec.turns.size() - 1).steps == 0);
	}

	@Test
	void talkOfAnyKindReachesTheOthersNoFasterThanTheyReadIt() throws Exception {
		this.env.startHost();
		final Node a = watching("A");
		final RawMember b = new RawMember(this.env, "B", LanProtocol.ROLE_PLAYER).joined();
		final Watch heard = (Watch) a.rec;
		final int lobbies = heard.lobbies;
		flood(1000, i -> b.send(i % 2 == 0 ? new LanMessages.Ready(i % 4 == 0)
				: new LanMessages.SlotRequest(1, 0, 1, i % 8, 100)));
		b.send(new LanMessages.SlotRequest(1, 3, 1, 5, 90));
		b.send(new LanMessages.Ready(true));
		waitFor("the last word", () -> a.rec.lobby.slots.get(1).race == 3 && a.rec.lobby.slots.get(1).ready);
		assertTrue(heard.lobbies - lobbies < 100, "lobby states: " + (heard.lobbies - lobbies));
		start(a, b);
		final int progress = heard.progress;
		flood(500, i -> b.send(new LanMessages.LoadProgress(0, i % 100)));
		flood(500, i -> b.send(new LanMessages.Chat(LanProtocol.CHAT_ALL, 0, "x" + i)));
		flood(500, i -> b.send(new LanMessages.Ping(i)));
		flood(500, i -> b.send(new LanMessages.Vote(LanProtocol.VOTE_CLAIM_VICTORY)));
		final int from = a.client.lastTurn();
		waitFor("turns", () -> a.client.lastTurn() > from + 20);
		assertTrue(heard.progress - progress <= 101, "progress: " + (heard.progress - progress));
		assertTrue(a.rec.chats.size() <= 20, "chats: " + a.rec.chats.size());
		assertEquals(0, a.rec.lagEvents);
		assertTrue(b.closed.isEmpty());
	}

	@Test
	void connectionsThatSayNothingKeepNobodyOut() throws Exception {
		this.env.timings.helloTimeoutMs = 60000;
		this.env.startHost();
		final List<Socket> silent = new ArrayList<Socket>();
		try {
			for (int i = 0; i < 100; i++) {
				silent.add(new Socket("127.0.0.1", this.env.port));
			}
			final Node a = this.env.joinAndWait("A");
			assertNotNull(a.rec.welcome);
			for (int i = 0; i < 100; i++) {
				silent.add(new Socket("127.0.0.1", this.env.port));
			}
			final Node b = this.env.joinAndWait("B");
			assertNotNull(b.rec.welcome);
			this.env.startGame(a, b);
		}
		finally {
			for (final Socket s : silent) {
				s.close();
			}
		}
	}

	/** The greeting of the member when it comes back with the turns it has. */
	static LanMessage back(final RawMember m, final int haveTurns) {
		final LanMessages.Hello h = RawMember.hello("B", LanProtocol.ROLE_PLAYER);
		h.rejoin = new LanMessages.RejoinData();
		h.rejoin.gameId = m.welcome.gameId;
		h.rejoin.token = m.welcome.slotToken;
		h.rejoin.haveTurns = haveTurns;
		return h;
	}

	@Test
	void comingBackAgainAndAgainWhileTheGameWaitsEndsNoGame() throws Exception {
		this.env.startHost();
		final Node a = watching("A");
		final RawMember b = new RawMember(this.env, "B", LanProtocol.ROLE_PLAYER).joined();
		final RawMember slow = new RawMember(this.env, "S", LanProtocol.ROLE_PLAYER).joined();
		start(a, b, slow);
		slow.acknowledges = false;
		waitFor("the wait", () -> a.rec.lagEvents > 0);
		// the link is one and the same: only the member's part of the game changes, over and over
		RawMember last = b;
		for (int i = 0; i < 120; i++) {
			final RawMember again = new RawMember(this.env, "B", LanProtocol.ROLE_PLAYER, back(b, 0));
			waitFor("an answer", () -> again.welcome != null || !again.closed.isEmpty());
			if (again.welcome != null) {
				again.send(new LanMessages.CaughtUp(0, 0));
			}
			last = again;
		}
		slow.acknowledges = true;
		slow.send(new LanMessages.TurnDone(slow.lastTurn));
		final int from = a.client.lastTurn();
		waitFor("the game to go on", () -> a.client.lastTurn() > from + 5 || a.rec.gameEnded
				|| !a.rec.disconnects.isEmpty());
		assertTrue(a.rec.disconnects.isEmpty(), a.rec.disconnects.toString());
		assertEquals(LanProtocol.STATE_IN_GAME, this.env.host.state());
		assertNotNull(last);
	}

	@Test
	void aWatcherThatReadsNothingDelaysNobodyAndIsGoneSoon() throws Exception {
		this.env.startHost();
		final Node a = watching("A");
		final RawMember b = new RawMember(this.env, "B", LanProtocol.ROLE_PLAYER).joined();
		final RawMember w = new RawMember(this.env, "W", LanProtocol.ROLE_OBSERVER).joined();
		start(a, b, w);
		final int from = a.rec.turns.size();
		final CountDownLatch end = new CountDownLatch(1);
		w.loop.execute(() -> {
			try {
				end.await();
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		});
		try {
			final byte[] order = new byte[LanProtocol.MAX_COMMAND_BYTES];
			for (int i = 1; i <= 1000; i++) {
				b.command(i, order);
			}
			waitFor("the silent link to end", () -> this.env.host.presenceOf(w.welcome.participantId) != LanProtocol.PRESENCE_PLAYING
					|| a.rec.turns.size() > from + 2000);
			assertEquals(0, a.rec.lagEvents);
			assertTrue(((Watch) a.rec).longestGap(from) < LanTestSupport.scaled(100));
		}
		finally {
			end.countDown();
		}
	}

	@Test
	void sumsOfStepsThatNeverWereHideNoDifference() throws Exception {
		final LanHost.Config config = LanTestSupport.hostConfig();
		this.env.startHost(config);
		final Node a = watching("A");
		final Node c = this.env.joinAndWait("C");
		final RawMember b = new RawMember(this.env, "B", LanProtocol.ROLE_PLAYER).joined();
		c.client.setReady(true);
		start(a, b);
		for (int i = 0; i < 2000; i++) {
			b.send(new LanMessages.Checksum(1000000 + i, i, new int[LanProtocol.MAX_CHECKSUM_PARTS]));
		}
		Thread.sleep(100);
		a.client.checksum(20, 5);
		c.client.checksum(20, 6);
		for (int tick = 40; tick < 900; tick += 20) {
			a.client.checksum(tick, tick);
			c.client.checksum(tick, tick);
			// the players of one game are never far apart
			Thread.sleep(10);
		}
		waitFor("the difference", () -> !a.rec.desyncs.isEmpty());
		assertEquals(20, a.rec.desyncs.get(0).tick);
		waitFor("the one that differs to play again", () -> !c.rec.resyncs.isEmpty());
		assertTrue(a.rec.resyncs.isEmpty());
	}
}
