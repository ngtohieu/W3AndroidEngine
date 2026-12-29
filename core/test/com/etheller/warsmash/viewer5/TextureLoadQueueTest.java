package com.etheller.warsmash.viewer5;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.Test;

/**
 * The helper threads keep preparing textures while the game thread is busy elsewhere, up to a limit on the bytes that
 * wait for their upload, and every texture is finished once, on the thread that asks for it.
 */
class TextureLoadQueueTest {
	/** The heap of the JVM the tests happen to run in does not decide what they see. */
	private static final BooleanSupplier ROOMY = () -> false;

	@Test
	void moreHelpersTakeTheWaitingTexturesWhileAskedFor() throws Exception {
		final ExecutorService one = Executors.newFixedThreadPool(1);
		final ExecutorService three = Executors.newFixedThreadPool(3);
		try {
			final TextureLoadQueue queue = new TextureLoadQueue(one, 1, 1000, ROOMY);
			final CountDownLatch goOn = new CountDownLatch(1);
			final AtomicInteger running = new AtomicInteger();
			for (int i = 0; i < 5; i++) {
				queue.add(() -> {
					running.incrementAndGet();
					try {
						goOn.await();
					}
					catch (final InterruptedException e) {
						throw new IllegalStateException(e);
					}
					return 1;
				}, () -> {
				});
			}
			queue.setHelpers(three, 4);
			waitFor(() -> running.get() == 4);
			goOn.countDown();
			queue.close();
		}
		finally {
			one.shutdownNow();
			three.shutdownNow();
		}
	}

	@Test
	void theReturnUsesHalfTheCoresAndNeverFewerThanALoading() {
		assertEquals(4, ModelViewer.restoreThreads(1, 8));
		assertEquals(4, ModelViewer.restoreThreads(2, 16));
		assertEquals(2, ModelViewer.restoreThreads(1, 4));
		assertEquals(2, ModelViewer.restoreThreads(2, 2));
		assertEquals(1, ModelViewer.restoreThreads(1, 1));
	}

	@Test
	void whatIsHeldForATextureIsFreedOnceWhenTheGameGoes() throws Exception {
		final ExecutorService executor = Executors.newFixedThreadPool(1);
		try {
			final TextureLoadQueue queue = new TextureLoadQueue(executor, 1, 1000, ROOMY);
			final CountDownLatch running = new CountDownLatch(1);
			final CountDownLatch goOn = new CountDownLatch(1);
			final AtomicInteger[] freed = new AtomicInteger[5];
			for (int i = 0; i < freed.length; i++) {
				final int n = i;
				freed[i] = new AtomicInteger();
				queue.addInSteps(() -> {
					if (n == 2) {
						running.countDown();
						try {
							goOn.await();
						}
						catch (final InterruptedException e) {
							throw new IllegalStateException(e);
						}
					}
					return 100;
				}, () -> true, freed[i]::incrementAndGet);
			}
			running.await();
			assertTrue(queue.finishReady());
			queue.close();
			// finished; prepared; being prepared; two whose turn had not come
			assertEquals("[0, 1, 0, 1, 1]", Arrays.toString(freed));
			goOn.countDown();
			waitFor(() -> freed[2].get() == 1);
			assertEquals("[0, 1, 1, 1, 1]", Arrays.toString(freed));
			final AtomicInteger late = new AtomicInteger();
			queue.addInSteps(() -> 0, () -> true, late::incrementAndGet);
			assertEquals(1, late.get());
		}
		finally {
			executor.shutdownNow();
		}
	}

	@Test
	void helpersRunAheadWhileTheGameThreadIsAway() throws Exception {
		final ExecutorService executor = Executors.newFixedThreadPool(2);
		try {
			final TextureLoadQueue queue = new TextureLoadQueue(executor, 2, 1000, ROOMY);
			final AtomicInteger prepared = new AtomicInteger();
			for (int i = 0; i < 10; i++) {
				queue.add(() -> {
					prepared.incrementAndGet();
					return 100;
				}, () -> {
				});
			}
			// the game thread never calls loadNext, yet all ten ready textures (1000 bytes) get prepared
			waitFor(() -> prepared.get() == 10);
			assertFalse(queue.isEmpty());
		}
		finally {
			executor.shutdownNow();
		}
	}

	@Test
	void preparingStopsAtTheLimitAndGoesOnWhenTexturesAreFinished() throws Exception {
		final ExecutorService executor = Executors.newFixedThreadPool(2);
		try {
			final TextureLoadQueue queue = new TextureLoadQueue(executor, 2, 250, ROOMY);
			final AtomicInteger prepared = new AtomicInteger();
			final List<Integer> finished = new ArrayList<>();
			// The first four are let go one by one, each once the one that its end may start has started.
			final CountDownLatch[] started = new CountDownLatch[10];
			final CountDownLatch[] goOn = new CountDownLatch[4];
			for (int i = 0; i < 10; i++) {
				final int n = i;
				started[n] = new CountDownLatch(1);
				if (n < goOn.length) {
					goOn[n] = new CountDownLatch(1);
				}
				queue.add(() -> {
					started[n].countDown();
					if (n < goOn.length) {
						await(goOn[n]);
					}
					prepared.incrementAndGet();
					return 100;
				}, () -> finished.add(n));
			}
			// a texture starts while the finished ones hold less than 250: after 0, 100 and 200 bytes, none after 300
			for (int i = 0; i < goOn.length; i++) {
				assertTrue(started[i].await(10, TimeUnit.SECONDS), "texture " + i);
				if (i > 0) {
					goOn[i - 1].countDown();
				}
			}
			goOn[goOn.length - 1].countDown();
			// Both helpers are through with the four, then with what these have started.
			passThroughBoth(executor);
			passThroughBoth(executor);
			assertEquals(4, prepared.get());
			for (int i = goOn.length; i < 10; i++) {
				assertEquals(1, started[i].getCount(), "texture " + i);
			}
			while (!queue.isEmpty()) {
				queue.loadNext();
			}
			assertEquals(10, finished.size());
			assertEquals(10, prepared.get());
			for (int i = 0; i < 10; i++) {
				assertTrue(finished.contains(i));
			}
		}
		finally {
			executor.shutdownNow();
		}
	}

	@Test
	void aTightHeapPreparesOneAtATimeUpToAQuarterOfTheLimit() throws Exception {
		final ExecutorService executor = Executors.newFixedThreadPool(2);
		try {
			final TextureLoadQueue queue = new TextureLoadQueue(executor, 2, 800, () -> true);
			final AtomicInteger prepared = new AtomicInteger();
			final AtomicInteger running = new AtomicInteger();
			final AtomicInteger mostRunning = new AtomicInteger();
			final AtomicInteger finished = new AtomicInteger();
			final CountDownLatch queued = new CountDownLatch(1);
			for (int i = 0; i < 6; i++) {
				queue.add(() -> {
					mostRunning.accumulateAndGet(running.incrementAndGet(), Math::max);
					await(queued);
					running.decrementAndGet();
					prepared.incrementAndGet();
					return 100;
				}, finished::incrementAndGet);
			}
			waitFor(() -> running.get() == 1);
			Thread.sleep(50);
			assertEquals(1, running.get());
			queued.countDown();
			waitFor(() -> prepared.get() >= 2);
			Thread.sleep(100);
			// 200 of the 800 bytes: one started at 0 and one at 100
			assertEquals(2, prepared.get());
			final long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
			while (!queue.isEmpty() && (System.nanoTime() < end)) {
				queue.loadNext();
			}
			assertEquals(6, finished.get());
			assertEquals(1, mostRunning.get());
		}
		finally {
			executor.shutdownNow();
		}
	}

	@Test
	void finishRunsOnTheCallingThreadAndAFailedPreparationDoesNotBlockTheRest() throws Exception {
		final ExecutorService executor = Executors.newFixedThreadPool(1);
		try {
			final TextureLoadQueue queue = new TextureLoadQueue(executor, 1, 1000, ROOMY);
			final Thread caller = Thread.currentThread();
			final AtomicInteger finished = new AtomicInteger();
			final CountDownLatch release = new CountDownLatch(1);
			queue.add(() -> {
				throw new IllegalStateException("broken texture");
			}, () -> {
				assertTrue(Thread.currentThread() == caller);
				finished.incrementAndGet();
			});
			queue.add(() -> {
				try {
					release.await(5, TimeUnit.SECONDS);
				}
				catch (final InterruptedException e) {
					Thread.currentThread().interrupt();
				}
				return 1;
			}, () -> {
				assertTrue(Thread.currentThread() == caller);
				finished.incrementAndGet();
			});
			release.countDown();
			final long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
			while (!queue.isEmpty() && (System.nanoTime() < end)) {
				queue.loadNext();
			}
			assertTrue(queue.isEmpty());
			assertEquals(2, finished.get());
		}
		finally {
			executor.shutdownNow();
		}
	}

	@Test
	void closingDropsTheQueuedPreparationsAndFreesTheExecutor() throws Exception {
		final ExecutorService executor = Executors.newFixedThreadPool(1);
		try {
			final TextureLoadQueue queue = new TextureLoadQueue(executor, 4, 1000, ROOMY);
			final AtomicInteger prepared = new AtomicInteger();
			final CountDownLatch started = new CountDownLatch(1);
			final CountDownLatch release = new CountDownLatch(1);
			queue.add(() -> {
				prepared.incrementAndGet();
				started.countDown();
				try {
					release.await(5, TimeUnit.SECONDS);
				}
				catch (final InterruptedException e) {
					Thread.currentThread().interrupt();
				}
				return 1;
			}, () -> {
			});
			for (int i = 0; i < 5; i++) {
				queue.add(() -> {
					prepared.incrementAndGet();
					return 1;
				}, () -> {
				});
			}
			assertTrue(started.await(5, TimeUnit.SECONDS));
			queue.close();
			release.countDown();
			// the work of another viewer on the same executor is not held up by the stale entries
			final CountDownLatch other = new CountDownLatch(1);
			executor.submit(other::countDown);
			assertTrue(other.await(5, TimeUnit.SECONDS));
			assertEquals(1, prepared.get());
			assertTrue(queue.isEmpty());
			queue.loadNext();
			queue.add(() -> {
				prepared.incrementAndGet();
				return 1;
			}, () -> {
			});
			assertTrue(queue.isEmpty());
			Thread.sleep(50);
			assertEquals(1, prepared.get());
		}
		finally {
			executor.shutdownNow();
		}
	}

	@Test
	void aFinishedResultCountsAgainstTheLimitUntilItsUploadIsOver() throws Exception {
		final ExecutorService executor = Executors.newFixedThreadPool(1);
		try {
			final TextureLoadQueue queue = new TextureLoadQueue(executor, 1, 100, ROOMY);
			final AtomicInteger prepared = new AtomicInteger();
			final AtomicInteger preparedDuringUpload = new AtomicInteger(-1);
			for (int i = 0; i < 2; i++) {
				queue.add(() -> {
					prepared.incrementAndGet();
					return 100;
				}, () -> {
					try {
						Thread.sleep(100);
					}
					catch (final InterruptedException e) {
						Thread.currentThread().interrupt();
					}
					preparedDuringUpload.compareAndSet(-1, prepared.get());
				});
			}
			waitFor(() -> prepared.get() == 1);
			while (preparedDuringUpload.get() == -1) {
				queue.loadNext();
			}
			assertEquals(1, preparedDuringUpload.get());
			waitFor(() -> prepared.get() == 2);
		}
		finally {
			executor.shutdownNow();
		}
	}

	@Test
	void aFinishInStepsIsGoneOnWithBeforeTheNextAndCountsUntilItsEnd() throws Exception {
		final ExecutorService executor = Executors.newFixedThreadPool(1);
		try {
			final TextureLoadQueue queue = new TextureLoadQueue(executor, 1, 100, ROOMY);
			final List<String> done = new ArrayList<>();
			final AtomicInteger prepared = new AtomicInteger();
			final int[] steps = { 3 };
			queue.addInSteps(prepared::incrementAndGet, () -> {
				done.add("first");
				return --steps[0] == 0;
			});
			queue.add(() -> 100, () -> done.add("second"));
			waitFor(() -> prepared.get() == 1);
			while (!queue.isEmpty()) {
				assertEquals(done.size() < 3 ? 2 : 1, queue.size());
				queue.loadNext();
			}
			assertEquals("[first, first, first, second]", done.toString());
			assertFalse(queue.finishReady());
		}
		finally {
			executor.shutdownNow();
		}
	}

	/** Returns once both threads of the executor have run what it was given before this. */
	private static void passThroughBoth(final ExecutorService executor) throws Exception {
		final CyclicBarrier both = new CyclicBarrier(2);
		final Future<?> first = executor.submit(() -> both.await(10, TimeUnit.SECONDS));
		final Future<?> second = executor.submit(() -> both.await(10, TimeUnit.SECONDS));
		first.get(20, TimeUnit.SECONDS);
		second.get(20, TimeUnit.SECONDS);
	}

	private static void await(final CountDownLatch latch) {
		try {
			latch.await(5, TimeUnit.SECONDS);
		}
		catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	private static void waitFor(final BooleanSupplier condition) throws InterruptedException {
		final long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
		while (!condition.getAsBoolean() && (System.nanoTime() < end)) {
			Thread.sleep(5);
		}
		assertTrue(condition.getAsBoolean());
	}
}
