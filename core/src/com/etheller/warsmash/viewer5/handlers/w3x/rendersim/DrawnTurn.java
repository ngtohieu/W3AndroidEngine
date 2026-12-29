package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

/**
 * The facing a unit is drawn with, turning after the facing the game has for it on the same curve as the facing scripts
 * read, whatever the frame rate: the speed changes once in a tick, and the frames between show the way to the next one.
 */
final class DrawnTurn {
	/** Seconds in which the turn goes on by one velocity. */
	static final float TICK = 0.03f;
	/** Degrees left that are not worth a turn. */
	private static final float SNAP = 0.1f;

	private float from;
	private float to;
	/** Degrees from the last tick's facing to the next one's, the short way. */
	private float step;
	private float velocity;
	/** The part of a tick gone since the last one. */
	private float elapsed;
	private boolean turning;

	void set(final float facing) {
		this.from = facing;
		this.turning = false;
		this.velocity = 0;
	}

	boolean isTurning() {
		return this.turning;
	}

	/** @return the facing in degrees after that many seconds */
	float turn(final OrientationInterpolation curve, final float gameFacing, final float deltaTime) {
		final float target = normalize(gameFacing);
		if (!this.turning) {
			if (this.from == target) {
				return this.from;
			}
			this.elapsed = 0;
			this.turning = true;
			takeStep(curve, target);
		}
		this.elapsed += deltaTime / TICK;
		while (this.elapsed >= 1) {
			this.elapsed -= 1;
			this.from = this.to;
			if ((this.from == target) && (this.velocity == 0)) {
				this.turning = false;
				return this.from;
			}
			takeStep(curve, target);
		}
		return normalize(this.from + (this.step * this.elapsed));
	}

	private void takeStep(final OrientationInterpolation curve, final float target) {
		float delta = target - this.from;
		if (delta < -180) {
			delta += 360;
		}
		if (delta > 180) {
			delta -= 360;
		}
		this.velocity = curve.nextVelocity(this.velocity, delta);
		this.step = (float) Math.toDegrees(this.velocity);
		if ((Math.abs(delta) <= Math.abs(this.step)) || (Math.abs(delta) < SNAP)) {
			this.step = delta;
			this.to = target;
			this.velocity = 0;
		}
		else {
			this.to = normalize(this.from + this.step);
		}
	}

	private static float normalize(final float degrees) {
		if ((degrees >= 0) && (degrees < 360)) {
			return degrees;
		}
		return ((degrees % 360) + 360) % 360;
	}
}
