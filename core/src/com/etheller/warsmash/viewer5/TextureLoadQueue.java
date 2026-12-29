package com.etheller.warsmash.viewer5;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

/**
 * Textures whose decoding and compressing runs on helper threads while the game thread goes on with other loading,
 * and whose last step, the upload, runs on the game thread once the helper is done.
 * <p>
 * The helpers start the next texture themselves when they finish one, so they do not wait for the game thread to come
 * back for a texture first. What stops them running ahead is the bytes of the results that are done but not yet
 * uploaded.
 */
public final class TextureLoadQueue implements AutoCloseable {
	private static final long TIGHT_HEAP_BYTES = 96L << 20;
	private static final int TIGHT_READY_DIVISOR = 4;
	private ExecutorService executor;
	private int threads;
	private final long readyLimit;
	private final BooleanSupplier heapTight;
	private final Object lock = new Object();
	private final Deque<Entry> entries = new ArrayDeque<>();
	private int running;
	private long readyBytes;
	private boolean closed;
	/** The texture whose finish has more to do. */
	private Entry finishing;

	/**
	 * @param executor   runs the preparations, with this many threads
	 * @param readyLimit the bytes of finished preparations after which no further one starts
	 */
	public TextureLoadQueue(final ExecutorService executor, final int threads, final long readyLimit) {
		this(executor, threads, readyLimit, TextureLoadQueue::isHeapTight);
	}

	/** @param heapTight whether memory is short, asked each time preparations may start */
	TextureLoadQueue(final ExecutorService executor, final int threads, final long readyLimit,
			final BooleanSupplier heapTight) {
		this.executor = executor;
		this.threads = threads;
		this.readyLimit = readyLimit;
		this.heapTight = heapTight;
	}

	/** Has the preparations that start from now on run on these helpers, this many at once. */
	void setHelpers(final ExecutorService executor, final int threads) {
		synchronized (this.lock) {
			this.executor = executor;
			this.threads = threads;
			startReady();
		}
	}

	/**
	 * @param prepare runs on a helper thread and may not touch OpenGL or anything the game thread uses; it returns the
	 *                bytes of the result it holds
	 * @param finish  runs on the game thread after prepare, from {@link #loadNext()}
	 */
	public void add(final LongSupplier prepare, final Runnable finish) {
		addInSteps(prepare, () -> {
			finish.run();
			return true;
		});
	}

	/** @param finish does a part of its work each time it is run, and returns whether that was the last */
	public void addInSteps(final LongSupplier prepare, final BooleanSupplier finish) {
		addInSteps(prepare, finish, () -> {
		});
	}

	/**
	 * @param discard frees what is held for the texture, instead of its finish when the queue is closed before that has
	 *                begun; it runs once, on the thread that closes or on the helper
	 */
	public void addInSteps(final LongSupplier prepare, final BooleanSupplier finish, final Runnable discard) {
		synchronized (this.lock) {
			if (!this.closed) {
				this.entries.add(new Entry(prepare, finish, discard));
				startReady();
				return;
			}
		}
		discard.run();
	}

	/**
	 * Drops the queued textures. Preparations that have not started when their helper gets to them return at once, so
	 * a shared executor is not held up by the work of a viewer that is gone; one already running finishes alone.
	 */
	@Override
	public void close() {
		final List<Entry> dropped = new ArrayList<>();
		synchronized (this.lock) {
			this.closed = true;
			for (final Entry entry : this.entries) {
				if (entry.done || !entry.begun) {
					dropped.add(entry);
				}
			}
			this.entries.clear();
			this.finishing = null;
			this.readyBytes = 0;
		}
		for (final Entry entry : dropped) {
			entry.discard.run();
		}
	}

	public boolean isEmpty() {
		synchronized (this.lock) {
			return (this.finishing == null) && this.entries.isEmpty();
		}
	}

	public int size() {
		synchronized (this.lock) {
			return this.entries.size() + (this.finishing == null ? 0 : 1);
		}
	}

	/** Finishes the first queued texture whose preparation is done, or a part of it; when none is done it waits a moment for the first. */
	public void loadNext() {
		if (finishReady()) {
			return;
		}
		final Future<?> first;
		synchronized (this.lock) {
			final Entry head = this.entries.peekFirst();
			first = head == null ? null : head.future;
		}
		if (first != null) {
			try {
				first.get(2, TimeUnit.MILLISECONDS);
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			catch (final java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
				// a failed preparation is seen as an unprepared texture by its finish
			}
		}
	}

	/**
	 * Finishes the first queued texture whose preparation is done, or a part of it, without waiting; one that is begun
	 * is gone on with before the next. False when none is done yet.
	 */
	public boolean finishReady() {
		Entry done;
		synchronized (this.lock) {
			startReady();
			done = this.finishing;
			for (final Iterator<Entry> iterator = this.entries.iterator(); (done == null) && iterator.hasNext();) {
				final Entry entry = iterator.next();
				if (entry.done) {
					iterator.remove();
					done = entry;
				}
			}
		}
		if (done == null) {
			return false;
		}
		boolean over = true;
		try {
			over = done.finish.getAsBoolean();
		}
		finally {
			// the result holds its memory until the upload is over
			synchronized (this.lock) {
				this.finishing = over || this.closed ? null : done;
				if (over && !this.closed) {
					this.readyBytes -= done.bytes;
					startReady();
				}
			}
		}
		return true;
	}

	/** Starts the preparations in order while a helper is free and the finished results are not too many. */
	private void startReady() {
		if (this.closed) {
			return;
		}
		final boolean tight = this.heapTight.getAsBoolean();
		for (final Entry entry : this.entries) {
			if (entry.future != null) {
				continue;
			}
			if ((this.running >= (tight ? 1 : this.threads))
					|| (this.readyBytes >= (tight ? this.readyLimit / TIGHT_READY_DIVISOR : this.readyLimit))) {
				return;
			}
			this.running++;
			entry.future = this.executor.submit(() -> run(entry));
		}
	}

	/**
	 * Whether the heap is short enough that the work of two helpers (each a decoded texture of some 20 MB beside its
	 * file and result) and a full queue of results could not all fit: one helper at a time and a smaller queue then.
	 */
	private static boolean isHeapTight() {
		final Runtime runtime = Runtime.getRuntime();
		final long free = runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory());
		return free < TIGHT_HEAP_BYTES;
	}

	private void run(final Entry entry) {
		long bytes = 0;
		try {
			synchronized (this.lock) {
				if (this.closed) {
					return;
				}
				entry.begun = true;
			}
			bytes = entry.prepare.getAsLong();
		}
		finally {
			boolean late = false;
			synchronized (this.lock) {
				entry.bytes = bytes;
				entry.done = true;
				this.running--;
				if (!this.closed) {
					this.readyBytes += bytes;
					startReady();
				}
				late = this.closed && entry.begun;
			}
			if (late) {
				entry.discard.run();
			}
		}
	}

	private static final class Entry {
		private final LongSupplier prepare;
		private final BooleanSupplier finish;
		private final Runnable discard;
		private Future<?> future;
		private boolean begun;
		private boolean done;
		private long bytes;

		private Entry(final LongSupplier prepare, final BooleanSupplier finish, final Runnable discard) {
			this.prepare = prepare;
			this.finish = finish;
			this.discard = discard;
		}
	}
}
