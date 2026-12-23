package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.desktop.KeptPreferences;
import com.etheller.warsmash.launcher.DiskWork;
import com.etheller.warsmash.util.ProgramLock;

/** A setting pressed in the launcher holds at once, whoever has its file. */
class DesktopStoreTest {
	@TempDir
	File temp;

	@Test
	void aFileHeldElsewhereDoesNotStopThePress() throws Exception {
		final File file = new File(this.temp, "prefs/launcher");
		assertTrue(file.getParentFile().mkdirs());
		final DiskWork disk = new DiskWork(Runnable::run);
		final DesktopStore store = new DesktopStore(new KeptPreferences(file), disk);
		final CountDownLatch held = new CountDownLatch(1);
		final CountDownLatch letGo = new CountDownLatch(1);
		final Thread other = new Thread(() -> {
			try (ProgramLock lock = ProgramLock.take(file, 1000)) {
				held.countDown();
				letGo.await();
			}
			catch (final Exception e) {
				throw new IllegalStateException(e);
			}
		});
		other.start();
		held.await();
		try {
			assertTimeout(Duration.ofMillis(500), () -> {
				store.edit().putString("skin", "classic").apply();
				store.edit().putInt("portrait", 7).commit();
			});
			assertEquals("classic", store.getString("skin", null));
			assertEquals(7, store.getInt("portrait", 0));
			assertFalse(file.exists());
		}
		finally {
			letGo.countDown();
			other.join();
		}
		disk.finish();
		assertEquals("classic", new KeptPreferences(file).getString("skin"));
		assertEquals(7, new KeptPreferences(file).getInteger("portrait"));
	}

	/** What could not be written goes along with the next change. */
	@Test
	void aWriteThatFailedIsMadeUp() throws Exception {
		final File folder = new File(this.temp, "prefs");
		final File file = new File(folder, "launcher");
		final DiskWork disk = new DiskWork(Runnable::run);
		final DesktopStore store = new DesktopStore(new KeptPreferences(file), disk);
		// A file where the folder should be.
		assertTrue(folder.createNewFile());
		store.edit().putString("skin", "classic").apply();
		disk.finish();
		assertTrue(folder.delete());
		store.edit().putInt("portrait", 7).apply();
		disk.finish();
		assertEquals("classic", new KeptPreferences(file).getString("skin"));
	}
}
