package com.etheller.warsmash.viewer5.handlers.mdx;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.util.WarsmashConstants;

public class ParticleEmitter2 extends MdxEmitter<MdxComplexInstance, ParticleEmitter2Object, Particle2> {
	private static final float[] emissionRateHeap = new float[1];
	private static final float MAX_FRAME_SECONDS = 0.5f;

	protected final MdxNode node;
	private int lastEmissionKey;
	private float lastSquirtRate;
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
		this.lastSquirtRate = 0;
		this.birthSource = null;
		for (int i = 0, n = this.objects.size(); i < n; i++) {
			this.objects.get(i).renew();
		}
	}

	/** How many values {@link #keepEmission} writes. */
	static final int EMISSION_VALUES = 3;

	/** Writes where the emission is, for the emitter that goes on in its place. */
	void keepEmission(final float[] values, final int offset) {
		values[offset] = this.currentEmission;
		values[offset + 1] = this.lastEmissionKey;
		values[offset + 2] = this.lastSquirtRate;
	}

	void resumeEmission(final float[] values, final int offset) {
		this.currentEmission = values[offset];
		this.lastEmissionKey = (int) values[offset + 1];
		this.lastSquirtRate = values[offset + 2];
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

			if (emitterObject.steppedSquirt) {
				// Measured on 1.29: all at once when the rate rises above zero, not again at later keys while it stays
				// there; a negative rate counts as zero.
				if ((emissionRateHeap[0] > 0) && (this.lastSquirtRate <= 0)) {
					this.currentEmission += emissionRateHeap[0];
				}

				this.lastSquirtRate = emissionRateHeap[0];
			}
			else if (emitterObject.squirt != 0) {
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
