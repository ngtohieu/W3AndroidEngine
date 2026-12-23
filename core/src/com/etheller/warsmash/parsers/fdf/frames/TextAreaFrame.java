package com.etheller.warsmash.parsers.fdf.frames;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.util.LineBreaks;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;

public class TextAreaFrame extends ControlFrame implements ScrollBarFrame.ScrollBarChangeListener {
	// TODO where are these colors in the UI definition files?
	private final List<String> listItems = new ArrayList<>();
	private final List<StringFrame> stringFrames = new ArrayList<>();
	private BitmapFont frameFont;
	private float lineHeight;
	private float lineGap;
	private float inset;
	private int maxLines;
	/** The text the first lines were broken from, or null when they were given as lines. */
	private String text;
	private int textLines;
	private float textWidth;
	/** The lines of the paragraphs the text has, by the color they start in and their text, for {@link #wrappedWidth}. */
	private Map<String, Paragraph> wrapped = new HashMap<>();
	private float wrappedWidth;

	private GameUI gameUI;
	private Viewport viewport;
	private ScrollBarFrame scrollBarFrame;
	private boolean autoScroll;

	public TextAreaFrame(final String name, final UIFrame parent, final Viewport viewport) {
		super(name, parent);
	}

	public void setLineGap(final float lineGap) {
		this.lineGap = lineGap;
	}

	public void setLineHeight(final float lineHeight) {
		this.lineHeight = lineHeight;
	}

	public void setInset(final float inset) {
		this.inset = inset;
	}

	public void setMaxLines(final int maxLines) {
		this.maxLines = maxLines;
	}

	public void setScrollBarFrame(final ScrollBarFrame scrollBarFrame) {
		scriptChild(this.scrollBarFrame, scrollBarFrame);
		this.scrollBarFrame = scrollBarFrame;
		// TODO might be a better place to add these set points, but we definitely need
		// them
		scrollBarFrame
				.addSetPoint(new SetPoint(FramePoint.TOPRIGHT, this, FramePoint.TOPRIGHT, -this.inset, -this.inset));
		scrollBarFrame.addSetPoint(
				new SetPoint(FramePoint.BOTTOMRIGHT, this, FramePoint.BOTTOMRIGHT, -this.inset, this.inset));
		scrollBarFrame.setChangeListener(this);
	}

	public ScrollBarFrame getScrollBarFrame() {
		return this.scrollBarFrame;
	}

	public void setFrameFont(final BitmapFont frameFont) {
		this.frameFont = frameFont;
		this.wrapped = new HashMap<>();
	}

	@Override
	protected void innerPositionBounds(final GameUI gameUI, final Viewport viewport) {
		this.gameUI = gameUI;
		this.viewport = viewport;
		super.innerPositionBounds(gameUI, viewport);
		if ((this.text != null) && (this.textWidth != lineWidth())) {
			breakText(gameUI);
		}
		updateUI(gameUI, viewport);
	}

	private void positionChildren(final GameUI gameUI, final Viewport viewport) {
		for (final StringFrame frame : this.stringFrames) {
			frame.positionBounds(gameUI, viewport);
		}
		if (this.scrollBarFrame != null) {
			this.scrollBarFrame.positionBounds(gameUI, viewport);
		}
	}

	@Override
	protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont, final GlyphLayout glyphLayout) {
		super.internalRender(batch, baseFont, glyphLayout);
		for (final StringFrame frame : this.stringFrames) {
			frame.render(batch, baseFont, glyphLayout);
		}
		if (this.scrollBarFrame != null) {
			this.scrollBarFrame.render(batch, baseFont, glyphLayout);
		}
	}

	public void addItem(final String item, final GameUI gameUI, final Viewport viewport) {
		this.listItems.add(item);
		while (this.listItems.size() > this.maxLines) {
			// TODO this is not performant
			this.listItems.remove(0);
			forgetText();
		}
		if (this.autoScroll && (this.scrollBarFrame != null)) {
			// The bar's lowest value shows the last lines.
			this.scrollBarFrame.setValue(gameUI, viewport, 0);
		}
		updateUI(gameUI, viewport);
		notifyValues();
	}

	public void setAutoScroll(final boolean autoScroll) {
		this.autoScroll = autoScroll;
	}

	public void setItems(final List<String> items, final GameUI gameUI, final Viewport viewport) {
		forgetText();
		this.listItems.clear();
		this.listItems.addAll(items);
		updateUI(gameUI, viewport);
		notifyValues();
	}

	/**
	 * Fills the area with text, broken into lines at |n and wherever a word does not fit; a color started on one line
	 * goes on in the next.
	 */
	public void setText(final String text, final GameUI gameUI, final Viewport viewport) {
		SimThreadGuard.assertGl();
		this.listItems.clear();
		this.text = text;
		this.textLines = 0;
		breakText(gameUI);
		updateUI(gameUI, viewport);
		notifyValues();
	}

	/** The text the area was given, and the lines added to it. */
	public String getText() {
		final String added = String.join("|n", this.listItems.subList(this.textLines, this.listItems.size()));
		if (this.text == null) {
			return added;
		}
		return this.textLines == this.listItems.size() ? this.text : this.text + "|n" + added;
	}

	/** The text of {@link #setText}, or null when the area was only given lines. */
	public String getBrokenText() {
		return this.text;
	}

	/** The lines after the broken text, or all of them without one. */
	public List<String> getAddedLines() {
		return new ArrayList<>(this.listItems.subList(this.textLines, this.listItems.size()));
	}

	/** Fills the area with what {@link #getBrokenText} and {@link #getAddedLines} told. */
	public void restoreText(final String text, final List<String> addedLines, final GameUI gameUI,
			final Viewport viewport) {
		this.listItems.clear();
		this.text = text;
		this.textLines = 0;
		if (text != null) {
			breakText(gameUI);
		}
		this.listItems.addAll(addedLines);
		updateUI(gameUI, viewport);
		notifyValues();
	}

	private void forgetText() {
		this.text = null;
		this.textLines = 0;
	}

	private float lineWidth() {
		final float width = this.renderBounds.width - (this.inset * 2);
		return this.scrollBarFrame == null ? width : width - this.scrollBarFrame.getAssignedWidth();
	}

	/** Breaks the text for the width the area has now; the lines added after it stay as they are. */
	private void breakText(final GameUI gameUI) {
		this.textWidth = lineWidth();
		final List<String> lines = wrapText(this.text, gameUI);
		this.listItems.subList(0, this.textLines).clear();
		this.listItems.addAll(0, lines);
		this.textLines = lines.size();
	}

	/**
	 * Breaks a text into lines ahead of the {@link #setText} that will show it, or one that adds to it: measuring a long
	 * log takes many times what showing it does. Only for an area that was laid out, as the width decides the lines.
	 */
	public void prepareText(final String text, final GameUI gameUI) {
		SimThreadGuard.assertGl();
		if (lineWidth() > 0) {
			wrapText(text, gameUI);
		}
	}

	/** {@link #wrap}, with the paragraphs of the text before this one taken as they were broken then. */
	private List<String> wrapText(final String text, final GameUI gameUI) {
		final float width = lineWidth();
		final Map<String, Paragraph> before = width == this.wrappedWidth ? this.wrapped : new HashMap<>();
		final Map<String, Paragraph> now = new HashMap<>();
		final GlyphLayout glyphLayout = gameUI.getGlyphLayout();
		final LineBreaks.Measure measure = shown -> {
			glyphLayout.setText(this.frameFont, shown);
			return glyphLayout.width;
		};
		final List<String> lines = new ArrayList<>();
		String color = "";
		for (final String paragraphText : paragraphs(text.replace("\t", "    "))) {
			final String key = color + '\n' + paragraphText;
			Paragraph paragraph = before.get(key);
			if (paragraph == null) {
				paragraph = now.get(key);
			}
			if (paragraph == null) {
				paragraph = new Paragraph();
				paragraph.endColor = wrapParagraph(paragraphText, color, paragraph.lines, width, measure);
			}
			now.put(key, paragraph);
			lines.addAll(paragraph.lines);
			color = paragraph.endColor;
		}
		this.wrapped = now;
		this.wrappedWidth = width;
		return lines;
	}

	private static final class Paragraph {
		private final List<String> lines = new ArrayList<>();
		private String endColor;
	}

	/**
	 * The lines of the text in this width. A piece of a word wider than a line alone is cut, unless the area has no
	 * width yet.
	 */
	public static List<String> wrap(final String text, final float width, final LineBreaks.Measure measure) {
		final List<String> lines = new ArrayList<>();
		String color = "";
		for (final String paragraph : paragraphs(text.replace("\t", "    "))) {
			color = wrapParagraph(paragraph, color, lines, width, measure);
		}
		return lines;
	}

	/** @return the color the next paragraph starts in */
	private static String wrapParagraph(final String paragraph, final String startColor, final List<String> lines,
			final float width, final LineBreaks.Measure measure) {
		String color = startColor;
		final StringBuilder line = new StringBuilder(color);
		boolean lineHasWord = false;
		for (final String word : paragraph.split(" ", -1)) {
			final List<String> pieces = LineBreaks.pieces(word);
			for (int pieceIndex = 0; pieceIndex < pieces.size(); pieceIndex++) {
				String piece = pieces.get(pieceIndex);
				final String candidate = lineHasWord ? line + (pieceIndex == 0 ? " " : "") + piece : line + piece;
				// Color codes standing alone between spaces show nothing that could need a line.
				final boolean onlyCodes = !piece.isEmpty() && ColorCodedText.withoutCodes(piece).isEmpty();
				if (onlyCodes || !LineBreaks.overflows(measure.width(ColorCodedText.withoutCodes(candidate)), width)) {
					line.setLength(0);
					line.append(candidate);
				}
				else {
					if (lineHasWord) {
						lines.add(line.toString());
					}
					while ((width > 0) && LineBreaks.overflows(measure.width(ColorCodedText.withoutCodes(piece)), width)) {
						final int end = fittingEnd(piece, width, measure);
						if (end == piece.length()) {
							break;
						}
						final String fitting = piece.substring(0, end);
						lines.add(color + fitting);
						color = activeColorCode(fitting, color);
						piece = piece.substring(end);
					}
					line.setLength(0);
					line.append(color).append(piece);
				}
				lineHasWord = true;
				color = activeColorCode(piece, color);
			}
		}
		lines.add(line.toString());
		return color;
	}

	/** The text between its line breaks; the second bar of "||" starts no "|n". */
	public static List<String> paragraphs(final String text) {
		final List<String> paragraphs = new ArrayList<>();
		int start = 0;
		for (int i = 0; i < text.length(); i++) {
			final char c = text.charAt(i);
			final char code = (c == '|') && ((i + 1) < text.length()) ? text.charAt(i + 1) : 0;
			if ((c == '\n') || (code == 'n') || (code == 'N')) {
				paragraphs.add(text.substring(start, i));
				start = i + (c == '\n' ? 1 : 2);
				i = start - 1;
			}
			else if (code == '|') {
				i++;
			}
		}
		paragraphs.add(text.substring(start));
		return paragraphs;
	}

	/** Where to cut the piece, see {@link LineBreaks#cutPlace}; a color code is never cut and takes no room. */
	private static int fittingEnd(final String piece, final float width, final LineBreaks.Measure measure) {
		final StringBuilder shown = new StringBuilder();
		// for each char shown, where it ends in the piece
		final int[] ends = new int[piece.length()];
		for (int i = 0; i < piece.length(); i++) {
			final int codeLength = LineBreaks.colorCodeLength(piece, i);
			if (codeLength > 0) {
				i += codeLength - 1;
				continue;
			}
			if (piece.startsWith("||", i)) {
				i++;
			}
			ends[shown.length()] = i + 1;
			shown.append(piece.charAt(i));
		}
		final int cut = LineBreaks.cutPlace(shown.toString(), width, measure);
		return cut == shown.length() ? piece.length() : ends[cut - 1];
	}

	public static String activeColorCode(final String word, final String color) {
		String active = color;
		for (int i = 0; i < word.length(); i++) {
			final int codeLength = LineBreaks.colorCodeLength(word, i);
			if (codeLength > 0) {
				active = codeLength == 2 ? "" : word.substring(i, i + codeLength);
				i += codeLength - 1;
			}
			else if (word.startsWith("||", i)) {
				i++;
			}
		}
		return active;
	}

	public void removeItem(final String item, final GameUI gameUI, final Viewport viewport) {
		forgetText();
		this.listItems.remove(item);
		updateUI(gameUI, viewport);
		notifyValues();
	}

	public void removeItem(final int index, final GameUI gameUI, final Viewport viewport) {
		forgetText();
		this.listItems.remove(index);
		updateUI(gameUI, viewport);
		notifyValues();
	}

	public void removeAllItems() {
		forgetText();
		this.listItems.clear();
		updateUI(this.gameUI, this.viewport);
		notifyValues();
	}

	private void updateUI(final GameUI gameUI, final Viewport viewport) {
		StringFrame prev = null;
		// An area a script makes without a template has no line height of its own.
		final float lineHeight = this.lineHeight > 0 ? this.lineHeight : this.frameFont.getLineHeight();
		final int numStringFrames = (int) (Math
				.floor((this.renderBounds.height - (this.inset * 2)) / (lineHeight + this.lineGap)));
		final int scrollOffset = computeScrollOffset(numStringFrames);
		if (numStringFrames != this.stringFrames.size()) {
			this.stringFrames.clear();
			for (int stringFrameIndex = 0; stringFrameIndex < numStringFrames; stringFrameIndex++) {
				final int index = stringFrameIndex + scrollOffset;
				final StringFrame stringFrame = new StringFrame("LISTY" + index, this, Color.WHITE, TextJustify.LEFT,
						TextJustify.MIDDLE, this.frameFont, null, null, null);
				if (index < this.listItems.size()) {
					gameUI.setText(stringFrame, this.listItems.get(index));
				} else {
					gameUI.setText(stringFrame, "");
				}
				stringFrame.setWidth(this.renderBounds.width - (this.inset * 2));
				stringFrame.setHeight(lineHeight);
				if (prev != null) {
					stringFrame.addSetPoint(
							new SetPoint(FramePoint.TOPLEFT, prev, FramePoint.BOTTOMLEFT, 0, -this.lineGap));
				} else {
					stringFrame.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this, FramePoint.TOPLEFT, this.inset,
							-this.inset - this.lineGap));
				}
				this.stringFrames.add(stringFrame);
				prev = stringFrame;
			}
		} else {
			for (int stringFrameIndex = 0; stringFrameIndex < numStringFrames; stringFrameIndex++) {
				final int index = stringFrameIndex + scrollOffset;
				final StringFrame stringFrame = this.stringFrames.get(stringFrameIndex);
				if (index < this.listItems.size()) {
					gameUI.setText(stringFrame, this.listItems.get(index));
				} else {
					gameUI.setText(stringFrame, "");
				}
			}
		}
		if (this.scrollBarFrame != null) {
			this.scrollBarFrame.setVisible(this.listItems.size() > numStringFrames);
		}
		positionChildren(gameUI, viewport);
	}

	private int computeScrollOffset(final int numStringFrames) {
		int scrollOffset;
		if ((this.scrollBarFrame != null) && (this.listItems.size() > numStringFrames)) {
			scrollOffset = (int) Math
					.ceil(((100 - this.scrollBarFrame.getValue()) / 100f) * (this.listItems.size() - numStringFrames));
		} else {
			scrollOffset = 0;
		}
		return scrollOffset;
	}

	@Override
	public UIFrame touchDown(final float screenX, final float screenY, final int button) {
		if (isVisible() && this.renderBounds.contains(screenX, screenY)) {
			if (this.scrollBarFrame != null) {
				final UIFrame sliderFrameChildUnderMouse = this.scrollBarFrame.touchDown(screenX, screenY, button);
				if (sliderFrameChildUnderMouse != null) {
					return sliderFrameChildUnderMouse;
				}
			}
		}
		return super.touchDown(screenX, screenY, button);
	}

	@Override
	public UIFrame touchUp(final float screenX, final float screenY, final int button) {
		if (isVisible() && this.renderBounds.contains(screenX, screenY)) {
			if (this.scrollBarFrame != null) {
				final UIFrame sliderFrameChildUnderMouse = this.scrollBarFrame.touchUp(screenX, screenY, button);
				if (sliderFrameChildUnderMouse != null) {
					return sliderFrameChildUnderMouse;
				}
			}
		}
		return super.touchUp(screenX, screenY, button);
	}

	@Override
	public UIFrame getFrameChildUnderMouse(final float screenX, final float screenY) {
		if (isVisible() && this.renderBounds.contains(screenX, screenY)) {
			if (this.scrollBarFrame != null) {
				final UIFrame sliderFrameChildUnderMouse = this.scrollBarFrame.getFrameChildUnderMouse(screenX,
						screenY);
				if (sliderFrameChildUnderMouse != null) {
					return sliderFrameChildUnderMouse;
				}
			}
		}
		return super.getFrameChildUnderMouse(screenX, screenY);
	}

	@Override
	public void onChange(final GameUI gameUI, final Viewport uiViewport, final int newValue) {
		updateUI(gameUI, uiViewport);
	}
}
