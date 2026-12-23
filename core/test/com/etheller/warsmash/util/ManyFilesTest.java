package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ManyFilesTest {
	@TempDir
	File temp;

	private static List<Integer> numbers(final int count) {
		final List<Integer> numbers = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			numbers.add(i);
		}
		return numbers;
	}

	/** An answer that takes a while, as of a slow disk, and how many were waited for at once. */
	private static Function<Integer, Integer> slow(final AtomicInteger most) {
		final AtomicInteger waiting = new AtomicInteger();
		return number -> {
			most.accumulateAndGet(waiting.incrementAndGet(), Math::max);
			try {
				Thread.sleep(2 + (number % 3));
			}
			catch (final InterruptedException e) {
				throw new IllegalStateException(e);
			}
			waiting.decrementAndGet();
			return number;
		};
	}

	@Test
	void aSlowDiskIsAskedForManyAtOnceAndTheAnswersKeepTheirOrder() {
		final List<Integer> numbers = numbers(400);
		final AtomicInteger most = new AtomicInteger();
		assertEquals(numbers, ManyFiles.look(numbers, slow(most)));
		assertTrue((most.get() > 8) && (most.get() <= 32), "looked at at once: " + most.get());
		most.set(0);
		assertEquals(numbers, ManyFiles.read(numbers, slow(most)));
		assertTrue((most.get() > 2) && (most.get() <= 8), "read at once: " + most.get());
	}

	@Test
	void whatFailsForOneFileFailsForTheCaller() {
		for (final int failing : new int[] { 0, 7, 199 }) {
			final Function<Integer, Integer> slow = slow(new AtomicInteger());
			final IllegalStateException failure = assertThrows(IllegalStateException.class,
					() -> ManyFiles.look(numbers(200), number -> {
						if (number == failing) {
							throw new IllegalStateException("at " + number);
						}
						return slow.apply(number);
					}));
			assertEquals("at " + failing, failure.getMessage());
		}
	}

	@Test
	void theFactsAreThoseOfTheFiles() throws IOException {
		final File file = new File(this.temp, "a");
		Files.write(file.toPath(), new byte[77]);
		assertTrue(file.setLastModified(1_600_000_000_000L));
		assertTrue(new File(this.temp, "folder").mkdir());
		for (final ManyFiles.Facts facts : ManyFiles.lookInto(this.temp)) {
			assertEquals(facts.file.isDirectory(), facts.isDirectory);
			assertEquals(facts.file.isFile(), facts.isFile);
			assertEquals(facts.file.length(), facts.length);
			assertEquals(facts.file.lastModified(), facts.modified);
		}
		for (final File none : new File[] { new File(this.temp, "gone"), new File(this.temp, "no\0name") }) {
			final ManyFiles.Facts gone = ManyFiles.Facts.of(none);
			assertFalse(gone.isFile || gone.isDirectory);
			assertEquals(0, gone.length + gone.modified);
		}
		assertNull(ManyFiles.lookInto(file));
	}
}
