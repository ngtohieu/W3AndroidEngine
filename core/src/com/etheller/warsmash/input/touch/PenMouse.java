package com.etheller.warsmash.input.touch;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputProcessor;

/**
 * The pen under the mouse and keyboard scheme: a mouse with hover. The tip is the left button from the moment it
 * touches, so a click happens at once and a drag draws the selection box; there is no tap delay and no gesture
 * recognition. The side button is the right button. A pen without one gives a right click by holding the tip still
 * for the long press time; the left press already sent is abandoned first so that it selects nothing.
 * <p>
 * Without a mouse attached a finger is this mouse too. Its long press is the right click only where the touch schemes
 * have one, so a button pressed slowly is still pressed, and after a command was given its target by the press none
 * comes.
 */
final class PenMouse {
	private final TouchSettings settings;
	private boolean down;
	private boolean held;
	private int button = Input.Buttons.LEFT;
	private boolean dragged;
	private float downX;
	private float downY;
	private long downTime;
	private int pointerId;
	private boolean finger;
	private boolean holdClicks;

	PenMouse(final TouchSettings settings) {
		this.settings = settings;
	}

	void hover(final InputProcessor processor, final float x, final float y) {
		VirtualCursor.moveTo(Math.round(x), Math.round(y));
		processor.mouseMoved(Math.round(x), Math.round(y));
	}

	void handle(final PointerEvent event, final InputProcessor processor) {
		if (processor == null) {
			return;
		}
		final int x = Math.round(event.x);
		final int y = Math.round(event.y);
		switch (event.action) {
		case DOWN:
			if (this.down) {
				if (!this.finger || (event.tool == PointerEvent.Tool.FINGER)) {
					return;
				}
				// The hand came down before the pen.
				cancel(processor);
			}
			this.down = true;
			this.held = false;
			this.button = ((event.buttons & PointerEvent.PEN_BUTTON_MASK) != 0) ? Input.Buttons.RIGHT
					: Input.Buttons.LEFT;
			this.dragged = false;
			this.pointerId = event.pointerId;
			this.downX = event.x;
			this.downY = event.y;
			this.downTime = event.timeMillis;
			this.finger = event.tool == PointerEvent.Tool.FINGER;
			this.holdClicks = !this.finger || isFreeForAnOrder(TouchTarget.of(processor));
			hover(processor, event.x, event.y);
			processor.touchDown(x, y, 0, this.button);
			break;
		case MOVE:
			if (this.down && (event.pointerId == this.pointerId) && !this.held) {
				if (Math.hypot(event.x - this.downX, event.y - this.downY) > (this.finger ? this.settings.tapSlopPx : this.settings.penSlopPx)) {
					this.dragged = true;
				}
				VirtualCursor.moveTo(x, y);
				processor.touchDragged(x, y, 0);
			}
			break;
		case UP:
			if (this.down && (event.pointerId == this.pointerId)) {
				this.down = false;
				if (!this.held) {
					VirtualCursor.moveTo(x, y);
					processor.touchUp(x, y, 0, this.button);
				}
				endFingerHover(processor);
			}
			break;
		case CANCEL:
			if (event.pointerId == this.pointerId) {
				cancel(processor);
			}
			break;
		default:
			break;
		}
	}

	/** Drops the press in progress, if there is one. */
	void cancel(final InputProcessor processor) {
		if (this.down) {
			this.down = false;
			if (processor != null) {
				cancelPointerDrag(processor);
				endFingerHover(processor);
			}
		}
	}

	/** A finger that has left the screen rests on nothing, so no tip stays behind. */
	private void endFingerHover(final InputProcessor processor) {
		final TouchTarget target = TouchTarget.of(processor);
		if (this.finger && (target != null)) {
			target.endTouchHover();
		}
	}

	private static boolean isFreeForAnOrder(final TouchTarget target) {
		return (target != null) && !target.hasActiveCommand() && !target.isPlacingBuilding() && !target.isCarryingItem();
	}

	private static boolean isRightClickPlace(final TouchTarget target, final int x, final int y) {
		return target.isOverAutocastButton(x, y) || target.isOverAmountField(x, y) || target.isOverInventorySlot(x, y)
				|| (!target.isOverClickableUi(x, y) && (target.pointKindAt(x, y) != PointKind.INTERFACE));
	}

	/** Called once a frame. A tip that has moved is a drag, which never turns into a click. */
	void update(final long nowMillis) {
		if (!this.down || this.held || this.dragged || !this.holdClicks || (this.button != Input.Buttons.LEFT) || ((nowMillis - this.downTime) < this.settings.longPressMs)) {
			return;
		}
		final InputProcessor processor = Gdx.input.getInputProcessor();
		// A menu has no use for a right click: the tip goes on pressing its button.
		if (TouchTarget.of(processor) == null) {
			return;
		}
		final int x = Math.round(this.downX);
		final int y = Math.round(this.downY);
		final TouchTarget target = TouchTarget.of(processor);
		if (this.finger && ((target == null) || !isRightClickPlace(target, x, y))) {
			this.holdClicks = false;
			return;
		}
		this.held = true;
		cancelPointerDrag(processor);
		processor.touchDown(x, y, 0, Input.Buttons.RIGHT);
		processor.touchUp(x, y, 0, Input.Buttons.RIGHT);
	}

	private static void cancelPointerDrag(final InputProcessor processor) {
		final TouchTarget target = TouchTarget.of(processor);
		if (target != null) {
			target.cancelPointerDrag();
		}
		else {
			processor.touchCancelled(VirtualCursor.getX(), VirtualCursor.getY(), 0, Input.Buttons.LEFT);
		}
	}

	boolean isDown() {
		return this.down;
	}
}
