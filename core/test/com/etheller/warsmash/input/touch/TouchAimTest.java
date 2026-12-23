package com.etheller.warsmash.input.touch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** An aimed command and a building ghost end where the finger does, or nowhere when there is nothing left to aim. */
class TouchAimTest {
	/** On a button of the window. */
	private static final int BUTTON_X = TouchStage.WINDOW_LEFT + TouchStage.BUTTON + 60;
	private static final int BUTTON_Y = TouchStage.WINDOW_BOTTOM - 60;

	private final TouchStage stage = new TouchStage();
	private long time = 1000;

	private void start(final TouchLayout layout) {
		this.stage.start(TouchSettings.defaults(1f, ControlScheme.TOUCH), layout);
	}

	@AfterEach
	void tearDown() {
		this.stage.end();
	}

	private void post(final PointerEvent.Action action, final float x, final float y) {
		this.time += 20;
		this.stage.finger(0, action, x, y, this.time);
	}

	private void finger(final PointerEvent.Action action, final float x, final float y) {
		post(action, x, y);
		this.stage.frame(this.time);
	}

	private void wait(final int millis) {
		this.time += millis;
		this.stage.frame(this.time);
	}

	@Test
	void anAimWhoseCasterDiesIsNoClick() {
		start(TouchLayout.DOUBLE_TAP);
		this.stage.command = true;
		finger(PointerEvent.Action.DOWN, 500, 300);
		finger(PointerEvent.Action.MOVE, 700, 400);
		this.stage.loseSelection();
		finger(PointerEvent.Action.MOVE, 720, 400);
		finger(PointerEvent.Action.UP, 720, 400);
		assertEquals(List.of(), this.stage.clicks);
	}

	@Test
	void aBuildingDraggedWhenItsWorkerDiesIsNoClickAboveTheFinger() {
		start(TouchLayout.CLASSIC);
		this.stage.command = this.stage.building = true;
		finger(PointerEvent.Action.DOWN, 500, 300);
		finger(PointerEvent.Action.MOVE, 700, 400);
		this.stage.loseSelection();
		finger(PointerEvent.Action.UP, 700, 400);
		assertEquals(List.of(), this.stage.clicks);
	}

	@Test
	void anAimPushesNoButtonThatCameUnderTheFinger() {
		start(TouchLayout.DOUBLE_TAP);
		this.stage.command = true;
		finger(PointerEvent.Action.DOWN, 500, 300);
		finger(PointerEvent.Action.MOVE, BUTTON_X, BUTTON_Y);
		this.stage.window = true;
		finger(PointerEvent.Action.MOVE, BUTTON_X + 2, BUTTON_Y);
		finger(PointerEvent.Action.UP, BUTTON_X + 2, BUTTON_Y);
		assertEquals(List.of(), this.stage.clicks);
		assertTrue(this.stage.command);
		assertEquals(0, this.stage.hoverButton);
	}

	@Test
	void anAimThatPassesAButtonIsCastOnTheGround() {
		start(TouchLayout.DOUBLE_TAP);
		this.stage.command = true;
		finger(PointerEvent.Action.DOWN, 500, 300);
		finger(PointerEvent.Action.MOVE, 1250, 850);
		finger(PointerEvent.Action.MOVE, 1250, 400);
		finger(PointerEvent.Action.UP, 1250, 400);
		assertEquals(List.of("cast 1250,400"), this.stage.clicks);
	}

	private void placeGhost(final int x, final int y) {
		this.stage.command = this.stage.building = true;
		finger(PointerEvent.Action.DOWN, x, y);
		finger(PointerEvent.Action.UP, x, y);
		assertEquals(List.of(), this.stage.clicks);
	}

	@Test
	void aGhostIsBuiltAtItsPlaceThoughTheCameraMovedInTheSameFrame() {
		start(TouchLayout.CLASSIC);
		placeGhost(500, 300);
		this.stage.cameraX = 40;
		finger(PointerEvent.Action.DOWN, 500, 300);
		this.stage.cameraX = 100;
		finger(PointerEvent.Action.UP, 500, 300);
		assertEquals(List.of("build 500,300"), this.stage.clicks);
	}

	@Test
	void aGhostUnderTheConsoleLetsNoButtonBePushed() {
		start(TouchLayout.CLASSIC);
		placeGhost(1250, 700);
		this.stage.cameraY = -120;
		wait(20);
		finger(PointerEvent.Action.DOWN, 1250, 790);
		finger(PointerEvent.Action.UP, 1250, 790);
		assertEquals(List.of(), this.stage.clicks);
		assertTrue(this.stage.building);
		finger(PointerEvent.Action.DOWN, 1250, 790);
		finger(PointerEvent.Action.UP, 1250, 790);
		assertEquals(List.of("build 1250,670"), this.stage.clicks);
	}

	@Test
	void aHoldThatGaveItsOrderIsNoAimOfACommandChosenAfterIt() {
		start(TouchLayout.CLASSIC);
		finger(PointerEvent.Action.DOWN, 500, 300);
		wait(400);
		this.stage.command = true;
		finger(PointerEvent.Action.UP, 500, 300);
		finger(PointerEvent.Action.DOWN, 500, 300);
		finger(PointerEvent.Action.UP, 500, 300);
		assertEquals(List.of("R 500,300", "cast 500,300"), this.stage.clicks);
	}

	@Test
	void aFingerThatRestsWithACommandChosenAimsOnWhenItMoves() {
		start(TouchLayout.CLASSIC);
		this.stage.command = true;
		finger(PointerEvent.Action.DOWN, 500, 300);
		wait(400);
		finger(PointerEvent.Action.MOVE, 700, 400);
		finger(PointerEvent.Action.UP, 700, 400);
		assertEquals(List.of("cast 700,400"), this.stage.clicks);
	}
}
