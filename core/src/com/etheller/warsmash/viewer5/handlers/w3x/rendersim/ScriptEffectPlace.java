package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

/**
 * Where a script put an effect that stands on the ground, as its natives read it back. Measured on 1.29: setting only X
 * or Y (or the position from a location) takes the other coordinates from where the effect was created, not from where
 * it was moved to, and drops it back to its creation height.
 */
public final class ScriptEffectPlace {
	private final float pointX;
	private final float pointY;
	private final float baseZ;
	private float x;
	private float y;
	private float z;

	/** @param baseZ the terrain height under the creation point, not the walkable height it is drawn at */
	public ScriptEffectPlace(final float pointX, final float pointY, final float baseZ) {
		this.pointX = pointX;
		this.pointY = pointY;
		this.baseZ = baseZ;
		this.x = pointX;
		this.y = pointY;
		this.z = baseZ;
	}

	/** For the render side, which moves its own when the frame of the move is played. */
	public ScriptEffectPlace copy() {
		final ScriptEffectPlace copy = new ScriptEffectPlace(this.pointX, this.pointY, this.baseZ);
		copy.x = this.x;
		copy.y = this.y;
		copy.z = this.z;
		return copy;
	}

	public float getPointX() {
		return this.pointX;
	}

	public float getPointY() {
		return this.pointY;
	}

	/** The coordinates the script gave; null for one it did not. */
	public void move(final Float x, final Float y, final Float z) {
		final boolean keepCurrent = (z != null) && (x == null) && (y == null);
		this.x = x != null ? x : keepCurrent ? this.x : this.pointX;
		this.y = y != null ? y : keepCurrent ? this.y : this.pointY;
		this.z = z != null ? z : this.baseZ;
	}

	public float getX() {
		return this.x;
	}

	public float getY() {
		return this.y;
	}

	public float getZ() {
		return this.z;
	}
}
