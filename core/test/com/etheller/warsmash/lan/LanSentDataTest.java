package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandCodec;

import net.warsmash.lan.client.LanClient;
import net.warsmash.lan.protocol.LanData.CmdEntry;
import net.warsmash.lan.protocol.LanData.PresenceEntry;
import net.warsmash.lan.protocol.LanData.TurnData;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.protocol.LanTimings;
import net.warsmash.lan.transport.LanLoop;

/** What scripts send while the player gives commands, and while the game makes up for time it missed. */
class LanSentDataTest {
	private static final String TEXT = new String(new char[200]).replace('\0', 'x');

	@Test
	void aScriptAndThePlayerSendAtOnce() throws Exception {
		final List<byte[]> sent = Collections.synchronizedList(new ArrayList<>());
		final LanCommandSender sender = new LanCommandSender(sent::add);
		final List<Throwable> failures = Collections.synchronizedList(new ArrayList<>());
		final Thread scripts = new Thread(() -> {
			for (int i = 0; i < 20000; i++) {
				sender.syncData("prefix", TEXT);
			}
		});
		scripts.setUncaughtExceptionHandler((thread, exc) -> failures.add(exc));
		scripts.start();
		for (int i = 0; i < 20000; i++) {
			sender.issuePointOrder(1, 2, 3, 4f, 5f, false);
		}
		scripts.join();
		assertEquals(Collections.emptyList(), failures);
		final LanCommandValidator host = new LanCommandValidator();
		int data = 0;
		for (final byte[] command : sent) {
			assertTrue(host.accept(0, command));
			data += command.length > 200 ? 1 : 0;
		}
		assertEquals(40000, sent.size());
		assertEquals(20000, data);
	}

	@Test
	void dataSentWhileMakingUpForACutGoesOutButNotWhatAGamePlayedAgainSendsASecondTime() throws Exception {
		final LanLoop loop = new LanLoop("sent-data-test", new LanTimings());
		loop.start();
		try {
			final LanClient client = new LanClient(loop, new LanClient.Config(), new LanClient.Listener() {
			});
			final LanCommandSender sender = new LanCommandSender(client, false, false);
			TestObjects.set(client, "catchingUp", true);
			sender.syncData("p", "new");
			sender.issueGuiPlayerEvent(1);
			assertEquals(1, client.pendingCommands());
			TestObjects.set(client, "playingAgain", true);
			sender.syncData("p", "sent before");
			assertEquals(1, client.pendingCommands());
			new LanCommandSender(client, true, true).syncData("p", "of one who only watches");
			assertEquals(1, client.pendingCommands());
		}
		finally {
			loop.shutdown();
		}
	}

	private static CmdEntry data(final int slot, final String text) {
		final CPlayerCommandCodec.Encoder encoder = new CPlayerCommandCodec.Encoder();
		encoder.syncData("p", text);
		return new CmdEntry(slot, 1, encoder.take());
	}

	private static TurnData turn(final int n, final int presence, final CmdEntry... commands) {
		final List<PresenceEntry> changes = new ArrayList<>();
		if (presence >= 0) {
			changes.add(new PresenceEntry(7, presence));
		}
		return new TurnData(n, 1, Arrays.asList(commands), changes);
	}

	@Test
	void aPlayerWhoCameBackSendsWhatTheOthersNeverGotOnceAndInOrder() {
		final List<byte[]> sent = new ArrayList<>();
		final boolean[] again = { true };
		final LanCommandSender sender = new LanCommandSender(sent::add, () -> again[0]);
		sender.syncData("p", "of a game that was dropped");
		sender.applied(turn(0, -1), 2, 7);
		for (final String text : new String[] { "a", "refused", "b", "here", "c", "d" }) {
			sender.syncData("p", text);
		}
		sender.applied(turn(1, -1, data(2, "a"), data(1, "c"), data(2, "b")), 2, 7);
		// an earlier return of the same player
		sender.applied(turn(2, LanProtocol.PRESENCE_PLAYING, data(2, "there")), 2, 7);
		assertEquals(0, sent.size());
		again[0] = false;
		sender.syncData("p", "e");
		assertEquals(0, sent.size());
		// what the host still had from before the cut comes ahead of the return
		sender.applied(turn(3, LanProtocol.PRESENCE_PLAYING, data(2, "c")), 2, 7);
		sender.syncData("p", "f");
		final List<String> texts = new ArrayList<>();
		for (final byte[] command : sent) {
			for (final String text : new String[] { "a", "b", "c", "d", "e", "f", "here", "refused" }) {
				if (Arrays.equals(data(2, text).bytes, command)) {
					texts.add(text);
				}
			}
		}
		assertEquals(Arrays.asList("d", "e", "f"), texts);
		assertEquals(3, sent.size());
	}

	/** A line the player said is not lost: not while the game is caught up, nor when the host lets no more through. */
	@Test
	void aLineOfThePlayerWaitsUntilItCanBeSaid() throws Exception {
		final LanLoop loop = new LanLoop("line-test", new LanTimings());
		loop.start();
		try {
			final LanClient client = new LanClient(loop, new LanClient.Config(), new LanClient.Listener() {
			});
			final LanCommandSender sender = new LanCommandSender(client, false, false);
			TestObjects.set(client, "catchingUp", true);
			sender.chatMessage(0, -1, "while catching up");
			sender.applied(turn(1, -1), 2, 7);
			assertEquals(0, client.pendingCommands());
			TestObjects.set(client, "catchingUp", false);
			sender.applied(turn(2, -1), 2, 7);
			assertEquals(1, client.pendingCommands());
			final LanCommandValidator host = new LanCommandValidator();
			host.pass(2, new byte[] { CPlayerCommandCodec.CHAT_MESSAGE });
			for (int i = 0; i < 12; i++) {
				sender.chatMessage(0, -1, "line " + i);
			}
			final Map<?, ?> given = (Map<?, ?>) TestObjects.get(client, "pending");
			client.pendingCommands();
			assertEquals(10, given.size(), "no more than the host lets through");
			for (final Object command : loop.call(() -> new ArrayList<Object>(given.values())).subList(1, 10)) {
				assertTrue(host.pass(2, (byte[]) command));
			}
			// the first one was left out all the same
			TestObjects.set(client, "sentSeq", 10);
			TestObjects.set(client, "inFlight", 10);
			loop.call(() -> TestObjects.call(client, "onLeftOut", new Class<?>[] { int.class }, 1));
			final long end = System.nanoTime() + 5_000_000_000L;
			while ((client.pendingCommands() < 12) && (System.nanoTime() < end)) {
				Thread.sleep(20);
				sender.applied(turn(3, -1), 2, 7);
			}
			assertEquals(12, client.pendingCommands());
			final Object said = new ArrayList<Object>(given.values()).get(9);
			assertTrue(new String((byte[]) said, "UTF-8").contains("while catching up"), "the oldest goes first");
		}
		finally {
			loop.shutdown();
		}
	}
}
