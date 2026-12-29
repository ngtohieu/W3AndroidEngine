package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

public class RenderShadowType {
	private final String texture;
	private final float x;
	private final float y;
	private final float width;
	private final float height;

	private final boolean onWater;

	public RenderShadowType(String texture, float x, float y, float width, float height) {
		this(texture, x, y, width, height, false);
	}

	public RenderShadowType(String texture, float x, float y, float width, float height, boolean onWater) {
		this.onWater = onWater;
		this.texture = texture;
		this.x = x;
		this.y = y;
		this.width = width;
		this.height = height;
	}

	/** Whether the shadow lies on the water's surface where there is water, and not on the ground below it. */
	public boolean isOnWater() {
		return this.onWater;
	}

	public String getTexture() {
		return this.texture;
	}

	public float getX() {
		return this.x;
	}

	public float getY() {
		return this.y;
	}

	public float getWidth() {
		return this.width;
	}

	public float getHeight() {
		return this.height;
	}
}
