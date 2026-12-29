package com.etheller.warsmash.input.touch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputProcessor;

/** The ring and the bar of the Hero Arena scheme through the router: their fingers never reach the gestures. */
class HeroArenaRouterTest {
	private final AtomicLong clock = new AtomicLong();
	private final List<String> calls = new ArrayList<>();
	private final List<float[]> scrolls = new ArrayList<>();
	private int barSlot = -1;
	private boolean ringShown = true;
	private float minimapTop = 10_000;
	/** The console of the scheme covers the screen right of this x. */
	private float hudLeft = Float.MAX_VALUE;
	private boolean activeCommand;
	private Object screen;
	private Input savedInput;
	private TouchInputRouter router;

	@BeforeEach
	void setUp() {
		this.screen = Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { InputProcessor.class, TouchTarget.class }, (proxy, method, args) -> {
					switch (method.getName()) {
					case "touchRing":
						if (!this.ringShown) {
							return false;
						}
						final float[] out = (float[]) args[0];
						out[0] = 200;
						out[1] = 500;
						out[2] = 100;
						return true;
					case "touchMinimapBox": {
						final float[] box = (float[]) args[0];
						box[0] = 0;
						box[1] = this.minimapTop;
						box[2] = 250;
						box[3] = 800;
						return true;
					}
					case "touchArenaSlotAt":
						return this.barSlot;
					case "touchArenaHud": {
						final PointerEvent.Action action = (PointerEvent.Action) args[0];
						if ((action == PointerEvent.Action.DOWN) && ((Float) args[2] < this.hudLeft)) {
							return false;
						}
						this.calls.add("hud " + action);
						return true;
					}
					case "hasActiveCommand":
						return this.activeCommand;
					case "touchArenaHold":
						this.calls.add("hold" + args[0]);
						return null;
					case "touchArenaTap":
						this.calls.add("tap" + args[0]);
						return null;
					case "touchCenterOnHero":
						this.calls.add("center");
						return null;
					case "touchStick":
						this.scrolls.add(new float[] { (Float) args[0], (Float) args[1], (Boolean) args[2] ? 1 : 0 });
						return null;
					case "pointKindAt":
						return PointKind.ENEMY;
					case "hasOrderableSelection":
						return true;
					case "selectionRoles":
						return TapOrders.MOVABLE | TapOrders.ARMY;
					case "touchDown":
					case "touchUp":
						this.calls.add(method.getName());
						return false;
					default:
						final Class<?> type = method.getReturnType();
						if (type == boolean.class) {
							return false;
						}
						if (type == int.class) {
							return -1;
						}
						return null;
					}
				});
		this.savedInput = Gdx.input;
		Gdx.input = (Input) Proxy.newProxyInstance(Input.class.getClassLoader(), new Class<?>[] { Input.class },
				(proxy, method, args) -> {
					if (method.getName().equals("getInputProcessor")) {
						return this.screen;
					}
					final Class<?> type = method.getReturnType();
					return type == boolean.class ? (Object) false
							: type == int.class ? (Object) 0 : type == float.class ? (Object) 0f
									: type == long.class ? (Object) 0L : null;
				});
	}

	@AfterEach
	void tearDown() {
		Gdx.input = this.savedInput;
		TouchInputRouter.install(null);
	}

	private void start(final TouchLayout layout) {
		final TouchSettings d = TouchSettings.defaults(1f, ControlScheme.TOUCH);
		this.router = new TouchInputRouter(new TouchSettings(d.tapSlopPx, d.penSlopPx, d.tapMaxMs, d.longPressMs,
				d.twoFingerWindowMs, d.twoFingerTapMs, d.pinchStartRatio, d.pinchStepRatio, d.buildAimOffsetPx,
				d.ghostTapRadiusPx, d.palmTouchMajorPx, d.penFingerPolicy, d.palmRejection, ControlScheme.TOUCH, 250,
				32), this.clock::get, false);
		TouchInputRouter.install(this.router);
		this.router.setTouchLayout(layout);
	}

	private void send(final int pointer, final PointerEvent.Action action, final float x, final float y,
			final long time) {
		this.clock.set(time);
		this.router.post(new PointerEvent(pointer, PointerEvent.Tool.FINGER, action, x, y, 0, 1, 10, 0, time));
		this.router.drain();
	}

	@Test
	void aFingerOnTheRingPushesTheCameraAndGivesNoOrder() {
		start(TouchLayout.HERO_ARENA);
		send(0, PointerEvent.Action.DOWN, 230, 500, 1000);
		assertTrue(TouchInputRouter.ringHeld());
		// the lean is measured from where the finger landed, a whole radius to the right is the full push
		send(0, PointerEvent.Action.MOVE, 330, 500, 1050);
		send(0, PointerEvent.Action.MOVE, 330, 500, 1100);
		assertFalse(this.scrolls.isEmpty());
		final float[] last = this.scrolls.get(this.scrolls.size() - 1);
		assertEquals(1f, last[0], 0.01f);
		assertEquals(0f, last[1], 0.01f);
		send(0, PointerEvent.Action.UP, 330, 500, 1200);
		assertFalse(TouchInputRouter.ringHeld());
		final float[] release = this.scrolls.get(this.scrolls.size() - 1);
		assertEquals(0f, release[2], 0f, "the game is told the stick let go");
		assertEquals(List.of(), this.calls);
	}

	@Test
	void aTapOnTheRingBringsTheCameraBackToTheHeroAndPushesNothing() {
		start(TouchLayout.HERO_ARENA);
		send(0, PointerEvent.Action.DOWN, 205, 505, 1000);
		send(0, PointerEvent.Action.UP, 205, 505, 1100);
		assertEquals(List.of("center"), this.calls);
		assertTrue(this.scrolls.isEmpty());
	}

	@Test
	void aSecondContactOnTheHeldStickReachesNothing() {
		start(TouchLayout.HERO_ARENA);
		send(0, PointerEvent.Action.DOWN, 230, 500, 1000);
		send(1, PointerEvent.Action.DOWN, 150, 550, 1010);
		send(1, PointerEvent.Action.MOVE, 150, 560, 1030);
		send(1, PointerEvent.Action.UP, 150, 560, 1060);
		send(0, PointerEvent.Action.UP, 230, 500, 1100);
		assertEquals(List.of("center"), this.calls);
		assertFalse(TouchInputRouter.ringHeld());
		// the finger's number is free again
		send(1, PointerEvent.Action.DOWN, 900, 300, 2000);
		send(1, PointerEvent.Action.UP, 900, 300, 2050);
		assertTrue(this.calls.contains("touchDown"), this.calls.toString());
	}

	@Test
	void aStickThatLiesOverTheMinimapReachesFartherThere() {
		start(TouchLayout.HERO_ARENA);
		// the ring is at 200, 500 with a radius of 100; its margin ends at 625
		this.minimapTop = 580;
		send(0, PointerEvent.Action.DOWN, 200, 645, 1000);
		assertTrue(TouchInputRouter.ringHeld());
		send(0, PointerEvent.Action.MOVE, 200, 750, 1050);
		send(0, PointerEvent.Action.UP, 200, 750, 1400);
		assertFalse(this.calls.contains("touchDown"), this.calls.toString());
		// farther out on the minimap is the minimap's
		send(0, PointerEvent.Action.DOWN, 200, 660, 2000);
		assertFalse(TouchInputRouter.ringHeld());
		send(0, PointerEvent.Action.UP, 200, 660, 2050);
		// a stick that does not lie over it claims no more than its margin
		this.minimapTop = 610;
		send(0, PointerEvent.Action.DOWN, 200, 645, 3000);
		assertFalse(TouchInputRouter.ringHeld());
		send(0, PointerEvent.Action.UP, 200, 645, 3050);
	}

	@Test
	void theRingKeepsTheFingerButTheOtherFingerGivesItsOrder() {
		start(TouchLayout.HERO_ARENA);
		send(0, PointerEvent.Action.DOWN, 230, 500, 1000);
		send(1, PointerEvent.Action.DOWN, 900, 300, 1010);
		send(1, PointerEvent.Action.UP, 900, 300, 1060);
		send(0, PointerEvent.Action.UP, 230, 500, 1300);
		send(0, PointerEvent.Action.HOVER_EXIT, 0, 0, 2000);
		assertTrue(this.calls.contains("touchDown"), "the other finger tapped the world: " + this.calls);
		assertFalse(this.calls.contains("center"));
	}

	@Test
	void aFingerThatRestsOnAHeroOfTheBarOnlyHoldsItsTip() {
		start(TouchLayout.HERO_ARENA);
		this.barSlot = 3;
		send(0, PointerEvent.Action.DOWN, 900, 40, 1000);
		send(0, PointerEvent.Action.UP, 900, 40, 1600);
		assertEquals(List.of("hold3", "hold-1"), this.calls);
	}

	@Test
	void aShortTapOnAHeroOfTheBarTapsThatHeroAndPushesNothing() {
		start(TouchLayout.HERO_ARENA);
		this.barSlot = 3;
		send(0, PointerEvent.Action.DOWN, 900, 40, 1000);
		send(0, PointerEvent.Action.UP, 900, 40, 1060);
		assertEquals(List.of("hold3", "hold-1", "tap3"), this.calls);
	}

	@Test
	void aFingerOnTheConsoleStaysWithItAndReachesNoGesture() {
		start(TouchLayout.HERO_ARENA);
		this.hudLeft = 1500;
		send(0, PointerEvent.Action.DOWN, 1700, 900, 1000);
		send(0, PointerEvent.Action.MOVE, 1200, 600, 1050);
		send(0, PointerEvent.Action.UP, 1200, 600, 1100);
		send(0, PointerEvent.Action.HOVER_EXIT, 0, 0, 2000);
		assertEquals(List.of("hud DOWN", "hud MOVE", "hud UP"), this.calls);
	}

	@Test
	void aSpellPickedOnTheConsoleIsCastByTheNextTapOnTheWorld() {
		start(TouchLayout.HERO_ARENA);
		this.hudLeft = 1500;
		send(0, PointerEvent.Action.DOWN, 1700, 900, 1000);
		send(0, PointerEvent.Action.UP, 1700, 900, 1050);
		// The console's button started the aiming; the next finger on the world is the target's click.
		this.activeCommand = true;
		send(1, PointerEvent.Action.DOWN, 800, 300, 1300);
		send(1, PointerEvent.Action.UP, 800, 300, 1350);
		send(1, PointerEvent.Action.HOVER_EXIT, 0, 0, 2000);
		assertEquals(List.of("hud DOWN", "hud UP", "touchDown", "touchUp"), this.calls);
	}

	@Test
	void theConsoleAndTheStickTakeTwoFingersAtOnce() {
		start(TouchLayout.HERO_ARENA);
		this.hudLeft = 1500;
		send(0, PointerEvent.Action.DOWN, 230, 500, 1000);
		send(1, PointerEvent.Action.DOWN, 1700, 900, 1010);
		assertTrue(TouchInputRouter.ringHeld());
		send(0, PointerEvent.Action.MOVE, 330, 500, 1050);
		send(1, PointerEvent.Action.UP, 1700, 900, 1060);
		send(0, PointerEvent.Action.UP, 330, 500, 1200);
		assertEquals(List.of("hud DOWN", "hud UP"), this.calls);
		assertFalse(this.scrolls.isEmpty());
	}

	@Test
	void aFingerThatLeavesTheHeroBeforeLiftingTapsNothing() {
		assertFalse(TouchInputRouter.isArenaTap(true, 3, 4, 50, 350));
		assertFalse(TouchInputRouter.isArenaTap(true, 3, -1, 50, 350));
		assertFalse(TouchInputRouter.isArenaTap(false, 3, 3, 50, 350));
		assertTrue(TouchInputRouter.isArenaTap(true, 3, 3, 50, 350));
	}

	@Test
	void otherSchemesLeaveTheRingAndTheBarAlone() {
		start(TouchLayout.SMART);
		this.barSlot = 3;
		send(0, PointerEvent.Action.DOWN, 230, 500, 1000);
		assertFalse(TouchInputRouter.ringHeld());
		send(0, PointerEvent.Action.UP, 230, 500, 1060);
		assertFalse(this.calls.contains("center"));
		assertFalse(this.calls.contains("hold3"));
		assertTrue(this.scrolls.isEmpty());
	}

	@Test
	void theRingLetsGoWhenTheGameTakesTheControlAway() {
		start(TouchLayout.HERO_ARENA);
		send(0, PointerEvent.Action.DOWN, 230, 500, 1000);
		assertTrue(TouchInputRouter.ringHeld());
		this.ringShown = false;
		send(0, PointerEvent.Action.MOVE, 300, 500, 1400);
		assertFalse(TouchInputRouter.ringHeld());
	}

	@Test
	void changingTheSchemeLetsGoOfTheRing() {
		start(TouchLayout.HERO_ARENA);
		send(0, PointerEvent.Action.DOWN, 230, 500, 1000);
		this.router.setTouchLayout(TouchLayout.SMART);
		assertFalse(TouchInputRouter.ringHeld());
	}
}
