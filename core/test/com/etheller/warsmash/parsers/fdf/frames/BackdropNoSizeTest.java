package com.etheller.warsmash.parsers.fdf.frames;

import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.etheller.warsmash.parsers.fdf.datamodel.BackdropCornerFlags;
import com.etheller.warsmash.parsers.fdf.datamodel.Vector4Definition;
import com.etheller.warsmash.testing.TestObjects;

class BackdropNoSizeTest {
	/** Draws nothing: stands in for the batch, which needs a graphics context to be made. */
	static class NoBatch extends SpriteBatch {
		private int drawn;

		private void count() {
			if (++this.drawn > 1000) {
				throw new AssertionError("a border of no size is laid without end");
			}
		}

		@Override
		public void draw(final Texture texture, final float x, final float y, final float width, final float height,
				final float u, final float v, final float u2, final float v2) {
			count();
		}

		@Override
		public void draw(final Texture texture, final float x, final float y, final float originX, final float originY,
				final float width, final float height, final float scaleX, final float scaleY, final float rotation,
				final int srcX, final int srcY, final int srcWidth, final int srcHeight, final boolean flipX,
				final boolean flipY) {
			count();
		}
	}

	@Test
	void aBorderOfNoSizeDrawsAndReturns() {
		final Texture edge = TestObjects.allocate(Texture.class);
		TestObjects.set(edge, "data", Proxy.newProxyInstance(TextureData.class.getClassLoader(),
				new Class<?>[] { TextureData.class }, (proxy, method, args) -> 64));
		final BackdropFrame frame = new BackdropFrame("Tile", null, false, false, null,
				EnumSet.allOf(BackdropCornerFlags.class), 0, 0, new Vector4Definition(0, 0, 0, 0), edge, false);
		frame.setBounds(0, 0, 100, 100);
		final NoBatch batch = TestObjects.allocate(NoBatch.class);
		assertTimeoutPreemptively(Duration.ofSeconds(5), () -> frame.internalRender(batch, null, null));
	}
}
