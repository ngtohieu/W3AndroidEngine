package com.etheller.warsmash.input.touch;

import com.etheller.warsmash.util.InputLatencyProbe;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.LongSupplier;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.InputProcessor;

/**
 * Takes pointer events from a platform source on its own thread and replays them on the render thread, as the chosen
 * control scheme asks. Under the touch scheme touches go through the gesture recognizer to the RTS adapter, and pen
 * hover and wheel go straight to whichever screen currently owns libGDX input, and the pen follows the touch layout
 * like a finger. Under the mouse and keyboard scheme the platform leaves fingers to libGDX as mouse clicks while a mouse
 * is attached, and only the pen arrives here, as a mouse with hover; without a mouse fingers arrive too and are one. The pen's side button is a right click under both.
 */
public final class TouchInputRouter {
	private static final String LOG_TAG = "WarsmashTouch";
	private static final int SHIFT_SLOT = 10;
	/** The radius of the ring that marks where a finger went down: it shows round the fingertip. */
	private static final float TOUCH_MARK_DP = 28;
	private static volatile TouchInputRouter installed;
	private static volatile Interceptor interceptor;
	private int shiftPointerId = -1;
	/** The other fingers that came down on the held ring, one bit each: they are nothing up to their lift. */
	private long stickExtraPointers;
	private int arenaBarPointerId = -1;
	/** The finger the console of the Hero Arena scheme took, -1 for none. */
	private int arenaHudPointerId = -1;
	private int itemPickupPointerId = -1;
	private int arenaBarSlot = -1;
	private long arenaBarDownMillis;
	private boolean stickGiven;
	private final ThumbRing ring;
	private final float[] ringBox = new float[3];

	private final TouchSettings settings;
	/** The pixels of a dp that the distances are in, and those the platform reports. */
	private float distanceDensity;
	private volatile float displayDensity;
	private final Queue<PointerEvent> events = new ConcurrentLinkedQueue<>();
	private final GestureRecognizer recognizer;
	private final PalmFilter palmFilter;
	private final LongSupplier clock;
	private final boolean debugLog;
	private final RtsTouchAdapter adapter;
	private final DoubleTapMapper doubleTap;
	private final PenMouse penMouse;
	/** The fingers and pens that have a press on the screen, a bit for each; the controls beside them do not count. */
	private volatile long touching;
	/** Those that came down while the mouse had it. */
	private long waiting;
	private volatile boolean mouseHeld;
	/** The screen, or the editor over it, that the fingers now down were put on. */
	private Object touched;
	/** When the finger did what is worked off now; a slow frame comes to it much later. */
	private long gestureMillis;
	private boolean dispatching;
	/** The events of this frame, and which of its presses lie on the interface as it was last drawn. */
	private final List<PointerEvent> frameEvents = new ArrayList<>();
	private final BitSet drawnInterface = new BitSet();
	private final BitSet drawnButton = new BitSet();
	/** Of the event that is worked off: whether its finger went down on a button. */
	private boolean pressedButton;
	private volatile ControlScheme scheme;
	private volatile boolean resetRequested;
	/** Until the platform says there is none: a desktop has a mouse and never asks. */
	private volatile boolean mouseAttached = true;
	private volatile float magnetTapPx;
	private volatile float hudScale;
	private volatile float groupButtonScale;
	private volatile MouseDirection mouseDirection = MouseDirection.AUTOMATIC;
	private volatile TouchLayout touchLayout;
	private volatile ArenaSettings arena;

	/**
	 * @param clock the time base of the events, for example Android uptime
	 */
	public TouchInputRouter(final TouchSettings settings, final LongSupplier clock, final boolean debugLog) {
		this.settings = settings;
		this.adapter = new RtsTouchAdapter(settings, debugLog);
		this.doubleTap = new DoubleTapMapper(this.adapter, settings, TouchInputRouter::currentTarget,
				() -> this.gestureMillis, debugLog);
		this.recognizer = new GestureRecognizer(settings, this.doubleTap);
		this.ring = new ThumbRing(settings.tapSlopPx);
		this.penMouse = new PenMouse(settings);
		this.scheme = settings.controlScheme;
		this.magnetTapPx = settings.magnetTapPx;
		this.hudScale = settings.hudScale;
		this.groupButtonScale = settings.groupButtonScale;
		this.touchLayout = settings.touchLayout;
		this.arena = settings.arena;
		this.ring.setDeadZone(settings.arena.stickDeadZone());
		this.ring.setTapMaxMs(settings.arena.stickTapMs());
		TouchHudLayout.install(settings.hudLayout);
		this.palmFilter = new PalmFilter(settings.palmTouchMajorPx, settings.penFingerPolicy, settings.palmRejection);
		this.clock = clock;
		this.debugLog = debugLog;
	}

	/** Takes every pointer event before the gesture recognizer does, while a screen of its own (an editor) is up. */
	public interface Interceptor {
		/** @return whether the event is taken; the pen's hover and button news come through too */
		boolean pointer(PointerEvent event);
	}

	/** @param taker the screen that takes pointer events, or null to give them back to the game */
	public static void intercept(final Interceptor taker) {
		interceptor = taker;
	}

	/**
	 * The pixels of a dp on the display the game is on. The first call names those the settings were made for; a later
	 * one, after a move to another display or a change of the display size, takes the distances along.
	 */
	public void setDisplayDensity(final float density) {
		if (this.displayDensity == 0) {
			this.distanceDensity = density;
		}
		this.displayDensity = density;
	}

	private void followDisplayDensity() {
		final float density = this.displayDensity;
		if (density == this.distanceDensity) {
			return;
		}
		final float factor = density / this.distanceDensity;
		this.distanceDensity = density;
		this.settings.scaleDistances(factor);
		this.magnetTapPx *= factor;
		this.adapter.distancesChanged();
		this.ring.setTapSlopPx(this.settings.tapSlopPx);
		this.palmFilter.setPalmTouchMajorPx(this.settings.palmTouchMajorPx);
	}

	public void setPenCapable(final boolean penCapable) {
		this.palmFilter.setPenCapable(penCapable);
	}

	public static void install(final TouchInputRouter router) {
		installed = router;
		VirtualCursor.setTouchDevice((router != null) && (router.scheme == ControlScheme.TOUCH));
	}

	/**
	 * @return whether the touch scheme is in force, which is what the interface asks to hide keyboard hints and to
	 *         draw no cursor
	 */
	public static boolean isActive() {
		final TouchInputRouter router = installed;
		return (router != null) && (router.scheme == ControlScheme.TOUCH);
	}

	/** Whether the on-screen Shift button is drawn and takes touches: under the touch scheme, but not in Hero Arena. */
	public static boolean shiftShown() {
		final TouchInputRouter router = installed;
		return (router != null) && (router.scheme == ControlScheme.TOUCH) && shiftShownFor(router.touchLayout);
	}

	/** The Hero Arena scheme gives the left thumb to the stick and leaves no Shift. */
	public static boolean shiftShownFor(final TouchLayout layout) {
		return layout != TouchLayout.HERO_ARENA;
	}

	/** Whether the touch debug log is on, which also writes the orders the player gives. */
	public static boolean debugLogging() {
		final TouchInputRouter router = installed;
		return (router != null) && router.debugLog;
	}

	public static TouchInputRouter installedRouter() {
		return installed;
	}

	public ControlScheme scheme() {
		return this.scheme;
	}

	/** Switches the scheme at once, also in the middle of a game; whatever gesture is in progress is dropped. */
	public void setScheme(final ControlScheme scheme) {
		if (this.scheme != scheme) {
			this.scheme = scheme;
			this.resetRequested = true;
			if (installed == this) {
				VirtualCursor.setTouchDevice(scheme == ControlScheme.TOUCH);
			}
		}
	}

	/** The platform found a mouse or touchpad, or that none is left. */
	public void setMouseAttached(final boolean attached) {
		if (this.mouseAttached != attached) {
			this.mouseAttached = attached;
			if (attached && (this.scheme == ControlScheme.MOUSE_KEYBOARD)) {
				// Fingers go to libGDX from now on, whose own position the cursor must follow again.
				mouseUsed();
			}
		}
	}

	/** Whether the platform hands finger events to this router, rather than to libGDX as mouse clicks. */
	public boolean takesFingers() {
		return (this.scheme == ControlScheme.TOUCH) || !this.mouseAttached;
	}

	/** @param layout how a finger or the pen works on the world under the touch scheme */
	public TouchLayout touchLayout() {
		return this.touchLayout;
	}

	public void setTouchLayout(final TouchLayout layout) {
		this.touchLayout = layout;
		releaseArenaPointers();
		if (!shiftShownFor(layout)) {
			releaseShift();
		}
		this.recognizer.setTouchLayout(layout);
		this.doubleTap.setTouchLayout(layout);
		this.adapter.setTouchLayout(layout);
	}

	/** Whether a finger rests on the Hero Arena ring now, which the ring's picture shows. */
	public static boolean ringHeld() {
		final TouchInputRouter router = installed;
		return (router != null) && router.ring.isHeld();
	}

	/**
	 * @param out where the finger on the ring is, in screen pixels
	 * @return whether a finger rests on the ring
	 */
	public static boolean ringFinger(final float[] out) {
		final TouchInputRouter router = installed;
		if ((router == null) || !router.ring.isHeld()) {
			return false;
		}
		out[0] = router.ring.knobX();
		out[1] = router.ring.knobY();
		return true;
	}

	/** A line in the touch debug log, when the touch settings ask for one. */
	public static void debug(final String message) {
		final TouchInputRouter router = installed;
		if ((router != null) && router.debugLog) {
			Gdx.app.log(LOG_TAG, message);
		}
	}

	/** A finger on the bar's hero that lifts soon, on the same hero, is a tap; a long rest only showed the tip. */
	static boolean isArenaTap(final boolean lifted, final int downSlot, final int upSlot, final long heldMillis,
			final long tapMillis) {
		return lifted && (downSlot >= 0) && (downSlot == upSlot) && (heldMillis < tapMillis);
	}

	/** Lets go of a finger that the ring or the bar of the Hero Arena scheme holds. */
	private void releaseArenaPointers() {
		this.stickExtraPointers = 0;
		this.ring.cancel();
		endStick(currentTarget());
		if (this.arenaBarPointerId != -1) {
			this.arenaBarPointerId = -1;
			final TouchTarget target = currentTarget();
			if (target != null) {
				target.touchArenaHold(-1);
			}
		}
		if (this.arenaHudPointerId != -1) {
			final int pointer = this.arenaHudPointerId;
			this.arenaHudPointerId = -1;
			final TouchTarget target = currentTarget();
			if (target != null) {
				target.touchArenaHud(PointerEvent.Action.CANCEL, pointer, 0, 0, 0);
			}
		}
		if (this.itemPickupPointerId != -1) {
			final int pointer = this.itemPickupPointerId;
			this.itemPickupPointerId = -1;
			final TouchTarget target = currentTarget();
			if (target != null) {
				target.touchItemPickup(PointerEvent.Action.CANCEL, pointer, 0, 0);
			}
		}
	}

	/**
	 * Another screen or an editor has the touches now. The fingers still down were put on the one before, which is gone
	 * or covered, so what they do from here on means nothing until they lift.
	 */
	private void followScreen() {
		final Interceptor taker = interceptor;
		final Object now = taker != null ? taker : Gdx.input.getInputProcessor();
		if (now == this.touched) {
			return;
		}
		this.touched = now;
		this.doubleTap.forget();
		this.touching = 0;
		releaseShift();
		releaseArenaPointers();
		this.recognizer.cancel();
		this.penMouse.cancel(Gdx.input.getInputProcessor());
	}

	private void releaseShift() {
		if (this.shiftPointerId != -1) {
			this.shiftPointerId = -1;
			VirtualModifiers.setShiftHeld(false);
		}
	}

	/** @param pixels how far from a unit a finger tap still takes it, 0 for only the unit under the finger */
	public void setMagnetTapPx(final float pixels) {
		this.magnetTapPx = pixels;
	}

	/** How far from a unit a tap still takes it, in pixels; 0 where the finger is not the pointer. */
	public static float magnetTapPx() {
		final TouchInputRouter router = installed;
		return router == null ? 0 : router.magnetTapPx;
	}

	/** How the motion of a captured mouse is turned; a change is live. */
	public void setMouseDirection(final MouseDirection direction) {
		this.mouseDirection = direction;
	}

	static MouseDirection mouseDirection() {
		final TouchInputRouter router = installed;
		return router == null ? MouseDirection.AUTOMATIC : router.mouseDirection;
	}

	/** Takes effect with the next game screen. */
	public void setHudScale(final float scale) {
		this.hudScale = Math.max(1, Math.min(TouchSettings.MAX_HUD_SCALE, scale));
	}

	/** How much larger than usual the game interface is drawn, 1 for the usual size. */
	public static float hudScale() {
		final TouchInputRouter router = installed;
		return router == null ? 1 : router.hudScale;
	}

	public void setGroupButtonScale(final float scale) {
		this.groupButtonScale = Math.max(1, Math.min(TouchSettings.MAX_GROUP_BUTTON_SCALE, scale));
	}

	/** How much larger than usual the control group buttons are to be, 1 for the usual size. */
	public static float groupButtonScale() {
		final TouchInputRouter router = installed;
		return router == null ? 1 : router.groupButtonScale;
	}

	/** The Hero Arena settings; the game screens read them where they act, so a change is live. */
	public ArenaSettings arenaSettings() {
		return this.arena;
	}

	public void setArenaSettings(final ArenaSettings settings) {
		this.arena = settings;
		this.ring.setDeadZone(settings.stickDeadZone());
		this.ring.setTapMaxMs(settings.stickTapMs());
	}

	/** The installed router's Hero Arena settings, the scheme's own behaviour when there is none. */
	public static ArenaSettings installedArenaSettings() {
		final TouchInputRouter router = installed;
		return router == null ? ArenaSettings.DEFAULTS : router.arena;
	}

	/** How long a finger rests on a button of the interface until that is a long press. */
	public static long longPressMs() {
		final TouchInputRouter router = installed;
		return (router == null ? TouchSettings.defaults(1, ControlScheme.TOUCH) : router.settings).longPressMs;
	}

	public void setBoxHoldMs(final long boxHoldMs) {
		this.recognizer.setBoxHoldMs(boxHoldMs);
		this.doubleTap.setBoxHoldMs(boxHoldMs);
	}

	/** A mouse or touchpad moved: the cursor is the system's again, not where the pen or finger last was. */
	public static void mouseUsed() {
		VirtualCursor.useSystemCursor();
		VirtualCursor.setFingerInput(false);
	}

	/**
	 * A mouse button held on the on-screen Shift holds it like a finger would; a finger already holding it keeps it.
	 */
	public static void mouseShift(final boolean held) {
		final TouchInputRouter router = installed;
		if ((router != null) && (router.shiftPointerId == -1)) {
			VirtualModifiers.setShiftHeld(held);
		}
	}

	/** Whether a finger or a pen has a press on the screen; the mouse then waits for it. */
	boolean isTouched() {
		return this.touching != 0;
	}

	static boolean isScreenTouched() {
		final TouchInputRouter router = installed;
		return (router != null) && router.isTouched();
	}

	/** A button of the mouse whose pointer the system keeps is down. */
	void setMouseHeld(final boolean held) {
		this.mouseHeld = held;
	}

	/**
	 * Mouse and fingers share the one press the screens know: who is down first has it, and the other one's press is
	 * none, up to its end.
	 */
	private boolean waitsForMouse(final PointerEvent event) {
		final long pointer = 1L << (event.pointerId & 63);
		switch (event.action) {
		case DOWN:
			this.waiting &= ~pointer;
			if (this.mouseHeld || CapturedMouse.isPressed()) {
				this.waiting |= pointer;
				return true;
			}
			this.touching |= pointer;
			return false;
		case UP:
		case CANCEL:
			if ((this.touching & pointer) != 0) {
				this.touching &= ~pointer;
				return false;
			}
			break;
		default:
			break;
		}
		return (this.waiting & pointer) != 0;
	}

	/** How long ago the finger did what the screen is told now; 0 for a click that does not come from a finger's event. */
	public static long inputAgeMillis() {
		final TouchInputRouter router = installed;
		return (router == null) || !router.dispatching ? 0
				: Math.max(0, router.clock.getAsLong() - router.gestureMillis);
	}

	private static TouchTarget currentTarget() {
		return TouchTarget.of(Gdx.input.getInputProcessor());
	}

	public static void drainInstalled() {
		final TouchInputRouter router = installed;
		if (router != null) {
			router.drain();
		}
		CapturedMouse.drain();
	}

	public void post(final PointerEvent event) {
		if (InputLatencyProbe.ENABLED) {
			InputLatencyProbe.input();
		}
		this.events.add(event);
	}

	public void drain() {
		followDisplayDensity();
		if (this.resetRequested) {
			this.resetRequested = false;
			this.events.clear();
			this.touching = 0;
			releaseShift();
			releaseArenaPointers();
			this.recognizer.cancel();
			this.penMouse.cancel(Gdx.input.getInputProcessor());
		}
		// Read first: working off the events may take long, and a lift that arrives meanwhile must not come after its hold.
		final long now = this.clock.getAsLong();
		takeFrameEvents();
		for (int i = 0; i < this.frameEvents.size(); i++) {
			final PointerEvent event = this.frameEvents.get(i);
			if (event.action == PointerEvent.Action.DOWN) {
				this.pressedButton = this.drawnButton.get(i);
				this.doubleTap.setDrawn(this.drawnInterface.get(i), this.pressedButton);
			}
			this.gestureMillis = event.timeMillis;
			this.dispatching = true;
			followScreen();
			dispatch(event);
			this.dispatching = false;
		}
		this.frameEvents.clear();
		this.gestureMillis = now;
		followScreen();
		updateRing(now);
		this.recognizer.update(now);
		this.doubleTap.update(now);
		this.adapter.update(now);
		if (!isTouched()) {
			this.adapter.endHover();
		}
		this.penMouse.update(now);
	}

	/** What comes in while these are worked off waits for the next frame, whose picture the player then sees. */
	private void takeFrameEvents() {
		if (this.events.isEmpty()) {
			return;
		}
		this.drawnInterface.clear();
		this.drawnButton.clear();
		final TouchTarget target = currentTarget();
		PointerEvent event;
		while ((event = this.events.poll()) != null) {
			if ((event.action == PointerEvent.Action.DOWN) && (target != null)
					&& target.isOverInterface(Math.round(event.x), Math.round(event.y))) {
				this.drawnInterface.set(this.frameEvents.size());
				this.drawnButton.set(this.frameEvents.size(),
						target.isOverClickableUi(Math.round(event.x), Math.round(event.y)));
			}
			this.frameEvents.add(event);
		}
	}

	/** A held ring pushes the camera on every frame, and lets go when the game gives up the control. */
	private void updateRing(final long now) {
		if (!this.ring.isHeld()) {
			return;
		}
		final TouchTarget target = currentTarget();
		if ((target == null) || !target.touchRing(this.ringBox)) {
			this.ring.cancel();
			endStick(target);
			return;
		}
		this.ring.place(this.ringBox[0], this.ringBox[1], this.ringBox[2]);
		if (this.ring.pushes(now)) {
			final float right = this.ring.right();
			final float up = this.ring.up();
			if ((right != 0) || (up != 0)) {
				this.stickGiven = true;
				target.touchStick(right, up, true);
			}
			else {
				endStick(target);
			}
		}
	}

	/** Tells the game the stick has no lean any more, once. */
	private void endStick(final TouchTarget target) {
		if (this.stickGiven) {
			this.stickGiven = false;
			if (target != null) {
				target.touchStick(0, 0, false);
			}
		}
	}

	/**
	 * Of the Hero Arena scheme: a finger on the ring moves the camera or, as a tap, brings it back to the hero, and a
	 * finger on a hero of the bar only shows its tip. Neither reaches gesture recognition, so no order or selection
	 * comes of them and the other fingers go on as usual.
	 */
	private boolean handleArenaPointer(final PointerEvent event, final InputProcessor processor) {
		if (this.touchLayout != TouchLayout.HERO_ARENA) {
			return false;
		}
		final boolean ended = (event.action == PointerEvent.Action.UP) || (event.action == PointerEvent.Action.CANCEL);
		if (this.ring.isHeld() && (event.pointerId == this.ring.pointerId())) {
			if (event.action == PointerEvent.Action.MOVE) {
				this.ring.move(event.x, event.y);
			}
			else if (ended) {
				final boolean tap = (event.action == PointerEvent.Action.UP)
						&& this.ring.up(event.x, event.y, event.timeMillis);
				this.ring.cancel();
				final TouchTarget target = TouchTarget.of(processor);
				endStick(target);
				if (tap && (target != null)) {
					target.touchCenterOnHero();
				}
			}
			return true;
		}
		if (event.pointerId == this.arenaHudPointerId) {
			final TouchTarget target = TouchTarget.of(processor);
			if (ended) {
				this.arenaHudPointerId = -1;
			}
			if (target != null) {
				target.touchArenaHud(event.action, event.pointerId, event.x, event.y, event.timeMillis);
			}
			return true;
		}
		if (event.pointerId == this.arenaBarPointerId) {
			if (ended) {
				this.arenaBarPointerId = -1;
				final TouchTarget target = TouchTarget.of(processor);
				if (target != null) {
					target.touchArenaHold(-1);
					if (isArenaTap(event.action == PointerEvent.Action.UP, this.arenaBarSlot,
							target.touchArenaSlotAt(Math.round(event.x), Math.round(event.y)),
							event.timeMillis - this.arenaBarDownMillis, this.arena.buttonTapMs())) {
						target.touchArenaTap(this.arenaBarSlot);
					}
				}
				this.arenaBarSlot = -1;
			}
			return true;
		}
		final long bit = 1L << (event.pointerId & 63);
		if (event.action != PointerEvent.Action.DOWN) {
			final boolean extra = (this.stickExtraPointers & bit) != 0;
			if (ended) {
				this.stickExtraPointers &= ~bit;
			}
			return extra;
		}
		this.stickExtraPointers &= ~bit;
		final TouchTarget target = TouchTarget.of(processor);
		if (target == null) {
			return false;
		}
		if (target.touchRing(this.ringBox)) {
			this.ring.place(this.ringBox[0], this.ringBox[1], this.ringBox[2]);
			if (this.ring.takes(event.x, event.y, target)) {
				if (this.ring.isHeld()) {
					// A second contact of the thumb must not reach what the ring lies over.
					this.stickExtraPointers |= bit;
				}
				else {
					this.ring.down(event.pointerId, event.x, event.y, event.timeMillis);
					if (this.debugLog) {
						Gdx.app.log(LOG_TAG, "ring held");
					}
				}
				return true;
			}
		}
		if ((this.arenaHudPointerId == -1)
				&& target.touchArenaHud(PointerEvent.Action.DOWN, event.pointerId, event.x, event.y, event.timeMillis)) {
			this.arenaHudPointerId = event.pointerId;
			return true;
		}
		final int slot = target.touchArenaSlotAt(Math.round(event.x), Math.round(event.y));
		if ((slot >= 0) && (this.arenaBarPointerId == -1)) {
			this.arenaBarPointerId = event.pointerId;
			this.arenaBarSlot = slot;
			this.arenaBarDownMillis = event.timeMillis;
			target.touchArenaHold(slot);
			return true;
		}
		return false;
	}

	/**
	 * A finger on the round button above an item on the ground: the press, and the moves and the lift of that finger, are
	 * the button's. They never reach gesture recognition, so no selection or order comes of them but the pick-up.
	 */
	private boolean handleItemPickupPointer(final PointerEvent event, final InputProcessor processor) {
		final TouchTarget target = TouchTarget.of(processor);
		if (target == null) {
			return false;
		}
		if (event.pointerId == this.itemPickupPointerId) {
			if ((event.action == PointerEvent.Action.UP) || (event.action == PointerEvent.Action.CANCEL)) {
				this.itemPickupPointerId = -1;
			}
			target.touchItemPickup(event.action, event.pointerId, event.x, event.y);
			return true;
		}
		if ((event.action == PointerEvent.Action.DOWN) && (this.itemPickupPointerId == -1)
				&& target.touchItemPickup(PointerEvent.Action.DOWN, event.pointerId, event.x, event.y)) {
			this.itemPickupPointerId = event.pointerId;
			return true;
		}
		return false;
	}

	/**
	 * A finger that lands on the on-screen Shift holds it until it lifts and never reaches gesture recognition, so the
	 * other fingers keep giving ordinary taps and drags meanwhile.
	 */
	private boolean handleShiftPointer(final PointerEvent event, final InputProcessor processor) {
		if (event.pointerId == this.shiftPointerId) {
			if ((event.action == PointerEvent.Action.UP) || (event.action == PointerEvent.Action.CANCEL)) {
				this.shiftPointerId = -1;
				VirtualModifiers.setShiftHeld(false);
				if (this.debugLog) {
					Gdx.app.log(LOG_TAG, "shift released");
				}
			}
			return true;
		}
		final TouchTarget target = TouchTarget.of(processor);
		if ((event.action == PointerEvent.Action.DOWN) && (this.shiftPointerId == -1) && (target != null)
				&& (target.touchOverlaySlotAt(Math.round(event.x), Math.round(event.y)) == SHIFT_SLOT)) {
			this.shiftPointerId = event.pointerId;
			VirtualModifiers.setShiftHeld(true);
			if (this.debugLog) {
				Gdx.app.log(LOG_TAG, "shift held");
			}
			return true;
		}
		return false;
	}

	private static boolean isPen(final PointerEvent event) {
		return (event.tool == PointerEvent.Tool.STYLUS) || (event.tool == PointerEvent.Tool.ERASER);
	}

	private void dispatchPenMouse(final PointerEvent event) {
		final InputProcessor processor = Gdx.input.getInputProcessor();
		VirtualCursor.setFingerInput(!isPen(event));
		switch (event.action) {
		case HOVER_MOVE:
			if (processor != null) {
				this.penMouse.hover(processor, event.x, event.y);
			}
			break;
		case HOVER_EXIT:
			if (processor != null) {
				processor.mouseMoved(-100000, -100000);
			}
			break;
		default:
			if (!waitsForMouse(event)) {
				this.penMouse.handle(event, processor);
			}
			break;
		}
	}

	private void dispatch(final PointerEvent event) {
		if (event.action != PointerEvent.Action.BUTTONS) {
			route(event);
		}
	}

	private void showTouch(final PointerEvent event) {
		if ((event.action == PointerEvent.Action.DOWN) && (event.tool == PointerEvent.Tool.FINGER)
				&& !this.pressedButton && !waitsForMouse(event)) {
			final TouchTarget target = currentTarget();
			if ((target != null) && (target.touchOverlaySlotAt(Math.round(event.x), Math.round(event.y)) < 0)) {
				target.touchShown(event.x, event.y, TOUCH_MARK_DP * Math.max(1, this.displayDensity));
			}
		}
	}

	private static void scroll(final PointerEvent event) {
		final InputProcessor processor = Gdx.input.getInputProcessor();
		if (processor != null) {
			processor.scrolled(0, event.scroll);
		}
	}

	private void route(final PointerEvent event) {
		if (this.scheme == ControlScheme.MOUSE_KEYBOARD) {
			if (event.action == PointerEvent.Action.SCROLL) {
				scroll(event);
				return;
			}
			final boolean pen = isPen(event);
			if (!pen && (event.tool != PointerEvent.Tool.FINGER)) {
				return;
			}
			if (!this.palmFilter.accept(event) && !pen) {
				return;
			}
			showTouch(event);
			dispatchPenMouse(event);
			return;
		}
		else if (!this.palmFilter.accept(event)) {
			if (this.debugLog && (event.action == PointerEvent.Action.DOWN)) {
				Gdx.app.log(LOG_TAG, "dropped as palm or finger near pen (limit " + this.palmFilter.effectiveLimitPx() + "): " + event);
			}
			return;
		}
		final Interceptor taker = interceptor;
		if ((taker != null) && taker.pointer(event)) {
			return;
		}
		if ((event.action == PointerEvent.Action.DOWN) || (event.action == PointerEvent.Action.HOVER_MOVE)) {
			VirtualCursor.setFingerInput(event.tool == PointerEvent.Tool.FINGER);
		}
		final InputProcessor processor = Gdx.input.getInputProcessor();
		switch (event.action) {
		case HOVER_MOVE:
			if (processor != null) {
				VirtualCursor.moveTo(Math.round(event.x), Math.round(event.y));
				processor.mouseMoved(Math.round(event.x), Math.round(event.y));
			}
			break;
		case HOVER_EXIT:
			if (processor != null) {
				// Far outside the screen, so unit highlights and tooltips under the pen go away.
				processor.mouseMoved(-100000, -100000);
			}
			break;
		case SCROLL:
			scroll(event);
			break;
		default:
			if (handleArenaPointer(event, processor) || handleShiftPointer(event, processor)
					|| handleItemPickupPointer(event, processor) || waitsForMouse(event)) {
				break;
			}
			if (this.debugLog && (event.action != PointerEvent.Action.MOVE)) {
				Gdx.app.log(LOG_TAG, event.toString());
			}
			showTouch(event);
			this.recognizer.onEvent(event);
			break;
		}
	}
}
