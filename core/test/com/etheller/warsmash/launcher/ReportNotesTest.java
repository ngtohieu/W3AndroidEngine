package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.ZoneId;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.CRC32;
import java.util.zip.ZipFile;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.testing.Waiting;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;

class ReportNotesTest {
	private static final long MB = 1024 * 1024;
	@TempDir
	File temp;

	@Test
	void theSameMapNeedsNoNote() {
		assertNull(ReportNotes.mapNote(0x1234abcd, 5000, 0x1234abcd, 5000));
		assertNull(ReportNotes.mapNote((int) 0xfedcba98L, 5000, (int) 0xfedcba98L, 5000));
	}

	@Test
	void anotherChecksumIsNoted() {
		assertEquals("differs from the one the game was played on: now CRC32 0000abcd, 5000 bytes",
				ReportNotes.mapNote(0x1234abcd, 5000, 0xabcd, 5000));
	}

	@Test
	void anotherSizeAloneIsNoted() {
		assertEquals("differs from the one the game was played on: now CRC32 1234abcd, 5001 bytes",
				ReportNotes.mapNote(0x1234abcd, 5000, 0x1234abcd, 5001));
	}

	@Test
	void aChecksumWithTheTopBitSetHasEightDigits() {
		assertEquals("differs from the one the game was played on: now CRC32 fedcba98, 5000 bytes",
				ReportNotes.mapNote(0x1234abcd, 5000, (int) 0xfedcba98L, 5000));
	}

	@Test
	void theHeapLineCountsWholeMegabytes() {
		assertEquals("Heap after return: 300 MB of 512 MB, native 80 MB",
				ReportNotes.heapLine(300 * MB, 512 * MB, 80 * MB));
		assertEquals("Heap after return: 299 MB of 511 MB, native 79 MB",
				ReportNotes.heapLine((300 * MB) - 1, (512 * MB) - 1, (80 * MB) - 1));
	}

	private static int crc(final byte[] bytes) {
		final CRC32 crc = new CRC32();
		crc.update(bytes, 0, bytes.length);
		return (int) crc.getValue();
	}

	/** The text of a report on a game of the played map, whose file holds other bytes by now. */
	private String report(final byte[] played, final byte[] now) throws Exception {
		final File map = new File(this.temp, "Own.w3x");
		Files.write(map.toPath(), now);
		final File replays = new File(this.temp, GameReplays.FOLDER);
		replays.mkdirs();
		final CReplayHeader header = new CReplayHeader("0.5.67", "abc1234", true, map.getPath(), crc(played),
				played.length, 0, 1L, 7, 0, 1.0f, CMapDifficulty.NORMAL, GameReplays.CHECKSUM_INTERVAL,
				Collections.emptyList(), null, 0, false, CReplay.SIMULATION_VERSION);
		try (FileOutputStream out = new FileOutputStream(
				new File(replays, GameReplays.LAST_REPLAY + GameReplays.EXTENSION))) {
			new CReplayWriter(out, header).close();
		}
		final File data = new File(this.temp, "data");
		data.mkdirs();
		final DataTable ini = new DataTable(StringBundle.EMPTY);
		ini.readTXT(new ByteArrayInputStream(("[DataSources]\nType00=Folder\nPath00=" + data.getPath() + "\n")
				.getBytes(StandardCharsets.UTF_8)), true);
		final GameCatalog catalog = new GameCatalog(ini, GameCatalog.dataKey(ini), new File(this.temp, "Save"),
				() -> "Player", new File(this.temp, "maps.txt"), Runnable::run, new FolderDataSource(data.toPath()));
		try {
			final AtomicReference<ProblemReport.Result> answer = new AtomicReference<>();
			final CountDownLatch answered = new CountDownLatch(1);
			final ProblemReport.Request request = new ProblemReport.Request();
			request.time = 1_700_000_000_000L;
			catalog.problemReport(request, new File(this.temp, "Reports"), ZoneId.of("UTC"), (result) -> {
				answer.set(result);
				answered.countDown();
			});
			assertTrue(answered.await(Waiting.LIMIT_SECONDS, TimeUnit.SECONDS));
			try (ZipFile zip = new ZipFile(answer.get().file);
					InputStream info = zip.getInputStream(zip.getEntry(ProblemReport.INFO))) {
				assertNotNull(zip.getEntry("map/Own.w3x"), "the map is attached");
				return new String(info.readAllBytes(), StandardCharsets.UTF_8);
			}
		}
		finally {
			catalog.close();
		}
	}

	@Test
	void aReportSaysThatTheAttachedMapWasReplaced() throws Exception {
		final byte[] played = { 'H', 'M', '3', 'W', 1, 2, 3 };
		final byte[] replaced = { 'H', 'M', '3', 'W', 1, 2, 3, 4 };
		final String info = report(played, replaced);
		assertTrue(info.contains(String.format("Map hash: CRC32 %08x, 7 bytes\n", crc(played))), info);
		assertTrue(info.contains(String.format(
				"Map file: differs from the one the game was played on: now CRC32 %08x, 8 bytes\n", crc(replaced))),
				info);
	}

	@Test
	void aReportWithTheMapOfTheGameSaysNothingOfIt() throws Exception {
		final byte[] played = { 'H', 'M', '3', 'W', 1, 2, 3 };
		final String info = report(played, played);
		assertFalse(info.contains("Map file:"), info);
	}
}
