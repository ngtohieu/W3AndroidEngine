package com.etheller.warsmash.viewer5.handlers.w3x.simulation.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The speed limits of a unit type: 0 leaves them to the game's constants, others are held within 1 and 522. */
class CUnitDataSpeedLimitTest {
	@Test
	void limitsAreHeldWithinTheGames() {
		final int[][] cases = { { 0, 0 }, { -5, 1 }, { 1, 1 }, { 400, 400 }, { 522, 522 }, { 1000, 522 } };
		for (final int[] row : cases) {
			assertEquals(row[1], CUnitData.speedLimit(row[0]), "limit " + row[0]);
		}
	}
}
