package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.ZoneId;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.testing.Waiting;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameMarks;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;

/** A problem report describes the game the player marked the bug in, not the latest game that was recorded. */
class ProblemReportGameTest {
	@TempDir
	File temp;

	private File replayFolder() {
		final File folder = new File(this.temp, GameReplays.FOLDER);
		folder.mkdirs();
		return folder;
	}

	private File lastReplay(final String map, final long modified) throws IOException {
		final CReplayHeader header = new CReplayHeader("0.5.67", "abc1234", true, map, 0x1234, 99, 0, 1L, 7, 0, 1.0f,
				CMapDifficulty.NORMAL, GameReplays.CHECKSUM_INTERVAL, Collections.emptyList(), null, 0, false,
				CReplay.SIMULATION_VERSION);
		final File file = new File(replayFolder(), GameReplays.LAST_REPLAY + GameReplays.EXTENSION);
		try (FileOutputStream out = new FileOutputStream(file)) {
			new CReplayWriter(out, header).close();
		}
		file.setLastModified(modified);
		return file;
	}

	private File marks(final File file, final String map, final boolean recorded, final long modified)
			throws IOException {
		Files.write(file.toPath(), (GameMarks.head(map, recorded)
				+ "mark 1 tick=31 time=1.55 camera=0.0,0.0\n").getBytes(StandardCharsets.UTF_8));
		file.setLastModified(modified);
		return file;
	}

	private Map<String, String> report(final ProblemReport.Result[] result) throws Exception {
		final File data = new File(this.temp, "data");
		data.mkdirs();
		final DataTable ini = new DataTable(StringBundle.EMPTY);
		ini.readTXT(new ByteArrayInputStream(("[DataSources]\nType00=Folder\nPath00=" + data.getPath() + "\n")
				.getBytes(StandardCharsets.UTF_8)), true);
		final GameCatalog catalog = new GameCatalog(ini, GameCatalog.dataKey(ini), new File(this.temp, "Save"),
				() -> "Player", new File(this.temp, "maps.txt"), Runnable::run, new FolderDataSource(data.toPath()));
		try {
			final AtomicReference<ProblemReport.Result> answer = new AtomicReference<>();
			final ProblemReport.Request request = new ProblemReport.Request();
			request.time = 1_700_000_000_000L;
			catalog.problemReport(request, new File(this.temp, "Reports"), ZoneId.of("UTC"), answer::set);
			Waiting.until(() -> answer.get() != null);
			assertNotNull(answer.get());
			result[0] = answer.get();
		}
		finally {
			catalog.close();
		}
		final Map<String, String> entries = new HashMap<>();
		try (ZipInputStream in = new ZipInputStream(Files.newInputStream(result[0].file.toPath()))) {
			ZipEntry entry;
			while ((entry = in.getNextEntry()) != null) {
				entries.put(entry.getName(), new String(in.readAllBytes(), StandardCharsets.ISO_8859_1));
			}
		}
		return entries;
	}

	@Test
	void anUnrecordedGameAfterARecordedOneIsDescribedByItsOwnMarks() throws Exception {
		final long now = System.currentTimeMillis();
		lastReplay("Maps\\Custom\\Recorded.w3x", now - 60_000);
		marks(new File(replayFolder(), GameMarks.UNRECORDED + GameMarks.EXTENSION), "Maps\\Custom\\Played.w3x", false,
				now);
		final File map = new File(this.temp, "data/Maps/Custom/Played.w3x");
		map.getParentFile().mkdirs();
		Files.write(map.toPath(), new byte[] { 'H', 'M', '3', 'W', 1, 2, 3 });
		final ProblemReport.Result[] result = new ProblemReport.Result[1];
		final Map<String, String> zip = report(result);

		final String info = zip.get(ProblemReport.INFO);
		assertTrue(info.contains("Map: Played.w3x\n"), info);
		assertTrue(info.contains("Map path: Maps\\Custom\\Played.w3x\n"), info);
		assertTrue(info.contains("7 bytes"), info);
		assertTrue(info.contains("Replay: not recorded"), info);
		assertFalse(info.contains("Recorded.w3x"), info);
		assertFalse(info.contains("Game length"), info);
		assertNull(zip.get(ProblemReport.REPLAY));
		assertNotNull(zip.get(ProblemReport.UNRECORDED_MARKS));
		assertTrue(result[0].issueText.contains("**Map:** Played.w3x"), result[0].issueText);
	}

	@Test
	void aRecordedGameKeepsItsReplayAndItsMarks() throws Exception {
		final long now = System.currentTimeMillis();
		final File unrecorded = marks(new File(replayFolder(), GameMarks.UNRECORDED + GameMarks.EXTENSION),
				"Maps\\Custom\\Played.w3x", false, now - 60_000);
		assertTrue(unrecorded.isFile());
		lastReplay("Maps\\Custom\\Recorded.w3x", now);
		marks(new File(replayFolder(), GameReplays.LAST_REPLAY + GameMarks.EXTENSION), "Maps\\Custom\\Recorded.w3x",
				true, now);
		final Map<String, String> zip = report(new ProblemReport.Result[1]);

		final String info = zip.get(ProblemReport.INFO);
		assertTrue(info.contains("Replay: LastReplay.wsr\n"), info);
		assertTrue(info.contains("Map: Recorded.w3x\n"), info);
		assertNotNull(zip.get(ProblemReport.REPLAY));
		assertNotNull(zip.get(ProblemReport.MARKS));
		assertNull(zip.get(ProblemReport.UNRECORDED_MARKS));
		assertEquals(null, zip.get("map/Played.w3x"));
	}
}
