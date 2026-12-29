package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.CRC32;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.BuildInfo;
import com.etheller.warsmash.testing.Waiting;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;

/** A replay of another simulation version is listed as not supported and is never played, not even tried anyway. */
class ReplayCompatibilityTest {
	@TempDir
	File temp;

	private void write(final String name, final int simulationVersion) throws IOException {
		final File folder = new File(this.temp, GameReplays.FOLDER);
		folder.mkdirs();
		final CReplayHeader header = new CReplayHeader("0.5.67", "abc1234", true, "Maps\\Gone.w3x", 0, 1, 0, 1L, 7,
				0, 1.0f, CMapDifficulty.NORMAL, GameReplays.CHECKSUM_INTERVAL, Collections.emptyList(), null, 0, false,
				simulationVersion);
		try (FileOutputStream out = new FileOutputStream(new File(folder, name + GameReplays.EXTENSION))) {
			new CReplayWriter(out, header).close();
		}
	}

	private List<GameCatalog.ReplayEntry> replays() throws Exception {
		final File data = new File(this.temp, "data");
		data.mkdirs();
		final DataTable ini = new DataTable(StringBundle.EMPTY);
		ini.readTXT(new ByteArrayInputStream(("[DataSources]\nType00=Folder\nPath00=" + data.getPath() + "\n")
				.getBytes(StandardCharsets.UTF_8)), true);
		final GameCatalog catalog = new GameCatalog(ini, GameCatalog.dataKey(ini), new File(this.temp, "Save"),
				() -> "Player", new File(this.temp, "maps.txt"), Runnable::run, new FolderDataSource(data.toPath()));
		try {
			final AtomicReference<List<GameCatalog.ReplayEntry>> answer = new AtomicReference<>();
			catalog.replays(answer::set);
			Waiting.until(() -> answer.get() != null);
			assertNotNull(answer.get());
			return answer.get();
		}
		finally {
			catalog.close();
		}
	}

	@Test
	void aReplayOfAnotherSimulationVersionIsListedAsNotSupported() throws Exception {
		write("Old", CReplayHeader.NO_SIMULATION_VERSION);
		write("Newer", CReplay.SIMULATION_VERSION + 1);
		final List<GameCatalog.ReplayEntry> replays = replays();
		assertEquals(2, replays.size());
		for (final GameCatalog.ReplayEntry entry : replays) {
			assertFalse(entry.damaged, entry.name);
			assertTrue(entry.unsupported, entry.name);
			assertEquals("0.5.67", entry.version);
			assertFalse(entry.playable(), entry.name);
			assertFalse(entry.canTryAnyway(), entry.name);
			assertEquals("recorded with v0.5.67, not supported in this version", entry.unplayable);
		}
	}

	@Test
	void aReplayOfTheLastReleaseIsListedAsNotSupported() throws Exception {
		// v0.5.467 recorded simulation version 2; combat timing changed after it, so its replays desync.
		assertTrue(CReplay.SIMULATION_VERSION > 2);
		write("Release", 2);
		final GameCatalog.ReplayEntry entry = replays().get(0);
		assertTrue(entry.unsupported);
		assertFalse(entry.canTryAnyway());
		assertEquals("recorded with v0.5.67, not supported in this version", entry.unplayable);
	}

	@Test
	void aReplayOfThisSimulationVersionIsNotMarked() throws Exception {
		write("Now", CReplay.SIMULATION_VERSION);
		final GameCatalog.ReplayEntry entry = replays().get(0);
		assertFalse(entry.unsupported);
		// Its map is gone here, which the player may still try anyway, as before.
		assertFalse(entry.playable());
		assertTrue(entry.canTryAnyway());
	}

	/** A replay of exactly this build; the map's checksum and size are the ones it was recorded with. */
	private void writeOwn(final String name, final int mapChecksum, final long mapSize) throws IOException {
		final File folder = new File(this.temp, GameReplays.FOLDER);
		folder.mkdirs();
		final CReplayHeader header = new CReplayHeader(GameReplays.engineVersion(), BuildInfo.current().getBuildId(),
				BuildInfo.current().isOfficial(), "Maps\\Gone.w3x", mapChecksum, mapSize, 0, 1L, 7, 0, 1.0f,
				CMapDifficulty.NORMAL, GameReplays.CHECKSUM_INTERVAL, Collections.emptyList(), null, 0, false,
				CReplay.SIMULATION_VERSION);
		try (FileOutputStream out = new FileOutputStream(new File(folder, name + GameReplays.EXTENSION))) {
			new CReplayWriter(out, header).close();
		}
	}

	private static final LauncherText.Source NAMES = (name, arguments) -> arguments.length == 0 ? name
			: name + Arrays.toString(arguments);

	@Test
	void theQuestionNamesTheProblemTheReplayHas() throws Exception {
		LauncherText.use(NAMES);
		try {
			writeOwn("Gone", 0, 1);
			GameCatalog.ReplayEntry entry = replays().get(0);
			assertTrue(entry.canTryAnyway());
			assertFalse(entry.otherVersion);
			assertEquals("replay_unplayable[Gone – map_issue_missing]", entry.problemText("other version"));

			final byte[] map = { 1, 2, 3 };
			final File maps = new File(this.temp, "data/Maps");
			maps.mkdirs();
			Files.write(new File(maps, "Gone.w3x").toPath(), map);
			entry = replays().get(0);
			assertEquals("replay_unplayable[the map Maps\\Gone.w3x is not the one the game was played on]",
					entry.problemText("other version"));

			final CRC32 crc = new CRC32();
			crc.update(map);
			writeOwn("Gone", (int) crc.getValue(), map.length);
			entry = replays().get(0);
			assertEquals("replay_unplayable[lan_reject_data]", entry.problemText("other version"));
		}
		finally {
			LauncherText.use((LauncherText.Source) null);
		}
	}

	private String problemInTheMenu(final String name) {
		return ReplayProblemText.ofFile(LauncherText::get,
				new FileHandle(new File(this.temp, GameReplays.FOLDER + "/" + name + GameReplays.EXTENSION)),
				new FolderDataSource(new File(this.temp, "data").toPath()), new DataTable(StringBundle.EMPTY), "other version");
	}

	@Test
	void theGamesMenuNamesTheSameProblemAsTheLauncher() throws Exception {
		LauncherText.use(NAMES);
		try {
			new File(this.temp, "data/Maps").mkdirs();
			writeOwn("Gone", 0, 1);
			assertEquals("replay_unplayable[Gone – map_issue_missing]", problemInTheMenu("Gone"));
			Files.write(new File(this.temp, "data/Maps/Gone.w3x").toPath(), new byte[] { 1, 2, 3 });
			assertEquals("replay_unplayable[the map Maps\\Gone.w3x is not the one the game was played on]",
					problemInTheMenu("Gone"));
			write("Version", CReplay.SIMULATION_VERSION);
			assertEquals("other version", problemInTheMenu("Version"));
			write("Version", 2);
			assertEquals("replay_not_supported[0.5.67]", problemInTheMenu("Version"));
			Files.write(new File(this.temp, GameReplays.FOLDER + "/Version" + GameReplays.EXTENSION).toPath(),
					new byte[] { 1, 2, 3 });
			assertEquals("replay_damaged", problemInTheMenu("Version"));
		}
		finally {
			LauncherText.use((LauncherText.Source) null);
		}
	}

	@Test
	void theQuestionNamesAnotherVersionAndADamagedFile() throws Exception {
		LauncherText.use(NAMES);
		try {
			write("Version", CReplay.SIMULATION_VERSION);
			final File map = new File(this.temp, "data/Maps/Gone.w3x");
			map.getParentFile().mkdirs();
			Files.write(map.toPath(), new byte[] { 1 });
			assertEquals("other version", replays().get(0).problemText("other version"));
			write("Version", 2);
			assertEquals("replay_not_supported[0.5.67]", replays().get(0).problemText("other version"));
			Files.write(new File(this.temp, GameReplays.FOLDER + "/Version" + GameReplays.EXTENSION).toPath(),
					new byte[] { 1, 2, 3 });
			assertEquals("replay_damaged", replays().get(0).problemText("other version"));
		}
		finally {
			LauncherText.use((LauncherText.Source) null);
		}
	}

	private GameCatalog.ReplayEntry ofMap(final String map, final int mapChecksum, final long mapSize,
			final int dataChecksum) throws Exception {
		final File folder = new File(this.temp, GameReplays.FOLDER);
		folder.mkdirs();
		final CReplayHeader header = new CReplayHeader(GameReplays.engineVersion(), BuildInfo.UNKNOWN_COMMIT, false, map,
				mapChecksum, mapSize, dataChecksum, 1L, 7, 0, 1.0f, CMapDifficulty.NORMAL, GameReplays.CHECKSUM_INTERVAL,
				Collections.emptyList(), null, 0, false, CReplay.SIMULATION_VERSION);
		try (FileOutputStream out = new FileOutputStream(new File(folder, "Map" + GameReplays.EXTENSION))) {
			new CReplayWriter(out, header).close();
		}
		return replays().get(0);
	}

	@Test
	void aReplayNamesTheMapOrTheDataThatIsNotItsOwn() throws Exception {
		final Path data = this.temp.toPath().resolve("data");
		Files.createDirectories(data.resolve("Maps"));
		final byte[] map = { 'H', 'M', '3', 'W', 1, 2, 3 };
		Files.write(data.resolve("Maps/Here.w3x"), map);
		final CRC32 crc = new CRC32();
		crc.update(map);
		final int mapChecksum = (int) crc.getValue();
		final int dataChecksum = GameReplays.dataChecksum(new FolderDataSource(data));
		assertEquals("the map Maps\\Gone.w3x cannot be read: no such map",
				ofMap("Maps\\Gone.w3x", mapChecksum, map.length, dataChecksum).unplayable);
		assertEquals("the map Maps\\Here.w3x is not the one the game was played on",
				ofMap("Maps\\Here.w3x", mapChecksum + 1, map.length, dataChecksum).unplayable);
		assertEquals("recorded on other game data",
				ofMap("Maps\\Here.w3x", mapChecksum, map.length, dataChecksum + 1).unplayable);
		assertNull(ofMap("Maps\\Here.w3x", mapChecksum, map.length, dataChecksum).unplayable);
	}

	@Test
	void aRecordingThatWasCutOffIsListedAsSuchWithItsLength() throws Exception {
		write("Cut", CReplay.SIMULATION_VERSION);
		final File cut = new File(new File(this.temp, GameReplays.FOLDER), "Cut" + GameReplays.EXTENSION);
		final CReplayHeader header;
		try (FileInputStream in = new FileInputStream(cut)) {
			header = CReplay.readHeader(in);
		}
		try (FileOutputStream out = new FileOutputStream(cut);
				CReplayWriter writer = new CReplayWriter(out, header)) {
			writer.checksum(60, 1);
			writer.checksum(120, 2);
		}
		final File whole = new File(cut.getParentFile(), "Whole" + GameReplays.EXTENSION);
		try (FileOutputStream out = new FileOutputStream(whole);
				CReplayWriter writer = new CReplayWriter(out, header)) {
			writer.checksum(60, 1);
			writer.end(61);
		}
		final File damaged = new File(cut.getParentFile(), "Damaged" + GameReplays.EXTENSION);
		final byte[] bytes = Files.readAllBytes(whole.toPath());
		bytes[20] ^= 1;
		Files.write(damaged.toPath(), bytes);
		for (final GameCatalog.ReplayEntry entry : replays()) {
			assertEquals(entry.name.equals("Cut"), entry.cutOff, entry.name);
			assertEquals(entry.name.equals("Damaged"), entry.damaged, entry.name);
			assertEquals(!entry.damaged, entry.canTryAnyway(), entry.name);
			assertEquals(entry.name.equals("Cut") ? 6f : entry.damaged ? 0f : 3.05f, entry.length, 1e-4f, entry.name);
		}
	}

	@Test
	void aReplayOfANewerFormatIsOneOfAnotherVersionAndNotADamagedFile() throws Exception {
		write("Cut", CReplay.SIMULATION_VERSION);
		write("Newer", CReplay.SIMULATION_VERSION);
		final File folder = new File(this.temp, GameReplays.FOLDER);
		final Path newer = new File(folder, "Newer" + GameReplays.EXTENSION).toPath();
		final byte[] bytes = Files.readAllBytes(newer);
		ByteBuffer.wrap(bytes).putInt(4, CReplay.FORMAT_VERSION + 1);
		Files.write(newer, bytes);
		Files.write(new File(folder, "Cut" + GameReplays.EXTENSION).toPath(), Arrays.copyOf(bytes, 6));
		for (final GameCatalog.ReplayEntry entry : replays()) {
			assertFalse(entry.playable(), entry.name);
			assertFalse(entry.canTryAnyway(), entry.name);
			// The data's text for another version asks whether to play anyway, which such a file cannot.
			final String problem = LauncherText
					.get(entry.name.equals("Newer") ? "replay_other_version" : "replay_damaged");
			assertEquals(problem, entry.problemText("other version"));
			assertEquals(problem, problemInTheMenu(entry.name));
		}
	}

	@Test
	void aRefusedReplayTellsTheLauncherWhy() {
		final GameResult failed = new GameResult();
		failed.result = "error";
		failed.issue = MapIssue.ofFailure(new MapIssueException(MapIssue.REPLAY_VERSION, "v0.5.67"));
		assertEquals(MapIssue.REPLAY_VERSION, GameResult.fromJson(failed.toJson()).issue);
		assertEquals(MapIssue.REPLAY_VERSION.english + " (v0.5.67)",
				GameResult.describeFailure(new MapIssueException(MapIssue.REPLAY_VERSION, "v0.5.67")));
	}

	@Test
	void aMissingMapIsNamedBeforeTheVersion() throws Exception {
		LauncherText.use(NAMES);
		try {
			write("Now", CReplay.SIMULATION_VERSION);
			assertEquals("replay_unplayable[Gone – map_issue_missing]", replays().get(0).problemText("other version"));
			final File map = new File(this.temp, "data/Maps/Gone.w3x");
			map.getParentFile().mkdirs();
			Files.write(map.toPath(), new byte[] { 1 });
			assertEquals("other version", replays().get(0).problemText("other version"));
		}
		finally {
			LauncherText.use((LauncherText.Source) null);
		}
	}
}
