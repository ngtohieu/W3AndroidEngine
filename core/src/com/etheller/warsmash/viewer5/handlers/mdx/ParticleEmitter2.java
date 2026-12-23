package com.etheller.warsmash.viewer5.handlers.mdx;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.util.WarsmashConstants;

public class ParticleEmitter2 extends MdxEmitter<MdxComplexInstance, ParticleEmitter2Object, Particle2> {
	private static final float[] emissionRateHeap = new float[1];
	private static final float MAX_FRAME_SECONDS = 0.5f;

	protected final MdxNode node;
	private int lastEmissionKey;
	private BirthSource birthSource;

	public ParticleEmitter2(final MdxComplexInstance instance, final ParticleEmitter2Object emitterObject) {
		super(instance, emitterObject);

		this.node = instance.nodes[emitterObject.index];
		this.lastEmissionKey = -1;
	}

	/** Puts an emitter without living particles back as it was made, but for the particles it has made already. */
	void renew() {
		this.instance = null;
		this.currentEmission = 0;
		this.lastEmissionKey = -1;
		this.birthSource = null;
		for (int i = 0, n = this.objects.size(); i < n; i++) {
			this.objects.get(i).renew();
		}
	}

	/** Decides the births of a frame, and where each is, in place of the model's emission rate and place. */
	public interface BirthSource {
		int births(float dt);

		/** The middle of the area the next particle is born in, in the world. */
		void place(Vector3 out);
	}

	public void setBirthSource(final BirthSource birthSource) {
		this.birthSource = birthSource;
	}

	BirthSource getBirthSource() {
		return this.birthSource;
	}

	/** Measured: the births and the movement of these particles count a frame for 0 to half a second. */
	static float frameSeconds(final float dt) {
		return Math.min(Math.max(dt, 0), MAX_FRAME_SECONDS);
	}

	@Override
	protected void updateEmission(final float frameTime) {
		final float dt = frameSeconds(frameTime);
		final MdxComplexInstance instance = this.instance;

		if (instance.allowParticleSpawn) {
			if (this.birthSource != null) {
				this.currentEmission += this.birthSource.births(dt);
				return;
			}
			final ParticleEmitter2Object emitterObject = this.emitterObject;
			final int keyframe = emitterObject.getEmissionRate(emissionRateHeap, instance.sequence, instance.frame,
					instance.counter);

			if (emitterObject.squirt != 0) {
				if (keyframe != this.lastEmissionKey) {
					this.currentEmission += emissionRateHeap[0];
				}

				this.lastEmissionKey = keyframe;
			}
			else {
				this.currentEmission += emissionRateHeap[0] * dt * WarsmashConstants.MODEL_DETAIL_PARTICLE_FACTOR;
			}
		}
	}

	@Override
	protected void emit() {
		emitObject(this.emitterObject.headOrTail.ordinal());
	}

	@Override
	protected Particle2 createObject() {
		return new Particle2(this);
	}

}
