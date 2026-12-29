package com.etheller.warsmash.parsers.fdf.frames;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.Vector4Definition;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;

public class SimpleStatusBarFrame extends AbstractUIFrame {
	private final boolean decorateFileNames;
	private final TextureFrame barFrame;
	private final TextureFrame borderFrame;
	private final float barInset;
	/** The inset in force: {@link #barInset}, or less on a bar too low to hold it. */
	private float inset;
	private float lastValue = Float.NaN;
	/** Where {@link #place} put the bar; reused, since the bars of the world move with every frame of a moving view. */
	private Place place;
	private float placedX;
	private float placedY;
	private float placedWidth;
	private float placedHeight;
	private float placedValue = Float.NaN;

	public SimpleStatusBarFrame(final String name, final UIFrame parent, final boolean decorateFileNames,
			final boolean borderBelow, final float barInset) {
		super(name, parent);
		this.decorateFileNames = decorateFileNames;
		this.barInset = barInset;
		this.inset = barInset;
		this.barFrame = new TextureFrame(name + "Bar", this, decorateFileNames, new Vector4Definition(0, 1, 0, 1)) {
			@Override
			protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont,
					final GlyphLayout glyphLayout) {
				// A frame of no width takes the width between its points, which is that of the full bar.
				if (SimpleStatusBarFrame.this.lastValue != 0) {
					super.internalRender(batch, baseFont, glyphLayout);
				}
			}
		};
		this.borderFrame = new TextureFrame(name + "Border", this, decorateFileNames,
				new Vector4Definition(0, 1, 0, 1));
		this.borderFrame.setSetAllPoints(true);
		this.barFrame.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this, FramePoint.TOPLEFT, barInset, -barInset));
		this.barFrame.addSetPoint(new SetPoint(FramePoint.BOTTOMLEFT, this, FramePoint.BOTTOMLEFT, barInset, barInset));
		this.barFrame.setSetAllPoints(true, barInset);
		if (borderBelow) {
			add(this.borderFrame);
			add(this.barFrame);
		}
		else {
			add(this.barFrame);
			add(this.borderFrame);
		}
	}

	@Override
	protected void innerPositionBounds(final GameUI gameUI, final Viewport viewport) {
		// The inset is a fixed length, the bar is not: on a low screen or a small button the two insets would take all
		// of its height and more, so a fill always keeps half of it.
		final float fitting = Math.max(0, Math.min(this.barInset, this.renderBounds.height / 4));
		if (fitting != this.inset) {
			this.inset = fitting;
			this.barFrame.setSetAllPoints(true, fitting);
		}
		if (!Float.isNaN(this.lastValue)) {
			this.barFrame.setWidth(((this.renderBounds.width - (this.inset * 2)) * this.lastValue));
		}
		super.innerPositionBounds(gameUI, viewport);
	}

	public boolean isDecorateFileNames() {
		return this.decorateFileNames;
	}

	public float getValue() {
		return Float.isNaN(this.lastValue) ? 0 : this.lastValue;
	}

	public void setValue(float value) {
		SimThreadGuard.assertGl();
		// A full bar stays full: a hero past the last level's experience asks for more than the whole bar, and the
		// texture coordinates and width would run on over the frames beside it.
		value = Float.isNaN(value) ? 0f : Math.max(0f, Math.min(1f, value));
		this.barFrame.setTexCoord(0, value, 0, 1);
		this.barFrame.setWidth(((this.renderBounds.width - (this.inset * 2)) * value));
		this.lastValue = value;
		notifyValues();
	}

	/**
	 * Puts the middle of the bar at an offset from the bottom left corner of a frame that does not depend on this one.
	 * Nothing is done when the bar is there already with that size and value.
	 */
	public void place(final UIFrame relative, final float offsetX, final float offsetY, final float width,
			final float height, final float value, final GameUI gameUI, final Viewport viewport) {
		final float x = relative.getFramePointX(FramePoint.BOTTOMLEFT) + offsetX;
		final float y = relative.getFramePointY(FramePoint.BOTTOMLEFT) + offsetY;
		if ((x == this.placedX) && (y == this.placedY) && (width == this.placedWidth) && (height == this.placedHeight)
				&& (value == this.placedValue)) {
			return;
		}
		this.placedX = x;
		this.placedY = y;
		this.placedWidth = width;
		this.placedHeight = height;
		this.placedValue = value;
		setWidth(width);
		setHeight(height);
		if (this.place == null) {
			this.place = new Place();
			setFramePointAssignment(FramePoint.CENTER, this.place);
		}
		this.place.x = x;
		this.place.y = y;
		setValue(value);
		positionBounds(gameUI, viewport);
	}

	private static final class Place implements FramePointAssignment {
		private float x;
		private float y;

		@Override
		public float getX(final GameUI gameUI, final Viewport uiViewport) {
			return this.x;
		}

		@Override
		public float getY(final GameUI gameUI, final Viewport uiViewport) {
			return this.y;
		}
	}

	public TextureFrame getBarFrame() {
		return this.barFrame;
	}

	public TextureFrame getBorderFrame() {
		return this.borderFrame;
	}
}
