package com.etheller.warsmash.testing;

import com.badlogic.gdx.graphics.Texture;

/** A texture of libGDX that is only bound: a true one is made from a picture in native memory. */
public final class NoTexture extends Texture {
	private NoTexture() {
		super("");
	}

	public static NoTexture make() {
		return TestObjects.allocate(NoTexture.class);
	}

	@Override
	public void bind() {
	}

	@Override
	public int getWidth() {
		return 1;
	}

	@Override
	public int getHeight() {
		return 1;
	}
}
