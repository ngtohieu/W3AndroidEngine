package com.etheller.warsmash.parsers.fdf.frames;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.testing.TestObjects;

/** A one-line label is laid out when something it is laid out from changes, and draws what laying it out anew would. */
class SingleStringFrameLayoutTest {
	/** Keeps what is drawn instead of sending it to the graphics card. */
	private static class RecordingBatch extends SpriteBatch {
		private float[] drawn;

		@Override
		public void draw(final Texture texture, final float[] vertices, final int offset, final int count) {
			final int start = this.drawn.length;
			this.drawn = Arrays.copyOf(this.drawn, start + count);
			System.arraycopy(vertices, offset, this.drawn, start, count);
		}
	}

	private final RecordingBatch batch = TestObjects.allocate(RecordingBatch.class);
	private final GlyphLayout glyphLayout = new GlyphLayout();
	private final LetterFont letters = new LetterFont();
	private BitmapFont font = this.letters.font();

	private SingleStringFrame label(final TextJustify justifyH, final TextJustify justifyV) {
		final SingleStringFrame label = new SingleStringFrame("12", null, new Color(Color.WHITE), justifyH, justifyV,
				this.font);
		label.getRenderBounds().set(30, 40, 200, 50);
		return label;
	}

	private float[] draw(final SingleStringFrame label) {
		this.batch.drawn = new float[0];
		label.render(this.batch, null, this.glyphLayout);
		return this.batch.drawn;
	}

	private float[] text(final String text, final Color color, final float x, final float y) {
		this.batch.drawn = new float[0];
		this.font.setColor(color);
		this.font.draw(this.batch, text, x, y);
		return this.batch.drawn;
	}

	private static float[] both(final float[] first, final float[] second) {
		final float[] both = Arrays.copyOf(first, first.length + second.length);
		System.arraycopy(second, 0, both, first.length, second.length);
		return both;
	}

	@Test
	void unchangedLabelIsLaidOutOnce() {
		final SingleStringFrame label = label(TextJustify.CENTER, TextJustify.MIDDLE);
		label.setFontShadowColor(Color.BLACK);
		final float[] first = draw(label);
		assertTrue(first.length > 0);
		final int asked = this.letters.asked;
		// Other labels of the font draw in between.
		text("other", Color.GREEN, 0, 0);
		final int others = this.letters.asked - asked;
		assertArrayEquals(first, draw(label));
		label.setText(new String("12"));
		assertArrayEquals(first, draw(label));
		assertEquals(asked + others, this.letters.asked);
	}

	@Test
	void everyJustificationStaysInItsPlace() {
		for (int frame = 0; frame < 2; frame++) {
			assertArrayEquals(text("12", Color.WHITE, 30, 90), draw(label(TextJustify.LEFT, TextJustify.TOP)));
			assertArrayEquals(text("12", Color.WHITE, 120, 75), draw(label(TextJustify.CENTER, TextJustify.MIDDLE)));
			assertArrayEquals(text("12", Color.WHITE, 210, 60), draw(label(TextJustify.RIGHT, TextJustify.BOTTOM)));
		}
	}

	@Test
	void everythingItDependsOnShows() {
		final SingleStringFrame label = label(TextJustify.RIGHT, TextJustify.TOP);
		draw(label);

		label.setText("345");
		assertArrayEquals(text("345", Color.WHITE, 200, 90), draw(label));

		label.setColor(Color.RED);
		assertArrayEquals(text("345", Color.RED, 200, 90), draw(label));

		final Color changing = new Color(Color.YELLOW);
		label.setColor(changing);
		draw(label);
		changing.set(Color.BLUE);
		assertArrayEquals(text("345", Color.BLUE, 200, 90), draw(label));

		label.setAlpha(0.5f);
		assertArrayEquals(text("345", new Color(0, 0, 1, 0.5f), 200, 90), draw(label));
		label.setAlpha(1);

		label.getRenderBounds().set(0, 0, 100, 20);
		assertArrayEquals(text("345", Color.BLUE, 70, 20), draw(label));

		this.font.getData().setScale(2);
		assertArrayEquals(text("345", Color.BLUE, 40, 20), draw(label));
		this.font.getData().setScale(1);
		assertArrayEquals(text("345", Color.BLUE, 70, 20), draw(label));

		this.font = new LetterFont().font();
		this.font.getData().setScale(3);
		label.setFont(this.font);
		assertArrayEquals(text("345", Color.BLUE, 10, 20), draw(label));
	}

	@Test
	void shadowHasItsOwnColorAndPlace() {
		final SingleStringFrame label = label(TextJustify.LEFT, TextJustify.TOP);
		label.setFontShadowOffsetX(2);
		label.setFontShadowOffsetY(-3);
		label.setFontShadowColor(Color.BLACK);
		for (int frame = 0; frame < 2; frame++) {
			assertArrayEquals(both(text("12", Color.BLACK, 32, 87), text("12", Color.WHITE, 30, 90)), draw(label));
		}
		label.setFontShadowColor(Color.GRAY);
		assertArrayEquals(both(text("12", Color.GRAY, 32, 87), text("12", Color.WHITE, 30, 90)), draw(label));
		label.setText("7");
		assertArrayEquals(both(text("7", Color.GRAY, 32, 87), text("7", Color.WHITE, 30, 90)), draw(label));
		label.setFontShadowColor(null);
		assertArrayEquals(text("7", Color.WHITE, 30, 90), draw(label));
	}

	@Test
	void secondLineFollowsTheLineHeight() {
		final SingleStringFrame label = label(TextJustify.LEFT, TextJustify.TOP);
		label.setText("1\n2");
		draw(label);
		this.font.getData().setLineHeight(33);
		assertArrayEquals(text("1\n2", Color.WHITE, 30, 90), draw(label));
	}
}
