package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.WalkingWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathPoint;

/**
 * What a unit decides at each of its ticks of 0.03 s, seen after each game step of 0.05 s. The ticks fall 0.03 s into
 * the first step, 0.01 and 0.04 s into the second and 0.02 s into the third.
 */
class CBehaviorMoveStepTest {
	private static final float START = 1024f;
	private static final int SPEED = 300;
	private static final float CLOSE = 0.02f;

	private WalkingWorld world;

	@BeforeEach
	void openGround() throws IOException {
		this.world = new WalkingWorld(96, new short[96 * 96]);
	}

	private CUnit unit(final int speed, final float turnRate, final float propWindow) {
		return this.world.unit(START, START, 0f, speed, 16f, turnRate, propWindow);
	}

	private void orderAt(final CUnit unit, final double angle, final float distance) {
		this.world.order(unit, new AbilityPointTarget(START + (float) (StrictMath.cos(angle) * distance),
				START + (float) (StrictMath.sin(angle) * distance)));
	}

	private static double walked(final CUnit unit) {
		return StrictMath.hypot(unit.getX() - START, unit.getY() - START);
	}

	@Test
	void aUnitWalksFromTheTickAfterTheOneThatTurnsItIntoItsWindow() {
		final CUnit unit = unit(SPEED, 0.5f, 0.6f);
		orderAt(unit, 1.0, 1000f);
		this.world.step();
		assertEquals(Math.toDegrees(0.5), unit.getFacing(), 0.01);
		assertEquals(0, walked(unit));
		this.world.step();
		assertEquals(Math.toDegrees(1.0), unit.getFacing(), 0.01);
		assertEquals(SPEED * 0.04, walked(unit), CLOSE);
		this.world.step();
		assertEquals(SPEED * 0.09, walked(unit), CLOSE);
	}

	@Test
	void aUnitThatStillTurnsWalksAlongItsNewHeading() {
		final CUnit unit = unit(SPEED, 0.3f, 1.05f);
		orderAt(unit, 1.0, 1000f);
		this.world.step();
		assertEquals(Math.toDegrees(0.3), unit.getFacing(), 0.01);
		assertEquals(StrictMath.cos(0.3) * SPEED * 0.02, unit.getX() - START, CLOSE);
		assertEquals(StrictMath.sin(0.3) * SPEED * 0.02, unit.getY() - START, CLOSE);
	}

	@Test
	void aUnitNearItsPointTurnsToItBeforeTheMoveEnds() {
		final CUnit unit = unit(SPEED, 0.5f, 1.05f);
		orderAt(unit, 1.6, 12f);
		this.world.step();
		assertTrue(this.world.isWalking(unit));
		// turned by 0.5 at 0.03 and 0.06, by the rest within 0.2 of the point at 0.09, seen at 0.12
		this.world.step();
		assertTrue(this.world.isWalking(unit));
		this.world.step();
		assertFalse(this.world.isWalking(unit));
		assertEquals(0, walked(unit));
	}

	@Test
	void aNewSpeedIsTakenUpAtTheNextTick() {
		final CUnit unit = unit(SPEED, 0.5f, 1.05f);
		orderAt(unit, 0, 1000f);
		this.world.step();
		assertEquals(SPEED * 0.02, walked(unit), CLOSE);
		unit.setSpeed(100);
		this.world.step();
		assertEquals((SPEED * 0.03) + (100 * 0.04), walked(unit), CLOSE);
	}

	@Test
	void noUnitWalksFurtherInATickThanAMoveEndsBeforeItsPoint() {
		final CUnit unit = this.world.unit(START, START, 0f, 522, 16f, 0.5f, 1.05f);
		TestObjects.set(unit, "finalSpeed", 900);
		orderAt(unit, 0, 1000f);
		for (int i = 0; i < 3; i++) {
			this.world.step();
		}
		assertEquals((15.68 / 0.03) * 0.12, walked(unit), CLOSE);
	}

	@Test
	void anOrderPastTheEdgeEndsInsideTheMap() {
		final CUnit unit = unit(SPEED, 3f, 3.2f);
		this.world.order(unit, new AbilityPointTarget(5000f, START));
		for (int i = 0; (i < 600) && this.world.isWalking(unit); i++) {
			this.world.step();
		}
		assertFalse(this.world.isWalking(unit));
		assertEquals((96 * 32) - 128, unit.getX(), 16f);
	}

	@Test
	void turnRateIsPerTick() {
		assertEquals(Math.toDegrees(0.3) * (0.05 / 0.03), CBehaviorMove.getTurnStep(unit(SPEED, 0.3f, 1.05f)), 0.001);
	}

	@Test
	void aUnitGivenAnotherOrderStartsAnewAtTheNextTick() {
		final CUnit unit = unit(SPEED, 0.5f, 0.6f);
		orderAt(unit, 0, 1000f);
		this.world.step();
		this.world.step();
		final float x = unit.getX();
		orderAt(unit, Math.PI, 1000f);
		this.world.step();
		assertEquals(x, unit.getX());
	}

	@Test
	void aUnitWalksRoundAWallWithoutFurtherSearches() throws IOException {
		final short[] pathing = new short[96 * 96];
		for (int row = 20; row < 60; row++) {
			pathing[(row * 96) + 45] = (short) 0x000A;
		}
		this.world = new WalkingWorld(96, pathing);
		final CUnit unit = unit(SPEED, 0.5f, 1.05f);
		orderAt(unit, 0, 1000f);
		for (int i = 0; (i < 400) && this.world.isWalking(unit); i++) {
			this.world.step();
		}
		assertEquals(1000, unit.getX() - START, 15.68f);
		assertEquals(0, unit.getY() - START, 15.68f);
		assertEquals(1, this.world.searches());
	}

	@Test
	void aWayWithTwentyBendsTakesTheTimeOfItsLength() {
		final CUnit unit = unit(SPEED, 0.5f, 1.05f);
		orderAt(unit, 0, 1f);
		final List<CPathPoint> way = new ArrayList<>();
		double length = 0;
		for (int i = 1; i <= 21; i++) {
			way.add(new CPathPoint(START + (i * 47f), START + ((i % 2) * 10f)));
			length += StrictMath.hypot(47, 10);
		}
		TestObjects.set(unit.getMoveBehavior(), "path", way);
		TestObjects.set(unit.getMoveBehavior(), "pathReachesGoal", true);
		int steps = 0;
		while (this.world.isWalking(unit) && (steps < 200)) {
			this.world.step();
			steps++;
		}
		// it starts at 0.03 s and ends within 15.68 of the last point, seen at the end of a game step
		assertEquals(0.03 + ((length - 15.68) / SPEED), steps * 0.05, 0.08);
	}

	@Test
	void aUnitThatCannotTurnEndsAtItsPoint() {
		final CUnit unit = unit(SPEED, 0f, 1.05f);
		orderAt(unit, 0.8, 600f);
		walkToTheEnd(unit, 0.8, 600f, 60);
	}

	@Test
	void aUnitThatWalksWhereverItFacesDoesNotCircleRoundItsPoint() {
		for (int distance = 30; distance <= 300; distance += 30) {
			for (final double angle : new double[] { 0.9, 1.6, 2.4, 3.1 }) {
				final CUnit unit = unit(400, 0.1f, 3.14f);
				orderAt(unit, angle, distance);
				walkToTheEnd(unit, angle, distance, 60);
				this.world.simulation.getWorldCollision().removeUnit(unit);
			}
		}
	}

	private void walkToTheEnd(final CUnit unit, final double angle, final float distance, final int mostSteps) {
		for (int i = 0; (i < mostSteps) && this.world.isWalking(unit); i++) {
			this.world.step();
		}
		assertFalse(this.world.isWalking(unit), angle + " " + distance);
		assertEquals(0, StrictMath.hypot(unit.getX() - START - (StrictMath.cos(angle) * distance),
				unit.getY() - START - (StrictMath.sin(angle) * distance)), 15.7, angle + " " + distance);
	}
}
