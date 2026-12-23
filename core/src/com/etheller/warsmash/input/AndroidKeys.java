package com.etheller.warsmash.input;

import com.badlogic.gdx.Input;

/** Android's key codes that libGDX, which takes them for its own, has under another number or for another key. */
public final class AndroidKeys {
	private static final int CTRL_LEFT = 113;
	private static final int CTRL_RIGHT = 114;
	private static final int MOVE_HOME = 122;
	private static final int MEDIA_EJECT = 129;
	private static final int MEDIA_RECORD = 130;

	private AndroidKeys() {
	}

	/** @return the libGDX key, which is the same number for most */
	public static int toGdx(final int keyCode) {
		switch (keyCode) {
		case CTRL_LEFT:
			return Input.Keys.CONTROL_LEFT;
		case CTRL_RIGHT:
			return Input.Keys.CONTROL_RIGHT;
		case MOVE_HOME:
			return Input.Keys.HOME;
		case MEDIA_EJECT:
		case MEDIA_RECORD:
			// libGDX has its Ctrl keys there.
			return Input.Keys.UNKNOWN;
		default:
			return keyCode;
		}
	}
}
