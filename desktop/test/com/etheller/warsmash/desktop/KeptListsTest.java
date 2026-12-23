package com.etheller.warsmash.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.datasources.FolderIndexStore;
import com.etheller.warsmash.launcher.MapListCache;

/** The desktop keeps the list of a large data folder for its next start, as Android does. */
class KeptListsTest {
	@TempDir
	File temp;

	@AfterEach
	void keepNone() {
		FolderIndexStore.use(null);
		MapListCache.setShared(null);
	}

	@Test
	void theListOfALargeFolderIsKeptBesideTheMapList() throws Exception {
		final File data = new File(this.temp, "data");
		for (int i = 0; i < 1000; i++) {
			final File file = new File(data, "units/u" + (i / 50) + "/f" + i + ".txt");
			file.getParentFile().mkdirs();
			assertTrue(file.createNewFile());
		}
		final long before = System.currentTimeMillis() - 60_000;
		for (final File folder : new File(data, "units").listFiles()) {
			folder.setLastModified(before);
		}
		new File(data, "units").setLastModified(before);
		data.setLastModified(before);
		DesktopLauncher.keepListsIn(new File(this.temp, "Logs/launcher-maps.txt"));
		assertEquals(1000, new FolderDataSource(data.toPath()).getListfile().size());
		final String[] kept = new File(this.temp, "Logs/folder-index").list();
		assertEquals(1, kept == null ? 0 : kept.length);
		assertTrue(Files.size(new File(this.temp, "Logs/folder-index/" + kept[0]).toPath()) > 1000);
	}
}
