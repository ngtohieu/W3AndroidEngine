package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

import com.badlogic.gdx.Application.ApplicationType;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.WarsmashGdxMenuScreen;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.GpuMemory;
import com.etheller.warsmash.datasources.GraphicsSettings;
import com.etheller.warsmash.datasources.LayeredDataSource;
import com.etheller.warsmash.launcher.CustomCampaigns;
import com.etheller.warsmash.launcher.GameResult;
import com.etheller.warsmash.launcher.MapFiles;
import com.etheller.warsmash.launcher.LauncherText;
import com.etheller.warsmash.launcher.MapIssue;
import com.etheller.warsmash.launcher.MapIssueException;
import com.etheller.warsmash.launcher.MapScriptException;
import com.etheller.warsmash.lan.LanGameStart;
import com.etheller.warsmash.lan.LockstepTurnManager;
import com.etheller.warsmash.networking.GameTurnManager;
import com.etheller.warsmash.networking.WarsmashClient;
import com.etheller.warsmash.networking.WarsmashClientSendingOrderListener;
import com.etheller.warsmash.networking.WarsmashClientWriter;
import com.etheller.warsmash.parsers.jass.Jass2;
import com.etheller.warsmash.parsers.w3x.War3Campaign;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapObjectData;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3iFlags;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.custom.WTS;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.CampaignMaps;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer.MapLoader;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayPlayback;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayRecording;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadMode;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ChecksumSteps;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ai.AIDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.CBasePlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigStartLoc;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapPlacement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandRecorder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListenerDelaying;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRaceManagerEntry;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayException;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.MenuUI.MenuState;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.mapsetup.CurrentNetGameMapLookupFile;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.mapsetup.CurrentNetGameMapLookupPath;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;

/**
 * Starting a game from the menu: a map's setup read from its script, a saved game or a replay put in its place, the
 * map loaded behind the loading screen, and the game screen it then hands over to.
 */
final class MenuMapStart {
	/**
	 * System property (true or false) that says whether a map started without the menus (-loadfile) is a campaign's;
	 * without it the map's folder tells.
	 */
	static final String CAMPAIGN_GAME_PROPERTY = "warsmash.campaignGame";
	/** The part of the loading bar the game screen's setup takes when no tap comes between. */
	private static final float SETUP_BAR_SHARE = 0.1f;
	/** The word before a player's number in the editor's own player names, by the editor's language. */
	private static final String[] DEFAULT_PLAYER_NAMES = { "Player", "Spieler", "Joueur", "Jugador", "Giocatore",
			"Jogador", "Gracz", "Hr\u00e1\u010d", "\u0418\u0433\u0440\u043e\u043a",
			"\u30d7\u30ec\u30a4\u30e4\u30fc", "\ud50c\ub808\uc774\uc5b4", "\u73a9\u5bb6" };
	private final MenuUI menu;
	/** The map being loaded, for the error when it cannot be. */
	private String loadingMapFilename;
	/** The replay header of the game being loaded, when that game is recorded. */
	private CReplayHeader loadingReplayHeader;
	private Predicate<String> mapLoadFailureListener;
	private LoadingMap loadingMap;
	/** The game loaded, setting up its screen a step a frame under the loading screen before it is shown. */
	private WarsmashGdxMapScreen startingScreen;
	private WarsmashClient startingClient;
	private FileHandle pendingSavedGame;
	private boolean loadedFixedPlayerSettings;
	private boolean pendingSavedGameByScript;
	/**
	 * The campaign version of the mission started last from the campaign screens; the levels its scripts change to
	 * are played in it too.
	 */
	private boolean reforgedCampaign;
	/** The campaign of the mission started last, by the number scripts know it by; -1 for none. */
	private int campaign = -1;
	/**
	 * Whether the game started next is a campaign's: told by the campaign screens, a saved game or a replay, or by the
	 * {@link #CAMPAIGN_GAME_PROPERTY} of a game started from the command line; null when nothing told, which leaves it
	 * to the map's folder.
	 */
	private Boolean campaignGame;
	/** The map prepared last when it is made for one graphics set alone, else null; and that set. */
	private String reforgedGraphicsMap;
	private GraphicsSet reforgedGraphicsMapSet;
	/** The start locations of a LAN game come from its shared seed, so every player's game has the same ones. */
	private Random startLocationRandomOverride;

	MenuMapStart(final MenuUI menu) {
		this.menu = menu;
	}

	private int mapLoadErrorCount;
	private static final String OUT_OF_MEMORY = "map_out_of_memory";

	/** In the launcher's language, for the launcher that asked for the game. */
	private String mapLoadFailureReason;
	/** In the language of the game's data, for the menu's own dialog. */
	private String shownFailureReason;
	private MapIssue mapLoadFailureIssue = MapIssue.NONE;

	/** The menu goes with its context or its activity: so does the game it was loading. */
	void dispose() {
		final WarsmashGdxMapScreen starting = this.startingScreen;
		final LoadingMap loading = this.loadingMap;
		this.startingScreen = null;
		this.startingClient = null;
		this.loadingMap = null;
		if (starting != null) {
			starting.dispose();
		}
		else if (loading != null) {
			loading.viewer.dispose();
		}
	}

	void setMapLoadFailureListener(final Predicate<String> listener) {
		this.mapLoadFailureListener = listener;
	}

	/**
	 * Gives up loading a map: its loading screen goes and the menu shows an error, as the original does for a map it
	 * cannot open.
	 */
	private void mapLoadFailed(final String mapFilename, final Exception cause) {
		mapLoadFailed(mapFilename, cause, GameResult.describeFailure(cause),
				GameResult.describeFailure(cause, LauncherText::inGame));
	}

	private void failed(final String reason, final String shown, final MapIssue issue) {
		this.mapLoadFailureReason = reason;
		this.shownFailureReason = shown;
		this.mapLoadFailureIssue = issue;
	}

	private void mapLoadFailed(final String mapFilename, final Throwable cause, final String reason,
			final String shown) {
		Log.error("Unable to load the map " + mapFilename + ":");
		Log.error(cause);
		failed(reason, shown, MapIssue.ofFailure(cause));
		if (this.loadingMap != null) {
			try {
				this.loadingMap.viewer.dispose();
			}
			catch (final RuntimeException e) {
				Log.error(e);
			}
			this.loadingMap = null;
		}
		this.menu.beginGameInformation = null;
		this.loadingMapFilename = null;
		this.menu.loadingScreen.abandon();
		if ((this.mapLoadFailureListener != null) && this.mapLoadFailureListener.test(mapFilename)) {
			return;
		}
		showMapLoadError();
	}

	/** How many times a map or replay failed to load and the error was shown; a headless run ends on the first. */
	int mapLoadErrorCount() {
		return this.mapLoadErrorCount;
	}

	/** Why the last map or mission failed to start or load, in one line; null when none has. */
	String mapLoadFailureReason() {
		return this.mapLoadFailureReason;
	}

	/** Notes why a start the launcher asked for was refused before any map was prepared. */
	void noteStartFailure(final Throwable cause) {
		MapIssue issue = MapIssue.ofFailure(cause);
		for (Throwable c = cause; (issue == MapIssue.NONE) && (c != null); c = c.getCause() == c ? null : c.getCause()) {
			if ((c instanceof IllegalArgumentException) && (c.getMessage() != null)
					&& c.getMessage().startsWith("No such map file")) {
				issue = MapIssue.MISSING;
			}
		}
		failed(GameResult.describeFailure(cause), GameResult.describeFailure(cause, LauncherText::inGame), issue);
	}

	/** Notes that a map the launcher asked for is not in the engine's data. */
	void noteStartMissing(final String mapFilename) {
		noteStartFailure(new MapIssueException(MapIssue.MISSING, mapFilename));
	}

	/** Forgets the cause of an earlier refused start, before a new one is tried. */
	void clearStartFailure() {
		failed(null, null, MapIssue.NONE);
	}

	/** The known cause of the last failed start, or {@link MapIssue#NONE}. */
	MapIssue mapLoadFailureIssue() {
		return this.mapLoadFailureIssue;
	}

	/** Shows the error for a game that went back to the menu on its own, with the reason it gives. */
	void showMapLoadError(final String reason) {
		showMapLoadError(reason, MapIssue.NONE);
	}

	void showMapLoadError(final String reason, final MapIssue issue) {
		failed(reason, reason, issue);
		showMapLoadError();
	}

	void showMapLoadError() {
		this.menu.loadDeferredMenuModels();
		this.menu.finishReturnFromGame();
		// A start refused before any loading began leaves the startup preview of the map's loading screen up.
		this.menu.loadingScreen.abandon();
		this.menu.restoreMainMenuBackground();
		this.menu.campaigns.getFade().setVisible(false);
		this.menu.glueSpriteLayerTopLeft.setVisible(true);
		this.menu.glueSpriteLayerTopRight.setVisible(true);
		this.menu.setGlueLayersSequence("Death");
		this.menu.menuState = MenuState.GOING_TO_MAIN_MENU;
		showStartFailure();
	}

	/** Shows the error over the screen the map was chosen on, for a start refused before the menu was left. */
	void showStartFailure() {
		this.mapLoadErrorCount++;
		this.menu.dialog.showError(failureDialogText(), null);
	}

	/** A known issue says its sentence; any other failure shows its reason, so that the dialog is never left blank. */
	private String failureDialogText() {
		if (this.mapLoadFailureIssue != MapIssue.NONE) {
			return LauncherText.inGame(this.mapLoadFailureIssue.message);
		}
		return (this.shownFailureReason == null) || this.shownFailureReason.isEmpty()
				? LauncherText.inGame("map_not_started") : this.shownFailureReason;
	}

	/**
	 * @param campaign the campaign of the mission started, by the number scripts know it by; -1 for a game that is no
	 *                 campaign's, such as a custom game
	 * @param reforged whether the mission is played in the Reforged campaign version, else the Classic one
	 */
	void setCampaign(final int campaign, final boolean reforged) {
		this.campaign = campaign;
		this.campaignGame = campaign >= 0;
		this.reforgedCampaign = reforged;
		this.menu.campaigns.setStartedCampaign(campaign);
	}

	/**
	 * A saved game goes on in the campaign, version and difficulty it was saved in, so that it ends as that
	 * campaign's mission. A save from before saves kept their campaign is known by its map when only one campaign
	 * lists it; its version and difficulty stay as they were.
	 */
	private void continueSavedCampaign(final FileHandle savedGame, final boolean byScript) {
		final SavedGame.Header header;
		try {
			header = SavedGame.readHeader(savedGame);
		}
		catch (final IOException e) {
			// Loading itself tells why the save cannot be read.
			return;
		}
		int savedCampaign = header.campaign;
		if (header.formatVersion >= SavedGame.CAMPAIGN_GAME_FORMAT_VERSION) {
			this.campaignGame = header.campaignGame;
		}
		if (header.formatVersion < SavedGame.CAMPAIGN_FORMAT_VERSION) {
			savedCampaign = this.menu.campaigns.campaignOfMap(header.mapFile);
			if ((savedCampaign < 0) && byScript) {
				// A zone left by the map's own LoadGame stays in the campaign it was entered from.
				return;
			}
		}
		else {
			this.reforgedCampaign = header.reforgedCampaignMaps;
			if (header.difficulty != null) {
				this.menu.currentMapConfig.setGameDifficulty(header.difficulty);
			}
		}
		this.campaign = savedCampaign;
		if (header.formatVersion < SavedGame.CAMPAIGN_GAME_FORMAT_VERSION) {
			// A save from before the mark is a campaign's when its campaign is known or its map is kept like one's.
			this.campaignGame = (savedCampaign >= 0) || header.campaignGame;
		}
		this.menu.campaigns.setStartedCampaign(savedCampaign);
	}

	/**
	 * Whether the GPU reads ETC2 blocks as they are. Desktop drivers decode them to four bytes a pixel in system memory
	 * for the whole mip chain, which is several times what the game's own S3TC blocks take, so a desktop that reads
	 * those never gets ETC2, whatever the setting says.
	 */
	private static boolean gpuReadsEtc2() {
		if (!Gdx.graphics.isGL30Available()) {
			return false;
		}
		return (Gdx.app.getType() == ApplicationType.Android)
				|| !Gdx.graphics.supportsExtension("GL_EXT_texture_compression_s3tc");
	}

	/** Whether the game of this map is a campaign's, which the game's start fixes for everything that asks later. */
	private boolean isCampaignGame(final String mapFilename) {
		if (this.campaignGame != null) {
			return this.campaignGame;
		}
		final String forced = System.getProperty(CAMPAIGN_GAME_PROPERTY);
		return (forced != null) && !forced.isEmpty() ? Boolean.parseBoolean(forced)
				: CampaignMaps.isCampaignMap(mapFilename);
	}

	/** Only the game's own campaigns have versions that bring their graphics; a custom campaign is a custom game here. */
	private GraphicsSet gameGraphics(final String mapFilename) {
		final boolean ownCampaign = isCampaignGame(mapFilename) && (this.campaign != CampaignCatalog.CUSTOM_CAMPAIGN);
		return GraphicsSettings.gameGraphics(this.menu.warsmashIni, ownCampaign, this.reforgedCampaign,
				mapFilename.equals(this.reforgedGraphicsMap) ? this.reforgedGraphicsMapSet : null);
	}

	/** One line per game start that says what the device and the settings made of the run, for a report of a problem. */
	private void logStartFacts(final GraphicsSettings.MemoryTier memoryTier, final War3MapViewer viewer,
			final GraphicsSet graphics) {
		final java.nio.IntBuffer maxTexture = com.badlogic.gdx.utils.BufferUtils.newIntBuffer(16);
		Gdx.gl.glGetIntegerv(GL20.GL_MAX_TEXTURE_SIZE, maxTexture);
		final String simulationThread = SimThreadMode.current().name().toLowerCase(java.util.Locale.ROOT);
		Gdx.app.log("Warsmash",
				"Game start: memory tier " + memoryTier + ", device RAM " + GraphicsSettings.deviceMemoryMb()
						+ " MB, texture size limit " + viewer.getTextureSizeLimit() + " (GL max " + maxTexture.get(0)
						+ "), levels skipped " + memoryTier.skippedLevels() + ", texture budget "
						+ (memoryTier.textureBudget() >> 20) + " MB, GL renderer " + Gdx.gl.glGetString(GL20.GL_RENDERER)
						+ ", GL version " + Gdx.gl.glGetString(GL20.GL_VERSION) + ", simulation thread "
						+ simulationThread + ", data " + graphics.getIniName()
						+ ", language " + GameLanguage.effective(this.menu.warsmashIni) + ", perf log "
						+ (PerfStats.ENABLED ? "on" : "off"));
	}

	private void internalStartMap(final String mapFilename, final int localPlayerIndex) {
		if (this.pendingSavedGame != null) {
			continueSavedCampaign(this.pendingSavedGame, this.pendingSavedGameByScript);
		}
		PerfStats.loadMark("start of the load", true);
		this.menu.loadingScreen.beginLoading();
		final DataSource codebase = GraphicsSettings.gameData(
				this.menu.gameData != null ? this.menu.gameData
						: WarsmashGdxMapScreen.parseDataSources(this.menu.warsmashIni),
				this.menu.warsmashIni, gameGraphics(mapFilename));
		final GameTurnManager turnManager;
		turnManager = GameTurnManager.PAUSED;
		final War3MapViewer viewer = new War3MapViewer(codebase, this.menu.screenManager, this.menu.currentMapConfig,
				turnManager);
		viewer.setTextureSizeLimit(GraphicsSettings.textureSize(this.menu.warsmashIni, gameGraphics(mapFilename),
				GpuMemory::desktopDefaultTextureSize, gpuReadsEtc2()));
		final GraphicsSettings.MemoryTier memoryTier = GraphicsSettings.memoryTier();
		viewer.setTextureSkippedLevels(memoryTier.skippedLevels());
		viewer.setTextureBudget(memoryTier.textureBudget());
		viewer.setTextureStandIns(Gdx.app.getType() == ApplicationType.Android);
		logStartFacts(memoryTier, viewer, gameGraphics(mapFilename));
		viewer.setRenderScale(GraphicsSettings.renderScale(this.menu.warsmashIni));
		viewer.setHdrWanted(GraphicsSettings.hdr(this.menu.warsmashIni));
		final int sharpening = GraphicsSettings.sharpening(this.menu.warsmashIni,
				Gdx.app.getType() == ApplicationType.Android);
		viewer.setSharpen(GraphicsSettings.sharpenStrength(sharpening));
		Gdx.app.log("Warsmash", "Sharpening: " + GraphicsSettings.SHARPENING_LEVELS[sharpening] + " (render scale "
				+ GraphicsSettings.renderScalePercent(this.menu.warsmashIni) + " %)");
		final int shadowMode = GameOptions.get().getUnitShadowMode();
		viewer.getDynamicShadowManager().setModelShadows(shadowMode >= 0
				? shadowMode == GameOptions.UNIT_SHADOWS_FULL
				: GraphicsSettings.modelUnitShadows(this.menu.warsmashIni, gameGraphics(mapFilename),
						Gdx.app.getType() == ApplicationType.Android));
		viewer.getDynamicShadowManager().setSceneShadows(gameGraphics(mapFilename) != GraphicsSet.CLASSIC);
		viewer.getDynamicShadowManager().setReceiveShadows(GameOptions.get().isReceiveShadows());
		GameOptions.get().noteStartedReforged(viewer.isPackageInterface());
		GameOptions.get().noteStartedUnitShadows(!GameOptions.get().isUnitShadows() ? GameOptions.UNIT_SHADOWS_OFF
				: viewer.getDynamicShadowManager().isModelShadows() ? GameOptions.UNIT_SHADOWS_FULL
						: GameOptions.UNIT_SHADOWS_BLOB);
		Gdx.app.log("Warsmash", "Unit shadows: " + (!GameOptions.get().isUnitShadows() ? "off"
				: !viewer.getDynamicShadowManager().isModelShadows() ? "blob"
						: viewer.getDynamicShadowManager().isReceiving() ? "full, on models" : "full"));
		viewer.setTextureCompression(GraphicsSettings.textureCompression(this.menu.warsmashIni,
				gameGraphics(mapFilename), Gdx.app.getType() == ApplicationType.Android, gpuReadsEtc2()));
		viewer.setBlockTextures((Gdx.app.getType() != ApplicationType.Android)
				&& Gdx.graphics.supportsExtension("GL_EXT_texture_compression_s3tc")
				&& (Gdx.graphics.isGL30Available() || Gdx.graphics.supportsExtension("GL_ARB_texture_compression_rgtc")));
		viewer.setCampaign(this.campaign, this.reforgedCampaign);
		viewer.setCampaignGame(isCampaignGame(mapFilename));
		final boolean loadingSavedGame = this.pendingSavedGame != null;
		viewer.setSavedGameToLoad(this.pendingSavedGame, this.pendingSavedGameByScript);
		setPendingLoad(null, false);
		this.loadingReplayHeader = null;
		final CReplay replay = this.menu.beginGameInformation.replay;
		final LanGameStart lan = this.menu.beginGameInformation.lan;
		if (replay != null) {
			viewer.setGameSeed(replay.getHeader().getSeed());
			viewer.setGameStartTime(replay.getHeader().getStartTime());
		}
		else if (lan != null) {
			viewer.setGameSeed((int) lan.setup().seed);
			viewer.setGameStartTime(lan.startTime());
		}
		if ((replay == null) && !loadingSavedGame
				&& GameReplays.isRecorded(isCampaignGame(mapFilename), this.menu.beginGameInformation.hostInetAddress != null)) {
			try {
				this.loadingReplayHeader = lan != null
						? GameReplays.header(codebase, mapFilename, viewer, this.menu.currentMapConfig,
								localPlayerIndex, lan.recordedAt(), lan.play().keyboardAndMouseSlots()).withNetworkGame(true)
						: GameReplays.header(codebase, mapFilename, viewer, this.menu.currentMapConfig,
								localPlayerIndex);
			}
			catch (final IOException | RuntimeException e) {
				Log.error("The game is not recorded: " + e);
			}
		}

		if (WarsmashGdxMapScreen.ENABLE_AUDIO) {
			viewer.worldScene.enableAudio();
			viewer.enableAudio();
		}
		try {
			viewer.setMapFileName(mapFilename);
			final War3Map map = War3MapViewer.beginLoadingMap(codebase, mapFilename);
			requireSameGame(map, this.menu.beginGameInformation);
			final War3MapW3i mapInfo = map.readMapInformation();
			final DataTable worldEditData = viewer.loadWorldEditData(map);
			final WTS wts = viewer.preloadWTS(map);
			this.menu.loadingScreen.showMap(map, mapInfo, worldEditData, wts, localPlayerIndex);
			this.loadingMap = new LoadingMap(viewer, map, mapInfo);
			PerfStats.loadMark("map file, info, world edit data and strings read", false);

		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}
	}

	/**
	 * A game of several machines starts only with every file of the map that the simulation is made from. A replay was
	 * recorded with the same map, data and program, so the same files are missing in it.
	 */
	static void requireSameGame(final War3Map map, final BeginGameInformation game) {
		if ((game.lan != null) || (game.hostInetAddress != null)) {
			map.getLeftOutFiles().requireSameGame();
		}
	}

	/**
	 * Loads the game the menu was told to start, behind the loading screen, and hands over to the game screen once it
	 * is loaded.
	 *
	 * @return whether the menu is busy with that this frame and does nothing else
	 */
	boolean update(final float deltaTime) {
		final BeginGameInformation beginGameInformation = this.menu.beginGameInformation;
		if ((beginGameInformation == null) || (this.menu.menuState == MenuState.GOING_TO_MAP)) {
			return false;
		}
		this.menu.campaigns.getFade().setVisible(false);
		PerfStats.loadingFrame();
		if (!beginGameInformation.loadingStarted) {
			final String mapFilename;
			if (beginGameInformation.gameMapLookup instanceof CurrentNetGameMapLookupFile) {
				mapFilename = ((CurrentNetGameMapLookupFile) beginGameInformation.gameMapLookup).getFile()
						.getAbsolutePath();
			}
			else if (beginGameInformation.gameMapLookup instanceof CurrentNetGameMapLookupPath) {
				mapFilename = ((CurrentNetGameMapLookupPath) beginGameInformation.gameMapLookup).getPath();
			}
			else {
				throw new RuntimeException("Begin game information failed");
			}
			this.loadingMapFilename = mapFilename;
			try {
				internalStartMap(mapFilename, beginGameInformation.localPlayerIndex);
			}
			catch (final RuntimeException e) {
				mapLoadFailed(mapFilename, e);
				return true;
			}
			beginGameInformation.loadingStarted = true;
			return true;
		}
		if (this.loadingMap == null) {
			return false;
		}
		if (this.startingScreen != null) {
			showStartingScreen(deltaTime);
			return true;
		}
		final MenuLoadingScreen loadingScreen = this.menu.loadingScreen;
		final int localPlayerIndex = beginGameInformation.localPlayerIndex;
		try {
			if (this.loadingMap.activeMapLoader != null) {
				if (loadingScreen.isMapDone() || this.loadingMap.activeMapLoader.processFor(MapLoader.FRAME_NANOS)) {
					if (beginGameInformation.lan != null) {
						loadingScreen.markMapDone();
						// Every player's game starts together, when the host says so.
						beginGameInformation.lan.loaded();
						loadingScreen.updateLanLoad();
						if (!beginGameInformation.lan.isGo()) {
							loadingScreen.showWaitingForPlayers(deltaTime);
							return true;
						}
					}
					final List<String> leftOut = this.loadingMap.map.getLeftOutFiles().getFiles();
					if (!leftOut.isEmpty()) {
						Log.warn("The game starts without these files of the map, which do not read: " + leftOut);
					}
					PerfStats.loadMark("map loaded, game screen made", false);
					CPlayerUnitOrderListener uiOrderListener;
					final WarsmashClient warsmashClient;
					if (beginGameInformation.hostInetAddress != null) {

						try {
							final InetAddress byAddress = InetAddress.getByAddress(beginGameInformation.hostInetAddress);
							Log.warn("Connecting to address: " + byAddress);
							warsmashClient = new WarsmashClient(byAddress, beginGameInformation.hostUdpPort,
									this.loadingMap.viewer, beginGameInformation.sessionToken,
									beginGameInformation.serverSlotToMapSlot);
						}
						catch (final UnknownHostException e) {
							throw new RuntimeException(e);
						}
						catch (final IOException e) {
							throw new RuntimeException(e);
						}
						final WarsmashClientWriter warsmashClientWriter = warsmashClient.getWriter();
						warsmashClientWriter.joinGame();
						warsmashClientWriter.send();
						uiOrderListener = new WarsmashClientSendingOrderListener(warsmashClientWriter);
					}
					else if (beginGameInformation.lan != null) {
						final War3MapViewer mapViewer = this.loadingMap.viewer;
						final LockstepTurnManager turns = beginGameInformation.lan.createTurnManager(mapViewer);
						turns.setRecording(startRecording(mapViewer, turns.checksumSteps()));
						mapViewer.setGameTurnManager(turns);
						uiOrderListener = beginGameInformation.lan.commandSender();
						warsmashClient = null;
					}
					else if (beginGameInformation.replay != null) {
						final ReplayPlayback playback = new ReplayPlayback(beginGameInformation.replay,
								beginGameInformation.replayFile, this.loadingMap.viewer,
								beginGameInformation.replayStartTick);
						playback.setForced(beginGameInformation.replayForced);
						uiOrderListener = playback.viewerCommands(localPlayerIndex);
						warsmashClient = null;
						this.loadingMap.viewer.setGameTurnManager(playback);
					}
					else {
						final War3MapViewer mapViewer = this.loadingMap.viewer;
						final CPlayerUnitOrderExecutor executor = new CPlayerUnitOrderExecutor(
								this.loadingMap.viewer.simulation, localPlayerIndex);
						final CPlayerUnitOrderListenerDelaying delayingListener = new CPlayerUnitOrderListenerDelaying(
								new CPlayerCommandRecorder(this.loadingMap.viewer.simulation, localPlayerIndex,
										executor));
						uiOrderListener = mapViewer.threadedOrderListener(delayingListener, localPlayerIndex);
						warsmashClient = null;
						final ReplayRecording recording = startRecording(mapViewer);
						mapViewer.setGameTurnManager(new GameTurnManager() {
							@Override
							public void turnCompleted(final int gameTurnTick) {
								if (recording != null) {
									recording.afterStep();
								}
								delayingListener.publishDelayedActions();
							}

							@Override
							public void whilePaused() {
								delayingListener.publishFrameEvents();
							}

							@Override
							public int getLatestCompletedTurn() {
								return Integer.MAX_VALUE;
							}

							@Override
							public void framesSkipped(final float skippedCount) {

							}
						});
					}

					// TODO not cast menu screen
					this.startingScreen = new WarsmashGdxMapScreen(this.loadingMap.viewer, this.menu.screenManager,
							(WarsmashGdxMenuScreen) this.menu.menuScreen, uiOrderListener);
					this.startingClient = warsmashClient;
					// The menu's music would otherwise go on under the game's own, which its script may start
					// before the game is shown.
					this.menu.hide();
				}
				else {
					final float loaded = this.loadingMap.activeMapLoader.getCompletionRatio();
					loadingScreen.setLoadingProgress(loaded * (1 - SETUP_BAR_SHARE));
					if (beginGameInformation.lan != null) {
						beginGameInformation.lan.loadProgress(this.loadingMap.activeMapLoader.getCompletionRatio());
						loadingScreen.updateLanLoad();
					}
				}
			}
			else {
				this.loadingMap.activeMapLoader = this.loadingMap.viewer.createMapLoader(this.loadingMap.map,
						this.loadingMap.mapInfo, localPlayerIndex);
			}
		}
		catch (final IOException | RuntimeException e) {
			// A map that cannot be loaded goes back to where it was started from, saying so, instead of
			// leaving its loading screen up for good.
			mapLoadFailed(this.loadingMapFilename, e);
		}
		catch (final OutOfMemoryError e) {
			this.startingScreen = null;
			this.startingClient = null;
			mapLoadFailed(this.loadingMapFilename, e, LauncherText.get(OUT_OF_MEMORY),
					LauncherText.inGame(OUT_OF_MEMORY));
		}
		return true;
	}

	/** Whether the loaded game waits for a tap before it is shown. A replay starts at once, as in the original. */
	private boolean waitsForTap(final BeginGameInformation beginGameInformation) {
		return this.menu.loadingScreen.isWaitForTap() && (beginGameInformation.hostInetAddress == null)
				&& (beginGameInformation.replay == null) && (beginGameInformation.lan == null);
	}

	/**
	 * Runs the next setup step of the game loaded, or shows it once they have all run. A step that fails is not
	 * caught here, as the setup was not when it ran in one frame. The tap is asked for only after the setup, so
	 * that the game is there as soon as the player taps.
	 */
	private void showStartingScreen(final float deltaTime) {
		final WarsmashGdxMapScreen starting = this.startingScreen;
		final MenuLoadingScreen loadingScreen = this.menu.loadingScreen;
		if (!starting.isSetUp()) {
			starting.setUpNext();
			loadingScreen.setLoadingProgress((1 - SETUP_BAR_SHARE) + (SETUP_BAR_SHARE * starting.getSetupRatio()));
			return;
		}
		if (waitsForTap(this.menu.beginGameInformation) && loadingScreen.holdsForTap()) {
			// Only from here on is a tap the one that was asked for.
			loadingScreen.markMapDone();
			loadingScreen.showTapToContinue(deltaTime);
			return;
		}
		loadingScreen.markMapStarted();
		final WarsmashClient warsmashClient = this.startingClient;
		this.startingScreen = null;
		this.startingClient = null;
		PerfStats.loadMark("game screen set up", false);
		this.menu.screenManager.setScreen(starting);
		this.loadingMap = null;
		this.menu.beginGameInformation = null;
		// The loading screen stays drawn until the game has drawn its first frame; hiding it now would end this
		// frame black while the game's first frames are still being prepared.
		if (warsmashClient != null) {
			warsmashClient.startThread();
		}
	}

	/**
	 * The save the next map started puts in place of the map's start, or null.
	 *
	 * @param byScript whether the map's own LoadGame asked for it
	 */
	void setPendingLoad(final FileHandle savedGame, final boolean byScript) {
		this.pendingSavedGame = savedGame;
		this.pendingSavedGameByScript = byScript;
	}

	boolean startMap(final String mapFilename, final String computerSlots) {
		// A level a script changes to (or restarts) is played at the difficulty of the game before it.
		final CMapDifficulty difficulty = this.menu.currentMapConfig == null ? CMapDifficulty.NORMAL
				: this.menu.currentMapConfig.getGameDifficulty();
		if (!prepareMapConfigs(mapFilename)) {
			return false;
		}
		final War3MapConfig currentMapConfig = this.menu.currentMapConfig;
		this.menu.mainMenuFrame.setVisible(false);
		// A menu left showing by the game that ended (a restart, a load, the next level) must not draw behind the loading screen.
		this.menu.singlePlayerMenu.setVisible(false);
		currentMapConfig.setGameDifficulty(difficulty);

		this.menu.campaigns.hideScreens();
		this.menu.campaigns.setMissionSelectMenuVisible(false);
		this.menu.skirmish.hide();
		this.menu.setGlueLayersSequence("Death");
		final BeginGameInformation beginGameInformation = new BeginGameInformation();
		this.menu.beginGameInformation = beginGameInformation;
		beginGameInformation.gameMapLookup = new CurrentNetGameMapLookupPath(mapFilename);
		int localPlayerIndex = seatPlayers(currentMapConfig, computerSlots, this.loadedFixedPlayerSettings,
				this.menu.rootFrame.getTemplates()::getDecoratedString);
		if (this.pendingSavedGame != null) {
			localPlayerIndex = applySavedPlayerSlots(currentMapConfig, localPlayerIndex);
		}
		if (localPlayerIndex != -1) {
			currentMapConfig.getPlayer(localPlayerIndex).setName(this.menu.profileManager.getCurrentProfile());
		}
		else {
			localPlayerIndex = observerSlot(currentMapConfig);
			if (localPlayerIndex == -1) {
				this.menu.beginGameInformation = null;
				Log.error("No slot is left to watch the game from: " + mapFilename);
				return false;
			}
		}
		beginGameInformation.localPlayerIndex = localPlayerIndex;
		this.menu.menuState = MenuState.GOING_TO_MAP;
		return true;
	}

	/**
	 * The players of a map started without a lobby: its own users and computers, and the given slots as computers.
	 *
	 * @param computerSlots comma separated "slot:race:difficulty", the last two optional, or null
	 * @return the local player's slot, -1 when only computers play
	 */
	static int seatPlayers(final War3MapConfig config, final String computerSlots, final boolean fixedPlayerSettings,
			final UnaryOperator<String> labels) {
		int localPlayerIndex = -1;
		final boolean[] filled = new boolean[WarsmashConstants.MAX_PLAYERS];
		// Measured: with fixed player settings the original's -loadfile plays only the first user slot, the local
		// player's; the other user slots stay empty and get no starting units.
		for (int i = 0; i < WarsmashConstants.MAX_PLAYERS; i++) {
			final CBasePlayer player = config.getPlayer(i);
			if (player.getController() == CMapControl.USER) {
				if (fixedPlayerSettings && (localPlayerIndex != -1)) {
					player.setSlotState(CPlayerSlotState.EMPTY);
					continue;
				}
				player.setSlotState(CPlayerSlotState.PLAYING);
				if (localPlayerIndex == -1) {
					localPlayerIndex = i;
				}
			}
			else if (player.getController() == CMapControl.COMPUTER) {
				// Measured: the original's -loadfile plays the computer slots of the map script's config.
				player.setSlotState(CPlayerSlotState.PLAYING);
				player.setAIDifficulty(AIDifficulty.NORMAL);
			}
		}
		if (computerSlots != null) {
			for (final String slot : computerSlots.split(",")) {
				final String[] parts = slot.split(":");
				final CBasePlayer player = config.getPlayer(Integer.parseInt(parts[0].trim()));
				filled[player.getId()] |= player.getController() != CMapControl.COMPUTER;
				player.setController(CMapControl.COMPUTER);
				player.setSlotState(CPlayerSlotState.PLAYING);
				player.setAIDifficulty(parts.length > 2 ? AIDifficulty.valueOf(parts[2].trim()) : AIDifficulty.NORMAL);
				final String race = parts.length > 1 ? parts[1].trim() : "";
				if (!race.isEmpty()) {
					for (int i = 0; i < WarsmashConstants.RACE_MANAGER.getEntryCount(); i++) {
						final CRaceManagerEntry entry = WarsmashConstants.RACE_MANAGER.get(i);
						if (entry.getKey().equalsIgnoreCase(race)) {
							player.setRacePref(
									WarsmashConstants.RACE_MANAGER.getRacePreferenceById(entry.getRacePrefId()));
						}
					}
				}
				if (localPlayerIndex == player.getId()) {
					localPlayerIndex = -1;
				}
			}
			if (localPlayerIndex == -1) {
				for (int i = 0; i < WarsmashConstants.MAX_PLAYERS; i++) {
					if (config.getPlayer(i).getController() == CMapControl.USER) {
						config.getPlayer(i).setSlotState(CPlayerSlotState.PLAYING);
						localPlayerIndex = i;
						break;
					}
				}
			}
		}
		for (int i = 0; i < WarsmashConstants.MAX_PLAYERS; i++) {
			final CBasePlayer player = config.getPlayer(i);
			// Measured: a computer in a user slot has the lobby's label, one the map sets up keeps the map's name.
			if (filled[i] && hasDefaultName(player)) {
				player.setName(labels.apply(MenuLoadingScreen.getComputerSlotKey(player.getAIDifficulty())));
			}
		}
		return localPlayerIndex;
	}

	/** Whether the map left the player the name its editor, in whichever language, gives every new player. */
	private static boolean hasDefaultName(final CBasePlayer player) {
		final String name = player.getName() == null ? "" : player.getName().trim();
		if (name.isEmpty()) {
			return true;
		}
		final String number = Integer.toString(player.getId() + 1);
		if (name.endsWith(number)) {
			final String word = name.substring(0, name.length() - number.length()).trim();
			for (final String defaultWord : DEFAULT_PLAYER_NAMES) {
				if (defaultWord.equalsIgnoreCase(word)) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * A saved game starts with the players it was played with, as the lobby set them up (a computer's label, the
	 * colors, the teams and who the local player is): the loading screen and the interface built before the save is
	 * read take them from the configuration. A save from before the setup was kept has none, and the map's own
	 * stays.
	 *
	 * @return the local player's slot
	 */
	private int applySavedPlayerSlots(final War3MapConfig config, final int localPlayerIndex) {
		final SavedGame.Header header;
		try {
			header = SavedGame.readHeader(this.pendingSavedGame);
		}
		catch (final IOException e) {
			// Loading itself tells why the save cannot be read.
			return localPlayerIndex;
		}
		if (header.playerSlots.isEmpty()) {
			return localPlayerIndex;
		}
		for (final SavedGame.PlayerSlot slot : header.playerSlots) {
			if ((slot.index >= 0) && (slot.index < WarsmashConstants.MAX_PLAYERS)) {
				slot.applyTo(config.getPlayer(slot.index));
			}
		}
		final int saved = header.localPlayerIndex;
		if ((saved >= 0) && (saved < WarsmashConstants.MAX_PLAYERS)
				&& (config.getPlayer(saved).getController() == CMapControl.USER)
				&& (config.getPlayer(saved).getSlotState() == CPlayerSlotState.PLAYING)) {
			return saved;
		}
		return localPlayerIndex;
	}

	/**
	 * The LAN game's map by its name in the game data when the copy found was extracted from there, else its file: a
	 * replay of the game opens after the extracted copy is gone.
	 */
	private String lanMapName(final LanGameStart lan) {
		final String file = lan.mapFile();
		final String name = MapFiles.dataName(file);
		if (!name.equals(file)) {
			try {
				if (LanGameStart.sameMap(this.menu.dataSource, name, lan.setup().map)
						&& LanGameStart.sameMap(this.menu.lanDataSource(), name, lan.setup().map)) {
					return name;
				}
			}
			catch (final IOException | RuntimeException e) {
				Log.warn("LAN: " + name + " is not read from the game data: " + e);
			}
		}
		return file;
	}

	/**
	 * Starts a LAN game: the map's setup is read the way a single player start reads it, with the lobby's slots, teams
	 * and colors put over it and the start locations drawn from the game's shared seed, then the map is loaded and the
	 * game waits for the host's go.
	 *
	 * @return false when the map cannot be read
	 */
	boolean startLan(final LanGameStart lan) {
		final String mapFilename = lanMapName(lan);
		this.startLocationRandomOverride = new Random(lan.setup().seed);
		try {
			if (!prepareMapConfigs(mapFilename)) {
				return false;
			}
		}
		finally {
			this.startLocationRandomOverride = null;
		}
		final War3MapConfig currentMapConfig = this.menu.currentMapConfig;
		setCampaign(-1, false);
		this.menu.mainMenuFrame.setVisible(false);
		// A menu left showing by the game that ended (a restart, a load, the next level) must not draw behind the loading screen.
		this.menu.singlePlayerMenu.setVisible(false);
		this.menu.campaigns.hideScreens();
		this.menu.campaigns.setMissionSelectMenuVisible(false);
		this.menu.skirmish.hide();
		this.menu.setGlueLayersSequence("Death");
		lan.applyTo(currentMapConfig, WarsmashConstants.RACE_MANAGER);
		final BeginGameInformation beginGameInformation = new BeginGameInformation();
		this.menu.beginGameInformation = beginGameInformation;
		beginGameInformation.gameMapLookup = new CurrentNetGameMapLookupPath(mapFilename);
		beginGameInformation.lan = lan;
		this.menu.loadingScreen.setLanGame(lan);
		int localPlayerIndex = lan.localSlot();
		// every machine finds the seat a referee pauses from, not only the watchers
		lan.setWatchSlot(observerSlot(currentMapConfig));
		if (localPlayerIndex == -1) {
			localPlayerIndex = observerSlot(currentMapConfig);
			if (localPlayerIndex == -1) {
				this.menu.beginGameInformation = null;
				Log.error("No slot is left to watch the game from: " + mapFilename);
				return false;
			}
		}
		beginGameInformation.localPlayerIndex = localPlayerIndex;
		this.menu.menuState = MenuState.GOING_TO_MAP;
		return true;
	}

	/**
	 * A game in which only computers play is watched from a slot no one plays, as an observer: the game is the same as
	 * without a local player, which is what determinism tests and replays of such games need.
	 *
	 * @return -1 when every player slot is taken
	 */
	static int observerSlot(final War3MapConfig config) {
		final int playerSlots = WarsmashConstants.MAX_PLAYERS - 4;
		for (int i = 0; i < playerSlots; i++) {
			final CBasePlayer player = config.getPlayer(i);
			if ((player.getSlotState() != CPlayerSlotState.PLAYING) && (player.getController() != CMapControl.USER)
					&& (player.getController() != CMapControl.COMPUTER)) {
				return i;
			}
		}
		for (int i = 0; i < playerSlots; i++) {
			if (config.getPlayer(i).getSlotState() != CPlayerSlotState.PLAYING) {
				return i;
			}
		}
		return -1;
	}

	private ReplayRecording startRecording(final War3MapViewer viewer) {
		return startRecording(viewer, null);
	}

	private ReplayRecording startRecording(final War3MapViewer viewer, final ChecksumSteps checksum) {
		final CReplayHeader header = this.loadingReplayHeader;
		this.loadingReplayHeader = null;
		if (header == null) {
			return null;
		}
		try {
			return GameReplays.startRecording(viewer, header, checksum);
		}
		catch (final IOException | RuntimeException e) {
			Log.error("The game is not recorded: " + e);
			return null;
		}
	}

	boolean startReplay(final FileHandle file, final int startTick, final boolean forced) {
		final CReplay replay;
		final String mapPath;
		failed(null, null, MapIssue.NONE);
		try {
			replay = GameReplays.load(file);
			if (!GameReplays.isSupported(replay.getHeader())) {
				throw new MapIssueException(MapIssue.REPLAY_VERSION, "v" + replay.getHeader().getEngineVersion());
			}
			mapPath = GameReplays.mapOf(replay.getHeader(), this.menu.dataSource);
			final MapIssue issue = MapIssue.ofRecordedMap(this.menu.dataSource, mapPath);
			if (issue != MapIssue.NONE) {
				throw new MapIssueException(issue, replay.getHeader().getMapPath());
			}
			final String reason = GameReplays.unplayableReason(replay,
					this.menu.gameData != null ? this.menu.gameData : this.menu.dataSource, this.menu.warsmashIni);
			if (reason != null) {
				if (!forced && !Boolean.getBoolean(GameReplays.FORCE_PROPERTY)) {
					throw new CReplayException(reason);
				}
				Log.warn("Replay: played although " + reason);
			}
		}
		catch (final IOException e) {
			GameReplays.report("result=REJECTED reason=" + e.getMessage());
			failed(GameResult.describeFailure(e), GameResult.describeFailure(e, LauncherText::inGame),
					MapIssue.ofFailure(e));
			return false;
		}
		final CReplayHeader header = replay.getHeader();
		final String buildWarning = GameReplays.buildWarning(header);
		if (buildWarning != null) {
			Log.warn("Replay: " + buildWarning);
		}
		setCampaign(-1, false);
		this.campaignGame = header.isCampaignGame();
		if (!startMap(mapPath, null)) {
			return false;
		}
		header.applyTo(this.menu.currentMapConfig);
		this.menu.beginGameInformation.localPlayerIndex = header.getLocalPlayerIndex();
		this.menu.beginGameInformation.replay = replay;
		this.menu.beginGameInformation.replayFile = file;
		this.menu.beginGameInformation.replayStartTick = startTick;
		this.menu.beginGameInformation.replayForced = forced;
		return true;
	}

	/**
	 * A save of a custom campaign's mission is loaded with that campaign played, so that its map and files are found
	 * again; any other save stops the custom campaign played before.
	 *
	 * @return the issue that keeps the save from being loaded
	 */
	private MapIssue playSavedCustomCampaign(final SavedGame.Header header) {
		if (header.customCampaign == null) {
			this.menu.campaigns.stopCustomCampaign();
			return MapIssue.ofRecordedMap(this.menu.dataSource, header.mapFile);
		}
		final File campaignFile = CustomCampaigns.find(this.menu.warsmashIni, header.customCampaign);
		if ((campaignFile == null) || (this.menu.campaigns.playCustomCampaign(campaignFile) == null)) {
			return MapIssue.MISSING;
		}
		final War3Campaign campaign = War3Campaign.playing();
		return campaign.hasMap(header.mapFile) ? MapIssue.ofName(header.mapFile)
				: MapIssue.ofRecordedMap(this.menu.dataSource, header.mapFile);
	}

	boolean startSavedGame(final FileHandle file) {
		CSaveStorage.finishBackgroundWrites();
		try {
			final SavedGame.Header header = SavedGame.readHeader(file);
			final MapIssue issue = playSavedCustomCampaign(header);
			if (issue != MapIssue.NONE) {
				failed(issue.english, issue.english, issue);
				this.menu.singlePlayerMenu.setVisible(true);
				return false;
			}
			setPendingLoad(file, false);
			this.reforgedCampaign = false;
			// The save's own mark (or its map's folder, before the mark) decides when the game starts.
			this.campaignGame = null;
			if (!startMap(header.mapFile, null)) {
				setPendingLoad(null, false);
				return false;
			}
			this.menu.singlePlayerMenu.setVisible(false);
			return true;
		}
		catch (final IOException exc) {
			Log.error(exc);
			this.menu.singlePlayerMenu.setVisible(true);
			return false;
		}
	}

	private void loadAndCacheMapConfigs(final String mapFilename) throws IOException {
		final MapIssue named = MapIssue.ofName(mapFilename);
		if (named != MapIssue.NONE) {
			throw new MapIssueException(named, mapFilename);
		}
		final War3Map map;
		try {
			map = War3MapViewer.beginLoadingMap(this.menu.dataSource, mapFilename);
		}
		catch (final IllegalArgumentException e) {
			throw new MapIssueException(MapIssue.MISSING, mapFilename);
		}
		// The game that starts reads the map again for itself.
		try {
			cacheMapConfigs(map, mapFilename);
		}
		finally {
			map.close();
		}
	}

	private void cacheMapConfigs(final War3Map map, final String mapFilename) throws IOException {
		final War3MapW3i mapInfo = map.readMapInformation();
		this.reforgedGraphicsMapSet = War3MapViewer.mapGraphics(mapInfo);
		if ((this.reforgedGraphicsMapSet == GraphicsSet.DE) && !LayeredDataSource.holdsGraphics(this.menu.dataSource,
				GraphicsSet.DE)) {
			throw new MapIssueException(MapIssue.NEEDS_DE, mapFilename);
		}
		this.reforgedGraphicsMap = this.reforgedGraphicsMapSet != null ? mapFilename : null;
		requireJassScript(map, mapFilename);
		final WTS wtsFile = Warcraft3MapObjectData.loadWTS(map);
		this.menu.rootFrame.setMapStrings(wtsFile);
		final War3MapConfig war3MapConfig = new War3MapConfig(WarsmashConstants.MAX_PLAYERS);
		war3MapConfig.applyPlayerLayout(mapInfo);
		war3MapConfig.applyPlayerNames(mapInfo, this.menu.rootFrame::getTrigStr);
		war3MapConfig.applyMapInformation(mapInfo);
		try (Jass2.ConfigEnvironment configEnvironment = Jass2.loadConfig(map, this.menu.uiViewport,
				this.menu.uiScene, this.menu.rootFrame, war3MapConfig, WarsmashConstants.JASS_FILE_LIST)) {
			// Loading the config already parsed and compiled the whole script; a map that does not compile is refused
			// here rather than after the menu has been left.
			requireCompiledScript(configEnvironment.getScriptError());
			configEnvironment.config();
		}
		shuffleStartLocations(war3MapConfig, prepareMeleeLobby(war3MapConfig, mapInfo),
				this.startLocationRandomOverride != null ? this.startLocationRandomOverride : startLocationRandom());
		this.loadedFixedPlayerSettings = mapInfo.hasFlag(War3MapW3iFlags.FIXED_PLAYER_SETTINGS_FOR_CUSTOM_FORCES);
		this.menu.currentMapConfig = war3MapConfig;
	}

	static void requireCompiledScript(final Exception scriptError) throws IOException {
		if (scriptError instanceof MapIssueException) {
			throw (MapIssueException) scriptError;
		}
		if (scriptError != null) {
			throw new MapScriptException(scriptError);
		}
	}

	static void requireJassScript(final War3Map map, final String mapFilename) throws IOException {
		final MapIssue issue = MapIssue.of(map);
		if (issue != MapIssue.NONE) {
			throw new MapIssueException(issue, mapFilename);
		}
	}

	/**
	 * A map's information and script config read for a start; on failure the menu is left as it was.
	 *
	 * @return false when the map cannot be read or has no script this engine runs
	 */
	boolean prepareMapConfigs(final String mapFilename) {
		failed(null, null, MapIssue.NONE);
		try {
			loadAndCacheMapConfigs(mapFilename);
			return true;
		}
		catch (final IOException | RuntimeException e) {
			Log.error("Unable to read the map " + mapFilename + ":");
			Log.error(e);
			failed(GameResult.describeFailure(e), GameResult.describeFailure(e, LauncherText::inGame),
					MapIssue.ofFailure(e));
			return false;
		}
		catch (final OutOfMemoryError e) {
			// The script of a big map does not fit next to what the phone's heap holds; the player goes back with
			// the reason instead of the application closing.
			Log.error("Out of memory reading the map " + mapFilename + ": " + e);
			failed(LauncherText.get(OUT_OF_MEMORY), LauncherText.inGame(OUT_OF_MEMORY), MapIssue.NONE);
			return false;
		}
	}

	/**
	 * Melee games start as free for all: each player on a team of their own until the lobby joins them.
	 *
	 * @return the slots of the players that take random start locations, none when the map fixes them; the map lists
	 *         its players with their own numbers, which need not start at 0 or follow each other
	 */
	static int[] prepareMeleeLobby(final War3MapConfig config, final War3MapW3i mapInfo) {
		if (!mapInfo.hasFlag(War3MapW3iFlags.MELEE_MAP)
				|| mapInfo.hasFlag(War3MapW3iFlags.FIXED_PLAYER_SETTINGS_FOR_CUSTOM_FORCES)) {
			return new int[0];
		}
		final int[] slots = new int[Math.min(WarsmashConstants.MAX_PLAYERS, mapInfo.getPlayers().size())];
		int count = 0;
		for (final com.etheller.warsmash.parsers.w3x.w3i.Player player : mapInfo.getPlayers()) {
			final int id = player.getId();
			if ((count < slots.length) && (id >= 0) && (id < WarsmashConstants.MAX_PLAYERS)) {
				slots[count++] = config.toSlot(id);
			}
		}
		final int[] result = java.util.Arrays.copyOf(slots, count);
		for (int i = 0; i < result.length; i++) {
			config.getPlayer(result[i]).setTeam(result[i]);
		}
		config.setLobbyTeams(true);
		return result;
	}

	/** With a fixed game seed the random start locations are the same in every run too. */
	private static Random startLocationRandom() {
		final Integer fixed = Integer.getInteger("warsmash.seed");
		return fixed != null ? new Random(fixed) : new Random();
	}

	/**
	 * A melee map without fixed player settings gives its players random start locations, as the original game's
	 * game setup does; the map script itself gives each player its own. With teams together, the players of a team
	 * take the free locations nearest to their first member's.
	 */
	static void shuffleStartLocations(final War3MapConfig config, final int[] slots) {
		shuffleStartLocations(config, slots, startLocationRandom());
	}

	static void shuffleStartLocations(final War3MapConfig config, final int[] slots, final Random random) {
		// Measured: a script's SetGamePlacement(MAP_PLACEMENT_FIXED) keeps each player on the start location its
		// SetPlayerStartLocation gave it.
		if (config.getPlacement() == CMapPlacement.FIXED) {
			return;
		}
		final List<Integer> locations = new ArrayList<>();
		for (final int slot : slots) {
			locations.add(config.getPlayer(slot).getStartLocationIndex());
		}
		Collections.shuffle(locations, random);
		if (config.getPlacement() != CMapPlacement.TEAMS_TOGETHER) {
			for (int i = 0; i < slots.length; i++) {
				config.getPlayer(slots[i]).setStartLocationIndex(locations.get(i));
			}
			return;
		}
		final Map<Integer, List<Integer>> teams = new LinkedHashMap<>();
		final List<Integer> order = new ArrayList<>();
		for (final int slot : slots) {
			order.add(slot);
		}
		Collections.shuffle(order, random);
		for (final int i : order) {
			teams.computeIfAbsent(config.getPlayer(i).getTeam(), (team) -> new ArrayList<>()).add(i);
		}
		for (final List<Integer> members : teams.values()) {
			// a script may have given a player a location the map does not define
			War3MapConfigStartLoc first = null;
			for (int k = 0; (first == null) && (k < locations.size()); k++) {
				first = config.findStartLoc(locations.get(k));
			}
			for (final int member : members) {
				int nearest = 0;
				float nearestDistance = Float.MAX_VALUE;
				for (int k = 0; k < locations.size(); k++) {
					final War3MapConfigStartLoc candidate = config.findStartLoc(locations.get(k));
					if (candidate == null) {
						continue;
					}
					final float dx = candidate.getX() - first.getX();
					final float dy = candidate.getY() - first.getY();
					final float distance = (dx * dx) + (dy * dy);
					if (distance < nearestDistance) {
						nearestDistance = distance;
						nearest = k;
					}
				}
				config.getPlayer(member).setStartLocationIndex(locations.remove(nearest));
			}
		}
	}

	private static final class LoadingMap {

		private final War3MapViewer viewer;
		private final War3Map map;
		private final War3MapW3i mapInfo;

		private MapLoader activeMapLoader = null;

		public LoadingMap(final War3MapViewer viewer, final War3Map map, final War3MapW3i mapInfo) {
			this.viewer = viewer;
			this.map = map;
			this.mapInfo = mapInfo;
		}

	}
}
