package com.etheller.warsmash.testing;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeFontParameter;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.fdf.DynamicFontGeneratorHolder;
import com.etheller.warsmash.parsers.fdf.FontGeneratorHolder;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.viewer5.PathSolver;
import com.etheller.warsmash.viewer5.Resource;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

/** An interface without a graphics card, fonts or data files: it makes and lays out frames from the FDF texts it is given. */
public final class ScreenlessGameUI {
	public final GameUI gameUI = TestObjects.allocate(GameUI.class);
	public final Viewport viewport = new FitViewport(1600, 1200);
	/** The paths of the models asked for. */
	public final List<String> models = new ArrayList<>();
	private final Map<String, Texture> textures = new HashMap<>();
	private final Map<String, Fonts> fonts = new HashMap<>();

	public ScreenlessGameUI(final Map<String, String> files) {
		final DataSource data = new Files(files, this.models);
		final ModelLessViewer models = TestObjects.allocate(ModelLessViewer.class);
		TestObjects.set(models, "dataSource", data);
		final Map<String, Object> fields = new HashMap<>();
		fields.put("dataSource", data);
		fields.put("modelViewer", models);
		fields.put("viewport", this.viewport);
		fields.put("name", "GameUI");
		fields.put("visible", true);
		fields.put("renderAlpha", 1f);
		fields.put("renderScale", 1f);
		fields.put("autoPosition", true);
		fields.put("renderBounds", new Rectangle(0, 0, 1600, 1200));
		fields.put("framePointToAssignment", new EnumMap<>(FramePoint.class));
		fields.put("filledPoints", EnumSet.noneOf(FramePoint.class));
		fields.put("nameStamps", new ConcurrentHashMap<>());
		fields.put("nameToFrame", new HashMap<>());
		fields.put("namedByContext", new HashMap<>());
		for (final String list : new String[] { "childFrames", "loadedTocs", "loadedTocSources", "focusableFrames",
				"portraitFrames", "spriteFrames" }) {
			fields.put(list, new ArrayList<>());
		}
		fields.put("skin", new Element("Skin", new DataTable(null)));
		fields.put("templates", new FrameTemplateEnvironment());
		fields.put("glyphLayout", new GlyphLayout());
		fields.put("fontParam", new FreeTypeFontParameter());
		fields.put("fontGenerator", fontsOf("own"));
		final DynamicFontGeneratorHolder fontFiles = new DynamicFontGeneratorHolder(data, null);
		TestObjects.set(fontFiles, "fontNameToGenerator", new HashMap<String, FontGeneratorHolder>() {
			@Override
			public FontGeneratorHolder get(final Object key) {
				return fontsOf((String) key);
			}
		});
		TestObjects.set(fontFiles, "skin", new Element("Skin", new DataTable(null)));
		fields.put("dynamicFontGeneratorHolder", fontFiles);
		fields.put("pathToTexture", new HashMap<String, Texture>() {
			@Override
			public Texture get(final Object key) {
				return ScreenlessGameUI.this.textures.computeIfAbsent((String) key,
						path -> TestObjects.allocate(Texture.class));
			}
		});
		fields.forEach((name, value) -> TestObjects.set(this.gameUI, name, value));
	}

	private Fonts fontsOf(final String file) {
		return this.fonts.computeIfAbsent(file, key -> {
			final Fonts made = TestObjects.allocate(Fonts.class);
			made.bySize = new HashMap<>();
			return made;
		});
	}

	/** The path a texture was loaded from. */
	public String pathOf(final Texture texture) {
		for (final Map.Entry<String, Texture> entry : new TreeMap<>(this.textures).entrySet()) {
			if (entry.getValue() == texture) {
				return entry.getKey();
			}
		}
		return texture == null ? "none" : "unknown";
	}

	/** The file and size of a font. */
	public String nameOf(final BitmapFont font) {
		for (final Map.Entry<String, Fonts> file : new TreeMap<>(this.fonts).entrySet()) {
			for (final Map.Entry<Integer, BitmapFont> size : file.getValue().bySize.entrySet()) {
				if (size.getValue() == font) {
					return file.getKey() + "@" + size.getKey();
				}
			}
		}
		return "unknown";
	}

	/** Finds no model. */
	private static final class ModelLessViewer extends War3MapViewer {
		private ModelLessViewer() {
			super(null, null, null, null);
		}

		@Override
		public Resource load(final String src, final PathSolver pathSolver, final Object solverParams) {
			return null;
		}
	}

	private static BitmapFont font() {
		return new BitmapFont(new Letters(), Array.with(new TextureRegion()), true);
	}

	private static final class Fonts extends FontGeneratorHolder {
		private Map<Integer, BitmapFont> bySize;

		private Fonts() {
			super(null, null);
		}

		@Override
		public BitmapFont generateFont(final FreeTypeFontParameter parameter) {
			return this.bySize.computeIfAbsent(parameter.size, size -> font());
		}
	}

	/** Letters all ten wide on lines twenty high. */
	private static final class Letters extends BitmapFont.BitmapFontData {
		private Letters() {
			this.lineHeight = 20;
			this.capHeight = 20;
			this.down = -20;
		}

		@Override
		public BitmapFont.Glyph getGlyph(final char ch) {
			final BitmapFont.Glyph glyph = new BitmapFont.Glyph();
			glyph.id = ch;
			glyph.xadvance = 10;
			glyph.width = ch == ' ' ? 0 : 10;
			glyph.height = 20;
			return glyph;
		}
	}

	private static final class Files implements DataSource {
		private final Map<String, String> files;
		private final List<String> missing;

		private Files(final Map<String, String> files, final List<String> missing) {
			this.files = files;
			this.missing = missing;
		}

		@Override
		public InputStream getResourceAsStream(final String filepath) {
			final String text = this.files.get(filepath);
			return text == null ? null : new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
		}

		@Override
		public File getFile(final String filepath) {
			return null;
		}

		@Override
		public File getDirectory(final String filepath) {
			return null;
		}

		@Override
		public ByteBuffer read(final String path) {
			final String text = this.files.get(path);
			return text == null ? null : ByteBuffer.wrap(text.getBytes(StandardCharsets.UTF_8));
		}

		@Override
		public boolean has(final String filepath) {
			if (!this.files.containsKey(filepath)) {
				this.missing.add(filepath);
				return false;
			}
			return true;
		}

		@Override
		public Collection<String> getListfile() {
			return this.files.keySet();
		}

		@Override
		public void close() {
		}
	}
}
