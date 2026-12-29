package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.WalkingWorld;

/** When a unit that follows another one searches its way anew: the target is moved by hand between the game steps. */
class CBehaviorMoveChaseTest {
	private static final int CELLS = 128;
	/** The middle of a square of 64 units behind the wall. */
	private static final float TARGET_X = (22 * 64f) + 32f;
	private static final float TARGET_Y = (16 * 64f) + 32f;

	private WalkingWorld world;
	private CUnit chaser;
	private CUnit target;

	/** A wall between the two, so that the way goes round its end over several points. */
	@BeforeEach
	void chaseRoundAWall() throws IOException {
		final short[] pathing = new short[CELLS * CELLS];
		for (int row = 10; row < 80; row++) {
			pathing[(row * CELLS) + 40] = (short) 0x000A;
		}
		this.world = new WalkingWorld(CELLS, pathing);
		this.chaser = this.world.unit(1230f, TARGET_Y, 90f, 200, 16f, 0.5f, 1.05f);
		this.target = this.world.unit(TARGET_X, TARGET_Y, 0f, 0, 16f, 0.5f, 1.05f);
		this.world.order(this.chaser, this.target);
		steps(4);
		assertEquals(1, this.world.searches());
	}

	/** A few cells in the way of a target close by. */
	private void chaseRoundAPost() throws IOException {
		final short[] pathing = new short[CELLS * CELLS];
		for (int row = 32; row < 34; row++) {
			pathing[(row * CELLS) + 40] = (short) 0x000A;
		}
		this.world = new WalkingWorld(CELLS, pathing);
		this.chaser = this.world.unit(1230f, TARGET_Y, 90f, 200, 16f, 0.5f, 1.05f);
		this.target = this.world.unit(TARGET_X, TARGET_Y, 0f, 0, 16f, 0.5f, 1.05f);
		this.world.order(this.chaser, this.target);
		steps(1);
		assertEquals(1, this.world.searches());
	}

	private void steps(final int steps) {
		for (int i = 0; i < steps; i++) {
			this.world.step();
		}
	}

	private void moveTarget(final float x) {
		TestObjects.set(this.target, "x", x);
	}

	@Test
	void noSearchWhileTheTargetStaysInItsSquare() {
		for (int i = 0; i < 40; i++) {
			moveTarget(TARGET_X + ((i % 2) == 0 ? 31f : -31f));
			steps(1);
		}
		assertEquals(1, this.world.searches());
	}

	@Test
	void aTargetInAnotherSquareIsSearchedForOnceThreeTenthsOfASecondHavePassed() {
		// the first search was asked for in step 0; the next may come in step 6
		moveTarget(TARGET_X + 64f);
		steps(2);
		assertEquals(1, this.world.searches());
		steps(1);
		assertEquals(2, this.world.searches());
		steps(20);
		assertEquals(2, this.world.searches());
	}

	@Test
	void afterACheapSearchATargetInAnotherSquareIsSearchedForAtOnce() throws IOException {
		chaseRoundAPost();
		moveTarget(TARGET_X + 64f);
		steps(1);
		assertEquals(2, this.world.searches());
		steps(4);
		assertEquals(2, this.world.searches());
	}

	@Test
	void aTargetThatCrossesSquareAfterSquareIsSearchedForEveryThreeTenthsOfASecond() {
		steps(2);
		for (int i = 0; i < 24; i++) {
			moveTarget(TARGET_X + ((i % 8) * 64f));
			steps(1);
		}
		// steps 6 to 29
		assertEquals(5, this.world.searches());
	}
}
