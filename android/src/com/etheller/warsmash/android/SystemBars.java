package com.etheller.warsmash.android;

import java.util.ArrayList;
import java.util.List;

import android.graphics.Insets;
import android.graphics.Rect;
import android.os.Build;
import android.view.DisplayCutout;
import android.view.InputDevice;
import android.view.RoundedCorner;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;

import com.etheller.warsmash.input.touch.OnscreenKeyboard;
import com.etheller.warsmash.input.touch.ScreenEdges;

/** Immersive full screen shared by the activities: system bars out of sight, brought in only by an edge swipe. */
final class SystemBars {
	private SystemBars() {
	}

	@SuppressWarnings("deprecation")
	static void hide(final View decor) {
		decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
				| View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
				| View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
			final WindowInsetsController controller = decor.getWindowInsetsController();
			if (controller != null) {
				controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
				controller.hide(WindowInsets.Type.systemBars());
			}
		}
	}

	/** Tells the interface where the cut-outs of the screen (Android 9) and its rounded corners (Android 12) are. */
	static void publishScreenEdges(final View decor, final WindowInsets insets) {
		final int width = decor.getWidth();
		final int height = decor.getHeight();
		if ((insets == null) || (width <= 0) || (height <= 0) || (Build.VERSION.SDK_INT < Build.VERSION_CODES.P)) {
			return;
		}
		final List<Rect> cutouts = new ArrayList<>();
		final DisplayCutout cutout = insets.getDisplayCutout();
		if (cutout != null) {
			cutouts.addAll(cutout.getBoundingRects());
			if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
				// The sides of a screen that bends round the edge.
				final Insets bent = cutout.getWaterfallInsets();
				cutouts.add(new Rect(0, 0, bent.left, height));
				cutouts.add(new Rect(width - bent.right, 0, width, height));
			}
		}
		int corner = 0;
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
			for (final int position : new int[] { RoundedCorner.POSITION_TOP_LEFT, RoundedCorner.POSITION_TOP_RIGHT,
					RoundedCorner.POSITION_BOTTOM_RIGHT, RoundedCorner.POSITION_BOTTOM_LEFT }) {
				final RoundedCorner rounded = insets.getRoundedCorner(position);
				corner = Math.max(corner, rounded != null ? rounded.getRadius() : 0);
			}
		}
		final int[] places = new int[cutouts.size() * 4];
		for (int i = 0; i < cutouts.size(); i++) {
			final Rect at = cutouts.get(i);
			places[i * 4] = at.left;
			places[(i * 4) + 1] = at.top;
			places[(i * 4) + 2] = at.right;
			places[(i * 4) + 3] = at.bottom;
		}
		ScreenEdges.show(ScreenEdges.of(width, height, corner, places));
	}

	/** Whether a physical keyboard is connected; the on-screen one is then not needed and its bars are not wanted. */
	static boolean hasPhysicalKeyboard() {
		for (final int id : InputDevice.getDeviceIds()) {
			final InputDevice device = InputDevice.getDevice(id);
			if ((device != null) && isPhysicalKeyboard(device)) {
				return true;
			}
		}
		return false;
	}

	static boolean isPhysicalKeyboard(final InputDevice device) {
		return !device.isVirtual() && (device.getKeyboardType() == InputDevice.KEYBOARD_TYPE_ALPHABETIC)
				&& ((device.getSources() & InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD);
	}

	static void publishPhysicalKeyboard() {
		OnscreenKeyboard.setPhysicalKeyboard(hasPhysicalKeyboard());
	}
}
