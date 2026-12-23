package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.Locale;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.etheller.warsmash.launcher.LauncherOptions;
import com.etheller.warsmash.parsers.fdf.frames.KeptTextLayout;
import com.etheller.warsmash.util.FrameSampler;

/**
 * The speed of the game drawn in a corner of the screen, as the player chose it in the Options: nothing, the frame
 * rate, or the frame times with the device's temperature and memory too. The text is made twice a second.
 */
public final class PerfIndicator {
	/** What only the platform can tell. */
	public interface Probe {
		/** @return the device's temperature in degrees Celsius, NaN when it cannot be read */
		float temperatureC();

		/** @return the device's thermal status (0 none ... 6 shutdown), -1 when unknown */
		int thermalStatus();

		/** @return the memory the process holds outside the Java heap in bytes, -1 when unknown */
		long nativeBytes();
	}

	private static volatile Probe probe;

	private final FrameSampler sampler = new FrameSampler();
	private final StringBuilder builder = new StringBuilder(96);
	private String text = "";
	private final KeptTextLayout layout = new KeptTextLayout();
	/** The widest the text has been in this mode, so that it does not jump as its figures change. */
	private float widest;
	private int shownMode = -1;

	public static void installProbe(final Probe platformProbe) {
		probe = platformProbe;
	}

	/**
	 * Draws the indicator for this frame.
	 *
	 * @param nowNanos   a monotonic clock
	 * @param left       where the text starts
	 * @param viewTop    the top of what the interface shows
	 * @param barsLeft   where the bars at the top start; a text that reaches them goes under them
	 * @param barsBottom their lower edge, NaN without them
	 * @param margin     between the text and what is round it
	 */
	public void draw(final Batch batch, final BitmapFont font, final long nowNanos, final float left,
			final float viewTop, final float barsLeft, final double barsBottom, final float margin) {
		final int mode = GameOptions.get().getPerfIndicator();
		if (mode == LauncherOptions.PERF_OFF) {
			this.sampler.reset();
			this.shownMode = -1;
			return;
		}
		if (this.sampler.frame(nowNanos) || (mode != this.shownMode)) {
			if (this.sampler.fps() > 0) {
				if (mode != this.shownMode) {
					this.widest = 0;
				}
				this.text = format(mode, this.sampler, probe, this.builder);
				this.shownMode = mode;
				font.setColor(Color.YELLOW);
				this.widest = Math.max(this.widest, this.layout.of(font, this.text).width);
			}
		}
		if (this.text.isEmpty()) {
			return;
		}
		font.setColor(Color.YELLOW);
		font.draw(batch, this.layout.of(font, this.text), left,
				top(viewTop, reaches(left + this.widest + margin, barsLeft) ? barsBottom : Double.NaN, margin));
	}

	static boolean reaches(final float textRight, final float barsLeft) {
		return textRight > barsLeft;
	}

	/**
	 * Where the first line's top is.
	 *
	 * @param viewTop    the top of what the interface shows
	 * @param barsBottom the lower edge of the bars at the top, NaN without them
	 */
	static float top(final float viewTop, final double barsBottom, final float margin) {
		return (Double.isNaN(barsBottom) ? viewTop : (float) Math.min(viewTop, barsBottom)) - margin;
	}

	/** The text for a mode, made in the builder given. */
	static String format(final int mode, final FrameSampler sampler, final Probe platform,
			final StringBuilder out) {
		out.setLength(0);
		out.append(String.format(Locale.ROOT, "FPS: %.0f", sampler.fps()));
		if (mode >= LauncherOptions.PERF_FULL) {
			final Runtime runtime = Runtime.getRuntime();
			out.append(String.format(Locale.ROOT, "  Frame: %.1f ms (max %.1f)\n", sampler.averageMs(),
					sampler.worstMs()));
			if (platform != null) {
				final float temperature = platform.temperatureC();
				if (!Float.isNaN(temperature)) {
					out.append(String.format(Locale.ROOT, "Temp: %.1f C", temperature));
					final int status = platform.thermalStatus();
					if (status >= 2) {
						out.append(" (thermal ").append(status).append(')');
					}
					out.append("  ");
				}
			}
			out.append(String.format(Locale.ROOT, "Heap: %d/%d MB", (runtime.totalMemory() - runtime.freeMemory()) >> 20,
					runtime.maxMemory() >> 20));
			if (platform != null) {
				final long nativeBytes = platform.nativeBytes();
				if (nativeBytes >= 0) {
					out.append(String.format(Locale.ROOT, "  Native: %d MB", nativeBytes >> 20));
				}
			}
		}
		return out.toString();
	}
}
