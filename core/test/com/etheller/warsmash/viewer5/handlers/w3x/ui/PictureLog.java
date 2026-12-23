package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;

/** Notes where plain pictures are drawn, and draws none. */
final class PictureLog extends SpriteBatch {
	List<Rectangle> places;

	private PictureLog() {
	}

	static PictureLog create() {
		final PictureLog log = TestObjects.allocate(PictureLog.class);
		log.places = new ArrayList<>();
		return log;
	}

	@Override
	public void draw(final Texture texture, final float x, final float y, final float width, final float height) {
		this.places.add(new Rectangle(x, y, width, height));
	}

	@Override
	public void draw(final Texture texture, final float x, final float y, final float width, final float height,
			final float u, final float v, final float u2, final float v2) {
		draw(texture, x, y, width, height);
	}

	@Override
	public void setColor(final float r, final float g, final float b, final float a) {
	}

	@Override
	public void flush() {
	}

	@Override
	public void enableBlending() {
	}

	@Override
	public void setBlendFunction(final int srcFunc, final int dstFunc) {
	}
}
