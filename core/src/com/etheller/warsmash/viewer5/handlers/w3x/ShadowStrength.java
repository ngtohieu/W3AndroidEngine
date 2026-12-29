package com.etheller.warsmash.viewer5.handlers.w3x;

/**
 * How much of a finished picture the model shadows on the ground take away, from the light they keep off it: what is left
 * is the ambient light's part of all the light, on a screen's scale.
 */
final class ShadowStrength {
	private static final float MOST = 0.75f;

	private ShadowStrength() {
	}

	/**
	 * @param sun       the intensity of the day and night light's direct part
	 * @param ambient   the intensity of its ambient part
	 * @param sunHeight the sine of its height over the ground
	 */
	static float of(final float sun, final float ambient, final float sunHeight) {
		final float direct = Math.max(0f, sun * sunHeight);
		if (direct == 0f) {
			return 0f;
		}
		final double left = Math.pow(Math.max(0f, ambient) / (Math.max(0f, ambient) + direct), 1 / 2.2);
		return (float) Math.max(0, Math.min(MOST, 1 - left));
	}
}
