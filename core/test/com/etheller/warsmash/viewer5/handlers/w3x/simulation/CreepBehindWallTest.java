package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;

/** A creep that sees an enemy with a closed wall round it. */
class CreepBehindWallTest {
	private static final int HOSTILE = 12;
	private static final float HOME = 3000;

	private final StepBenchWorld world = new StepBenchWorld();
	private final CUnit creep;
	private final CUnit enemy;

	CreepBehindWallTest() throws IOException {
		wall(3200, 2816, 3264, 3200, true);
		wall(3520, 2816, 3584, 3200, true);
		wall(3264, 2816, 3520, 2880, true);
		wall(3264, 3136, 3520, 3200, true);
		this.creep = this.world.unit(StepBenchWorld.GUARD, HOSTILE, HOME, HOME);
		this.enemy = this.world.unit(StepBenchWorld.RUNNER, 0, HOME + 400, HOME);
	}

	private void wall(final float fromX, final float fromY, final float toX, final float toY, final boolean closed) {
		for (float x = fromX + 16; x < toX; x += 32) {
			for (float y = fromY + 16; y < toY; y += 32) {
				this.world.game.getPathingGrid().setTerrainFlag(x, y, PathingGrid.PathingFlags.UNWALKABLE, closed);
			}
		}
	}

	private void run(final float seconds) {
		for (int i = 0; i < (seconds * 20); i++) {
			this.world.game.update();
		}
	}

	private boolean isBesideWall() {
		return (this.creep.getX() >= (3200 - 48)) && (this.creep.getX() <= (3584 + 48))
				&& (this.creep.getY() >= (2816 - 48)) && (this.creep.getY() <= (3200 + 48));
	}

	@Test
	void theCreepStandsAtTheWall() {
		run(5);
		final float x = this.creep.getX();
		final float y = this.creep.getY();
		assertTrue(isBesideWall(), x + " " + y);
		for (int i = 0; i < (60 * 20); i++) {
			this.world.game.update();
			assertEquals(x, this.creep.getX(), 0f, "step " + i);
			assertEquals(y, this.creep.getY(), 0f, "step " + i);
		}
	}

	@Test
	void itGoesForTheEnemyWhenTheWallOpens() {
		run(8.3f);
		final double before = this.creep.distance(this.enemy);
		wall(3200, 2944, 3264, 3072, false);
		int steps = 0;
		while (!((this.creep.distance(this.enemy) != before))) {
			this.world.game.update();
			assertTrue(++steps <= 18, "still at the wall");
		}
		run(4);
		assertTrue(this.creep.getCurrentBehavior() instanceof CBehaviorAttack);
		assertTrue(this.enemy.getLife() < this.enemy.getMaximumLife());
	}

	@Test
	void itGoesHomeWhenTheEnemyIsGone() {
		run(5);
		this.world.game.removeUnit(this.enemy);
		run(4);
		assertEquals(0, this.creep.distance(HOME, HOME), CUnit.GUARD_LOST_STOP + 1);
	}

	@Test
	void itDoesNotFallAsleepThere() {
		run(5);
		this.creep.setCanSleep(true);
		this.world.game.setGameTimeOfDay(23);
		run(20);
		assertTrue(isBesideWall());
		assertNull(this.creep.acquisition.naturalSleep);
	}
}
