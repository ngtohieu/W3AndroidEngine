package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** One writer at a time, in this program and among several. */
public class ProgramLockTest {
	/** More programs than a machine has cores for, so that each is stopped at any place. */
	private static final int PROGRAMS = 8;
	private static final int TURNS = 2000;

	@TempDir
	File temp;

	/** Another program: holds a lock until its input ends, or adds one to the number in a file many times. */
	public static void main(final String[] arguments) throws Exception {
		final File file = new File(arguments[1]);
		if ("hold".equals(arguments[0])) {
			final ProgramLock lock = ProgramLock.tryTake(file);
			System.out.println(lock == null ? "busy" : "held");
			System.in.read();
			return;
		}
		for (int i = 0; i < Integer.parseInt(arguments[2]); i++) {
			// Without a pause between two tries, so that lock files are made and removed as fast as they can be.
			ProgramLock taken = ProgramLock.tryTake(file);
			for (final long start = System.nanoTime(); taken == null; taken = ProgramLock.tryTake(file)) {
				if ((System.nanoTime() - start) > 60_000_000_000L) {
					throw new IOException("No lock for a minute");
				}
			}
			try (ProgramLock lock = taken) {
				final int count = Integer.parseInt(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
				Files.write(file.toPath(), Integer.toString(count + 1).getBytes(StandardCharsets.UTF_8));
			}
		}
	}

	/** Starts {@link #main} in a program of its own. */
	public static Process start(final Class<?> main, final String... arguments) throws IOException {
		final List<String> command = new ArrayList<>();
		command.add(new File(System.getProperty("java.home"), "bin/java").getPath());
		command.add("-cp");
		command.add(System.getProperty("java.class.path"));
		command.add(main.getName());
		for (final String argument : arguments) {
			command.add(argument);
		}
		return new ProcessBuilder(command).start();
	}

	/** Waits for the end of a program that succeeds; what it wrote to its error output is in the failure. */
	public static void assertEndsWell(final Process process) throws IOException, InterruptedException {
		final ByteArrayOutputStream errors = new ByteArrayOutputStream();
		final byte[] buffer = new byte[4096];
		for (int read = process.getErrorStream().read(buffer); read > 0; read = process.getErrorStream().read(buffer)) {
			errors.write(buffer, 0, read);
		}
		assertEquals(0, process.waitFor(), () -> "the program wrote: " + errors);
	}

	/** Waits for the line a program started here prints once it is so far. */
	public static String firstLine(final Process process) throws IOException {
		final StringBuilder line = new StringBuilder();
		for (int c = process.getInputStream().read(); (c != -1) && (c != '\n'); c = process.getInputStream().read()) {
			line.append((char) c);
		}
		return line.toString().trim();
	}

	@Test
	void theThreadThatHasTheLockTakesItAgainAndAnotherDoesNot() throws Exception {
		final File file = new File(this.temp, "data");
		try (ProgramLock lock = ProgramLock.tryTake(file)) {
			assertNotNull(lock);
			ProgramLock.tryTake(file).close();
			final ProgramLock[] other = new ProgramLock[1];
			final Thread thread = new Thread(() -> other[0] = ProgramLock.tryTake(file));
			thread.start();
			thread.join();
			assertNull(other[0]);
			assertFalse(ProgramLock.isHeldElsewhere(file));
		}
		assertEquals(0, this.temp.list().length);
	}

	@Test
	void anotherProgramHasTheLockUntilItEnds() throws Exception {
		final File file = new File(this.temp, "data");
		final Process other = start(ProgramLockTest.class, "hold", file.getPath());
		try {
			assertEquals("held", firstLine(other));
			assertTrue(ProgramLock.isHeldElsewhere(file));
			assertNull(ProgramLock.tryTake(file));
			assertThrows(IOException.class, () -> ProgramLock.take(file, 30));
		}
		finally {
			// Killed, so nothing of it tidies up.
			other.destroyForcibly().waitFor();
		}
		assertTrue(new File(this.temp, "data.lock").exists());
		assertFalse(ProgramLock.isHeldElsewhere(file));
		final ProgramLock lock = ProgramLock.tryTake(file);
		assertNotNull(lock);
		lock.close();
		assertEquals(0, this.temp.list().length);
	}

	@Test
	void programsThatWriteOneFileLoseNothingOfEachOther() throws Exception {
		final File file = new File(this.temp, "count");
		Files.write(file.toPath(), "0".getBytes(StandardCharsets.UTF_8));
		final List<Process> programs = new ArrayList<>();
		for (int i = 0; i < PROGRAMS; i++) {
			programs.add(start(ProgramLockTest.class, "count", file.getPath(), Integer.toString(TURNS)));
		}
		for (final Process program : programs) {
			assertEndsWell(program);
		}
		assertEquals(Integer.toString(PROGRAMS * TURNS), new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
		assertEquals(1, this.temp.list().length);
	}

	/** A program killed between the mark on its lock file and the file's removal leaves a marked one. */
	@Test
	void aMarkedFileThatWasNotRemovedHoldsNothing() throws Exception {
		final File file = new File(this.temp, "data");
		for (final int length : new int[] { 1, 2, 4096, 5000 }) {
			Files.write(new File(this.temp, "data.lock").toPath(), new byte[length]);
			assertFalse(ProgramLock.isHeldElsewhere(file));
			Files.write(new File(this.temp, "data.lock").toPath(), new byte[length]);
			try (ProgramLock lock = ProgramLock.tryTake(file)) {
				assertNotNull(lock);
				final Process other = start(ProgramLockTest.class, "hold", file.getPath());
				assertEquals("busy", firstLine(other));
				other.destroyForcibly().waitFor();
			}
			assertEquals(0, this.temp.list().length);
		}
	}

	/** The lock file is not opened again by another path of its folder, which would let go of the lock on Linux. */
	@Test
	void aFolderReachedByAnotherPathHasOneLock() throws Exception {
		final File folder = new File(this.temp, "folder");
		assertTrue(folder.mkdir());
		final File link = new File(this.temp, "link");
		try {
			Files.createSymbolicLink(link.toPath(), folder.toPath());
		}
		catch (final IOException | UnsupportedOperationException e) {
			assumeTrue(false, "no links here");
		}
		final File file = new File(folder, "data");
		try (ProgramLock lock = ProgramLock.tryTake(file)) {
			final ProgramLock[] taken = new ProgramLock[1];
			final Thread thread = new Thread(() -> taken[0] = ProgramLock.tryTake(new File(link, "data")));
			thread.start();
			thread.join();
			assertNull(taken[0]);
			final Process other = start(ProgramLockTest.class, "hold", file.getPath());
			assertEquals("busy", firstLine(other));
			other.destroyForcibly().waitFor();
		}
	}

	@Test
	void anInterruptedThreadHasTheLockToo() throws Exception {
		final File file = new File(this.temp, "data");
		Thread.currentThread().interrupt();
		try (ProgramLock lock = ProgramLock.tryTake(file)) {
			assertTrue(Thread.interrupted());
			final Process other = start(ProgramLockTest.class, "hold", file.getPath());
			assertEquals("busy", firstLine(other));
			other.destroyForcibly().waitFor();
			Thread.currentThread().interrupt();
		}
		assertTrue(Thread.interrupted());
		assertEquals(0, this.temp.list().length);
	}

	@Test
	void aFolderThatIsNotThereNeedsNoLockFile() throws Exception {
		try (ProgramLock lock = ProgramLock.tryTake(new File(this.temp, "no/data"))) {
			assertNotNull(lock);
		}
		assertEquals(0, this.temp.list().length);
	}
}
