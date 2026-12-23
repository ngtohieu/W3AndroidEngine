package com.etheller.warsmash.android;

import android.os.Handler;
import android.os.Looper;

import com.etheller.warsmash.launcher.DiskWork;

/**
 * The file work of every launcher screen of this process, in one order: a screen that Android makes again finds the
 * work of the one before it done first.
 */
final class LauncherDisk {
	static final DiskWork WORK = new DiskWork(new Handler(Looper.getMainLooper())::post);

	private LauncherDisk() {
	}
}
