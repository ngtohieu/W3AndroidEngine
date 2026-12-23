package com.etheller.warsmash.parsers.fdf.frames;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.AnchorDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;

public class SingleStringFrame extends AbstractRenderableFrame {
	private Color color;
	private String text = "Default string";
	private final TextJustify justifyH;
	private final TextJustify justifyV;
	private BitmapFont frameFont;
	private Color fontShadowColor;
	private float fontShadowOffsetX;
	private float fontShadowOffsetY;
	private float alpha = 1.0f;
	private final KeptTextLayout textLayout = new KeptTextLayout();
	private KeptTextLayout shadowLayout;
	private float lineX;
	private float lineY;

	public SingleStringFrame(final String name, final UIFrame parent, final Color color, final TextJustify justifyH,
			final TextJustify justifyV, final BitmapFont frameFont) {
		super(name, parent);
		if (color == null) {
			throw new IllegalArgumentException();
		}
		this.color = color;
		this.justifyH = justifyH;
		this.justifyV = justifyV;
		this.frameFont = frameFont;
		this.text = name;
	}

	@Override
	public void addAnchor(final AnchorDefinition anchorDefinition) {
		super.addAnchor(anchorDefinition);
		if (anchorDefinition.getMyPoint() == FramePoint.TOPLEFT) {
			this.lineX = anchorDefinition.getX();
			this.lineY = anchorDefinition.getY();
		}
	}

	/** The place of this piece of a line of text in its string frame, as its top left anchor sets it. */
	float getLineX() {
		return this.lineX;
	}

	float getLineY() {
		return this.lineY;
	}

	public void setFont(final BitmapFont frameFont) {
		this.frameFont = frameFont;
	}

	public void setText(final String text) {
		if (text == null) {
			throw new IllegalArgumentException();
		}
		this.text = text;
	}

	public void setColor(final Color color) {
		if (color == null) {
			throw new IllegalArgumentException();
		}
		this.color = color;
	}

	public Color getColor() {
		return this.color;
	}

	public void setFontShadowColor(final Color fontShadowColor) {
		this.fontShadowColor = fontShadowColor;
	}

	public void setFontShadowOffsetX(final float fontShadowOffsetX) {
		this.fontShadowOffsetX = fontShadowOffsetX;
	}

	public void setFontShadowOffsetY(final float fontShadowOffsetY) {
		this.fontShadowOffsetY = fontShadowOffsetY;
	}

	@Override
	protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont, final GlyphLayout glyphLayout) {
		this.frameFont.setColor(this.color.r, this.color.g, this.color.b, this.color.a * this.alpha);
		final GlyphLayout textLayout = this.textLayout.of(this.frameFont, this.text);
		final float x;
		switch (this.justifyH) {
		case CENTER:
			x = this.renderBounds.x + ((this.renderBounds.width - textLayout.width) / 2);
			break;
		case RIGHT:
			x = (this.renderBounds.x + this.renderBounds.width) - textLayout.width;
			break;
		case LEFT:
		default:
			x = this.renderBounds.x;
			break;
		}
		final float y;
		switch (this.justifyV) {
		case MIDDLE:
			// Centred on the letters themselves; the line height adds spacing below them and lifted the text.
			y = this.renderBounds.y + ((this.renderBounds.height + this.frameFont.getCapHeight()) / 2);
			break;
		case TOP:
			y = (this.renderBounds.y + this.renderBounds.height);
			break;
		case BOTTOM:
		default:
			y = this.renderBounds.y + this.frameFont.getLineHeight();
			break;
		}
		if (this.fontShadowColor != null) {
			this.frameFont.setColor(this.fontShadowColor.r, this.fontShadowColor.g, this.fontShadowColor.b,
					this.fontShadowColor.a * this.alpha);
			if (this.shadowLayout == null) {
				this.shadowLayout = new KeptTextLayout();
			}
			this.frameFont.draw(batch, this.shadowLayout.of(this.frameFont, this.text), x + this.fontShadowOffsetX,
					y + this.fontShadowOffsetY);
			this.frameFont.setColor(this.color.r, this.color.g, this.color.b, this.color.a * this.alpha);
		}
		this.frameFont.draw(batch, textLayout, x, y);
	}

	@Override
	protected void innerPositionBounds(final GameUI gameUI, final Viewport viewport) {
	}

	public void setAlpha(final float alpha) {
		this.alpha = alpha;

	}
}
