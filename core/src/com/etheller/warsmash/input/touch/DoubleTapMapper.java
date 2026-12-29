package com.etheller.warsmash.input.touch;

import java.lang.ref.WeakReference;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

import com.badlogic.gdx.Gdx;

/**
 * Gives orders by double tap instead of by holding: a second tap soon after a first one, close to it, is an order
 * (move on open ground, attack on an enemy, gather from a resource, pick up an item) given where the first tap was.
 * A finger held still on an own or allied unit sends the selection to it when it lifts, as a right click there does.
 * Every other gesture reaches the listener behind unchanged.
 * <p>
 * The first tap of a pair is also a left click, which would select an enemy or a mine and leave the selection with
 * nobody to give the order. So when a unit of the player's is selected, a tap on anything but open ground or an own
 * unit is held back until the window for the second tap has passed; a second tap in time makes it an order and the
 * held click is dropped. Taps on open ground and on own units go through at once (a click there changes nothing, and
 * two quick clicks on an own unit select all of its type); a second tap on open ground is the order.
 * <p>
 * With the Smart layout no second tap is waited for: a tap that is released before the selection box hold time
 * gives the order at once (see {@link TapOrders}) and a press held longer only selects, so nothing is held back. With
 * the Classic layout the order comes from a held finger, so every tap is a plain left click at once.
 */
public final class DoubleTapMapper implements GestureListener {
	private static final String LOG_TAG = "WarsmashTouch";

	private final GestureListener delegate;
	private final TouchSettings settings;
	private final Supplier<TouchTarget> targets;
	private final LongSupplier clock;
	private final boolean debugLog;
	private volatile boolean tapOrders;
	private volatile boolean doubleTapOrders;
	private volatile boolean arena;
	private volatile long boxHoldMs;

	private boolean pendingTap;
	private float pendingX;
	private float pendingY;
	private boolean pendingPen;
	private int pendingModifiers;
	private long pendingUpTime;

	private boolean groundTapRecent;
	private float groundX;
	private float groundY;
	private long groundUpTime;
	private boolean groundSecondPress;

	private boolean secondPress;
	private long pressTime;
	private float pressX;
	private float pressY;
	/** What was drawn where the finger came down, and whether that has been covered or has gone since. */
	private boolean pressOnInterface;
	private boolean pressOnButton;
	private boolean pressVoid;
	/** The unit the hold was recognized on that the selection can follow; weak, for the game may be left meanwhile. */
	private WeakReference<Object> heldUnit;
	private boolean drawnKnown;
	private boolean drawnInterface;
	private boolean drawnButton;

	public DoubleTapMapper(final GestureListener delegate, final TouchSettings settings,
			final Supplier<TouchTarget> targets, final LongSupplier clock, final boolean debugLog) {
		this.delegate = delegate;
		this.settings = settings;
		this.targets = targets;
		this.clock = clock;
		this.debugLog = debugLog;
		this.tapOrders = settings.touchLayout.tapOrders();
		this.doubleTapOrders = settings.touchLayout.doubleTapOrders();
		this.arena = settings.touchLayout == TouchLayout.HERO_ARENA;
		this.boxHoldMs = settings.boxHoldMs;
	}

	/** @param layout with Smart a tap gives the order itself, with Classic a tap never waits for a second one */
	public void setTouchLayout(final TouchLayout layout) {
		this.tapOrders = layout.tapOrders();
		this.doubleTapOrders = layout.doubleTapOrders();
		this.arena = layout == TouchLayout.HERO_ARENA;
	}

	public void setBoxHoldMs(final long boxHoldMs) {
		this.boxHoldMs = boxHoldMs;
	}

	/** Called once a frame, after the frame's gestures. */
	public void update(final long nowMillis) {
		if (this.pendingTap && !this.secondPress && ((nowMillis - this.pendingUpTime) >= this.settings.doubleTapMs)) {
			flush();
		}
		// A second finger that came down in time is still on its way to lifting; the window is about when it landed.
		if (this.groundTapRecent && !this.groundSecondPress
				&& ((nowMillis - this.groundUpTime) > this.settings.doubleTapMs)) {
			this.groundTapRecent = false;
		}
	}

	/**
	 * Before a press: whether the interface, and a button of it, was under it in the picture the player saw. An earlier
	 * tap worked off in the same frame may have closed or opened a window since.
	 */
	void setDrawn(final boolean onInterface, final boolean onButton) {
		this.drawnKnown = true;
		this.drawnInterface = onInterface;
		this.drawnButton = onButton;
	}

	/**
	 * Whether what the finger came down on is still there. A finger meant for a window that has closed must not reach the
	 * ground under it, nor one meant for the ground a window or a button that came up in between.
	 */
	private boolean pressStands() {
		if (this.pressVoid) {
			return false;
		}
		final TouchTarget target = this.targets.get();
		if (target == null) {
			return true;
		}
		final int x = Math.round(this.pressX);
		final int y = Math.round(this.pressY);
		if ((target.isOverInterface(x, y) == this.pressOnInterface)
				&& (target.isOverClickableUi(x, y) == this.pressOnButton)) {
			return true;
		}
		log("the interface changed under the finger: nothing");
		interrupted();
		this.pressVoid = true;
		this.delegate.cancel();
		return false;
	}

	/** A tap may roll a little on its way: over the edge of the interface it still is for the side it came down on. */
	private boolean hasRolledOver(final float x, final float y) {
		final TouchTarget target = this.targets.get();
		return (target != null)
				&& ((target.isOverInterface(Math.round(x), Math.round(y)) != this.pressOnInterface)
						|| (target.isOverClickableUi(Math.round(x), Math.round(y)) != this.pressOnButton));
	}

	private void flush() {
		if (this.pendingTap) {
			this.pendingTap = false;
			this.secondPress = false;
			final TouchTarget target = this.targets.get();
			if ((target != null) && !isStillPlainTap(target, this.pendingX, this.pendingY)) {
				log("held tap dropped: a window or a command came up");
				return;
			}
			log("held tap -> left click");
			// The pen's button or the on-screen Shift may have been let go while the tap waited.
			final int now = VirtualModifiers.snapshot();
			VirtualModifiers.restore(this.pendingModifiers);
			try {
				this.delegate.tap(this.pendingX, this.pendingY, this.pendingPen);
			}
			finally {
				VirtualModifiers.restore(now);
			}
		}
	}

	/** The screen the taps were on is gone, and with it what a held tap or a first tap was meant for. */
	void forget() {
		this.pendingTap = false;
		this.secondPress = false;
		this.groundTapRecent = false;
		this.groundSecondPress = false;
	}

	/** A tap on the world that waited is not for a window that opened over it, nor the target of a command picked since. */
	private static boolean isStillPlainTap(final TouchTarget target, final float x, final float y) {
		return !target.hasActiveCommand() && !target.isPlacingBuilding() && !target.isCarryingItem()
				&& !target.isOverInterface(Math.round(x), Math.round(y));
	}

	private void interrupted() {
		flush();
		this.groundTapRecent = false;
		this.groundSecondPress = false;
		this.secondPress = false;
	}

	private boolean near(final float ax, final float ay, final float bx, final float by) {
		return Math.hypot(ax - bx, ay - by) <= this.settings.doubleTapSlopPx;
	}

	@Override
	public void pressed(final float x, final float y, final long timeMillis) {
		this.pressTime = timeMillis;
		this.pressX = x;
		this.pressY = y;
		this.secondPress = this.pendingTap
				&& ((timeMillis - this.pendingUpTime) <= this.settings.doubleTapMs)
				&& near(x, y, this.pendingX, this.pendingY);
		this.groundSecondPress = this.groundTapRecent
				&& ((timeMillis - this.groundUpTime) <= this.settings.doubleTapMs)
				&& near(x, y, this.groundX, this.groundY);
		if (!this.secondPress) {
			// No second tap any more, so the click comes before whatever this finger does.
			flush();
		}
		final TouchTarget target = this.targets.get();
		this.pressVoid = false;
		this.heldUnit = null;
		this.pressOnInterface = this.drawnKnown ? this.drawnInterface
				: (target != null) && target.isOverInterface(Math.round(x), Math.round(y));
		// A button that is there only now still counts: who knows the card taps the next one before it is drawn.
		this.pressOnButton = (this.drawnKnown && this.drawnButton)
				|| ((target != null) && target.isOverClickableUi(Math.round(x), Math.round(y)));
		this.drawnKnown = false;
		this.delegate.pressed(x, y, timeMillis);
	}

	@Override
	public void pointerAt(final float x, final float y) {
		this.delegate.pointerAt(x, y);
	}

	@Override
	public void tap(final float x, final float y, final boolean pen) {
		this.groundSecondPress = false;
		if (!pressStands()) {
			return;
		}
		if (hasRolledOver(x, y)) {
			tapAt(this.pressX, this.pressY, pen);
		}
		else {
			tapAt(x, y, pen);
		}
	}

	private void tapAt(final float x, final float y, final boolean pen) {
		final TouchTarget target = this.targets.get();
		if (target == null) {
			this.delegate.tap(x, y, pen);
			return;
		}
		if (this.tapOrders) {
			tapOrder(target, x, y, pen);
			return;
		}
		if (!this.doubleTapOrders) {
			this.secondPress = false;
			this.groundTapRecent = false;
			this.delegate.tap(x, y, pen);
			return;
		}
		final long now = this.clock.getAsLong();
		if (this.secondPress && this.pendingTap
				&& (target.pointKindAt(Math.round(x), Math.round(y)) != PointKind.INTERFACE)
				&& isStillPlainTap(target, this.pendingX, this.pendingY)) {
			final float orderX = this.pendingX;
			final float orderY = this.pendingY;
			this.pendingTap = false;
			this.secondPress = false;
			log("double tap on a held target -> order");
			this.delegate.secondaryTap(orderX, orderY);
			return;
		}
		this.secondPress = false;
		flush();
		final int sx = Math.round(x);
		final int sy = Math.round(y);
		if (target.hasActiveCommand() || target.isPlacingBuilding()) {
			this.groundTapRecent = false;
			this.delegate.tap(x, y, pen);
			return;
		}
		final PointKind kind = target.pointKindAt(sx, sy);
		final boolean orderable = target.hasOrderableSelection();
		if (this.groundTapRecent && orderable && (kind == PointKind.GROUND)
				&& (this.pressTime - this.groundUpTime <= this.settings.doubleTapMs)
				&& near(this.pressX, this.pressY, this.groundX, this.groundY)
				&& !target.isOverInterface(Math.round(this.groundX), Math.round(this.groundY))) {
			this.groundTapRecent = false;
			log("double tap on ground -> order");
			this.delegate.secondaryTap(this.groundX, this.groundY);
			return;
		}
		if (this.groundTapRecent) {
			log("no order: kind=" + kind + " orderable=" + orderable + " gap=" + (this.pressTime - this.groundUpTime)
					+ "ms moved=" + (int) Math.hypot(this.pressX - this.groundX, this.pressY - this.groundY) + "px");
		}
		this.groundTapRecent = false;
		switch (kind) {
		case GROUND:
			this.groundTapRecent = true;
			this.groundX = x;
			this.groundY = y;
			this.groundUpTime = now;
			log("tap on ground, window open (orderable=" + orderable + ")");
			this.delegate.tap(x, y, pen);
			break;
		case ENEMY:
		case RESOURCE:
		case ITEM:
		case OTHER:
			if (orderable) {
				this.pendingTap = true;
				this.pendingX = x;
				this.pendingY = y;
				this.pendingPen = pen;
				this.pendingModifiers = VirtualModifiers.snapshot();
				this.pendingUpTime = now;
				log("tap held for a second tap");
			}
			else {
				this.delegate.tap(x, y, pen);
			}
			break;
		default:
			this.delegate.tap(x, y, pen);
			break;
		}
	}

	/** A tap with Smart or Hero Arena: the order the finger's target and the selection ask for, or a plain select. */
	/**
	 * With Smart every tap on the ground is an order and a plain left click there keeps the selection, as in the
	 * original, so a full hold released on open ground is how to drop it; a tap only a little slow still just selects,
	 * and Hero Arena keeps its hero selected.
	 */
	private boolean isOpenGround(final TouchTarget target, final float x, final float y) {
		return !this.arena && !target.hasActiveCommand() && !target.isPlacingBuilding()
				&& (target.pointKindAt(Math.round(x), Math.round(y)) == PointKind.GROUND);
	}

	private void clearSelection(final TouchTarget target) {
		if (target.touchClearSelection()) {
			log("hold released on open ground -> selection cleared");
		}
	}

	private void tapOrder(final TouchTarget target, final float x, final float y, final boolean pen) {
		this.groundTapRecent = false;
		this.groundSecondPress = false;
		if (target.hasActiveCommand() || target.isPlacingBuilding() || target.isCarryingItem()) {
			this.delegate.tap(x, y, pen);
			return;
		}
		if ((this.clock.getAsLong() - this.pressTime) >= this.boxHoldMs) {
			this.delegate.tap(x, y, pen);
			return;
		}
		final int sx = Math.round(x);
		final int sy = Math.round(y);
		final PointKind kind = target.pointKindAt(sx, sy);
		final int roles = target.selectionRoles();
		final boolean ownOrderTarget = (kind == PointKind.OTHER) && (roles != 0) && target.isOwnOrderTargetAt(sx, sy);
		final TapOrders.Action action = this.arena
				? TapOrders.chooseArena(kind, ownOrderTarget, roles,
						(kind == PointKind.OTHER) && target.isWayGateAt(sx, sy))
				: TapOrders.choose(kind, ownOrderTarget, roles);
		log("tap order: kind=" + kind + " roles=" + roles + " -> " + action);
		switch (action) {
		case SMART:
			this.delegate.secondaryTap(x, y);
			break;
		case HERO_SMART:
			if (target.touchSelectArenaHero()) {
				this.delegate.secondaryTap(x, y);
			}
			else {
				this.delegate.tap(x, y, pen);
			}
			break;
		case NONE:
			break;
		default:
			this.delegate.tap(x, y, pen);
			break;
		}
	}

	@Override
	public void secondaryTap(final float x, final float y) {
		if (!pressStands()) {
			return;
		}
		interrupted();
		if (hasRolledOver(x, y)) {
			this.delegate.secondaryTap(this.pressX, this.pressY);
		}
		else {
			this.delegate.secondaryTap(x, y);
		}
	}

	@Override
	public void longPress(final float x, final float y) {
		if (!pressStands()) {
			return;
		}
		interrupted();
		final TouchTarget target = this.targets.get();
		if (this.doubleTapOrders && (target != null)) {
			final Object unit = followTarget(target);
			this.heldUnit = unit == null ? null : new WeakReference<>(unit);
		}
		if (hasRolledOver(x, y)) {
			this.delegate.longPress(this.pressX, this.pressY);
		}
		else {
			this.delegate.longPress(x, y);
		}
	}

	/** Where the finger came down, for the order goes there; not while the tap is one of a command, a ghost or an item. */
	private Object followTarget(final TouchTarget target) {
		return !this.pressOnInterface && this.delegate.panOnDrag(this.pressX, this.pressY)
				? target.followTargetAt(Math.round(this.pressX), Math.round(this.pressY)) : null;
	}

	@Override
	public void longPressEnd(final float x, final float y) {
		if (!pressStands()) {
			return;
		}
		// With Smart holding a finger still on the world is how to select without giving an order; asked before the
		// release, which casts a spell being aimed and so would make the same point a select too.
		final TouchTarget target = this.targets.get();
		final boolean select = this.tapOrders && (target != null) && !this.pressOnInterface && !target.isCarryingItem()
				&& this.delegate.panOnDrag(x, y);
		// Given when the finger lifts: moving it first draws the selection box. A unit that walked off is not followed.
		final boolean follow = this.doubleTapOrders && (target != null) && (this.heldUnit != null)
				&& (this.heldUnit.get() != null) && (followTarget(target) == this.heldUnit.get());
		this.heldUnit = null;
		final boolean clear = select && isOpenGround(target, x, y);
		if (hasRolledOver(x, y)) {
			this.delegate.longPressEnd(this.pressX, this.pressY);
		}
		else {
			this.delegate.longPressEnd(x, y);
		}
		if (follow) {
			log("hold released on an own or allied unit -> order");
			this.delegate.secondaryTap(this.pressX, this.pressY);
			return;
		}
		if (clear) {
			clearSelection(target);
		}
		if (select) {
			log("hold released on the world -> select");
			this.delegate.tap(x, y, false);
		}
	}

	@Override
	public void holdTap(final float heldX, final float heldY) {
		if (pressStands()) {
			this.delegate.holdTap(heldX, heldY);
		}
	}

	@Override
	public void dragStart(final float x, final float y, final boolean pen) {
		if (!pressStands()) {
			return;
		}
		interrupted();
		this.delegate.dragStart(x, y, pen);
	}

	@Override
	public void drag(final float x, final float y) {
		if (!this.pressVoid) {
			this.delegate.drag(x, y);
		}
	}

	@Override
	public void dragEnd(final float x, final float y) {
		if (!this.pressVoid) {
			this.delegate.dragEnd(x, y);
		}
	}

	@Override
	public boolean canDragAfterLongPress(final float x, final float y) {
		return this.delegate.canDragAfterLongPress(x, y);
	}

	@Override
	public float dragSlopFactor(final float x, final float y) {
		return this.delegate.dragSlopFactor(x, y);
	}

	@Override
	public boolean panOnDrag(final float x, final float y) {
		return this.delegate.panOnDrag(x, y);
	}

	@Override
	public boolean secondFingerJoins(final float x, final float y, final boolean dragging) {
		return this.delegate.secondFingerJoins(x, y, dragging);
	}

	@Override
	public void boxReady() {
		this.delegate.boxReady();
	}

	@Override
	public void panStart(final float x, final float y) {
		if (!pressStands()) {
			return;
		}
		interrupted();
		this.delegate.panStart(x, y);
	}

	@Override
	public void pan(final float x, final float y) {
		if (!this.pressVoid) {
			this.delegate.pan(x, y);
		}
	}

	@Override
	public void panEnd(final float x, final float y) {
		if (!this.pressVoid) {
			this.delegate.panEnd(x, y);
		}
	}

	@Override
	public void zoom(final float steps) {
		if (this.pressVoid) {
			return;
		}
		interrupted();
		this.delegate.zoom(steps);
	}

	@Override
	public void twoFingerTap(final float x, final float y) {
		interrupted();
		this.delegate.twoFingerTap(x, y);
	}

	@Override
	public void cancel() {
		// What was cancelled is the gesture in progress; a tap already made stays a tap.
		interrupted();
		this.delegate.cancel();
	}

	private void log(final String message) {
		if (this.debugLog) {
			Gdx.app.log(LOG_TAG, message);
		}
	}
}
