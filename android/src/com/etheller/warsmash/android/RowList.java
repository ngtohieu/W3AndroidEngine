package com.etheller.warsmash.android;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ScrollView;

import com.etheller.warsmash.launcher.RowWindow;

/**
 * The rows of a scrolled list that can have thousands of them: only the rows in view and a page's half above and below
 * have views, made when the list is scrolled to them. The rows' heights are known, so the list is as high as ever.
 */
final class RowList extends ViewGroup implements ViewTreeObserver.OnScrollChangedListener {
	/** Draws a row as chosen or not. */
	interface Marker {
		void mark(View row, boolean chosen);
	}

	private final Marker marker;
	private final List<Supplier<View>> makers = new ArrayList<>();
	private final List<Integer> heights = new ArrayList<>();
	private RowWindow window = new RowWindow(new int[0]);
	/** The views of the rows that have one, by row. */
	private View[] views = new View[0];
	private int chosen = -1;
	/** Rows are being made and laid out here, which asks nothing of the page around the list. */
	private boolean filling;

	RowList(final Context context, final Marker marker) {
		super(context);
		this.marker = marker;
	}

	void clear() {
		removeAllViews();
		this.makers.clear();
		this.heights.clear();
		this.chosen = -1;
		rowsAdded();
	}

	/** Adds a row of this height in screen pixels; the list shows it after {@link #rowsAdded}. */
	void add(final int height, final Supplier<View> maker) {
		this.heights.add(height);
		this.makers.add(maker);
	}

	int count() {
		return this.makers.size();
	}

	void rowsAdded() {
		removeAllViews();
		final int[] all = new int[this.heights.size()];
		for (int i = 0; i < all.length; i++) {
			all[i] = this.heights.get(i);
		}
		this.window = new RowWindow(all);
		this.views = new View[all.length];
		requestLayout();
	}

	/** The row drawn as chosen; none for -1. */
	void choose(final int row) {
		this.chosen = row;
		for (int i = 0; i < this.views.length; i++) {
			if (this.views[i] != null) {
				this.marker.mark(this.views[i], i == row);
			}
		}
	}

	/** Scrolls the list so that this row is in view; none for -1. */
	void reveal(final int row) {
		post(() -> {
			if ((row >= 0) && (row < this.window.rows())) {
				LauncherViews.reveal(this, this.window.top(row), this.heights.get(row));
			}
		});
	}

	@Override
	public void requestLayout() {
		if (!this.filling) {
			super.requestLayout();
		}
	}

	@Override
	protected void onAttachedToWindow() {
		super.onAttachedToWindow();
		getViewTreeObserver().addOnScrollChangedListener(this);
	}

	@Override
	protected void onDetachedFromWindow() {
		getViewTreeObserver().removeOnScrollChangedListener(this);
		super.onDetachedFromWindow();
	}

	@Override
	public void onScrollChanged() {
		if (isLaidOut() && !isLayoutRequested()) {
			showRows();
		}
	}

	@Override
	protected void onMeasure(final int widthMeasureSpec, final int heightMeasureSpec) {
		final int width = MeasureSpec.getSize(widthMeasureSpec);
		for (int i = 0; i < this.views.length; i++) {
			if (this.views[i] != null) {
				measureRow(i, width);
			}
		}
		setMeasuredDimension(width, this.window.height());
	}

	@Override
	protected void onLayout(final boolean changed, final int left, final int top, final int right, final int bottom) {
		for (int i = 0; i < this.views.length; i++) {
			if (this.views[i] != null) {
				layoutRow(i);
			}
		}
		showRows();
	}

	private void measureRow(final int row, final int width) {
		this.views[row].measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
				MeasureSpec.makeMeasureSpec(this.heights.get(row), MeasureSpec.EXACTLY));
	}

	private void layoutRow(final int row) {
		final int top = this.window.top(row);
		this.views[row].layout(0, top, getWidth(), top + this.heights.get(row));
	}

	/** Makes the rows that came near the view and lets those go that left it. */
	private void showRows() {
		int above = 0;
		View child = this;
		while (!(child.getParent() instanceof ScrollView)) {
			above += child.getTop();
			child = (View) child.getParent();
		}
		final ScrollView scroll = (ScrollView) child.getParent();
		final int from = scroll.getScrollY() - above;
		final int beside = scroll.getHeight() / 2;
		final int first = this.window.firstBelow(from - beside);
		final int end = this.window.endAbove(from + scroll.getHeight() + beside);
		boolean changed = false;
		this.filling = true;
		try {
			for (int i = 0; i < this.views.length; i++) {
				final View row = this.views[i];
				final boolean near = (i >= first) && (i < end);
				// The row the keyboard or the screen reader is on stays: without its view they would lose their place.
				if ((row != null) && !near && !row.hasFocus() && !row.isAccessibilityFocused()) {
					this.views[i] = null;
					removeViewInLayout(row);
					changed = true;
				}
				else if ((row == null) && near) {
					makeRow(i);
					changed = true;
				}
			}
		}
		finally {
			this.filling = false;
		}
		if (changed) {
			invalidate();
		}
	}

	private void makeRow(final int row) {
		final View made = this.makers.get(row).get();
		// The views stand in the rows' order, which the keyboard and the screen reader go by.
		int place = 0;
		for (int i = 0; i < row; i++) {
			if (this.views[i] != null) {
				place++;
			}
		}
		this.views[row] = made;
		this.marker.mark(made, row == this.chosen);
		addViewInLayout(made, place, new LayoutParams(LayoutParams.MATCH_PARENT, this.heights.get(row)), true);
		measureRow(row, getWidth());
		layoutRow(row);
		if (made.isLayoutRequested()) {
			// A text that is fitted to its width took its size only once it was laid out.
			measureRow(row, getWidth());
			layoutRow(row);
		}
	}
}
