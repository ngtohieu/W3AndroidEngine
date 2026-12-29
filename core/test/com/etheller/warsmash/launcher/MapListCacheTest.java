package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

import java.util.zip.CRC32;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.DataSourceDescriptor;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.datasources.GraphicsSettings;
import com.etheller.warsmash.testing.TestArchive;
import com.etheller.warsmash.testing.Waiting;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.StringBundle;

/** The custom game list kept on disk is used while the map files are the same and made again when they change. */
class MapListCacheTest {
	@TempDir
	File temp;

	private DataTable ini(final File data) throws IOException {
		final DataTable ini = new DataTable(StringBundle.EMPTY);
		ini.readTXT(new ByteArrayInputStream(("[DataSources]\nType00=Folder\nPath00=" + data.getPath() + "\n")
				.getBytes(StandardCharsets.UTF_8)), true);
		return ini;
	}

	private static void touch(final File file, final long time) throws IOException {
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), new byte[] { 1, 2, 3 });
		file.setLastModified(time);
	}

	private List<GameCatalog.MapEntry> maps(final DataTable ini, final File data, final File list)
			throws InterruptedException {
		final GameCatalog catalog = new GameCatalog(ini, GameCatalog.dataKey(ini), new File(this.temp, "Save"),
				() -> "Player", list, Runnable::run, new FolderDataSource(data.toPath()));
		final AtomicReference<List<GameCatalog.MapEntry>> answer = new AtomicReference<>();
		final CountDownLatch done = new CountDownLatch(1);
		catalog.maps(maps -> {
			answer.set(maps);
			done.countDown();
		});
		done.await();
		catalog.close();
		return answer.get();
	}

	@Test
	void fingerprintTellsAddedRemovedAndChangedMaps() throws IOException {
		final File data = new File(this.temp, "war3.w3mod");
		touch(new File(data, "Maps/Download/a.w3x"), 1_000_000);
		final DataTable ini = ini(data);
		final String before = GameCatalog.mapFingerprint(ini);
		assertEquals(before, GameCatalog.mapFingerprint(ini));

		final File added = new File(data, "Maps/Download/b.w3m");
		touch(added, 2_000_000);
		final String withAdded = GameCatalog.mapFingerprint(ini);
		assertNotEquals(before, withAdded);

		touch(added, 3_000_000);
		assertNotEquals(withAdded, GameCatalog.mapFingerprint(ini));

		final String changed = GameCatalog.mapFingerprint(ini);
		assertTrue(added.delete());
		assertNotEquals(changed, GameCatalog.mapFingerprint(ini));
	}

	@Test
	void fingerprintIgnoresUnrelatedFoldersAndFiles() throws IOException {
		final File data = new File(this.temp, "war3.w3mod");
		touch(new File(data, "Maps/Download/a.w3x"), 1_000_000);
		final DataTable ini = ini(data);
		final String before = GameCatalog.mapFingerprint(ini);

		touch(new File(data, "_locales/enus.w3mod/units/x.mdx"), 5_000_000);
		touch(new File(this.temp, "war3.w3mod/Pack/y.dds"), 6_000_000);
		touch(new File(data, "readme.txt"), 7_000_000);
		assertTrue(new File(data, "_locales").setLastModified(9_000_000));
		assertTrue(data.setLastModified(9_500_000));
		assertEquals(before, GameCatalog.mapFingerprint(ini));
		assertTrue(new File(data, "Pack/y.dds").delete());
		assertEquals(before, GameCatalog.mapFingerprint(ini));
	}

	@Test
	void fingerprintTellsRenamedMapFolderAndMapInNewTopFolder() throws IOException {
		final File data = new File(this.temp, "war3.w3mod");
		touch(new File(data, "Maps/Download/a.w3x"), 1_000_000);
		final DataTable ini = ini(data);
		final String before = GameCatalog.mapFingerprint(ini);

		assertTrue(new File(data, "Maps/Download").renameTo(new File(data, "Maps/Custom")));
		final String renamed = GameCatalog.mapFingerprint(ini);
		assertNotEquals(before, renamed);

		touch(new File(data, "Extra/Maps/c.w3x"), 2_000_000);
		assertNotEquals(renamed, GameCatalog.mapFingerprint(ini));
	}

	@Test
	void fingerprintFollowsNoLinkRoundInACircle() throws IOException {
		final File data = new File(this.temp, "war3.w3mod");
		touch(new File(data, "Maps/Download/a.w3x"), 1_000_000);
		final DataTable ini = ini(data);
		final String before = GameCatalog.mapFingerprint(ini);
		for (int i = 0; i < 3; i++) {
			try {
				Files.createSymbolicLink(new File(data, "Maps/Download/round" + i).toPath(),
						new File(data, "Maps").toPath());
			}
			catch (final java.nio.file.FileSystemException e) {
				// Windows lets only some users make links.
				assumeTrue(false, e.getMessage());
			}
		}
		assertEquals(before, GameCatalog.mapFingerprint(ini));
		assertEquals(1, new FolderDataSource(data.toPath()).getListfile().size());
	}

	@Test
	void fingerprintTellsAMapAtAnyDepth() throws IOException {
		final File data = new File(this.temp, "war3.w3mod");
		touch(new File(data, "Maps/Download/a.w3x"), 1_000_000);
		final DataTable ini = ini(data);
		final String before = GameCatalog.mapFingerprint(ini);
		touch(new File(data, "Maps/1/2/3/4/5/6/7/8/9/10/b.w3x"), 2_000_000);
		assertNotEquals(before, GameCatalog.mapFingerprint(ini));
		assertEquals(2, new FolderDataSource(data.toPath()).getListfile().size());
	}

	@Test
	void unchangedMapsUseTheKeptListAndANewMapMakesItAgain() throws Exception {
		final File data = new File(this.temp, "war3.w3mod");
		touch(new File(data, "Maps/Download/a.w3x"), 1_000_000);
		final DataTable ini = ini(data);
		final File list = new File(this.temp, "cache/maps.txt");

		// The files here are not maps, so a scan lists nothing.
		assertTrue(maps(ini, data, list).isEmpty());

		// Put a map into the kept list as a scan would have, with the header the current files give.
		final String header = Files.readAllLines(list.toPath()).get(0);
		Files.write(list.toPath(), (header + "\nMaps/Download/a.w3x\t2\tKept\t0\tNONE\n").getBytes(StandardCharsets.UTF_8));
		final List<GameCatalog.MapEntry> kept = maps(ini, data, list);
		assertEquals(1, kept.size());
		assertEquals("Kept", kept.get(0).name);

		touch(new File(data, "Maps/Download/b.w3x"), 2_000_000);
		assertTrue(maps(ini, data, list).isEmpty());
		assertNotEquals(header, Files.readAllLines(list.toPath()).get(0));
	}

	@Test
	void aChangedDataSourceMakesTheKeptListAgain() throws Exception {
		final File first = new File(this.temp, "first.w3mod");
		final File second = new File(this.temp, "second.w3mod");
		touch(new File(first, "Maps/Download/a.w3x"), 1_000_000);
		touch(new File(second, "Maps/Download/a.w3x"), 1_000_000);
		final File list = new File(this.temp, "cache/maps.txt");
		assertTrue(maps(ini(first), first, list).isEmpty());
		final String header = Files.readAllLines(list.toPath()).get(0);
		Files.write(list.toPath(), (header + "\nMaps/Download/a.w3x\t2\tKept\t0\tNONE\n").getBytes(StandardCharsets.UTF_8));
		assertEquals(1, maps(ini(first), first, list).size());

		// The same map names, sizes and times in another folder are another game data, so the kept list is not theirs.
		assertTrue(maps(ini(second), second, list).isEmpty());
		assertNotEquals(header, Files.readAllLines(list.toPath()).get(0));
	}

	@Test
	void aMapWhoseFileIsAsKeptIsNotOpenedAgain() throws Exception {
		final File data = new File(this.temp, "war3.w3mod");
		final File a = new File(data, "Maps/Download/a.w3x");
		touch(a, 1_000_000);
		touch(new File(data, "Maps/Download/b.w3x"), 2_000_000);
		final GameCatalog.MapEntry entry = new GameCatalog.MapEntry(new File("Maps/Download/a.w3x").getPath(), 2,
				"Kept", false, MapIssue.NONE);
		final java.util.Map<String, String> stamps = new java.util.HashMap<>();
		stamps.put(entry.path, a.length() + ":" + a.lastModified() + "@x");
		final MapListCache.Listing kept = new MapListCache.Listing(java.util.Collections.singletonList(entry),
				new java.util.ArrayList<>(), stamps);
		final FolderDataSource source = new FolderDataSource(data.toPath());

		// The file b is not a map and is left out; a is not opened (it would be left out, too) but taken from the list.
		final MapListCache.Listing again = MapListCache.scan(source, kept, "x");
		assertEquals(1, again.maps.size());
		assertEquals("Kept", again.maps.get(0).name);
		assertEquals(2, again.stamps.size());

		assertTrue(MapListCache.scan(source, kept, "y").maps.isEmpty());
		assertTrue(a.setLastModified(1_500_000));
		assertTrue(MapListCache.scan(source, kept, "x").maps.isEmpty());
	}

	@Test
	void theStampsOfTheMapFilesAreKeptWithTheList() throws Exception {
		final File list = new File(this.temp, "cache/maps.txt");
		final GameCatalog.MapEntry entry = new GameCatalog.MapEntry("Maps/Download/a.w3x", 2, "Kept", true,
				MapIssue.NONE);
		final java.util.Map<String, String> stamps = new java.util.HashMap<>();
		stamps.put(entry.path, "3:1000000@x");
		stamps.put("Maps/Custom/bad.w3x", "5:7@x");
		final java.util.List<MapListCache.Skipped> skipped = new java.util.ArrayList<>();
		skipped.add(new MapListCache.Skipped("Maps/Custom/bad.w3x", MapListCache.Problem.UNREADABLE));
		MapListCache.write(list, "header", "identity",
				new MapListCache.Listing(java.util.Collections.singletonList(entry), skipped, stamps));

		final MapListCache.Listing whole = MapListCache.read(list, "header");
		assertEquals(1, whole.maps.size());
		assertEquals(stamps, whole.stamps);
		assertEquals(1, whole.skipped.size());
		assertEquals(MapListCache.Problem.UNREADABLE, whole.skipped.get(0).problem);
		// Another fingerprint in the header, but the same data: the list is used in part.
		assertEquals(null, MapListCache.read(list, "other header"));
		assertEquals(stamps, MapListCache.previous(list, "identity").stamps);
		assertEquals(null, MapListCache.previous(list, "other identity"));
	}

	private static DataTable read(final String text) throws IOException {
		final DataTable ini = new DataTable(StringBundle.EMPTY);
		ini.readTXT(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), true);
		return ini;
	}

	private static String checksum(final String facts) {
		final CRC32 crc = new CRC32();
		crc.update(facts.getBytes(StandardCharsets.UTF_8));
		return Long.toHexString(crc.getValue()) + "-" + facts.length();
	}

	/** The key as it was made while the loop went over as many numbers as the section has fields. */
	private static String keyOverFields(final DataTable ini) {
		final Element sources = ini.get("DataSources");
		final StringBuilder key = new StringBuilder();
		for (int i = 0; i < sources.size(); i++) {
			final String id = (i < 10 ? "0" : "") + i;
			key.append('|').append(sources.getField("Type" + id)).append(':').append(sources.getField("Path" + id));
		}
		return key.toString();
	}

	@Test
	void theStringsOfAConfigurationWithoutGapsStayAsTheyWere() throws Exception {
		final File data = new File(this.temp, "war3.w3mod");
		touch(new File(data, "Maps/Download/a.w3x"), 1_000_000);
		final File archive = new File(this.temp, "War3.mpq");
		touch(archive, 2_000_000);
		final File content = new File(this.temp, "content");
		assertTrue(content.mkdirs());
		final DataTable ini = read("[DataSources]\nCount=2\nType00=MPQ\nPath00=" + archive.getPath()
				+ "\nType01=Folder\nPath01=" + data.getPath() + "\nPrefixes01=\n[CustomContent]\nFolder="
				+ content.getPath() + "\n");
		assertEquals(keyOverFields(ini), GameCatalog.dataKey(ini));
		CustomContent.apply(ini);
		touch(new File(content, "Maps/Custom/b.w3x"), 3_000_000);

		assertEquals(keyOverFields(ini), GameCatalog.dataKey(ini));
		assertTrue(GameCatalog.dataKey(ini).startsWith("|MPQ:" + archive.getPath() + "|Folder:" + data.getPath()
				+ "|Maps:" + content.getPath() + "|:"), GameCatalog.dataKey(ini));
		final String archives = "\t3\t2000000\n.build.info\t0\t0\n";
		assertEquals(checksum("#0\n" + archives), MapListCache.archiveStamp(ini));
		assertEquals(checksum("#0\n" + archives + "#1\n/Maps/Download/a.w3x\t3\t1000000\n#2\n/Maps/Custom/b.w3x\t3\t3000000\n"),
				MapListCache.fingerprint(ini));

		// The folder given up leaves its number empty.
		assertTrue(CustomContent.use(ini, null, null));
		assertEquals(keyOverFields(ini), GameCatalog.dataKey(ini));
		assertEquals(checksum("#0\n" + archives + "#1\n/Maps/Download/a.w3x\t3\t1000000\n"),
				MapListCache.fingerprint(ini));
	}

	@Test
	void aSourceAfterAGapInTheNumbersIsRead() throws Exception {
		final File first = new File(this.temp, "first");
		final File last = new File(this.temp, "last");
		touch(new File(first, "Maps/a.w3x"), 1_000_000);
		touch(new File(last, "Maps/b.w3x"), 1_000_000);
		final String head = "[DataSources]\nType00=Folder\nPath00=" + first.getPath() + "\n";
		final DataTable ini = read(head + "Type12=Folder\nPath12=" + last.getPath()
				+ "\nPrefixes12=war3.w3mod,war3.w3mod\\_locales\\dede.w3mod\n");

		assertTrue(GameCatalog.dataKey(ini).endsWith("|Folder:" + last.getPath()), GameCatalog.dataKey(ini));
		assertEquals("|Folder:" + first.getPath() + "|Folder:" + last.getPath(),
				CustomContent.gameSourcesKey(ini.get("DataSources")));
		assertEquals("dede", GraphicsSettings.locale(ini));
		final List<DataSourceDescriptor> sources = new ArrayList<>();
		WarsmashGdxMapScreen.parseDataSourceDescriptors(ini, sources, new ArrayList<>());
		assertEquals(2, sources.size());

		final String before = MapListCache.fingerprint(ini);
		touch(new File(last, "Maps/c.w3x"), 1_000_000);
		assertNotEquals(before, MapListCache.fingerprint(ini));

		final File archive = new File(this.temp, "War3x.mpq");
		touch(archive, 1_000_000);
		final DataTable archives = read(head + "Type12=MPQ\nPath12=" + archive.getPath() + "\n");
		final String stamp = MapListCache.archiveStamp(archives);
		assertTrue(archive.setLastModified(2_000_000));
		assertNotEquals(stamp, MapListCache.archiveStamp(archives));

		// The player's maps go after the last source, not into the gap.
		final File content = new File(this.temp, "content");
		assertTrue(content.mkdirs());
		assertTrue(CustomContent.use(ini, null, content));
		assertEquals(content.getAbsolutePath(), ini.get("DataSources").getField("Path13"));
		CustomContent.apply(ini);
		assertEquals("", ini.get("DataSources").getField("Type14"));
	}

	/** Notes the numbers whose fields are asked for. */
	private static final class AskedSources extends Element {
		private final Set<Integer> asked = new HashSet<>();

		AskedSources(final Element sources, final DataTable ini) {
			super("DataSources", ini);
			for (final String field : sources.keySet()) {
				setField(field, sources.getField(field));
			}
			this.asked.clear();
		}

		@Override
		public String getField(final String field) {
			if (field.matches(".*[0-9]{2}")) {
				this.asked.add(Integer.parseInt(field.substring(field.length() - 2)));
			}
			return super.getField(field);
		}
	}

	@Test
	void onlyTheNumbersUpToTheLastSourceAreAskedFor() throws Exception {
		final File a = new File(this.temp, "a");
		final File b = new File(this.temp, "b");
		assertTrue(a.mkdirs());
		assertTrue(b.mkdirs());
		final DataTable ini = read("[DataSources]\nCount=2\nType00=Folder\nPath00=" + a.getPath()
				+ "\nPrefixes00=x\nProduct00=w3\nOldFormat00=0\nType02=Folder\nPath02=" + b.getPath() + "\nPrefixes02=y\n");
		final AskedSources sources = new AskedSources(ini.get("DataSources"), ini);
		ini.put("DataSources", sources);
		final Set<Integer> upToTheLast = new HashSet<>(java.util.Arrays.asList(0, 1, 2));
		final List<Runnable> loops = java.util.Arrays.asList(() -> GameCatalog.dataKey(ini),
				() -> MapListCache.fingerprint(ini), () -> MapListCache.archiveStamp(ini),
				() -> GraphicsSettings.locale(ini), () -> CustomContent.gameSourcesKey(sources),
				() -> WarsmashGdxMapScreen.parseDataSourceDescriptors(ini, new ArrayList<>(), new ArrayList<>()),
				() -> CustomContent.use(ini, null, null));
		assertAll(loops.stream().map(loop -> () -> {
			sources.asked.clear();
			loop.run();
			assertEquals(upToTheLast, sources.asked);
		}));
	}

	@Test
	void aMapPutIntoTheCustomFolderShowsWithoutARestart() throws Exception {
		final File data = new File(this.temp, "war3.w3mod");
		final File content = new File(this.temp, "content");
		touch(new File(data, "Maps/Download/a.w3x"), 1_000_000);
		assertTrue(content.mkdirs());
		final DataTable ini = read("[DataSources]\nCount=1\nType00=Folder\nPath00=" + data.getPath()
				+ "\n[CustomContent]\nFolder=" + content.getPath() + "\n");
		CustomContent.apply(ini);
		final File list = new File(this.temp, "cache/maps.txt");
		final DataSource source = WarsmashGdxMapScreen.parseDataSources(ini);
		final GameCatalog catalog = new GameCatalog(ini, GameCatalog.dataKey(ini), new File(this.temp, "Save"),
				() -> "Player", list, Runnable::run, source);
		try {
			assertEquals(0, ownMaps(catalog).size());
			// A copy on another file system: the list and the open data have both looked at the folder before.
			touch(new File(content, "Maps/Custom/new.w3x"), 1_000_000);
			assertEquals(java.util.Arrays.asList("Maps\\Custom\\new.w3x"), ownMaps(catalog));
			touch(new File(content, "Maps/Custom/Sub/deep.w3x"), 1_000_000);
			assertEquals(java.util.Arrays.asList("Maps\\Custom\\new.w3x", "Maps\\Custom\\Sub\\deep.w3x"),
					ownMaps(catalog));
			assertTrue(new File(content, "Maps/Custom/new.w3x").delete());
			assertEquals(java.util.Arrays.asList("Maps\\Custom\\Sub\\deep.w3x"), ownMaps(catalog));

			// The engine's own menu reads the same list.
			touch(new File(content, "Maps/Custom/later.w3x"), 1_000_000);
			assertEquals(2, MapListCache.load(list, ini, source).skipped.size());
		}
		finally {
			catalog.close();
		}
	}

	/** The files put in are no maps, so the list has them among the ones it opened and could not read. */
	private static List<String> ownMaps(final GameCatalog catalog) throws InterruptedException {
		final CountDownLatch done = new CountDownLatch(1);
		catalog.maps(maps -> done.countDown());
		done.await();
		final List<String> paths = new ArrayList<>();
		for (final MapListCache.Skipped skipped : catalog.skippedMaps()) {
			paths.add(skipped.path);
		}
		return paths;
	}

	private static void write(final File file, final byte[] bytes, final long time) throws IOException {
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), bytes);
		assertTrue(file.setLastModified(time));
	}

	@Test
	void fingerprintTellsAMapKeptAsAFolder() throws IOException {
		final File data = new File(this.temp, "war3.w3mod");
		touch(new File(data, "Maps/Download/a.w3x"), 1_000_000);
		final DataTable ini = ini(data);
		final String before = MapListCache.fingerprint(ini);
		final File map = new File(data, "Maps/Download/b.w3x");
		touch(new File(map, "war3map.w3i"), 1_000_000);
		String last = MapListCache.fingerprint(ini);
		assertNotEquals(before, last);
		for (final String name : new String[] { "war3map.j", "war3map.lua", "war3map.w3i" }) {
			touch(new File(map, name), 2_000_000);
			final String changed = MapListCache.fingerprint(ini);
			assertNotEquals(last, changed, name);
			last = changed;
		}
		touch(new File(map, "war3map.w3e"), 3_000_000);
		touch(new File(map, "war3mapImported/x.txt"), 3_000_000);
		assertEquals(last, MapListCache.fingerprint(ini));
		assertTrue(map.renameTo(new File(data, "Maps/Download/c.w3x")));
		assertNotEquals(last, MapListCache.fingerprint(ini));
	}

	private String listedName(final String file, final String name, final String loadingTitle, final String strings)
			throws Exception {
		final File data = new File(this.temp, "titles-" + System.nanoTime());
		write(new File(data, "Maps/" + file + "/war3map.w3i"), MapDownloadsTest.information(name, loadingTitle), 1_000_000);
		touch(new File(data, "Maps/" + file + "/war3map.j"), 1_000_000);
		if (strings != null) {
			write(new File(data, "Maps/" + file + "/war3map.wts"), strings.getBytes(StandardCharsets.UTF_8), 1_000_000);
		}
		return MapListCache.scan(new FolderDataSource(data.toPath()), null, "x").maps.get(0).name;
	}

	@Test
	void aMapNamedLikeItsFileIsListedUnderItsOwnTitle() throws Exception {
		assertEquals("The Long Road", listedName("Hill01.w3x", "hill01", "The Long Road", null));
		assertEquals("The Long Road", listedName("Hill01.w3x", "Hill01.w3x", "TRIGSTR_003",
				"STRING 3\n{\nThe Long Road\n}\n"));
		assertEquals("The Long Road", listedName("Hill01.w3x", "TRIGSTR_009", "The Long Road", null));
		assertEquals("Hill Fight", listedName("Hill01.w3x", "Hill Fight", "The Long Road", null));
		assertEquals("Hill01", listedName("Hill01.w3x", "Hill01", "", null), "a file without a title keeps its name");
	}

	@Test
	void aMapKeptAsAFolderIsReadAgainOnlyWhenItsFilesChanged() throws Exception {
		final File data = new File(this.temp, "war3.w3mod");
		final File script = new File(data, "Maps/Download/a.w3x/war3map.j");
		write(new File(data, "Maps/Download/a.w3x/war3map.w3i"), MapDownloadsTest.information(), 1_000_000);
		touch(script, 1_000_000);
		final FolderDataSource source = new FolderDataSource(data.toPath());
		final MapListCache.Listing first = MapListCache.scan(source, null, "x");
		assertEquals(1, first.maps.size());

		// A name of our own in the kept list shows whether the map was opened.
		final String path = first.maps.get(0).path;
		final MapListCache.Listing kept = new MapListCache.Listing(
				java.util.Collections.singletonList(new GameCatalog.MapEntry(path, 1, "Kept", false, MapIssue.NONE)),
				new ArrayList<>(), first.stamps);
		assertEquals("Kept", MapListCache.scan(source, kept, "x").maps.get(0).name);
		assertTrue(script.setLastModified(2_000_000));
		assertEquals("a.w3x", MapListCache.scan(source, kept, "x").maps.get(0).name);
	}

	/** The catalog's open data was asked for the maps before they were there; the engine may have kept the new list. */
	@Test
	void mapsAddedAfterTheDataWasOpenedAreListedAndCanBeRead() throws Exception {
		mapsAdded(opened -> opened);
	}

	/** As the desktop's launcher opens it. */
	@Test
	void mapsAddedAfterSharedDataWasOpenedAreListedAndCanBeRead() throws Exception {
		mapsAdded(SharedDataSource::new);
	}

	private void mapsAdded(final java.util.function.UnaryOperator<DataSource> open) throws Exception {
		final File data = new File(this.temp, "war3.w3mod");
		final File content = new File(this.temp, "content");
		assertTrue(data.mkdirs());
		assertTrue(content.mkdirs());
		final DataTable ini = read("[DataSources]\nCount=1\nType00=Folder\nPath00=" + data.getPath()
				+ "\n[CustomContent]\nFolder=" + content.getPath() + "\n");
		CustomContent.apply(ini);
		final File list = new File(this.temp, "cache/maps.txt");
		final GameCatalog catalog = new GameCatalog(ini, GameCatalog.dataKey(ini), new File(this.temp, "Save"),
				() -> "Player", list, Runnable::run, open.apply(WarsmashGdxMapScreen.parseDataSources(ini)));
		final String[] paths = { "Maps\\Custom\\a.w3x", "Maps\\b.w3x", "Maps\\Custom\\c.w3x" };
		try {
			assertTrue(listed(catalog).isEmpty());
			for (final String path : paths) {
				assertEquals(null, details(catalog, path));
			}
			write(new File(content, "Maps/Custom/a.w3x/war3map.w3i"), MapDownloadsTest.information(), 1_000_000);
			write(new File(data, "Maps/b.w3x/war3map.w3i"), MapDownloadsTest.information(), 1_000_000);
			final List<GameCatalog.MapEntry> two = listed(catalog);
			assertEquals(2, two.size());
			assertTrue(two == listed(catalog), "The same list while the files are the same");
			for (int i = 0; i < 2; i++) {
				assertEquals(1, details(catalog, paths[i]).slots.size(), paths[i]);
			}

			write(new File(content, "Maps/Custom/c.w3x/war3map.w3i"), MapDownloadsTest.information(), 1_000_000);
			final DataSource engine = WarsmashGdxMapScreen.parseDataSources(ini);
			assertEquals(3, MapListCache.load(list, ini, engine).maps.size());
			engine.close();
			assertEquals(3, listed(catalog).size());
			assertEquals(1, details(catalog, paths[2]).slots.size());
		}
		finally {
			catalog.close();
		}
	}

	/** The launcher closes its catalog before a game; nothing of its data may stay for the length of the game. */
	@Test
	void aClosedCatalogLeavesNothingOfItsData() throws Exception {
		final File data = new File(this.temp, "war3.w3mod");
		write(new File(data, "Maps/a.w3x/war3map.w3i"), MapDownloadsTest.information(), 1_000_000);
		write(new File(data, "Maps/a.w3x/war3map.w3e"), new byte[0], 1_000_000);
		write(new File(data, "Maps/a.w3x/war3map.j"), new byte[0], 1_000_000);
		final DataTable ini = read("[DataSources]\nCount=1\nType00=Folder\nPath00=" + data.getPath() + "\n");
		final DataSource source = WarsmashGdxMapScreen.parseDataSources(ini);
		final GameCatalog catalog = new GameCatalog(ini, GameCatalog.dataKey(ini), new File(this.temp, "Save"),
				() -> "Player", new File(this.temp, "cache/maps.txt"), Runnable::run, source);
		try {
			details(catalog, "Maps\\a.w3x");
			assertTrue(MapScriptCalls.keeps(source));
		}
		finally {
			catalog.close();
		}
		assertTrue(Waiting.until(() -> !MapScriptCalls.keeps(source)));
	}

	/** Other bytes of the same length and time in the map files show whether a map is opened. */
	@Test
	void mapsOnAStorageTakenOutAndPutBackAreNotOpenedAgain() throws Exception {
		final File data = new File(this.temp, "war3.w3mod");
		final File content = new File(this.temp, "content");
		final File away = new File(this.temp, "away");
		write(new File(data, "Maps/b.w3x/war3map.w3i"), MapDownloadsTest.information(), 1_000_000);
		write(new File(content, "Maps/Custom/a.w3x/war3map.w3i"), MapDownloadsTest.information(), 1_000_000);
		final DataTable ini = read("[DataSources]\nCount=1\nType00=Folder\nPath00=" + data.getPath()
				+ "\n[CustomContent]\nFolder=" + content.getPath() + "\n");
		CustomContent.apply(ini);
		final GameCatalog catalog = new GameCatalog(ini, GameCatalog.dataKey(ini), new File(this.temp, "Save"),
				() -> "Player", new File(this.temp, "cache/maps.txt"), Runnable::run,
				WarsmashGdxMapScreen.parseDataSources(ini));
		try {
			assertEquals(2, listed(catalog).size());
			assertTrue(content.renameTo(away));
			assertEquals(1, listed(catalog).size());
			write(new File(away, "Maps/Custom/a.w3x/war3map.w3i"), new byte[MapDownloadsTest.information().length],
					1_000_000);
			assertTrue(away.renameTo(content));
			assertEquals(2, listed(catalog).size());
		}
		finally {
			catalog.close();
		}
	}

	@Test
	void aStorageTakenOutWhileItsMapsAreReadLeavesNoListOfUnreadableMaps() throws Exception {
		final File data = new File(this.temp, "war3.w3mod");
		final File away = new File(this.temp, "away");
		write(new File(data, "Maps/Custom/a.w3x"), TestArchive.archive(java.util.Collections
				.singletonMap("war3map.w3i", MapDownloadsTest.information())), 1_000_000);
		final DataTable ini = ini(data);
		final File list = new File(this.temp, "cache/maps.txt");
		final MapListCache.Listing gone = MapListCache.load(list, ini, new FolderDataSource(data.toPath()) {
			@Override
			public File fileOnDisk(final String path) {
				data.renameTo(away);
				return super.fileOnDisk(path);
			}
		});
		assertEquals(0, gone.maps.size());
		assertTrue(away.renameTo(data));
		assertEquals(1, MapListCache.load(list, ini, new FolderDataSource(data.toPath())).maps.size());
	}

	private static List<GameCatalog.MapEntry> listed(final GameCatalog catalog) throws Exception {
		final java.util.concurrent.CompletableFuture<List<GameCatalog.MapEntry>> answer = new java.util.concurrent.CompletableFuture<>();
		catalog.maps(answer::complete);
		return answer.get(20, java.util.concurrent.TimeUnit.SECONDS);
	}

	private static GameCatalog.MapDetails details(final GameCatalog catalog, final String path) throws Exception {
		final java.util.concurrent.CompletableFuture<GameCatalog.MapDetails> answer = new java.util.concurrent.CompletableFuture<>();
		catalog.mapDetails(path, answer::complete);
		return answer.get(20, java.util.concurrent.TimeUnit.SECONDS);
	}
}
