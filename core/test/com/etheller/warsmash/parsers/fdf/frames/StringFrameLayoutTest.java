package com.etheller.warsmash.parsers.fdf.frames;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Array;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.testing.TestObjects;

/** The lines a text frame makes of its text, in a font whose letters are all ten wide and lines twenty high. */
class StringFrameLayoutTest {
	private static final float LETTER = 10;
	private static final float LINE = 20;

	private static final class LetterFontData extends BitmapFont.BitmapFontData {
		LetterFontData() {
			this.lineHeight = LINE;
			this.capHeight = LINE;
			this.down = -LINE;
		}

		@Override
		public BitmapFont.Glyph getGlyph(final char ch) {
			final BitmapFont.Glyph glyph = new BitmapFont.Glyph();
			glyph.id = ch;
			glyph.xadvance = (int) LETTER;
			glyph.width = ch == ' ' ? 0 : (int) LETTER;
			return glyph;
		}
	}

	/** Counts how often a text is measured. */
	private static final class CountingLayout extends GlyphLayout {
		private int measured;

		@Override
		public void setText(final BitmapFont font, final CharSequence str) {
			this.measured++;
			super.setText(font, str);
		}
	}

	/** Counts how often the lines are placed: each of them asks its container for its place. */
	private static final class CountingFrame extends StringFrame {
		private int placed;

		CountingFrame(final UIFrame parent, final TextJustify justifyH) {
			super("text", parent, Color.WHITE, justifyH, TextJustify.TOP, font(), "", Color.WHITE, Color.WHITE);
		}

		@Override
		public float getFramePointX(final FramePoint framePoint) {
			this.placed++;
			return super.getFramePointX(framePoint);
		}
	}

	private final CountingLayout glyphLayout = new CountingLayout();
	private final GameUI gameUI = TestObjects.allocate(GameUI.class);
	private final SimpleFrame root = new SimpleFrame("root", null);
	private final CountingFrame frame;

	StringFrameLayoutTest() {
		TestObjects.set(this.gameUI, "glyphLayout", this.glyphLayout);
		this.root.getRenderBounds().set(0, 0, 800, 600);
		this.frame = new CountingFrame(this.root, TextJustify.LEFT);
		this.frame.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.root, FramePoint.TOPLEFT, 0, 0));
	}

	private static BitmapFont font() {
		return new BitmapFont(new LetterFontData(), Array.with(new TextureRegion()), true);
	}

	private void setText(final String text) {
		this.frame.setText(text, this.gameUI, null);
	}

	@SuppressWarnings("unchecked")
	private List<SingleStringFrame> pieces() {
		return (List<SingleStringFrame>) TestObjects.get(this.frame, "internalFrames");
	}

	private static String textOf(final SingleStringFrame piece) {
		return (String) TestObjects.get(piece, "text");
	}

	/** The lines of the text in a frame that many letters wide, a "/" where the color changes. */
	private List<String> lines(final String text, final float letters) {
		this.frame.setWidth(letters * LETTER);
		setText(text);
		final List<String> lines = new ArrayList<>();
		float lineY = Float.NaN;
		for (final SingleStringFrame piece : pieces()) {
			if (piece.getLineY() == lineY) {
				lines.set(lines.size() - 1, lines.get(lines.size() - 1) + "/" + textOf(piece));
			}
			else {
				lineY = piece.getLineY();
				lines.add(textOf(piece));
			}
		}
		return lines;
	}

	@Test
	void unchangedTextLaysOutOnce() {
		this.frame.setWidth(5 * LETTER);
		setText("hello world");
		final int measured = this.glyphLayout.measured;
		assertTrue(measured > 0);
		setText("hello world");
		assertEquals(measured, this.glyphLayout.measured);
	}

	@Test
	void unchangedTextKeepsItsLinesInPlace() {
		this.frame.setWidth(5 * LETTER);
		setText("hello world");
		final int placed = this.frame.placed;
		assertTrue(placed > 0);
		setText("hello world");
		assertEquals(placed, this.frame.placed);
	}

	@Test
	void unchangedTextFollowsItsFrame() {
		this.frame.setWidth(5 * LETTER);
		setText("hello world");
		assertEquals(0f, pieces().get(1).getRenderBounds().x);
		this.frame.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.root, FramePoint.TOPLEFT, 30, -40));
		setText("hello world");
		assertEquals(30f, pieces().get(1).getRenderBounds().x);
		assertEquals(600f - 40f - (2 * LINE), pieces().get(1).getRenderBounds().y);
	}

	@Test
	void whatTheLayoutDependsOnLaysOutAgain() {
		this.frame.setWidth(11 * LETTER);
		setText("hello world");
		assertEquals(1, pieces().size());
		this.frame.setWidth(5 * LETTER);
		setText("hello world");
		assertEquals(2, pieces().size());

		this.frame.setLineSpacing(30);
		setText("hello world");
		assertEquals(-30f, pieces().get(1).getLineY());

		final int measured = this.glyphLayout.measured;
		this.frame.setFrameFont(font());
		setText("hello world");
		assertTrue(this.glyphLayout.measured > measured);

		this.frame.setWidth(11 * LETTER);
		this.frame.setPasswordField(true);
		setText("hello world");
		assertEquals("***********", textOf(pieces().get(0)));

		this.frame.setPasswordField(false);
		this.frame.setWidth(0);
		this.frame.setWrapToAnchors(true);
		final SimpleFrame edge = new SimpleFrame("edge", this.root);
		edge.getRenderBounds().set(11 * LETTER, 0, 1, 1);
		this.frame.addSetPoint(new SetPoint(FramePoint.TOPRIGHT, edge, FramePoint.TOPLEFT, 0, 0));
		setText("hello world");
		assertEquals(1, pieces().size());
		edge.getRenderBounds().x = 5 * LETTER;
		setText("hello world");
		assertEquals(2, pieces().size());
	}

	@Test
	void coloredWordMovesAsOne() {
		assertEquals(Arrays.asList("xxx ", "ab/cd"), lines("xxx ab|cffff0000cd|r", 7));
		assertEquals(Arrays.asList("xxx ", "ab/cd/ef gh"), lines("xxx ab|cffff0000cd|ref gh", 9));
		assertEquals(Arrays.asList("xxx /ab/ ", "gh"), lines("xxx |cffff0000ab|r gh", 7));
	}

	@Test
	void twoBarsAreOne() {
		assertEquals(Arrays.asList("a|b |"), lines("a||b |", 9));
		assertEquals(Arrays.asList("|n |r |cffff0000x"), lines("||n ||r ||cffff0000x", 30));
		assertEquals(Arrays.asList("|", "b"), lines("|||nb", 9));
	}

	@Test
	void coloredWordKeepsItsColorsAndPlaces() {
		lines("xxx ab|cffff0000cd|r", 7);
		final SingleStringFrame plain = pieces().get(1);
		final SingleStringFrame red = pieces().get(2);
		assertEquals(Color.WHITE, plain.getColor());
		assertEquals(Color.RED, red.getColor());
		assertEquals(0f, plain.getLineX());
		assertEquals(2 * LETTER, red.getLineX());
	}

	@Test
	void fullStopAfterAColoredWordNeverStartsALine() {
		assertEquals(Arrays.asList("a ", "word/."), lines("a |cffff0000word|r.", 6));
		assertEquals(Arrays.asList("\u4F60", "\u597D/\u3002"), lines("\u4F60|cffff0000\u597D|r\u3002", 2));
	}

	@Test
	void openingMarkBeforeAColorNeverEndsALine() {
		assertEquals(Arrays.asList("\u4F60", "\u300C/\u597D"), lines("\u4F60\u300C|cffff0000\u597D|r", 2));
	}

	@Test
	void fullWidthTextStillBreaksAtAColor() {
		assertEquals(Arrays.asList("\u4F60\u597D", "\u4E16/\u754C"),
				lines("\u4F60\u597D|cffff0000\u4E16|r\u754C", 2));
	}

	@Test
	void hangulWordStaysWholeAcrossAColor() {
		assertEquals(Arrays.asList("\uAC00 ", "\uB098/\uB2E4"), lines("\uAC00 \uB098|cffff0000\uB2E4|r", 3.5f));
	}

	@Test
	void exactFitStaysOnTheLine() {
		assertEquals(Arrays.asList("ab cd"), lines("ab cd", 5));
		assertEquals(Arrays.asList("ab cd ", "ef"), lines("ab cd ef", 5));
		assertEquals(Arrays.asList("ab ", "cd"), lines("ab cd", 4.9f));
	}

	@Test
	void wordWiderThanTheLineIsCut() {
		assertEquals(Arrays.asList("abcde", "fghij", "kl"), lines("abcdefghijkl", 5));
		assertEquals(Arrays.asList("xx ", "abcde", "fg xx"), lines("xx abcdefg xx", 5));
		assertEquals(Arrays.asList("abcd ", "ab"), lines("abcd ab", 4));
		assertEquals(Arrays.asList("a", "b"), lines("ab", 0.5f));
	}

	@Test
	void cutWordKeepsItsColors() {
		assertEquals(Arrays.asList("abc/de", "fghij", "k/l"), lines("abc|cffff0000defghijk|rl", 5));
		assertEquals(Color.RED, pieces().get(1).getColor());
		assertEquals(Color.RED, pieces().get(2).getColor());
		assertEquals(Color.RED, pieces().get(3).getColor());
		assertEquals(Color.WHITE, pieces().get(4).getColor());
	}

	@Test
	void surrogatePairIsNeverCut() {
		assertEquals(Arrays.asList("ab", "\uD83D\uDE00c", "d"), lines("ab\uD83D\uDE00cd", 3));
		assertEquals(Arrays.asList("\uD83D\uDE00", "\uD83D\uDE00"), lines("\uD83D\uDE00\uD83D\uDE00", 1));
	}

	@Test
	void explicitBreaksAndTabs() {
		assertEquals(Arrays.asList("ab", "", "c    d"), lines("ab|n\nc\td", 10));
	}

	@Test
	void everyLineIsCentered() {
		this.frame.setJustifyH(TextJustify.CENTER);
		lines("abcd ab|cffff0000cd|ref|ngh", 6);
		assertEquals(LETTER, pieces().get(0).getLineX());
		assertEquals(0f, pieces().get(1).getLineX());
		assertEquals(2 * LETTER, pieces().get(2).getLineX());
		assertEquals(4 * LETTER, pieces().get(3).getLineX());
		assertEquals(2 * LETTER, pieces().get(4).getLineX());
	}

	@Test
	void aNewColorRecolorsTheLinesWithoutLayingThemOut() {
		lines("512 / |cffff00001000", 10);
		final int measured = this.glyphLayout.measured;
		this.frame.setColor(Color.GREEN);
		setText("512 / |cffff00001000");
		assertEquals(measured, this.glyphLayout.measured);
		assertEquals(Color.GREEN, pieces().get(0).getColor());
		assertEquals(Color.RED, pieces().get(1).getColor());
		setText("513 / 1000");
		assertEquals(Color.GREEN, pieces().get(0).getColor());
	}

	@Test
	void colorCodesAtTheEdgeTakeNoRoom() {
		assertEquals(Arrays.asList("ab c/d"), lines("ab c|cffff0000d|r", 5));
		assertEquals(Arrays.asList("ab ", "c/de/f"), lines("ab c|cffff0000de|rf", 5));
		assertEquals(Arrays.asList("abcde "), lines("abcde |cffff0000|r", 5));
	}

	@Test
	void textAsWideAsItsFrameStaysOnOneLine() {
		final BitmapFont font = font();
		this.frame.setFrameFont(font);
		final GlyphLayout whole = new GlyphLayout();
		for (int i = 1; i < 100; i++) {
			font.getData().setScale(i / 37f);
			final String text = "a bc def ghij klmno pqrstu vwx yz abcde fghi jk l";
			whole.setText(font, text);
			assertEquals(Arrays.asList(text), lines(text, whole.width / LETTER), "scale " + i + " / 37");
			assertEquals(2, lines(text, (whole.width - 0.1f) / LETTER).size());
		}
	}

	@Test
	void closingMarkIsNotLeftAloneByACut() {
		assertEquals(Arrays.asList("abcd", "e. xx"), lines("abcde. xx", 5));
		assertEquals(Arrays.asList("abcd", "e/."), lines("abcd|cffff0000e|r.", 5));
		assertEquals(Arrays.asList("abcde", "fg."), lines("abcdefg.", 5));
	}
}
