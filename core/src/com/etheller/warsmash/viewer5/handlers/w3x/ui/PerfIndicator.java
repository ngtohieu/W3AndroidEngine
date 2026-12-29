package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.Locale;
import java.util.TimeZone;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.launcher.LauncherOptions;
import com.etheller.warsmash.parsers.fdf.frames.KeptTextLayout;
import com.etheller.warsmash.util.FrameSampler;

/**
 * The speed of the game drawn in a corner of the screen, as the player chose it in the Options: nothing, the frame
 * rate, or the frame times with the device's temperature and memory too; after it the time of day and the player's
 * actions per minute, each if chosen. The text is made twice a second.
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

	private static final int SHOWN_CLOCK = 4;
	private static final int SHOWN_ACTIONS = 8;
	private static final long TEXT_NANOS = 500_000_000L;

	private static volatile Probe probe;

	private final FrameSampler sampler = new FrameSampler();
	private final StringBuilder builder = new StringBuilder(96);
	private String text = "";
	private final KeptTextLayout layout = new KeptTextLayout();
	/** The widest the text has been in this mode, so that it does not jump as its figures change. */
	private float widest;
	/** The mode with SHOWN_CLOCK and SHOWN_ACTIONS, or -1. */
	private int shownMode = -1;
	private long madeNanos;
	/** The player's actions in the last minute, null where there is no game. */
	private final ActionRate actions;

	public PerfIndicator() {
		this(null);
	}

	PerfIndicator(final ActionRate actions) {
		this.actions = actions;
	}

	public static void installProbe(final Probe platformProbe) {
		probe = platformProbe;
	}

	/** The device's thermal status (0 none ... 6 shutdown), -1 when it does not tell one. */
	static int thermalStatus() {
		final Probe platform = probe;
		return platform == null ? -1 : platform.thermalStatus();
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
		draw(batch, font, nowNanos, left, viewTop, barsLeft, barsBottom, margin, null);
	}

	/** @param taken what stands on the screen already, which the text goes to the right of; null for nothing */
	public void draw(final Batch batch, final BitmapFont font, final long nowNanos, final float left,
			final float viewTop, final float barsLeft, final double barsBottom, final float margin,
			final Rectangle taken) {
		final GameOptions options = GameOptions.get();
		final int mode = options.getPerfIndicator();
		final int shown = mode | (options.isShowClock() ? SHOWN_CLOCK : 0)
				| ((this.actions != null) && options.isShowActions() ? SHOWN_ACTIONS : 0);
		if (mode == LauncherOptions.PERF_OFF) {
			this.sampler.reset();
			if (shown == LauncherOptions.PERF_OFF) {
				this.shownMode = -1;
				return;
			}
		}
		final boolean due = mode == LauncherOptions.PERF_OFF ? (nowNanos - this.madeNanos) >= TEXT_NANOS
				: this.sampler.frame(nowNanos);
		if (due || (shown != this.shownMode)) {
			if ((mode == LauncherOptions.PERF_OFF) || (this.sampler.fps() > 0)) {
				if (shown != this.shownMode) {
					this.widest = 0;
				}
				this.madeNanos = nowNanos;
				this.builder.setLength(0);
				if (mode != LauncherOptions.PERF_OFF) {
					format(mode, this.sampler, probe, this.builder);
				}
				if (shown != mode) {
					final long millis = System.currentTimeMillis();
					appendExtras(this.builder, mode >= LauncherOptions.PERF_FULL,
							(shown & SHOWN_CLOCK) == 0 ? -1 : minuteOfDay(millis, TimeZone.getDefault()),
							(shown & SHOWN_ACTIONS) == 0 ? -1 : this.actions.perMinute(nowNanos));
				}
				if (!this.text.contentEquals(this.builder)) {
					this.text = this.builder.toString();
				}
				this.shownMode = shown;
				font.setColor(Color.YELLOW);
				this.widest = Math.max(this.widest, this.layout.of(font, this.text).width);
			}
		}
		if (this.text.isEmpty()) {
			return;
		}
		font.setColor(Color.YELLOW);
		final float top = top(viewTop, reaches(left + this.widest + margin, barsLeft) ? barsBottom : Double.NaN, margin);
		final GlyphLayout glyphs = this.layout.of(font, this.text);
		font.draw(batch, glyphs, beside(left, this.widest, top, glyphs.height, taken, margin), top);
	}

	/** Where the text starts so that it lies on nothing that is taken. */
	static float beside(final float left, final float width, final float top, final float height,
			final Rectangle taken, final float margin) {
		final boolean clear = (taken == null) || (left >= (taken.x + taken.width + margin))
				|| ((left + width + margin) <= taken.x) || ((top - height - margin) >= (taken.y + taken.height))
				|| ((top + margin) <= taken.y);
		return clear ? left : taken.x + taken.width + margin;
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

	static int minuteOfDay(final long millis, final TimeZone zone) {
		return (int) Math.floorMod(Math.floorDiv(millis + zone.getOffset(millis), 60_000L), 24 * 60L);
	}

	/**
	 * The time of day and the actions per minute behind the text of the speed.
	 *
	 * @param ownLine whether that text is too long for them to follow on its line
	 * @param minuteOfDay the time, or -1 to leave it out
	 * @param actions the actions, or -1 to leave them out
	 */
	static void appendExtras(final StringBuilder out, final boolean ownLine, final int minuteOfDay, final int actions) {
		String gap = out.length() == 0 ? "" : ownLine ? "\n" : "  ";
		if (minuteOfDay >= 0) {
			final int hour = minuteOfDay / 60;
			final int minute = minuteOfDay % 60;
			out.append(gap).append((char) ('0' + (hour / 10))).append((char) ('0' + (hour % 10))).append(':')
					.append((char) ('0' + (minute / 10))).append((char) ('0' + (minute % 10)));
			gap = "  ";
		}
		if (actions >= 0) {
			out.append(gap).append("APM: ").append(actions);
		}
	}

	/** The text for a mode, in the builder given. */
	static StringBuilder format(final int mode, final FrameSampler sampler, final Probe platform,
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
		return out;
	}
}
