package com.etheller.warsmash.input.touch;

import static org.junit.jupiter.api.Assertions.*;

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

/**
 * Whole path from platform pointer events through the router to the screen that owns libGDX input, with a recording
 * screen in place of the game, so that the order and pen button settings are checked as the player meets them.
 */
class TouchRouterFlowTest {
	private static final class Screen implements InputProcessor, TouchTarget {
		final List<String> calls = new ArrayList<>();
		PointKind kind = PointKind.GROUND;
		boolean orderable = true;
		int roles;
		boolean activeCommand;
		boolean ringShown = true;
		int centered;
		boolean autocast;
		boolean amountField;
		/** Moves and the end of the finger's hover, only noted by the tests that ask for them. */
		List<String> hovers = new ArrayList<>();
		final List<String> points = new ArrayList<>();
		final List<float[]> sticks = new ArrayList<>();
		boolean heroAlive = true;
		/** Like the game: a left click on the world with a spell picked casts it and the spell is no longer picked. */
		boolean castClearsCommand;

		private static String name(final int button) {
			return button == Input.Buttons.LEFT ? "L" : button == Input.Buttons.RIGHT ? "R"
					: button == Input.Buttons.MIDDLE ? "M" : "?";
		}

		String lastMove;
		String lastMoveBeforeUp;

		private String keys() {
			return VirtualModifiers.isShiftDown() ? "+shift" : "";
		}

		@Override
		public boolean touchDown(final int screenX, final int screenY, final int pointer, final int button) {
			this.calls.add("down" + name(button) + this.keys());
			this.points.add(screenX + "," + screenY);
			if (this.castClearsCommand && (button == Input.Buttons.LEFT) && (screenX < 1500)) {
				this.activeCommand = false;
			}
			return false;
		}

		@Override
		public boolean touchUp(final int screenX, final int screenY, final int pointer, final int button) {
			this.lastMoveBeforeUp = this.lastMove;
			this.calls.add("up" + name(button) + this.keys());
			return false;
		}

		@Override
		public boolean touchDragged(final int screenX, final int screenY, final int pointer) {
			this.lastMove = "dragged " + screenX + "," + screenY;
			return false;
		}

		@Override
		public boolean mouseMoved(final int screenX, final int screenY) {
			this.lastMove = "moved " + screenX + "," + screenY;
			this.hovers.add(screenX + "," + screenY + " after " + this.calls.size());
			return false;
		}

		@Override
		public boolean keyDown(final int keycode) {
			return false;
		}

		@Override
		public boolean keyUp(final int keycode) {
			return false;
		}

		@Override
		public boolean keyTyped(final char character) {
			return false;
		}

		@Override
		public boolean scrolled(final float amountX, final float amountY) {
			this.calls.add("scroll" + amountY);
			return false;
		}

		@Override
		public boolean touchCancelled(final int screenX, final int screenY, final int pointer, final int button) {
			return false;
		}

		@Override
		public PointKind pointKindAt(final int screenX, final int screenY) {
			return screenX >= 1500 ? PointKind.INTERFACE : this.kind;
		}

		@Override
		public int selectionRoles() {
			return this.roles;
		}

		@Override
		public boolean hasOrderableSelection() {
			return this.orderable;
		}

		@Override
		public boolean hasActiveCommand() {
			return this.activeCommand;
		}

		@Override
		public boolean touchRing(final float[] out) {
			out[0] = 200;
			out[1] = 500;
			out[2] = 100;
			return this.ringShown;
		}

		@Override
		public void touchCenterOnHero() {
			this.centered++;
		}

		@Override
		public void touchStick(final float right, final float up, final boolean held) {
			this.sticks.add(new float[] { right, up, held ? 1 : 0 });
		}

		@Override
		public boolean touchSelectArenaHero() {
			this.calls.add("hero");
			return this.heroAlive;
		}

		@Override
		public boolean isPlacingBuilding() {
			return false;
		}

		@Override
		public boolean isOverClickableUi(final int screenX, final int screenY) {
			// the command card of these tests is on the right
			return screenX >= 1500;
		}

		@Override
		public boolean isOverInventorySlot(final int screenX, final int screenY) {
			return false;
		}

		@Override
		public boolean isOverAutocastButton(final int screenX, final int screenY) {
			return this.autocast && (screenX >= 1500);
		}

		@Override
		public boolean isOverAmountField(final int screenX, final int screenY) {
			return this.amountField && (screenX >= 1500);
		}

		@Override
		public boolean screenToWorld(final int screenX, final int screenY, final float[] out) {
			return true;
		}

		@Override
		public void worldToScreen(final float[] world, final float[] out) {
		}

		@Override
		public int touchOverlaySlotAt(final int screenX, final int screenY) {
			return -1;
		}

		@Override
		public void selectControlGroupSlot(final int slot) {
		}

		@Override
		public void assignControlGroupSlot(final int slot, final boolean add) {
		}

		@Override
		public void cancelPointerDrag() {
		}

		@Override
		public void endTouchHover() {
			this.hovers.add("end");
		}

		@Override
		public boolean skipCinematic() {
			return false;
		}
	}

	private final AtomicLong clock = new AtomicLong();
	private final Screen screen = new Screen();
	private Input savedInput;
	private TouchInputRouter router;

	@BeforeEach
	void setUp() {
		this.savedInput = Gdx.input;
		Gdx.input = (Input) Proxy.newProxyInstance(Input.class.getClassLoader(), new Class<?>[] { Input.class },
				(proxy, method, args) -> {
					if (method.getName().equals("getInputProcessor")) {
						return this.screen;
					}
					final Class<?> type = method.getReturnType();
					if (type == boolean.class) {
						return false;
					}
					if (type == int.class) {
						return 0;
					}
					if (type == float.class) {
						return 0f;
					}
					if (type == long.class) {
						return 0L;
					}
					return null;
				});
	}

	@AfterEach
	void tearDown() {
		Gdx.input = this.savedInput;
		TouchInputRouter.install(null);
	}

	private void start(final ControlScheme scheme) {
		final TouchSettings d = TouchSettings.defaults(1f, scheme);
		this.router = new TouchInputRouter(new TouchSettings(d.tapSlopPx, d.penSlopPx, d.tapMaxMs, d.longPressMs,
				d.twoFingerWindowMs, d.twoFingerTapMs, d.pinchStartRatio, d.pinchStepRatio, d.buildAimOffsetPx,
				d.ghostTapRadiusPx, d.palmTouchMajorPx, d.penFingerPolicy, d.palmRejection, scheme, 250, 32),
				this.clock::get, false);
		TouchInputRouter.install(this.router);
	}

	private void startDoubleTap() {
		start(ControlScheme.TOUCH);
		this.router.setTouchLayout(TouchLayout.DOUBLE_TAP);
	}

	private void send(final PointerEvent.Tool tool, final PointerEvent.Action action, final float x, final float y,
			final int buttons, final long time) {
		this.clock.set(time);
		this.router.post(new PointerEvent(0, tool, action, x, y, buttons, 1, 10, 0, time));
		this.router.drain();
	}

	private void idle(final long time) {
		this.clock.set(time);
		this.router.drain();
	}

	private void finger(final PointerEvent.Action action, final long time) {
		send(PointerEvent.Tool.FINGER, action, 100, 100, 0, time);
	}

	@Test
	void doubleTapOnGroundGivesTheRightClick() {
		startDoubleTap();
		finger(PointerEvent.Action.DOWN, 1000);
		finger(PointerEvent.Action.UP, 1060);
		finger(PointerEvent.Action.DOWN, 1200);
		finger(PointerEvent.Action.UP, 1250);
		idle(2000);
		assertEquals(List.of("downL", "upL", "downR", "upR"), this.screen.calls);
	}

	@Test
	void doubleTapWhoseSecondTapLastsPastTheWindowStillGivesTheRightClick() {
		startDoubleTap();
		finger(PointerEvent.Action.DOWN, 1000);
		finger(PointerEvent.Action.UP, 1060);
		idle(1130);
		finger(PointerEvent.Action.DOWN, 1200);
		idle(1260);
		idle(1300);
		finger(PointerEvent.Action.UP, 1340);
		idle(2000);
		assertEquals(List.of("downL", "upL", "downR", "upR"), this.screen.calls);
	}

	@Test
	void doubleTapOnAnEnemyWhoseSecondTapLastsPastTheWindowGivesTheRightClick() {
		startDoubleTap();
		this.screen.kind = PointKind.ENEMY;
		finger(PointerEvent.Action.DOWN, 1000);
		finger(PointerEvent.Action.UP, 1060);
		idle(1130);
		finger(PointerEvent.Action.DOWN, 1200);
		idle(1260);
		idle(1300);
		finger(PointerEvent.Action.UP, 1340);
		idle(2000);
		assertEquals(List.of("downR", "upR"), this.screen.calls);
	}

	@Test
	void doubleTapOnAnOwnUnitStaysTwoLeftClicksWithAnOrderableSelection() {
		start(ControlScheme.TOUCH);
		this.screen.kind = PointKind.OWN_UNIT;
		finger(PointerEvent.Action.DOWN, 1000);
		finger(PointerEvent.Action.UP, 1060);
		finger(PointerEvent.Action.DOWN, 1150);
		finger(PointerEvent.Action.UP, 1210);
		idle(2000);
		assertEquals(List.of("downL", "upL", "downL", "upL"), this.screen.calls);
	}

	@Test
	void doubleTapOnAnOwnUnitWhoseSecondTapLastsPastTheWindowStaysTwoLeftClicks() {
		start(ControlScheme.TOUCH);
		this.screen.kind = PointKind.OWN_UNIT;
		finger(PointerEvent.Action.DOWN, 1000);
		finger(PointerEvent.Action.UP, 1060);
		idle(1130);
		finger(PointerEvent.Action.DOWN, 1200);
		idle(1300);
		finger(PointerEvent.Action.UP, 1340);
		idle(2000);
		assertEquals(List.of("downL", "upL", "downL", "upL"), this.screen.calls);
	}

	@Test
	void doubleTapOnAnEnemyGivesOnlyTheRightClick() {
		startDoubleTap();
		this.screen.kind = PointKind.ENEMY;
		finger(PointerEvent.Action.DOWN, 1000);
		finger(PointerEvent.Action.UP, 1060);
		finger(PointerEvent.Action.DOWN, 1200);
		finger(PointerEvent.Action.UP, 1250);
		idle(2000);
		assertEquals(List.of("downR", "upR"), this.screen.calls);
	}

	private void pen(final PointerEvent.Action action, final int buttons, final long time) {
		send(PointerEvent.Tool.STYLUS, action, 100, 100, buttons, time);
	}

	@Test
	void penTapWithTheButtonHeldIsTheRightClick() {
		start(ControlScheme.TOUCH);
		pen(PointerEvent.Action.HOVER_MOVE, 32, 1000);
		pen(PointerEvent.Action.DOWN, 32, 1010);
		pen(PointerEvent.Action.UP, 32, 1060);
		assertEquals(List.of("downR", "upR"), this.screen.calls);
	}

	@Test
	void penTapWithTheButtonReleasedJustBeforeLiftingIsStillTheRightClick() {
		start(ControlScheme.TOUCH);
		pen(PointerEvent.Action.DOWN, 32, 1010);
		pen(PointerEvent.Action.MOVE, 32, 1030);
		pen(PointerEvent.Action.UP, 0, 1060);
		assertEquals(List.of("downR", "upR"), this.screen.calls);
	}

	@Test
	void penTapWithTheButtonOnAnEnemyOrdersAtOnce() {
		start(ControlScheme.TOUCH);
		this.screen.kind = PointKind.ENEMY;
		pen(PointerEvent.Action.DOWN, 32, 1010);
		pen(PointerEvent.Action.UP, 32, 1060);
		idle(2000);
		assertEquals(List.of("downR", "upR"), this.screen.calls);
	}

	@Test
	void penTapWithoutTheButtonFollowsTheTouchLayoutLikeAFinger() {
		startDoubleTap();
		this.screen.kind = PointKind.ENEMY;
		pen(PointerEvent.Action.DOWN, 0, 1010);
		pen(PointerEvent.Action.UP, 0, 1060);
		assertEquals(List.of(), this.screen.calls);
		pen(PointerEvent.Action.DOWN, 0, 1200);
		pen(PointerEvent.Action.UP, 0, 1250);
		idle(2000);
		assertEquals(List.of("downR", "upR"), this.screen.calls);
	}

	@Test
	void penButtonIsNoShiftOrCtrlKey() {
		start(ControlScheme.TOUCH);
		pen(PointerEvent.Action.HOVER_MOVE, 0, 1000);
		pen(PointerEvent.Action.BUTTONS, 32, 1100);
		assertFalse(VirtualModifiers.isShiftDown());
	}

	@Test
	void penButtonWithTheMouseSchemeIsTheRightButton() {
		start(ControlScheme.MOUSE_KEYBOARD);
		pen(PointerEvent.Action.DOWN, 2, 1010);
		pen(PointerEvent.Action.UP, 2, 1060);
		assertEquals(List.of("downR", "upR"), this.screen.calls);
	}

	@Test
	void penTipWithTheMouseSchemeIsAnImmediateLeftClick() {
		start(ControlScheme.MOUSE_KEYBOARD);
		this.screen.kind = PointKind.ENEMY;
		pen(PointerEvent.Action.DOWN, 0, 1010);
		pen(PointerEvent.Action.UP, 0, 1060);
		assertEquals(List.of("downL", "upL"), this.screen.calls);
	}

	@Test
	void penHeldStillWithTheMouseSchemeGivesARightClickWithoutAButton() {
		start(ControlScheme.MOUSE_KEYBOARD);
		pen(PointerEvent.Action.DOWN, 0, 1010);
		idle(1400);
		pen(PointerEvent.Action.UP, 0, 1450);
		assertEquals(List.of("downL", "downR", "upR"), this.screen.calls);
	}

	@Test
	void aPenGoesBeforeTheHandThatCameDownFirst() {
		startWithoutMouse();
		finger(PointerEvent.Action.DOWN, 1000);
		pen(PointerEvent.Action.DOWN, 0, 1100);
		pen(PointerEvent.Action.UP, 0, 1150);
		idle(2000);
		assertEquals(List.of("downL", "downL", "upL"), this.screen.calls);
	}

	@Test
	void aHandBesideThePenGivesNoClick() {
		startWithoutMouse();
		pen(PointerEvent.Action.HOVER_MOVE, 0, 1000);
		finger(PointerEvent.Action.DOWN, 1100);
		idle(1900);
		finger(PointerEvent.Action.UP, 1950);
		assertEquals(List.of(), this.screen.calls);
	}

	private void startWithoutMouse() {
		start(ControlScheme.MOUSE_KEYBOARD);
		this.router.setMouseAttached(false);
	}

	private void fingerAt(final PointerEvent.Action action, final float x, final long time) {
		send(PointerEvent.Tool.FINGER, action, x, 100, 0, time);
	}

	@Test
	void fingersAreTakenFromTheMouseSchemeOnlyWithoutAMouse() {
		start(ControlScheme.MOUSE_KEYBOARD);
		assertFalse(this.router.takesFingers());
		this.router.setMouseAttached(false);
		assertTrue(this.router.takesFingers());
		this.router.setMouseAttached(true);
		assertFalse(this.router.takesFingers());
		this.router.setScheme(ControlScheme.TOUCH);
		assertTrue(this.router.takesFingers());
	}

	@Test
	void aTapWithTheMouseSchemeAndNoMouseIsALeftClickUnderAPointer() {
		startWithoutMouse();
		finger(PointerEvent.Action.DOWN, 1000);
		assertTrue(VirtualCursor.isFingerInput());
		finger(PointerEvent.Action.UP, 1060);
		idle(2000);
		assertEquals(List.of("downL", "upL"), this.screen.calls);
		assertEquals(List.of("100,100 after 0", "end"), this.screen.hovers);
	}

	@Test
	void aFingerHeldOnTheWorldWithTheMouseSchemeAndNoMouseGivesTheOrder() {
		startWithoutMouse();
		finger(PointerEvent.Action.DOWN, 1000);
		idle(1600);
		finger(PointerEvent.Action.UP, 1700);
		assertEquals(List.of("downL", "downR", "upR"), this.screen.calls);
	}

	@Test
	void aFingerHeldAfterItGaveACommandItsTargetGivesNoSecondOrder() {
		startWithoutMouse();
		this.screen.activeCommand = true;
		this.screen.castClearsCommand = true;
		finger(PointerEvent.Action.DOWN, 1000);
		idle(1600);
		finger(PointerEvent.Action.UP, 1700);
		assertEquals(List.of("downL", "upL"), this.screen.calls);
	}

	@Test
	void aButtonPressedSlowlyWithTheMouseSchemeAndNoMouseIsStillPressed() {
		startWithoutMouse();
		fingerAt(PointerEvent.Action.DOWN, 1600, 1000);
		idle(1600);
		fingerAt(PointerEvent.Action.UP, 1600, 1700);
		assertEquals(List.of("downL", "upL"), this.screen.calls);
		this.screen.calls.clear();
		this.screen.autocast = true;
		fingerAt(PointerEvent.Action.DOWN, 1600, 2000);
		idle(2600);
		fingerAt(PointerEvent.Action.UP, 1600, 2700);
		assertEquals(List.of("downL", "downR", "upR"), this.screen.calls);
	}

	@Test
	void aLongPressOnATradeAmountLowersItAndOneElsewhereOnTheInterfaceDoesNot() {
		startWithoutMouse();
		fingerAt(PointerEvent.Action.DOWN, 1600, 1000);
		idle(1600);
		fingerAt(PointerEvent.Action.UP, 1600, 1700);
		assertEquals(List.of("downL", "upL"), this.screen.calls);
		this.screen.calls.clear();
		this.screen.amountField = true;
		fingerAt(PointerEvent.Action.DOWN, 1600, 2000);
		idle(2600);
		fingerAt(PointerEvent.Action.UP, 1600, 2700);
		assertEquals(List.of("downL", "downR", "upR"), this.screen.calls);
	}

	@Test
	void aFingerDraggedWithTheMouseSchemeAndNoMouseIsALeftDrag() {
		startWithoutMouse();
		finger(PointerEvent.Action.DOWN, 1000);
		fingerAt(PointerEvent.Action.MOVE, 300, 1100);
		idle(1800);
		fingerAt(PointerEvent.Action.UP, 300, 1900);
		assertEquals(List.of("downL", "upL"), this.screen.calls);
	}

	@Test
	void aMouseThatIsPluggedInTakesTheCursorBackFromTheFinger() {
		startWithoutMouse();
		finger(PointerEvent.Action.DOWN, 1000);
		finger(PointerEvent.Action.UP, 1060);
		assertEquals(100, VirtualCursor.getX());
		this.router.setMouseAttached(true);
		assertFalse(VirtualCursor.isFingerInput());
		assertEquals(0, VirtualCursor.getX());
	}

	@Test
	void theLayoutChosenLaterReachesTheRunningRouter() {
		start(ControlScheme.TOUCH);
		this.router.setTouchLayout(TouchLayout.SMART);
		this.screen.roles = TapOrders.MOVABLE | TapOrders.ARMY;
		this.screen.kind = PointKind.ENEMY;
		finger(PointerEvent.Action.DOWN, 1000);
		finger(PointerEvent.Action.UP, 1060);
		assertEquals(List.of("downR", "upR"), this.screen.calls);
	}

	@Test
	void classicLongPressOnTheGroundGivesTheRightClickWhenTheHoldFires() {
		start(ControlScheme.TOUCH);
		finger(PointerEvent.Action.DOWN, 1000);
		idle(1200);
		assertEquals(List.of(), this.screen.calls);
		idle(1310);
		assertEquals(List.of("downR", "upR"), this.screen.calls);
		finger(PointerEvent.Action.UP, 1500);
		idle(2000);
		assertEquals(List.of("downR", "upR"), this.screen.calls);
	}

	@Test
	void classicLongPressWithThePenGivesTheRightClickToo() {
		start(ControlScheme.TOUCH);
		pen(PointerEvent.Action.DOWN, 0, 1000);
		idle(1310);
		pen(PointerEvent.Action.UP, 0, 1500);
		idle(2000);
		assertEquals(List.of("downR", "upR"), this.screen.calls);
	}

	@Test
	void classicDoubleTapGivesNoOrder() {
		start(ControlScheme.TOUCH);
		finger(PointerEvent.Action.DOWN, 1000);
		finger(PointerEvent.Action.UP, 1060);
		finger(PointerEvent.Action.DOWN, 1200);
		finger(PointerEvent.Action.UP, 1250);
		idle(2000);
		assertEquals(List.of("downL", "upL", "downL", "upL"), this.screen.calls);
		this.screen.calls.clear();
		this.screen.kind = PointKind.ENEMY;
		finger(PointerEvent.Action.DOWN, 3000);
		finger(PointerEvent.Action.UP, 3060);
		assertEquals(List.of("downL", "upL"), this.screen.calls);
		finger(PointerEvent.Action.DOWN, 3200);
		finger(PointerEvent.Action.UP, 3250);
		idle(4000);
		assertEquals(List.of("downL", "upL", "downL", "upL"), this.screen.calls);
	}

	@Test
	void classicDragDrawsTheSelectionBox() {
		start(ControlScheme.TOUCH);
		send(PointerEvent.Tool.FINGER, PointerEvent.Action.DOWN, 100, 100, 0, 1000);
		send(PointerEvent.Tool.FINGER, PointerEvent.Action.MOVE, 160, 140, 0, 1050);
		send(PointerEvent.Tool.FINGER, PointerEvent.Action.MOVE, 300, 260, 0, 1400);
		send(PointerEvent.Tool.FINGER, PointerEvent.Action.UP, 300, 260, 0, 1450);
		idle(2000);
		assertEquals(List.of("downL", "upL"), this.screen.calls);
		assertEquals("100,100", this.screen.points.get(0));
	}

	/** A cursor merely moved onto a unit is over that unit alone, and the box would be forgotten. */
	@Test
	void theBoxIsStillDrawnWhenTheFingerLifts() {
		start(ControlScheme.TOUCH);
		send(PointerEvent.Tool.FINGER, PointerEvent.Action.DOWN, 100, 100, 0, 1000);
		send(PointerEvent.Tool.FINGER, PointerEvent.Action.MOVE, 160, 140, 0, 1050);
		send(PointerEvent.Tool.FINGER, PointerEvent.Action.MOVE, 300, 260, 0, 1400);
		send(PointerEvent.Tool.FINGER, PointerEvent.Action.UP, 300, 260, 0, 1450);
		idle(2000);
		assertEquals(List.of("downL", "upL"), this.screen.calls);
		assertEquals("100,100", this.screen.points.get(0));
		assertTrue(this.screen.lastMoveBeforeUp.startsWith("dragged "), this.screen.lastMoveBeforeUp);
	}

	@Test
	void classicLongPressOnTheInterfaceGivesNoOrder() {
		start(ControlScheme.TOUCH);
		send(PointerEvent.Tool.FINGER, PointerEvent.Action.DOWN, 1600, 100, 0, 1000);
		idle(1310);
		send(PointerEvent.Tool.FINGER, PointerEvent.Action.UP, 1600, 100, 0, 1500);
		idle(2000);
		assertEquals(List.of(), this.screen.calls);
	}

	@Test
	void classicLongPressWithASpellAimsAndCastsWhereItLifts() {
		start(ControlScheme.TOUCH);
		this.screen.activeCommand = true;
		finger(PointerEvent.Action.DOWN, 1000);
		idle(1310);
		finger(PointerEvent.Action.UP, 1500);
		idle(2000);
		assertEquals(List.of("downL", "upL"), this.screen.calls);
	}

	@Test
	void doubleTapAndSmartLongPressesOnTheGroundGiveNoOrder() {
		for (final TouchLayout layout : new TouchLayout[] { TouchLayout.DOUBLE_TAP, TouchLayout.SMART }) {
			start(ControlScheme.TOUCH);
			this.router.setTouchLayout(layout);
			this.screen.calls.clear();
			finger(PointerEvent.Action.DOWN, 1000);
			idle(1310);
			assertFalse(this.screen.calls.contains("downR"), layout + " " + this.screen.calls);
			finger(PointerEvent.Action.UP, 1500);
			idle(2000);
			TouchInputRouter.install(null);
		}
	}

	@Test
	void smartTapOnTheGroundWithBuildingsSelectedSetsTheirRallyPoint() {
		start(ControlScheme.TOUCH);
		this.router.setTouchLayout(TouchLayout.SMART);
		this.screen.roles = TapOrders.RALLY;
		finger(PointerEvent.Action.DOWN, 1000);
		finger(PointerEvent.Action.UP, 1060);
		assertEquals(List.of("downR", "upR"), this.screen.calls);
		this.screen.calls.clear();
		this.screen.kind = PointKind.OWN_UNIT;
		finger(PointerEvent.Action.DOWN, 2000);
		finger(PointerEvent.Action.UP, 2060);
		assertEquals(List.of("downL", "upL"), this.screen.calls);
	}

	@Test
	void smartTapOnTheGroundWithUnitsSelectedKeepsTheUnitOrder() {
		start(ControlScheme.TOUCH);
		this.router.setTouchLayout(TouchLayout.SMART);
		this.screen.roles = TapOrders.MOVABLE | TapOrders.WORKER | TapOrders.RALLY;
		finger(PointerEvent.Action.DOWN, 1000);
		finger(PointerEvent.Action.UP, 1060);
		assertEquals(List.of("downR", "upR"), this.screen.calls);
		this.screen.calls.clear();
		this.screen.roles = TapOrders.MOVABLE | TapOrders.ARMY | TapOrders.RALLY;
		finger(PointerEvent.Action.DOWN, 2000);
		finger(PointerEvent.Action.UP, 2060);
		assertEquals(List.of("downR", "upR"), this.screen.calls);
	}

	@Test
	void doubleTapOnTheGroundWithABuildingSelectedGivesTheRightClick() {
		startDoubleTap();
		this.screen.roles = TapOrders.RALLY;
		finger(PointerEvent.Action.DOWN, 1000);
		finger(PointerEvent.Action.UP, 1060);
		finger(PointerEvent.Action.DOWN, 1200);
		finger(PointerEvent.Action.UP, 1250);
		idle(2000);
		assertEquals(List.of("downL", "upL", "downR", "upR"), this.screen.calls);
	}

	@Test
	void anIniOfTheLongPressSchemeWithoutALayoutStartsOnTheDefaultLayout(@org.junit.jupiter.api.io.TempDir final java.io.File folder)
			throws java.io.IOException {
		final java.io.File ini = new java.io.File(folder, "warsmash.ini");
		java.nio.file.Files.write(ini.toPath(),
				"[Touch]\nTouchScheme=TapHold\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
		final com.etheller.warsmash.launcher.EngineSettings engine = new com.etheller.warsmash.launcher.EngineSettings(
				folder, "p", ini);
		assertEquals(TouchLayout.DOUBLE_TAP, engine.touchLayout());
		final com.etheller.warsmash.units.DataTable table = new com.etheller.warsmash.units.DataTable(
				com.etheller.warsmash.util.StringBundle.EMPTY);
		try (java.io.InputStream stream = new java.io.FileInputStream(ini)) {
			table.readTXT(stream, true);
		}
		final TouchLayout layout = TouchSettings.fromIni(table.get("Touch"), 1f, ControlScheme.TOUCH).touchLayout;
		assertEquals(TouchLayout.DOUBLE_TAP, layout);
		assertTrue(layout.doubleTapOrders() && !layout.longPressOrders());
	}

	@Test
	void theChoicesOfTheOptionsPageReachTheSettingsTheGameStartsWith(@org.junit.jupiter.api.io.TempDir final java.io.File folder)
			throws java.io.IOException {
		final java.io.File ini = new java.io.File(folder, "warsmash.ini");
		java.nio.file.Files.write(ini.toPath(), "[Emulator]\nEnableMusic=1\n\n[Touch]\nTapSlopDp=10\n"
				.getBytes(java.nio.charset.StandardCharsets.UTF_8));
		final com.etheller.warsmash.launcher.EngineSettings engine = new com.etheller.warsmash.launcher.EngineSettings(
				folder, "p", ini);
		engine.setControlScheme(ControlScheme.TOUCH);
		engine.setTouchLayout(TouchLayout.SMART);
		final com.etheller.warsmash.units.DataTable table = new com.etheller.warsmash.units.DataTable(
				com.etheller.warsmash.util.StringBundle.EMPTY);
		try (java.io.InputStream stream = new java.io.FileInputStream(ini)) {
			table.readTXT(stream, true);
		}
		final TouchSettings settings = TouchSettings.fromIni(table.get("Touch"), 2f, ControlScheme.MOUSE_KEYBOARD);
		assertEquals(ControlScheme.TOUCH, settings.controlScheme);
		assertEquals(TouchLayout.SMART, settings.touchLayout);
		assertEquals(TouchLayout.SMART, engine.touchLayout());
		assertEquals(20f, settings.tapSlopPx);
	}

	@Test
	void anOlderIniWithTheRemovedChoicesStillLoads(@org.junit.jupiter.api.io.TempDir final java.io.File folder)
			throws java.io.IOException {
		final java.io.File ini = new java.io.File(folder, "warsmash.ini");
		java.nio.file.Files.write(ini.toPath(),
				"[Touch]\nTouchScheme=TapHold\nPenButton=Drag\nTouchLayout=SingleFinger\n"
						.getBytes(java.nio.charset.StandardCharsets.UTF_8));
		final com.etheller.warsmash.launcher.EngineSettings engine = new com.etheller.warsmash.launcher.EngineSettings(
				folder, "p", ini);
		assertEquals(TouchLayout.DOUBLE_TAP, engine.touchLayout());
		final com.etheller.warsmash.units.DataTable table = new com.etheller.warsmash.units.DataTable(
				com.etheller.warsmash.util.StringBundle.EMPTY);
		try (java.io.InputStream stream = new java.io.FileInputStream(ini)) {
			table.readTXT(stream, true);
		}
		assertEquals(TouchLayout.DOUBLE_TAP,
				TouchSettings.fromIni(table.get("Touch"), 1f, ControlScheme.TOUCH).touchLayout);
		engine.setTouchLayout(TouchLayout.DOUBLE_TAP);
		assertEquals("DoubleTap", engine.touch("TouchLayout", ""));
	}

	private void touch(final int id, final PointerEvent.Action action, final float x, final float y, final long time) {
		this.clock.set(time);
		this.router.post(new PointerEvent(id, PointerEvent.Tool.FINGER, action, x, y, 0, 1, 10, 0, time));
		this.router.drain();
	}

	private void startArena() {
		start(ControlScheme.TOUCH);
		this.router.setTouchLayout(TouchLayout.HERO_ARENA);
		this.screen.roles = TapOrders.MOVABLE | TapOrders.ARMY;
		this.screen.kind = PointKind.ENEMY;
	}

	/** The same tap on the world while the thumb rests on the ring and without the ring: the right finger is unchanged. */
	@Test
	void arenaRingHeldRightTapGivesTheSameOrderAsSmart() {
		start(ControlScheme.TOUCH);
		this.router.setTouchLayout(TouchLayout.SMART);
		this.screen.roles = TapOrders.MOVABLE | TapOrders.ARMY;
		this.screen.kind = PointKind.ENEMY;
		touch(1, PointerEvent.Action.DOWN, 900, 300, 1000);
		touch(1, PointerEvent.Action.UP, 900, 300, 1060);
		final List<String> smart = new ArrayList<>(this.screen.calls);
		this.screen.calls.clear();
		TouchInputRouter.install(null);
		startArena();
		touch(0, PointerEvent.Action.DOWN, 230, 500, 2000);
		touch(0, PointerEvent.Action.MOVE, 300, 500, 2040);
		touch(1, PointerEvent.Action.DOWN, 900, 300, 2100);
		touch(1, PointerEvent.Action.UP, 900, 300, 2160);
		assertEquals(smart, this.screen.calls);
		assertEquals(List.of("downR", "upR"), this.screen.calls);
		touch(0, PointerEvent.Action.UP, 300, 500, 2400);
	}

	@Test
	void arenaRingHeldTapOnAnOwnUnitSelectsLikeSmart() {
		startArena();
		this.screen.kind = PointKind.OTHER;
		this.screen.roles = 0;
		touch(0, PointerEvent.Action.DOWN, 230, 500, 2000);
		touch(1, PointerEvent.Action.DOWN, 900, 300, 2100);
		touch(1, PointerEvent.Action.UP, 900, 300, 2160);
		assertEquals(List.of("downL", "upL"), this.screen.calls);
	}

	@Test
	void arenaGroundTapGivesNoOrderWithOrWithoutTheRing() {
		startArena();
		this.screen.kind = PointKind.GROUND;
		touch(1, PointerEvent.Action.DOWN, 900, 300, 1000);
		touch(1, PointerEvent.Action.UP, 900, 300, 1060);
		touch(0, PointerEvent.Action.DOWN, 230, 500, 2000);
		touch(1, PointerEvent.Action.DOWN, 900, 300, 2100);
		touch(1, PointerEvent.Action.UP, 900, 300, 2160);
		touch(0, PointerEvent.Action.UP, 230, 500, 2400);
		assertEquals(List.of(), this.screen.calls);
	}

	@Test
	void arenaRingHeldCommandCardTapAndTargetTapReachTheGame() {
		startArena();
		touch(0, PointerEvent.Action.DOWN, 230, 500, 2000);
		touch(0, PointerEvent.Action.MOVE, 290, 500, 2050);
		// a spell on the command card, then its target on the world
		touch(1, PointerEvent.Action.DOWN, 1800, 1500, 2100);
		touch(1, PointerEvent.Action.UP, 1800, 1500, 2160);
		this.screen.activeCommand = true;
		touch(2, PointerEvent.Action.DOWN, 900, 300, 2300);
		touch(2, PointerEvent.Action.UP, 900, 300, 2360);
		touch(0, PointerEvent.Action.UP, 290, 500, 2500);
		assertEquals(List.of("downL", "upL", "downL", "upL"), this.screen.calls);
		assertEquals(0, this.screen.centered);
	}

	@Test
	void arenaRingReleasedInTheMiddleOfACastLeavesTheCastAlone() {
		startArena();
		this.screen.activeCommand = true;
		touch(0, PointerEvent.Action.DOWN, 230, 500, 2000);
		touch(0, PointerEvent.Action.MOVE, 290, 500, 2050);
		touch(0, PointerEvent.Action.UP, 290, 500, 2100);
		assertEquals(List.of(), this.screen.calls);
		touch(1, PointerEvent.Action.DOWN, 900, 300, 2300);
		touch(1, PointerEvent.Action.UP, 900, 300, 2360);
		assertEquals(List.of("downL", "upL"), this.screen.calls);
		assertEquals(0, this.screen.centered);
	}

	@Test
	void arenaRingTapCentersAndDragDoesNot() {
		startArena();
		touch(0, PointerEvent.Action.DOWN, 210, 500, 2000);
		touch(0, PointerEvent.Action.UP, 210, 500, 2100);
		assertEquals(1, this.screen.centered);
		touch(0, PointerEvent.Action.DOWN, 210, 500, 3000);
		touch(0, PointerEvent.Action.MOVE, 290, 500, 3050);
		touch(0, PointerEvent.Action.UP, 290, 500, 3100);
		assertEquals(1, this.screen.centered);
		assertEquals(List.of(), this.screen.calls);
	}

	/** A thumb resting anywhere on the ring leans nowhere: no stick, so no order breaks the hero's attack. */
	@Test
	void arenaThumbRestingOffTheMiddleOfTheRingGivesNoStick() {
		startArena();
		touch(0, PointerEvent.Action.DOWN, 290, 520, 2000);
		touch(0, PointerEvent.Action.MOVE, 293, 518, 2300);
		touch(0, PointerEvent.Action.MOVE, 288, 522, 2900);
		assertEquals(0, this.screen.sticks.size());
		touch(0, PointerEvent.Action.MOVE, 230, 520, 3000);
		assertTrue(this.screen.sticks.size() > 0);
		assertTrue(this.screen.sticks.get(0)[0] < 0f, "the thumb slid left from where it landed");
		touch(0, PointerEvent.Action.UP, 230, 520, 3100);
		assertEquals(0f, this.screen.sticks.get(this.screen.sticks.size() - 1)[2], 0f, "the stick let go");
		assertEquals(0, this.screen.centered);
		assertEquals(List.of(), this.screen.calls);
	}

	@Test
	void arenaFingerThatStartsOutsideTheRingIsNeverTakenByItEvenWhenItSlidesOver() {
		startArena();
		touch(0, PointerEvent.Action.DOWN, 600, 500, 2000);
		touch(0, PointerEvent.Action.MOVE, 300, 500, 2050);
		touch(0, PointerEvent.Action.MOVE, 200, 500, 2100);
		assertFalse(TouchInputRouter.ringHeld());
		touch(0, PointerEvent.Action.UP, 200, 500, 2150);
		assertEquals(0, this.screen.centered);
	}

	@Test
	void arenaDoubleTapOnTheRightIsTheSameWithTheRingHeldAsInSmart() {
		start(ControlScheme.TOUCH);
		this.router.setTouchLayout(TouchLayout.SMART);
		this.screen.roles = TapOrders.MOVABLE | TapOrders.ARMY;
		this.screen.kind = PointKind.ENEMY;
		touch(1, PointerEvent.Action.DOWN, 900, 300, 2100);
		touch(1, PointerEvent.Action.UP, 900, 300, 2150);
		touch(1, PointerEvent.Action.DOWN, 900, 300, 2250);
		touch(1, PointerEvent.Action.UP, 900, 300, 2300);
		idle(3000);
		final List<String> smart = new ArrayList<>(this.screen.calls);
		this.screen.calls.clear();
		TouchInputRouter.install(null);
		startArena();
		this.screen.kind = PointKind.ENEMY;
		touch(0, PointerEvent.Action.DOWN, 230, 500, 2000);
		touch(1, PointerEvent.Action.DOWN, 900, 300, 2100);
		touch(1, PointerEvent.Action.UP, 900, 300, 2150);
		touch(1, PointerEvent.Action.DOWN, 900, 300, 2250);
		touch(1, PointerEvent.Action.UP, 900, 300, 2300);
		touch(0, PointerEvent.Action.MOVE, 300, 500, 2400);
		idle(3000);
		touch(0, PointerEvent.Action.UP, 300, 500, 3100);
		assertFalse(smart.isEmpty());
		assertEquals(smart, this.screen.calls);
		assertEquals(0, this.screen.centered);
	}

	/** The stick has been given a push since the last look, and the finger still holds it. */
	private void assertStickDriving(final int before) {
		assertTrue(this.screen.sticks.size() > before, "the stick kept pushing");
		final float[] last = this.screen.sticks.get(this.screen.sticks.size() - 1);
		assertEquals(1f, last[2], 0f, "the stick is still held");
		assertTrue(last[0] > 0, "the stick still leans to the right");
		assertTrue(TouchInputRouter.ringHeld());
	}

	/**
	 * Two fingers at once: the left thumb drives the hero with the stick the whole time while the other finger picks an
	 * area spell on the command card and then its point on the ground; the game gets the button and the point as two
	 * left clicks where the finger was, and the stick never stops.
	 */
	@Test
	void arenaStickKeepsDrivingWhileTheOtherFingerCastsAnAreaSpellOnTheGround() {
		startArena();
		this.screen.kind = PointKind.GROUND;
		touch(0, PointerEvent.Action.DOWN, 230, 500, 2000);
		touch(0, PointerEvent.Action.MOVE, 290, 500, 2050);
		idle(2066);
		int sticks = this.screen.sticks.size();
		assertStickDriving(0);
		touch(1, PointerEvent.Action.DOWN, 1800, 1500, 2100);
		touch(0, PointerEvent.Action.MOVE, 295, 505, 2116);
		touch(1, PointerEvent.Action.UP, 1800, 1500, 2160);
		assertStickDriving(sticks);
		assertEquals(List.of("downL", "upL"), this.screen.calls, "the spell button was pressed");
		this.screen.activeCommand = true;
		sticks = this.screen.sticks.size();
		touch(0, PointerEvent.Action.MOVE, 300, 500, 2200);
		touch(1, PointerEvent.Action.DOWN, 900, 300, 2300);
		touch(0, PointerEvent.Action.MOVE, 305, 495, 2316);
		touch(1, PointerEvent.Action.UP, 900, 300, 2360);
		assertStickDriving(sticks);
		assertEquals(List.of("downL", "upL", "downL", "upL"), this.screen.calls);
		assertEquals(List.of("1800,1500", "900,300"), this.screen.points, "the target is where the finger tapped");
		this.screen.activeCommand = false;
		sticks = this.screen.sticks.size();
		touch(0, PointerEvent.Action.MOVE, 310, 500, 2400);
		idle(2416);
		assertStickDriving(sticks);
		touch(0, PointerEvent.Action.UP, 310, 500, 2500);
		assertEquals(0f, this.screen.sticks.get(this.screen.sticks.size() - 1)[2], 0f, "the stick let go");
		assertEquals(0, this.screen.centered);
	}

	/** A spell picked and then cancelled on the command card: the ground tap after it gives nothing, the stick drives on. */
	@Test
	void arenaStickKeepsDrivingThroughACancelledSpellAndTheGroundTapAfterItGivesNothing() {
		startArena();
		this.screen.kind = PointKind.GROUND;
		touch(0, PointerEvent.Action.DOWN, 230, 500, 2000);
		touch(0, PointerEvent.Action.MOVE, 290, 500, 2050);
		touch(1, PointerEvent.Action.DOWN, 1800, 1500, 2100);
		touch(1, PointerEvent.Action.UP, 1800, 1500, 2160);
		this.screen.activeCommand = true;
		// the cancel button of the command card
		touch(1, PointerEvent.Action.DOWN, 1900, 1600, 2300);
		touch(1, PointerEvent.Action.UP, 1900, 1600, 2360);
		this.screen.activeCommand = false;
		final int sticks = this.screen.sticks.size();
		touch(0, PointerEvent.Action.MOVE, 300, 500, 2400);
		touch(1, PointerEvent.Action.DOWN, 900, 300, 2500);
		touch(1, PointerEvent.Action.UP, 900, 300, 2560);
		idle(2600);
		assertStickDriving(sticks);
		assertEquals(List.of("downL", "upL", "downL", "upL"), this.screen.calls);
		assertEquals(List.of("1800,1500", "1900,1600"), this.screen.points);
		touch(0, PointerEvent.Action.UP, 300, 500, 2700);
	}

	/** With a unit that is not the player's own selected, a tap on an enemy while the stick drives selects the hero, then orders it. */
	@Test
	void arenaEnemyTapWithAForeignSelectionWhileTheStickDrivesSelectsTheHeroAndOrdersIt() {
		startArena();
		this.screen.roles = 0;
		this.screen.kind = PointKind.ENEMY;
		touch(0, PointerEvent.Action.DOWN, 230, 500, 2000);
		touch(0, PointerEvent.Action.MOVE, 290, 500, 2050);
		final int sticks = this.screen.sticks.size();
		touch(1, PointerEvent.Action.DOWN, 900, 300, 2100);
		touch(1, PointerEvent.Action.UP, 900, 300, 2160);
		touch(0, PointerEvent.Action.MOVE, 300, 500, 2200);
		assertStickDriving(sticks);
		assertEquals(List.of("hero", "downR", "upR"), this.screen.calls);
		touch(0, PointerEvent.Action.UP, 300, 500, 2300);
	}

	/**
	 * A finger that rests on the spell's target to see its area, past the long press, while the stick drives: the spell
	 * is cast where it lifts, as after a short tap, and not dropped.
	 */
	@Test
	void arenaSpellTargetHeldStillWhileTheStickDrivesIsCastWhereTheFingerLifts() {
		startArena();
		this.screen.kind = PointKind.GROUND;
		touch(0, PointerEvent.Action.DOWN, 230, 500, 2000);
		touch(0, PointerEvent.Action.MOVE, 290, 500, 2050);
		this.screen.activeCommand = true;
		touch(1, PointerEvent.Action.DOWN, 900, 300, 2100);
		for (long t = 2150; t < 2900; t += 50) {
			touch(0, PointerEvent.Action.MOVE, 290 + ((t / 50) % 2), 500, t);
		}
		final int sticks = this.screen.sticks.size();
		touch(1, PointerEvent.Action.UP, 900, 300, 2900);
		touch(0, PointerEvent.Action.MOVE, 295, 500, 2950);
		assertStickDriving(sticks);
		assertEquals(List.of("downL", "upL"), this.screen.calls);
		assertEquals(List.of("900,300"), this.screen.points);
		touch(0, PointerEvent.Action.UP, 295, 500, 3000);
	}

	/** Resting on the target and then sliding the finger aims on with it, and the spell goes where it lifts. */
	@Test
	void arenaSpellTargetHeldAndThenSlidAimsWithTheFinger() {
		startArena();
		this.screen.kind = PointKind.GROUND;
		this.screen.activeCommand = true;
		touch(1, PointerEvent.Action.DOWN, 900, 300, 2100);
		idle(2900);
		touch(1, PointerEvent.Action.MOVE, 1000, 350, 2950);
		touch(1, PointerEvent.Action.MOVE, 1010, 355, 3000);
		touch(1, PointerEvent.Action.UP, 1010, 355, 3050);
		assertEquals(List.of("downL", "upL"), this.screen.calls);
		assertEquals(List.of("1010,355"), this.screen.points);
	}

	/** The same rest on a spell's target with the Smart scheme casts once, with no select after it. */
	@Test
	void smartSpellTargetHeldStillIsCastOnceWhereTheFingerLifts() {
		start(ControlScheme.TOUCH);
		this.router.setTouchLayout(TouchLayout.SMART);
		this.screen.roles = TapOrders.MOVABLE | TapOrders.ARMY;
		this.screen.kind = PointKind.GROUND;
		this.screen.activeCommand = true;
		this.screen.castClearsCommand = true;
		touch(0, PointerEvent.Action.DOWN, 900, 300, 2100);
		idle(2900);
		touch(0, PointerEvent.Action.UP, 900, 300, 2950);
		idle(3500);
		assertEquals(List.of("downL", "upL"), this.screen.calls);
	}

	/** A rest on the command card while a spell is picked only shows its tip: nothing is cast. */
	@Test
	void spellPickedAndAFingerRestingOnTheCommandCardCastsNothing() {
		startArena();
		this.screen.activeCommand = true;
		touch(1, PointerEvent.Action.DOWN, 1800, 1500, 2100);
		idle(2900);
		touch(1, PointerEvent.Action.UP, 1800, 1500, 2950);
		assertEquals(List.of(), this.screen.calls);
	}

	private SystemMouse touchPad;

	private boolean pad(final PointerEvent.Action action, final int buttons, final float y, final long time) {
		this.clock.set(time);
		final boolean taken = this.touchPad.pressed(action, PointerEvent.Tool.FINGER, buttons, 300, y, time);
		this.router.drain();
		return taken;
	}

	/** A touch pad is a finger to Android, with the mouse as its source; the tip, the clicks and the wheel are a mouse's. */
	@Test
	void aTouchPadIsAMouse() {
		assertTrue(SystemMouse.isMouse(true, PointerEvent.Tool.FINGER));
		assertTrue(SystemMouse.isMouse(false, PointerEvent.Tool.MOUSE));
		assertFalse(SystemMouse.isMouse(false, PointerEvent.Tool.FINGER));
		assertFalse(SystemMouse.isMouse(true, PointerEvent.Tool.STYLUS), "a pen on a drawing tablet");
		for (final ControlScheme scheme : ControlScheme.values()) {
			start(scheme);
			this.touchPad = new SystemMouse(this.router, 64);
			assertFalse(pad(PointerEvent.Action.DOWN, 1, 500, 1000), "a click goes on to libGDX");
			assertFalse(pad(PointerEvent.Action.UP, 0, 500, 1050));

			this.screen.calls.clear();
			assertTrue(pad(PointerEvent.Action.DOWN, 0, 500, 2000));
			assertTrue(pad(PointerEvent.Action.MOVE, 0, 460, 2010));
			assertEquals(List.of(), this.screen.calls);
			assertTrue(pad(PointerEvent.Action.MOVE, 0, 430, 2020));
			assertEquals(List.of("scroll1.0"), this.screen.calls, "two fingers up are the wheel down");
			assertTrue(pad(PointerEvent.Action.MOVE, 0, 570, 2030));
			assertTrue(pad(PointerEvent.Action.UP, 0, 570, 2040));
			assertEquals(List.of("scroll1.0", "scroll-2.0"), this.screen.calls, scheme + "");
		}
	}

	@Test
	void theMouseAndAFingerDoNotShareAPress() {
		start(ControlScheme.TOUCH);
		this.touchPad = new SystemMouse(this.router, 64);
		touch(0, PointerEvent.Action.DOWN, 300, 300, 1000);
		assertTrue(pad(PointerEvent.Action.DOWN, 1, 500, 1100), "the finger has the press");
		touch(0, PointerEvent.Action.UP, 300, 300, 1150);
		assertTrue(pad(PointerEvent.Action.UP, 0, 500, 1200));
		assertFalse(pad(PointerEvent.Action.DOWN, 1, 500, 2000));
		idle(2000);
		this.screen.calls.clear();
		touch(0, PointerEvent.Action.DOWN, 300, 300, 2050);
		touch(0, PointerEvent.Action.UP, 300, 300, 2100);
		idle(3000);
		assertEquals(List.of(), this.screen.calls, "the mouse has the press");
		assertFalse(pad(PointerEvent.Action.UP, 0, 500, 3100));
		touch(0, PointerEvent.Action.DOWN, 300, 300, 4000);
		touch(0, PointerEvent.Action.UP, 300, 300, 4050);
		idle(5000);
		assertEquals(List.of("downL", "upL"), this.screen.calls);
	}

	@Test
	void aFingerWorksAfterAMouseThatNeverToldOfItsRelease() {
		start(ControlScheme.TOUCH);
		this.touchPad = new SystemMouse(this.router, 64);
		assertFalse(pad(PointerEvent.Action.DOWN, 1, 500, 1000));
		this.touchPad.released();
		idle(1500);
		this.screen.calls.clear();
		touch(0, PointerEvent.Action.DOWN, 300, 300, 2000);
		touch(0, PointerEvent.Action.UP, 300, 300, 2050);
		idle(3000);
		assertEquals(List.of("downL", "upL"), this.screen.calls);
	}

	@Test
	void oneCancelledFingerDoesNotFreeTheOther() {
		start(ControlScheme.TOUCH);
		touch(0, PointerEvent.Action.DOWN, 300, 300, 1000);
		touch(1, PointerEvent.Action.DOWN, 600, 300, 1020);
		touch(1, PointerEvent.Action.CANCEL, 600, 300, 1040);
		assertTrue(this.router.isTouched());
		touch(0, PointerEvent.Action.UP, 300, 300, 1060);
		assertFalse(this.router.isTouched());
	}
}
