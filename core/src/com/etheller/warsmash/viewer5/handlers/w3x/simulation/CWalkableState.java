package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;

/**
 * What the game knows of a destructable that units walk on: where its model stands and which animation it has played
 * since when. From this the height on it is the same on every machine, whatever is drawn.
 */
public class CWalkableState {
	private String model;
	private float z;
	private float facing;
	private float scaleX;
	private float scaleY;
	private float scaleZ;
	private String animation = "stand";
	private String queued;
	/** How far into the current animation it was when the next was queued, in ticks at speed 1. */
	@SavedDefault("0")
	private float queuedAt;
	private int startTick;
	/** How far into the animation it already was at the start tick, in ticks at speed 1. */
	private float startAt;
	private float speed = 1;

	/** @param model the Classic model's path, the same with any graphics */
	public CWalkableState(final String model, final float z, final float facing, final float scaleX,
			final float scaleY, final float scaleZ) {
		this.model = model;
		this.z = z;
		this.facing = facing;
		this.scaleX = scaleX;
		this.scaleY = scaleY;
		this.scaleZ = scaleZ;
	}

	public void play(final String animation, final int tick) {
		this.animation = animation;
		this.queued = null;
		this.startTick = tick;
		this.startAt = 0;
	}

	/** Played once the current one has ended. */
	public void queue(final String animation, final int tick) {
		this.queued = animation;
		this.queuedAt = ticksPlayed(tick);
	}

	public void setSpeed(final float speed, final int tick) {
		this.startAt = ticksPlayed(tick);
		this.startTick = tick;
		this.speed = speed;
	}

	/** How far into the current animation it is, in ticks at speed 1. */
	public float ticksPlayed(final int tick) {
		return this.startAt + ((tick - this.startTick) * this.speed);
	}

	public String getModel() {
		return this.model;
	}

	public float getZ() {
		return this.z;
	}

	public float getFacing() {
		return this.facing;
	}

	public float getScaleX() {
		return this.scaleX;
	}

	public float getScaleY() {
		return this.scaleY;
	}

	public float getScaleZ() {
		return this.scaleZ;
	}

	public String getAnimation() {
		return this.animation;
	}

	public String getQueued() {
		return this.queued;
	}

	public float getQueuedAt() {
		return this.queuedAt;
	}
}
