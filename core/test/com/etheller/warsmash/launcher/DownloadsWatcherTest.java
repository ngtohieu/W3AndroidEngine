package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What the player saved is handed out file by file, with the archives that can only be told about. */
class DownloadsWatcherTest {
	@TempDir
	File downloads;
	private DownloadsWatcher watcher;

	@BeforeEach
	void watch() {
		this.watcher = new DownloadsWatcher(this.downloads, System.currentTimeMillis());
	}

	private File save(final String name, final int size) throws IOException {
		final File file = new File(this.downloads, name);
		Files.write(file.toPath(), new byte[size]);
		return file;
	}

	@Test
	void filesThatSettleTogetherAreAllHandedOutAndTheUnsupportedOneLast() throws IOException {
		save("a.7z", 3);
		save("b.w3x", 3);
		save("c.zip", 3);
		save("notes.txt", 3);
		this.watcher.look();
		assertNull(this.watcher.next(), "A size seen once is not stable yet");
		this.watcher.look();
		final Set<String> maps = new HashSet<>();
		maps.add(this.watcher.next().getName());
		maps.add(this.watcher.next().getName());
		assertEquals(new HashSet<>(Arrays.asList("b.w3x", "c.zip")), maps);
		assertEquals("a.7z", this.watcher.next().getName());
		assertNull(this.watcher.next());
		this.watcher.look();
		assertNull(this.watcher.next(), "Each file only once");
		assertEquals(4, this.downloads.list().length);
	}

	@Test
	void anArchiveThatCannotBeOpenedIsToldOnceItsSizeIsStable() throws IOException {
		save("maps.rar", 3);
		assertTrue(this.watcher.poll().isEmpty());
		save("maps.rar", 6);
		assertTrue(this.watcher.poll().isEmpty());
		assertEquals("maps.rar", this.watcher.poll().get(0).getName());
		assertTrue(this.watcher.poll().isEmpty());
	}
}
