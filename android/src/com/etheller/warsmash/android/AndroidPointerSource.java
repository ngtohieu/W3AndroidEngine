package com.etheller.warsmash.android;

import android.view.InputDevice;
import android.view.MotionEvent;

import com.etheller.warsmash.input.touch.PointerEvent;
import com.etheller.warsmash.input.touch.SystemMouse;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.VirtualCursor;

/**
 * Turns finger and pen motion events into pointer events for the touch router. Mouse events are left to libGDX, so
 * a mouse or touchpad keeps its desktop behavior; only the scrolling of a touchpad is made the wheel here. Under the
 * mouse and keyboard scheme fingers are left to it too once a mouse is used: only the pen is taken then.
 */
final class AndroidPointerSource {
	private final TouchInputRouter router;
	private volatile float touchMajorScale;
	private final SystemMouse mouse;
	private volatile AndroidMouseCapture mouseCapture;
	/** Whether the fingers now on the screen are the router's; a mouse plugged in meanwhile does not split a gesture. */
	private boolean takesFingers;
	/** The mouse or touchpad that was used. Being listed says little: phones and keyboards list one that nobody has. */
	private int mouseId = -1;

	/**
	 * @param touchMajorScale factor from the device's raw TOUCH_MAJOR units to screen pixels, see
	 *                        {@link #touchMajorScale}
	 * @param wheelPx         how many pixels the system scrolls for one step of a wheel
	 */
	AndroidPointerSource(final TouchInputRouter router, final float touchMajorScale, final float wheelPx) {
		this.mouse = new SystemMouse(router, wheelPx);
		this.router = router;
		this.touchMajorScale = touchMajorScale;
	}

	/** The screen has another size: the raw units of TOUCH_MAJOR span another number of its pixels. */
	void setTouchMajorScale(final float touchMajorScale) {
		this.touchMajorScale = touchMajorScale;
	}

	void setMouseCapture(final AndroidMouseCapture mouseCapture) {
		this.mouseCapture = mouseCapture;
	}

	static boolean hasStylus() {
		for (final int id : InputDevice.getDeviceIds()) {
			final InputDevice device = InputDevice.getDevice(id);
			if ((device != null) && ((device.getSources() & InputDevice.SOURCE_STYLUS) == InputDevice.SOURCE_STYLUS)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Some touch panels report TOUCH_MAJOR in raw sensor units whose range is far larger than the screen. When the
	 * axis maximum exceeds the screen diagonal, scale so the maximum maps to the diagonal; otherwise values are
	 * already pixels.
	 */
	static float touchMajorScale(final int widthPx, final int heightPx) {
		final float diagonal = (float) Math.hypot(widthPx, heightPx);
		float max = 0;
		for (final int id : InputDevice.getDeviceIds()) {
			final InputDevice device = InputDevice.getDevice(id);
			if ((device != null)
					&& ((device.getSources() & InputDevice.SOURCE_TOUCHSCREEN) == InputDevice.SOURCE_TOUCHSCREEN)) {
				final InputDevice.MotionRange range = device.getMotionRange(MotionEvent.AXIS_TOUCH_MAJOR,
						InputDevice.SOURCE_TOUCHSCREEN);
				if (range != null) {
					max = Math.max(max, range.getMax());
				}
			}
		}
		return (max > (diagonal * 1.5f)) ? (diagonal / max) : 1f;
	}

	/**
	 * @return whether the event was taken; events that are not taken go on to libGDX.
	 */
	boolean onTouchEvent(final MotionEvent event) {
		final int tool = event.getToolType(event.getActionIndex());
		if (isMouse(event, tool)) {
			TouchInputRouter.mouseUsed();
			VirtualCursor.mouseAt(Math.round(event.getX()), Math.round(event.getY()));
			noteMouse(event);
			return this.mouse.pressed(pressOf(event.getActionMasked()), tool(tool), event.getButtonState(),
					event.getX(), event.getY(), event.getEventTime());
		}
		VirtualCursor.mouseGone();
		final int masked = event.getActionMasked();
		if (masked == MotionEvent.ACTION_DOWN) {
			this.takesFingers = this.router.takesFingers();
		}
		if ((tool == MotionEvent.TOOL_TYPE_FINGER) && !this.takesFingers) {
			return false;
		}
		switch (masked) {
		case MotionEvent.ACTION_DOWN:
		case MotionEvent.ACTION_POINTER_DOWN:
			post(event, event.getActionIndex(), PointerEvent.Action.DOWN);
			break;
		case MotionEvent.ACTION_UP:
		case MotionEvent.ACTION_POINTER_UP:
			post(event, event.getActionIndex(),
					((event.getFlags() & MotionEvent.FLAG_CANCELED) != 0) ? PointerEvent.Action.CANCEL
							: PointerEvent.Action.UP);
			break;
		case MotionEvent.ACTION_MOVE:
			for (int i = 0; i < event.getPointerCount(); i++) {
				post(event, i, PointerEvent.Action.MOVE);
			}
			break;
		case MotionEvent.ACTION_CANCEL:
			for (int i = 0; i < event.getPointerCount(); i++) {
				post(event, i, PointerEvent.Action.CANCEL);
			}
			break;
		case MotionEvent.ACTION_BUTTON_PRESS:
		case MotionEvent.ACTION_BUTTON_RELEASE:
			post(event, event.getActionIndex(), PointerEvent.Action.BUTTONS);
			break;
		default:
			return false;
		}
		return true;
	}

	boolean onGenericMotionEvent(final MotionEvent event) {
		if ((event.getSource() & InputDevice.SOURCE_CLASS_POINTER) == 0) {
			return false;
		}
		if (isMouse(event, event.getToolType(0))) {
			TouchInputRouter.mouseUsed();
			final int action = event.getActionMasked();
			if ((action == MotionEvent.ACTION_HOVER_ENTER) || (action == MotionEvent.ACTION_HOVER_MOVE)
					|| (action == MotionEvent.ACTION_HOVER_EXIT)) {
				this.mouse.released();
			}
			if (action == MotionEvent.ACTION_HOVER_EXIT) {
				VirtualCursor.mouseGone();
			}
			else {
				VirtualCursor.mouseAt(Math.round(event.getX()), Math.round(event.getY()));
				noteMouse(event);
			}
			return false;
		}
		switch (event.getActionMasked()) {
		case MotionEvent.ACTION_HOVER_ENTER:
		case MotionEvent.ACTION_HOVER_MOVE:
			post(event, 0, PointerEvent.Action.HOVER_MOVE);
			return true;
		case MotionEvent.ACTION_HOVER_EXIT:
			post(event, 0, PointerEvent.Action.HOVER_EXIT);
			return true;
		case MotionEvent.ACTION_BUTTON_PRESS:
		case MotionEvent.ACTION_BUTTON_RELEASE:
			post(event, 0, PointerEvent.Action.BUTTONS);
			return true;
		default:
			return false;
		}
	}

	/** A device came or went: without the mouse that was used a finger is the pointer again. */
	void devicesChanged() {
		if ((this.mouseId != -1) && (InputDevice.getDevice(this.mouseId) == null)) {
			this.mouseId = -1;
			this.router.setMouseAttached(false);
			this.mouse.released();
		}
	}

	/** The mouse was captured or let go: the end of a press under way is not told here. */
	void mouseReleased() {
		this.mouse.released();
	}

	private static boolean isMouse(final MotionEvent event, final int tool) {
		return SystemMouse.isMouse(event.isFromSource(InputDevice.SOURCE_MOUSE), tool(tool));
	}

	private static PointerEvent.Action pressOf(final int action) {
		switch (action) {
		case MotionEvent.ACTION_DOWN:
			return PointerEvent.Action.DOWN;
		case MotionEvent.ACTION_MOVE:
			return PointerEvent.Action.MOVE;
		case MotionEvent.ACTION_UP:
			return PointerEvent.Action.UP;
		case MotionEvent.ACTION_CANCEL:
			return PointerEvent.Action.CANCEL;
		default:
			return PointerEvent.Action.BUTTONS;
		}
	}

	private void noteMouse(final MotionEvent event) {
		this.mouseId = event.getDeviceId();
		this.router.setMouseAttached(true);
		final AndroidMouseCapture capture = this.mouseCapture;
		if (capture != null) {
			capture.mouseSeen(event);
		}
	}

	private void post(final MotionEvent event, final int index, final PointerEvent.Action action) {
		this.router.post(new PointerEvent(event.getPointerId(index), tool(event.getToolType(index)), action,
				event.getX(index), event.getY(index), event.getButtonState(), event.getPressure(index),
				event.getTouchMajor(index) * this.touchMajorScale, 0, event.getEventTime()));
	}

	private static PointerEvent.Tool tool(final int toolType) {
		switch (toolType) {
		case MotionEvent.TOOL_TYPE_FINGER:
			return PointerEvent.Tool.FINGER;
		case MotionEvent.TOOL_TYPE_STYLUS:
			return PointerEvent.Tool.STYLUS;
		case MotionEvent.TOOL_TYPE_ERASER:
			return PointerEvent.Tool.ERASER;
		case MotionEvent.TOOL_TYPE_MOUSE:
			return PointerEvent.Tool.MOUSE;
		default:
			return PointerEvent.Tool.UNKNOWN;
		}
	}
}
