package com.etheller.warsmash.input.touch;

/** Puts the pointer somewhere, for tests of the screens that ask where it is. */
public final class VirtualCursorAccess {
	private VirtualCursorAccess() {
	}

	public static void at(final int[] pixels) {
		VirtualCursor.moveTo(pixels[0], pixels[1]);
	}

	public static void finger(final boolean finger) {
		VirtualCursor.setFingerInput(finger);
	}

	public static void system() {
		VirtualCursor.useSystemCursor();
	}
}
