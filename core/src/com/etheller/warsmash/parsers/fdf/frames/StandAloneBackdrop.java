package com.etheller.warsmash.parsers.fdf.frames;

import java.util.function.BooleanSupplier;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;

/**
 * Draws what a backdrop holds, and takes the pointer for it, at the backdrop's place among the root's frames while the
 * backdrop stands apart from its hidden parents. The backdrop itself stays where the scripts find it.
 */
public final class StandAloneBackdrop extends AbstractUIFrame {
	private final BackdropFrame backdrop;

	public StandAloneBackdrop(final UIFrame root, final BackdropFrame backdrop, final BooleanSupplier alone) {
		super(backdrop.getName() + "Alone", root);
		this.backdrop = backdrop;
		backdrop.setStandsAlone(alone);
	}

	@Override
	protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont, final GlyphLayout glyphLayout) {
		if (this.backdrop.standsAlone()) {
			this.backdrop.render(batch, baseFont, glyphLayout);
		}
	}

	@Override
	public UIFrame touchDown(final float screenX, final float screenY, final int button) {
		return this.backdrop.standsAlone() ? this.backdrop.touchDown(screenX, screenY, button) : null;
	}

	@Override
	public UIFrame touchUp(final float screenX, final float screenY, final int button) {
		return this.backdrop.standsAlone() ? this.backdrop.touchUp(screenX, screenY, button) : null;
	}

	@Override
	public UIFrame getFrameChildUnderMouse(final float screenX, final float screenY) {
		return this.backdrop.standsAlone() ? this.backdrop.getFrameChildUnderMouse(screenX, screenY) : null;
	}
}
