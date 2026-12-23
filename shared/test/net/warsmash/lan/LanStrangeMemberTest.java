package net.warsmash.lan;

import static net.warsmash.lan.LanTestSupport.waitFor;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import net.warsmash.lan.LanTestSupport.Node;
import net.warsmash.lan.host.LanHost;
import net.warsmash.lan.protocol.LanData.CmdEntry;
import net.warsmash.lan.protocol.LanData.PresenceEntry;
import net.warsmash.lan.protocol.LanData.TurnData;
import net.warsmash.lan.protocol.LanMessage;
import net.warsmash.lan.protocol.LanMessages;
import net.warsmash.lan.protocol.LanProtocol;

/** Members whose clients send what this engine's never do: the others' game goes on, and it is still their game. */
class LanStrangeMemberTest {
	private final LanTestSupport env = new LanTestSupport();

	@AfterEach
	void tearDown() throws Exception {
		this.env.close();
		waitFor("network threads to end", 3000, () -> LanTestSupport.liveLanThreads().isEmpty());
	}

	/** Everybody is ready and the first one starts. */
	private void start(final Node owner, final RawMember... members) {
		owner.client.setReady(true);
		waitFor("the start", () -> {
			owner.client.requestStart();
			return owner.rec.go;
		});
		for (final RawMember m : members) {
			waitFor("the member's start", () -> m.go);
		}
	}

	private static void goesOn(final Node node) {
		final int from = node.client.lastTurn();
		waitFor("more turns", () -> node.client.lastTurn() > from + 20);
	}

	@Test
	void anObserversOrdersReachNobody() throws Exception {
		this.env.startHost();
		final Node a = this.env.joinAndWait("A");
		final RawMember watcher = new RawMember(this.env, "W", LanProtocol.ROLE_OBSERVER).joined();
		final RawMember referee = new RawMember(this.env, "R", LanProtocol.ROLE_REFEREE).joined();
		start(a, watcher, referee);
		watcher.command(1, (byte) 1);
		referee.command(1, (byte) 1);
		waitFor("the observer's link to end", () -> !watcher.closed.isEmpty());
		waitFor("the referee's link to end", () -> !referee.closed.isEmpty());
		goesOn(a);
		for (final TurnData t : a.rec.turns) {
			assertTrue(t.cmds.isEmpty());
		}
		assertTrue(a.rec.disconnects.isEmpty());
	}

	@Test
	void whoLeavesCommandsNothingInTheTurnsAfter() throws Exception {
		this.env.startHost();
		final Node a = this.env.joinAndWait("A");
		final RawMember b = new RawMember(this.env, "B", LanProtocol.ROLE_PLAYER).joined();
		start(a, b);
		for (int i = 1; i <= 900; i++) {
			b.command(i, (byte) 1);
		}
		b.send(new LanMessages.Leave(LanProtocol.LEAVE_QUIT));
		waitFor("the leaving", () -> !b.closed.isEmpty());
		goesOn(a);
		int leftAt = -1;
		for (final TurnData t : a.rec.turns) {
			if (leftAt >= 0) {
				assertEquals(0, t.cmds.size(), "turn " + t.n + " after the leaving in " + leftAt);
			}
			for (final PresenceEntry e : t.presence) {
				if (e.state == LanProtocol.PRESENCE_LEFT) {
					leftAt = t.n;
				}
			}
		}
		assertTrue(leftAt >= 0);
	}

	/** What a member says when it comes back with the key and the turns it says it has. */
	private static LanMessages.Hello back(final byte[] token, final long gameId, final int haveTurns) {
		final LanMessages.Hello h = RawMember.hello("B", LanProtocol.ROLE_PLAYER);
		h.rejoin = new LanMessages.RejoinData();
		h.rejoin.gameId = gameId;
		h.rejoin.token = token;
		h.rejoin.haveTurns = haveTurns;
		h.rejoin.doneTurn = haveTurns - 1;
		return h;
	}

	@Test
	void turnsTheHostNeverMadeAreNotTakenFromWhoComesBack() throws Exception {
		this.env.startHost();
		final Node a = this.env.joinAndWait("A");
		final RawMember b = new RawMember(this.env, "B", LanProtocol.ROLE_PLAYER).joined();
		start(a, b);
		for (int kind = 0; kind < 2; kind++) {
			// more turns than there are, said in either way of coming back
			final LanMessage greeting = kind == 0 ? back(b.welcome.slotToken, b.welcome.gameId, 1000000)
					: new LanMessages.MigrateHello(b.welcome.participantId, b.welcome.slotToken, Integer.MAX_VALUE,
							new ArrayList<CmdEntry>());
			final RawMember again = new RawMember(this.env, "B", LanProtocol.ROLE_PLAYER, greeting).joined();
			for (int i = 0; i < 200; i++) {
				final List<TurnData> turns = new ArrayList<TurnData>();
				final int next = this.env.host.archive().size();
				for (int n = next; n < next + 20; n++) {
					final List<CmdEntry> commands = new ArrayList<CmdEntry>();
					commands.add(new CmdEntry(LanTestSupport.slotOf(a), n + 1, new byte[] { 66 }));
					final List<PresenceEntry> presence = new ArrayList<PresenceEntry>();
					presence.add(new PresenceEntry(a.client.participantId(), LanProtocol.PRESENCE_LEFT));
					turns.add(new TurnData(n, 2, commands, presence));
				}
				again.send(new LanMessages.TurnFill(turns));
			}
			goesOn(a);
			assertEquals(LanProtocol.PRESENCE_PLAYING, this.env.host.presenceOf(a.client.participantId()));
			waitFor("its return", () -> !again.closed.isEmpty() || again.lastTurn >= a.client.lastTurn() - 5);
		}
		for (final TurnData t : a.rec.turns) {
			assertTrue(t.cmds.isEmpty(), "an order nobody gave in turn " + t.n);
		}
	}

	@Test
	void aKeyOpensItsOwnSeatOnly() throws Exception {
		this.env.startHost();
		final Node a = this.env.joinAndWait("A");
		final RawMember b = new RawMember(this.env, "B", LanProtocol.ROLE_PLAYER).joined();
		final RawMember c = new RawMember(this.env, "C", LanProtocol.ROLE_PLAYER).joined();
		start(a, b, c);
		c.send(new LanMessages.Leave(LanProtocol.LEAVE_QUIT));
		waitFor("the leaving", () -> !c.closed.isEmpty());
		final byte[] wrong = b.welcome.slotToken.clone();
		wrong[3]++;
		final LanMessage[] greetings = { back(wrong, b.welcome.gameId, 0), back(b.welcome.slotToken, 1, 0),
				back(c.welcome.slotToken, c.welcome.gameId, 0),
				new LanMessages.MigrateHello(b.welcome.participantId, wrong, 5, new ArrayList<CmdEntry>()),
				new LanMessages.MigrateHello(99, b.welcome.slotToken, 5, new ArrayList<CmdEntry>()),
				RawMember.hello("D", LanProtocol.ROLE_PLAYER) };
		for (final LanMessage greeting : greetings) {
			final RawMember stranger = new RawMember(this.env, "S", LanProtocol.ROLE_PLAYER, greeting).joined();
			assertTrue(stranger.reject != null, "taken in: " + greeting.getClass().getSimpleName());
		}
		assertTrue(b.closed.isEmpty());
		// the same key again: the newer link counts, and there is still one player
		final RawMember twin = new RawMember(this.env, "B", LanProtocol.ROLE_PLAYER,
				back(b.welcome.slotToken, b.welcome.gameId, 0)).joined();
		waitFor("the older link to end", () -> !b.closed.isEmpty());
		goesOn(a);
		assertTrue(twin.closed.isEmpty());
		assertEquals(3, this.env.host.participantCount());
	}

	@Test
	void whatOnlyAHostSaysEndsTheLinkOfTheMemberThatSaysIt() throws Exception {
		final List<CmdEntry> commands = new ArrayList<CmdEntry>();
		commands.add(new CmdEntry(0, 1, new byte[] { 1 }));
		final TurnData turn = new TurnData(3, 2, commands, new ArrayList<PresenceEntry>());
		final LanMessage[] hosts = { new LanMessages.Turn(turn), new LanMessages.Go(), new LanMessages.GameEnd(0),
				new LanMessages.LagEnd(), new LanMessages.Kicked("x"), new LanMessages.HostChanged(2, 5),
				new LanMessages.Countdown(3), new LanMessages.Presence(1, LanProtocol.PRESENCE_LEFT),
				new LanMessages.MapChunk(0, 1000, new byte[10]), new LanMessages.Redirect("127.0.0.1", 1) };
		final LanHost.Config config = LanTestSupport.hostConfig();
		config.maxSlots = 12;
		this.env.startHost(config);
		final Node a = this.env.joinAndWait("A");
		final RawMember[] members = new RawMember[hosts.length];
		for (int i = 0; i < members.length; i++) {
			members[i] = new RawMember(this.env, "M" + i, LanProtocol.ROLE_PLAYER).joined();
		}
		start(a, members);
		for (int i = 0; i < members.length; i++) {
			members[i].send(hosts[i]);
			final RawMember m = members[i];
			waitFor("the link to end after " + hosts[i].getClass().getSimpleName(), () -> !m.closed.isEmpty());
		}
		assertTrue(a.rec.disconnects.isEmpty());
		assertFalse(a.rec.gameEnded);
		for (final TurnData t : a.rec.turns) {
			assertTrue(t.cmds.isEmpty());
		}
	}
}
