package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;

/** The render thread asks the grid where units swim while the simulation thread adds and removes buildings and trees. */
class PathingGridRenderReadTest {
	private static final int SIZE = 64;

	private static PathingGrid grid() throws Exception {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = SIZE;
		wpm.getSize()[1] = SIZE;
		wpm.setPathing(new short[SIZE * SIZE]);
		return new PathingGrid(wpm, new float[] { 0f, 0f });
	}

	private static ArgbImage blocked() {
		final int[] pixels = new int[16];
		Arrays.fill(pixels, 0xFFFFFFFF);
		return new ArgbImage(4, 4, pixels);
	}

	@AfterEach
	void forgetThreads() {
		SimThreadGuard.reset();
	}

	@Test
	void whatIsTakenOutIsOutOfTheCellsForBothThreadsAtOnce() throws Exception {
		final PathingGrid grid = grid();
		final AtomicReference<Throwable> failure = new AtomicReference<>();
		final CountDownLatch removed = new CountDownLatch(1);
		final CountDownLatch read = new CountDownLatch(1);
		final Thread simulation = new Thread(() -> {
			try {
				final PathingGrid.RemovablePathingMapInstance tree = grid.blitRemovablePathingOverlayTexture(512f, 512f, 0,
						blocked());
				assertTrue(grid.getPathing(512f, 512f) != 0);
				tree.remove();
				removed.countDown();
				read.await();
				assertEquals(0, grid.getPathing(512f, 512f));
			}
			catch (final Throwable t) {
				failure.set(t);
				removed.countDown();
			}
		});
		SimThreadGuard.registerGl(Thread.currentThread());
		SimThreadGuard.registerSim(simulation);
		simulation.start();
		removed.await();
		assertEquals(0, grid.getPathing(512f, 512f));
		read.countDown();
		simulation.join();
		assertEquals(null, failure.get());
	}

	@Test
	void bothThreadsWorkTheGridAtOnce() throws Exception {
		final PathingGrid grid = grid();
		final AtomicReference<Throwable> failure = new AtomicReference<>();
		final Thread simulation = new Thread(() -> {
			try {
				final ArgbImage image = blocked();
				for (int i = 0; i < 3000; i++) {
					final PathingGrid.RemovablePathingMapInstance[] trees = new PathingGrid.RemovablePathingMapInstance[40];
					for (int k = 0; k < trees.length; k++) {
						trees[k] = grid.blitRemovablePathingOverlayTexture(128f + (k * 40f), 512f, 0, image);
					}
					for (final PathingGrid.RemovablePathingMapInstance tree : trees) {
						tree.remove();
					}
					assertEquals(0, grid.getPathing(512f, 512f));
				}
			}
			catch (final Throwable t) {
				failure.set(t);
			}
		});
		SimThreadGuard.registerGl(Thread.currentThread());
		SimThreadGuard.registerSim(simulation);
		simulation.start();
		while (simulation.isAlive()) {
			grid.getPathing(512f, 512f);
		}
		simulation.join();
		assertEquals(null, failure.get());
	}
}
