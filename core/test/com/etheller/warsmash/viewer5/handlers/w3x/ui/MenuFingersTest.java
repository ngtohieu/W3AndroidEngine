package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.WarsmashGdxMenuScreen;
import com.etheller.warsmash.WarsmashGdxMultiScreenGame;
import com.etheller.warsmash.input.touch.ControlScheme;
import com.etheller.warsmash.input.touch.PointerEvent;
import com.etheller.warsmash.input.touch.PointerEvent.Action;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.TouchSettings;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueButtonFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.SimpleScene;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.sound.KeyedSounds;

/** The buttons of the menu screens, from the finger on the glass on. */
class MenuFingersTest {
	private final Input inputBefore = Gdx.input;
	private final AtomicLong clock = new AtomicLong();
	private final List<String> pressed = new ArrayList<>();
	private InterfaceStage stage;
	private WarsmashGdxMenuScreen screen;
	private MenuUI menu;
	private TouchInputRouter router;
	private int[] first;
	private int[] second;

	@BeforeEach
	void open() {
		this.stage = new InterfaceStage(1920, 1080, 1);
		this.menu = TestObjects.allocate(MenuUI.class);
		TestObjects.set(this.menu, "rootFrame", this.stage.root);
		TestObjects.set(this.menu, "uiViewport", this.stage.viewport);
		TestObjects.set(this.menu, "loadingScreen", new MenuLoadingScreen(this.menu));
		TestObjects.set(this.menu, "uiSounds", new KeyedSounds(null, null) {
			@Override
			public UnitSound getSound(final String key) {
				return new UnitSound(null, 0, 0, 0, 0, 0, 0, false);
			}
		});
		TestObjects.set(this.menu, "uiScene", TestObjects.allocate(SimpleScene.class));
		this.screen = TestObjects.allocate(WarsmashGdxMenuScreen.class);
		TestObjects.set(this.screen, "menuUI", this.menu);
		TestObjects.set(this.screen, "game", TestObjects.allocate(WarsmashGdxMultiScreenGame.class));
		TestObjects.set(this.screen, "pressPointer", -1);
		this.first = button(0, "first", 300);
		this.second = button(1, "second", 700);
		Gdx.input = (Input) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Input.class },
				(proxy, method, args) -> method.getName().equals("getInputProcessor") ? this.screen
						: method.getReturnType() == boolean.class ? (Object) false
								: method.getReturnType() == int.class ? (Object) 0 : null);
		this.router = new TouchInputRouter(TouchSettings.defaults(1f, ControlScheme.TOUCH), this.clock::get, false);
		TouchInputRouter.install(this.router);
	}

	@AfterEach
	void close() {
		TouchInputRouter.install(null);
		Gdx.input = this.inputBefore;
		this.stage.close();
	}

	private int[] button(final int index, final String name, final float x) {
		final GlueButtonFrame button = (GlueButtonFrame) this.stage.root.createFrame("ScriptDialogButton", this.stage.root,
				0, index);
		button.setOnClick(() -> this.pressed.add(name));
		final Rectangle at = ((AbstractRenderableFrame) button).getRenderBounds();
		at.set(x, 500, 300, 100);
		final Vector2 middle = this.stage.viewport.project(new Vector2(x + 150, 550));
		return new int[] { Math.round(middle.x), Math.round(1080 - middle.y) };
	}

	private void finger(final int id, final Action action, final int[] at, final int right, final long time) {
		this.clock.set(time);
		this.router.post(new PointerEvent(id, PointerEvent.Tool.FINGER, action, at[0] + right, at[1], 0, 1, 10, 0, time));
		this.router.drain();
	}

	private void nothingHeld() {
		assertNull(TestObjects.get(this.menu, "mouseDownUIFrame"), "a button is still down");
	}

	@Test
	void aTapPresses() {
		finger(0, Action.DOWN, this.first, 0, 1000);
		finger(0, Action.UP, this.first, 0, 1050);
		assertEquals(List.of("first"), this.pressed);
		nothingHeld();
	}

	@Test
	void twoFingersThatPanPressNothing() {
		finger(0, Action.DOWN, this.first, -60, 1000);
		finger(1, Action.DOWN, this.first, 60, 1010);
		for (int moved = 5; moved <= 30; moved += 5) {
			finger(0, Action.MOVE, this.first, moved - 60, 1010 + moved);
			finger(1, Action.MOVE, this.first, moved + 60, 1010 + moved);
		}
		finger(0, Action.UP, this.first, -30, 1200);
		finger(1, Action.UP, this.first, 90, 1210);
		assertEquals(List.of(), this.pressed);
		nothingHeld();
	}

	@Test
	void aDragThatTheSystemTakesForAPalmPressesNothingAndLetsGo() {
		finger(0, Action.DOWN, this.first, 0, 1000);
		finger(0, Action.MOVE, this.first, 40, 1050);
		finger(0, Action.CANCEL, this.first, 40, 1100);
		assertEquals(List.of(), this.pressed);
		nothingHeld();
		finger(0, Action.DOWN, this.second, 0, 2000);
		finger(0, Action.UP, this.second, 0, 2050);
		assertEquals(List.of("second"), this.pressed);
	}

	@Test
	void aSecondFingerSoonAfterADragBeganLetsGo() {
		finger(0, Action.DOWN, this.first, 0, 1000);
		finger(0, Action.MOVE, this.first, 40, 1030);
		finger(1, Action.DOWN, this.second, 0, 1050);
		nothingHeld();
		finger(1, Action.UP, this.second, 0, 1200);
		finger(0, Action.UP, this.first, 40, 1210);
		assertEquals(List.of(), this.pressed);
	}

	/** The pen is a mouse there; held still it gives no right click in a menu, and a palm's end lets go of the button. */
	@Test
	void thePenUnderTheMouseScheme() {
		this.router.setScheme(ControlScheme.MOUSE_KEYBOARD);
		this.router.drain();
		pen(Action.DOWN, 1000);
		pen(Action.MOVE, 2500);
		assertEquals(List.of(), this.pressed);
		pen(Action.UP, 2600);
		assertEquals(List.of("first"), this.pressed);
		pen(Action.DOWN, 4000);
		pen(Action.CANCEL, 4050);
		assertEquals(List.of("first"), this.pressed);
		nothingHeld();
	}

	private void pen(final Action action, final long time) {
		this.clock.set(time);
		this.router.post(new PointerEvent(0, PointerEvent.Tool.STYLUS, action, this.first[0], this.first[1], 0, 1, 1, 0,
				time));
		this.router.drain();
	}

	/** Under the mouse and keyboard scheme the fingers come as mouse buttons, one for each finger. */
	@Test
	void twoFingersPressNothingAsMouseButtonsEither() {
		this.screen.touchDown(this.first[0], this.first[1], 0, Input.Buttons.LEFT);
		this.screen.touchDown(this.second[0], this.second[1], 1, Input.Buttons.LEFT);
		this.screen.touchDragged(this.first[0] + 5, this.first[1], 0);
		this.screen.touchUp(this.second[0], this.second[1], 1, Input.Buttons.LEFT);
		this.screen.touchUp(this.first[0], this.first[1], 0, Input.Buttons.LEFT);
		assertEquals(List.of(), this.pressed);
		nothingHeld();
		this.screen.touchDown(this.first[0], this.first[1], 0, Input.Buttons.LEFT);
		this.screen.touchCancelled(this.first[0], this.first[1], 0, Input.Buttons.LEFT);
		nothingHeld();
		this.screen.touchDown(this.first[0], this.first[1], 1, Input.Buttons.LEFT);
		this.screen.touchUp(this.first[0], this.first[1], 1, Input.Buttons.LEFT);
		assertEquals(List.of("first"), this.pressed);
	}
}
