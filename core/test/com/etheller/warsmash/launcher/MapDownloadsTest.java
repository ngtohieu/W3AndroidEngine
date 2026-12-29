package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.MapsFolderDataSource;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.mapsetup.MapListContainer;
import com.google.common.io.LittleEndianDataOutputStream;
import com.sun.net.httpserver.HttpServer;

/** The maps the player takes from the map sites: names, what is accepted, the limits and the unpacking. */
class MapDownloadsTest {
	@TempDir
	File temp;

	@Test
	void theNameComesFromTheAnswerThenFromTheAddressAndHasNoFolder() {
		assertEquals("Island Defense.w3x",
				MapDownloads.fileName("https://x.example/a/b", "attachment; filename=\"Island Defense.w3x\""));
		assertEquals("Wür.w3x",
				MapDownloads.fileName("https://x.example/a/b", "attachment; filename*=UTF-8''W%C3%BCr.w3x"));
		assertEquals("plain.w3m", MapDownloads.fileName("https://x.example/a/plain.w3m?token=1", null));
		assertEquals("evil.w3x", MapDownloads.fileName("https://x.example/", "attachment; filename=\"..\\..\\evil.w3x\""));
		assertEquals("passwd.w3x",
				MapDownloads.fileName("https://x.example/", "attachment; filename=\"../../etc/passwd.w3x\""));
		assertEquals("a_b_c.w3x", MapDownloads.fileName("https://x.example/", "attachment; filename=\"a:b*c.w3x\""));
		assertEquals("hidden.w3x", MapDownloads.fileName("https://x.example/", "attachment; filename=\".hidden.w3x\""));
		assertEquals("", MapDownloads.fileName("https://x.example/", null));
	}

	@Test
	void onlyMapsCampaignsAndArchivesAreInstallable() {
		assertTrue(MapDownloads.isInstallable("a.w3x"));
		assertTrue(MapDownloads.isInstallable("a.W3M"));
		assertTrue(MapDownloads.isInstallable("a.w3n"));
		assertTrue(MapDownloads.isInstallable("a.zip"));
		assertFalse(MapDownloads.isInstallable("a.exe"));
		assertFalse(MapDownloads.isInstallable("a.w3x.exe"));
		assertFalse(MapDownloads.isInstallable(".zip"));
		assertFalse(MapDownloads.isInstallable(null));
	}

	@Test
	void aMapArchiveIsToldByItsHeader() throws IOException {
		final byte[] raw = new byte[2048];
		System.arraycopy(new byte[] { 'M', 'P', 'Q', 0x1A }, 0, raw, 0, 4);
		assertTrue(MapDownloads.looksLikeMap(raw, raw.length));

		final byte[] wrapped = new byte[2048];
		System.arraycopy(new byte[] { 'H', 'M', '3', 'W' }, 0, wrapped, 0, 4);
		System.arraycopy(new byte[] { 'M', 'P', 'Q', 0x1A }, 0, wrapped, 512, 4);
		assertTrue(MapDownloads.looksLikeMap(wrapped, wrapped.length));

		final byte[] noArchive = new byte[2048];
		System.arraycopy(new byte[] { 'H', 'M', '3', 'W' }, 0, noArchive, 0, 4);
		assertFalse(MapDownloads.looksLikeMap(noArchive, noArchive.length));
		assertFalse(MapDownloads.looksLikeMap("<html>".getBytes(StandardCharsets.UTF_8), 6));
		assertFalse(MapDownloads.looksLikeMap(new byte[2], 2));
		final File file = new File(this.temp, "a.w3x");
		Files.write(file.toPath(), wrapped);
		assertTrue(MapDownloads.looksLikeMap(file));
		assertFalse(MapDownloads.looksLikeMap(new File(this.temp, "none.w3x")));
	}

	@Test
	void aFileThatIsNotAMapIsNotInstalledAndLeavesNothing() throws IOException {
		final File root = new File(this.temp, "content");
		assertTrue(root.mkdirs());
		final File html = new File(this.temp, "page.w3x");
		Files.write(html.toPath(), "<html>Cloudflare</html>".getBytes(StandardCharsets.UTF_8));
		final CustomContent.ImportException e = assertThrows(CustomContent.ImportException.class,
				() -> MapDownloads.install(root, html, "page.w3x"));
		assertEquals(CustomContent.Problem.UNREADABLE, e.problem);
		final File[] left = new File(root, CustomContent.DOWNLOAD_FOLDER).listFiles();
		assertTrue((left == null) || (left.length == 0));

		final File exe = new File(this.temp, "tool.exe");
		Files.write(exe.toPath(), new byte[] { 'M', 'Z' });
		assertEquals(CustomContent.Problem.NOT_A_MAP_NAME, assertThrows(CustomContent.ImportException.class,
				() -> MapDownloads.install(root, exe, "tool.exe")).problem);
	}

	@Test
	void anArchiveNeverWritesOutsideTheDownloadedFolder() throws IOException {
		final File root = new File(this.temp, "content");
		assertTrue(root.mkdirs());
		final File zip = new File(this.temp, "pack.zip");
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip.toPath()))) {
			out.putNextEntry(new ZipEntry("../../escaped.w3x"));
			out.write("not a map".getBytes(StandardCharsets.UTF_8));
			out.closeEntry();
			out.putNextEntry(new ZipEntry("/abs/evil.w3x"));
			out.write("not a map".getBytes(StandardCharsets.UTF_8));
			out.closeEntry();
			out.putNextEntry(new ZipEntry("readme.exe"));
			out.write("MZ".getBytes(StandardCharsets.UTF_8));
			out.closeEntry();
		}
		assertThrows(CustomContent.ImportException.class, () -> MapDownloads.install(root, zip, "pack.zip"));
		assertFalse(new File(this.temp, "escaped.w3x").exists());
		assertFalse(new File(this.temp.getParentFile(), "escaped.w3x").exists());
		assertFalse(new File(root, "evil.w3x").exists());
		assertFalse(new File(root, CustomContent.DOWNLOAD_FOLDER + "/escaped.w3x").exists());
		assertFalse(new File(this.temp, "pack.zip.entry").exists());
	}

	@Test
	void anArchiveWithNoMapInItIsRefused() throws IOException {
		final File root = new File(this.temp, "content");
		assertTrue(root.mkdirs());
		final File zip = new File(this.temp, "docs.zip");
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip.toPath()))) {
			out.putNextEntry(new ZipEntry("readme.txt"));
			out.write("hello".getBytes(StandardCharsets.UTF_8));
			out.closeEntry();
		}
		assertEquals(CustomContent.Problem.NOT_A_MAP_NAME, assertThrows(CustomContent.ImportException.class,
				() -> MapDownloads.install(root, zip, "docs.zip")).problem);
	}

	@Test
	void onlyWebAddressesOfTheSitesAreFetched() {
		assertThrows(IOException.class, () -> MapDownloads.checked("file:///etc/passwd"));
		assertThrows(IOException.class, () -> MapDownloads.checked("ftp://x.example/a.w3x"));
		assertThrows(IOException.class, () -> MapDownloads.checked("http://x.example/a.w3x"));
		assertThrows(IOException.class, () -> MapDownloads.checked("javascript:alert(1)"));
	}

	private HttpServer serve(final byte[] body, final String redirectFrom) throws IOException {
		final HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		server.createContext("/map.w3x", exchange -> {
			exchange.getResponseHeaders().add("Content-Disposition", "attachment; filename=\"Served Map.w3x\"");
			exchange.sendResponseHeaders(200, body.length);
			try (OutputStream out = exchange.getResponseBody()) {
				out.write(body);
			}
		});
		server.createContext("/go", exchange -> {
			exchange.getResponseHeaders().add("Location", "/map.w3x");
			exchange.sendResponseHeaders(302, -1);
			exchange.close();
		});
		server.start();
		return server;
	}

	@Test
	void aDownloadFollowsARedirectReportsProgressAndNamesTheFile() throws IOException {
		final byte[] body = new byte[300000];
		final HttpServer server = serve(body, null);
		try {
			final File to = new File(this.temp, "dl/x.part");
			final long[] last = new long[2];
			final String name = MapDownloads.download("http://127.0.0.1:" + server.getAddress().getPort() + "/go", null,
					to, () -> false, (done, total) -> {
						last[0] = done;
						last[1] = total;
					});
			assertEquals("Served Map.w3x", name);
			assertEquals(body.length, to.length());
			assertEquals(body.length, last[0]);
			assertEquals(body.length, last[1]);
		}
		finally {
			server.stop(0);
		}
	}

	@Test
	void aCancelledDownloadLeavesNoFile() throws IOException {
		final HttpServer server = serve(new byte[300000], null);
		try {
			final File to = new File(this.temp, "x.part");
			final AtomicBoolean stop = new AtomicBoolean(true);
			assertThrows(MapDownloads.Cancelled.class, () -> MapDownloads.download(
					"http://127.0.0.1:" + server.getAddress().getPort() + "/map.w3x", null, to, stop::get, null));
			assertFalse(to.exists());
		}
		finally {
			server.stop(0);
		}
	}

	@Test
	void aMissingPageIsAnErrorAndLeavesNoFile() throws IOException {
		final HttpServer server = serve(new byte[1], null);
		try {
			final File to = new File(this.temp, "x.part");
			assertThrows(IOException.class, () -> MapDownloads.download(
					"http://127.0.0.1:" + server.getAddress().getPort() + "/nothing", null, to, () -> false, null));
			assertFalse(to.exists());
		}
		finally {
			server.stop(0);
		}
	}

	@Test
	void theWatcherTakesAStableNewMapFileOnceAndNothingElse() throws IOException {
		final File downloads = new File(this.temp, "Downloads");
		assertTrue(downloads.mkdirs());
		final File old = new File(downloads, "old.w3x");
		Files.write(old.toPath(), new byte[] { 1, 2, 3 });
		assertTrue(old.setLastModified(System.currentTimeMillis() - 3_600_000));
		final DownloadsWatcher watcher = new DownloadsWatcher(downloads, System.currentTimeMillis());
		final File fresh = new File(downloads, "fresh.w3x");
		Files.write(fresh.toPath(), new byte[] { 1, 2, 3 });
		Files.write(new File(downloads, "notes.txt").toPath(), new byte[] { 1 });
		Files.write(new File(downloads, "tool.exe").toPath(), new byte[] { 1 });
		Files.write(new File(downloads, "half.w3x.part").toPath(), new byte[] { 1 });
		final List<File> first = watcher.poll();
		assertTrue(first.isEmpty(), "A size seen once is not stable yet");
		final List<File> second = watcher.poll();
		assertEquals(1, second.size());
		assertEquals("fresh.w3x", second.get(0).getName());
		assertTrue(watcher.poll().isEmpty());
	}

	@Test
	void theWatcherWaitsForAGrowingFile() throws IOException {
		final File downloads = new File(this.temp, "Downloads");
		assertTrue(downloads.mkdirs());
		final DownloadsWatcher watcher = new DownloadsWatcher(downloads, System.currentTimeMillis());
		final File file = new File(downloads, "grow.w3x");
		Files.write(file.toPath(), new byte[10]);
		assertTrue(watcher.poll().isEmpty());
		final ByteArrayOutputStream more = new ByteArrayOutputStream();
		more.write(new byte[20]);
		Files.write(file.toPath(), more.toByteArray());
		assertTrue(watcher.poll().isEmpty());
		assertEquals(1, watcher.poll().size());
	}
	@Test
	void aCampaignMayBeFarLargerThanAMapAndAnArchiveOrUnknownFileGetsTheCampaignLimit() {
		assertEquals(MapDownloads.MAX_BYTES, MapDownloads.limitFor("a.w3x"));
		assertEquals(MapDownloads.MAX_BYTES, MapDownloads.limitFor("a.W3M"));
		assertEquals(MapDownloads.MAX_CAMPAIGN_BYTES, MapDownloads.limitFor("Story.w3n"));
		assertEquals(MapDownloads.MAX_CAMPAIGN_BYTES, MapDownloads.limitFor("pack.zip"));
		assertEquals(MapDownloads.MAX_CAMPAIGN_BYTES, MapDownloads.limitFor(""));
		assertTrue(MapDownloads.MAX_CAMPAIGN_BYTES > (1L << 30), "The biggest campaigns are close to a gigabyte");
	}

	@Test
	void aCampaignOverTheMapLimitIsReadAsACampaignWhileAMapOfThatSizeIsRefused() throws IOException {
		final File root = new File(this.temp, "content");
		assertTrue(root.mkdirs());
		final File big = new File(this.temp, "big.part");
		try (java.io.RandomAccessFile file = new java.io.RandomAccessFile(big, "rw")) {
			file.setLength(MapDownloads.MAX_BYTES + 4096);
		}
		assertEquals(CustomContent.Problem.UNREADABLE, assertThrows(CustomContent.ImportException.class,
				() -> MapDownloads.install(root, big, "Big Story.w3n")).problem, "Reaches the campaign check");
		assertEquals(CustomContent.Problem.IO, assertThrows(CustomContent.ImportException.class,
				() -> MapDownloads.install(root, big, "Big Map.w3x")).problem, "A map has the smaller limit");
		assertFalse(new File(root, CustomCampaigns.FOLDER + "/Big Story.w3n").exists());
	}

	@Test
	void theLimitOfADownloadIsTheCallersAndAnOverlargeOneLeavesNoFile() throws IOException {
		final HttpServer server = serve(new byte[300000], null);
		try {
			final File to = new File(this.temp, "x.part");
			final String address = "http://127.0.0.1:" + server.getAddress().getPort() + "/map.w3x";
			assertThrows(IOException.class, () -> MapDownloads.download(address, null, to, () -> false, null, 1000));
			assertFalse(to.exists());
			assertEquals("Served Map.w3x",
					MapDownloads.download(address, null, to, () -> false, null, MapDownloads.MAX_CAMPAIGN_BYTES));
			assertEquals(300000, to.length());
		}
		finally {
			server.stop(0);
		}
	}

	@Test
	void aNameWithNoExtensionIsFetchedAndTypedByItsBytes() throws IOException {
		assertTrue(MapDownloads.isWorthFetching("download"));
		assertTrue(MapDownloads.isWorthFetching(""));
		assertTrue(MapDownloads.isWorthFetching("Story.w3n"));
		assertFalse(MapDownloads.isWorthFetching("tool.exe"));
		assertFalse(MapDownloads.isWorthFetching("readme.pdf"));
		assertFalse(MapDownloads.isWorthFetching(null));
		final File zip = new File(this.temp, "unnamed");
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip.toPath()))) {
			out.putNextEntry(new ZipEntry("a.w3n"));
			out.write(1);
			out.closeEntry();
		}
		assertEquals("unnamed.zip", MapDownloads.typedName(zip, "unnamed"));
		final byte[] mpq = new byte[1024];
		mpq[0] = 'M';
		mpq[1] = 'P';
		mpq[2] = 'Q';
		mpq[3] = 0x1A;
		final File archive = new File(this.temp, "archive");
		Files.write(archive.toPath(), mpq);
		assertEquals("archive.w3x", MapDownloads.typedName(archive, "archive"), "Not a campaign, so a map");
		final File text = new File(this.temp, "text");
		Files.write(text.toPath(), "hello".getBytes(StandardCharsets.UTF_8));
		assertEquals("text", MapDownloads.typedName(text, "text"));
		assertEquals("Story.w3n", MapDownloads.typedName(text, "Story.w3n"));
		assertEquals("tool.exe", MapDownloads.typedName(text, "tool.exe"));
	}

	@Test
	void aRarOrSevenZipArchiveIsKnownAsOneTheLauncherCannotOpen() {
		assertTrue(MapDownloads.isUnsupportedArchive("Campaign.rar"));
		assertTrue(MapDownloads.isUnsupportedArchive("Campaign.7Z"));
		assertFalse(MapDownloads.isUnsupportedArchive("Campaign.zip"));
		assertFalse(MapDownloads.isUnsupportedArchive("Campaign.w3n"));
		assertFalse(MapDownloads.isInstallable("Campaign.rar"));
	}

	private byte[] zipOf(final String entry, final byte[] content) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ZipOutputStream out = new ZipOutputStream(bytes)) {
			out.putNextEntry(new ZipEntry(entry));
			out.write(content);
			out.closeEntry();
		}
		return bytes.toByteArray();
	}

	@Test
	void anArchiveInsideAnArchiveIsOpenedTwoLevelsDeepButNoFurther() throws IOException {
		final File root = new File(this.temp, "content");
		assertTrue(root.mkdirs());
		final byte[] story = "campaign".getBytes(StandardCharsets.UTF_8);
		// The campaign is not valid, so a campaign that was reached is told as unreadable, one that was not as no map.
		final byte[] deep = zipOf("c.zip", zipOf("b.zip", zipOf("a.zip", zipOf("Story.w3n", story))));
		final File reached = new File(this.temp, "reached.zip");
		Files.write(reached.toPath(), zipOf("b.zip", zipOf("a.zip", zipOf("Story.w3n", story))));
		assertEquals(CustomContent.Problem.UNREADABLE, assertThrows(CustomContent.ImportException.class,
				() -> MapDownloads.install(root, reached, "reached.zip")).problem);
		final File tooDeep = new File(this.temp, "deep.zip");
		Files.write(tooDeep.toPath(), deep);
		assertEquals(CustomContent.Problem.NOT_A_MAP_NAME, assertThrows(CustomContent.ImportException.class,
				() -> MapDownloads.install(root, tooDeep, "deep.zip")).problem);
	}

	@Test
	void anArchiveWithAMapAndACampaignTriesEachInItsOwnPlace() throws IOException {
		final File root = new File(this.temp, "content");
		assertTrue(root.mkdirs());
		final File zip = new File(this.temp, "both.zip");
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip.toPath()))) {
			out.putNextEntry(new ZipEntry("Map.w3x"));
			out.write("not a map".getBytes(StandardCharsets.UTF_8));
			out.closeEntry();
			out.putNextEntry(new ZipEntry("docs/Story.w3n"));
			out.write("not a campaign".getBytes(StandardCharsets.UTF_8));
			out.closeEntry();
		}
		// Neither is valid, so both are refused and nothing is kept in either folder or half written.
		assertThrows(CustomContent.ImportException.class, () -> MapDownloads.install(root, zip, "both.zip"));
		assertTrue(CustomCampaigns.list(root).isEmpty());
		final File[] left = new File(root, CustomCampaigns.FOLDER).listFiles();
		assertTrue((left == null) || (left.length == 0));
	}

	/** The map information of the oldest format, with one player. */
	static byte[] information() throws IOException {
		return information("", "");
	}

	/** The same with a name and a title of the loading screen. */
	static byte[] information(final String name, final String loadingTitle) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final LittleEndianDataOutputStream out = new LittleEndianDataOutputStream(bytes);
		out.writeInt(18);
		out.write(new byte[8]);
		out.write((name + "\0").getBytes(StandardCharsets.UTF_8));
		out.write(new byte[3]); // author, description, players
		out.write(new byte[(8 * 4) + (4 * 4) + (2 * 4) + 4]);
		out.write('L');
		out.write(new byte[4 + 1]);
		out.write((loadingTitle + "\0").getBytes(StandardCharsets.UTF_8));
		out.write(new byte[1 + 4 + 3]);
		out.writeInt(1);
		out.write(new byte[(4 * 4) + 1 + (4 * 4)]);
		out.write(new byte[4 * 4]);
		return bytes.toByteArray();
	}

	private File zip(final String name, final Object... entries) throws IOException {
		final File zip = new File(this.temp, name);
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip.toPath()))) {
			for (int i = 0; i < entries.length; i += 2) {
				out.putNextEntry(new ZipEntry((String) entries[i]));
				out.write(entries[i + 1] instanceof byte[] ? (byte[]) entries[i + 1]
						: ((String) entries[i + 1]).getBytes(StandardCharsets.UTF_8));
				out.closeEntry();
			}
		}
		return zip;
	}

	private File content() {
		final File root = new File(this.temp, "content");
		assertTrue(root.isDirectory() || root.mkdirs());
		return root;
	}

	private static String text(final File file) throws IOException {
		return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
	}

	private void assertDownloaded(final String... names) {
		final String[] left = new File(content(), CustomContent.DOWNLOAD_FOLDER).list();
		assertEquals(new HashSet<>(Arrays.asList(names)),
				new HashSet<>(Arrays.asList(left == null ? new String[0] : left)));
	}

	@Test
	void aMapKeptAsAFolderIsInstalledAsThatFolder() throws IOException {
		final File zip = zip("pack.zip", "pack/A.w3x/war3map.j", "script", "pack/A.w3x/war3map.w3i", information(),
				"pack\\A.w3x\\war3mapImported\\x.txt", "import", "pack\\A.w3x\\empty\\", "", "pack/readme.txt",
				"read me");
		final List<MapDownloads.Installed> made = MapDownloads.install(content(), zip, "pack.zip");
		assertEquals(1, made.size());
		assertFalse(made.get(0).campaign);
		assertEquals("Maps\\Custom\\Downloaded\\A.w3x", made.get(0).gamePath());
		assertDownloaded("A.w3x");
		final File map = made.get(0).file;
		assertEquals("script", text(new File(map, "war3map.j")));
		assertEquals("import", text(new File(map, "war3mapImported/x.txt")));
		assertEquals(3, map.list().length);

		// The list of the custom games knows it by the path the launcher remembers.
		final MapsFolderDataSource data = new MapsFolderDataSource(content().toPath());
		assertTrue(MapListContainer.listedMaps(data).contains(made.get(0).gamePath()));
		data.close();
	}

	@Test
	void aNewCopyOfAMapFolderReplacesTheOldOneWhole() throws IOException {
		MapDownloads.install(content(), zip("a.zip", "A.w3x/war3map.w3i", information(), "A.w3x/old.txt", "old"), "a.zip");
		final File map = new File(content(), CustomContent.DOWNLOAD_FOLDER + "/A.w3x");
		// A damaged one leaves the one that is there.
		assertThrows(CustomContent.ImportException.class, () -> MapDownloads.install(content(),
				zip("b.zip", "A.w3x/war3map.w3i", "damaged", "A.w3x/new.txt", "new"), "b.zip"));
		assertEquals("old", text(new File(map, "old.txt")));
		assertDownloaded("A.w3x");
		MapDownloads.install(content(), zip("c.zip", "A.w3x/war3map.w3i", information(), "A.w3x/new.txt", "new"), "c.zip");
		assertFalse(new File(map, "old.txt").exists());
		assertEquals("new", text(new File(map, "new.txt")));
		assertDownloaded("A.w3x");

		// So does an archive of the name that proves to be no map.
		final byte[] raw = new byte[2048];
		System.arraycopy(new byte[] { 'M', 'P', 'Q', 0x1A }, 0, raw, 0, 4);
		final File packed = new File(this.temp, "A.w3x");
		Files.write(packed.toPath(), raw);
		assertThrows(CustomContent.ImportException.class, () -> MapDownloads.install(content(), packed, "A.w3x"));
		assertEquals("new", text(new File(map, "new.txt")));
		assertDownloaded("A.w3x");
	}

	@Test
	void theOldMapSurvivesAnInstallThatWasInterrupted() throws IOException {
		final long daysAgo = System.currentTimeMillis() - (3L * 24 * 60 * 60 * 1000);
		MapDownloads.install(content(), zip("a.zip", "A.w3x/war3map.w3i", information(), "A.w3x/old.txt", "old"), "a.zip");
		final File map = new File(content(), CustomContent.DOWNLOAD_FOLDER + "/A.w3x");
		assertTrue(map.setLastModified(daysAgo));
		// The app is killed after the old map was set aside and before the new one took its place.
		final File aside = MapDownloads.setAside(map);
		assertFalse(map.exists());
		final File damaged = zip("b.zip", "A.w3x/war3map.w3i", "damaged");
		assertThrows(CustomContent.ImportException.class, () -> MapDownloads.install(content(), damaged, "b.zip"));
		assertEquals("old", text(new File(aside, "old.txt")));

		// Days later nobody can still be replacing it, so it goes back.
		assertTrue(aside.setLastModified(daysAgo));
		assertThrows(CustomContent.ImportException.class, () -> MapDownloads.install(content(), damaged, "b.zip"));
		assertEquals("old", text(new File(map, "old.txt")));
		assertDownloaded("A.w3x");

		// Where a new map took its place it is rubbish.
		final File replaced = MapDownloads.setAside(map);
		MapDownloads.install(content(), zip("c.zip", "A.w3x/war3map.w3i", information(), "A.w3x/new.txt", "new"), "c.zip");
		assertTrue(replaced.setLastModified(daysAgo));
		MapDownloads.install(content(), zip("d.zip", "A.w3x/war3map.w3i", information(), "A.w3x/newer.txt", "new"), "d.zip");
		assertTrue(new File(map, "newer.txt").exists());
		assertDownloaded("A.w3x");
	}

	@Test
	void aMapFolderWithAPathThatLeadsOutOfItIsRefusedWhole() throws IOException {
		for (final String path : new String[] { "../x", "a/../../x", "/x", "a//x", "./x", "...", "1/2/3/4/5/6/7/8/9" }) {
			final File zip = zip("bad.zip", "A.w3x/war3map.w3i", information(), "A.w3x/" + path, "x", "B.w3x/war3map.w3i",
					information());
			final List<MapDownloads.Installed> made = MapDownloads.install(content(), zip, "bad.zip");
			assertEquals(1, made.size(), path);
			assertEquals("B.w3x", made.get(0).name());
			assertDownloaded("B.w3x");
			assertFalse(new File(content(), "Maps/Custom/x").exists());
			assertEquals(CustomContent.Problem.UNREADABLE,
					assertThrows(CustomContent.ImportException.class, () -> MapDownloads.install(content(),
							zip("only.zip", "A.w3x/war3map.w3i", information(), "A.w3x/" + path, "x"), "only.zip")).problem);
		}
		final File deep = zip("deep.zip", "A.w3x/war3map.w3i", information(), "A.w3x/1/2/3/4/5/6/7/8", "x");
		assertEquals("A.w3x", MapDownloads.install(content(), deep, "deep.zip").get(0).name());
	}

	@Test
	void theFilesOfAMapFolderCountForTheLimitOfTheArchive() throws IOException {
		final File zip = zip("big.zip", "A.w3x/war3map.w3i", information(), "A.w3x/war3map.j", new byte[100_000]);
		assertThrows(IOException.class, () -> MapDownloads.install(content(), zip, "big.zip", 100_000));
		assertDownloaded();
		assertEquals(1, MapDownloads.install(content(), zip, "big.zip", 200_000).size());
	}

	/** Without the map information a folder is only a folder, and the files in it are looked at by their names. */
	@Test
	void aFolderNamedLikeAMapWithoutItsInformationIsHandledByTheNamesInIt() throws IOException {
		assertEquals(CustomContent.Problem.NOT_A_MAP_NAME, assertThrows(CustomContent.ImportException.class,
				() -> MapDownloads.install(content(), zip("a.zip", "A.w3x/war3map.j", "script"), "a.zip")).problem);
		assertEquals(CustomContent.Problem.UNREADABLE, assertThrows(CustomContent.ImportException.class,
				() -> MapDownloads.install(content(), zip("b.zip", "A.w3x/B.w3x", "no map"), "b.zip")).problem);
		assertDownloaded();
	}

	@Test
	void aMapFolderOfAnArchiveInsideAnArchiveIsInstalled() throws IOException {
		final File inner = zip("inner.zip", "A.w3m/war3map.w3i", information());
		final File outer = zip("outer.zip", "inner.zip", Files.readAllBytes(inner.toPath()));
		assertEquals("A.w3m", MapDownloads.install(content(), outer, "outer.zip").get(0).name());
	}

	/** Only FileReplace tries again while Windows refuses a move because a virus scanner has the file open. */
	@Test
	void aMapIsMovedIntoPlaceThroughTheMoveThatWaitsForAScanner() throws Exception {
		for (final Class<?> type : new Class<?>[] { MapDownloads.class, CustomContent.class }) {
			final String source = new String(Files.readAllBytes(
					Paths.get("src", (type.getName().replace('.', '/') + ".java").split("/"))), StandardCharsets.UTF_8);
			assertFalse(source.contains("Files.move("), type.getName());
			assertFalse(source.contains(".renameTo("), type.getName());
		}
	}
}
