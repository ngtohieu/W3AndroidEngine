package com.etheller.warsmash.launcher;

/**
 * The flash of a button that asks to be looked at. The launcher's LAN button is lit for half a second and dark for half
 * a second, starting lit; the glow of the game's Quests button swells and fades in the same time.
 */
public final class ButtonFlash {
	/** Seconds of a lit or a dark phase. */
	public static final float PERIOD = 0.5f;
	/** The time of a flash that is not running. */
	public static final float OFF = -1;

	private ButtonFlash() {
	}

	/** @param time seconds since the flash began, or {@link #OFF} */
	public static boolean isLit(final float time) {
		return ((int) (time / PERIOD) % 2) == 0;
	}

	/** How strong the glow of a button is that swells softly, 0 to 1: dark when the flash begins, and full in the middle. */
	public static float glow(final float time) {
		return isRunning(time) ? (1 - (float) Math.cos((Math.PI * (time % (2 * PERIOD))) / PERIOD)) / 2 : 0;
	}

	public static boolean isRunning(final float time) {
		return time >= 0;
	}
}
