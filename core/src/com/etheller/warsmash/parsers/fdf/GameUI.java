package com.etheller.warsmash.parsers.fdf;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeFontParameter;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.datasources.AssetPathFallback;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.fdfparser.FrameDefinitionVisitor;
import com.etheller.warsmash.viewer5.handlers.mdx.ReplaceableIds;
import com.etheller.warsmash.parsers.fdf.datamodel.AnchorDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.BackdropCornerFlags;
import com.etheller.warsmash.parsers.fdf.datamodel.ControlStyle;
import com.etheller.warsmash.parsers.fdf.datamodel.FontDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.FontFlags;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameClass;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.parsers.fdf.datamodel.MenuItem;
import com.etheller.warsmash.parsers.fdf.datamodel.SetPointDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.datamodel.Vector2Definition;
import com.etheller.warsmash.parsers.fdf.datamodel.Vector4Definition;
import com.etheller.warsmash.parsers.fdf.datamodel.fields.FrameDefinitionField;
import com.etheller.warsmash.parsers.fdf.datamodel.fields.StringPairFrameDefinitionField;
import com.etheller.warsmash.parsers.fdf.datamodel.fields.visitor.GetMenuItemFieldVisitor;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.BackdropFrame;
import com.etheller.warsmash.parsers.fdf.frames.CheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.ClickConsumingTextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.ControlFrame;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.FieldSpace;
import com.etheller.warsmash.parsers.fdf.frames.FilterModeTextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.ListBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.MenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.MenuFrame.MenuClickListener;
import com.etheller.warsmash.parsers.fdf.frames.PopupMenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleCheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleStatusBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame2;
import com.etheller.warsmash.parsers.fdf.frames.StatusBarSpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextAreaFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.custom.WTS;
import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.StreamBytes;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.UiLinearAlpha;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.handlers.AbstractMdxModelViewer;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.FocusableFrame;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLayer.FilterMode;

public final class GameUI extends AbstractUIFrame implements UIFrame {
	private static final boolean SHOW_BLACKNESS_BEHIND_DIALOGS = false;
	/**
	 * The font height of a text frame without a font of its own or of its parent (a script's BlzCreateFrameByType
	 * "TEXT" without a template), in the 0.6 high screen, so it keeps its size at every resolution (Reforged).
	 */
	private static final float DEFAULT_TEXT_FONT_HEIGHT = 0.0104f;
	private static final int MIN_FONT_PIXELS = 2;
	/** Floating text is drawn from glyphs of one size, a twentieth of the screen's height. */
	private static final float TEXT_TAG_GLYPH_HEIGHT = 0.05f * 0.6f;
	public static final boolean DEBUG = false;
	public static final boolean DEBUG_LOG = false;
	/**
	 * The depth of the models in the frames of a map's script: over the frames drawn over the minimap and the console's
	 * models under them, under the dialogs.
	 */
	public static final float SCRIPT_SPRITE_DEPTH = 0.7f;
	private static final boolean PIN_FAIL_IS_FATAL = false;
	private final DataSource dataSource;
	private final java.util.Map<Texture, Float> textureOpacities = new java.util.IdentityHashMap<>();
	private final Element skin;
	private DataTable localizedHotkeys;
	private final Viewport viewport;
	private FieldSpace fieldSpace;
	private final Scene uiScene;
	private final AbstractMdxModelViewer modelViewer;
	private final int racialCommandIndex;
	private final FrameTemplateEnvironment templates;
	private final List<String> loadedTocs = new ArrayList<>();
	private final List<DataSource> loadedTocSources = new ArrayList<>();
	private final Map<String, Texture> pathToTexture = new HashMap<>();
	/** The same textures by file, see {@link #fileKey}. */
	private final Map<String, Texture> fileToTexture = new HashMap<>();
	/** Paths with no texture in the data, each with the file name to report for it or null. */
	private final Map<String, String> missingTextures = new HashMap<>();
	private boolean autoPosition = true;
	private final FontGeneratorHolder fontGenerator;
	private final FontGeneratorHolder textTagFontGenerator;
	private final FreeTypeFontParameter fontParam;
	private final Map<String, UIFrame> nameToFrame = new HashMap<>();
	/** The frames of one name by the create context the script gave, as a script's own frames of one name differ by it. */
	private final Map<String, Map<Integer, UIFrame>> namedByContext = new HashMap<>();
	/**
	 * The number of the last registration of a frame under a name in a create context, none while no frame has them,
	 * for a copy of what a lookup by that name and context gave; read by the simulation thread.
	 */
	private final Map<String, Integer> nameStamps = new java.util.concurrent.ConcurrentHashMap<>();
	private int nameRegistrations;
	private Map<String, UIFrame> nameLog;
	private UIFrame addUnder;
	private UIFrame frontFrame;
	private UIFrame plainTop;
	private int renderedFrom;
	private int renderedTo = Integer.MAX_VALUE;
	private int createContext;
	private final Viewport fdfCoordinateResolutionDummyViewport;
	private final DataTable skinData;
	private final Element errorStrings;
	private final GlyphLayout glyphLayout;
	private WTS mapStrings;
	private final BitmapFont font;
	private final BitmapFont font20;
	private final BitmapFont font14;
	private final DynamicFontGeneratorHolder dynamicFontGeneratorHolder;
	private final List<FocusableFrame> focusableFrames = new ArrayList<>();
	// Each portrait frame renders through a scene of its own that its viewer does not know of.
	private final List<SpriteFrame2> portraitFrames = new ArrayList<>();
	// Their models are drawn by the interface scene, so each frame follows what the batch does to its frame.
	private final List<SpriteFrame> spriteFrames = new ArrayList<>();
	private boolean wideRoot;
	private float wideRootInset;
	// The menu switches the game version while a game keeps its interface.
	private final int gameVersion;

	public GameUI(final DataSource dataSource, final GameSkin skin, final Viewport viewport, final Scene uiScene,
			final AbstractMdxModelViewer modelViewer, final int racialCommandIndex, final WTS mapStrings) {
		this(dataSource, skin, viewport, uiScene, modelViewer, racialCommandIndex, mapStrings,
				WarsmashConstants.GAME_VERSION);
	}

	public GameUI(final DataSource dataSource, final GameSkin skin, final Viewport viewport, final Scene uiScene,
			final AbstractMdxModelViewer modelViewer, final int racialCommandIndex, final WTS mapStrings,
			final int gameVersion) {
		super("GameUI", null);
		this.gameVersion = gameVersion;
		this.dataSource = dataSource;
		this.skin = skin.getSkin();
		this.viewport = viewport;
		this.uiScene = uiScene;
		this.modelViewer = modelViewer;
		this.racialCommandIndex = racialCommandIndex;
		updateRootBounds();
		this.templates = new FrameTemplateEnvironment();
		this.templates.setStringResolver(value -> WTS.resolve(this.mapStrings, value));

		this.dynamicFontGeneratorHolder = new DynamicFontGeneratorHolder(this.modelViewer.dataSource, this.skin);
		this.fontGenerator = this.dynamicFontGeneratorHolder.getFontGenerator("MasterFont");
		this.textTagFontGenerator = this.dynamicFontGeneratorHolder.getFontGenerator("TextTagFont");
		final FreeTypeFontParameter fontParam = new FreeTypeFontParameter();
		fontParam.size = 32;
		this.font = this.fontGenerator.generateFont(fontParam);
		fontParam.size = 20;
		this.font20 = this.fontGenerator.generateFont(fontParam);
		fontParam.size = 14;
		this.font14 = this.fontGenerator.generateFont(fontParam);
		this.fontParam = new FreeTypeFontParameter();
		this.fdfCoordinateResolutionDummyViewport = new FitViewport(0.8f, 0.6f);
		this.skinData = skin.getSkinsTable();
		this.errorStrings = this.skinData.get("Errors");
		final Element frameStrings = this.skinData.get("FrameDef");
		if (frameStrings != null) {
			for (final String key : frameStrings.keySet()) {
				this.templates.putOverride(key, frameStrings.getField(key));
			}
		}
		this.glyphLayout = new GlyphLayout();
		this.mapStrings = mapStrings;
	}

	/**
	 * A wide root spans the whole extended viewport instead of its centered 4:3 part, so frames anchored to the
	 * screen sides follow the real screen edges.
	 */
	public void setWideRoot(final boolean wideRoot) {
		this.wideRoot = wideRoot;
		updateRootBounds();
	}

	/** How far a wide root stays from the screen's sides, clear of its cut-outs and corners. */
	public void setWideRootInset(final float wideRootInset) {
		this.wideRootInset = wideRootInset;
	}

	/** Where the frames of a map's script stand while the game's own interface is larger. */
	public FieldSpace getFieldSpace() {
		if (this.fieldSpace == null) {
			this.fieldSpace = new FieldSpace(this.viewport);
		}
		return this.fieldSpace;
	}

	/** The root's points as they are at the usual interface size, for the frames of the field. */
	public float getFieldPointX(final FramePoint framePoint) {
		final float zoom = this.fieldSpace == null ? 1 : this.fieldSpace.zoom();
		if (zoom == 1) {
			return getFramePointX(framePoint);
		}
		final float design = ((ExtendViewport) this.viewport).getMinWorldWidth();
		final float width = this.wideRoot
				? Math.max(design, (this.viewport.getWorldWidth() - (2 * this.wideRootInset)) * zoom)
				: design;
		switch (framePoint) {
		case TOPLEFT:
		case LEFT:
		case BOTTOMLEFT:
			return (design - width) / 2;
		case TOPRIGHT:
		case RIGHT:
		case BOTTOMRIGHT:
			return (design + width) / 2;
		default:
			return design / 2;
		}
	}

	public float getFieldPointY(final FramePoint framePoint) {
		final float zoom = this.fieldSpace == null ? 1 : this.fieldSpace.zoom();
		if (zoom == 1) {
			return getFramePointY(framePoint);
		}
		final float height = Math.min(((ExtendViewport) this.viewport).getMinWorldHeight(),
				this.viewport.getWorldHeight() * zoom);
		switch (framePoint) {
		case TOPLEFT:
		case TOP:
		case TOPRIGHT:
			return height;
		case BOTTOMLEFT:
		case BOTTOM:
		case BOTTOMRIGHT:
			return 0;
		default:
			return height / 2;
		}
	}

	public void updateRootBounds() {
		if (this.viewport instanceof ExtendViewport) {
			final float minWorldWidth = ((ExtendViewport) this.viewport).getMinWorldWidth();
			final float minWorldHeight = ((ExtendViewport) this.viewport).getMinWorldHeight();
			if (this.wideRoot) {
				final float worldWidth = Math.max(minWorldWidth,
						this.viewport.getWorldWidth() - (2 * this.wideRootInset));
				this.renderBounds.set((minWorldWidth - worldWidth) / 2, 0, worldWidth,
						Math.min(minWorldHeight, this.viewport.getWorldHeight()));
			}
			else {
				this.renderBounds.set(0, 0, minWorldWidth, Math.min(minWorldHeight, this.viewport.getWorldHeight()));
			}
		}
		else {
			this.renderBounds.set(0, 0, this.viewport.getWorldWidth(), this.viewport.getWorldHeight());
		}
	}

	/** A skin's entry with the chosen language after a colon ("MasterFont:zhCN") replaces the plain entry. */
	private static void useLanguageEntries(final Element skin) {
		final String language = GameLanguage.skinLanguage();
		if (language.isEmpty()) {
			return;
		}
		final String suffix = ":" + language;
		for (final String key : new ArrayList<>(skin.keySet())) {
			if ((key.length() > suffix.length())
					&& key.regionMatches(true, key.length() - suffix.length(), suffix, 0, suffix.length())) {
				skin.setField(key.substring(0, key.length() - suffix.length()), skin.getField(key));
			}
		}
	}

	public static GameSkin loadSkin(final DataSource dataSource, final String skin) {
		return loadSkin(dataSource, skin, skin);
	}

	/** @param otherwise the section to use when the data has no such skin (the Forsaken one came with version 3.0) */
	public static GameSkin loadSkin(final DataSource dataSource, final String skin, final String otherwise) {
		final DataTable skinsTable = new DataTable(StringBundle.EMPTY);
		try (InputStream stream = dataSource.getResourceAsStream("UI\\war3skins.txt")) {
			skinsTable.readTXT(stream, true);
			try (InputStream miscDataTxtStream = dataSource.getResourceAsStream("Units\\CommandFunc.txt")) {
				skinsTable.readTXT(miscDataTxtStream, true);
			}
			try (InputStream miscDataTxtStream = dataSource.getResourceAsStream("Units\\CommandStrings.txt")) {
				skinsTable.readTXT(miscDataTxtStream, true);
			}
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}
		// TODO eliminate duplicate read of skin TXT!!
		for (final String file : new String[] { "war3campaignSkin.txt", "war3mapSkin.txt" }) {
			if (dataSource.has(file)) {
				try (InputStream miscDataTxtStream = dataSource.getResourceAsStream(file)) {
					skinsTable.readTXT(miscDataTxtStream, true);
				}
				catch (final IOException e) {
					throw new RuntimeException(e);
				}
			}
		}
		final Element defaultSkin = skinsTable.get("Default");
		final Element userSkin = skinsTable.get(skin) == null ? skinsTable.get(otherwise) : skinsTable.get(skin);
		final Element customSkin = skinsTable.get("CustomSkin");
		for (final String key : defaultSkin.keySet()) {
			if (!userSkin.hasField(key)) {
				userSkin.setField(key, defaultSkin.getField(key));
			}
		}
		useLanguageEntries(userSkin);
		if (customSkin != null) {
			useCustomEntries(userSkin, customSkin, dataSource);
		}
		return new GameSkin(userSkin, skinsTable);
	}

	/**
	 * A life bar of the map's that names a file which is nowhere keeps the game's fill: with none the bars over the
	 * units are black boxes.
	 */
	static void useCustomEntries(final Element userSkin, final Element customSkin, final DataSource dataSource) {
		for (final String key : customSkin.keySet()) {
			final String value = customSkin.getField(key);
			if (key.equalsIgnoreCase("SimpleHpBarConsole") && userSkin.hasField(key) && !hasTexture(dataSource, value)) {
				continue;
			}
			userSkin.setField(key, value);
		}
	}

	/**
	 * A map takes the console away by making its pictures empty ones, in its skin or by a file of the same name. The
	 * pieces a wider screen adds beyond an end of the console go with that end. To be called before the console is made.
	 */
	public void dropConsoleSidesOfEmptyEnds() {
		dropConsoleSidesOfEmptyEnds(this.skin, this.gameVersion, path -> isFullyTransparent(this.dataSource, path));
	}

	static void dropConsoleSidesOfEmptyEnds(final Element skin, final int gameVersion, final Predicate<String> empty) {
		dropConsoleSide(skin, gameVersion, empty, "ConsoleTexture01", "ConsoleTexture05", "ConsoleTexture05Overlay");
		dropConsoleSide(skin, gameVersion, empty, "ConsoleTexture04", "ConsoleTexture06", "ConsoleTexture06Overlay");
	}

	private static void dropConsoleSide(final Element skin, final int gameVersion, final Predicate<String> empty,
			final String end, final String... sides) {
		final String picture = trySkinField(skin, end, gameVersion);
		if (picture.equals(end) || !empty.test(picture)) {
			return;
		}
		for (final String side : sides) {
			// A piece the data lack stays lacking: without the first of them the console is stretched over the screen.
			if (!trySkinField(skin, side, gameVersion).equals(side)) {
				skin.setField(side, picture);
			}
		}
	}

	private static boolean isFullyTransparent(final DataSource dataSource, final String path) {
		try {
			return ImageUtils.isFullyTransparent(dataSource, AssetPathFallback.withExtension(path, ".blp"));
		}
		catch (final IOException | RuntimeException e) {
			return false;
		}
	}

	private static boolean hasTexture(final DataSource dataSource, final String path) {
		if (dataSource.has(path)) {
			return true;
		}
		final int dot = path.lastIndexOf('.');
		final String name = dot > path.lastIndexOf('\\') ? path.substring(0, dot) : path;
		return dataSource.has(name + ".blp") || dataSource.has(name + ".dds") || dataSource.has(name + ".tga");
	}

	public static GameSkin loadSkin(final DataSource dataSource, final int skinIndex) {
		final DataTable skinsTable = new DataTable(StringBundle.EMPTY);
		try (InputStream stream = dataSource.getResourceAsStream("UI\\war3skins.txt")) {
			skinsTable.readTXT(stream, true);
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}
		// TODO eliminate duplicate read of skin TXT!!
		for (final String file : new String[] { "war3campaignSkin.txt", "war3mapSkin.txt" }) {
			if (dataSource.has(file)) {
				try (InputStream miscDataTxtStream = dataSource.getResourceAsStream(file)) {
					skinsTable.readTXT(miscDataTxtStream, true);
				}
				catch (final IOException e) {
					throw new RuntimeException(e);
				}
			}
		}
		final Element main = skinsTable.get("Main");
		final String skinsField = main.getField("Skins");
		final String[] skins = skinsField.split(",");
		final Element defaultSkin = skinsTable.get("Default");
		final Element userSkin;
		if ((skinIndex >= 0) && (skinIndex < skins.length)) {
			userSkin = skinsTable.get(skins[skinIndex]);
		}
		else {
			userSkin = new Element("UserSkin", skinsTable);
		}
		final Element customSkin = skinsTable.get("CustomSkin");
		for (final String key : defaultSkin.keySet()) {
			if (!userSkin.hasField(key)) {
				userSkin.setField(key, defaultSkin.getField(key));
			}
		}
		useLanguageEntries(userSkin);
		if (customSkin != null) {
			useCustomEntries(userSkin, customSkin, dataSource);
		}
		return new GameSkin(userSkin, skinsTable);
	}

	public void loadTOCFile(final String tocFilePath) throws IOException {
		loadTOCFile(this.dataSource, tocFilePath);
	}

	/**
	 * Reads a TOC file from the given data, such as the game's own files for the interface templates, which the game
	 * reads before any map and which a map's files of the same name do not replace.
	 */
	public void loadTOCFile(final DataSource tocDataSource, final String tocFilePath) throws IOException {
		readTOCFile(tocDataSource, this.templates, tocFilePath);
		this.loadedTocs.add(tocFilePath);
		this.loadedTocSources.add(tocDataSource);
	}

	/**
	 * Takes the templates of TOC files that were read ahead, on another thread, from the given data instead of
	 * reading them here.
	 */
	public void adoptTemplates(final FrameTemplateEnvironment ready, final List<String> tocFilePaths,
			final DataSource tocDataSource) {
		this.templates.addAll(ready);
		for (final String tocFilePath : tocFilePaths) {
			this.loadedTocs.add(tocFilePath);
			this.loadedTocSources.add(tocDataSource);
		}
	}

	/**
	 * Lets go of the frame templates while this interface is not on screen (the menu during a game). They are read
	 * again from the same files when something asks for one, or at {@link #restoreTemplates()}.
	 */
	public void releaseTemplates() {
		this.templates.release(() -> {
			try {
				for (int i = 0; i < this.loadedTocs.size(); i++) {
					readTOCFile(this.loadedTocSources.get(i), this.templates, this.loadedTocs.get(i));
				}
			}
			catch (final IOException e) {
				throw new IllegalStateException("Unable to load " + this.loadedTocs, e);
			}
		});
	}

	public void restoreTemplates() {
		this.templates.restore();
	}

	public static void readTOCFile(final DataSource dataSource, final FrameTemplateEnvironment templates,
			final String tocFilePath) throws IOException {
		final DataSourceFDFParserBuilder dataSourceFDFParserBuilder = new DataSourceFDFParserBuilder(dataSource);
		final FrameDefinitionVisitor fdfVisitor = new FrameDefinitionVisitor(templates, dataSourceFDFParserBuilder);
		Log.warn("Loading TOC file: " + tocFilePath);
		final String tocFile = AssetPathFallback.findExact(dataSource, tocFilePath);
		final InputStream tocStream = dataSource.getResourceAsStream(tocFile == null ? tocFilePath : tocFile);
		if (tocStream == null) {
			throw new FileNotFoundException(tocFilePath);
		}
		final String toc;
		try (InputStream stream = tocStream) {
			toc = new String(StreamBytes.readAll(stream), StandardCharsets.UTF_8);
		}
		int tocLines = 0;
		for (final String entry : toc.split("[\r\n]")) {
			final String line = entry.trim();
			// A TOC file ends with an empty line, which names no file.
			if (line.isEmpty()) {
				continue;
			}
			if (AssetPathFallback.findExact(dataSource, line) == null) {
				// The files that are there are still read and the TOC counts as loaded.
				Log.warn("TOC file " + tocFilePath + " names a file that is not there: " + line);
				continue;
			}
			if (fdfVisitor.readFile(line)) {
				tocLines++;
			}
		}
		Log.info("TOC file loaded " + tocLines + " lines");
	}

	public boolean hasSkinField(final String file) {
		return (file != null) && this.skin.hasField(file);
	}

	public Set<String> getSkinFieldNames() {
		return this.skin.keySet();
	}

	public String getSkinField(String file) {
		if (file == null) {
			throw new NullPointerException("file is null");
		}
		if (this.skin.hasField(file)) {
			file = this.skin.getField(file);
		}
		else {
			final String fieldVersioned = file + "_V" + this.gameVersion;
			if (this.skin.hasField(fieldVersioned)) {
				file = this.skin.getField(fieldVersioned);
			}
			else {
				throw new IllegalStateException("Decorated file name lookup not available: " + file);
			}
		}
		return file;
	}

	public String trySkinField(final String file) {
		return trySkinField(this.skin, file, this.gameVersion);
	}

	/** The skin's field as another game version names it. */
	public String trySkinField(final String file, final int gameVersion) {
		return trySkinField(this.skin, file, gameVersion);
	}

	public static String trySkinField(final Element skin, String file) {
		return trySkinField(skin, file, WarsmashConstants.GAME_VERSION);
	}

	public static String trySkinField(final Element skin, String file, final int gameVersion) {
		if (file == null) {
			throw new NullPointerException("file is null");
		}
		if (skin.hasField(file)) {
			file = skin.getField(file);
		}
		else {
			final String fieldVersioned = file + "_V" + gameVersion;
			if (skin.hasField(fieldVersioned)) {
				file = skin.getField(fieldVersioned);
			}
		}
		return file;
	}

	/** What a name of music stands for: the skin's entry for the game version, else its plain one, else the name. */
	public String musicField(final String name) {
		return musicField(this.skin, name, this.gameVersion);
	}

	static String musicField(final Element skin, final String name, final int gameVersion) {
		final String versioned = name + "_V" + gameVersion;
		return skin.hasField(versioned) ? skin.getField(versioned) : skin.hasField(name) ? skin.getField(name) : name;
	}

	public DataTable getSkinData() {
		return this.skinData;
	}

	/** The engine's own string for the game's language only ("KEY_ESES"), or null when SmashStrings has none for it. */
	public String smashLanguageString(final String key) {
		final String name = key + "_" + GameLanguage.ofOwnWords().toUpperCase(Locale.ROOT);
		final String text = this.templates.getDecoratedString(name);
		return (text.equals(name) || text.isEmpty()) ? null : text;
	}

	/**
	 * A string of the engine's own interface: the one SmashStrings has for the game's language under "KEY_ESES", else
	 * the plain "KEY", else the English text, so that no language shows a key or nothing.
	 */
	public String smashString(final String key, final String english) {
		for (final String name : new String[] { key + "_" + GameLanguage.ofOwnWords().toUpperCase(Locale.ROOT), key }) {
			final String text = this.templates.getDecoratedString(name);
			if (!text.equals(name) && !text.isEmpty()) {
				return text;
			}
		}
		return english;
	}

	/**
	 * The key of a scripted dialog button string: UI\MiscUI.txt [Hotkeys] holds it under the string's name, as 'C',
	 * since the string itself only paints the letter white. An entry with the game's language after a colon
	 * ("KEY:deDE") goes before the plain one.
	 */
	public int getLocalizedHotkey(final String key) {
		if (this.localizedHotkeys == null) {
			final DataTable miscUI = new DataTable(StringBundle.EMPTY);
			try (InputStream stream = this.dataSource.getResourceAsStream("UI\\MiscUI.txt")) {
				miscUI.readTXT(stream, true);
			}
			catch (final IOException e) {
				throw new IllegalStateException(e);
			}
			this.localizedHotkeys = miscUI;
		}
		final Element hotkeys = this.localizedHotkeys.get("Hotkeys");
		if (hotkeys != null) {
			for (final String name : new String[] { key + ":" + GameLanguage.inGame(), key }) {
				final String value = hotkeys.getField(name);
				if ((value.length() == 3) && (value.charAt(0) == '\'') && (value.charAt(2) == '\'')) {
					return value.charAt(1);
				}
			}
		}
		final String text = this.templates.getDecoratedString(key);
		if (text.equals(key) || key.startsWith(WTS.KEY_PREFIX)) {
			// No string has this key; map string keys are not looked up here either.
			return 0;
		}
		final int white = text.toLowerCase(Locale.US).indexOf("|cffffffff");
		if ((white >= 0) && ((white + 10) < text.length())) {
			return Character.toUpperCase(text.charAt(white + 10));
		}
		return text.isEmpty() ? 0 : text.charAt(0);
	}

	/**
	 * For the engine's own interface, which adds a frame made under another owner where it belongs itself: adding it to
	 * the owner as well would draw it twice, the second time over the owner's later children.
	 */
	public UIFrame createFrame(final String name, final UIFrame owner, final int priority, final int createContext) {
		return createFrame(name, owner, createContext, Attach.ROOT);
	}

	/** For a map's script, whose frames are drawn with the owner it names. */
	public UIFrame createScriptFrame(final String name, final UIFrame owner, final int priority,
			final int createContext) {
		return createFrame(name, owner, createContext, Attach.OWNER);
	}

	private UIFrame createFrame(final String name, final UIFrame owner, final int createContext,
			final Attach attach) {
		final FrameDefinition frameDefinition = this.templates.getFrame(name);
		if (frameDefinition == null) {
			// A map's script may ask for a frame its own files never defined; the game gives it no frame.
			return null;
		}
		this.createContext = createContext;
		try {
			final UIFrame inflatedFrame = inflate(frameDefinition, owner, null,
					frameDefinition.has("DecorateFileNames"));
			attach(inflatedFrame, owner, attach);
			return inflatedFrame;
		}
		finally {
			this.createContext = 0;
		}
	}

	private enum Attach {
		/** Added to the interface only when made under it. */
		ROOT,
		/** Added to its owner, or to the interface when the owner holds no children. */
		OWNER,
		/** Drawn by its owner alone. */
		NONE
	}

	private void attach(final UIFrame frame, final UIFrame owner, final Attach attach) {
		if ((frame == null) || (attach == Attach.NONE)) {
			return;
		}
		if (attach == Attach.ROOT) {
			if (owner == this) {
				add(frame);
			}
		}
		else if (owner instanceof AbstractUIFrame) {
			((AbstractUIFrame) owner).add(frame);
		}
		else {
			addAbove(frame, owner);
		}
	}

	/**
	 * A frame made under one that keeps no children of its own (a button, a text) is held by the nearest frame up the
	 * owner's parents that keeps children, just after the owner's branch, so that it is drawn over its owner and under
	 * what is over the owner, as children are.
	 */
	public void addAbove(final UIFrame frame, final UIFrame owner) {
		UIFrame branch = owner;
		AbstractUIFrame holder = null;
		while ((branch != null) && ((holder = holderOf(branch)) == null)) {
			branch = branch.getParent();
		}
		if (holder == null) {
			add(frame);
			return;
		}
		final List<UIFrame> held = holder.getChildFrames();
		int index = held.indexOf(branch) + 1;
		while ((index < held.size()) && isUnder(held.get(index), branch)) {
			index++;
		}
		holder.add(index, frame);
		if (frame instanceof AbstractRenderableFrame) {
			((AbstractRenderableFrame) frame).setHeldBy(owner, holder);
		}
		if (holder == this) {
			registerName(frame.getName(), frame);
		}
	}

	/** The frame whose children list has this frame, or null when none has it. */
	public AbstractUIFrame holderOf(final UIFrame frame) {
		for (UIFrame owner = frame.getParent(); owner != null; owner = owner.getParent()) {
			if ((owner instanceof AbstractUIFrame) && ((AbstractUIFrame) owner).getChildFrames().contains(frame)) {
				return (AbstractUIFrame) owner;
			}
		}
		return getChildFrames().contains(frame) ? this : null;
	}

	/**
	 * Takes out the frames under this one that were held above their owners outside it, to be held again with
	 * {@link #addAbove} once the frame has moved.
	 */
	public List<UIFrame> takeHeldUnder(final UIFrame frame) {
		final List<UIFrame> taken = new ArrayList<>();
		UIFrame branch = frame;
		AbstractUIFrame holder = null;
		while ((branch != null) && ((holder = holderOf(branch)) == null)) {
			branch = branch.getParent();
		}
		if (holder != null) {
			for (final Iterator<UIFrame> iterator = holder.getChildFrames().iterator(); iterator.hasNext();) {
				final UIFrame held = iterator.next();
				if ((held != frame) && isUnder(held, frame)) {
					taken.add(held);
					iterator.remove();
				}
			}
			holder.notifyWatcher();
		}
		return taken;
	}

	private static boolean isUnder(final UIFrame frame, final UIFrame ancestor) {
		for (UIFrame parent = frame.getParent(); parent != null; parent = parent.getParent()) {
			if (parent == ancestor) {
				return true;
			}
		}
		return false;
	}

	public UIFrame createSimpleFrame(final String name, final UIFrame owner, final int createContext) {
		this.createContext = createContext;
		try {
			return createSimpleFrame(name, owner);
		}
		finally {
			this.createContext = 0;
		}
	}

	private UIFrame createSimpleFrame(final String name, final UIFrame owner) {
		final FrameDefinition frameDefinition = this.templates.getFrame(name);
		if (frameDefinition == null) {
			final SimpleFrame simpleFrame = new SimpleFrame(name, owner);
			if (owner instanceof AbstractUIFrame) {
				((AbstractUIFrame) owner).add(simpleFrame);
			}
			else {
				addAbove(simpleFrame, owner);
			}
			return simpleFrame;
		}
		else if (frameDefinition.getFrameClass() == FrameClass.Frame) {
			final UIFrame inflated = inflate(frameDefinition, owner, null, frameDefinition.has("DecorateFileNames"));
			if (owner instanceof AbstractUIFrame) {
				((AbstractUIFrame) owner).add(inflated);
			}
			else {
				addAbove(inflated, owner);
			}
			return inflated;
		}
		return null;
	}

	public TextureFrame createTextureFrame(final String name, final UIFrame parent, final boolean decorateFileNames,
			final Vector4Definition texCoord) {
		final TextureFrame textureFrame = new TextureFrame(name, parent, decorateFileNames, texCoord);
		registerName(name, textureFrame);
		add(textureFrame);
		checkInternalMappingSize();
		return textureFrame;
	}

	public TextureFrame createTextureFrame(final String name, final UIFrame parent, final boolean decorateFileNames,
			final Vector4Definition texCoord, final FilterMode filterMode) {
		final FilterModeTextureFrame textureFrame = new FilterModeTextureFrame(name, parent, decorateFileNames,
				texCoord);
		textureFrame.setFilterMode(filterMode);
		registerName(name, textureFrame);
		add(textureFrame);
		checkInternalMappingSize();
		return textureFrame;
	}

	public StringFrame createStringFrame(final String name, final UIFrame parent, final Color color,
			final TextJustify justifyH, final TextJustify justifyV, final float fdfFontSize) {
		return createStringFrame(name, parent, color, null, justifyH, justifyV, fdfFontSize);
	}

	public StringFrame createStringFrame(final String name, final UIFrame parent, final Color color,
			final Color highlightColor, final TextJustify justifyH, final TextJustify justifyV,
			final float fdfFontSize) {
		final BitmapFont frameFont = generateFont(fdfFontSize);
		final StringFrame stringFrame = new StringFrame(name, parent, color, justifyH, justifyV, frameFont, name,
				highlightColor, null);
		registerName(name, stringFrame);
		add(stringFrame);
		checkInternalMappingSize();
		return stringFrame;
	}

	/**
	 * The dialog of the game on the screen: while it is visible it stays over the other children of its level, those
	 * added after it too; only what is over the plain ones ({@link #setPlainTop}) and a frame of a higher level are over
	 * it.
	 */
	public void setFrontFrame(final UIFrame frame) {
		this.frontFrame = frame;
		super.placeByLevel(frame);
	}

	/**
	 * Where the front frame is among the children, else -1: when it is not visible, or when a frame of a higher level,
	 * which may have models, is over it. What the interface itself keeps over the plain frames has none.
	 */
	public int getFrontIndex() {
		if ((this.frontFrame == null) || !this.frontFrame.isVisible()) {
			return -1;
		}
		final List<UIFrame> children = getChildFrames();
		final int plainEnd = plainEnd();
		int index = children.size() - 1;
		while ((index >= 0) && (children.get(index) != this.frontFrame)) {
			if (children.get(index).isVisible() && ((index < plainEnd) || (levelOf(children.get(index)) > 0))) {
				return -1;
			}
			index--;
		}
		return index;
	}

	/**
	 * From now on this child ends the frames of the lowest level: those a map's script or the game adds or places by
	 * level go under it, whenever they are made, and only a higher level goes over what is above it.
	 */
	public void setPlainTop(final UIFrame child) {
		this.plainTop = child;
	}

	private int plainEnd() {
		final int end = this.plainTop == null ? -1 : getChildFrames().lastIndexOf(this.plainTop);
		return end < 0 ? getChildFrames().size() : end;
	}

	@Override
	protected int levelIndex(final int level) {
		final int index = super.levelIndex(level);
		return level > 0 ? index : Math.min(index, plainEnd());
	}

	/** Puts a child of the interface's own over all others of the lowest level, those above the plain ones too. */
	public void placeOverPlain(final UIFrame childFrame) {
		if (getChildFrames().remove(childFrame)) {
			getChildFrames().add(super.levelIndex(0), childFrame);
			notifyWatcher();
		}
	}

	private void keepFront(final UIFrame placed) {
		if ((this.frontFrame != null) && (placed != this.frontFrame) && this.frontFrame.isVisible()) {
			super.placeByLevel(this.frontFrame);
		}
	}

	@Override
	public void placeByLevel(final UIFrame childFrame) {
		super.placeByLevel(childFrame);
		keepFront(childFrame);
	}

	@Override
	public void remove(UIFrame childFrame) {
		if (childFrame == this.frontFrame) {
			this.frontFrame = null;
		}
		// The name may be a later frame's by now.
		forgetName(childFrame);
		super.remove(childFrame);
	}

	/** No lookup by name finds the frame any more; for a frame that goes with the one it is in too. */
	public void forgetName(final UIFrame frame) {
		final String name = frame.getName();
		this.nameToFrame.remove(name, frame);
		final Map<Integer, UIFrame> byContext = this.namedByContext.get(name);
		if (byContext != null) {
			for (final Iterator<Map.Entry<Integer, UIFrame>> iterator = byContext.entrySet().iterator(); iterator
					.hasNext();) {
				final Map.Entry<Integer, UIFrame> named = iterator.next();
				if (named.getValue() == frame) {
					iterator.remove();
					this.nameStamps.remove(stampKey(name, named.getKey()));
				}
			}
			if (byContext.isEmpty()) {
				this.namedByContext.remove(name);
			}
		}
	}

	public BitmapFont generateFont(final float fdfFontSize) {
		this.fontParam.size = fontPixelSize(this.viewport, fdfFontSize);
		if (this.fontParam.size == 0) {
			this.fontParam.size = 128;
		}
		final BitmapFont frameFont = this.fontGenerator.generateFont(this.fontParam);
		return frameFont;
	}

	/** The interface's font at a size given in the interface's own pixels (cached per size, like the FDF-sized ones). */
	public BitmapFont generateFontPixels(final int pixels) {
		this.fontParam.size = Math.max(1, pixels);
		return this.fontGenerator.generateFont(this.fontParam);
	}

	/** The same font at a part of its size, for a text too long for its place. */
	public BitmapFont smallerFont(final BitmapFont font, final float share) {
		return FontGeneratorHolder.smaller(font, share, this.fontParam);
	}

	/** A font of the given file at the given FDF size; the interface's own font when the file is not in the data. */
	public BitmapFont generateFont(final String fontFile, final float fdfFontSize) {
		final FontGeneratorHolder generator = (fontFile == null) || fontFile.isEmpty() ? null
				: this.dynamicFontGeneratorHolder.getFontGeneratorForFile(fontFile);
		if (generator == null) {
			return generateFont(fdfFontSize);
		}
		this.fontParam.size = Math.max(1, fontPixelSize(this.viewport, fdfFontSize));
		return generator.generateFont(this.fontParam);
	}

	private UIFrame inflateButtonPart(final String templateName, final UIFrame button,
			final FrameDefinition buttonDefinition, final boolean decorateFileNames) {
		if (templateName == null) {
			return null;
		}
		final FrameDefinition template = this.templates.getFrame(templateName);
		if (template == null) {
			return null;
		}
		final UIFrame part = inflate(template, button, buttonDefinition, decorateFileNames);
		part.setSetAllPoints(true);
		return part;
	}

	private UIFrame inflateButtonText(final StringPairFrameDefinitionField textDefinition, final UIFrame button,
			final FrameDefinition buttonDefinition, final boolean decorateFileNames) {
		if (textDefinition == null) {
			return null;
		}
		final UIFrame text = inflateButtonPart(textDefinition.getFirst(), button, buttonDefinition, decorateFileNames);
		if (text != null) {
			setDecoratedText((StringFrame) text, textDefinition.getSecond());
		}
		return text;
	}

	private Texture simpleCheckBoxTexture(final FrameDefinition frameDefinition, final String field,
			final boolean decorateFileNames) {
		final String file = frameDefinition.getString(field);
		if (file == null) {
			return null;
		}
		return loadTexture(decorateFileNames ? trySkinField(file) : file);
	}

	public UIFrame inflate(final FrameDefinition frameDefinition, final UIFrame parent,
			final FrameDefinition parentDefinitionIfAvailable, final boolean inDecorateFileNames) {
		UIFrame inflatedFrame = null;
		BitmapFont frameFont = null;
		Viewport viewport2 = this.viewport;
		switch (frameDefinition.getFrameClass()) {
		case Frame:
			if ("SIMPLEFRAME".equals(frameDefinition.getFrameType())) {
				final SimpleFrame simpleFrame = new SimpleFrame(frameDefinition.getName(), parent);
				// TODO: we should not need to put ourselves in this map 2x, but we do
				// since there are nested inflate calls happening before the general case
				// mapping
				registerName(frameDefinition.getName(), simpleFrame);
				for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
					final UIFrame inflatedChild = inflate(childDefinition, simpleFrame, frameDefinition,
							inDecorateFileNames || childDefinition.has("DecorateFileNames"));
					// A nested simple frame that gives no size or points covers its parent, as the 2.0 console's
					// ConsoleTopBar and ConsoleBottomBarOverlay expect for their anchored textures.
					if ((childDefinition.getFrameClass() == FrameClass.Frame)
							&& "SIMPLEFRAME".equals(childDefinition.getFrameType()) && isUnplaced(childDefinition)) {
						inflatedChild.setSetAllPoints(true);
					}
					simpleFrame.add(inflatedChild);
				}
				inflatedFrame = simpleFrame;
			}
			else if ("SIMPLESTATUSBAR".equals(frameDefinition.getFrameType())) {
				final boolean decorateFileNames = frameDefinition.has("DecorateFileNames")
						|| ((parentDefinitionIfAvailable != null)
								&& parentDefinitionIfAvailable.has("DecorateFileNames"));
				final SimpleStatusBarFrame simpleStatusBarFrame = new SimpleStatusBarFrame(frameDefinition.getName(),
						parent, decorateFileNames, false, 0.0f);
				// Its parts pin to the bar by name, so the bar is known before they are made.
				registerName(frameDefinition.getName(), simpleStatusBarFrame);
				for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
					simpleStatusBarFrame.add(inflate(childDefinition, simpleStatusBarFrame, frameDefinition,
							inDecorateFileNames || childDefinition.has("DecorateFileNames")));
				}
				final String barTexture = frameDefinition.getString("BarTexture");
				if (barTexture != null) {
					simpleStatusBarFrame.getBarFrame().setTexture(barTexture, this);
					simpleStatusBarFrame.getBorderFrame().setTexture(barTexture + "Border", this);
				}
				inflatedFrame = simpleStatusBarFrame;
			}
			else if ("STATUSBAR".equals(frameDefinition.getFrameType())) {
				final StatusBarSpriteFrame statusBarFrame = new StatusBarSpriteFrame(frameDefinition.getName(), parent,
						this.uiScene, viewport2);
				this.spriteFrames.add(statusBarFrame);
				String spriteModel = frameDefinition.getString("StatusBarSprite");
				if (((frameDefinition.has("DecorateFileNames") || inDecorateFileNames) && (spriteModel != null))
						&& this.skin.hasField(spriteModel)) {
					spriteModel = this.skin.getField(spriteModel);
				}
				if (spriteModel != null) {
					setSpriteFrameModel(statusBarFrame, spriteModel);
				}
				final Vector4Definition spriteScale = frameDefinition.getVector4("SpriteScale");
				if (spriteScale != null) {
					statusBarFrame.setModelScale(spriteScale.getX());
				}
				final Float alpha = frameDefinition.getFloat("Alpha");
				if (alpha != null) {
					statusBarFrame.setModelAlpha(Math.max(0, Math.min(255, alpha)) / 255f);
				}
				registerName(frameDefinition.getName(), statusBarFrame);
				for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
					statusBarFrame.add(inflate(childDefinition, statusBarFrame, frameDefinition,
							inDecorateFileNames || childDefinition.has("DecorateFileNames")));
				}
				inflatedFrame = statusBarFrame;
			}
			else if ("SCROLLBAR".equals(frameDefinition.getFrameType())
					|| "SLIDER".equals(frameDefinition.getFrameType())) {
				final boolean vertical = frameDefinition.has("SliderLayoutVertical");
				final boolean horizontal = frameDefinition.has("SliderLayoutHorizontal");

				final boolean decorateFileNames = frameDefinition.has("DecorateFileNames")
						|| ((parentDefinitionIfAvailable != null)
								&& parentDefinitionIfAvailable.has("DecorateFileNames"));
				final ScrollBarFrame scrollBarFrame = new ScrollBarFrame(frameDefinition.getName(), parent, vertical);

				final Float sliderMinValue = frameDefinition.getFloat("SliderMinValue");
				if (sliderMinValue != null) {
					scrollBarFrame.setMinValue(sliderMinValue.intValue());
				}
				final Float sliderMaxValue = frameDefinition.getFloat("SliderMaxValue");
				if (sliderMaxValue != null) {
					scrollBarFrame.setMaxValue(sliderMaxValue.intValue());
				}
				final Float sliderStepSize = frameDefinition.getFloat("SliderStepSize");
				if (sliderStepSize != null) {
					scrollBarFrame.setStepSize(sliderStepSize.intValue());
				}

				final String controlBackdropKey = frameDefinition.getString("ControlBackdrop");
				final String controlDisabledBackdropKey = frameDefinition.getString("ControlDisabledBackdrop");
				final String incButtonFrameKey = frameDefinition.getString("ScrollBarIncButtonFrame");
				final String decButtonFrameKey = frameDefinition.getString("ScrollBarDecButtonFrame");
				final String thumbButtonFrameKey = frameDefinition.getString("SliderThumbButtonFrame");
				for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
					if (childDefinition.getName().equals(controlBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, scrollBarFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						scrollBarFrame.setControlBackdrop(inflatedChild);
					}
					else if (childDefinition.getName().equals(controlDisabledBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, scrollBarFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						scrollBarFrame.setControlDisabledBackdrop(inflatedChild);
					}
					else if (childDefinition.getName().equals(incButtonFrameKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, scrollBarFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.addSetPoint(new SetPoint(FramePoint.TOP, scrollBarFrame, FramePoint.TOP, 0, 0));
						scrollBarFrame.setIncButtonFrame(inflatedChild);
					}
					else if (childDefinition.getName().equals(decButtonFrameKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, scrollBarFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild
								.addSetPoint(new SetPoint(FramePoint.BOTTOM, scrollBarFrame, FramePoint.BOTTOM, 0, 0));
						scrollBarFrame.setDecButtonFrame(inflatedChild);
					}
					else if (childDefinition.getName().equals(thumbButtonFrameKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, scrollBarFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						scrollBarFrame.setThumbButtonFrame(inflatedChild);
						scrollBarFrame.setValue(this, viewport2, 50);
					}
				}
				final Float sliderInitialValue = frameDefinition.getFloat("SliderInitialValue");
				if (sliderInitialValue != null) {
					scrollBarFrame.setValue(this, viewport2, sliderInitialValue.intValue());
				}
				inflatedFrame = scrollBarFrame;
			}
			else if ("SPRITE".equals(frameDefinition.getFrameType())
					|| "MODEL".equals(frameDefinition.getFrameType())) {
				if (frameDefinition.getName().endsWith("Portrait")) {
					final SpriteFrame2 spriteFrame = new SpriteFrame2(frameDefinition.getName(), parent, viewport2,
							this.modelViewer);
					String backgroundArt = frameDefinition.getString("BackgroundArt");
					if (frameDefinition.has("DecorateFileNames") || inDecorateFileNames) {
						if (backgroundArt != null) {
							if (this.skin.hasField(backgroundArt)) {
								backgroundArt = this.skin.getField(backgroundArt);
							}
						}
					}
					if (backgroundArt != null) {
						setSpriteFrameModel(spriteFrame, backgroundArt);
					}
					viewport2 = this.viewport; // TODO was fdfCoordinateResolutionDummyViewport here previously, but is
												// that
					// a good idea?
					registerName(frameDefinition.getName(), spriteFrame);
					for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
						spriteFrame.add(inflate(childDefinition, spriteFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames")));
					}
					this.portraitFrames.add(spriteFrame);
					inflatedFrame = spriteFrame;
				}
				else {
					final SpriteFrame spriteFrame = new SpriteFrame(frameDefinition.getName(), parent, this.uiScene,
							viewport2);
					this.spriteFrames.add(spriteFrame);
					String backgroundArt = frameDefinition.getString("BackgroundArt");
					if (frameDefinition.has("DecorateFileNames") || inDecorateFileNames) {
						if (backgroundArt != null) {
							if (this.skin.hasField(backgroundArt)) {
								backgroundArt = this.skin.getField(backgroundArt);
							}
						}
					}
					if (backgroundArt != null) {
						setSpriteFrameModel(spriteFrame, backgroundArt);
					}
					if ("MODEL".equals(frameDefinition.getFrameType()) && (frameDefinition.getFloat("Width") == null)
							&& (frameDefinition.getFloat("Height") == null) && !frameDefinition.has("SetAllPoints")) {
						spriteFrame.setSizedByModel(true);
					}
					viewport2 = this.viewport; // TODO was fdfCoordinateResolutionDummyViewport here previously, but is
												// that
					// a good idea?
					registerName(frameDefinition.getName(), spriteFrame);
					for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
						spriteFrame.add(inflate(childDefinition, spriteFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames")));
					}
					inflatedFrame = spriteFrame;
				}
			}
			else if ("FRAME".equals(frameDefinition.getFrameType())) {
				final SimpleFrame simpleFrame = new SimpleFrame(frameDefinition.getName(), parent);
				// TODO: we should not need to put ourselves in this map 2x, but we do
				// since there are nested inflate calls happening before the general case
				// mapping
				registerName(frameDefinition.getName(), simpleFrame);
				for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
					simpleFrame.add(inflate(childDefinition, simpleFrame, frameDefinition,
							inDecorateFileNames || childDefinition.has("DecorateFileNames")));
				}
				inflatedFrame = simpleFrame;
			}
			else if ("DIALOG".equals(frameDefinition.getFrameType())) {
				final SimpleFrame simpleFrame = new SimpleFrame(frameDefinition.getName(), parent);
				// TODO: we should not need to put ourselves in this map 2x, but we do
				// since there are nested inflate calls happening before the general case
				// mapping
				final String dialogBackdropKey = frameDefinition.getString("DialogBackdrop");
				registerName(frameDefinition.getName(), simpleFrame);

				if (SHOW_BLACKNESS_BEHIND_DIALOGS) {
					final TextureFrame modalDialogBlacknessScreenCover = new ClickConsumingTextureFrame(null, parent,
							false, null);
					modalDialogBlacknessScreenCover.setTexture("Textures\\Black32.blp", this);
					modalDialogBlacknessScreenCover.setColor(1.0f, 1.0f, 1.0f, 0.5f);
					modalDialogBlacknessScreenCover.setSetAllPoints(true);
					simpleFrame.add(modalDialogBlacknessScreenCover);
				}
				for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
					if (childDefinition.getName().equals(dialogBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, simpleFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						simpleFrame.add(inflatedChild);
					}
					else {
						simpleFrame.add(inflate(childDefinition, simpleFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames")));
					}
				}
				inflatedFrame = simpleFrame;
			}
			else if ("TEXT".equals(frameDefinition.getFrameType())) {
				final Float textLength = frameDefinition.getFloat("TextLength");
				TextJustify justifyH = frameDefinition.getTextJustify("FontJustificationH");
				if (justifyH == null) {
					justifyH = TextJustify.LEFT;
				}
				final TextJustify lineJustifyH = justifyH;
				TextJustify justifyV = frameDefinition.getTextJustify("FontJustificationV");
				if (justifyV == null) {
					justifyV = TextJustify.MIDDLE;
				}
				for (final SetPointDefinition setPoint : frameDefinition.getSetPoints()) {
					if (((setPoint.getMyPoint() == FramePoint.TOP) && (setPoint.getOtherPoint() == FramePoint.TOP))
							|| ((setPoint.getMyPoint() == FramePoint.BOTTOM)
									&& (setPoint.getOtherPoint() == FramePoint.BOTTOM))) {
						justifyH = TextJustify.CENTER;
					}
				}

				String fontFlagsString = frameDefinition.getString("FontFlags");
				if (fontFlagsString == null) {
					fontFlagsString = "";
				}
				final EnumSet<FontFlags> fontFlags = FontFlags.parseFontFlags(fontFlagsString);

				Color fontColor;
				final Vector4Definition fontColorDefinition = frameDefinition.getVector4("FontColor");
				if (fontColorDefinition == null) {
					fontColor = Color.WHITE;
				}
				else {
					fontColor = new Color(fontColorDefinition.getX(), fontColorDefinition.getY(),
							fontColorDefinition.getZ(), fontColorDefinition.getW());
				}

				Color fontHighlightColor;
				final Vector4Definition fontHighlightColorDefinition = frameDefinition.getVector4("FontHighlightColor");
				if (fontHighlightColorDefinition == null) {
					fontHighlightColor = null;
				}
				else {
					fontHighlightColor = new Color(fontHighlightColorDefinition.getX(),
							fontHighlightColorDefinition.getY(), fontHighlightColorDefinition.getZ(),
							fontHighlightColorDefinition.getW());
				}

				Color fontDisabledColor;
				final Vector4Definition fontDisabledColorDefinition = frameDefinition.getVector4("FontDisabledColor");
				if (fontDisabledColorDefinition == null) {
					fontDisabledColor = null;
				}
				else {
					fontDisabledColor = new Color(fontDisabledColorDefinition.getX(),
							fontDisabledColorDefinition.getY(), fontDisabledColorDefinition.getZ(),
							fontDisabledColorDefinition.getW());
				}

				Color fontShadowColor;
				final Vector4Definition fontShadowColorDefinition = frameDefinition.getVector4("FontShadowColor");
				if (fontShadowColorDefinition == null) {
					fontShadowColor = null;
				}
				else {
					fontShadowColor = new Color(fontShadowColorDefinition.getX(), fontShadowColorDefinition.getY(),
							fontShadowColorDefinition.getZ(), fontShadowColorDefinition.getW());
				}
				FontDefinition font = frameDefinition.getFont("FrameFont");
				if ((font == null) && (parentDefinitionIfAvailable != null)) {
					font = parentDefinitionIfAvailable.getFont("FrameFont");
				}
				this.fontParam.size = fontPixelSize(viewport2,
						font == null ? DEFAULT_TEXT_FONT_HEIGHT : font.getFontSize());
				if (this.fontParam.size == 0) {
					this.fontParam.size = 24;
				}
				if (font == null) {
					frameFont = this.fontGenerator.generateFont(this.fontParam);
				}
				else {
					frameFont = this.dynamicFontGeneratorHolder.getFontGenerator(font.getFontName())
							.generateFont(this.fontParam);
				}
				// A text frame without a Text field is empty until a script or the interface sets one.
				String textString = "";
				String text = frameDefinition.getString("Text");
				if (text != null) {
					final String decoratedString = this.templates.getDecoratedString(text);
					if (decoratedString != text) {
						text = decoratedString;
					}
					textString = text;
				}
				final StringFrame stringFrame = new StringFrame(frameDefinition.getName(), parent, fontColor, justifyH,
						justifyV, frameFont, textString, fontHighlightColor, fontDisabledColor);
				// A text anchored by its top or bottom middle stands centered there, but its lines keep the
				// justification of its definition.
				stringFrame.setLineJustifyH(lineJustifyH);
				if (fontFlags.contains(FontFlags.PASSWORDFIELD)) {
					stringFrame.setPasswordField(true);
				}
				if (fontShadowColor != null) {
					final Vector2Definition shadowOffset = frameDefinition.getVector2("FontShadowOffset");
					stringFrame.setFontShadowColor(fontShadowColor);
					stringFrame.setFontShadowOffsetX(convertX(viewport2, shadowOffset.getX()));
					stringFrame.setFontShadowOffsetY(convertY(viewport2, shadowOffset.getY()));
				}
				inflatedFrame = stringFrame;
			}
			else if ("GLUETEXTBUTTON".equals(frameDefinition.getFrameType())) {
				// ButtonText & ControlBackdrop
				final GlueTextButtonFrame glueButtonFrame = new GlueTextButtonFrame(frameDefinition.getName(), parent);
				// TODO: we should not need to put ourselves in this map 2x, but we do
				// since there are nested inflate calls happening before the general case
				// mapping
				registerName(frameDefinition.getName(), glueButtonFrame);
				final String controlBackdropKey = frameDefinition.getString("ControlBackdrop");
				final String controlPushedBackdropKey = frameDefinition.getString("ControlPushedBackdrop");
				final String controlDisabledBackdropKey = frameDefinition.getString("ControlDisabledBackdrop");
				final String controlMouseOverHighlightKey = frameDefinition.getString("ControlMouseOverHighlight");
				final String controlDisabledPushedBackdropKey = frameDefinition
						.getString("ControlDisabledPushedBackdrop");
				final String buttonTextKey = frameDefinition.getString("ButtonText");
				for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
					if (childDefinition.getName().equals(controlBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlBackdrop(inflatedChild);
					}
					else if (childDefinition.getName().equals(controlPushedBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlPushedBackdrop(inflatedChild);
					}
					else if (childDefinition.getName().equals(controlDisabledBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlDisabledBackdrop(inflatedChild);
					}
					else if (childDefinition.getName().equals(controlMouseOverHighlightKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlMouseOverHighlight(inflatedChild);
					}
					else if (childDefinition.getName().equals(controlDisabledPushedBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlDisabledPushedBackdrop(inflatedChild);
					}
					else if (childDefinition.getName().equals(buttonTextKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setButtonText(buttonLabel(inflatedChild));
					}
				}
				final String controlStyleString = frameDefinition.getString("ControlStyle");
				if (controlStyleString != null) {
					final EnumSet<ControlStyle> controlStyle = ControlStyle.parseControlStyle(controlStyleString);
					if (controlStyle.contains(ControlStyle.AUTOTRACK)
							&& controlStyle.contains(ControlStyle.HIGHLIGHTONMOUSEOVER)) {
						glueButtonFrame.setHighlightOnMouseOver(true);
					}
				}
				inflatedFrame = glueButtonFrame;
			}
			else if ("POPUPMENU".equals(frameDefinition.getFrameType())
					|| "GLUEPOPUPMENU".equals(frameDefinition.getFrameType())) {
				// ButtonText & ControlBackdrop
				final PopupMenuFrame glueButtonFrame = new PopupMenuFrame(frameDefinition.getName(), parent);
				// TODO: we should not need to put ourselves in this map 2x, but we do
				// since there are nested inflate calls happening before the general case
				// mapping
				registerName(frameDefinition.getName(), glueButtonFrame);

				final Float popupButtonInset = frameDefinition.getFloat("PopupButtonInset");
				final String controlBackdropKey = frameDefinition.getString("ControlBackdrop");
				final String controlPushedBackdropKey = frameDefinition.getString("ControlPushedBackdrop");
				final String controlDisabledBackdropKey = frameDefinition.getString("ControlDisabledBackdrop");
				final String controlMouseOverHighlightKey = frameDefinition.getString("ControlMouseOverHighlight");
				final String buttonTextKey = frameDefinition.getString("PopupTitleFrame");
				final String popupArrowFrameKey = frameDefinition.getString("PopupArrowFrame");
				final String popupMenuFrameKey = frameDefinition.getString("PopupMenuFrame");
				for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
					if (childDefinition.getName().equals(controlBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlBackdrop(inflatedChild);
					}
					else if (childDefinition.getName().equals(controlPushedBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlPushedBackdrop(inflatedChild);
					}
					else if (childDefinition.getName().equals(controlDisabledBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlDisabledBackdrop(inflatedChild);
					}
					else if (childDefinition.getName().equals(controlMouseOverHighlightKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlMouseOverHighlight(inflatedChild);
					}
					else if (childDefinition.getName().equals(buttonTextKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.addSetPoint(new SetPoint(FramePoint.LEFT, glueButtonFrame, FramePoint.LEFT,
								convertX(viewport2, popupButtonInset), 0));
						if (inflatedChild instanceof GlueTextButtonFrame) {
							// The title is one of the list's choices, a player's name for one, and no name of the button.
							final UIFrame title = ((GlueTextButtonFrame) inflatedChild).getButtonText();
							if (title instanceof StringFrame) {
								((StringFrame) title).setButtonLabel(false);
							}
						}
						glueButtonFrame.setButtonText(inflatedChild);
					}
					else if (childDefinition.getName().equals(popupArrowFrameKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.addSetPoint(new SetPoint(FramePoint.RIGHT, glueButtonFrame, FramePoint.RIGHT,
								convertX(viewport2, -popupButtonInset), 0));
						glueButtonFrame.setPopupArrowFrame(inflatedChild);
					}
					else if (childDefinition.getName().equals(popupMenuFrameKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						add(inflatedChild);
						inflatedChild.addSetPoint(
								new SetPoint(FramePoint.TOPLEFT, glueButtonFrame, FramePoint.BOTTOMLEFT, 0, 0));
						inflatedChild.addSetPoint(
								new SetPoint(FramePoint.TOPRIGHT, glueButtonFrame, FramePoint.BOTTOMRIGHT, 0, 0));
						if (inflatedChild instanceof MenuFrame) {
							((MenuFrame) inflatedChild).setOnClick(new MenuClickListener() {
								@Override
								public void onClick(final int button, final int menuItemIndex) {
									glueButtonFrame.onClickItem(button, menuItemIndex);
								}
							});
						}
						glueButtonFrame.setPopupMenuFrame(inflatedChild);
					}
				}
				final String controlStyleString = frameDefinition.getString("ControlStyle");
				if (controlStyleString != null) {
					final EnumSet<ControlStyle> controlStyle = ControlStyle.parseControlStyle(controlStyleString);
					if (controlStyle.contains(ControlStyle.AUTOTRACK)
							&& controlStyle.contains(ControlStyle.HIGHLIGHTONMOUSEOVER)) {
						glueButtonFrame.setHighlightOnMouseOver(true);
					}
				}
				inflatedFrame = glueButtonFrame;
			}
			else if ("SIMPLECHECKBOX".equals(frameDefinition.getFrameType())) {
				final boolean decorateFileNames = frameDefinition.has("DecorateFileNames") || inDecorateFileNames;
				final SimpleCheckBoxFrame checkBoxFrame = new SimpleCheckBoxFrame(frameDefinition.getName(), parent);
				checkBoxFrame.setTextures(simpleCheckBoxTexture(frameDefinition, "NormalTexture", decorateFileNames),
						simpleCheckBoxTexture(frameDefinition, "PushedTexture", decorateFileNames),
						simpleCheckBoxTexture(frameDefinition, "CheckedTexture", decorateFileNames));
				inflatedFrame = checkBoxFrame;
			}
			else if ("SIMPLEBUTTON".equals(frameDefinition.getFrameType())) {
				// ButtonText & ControlBackdrop
				final SimpleButtonFrame simpleButtonFrame = new SimpleButtonFrame(frameDefinition.getName(), parent);
				// TODO: we should not need to put ourselves in this map 2x, but we do
				// since there are nested inflate calls happening before the general case
				// mapping
				registerName(frameDefinition.getName(), simpleButtonFrame);
				final StringPairFrameDefinitionField normalTextDefinition = frameDefinition.getStringPair("NormalText");
				final StringPairFrameDefinitionField disabledTextDefinition = frameDefinition
						.getStringPair("DisabledText");
				final StringPairFrameDefinitionField highlightTextDefinition = frameDefinition
						.getStringPair("HighlightText");
				final String normalTextureDefinition = frameDefinition.getString("NormalTexture");
				final String pushedTextureDefinition = frameDefinition.getString("PushedTexture");
				final String disabledTextureDefinition = frameDefinition.getString("DisabledTexture");
				final String useHighlightDefinition = frameDefinition.getString("UseHighlight");

				final boolean decorateFileNamesOnThisFrame = frameDefinition.has("DecorateFileNames")
						|| inDecorateFileNames;
				final UIFrame normalText = inflateButtonText(normalTextDefinition, simpleButtonFrame, frameDefinition,
						decorateFileNamesOnThisFrame);
				final UIFrame disabledText = inflateButtonText(disabledTextDefinition, simpleButtonFrame, frameDefinition,
						decorateFileNamesOnThisFrame);
				final UIFrame highlightText = inflateButtonText(highlightTextDefinition, simpleButtonFrame,
						frameDefinition, decorateFileNamesOnThisFrame);
				final UIFrame normalTexture = inflateButtonPart(normalTextureDefinition, simpleButtonFrame,
						frameDefinition, decorateFileNamesOnThisFrame);
				final UIFrame pushedTexture = inflateButtonPart(pushedTextureDefinition, simpleButtonFrame,
						frameDefinition, decorateFileNamesOnThisFrame);
				final UIFrame disabledTexture = inflateButtonPart(disabledTextureDefinition, simpleButtonFrame,
						frameDefinition, decorateFileNamesOnThisFrame);
				final UIFrame useHighlight = inflateButtonPart(useHighlightDefinition, simpleButtonFrame, frameDefinition,
						decorateFileNamesOnThisFrame);
				simpleButtonFrame.setButtonText(buttonLabel(normalText));
				simpleButtonFrame.setDisabledText(buttonLabel(disabledText));
				simpleButtonFrame.setHighlightText(buttonLabel(highlightText));
				simpleButtonFrame.setControlBackdrop(normalTexture);
				simpleButtonFrame.setControlDisabledBackdrop(disabledTexture);
				simpleButtonFrame.setControlMouseOverHighlight(useHighlight);
				simpleButtonFrame.setControlPushedBackdrop(pushedTexture);

				final Vector2Definition pushedTextOffset = frameDefinition.getVector2("ButtonPushedTextOffset");
				if ((pushedTextOffset != null) && (normalTextDefinition != null) && (highlightTextDefinition != null)) {
					final UIFrame pushedNormalText = inflate(this.templates.getFrame(normalTextDefinition.getFirst()),
							simpleButtonFrame, frameDefinition, decorateFileNamesOnThisFrame);
					setDecoratedText((StringFrame) pushedNormalText, normalTextDefinition.getSecond());
					final UIFrame pushedHighlightText = inflate(
							this.templates.getFrame(highlightTextDefinition.getFirst()), simpleButtonFrame,
							frameDefinition, decorateFileNamesOnThisFrame);
					setDecoratedText((StringFrame) pushedHighlightText, highlightTextDefinition.getSecond());
					pushedNormalText.addSetPoint(new SetPoint(FramePoint.TOPLEFT, simpleButtonFrame, FramePoint.TOPLEFT,
							GameUI.convertX(viewport2, pushedTextOffset.getX()),
							GameUI.convertY(viewport2, pushedTextOffset.getY())));
					pushedNormalText.addSetPoint(new SetPoint(FramePoint.BOTTOMRIGHT, simpleButtonFrame,
							FramePoint.BOTTOMRIGHT, GameUI.convertX(viewport2, pushedTextOffset.getX()),
							GameUI.convertY(viewport2, pushedTextOffset.getY())));
					pushedHighlightText.addSetPoint(new SetPoint(FramePoint.TOPLEFT, simpleButtonFrame,
							FramePoint.TOPLEFT, GameUI.convertX(viewport2, pushedTextOffset.getX()),
							GameUI.convertY(viewport2, pushedTextOffset.getY())));
					pushedHighlightText.addSetPoint(new SetPoint(FramePoint.BOTTOMRIGHT, simpleButtonFrame,
							FramePoint.BOTTOMRIGHT, GameUI.convertX(viewport2, pushedTextOffset.getX()),
							GameUI.convertY(viewport2, pushedTextOffset.getY())));
					simpleButtonFrame.setPushedText(buttonLabel(pushedNormalText));
					simpleButtonFrame.setPushedHighlightText(buttonLabel(pushedHighlightText));
				}
				else {
					simpleButtonFrame.setPushedText(normalText);
					simpleButtonFrame.setPushedHighlightText(highlightText);
				}

				inflatedFrame = simpleButtonFrame;
			}
			else if ("GLUEBUTTON".equals(frameDefinition.getFrameType())) {
				// ButtonText & ControlBackdrop
				final GlueButtonFrame glueButtonFrame = new GlueButtonFrame(frameDefinition.getName(), parent);
				// TODO: we should not need to put ourselves in this map 2x, but we do
				// since there are nested inflate calls happening before the general case
				// mapping
				registerName(frameDefinition.getName(), glueButtonFrame);
				final String controlBackdropKey = frameDefinition.getString("ControlBackdrop");
				final String controlPushedBackdropKey = frameDefinition.getString("ControlPushedBackdrop");
				final String controlDisabledBackdropKey = frameDefinition.getString("ControlDisabledBackdrop");
				final String controlMouseOverHighlightKey = frameDefinition.getString("ControlMouseOverHighlight");
				final String controlDisabledPushedBackdropKey = frameDefinition
						.getString("ControlDisabledPushedBackdrop");
				for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
					if (childDefinition.getName().equals(controlBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlBackdrop(inflatedChild);
					}
					else if (childDefinition.getName().equals(controlPushedBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlPushedBackdrop(inflatedChild);
					}
					else if (childDefinition.getName().equals(controlDisabledBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlDisabledBackdrop(inflatedChild);
					}
					else if (childDefinition.getName().equals(controlMouseOverHighlightKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlMouseOverHighlight(inflatedChild);
					}
					else if (childDefinition.getName().equals(controlDisabledPushedBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlDisabledPushedBackdrop(inflatedChild);
					}
				}
				final EnumSet<ControlStyle> controlStyle = ControlStyle
						.parseControlStyle(frameDefinition.getString("ControlStyle"));
				if (controlStyle.contains(ControlStyle.AUTOTRACK)
						&& controlStyle.contains(ControlStyle.HIGHLIGHTONMOUSEOVER)) {
					glueButtonFrame.setHighlightOnMouseOver(true);
				}
				inflatedFrame = glueButtonFrame;
			}
			else if ("BUTTON".equals(frameDefinition.getFrameType())) {
				// ButtonText & ControlBackdrop
				final GlueButtonFrame glueButtonFrame = new GlueButtonFrame(frameDefinition.getName(), parent);
				// TODO: we should not need to put ourselves in this map 2x, but we do
				// since there are nested inflate calls happening before the general case
				// mapping
				registerName(frameDefinition.getName(), glueButtonFrame);
				final String controlBackdropKey = frameDefinition.getString("ControlBackdrop");
				final String controlPushedBackdropKey = frameDefinition.getString("ControlPushedBackdrop");
				final String controlDisabledBackdropKey = frameDefinition.getString("ControlDisabledBackdrop");
				final String controlMouseOverHighlightKey = frameDefinition.getString("ControlMouseOverHighlight");
				for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
					if (childDefinition.getName().equals(controlBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlBackdrop(inflatedChild);
					}
					else if (childDefinition.getName().equals(controlPushedBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlPushedBackdrop(inflatedChild);
					}
					else if (childDefinition.getName().equals(controlDisabledBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlDisabledBackdrop(inflatedChild);
					}
					else if (childDefinition.getName().equals(controlMouseOverHighlightKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlMouseOverHighlight(inflatedChild);
					}
				}
				inflatedFrame = glueButtonFrame;
			}
			else if ("CHECKBOX".equals(frameDefinition.getFrameType())
					|| "GLUECHECKBOX".equals(frameDefinition.getFrameType())) {
				// ButtonText & ControlBackdrop
				final CheckBoxFrame glueButtonFrame = new CheckBoxFrame(frameDefinition.getName(), parent);
				// TODO: we should not need to put ourselves in this map 2x, but we do
				// since there are nested inflate calls happening before the general case
				// mapping
				registerName(frameDefinition.getName(), glueButtonFrame);
				final String controlBackdropKey = frameDefinition.getString("ControlBackdrop");
				final String controlPushedBackdropKey = frameDefinition.getString("ControlPushedBackdrop");
				final String controlDisabledBackdropKey = frameDefinition.getString("ControlDisabledBackdrop");
				final String checkBoxCheckHighlightKey = frameDefinition.getString("CheckBoxCheckHighlight");
				final String checkBoxDisabledCheckHighlightKey = frameDefinition
						.getString("CheckBoxDisabledCheckHighlight");
				for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
					if (childDefinition.getName().equals(controlBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlBackdrop(inflatedChild);
					}
					else if (childDefinition.getName().equals(controlPushedBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlPushedBackdrop(inflatedChild);
					}
					else if (childDefinition.getName().equals(controlDisabledBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlDisabledBackdrop(inflatedChild);
					}
					else if (childDefinition.getName().equals(checkBoxCheckHighlightKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setCheckBoxCheckHighlight(inflatedChild);
					}
					else if (childDefinition.getName().equals(checkBoxDisabledCheckHighlightKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setCheckBoxDisabledCheckHighlight(inflatedChild);
					}
				}
				inflatedFrame = glueButtonFrame;
			}
			else if ("TEXTBUTTON".equals(frameDefinition.getFrameType())) {
				// ButtonText & ControlBackdrop
				final TextButtonFrame glueButtonFrame = new TextButtonFrame(frameDefinition.getName(), parent);
				// TODO: we should not need to put ourselves in this map 2x, but we do
				// since there are nested inflate calls happening before the general case
				// mapping
				registerName(frameDefinition.getName(), glueButtonFrame);
				final String controlBackdropKey = frameDefinition.getString("ControlBackdrop");
				final String controlPushedBackdropKey = frameDefinition.getString("ControlPushedBackdrop");
				final String controlDisabledBackdropKey = frameDefinition.getString("ControlDisabledBackdrop");
				final String controlMouseOverHighlightKey = frameDefinition.getString("ControlMouseOverHighlight");
				final String buttonTextKey = frameDefinition.getString("ButtonText");
				final Vector2Definition pushedTextOffset = frameDefinition.getVector2("ButtonPushedTextOffset");
				if (pushedTextOffset != null) {
					glueButtonFrame.setButtonPushedTextOffsetX(pushedTextOffset.getX());
					glueButtonFrame.setButtonPushedTextOffsetY(pushedTextOffset.getY());
				}
				for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
					if (childDefinition.getName().equals(controlBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlBackdrop(inflatedChild);
					}
					else if (childDefinition.getName().equals(controlPushedBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlPushedBackdrop(inflatedChild);
					}
					else if (childDefinition.getName().equals(controlDisabledBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlDisabledBackdrop(inflatedChild);
					}
					else if (childDefinition.getName().equals(controlMouseOverHighlightKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setControlMouseOverHighlight(inflatedChild);
					}
					else if (childDefinition.getName().equals(buttonTextKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, glueButtonFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						glueButtonFrame.setButtonText(buttonLabel(inflatedChild));
					}
				}
				final String controlStyleString = frameDefinition.getString("ControlStyle");
				if (controlStyleString != null) {
					final EnumSet<ControlStyle> controlStyle = ControlStyle.parseControlStyle(controlStyleString);
					if (controlStyle.contains(ControlStyle.AUTOTRACK)
							&& controlStyle.contains(ControlStyle.HIGHLIGHTONMOUSEOVER)) {
						glueButtonFrame.setHighlightOnMouseOver(true);
					}
				}
				inflatedFrame = glueButtonFrame;
			}
			else if ("EDITBOX".equals(frameDefinition.getFrameType())) {
				final Float editBorder = frameDefinition.getFloat("EditBorderSize");
				final float editBorderSize = editBorder == null ? 0 : convertX(viewport2, editBorder);
				final Vector4Definition editCursorColorDefinition = frameDefinition.getVector4("EditCursorColor");
				Color editCursorColor;
				if (editCursorColorDefinition == null) {
					editCursorColor = Color.WHITE;
				}
				else {
					editCursorColor = new Color(editCursorColorDefinition.getX(), editCursorColorDefinition.getY(),
							editCursorColorDefinition.getZ(), editCursorColorDefinition.getW());
				}
				final EditBoxFrame editBoxFrame = new EditBoxFrame(frameDefinition.getName(), parent, editBorderSize,
						editCursorColor);
				// TODO: we should not need to put ourselves in this map 2x, but we do
				// since there are nested inflate calls happening before the general case
				// mapping
				registerName(frameDefinition.getName(), editBoxFrame);
				final String controlBackdropKey = frameDefinition.getString("ControlBackdrop");
				final String editTextFrameKey = frameDefinition.getString("EditTextFrame");
				for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
					if (childDefinition.getName().equals(controlBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, editBoxFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						editBoxFrame.setControlBackdrop(inflatedChild);
					}
					else if (childDefinition.getName().equals(editTextFrameKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, editBoxFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						final StringFrame editTextFrame = (StringFrame) inflatedChild;
						inflatedChild.setSetAllPoints(true, editBorderSize);
						editBoxFrame.setEditTextFrame(editTextFrame);
						setText(editTextFrame, "");
					}
				}
				if (!editBoxFrame.hasEditTextFrame()) {
					// A text box made from the game's own template has no text child of its own: the game
					// draws the typed text itself, in the font of its other text boxes.
					final FrameDefinition textTemplate = this.templates.getFrame("BattleNetEditBoxTextTemplate");
					if (textTemplate != null) {
						final FrameDefinition textDefinition = new FrameDefinition(FrameClass.Frame, "TEXT",
								frameDefinition.getName() + "Text");
						textDefinition.inheritFrom(textTemplate, false);
						final UIFrame inflatedChild = inflate(textDefinition, editBoxFrame, frameDefinition,
								inDecorateFileNames || textTemplate.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true, editBorderSize);
						editBoxFrame.setEditTextFrame((StringFrame) inflatedChild);
						setText((StringFrame) inflatedChild, "");
					}
				}
				inflatedFrame = editBoxFrame;
			}
			else if ("SLASHCHATBOX".equals(frameDefinition.getFrameType())) {
				final Float editBorder = frameDefinition.getFloat("EditBorderSize");
				final float editBorderSize = editBorder == null ? 0 : convertX(viewport2, editBorder);
				final Vector4Definition editCursorColorDefinition = frameDefinition.getVector4("EditCursorColor");
				Color editCursorColor;
				if (editCursorColorDefinition == null) {
					editCursorColor = Color.WHITE;
				}
				else {
					editCursorColor = new Color(editCursorColorDefinition.getX(), editCursorColorDefinition.getY(),
							editCursorColorDefinition.getZ(), editCursorColorDefinition.getW());
				}
				final EditBoxFrame editBoxFrame = new EditBoxFrame(frameDefinition.getName(), parent, editBorderSize,
						editCursorColor);
				// TODO: we should not need to put ourselves in this map 2x, but we do
				// since there are nested inflate calls happening before the general case
				// mapping
				registerName(frameDefinition.getName(), editBoxFrame);
				final String controlBackdropKey = frameDefinition.getString("ControlBackdrop");
				for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
					if (childDefinition.getName().equals(controlBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, editBoxFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						editBoxFrame.setControlBackdrop(inflatedChild);
					}
				}

				// TODO this is probably the only case where the inflate() call is hardcoding a
				// template by name, in the future probably this should not hardcode by name
				final FrameDefinition battleNetEditBoxTextTemplate = this.templates
						.getFrame("BattleNetEditBoxTextTemplate");
				final UIFrame inflatedChild = inflate(battleNetEditBoxTextTemplate, editBoxFrame, frameDefinition,
						inDecorateFileNames || battleNetEditBoxTextTemplate.has("DecorateFileNames"));
				final StringFrame editTextFrame = (StringFrame) inflatedChild;
				inflatedChild.setSetAllPoints(true, editBorderSize);
				editBoxFrame.setEditTextFrame(editTextFrame);
				setText(editTextFrame, "");

				inflatedFrame = editBoxFrame;
			}
			else if ("CONTROL".equals(frameDefinition.getFrameType())) {
				final ControlFrame controlFrame = new ControlFrame(frameDefinition.getName(), parent);
				// TODO: we should not need to put ourselves in this map 2x, but we do
				// since there are nested inflate calls happening before the general case
				// mapping
				registerName(frameDefinition.getName(), controlFrame);
				final String controlBackdropKey = frameDefinition.getString("ControlBackdrop");
				for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
					if (childDefinition.getName().equals(controlBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, controlFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						controlFrame.setControlBackdrop(inflatedChild);
					}
				}
				inflatedFrame = controlFrame;
			}
			else if ("LISTBOX".equals(frameDefinition.getFrameType())) {
				// TODO advanced components here
				final ListBoxFrame controlFrame = new ListBoxFrame(frameDefinition.getName(), parent, viewport2,
						this.dataSource);
				// TODO: we should not need to put ourselves in this map 2x, but we do
				// since there are nested inflate calls happening before the general case
				// mapping
				registerName(frameDefinition.getName(), controlFrame);
				final String controlBackdropKey = frameDefinition.getString("ControlBackdrop");
				final String listBoxScrollBarKey = frameDefinition.getString("ListBoxScrollBar");
				final Float listBoxBorder = frameDefinition.getFloat("ListBoxBorder");
				if (listBoxBorder != null) {
					controlFrame.setListBoxBorder(convertX(viewport2, listBoxBorder));
				}
				for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
					if (childDefinition.getName().equals(controlBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, controlFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						controlFrame.setControlBackdrop(inflatedChild);
					}
					else if (childDefinition.getName().equals(listBoxScrollBarKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, controlFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						controlFrame.setScrollBarFrame((ScrollBarFrame) inflatedChild);
					}
				}
				if (controlFrame.getScrollBarFrame() == null) {
					// TODO this is probably not how this should work
					for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
						if (childDefinition.getFrameType().equals("SCROLLBAR")) {
							final UIFrame inflatedChild = inflate(childDefinition, controlFrame, frameDefinition,
									inDecorateFileNames || childDefinition.has("DecorateFileNames"));
							controlFrame.setScrollBarFrame((ScrollBarFrame) inflatedChild);
						}
					}
				}
				inflatedFrame = controlFrame;
			}
			else if ("TEXTAREA".equals(frameDefinition.getFrameType())) {
				// TODO advanced components here
				final TextAreaFrame controlFrame = new TextAreaFrame(frameDefinition.getName(), parent, viewport2);
				// TODO: we should not need to put ourselves in this map 2x, but we do
				// since there are nested inflate calls happening before the general case
				// mapping
				registerName(frameDefinition.getName(), controlFrame);
				final String controlBackdropKey = frameDefinition.getString("ControlBackdrop");
				final String listBoxScrollBarKey = frameDefinition.getString("TextAreaScrollBar");
				final Float textAreaLineHeight = frameDefinition.getFloat("TextAreaLineHeight");
				if (textAreaLineHeight != null) {
					controlFrame.setLineHeight(convertY(viewport2, textAreaLineHeight));
				}
				final Float textAreaLineGap = frameDefinition.getFloat("TextAreaLineGap");
				if (textAreaLineGap != null) {
					controlFrame.setLineGap(convertY(viewport2, textAreaLineGap));
				}
				final Float textAreaInset = frameDefinition.getFloat("TextAreaInset");
				if (textAreaInset != null) {
					controlFrame.setInset(convertY(viewport2, textAreaInset));
				}
				final Float textAreaMaxLines = frameDefinition.getFloat("TextAreaMaxLines");
				if (textAreaMaxLines != null) {
					controlFrame.setMaxLines(textAreaMaxLines.intValue());
				}

				FontDefinition font = frameDefinition.getFont("FrameFont");
				if ((font == null) && (parentDefinitionIfAvailable != null)) {
					font = parentDefinitionIfAvailable.getFont("FrameFont");
				}
				this.fontParam.size = fontPixelSize(viewport2,
						(font == null ? (textAreaLineHeight == null ? 0.06f : textAreaLineHeight)
								: font.getFontSize()));
				if (this.fontParam.size == 0) {
					this.fontParam.size = 24;
				}
				frameFont = this.dynamicFontGeneratorHolder
						.getFontGenerator(font == null ? "MasterFont" : font.getFontName())
						.generateFont(this.fontParam);
				controlFrame.setFrameFont(frameFont);
				for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
					if (childDefinition.getName().equals(controlBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, controlFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						controlFrame.setControlBackdrop(inflatedChild);
					}
					else if (childDefinition.getName().equals(listBoxScrollBarKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, controlFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						controlFrame.setScrollBarFrame((ScrollBarFrame) inflatedChild);
					}
				}
				if (controlFrame.getScrollBarFrame() == null) {
					// TODO this is probably not how this should work
					for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
						if (childDefinition.getFrameType().equals("SCROLLBAR")) {
							final UIFrame inflatedChild = inflate(childDefinition, controlFrame, frameDefinition,
									inDecorateFileNames || childDefinition.has("DecorateFileNames"));
							controlFrame.setScrollBarFrame((ScrollBarFrame) inflatedChild);
						}
					}
				}
				inflatedFrame = controlFrame;
			}
			else if ("MENU".equals(frameDefinition.getFrameType())) {
				// TODO advanced components here
				final MenuFrame controlFrame = new MenuFrame(frameDefinition.getName(), parent);
				// TODO: we should not need to put ourselves in this map 2x, but we do
				// since there are nested inflate calls happening before the general case
				// mapping
				registerName(frameDefinition.getName(), controlFrame);
				final String controlBackdropKey = frameDefinition.getString("ControlBackdrop");
				for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
					if (childDefinition.getName().equals(controlBackdropKey)) {
						final UIFrame inflatedChild = inflate(childDefinition, controlFrame, frameDefinition,
								inDecorateFileNames || childDefinition.has("DecorateFileNames"));
						inflatedChild.setSetAllPoints(true);
						controlFrame.setControlBackdrop(inflatedChild);
					}
				}
				final List<FrameDefinitionField> fields = frameDefinition.getFields("MenuItem");
				FontDefinition font = frameDefinition.getFont("FrameFont");
				if ((font == null) && (parentDefinitionIfAvailable != null)) {
					font = parentDefinitionIfAvailable.getFont("FrameFont");
				}
				final Float height = frameDefinition.getFloat("Height");
				this.fontParam.size = fontPixelSize(viewport2,
						(font == null ? (height == null ? 0.06f : height) : font.getFontSize()));
				if (this.fontParam.size == 0) {
					this.fontParam.size = 24;
				}
				frameFont = this.dynamicFontGeneratorHolder
						.getFontGenerator(font == null ? "MasterFont" : font.getFontName()).generateFont(this.fontParam);
				controlFrame.setFrameFont(frameFont);

				Color fontHighlightColor;
				final Vector4Definition fontHighlightColorDefinition = frameDefinition
						.getVector4("MenuTextHighlightColor");
				if (fontHighlightColorDefinition == null) {
					fontHighlightColor = null;
				}
				else {
					fontHighlightColor = new Color(fontHighlightColorDefinition.getX(),
							fontHighlightColorDefinition.getY(), fontHighlightColorDefinition.getZ(),
							fontHighlightColorDefinition.getW());
				}

				Color fontDisabledColor;
				// TODO the key "MenuTextDisabledColor" was not observed in any sample; I made
				// it up to fulfill the argument to my function call
				final Vector4Definition fontDisabledColorDefinition = frameDefinition
						.getVector4("MenuTextDisabledColor");
				if (fontDisabledColorDefinition == null) {
					fontDisabledColor = null;
				}
				else {
					fontDisabledColor = new Color(fontDisabledColorDefinition.getX(),
							fontDisabledColorDefinition.getY(), fontDisabledColorDefinition.getZ(),
							fontDisabledColorDefinition.getW());
				}

				controlFrame.setFontHighlightColor(fontHighlightColor);
				controlFrame.setFontDisabledColor(fontDisabledColor);

				final Float menuItemHeight = frameDefinition.getFloat("MenuItemHeight");
				if (menuItemHeight != null) {
					controlFrame.setItemHeight(convertY(viewport2, menuItemHeight.floatValue()));
				}
				final Float menuBorder = frameDefinition.getFloat("MenuBorder");
				if (menuBorder != null) {
					controlFrame.setBorder(convertY(viewport2, menuBorder));
				}

				if (fields != null) {
					final List<MenuItem> menuItems = new ArrayList<>();
					for (final FrameDefinitionField field : fields) {
						final MenuItem menuItem = field.visit(GetMenuItemFieldVisitor.INSTANCE);
						menuItems.add(new MenuItem(getTemplates().getDecoratedString(menuItem.getText()),
								menuItem.getNumericValue()));
					}
					controlFrame.setItems(viewport2, menuItems);
				}
				inflatedFrame = controlFrame;
			}
			else if ("HIGHLIGHT".equals(frameDefinition.getFrameType())) {
				final String highlightType = frameDefinition.getString("HighlightType");
				if ((highlightType == null) || "SHADE".equals(highlightType)) {
					// Only marks lobby and loading "ready" states, which single player never shows. A script makes one by
					// its type alone, which names nothing to draw.
					return new SimpleFrame(frameDefinition.getName(), parent);
				}
				if (!"FILETEXTURE".equals(highlightType)) {
					throw new IllegalStateException(
							"Our engine does not know how to handle a non-FILETEXTURE highlight");
				}
				final String highlightAlphaFile = frameDefinition.getString("HighlightAlphaFile");
				final String highlightAlphaMode = frameDefinition.getString("HighlightAlphaMode");
				final FilterModeTextureFrame textureFrame = new FilterModeTextureFrame(frameDefinition.getName(),
						parent, inDecorateFileNames || frameDefinition.has("DecorateFileNames"), null);
				textureFrame.setTexture(highlightAlphaFile, this);
				if ("ADD".equals(highlightAlphaMode)) {
					textureFrame.setFilterMode(FilterMode.ADDALPHA);
				}
				else if ("BLEND".equals(highlightAlphaMode)) {
					textureFrame.setFilterMode(FilterMode.BLEND);
				}
				if (frameDefinition.getInnerFrames().isEmpty()) {
					return textureFrame;
				}
				// Frames inside a highlight (a script swaps the hover picture of a button through one) are drawn with it.
				final SimpleFrame highlightFrame = new SimpleFrame(frameDefinition.getName(), parent);
				registerName(frameDefinition.getName(), highlightFrame);
				textureFrame.setSetAllPoints(true);
				highlightFrame.add(textureFrame);
				for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
					highlightFrame.add(inflate(childDefinition, highlightFrame, frameDefinition,
							inDecorateFileNames || childDefinition.has("DecorateFileNames")));
				}
				return highlightFrame;
			}
			else if ("BACKDROP".equals(frameDefinition.getFrameType())) {
				final boolean tileBackground = frameDefinition.has("BackdropTileBackground");
				final boolean mirrored = frameDefinition.has("BackdropMirrored");
				String backgroundString = frameDefinition.getString("BackdropBackground");
				String cornerFlagsString = frameDefinition.getString("BackdropCornerFlags");
				if (cornerFlagsString == null) {
					cornerFlagsString = "";
				}
				final EnumSet<BackdropCornerFlags> cornerFlags = BackdropCornerFlags
						.parseCornerFlags(cornerFlagsString);
				final Float cornerSizeNullable = frameDefinition.getFloat("BackdropCornerSize");
				final float cornerSize = GameUI.convertX(viewport2,
						cornerSizeNullable == null ? 0.0f : cornerSizeNullable);
				final Float backgroundSizeNullable = frameDefinition.getFloat("BackdropBackgroundSize");
				final float backgroundSize = GameUI.convertX(viewport2,
						backgroundSizeNullable == null ? 0.0f : backgroundSizeNullable);
				// FDF order is left, top, bottom, right; the frame takes left, bottom, right, top
				Vector4Definition backgroundInsets = frameDefinition.getVector4("BackdropBackgroundInsets");
				if (backgroundInsets != null) {
					backgroundInsets = new Vector4Definition(GameUI.convertX(viewport2, backgroundInsets.getX()),
							GameUI.convertY(viewport2, backgroundInsets.getZ()),
							GameUI.convertX(viewport2, backgroundInsets.getW()),
							GameUI.convertY(viewport2, backgroundInsets.getY()));
				}
				else {
					backgroundInsets = new Vector4Definition(0, 0, 0, 0);
				}
				final boolean decorateFileNames = frameDefinition.has("DecorateFileNames") || inDecorateFileNames;
				String edgeFileString = frameDefinition.getString("BackdropEdgeFile");
				if (DEBUG_LOG) {
					Log.info(frameDefinition.getName() + " wants edge file: " + edgeFileString);
				}
				if (decorateFileNames && (edgeFileString != null)) {
					edgeFileString = trySkinField(edgeFileString);
				}
				if (decorateFileNames && (backgroundString != null)) {
					backgroundString = trySkinField(backgroundString);
				}
				final Texture background = backgroundString == null ? null : loadTexture(backgroundString);
				final Texture edgeFile = edgeFileString == null ? null : loadTexture(edgeFileString);
				if (DEBUG_LOG) {
					Log.info(frameDefinition.getName() + " got edge file: " + edgeFile);
				}

				final BackdropFrame backdropFrame = new BackdropFrame(frameDefinition.getName(), parent,
						decorateFileNames, tileBackground, background, cornerFlags, cornerSize, backgroundSize,
						backgroundInsets, edgeFile, mirrored);
				registerName(frameDefinition.getName(), backdropFrame);
				for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
					backdropFrame.add(inflate(childDefinition, backdropFrame, frameDefinition, decorateFileNames));
				}
				inflatedFrame = backdropFrame;
			}
			break;
		case Layer:
			final SimpleFrame simpleFrame = new SimpleFrame(frameDefinition.getName(), parent);
			simpleFrame.setSetAllPoints(true);
			registerName(frameDefinition.getName(), simpleFrame);
			for (final FrameDefinition childDefinition : frameDefinition.getInnerFrames()) {
				final UIFrame inflatedChild = inflate(childDefinition, simpleFrame, frameDefinition,
						inDecorateFileNames || childDefinition.has("DecorateFileNames"));
				// A picture that gives no size or points covers its frame, as a status bar's border expects.
				if ((childDefinition.getFrameClass() == FrameClass.Texture) && isUnplaced(childDefinition)) {
					inflatedChild.setSetAllPoints(true);
				}
				simpleFrame.add(inflatedChild);
			}
			inflatedFrame = simpleFrame;
			break;
		case String:
			final Float textLength = frameDefinition.getFloat("TextLength");
			TextJustify justifyH = frameDefinition.getTextJustify("FontJustificationH");
			if (justifyH == null) {
				justifyH = TextJustify.CENTER;
			}
			TextJustify justifyV = frameDefinition.getTextJustify("FontJustificationV");
			if (justifyV == null) {
				justifyV = TextJustify.MIDDLE;
			}

			Color fontColor;
			final Vector4Definition fontColorDefinition = frameDefinition.getVector4("FontColor");
			if (fontColorDefinition == null) {
				fontColor = Color.WHITE;
			}
			else {
				fontColor = new Color(fontColorDefinition.getX(), fontColorDefinition.getY(),
						fontColorDefinition.getZ(), fontColorDefinition.getW());
			}
			final FontDefinition font = frameDefinition.getFont("Font");
			this.fontParam.size = fontPixelSize(viewport2, font.getFontSize());
			if (this.fontParam.size == 0) {
				this.fontParam.size = 24;
			}
			frameFont = this.dynamicFontGeneratorHolder.getFontGenerator(font.getFontName())
					.generateFont(this.fontParam);
			String textString = frameDefinition.getName();
			String text = frameDefinition.getString("Text");
			if (text != null) {
				final String decoratedString = this.templates.getDecoratedString(text);
				if (decoratedString != text) {
					text = decoratedString;
				}
				textString = text;
			}
			final StringFrame stringFrame = new StringFrame(frameDefinition.getName(), parent, fontColor, justifyH,
					justifyV, frameFont, textString, null, null);
			inflatedFrame = stringFrame;
			break;
		case Texture:
			final String file = frameDefinition.getString("File");
			final boolean decorateFileNames = frameDefinition.has("DecorateFileNames") || inDecorateFileNames;
			final Vector4Definition texCoord = frameDefinition.getVector4("TexCoord");
			TextureFrame textureFrame;
			final String alphaMode = frameDefinition.getString("AlphaMode");
			if ((alphaMode != null) && alphaMode.equals("ADD")) {
				final FilterModeTextureFrame filterModeTextureFrame = new FilterModeTextureFrame(
						frameDefinition.getName(), parent, decorateFileNames, texCoord);
				filterModeTextureFrame.setFilterMode(FilterMode.ADDALPHA);
				textureFrame = filterModeTextureFrame;
			}
			else {
				textureFrame = new TextureFrame(frameDefinition.getName(), parent, decorateFileNames, texCoord);
			}
			textureFrame.setTexture(file, this);
			inflatedFrame = textureFrame;
			break;
		default:
			break;
		}
		if (inflatedFrame != null) {
			if (frameDefinition.has("SetAllPoints")) {
				inflatedFrame.setSetAllPoints(true);
			}
			if ((inflatedFrame instanceof FocusableFrame) && (frameDefinition.get("TabFocusNext") != null)) {
				this.focusableFrames.add((FocusableFrame) inflatedFrame);
			}
			Float width = frameDefinition.getFloat("Width");
			if (width != null) {
				inflatedFrame.setWidth(convertX(viewport2, width));
			}
			else {
				width = frameDefinition.getFloat("TextLength");
				if (width != null) {
					if (frameFont != null) {
						inflatedFrame.setWidth(convertX(viewport2, width * frameFont.getSpaceXadvance()));
					}
				}
			}
			final Float height = frameDefinition.getFloat("Height");
			if (height != null) {
				inflatedFrame.setHeight(convertY(viewport2, height));
			}
			for (final AnchorDefinition anchor : frameDefinition.getAnchors()) {
				inflatedFrame.addAnchor(new AnchorDefinition(anchor.getMyPoint(),
						convertX(this.viewport, anchor.getX()), convertY(this.viewport, anchor.getY())));
			}
			for (final SetPointDefinition setPointDefinition : frameDefinition.getSetPoints()) {
				final UIFrame otherFrameByName = getFrameByName(setPointDefinition.getOther(),
						this.createContext);
				if (otherFrameByName == null) {
					Log.error("Failing to pin " + frameDefinition.getName() + " to "
							+ setPointDefinition.getOther() + " because it was null!");
					if (PIN_FAIL_IS_FATAL) {
						throw new IllegalStateException("Failing to pin " + frameDefinition.getName() + " to "
								+ setPointDefinition.getOther() + " because it was null!");
					}
				}
				else {
					inflatedFrame.addSetPoint(new SetPoint(setPointDefinition.getMyPoint(), otherFrameByName,
							setPointDefinition.getOtherPoint(), convertX(this.viewport, setPointDefinition.getX()),
							convertY(this.viewport, setPointDefinition.getY())));
				}
			}
			registerName(frameDefinition.getName(), inflatedFrame);
		}
		else {
			// TODO in production throw some kind of exception here
		}
		checkInternalMappingSize();
		return inflatedFrame;
	}

	public void setSpriteFrameModel(final SpriteFrame2 spriteFrame, final String backgroundArt) {
		final MdxModel model = War3MapViewer.loadModelMdx(this.modelViewer.dataSource, this.modelViewer, backgroundArt,
				this.modelViewer.mapPathSolver, this.modelViewer.solverParams);
		spriteFrame.setModel(model);
	}

	public void setSpriteFrameModel(final SpriteFrame spriteFrame, final String backgroundArt) {
		final MdxModel model = War3MapViewer.loadModelMdx(this.modelViewer.dataSource, this.modelViewer, backgroundArt,
				this.modelViewer.mapPathSolver, this.modelViewer.solverParams);
		spriteFrame.setModel(model);
	}

	/** For the engine's own interface, which adds a frame made under another owner where it belongs itself. */
	public UIFrame createFrameByType(final String typeName, final String name, final UIFrame owner,
			final String inherits, final int createContext) {
		return inflateByType(typeName, name, owner, inherits, createContext, Attach.ROOT);
	}

	/** For a map's script, whose frames are drawn with the owner it names. */
	public UIFrame createScriptFrameByType(final String typeName, final String name, final UIFrame owner,
			final String inherits, final int createContext) {
		return inflateByType(typeName, name, owner, inherits, createContext, Attach.OWNER);
	}

	/**
	 * A frame its owner draws, lays out and hit-tests itself, as a list box does its rows: it is not added to the
	 * interface, where it would be drawn a second time without the owner's fading and scale, and where a list rebuilding
	 * its rows during a hit test would change the child list being walked.
	 */
	public UIFrame createOwnedFrameByType(final String typeName, final String name, final UIFrame owner,
			final String inherits, final int createContext) {
		return inflateByType(typeName, name, owner, inherits, createContext, Attach.NONE);
	}

	private UIFrame inflateByType(final String typeName, final String name, final UIFrame owner,
			final String inherits, final int createContext, final Attach attach) {
		// The template to copy is the one the script names in "inherits"; a frame without one takes the fields of a
		// template of its own name.
		final boolean withChildren = "WITHCHILDREN".equals(inherits);
		final boolean namesTemplate = (inherits != null) && !inherits.isEmpty() && !withChildren;
		final FrameDefinition baseTemplateDef = this.templates.getFrame(namesTemplate ? inherits : name);
		final FrameDefinition frameDefinition = new FrameDefinition(FrameClass.Frame, typeName, name);
		if (baseTemplateDef != null) {
			frameDefinition.inheritFrom(baseTemplateDef, withChildren || namesTemplate);
		}
		this.createContext = createContext;
		try {
			final UIFrame inflatedFrame = inflate(frameDefinition, owner, null,
					frameDefinition.has("DecorateFileNames"));
			attach(inflatedFrame, owner, attach);
			return inflatedFrame;
		}
		finally {
			this.createContext = 0;
		}
	}

	/** The frame of the name made in the create context, else the latest of the name. */
	public UIFrame getFrameByName(final String name, final int createContext) {
		final Map<Integer, UIFrame> byContext = this.namedByContext.get(name);
		final UIFrame frame = byContext == null ? null : byContext.get(createContext);
		return frame != null ? frame : this.nameToFrame.get(name);
	}

	/** What a script asks for: a name made in another context is a different frame, and none is not a frame. */
	public UIFrame getFrameByNameInContext(final String name, final int createContext) {
		final Map<Integer, UIFrame> byContext = this.namedByContext.get(name);
		return byContext == null ? this.nameToFrame.get(name) : byContext.get(createContext);
	}

	private void registerName(final String name, final UIFrame frame) {
		this.nameToFrame.put(name, frame);
		this.namedByContext.computeIfAbsent(name, key -> new HashMap<>()).put(this.createContext, frame);
		stampName(name, this.createContext);
		if (this.nameLog != null) {
			this.nameLog.put(name, frame);
		}
	}

	/** From here until {@link #stopNameLog}, the names given to frames are noted (the last frame of each name). */
	public void startNameLog() {
		this.nameLog = new java.util.LinkedHashMap<>();
	}

	/** The frames named since {@link #startNameLog}, by name. */
	public Map<String, UIFrame> stopNameLog() {
		final Map<String, UIFrame> log = this.nameLog;
		this.nameLog = null;
		return log;
	}

	private void stampName(final String name, final int createContext) {
		if (name != null) {
			this.nameStamps.put(stampKey(name, createContext), ++this.nameRegistrations);
		}
	}

	private static String stampKey(final String name, final int createContext) {
		return createContext + ":" + name;
	}

	/**
	 * Changes with every frame registered or removed under the name in the create context; a lookup by the name in that
	 * context gave the same until then.
	 */
	public int getNameStamp(final String name, final int createContext) {
		final Integer stamp = this.nameStamps.get(stampKey(name, createContext));
		return stamp == null ? 0 : stamp;
	}

	private static boolean isUnplaced(final FrameDefinition frameDefinition) {
		return (frameDefinition.getFloat("Width") == null) && (frameDefinition.getFloat("Height") == null)
				&& frameDefinition.getSetPoints().isEmpty() && frameDefinition.getAnchors().isEmpty()
				&& !frameDefinition.has("SetAllPoints");
	}

	public static float convertX(final Viewport viewport, final float fdfX) {
		if (viewport instanceof ExtendViewport) {
			return (fdfX / 0.8f) * ((ExtendViewport) viewport).getMinWorldWidth();
		}
		return (fdfX / 0.8f) * viewport.getWorldWidth();
	}

	/** The nearest whole pixel size; cutting the fraction off made text up to a pixel smaller than its height. */
	private static int fontPixelSize(final Viewport viewport, final float fdfHeight) {
		return fontPixelSize(convertY(viewport, fdfHeight));
	}

	/** At least two pixels; 0 for a text whose definition gives no height. */
	static int fontPixelSize(final float height) {
		return height > 0 ? Math.max(MIN_FONT_PIXELS, Math.round(height)) : 0;
	}

	/**
	 * Draws the letters of the map's texts outside of ASCII into the fonts of the interface until the time is up: the
	 * first text in another script otherwise makes each of its letters in the frame that shows it, and the first letter
	 * the interface's font lacks opens a font of the device.
	 */
	public void prepareMapLetters(final long nanos) {
		if (this.mapStrings != null) {
			this.fontGenerator.prepareLetters(this.mapStrings.foreignLetters(), System.nanoTime() + nanos);
		}
	}

	/** The font of floating text on the screen, scaled for a text this high (in the interface's 0.8 x 0.6 units). */
	public BitmapFont textTagFont(final float fdfHeight) {
		this.fontParam.size = Math.max(MIN_FONT_PIXELS, fontPixelSize(this.viewport, TEXT_TAG_GLYPH_HEIGHT));
		return this.textTagFontGenerator.scaledFont(this.fontParam, Math.max(1, convertY(this.viewport, fdfHeight)));
	}

	public static float convertY(final Viewport viewport, final float fdfY) {
		if (viewport instanceof ExtendViewport) {
			return (fdfY / 0.6f) * ((ExtendViewport) viewport).getMinWorldHeight();
		}
		return (fdfY / 0.6f) * viewport.getWorldHeight();
	}

	public static float unconvertX(final Viewport viewport, final float nonFdfX) {
		if (viewport instanceof ExtendViewport) {
			return (nonFdfX / ((ExtendViewport) viewport).getMinWorldWidth()) * 0.8f;
		}
		return (nonFdfX / viewport.getWorldWidth()) * 0.8f;
	}

	public static float unconvertY(final Viewport viewport, final float nonFdfY) {
		if (viewport instanceof ExtendViewport) {
			return (nonFdfY / ((ExtendViewport) viewport).getMinWorldHeight()) * 0.6f;
		}
		return (nonFdfY / viewport.getWorldHeight()) * 0.6f;
	}

	/** The swatch of a player colour; colours the data has no texture for wrap, see ReplaceableIds. */
	public Texture loadTeamColorTexture(final int colorIndex) {
		return loadTexture(ReplaceableIds.getTeamTexturePath(this.dataSource, 1, colorIndex));
	}

	/** The red, green and blue of a team colour, the mean of its texture; white when the data has none. */
	public float[] teamColor(final int colorIndex) {
		final float[] color = { 1, 1, 1 };
		try {
			final ImageUtils.RgbaImage image = ImageUtils.getAnyExtensionRgbaImage(this.dataSource,
					ReplaceableIds.getTeamTexturePath(this.dataSource, 1, colorIndex), "texture", false, 8);
			final java.nio.ByteBuffer pixels = image.getPixels();
			final int count = Math.min(image.getWidth() * image.getHeight(), pixels.limit() / 4);
			final long[] sum = new long[3];
			for (int i = 0; i < (count * 4); i += 4) {
				for (int c = 0; c < 3; c++) {
					sum[c] += pixels.get(i + c) & 0xFF;
				}
			}
			for (int c = 0; (c < 3) && (count > 0); c++) {
				color[c] = sum[c] / (255f * count);
			}
		}
		catch (final java.io.IOException | RuntimeException ignored) {
			// white stays
		}
		return color;
	}

	public Texture loadTexture(final String path) {
		return loadTexture(path, true);
	}

	/**
	 * The mean opacity, 0 to 1, of a texture this interface has loaded, read from the file's own pixels (the texture
	 * lives on the graphics card); 1 for one that did not come from a file here.
	 */
	public float textureOpacity(final Texture texture) {
		if (texture == null) {
			return 1f;
		}
		final Float known = this.textureOpacities.get(texture);
		if (known != null) {
			return known;
		}
		float opacity = 1f;
		for (final java.util.Map.Entry<String, Texture> entry : this.pathToTexture.entrySet()) {
			if (entry.getValue() == texture) {
				try {
					final String path = entry.getKey();
					final ImageUtils.RgbaImage image = ImageUtils.getAnyExtensionRgbaImage(this.dataSource,
							AssetPathFallback.withExtension(path, ".blp"), "texture", false, 64);
					opacity = ImageUtils.meanOpacity(image.getPixels(), image.getWidth() * image.getHeight());
				}
				catch (final java.io.IOException | RuntimeException ignored) {
					opacity = 1f;
				}
				break;
			}
		}
		this.textureOpacities.put(texture, opacity);
		return opacity;
	}

	/**
	 * Lets frames that are created but never shown with this data (the Reforged cinematic backdrop in Classic
	 * graphics) ask for a texture that is not there without a data error report.
	 */
	public void expectMissingTexture(final String skinField) {
		final String path = trySkinField(skinField);
		if ((path != null) && !path.isEmpty() && !path.equals(skinField) && !this.pathToTexture.containsKey(path)
				&& !this.missingTextures.containsKey(path)) {
			if (!this.dataSource.has(path)
					&& (ImageUtils.findPicture(this.dataSource, AssetPathFallback.withExtension(path, ".blp")) == null)) {
				this.missingTextures.put(path, null);
			}
		}
	}

	/**
	 * Reads the file of a texture that will be asked for soon and has it decoded on another thread, so that
	 * {@link #loadTexture(String)} only has to upload it once {@link #isTextureDecoding} is over.
	 *
	 * @return false for a texture that is known already or that cannot be decoded ahead
	 */
	public boolean readTextureAhead(final String path) {
		if (this.pathToTexture.containsKey(path) || this.missingTextures.containsKey(path)) {
			return false;
		}
		final String file = blpPath(path);
		if (this.fileToTexture.containsKey(fileKey(file))) {
			return false;
		}
		ImageUtils.prefetchTexture(this.dataSource, file, UiLinearAlpha.isFor(this.dataSource));
		return ImageUtils.isPrefetched(this.dataSource, file);
	}

	public boolean isTextureDecoding(final String path) {
		return ImageUtils.isDecoding(blpPath(path));
	}

	private static String blpPath(final String path) {
		final int lastDotIndex = path.lastIndexOf('.');
		return (lastDotIndex == -1 ? path : path.substring(0, lastDotIndex)) + ".blp";
	}

	/**
	 * @param reportMissing false when the caller has another file to try, so that the data error report lists only
	 *                      what stays missing
	 */
	public Texture loadTexture(String path, final boolean reportMissing) {
		if (path == null) {
			// A texture frame without a File field draws nothing.
			return null;
		}
		Texture texture = this.pathToTexture.get(path);
		if (texture == null) {
			if (this.missingTextures.containsKey(path)) {
				// Some textures are asked for every frame; the data is not read again for one known to be missing.
				final String reportedPath = this.missingTextures.get(path);
				if (reportMissing && (reportedPath != null)) {
					DataErrors.record(DataErrors.MISSING_ASSET, reportedPath);
				}
				return null;
			}
			final String originalPath = path;
			// scripts read an icon by the name the object data have, which may be one of the skin
			path = blpPath(this.skin == null ? path : trySkinField(path));
			final String fileKey = fileKey(path);
			texture = this.fileToTexture.get(fileKey);
			if (texture != null) {
				this.pathToTexture.put(originalPath, texture);
				return texture;
			}
			try {
				texture = ImageUtils.getAnyExtensionTexture(this.dataSource, path,
						UiLinearAlpha.isFor(this.dataSource));
				this.pathToTexture.put(path, texture);
				this.pathToTexture.put(originalPath, texture);
				if (texture == null) {
					this.missingTextures.put(originalPath, null);
				}
				else {
					this.fileToTexture.put(fileKey, texture);
				}
			}
			catch (final Exception exc) {
				this.missingTextures.put(originalPath, path);
				// Callers fall back when there is no texture; the report lists the missing file once.
				if (reportMissing) {
					DataErrors.record(DataErrors.MISSING_ASSET, path);
				}
			}
		}
		return texture;
	}

	private static UIFrame buttonLabel(final UIFrame text) {
		if (text instanceof StringFrame) {
			((StringFrame) text).setButtonLabel(true);
		}
		return text;
	}

	/**
	 * Has the texture read and decoded on a helper thread, so that {@link #loadTexture} only has to upload it.
	 *
	 * @return false when there is nothing to wait for: it is loaded, or its file is one only loadTexture can read
	 */
	public boolean prefetchTexture(final String path) {
		if (path.isEmpty() || this.pathToTexture.containsKey(path) || this.missingTextures.containsKey(path)) {
			return false;
		}
		final String blpPath = blpPath(path);
		if (this.fileToTexture.containsKey(fileKey(blpPath))) {
			return false;
		}
		ImageUtils.prefetchTexture(this.dataSource, blpPath, UiLinearAlpha.isFor(this.dataSource));
		return isTexturePrefetching(path) || isTexturePrefetched(path);
	}

	/** Whether the texture of a {@link #prefetchTexture} is still being read or decoded. */
	public boolean isTexturePrefetching(final String path) {
		return ImageUtils.isPrefetchRunning(this.dataSource, blpPath(path));
	}

	/** Whether {@link #loadTexture} only has to upload the texture. */
	public boolean isTexturePrefetched(final String path) {
		return ImageUtils.isDecodedAhead(this.dataSource, blpPath(path));
	}

	/** Lets go of the textures prefetched and not loaded; the game is over. */
	public void dropPrefetchedTextures() {
		ImageUtils.dropPrefetched(this.dataSource);
	}

	/**
	 * The data sources find a file whatever the case or the slashes of its name, and the tables name the same icon in
	 * several spellings, each of which would otherwise be decoded and held on its own.
	 */
	private static String fileKey(final String path) {
		return path.replace('/', '\\').toLowerCase(Locale.ROOT);
	}

	@Override
	public final void positionBounds(final GameUI gameUI, final Viewport viewport) {
		innerPositionBounds(this, viewport);
	}

	@Override
	protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont, final GlyphLayout glyphLayout) {
		if (this.renderedFrom == 0) {
			for (int i = 0; i < this.spriteFrames.size(); i++) {
				this.spriteFrames.get(i).refreshInstance();
			}
		}
		final List<UIFrame> children = getChildFrames();
		final int end = Math.min(this.renderedTo, children.size());
		final FieldSpace field = (this.fieldSpace != null) && this.fieldSpace.isSplit() ? this.fieldSpace : null;
		if (field != null) {
			field.begin(batch);
		}
		for (int i = this.renderedFrom; i < end; i++) {
			children.get(i).render(batch, baseFont, glyphLayout);
		}
		if (field != null) {
			field.end(batch);
		}
	}

	/**
	 * Until set back to 0 and Integer.MAX_VALUE, rendering draws only these children, from the first to before the
	 * last: the interface is drawn in layers with models between them.
	 */
	public void setRenderedChildren(final int from, final int to) {
		this.renderedFrom = from;
		this.renderedTo = to;
	}

	@Override
	public void add(final UIFrame childFrame) {
		final int under = this.addUnder == null ? -1 : getChildFrames().indexOf(this.addUnder);
		if ((under >= 0) && (childFrame != null)) {
			super.add(under, childFrame);
		}
		else {
			super.add(childFrame);
		}
		keepFront(childFrame);
		registerName(childFrame.getName(), childFrame);
		checkInternalMappingSize();
	}

	/**
	 * Until set back, the frames added to the interface go just under this one of its children instead of over all of
	 * them; returns the one set before.
	 */
	public UIFrame setAddUnder(final UIFrame child) {
		final UIFrame previous = this.addUnder;
		this.addUnder = child;
		return previous;
	}

	public void checkInternalMappingSize() {
//		System.out.println("nameToFrame.size(): " + this.nameToFrame.size());
	}

	/** A destroyed frame and what it holds no longer keep a model in the interface scene. */
	public void releaseSprites(final UIFrame frame) {
		releaseSprite(frame);
		if (frame instanceof AbstractUIFrame) {
			for (final UIFrame child : new ArrayList<>(((AbstractUIFrame) frame).getChildFrames())) {
				releaseSprites(child);
			}
		}
	}

	/** Lets go of the model or the scene one frame shows; what is under it is not touched. */
	public void releaseSprite(final UIFrame frame) {
		if (frame instanceof SpriteFrame) {
			this.spriteFrames.remove(frame);
			((SpriteFrame) frame).setModel(null);
		}
		else if (frame instanceof SpriteFrame2) {
			this.portraitFrames.remove(frame);
			((SpriteFrame2) frame).dispose();
		}
	}

	public Scene getUiScene() {
		return this.uiScene;
	}

	public FrameTemplateEnvironment getTemplates() {
		return this.templates;
	}

	public String getErrorString(final String key) {
		final String errorString = this.errorStrings.getField(key, this.racialCommandIndex);
		return getTrigStr(errorString);
	}

	public String getTrigStr(final String value) {
		return WTS.resolve(this.mapStrings, value);
	}

	/** A script's string as text to show: a null string (never assigned, or set to null) shows as an empty line. */
	public String getDisplayedTrigStr(final String value) {
		final String text = getTrigStr(value);
		return text == null ? "" : text;
	}

	public GlyphLayout getGlyphLayout() {
		return this.glyphLayout;
	}

	public void setText(final StringFrame stringFrame, final String text) {
		stringFrame.setText(text, this, this.viewport);
	}

	public void setDecoratedText(final StringFrame stringFrame, final String text) {
		stringFrame.setText(this.templates.getDecoratedString(text), this, this.viewport);
	}

	public BitmapFont getFont() {
		return this.font;
	}

	public BitmapFont getFont14() {
		return this.font14;
	}

	public BitmapFont getFont20() {
		return this.font20;
	}

	public FontGeneratorHolder getFontGenerator() {
		return this.fontGenerator;
	}

	public void dispose() {
		this.dynamicFontGeneratorHolder.dispose();
		for (final SpriteFrame2 portraitFrame : this.portraitFrames) {
			portraitFrame.dispose();
		}
		this.portraitFrames.clear();
	}

	public FocusableFrame getNextFocusFrame() {
		// TODO to support tabbing thru menus and stuff, we will have to implement this
		return null;
	}

	public void setMapStrings(final WTS mapStrings) {
		this.mapStrings = mapStrings;
	}

	public List<FocusableFrame> getFocusableFrames() {
		return this.focusableFrames;
	}

	public void setAutoPosition(boolean autoPosition) {
		this.autoPosition = autoPosition;
	}

	public boolean isAutoPosition() {
		return this.autoPosition;
	}
}
