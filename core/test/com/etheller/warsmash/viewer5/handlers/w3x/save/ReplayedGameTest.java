package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.viewport.FitViewport;

import com.etheller.warsmash.launcher.StorageRoot;
import com.etheller.warsmash.networking.GameTurnManager;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayPlayback;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplaySession;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadMode;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CTrackable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayRecorder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/**
 * The worlds of {@link ContinuedGameTest}, played once with their orders recorded and then again from the replay:
 * on the simulation's own thread and on the render thread, at several frame rates and skipping ahead. Every step has
 * to end in the same state and the scripts have to see the same.
 */
class ReplayedGameTest {
	private static final int CHECKSUM_INTERVAL = 16;

	/** A frame's time in seconds, one after another and from the start again. */
	private static final float[] FAST = { 1 / 144f };
	private static final float[] SLOW = { 0.24f };
	private static final float[] UNEVEN = { 0.017f, 0.03f, 0.13f, 0.004f, 0.4f, 0.016f, 0.016f, 0.05f };

	/** The simulation's thread runs beside so many frames, then they wait for it. */
	private static final int STEPS_FINISHED = 25;
	private static final int MOST_FRAMES = 20000;

	private static final class Recorded {
		private final int[] checksums;
		private final List<String> said;
		private final CReplay replay;

		private Recorded(final int[] checksums, final List<String> said, final CReplay replay) {
			this.checksums = checksums;
			this.said = said;
			this.replay = replay;
		}
	}

	private static Recorded record(final ContinuedGame.Story story, final int end) throws IOException {
		return record(story, end, Integer.MAX_VALUE);
	}

	private static Recorded record(final ContinuedGame.Story story, final int end, final int stepsToSave)
			throws IOException {
		final ContinuedGame game = new ContinuedGame(story);
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final CReplayHeader header = new CReplayHeader("test", "abc1234", false, "Maps/Test.w3x", 1, 1, 1, 1L, 7, 0, 1f,
				CMapDifficulty.NORMAL, CHECKSUM_INTERVAL, Collections.emptyList(), CGameCache.snapshot());
		final CReplayRecorder recorder = new CReplayRecorder(game.game, new CReplayWriter(bytes, header),
				SimulationChecksum.sliced(CHECKSUM_INTERVAL));
		game.viewer().setReplaySession(new ReplaySession() {
			@Override
			public float localValue(final float value) {
				return recorder.localValue(value);
			}

			@Override
			public int localInt(final int value) {
				return recorder.localInt(value);
			}

			@Override
			public String localText(final String text) {
				return recorder.localText(text);
			}

			@Override
			public byte[] localFile(final byte[] bytes) {
				return recorder.localFile(bytes);
			}

			@Override
			public void gameEnded() {
			}

			@Override
			public void close() {
			}
		});
		CGameCache.setDisk(recorder.recordingDisk(CGameCache.profileDisk()));
		final int[] checksums = new int[end + 1];
		for (int step = 1; step <= end; step++) {
			game.playTo(step);
			recorder.afterStep();
			checksums[step] = game.checksum();
			if ((step % stepsToSave) == 0) {
				game.save();
			}
		}
		CGameCache.setDisk(null);
		recorder.finish();
		game.close();
		return new Recorded(checksums, game.said, CReplay.read(new ByteArrayInputStream(bytes.toByteArray())));
	}

	/** Tells the map's part of the story before the replay's commands and compares the game after each step. */
	private static final class Turns implements GameTurnManager {
		private final ContinuedGame game;
		private final ReplayPlayback playback;
		private final Recorded recorded;
		private int told = -1;
		private volatile int lastStep;
		private volatile int differentStep = -1;
		private volatile List<String> rows;

		private Turns(final ContinuedGame game, final Recorded recorded, final ReplayPlayback playback) {
			this.game = game;
			this.recorded = recorded;
			this.playback = playback;
		}

		@Override
		public int getLatestCompletedTurn() {
			final int tick = this.game.game.getGameTurnTick();
			if ((this.told < tick) && (tick < this.playback.getLastTick())) {
				this.told = tick;
				this.game.tellStory();
			}
			return this.playback.getLatestCompletedTurn();
		}

		@Override
		public void turnCompleted(final int gameTurnTick) {
			this.lastStep = gameTurnTick;
			this.playback.turnCompleted(gameTurnTick);
			if ((this.differentStep < 0) && (this.game.checksum() != this.recorded.checksums[gameTurnTick])) {
				this.differentStep = gameTurnTick;
				this.rows = this.game.rows();
			}
		}

		@Override
		public void framesSkipped(final float skippedCount) {
			this.playback.framesSkipped(skippedCount);
		}
	}

	private static String play(final ContinuedGame.Story story, final Recorded recorded, final SimThreadMode mode,
			final int skipTo, final float... frameTimes) throws IOException {
		final ContinuedGame game = new ContinuedGame(story, mode);
		final Turns turns;
		try {
			game.localValue = 1000;
			turns = new Turns(game, recorded, new ReplayPlayback(recorded.replay, null, game.viewer(), skipTo));
			game.frames.start(turns);
			game.start();
			for (int frame = 0; !turns.playback.isEnded() && (turns.differentStep < 0); frame++) {
				game.frames.frame(frameTimes[frame % frameTimes.length]);
				if ((frame % STEPS_FINISHED) == (STEPS_FINISHED - 1)) {
					game.frames.finishSteps();
				}
				if (frame > MOST_FRAMES) {
					return "stopped at step " + game.game.getGameTurnTick();
				}
			}
			for (int frame = 0; turns.playback.isEnded() && (frame < 5); frame++) {
				game.frames.frame(0.2f);
			}
			assertTrue(turns.lastStep <= recorded.replay.getLastTick(), "steps after the end");
		}
		finally {
			game.close();
			game.viewer().setReplaySession(null);
		}
		if (turns.differentStep >= 0) {
			return "other from step " + turns.differentStep + difference(story, turns);
		}
		if (!game.said.equals(recorded.said)) {
			return "what the script saw" + ContinuedGame.rowDifference(recorded.said, game.said);
		}
		final CReplayPlayer player = turns.playback.getPlayer();
		assertEquals(recorded.replay.getCommands().size(), player.getCommandsApplied());
		assertTrue(player.getChecksumsCompared() > 0);
		assertTrue(game.frames.interfaceWrites() > 0);
		return player.getDesyncTick() < 0 ? "" : player.report();
	}

	private static String difference(final ContinuedGame.Story story, final Turns turns)
			throws IOException {
		final ContinuedGame again = new ContinuedGame(story);
		again.playTo(turns.differentStep);
		final String text = ContinuedGame.rowDifference(again.rows(), turns.rows);
		again.close();
		return text;
	}

	private static void playsTheSame(final ContinuedGame.Story story, final int end) throws IOException {
		final Recorded recorded = record(story, end);
		assertEquals(end, recorded.replay.getLastTick());
		final StringBuilder report = new StringBuilder();
		add(report, "render thread, 144 frames a second", play(story, recorded, SimThreadMode.OFF, 0, FAST));
		add(report, "render thread, skipping ahead", play(story, recorded, SimThreadMode.OFF, (end * 2) / 3, SLOW));
		add(report, "own thread, uneven frames", play(story, recorded, SimThreadMode.ON, 0, UNEVEN));
		add(report, "own thread, skipping ahead", play(story, recorded, SimThreadMode.ON, end / 2, SLOW));
		assertEquals("", report.toString());
	}

	private static void add(final StringBuilder report, final String way, final String difference) {
		if (!difference.isEmpty()) {
			report.append(way).append(": ").append(difference).append('\n');
		}
	}

	@Test
	void fight() throws IOException {
		playsTheSame(new ContinuedGameTest.Fight(), 120);
	}

	@Test
	void harvest() throws IOException {
		playsTheSame(new ContinuedGameTest.Harvest(), 200);
	}

	@Test
	void town() throws IOException {
		playsTheSame(new ContinuedGameTest.Town(), 200);
	}

	@Test
	void walks() throws IOException {
		playsTheSame(new ContinuedGameTest.Walks(), 120);
	}

	@Test
	void creeps() throws IOException {
		playsTheSame(new ContinuedGameTest.Creeps(), 200);
	}

	@Test
	void carriers() throws IOException {
		playsTheSame(new ContinuedGameTest.Carriers(), 150);
	}

	@Test
	void spells() throws IOException {
		playsTheSame(new ContinuedGameTest.Spells(), 120);
	}

	@Test
	void items() throws IOException {
		playsTheSame(new ContinuedGameTest.Items(), 120);
	}

	@Test
	void computerPlayer() throws IOException {
		playsTheSame(new ContinuedGameTest.Computer(), 300);
	}

	@Test
	void computerPlayerAtAShore() throws IOException {
		playsTheSame(new ContinuedGameTest.Shore(), 80);
	}

	@Test
	void scripts() throws IOException {
		playsTheSame(new ContinuedGameTest.Scripts(), 150);
	}

	@Test
	void dialogsAndSounds() throws IOException {
		playsTheSame(new ContinuedGameTest.DialogsAndSounds(), 60);
	}

	/** What players do beside ordering units, and a value of the player's own program. */
	private static class Commands extends ContinuedGameTest.Scripted {
		Commands() {
			super("type playerevent extends eventid", "native LocalValue takes nothing returns real",
					"native ConvertPlayerEvent takes integer i returns playerevent",
					"native TriggerRegisterPlayerChatEvent takes trigger t, player p, string s, boolean exact returns event",
					"native GetEventPlayerChatString takes nothing returns string",
					"native GetPlayerId takes player p returns integer",
					"native GetTriggerPlayer takes nothing returns player",
					"native TriggerRegisterPlayerEvent takes trigger t, player p, playerevent e returns event",
					"function Chat takes nothing returns nothing",
					"call Say(I2S(GetPlayerId(GetTriggerPlayer())) + GetEventPlayerChatString())",
					"call TriggerSleepAction(0.2)", "call Say(\"later \" + R2S(LocalValue()))", "endfunction",
					"function Pressed takes nothing returns nothing", "call Say(\"arrow\")", "endfunction",
					"function Look takes nothing returns nothing", "call Say(R2S(LocalValue()))", "endfunction",
					"function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
					"call HearAllUnits()", "call TriggerRegisterPlayerChatEvent(t, Player(0), \"-go\", false)",
					"call TriggerRegisterPlayerChatEvent(t, Player(1), \"\", false)",
					"call TriggerAddAction(t, function Chat)", "set t = CreateTrigger()",
					"call TriggerRegisterPlayerEvent(t, Player(0), ConvertPlayerEvent(261))",
					"call TriggerAddAction(t, function Pressed)",
					"call TimerStart(CreateTimer(), 0.5, true, function Look)", "endfunction");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.game.getPlayer(0).setGold(500);
				for (int i = 0; i < 6; i++) {
					game.place("x001", i / 3, 700 + (i * 60), 900);
				}
			}
			if (step == 5) {
				final int[] mine = { game.unit("x001", 0, 0).getHandleId(), game.unit("x001", 0, 1).getHandleId() };
				game.command(0, player -> player.selectUnits(new int[0], mine));
				game.command(0, player -> player.chatMessage(0, 0, "-go now"));
				game.command(1, player -> player.chatMessage(0, 0, "hello"));
				game.command(0, player -> player.issueGuiPlayerEvent(261));
			}
			if (step == 12) {
				game.command(0, player -> player.setAlliance(1, CAllianceType.PASSIVE.ordinal(), true));
				game.command(1, player -> player.setAlliance(0, CAllianceType.PASSIVE.ordinal(), true));
				game.command(0, player -> player.setAlliance(1, CAllianceType.SHARED_CONTROL.ordinal(), true));
				game.command(0, player -> player.transferResources(1, 120, 0));
				game.command(0, player -> player.setAlliedVictory(true));
			}
			if (step == 20) {
				game.order(game.unit("x001", 0, 0), "CAbilityMove", OrderIds.move, 1500, 1500, false);
				game.order(game.unit("x001", 0, 0), "CAbilityMove", OrderIds.patrol, 900, 1800, true);
				final int shared = game.unit("x001", 0, 2).getHandleId();
				game.command(1, player -> player.issueImmediateOrder(shared, 0, OrderIds.holdposition, false));
			}
			if (step == 40) {
				final int walker = game.unit("x001", 0, 0).getHandleId();
				game.command(0, player -> player.issueImmediateOrder(walker, 0, OrderIds.stop, false));
				game.command(1, player -> player.minimapSignal(100, 100));
			}
		}
	}

	@Test
	void commandsOfPlayers() throws IOException {
		playsTheSame(new Commands(), 80);
	}

	@Test
	void waitsInsideCalls() throws IOException {
		playsTheSame(new ContinuedGameTest.NestedWaits(), 200);
	}

	/** Effects and texts a script makes, which the render side shows at its own time, and the numbers of their handles. */
	private static class Shown extends ContinuedGameTest.Scripted {
		Shown() {
			super("type effect extends agent", "type texttag extends handle",
					"native AddSpecialEffect takes string s, real x, real y returns effect",
					"native DestroyEffect takes effect e returns nothing", "native CreateTextTag takes nothing returns texttag",
					"native DestroyTextTag takes texttag t returns nothing",
					"native SetTextTagText takes texttag t, string s, real height returns nothing",
					"native SetTextTagPos takes texttag t, real x, real y, real height returns nothing",
					"native SetTextTagPermanent takes texttag t, boolean flag returns nothing",
					"native SetTextTagLifespan takes texttag t, real lifespan returns nothing", "globals",
					"effect array effects", "integer count = 0", "endglobals",
					"function Show takes nothing returns nothing", "local texttag t = CreateTextTag()",
					"set effects[count] = AddSpecialEffect(\"a.mdx\", 500, 500 + count)",
					"call Say(\"effect \" + I2S(GetHandleId(effects[count])) + \" text \" + I2S(GetHandleId(t)))",
					"call SetTextTagText(t, \"text\", 0.02)", "call SetTextTagPos(t, 500, 500, 0)",
					"call SetTextTagPermanent(t, false)", "call SetTextTagLifespan(t, 0.33 * (count - count / 5 * 5))",
					"if count > 3 then", "call DestroyEffect(effects[count - 3])", "set effects[count - 3] = null", "endif",
					"set count = count + 1", "if count == 7 then", "call DestroyTextTag(t)", "endif", "set t = null",
					"endfunction", "function main takes nothing returns nothing",
					"call TimerStart(CreateTimer(), 0.15, true, function Show)", "endfunction");
		}
	}

	@Test
	void effectsAndTexts() throws IOException {
		playsTheSame(new Shown(), 120);
	}

	@Test
	void lightningsOfAScript() throws IOException {
		playsTheSame(new ContinuedGameTest.Lightnings(), 120);
	}

	/** Every value a script can read that is this player's machine's own. */
	private static final class OwnMachine extends ContinuedGameTest.Scripted {
		OwnMachine() {
			super("type oskeytype extends handle", "type mousebuttontype extends handle",
					"type camerafield extends handle", "native ConvertOsKeyType takes integer i returns oskeytype",
					"native ConvertMouseButtonType takes integer i returns mousebuttontype",
					"native BlzIsKeyPressed takes oskeytype k returns boolean",
					"native BlzIsMetaKeyPressed takes integer m returns boolean",
					"native BlzIsMouseButtonPressed takes mousebuttontype b returns boolean",
					"native BlzGetMouseScreenPosX takes nothing returns integer",
					"native BlzGetMouseScreenPosY takes nothing returns integer",
					"native BlzGetLocalClientWidth takes nothing returns integer",
					"native BlzGetLocalClientHeight takes nothing returns integer",
					"native BlzIsLocalClientActive takes nothing returns boolean",
					"native BlzFrameToPixelX takes real x returns integer",
					"native JNGetLocalUnixTime takes nothing returns integer",
					"native JNGetLocalDateTime takes nothing returns string",
					"native DzGetWindowWidth takes nothing returns integer", "globals", "integer seen = 0", "endglobals",
					"function B takes boolean b returns string", "if b then", "return \"1\"", "endif", "return \"0\"",
					"endfunction", "function Look takes nothing returns nothing",
					"call Say(B(BlzIsKeyPressed(ConvertOsKeyType(65))) + B(BlzIsMetaKeyPressed(1)) + B(BlzIsMouseButtonPressed(ConvertMouseButtonType(1))) + B(BlzIsLocalClientActive()))",
					"call Say(I2S(BlzGetMouseScreenPosX()) + \" \" + I2S(BlzGetMouseScreenPosY()))",
					"call Say(I2S(BlzGetLocalClientWidth()) + \" \" + I2S(BlzGetLocalClientHeight()) + \" \" + I2S(DzGetWindowWidth()))",
					"call Say(I2S(BlzFrameToPixelX(0.4)) + \" \" + I2S(JNGetLocalUnixTime()) + \" \" + JNGetLocalDateTime())",
					"endfunction", "function main takes nothing returns nothing",
					"call TimerStart(CreateTimer(), 0.25, true, function Look)", "endfunction");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			game.viewer().onRenderThread(() -> game.viewer().scriptUiState
					.setClientActive(((step / 7) % 2) == (game.localValue > 0 ? 1 : 0)));
		}
	}

	@Test
	void whatTheMachineOfTheRecordingPlayerDid() throws Exception {
		final Input before = Gdx.input;
		final AtomicInteger asked = new AtomicInteger();
		Gdx.input = (Input) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Input.class },
				(proxy, method, args) -> {
					final int number = asked.incrementAndGet();
					if (method.getReturnType() == boolean.class) {
						return ((number * 7919) % 5) < 2;
					}
					return method.getReturnType() == int.class ? number : null;
				});
		try {
			playsTheSame(new OwnMachine(), 80);
		}
		finally {
			Gdx.input = before;
		}
	}

	/** Frames whose text and size the player changes. */
	private static final class OwnFrames extends ContinuedGameTest.OwnInterface {
		@Override
		String script() {
			return super.script().replace("call BlzFrameSetText(title, \"time \" + I2S(count))",
					"if BlzFrameIsVisible(title) then\ncall Say(\"open\")\nendif\ncall Say(R2S(BlzFrameGetWidth(title)))")
					.replace("native BlzFrameGetText ",
							"native BlzFrameGetWidth takes framehandle f returns real\nnative BlzFrameIsVisible takes framehandle f returns boolean\nnative BlzFrameGetText ");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			super.before(step, game);
			if (step > 1) {
				final StringFrame title = (StringFrame) game.global("title");
				game.viewer().onRenderThread(() -> {
					title.setText("typed " + (game.localValue > 0) + step, game.viewer().getGameUI(), new FitViewport(1600, 1200));
					title.setWidth(100 + game.localValue + step);
					title.setVisible(((step / 9) % 2) == (game.localValue > 0 ? 1 : 0));
				});
			}
		}
	}

	@Test
	void whatThePlayerDidWithTheFrames() throws IOException {
		playsTheSame(new OwnFrames(), 60);
	}

	/** Every command a player's program sends that no other story here has. */
	private static final class EveryCommand extends ContinuedGameTest.Scripted {
		private final ContinuedGameTest.Items items = new ContinuedGameTest.Items();

		EveryCommand() {
			super("type playerevent extends eventid", "type gameevent extends eventid",
					"type trackable extends agent", "type oskeytype extends handle",
					"native ConvertOsKeyType takes integer i returns oskeytype",
					"native ConvertPlayerEvent takes integer i returns playerevent",
					"native ConvertGameEvent takes integer i returns gameevent",
					"native TriggerRegisterPlayerEvent takes trigger t, player p, playerevent e returns event",
					"native TriggerRegisterGameEvent takes trigger t, gameevent e returns event",
					"native CreateTrackable takes string s, real x, real y, real f returns trackable",
					"native TriggerRegisterTrackableHitEvent takes trigger t, trackable x returns event",
					"native TriggerRegisterTrackableTrackEvent takes trigger t, trackable x returns event",
					"native BlzTriggerRegisterPlayerSyncEvent takes trigger t, player p, string s, boolean b returns event",
					"native BlzGetTriggerSyncData takes nothing returns string",
					"native BlzTriggerRegisterPlayerKeyEvent takes trigger t, player p, oskeytype k, integer m, boolean d returns event",
					"native GetTriggerPlayer takes nothing returns player", "native GetPlayerId takes player p returns integer",
					"native GetSaveBasicFilename takes nothing returns string", "globals", "trackable stone", "endglobals",
					"function Heard takes nothing returns nothing",
					"call Say(\"heard \" + I2S(GetHandleId(GetTriggerEventId())) + \" \" + BlzGetTriggerSyncData() + \" \" + GetSaveBasicFilename())",
					"if GetTriggerPlayer() != null then", "call Say(I2S(GetPlayerId(GetTriggerPlayer())))", "endif",
					"call TriggerSleepAction(0.4)", "call Say(\"after\")", "endfunction",
					"function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
					"call HearAllUnits()", "set stone = CreateTrackable(\"none.mdx\", 900, 900, 0)",
					"call TriggerRegisterTrackableHitEvent(t, stone)", "call TriggerRegisterTrackableTrackEvent(t, stone)",
					"call BlzTriggerRegisterPlayerSyncEvent(t, Player(1), \"own\", false)",
					"call BlzTriggerRegisterPlayerKeyEvent(t, Player(0), ConvertOsKeyType(65), 0, true)",
					"call TriggerRegisterPlayerEvent(t, Player(0), ConvertPlayerEvent(" + id(JassGameEventsWar3.EVENT_PLAYER_MOUSE_DOWN) + "))",
					"call TriggerRegisterPlayerEvent(t, Player(1), ConvertPlayerEvent(" + id(JassGameEventsWar3.EVENT_PLAYER_LEAVE) + "))",
					"call TriggerRegisterGameEvent(t, ConvertGameEvent(" + id(JassGameEventsWar3.EVENT_GAME_SAVE) + "))",
					"call TriggerAddAction(t, function Heard)", "endfunction");
		}

		private static int id(final JassGameEventsWar3 event) {
			return event.getEventId();
		}

		@Override
		String units() {
			return this.items.units();
		}

		@Override
		String items() {
			return this.items.items();
		}

		@Override
		String abilities() {
			return this.items.abilities();
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			this.items.before(step, game);
			if (step == 1) {
				for (int i = 0; i < 2; i++) {
					game.game.getPlayer(i).setController(CMapControl.USER);
					game.game.getPlayer(i).setSlotState(CPlayerSlotState.PLAYING);
				}
			}
			if (step == 4) {
				final CUnit one = game.unit("Xh01", 0, 0);
				final CUnit two = game.unit("Xh01", 0, 1);
				final int[] both = { one.getHandleId(), two.getHandleId() };
				final int[] with = { game.ability(one, "CAbilityMove"), game.ability(two, "CAbilityMove") };
				game.command(0, player -> player.issueGroupPointOrder(both, with, OrderIds.smart,
						new float[] { 1400, 1500 }, new float[] { 1200, 1250 }, true));
				game.command(0, player -> player.setGamePaused(true));
				game.command(0, player -> player.setGamePaused(false));
			}
			if (step == 10) {
				final int stone = ((CTrackable) game.global("stone")).getHandleId();
				game.command(0, player -> player.trackableEvent(stone, false));
				game.command(0, player -> player.trackableEvent(stone, true));
				game.command(0, player -> player.mouseEvent(id(JassGameEventsWar3.EVENT_PLAYER_MOUSE_DOWN), 10, 20, 1));
				game.command(0, player -> player.keyEvent(65, 0, true));
				game.command(1, player -> player.syncData("own", "from the other"));
				game.command(0, player -> player.saveGame("mine"));
				game.command(0, player -> player.fireGameEvent(id(JassGameEventsWar3.EVENT_GAME_SAVE)));
				game.command(0, player -> player.cheat("greedisgood 777"));
			}
			if (step == 60) {
				final CUnit one = game.unit("Xh01", 0, 0);
				final int bag = game.ability(one, "AInv");
				final int first = game.item(1).getHandleId();
				final int other = game.item(2).getHandleId();
				final int two = game.unit("Xh01", 0, 1).getHandleId();
				game.command(0, player -> player.issueDropItemAtPointOrder(one.getHandleId(), bag, OrderIds.dropitem,
						first, 1300, 1100, false));
				game.command(0, player -> player.issueDropItemAtTargetOrder(one.getHandleId(), bag, OrderIds.dropitem,
						other, two, true));
				game.command(0, player -> player.issueTargetOrder(two, 0, OrderIds.smart, one.getHandleId(), true));
			}
			if (step == 100) {
				game.command(0, player -> player.cheat("whosyourdaddy"));
				game.command(1, CPlayerUnitOrderListener::leaveGame);
			}
		}
	}

	@Test
	void everyCommandOfAPlayer() throws IOException {
		playsTheSame(new EveryCommand(), 140);
	}

	@Test
	void gamesSavedWhileTheyWereRecorded() throws IOException {
		assertEquals("", play(new EveryCommand(), record(new EveryCommand(), 140, 9), SimThreadMode.ON, 0, UNEVEN));
		assertEquals("", play(new ContinuedGameTest.Fight(), record(new ContinuedGameTest.Fight(), 120, 7),
				SimThreadMode.OFF, 0, FAST));
	}

	@Test
	void pausedAndAtEverySpeed() throws IOException {
		final ContinuedGame.Story story = new EveryCommand();
		final Recorded recorded = record(story, 140);
		for (final SimThreadMode mode : new SimThreadMode[] { SimThreadMode.OFF, SimThreadMode.ON }) {
			final ContinuedGame game = new ContinuedGame(story, mode);
			try {
				game.localValue = 1000;
				final Turns turns = new Turns(game, recorded,
						new ReplayPlayback(recorded.replay, null, game.viewer(), 0));
				game.frames.start(turns);
				game.start();
				final float[] speeds = { 0.5f, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16 };
				for (int frame = 0; !turns.playback.isEnded() && (frame < MOST_FRAMES); frame++) {
					game.viewer().setReplaySpeed(speeds[(frame / 3) % speeds.length]);
					if ((frame % STEPS_FINISHED) == (STEPS_FINISHED / 2)) {
						// between two pauses, which drop the steps not yet begun
						game.frames.finishSteps();
					}
					if ((frame % STEPS_FINISHED) == (STEPS_FINISHED - 1)) {
						game.viewer().setGamePaused(War3MapViewer.PauseSource.REPLAY, true);
						game.frames.frame(0.016f);
						game.frames.frame(0.016f);
						// the step under way when the pause came
						game.frames.finishSteps();
						final int step = turns.lastStep;
						for (int i = 0; i < 10; i++) {
							game.frames.frame(0.1f);
						}
						game.frames.finishSteps();
						assertEquals(step, turns.lastStep, "a step while paused");
						game.viewer().setGamePaused(War3MapViewer.PauseSource.REPLAY, false);
					}
					game.frames.frame(0.016f);
				}
				assertTrue(turns.playback.isEnded());
				assertEquals(-1, turns.differentStep);
				assertEquals(-1, turns.playback.getPlayer().getDesyncTick());
				assertEquals(recorded.said, game.said);
			}
			finally {
				game.close();
				game.viewer().setReplaySession(null);
			}
		}
	}

	/** Keeps a count in a game cache from one game to the next. */
	private static final class CountedGames extends ContinuedGameTest.Scripted {
		CountedGames() {
			super("type gamecache extends agent", "native InitGameCache takes string s returns gamecache",
					"native SaveGameCache takes gamecache c returns boolean",
					"native StoreInteger takes gamecache c, string m, string k, integer v returns nothing",
					"native GetStoredInteger takes gamecache c, string m, string k returns integer",
					"function Count takes nothing returns nothing", "local gamecache c = InitGameCache(\"count.w3v\")",
					"call Say(I2S(GetStoredInteger(c, \"games\", \"n\")))",
					"call StoreInteger(c, \"games\", \"n\", GetStoredInteger(c, \"games\", \"n\") + 1)",
					"call SaveGameCache(c)", "endfunction", "function main takes nothing returns nothing",
					"call TimerStart(CreateTimer(), 0.5, true, function Count)", "endfunction");
		}
	}

	@Test
	void gamesAndReplaysInOneSessionLeaveNothingToEachOther(@TempDir final Path dir) throws IOException {
		final File rootBefore = StorageRoot.root();
		final Files filesBefore = Gdx.files;
		Gdx.files = (Files) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Files.class },
				(proxy, method, args) -> new FileHandle((String) args[0]));
		StorageRoot.set(dir.toFile());
		CGameCache.dropUnsaved();
		try {
			final ContinuedGame.Story story = new CountedGames();
			final Recorded first = record(story, 45);
			assertEquals(Arrays.asList("10: 0", "20: 1", "30: 2", "40: 3"), first.said);
			CGameCache.dropUnsaved();
			assertEquals("", play(story, first, SimThreadMode.OFF, 0, FAST));
			leaveInTheMiddle(story, first, 25);
			assertEquals("", play(story, first, SimThreadMode.ON, 0, UNEVEN));
			assertEquals("", play(story, first, SimThreadMode.ON, 30, SLOW));
			final Recorded second = record(story, 35);
			assertEquals(Arrays.asList("10: 4", "20: 5", "30: 6"), second.said);
			CGameCache.dropUnsaved();
			assertEquals("", play(story, first, SimThreadMode.OFF, 0, SLOW));
			assertEquals("", play(story, second, SimThreadMode.OFF, 0, SLOW));
		}
		finally {
			CGameCache.dropUnsaved();
			// they are written beside the games, into the folder that is deleted now
			CSaveStorage.finishSmallWrites();
			StorageRoot.set(rootBefore);
			Gdx.files = filesBefore;
		}
	}

	private static void leaveInTheMiddle(final ContinuedGame.Story story, final Recorded recorded, final int step)
			throws IOException {
		final ContinuedGame game = new ContinuedGame(story, SimThreadMode.ON);
		try {
			final Turns turns = new Turns(game, recorded, new ReplayPlayback(recorded.replay, null, game.viewer(), 0));
			game.frames.start(turns);
			game.start();
			while (turns.lastStep < step) {
				game.frames.frame(0.05f);
			}
		}
		finally {
			game.close();
			game.viewer().setReplaySession(null);
		}
	}
}
