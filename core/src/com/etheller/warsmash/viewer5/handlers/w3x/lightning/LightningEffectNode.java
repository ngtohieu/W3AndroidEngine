package com.etheller.warsmash.viewer5.handlers.w3x.lightning;

import java.util.Random;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.viewer5.*;

public class LightningEffectNode extends BatchedInstance {
	protected LightningEffectNode friend;
	protected boolean showing;
	protected boolean source;
	protected float textureAnimationPosition;
	/** The time of the frame not yet drawn. */
	private float frameTime;
	/** How far each inner point of the bolt is off the straight line, three values a point, null before the first draw. */
	private float[] jitter;
	private int jitterPoints;
	private final float[] jitterEnds = new float[6];
	private Random random;
	protected float[] color;
	protected float lifeSpanRemaining;

	public LightningEffectNode(LightningEffectModel model) {
		super(model);
		this.color = new float[4];
	}

	public void setFriend(LightningEffectNode friend) {
		this.friend = friend;
	}

	public boolean isShowing() {
		return showing;
	}

	public void setShowing(boolean showing) {
		this.showing = showing;
	}

	public boolean isSource() {
		return source;
	}

	public LightningEffectNode getSource() {
		if (!this.source) {
			return friend;
		}
		return this;
	}

	public void setSource(boolean source) {
		this.source = source;
	}

	public void setColor(Color color) {
		this.color[0] = color.r;
		this.color[1] = color.g;
		this.color[2] = color.b;
		this.color[3] = color.a;
	}

	public void setColor(float r, float g, float b, float a) {
		this.color[0] = r;
		this.color[1] = g;
		this.color[2] = b;
		this.color[3] = a;
	}

	/**
	 * An end that is out of the camera's view is never updated by the scene, so its world position would stay where
	 * it was last drawn (the map origin for a lightning made out of view) while the other end is drawn.
	 */
	public void refreshWorldLocation() {
		refresh(this);
	}

	private static boolean refresh(final ModelInstance instance) {
		boolean parentChanged = false;
		if (instance.parent instanceof ModelInstance) {
			parentChanged = refresh((ModelInstance) instance.parent);
		}
		if (instance.dirty || parentChanged) {
			instance.dirty = true;
			instance.recalculateTransformation();
			return true;
		}
		return false;
	}

	@Override
	public void updateAnimations(float dt) {
		if (this.showing && !this.friend.showing && this.friend.source) {
			this.friend.updateAnimations(dt);
		}
		else {
			// both ends come here in a frame, so the time is kept and not added up
			this.frameTime = dt;
		}
	}

	/** The bolt of a graphics package only slides its texture, and keeps to the straight line. */
	float[] slideOnly() {
		final float position = (this.textureAnimationPosition
				+ (this.frameTime * ((LightningEffectModel) this.model).getTexCoordScale() * 3.5f)) % 1.0f;
		this.textureAnimationPosition = position < 0 ? position + 1.0f : position;
		this.frameTime = 0;
		return null;
	}

	/**
	 * Makes the bolt's new shape for a frame: the texture slides on and every inner point moves a quarter of the way
	 * to a new random place about the straight line. A bolt that is new or has been moved takes the new places whole.
	 *
	 * @return the offsets of the points from the straight line, three values a point
	 */
	float[] animate(final Vector3 from, final Vector3 to, final int points) {
		final LightningEffectModel model = (LightningEffectModel) this.model;
		final float dt = this.frameTime;
		this.frameTime = 0;
		final float period = model.getTexCoordScale();
		if (period != 0) {
			final float position = (this.textureAnimationPosition + (dt / period)) % 1.0f;
			this.textureAnimationPosition = position < 0 ? position + 1.0f : position;
		}
		final float[] ends = this.jitterEnds;
		final boolean fresh = (this.jitter == null) || (this.jitterPoints != points) || (ends[0] != from.x)
				|| (ends[1] != from.y) || (ends[2] != from.z) || (ends[3] != to.x) || (ends[4] != to.y)
				|| (ends[5] != to.z);
		if (!fresh && (dt <= 0)) {
			return this.jitter;
		}
		if ((this.jitter == null) || (this.jitter.length < (points * 3))) {
			this.jitter = new float[points * 3];
		}
		if (this.random == null) {
			// only for the looks, never the simulation's numbers
			this.random = new Random();
		}
		ends[0] = from.x;
		ends[1] = from.y;
		ends[2] = from.z;
		ends[3] = to.x;
		ends[4] = to.y;
		ends[5] = to.z;
		this.jitterPoints = points;
		final float amplitude = model.getNoiseScale() * from.dst(to);
		final float weight = fresh ? 1 : LightningShape.weight(dt);
		for (int i = 3; i < ((points - 1) * 3); i++) {
			final float target = amplitude * ((this.random.nextFloat() * 2) - 1);
			this.jitter[i] = fresh ? target : this.jitter[i] + ((target - this.jitter[i]) * weight);
		}
		for (int i = 0; i < 3; i++) {
			this.jitter[i] = 0;
			this.jitter[((points - 1) * 3) + i] = 0;
		}
		return this.jitter;
	}

	/** Fades a lightning that has a life span; returns true when the span has run out. */
	public boolean age(final float dt) {
		if (this.lifeSpanRemaining <= 0) {
			return false;
		}
		this.lifeSpanRemaining = Math.max(0, this.lifeSpanRemaining - dt);
		this.color[3] = this.lifeSpanRemaining / ((LightningEffectModel) this.model).getDuration();
		return this.lifeSpanRemaining == 0;
	}

	@Override
	public void clearEmittedObjects() {

	}

	@Override
	protected void updateLights(Scene scene2) {
	}

	@Override
	public void renderOpaque(Matrix4 mvp) {
	}

	@Override
	public void renderTranslucent() {

	}

	@Override
	public void load() {
		final LightningEffectModel model = (LightningEffectModel) this.model;
		System.arraycopy(model.getColor(), 0, color, 0, color.length);
	}

	@Override
	protected RenderBatch getBatch(TextureMapper textureMapper) {
		return new LightningEffectBatch(this.scene, this.model, textureMapper);
	}

	@Override
	public void setReplaceableTexture(int replaceableTextureId, String replaceableTextureFile) {
		throw new UnsupportedOperationException("NOT API");
	}

	@Override
	public void setReplaceableTextureHD(int replaceableTextureId, String replaceableTextureFile) {
		throw new UnsupportedOperationException("NOT API");
	}

	@Override
	protected void removeLights(Scene scene2) {

	}

	public float getLifeSpanRemaining() {
		return this.lifeSpanRemaining;
	}

	public void setLifeSpanRemaining(float duration) {
		this.lifeSpanRemaining = duration;
	}
}
