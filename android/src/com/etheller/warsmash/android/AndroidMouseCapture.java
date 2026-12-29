package com.etheller.warsmash.android;

import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;

import com.etheller.warsmash.input.touch.CapturedMouse;

/**
 * Takes the mouse's pointer from the system once a mouse has been seen, so that it moves the game's own cursor
 * instead: the system's pointer pushed against the top or the side of the screen asks for the status and navigation
 * bars, which hides the game under them and stops the camera from scrolling there. Fingers and pens are not affected.
 * In a window beside others the pointer stays the system's: a captured one could never leave for the window next to it,
 * the window's own title bar or the taskbar.
 */
final class AndroidMouseCapture {
	private final View view;
	private final Runnable pressed;
	private boolean wanted;
	private boolean sharedScreen;

	/** @param pressed told of every press of a captured mouse, which the window does not see as a touch */
	AndroidMouseCapture(final View view, final Runnable pressed) {
		this.pressed = pressed;
		this.view = view;
		view.setOnCapturedPointerListener(this::onCapturedPointer);
	}

	/** A mouse moved over the game: capture its pointer. A touchpad keeps the system's pointer, whose motion it reports as absolute. */
	void mouseSeen(final MotionEvent event) {
		final InputDevice device = event.getDevice();
		if ((device == null) || ((device.getSources() & InputDevice.SOURCE_TOUCHPAD) == InputDevice.SOURCE_TOUCHPAD)) {
			return;
		}
		this.wanted = true;
		request();
	}

	/** Called when the window gains focus again; the system drops the capture whenever focus is lost. */
	void request() {
		if (this.wanted && !this.sharedScreen && !this.view.hasPointerCapture() && this.view.hasWindowFocus()) {
			this.view.requestFocus();
			this.view.requestPointerCapture();
		}
	}

	/** Whether the game is in a part of the screen (split screen, a free window) and not on all of it. */
	void setSharedScreen(final boolean shared) {
		this.sharedScreen = shared;
		if (shared) {
			this.view.releasePointerCapture();
		}
		else {
			request();
		}
	}

	void captureChanged(final boolean captured) {
		CapturedMouse.setActive(captured);
	}

	private boolean onCapturedPointer(final View captured, final MotionEvent event) {
		if (event.isFromSource(InputDevice.SOURCE_TOUCHPAD)) {
			// A touchpad beside the mouse moves no pointer while the game has it: it goes back to the system, and to the
			// game with the mouse's next move.
			this.wanted = false;
			this.view.releasePointerCapture();
			return true;
		}
		if ((event.getSource() & InputDevice.SOURCE_MOUSE_RELATIVE) != InputDevice.SOURCE_MOUSE_RELATIVE) {
			return false;
		}
		if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
			this.pressed.run();
		}
		// Moves that came between two frames are delivered in one event; each of them is a distance of its own.
		float dx = event.getX();
		float dy = event.getY();
		for (int i = 0; i < event.getHistorySize(); i++) {
			dx += event.getHistoricalX(i);
			dy += event.getHistoricalY(i);
		}
		CapturedMouse.post(dx, dy, event.getButtonState() & 7,
				event.getAxisValue(MotionEvent.AXIS_HSCROLL), event.getAxisValue(MotionEvent.AXIS_VSCROLL));
		return true;
	}
}
