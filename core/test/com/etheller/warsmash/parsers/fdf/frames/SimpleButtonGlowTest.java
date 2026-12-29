package com.etheller.warsmash.parsers.fdf.frames;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.etheller.warsmash.launcher.ButtonFlash;
import com.etheller.warsmash.testing.TestObjects;

/** A button that asks to be looked at: only its glow comes and goes, softly. */
class SimpleButtonGlowTest {
	private static final class Region extends TextureRegion {
	}

	private static final class Batch extends SpriteBatch {
		private float alpha;
		private List<String> drawn;
		private TextureRegion glow;

		@Override
		public void setColor(final Color color) {
			this.alpha = color.a;
		}

		@Override
		public void setColor(final float r, final float g, final float b, final float a) {
			this.alpha = a;
		}

		@Override
		public void draw(final TextureRegion region, final float x, final float y, final float width,
				final float height) {
			this.drawn.add((region == this.glow ? "glow " : "button ") + (Math.round(this.alpha * 100) / 100f));
		}
	}

	private final SimpleButtonFrame button = new SimpleButtonFrame("button", null);
	private final Batch batch = TestObjects.allocate(Batch.class);

	private TextureFrame picture(final TextureRegion region) {
		final TextureFrame frame = new TextureFrame("picture", this.button, false, null);
		TestObjects.set(frame, "texture", region);
		return frame;
	}

	private String drawn() {
		this.batch.drawn = new ArrayList<>();
		this.batch.alpha = 1;
		this.button.render(this.batch, null, null);
		assertEquals(1, this.batch.alpha, "what is drawn next is whole again");
		return this.batch.drawn.toString();
	}

	@Test
	void onlyTheGlowSwells() {
		this.batch.glow = TestObjects.allocate(Region.class);
		this.button.setControlBackdrop(picture(TestObjects.allocate(Region.class)));
		this.button.setControlMouseOverHighlight(picture(this.batch.glow));
		assertEquals("[button 1.0]", drawn());
		this.button.setGlow(0.25f);
		assertEquals("[button 1.0, glow 0.25]", drawn());
		this.button.mouseEnter(null, null);
		assertEquals("[button 1.0, glow 1.0]", drawn());
		this.button.mouseExit(null, null);
		this.button.setGlow(0);
		assertEquals("[button 1.0]", drawn());
	}

	@Test
	void theGlowComesAndGoesInTheTimeOfAFlash() {
		assertEquals(0, ButtonFlash.glow(ButtonFlash.OFF));
		assertEquals(0, ButtonFlash.glow(0), 0.001f);
		assertEquals(0.5f, ButtonFlash.glow(ButtonFlash.PERIOD / 2), 0.001f);
		assertEquals(1, ButtonFlash.glow(ButtonFlash.PERIOD), 0.001f);
		assertEquals(0, ButtonFlash.glow(20 * ButtonFlash.PERIOD), 0.001f);
	}
}
