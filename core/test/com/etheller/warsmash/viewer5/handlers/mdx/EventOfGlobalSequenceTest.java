package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;

/** An event on a global sequence happens at its key, and not once more where the sequence starts over. */
class EventOfGlobalSequenceTest {
	private static final class Counted extends EventObjectSndEmitter {
		private int laid;

		private Counted(final MdxComplexInstance instance, final EventObjectEmitterObject object) {
			super(instance, object);
		}

		@Override
		protected void emit() {
			this.laid++;
			this.currentEmission--;
		}
	}

	@Test
	void itHappensOnceInEachRound() {
		final EventObjectEmitterObject object = TestObjects.allocate(EventObjectEmitterObject.class);
		TestObjects.set(object, "ok", true);
		TestObjects.set(object, "globalSequence", 1000L);
		TestObjects.set(object, "keyFrames", new long[] { 300 });
		final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
		instance.allowParticleSpawn = true;
		final Counted emitter = new Counted(instance, object);
		for (int i = 0; i < 500; i++) {
			instance.counter = i * 10;
			emitter.update(0.01f, true);
		}
		assertEquals(5, emitter.laid);
	}
}
