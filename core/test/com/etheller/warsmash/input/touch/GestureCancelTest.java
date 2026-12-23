package com.etheller.warsmash.input.touch;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A finger that the system takes back, such as a palm, ends its own gesture and nobody else's. */
class GestureCancelTest {
	private final TouchStage stage = new TouchStage();
	private long time = 1000;

	@BeforeEach
	void setUp() {
		this.stage.start(TouchSettings.defaults(1f, ControlScheme.TOUCH), TouchLayout.CLASSIC);
	}

	@AfterEach
	void tearDown() {
		this.stage.end();
	}

	private void finger(final int id, final PointerEvent.Action action, final float x, final float y) {
		this.time += 20;
		this.stage.finger(id, action, x, y, this.time);
		this.stage.frame(this.time);
	}

	private void wait(final int millis) {
		this.time += millis;
		this.stage.frame(this.time);
	}

	@Test
	void aPalmThatIsTakenBackLeavesTheBoxOfTheFinger() {
		finger(0, PointerEvent.Action.DOWN, 500, 300);
		finger(0, PointerEvent.Action.MOVE, 600, 400);
		wait(300);
		finger(1, PointerEvent.Action.DOWN, 900, 700);
		finger(1, PointerEvent.Action.CANCEL, 900, 700);
		finger(0, PointerEvent.Action.MOVE, 700, 500);
		finger(0, PointerEvent.Action.UP, 700, 500);
		assertEquals(List.of("box 500,300 to 700,500"), this.stage.clicks);
	}

	@Test
	void aFingerThatIsTakenBackGivesNothing() {
		finger(0, PointerEvent.Action.DOWN, 500, 300);
		finger(0, PointerEvent.Action.MOVE, 600, 400);
		finger(0, PointerEvent.Action.CANCEL, 600, 400);
		assertEquals(List.of(), this.stage.clicks);
		assertEquals(-1, this.stage.dragButton);
	}

	@Test
	void aSecondFingerThatStayedThroughAHoldDoesNotSwallowTheNextOne() {
		finger(0, PointerEvent.Action.DOWN, 1250, 850);
		wait(400);
		finger(1, PointerEvent.Action.DOWN, 500, 300);
		finger(0, PointerEvent.Action.CANCEL, 1250, 850);
		finger(0, PointerEvent.Action.DOWN, 1250, 850);
		wait(400);
		finger(2, PointerEvent.Action.DOWN, 500, 300);
		finger(2, PointerEvent.Action.UP, 500, 300);
		assertEquals(List.of("R button 1"), this.stage.clicks);
	}

	@Test
	void aTapBesideAHeldButtonIsForTheButtonAndNotForWhereTheFingerSlid() {
		finger(0, PointerEvent.Action.DOWN, 1250, 850);
		wait(400);
		finger(0, PointerEvent.Action.MOVE, 1490, 850);
		finger(1, PointerEvent.Action.DOWN, 500, 300);
		finger(1, PointerEvent.Action.UP, 500, 300);
		assertEquals(List.of(), this.stage.clicks);
		finger(0, PointerEvent.Action.MOVE, 1255, 850);
		finger(1, PointerEvent.Action.DOWN, 500, 300);
		finger(1, PointerEvent.Action.UP, 500, 300);
		assertEquals(List.of("R button 1"), this.stage.clicks);
	}

	@Test
	void aTapThatWaitsIsClickedThoughTheNextPressBecomesTwoFingersAtRest() {
		this.stage.router.setTouchLayout(TouchLayout.DOUBLE_TAP);
		this.stage.world = PointKind.ENEMY;
		finger(0, PointerEvent.Action.DOWN, 500, 300);
		finger(0, PointerEvent.Action.UP, 500, 300);
		finger(0, PointerEvent.Action.DOWN, 500, 300);
		finger(1, PointerEvent.Action.DOWN, 900, 300);
		wait(400);
		finger(0, PointerEvent.Action.UP, 500, 300);
		finger(1, PointerEvent.Action.UP, 900, 300);
		assertEquals(List.of("L 500,300"), this.stage.clicks);
	}
}
