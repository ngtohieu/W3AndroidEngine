package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameStartTime;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandCodec;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

import net.warsmash.lan.protocol.LanData.CmdEntry;
import net.warsmash.lan.protocol.LanData.PresenceEntry;
import net.warsmash.lan.protocol.LanData.TurnData;
import net.warsmash.lan.LanGameSetup;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCacheSync;
import net.warsmash.lan.protocol.LanCodec;
import net.warsmash.lan.protocol.LanMessages;
import net.warsmash.lan.protocol.LanProtocol;

/** What the player's interface sends, as bytes, through the host's check and a turn, and back into the game. */
class LanCommandTest {
	private final List<byte[]> sent = new ArrayList<byte[]>();
	private final LanCommandSender sender = new LanCommandSender(this.sent::add);
	private final LanCommandValidator validator = new LanCommandValidator();

	/** Every command of the interface, once. */
	private void everything() {
		this.sender.issueTargetOrder(1, 2, 851971, 3, true);
		this.sender.issuePointOrder(1, 2, 851971, 100.5f, -20.25f, false);
		this.sender.issueGroupPointOrder(new int[] { 1, 2, 3 }, new int[] { 4, 5, 6 }, 851971,
				new float[] { 1, 2, 3 }, new float[] { 4, 5, 6 }, true);
		this.sender.issueDropItemAtPointOrder(1, 2, 3, 4, 5f, 6f, false);
		this.sender.issueDropItemAtTargetOrder(1, 2, 3, 4, 5, false);
		this.sender.issueImmediateOrder(1, 0, 851972, false);
		this.sender.unitCancelTrainingItem(9, 1);
		this.sender.issueGuiPlayerEvent(JassGameEventsWar3.EVENT_PLAYER_END_CINEMATIC.getEventId());
		this.sender.selectUnits(new int[] { 1 }, new int[] { 2, 3 });
		this.sender.chatMessage(0, -1, "hello å");
		this.sender.clickDialogButton(7, 8);
		this.sender.setAlliance(2, 1, true);
		this.sender.setAlliedVictory(true);
		this.sender.transferResources(2, 100, 50);
		this.sender.fireGameEvent(JassGameEventsWar3.EVENT_GAME_SHOW_SKILL.getEventId());
		this.sender.minimapSignal(10f, 20f);
		this.sender.trackableEvent(3, true);
		this.sender.mouseEvent(JassGameEventsWar3.EVENT_PLAYER_MOUSE_DOWN.getEventId(), 5f, 6f, 2);
	}

	@Test
	void everyCommandSurvivesTheWayToTheGame() throws Exception {
		everything();
		assertEquals(18, this.sent.size());
		final List<CmdEntry> entries = new ArrayList<CmdEntry>();
		for (int i = 0; i < this.sent.size(); i++) {
			assertTrue(this.validator.accept(1, this.sent.get(i)), "command " + i);
			entries.add(new CmdEntry(1, i + 1, this.sent.get(i)));
		}
		// the turn as it crosses the network
		final TurnData turn = TurnData.fromBytes(new TurnData(4, 2, entries, new ArrayList<PresenceEntry>()).toBytes());
		assertEquals(18, turn.cmds.size());
		for (int i = 0; i < turn.cmds.size(); i++) {
			assertEquals(i + 1, turn.cmds.get(i).seq);
			final CPlayerCommandCodec.Encoder again = new CPlayerCommandCodec.Encoder();
			CPlayerCommandCodec.decode(turn.cmds.get(i).bytes, again);
			assertArrayEquals(this.sent.get(i), again.take(), "command " + i);
		}
	}

	@Test
	void cheatsAndSavesAreNotSent() {
		this.sender.cheat("whosyourdaddy");
		this.sender.saveGame("x");
		assertTrue(this.sent.isEmpty());
	}

	@Test
	void aPauseAndItsEndTravelAsCommands() {
		this.sender.setGamePaused(true);
		this.sender.setGamePaused(false);
		assertEquals(2, this.sent.size());
		for (final byte[] command : this.sent) {
			assertTrue(this.validator.accept(0, command));
		}
	}

	@Test
	void theHostRefusesChatThatIsNoPlayersLine() {
		final CPlayerCommandCodec.Encoder e = new CPlayerCommandCodec.Encoder();
		e.chatMessage(1, -1, "x");
		assertTrue(this.validator.accept(0, e.take()));
		e.chatMessage(7, -1, "x");
		assertFalse(this.validator.accept(0, e.take()));
		e.chatMessage(0, -1, new String(new char[LanProtocol.MAX_CHAT + 1]).replace('\0', 'a'));
		assertFalse(this.validator.accept(0, e.take()));
	}

	@Test
	void theHostRefusesWhatIsNoPlayersCommand() {
		final CPlayerCommandCodec.Encoder e = new CPlayerCommandCodec.Encoder();
		e.cheat("iseedeadpeople");
		assertFalse(this.validator.accept(0, e.take()));
		e.saveGame("slot");
		assertFalse(this.validator.accept(0, e.take()));
		e.leaveGame();
		assertFalse(this.validator.accept(0, e.take()));
		e.issuePointOrder(1, 2, 3, Float.NaN, 0f, false);
		assertFalse(this.validator.accept(0, e.take()));
		e.issuePointOrder(1, 2, 3, 0f, Float.POSITIVE_INFINITY, false);
		assertFalse(this.validator.accept(0, e.take()));
		e.minimapSignal(Float.NaN, 1f);
		assertFalse(this.validator.accept(0, e.take()));
		e.issueGroupPointOrder(new int[] { 1 }, new int[] { 1 }, 3, new float[] { Float.NaN }, new float[] { 1 }, false);
		assertFalse(this.validator.accept(0, e.take()));
		e.transferResources(1, -5, 0);
		assertFalse(this.validator.accept(0, e.take()));
		e.selectUnits(new int[0], new int[2000]);
		assertFalse(this.validator.accept(0, e.take()));
	}

	@Test
	void theHostRefusesSyncDataLongerThanAScriptSends() {
		final CPlayerCommandCodec.Encoder e = new CPlayerCommandCodec.Encoder();
		final String most = new String(new char[255]).replace('\0', 'a');
		e.syncData(most, most);
		assertTrue(this.validator.accept(0, e.take()));
		e.syncData(most + "a", "x");
		assertFalse(this.validator.accept(0, e.take()));
		e.syncData("p", most + "a");
		assertFalse(this.validator.accept(0, e.take()));
		e.syncData("", "x");
		assertFalse(this.validator.accept(0, e.take()));
		e.frameEvent(1, 2, 0f, most);
		assertTrue(this.validator.accept(0, e.take()));
	}

	@Test
	void theLongestCommandOfEveryKindFitsAndTheLongestOfAllExactly() {
		final int most = WarsmashConstants.MAX_SELECTION_SIZE;
		final String line = new String(new char[4000]).replace('\0', '\u4e00');
		everything();
		this.sender.issueGroupPointOrder(new int[most], new int[most], 851971, new float[most], new float[most], true);
		assertEquals(398, lastSent());
		this.sender.selectUnits(new int[most], new int[most]);
		assertEquals(197, lastSent());
		this.sender.chatMessage(3, 23, line);
		assertEquals(523, lastSent());
		final String data = new String(new char[255]).replace('\0', 'a');
		this.sender.syncData(data, data);
		assertEquals(515, lastSent());
		// the last chunk but one of the longest value a game cache sends
		this.sender.syncData(CGameCacheSync.PREFIX, "39/41|" + new String(new char[400]).replace('\0', 'a'));
		assertEquals(421, lastSent());
		this.sender.keyEvent(1, 2, true);
		this.sender.frameEvent(1, 2, 3f, line);
		assertEquals(LanProtocol.MAX_COMMAND_BYTES, lastSent());
		for (final byte[] command : this.sent) {
			assertTrue(command.length <= LanProtocol.MAX_COMMAND_BYTES, "a command of " + command.length);
			assertTrue(this.validator.accept(1, command), "a command of kind " + command[0]);
		}
	}

	private int lastSent() {
		return this.sent.get(this.sent.size() - 1).length;
	}

	@Test
	void theHostRefusesOrdersForMoreUnitsThanASelectionHolds() {
		final int tooMany = WarsmashConstants.MAX_SELECTION_SIZE + 1;
		this.sender.issueGroupPointOrder(new int[tooMany], new int[tooMany], 851971, new float[tooMany],
				new float[tooMany], false);
		this.sender.selectUnits(new int[tooMany], new int[0]);
		this.sender.selectUnits(new int[0], new int[tooMany]);
		for (final byte[] command : this.sent) {
			assertFalse(this.validator.accept(1, command));
		}
	}

	@Test
	void theHostRefusesBytesThatAreNoCommand() {
		assertFalse(this.validator.accept(0, new byte[0]));
		assertFalse(this.validator.accept(0, new byte[] { 99 }));
		assertFalse(this.validator.accept(0, new byte[] { CPlayerCommandCodec.POINT_ORDER, 1, 2 }));
		final CPlayerCommandCodec.Encoder e = new CPlayerCommandCodec.Encoder();
		e.issuePointOrder(1, 2, 3, 4f, 5f, false);
		final byte[] whole = e.take();
		assertTrue(this.validator.accept(0, whole));
		assertFalse(this.validator.accept(0, java.util.Arrays.copyOf(whole, whole.length - 1)));
	}

	private void refused(final String what, final Consumer<CPlayerUnitOrderListener> command) {
		final CPlayerCommandCodec.Encoder e = new CPlayerCommandCodec.Encoder();
		command.accept(e);
		assertFalse(this.validator.accept(1, e.take()), what);
	}

	private void taken(final String what, final Consumer<CPlayerUnitOrderListener> command) {
		final CPlayerCommandCodec.Encoder e = new CPlayerCommandCodec.Encoder();
		command.accept(e);
		assertTrue(this.validator.accept(1, e.take()), what);
	}

	@Test
	void theHostRefusesAGroupOrderWhoseListsAreNotOfOneLength() {
		final int[] two = { 1, 2 };
		final float[] twoF = { 1, 2 };
		taken("even", l -> l.issueGroupPointOrder(two, two, 851971, twoF, twoF, false));
		refused("abilities", l -> l.issueGroupPointOrder(two, new int[] { 1 }, 851971, twoF, twoF, false));
		refused("xs", l -> l.issueGroupPointOrder(two, two, 851971, new float[] { 1 }, twoF, false));
		refused("ys", l -> l.issueGroupPointOrder(two, two, 851971, twoF, new float[] { 1, 2, 3 }, false));
		refused("units", l -> l.issueGroupPointOrder(new int[0], two, 851971, twoF, twoF, false));
	}

	@Test
	void theHostRefusesPointsNoMapHas() {
		final float far = 1e7f;
		for (final float bad : new float[] { Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, far, -far,
				Float.MAX_VALUE }) {
			for (int i = 0; i < 2; i++) {
				final float x = i == 0 ? bad : 0;
				final float y = i == 0 ? 0 : bad;
				final String what = "(" + x + ", " + y + ")";
				refused(what, l -> l.issuePointOrder(1, 2, 3, x, y, false));
				refused(what, l -> l.issueDropItemAtPointOrder(1, 2, 3, 4, x, y, false));
				refused(what, l -> l.issueGroupPointOrder(new int[] { 1 }, new int[] { 1 }, 3, new float[] { x },
						new float[] { y }, false));
				refused(what, l -> l.minimapSignal(x, y));
				refused(what, l -> l.mouseEvent(JassGameEventsWar3.EVENT_PLAYER_MOUSE_DOWN.getEventId(), x, y, 1));
			}
			if (Float.isNaN(bad) || Float.isInfinite(bad)) {
				refused("value " + bad, l -> l.frameEvent(1, 2, bad, ""));
			}
		}
		// the corner of the largest map, wherever its middle is
		taken("corner", l -> l.issuePointOrder(1, 2, 3, 480 * 128f, -480 * 128f, false));
	}

	@Test
	void theHostRefusesPlayersThatAreNoneAndAmountsThatTake() {
		final int none = WarsmashConstants.MAX_PLAYERS;
		for (final int player : new int[] { -1, none, Integer.MIN_VALUE, Integer.MAX_VALUE }) {
			refused("alliance with " + player, l -> l.setAlliance(player, 0, true));
			refused("gold for " + player, l -> l.transferResources(player, 1, 1));
			if (player != -1) {
				refused("chat to " + player, l -> l.chatMessage(3, player, "x"));
			}
		}
		taken("the last player", l -> l.setAlliance(none - 1, 0, true));
		refused("alliance type -1", l -> l.setAlliance(1, -1, true));
		refused("a rescuable player", l -> l.setAlliance(1, CAllianceType.SHARED_ADVANCED_CONTROL.ordinal() + 1, true));
		refused("gold taken", l -> l.transferResources(1, -1, 0));
		refused("lumber taken", l -> l.transferResources(1, 0, Integer.MIN_VALUE));
		refused("chat to nobody", l -> l.chatMessage(-1, -1, "x"));
		refused("place -1 of a queue", l -> l.unitCancelTrainingItem(1, -1));
		refused("place 7 of a queue", l -> l.unitCancelTrainingItem(1, WarsmashConstants.BUILD_QUEUE_SIZE));
		refused("a key", l -> l.keyEvent(-1, 0, true));
		refused("a mouse button", l -> l.mouseEvent(JassGameEventsWar3.EVENT_PLAYER_MOUSE_DOWN.getEventId(), 0, 0, 4));
	}

	@Test
	void theHostTakesOnlyTheEventsOfAPlayersOwnInput() {
		for (final JassGameEventsWar3 event : JassGameEventsWar3.values()) {
			final int id = event.getEventId();
			final String name = event.name();
			final Map<String, Boolean> input = new TreeMap<String, Boolean>();
			input.put("gui", name.equals("EVENT_PLAYER_END_CINEMATIC") || name.startsWith("EVENT_PLAYER_ARROW_"));
			input.put("game", name.equals("EVENT_GAME_SHOW_SKILL") || name.equals("EVENT_GAME_BUILD_SUBMENU"));
			input.put("mouse", name.startsWith("EVENT_PLAYER_MOUSE_"));
			for (final Map.Entry<String, Boolean> way : input.entrySet()) {
				final Consumer<CPlayerUnitOrderListener> command = l -> {
					switch (way.getKey()) {
					case "gui":
						l.issueGuiPlayerEvent(id);
						break;
					case "game":
						l.fireGameEvent(id);
						break;
					default:
						l.mouseEvent(id, 0, 0, 0);
						break;
					}
				};
				// two events may have one number, as the player events of the two tables have
				if (JassGameEventsWar3.getByEventId(id) != event) {
					continue;
				}
				if (way.getValue()) {
					taken(way.getKey() + " " + name, command);
				}
				else {
					refused(way.getKey() + " " + name, command);
				}
			}
		}
		refused("no event", l -> l.issueGuiPlayerEvent(-1));
	}

	@Test
	void aCommandIsOneAndWritesItsFlagsAsNoOtherNumber() {
		refused("two commands", l -> {
			l.issueImmediateOrder(1, 0, 851972, false);
			l.issueImmediateOrder(1, 0, 851972, false);
		});
		refused("a pause and an order", l -> {
			l.setGamePaused(true);
			l.issueImmediateOrder(1, 0, 851972, false);
		});
		this.sender.issueImmediateOrder(1, 0, 851972, true);
		final byte[] order = this.sent.get(0);
		assertTrue(this.validator.accept(1, order));
		order[order.length - 1] = 2;
		assertFalse(this.validator.accept(1, order));
	}

	@Test
	void ofAnyKindOfBytesOnlyThoseOfOneWholeCommandPass() {
		final Random r = new Random(20);
		for (int kind = -128; kind < 128; kind++) {
			for (int i = 0; i < 400; i++) {
				final byte[] bytes = new byte[1 + r.nextInt(60)];
				if (r.nextBoolean()) {
					r.nextBytes(bytes);
				}
				bytes[0] = (byte) kind;
				if (this.validator.accept(1, bytes)) {
					final CPlayerCommandCodec.Encoder again = new CPlayerCommandCodec.Encoder();
					CPlayerCommandCodec.decode(bytes, again);
					assertArrayEquals(bytes, again.take());
				}
			}
		}
		// a count that promises more than there is
		assertFalse(this.validator.accept(1, new byte[] { CPlayerCommandCodec.GROUP_POINT_ORDER, -1, -1, 0, 0 }));
	}

	@Test
	void linesAndSignalsOfOnePlayerDoNotFillTheOthersScreens() {
		int lines = 0;
		int signals = 0;
		for (int i = 0; i < 5000; i++) {
			this.sender.minimapSignal(i, 5f);
			this.sender.issueImmediateOrder(1, 0, 851972, false);
			// as of a program that does not hold its lines back
			lines += this.validator.pass(1, line("line " + i)) ? 1 : 0;
			signals += this.validator.pass(1, this.sent.get(0)) ? 1 : 0;
			assertTrue(this.validator.pass(1, this.sent.get(1)));
			this.sent.clear();
		}
		assertTrue((lines >= 10) && (lines <= 100), "lines: " + lines);
		assertTrue((signals >= 20) && (signals <= 200), "signals: " + signals);
		assertTrue(this.validator.pass(2, line("another player's")));
	}

	private static byte[] line(final String text) {
		final CPlayerCommandCodec.Encoder encoder = new CPlayerCommandCodec.Encoder();
		encoder.chatMessage(0, -1, text);
		return encoder.take();
	}

	@Test
	void aRefereeGivesThePauseAndNothingElse() {
		everything();
		for (final byte[] command : this.sent) {
			assertFalse(this.validator.accept(LanProtocol.WATCHER_SLOT_BASE, command), "kind " + command[0]);
		}
		this.sent.clear();
		this.sender.setGamePaused(true);
		assertTrue(this.validator.accept(LanProtocol.WATCHER_SLOT_BASE, this.sent.get(0)));
	}

	@Test
	void theHeaderCarriesTheStartTime() throws Exception {
		final CGameStartTime start = new CGameStartTime(1796130309L, -18000);
		final byte[] header = LanGameStart.header(1762650000123L, start);
		assertTrue(header.length <= LanProtocol.MAX_HEADER_EXTRA);
		// the START message every player gets brings the host's start time
		final LanGameSetup setup = new LanGameSetup();
		setup.seed = 7;
		setup.header = header;
		final byte[] frame = LanCodec.encodeFrame(new LanMessages.Start(setup));
		final LanMessages.Start back = (LanMessages.Start) LanCodec.decodeBody(frame[0] & 0xFF, frame,
				LanProtocol.FRAME_HEADER, frame.length - LanProtocol.FRAME_HEADER);
		assertEquals(start, LanGameStart.startTime(back.setup.header));
		assertEquals(1762650000123L, java.nio.ByteBuffer.wrap(back.setup.header).getLong());
	}

	@Test
	void anOlderHeaderStartsFromItsRecordedTime() {
		assertEquals(new CGameStartTime(1762650000L, 0),
				LanGameStart.startTime(java.nio.ByteBuffer.allocate(8).putLong(1762650000123L).array()));
		assertEquals(CGameStartTime.BEFORE_KEPT, LanGameStart.startTime(new byte[0]));
	}
}
