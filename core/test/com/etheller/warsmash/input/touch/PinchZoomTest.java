package com.etheller.warsmash.input.touch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PinchZoomTest {
	private final float[] zoomed = new float[1];
	private int zoomCalls;
	private GestureRecognizer recognizer;
	private TouchSettings settings;

	@BeforeEach
	void setUp() {
		this.zoomed[0] = 0;
		this.zoomCalls = 0;
		this.settings = TouchSettings.defaults(1f, ControlScheme.TOUCH);
		final GestureListener listener = (GestureListener) Proxy.newProxyInstance(
				GestureListener.class.getClassLoader(), new Class<?>[] { GestureListener.class },
				(proxy, method, args) -> {
					if (method.getName().equals("zoom")) {
						this.zoomed[0] += (Float) args[0];
						this.zoomCalls++;
					}
					return method.getReturnType() == float.class ? 1f
							: method.getReturnType() == boolean.class ? (Object) method.getName().equals("secondFingerJoins") : null;
				});
		this.recognizer = new GestureRecognizer(this.settings, listener);
	}

	private void send(final int id, final PointerEvent.Action action, final float x, final float y, final long time) {
		this.recognizer.onEvent(new PointerEvent(id, PointerEvent.Tool.FINGER, action, x, y, 0, 1, 10, 0, time));
		this.recognizer.update(time);
	}

	/** Two fingers on a horizontal line around x = 500, apart by the distance. */
	private void spread(final float distance, final long time) {
		this.recognizer.onEvent(new PointerEvent(0, PointerEvent.Tool.FINGER, PointerEvent.Action.MOVE,
				500 - (distance / 2), 300, 0, 1, 10, 0, time));
		this.recognizer.onEvent(new PointerEvent(1, PointerEvent.Tool.FINGER, PointerEvent.Action.MOVE,
				500 + (distance / 2), 300, 0, 1, 10, 0, time));
		this.recognizer.update(time);
	}

	@Test
	void theZoomFollowsTheFingersInPartsOfAStep() {
		send(0, PointerEvent.Action.DOWN, 450, 300, 0);
		send(1, PointerEvent.Action.DOWN, 550, 300, 10);
		for (int i = 1; i <= 20; i++) {
			spread(100 + (i * 4), 10 + (i * 10));
		}
		final float expected = (float) (Math.log(180f / 132f) / Math.log(this.settings.pinchStepRatio));
		assertEquals(expected, this.zoomed[0], 0.01f);
		assertTrue(this.zoomCalls > 3, "a continuous zoom reports often, not once per step: " + this.zoomCalls);
	}

	@Test
	void pinchingTogetherZoomsTheOtherWayAndBackToTheStartIsNothing() {
		send(0, PointerEvent.Action.DOWN, 450, 300, 0);
		send(1, PointerEvent.Action.DOWN, 550, 300, 10);
		spread(160, 100);
		spread(200, 150);
		assertTrue(this.zoomed[0] > 0);
		spread(160, 200);
		assertEquals(0, this.zoomed[0], 0.001f);
		spread(100, 300);
		assertTrue(this.zoomed[0] < 0);
	}
}
