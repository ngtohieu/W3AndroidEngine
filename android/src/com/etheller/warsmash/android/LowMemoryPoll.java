package com.etheller.warsmash.android;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;

import com.etheller.warsmash.util.LowMemoryAlarm;

/**
 * Asks the system whether it is short of memory while the game is on the screen: from Android 14 on it no longer tells
 * a running app (onTrimMemory gets neither RUNNING_LOW nor RUNNING_CRITICAL).
 */
final class LowMemoryPoll {
	private static final String TAG = "Warsmash";
	private static final long PERIOD_MILLIS = 5000;
	private static final ScheduledExecutorService POLLER = Executors.newSingleThreadScheduledExecutor(runnable -> {
		final Thread thread = new Thread(runnable, "low-memory-poll");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});

	private final ActivityManager manager;
	private final Runnable onLow;
	private final ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
	private final LowMemoryAlarm alarm = new LowMemoryAlarm();
	private ScheduledFuture<?> polling;

	/** @param onLow gives memory back; called on the polling thread */
	LowMemoryPoll(final Context context, final Runnable onLow) {
		this.manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
		this.onLow = onLow;
	}

	static boolean isNeeded() {
		return Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE;
	}

	void start() {
		if (this.polling == null) {
			this.polling = POLLER.scheduleWithFixedDelay(this::poll, PERIOD_MILLIS, PERIOD_MILLIS,
					TimeUnit.MILLISECONDS);
		}
	}

	void stop() {
		if (this.polling != null) {
			this.polling.cancel(false);
			this.polling = null;
		}
	}

	private void poll() {
		final long start = SystemClock.elapsedRealtimeNanos();
		this.manager.getMemoryInfo(this.info);
		final long end = SystemClock.elapsedRealtimeNanos();
		if (this.alarm.read(this.info.lowMemory, end / 1_000_000)) {
			Log.i(TAG, "Memory low: avail=" + (this.info.availMem >> 20) + "MB threshold="
					+ (this.info.threshold >> 20) + "MB, asked in " + ((end - start) / 1000) + " us");
			this.onLow.run();
		}
	}
}
