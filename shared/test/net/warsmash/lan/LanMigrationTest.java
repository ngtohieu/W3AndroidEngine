package net.warsmash.lan;

import static net.warsmash.lan.LanSessionTest.sender;
import static net.warsmash.lan.LanSessionTest.settle;
import static net.warsmash.lan.LanTestSupport.assertConsistent;
import static net.warsmash.lan.LanTestSupport.waitFor;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;

import net.warsmash.lan.LanTestSupport.Node;
import net.warsmash.lan.LanTestSupport.Recorder;
import net.warsmash.lan.client.LanClient;
import net.warsmash.lan.host.LanHost;
import net.warsmash.lan.maps.MapSeats;
import net.warsmash.lan.protocol.LanData.CmdEntry;
import net.warsmash.lan.protocol.LanData.PresenceEntry;
import net.warsmash.lan.protocol.LanData.SlotInfo;
import net.warsmash.lan.protocol.LanData.TurnData;
import net.warsmash.lan.protocol.LanMessage;
import net.warsmash.lan.protocol.LanMessages;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.transport.LanConnection;
import net.warsmash.lan.transport.LanFaultInjector;
import net.warsmash.lan.transport.LanLoop;

/** The host is gone: the next participant takes the game (or the lobby) over and everybody goes on. */
@Timeout(360)
class LanMigrationTest {
	private final LanTestSupport env = new LanTestSupport();

	/** Tells what a participant heard of host changes. */
	private static final class Hosts extends Recorder {
		final List<Integer> changed = new CopyOnWriteArrayList<Integer>();
		final List<Integer> firstTurns = new CopyOnWriteArrayList<Integer>();
		volatile int migrating;
		volatile LanHost promoted;
		volatile Runnable whenMigrating = () -> { };

		@Override
		public void onMigrating() {
			this.migrating++;
			this.whenMigrating.run();
		}

		@Override
		public void onHostChanged(final int newHost, final int firstTurn) {
			this.changed.add(newHost);
			this.firstTurns.add(firstTurn);
		}

		@Override
		public void onPromoted(final LanHost host) {
			this.promoted = host;
		}
	}

	@AfterEach
	void tearDown() throws Exception {
		this.env.close();
		waitFor("network threads to end", 3000, () -> LanTestSupport.liveLanThreads().isEmpty());
	}

	private LanClient.Config candidate(final String name) {
		final LanClient.Config c = LanTestSupport.clientConfig(name);
		c.hostTemplate = LanTestSupport.hostConfig();
		c.reconnectMs = 20000;
		return c;
	}

	private Node join(final String name, final Hosts rec) throws Exception {
		final Node n = this.env.join(candidate(name), rec);
		waitFor("welcome of " + name, () -> n.rec.welcome != null || !n.rec.rejects.isEmpty());
		return n;
	}

	/** The host, its own player (which has no template, being on the host's machine), and the given players. */
	private Node startHostAndPlayer() throws Exception {
		this.env.timings.hostGoneMs = 300;
		this.env.timings.migrateWaitMs = 1500;
		this.env.timings.reconnectRetryMs = 30;
		this.env.startHost();
		return this.env.joinAndWait("Host");
	}

	/** The machine of the host dies: its network thread and its player. */
	private void killHostMachine(final Node hostPlayer) {
		hostPlayer.loop.shutdown();
		this.env.hostLoop.shutdown();
	}

	private static int hostSteps(final List<TurnData> turns, final int from) {
		int steps = 0;
		for (int i = from; i < turns.size(); i++) {
			steps += turns.get(i).steps;
		}
		return steps;
	}

	@Test
	void theNextPlayerTakesAGameOverAndEveryCommandCountsOnce() throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		final Hosts ra = new Hosts();
		final Hosts rb = new Hosts();
		final Hosts rc = new Hosts();
		final Node a = join("A", ra);
		final Node b = join("B", rb);
		final Node c = join("C", rc);
		this.env.startGame(hostPlayer, a, b, c);
		final Thread sa = sender(a, 0, 150, 1);
		final Thread sb = sender(b, 1, 150, 2);
		final Thread sc = sender(c, 2, 150, 3);
		waitFor("some turns", () -> a.client.lastTurn() > 20 && b.client.lastTurn() > 20);
		final int hostId = hostPlayer.client.participantId();
		killHostMachine(hostPlayer);
		sa.join();
		sb.join();
		sc.join();
		settle(150, a, b, c);

		assertNotNull(ra.promoted, "the first player after the host takes the game over");
		assertNull(rb.promoted);
		assertNull(rc.promoted);
		final int aId = a.client.participantId();
		assertEquals(aId, b.client.hostId());
		assertEquals(aId, c.client.hostId());
		assertTrue(rb.changed.contains(aId) && rc.changed.contains(aId) && ra.changed.contains(aId));
		assertTrue(rb.migrating >= 1 && rc.migrating >= 1);
		assertConsistent(150, a, b, c);
		// the old host is gone for everybody, in the same turn
		int goneTurn = -1;
		for (final TurnData t : a.rec.turns) {
			for (final PresenceEntry e : t.presence) {
				if (e.participant == hostId && e.state == LanProtocol.PRESENCE_ABSENT) {
					goneTurn = t.n;
				}
			}
		}
		assertTrue(goneTurn > 0, "the new host's first turn says the old one is absent");
		for (final TurnData t : b.rec.turns) {
			if (t.n == goneTurn) {
				assertEquals(1, t.presence.size());
			}
		}
		assertTrue(hostSteps(a.rec.turns, goneTurn) > 0, "the game goes on");
	}

	@Test
	void turnsOnlyTheOthersHoldAreHandedToTheNewHost() throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		final Hosts ra = new Hosts();
		final Hosts rb = new Hosts();
		final Node a = join("A", ra);
		final Node b = join("B", rb);
		// the next host's own link is slow: when the host dies it lacks turns B has
		final LanFaultInjector slow = new LanFaultInjector(3);
		a.loop.setFaultInjector(slow);
		this.env.startGame(hostPlayer, a, b);
		final Thread sa = sender(a, 0, 100, 1);
		final Thread sb = sender(b, 1, 100, 2);
		waitFor("turns", () -> b.client.lastTurn() > 60);
		// its network stands still for a moment: the host sends on to the others, up to its sync limit
		slow.freeze(800);
		Thread.sleep(250);
		final int bHad = b.client.lastTurn();
		killHostMachine(hostPlayer);
		sa.join();
		sb.join();
		settle(100, a, b);
		assertNotNull(ra.promoted);
		assertConsistent(100, a, b);
		assertTrue(ra.promoted.archive().size() > bHad, "its archive has what B held");
		assertTrue(ra.promoted.filledTurns() > 0, "some of them were handed over by B");
	}

	@Test
	void aLobbyGoesOnWithTheNextOwnerAndStartsAGame() throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		final Hosts ra = new Hosts();
		final Hosts rb = new Hosts();
		final Node a = join("A", ra);
		final Node b = join("B", rb);
		b.client.slotRequest(3, 2, 1, 7, 60);
		waitFor("B moved", () -> rb.lobby != null && rb.lobby.slots.get(3).participantId == b.client.participantId());
		a.client.setReady(true);
		waitFor("A ready", () -> rb.lobby.slots.get(1).ready);
		killHostMachine(hostPlayer);
		waitFor("the new host", () -> ra.promoted != null);
		waitFor("B at the new host", () -> !rb.changed.isEmpty() && !ra.changed.isEmpty());
		waitFor("a new owner", () -> rb.lobby != null && rb.lobby.ownerId == a.client.participantId()
				&& rb.lobby.slots.get(0).kind == LanProtocol.SLOT_OPEN);
		assertNotNull(ra.promoted);
		// seats and choices stay as they were
		assertEquals(b.client.participantId(), rb.lobby.slots.get(3).participantId);
		assertEquals(2, rb.lobby.slots.get(3).race);
		assertEquals(60, rb.lobby.slots.get(3).handicap);
		assertTrue(rb.lobby.slots.get(1).ready, "the ready mark of A stays");
		// the lobby works: B readies and A starts
		b.client.setReady(true);
		waitFor("B ready", () -> ra.lobby != null && ra.lobby.slots.get(3).ready);
		a.client.requestStart();
		waitFor("go", () -> ra.go && rb.go);
		final Thread sa = sender(a, 0, 50, 1);
		final Thread sb = sender(b, 1, 50, 2);
		sa.join();
		sb.join();
		settle(50, a, b);
		assertConsistent(50, a, b);
	}

	/** B's requests while no host answers, then its seat at the next host once that has heard them. */
	private Hosts seatRequestsWithoutAHost(final java.util.function.Consumer<Node> requests) throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		final Hosts ra = new Hosts();
		final Hosts rb = new Hosts();
		final Node a = join("A", ra);
		final Node b = join("B", rb);
		waitFor("B knows all", () -> rb.lobby != null && rb.lobby.members.size() >= 2);
		killHostMachine(hostPlayer);
		waitFor("the loss is known", () -> rb.reconnecting > 0 || b.client.isMigrating());
		requests.accept(b);
		waitFor("the new host", () -> ra.promoted != null && !rb.changed.isEmpty());
		waitFor("a new owner", () -> rb.lobby != null && rb.lobby.ownerId == a.client.participantId());
		// Chat is answered after every request before it.
		b.client.chat(LanProtocol.CHAT_ALL, "heard");
		waitFor("the requests heard", () -> !rb.chats.isEmpty());
		return rb;
	}

	private static SlotInfo seatOf(final Hosts who) {
		for (final SlotInfo seat : who.lobby.slots) {
			if (seat.kind == LanProtocol.SLOT_HUMAN && seat.name.equals("B")) {
				return seat;
			}
		}
		return null;
	}

	@Test
	void aSeatAskedForWithoutAHostIsTakenAtTheNextOne() throws Exception {
		final SlotInfo seat = seatOf(seatRequestsWithoutAHost(b -> b.client.slotRequest(3, 2, 1, 7, 60)));
		assertEquals(3, seat.index);
		assertEquals(2, seat.race);
		assertEquals(1, seat.team);
		assertEquals(7, seat.color);
		assertEquals(60, seat.handicap);
	}

	@Test
	void choicesMadeOneAfterAnotherWithoutAHostAllCount() throws Exception {
		// Each names the others as the lobby still shows them: seat 2, race 0, team 2, color 2, handicap 100.
		final SlotInfo seat = seatOf(seatRequestsWithoutAHost(b -> {
			b.client.slotRequest(2, 3, 2, 2, 100);
			b.client.slotRequest(2, 0, 2, 9, 100);
			b.client.slotRequest(2, 4, 2, 2, 100);
			b.client.slotRequest(2, 0, 2, 2, 70);
		}));
		assertEquals(2, seat.index);
		assertEquals(4, seat.race, "the last race asked for");
		assertEquals(9, seat.color);
		assertEquals(70, seat.handicap);
	}

	/** The last request names everything as the lobby shows it, which takes the choice before it back and no other. */
	@Test
	void aChoiceSetBackWithoutAHostLeavesTheOthers() throws Exception {
		final SlotInfo seat = seatOf(seatRequestsWithoutAHost(b -> {
			b.client.slotRequest(2, 3, 2, 2, 100);
			b.client.slotRequest(2, 0, 2, 2, 70);
			b.client.slotRequest(2, 0, 2, 9, 100);
			b.client.slotRequest(2, 0, 2, 2, 100);
		}));
		assertEquals(3, seat.race);
		assertEquals(70, seat.handicap);
		assertEquals(2, seat.color, "the color was set back");
	}

	/**
	 * A lobby state is what tells the client that its request was heard.
	 */
	@Test
	void aRefusedRequestIsAnsweredWithTheLobby() throws Exception {
		startHostAndPlayer();
		final Hosts ra = new Hosts();
		final Hosts rb = new Hosts();
		final Node a = join("A", ra);
		final Node b = join("B", rb);
		waitFor("B knows all", () -> rb.lobby != null && seatOf(rb) != null && rb.lobby.slots.stream()
				.anyMatch(s -> s.participantId == a.client.participantId()));
		final int seatOfA = rb.lobby.slots.stream().filter(s -> s.kind == LanProtocol.SLOT_HUMAN
				&& s.participantId == a.client.participantId()).findFirst().get().index;
		final int[] refused = { seatOfA, 200 };
		for (int i = 0; i < refused.length; i++) {
			final int heard = i + 1;
			final Object before = rb.lobby;
			b.client.slotRequest(refused[i], 2, 1, 7, 60);
			// Chat is answered after every request before it.
			b.client.chat(LanProtocol.CHAT_ALL, "heard");
			waitFor("the request heard", () -> rb.chats.size() >= heard);
			assertNotSame(before, rb.lobby, "request " + refused[i]);
			assertEquals(2, seatOf(rb).index);
			assertEquals(0, seatOf(rb).race);
		}
	}

	@Test
	void aSeatTheNextHostCannotGiveIsNotTaken() throws Exception {
		final SlotInfo seat = seatOf(seatRequestsWithoutAHost(b -> b.client.slotRequest(1, 2, 1, 7, 60)));
		assertEquals(2, seat.index);
		assertEquals(0, seat.race);
		assertEquals(100, seat.handicap);
	}

	/** The host stands still with its connections open, as when its machine has just gone off the network. */
	private java.util.concurrent.CountDownLatch stallHost() {
		final java.util.concurrent.CountDownLatch dead = new java.util.concurrent.CountDownLatch(1);
		this.env.hostLoop.execute(() -> {
			try {
				dead.await();
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		});
		return dead;
	}

	private void waitForNextHost(final Node next, final Hosts nextRec, final Node other, final Hosts otherRec) {
		waitFor("the new host", () -> nextRec.promoted != null
				&& otherRec.lobby.ownerId == next.client.participantId());
		waitUntilHeard(other, otherRec);
	}

	/** Chat is answered after every request before it; one said while the link is broken is lost. */
	private static void waitUntilHeard(final Node node, final Hosts rec) {
		final int chats = rec.chats.size();
		final long[] next = new long[1];
		waitFor("the requests heard", () -> {
			final long now = System.currentTimeMillis();
			if (now >= next[0]) {
				next[0] = now + 500;
				node.client.chat(LanProtocol.CHAT_ALL, "heard");
			}
			return rec.chats.size() > chats;
		});
	}

	@Test
	void choicesTheDyingHostNeverReadAreAllMadeAtTheNextOne() throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		final Hosts ra = new Hosts();
		final Hosts rb = new Hosts();
		final Node a = join("A", ra);
		final Node b = join("B", rb);
		waitFor("B knows all", () -> rb.lobby != null && rb.lobby.members.size() >= 2);
		final java.util.concurrent.CountDownLatch dead = stallHost();
		b.client.slotRequest(2, 3, 2, 2, 100);
		b.client.slotRequest(2, 0, 2, 9, 100);
		b.client.slotRequest(2, 0, 2, 2, 70);
		Thread.sleep(100);
		killHostMachine(hostPlayer);
		dead.countDown();
		waitForNextHost(a, ra, b, rb);
		assertEquals(3, seatOf(rb).race);
		assertEquals(9, seatOf(rb).color);
		assertEquals(70, seatOf(rb).handicap);
	}

	@Test
	void aLobbyStateSentBeforeTheChoiceDoesNotAnswerIt() throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		final Hosts ra = new Hosts();
		final Hosts rb = new Hosts();
		final Node a = join("A", ra);
		final Node b = join("B", rb);
		waitFor("B knows all", () -> rb.lobby != null && rb.lobby.members.size() >= 2);
		final LanFaultInjector slow = new LanFaultInjector(3);
		slow.freeze(500);
		b.loop.setFaultInjector(slow);
		a.client.setReady(true);
		waitFor("A ready", () -> ra.lobby.slots.get(1).ready);
		final java.util.concurrent.CountDownLatch dead = stallHost();
		b.client.slotRequest(2, 3, 2, 2, 100);
		waitFor("the state on its way", () -> rb.lobby.slots.get(1).ready);
		assertEquals(0, seatOf(rb).race);
		killHostMachine(hostPlayer);
		dead.countDown();
		waitForNextHost(a, ra, b, rb);
		assertEquals(3, seatOf(rb).race);
	}

	@Test
	void aChoiceOnlyItsPlayerWasShownIsMadeAgainAtTheNextHost() throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		final Hosts ra = new Hosts();
		final Hosts rb = new Hosts();
		final Node a = join("A", ra);
		final Node b = join("B", rb);
		waitFor("all know all", () -> ra.lobby != null && rb.lobby != null && ra.lobby.members.size() >= 2
				&& rb.lobby.members.size() >= 2);
		final LanFaultInjector cutOff = new LanFaultInjector(3);
		cutOff.freeze(5000);
		a.loop.setFaultInjector(cutOff);
		b.client.slotRequest(2, 3, 2, 2, 100);
		waitFor("B sees it", () -> seatOf(rb).race == 3);
		b.client.setReady(true);
		waitFor("B ready", () -> seatOf(rb).ready);
		killHostMachine(hostPlayer);
		cutOff.thaw();
		waitForNextHost(a, ra, b, rb);
		// a busy lobby is told a little later than the chat is answered
		waitFor("the choice", () -> seatOf(rb).race == 3);
	}

	@Test
	void whatAHostRefusedIsNotAskedOfTheNextOne() throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		final Hosts ra = new Hosts();
		final Hosts rb = new Hosts();
		final Node a = join("A", ra);
		final Node b = join("B", rb);
		waitFor("B knows all", () -> rb.lobby != null && rb.lobby.members.size() >= 2);
		// the color and then the seat of the host's own player, which are free once that is gone
		b.client.slotRequest(2, 3, 2, 0, 100);
		b.client.slotRequest(0, 3, 2, 2, 100);
		waitUntilHeard(b, rb);
		assertEquals(3, seatOf(rb).race);
		assertEquals(2, seatOf(rb).color);
		// a round trip more than the chat needs
		Thread.sleep(100);
		killHostMachine(hostPlayer);
		waitForNextHost(a, ra, b, rb);
		assertEquals(2, seatOf(rb).index);
		assertEquals(3, seatOf(rb).race);
		assertEquals(2, seatOf(rb).color);
	}

	/** B chooses a race while its link is down; meanwhile the lobby's map stays, is sent anew, or changes. */
	private int raceChosenWithoutALink(final java.util.function.UnaryOperator<LanHost.Config> next) throws Exception {
		this.env.timings.reconnectRetryMs = 1000;
		final LanHost.Config hc = LanTestSupport.hostConfig();
		this.env.startHost(hc);
		this.env.joinAndWait("Host");
		final Hosts rb = new Hosts();
		final Node b = join("B", rb);
		waitFor("B in the lobby", () -> rb.lobby != null && seatOf(rb) != null);
		final LanFaultInjector link = new LanFaultInjector(3);
		b.loop.setFaultInjector(link);
		link.cut();
		waitFor("the link to break", () -> rb.reconnecting > 0);
		b.client.slotRequest(seatOf(rb).index, 3, seatOf(rb).team, seatOf(rb).color, 100);
		final LanHost.Config now = next.apply(hc);
		assertTrue(this.env.host.changeMap(now.map, null, now.maxSlots, false));
		waitFor("B back", () -> rb.reconnected > 0);
		waitUntilHeard(b, rb);
		Thread.sleep(100);
		return seatOf(rb).race;
	}

	@Test
	void aChoiceMadeWithoutALinkIsMadeOnTheMapSentAnew() throws Exception {
		assertEquals(3, raceChosenWithoutALink(hc -> hc));
	}

	@Test
	void aChoiceMadeForAnotherMapIsNotMadeOnTheNewOne() throws Exception {
		assertEquals(0, raceChosenWithoutALink(hc -> {
			final LanHost.Config next = LanTestSupport.hostConfig();
			next.map.name = "Another.w3x";
			next.map.size = 2000;
			return next;
		}));
	}

	/** Forces as in {@link #moveToTheOtherForceUnderTheNextHost}. */
	private static MapSeats twoForces() {
		final MapSeats seats = new MapSeats();
		seats.customForces = true;
		for (int id = 0; id < 4; id++) {
			seats.team[id] = id / 2;
		}
		return seats;
	}

	/** The team a player gets in seat 3 under a former host that hosts again. */
	private int teamUnderAFormerHost(final boolean mapOfItsOwn) throws Exception {
		this.env.timings.hostGoneMs = 300;
		this.env.timings.migrateWaitMs = 1500;
		this.env.timings.reconnectRetryMs = 30;
		final LanHost.Config hc = LanTestSupport.hostConfig();
		this.env.startHost(hc);
		final Node hostPlayer = this.env.joinAndWait("Host");
		final LanHost.Config former = LanTestSupport.hostConfig();
		former.seats = twoForces();
		former.map = hc.map;
		if (!mapOfItsOwn) {
			former.map = LanTestSupport.hostConfig().map;
			former.map.name = "First.w3x";
		}
		final LanClient.Config config = LanTestSupport.clientConfig("A");
		config.templateOnceGuest = former;
		config.reconnectMs = 20000;
		final Hosts ra = new Hosts();
		final Node a = this.env.join(config, ra);
		waitFor("welcome of A", () -> ra.welcome != null);
		// as if its own host had given the lobby to the one it is at
		final java.lang.reflect.Method becomeGuest = LanClient.class.getDeclaredMethod("becomeGuest");
		becomeGuest.setAccessible(true);
		a.loop.call(() -> becomeGuest.invoke(a.client));
		final LanFaultInjector link = new LanFaultInjector(3);
		a.loop.setFaultInjector(link);
		link.cut();
		waitFor("A back", () -> ra.reconnected > 0);
		final Hosts rb = new Hosts();
		final Node b = join("B", rb);
		waitFor("all know all", () -> ra.lobby != null && rb.lobby != null && ra.lobby.members.size() >= 2
				&& rb.lobby.members.size() >= 2);
		killHostMachine(hostPlayer);
		waitForNextHost(a, ra, b, rb);
		b.client.slotRequest(3, 0, 0, 2, 100);
		waitFor("B in seat 3", () -> rb.lobby.slots.get(3).participantId == b.client.participantId());
		return rb.lobby.slots.get(3).team;
	}

	@Test
	void aFormerHostHostsAgainWithTheForcesOfItsMap() throws Exception {
		assertEquals(1, teamUnderAFormerHost(true));
	}

	@Test
	void aFormerHostHostsAnotherMapWithoutTheForcesOfItsOwn() throws Exception {
		assertEquals(0, teamUnderAFormerHost(false));
	}

	private static void assertSeat(final SlotInfo seat, final int kind, final int team) {
		assertEquals(kind, seat.kind, "seat " + seat.index);
		assertEquals(team, seat.team, "seat " + seat.index);
	}

	/** Seats 0 and 1 against seats 2 and 3; the next host reads that from the map after it has joined. */
	private void moveToTheOtherForceUnderTheNextHost(final boolean fixed) throws Exception {
		final MapSeats seats = new MapSeats();
		seats.customForces = true;
		seats.fixed = fixed;
		for (int id = 0; id < 4; id++) {
			seats.team[id] = id / 2;
		}
		this.env.timings.hostGoneMs = 300;
		this.env.timings.migrateWaitMs = 1500;
		this.env.timings.reconnectRetryMs = 30;
		final LanHost.Config hc = LanTestSupport.hostConfig();
		hc.seats = seats;
		this.env.startHost(hc);
		final Node hostPlayer = this.env.joinAndWait("Host");
		final Hosts ra = new Hosts();
		final Hosts rb = new Hosts();
		final LanClient.Config next = candidate("A");
		final Node a = this.env.join(next, ra);
		waitFor("welcome of A", () -> ra.welcome != null);
		final Node b = join("B", rb);
		waitFor("B in seat 2", () -> rb.lobby != null
				&& rb.lobby.slots.get(2).participantId == b.client.participantId());
		next.hostTemplate.seats = seats;
		killHostMachine(hostPlayer);
		waitFor("the new host", () -> ra.promoted != null && !rb.changed.isEmpty());
		waitFor("the seat of the old host", () -> rb.lobby.ownerId == a.client.participantId()
				&& rb.lobby.slots.get(0).kind == LanProtocol.SLOT_OPEN);
		assertSeat(rb.lobby.slots.get(0), LanProtocol.SLOT_OPEN, 0);

		// The lobby asks for a seat with the team the player had.
		b.client.slotRequest(0, 0, 1, 2, 100);
		waitFor("B in seat 0", () -> rb.lobby.slots.get(0).participantId == b.client.participantId());
		assertSeat(rb.lobby.slots.get(0), LanProtocol.SLOT_HUMAN, 0);
		assertSeat(rb.lobby.slots.get(2), LanProtocol.SLOT_OPEN, 1);
		if (!fixed) {
			b.client.slotRequest(0, 0, 1, 2, 100);
			waitFor("B on a team of its choice", () -> rb.lobby.slots.get(0).team == 1);
		}
		b.client.slotRequest(3, 0, 0, 2, 100);
		waitFor("B in seat 3", () -> rb.lobby.slots.get(3).participantId == b.client.participantId());
		assertSeat(rb.lobby.slots.get(3), LanProtocol.SLOT_HUMAN, 1);
		assertSeat(rb.lobby.slots.get(0), LanProtocol.SLOT_OPEN, 0);
	}

	@Test
	void theTeamAForceGaveAMovingPlayerIsNotAskedBackAtTheNextHost() throws Exception {
		final MapSeats seats = new MapSeats();
		seats.customForces = true;
		for (int id = 0; id < 4; id++) {
			seats.team[id] = id / 2;
		}
		this.env.timings.hostGoneMs = 300;
		this.env.timings.migrateWaitMs = 1500;
		this.env.timings.reconnectRetryMs = 30;
		final LanHost.Config hc = LanTestSupport.hostConfig();
		hc.seats = seats;
		this.env.startHost(hc);
		final Node hostPlayer = this.env.joinAndWait("Host");
		final Hosts ra = new Hosts();
		final Hosts rb = new Hosts();
		final Node a = join("A", ra);
		final Node b = join("B", rb);
		b.client.slotRequest(3, 0, 0, 2, 100);
		waitFor("B in seat 3", () -> rb.lobby != null
				&& rb.lobby.slots.get(3).participantId == b.client.participantId() && ra.lobby != null
				&& ra.lobby.slots.get(3).participantId == b.client.participantId());
		assertEquals(1, seatOf(rb).team);
		killHostMachine(hostPlayer);
		waitForNextHost(a, ra, b, rb);
		assertEquals(1, seatOf(rb).team);
	}

	@Test
	void theNextHostOfAMapWithForcesPutsAMovingPlayerOnTheForceOfTheSeat() throws Exception {
		moveToTheOtherForceUnderTheNextHost(false);
	}

	@Test
	void theNextHostKeepsTheTeamsTheMapFixes() throws Exception {
		moveToTheOtherForceUnderTheNextHost(true);
	}

	@Test
	void aHostThatLeavesHandsTheGameOver() throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		final Hosts ra = new Hosts();
		final Hosts rb = new Hosts();
		final Node a = join("A", ra);
		final Node b = join("B", rb);
		this.env.startGame(hostPlayer, a, b);
		waitFor("turns", () -> a.client.lastTurn() > 10);
		final int hostId = hostPlayer.client.participantId();
		hostPlayer.client.leave(LanProtocol.LEAVE_QUIT);
		waitFor("left", () -> this.env.host.presenceOf(hostId) == LanProtocol.PRESENCE_LEFT);
		final boolean[] closed = new boolean[1];
		this.env.host.retire(() -> closed[0] = true);
		waitFor("the new host", () -> ra.promoted != null && rb.changed.size() >= 1);
		final Thread sa = sender(a, 0, 40, 1);
		final Thread sb = sender(b, 1, 40, 2);
		sa.join();
		sb.join();
		settle(40, a, b);
		assertConsistent(40, a, b);
		boolean left = false;
		for (final TurnData t : a.rec.turns) {
			for (final PresenceEntry e : t.presence) {
				if (e.participant == hostId) {
					assertEquals(LanProtocol.PRESENCE_LEFT, e.state, "a leaving host is not just absent");
					left = true;
				}
			}
		}
		assertTrue(left);
		waitFor("retired", () -> closed[0]);
	}

	@Test
	void theStopOfAPausedGameSurvivesTheHostChange() throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		final Hosts ra = new Hosts();
		final Hosts rb = new Hosts();
		final Node a = join("A", ra);
		final Node b = join("B", rb);
		this.env.startGame(hostPlayer, a, b);
		waitFor("turns", () -> a.client.lastTurn() > 10);
		hostPlayer.client.simPaused(true);
		a.client.simPaused(true);
		b.client.simPaused(true);
		waitFor("turns without steps", () -> {
			final List<TurnData> t = b.rec.turns;
			return t.size() > 5 && t.get(t.size() - 1).steps == 0;
		});
		killHostMachine(hostPlayer);
		waitFor("the new host", () -> ra.promoted != null && !rb.changed.isEmpty());
		final int from = a.client.lastTurn() + 1;
		waitFor("turns of the new host", () -> a.client.lastTurn() > from + 30);
		// the new host was told by the others that the game stands still, so its turns hold no steps
		int steps = 0;
		for (int i = from + 2; i < a.rec.turns.size(); i++) {
			steps += a.rec.turns.get(i).steps;
		}
		assertEquals(0, steps);
		a.client.simPaused(false);
		b.client.simPaused(false);
		waitFor("steps again", () -> a.rec.turns.get(a.rec.turns.size() - 1).steps > 0);
	}

	@Test
	void aPlayerWhoWasGoneComesBackToTheNewHostWithItsOldKey() throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		final Hosts ra = new Hosts();
		final Hosts rb = new Hosts();
		final Hosts rc = new Hosts();
		final Node a = join("A", ra);
		final Node b = join("B", rb);
		final Node c = join("C", rc);
		this.env.startGame(hostPlayer, a, b, c);
		waitFor("turns", () -> a.client.lastTurn() > 20);
		final RejoinKey key = c.client.rejoinKey();
		final int cId = c.client.participantId();
		c.loop.shutdown();
		waitFor("C gone", () -> this.env.host.presenceOf(cId) >= 0);
		killHostMachine(hostPlayer);
		waitFor("the new host", () -> ra.promoted != null && !rb.changed.isEmpty());
		final LanHost host = ra.promoted;
		final LanClient.Config config = LanTestSupport.clientConfig("C");
		config.rejoinKey = key;
		final Hosts again = new Hosts();
		final LanClient.Config cfg = config;
		final Node c2 = this.env.joinAt(cfg, again, new InetSocketAddress("127.0.0.1", host.port()));
		waitFor("rejoined", () -> again.caughtUp > 0);
		assertEquals(1, again.rejoins);
		waitFor("playing", () -> host.presenceOf(cId) == LanProtocol.PRESENCE_PLAYING);
		assertEquals(host.archive().size() > 0, true);
		assertTrue(c2.client.lastTurn() >= 0);
	}

	@Test
	void theNextHostIsFoundWhereItIsNowAndNotWhereItWasAtTheStart() throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		final Hosts ra = new Hosts();
		final Hosts rb = new Hosts();
		final Hosts rc = new Hosts();
		final Node a = join("A", ra);
		final Node b = join("B", rb);
		final Node c = join("C", rc);
		this.env.startGame(hostPlayer, a, b, c);
		waitFor("turns", () -> a.client.lastTurn() > 20);
		final RejoinKey key = a.client.rejoinKey();
		final int port = a.client.standbyPort();
		a.loop.shutdown();
		waitFor("the others wait for A", () -> hostPlayer.rec.lagEvents > 0);
		final LanClient.Config config = candidate("A");
		config.rejoinKey = key;
		// somebody else has the old port meanwhile, as another device would have the old address
		try (java.net.ServerSocket other = new java.net.ServerSocket(port)) {
			final Hosts again = new Hosts();
			final Node a2 = this.env.join(config, again);
			waitFor("A is back", () -> again.caughtUp > 0
					&& this.env.host.presenceOf(a2.client.participantId()) == LanProtocol.PRESENCE_PLAYING);
			assertTrue(port != a2.client.standbyPort());
			final int turn = b.client.lastTurn();
			waitFor("everyone knows", () -> b.client.lastTurn() > turn + 5 && c.client.lastTurn() > turn + 5);
			killHostMachine(hostPlayer);
			waitFor("one host for all", () -> again.promoted != null && !rb.changed.isEmpty() && !rc.changed.isEmpty());
			assertNull(rb.promoted);
			assertNull(rc.promoted);
			assertEquals(a2.client.participantId(), b.client.hostId());
			assertEquals(a2.client.participantId(), c.client.hostId());
		}
	}

	@Test
	void aCandidateThatStillSeesTheHostSendsTheAskerBack() throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		final Hosts ra = new Hosts();
		final Node a = join("A", ra);
		this.env.startGame(hostPlayer, a);
		waitFor("turns", () -> a.client.lastTurn() > 5);
		final int standby = a.client.standbyPort();
		assertTrue(standby > 0);
		final LanLoop loop = this.env.newLoop("asker");
		final List<LanMessage> got = new CopyOnWriteArrayList<LanMessage>();
		loop.connect(new InetSocketAddress("127.0.0.1", standby), 2000, new LanLoop.ConnectCallback() {
			@Override
			public void onConnected(final LanConnection c) {
				c.setListener(new LanConnection.Listener() {
					@Override
					public void onMessage(final LanConnection connection, final LanMessage m) {
						got.add(m);
					}

					@Override
					public void onClosed(final LanConnection connection, final String reason) {
					}
				});
				c.send(new LanMessages.MigrateHello(3, new byte[16], 5, new java.util.ArrayList<>(), 0));
			}

			@Override
			public void onFailed(final java.io.IOException error) {
			}
		});
		waitFor("an answer", () -> !got.isEmpty());
		assertTrue(got.get(0) instanceof LanMessages.Redirect);
		assertEquals(this.env.port, ((LanMessages.Redirect) got.get(0)).port);
	}

	@Test
	void whenTheNextOneIsGoneToo_theOneAfterItTakesOver() throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		final Hosts ra = new Hosts();
		final Hosts rb = new Hosts();
		final Hosts rc = new Hosts();
		final Node a = join("A", ra);
		final Node b = join("B", rb);
		final Node c = join("C", rc);
		this.env.startGame(hostPlayer, a, b, c);
		final Thread sb = sender(b, 0, 80, 2);
		final Thread sc = sender(c, 1, 80, 3);
		waitFor("turns", () -> b.client.lastTurn() > 20);
		a.loop.shutdown();
		killHostMachine(hostPlayer);
		sb.join();
		sc.join();
		settle(80, b, c);
		assertNull(ra.promoted);
		assertNotNull(rb.promoted, "the second one in the order takes over");
		assertNull(rc.promoted);
		assertEquals(b.client.participantId(), c.client.hostId());
		LanTestSupport.assertConsistent(80, b, c);
	}

	/** The machine is there, but nothing it sends or gets arrives for a while. */
	private static LanFaultInjector silence(final LanLoop loop) {
		final LanFaultInjector faults = new LanFaultInjector(1);
		loop.setFaultInjector(faults);
		faults.freeze(600000);
		return faults;
	}

	private void shortSilence() {
		this.env.timings.silenceMs = 400;
		this.env.timings.hostGoneMs = 200;
		this.env.timings.hostProbeMs = 200;
		this.env.timings.migrateWaitMs = 500;
		this.env.timings.reconnectRetryMs = 30;
		this.env.timings.absentAfterMs = 60000;
		this.env.timings.continueAfterMs = 20000;
	}

	@Test
	void aPlayerWhoReachesNobodyComesBackToTheGameInsteadOfPlayingItsOwn() throws Exception {
		shortSilence();
		this.env.startHost();
		final Node hostPlayer = this.env.joinAndWait("Host");
		final Hosts ra = new Hosts();
		final Node a = join("A", ra);
		this.env.startGame(hostPlayer, a);
		final LanFaultInjector faults = silence(a.loop);
		waitFor("the search for a host", () -> ra.migrating > 0);
		// longer than it takes to find out that nobody answers
		Thread.sleep(1000);
		assertNull(ra.promoted, "a player that is cut off made a game of its own");
		faults.thaw();
		final int from = a.client.lastTurn();
		waitFor("the turns of the old host", () -> a.client.lastTurn() > from + 20);
		assertNull(ra.promoted);
		waitFor("told", () -> ra.reconnected > 0);
		assertEquals(LanProtocol.PRESENCE_PLAYING, this.env.host.presenceOf(a.client.participantId()));
	}

	@Test
	void aPlayerAloneTakesOverWhenTheHostStaysSilentAsLongAsOthersAreWaitedFor() throws Exception {
		shortSilence();
		this.env.timings.continueAfterMs = 1000;
		this.env.startHost();
		final Node hostPlayer = this.env.joinAndWait("Host");
		final Hosts ra = new Hosts();
		final Node a = join("A", ra);
		this.env.startGame(hostPlayer, a);
		silence(this.env.hostLoop);
		waitFor("the new host", () -> ra.promoted != null && !ra.changed.isEmpty());
		final int from = a.client.lastTurn();
		waitFor("turns", () -> a.client.lastTurn() > from + 20);
	}

	@Test
	void aPlayerAloneWhoseRouterAnswersTakesOverAtOnce() throws Exception {
		shortSilence();
		this.env.startHost();
		final Node hostPlayer = this.env.joinAndWait("Host");
		final Hosts ra = new Hosts();
		final LanClient.Config c = candidate("A");
		// nothing listens there: it refuses, which is an answer too
		c.routers = () -> java.util.Collections.singletonList(new InetSocketAddress("127.0.0.2", 1));
		final Node a = this.env.join(c, ra);
		waitFor("welcome of A", () -> ra.welcome != null);
		this.env.startGame(hostPlayer, a);
		silence(this.env.hostLoop);
		final long silent = System.nanoTime();
		waitFor("the new host", () -> ra.promoted != null && !ra.changed.isEmpty());
		assertTrue(System.nanoTime() - silent < 8_000_000_000L);
		final int from = a.client.lastTurn();
		waitFor("turns", () -> a.client.lastTurn() > from + 20);
	}

	// Windows refuses who connects to a full queue instead of leaving it without an answer.
	@DisabledOnOs(OS.WINDOWS)
	@Test
	void aPlayerAloneWhoseRouterIsSilentTooWaits() throws Exception {
		shortSilence();
		this.env.startHost();
		final Node hostPlayer = this.env.joinAndWait("Host");
		// its queue is full, so that who connects gets no answer
		try (java.net.ServerSocket router = new java.net.ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.2"));
				java.nio.channels.SocketChannel first = java.nio.channels.SocketChannel.open();
				java.nio.channels.SocketChannel second = java.nio.channels.SocketChannel.open()) {
			first.connect(router.getLocalSocketAddress());
			second.connect(router.getLocalSocketAddress());
			final Hosts ra = new Hosts();
			final LanClient.Config c = candidate("A");
			c.routers = () -> java.util.Collections
					.singletonList((InetSocketAddress) router.getLocalSocketAddress());
			final Node a = this.env.join(c, ra);
			waitFor("welcome of A", () -> ra.welcome != null);
			this.env.startGame(hostPlayer, a);
			silence(this.env.hostLoop);
			waitFor("the search for a host", () -> ra.migrating > 0);
			Thread.sleep(1500);
			assertNull(ra.promoted, "a player that is cut off made a game of its own");
		}
	}

	@Test
	void twoPlayersWhoLostTheHostDoNotWaitThatLong() throws Exception {
		shortSilence();
		this.env.startHost();
		final Node hostPlayer = this.env.joinAndWait("Host");
		final Hosts ra = new Hosts();
		final Hosts rb = new Hosts();
		final Node a = join("A", ra);
		final Node b = join("B", rb);
		this.env.startGame(hostPlayer, a, b);
		silence(this.env.hostLoop);
		final long silent = System.nanoTime();
		waitFor("the new host", () -> ra.promoted != null && !ra.changed.isEmpty() && !rb.changed.isEmpty());
		assertTrue(System.nanoTime() - silent < 15_000_000_000L);
		assertNull(rb.promoted);
	}

	@Test
	void aPlayerWhoWasComingBackAndIsGoneWithTheHostIsAbsent() throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		final Hosts ra = new Hosts();
		final Hosts rb = new Hosts();
		final Node a = join("A", ra);
		final LanClient.Config back = candidate("B");
		back.autoCaughtUp = false;
		final Node b = this.env.join(back, rb);
		waitFor("welcome of B", () -> rb.welcome != null);
		this.env.startGame(hostPlayer, a, b);
		b.client.rejoinFromStart();
		final int bId = b.client.participantId();
		waitFor("B known as coming back", () -> a.rec.turns.stream().flatMap(t -> t.presence.stream())
				.anyMatch(e -> e.participant == bId && e.state == LanProtocol.PRESENCE_REJOINING));
		b.loop.shutdown();
		killHostMachine(hostPlayer);
		waitFor("the new host", () -> ra.promoted != null && !ra.changed.isEmpty());
		waitFor("the absence of B", 2000, () -> ra.promoted.presenceOf(bId) == LanProtocol.PRESENCE_ABSENT);
	}

	/** The turns of the last game each was given. */
	private static List<TurnData> lastGame(final Hosts player) {
		final List<TurnData> turns = new java.util.ArrayList<TurnData>(player.turns);
		int first = 0;
		for (int i = 0; i < turns.size(); i++) {
			first = turns.get(i).n == 0 ? i : first;
		}
		return turns.subList(first, turns.size());
	}

	private static void sameTurns(final Hosts one, final Hosts other) throws Exception {
		waitFor("the same turns", () -> lastGame(one).size() > 20 && lastGame(other).size() > 20);
		for (int i = 0; i < 20; i++) {
			assertEquals(java.util.Arrays.toString(lastGame(one).get(i).toBytes()),
					java.util.Arrays.toString(lastGame(other).get(i).toBytes()));
		}
	}

	/**
	 * B is let go by the old host, A does not hear of it, takes over while it loads and starts the game itself. With
	 * {@code played} the old host makes turns before it dies, one of them with an order of B.
	 */
	private void hostDiesBetweenTwoStarts(final Hosts ra, final Hosts rb, final boolean played) throws Exception {
		shortSilence();
		final LanHost.Config config = LanTestSupport.hostConfig();
		if (!played) {
			config.turnIntervalMs = 60000;
		}
		this.env.startHost(config);
		final Node hostPlayer = this.env.joinAndWait("Host");
		final Node a = join("A", ra);
		final LanClient.Config late = candidate("B");
		late.autoLoad = false;
		final Node b = this.env.join(late, rb);
		waitFor("welcome of B", () -> rb.welcome != null);
		hostPlayer.client.setReady(true);
		a.client.setReady(true);
		b.client.setReady(true);
		waitFor("the start", () -> {
			hostPlayer.client.requestStart();
			return rb.setup != null && ra.setup != null;
		});
		final LanFaultInjector faults = silence(a.loop);
		b.client.loaded();
		waitFor("the game of B", () -> b.client.isInGame());
		if (played) {
			b.client.sendCommand(new byte[] { 9 });
			waitFor("its order", () -> rb.turns.stream().anyMatch(t -> !t.cmds.isEmpty()));
		}
		killHostMachine(hostPlayer);
		faults.thaw();
		waitFor("the new host", () -> ra.promoted != null && ra.promoted.state() == LanProtocol.STATE_IN_GAME);
		if (played) {
			waitFor("the word that its game is dropped", () -> !rb.resyncs.isEmpty());
			b.client.resumeTurns();
		}
		b.client.sendCommand(new byte[] { 1, 2, 3 });
		// B hears of it later than A, and until then its last game may still be the dropped one.
		for (final Hosts player : java.util.Arrays.asList(ra, rb)) {
			waitFor("the order of B in a turn", () -> player.turns.stream().flatMap(t -> t.cmds.stream())
					.anyMatch(c -> c.bytes.length == 3));
		}
		sameTurns(ra, rb);
		assertEquals(0, rb.disconnects.size());
	}

	@Test
	void aPlayerTheOldHostLetGoStillGivesOrdersWhenANewHostStartsTheGame() throws Exception {
		hostDiesBetweenTwoStarts(new Hosts(), new Hosts(), false);
	}

	@Test
	void turnsOfAStartTheNewHostNeverHeardOfAreDropped() throws Exception {
		hostDiesBetweenTwoStarts(new Hosts(), new Hosts(), true);
	}

	@Test
	void aNewHostThatGivesWayWhileItsOwnLinkIsBrokenHostsAgainWhenTheOtherOneIsGone() throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		final Hosts ra = new Hosts();
		final Node a = join("A", ra);
		this.env.startGame(hostPlayer, a);
		waitFor("some turns", () -> a.client.lastTurn() > 20);
		killHostMachine(hostPlayer);
		waitFor("the new host", () -> ra.promoted != null);
		final int before = a.client.lastTurn();
		waitFor("its turns", () -> a.client.lastTurn() > before + 5);
		final LanHost first = ra.promoted;
		final java.net.ServerSocket nobody = new java.net.ServerSocket(0);
		final InetSocketAddress gone = new InetSocketAddress("127.0.0.1", nobody.getLocalPort());
		nobody.close();
		final java.lang.reflect.Field conn = LanClient.class.getDeclaredField("conn");
		conn.setAccessible(true);
		final java.lang.reflect.Method giveWay = LanHost.class.getDeclaredMethod("giveWay", InetSocketAddress.class);
		giveWay.setAccessible(true);
		a.loop.call(() -> {
			((net.warsmash.lan.transport.LanConnection) conn.get(a.client)).close("timeout");
			giveWay.invoke(first, gone);
			return null;
		});
		waitFor("a host again", () -> ra.promoted != first);
		final int from = a.client.lastTurn();
		waitFor("turns", () -> a.client.lastTurn() > from + 10);
		assertEquals(0, ra.disconnects.size());
	}

	@Test
	void aPlayerWhoStartsOverRightThenDoesNotTakeTheGameOver() throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		final Hosts ra = new Hosts();
		final Hosts rb = new Hosts();
		final Node a = join("A", ra);
		final Node b = join("B", rb);
		this.env.startGame(hostPlayer, a, b);
		waitFor("some turns", () -> a.client.lastTurn() > 20 && b.client.lastTurn() > 20);
		killHostMachine(hostPlayer);
		a.client.rejoinFromStart();
		waitFor("the new host", () -> ra.promoted != null || rb.promoted != null);
		assertNull(ra.promoted, "it holds none of the game");
		final int from = b.client.lastTurn();
		assertTrue(from >= 20, "the game goes on at " + from);
		waitFor("turns for both", () -> a.client.lastTurn() > from + 10 && b.client.lastTurn() > from + 10);
		sameTurns(ra, rb);
		assertTrue(rb.resyncs.isEmpty());
	}

	/** One of two is back and the host dies before anybody has heard that it plays again. */
	private void hostDiesAsTheOnlyGuestIsBack(final boolean whole) throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		final Node a = join("A", new Hosts());
		this.env.startGame(hostPlayer, a);
		waitFor("some turns", () -> a.client.lastTurn() > 20);
		final RejoinKey key = a.client.rejoinKey();
		a.loop.shutdown();
		final LanClient.Config config = candidate("A");
		config.rejoinKey = key;
		config.autoCaughtUp = false;
		final Hosts again = new Hosts();
		final Node back = this.env.joinAt(config, again, this.env.address());
		waitFor("the game so far", () -> again.rejoins > 0 && back.client.lastTurn() > 20);
		if (!whole) {
			final java.lang.reflect.Field lacks = LanClient.class.getDeclaredField("lacksTheGame");
			lacks.setAccessible(true);
			final java.lang.reflect.Field total = LanClient.class.getDeclaredField("catchUpTotal");
			total.setAccessible(true);
			back.loop.call(() -> {
				lacks.setBoolean(back.client, true);
				// a turn that still comes is not the last one missing
				total.setInt(back.client, Integer.MAX_VALUE);
				return null;
			});
		}
		killHostMachine(hostPlayer);
		if (whole) {
			waitFor("the new host", () -> again.promoted != null);
			final int from = back.client.lastTurn();
			waitFor("turns", () -> back.client.lastTurn() > from + 10);
		}
		else {
			waitFor("the search", () -> again.migrating > 0);
			Thread.sleep(500);
			assertNull(again.promoted, "it does not have the game yet");
		}
		assertEquals(0, again.disconnects.size());
	}

	@Test
	void theOnlyGuestWhoHasJustComeBackTakesTheGameOver() throws Exception {
		hostDiesAsTheOnlyGuestIsBack(true);
	}

	@Test
	void theOnlyGuestWhoHasNotAllOfTheGameYetLooksForTheHost() throws Exception {
		hostDiesAsTheOnlyGuestIsBack(false);
	}

	@Test
	void theFormerHostsPlayerWhoIsBackBeforeTheGameGoesOnIsNotLeftOut() throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		final Hosts ra = new Hosts();
		final Node a = join("A", ra);
		final Node b = join("B", new Hosts());
		this.env.startGame(hostPlayer, a, b);
		waitFor("some turns", () -> a.client.lastTurn() > 20);
		final RejoinKey key = hostPlayer.client.rejoinKey();
		final int id = hostPlayer.client.participantId();
		// B never comes to the new host, which waits for it a while before the game goes on
		b.loop.shutdown();
		killHostMachine(hostPlayer);
		waitFor("the new host", () -> ra.promoted != null);
		final LanClient.Config config = candidate("Host");
		config.rejoinKey = key;
		final Hosts again = new Hosts();
		final Node back = this.env.joinAt(config, again, new InetSocketAddress("127.0.0.1", ra.promoted.port()));
		waitFor("the one who is back", () -> again.rejoins > 0);
		assertTrue(ra.changed.isEmpty(), "the game went on too early for this test");
		waitFor("the game to go on", () -> !ra.changed.isEmpty() && back.client.lastTurn() > 40);
		assertEquals(LanProtocol.PRESENCE_PLAYING, ra.promoted.presenceOf(id));
	}

	/** A participant of a game whose messages the test sends and reads itself. */
	private static final class Bare implements LanConnection.Listener {
		volatile boolean closed;
		/** Whether it answers every turn. */
		volatile boolean plays;
		final java.util.concurrent.BlockingQueue<LanMessage> heard = new java.util.concurrent.LinkedBlockingQueue<LanMessage>();
		private final java.util.concurrent.CompletableFuture<LanConnection> link = new java.util.concurrent.CompletableFuture<LanConnection>();

		Bare(final LanLoop loop, final int port) {
			final Bare self = this;
			loop.connect(new InetSocketAddress("127.0.0.1", port), 2000, new LanLoop.ConnectCallback() {
				@Override
				public void onConnected(final LanConnection c) {
					c.setListener(self);
					Bare.this.link.complete(c);
				}

				@Override
				public void onFailed(final java.io.IOException error) {
					Bare.this.link.completeExceptionally(error);
				}
			});
		}

		LanConnection link() throws Exception {
			return this.link.get(5, java.util.concurrent.TimeUnit.SECONDS);
		}

		void comes(final int id, final int lastTurn) throws Exception {
			link().send(new LanMessages.MigrateHello(id, tokenOf(id), lastTurn,
					new java.util.ArrayList<net.warsmash.lan.protocol.LanData.CmdEntry>()));
		}

		/** The next message of one of these types. */
		LanMessage next(final Integer... types) throws Exception {
			while (true) {
				final LanMessage m = this.heard.poll(5, java.util.concurrent.TimeUnit.SECONDS);
				assertTrue(m != null, "nothing more comes");
				if (java.util.Arrays.asList(types).contains(m.type())) {
					return m;
				}
			}
		}

		@Override
		public void onMessage(final LanConnection connection, final LanMessage m) {
			this.heard.add(m);
			if (this.plays && m.type() == LanProtocol.TURN) {
				connection.send(new LanMessages.TurnDone(((LanMessages.Turn) m).turn.n));
			}
		}

		@Override
		public void onClosed(final LanConnection connection, final String reason) {
			this.closed = true;
		}
	}

	private static byte[] tokenOf(final int id) {
		final byte[] token = new byte[LanProtocol.TOKEN_BYTES];
		token[0] = (byte) id;
		return token;
	}

	/** Participant 2's host of a game of three that still loads, taken over from participant 1; returns its port. */
	private int takenOverWhileLoading(final LanHost[] made) throws Exception {
		return takenOver(made, LanProtocol.STATE_LOADING, 0);
	}

	private int takenOver(final LanHost[] made, final int state, final int turns) throws Exception {
		return takenOver(made, state, turns, 3);
	}

	private int takenOver(final LanHost[] made, final int state, final int turns, final int players) throws Exception {
		final TurnArchive archive = new TurnArchive();
		for (int n = 0; n < turns; n++) {
			archive.append(turn(n, 2, null, null));
		}
		return takenOver(made, state, archive, players);
	}

	private int takenOver(final LanHost[] made, final int state, final TurnArchive archive, final int players)
			throws Exception {
		final LanHost.Takeover game = new LanHost.Takeover();
		game.gameId = 5;
		game.gameState = state;
		game.selfId = 2;
		game.selfToken = tokenOf(2);
		game.previousHost = 1;
		game.archive = archive;
		game.setup = new LanGameSetup();
		game.setup.turnSteps = 2;
		game.setup.gameId = game.gameId;
		for (int id = 1; id <= players; id++) {
			final SlotInfo seat = new SlotInfo();
			seat.index = id - 1;
			seat.kind = LanProtocol.SLOT_HUMAN;
			seat.participantId = id;
			game.setup.slots.add(seat);
			final net.warsmash.lan.protocol.LanData.ParticipantInfo p = new net.warsmash.lan.protocol.LanData.ParticipantInfo();
			p.id = id;
			p.slot = id - 1;
			p.tokenHash = RejoinKey.hash(tokenOf(id));
			game.setup.participants.add(p);
			game.presence.put(id, LanProtocol.PRESENCE_PLAYING);
		}
		game.setup.hostOrder = java.util.stream.IntStream.rangeClosed(1, players).toArray();
		final LanLoop loop = this.env.newLoop("host");
		final LanHost host = loop.call(() -> new LanHost(loop, LanTestSupport.hostConfig(), game));
		final LanLoop.ServerHandle server = loop.listen(0, 1, c -> c.setListener(new LanConnection.Listener() {
			@Override
			public void onMessage(final LanConnection connection, final LanMessage m) {
				host.adopt(c, m);
			}

			@Override
			public void onClosed(final LanConnection connection, final String reason) {
			}
		}));
		host.attachServer(server);
		made[0] = host;
		return server.port();
	}

	private static TurnData turn(final int n, final int steps, final CmdEntry command, final PresenceEntry presence) {
		return new TurnData(n, steps,
				command == null ? new java.util.ArrayList<CmdEntry>() : java.util.Collections.singletonList(command),
				presence == null ? new java.util.ArrayList<PresenceEntry>()
						: java.util.Collections.singletonList(presence));
	}

	@Test
	void turnsHandedOverAreOnesAHostCanHaveMade() throws Exception {
		final TurnData[] forged = { turn(3, 200, null, null), turn(3, 2, new CmdEntry(7, 1, new byte[] { 1 }), null),
				turn(3, 2, new CmdEntry(LanProtocol.WATCHER_SLOT_BASE + 40, 1, new byte[] { 1 }), null),
				turn(3, 2, null, new PresenceEntry(2, LanProtocol.PRESENCE_LEFT)),
				turn(3, 2, null, new PresenceEntry(77, LanProtocol.PRESENCE_ABSENT)) };
		for (final TurnData t : forged) {
			final LanHost[] made = new LanHost[1];
			final int port = takenOver(made, LanProtocol.STATE_IN_GAME, 3);
			final LanLoop players = this.env.newLoop("players");
			final Bare own = new Bare(players, port);
			own.comes(2, 2);
			own.next(LanProtocol.WELCOME);
			final Bare guest = new Bare(players, port);
			guest.comes(3, 5);
			guest.next(LanProtocol.TURN_FILL_REQUEST);
			guest.link().send(new LanMessages.TurnFill(java.util.Arrays.asList(turn(3, 2, null, null), t)));
			guest.link().send(new LanMessages.TurnFill(java.util.Arrays
					.asList(new TurnData(4, t.steps, t.cmds, t.presence))));
			waitFor("the end of its link", 5000, () -> guest.closed);
			waitFor("the game to go on", 10000, () -> made[0].archive().size() > 10);
			for (int n = 3; n < 10; n++) {
				final TurnData kept = made[0].archive().get(n);
				assertTrue(kept.cmds.isEmpty() && kept.steps <= 2, "taken in: " + n);
			}
			assertEquals(LanProtocol.PRESENCE_PLAYING, made[0].presenceOf(2));
		}
	}

	/** One who was let go in a turn it has not heard of comes to the new host before the turn does. */
	@Test
	void aTurnThatLetsAPlayerGoWhoIsBackAlreadyIsTaken() throws Exception {
		final LanHost[] made = new LanHost[1];
		final int port = takenOver(made, LanProtocol.STATE_IN_GAME, 3, 4);
		final LanLoop players = this.env.newLoop("players");
		final Bare own = new Bare(players, port);
		own.comes(2, 2);
		own.next(LanProtocol.WELCOME);
		final Bare letGo = new Bare(players, port);
		letGo.comes(3, 2);
		letGo.next(LanProtocol.WELCOME);
		final Bare guest = new Bare(players, port);
		guest.comes(4, 4);
		guest.next(LanProtocol.TURN_FILL_REQUEST);
		guest.link().send(new LanMessages.TurnFill(java.util.Arrays.asList(
				turn(3, 2, null, new PresenceEntry(3, LanProtocol.PRESENCE_LEFT)), turn(4, 2, null, null))));
		letGo.next(LanProtocol.REJECT);
		waitFor("the end of its link", 5000, () -> letGo.closed);
		waitFor("the game to go on", 10000, () -> made[0].archive().size() > 10);
		assertTrue(!guest.closed, "the one who brought the turn is out");
		assertEquals(1, made[0].archive().get(3).presence.size());
		assertEquals(LanProtocol.PRESENCE_LEFT, made[0].presenceOf(3));
		assertEquals(LanProtocol.PRESENCE_PLAYING, made[0].presenceOf(4));
	}

	/** @param alone how many of the {@code turns} the player had with the others, before it was cut off from them */
	private static TurnArchive playedAlone(final int alone, final int turns) throws Exception {
		final TurnArchive played = new TurnArchive();
		for (int n = 0; n < turns; n++) {
			played.append(turn(n, 2, n < alone ? null : new CmdEntry(7, 1 + n, new byte[] { 1 }), null));
		}
		return played;
	}

	private static void comesWith(final Bare player, final int id, final TurnArchive played) throws Exception {
		final LanMessages.MigrateHello hello = new LanMessages.MigrateHello(id, tokenOf(id), played.size() - 1,
				new java.util.ArrayList<CmdEntry>());
		hello.digest = played.digest(played.size());
		player.link().send(hello);
	}

	/** One of eight players was cut off and played on alone; the host the others lose meanwhile could not tell. */
	@Test
	void turnsAPlayerMadeAloneAreNotTheOnesOfTheNextHost() throws Exception {
		for (final int held : new int[] { 5, 6, 12 }) {
			final LanHost[] made = new LanHost[1];
			final int port = takenOver(made, LanProtocol.STATE_IN_GAME, 6, 8);
			final LanLoop players = this.env.newLoop("players");
			final TurnArchive alone = playedAlone(3, held);
			final Bare cutOff = new Bare(players, port);
			comesWith(cutOff, 8, alone);
			if (held > 6) {
				final LanMessages.TurnFillRequest asked = (LanMessages.TurnFillRequest) cutOff
						.next(LanProtocol.TURN_FILL_REQUEST);
				cutOff.link().send(new LanMessages.TurnFill(alone.range(asked.from, asked.to), alone.digest(asked.from)));
			}
			assertEquals(LanProtocol.RESYNC, cutOff.next(LanProtocol.RESYNC, LanProtocol.TURN).type(), "" + held);
			assertEquals(0, ((LanMessages.Rejoin) cutOff.next(LanProtocol.REJOIN)).turnsFrom, "" + held);
			for (int id = 2; id < 8; id++) {
				comesWith(new Bare(players, port), id, playedAlone(6, 6));
			}
			waitFor("the game to go on", 15000, () -> made[0].archive().size() > 14);
			for (int n = 0; n < 14; n++) {
				assertTrue(made[0].archive().get(n).cmds.isEmpty(), held + " held, taken in: " + n);
			}
		}
	}

	/** What the lone game left (its sums, its commands and their numbers) does not count in the common one. */
	@Test
	void aPlayerWhoPlayedAloneStaysInTheCommonGameAfterwards() throws Exception {
		final LanHost[] made = new LanHost[1];
		final int port = takenOver(made, LanProtocol.STATE_IN_GAME, 6, 4);
		final LanLoop players = this.env.newLoop("players");
		final Bare[] all = new Bare[5];
		final TurnArchive alone = playedAlone(3, 12);
		all[4] = new Bare(players, port);
		comesWith(all[4], 4, alone);
		final LanMessages.TurnFillRequest asked = (LanMessages.TurnFillRequest) all[4]
				.next(LanProtocol.TURN_FILL_REQUEST);
		for (int tick = 0; tick < 400; tick += 20) {
			all[4].link().send(new LanMessages.Checksum(tick, 99, new int[0]));
		}
		for (int seq = 20; seq < 25; seq++) {
			all[4].link().send(new LanMessages.Cmd(seq, new byte[] { 9 }));
		}
		all[4].link().send(new LanMessages.TurnFill(alone.range(asked.from, asked.to), alone.digest(asked.from)));
		all[4].next(LanProtocol.RESYNC);
		// on its way before the player hears of it
		all[4].link().send(new LanMessages.Cmd(25, new byte[] { 9 }));
		all[4].link().send(new LanMessages.Checksum(400, 99, new int[0]));
		all[4].link().send(new LanMessages.Resync(LanProtocol.RESYNC_ACK, -1));
		for (int id = 2; id < 4; id++) {
			all[id] = new Bare(players, port);
			comesWith(all[id], id, playedAlone(6, 6));
		}
		for (int id = 2; id < 5; id++) {
			all[id].plays = true;
			all[id].next(LanProtocol.TURN);
		}
		all[4].link().send(new LanMessages.CaughtUp(6, 0));
		all[4].link().send(new LanMessages.Cmd(26, new byte[] { 8 }));
		waitFor("the player to play", () -> made[0].presenceOf(4) == LanProtocol.PRESENCE_PLAYING);
		for (int tick = 0; tick < 800; tick += 20) {
			for (int id = 2; id < 5; id++) {
				all[id].link().send(new LanMessages.Checksum(tick, 5, new int[0]));
			}
		}
		waitFor("its order", () -> commands(made[0]).size() > 0);
		final int size = made[0].archive().size();
		waitFor("the game to go on", () -> made[0].archive().size() > size + 10);
		assertEquals(java.util.Arrays.asList((byte) 8), commands(made[0]));
		for (int id = 2; id < 5; id++) {
			assertTrue(!all[id].closed, "player " + id + " is out");
			assertTrue(all[id].heard.stream().noneMatch(
					m -> m.type() == LanProtocol.DESYNC || m.type() == LanProtocol.RESYNC), "told of a difference: " + id);
		}
	}

	private static java.util.List<Byte> commands(final LanHost host) {
		final java.util.List<Byte> all = new java.util.ArrayList<Byte>();
		try {
			for (int n = 0; n < host.archive().size(); n++) {
				for (final CmdEntry e : host.archive().get(n).cmds) {
					all.add(e.bytes[0]);
				}
			}
		}
		catch (final Exception e) {
			throw new AssertionError(e);
		}
		return all;
	}

	/** One who was let go says something before it hears of it: the others are not told that it comes back. */
	@Test
	void aPlayerWhoLeftForGoodIsNotToldToComeBack() throws Exception {
		final LanHost[] made = new LanHost[1];
		final int port = takenOver(made, LanProtocol.STATE_IN_GAME, 6, 4);
		final LanLoop players = this.env.newLoop("players");
		final Bare own = new Bare(players, port);
		own.comes(2, 5);
		own.next(LanProtocol.WELCOME);
		final TurnArchive alone = playedAlone(3, 12);
		final Bare left = new Bare(players, port);
		comesWith(left, 3, alone);
		final LanMessages.TurnFillRequest asked = (LanMessages.TurnFillRequest) left.next(LanProtocol.TURN_FILL_REQUEST);
		final LanLoop hostLoop = (LanLoop) field(made[0], "loop");
		final java.lang.reflect.Method letGo = LanHost.class.getDeclaredMethod("setPresence", participantClass(),
				int.class);
		letGo.setAccessible(true);
		hostLoop.call(() -> letGo.invoke(made[0], participant(made[0], 3), LanProtocol.PRESENCE_LEFT));
		left.link().send(new LanMessages.TurnFill(alone.range(asked.from, asked.to), alone.digest(asked.from)));
		left.link().send(new LanMessages.Checksum(20, 99, new int[0]));
		final Bare guest = new Bare(players, port);
		guest.plays = true;
		guest.comes(4, 5);
		waitFor("the game to go on", 10000, () -> made[0].archive().size() > 10);
		for (int n = 6; n < 10; n++) {
			for (final PresenceEntry e : made[0].archive().get(n).presence) {
				assertTrue(e.participant != 3 || e.state == LanProtocol.PRESENCE_LEFT, "told as " + e.state);
			}
		}
		assertEquals(LanProtocol.PRESENCE_LEFT, made[0].presenceOf(3));
	}

	private static Class<?> participantClass() throws Exception {
		return Class.forName(LanHost.class.getName() + "$Participant");
	}

	private static Object field(final LanHost host, final String name) throws Exception {
		final java.lang.reflect.Field f = LanHost.class.getDeclaredField(name);
		f.setAccessible(true);
		return f.get(host);
	}

	private static Object participant(final LanHost host, final int id) throws Exception {
		return ((java.util.Map<?, ?>) field(host, "participants")).get(id);
	}

	/** The numbers of commands the old host left out are no gap for the next one, which may lack the turns after them. */
	@Test
	void ordersGoOnAtTheNextHostAfterCommandsWereLeftOut() throws Exception {
		this.env.timings.hostGoneMs = 300;
		this.env.timings.migrateWaitMs = 1500;
		this.env.timings.reconnectRetryMs = 30;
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
		final Node hostPlayer = this.env.joinAndWait("Host");
		final Hosts ra = new Hosts();
		final Hosts rb = new Hosts();
		final Node a = join("A", ra);
		final Node b = join("B", rb);
		this.env.startGame(hostPlayer, a, b);
		waitFor("some turns", () -> b.client.lastTurn() > 20);
		for (int i = 0; i < 100; i++) {
			b.client.sendCommand(new byte[] { 2 });
		}
		waitFor("the word of them", () -> b.client.pendingCommands() == 0);
		killHostMachine(hostPlayer);
		waitFor("the new host", () -> !rb.changed.isEmpty());
		b.client.sendCommand(new byte[] { 71 });
		waitFor("the order", () -> commands(ra.promoted).contains((byte) 71));
		assertTrue(rb.disconnects.isEmpty(), "" + rb.disconnects);
	}

	/** The old host counted commands that no turn carried before it was gone; one who came back meanwhile numbers after them. */
	@Test
	void ordersGoOnAtANewHostThatKnowsOfFewerThanTheOldOne() throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		final Hosts ra = new Hosts();
		final Hosts rb = new Hosts();
		final Node a = join("A", ra);
		final Node b = join("B", rb);
		this.env.startGame(hostPlayer, a, b);
		waitFor("some turns", () -> b.client.lastTurn() > 20);
		final int id = b.client.participantId();
		this.env.hostLoop.call(() -> {
			final Object p = participant(this.env.host, id);
			final java.lang.reflect.Field last = participantClass().getDeclaredField("lastSeq");
			last.setAccessible(true);
			last.setInt(p, 7);
			return null;
		});
		b.client.rejoinFromStart();
		waitFor("the way back", () -> b.client.isConnected() && !b.client.isCatchingUp()
				&& this.env.host.presenceOf(id) == LanProtocol.PRESENCE_PLAYING);
		killHostMachine(hostPlayer);
		waitFor("the new host", () -> !rb.changed.isEmpty());
		b.client.sendCommand(new byte[] { 71 });
		waitFor("the order", () -> commands(ra.promoted).contains((byte) 71));
		b.client.sendCommand(new byte[] { 72 });
		waitFor("the next order", () -> commands(ra.promoted).contains((byte) 72));
		assertTrue(rb.disconnects.isEmpty(), "" + rb.disconnects);
	}

	/** A device that stood still while the game was taken over comes to a host that is done with it, and hears of it. */
	@Test
	void whoComesAfterTheChangeIsToldOfTheNextHostOnce() throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		this.env.timings.migrateWaitMs = 200;
		final Hosts ra = new Hosts();
		final Hosts rb = new Hosts();
		final Node a = join("A", ra);
		final Node b = join("B", rb);
		this.env.startGame(hostPlayer, a, b);
		waitFor("some turns", () -> b.client.lastTurn() > 20);
		final java.util.concurrent.CountDownLatch wakes = new java.util.concurrent.CountDownLatch(1);
		b.loop.execute(() -> {
			try {
				wakes.await();
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		});
		killHostMachine(hostPlayer);
		waitFor("the change", () -> !ra.changed.isEmpty());
		assertTrue(rb.changed.isEmpty());
		wakes.countDown();
		waitFor("the new host", () -> !rb.changed.isEmpty());
		final int turn = b.client.lastTurn();
		waitFor("its turns", () -> b.client.lastTurn() > turn + 5);
		assertEquals(1, rb.changed.size());
		assertEquals(1, ra.changed.size());
		assertTrue(rb.disconnects.isEmpty(), "" + rb.disconnects);
	}

	private void whoLeavesWhileTheNextHostIsLookedFor(final boolean firstToTakeOver) throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		this.env.timings.absentAfterMs = 60000;
		this.env.timings.migrateWaitMs = 20000;
		final Hosts ra = new Hosts();
		final Hosts rb = new Hosts();
		final Hosts rc = new Hosts();
		final Node a = join("A", ra);
		final Node b = join("B", rb);
		final Node c = join("C", rc);
		this.env.startGame(hostPlayer, a, b, c);
		waitFor("some turns", () -> c.client.lastTurn() > 20);
		final Node leaver = firstToTakeOver ? a : b;
		final Hosts next = firstToTakeOver ? rb : ra;
		final boolean[] told = new boolean[1];
		final java.util.concurrent.atomic.AtomicBoolean waits = new java.util.concurrent.atomic.AtomicBoolean();
		((Hosts) leaver.rec).whenMigrating = () -> {
			leaver.client.leave(LanProtocol.LEAVE_QUIT);
			waits.set(leaver.client.leaveWaits(() -> told[0] = true));
		};
		killHostMachine(hostPlayer);
		waitFor("the new host", () -> !next.changed.isEmpty() && !rc.changed.isEmpty());
		assertTrue(waits.get());
		waitFor("the leave", () -> next.promoted.presenceOf(leaver.client.participantId()) == LanProtocol.PRESENCE_LEFT);
		waitFor("the end of the link", () -> told[0]);
		assertEquals(java.util.Arrays.asList(LanClient.LEFT_REASON), leaver.rec.disconnects);
		assertNull(((Hosts) leaver.rec).promoted);
		final int turn = c.client.lastTurn();
		waitFor("the others to play on", () -> c.client.lastTurn() > turn + 5);
	}

	@Test
	void theNextHostHearsOfALeaveGivenWhileItWasLookedFor() throws Exception {
		whoLeavesWhileTheNextHostIsLookedFor(false);
	}

	/** Who was to take the game over and leaves does not, and does not keep the others waiting. */
	@Test
	void theOneAfterItTakesOverFromAPlayerWhoLeaves() throws Exception {
		whoLeavesWhileTheNextHostIsLookedFor(true);
	}

	/** Nobody else is left to be told: the search ends with the leave. */
	@Test
	void theLastPlayerLeavesWithoutASearch() throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		final Hosts ra = new Hosts();
		final Node a = join("A", ra);
		this.env.startGame(hostPlayer, a);
		waitFor("some turns", () -> a.client.lastTurn() > 20);
		ra.whenMigrating = () -> a.client.leave(LanProtocol.LEAVE_QUIT);
		killHostMachine(hostPlayer);
		waitFor("the end", 5000, () -> !ra.disconnects.isEmpty());
		assertEquals(java.util.Arrays.asList(LanClient.LEFT_REASON), ra.disconnects);
		assertNull(ra.promoted);
	}

	/** The new host is still to be given the last turn a player holds, with orders in it: the later ones number after those. */
	@Test
	void ordersInATurnTheNewHostStillLacksAreCounted() throws Exception {
		this.env.startHost();
		final Node a = this.env.joinAndWait("A");
		this.env.startGame(a);
		waitFor("some turns", () -> a.client.lastTurn() > 5);
		a.client.sendCommand(new byte[] { 61 });
		a.client.sendCommand(new byte[] { 62 });
		waitFor("the orders", () -> commands(this.env.host).contains((byte) 62));
		final int turn = a.client.lastTurn();
		waitFor("their turn", () -> a.client.pendingCommands() == 0 && a.client.lastTurn() > turn);
		final java.lang.reflect.Method close = net.warsmash.lan.client.LanClient.class
				.getDeclaredMethod("closeCommandGap", int.class);
		close.setAccessible(true);
		final java.lang.reflect.Field pending = net.warsmash.lan.client.LanClient.class.getDeclaredField("pending");
		pending.setAccessible(true);
		final java.lang.reflect.Field sent = net.warsmash.lan.client.LanClient.class.getDeclaredField("sentSeq");
		sent.setAccessible(true);
		final java.util.Set<?> numbers = a.loop.call(() -> {
			// as on a new link to a host that knows of none of them, with one order given meanwhile
			sent.setInt(a.client, 0);
			@SuppressWarnings("unchecked")
			final java.util.Map<Integer, byte[]> of = (java.util.Map<Integer, byte[]>) pending.get(a.client);
			of.put(3, new byte[] { 63 });
			final java.lang.reflect.Field next = net.warsmash.lan.client.LanClient.class.getDeclaredField("nextSeq");
			next.setAccessible(true);
			next.setInt(a.client, 3);
			close.invoke(a.client, 0);
			final java.util.Set<Integer> now = new java.util.TreeSet<Integer>(of.keySet());
			of.clear();
			return now;
		});
		assertEquals(java.util.Collections.singleton(3), numbers);
	}

	/** Its link breaks while it is given the common game: it goes on from there and does not start at the first turn again. */
	@Test
	void whoPlayedAloneGoesOnWhenTheLinkBreaksOnTheWayBack() throws Exception {
		final LanHost[] made = new LanHost[1];
		final int port = takenOver(made, LanProtocol.STATE_IN_GAME, 6, 4);
		final LanLoop players = this.env.newLoop("players");
		((LanLoop) field(made[0], "loop")).call(() -> {
			final java.lang.reflect.Field apart = participantClass().getDeclaredField("apartFrom");
			apart.setAccessible(true);
			apart.setInt(participant(made[0], 4), 2);
			return null;
		});
		final Bare first = new Bare(players, port);
		first.comes(4, 5);
		first.next(LanProtocol.RESYNC);
		first.link().send(new LanMessages.Resync(LanProtocol.RESYNC_ACK, -1));
		first.next(LanProtocol.REJOIN);
		Thread.sleep(100);
		first.link().close("the link breaks");
		final Bare again = new Bare(players, port);
		again.comes(4, 3);
		assertEquals(LanProtocol.REJOIN, again.next(LanProtocol.RESYNC, LanProtocol.REJOIN).type());
	}

	/** The turns it lacks come together just as the game asks for the next one and there was none. */
	@Test
	void turnsSentTogetherMayComeWhileTheGameAsksForOne() throws Exception {
		this.env.startHost();
		final LanClient client = this.env.joinAndWait("A").client;
		final java.lang.reflect.Method onTurns = LanClient.class.getDeclaredMethod("onTurns", java.util.List.class);
		onTurns.setAccessible(true);
		final java.lang.reflect.Field turns = LanClient.class.getDeclaredField("turns");
		turns.setAccessible(true);
		turns.set(client, new java.util.concurrent.ConcurrentLinkedQueue<Object>() {
			private boolean came;

			@Override
			public Object peek() {
				final Object head = super.peek();
				if (!this.came) {
					this.came = true;
					try {
						onTurns.invoke(client, java.util.Arrays.asList(turn(0, 1, null, null), turn(1, 2, null, null)));
					}
					catch (final ReflectiveOperationException e) {
						throw new IllegalStateException(e);
					}
				}
				return head;
			}
		});
		final java.util.List<Integer> taken = new java.util.ArrayList<Integer>();
		for (int i = 0; i < 4; i++) {
			final TurnData t = client.pollTurn();
			if (t != null) {
				taken.add(t.n);
			}
		}
		assertEquals(java.util.Arrays.asList(0, 1), taken);
		assertEquals(0, client.queuedSteps());
	}

	/** The game fell into two, and who comes from the other part holds no turns but those of the game that goes on. */
	@Test
	void whoHoldsOnlyTurnsOfTheGameDoesNotStartItOver() throws Exception {
		final LanHost[] made = new LanHost[1];
		final int port = takenOver(made, LanProtocol.STATE_IN_GAME, 6, 4);
		final LanLoop players = this.env.newLoop("players");
		final long same = made[0].archive().digest(5);
		for (final long digest : new long[] { same, same + 1 }) {
			((LanLoop) field(made[0], "loop")).call(() -> {
				final java.lang.reflect.Field apart = participantClass().getDeclaredField("apartFrom");
				apart.setAccessible(true);
				apart.setInt(participant(made[0], 4), 2);
				return null;
			});
			final LanMessages.MigrateHello hello = new LanMessages.MigrateHello(4, tokenOf(4), 4,
					new java.util.ArrayList<CmdEntry>());
			hello.digest = digest;
			final Bare comes = new Bare(players, port);
			comes.link().send(hello);
			final LanMessage answer = comes.next(LanProtocol.RESYNC, LanProtocol.REJOIN);
			assertEquals(digest == same ? LanProtocol.REJOIN : LanProtocol.RESYNC, answer.type());
			if (digest == same) {
				assertEquals(5, ((LanMessages.Rejoin) answer).turnsFrom);
			}
		}
	}

	/** A game longer than what may wait to be sent on a link is given piece by piece. */
	@Test
	void aGameLargerThanTheSendQueueIsGivenWhole() throws Exception {
		final java.util.Random random = new java.util.Random(1);
		final TurnArchive archive = new TurnArchive();
		while (archive.bytes() <= 2 * LanProtocol.MAX_OUT_QUEUE_BYTES) {
			final java.util.List<CmdEntry> commands = new java.util.ArrayList<CmdEntry>();
			for (int i = 0; i < 90; i++) {
				final byte[] command = new byte[LanProtocol.MAX_COMMAND_BYTES];
				random.nextBytes(command);
				commands.add(new CmdEntry(0, archive.size() * 90 + i + 1, command));
			}
			archive.append(new TurnData(archive.size(), 2, commands, new java.util.ArrayList<PresenceEntry>()));
		}
		final int turns = archive.size();
		final LanHost[] made = new LanHost[1];
		final int port = takenOver(made, LanProtocol.STATE_IN_GAME, archive, 3);
		final LanLoop players = this.env.newLoop("players");
		final Bare comes = new Bare(players, port);
		comes.comes(3, -1);
		comes.next(LanProtocol.REJOIN);
		// its link takes nothing for a moment
		players.execute(() -> java.util.concurrent.locks.LockSupport.parkNanos(1_000_000_000L));
		for (int given = 0; given < turns;) {
			final LanMessage m = comes.next(LanProtocol.TURN, LanProtocol.TURN_BLOCK);
			final int first = m instanceof LanMessages.Turn ? ((LanMessages.Turn) m).turn.n
					: ((LanMessages.TurnBlock) m).turns.get(0).n;
			assertEquals(given, first);
			given += m instanceof LanMessages.Turn ? 1 : ((LanMessages.TurnBlock) m).turns.size();
		}
		assertTrue(!comes.closed);
	}

	/** What went with a dropped game is given back once: but for what a turn carried all the same. */
	@Test
	void commandsOfADroppedGameAreGivenBackWhenThePlayerIsBack() throws Exception {
		this.env.startHost();
		final Node a = this.env.joinAndWait("A");
		final Node b = this.env.joinAndWait("B");
		this.env.startGame(a, b);
		waitFor("some turns", () -> b.client.lastTurn() > 5);
		final java.util.List<Byte> back = new java.util.concurrent.CopyOnWriteArrayList<Byte>();
		b.client.setUnsentListener(command -> back.add(command[0]));
		b.client.sendCommand(new byte[] { 61 });
		waitFor("the order", () -> commands(this.env.host).contains((byte) 61));
		b.loop.call(() -> {
			// the turn with this one was not heard
			b.client.sendCommand(new byte[] { 62 });
			return null;
		});
		waitFor("the second order", () -> commands(this.env.host).contains((byte) 62));
		final java.lang.reflect.Field dropped = net.warsmash.lan.client.LanClient.class.getDeclaredField("dropped");
		dropped.setAccessible(true);
		b.loop.call(() -> {
			b.client.rejoinFromStart();
			@SuppressWarnings("unchecked")
			final java.util.Map<Integer, byte[]> of = (java.util.Map<Integer, byte[]>) dropped.get(b.client);
			of.put(2, new byte[] { 62 });
			of.put(3, new byte[] { 63 });
			return null;
		});
		waitFor("the lost one", () -> !back.isEmpty());
		assertEquals(java.util.Arrays.asList((byte) 63), back);
	}

	/** Its program may be a new one, which knows nothing of the game: the word of the start it had went with the old host. */
	@Test
	void whoStartsAgainWhileTheNewHostLoadsIsToldTheStart() throws Exception {
		final LanHost[] made = new LanHost[1];
		final int port = takenOverWhileLoading(made);
		final LanLoop players = this.env.newLoop("players");
		final Bare own = new Bare(players, port);
		own.comes(2, -1);
		own.next(LanProtocol.WELCOME);
		final Bare back = new Bare(players, port);
		final LanMessages.Hello hello = new LanMessages.Hello();
		hello.engineVersion = LanTestSupport.VERSION;
		hello.buildCommit = "abc";
		hello.dataChecksum = LanTestSupport.DATA;
		hello.playerName = "Back";
		hello.rejoin = new LanMessages.RejoinData();
		hello.rejoin.gameId = 5;
		hello.rejoin.token = tokenOf(3);
		back.link().send(hello);
		back.next(LanProtocol.START);
		assertTrue(own.heard.stream().noneMatch(m -> m.type() == LanProtocol.START), "it goes on loading");
	}

	/** Two bring turns the new host lacks: only those that go on from what the first one brought are taken. */
	@Test
	void turnsOfTwoGamesAreNotPutTogether() throws Exception {
		final LanHost[] made = new LanHost[1];
		final int port = takenOver(made, LanProtocol.STATE_IN_GAME, 3, 8);
		final LanLoop players = this.env.newLoop("players");
		final TurnArchive real = playedAlone(6, 6);
		final TurnArchive alone = playedAlone(3, 12);
		final Bare first = new Bare(players, port);
		final Bare cutOff = new Bare(players, port);
		comesWith(first, 7, real);
		comesWith(cutOff, 8, alone);
		first.next(LanProtocol.TURN_FILL_REQUEST);
		cutOff.next(LanProtocol.TURN_FILL_REQUEST);
		first.link().send(new LanMessages.TurnFill(real.range(3, 6), real.digest(3)));
		waitFor("the turns of the first one", () -> made[0].archive().size() == 6);
		cutOff.link().send(new LanMessages.TurnFill(alone.range(3, 12), alone.digest(3)));
		cutOff.next(LanProtocol.RESYNC);
		assertEquals(real.digest(6), made[0].archive().digest(6));
		waitFor("the game to go on", 15000, () -> made[0].archive().size() > 14);
		assertTrue(made[0].archive().range(6, 14).stream().allMatch(t -> t.cmds.isEmpty()));
	}

	@Test
	void whoKeepsTheTurnsItSaysItHasStartsOver() throws Exception {
		final LanHost[] made = new LanHost[1];
		final int port = takenOver(made, LanProtocol.STATE_IN_GAME, 3);
		final LanLoop players = this.env.newLoop("players");
		final Bare own = new Bare(players, port);
		own.comes(2, 2);
		final Bare guest = new Bare(players, port);
		guest.comes(3, 500);
		guest.next(LanProtocol.TURN_FILL_REQUEST);
		waitFor("the game to go on without them", 15000, () -> made[0].archive().size() > 6);
		waitFor("the end of its link", 5000, () -> guest.closed);
		final Bare again = new Bare(players, port);
		again.comes(3, 5);
		assertEquals(LanProtocol.RESYNC, again.next(LanProtocol.RESYNC, LanProtocol.REJOIN, LanProtocol.TURN).type());
	}

	@Test
	void aPlayersOwnPortTakesInOnlySoManyAtOnce() throws Exception {
		startHostAndPlayer();
		final Node b = join("B", new Hosts());
		final int port = b.client.standbyPort();
		assertTrue(port > 0);
		final List<java.net.Socket> silent = new java.util.ArrayList<java.net.Socket>();
		try {
			for (int i = 0; i < 200; i++) {
				silent.add(new java.net.Socket("127.0.0.1", port));
			}
			int open = 0;
			for (final java.net.Socket s : silent) {
				s.setSoTimeout(5);
				try {
					while (s.getInputStream().read() != -1) {
						// a ping that was sent before the end
					}
				}
				catch (final java.net.SocketTimeoutException e) {
					open++;
				}
				catch (final java.io.IOException e) {
					// ended by the other side
				}
			}
			assertTrue(open <= LanProtocol.MAX_CONNECTIONS, "open: " + open);
			final Bare lost = new Bare(this.env.newLoop("lost"), port);
			lost.comes(1, 3);
			assertEquals(LanProtocol.REDIRECT, lost.next(LanProtocol.REDIRECT).type());
		}
		finally {
			for (final java.net.Socket s : silent) {
				s.close();
			}
		}
	}

	@Test
	void aNewHostDoesNotStartTheGameWhileItStillWaitsForTheOthers() throws Exception {
		final LanHost[] made = new LanHost[1];
		final int port = takenOverWhileLoading(made);
		final LanLoop players = this.env.newLoop("players");
		final Bare own = new Bare(players, port);
		own.comes(2, -1);
		own.next(LanProtocol.WELCOME);
		own.link().send(new LanMessages.Loaded());
		// everyone hears it when the host has taken it in
		own.link().send(new LanMessages.LoadProgress(2, 100));
		own.next(LanProtocol.LOAD_PROGRESS);
		assertEquals(LanProtocol.STATE_LOADING, made[0].state());
		final Bare guest = new Bare(players, port);
		// it has played five turns of the start this host never heard of, and must not go on with them
		guest.comes(3, 4);
		guest.next(LanProtocol.HOST_CHANGED);
		guest.link().send(new LanMessages.Loaded());
		assertEquals(LanProtocol.RESYNC, guest.next(LanProtocol.RESYNC, LanProtocol.REJOIN, LanProtocol.TURN).type());
	}

	@Test
	void turnsOfTheDroppedStartDoNotPassWhenTheLinkIsBrokenAtTheStart() throws Exception {
		final LanHost[] made = new LanHost[1];
		final int port = takenOverWhileLoading(made);
		final LanHost host = made[0];
		final LanLoop players = this.env.newLoop("players");
		final Bare own = new Bare(players, port);
		own.comes(2, -1);
		final Bare guest = new Bare(players, port);
		// it has played five turns of the start this host never heard of
		guest.comes(3, 4);
		guest.next(LanProtocol.HOST_CHANGED);
		// it never says that it has loaded: the game starts once the host knows that it is gone
		guest.link().close("breaks before the start");
		own.link().send(new LanMessages.Loaded());
		waitFor("turns", () -> host.archive().size() > 5);

		final Bare again = new Bare(players, port);
		again.comes(3, 4);
		assertEquals(LanProtocol.RESYNC,
				again.next(LanProtocol.RESYNC, LanProtocol.REJOIN, LanProtocol.TURN, LanProtocol.TURN_BLOCK).type());
		assertEquals(0, ((LanMessages.Rejoin) again.next(LanProtocol.REJOIN)).turnsFrom);
	}

	@Test
	void turnsOfTheDroppedStartDoNotPassWhenTheLinkBreaksBeforeTheAnswer() throws Exception {
		final LanHost[] made = new LanHost[1];
		final int port = takenOverWhileLoading(made);
		final LanHost host = made[0];
		final LanLoop players = this.env.newLoop("players");
		final Bare own = new Bare(players, port);
		own.comes(2, -1);
		final Bare guest = new Bare(players, port);
		// it has played five turns of the start this host never heard of
		guest.comes(3, 4);
		guest.next(LanProtocol.HOST_CHANGED);
		own.link().send(new LanMessages.Loaded());
		guest.link().send(new LanMessages.Loaded());
		guest.next(LanProtocol.RESYNC);
		waitFor("turns", () -> host.archive().size() > 5);
		guest.link().close("breaks before the answer");

		final Bare again = new Bare(players, port);
		again.comes(3, 4);
		assertEquals(LanProtocol.RESYNC,
				again.next(LanProtocol.RESYNC, LanProtocol.REJOIN, LanProtocol.TURN, LanProtocol.TURN_BLOCK).type());
		assertEquals(0, ((LanMessages.Rejoin) again.next(LanProtocol.REJOIN)).turnsFrom);
	}

	@Test
	void theWinOverAHostThatIsGoneIsClaimedOnlyAfterTheClaimTime() throws Exception {
		this.env.timings.claimAfterMs = 3000;
		final Node hostPlayer = startHostAndPlayer();
		final Hosts ra = new Hosts();
		final Node a = join("A", ra);
		a.client.slotRequest(1, 0, 1, 1, 100);
		hostPlayer.client.slotRequest(0, 0, 0, 0, 100);
		this.env.startGame(hostPlayer, a);
		waitFor("traffic", () -> a.client.lastTurn() > 5);
		final int gone = hostPlayer.client.participantId();
		killHostMachine(hostPlayer);
		waitFor("the new host", 20000, () -> !ra.changed.isEmpty());
		final long since = System.nanoTime();
		assertEquals(LanProtocol.PRESENCE_ABSENT, ra.promoted.presenceOf(gone));
		a.client.vote(LanProtocol.VOTE_CLAIM_VICTORY);
		Thread.sleep(1000);
		assertEquals(LanProtocol.PRESENCE_ABSENT, ra.promoted.presenceOf(gone), "claimed before the claim time");
		waitFor("the win", 20000, () -> {
			a.client.vote(LanProtocol.VOTE_CLAIM_VICTORY);
			return ra.promoted.presenceOf(gone) == LanProtocol.PRESENCE_LEFT;
		});
		assertTrue(System.nanoTime() - since > 2_800_000_000L);
	}

	@Test
	void nobodyWithoutTheSeatsTokenTalksAHostOutOfItsGame() throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		final Node a = join("A", new Hosts());
		final Node b = join("B", new Hosts());
		this.env.startGame(hostPlayer, a, b);
		a.loop.shutdown();
		b.loop.shutdown();
		waitFor("the loss of both", () -> !this.env.host.hasOtherPlayersInGame());
		final java.util.concurrent.CountDownLatch closed = new java.util.concurrent.CountDownLatch(1);
		hostPlayer.loop.connect(new InetSocketAddress("127.0.0.1", this.env.port), 2000,
				new LanLoop.ConnectCallback() {
					@Override
					public void onConnected(final LanConnection c) {
						c.setListener(new LanConnection.Listener() {
							@Override
							public void onMessage(final LanConnection connection,
									final LanMessage m) {
								// what makes the host send its players away
								c.send(m);
							}

							@Override
							public void onClosed(final LanConnection connection,
									final String reason) {
								closed.countDown();
							}
						});
						final int id = b.client.participantId();
						c.send(new LanMessages.HostChanged(id, 0));
						for (final Node n : new Node[] { hostPlayer, a, b }) {
							c.send(new LanMessages.Presence(n.client.participantId(), LanProtocol.PRESENCE_PLAYING));
						}
						c.send(new LanMessages.MigrateHello(id, new byte[LanProtocol.TOKEN_BYTES], 1,
								new java.util.ArrayList<net.warsmash.lan.protocol.LanData.CmdEntry>()));
					}

					@Override
					public void onFailed(final java.io.IOException error) {
					}
				});
		assertTrue(closed.await(5, java.util.concurrent.TimeUnit.SECONDS));
		assertEquals(false, this.env.host.hasGivenWay());
		assertEquals(LanProtocol.STATE_IN_GAME, this.env.host.state());
	}

	@Test
	void aLobbyDoesNotGiveWayToTheHostOfAnotherOne() throws Exception {
		final Node hostPlayer = startHostAndPlayer();
		final LanMessages.Welcome other = new LanMessages.Welcome();
		other.gameId = this.env.host.gameId() + 1;
		other.participantId = 9;
		other.ownerId = 9;
		for (int i = 0; i < 4; i++) {
			final net.warsmash.lan.protocol.LanData.SlotInfo s = new net.warsmash.lan.protocol.LanData.SlotInfo();
			s.index = i;
			s.kind = LanProtocol.SLOT_HUMAN;
			s.participantId = 9 + i;
			other.lobby.slots.add(s);
		}
		final java.util.concurrent.CountDownLatch closed = new java.util.concurrent.CountDownLatch(1);
		hostPlayer.loop.connect(new InetSocketAddress("127.0.0.1", this.env.port), 2000,
				new LanLoop.ConnectCallback() {
					@Override
					public void onConnected(final LanConnection c) {
						c.setListener(new LanConnection.Listener() {
							@Override
							public void onMessage(final LanConnection connection, final LanMessage m) {
								c.send(m);
							}

							@Override
							public void onClosed(final LanConnection connection, final String reason) {
								closed.countDown();
							}
						});
						c.send(new LanMessages.HostChanged(9, 0));
						c.send(other);
						c.send(new LanMessages.MigrateHello(9, new byte[LanProtocol.TOKEN_BYTES], -1,
								new java.util.ArrayList<net.warsmash.lan.protocol.LanData.CmdEntry>()));
					}

					@Override
					public void onFailed(final java.io.IOException error) {
					}
				});
		assertTrue(closed.await(5, java.util.concurrent.TimeUnit.SECONDS));
		assertEquals(false, this.env.host.hasGivenWay());
		assertEquals(LanProtocol.STATE_LOBBY, this.env.host.state());
	}
}
