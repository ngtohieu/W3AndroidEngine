package com.etheller.warsmash.desktop.launcher;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.DateFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

import org.lwjgl.opengl.Display;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics.DisplayMode;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputProcessor;
import com.badlogic.gdx.Preferences;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.backends.lwjgl.LwjglApplication;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Align;
import com.etheller.warsmash.BuildInfo;
import com.etheller.warsmash.GlueBackdropRenderer;
import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.WarsmashGdxMenuScreen;
import com.etheller.warsmash.WarsmashGdxMultiScreenGame;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.datasources.GpuMemory;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.GraphicsSettings;
import com.etheller.warsmash.input.PointerHolder;
import com.etheller.warsmash.launcher.MenuScene;
import com.etheller.warsmash.launcher.CampaignChoice;
import com.etheller.warsmash.launcher.CampaignResult;
import com.etheller.warsmash.launcher.ControlTips;
import com.etheller.warsmash.launcher.CustomCampaigns;
import com.etheller.warsmash.launcher.CustomContent;
import com.etheller.warsmash.launcher.DataContentCheck;
import com.etheller.warsmash.launcher.CustomGame;
import com.etheller.warsmash.launcher.CustomKeys;
import com.etheller.warsmash.launcher.DataFolderCheck;
import com.etheller.warsmash.launcher.DataManifest;
import com.etheller.warsmash.launcher.DataPackage;
import com.etheller.warsmash.launcher.DiskWork;
import com.etheller.warsmash.input.touch.ControlScheme;
import com.etheller.warsmash.input.touch.TouchHudGeometry;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.TouchSettings;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.launcher.EngineSettings;
import com.etheller.warsmash.launcher.FittedLine;
import com.etheller.warsmash.launcher.FrameGeometry;
import com.etheller.warsmash.launcher.FileFolders;
import com.etheller.warsmash.launcher.GameCatalog;
import com.etheller.warsmash.launcher.GameImport;
import com.etheller.warsmash.launcher.GameImportRunner;
import com.etheller.warsmash.launcher.GamePointer;
import com.etheller.warsmash.launcher.GameArtSource;
import com.etheller.warsmash.launcher.GameSetup;
import com.etheller.warsmash.launcher.GameSetupText;
import com.etheller.warsmash.launcher.PackerSetup;
import com.etheller.warsmash.launcher.SetupWindow;
import com.etheller.warsmash.launcher.SetupWindows;
import com.etheller.warsmash.launcher.GameResult;
import com.etheller.warsmash.launcher.MapDownloads;
import com.etheller.warsmash.launcher.MapFilter;
import com.etheller.warsmash.launcher.MapFolders;
import com.etheller.warsmash.launcher.MapIssue;
import com.etheller.warsmash.launcher.MapListCache;
import com.etheller.warsmash.lan.LanSessions;
import com.etheller.warsmash.launcher.GlueText;
import com.etheller.warsmash.launcher.HotkeyCatalog;
import com.etheller.warsmash.launcher.KeyEditor;
import com.etheller.warsmash.launcher.LaunchGuard;
import com.etheller.warsmash.launcher.LaunchRequest;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.LauncherDates;
import com.etheller.warsmash.launcher.LauncherKeys;
import com.etheller.warsmash.launcher.LauncherLanguage;
import com.etheller.warsmash.launcher.LauncherNumbers;
import com.etheller.warsmash.launcher.ProblemReport;
import com.etheller.warsmash.desktop.DesktopSessionLog;
import com.etheller.warsmash.launcher.LauncherLog;
import com.etheller.warsmash.launcher.LauncherOptions;
import com.etheller.warsmash.launcher.LauncherStore;
import com.etheller.warsmash.launcher.LauncherStrings;
import com.etheller.warsmash.launcher.LauncherText;
import com.etheller.warsmash.launcher.NamedPlaces;
import com.etheller.warsmash.launcher.PackerBackend;
import com.etheller.warsmash.launcher.PlayerBackup;
import com.etheller.warsmash.launcher.PlayerIcons;
import com.etheller.warsmash.launcher.ProfileProgress;
import com.etheller.warsmash.launcher.ProfileLogic;
import com.etheller.warsmash.launcher.Profiles;
import com.etheller.warsmash.launcher.ProjectInfo;
import com.etheller.warsmash.launcher.QuestionLayout;
import com.etheller.warsmash.launcher.SharedDataSource;
import com.etheller.warsmash.launcher.ResultMotion;
import com.etheller.warsmash.launcher.ScenePlacement;
import com.etheller.warsmash.launcher.SkinArt;
import com.etheller.warsmash.launcher.SkinChoice;
import com.etheller.warsmash.launcher.UpdateCheck;
import com.etheller.warsmash.movie.Movies;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.AtomicFileWrite;
import com.etheller.warsmash.util.DataSourceFileHandle;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.FogSettings;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCampaignProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMenuData;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMission;

/**
 * The launcher in the engine's window: the Android launcher's pages, skins and choices drawn with the engine, with
 * the window, mouse and keyboard of a desktop. A game starts in the same window and comes back here when it ends.
 */
public final class LauncherScreen implements Screen, InputProcessor {
	/** The launcher's own preferences on the desktop. */
	public static final String PREFERENCES = "WarsmashLauncher";
	static final String KEY_UI_SCALE = "desktopUiScale";
	/** The folder the last map or campaign was imported from. */
	private static final String KEY_IMPORT_FOLDER = "desktopImportFolder";
	static final String KEY_FULLSCREEN = "desktopFullscreen";
	static final String KEY_VSYNC = "desktopVsync";
	static final String KEY_WINDOW = "desktopWindow";
	/** The engine configuration the launcher writes when the player chooses the game data. */
	public static final String USER_INI = "warsmash.user.ini";
	public static final int MIN_WIDTH = 1280;
	public static final int MIN_HEIGHT = 720;

	private static final String[] RAIL = { "KEY_CAMPAIGN", "KEY_LOAD_SAVED_GAME", "KEY_VIEW_REPLAY", "KEY_CUSTOM_GAME",
		"KEY_CUSTOM_CAMPAIGNS", "KEY_LOCAL_AREA_NETWORK", "KEY_OPTIONS" };
	private static final int[] RAIL_KEYS = { Input.Keys.C, Input.Keys.L, Input.Keys.R, Input.Keys.U, Input.Keys.M,
		Input.Keys.N, Input.Keys.O };
	private static final int RAIL_CAMPAIGN = 0;
	private static final int RAIL_CUSTOM_CAMPAIGNS = 4;
	private static final int RAIL_LAN = 5;
	private static final int RAIL_OPTIONS = 6;
	private static final boolean[] RAIL_OPEN = { true, true, true, true, true, true, true };

	enum Page {
		HOME,
		CAMPAIGN,
		MISSIONS,
		CUSTOM,
		LOAD,
		REPLAY,
		OPTIONS,
		CUSTOM_CAMPAIGNS,
		PROFILE,
		LAN,
		MAPS
	}

	enum Dialog {
		NONE,
		EXIT,
		MESSAGE,
		/** A game that did not start, with the bug report offered. */
		NOT_STARTED,
		DELETE_SAVE,
		DELETE_REPLAY,
		DELETE_MAP,
		DELETE_CAMPAIGN,
		BACKUP_ASK,
		/** A backup is being written or put back: nothing else can be done until it is. */
		BACKUP_BUSY,
		RENAME_REPLAY,
		OVERWRITE_REPLAY,
		TRY_REPLAY,
		DELETE_PROFILE,
		RENAME,
		PORTRAIT,
		ADVANCED,
		UPDATE,
		LAN_IP,
		LAN_NOTICE,
		LAN_BLOCK,
		LAN_LEAVE,
		LAN_KICK,
		LAN_MAP,
		UNLOCK_CAMPAIGN,
		REPORT_MADE,
		SESSION_LOGS_ON,
		SESSION_LOG_NOTICE,
		GAME_IMPORT,
		IMPORT_REPLACE,
		GAME_SETUP,
		MAPDL_CONSENT
	}

	/** The editor of the Hero Arena stick and ability buttons, open over the Options page. */
	private TouchEditorPage touchEditor;
	private final WarsmashGdxMultiScreenGame game;
	private final String iniPath;
	DataTable ini;
	File iniFile;
	final Gui gui = new Gui();
	/** The campaign mission's result the Missions page shows instead of the chapters, until Continue or Back. */
	private GameResult campaignResult;
	/** The next mission is being started straight after a cinematic: the window stays black instead of showing a page. */
	private boolean goingOn;
	/** The result whose coming in is being drawn, and when it began (nanoseconds). */
	private GameResult resultShown;
	private long resultSince;
	private final Preferences launcherPreferences;
	final DesktopStore preferences;
	private final DesktopStore engineStore;
	final File saves = new File("Save");
	private LauncherStrings strings;
	private Map<String, String> glue = new HashMap<>();
	private volatile DataSource data;
	/** The game's cursor, drawn once the game data is open. */
	private LauncherCursor cursor;
	private volatile boolean dataFailed;
	private volatile boolean dataReady;
	/** What the open game data was found to be, looked up once with it. */
	private volatile boolean reforgedData;
	/** Whether the open game data is an installed game; null until it was looked at. */
	private Boolean installedData;
	/** The version of the open game data for the footer, empty when it tells none; null until it is read. */
	private String dataVersion;
	/** The art made for the open game data, whose first pictures are still being read. */
	private volatile LauncherArt openedArt;
	private volatile GameCatalog openedCatalog;
	private BytesFile clickFile;
	/** Writes the player's files, in the order of the presses. */
	final DiskWork disk = new DiskWork(Gdx.app::postRunnable);
	/** The number of the latest reading of each list: the answer of an earlier one comes too late. */
	private final int[] asked = new int[CatalogList.values().length];
	LauncherArt art;
	private boolean skinChanged;
	private boolean forsakenData;
	private final float[] partShadeStops = CampaignChoice.partShadeStops();
	private final int[] partShadeColours = CampaignChoice.partShadeColours();
	private DesktopTransition transition;
	Profiles profiles;
	GameCatalog catalog;
	GameCatalog.Campaigns campaigns;
	/** What the game data lacks of scripts and maps; null until read or when it cannot be. */
	private List<DataContentCheck.Problem> dataContent;
	List<GameCatalog.MapEntry> maps;
	GameCatalog.MapDetails mapDetails;
	TextureRegion minimap;
	private List<GameCatalog.SaveEntry> saveList;
	private final CustomGame lobby = new CustomGame();
	private GlueBackdropRenderer renderer;
	private final GlueBackdropRenderer.Request[] shownScenes = new GlueBackdropRenderer.Request[GlueBackdropRenderer.LAYERS];
	private final String[] sceneKeys = new String[GlueBackdropRenderer.LAYERS];
	private long sceneRequests;
	/** The scene recordings playing, by layer. */
	private final SceneRecording[] recordings = new SceneRecording[GlueBackdropRenderer.LAYERS];
	/** The names of the scenes the game data has recorded. */
	private volatile Set<String> recorded = Collections.emptySet();
	LauncherBoard board;

	/** The newer engine release the launcher found, once the check is done; the check runs once per launch. */
	private volatile UpdateCheck.Release updateRelease;
	private volatile boolean updateChecked;
	private boolean updateStarted;
	private boolean updateHandled;
	Page page = Page.HOME;
	Dialog dialog = Dialog.NONE;
	final MapsDesktopPage mapsPage = new MapsDesktopPage(this);
	private String messageTitle;
	private String messageLine;
	private int optionsTab;
	/** The campaigns the Debugging tab lists; null until read. */
	private List<GameCatalog.UnlockEntry> unlockEntries;
	private boolean readingUnlock;
	private GameCatalog.UnlockEntry unlockAsked;
	private boolean makingReport;
	private ProblemReport.Result reportMade;
	/** The moments marked with Capture a Bug in the latest game; null until read. */
	private Integer markedMoments;
	private boolean readingMarks;
	private String profileShown;
	private final StringBuilder nameField = new StringBuilder();
	private final StringBuilder renameField = new StringBuilder();
	private final StringBuilder saveFilter = new StringBuilder();
	ProfilePages profilePages;
	private boolean launching;
	private boolean checkingMap;
	private File cascCheckedFolder;
	private boolean cascUnsupported;
	LanPages lan;
	private WarsmashGdxMenuScreen menuScreen;
	private LaunchRequest launched;
	private Music music;
	private MusicFile musicFile;
	/** Counts what the music was told, so that a file opened for an earlier wish is not played. */
	private int musicAsked;
	private Sound click;
	private boolean playingMovie;
	private String dataStatus = "";
	/** What to say of an import the program did not outlive, until the player imports again. */
	private String importInterrupted;
	/** The package import running for the game data page, or null. */
	private volatile PackageImport packageImport;
	/** "Import your game": the game data build from an old game's archives, made when one is first chosen. */
	private GameImportRunner gameImport;
	/** What the Done window asks about the original archives, and what deleting them freed. */
	private final SetupWindows.ImportState importState = new SetupWindows.ImportState();
	private boolean stoppedImportOffered;
	/** The first window: what the player's Warcraft III folder holds and how it is taken in. */
	private final GameSetup gameSetup = new GameSetup(new PackerSetup(line -> LauncherLog.i(line)));
	/** The pointer of an earlier setup said the game is gone: the first window starts from the folder choice. */
	private boolean setupMoved;
	/** The pointer's game is there but its files cannot be read. */
	private boolean setupBroken;
	private boolean setupSearched;
	/** The search of the device's usual places is running. */
	private volatile boolean setupSearching;
	/** The folder the player last chose, for the window that says it holds no game. */
	private File setupChosen;
	/** The art of the game that was found, before there is game data: opened off the window's thread. */
	private LauncherArt foundArt;
	private volatile DataSource foundSource;
	private String foundArtKey = "";
	private TextureRegion setupEmblem;
	private boolean setupPointerChecked;
	private boolean setupFinishing;
	/** The data folder whose unreadable files are being counted, so the count starts once. */
	private File readabilityWalk;
	private HotkeyCatalog hotkeys;
	private boolean readingHotkeys;
	private KeyEditor keyEditor;
	private int keysRace = 1;
	private int keysUnit;
	private int keysCard;
	private String keysCommand;
	/** The command whose new key the next key press is, on the Controls page. */
	private String capturing;

	public LauncherScreen(final WarsmashGdxMultiScreenGame game, final DataTable ini, final String iniPath) {
		this.game = game;
		this.iniPath = iniPath;
		this.launcherPreferences = Gdx.app.getPreferences(PREFERENCES);
		this.preferences = new DesktopStore(this.launcherPreferences, this.disk);
		this.engineStore = new DesktopStore(Gdx.app.getPreferences(Profiles.ENGINE_PREFERENCES), this.disk);
		this.profilePages = new ProfilePages(this);
		useIni(ini, iniPath);
		readStrings();
		this.profiles = new Profiles(this.engineStore, this.preferences, this.saves);
		if (backup().recover()) {
			this.ini = com.etheller.warsmash.desktop.DesktopLauncher.loadWarsmashIni(this.iniFile.getPath());
			LauncherLanguage.useData(this.ini);
			readStrings();
		}
		this.disk.run(this.profiles::look);
		this.lan = new LanPages(this);
		// Before the data is opened: that locks the targets it recovers.
		final String interrupted = DataPackage.interruptedImport(this.preferences);
		if (interrupted != null) {
			this.importInterrupted = this.strings.get("data_folder_import_interrupted", interrupted);
			this.dataStatus = this.importInterrupted;
		}
		openData();
	}

	/** The launcher's texts, in the language chosen for it in Options; English until one is chosen. */
	private void readStrings() {
		LauncherLanguage.use(this.preferences.getString(LauncherLanguage.KEY, LauncherLanguage.ENGLISH));
		try (InputStream in = LauncherScreen.class.getResourceAsStream("/strings.xml")) {
			this.strings = new LauncherStrings(in);
		}
		catch (final IOException | RuntimeException e) {
			throw new IllegalStateException("The launcher's texts are missing from the class path", e);
		}
		final String language = LauncherLanguage.current();
		if (!LauncherLanguage.ENGLISH.equals(language)) {
			try (InputStream in = LauncherScreen.class
					.getResourceAsStream("/" + LauncherLanguage.folder(language) + "/strings.xml")) {
				if (in != null) {
					this.strings.overlay(in);
				}
			}
			catch (final IOException | RuntimeException e) {
				LauncherLog.w("The launcher's translation could not be read", e);
			}
		}
		LauncherText.use(this.strings);
	}

	private void chooseLauncherLanguage(final String code) {
		this.preferences.edit().putString(LauncherLanguage.KEY, code).apply();
		readStrings();
	}

	/** The configuration in use: the one given on the command line, else the game data the player chose here. */
	private void useIni(final DataTable given, final String givenPath) {
		DataTable chosen = given;
		File chosenFile = new File(givenPath != null ? givenPath : "warsmash.ini");
		final File user = new File(USER_INI);
		if ((givenPath == null) && user.isFile()) {
			chosen = com.etheller.warsmash.desktop.DesktopLauncher.loadWarsmashIni(user.getPath());
			chosenFile = user;
		}
		this.ini = chosen;
		this.iniFile = chosenFile;
		LauncherLanguage.useData(chosen);
		WarsmashConstants.loadConstants(chosen.get("Emulator"), chosen);
	}

	/** What was read of the data after its pages showed, unless the data was changed for other meanwhile. */
	private void takeFacts(final DataSource of, final BytesFile sound, final boolean installed, final String version) {
		// Not by the settings: a game started meanwhile read them anew, for the same data.
		if (this.data == of) {
			this.clickFile = sound;
			this.installedData = installed;
			this.dataVersion = version;
		}
	}

	/** The game data is opened away from the window; the pages show once it is read. */
	private void openData() {
		this.dataReady = false;
		this.dataFailed = false;
		final DataTable ini = this.ini;
		final boolean recover = !this.recovered;
		this.recovered = true;
		this.openedArt = null;
		this.dataVersion = null;
		this.installedData = null;
		final Thread thread = new Thread(() -> {
			try {
				if (recover) {
					DataPackage.recover(importTarget());
					if (dataFolder(ini) != null) {
						DataPackage.recover(dataFolder(ini));
					}
				}
				final DataSource opened = WarsmashGdxMapScreen.parseDataSources(ini);
				if (!DataFolderCheck.holdsGame(opened)) {
					opened.close();
					throw new IOException("The configured folders hold no game data");
				}
				final Map<String, String> read = GlueText.read(ini, opened);
				this.glue = read != null ? read : new HashMap<>();
				// The catalog reads the same data on its own thread and closes it.
				final DataSource shared = new SharedDataSource(opened);
				this.reforgedData = shared.has("webui\\common\\homescreen.jpg");
				this.forsakenData = SkinArt.hasForsakenArt(shared::has,
						DataFolderCheck.dataVersion(ini.get("DataSources")));
				this.recorded = recordingsIn(shared);
				this.openedArt = makeArt(shared, chosenSkin());
				this.openedCatalog = new GameCatalog(ini, GameCatalog.dataKey(ini), this.saves,
						() -> GameCatalog.currentProfile(this.engineStore),
						new File(com.etheller.warsmash.desktop.DesktopLauncher.MAP_LIST_FILE), Gdx.app::postRunnable, shared);
				this.data = shared;
				this.dataReady = true;
				final BytesFile sound = BytesFile.read(shared, "Sound\\Interface\\MouseClick1.ogg");
				final boolean installed = installedGame(ini);
				final String version = readDataVersion(ini, installed);
				Gdx.app.postRunnable(() -> takeFacts(shared, sound, installed, version));
			}
			catch (final Exception | LinkageError e) {
				LauncherLog.w("The game data could not be read", e);
				this.dataFailed = true;
			}
		}, "LauncherData");
		thread.setDaemon(true);
		thread.start();
	}

	/** The data the launcher was left in the middle of importing is put right once, before it is opened. */
	private boolean recovered;

	/** The art of a skin with its fonts open and the pictures every page has on their way; not on the window's thread. */
	private LauncherArt makeArt(final DataSource data, final String skin) {
		final boolean reforged = SkinArt.isReforged(skin);
		final LauncherArt made = new LauncherArt(data, skin);
		made.look(forsakenScene());
		final String profile = this.profiles.current();
		final String icon = ProfileLogic.iconFile(PlayerIcons.byKey(this.profiles.icon(profile)), reforged, made::has);
		made.prepare(Arrays.asList(SkinArt.RAIL_BACKGROUND, SkinArt.HOLDER, SkinArt.BUTTON_BACKGROUND,
				SkinArt.BUTTON_BACKGROUND_DOWN, SkinArt.BUTTON_BACKGROUND_DISABLED, SkinArt.BUTTON_BORDER,
				SkinArt.BUTTON_BORDER_DOWN, SkinArt.BUTTON_BORDER_DISABLED, SkinArt.PANEL_BORDER,
				SkinArt.PORTRAIT_FRAME, SkinArt.GLOWSTAR,
				logoOf(MenuScene.shown(roc(), made.forsaken)),
				SkinArt.portraitFile(portrait(profile, reforged)), (icon != null) && made.has(icon) ? icon
						: ProfileUi.levelFile(reforged, Math.max(1, this.profiles.iconTier(profile)))));
		return made;
	}

	/** The pictures of the pages behind the first one, read once it shows. */
	private static final List<String> PAGE_PICTURES = Arrays.asList(SkinArt.EDIT_BORDER, SkinArt.EDIT_BACKGROUND,
			SkinArt.ROW_HIGHLIGHT, SkinArt.ICON_FILE, SkinArt.ICON_MELEE, SkinArt.ICON_FOLDER, SkinArt.MINIMAP_UNKNOWN,
			SkinArt.PULLDOWN_ARROW, SkinArt.CAMPAIGN_ARROW, SkinArt.CHEVRON_RIGHT, SkinArt.CHEVRON_DOWN,
			SkinArt.HEADER_ORNAMENT, SkinArt.CHECKBOX, SkinArt.CHECKBOX_CHECK, SkinArt.SLIDER_BORDER,
			SkinArt.SLIDER_BACKGROUND, SkinArt.KNOB, SkinArt.DIALOG_BORDER, SkinArt.DIALOG_BACKGROUND, SkinArt.QUESTION);

	/** The art, catalog and scenes, once the data is open; on the window's thread. */
	private void dataOpened() {
		releaseFoundArt();
		this.art = this.openedArt;
		this.openedArt = null;
		keepShownSkin();
		this.art.ask(PAGE_PICTURES);
		this.catalog = this.openedCatalog;
		this.openedCatalog = null;
		this.catalog.setEdition(roc() ? LauncherKeys.EDITION_ROC : LauncherKeys.EDITION_TFT);
		readCatalog();
		this.lan.dataOpened();
		startRenderer();
		updateMusic();
	}

	/** The campaigns follow the edition in game data that list them per edition. */
	private void editionChanged() {
		this.catalog.setEdition(roc() ? LauncherKeys.EDITION_ROC : LauncherKeys.EDITION_TFT);
		this.campaigns = null;
		this.unlockEntries = null;
		this.dataContent = null;
		this.profilePages.forget();
		readCampaigns();
		this.catalog.dataContent(latest(CatalogList.CONTENT, found -> this.dataContent = found));
	}

	/** What the catalog reads for the pages. */
	private enum CatalogList {
		CAMPAIGNS, CONTENT, MAPS, SAVES, REPLAYS
	}

	/** The answer of a reading that counts only while no later one of the same list was asked for. */
	private <T> Consumer<T> latest(final CatalogList list, final Consumer<T> done) {
		final int number = ++this.asked[list.ordinal()];
		return found -> {
			if (number == this.asked[list.ordinal()]) {
				done.accept(found);
			}
		};
	}

	/** Whether the window had the player's attention in the last frame. */
	private boolean inFront = true;

	private void readCampaigns() {
		if (this.catalog == null) {
			// The game data is being opened, and its lists are read then.
			return;
		}
		this.catalog.campaigns(latest(CatalogList.CAMPAIGNS, found -> this.campaigns = found));
	}

	private void readMaps() {
		if (this.catalog == null) {
			// The game data is being opened, and its lists are read then.
			return;
		}
		this.catalog.maps(latest(CatalogList.MAPS, found -> {
			final GameCatalog.MapDetails details = this.mapDetails;
			if ((details != null) && (found != this.maps)) {
				this.catalog.holds(details, holds -> {
					if (Boolean.FALSE.equals(holds) && (this.mapDetails == details)) {
						// Its page reads the map as it is now.
						this.mapDetails = null;
					}
				});
			}
			if (found != this.maps) {
				this.unreadMap = null;
			}
			this.maps = found;
		}));
	}

	private void readSaves() {
		this.catalog.saves(latest(CatalogList.SAVES, found -> this.saveList = found));
	}

	private void readReplays() {
		this.catalog.replays(latest(CatalogList.REPLAYS, found -> this.replayList = found));
	}

	/**
	 * What another launcher, a game or the player's file manager added, changed or took away since a page's list was
	 * read is shown; the old list stays until the new one is read.
	 */
	private void readList(final Page of) {
		if (this.catalog == null) {
			return;
		}
		switch (of) {
		case LOAD:
			readSaves();
			break;
		case REPLAY:
			readReplays();
			break;
		case CUSTOM:
			readMaps();
			break;
		case CAMPAIGN:
		case CUSTOM_CAMPAIGNS:
			readCampaigns();
			break;
		default:
			break;
		}
	}

	private void readCatalog() {
		this.campaigns = null;
		this.unlockEntries = null;
		this.maps = null;
		this.saveList = null;
		this.mapDetails = null;
		this.dataContent = null;
		this.catalog.campaigns(latest(CatalogList.CAMPAIGNS, found -> {
			this.campaigns = found;
			if (found == null) {
				this.goingOn = false;
				this.campaignResult = null;
				return;
			}
			final String gone = CampaignChoice.goneCampaign(found, this.campaignResult);
			if (gone != null) {
				this.goingOn = false;
				this.campaignResult = null;
				showPage(Page.CUSTOM_CAMPAIGNS);
				updateMusic();
				this.messageTitle = gone;
				this.messageLine = s(MapIssue.MISSING.message);
				this.dialog = Dialog.MESSAGE;
			}
		}));
		this.catalog.dataContent(latest(CatalogList.CONTENT, found -> this.dataContent = found));
		readMaps();
		readSaves();
		this.replayList = null;
		readReplays();
	}

	private void startRenderer() {
		if ((this.renderer == null) && animated()) {
			this.renderer = new GlueBackdropRenderer(this.ini, new GlueBackdropRenderer.Listener() {
				@Override
				public void shown(final int layer, final long request) {
				}

				@Override
				public void failed(final int layer, final long request) {
				}
			}, this.data);
			this.renderer.create();
			Arrays.fill(this.sceneKeys, null);
		}
	}

	private void stopRenderer() {
		if (this.renderer != null) {
			this.renderer.dispose();
			this.renderer = null;
		}
		for (int layer = 0; layer < this.recordings.length; layer++) {
			closeRecording(layer);
		}
	}

	private boolean animated() {
		return this.preferences.getBoolean(LauncherKeys.KEY_ANIMATED, true);
	}

	/** The skin the player chose, else the one that goes with the game data. */
	private boolean reforgedSkin() {
		return SkinArt.isReforged(chosenSkin());
	}

	private String chosenSkin() {
		return SkinChoice.resolve(this.preferences.getString(LauncherKeys.KEY_SKIN, null), this.reforgedData,
				this.forsakenData);
	}

	/** The skin of the art in use, kept for a game started without the launcher, which has no data open yet. */
	private void keepShownSkin() {
		this.preferences.edit()
				.putString(LauncherKeys.KEY_SKIN_SHOWN, this.art.reforged ? SkinArt.REFORGED_SKIN : SkinArt.CLASSIC_SKIN)
				.apply();
	}

	String s(final String name) {
		return this.strings.get(name);
	}

	String s(final String name, final Object... arguments) {
		return this.strings.get(name, arguments);
	}

	String glue(final String key, final String fallback) {
		return GlueText.shown(key, dataGlue(key), fallback);
	}

	/** The game data's text for the key, or null when it has none. */
	String dataGlue(final String key) {
		return this.glue.get(key.toUpperCase(Locale.ROOT));
	}

	/** The game data's text for the key; when it has none, the launcher's own text in the game language. */
	String glue(final String key) {
		return glue(key, s("glue_" + key.toLowerCase(Locale.ROOT)));
	}

	/** A label and its value: the label in gold on the left, the value beside it on the right. */
	private void fact(final String[] fact, final float x, final float y, final float w, final float h, final float size,
			final int colour) {
		final float labelW = LauncherBoard.factLabelWidth(this.gui.width(fact[0], size) + 2, w);
		final float valueX = labelW + (size * LauncherBoard.FACT_GAP);
		this.gui.text(fact[0], x, y, labelW, h, size, this.gui.palette.gold, Align.left);
		this.gui.fittedLine(fact[1], x + valueX, y, w - valueX, h, size, colour, Align.right);
	}

	private int uiPercent() {
		final int stored = this.preferences.getInt(KEY_UI_SCALE, 0);
		return stored > 0 ? stored : LauncherBoard.autoScale(Gdx.graphics.getHeight());
	}

	// ---------------------------------------------------------------- screen

	@Override
	public void show() {
		Gdx.input.setInputProcessor(this);
		// A game left the pointer held.
		PointerHolder.hold(false);
		if (Gdx.app instanceof LwjglApplication) {
			((LwjglApplication) Gdx.app).setCloseRequestListener(() -> {
				// Closing the window on Home is a plain intention; elsewhere it may be a slip.
				if ((this.art == null) || ((this.page == Page.HOME) && (this.dialog == Dialog.NONE))) {
					return true;
				}
				this.gui.closeMenu();
				this.dialog = Dialog.EXIT;
				return false;
			});
		}
		Gdx.graphics.setContinuousRendering(true);
		final String profile = this.profiles.current();
		this.disk.run(() -> vsyncOn(new EngineSettings(this.saves, profile, this.iniFile)), on -> {
			if ((on != null) && !this.launching) {
				Gdx.graphics.setVSync(on);
			}
		});
	}

	/** The engine's Options.dat decides; a launcher that kept the choice in its own store before is still obeyed. */
	private boolean vsyncOn(final EngineSettings engine) {
		return engine.flag(LauncherOptions.KEY_VSYNC, this.preferences.getBoolean(KEY_VSYNC, true));
	}

	@Override
	public void render(final float delta) {
		Gdx.gl.glViewport(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
		Gdx.gl.glClearColor(0, 0, 0, 1);
		Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
		if (this.playingMovie) {
			return;
		}
		checkUpdates();
		offerStoppedImport();
		checkPointerAtLaunch();
		if ((this.art == null) && this.dataReady && this.openedArt.update()) {
			dataOpened();
		}
		this.board = LauncherBoard.window(Math.max(1, Gdx.graphics.getWidth()), Math.max(1, Gdx.graphics.getHeight()),
				uiPercent());
		if (this.art == null) {
			drawWaiting();
			return;
		}
		final boolean front = Display.isActive();
		if (front && !this.inFront && !this.checkingMap) {
			readList(this.page);
		}
		this.inFront = front;
		if (this.skinChanged) {
			this.skinChanged = false;
			readSkin();
		}
		if ((this.nextArt != null) && this.nextArt.update()) {
			changeSkin();
		}
		this.art.update();
		if (this.pendingChange != null) {
			this.pendingChange.run();
		}
		if (this.goingOn && goOn()) {
			Gdx.graphics.setContinuousRendering(true);
			return;
		}
		if (this.renderer != null) {
			this.renderer.render();
			Gdx.graphics.setContinuousRendering(true);
			// The scenes leave their own GL state behind; the batch expects the defaults.
			Gdx.gl30.glBindVertexArray(0);
			Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0);
			Gdx.gl.glDepthMask(true);
			Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST);
			Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
			Gdx.gl.glDisable(GL20.GL_CULL_FACE);
			Gdx.gl.glViewport(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
		}
		this.lan.update(delta);
		this.gui.topLayer = this.gui.menuOpen() ? 99
				: (this.dialog != Dialog.NONE) || ((this.page == Page.PROFILE) && this.profilePages.modalOpen()) ? 1 : 0;
		this.gui.begin(this.art, this.board, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
		// A click ends a running change of the menu picture and does nothing else.
		if ((this.transition != null) && this.gui.justReleased) {
			endTransition();
			this.gui.justReleased = false;
			this.gui.keys.clear();
		}
		final String[] scenes = new String[GlueBackdropRenderer.LAYERS];
		final boolean dialogWasOpen = this.dialog != Dialog.NONE;
		drawPage(scenes);
		if (this.dialog != Dialog.NONE) {
			if (!dialogWasOpen) {
				// The key that opened the dialog is not its answer.
				this.gui.keys.removeAll(java.util.Collections.singleton(Input.Keys.ENTER));
			}
			this.gui.layer = 1;
			drawDialog();
			this.gui.layer = 0;
		}
		if (this.art != null) {
			this.profilePages.drawToasts();
		}
		this.gui.end(this::drawTransition);
		showScenes(scenes);
		if (this.cursor == null) {
			this.cursor = new LauncherCursor(this.data);
		}
		this.cursor.render(Gdx.input.getX(), Gdx.input.getY(), menuScene());
	}

	/** Starts the mission after a cinematic; false once a page shows again, as the mission cannot start. */
	private boolean goOn() {
		if ((this.page == Page.MISSIONS) && (this.dialog == Dialog.NONE)) {
			if (this.campaigns == null) {
				return true;
			}
			final GameResult result = this.campaignResult;
			this.campaignResult = null;
			final CampaignCatalog.Entry entry = result != null ? chosenCampaign() : null;
			if (entry != null) {
				// A cinematic's victory goes on to the next mission with no result between, as the original does.
				continueAfter(entry, result);
			}
			if ((this.launching || this.checkingMap) && (this.dialog == Dialog.NONE)) {
				return true;
			}
		}
		this.goingOn = false;
		this.campaignResult = null;
		updateMusic();
		return false;
	}

	/** Looks for a newer release beside the launcher and offers it over the first page that shows. */
	private void checkUpdates() {
		if (this.updateHandled) {
			return;
		}
		if (!this.updateStarted) {
			this.updateStarted = true;
			if (!this.preferences.getBoolean(LauncherKeys.KEY_UPDATE_CHECK, true)) {
				this.updateHandled = true;
				return;
			}
			final Thread thread = new Thread(() -> {
				this.updateRelease = UpdateCheck.fetchLatest(2000);
				this.updateChecked = true;
			}, "UpdateCheck");
			thread.setDaemon(true);
			thread.start();
			return;
		}
		if (!this.updateChecked) {
			return;
		}
		if (!UpdateCheck.offers(GameReplays.engineVersion(), this.updateRelease,
				this.preferences.getString(LauncherKeys.KEY_UPDATE_SKIPPED, ""))) {
			this.updateHandled = true;
		}
		else if ((this.art != null) && (this.dialog == Dialog.NONE)) {
			this.updateHandled = true;
			this.dialog = Dialog.UPDATE;
		}
	}

	private void disposeCursor() {
		if (this.cursor != null) {
			this.cursor.dispose();
			this.cursor = null;
		}
	}

	private void drawWaiting() {
		if (this.waitingArt == null) {
			this.waitingArt = new LauncherArt(new EmptySource(), false);
		}
		final SetupWindow window = setupWindow();
		LauncherArt shown = this.waitingArt;
		boolean skinned = false;
		if ((window != null) && (window.art == SetupWindow.Art.FOUND)) {
			final LauncherArt found = foundArtReady();
			if (found != null) {
				shown = found;
				skinned = true;
			}
		}
		shown.update();
		this.gui.begin(shown, this.board, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
		SetupWindow.Act act = null;
		if (window != null) {
			if (this.importInterrupted != null) {
				window.line(SetupWindow.Row.TEXT, this.importInterrupted);
			}
			act = SetupWindowView.draw(this.gui, this.board, skinned ? shown : null, emblem(), window);
		}
		else {
			this.gui.text(s("launcher_reading"), 0, (this.board.height / 2) - 60, this.board.width, 120,
					this.board.tablet ? 48 : 32, 0xFFFCD312, Align.center);
		}
		this.gui.end();
		if (act != null) {
			playClick();
			setupAct(act);
		}
	}

	private LauncherArt waitingArt;

	@Override
	public void resize(final int width, final int height) {
		if ((width <= 0) || (height <= 0)) {
			return;
		}
		final DisplayMode screen = Gdx.graphics.getDisplayMode();
		final int[] grown = Gdx.graphics.isFullscreen() ? null
				: LauncherWindow.grown(width, height, screen.width, screen.height);
		if (grown != null) {
			Gdx.graphics.setWindowedMode(grown[0], grown[1]);
			return;
		}
		if (this.art != null) {
			this.art.dropFonts();
		}
		if (this.waitingArt != null) {
			this.waitingArt.dropFonts();
		}
		Arrays.fill(this.sceneKeys, null);
		LauncherWindow.remember(this.launcherPreferences, this.preferences::write);
	}

	@Override
	public void pause() {
	}

	@Override
	public void resume() {
	}

	@Override
	public void hide() {
		endTransition();
		if (this.cursor != null) {
			this.cursor.showArrow();
		}
		if (Gdx.app instanceof LwjglApplication) {
			((LwjglApplication) Gdx.app).setCloseRequestListener(null);
		}
		LauncherWindow.remember(this.launcherPreferences, this.preferences::write);
	}

	@Override
	public void dispose() {
		this.lan.dispose();
		endTransition();
		stopRenderer();
		disposeCursor();
		stopMusic();
		if (this.click != null) {
			this.click.dispose();
		}
		if (this.art != null) {
			this.art.dispose();
		}
		if (this.waitingArt != null) {
			this.waitingArt.dispose();
		}
		releaseFoundArt();
		if (this.setupEmblem != null) {
			this.setupEmblem.getTexture().dispose();
		}
		if (this.nextArt != null) {
			this.nextArt.dispose();
		}
		if (this.catalog != null) {
			this.catalog.close();
		}
		this.gui.dispose();
		this.disk.finish();
	}

	// ---------------------------------------------------------------- scenes

	/**
	 * A page's original scene over the free area right of the rail, placed for its subject: the skin's recording of it
	 * when the game data has one, else the live 3D scene of the skin field, with its fog.
	 *
	 * @return what the layer shows, which {@link #showScenes} keeps
	 */
	private String scene(final int layer, final String scene, final String skinField, final String fallbackField,
			final FogSettings fog, final int fogVersion) {
		return scene(layer, scene, skinField, fallbackField, fog, fogVersion, null);
	}

	/** @param campaign the custom campaign whose files hold the scene's model, or null for a model of the game data */
	private String scene(final int layer, final String scene, final String skinField, final String fallbackField,
			final FogSettings fog, final int fogVersion, final File campaign) {
		final LauncherBoard b = this.board;
		// The Forsaken Kingdom scene has no classic counterpart and no other name.
		final String name = SkinArt.sceneName(scene, this.art.reforged);
		if (hasRecording(name)) {
			if ((this.sceneKeys[layer] != null) && (this.renderer != null)) {
				this.renderer.show(layer, null);
			}
			this.sceneKeys[layer] = null;
			SceneRecording playing = this.recordings[layer];
			final boolean animated = animated();
			if ((playing == null) || !playing.name.equals(name) || (playing.animated != animated)) {
				closeRecording(layer);
				playing = new SceneRecording(this.data, recordingPath(name), name, animated);
				this.recordings[layer] = playing;
			}
			playing.draw(this.gui.batch, ScenePlacement.onBoard(name, b, playing.aspect()),
					0, 0, b.width, b.height);
			return name;
		}
		closeRecording(layer);
		// The live scene is placed as its recording would be.
		return liveScene(layer, skinField, fallbackField, fog, fogVersion,
				ScenePlacement.onBoard(name, b, CampaignChoice.RECORDING_ASPECT), campaign);
	}

	private static String recordingPath(final String name) {
		return "webui\\webms\\" + name + ".webm";
	}

	private boolean hasRecording(final String name) {
		return this.recorded.contains(name);
	}

	/** The scenes of both skins the game data has recorded. */
	private static Set<String> recordingsIn(final DataSource data) {
		final Set<String> found = new HashSet<>();
		if (data.has(recordingPath(SkinArt.FORSAKEN_SCENE))) {
			found.add(SkinArt.FORSAKEN_SCENE);
		}
		for (final String scene : CampaignChoice.FORSAKEN_SCENES) {
			if (data.has(recordingPath(scene))) {
				found.add(scene);
			}
		}
		for (final String scene : SkinArt.SCENES) {
			for (final boolean reforged : new boolean[] { false, true }) {
				final String name = SkinArt.sceneName(scene, reforged);
				if (data.has(recordingPath(name))) {
					found.add(name);
				}
			}
		}
		return found;
	}

	/** How many of the menu and campaign scenes the game data has recorded for the skin. */
	private int recordings() {
		int count = 0;
		for (final String scene : SkinArt.SCENES) {
			if (hasRecording(SkinArt.sceneName(scene, this.art.reforged))) {
				count++;
			}
		}
		return count;
	}

	private void closeRecording(final int layer) {
		if (this.recordings[layer] != null) {
			this.recordings[layer].close();
			this.recordings[layer] = null;
		}
	}

	/** The live 3D scene of a skin field, for game data without the recordings. */
	private String liveScene(final int layer, final String skinField, final String fallbackField, final FogSettings fog,
			final int fogVersion, final ScenePlacement placed, final File campaign) {
		final LauncherBoard b = this.board;
		final float s = b.scale;
		final float screenH = Gdx.graphics.getHeight();
		final Rectangle clip = new Rectangle(0, screenH - (b.height * s), b.width * s, b.height * s);
		final Rectangle viewport = new Rectangle(placed.x * s, screenH - ((placed.y + placed.h) * s), placed.w * s,
				placed.h * s);
		final String key = skinField + "|" + fallbackField + "|" + fogVersion + "|" + (fog == null ? "" : fog.hashCode())
				+ "|" + this.art.reforged + "|" + viewport + "|" + clip + "|" + campaign;
		if (!key.equals(this.sceneKeys[layer]) && (this.renderer != null)) {
			this.sceneKeys[layer] = key;
			this.shownScenes[layer] = new GlueBackdropRenderer.Request(++this.sceneRequests, skinField, fallbackField,
					fog, fogVersion, this.art.reforged, viewport, clip).inCampaign(campaign);
			this.renderer.show(layer, this.shownScenes[layer]);
		}
		return key;
	}

	private void showScenes(final String[] wanted) {
		for (int layer = 0; layer < wanted.length; layer++) {
			if (wanted[layer] == null) {
				closeRecording(layer);
			}
			if ((wanted[layer] == null) && (this.sceneKeys[layer] != null) && (this.renderer != null)) {
				this.sceneKeys[layer] = null;
				this.renderer.show(layer, null);
			}
		}
	}

	private boolean roc() {
		return "roc".equals(this.preferences.getString(LauncherKeys.KEY_EDITION, "tft"));
	}

	/** A campaign's background model skin field in the edition the campaign list is shown for. */
	private String backdrop(final String background) {
		return CampaignChoice.backdropField(background, roc() ? LauncherKeys.EDITION_ROC : LauncherKeys.EDITION_TFT);
	}

	// ---------------------------------------------------------------- pages

	private void drawPage(final String[] scenes) {
		switch (this.page) {
		case CAMPAIGN:
		case CUSTOM_CAMPAIGNS:
		case MISSIONS:
			campaignPages(scenes);
			break;
		case CUSTOM:
			editionBackdrop(scenes, true);
			customPage();
			shell(3, false);
			break;
		case LOAD:
			editionBackdrop(scenes, true);
			loadPage();
			shell(1, false);
			break;
		case REPLAY:
			editionBackdrop(scenes, true);
			replayPage();
			shell(2, false);
			break;
		case OPTIONS:
			editionBackdrop(scenes, true);
			optionsPage();
			shell(RAIL_OPTIONS, false);
			break;
		case PROFILE:
			editionBackdrop(scenes, true);
			this.profilePages.draw();
			shell(-1, false, false);
			this.profilePages.drawModal();
			break;
		case MAPS:
			editionBackdrop(scenes, true);
			this.mapsPage.draw();
			shell(3, false);
			break;
		case LAN:
			editionBackdrop(scenes, true);
			this.lan.page();
			shell(RAIL_LAN, false);
			break;
		default:
			editionBackdrop(scenes, false);
			homePage(scenes);
			break;
		}
	}

	/** The edition's main menu scene behind the page, darker behind the other pages than behind Home. */
	private void editionBackdrop(final String[] scenes, final boolean shaded) {
		final LauncherBoard b = this.board;
		final boolean roc = roc();
		if ((menuScene() == MenuScene.FORSAKEN) && hasRecording(SkinArt.FORSAKEN_SCENE)) {
			scenes[0] = scene(0, SkinArt.FORSAKEN_SCENE, "GlueSpriteLayerBackground", "GlueSpriteLayerBackground", null,
					1);
		}
		else {
			scenes[0] = scene(0, roc ? "mainmenu" : "mainmenu_tft",
					roc ? "GlueSpriteLayerBackground_V0" : "GlueSpriteLayerBackground_V1", "GlueSpriteLayerBackground",
					null, roc ? 0 : 1);
		}
		if (shaded) {
			this.gui.fill(0, 0, b.width, b.height, 0x73000000);
		}
	}

	private boolean forsakenScene() {
		return this.preferences.getBoolean(LauncherKeys.KEY_FORSAKEN_SCENE, true);
	}

	/** The main menu picture now behind the pages; the Forsaken Kingdom one only in that skin. */
	private MenuScene menuScene() {
		return MenuScene.shown(roc(), this.art.offersForsaken && forsakenScene());
	}

	private static String logoOf(final MenuScene scene) {
		return scene == MenuScene.FORSAKEN ? SkinArt.LOGO_FK
				: scene == MenuScene.REIGN_OF_CHAOS ? SkinArt.LOGO_ROC : SkinArt.LOGO_TFT;
	}

	/** The change to the next main menu picture, under the game's recording of it where one can be played. */
	private void nextMenuScene() {
		if (this.pendingChange != null) {
			return;
		}
		final MenuScene next = menuScene().next(this.art.offersForsaken);
		final boolean forsaken = this.art.offersForsaken;
		final Runnable swap = () -> {
			// Only the skin that offers the Forsaken Kingdom picture says whether it is up.
			if (forsaken) {
				this.preferences.edit().putBoolean(LauncherKeys.KEY_FORSAKEN_SCENE, next == MenuScene.FORSAKEN).apply();
				this.art.look(next == MenuScene.FORSAKEN);
			}
			// The Forsaken Kingdom picture stands over whichever edition is chosen.
			if (next != MenuScene.FORSAKEN) {
				this.preferences.edit().putString(LauncherKeys.KEY_EDITION, next == MenuScene.REIGN_OF_CHAOS
						? LauncherKeys.EDITION_ROC : LauncherKeys.EDITION_TFT).apply();
				editionChanged();
				updateMusic();
			}
		};
		final String path = recordingPath("transition_to_" + next.key);
		if (!this.art.reforged || !animated() || !this.data.has(path)) {
			swap.run();
			return;
		}
		// The change begins once the other look's pictures are read, so that its swap finds them.
		final LauncherArt drawn = this.art;
		final List<String> wanted = drawn.preload(forsaken && (next == MenuScene.FORSAKEN), logoOf(next),
				SkinArt.DROPDOWN);
		this.pendingChange = () -> {
			if (this.art != drawn) {
				this.pendingChange = null;
			}
			else if (!drawn.awaits(wanted)) {
				this.pendingChange = null;
				this.transition = new DesktopTransition(this.data, path, next, swap);
			}
			Gdx.graphics.setContinuousRendering(true);
		};
	}

	/** A change of the menu picture waiting for its pictures; run each frame until it starts. */
	private Runnable pendingChange;

	/** A running change of the main menu picture, drawn over everything; a click or Escape ends it. */
	private void drawTransition() {
		if (this.transition == null) {
			return;
		}
		if (this.transition.draw(this.gui.batch, this.board.width, this.board.height)) {
			this.transition.close();
			this.transition = null;
		}
		Gdx.graphics.setContinuousRendering(true);
	}

	private void endTransition() {
		if (this.transition != null) {
			this.transition.skip();
			this.transition.close();
			this.transition = null;
		}
	}

	/** Everything the pages share: the rail with the shown page's entry pressed, the logo, the profile, the footer. */
	private void shell(final int selected, final boolean home) {
		shell(selected, home, true);
	}

	private void shell(final int selected, final boolean home, final boolean withChip) {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final boolean reforged = this.art.reforged;
		final float railW = b.railW - 6;
		if (reforged) {
			g.cover(this.art.image(SkinArt.RAIL_BACKGROUND), 0, 0, railW, b.height, 0.5f);
			g.fill(0, 0, railW, b.height, 0x33000000);
		}
		else {
			// Solid: a scene's picture covers the free area only, and its left edge would show through the rail.
			g.fill(0, 0, railW, b.height, 0xFF000000);
		}
		g.fill(railW, 0, 6, b.height, this.art.forsaken ? 0xFF2C3A2A : reforged ? 0xFF6A655C : 0xFF2C2416);
		if (b.tablet && home) {
			g.gradient(0, 0, railW, b.logoY + b.logoH + 30, 0xFF000000, 0x00000000, true);
		}
		final TextureRegion logo = this.art.image(logoOf(menuScene()));
		final int logoState = g.hit("logo", b.logoX, b.logoY, b.logoW, b.logoH);
		g.contain(logo, b.logoX, b.logoY, b.logoW, b.logoH, 1);
		if ((logoState & Gui.HOVER) != 0) {
			g.additive(true);
			g.contain(logo, b.logoX, b.logoY, b.logoW, b.logoH, 0.25f);
			g.additive(false);
			g.tip(s("launcher_edition_tip"));
		}
		if ((logoState & Gui.CLICK) != 0) {
			playClick();
			if (home) {
				nextMenuScene();
			}
			else {
				showPage(Page.HOME);
			}
		}
		for (int i = 0; i < RAIL.length; i++) {
			final float y = b.holderY + (i * b.holderPitch);
			if (railEntry("rail" + i, glue(RAIL[i]), y, i == selected, RAIL_OPEN[i],
					(i == RAIL_LAN) && this.lan.lit())) {
				// The pressed entry of the shown page closes it: the same button opens and closes a section.
				if (CampaignResult.railCloses(i == selected, this.campaignResult)) {
					showPage(Page.HOME);
				}
				else {
					railChosen(i);
				}
			}
		}
		if (b.quitY > 0) {
			if (railEntry("quit", glue("KEY_QUIT"), b.quitY, false, true, false)) {
				this.dialog = Dialog.EXIT;
			}
		}
		if (b.tablet) {
			footer();
		}
		// On the phone a section takes the profile's room; the tablet shows the profile on every page.
		if (withChip && (home || b.tablet)) {
			if (home) {
				homeChip();
			}
			else {
				chip();
			}
		}
	}

	private boolean railEntry(final Object id, final String label, final float y, final boolean selected,
			final boolean open, final boolean lit) {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final float hw = b.holderW;
		final float hh = b.holderH;
		final float x = b.holderX;
		final int tone = !open ? Gui.TONE_OFF : selected ? Gui.TONE_DOWN : Gui.TONE_NORMAL;
		final float size = hh * 0.594f * 0.52f;
		final boolean clicked;
		if (this.art.reforged) {
			g.fill((x + (hw * 0.04f)) - 6, (y + (hh * 0.14f)) - 6, (hw * 0.92f) + 12, (hh * 0.72f) + 12, 0x8C000000);
			// Forsaken Kingdom frames its menu buttons in iron.
			if (this.art.forsaken) {
				g.nine(this.art.frame(SkinArt.HOLDER), x, y, hw, hh, hh * 0.2f, 1);
			}
			clicked = g.button(id, label, x + (hw * 0.04f), y + (hh * 0.14f), hw * 0.92f, hh * 0.72f, size, tone);
		}
		else {
			g.image(SkinArt.HOLDER, x, y, hw, hh);
			clicked = g.button(id, label, x + (hw * 0.0455f), y + (hh * 0.188f), hw * 0.909f, hh * 0.594f, size, tone);
		}
		if (lit && !g.over(x, y, hw, hh)) {
			// The lobby changed while another page was shown: the entry lights as the mouse over it does, with the
			// star the game's Quests button flashes.
			g.additive(true);
			final TextureRegion star = this.art.image(SkinArt.GLOWSTAR);
			if (star != null) {
				g.image(star, x + (hw * 0.04f) - (hh * 0.3f), y - (hh * 0.15f), hh * 1.3f, hh * 1.3f, 0.9f);
				g.image(star, x + (hw * 0.88f) - (hh * 0.2f), y + (hh * 0.1f), hh * 0.9f, hh * 0.9f, 0.7f);
			}
			if (this.art.reforged) {
				g.drawButton(x + (hw * 0.04f), y + (hh * 0.14f), hw * 0.92f, hh * 0.72f, tone, 0.22f);
			}
			else {
				g.drawButton(x + (hw * 0.0455f), y + (hh * 0.188f), hw * 0.909f, hh * 0.594f, tone, 0.22f);
			}
			g.additive(false);
		}
		if (!open && g.over(x, y, hw, hh)) {
			g.tip(s("launcher_later"));
		}
		if (clicked) {
			playClick();
		}
		return clicked;
	}

	private void railChosen(final int entry) {
		switch (entry) {
		case RAIL_CAMPAIGN:
			showPage(Page.CAMPAIGN);
			break;
		case 1:
			showPage(Page.LOAD);
			break;
		case 2:
			showPage(Page.REPLAY);
			break;
		case 3:
			showPage(Page.CUSTOM);
			break;
		case RAIL_CUSTOM_CAMPAIGNS:
			showPage(Page.CUSTOM_CAMPAIGNS);
			break;
		case RAIL_LAN:
			showPage(Page.LAN);
			break;
		case RAIL_OPTIONS:
			this.optionsTab = 0;
			showPage(Page.OPTIONS);
			break;
		default:
			break;
		}
	}

	private void footer() {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final float shift = 1848 - b.height;
		final float y = 1600 - shift;
		g.fill(24, y, 592, 88, 0x8C000000);
		final boolean reforgedData = this.reforgedData;
		float x = 44;
		for (final String[] item : new String[][] { { s("launcher_classic"), "1" },
			{ s("launcher_reforged"), reforgedData ? "1" : "0" } }) {
			g.fill(x, y + 34, 20, 20, "1".equals(item[1]) ? SkinArt.Palette.OK : SkinArt.Palette.OFF);
			x += 34;
			g.text(item[0], x, y, 200, 88, 28, 0xFFE6E0D2, Align.left);
			x += g.width(item[0], 28) + 28;
		}
		if (g.over(24, y, 300, 88)) {
			g.tip(s("launcher_data_found", reforgedData ? s("launcher_classic") + ", " + s("launcher_reforged")
					: s("launcher_classic")));
		}
		g.fittedText(versionLine(), 24, 1730 - shift, 592, 48, 24, SkinArt.Palette.CAPTION, Align.left);
	}

	private String versionLine() {
		final BuildInfo build = BuildInfo.current();
		final String data = this.dataVersion;
		return build.displayVersion() + (build.isOfficial() ? "" : " - " + s("build_unofficial"))
				+ (data == null ? "" : " (" + (data.isEmpty() ? s("launcher_data_version_unknown") : data) + ")");
	}

	/** Goes through the data folder, so it is read once with the data. */
	private static String readDataVersion(final DataTable ini, final boolean installed) {
		final File folder = dataFolder(ini);
		if (folder == null) {
			return "";
		}
		final String version = installed
				? DataFolderCheck.installedVersion(folder)
				: DataFolderCheck.folderGameVersion(folder);
		return version == null ? "" : version;
	}

	private void chip() {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final String name = this.profiles.current();
		final float boxW = Math.min(b.tablet ? 1400 : 900, b.chipRight() - b.chipX);
		// The portrait stands where Home has it, the name before it.
		final float px = b.chipPortraitX();
		final int state = g.hit("chip", b.chipRight() - boxW, b.chipY, boxW, b.chipH);
		g.fill(px - 5, b.chipY - 5, b.chipH + 10, b.chipH + 10, 0xFF6D6658);
		g.fill(px - 3, b.chipY - 3, b.chipH + 6, b.chipH + 6, 0xFF1A1A1A);
		g.cover(this.art.portrait(portrait(name)), px, b.chipY, b.chipH, b.chipH, 0.5f);
		final int nameColor = (state & Gui.HOVER) != 0 ? this.gui.palette.gold : this.gui.palette.text;
		g.name(name, px - 18 - (boxW - b.chipH - 18), b.chipY, boxW - b.chipH - 18, b.chipH, b.name, nameColor,
				Align.right);
		if ((state & Gui.CLICK) != 0) {
			playClick();
			openProfile(ProfilePages.TAB_SUMMARY);
		}
	}

	/** The level the profile's saved progress holds, or 0 before its first game; read again every few seconds. */
	private int homeLevel(final String name) {
		final long now = System.currentTimeMillis();
		if (!name.equals(this.homeLevelOf)) {
			this.homeLevelOf = name;
			this.homeLevelAt = 0;
			this.homeLevelValue = 0;
			this.homeLevelStamp = 0;
		}
		if (!this.readingHomeLevel && ((now - this.homeLevelAt) > 3000)) {
			this.readingHomeLevel = true;
			final File file = new File(this.profiles.folder(name), ProfileProgress.FILE);
			final long known = this.homeLevelStamp;
			this.disk.run(() -> {
				final long stamp = file.lastModified();
				return stamp == known ? new long[0] : new long[] { stamp, ProfileProgress.savedLevel(file) };
			}, found -> {
				this.readingHomeLevel = false;
				if (name.equals(this.homeLevelOf)) {
					this.homeLevelAt = System.currentTimeMillis();
					if ((found != null) && (found.length > 0)) {
						this.homeLevelStamp = found[0];
						this.homeLevelValue = (int) found[1];
					}
				}
			});
		}
		return this.homeLevelValue;
	}

	private String homeLevelOf;
	private long homeLevelAt;
	private long homeLevelStamp;
	private int homeLevelValue;
	private boolean readingHomeLevel;

	/** The profile on Home as the Android launcher shows it: the portrait at the right edge, the name and Level N with the icon before it. */
	private void homeChip() {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final String name = this.profiles.current();
		final float right = b.chipRight();
		final float px = b.chipPortraitX();
		final float boxX = b.chipX;
		final int state = g.hit("chip", boxX, b.chipY, right - boxX, b.chipH);
		g.fill(px - 5, b.chipY - 5, b.chipH + 10, b.chipH + 10, 0xFF6D6658);
		g.fill(px - 3, b.chipY - 3, b.chipH + 6, b.chipH + 6, 0xFF1A1A1A);
		g.cover(this.art.portrait(portrait(name)), px, b.chipY, b.chipH, b.chipH, 0.5f);
		if (this.profiles.unseen(name) > 0) {
			// New achievements ring the portrait, as the game rings a button with something new in it.
			this.profilePages.ring(px - 5, b.chipY - 5, b.chipH + 10, b.chipH + 10);
		}
		final int nameColor = (state & Gui.HOVER) != 0 ? g.palette.gold : g.palette.text;
		final float textRight = px - 18;
		final float textW = textRight - boxX;
		g.name(name, boxX, b.chipY + (b.chipH * 0.02f), textW, b.chipH * 0.56f, b.name, nameColor, Align.right);
		final float iconSize = b.chipH * 0.4f;
		final float lineY = b.chipY + (b.chipH * 0.56f);
		final int level = homeLevel(name);
		final PlayerIcons.Icon chosen = PlayerIcons.byKey(this.profiles.icon(name));
		final float iconX = textRight - iconSize;
		this.profilePages.chipIcon(chosen, Math.max(1, this.profiles.iconTier(name)), iconX, lineY, iconSize);
		if (level > 0) {
			g.text(glue("LEVEL") + " " + level, boxX, lineY, iconX - 14 - boxX, iconSize, b.name * 0.58f, g.palette.gold,
					Align.right);
		}
		if ((state & Gui.CLICK) != 0) {
			playClick();
			openProfile(ProfilePages.TAB_SUMMARY);
		}
	}

	int portrait(final String name) {
		return portrait(name, this.art.reforged);
	}

	private int portrait(final String name, final boolean reforged) {
		return Math.max(0, Math.min(SkinArt.portraitCount(reforged) - 1, this.profiles.portrait(name)));
	}

	// ---------------------------------------------------------------- Home

	/** Told once, however the message is closed. */
	private void tellInterruptedImport() {
		if ((this.dialog == Dialog.NONE) && (this.importInterrupted != null)) {
			message(s("data_folder_import_failed"), this.importInterrupted);
			this.importInterrupted = null;
		}
	}

	private void homePage(final String[] scenes) {
		tellInterruptedImport();
		if ((this.dialog == Dialog.NONE) && !this.preferences.getBoolean(LauncherKeys.KEY_SESSION_LOG_NOTICE, false)) {
			// Once: the session logs are on by default, so the player is told what they keep.
			this.preferences.edit().putBoolean(LauncherKeys.KEY_SESSION_LOG_NOTICE, true).apply();
			if (DesktopSessionLog.enabled()) {
				this.dialog = Dialog.SESSION_LOG_NOTICE;
			}
		}
		shell(RAIL.length, true);
	}

	// ---------------------------------------------------------------- Campaign and Missions

	private Integer storedCampaign() {
		return this.preferences.contains(LauncherKeys.KEY_CAMPAIGN)
				? this.preferences.getInt(LauncherKeys.KEY_CAMPAIGN, 0)
				: null;
	}

	/** The campaign last chosen (a custom one while its file is there), else the campaign page's. */
	private CampaignCatalog.Entry chosenCampaign() {
		return CampaignChoice.chosenCampaign(this.campaigns, storedCampaign(),
				this.preferences.getString(LauncherKeys.KEY_CUSTOM_CAMPAIGN, null));
	}

	/** The rail entry of a campaign's pages: Custom Campaigns for a custom one. */
	private static int rail(final CampaignCatalog.Entry entry) {
		return (entry != null) && entry.isCustom() ? RAIL_CUSTOM_CAMPAIGNS : RAIL_CAMPAIGN;
	}

	/** The list the Missions page goes back to: the campaigns, or the custom campaigns for a custom one. */
	private void showCampaignList() {
		final CampaignCatalog.Entry entry = this.campaigns != null ? chosenCampaign() : null;
		if ((this.page == Page.MISSIONS) && (shownPart(entry) != null)) {
			// A part's missions go back to the choice between the parts first.
			this.preferences.edit().remove(LauncherKeys.KEY_CAMPAIGN_PART).remove(LauncherKeys.KEY_MISSION).apply();
			return;
		}
		showPage((entry != null) && entry.isCustom() ? Page.CUSTOM_CAMPAIGNS : Page.CAMPAIGN);
	}

	/** The part of a campaign of parts whose missions are shown, null for the choice between them. */
	private CampaignCatalog.Part shownPart(final CampaignCatalog.Entry entry) {
		return CampaignChoice.shownPart(entry, this.preferences.getInt(LauncherKeys.KEY_CAMPAIGN_PART, -1));
	}

	private void campaignPages(final String[] scenes) {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		if (this.campaigns == null) {
			if ((this.page == Page.MISSIONS) && CampaignResult.waitsInBlack(this.campaignResult)) {
				g.fill(0, 0, b.width, b.height, 0xFF000000);
				return;
			}
			editionBackdrop(scenes, true);
			g.text(s("game_loading_list"), b.contentX, b.contentY, b.contentW, 100, b.body, g.palette.text2,
					Align.center);
			shell(this.page == Page.CUSTOM_CAMPAIGNS ? RAIL_CUSTOM_CAMPAIGNS : RAIL_CAMPAIGN, false);
			return;
		}
		final CampaignCatalog.Entry entry = this.page == Page.CAMPAIGN
				? CampaignChoice.chosenGameCampaign(this.campaigns, storedCampaign())
				: this.page == Page.CUSTOM_CAMPAIGNS
						? CampaignChoice.chosenCustomCampaign(this.campaigns,
								this.preferences.getString(LauncherKeys.KEY_CUSTOM_CAMPAIGN, null))
						: chosenCampaign();
		if ((this.page == Page.CUSTOM_CAMPAIGNS) && (entry == null)) {
			// With no campaign chosen the custom campaigns stand in front of Arthas.
			final CampaignCatalog.Entry human = this.campaigns.catalog.entryOfSection("Human");
			final String background = human != null ? human.getData().getBackground() : "HumanBackdrop";
			scenes[0] = scene(0, "roc_human", backdrop(background), background,
					human != null ? human.getData().getBackgroundFogSettings() : null, 0);
		}
		else {
			// The missions page stands in the look of the chosen mission's chapter, or of the part shown.
			final CampaignCatalog.Part part = this.page != Page.MISSIONS ? null
					: (this.campaignResult != null) && (entry != null) ? resultPart(entry, this.campaignResult)
							: shownPart(entry);
			final CampaignCatalog.Entry look = part != null ? part.getLook()
					: (this.page == Page.MISSIONS) && (entry != null) && entry.getParts().isEmpty()
							? CampaignChoice.lookOfMission(entry, chosenMission(entry))
							: CampaignChoice.lookOfCampaign(entry);
			final String background = look != null ? look.getData().getBackground() : "TutorialBackdrop";
			scenes[0] = scene(0, look != null ? CampaignChoice.campaignScene(look) : "roc_prologue",
					backdrop(background), background, look != null ? look.getData().getBackgroundFogSettings() : null,
					0, (look != null) && look.hasOwnBackground() && (entry != null) ? entry.getCustomFile() : null);
		}
		final boolean parted = (this.page == Page.MISSIONS) && (entry != null) && !entry.getParts().isEmpty()
				&& (this.campaignResult == null);
		if (!parted) {
			g.gradient(b.width * 0.4f, 0, b.width * 0.6f, b.height, 0x00000000, 0xC7000000, false);
		}
		else if (shownPart(entry) == null) {
			frameSides();
		}
		else {
			final float[] stops = this.partShadeStops;
			final int[] colours = this.partShadeColours;
			for (int i = 1; i < stops.length; i++) {
				g.gradient(b.width * stops[i - 1], 0, b.width * (stops[i] - stops[i - 1]), b.height,
						colours[i - 1], colours[i], false);
			}
		}
		if ((this.page == Page.MISSIONS) && (entry != null) && (this.campaignResult != null)) {
			showPartPlayed(entry, this.campaignResult);
			if (this.art.reforged) {
				resultPage(entry, this.campaignResult);
			}
			else {
				classicResultPage(entry, this.campaignResult);
			}
		}
		else if ((this.page == Page.MISSIONS) && (entry != null)) {
			if (!entry.getParts().isEmpty() && (shownPart(entry) == null)) {
				partsPage(entry);
			}
			else {
				missionsPage(entry);
			}
		}
		else if (this.page == Page.CUSTOM_CAMPAIGNS) {
			customCampaignsPage(entry);
		}
		else {
			campaignPage(entry);
		}
		shell(this.page == Page.CUSTOM_CAMPAIGNS ? RAIL_CUSTOM_CAMPAIGNS
				: this.page == Page.CAMPAIGN ? RAIL_CAMPAIGN : rail(entry), false);
	}

	/**
	 * The first window of a campaign of parts as the game shows it: a chain down each side of the free area and the
	 * chains and cogs in the lower corners, behind the content, which keeps its size.
	 */
	private void frameSides() {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final TextureRegion link = this.art.image(SkinArt.SIDE_CHAIN);
		if ((link == null) || !this.art.has(SkinArt.SIDE_CORNER_LEFT) || !this.art.has(SkinArt.SIDE_CORNER_RIGHT)) {
			return;
		}
		final float width = b.height * CampaignChoice.SIDE_CHAIN_WIDTH;
		final float tileH = (width * link.getRegionHeight()) / link.getRegionWidth();
		final float corner = b.height * CampaignChoice.SIDE_CORNER;
		final float cog = corner * CampaignChoice.SIDE_COG_SIZE;
		final float inset = (corner * CampaignChoice.SIDE_COG_INSET) - (cog / 2);
		g.tiled(link, b.railW, 0, width, b.height, width, tileH);
		g.tiled(link, b.width - width, 0, width, b.height, width, tileH);
		g.image(SkinArt.SIDE_CORNER_LEFT, b.railW, b.height - corner, corner, corner);
		g.image(SkinArt.SIDE_CORNER_RIGHT, b.width - corner, b.height - corner, corner, corner);
		if (this.art.has(SkinArt.SIDE_COG)) {
			g.image(SkinArt.SIDE_COG, b.railW + inset, b.height - inset - cog, cog, cog);
			g.image(SkinArt.SIDE_COG, b.width - inset - cog, b.height - inset - cog, cog, cog);
		}
	}

	private float listX() {
		return this.board.contentX + this.board.campaignListX();
	}

	/** A campaign or mission row: the arrow, the header in gold and the name under it. */
	private boolean campaignRow(final Object id, final String header, final String name, final boolean chosen,
			final float x, final float y, final float w, final float rowH) {
		return campaignRow(id, header, name, chosen, false, x, y, w, rowH);
	}

	/** A row; a muted one, of a campaign still to come, is drawn without colour, dimmed, and cannot be chosen. */
	private boolean campaignRow(final Object id, final String header, final String name, final boolean chosen,
			final boolean muted, final float x, final float y, final float w, final float rowH) {
		return campaignRow(id, header, name, chosen, muted, false, null, x, y, w, rowH);
	}

	/**
	 * @param part    a row of the choice between a campaign's parts: in small capitals and never cut, as the game's
	 * @param wonIcon the icon of a campaign won to its end, at the row's right end; null without one
	 */
	private boolean campaignRow(final Object id, final String header, final String name, final boolean chosen,
			final boolean muted, final boolean part, final String wonIcon, final float x, final float y, final float w,
			final float rowH) {
		final Gui g = this.gui;
		final boolean t = this.board.tablet;
		final float hs = t ? 30 : 20;
		final float ns = t ? 50 : 32;
		final float a = Math.min(rowH * 0.62f, 72);
		final int state = muted && (id == null) ? 0 : g.hit(id, x, y, w, rowH);
		if ((state & Gui.HOVER) != 0) {
			rowPlate(x, y, w, rowH);
		}
		final boolean reforged = this.art.reforged && this.art.has(SkinArt.CHEVRON_RIGHT);
		final float alpha = muted ? 0.5f : 1;
		if (reforged) {
			// The Reforged campaign list's arrow: a small blue button with a gold chevron, its text in capitals.
			final float button = a * 0.78f;
			final float bx = x + ((a - button) / 2);
			final float by = y + ((rowH - button) / 2);
			g.drawButton(bx, by, button, button, muted ? Gui.TONE_OFF : Gui.TONE_NORMAL, alpha);
			g.image(muted ? this.art.muted(SkinArt.CHEVRON_RIGHT) : this.art.image(SkinArt.CHEVRON_RIGHT),
					bx + (button * 0.22f), by + (button * 0.22f), button * 0.56f, button * 0.56f, alpha);
		}
		else {
			g.image(muted ? this.art.muted(SkinArt.CAMPAIGN_ARROW) : this.art.image(SkinArt.CAMPAIGN_ARROW), x,
					y + ((rowH - a) / 2), a, a, alpha);
		}
		final String markIcon = CampaignResult.rowMark(wonIcon, this.art.reforged, this.art::has);
		final boolean marked = markIcon != null;
		final float mark = rowH * 0.5f;
		final float textW = (marked ? w - mark - (rowH * 0.24f) : w) - a - 20;
		if (marked) {
			final float mx = (x + w) - mark - (rowH * 0.12f);
			final float my = y + ((rowH - mark) / 2);
			g.image(this.art.image(markIcon), mx, my, mark, mark);
			if (g.over(mx, my, mark, mark)) {
				g.tip(s("campaign_completed"));
			}
		}
		final String headerText = reforged ? upper(glue(header, header)) : glue(header, header);
		final String nameText = reforged ? upper(glue(name, name)) : glue(name, name);
		final int nameColour = chosen ? g.palette.gold : g.palette.text;
		if (part && reforged) {
			final float larger = hs * 1.2f;
			g.bold(true);
			wholeCaps(glue(header, header), x + a + 20, y + (rowH * 0.04f), textW, larger * 1.4f, larger,
					g.palette.gold);
			g.bold(false);
			wholeCaps(glue(name, name), x + a + 20, y + (rowH * 0.08f) + (hs * 1.3f), textW, ns * 1.3f, ns,
					nameColour);
			return (state & Gui.CLICK) != 0;
		}
		g.text(headerText, x + a + 20, y + (rowH * 0.08f), textW, hs * 1.4f, hs,
				muted ? Gui.muted(g.palette.gold) : g.palette.gold, Align.left);
		// A name wider than the row is set smaller (to a limit) before it is cut, so that a long name keeps its end.
		final float nameW = textW;
		float nameSize = ns;
		while ((nameSize > (ns * 0.72f)) && (g.width(nameText, nameSize) > nameW)) {
			nameSize -= 1;
		}
		final boolean cut = g.text(nameText, x + a + 20, y + (rowH * 0.08f) + (hs * 1.3f), nameW, ns * 1.3f,
				nameSize, muted ? Gui.muted(nameColour) : nameColour, Align.left);
		if (cut && ((state & Gui.HOVER) != 0)) {
			g.tip(GlueText.plain(glue(name, name)));
		}
		return (state & Gui.CLICK) != 0;
	}

	/** A section header of the campaign list is this part of a row high. */
	private static final float SECTION_HEIGHT = 0.62f;

	/** The header and name of each Forsaken Kingdom campaign, listed as still to come. */
	private static final String[][] FORSAKEN_NAMES = { { "campaign_fk_prologue_header", "campaign_fk_prologue" },
		{ "campaign_fk_forsaken_header", "campaign_fk_forsaken" } };

	private static float lineHeight(final CampaignChoice.ListLine line, final float rowH) {
		switch (line.kind) {
		case CampaignChoice.ListLine.FOLDER:
			return folderRowH(line.folder, rowH);
		case CampaignChoice.ListLine.GAP:
			return rowH / 2;
		case CampaignChoice.ListLine.SECTION:
			return rowH * SECTION_HEIGHT;
		default:
			return rowH;
		}
	}

	/**
	 * A section header of the campaign list: the section's name in gold capitals, followed by a thin line on the
	 * classic skin, between the Reforged heading ornament and its mirror on the Reforged one.
	 */
	private void sectionHeader(final int section, final float x, final float y, final float w, final float h) {
		chapterHeader(s(section == CampaignChoice.SECTION_FROZEN ? "profile_frozen"
				: section == CampaignChoice.SECTION_FORSAKEN ? "campaign_forsaken"
				: section == CampaignChoice.SECTION_CUSTOM ? "campaign_custom" : "profile_reign"),
				section == CampaignChoice.SECTION_FORSAKEN, x, y, w, h);
	}

	/** Whether row i of a mission list opens a chapter's group of a custom campaign. */
	private static boolean startsChapter(final CampaignCatalog.Entry entry, final List<Object[]> rows, final int i) {
		final Object[] row = rows.get(i);
		if (row[1] == null) {
			return false;
		}
		final Object[] before = i > 0 ? rows.get(i - 1) : null;
		return CampaignChoice.startsChapter(entry,
				(before != null) && (before[1] != null) ? (CampaignMission) before[0] : null, (CampaignMission) row[0]);
	}

	/** A header line of the given name, as the campaign list's sections have; a custom campaign's chapters use it. */
	private void chapterHeader(final String name, final boolean comingSoon, final float x, final float y, final float w,
			final float h) {
		final Gui g = this.gui;
		final float size = h * 0.46f;
		final float gap = size * 0.45f;
		final float ornamentW = size * 2.9f;
		final TextureRegion ornament = this.art.reforged ? this.art.image(SkinArt.HEADER_ORNAMENT) : null;
		float at = x;
		if (ornament != null) {
			g.contain(ornament, at, y + ((h - size) / 2), ornamentW, size, 1);
			at += ornamentW + gap;
		}
		at = spaced(upper(name), at, y, h, size, size * 0.08f, g.palette.gold) + gap;
		if (comingSoon) {
			final String soon = s("campaign_coming_soon");
			final float soonW = g.width(soon, size * 0.8f);
			g.text(soon, at, y, soonW + 2, h, size * 0.8f, g.palette.text2, Align.left);
			at += soonW + gap;
		}
		if (ornament != null) {
			final float scale = Math.min(ornamentW / ornament.getRegionWidth(), size / ornament.getRegionHeight());
			final float shownW = ornament.getRegionWidth() * scale;
			final float shownH = ornament.getRegionHeight() * scale;
			// A negative width draws the left ornament mirrored.
			g.image(ornament, at + ((ornamentW + shownW) / 2), y + ((h - shownH) / 2), -shownW, shownH, 1);
		}
		else if (at < (x + w)) {
			final int line = g.palette.line;
			g.gradient(at, y + ((h - 2) / 2), (x + w) - at, 2, line, line & 0x00FFFFFF, false);
		}
	}

	/** A line of letters spaced apart, as the section headers have it; gives where it ends. */
	private float spaced(final String text, final float x, final float y, final float h, final float size,
			final float spacing, final int argb) {
		float at = x;
		for (int i = 0; i < text.length(); i++) {
			final String letter = text.substring(i, i + 1);
			final float letterW = this.gui.width(letter, size);
			this.gui.text(letter, at, y, letterW + 2, h, size, argb, Align.left);
			at += letterW + spacing;
		}
		return at - spacing;
	}

	private void campaignPage(final CampaignCatalog.Entry chosen) {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final boolean t = b.tablet;
		final CampaignCatalog catalog = this.campaigns.catalog;
		final CCampaignProgress.Snapshot progress = this.campaigns.progress;
		final float rowH = t ? 135 : 96;
		final float w = t ? 924 : 600;
		final float x = listX();
		final float top = b.contentY + 16;
		final float listH = (b.height - 8) - top;
		final List<CampaignChoice.ListLine> lines = CampaignChoice.campaignList(catalog, progress);
		campaignRows("campaigns", lines, chosen, x, top, w, listH, rowH);
		if (lines.isEmpty()) {
			g.text(s("game_no_campaigns"), x, top, w, 100, b.body, g.palette.text2, Align.left);
		}
		// The Reforged campaign screen asks for the version and difficulty on the chosen campaign's page.
		if (!this.art.reforged) {
			difficultyBoxes(true);
		}
	}

	/**
	 * The Custom Campaigns page: the imported campaigns as the campaign page lists the game's, with Import Campaign
	 * where the Missions page has Back; the rail leads back as from the campaign page.
	 */
	private void customCampaignsPage(final CampaignCatalog.Entry chosen) {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final boolean t = b.tablet;
		final float rowH = t ? 135 : 96;
		final float w = t ? 924 : 600;
		final float x = listX();
		final float top = b.contentY + 16;
		final float listH = (b.height - 8) - top;
		final List<CampaignChoice.ListLine> lines = customCampaignLines(chosen);
		campaignRows("customCampaigns", lines, chosen, x, top, w, listH, rowH);
		if (lines.isEmpty()) {
			g.lines(s("campaign_custom_none"), x, top, w, 300, b.body, g.palette.text2, Align.left);
		}
		if (!this.art.reforged) {
			difficultyBoxes(false);
		}
		if (g.button("campImport", s("campaign_import"), b.backX, b.backY, b.backW, b.backH, t ? 36 : 30,
				Gui.TONE_NORMAL)) {
			playClick();
			importMap();
		}
		if (g.over(b.backX, b.backY, b.backW, b.backH)) {
			g.tip(s("campaign_import_tip"));
		}
	}

	private List<CampaignChoice.ListLine> customLines;
	private FileFolders<CampaignCatalog.Entry> customLinesOf;
	private String customLinesFolder;

	/** The lines of the open folder of the custom campaigns, made again when the folder or the campaigns changed. */
	private List<CampaignChoice.ListLine> customCampaignLines(final CampaignCatalog.Entry chosen) {
		final FileFolders<CampaignCatalog.Entry> folders = this.campaigns.customFolders;
		final String open = folders.open(this.preferences.getString(LauncherKeys.KEY_CAMPAIGN_FOLDER, null),
				this.campaigns.customFolder(chosen));
		if ((folders != this.customLinesOf) || !open.equals(this.customLinesFolder)) {
			this.customLines = CampaignChoice.customCampaignList(folders, open);
			this.customLinesOf = folders;
			this.customLinesFolder = open;
		}
		return this.customLines;
	}

	/** The lines of a campaign list; a campaign's row, clicked, chooses it and shows its missions. */
	private void campaignRows(final String id, final List<CampaignChoice.ListLine> lines,
			final CampaignCatalog.Entry chosen, final float x, final float top, final float w, final float listH,
			final float rowH) {
		final Gui g = this.gui;
		float contentH = 0;
		for (final CampaignChoice.ListLine line : lines) {
			contentH += lineHeight(line, rowH);
		}
		final float offset = g.beginList(id, x - LauncherBoard.rowReach(rowH), top, w + LauncherBoard.rowReach(rowH), listH, contentH);
		float y = top - offset;
		String goTo = null;
		for (final CampaignChoice.ListLine line : lines) {
			if (line.kind == CampaignChoice.ListLine.SECTION) {
				sectionHeader(line.index, x, y, w, rowH * SECTION_HEIGHT);
			}
			else if (line.kind == CampaignChoice.ListLine.FOLDER) {
				final String target = folderRow(line.folder, this.customLinesFolder, x, y, w, rowH, LauncherBoard.rowReach(rowH));
				if (target != null) {
					goTo = target;
				}
			}
			else if (line.kind == CampaignChoice.ListLine.COMING) {
				final String[] names = FORSAKEN_NAMES[line.index];
				campaignRow(null, s(names[0]), s(names[1]), false, true, x, y, w, rowH);
			}
			else if (line.kind == CampaignChoice.ListLine.CAMPAIGN) {
				final CampaignCatalog.Entry entry = line.entry;
				final boolean shown = g.inView(y, rowH);
				if (!shown && !g.keysUsed()) {
					y += rowH;
					continue;
				}
				final CampaignMenuData data = entry.getData();
				final String custom = CampaignChoice.customChoice(entry);
				final String row = "camp" + entry.getNumber() + (custom != null ? custom : "");
				final boolean imported = this.campaigns.isImported(entry);
				final float deleteSize = rowH * 0.5f;
				final float rowW = imported ? w - deleteSize - (rowH * 0.24f) : w;
				if (!shown) {
					g.outOfView(row, x, y, rowW, rowH);
				}
				else if (campaignRow(row, data.getHeader(), data.getName(), entry == chosen, false, false,
						CampaignResult.campaignIcon(entry, this.campaigns.progress, reforgedMaps(entry)), x, y, rowW,
						rowH)) {
					playClick();
					if (CampaignChoice.choosesAnother(this.campaigns, entry,
							this.preferences.getInt(LauncherKeys.KEY_CAMPAIGN, -1),
							this.preferences.getString(LauncherKeys.KEY_CUSTOM_CAMPAIGN, null))) {
						this.preferences.edit().putInt(LauncherKeys.KEY_CAMPAIGN, entry.getNumber())
								.putString(LauncherKeys.KEY_CUSTOM_CAMPAIGN, custom).remove(LauncherKeys.KEY_MISSION)
								.remove(LauncherKeys.KEY_CAMPAIGN_PART)
								.apply();
					}
					showPage(Page.MISSIONS);
				}
				if (shown && imported) {
					final float deleteX = x + rowW + (rowH * 0.12f);
					final float deleteY = y + ((rowH - deleteSize) / 2);
					if (g.button("delete" + row, "X", deleteX, deleteY, deleteSize, deleteSize, deleteSize * 0.5f,
							Gui.TONE_DANGER)) {
						playClick();
						this.deletedCampaign = entry;
						this.dialog = Dialog.DELETE_CAMPAIGN;
					}
					if (g.over(deleteX, deleteY, deleteSize, deleteSize)) {
						g.tip(glue("DELETE"));
					}
				}
			}
			y += lineHeight(line, rowH);
		}
		g.endList();
		if (goTo != null) {
			this.preferences.edit().putString(LauncherKeys.KEY_CAMPAIGN_FOLDER, goTo).apply();
			g.reveal(id, 0, 1, listH);
		}
	}

	/**
	 * The campaign version and difficulty boxes at the bottom left, their labels above their menus.
	 *
	 * @param withVersion the game's own campaigns: the custom ones have no version, and their import button below
	 */
	private void difficultyBoxes(final boolean withVersion) {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final boolean t = b.tablet;
		final float edge = t ? 38 : 14;
		final float pad = t ? 24 : 12;
		final float inner = edge + pad;
		final float menuH = t ? 98 : 80;
		final float boxW = t ? 820 : 508;
		final float label = t ? 36 : 24;
		final float labelH = t ? 48 : 32;
		final float gap = t ? 12 : 8;
		final float descSize = t ? 26 : 19;
		final float descLine = t ? 36 : 26;
		final float descH = 2 * descLine;
		final float versionH = (2 * inner) + labelH + gap + menuH;
		final float boxH = versionH + (t ? 20 : 12) + descH;
		final float dy = b.difficultyBottom(!withVersion) - boxH;
		final float dx = b.contentX;
		final float innerW = boxW - (2 * inner);
		final boolean versions = withVersion && this.campaigns.catalog.hasReforgedMaps();
		if (withVersion && !versions && g.over(dx, dy, boxW, boxH)) {
			g.tip(s("launcher_campaign_maps_missing_tip"));
		}
		if (versions) {
			final float vy = dy - 24 - versionH;
			if (g.over(dx, vy, boxW, versionH)) {
				g.tip(s("launcher_campaign_maps_tip"));
			}
			g.edit(dx, vy, boxW, versionH, edge, 0);
			g.text(glue("CAMPAIGN_VERSION", s("launcher_campaign_maps")), dx + inner, vy + inner, innerW, labelH, label,
					g.palette.gold, Align.left);
			final String profile = this.profiles.current();
			final int version = LaunchRequest.CAMPAIGN_MAPS_CLASSIC.equals(this.profiles.campaignMaps(profile)) ? 1 : 0;
			g.dropdown("version", glueList(LauncherKeys.CAMPAIGN_MAPS, 1), version, dx + inner, vy + inner + labelH + gap,
					innerW, menuH, t ? 34 : 26, true, null,
					choice -> this.profiles.setCampaignMaps(profile, LauncherKeys.CAMPAIGN_MAPS[choice][0]));
		}
		g.edit(dx, dy, boxW, boxH, edge, 0);
		g.text(glue("SELECT_DIFFICULTY_LEVEL"), dx + inner, dy + inner, innerW, labelH, label,
				g.palette.gold, Align.left);
		final String current = this.preferences.getString(LauncherKeys.KEY_DIFFICULTY,
				LauncherKeys.DIFFICULTIES[0][0]);
		int selected = 0;
		for (int i = 0; i < LauncherKeys.DIFFICULTIES.length; i++) {
			if (LauncherKeys.DIFFICULTIES[i][0].equals(current)) {
				selected = i;
			}
		}
		final float my = dy + inner + labelH + gap;
		g.dropdown("difficulty", glueList(LauncherKeys.DIFFICULTIES, 1), selected, dx + inner, my, innerW, menuH,
				t ? 34 : 26, true, null, choice -> this.preferences.edit()
						.putString(LauncherKeys.KEY_DIFFICULTY, LauncherKeys.DIFFICULTIES[choice][0]).apply());
		g.lines(glue("DIFFICULTY_TEXT"), dx + inner, my + menuH + (t ? 20 : 12), innerW, descH + 8, descSize,
				g.palette.text, Align.left);
	}

	String[] glueList(final String[][] table, final int keyColumn) {
		final String[] labels = new String[table.length];
		for (int i = 0; i < table.length; i++) {
			labels[i] = glue(table[i][keyColumn]);
		}
		return labels;
	}

	/** The mission last played, else the furthest open one. */
	private int chosenMission(final CampaignCatalog.Entry entry) {
		final CCampaignProgress.Snapshot progress = this.campaigns.progress(entry);
		final boolean reforgedMaps = reforgedMaps(entry);
		final int count = entry.getMissions(reforgedMaps).size();
		final int chosen = this.preferences.getInt(LauncherKeys.KEY_MISSION, -1);
		if ((chosen < 0) || (chosen >= count) || !CampaignCatalog.isMissionOpen(entry, chosen, progress)) {
			if (entry.isCustom()) {
				// A custom campaign has every button open from the start: its next mission is the first not yet won.
				for (int i = 0; i < count; i++) {
					if (CampaignCatalog.isMissionOpen(entry, i, progress)
							&& !CampaignCatalog.isMissionWon(entry, i, progress, reforgedMaps)) {
						return i;
					}
				}
			}
			return Math.max(0, CampaignChoice.furthestMission(entry, progress, reforgedMaps));
		}
		return chosen;
	}

	private void missionsPage(final CampaignCatalog.Entry entry) {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final boolean t = b.tablet;
		final boolean reforged = this.art.reforged;
		final CCampaignProgress.Snapshot progress = this.campaigns.progress(entry);
		final boolean reforgedMaps = reforgedMaps(entry);
		final List<CampaignMission> missions = entry.getMissions(reforgedMaps);
		final CampaignCatalog.Part part = shownPart(entry);
		final int chosen = part == null ? chosenMission(entry)
				: part.getButton(CampaignChoice.chosenOfPart(entry, part,
						this.preferences.getInt(LauncherKeys.KEY_MISSION, -1), progress));
		final float rowH = reforged ? (t ? 124 : 84) : (t ? 135 : 96);
		final float w = t ? 924 : 600;
		final float x = listX();
		final float top = b.contentY + 16;
		final float listH = (b.height - 8) - top;
		final CampaignMenuData data = part != null ? part.getData() : entry.getData();
		// Said once, where the rows of the movies this game data cannot play would have been.
		if ((this.dialog == Dialog.NONE) && this.campaigns.needsNewerMovies(data)
				&& !this.preferences.getBoolean(LauncherKeys.KEY_OLD_MOVIES_TOLD, false)) {
			this.preferences.edit().putBoolean(LauncherKeys.KEY_OLD_MOVIES_TOLD, true).apply();
			message(LauncherText.get("movie_old_title"), LauncherText.get("movie_old_data"));
		}
		final List<Object[]> rows = new ArrayList<>();
		addCinematic(rows, data.getIntroCinematic());
		// A part is open from the start, so its opening is too.
		if ((part != null) || progress.isOpeningCinematicAvailable(entry.getNumber())) {
			addCinematic(rows, data.getOpenCinematic());
		}
		final int count = part != null ? part.getMissions().size() : missions.size();
		for (int i = 0; i < count; i++) {
			final int button = part != null ? part.getButton(i) : i;
			if (CampaignCatalog.isMissionOpen(entry, button, progress)) {
				rows.add(new Object[] { part != null ? part.getMissions().get(i) : missions.get(i), button });
			}
		}
		if (part != null ? part.wonButton(entry, count - 1, progress) >= 0
				: progress.isEndingCinematicAvailable(entry.getNumber())) {
			addCinematic(rows, data.getEndCinematic());
		}
		final float headerH = rowH * SECTION_HEIGHT;
		int groups = 0;
		for (int i = 0; i < rows.size(); i++) {
			if ((part == null) && startsChapter(entry, rows, i)) {
				groups++;
			}
		}
		final float contentH = (rows.size() * rowH) + (groups * headerH);
		float listTop = top;
		if (reforged) {
			// As on the Reforged campaign screen, a short chapter list stands level with the campaign's name.
			final float middle = campaignBlock(entry, data, null);
			listTop = Math.max(top, Math.min((top + listH) - contentH, middle - (contentH / 2)));
		}
		final String custom = CampaignChoice.customChoice(entry);
		final float offset = g.beginList("missions" + entry.getNumber() + (custom != null ? custom : "")
				+ (part != null ? part.getBannerSection() : ""), x - LauncherBoard.rowReach(rowH), listTop, w + LauncherBoard.rowReach(rowH),
				(top + listH) - listTop,
				contentH);
		float y = listTop - offset;
		for (int at = 0; at < rows.size(); at++) {
			final Object[] row = rows.get(at);
			final CampaignMission mission = (CampaignMission) row[0];
			final int index = row[1] == null ? -1 : (Integer) row[1];
			final boolean isChosen = index == chosen;
			final boolean underHeader = entry.isCustom() && (part == null) && (index >= 0);
			if ((part == null) && startsChapter(entry, rows, at)) {
				chapterHeader(glue(mission.getHeader(), mission.getHeader()), false, x, y, w, headerH);
				y += headerH;
			}
			final boolean clicked;
			final MapIssue issue = index < 0 ? MapIssue.NONE : missionIssue(entry, index);
			if (reforged) {
				// A mission of a part may be won on a later of its maps than the one it starts with.
				final int wonAt = (index < 0) || (part == null) ? index
						: part.wonButton(entry, part.listedOf(index), progress);
				final boolean won = (wonAt >= 0)
						&& CampaignCatalog.isMissionWon(entry, wonAt, progress, reforgedMaps);
				clicked = chapterRow("m" + index + mission.getMissionName(), mission, isChosen,
						index < 0 ? SkinArt.CHAPTER_CINEMATIC
								: CampaignResult.chapterIcon(won,
										progress.getMissionWonDifficulty(entry.getNumber(), Math.max(wonAt, 0))),
						underHeader, issue, part != null, x, y, w, rowH);
			}
			else {
				// A mission whose map the game cannot play shows the reason in the header's place, greyed out.
				clicked = campaignRow("m" + index + mission.getMissionName(),
						issue != MapIssue.NONE ? s(issue.tag) : underHeader ? "" : mission.getHeader(),
						mission.getMissionName(),
						isChosen, issue != MapIssue.NONE, x, y, w, rowH);
			}
			if (clicked) {
				playClick();
				if (index < 0) {
					playMovies(mission.getMovies());
				}
				else {
					launchMission(entry, index, Page.MISSIONS);
				}
			}
			y += rowH;
		}
		g.endList();
		if (!reforged) {
			classicName(data);
		}
	}

	/** The first window of a campaign of parts: each part by its header and name, opening its missions. */
	private void partsPage(final CampaignCatalog.Entry entry) {
		final LauncherBoard b = this.board;
		final float rowH = b.tablet ? 135 : 96;
		final float step = rowH * 1.5f;
		final float w = b.tablet ? 924 : 600;
		float y = b.contentY + ((b.contentH - rowH - (step * (entry.getParts().size() - 1))) / 2);
		for (int i = 0; i < entry.getParts().size(); i++) {
			final CampaignMenuData data = entry.getParts().get(i).getData();
			if (campaignRow("part" + i, data.getHeader(), data.getName(), false, false, true,
					CampaignResult.partIcon(entry, entry.getParts().get(i), this.campaigns.progress), listX(), y, w,
					rowH)) {
				playClick();
				this.preferences.edit().putInt(LauncherKeys.KEY_CAMPAIGN_PART, i).remove(LauncherKeys.KEY_MISSION)
						.apply();
			}
			y += step;
		}
	}

	/** The classic campaign's header and name, centred under the scene left of the list. */
	private void classicName(final CampaignMenuData data) {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final float nameW = (listX() - 60) - b.contentX;
		if (b.tablet) {
			g.text(glue(data.getHeader(), ""), b.contentX, (b.contentY + b.contentH) - 158, nameW, 48, 40,
					g.palette.gold, Align.center);
			g.text(glue(data.getName(), ""), b.contentX, (b.contentY + b.contentH) - 106, nameW, 86, 72,
					g.palette.text, Align.center);
		}
		else {
			g.text(glue(data.getHeader(), ""), b.contentX, (b.contentY + b.contentH) - 124, nameW, 28, 24,
					g.palette.gold, Align.center);
			g.text(glue(data.getName(), ""), b.contentX, (b.contentY + b.contentH) - 92, nameW, 50, 40,
					g.palette.text, Align.center);
		}
	}

	private static String upper(final String glueText) {
		return GlueText.plain(glueText).toUpperCase(Locale.ROOT);
	}

	/** A line in small capitals made as small as its box asks, never cut. */
	private void wholeCaps(final String text, final float x, final float y, final float w, final float h,
			final float size, final int colour) {
		final float natural = this.gui.smallCapsWidth(text, size);
		// Letters are drawn for whole pixels, so a size smaller by the missing share can still be a little too wide.
		this.gui.smallCaps(text, x, y, w, h, natural <= w ? size : (size * w * 0.96f) / natural, colour, Align.left);
	}

	/** The size a text in small capitals is set in to fit the width: the size given, or smaller when it is too wide. */
	private float fittedCaps(final String text, final float size, final float width) {
		final float natural = this.gui.smallCapsWidth(text, size);
		return natural <= width ? size : Math.max(size * 0.6f, (size * width) / natural);
	}

	/** The text size at most this one at which a line fits a width. */
	private float fitted(final String text, final float size, final float width) {
		return FittedLine.size(this.gui, text, width, size, 0.6f);
	}

	/**
	 * The Reforged campaign screen's left side: the shield of the campaign version, the campaign's header and name,
	 * and under the name one bar with the version and difficulty menus and the button to the saved games. Gives the
	 * height of the name's middle.
	 */
	/** The campaign block; after a mission Continue stands in place of the version and difficulty menus. */
	private float campaignBlock(final CampaignCatalog.Entry entry, final CampaignMenuData data,
			final GameResult result) {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final boolean t = b.tablet;
		// A custom campaign has one version of its maps.
		final boolean versions = this.campaigns.catalog.hasReforgedMaps() && !entry.isCustom();
		final String profile = this.profiles.current();
		// The parts are Reforged's own, whatever their single list.
		final int version = !entry.getParts().isEmpty() ? 0
				: !versions || LaunchRequest.CAMPAIGN_MAPS_CLASSIC.equals(this.profiles.campaignMaps(profile))
				? 1
				: 0;
		final float shield = t ? 176 : 84;
		// A campaign of parts is lettered as in the game: a heading as large as the name, both in small capitals.
		final boolean own = !entry.getParts().isEmpty();
		final float nameSize = t ? 60 : 30;
		final float headerSize = own ? nameSize : t ? 46 : 22;
		final float menuH = t ? 98 : 72;
		final float gap = t ? 12 : 6;
		final float left = b.contentX + (t ? 24 : 0);
		final float right = listX() - (t ? 48 : 16);
		final float y = b.contentY + ((b.contentH - shield - gap - menuH) * 0.5f);
		final boolean definitive = own && this.art.has(SkinArt.VERSION_DEFINITIVE);
		g.image(definitive ? SkinArt.VERSION_DEFINITIVE
				: version == 0 ? SkinArt.VERSION_REFORGED : SkinArt.VERSION_CLASSIC, left, y, shield, shield);
		if (definitive) {
			// The game letters the shield itself.
			g.bold(true);
			final String word = glue("DEFINITIVE");
			final float size = shield * 0.11f;
			final float natural = g.smallCapsWidth(word, size);
			g.smallCaps(word, left, y + (shield * 0.11f), shield, shield * 0.16f,
					natural <= (shield * 0.6f) ? size : (size * shield * 0.6f) / natural, g.palette.text, Align.center);
			g.bold(false);
		}
		if (!entry.isCustom() && g.over(left, y, right - left, shield)) {
			g.tip(s(versions ? "launcher_campaign_maps_tip" : "launcher_campaign_maps_missing_tip"));
		}
		final float tx = left + shield + (t ? 20 : 10);
		final float textW = right - tx;
		if (own) {
			g.bold(true);
			wholeCaps(glue(data.getHeader(), data.getHeader()), tx, y + (shield * 0.06f), textW, shield * 0.4f,
					headerSize, g.palette.gold);
			g.bold(false);
			wholeCaps(glue(data.getName(), data.getName()), tx, y + (shield * 0.48f), textW, shield * 0.46f, nameSize,
					g.palette.text);
		}
		else {
			final String header = upper(glue(data.getHeader(), data.getHeader()));
			final String name = upper(glue(data.getName(), data.getName()));
			g.text(header, tx, y + (shield * 0.06f), textW, shield * 0.4f, fitted(header, headerSize, textW),
					g.palette.gold, Align.left);
			g.text(name, tx, y + (shield * 0.48f), textW, shield * 0.46f, fitted(name, nameSize, textW), g.palette.text,
					Align.left);
		}
		final float menuY = y + shield + gap;
		final float text = t ? 32 : 22;
		final float folderW = t ? 120 : 84;
		final float difficultyW = t ? 300 : 150;
		float mx = tx;
		if (result != null) {
			final float continueW = t ? 340 : 170;
			final String button = CampaignResult.buttonLabel(result);
			if (g.button("continue", upper(GlueText.plain(glue(button))), mx, menuY, continueW, menuH, text,
					Gui.TONE_NORMAL)) {
				playClick();
				continueAfter(entry, result);
			}
			mx += continueW + gap;
		}
		else {
			if (versions) {
				final float versionW = t ? 400 : 170;
				g.dropdown("version", glueList(LauncherKeys.CAMPAIGN_MAPS, 1), version, mx, menuY, versionW, menuH,
						text, true, null,
						choice -> this.profiles.setCampaignMaps(profile, LauncherKeys.CAMPAIGN_MAPS[choice][0]));
				mx += versionW + gap;
			}
			if (entry.isVariableDifficulty()) {
				final String current = this.preferences.getString(LauncherKeys.KEY_DIFFICULTY,
						LauncherKeys.DIFFICULTIES[0][0]);
				int selected = 0;
				for (int i = 0; i < LauncherKeys.DIFFICULTIES.length; i++) {
					if (LauncherKeys.DIFFICULTIES[i][0].equals(current)) {
						selected = i;
					}
				}
				g.dropdown("difficulty", glueList(LauncherKeys.DIFFICULTIES, 1), selected, mx, menuY, difficultyW,
						menuH, text, true, null, choice -> this.preferences.edit()
								.putString(LauncherKeys.KEY_DIFFICULTY, LauncherKeys.DIFFICULTIES[choice][0]).apply());
				mx += difficultyW + gap;
			}
		}
		if (g.button("saves", "", mx, menuY, folderW, menuH, text, Gui.TONE_NORMAL)) {
			playClick();
			showPage(Page.LOAD);
		}
		if (g.over(mx, menuY, folderW, menuH)) {
			g.tip(GlueText.plain(glue("KEY_LOAD_SAVED_GAME")));
		}
		final float icon = menuH * 0.5f;
		g.image(SkinArt.ICON_FOLDER_GOLD, mx + ((folderW - icon) / 2), menuY + ((menuH - icon) / 2), icon, icon);
		return y + (shield * 0.5f);
	}

	/**
	 * After a campaign mission, as on the Reforged campaign screen: the campaign with Continue on the left, the
	 * campaign's banner with the mission's result on the right.
	 */
	private void resultPage(final CampaignCatalog.Entry entry, final GameResult result) {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final boolean t = b.tablet;
		final CampaignCatalog.Part part = resultPart(entry, result);
		campaignBlock(entry, part != null ? part.getData() : entry.getData(), result);
		final float centre = listX() + ((t ? 924 : 600) / 2f);
		final String name = missionName(entry, result);
		// A name wider than the banner goes on in a second line, which moves what follows.
		final CampaignResult.Layout first = new CampaignResult.Layout(centre, b.width, b.height);
		g.bold(true);
		final List<String> nameLines = CampaignResult.nameLines(GlueText.plain(name),
				line -> g.smallCapsWidth(line, first.nameSize), first.contentW);
		final CampaignResult.Layout l = new CampaignResult.Layout(centre, b.width, b.height, nameLines.size());
		// The banner falls in with its title; the numbers, the mission and the difficulty fade in after it.
		if (this.resultShown != result) {
			this.resultShown = result;
			this.resultSince = System.nanoTime();
		}
		final long elapsed = animated() ? (System.nanoTime() - this.resultSince) / 1_000_000L
				: ResultMotion.totalMillis();
		final float fall = ResultMotion.bannerOffset(elapsed) * l.h;
		final float shown = ResultMotion.contentAlpha(elapsed);
		g.image(CampaignResult.banner(part != null ? part.getBannerSection() : entry.getSection()), l.x, l.bannerY + fall, l.w, l.h);
		final String title = CampaignResult.title(result);
		g.smallCaps(glue(title), l.contentX, l.titleY + fall, l.contentW, l.titleH, l.titleSize,
				0xFFFFFFFF, Align.center);
		for (final float dividerY : l.dividerY) {
			g.image(SkinArt.RESULT_DIVIDER, l.dividerX, dividerY, l.dividerW, l.dividerH, shown);
		}
		for (int i = 0; i < CampaignResult.ROWS.length; i++) {
			final String[] row = CampaignResult.ROWS[i];
			final int[] numbers = CampaignResult.numbers(result.score, i);
			final float y = l.rowY[i];
			g.image(row[0], l.iconX, y, l.icon, l.icon, shown);
			g.bold(true);
			g.text(upper(glue(row[1])), l.detailsX, y + l.headingY, l.columnW * 2, l.headingH, l.headingSize,
					faded(CampaignResult.HEADING_GOLD, shown), Align.left);
			// The labels and numbers are set in the lighter weight.
			g.bold(false);
			final String[] labels = { glue("SCORE"), glue(row[2]) };
			for (int c = 0; c < 2; c++) {
				final float x = l.detailsX + (c * l.columnW);
				g.smallCaps(labels[c], x, y + l.labelY, l.columnW, l.labelH, l.labelSize,
						faded(CampaignResult.LABEL_GREY, shown), Align.left);
				g.text(Integer.toString(numbers[c]), x, y + l.valueY, l.columnW, l.valueH, l.valueSize,
						faded(0xFFFFFFFF, shown), Align.left);
			}
		}
		g.bold(true);
		for (int i = 0; i < nameLines.size(); i++) {
			g.smallCaps(nameLines.get(i), l.contentX, l.nameY + (i * l.nameStep), l.contentW, l.nameH,
					fittedCaps(nameLines.get(i), l.nameSize, l.contentW), faded(0xFFFFFFFF, shown), Align.center);
		}
		g.bold(false);
		g.text(result.playTime(), l.contentX, l.durationY, l.contentW, l.durationH, l.durationSize,
				faded(CampaignResult.HEADING_GOLD, shown), Align.center);
		final String[] difficulty = CampaignResult.difficulty(result.difficulty);
		if (difficulty != null) {
			g.smallCaps(glue(difficulty[1]), l.contentX, l.difficultyY, l.contentW, l.difficultyH,
					l.difficultySize, faded(CampaignResult.LABEL_GREY, shown), Align.center);
			g.image(difficulty[0], l.difficultyIconX, l.difficultyIconY, l.difficultyIcon, l.difficultyIcon, shown);
		}
		g.bold(false);
	}

	/** A colour with its opacity scaled. */
	private static int faded(final int argb, final float alpha) {
		return (Math.round(((argb >>> 24) & 0xFF) * alpha) << 24) | (argb & 0xFFFFFF);
	}

	/**
	 * After a campaign mission on the classic skin: the same result and Continue as the Reforged one, in a panel of the
	 * classic frame where the mission list stands, the campaign's name under the scene.
	 */
	private void classicResultPage(final CampaignCatalog.Entry entry, final GameResult result) {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final boolean t = b.tablet;
		final CampaignCatalog.Part part = resultPart(entry, this.campaignResult);
		classicName(part != null ? part.getData() : entry.getData());
		final float bottom = t ? b.contentY + b.contentH : b.height - 8;
		final CampaignResult.ClassicLayout l = new CampaignResult.ClassicLayout(listX(), b.contentY, t ? 924 : 600,
				bottom - b.contentY, b.pageFrame, b.buttonH);
		g.panel(l.x, l.y, l.w, l.h, b.pageFrame);
		final String title = CampaignResult.title(result);
		g.text(glue(title), l.contentX, l.titleY, l.contentW, l.titleH, l.titleSize, g.palette.gold,
				Align.center);
		for (final float lineY : l.lineY) {
			final int line = g.palette.line;
			final float half = l.contentW / 2;
			g.gradient(l.contentX, lineY, half, l.lineH, line & 0x00FFFFFF, line, false);
			g.gradient(l.contentX + half, lineY, half, l.lineH, line, line & 0x00FFFFFF, false);
		}
		for (int i = 0; i < CampaignResult.ROWS.length; i++) {
			final String[] row = CampaignResult.ROWS[i];
			final int[] numbers = CampaignResult.numbers(result.score, i);
			final float y = l.rowY[i];
			final String heading = glue(row[1]);
			g.text(heading, l.contentX, y, l.headingW, l.rowH, fitted(GlueText.plain(heading), l.headingSize,
					l.headingW), g.palette.gold, Align.left);
			final String[] labels = { glue("SCORE"), glue(row[2]) };
			for (int c = 0; c < 2; c++) {
				g.text(labels[c], l.columnX[c], y + l.labelY, l.columnW, l.labelH, l.labelSize, g.palette.text2,
						Align.left);
				g.text(Integer.toString(numbers[c]), l.columnX[c], y + l.valueY, l.columnW, l.valueH, l.valueSize,
						g.palette.text, Align.left);
			}
		}
		final String name = missionName(entry, result);
		g.text(name, l.contentX, l.nameY, l.contentW, l.nameH, fitted(GlueText.plain(name), l.nameSize, l.contentW),
				g.palette.text, Align.center);
		g.text(result.playTime(), l.contentX, l.durationY, l.contentW, l.durationH, l.durationSize, g.palette.gold,
				Align.center);
		final String[] difficulty = CampaignResult.difficulty(result.difficulty);
		if (difficulty != null) {
			g.text(glue(difficulty[1]), l.contentX, l.difficultyY, l.contentW, l.difficultyH,
					l.difficultySize, g.palette.text2, Align.center);
		}
		final String button = CampaignResult.buttonLabel(result);
		if (g.button("continue", GlueText.plain(glue(button)), l.buttonX, l.buttonY, l.buttonW, l.buttonH,
				b.buttonText, Gui.TONE_NORMAL)) {
			playClick();
			continueAfter(entry, result);
			return;
		}
	}

	/** The played mission's name as the list has it, else the map's own name. */
	private String missionName(final CampaignCatalog.Entry entry, final GameResult result) {
		final String listed = playedName(entry, result);
		return listed.isEmpty() ? result.mapName : listed;
	}

	/** The mission's name as the campaign list has it (a map names itself by its file), else empty. */
	private String playedName(final CampaignCatalog.Entry entry, final GameResult result) {
		final int played = CampaignResult.playedMission(this.campaigns.catalog, entry, result.map);
		if (played < 0) {
			return "";
		}
		final CampaignMission mission = entry.getMissions(true).get(played);
		return glue(mission.getMissionName(), mission.getMissionName());
	}

	/** Continue after a mission: the next mission after a victory, the same one after a loss, else the chapters. */
	private void continueAfter(final CampaignCatalog.Entry entry, final GameResult result) {
		final int next = CampaignResult.continueMission(this.campaigns.catalog, entry, this.campaigns.progress, result,
				reforgedMaps(entry));
		this.campaignResult = null;
		if (next >= 0) {
			launchMission(entry, next, Page.MISSIONS);
		}
	}

	private void addCinematic(final List<Object[]> rows, final CampaignMission cinematic) {
		if ((cinematic != null) && this.campaigns.hasMovie(cinematic)) {
			rows.add(new Object[] { cinematic, null });
		}
	}

	/** The plate under a pointed campaign or chapter row; its bevelled end stands clear of the arrow or icon. */
	private void rowPlate(final float x, final float y, final float w, final float rowH) {
		final float reach = LauncherBoard.rowReach(rowH);
		this.gui.image(this.art.image(SkinArt.ROW_HIGHLIGHT), x - reach, y, w + reach, rowH, 0.5f);
	}

	/** A Reforged chapter row: its icon (cinematic, won or not yet), the chapter's kind in gold and its name. */
	private boolean chapterRow(final Object id, final CampaignMission mission, final boolean chosen, final String icon,
			final boolean underHeader, final MapIssue issue, final boolean part, final float x, final float y,
			final float w, final float rowH) {
		final Gui g = this.gui;
		final int state = g.hit(id, x, y, w, rowH);
		if ((state & Gui.HOVER) != 0) {
			rowPlate(x, y, w, rowH);
		}
		final float a = rowH * 0.62f;
		final boolean muted = issue != MapIssue.NONE;
		final float alpha = muted ? 0.5f : 1;
		g.image(icon, x + (rowH * 0.12f), y + ((rowH - a) / 2), a, a, alpha);
		final float tx = (rowH * 0.24f) + a;
		final String header = muted ? s(issue.tag) : underHeader ? "" : glue(mission.getHeader(), mission.getHeader());
		final String name = glue(mission.getMissionName(), mission.getMissionName());
		if (part) {
			wholeCaps(header, x + tx, y + (rowH * 0.12f), w - tx, rowH * 0.3f, rowH * 0.22f, g.palette.gold);
			wholeCaps(name, x + tx, y + (header.isEmpty() ? rowH * 0.29f : rowH * 0.42f), w - tx, rowH * 0.42f,
					rowH * 0.32f, chosen ? g.palette.gold : g.palette.text);
			return (state & Gui.CLICK) != 0;
		}
		if (!header.isEmpty()) {
			g.text(header, x + tx, y + (rowH * 0.12f), w - tx, rowH * 0.3f, rowH * 0.22f,
					muted ? Gui.muted(g.palette.gold) : g.palette.gold, Align.left);
		}
		final int nameColour = chosen ? g.palette.gold : g.palette.text;
		final boolean cut = g.text(name, x + tx, y + (header.isEmpty() ? rowH * 0.29f : rowH * 0.42f), w - tx,
				rowH * 0.42f, rowH * 0.32f,
				muted ? Gui.muted(nameColour) : nameColour, Align.left);
		if (cut && ((state & Gui.HOVER) != 0)) {
			g.tip(GlueText.plain(name));
		}
		return (state & Gui.CLICK) != 0;
	}

	private void playMovies(final List<String> names) {
		stopMusic();
		this.playingMovie = true;
		stopRenderer();
		disposeCursor();
		final List<com.etheller.warsmash.movie.Movie> movies = Movies.find(this.data, names,
				Gdx.graphics.getWidth());
		Movies.play(movies, () -> Gdx.app.postRunnable(() -> {
			this.playingMovie = false;
			this.game.setScreen(this);
			startRenderer();
			updateMusic();
		}));
	}

	private MapIssue missionIssue(final CampaignCatalog.Entry entry, final int mission) {
		return this.campaigns.issue(entry, mission, this.profiles.campaignMaps(this.profiles.current()));
	}

	/** Whether the current profile plays the Reforged campaign maps, whose mission lists the pages show. */
	private boolean reforgedMaps() {
		return this.campaigns.reforgedMaps(this.profiles.campaignMaps(this.profiles.current()));
	}

	private boolean reforgedMaps(final CampaignCatalog.Entry entry) {
		return this.campaigns.reforgedMaps(entry, this.profiles.campaignMaps(this.profiles.current()));
	}

	/** The part whose mission was played, null for a campaign without parts. */
	private CampaignCatalog.Part resultPart(final CampaignCatalog.Entry entry, final GameResult result) {
		return entry.partOfButton(CampaignResult.playedMission(this.campaigns.catalog, entry, result.map));
	}

	/** The part that was played is the one whose missions follow the result, whichever was shown before the game. */
	private void showPartPlayed(final CampaignCatalog.Entry entry, final GameResult result) {
		final int stored = this.preferences.getInt(LauncherKeys.KEY_CAMPAIGN_PART, -1);
		final int part = CampaignChoice.partPlayed(entry,
				CampaignResult.playedMission(this.campaigns.catalog, entry, result.map), stored);
		if (part != stored) {
			this.preferences.edit().putInt(LauncherKeys.KEY_CAMPAIGN_PART, part).apply();
		}
	}

	private void launchMission(final CampaignCatalog.Entry entry, final int mission, final Page returnPage) {
		final MapIssue issue = missionIssue(entry, mission);
		if (issue != MapIssue.NONE) {
			this.messageTitle = s("game_not_started");
			this.messageLine = s(issue.message);
			this.dialog = Dialog.MESSAGE;
			return;
		}
		this.preferences.edit().putInt(LauncherKeys.KEY_CAMPAIGN, entry.getNumber())
				.putString(LauncherKeys.KEY_CUSTOM_CAMPAIGN, CampaignChoice.customChoice(entry))
				.putInt(LauncherKeys.KEY_MISSION, mission)
				.putInt(LauncherKeys.KEY_CAMPAIGN_PART, entry.getParts().indexOf(entry.partOfButton(mission))).apply();
		launchGame(this.campaigns.mission(entry, mission,
				this.profiles.campaignMaps(this.profiles.current()),
				this.preferences.getString(LauncherKeys.KEY_DIFFICULTY, LauncherKeys.DIFFICULTIES[0][0])), returnPage);
	}

	// ---------------------------------------------------------------- Custom Games

	/** The room of a map's fact behind its name, on the Custom Games page of a large window. */
	static float mapFactRoom(final LauncherBoard b) {
		return b.contentW - 656 - 536 - 490 - b.pageFrame - MAP_FACT_X;
	}

	private static final float MAP_FACT = 30;
	/** The size of a fact on the lines under its name. */
	static final float MAP_FACT_WRAPPED = 24;
	static final float MAP_FACT_X = 279;
	static final float MAP_FACT_ROW = 46;
	private static final float MAP_FACT_TALLEST = 150;

	/** A fact gets smaller before it is cut: a map's size without its end says nothing. */
	static float mapFactSize(final QuestionLayout.Measure measure, final String fact, final LauncherBoard b) {
		return FittedLine.line(measure, fact, mapFactRoom(b), MAP_FACT).size;
	}

	/**
	 * The height of a fact's row: the players a map suggests are a text its author wrote, which stands on lines of its
	 * own under its name where the room behind that is too small.
	 */
	static float mapFactRow(final QuestionLayout.Measure measure, final String fact, final LauncherBoard b) {
		final float room = mapFactRoom(b);
		if (measure.width(fact, mapFactSize(measure, fact, b)) <= room) {
			return MAP_FACT_ROW;
		}
		return Math.min(MAP_FACT_TALLEST,
				MAP_FACT_ROW + measure.height(fact, MAP_FACT_X + room, MAP_FACT_WRAPPED) + (MAP_FACT_WRAPPED / 2));
	}

	/** Draws a map's facts under each other and gives back what they take more than a line each. */
	private float mapFacts(final String[][] facts, final float x, final float top) {
		final Gui g = this.gui;
		final float room = mapFactRoom(this.board);
		float y = top;
		for (final String[] fact : facts) {
			final float row = mapFactRow(g, fact[1], this.board);
			g.text(fact[0], x, y, 270, MAP_FACT_ROW, MAP_FACT, g.palette.gold, Align.left);
			if (row > MAP_FACT_ROW) {
				g.lines(fact[1], x, y + MAP_FACT_ROW, MAP_FACT_X + room, row - MAP_FACT_ROW, MAP_FACT_WRAPPED,
						g.palette.text, Align.left);
			}
			else {
				g.text(fact[1], x + MAP_FACT_X, y, room, row, mapFactSize(g, fact[1], this.board), g.palette.text, Align.left);
			}
			y += row;
		}
		return y - top - (facts.length * MAP_FACT_ROW);
	}

	private void customPage() {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final boolean t = b.tablet;
		final float pf = b.pageFrame;
		final float listW = t ? 620 : 420;
		g.panel(b.contentX, b.contentY, listW, b.contentH, pf);
		final float rowH = t ? 112 : 96;
		final float lx = b.contentX + pf + 8;
		final float ly = b.contentY + pf + 12;
		final float lw = listW - (2 * pf) - 16;
		final float lh = b.contentH - (2 * pf) - 24;
		if (this.maps == null) {
			g.text(s("game_loading_list"), lx, ly, lw, rowH, b.body, g.palette.text2, Align.left);
		}
		else {
			mapList(lx, ly, lw, lh, rowH);
		}
		final GameCatalog.MapDetails details = this.mapDetails;
		if (t) {
			final float rx = b.contentX + 656;
			final float mw = b.contentW - 656 - 536;
			final float ax = rx + mw + 36;
			g.panel(rx, b.contentY, mw, 620, pf);
			if (details != null) {
				g.fill(rx + pf + 6, b.contentY + pf + 7, 398, 398, 0xFF555555);
				g.fill(rx + pf + 9, b.contentY + pf + 10, 392, 392, 0xFF000000);
				g.image(this.minimap != null ? this.minimap : this.art.image(SkinArt.MINIMAP_UNKNOWN), rx + pf + 9,
						b.contentY + pf + 10, 392, 392);
				final float tx = rx + 480;
				g.text(mapTitle(details), tx, b.contentY + 50, mw - 490 - pf, 60, 42, g.palette.text, Align.left);
				final String[][] facts = { { glue("SUGGESTED_PLAYERS"), details.suggested },
					{ glue("MAP_SIZE"), details.size }, { glue("TILESET"), details.tileset } };
				final float more = mapFacts(facts, tx, b.contentY + 118);
				g.lines(details.description, tx, b.contentY + 279 + more, (rx + mw) - pf - 20 - tx, 300 - more, 27,
						g.palette.text2, Align.left);
			}
			g.panel(ax, b.contentY, 500, 620, pf);
			advancedOptions(ax + 44, b.contentY + 46, 420, 82, 48, 27, 34);
			final float sy = b.contentY + 656;
			final float sw = b.contentW - 656;
			g.panel(rx, sy, sw, b.contentH - 656, pf);
			if (details != null) {
				slotRows(details, rx + pf + 11, sy, sw - (2 * (pf + 11)), b.contentH - 656, 130, 154, 38, 28);
			}
		}
		else {
			final float rx = b.contentX + 430;
			final float rw = b.contentW - 430;
			g.panel(rx, b.contentY, rw, 120, pf);
			if (details != null) {
				g.image(this.minimap != null ? this.minimap : this.art.image(SkinArt.MINIMAP_UNKNOWN), (rx + pf) - 6,
						b.contentY + 16, 88, 88);
				g.text(mapTitle(details), rx + pf + 100, b.contentY + 14, rw - 140, 44, 28, g.palette.text, Align.left);
				g.text(details.facts(details.suggested), rx + pf + 100, b.contentY + 56, rw - 140, 32, 20,
						g.palette.text, Align.left);
			}
			g.panel(rx, b.contentY + 132, rw, b.contentH - 132, pf);
			if (details != null) {
				slotRows(details, rx + pf, b.contentY + 132 + 20, rw - (2 * pf), b.contentH - 152, 80, 96, 22, 0);
			}
			final float[] advanced = b.actionSlot(1);
			if (this.gui.button("advanced", s("game_advanced"), advanced[0], b.backY, advanced[1], b.backH, 30,
					details == null ? Gui.TONE_OFF : Gui.TONE_NORMAL)) {
				this.dialog = Dialog.ADVANCED;
			}
		}
		if (t) {
			final GameCatalog.MapEntry chosen = chosenEntry();
			final float[] delete = b.actionSlot(1);
			if (g.button("delete", glue("DELETE"), delete[0], b.backY, delete[1], b.backH, 36,
					(chosen == null) || !imported(chosen) ? Gui.TONE_OFF
							: this.art.reforged ? Gui.TONE_DANGER : Gui.TONE_NORMAL)) {
				askDeleteMap(chosen);
			}
		}
		final float[] start = b.actionSlot(2);
		if (g.button("start", glue("KEY_START_GAME"), start[0], b.backY, start[1], b.backH, t ? 36 : 30,
				details == null ? Gui.TONE_OFF : this.art.reforged ? Gui.TONE_CONFIRM : Gui.TONE_DOWN)) {
			startCustom();
		}
	}

	private GameCatalog.MapEntry chosenEntry() {
		if (this.maps != null) {
			final String chosen = CampaignChoice.chosenMap(this.preferences.getString(LauncherKeys.KEY_MAP, null),
					this.maps);
			for (final GameCatalog.MapEntry entry : this.maps) {
				if (entry.path.equals(chosen)) {
					return entry;
				}
			}
		}
		return null;
	}

	private GameCatalog.MapEntry importedAsked;
	private boolean importedAnswer;
	private GameCatalog.MapEntry deletedMap;

	/** Whether the player imported the map; the disk is asked once for a map of the list, not in every frame. */
	private boolean imported(final GameCatalog.MapEntry entry) {
		if (entry != this.importedAsked) {
			this.importedAsked = entry;
			this.importedAnswer = CustomContent.importedMap(customFolder(), entry.path) != null;
		}
		return this.importedAnswer;
	}

	private void askDeleteMap(final GameCatalog.MapEntry entry) {
		this.deletedMap = entry;
		this.dialog = Dialog.DELETE_MAP;
	}

	private void deleteMap(final GameCatalog.MapEntry entry) {
		final File file = CustomContent.importedMap(customFolder(), entry.path);
		if (file == null) {
			readMaps();
			return;
		}
		this.disk.run(() -> {
			final boolean deleted = CustomContent.deleteMap(file);
			if (!deleted) {
				LauncherLog.w("Unable to delete " + file);
			}
			return deleted;
		}, deleted -> {
			if (Boolean.TRUE.equals(deleted)) {
				mapDeleted(entry.path);
			}
			else {
				showMessage(glue("DELETE"), this.strings.get("game_delete_failed", file.getName()));
			}
		});
	}

	private CampaignCatalog.Entry deletedCampaign;

	private void deleteCampaign(final CampaignCatalog.Entry entry) {
		final File file = entry.getCustomFile();
		final File root = customFolder();
		this.disk.run(() -> CustomCampaigns.delete(root, file), deleted -> {
			if (Boolean.TRUE.equals(deleted)) {
				readCampaigns();
			}
			else {
				showMessage(glue("DELETE"), this.strings.get("game_delete_failed", file.getName()));
			}
		});
	}

	private void mapDeleted(final String path) {
		final String chosen = this.maps == null ? null : MapFolders.chosenAfter(this.maps, path, CampaignChoice
				.chosenMap(this.preferences.getString(LauncherKeys.KEY_MAP, null), this.maps));
		this.preferences.edit().putString(LauncherKeys.KEY_MAP, chosen)
				.putString(LauncherKeys.KEY_MAP_FOLDER, MapFolders.idOf(path)).remove(CustomGame.slotsKey(path)).apply();
		readMaps();
	}

	String mapTitle(final GameCatalog.MapDetails details) {
		final int players = CampaignChoice.players(details);
		final String gold = String.format(Locale.ROOT, "|c%08X", this.gui.palette.gold);
		return (players > 0 ? gold + players + "|r " : "") + details.name;
	}

	boolean lanMapList;
	private String shownChosenMap;
	private List<MapFolders.Row> folderRows;
	private String folderRowsOf;
	private MapFolders.Folder folderRowsTree;
	private MapFolders.Folder openFolder;
	/** What the map lists are narrowed to; the lists of a custom game and of a LAN game share it, as they do the map. */
	private final MapFilter mapFilter = new MapFilter();
	private final StringBuilder mapSearch = new StringBuilder();

	private void clearMapFilter() {
		this.mapSearch.setLength(0);
		this.mapFilter.clear();
	}

	/** The rows of the open folder of this list, made again when the folder, the list or the maps changed. */
	private List<MapFolders.Row> folderRows(final String chosen) {
		final String key = this.lanMapList ? LauncherKeys.KEY_LAN_MAP_FOLDER : LauncherKeys.KEY_MAP_FOLDER;
		final MapFolders.Folder tree = this.catalog.mapFolders();
		final MapFolders.Folder open = MapFolders.open(tree, this.preferences.getString(key, null), chosen);
		final String of = key + "|" + open.id + "|" + this.mapFilter.changes();
		if ((this.folderRows == null) || (tree != this.folderRowsTree) || !of.equals(this.folderRowsOf)) {
			this.folderRows = this.mapFilter.rows(tree, open);
			this.folderRowsTree = tree;
			this.folderRowsOf = of;
		}
		this.openFolder = open;
		return this.folderRows;
	}

	private static float folderRowH(final MapFolders.Row row, final float rowH) {
		switch (row.kind) {
		case PATH:
			return rowH * 0.55f;
		default:
			return rowH;
		}
	}

	/**
	 * A folder row of a map list: the way down to the open folder, the way up, or a folder with the number of what is in
	 * it. Answers the folder to go to when it was clicked, else null.
	 *
	 * @param open the id of the open folder
	 */
	private String folderRow(final MapFolders.Row item, final String open, final float x, final float y, final float w,
			final float rowH) {
		return folderRow(item, open, x, y, w, rowH, 0);
	}

	/** @param reach how far the hover plate reaches left of the row */
	private String folderRow(final MapFolders.Row item, final String open, final float x, final float y, final float w,
			final float rowH, final float reach) {
		final Gui g = this.gui;
		final float h = folderRowH(item, rowH);
		final float line = Math.min(rowH * 0.86f, 84);
		final float icon = line * 0.82f;
		final boolean way = item.kind == MapFolders.Kind.PATH;
		final boolean openOne = way && item.target.equals(open);
		final float markSize = way ? h * 0.7f : icon;
		final float indent = (this.board.tablet ? 18 : 12) * item.indent;
		final int state = openOne ? 0 : g.hit("folder" + item.kind + item.target, x, y, w, h);
		if ((state & Gui.HOVER) != 0) {
			g.image(this.art.image(SkinArt.ROW_HIGHLIGHT), x - reach, y, w + reach, h, 0.5f);
		}
		final float markY = y + ((h - markSize) / 2);
		if (this.art.has(SkinArt.ICON_FOLDER)) {
			g.image(SkinArt.ICON_FOLDER, x + 8 + indent, markY, markSize, markSize);
		}
		else {
			g.folderMark(x + 8 + indent, markY, markSize, openOne);
		}
		final String label = item.kind == MapFolders.Kind.UP ? s("game_map_folder_up") : item.title;
		final float countW = item.count >= 0 ? line * 1.1f : 0;
		final float edge = (this.board.tablet ? 14 : 8) + 14;
		final float textX = x + 8 + indent + markSize + 16;
		final boolean cut = g.text(label, textX, y, w - (textX - x) - countW - edge, h,
				way || (item.kind == MapFolders.Kind.UP) ? line * 0.46f : line * 0.56f,
				item.kind == MapFolders.Kind.UP ? g.palette.text2 : way && !openOne ? g.palette.gold : g.palette.text,
				Align.left);
		if (item.count >= 0) {
			g.text(Integer.toString(item.count), (x + w) - countW - edge, y, countW, h, line * 0.4f,
					g.palette.text2, Align.right);
		}
		if (cut && ((state & Gui.HOVER) != 0)) {
			g.tip(GlueText.plain(label));
		}
		if ((state & Gui.CLICK) != 0) {
			playClick();
			return item.target;
		}
		return null;
	}

	/** The search field and the players menu over a map list; answers how much of its place they take. */
	private float mapFilterBar(final float x, final float y, final float w) {
		final Gui g = this.gui;
		final boolean t = this.board.tablet;
		final float h = t ? 80 : 72;
		final float menuW = t ? 190 : 140;
		final float size = t ? 32 : 24;
		final int before = this.mapFilter.changes();
		g.field("mapFilter", this.mapSearch, x, y, w - menuW - 8, h, size, 60, s("mapdl_search"));
		this.mapFilter.setText(this.mapSearch.toString());
		final int[] choices = this.mapFilter.playerChoices(this.maps);
		g.dropdown("mapPlayers", MapFilter.playerLabels(choices, glue("PLAYERS")), this.mapFilter.chosenPlayers(choices),
				(x + w) - menuW, y, menuW, h, size, true, null, choice -> {
					this.mapFilter.setPlayers(choices[choice]);
					g.toTop("maps");
				});
		if (this.mapFilter.changes() != before) {
			g.toTop("maps");
		}
		return h + (t ? 12 : 6);
	}

	void mapList(final float x, final float barY, final float w, final float allH, final float rowH) {
		final Gui g = this.gui;
		final float barH = mapFilterBar(x, barY, w);
		final float y = barY + barH;
		final float h = allH - barH;
		final String chosen = CampaignChoice.chosenMap(this.preferences.getString(LauncherKeys.KEY_MAP, null),
				this.maps);
		// The open folder: the way down to it, the way up, its folders, its maps, then the files of it that are not maps.
		final List<MapFolders.Row> lines = folderRows(chosen);
		float contentH = this.lanMapList ? 0 : 2 * rowH;
		float chosenTop = -1;
		for (final MapFolders.Row line : lines) {
			if ((line.kind == MapFolders.Kind.SKIPPED) && this.lanMapList) {
				continue;
			}
			if ((line.map != null) && line.map.path.equals(chosen)) {
				chosenTop = contentH;
			}
			contentH += folderRowH(line, rowH);
		}
		// A map chosen elsewhere (an import) is brought into view once.
		if ((chosenTop >= 0) && !chosen.equals(this.shownChosenMap)) {
			g.reveal("maps", chosenTop, rowH, h);
		}
		this.shownChosenMap = chosen;
		final float offset = g.beginList("maps", x, y, w, h, contentH);
		float rowY = y - offset;
		final float line = Math.min(rowH * 0.86f, 84);
		final float icon = line * 0.82f;
		if (!this.lanMapList) {
			final int importState = g.hit("importMap", x, rowY, w, rowH);
			if ((importState & Gui.HOVER) != 0) {
				g.image(this.art.image(SkinArt.ROW_HIGHLIGHT), x, rowY, w, rowH, 0.5f);
			}
			g.fittedText(s("game_import_map"), x + 8 + 24, rowY, w - 40, rowH, line * 0.56f, g.palette.gold, Align.left);
			if ((importState & Gui.CLICK) != 0) {
				playClick();
				importMap();
			}
			rowY += rowH;
			final int getState = g.hit("getMaps", x, rowY, w, rowH);
			if ((getState & Gui.HOVER) != 0) {
				g.image(this.art.image(SkinArt.ROW_HIGHLIGHT), x, rowY, w, rowH, 0.5f);
			}
			g.fittedText(s("game_get_maps"), x + 8 + 24, rowY, w - 40, rowH, line * 0.56f, g.palette.gold, Align.left);
			if ((getState & Gui.CLICK) != 0) {
				playClick();
				this.mapsPage.open();
			}
			rowY += rowH;
		}
		String goTo = null;
		for (final MapFolders.Row item : lines) {
			final float itemH = folderRowH(item, rowH);
			if (item.kind == MapFolders.Kind.SKIPPED) {
				if (this.lanMapList) {
					continue;
				}
				if (!g.inView(rowY, itemH)) {
					rowY += itemH;
					continue;
				}
				final MapListCache.Skipped skip = item.left;
				final String reason = s(skip.problem == MapListCache.Problem.UNREADABLE ? "game_map_problem_unreadable"
						: "game_map_problem_information");
				g.text("!", x + 8, rowY + ((rowH - icon) / 2), icon, icon, icon * 0.5f, g.palette.gold, Align.center);
				final boolean cutFile = namedWithReason(item.title, reason, x + 8 + icon + 24, rowY, w - icon - 40, rowH);
				if (cutFile && g.over(x, rowY, w, rowH)) {
					g.tip(item.title + "\n" + reason);
				}
				rowY += itemH;
				continue;
			}
			if (item.map == null) {
				final String target = folderRow(item, this.openFolder.id, x, rowY, w, rowH);
				if (target != null) {
					goTo = target;
				}
				rowY += itemH;
				continue;
			}
			final GameCatalog.MapEntry entry = item.map;
			if (!g.inView(rowY, rowH)) {
				if (g.keysUsed()) {
					g.outOfView("map" + entry.path, x, rowY, w, rowH);
				}
				rowY += rowH;
				continue;
			}
			final int state = g.hit("map" + entry.path, x, rowY, w, rowH);
			final boolean isChosen = entry.path.equals(chosen);
			if (isChosen || ((state & Gui.HOVER) != 0)) {
				g.image(this.art.image(SkinArt.ROW_HIGHLIGHT), x, rowY, w, rowH, isChosen ? 1 : 0.5f);
			}
			g.image(entry.melee ? SkinArt.ICON_MELEE : SkinArt.ICON_UMS, x + 8, rowY + ((rowH - icon) / 2), icon, icon);
			if (entry.players > 0) {
				g.text(Integer.toString(entry.players), x + 8, rowY + ((rowH - icon) / 2), icon, icon, icon * 0.5f,
						g.palette.gold, Align.center);
			}
			final String label = entry.label != null ? entry.label : entry.name;
			if (entry.issue != MapIssue.NONE) {
				namedWithReason(label, s(entry.issue.tag), x + 8 + icon + 24, rowY, w - icon - 40, rowH);
				if ((state & Gui.HOVER) != 0) {
					g.tip(GlueText.plain(label) + "\n" + s(entry.issue.message));
				}
			}
			else if (g.text(label, x + 8 + icon + 24, rowY, w - icon - 40, rowH, line * 0.56f, g.palette.text, Align.left)
					&& ((state & Gui.HOVER) != 0)) {
				g.tip(GlueText.plain(label));
			}
			if ((state & (Gui.CLICK | Gui.RIGHT)) != 0) {
				playClick();
				if (!entry.path.equals(chosen) || (this.mapDetails == null)) {
					this.preferences.edit().putString(LauncherKeys.KEY_MAP, entry.path).apply();
					loadMapDetails(entry.path);
				}
				if (((state & Gui.DOUBLE) != 0) && !this.lanMapList) {
					startWhenRead(entry.path);
				}
				if (((state & Gui.RIGHT) != 0) && !this.lanMapList) {
					g.contextMenu("mapMenu", new String[] { glue("KEY_START_GAME"), glue("DELETE") },
							new boolean[] { true, imported(entry) }, choice -> {
								if (choice == 0) {
									startWhenRead(entry.path);
								}
								else {
									askDeleteMap(entry);
								}
							});
				}
			}
			rowY += rowH;
		}
		g.endList();
		if (goTo != null) {
			this.preferences.edit()
					.putString(this.lanMapList ? LauncherKeys.KEY_LAN_MAP_FOLDER : LauncherKeys.KEY_MAP_FOLDER, goTo)
					.apply();
			g.reveal("maps", 0, 1, h);
		}
		if (this.mapFilter.isActive() && !MapFilter.hasMaps(lines)) {
			g.lines(s("mapdl_no_results"), x + 8, y + contentH + (rowH * 0.25f), w - 16, h - contentH, this.board.body,
					g.palette.text2, Align.left);
		}
		else if (this.maps.isEmpty() && this.catalog.skippedMaps().isEmpty()) {
			g.lines(s("game_no_maps"), x + 8, y + contentH + (rowH * 0.25f), w - 16, h - contentH, this.board.body,
					g.palette.text2, Align.left);
		}
		if (chosen == null) {
			this.mapDetails = null;
		}
		else if (((this.mapDetails == null) || !this.mapDetails.path.equals(chosen))
				&& !chosen.equals(this.loadingMap) && !chosen.equals(this.unreadMap)) {
			loadMapDetails(chosen);
		}
	}

	/** A row's name with the reason it cannot be played on a line of its own under it; true when one of them was cut. */
	private boolean namedWithReason(final String name, final String reason, final float x, final float y, final float w,
			final float rowH) {
		final float line = Math.min(rowH * 0.86f, 84);
		final boolean cut = this.gui.text(name, x, y + (rowH * 0.06f), w, rowH * 0.5f, line * 0.46f,
				this.gui.palette.text2, Align.left);
		return this.gui.text(reason, x, y + (rowH * 0.52f), w, rowH * 0.4f, line * 0.32f, this.gui.palette.text2,
				Align.left) || cut;
	}

	private String loadingMap;
	/** The map that could not be read, which is told once and not in every frame until the list is another one. */
	private String unreadMap;
	private boolean pendingStart;

	/** Starts the custom game on a map now, or once its details are read. */
	private void startWhenRead(final String path) {
		if ((this.mapDetails != null) && this.mapDetails.path.equals(path) && !path.equals(this.loadingMap)) {
			startCustom();
		}
		else {
			this.pendingStart = true;
		}
	}

	private void loadMapDetails(final String path) {
		this.loadingMap = path;
		this.catalog.mapDetails(path, details -> {
			if (!path.equals(this.loadingMap)) {
				return;
			}
			this.loadingMap = null;
			if (details == null) {
				this.pendingStart = false;
				this.unreadMap = path;
				message(s("game_map_unreadable"), path);
				// It may have gone since the list was read.
				readMaps();
				return;
			}
			this.mapDetails = details;
			this.art.release(this.minimap);
			this.minimap = details.minimap != null ? this.art.region(details.minimap) : null;
			this.lobby.chooseSlots(details);
			this.lobby.restoreSlots(details, this.preferences.getString(CustomGame.slotsKey(details.path), null));
			this.lobby.advanced = CustomGame
					.advancedOptions(this.preferences.getString(LauncherKeys.KEY_OPTIONS, null));
			if (this.pendingStart) {
				this.pendingStart = false;
				startCustom();
			}
		});
	}

	private void advancedOptions(final float x, final float y, final float w, final float step, final float box,
			final float size, final float titleSize) {
		final Gui g = this.gui;
		g.fittedText(glue("ADVANCED_OPTIONS"), x, y, w, 48, titleSize, g.palette.gold, Align.left);
		final String[] labels = optionLabels();
		for (int i = 0; i < labels.length; i++) {
			final int option = CustomGame.OPTION_SHOWN[i];
			final float rowY = y + 61 + (i * step);
			final boolean on = this.lobby.advanced[option];
			if (g.check("option" + i, x, rowY, box, on)
					| ((g.hit("optionLabel" + i, x + box + 24, rowY, w - box - 24, box) & Gui.CLICK) != 0)) {
				this.preferences.edit().putString(LauncherKeys.KEY_OPTIONS, this.lobby.setOption(option, !on)).apply();
			}
			g.fittedText(labels[i], x + box + 24, rowY - ((step - box) / 2), w - box - 24, step, size, g.palette.text, Align.left);
		}
	}

	private String[] optionLabels() {
		return new String[] { glue("LOCK_TEAMS"),
			glue("FULL_SHARED_UNIT_CONTROL", s("game_shared_control")), glue("RANDOM_RACES"),
			glue("RANDOM_HERO") };
	}

	private void slotRows(final GameCatalog.MapDetails details, final float x, final float top, final float w,
			final float h, final float menuH, final float pitch, final float size, final float headSize) {
		final Gui g = this.gui;
		final boolean t = this.board.tablet;
		final float gap = t ? 28 : 16;
		final float available = w - (3 * gap);
		final float[] widths = { available * 0.42f, available * 0.246f, available * 0.148f, available * 0.186f };
		float rowsTop = top + 20;
		if (headSize > 0) {
			final String[] heads = { glue("PLAYERS"), glue("RACE"), glue("TEAM"),
				glue("COLOR") };
			float hx = x;
			for (int i = 0; i < heads.length; i++) {
				g.text(heads[i], hx, top + 41, widths[i], 40, headSize, g.palette.gold, Align.left);
				hx += widths[i] + gap;
			}
			rowsTop = top + 100;
		}
		final boolean editable = !CustomGame.fixedSlots(details);
		final String[] types = glueList(CustomGame.SLOT_TYPES, 1);
		final String[] races = glueList(CustomGame.RACES, 0);
		final String[] teams = teamNames(details);
		if (!details.customForces && (g.width(teams[teams.length - 1], size) > (widths[2] - (menuH * 0.9f)))) {
			// A narrow column keeps the team's number rather than an ellipsis.
			for (int i = 0; i < teams.length; i++) {
				teams[i] = Integer.toString(i + 1);
			}
		}
		final String[] colours = glueList(CustomGame.COLOR_NAMES, 0);
		final List<Integer> visible = new ArrayList<>();
		for (int i = 0; i < details.slots.size(); i++) {
			if (this.lobby.slotTypes[i] != CustomGame.SLOT_HIDDEN) {
				visible.add(i);
			}
		}
		final float listH = (top + h) - rowsTop - 16;
		final float offset = g.beginList("slots" + details.path, x, rowsTop, w, listH, visible.size() * pitch);
		float y = rowsTop - offset;
		for (final int index : visible) {
			float cx = x;
			if (this.lobby.slotTypes[index] == CustomGame.SLOT_YOU) {
				g.drawButton(cx, y, widths[0], menuH, Gui.TONE_DOWN);
				g.name(this.profiles.current(), cx + (menuH * 0.3f), y, widths[0] - (menuH * 0.6f), menuH, size,
						0xFFFFFFFF, Align.left);
			}
			else {
				g.dropdown("type" + index,
						SlotTypeMenu.items(this.lobby, details, index, types, this.profiles.current()), this.lobby.slotTypes[index], cx, y, widths[0], menuH, size,
						CustomGame.typeEditable(details, index), null, choice -> SlotTypeMenu.choose(this.lobby, details, index, choice));
			}
			cx += widths[0] + gap;
			g.dropdown("race" + index, races, this.lobby.slotRaces[index], cx, y, widths[1], menuH, size,
					CustomGame.raceEditable(details, index), null, choice -> this.lobby.slotRaces[index] = choice);
			cx += widths[1] + gap;
			final int team = this.lobby.slotTeams[index] >= 0 ? this.lobby.slotTeams[index]
					: CustomGame.defaultTeam(details, index);
			g.dropdown("team" + index, teams, Math.min(team, teams.length - 1), cx, y, widths[2], menuH, size,
					editable && !details.fixedSettings, null, choice -> this.lobby.slotTeams[index] = choice);
			cx += widths[2] + gap;
			g.dropdown("colour" + index, colours, this.lobby.colorOf(details, index), cx, y, widths[3], menuH, size,
					editable, CustomGame.PLAYER_COLORS, choice -> this.lobby.chooseColor(details, index, choice));
			y += pitch;
		}
		g.endList();
	}

	private String[] teamNames(final GameCatalog.MapDetails details) {
		if (details.customForces && !details.forces.isEmpty()) {
			final String[] names = new String[details.forces.size()];
			for (int i = 0; i < names.length; i++) {
				names[i] = GlueText.plain(details.forces.get(i));
			}
			return names;
		}
		final String[] names = new String[details.slots.size()];
		final String format = glue("TEAM_FORMAT").replace("%s", "%d");
		for (int i = 0; i < names.length; i++) {
			try {
				names[i] = String.format(Locale.ROOT, format, i + 1);
			}
			catch (final RuntimeException e) {
				names[i] = Integer.toString(i + 1);
			}
		}
		return names;
	}

	private void startCustom() {
		final GameCatalog.MapDetails details = this.mapDetails;
		if (details == null) {
			return;
		}
		if (details.issue != MapIssue.NONE) {
			this.messageTitle = s("game_not_started");
			this.messageLine = s(details.issue.message);
			this.dialog = Dialog.MESSAGE;
			return;
		}
		this.preferences.edit().putInt(LauncherKeys.KEY_LAUNCH_RACE, this.lobby.playerRace())
				.putString(CustomGame.slotsKey(details.path), this.lobby.slotsState()).apply();
		launchGame(this.lobby.request(details), Page.CUSTOM);
	}

	// ---------------------------------------------------------------- Load Saved Game

	private GameCatalog.SaveEntry chosenSave() {
		final String name = this.preferences.getString(LauncherKeys.KEY_SAVE, null);
		for (final GameCatalog.SaveEntry entry : this.saveList) {
			if (entry.name.equals(name)) {
				return entry;
			}
		}
		return this.saveList.isEmpty() ? null : this.saveList.get(0);
	}

	private final Map<String, TextureRegion> savePictures = new HashMap<>();

	private void loadPage() {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final boolean t = b.tablet;
		final float pf = b.pageFrame;
		final float infoW = t ? 860 : b.contentW - 716;
		final float listW = b.contentW - infoW - (t ? 40 : 16);
		final float ix = b.contentX + listW + (t ? 40 : 16);
		g.panel(b.contentX, b.contentY, listW, b.contentH, pf);
		g.panel(ix, b.contentY, infoW, b.contentH, pf);
		final GameCatalog.SaveEntry chosen = this.saveList == null ? null : chosenSave();
		final float rowH = t ? 123 : 96;
		final float icon = rowH * 0.7f;
		if (this.saveList == null) {
			g.text(s("game_loading_list"), b.contentX, b.contentY, listW, b.contentH, t ? 36 : 28, g.palette.text2,
					Align.center);
		}
		else if (this.saveList.isEmpty()) {
			g.text(s("game_no_saves"), b.contentX, b.contentY, listW, b.contentH, t ? 36 : 28, g.palette.text2,
					Align.center);
		}
		else {
			final float x = b.contentX + pf + 8;
			final float w = listW - (2 * pf) - 16;
			float top = b.contentY + pf + 14;
			List<GameCatalog.SaveEntry> shown = this.saveList;
			if (this.art.reforged) {
				// The Reforged list of saved games has a field above it that keeps the saves whose name has its text.
				final float fieldH = t ? 96 : 72;
				final float textSize = t ? 34 : 24;
				g.field("saveFilter", this.saveFilter, x, top, w, fieldH, textSize, 60, s("launcher_filter_saves"));
				final float glass = fieldH * 0.5f;
				g.image(SkinArt.ICON_SEARCH, (x + w) - glass - (fieldH * 0.3f), top + ((fieldH - glass) / 2), glass,
						glass);
				top += fieldH + (t ? 16 : 8);
				final String filter = this.saveFilter.toString().trim().toLowerCase(Locale.ROOT);
				if (!filter.isEmpty()) {
					shown = new ArrayList<>();
					for (final GameCatalog.SaveEntry entry : this.saveList) {
						if (entry.name.toLowerCase(Locale.ROOT).contains(filter)) {
							shown.add(entry);
						}
					}
				}
			}
			final float offset = g.beginList("saves", x, top, w, (b.contentY + b.contentH) - pf - 14 - top,
					shown.size() * rowH);
			float y = top - offset;
			final DateFormat format = LauncherDates.brief();
			for (final GameCatalog.SaveEntry entry : shown) {
				if (!g.inView(y, rowH)) {
					if (g.keysUsed()) {
						g.outOfView("save" + entry.name, x, y, w, rowH);
					}
					y += rowH;
					continue;
				}
				final boolean loadable = entry.loadable();
				final int state = g.hit("save" + entry.name, x, y, w, rowH);
				if ((entry == chosen) || ((state & Gui.HOVER) != 0)) {
					g.image(this.art.image(SkinArt.ROW_HIGHLIGHT), x, y, w, rowH, entry == chosen ? 1 : 0.5f);
				}
				final float alpha = loadable ? 1 : 0.5f;
				g.image(this.art.image(SkinArt.ICON_FILE), x + 12, y + ((rowH - icon) / 2), icon, icon, alpha);
				g.text(entry.name, x + 12 + icon + 18, y, w * 0.6f, rowH, rowH * 0.42f,
						loadable ? g.palette.text : SkinArt.Palette.DISABLED, Align.left);
				g.text(format.format(new Date(entry.saved)), x + (w * 0.5f), y, (w * 0.5f) - 16, rowH, rowH * 0.34f,
						g.palette.text2, Align.right);
				if (!loadable && ((state & Gui.HOVER) != 0)) {
					g.tip(entry.reasonText(this::s));
				}
				if ((state & (Gui.CLICK | Gui.RIGHT)) != 0) {
					playClick();
					this.preferences.edit().putString(LauncherKeys.KEY_SAVE, entry.name).apply();
					if (((state & Gui.DOUBLE) != 0) && loadable) {
						launchGame(loadRequest(entry), Page.LOAD);
					}
					else if ((state & Gui.RIGHT) != 0) {
						g.contextMenu("saveMenu",
								new String[] { glue("LOAD_GAME"), glue("DELETE") },
								new boolean[] { loadable, true }, choice -> {
									if (choice == 0) {
										launchGame(loadRequest(entry), Page.LOAD);
									}
									else {
										this.dialog = Dialog.DELETE_SAVE;
									}
								});
					}
				}
				y += rowH;
			}
			g.endList();
		}
		if (chosen != null) {
			g.text(chosen.name, ix + pf, b.contentY + pf + (t ? 8 : 4), infoW - (2 * pf), t ? 60 : 40, t ? 44 : 28,
					g.palette.text, Align.center);
			final float pw = infoW * 0.6f;
			final float ph = pw * 0.75f;
			final float py = b.contentY + pf + (t ? 76 : 50);
			g.fill((ix + ((infoW - pw) / 2)) - 2, py - 2, pw + 4, ph + 4, 0xFF444444);
			g.fill(ix + ((infoW - pw) / 2), py, pw, ph, 0xFF000000);
			final TextureRegion picture = savePicture(chosen);
			if (picture != null) {
				g.cover(picture, ix + ((infoW - pw) / 2), py, pw, ph, 0.5f);
			}
			if (!chosen.loadable()) {
				final float reasonY = py + ph + (t ? 40 : 20);
				g.lines(chosen.reasonText(this::s), ix + pf + 16, reasonY, infoW - (2 * pf) - 32,
						(b.contentY + b.contentH) - pf - reasonY, t ? 30 : 20, SkinArt.Palette.DANGER_TEXT, Align.center);
			}
			else {
				final String[][] facts = { { glue("COLON_ELAPSED_TIME"),
					CampaignChoice.elapsed(chosen.gameTime) },
					{ glue("COLON_SAVED"), LauncherDates.brief().format(new Date(chosen.saved)) } };
				for (int i = 0; i < facts.length; i++) {
					final float fy = py + ph + (t ? 40 : 20) + (i * (t ? 48 : 34));
					fact(facts[i], ix + pf + 16, fy, infoW - (2 * (pf + 16)), t ? 48 : 34, t ? 30 : 20, g.palette.text);
				}
			}
		}
		final float size = t ? 36 : 30;
		final float[] delete = b.actionSlot(1);
		if (g.button("delete", glue("DELETE"), delete[0], b.backY, delete[1], b.backH, size,
				chosen == null ? Gui.TONE_OFF : this.art.reforged ? Gui.TONE_DANGER : Gui.TONE_NORMAL)) {
			this.dialog = Dialog.DELETE_SAVE;
		}
		final float[] load = b.actionSlot(2);
		final boolean loadable = (chosen != null) && chosen.loadable();
		if (g.button("load", glue("LOAD_GAME"), load[0], b.backY, load[1], b.backH, size,
				!loadable ? Gui.TONE_OFF : this.art.reforged ? Gui.TONE_CONFIRM : Gui.TONE_DOWN)) {
			launchGame(loadRequest(chosen), Page.LOAD);
		}
	}

	/** A save's picture: its campaign mission's Reforged picture, else nothing. */
	private TextureRegion savePicture(final GameCatalog.SaveEntry entry) {
		if (!this.art.reforged || (entry.mapFile == null)) {
			return null;
		}
		final String file = CampaignChoice.missionPicture(
				new File(entry.mapFile.replace('\\', '/')).getName().replaceAll("\\.w3[xm]$", ""),
				this.art.missionPictures());
		return file == null ? null : this.art.picture(file);
	}

	// ---------------------------------------------------------------- View Replay

	private List<GameCatalog.ReplayEntry> replayList;
	/** The map whose minimap Map Info shows for the chosen replay, and that minimap. */
	private String replayMinimapMap;
	private TextureRegion replayMinimap;

	private FileFolders<GameCatalog.ReplayEntry> replayFolders;
	private List<GameCatalog.ReplayEntry> replayFoldersOf;
	private List<FileFolders.Row<GameCatalog.ReplayEntry>> replayRows;
	private String replayRowsFolder;

	/** The rows of the open folder of the replays, made again when the folder or the replays changed. */
	private List<FileFolders.Row<GameCatalog.ReplayEntry>> replayRows(final GameCatalog.ReplayEntry chosen) {
		final boolean read = this.replayList != this.replayFoldersOf;
		if (read) {
			this.replayFolders = new FileFolders<>(this.replayList, entry -> entry.folder);
			this.replayFoldersOf = this.replayList;
		}
		final String open = this.replayFolders.open(
				this.preferences.getString(LauncherKeys.KEY_REPLAY_FOLDER, null), chosen.folder);
		if (read || !open.equals(this.replayRowsFolder)) {
			this.replayRows = this.replayFolders.view(open);
			this.replayRowsFolder = open;
		}
		return this.replayRows;
	}

	private GameCatalog.ReplayEntry chosenReplay() {
		final String name = this.preferences.getString(LauncherKeys.KEY_REPLAY, null);
		for (final GameCatalog.ReplayEntry entry : this.replayList) {
			if (entry.isChosen(name)) {
				return entry;
			}
		}
		return this.replayList.isEmpty() ? null : this.replayList.get(0);
	}

	private String raceName(final GameCatalog.ReplayPlayer player) {
		return glue(CustomGame.RACES[player.raceIndex()][0]);
	}

	/** Races as the list's second line names them: "Orc vs Human", or the number of players. */
	private String replayRaces(final GameCatalog.ReplayEntry entry) {
		if (entry.players.size() == 1) {
			return raceName(entry.players.get(0));
		}
		if (entry.players.size() == 2) {
			return raceName(entry.players.get(0)) + " vs " + raceName(entry.players.get(1));
		}
		return entry.players.size() + " " + glue("PLAYERS").toLowerCase(Locale.ROOT);
	}

	private void startReplay(final GameCatalog.ReplayEntry entry) {
		startReplay(entry, Page.REPLAY);
	}

	private void startReplay(final GameCatalog.ReplayEntry entry, final Page returnPage) {
		if (entry == null) {
			return;
		}
		if (entry.playable()) {
			launchGame(LaunchRequest.replay(entry), returnPage);
		}
		else if (entry.canTryAnyway()) {
			this.triedReplay = entry;
			this.dialog = Dialog.TRY_REPLAY;
		}
	}

	/** View Replay: laid out as Load Saved Game, as the original's two screens are alike. */
	private void replayPage() {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final boolean t = b.tablet;
		final float pf = b.pageFrame;
		final float infoW = t ? 860 : b.contentW - 716;
		final float listW = b.contentW - infoW - (t ? 40 : 16);
		final float ix = b.contentX + listW + (t ? 40 : 16);
		g.panel(b.contentX, b.contentY, listW, b.contentH, pf);
		g.panel(ix, b.contentY, infoW, b.contentH, pf);
		final GameCatalog.ReplayEntry chosen = this.replayList == null ? null : chosenReplay();
		final float rowH = t ? 150 : 96;
		final float icon = rowH * (t ? 0.55f : 0.7f);
		if (this.replayList == null) {
			g.text(s("game_loading_list"), b.contentX, b.contentY, listW, b.contentH, t ? 36 : 28, g.palette.text2,
					Align.center);
		}
		else if (this.replayList.isEmpty()) {
			g.text(s("replay_none"), b.contentX, b.contentY, listW, b.contentH, t ? 36 : 28, g.palette.text2,
					Align.center);
		}
		else {
			final float x = b.contentX + pf + 8;
			final float w = listW - (2 * pf) - 16;
			final float top = b.contentY + pf + 14;
			final float h = b.contentH - (2 * pf) - 28;
			final List<FileFolders.Row<GameCatalog.ReplayEntry>> rows = replayRows(chosen);
			float contentH = 0;
			for (final FileFolders.Row<GameCatalog.ReplayEntry> row : rows) {
				contentH += row.folder != null ? folderRowH(row.folder, rowH) : rowH;
			}
			final float offset = g.beginList("replays", x, top, w, h, contentH);
			float y = top - offset;
			final DateFormat format = LauncherDates.brief();
			String goTo = null;
			for (final FileFolders.Row<GameCatalog.ReplayEntry> row : rows) {
				if (row.folder != null) {
					final String target = folderRow(row.folder, this.replayRowsFolder, x, y, w, rowH);
					if (target != null) {
						goTo = target;
					}
					y += folderRowH(row.folder, rowH);
					continue;
				}
				final GameCatalog.ReplayEntry entry = row.item;
				if (!g.inView(y, rowH)) {
					if (g.keysUsed()) {
						g.outOfView("replay" + entry.file.getName(), x, y, w, rowH);
					}
					y += rowH;
					continue;
				}
				final boolean playable = entry.playable();
				final int state = g.hit("replay" + entry.file.getName(), x, y, w, rowH);
				if ((entry == chosen) || ((state & Gui.HOVER) != 0)) {
					g.image(this.art.image(SkinArt.ROW_HIGHLIGHT), x, y, w, rowH, entry == chosen ? 1 : 0.5f);
				}
				final float alpha = playable ? 1 : 0.5f;
				g.image(this.art.image(entry.melee == null ? SkinArt.ICON_FILE
						: entry.melee ? SkinArt.ICON_MELEE : SkinArt.ICON_UMS), x + 12, y + ((rowH - icon) / 2), icon,
						icon, alpha);
				final float textX = x + 12 + icon + 18;
				final String when = t ? format.format(new Date(entry.recorded)) : CampaignChoice.elapsed(entry.length);
				// A replay that is never played says why on a third line, under the map's.
				final boolean third = entry.unsupported;
				g.text(entry.name, textX, y + (rowH * (third ? 0.02f : 0.08f)), (w * 0.62f) - icon,
						rowH * (third ? 0.36f : 0.5f), rowH * (third ? 0.25f : 0.3f),
						playable ? g.palette.text : SkinArt.Palette.DISABLED, Align.left);
				g.fittedLine(when, x + (w * 0.5f), y + (rowH * 0.08f), (w * 0.5f) - 16, rowH * 0.5f, rowH * 0.2f,
						g.palette.text2, Align.right);
				final float secondY = y + (rowH * (third ? 0.38f : 0.5f));
				final float secondW = w - (textX - x) - 16;
				final float secondH = rowH * (third ? 0.3f : 0.42f);
				final float secondSize = rowH * (third ? 0.18f : 0.2f);
				final int secondColour = playable ? g.palette.text2 : SkinArt.Palette.DISABLED;
				if (entry.damaged) {
					g.fittedLine(entry.problemText(glue("REPLAY_CONFIRM_DESC", s("replay_other_version"))), textX, secondY,
							secondW, secondH, secondSize, secondColour, Align.left);
				}
				else {
					g.textEnding(t ? entry.mapName() + " · " + replayRaces(entry) + " · "
							+ CampaignChoice.elapsed(entry.length) : entry.mapName(), entry.version, textX, secondY, secondW,
							secondH, secondSize, secondColour);
				}
				if (third) {
					g.fittedLine(s("replay_not_supported").replace("%1$s", entry.version), textX, y + (rowH * 0.66f),
							w - (textX - x) - 16, rowH * 0.3f, rowH * 0.17f, SkinArt.Palette.DANGER_TEXT, Align.left);
				}
				if ((state & (Gui.CLICK | Gui.RIGHT)) != 0) {
					playClick();
					this.preferences.edit().putString(LauncherKeys.KEY_REPLAY, entry.choice(entry.file.getName()))
							.apply();
					if (((state & Gui.DOUBLE) != 0) && playable) {
						startReplay(entry);
					}
					else if ((state & Gui.RIGHT) != 0) {
						g.contextMenu("replayMenu",
								new String[] { glue("KEY_VIEW_REPLAY"), s("replay_rename"),
									glue("DELETE") },
								new boolean[] { playable, true, true }, choice -> {
									if (choice == 0) {
										startReplay(entry);
									}
									else if (choice == 1) {
										openRenameReplay(entry);
									}
									else {
										this.dialog = Dialog.DELETE_REPLAY;
									}
								});
					}
				}
				y += rowH;
			}
			g.endList();
			if (goTo != null) {
				this.preferences.edit().putString(LauncherKeys.KEY_REPLAY_FOLDER, goTo).apply();
				g.reveal("replays", 0, 1, h);
			}
		}
		if (chosen != null) {
			replayInfo(chosen, ix, infoW);
		}
		final float size = t ? 36 : 30;
		final float[] delete = b.actionSlot(1);
		if (g.button("delete", glue("DELETE"), delete[0], b.backY, delete[1], b.backH, size,
				chosen == null ? Gui.TONE_OFF : this.art.reforged ? Gui.TONE_DANGER : Gui.TONE_NORMAL)) {
			this.dialog = Dialog.DELETE_REPLAY;
		}
		final float[] view = b.actionSlot(2);
		final boolean playable = (chosen != null) && (chosen.playable() || chosen.canTryAnyway());
		final String viewLabel = this.art.reforged ? glue("WATCH_REPLAY")
				: glue("KEY_VIEW_REPLAY");
		if (g.button("view", viewLabel, view[0], b.backY, view[1], b.backH, size,
				!playable ? Gui.TONE_OFF : this.art.reforged ? Gui.TONE_CONFIRM : Gui.TONE_DOWN)) {
			startReplay(chosen);
		}
	}

	/**
	 * Map Info: the replay's name, the map's minimap, the facts and the players; a replay this engine cannot play says
	 * why instead (the original's Incompatible Replay).
	 */
	private void replayInfo(final GameCatalog.ReplayEntry chosen, final float ix, final float infoW) {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final boolean t = b.tablet;
		final float pf = b.pageFrame;
		if ((chosen.mapFile != null) && !chosen.mapFile.equals(this.replayMinimapMap)) {
			final String map = chosen.mapFile;
			this.replayMinimapMap = map;
			this.art.release(this.replayMinimap);
			this.replayMinimap = null;
			this.catalog.mapDetails(map, details -> {
				if (map.equals(this.replayMinimapMap) && (details != null) && (details.minimap != null)) {
					this.replayMinimap = this.art.region(details.minimap);
				}
			});
		}
		final boolean playable = chosen.playable();
		g.text(chosen.name, ix + pf, b.contentY + pf + (t ? 8 : 4), infoW - (2 * pf), t ? 60 : 40, t ? 44 : 28,
				g.palette.text, Align.center);
		final float pw = t ? 400 : 150;
		final float py = b.contentY + pf + (t ? 76 : 50);
		final float px = t ? ix + ((infoW - pw) / 2) : ix + pf + 16;
		g.fill(px - 2, py - 2, pw + 4, pw + 4, 0xFF444444);
		g.image(this.replayMinimap != null ? this.replayMinimap : this.art.image(SkinArt.MINIMAP_UNKNOWN), px, py, pw,
				pw, playable ? 1 : 0.5f);
		final float size = t ? 30 : 20;
		final float step = t ? 48 : 34;
		final float factsX = t ? ix + pf + 16 : px + pw + 20;
		final float factsW = t ? infoW - (2 * pf) - 32 : (ix + infoW) - pf - 16 - factsX;
		float y = t ? py + pw + 32 : py;
		if (chosen.damaged) {
			g.lines(chosen.problemText(glue("REPLAY_CONFIRM_DESC", s("replay_other_version"))), factsX, y, factsW, 200,
					size, SkinArt.Palette.DANGER_TEXT, Align.left);
			return;
		}
		final List<String[]> facts = new ArrayList<>();
		if (t) {
			facts.add(new String[] { s("replay_map"), chosen.mapName() });
		}
		facts.add(new String[] { s("replay_length"), CampaignChoice.elapsed(chosen.length) });
		facts.add(new String[] { s("replay_recorded"),
			LauncherDates.brief().format(new Date(chosen.recorded)) });
		facts.add(new String[] { s("replay_version"), chosen.version });
		for (int i = 0; i < facts.size(); i++) {
			final boolean version = i == (facts.size() - 1);
			fact(facts.get(i), factsX, y, factsW, step, size,
					version && !playable ? SkinArt.Palette.DANGER_TEXT : g.palette.text);
			y += step;
		}
		if (!playable) {
			final String why = chosen.problemText(glue("REPLAY_CONFIRM_DESC", s("replay_other_version")));
			final String reason = chosen.unsupported ? why : glue("REPLAY_CONFIRM") + "\n" + why;
			// The players start below the lines the reason really takes.
			final float reasonH = g.linesHeight(reason, factsW, size);
			g.lines(reason, factsX, y + (step * 0.3f), factsW, reasonH + size, size, SkinArt.Palette.DANGER_TEXT,
					Align.left);
			y += Math.max(step * 3.3f, (step * 0.6f) + reasonH);
		}
		else if (!t) {
			y = Math.max(y, py + pw) + (step * 0.3f);
		}
		final float playersX = t ? factsX : ix + pf + 16;
		final float playersW = t ? factsW : infoW - (2 * pf) - 32;
		final float square = size * 0.8f;
		final float renameW = t ? 320 : 220;
		final float renameH = t ? 112 : 96;
		final float renameY = (b.contentY + b.contentH) - pf - renameH;
		for (final GameCatalog.ReplayPlayer player : chosen.players) {
			if ((y + step) > (renameY - 8)) {
				break;
			}
			g.fill(playersX, y + ((step - square) / 2), square, square,
					CustomGame.PLAYER_COLORS[Math.abs(player.color) % CustomGame.PLAYER_COLORS.length]);
			final String name = player.name != null ? player.name
					: s("replay_computer") + " (" + glue("PLAYER") + " " + (player.slot + 1) + ")";
			final boolean symbol = player.raceIndex() > 0;
			g.name(name, playersX + square + 14, y, (playersW * 0.6f) - (symbol ? size * 1.5f : 0), step, size,
					g.palette.text, Align.left);
			if (symbol) {
				final float mark = size * 1.3f;
				g.image(this.art.image(SkinArt.RACE_SYMBOLS[player.raceIndex() - 1]),
						playersX + (playersW * 0.6f) - (size * 1.4f), y + ((step - mark) / 2), mark, mark);
			}
			g.text(raceName(player), playersX + (playersW * 0.6f), y, playersW * 0.4f, step, size, g.palette.text2,
					Align.right);
			y += step;
		}
		if (g.button("renameReplay", s("replay_rename"), (ix + infoW) - pf - renameW, renameY, renameW, renameH,
				t ? 30 : 24, Gui.TONE_NORMAL)) {
			playClick();
			openRenameReplay(chosen);
		}
	}

	private GameCatalog.ReplayEntry renamingReplay;
	private GameCatalog.ReplayEntry triedReplay;
	/** The question of the import that would replace a map or campaign, and what a Yes does. */
	private String importReplaceQuestion;
	private Runnable importReplaceAction;

	private void openRenameReplay(final GameCatalog.ReplayEntry entry) {
		this.renamingReplay = entry;
		this.renameField.setLength(0);
		this.renameField.append(entry.name);
		this.dialog = Dialog.RENAME_REPLAY;
	}

	/** Rename Replay: the name field and the file it makes; a taken name asks before the other replay goes. */
	private void renameReplayDialog() {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final boolean t = b.tablet;
		final GameCatalog.ReplayEntry entry = this.renamingReplay;
		final float w = t ? 1400 : 1000;
		final float h = t ? 560 : 400;
		final float x = (b.width - w) / 2;
		final float y = (b.height - h) / 2;
		final float edge = t ? 48 : 32;
		g.dialog(x, y, w, h);
		g.text(s("replay_rename_title"), x + edge + 20, y + edge + 10, w, t ? 70 : 50, t ? 44 : 32, g.palette.gold,
				Align.left);
		g.focus = "renameReplay";
		g.field("renameReplay", this.renameField, x + edge + 20, y + edge + (t ? 100 : 70), w - (2 * edge) - 40,
				t ? 112 : 80, t ? 40 : 28, 64, "");
		final String typed = this.renameField.toString().trim();
		final boolean usable = (entry != null) && !CSaveStorage.safeName(typed).isEmpty();
		final File target = usable ? GameCatalog.replayFile(entry, typed) : null;
		g.text(target != null ? GameReplays.FOLDER + "/" + entry.choice(target.getName()) : "", x + edge + 20,
				y + edge + (t ? 220 : 160), w - (2 * edge) - 40, t ? 50 : 36, t ? 30 : 22, g.palette.text2,
				Align.left);
		final float buttonW = t ? 360 : 260;
		final float buttonH = t ? 112 : 96;
		final float by = (y + h) - edge - 20 - buttonH;
		boolean close = false;
		if (g.button("renameReplayCancel", glue("CANCEL"), (x + w) - edge - 20 - (2 * buttonW) - 32, by,
				buttonW, buttonH, t ? 40 : 30, Gui.TONE_NORMAL)) {
			close = true;
		}
		if ((g.button("renameReplayOk", s("game_ok"), (x + w) - edge - 20 - buttonW, by, buttonW, buttonH,
				t ? 40 : 30, usable ? Gui.TONE_NORMAL : Gui.TONE_OFF) || g.keys.contains(Input.Keys.ENTER))
				&& usable) {
			g.focus = null;
			playClick();
			if (target.equals(entry.file)) {
				this.dialog = Dialog.NONE;
			}
			else {
				this.dialog = Dialog.NONE;
				this.disk.run(() -> GameCatalog.replacesReplay(entry, typed), taken -> {
					if (!Boolean.TRUE.equals(taken)) {
						renameReplay(entry, typed);
					}
					else if (this.dialog == Dialog.NONE) {
						this.dialog = Dialog.OVERWRITE_REPLAY;
					}
				});
			}
			return;
		}
		if (close) {
			playClick();
			g.focus = null;
			this.dialog = Dialog.NONE;
		}
	}

	private void renameReplay(final GameCatalog.ReplayEntry entry, final String name) {
		this.dialog = Dialog.NONE;
		this.disk.run(() -> GameCatalog.renameReplay(entry, name), renamed -> {
			if (renamed == null) {
				message(entry.name, s("replay_damaged"));
			}
			else if (entry.isChosen(this.preferences.getString(LauncherKeys.KEY_REPLAY, null))) {
				this.preferences.edit().putString(LauncherKeys.KEY_REPLAY, entry.choice(renamed.getName())).apply();
			}
			readReplays();
		});
	}

	// ---------------------------------------------------------------- Options

	private float tabsRow(final String[] names, final int selected, final java.util.function.IntConsumer chosen) {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final int n = Math.max(6, names.length);
		final float[] widths = g.tabWidths(names, b.tabH * 0.4f, b.tabText,
				(names.length * (b.contentW - ((n - 1) * b.tabGap))) / n);
		float x = b.contentX;
		for (int i = 0; i < names.length; i++) {
			if (g.button("tab" + i, names[i], x, b.contentY, widths[i], b.tabH, b.tabText,
					i == selected ? Gui.TONE_DOWN : Gui.TONE_NORMAL)) {
				playClick();
				chosen.accept(i);
			}
			x += widths[i] + b.tabGap;
		}
		return b.contentY + b.tabH + (b.tablet ? 40 : 14);
	}

	private static final int TAB_CONTROLS = LauncherOptions.Tab.CONTROLS.ordinal();
	/** Where the hotkey editor was drawn last frame, so that the wheel over it scrolls its lists and not the page. */
	private final float[] hotkeyBlock = new float[4];

	private void optionsPage() {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final float pf = b.pageFrame;
		if (this.touchEditor != null) {
			if (this.touchEditor.draw(g, b, s("options_touch_mirror"), s("options_touch_reset"), s("options_touch_done"),
					this::playClick)) {
				this.touchEditor = null;
			}
			return;
		}
		final LauncherOptions.Tab[] tabs = LauncherOptions.Tab.values();
		final String[] names = new String[tabs.length];
		for (int i = 0; i < names.length; i++) {
			names[i] = s(tabs[i].label);
		}
		this.optionsTab = Math.max(0, Math.min(tabs.length - 1, this.optionsTab));
		final float top = tabsRow(names, this.optionsTab, tab -> this.optionsTab = tab);
		if (this.optionsTab != TAB_CONTROLS) {
			this.capturing = null;
		}
		final float x = b.contentX + pf;
		final float w = b.contentW - (2 * pf);
		final EngineSettings engine = new EngineSettings(this.saves, this.profiles.current(), this.iniFile);
		engine.setGraphicsSet((this.data != null) && graphicsSet().isAvailable(this.data) ? graphicsSet()
				: GraphicsSet.CLASSIC);
		final OptionCells oc = new OptionCells(g, b, this::playClick);
		final List<OptionCells.Group> groups = new ArrayList<>();
		switch (tabs[this.optionsTab]) {
		case GENERAL:
			generalGroups(oc, groups);
			break;
		case GAMEPLAY:
			gameplayGroups(oc, groups, engine);
			break;
		case GRAPHICS:
			graphicsGroups(oc, groups, engine);
			break;
		case SOUNDS:
			soundGroups(oc, groups, engine);
			break;
		case CONTROLS:
			controlGroups(oc, groups, engine);
			break;
		case ACCESSIBILITY:
			accessibilityGroups(oc, groups, engine);
			break;
		default:
			devGroups(oc, groups, engine);
			break;
		}
		float want = 2 * pf;
		for (final OptionCells.Group group : groups) {
			want += oc.layout(group, w);
		}
		final float panelH = Math.min(want, (b.contentY + b.contentH) - top);
		g.panel(b.contentX, top, b.contentW, panelH, pf);
		final int wheel = g.wheel;
		if ((this.optionsTab == TAB_CONTROLS) && g.over(this.hotkeyBlock[0], this.hotkeyBlock[1], this.hotkeyBlock[2],
				this.hotkeyBlock[3])) {
			g.wheel = 0;
		}
		final float offset = g.beginList("options" + this.optionsTab, x, top + pf, w, panelH - (2 * pf),
				want - (2 * pf));
		g.wheel = wheel;
		float y = (top + pf) - offset;
		for (final OptionCells.Group group : groups) {
			oc.draw(group, x, y, w);
			y += group.height();
		}
		g.endList();
	}

	private OptionCells.Group group(final OptionCells oc, final String label, final String tip) {
		return new OptionCells.Group(s(label), tip == null ? null : s(tip), oc.main);
	}

	/** A group whose title has the (i) mark with this text. */
	private OptionCells.Group tipped(final OptionCells oc, final String label, final String tip) {
		return new OptionCells.Group(s(label), tip, oc.main);
	}

	/** A group of lines with no title over them. */
	private OptionCells.Group plain(final OptionCells oc) {
		return new OptionCells.Group(null, null, oc.main);
	}

	private String appliesTip(final LauncherOptions.Applies applies) {
		return applies.tip == null ? null : s(applies.tip);
	}

	private String rowTip(final LauncherOptions.Row row) {
		final String applies = appliesTip(row.applies());
		return row.tip() == null ? applies : applies == null ? s(row.tip()) : s(row.tip()) + "\n" + applies;
	}

	private String[] texts(final List<String> keys) {
		final String[] texts = new String[keys.size()];
		for (int i = 0; i < texts.length; i++) {
			texts[i] = s(keys.get(i));
		}
		return texts;
	}

	private OptionCells.Cell rowCheck(final OptionCells oc, final EngineSettings engine, final LauncherOptions.Row row,
			final boolean enabled) {
		return oc.check(row.key, s(row.label), row.value(engine) != 0, enabled, on -> row.set(engine, on ? 1 : 0),
				rowTip(row));
	}

	/** A slider over 0 to 100; shows its number, or the texts of its ends when valued is false. */
	private OptionCells.Cell rowSlider(final OptionCells oc, final EngineSettings engine,
			final LauncherOptions.Row row, final String caption, final boolean valued, final boolean enabled) {
		return oc.slider(row.key, caption, 0, 100, 1, row.value(engine), valued ? v -> Integer.toString(v) : null,
				valued ? null : s(row.choices.get(0)), valued ? null : s(row.choices.get(1)), enabled,
				v -> row.set(engine, v), rowTip(row));
	}

	/** A setting of several values as a dropdown, with its name before it unless the group's title says it. */
	private OptionCells.Cell rowChoice(final OptionCells oc, final EngineSettings engine, final LauncherOptions.Row row,
			final boolean named) {
		return oc.choice(row.key, named ? s(row.label) : null, texts(row.choices), row.value(engine),
				choice -> row.set(engine, choice), rowTip(row));
	}

	// ---------------------------------------------------------------- General

	private void generalGroups(final OptionCells oc, final List<OptionCells.Group> groups) {
		final boolean reforgedData = this.reforgedData;
		// Forsaken Kingdom is only listed where the game data can draw it.
		final boolean forsakenHere = reforgedData && this.forsakenData;
		final String[] skins = forsakenHere ? new String[] { SkinArt.CLASSIC_SKIN, SkinArt.REFORGED_SKIN,
			SkinArt.FORSAKEN_SKIN } : new String[] { SkinArt.CLASSIC_SKIN, SkinArt.REFORGED_SKIN };
		final String[] names = new String[skins.length];
		final boolean[] offered = new boolean[skins.length];
		names[0] = s("launcher_classic");
		names[1] = s(reforgedData ? "launcher_reforged" : "options_reforged_locked");
		Arrays.fill(offered, true);
		offered[1] = reforgedData;
		if (forsakenHere) {
			names[2] = s("launcher_forsaken");
		}
		groups.add(group(oc, "options_interface", null)
				.add(oc.radio("skin",
						names, offered, Math.max(0, Arrays.asList(skins).indexOf(this.art.offersForsaken ? SkinArt.FORSAKEN_SKIN
								: this.art.reforged ? SkinArt.REFORGED_SKIN : SkinArt.CLASSIC_SKIN)),
						choice -> chooseSkin(skins[choice]), null))
				.add(oc.check("animated", s("options_animated"), this.preferences.getBoolean(LauncherKeys.KEY_ANIMATED, true),
						true, on -> {
							this.preferences.edit().putBoolean(LauncherKeys.KEY_ANIMATED, on).apply();
							if (on) {
								startRenderer();
							}
							else {
								stopRenderer();
							}
						}, null)));
		final OptionCells.Group language = group(oc, "options_group_language", "options_group_language_tip");
		language.add(oc.captioned(s("options_cell_launcher"),
				oc.dropdown("launcherLanguage", LauncherLanguage.names(),
						LauncherLanguage.index(LauncherLanguage.current()), true,
						choice -> chooseLauncherLanguage(LauncherLanguage.codes()[choice]), null)));
		final String played = DataFolderCheck.playedLanguage(this.ini);
		final List<String> languages = DataFolderCheck.playableLanguages(this.ini);
		if (languages.size() > 1) {
			final String[] shown = new String[languages.size()];
			for (int i = 0; i < shown.length; i++) {
				shown[i] = GameLanguage.displayName(languages.get(i));
			}
			language.add(oc.captioned(s("options_cell_game"), oc.dropdown("gameLanguage", shown,
					Math.max(0, languages.indexOf(played)), true, choice -> useLanguage(languages.get(choice)),
					s("options_language_note"))));
		}
		else {
			language.add(oc.captioned(s("options_cell_game"), oc.info(played.isEmpty() ? s("options_not_stated") : played,
					this.board.tablet ? 520 : 300, this.gui.palette.text, s("options_locale_note"))));
		}
		groups.add(language);
		groups.add(group(oc, "options_group_backup", "options_group_backup_tip")
				.add(oc.button("backupSave", s("backup_save"), Gui.TONE_NORMAL, this::chooseBackupTarget, null))
				.add(oc.button("backupRestore", s("backup_restore"), Gui.TONE_NORMAL, this::chooseBackup, null)));
		final OptionCells.Group updates = group(oc, "options_group_updates", null)
				.add(oc.check("updates", s("options_check_updates"),
						this.preferences.getBoolean(LauncherKeys.KEY_UPDATE_CHECK, true), true,
						on -> this.preferences.edit().putBoolean(LauncherKeys.KEY_UPDATE_CHECK, on).apply(), null));
		final String skipped = this.preferences.getString(LauncherKeys.KEY_UPDATE_SKIPPED, "");
		if (!skipped.isEmpty()) {
			updates.add(oc.captioned(s("options_cell_skipped", skipped), oc.button("skippedUpdate",
					s("options_skipped_update_clear"), Gui.TONE_NORMAL,
					() -> this.preferences.edit().remove(LauncherKeys.KEY_UPDATE_SKIPPED).apply(), null)));
		}
		groups.add(updates);
	}

	// ---------------------------------------------------------------- Gameplay

	private void gameplayGroups(final OptionCells oc, final List<OptionCells.Group> groups, final EngineSettings engine) {
		groups.add(plain(oc)
				.add(rowSlider(oc, engine, LauncherOptions.DRAG_SCROLL, s("options_cell_drag_speed"), false, true))
				.add(rowCheck(oc, engine, LauncherOptions.FORMATION, true).alone())
				.add(rowCheck(oc, engine, LauncherOptions.TOOLTIPS, true).alone())
				.add(rowCheck(oc, engine, LauncherOptions.HERO_BARS, true).alone())
				.add(rowCheck(oc, engine, LauncherOptions.HEALTH_BARS, true).alone())
				.add(rowCheck(oc, engine, LauncherOptions.TEAM_HEALTH_BARS, true).alone())
				.add(rowCheck(oc, engine, LauncherOptions.GOLDMINE_COUNTER, true).alone())
				.add(rowCheck(oc, engine, LauncherOptions.COOLDOWN_NUMBERS, true).alone())
				.add(rowChoice(oc, engine, LauncherOptions.HERO_MINIMAP_COLORS, true)));
	}

	// ---------------------------------------------------------------- Graphics

	private void graphicsGroups(final OptionCells oc, final List<OptionCells.Group> groups, final EngineSettings engine) {
		final GraphicsSet[] sets = GraphicsSet.values();
		final String[] setNames = new String[sets.length];
		final String[] setTips = new String[sets.length];
		final boolean[] setsHere = new boolean[sets.length];
		for (int i = 0; i < sets.length; i++) {
			setsHere[i] = (this.data != null) && sets[i].isAvailable(this.data);
			setNames[i] = s(LauncherOptions.GRAPHICS_SETS[i][setsHere[i] ? 0 : 1]);
			setTips[i] = setsHere[i] ? null : NamedPlaces.needsHdGraphics();
		}
		final int setChoice = graphicsSet().ordinal();
		groups.add(new OptionCells.Group(s("options_ingame_graphics"), appliesTip(LauncherOptions.Applies.NEXT_GAME),
				oc.main).add(oc.radio("set", setNames, setsHere, setsHere[setChoice] ? setChoice : 0, choice -> {
					this.preferences.edit().putString(LauncherKeys.KEY_GRAPHICS, sets[choice].getIniName()).apply();
				}, setTips)));

		final GraphicsSet set = graphicsSet();
		final boolean hdrOpen = (setsHere[set.ordinal()] ? set : GraphicsSet.CLASSIC) != GraphicsSet.CLASSIC;
		final OptionCells.Group display = tipped(oc, "options_group_display",
				s("options_render_scale") + ", " + s("options_brightness") + ", " + s("options_frame_cap") + ", "
						+ s("options_vsync") + ", " + s(LauncherOptions.PERF_INDICATOR.label) + ": "
						+ appliesTip(LauncherOptions.Applies.LIVE) + "\n" + s("options_hdr") + ": "
						+ (hdrOpen ? appliesTip(LauncherOptions.Applies.NEXT_GAME) : s("options_hdr_locked"))
						+ (renderScalePercent() < 100 ? "\n" + s("options_sharpening_tip") : ""));
		display.add(oc.radio("window", new String[] { s("options_window"), s("options_fullscreen") }, null,
				Gdx.graphics.isFullscreen() ? 1 : 0, choice -> setFullscreen(choice == 1), null));
		final String[] scaleNames = new String[LauncherOptions.RENDER_SCALES.length];
		for (int i = 0; i < scaleNames.length; i++) {
			scaleNames[i] = s(LauncherOptions.RENDER_SCALES[i]);
		}
		display.add(oc.stops("scale", s("options_render_scale"), scaleNames,
				GraphicsSettings.renderScaleChoice(renderScalePercent()), true,
				choice -> this.preferences.edit()
						.putInt(LauncherKeys.KEY_RENDER_SCALE, GraphicsSettings.RENDER_SCALES[choice]).apply(),
				null));
		final boolean[] hdrStored = { GraphicsSettings.hdr(engine.graphics(GraphicsSettings.KEY_HDR, "")) };
		display.add(oc.check("hdr", s("options_hdr"), hdrOpen && hdrStored[0], hdrOpen, on -> engine
				.setGraphics(GraphicsSettings.KEY_HDR, on ? "1" : "0"),
				hdrOpen ? appliesTip(LauncherOptions.Applies.NEXT_GAME) : s("options_hdr_locked")));
		// Its number, not Low and High, stands after the track, so that the tracks of the group start and end alike.
		display.add(rowSlider(oc, engine, LauncherOptions.GAMMA, s(LauncherOptions.GAMMA.label), true, true));
		if (renderScalePercent() < 100) {
			final String[] sharpenNames = new String[LauncherOptions.SHARPENING_NAMES.length];
			for (int i = 0; i < sharpenNames.length; i++) {
				sharpenNames[i] = s(LauncherOptions.SHARPENING_NAMES[i]);
			}
			display.add(oc.stops("sharpening", s("options_sharpening"), sharpenNames,
					GraphicsSettings.sharpening(engine.graphics(GraphicsSettings.KEY_SHARPENING, ""), false),
					true, choice -> engine.setGraphics(GraphicsSettings.KEY_SHARPENING,
							GraphicsSettings.SHARPENING_LEVELS[choice]),
					null));
		}
		final String[] capNames = new String[LauncherOptions.FRAME_CAP_NAMES.length];
		for (int i = 0; i < capNames.length; i++) {
			capNames[i] = s(LauncherOptions.FRAME_CAP_NAMES[i]);
		}
		display.add(oc.stops("frameCap", s("options_frame_cap"), capNames,
				LauncherOptions.frameCapChoice(engine.number(LauncherOptions.KEY_FRAME_CAP, 0)), true,
				choice -> engine.setNumber(LauncherOptions.KEY_FRAME_CAP, LauncherOptions.FRAME_CAPS[choice]),
				appliesTip(LauncherOptions.Applies.LIVE)));
		// The game's own Options dialog reads the same value, so one choice holds in both.
		display.add(oc.check("vsync", s("options_vsync"), vsyncOn(engine), true, on -> {
			engine.setFlag(LauncherOptions.KEY_VSYNC, on);
			Gdx.graphics.setVSync(on);
		}, appliesTip(LauncherOptions.Applies.LIVE)).rider());
		final LauncherOptions.Row perf = LauncherOptions.PERF_INDICATOR;
		display.add(oc.caption(s(perf.label), true));
		display.add(oc.radio("perf", texts(perf.choices), null, perf.value(engine), choice -> perf.set(engine, choice),
				null));
		display.add(rowCheck(oc, engine, LauncherOptions.SHOW_CLOCK, true));
		display.add(rowCheck(oc, engine, LauncherOptions.SHOW_ACTIONS, true));
		groups.add(display);

		final String[] sizeNames = new String[LauncherOptions.TEXTURE_SIZES.length];
		for (int i = 0; i < sizeNames.length; i++) {
			sizeNames[i] = s(LauncherOptions.TEXTURE_SIZES[i]);
		}
		groups.add(tipped(oc, "options_group_detail", s("options_cell_textures") + ", "
				+ s("options_shadow_quality") + ": " + appliesTip(LauncherOptions.Applies.NEXT_GAME) + "\n"
				+ s("options_shadow_quality_tip"))
				.add(oc.labelled(s("options_cell_textures"), oc.dropdown("textures", sizeNames,
						LauncherOptions.textureSizeChoice(shownTextureSize()), true,
						choice -> this.preferences.edit()
								.putInt(LauncherKeys.KEY_TEXTURE_SIZE, GraphicsSettings.TEXTURE_SIZES[choice]).apply(),
						appliesTip(LauncherOptions.Applies.NEXT_GAME))))
				.add(rowChoice(oc, engine, LauncherOptions.PARTICLES, true))
				.add(rowChoice(oc, engine, LauncherOptions.FIRE_QUALITY, true))
				.add(oc.choice("shadowQuality", s(LauncherOptions.SHADOW_QUALITY.label),
						texts(LauncherOptions.SHADOW_QUALITY.choices), LauncherOptions.SHADOW_QUALITY.value(engine),
						choice -> LauncherOptions.SHADOW_QUALITY.set(engine, choice),
						appliesTip(LauncherOptions.Applies.NEXT_GAME) + "\n" + s("options_shadow_quality_tip"))));
	}

	// ---------------------------------------------------------------- Sounds

	private void soundGroups(final OptionCells oc, final List<OptionCells.Group> groups, final EngineSettings engine) {
		groups.add(plain(oc)
				.add(rowCheck(oc, engine, LauncherOptions.SOUND_EFFECTS, true).kept())
				.add(rowSlider(oc, engine, LauncherOptions.SOUND_VOLUME, null, true,
						LauncherOptions.SOUND_EFFECTS.value(engine) != 0).named())
				.add(rowCheck(oc, engine, LauncherOptions.MUSIC, true).kept())
				.add(rowSlider(oc, engine, LauncherOptions.MUSIC_VOLUME, null, true,
						LauncherOptions.MUSIC.value(engine) != 0).named())
				.add(rowCheck(oc, engine, LauncherOptions.AMBIENT_SOUNDS, true).alone())
				.add(rowCheck(oc, engine, LauncherOptions.MOVEMENT_SOUNDS, true).alone())
				.add(rowCheck(oc, engine, LauncherOptions.UNIT_SOUNDS, true).alone())
				.add(oc.check("menuMusic", s("options_menu_music"),
						this.preferences.getBoolean(LauncherKeys.KEY_MUSIC, true), true, on -> {
							this.preferences.edit().putBoolean(LauncherKeys.KEY_MUSIC, on).apply();
							updateMusic();
						}, null).alone()));
	}

	// ---------------------------------------------------------------- Controls

	/** A slider over a [Touch] number of warsmash.ini, kept as it is let go. */
	private OptionCells.Cell touchSlider(final OptionCells oc, final EngineSettings engine, final String id,
			final String caption, final String key, final int fallback, final int min, final int max,
			final String unit, final String tip) {
		int current;
		try {
			current = Math.round(Float.parseFloat(engine.touch(key, Integer.toString(fallback))));
		}
		catch (final NumberFormatException e) {
			current = fallback;
		}
		current = Math.max(min, Math.min(max, current));
		return oc.slider(id, caption, min, max, 1, current, v -> s(unit, v), null, null, true,
				v -> engine.setTouch(key, Integer.toString(v)), tip);
	}

	private void setArena(final EngineSettings engine, final com.etheller.warsmash.input.touch.ArenaSetting setting,
			final int value) {
		engine.setArena(setting, value);
		final TouchInputRouter router = TouchInputRouter.installedRouter();
		if (router != null) {
			router.setArenaSettings(engine.arenaSettings());
		}
	}

	private void controlGroups(final OptionCells oc, final List<OptionCells.Group> groups, final EngineSettings engine) {
		final boolean touch = engine.controlScheme(ControlScheme.MOUSE_KEYBOARD) == ControlScheme.TOUCH;
		final String[] schemeTips = new String[ControlScheme.values().length];
		for (final ControlScheme scheme : ControlScheme.values()) {
			schemeTips[scheme.ordinal()] = ControlTips.tip(scheme, engine.touchLayout(), this::s);
		}
		groups.add(group(oc, "options_control_scheme", "options_control_scheme_tip").add(oc.radio("scheme",
				new String[] { s("options_scheme_mouse"), s("options_scheme_touch") }, null,
				engine.controlScheme(ControlScheme.MOUSE_KEYBOARD).ordinal(), choice -> {
					final ControlScheme scheme = ControlScheme.values()[choice];
					engine.setControlScheme(scheme);
					LanSessions.onControlSchemeChanged(scheme);
					final TouchInputRouter router = TouchInputRouter.installedRouter();
					if (router != null) {
						router.setScheme(scheme);
					}
				}, schemeTips)));
		if (!touch) {
			groups.add(group(oc, "options_group_mouse", null)
					.add(rowSlider(oc, engine, LauncherOptions.KEY_SCROLL, s("options_key_scroll"), false, true))
					.add(rowCheck(oc, engine, LauncherOptions.EDGE_SCROLL, true)));
			final float height = this.board.tablet ? 1100 : 420;
			final KeyEditor editor = keyEditor();
			final OptionCells.Group hotkeys = group(oc, "options_group_hotkeys", "controls_layout_tip");
			hotkeys.add(oc.caption(s("controls_layout").replaceAll(":\\s*$", ""), true));
			hotkeys.add(oc.radio("layout", new String[] { s("controls_classic"), s("controls_grid") }, null,
					editor.keys().grid() ? 1 : 0, choice -> {
						this.capturing = null;
						editor.setGrid(choice == 1, this.engineStore);
					}, new String[] { s("controls_classic_tip"), s("controls_grid_tip") }));
			hotkeys.add(oc.button("resetKeys", s("controls_reset"), editor.anyChanged() ? Gui.TONE_NORMAL : Gui.TONE_OFF, () -> {
				this.capturing = null;
				editor.resetAll();
			}, null, this.board.tablet ? 520 : 330));
			groups.add(hotkeys.blockUnder(height, (bx, by, bw, bh) -> hotkeyEditor(bx, by, bw, bh)));
		}
		else {
			final TouchLayout[] layouts = TouchLayout.selectable(engine.experimentalControls());
			final OptionCells.Group layout = group(oc, "options_touch_layout", "options_touch_layout_tip");
			layout.add(oc.radio("layout", layoutTexts(layouts, ""), null,
					TouchLayout.indexOf(layouts, engine.touchLayout()), choice -> {
						engine.setTouchLayout(layouts[choice]);
						final TouchInputRouter router = TouchInputRouter.installedRouter();
						if (router != null) {
							router.setTouchLayout(layouts[choice]);
						}
					}, layoutTexts(layouts, "_tip")));
			if (engine.experimentalControls() && (engine.touchLayout() == TouchLayout.HERO_ARENA)) {
				arenaBlock(oc, layout, engine);
			}
			groups.add(layout);
		}
		final OptionCells.Group tap = group(oc, "options_group_tap_area", "options_group_tap_area_tip")
				.add(touchSlider(oc, engine, "tapSlop", s("options_cell_tolerance"), "TapSlopDp", 10, 4, 24, "options_dp",
						s("options_tap_slop_tip")))
				.add(touchSlider(oc, engine, "tapReach", s("options_cell_building_reach"), "GhostTapRadiusDp", 48, 16, 96,
						"options_dp", s("options_tap_reach_tip")));
		if (touch) {
			tap.add(oc.slider("magnet", s("options_cell_magnet"), 0, TouchSettings.MAX_MAGNET_TAP_DP, 1,
					engine.magnetTapDp(), v -> s("options_dp", v), null, null, true, engine::setMagnetTapDp,
					s("options_magnet_tap_tip")));
		}
		tap.add(rowCheck(oc, engine, LauncherOptions.TOUCH_POINT, true));
		groups.add(tap);
	}

	/** The Hero Arena settings under the Touch layout row: one indented row per group of the shared table. */
	private void arenaBlock(final OptionCells oc, final OptionCells.Group under, final EngineSettings engine) {
		final com.etheller.warsmash.input.touch.ArenaSettings arena = engine.arenaSettings();
		under.subTitle = s("options_arena_title");
		for (final com.etheller.warsmash.launcher.ArenaOptions options : com.etheller.warsmash.launcher.ArenaOptions
				.values()) {
			final OptionCells.Group sub = new OptionCells.Group(s(options.label), s(options.tip()), oc.sub);
			for (int i = 0; i < options.size(); i++) {
				final com.etheller.warsmash.input.touch.ArenaSetting setting = options.cell(i);
				if (!com.etheller.warsmash.launcher.ArenaOptions.shown(setting, arena)) {
					continue;
				}
				if (setting.check) {
					sub.add(oc.check("arena" + setting.key, s(setting.label()), arena.on(setting), true,
							on -> setArena(engine, setting, on ? 1 : 0), null));
				}
				else {
					final String unit = com.etheller.warsmash.launcher.ArenaOptions.unit(setting);
					sub.add(oc.slider("arena" + setting.key, s(setting.label()), setting.min, setting.max, setting.step,
							arena.value(setting), v -> s(unit, v), null, null, true, v -> setArena(engine, setting, v),
							null));
				}
			}
			if (options == com.etheller.warsmash.launcher.ArenaOptions.SCREEN) {
				sub.add(oc.button("arenaStick", s("options_arena_stick_edit"), Gui.TONE_NORMAL,
						() -> this.touchEditor = new TouchEditorPage(engine, this.board.width / this.board.height,
								com.etheller.warsmash.input.touch.TouchHudLayout.Element.STICK,
								com.etheller.warsmash.input.touch.TouchHudLayout.Element.ABILITIES),
						null));
			}
			under.subs.add(sub);
		}
	}

	// ---------------------------------------------------------------- Accessibility

	private void accessibilityGroups(final OptionCells oc, final List<OptionCells.Group> groups,
			final EngineSettings engine) {
		// It ends at the largest size this screen can show, and has nothing to choose on one no wider than 4:3.
		final float aspect = this.board.width / this.board.height;
		final String sizeTip = (TouchHudGeometry.endsEarly(aspect) ? s("options_hud_scale_end_tip") + "\n" : "")
				+ appliesTip(LauncherOptions.Applies.NEXT_GAME);
		final OptionCells.Group size = tipped(oc, "options_group_interface_size", sizeTip);
		final int largest = TouchHudGeometry.largestPercent(aspect);
		size.add(oc.slider("hudScale", s("options_cell_game_hud"), TouchSettings.MIN_HUD_PERCENT, largest,
				TouchSettings.HUD_STEP_PERCENT, Math.min(largest, engine.hudScalePercent()),
				v -> s("options_percent", TouchHudGeometry.shownPercent(aspect, v)), null, null,
				largest > TouchSettings.MIN_HUD_PERCENT, picked -> {
					final int percent = TouchHudGeometry.keptPercent(aspect, engine.hudScalePercent(), picked);
					engine.setHudScalePercent(percent);
					final TouchInputRouter router = TouchInputRouter.installedRouter();
					if (router != null) {
						router.setHudScale(percent / 100f);
					}
				}, sizeTip));
		size.add(oc.slider("groupButtons", s("options_cell_group_buttons"), 100,
				Math.round(TouchSettings.MAX_GROUP_BUTTON_SCALE * 100), TouchSettings.GROUP_BUTTON_STEP_PERCENT,
				engine.groupButtonPercent(), v -> s("options_percent", v), null, null, true, percent -> {
					engine.setGroupButtonPercent(percent);
					final TouchInputRouter router = TouchInputRouter.installedRouter();
					if (router != null) {
						router.setGroupButtonScale(percent / 100f);
					}
				}, appliesTip(LauncherOptions.Applies.NEXT_GAME)));
		final boolean auto = this.preferences.getInt(KEY_UI_SCALE, 0) <= 0;
		final int current = uiPercent();
		size.add(oc.caption(s("options_ui_scale"), true));
		size.add(oc.check("uiAuto", s("options_ui_auto"), auto, true, on -> setUiScale(auto ? current : 0),
				s("options_ui_auto_tip")));
		size.add(oc.slider("uiSlider", null, LauncherBoard.UI_MIN, LauncherBoard.UI_MAX, 5, current,
				v -> s("options_percent", v), null, null, true, this::setUiScale, null));
		groups.add(size);
		final OptionCells.Group timing = group(oc, "options_group_timing", "options_group_timing_tip")
				.add(touchSlider(oc, engine, "longPress", s("options_cell_long_press"), "LongPressMs", 300, 200, 800,
						"options_ms", s("options_long_press_tip")));
		if ((engine.controlScheme(ControlScheme.MOUSE_KEYBOARD) == ControlScheme.TOUCH)
				&& engine.touchLayout().oneFingerCamera()) {
			final int[] steps = ControlTips.boxHoldSteps();
			timing.add(oc.slider("boxHold", s("options_box_hold"), 0, steps.length - 1, 1,
					ControlTips.boxHoldIndex(engine.boxHoldMs()), v -> s("options_ms", steps[v]), null, null, true,
					choice -> {
						engine.setTouch("BoxHoldMs", Integer.toString(steps[choice]));
						final TouchInputRouter router = TouchInputRouter.installedRouter();
						if (router != null) {
							router.setBoxHoldMs(steps[choice]);
						}
					}, s("options_box_hold_tip")));
		}
		groups.add(timing);
		groups.add(group(oc, "options_group_cinematics", null).add(rowCheck(oc, engine, LauncherOptions.SUBTITLES, true))
				.add(rowCheck(oc, engine, LauncherOptions.CINE_PORTRAITS, true)));
	}

	// ---------------------------------------------------------------- Dev

	private void devGroups(final OptionCells oc, final List<OptionCells.Group> groups, final EngineSettings engine) {
		if ((this.markedMoments == null) && !this.readingMarks) {
			this.readingMarks = true;
			this.catalog.markedMoments(count -> {
				this.markedMoments = count != null ? count : 0;
				this.readingMarks = false;
			});
		}
		final boolean logs = DesktopSessionLog.enabled();
		final OptionCells.Group debugging = group(oc, "options_debugging", "options_session_logs_tip")
				.add(oc.check("sessionLogs", s("options_session_logs"), logs, true, on -> {
					if (on) {
						this.dialog = Dialog.SESSION_LOGS_ON;
					}
					else {
						setSessionLogs(false);
					}
				}, null));
		final boolean usable = logs && !this.makingReport;
		debugging.add(oc.captioned(s("options_report"),
				oc.button("reportMake", s(this.makingReport ? "options_report_making" : "options_report_make"),
						usable ? Gui.TONE_NORMAL : Gui.TONE_OFF, () -> makeReport(null),
						s("options_report_tip").replace("%1$s", ProblemReport.shownPath(reportFolder())))));
		final Integer marks = this.markedMoments;
		if ((marks != null) && (marks > 0)) {
			debugging.add(oc.info("[|cFFFF3B30" + marks + "|r]", 200, this.gui.palette.text, null));
		}
		groups.add(debugging);
		groups.add(group(oc, "options_group_experimental", "options_experimental_controls_tip").add(oc.check("experimental",
				s("options_experimental_controls"), engine.experimentalControls(), true, on -> {
					engine.setExperimentalControls(on);
					final TouchInputRouter router = TouchInputRouter.installedRouter();
					if (router != null) {
						router.setTouchLayout(engine.touchLayout());
					}
				}, null)));
		unlockGroup(oc, groups);
		gameDataGroup(oc, groups);
		customContentGroup(oc, groups);
		final List<String[]> about = new ArrayList<>();
		about.add(new String[] { s("options_launcher"), versionLine() });
		about.add(new String[] { s("options_engine"), s("options_engine_value") });
		about.add(new String[] { s("options_license"), s("options_license_value") });
		about.add(new String[] { s("options_source_code"), ProjectInfo.SOURCE_NAME, ProjectInfo.SOURCE_URL });
		about.add(new String[] { s("options_art"), s("options_art_value") });
		groups.add(group(oc, "options_about", null).block(oc.factsHeight(about.size()), false, oc.facts(about)));
	}

	/**
	 * Campaigns the player opens by hand when the progress got stuck: one switch per campaign of the game data. Only a
	 * separate flag is kept, so the progress and the saves are the player's own whether the switch is on or off.
	 */
	private void unlockGroup(final OptionCells oc, final List<OptionCells.Group> groups) {
		final OptionCells.Group unlock = group(oc, "options_unlock_campaigns", "options_unlock_note");
		if (this.unlockEntries == null) {
			if (!this.readingUnlock) {
				this.readingUnlock = true;
				this.catalog.unlockEntries(found -> {
					this.unlockEntries = found != null ? found : Collections.emptyList();
					this.readingUnlock = false;
				});
			}
		}
		else if (this.unlockEntries.isEmpty()) {
			unlock.add(oc.info(s("options_unlock_none"), 600, SkinArt.Palette.DISABLED, null));
		}
		else {
			for (final GameCatalog.UnlockEntry entry : this.unlockEntries) {
				unlock.add(oc.check("unlock" + entry.section, glue(entry.name, entry.name), entry.unlocked, true, on -> {
					if (!on || this.preferences.getBoolean(LauncherKeys.KEY_UNLOCK_ASKED, false)) {
						setUnlocked(entry, on);
					}
					else {
						this.unlockAsked = entry;
						this.dialog = Dialog.UNLOCK_CAMPAIGN;
					}
				}, null).alone());
			}
		}
		groups.add(unlock);
	}

	private void gameDataGroup(final OptionCells oc, final List<OptionCells.Group> groups) {
		final File folder = dataFolder();
		final boolean casc = installedGame();
		final DataFolderCheck.Kind kind = casc ? DataFolderCheck.Kind.CASC : DataFolderCheck.Kind.FOLDER;
		final List<String[]> facts = new ArrayList<>();
		facts.add(new String[] { s("options_source"),
				casc ? s("options_read_only").replace("%1$s", s("options_source_casc")) : s("options_source_folder") });
		facts.add(new String[] { s("options_folder"), folder == null ? "" : folder.getAbsolutePath() });
		facts.add(new String[] { s("options_version"),
				(this.dataVersion == null) || this.dataVersion.isEmpty() ? s("launcher_data_version_unknown") : this.dataVersion });
		if (DataFolderCheck.playableLanguages(this.ini).size() <= 1) {
			final String played = DataFolderCheck.playedLanguage(this.ini);
			facts.add(new String[] { s("options_locale"), played.isEmpty() ? s("options_not_stated") : played });
		}
		if (!casc && (folder != null)) {
			facts.add(new String[] { s("options_files"), filesText(kind, folder) });
			final String packer = DataFolderCheck.packerTool(folder);
			facts.add(new String[] { s("options_packer"), packer.isEmpty() ? s("options_not_stated") : packer });
		}
		final List<DataContentCheck.Problem> content = this.dataContent;
		if (content != null) {
			final List<String> lacking = new ArrayList<>();
			if (casc && unsupportedCasc(folder)) {
				lacking.add(s(DataContentCheck.Problem.UNSUPPORTED_VERSION.message));
			}
			else {
				for (final String message : DataContentCheck.messages(content)) {
					lacking.add(s(message));
				}
			}
			facts.add(new String[] { s("options_content"),
				lacking.isEmpty() ? s("options_content_complete") : "✗ " + String.join(" · ", lacking) });
		}
		facts.add(new String[] { s("options_reforged_ui"),
			s(this.reforgedData ? "options_found" : "options_missing") });
		final GraphicsSet[] sets = GraphicsSet.values();
		facts.add(new String[] { s("options_hd_graphics"),
			s(sets[1].isAvailable(this.data) ? "options_found" : "options_missing_classic") });
		facts.add(new String[] { s("options_de_graphics"),
			s(sets[2].isAvailable(this.data) ? "options_found" : "options_missing_classic") });
		final int recordings = recordings();
		facts.add(new String[] { s("options_backgrounds"),
			recordings == 0 ? s("options_live_scenes")
					: s("options_backgrounds_count").replace("%1$d", Integer.toString(recordings))
							.replace("%2$d", Integer.toString(SkinArt.SCENES.length)) });
		final OptionCells.Group dataGroup = group(oc, "options_group_game_data", null).block(oc.factsHeight(facts.size()), false,
				oc.facts(facts));
		dataGroup.add(oc.button("change", s("options_change"), Gui.TONE_NORMAL, this::chooseFolder, null));
		final PackageImport running = this.packageImport;
		final GameImportRunner building = this.gameImport;
		if (running != null) {
			dataGroup.add(oc.button("cancel-import", s("data_folder_import_cancel"), Gui.TONE_NORMAL,
					() -> running.cancelled = true, null));
		}
		else {
			dataGroup.add(oc.button("find", s("options_find_installed"), Gui.TONE_NORMAL, this::findInstalledGame, null));
		}
		final String status = (building != null) && building.flow.busy() ? importStatus(building.flow)
				: running != null ? running.text() : this.dataStatus;
		if (!status.isEmpty()) {
			dataGroup.add(oc.info(status, this.board.tablet ? 900 : 500, this.gui.palette.text2, null));
		}
		groups.add(dataGroup);
	}

	/** The player's content folder: where it is and the buttons that choose or leave it. */
	private void customContentGroup(final OptionCells oc, final List<OptionCells.Group> groups) {
		final File custom = customFolder();
		final OptionCells.Group group = group(oc, "options_custom_folder", null)
				.add(oc.info(custom == null ? s("options_custom_none") : custom.getAbsolutePath(),
						this.board.tablet ? 900 : 500, this.gui.palette.text, null))
				.add(oc.button("customFolder", s("options_custom_choose"), Gui.TONE_NORMAL, this::chooseCustomFolder, null));
		if (custom != null) {
			group.add(oc.button("customClear", s("options_custom_clear"), Gui.TONE_NORMAL, () -> useCustomFolder(null),
					null));
		}
		groups.add(group);
	}

	private void setSessionLogs(final boolean on) {
		try {
			DesktopSessionLog.setEnabled(on);
		}
		catch (final IOException e) {
			LauncherLog.w("Unable to switch the session logs", e);
		}
	}

	/** Where Report a Bug writes its zip: Reports beside the saves. */
	private File reportFolder() {
		return new File(this.saves.getAbsoluteFile().getParentFile(), "Reports");
	}

	/**
	 * What the computer knows goes in here; the catalog adds the game's part and writes the zip. A game data build's
	 * log, when given, goes first.
	 */
	private void makeReport(final File importLog) {
		this.makingReport = true;
		final ProblemReport.Request request = new ProblemReport.Request();
		request.time = System.currentTimeMillis();
		final BuildInfo build = BuildInfo.current();
		request.facts.put("App version", build.getVersionName());
		request.facts.put("Commit", build.getBuildId());
		request.facts.put("Device", System.getProperty("os.name") + " " + System.getProperty("os.version") + " ("
				+ System.getProperty("os.arch") + "), Java " + System.getProperty("java.version"));
		request.facts.put("GPU", Gdx.gl.glGetString(GL20.GL_RENDERER) + " (" + Gdx.gl.glGetString(GL20.GL_VENDOR)
				+ ", " + Gdx.gl.glGetString(GL20.GL_VERSION) + ")");
		request.facts.put("Graphics", "set=" + graphicsSet() + ", textureSize=" + shownTextureSize()
				+ ", renderScale=" + renderScalePercent() + ", skin=" + (this.art.reforged ? "Reforged" : "Classic"));
		final String simulationThread = System.getProperty("warsmash.simthread");
		if (simulationThread != null) {
			request.facts.put("Simulation thread", simulationThread);
		}
		if (importLog != null) {
			request.sessionLogs.add(importLog);
		}
		request.sessionLogs.addAll(DesktopSessionLog.sessions());
		request.scriptLogs.addAll(com.etheller.interpreter.ast.util.JassLog.logs(
				com.etheller.interpreter.ast.util.JassLog.getFolder()));
		this.catalog.problemReport(request, reportFolder(), java.time.ZoneId.systemDefault(), result -> {
			this.makingReport = false;
			this.reportMade = result;
			this.markedMoments = null;
			if (result == null) {
				this.messageTitle = s("options_report");
				this.messageLine = s("options_report_failed");
				this.dialog = Dialog.MESSAGE;
			}
			else {
				LauncherLog.i("Problem report written to " + ProblemReport.shownPath(result.file));
				this.dialog = Dialog.REPORT_MADE;
			}
		});
	}

	/** The report's folder with the report chosen in it, where the platform can do that. */
	private static void revealReport(final File report) {
		try {
			if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows")) {
				new ProcessBuilder("explorer.exe", "/select," + report.getAbsolutePath()).start();
			}
			else if (java.awt.Desktop.isDesktopSupported()) {
				java.awt.Desktop.getDesktop().open(report.getAbsoluteFile().getParentFile());
			}
		}
		catch (final IOException | RuntimeException | LinkageError e) {
			LauncherLog.w("Unable to show the problem report's folder", e);
		}
	}

	/** Keeps the choice beside the profile; the campaign screens read the progress anew. */
	private void setUnlocked(final GameCatalog.UnlockEntry entry, final boolean on) {
		this.catalog.setCampaignUnlocked(entry.section, on, kept -> {
			this.unlockEntries = null;
			this.campaigns = null;
			readCampaigns();
		});
	}

	/** The names (or tips) of every touch scheme, in the order of {@link TouchLayout#selectable}, so a new scheme appears here by itself. */
	private String[] layoutTexts(final TouchLayout[] all, final String suffix) {
		final String[] texts = new String[all.length];
		for (int i = 0; i < all.length; i++) {
			texts[i] = s("options_layout_" + all[i].textKey + suffix);
		}
		return texts;
	}

	// ---------------------------------------------------------------- Options > Controls

	private KeyEditor keyEditor() {
		if (this.keyEditor == null) {
			this.keyEditor = KeyEditor.open(CustomKeys.playerFile(), this.engineStore);
		}
		return this.keyEditor;
	}

	private String keyOf(final HotkeyCatalog.Command command) {
		return keyEditor().keyOf(command);
	}

	private String commandName(final HotkeyCatalog.Command command) {
		return CustomKeys.OFF.equals(command.field) ? s("controls_off").replace("%1$s", command.name) : command.name;
	}

	/**
	 * The hotkey editor under the group's layout and Reset cells: the races, a race's units with their
	 * command cards as in the game, the chosen command's tooltip, and every command of the card with its key; a click
	 * on a key waits for the new one. Two commands of one card with one key are shown red, with the reason.
	 */
	private void hotkeyEditor(final float left, final float top, final float width, final float height) {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final boolean t = b.tablet;
		final float k = t ? 1 : 0.62f;
		this.hotkeyBlock[0] = left;
		this.hotkeyBlock[1] = top;
		this.hotkeyBlock[2] = width;
		this.hotkeyBlock[3] = height;
		final float x0 = left + (20 * k);
		final float y0 = top + (16 * k);
		final float right = (left + width) - (20 * k) - (t ? 14 : 8);
		final float inner = (top + height) - (16 * k);
		final float big = Math.max(t ? 32 : 22, b.body * k);
		final float small = Math.max(t ? 28 : 19, b.small * k);
		final KeyEditor editor = keyEditor();
		final CustomKeys keys = editor.keys();

		if (this.hotkeys == null) {
			if (!this.readingHotkeys && (this.catalog != null)) {
				this.readingHotkeys = true;
				final Map<String, String> words = new HashMap<>();
				for (final String word : new String[] { "shared_units", "shared_structures", "card_commands", "card_siege",
					"card_construction", "card_build", "card_learn" }) {
					words.put(word, s("controls_" + word));
				}
				this.catalog.hotkeys(words, found -> this.hotkeys = found);
			}
			g.text(s("game_loading_list"), x0, y0, right - x0, 100 * k, big, g.palette.text2, Align.left);
			return;
		}

		final List<HotkeyCatalog.Race> races = this.hotkeys.races;
		final float raceY = y0;
		final float raceH = t ? 84 : 52;
		final float raceW = Math.min(t ? 300 : 200, ((right - x0) - ((races.size() - 1) * 12)) / races.size());
		this.keysRace = Math.max(0, Math.min(races.size() - 1, this.keysRace));
		for (int i = 0; i < races.size(); i++) {
			final String name = races.get(i).name;
			if (g.button("race" + i, name == null ? s("controls_common") : glue(name),
					x0 + (i * (raceW + 12)), raceY, raceW, raceH, t ? 30 : 21,
					i == this.keysRace ? Gui.TONE_DOWN : Gui.TONE_NORMAL) && (i != this.keysRace)) {
				playClick();
				this.keysRace = i;
				this.keysUnit = 0;
				this.keysCard = 0;
				this.keysCommand = null;
				this.capturing = null;
			}
		}

		// The race's units, heroes and buildings.
		final HotkeyCatalog.Race race = races.get(this.keysRace);
		final float listY = raceY + raceH + (24 * k);
		final float listW = t ? 560 : 330;
		final float listH = inner - listY;
		final float unitH = t ? 96 : 52;
		g.edit(x0, listY, listW, listH, t ? 14 : 8, 0x8C000000);
		this.keysUnit = Math.max(0, Math.min(race.units.size() - 1, this.keysUnit));
		final float unitsTop = listY + 12;
		final float offset = g.beginList("keyUnits" + this.keysRace, x0 + 12, unitsTop, listW - 24, listH - 24,
				race.units.size() * unitH);
		float uy = unitsTop - offset;
		for (int i = 0; i < race.units.size(); i++) {
			final HotkeyCatalog.Unit unit = race.units.get(i);
			final int state = g.hit("keyUnit" + unit.id, x0 + 12, uy, listW - 24, unitH);
			if ((i == this.keysUnit) || ((state & Gui.HOVER) != 0)) {
				g.image(this.art.image(SkinArt.ROW_HIGHLIGHT), x0 + 12, uy, listW - 24, unitH,
						i == this.keysUnit ? 1 : 0.5f);
			}
			final float icon = unitH * 0.76f;
			g.fill(x0 + 20, (uy + (unitH * 0.12f)) - 2, icon + 4, icon + 4, 0xFF000000);
			g.cover(unit.icon == null ? null : this.art.picture(unit.icon), x0 + 22, uy + (unitH * 0.12f), icon, icon,
					0.5f);
			final boolean cut = g.text(unit.name, x0 + 22 + icon + 22, uy, listW - icon - 80, unitH, big,
					i == this.keysUnit ? g.palette.gold : g.palette.text, Align.left);
			if (cut && ((state & Gui.HOVER) != 0)) {
				g.tip(unit.name);
			}
			if (((state & Gui.CLICK) != 0) && (i != this.keysUnit)) {
				playClick();
				this.keysUnit = i;
				this.keysCard = 0;
				this.keysCommand = null;
				this.capturing = null;
			}
			uy += unitH;
		}
		g.endList();
		if (race.units.isEmpty()) {
			return;
		}

		// The command card, 4 x 3 as in the game, with each button's key in its corner.
		final HotkeyCatalog.Unit unit = race.units.get(this.keysUnit);
		this.keysCard = Math.max(0, Math.min(unit.cards.size() - 1, this.keysCard));
		final HotkeyCatalog.Card card = unit.cards.get(this.keysCard);
		final java.util.Set<String> conflicts = editor.conflicts(card);
		final float cell = t ? 118 : 56;
		final float gap = t ? 10 : 5;
		final float cardW = (4 * cell) + (3 * gap);
		final float cx = x0 + listW + (t ? 40 : 24);
		final float tabH = t ? 60 : 40;
		if (unit.cards.size() > 1) {
			final float cardTabW = (cardW - ((unit.cards.size() - 1) * 8)) / unit.cards.size();
			for (int i = 0; i < unit.cards.size(); i++) {
				if (g.button("card" + i, unit.cards.get(i).name, cx + (i * (cardTabW + 8)), listY, cardTabW, tabH,
						small * 0.85f, i == this.keysCard ? Gui.TONE_DOWN : Gui.TONE_NORMAL) && (i != this.keysCard)) {
					playClick();
					this.keysCard = i;
					this.keysCommand = null;
					this.capturing = null;
				}
			}
		}
		else {
			g.text(s("controls_card"), cx, listY, cardW, tabH, small, g.palette.gold, Align.left);
		}
		final float gy = listY + tabH + (t ? 16 : 8);
		g.fill(cx - 8, gy - 8, cardW + 16, (3 * cell) + (2 * gap) + 16, 0xFF000000);
		g.outline(cx - 11, gy - 11, cardW + 22, (3 * cell) + (2 * gap) + 22, 3, 0xFF3A3631);
		for (int row = 0; row < 3; row++) {
			for (int column = 0; column < 4; column++) {
				final float px = cx + (column * (cell + gap));
				final float py = gy + (row * (cell + gap));
				g.fill(px, py, cell, cell, 0xFF0C0C0C);
				g.outline(px, py, cell, cell, 2, 0xFF222222);
			}
		}
		HotkeyCatalog.Command selected = null;
		for (final HotkeyCatalog.Command command : card.commands) {
			if (command.id().equals(this.keysCommand)) {
				selected = command;
			}
		}
		if ((selected == null) && !card.commands.isEmpty()) {
			selected = card.commands.get(0);
			this.keysCommand = selected.id();
		}
		for (final HotkeyCatalog.Command command : card.commands) {
			if (command.x < 0) {
				continue;
			}
			final float px = cx + (command.x * (cell + gap));
			final float py = gy + (command.y * (cell + gap));
			final int state = g.hit("cell" + command.id(), px, py, cell, cell);
			g.cover(command.icon == null ? null : this.art.picture(command.icon), px, py, cell, cell, 0.5f);
			if (command == selected) {
				g.outline(px - 2, py - 2, cell + 4, cell + 4, t ? 4 : 3, 0xFFFCD312);
			}
			else if ((state & Gui.HOVER) != 0) {
				g.fill(px, py, cell, cell, 0x22FFFFFF);
			}
			final float badge = cell * 0.36f;
			final String shown = CustomKeys.shown(keyOf(command));
			final float badgeW = shown.length() > 1 ? cell * 0.7f : badge;
			g.fill((px + cell) - badgeW, (py + cell) - badge, badgeW, badge, 0xC0000000);
			g.text(shown, (px + cell) - badgeW, (py + cell) - badge, badgeW, badge, badge * 0.75f,
					conflicts.contains(command.id()) ? 0xFFFF6A5A : 0xFFFFFFFF, Align.center);
			if ((state & Gui.CLICK) != 0) {
				playClick();
				this.keysCommand = command.id();
				this.capturing = null;
			}
		}

		// The chosen command's tooltip as the game shows it, with its key as the player has it.
		final float tipY = gy + (3 * cell) + (2 * gap) + (t ? 36 : 18);
		final float tipH = inner - tipY;
		if ((selected != null) && (tipH > 40)) {
			g.fill(cx - 8, tipY, cardW + 16, tipH, 0xE0000000);
			g.outline(cx - 8, tipY, cardW + 16, tipH, 3, 0xFF7D7462);
			final float titleSize = t ? big : small;
			final String title = CustomKeys.titled(selected.tip, selected.dataKey, keyOf(selected)).replace("%d", "1");
			g.text(title, cx + 8, tipY + 8, cardW - 16, titleSize * 1.5f, titleSize, 0xFFFFFFFF, Align.left);
			g.lines(selected.text, cx + 8, tipY + 16 + (titleSize * 1.5f), cardW - 16,
					tipH - 24 - (titleSize * 1.5f), small * 0.85f, 0xFFE8E0C8, Align.left);
		}

		// Every command of the card with its key.
		final float kx = cx + cardW + (t ? 48 : 28);
		final float kw = right - kx;
		final float keyW = t ? 220 : 130;
		final float rowH = t ? 84 : 44;
		g.text(s("controls_command"), kx, listY, kw - keyW, tabH, small, g.palette.gold, Align.left);
		g.text(s("controls_key"), (kx + kw) - keyW, listY, keyW, tabH, small, g.palette.gold, Align.center);
		final float noteH = t ? 130 : 84;
		final float rowsH = Math.max(rowH, inner - gy - noteH);
		final float rowsOffset = g.beginList("keyCommands" + unit.id + this.keysCard, kx, gy, kw, rowsH,
				card.commands.size() * rowH);
		float ry = gy - rowsOffset;
		for (final HotkeyCatalog.Command command : card.commands) {
			final boolean bad = conflicts.contains(command.id());
			final boolean waiting = command.id().equals(this.capturing);
			final int state = g.hit("row" + command.id(), kx, ry, kw - keyW - 12, rowH);
			if ((command == selected) || ((state & Gui.HOVER) != 0)) {
				g.image(this.art.image(SkinArt.ROW_HIGHLIGHT), kx, ry, kw, rowH, command == selected ? 1 : 0.5f);
			}
			final float icon = rowH * 0.8f;
			g.cover(command.icon == null ? null : this.art.picture(command.icon), kx + 6, ry + (rowH * 0.1f), icon,
					icon, 0.5f);
			final String name = commandName(command);
			final float defaultW = t ? 190 : 110;
			final boolean cut = g.text(name, kx + icon + 22, ry, kw - keyW - defaultW - icon - 52, rowH, small * 1.05f,
					bad ? 0xFFFF8A7A : g.palette.text, Align.left);
			if (cut && ((state & Gui.HOVER) != 0)) {
				g.tip(name);
			}
			if ((state & Gui.CLICK) != 0) {
				playClick();
				this.keysCommand = command.id();
				this.capturing = null;
			}
			final float keyX = (kx + kw) - keyW;
			if (g.button("default" + command.id(), s("controls_default"), keyX - defaultW - 12, ry + (rowH * 0.1f),
					defaultW, rowH * 0.8f, small * 0.8f, editor.changed(command) ? Gui.TONE_NORMAL : Gui.TONE_OFF)
					&& editor.changed(command)) {
				playClick();
				this.capturing = null;
				editor.restore(command);
			}
			final int keyState = g.hit("key" + command.id(), keyX, ry + (rowH * 0.1f), keyW, rowH * 0.8f);
			g.edit(keyX, ry + (rowH * 0.1f), keyW, rowH * 0.8f, t ? 12 : 8, waiting ? 0xE63C2D05 : 0xD9000000);
			if ((keyState & Gui.HOVER) != 0) {
				g.fill(keyX + 4, ry + (rowH * 0.1f) + 4, keyW - 8, (rowH * 0.8f) - 8, 0x22FFFFFF);
				g.tip(s("controls_key_tip"));
			}
			g.text(waiting ? s("controls_press") : CustomKeys.shown(keyOf(command)), keyX, ry + (rowH * 0.1f), keyW,
					rowH * 0.8f, waiting ? small * 0.8f : big,
					bad ? 0xFFFF6A5A : waiting ? 0xFFFFFFFF : g.palette.gold, Align.center);
			if ((keyState & Gui.CLICK) != 0) {
				playClick();
				this.keysCommand = command.id();
				this.capturing = waiting ? null : command.id();
			}
			ry += rowH;
		}
		g.endList();
		final float noteY = gy + rowsH + (t ? 16 : 8);
		if (!conflicts.isEmpty()) {
			final Map<String, List<String>> byKey = new java.util.LinkedHashMap<>();
			for (final HotkeyCatalog.Command command : card.commands) {
				if (conflicts.contains(command.id())) {
					byKey.computeIfAbsent(CustomKeys.shown(keyOf(command)), key -> new ArrayList<>())
							.add(commandName(command));
				}
			}
			final StringBuilder list = new StringBuilder();
			for (final Map.Entry<String, List<String>> entry : byKey.entrySet()) {
				if (list.length() > 0) {
					list.append("; ");
				}
				list.append(entry.getKey()).append(" \u2013 ").append(String.join(" / ", entry.getValue()));
			}
			g.text(s("controls_conflict").replace("%1$s", list), kx, noteY, kw, small * 1.6f, small, g.palette.text,
					Align.center);
		}
	}

	/** The key pressed while a command waits for its new one: a letter or a digit sets it, Escape keeps the old. */
	private void captureKey(final int keycode) {
		final String command = this.capturing;
		this.capturing = null;
		String key = null;
		if ((keycode >= Input.Keys.A) && (keycode <= Input.Keys.Z)) {
			key = String.valueOf((char) ('A' + (keycode - Input.Keys.A)));
		}
		else if ((keycode >= Input.Keys.NUM_0) && (keycode <= Input.Keys.NUM_9)) {
			key = String.valueOf((char) ('0' + (keycode - Input.Keys.NUM_0)));
		}
		else if ((keycode >= Input.Keys.NUMPAD_0) && (keycode <= Input.Keys.NUMPAD_9)) {
			key = String.valueOf((char) ('0' + (keycode - Input.Keys.NUMPAD_0)));
		}
		if ((key == null) || (this.hotkeys == null)) {
			if (keycode != Input.Keys.ESCAPE) {
				this.capturing = command;
			}
			return;
		}
		playClick();
		final KeyEditor editor = keyEditor();
		for (final HotkeyCatalog.Race race : this.hotkeys.races) {
			for (final HotkeyCatalog.Unit unit : race.units) {
				for (final HotkeyCatalog.Card card : unit.cards) {
					for (final HotkeyCatalog.Command found : card.commands) {
						if (found.id().equals(command)) {
							editor.bind(found, key);
							return;
						}
					}
				}
			}
		}
	}

	private void setUiScale(final int percent) {
		playClick();
		this.preferences.edit().putInt(KEY_UI_SCALE, percent).apply();
		this.art.dropFonts();
		Arrays.fill(this.sceneKeys, null);
	}

	private void setFullscreen(final boolean fullscreen) {
		this.preferences.edit().putBoolean(KEY_FULLSCREEN, fullscreen).apply();
		LauncherWindow.setFullscreen(this.launcherPreferences, this.preferences::write, fullscreen);
	}

	private GraphicsSet graphicsSet() {
		return GraphicsSet.fromIniName(this.preferences.getString(LauncherKeys.KEY_GRAPHICS, null));
	}

	/**
	 * The limit the player chose, -1 while they have not: Classic then has no limit and the HD and DE graphics the
	 * default of this GPU, see {@link GraphicsSettings#textureSize(DataTable, GraphicsSet, java.util.function.IntSupplier)}.
	 */
	private int textureSize() {
		return this.preferences.contains(LauncherKeys.KEY_TEXTURE_SIZE)
				? this.preferences.getInt(LauncherKeys.KEY_TEXTURE_SIZE, 0)
				: -1;
	}

	/** The limit the Options page marks: the player's choice, else the default the HD and DE graphics get. */
	private int shownTextureSize() {
		final int chosen = textureSize();
		return chosen >= 0 ? chosen : GpuMemory.desktopDefaultTextureSize();
	}

	/** The desktop draws the world at the full size of its window unless the player lowers it. */
	private int renderScalePercent() {
		return this.preferences.getInt(LauncherKeys.KEY_RENDER_SCALE, 100);
	}

	private void chooseSkin(final String skin) {
		// A newly chosen look starts on its own menu picture.
		this.preferences.edit().putString(LauncherKeys.KEY_SKIN, skin).remove(LauncherKeys.KEY_FORSAKEN_SCENE).apply();
		// The rest of this frame still draws with the old art (its font generator included), so it is changed
		// before the next frame begins.
		this.skinChanged = true;
	}

	/** The art of the skin just chosen, whose first pictures are being read; the old one is drawn until they are there. */
	private LauncherArt nextArt;
	private int skinsAsked;

	private void readSkin() {
		final int number = ++this.skinsAsked;
		final DataSource data = this.data;
		final String skin = chosenSkin();
		final Thread thread = new Thread(() -> {
			final LauncherArt made = makeArt(data, skin);
			Gdx.app.postRunnable(() -> {
				if ((number != this.skinsAsked) || (data != this.data)) {
					// Chosen again meanwhile, or other game data.
					made.dispose();
					return;
				}
				if (this.nextArt != null) {
					this.nextArt.dispose();
				}
				this.nextArt = made;
			});
		}, "LauncherSkin");
		thread.setDaemon(true);
		thread.start();
	}

	private void changeSkin() {
		final LauncherArt old = this.art;
		this.art = this.nextArt;
		this.nextArt = null;
		keepShownSkin();
		this.art.ask(PAGE_PICTURES);
		this.minimap = (this.mapDetails != null) && (this.mapDetails.minimap != null)
				? this.art.region(this.mapDetails.minimap)
				: null;
		disposeArt(old);
		updateMusic();
	}

	/** An art goes with the pictures made with it: the page of a replay reads the one of its map again. */
	private void disposeArt(final LauncherArt old) {
		this.savePictures.clear();
		this.replayMinimapMap = null;
		this.replayMinimap = null;
		old.dispose();
	}

	private boolean installedGame() {
		return this.installedData != null ? this.installedData : installedGame(this.ini);
	}

	private static boolean installedGame(final DataTable ini) {
		final File folder = dataFolder(ini);
		return (folder != null) && (DataFolderCheck.detect(folder) == DataFolderCheck.Kind.CASC);
	}

	/** The folder of the engine configuration's first data source. */
	private File dataFolder() {
		return dataFolder(this.ini);
	}

	private static File dataFolder(final DataTable ini) {
		final com.etheller.warsmash.units.Element sources = ini.get("DataSources");
		if (sources == null) {
			return null;
		}
		final String path = sources.getField("Path00");
		return (path == null) || path.isEmpty() ? null : new File(path.replace("\"", ""));
	}

	void showMessage(final String title, final String line) {
		this.messageTitle = title;
		this.messageLine = line;
		this.dialog = Dialog.MESSAGE;
	}

	/** A map or campaign the player saved in the browser was installed: the lists read it, the page of it opens on it. */
	void installedFromDownload(final MapDownloads.Installed made, final File madeFolder) {
		if (made.campaign) {
			this.preferences.edit().putInt(LauncherKeys.KEY_CAMPAIGN, CampaignCatalog.CUSTOM_CAMPAIGN)
					.putString(LauncherKeys.KEY_CUSTOM_CAMPAIGN, made.name()).remove(LauncherKeys.KEY_MISSION)
					.remove(LauncherKeys.KEY_CAMPAIGN_FOLDER).apply();
			if (madeFolder == null) {
				this.campaigns = null;
				readCampaigns();
			}
		}
		else {
			clearMapFilter();
			this.preferences.edit().putString(LauncherKeys.KEY_MAP, made.gamePath())
					.putString(LauncherKeys.KEY_MAP_FOLDER, MapFolders.idOf(made.gamePath())).apply();
			if (madeFolder == null) {
				readMaps();
			}
		}
		if (madeFolder != null) {
			useCustomFolder(madeFolder);
		}
	}

	File customFolder() {
		return new EngineSettings(this.saves, this.profiles.current(), this.iniFile).customFolder();
	}

	private void chooseCustomFolder() {
		GameDataFolders.chooseFolder(customFolder(), chosen -> Gdx.app.postRunnable(() -> {
			if (chosen != null) {
				useCustomFolder(chosen);
			}
		}));
	}

	/** Names the content folder in the engine configuration (null: none) and reads the game data again with it. */
	private void useCustomFolder(final File folder) {
		if ((folder != null) && ((!folder.isDirectory() && !folder.mkdirs()) || !CustomContent.ensureStructure(folder))) {
			this.messageTitle = s("options_custom_choose");
			this.messageLine = s("custom_folder_unwritable");
			this.dialog = Dialog.MESSAGE;
			return;
		}
		new EngineSettings(this.saves, this.profiles.current(), this.iniFile)
				.setCustomFolder(folder == null ? null : folder.getAbsoluteFile());
		reopen(com.etheller.warsmash.desktop.DesktopLauncher.loadWarsmashIni(this.iniFile.getPath()), this.iniFile);
	}

	/** Names the game language in the engine configuration and reads the game data again in it. */
	private void useLanguage(final String locale) {
		new EngineSettings(this.saves, this.profiles.current(), this.iniFile).setLanguage(locale);
		reopen(com.etheller.warsmash.desktop.DesktopLauncher.loadWarsmashIni(this.iniFile.getPath()), this.iniFile);
	}

	// ------------------------------------------------------------------ backup

	/** With stores that are in their files before a restore counts as done. */
	private PlayerBackup backup() {
		return new PlayerBackup(this.saves.getAbsoluteFile().getParentFile(),
				new Profiles(new DesktopStore(Gdx.app.getPreferences(Profiles.ENGINE_PREFERENCES)),
						new DesktopStore(this.launcherPreferences), this.saves),
				this.iniFile, "desktop");
	}

	private void chooseBackupTarget() {
		GameDataFolders.chooseBackupTarget(PlayerBackup.fileName(LocalDate.now()),
				file -> {
					if (file != null) {
						saveBackup(file);
					}
				});
	}

	private void saveBackup(final File file) {
		this.messageTitle = s("backup_saving");
		this.dialog = Dialog.BACKUP_BUSY;
		final PlayerBackup backup = backup();
		this.disk.run(() -> {
			AtomicFileWrite.write(file, backup::write);
			return true;
		}, saved -> showMessage(s(Boolean.TRUE.equals(saved) ? "backup_saved" : "backup_not_saved"), ""));
	}

	private File askedBackup;
	private Date askedBackupMade;

	/** Asked again when the file is chosen and when the question is answered: the launcher goes on meanwhile. */
	private boolean mayRestoreBackup() {
		final boolean may = PlayerBackup.mayRestore(this.launched != null, UpdateCheck
				.mayInstall(this.gameImport == null ? null : this.gameImport.flow, false, this.lan.model.inSession()),
				this.mapsPage.isInstalling());
		if (!may) {
			showMessage(s("backup_not_restored"), s("backup_not_now"));
		}
		return may;
	}

	private void chooseBackup() {
		if (mayRestoreBackup()) {
			GameDataFolders.chooseBackup(file -> {
				if (file != null) {
					askRestore(file);
				}
			});
		}
	}

	private void askRestore(final File file) {
		final PlayerBackup.Problem[] problem = new PlayerBackup.Problem[1];
		this.disk.run(() -> {
			try {
				return PlayerBackup.made(() -> Files.newInputStream(file.toPath()));
			}
			catch (final PlayerBackup.BackupException e) {
				LauncherLog.w("The backup cannot be read", e);
				problem[0] = e.problem;
				return null;
			}
		}, made -> {
			if (problem[0] != null) {
				showMessage(s("backup_not_restored"), s(problem[0].text));
			}
			else if (mayRestoreBackup()) {
				this.askedBackup = file;
				this.askedBackupMade = made;
				this.dialog = Dialog.BACKUP_ASK;
			}
		});
	}

	private void restoreBackup(final File file) {
		if (!mayRestoreBackup()) {
			return;
		}
		this.messageTitle = s("backup_restoring");
		this.dialog = Dialog.BACKUP_BUSY;
		final PlayerBackup backup = backup();
		this.disk.run(() -> {
			try {
				backup.restore(() -> Files.newInputStream(file.toPath()));
				return "";
			}
			catch (final PlayerBackup.BackupException e) {
				LauncherLog.w("The backup is not restored", e);
				return e.problem.text;
			}
		}, problem -> {
			if (!"".equals(problem)) {
				showMessage(s("backup_not_restored"), s(problem != null ? problem : PlayerBackup.Problem.FAILED.text));
				return;
			}
			this.keyEditor = null;
			this.saveList = null;
			this.profilePages.forget();
			this.disk.run(this.profiles::look);
			reopen(com.etheller.warsmash.desktop.DesktopLauncher.loadWarsmashIni(this.iniFile.getPath()), this.iniFile);
			Gdx.app.postRunnable(() -> showMessage(s("backup_restored"), ""));
		});
	}

	/** Asks for a map file and copies it into the custom maps, away from the window's thread. */
	private void importMap() {
		final String last = this.preferences.getString(KEY_IMPORT_FOLDER, null);
		GameDataFolders.chooseMap(last == null ? null : new File(last), file -> {
			if (file != null) {
				this.preferences.edit().putString(KEY_IMPORT_FOLDER, file.getAbsoluteFile().getParent()).apply();
				copyMap(file);
			}
		});
	}

	private void copyMap(final File file) {
		if (CustomCampaigns.isCampaignName(file.getName())) {
			copyCampaign(file);
			return;
		}
		final String profile = this.profiles.current();
		final Thread thread = new Thread(() -> {
			final File chosen = new EngineSettings(this.saves, profile, this.iniFile).customFolder();
			final File root = (chosen != null ? chosen : new File("Custom")).getAbsoluteFile();
			root.mkdirs();
			try {
				final String same = CustomContent.sameMap(root, file.getName(), () -> Files.newInputStream(file.toPath()),
						sizeOf(file));
				if (same != null) {
					Gdx.app.postRunnable(() -> mapImported(chosen == null ? root : null, same));
					return;
				}
			}
			catch (final IOException e) {
				LauncherLog.w("The map could not be compared: " + file, e);
				Gdx.app.postRunnable(
						() -> showMessage(s("game_import_title"), this.strings.get("game_import_failed", file.getName())));
				return;
			}
			if (CustomContent.wouldReplace(root, file.getName())) {
				askBeforeReplacing(this.strings.get("game_import_replace_question", file.getName()),
						() -> copyMapNow(file, chosen, root));
				return;
			}
			copyMapNow(file, chosen, root);
		}, "MapCompare");
		thread.setDaemon(true);
		thread.start();
	}

	/** Opens the question of an import that would replace what is already there; a Yes runs the import. */
	private void askBeforeReplacing(final String question, final Runnable replace) {
		Gdx.app.postRunnable(() -> {
			this.importReplaceQuestion = question;
			this.importReplaceAction = replace;
			this.dialog = Dialog.IMPORT_REPLACE;
		});
	}

	/** The size of the picked file, or -1 when it is not known. */
	private static long sizeOf(final File file) {
		try {
			return Files.size(file.toPath());
		}
		catch (final IOException e) {
			return -1;
		}
	}

	String noSpaceText(final String name, final CustomContent.ImportException e) {
		if (e.needed <= 0) {
			return this.strings.get("game_import_no_space_unknown", name, LauncherStrings.size(e.free));
		}
		return this.strings.get("game_import_no_space", name, LauncherStrings.size(e.needed),
				LauncherStrings.size(e.free));
	}

	private void copyMapNow(final File file, final File chosen, final File root) {
		final Thread thread = new Thread(() -> {
			final long size = sizeOf(file);
			String message;
			File imported = null;
			try (InputStream in = Files.newInputStream(file.toPath())) {
				imported = CustomContent.importMap(root, file.getName(), in, size);
				message = this.strings.get("game_import_done", imported.getName());
			}
			catch (final CustomContent.ImportException e) {
				message = e.problem == CustomContent.Problem.NO_SPACE ? noSpaceText(file.getName(), e)
						: this.strings.get(e.problem.mapText, file.getName());
				LauncherLog.w("The map was not imported: " + file, e);
			}
			catch (final IOException | RuntimeException e) {
				message = this.strings.get("game_import_failed", file.getName());
				LauncherLog.w("The map could not be copied: " + file, e);
			}
			final File map = imported;
			final String shown = message;
			Gdx.app.postRunnable(() -> {
				if (map != null) {
					mapImported(chosen == null ? root : null, CustomContent.gamePath(map));
				}
				this.messageTitle = s("game_import_title");
				this.messageLine = shown;
				this.dialog = Dialog.MESSAGE;
			});
		}, "MapImport");
		thread.setDaemon(true);
		thread.start();
	}

	/** Copies a custom campaign into the content folder's Campaigns, away from the window's thread. */
	private void copyCampaign(final File file) {
		final String profile = this.profiles.current();
		final Thread thread = new Thread(() -> {
			final File chosen = new EngineSettings(this.saves, profile, this.iniFile).customFolder();
			final File root = (chosen != null ? chosen : new File("Custom")).getAbsoluteFile();
			root.mkdirs();
			if (CustomCampaigns.wouldReplace(root, file.getName())) {
				askBeforeReplacing(this.strings.get("campaign_import_replace_question", file.getName()),
						() -> copyCampaignNow(file, chosen, root));
				return;
			}
			copyCampaignNow(file, chosen, root);
		}, "CampaignCompare");
		thread.setDaemon(true);
		thread.start();
	}

	private void copyCampaignNow(final File file, final File chosen, final File root) {
		final Thread thread = new Thread(() -> {
			final long size = sizeOf(file);
			String message;
			File imported = null;
			try (InputStream in = Files.newInputStream(file.toPath())) {
				imported = CustomCampaigns.importCampaign(root, file.getName(), in, size);
				message = this.strings.get("campaign_import_done", imported.getName());
			}
			catch (final CustomContent.ImportException e) {
				message = e.problem == CustomContent.Problem.NO_SPACE ? noSpaceText(file.getName(), e)
						: this.strings.get(e.problem.campaignText, file.getName());
				LauncherLog.w("The campaign was not imported: " + file, e);
			}
			catch (final IOException | RuntimeException e) {
				message = this.strings.get("game_import_failed", file.getName());
				LauncherLog.w("The campaign could not be copied: " + file, e);
			}
			final File campaign = imported;
			final String shown = message;
			Gdx.app.postRunnable(() -> {
				if (campaign != null) {
					campaignImported(chosen == null ? root : null, campaign);
				}
				this.messageTitle = s("campaign_import_title");
				this.messageLine = shown;
				this.dialog = Dialog.MESSAGE;
			});
		}, "CampaignImport");
		thread.setDaemon(true);
		thread.start();
	}

	/**
	 * The custom campaign list opens with the new campaign chosen; a folder made for it is named in the configuration.
	 */
	private void campaignImported(final File madeFolder, final File campaign) {
		this.preferences.edit().putInt(LauncherKeys.KEY_CAMPAIGN, CampaignCatalog.CUSTOM_CAMPAIGN)
				.putString(LauncherKeys.KEY_CUSTOM_CAMPAIGN, campaign.getName()).remove(LauncherKeys.KEY_MISSION)
				.remove(LauncherKeys.KEY_CAMPAIGN_FOLDER).apply();
		if (madeFolder != null) {
			useCustomFolder(madeFolder);
		}
		else {
			this.campaigns = null;
			readCampaigns();
		}
		showPage(Page.CUSTOM_CAMPAIGNS);
	}

	/** The list opens with the map chosen; a folder made for it is named in the configuration. */
	private void mapImported(final File madeFolder, final String map) {
		clearMapFilter();
		this.preferences.edit().putString(LauncherKeys.KEY_MAP, map)
				.remove(LauncherKeys.KEY_MAP_FOLDER).apply();
		if (madeFolder != null) {
			useCustomFolder(madeFolder);
			return;
		}
		readMaps();
	}

	private void findInstalledGame() {
		final File found = GameDataFolders.findInstalled();
		if (found == null) {
			// The same window as the first start's: nothing found, with a way back to the launcher.
			this.setupSearched = true;
			this.dialog = Dialog.GAME_SETUP;
			return;
		}
		useDataFolder(found);
	}

	private void chooseFolder() {
		if (this.packageImport != null) {
			return;
		}
		GameDataFolders.choose(dataFolder(), chosen -> Gdx.app.postRunnable(() -> {
			if (chosen != null) {
				useDataFolder(chosen);
			}
		}));
	}

	/** "21,183 files", and how many of them cannot be read once that is known; the count starts in the background. */
	private String filesText(final DataFolderCheck.Kind kind, final File folder) {
		final String files = DataFolderCheck.describe(kind, folder);
		final DataFolderCheck.Readability known = DataFolderCheck.lastReadability(folder);
		if (known == null) {
			if (!folder.equals(this.readabilityWalk)) {
				this.readabilityWalk = folder;
				final Thread walk = new Thread(() -> DataFolderCheck.readability(folder, Integer.MAX_VALUE, 0),
						"DataFolderReadability");
				walk.setDaemon(true);
				walk.start();
			}
			return files;
		}
		return known.unreadable == 0 ? files : this.strings.get("options_files_unreadable", files, known.unreadable);
	}

	/**
	 * Writes the engine configuration for a game data folder and reads the data again from it. A data package zip, or
	 * a folder with one and no data, is unpacked first.
	 */
	private void useDataFolder(final File chosen) {
		if (chosen.isFile() && chosen.getName().toLowerCase(Locale.ROOT).endsWith(".zip")) {
			importPackage(chosen);
			return;
		}
		final File located = DataFolderCheck.locate(chosen);
		final File folder = located != null ? located : chosen;
		final DataFolderCheck.Kind kind = DataFolderCheck.detect(folder);
		if (kind == DataFolderCheck.Kind.NONE) {
			final List<File> packages = DataPackage.packagesIn(chosen);
			if (!packages.isEmpty()) {
				importPackage(packages.get(0));
				return;
			}
			final File oldGame = GameImport.findOldGame(chosen);
			if (oldGame != null) {
				startSetup(oldGame);
				return;
			}
			final DataFolderCheck.Readability readability = DataFolderCheck.readability(chosen, 200_000, 3);
			if (readability.unreadable == 0) {
				startSetup(chosen);
				return;
			}
			this.dataStatus = readability.unreadable == 0 ? s("data_folder_missing")
					: this.strings.get(readability.partial ? "data_folder_unreadable_files_more"
							: LauncherText.counted("data_folder_unreadable_files", readability.unreadable), readability.unreadable) + ": "
							+ readability.firstNames();
			return;
		}
		if ((kind == DataFolderCheck.Kind.CASC) && DataFolderCheck.isUnsupportedCasc(folder)) {
			this.dataStatus = s("data_content_old_version") + " (" + DataFolderCheck.describe(kind, folder) + ")";
			return;
		}
		if (kind == DataFolderCheck.Kind.CASC) {
			startSetup(folder);
			return;
		}
		writeEngineConfiguration(kind, folder);
	}

	private void writeEngineConfiguration(final DataFolderCheck.Kind kind, final File folder) {
		try {
			// The engine's own folders of warsmash.ini are added to these when the file is read.
			// The player's own settings (graphics, content folder) outlive a change of game data.
			EngineSettings.replaceConfiguration(new File(USER_INI), this.iniFile,
					DataFolderCheck.dataSourcesSection(kind, folder));
		}
		catch (final IOException e) {
			LauncherLog.w("Unable to write the engine configuration", e);
			this.dataStatus = s("data_folder_write_failed");
			return;
		}
		this.dataStatus = "";
		reopen(com.etheller.warsmash.desktop.DesktopLauncher.loadWarsmashIni(USER_INI), new File(USER_INI));
	}

	/** The folder "Import your game" writes its game data into: beside the saves, like the launcher's other folders. */
	private static File importTarget() {
		return new File("GameData").getAbsoluteFile();
	}

	private GameImportRunner gameImportRunner() {
		if (this.gameImport == null) {
			this.gameImport = new GameImportRunner(new GameImport(false),
					new PackerBackend("Warsmash launcher " + BuildInfo.current().getVersionName()), importTarget(),
					LauncherScreen::freeHeap, into -> {
					});
		}
		return this.gameImport;
	}

	/** The packer runs in this process, so the heap it may still take is its memory. */
	private static long freeHeap() {
		final Runtime runtime = Runtime.getRuntime();
		return runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory());
	}

	/** A build stopped last time is offered again once, over the first page. */
	private void offerStoppedImport() {
		if (this.stoppedImportOffered || (this.dialog != Dialog.NONE)) {
			return;
		}
		this.stoppedImportOffered = true;
		// A removal of an old package's files that the process was cut off in goes on from the list it kept.
		final GameImportRunner runner = gameImportRunner();
		DataManifest.resumePackageRemovalInBackground(importTarget(), line -> LauncherLog.i(line), runner.flow::active);
		final File source = GameImport.stoppedBuild(importTarget());
		if (source != null) {
			planGameImport(source);
		}
	}

	private void planGameImport(final File game) {
		final GameImportRunner runner = gameImportRunner();
		if (!runner.flow.busy()) {
			this.importState.askingDelete = false;
			this.importState.freedBytes = -1;
			runner.plan(game);
		}
		this.dialog = Dialog.GAME_IMPORT;
	}

	private String importStatus(final GameImport flow) {
		final GameImport.Progress progress = flow.progress();
		final int percent = progress == null ? 0 : (int) Math.round(progress.fraction * 100);
		return s("import_title") + " · " + percent + "%";
	}

	// ---------------------------------------------------------------- The first window

	/** The folder to look at: the one with the game in it at or below what the player chose. */
	private void startSetup(final File chosen) {
		final File old = GameImport.findOldGame(chosen);
		final File located = old != null ? old : DataFolderCheck.locate(chosen);
		this.setupMoved = false;
		this.setupBroken = false;
		this.setupSearched = true;
		this.setupChosen = chosen;
		this.gameSetup.inspect(located != null ? located : chosen);
		if (this.art != null) {
			this.dialog = Dialog.GAME_SETUP;
		}
	}

	/** Looks for the installed game in its usual places, once, when the first window has nothing to show. */
	private void searchInstalledGame() {
		this.setupSearched = true;
		this.setupSearching = true;
		final Thread search = new Thread(() -> {
			final File found = GameDataFolders.findInstalled();
			Gdx.app.postRunnable(() -> {
				this.setupSearching = false;
				if ((found != null) && (this.gameSetup.phase() == GameSetup.Phase.IDLE)) {
					startSetup(found);
				}
			});
		}, "GameSearch");
		search.setDaemon(true);
		search.start();
	}

	/**
	 * At each launch: a CASC game set up before is looked at through its pointer, which reads only the pointer and the
	 * game's build info. An updated game is checked again by itself; a game that is gone sends the player back to the
	 * folder choice.
	 */
	private void checkPointerAtLaunch() {
		if (this.setupPointerChecked) {
			return;
		}
		this.setupPointerChecked = true;
		this.disk.run(() -> GamePointer.check(importTarget()), this::pointerChecked);
	}

	private void pointerChecked(final GamePointer.State state) {
		if (state == null) {
			return;
		}
		switch (state) {
		case UPDATED:
			this.gameSetup.checkAgain(importTarget());
			break;
		case MOVED:
			this.setupMoved = true;
			this.setupSearched = true;
			break;
		case BROKEN:
			this.setupMoved = true;
			this.setupBroken = true;
			this.setupSearched = true;
			break;
		default:
			break;
		}
	}

	private GameSetupText.Texts setupTexts() {
		return (name, arguments) -> arguments.length == 0 ? s(name) : this.strings.get(name, arguments);
	}

	/** A CASC game is set up: the engine reads it where it is, through the pointer written in the data folder. */
	private void finishSetup() {
		if (this.setupFinishing) {
			return;
		}
		this.setupFinishing = true;
		this.gameSetup.reset();
		this.dialog = Dialog.NONE;
		this.setupFinishing = false;
		writeEngineConfiguration(DataFolderCheck.Kind.CASC, importTarget());
	}

	private TextureRegion emblem() {
		if (this.setupEmblem == null) {
			// The app's own icon, as the launcher shows it on the device.
			final Texture texture = new Texture(Gdx.files.internal("resources/Icon128.png"), true);
			texture.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
			this.setupEmblem = new TextureRegion(texture);
			this.setupEmblem.flip(false, true);
		}
		return this.setupEmblem;
	}

	/** The window the first start or an import shows now, or null when there is none to show. */
	private SetupWindow setupWindow() {
		final GameSetupText.Texts texts = setupTexts();
		final boolean installed = this.art != null;
		final GameImportRunner building = this.gameImport;
		if ((building != null) && (building.flow.phase() != GameImport.Phase.IDLE)) {
			final GameImport flow = building.flow;
			if (flow.phase() == GameImport.Phase.CANCELLED) {
				// Stopped by the player: what was written is kept, and the first window is shown again.
				final File source = flow.source();
				closeGameImport(building);
				if (source != null) {
					startSetup(source);
				}
				return setupWindow();
			}
			building.tick();
			building.startIfClear();
			foundArtFor(flow.source(), false, flow.plan() == null ? "" : flow.plan().locale);
			importOriginals(building);
			return SetupWindows.importing(flow, this.importState, texts);
		}
		final GameSetup.Phase phase = this.gameSetup.phase();
		if (phase == GameSetup.Phase.READY) {
			finishSetup();
			return null;
		}
		if ((phase == GameSetup.Phase.IDLE) && !this.setupSearched && !installed && this.dataFailed) {
			searchInstalledGame();
		}
		final GameSetup.Found found = this.gameSetup.found();
		if (found != null) {
			foundArtFor(found.folder, !found.needsImport(), found.locale);
		}
		switch (phase) {
		case INSPECTING:
			return SetupWindows.searching(texts, installed, this.gameSetup.inspectFraction());
		case CHECKING:
			return SetupWindows.checking(found, texts, this.gameSetup.checkFraction());
		case FOUND:
			return SetupWindows.found(found, found.folder.getAbsolutePath(), texts);
		case BLOCKED:
			return SetupWindows.blocked(found, this.gameSetup.problems(), texts);
		case FAILED:
			return SetupWindows.failed(this.gameSetup,
					(this.setupChosen != null ? this.setupChosen : new File(".")).getAbsolutePath(), texts);
		default:
			break;
		}
		if (this.setupMoved) {
			return SetupWindows.moved(texts, this.setupBroken);
		}
		if (this.dataFailed || this.setupSearched) {
			return this.setupSearching
					? SetupWindows.searching(texts, installed, this.importState.clock.fraction("search", -1, 0.9, 5))
					: SetupWindows.absent(texts, installed);
		}
		return null;
	}

	/** What the Done window offers: the archives of the original game, which stay unless the player says so. */
	private void importOriginals(final GameImportRunner runner) {
		final GameImport flow = runner.flow;
		if (flow.phase() != GameImport.Phase.DONE) {
			return;
		}
		final List<File> originals = GameImport.originals(flow.source(), runner.target());
		this.importState.originalsBytes = GameImport.bytesOf(originals);
		this.importState.originalsCount = originals.size();
	}

	/** The art of the game that was found, read where the game is; the plain look stands in until it is open. */
	private void foundArtFor(final File folder, final boolean casc, final String locale) {
		if ((folder == null) || (this.art != null)) {
			return;
		}
		final String key = folder.getAbsolutePath() + "|" + casc;
		if (key.equals(this.foundArtKey)) {
			return;
		}
		this.foundArtKey = key;
		releaseFoundArt();
		this.foundArtKey = key;
		final Thread open = new Thread(() -> {
			final DataSource source = GameArtSource.open(folder, casc, locale);
			Gdx.app.postRunnable(() -> {
				if (key.equals(this.foundArtKey) && (this.art == null)) {
					this.foundSource = source;
				}
				else {
					closeSource(source);
				}
			});
		}, "FoundGameArt");
		open.setDaemon(true);
		open.start();
	}

	private static void closeSource(final DataSource source) {
		if (source == null) {
			return;
		}
		try {
			source.close();
		}
		catch (final IOException e) {
			LauncherLog.w("The found game's data could not be closed", e);
		}
	}

	private LauncherArt foundArtReady() {
		if ((this.foundArt == null) && (this.foundSource != null)) {
			final boolean reforged = SkinArt.REFORGED_SKIN.equals(SkinChoice.resolve(
					this.preferences.getString(LauncherKeys.KEY_SKIN, null),
					this.foundSource.has("webui\\common\\homescreen.jpg")));
			this.foundArt = new LauncherArt(this.foundSource, reforged);
		}
		return this.foundArt;
	}

	private void releaseFoundArt() {
		if (this.foundArt != null) {
			this.foundArt.dispose();
			this.foundArt = null;
		}
		closeSource(this.foundSource);
		this.foundSource = null;
		this.foundArtKey = "";
	}

	/** Draws the window over the launcher once game data exists: the installed game's skin, whole screen. */
	private void drawSetupOverHome() {
		final SetupWindow window = setupWindow();
		if (window == null) {
			this.dialog = Dialog.NONE;
			return;
		}
		final SetupWindow.Act act = SetupWindowView.draw(this.gui, this.board, this.art, emblem(),
				window);
		if (act != null) {
			playClick();
			setupAct(act);
		}
	}

	/** What the buttons of the windows do. */
	private void setupAct(final SetupWindow.Act act) {
		final GameImportRunner runner = this.gameImport;
		final boolean importing = (runner != null) && (runner.flow.phase() != GameImport.Phase.IDLE);
		switch (act) {
		case CANCEL:
			setupCancel(runner, importing);
			break;
		case CHOOSE_FOLDER:
		case ANOTHER_FOLDER:
			if (importing) {
				closeGameImport(runner);
			}
			chooseFolder();
			break;
		case CONTINUE:
			this.gameSetup.useWhereItIs(importTarget());
			break;
		case IMPORT: {
			final GameSetup.Found found = this.gameSetup.found();
			if (found != null) {
				final File folder = found.folder;
				this.gameSetup.reset();
				planGameImport(folder);
			}
			break;
		}
		case RETRY:
			if (importing) {
				retryGameImport(runner);
			}
			break;
		case CLOSE:
			if (importing) {
				final File source = runner.flow.source();
				closeGameImport(runner);
				if (source != null) {
					startSetup(source);
				}
			}
			break;
		case REPORT:
			if (importing && !this.makingReport) {
				makeReport(importLog(runner.flow));
			}
			break;
		case START_OVER:
			if (importing) {
				runner.startOver();
			}
			break;
		case RESUME:
			if (importing) {
				runner.flow.start();
				runner.build();
			}
			break;
		case PLAY:
			if (importing) {
				runner.flow.reset();
				this.dialog = Dialog.NONE;
				useDataFolder(runner.target());
			}
			break;
		case ASK_DELETE_ORIGINALS:
			this.importState.askingDelete = true;
			break;
		case KEEP_ORIGINALS:
			this.importState.askingDelete = false;
			break;
		case DELETE_ORIGINALS:
			if (importing) {
				deleteOriginals(runner, GameImport.originals(runner.flow.source(), runner.target()));
			}
			break;
		default:
			break;
		}
	}

	/**
	 * Cancel goes back to where the player came from: a build is stopped (what it wrote is kept) and the first window
	 * shows again; any other window leaves the setup, for the launcher when game data is installed and for the first
	 * window's start otherwise.
	 */
	private void setupCancel(final GameImportRunner runner, final boolean importing) {
		final GameImport.Phase phase = importing ? runner.flow.phase() : GameImport.Phase.IDLE;
		if ((phase == GameImport.Phase.PLANNING) || (phase == GameImport.Phase.RUNNING)
				|| (phase == GameImport.Phase.PAUSED)) {
			runner.cancel();
			return;
		}
		// A game without The Frozen Throne would only be refused again; any other build goes back to its game.
		final File folder = importing && (runner.flow.failure() != GameImport.Failure.TFT_REQUIRED)
				? runner.flow.source()
				: null;
		if (importing) {
			closeGameImport(runner);
		}
		this.gameSetup.reset();
		if (this.art != null) {
			this.dialog = Dialog.NONE;
		}
		else if (folder != null) {
			startSetup(folder);
		}
	}

	private void closeGameImport(final GameImportRunner runner) {
		runner.close();
		runner.flow.reset();
		this.dialog = Dialog.NONE;
	}

	private void retryGameImport(final GameImportRunner runner) {
		final File source = runner.flow.source();
		if (source != null) {
			runner.plan(source);
		}
	}

	/** Only when the player says so, and only the archives the build read. */
	private void deleteOriginals(final GameImportRunner runner, final List<File> originals) {
		this.importState.askingDelete = false;
		final Thread thread = new Thread(() -> {
			final long freed = GameImport.deleteOriginals(originals);
			runner.flow.log("originals deleted " + freed);
			Gdx.app.postRunnable(() -> this.importState.freedBytes = freed);
		}, "GameImportDelete");
		thread.setDaemon(true);
		thread.start();
	}

	/** The build's log for a problem report, beside the session logs; null when it cannot be written. */
	private static File importLog(final GameImport flow) {
		final File log = new File("Logs", "import-log.txt").getAbsoluteFile();
		final StringBuilder text = new StringBuilder("Game data import\n");
		for (final String line : flow.logLines()) {
			text.append(line).append('\n');
		}
		try {
			log.getParentFile().mkdirs();
			Files.write(log.toPath(), text.toString().getBytes(StandardCharsets.UTF_8));
			return log;
		}
		catch (final IOException e) {
			LauncherLog.w("Unable to write the import log", e);
			return null;
		}
	}

	/** An import of a data package zip, unpacked next to it on its own thread while the launcher keeps drawing. */
	private final class PackageImport implements DataPackage.Progress {
		final String name;
		volatile boolean opened;
		volatile boolean cancelled;
		volatile long bytes;
		volatile long totalBytes;
		volatile int files;
		volatile int totalFiles;

		PackageImport(final String name) {
			this.name = name;
		}

		@Override
		public void update(final long bytes, final long totalBytes, final int files, final int totalFiles) {
			this.bytes = bytes;
			this.totalBytes = totalBytes;
			this.files = files;
			this.totalFiles = totalFiles;
		}

		String text() {
			if (this.cancelled) {
				return s("data_folder_import_cancelling");
			}
			if (!this.opened) {
				return s("data_folder_importing_open") + " · " + this.name;
			}
			if (this.files >= this.totalFiles) {
				return s("data_folder_importing_check");
			}
			final long percent = this.totalBytes > 0 ? (this.bytes * 100) / this.totalBytes : 0;
			return LauncherScreen.this.strings.get("data_folder_importing_detail", percent,
					LauncherStrings.size(this.bytes), LauncherStrings.size(this.totalBytes), this.files,
					this.totalFiles);
		}
	}

	/**
	 * Unpacks a data package into a folder named after the zip, beside it; a folder of that name that is not an earlier
	 * import of a package is left alone and another name is taken. A graphics set is added to the data folder in use.
	 */
	private void importPackage(final File zip) {
		if (this.packageImport != null) {
			return;
		}
		final String base = zip.getName().replaceAll("(?i)\\.zip$", "");
		File target = new File(zip.getAbsoluteFile().getParentFile(), base);
		for (int i = 2; target.exists() && !new File(target, DataPackage.MARKER).isFile(); i++) {
			target = new File(zip.getAbsoluteFile().getParentFile(), base + " (" + i + ")");
		}
		final File packageFolder = target;
		// An installed game is read in place and never written to, so a graphics set has nothing to join there.
		final File current = installedGame() ? null : dataFolder();
		final File[] into = { packageFolder };
		final PackageImport job = new PackageImport(zip.getName());
		this.packageImport = job;
		this.dataStatus = "";
		this.importInterrupted = null;
		final Thread thread = new Thread(() -> {
			String problem = null;
			try (DataPackage dataPackage = DataPackage.open(zip)) {
				if (dataPackage.addsToClassic() && (current != null)) {
					into[0] = current;
				}
				DataPackage.noteImport(this.preferences, into[0], job.name);
				job.update(0, dataPackage.totalBytes, 0, dataPackage.fileCount());
				job.opened = true;
				dataPackage.importInto(into[0], job, () -> job.cancelled);
			}
			catch (final DataPackage.ImportException e) {
				LauncherLog.w("Game data import from " + zip + " stopped", e);
				problem = problemText(job.name, e);
			}
			catch (final IOException | RuntimeException e) {
				LauncherLog.w("Game data import from " + zip + " failed", e);
				problem = this.strings.get("data_folder_import_not_zip", job.name);
			}
			finally {
				DataPackage.forgetImport(into[0]);
			}
			final String failed = problem;
			Gdx.app.postRunnable(() -> {
				this.packageImport = null;
				if (failed != null) {
					this.dataStatus = failed;
				}
				else {
					useDataFolder(into[0]);
				}
			});
		}, "DataImport");
		thread.setDaemon(true);
		thread.start();
	}

	private String problemText(final String name, final DataPackage.ImportException failure) {
		switch (failure.problem) {
		case NO_MARKER:
			return this.strings.get("data_folder_import_no_marker", name);
		case INCOMPLETE:
			return this.strings.get("data_folder_import_incomplete", name, failure.file);
		case UNSAFE_PATH:
			return this.strings.get("data_folder_import_unsafe", name, failure.file);
		case UNSUPPORTED:
			return this.strings.get("data_folder_import_unsupported", name, failure.file);
		case NO_SPACE: {
			final String[] sizes = failure.file.split(" / ");
			if (sizes.length == 2) {
				return this.strings.get("data_folder_import_no_space", LauncherStrings.size(Long.parseLong(sizes[1])),
						LauncherStrings.size(Long.parseLong(sizes[0])));
			}
			return this.strings.get("data_folder_import_io", name, failure.file);
		}
		case DAMAGED:
			return this.strings.get("data_folder_import_damaged", name, failure.file);
		case NO_GAME_DATA:
			return this.strings.get("data_folder_import_no_game_data", name);
		case NO_CLASSIC:
			return this.strings.get("data_folder_import_no_classic", name, failure.file);
		case NO_CLASSIC_LANGUAGE:
			return this.strings.get("data_folder_import_no_classic_language", name,
					GameLanguage.displayName(failure.file));
		case NOT_WRITABLE:
			return this.strings.get("data_folder_import_not_writable", name);
		case CANCELLED:
			return s("data_folder_import_cancelled");
		case IO:
			return this.strings.get("data_folder_import_io", name, failure.file.isEmpty() ? name : failure.file);
		default:
			return this.strings.get("data_folder_import_not_zip", name);
		}
	}

	/** Reads other game data, once the frame whose button or dialog asked for it is drawn with the art it began with. */
	private void reopen(final DataTable ini, final File file) {
		Gdx.app.postRunnable(() -> reopenNow(ini, file));
	}

	private void reopenNow(final DataTable ini, final File file) {
		stopRenderer();
		disposeCursor();
		stopMusic();
		if (this.art != null) {
			disposeArt(this.art);
			this.art = null;
		}
		if (this.nextArt != null) {
			this.nextArt.dispose();
			this.nextArt = null;
		}
		if (this.click != null) {
			this.click.dispose();
			this.click = null;
		}
		if (this.catalog != null) {
			this.catalog.close();
			this.catalog = null;
		}
		this.ini = ini;
		this.iniFile = file;
		LauncherLanguage.useData(ini);
		WarsmashConstants.loadConstants(ini.get("Emulator"), ini);
		readStrings();
		this.data = null;
		this.hotkeys = null;
		this.readingHotkeys = false;
		openData();
	}

	// ---------------------------------------------------------------- Profiles

	void selectProfile(final String name) {
		playClick();
		this.profiles.select(name);
		this.profilePages.forget();
		readCatalog();
		showPage(Page.HOME);
	}

	/** The profile page, on one of its tabs. */
	void openProfile(final int tab) {
		this.profilePages.open(tab);
		showPage(Page.PROFILE);
	}

	void openPortraitDialog(final String name) {
		this.profileShown = name;
		this.dialog = Dialog.PORTRAIT;
	}

	void askRenameProfile(final String name) {
		this.profileShown = name;
		this.renameField.setLength(0);
		this.renameField.append(name);
		this.gui.focus = "rename";
		this.dialog = Dialog.RENAME;
	}

	void askDeleteProfile(final String name) {
		if (this.profiles.names().size() > 1) {
			this.profileShown = name;
			this.dialog = Dialog.DELETE_PROFILE;
		}
	}

	StringBuilder nameField() {
		return this.nameField;
	}

	/** Plays the replay of a game of the profile's log, returning to the profile page afterwards. */
	void playReplay(final GameCatalog.ReplayEntry entry) {
		startReplay(entry, Page.PROFILE);
	}

	private CampaignCatalog catalogOfCampaigns() {
		return this.campaigns == null ? null : this.campaigns.catalog;
	}

	// ---------------------------------------------------------------- dialogs

	private void drawDialog() {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		g.fill(0, 0, b.width, b.height, 0xAB000000);
		switch (this.dialog) {
		case EXIT:
			question(s("launcher_exit"), "", new String[] { s("game_no"), s("game_yes") }, choice -> {
				if (choice == 1) {
					Gdx.app.exit();
				}
			}, 0);
			break;
		case MESSAGE:
			question(this.messageTitle, this.messageLine, new String[] { s("game_ok") }, choice -> {
			}, 0);
			break;
		case NOT_STARTED:
			question(this.messageTitle, this.messageLine, new String[] { s("game_ok"), s("options_report") }, choice -> {
				if (choice == 1) {
					if (DesktopSessionLog.enabled() && !this.makingReport) {
						makeReport(null);
					}
					else {
						// There the report waits for the session logs to be switched on, or is being made.
						this.optionsTab = LauncherOptions.Tab.DEV.ordinal();
						showPage(Page.OPTIONS);
					}
				}
			}, 0);
			break;
		case REPORT_MADE: {
			final ProblemReport.Result made = this.reportMade;
			String line = made == null ? ""
					: s("options_report_done").replace("%1$s", ProblemReport.shownPath(made.file)).replace("%2$s",
							LauncherNumbers.decimals(made.size / (double) (1 << 20), 1) + " MB");
			if ((made != null) && !made.leftOut.isEmpty()) {
				line += "\n" + s("options_report_left_out").replace("%1$s", String.join("; ", made.leftOut));
			}
			question(s("options_report"), line,
					new String[] { s("options_report_ok"), s("options_report_copy"), s("options_report_show") },
					choice -> {
						if ((choice == 1) && (made != null)) {
							Gdx.app.getClipboard().setContents(made.issueText);
						}
						else if ((choice == 2) && (made != null)) {
							revealReport(made.file);
						}
					}, 0);
			break;
		}
		case GAME_IMPORT:
		case GAME_SETUP:
			drawSetupOverHome();
			break;
		case SESSION_LOGS_ON:
			question(s("session_logs_title"), NamedPlaces.sessionLogQuestion(NamedPlaces.captureButton(this::glue)),
					new String[] { s("crash_logs_cancel"), s("crash_logs_turn_on") }, choice -> {
						if (choice == 1) {
							setSessionLogs(true);
						}
					}, 0);
			break;
		case SESSION_LOG_NOTICE:
			question(s("session_logs_notice_title"), NamedPlaces.sessionLogNotice(glue("KEY_OPTIONS")), new String[] { s("game_ok") },
					choice -> {
					}, 0);
			break;
		case UNLOCK_CAMPAIGN: {
			final GameCatalog.UnlockEntry entry = this.unlockAsked;
			question(s("unlock_title"), s("unlock_line"), new String[] { s("unlock_cancel"), s("unlock_turn_on") },
					choice -> {
						if ((choice == 1) && (entry != null)) {
							this.preferences.edit().putBoolean(LauncherKeys.KEY_UNLOCK_ASKED, true).apply();
							setUnlocked(entry, true);
						}
					}, 0);
			break;
		}
		case DELETE_SAVE: {
			final GameCatalog.SaveEntry entry = this.saveList == null ? null : chosenSave();
			question(s("game_delete_save").replace("%1$s", entry == null ? "" : entry.name), "",
					new String[] { s("game_no"), s("game_yes") }, choice -> {
						if ((choice == 1) && (entry != null)) {
							this.saveList.remove(entry);
							deleteFile(entry.file, this::readSaves);
						}
					}, 0);
			break;
		}
		case DELETE_PROFILE: {
			final String name = this.profileShown;
			question(String.format(Locale.ROOT, glue("CONFIRM_DELETE_PROFILE", s("profile_delete_fallback")), name),
					s("profile_delete_line"), new String[] { s("game_no"), s("game_yes") }, choice -> {
						if (choice == 1) {
							this.profiles.delete(name, this.disk, () -> {
								this.profilePages.forget();
								readCatalog();
							});
							this.profileShown = null;
							this.profilePages.forget();
						}
					}, 0);
			break;
		}
		case LAN_IP:
		case LAN_NOTICE:
		case LAN_BLOCK:
		case LAN_LEAVE:
		case LAN_KICK:
		case LAN_MAP:
			this.lan.dialog(this.dialog);
			break;
		case RENAME:
			renameDialog();
			break;
		case DELETE_REPLAY: {
			final GameCatalog.ReplayEntry entry = this.replayList == null ? null : chosenReplay();
			question(s("replay_delete").replace("%1$s", entry == null ? "" : entry.name), "",
					new String[] { s("game_no"), s("game_yes") }, choice -> {
						if ((choice == 1) && (entry != null)) {
							this.replayList.remove(entry);
							deleteFile(entry.file, this::readReplays);
						}
					}, 0);
			break;
		}
		case DELETE_MAP: {
			final GameCatalog.MapEntry entry = this.deletedMap;
			question(s("game_delete_map").replace("%1$s", GlueText.plain(entry.label)), "",
					new String[] { s("game_no"), s("game_yes") }, choice -> {
						if (choice == 1) {
							deleteMap(entry);
						}
					}, 0);
			break;
		}
		case DELETE_CAMPAIGN: {
			final CampaignCatalog.Entry entry = this.deletedCampaign;
			final String name = entry.getData().getName();
			question(this.strings.get("campaign_delete", GlueText.plain(glue(name, name)), entry.getCustomFile().getName()),
					"", new String[] { s("game_no"), s("game_yes") }, choice -> {
						if (choice == 1) {
							deleteCampaign(entry);
						}
					}, 0);
			break;
		}
		case BACKUP_ASK: {
			final File file = this.askedBackup;
			question(PlayerBackup.question(this.askedBackupMade), s("backup_ask_line"), new String[] { s("game_no"), s("game_yes") }, choice -> {
				if (choice == 1) {
					restoreBackup(file);
				}
			}, 0);
			break;
		}
		case BACKUP_BUSY:
			question(this.messageTitle, "", new String[0], choice -> {
			}, -1);
			break;
		case RENAME_REPLAY:
			renameReplayDialog();
			break;
		case TRY_REPLAY: {
			final GameCatalog.ReplayEntry entry = this.triedReplay;
			// The original asks before it plays a replay of another version, ignoring the recorded checksums.
			question(glue("REPLAY_CONFIRM"),
					entry == null ? "" : entry.problemText(glue("REPLAY_CONFIRM_DESC", s("replay_other_version"))),
					new String[] { s("game_no"), s("game_yes") }, choice -> {
						if ((choice == 1) && (entry != null)) {
							launchGame(LaunchRequest.replay(entry, true), Page.REPLAY);
						}
					}, 0);
			break;
		}
		case OVERWRITE_REPLAY: {
			final GameCatalog.ReplayEntry entry = this.renamingReplay;
			final String name = this.renameField.toString().trim();
			question(glue("OVERWRITE_REPLAY_MESSAGE", s("replay_overwrite")), "",
					new String[] { s("game_no"), s("game_yes") }, choice -> {
						if ((choice == 1) && (entry != null)) {
							renameReplay(entry, name);
						}
					}, 0);
			break;
		}
		case IMPORT_REPLACE: {
			final Runnable replace = this.importReplaceAction;
			// Destructive: No comes first and is the plain way out.
			question(glue("IMPORT_REPLACE_MESSAGE", this.importReplaceQuestion), "",
					new String[] { s("game_no"), s("game_yes") }, choice -> {
						if ((choice == 1) && (replace != null)) {
							replace.run();
						}
					}, 0);
			break;
		}
		case MAPDL_CONSENT:
			this.mapsPage.drawConsent();
			break;
		case PORTRAIT:
			portraitDialog();
			break;
		case UPDATE: {
			final UpdateCheck.Release latest = this.updateRelease;
			if (latest.isUnknown()) {
				question(s("update_title"), s("update_unknown"), new String[] { s("update_github"), s("update_continue") },
						choice -> {
							UpdateCheck.dismissUnknown();
							if (choice == 0) {
								Gdx.net.openURI(latest.pageUrl);
							}
						}, 1);
				break;
			}
			question(s("update_title"),
					s("update_offer_desktop").replace("%1$s", latest.tag).replace("%2$s", GameReplays.engineVersion()),
					new String[] { s("update_github"), s("update_later"), s("update_skip") }, choice -> {
						if (choice == 0) {
							Gdx.net.openURI(latest.pageUrl);
						}
						else if (choice == 2) {
							this.preferences.edit().putString(LauncherKeys.KEY_UPDATE_SKIPPED, latest.tag).apply();
						}
					}, 1);
			break;
		}
		case ADVANCED: {
			final float w = 1120;
			final float h = 600;
			final float x = (b.width - w) / 2;
			final float y = (b.height - h) / 2;
			g.dialog(x, y, w, h);
			advancedOptions(x + 46, y + 36, w - 92, 96, 40, 24, 30);
			if (g.button("advancedOk", s("game_ok"), (x + w) - 34 - 320, (y + h) - 34 - 96, 320, 96, 30,
					Gui.TONE_NORMAL) || g.keys.contains(Input.Keys.ENTER)) {
				this.dialog = Dialog.NONE;
			}
			break;
		}
		default:
			break;
		}
	}

	/** The places of a question box on this board. */
	QuestionLayout questionLayout(final QuestionLayout.Style style, final String title, final String line,
			final String[] buttons) {
		return QuestionLayout.of(style, this.gui, title, line, buttons, this.board.width - 40, this.board.height - 40);
	}

	/** A question box: the title, a line and its buttons; Enter takes the first button, the safe one. */
	void question(final String title, final String line, final String[] buttons,
			final java.util.function.IntConsumer chosen, final int enterChoice) {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final QuestionLayout.Style style = QuestionLayout.Style.desktop(b);
		final QuestionLayout at = questionLayout(style, title, line, buttons);
		final float edge = QuestionLayout.Style.desktopEdge(b);
		final float icon = QuestionLayout.Style.desktopPicture(b);
		final float x = (b.width - at.width) / 2;
		final float y = (b.height - at.height) / 2;
		g.dialog(x, y, at.width, at.height);
		g.image(SkinArt.QUESTION, x + edge + 20, y + edge + 20, icon, icon);
		g.lines(title, x + at.textX, y + at.titleY, at.textW, at.titleH, at.titleSize, g.palette.gold, Align.left);
		g.lines(line, x + at.textX, y + at.lineY, at.textW, at.lineH, at.lineSize, g.palette.text, Align.left);
		float bx = (x + at.width) - style.buttonInset - (buttons.length * at.buttonW)
				- ((buttons.length - 1) * style.buttonGap);
		int choice = -1;
		for (int i = 0; i < buttons.length; i++) {
			if (g.button("question" + i, buttons[i], bx, y + at.buttonY, at.buttonW, style.buttonH, at.buttonText,
					Gui.TONE_NORMAL)) {
				choice = i;
			}
			bx += at.buttonW + style.buttonGap;
		}
		if (g.keys.contains(Input.Keys.ENTER)) {
			choice = enterChoice;
		}
		if (choice >= 0) {
			playClick();
			this.dialog = Dialog.NONE;
			chosen.accept(choice);
		}
	}

	/** The height of a dialog's action button with its holder: the blue button keeps the size the skin gives it. */
	private float actionH(final float inner) {
		return this.art.reforged || !this.art.has(SkinArt.HOLDER) ? inner
				: inner / (1 - (2 * SkinArt.HOLDER_RIM));
	}

	private void renameDialog() {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final boolean t = b.tablet;
		final float w = t ? 1400 : 1000;
		final float h = (t ? 560 : 400) + (actionH(t ? 112 : 96) - (t ? 112 : 96));
		final float x = (b.width - w) / 2;
		final float y = (b.height - h) / 2;
		final float edge = t ? 48 : 32;
		g.dialog(x, y, w, h);
		g.text(s("profile_rename_title"), x + edge + 20, y + edge + 10, w, t ? 70 : 50, t ? 44 : 32, g.palette.gold,
				Align.left);
		g.focus = "rename";
		g.field("rename", this.renameField, x + edge + 20, y + edge + (t ? 100 : 70), w - (2 * edge) - 40,
				t ? 112 : 80, t ? 40 : 28, Profiles.MAX_NAME, s("profile_name"));
		final Profiles.NameProblem problem = this.profiles.check(this.renameField.toString(), this.profileShown);
		final String problemText = problem == Profiles.NameProblem.EMPTY ? s("profile_needs_name")
				: problem == Profiles.NameProblem.TAKEN ? s("profile_name_taken")
						: problem == Profiles.NameProblem.CHARACTERS ? s("profile_name_characters") : "";
		g.text(problemText, x + edge + 20, y + edge + (t ? 220 : 160), w - (2 * edge) - 40, t ? 50 : 36,
				t ? 30 : 22, SkinArt.Palette.DANGER_TEXT, Align.left);
		final float buttonW = t ? 360 : 260;
		final float buttonH = t ? 112 : 96;
		final float outerH = actionH(buttonH);
		final float by = (y + h) - edge - 20 - outerH;
		boolean close = false;
		if (g.framedButton("renameCancel", glue("CANCEL"), (x + w) - edge - 20 - (2 * buttonW) - 32, by, buttonW,
				outerH, t ? 40 : 30, Gui.TONE_NORMAL)) {
			close = true;
		}
		if ((g.framedButton("renameOk", s("game_ok"), (x + w) - edge - 20 - buttonW, by, buttonW, outerH, t ? 40 : 30,
				problem == Profiles.NameProblem.NONE ? Gui.TONE_NORMAL : Gui.TONE_OFF)
				|| g.keys.contains(Input.Keys.ENTER)) && (problem == Profiles.NameProblem.NONE)) {
			final String typed = this.renameField.toString().trim();
			final String old = this.profileShown;
			this.profiles.rename(old, typed, this.disk, renamed -> {
				if (renamed) {
					if (old.equals(this.profileShown)) {
						this.profileShown = typed;
					}
					this.profilePages.renamed(old, typed);
					// Its saves are in the folder of the new name now; the Load page reads them again.
					this.saveList = null;
				}
			});
			close = true;
		}
		if (close) {
			playClick();
			g.focus = null;
			this.dialog = Dialog.NONE;
		}
	}

	private void portraitDialog() {
		final Gui g = this.gui;
		final LauncherBoard b = this.board;
		final boolean t = b.tablet;
		final float w = Math.min(b.width - 80, t ? 2200 : 1400);
		final float h = Math.min(b.height - 80, t ? 1500 : 680);
		final float x = (b.width - w) / 2;
		final float y = (b.height - h) / 2;
		final float edge = t ? 48 : 32;
		g.dialog(x, y, w, h);
		g.text(s("profile_choose_portrait"), x + edge + 20, y + edge, w, t ? 80 : 56, t ? 44 : 32, g.palette.gold,
				Align.left);
		final float cell = t ? 150 : 100;
		final float gap = t ? 16 : 10;
		final float gx = x + edge + 20;
		final float gy = y + edge + (t ? 100 : 70);
		final float gw = w - (2 * edge) - 40;
		final float gh = h - (2 * edge) - (t ? 100 : 70) - (t ? 140 : 110) - (actionH(t ? 112 : 96) - (t ? 112 : 96));
		final int columns = Math.max(1, (int) ((gw + gap) / (cell + gap)));
		final List<Integer> all = new ArrayList<>();
		for (final SkinArt.PortraitGroup group : SkinArt.portraitGroups(this.art.reforged)) {
			for (final int portrait : group.portraits) {
				if ((portrait >= 0) && !all.contains(portrait)) {
					all.add(portrait);
				}
			}
		}
		final int rows = (all.size() + columns - 1) / columns;
		// The chosen portrait's frame reaches past its cell, so the list leaves room for it round the edges.
		final FrameGeometry frame = this.art.reforged ? this.art.geometry(SkinArt.PORTRAIT_ACTIVE)
				: FrameGeometry.WHOLE;
		final float frameW = cell * frame.fitScaleX();
		final float frameH = cell * frame.fitScaleY();
		final float room = (cell * (frame.fitScale() - 1)) / 2;
		final float offset = g.beginList("portraits", gx - room, gy - room, gw + (2 * room), gh + (2 * room),
				(rows * (cell + gap)) + room);
		final int current = this.profiles.portrait(this.profileShown);
		final List<float[]> framed = new ArrayList<>();
		for (int i = 0; i < all.size(); i++) {
			final int portrait = all.get(i);
			final float px = gx + ((i % columns) * (cell + gap));
			final float py = (gy + ((i / columns) * (cell + gap))) - offset;
			if (((py + cell) < gy) || (py > (gy + gh))) {
				continue;
			}
			final boolean locked = this.profilePages.portraitLocked(portrait);
			final TextureRegion image = locked ? this.art.muted(SkinArt.portraitFile(portrait))
					: this.art.portrait(portrait);
			if (!this.art.has(SkinArt.portraitFile(portrait))) {
				continue;
			}
			final int state = g.hit("portrait" + portrait, px, py, cell, cell);
			g.cover(image, px, py, cell, cell, 0.5f);
			if (locked) {
				if ((state & Gui.HOVER) != 0) {
					g.tip(this.profilePages.portraitTip(portrait));
				}
				continue;
			}
			if ((portrait == current) || ((state & Gui.HOVER) != 0)) {
				framed.add(new float[] { px, py });
			}
			if ((state & Gui.CLICK) != 0) {
				playClick();
				this.profiles.setPortrait(this.profileShown, portrait);
			}
		}
		// Reforged's frame is drawn so large that its opening is the cell, over the neighbours it reaches, after every
		// portrait; the classic glow is the cell's own size.
		for (final float[] at : framed) {
			final float frameX = (at[0] + (cell / 2)) - (frameW * frame.fitCentreX());
			final float frameY = (at[1] + (cell / 2)) - (frameH * frame.fitCentreY());
			if (frame == FrameGeometry.WHOLE) {
				g.image(SkinArt.PORTRAIT_ACTIVE, frameX, frameY, frameW, frameH);
			}
			else {
				g.imageOutside(this.art.image(SkinArt.PORTRAIT_ACTIVE), frameX, frameY, frameW, frameH, frame.fitLeft,
						frame.fitTop, frame.fitRight, frame.fitBottom);
			}
		}
		g.endList();
		final float buttonW = t ? 360 : 260;
		final float buttonH = t ? 112 : 96;
		if (g.framedButton("portraitOk", s("game_ok"), (x + w) - edge - 20 - buttonW,
				(y + h) - edge - 20 - actionH(buttonH), buttonW, actionH(buttonH), t ? 40 : 30, Gui.TONE_NORMAL) || g.keys.contains(Input.Keys.ENTER)) {
			playClick();
			this.dialog = Dialog.NONE;
		}
	}

	// ---------------------------------------------------------------- navigation and games

	void showPage(final Page next) {
		if (next == Page.LAN) {
			this.lan.opened();
		}
		else if (this.page == Page.LAN) {
			this.lan.closed();
		}
		if (next != Page.MISSIONS) {
			this.campaignResult = null;
		}
		if (next != Page.MAPS) {
			this.mapsPage.closed();
		}
		this.pendingStart = false;
		if (next != this.page) {
			readList(next);
		}
		this.gui.closeMenu();
		this.gui.focus = null;
		this.capturing = null;
		this.page = next;
	}

	/** Esc: closes a menu or dialog, else goes back a page; Home asks to exit. */
	private void back() {
		if (this.gui.menuOpen()) {
			this.gui.closeMenu();
			return;
		}
		if (this.dialog != Dialog.NONE) {
			// The home page stays out of reach until the game data is made.
			if ((this.dialog == Dialog.GAME_IMPORT) && (this.gameImport != null) && this.gameImport.flow.busy()) {
				return;
			}
			if (this.dialog == Dialog.BACKUP_BUSY) {
				return;
			}
			if (this.dialog == Dialog.GAME_SETUP) {
				setupAct(SetupWindow.Act.CANCEL);
				return;
			}
			this.dialog = Dialog.NONE;
			this.gui.focus = null;
			return;
		}
		switch (this.page) {
		case HOME:
			this.dialog = Dialog.EXIT;
			break;
		case PROFILE:
			if (!this.profilePages.back()) {
				showPage(Page.HOME);
			}
			break;
		case MISSIONS:
			if (this.campaignResult != null) {
				this.campaignResult = null;
				break;
			}
			showCampaignList();
			break;
		case MAPS:
			showPage(Page.CUSTOM);
			break;
		case LAN:
			// A lobby is left with its own button, never by a slip of the key.
			if (!this.lan.model.inSession()) {
				showPage(Page.HOME);
			}
			break;
		default:
			showPage(Page.HOME);
			break;
		}
	}

	/** Enter: the page's main action. */
	private void mainAction() {
		switch (this.page) {
		case CUSTOM:
			startCustom();
			break;
		case LAN:
			this.lan.mainAction();
			break;
		case LOAD: {
			final GameCatalog.SaveEntry entry = this.saveList == null ? null : chosenSave();
			if ((entry != null) && entry.loadable()) {
				launchGame(loadRequest(entry), Page.LOAD);
			}
			break;
		}
		case REPLAY:
			if (this.replayList != null) {
				startReplay(chosenReplay());
			}
			break;
		case PROFILE:
			break;
		default:
			break;
		}
	}

	private LaunchRequest loadRequest(final GameCatalog.SaveEntry entry) {
		return LaunchRequest.load(entry, this.campaigns == null ? null : this.campaigns.catalog);
	}

	/** The rows are built every frame; the folder's build file is read once per folder. */
	private boolean unsupportedCasc(final File folder) {
		if (!Objects.equals(folder, this.cascCheckedFolder)) {
			this.cascUnsupported = DataFolderCheck.isUnsupportedCasc(folder);
			this.cascCheckedFolder = folder;
		}
		return this.cascUnsupported;
	}

	/**
	 * Starts a game in this window; the launcher comes back when it ends, on the page given. A map the engine cannot
	 * play is refused here, before the engine is started.
	 */
	void launchGame(final LaunchRequest request, final Page returnPage) {
		final LaunchGuard.Blocked blocked = LaunchGuard.check(request);
		if (blocked != null) {
			this.lan.blocked(blocked, () -> launchGame(request, returnPage));
			return;
		}
		if (this.launching || this.checkingMap) {
			return;
		}
		if (!request.needsCheck() || (this.catalog == null)) {
			beginLaunch(request, returnPage);
			return;
		}
		this.checkingMap = true;
		this.catalog.launchCheck(request, check -> {
			this.checkingMap = false;
			if (check == null) {
				// the catalog was closed during the check: the lobby must not wait for a game that never starts
				if (request.lan) {
					this.lan.model.launchFailed();
				}
			}
			else if (check.ready()) {
				beginLaunch(request, returnPage);
			}
			else if (request.lan) {
				this.lan.model.launchRefused(check.issue);
			}
			else if (check.gone || check.changed) {
				launchAnew(request, returnPage, check.gone);
			}
			else {
				message(s("game_not_started"), s(check.issue.message));
			}
		});
	}

	/**
	 * The file of a list's entry is gone or another one since the list was read: the list is read again, and what was
	 * started is started as the list has it now, or the reason told why it cannot be.
	 */
	private void launchAnew(final LaunchRequest request, final Page returnPage, final boolean gone) {
		final Page from = this.page;
		if (request.saveFile != null) {
			this.catalog.saves(latest(CatalogList.SAVES, found -> {
				this.saveList = found;
				if (this.page != from) {
					return;
				}
				final GameCatalog.SaveEntry entry = GameCatalog.saveNamed(found, request.saveFile);
				if (entry == null) {
					message(s("game_cannot_load"), request.saveFile);
				}
				else if (!entry.loadable()) {
					message(s("game_cannot_load"), entry.reasonText(this::s));
				}
				else {
					launchGame(loadRequest(entry), returnPage);
				}
			}));
		}
		else if (request.replayFile != null) {
			this.catalog.replays(latest(CatalogList.REPLAYS, found -> {
				this.replayList = found;
				if (this.page != from) {
					return;
				}
				final GameCatalog.ReplayEntry entry = GameCatalog.replayOf(found, request.replayFile);
				if ((entry == null) || entry.damaged) {
					message(s("game_not_started"), s("replay_damaged"));
				}
				else {
					startReplay(entry, returnPage);
				}
			}));
		}
		else if (request.customMap != null) {
			readMaps();
			if (gone) {
				message(s("game_not_started"), s(MapIssue.MISSING.message));
			}
			else if (from == Page.CUSTOM) {
				this.pendingStart = true;
				loadMapDetails(request.customMap);
			}
		}
		else {
			readCampaigns();
			message(s("game_not_started"), s(MapIssue.MISSING.message));
		}
	}

	private void message(final String title, final String line) {
		this.messageTitle = title;
		this.messageLine = line;
		this.dialog = Dialog.MESSAGE;
	}

	private void beginLaunch(final LaunchRequest request, final Page returnPage) {
		final LaunchGuard.Blocked blocked = LaunchGuard.check(request);
		if (blocked != null) {
			this.lan.blocked(blocked, () -> launchGame(request, returnPage));
			return;
		}
		if (this.launching) {
			return;
		}
		this.launching = true;
		playClick();
		request.profile = this.profiles.current();
		request.edition = roc() ? LauncherKeys.EDITION_ROC : LauncherKeys.EDITION_TFT;
		request.skin = this.art.reforged ? SkinArt.REFORGED_SKIN : SkinArt.CLASSIC_SKIN;
		if (this.art.reforged) {
			request.portrait = this.profiles.portrait(request.profile) + 1;
		}
		final LauncherStore.Edit edit = this.preferences.edit()
				.putString(LauncherKeys.KEY_RETURN_PAGE, returnPage.name())
				.putLong(LauncherKeys.KEY_LAUNCHED, System.currentTimeMillis());
		if ((request.saveFile != null) && (request.campaign >= 0)) {
			// A campaign mission's save ends on its campaign's result, over that campaign as a mission started from
			// its list does.
			edit.putInt(LauncherKeys.KEY_CAMPAIGN, request.campaign);
			if (request.customCampaign != null) {
				edit.putString(LauncherKeys.KEY_CUSTOM_CAMPAIGN, request.customCampaign);
			}
			if (request.mission >= 0) {
				edit.putInt(LauncherKeys.KEY_MISSION, request.mission);
			}
			else {
				edit.remove(LauncherKeys.KEY_MISSION);
			}
		}
		edit.commit();
		this.disk.then(() -> startGame(request));
	}

	/** Leaves the launcher for the game, once what was pressed before is on the disk, which the game reads. */
	private void startGame(final LaunchRequest request) {
		stopMusic();
		stopRenderer();
		disposeCursor();
		this.launched = request;
		// The Options page writes the touch and graphics settings to the file, which the next game reads anew.
		this.ini = com.etheller.warsmash.desktop.DesktopLauncher.loadWarsmashIni(this.iniFile.getPath());
		com.etheller.warsmash.desktop.DesktopLauncher.installTouchInput(this.ini);
		GraphicsSettings.apply(this.ini, graphicsSet(), textureSize(), renderScalePercent());
		this.menuScreen = new WarsmashGdxMenuScreen(this.ini, this.game);
		// The game reads the data the launcher has open rather than opening it again beside it.
		this.menuScreen.setGameData(this.data);
		request.prepare(this.menuScreen);
		this.menuScreen.setGameEndListener(new WarsmashGdxMenuScreen.GameEndListener() {
			@Override
			public void gameEnded(final GameResult result) {
				Gdx.app.postRunnable(() -> LauncherScreen.this.gameEnded(result));
			}

			@Override
			public void gameLeft(final GameResult result) {
				describe(result);
				record(result, () -> {
				});
			}
		});
		this.menuScreen.whenLoaded(menu -> {
			if (!request.start(menu)) {
				LauncherLog.w("The launcher asked for a game the engine cannot start: " + request);
				final GameResult failed = new GameResult();
				failed.result = "error";
				failed.map = request.mapFile;
				failed.reason = menu.mapLoadFailureReason();
				failed.issue = menu.mapLoadFailureIssue();
				Gdx.app.postRunnable(() -> gameEnded(failed));
			}
		});
		this.game.setScreen(this.menuScreen);
	}

	/** What the engine leaves to the launcher to say of a result. */
	private void describe(final GameResult returned) {
		returned.source = this.launched == null ? LaunchRequest.SOURCE_LOAD : this.launched.source(returned);
		returned.profile = this.launched == null ? "" : this.launched.profile;
		returned.finished = System.currentTimeMillis();
	}

	private void gameEnded(final GameResult returned) {
		final String result = returned.result;
		final WarsmashGdxMenuScreen menu = this.menuScreen;
		this.menuScreen = null;
		this.launching = false;
		this.game.setScreen(this);
		if (menu != null) {
			try {
				menu.dispose();
			}
			catch (final RuntimeException e) {
				LauncherLog.w("Unable to let go of the engine's menu", e);
			}
		}
		final boolean lanGame = (this.launched != null) && this.launched.lan;
		if (lanGame) {
			this.lan.gameEnded();
		}
		describe(returned);
		this.launched = null;
		Page next;
		try {
			next = Page.valueOf(this.preferences.getString(LauncherKeys.KEY_RETURN_PAGE, Page.HOME.name()));
		}
		catch (final IllegalArgumentException e) {
			next = Page.HOME;
		}
		final LauncherStore.Edit edit = this.preferences.edit().remove(LauncherKeys.KEY_LAUNCHED);
		if (CampaignResult.returnsToCampaign(returned) && (returned.campaign >= 0)
				&& (this.preferences.getInt(LauncherKeys.KEY_CAMPAIGN, -1) != returned.campaign)) {
			// The result is of the campaign the game played, which a save loaded in the game may have changed.
			edit.putInt(LauncherKeys.KEY_CAMPAIGN, returned.campaign).remove(LauncherKeys.KEY_MISSION);
		}
		if (CampaignResult.returnsToCampaign(returned) && (returned.customCampaign != null)) {
			edit.putString(LauncherKeys.KEY_CUSTOM_CAMPAIGN, returned.customCampaign);
		}
		record(returned, () -> {
			if (Profiles.logs(returned)) {
				this.profilePages.gameReturned(returned.profile);
			}
		});
		if ("victory".equals(result) && LaunchRequest.SOURCE_CAMPAIGN.equals(returned.source)) {
			edit.remove(LauncherKeys.KEY_MISSION);
		}
		edit.apply();
		this.goingOn = CampaignResult.goesStraightOn(returned);
		readCatalog();
		startRenderer();
		updateMusic();
		final boolean showResult = CampaignResult.returnsToCampaign(returned);
		if (showResult) {
			// As the Reforged campaign screen does, the mission's result comes first, over its campaign; both skins
			// share the flow and differ only in its look.
			next = Page.MISSIONS;
		}
		showPage(next);
		this.campaignResult = showResult ? returned : null;
		if (returned.loadFailure != null) {
			this.messageTitle = s("game_cannot_load");
			try {
				this.messageLine = s(GameCatalog.SaveEntry.reason(SavedGame.Loadability.valueOf(returned.loadFailure)));
			}
			catch (final IllegalArgumentException e) {
				this.messageLine = returned.loadFailure;
			}
			this.dialog = Dialog.MESSAGE;
		}
		else if (returned.failed()) {
			this.messageTitle = s("game_not_started");
			final String plain = NamedPlaces.failedStart(returned, glue("KEY_OPTIONS"));
			this.messageLine = plain != null ? plain : s(returned.issue.message);
			this.dialog = plain != null ? Dialog.NOT_STARTED : Dialog.MESSAGE;
		}
	}

	private void record(final GameResult returned, final Runnable recorded) {
		final int lobbyRace = this.preferences.getInt(LauncherKeys.KEY_LAUNCH_RACE, 0);
		final CampaignCatalog campaigns = catalogOfCampaigns();
		this.disk.run(() -> {
			this.profiles.recordGame(returned, lobbyRace, campaigns);
			this.profiles.look();
			return null;
		}, nothing -> recorded.run());
	}

	/** Deletes a file of a list, which is read again after it: a file that would not go is back in it then. */
	private void deleteFile(final File file, final Runnable gone) {
		this.disk.run(() -> {
			if (!file.delete()) {
				LauncherLog.w("Unable to delete " + file);
			}
			return null;
		}, nothing -> gone.run());
	}

	// ---------------------------------------------------------------- sound

	void playClick() {
		if ((this.click == null) && (this.clickFile != null)) {
			try {
				this.click = Gdx.audio.newSound(this.clickFile);
			}
			catch (final RuntimeException e) {
				LauncherLog.w("Unable to play the click", e);
			}
			this.clickFile = null;
		}
		if (this.click != null) {
			this.click.play(0.6f);
		}
	}

	private void updateMusic() {
		stopMusic();
		if ((this.data == null) || this.launching || this.goingOn || !this.preferences.getBoolean(LauncherKeys.KEY_MUSIC, true)) {
			return;
		}
		final String path = roc() ? "Sound\\Music\\mp3Music\\MainScreen.mp3"
				: "Sound\\Music\\mp3Music\\war3XMainScreen.mp3";
		final DataSource data = this.data;
		final int number = this.musicAsked;
		final Thread thread = new Thread(() -> {
			if (!data.has(path)) {
				return;
			}
			final MusicFile file = new MusicFile(new DataSourceFileHandle(data, path));
			Gdx.app.postRunnable(() -> playMusic(file, number));
		}, "LauncherMusic");
		thread.setDaemon(true);
		thread.start();
	}

	private void playMusic(final MusicFile file, final int number) {
		if (number != this.musicAsked) {
			// Turned off, or another edition's was asked for while the file was opened.
			file.close();
			return;
		}
		this.musicFile = file;
		try {
			this.music = Gdx.audio.newMusic(file);
			this.music.setLooping(true);
			this.music.setVolume(0.4f);
			this.music.play();
		}
		catch (final RuntimeException e) {
			LauncherLog.w("Unable to play the menu music", e);
			this.music = null;
		}
	}

	private void stopMusic() {
		this.musicAsked++;
		if (this.musicFile != null) {
			this.musicFile.close();
			this.musicFile = null;
		}
		if (this.music != null) {
			this.music.stop();
			this.music.dispose();
			this.music = null;
		}
	}

	// ---------------------------------------------------------------- input

	@Override
	public boolean keyDown(final int keycode) {
		final boolean alt = Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT) || Gdx.input.isKeyPressed(Input.Keys.ALT_RIGHT);
		if ((keycode == Input.Keys.F11) || ((keycode == Input.Keys.ENTER) && alt)) {
			setFullscreen(!Gdx.graphics.isFullscreen());
			return true;
		}
		final boolean shift = Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT)
				|| Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT);
		if (this.art == null) {
			// The window that looks for the game or asks for its folder has buttons only.
			widgetKey(keycode, shift);
			return true;
		}
		if (this.capturing != null) {
			captureKey(keycode);
			return true;
		}
		if (keycode == Input.Keys.ESCAPE) {
			if (this.transition != null) {
				endTransition();
				return true;
			}
			back();
			return true;
		}
		final boolean control = Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT)
				|| Gdx.input.isKeyPressed(Input.Keys.CONTROL_RIGHT);
		if (this.gui.focus != null) {
			if (fieldKey(keycode, control)) {
				return true;
			}
			if (keycode == Input.Keys.TAB) {
				this.gui.focus = null;
				this.gui.navigate(keycode, shift);
				return true;
			}
			this.gui.keys.add(keycode);
			return true;
		}
		if (widgetKey(keycode, shift)) {
			return true;
		}
		if (this.gui.typeWhereKeysAre()) {
			fieldKey(keycode, control);
			return true;
		}
		this.gui.keys.add(keycode);
		if ((this.dialog != Dialog.NONE) || this.gui.menuOpen()) {
			return true;
		}
		if (keycode == Input.Keys.ENTER) {
			mainAction();
			return true;
		}
		for (int i = 0; i < RAIL_KEYS.length; i++) {
			if ((keycode == RAIL_KEYS[i]) && RAIL_OPEN[i]) {
				playClick();
				railChosen(i);
				return true;
			}
		}
		if (keycode == Input.Keys.Q) {
			this.dialog = Dialog.EXIT;
		}
		return true;
	}

	/** A key that moves the keyboard between the widgets or presses the one it is on. */
	private boolean widgetKey(final int keycode, final boolean shift) {
		if ((keycode == Input.Keys.TAB) || (keycode == Input.Keys.UP) || (keycode == Input.Keys.DOWN)
				|| (keycode == Input.Keys.LEFT) || (keycode == Input.Keys.RIGHT)) {
			this.gui.navigate(keycode, shift);
			return true;
		}
		if (((keycode == Input.Keys.ENTER) || (keycode == Input.Keys.SPACE)) && this.gui.keyFocusShown()) {
			this.gui.keyPress();
			return true;
		}
		return false;
	}

	/** A key of the text field that has the keys: editing, the caret and the clipboard. */
	private boolean fieldKey(final int keycode, final boolean control) {
		final char edit;
		switch (keycode) {
		case Input.Keys.BACKSPACE:
			edit = Gui.EDIT_BACKSPACE;
			break;
		case Input.Keys.FORWARD_DEL:
			edit = Gui.EDIT_DELETE;
			break;
		case Input.Keys.LEFT:
			edit = Gui.EDIT_LEFT;
			break;
		case Input.Keys.RIGHT:
			edit = Gui.EDIT_RIGHT;
			break;
		case Input.Keys.HOME:
			edit = Gui.EDIT_HOME;
			break;
		case Input.Keys.END:
			edit = Gui.EDIT_END;
			break;
		case Input.Keys.A:
			edit = control ? Gui.EDIT_SELECT_ALL : 0;
			break;
		case Input.Keys.C:
			edit = control ? Gui.EDIT_COPY : 0;
			break;
		case Input.Keys.X:
			edit = control ? Gui.EDIT_CUT : 0;
			break;
		case Input.Keys.V:
			if (control) {
				final String pasted = Gdx.app.getClipboard().getContents();
				if (pasted != null) {
					this.gui.typed.append(pasted.replace('\n', ' ').replace('\r', ' '));
				}
				return true;
			}
			edit = 0;
			break;
		default:
			edit = 0;
			break;
		}
		if (edit == 0) {
			return false;
		}
		this.gui.typed.append(edit);
		return true;
	}

	@Override
	public boolean keyUp(final int keycode) {
		return true;
	}

	@Override
	public boolean keyTyped(final char character) {
		if ((this.gui.focus != null) && (character >= ' ') && (character != 127)) {
			this.gui.typed.append(character);
		}
		return true;
	}

	@Override
	public boolean touchDown(final int screenX, final int screenY, final int pointer, final int button) {
		if (this.board != null) {
			if ((this.gui.focus != null) && (button == Input.Buttons.LEFT)) {
				this.gui.focus = null;
			}
			this.gui.mousePressed(screenX, screenY, button);
		}
		return true;
	}

	@Override
	public boolean touchUp(final int screenX, final int screenY, final int pointer, final int button) {
		if (this.board != null) {
			this.gui.mouseReleased(screenX, screenY, button);
		}
		return true;
	}

	@Override
	public boolean touchDragged(final int screenX, final int screenY, final int pointer) {
		if (this.board != null) {
			this.gui.mouseMoved(screenX, screenY);
		}
		return true;
	}

	@Override
	public boolean mouseMoved(final int screenX, final int screenY) {
		if (this.board != null) {
			this.gui.mouseMoved(screenX, screenY);
			this.gui.hideKeyFocus();
		}
		return true;
	}

	@Override
	public boolean scrolled(final float amountX, final float amountY) {
		this.gui.wheel += Math.round(Math.signum(amountY));
		return true;
	}

	@Override
	public boolean touchCancelled(final int screenX, final int screenY, final int pointer, final int button) {
		return true;
	}

	/** No game data: the waiting page draws with the default font and no art. */
	private static final class EmptySource implements DataSource {
		@Override
		public InputStream getResourceAsStream(final String filepath) {
			return null;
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
		public java.nio.ByteBuffer read(final String path) {
			return null;
		}

		@Override
		public boolean has(final String filepath) {
			return false;
		}

		@Override
		public java.util.Collection<String> getListfile() {
			return null;
		}

		@Override
		public void close() {
		}
	}
}
