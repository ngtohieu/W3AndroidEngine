package com.etheller.warsmash.parsers.fdf;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.BitmapFont.Glyph;
import com.badlogic.gdx.graphics.g2d.GlyphLayout.GlyphRun;
import com.badlogic.gdx.graphics.g2d.PixmapPacker;
import com.badlogic.gdx.graphics.g2d.freetype.FreeType;
import com.badlogic.gdx.graphics.g2d.freetype.FreeType.Face;
import com.badlogic.gdx.graphics.g2d.freetype.FreeType.GlyphMetrics;
import com.badlogic.gdx.graphics.g2d.freetype.FreeType.Library;
import com.badlogic.gdx.graphics.g2d.freetype.FreeType.Stroker;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.etheller.warsmash.datasources.GameLanguage;

/**
 * libGDX takes a glyph's advance from the hinted outline and rounds it up to whole pixels, which makes a line of
 * text 4-10% wider than the font's own metrics at the sizes of the game interface. The advance here is the
 * font's unhinted one with its fraction, so the widths of a line add up to the font's, and only the place a letter is
 * drawn at is a whole pixel. In Korean and Chinese the advance is rounded to the nearest pixel. Digits are the
 * exception: the original does not use their equal font advance (a "1" is narrow there), so they are as wide as their
 * outline plus a gap.
 *
 * A letter the face lacks (Korean or Chinese text of a map next to the Latin interface font) is drawn from a font of
 * the device that has it, found once when the first such letter comes.
 */
public class UnroundedAdvanceFontGenerator extends FreeTypeFontGenerator {
	/** The original spaces digits by their own width plus this much, not by the font's equal digit advance. */
	private static final float DIGIT_GAP_PER_SIZE = 0.06f;
	private final Library metricsLibrary;
	private final Face metricsFace;
	private int metricsSize;
	private final boolean fallbackAllowed;

	public UnroundedAdvanceFontGenerator(final FileHandle fontFile) {
		this(fontFile, true);
	}

	/** @param fallbackAllowed false for the font the others fall back to, a file of the device itself */
	UnroundedAdvanceFontGenerator(final FileHandle fontFile, final boolean fallbackAllowed) {
		super(fontFile);
		this.fallbackAllowed = fallbackAllowed;
		// Reading a font of the device whole takes a frame and more, and only the pages of the letters used are needed.
		final ByteBuffer metricsBuffer = fallbackAllowed ? readNative(fontFile) : fontFile.map();
		this.metricsLibrary = FreeType.initFreeType();
		this.metricsFace = this.metricsLibrary.newMemoryFace(metricsBuffer, 0);
	}

	/**
	 * The font in memory the heap does not hold: a direct buffer counts against the heap of a phone, as does the array a
	 * font is read through.
	 */
	private static ByteBuffer readNative(final FileHandle fontFile) {
		final int size = (int) fontFile.length();
		if (size <= 0) {
			final byte[] bytes = fontFile.readBytes();
			final ByteBuffer buffer = BufferUtils.newUnsafeByteBuffer(bytes.length);
			buffer.put(bytes);
			buffer.flip();
			return buffer;
		}
		final ByteBuffer buffer = BufferUtils.newUnsafeByteBuffer(size);
		try (InputStream input = fontFile.read()) {
			final byte[] chunk = new byte[64 * 1024];
			int read;
			while (buffer.hasRemaining()
					&& ((read = input.read(chunk, 0, Math.min(chunk.length, buffer.remaining()))) != -1)) {
				buffer.put(chunk, 0, read);
			}
		}
		catch (final IOException e) {
			BufferUtils.disposeUnsafeByteBuffer(buffer);
			throw new GdxRuntimeException("Error reading font file: " + fontFile, e);
		}
		buffer.flip();
		return buffer;
	}

	@Override
	protected Glyph createGlyph(final char c, final FreeTypeBitmapFontData data, final FreeTypeFontParameter parameter,
			final Stroker stroker, final float baseLine, final PixmapPacker packer) {
		final Glyph glyph = super.createGlyph(c, data, parameter, stroker, baseLine, packer);
		if ((glyph == null) && this.fallbackAllowed && (c > 0x7F) && !Character.isISOControl(c)) {
			return GlyphFallbackFont.createGlyph(c, data, parameter, stroker, baseLine, packer);
		}
		if ((glyph != null) && (parameter.size > 0) && !parameter.mono) {
			if (this.metricsSize != parameter.size) {
				this.metricsFace.setPixelSizes(0, parameter.size);
				this.metricsSize = parameter.size;
			}
			if (this.metricsFace.loadChar(c, FreeType.FT_LOAD_NO_HINTING)) {
				final GlyphMetrics metrics = this.metricsFace.getGlyph().getMetrics();
				if ((c >= '0') && (c <= '9')) {
					// The advance counts from the outline's left edge, so the glyph is drawn from there too: with
					// the font's own left bearing a "1" ends up against the next character and far from the last.
					glyph.xoffset -= Math.round(metrics.getHoriBearingX() / 64f);
					return withAdvance(glyph, (metrics.getWidth() / 64f) + (DIGIT_GAP_PER_SIZE * parameter.size),
							parameter.spaceX);
				}
				return withAdvance(glyph, metrics.getHoriAdvance() / 64f, parameter.spaceX);
			}
		}
		return glyph;
	}

	private static Glyph withAdvance(final Glyph glyph, final float advance, final int spaceX) {
		final int pixels = Math.round(advance);
		glyph.xadvance = pixels + spaceX;
		return advancesInWholePixels() ? glyph : new FractionGlyph(glyph, advance - pixels);
	}

	private static boolean advancesInWholePixels() {
		final String language = GameLanguage.inGame();
		return language.equals("koKR") || language.equals("zhCN") || language.equals("zhTW");
	}

	/** How far the pen goes on after a glyph of any font, at a scale of 1. */
	public static float advance(final Glyph glyph) {
		return glyph.xadvance + fraction(glyph);
	}

	private static float fraction(final Glyph glyph) {
		return glyph instanceof FractionGlyph ? ((FractionGlyph) glyph).fraction : 0;
	}

	@Override
	public BitmapFont generateFont(final FreeTypeFontParameter parameter) {
		return generateFont(parameter, new FractionFontData());
	}

	/** A glyph with what its whole advance lacks of the font's, or has too much. */
	private static final class FractionGlyph extends Glyph {
		private final float fraction;

		private FractionGlyph(final Glyph glyph, final float fraction) {
			this.id = glyph.id;
			this.srcX = glyph.srcX;
			this.srcY = glyph.srcY;
			this.width = glyph.width;
			this.height = glyph.height;
			this.xoffset = glyph.xoffset;
			this.yoffset = glyph.yoffset;
			this.xadvance = glyph.xadvance;
			this.page = glyph.page;
			this.fraction = fraction;
		}
	}

	private static final class FractionFontData extends FreeTypeBitmapFontData {
		@Override
		public void getGlyphs(final GlyphRun run, final CharSequence str, final int start, final int end,
				final Glyph lastGlyph) {
			final int first = run.glyphs.size;
			super.getGlyphs(run, str, start, end, lastGlyph);
			// the entry of a glyph is the way to it from the one before
			final Object[] glyphs = run.glyphs.items;
			final float[] advances = run.xAdvances.items;
			final int count = run.glyphs.size;
			final float scale = this.scaleX;
			Object before = lastGlyph;
			for (int i = first; i < count; i++) {
				if (before instanceof FractionGlyph) {
					advances[i] += ((FractionGlyph) before).fraction * scale;
				}
				before = glyphs[i];
			}
		}
	}

	@Override
	public void dispose() {
		// the face frees the buffer it was made from
		this.metricsFace.dispose();
		this.metricsLibrary.dispose();
		super.dispose();
	}
}
