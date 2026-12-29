package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.etheller.warsmash.parsers.fdf.frames.KeptTextLayout;

/** The seconds a button cools down yet, as text: whole ones, rounded up. The text is made only when they change. */
final class CooldownNumber {
	/** The text and its shadow as laid out last, for a console that draws them itself. */
	final KeptTextLayout front = new KeptTextLayout();
	final KeptTextLayout shadow = new KeptTextLayout();
	private int seconds;
	private String text;

	/** @return null once the cooldown is over */
	String of(final float secondsLeft) {
		if (!(secondsLeft > 0)) {
			return null;
		}
		final int whole = (int) Math.ceil(secondsLeft);
		if (whole != this.seconds) {
			this.seconds = whole;
			this.text = Integer.toString(whole);
		}
		return this.text;
	}
}
