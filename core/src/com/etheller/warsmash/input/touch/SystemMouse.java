package com.etheller.warsmash.input.touch;

/**
 * A mouse or a touch pad whose pointer the system keeps: its clicks go on to libGDX as on a PC. Two fingers that
 * scroll on a touch pad arrive as a press without a button; they are the wheel. A button that goes down while a finger
 * has the press does nothing until it is up again.
 */
public final class SystemMouse {
	private final TouchInputRouter router;
	private final float wheelPx;
	private boolean scrolling;
	private boolean ignored;
	private float lastY;

	/** @param wheelPx how far the system scrolls for one step of a wheel */
	public SystemMouse(final TouchInputRouter router, final float wheelPx) {
		this.router = router;
		this.wheelPx = Math.max(1, wheelPx);
	}

	/**
	 * @param tool what the system tells of it: a touch pad is a finger there, with the mouse as its source
	 * @return whether an event of this source and tool is the mouse's
	 */
	public static boolean isMouse(final boolean mouseSource, final PointerEvent.Tool tool) {
		return (tool == PointerEvent.Tool.MOUSE) || (mouseSource && (tool == PointerEvent.Tool.FINGER));
	}

	/** The mouse hovers, is captured or is gone: no button of it is down, whatever was told of the last press. */
	public void released() {
		this.scrolling = false;
		this.ignored = false;
		this.router.setMouseHeld(false);
	}

	/** @return whether the press is taken, else it goes on to libGDX */
	public boolean pressed(final PointerEvent.Action action, final PointerEvent.Tool tool, final int buttons,
			final float x, final float y, final long timeMillis) {
		switch (action) {
		case DOWN:
			this.scrolling = (tool == PointerEvent.Tool.FINGER) && (buttons == 0);
			this.ignored = !this.scrolling && this.router.isTouched();
			this.lastY = y;
			this.router.setMouseHeld(!this.scrolling && !this.ignored);
			break;
		case MOVE:
			if (this.scrolling) {
				final int steps = (int) ((this.lastY - y) / this.wheelPx);
				if (steps != 0) {
					this.router.post(new PointerEvent(0, PointerEvent.Tool.MOUSE, PointerEvent.Action.SCROLL, x, y, 0, 0,
							0, steps, timeMillis));
					// What is left of a step counts for the next one.
					this.lastY -= steps * this.wheelPx;
				}
			}
			break;
		case UP:
		case CANCEL: {
			final boolean taken = this.scrolling || this.ignored;
			this.scrolling = false;
			this.ignored = false;
			this.router.setMouseHeld(false);
			return taken;
		}
		default:
			break;
		}
		return this.scrolling || this.ignored;
	}
}
