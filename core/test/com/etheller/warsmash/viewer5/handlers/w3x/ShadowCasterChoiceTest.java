package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.AllocatedBytes;

/** Which scenery's shadows fall on nothing but other scenery. */
class ShadowCasterChoiceTest {
	private final ShadowCasterChoice choice = new ShadowCasterChoice();

	private boolean covered(final float... places) {
		this.choice.clear();
		for (final float x : places) {
			this.choice.add(x, 0, 200, 64);
		}
		this.choice.arrange();
		return this.choice.isCovered(0, 1, 0);
	}

	@Test
	void aShadowIsCoveredWhenItsMiddleAndItsEndLieUnderOthers() {
		// the shadow of the first ends at 200, its middle is 100
		assertTrue(covered(0, 100, 200));
		assertTrue(covered(0, 150));
		assertTrue(covered(0, 40, 260));
		assertFalse(covered(0));
		assertFalse(covered(0, 100));
		assertFalse(covered(0, 200));
		assertFalse(covered(0, 30, 200));
		assertFalse(covered(0, -100, -200));
	}

	@Test
	void theGridFindsWhatAllPairsFind() {
		final Random random = new Random(5);
		int covered = 0;
		for (int round = 0; round < 40; round++) {
			final int count = 1 + random.nextInt(600);
			final float spread = 200 + (random.nextFloat() * 6000);
			final float shadowX = (random.nextFloat() * 4) - 2;
			final float shadowY = (random.nextFloat() * 4) - 2;
			final float[][] trees = new float[count][];
			this.choice.clear();
			for (int i = 0; i < count; i++) {
				trees[i] = new float[] { (random.nextFloat() - 0.5f) * spread, (random.nextFloat() - 0.5f) * spread,
						100 + (random.nextFloat() * 300), random.nextInt(9) == 0 ? 0 : 20 + (random.nextFloat() * 100) };
				this.choice.add(trees[i][0], trees[i][1], trees[i][2], trees[i][3]);
			}
			this.choice.arrange();
			for (int i = 0; i < count; i++) {
				final boolean expected = under(trees, i, shadowX, shadowY, 1) && under(trees, i, shadowX, shadowY, 0.5f);
				assertEquals(expected, this.choice.isCovered(i, shadowX, shadowY));
				covered += expected ? 1 : 0;
			}
		}
		assertTrue(covered > 1000);
	}

	private static boolean under(final float[][] trees, final int self, final float shadowX, final float shadowY,
			final float part) {
		final float x = trees[self][0] + (shadowX * trees[self][2] * part);
		final float y = trees[self][1] + (shadowY * trees[self][2] * part);
		for (int i = 0; i < trees.length; i++) {
			final float dx = trees[i][0] - x;
			final float dy = trees[i][1] - y;
			if ((i != self) && (((dx * dx) + (dy * dy)) <= (trees[i][3] * trees[i][3]))) {
				return true;
			}
		}
		return false;
	}

	@Test
	void theChoiceAllocatesNothing() {
		assertEquals(0, AllocatedBytes.perRun(() -> {
			this.choice.clear();
			for (int i = 0; i < 2000; i++) {
				this.choice.add((i * 37) % 6000, (i * 53) % 6100, 200, 64);
			}
			this.choice.arrange();
			for (int i = 0; i < 2000; i++) {
				this.choice.isCovered(i, 1, 0.5f);
			}
		}));
	}
}
