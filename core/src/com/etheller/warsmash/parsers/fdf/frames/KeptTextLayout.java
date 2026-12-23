package com.etheller.warsmash.parsers.fdf.frames;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;

/** Text as its font laid it out, kept until the text, the font, its sizes or its color change. */
public final class KeptTextLayout {
	private final GlyphLayout layout = new GlyphLayout();
	private String text;
	private BitmapFont font;
	private float scaleX;
	private float scaleY;
	private float lineHeight;
	private int color;

	/** The text in the color the font has now. */
	public GlyphLayout of(final BitmapFont font, final String text) {
		final float scaleX = font.getScaleX();
		final float scaleY = font.getScaleY();
		final float lineHeight = font.getLineHeight();
		final int color = font.getColor().toIntBits();
		if ((this.font != font) || !text.equals(this.text) || (this.scaleX != scaleX) || (this.scaleY != scaleY)
				|| (this.lineHeight != lineHeight) || (this.color != color)) {
			this.layout.setText(font, text);
			this.text = text;
			this.font = font;
			this.scaleX = scaleX;
			this.scaleY = scaleY;
			this.lineHeight = lineHeight;
			this.color = color;
		}
		return this.layout;
	}
}
