package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MapFilesTest {
	@Test
	void absolutePathsAreFilesOfTheDevice() {
		assertTrue(MapFiles.isAbsolute("/sdcard/WC3-Android/Maps/a.w3x"));
		assertTrue(MapFiles.isAbsolute("file:///sdcard/a.w3x"));
		assertFalse(MapFiles.isAbsolute("Maps\\Custom\\a.w3x"));
		assertFalse(MapFiles.isAbsolute(null));
		// on Windows such a path begins with its drive
		assertTrue(MapFiles.isAbsolute(new java.io.File("a.w3x").getAbsolutePath()));
	}

	@Test
	void sharedStorageGoesByAllItsNames() {
		assertEquals("/storage/emulated/0/Maps/a (2).w3x", MapFiles.candidates("/sdcard/Maps/a (2).w3x").get(1));
		assertEquals("/sdcard/Maps/a.w3x", MapFiles.candidates("/storage/emulated/0/Maps/a.w3x").get(1));
		assertEquals("/sdcard/Maps/a.w3x", MapFiles.candidates(" file:///sdcard/Maps/a.w3x ").get(0));
		assertEquals(1, MapFiles.candidates("/data/local/tmp/a.w3x").size());
	}

	@Test
	void findsExistingFileOnly(@TempDir final Path dir) throws IOException {
		final Path map = Files.write(dir.resolve("m (1).w3x"), new byte[] { 1 });
		final File found = MapFiles.find(map.toString());
		assertNotNull(found);
		assertEquals(map.toFile(), found);
		assertNull(MapFiles.find(dir.resolve("none.w3x").toString()));
		assertTrue(MapFiles.describeMissing(dir.resolve("none.w3x").toString()).contains("folder exists true"));
	}

	@Test
	void aMapExtractedFromTheGameDataIsNamedAsTheGameDataNameIt() {
		final String cache = "/data/user/0/app/cache/warsmash-casc/";
		assertEquals("maps\\(2)bootybay.w3m", MapFiles.dataName(cache + "war3.w3mod/maps/(2)bootybay.w3m"));
		assertEquals("maps\\campaign\\human02.w3m",
				MapFiles.dataName(cache + "war3.w3mod/_locales/enus.w3mod/maps/campaign/human02.w3m"));
		assertEquals("Maps\\(4)LostTemple.w3m",
				MapFiles.dataName("C:\\Temp\\warsmash-casc\\War3.mpq\\Maps\\(4)LostTemple.w3m"));
		assertEquals("Maps\\(4)LostTemple.w3m", MapFiles.dataName("/tmp/RMSExtract/Maps/(4)LostTemple.w3m"));
	}

	@Test
	void otherPathsStayAsTheyAre() {
		for (final String path : new String[] { "", "Maps\\(2)BootyBay.w3m", "/sdcard/WC3-Android/Maps/Download/a.w3x",
				"C:\\Maps\\a.w3x", "/data/user/0/app/cache/warsmash-casc/war3.w3mod/fonts/a.ttf" }) {
			assertEquals(path, MapFiles.dataName(path));
		}
		assertNull(MapFiles.dataName(null));
	}
}
