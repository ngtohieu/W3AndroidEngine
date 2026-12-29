package com.etheller.warsmash.viewer5.handlers.w3x.environment;

/**
 * The settings of SetHDWaterParamsEx in the order of its arguments. The renderer uses the color, the opacity, the
 * reflection and the emission; the movement of the surface and the softness of its edge have no counterpart in it.
 */
public final class HdWater {
	public static final int RED = 0;
	public static final int GREEN = 1;
	public static final int BLUE = 2;
	public static final int OVERRIDE = 3;
	public static final int VERTEX_DISPLACEMENT = 4;
	public static final int MIN_OPACITY = 5;
	public static final int MAX_OPACITY = 6;
	public static final int REFLECTIVITY = 7;
	public static final int EMISSIVITY = 8;
	public static final int EDGE_SOFTNESS = 9;
	public static final int WAVE_STRENGTH = 10;
	public static final int ENV_MAP_STRENGTH = 11;
	public static final int COUNT = 12;

	private HdWater() {
	}

	/** What the editor writes into a map that sets nothing: the water of the tileset. */
	public static int[] defaults() {
		return new int[] { 0, 0, 0, 0, 20, 0, 100, 10, 0, 10, 100, 100 };
	}

	public static boolean overrides(final int[] water) {
		return water[OVERRIDE] != 0;
	}

	/** The color with the opacity of the shallowest water, or of the deep one. */
	static void color(final int[] water, final boolean deep, final float[] out) {
		for (int i = 0; i < 3; i++) {
			out[i] = clamp(water[RED + i] / 255f);
		}
		out[3] = percent(water[deep ? MAX_OPACITY : MIN_OPACITY]);
	}

	/** The part of the picture that is the mirrored sky. */
	static float reflection(final int[] water) {
		return percent(water[REFLECTIVITY]) * percent(water[ENV_MAP_STRENGTH]);
	}

	static float emission(final int[] water) {
		return percent(water[EMISSIVITY]);
	}

	private static float percent(final int value) {
		return clamp(value / 100f);
	}

	private static float clamp(final float value) {
		return Math.min(1, Math.max(0, value));
	}
}