package com.etheller.warsmash.input.touch;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Turns finger and pen pointer events into gestures: tap, long press, one finger drag, two finger pan and smooth
 * zoom, two finger tap. Time comes from the events and from {@link #update(long)}, so the recognizer runs the same
 * in tests as on a device. A long press is reported when its threshold passes, and two finger movement is judged
 * once all fingers of a moment have moved (judging after each single finger would see a distance that never
 * existed), which is why update must be called every frame after the frame's events. A slow frame brings the events of
 * many moments at once: before each one the time up to it passes, so they mean what they mean one frame at a time.
 */
public final class GestureRecognizer {
	private enum State {
		IDLE, PENDING, LONG, DRAG, TWO_FINGER, PAN_REMAINING, IGNORE
	}

	private static final int PAN_LOCK_SLOPS = 3;

	private final TouchSettings settings;
	private final GestureListener listener;
	private final Map<Integer, float[]> pointers = new LinkedHashMap<>();

	private State state = State.IDLE;
	private int primaryId;
	private boolean pen;
	private boolean rightClick;
	private volatile TouchLayout touchLayout;
	private volatile long boxHoldMs;
	/** The press went down where one finger may drag the camera, so the first move decides camera or box. */
	private boolean cameraOrBox;
	private boolean boxArmed;
	private boolean onePan;
	private float downX;
	private float downY;
	private long downTime;

	private long twoFingerStart;
	private float twoStartCentroidX;
	private float twoStartCentroidY;
	private float twoStartDistance;
	private boolean twoMoved;
	private boolean panStarted;
	private boolean zoomActive;
	private boolean panLocked;
	private boolean twoFingerDirty;
	private long twoFingerMoveTime;
	private int holdTapPointer = -1;
	private long holdTapDownTime;
	private float holdTapDownX;
	private float holdTapDownY;
	private float zoomDistance;
	private float remainingOffsetX;
	private float remainingOffsetY;

	public GestureRecognizer(final TouchSettings settings, final GestureListener listener) {
		this.settings = settings;
		this.listener = listener;
		this.touchLayout = settings.touchLayout;
		this.boxHoldMs = settings.boxHoldMs;
	}

	public void setTouchLayout(final TouchLayout touchLayout) {
		this.touchLayout = touchLayout;
	}

	public void setBoxHoldMs(final long boxHoldMs) {
		this.boxHoldMs = boxHoldMs;
	}

	/** The pen's side button makes the tap a right click, the smart order. */
	private boolean penRightButton(final PointerEvent event) {
		return this.pen && ((event.buttons & PointerEvent.PEN_BUTTON_MASK) != 0);
	}

	public void onEvent(final PointerEvent event) {
		if (this.twoFingerDirty && (event.timeMillis > this.twoFingerMoveTime)) {
			judgeTwoFingers();
		}
		timePassed(event.timeMillis);
		switch (event.action) {
		case DOWN:
			down(event);
			break;
		case MOVE:
			move(event);
			break;
		case UP:
			up(event);
			break;
		case CANCEL:
			// The system may take back one finger alone, a palm for example; the gesture of the others goes on.
			if (this.pointers.containsKey(event.pointerId)) {
				cancel();
			}
			else if (event.pointerId == this.holdTapPointer) {
				this.holdTapPointer = -1;
			}
			break;
		default:
			break;
		}
	}

	public void update(final long nowMillis) {
		judgeTwoFingers();
		if (this.cameraOrBox && !this.boxArmed && ((this.state == State.PENDING) || (this.state == State.LONG))
				&& ((nowMillis - this.downTime) >= this.boxHoldMs)) {
			// Still inside the slop, so the finger learns by itself that moving it now draws a box.
			this.boxArmed = true;
			this.listener.boxReady();
		}
		timePassed(nowMillis);
	}

	private void judgeTwoFingers() {
		if (this.twoFingerDirty && (this.state == State.TWO_FINGER)) {
			twoFingerMoved();
		}
		this.twoFingerDirty = false;
	}

	private void timePassed(final long nowMillis) {
		if ((this.state == State.PENDING) && ((nowMillis - this.downTime) >= this.settings.longPressMs)) {
			this.state = State.LONG;
			final float[] position = this.pointers.get(this.primaryId);
			this.listener.longPress(position[0], position[1]);
		}
	}

	private void down(final PointerEvent event) {
		switch (this.state) {
		case IDLE:
			this.pointers.clear();
			this.pointers.put(event.pointerId, new float[] { event.x, event.y });
			this.primaryId = event.pointerId;
			this.pen = (event.tool == PointerEvent.Tool.STYLUS) || (event.tool == PointerEvent.Tool.ERASER);
			this.rightClick = penRightButton(event);
			this.downX = event.x;
			this.downY = event.y;
			this.downTime = event.timeMillis;
			this.boxArmed = false;
			this.onePan = false;
			this.holdTapPointer = -1;
			this.cameraOrBox = this.touchLayout.oneFingerCamera() && this.listener.panOnDrag(event.x, event.y);
			this.state = State.PENDING;
			this.listener.pressed(event.x, event.y, event.timeMillis);
			this.listener.pointerAt(event.x, event.y);
			break;
		case PENDING:
			if (!this.pen && this.listener.secondFingerJoins(this.downX, this.downY, false)) {
				startTwoFinger(event);
			}
			break;
		case PAN_REMAINING:
			if (this.onePan && !this.pen) {
				// A second finger during a one finger pan turns it into the two finger gesture, so pinch still works.
				final float[] panning = this.pointers.get(this.primaryId);
				this.listener.panEnd(panning[0], panning[1]);
				startTwoFinger(event);
			}
			break;
		case LONG:
			if (this.holdTapPointer == -1) {
				this.holdTapPointer = event.pointerId;
				this.holdTapDownTime = event.timeMillis;
				this.holdTapDownX = event.x;
				this.holdTapDownY = event.y;
			}
			break;
		case DRAG:
			if (!this.pen && ((event.timeMillis - this.downTime) <= this.settings.twoFingerWindowMs)
					&& this.listener.secondFingerJoins(this.downX, this.downY, true)) {
				this.listener.cancel();
				startTwoFinger(event);
			}
			break;
		default:
			break;
		}
	}

	private void startTwoFinger(final PointerEvent event) {
		this.pointers.put(event.pointerId, new float[] { event.x, event.y });
		this.onePan = false;
		this.cameraOrBox = false;
		this.state = State.TWO_FINGER;
		this.twoFingerStart = event.timeMillis;
		final float[] centroid = centroid();
		this.twoStartCentroidX = centroid[0];
		this.twoStartCentroidY = centroid[1];
		this.twoStartDistance = Math.max(1, distance());
		this.twoMoved = false;
		this.panStarted = false;
		this.zoomActive = false;
		this.panLocked = false;
	}

	private void move(final PointerEvent event) {
		final float[] position = this.pointers.get(event.pointerId);
		if (position == null) {
			return;
		}
		position[0] = event.x;
		position[1] = event.y;
		switch (this.state) {
		case PENDING: {
			final float slop = (this.pen ? this.settings.penSlopPx : this.settings.tapSlopPx)
					* this.listener.dragSlopFactor(this.downX, this.downY);
			if (penRightButton(event)) {
				this.rightClick = true;
			}
			if ((Math.hypot(event.x - this.downX, event.y - this.downY) > slop) && this.cameraOrBox
					&& !boxByTime(event.timeMillis)) {
				startOnePan(event.x, event.y);
			}
			else if (Math.hypot(event.x - this.downX, event.y - this.downY) > slop) {
				this.state = State.DRAG;
				this.listener.dragStart(this.downX, this.downY, this.pen);
				this.listener.drag(event.x, event.y);
			}
			else {
				this.listener.pointerAt(event.x, event.y);
			}
			break;
		}
		case LONG:
			if (this.cameraOrBox && (event.pointerId == this.primaryId)
					&& (Math.hypot(event.x - this.downX, event.y - this.downY) > this.settings.tapSlopPx)) {
				if (boxByTime(event.timeMillis)) {
					this.state = State.DRAG;
					this.listener.dragStart(this.downX, this.downY, this.pen);
					this.listener.drag(event.x, event.y);
				}
				else {
					startOnePan(event.x, event.y);
				}
			}
			else if ((event.pointerId == this.primaryId)
					&& (Math.hypot(event.x - this.downX, event.y - this.downY) > this.settings.tapSlopPx)
					&& this.listener.canDragAfterLongPress(this.downX, this.downY)) {
				this.state = State.DRAG;
				this.listener.dragStart(this.downX, this.downY, this.pen);
				this.listener.drag(event.x, event.y);
			}
			break;
		case DRAG:
			this.listener.drag(event.x, event.y);
			break;
		case TWO_FINGER:
			this.twoFingerDirty = true;
			this.twoFingerMoveTime = event.timeMillis;
			break;
		case PAN_REMAINING:
			this.listener.pan(event.x + this.remainingOffsetX, event.y + this.remainingOffsetY);
			break;
		default:
			break;
		}
	}

	/** The one decision of a camera-or-box press, taken when the finger leaves the slop: how long it has rested. */
	private boolean boxByTime(final long nowMillis) {
		return this.boxArmed || ((nowMillis - this.downTime) >= this.boxHoldMs);
	}

	/** The camera is grabbed where the finger crossed the slop, so it does not jump by the slop distance. */
	private void startOnePan(final float x, final float y) {
		this.state = State.PAN_REMAINING;
		this.onePan = true;
		this.remainingOffsetX = 0;
		this.remainingOffsetY = 0;
		this.listener.panStart(x, y);
		this.listener.pan(x, y);
	}

	private void twoFingerMoved() {
		final float[] centroid = centroid();
		final float shift = (float) Math.hypot(centroid[0] - this.twoStartCentroidX,
				centroid[1] - this.twoStartCentroidY);
		final float distance = Math.max(1, distance());
		if (!this.twoMoved && ((shift > this.settings.tapSlopPx)
				|| (Math.abs(distance - this.twoStartDistance) > this.settings.tapSlopPx))) {
			this.twoMoved = true;
		}
		if (!this.twoMoved) {
			return;
		}
		if (!this.panStarted) {
			this.panStarted = true;
			this.listener.panStart(this.twoStartCentroidX, this.twoStartCentroidY);
		}
		this.listener.pan(centroid[0], centroid[1]);
		if (!this.zoomActive) {
			final float change = Math.abs(distance - this.twoStartDistance);
			// Fingers drift apart over a long pan, so a gesture that has travelled as a pan stays one until it lifts.
			if (this.panLocked || ((shift > (this.settings.tapSlopPx * PAN_LOCK_SLOPS)) && (shift > change))) {
				this.panLocked = true;
				return;
			}
			final float ratio = distance / this.twoStartDistance;
			final boolean pastStart = (ratio >= this.settings.pinchStartRatio)
					|| (ratio <= (1 / this.settings.pinchStartRatio));
			if (pastStart && (change > shift)) {
				// The zoom starts from where the fingers are, so passing the start ratio does not jump the camera.
				this.zoomActive = true;
				this.zoomDistance = distance;
			}
			return;
		}
		// The camera follows the fingers: the distance change since the last report, in camera steps, so the
		// zoom is as smooth as the fingers and holds where they stop.
		final float steps = (float) (Math.log(distance / this.zoomDistance)
				/ Math.log(this.settings.pinchStepRatio));
		this.zoomDistance = distance;
		if (steps != 0) {
			this.listener.zoom(steps);
		}
	}

	private void up(final PointerEvent event) {
		final float[] position = this.pointers.get(event.pointerId);
		if ((position != null) && ((position[0] != event.x) || (position[1] != event.y))) {
			// The lift can bring the last bit of the way, which counts like any other.
			move(event);
		}
		switch (this.state) {
		case PENDING:
			if (event.pointerId == this.primaryId) {
				if (this.rightClick || penRightButton(event)) {
					this.listener.secondaryTap(event.x, event.y);
				}
				else {
					this.listener.tap(event.x, event.y, this.pen);
				}
				this.state = State.IDLE;
			}
			break;
		case LONG:
			if (event.pointerId == this.primaryId) {
				this.listener.longPressEnd(event.x, event.y);
				this.holdTapPointer = -1;
				this.state = this.pointers.size() > 1 ? State.IGNORE : State.IDLE;
			}
			else if (event.pointerId == this.holdTapPointer) {
				if (((event.timeMillis - this.holdTapDownTime) <= this.settings.twoFingerTapMs) && (Math.hypot(
						event.x - this.holdTapDownX, event.y - this.holdTapDownY) <= this.settings.tapSlopPx)) {
					final float[] held = this.pointers.get(this.primaryId);
					// For the button it was put on, whose tip is up, and not for another one it has slid to.
					if (Math.hypot(held[0] - this.downX, held[1] - this.downY) <= this.settings.doubleTapSlopPx) {
						this.listener.holdTap(this.downX, this.downY);
					}
				}
				this.holdTapPointer = -1;
			}
			break;
		case DRAG:
			if (event.pointerId == this.primaryId) {
				this.listener.dragEnd(event.x, event.y);
				this.state = State.IDLE;
			}
			break;
		case TWO_FINGER: {
			if (position == null) {
				break;
			}
			if (this.twoFingerDirty) {
				twoFingerMoved();
				this.twoFingerDirty = false;
			}
			final float[] centroid = centroid();
			this.pointers.remove(event.pointerId);
			if (!this.twoMoved && ((event.timeMillis - this.twoFingerStart) <= this.settings.twoFingerTapMs)) {
				this.listener.twoFingerTap(centroid[0], centroid[1]);
				this.state = State.IGNORE;
			}
			else if (this.panStarted) {
				final float[] remaining = this.pointers.values().iterator().next();
				this.remainingOffsetX = centroid[0] - remaining[0];
				this.remainingOffsetY = centroid[1] - remaining[1];
				this.state = State.PAN_REMAINING;
			}
			else {
				// Two fingers that rested mean nothing, which a tap waiting for this press must learn.
				this.listener.cancel();
				this.state = State.IGNORE;
			}
			break;
		}
		case PAN_REMAINING:
			if (position != null) {
				this.listener.panEnd(event.x + this.remainingOffsetX, event.y + this.remainingOffsetY);
				this.state = State.IDLE;
			}
			break;
		default:
			break;
		}
		this.pointers.remove(event.pointerId);
		if ((this.state == State.IGNORE) && this.pointers.isEmpty()) {
			this.state = State.IDLE;
		}
	}

	/** Drops the gesture in progress; its fingers mean nothing more until they lift. */
	void cancel() {
		if ((this.state == State.PAN_REMAINING) && this.onePan) {
			final float[] panning = this.pointers.get(this.primaryId);
			if (panning != null) {
				this.listener.panEnd(panning[0], panning[1]);
			}
		}
		if ((this.state != State.IDLE) && (this.state != State.IGNORE)) {
			this.listener.cancel();
		}
		this.pointers.clear();
		this.state = State.IDLE;
	}

	private float[] centroid() {
		float x = 0;
		float y = 0;
		int count = 0;
		for (final float[] position : this.pointers.values()) {
			x += position[0];
			y += position[1];
			count++;
			if (count == 2) {
				break;
			}
		}
		return new float[] { x / count, y / count };
	}

	private float distance() {
		final float[][] two = new float[2][];
		int count = 0;
		for (final float[] position : this.pointers.values()) {
			two[count++] = position;
			if (count == 2) {
				break;
			}
		}
		if (count < 2) {
			return 0;
		}
		return (float) Math.hypot(two[0][0] - two[1][0], two[0][1] - two[1][1]);
	}
}
