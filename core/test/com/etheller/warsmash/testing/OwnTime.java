package com.etheller.warsmash.testing;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;

/** What a thread itself needed. The clock also counts what the machine did meanwhile, and a busy one fails a test. */
public final class OwnTime {
	private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();

	private OwnTime() {
	}

	/** The time this thread was computing. */
	public static long nanos() {
		return THREADS.getCurrentThreadCpuTime();
	}

	/** How often this thread slept or waited for another; who waits for a lock looks again every few milliseconds. */
	public static long waits() {
		return THREADS.getThreadInfo(Thread.currentThread().getId()).getWaitedCount();
	}
}
