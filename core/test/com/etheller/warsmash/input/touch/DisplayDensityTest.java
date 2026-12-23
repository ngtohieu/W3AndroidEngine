package com.etheller.warsmash.input.touch;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The distances of the touch controls are the same width of a finger on every display the game is moved to. */
class DisplayDensityTest {
	private final TouchStage stage = new TouchStage();

	@BeforeEach
	void setUp() {
		this.stage.start(TouchSettings.defaults(1f, ControlScheme.TOUCH), TouchLayout.CLASSIC);
	}

	@AfterEach
	void tearDown() {
		this.stage.end();
	}

	private void slide(final float distance) {
		this.stage.finger(0, PointerEvent.Action.DOWN, 500, 400, 1000);
		this.stage.finger(0, PointerEvent.Action.MOVE, 500 + distance, 400, 1050);
		this.stage.finger(0, PointerEvent.Action.UP, 500 + distance, 400, 1100);
		this.stage.frame(1100);
	}

	@Test
	void aFingerThatHardlyMovesIsATapOnADenserDisplayToo() {
		this.stage.router.setDisplayDensity(1);
		this.stage.router.setDisplayDensity(3);
		slide(25);
		assertEquals(List.of("L 525,400"), this.stage.clicks);
	}

	@Test
	void aDragOnACoarserDisplayBeginsAsSoonUnderTheFinger() {
		this.stage.router.setDisplayDensity(3);
		this.stage.router.setDisplayDensity(1);
		slide(8);
		assertEquals(List.of("box 500,400 to 508,400"), this.stage.clicks);
	}

	@Test
	void theFirstDisplayChangesNothing() {
		this.stage.router.setDisplayDensity(3);
		slide(12);
		assertEquals(List.of("box 500,400 to 512,400"), this.stage.clicks);
	}

	@Test
	void theMagnetFollowsWithThePlayersOwnSetting() {
		this.stage.router.setDisplayDensity(2);
		this.stage.router.setMagnetTapPx(40);
		this.stage.router.setDisplayDensity(3);
		this.stage.frame(1000);
		assertEquals(60, TouchInputRouter.magnetTapPx(), 0.001f);
	}

	@Test
	void theCameraScrollsAtAnEdgeAsWideAsBefore() {
		this.stage.router.setDisplayDensity(1);
		this.stage.router.setDisplayDensity(3);
		this.stage.finger(0, PointerEvent.Action.DOWN, 500, 400, 1000);
		this.stage.finger(0, PointerEvent.Action.MOVE, 100, 400, 1050);
		this.stage.frame(1050);
		this.stage.frame(1100);
		assertEquals(true, this.stage.scrolled);
	}
}
