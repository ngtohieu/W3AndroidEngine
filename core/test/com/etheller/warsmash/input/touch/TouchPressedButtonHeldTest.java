package com.etheller.warsmash.input.touch;

import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.ref.WeakReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** A button that was tapped, such as Quit Mission, is not kept alive by the touch input once its screen lets it go. */
class TouchPressedButtonHeldTest {
	private Object button = new Object();
	private final TouchStage stage = new TouchStage() {
		@Override
		public Object touchedButtonAt(final int screenX, final int screenY) {
			return TouchPressedButtonHeldTest.this.button;
		}
	};

	@AfterEach
	void tearDown() {
		this.stage.end();
	}

	@Test
	void theButtonOfAFinishedTapCanBeCollected() throws InterruptedException {
		this.stage.start(TouchSettings.defaults(1f, ControlScheme.TOUCH), TouchLayout.CLASSIC);
		final WeakReference<Object> pressed = new WeakReference<>(this.button);
		this.stage.finger(0, PointerEvent.Action.DOWN, 1250, 850, 1000);
		this.stage.frame(1000);
		this.stage.finger(0, PointerEvent.Action.UP, 1250, 850, 1020);
		this.stage.frame(1020);
		this.button = null;
		for (int i = 0; (i < 50) && (pressed.get() != null); i++) {
			System.gc();
			Thread.sleep(10);
		}
		assertNull(pressed.get());
	}
}
