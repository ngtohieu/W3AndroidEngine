package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class KeptFolderTest {
	@TempDir
	File temp;

	private File kept() {
		return new File(this.temp, "no_backup");
	}

	private File cache() {
		return new File(this.temp, "cache");
	}

	private static void write(final File file) throws IOException {
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), new byte[] { 1 });
	}

	@Test
	void aFolderOfTheCacheIsMovedOnceAndOutlivesAnEmptiedCache() throws IOException {
		write(new File(cache(), "skin/classic/STAMP"));
		final File folder = KeptFolder.of(kept(), cache(), "skin");
		assertEquals(new File(kept(), "skin"), folder);
		assertTrue(new File(folder, "classic/STAMP").isFile());
		assertFalse(new File(cache(), "skin").exists());
	}

	@Test
	void aLeftoverBesideAKeptFolderIsDropped() throws IOException {
		write(new File(kept(), "skin/new"));
		write(new File(cache(), "skin/old/deeper"));
		KeptFolder.of(kept(), cache(), "skin");
		assertTrue(new File(kept(), "skin/new").isFile());
		assertFalse(new File(kept(), "skin/old").exists());
		assertFalse(new File(cache(), "skin").exists());
	}

	@Test
	void nothingIsMadeWhereThereWasNothing() {
		assertFalse(KeptFolder.of(kept(), cache(), "skin").exists());
	}
}
