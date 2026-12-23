package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.ManyFiles;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;

/** A full disk or a stopped process leaves the player's old file, and the next start clears what was half written. */
class InterruptedWriteTest {
	@TempDir
	File temp;

	private File file(final String path, final String text) throws IOException {
		final File file = new File(this.temp, path);
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
		return file;
	}

	private static String text(final File file) throws IOException {
		return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
	}

	private File leftover(final String name, final String suffix) throws IOException {
		final File file = file(name + "." + UUID.randomUUID() + suffix, "half");
		assertTrue(file.setLastModified(System.currentTimeMillis() - (25L * 60 * 60 * 1000)));
		return file;
	}

	/** A map kept as a folder of its files, as a stopped process left it. */
	private File leftoverFolder(final String name, final String suffix) throws IOException {
		final File folder = file(name + "." + UUID.randomUUID() + suffix + "/war3map.w3i", "half").getParentFile();
		assertTrue(folder.setLastModified(System.currentTimeMillis() - (25L * 60 * 60 * 1000)));
		return folder;
	}

	@Test
	void aReplayThatCannotBeReadLeavesTheOneOfTheOtherName() throws IOException {
		// A folder under the name is a file whose first read fails.
		final GameCatalog.ReplayEntry last = new GameCatalog.ReplayEntry(
				ManyFiles.Facts.of(new File(this.temp, "Replay/LastReplay.wsr")));
		assertTrue(last.file.mkdirs());
		last.lastReplay = true;
		final File old = file("Replay/Kept.wsr", "old");
		assertNull(GameCatalog.renameReplay(last, "Kept"));
		assertEquals("old", text(old));
		assertEquals(2, old.getParentFile().list().length);
	}

	/** The second name of the old file shows whether it was written into, which a full disk would have cut. */
	@Test
	void aCopiedSaveReplacesTheOldOneWhole() throws IOException {
		final File from = file("Save/Player/a.w3z", "new");
		final File to = file("Save/Player/b.w3z", "old one");
		final File witness = new File(this.temp, "witness");
		Files.createLink(witness.toPath(), to.toPath());
		assertTrue(CSaveStorage.copySavedGame(new FileHandle(from), new FileHandle(to)));
		assertEquals("new", text(to));
		assertEquals("old one", text(witness));
	}

	@Test
	void aSaveThatCannotBeCopiedLeavesTheOldOne() throws IOException {
		final File from = new File(this.temp, "Save/Player/a.w3z");
		assertTrue(from.mkdirs());
		final File to = file("Save/Player/b.w3z", "old one");
		assertFalse(CSaveStorage.copySavedGame(new FileHandle(from), new FileHandle(to)));
		assertEquals("old one", text(to));
		assertEquals(2, to.getParentFile().list().length);
	}

	@Test
	void theSettingsClearTheirOwnLeftovers() throws IOException {
		final File ini = file("warsmash.ini", "[Touch]\nA=1\n");
		final File save = new File(this.temp, "Save");
		final EngineSettings settings = new EngineSettings(save, "Player", ini);
		settings.setNumber("x", 1);
		final List<File> left = new ArrayList<>();
		left.add(leftover("warsmash.ini", ".part"));
		left.add(leftover("Save/Player/Options.dat", ".part"));
		assertEquals(2, left.size());
		settings.setNumber("x", 2);
		settings.setTouch("A", "2");
		for (final File file : left) {
			assertFalse(file.exists(), file.getName());
		}
	}

	@Test
	void theNextStartClearsTheFoldersOfThePlayer() throws Exception {
		final File[] left = { leftover("Save/Player/Game.w3z", ".tmp"),
				leftover("Save/Player/Blizzard/Zones/One.w3z", ".tmp"), leftover("Replay/Mine.wsr", ".tmp"),
				leftover("content/Maps/Custom/Map.w3x", ".part"),
				leftover("content/Maps/Custom/Downloaded/Map.w3x", ".part"),
				leftover("content/Campaigns/Tale.w3n", ".part"),
				leftoverFolder("content/Maps/Custom/Downloaded/Folder.w3x", ".part"),
				leftoverFolder("content/Maps/Custom/Received.w3x", ".unpack"),
				leftoverFolder("content/Maps/Custom/Downloaded/Replaced.w3x", ".old") };
		file("content/Maps/Custom/Downloaded/Replaced.w3x", "the new one");
		final File aside = leftoverFolder("content/Maps/Custom/Downloaded/Lost.w3x", ".old");
		final File[] kept = { file("Save/Player/Game.w3z", "save"),
				file("Save/Player/Game.w3z." + UUID.randomUUID() + ".tmp", "being written"),
				file("content/Maps/Custom/Map.part", "not ours"),
				file("content/Maps/Custom/Downloaded/Now.w3x." + UUID.randomUUID() + ".part/war3map.w3i", "being written"),
				new File(this.temp, "content/Maps/Custom/Downloaded/Replaced.w3x") };
		final File data = new File(this.temp, "data");
		assertTrue(data.mkdirs());
		final DataTable ini = new DataTable(StringBundle.EMPTY);
		ini.readTXT(new ByteArrayInputStream(("[DataSources]\nCount=1\nType00=Folder\nPath00=" + data.getPath()
				+ "\n[CustomContent]\nFolder=" + new File(this.temp, "content").getPath() + "\n")
						.getBytes(StandardCharsets.UTF_8)),
				true);
		final GameCatalog catalog = new GameCatalog(ini, GameCatalog.dataKey(ini), new File(this.temp, "Save"),
				() -> "Player", new File(this.temp, "maps.txt"), Runnable::run, new FolderDataSource(data.toPath()));
		try {
			final CountDownLatch listed = new CountDownLatch(1);
			catalog.saves(saves -> listed.countDown());
			assertTrue(listed.await(30, TimeUnit.SECONDS));
		}
		finally {
			catalog.close();
		}
		for (final File file : left) {
			assertFalse(file.exists(), file.getPath());
		}
		for (final File file : kept) {
			assertTrue(file.exists(), file.getPath());
		}
		assertFalse(aside.exists());
		assertTrue(new File(this.temp, "content/Maps/Custom/Downloaded/Lost.w3x/war3map.w3i").isFile(),
				"a map set aside and never replaced is back");
	}
}
