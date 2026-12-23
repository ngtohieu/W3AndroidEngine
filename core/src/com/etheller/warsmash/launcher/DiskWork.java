package com.etheller.warsmash.launcher;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * What the launcher does to the player's files, one after another in the order it was pressed, on a thread of its own:
 * a slow disk or a file another program holds never keeps the interface waiting. The lists are read by
 * {@link GameCatalog}, which has a thread for that.
 */
public final class DiskWork {
	/** Work with an answer. */
	public interface Work<T> {
		T run() throws Exception;
	}

	private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
		final Thread thread = new Thread(runnable, "LauncherDisk");
		thread.setDaemon(true);
		return thread;
	});
	private final Consumer<Runnable> main;

	/** @param main runs the answers on the thread that asked */
	public DiskWork(final Consumer<Runnable> main) {
		this.main = main;
	}

	/** Work nobody waits for. */
	public void run(final Runnable work) {
		this.worker.execute(() -> {
			try {
				work.run();
			}
			catch (final RuntimeException e) {
				LauncherLog.e("The launcher's file work failed", e);
			}
		});
	}

	/** Work whose answer goes back to the thread that asked; null when it failed. */
	public <T> void run(final Work<T> work, final Consumer<T> done) {
		this.worker.execute(() -> {
			T value = null;
			try {
				value = work.run();
			}
			catch (final Exception e) {
				LauncherLog.e("The launcher's file work failed", e);
			}
			final T answer = value;
			this.main.accept(() -> done.accept(answer));
		});
	}

	/** Runs on the thread that asked, once everything pressed before is on the disk. */
	public void then(final Runnable done) {
		run(() -> null, nothing -> done.run());
	}

	/**
	 * Waits until everything asked so far is done; for the threads that read what was written, and for the end of the
	 * program. Never on the interface thread.
	 */
	public void finish() {
		final CountDownLatch reached = new CountDownLatch(1);
		this.worker.execute(reached::countDown);
		try {
			reached.await(30, TimeUnit.SECONDS);
		}
		catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
