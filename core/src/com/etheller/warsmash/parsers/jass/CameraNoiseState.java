package com.etheller.warsmash.parsers.jass;

/**
 * Whether a script's camera shake is running: it goes on moving the camera until both of its sources are set to a
 * magnitude of zero, so that is the only end it has.
 */
public final class CameraNoiseState {
	private boolean sourceActive;
	private boolean targetActive;

	void setSource(final float magnitude) {
		this.sourceActive = magnitude != 0;
	}

	void setTarget(final float magnitude) {
		this.targetActive = magnitude != 0;
	}

	/** True while a shake still moves the camera, so a read of the camera is not the steady value. */
	boolean isShaking() {
		return this.sourceActive || this.targetActive;
	}
}
