package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameMarks;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ai.AIDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.CBasePlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

class ProblemReportTest {
	private static final ZoneId UTC = ZoneId.of("UTC");

	@TempDir
	Path folder;

	/** A replay of two people and a computer, of a map kept outside the game data, with a few commands. */
	private File replay(final String mapPath) throws IOException {
		final War3MapConfig config = new War3MapConfig(WarsmashConstants.MAX_PLAYERS);
		final CBasePlayer host = config.getPlayer(0);
		host.setName("Alice Example");
		host.setController(CMapControl.USER);
		host.setSlotState(CPlayerSlotState.PLAYING);
		final CBasePlayer guest = config.getPlayer(3);
		guest.setName("Bob Example");
		guest.setController(CMapControl.USER);
		guest.setSlotState(CPlayerSlotState.PLAYING);
		final CBasePlayer computer = config.getPlayer(1);
		computer.setName("Computer (Insane)");
		computer.setController(CMapControl.COMPUTER);
		computer.setSlotState(CPlayerSlotState.PLAYING);
		computer.setAIDifficulty(AIDifficulty.INSANE);
		final CReplayHeader header = CReplayHeader.of("0.4.1", "abc1234", false, mapPath, 0x1234abcd, 4096,
				0x5eed, 99L, 1337, 0, 1.0f, config, 20, null);
		final File file = this.folder.resolve("LastReplay.wsr").toFile();
		try (OutputStream out = new FileOutputStream(file)) {
			final CReplayWriter writer = new CReplayWriter(out, header);
			writer.command(5, 0, new byte[] { 1, 2, 3 });
			writer.checksum(20, 77);
			writer.command(31, 3, new byte[] { 9, 8 });
			writer.end(40);
			writer.close();
		}
		return file;
	}

	private File file(final String name, final byte[] bytes) throws IOException {
		final File file = this.folder.resolve(name).toFile();
		Files.write(file.toPath(), bytes);
		return file;
	}

	private File sized(final String name, final long length) throws IOException {
		final File file = this.folder.resolve(name).toFile();
		try (RandomAccessFile out = new RandomAccessFile(file, "rw")) {
			out.setLength(length);
		}
		return file;
	}

	private static Map<String, byte[]> unzip(final byte[] zip) throws IOException {
		final Map<String, byte[]> entries = new LinkedHashMap<>();
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
			ZipEntry entry;
			while ((entry = in.getNextEntry()) != null) {
				final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
				final byte[] buffer = new byte[8192];
				int read;
				while ((read = in.read(buffer)) != -1) {
					bytes.write(buffer, 0, read);
				}
				entries.put(entry.getName(), bytes.toByteArray());
			}
		}
		return entries;
	}

	private static Map<String, byte[]> written(final ProblemReport.Request request) throws IOException {
		final ByteArrayOutputStream zip = new ByteArrayOutputStream();
		ProblemReport.write(request, zip, UTC, new java.util.ArrayList<>(), new java.util.ArrayList<>());
		return unzip(zip.toByteArray());
	}

	private static String text(final byte[] bytes) {
		return new String(bytes, StandardCharsets.UTF_8);
	}

	private ProblemReport.Request request() {
		final ProblemReport.Request request = new ProblemReport.Request();
		request.time = 1_700_000_000_000L;
		request.facts.put("App version", "0.4.300");
		request.facts.put("Commit", "abc1234");
		request.facts.put("Device", "Samsung SM-X906B");
		request.facts.put("GPU", "Adreno (TM) 650");
		return request;
	}

	/** Bytes that do not compress, so that a file takes in the zip what it takes on the disk. */
	private File random(final String name, final int length) throws IOException {
		final byte[] bytes = new byte[length];
		new java.util.Random(length).nextBytes(bytes);
		return file(name, bytes);
	}

	@Test
	void theReportHoldsTheLogsTheReplayTheMarksAndTheFacts() throws IOException {
		final ProblemReport.Request request = request();
		request.replay = replay("Maps/FrozenThrone/(2)EchoIsles.w3x");
		request.marks = file("LastReplay.marks", "map=x\nmark 1 tick=31 time=1.55 camera=0.0,0.0\n"
				.getBytes(StandardCharsets.UTF_8));
		request.screenshot = file("BugCapture.jpg", new byte[] { (byte) 0xFF, (byte) 0xD8, 1, 2 });
		request.crashLogs.add(file("crash-20261121-120000.txt", "Warsmash crash log\n".getBytes(StandardCharsets.UTF_8)));
		request.sessionLogs.add(file("session-20261121-120500.log", "newest\n".getBytes(StandardCharsets.UTF_8)));
		request.sessionLogs.add(file("session-20261121-110000.log", "older\n".getBytes(StandardCharsets.UTF_8)));
		final Map<String, byte[]> zip = written(request);

		assertArrayEquals(Files.readAllBytes(request.replay.toPath()), zip.get(ProblemReport.REPLAY));
		assertEquals("map=x\nmark 1 tick=31 time=1.55 camera=0.0,0.0\n", text(zip.get(ProblemReport.MARKS)));
		assertEquals("Warsmash crash log\n", text(zip.get("crash/crash-20261121-120000.txt")));
		assertEquals("newest\n", text(zip.get("sessions/session-20261121-120500.log")));
		assertEquals("older\n", text(zip.get("sessions/session-20261121-110000.log")));
		assertArrayEquals(new byte[] { (byte) 0xFF, (byte) 0xD8, 1, 2 }, zip.get(ProblemReport.SCREENSHOT));
		final String info = text(zip.get(ProblemReport.INFO));
		assertTrue(info.startsWith("Warsmash bug report\nTime: 2023-11-14 22:13:20 +0000\n"), info);
		assertTrue(info.contains("App version: 0.4.300\nCommit: abc1234\nDevice: Samsung SM-X906B\n"), info);
		assertTrue(info.contains("- Crash log crash-20261121-120000.txt\n- Session log session-20261121-120500.log (newest)\n"
				+ "- Marked moments\n- Screenshot of the last marked moment\n- Replay LastReplay.wsr\n"
				+ "- Session log session-20261121-110000.log\n"), info);
		assertFalse(info.contains("Left out"), info);
		assertEquals(Arrays.asList("crash/crash-20261121-120000.txt", "sessions/session-20261121-120500.log",
				ProblemReport.MARKS, ProblemReport.SCREENSHOT, ProblemReport.REPLAY,
				"sessions/session-20261121-110000.log", ProblemReport.INFO), Arrays.asList(zip.keySet().toArray()));
	}

	@Test
	void theNewestScriptLogGoesIn() throws IOException {
		final ProblemReport.Request request = request();
		request.scriptLogs.add(file("200.jass.log", "newest\n".getBytes(StandardCharsets.UTF_8)));
		request.scriptLogs.add(file("100.jass.log", "older\n".getBytes(StandardCharsets.UTF_8)));
		final Map<String, byte[]> zip = written(request);
		assertEquals("newest\n", text(zip.get("script/200.jass.log")));
		assertFalse(zip.containsKey("script/100.jass.log"));
	}

	@Test
	void theMapAndTheSaveGoInWhenTheyFit() throws IOException {
		final ProblemReport.Request request = request();
		request.map = file("My Map.w3x", new byte[] { 'H', 'M', '3', 'W' });
		request.save = file("Chapter 3.w3z", new byte[] { 7, 7, 7 });
		final Map<String, byte[]> zip = written(request);
		assertArrayEquals(new byte[] { 'H', 'M', '3', 'W' }, zip.get("map/My Map.w3x"));
		assertArrayEquals(new byte[] { 7, 7, 7 }, zip.get("save/Chapter 3.w3z"));
	}

	@Test
	void theZipStaysUnderItsLimitAndTheLargestOwnFileIsLeftOut() throws IOException {
		final long limit = 2L << 20;
		final ProblemReport.Request request = request();
		final StringBuilder log = new StringBuilder();
		final java.util.Random letters = new java.util.Random(7);
		while (log.length() < (300 << 10)) {
			log.append((char) ('a' + letters.nextInt(26))).append((log.length() % 80) == 79 ? "\n" : "");
		}
		request.sessionLogs.add(file("session-20261121-120500.log", log.toString().getBytes(StandardCharsets.UTF_8)));
		request.map = random("Big Map.w3x", 1 << 20);
		request.save = random("Chapter 3.w3z", 600 << 10);
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final List<String> included = new java.util.ArrayList<>();
		final List<String> leftOut = new java.util.ArrayList<>();
		ProblemReport.write(request, bytes, UTC, included, leftOut, limit);
		assertTrue(bytes.size() <= limit, "zip of " + bytes.size() + " bytes");
		final Map<String, byte[]> zip = unzip(bytes.toByteArray());
		assertNotNull(zip.get("save/Chapter 3.w3z"));
		assertNull(zip.get("map/Big Map.w3x"));
		final String bigMap = leftOut.get(leftOut.size() - 1);
		assertTrue(bigMap.startsWith("Map Big Map.w3x: 1.0 MB, would make the report larger than"), bigMap);
		assertTrue(bigMap.contains("(1048576 bytes, SHA-1 "), bigMap);
		assertTrue(text(zip.get(ProblemReport.INFO)).contains("Left out\n"));
		assertTrue(text(zip.get(ProblemReport.INFO)).contains(bigMap));

		// The real limit is what GitHub takes as an attachment.
		assertTrue(ProblemReport.LIMIT <= (25L << 20));
	}

	@Test
	void pathsAndMailThatNameThePlayerAreCutOut() throws IOException {
		final String text = "map C:\\Users\\Jonas Example\\Documents\\Warcraft III\\Maps\\x.w3x\n"
				+ "save /storage/emulated/0/Warsmash/Save/a.w3z\napp /data/user/0/com.etheller.warsmash.android/files/x\n"
				+ "home /home/jonas/w3 and /Users/jonas/w3\nmail jonas.example@mail.example.com\n";
		final String clean = ProblemReport.scrub(text);
		assertFalse(clean.contains("Jonas"), clean);
		assertFalse(clean.contains("jonas"), clean);
		assertTrue(clean.contains("<HOME>\\Documents\\Warcraft III\\Maps\\x.w3x"), clean);
		assertTrue(clean.contains("<STORAGE>/Warsmash/Save/a.w3z"), clean);
		assertTrue(clean.contains("<APP>/files/x"), clean);

		final ProblemReport.Request request = request();
		request.facts.put("Map path", "C:\\Users\\Jonas Example\\Maps\\x.w3x");
		request.sessionLogs.add(file("session-20261121-120500.log", text.getBytes(StandardCharsets.UTF_8)));
		final Map<String, byte[]> zip = written(request);
		assertFalse(text(zip.get(ProblemReport.INFO)).contains("Jonas"));
		assertFalse(text(zip.get("sessions/session-20261121-120500.log")).contains("Jonas"));
	}

	@Test
	void aLongLogKeepsItsEndFromALineStart() {
		final byte[] log = "first line\nsecond line\nthird\n".getBytes(StandardCharsets.UTF_8);
		assertEquals("third\n", text(ProblemReport.tail(log, 8)));
		assertEquals("second line\nthird\n", text(ProblemReport.tail(log, 18)));
		assertArrayEquals(log, ProblemReport.tail(log, log.length));
	}

	@Test
	void reportsAreNamedByTimeAndOnlyTheNewestStay() throws IOException {
		final File reports = this.folder.resolve("Reports").toFile();
		final ProblemReport.Request request = request();
		request.facts.put("Map", "(2)EchoIsles.w3x");
		ProblemReport.Result result = null;
		for (int i = 0; i < (ProblemReport.KEEP + 2); i++) {
			request.time = 1_700_000_000_000L + (i * 1000L);
			result = ProblemReport.write(request, reports, UTC);
			assertTrue(result.file.isFile());
			assertTrue(ProblemReport.isReport(result.file.getName()), result.file.getName());
			assertEquals(result.file.length(), result.size);
		}
		final String[] left = reports.list();
		Arrays.sort(left);
		assertEquals(Arrays.asList("bug-report-20231114-221322.zip", "bug-report-20231114-221323.zip",
				"bug-report-20231114-221324.zip"), Arrays.asList(left));
		assertFalse(ProblemReport.isReport("../bug-report-1.zip"));
		assertFalse(ProblemReport.isReport("crash-20231114-221324.txt"));
		try (InputStream in = Files.newInputStream(new File(reports, left[2]).toPath())) {
			assertNotNull(unzip(in.readAllBytes()).get(ProblemReport.INFO));
		}
		assertTrue(result.issueText.startsWith("**Version:** 0.4.300 (abc1234)\n**Device:** Samsung SM-X906B\n"
				+ "**Map:** (2)EchoIsles.w3x\n**Report:** bug-report-20231114-221324.zip ("), result.issueText);
		assertTrue(result.issueText.contains("**What happened:**"), result.issueText);
	}

	/** The start of a save of the oldest format still read: what a list reads of it. */
	private File save(final String name, final String map, final long modified) throws IOException {
		final File file = this.folder.resolve("Save/Player").resolve(name).toFile();
		file.getParentFile().mkdirs();
		try (java.io.DataOutputStream out = new java.io.DataOutputStream(new FileOutputStream(file))) {
			out.writeInt(0x57534D53);
			out.writeInt(2);
			out.writeUTF(map);
			out.writeInt(0);
			out.writeFloat(12);
			for (int i = 0; i < 4; i++) {
				out.writeInt(0);
			}
		}
		assertTrue(file.setLastModified(modified));
		return file;
	}

	/** The names of the saves in the report the launcher makes. */
	private List<String> reportedSaves(final File chosenReplay) throws Exception {
		final File data = this.folder.resolve("data").toFile();
		data.mkdirs();
		final DataTable ini = new DataTable(StringBundle.EMPTY);
		ini.readTXT(new ByteArrayInputStream(("[DataSources]\nType00=Folder\nPath00=" + data.getPath() + "\n")
				.getBytes(StandardCharsets.UTF_8)), true);
		final GameCatalog catalog = new GameCatalog(ini, GameCatalog.dataKey(ini), this.folder.resolve("Save").toFile(),
				() -> "Player", null, Runnable::run, new FolderDataSource(data.toPath()));
		final java.util.concurrent.CompletableFuture<ProblemReport.Result> made = new java.util.concurrent.CompletableFuture<>();
		try {
			final ProblemReport.Request request = request();
			request.replay = chosenReplay;
			catalog.problemReport(request, this.folder.resolve("Reports").toFile(), UTC, made::complete);
			final List<String> saves = new java.util.ArrayList<>();
			for (final String name : unzip(Files.readAllBytes(
					made.get(20, java.util.concurrent.TimeUnit.SECONDS).file.toPath())).keySet()) {
				if (name.startsWith(ProblemReport.SAVE_FOLDER)) {
					saves.add(name.substring(ProblemReport.SAVE_FOLDER.length()));
				}
			}
			return saves;
		}
		finally {
			catalog.close();
		}
	}

	private File inReplayFolder(final File file) throws IOException {
		final Path target = this.folder.resolve(GameReplays.FOLDER).resolve(file.getName());
		Files.createDirectories(target.getParent());
		return Files.move(file.toPath(), target).toFile();
	}

	@Test
	void theSaveOfAChosenGameIsTheNewestOfItsMap() throws Exception {
		save("older.w3z", "Maps\\FrozenThrone\\(2)EchoIsles.w3x", 1_000_000);
		save("zones/right.w3z", "maps/frozenthrone/(2)echoisles.w3x", 2_000_000);
		save("other.w3z", "Maps\\Custom\\Other.w3x", 3_000_000);
		final File damaged = new File(this.folder.toFile(), "Save/Player/damaged.w3z");
		Files.write(damaged.toPath(), new byte[] { 1, 2, 3 });
		assertTrue(damaged.setLastModified(4_000_000));

		final File replay = replay("Maps/FrozenThrone/(2)EchoIsles.w3x");
		assertEquals(Arrays.asList("right.w3z"), reportedSaves(replay));
	}

	@Test
	void aChosenGameWithoutASaveBringsNoneOfAnotherMap() throws Exception {
		save("other.w3z", "Maps\\Custom\\Other.w3x", 3_000_000);
		assertTrue(reportedSaves(replay("Maps/FrozenThrone/(2)EchoIsles.w3x")).isEmpty());
	}

	@Test
	void aMarkedLatestGameIsChosenAndAnUnmarkedOneIsNot() throws Exception {
		save("right.w3z", "Maps\\FrozenThrone\\(2)EchoIsles.w3x", 1_000_000);
		save("other.w3z", "Maps\\Custom\\Other.w3x", 3_000_000);
		inReplayFolder(replay("Maps/FrozenThrone/(2)EchoIsles.w3x"));
		assertEquals(Arrays.asList("other.w3z"), reportedSaves(null));

		inReplayFolder(file(GameReplays.LAST_REPLAY + GameMarks.EXTENSION,
				"mark 1 tick=31 time=1.55 camera=0.0,0.0\n".getBytes(StandardCharsets.UTF_8)));
		assertEquals(Arrays.asList("right.w3z"), reportedSaves(null));
	}

	@Test
	void aLanGameWithoutItsMapDoesNotSendThePlayerToTheGameFolder() {
		final GameResult failed = new GameResult();
		failed.result = "error";
		failed.map = "/storage/emulated/0/Warsmash/Maps/Custom/Arena.w3x";
		failed.issue = MapIssue.MISSING;
		failed.reason = "Map not in the game data (" + failed.map + ")";
		assertTrue(failed.dataFilesProblem());

		failed.source = LaunchRequest.SOURCE_LAN;
		assertFalse(GameResult.fromJson(failed.toJson()).dataFilesProblem());
		failed.issue = MapIssue.NONE;
		failed.reason = "IllegalArgumentException: No such map file: " + failed.map;
		assertFalse(failed.dataFilesProblem());
		failed.reason = "FileNotFoundException: " + failed.map + " (Permission denied)";
		assertFalse(failed.dataFilesProblem());

		// A file of the game data is missed in a LAN game as in any other.
		failed.reason = "FileNotFoundException: data.003 (No such file)";
		assertTrue(failed.dataFilesProblem());
	}

	private List<String> leftOutMaps(final File content, final String map) throws Exception {
		final File data = this.folder.resolve("data").toFile();
		data.mkdirs();
		final DataTable ini = new DataTable(StringBundle.EMPTY);
		ini.readTXT(new ByteArrayInputStream(("[DataSources]\nType00=Folder\nPath00=" + data.getPath()
				+ "\n[CustomContent]\nFolder=" + content.getPath() + "\n").getBytes(StandardCharsets.UTF_8)), true);
		final GameCatalog catalog = new GameCatalog(ini, GameCatalog.dataKey(ini), this.folder.resolve("Save").toFile(),
				() -> "Player", null, Runnable::run, new FolderDataSource(data.toPath()));
		final java.util.concurrent.CompletableFuture<ProblemReport.Result> made = new java.util.concurrent.CompletableFuture<>();
		try {
			final ProblemReport.Request request = request();
			request.replay = replay(map);
			catalog.problemReport(request, this.folder.resolve("Reports").toFile(), UTC, made::complete);
			final List<String> lines = new java.util.ArrayList<>();
			for (final String line : made.get(20, java.util.concurrent.TimeUnit.SECONDS).leftOut) {
				if (line.startsWith("Map: ")) {
					lines.add(line);
				}
			}
			return lines;
		}
		finally {
			catalog.close();
		}
	}

	@Test
	void aMapOfTheGameDataIsNamedAsLeftOutAndAnOwnOneIsNot() throws Exception {
		final File content = this.folder.resolve("content").toFile();
		final File own = new File(content, "Maps/Custom/Own.w3x");
		assertTrue(own.getParentFile().mkdirs());
		Files.write(own.toPath(), new byte[] { 1 });
		assertTrue(new File(content, "Maps/Custom/Folder.w3x").mkdirs());
		assertEquals(Arrays.asList("Map: (2)EchoIsles.w3x is part of the game data, not included"),
				leftOutMaps(content, "Maps\\FrozenThrone\\(2)EchoIsles.w3x"));
		assertTrue(leftOutMaps(content, "Maps\\Custom\\Own.w3x").isEmpty());
		assertTrue(leftOutMaps(content, "Maps\\Custom\\Folder.w3x").isEmpty());
		assertTrue(leftOutMaps(content, "/gone/Elsewhere.w3x").isEmpty());
	}
}
