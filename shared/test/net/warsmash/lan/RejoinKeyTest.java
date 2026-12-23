package net.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.security.SecureRandom;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.warsmash.lan.maps.LanMapIndex;

/** Another process is writing the same file: what stands under a plain temporary name is not this one's. */
class RejoinKeyTest {
	@TempDir
	File folder;

	@Test
	void aKeyIsStoredWhileAnotherProcessStoresIt() throws IOException {
		final File file = new File(this.folder, "a.key");
		assertTrue(new File(this.folder, "a.key.tmp/other").mkdirs());
		final RejoinKey key = RejoinKey.create(7, new SecureRandom()).withHost("10.0.0.2:6112");
		key.save(file);
		assertEquals(key.serialize(), RejoinKey.load(file).serialize());
		assertEquals(2, this.folder.list().length);
	}

	@Test
	void aKeyStoredWhileTheClockWasNotSetIsStillThereWhenItIs() throws IOException {
		final long day = 24L * 60 * 60 * 1000;
		final long now = System.currentTimeMillis();
		// 1 January 1970 and a few seconds; a month ahead; two weeks ago by a clock that was right
		final long[] stored = { 5000, now + (30 * day), now - (14 * day) };
		for (int i = 0; i < stored.length; i++) {
			new FileRejoinStore(this.folder).save(RejoinKey.create(i + 1, new SecureRandom()));
			assertTrue(new File(this.folder, (i + 1) + ".key").setLastModified(stored[i]));
		}
		final FileRejoinStore store = new FileRejoinStore(this.folder);
		assertTrue(store.load(1) != null, "stored while the clock was not set");
		assertTrue(store.load(2) != null);
		assertTrue(store.load(3) == null, "a week is over");
		for (final int id : new int[] { 1, 2 }) {
			assertEquals(now, new File(this.folder, id + ".key").lastModified(), 60000, "its week begins now");
		}
	}

	@Test
	void aKeyThatCannotBeStoredLeavesNoTemporaryFile() {
		final File file = new File(this.folder, "a.key");
		assertTrue(new File(file, "inside").mkdirs());
		assertThrows(IOException.class, () -> RejoinKey.create(7, new SecureRandom()).save(file));
		assertArrayEquals(new String[] { "a.key" }, this.folder.list());
	}

	@Test
	void whatInterruptedWritesLeftIsClearedAtTheNextStart() throws IOException {
		final File[] files = new File[4];
		final String[] names = { "7.key.x.tmp", "8.key.x.tmp", "maps.txt.x.tmp", "maps.txt.y.tmp" };
		for (int i = 0; i < files.length; i++) {
			files[i] = new File(this.folder, names[i]);
			Files.write(files[i].toPath(), new byte[] { 1 });
			if (i % 2 == 0) {
				assertTrue(files[i].setLastModified(System.currentTimeMillis() - 8L * 24 * 3600 * 1000));
			}
		}
		new LanMapIndex(new File(this.folder, "maps.txt"), null).cleanStaleParts();
		assertTrue(files[0].exists());
		assertTrue(!files[2].exists() && files[3].exists());
		new FileRejoinStore(this.folder);
		assertTrue(!files[0].exists() && files[1].exists());
	}

	@Test
	void theHashesOfTheMapsAreStoredWhileAnotherProcessStoresThem() throws IOException {
		final File cache = new File(this.folder, "maps.txt");
		assertTrue(new File(this.folder, "maps.txt.tmp/other").mkdirs());
		final File map = new File(this.folder, "a.w3x");
		Files.write(map.toPath(), new byte[] { 1, 2, 3 });
		new LanMapIndex(cache, null).remember(map, new byte[32], 5);
		assertTrue(cache.isFile());
		assertEquals(3, this.folder.list().length);
	}
}
