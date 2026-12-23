package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.lan.LanCommandSender;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;
import com.etheller.warsmash.lan.LanCommandValidator;
import com.etheller.warsmash.lan.LockstepTurnManager;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayPlayback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCacheSync;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandCodec;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandRecorder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayRecorder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayWriter;

import net.warsmash.lan.protocol.LanData.CmdEntry;
import net.warsmash.lan.protocol.LanData.PresenceEntry;
import net.warsmash.lan.protocol.LanData.TurnData;
import net.warsmash.lan.protocol.LanProtocol;

/** What a script sends to every player's machine: heard by all in one step and one order, in a save and in a replay. */
class SentDataTest {
	private static final String NATIVES = String.join("\n", "type event extends agent",
			"native GetTriggerPlayer takes nothing returns player", "native GetLocalPlayer takes nothing returns player",
			"native GetPlayerId takes player p returns integer",
			"native TimerStart takes timer t, real seconds, boolean again, code c returns nothing",
			"native CreateTimer takes nothing returns timer",
			"native TriggerSleepAction takes real seconds returns nothing",
			"native SubString takes string s, integer from, integer to returns string",
			"native BlzTriggerRegisterPlayerSyncEvent takes trigger t, player p, string prefix, boolean server returns event",
			"native BlzSendSyncData takes string prefix, string data returns boolean",
			"native BlzGetTriggerSyncPrefix takes nothing returns string",
			"native BlzGetTriggerSyncData takes nothing returns string",
			"native DzTriggerRegisterSyncData takes trigger t, string prefix, boolean server returns nothing",
			"native DzSyncData takes string prefix, string data returns nothing",
			"native DzGetTriggerSyncData takes nothing returns string",
			"native DzGetTriggerSyncPlayer takes nothing returns player", "native InitGameCache takes string file returns gamecache",
			"native StoreInteger takes gamecache c, string m, string k, integer v returns nothing",
			"native StoreReal takes gamecache c, string m, string k, real v returns nothing",
			"native StoreString takes gamecache c, string m, string k, string v returns boolean",
			"native StoreBoolean takes gamecache c, string m, string k, boolean v returns nothing",
			"native SyncStoredInteger takes gamecache c, string m, string k returns nothing",
			"native SyncStoredReal takes gamecache c, string m, string k returns nothing",
			"native SyncStoredString takes gamecache c, string m, string k returns nothing",
			"native SyncStoredBoolean takes gamecache c, string m, string k returns nothing",
			"native GetStoredInteger takes gamecache c, string m, string k returns integer",
			"native GetStoredReal takes gamecache c, string m, string k returns real",
			"native GetStoredString takes gamecache c, string m, string k returns string",
			"native GetStoredBoolean takes gamecache c, string m, string k returns boolean",
			"native TriggerSyncStart takes nothing returns nothing",
			"native TriggerSyncReady takes nothing returns nothing", "globals", "gamecache cache = null",
			"integer sent = 0",
			"string long = \"0123456789abcdefghij\"", "endglobals", "function Heard takes nothing returns nothing",
			"call Say(\"blz \" + I2S(GetPlayerId(GetTriggerPlayer())) + \" \" + BlzGetTriggerSyncPrefix() + \"=\" + BlzGetTriggerSyncData())",
			"endfunction", "function HeardOnPlatform takes nothing returns nothing",
			"call Say(\"dz \" + I2S(GetPlayerId(DzGetTriggerSyncPlayer())) + \"=\" + DzGetTriggerSyncData())",
			"call TriggerSleepAction(0.1)",
			"call Say(\"later \" + I2S(GetPlayerId(DzGetTriggerSyncPlayer())) + \"=\" + DzGetTriggerSyncData())",
			"endfunction", "function Hear takes string prefix returns nothing", "local trigger t = CreateTrigger()",
			"call BlzTriggerRegisterPlayerSyncEvent(t, Player(0), prefix, false)",
			"call BlzTriggerRegisterPlayerSyncEvent(t, Player(1), prefix, false)",
			"call TriggerAddAction(t, function Heard)", "set t = CreateTrigger()",
			"call DzTriggerRegisterSyncData(t, prefix, false)", "call TriggerAddAction(t, function HeardOnPlatform)",
			"endfunction", "");

	private static final String[] TALK = { "function Send takes nothing returns nothing", "set sent = sent + 1",
			// both players run it, each sends their own
			"if GetLocalPlayer() == Player(0) then", "call BlzSendSyncData(\"p\", I2S(sent))",
			"call DzSyncData(\"p\", I2S(sent))", "call BlzSendSyncData(\"pp\", \"longer prefix\")",
			"call BlzSendSyncData(\"p\", \"\")", "call DzSyncData(\"p\", \"\")",
			"call BlzSendSyncData(\"p\", SubString(\"\u00e4\", 0, 1))", "call DzSyncData(\"p\", SubString(\"\u00e4\", 1, 2))",
			"else", "call DzSyncData(\"pp\", long)", "call BlzSendSyncData(\"pp\", I2S(sent) + \" of the other\")", "endif",
			"endfunction", "function main takes nothing returns nothing", "loop", "exitwhen sent == 6",
			"set long = long + long", "set sent = sent + 1", "endloop", "set sent = 0", "call Hear(\"p\")",
			"call Hear(\"pp\")", "call Hear(\"ppp\")", "call TimerStart(CreateTimer(), 0.2, true, function Send)",
			"endfunction" };

	private static class Talk extends ContinuedGame.Story {
		private final String script;

		Talk(final String... lines) {
			this.script = NATIVES + String.join("\n", lines) + "\n";
		}

		@Override
		boolean sendsData() {
			return true;
		}

		@Override
		String script() {
			return this.script;
		}
	}

	/** One player's machine of a LAN game: what its player gives goes out, and comes back in a turn. */
	private static final class Machine {
		final ContinuedGame game;
		final List<byte[]> out = new ArrayList<>();
		/** The game caches of this machine; the program has only one set. */
		byte[] caches;
		private final CPlayerCommandRecorder[] players = new CPlayerCommandRecorder[2];

		Machine(final ContinuedGame.Story story, final int player) throws IOException {
			this.game = new ContinuedGame(story);
			this.caches = CGameCache.snapshot();
			this.game.sink = new LanCommandSender(this.out::add);
			TestObjects.set(this.game.viewer(), "localPlayerIndex", player);
			TestObjects.set(this.game.viewer(), "gameTurnManager", TestObjects.allocate(LockstepTurnManager.class));
			for (int i = 0; i < 2; i++) {
				this.players[i] = new CPlayerCommandRecorder(this.game.game, i,
						new CPlayerUnitOrderExecutor(this.game.game, i));
			}
			// as the first turn does
			this.players[0].syncData(CGameCacheSync.PREFIX, CGameCacheSync.SHARED);
		}

		/** Applies the commands and the presence changes, as the turn manager does. */
		void take(final TurnData turn) {
			for (final CmdEntry command : turn.cmds) {
				CPlayerCommandCodec.decode(command.bytes, this.players[command.slot]);
			}
			for (final PresenceEntry change : turn.presence) {
				this.players[0].syncData(CGameCacheSync.PREFIX, change.state == LanProtocol.PRESENCE_PLAYING
						? CGameCacheSync.BACK : CGameCacheSync.AWAY);
			}
		}
	}

	/** The older way: each player stores what only their machine knows, and syncs it to the others. */
	private static final String[] CACHES = { "function Tell takes nothing returns nothing",
			"call Say(I2S(GetStoredInteger(cache, \"m\", \"i0\")) + \" \" + I2S(GetStoredInteger(cache, \"m\", \"i1\")))",
			"call Say(R2S(GetStoredReal(cache, \"m\", \"r\")) + GetStoredString(cache, \"m\", \"s\"))",
			"if GetStoredBoolean(cache, \"m\", \"b\") then", "call Say(\"yes\")", "endif", "endfunction",
			"function Store takes nothing returns nothing", "call TriggerSyncStart()",
			"if GetLocalPlayer() == Player(0) then", "call StoreInteger(cache, \"m\", \"i0\", 7)",
			"call StoreReal(cache, \"m\", \"r\", 1.5)", "call StoreString(cache, \"m\", \"s\", SubString(\"\u00e4\", 0, 1))",
			"call SyncStoredInteger(cache, \"m\", \"i0\")", "call SyncStoredReal(cache, \"m\", \"r\")",
			"call SyncStoredString(cache, \"m\", \"s\")", "else", "call StoreInteger(cache, \"m\", \"i1\", 8)",
			"call StoreBoolean(cache, \"m\", \"b\", true)", "call SyncStoredInteger(cache, \"m\", \"i1\")",
			"call SyncStoredBoolean(cache, \"m\", \"b\")", "endif", "call TriggerSyncReady()", "endfunction",
			"function main takes nothing returns nothing", "set cache = InitGameCache(\"c.w3v\")",
			"call TimerStart(CreateTimer(), 0.2, false, function Store)",
			"call TimerStart(CreateTimer(), 1, false, function Tell)", "endfunction" };

	@Test
	void whatEachPlayerStoredInTheirGameCacheIsInEveryones() throws IOException {
		CGameCache.setDisk(new CGameCache.Disk() {
			@Override
			public byte[] read() {
				return null;
			}

			@Override
			public boolean write(final byte[] bytes) {
				return true;
			}
		});
		CGameCache.reloadAllFromDisk();
		try {
			final Machine[] machines = play(new Talk(CACHES), 60, 3, 0);
			assertEquals(Arrays.asList("7 8", "1.500\udcc3", "yes"), withoutSteps(machines[0].game.said));
			assertEquals(machines[0].game.said, machines[1].game.said);
			close(machines);
		}
		finally {
			CGameCache.dropUnsaved();
			CGameCache.setDisk(null);
		}
	}

	/** Plays both machines; a player's commands of one step come {@code late} steps after it. */
	private static Machine[] play(final ContinuedGame.Story story, final int steps, final int late, final int leaveAt)
			throws IOException {
		return play(story, steps, late, leaveAt, 0);
	}

	/** @param cutAt from that step on the first player's commands are lost, two steps later the player is away */
	private static Machine[] play(final ContinuedGame.Story story, final int steps, final int late, final int leaveAt,
			final int cutAt) throws IOException {
		final Machine[] machines = { new Machine(story, 0), new Machine(story, 1) };
		final LanCommandValidator host = new LanCommandValidator();
		final List<List<Object[]>> turns = new ArrayList<>();
		for (int step = 1; step <= steps; step++) {
			final List<Object[]> turn = new ArrayList<>();
			for (int i = 0; i < 2; i++) {
				for (final byte[] command : machines[i].out) {
					if ((cutAt != 0) && (i == 0) && (step >= cutAt)) {
						continue;
					}
					assertTrue(host.accept(i, command));
					turn.add(new Object[] { i, command });
				}
				machines[i].out.clear();
			}
			turns.add(turn);
			for (final Machine machine : machines) {
				CGameCache.restoreSnapshot(machine.caches);
				if (turns.size() > late) {
					for (final Object[] command : turns.get(turns.size() - 1 - late)) {
						CPlayerCommandCodec.decode((byte[]) command[1], machine.players[(Integer) command[0]]);
					}
				}
				if (step == leaveAt) {
					machine.players[0].leaveGame();
				}
				if ((cutAt != 0) && (step == (cutAt + 2))) {
					machine.players[0].syncData(CGameCacheSync.PREFIX, CGameCacheSync.AWAY);
				}
				machine.game.playTo(step);
				machine.caches = CGameCache.snapshot();
			}
			assertEquals(machines[0].game.checksum(), machines[1].game.checksum(), "step " + step);
		}
		return machines;
	}

	/** What a thread reads after TriggerSyncReady is what every other machine reads. */
	private static final String[] WAIT = { "native ExecuteFunc takes string f returns nothing",
			"native ForForce takes force f, code c returns nothing", "native CreateForce takes nothing returns force",
			"native ForceAddPlayer takes force f, player p returns nothing", "function Inside takes nothing returns nothing",
			"call TriggerSyncReady()", "call Say(\"inside\")", "endfunction", "function Wait takes nothing returns nothing",
			"local force f = CreateForce()", "loop", "exitwhen sent == 3", "set sent = sent + 1", "call TriggerSyncStart()",
			"if GetLocalPlayer() == Player(0) then", "call StoreInteger(cache, \"m\", \"i0\", 7 * sent)",
			"call SyncStoredInteger(cache, \"m\", \"i0\")", "call BlzSendSyncData(\"p\", I2S(sent))",
			"call DzSyncData(\"p\", I2S(sent))", "else", "call StoreInteger(cache, \"m\", \"i1\", 8 * sent)",
			"call SyncStoredInteger(cache, \"m\", \"i1\")", "endif", "call TriggerSyncReady()",
			"call Say(I2S(GetStoredInteger(cache, \"m\", \"i0\")) + \" \" + I2S(GetStoredInteger(cache, \"m\", \"i1\")))",
			"call Say(\"ready \" + I2S(sent))", "endloop", "call ForceAddPlayer(f, Player(0))", "call ForForce(f, function Inside)", "endfunction",
			"function Start takes nothing returns nothing", "call ExecuteFunc(\"Wait\")", "call Say(\"started\")",
			"call TriggerSyncReady()", "call Say(\"no wait in a timer\")", "endfunction",
			"function main takes nothing returns nothing", "set cache = InitGameCache(\"c.w3v\")", "call Hear(\"p\")",
			"call TimerStart(CreateTimer(), 0.2, false, function Start)", "endfunction" };

	private static final List<String> WAITED = Arrays.asList("started", "no wait in a timer", "blz 0 p=1", "dz 0=1",
			"7 8", "ready 1", "later 0=1", "blz 0 p=2", "dz 0=2", "14 16", "ready 2", "blz 0 p=3", "dz 0=3",
			"21 24", "ready 3", "inside", "later 0=2",
			"later 0=3");

	/** Runs with the game caches in memory only. */
	private interface WithCaches {
		void run() throws IOException;
	}

	private static void withCaches(final WithCaches test) throws IOException {
		CGameCache.setDisk(new CGameCache.Disk() {
			@Override
			public byte[] read() {
				return null;
			}

			@Override
			public boolean write(final byte[] bytes) {
				return true;
			}
		});
		CGameCache.reloadAllFromDisk();
		try {
			test.run();
		}
		finally {
			CGameCache.dropUnsaved();
			CGameCache.setDisk(null);
		}
	}

	private static List<String> sorted(final List<String> said) {
		final List<String> lines = new ArrayList<>(said);
		Collections.sort(lines);
		return lines;
	}

	@Test
	void aThreadWaitsUntilAllHaveHeardWhatWasSentBeforeIt() throws IOException {
		withCaches(() -> {
			final Machine[] machines = play(new Talk(WAIT), 60, 3, 0);
			assertEquals(machines[0].game.said, machines[1].game.said);
			assertEquals(sorted(WAITED), sorted(withoutSteps(machines[0].game.said)));
			final List<String> said = withoutSteps(machines[0].game.said);
			for (int i = 1; i <= 3; i++) {
				assertTrue(said.indexOf("dz 0=" + i) < said.indexOf((7 * i) + " " + (8 * i)), said.toString());
			}
			close(machines);
		});
	}

	@Test
	void nobodyWaitsForAPlayerWhoLeftOrIsAway() throws IOException {
		withCaches(() -> {
			final Machine[] left = play(new Talk(WAIT), 60, 3, 6);
			final List<String> said = withoutSteps(left[1].game.said);
			assertTrue(said.contains("inside") && said.contains("0 24"), said.toString());
			close(left);
		});
		withCaches(() -> {
			final Machine[] away = play(new Talk(WAIT), 60, 3, 0, 5);
			// what one machine sent and nobody got is still known there only
			assertTrue(withoutSteps(away[0].game.said).contains("inside"), away[0].game.said.toString());
			assertTrue(withoutSteps(away[1].game.said).contains("0 24"), away[1].game.said.toString());
			close(away);
		});
	}

	/**
	 * The first player's machine is cut off, starts again and plays the game from its first step: the other machine
	 * hears each piece of data once and in order, also what was sent in the time it was away.
	 */
	@Test
	void aPlayerWhoComesBackSendsWhatNobodyGotFromThem() throws IOException {
		final Talk story = new Talk("function Send takes nothing returns nothing", "set sent = sent + 1",
				"if GetLocalPlayer() == Player(0) then", "call BlzSendSyncData(\"p\", I2S(sent))", "endif", "endfunction",
				"function main takes nothing returns nothing", "call Hear(\"p\")",
				"call TimerStart(CreateTimer(), 0.1, true, function Send)", "endfunction");
		final int cut = 21;
		final int back = 40;
		final Machine staying = new Machine(story, 1);
		Machine other = new Machine(story, 0);
		final List<TurnData> turns = new ArrayList<>();
		final List<byte[]> underway = new ArrayList<>();
		for (int step = 1; step <= 60; step++) {
			final List<CmdEntry> commands = new ArrayList<>();
			for (final byte[] command : underway) {
				commands.add(new CmdEntry(0, 0, command));
			}
			underway.clear();
			final List<PresenceEntry> presence = new ArrayList<>();
			if (step == cut) {
				presence.add(new PresenceEntry(5, LanProtocol.PRESENCE_ABSENT));
			}
			if (step == back) {
				presence.add(new PresenceEntry(5, LanProtocol.PRESENCE_PLAYING));
			}
			turns.add(new TurnData(step - 1, 1, commands, presence));
			staying.take(turns.get(step - 1));
			staying.game.playTo(step);
			if (step == cut) {
				other.game.close();
				other = null;
			}
			else if (step == back) {
				other = new Machine(story, 0);
				final boolean[] again = { true };
				final LanCommandSender sender = new LanCommandSender(other.out::add, () -> again[0]);
				other.game.sink = sender;
				for (final TurnData turn : turns) {
					again[0] = turn.n < (step - 3);
					other.take(turn);
					sender.applied(turn, 0, 5);
					other.game.playTo(turn.n + 1);
				}
			}
			else if (other != null) {
				other.take(turns.get(step - 1));
				other.game.playTo(step);
			}
			if (other != null) {
				// the last of them never got to the host before the cut
				if (step < (cut - 2)) {
					underway.addAll(other.out);
				}
				else if (step >= back) {
					underway.addAll(other.out);
				}
				other.out.clear();
				assertEquals(staying.game.checksum(), other.game.checksum(), "step " + step);
			}
		}
		final List<String> heard = withoutSteps(staying.game.said);
		for (int i = 0; i < heard.size(); i++) {
			assertEquals("blz 0 p=" + (i + 1), heard.get(i));
		}
		assertTrue(heard.size() > 27, heard.toString());
		assertEquals(staying.game.said, other.game.said);
		staying.game.close();
		other.game.close();
	}

	@Test
	void aGameAloneWaitsForWhatIsUnderWayAlsoInASaveAndAReplay() throws IOException {
		// the game caches are the program's, not the game's: the two games of this test would share them
		final List<String> lines = new ArrayList<>(Arrays.asList(WAIT));
		lines.removeIf(line -> line.contains("cache"));
		final String[] script = lines.toArray(new String[0]);
		final Talk story = new Talk(script);
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(40);
		final List<String> said = withoutSteps(game.said);
		for (int i = 1; i <= 3; i++) {
			assertTrue(said.indexOf("dz 0=" + i) < said.indexOf("ready " + i), said.toString());
		}
		assertTrue(said.contains("inside"), said.toString());
		game.close();
		assertEquals("", ContinuedGame.differences(story, 1, 14, 1, 40));
		assertEquals("", ContinuedGame.differencesSavedAgain(story, 40, 4, 6));
		replays(script);
	}

	@Test
	void aGameAloneWithNothingUnderWayDoesNotWait() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Talk("native ExecuteFunc takes string f returns nothing",
				"function Wait takes nothing returns nothing", "call TriggerSyncStart()", "call TriggerSyncReady()",
				"call Say(\"at once\")", "endfunction", "function main takes nothing returns nothing",
				"call ExecuteFunc(\"Wait\")", "call Say(\"main\")", "endfunction"));
		game.playTo(3);
		assertEquals(Arrays.asList("at once", "main"), withoutSteps(game.said));
		game.close();
	}

	private static List<String> withoutSteps(final List<String> said) {
		final List<String> lines = new ArrayList<>();
		for (final String line : said) {
			lines.add(line.substring(line.indexOf(' ') + 1));
		}
		return lines;
	}

	@Test
	void bothMachinesHearTheSameInTheSameStepAndOrder() throws IOException {
		final Machine[] machines = play(new Talk(TALK), 60, 3, 0);
		assertEquals(machines[0].game.said, machines[1].game.said);
		final List<String> said = new ArrayList<>(withoutSteps(machines[1].game.said));
		said.removeIf(line -> line.startsWith("later"));
		final StringBuilder whole = new StringBuilder("0123456789abcdefghij");
		for (int i = 0; i < 6; i++) {
			whole.append(whole);
		}
		// a byte of a cut character stays that byte
		assertEquals(Arrays.asList("blz 0 p=1", "dz 0=1", "blz 0 pp=longer prefix", "blz 0 p=", "dz 0=", "blz 0 p=\udcc3",
				"dz 0=\udca4", "dz 1=" + whole, "blz 1 pp=1 of the other", "blz 0 p=2"), said.subList(0, 10));
		assertTrue(machines[1].game.said.stream().anyMatch(line -> line.endsWith("later 0=1")));
		close(machines);
	}

	@Test
	void whatAPlayerSentBeforeLeavingIsStillHeard() throws IOException {
		// the data comes to the machines in the turn that takes the player out of the game
		final Machine[] staying = play(new Talk(TALK), 20, 0, 0);
		final String heard = staying[0].game.said.get(0);
		close(staying);
		final int step = Integer.parseInt(heard.substring(0, heard.indexOf(':'))) + 1;
		final Machine[] machines = play(new Talk(TALK), step, 0, step);
		assertEquals(machines[0].game.said, machines[1].game.said);
		assertTrue(withoutSteps(machines[1].game.said).contains("blz 0 p=1"), machines[1].game.said.toString());
		close(machines);
	}

	private static void close(final Machine[] machines) {
		for (final Machine machine : machines) {
			machine.game.close();
		}
	}

	/** What a handler sends on is on its way when the step ends, and with it when the game is saved. */
	private static final String[] CHAIN = { "function Next takes nothing returns nothing", "set sent = sent + 1",
			"call BlzSendSyncData(\"p\", I2S(sent))", "call DzSyncData(\"p\", I2S(sent))", "endfunction",
			"function main takes nothing returns nothing", "local trigger t = CreateTrigger()", "call Hear(\"p\")",
			"call BlzTriggerRegisterPlayerSyncEvent(t, Player(0), \"p\", false)",
			"call TriggerAddAction(t, function Next)", "call Next()", "endfunction" };

	@Test
	void whatWasOnItsWayWhenTheGameWasSavedArrivesInTheLoadedGame() throws IOException {
		final Talk chain = new Talk(CHAIN);
		final ContinuedGame game = new ContinuedGame(chain);
		game.playTo(30);
		assertTrue(withoutSteps(game.said).contains("blz 0 p=25"), game.said.toString());
		game.close();
		assertEquals("", ContinuedGame.differences(chain, 5, 15, 1, 30));
		assertEquals("", ContinuedGame.differencesSavedAgain(chain, 30, 7, 12));
		assertEquals("", ContinuedGame.differences(new Talk(TALK), 5, 15, 1, 40));
	}

	private static CReplayHeader header() {
		return new CReplayHeader("test", "abc1234", false, "Maps/Test.w3x", 1, 1, 1, 1L, 1337, 0, 1.0f,
				CMapDifficulty.NORMAL, 5, Collections.emptyList(), null);
	}

	private static ReplayPlayback playbackOf(final CReplayHeader header) {
		final CReplay replay = TestObjects.allocate(CReplay.class);
		TestObjects.set(replay, "header", header);
		final ReplayPlayback playback = TestObjects.allocate(ReplayPlayback.class);
		TestObjects.set(playback, "replay", replay);
		return playback;
	}

	/** Before its first turn the network game did not wait, as it did not know yet that it is one. */
	@Test
	void aReplayOfANetworkGameWaitsForNothingBeforeItsFirstTurn() throws IOException {
		final ContinuedGame again = new ContinuedGame(new Talk("native ExecuteFunc takes string f returns nothing",
				"function Wait takes nothing returns nothing", "call BlzSendSyncData(\"p\", \"early\")",
				"call TriggerSyncReady()", "call Say(\"at once\")", "endfunction",
				"function Start takes nothing returns nothing", "call ExecuteFunc(\"Wait\")", "endfunction",
				"function main takes nothing returns nothing",
				"call TimerStart(CreateTimer(), 0.2, false, function Start)", "endfunction"));
		again.sink = new LanCommandSender(command -> {
		});
		TestObjects.set(again.viewer(), "replaySession", playbackOf(header().withNetworkGame(true)));
		again.playTo(10);
		assertEquals(Arrays.asList("at once"), withoutSteps(again.said));
		again.close();
	}

	@Test
	void aReplayHearsItAgain() throws IOException {
		replays(TALK, CHAIN);
	}

	private static void replays(final String[]... scripts) throws IOException {
		for (final String[] script : scripts) {
			final Talk story = new Talk(script);
			final ContinuedGame played = new ContinuedGame(story);
			final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			final CReplayRecorder recorder = new CReplayRecorder(played.game,
					new CReplayWriter(bytes, header()), 5, SimulationChecksum::compute);
			played.stepped = recorder::afterStep;
			played.playTo(40);
			recorder.finish();
			final ContinuedGame again = new ContinuedGame(story);
			// a replay takes nothing from its viewer, nor from the scripts of the viewer's machine
			final List<byte[]> ignored = new ArrayList<>();
			again.sink = new LanCommandSender(ignored::add);
			final CReplay replay = CReplay.read(new ByteArrayInputStream(bytes.toByteArray()));
			TestObjects.set(again.viewer(), "replaySession", playbackOf(replay.getHeader()));
			final CReplayPlayer player = new CReplayPlayer(replay, again.game, SimulationChecksum::compute);
			again.stepped = player::afterStep;
			for (int step = 1; step <= 40; step++) {
				player.beforeStep();
				again.playTo(step);
			}
			assertEquals(-1, player.getDesyncTick(), player.report());
			// what was given after the last step is in no replay
			assertEquals(played.said.subList(0, again.said.size()), again.said);
			assertTrue(played.said.size() - again.said.size() < 8);
			assertTrue(!ignored.isEmpty());
			played.close();
			again.close();
		}
	}
}
