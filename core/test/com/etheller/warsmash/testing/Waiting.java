package com.etheller.warsmash.testing;

import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/** Waits for a state that another thread or the disk brings about, however busy the machine is. */
public final class Waiting {
	/** Only reached when the state never comes. */
	public static final long LIMIT_SECONDS = 120;

	private Waiting() {
	}

	/** @return whether the state came before the limit */
	public static boolean until(final BooleanSupplier state) throws InterruptedException {
		final long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(LIMIT_SECONDS);
		while (!state.getAsBoolean()) {
			if ((System.nanoTime() - end) >= 0) {
				return false;
			}
			Thread.sleep(5);
		}
		return true;
	}
}
