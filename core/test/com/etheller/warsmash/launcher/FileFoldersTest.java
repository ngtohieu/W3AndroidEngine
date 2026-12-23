package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.util.ManyFiles;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;

/** The folders of the replay list and of the custom campaign list. */
class FileFoldersTest {
	@TempDir
	File temp;

	private File file(final String path) throws IOException {
		final File file = new File(this.temp, path);
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), new byte[] { 1 });
		return file;
	}

	private static List<String> found(final File root) {
		final List<String> found = new ArrayList<>();
		for (final FileFolders.Found file : FileFolders.search(root, name -> name.endsWith(".x"))) {
			found.add(file.folder + ":" + file.facts.file.getName());
		}
		return found;
	}

	@Test
	void theFilesOfTheFoldersBelowAreFoundTheNearerOnesFirst() throws IOException {
		file("b/deep/2.x");
		file("b/1.x");
		file("A/3.x");
		file("0.x");
		file("b/other.txt");
		new File(this.temp, "empty").mkdirs();
		file("._A/4.x");
		file(".trashed-1-b/5.x");
		file("A/._3.x");
		assertEquals(Arrays.asList(":0.x", "A:3.x", "b:1.x", "b/deep:2.x"), found(this.temp));
		assertEquals(Collections.emptyList(), found(new File(this.temp, "none")));
	}

	@Test
	void theSearchGoesAsDeepAsTheMapFoldersDo() throws IOException {
		final StringBuilder way = new StringBuilder();
		for (int depth = 1; depth <= (MapFolders.MAX_DEPTH + 2); depth++) {
			way.append(depth == 1 ? "" : "/").append(depth);
			file(way + "/a.x");
		}
		final List<String> found = found(this.temp);
		assertEquals(MapFolders.MAX_DEPTH, found.size());
		assertEquals("1/2/3/4/5/6/7/8:a.x", found.get(found.size() - 1));
	}

	private static String folderOf(final String item) {
		return item.contains("/") ? item.substring(0, item.lastIndexOf('/')) : "";
	}

	private static List<String> rows(final FileFolders<String> folders, final String open) {
		final List<String> rows = new ArrayList<>();
		for (final FileFolders.Row<String> row : folders.view(open)) {
			rows.add(row.folder == null ? row.item
					: row.folder.kind + " " + row.folder.title + " > " + row.folder.target + " " + row.folder.indent + " "
							+ row.folder.count);
		}
		return rows;
	}

	@Test
	void theRowsAreThoseOfTheMapFolders() {
		final FileFolders<String> folders = new FileFolders<>(
				Arrays.asList("z", "a", "Old/2020/x", "Old/y", "cups/w", "old/v"), FileFoldersTest::folderOf);
		assertEquals(Arrays.asList("FOLDER cups > cups 0 1", "FOLDER Old > old 0 3", "z", "a"), rows(folders, ""));
		assertEquals(Arrays.asList("PATH Old > old 0 -1", "UP null >  1 -1", "FOLDER 2020 > old/2020 1 1", "Old/y",
				"old/v"), rows(folders, "old"));
		assertEquals(Arrays.asList("PATH Old > old 0 -1", "PATH 2020 > old/2020 1 -1", "UP null > old 2 -1",
				"Old/2020/x"), rows(folders, "old/2020"));
	}

	@Test
	void theFolderKeptIsOpenedElseTheChosenOnesElseTheTop() {
		final FileFolders<String> folders = new FileFolders<>(Arrays.asList("a", "Old/y"), FileFoldersTest::folderOf);
		assertEquals("old", folders.open("old", ""));
		assertEquals("", folders.open("", "Old"));
		assertEquals("", folders.open("gone", "Old"));
		assertEquals("old", folders.open(null, "Old"));
		assertEquals("", folders.open(null, null));
	}

	@Test
	void aListWithoutFoldersIsAsItWas() {
		assertEquals(Arrays.asList("b", "a"),
				rows(new FileFolders<>(Arrays.asList("b", "a"), FileFoldersTest::folderOf), ""));
		assertEquals(Collections.emptyList(),
				rows(new FileFolders<>(Collections.<String>emptyList(), FileFoldersTest::folderOf), ""));
	}

	@Test
	void twoReplaysOfOneNameAreToldApartByTheirFolders() throws IOException {
		final GameCatalog.ReplayEntry top = new GameCatalog.ReplayEntry(
				ManyFiles.Facts.of(file("Replay/Game" + GameReplays.EXTENSION)));
		final GameCatalog.ReplayEntry below = new GameCatalog.ReplayEntry(
				ManyFiles.Facts.of(file("Replay/Cups/Game" + GameReplays.EXTENSION)), "Cups");
		final String name = "Game" + GameReplays.EXTENSION;
		assertEquals(name, top.choice(name), "as it was kept before there were folders");
		assertEquals("Cups/" + name, below.choice(name));
		assertTrue(top.isChosen(name));
		assertFalse(below.isChosen(name));
		assertTrue(below.isChosen("Cups/" + name));
		assertFalse(top.isChosen("Cups/" + name));
		assertFalse(top.isChosen("ame" + GameReplays.EXTENSION));
		assertFalse(below.isChosen("Cups/ame" + GameReplays.EXTENSION));
		assertFalse(below.isChosen("Cups"));
		assertFalse(top.isChosen(""));
		assertFalse(top.isChosen(null));
		final File renamed = GameCatalog.renameReplay(below, "Final");
		assertEquals(new File(this.temp, "Replay/Cups/Final" + GameReplays.EXTENSION), renamed);
		assertTrue(top.file.isFile());
	}
}
