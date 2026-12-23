package com.etheller.warsmash.input.touch;

/**
 * The picture of the game screen on which the launcher's editor of the touch buttons shows them: as large as fits its
 * place, in the shape of the screen, with everything at the share of the screen where the game has it. Its lengths are
 * those of the place it is given, with y down.
 */
public final class TouchHudPicture {
	/** As {@link TouchHudGeometry#visible} gives it. */
	private final float[] screen = new float[TouchHudGeometry.VISIBLE_SIZE];
	private final float scale;
	private float left;
	private float top;
	private float unit;

	/**
	 * @param aspect the width over the height of the screen the game will have
	 * @param hudScale the size of the interface that is chosen, 1 the usual one
	 * @param packageInterface whether the game will have the interface of the Reforged graphics
	 */
	public TouchHudPicture(final float aspect, final float hudScale, final boolean packageInterface) {
		TouchHudGeometry.visible(aspect, hudScale, packageInterface, this.screen);
		this.scale = TouchHudGeometry.shownScale(aspect, hudScale);
	}

	/** What the picture shows, as {@link TouchHudGeometry#visible} gives it. */
	public float[] visible() {
		return this.screen.clone();
	}

	/** The size the interface is shown at on this screen. */
	public float scale() {
		return this.scale;
	}

	/** An editor of this layout for the screen the picture shows. */
	public TouchHudEditor editor(final TouchHudLayout layout) {
		return new TouchHudEditor(layout, this.screen[7], this.screen[8], this.screen[2], this.screen[3], this.screen[4]);
	}

	/** Puts the picture in the middle of its place. */
	public void fit(final float x, final float y, final float width, final float height) {
		final float across = this.screen[1] - this.screen[0];
		final float upwards = this.screen[6] - this.screen[5];
		this.unit = Math.min(width / across, height / upwards);
		this.left = x + ((width - (across * this.unit)) / 2);
		this.top = y + ((height - (upwards * this.unit)) / 2);
	}

	/** How long one unit of the interface's design is in the picture. */
	public float unit() {
		return this.unit;
	}

	public float left() {
		return this.left;
	}

	public float right() {
		return x(this.screen[1]);
	}

	public float top() {
		return this.top;
	}

	public float bottom() {
		return y(this.screen[5]);
	}

	/** The upper edge of the console. */
	public float consoleTop() {
		return y(this.screen[3]);
	}

	public float x(final float designX) {
		return this.left + ((designX - this.screen[0]) * this.unit);
	}

	public float y(final float designY) {
		return this.top + ((this.screen[6] - designY) * this.unit);
	}

	public float designX(final float x) {
		return this.screen[0] + ((x - this.left) / this.unit);
	}

	public float designY(final float y) {
		return this.screen[6] - ((y - this.top) / this.unit);
	}
}
