package com.etheller.warsmash.parsers.fdf.frames;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.etheller.warsmash.testing.TestObjects;

/** A bar lower than the two insets of its border still shows its fill. */
class StatusBarLowTest {
	private static final float INSET = 3;
	private static final float BAR_PART = 0.175f;

	private static final class Region extends TextureRegion {
		@Override
		public void setRegion(final float u, final float v, final float u2, final float v2) {
		}
	}

	private static final class FillBatch extends SpriteBatch {
		private float width;
		private float height;

		@Override
		public void draw(final TextureRegion region, final float x, final float y, final float width,
				final float height) {
			this.width = width;
			this.height = height;
		}
	}

	private static FillBatch drawn(final float button) {
		final SimpleFrame root = new SimpleFrame("root", null);
		root.getRenderBounds().set(0, 0, 200, 200);
		final SimpleStatusBarFrame bar = new SimpleStatusBarFrame("bar", root, false, true, INSET);
		bar.getBarFrame().setTexture(TestObjects.allocate(Region.class));
		bar.setWidth(button);
		bar.setHeight(button * BAR_PART);
		bar.setValue(1);
		bar.positionBounds(null, null);
		final FillBatch batch = TestObjects.allocate(FillBatch.class);
		bar.render(batch, null, null);
		return batch;
	}

	/**
	 * Hero buttons of a screen 720 high: 45.6 units at the usual interface size, and 35.3 where a larger one made them
	 * shrink to fit over the idle worker button.
	 */
	@Test
	void theFillKeepsHalfOfALowBar() {
		for (final float button : new float[] { 45.6f, 35.336f, 26.7f }) {
			final FillBatch fill = drawn(button);
			assertEquals((button * BAR_PART) / 2, fill.height, 0.001f, "height at " + button);
			assertTrue(fill.width > 0, "width at " + button);
		}
	}

	@Test
	void aBarWithRoomKeepsItsInset() {
		final FillBatch fill = drawn(91.2f);
		assertEquals((91.2f * BAR_PART) - (2 * INSET), fill.height, 0.001f);
		assertEquals(91.2f - (2 * INSET), fill.width, 0.001f);
	}
}
