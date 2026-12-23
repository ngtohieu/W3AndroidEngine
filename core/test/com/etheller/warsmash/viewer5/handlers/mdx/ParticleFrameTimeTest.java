package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.WarsmashConstants;

/** A frame counts for at most half a second in the births and the movement of a model's particles, and never back. */
class ParticleFrameTimeTest {
	private static final float RATE = 10;

	private static final class CountingEmitter extends ParticleEmitter2 {
		private int births;

		CountingEmitter(final MdxComplexInstance instance, final ParticleEmitter2Object emitterObject) {
			super(instance, emitterObject);
		}

		float waiting() {
			return this.currentEmission;
		}

		@Override
		protected void emit() {
			this.births++;
			this.currentEmission--;
		}
	}

	private static CountingEmitter emitter() {
		final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
		instance.sequence = -1;
		instance.nodes = new MdxNode[1];
		instance.allowParticleSpawn = true;
		final ParticleEmitter2Object emitterObject = TestObjects.allocate(ParticleEmitter2Object.class);
		TestObjects.set(emitterObject, "emissionRate", RATE);
		return new CountingEmitter(instance, emitterObject);
	}

	private static float emission(final float dt) {
		final CountingEmitter emitter = emitter();
		emitter.updateEmission(dt);
		return emitter.waiting();
	}

	@Test
	void aLongFrameGivesTheBirthsOfHalfASecond() {
		final float most = RATE * 0.5f * WarsmashConstants.MODEL_DETAIL_PARTICLE_FACTOR;
		assertEquals(most, emission(0.5f), 0.0001f);
		assertEquals(most, emission(5), 0.0001f);
		assertEquals(most / 5, emission(0.1f), 0.0001f);
		assertEquals(0, emission(-1));
	}

	private static final class ModelEmitter extends ParticleEmitter {
		private int births;

		ModelEmitter(final MdxComplexInstance instance, final ParticleEmitterObject emitterObject) {
			super(instance, emitterObject);
		}

		@Override
		protected void emit() {
			this.births++;
			this.currentEmission--;
		}
	}

	private static int modelBirths(final int frames, final float dt) {
		final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
		instance.sequence = -1;
		instance.allowParticleSpawn = true;
		final ParticleEmitterObject emitterObject = TestObjects.allocate(ParticleEmitterObject.class);
		TestObjects.set(emitterObject, "emissionRate", RATE);
		emitterObject.internalModel = TestObjects.allocate(MdxModel.class);
		emitterObject.internalModel.ok = true;
		final ModelEmitter emitter = new ModelEmitter(instance, emitterObject);
		for (int i = 0; i < frames; i++) {
			emitter.update(dt, true);
		}
		return emitter.births;
	}

	@Test
	void anEmitterOfModelsCountsALongFrameForHalfASecondToo() {
		assertEquals(5, modelBirths(1, 0.5f));
		assertEquals(5, modelBirths(1, 5));
		assertEquals(0, modelBirths(1, -1));
		assertEquals(100, modelBirths(640, 1 / 64f), 1);
	}

	@Test
	void theFractionOfAParticleIsCarriedToTheNextFrame() {
		final CountingEmitter emitter = emitter();
		for (int i = 0; i < 1000; i++) {
			emitter.updateEmission(0.01f);
			while (emitter.waiting() >= 1) {
				emitter.emit();
			}
		}
		assertEquals(RATE * 10 * WarsmashConstants.MODEL_DETAIL_PARTICLE_FACTOR, emitter.births, 1.01f);
	}

	@Test
	void aBirthSourceIsGivenTheSameTime() {
		final CountingEmitter emitter = emitter();
		final float[] seconds = new float[1];
		emitter.setBirthSource(new ParticleEmitter2.BirthSource() {
			@Override
			public int births(final float dt) {
				seconds[0] = dt;
				return 0;
			}

			@Override
			public void place(final Vector3 out) {
			}
		});
		emitter.updateEmission(5);
		assertEquals(0.5f, seconds[0]);
	}

	private static Particle2 moved(final float dt) {
		final Particle2 particle = new Particle2(null);
		particle.health = 3;
		particle.velocity.set(100, -20, 10);
		TestObjects.set(particle, "gravity", 4f);
		particle.update(dt);
		return particle;
	}

	@Test
	void aLongFrameMovesAParticleByHalfASecond() {
		assertEquals(new Vector3(50, -10, 4), moved(0.5f).location);
		assertEquals(new Vector3(50, -10, 4), moved(2).location);
		assertEquals(2.5f, moved(2).health);
		assertEquals(new Vector3(), moved(-1).location);
		assertEquals(3, moved(-1).health);
	}
}
