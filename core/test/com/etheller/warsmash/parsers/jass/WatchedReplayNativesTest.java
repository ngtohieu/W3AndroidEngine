package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.launcher.StorageRoot;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayPlayback;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayRecording;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCampaignProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameExit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayRecorder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;

/**
 * A game whose script reads and changes the files of its player, played with a recording and watched by a player with
 * files of another content: the script sees what it saw, and the files of who watches stay as they are.
 */
class WatchedReplayNativesTest {
	@TempDir
	Path temp;
	private File rootBefore;
	private com.badlogic.gdx.Files filesBefore;

	@BeforeEach
	void ownStorage() {
		this.rootBefore = StorageRoot.root();
		this.filesBefore = Gdx.files;
		Gdx.files = (com.badlogic.gdx.Files) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { com.badlogic.gdx.Files.class },
				(proxy, method, args) -> new FileHandle((String) args[0]));
	}

	@AfterEach
	void restoreStorage() throws ReflectiveOperationException {
		StorageRoot.set(this.rootBefore);
		Gdx.files = this.filesBefore;
		readProgressAnew();
	}

	private static void readProgressAnew() throws ReflectiveOperationException {
		final Method forget = CCampaignProgress.class.getDeclaredMethod("forgetLoaded");
		forget.setAccessible(true);
		forget.invoke(null);
	}

	private void write(final String player, final String name, final String text) throws IOException {
		final Path file = this.temp.resolve(player).resolve(name);
		Files.createDirectories(file.getParent());
		Files.write(file, text.getBytes(StandardCharsets.UTF_8));
	}

	private static String codes(final String code) {
		return "native Say takes string what returns nothing\nfunction PreloadFiles takes nothing returns nothing\n"
				+ "call Say(\"" + code + "\")\nendfunction\n";
	}

	private Map<String, String> filesOf(final String player) throws IOException {
		CSaveStorage.finishSmallWrites();
		final Map<String, String> files = new TreeMap<>();
		CSaveStorage.finishBackgroundWrites();
		try (Stream<Path> all = Files.walk(this.temp.resolve(player))) {
			for (final Object file : all.filter(Files::isRegularFile).toArray()) {
				files.put(file.toString(), new String(Files.readAllBytes((Path) file), StandardCharsets.ISO_8859_1));
			}
		}
		return files;
	}

	private static NativeTestWorld world(final Object session) throws Exception {
		final NativeTestWorld world = new NativeTestWorld(true);
		TestObjects.set(world.viewer, "gameExit", new CGameExit());
		TestObjects.set(world.viewer, "exitAfterCinematic",
				TestObjects.allocate(Class.forName("com.etheller.warsmash.viewer5.handlers.w3x.ExitHold")));
		TestObjects.set(world.viewer, "pendingSaves", new ConcurrentLinkedQueue<>());
		TestObjects.set(world.viewer, "loadedScripts", new ArrayList<>());
		TestObjects.set(world.viewer, "replaySession", session);
		return world;
	}

	private static String call(final NativeTestWorld world, final String name, final Object... arguments) {
		final List<JassValue> values = new ArrayList<>();
		for (final Object argument : arguments) {
			values.add(StagedNatives.value(argument));
		}
		return name + " " + world.program.getJassNativeManager().getUndeclaredNative(name).call(values,
				world.program.getGlobalScope(), TriggerExecutionScope.EMPTY);
	}

	/** What the script sees of the player's files, which it changes too. */
	private static List<String> script(final NativeTestWorld world) {
		final List<String> seen = new ArrayList<>();
		world.program.getJassNativeManager().createNative("Say", (arguments, globalScope, triggerScope) -> {
			seen.add(arguments.get(0).visit(StringJassValueVisitor.getInstance()));
			return null;
		});
		call(world, "Preloader", "codes.txt");
		call(world, "Preloader", "none.txt");
		seen.add(call(world, "SaveGameExists", "Zone\\One"));
		seen.add(call(world, "SaveGameExists", "Zone\\Two"));
		seen.add(call(world, "CopySaveGame", "Zone\\One", "Copied\\One"));
		seen.add(call(world, "RenameSaveDirectory", "Copied", "Renamed"));
		seen.add(call(world, "RemoveSaveDirectory", "Zone"));
		seen.add(call(world, "SaveGameExists", "Renamed\\One"));
		call(world, "PreloadGenStart");
		call(world, "Preload", "new code");
		call(world, "PreloadGenEnd", "codes.txt");
		call(world, "SetMissionAvailable", 1, 2, true);
		call(world, "SetTutorialCleared", true);
		call(world, "SetDefaultDifficulty", CMapDifficulty.HARD);
		return seen;
	}

	private static CReplay replayOf(final ByteArrayOutputStream bytes) throws IOException {
		return CReplay.read(new ByteArrayInputStream(bytes.toByteArray()));
	}

	/** Measured on 1.29: a quote stays, a backslash is doubled, and then the line ends at 259 characters or a pair on it. */
	@Test
	void aPreloadLineIsCutAsItIsWritten() throws Exception {
		final String[][] lines = { { "x".repeat(300), "x".repeat(259) }, { "a\"b\\c", "a\"b\\\\c" },
				{ "\\".repeat(200), "\\".repeat(260) }, { "x" + "\\".repeat(200), "x" + "\\".repeat(258) },
				{ "x".repeat(258) + "\\y", "x".repeat(258) + "\\\\" } };
		StorageRoot.set(this.temp.resolve("player").toFile());
		final NativeTestWorld world = world(null);
		call(world, "PreloadGenStart");
		for (final String[] line : lines) {
			call(world, "Preload", line[0]);
		}
		call(world, "PreloadGenEnd", "cut.txt");
		CSaveStorage.finishSmallWrites();
		final List<String> written = new ArrayList<>();
		for (final String line : filesOf("player").values().iterator().next().split("\r?\n")) {
			if (line.startsWith("\tcall Preload( ")) {
				written.add(line.substring("\tcall Preload( \"".length(), line.length() - "\" )".length()));
			}
		}
		assertEquals(List.of(lines[0][1], lines[1][1], lines[2][1], lines[3][1], lines[4][1]), written);
	}

	@Test
	void watchingAGameSeesTheFilesOfItsPlayerAndChangesNone() throws Exception {
		write("player", "CustomMapData/codes.txt", codes("mine"));
		write("player", "Save/Player/Zone/One.w3z", "a save");
		write("watcher", "CustomMapData/codes.txt", codes("other"));
		write("watcher", "Save/Player/Zone/Two.w3z", "another save");
		write("watcher", "Save/Player/Copied/One.w3z", "kept");

		StorageRoot.set(this.temp.resolve("player").toFile());
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final ReplayRecording recording = TestObjects.allocate(ReplayRecording.class);
		final NativeTestWorld played = world(recording);
		final CReplayRecorder recorder = new CReplayRecorder(played.game, new CReplayWriter(bytes,
				new CReplayHeader("test", "abc1234", false, "Maps/Test.w3x", 1, 1, 1, 1L, 7, 0, 1f, CMapDifficulty.NORMAL,
						16, Collections.emptyList(), null)),
				SimulationChecksum.sliced(16));
		TestObjects.set(recording, "recorder", recorder);
		final Map<String, String> before = filesOf("player");
		final List<String> seen = script(played);
		assertEquals("mine", seen.get(0));
		assertFalse(filesOf("player").equals(before));
		recorder.finish();

		StorageRoot.set(this.temp.resolve("watcher").toFile());
		readProgressAnew();
		final Map<String, String> kept = filesOf("watcher");
		final ReplayPlayback playback = TestObjects.allocate(ReplayPlayback.class);
		final NativeTestWorld watched = world(playback);
		TestObjects.set(playback, "player",
				new CReplayPlayer(replayOf(bytes), watched.game, SimulationChecksum.sliced(16)));
		assertEquals(seen, script(watched));
		assertEquals(kept, filesOf("watcher"));
	}

	@Test
	void aWatchedGameLeadsToNoOther() throws Exception {
		for (final boolean watched : new boolean[] { false, true }) {
			for (final String leave : new String[] { "ChangeLevel", "RestartGame", "ReloadGame", "LoadGame" }) {
				final NativeTestWorld world = world(watched ? TestObjects.allocate(ReplayPlayback.class) : null);
				TestObjects.set(world.viewer, "mapFileName", "Maps/This.w3x");
				if (leave.equals("ChangeLevel")) {
					call(world, leave, "Maps/Next.w3x", false);
				}
				else if (leave.equals("LoadGame")) {
					call(world, leave, "Save", false);
					assertEquals(watched, TestObjects.get(world.viewer, "pendingLoad") == null);
					continue;
				}
				else {
					call(world, leave, false);
				}
				call(world, "ForceCampaignSelectScreen");
				final CGameExit exit = world.viewer.getGameExit();
				assertEquals(!watched, exit.hasNextLevel(), leave);
				assertEquals(!watched, exit.isCampaignSelectScreenForced(), leave);
			}
		}
	}

	@Test
	void aWatchedGameLeavesTheScreenOfItsWatcherAlone() throws Exception {
		for (final boolean watched : new boolean[] { false, true }) {
			final NativeTestWorld world = world(watched ? TestObjects.allocate(ReplayPlayback.class) : null);
			final Object[][] calls = { { "DisplayLoadDialog" }, { "ForceUICancel" }, { "ForceUIKey", "F" },
					{ "BlzSetMousePos", 3, 4 } };
			for (final Object[] call : calls) {
				world.renderEvents = 0;
				call(world, (String) call[0], Arrays.copyOfRange(call, 1, call.length));
				world.viewer.scriptUiState.flushFrames();
				assertEquals(watched ? 0 : 1, world.renderEvents, (String) call[0]);
			}
		}
	}
}
