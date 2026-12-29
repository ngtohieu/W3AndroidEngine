package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.lan.LockstepTurnManager;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayPlayback;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayRecording;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplaySession;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayRecorder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.SimSound;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.SoundLabelInfo;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** How long a script's voice is waited for when its file is longer than the script says, as in another language. */
class SoundScriptDurationTest {
	private static final float EPSILON = 0.0001f;

	private static CPlayerJass player(final CMapControl controller, final CPlayerSlotState slot) {
		return (CPlayerJass) Proxy.newProxyInstance(CPlayerJass.class.getClassLoader(),
				new Class<?>[] { CPlayerJass.class }, (proxy, method, args) -> {
					switch (method.getName()) {
					case "getController":
						return controller;
					case "getSlotState":
						return slot;
					default:
						throw new IllegalStateException(method.getName());
					}
				});
	}

	private static SimSound voice(final float fileSeconds) {
		return new SimSound(SimSound.Kind.FILE, "voice.mp3", false, false, false, 0, 0, "", null, null, fileSeconds);
	}

	/** What the script reads back after it gave the voice a length. */
	private static float lengthAfterScript(final int humans, final float fileSeconds, final int givenMillis) {
		return lengthAfterScript(humans, fileSeconds, givenMillis, null);
	}

	private static float lengthAfterScript(final int humans, final float fileSeconds, final int givenMillis,
			final War3MapViewer viewer) {
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			player.setController(i < humans ? CMapControl.USER : CMapControl.COMPUTER);
			player.setSlotState(CPlayerSlotState.PLAYING);
			players.add(player);
		}
		TestObjects.set(simulation, "players", players);
		final JassProgram program = new JassProgram();
		final GlobalScope globals = program.getGlobalScope();
		final CommonEnvironment environment = TestObjects.allocate(CommonEnvironment.class);
		TestObjects.set(environment, "jassProgramVisitor", program);
		TestObjects.set(environment, "simulation", simulation);
		TestObjects.set(environment, "war3MapViewer", viewer);
		globals.loadTypeDefinition("sound", "handle");
		new SoundNatives(environment).register();
		final SimSound sound = voice(fileSeconds);
		sound.setVoice(voice(fileSeconds));
		final HandleJassType type = globals.getHandleType("sound");
		final JassFunction setDuration = program.getJassNativeManager().getUndeclaredNative("SetSoundDuration");
		setDuration.call(Arrays.asList(new HandleJassValue(type, sound), IntegerJassValue.of(givenMillis)), globals,
				TriggerExecutionScope.EMPTY);
		return sound.getDuration();
	}

	@Test
	void onePersonHearsALongerVoiceToItsEnd() {
		assertEquals(7.628f, lengthAfterScript(1, 7.628f, 6034), EPSILON);
	}

	@Test
	void aShorterOrUnknownFileKeepsTheScriptsLength() {
		assertEquals(4.310f, lengthAfterScript(1, 4.284f, 4310), EPSILON);
		assertEquals(6.034f, lengthAfterScript(1, 0f, 6034), EPSILON);
	}

	@Test
	void severalPeopleWaitForWhatTheScriptSays() {
		assertEquals(6.034f, lengthAfterScript(2, 7.628f, 6034), EPSILON);
	}

	/** Somebody who watches the game holds no slot, and may have the files of another language. */
	@Test
	void aNetworkGameWaitsForWhatTheScriptSaysWithOnePlayerToo() {
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "gameTurnManager", TestObjects.allocate(LockstepTurnManager.class));
		assertEquals(6.034f, lengthAfterScript(1, 7.628f, 6034, viewer), EPSILON);
	}

	/** The replay may be watched in another language than the game was played in. */
	@Test
	void aReplayWaitsForTheFileOfTheRecordedGame() {
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		final List<Float> recorded = new ArrayList<>();
		TestObjects.set(viewer, "replaySession", session(value -> {
			recorded.add(value);
			return value;
		}));
		assertEquals(7.628f, lengthAfterScript(1, 7.628f, 6034, viewer), EPSILON);
		TestObjects.set(viewer, "replaySession", session(value -> recorded.remove(0)));
		assertEquals(7.628f, lengthAfterScript(1, 5f, 6034, viewer), EPSILON);
		assertTrue(recorded.isEmpty());
	}

	private static ReplaySession session(final UnaryOperator<Float> localValue) {
		return (ReplaySession) Proxy.newProxyInstance(ReplaySession.class.getClassLoader(),
				new Class<?>[] { ReplaySession.class }, (proxy, method, args) -> {
					if (method.getName().equals("localValue")) {
						return localValue.apply((Float) args[0]);
					}
					throw new IllegalStateException(method.getName());
				});
	}

	@Test
	void whoCountsAsAPerson() {
		final CPlayerJass human = player(CMapControl.USER, CPlayerSlotState.PLAYING);
		final CPlayerJass gone = player(CMapControl.USER, CPlayerSlotState.LEFT);
		final CPlayerJass openSlot = player(CMapControl.USER, CPlayerSlotState.EMPTY);
		final CPlayerJass computer = player(CMapControl.COMPUTER, CPlayerSlotState.PLAYING);
		assertTrue(SoundNatives.hasOneHuman(Arrays.asList(human, openSlot, computer)));
		assertTrue(SoundNatives.hasOneHuman(Arrays.asList(computer)));
		assertFalse(SoundNatives.hasOneHuman(Arrays.asList(human, human)));
		assertFalse(SoundNatives.hasOneHuman(Arrays.asList(human, gone)));
	}

	/** What the script reads of three sounds, on a machine whose files are this long, in a game with this replay. */
	private static List<Object> lengthsHeard(final ReplaySession replay, final CSimulationUser user, final float fileSeconds)
			throws Exception {
		final NativeTestWorld world = new NativeTestWorld(true);
		TestObjects.set(world.viewer, "replaySession", replay);
		user.use(world.game);
		final UnitSound.ScriptFile file = TestObjects.allocate(UnitSound.ScriptFile.class);
		TestObjects.set(file, "duration", fileSeconds);
		final Map<String, UnitSound.ScriptFile> files = new HashMap<>();
		files.put("voice.mp3", file);
		TestObjects.set(world.viewer, "scriptSoundFiles", files);
		final Map<String, SoundLabelInfo> labels = new HashMap<>();
		labels.put("Voice", new SoundLabelInfo(new float[] { fileSeconds, fileSeconds + 1 }));
		TestObjects.set(world.viewer, "soundLabelInfos", labels);
		int humans = 0;
		for (final CPlayer player : world.game.getPlayers()) {
			player.setController(humans++ == 0 ? CMapControl.USER : CMapControl.COMPUTER);
		}
		final List<Object> heard = new ArrayList<>();
		heard.add(length(call(world, "GetSoundFileDuration", "voice.mp3")));
		final JassValue given = call(world, "CreateSound", "voice.mp3", false, false, false, 10, 10, "");
		heard.add(length(call(world, "GetSoundDuration", given)));
		call(world, "SetSoundDuration", given, 6034);
		heard.add(length(call(world, "GetSoundDuration", given)));
		final JassValue labelled = call(world, "CreateSoundFromLabel", "Voice", false, false, false, 10, 10);
		heard.add(length(call(world, "GetSoundDuration", labelled)));
		call(world, "StartSound", labelled);
		heard.add(length(call(world, "GetSoundDuration", labelled)));
		return heard;
	}

	private interface CSimulationUser {
		void use(CSimulation game) throws Exception;
	}

	private static int length(final JassValue value) {
		return value.visit(IntegerJassValueVisitor.getInstance());
	}

	private static JassValue call(final NativeTestWorld world, final String name, final Object... arguments) {
		final List<JassValue> values = new ArrayList<>();
		for (final Object argument : arguments) {
			values.add(argument instanceof JassValue ? (JassValue) argument : StagedNatives.value(argument));
		}
		return world.program.getJassNativeManager().getUndeclaredNative(name).call(values,
				world.program.getGlobalScope(), TriggerExecutionScope.EMPTY);
	}

	/** Scripts wait by these lengths, and who watches a replay may have the voices in another language. */
	@Test
	void aReplayWaitsAsLongAsTheGameDid() throws Exception {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final ReplayRecording recording = TestObjects.allocate(ReplayRecording.class);
		final CReplayRecorder[] recorder = new CReplayRecorder[1];
		final List<Object> played = lengthsHeard(recording, game -> {
			recorder[0] = new CReplayRecorder(game,
					new CReplayWriter(bytes,
							new CReplayHeader("test", "abc1234", false, "Maps/Test.w3x", 1, 1, 1, 1L, 7, 0, 1f,
									CMapDifficulty.NORMAL, 16, Collections.emptyList(), null)),
					SimulationChecksum.sliced(16));
			TestObjects.set(recording, "recorder", recorder[0]);
		}, 7.628f);
		assertEquals(Arrays.asList(7628, 7628, 7628, 7628), played.subList(0, 4));
		recorder[0].finish();
		final ReplayPlayback playback = TestObjects.allocate(ReplayPlayback.class);
		final CReplay replay = CReplay.read(new ByteArrayInputStream(bytes.toByteArray()));
		TestObjects.set(playback, "replay", replay);
		assertEquals(played, lengthsHeard(playback, game -> TestObjects.set(playback, "player",
				new CReplayPlayer(replay, game, SimulationChecksum.sliced(16))), 9.5f));
	}
}
