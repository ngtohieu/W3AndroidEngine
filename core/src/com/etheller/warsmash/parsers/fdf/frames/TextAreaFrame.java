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
	/** The lines as they are shown: those of the text, then those of what was added. */
	private final List<String> listItems = new ArrayList<>();
	/** What was added after the text, as it was given, each broken into its own lines. */
	private final List<Added> added = new ArrayList<>();
	private final List<StringFrame> stringFrames = new ArrayList<>();
	private BitmapFont frameFont;
	private float lineHeight;
	private float lineGap;
	private float inset;
	/** How many lines are kept, one for each text added; 0 for all, as for a definition that names no number. */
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
	/** The first line shown, which stays where it is while lines are added; -1 while the scroll bar tells it. */
	private int firstLine = -1;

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
		if (((this.text != null) || !this.added.isEmpty()) && (this.textWidth != lineWidth())) {
			breakLines(gameUI);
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
		int first = computeScrollOffset(this.stringFrames.size());
		final Added more = new Added(item);
		breakAdded(more, gameUI);
		this.added.add(more);
		this.listItems.addAll(more.lines);
		// A text added counts as one line however it is broken, so that what is kept is the same on every screen.
		while ((this.maxLines > 0) && ((this.textLines + this.added.size()) > this.maxLines)) {
			forgetText();
			final int lines = this.added.remove(0).lines.size();
			this.listItems.subList(0, lines).clear();
			first -= lines;
		}
		showAdded(Math.max(0, first), gameUI, viewport);
		updateUI(gameUI, viewport);
		notifyValues();
	}

	/** Goes to the end of what was added, or keeps the first line and moves the bar for the lines there are now. */
	private void showAdded(final int first, final GameUI gameUI, final Viewport viewport) {
		if (this.scrollBarFrame == null) {
			return;
		}
		if (this.autoScroll) {
			// The bar's lowest value shows the last lines.
			this.scrollBarFrame.setValue(gameUI, viewport, 0);
		}
		else if (this.scrollBarFrame.getValue() > 0) {
			this.firstLine = first;
			final int hidden = this.listItems.size() - this.stringFrames.size();
			if (hidden > 0) {
				this.scrollBarFrame.setRange(this.scrollBarFrame.getMaxValue(), barValue(hidden));
			}
		}
	}

	/**
	 * Moves the text a number of lines; positive shows later ones.
	 *
	 * @return false for an area without a scroll bar, which cannot scroll
	 */
	public boolean scrollLines(final GameUI gameUI, final Viewport viewport, final int lines) {
		if (this.scrollBarFrame == null) {
			return false;
		}
		final int hidden = this.listItems.size() - this.stringFrames.size();
		if ((hidden > 0) && (lines != 0)) {
			final int first = Math.max(0, Math.min(hidden, computeScrollOffset(this.stringFrames.size()) + lines));
			this.firstLine = first;
			this.scrollBarFrame.setValue(gameUI, viewport, barValue(hidden));
			// The bar counts in percent, which is less exact in a long text.
			this.firstLine = first;
			updateUI(gameUI, viewport);
		}
		return true;
	}

	private int barValue(final int hidden) {
		return 100 - Math.round((Math.min(this.firstLine, hidden) * 100f) / hidden);
	}

	public void setAutoScroll(final boolean autoScroll) {
		this.autoScroll = autoScroll;
	}

	public void setItems(final List<String> items, final GameUI gameUI, final Viewport viewport) {
		clearLines();
		for (final String item : items) {
			this.added.add(new Added(item));
		}
		breakLines(gameUI);
		updateUI(gameUI, viewport);
		notifyValues();
	}

	/**
	 * Fills the area with text, broken into lines at |n and wherever a word does not fit; a color started on one line
	 * goes on in the next.
	 */
	public void setText(final String text, final GameUI gameUI, final Viewport viewport) {
		SimThreadGuard.assertGl();
		clearLines();
		this.text = text;
		breakLines(gameUI);
		updateUI(gameUI, viewport);
		notifyValues();
	}

	/** The text the area was given, and the lines added to it. */
	public String getText() {
		final String added = String.join("|n", getAddedLines());
		if (this.text == null) {
			return added;
		}
		return this.added.isEmpty() ? this.text : this.text + "|n" + added;
	}

	/** The text of {@link #setText}, or null when the area was only given lines. */
	public String getBrokenText() {
		return this.text;
	}

	/** What was added after the broken text, or everything without one, not broken for the width of the area. */
	public List<String> getAddedLines() {
		final List<String> texts = new ArrayList<>(this.added.size());
		for (final Added one : this.added) {
			texts.add(one.text);
		}
		return texts;
	}

	/** Fills the area with what {@link #getBrokenText} and {@link #getAddedLines} told. */
	public void restoreText(final String text, final List<String> addedLines, final GameUI gameUI,
			final Viewport viewport) {
		clearLines();
		this.text = text;
		for (final String line : addedLines) {
			this.added.add(new Added(line));
		}
		breakLines(gameUI);
		if (!addedLines.isEmpty()) {
			showAdded(0, gameUI, viewport);
		}
		updateUI(gameUI, viewport);
		notifyValues();
	}

	private void clearLines() {
		this.listItems.clear();
		this.added.clear();
		this.text = null;
		this.textLines = 0;
		this.firstLine = -1;
	}

	/** The lines the text is broken into stand for themselves from here on. */
	private void forgetText() {
		final List<Added> lines = new ArrayList<>(this.textLines);
		for (final String line : this.listItems.subList(0, this.textLines)) {
			final Added one = new Added(line);
			one.lines.add(line);
			lines.add(one);
		}
		this.added.addAll(0, lines);
		this.text = null;
		this.textLines = 0;
	}

	private float lineWidth() {
		final float width = this.renderBounds.width - (this.inset * 2);
		return this.scrollBarFrame == null ? width : width - this.scrollBarFrame.getAssignedWidth();
	}

	/** Breaks the text and what was added to it for the width the area has now. */
	private void breakLines(final GameUI gameUI) {
		this.textWidth = lineWidth();
		this.listItems.clear();
		this.textLines = 0;
		if (this.text != null) {
			this.listItems.addAll(wrapText(this.text, gameUI));
			this.textLines = this.listItems.size();
		}
		for (final Added one : this.added) {
			breakAdded(one, gameUI);
			this.listItems.addAll(one.lines);
		}
	}

	/** Each text added starts in the area's own color. */
	private void breakAdded(final Added one, final GameUI gameUI) {
		final float width = lineWidth();
		one.lines.clear();
		if (width > 0) {
			one.lines.addAll(wrap(one.text, width, measure(gameUI)));
		}
		else {
			// broken when the area is laid out
			one.lines.add(one.text);
		}
	}

	private LineBreaks.Measure measure(final GameUI gameUI) {
		final GlyphLayout glyphLayout = gameUI.getGlyphLayout();
		return shown -> {
			glyphLayout.setText(this.frameFont, shown);
			return glyphLayout.width;
		};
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
		final LineBreaks.Measure measure = measure(gameUI);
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

	private static final class Added {
		private final String text;
		private final List<String> lines = new ArrayList<>(1);

		private Added(final String text) {
			this.text = text;
		}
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
		final int index = getAddedLines().indexOf(item);
		if (index != -1) {
			this.added.remove(index);
			breakLines(gameUI);
		}
		updateUI(gameUI, viewport);
		notifyValues();
	}

	public void removeItem(final int index, final GameUI gameUI, final Viewport viewport) {
		forgetText();
		this.added.remove(index);
		breakLines(gameUI);
		updateUI(gameUI, viewport);
		notifyValues();
	}

	public void removeAllItems() {
		clearLines();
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
			if (this.firstLine >= 0) {
				return Math.min(this.firstLine, this.listItems.size() - numStringFrames);
			}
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
		this.firstLine = -1;
		updateUI(gameUI, uiViewport);
	}
}
