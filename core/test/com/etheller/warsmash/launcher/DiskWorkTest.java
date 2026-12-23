package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The launcher's file work beside the interface: a press answers at once and the presses keep their order. */
class DiskWorkTest {
	@TempDir
	File saves;

	private final ConcurrentLinkedQueue<Runnable> main = new ConcurrentLinkedQueue<>();
	private final DiskWork disk = new DiskWork(this.main::add);
	/** While shut the disk answers nothing. */
	private final CountDownLatch slow = new CountDownLatch(1);
	private Profiles profiles;

	@BeforeEach
	void threeProfilesAndABusyDisk() {
		this.profiles = new Profiles(new MemoryStore(), new MemoryStore(), this.saves);
		for (final String name : new String[] { "One", "Two", "Three" }) {
			this.profiles.create(name, 0, false);
			assertTrue(new File(this.profiles.folder(name), "Campaigns").mkdirs());
		}
		this.disk.run(() -> {
			try {
				this.slow.await();
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		});
	}

	@AfterEach
	void letGo() {
		this.slow.countDown();
	}

	/** The disk answers; what waits for the interface runs, with what that asks for. */
	private void answer() {
		this.slow.countDown();
		do {
			this.disk.finish();
			Runnable next;
			while ((next = this.main.poll()) != null) {
				next.run();
			}
			this.disk.finish();
		}
		while (!this.main.isEmpty());
	}

	@Test
	void answersComeInTheOrderOfThePresses() {
		final List<String> order = new ArrayList<>();
		this.disk.run(() -> "first", order::add);
		this.disk.run(() -> {
			throw new IOException("held");
		}, found -> order.add("failed " + found));
		this.disk.then(() -> order.add("then"));
		assertTrue(order.isEmpty());
		answer();
		assertEquals(Arrays.asList("first", "failed null", "then"), order);
	}

	@Test
	void aDeletedProfileLeavesTheListAtOnceAndTheDiskLater() {
		final List<String> done = new ArrayList<>();
		this.profiles.delete("Two", this.disk, () -> done.add("deleted"));
		assertEquals(Arrays.asList("One", "Three"), this.profiles.names());
		assertTrue(this.profiles.folder("Two").exists());
		assertTrue(done.isEmpty());
		answer();
		assertFalse(this.profiles.folder("Two").exists());
		assertEquals(Arrays.asList("deleted"), done);
	}

	@Test
	void aNameBeingGivenIsTaken() {
		final List<Boolean> done = new ArrayList<>();
		this.profiles.rename("Two", "Five", this.disk, done::add);
		this.profiles.rename("Three", "Six", this.disk, done::add);
		assertEquals(Profiles.NameProblem.TAKEN, this.profiles.check("five", null));
		assertEquals(Profiles.NameProblem.TAKEN, this.profiles.check("Six", null));
		answer();
		assertEquals(Arrays.asList(true, true), done);
		assertEquals(Arrays.asList("One", "Five", "Six"), this.profiles.names());
		assertTrue(new File(this.profiles.folder("Five"), "Campaigns").isDirectory());
		assertEquals(Profiles.NameProblem.NONE, this.profiles.check("Two", null));
	}

	@Test
	void aProfileDeletedWhileItIsRenamedIsGoneUnderBothNames() {
		final List<String> done = new ArrayList<>();
		this.profiles.rename("Two", "Five", this.disk, renamed -> done.add("renamed " + renamed));
		this.profiles.delete("Two", this.disk, () -> done.add("deleted"));
		answer();
		assertEquals(Arrays.asList("renamed true", "deleted"), done);
		assertEquals(Arrays.asList("One", "Three"), this.profiles.names());
		assertFalse(this.profiles.folder("Two").exists());
		assertFalse(this.profiles.folder("Five").exists());
	}

	@Test
	void theLastOfTwoNamesStays() {
		final List<Boolean> done = new ArrayList<>();
		this.profiles.rename("Two", "Five", this.disk, done::add);
		this.profiles.rename("Two", "Six", this.disk, done::add);
		answer();
		assertEquals(Arrays.asList(true, true), done);
		assertEquals(Arrays.asList("One", "Six", "Three"), this.profiles.names());
		assertTrue(this.profiles.folder("Six").exists());
	}

	@Test
	void aWriteWaitingBehindARenamingDoesNotBringTheOldFolderBack() {
		final Runnable write = this.profiles.progressWriter("Two",
				ProfileProgress.rebuild(new ArrayList<>(), new ProfileProgress.Inputs(), null));
		this.profiles.rename("Two", "Five", this.disk, renamed -> {
		});
		this.disk.run(write);
		answer();
		assertFalse(this.profiles.folder("Two").exists());
		assertTrue(this.profiles.folder("Five").exists());
		this.profiles.create("Two", 0, false);
		write.run();
		assertTrue(new File(this.profiles.folder("Two"), ProfileProgress.FILE).isFile());
	}

	@Test
	void aProfileMadeAgainWhileItsFilesGoIsNoDeletedOne() {
		this.profiles.delete("Two", this.disk, () -> {
		});
		this.profiles.create("Two", 3, false);
		answer();
		assertTrue(this.profiles.names().contains("Two"));
		assertEquals(3, this.profiles.portrait("Two"));
		assertFalse(Profiles.retired(this.saves, "Two"));
	}

	/** The files of the deleted one wait behind a slow disk while the new profile gets its first. */
	@Test
	void aProfileMadeAgainKeepsWhatItGetsBeforeTheOldFilesAreGone() throws IOException {
		final File folder = this.profiles.folder("Two");
		assertTrue(new File(folder, "Old.w3z").createNewFile());
		this.profiles.delete("Two", this.disk, () -> {
		});
		this.profiles.create("Two", 3, false);
		assertTrue(new File(folder, "Campaigns").mkdirs());
		assertTrue(new File(folder, "New.w3z").createNewFile());
		answer();
		assertTrue(new File(folder, "New.w3z").isFile());
		assertFalse(new File(folder, "Old.w3z").exists());
		assertFalse(Profiles.retired(this.saves, "Two"));
		assertEquals(3, this.saves.list().length);
		this.profiles.delete("Two", this.disk, () -> {
		});
		answer();
		assertFalse(folder.exists());
		assertTrue(Profiles.retired(this.saves, "Two"));
	}

	private static final class MemoryStore implements LauncherStore {
		final Map<String, Object> values = new HashMap<>();

		@Override
		public String getString(final String key, final String fallback) {
			final Object value = this.values.get(key);
			return value instanceof String ? (String) value : fallback;
		}

		@Override
		public int getInt(final String key, final int fallback) {
			final Object value = this.values.get(key);
			return value instanceof Integer ? (Integer) value : fallback;
		}

		@Override
		public long getLong(final String key, final long fallback) {
			final Object value = this.values.get(key);
			return value instanceof Long ? (Long) value : fallback;
		}

		@Override
		public boolean getBoolean(final String key, final boolean fallback) {
			final Object value = this.values.get(key);
			return value instanceof Boolean ? (Boolean) value : fallback;
		}

		@Override
		public boolean contains(final String key) {
			return this.values.containsKey(key);
		}

		@Override
		public Object get(final String key) {
			return this.values.get(key);
		}

		@Override
		public Edit edit() {
			return new Edit() {
				@Override
				public Edit putString(final String key, final String value) {
					MemoryStore.this.values.put(key, value);
					return this;
				}

				@Override
				public Edit putInt(final String key, final int value) {
					MemoryStore.this.values.put(key, value);
					return this;
				}

				@Override
				public Edit putLong(final String key, final long value) {
					MemoryStore.this.values.put(key, value);
					return this;
				}

				@Override
				public Edit putBoolean(final String key, final boolean value) {
					MemoryStore.this.values.put(key, value);
					return this;
				}

				@Override
				public Edit remove(final String key) {
					MemoryStore.this.values.remove(key);
					return this;
				}

				@Override
				public void commit() {
				}

				@Override
				public void apply() {
				}
			};
		}
	}
}
