package com.etheller.warsmash.launcher.lan;

import com.etheller.warsmash.launcher.SkinArt;

import net.warsmash.lan.protocol.LanDelay;

/** The mark beside a player's delay: three rising bars, as many of them lit as the link is good. */
public final class LanDelayMark {
	public static final int BARS = 3;
	/** The mark's width for its height. */
	public static final float ASPECT = 1.1f;
	/** A bar's width as a part of the mark's; what is left stands between the bars. */
	public static final float BAR_WIDTH = 0.26f;
	private static final int FAIR = 0xFFFFD24A;

	private LanDelayMark() {
	}

	/** Where a bar begins, as a part of the mark's width. */
	public static float left(final int bar) {
		return (bar * (1 - BAR_WIDTH)) / (BARS - 1);
	}

	/** A bar's height as a part of the mark's; all stand on its lower edge. */
	public static float height(final int bar) {
		return (bar + 1f) / BARS;
	}

	/** A bar's colour as 0xAARRGGBB for a delay in ms that is known. */
	public static int color(final int bar, final int ms) {
		final int step = LanDelay.step(ms);
		if (bar >= step) {
			return SkinArt.Palette.OFF;
		}
		return step == LanDelay.GOOD ? SkinArt.Palette.OK : step == LanDelay.FAIR ? FAIR : SkinArt.Palette.ERROR;
	}
}
