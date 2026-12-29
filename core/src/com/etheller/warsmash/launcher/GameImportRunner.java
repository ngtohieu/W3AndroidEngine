package com.etheller.warsmash.launcher;

import java.io.File;
import java.io.IOException;

import com.etheller.warsmash.util.ProgramLock;
import com.nikoltu.w3prep.FolderAccess;

/**
 * Runs the work of a {@link GameImport} on threads of its own, so the launcher's window (or the Android service that
 * outlives it) only starts it, reads the flow, and passes on the player's answers and the device's state.
 */
public final class GameImportRunner {
	private static final long PAUSE_CHECK_MILLIS = 1000;

	/** Free memory as the device tells it now. */
	public interface Memory {
		long freeBytes();
	}

	/** Called on the runner's thread once the package is the game data, before the flow says so. */
	public interface Committed {
		void committed(File target);
	}

	public final GameImport flow;
	/** What the Done window asks about the original archives; it belongs to the build, which outlives the window. */
	public final SetupWindows.ImportState state = new SetupWindows.ImportState();
	private final GameImport.Backend backend;
	private final File target;
	private final Memory memory;
	private final Committed committed;
	private Thread thread;
	/** Whether the thread is a build's rather than a plan's. */
	private boolean building;
	/** The game as it is read when it has no folder path (a picked document tree); null for a folder. */
	private volatile FolderAccess access;
	/** Where a build the system kills finds that game again; null when the game is a folder or cannot be found again. */
	private volatile String reference;

	public GameImportRunner(final GameImport flow, final GameImport.Backend backend, final File target,
			final Memory memory, final Committed committed) {
		this.flow = flow;
		this.backend = backend;
		this.target = target;
		this.memory = memory;
		this.committed = committed;
	}

	public File target() {
		return this.target;
	}

	/** Reads the game and plans its package. */
	public synchronized void plan(final File source) {
		plan(source, null);
	}

	/**
	 * Reads a game through a folder access that has no path of its own (a picked document tree) and plans its package;
	 * the source is then only a name for the player and the log.
	 */
	public synchronized void plan(final File source, final FolderAccess access) {
		plan(source, access, null);
	}

	/**
	 * The same, with the address that finds the picked tree again after the process was killed in the middle of the
	 * build; the player's permission to read it has to outlast the process.
	 */
	public synchronized void plan(final File source, final FolderAccess access, final String reference) {
		// A flow already started has no thread for the moment between its start and the build's; planning then would
		// take its phase away.
		if (alive() || this.flow.busy()) {
			return;
		}
		this.access = access;
		this.reference = reference;
		this.flow.planning(source);
		this.building = false;
		this.thread = new Thread(() -> planNow(source), "GameImportPlan");
		this.thread.setDaemon(true);
		this.thread.start();
	}

	/** Throws away what a stopped build wrote and plans again. */
	public synchronized void startOver() {
		final File source = this.flow.source();
		if (alive() || (source == null)) {
			return;
		}
		this.flow.planning(source);
		this.building = false;
		this.thread = new Thread(() -> {
			DataManifest.awaitRemoval();
			try (ProgramLock lock = lock()) {
				this.backend.startOver(this.target);
				GameImport.forget(this.target, true);
			}
			catch (final GameImport.Failed e) {
				failed(e);
				return;
			}
			planNow(source);
		}, "GameImportPlan");
		this.thread.setDaemon(true);
		this.thread.start();
	}

	private void planNow(final File source) {
		// The flow is already planning, so a removal that starts from here on leaves the folder alone.
		DataManifest.awaitRemoval();
		try (ProgramLock lock = lock()) {
			final FolderAccess picked;
			synchronized (this) {
				picked = this.access;
			}
			if ((picked == null) && GameImport.sourceChanged(this.target, source)) {
				this.flow.log("the game changed since the stopped build");
				GameImport.forget(this.target, true);
			}
			final GameImport.Plan plan = picked != null ? this.backend.plan(picked, this.target)
					: this.backend.plan(source, this.target);
			final long free = DataPackage.freeBytesFor(this.target);
			final long memoryFree = this.memory.freeBytes();
			this.flow.planned(plan, free, memoryFree, this.backend.workers(memoryFree));
		}
		catch (final GameImport.Failed e) {
			failed(e);
		}
		catch (final RuntimeException e) {
			this.flow.log("plan " + e);
			this.flow.fail(GameImport.Failure.SOURCE_UNREADABLE, "");
		}
	}

	private void failed(final GameImport.Failed e) {
		this.flow.log(String.valueOf(e.getMessage()));
		if (e.getCause() != null) {
			this.flow.log("cause " + e.getCause());
		}
		this.flow.fail(e);
	}

	private boolean alive() {
		return (this.thread != null) && this.thread.isAlive();
	}

	/**
	 * Starts a fresh plan by itself once it can run: the player was asked nothing but "Import game files". A stopped
	 * build to go on, or a plan the space or memory does not allow, stays for the window to ask about.
	 *
	 * @return whether the build was started
	 */
	public synchronized boolean startIfClear() {
		final GameImport.Plan plan = this.flow.plan();
		if ((this.flow.phase() != GameImport.Phase.PLANNED) || (plan == null) || plan.continues()
				|| !this.flow.canStart()) {
			return false;
		}
		this.flow.start();
		build();
		return true;
	}

	/** Writes the package once the flow runs, then puts it in place. */
	public synchronized void build() {
		final Thread before = alive() ? this.thread : null;
		if (((before != null) && this.building) || (this.flow.phase() != GameImport.Phase.RUNNING)) {
			return;
		}
		this.building = true;
		this.thread = new Thread(() -> {
			if ((before == null) || awaitPlan(before)) {
				buildNow();
			}
		}, "GameImportBuild");
		this.thread.setDaemon(true);
		this.thread.start();
	}

	/**
	 * The flow shows a plan a moment before the thread that made it ends and lets go of the target.
	 *
	 * @return whether the build is still wanted
	 */
	private boolean awaitPlan(final Thread plan) {
		try {
			plan.join();
		}
		catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		if (this.flow.active()) {
			return true;
		}
		this.backend.close();
		return false;
	}

	/** The target is written by one import at a time, also when the launcher runs twice. */
	private ProgramLock lock() throws GameImport.Failed {
		final ProgramLock lock = ProgramLock.tryTake(this.target);
		if (lock == null) {
			throw new GameImport.Failed(GameImport.Failure.TARGET_BUSY, "", this.target + " is being written by another import",
					null);
		}
		return lock;
	}

	private void buildNow() {
		try (ProgramLock lock = lock()) {
			buildLocked();
		}
		catch (final GameImport.Failed e) {
			this.backend.close();
			failed(e);
		}
	}

	private void buildLocked() {
		final File source = this.flow.source();
		final boolean folder = this.access == null;
		if (folder && !GameImport.continuesFrom(this.target, source)) {
			GameImport.forget(this.target, true);
		}
		// The space may have gone since the plan was made, which can be long ago.
		final long free = DataPackage.freeBytesFor(this.target);
		if (free < this.flow.plan().neededBytes) {
			this.backend.close();
			this.flow.failForSpace(free);
			return;
		}
		final String state = folder ? GameImport.sourceState(source) : "";
		try {
			if (this.access == null) {
				GameImport.rememberSource(this.target, source);
			}
			else if (this.reference != null) {
				GameImport.rememberSource(this.target, this.reference);
			}
		}
		catch (final IOException e) {
			this.flow.log("note " + e);
		}
		try {
			while (true) {
				try {
					this.backend.write(this.flow.workers());
					break;
				}
				catch (final GameImport.Stopped e) {
					if (!waitWhilePaused()) {
						this.backend.close();
						return;
					}
				}
			}
			if (folder && !state.equals(GameImport.sourceState(source))) {
				// Some files are of the game before the change and some of the one after it.
				GameImport.forget(this.target, true);
				throw new GameImport.Failed(GameImport.Failure.SOURCE_CHANGED, "");
			}
			this.flow.progressed(this.backend.progress());
			this.flow.written();
			this.backend.commit(this.target);
			GameImport.forget(this.target, false);
			if (this.committed != null) {
				this.committed.committed(this.target);
			}
			this.flow.committed();
		}
		catch (final GameImport.Failed e) {
			this.backend.close();
			final long left = DataPackage.freeBytesFor(this.target);
			if ((e.failure == GameImport.Failure.WRITE_FAILED) && (left < DataPackage.SPARE_BYTES)) {
				this.flow.log(String.valueOf(e.getMessage()));
				this.flow.failForSpace(left);
				return;
			}
			failed(e);
		}
		catch (final RuntimeException e) {
			this.backend.close();
			this.flow.log("build " + e);
			this.flow.fail(GameImport.Failure.IO, "");
		}
	}

	/** @return true when the pause ended and the build goes on, false when it was cancelled meanwhile */
	private boolean waitWhilePaused() {
		while (this.flow.phase() == GameImport.Phase.PAUSED) {
			try {
				Thread.sleep(PAUSE_CHECK_MILLIS);
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
				return false;
			}
		}
		return this.flow.phase() == GameImport.Phase.RUNNING;
	}

	/** Takes the backend's progress into the flow; the window and the notification call it as they redraw. */
	public void tick() {
		this.flow.progressed(this.backend.progress());
	}

	/** The device's state; a pause stops the backend, which goes on from its files once the pause ends. */
	public void device(final float celsius, final boolean charging, final int percent) {
		if (this.flow.device(celsius, charging, percent)) {
			this.backend.stop();
		}
	}

	/** The player cancels; the files written so far stay for "Continue". */
	public void cancel() {
		this.flow.cancel();
		this.backend.stop();
		if (!alive()) {
			this.backend.close();
		}
	}

	/** Closes the game the flow read; the flow must not be running. */
	public void close() {
		if (!alive()) {
			this.backend.close();
		}
	}
}
