package com.etheller.warsmash.input.touch;

import com.etheller.warsmash.input.touch.TouchHudLayout.Element;

/**
 * Moving and resizing the touch buttons on a picture of the screen, in the units of {@link TouchHudGeometry}. The game
 * and the launcher each draw the picture and feed pointer positions to this; it keeps the layout being edited.
 */
public final class TouchHudEditor {
	/** How far from the resize corner a press still takes it, in design units. */
	public static final float HANDLE_REACH = 0.034f;
	private final Element[] order = { Element.STICK, Element.ABILITIES, Element.HEROES, Element.GROUPS, Element.IDLE, Element.SHIFT };
	private final boolean[] editable = new boolean[Element.values().length];
	private final TouchHudLayout layout;
	private final float screenLeft;
	private final float screenRight;
	private final float screenTop;
	private final float freeBottom;
	private final float freeTop;
	private final float[][] usual = new float[Element.values().length][4];
	private final float[] rect = new float[4];
	/** Parts the round buttons of the Hero Arena console from the groups, null where there are none. */
	private TouchHudDivider divider;
	private final float[] before = new float[4];
	private Element selected;
	private Element dragged;
	private boolean resizing;
	private float grabX;
	private float grabY;

	/** @param freeBottom and freeTop the band between the console and the top bar that the buttons stay in */
	public TouchHudEditor(final TouchHudLayout start, final float screenLeft, final float screenRight,
			final float screenTop, final float freeBottom, final float freeTop) {
		this.layout = start.copy();
		this.screenLeft = screenLeft;
		this.screenRight = screenRight;
		this.screenTop = screenTop;
		this.freeBottom = freeBottom;
		this.freeTop = freeTop;
		java.util.Arrays.fill(this.editable, true);
		for (final Element element : Element.values()) {
			TouchHudGeometry.usual(element, screenLeft, screenRight, screenTop, this.usual[element.ordinal()]);
			this.layout.constrain(element, this.usual[element.ordinal()], screenLeft, screenRight, freeBottom, freeTop);
		}
	}

	/** Only these elements can be taken, moved and reset by this editor; the others keep what the layout has. */
	public void restrictTo(final Element... elements) {
		java.util.Arrays.fill(this.editable, false);
		for (final Element element : elements) {
			this.editable[element.ordinal()] = true;
		}
		if ((this.selected != null) && !this.editable[this.selected.ordinal()]) {
			this.selected = null;
		}
	}

	public boolean isEditable(final Element element) {
		return this.editable[element.ordinal()];
	}

	/**
	 * Gives the element a usual rectangle other than the standard one, for an element whose size the platform knows
	 * (the stick follows the screen's pixels). The layout's moves are kept inside the screen again.
	 */
	public void setUsual(final Element element, final float x, final float y, final float width, final float height) {
		final float[] at = this.usual[element.ordinal()];
		at[0] = x;
		at[1] = y;
		at[2] = width;
		at[3] = height;
		this.layout.constrain(element, at, this.screenLeft, this.screenRight, this.freeBottom, this.freeTop);
	}

	/** The round buttons of the Hero Arena console stop at the control groups this one knows. */
	public void setDivider(final TouchHudDivider divider) {
		this.divider = divider;
	}

	/** Takes the round buttons' rectangle into the layout, where the divider has put them elsewhere. */
	private void keep(final float[] at) {
		final float[] usualRect = this.usual[Element.ABILITIES.ordinal()];
		this.layout.set(Element.ABILITIES, (at[0] + at[2]) - (usualRect[0] + usualRect[2]), at[1] - usualRect[1],
				at[2] / usualRect[2]);
	}

	private boolean isDivided(final Element element) {
		return (this.divider != null) && (element == Element.ABILITIES) && !this.layout.isUsual(element);
	}

	public TouchHudLayout layout() {
		return this.layout;
	}

	public Element selected() {
		return this.selected;
	}

	public float[] usual(final Element element) {
		return this.usual[element.ordinal()];
	}

	/** The element's rectangle now, in a shared array that the next call overwrites. */
	public float[] rect(final Element element) {
		this.layout.place(element, this.usual[element.ordinal()], this.screenLeft, this.screenRight, this.freeBottom,
				this.freeTop, this.rect);
		if (this.divider != null && element == Element.ABILITIES) {
			this.divider.fit(this.rect);
		}
		return this.rect;
	}

	/** The resize corner of the element: the one opposite its anchor corner. */
	public void handle(final Element element, final float[] out) {
		final float[] at = rect(element);
		final boolean right = element.anchorRight ^ this.layout.isMirrored(element);
		out[0] = right ? at[0] : at[0] + at[2];
		out[1] = element.anchorTop ? at[1] : at[1] + at[3];
	}

	public boolean isDragging() {
		return this.dragged != null;
	}

	/** @return whether the press took a button */
	public boolean press(final float x, final float y) {
		final float[] corner = new float[2];
		if ((this.selected != null) && this.editable[this.selected.ordinal()] && (Math.hypot(x - handleX(this.selected, corner), y - corner[1]) <= HANDLE_REACH)) {
			this.dragged = this.selected;
			this.resizing = true;
			return true;
		}
		for (final Element element : this.order) {
			if (!this.editable[element.ordinal()]) {
				continue;
			}
			final float[] at = rect(element);
			if ((x >= at[0]) && (x <= (at[0] + at[2])) && (y >= at[1]) && (y <= (at[1] + at[3]))) {
				this.selected = element;
				this.dragged = element;
				this.resizing = false;
				this.grabX = x - at[0];
				this.grabY = y - at[1];
				return true;
			}
		}
		this.selected = null;
		return false;
	}

	private float handleX(final Element element, final float[] corner) {
		handle(element, corner);
		return corner[0];
	}

	public void drag(final float x, final float y) {
		if (this.dragged == null) {
			return;
		}
		final Element element = this.dragged;
		final int at = element.ordinal();
		final float[] usualRect = this.usual[at];
		if (isDivided(element)) {
			keep(rect(element));
		}
		if (this.resizing) {
			final float[] now = rect(element);
			final boolean right = element.anchorRight ^ this.layout.isMirrored(element);
			final float anchorX = right ? now[0] + now[2] : now[0];
			final float anchorY = element.anchorTop ? now[1] + now[3] : now[1];
			final float size = element.bySpan ? Math.abs(y - anchorY) / usualRect[3]
					: Math.abs(x - anchorX) / usualRect[2];
			// The button grows only as far as the free band and the screen let it, but never under its usual size.
			final float fits = Math.min((this.freeTop - TouchHudLayout.lowest(element, this.freeBottom)) / usualRect[3],
					(this.screenRight - this.screenLeft) / usualRect[2]);
			this.layout.set(element, this.layout.offsetX(element), this.layout.offsetY(element),
					Math.min(size, Math.max(1, fits)));
			// The anchor corner has to stay where it is, which clamping of the moves would otherwise shift.
			this.layout.constrain(element, usualRect, this.screenLeft, this.screenRight, this.freeBottom, this.freeTop);
			if (isDivided(element)) {
				keep(rect(element));
			}
			return;
		}
		final float[] now = rect(element);
		System.arraycopy(now, 0, this.before, 0, 4);
		final float wantX = x - this.grabX;
		final float wantY = y - this.grabY;
		this.layout.set(element, this.layout.offsetX(element) + (wantX - now[0]),
				this.layout.offsetY(element) + (wantY - now[1]), this.layout.scale(element));
		this.layout.constrain(element, usualRect, this.screenLeft, this.screenRight, this.freeBottom, this.freeTop);
		if (isDivided(element)) {
			this.layout.place(element, usualRect, this.screenLeft, this.screenRight, this.freeBottom, this.freeTop,
					this.rect);
			this.divider.move(this.before, this.rect);
			keep(this.rect);
		}
	}

	public void release() {
		this.dragged = null;
		this.resizing = false;
	}

	/** Whether mirroring would move one of the buttons this editor edits; else it would only move hidden ones. */
	public boolean canMirror() {
		for (final Element element : Element.values()) {
			if (this.editable[element.ordinal()] && element.mirrors) {
				return true;
			}
		}
		return false;
	}

	public void mirror() {
		this.layout.setMirrored(!this.layout.isMirrored());
		constrainAll();
	}

	/** Puts back the elements this editor can edit: everything, or the restricted set only. */
	public void reset() {
		for (final Element element : Element.values()) {
			if (this.editable[element.ordinal()]) {
				this.layout.reset(element);
			}
		}
		boolean all = true;
		for (final boolean on : this.editable) {
			all &= on;
		}
		if (all) {
			this.layout.reset();
		}
		this.selected = null;
		this.dragged = null;
	}

	private void constrainAll() {
		for (final Element element : Element.values()) {
			this.layout.constrain(element, this.usual[element.ordinal()], this.screenLeft, this.screenRight,
					this.freeBottom, this.freeTop);
		}
	}
}
