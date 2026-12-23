package com.etheller.warsmash.parsers.fdf.frames;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Array;

/** A font without a texture, whose letters are all ten wide and lines twenty high; counts the letters it is asked for. */
public final class LetterFont extends BitmapFont.BitmapFontData {
	static final float LETTER = 10;
	static final float LINE = 20;

	int asked;

	public LetterFont() {
		this.lineHeight = LINE;
		this.capHeight = LINE;
		this.down = -LINE;
	}

	public BitmapFont font() {
		return new BitmapFont(this, Array.with(new TextureRegion()), true);
	}

	@Override
	public BitmapFont.Glyph getGlyph(final char ch) {
		this.asked++;
		final BitmapFont.Glyph glyph = new BitmapFont.Glyph();
		glyph.id = ch;
		glyph.xadvance = (int) LETTER;
		glyph.width = ch == ' ' ? 0 : (int) LETTER;
		glyph.height = (int) LINE;
		// Tells the letters apart in what is drawn.
		glyph.u = ch / 65536f;
		return glyph;
	}
}
