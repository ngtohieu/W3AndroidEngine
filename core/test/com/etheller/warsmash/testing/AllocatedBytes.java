package com.etheller.warsmash.testing;

import java.lang.management.ManagementFactory;

/** Counts what a thread allocates. */
public final class AllocatedBytes {
	private static final int WARM_UP = 8;
	private static final int FRAMES = 16;

	private AllocatedBytes() {
	}

	/**
	 * What one run allocates once what is made with the first ones is there. Few runs, so that they are interpreted:
	 * the compiler takes some objects away again, which the phones' compiler leaves.
	 */
	public static long perRun(final Runnable frame) {
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long thread = Thread.currentThread().getId();
		for (int i = 0; i < WARM_UP; i++) {
			frame.run();
			threads.getThreadAllocatedBytes(thread);
		}
		long least = Long.MAX_VALUE;
		for (int i = 0; i < FRAMES; i++) {
			final long before = threads.getThreadAllocatedBytes(thread);
			frame.run();
			least = Math.min(least, threads.getThreadAllocatedBytes(thread) - before);
		}
		return least;
	}
}
