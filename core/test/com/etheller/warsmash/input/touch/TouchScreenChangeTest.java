package com.etheller.warsmash.input.touch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Fingers that are down while another screen or the layout editor opens belong to what was there before. */
class TouchScreenChangeTest {
	private final List<Integer> pickUps = new ArrayList<>();
	private final TouchStage stage = new TouchStage() {
		@Override
		public boolean touchItemPickup(final PointerEvent.Action action, final int pointerId, final float x,
				final float y) {
			if ((action == PointerEvent.Action.DOWN) && (x > 1800)) {
				TouchScreenChangeTest.this.pickUps.add(pointerId);
				return true;
			}
			return false;
		}
	};
	private final TouchStage next = new TouchStage();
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
	void aFingerPutOnOneScreenPushesNoButtonOfTheNext() {
		finger(0, PointerEvent.Action.DOWN, 1250, 850);
		this.stage.owner = this.next;
		finger(0, PointerEvent.Action.UP, 1250, 850);
		assertEquals(List.of(), this.next.clicks);
	}

	@Test
	void aHeldFingerGivesNoOrderOnTheNextScreen() {
		finger(0, PointerEvent.Action.DOWN, 500, 300);
		this.stage.owner = this.next;
		wait(400);
		finger(0, PointerEvent.Action.UP, 500, 300);
		assertEquals(List.of(), this.next.clicks);
	}

	@Test
	void aHeldFingerThatIsTheMouseGivesNoOrderOnTheNextScreen() {
		this.stage.router.setScheme(ControlScheme.MOUSE_KEYBOARD);
		wait(20);
		finger(0, PointerEvent.Action.DOWN, 500, 300);
		this.stage.owner = null;
		wait(20);
		this.stage.owner = this.next;
		wait(800);
		finger(0, PointerEvent.Action.UP, 500, 300);
		assertEquals(List.of(), this.next.clicks);
	}

	@Test
	void theMouseDoesNotWaitForAFingerThatLiftedUnderTheEditor() {
		finger(0, PointerEvent.Action.DOWN, 500, 300);
		assertTrue(this.stage.router.isTouched());
		TouchInputRouter.intercept(event -> true);
		finger(0, PointerEvent.Action.UP, 500, 300);
		TouchInputRouter.intercept(null);
		wait(20);
		assertFalse(this.stage.router.isTouched());
	}

	@Test
	void aTapThatWaitedForASecondOneIsNoneOnTheNextScreen() {
		this.stage.router.setTouchLayout(TouchLayout.DOUBLE_TAP);
		this.stage.world = PointKind.ENEMY;
		finger(0, PointerEvent.Action.DOWN, 500, 300);
		finger(0, PointerEvent.Action.UP, 500, 300);
		this.stage.owner = this.next;
		wait(400);
		assertEquals(List.of(), this.next.clicks);
	}

	@Test
	void theEditorEndsTheBoxAndTheShiftUnderIt() {
		this.stage.shiftButton = true;
		finger(0, PointerEvent.Action.DOWN, 50, 750);
		finger(1, PointerEvent.Action.DOWN, 500, 300);
		finger(1, PointerEvent.Action.MOVE, 600, 400);
		assertTrue(VirtualModifiers.isShiftDown());
		TouchInputRouter.intercept(event -> true);
		wait(20);
		finger(1, PointerEvent.Action.UP, 600, 400);
		finger(0, PointerEvent.Action.UP, 50, 750);
		TouchInputRouter.intercept(null);
		wait(20);
		assertFalse(VirtualModifiers.isShiftDown());
		assertEquals(-1, this.stage.dragButton);
		assertEquals(List.of(), this.stage.clicks);
		finger(0, PointerEvent.Action.DOWN, 500, 300);
		finger(0, PointerEvent.Action.UP, 500, 300);
		assertEquals(List.of("L 500,300"), this.stage.clicks);
	}

	@Test
	void aFingerUnderTheEditorGivesNoOrder() {
		finger(0, PointerEvent.Action.DOWN, 500, 300);
		TouchInputRouter.intercept(event -> true);
		wait(400);
		assertEquals(List.of(), this.stage.clicks);
	}

	@Test
	void anotherControlSchemeLetsGoOfShift() {
		this.stage.shiftButton = true;
		finger(0, PointerEvent.Action.DOWN, 50, 750);
		assertTrue(VirtualModifiers.isShiftDown());
		this.stage.router.setScheme(ControlScheme.MOUSE_KEYBOARD);
		wait(20);
		assertFalse(VirtualModifiers.isShiftDown());
	}

	@Test
	void aPickUpFingerThatLiftsBetweenScreensDoesNotSwallowTheNextTap() {
		finger(0, PointerEvent.Action.DOWN, 1850, 300);
		assertEquals(List.of(0), this.pickUps);
		this.stage.owner = null;
		finger(0, PointerEvent.Action.UP, 1850, 300);
		this.stage.owner = this.stage;
		finger(0, PointerEvent.Action.DOWN, 500, 300);
		finger(0, PointerEvent.Action.UP, 500, 300);
		assertEquals(List.of("L 500,300"), this.stage.clicks);
	}
}
