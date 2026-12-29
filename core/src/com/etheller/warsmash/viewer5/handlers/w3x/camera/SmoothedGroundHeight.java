package com.etheller.warsmash.viewer5.handlers.w3x.camera;

/**
 * The camera follows a blurred ground height, not the height under the target: it sits tens of units under a hilltop
 * and above a valley floor. A Gaussian over the ground heights fits the measured points. The ground is the bed under
 * water too: over a lake the camera sinks with it.
 */
public final class SmoothedGroundHeight implements GameCameraManager.GroundHeight {
	private static final float SIGMA = 500;
	private static final float STEP = 128;
	private static final int RADIUS = 8;

	private final GameCameraManager.GroundHeight ground;
	private float lastX = Float.NaN;
	private float lastY;
	private float lastHeight;

	public SmoothedGroundHeight(final GameCameraManager.GroundHeight ground) {
		this.ground = ground;
	}

	@Override
	public float at(final float x, final float y) {
		if ((x == this.lastX) && (y == this.lastY)) {
			return this.lastHeight;
		}
		float sum = 0;
		float weights = 0;
		for (int dy = -RADIUS; dy <= RADIUS; dy++) {
			for (int dx = -RADIUS; dx <= RADIUS; dx++) {
				final float distance2 = ((dx * dx) + (dy * dy)) * STEP * STEP;
				final float weight = (float) Math.exp((-0.5 * distance2) / (SIGMA * SIGMA));
				sum += weight * this.ground.at(x + (dx * STEP), y + (dy * STEP));
				weights += weight;
			}
		}
		this.lastX = x;
		this.lastY = y;
		this.lastHeight = sum / weights;
		return this.lastHeight;
	}
}
