package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.zip.CRC32;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.BuildInfo;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.testing.Waiting;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.save.TestSaves;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;

/**
 * Thousands of replays, saves and maps: what was read once is not read again while its file is the same. Files are
 * given other bytes of the same length and time, which only a list that reads them can notice.
 */
class LargeFoldersTest {
	private static final int REPLAYS = 2000;
	private static final int SAVES = 500;
	private static final int MAPS = 3000;
	private static final String MAP = "Maps\\Here.w3x";

	@TempDir
	File temp;
	private File data;
	private GameCatalog catalog;

	@BeforeEach
	void start() throws IOException {
		if (this.data == null) {
			this.data = new File(this.temp, "data");
			assertTrue(new File(this.data, "Maps").mkdirs());
		}
		TestSaves.forgetChecked();
		final DataTable ini = new DataTable(StringBundle.EMPTY);
		ini.readTXT(new ByteArrayInputStream(("[DataSources]\nCount=1\nType00=Folder\nPath00=" + this.data.getPath()
				+ "\n").getBytes(StandardCharsets.UTF_8)), true);
		this.catalog = new GameCatalog(ini, GameCatalog.dataKey(ini), new File(this.temp, "Save"), () -> "Player",
				new File(this.temp, "cache/maps.txt"), Runnable::run, new FolderDataSource(this.data.toPath()));
	}

	@AfterEach
	void stop() {
		this.catalog.close();
		TestSaves.forgetChecked();
	}

	private static <T> T ask(final Consumer<Consumer<T>> list) throws Exception {
		final CompletableFuture<T> answer = new CompletableFuture<>();
		list.accept(answer::complete);
		return answer.get(120, TimeUnit.SECONDS);
	}

	private List<GameCatalog.ReplayEntry> replays() throws Exception {
		return ask(this.catalog::replays);
	}

	private List<GameCatalog.SaveEntry> saves() throws Exception {
		return ask(this.catalog::saves);
	}

	/** Other bytes under the same name, length and time. */
	private static void scramble(final File file) throws IOException {
		final long time = file.lastModified();
		Files.write(file.toPath(), new byte[(int) file.length()]);
		assertTrue(file.setLastModified(time));
	}

	private File replayFile(final int index) {
		return new File(this.temp, GameReplays.FOLDER + "/r" + index + GameReplays.EXTENSION);
	}

	private byte[] replay(final int seconds, final int mapChecksum, final long mapSize, final int dataChecksum)
			throws IOException {
		final CReplayHeader header = new CReplayHeader(GameReplays.engineVersion(), BuildInfo.UNKNOWN_COMMIT, false, MAP,
				mapChecksum, mapSize, dataChecksum, 5L, 7, 0, 1.0f, CMapDifficulty.NORMAL,
				GameReplays.CHECKSUM_INTERVAL, Collections.emptyList(), new byte[] { 1, 2, 3 }, 0, false,
				CReplay.SIMULATION_VERSION);
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (CReplayWriter writer = new CReplayWriter(bytes, header)) {
			for (int tick = 60; tick <= (seconds * 20); tick += 60) {
				writer.checksum(tick, tick * 31);
			}
		}
		return bytes.toByteArray();
	}

	private byte[] map() throws IOException {
		final byte[] map = new byte[600];
		final byte[] start = { 'H', 'M', '3', 'W', 1, 2, 3 };
		System.arraycopy(start, 0, map, 0, start.length);
		return map;
	}

	@Test
	void replaysAreReadOnce() throws Exception {
		final File map = new File(this.data, "Maps/Here.w3x");
		Files.write(map.toPath(), map());
		// The data is opened with the map in it.
		stop();
		start();
		final CRC32 crc = new CRC32();
		crc.update(map());
		final int data = GameReplays.dataChecksum(new FolderDataSource(this.data.toPath()));
		final byte[] played = replay(120, (int) crc.getValue(), map().length, data);
		assertTrue(replayFile(0).getParentFile().mkdirs());
		for (int i = 0; i < REPLAYS; i++) {
			Files.write(replayFile(i).toPath(), played);
		}
		final byte[] damaged = played.clone();
		damaged[20] ^= 1;
		Files.write(replayFile(1).toPath(), damaged);
		assertReplays(replays());
		for (int i = 2; i < REPLAYS; i++) {
			scramble(replayFile(i));
		}
		scramble(map);
		assertReplays(replays());
		// The next start of the launcher.
		stop();
		start();
		assertReplays(replays());

		// A replay that changed is read again, one that is gone is forgotten, and so is one with another map.
		Files.write(replayFile(0).toPath(), replay(240, 1, 1, data));
		assertTrue(replayFile(3).delete());
		final List<GameCatalog.ReplayEntry> changed = replays();
		assertEquals(REPLAYS - 1, changed.size());
		for (final GameCatalog.ReplayEntry entry : changed) {
			if (entry.name.equals("r0")) {
				assertEquals(240, entry.length, 0.01f);
				assertEquals("the map Maps\\Here.w3x is not the one the game was played on", entry.unplayable);
			}
		}
		assertTrue(map.setLastModified(map.lastModified() + 5000));
		for (final GameCatalog.ReplayEntry entry : replays()) {
			assertTrue(entry.damaged || (entry.unplayable != null), entry.name);
		}
	}

	private static void assertReplays(final List<GameCatalog.ReplayEntry> replays) {
		assertEquals(REPLAYS, replays.size());
		for (final GameCatalog.ReplayEntry entry : replays) {
			assertEquals(entry.name.equals("r1"), entry.damaged, entry.name);
			if (!entry.damaged) {
				assertNull(entry.unplayable);
				assertTrue(entry.cutOff);
				assertEquals(120, entry.length, 0.01f);
				assertEquals(5L, entry.recorded);
				assertEquals(MAP, entry.mapFile);
			}
		}
	}

	/** What was kept is no more than a help: damaged anywhere, the replays are read again. */
	@Test
	void aDamagedMemoryOfTheReplaysIsMadeAgain() throws Exception {
		assertTrue(replayFile(0).getParentFile().mkdirs());
		Files.write(replayFile(0).toPath(), replay(60, 1, 1, 1));
		assertEquals(60, replays().get(0).length, 0.01f);
		final File kept = new File(this.temp, "cache/launcher-replays.dat");
		final byte[] whole = Files.readAllBytes(kept.toPath());
		for (int at = 0; at < whole.length; at += 11) {
			final byte[] damaged = whole.clone();
			damaged[at] ^= 0x40;
			Files.write(kept.toPath(), (at % 2) == 0 ? damaged : java.util.Arrays.copyOf(whole, at));
			stop();
			start();
			final GameCatalog.ReplayEntry entry = replays().get(0);
			assertFalse(entry.damaged, "at " + at);
			assertEquals(60, entry.length, 0.01f);
		}
	}

	@Test
	void savedGamesAreReadOnce() throws Exception {
		final File folder = new File(this.temp, "Save/Player");
		assertTrue(folder.mkdirs());
		TestSaves.write(new File(folder, "s0.w3z"), "Maps/Test.w3x", 12, 100);
		for (int i = 1; i < SAVES; i++) {
			Files.copy(new File(folder, "s0.w3z").toPath(), new File(folder, "s" + i + ".w3z").toPath());
		}
		assertSaves(saves());
		for (final File file : folder.listFiles()) {
			scramble(file);
		}
		// Neither the list's own memory nor the menu's is asked for a file that did not change.
		TestSaves.forgetChecked();
		assertSaves(saves());
		TestSaves.write(new File(folder, "s0.w3z"), "Maps/Other.w3x", 99, 100);
		final TreeSet<String> maps = new TreeSet<>();
		for (final GameCatalog.SaveEntry entry : saves()) {
			maps.add(entry.mapFile + " " + entry.gameTime);
		}
		assertEquals("[Maps/Other.w3x 99.0, Maps/Test.w3x 12.0]", maps.toString());
	}

	private static void assertSaves(final List<GameCatalog.SaveEntry> saves) {
		assertEquals(SAVES, saves.size());
		for (final GameCatalog.SaveEntry entry : saves) {
			assertEquals(SavedGame.Loadability.LOADABLE, entry.loadability, entry.name);
			assertEquals("Maps/Test.w3x", entry.mapFile);
			assertEquals(12, entry.gameTime, 0);
			assertNull(entry.difficulty);
			assertNull(entry.customCampaign);
		}
	}

	/**
	 * Deletes files, the last ones first, while they are listed; the list then holds no file as a damaged one. Windows
	 * refuses to delete a file that is being read.
	 */
	private static Thread deleting(final List<File> files) {
		final Thread thread = new Thread(() -> {
			try {
				for (int i = files.size() - 1; i >= 0; i--) {
					final File file = files.get(i);
					Waiting.until(() -> file.delete() || !file.exists());
				}
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		});
		thread.start();
		return thread;
	}

	/** Windows goes on listing a deleted file until the last program that has it open closes it. */
	private static void assertGone(final List<File> files) throws InterruptedException {
		final File folder = files.get(0).getParentFile();
		assertTrue(Waiting.until(() -> folder.list().length == 0), () -> Arrays.toString(folder.list()));
	}

	@Test
	void filesDeletedWhileTheyAreListedAreLeftOut() throws Exception {
		final byte[] played = replay(60, 1, 1, 1);
		assertTrue(replayFile(0).getParentFile().mkdirs());
		final List<File> replays = new ArrayList<>();
		for (int i = 0; i < REPLAYS; i++) {
			Files.write(replayFile(i).toPath(), played);
			replays.add(replayFile(i));
		}
		final File folder = new File(this.temp, "Save/Player");
		assertTrue(folder.mkdirs());
		final List<File> saves = new ArrayList<>();
		for (int i = 0; i < REPLAYS; i++) {
			saves.add(new File(folder, "s" + i + ".w3z"));
		}
		TestSaves.write(saves.get(0), "Maps/Test.w3x", 12, 100);
		for (int i = 1; i < REPLAYS; i++) {
			Files.copy(saves.get(0).toPath(), saves.get(i).toPath());
		}
		Thread deleting = deleting(replays);
		for (final GameCatalog.ReplayEntry entry : replays()) {
			assertFalse(entry.damaged, entry.name);
		}
		deleting.join();
		assertGone(replays);
		assertEquals(0, replays().size());
		deleting = deleting(saves);
		for (final GameCatalog.SaveEntry entry : saves()) {
			assertEquals(SavedGame.Loadability.LOADABLE, entry.loadability, entry.name);
		}
		deleting.join();
		assertGone(saves);
		assertEquals(0, saves().size());
	}

	@Test
	void mapsAreReadOnce() throws Exception {
		final List<File> files = new ArrayList<>();
		for (int i = 0; i < MAPS; i++) {
			final File map = new File(this.data, "Maps/Download/m" + i + ".w3x/war3map.w3i");
			assertTrue(map.getParentFile().mkdirs());
			Files.write(map.toPath(), MapDownloadsTest.information());
			files.add(map);
		}
		final List<GameCatalog.MapEntry> first = ask(this.catalog::maps);
		assertEquals(MAPS, first.size());
		for (final File file : files) {
			scramble(file);
		}
		assertTrue(first == ask(this.catalog::maps));
		stop();
		start();
		assertEquals(MAPS, ask(this.catalog::maps).size());
		// One map more: the others are still not opened.
		final File added = new File(this.data, "Maps/Download/new.w3x/war3map.w3i");
		assertTrue(added.getParentFile().mkdirs());
		Files.write(added.toPath(), MapDownloadsTest.information());
		stop();
		start();
		assertEquals(MAPS + 1, ask(this.catalog::maps).size());
	}
}
