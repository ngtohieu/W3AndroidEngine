package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.War3ID;

public class ArenaCastWheelTest {
	private static final float RADIUS = 150;
	private static final float SLOP = 25;
	private static final float RANGE = 800;

	private final ArenaCastWheel wheel = new ArenaCastWheel();
	private final float[] ground = new float[2];

	@BeforeEach
	void press() {
		this.wheel.screen(0, 0, 2400, 1080);
		this.wheel.down(1800, 400, RADIUS, SLOP, 1810, 390);
	}

	private float push() {
		return (float) Math.hypot(this.wheel.pushX(), this.wheel.pushY());
	}

	@Test
	void aFingerThatStaysWithinATapDoesNotAim() {
		this.wheel.move(1810 + 20, 390 + 10);
		assertTrue(this.wheel.isArmed());
		assertFalse(this.wheel.isDragging());
		assertEquals(0, push(), 0);
	}

	@Test
	void theRimIsTheWholeRangeAndNothingIsBeyondIt() {
		this.wheel.move(1810 + RADIUS, 390);
		assertEquals(1, this.wheel.pushX(), 1e-5);
		this.wheel.move(1810 + 500, 390);
		assertEquals(1, this.wheel.pushX(), 1e-5);
		this.wheel.move(1810 - 400, 390 + 400);
		assertEquals(1, push(), 1e-5);
	}

	@Test
	void halfTheWayIsHalfTheRange() {
		this.wheel.move(1810, 390 + SLOP + ((RADIUS - SLOP) / 2));
		assertEquals(0.5f, this.wheel.pushY(), 1e-5);
		assertEquals(0, this.wheel.pushX(), 1e-5);
	}

	@Test
	void aFingerBackAtTheButtonStillAimsAtTheHero() {
		this.wheel.move(1810 + 100, 390);
		this.wheel.move(1810, 390);
		assertTrue(this.wheel.isDragging());
		assertEquals(0, push(), 0);
	}

	@Test
	void theWholeRangeIsReachedBesideTheEdgeOfTheScreen() {
		this.wheel.down(2330, 90, RADIUS, SLOP, 2330, 90);
		this.wheel.move(2400, 90);
		assertEquals(1, this.wheel.pushX(), 1e-5);
		this.wheel.move(2330, 0);
		assertEquals(-1, this.wheel.pushY(), 1e-5);
		// Away from the edge the wheel keeps its size.
		this.wheel.move(2330 - 70, 90);
		assertTrue(this.wheel.pushX() > -0.5f);
	}

	@Test
	void theDirectionOnTheGroundIsTheOneOnTheScreen() {
		ArenaCastWheel.ground(100, 200, 1, 0, 0, 1, RANGE, null, this.ground);
		assertEquals(100, this.ground[0], 1e-3);
		assertEquals(1000, this.ground[1], 1e-3);
		// A camera turned a quarter to the left looks west: up the screen is west, right is north.
		ArenaCastWheel.ground(100, 200, 0, 5, 0, 1, RANGE, null, this.ground);
		assertEquals(-700, this.ground[0], 1e-3);
		assertEquals(200, this.ground[1], 1e-3);
		ArenaCastWheel.ground(100, 200, 0, 5, 1, 0, RANGE, null, this.ground);
		assertEquals(100, this.ground[0], 1e-3);
		assertEquals(1000, this.ground[1], 1e-3);
	}

	@Test
	void atTheEdgeOfTheMapThePointStopsOnItsLine() {
		final Rectangle map = new Rectangle(-1000, -1000, 2000, 2000);
		ArenaCastWheel.ground(800, 0, 1, 0, 1, 0.5f, 400, map, this.ground);
		assertEquals(1000, this.ground[0], 1e-3);
		assertEquals(100, this.ground[1], 1e-3);
		ArenaCastWheel.ground(-900, -1000, 1, 0, -0.5f, -0.5f, 400, map, this.ground);
		assertEquals(-900, this.ground[0], 1e-3);
		assertEquals(-1000, this.ground[1], 1e-3);
	}

	@Test
	void aCancelledWheelIgnoresTheFinger() {
		this.wheel.cancel();
		this.wheel.move(2100, 390);
		assertFalse(this.wheel.isDragging());
		assertEquals(0, push(), 0);
	}

	@Test
	void theRangeOfTheRimIsTheSkillsOwn() {
		assertEquals(700, ArenaCastGuide.wheelRange(700), 0);
		assertEquals(ArenaCastGuide.FARTHEST, ArenaCastGuide.wheelRange(99999), 0);
		assertTrue(ArenaCastGuide.wheelRange(0) > 0);
		assertTrue(ArenaCastGuide.wheelRange(Float.NaN) > 0);
	}

	@Test
	void theSkillsThatRunInALine() {
		assertTrue(ArenaCastGuide.isLine(War3ID.fromString("AOsh")));
		assertTrue(ArenaCastGuide.isLine(War3ID.fromString("AUcs")));
		assertFalse(ArenaCastGuide.isLine(War3ID.fromString("AHbz")));
	}

	@Test
	void backOnTheButtonCallsTheAimOff() {
		this.wheel.cancelZone(60);
		this.wheel.move(1800 + 100, 400);
		assertFalse(this.wheel.isBack());
		assertTrue(this.wheel.pushX() > 0);
		this.wheel.move(1800 + 50, 400);
		assertTrue(this.wheel.isBack(), "within the button");
		assertEquals(0, push(), 0);
		this.wheel.move(1800, 400);
		assertTrue(this.wheel.isBack());
	}

	@Test
	void theRangeStartsAtTheButtonsEdgeAndEndsAtTheRim() {
		this.wheel.cancelZone(60);
		this.wheel.move(1800, 400 + 61);
		assertEquals(1f / (RADIUS - 60), this.wheel.pushY(), 1e-4);
		this.wheel.move(1800, 400 + RADIUS);
		assertEquals(1, this.wheel.pushY(), 1e-5);
	}

	@Test
	void atTheScreensEdgeTheWholeRangeIsStillWithinReach() {
		this.wheel.down(2300, 400, RADIUS, SLOP, 2300, 400);
		this.wheel.cancelZone(60);
		this.wheel.move(2400, 400);
		assertFalse(this.wheel.isBack());
		assertEquals(1, this.wheel.pushX(), 1e-5);
	}

	@Test
	void aTapOnTheButtonIsNoCallingOff() {
		this.wheel.cancelZone(60);
		this.wheel.move(1810 + 5, 390);
		assertFalse(this.wheel.isBack());
		assertFalse(this.wheel.isDragging());
	}

}
