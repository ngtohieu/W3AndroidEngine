package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;

/** A particle emitter that squirts gives its whole rate at once, when the rate rises above zero. */
class SquirtEmissionTest {
	private static final class Rates extends ParticleEmitter2Object {
		private float[] rates;
		private int key;

		private Rates() {
			super(null, null, 0);
		}

		@Override
		public int getEmissionRate(final float[] out, final int sequence, final int frame, final int counter) {
			out[0] = this.rates[this.key];
			return this.key;
		}
	}

	private static final class Waiting extends ParticleEmitter2 {
		private Waiting(final MdxComplexInstance instance, final ParticleEmitter2Object emitterObject) {
			super(instance, emitterObject);
		}

		float births() {
			return this.currentEmission;
		}
	}

	private static float births(final float... rates) {
		final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
		instance.sequence = -1;
		instance.nodes = new MdxNode[1];
		instance.allowParticleSpawn = true;
		final Rates emitterObject = TestObjects.allocate(Rates.class);
		TestObjects.set(emitterObject, "squirt", 1L);
		TestObjects.set(emitterObject, "steppedSquirt", true);
		emitterObject.rates = rates;
		final Waiting emitter = new Waiting(instance, emitterObject);
		for (int i = 0; i < rates.length; i++) {
			emitterObject.key = i;
			emitter.updateEmission(0.1f);
		}
		return emitter.births();
	}

	@Test
	void aNegativeRateTakesNothingFromTheNextSquirt() {
		assertEquals(35, births(-25, -25, 35, -25));
	}

	@Test
	void aLaterKeyOfARateThatStaysAboveZeroSquirtsNothing() {
		assertEquals(10, births(0, 10, 35, 0));
		assertEquals(40, births(0, 20, 0, 20));
	}

	@Test
	void theVisibilityTrackDoesNotHoldASquirtBack() {
		final Rates emitterObject = TestObjects.allocate(Rates.class);
		TestObjects.set(emitterObject, "steppedSquirt", true);
		final float[] visibility = new float[1];
		emitterObject.getVisibility(visibility, 0, 0, 0);
		assertEquals(1, visibility[0]);
	}
}
