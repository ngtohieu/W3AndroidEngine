package com.etheller.warsmash.util;

import java.util.concurrent.TimeUnit;

import com.etheller.warsmash.datasources.GraphicsSettings;

/**
 * When a hot device draws less, and how much less. It starts at the thermal status "severe" and ends only after the
 * status has been "light" or below for a while: drawing less cools the device to just under severe, and ending there
 * would heat it again at once.
 */
public final class HeatGuard {
	/** Android's PowerManager.THERMAL_STATUS_SEVERE. */
	static final int SEVERE = 3;
	/** Android's PowerManager.THERMAL_STATUS_LIGHT. */
	static final int COOLED = 1;
	static final long COOLED_NANOS = TimeUnit.SECONDS.toNanos(30);
	/** The frames a second of a hot device. */
	static final int HOT_FPS = 30;

	private boolean hot;
	private boolean cooling;
	private long cooledSince;

	/**
	 * Takes the status the device tells now.
	 *
	 * @param status   0 (none) to 6 (shutdown), negative on a device that does not tell it
	 * @param nowNanos a monotonic clock
	 * @return whether less is to be drawn
	 */
	public boolean report(final int status, final long nowNanos) {
		if (status >= SEVERE) {
			this.hot = true;
		}
		else if (status < 0) {
			this.hot = false;
		}
		if (!this.hot || (status > COOLED)) {
			this.cooling = false;
			return this.hot;
		}
		if (!this.cooling) {
			this.cooling = true;
			this.cooledSince = nowNanos;
		}
		if ((nowNanos - this.cooledSince) >= COOLED_NANOS) {
			this.hot = false;
			this.cooling = false;
		}
		return this.hot;
	}

	/** The render scale in percent of a hot device: the next lower one the Options offer, or the same at the lowest. */
	public static int renderScale(final int chosen) {
		for (final int scale : GraphicsSettings.RENDER_SCALES) {
			if (scale < chosen) {
				return scale;
			}
		}
		return chosen;
	}

	/** The frame rate cap of a hot device, for the one the player chose (0 for none). */
	public static int frameCap(final int chosen) {
		return chosen <= 0 ? HOT_FPS : Math.min(chosen, HOT_FPS);
	}
}
