package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntFunction;

/**
 * The colours of the life bars in team colours, each read once from the game's team colour and then kept. The bar lies
 * on black, so a colour too dark to be seen there is mixed with white, and black takes the grey team colour.
 */
final class TeamBarColors {
	private static final int GREY_TEAM_COLOR = 8;
	private static final float BLACK = 0.12f;
	static final float MIN_LUMA = 0.3f;

	private final IntFunction<float[]> teamColors;
	private final Map<Integer, float[]> colors = new HashMap<>();

	TeamBarColors(final IntFunction<float[]> teamColors) {
		this.teamColors = teamColors;
	}

	float[] get(final int teamColor) {
		float[] color = this.colors.get(teamColor);
		if (color == null) {
			color = readable(this.teamColors.apply(teamColor));
			this.colors.put(teamColor, color);
		}
		return color;
	}

	private float[] readable(final float[] team) {
		if (Math.max(team[0], Math.max(team[1], team[2])) < BLACK) {
			return this.teamColors.apply(GREY_TEAM_COLOR).clone();
		}
		final float[] color = team.clone();
		final float luma = luma(color);
		if (luma < MIN_LUMA) {
			final float white = (MIN_LUMA - luma) / (1 - luma);
			for (int i = 0; i < 3; i++) {
				color[i] += (1 - color[i]) * white;
			}
		}
		return color;
	}

	static float luma(final float[] rgb) {
		return (0.299f * rgb[0]) + (0.587f * rgb[1]) + (0.114f * rgb[2]);
	}
}
