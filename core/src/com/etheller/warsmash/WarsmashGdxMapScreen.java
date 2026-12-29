package com.etheller.warsmash;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import com.badlogic.gdx.Application.ApplicationType;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputProcessor;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.TimeUtils;
import com.etheller.interpreter.ast.util.JassProfiler;
import com.etheller.warsmash.input.PointerHolder;
import com.etheller.warsmash.launcher.LauncherText;
import com.etheller.warsmash.units.HashedGameObject;
import com.etheller.warsmash.util.GraphicsContext;
import com.etheller.warsmash.util.SessionResources;
import com.etheller.warsmash.input.touch.SliderHost;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.PointKind;
import com.etheller.warsmash.input.touch.PointerEvent;
import com.etheller.warsmash.input.touch.HeldTouchTarget;
import com.etheller.warsmash.input.touch.TouchTarget;
import com.etheller.warsmash.movie.Movie;
import com.etheller.warsmash.movie.Movies;
import com.etheller.warsmash.datasources.CascDataSourceDescriptor;
import com.etheller.warsmash.datasources.CompoundDataSource;
import com.etheller.warsmash.datasources.CompoundDataSourceDescriptor;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.DataSourceDescriptor;
import com.etheller.warsmash.datasources.FolderDataSourceDescriptor;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.datasources.MapsFolderDataSourceDescriptor;
import com.etheller.warsmash.datasources.MpqDataSourceDescriptor;
import com.etheller.warsmash.datasources.SubdirDataSource;
import com.etheller.warsmash.input.ScriptedInput;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.FadingSpriteBatch;
import com.etheller.warsmash.parsers.jass.Jass2;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.parsers.jass.Jass2.RootFrameListener;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.FrameLimiter;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.util.WarsmashUtils;
import com.etheller.warsmash.viewer5.Model;
import com.etheller.warsmash.viewer5.ModelInstance;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.PathSolver;
import com.etheller.warsmash.viewer5.RenderBatch;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.TextureMapper;
import com.etheller.warsmash.viewer5.handlers.ModelHandler;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraPreset;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraRates;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.PathingProfile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerGameResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayRecording;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRace;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRaceManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.CBasePlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;
import com.etheller.warsmash.launcher.CustomContent;
import com.etheller.warsmash.launcher.DataFolderCheck;
import com.etheller.warsmash.launcher.GamePointer;
import com.etheller.warsmash.launcher.GameResult;
import com.etheller.warsmash.launcher.MapIssue;
import com.etheller.warsmash.launcher.MapScriptException;
import com.etheller.warsmash.parsers.w3x.War3Campaign;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameExit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.HudViewport;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.InterfaceScenes;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.MeleeUI;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.toggle.MeleeToggleUI;

public class WarsmashGdxMapScreen implements InputProcessor, Screen, TouchTarget.Source, SliderHost {
	public static final boolean ENABLE_AUDIO = true;
	private final War3MapViewer viewer;
	private final Rectangle tempRect = new Rectangle();

	// libGDX stuff
	private OrthographicCamera uiCamera;
	private SpriteBatch batch;
	private HudViewport uiViewport;
	private GlyphLayout glyphLayout;

	private Texture solidGreenTexture;

	private ShapeRenderer shapeRenderer;


	private Scene uiScene;
	private Scene filterScene;
	private WarsmashUI meleeUI;
	private MeleeUI baseMeleeUI;
	private final TouchTarget touchTarget;
	private final ScriptedInput scriptedInput = ScriptedInput.fromProperty();

	private static final int LAYER_LOWER = 0;
	private static final int LAYER_UPPER = 1;
	private static final int LAYER_MODAL = 2;
	private static final int LAYER_FILTER = 3;
	/** Under the models of a map's own frames, GameUI.SCRIPT_SPRITE_DEPTH, and over the console's models. */
	private static final float UPPER_LAYER_DEPTH = 0.6f;
	/** Frames a dropped game's screens need to be disposed before the next game loads. */
	private static final int RESTART_FRAMES = 3;
	private final WarsmashGdxMultiScreenGame screenManager;
	private final WarsmashGdxMenuScreen menuScreen;
	private final CPlayerUnitOrderListener uiOrderListener;
	private CommonEnvironment commonEnv;
	private int previousVao;
	private int vao;
	/** The GL the vertex array was made with, which leaves deletes alone once its context is lost. */
	private GL30 vaoGl;
	private SessionResources.Scope sessionResources;
	private static final long BACK_DEBOUNCE_MILLIS = 400;
	private boolean disposed;
	private long lastBackMillis = -BACK_DEBOUNCE_MILLIS;
	/** The longest the app's pause waits for a step that runs on the simulation thread. */
	private static final long BACKGROUND_PARK_MILLIS = 200;
	/** The textures drawn this recently before the app left are read again when it comes back. */
	private static final int RESUME_RESTORE_FRAMES = 180;
	/** How long the app's return reads textures before the frame is drawn; the rest are read on helper threads. */
	private static final long RESUME_RESTORE_NANOS = 150_000_000L;
	/** How long a frame of the wait after the app's return uploads the textures the helpers have read. */
	private static final long RESUME_UPLOAD_SLICE_NANOS = 50_000_000L;
	/**
	 * The longest the view waits for its textures after the app's return; the textures each end their reading (or its
	 * failure) well before, this only keeps a game from staying behind the wait.
	 */
	private static final long RESUME_WAIT_LIMIT_NANOS = 30_000_000_000L;
	/**
	 * The app came back and textures it let go that the view drew last are not back yet: the view waits for them, and a
	 * single player game stays paused, so that nothing goes on unseen and nothing is drawn without its textures.
	 */
	private boolean waitingForTextures;
	private long resumedNanos;
	private int texturesToWaitFor;
	private BitmapFont resumingFont;
	/** A texture not drawn for this many frames is let go when the system asks for memory. */
	private static final int TRIM_IDLE_FRAMES = 600;
	private static final long TRIM_IDLE_MILLIS = 60_000;
	/**
	 * A pointer move that came while the simulation thread was in a step: the interface reads the simulation for it,
	 * so it is handled at the start of the next frame (only the newest one counts).
	 */
	private boolean moveDeferred;
	private int deferredMoveX;
	private int deferredMoveY;
	private int deferredDragPointer = -1;
	private boolean scriptFailed;
	private boolean victoryRecorded;
	private String scriptFailureReason;
	private MapIssue scriptFailureIssue = MapIssue.NONE;
	/** A save that could not be loaded leaves the game as soon as it is shown. */
	private boolean quitAtStart;
	private MeleeToggleUI toggleUI;
	private static final int SETUP_STEPS = 7;
	private int setupStep;
	private final long[] setupNanos = new long[SETUP_STEPS];
	private int setupFrames;
	private long longestSetupFrameNanos;
	private Jass2.CommonLoad commonLoad;
	private SavedGame.Loading savedGameLoading;
	private static final float MAX_INTERFACE_FRAME_TIME = 3 * WarsmashConstants.SIMULATION_STEP_TIME;

	public WarsmashGdxMapScreen(final War3MapViewer mapViewer, final WarsmashGdxMultiScreenGame screenManager,
			final WarsmashGdxMenuScreen menuScreen, final CPlayerUnitOrderListener uiOrderListener) {
		this.viewer = mapViewer;
		this.touchTarget = new HeldTouchTarget(new GameTouchTarget(), action -> this.viewer.whileSimulationHeld(PerfStats.Micro.HOLD_TOUCH,
				PerfStats.Count.HOLDS_TOUCH, action));
		this.screenManager = screenManager;
		this.menuScreen = menuScreen;
		this.uiOrderListener = uiOrderListener;
	}

	public War3MapViewer getViewer() {
		return this.viewer;
	}

	public WarsmashGdxMenuScreen getMenuScreen() {
		return this.menuScreen;
	}

	public boolean isDisposed() {
		return this.disposed;
	}

	/** Leaves the game as the Quit Mission button does: the score screen's exit, back to the menu or the launcher. */
	public void quitMission() {
		this.baseMeleeUI.quitMission();
	}

	/**
	 * Sets up the game in steps, one a frame, while the menu still draws the loading screen: together they took a
	 * frame of up to a second with nothing drawn. The game's first step waits for {@link #show()}, so nothing the
	 * player could see or do comes between them.
	 *
	 * @return whether the setup is done and the screen can be shown
	 */
	public boolean setUpNext() {
		if (this.setupStep >= SETUP_STEPS) {
			return true;
		}
		final long start = System.nanoTime();
		if (this.setupStep == 0) {
			PerfStats.checkSwitchFile();
			ImageUtils.beginUiTextureRecording();
			this.sessionResources = SessionResources.begin();
		}
		else {
			// What the menu makes in the frames between belongs to the menu.
			SessionResources.resume(this.sessionResources);
		}
		boolean stepDone = true;
		try {
			switch (this.setupStep) {
			case 0:
				buildInterface();
				break;
			case 1: {
				// The toggle's only interface is the melee one: its main, a slice a frame.
				final long mainStart = System.nanoTime();
				stepDone = this.baseMeleeUI.mainNext();
				PerfStats.setupPart("interface main slice", mainStart);
				if (!stepDone) {
					break;
				}
				long part = System.nanoTime();
				if (this.viewer.isScriptSpeakingLines()) {
					this.baseMeleeUI.prepareLipSync();
				}
				PerfStats.setupPart("lip sync", part);
				part = System.nanoTime();
				this.toggleUI.setCurrentUI(0);
				updateUIScene();
				PerfStats.setupPart("update ui scene", part);
				part = System.nanoTime();
				resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
				PerfStats.setupPart("resize", part);
				break;
			}
			case 2:
				try {
					this.viewer.loadAfterUI();
				}
				catch (final IOException e) {
					throw new RuntimeException(e);
				}
				break;
			case 3:
				if (this.commonLoad == null) {
					this.commonLoad = new Jass2.CommonLoad(this.viewer.mapMpq, this.uiViewport, this.uiScene,
							this.viewer, this.meleeUI, WarsmashConstants.JASS_FILE_LIST);
				}
				stepDone = this.commonLoad.next();
				if (stepDone) {
					this.commonEnv = this.commonLoad.getEnvironment();
					this.commonLoad = null;
				}
				break;
			case 4:
				stepDone = startScriptNext();
				break;
			case 5:
				this.viewer.preloadSoundsAtStart(this.baseMeleeUI.getInterfaceSoundKeys());
				DataErrors.logReport("map start");
				ImageUtils.endUiTextureRecording();
				break;
			default:
				if (this.viewer.getSavedGameToLoad() != null) {
					stepDone = this.quitAtStart || this.viewer.prepareSavedGameModelsNext();
				}
				else if (!this.scriptFailed) {
					stepDone = this.viewer.prepareFirstFrameNext();
					if (stepDone) {
						final long warmStart = System.nanoTime();
						this.baseMeleeUI.warmSelection();
						PerfStats.setupPart("first selection read ahead", warmStart);
					}
				}
				if (stepDone && !this.quitAtStart && !this.scriptFailed) {
					this.viewer.prepareWorldPicture();
					this.baseMeleeUI.prepareFirstUses();
				}
				break;
			}
		}
		finally {
			SessionResources.end(this.sessionResources);
		}
		final long nanos = System.nanoTime() - start;
		this.setupNanos[this.setupStep] += nanos;
		this.setupFrames++;
		this.longestSetupFrameNanos = Math.max(this.longestSetupFrameNanos, nanos);
		if (stepDone) {
			this.setupStep++;
		}
		return this.setupStep >= SETUP_STEPS;
	}

	/**
	 * The part of the setup done, for the loading bar: each step by about the part of a setup it takes (the opening
	 * steps most, then the interface's main and the script's load).
	 */
	public float getSetupRatio() {
		float done = 0;
		for (int step = 0; step < this.setupStep; step++) {
			done += setupStepWeight(step);
		}
		if (this.setupStep == (SETUP_STEPS - 1)) {
			done += setupStepWeight(this.setupStep) * this.viewer.getFirstFrameRatio();
		}
		return Math.min(1, done / 100);
	}

	/** The part of a setup, in percent, the step takes, as measured on a campaign map. */
	private static float setupStepWeight(final int step) {
		switch (step) {
		case 1:
			return 20;
		case 3:
			return 10;
		case 5:
			return 8;
		case 6:
			return 56;
		default:
			return 2;
		}
	}

	/** Whether every setup step has run and {@link #show()} only switches to the game. */
	public boolean isSetUp() {
		return this.setupStep >= SETUP_STEPS;
	}

	/*
	 * (non-Javadoc)
	 *
	 * @see com.badlogic.gdx.ApplicationAdapter#create()
	 */
	@Override
	public void show() {
		final long showStart = System.nanoTime();
		while (!setUpNext()) {
		}
		SessionResources.resume(this.sessionResources);
		final ByteBuffer tempByteBuffer = ByteBuffer.allocateDirect(4);
		tempByteBuffer.order(ByteOrder.LITTLE_ENDIAN);
		final IntBuffer temp = tempByteBuffer.asIntBuffer();
		this.vaoGl = Gdx.gl30;
		this.vaoGl.glGenVertexArrays(1, temp);
		this.previousVao = WarsmashGdxGame.VAO;
		this.vao = temp.get(0);
		WarsmashGdxGame.VAO = this.vao;
		Gdx.gl30.glBindVertexArray(WarsmashGdxGame.VAO);
		Gdx.gl30.glClearColor(0.0f, 0.0f, 0.0f, 1); // TODO remove white background
		Gdx.gl30.glEnable(GL30.GL_SCISSOR_TEST);

		Gdx.input.setInputProcessor(this);
		// Android's Back would otherwise close the activity and drop the match without a word.
		Gdx.input.setCatchKey(Input.Keys.BACK, true);
		if (this.quitAtStart) {
			Gdx.app.postRunnable(this.baseMeleeUI::quitMission);
		}
		this.menuScreen.releaseMenuTemplates();
		// The menu's frame that switches to the game still draws the loading screen after this: textures let go now would
		// be asked for again by that draw, as loads the menu never finishes, and be missing from the next loading screen.
		Gdx.app.postRunnable(() -> {
			if (this.screenManager.getScreen() == this) {
				this.menuScreen.releaseLoadingScreen();
				this.menuScreen.releaseGameTextures();
			}
		});
		// What the loading shared between object fields is not needed once the data is built.
		HashedGameObject.releaseSharedValues();
		PerfStats.showDone(showStart, this.setupNanos, this.setupFrames, this.longestSetupFrameNanos);
		PerfStats.loadMark("game screen shown", false);
	}

	private void buildInterface() {
		final String renderer = Gdx.gl.glGetString(GL20.GL_RENDERER);
		Log.warn("Renderer: " + renderer);

		final Element cameraData = this.viewer.miscData.get("Camera");
		Element cameraListenerData = this.viewer.miscData.get("Listener");
		if (cameraListenerData == null) {
			cameraListenerData = new Element("Listener", new DataTable(null));
		}
		final CameraPreset[] cameraPresets = new CameraPreset[6];
		for (int i = 0; i < cameraPresets.length; i++) {
			cameraPresets[i] = new CameraPreset(cameraData.getFieldFloatValue("AOA", i),
					cameraData.getFieldFloatValue("FOV", i), cameraData.getFieldFloatValue("Rotation", i),
					cameraData.getFieldFloatValue("Rotation", i + cameraPresets.length),
					cameraData.getFieldFloatValue("Rotation", i + (cameraPresets.length * 2)),
					cameraData.getFieldFloatValue("Distance", i), cameraData.getFieldFloatValue("FarZ", i),
					cameraData.getFieldFloatValue("NearZ", i), cameraData.getFieldFloatValue("Height", i),
					cameraListenerData.getFieldFloatValue("ListenerDistance", i),
					cameraListenerData.getFieldFloatValue("ListenerAOA", i));
		}

		Log.info("Loaded");

		final InterfaceScenes scenes = new InterfaceScenes(this.viewer);
		final Scene portraitScene = scenes.portrait;
		this.filterScene = scenes.filter;
		this.uiScene = scenes.ui;
		if (ENABLE_AUDIO) {
			this.uiScene.enableAudio();
		}

//		this.mainModel = (MdxModel) this.viewer.load("UI\\Glues\\MainMenu\\MainMenu3D_exp\\MainMenu3D_exp.mdx",

		// libGDX stuff
		final int width = Gdx.graphics.getWidth();
		final int height = Gdx.graphics.getHeight();

		this.glyphLayout = new GlyphLayout();

		// Constructs a new OrthographicCamera, using the given viewport width and
		// height
		// Height is multiplied by aspect ratio.
		this.uiCamera = new OrthographicCamera();
		int aspect3By4Width;
		int aspect3By4Height;
		if (width < ((height * 4) / 3)) {
			aspect3By4Width = width;
			aspect3By4Height = (width * 3) / 4;
		}
		else {
			aspect3By4Width = (height * 4) / 3;
			aspect3By4Height = height;
		}
		this.uiViewport = new HudViewport(aspect3By4Width, aspect3By4Height, this.uiCamera);
		this.uiViewport.setRequestedScale(TouchInputRouter.hudScale());
		this.uiViewport.setScaleListener(this::refitInterface);
		this.uiViewport.update(width, height);

		this.uiViewport.centerOnDesign(this.uiCamera);
		this.uiCamera.update();

		this.batch = new FadingSpriteBatch();

//		this.consoleUITexture = new Texture(new DataSourceFileHandle(this.viewer.dataSource, "AlphaUi.png"));

		this.solidGreenTexture = ImageUtils.getAnyExtensionTexture(this.viewer.dataSource,
				"ReplaceableTextures\\TeamColor\\TeamColor06.blp");

		this.shapeRenderer = new ShapeRenderer();

		final Element cameraRatesElement = this.viewer.miscData.get("CameraRates");
		final CameraRates cameraRates = new CameraRates(cameraRatesElement.getFieldFloatValue("AOA"),
				cameraRatesElement.getFieldFloatValue("FOV"), cameraRatesElement.getFieldFloatValue("Rotation"),
				cameraRatesElement.getFieldFloatValue("Distance"), cameraRatesElement.getFieldFloatValue("Forward"),
				cameraRatesElement.getFieldFloatValue("Strafe"));
		final MeleeUI baseMeleeUI = new MeleeUI(this.viewer.mapMpq, this.uiViewport, this.uiScene, portraitScene,
				cameraPresets, cameraRates, this.viewer, new RootFrameListener() {
					@Override
					public void onCreate(final GameUI rootFrame) {
						WarsmashGdxMapScreen.this.viewer.setGameUI(rootFrame);
					}
				}, this.uiOrderListener, new Runnable() {
					@Override
					public void run() {
						// The movies PlayCinematic asked for play as the game is left, before the next level.
						final List<Movie> movies = Movies.find(WarsmashGdxMapScreen.this.viewer.dataSource,
								WarsmashGdxMapScreen.this.viewer.simulation.takeQueuedCinematics(),
								Gdx.graphics.getWidth());
						if (movies.isEmpty()) {
							WarsmashGdxMapScreen.this.viewer.leaveGameAfterServedCall(this::leaveGame);
						}
						else {
							// The game's music ends with the game, not under its movies.
							WarsmashGdxMapScreen.this.meleeUI.gameClosed();
							Movies.play(movies, () -> Gdx.app.postRunnable(this::leaveGame));
						}
					}

					private void leaveGame() {
						WarsmashGdxMapScreen.this.viewer.stopSimulation();
						final GameResult result = gameResult(
								WarsmashGdxMapScreen.this.scriptFailed ? "error" : localPlayerResult());
						if (WarsmashGdxMapScreen.this.scriptFailed) {
							result.reason = GameResult
									.describeFailure(WarsmashGdxMapScreen.this.commonEnv.getScriptError());
							result.issue = WarsmashGdxMapScreen.this.scriptFailureIssue;
						}
						recordVictory();
						// The menu picks up its own sounds and textures from here on.
						WarsmashGdxMapScreen.this.endSession();
						final WarsmashGdxMenuScreen.GameEndListener gameEndListener = WarsmashGdxMapScreen.this.menuScreen
								.getGameEndListener();
						final CGameExit exit = WarsmashGdxMapScreen.this.viewer.getGameExit();
						// A save to go on with (a hub left for a zone) is the engine's to load, not the launcher's.
						final boolean ended = !exit.hasNextLevel() || ((exit.getSavedGame() == null)
								&& "victory".equals(result.result)
								&& WarsmashGdxMapScreen.this.menuScreen.endsBefore(exit.getNextLevel()));
						if ((gameEndListener != null) && ended && (exit.getNextReplay() == null)) {
							final SavedGame.Loadability loadFailure = SavedGame.consumeLoadFailure();
							result.loadFailure = loadFailure == null ? null : loadFailure.name();
							result.nextLevel = exit.hasNextLevel() ? exit.getNextLevel() : null;
							result.straightOn = (result.nextLevel != null) && "victory".equals(result.result)
									&& !exit.isNextLevelScoreScreen();
							WarsmashGdxMapScreen.this.screenManager.setScreen(null);
							CGameCache.dropUnsaved();
							gameEndListener.gameEnded(result);
							return;
						}
						if ((gameEndListener != null) && isLeftFor(exit, result)) {
							gameEndListener.gameLeft(result);
						}
						WarsmashGdxMapScreen.this.menuScreen.onReturnFromGame(exit.isCampaignSelectScreenForced(),
								(exit.getNextReplay() != null) || exit.hasNextLevel());
						WarsmashGdxMapScreen.this.screenManager.setScreen(WarsmashGdxMapScreen.this.menuScreen);
						if (WarsmashGdxMapScreen.this.scriptFailed) {
							WarsmashGdxMapScreen.this.menuScreen
									.showMapLoadError(WarsmashGdxMapScreen.this.scriptFailureReason,
											WarsmashGdxMapScreen.this.scriptFailureIssue);
						}
						CGameCache.dropUnsaved();
						final WarsmashGdxMenuScreen menu = WarsmashGdxMapScreen.this.menuScreen;
						if (exit.getNextReplay() != null) {
							afterDispose(() -> menu.startReplay(exit.getNextReplay(), exit.getNextReplayStartTick(),
									exit.isNextReplayForced()));
						}
						else if (exit.hasNextLevel()) {
							afterDispose(() -> menu.startMap(exit.getNextLevel(), exit.getNextComputerSlots(),
									exit.getSavedGame(), exit.isSavedGameLoadedByScript()));
						}
					}

					/**
					 * The next game starts once this one is taken apart: leaving the screen queued its dispose, which
					 * runs first, or ran it already when the application closes.
					 */
					private void afterDispose(final Runnable start) {
						if (WarsmashGdxMapScreen.this.disposed) {
							start.run();
						}
						else {
							Gdx.app.postRunnable(start);
						}
					}
				});
		baseMeleeUI.setConfiguration(this.menuScreen.getConfiguration());
		baseMeleeUI.setResultShownOutside(this.menuScreen.showsResultOutside());
		baseMeleeUI.setReforgedSkin(this.menuScreen.isReforgedLoadingScreens());
		this.baseMeleeUI = baseMeleeUI;
		this.toggleUI = new MeleeToggleUI(baseMeleeUI, Arrays.asList(baseMeleeUI));
		this.meleeUI = this.toggleUI;
		this.viewer.getCommandErrorListener().setDelegate(this.meleeUI);
		final LibGDXContentLayerModel libgdxContentModel = new LibGDXContentLayerModel(null, this.viewer, "",
				this.viewer.mapPathSolver, "");
		final LibGDXContentLayerModelInstance libgdxContentInstance = (LibGDXContentLayerModelInstance) libgdxContentModel
				.addInstance();
		libgdxContentInstance.layer = LAYER_LOWER;
		libgdxContentInstance.setLocation(0f, 0f, -0.5f);
		libgdxContentInstance.setScene(this.uiScene);
		// The interface's 3D models (time of day, cooldowns, minimap camps) sit between the first two layers, so the
		// frames drawn over the minimap cover them too; the models of a map's own frames are over those, under the
		// dialogs, and the cursor is above all.
		final LibGDXContentLayerModelInstance upperContentInstance = (LibGDXContentLayerModelInstance) libgdxContentModel
				.addInstance();
		upperContentInstance.layer = LAYER_UPPER;
		upperContentInstance.setLocation(0f, 0f, UPPER_LAYER_DEPTH);
		upperContentInstance.setScene(this.uiScene);
		final LibGDXContentLayerModelInstance modalContentInstance = (LibGDXContentLayerModelInstance) libgdxContentModel
				.addInstance();
		modalContentInstance.layer = LAYER_MODAL;
		modalContentInstance.setLocation(0f, 0f, 0.8f);
		modalContentInstance.setScene(this.uiScene);
		final LibGDXContentLayerModelInstance filterContentInstance = (LibGDXContentLayerModelInstance) libgdxContentModel
				.addInstance();
		filterContentInstance.layer = LAYER_FILTER;
		filterContentInstance.setScene(this.filterScene);
	}

	/**
	 * Loads the save the game starts from, or runs the map script's main, a slice at a time.
	 *
	 * @return whether that is done
	 */
	private boolean startScriptNext() {
		final FileHandle savedGame = this.viewer.getSavedGameToLoad();
		if (savedGame != null) {
			try {
				if (this.savedGameLoading == null) {
					this.savedGameLoading = this.commonEnv.beginSavedGameLoad(this.viewer, savedGame);
				}
				final boolean loaded = this.savedGameLoading.next();
				if (loaded) {
					// its bytes and tables are of no more use and would be kept for the whole game
					this.savedGameLoading = null;
					final CPlayerUnitOrderListener orderListener = this.meleeUI.getUnitOrderListener();
					if (orderListener != null) {
						this.viewer.simulation.getPlatformData().sendAgain(orderListener);
					}
				}
				return loaded;
			}
			catch (final IOException e) {
				// Nothing of the save has been applied yet. Starting the map instead would pass for a load, so the
				// game goes back to the menu, which tells why.
				Log.error("Could not load the saved game " + savedGame.name() + ": " + e.getMessage());
				SavedGame.loadFailed(savedGame, e);
				this.quitAtStart = true;
				return true;
			}
			catch (final RuntimeException e) {
				// Past the point where the map's own state was replaced nothing can be started again, so the game
				// leaves for the menu, which tells that the save could not be loaded.
				Log.error("Could not finish loading the saved game " + savedGame.name());
				Log.error(e);
				SavedGame.loadFailed(savedGame, new IOException("Could not load the saved game", e));
				this.quitAtStart = true;
				return true;
			}
		}
		else if (this.commonEnv.getScriptError() != null) {
			// The original game shows an error for a map whose script does not compile and does not play it.
			final MapScriptException failure = new MapScriptException(this.commonEnv.getScriptError());
			Log.error(failure.getMessage());
			this.scriptFailureIssue = MapIssue.ofFailure(this.commonEnv.getScriptError());
			this.scriptFailureReason = this.scriptFailureIssue != MapIssue.NONE ? this.scriptFailureIssue.english
					: failure.shown(LauncherText::inGame);
			this.scriptFailed = true;
			this.quitAtStart = true;
		}
		else {
			this.commonEnv.main();
		}
		return true;
	}

	public static DataSource parseDataSources(final DataTable warsmashIni) {
		return parseDataSources(warsmashIni, GameLanguage.configured(warsmashIni), true);
	}

	/**
	 * The data sources in a language of the caller's choice, which leaves the language the running game and the skin
	 * read in as it is: for text that is wanted in a language besides the chosen one.
	 */
	public static DataSource parseDataSources(final DataTable warsmashIni, final String language) {
		return parseDataSources(warsmashIni, GameLanguage.canonical(language), false);
	}

	private static DataSource parseDataSources(final DataTable warsmashIni, final String language,
			final boolean noteLanguage) {
		final List<DataSourceDescriptor> dataSourcesList = new ArrayList<>();
		final List<String> allCascPrefixes = new ArrayList<>();
		parseDataSourceDescriptors(warsmashIni, dataSourcesList, allCascPrefixes, language, noteLanguage);
		final DataSource baseCompoundDataSource = new CompoundDataSourceDescriptor(dataSourcesList).createDataSource();

		final List<DataSource> subdirDataSourcesList = new ArrayList<>();
//		Collections.reverse(allCascPrefixes);
		for (final String prefix : allCascPrefixes) {
			subdirDataSourcesList.add(new SubdirDataSource(baseCompoundDataSource, prefix + "\\"));
		}
		subdirDataSourcesList.add(baseCompoundDataSource);
		return new CompoundDataSource(subdirDataSourcesList);
	}

	public static void parseDataSourceDescriptors(final DataTable warsmashIni,
			final List<DataSourceDescriptor> dataSourcesList, final List<String> allCascPrefixes) {
		parseDataSourceDescriptors(warsmashIni, dataSourcesList, allCascPrefixes, GameLanguage.configured(warsmashIni),
				true);
	}

	private static String unquote(final String path) {
		return (path.length() > 1) && path.startsWith("\"") && path.endsWith("\"") ? path.substring(1, path.length() - 1)
				: path;
	}

	private static void parseDataSourceDescriptors(final DataTable warsmashIni,
			final List<DataSourceDescriptor> dataSourcesList, final List<String> allCascPrefixes,
			final String language, final boolean noteLanguage) {
		final Element dataSourcesConfig = warsmashIni.get("DataSources");
		if (noteLanguage) {
			GameLanguage.useInGame(warsmashIni);
			GameLanguage.useForSkin(GameLanguage.inGame());
		}
		final int sourceCount = CustomContent.sourceCount(dataSourcesConfig);
		for (int i = 0; i < sourceCount; i++) {
			final String numberText = (i < 10 ? "0" : "") + i;
			String type = dataSourcesConfig.getField("Type" + numberText);
			String path = dataSourcesConfig.getField("Path" + numberText);
			// A folder that only points at the player's CASC game is that game.
			final File pointed = path.isEmpty() ? null : GamePointer.location(new File(unquote(path)));
			if ((pointed != null) && ("Folder".equalsIgnoreCase(type) || "CASC".equalsIgnoreCase(type))) {
				type = "CASC";
				path = pointed.getAbsolutePath();
			}
			switch (type) {
			case "Folder": {
				dataSourcesList.add(new FolderDataSourceDescriptor(path));
				addLanguageFolder(dataSourcesList, path, language);
				break;
			}
			case "Maps": {
				dataSourcesList.add(new MapsFolderDataSourceDescriptor(path));
				break;
			}
			case "MPQ": {
				dataSourcesList.add(new MpqDataSourceDescriptor(path));
				break;
			}
			case "CASC": {
				final String prefixes = pointed != null ? DataFolderCheck.cascPrefixes(pointed)
						: dataSourcesConfig.getField("Prefixes" + numberText);
				final String product = dataSourcesConfig.getField("Product" + numberText);
				// The table layout is read from the storage's own header; the key only forces the older one.
				final boolean oldFormat = "1".equals(dataSourcesConfig.getField("OldFormat" + numberText).trim());
				final List<String> parsedPrefixes = new ArrayList<>(
						GameLanguage.prefixes(Arrays.asList(prefixes.split(",")), language));
				allCascPrefixes.addAll(parsedPrefixes);
				dataSourcesList.add(new CascDataSourceDescriptor(path, parsedPrefixes, product, oldFormat));
				break;
			}
			case "":
				continue;
			default:
				throw new RuntimeException("Unknown data source type: " + type);
			}
		}
	}

	/**
	 * The language folder of the chosen language over the folder of the data's own, when the folder has one: a sibling
	 * of a "_locales\xx.w3mod" folder, or the "_locales" folder of a flat Classic folder.
	 */
	static void addLanguageFolder(final List<DataSourceDescriptor> sources, final String path,
			final String language) {
		String layer = GameLanguage.siblingFolder(path, language);
		if (layer == null) {
			layer = GameLanguage.childFolder(path, language);
		}
		if ((layer != null) && new File(layer).isDirectory()) {
			sources.add(new FolderDataSourceDescriptor(layer));
		}
	}

	/** The interface's scale changed with a dialog opening or closing: everything laid out by it is fitted again. */
	private void refitInterface() {
		if (this.meleeUI != null) {
			this.meleeUI.resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
		}
		updateUIScene();
	}

	private void updateUIScene() {
		this.tempRect.x = this.uiViewport.getScreenX();
		this.tempRect.y = this.uiViewport.getScreenY();
		this.tempRect.width = this.uiViewport.getScreenWidth();
		this.tempRect.height = this.uiViewport.getScreenHeight();
		this.uiScene.camera.viewport(this.tempRect);
		final float worldWidth = this.uiViewport.getWorldWidth();
		final float worldHeight = this.uiViewport.getWorldHeight();
		final float xScale = worldWidth / this.uiViewport.getMinWorldWidth();
		final float yScale = worldHeight / this.uiViewport.getMinWorldHeight();
		final float uiSceneWidth = 0.8f * xScale;
		final float uiSceneHeight = 0.6f * yScale;
		final float uiSceneX = ((0.8f - uiSceneWidth) / 2);
		// A larger interface shows the bottom of its design; a taller screen shows its middle.
		final float uiSceneY = (yScale < 1) ? 0 : ((0.6f - uiSceneHeight) / 2);
		this.uiScene.camera.ortho(uiSceneX, uiSceneWidth + uiSceneX, uiSceneY, uiSceneHeight + uiSceneY, -1024f, 1024);
		this.filterScene.camera.copyProjection(this.uiScene.camera);
	}

	@Override
	public void render(final float delta) {
		PerfStats.beginFrame();
		if (this.uiViewport.isOutdated()) {
			resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
		}
		this.uiCamera.update();
		Gdx.gl30.glEnable(GL30.GL_SCISSOR_TEST);
		// Like the game, which runs slower on a slow frame instead of catching up, the interface's fades do not skip
		// ahead: the first frames, drawn while textures are still being uploaded, would end a map's opening fade from
		// black before it is ever seen.
		final float deltaTime = Math.min(Gdx.graphics.getDeltaTime(), MAX_INTERFACE_FRAME_TIME);
		Gdx.gl30.glBindVertexArray(WarsmashGdxGame.VAO);
		if (this.moveDeferred) {
			this.viewer.tryWhileSimulationHeld(this::runDeferredMove);
		}
		if (this.scriptedInput != null) {
			this.scriptedInput.update(this);
		}
		this.meleeUI.update(deltaTime);
		PerfStats.end(PerfStats.Section.MELEE_UI);
		if (this.waitingForTextures && !texturesBackAfterResume()) {
			renderWaitingForTextures();
			FrameLimiter.limit();
			PerfStats.renderEnd();
			return;
		}
		this.filterScene.show = this.meleeUI.isCineFilterShown();
		this.viewer.updateAndRender();

		WarsmashGdxGame.leaveViewerState(this.viewer.webGL);

		Gdx.gl30.glActiveTexture(GL30.GL_TEXTURE0);
		GammaOverlay.render(this.batch);
		this.meleeUI.afterFrame();
		PerfStats.end(PerfStats.Section.FRAME_END);
		if (PerfStats.finishWanted()) {
			Gdx.gl30.glFinish();
			PerfStats.end(PerfStats.Section.GPU_WAIT);
		}
		FrameLimiter.limit();
		PerfStats.end(PerfStats.Section.LIMITER);
		PerfStats.renderEnd();
	}

	private void renderLibGDXContent(final int layer) {

		Gdx.gl30.glClear(GL30.GL_DEPTH_BUFFER_BIT);
		WarsmashGdxGame.leaveViewerState(this.viewer.webGL);

		Gdx.gl30.glActiveTexture(GL30.GL_TEXTURE0);

		this.uiViewport.apply();
		this.batch.setColor(1, 1, 1, 1);
		this.batch.setProjectionMatrix(this.uiCamera.combined);
		final int drawsBefore = this.batch.totalRenderCalls;
		this.batch.begin();
		if (layer == LAYER_MODAL) {
			this.meleeUI.renderModal(this.batch, this.glyphLayout);
		}
		else if (layer == LAYER_FILTER) {
			this.meleeUI.renderCineFilter(this.batch);
		}
		else if (layer == LAYER_UPPER) {
			this.meleeUI.renderUpper(this.batch, this.glyphLayout);
		}
		else {
			this.meleeUI.render(this.batch, this.glyphLayout);
		}
		this.batch.end();
		PerfStats.interfaceDraws(this.batch.totalRenderCalls - drawsBefore);

		WarsmashGdxGame.enterViewerState();
	}

	@Override
	public void dispose() {
		if (this.disposed) {
			return;
		}
		this.disposed = true;
		// a program closed on the score screen, or over the last dialog, does not leave the game first
		this.viewer.stopSimulation();
		recordVictory();
		endSession();
		DataErrors.logReport("map end");
		DataErrors.clear();
		PathingProfile.gameEnded();
		JassProfiler.dump();
		// A game whose setup was cut off has what the steps so far made, and no vertex array yet.
		if (this.meleeUI != null) {
			this.meleeUI.dispose();
		}
		if (this.batch != null) {
			this.batch.dispose();
		}
		if (this.shapeRenderer != null) {
			this.shapeRenderer.dispose();
		}
		if (this.sessionResources != null) {
			this.sessionResources.dispose();
		}
		this.viewer.dispose();
		HashedGameObject.releaseSharedValues();
		if (this.vaoGl != null) {
			final IntBuffer vaos = BufferUtils.newIntBuffer(1);
			vaos.put(0, this.vao);
			this.vaoGl.glDeleteVertexArrays(1, vaos);
			WarsmashGdxGame.VAO = this.previousVao;
			// After a lost context the one before belongs to it as well.
			if (this.vaoGl == Gdx.gl30) {
				this.vaoGl.glBindVertexArray(WarsmashGdxGame.VAO);
			}
		}
		this.screenManager.mapScreenDisposed(this);
	}

	private void recordVictory() {
		if (this.victoryRecorded || this.scriptFailed || this.viewer.isReplayPlayback()
				|| !"victory".equals(localPlayerResult())) {
			return;
		}
		this.victoryRecorded = true;
		final War3MapConfig config = this.viewer.getMapConfig();
		final CMapDifficulty difficulty = config == null ? null : config.getGameDifficulty();
		this.menuScreen.recordVictory(this.viewer.getMapFileName(),
				difficulty == null ? "" : difficulty.name().toLowerCase(Locale.ROOT));
	}

	/** How the game ended for the local player: victory, defeat or tie, or quit when it had no result yet. */
	public String localPlayerResult() {
		try {
			final CPlayerGameResult result = this.viewer.simulation.getPlayer(this.viewer.getLocalPlayerIndex())
					.getRemovedResult();
			if ((result == null) || (result == CPlayerGameResult.NEUTRAL)) {
				return "quit";
			}
			return result.name().toLowerCase(Locale.ROOT);
		}
		catch (final RuntimeException e) {
			return "quit";
		}
	}

	/**
	 * How the game ended for the local player: the map, the race played, the time, the difficulty and the numbers the
	 * score screen shows.
	 */
	public GameResult gameResult(final String result) {
		final GameResult[] ended = new GameResult[1];
		// A game that has not ended (a lost GL context) is still stepped by its own thread meanwhile.
		try {
			this.viewer.whileSimulationHeld(() -> ended[0] = readGameResult(result));
		}
		catch (final RuntimeException e) {
			// A simulation thread that failed has stopped; what it left is read as it is.
			Log.error("The game result is read without holding the simulation: " + e);
		}
		if (ended[0] == null) {
			ended[0] = readGameResult(result);
		}
		return ended[0];
	}

	private GameResult readGameResult(final String result) {
		final GameResult ended = new GameResult();
		ended.result = result;
		ended.map = this.viewer.getMapFileName();
		ended.campaign = this.viewer.getCampaign();
		final War3Campaign customCampaign = War3Campaign.playing();
		if ((customCampaign != null) && (ended.campaign == CampaignCatalog.CUSTOM_CAMPAIGN)) {
			ended.customCampaign = customCampaign.getFile().getAbsolutePath();
		}
		ended.race = localPlayerRace();
		try {
			final CSimulation simulation = this.viewer.simulation;
			ended.seconds = (int) (simulation.getGameTurnTick() * WarsmashConstants.SIMULATION_STEP_TIME);
			final War3MapConfig config = this.viewer.getMapConfig();
			if (config != null) {
				final String name = config.getMapName();
				ended.mapName = name == null ? "" : name;
				final CMapDifficulty difficulty = config.getGameDifficulty();
				ended.difficulty = difficulty == null ? "" : difficulty.name().toLowerCase(Locale.ROOT);
			}
			final CPlayer player = simulation.getPlayer(this.viewer.getLocalPlayerIndex());
			final GameResult.Score score = new GameResult.Score();
			score.heroScore = player.getScore(CPlayerScore.HERO_TOTAL);
			score.heroesKilled = player.getScore(CPlayerScore.HEROES_KILLED);
			score.unitScore = player.getScore(CPlayerScore.UNIT_TOTAL);
			score.unitsTrained = player.getScore(CPlayerScore.UNITS_TRAINED);
			score.unitsKilled = player.getScore(CPlayerScore.UNITS_KILLED);
			score.structuresBuilt = player.getScore(CPlayerScore.STRUCT_BUILT);
			score.structuresRazed = player.getScore(CPlayerScore.STRUCT_RAZED);
			score.resourceScore = player.getScore(CPlayerScore.RESOURCE_TOTAL);
			score.totalScore = player.getScore(CPlayerScore.TOTAL);
			score.goldMined = player.getScore(CPlayerScore.GOLD_MINED_TOTAL);
			score.lumberHarvested = player.getScore(CPlayerScore.LUMBER_TOTAL);
			ended.score = score;
		}
		catch (final RuntimeException e) {
			Log.error("Unable to read the score of the game: " + e);
		}
		describeGame(ended);
		if (this.viewer.isSoloRefused()) {
			ended.issue = MapIssue.NO_SINGLE_PLAYER;
		}
		return ended;
	}

	/**
	 * What the profile keeps of a game besides its score: the kind of game and its map, who it was played against, how
	 * much the player did and the marks of a cheat, a loaded save, watching and a kept replay. Only reads what the
	 * game already holds.
	 */
	private void describeGame(final GameResult ended) {
		try {
			final CSimulation simulation = this.viewer.simulation;
			final int local = this.viewer.getLocalPlayerIndex();
			final String map = ended.map == null ? "" : ended.map;
			final String normal = map.replace('\\', '/');
			final String file = normal.substring(normal.lastIndexOf('/') + 1);
			final boolean campaign = (ended.customCampaign != null) || this.viewer.isCampaignGame();
			if (this.viewer.isLanGame()) {
				ended.kind = GameResult.KIND_LAN;
			}
			else if (campaign) {
				ended.kind = GameResult.KIND_CAMPAIGN;
			}
			else {
				ended.kind = this.viewer.isMeleeMap() ? GameResult.KIND_MELEE : GameResult.KIND_CUSTOM;
			}
			if (ended.customCampaign != null) {
				final String folder = ended.customCampaign.replace('\\', '/');
				ended.mapKey = "custom:" + folder.substring(folder.lastIndexOf('/') + 1) + ":" + file;
			}
			else if (campaign) {
				final String lower = normal.toLowerCase(Locale.ROOT);
				final int dot = lower.lastIndexOf('.');
				ended.mapKey = (this.viewer.isReforgedCampaignMaps() ? "reforged:" : "classic:")
						+ (dot > lower.lastIndexOf('/') ? lower.substring(0, dot) : lower);
			}
			else {
				ended.mapKey = file;
			}
			ended.mapHash = GameReplays.mapHash(this.viewer.dataSource, map);
			for (int i = 0; i < simulation.getGameData().getMaxPlayers(); i++) {
				final CPlayer player = simulation.getPlayer(i);
				final boolean taken = (player.getSlotState() == CPlayerSlotState.PLAYING)
						|| (player.getSlotState() == CPlayerSlotState.LEFT);
				if ((i == local) || player.isObserver() || !taken) {
					continue;
				}
				final boolean computer = player.getController() == CMapControl.COMPUTER;
				if (!computer && (player.getController() != CMapControl.USER)) {
					continue;
				}
				final CRace race = player.getRace();
				ended.opponents.add(new GameResult.Opponent(
						computer ? GameResult.Opponent.AI : GameResult.Opponent.HUMAN,
						computer && (player.getAIDifficulty() != null)
								? GameResult.Opponent.difficultyName(player.getAIDifficulty().name())
								: "",
						race == null ? 0 : race.getId(), player.getTeam(), player.getColor()));
			}
			ended.team = simulation.getPlayer(local).getTeam();
			ended.color = simulation.getPlayer(local).getColor();
			ended.actions = simulation.getPlayerCommandLog().countActions(local);
			ended.cheat = simulation.isCheatUsed();
			ended.saveLoaded = simulation.isSaveLoaded();
			final int seed = this.viewer.getGameSeed();
			if (!this.viewer.isLanGame() && (seed != SavedGame.SEED_BEFORE_FORMAT_5)) {
				// A game keeps its seed in its saves; a network game has none, and the oldest saves do not tell it.
				ended.game = Integer.toHexString(seed);
			}
			tellChosenRace(ended, simulation.getPlayer(local), simulation.getGameData().getRaceManager());
			ended.observer = this.viewer.isObserverView() || simulation.getPlayer(local).isObserver();
			if (this.viewer.getReplaySession() instanceof ReplayRecording) {
				final String kept = ((ReplayRecording) this.viewer.getReplaySession()).keptFile();
				ended.replay = kept == null ? "" : kept;
			}
		}
		catch (final RuntimeException e) {
			Log.error("Unable to describe the game for the profile: " + e);
		}
	}

	/**
	 * The race the player chose in the lobby, 0 for a random one, when the launcher cannot tell: it knows the lobby of
	 * the custom game it started last, which is not that of a LAN game and may not be that of a loaded one.
	 */
	static void tellChosenRace(final GameResult ended, final CBasePlayer player, final CRaceManager races) {
		if (ended.saveLoaded || GameResult.KIND_LAN.equals(ended.kind)) {
			ended.chosenRace = player.isRacePrefSet(races.getRandomRacePreference()) ? 0 : ended.race;
		}
	}

	/** Whether the game that ends has a result of its own although another one follows it. */
	private boolean isLeftFor(final CGameExit exit, final GameResult result) {
		if (this.viewer.isReplayPlayback() || !exit.hasNextLevel()) {
			return false;
		}
		return exit.getSavedGame() == null ? result.leftFor(exit.getNextLevel())
				: result.leftForSave(exit.isSavedGameOfThisGame(), exit.isSavedGameLoadedByScript());
	}

	/** The race the local player played, a random one as it was drawn; 0 when unknown. */
	public int localPlayerRace() {
		try {
			final CRace race = this.viewer.simulation.getPlayer(this.viewer.getLocalPlayerIndex()).getRace();
			return race == null ? 0 : race.getId();
		}
		catch (final RuntimeException e) {
			return 0;
		}
	}

	private void endSession() {
		SessionResources.end(this.sessionResources);
	}

	/**
	 * Drops this network game without leaving it and runs {@code startAgain} once the screens it left are disposed (a
	 * few frames on): the LAN game goes on, only this machine's copy of it starts over from the first turn.
	 */
	public void restartLan(final Runnable startAgain) {
		this.viewer.gameEnded();
		endSession();
		CGameCache.dropUnsaved();
		this.screenManager.setScreen(this.menuScreen);
		this.menuScreen.onReturnFromGame(false, true);
		runAfterFrames(startAgain, RESTART_FRAMES);
	}

	private static void runAfterFrames(final Runnable action, final int frames) {
		Gdx.app.postRunnable(() -> {
			if (frames <= 1) {
				action.run();
			}
			else {
				runAfterFrames(action, frames - 1);
			}
		});
	}

	@Override
	public void resize(final int width, final int height) {
//		super.resize(width, height);

		this.uiViewport.update(width, height);
		this.uiViewport.centerOnDesign(this.uiCamera);

		this.meleeUI.resize(width, height);
		updateUIScene();

	}

	@Override
	public boolean keyDown(final int keycode) {
		// what a key does is decided from the game as it stands: no step runs meanwhile
		final boolean[] handled = new boolean[1];
		this.viewer.whileSimulationHeld(() -> handled[0] = keyDownHeld(keycode));
		return handled[0];
	}

	private boolean keyDownHeld(final int keycode) {
		if (keycode == Input.Keys.BACK) {
			// One Back press can arrive twice (Android 16 with the Samsung keyboard sends it again to the game view), and the
			// second would close the game menu the first opened.
			final long now = TimeUtils.millis();
			if ((now - this.lastBackMillis) < BACK_DEBOUNCE_MILLIS) {
				return true;
			}
			this.lastBackMillis = now;
		}
		if ((keycode == Input.Keys.B) && Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT)
				&& !this.baseMeleeUI.isTyping()) {
			PointerHolder.hold(!PointerHolder.held());
		}
		if (keycode == Input.Keys.ENTER) {
			if (Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT) || Gdx.input.isKeyPressed(Input.Keys.ALT_RIGHT)) {
				this.baseMeleeUI.keyTaken(keycode);
				WarsmashUtils.toggleFullScreen();
				return true;
			}
		}
		if (((keycode == Input.Keys.ESCAPE) || ((keycode == Input.Keys.BACK) && !this.baseMeleeUI.isBackTaken()))
				&& this.viewer.skipModelCinematic()) {
			return true;
		}
		this.meleeUI.keyDown(keycode);
		return true;
	}

	/** Window pixel (from the top left) of the middle of a command card button; false when it is not shown. */
	public boolean commandCardScreenPoint(final int column, final int row, final int[] out) {
		return this.baseMeleeUI != null && this.baseMeleeUI.commandCardScreenPoint(column, row, out);
	}

	/** Test input: the middle of a part of the Hero Arena console in window pixels, y down; false when not shown. */
	public boolean arenaPartScreenPoint(final String part, final int index, final float[] out) {
		return this.baseMeleeUI != null && this.baseMeleeUI.arenaPartScreenPoint(part, index, out);
	}

	/** Back from a platform that delivers it as an action rather than a key: the same as the Back key. */
	public void backPressed() {
		keyDown(Input.Keys.BACK);
		keyUp(Input.Keys.BACK);
		if (this.baseMeleeUI != null) {
			this.baseMeleeUI.expectNoLetter();
		}
	}

	@Override
	public boolean keyUp(final int keycode) {
		this.viewer.whileSimulationHeld(() -> this.meleeUI.keyUp(keycode));
		return true;
	}

	@Override
	public boolean keyTyped(final char character) {
		if (this.baseMeleeUI == null) {
			return false;
		}
		final boolean[] handled = new boolean[1];
		this.viewer.whileSimulationHeld(() -> handled[0] = this.baseMeleeUI.keyTyped(character));
		return handled[0];
	}

	@Override
	public boolean touchDown(final int screenX, final int screenY, final int pointer, final int button) {
		final float worldScreenY = this.viewer.canvas.getHeight() - screenY;
		// a click is decided from the game as it stands (what is under it, what may be targeted)
		this.viewer.whileSimulationHeld(() -> {
			runDeferredMove();
			this.meleeUI.touchDown(screenX, screenY, worldScreenY, button);
		});
		return false;
	}

	@Override
	public boolean touchUp(final int screenX, final int screenY, final int pointer, final int button) {
		final float worldScreenY = this.viewer.canvas.getHeight() - screenY;
		this.viewer.whileSimulationHeld(() -> {
			runDeferredMove();
			this.meleeUI.touchUp(screenX, screenY, worldScreenY, button);
		});
		return false;
	}

	@Override
	public boolean touchDragged(final int screenX, final int screenY, final int pointer) {
		deferMove(screenX, screenY, pointer);
		this.viewer.tryWhileSimulationHeld(this::runDeferredMove);
		return false;
	}

	@Override
	public boolean mouseMoved(final int screenX, final int screenY) {
		deferMove(screenX, screenY, -1);
		this.viewer.tryWhileSimulationHeld(this::runDeferredMove);
		return false;
	}

	private void deferMove(final int screenX, final int screenY, final int dragPointer) {
		if (this.moveDeferred && (this.deferredDragPointer != dragPointer)) {
			// a move of another kind (a drag after a hover) is not merged into this one
			runDeferredMoveNow();
		}
		this.moveDeferred = true;
		this.deferredMoveX = screenX;
		this.deferredMoveY = screenY;
		this.deferredDragPointer = dragPointer;
	}

	private void runDeferredMoveNow() {
		this.viewer.whileSimulationHeld(this::runDeferredMove);
	}

	/** The newest pointer move not yet handled; the caller holds the simulation. */
	private void runDeferredMove() {
		if (!this.moveDeferred) {
			return;
		}
		this.moveDeferred = false;
		final int screenX = this.deferredMoveX;
		final int screenY = this.deferredMoveY;
		final float worldScreenY = this.viewer.canvas.getHeight() - screenY;
		if (this.deferredDragPointer >= 0) {
			this.meleeUI.touchDragged(screenX, screenY, worldScreenY, this.deferredDragPointer);
		}
		else {
			this.meleeUI.mouseMoved(screenX, screenY, worldScreenY);
		}
	}

	@Override
	public boolean scrolled(final float amountX, final float amountY) {
		this.viewer.whileSimulationHeld(() -> this.meleeUI.scrolled(amountX, amountY));
		return false;
	}

	@Override
	public boolean touchCancelled(final int screenX, final int screenY, final int pointer, final int button) {
		return false;
	}

	@Override
	public boolean isOverSlider(final int screenX, final int screenY) {
		return this.meleeUI.isOverSlider(screenX, screenY);
	}

	@Override
	public TouchTarget touchTarget() {
		return this.touchTarget;
	}

	/** What the touch adapter asks of the game; the holds are {@link HeldTouchTarget}'s. */
	private final class GameTouchTarget implements TouchTarget {
		@Override
		public boolean isOverClickableUi(final int screenX, final int screenY) {
			return WarsmashGdxMapScreen.this.meleeUI.isOverClickableUi(screenX, screenY);
		}

		@Override
		public PointKind pointKindAt(final int screenX, final int screenY) {
			return WarsmashGdxMapScreen.this.meleeUI.pointKindAt(screenX, screenY);
		}

		@Override
		public boolean hasOrderableSelection() {
			return WarsmashGdxMapScreen.this.meleeUI.hasOrderableSelection();
		}

		@Override
		public int selectionRoles() {
			return WarsmashGdxMapScreen.this.meleeUI.selectionRoles();
		}

		@Override
		public boolean isOwnOrderTargetAt(final int screenX, final int screenY) {
			return WarsmashGdxMapScreen.this.meleeUI.isOwnOrderTargetAt(screenX, screenY);
		}

		@Override
		public Object followTargetAt(final int screenX, final int screenY) {
			return WarsmashGdxMapScreen.this.meleeUI.followTargetAt(screenX, screenY);
		}

		@Override
		public boolean isWayGateAt(final int screenX, final int screenY) {
			return WarsmashGdxMapScreen.this.meleeUI.isWayGateAt(screenX, screenY);
		}

		@Override
		public boolean touchScrollBounds(final float[] out) {
			return WarsmashGdxMapScreen.this.meleeUI.touchScrollBounds(out);
		}

		@Override
		public void touchScroll(final float right, final float up) {
			WarsmashGdxMapScreen.this.meleeUI.touchScroll(right, up);
		}

		@Override
		public void touchStick(final float right, final float up, final boolean held) {
			WarsmashGdxMapScreen.this.meleeUI.touchStick(right, up, held);
		}

		@Override
		public boolean touchRing(final float[] out) {
			return WarsmashGdxMapScreen.this.meleeUI.touchRing(out);
		}

		@Override
		public boolean touchMinimapBox(final float[] out) {
			return WarsmashGdxMapScreen.this.meleeUI.touchMinimapBox(out);
		}

		@Override
		public boolean touchCameraAwayFromHero() {
			return WarsmashGdxMapScreen.this.meleeUI.touchCameraAwayFromHero();
		}

		@Override
		public void touchCenterOnHero() {
			WarsmashGdxMapScreen.this.meleeUI.touchCenterOnHero();
		}

		@Override
		public int touchArenaSlotAt(final int screenX, final int screenY) {
			return WarsmashGdxMapScreen.this.meleeUI.touchArenaSlotAt(screenX, screenY);
		}

		@Override
		public void touchShown(final float screenX, final float screenY, final float radius) {
			WarsmashGdxMapScreen.this.meleeUI.touchShown(screenX, screenY, radius);
		}

		@Override
		public void touchArenaHold(final int slot) {
			WarsmashGdxMapScreen.this.meleeUI.touchArenaHold(slot);
		}

		@Override
		public void touchArenaTap(final int slot) {
			WarsmashGdxMapScreen.this.meleeUI.touchArenaTap(slot);
		}

		@Override
		public boolean touchArenaHud(final PointerEvent.Action action, final int pointerId, final float screenX,
				final float screenY, final long timeMillis) {
			return WarsmashGdxMapScreen.this.meleeUI.touchArenaHud(action, pointerId, screenX, screenY, timeMillis);
		}

		@Override
		public boolean touchItemPickup(final PointerEvent.Action action, final int pointerId, final float screenX,
				final float screenY) {
			return WarsmashGdxMapScreen.this.meleeUI.touchItemPickup(action, pointerId, screenX, screenY);
		}

		@Override
		public boolean touchClearSelection() {
			return WarsmashGdxMapScreen.this.meleeUI.touchClearSelection();
		}

		@Override
		public boolean touchSelectArenaHero() {
			return WarsmashGdxMapScreen.this.meleeUI.touchSelectArenaHero();
		}

		@Override
		public boolean isOverInventorySlot(final int screenX, final int screenY) {
			return WarsmashGdxMapScreen.this.meleeUI.isOverInventorySlot(screenX, screenY);
		}

		@Override
		public boolean isOverAutocastButton(final int screenX, final int screenY) {
			return WarsmashGdxMapScreen.this.meleeUI.isOverAutocastButton(screenX, screenY);
		}

		@Override
		public boolean isOverAmountField(final int screenX, final int screenY) {
			return WarsmashGdxMapScreen.this.meleeUI.isOverAmountField(screenX, screenY);
		}

		@Override
		public int inventorySlotAt(final int screenX, final int screenY) {
			return WarsmashGdxMapScreen.this.meleeUI.inventorySlotAt(screenX, screenY);
		}

		@Override
		public boolean isCarryingItem() {
			return WarsmashGdxMapScreen.this.meleeUI.isCarryingItem();
		}

		@Override
		public void cancelCarriedItem() {
			WarsmashGdxMapScreen.this.meleeUI.cancelCarriedItem();
		}

		@Override
		public boolean isOverInterface(final int screenX, final int screenY) {
			return WarsmashGdxMapScreen.this.meleeUI.isOverInterface(screenX, screenY);
		}

		@Override
		public Object touchedButtonAt(final int screenX, final int screenY) {
			return WarsmashGdxMapScreen.this.meleeUI.touchedButtonAt(screenX, screenY);
		}

		@Override
		public boolean hasActiveCommand() {
			return WarsmashGdxMapScreen.this.meleeUI.hasActiveCommand();
		}

		@Override
		public boolean screenToWorld(final int screenX, final int screenY, final float[] out) {
			return WarsmashGdxMapScreen.this.meleeUI.screenToWorld(screenX, screenY, out);
		}

		@Override
		public void worldToScreen(final float[] world, final float[] out) {
			WarsmashGdxMapScreen.this.meleeUI.worldToScreen(world, out);
		}

		@Override
		public boolean isPlacingBuilding() {
			return WarsmashGdxMapScreen.this.meleeUI.isPlacingBuilding();
		}

		@Override
		public void cancelPointerDrag() {
			WarsmashGdxMapScreen.this.meleeUI.cancelPointerDrag();
		}

		@Override
		public void endTouchHover() {
			WarsmashGdxMapScreen.this.meleeUI.endTouchHover();
		}

		@Override
		public boolean skipCinematic() {
			return WarsmashGdxMapScreen.this.viewer.skipModelCinematic()
					|| WarsmashGdxMapScreen.this.meleeUI.skipCinematic();
		}

		@Override
		public int touchOverlaySlotAt(final int screenX, final int screenY) {
			return WarsmashGdxMapScreen.this.meleeUI.touchOverlaySlotAt(screenX, screenY);
		}

		@Override
		public void selectControlGroupSlot(final int slot) {
			WarsmashGdxMapScreen.this.meleeUI.selectControlGroupSlot(slot);
		}

		@Override
		public void assignControlGroupSlot(final int slot, final boolean add) {
			WarsmashGdxMapScreen.this.meleeUI.assignControlGroupSlot(slot, add);
		}

		@Override
		public void dragControlGroupSlot(final int slot, final int screenX, final int screenY, final boolean drop) {
			WarsmashGdxMapScreen.this.meleeUI.dragControlGroupSlot(slot, screenX, screenY, drop);
		}
	}

	private static class Message {
		private final float time;
		private final String text;

		public Message(final float time, final String text) {
			this.time = time;
			this.text = text;
		}
	}

	private class LibGDXContentLayerModelInstance extends ModelInstance {
		private int layer;


		public LibGDXContentLayerModelInstance(final Model model) {
			super(model);
		}

		@Override
		public void updateAnimations(final float dt) {

		}

		@Override
		public void clearEmittedObjects() {

		}

		@Override
		protected void updateLights(final Scene scene2) {

		}

		@Override
		public void renderOpaque(final Matrix4 mvp) {

		}

		@Override
		public void renderTranslucent() {
			renderLibGDXContent(this.layer);
		}

		@Override
		public void load() {
		}

		@Override
		protected RenderBatch getBatch(final TextureMapper textureMapper2) {
			throw new UnsupportedOperationException("NOT API");
		}

		@Override
		public void setReplaceableTexture(final int replaceableTextureId, final String replaceableTextureFile) {

		}

		@Override
		public boolean isBatched() {
			return super.isBatched();
		}

		@Override
		protected void removeLights(final Scene scene2) {
			// TODO Auto-generated method stub

		}

		@Override
		public void setReplaceableTextureHD(final int replaceableTextureId, final String replaceableTextureFile) {
			// TODO Auto-generated method stub

		}

	}

	private class LibGDXContentLayerModel extends Model {

		public LibGDXContentLayerModel(final ModelHandler handler, final ModelViewer viewer, final String extension,
				final PathSolver pathSolver, final String fetchUrl) {
			super(handler, viewer, extension, pathSolver, fetchUrl);
			this.ok = true;
		}

		@Override
		protected ModelInstance createInstance(final int type) {
			return new LibGDXContentLayerModelInstance(this);
		}

		@Override
		protected void lateLoad() {
		}

		@Override
		protected void load(final InputStream src, final Object options) {
		}

		@Override
		protected void error(final Exception e) {
		}

	}

	@Override
	public void pause() {
		if (this.viewer != null) {
			this.viewer.scriptUiState.setClientActive(false);
		}
		if (this.baseMeleeUI != null) {
			this.viewer.whileSimulationHeld(this.baseMeleeUI::releaseKeys);
		}
		// A single player game waits while the app is away from the screen; a network game cannot stop for one
		// player. The desktop backend calls this whenever the window loses focus, and a game there keeps running.
		if ((Gdx.app.getType() == ApplicationType.Android) && !this.viewer.isNetworkGame()) {
			this.viewer.setGamePaused(War3MapViewer.PauseSource.BACKGROUND, true);
			// a step the simulation thread is in ends before the app goes away (a lost context saves the game)
			this.viewer.parkSimulation(BACKGROUND_PARK_MILLIS);
			PathingProfile.flush();
			JassProfiler.dump();
			Gdx.app.log("Warsmash", "Game paused in the background at step " + gameStep());
		}
		if ((Gdx.app.getType() == ApplicationType.Android) && (this.viewer != null)
				&& !this.screenManager.isDeviceAsleep()) {
			// The system takes the apps that hold the most memory first; the textures are read again when the app
			// comes back, the ones last drawn first.
			final long freed = this.viewer.evictAllTextures();
			Gdx.app.log("Warsmash", "Textures let go in the background: " + (freed >> 20) + " MB");
		}
	}

	@Override
	public void resume() {
		if (this.viewer != null) {
			this.viewer.scriptUiState.setClientActive(true);
		}
		if ((this.viewer != null) && (Gdx.app.getType() == ApplicationType.Android)) {
			this.resumedNanos = System.nanoTime();
			final int restored = this.viewer.restoreTexturesUsedWithin(RESUME_RESTORE_FRAMES, RESUME_RESTORE_NANOS);
			this.waitingForTextures = this.viewer.isRestoringTextures();
			this.texturesToWaitFor = this.viewer.restoringTextureCount();
			Gdx.app.log("Warsmash", "Textures read again on resume: " + restored + ", "
					+ this.viewer.restoringTextureCount() + " still on their way");
		}
		if ((this.viewer != null) && this.viewer.isGamePaused(War3MapViewer.PauseSource.BACKGROUND)) {
			// the pause holds the steps until the textures are back; a parked thread would hold the frames too
			this.viewer.unparkSimulation();
			if (!this.waitingForTextures) {
				endBackgroundPause();
			}
		}
	}

	private void endBackgroundPause() {
		if (this.viewer.isGamePaused(War3MapViewer.PauseSource.BACKGROUND)) {
			this.viewer.setGamePaused(War3MapViewer.PauseSource.BACKGROUND, false);
			Gdx.app.log("Warsmash", "Game resumed at step " + gameStep() + ", "
					+ ((System.nanoTime() - this.resumedNanos) / 1_000_000L) + " ms after the return");
		}
	}

	/**
	 * A frame of the wait after the app's return: uploads what the helpers have read of the textures the view needs.
	 *
	 * @return whether they are all back, the wait over and a single player game going on again
	 */
	private boolean texturesBackAfterResume() {
		final long end = System.nanoTime() + RESUME_UPLOAD_SLICE_NANOS;
		while (this.viewer.hasDeferredTextures() && (System.nanoTime() < end) && this.viewer.finishReadyDeferredTexture()) {
		}
		final long waited = System.nanoTime() - this.resumedNanos;
		if (this.viewer.isRestoringTextures()) {
			if (waited < RESUME_WAIT_LIMIT_NANOS) {
				return false;
			}
			Log.warn("Textures still not back " + (waited / 1_000_000L) + " ms after the return: "
					+ this.viewer.restoringTextureCount());
		}
		this.waitingForTextures = false;
		this.viewer.endRestoringTextures();
		Gdx.app.log("Warsmash", "Textures back on resume after " + (waited / 1_000_000L) + " ms");
		endBackgroundPause();
		return true;
	}

	/** The wait's frame: the game's state goes on as when it is drawn (a network game's steps), its picture does not. */
	private void renderWaitingForTextures() {
		this.viewer.update();
		WarsmashGdxGame.leaveViewerState(this.viewer.webGL);
		Gdx.gl30.glClearColor(0, 0, 0, 1);
		Gdx.gl30.glClear(GL30.GL_COLOR_BUFFER_BIT | GL30.GL_DEPTH_BUFFER_BIT);
		final GameUI gameUI = this.viewer.getGameUI();
		if (gameUI == null) {
			return;
		}
		this.uiViewport.apply();
		if (this.resumingFont == null) {
			this.resumingFont = gameUI.generateFontPixels(Math.round(this.uiViewport.getWorldHeight() / 24));
		}
		final int back = this.texturesToWaitFor - this.viewer.restoringTextureCount();
		final String text = gameUI.smashString("SMASH_RESUMING", "Resuming...") + " "
				+ ((100 * Math.max(0, back)) / Math.max(1, this.texturesToWaitFor)) + " %";
		this.glyphLayout.setText(this.resumingFont, text);
		Gdx.gl30.glActiveTexture(GL30.GL_TEXTURE0);
		this.batch.setColor(1, 1, 1, 1);
		this.batch.setProjectionMatrix(this.uiCamera.combined);
		this.batch.begin();
		this.resumingFont.draw(this.batch, this.glyphLayout, this.uiCamera.position.x - (this.glyphLayout.width / 2),
				this.uiCamera.position.y + (this.glyphLayout.height / 2));
		this.batch.end();
	}

	/** Gives back the memory of the textures, sounds and models not used for a while; the system asked for memory. */
	public void trimTextures() {
		if (this.viewer != null) {
			final long freed = this.viewer.evictTexturesUnusedFor(TRIM_IDLE_FRAMES);
			Gdx.app.log("Warsmash", "Textures let go on a memory warning: " + (freed >> 20) + " MB");
			this.viewer.releaseUnused(TRIM_IDLE_MILLIS);
		}
	}

	private int gameStep() {
		return this.viewer.simulation == null ? 0 : this.viewer.simulation.getGameTurnTick();
	}

	/**
	 * Saves the running game when the GL context was lost, so that it goes on from the save once the screens are
	 * made again.
	 *
	 * @return false for a network game, a game that is over (its score screen) or one that could not be saved
	 */
	public boolean saveAfterContextLoss(final FileHandle file) {
		if (this.disposed || (this.viewer.simulation == null) || this.viewer.isNetworkGame()
				|| this.viewer.isWorldHidden()) {
			return false;
		}
		try {
			final boolean[] saved = new boolean[1];
			// The save is preceded by the events still waiting, which make and end effects and marks on the ground.
			GraphicsContext.withLost(this.viewer.gl,
					() -> this.viewer.whileSimulationHeldCaughtUp(() -> saved[0] = SavedGame.save(this.viewer, file)));
			return saved[0];
		}
		catch (final RuntimeException e) {
			Log.error(e);
			return false;
		}
	}

	@Override
	public void hide() {
		Gdx.input.setCatchKey(Input.Keys.BACK, false);
		this.meleeUI.gameClosed();
		endSession();
		// Leaving the game happens in the middle of this screen's own frame, which still has to finish.
		if (this.screenManager.isClosing()) {
			// A closing activity never runs its queued runnables, and the queue lives as long as the application
			// object, so a posted dispose would keep this finished game reachable without ever running.
			dispose();
			return;
		}
		// The Android backend keeps the runnables of a frame until the next frame's, so one that still named this
		// screen would hold the whole finished game while the next one, started by a later runnable, is read.
		final WarsmashGdxMapScreen[] left = { this };
		Gdx.app.postRunnable(() -> {
			final WarsmashGdxMapScreen screen = left[0];
			left[0] = null;
			screen.dispose();
		});
	}
}
