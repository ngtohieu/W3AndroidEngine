package com.etheller.warsmash.input.touch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** A touch is for what was drawn under the finger, also in the frame in which a window, a command or a unit goes. */
class TouchWindowTest {
	private static final int CLOSE = TouchStage.WINDOW_BUTTONS + 1;
	/** On the button of the window that closes it. */
	private static final int CLOSE_X = TouchStage.WINDOW_LEFT + TouchStage.BUTTON + 60;
	private static final int CLOSE_Y = TouchStage.WINDOW_BOTTOM - 60;

	/** On the button after which the card has none. */
	private static final int CARD_EMPTIES = TouchStage.CARD_LEFT + (4 * TouchStage.BUTTON) + 60;

	private final TouchStage stage = new TouchStage() {
		@Override
		void pushed(final int button) {
			if (button == CLOSE) {
				this.window = false;
			}
			if (button == 5) {
				this.cardEmpty = true;
			}
		}
	};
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
	void aFingerOnAWindowThatClosesNeverReachesTheGround() {
		start(TouchLayout.SMART);
		this.stage.window = true;
		finger(PointerEvent.Action.DOWN, 700, 300);
		this.stage.window = false;
		finger(PointerEvent.Action.UP, 700, 300);
		assertEquals(List.of(), this.stage.clicks);
	}

	@Test
	void aFingerHeldOnAWindowThatClosesKeepsTheSelectionAndCastsNothing() {
		start(TouchLayout.SMART);
		this.stage.window = true;
		finger(PointerEvent.Action.DOWN, 700, 300);
		wait(400);
		this.stage.window = false;
		finger(PointerEvent.Action.UP, 700, 300);
		assertEquals(List.of(), this.stage.clicks);
		this.stage.window = true;
		this.stage.command = true;
		finger(PointerEvent.Action.DOWN, 700, 300);
		wait(400);
		this.stage.window = false;
		finger(PointerEvent.Action.UP, 700, 300);
		assertEquals(List.of(), this.stage.clicks);
	}

	@Test
	void aFingerOnTheGroundPushesNoButtonOfAWindowThatOpens() {
		start(TouchLayout.DOUBLE_TAP);
		finger(PointerEvent.Action.DOWN, CLOSE_X, CLOSE_Y);
		this.stage.window = true;
		finger(PointerEvent.Action.UP, CLOSE_X, CLOSE_Y);
		assertEquals(List.of(), this.stage.clicks);
	}

	@Test
	void aFingerOnTheBareConsolePushesNoButtonThatAppearsThere() {
		start(TouchLayout.DOUBLE_TAP);
		this.stage.cardEmpty = true;
		finger(PointerEvent.Action.DOWN, 1250, 850);
		this.stage.cardEmpty = false;
		finger(PointerEvent.Action.UP, 1250, 850);
		assertEquals(List.of(), this.stage.clicks);
	}

	@Test
	void aSecondTapInTheFrameThatClosesTheWindowDoesNotReachTheGround() {
		start(TouchLayout.SMART);
		this.stage.window = true;
		wait(20);
		post(PointerEvent.Action.DOWN, CLOSE_X, CLOSE_Y);
		post(PointerEvent.Action.UP, CLOSE_X, CLOSE_Y);
		post(PointerEvent.Action.DOWN, CLOSE_X, CLOSE_Y);
		post(PointerEvent.Action.UP, CLOSE_X, CLOSE_Y);
		this.stage.frame(this.time);
		assertEquals(List.of("button " + CLOSE), this.stage.clicks);
	}

	@Test
	void twoButtonsOfTheCardTappedBlindInOneFrameBothCount() {
		start(TouchLayout.SMART);
		post(PointerEvent.Action.DOWN, 1250, 850);
		post(PointerEvent.Action.UP, 1250, 850);
		post(PointerEvent.Action.DOWN, 1400, 850);
		post(PointerEvent.Action.UP, 1400, 850);
		this.stage.frame(this.time);
		assertEquals(List.of("button 1", "button 2"), this.stage.clicks);
	}

	@Test
	void aTapThatWaitsForASecondOnePushesNoButtonOfAWindowThatOpens() {
		start(TouchLayout.DOUBLE_TAP);
		this.stage.world = PointKind.ENEMY;
		finger(PointerEvent.Action.DOWN, CLOSE_X, CLOSE_Y);
		finger(PointerEvent.Action.UP, CLOSE_X, CLOSE_Y);
		this.stage.window = true;
		finger(PointerEvent.Action.DOWN, CLOSE_X, CLOSE_Y);
		finger(PointerEvent.Action.UP, CLOSE_X, CLOSE_Y);
		wait(400);
		assertEquals(List.of("button " + CLOSE), this.stage.clicks);
	}

	@Test
	void aTapThatWaitsForASecondOneIsNoTargetOfACommandChosenMeanwhile() {
		start(TouchLayout.DOUBLE_TAP);
		this.stage.world = PointKind.ENEMY;
		finger(PointerEvent.Action.DOWN, 500, 300);
		finger(PointerEvent.Action.UP, 500, 300);
		this.stage.command = true;
		wait(400);
		assertEquals(List.of(), this.stage.clicks);
		assertTrue(this.stage.command);
	}

	@Test
	void aTapThatWaitsIsClickedBeforeTheNextFingerElsewhere() {
		start(TouchLayout.DOUBLE_TAP);
		this.stage.world = PointKind.ENEMY;
		finger(PointerEvent.Action.DOWN, 500, 300);
		finger(PointerEvent.Action.UP, 500, 300);
		finger(PointerEvent.Action.DOWN, 1250, 850);
		finger(PointerEvent.Action.UP, 1250, 850);
		assertEquals(List.of("L 500,300", "button 1"), this.stage.clicks);
	}

	@Test
	void aTapThatRollsOverTheEdgeOfTheConsoleIsForTheSideItCameDownOn() {
		start(TouchLayout.SMART);
		finger(PointerEvent.Action.DOWN, 1250, 802);
		finger(PointerEvent.Action.UP, 1250, 797);
		finger(PointerEvent.Action.DOWN, 1250, 797);
		finger(PointerEvent.Action.UP, 1250, 802);
		assertEquals(List.of("button 1", "R 1250,797"), this.stage.clicks);
	}

	@Test
	void aHoldThatRollsOffAButtonGivesNoOrderAndNoCast() {
		start(TouchLayout.CLASSIC);
		finger(PointerEvent.Action.DOWN, 1250, 802);
		finger(PointerEvent.Action.MOVE, 1250, 797);
		wait(400);
		finger(PointerEvent.Action.UP, 1250, 797);
		this.stage.command = true;
		finger(PointerEvent.Action.DOWN, 1250, 802);
		finger(PointerEvent.Action.MOVE, 1250, 797);
		wait(400);
		finger(PointerEvent.Action.UP, 1250, 797);
		assertEquals(List.of(), this.stage.clicks);
	}

	@Test
	void aFingerThatRestedOnTheConsoleSelectsNothingWhereItLifts() {
		start(TouchLayout.SMART);
		finger(PointerEvent.Action.DOWN, 700, 900);
		wait(400);
		finger(PointerEvent.Action.MOVE, 500, 300);
		finger(PointerEvent.Action.UP, 500, 300);
		assertEquals(List.of(), this.stage.clicks);
	}

	@Test
	void aFingerOnAButtonThatGoesInTheSameFrameCastsNothing() {
		start(TouchLayout.DOUBLE_TAP);
		wait(20);
		this.stage.command = true;
		post(PointerEvent.Action.DOWN, CARD_EMPTIES, 850);
		post(PointerEvent.Action.UP, CARD_EMPTIES, 850);
		post(PointerEvent.Action.DOWN, 1400, 850);
		post(PointerEvent.Action.MOVE, 1400, 500);
		post(PointerEvent.Action.UP, 1400, 500);
		this.stage.frame(this.time);
		assertEquals(List.of("button 5"), this.stage.clicks);
	}
}
