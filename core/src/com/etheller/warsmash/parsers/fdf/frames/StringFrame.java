package com.etheller.warsmash.parsers.fdf.frames;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer.ShapeType;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.AnchorDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.util.KeyMarks;
import com.etheller.warsmash.util.TextLines;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;

public class StringFrame extends AbstractRenderableFrame {
	private final List<SingleStringFrame> internalFrames = new ArrayList<>();
	private Color color;
	private String text = "Default string";
	private String displayText = this.text;
	private TextJustify justifyH;
	/** How the lines lie within the block of text, where justifyH places the block in the frame. */
	private TextJustify lineJustifyH;
	private TextJustify justifyV;
	private BitmapFont frameFont;
	/** The font the frame's definition or a script gives it, while a smaller one may be in use for a long text. */
	private BitmapFont ownFont;
	private Color fontShadowColor;
	private float fontShadowOffsetX;
	private float fontShadowOffsetY;
	private float alpha = 1.0f;
	private final SimpleFrame internalFramesContainer;
	private float predictedViewportHeight;
	private float predictedViewportWidth;
	/** Distance between lines when it is not the font's own height. */
	private float lineSpacing;

	// Made on first use: a renderer made with the class would hold a mesh and a shader of the GL context that
	// first loaded it, for every later game activity too.
	private static ShapeRenderer shapeRenderer;
	private final Color fontHighlightColor;
	private final Color fontDisabledColor;
	private final Color fontColor;
	private boolean passwordField;
	/** Whether the text names a button, see {@link #setButtonLabel}. */
	private boolean buttonLabel;
	private boolean laidOutForTouch;
	private GameUI labelUi;
	private Viewport labelViewport;
	// What the internal frames were last laid out from: positionBounds runs for every frame of a tree each time it
	// moves, and the same text in the same frame lays out the same lines.
	private String layoutText;
	private BitmapFont layoutFont;
	private float layoutFontScale;
	private float layoutFontLineHeight;
	private float layoutWidth;
	private boolean wrapToAnchors;
	private float layoutLineSpacing;
	private TextJustify layoutJustifyH;
	private TextJustify layoutLineJustifyH;
	private TextJustify layoutJustifyV;
	private Color layoutColor;
	/** Where the frame was when its lines were last placed in it; none while new lines have no place yet. */
	private final Rectangle placedBounds = new Rectangle();
	private boolean linesPlaced;

	public StringFrame(final String name, final UIFrame parent, final Color color, final TextJustify justifyH,
			final TextJustify justifyV, final BitmapFont frameFont, final String text, final Color fontHighlightColor,
			final Color fontDisabledColor) {
		super(name, parent);
		this.fontColor = color;
		this.color = color;
		this.justifyH = justifyH;
		this.lineJustifyH = justifyH;
		this.justifyV = justifyV;
		this.frameFont = frameFont;
		this.ownFont = frameFont;
		this.text = text;
		this.displayText = text;
		this.fontHighlightColor = fontHighlightColor;
		this.fontDisabledColor = fontDisabledColor;
		this.internalFramesContainer = new SimpleFrame(null, this);
	}

	public void setJustifyV(final TextJustify justifyV) {
		this.justifyV = justifyV;
	}

	public void setJustifyH(final TextJustify justifyH) {
		this.justifyH = justifyH;
		this.lineJustifyH = justifyH;
	}

	public void setLineJustifyH(final TextJustify lineJustifyH) {
		this.lineJustifyH = lineJustifyH;
	}

	public String getText() {
		return this.text;
	}

	/**
	 * The name of a button is shown without the key at its end while the game is played by touch. The text, which a
	 * script can read and which tells the button's key, stays whole.
	 */
	public void setButtonLabel(final boolean buttonLabel) {
		this.buttonLabel = buttonLabel;
	}

	public String getDisplayText() {
		return this.displayText;
	}

	/** What is drawn in the place of the text, until the text is set again; laid out by the next positionBounds. */
	public void setDisplayText(final String displayText) {
		this.displayText = displayText;
	}

	public void setText(final String text, final GameUI gameUI, final Viewport viewport) {
		if (text == null) {
			throw new IllegalArgumentException();
		}
		this.text = text;
		notifyValues();
		if (this.passwordField) {
			final StringBuilder displayTextBuilder = new StringBuilder();
			for (int i = 0; i < text.length(); i++) {
				displayTextBuilder.append('*');
			}
			this.displayText = displayTextBuilder.toString();
		}
		else {
			// The fonts have no tab glyph; it would draw as a box.
			this.displayText = text.replace("\t", "    ");
		}
		positionBounds(gameUI, viewport);
	}

	/**
	 * A scaled text between two points stays at the side it is set against and grows away from it: maps place a title
	 * by two corners and scale it to fill them.
	 */
	@Override
	public float getScalePivotX() {
		if (!isPlacedBySeveralPoints()) {
			return super.getScalePivotX();
		}
		final float fraction = this.justifyH == TextJustify.LEFT ? 0 : this.justifyH == TextJustify.RIGHT ? 1 : 0.5f;
		return this.renderBounds.x + (this.renderBounds.width * fraction);
	}

	@Override
	public float getScalePivotY() {
		if (!isPlacedBySeveralPoints()) {
			return super.getScalePivotY();
		}
		final float fraction = this.justifyV == TextJustify.TOP ? 1 : this.justifyV == TextJustify.BOTTOM ? 0 : 0.5f;
		return this.renderBounds.y + (this.renderBounds.height * fraction);
	}

	public void setColor(final Color color) {
		for (final SingleStringFrame internalFrame : this.internalFrames) {
			if (internalFrame.getColor() == this.color) {
				internalFrame.setColor(color);
			}
		}
		if (this.layoutColor == this.color) {
			// The lines have the new color already and need no new layout for it.
			this.layoutColor = color;
		}
		this.color = color;
	}

	/** A script's text wraps at the width its points give it, as the game's does, not only at a width set on it. */
	public void setWrapToAnchors(final boolean wrapToAnchors) {
		this.wrapToAnchors = wrapToAnchors;
	}

	public Color getColor() {
		return this.color;
	}

	public Color getFontOriginalColor() {
		return this.fontColor;
	}

	public Color getFontDisabledColor() {
		return this.fontDisabledColor;
	}

	public Color getFontHighlightColor() {
		return this.fontHighlightColor;
	}

	public Color getFontShadowColor() {
		return this.fontShadowColor;
	}

	/** The part of its own size the text is shown at: its shadow comes nearer as the letters get smaller. */
	private float shownShare() {
		return this.frameFont == this.ownFont ? 1 : this.frameFont.getLineHeight() / this.ownFont.getLineHeight();
	}

	public void setFontShadowColor(final Color fontShadowColor) {
		this.fontShadowColor = fontShadowColor;
		for (final SingleStringFrame internalFrame : this.internalFrames) {
			internalFrame.setFontShadowColor(fontShadowColor);
		}
	}

	public void setFontShadowOffsetX(final float fontShadowOffsetX) {
		this.fontShadowOffsetX = fontShadowOffsetX;
		for (final SingleStringFrame internalFrame : this.internalFrames) {
			internalFrame.setFontShadowOffsetX(fontShadowOffsetX * shownShare());
		}
	}

	public void setFontShadowOffsetY(final float fontShadowOffsetY) {
		this.fontShadowOffsetY = fontShadowOffsetY;
		for (final SingleStringFrame internalFrame : this.internalFrames) {
			internalFrame.setFontShadowOffsetY(fontShadowOffsetY * shownShare());
		}
	}

	@Override
	protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont, final GlyphLayout glyphLayout) {
		if ((this.labelUi != null) && (this.laidOutForTouch != TouchInputRouter.isActive())) {
			// The control scheme was changed in the game.
			positionBounds(this.labelUi, this.labelViewport);
		}
		this.internalFramesContainer.render(batch, baseFont, glyphLayout);

		if (GameUI.DEBUG) {
			batch.end();
			if (shapeRenderer == null) {
				shapeRenderer = new ShapeRenderer();
			}
			shapeRenderer.setProjectionMatrix(batch.getProjectionMatrix());
			shapeRenderer.setColor(1f, 1f, 1f, 1f);
			shapeRenderer.begin(ShapeType.Line);
			shapeRenderer.rect(this.renderBounds.x, this.renderBounds.y, this.renderBounds.width,
					this.renderBounds.height);

			shapeRenderer.end();

			batch.begin();
		}
	}

	@Override
	public void positionBounds(final GameUI gameUI, final Viewport viewport) {
		if (this.buttonLabel) {
			this.laidOutForTouch = TouchInputRouter.isActive();
			this.labelUi = gameUI;
			this.labelViewport = viewport;
		}
		createInternalFrames(gameUI.getGlyphLayout(),
				this.wrapToAnchors ? anchoredWidth(gameUI, viewport) : getAssignedWidth());
		if (getAssignedHeight() == 0) {
			this.renderBounds.height = getPredictedViewportHeight();
		}
		if (getAssignedWidth() == 0) {
			this.renderBounds.width = getPredictedViewportWidth();
		}
		super.positionBounds(gameUI, viewport);
	}

	@Override
	protected void innerPositionBounds(final GameUI gameUI, final Viewport viewport) {
		// The same text is set again in every frame. The frame itself is placed each time, since what it hangs on may
		// have moved, but its lines are not when it stayed where it was.
		if (this.linesPlaced && (this.placedBounds.x == this.renderBounds.x)
				&& (this.placedBounds.y == this.renderBounds.y) && (this.placedBounds.width == this.renderBounds.width)
				&& (this.placedBounds.height == this.renderBounds.height)) {
			return;
		}
		this.internalFramesContainer.positionBounds(gameUI, viewport);
		this.placedBounds.set(this.renderBounds);
		this.linesPlaced = true;
	}

	/**
	 * Centered text centers each of its lines, not only the block of them. A line of several colors is several frames
	 * at the same height.
	 */
	private void centerLines(final float width) {
		final Map<Float, Float> lineEnds = new HashMap<>();
		for (final SingleStringFrame internalFrame : this.internalFrames) {
			lineEnds.merge(internalFrame.getLineY(), internalFrame.getLineX() + internalFrame.getAssignedWidth(),
					Math::max);
		}
		for (final SingleStringFrame internalFrame : this.internalFrames) {
			final float lineY = internalFrame.getLineY();
			internalFrame.addAnchor(new AnchorDefinition(FramePoint.TOPLEFT,
					internalFrame.getLineX() + ((width - lineEnds.get(lineY)) / 2), lineY));
		}
	}

	/**
	 * Splits the text into one frame per run of one color on one line. "|cAARRGGBB" starts a color, "|r" ends it and
	 * "|n" breaks the line, "||" is one bar; spaces next to them are kept. Text wraps at spaces, and between full width characters,
	 * when the frame has a width; a color change alone is no place to wrap.
	 */
	private void createInternalFrames(final GlyphLayout glyphLayout, final float wrapWidth) {
		// text layout shares libGDX state across all layouts (its run pool)
		SimThreadGuard.assertGl();
		final String text = this.buttonLabel ? KeyMarks.shown(this.displayText) : this.displayText;
		final float fontScale = this.frameFont.getScaleX();
		final float fontLineHeight = this.frameFont.getLineHeight();
		final float lineSpacing = getLineSpacing();
		if ((this.layoutText != null) && this.layoutText.equals(text) && (this.layoutFont == this.frameFont)
				&& (this.layoutFontScale == fontScale) && (this.layoutFontLineHeight == fontLineHeight)
				&& (this.layoutWidth == wrapWidth) && (this.layoutLineSpacing == lineSpacing)
				&& (this.layoutJustifyH == this.justifyH) && (this.layoutLineJustifyH == this.lineJustifyH)
				&& (this.layoutJustifyV == this.justifyV) && (this.layoutColor == this.color)) {
			return;
		}
		this.linesPlaced = false;
		this.layoutText = text;
		this.layoutFont = this.frameFont;
		this.layoutFontScale = fontScale;
		this.layoutFontLineHeight = fontLineHeight;
		this.layoutWidth = wrapWidth;
		this.layoutLineSpacing = lineSpacing;
		this.layoutJustifyH = this.justifyH;
		this.layoutLineJustifyH = this.lineJustifyH;
		this.layoutJustifyV = this.justifyV;
		this.layoutColor = this.color;
		for (final SingleStringFrame internalFrame : this.internalFrames) {
			this.internalFramesContainer.remove(internalFrame);
		}
		this.internalFrames.clear();
		final FramePen pen = new FramePen(glyphLayout);
		final TextLines line = new TextLines(wrapWidth, pen, this.color);
		final int length = text.length();
		for (int i = 0; i < length; i++) {
			final char c = text.charAt(i);
			if ((c == '|') && ((i + 1) < length)) {
				final char escaped = text.charAt(i + 1);
				if (((escaped == 'c') || (escaped == 'C')) && ((i + 10) <= length)) {
					final Color parsed = ColorCodedText.parseColor(text.substring(i + 2, i + 10));
					if (parsed != null) {
						line.setColor(parsed);
						i += 9;
						continue;
					}
				}
				else if ((escaped == 'r') || (escaped == 'R')) {
					line.setColor(this.color);
					i++;
					continue;
				}
				else if ((escaped == 'n') || (escaped == 'N')) {
					line.breakLine();
					i++;
					continue;
				}
				line.appendChar(c);
				if (escaped == '|') {
					i++;
				}
			}
			else if ((c == '\r') || (c == '\n')) {
				if ((c == '\r') && ((i + 1) < length) && (text.charAt(i + 1) == '\n')) {
					i++;
				}
				line.breakLine();
			}
			else {
				line.appendChar(c);
			}
		}
		line.finish();
		final float usedWidthMax = pen.usedWidthMax;
		final float usedHeight = pen.lineTop + this.frameFont.getCapHeight();

		if (this.lineJustifyH == TextJustify.CENTER) {
			centerLines(usedWidthMax);
		}
		this.internalFramesContainer.setWidth(usedWidthMax);
		this.internalFramesContainer.setHeight(usedHeight);
		this.predictedViewportHeight = (usedHeight - this.frameFont.getCapHeight()) + getLineSpacing();
		this.predictedViewportWidth = usedWidthMax;

		this.internalFramesContainer.clearFramePointAssignments();
		switch (this.justifyH) {
		case CENTER:
			switch (this.justifyV) {
			case MIDDLE:
				this.internalFramesContainer.addAnchor(new AnchorDefinition(FramePoint.CENTER, 0, 0));
				break;
			case BOTTOM:
				this.internalFramesContainer.addAnchor(new AnchorDefinition(FramePoint.BOTTOM, 0, 0));
				break;
			case TOP:
			default:
				this.internalFramesContainer.addAnchor(new AnchorDefinition(FramePoint.TOP, 0, 0));
				break;
			}
			break;
		case RIGHT:
			switch (this.justifyV) {
			case MIDDLE:
				this.internalFramesContainer.addAnchor(new AnchorDefinition(FramePoint.RIGHT, 0, 0));
				break;
			case BOTTOM:
				this.internalFramesContainer.addAnchor(new AnchorDefinition(FramePoint.BOTTOMRIGHT, 0, 0));
				break;
			case TOP:
			default:
				this.internalFramesContainer.addAnchor(new AnchorDefinition(FramePoint.TOPRIGHT, 0, 0));
				break;
			}
			break;
		case LEFT:
		default:
			switch (this.justifyV) {
			case MIDDLE:
				this.internalFramesContainer.addAnchor(new AnchorDefinition(FramePoint.LEFT, 0, 0));
				break;
			case BOTTOM:
				this.internalFramesContainer.addAnchor(new AnchorDefinition(FramePoint.BOTTOMLEFT, 0, 0));
				break;
			case TOP:
			default:
				this.internalFramesContainer.addAnchor(new AnchorDefinition(FramePoint.TOPLEFT, 0, 0));
				break;
			}
			break;
		}

		for (final SingleStringFrame internalFrame : this.internalFrames) {
			this.internalFramesContainer.add(internalFrame);
		}
	}

	/**
	 * Makes a frame of each run. A run starts where its first glyph would be in the whole line, spaces before it
	 * included.
	 */
	private final class FramePen implements TextLines.Pen {
		private final GlyphLayout glyphLayout;
		private final TextPen pen = new TextPen(StringFrame.this.frameFont);
		private float lineTop;
		private float usedWidthMax;

		private FramePen(final GlyphLayout glyphLayout) {
			this.glyphLayout = glyphLayout;
		}

		@Override
		public float width(final String text) {
			this.glyphLayout.setText(StringFrame.this.frameFont, text);
			return this.glyphLayout.width;
		}

		@Override
		public float nextX(final char c) {
			return this.pen.nextX(c);
		}

		@Override
		public void pass(final String text) {
			this.pen.pass(text);
		}

		@Override
		public void newLine() {
			this.lineTop += getLineSpacing();
			this.pen.newLine();
		}

		@Override
		public void addRun(final String text, final Color color, final float x) {
			final float width = width(text);
			this.usedWidthMax = Math.max(this.usedWidthMax, x + width);
			final SingleStringFrame frame = new SingleStringFrame(text, StringFrame.this.internalFramesContainer,
					color, TextJustify.LEFT, TextJustify.TOP, StringFrame.this.frameFont);
			frame.setHeight(getLineSpacing());
			frame.setWidth(width);
			frame.setAlpha(StringFrame.this.alpha);
			frame.setFontShadowColor(StringFrame.this.fontShadowColor);
			frame.setFontShadowOffsetX(StringFrame.this.fontShadowOffsetX * shownShare());
			frame.setFontShadowOffsetY(StringFrame.this.fontShadowOffsetY * shownShare());
			frame.addAnchor(new AnchorDefinition(FramePoint.TOPLEFT, x, -this.lineTop));
			StringFrame.this.internalFrames.add(frame);
		}
	}

	public void setAlpha(final float alpha) {
		this.alpha = alpha;
		for (final SingleStringFrame internalFrame : this.internalFrames) {
			internalFrame.setAlpha(alpha);
		}

	}

	public float getPredictedViewportHeight() {
		return this.predictedViewportHeight;
	}

	public float getPredictedViewportWidth() {
		return this.predictedViewportWidth;
	}

	public float getLineSpacing() {
		return this.lineSpacing > 0 ? this.lineSpacing : this.frameFont.getLineHeight();
	}

	public void setLineSpacing(final float lineSpacing) {
		this.lineSpacing = lineSpacing;
	}

	/** A map script's font for the text; the lines are laid out again by the next setText or positionBounds. */
	public void setFrameFont(final BitmapFont frameFont) {
		this.frameFont = frameFont;
		this.ownFont = frameFont;
	}

	public BitmapFont getOwnFont() {
		return this.ownFont;
	}

	/** A font for the text that is set next, which is too long for its place in the frame's own. */
	public void setSmallerFont(final BitmapFont smallerFont) {
		this.frameFont = smallerFont;
	}

	public BitmapFont getFrameFont() {
		return this.frameFont;
	}

	public void setPasswordField(final boolean passwordField) {
		this.passwordField = passwordField;
	}
}
