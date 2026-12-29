package com.etheller.warsmash.input.touch;

/**
 * What parts the block of round buttons of the Hero Arena console from the control group buttons at the right edge:
 * the groups stand where they do whatever the player does with the block, and the block stops at them. An enlarged or
 * moved block stops at the left side of their column; where larger groups go on in more columns, which stand over the
 * block at its usual place, it grows only as far as it stays under or left of them. All in the units of
 * {@link TouchHudGeometry}.
 */
public final class TouchHudDivider {
	/** Half a pixel of a phone, which is more than a stored layout is rounded by. */
	private static final float SLACK = 3e-4f;
	private static final float STEPS = 100;

	/** The left side and the bottom of each area the groups may take; all of them reach to the right edge and the top. */
	private float[][] areas = new float[12][2];
	private int areaCount;
	private final float[] usual = new float[4];
	/** The buttons of the block at its usual place, some of which stand out of its rectangle. */
	private float[][] shapes = new float[20][4];
	private int shapeCount;

	/** Starts anew with the usual rectangle of the block; its buttons come next and then the areas of the groups. */
	public void setBlock(final float[] usualRect) {
		System.arraycopy(usualRect, 0, this.usual, 0, 4);
		this.areaCount = 0;
		this.shapeCount = 0;
		addButton(usualRect[0], usualRect[1], usualRect[2], usualRect[3]);
	}

	/** A button of the block at its usual place and size. */
	public void addButton(final float x, final float y, final float width, final float height) {
		if (this.shapeCount == this.shapes.length) {
			this.shapes = java.util.Arrays.copyOf(this.shapes, this.shapeCount * 2);
		}
		if (this.shapes[this.shapeCount] == null) {
			this.shapes[this.shapeCount] = new float[4];
		}
		final float[] shape = this.shapes[this.shapeCount++];
		shape[0] = x;
		shape[1] = y;
		shape[2] = width;
		shape[3] = height;
	}

	/**
	 * An area of the groups, from this left side and bottom on; the first one is their column at its usual size. The
	 * block keeps the gap of the group buttons to it, or the smaller one it has at its usual place, which is always
	 * clear.
	 */
	public void addGroups(final float left, final float bottom) {
		if (this.areaCount == this.areas.length) {
			this.areas = java.util.Arrays.copyOf(this.areas, this.areaCount * 2);
		}
		if (this.areas[this.areaCount] == null) {
			this.areas[this.areaCount] = new float[2];
		}
		final float[] area = this.areas[this.areaCount++];
		area[0] = left - TouchHudGeometry.GROUP_GAP;
		area[1] = bottom - TouchHudGeometry.GROUP_GAP;
		for (int s = 0; s < this.shapeCount; s++) {
			final float right = right(this.usual, s);
			if ((right <= left) && (top(this.usual, s) > (area[1] + SLACK))) {
				area[0] = Math.max(area[0], right);
			}
		}
	}

	/** Puts the block where it is clear of the groups: at their left side, else smaller, else lower. */
	public void fit(final float[] rect) {
		stopAtColumn(rect);
		// right of its usual place even a block of the usual size may come under more of the groups
		rect[0] -= Math.min(reach(rect), Math.max(0, (rect[0] + rect[2]) - (this.usual[0] + this.usual[2])));
		final float wanted = rect[2] / this.usual[2];
		final float right = rect[0] + rect[2];
		for (int step = (int) Math.floor(wanted * STEPS); (rect[2] > this.usual[2]) && !isClear(rect); step--) {
			final float scale = Math.max(1, step / STEPS);
			rect[2] = this.usual[2] * scale;
			rect[3] = this.usual[3] * scale;
			rect[0] = right - rect[2];
		}
		rect[1] -= over(rect);
	}

	/** Moves the block, which was clear of the groups at its place before, only as far as it stays so. */
	public void move(final float[] before, final float[] rect) {
		stopAtColumn(rect);
		float left = 0;
		for (int a = 0; a < this.areaCount; a++) {
			for (int s = 0; s < this.shapeCount; s++) {
				if (crosses(rect, a, s) && (right(before, s) <= (this.areas[a][0] + SLACK))) {
					left = Math.max(left, right(rect, s) - this.areas[a][0]);
				}
			}
		}
		rect[0] -= left;
		rect[1] -= over(rect);
	}

	private void stopAtColumn(final float[] rect) {
		float left = 0;
		for (int a = 0; a < this.areaCount; a++) {
			// the others stand over the block at its usual place
			if ((a == 0) || (this.areas[a][0] >= ((this.usual[0] + this.usual[2]) - SLACK))) {
				for (int s = 0; s < this.shapeCount; s++) {
					if (crosses(rect, a, s)) {
						left = Math.max(left, right(rect, s) - this.areas[a][0]);
					}
				}
			}
		}
		rect[0] -= left;
	}

	/** How far the block reaches into the areas from the left. */
	private float reach(final float[] rect) {
		float reach = 0;
		for (int a = 0; a < this.areaCount; a++) {
			for (int s = 0; s < this.shapeCount; s++) {
				if (crosses(rect, a, s)) {
					reach = Math.max(reach, right(rect, s) - this.areas[a][0]);
				}
			}
		}
		return reach;
	}

	private boolean isClear(final float[] rect) {
		return over(rect) == 0;
	}

	/** How far the block reaches into the areas from below. */
	private float over(final float[] rect) {
		float over = 0;
		for (int a = 0; a < this.areaCount; a++) {
			for (int s = 0; s < this.shapeCount; s++) {
				if (crosses(rect, a, s)) {
					over = Math.max(over, top(rect, s) - this.areas[a][1]);
				}
			}
		}
		return over;
	}

	private boolean crosses(final float[] rect, final int area, final int shape) {
		return (right(rect, shape) > (this.areas[area][0] + SLACK))
				&& (top(rect, shape) > (this.areas[area][1] + SLACK));
	}

	private float right(final float[] rect, final int shape) {
		final float[] at = this.shapes[shape];
		return rect[0] + ((((at[0] + at[2]) - this.usual[0]) * rect[2]) / this.usual[2]);
	}

	private float top(final float[] rect, final int shape) {
		final float[] at = this.shapes[shape];
		return rect[1] + ((((at[1] + at[3]) - this.usual[1]) * rect[3]) / this.usual[3]);
	}
}
