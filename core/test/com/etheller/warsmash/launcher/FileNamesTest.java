package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.datasources.MapsFolderDataSource;
import com.etheller.warsmash.parsers.jass.PreloadFiles;
import com.etheller.warsmash.testing.TestArchive;
import com.etheller.warsmash.util.ManyFiles;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;

/** Names of maps, saves and replays that differ in case alone, are very long or are not written in ASCII. */
class FileNamesTest {
	private static final String KOREAN = "\uc6cc\ud06c\ub798\ud504\ud2b8";
	private static final String RUSSIAN = "\u041a\u0430\u0440\u0442\u0430";

	@TempDir
	File temp;
	private File rootBefore;
	private com.badlogic.gdx.Files filesBefore;

	@BeforeEach
	void storage() {
		this.rootBefore = StorageRoot.root();
		this.filesBefore = Gdx.files;
		Gdx.files = (com.badlogic.gdx.Files) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { com.badlogic.gdx.Files.class }, (proxy, method, args) -> new FileHandle((String) args[0]));
		StorageRoot.set(this.temp);
	}

	@AfterEach
	void storageAsBefore() {
		StorageRoot.set(this.rootBefore);
		Gdx.files = this.filesBefore;
	}

	private File file(final String path, final byte[] bytes) throws IOException {
		final File file = new File(this.temp, path);
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), bytes);
		return file;
	}

	private static File profile() {
		return CSaveStorage.profileFile("").file();
	}

	private static File saved(final String name) throws IOException {
		final File file = CSaveStorage.profileFile(name).file();
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), new byte[] { 1 });
		return file;
	}

	private boolean tellsCase() throws IOException {
		return !new File(file("Case", new byte[0]).getParentFile(), "case").exists();
	}

	private static byte[] map(final String extra) throws IOException {
		final Map<String, byte[]> files = new LinkedHashMap<>();
		files.put("war3map.w3i", MapDownloadsTest.information());
		files.put("war3map.j", ("//" + extra).getBytes(StandardCharsets.UTF_8));
		return TestArchive.archive(files);
	}

	@Test
	void aScriptFindsItsSaveUnderAnotherCase() throws IOException {
		final File save = saved("Blizzard/Zones/One.w3z");
		assertTrue(CSaveStorage.savedGame("blizzard\\zones\\ONE.w3z").exists());
		assertEquals(save.length(), CSaveStorage.savedGame("blizzard\\zones\\ONE.w3z").length());
		assertTrue(CSaveStorage.saveFolder("BLIZZARD\\zones").isDirectory());
		assertEquals("Two.w3z", CSaveStorage.savedGame("blizzard\\Zones\\Two").name());
	}

	@Test
	void savesOfNamesThatDifferInCaseStayApart() throws IOException {
		assumeTrue(tellsCase());
		saved("Game.w3z");
		saved("game.w3z");
		assertEquals(2, CSaveStorage.savedGameNames().size());
		assertEquals("Game.w3z", CSaveStorage.savedGame("Game").name());
		assertEquals("game.w3z", CSaveStorage.savedGame("game").name());
	}

	@Test
	void aMapFindsItsSaveCodeUnderAnotherCase() throws IOException {
		file("CustomMapData/Codes/Hero.txt", new byte[] { 1 });
		assertTrue(PreloadFiles.exists("codes\\hero.txt"));
		assertTrue(PreloadFiles.exists("custommapdata\\codes\\hero.txt"));
		assertFalse(PreloadFiles.exists("codes\\other.txt"));
	}

	/** Spaces before the dots hid the save from the lists, or took it out of the profile's folder. */
	@Test
	void aNameOfSpacesAndDotsStaysInItsFolder() throws IOException {
		assertEquals("hidden", CSaveStorage.safeName(" .hidden "));
		assertEquals("", CSaveStorage.safeName(" . . "));
		final File inside = CSaveStorage.savedGame(" ..\\ ..\\ ..\\gone").file();
		assertEquals(profile().getAbsoluteFile().toPath().normalize(),
				inside.getAbsoluteFile().toPath().normalize().getParent());
		assertNull(CSaveStorage.saveFolder(" ..\\ .."));
	}

	@Test
	void anImportedMapReplacesTheOneThatDiffersInCase() throws Exception {
		final File root = new File(this.temp, "content");
		assertTrue(root.mkdirs());
		final byte[] first = map("one");
		final byte[] second = map("another");
		CustomContent.importMap(root, "Big Map.w3x", new ByteArrayInputStream(first));
		assertTrue(CustomContent.wouldReplace(root, "big map.W3X"));
		final File imported = CustomContent.importMap(root, "big map.W3X ", new ByteArrayInputStream(second));
		assertArrayEquals(second, Files.readAllBytes(imported.toPath()));
		// The list opens with it chosen.
		final List<GameCatalog.MapEntry> maps = MapListCache.scan(new MapsFolderDataSource(root.toPath())).maps;
		assertEquals(CustomContent.gamePath(imported), maps.get(0).path);
		assertEquals(1, CustomContent.importedMaps(root).size());
	}

	@Test
	void mapsThatDifferInCaseAreTwoMaps() throws IOException {
		assumeTrue(tellsCase());
		final byte[] first = map("one");
		final byte[] second = map("another");
		file("data/Maps/Arena.w3x", first);
		file("data/Maps/arena.w3x", second);
		final FolderDataSource data = new FolderDataSource(new File(this.temp, "data").toPath());
		assertArrayEquals(first, bytes(data, "Maps\\Arena.w3x"));
		assertArrayEquals(second, bytes(data, "Maps/arena.w3x"));
		assertNotNull(bytes(data, "MAPS/ARENA.w3x"));
		final List<String> paths = new ArrayList<>();
		for (final GameCatalog.MapEntry entry : MapListCache.scan(data).maps) {
			paths.add(entry.path.replace('\\', '/'));
		}
		Collections.sort(paths);
		assertEquals(Arrays.asList("Maps/Arena.w3x", "Maps/arena.w3x"), paths);
	}

	private static byte[] bytes(final FolderDataSource data, final String path) throws IOException {
		try (InputStream in = data.getResourceAsStream(path)) {
			final byte[] read = com.etheller.warsmash.util.StreamBytes.readAll(in);
			assertArrayEquals(data.read(path).array(), read);
			return read;
		}
	}

	@Test
	void aListWithANameOfTwoLinesIsNotKept() throws IOException {
		final File list = new File(this.temp, "maps.txt");
		final MapListCache.Listing listing = new MapListCache.Listing(
				Arrays.asList(new GameCatalog.MapEntry("Maps\\a\tb.w3x", 2, "A", true, MapIssue.NONE)),
				new ArrayList<>(), Collections.singletonMap("Maps\\a\tb.w3x", "3:4@5"));
		MapListCache.write(list, "header", listing);
		assertNull(MapListCache.read(list, "header"));
	}

	@Test
	void aTitleOfTwoLinesIsKept() {
		final File list = new File(this.temp, "maps.txt");
		final MapListCache.Listing listing = new MapListCache.Listing(
				Arrays.asList(new GameCatalog.MapEntry("Maps\\a.w3x", 2, "A\r\nB", true, MapIssue.NONE)),
				new ArrayList<>(), new java.util.HashMap<>());
		MapListCache.write(list, "header", listing);
		assertEquals(1, MapListCache.read(list, "header").maps.size());
	}

	/** A name counts in bytes on the disk: 90 Korean letters are 270 of them, 60 are 180. */
	@Test
	void aNameNoDiskTakesIsRefusedBeforeTheCopy() {
		final String letters = String.join("", Collections.nCopies(18, KOREAN));
		assertNull(CustomContent.mapFileName(letters + ".w3x"));
		assertNull(CustomCampaigns.campaignFileName(letters + ".w3n"));
		assertNotNull(CustomContent.mapFileName(letters.substring(0, 60) + ".w3x"));
		assertNotNull(CustomContent.mapFileName(String.join("", Collections.nCopies(116, "a")) + ".w3x"));
	}

	@Test
	void namesInOtherWritingAreKept() throws Exception {
		assumeTrue(System.getProperty("sun.jnu.encoding", "").startsWith("UTF"));
		final File root = new File(this.temp, "content");
		assertTrue(root.mkdirs());
		final File imported = CustomContent.importMap(root, KOREAN + ".w3x", new ByteArrayInputStream(map("one")));
		assertEquals(KOREAN + ".w3x", imported.getName());
		saved(RUSSIAN + ".w3z");
		assertEquals(Collections.singletonList(RUSSIAN), CSaveStorage.savedGameNames());
		assertTrue(CSaveStorage.savedGame(RUSSIAN.toLowerCase(java.util.Locale.ROOT)).exists());
		file("data/Maps/" + RUSSIAN + ".w3x", map("two"));
		final FolderDataSource data = new FolderDataSource(new File(this.temp, "data").toPath());
		assertTrue(data.has("maps\\" + RUSSIAN.toUpperCase(java.util.Locale.ROOT) + ".w3x"));
		assertEquals(1, MapListCache.scan(data).maps.size());
	}

	/** On a disk that ignores case the new name is there already: it is the replay's own file. */
	@Test
	void aReplayIsRenamedToItsOwnNameInOtherCase() throws IOException {
		final File file = file("Replay/mine.wsr", new byte[] { 1 });
		final GameCatalog.ReplayEntry entry = new GameCatalog.ReplayEntry(ManyFiles.Facts.of(file));
		// A second name of the same file stands for the disk that ignores case.
		Files.createLink(new File(file.getParentFile(), "Linked.wsr").toPath(), file.toPath());
		file("Replay/Other.wsr", new byte[] { 2 });
		assertFalse(GameCatalog.replacesReplay(entry, "Linked"));
		assertTrue(GameCatalog.replacesReplay(entry, "Other"));
		assertFalse(GameCatalog.replacesReplay(entry, "New"));
		final File renamed = GameCatalog.renameReplay(entry, "Mine");
		assertEquals("Mine.wsr", renamed.getName());
		assertTrue(Arrays.asList(file.getParentFile().list()).contains("Mine.wsr"));
	}
}
