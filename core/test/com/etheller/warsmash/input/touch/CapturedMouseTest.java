package com.etheller.warsmash.input.touch;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;

/** A captured mouse keeps its own pointer inside the screen, and the edge scroll reads it there. */
class CapturedMouseTest {
	private final List<String> calls = new ArrayList<>();
	private Input savedInput;
	private Graphics savedGraphics;

	@BeforeEach
	void setUp() {
		this.savedInput = Gdx.input;
		this.savedGraphics = Gdx.graphics;
		final InputAdapter screen = new InputAdapter() {
			@Override
			public boolean touchDown(final int x, final int y, final int pointer, final int button) {
				calls.add("down" + button + "@" + x + "," + y);
				return false;
			}

			@Override
			public boolean touchUp(final int x, final int y, final int pointer, final int button) {
				calls.add("up" + button);
				return false;
			}

			@Override
			public boolean mouseMoved(final int x, final int y) {
				calls.add("move@" + x + "," + y);
				return false;
			}

			@Override
			public boolean scrolled(final float amountX, final float amountY) {
				calls.add("wheel" + (int) amountY);
				return false;
			}

			@Override
			public boolean touchDragged(final int x, final int y, final int pointer) {
				calls.add("drag@" + x + "," + y);
				return false;
			}
		};
		Gdx.input = (Input) Proxy.newProxyInstance(Input.class.getClassLoader(), new Class<?>[] { Input.class },
				(proxy, method, args) -> method.getName().equals("getInputProcessor") ? screen : null);
		Gdx.graphics = (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(),
				new Class<?>[] { Graphics.class }, (proxy, method, args) -> {
					switch (method.getName()) {
					case "getWidth":
						return 100;
					case "getHeight":
						return 50;
					default:
						return null;
					}
				});
		VirtualCursor.setFingerInput(false);
		VirtualCursor.mouseAt(50, 25);
		CapturedMouse.setActive(true);
		CapturedMouse.drain();
	}

	@AfterEach
	void tearDown() {
		CapturedMouse.setInverted(false, false);
		CapturedMouse.setActive(false);
		CapturedMouse.drain();
		Gdx.input = this.savedInput;
		Gdx.graphics = this.savedGraphics;
	}

	@Test
	void pointerStopsAtTheScreenEdgesWhereTheEdgeScrollReadsIt() {
		CapturedMouse.post(500, -500, 0, 0, 0);
		CapturedMouse.drain();
		assertEquals(99, VirtualCursor.getMouseX());
		assertEquals(0, VirtualCursor.getMouseY());
		assertTrue(VirtualCursor.isMouseOver());
		assertEquals(List.of("move@99,0"), this.calls);
	}

	@Test
	void buttonsClickAndDragAtThePointer() {
		CapturedMouse.post(10, 0, 1, 0, 0);
		CapturedMouse.post(5, 0, 1, 0, 0);
		CapturedMouse.post(0, 0, 0, 0, 0);
		CapturedMouse.drain();
		assertEquals(List.of("move@60,25", "down" + Input.Buttons.LEFT + "@60,25", "drag@65,25",
				"up" + Input.Buttons.LEFT), this.calls);
	}

	@Test
	void aMouseToldAsOnAnUprightScreenMovesThePointerTheWayItIsMoved() {
		final TouchInputRouter before = TouchInputRouter.installedRouter();
		final TouchInputRouter router = new TouchInputRouter(TouchSettings.fromIni(null, 1, ControlScheme.TOUCH), () -> 0,
				false);
		TouchInputRouter.install(router);
		try {
			router.setMouseDirection(MouseDirection.TURNED_LEFT);
			CapturedMouse.post(10, 0, 0, 0, 0);
			CapturedMouse.post(0, 20, 0, 0, 1);
			CapturedMouse.drain();
			assertEquals(List.of("move@50,15", "move@70,15", "wheel-1"), this.calls);
		}
		finally {
			TouchInputRouter.install(before);
		}
	}

	@Test
	void theSwitchesTurnTheDirectionsOfTheScreenRoundAfterTheTurning() {
		final TouchInputRouter before = TouchInputRouter.installedRouter();
		final TouchInputRouter router = new TouchInputRouter(TouchSettings.fromIni(null, 1, ControlScheme.TOUCH), () -> 0,
				false);
		TouchInputRouter.install(router);
		try {
			for (final MouseDirection direction : MouseDirection.values()) {
				router.setMouseDirection(direction);
				for (int switches = 0; switches < 4; switches++) {
					final boolean x = (switches & 1) != 0;
					final boolean y = (switches & 2) != 0;
					CapturedMouse.setInverted(x, y);
					final int fromX = VirtualCursor.getMouseX();
					final int fromY = VirtualCursor.getMouseY();
					CapturedMouse.post(3, 2, 0, 0, 0);
					CapturedMouse.drain();
					assertEquals((int) direction.x(3, 2) * (x ? -1 : 1), VirtualCursor.getMouseX() - fromX,
							direction + " " + switches);
					assertEquals((int) direction.y(3, 2) * (y ? -1 : 1), VirtualCursor.getMouseY() - fromY,
							direction + " " + switches);
				}
			}
			this.calls.clear();
			CapturedMouse.post(0, 0, 0, 0, 1);
			CapturedMouse.drain();
			assertEquals(List.of("wheel-1"), this.calls);
		}
		finally {
			TouchInputRouter.install(before);
		}
	}

	@Test
	void cursorIsDrawnForACapturedMouseOnATouchDevice() {
		VirtualCursor.setTouchDevice(true);
		try {
			assertFalse(VirtualCursor.isCursorHidden());
			CapturedMouse.setActive(false);
			assertTrue(VirtualCursor.isCursorHidden());
		}
		finally {
			VirtualCursor.setTouchDevice(false);
		}
	}

	@Test
	void theWheelTurnsAStepForAWholeStepHoweverFineItTells() {
		CapturedMouse.setActive(true);
		CapturedMouse.drain();
		calls.clear();
		CapturedMouse.post(0, 0, 0, 0, 1);
		CapturedMouse.post(0, 0, 0, 0, -3);
		CapturedMouse.drain();
		assertEquals(Arrays.asList("wheel-1", "wheel1"), calls);
		calls.clear();
		for (int i = 0; i < 16; i++) {
			CapturedMouse.post(0, 0, 0, 0, 1 / 8f);
		}
		CapturedMouse.drain();
		assertEquals(Arrays.asList("wheel-1", "wheel-1"), calls);
		calls.clear();
		for (int i = 0; i < 10; i++) {
			CapturedMouse.post(0, 0, 0, 0, -0.1f);
		}
		CapturedMouse.post(0, 0, 0, 0, 0.5f);
		CapturedMouse.drain();
		assertEquals(Arrays.asList("wheel1"), calls);
	}
}
