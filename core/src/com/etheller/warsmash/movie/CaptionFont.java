package com.etheller.warsmash.movie;

import java.io.File;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.PixmapPacker;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.etheller.warsmash.util.Log;

/**
 * The font of a movie's captions: the first of the fonts that has every letter of them, with those letters drawn at one
 * size. All but {@link #toBitmapFont} needs no graphics context: drawing the letters of some languages takes longer than
 * many pictures of the movie, so it is done on a thread of its own while the movie opens.
 */
final class CaptionFont {
	private static final int MAX_PAGE_PIXELS = 1024;

	private final File file;
	private final String characters;
	private final int size;
	private FreeTypeFontGenerator.FreeTypeBitmapFontData letters;
	private PixmapPacker pages;

	private CaptionFont(final File file, final String characters, final int size) {
		this.file = file;
		this.characters = characters;
		this.size = size;
		if (file != null) {
			drawLetters();
		}
	}

	static CaptionFont of(final List<File> fonts, final MovieCaptions captions, final int size) {
		return new CaptionFont(chooseFont(fonts, captions), characters(captions), size);
	}

	/** The same letters of the same font at another size. */
	CaptionFont at(final int size) {
		return new CaptionFont(this.file, this.characters, size);
	}

	int getSize() {
		return this.size;
	}

	private void drawLetters() {
		final int length = this.characters.length();
		final int page = Math.min(MAX_PAGE_PIXELS,
				MathUtils.nextPowerOfTwo((int) Math.sqrt(1.5 * this.size * this.size * length)));
		final FreeTypeFontGenerator.FreeTypeFontParameter parameter = new FreeTypeFontGenerator.FreeTypeFontParameter();
		parameter.size = this.size;
		parameter.characters = this.characters;
		parameter.borderWidth = Math.max(1, this.size / 16f);
		parameter.borderColor = new Color(0, 0, 0, 0.85f);
		parameter.shadowOffsetY = Math.max(1, this.size / 12);
		parameter.shadowColor = new Color(0, 0, 0, 0.6f);
		// a packer of its own keeps the generator from making the textures here
		final PixmapPacker packer = new PixmapPacker(page, page, Pixmap.Format.RGBA8888, 1, false,
				new PixmapPacker.SkylineStrategy());
		packer.setTransparentColor(new Color(parameter.borderColor.r, parameter.borderColor.g, parameter.borderColor.b, 0));
		parameter.packer = packer;
		FreeTypeFontGenerator generator = null;
		try {
			generator = new FreeTypeFontGenerator(Gdx.files.absolute(this.file.getAbsolutePath()));
			this.letters = generator.generateData(parameter);
			this.pages = packer;
		}
		catch (final GdxRuntimeException e) {
			Log.error("Unable to read the caption font " + this.file + ": " + e);
			packer.dispose();
		}
		finally {
			if (generator != null) {
				generator.dispose();
			}
		}
	}

	/** On the render thread, once: the font takes the letters over. The engine's own small font when none could be read. */
	BitmapFont toBitmapFont() {
		if (this.letters == null) {
			final BitmapFont font = new BitmapFont();
			font.getData().setScale(this.size / font.getLineHeight());
			return font;
		}
		final Array<TextureRegion> regions = new Array<>();
		this.pages.updateTextureRegions(regions, TextureFilter.Linear, TextureFilter.Linear, false);
		final BitmapFont font = new BitmapFont(this.letters, regions, true);
		font.setOwnsTexture(true);
		this.letters = null;
		this.pages = null;
		return font;
	}

	/** Lets go of letters no font took over. */
	void dispose() {
		if (this.pages != null) {
			this.pages.dispose();
			this.pages = null;
			this.letters = null;
		}
	}

	/** @return the first font with every letter of the captions, else the one with the most; null when none loads */
	private static File chooseFont(final List<File> fonts, final MovieCaptions captions) {
		final Set<Character> letters = new LinkedHashSet<>();
		for (final String text : captions.getTexts()) {
			for (final char c : text.toCharArray()) {
				if (c > ' ') {
					letters.add(c);
				}
			}
		}
		File best = null;
		int fewestMissing = Integer.MAX_VALUE;
		for (final File file : fonts) {
			FreeTypeFontGenerator generator = null;
			try {
				generator = new FreeTypeFontGenerator(Gdx.files.absolute(file.getAbsolutePath()));
				int missing = 0;
				for (final Character letter : letters) {
					if (!generator.hasGlyph(letter)) {
						missing++;
					}
				}
				if (missing < fewestMissing) {
					fewestMissing = missing;
					best = file;
				}
				if (missing == 0) {
					break;
				}
			}
			catch (final GdxRuntimeException e) {
				Log.warn("Unable to read the caption font " + file + ": " + e);
			}
			finally {
				if (generator != null) {
					generator.dispose();
				}
			}
		}
		if ((best != null) && (fewestMissing > 0)) {
			Log.warn("No caption font has all the letters of the captions; " + best + " lacks " + fewestMissing);
		}
		return best;
	}

	private static String characters(final MovieCaptions captions) {
		final Set<Character> set = new LinkedHashSet<>();
		for (final char c : FreeTypeFontGenerator.DEFAULT_CHARS.toCharArray()) {
			set.add(c);
		}
		for (final String text : captions.getTexts()) {
			for (final char c : text.toCharArray()) {
				if (c >= ' ') {
					set.add(c);
				}
			}
		}
		final StringBuilder characters = new StringBuilder(set.size());
		for (final Character c : set) {
			characters.append(c.charValue());
		}
		return characters.toString();
	}
}
