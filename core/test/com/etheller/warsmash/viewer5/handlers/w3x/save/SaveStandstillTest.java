package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.StepBenchWorld;

class SaveStandstillTest {
	@Test
	void theGameDoesNotWaitForTheCompressionOfItsSave(@TempDir final Path folder) throws Exception {
		final StepBenchWorld world = new StepBenchWorld(100);
		for (int i = 0; i < 40; i++) {
			world.step();
		}
		final SavingViewer viewer = SavingViewer.of(world.game);
		final File file = folder.resolve("save.w3z").toFile();
		final ThreadMXBean threads = ManagementFactory.getThreadMXBean();
		final long self = Thread.currentThread().getId();
		long waits = Long.MAX_VALUE;
		byte[] first = null;
		// The least of a few: handing a chunk over may meet the other thread at the queue's lock.
		for (int i = 0; i < 10; i++) {
			final long before = threads.getThreadInfo(self).getWaitedCount();
			viewer.saveTo(file);
			waits = Math.min(waits, threads.getThreadInfo(self).getWaitedCount() - before);
			SavingViewer.finishWriting();
			final byte[] written = Files.readAllBytes(file.toPath());
			assertTrue(written.length > 50000, "only " + written.length + " bytes");
			if (first == null) {
				first = written;
			}
			assertEquals(first.length, written.length);
		}
		assertEquals(0, waits);
	}

	@Test
	void theBodiesWaitInTheHeapOnlyWhenItHasTheRoom() {
		assertEquals(5, SavedObjectGraph.GzipPipe.chunksFor(0));
		assertEquals(5, SavedObjectGraph.GzipPipe.chunksFor(16L << 20));
		assertEquals(40, SavedObjectGraph.GzipPipe.chunksFor(160L << 20));
		assertEquals(128, SavedObjectGraph.GzipPipe.chunksFor(4096L << 20));
	}
}
