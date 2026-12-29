package com.etheller.warsmash.parsers.fdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.BitmapFont.Glyph;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeFontParameter;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.parsers.fdf.frames.TextPen;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;

/** The letters of a font drawn by FreeType keep the space the font gives them on both sides. */
class GlyphSpacingTest {
	private static final int SIZE = 20;
	/** At 20 pixels: a "1" 2.4 wide from 3 on, an "l" 2 wide from 1.6 on that advances 5.24, an "m" 13 wide, 16.6. */
	private static final BoxFont FONT = new BoxFont(new char[] { ' ', '1', 'l', 'm' },
			new int[][] { { 0, 0, 262 }, { 150, 120, 560 }, { 80, 100, 262 }, { 90, 650, 830 } });

	@TempDir
	Path folder;
	private Application app;
	private Graphics graphics;
	private GL20 gl;
	private GL20 gl20;
	private FontGeneratorHolder holder;

	@BeforeEach
	void open() throws IOException {
		this.app = Gdx.app;
		this.graphics = Gdx.graphics;
		this.gl = Gdx.gl;
		this.gl20 = Gdx.gl20;
		GdxNativesLoader.load();
		final InvocationHandler nothing = (proxy, method, arguments) -> {
			final Class<?> type = method.getReturnType();
			return type == int.class ? (Object) 1 : type == boolean.class ? (Object) false
					: type == float.class ? (Object) 0f : null;
		};
		Gdx.gl20 = stub(GL20.class, nothing);
		Gdx.gl = Gdx.gl20;
		Gdx.graphics = stub(Graphics.class, nothing);
		Gdx.app = stub(Application.class, (proxy, method, arguments) -> method.getName().equals("getType")
				? Application.ApplicationType.HeadlessDesktop : nothing.invoke(proxy, method, arguments));
		final Path file = this.folder.resolve("box.ttf");
		Files.write(file, FONT.bytes());
		this.holder = new FontGeneratorHolder("box", new UnroundedAdvanceFontGenerator(unmapped(file)));
	}

	/** Read instead of mapped: Windows deletes no file that is mapped, and the test's folder is to go. */
	private static FileHandle unmapped(final Path file) {
		return new FileHandle(file.toFile()) {
			@Override
			public ByteBuffer map() {
				throw new GdxRuntimeException("not mapped");
			}
		};
	}

	@AfterEach
	void close() {
		this.holder.dispose();
		play("enUS");
		Gdx.app = this.app;
		Gdx.graphics = this.graphics;
		Gdx.gl = this.gl;
		Gdx.gl20 = this.gl20;
	}

	private static <T> T stub(final Class<T> type, final InvocationHandler handler) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, handler));
	}

	private static void play(final String language) {
		final DataTable ini = new DataTable(null);
		final Element section = new Element(GameLanguage.SECTION, ini);
		section.setField(GameLanguage.KEY_LOCALE, language);
		ini.put(GameLanguage.SECTION, section);
		GameLanguage.useInGame(ini);
		assertEquals(language, GameLanguage.inGame());
	}

	private BitmapFont font(final int size) {
		final FreeTypeFontParameter parameter = new FreeTypeFontParameter();
		parameter.size = size;
		return this.holder.generateFont(parameter);
	}

	/** From the start of the first letter's picture to the start of the last one's. */
	private static float inkSteps(final BitmapFont font, final String text) {
		final GlyphLayout layout = new GlyphLayout(font, text);
		float x = 0;
		for (int i = 0; i < text.length(); i++) {
			x += layout.runs.first().xAdvances.get(i);
		}
		final Glyph last = font.getData().getGlyph(text.charAt(text.length() - 1));
		return x + last.xoffset;
	}

	@Test
	void aLetterStartsAtItsBearing() {
		final BitmapFont font = font(SIZE);
		assertEquals(1, font.getData().getGlyph('l').xoffset);
		assertEquals(1, font.getData().getGlyph('m').xoffset);
	}

	@Test
	void theAdvancesOfALineAddUpToTheFonts() {
		final BitmapFont font = font(SIZE);
		assertEquals(10 * 5.24f, inkSteps(font, "lllllllllll"), 0.2f);
		assertEquals(10 * 16.6f, inkSteps(font, "mmmmmmmmmmm"), 0.2f);
		assertEquals((5 * 5.24f) + (5 * 5.24f), inkSteps(font, "l l l l l l"), 0.2f);
	}

	@Test
	void lettersDoNotTouch() {
		for (int size = 10; size <= 40; size++) {
			final BitmapFont font = font(size);
			final float step = inkSteps(font, "mm");
			assertEquals(0.18f * size, step - (0.65f * size), 0.01f, "at " + size + " pixels");
			assertTrue(step >= font.getData().getGlyph('m').width, "at " + size + " pixels");
		}
	}

	@Test
	void digitsKeepTheirGap() {
		final BitmapFont font = font(SIZE);
		assertEquals(0, font.getData().getGlyph('1').xoffset);
		assertEquals(10 * (2.4f + 1.2f), inkSteps(font, "11111111111"), 0.2f);
	}

	@Test
	void koreanAndChineseKeepWholePixels() {
		for (final String language : new String[] { "koKR", "zhCN", "zhTW" }) {
			play(language);
			final BitmapFont font = new FontGeneratorHolder(language,
					new UnroundedAdvanceFontGenerator(unmapped(this.folder.resolve("box.ttf"))))
							.generateFont(parameter());
			assertEquals(1, font.getData().getGlyph('l').xoffset);
			assertEquals(50, inkSteps(font, "lllllllllll"));
			assertEquals(170, inkSteps(font, "mmmmmmmmmmm"));
			assertEquals(40, inkSteps(font, "11111111111"));
		}
	}

	private static FreeTypeFontParameter parameter() {
		final FreeTypeFontParameter parameter = new FreeTypeFontParameter();
		parameter.size = SIZE;
		return parameter;
	}

	@Test
	void aLineDrawnInPiecesEndsWhereTheWholeOneDoes() {
		final BitmapFont font = font(SIZE);
		final TextPen pen = new TextPen(font);
		pen.pass("lmlml1l");
		assertEquals(inkSteps(font, "lmlml1lm"), pen.nextX('m'), 0.001f);
	}

	@Test
	void aTitleAboveSixtyFourPixelsHasGlyphsOfItsOwnSize() {
		final BitmapFont font = font(107);
		assertEquals(1, font.getData().scaleX);
		assertEquals(0.7f * 107, font.getData().getGlyph('m').height, 1.5f);
	}
}
