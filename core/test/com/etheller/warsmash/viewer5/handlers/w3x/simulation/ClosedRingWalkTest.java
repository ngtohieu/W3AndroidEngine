package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search.TwoStagePathing;

/** Orders to a place inside a closed ring, which no way leads into. */
class ClosedRingWalkTest extends SimulationTestWorld {
	private static final int CELL_Y = 51;
	private static final int STEPS = 1600;

	private CUnit inside;
	private float x;
	private float y;

	/** A ring round a unit, and another unit this far west of it. */
	private CUnit ring(final boolean trees, final boolean twoStage, final int far) throws IOException {
		setUp();
		if (twoStage) {
			TestObjects.set(this.game, "twoStagePathing",
					new TwoStagePathing(this.grid, this.game.getWorldCollision(), PLAYERS));
		}
		final int cellX = (1000 + far) / 32;
		this.x = (cellX * 32) + 16;
		this.y = (CELL_Y * 32) + 16;
		if (trees) {
			trees(cellX - 8, CELL_Y - 8, cellX + 8, CELL_Y - 7);
			trees(cellX - 8, CELL_Y + 7, cellX + 8, CELL_Y + 8);
			trees(cellX - 8, CELL_Y - 8, cellX - 7, CELL_Y + 8);
			trees(cellX + 7, CELL_Y - 8, cellX + 8, CELL_Y + 8);
		}
		else {
			for (int i = -4; i <= 4; i++) {
				for (int k = -4; k <= 4; k++) {
					if (Math.max(Math.abs(i), Math.abs(k)) == 4) {
						create(WISP, OWNER, this.x + (i * 48), this.y + (k * 48));
					}
				}
			}
		}
		this.inside = create(WISP, OWNER, this.x, this.y);
		final CUnit unit = create(WISP, OWNER, this.x - far, this.y);
		run(5);
		return unit;
	}

	private double fromMiddle(final CUnit unit) {
		return StrictMath.hypot(unit.getX() - this.x, unit.getY() - this.y);
	}

	@ParameterizedTest
	@CsvSource({ "true,false,700", "true,false,3000", "false,false,700", "false,false,1500", "true,true,700",
			"true,true,3000", "false,true,700", "false,true,1500" })
	void aPatrolWalksUpToTheRingAndBackAgainAndAgain(final boolean trees, final boolean twoStage, final int far)
			throws IOException {
		final CUnit unit = ring(trees, twoStage, far);
		unit.beginBehavior(this.game, unit.getPatrolBehavior().reset(new AbilityPointTarget(this.x, this.y)));
		int legs = 0;
		for (int step = 0; step < STEPS; step++) {
			run(1);
			final double distance = fromMiddle(unit);
			if (((legs % 2) == 0) ? (distance < 340) : (distance > (far - 40))) {
				legs++;
			}
		}
		final int expected = (int) (((STEPS * 0.05f) * 270) / far) - 2;
		assertTrue(legs >= Math.min(expected, 20), legs + " legs");
	}

	@ParameterizedTest
	@CsvSource({ "true", "false" })
	void aUnitThatFollowsWalksUpToTheRing(final boolean trees) throws IOException {
		final CUnit unit = ring(trees, false, 1500);
		unit.beginBehavior(this.game, unit.getFollowBehavior().reset(this.game, OrderIds.smart, this.inside));
		run(400);
		assertTrue(fromMiddle(unit) < 340, describe(unit));
	}

	/** It would otherwise turn from one point to the other in every step. */
	@ParameterizedTest
	@CsvSource({ "true", "false" })
	void aPatrolShutInItselfDoesNotSearchInEveryStep(final boolean trees) throws IOException {
		ring(trees, false, 1500);
		final int searches = searches();
		this.inside.beginBehavior(this.game,
				this.inside.getPatrolBehavior().reset(new AbilityPointTarget(this.x + 1500, this.y)));
		run(400);
		assertTrue(fromMiddle(this.inside) < 240, describe(this.inside));
		assertTrue((searches() - searches) < 80, (searches() - searches) + " searches");
	}

	private int searches() {
		return this.game.getPathfindingProcessors()[OWNER] == null ? 0
				: this.game.getPathfindingProcessors()[OWNER].getPathfindJobId();
	}
}
