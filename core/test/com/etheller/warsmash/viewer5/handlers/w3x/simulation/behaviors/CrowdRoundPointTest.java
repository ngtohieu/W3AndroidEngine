package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.WalkingWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;

/** Sixty units that are all sent to the same point, which the first of them takes. */
class CrowdRoundPointTest {
	private static final int CELLS = 192;
	private static final float X = 4000f;
	private static final float Y = 3000f;

	/** The seconds until the last one stops. */
	private static float walk(final short[] ground, final float startX, final float startY) throws IOException {
		final WalkingWorld world = new WalkingWorld(CELLS, ground);
		final List<CUnit> units = new ArrayList<>();
		for (int i = 0; i < 60; i++) {
			units.add(world.unit(startX + ((i % 8) * 70f), startY + ((i / 8) * 70f), 0f, 270, 31f, 0.6f, 1.05f));
		}
		for (final CUnit unit : units) {
			world.order(unit, new AbilityPointTarget(X, Y));
		}
		int steps = 1;
		while (world.step() > 0) {
			steps++;
			assertTrue(steps < 2000, "units still walk after " + steps + " steps");
		}
		for (final CUnit unit : units) {
			assertTrue(unit.distance(X, Y) < 900, "stopped " + unit.distance(X, Y) + " from the point");
		}
		return steps * WarsmashConstants.SIMULATION_STEP_TIME;
	}

	@Test
	void theLastOnesDoNotRunRoundTheOthers() throws IOException {
		final float last = walk(new short[CELLS * CELLS], 300f, Y - 560f);
		assertTrue(last < 40, "the last one stopped after " + last + " s");
	}

	/** One walk more or less round the others is chance, so several are taken together. */
	@Test
	void neitherDoTheyInACorner() throws IOException {
		final short[] ground = new short[CELLS * CELLS];
		for (int row = 0; row < CELLS; row++) {
			for (int column = 0; column < CELLS; column++) {
				if (((row >= 98) && (row < 104)) || ((column >= 130) && (column < 136))) {
					ground[(row * CELLS) + column] = (short) 0x000A;
				}
			}
		}
		float last = 0;
		for (int i = 0; i < 6; i++) {
			last += walk(ground, 300f + (i * 13f), Y - 560f - (i * 7f)) / 6;
		}
		assertTrue(last < 43, "the last ones stopped after " + last + " s");
	}
}
