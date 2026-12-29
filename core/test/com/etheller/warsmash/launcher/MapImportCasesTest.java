package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Maps from anywhere: archives that are damaged, lie or hold a name twice, and names no file system takes. */
class MapImportCasesTest {
	@TempDir
	File temp;
	private File content;

	@BeforeEach
	void content() {
		this.content = new File(this.temp, "content");
		this.content.mkdirs();
	}

	/** A map that opens, with a script of random length and content so that it cannot be packed. */
	private static byte[] map(final int seed) throws IOException {
		final Map<String, byte[]> files = new LinkedHashMap<>();
		files.put("war3map.w3i", MapDownloadsTest.information());
		final byte[] script = new byte[2000];
		new java.util.Random(seed).nextBytes(script);
		files.put("war3map.j", script);
		return com.etheller.warsmash.testing.TestArchive.archive(files);
	}

	private static byte[] zip(final Charset names, final Object... entries) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ZipOutputStream out = new ZipOutputStream(bytes, names)) {
			for (int i = 0; i < entries.length; i += 2) {
				out.putNextEntry(new ZipEntry((String) entries[i]));
				out.write((byte[]) entries[i + 1]);
				out.closeEntry();
			}
		}
		return bytes.toByteArray();
	}

	private static byte[] zip(final Object... entries) throws IOException {
		return zip(StandardCharsets.UTF_8, entries);
	}

	private List<MapDownloads.Installed> install(final byte[] archive) throws IOException {
		final File folder = new File(this.temp, "download");
		folder.mkdirs();
		final File file = new File(folder, "pack.zip");
		Files.write(file.toPath(), archive);
		try {
			return MapDownloads.install(this.content, file, "pack.zip");
		}
		finally {
			assertEquals("[pack.zip]", Arrays.toString(folder.list()));
		}
	}

	private String[] downloaded() {
		final String[] names = new File(this.content, CustomContent.DOWNLOAD_FOLDER).list();
		if (names != null) {
			Arrays.sort(names);
		}
		return names == null ? new String[0] : names;
	}

	private byte[] downloaded(final String name) throws IOException {
		return Files.readAllBytes(new File(this.content, CustomContent.DOWNLOAD_FOLDER + "/" + name).toPath());
	}

	@Test
	void anArchiveWithADamagedEndInstallsNothing() throws IOException {
		install(zip("One.w3x", map(1)));
		final byte[] whole = zip("One.w3x", map(2), "Two.w3x", map(3), "folder/Three.w3x/war3map.w3i",
				MapDownloadsTest.information());
		// In the last file, between the last file and the directory, and in the directory's end.
		final int directory = ByteBuffer.wrap(whole).order(ByteOrder.LITTLE_ENDIAN).getInt(whole.length - 6);
		for (final int length : new int[] { directory - 10, directory, whole.length - 10 }) {
			assertThrows(IOException.class, () -> install(Arrays.copyOf(whole, length)), "cut at " + length);
			assertArrayEquals(new String[] { "One.w3x" }, downloaded(), "cut at " + length);
			assertArrayEquals(map(1), downloaded("One.w3x"));
		}
		assertEquals(3, install(whole).size());
		assertArrayEquals(map(2), downloaded("One.w3x"));
	}

	@Test
	void twoMapsOfOneNameInAnArchiveAreBothKeptAndACopyIsNot() throws IOException {
		final byte[] archive = zip("old/Arena.w3x", map(1), "new/Arena.w3x", map(2), "again/arena.W3X", map(1),
				"open/Arena.w3x/war3map.w3i", MapDownloadsTest.information());
		for (int i = 0; i < 2; i++) {
			assertEquals(3, install(archive).size());
			assertArrayEquals(new String[] { "Arena (2).w3x", "Arena (3).w3x", "Arena.w3x" }, downloaded());
			assertArrayEquals(map(1), downloaded("Arena.w3x"));
			assertArrayEquals(map(2), downloaded("Arena (2).w3x"));
		}
	}

	@Test
	void anArchiveThatStatesAHugeSizeIsRefusedBeforeItIsUnpacked() throws IOException {
		final byte[] archive = zip("One.w3x", map(1), "Two.w3x", map(2));
		final int directory = ByteBuffer.wrap(archive).order(ByteOrder.LITTLE_ENDIAN).getInt(archive.length - 6);
		// The unpacked size of the first file, 24 bytes into its entry of the directory.
		ByteBuffer.wrap(archive).order(ByteOrder.LITTLE_ENDIAN).putInt(directory + 24, 0xF0000000);
		assertThrows(IOException.class, () -> install(archive));
		assertEquals(0, downloaded().length);
	}

	@Test
	void anArchiveWithNamesInAnOldWritingIsInstalled() throws IOException {
		// "map" in Russian as a Russian Windows wrote it, which is no UTF-8.
		final byte[] archive = zip(Charset.forName("windows-1251"), "\u043a\u0430\u0440\u0442\u0430/One.w3x", map(1),
				"\u043a\u0430\u0440\u0442\u0430/readme.txt", new byte[10]);
		assertEquals(1, install(archive).size());
		assertArrayEquals(map(1), downloaded("One.w3x"));
	}

	@Test
	void aFileThatIsNoArchiveInsideAnArchiveCostsOnlyItself() throws IOException {
		assertEquals(1, install(zip("a.zip", new byte[50], "One.w3x", map(1))).size());
		assertThrows(CustomContent.ImportException.class, () -> install(zip("a.zip", new byte[50])));
	}

	@Test
	void namesNoFileSystemTakesAreMadeGood() {
		assertEquals("_aux.w3x", CustomContent.mapFileName("aux.w3x"));
		assertEquals("_Con.v2.w3m", CustomContent.mapFileName("maps/Con.v2.w3m"));
		assertEquals("_COM1.w3n", CustomCampaigns.campaignFileName("COM1.w3n"));
		assertEquals("Console.w3x", CustomContent.mapFileName("Console.w3x"));
		assertEquals("a_b_c.w3x", CustomContent.mapFileName("a\u007fb\ud83dc.w3x"));
		assertEquals("\ud83d\ude00 \u5730\u56fe.w3x", CustomContent.mapFileName("\ud83d\ude00 \u5730\u56fe.w3x"));
		assertEquals("_nul", MapDownloads.clean("a/nul"));
	}

	@Test
	void aMapReplacesTheUnpackedOneOfItsNameOnlyWhenItIsGood() throws IOException {
		final File unpacked = new File(this.content, CustomContent.IMPORT_FOLDER + "/Arena.w3x");
		unpacked.mkdirs();
		Files.write(new File(unpacked, "war3map.w3i").toPath(), MapDownloadsTest.information());
		assertTrue(CustomContent.wouldReplace(this.content, "arena.w3x"));
		assertThrows(CustomContent.ImportException.class, () -> CustomContent.importMap(this.content, "Arena.w3x",
				new ByteArrayInputStream(new byte[100])));
		assertTrue(unpacked.isDirectory());
		CustomContent.importMap(this.content, "Arena.w3x", new ByteArrayInputStream(map(1)));
		assertArrayEquals(map(1), Files.readAllBytes(unpacked.toPath()));
		assertEquals(1, unpacked.getParentFile().listFiles(file -> !file.isDirectory()).length);
	}

	private String same(final String name, final byte[] picked, final long size) throws IOException {
		return CustomContent.sameMap(this.content, name, () -> new ByteArrayInputStream(picked), size);
	}

	@Test
	void aPickedMapThatIsThereUnderAnotherNameIsThatOne() throws IOException {
		assertNull(same("Arena.w3x", map(1), -1));
		final File folder = new File(this.content, "Maps/My Pack/Duels");
		folder.mkdirs();
		Files.write(new File(folder, "Old Arena.w3x").toPath(), map(1));
		CustomContent.importMap(this.content, "Arena.w3x", new ByteArrayInputStream(map(2)));
		for (final long size : new long[] { -1, map(1).length }) {
			assertEquals("Maps\\My Pack\\Duels\\Old Arena.w3x", same("Best Arena.w3x", map(1), size));
			// Also where the name is taken by another map, before the question whether to replace that one.
			assertEquals("Maps\\My Pack\\Duels\\Old Arena.w3x", same("arena.w3x", map(1), size));
			assertEquals("Maps\\Custom\\Arena.w3x", same("Arena (1).w3x", map(2), size));
			// The same map under its own name needs no import either.
			assertEquals("Maps\\Custom\\Arena.w3x", same("ARENA.w3x", map(2), size));
			assertNull(same("notes.txt", map(2), size));
		}
		// The one of the picked name comes before a copy under another.
		Files.write(new File(folder, "Arena.w3x").toPath(), map(2));
		new File(this.content, "Maps/Aaa").mkdirs();
		Files.write(new File(this.content, "Maps/Aaa/Arena.w3x").toPath(), map(2));
		assertEquals("Maps\\Custom\\Arena.w3x", same("Arena.w3x", map(2), -1));
		final byte[] changed = map(1);
		changed[changed.length - 1]++;
		assertNull(same("Best Arena.w3x", changed, changed.length));
		// No map of its size is there: the file, which may be large and far away, is not read for it.
		assertNull(CustomContent.sameMap(this.content, "Big.w3x", () -> {
			throw new IOException("read");
		}, 5));
	}

	@Test
	void anAppThatNoLongerGivesThePickedMapAwayFailsTheImport() throws IOException {
		final File folder = new File(this.content, "Maps");
		folder.mkdirs();
		Files.write(new File(folder, "Arena.w3x").toPath(), map(1));
		assertThrows(IOException.class, () -> CustomContent.sameMap(this.content, "Other.w3x", () -> {
			throw new SecurityException("signed out");
		}, -1));
	}

	/** The list knows the map by the path the import answers with. */
	@Test
	void theMapThatIsThereIsChosenInTheList() throws IOException {
		final File folder = new File(this.content, "Maps/Pack");
		folder.mkdirs();
		Files.write(new File(folder, "Old.w3x").toPath(), map(1));
		final String path = same("New.w3x", map(1), -1);
		final com.etheller.warsmash.datasources.DataSource data = new com.etheller.warsmash.datasources.MapsFolderDataSource(
				this.content.toPath());
		assertTrue(data.getListfile().contains(path), data.getListfile().toString());
	}

	@Test
	void anUnpackedMapThatAStoppedImportSetAsideComesBack() throws IOException {
		final File map = new File(this.content, CustomContent.IMPORT_FOLDER + "/Arena.w3x");
		map.mkdirs();
		Files.write(new File(map, "war3map.w3i").toPath(), MapDownloadsTest.information());
		final File aside = MapDownloads.setAside(map);
		aside.setLastModified(System.currentTimeMillis() - (48L * 60 * 60 * 1000));
		assertThrows(CustomContent.ImportException.class, () -> CustomContent.importMap(this.content, "Arena.w3x",
				new ByteArrayInputStream(new byte[100])));
		assertTrue(new File(map, "war3map.w3i").isFile());
		assertEquals(1, map.getParentFile().list((folder, name) -> name.startsWith("Arena")).length);
	}

	@Test
	void theMapOfTheNameIsThereAtEveryMomentOfItsReplacement() throws Exception {
		final File map = CustomContent.importMap(this.content, "Arena.w3x", new ByteArrayInputStream(map(1)));
		final AtomicBoolean done = new AtomicBoolean();
		final AtomicBoolean missed = new AtomicBoolean();
		final Thread watch = new Thread(() -> {
			while (!done.get()) {
				if (!map.exists()) {
					missed.set(true);
				}
			}
		});
		watch.start();
		for (int i = 0; i < 300; i++) {
			CustomContent.importMap(this.content, "Arena.w3x", new ByteArrayInputStream(map(i)));
		}
		done.set(true);
		watch.join();
		assertTrue(!missed.get(), "the map was gone for a moment");
	}

	@Test
	void aSourceThatEndsInTheMiddleLeavesTheMapOfItsName() throws IOException {
		final File map = CustomContent.importMap(this.content, "Arena.w3x", new ByteArrayInputStream(map(1)));
		final byte[] other = map(2);
		final InputStream vanishing = new InputStream() {
			private int at;

			@Override
			public int read() throws IOException {
				if (this.at > (other.length / 2)) {
					throw new IOException("the card was taken out");
				}
				return other[this.at++] & 0xFF;
			}
		};
		assertThrows(CustomContent.ImportException.class,
				() -> CustomContent.importMap(this.content, "Arena.w3x", vanishing, other.length));
		assertThrows(CustomContent.ImportException.class, () -> CustomContent.importMap(this.content, "Arena.w3x",
				new ByteArrayInputStream(Arrays.copyOf(other, other.length / 2)), other.length));
		assertNotNull(map);
		assertArrayEquals(map(1), Files.readAllBytes(map.toPath()));
		assertEquals(1, map.getParentFile().listFiles(File::isFile).length);
	}
}
