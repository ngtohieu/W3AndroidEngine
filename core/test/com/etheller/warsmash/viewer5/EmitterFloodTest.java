package com.etheller.warsmash.viewer5;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.Particle2;

/** A damaged model can ask for billions of particles in a frame. */
class EmitterFloodTest {
	private static final class Counting extends Emitter<MdxComplexInstance, Particle2> {
		private final float births;
		private int born;

		Counting(final float births) {
			super(null);
			this.births = births;
		}

		@Override
		protected void updateEmission(final float dt) {
			this.currentEmission += this.births;
		}

		@Override
		protected void emit() {
			this.born++;
			this.alive++;
			this.currentEmission--;
		}

		@Override
		protected Particle2 createObject() {
			return null;
		}
	}

	private static Counting afterFrames(final float births, final int frames) {
		final Counting emitter = new Counting(births);
		assertTimeoutPreemptively(Duration.ofSeconds(20), () -> {
			for (int i = 0; i < frames; i++) {
				emitter.update(0.1f, true);
			}
		});
		return emitter;
	}

	@Test
	void theObjectsOfAnEmitterHaveAnEnd() {
		for (final float births : new float[] { 3e9f, Float.MAX_VALUE, Float.POSITIVE_INFINITY }) {
			assertEquals(Emitter.MAX_OBJECTS, afterFrames(births, 3).alive);
		}
	}

	@Test
	void whatDoesNotFitIsNotBornLater() {
		final Counting emitter = afterFrames(1e9f, 2);
		emitter.alive = 0;
		emitter.born = 0;
		assertEquals(0, emitter.currentEmission);
	}

	@Test
	void anUsualRateIsKept() {
		assertEquals(25, afterFrames(2.5f, 10).born);
		assertTrue(afterFrames(Float.NaN, 3).born == 0);
	}
}
