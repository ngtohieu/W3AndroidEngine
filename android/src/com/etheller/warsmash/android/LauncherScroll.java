package com.etheller.warsmash.android;

import android.content.Context;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.ScrollView;

/**
 * A list of the launcher. The system's own takes a swipe from the button it began on only while there is something to
 * scroll, so on a list that fits its place the swipe would press the button.
 */
final class LauncherScroll extends ScrollView {
	private final int touchSlop;
	private float downX;
	private float downY;

	LauncherScroll(final Context context) {
		super(context);
		this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
	}

	@Override
	public boolean onInterceptTouchEvent(final MotionEvent event) {
		final boolean taken = super.onInterceptTouchEvent(event);
		if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
			this.downX = event.getX();
			this.downY = event.getY();
		}
		else if (!taken && (event.getActionMasked() == MotionEvent.ACTION_MOVE)) {
			final float down = Math.abs(event.getY() - this.downY);
			return (down > this.touchSlop) && (down > Math.abs(event.getX() - this.downX));
		}
		return taken;
	}
}
