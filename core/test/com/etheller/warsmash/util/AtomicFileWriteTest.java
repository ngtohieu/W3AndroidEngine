package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderIndexStore;
import com.etheller.warsmash.datasources.FolderSignature;
import com.etheller.warsmash.launcher.DataFolderCheck;
import com.etheller.warsmash.launcher.LauncherSettingsMirror;

class AtomicFileWriteTest {
	private static final int WRITERS = 8;
	private static final int WRITES = 200;

	@TempDir
	File folder;

	private interface Write {
		void write(int writer, int round) throws Exception;
	}

	/** Runs the writers against each other, each reading the file after every write of its own. */
	private static void race(final Write write, final Callable<Void> check) throws Exception {
		final ExecutorService pool = Executors.newFixedThreadPool(WRITERS);
		try {
			final CountDownLatch start = new CountDownLatch(1);
			final List<Future<Void>> writers = new ArrayList<>();
			for (int i = 0; i < WRITERS; i++) {
				final int writer = i;
				writers.add(pool.submit(() -> {
					start.await();
					for (int round = 0; round < WRITES; round++) {
						write.write(writer, round);
						check.call();
					}
					return null;
				}));
			}
			start.countDown();
			for (final Future<Void> writer : writers) {
				writer.get(60, TimeUnit.SECONDS);
			}
		}
		finally {
			pool.shutdownNow();
		}
	}

	/** One letter all through, with a length of its own, so that a mix of two contents or a part of one shows. */
	private static byte[] content(final int writer) {
		final byte[] bytes = new byte[20_000 + (writer * 7_000)];
		Arrays.fill(bytes, (byte) ('a' + writer));
		return bytes;
	}

	private static void assertOneWholeContent(final File file) throws IOException {
		final byte[] bytes = Files.readAllBytes(file.toPath());
		assertTrue(bytes.length > 0, "empty file");
		assertArrayEquals(content(bytes[0] - 'a'), bytes);
	}

	@Test
	void writersOfTheSameFileNeverSeeAnErrorOrAMixedFile() throws Exception {
		final File file = new File(this.folder, "cache.lst");
		race((writer, round) -> AtomicFileWrite.write(file, content(writer)), () -> {
			assertOneWholeContent(file);
			return null;
		});
		assertArrayEquals(new String[] { "cache.lst" }, this.folder.list());
	}

	@Test
	void writersOfTheLauncherSettingsCopyAllSucceed() throws Exception {
		final File file = new File(this.folder, LauncherSettingsMirror.FILE);
		race((writer, round) -> assertTrue(LauncherSettingsMirror.writeDataFolder(file, "/data/" + writer + "/" + round)),
				() -> {
					assertTrue(LauncherSettingsMirror.readDataFolder(file).startsWith("/data/"));
					return null;
				});
		assertArrayEquals(new String[] { LauncherSettingsMirror.FILE }, this.folder.list());
	}

	@Test
	void aContentThatFailsLeavesTheOldFileAndNothingElse() throws Exception {
		final File file = new File(this.folder, "cache.lst");
		AtomicFileWrite.write(file, "old".getBytes(StandardCharsets.UTF_8));
		assertThrows(IOException.class, () -> AtomicFileWrite.write(file, out -> {
			out.write('n');
			throw new IOException("disk full");
		}));
		assertEquals("old", new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
		assertArrayEquals(new String[] { "cache.lst" }, this.folder.list());
	}

	@Test
	void aMoveThatFailsReachesTheCallerAndLeavesNoTemporaryFile() throws Exception {
		final File file = new File(this.folder, "cache.lst");
		assertTrue(new File(file, "inside").mkdirs());
		assertThrows(IOException.class, () -> AtomicFileWrite.write(file, new byte[] { 1 }));
		assertArrayEquals(new String[] { "cache.lst" }, this.folder.list());
	}

	/** Another engine in the same folder is writing: what stands under the plain temporary name is not this one's. */
	@Test
	void aFileAnotherProgramHasOpenForAMomentIsReplacedAfterIt() throws Exception {
		assumeTrue(File.separatorChar == '\\', "only Windows refuses to replace an open file");
		final File file = new File(this.folder, "held");
		final File partial = new File(this.folder, "partial");
		for (final File busy : Arrays.asList(file, partial)) {
			Files.write(file.toPath(), new byte[] { 1 });
			Files.write(partial.toPath(), new byte[] { 2 });
			final FileInputStream reader = new FileInputStream(busy);
			final Thread closing = new Thread(() -> {
				try {
					Thread.sleep(60);
					reader.close();
				}
				catch (final IOException | InterruptedException e) {
					throw new IllegalStateException(e);
				}
			});
			closing.start();
			AtomicFileWrite.replace(partial, file);
			closing.join();
			assertArrayEquals(new byte[] { 2 }, Files.readAllBytes(file.toPath()));
		}
	}

	@Test
	void theFolderCachesAreKeptWhileAnotherEngineWritesTheirs() throws Exception {
		final File check = new File(this.folder, "folder-check.txt");
		final File data = new File(this.folder, "data");
		final String index = "folder-index-" + Integer.toHexString(data.getAbsolutePath().hashCode()) + ".txt";
		assertTrue(new File(this.folder, "folder-check.txt.tmp/other").mkdirs());
		assertTrue(new File(this.folder, index + ".tmp/other").mkdirs());
		try {
			DataFolderCheck.useCache(check);
			final Method save = Class.forName("com.etheller.warsmash.launcher.FolderCheckCache")
					.getDeclaredMethod("save");
			save.setAccessible(true);
			save.invoke(null);
			assertTrue(check.isFile());

			FolderIndexStore.use(this.folder);
			FolderIndexStore.keep(data, new FolderSignature(), Collections.nCopies(1000, "units/a.txt"));
			assertTrue(new File(this.folder, index).isFile());
			assertEquals(4, this.folder.list().length);
		}
		finally {
			DataFolderCheck.useCache(null);
			FolderIndexStore.use(null);
		}
	}

	private File aged(final String name, final long hours) throws IOException {
		final File file = new File(this.folder, name);
		Files.write(file.toPath(), new byte[] { 1 });
		assertTrue(file.setLastModified(System.currentTimeMillis() - (hours * 60 * 60 * 1000)));
		return file;
	}

	@Test
	void onlyOldLeftoversOfTheFileItselfAreSwept() throws Exception {
		final File file = new File(this.folder, "keys.txt");
		final String id = "." + UUID.randomUUID();
		final File old = aged("keys.txt" + id + ".tmp", 25);
		final List<File> kept = Arrays.asList(aged("keys.txt" + id.replace('-', '_') + ".tmp", 25),
				aged("keys.txt." + UUID.randomUUID() + ".tmp", 23), aged("keys.txt.tmp.bak", 25),
				aged("keys.txt.tmp", 25), aged("keys.txt" + id + ".tmp.bak", 25), aged("keys.txt" + id + ".part", 25),
				aged("other.txt" + id + ".tmp", 25), aged("my keys.txt" + id + ".tmp", 25), aged("keys.txt", 25),
				aged(id + ".tmp", 25));
		AtomicFileWrite.sweep(file, ".tmp");
		assertFalse(old.exists());
		for (final File each : kept) {
			assertTrue(each.exists(), each.getName());
		}
	}

	@Test
	void theFilesOfAFolderAreSweptTogether() throws Exception {
		final File a = aged("a.w3g." + UUID.randomUUID() + ".part", 25);
		final File b = aged("b.w3g." + UUID.randomUUID() + ".part", 25);
		final File other = aged("c.w3g." + UUID.randomUUID() + ".part", 25);
		AtomicFileWrite.sweep(this.folder, Arrays.asList("a.w3g", "b.w3g"), ".part");
		assertFalse(a.exists());
		assertFalse(b.exists());
		assertTrue(other.exists());
	}

	/** A legal name that leaves no room for all that a temporary name adds; in Asian writing 80 letters are enough. */
	@Test
	void aNameNearTheLongestAFileSystemTakesIsStillWritten() throws Exception {
		final String name = String.join("", Collections.nCopies(240, "a")) + ".w3x";
		final File file = new File(this.folder, name);
		AtomicFileWrite.write(file, new byte[] { 1 });
		assertArrayEquals(new String[] { name }, this.folder.list());
		final File left = AtomicFileWrite.temporary(file, ".tmp");
		aged(left.getName(), 25);
		AtomicFileWrite.sweep(file, ".tmp");
		assertFalse(left.exists());
	}
}
