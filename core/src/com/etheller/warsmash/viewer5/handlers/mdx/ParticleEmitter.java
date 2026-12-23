package com.etheller.warsmash.viewer5.handlers.mdx;

public class ParticleEmitter extends MdxEmitter<MdxComplexInstance, ParticleEmitterObject, Particle> {

	private static final int MAX_MODELS = 1 << 12;
	private static final float[] emissionRateHeap = new float[1];

	public ParticleEmitter(final MdxComplexInstance instance, final ParticleEmitterObject emitterObject) {
		super(instance, emitterObject);
	}

	@Override
	protected void updateEmission(final float dt) {
		final MdxComplexInstance instance = this.instance;

		if (instance.allowParticleSpawn && !instance.emitted) {
			final ParticleEmitterObject emitterObject = this.emitterObject;

			emitterObject.getEmissionRate(emissionRateHeap, instance.sequence, instance.frame, instance.counter);

			this.currentEmission += emissionRateHeap[0] * ParticleEmitter2.frameSeconds(dt);
		}
	}

	@Override
	public void kill(final Particle object) {
		super.kill(object);
		object.onRemove();
	}

	/** Each particle is an instance of a model of its own, which takes far more than one of the other emitters. */
	@Override
	protected int maxObjects() {
		return MAX_MODELS;
	}

	@Override
	protected void emit() {
		emitObject(0);
	}

	@Override
	protected Particle createObject() {
		return new Particle(this);
	}

	public void onRemove() {
		for (final Particle particle : this.objects) {
			particle.onRemove();
		}
	}

}
