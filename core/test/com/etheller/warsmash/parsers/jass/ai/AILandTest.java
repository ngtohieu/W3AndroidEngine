package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.io.IOException;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;

class AILandTest {
	private static final int SIZE = 80;

	private static void step(final AILand land, final int cells) {
		TestObjects.call(land, "step", new Class<?>[] { int.class }, cells);
	}

	@Test
	void aSaveKeepsAHalfDoneLandMapOfTerrainThatHasChangedSince() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = SIZE;
		wpm.getSize()[1] = SIZE;
		final short[] pathing = new short[SIZE * SIZE];
		final Random random = new Random(3);
		for (int i = 0; i < pathing.length; i++) {
			pathing[i] = (short) (random.nextInt(3) == 0 ? 0 : PathingFlags.UNSWIMABLE);
		}
		wpm.setPathing(pathing);
		final PathingGrid grid = new PathingGrid(wpm, new float[] { 0, 0 });
		for (int cells = 1; cells < (SIZE * SIZE * 2); cells += 777) {
			final AILand whole = new AILand(grid);
			final AILand saved = new AILand(grid);
			step(whole, cells);
			step(saved, cells);
			saved.beginSave();
			TestObjects.set(saved, "masses", null);
			TestObjects.set(saved, "queue", null);
			saved.finishLoad();
			assertArrayEquals((int[]) TestObjects.get(whole, "masses"), (int[]) TestObjects.get(saved, "masses"));
			step(whole, 500);
			step(saved, 500);
			assertArrayEquals((int[]) TestObjects.get(whole, "masses"), (int[]) TestObjects.get(saved, "masses"),
					"after " + cells);
		}
	}
}
