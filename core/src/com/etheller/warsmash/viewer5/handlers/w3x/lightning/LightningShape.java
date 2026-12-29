package com.etheller.warsmash.viewer5.handlers.w3x.lightning;

/** The measures of a lightning's bent line, by the columns of its row in the lightning table. */
final class LightningShape {
	static final int MAX_SEGMENTS = 254;

	private LightningShape() {
	}

	/** How many points the bolt's line has, its two ends among them: a segment each AvgSegLen and two more. */
	static int points(final float length, final float averageSegmentLength) {
		final float whole = averageSegmentLength > 0 ? (float) Math.floor(length / averageSegmentLength) : 0;
		return (int) Math.min(MAX_SEGMENTS, whole + 2) + 1;
	}

	/** The share of a new random place a point takes in a frame of this length, a quarter at sixty a second. */
	static float weight(final float dt) {
		return 1 - (float) Math.pow(0.75, dt * 60);
	}
}
