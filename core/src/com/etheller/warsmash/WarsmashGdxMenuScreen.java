package com.etheller.warsmash;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.EnumSet;
import java.util.Locale;
import java.util.function.Consumer;

import com.badlogic.gdx.Application.ApplicationType;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputProcessor;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.launcher.MapIssue;
import com.etheller.warsmash.launcher.GameResult;
import com.etheller.warsmash.input.touch.SliderHost;
import com.etheller.warsmash.input.touch.VirtualCursor;
import com.etheller.warsmash.datasources.BorrowedDataSource;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.GraphicsSettings;
import com.etheller.warsmash.networking.uberserver.GamingNetworkConnectionImpl;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.jass.Jass2.RootFrameListener;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.SessionResources;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.util.WarsmashUtils;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.CanvasProvider;
import com.etheller.warsmash.viewer5.FogSettings;
import com.etheller.warsmash.viewer5.FogStyle;
import com.etheller.warsmash.viewer5.Model;
import com.etheller.warsmash.viewer5.ModelInstance;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.PathSolver;
import com.etheller.warsmash.viewer5.RenderBatch;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.SolvedPath;
import com.etheller.warsmash.viewer5.TextureMapper;
import com.etheller.warsmash.viewer5.gl.ShaderFailure;
import com.etheller.warsmash.viewer5.handlers.ModelHandler;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxHandler;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxViewer;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.mdx.SequenceLoopMode;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.ModelCinematic;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.HudViewport;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.MenuUI;

public class WarsmashGdxMenuScreen implements InputProcessor, Screen, SingleModelScreen, SliderHost {
	private static final String MAPS_DOWNLOAD_DEFAULT = "Maps/Download";
	private static final boolean ENABLE_AUDIO = true;
	private static final PathSolver DIRECT_PATHS = (src, solverParams) -> new SolvedPath(src,
			src.substring(src.lastIndexOf('.')));
	private DataSource codebase;
	/** Game data the caller opened and closes; the menu and its maps read it instead of opening their own. */
	private DataSource gameData;
	/** The menu's own textures and sounds; a map on top of it keeps its own. */
	private SessionResources.Scope ownResources;
	private MdxViewer viewer;
	private MdxModel model;
	private CameraManager cameraManager;
	private final Rectangle tempRect = new Rectangle();

	// libGDX stuff
	private OrthographicCamera uiCamera;
	private SpriteBatch batch;
	private HudViewport uiViewport;
	private GlyphLayout glyphLayout;

	private final DataTable warsmashIni;
	private Scene uiScene;
	private MenuUI menuUI;
	private boolean onScreen;
	private final WarsmashGdxMultiScreenGame game;
	private boolean hasPlayedStandHack = false;
	private boolean loaded = false;
	private EnumSet<SecondaryTag> tags = SequenceUtils.EMPTY;
	/** Measured desktop times in ms: data sources, viewer, menu UI, then the {@link MenuUI#MAIN_PHASES} menu parts. */
	private static final float[] STARTUP_STEP_WEIGHTS = { 460, 100, 20, 630, 320, 520, 610 };
	/** The step that loads the skins and frame definitions, after which a loading screen can be built. */
	private static final int FIRST_MENU_STEP = 3;
	private StartupLoadingView startupView;
	private int startupStep;
	private boolean startupFrameShown;
	private Consumer<MenuUI> pendingStart;
	private boolean waitForTap;
	private boolean reforgedLoadingScreens;
	private int reforgedPortrait;
	private GameEndListener gameEndListener;
	private boolean startupFailed;
	private String startupMap;
	private String startupSlots;
	private FileHandle startupSave;
	private String startupProfile;
	private String campaignEdition;
	private String launcherPreferences;
	private boolean launcherMode;
	private boolean endsAtCampaignVictory;
	/** The model cinematic of a campaign mission that is no map, while it plays in place of the menu; else null. */
	private volatile ModelCinematic missionCinematic;
	private String missionPath;
	private int missionCampaign;
	private String missionName;
	private String missionDifficulty;
	private float missionSeconds;
	/** The menu shows the startup map's own loading screen while the rest of it is built. */
	private boolean previewing;
	private boolean previewTried;
	private int vao;
	/** The GL the vertex array was made with, which leaves deletes alone once its context is lost. */
	private GL30 vaoGl;

	/**
	 * Told instead of the menu coming back when a game ends, by a launcher that shows its own menu (the menu is still
	 * used when the game goes on to another map).
	 */
	public interface GameEndListener {
		/**
		 * @param result how the game ended (victory, defeat, tie or quit; error when the map could not be started),
		 *               the map played last, why a saved game could not be loaded, the race the local player played
		 *               and the score; where it was started from, the profile and the time it ended are left to the
		 *               launcher
		 */
		void gameEnded(GameResult result);

		/**
		 * A game is over for the player, but the engine goes on with another one by itself: told before that one starts,
		 * with a result as {@link #gameEnded} gives it.
		 */
		default void gameLeft(GameResult result) {
		}

		/** The menu could not be built, as when the GPU driver rejects a shader; the result is an error. */
		default void startupFailed(final Throwable error, final GameResult result) {
			gameEnded(result);
		}
	}

	public WarsmashGdxMenuScreen(final DataTable warsmashIni, final WarsmashGdxMultiScreenGame game) {
		this.warsmashIni = warsmashIni;
		this.game = game;
	}

	@Override
	public void show() {
		this.onScreen = true;
		if (!this.loaded) {
			if (this.startupView == null) {
				this.startupView = new StartupLoadingView();
			}
			return;
		}
		Gdx.input.setInputProcessor(this);
		if (!this.menuUI.isReturnUnfinished()) {
			this.menuUI.show();
		}
	}

	/**
	 * Building the menu takes seconds, so it runs one step per frame with the loading view drawn in between.
	 */
	private void renderStartup() {
		if (this.startupFailed) {
			return;
		}
		if (this.startupStep < STARTUP_STEP_WEIGHTS.length) {
			if (this.startupFrameShown) {
				final long started = System.currentTimeMillis();
				try {
					runStartupStep(this.startupStep);
				}
				catch (final ShaderFailure e) {
					if (this.gameEndListener == null) {
						throw e;
					}
					// A launcher waiting for the game tells the player why, rather than the program closing.
					this.startupFailed = true;
					final GameResult failed = new GameResult();
					failed.result = "error";
					failed.map = this.startupMap;
					final String message = e.getMessage();
					final int firstLineEnd = message.indexOf('\n');
					failed.reason = firstLineEnd < 0 ? message : message.substring(0, firstLineEnd);
					this.gameEndListener.startupFailed(e, failed);
					return;
				}
				Log.warn("Startup step " + this.startupStep + ": " + (System.currentTimeMillis() - started)
						+ " ms");
				this.startupStep++;
			}
			this.startupFrameShown = true;
		}
		if (this.startupStep >= STARTUP_STEP_WEIGHTS.length) {
			this.startupView.dispose();
			this.startupView = null;
			this.previewing = false;
			this.loaded = true;
			show();
			if (this.pendingStart != null) {
				final Consumer<MenuUI> start = this.pendingStart;
				this.pendingStart = null;
				start.accept(this.menuUI);
			}
			return;
		}
		float done = 0;
		float total = 0;
		for (int i = 0; i < STARTUP_STEP_WEIGHTS.length; i++) {
			total += STARTUP_STEP_WEIGHTS[i];
			if (i < this.startupStep) {
				done += STARTUP_STEP_WEIGHTS[i];
			}
		}
		if (!this.previewTried && (this.startupMap != null) && (this.startupStep > FIRST_MENU_STEP)) {
			this.previewTried = true;
			this.menuUI.setStartupSave(this.startupSave);
			this.startupSave = null;
			this.previewing = this.menuUI.previewLoadingScreen(this.startupMap, this.startupSlots);
			if (!this.previewing) {
				this.menuUI.loadDeferredMenuModels();
			}
			if (this.previewing) {
				resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
			}
		}
		if (this.previewing) {
			this.menuUI.setPreviewProgress(done / total);
			renderPreview();
			return;
		}
		this.startupView.render(done / total, this.startupMap == null);
	}

	/** The loading screen frame the menu has so far, drawn as the built menu draws its frames. */
	private void renderPreview() {
		WarsmashGdxGame.enterViewerState();
		this.viewer.updateAndRender();
		WarsmashGdxGame.leaveViewerState(this.viewer.webGL);
		Gdx.gl30.glActiveTexture(GL30.GL_TEXTURE0);
	}

	private void runStartupStep(final int step) {
		switch (step) {
		case 0:
			openDataSources();
			break;
		case 1:
			createViewer();
			break;
		case 2:
			createMenuUI();
			break;
		default:
			this.menuUI.mainPhase(step - 3);
			if (step == (STARTUP_STEP_WEIGHTS.length - 1)) {
				updateUIScene();
				resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
			}
			break;
		}
	}

	private void openDataSources() {
		final ByteBuffer tempByteBuffer = ByteBuffer.allocateDirect(4);
		tempByteBuffer.order(ByteOrder.LITTLE_ENDIAN);
		final IntBuffer temp = tempByteBuffer.asIntBuffer();
//
		this.vaoGl = Gdx.gl30;
		this.vaoGl.glGenVertexArrays(1, temp);
		this.vao = temp.get(0);
		WarsmashGdxGame.VAO = this.vao;

		Gdx.gl30.glBindVertexArray(WarsmashGdxGame.VAO);

		final String renderer = Gdx.gl.glGetString(GL20.GL_RENDERER);
		Log.warn("Renderer: " + renderer);

		this.ownResources = SessionResources.begin();
		this.codebase = this.gameData != null ? new BorrowedDataSource(this.gameData)
				: WarsmashGdxMapScreen.parseDataSources(this.warsmashIni);
		if (this.startupMap == null) {
			this.startupView.loadGameTextures(this.codebase, this.reforgedLoadingScreens);
		}
	}

	private void createViewer() {
		this.viewer = new MdxViewer(this.codebase, this.game);

		this.viewer.addHandler(new MdxHandler());
		this.viewer.enableAudio();

		this.scene = this.viewer.addSimpleScene();
		this.scene.enableAudio();

		this.uiScene = this.viewer.addSimpleScene();
		this.uiScene.alpha = true;
		if (ENABLE_AUDIO) {
			this.uiScene.enableAudio();
		}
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
		this.uiViewport.update(width, height);

		this.uiCamera.position.set(getMinWorldWidth() / 2, getMinWorldHeight() / 2, 0);
		this.uiCamera.update();

		this.batch = new SpriteBatch();

//		this.consoleUITexture = new Texture(new DataSourceFileHandle(this.viewer.dataSource, "AlphaUi.png"));

		this.cameraManager = new CameraManager();
		this.cameraManager.setupCamera(this.scene);

//		this.mainInstance = (MdxComplexInstance) this.mainModel.addInstance(0);

//		acolytesHarvestingSceneJoke2(scene);

//		singleModelScene(scene, "Buildings\\Undead\\Necropolis\\Necropolis.mdx", "birth");
//		singleModelScene(scene, "Units\\Orc\\KotoBeast\\KotoBeast.mdx", "spell slam");

		Log.info("Loaded");
		Gdx.gl30.glClearColor(0.0f, 0.0f, 0.0f, 1);
	}

	private void createMenuUI() {
		String server;
		String mapDownloadDir;
		final Element gamingNetworkSettings = this.warsmashIni.get("GamingNetwork");
		if (gamingNetworkSettings != null) {
			server = gamingNetworkSettings.getField("Server");
			mapDownloadDir = gamingNetworkSettings.getField("MapDownloadDir");
			if (mapDownloadDir.isEmpty()) {
				mapDownloadDir = MAPS_DOWNLOAD_DEFAULT;
			}
		}
		else {
			server = "localhost";
			mapDownloadDir = MAPS_DOWNLOAD_DEFAULT;
		}
		this.menuUI = new MenuUI(this.viewer.dataSource, this.uiViewport, this.uiScene, this.viewer, this.game,
				this, this.warsmashIni, new RootFrameListener() {
					@Override
					public void onCreate(final GameUI rootFrame) {
//						WarsmashGdxMapGame.this.viewer.setGameUI(rootFrame);
					}
				}, new GamingNetworkConnectionImpl(server), mapDownloadDir);
		this.menuUI.setWaitForTap(this.waitForTap);
		this.menuUI.setLauncherMode(this.launcherMode);
		this.menuUI.setDeferMenuModels(this.startupMap != null);
		// The maps read the data the menu has open; the menu closes it, a finished map's close leaves it.
		this.menuUI.setGameData(new BorrowedDataSource(this.codebase));
		this.menuUI.setStartupProfile(this.startupProfile);
		this.menuUI.setCampaignEdition(this.campaignEdition);
		if (this.launcherPreferences != null) {
			this.menuUI.setLauncherPreferences(this.launcherPreferences);
		}
		this.menuUI.setMapLoadFailureListener(this::mapLoadFailed);
		this.menuUI.setReforgedLoadingScreens(this.reforgedLoadingScreens);
		this.menuUI.setReforgedPortrait(this.reforgedPortrait);
		final ModelInstance libgdxContentInstance = new LibGDXContentLayerModel(null, this.viewer, "",
				PathSolver.DEFAULT, "").addInstance();
		libgdxContentInstance.setLocation(0f, 0f, 0.5f);
		libgdxContentInstance.setScene(this.uiScene);
	}

	private float getMinWorldWidth() {
		if (this.uiViewport instanceof ExtendViewport) {
			return ((ExtendViewport) this.uiViewport).getMinWorldWidth();
		}
		return this.uiViewport.getWorldWidth();
	}

	private float getMinWorldHeight() {
		if (this.uiViewport instanceof ExtendViewport) {
			return ((ExtendViewport) this.uiViewport).getMinWorldHeight();
		}
		return this.uiViewport.getWorldHeight();
	}

	private void updateUIScene() {
		this.tempRect.x = this.uiViewport.getScreenX();
		this.tempRect.y = this.uiViewport.getScreenY();
		this.tempRect.width = this.uiViewport.getScreenWidth();
		this.tempRect.height = this.uiViewport.getScreenHeight();
		this.uiScene.camera.viewport(this.tempRect);
		final float worldWidth = this.uiViewport.getWorldWidth();
		final float worldHeight = this.uiViewport.getWorldHeight();
		final float xScale = worldWidth / getMinWorldWidth();
		final float yScale = worldHeight / getMinWorldHeight();
		final float uiSceneWidth = 0.8f * xScale;
		final float uiSceneHeight = 0.6f * yScale;
		final float uiSceneX = (0.8f - uiSceneWidth) / 2;
		final float uiSceneY = (0.6f - uiSceneHeight) / 2;
		this.uiScene.camera.ortho(uiSceneX, uiSceneWidth + uiSceneX, uiSceneY, uiSceneHeight + uiSceneY, -1024f, 1024);
	}

	private void singleModelScene(final Scene scene, final String path, final String animName) {
		final MdxModel model2 = War3MapViewer.loadModelMdx(this.viewer.dataSource, this.viewer, path, new PathSolver() {
			@Override
			public SolvedPath solve(final String src, final Object solverParams) {
				return new SolvedPath(src, src.substring(src.lastIndexOf('.')));
			}
		}, null);

		final MdxComplexInstance instance3 = (MdxComplexInstance) model2.addInstance(0);

		instance3.setScene(scene);

		int animIndex = 0;
		for (final Sequence s : model2.getSequences()) {
			if (s.getName().toLowerCase(Locale.ROOT).startsWith(animName)) {
				animIndex = model2.getSequences().indexOf(s);
				break;
			}
		}
		instance3.setSequence(animIndex);

		instance3.setSequenceLoopMode(SequenceLoopMode.NEVER_LOOP);
		this.mainInstance = instance3;
		this.mainModel = model2;
	}

	@Override
	public void setModel(final String path, final FogSettings fogSettings) {
		if (this.mainInstance != null) {
			this.mainInstance.detach();
		}
		if (path == null) {
			this.modelCamera = null;
			this.mainInstance = null;
			this.mainModel = null;
		}
		else {
			singleModelScene(this.scene, path, "birth");
			if (!WarsmashGdxMenuScreen.this.mainModel.cameras.isEmpty()) {
				WarsmashGdxMenuScreen.this.modelCamera = WarsmashGdxMenuScreen.this.mainModel.cameras.get(0);
			}
			else {
				WarsmashGdxMenuScreen.this.mainInstance.detach();
				WarsmashGdxMenuScreen.this.mainInstance.setLocation(0, 0, 1024);
				WarsmashGdxMenuScreen.this.mainInstance.setScene(WarsmashGdxMenuScreen.this.uiScene);
			}
			// this hack is because we only have the queued animation system in RenderWidget
			// which is stupid and back and needs to get moved to the model instance
			// itself... our model instance class is a
			// hacky replica of a model viewer tool with a bunch of irrelevant loop type
			// settings instead of what it should be
			this.hasPlayedStandHack = false;
		}
		if (fogSettings != null) {
			this.scene.fogSettings.takeSceneFog(fogSettings,
					GraphicsSettings.isReforgedMenu(this.viewer.dataSource, this.warsmashIni));
		}

	}

	@Override
	public void alternateModelToBattlenet() {
		if (this.mainInstance != null) {
			SequenceUtils.randomSequence(this.mainInstance, PrimaryTag.STAND, SequenceUtils.ALTERNATE, true);
			this.tags = SequenceUtils.ALTERNATE;
			this.hasPlayedStandHack = false;
		}
	}

	@Override
	public void unAlternateModelBackToNormal() {
		if (this.mainInstance != null) {
			SequenceUtils.randomSequence(this.mainInstance, PrimaryTag.MORPH, SequenceUtils.ALTERNATE, true);
			this.tags = SequenceUtils.EMPTY;
			this.hasPlayedStandHack = false;
		}
	}

	private void makePerfectSquare(final Scene scene, final MdxModel model2, final int n) {
		final int n2 = n * n;
		for (int i = 0; i < n2; i++) {
			final MdxComplexInstance instance3 = (MdxComplexInstance) model2.addInstance(0);
			instance3.localLocation.x = ((i % n) - (n / 2)) * 128;
			instance3.localLocation.y = ((i / n) - (n / 2)) * 128;

			instance3.setScene(scene);

			final int animIndex = i % model2.getSequences().size();
			instance3.setSequence(animIndex);

			instance3.setSequenceLoopMode(SequenceLoopMode.ALWAYS_LOOP);
		}
	}

	public static void bindDefaultVertexArray() {
		Gdx.gl30.glBindVertexArray(WarsmashGdxGame.VAO);
	}

	private final int frame = 0;
	private MdxComplexInstance mainInstance;
	private MdxModel mainModel;
	private com.etheller.warsmash.viewer5.handlers.mdx.Camera modelCamera;
	private final float[] cameraPositionTemp = new float[3];
	private final float[] cameraTargetTemp = new float[3];
	private Scene scene;

	@Override
	public void render(final float delta) {
		if (!this.loaded) {
			renderStartup();
			return;
		}
		if (this.uiViewport.isOutdated()) {
			resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
		}
		Gdx.gl30.glEnable(GL30.GL_SCISSOR_TEST);
		final float deltaTime = Gdx.graphics.getDeltaTime();
		Gdx.gl30.glBindVertexArray(WarsmashGdxGame.VAO);
		if (this.missionCinematic != null) {
			renderModelMission(deltaTime);
			return;
		}
		this.cameraManager.updateCamera();
		this.menuUI.update(deltaTime);
		if (this.menuUI.isReturnUnfinished() && !this.menuUI.isLoadingScreenShown()) {
			// Between the game that ended and the loading screen of the one that follows, the menu's frames are
			// not shown: they would flash the glue screens the player never asked for.
			drawBlack();
			return;
		}
		if ((this.mainInstance != null) && this.mainInstance.sequenceEnded
				&& (((this.mainModel.getSequences().get(this.mainInstance.sequence).getFlags() & 0x1) == 0)
						|| !this.hasPlayedStandHack)) {
			SequenceUtils.randomSequence(this.mainInstance, PrimaryTag.STAND, this.tags, true);
			this.hasPlayedStandHack = true;
		}
		this.viewer.updateAndRender();

		WarsmashGdxGame.leaveViewerState(this.viewer.webGL);

		Gdx.gl30.glActiveTexture(GL30.GL_TEXTURE0);
		GammaOverlay.render(this.batch);
	}

	private static void drawBlack() {
		Gdx.gl30.glDisable(GL30.GL_SCISSOR_TEST);
		Gdx.gl30.glClearColor(0f, 0f, 0f, 1f);
		Gdx.gl30.glClear(GL30.GL_COLOR_BUFFER_BIT);
		Gdx.gl30.glEnable(GL30.GL_SCISSOR_TEST);
	}

	@Override
	public boolean playModelMission(final String path, final int campaign, final String missionName,
			final String difficulty) {
		if (!this.loaded || (this.missionCinematic != null)) {
			return false;
		}
		final MdxModel model = ModelCinematic.load(this.viewer.dataSource, this.viewer, DIRECT_PATHS, null, path);
		if (model == null) {
			return false;
		}
		// The menu's background goes, and with it the glue interface, for the length of the cinematic.
		setModel(null, null);
		this.scene.fogSettings.style = FogStyle.NONE;
		this.menuUI.hide();
		this.uiScene.show = false;
		beginModelMission(ModelCinematic.playOnScene(this.scene, model, this.viewer.dataSource, path));
		this.missionPath = path;
		this.missionCampaign = campaign;
		this.missionName = missionName;
		this.missionDifficulty = difficulty;
		this.missionSeconds = 0;
		return true;
	}

	public boolean isPlayingModelMission() {
		return this.missionCinematic != null;
	}

	/** Skips the model cinematic of a campaign mission, which then ends as played. */
	public boolean skipModelMission() {
		if (this.missionCinematic == null) {
			return false;
		}
		this.missionCinematic.skip();
		return true;
	}

	void beginModelMission(final ModelCinematic cinematic) {
		this.missionCinematic = cinematic;
		// Back skips the cinematic; not caught, Android before 13 would close the program with the same press.
		Gdx.input.setCatchKey(Input.Keys.BACK, true);
	}

	private void renderModelMission(final float deltaTime) {
		this.missionSeconds += deltaTime;
		if (this.missionCinematic.isDone()) {
			endModelMission();
			return;
		}
		this.missionCinematic.placeWorldCamera();
		this.viewer.updateAndRender();

		WarsmashGdxGame.leaveViewerState(this.viewer.webGL);

		Gdx.gl30.glActiveTexture(GL30.GL_TEXTURE0);
	}

	/**
	 * The cinematic has played or was skipped: the mission is won. A launcher is told, as it is of a map's end; the
	 * engine's own menu comes back to its campaign screens.
	 */
	void endModelMission() {
		this.missionCinematic.dispose();
		this.missionCinematic = null;
		Gdx.input.setCatchKey(Input.Keys.BACK, false);
		recordVictory(this.missionPath, this.missionDifficulty);
		final GameEndListener listener = this.gameEndListener;
		if ((listener != null) && this.endsAtCampaignVictory) {
			final GameResult ended = new GameResult();
			ended.result = "victory";
			ended.campaign = this.missionCampaign;
			ended.map = this.missionPath;
			ended.mapName = this.missionName == null ? "" : this.missionName;
			ended.seconds = (int) this.missionSeconds;
			ended.difficulty = this.missionDifficulty == null ? "" : this.missionDifficulty;
			listener.gameEnded(ended);
			return;
		}
		this.uiScene.show = true;
		this.menuUI.show();
		this.menuUI.onReturnFromGame(false);
	}

	@Override
	public boolean isOverSlider(final int screenX, final int screenY) {
		return (this.menuUI != null) && this.menuUI.isOverSlider(screenX, screenY);
	}

	/**
	 * The end of the menu: launchers make a new one for every game in the same GL context, so its scene, batch and
	 * textures go with it, and its game data is closed.
	 */
	@Override
	public void dispose() {
		if (this.startupView != null) {
			this.startupView.dispose();
			this.startupView = null;
		}
		if (this.menuUI != null) {
			this.menuUI.dispose();
			this.menuUI = null;
		}
		if (this.viewer != null) {
			this.viewer.dispose();
			this.viewer = null;
		}
		if (this.batch != null) {
			this.batch.dispose();
			this.batch = null;
		}
		if (this.ownResources != null) {
			this.ownResources.dispose();
			this.ownResources = null;
		}
		if (this.vao != 0) {
			final IntBuffer vaos = BufferUtils.newIntBuffer(1);
			vaos.put(0, this.vao);
			this.vaoGl.glDeleteVertexArrays(1, vaos);
			if (WarsmashGdxGame.VAO == this.vao) {
				WarsmashGdxGame.VAO = 0;
			}
			this.vao = 0;
		}
		if (this.codebase != null) {
			try {
				this.codebase.close();
			}
			catch (final IOException e) {
				Log.error("Could not close the menu's game data: " + e.getMessage());
			}
			this.codebase = null;
		}
	}

	@Override
	public void resize(final int width, final int height) {
		if (this.cameraManager == null) {
			return;
		}
		this.tempRect.width = width;
		this.tempRect.height = height;
		this.tempRect.x = 0;
		this.tempRect.y = 0;
		if (!WarsmashConstants.FULL_SCREEN_MENU_BACKDROP) {
			final float fourThirdsHeight = (this.tempRect.height * 4) / 3;
			if (fourThirdsHeight < this.tempRect.width) {
				final float dx = this.tempRect.width - fourThirdsHeight;
				this.tempRect.width = fourThirdsHeight;
				this.tempRect.x = dx / 2;
			}
			else {
				final float threeFourthsWidth = (this.tempRect.width * 3) / 4;
				if (threeFourthsWidth < this.tempRect.height) {
					final float dy = this.tempRect.height - threeFourthsWidth;
					this.tempRect.height = threeFourthsWidth;
					this.tempRect.y = dy;
				}
			}
		}
		this.cameraManager.camera.viewport(this.tempRect);

//		super.resize(width, height);

		this.uiViewport.update(width, height);
		this.uiCamera.position.set(getMinWorldWidth() / 2, getMinWorldHeight() / 2, 0);

		if (this.menuUI != null) {
			this.menuUI.resize();
		}
		updateUIScene();

	}

	class CameraManager {
		private CanvasProvider canvas;
		private Camera camera;
		private float horizontalAngle;
		private float verticalAngle;
		private float distance;
		private Vector3 position;
		private Vector3 target;
		private Vector3 worldUp;
		private Quaternion quatHeap;
		private Quaternion quatHeap2;

		// An orbit camera setup example.
		// Left mouse button controls the orbit itself.
		// The right mouse button allows to move the camera and the point it's looking
		// at on the XY plane.
		// Scrolling zooms in and out.
		private void setupCamera(final Scene scene) {
			this.canvas = scene.viewer.canvas;
			this.camera = scene.camera;
			this.horizontalAngle = (float) (Math.PI / 2);
			this.verticalAngle = (float) (Math.PI / 4);
			this.distance = 500;
			this.position = new Vector3();
			this.target = new Vector3(0, 0, 50);
			this.worldUp = new Vector3(0, 0, 1);
			this.quatHeap = new Quaternion();
			this.quatHeap2 = new Quaternion();

			updateCamera();

//		cameraUpdate();
		}

		private void updateCamera() {
			// Limit the vertical angle so it doesn't flip.
			// Since the camera uses a quaternion, flips don't matter to it, but this feels
			// better.
			this.verticalAngle = (float) Math.min(Math.max(0.01, this.verticalAngle), Math.PI - 0.01);

			this.quatHeap.idt();
			this.quatHeap.setFromAxisRad(0, 0, 1, this.horizontalAngle);
			this.quatHeap2.idt();
			this.quatHeap2.setFromAxisRad(1, 0, 0, this.verticalAngle);
			this.quatHeap.mul(this.quatHeap2);

			this.position.set(0, 0, 1);
			this.quatHeap.transform(this.position);
			this.position.scl(this.distance);
			this.position = this.position.add(this.target);
			if (WarsmashGdxMenuScreen.this.modelCamera != null) {
				WarsmashGdxMenuScreen.this.modelCamera.getPositionTranslation(
						WarsmashGdxMenuScreen.this.cameraPositionTemp, WarsmashGdxMenuScreen.this.mainInstance.sequence,
						WarsmashGdxMenuScreen.this.mainInstance.frame, WarsmashGdxMenuScreen.this.mainInstance.counter);
				WarsmashGdxMenuScreen.this.modelCamera.getTargetTranslation(WarsmashGdxMenuScreen.this.cameraTargetTemp,
						WarsmashGdxMenuScreen.this.mainInstance.sequence, WarsmashGdxMenuScreen.this.mainInstance.frame,
						WarsmashGdxMenuScreen.this.mainInstance.counter);

				this.position.set(WarsmashGdxMenuScreen.this.modelCamera.position);
				this.target.set(WarsmashGdxMenuScreen.this.modelCamera.targetPosition);

				this.position.add(WarsmashGdxMenuScreen.this.cameraPositionTemp[0],
						WarsmashGdxMenuScreen.this.cameraPositionTemp[1],
						WarsmashGdxMenuScreen.this.cameraPositionTemp[2]);
				this.target.add(WarsmashGdxMenuScreen.this.cameraTargetTemp[0],
						WarsmashGdxMenuScreen.this.cameraTargetTemp[1], WarsmashGdxMenuScreen.this.cameraTargetTemp[2]);
				this.camera.perspective(WarsmashGdxMenuScreen.this.modelCamera.fieldOfView * 0.6f,
						this.camera.rect.width / this.camera.rect.height,
						WarsmashGdxMenuScreen.this.modelCamera.nearClippingPlane,
						WarsmashGdxMenuScreen.this.modelCamera.farClippingPlane);
			}
			else {
				this.camera.perspective(70, this.camera.getAspect(), 100, 5000);
			}

			this.camera.moveToAndFace(this.position, this.target, this.worldUp);
		}

	}

	public DataSource getCodebase() {
		return this.codebase;
	}

	public boolean isLoadingScreenShown() {
		return (this.menuUI != null) && this.menuUI.isLoadingScreenShown();
	}

	/** Whether a game is on its way: asked for before the menu was built, or loading since. */
	public boolean isStartingGame() {
		return (this.pendingStart != null) || ((this.menuUI != null) && this.menuUI.isStartingGame());
	}

	/** Game data already open, read by the menu and its maps and left open when they end; set before it is shown. */
	public void setGameData(final DataSource gameData) {
		this.gameData = gameData;
	}

	@Override
	public boolean keyDown(final int keycode) {
		if (this.missionCinematic != null) {
			if ((keycode == Input.Keys.ESCAPE) || (keycode == Input.Keys.BACK) || (keycode == Input.Keys.SPACE)
					|| (keycode == Input.Keys.ENTER)) {
				skipModelMission();
			}
			return true;
		}
		if (keycode == Input.Keys.ENTER) {
			if (Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT) || Gdx.input.isKeyPressed(Input.Keys.ALT_RIGHT)) {
				WarsmashUtils.toggleFullScreen();
				return true;
			}
		}
		return this.menuUI.keyDown(keycode);
	}

	@Override
	public boolean keyUp(final int keycode) {
		if (this.missionCinematic != null) {
			return true;
		}
		return this.menuUI.keyUp(keycode);
	}

	@Override
	public boolean keyTyped(final char character) {
		if (this.missionCinematic != null) {
			return true;
		}
		return this.menuUI.keyTyped(character);
	}

	/** The finger or the mouse that came down first, -1 while nothing is down. */
	private int pressPointer = -1;

	@Override
	public boolean touchDown(final int screenX, final int screenY, final int pointer, final int button) {
		if (this.missionCinematic != null) {
			skipModelMission();
			return false;
		}
		if (this.pressPointer == -1) {
			this.pressPointer = pointer;
		}
		else if (isOtherFinger(pointer)) {
			// Two fingers are a gesture or a resting hand: neither presses a button.
			this.menuUI.touchCancelled();
			return false;
		}
		final float worldScreenY = this.game.getHeight() - screenY;

		if (this.menuUI.touchDown(screenX, screenY, worldScreenY, button)) {
			return false;
		}
		return false;
	}

	@Override
	public boolean touchUp(final int screenX, final int screenY, final int pointer, final int button) {
		if (isOtherFinger(pointer)) {
			return false;
		}
		this.pressPointer = -1;
		if (this.missionCinematic != null) {
			return false;
		}
		final float worldScreenY = this.game.getHeight() - screenY;

		if (this.menuUI.touchUp(screenX, screenY, worldScreenY, button)) {
			return false;
		}
		return false;
	}

	@Override
	public boolean touchDragged(final int screenX, final int screenY, final int pointer) {
		if ((this.missionCinematic != null) || isOtherFinger(pointer)) {
			return false;
		}
		final float worldScreenY = this.game.getHeight() - screenY;
		if (this.menuUI.touchDragged(screenX, screenY, worldScreenY, pointer)) {
			return false;
		}
		return false;
	}

	@Override
	public boolean mouseMoved(final int screenX, final int screenY) {
		if (this.missionCinematic != null) {
			return false;
		}
		final float worldScreenY = this.game.getHeight() - screenY;
		if (this.menuUI.mouseMoved(screenX, screenY, worldScreenY)) {
			return false;
		}
		return false;
	}

	@Override
	public boolean scrolled(final float amountX, final float amountY) {
		if (this.missionCinematic != null) {
			return false;
		}
		return (this.menuUI != null) && this.menuUI.scrolled(VirtualCursor.getX(), VirtualCursor.getY(), amountY);
	}

	@Override
	public boolean touchCancelled(final int screenX, final int screenY, final int pointer, final int button) {
		this.pressPointer = -1;
		if (this.menuUI != null) {
			this.menuUI.touchCancelled();
		}
		return false;
	}

	private boolean isOtherFinger(final int pointer) {
		return (this.pressPointer != -1) && (pointer != this.pressPointer);
	}

	private void renderLibGDXContent() {

		Gdx.gl30.glClear(GL30.GL_DEPTH_BUFFER_BIT);
		WarsmashGdxGame.leaveViewerState(this.viewer.webGL);

		Gdx.gl30.glActiveTexture(GL30.GL_TEXTURE0);

		this.uiViewport.apply();
		this.batch.setProjectionMatrix(this.uiCamera.combined);
		this.batch.begin();
		this.menuUI.render(this.batch, this.glyphLayout);
		this.batch.end();

		WarsmashGdxGame.enterViewerState();
	}

	private class LibGDXContentLayerModelInstance extends ModelInstance {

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
			renderLibGDXContent();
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
	public void hide() {
		this.onScreen = false;
		if (this.loaded) {
			this.menuUI.hide();
		}
	}

	/** The menu on the screen, when the app leaves, gives its textures back; they are read again when it returns. */
	@Override
	public void pause() {
		if (this.onScreen && (this.viewer != null) && (Gdx.app.getType() == ApplicationType.Android)
				&& !this.game.isDeviceAsleep()) {
			final long freed = this.viewer.evictAllTextures();
			Gdx.app.log("Warsmash", "Menu textures let go in the background: " + (freed >> 20) + " MB");
		}
	}

	@Override
	public void resume() {
		if (this.onScreen && (this.viewer != null) && (Gdx.app.getType() == ApplicationType.Android)) {
			this.viewer.restoreTextures();
			Gdx.app.log("Warsmash", "Menu textures read again on resume");
		}
	}

	public void startMap(final String finalFileToLoad) {
		startMap(finalFileToLoad, null);
	}

	/**
	 * @param computerSlots comma separated "slot:race" pairs (race Human, Orc, Undead or NightElf) that are
	 *                      played by the computer, or null
	 */
	public void startMap(final String finalFileToLoad, final String computerSlots) {
		startMap(finalFileToLoad, computerSlots, null, false);
	}

	/**
	 * @param savedGame a save of this map to put in place of its start, or null
	 * @param byScript  whether the map's own LoadGame asked for the save
	 */
	public void startMap(final String finalFileToLoad, final String computerSlots, final FileHandle savedGame,
			final boolean byScript) {
		if (!this.loaded) {
			if (this.startupMap == null) {
				this.startupMap = finalFileToLoad;
			}
			this.startupSave = this.startupMap.equals(finalFileToLoad) ? savedGame : null;
		}
		whenLoaded(menu -> {
			menu.setPendingLoad(savedGame, byScript);
			// A launcher that shows its own menu gets the screen back instead of the engine's menu.
			if (!menu.startMap(finalFileToLoad, computerSlots)) {
				menu.setPendingLoad(null, false);
				if (!mapLoadFailed(finalFileToLoad)) {
					menu.showMapLoadError();
				}
			}
		});
	}

	/** Plays a replay file once the menu is built. */
	public void startReplay(final FileHandle file) {
		startReplay(file, 0, false);
	}

	/** See {@link MenuUI#startReplay(FileHandle, int, boolean)}. */
	public void startReplay(final FileHandle file, final int startTick, final boolean forced) {
		whenLoaded(menu -> {
			if (!menu.startReplay(file, startTick, forced)) {
				menu.showMapLoadError();
			}
		});
	}

	/** Runs a start of a game on the menu once the menu is built. */
	public void whenLoaded(final Consumer<MenuUI> start) {
		if (!this.loaded) {
			this.pendingStart = start;
			return;
		}
		start.accept(this.menuUI);
	}

	/**
	 * A launcher that starts a map as soon as the menu is built names it here, before the menu is built: the startup
	 * screen then shows the map's loading screen backdrop, so the loading screen does not change on the way.
	 */
	public void setStartupMap(final String map) {
		this.startupMap = map;
	}

	/**
	 * The slots a launcher starts a custom game with, as {@link MenuUI#startSkirmish} takes them, named before the menu
	 * is built: the startup screen then shows the backdrop of the local player's race from the start.
	 */
	public void setStartupSlots(final String slots) {
		this.startupSlots = slots;
	}

	/** See {@link MenuUI#setStartupSave(FileHandle)}; must be set before the loading screen is previewed. */
	public void setStartupSave(final FileHandle savedGame) {
		this.startupSave = savedGame;
	}

	/** See {@link MenuUI#setStartupProfile(String)}; must be set before the menu is built. */
	public void setStartupProfile(final String profile) {
		this.startupProfile = profile;
	}

	/** See {@link MenuUI#setCampaignEdition(String)}; must be set before the menu is built. */
	public void setCampaignEdition(final String campaignEdition) {
		this.campaignEdition = campaignEdition;
	}

	/** See {@link MenuUI#setLauncherPreferences(String)}; must be set before the menu is built. */
	public void setLauncherPreferences(final String launcherPreferences) {
		this.launcherPreferences = launcherPreferences;
	}

	/** See {@link MenuUI#setLauncherMode(boolean)}; must be set before the menu is built. */
	public void setLauncherMode(final boolean launcherMode) {
		this.launcherMode = launcherMode;
	}

	/**
	 * A won campaign mission ends the game for the launcher, which shows the result and starts the next mission
	 * itself, rather than going on to the next mission's map as the engine's own menu does.
	 */
	public void setEndsAtCampaignVictory(final boolean endsAtCampaignVictory) {
		this.endsAtCampaignVictory = endsAtCampaignVictory;
	}

	/** Whether a won game ends here rather than going on to this next level. */
	public boolean endsBefore(final String nextLevel) {
		return this.endsAtCampaignVictory && (this.menuUI != null) && this.menuUI.isStartedCampaignMission(nextLevel);
	}

	/** See {@link MenuUI#recordVictory(String, String)}. */
	public void recordVictory(final String mapFile, final String difficulty) {
		if (this.menuUI != null) {
			this.menuUI.recordVictory(mapFile, difficulty);
		}
	}

	/** See {@link MenuUI#setReforgedLoadingScreens(boolean)}; must be set before the menu is built. */
	public void setReforgedLoadingScreens(final boolean reforgedLoadingScreens) {
		this.reforgedLoadingScreens = reforgedLoadingScreens;
	}

	public boolean isReforgedLoadingScreens() {
		return this.reforgedLoadingScreens;
	}

	/** See {@link MenuUI#setReforgedPortrait(int)}; must be set before the menu is built. */
	public void setReforgedPortrait(final int reforgedPortrait) {
		this.reforgedPortrait = reforgedPortrait;
	}

	/** See {@link MenuUI#setWaitForTap(boolean)}; may be set before the menu is built. */
	public void setWaitForTap(final boolean waitForTap) {
		this.waitForTap = waitForTap;
		if (this.menuUI != null) {
			this.menuUI.setWaitForTap(waitForTap);
		}
	}

	public void setGameEndListener(final GameEndListener gameEndListener) {
		this.gameEndListener = gameEndListener;
	}

	public GameEndListener getGameEndListener() {
		return this.gameEndListener;
	}

	DataTable getConfiguration() {
		return this.warsmashIni;
	}

	/** Whether the launcher shows the game's result on its own page, as it does for a campaign mission. */
	public boolean showsResultOutside() {
		return (this.gameEndListener != null) && this.endsAtCampaignVictory;
	}

	/** A launcher showing its own menu hears of a map that cannot be loaded as of a game that ended in an error. */
	private boolean mapLoadFailed(final String mapFile) {
		if (this.gameEndListener == null) {
			return false;
		}
		final GameResult failed = new GameResult();
		failed.result = "error";
		failed.map = mapFile;
		failed.reason = this.menuUI.mapLoadFailureReason();
		failed.issue = this.menuUI.mapLoadFailureIssue();
		this.gameEndListener.gameEnded(failed);
		return true;
	}

	/** The menu is not drawn while a game runs: its textures give their GPU memory back, see {@link #onReturnFromGame}. */
	public void releaseGameTextures() {
		if (this.viewer != null) {
			this.viewer.evictAllTextures();
		}
	}

	/** See {@link MenuUI#releaseTemplates()}. */
	public void releaseMenuTemplates() {
		if (this.menuUI != null) {
			this.menuUI.releaseTemplates();
		}
	}

	/** The loading screen's textures go once the game draws; the menu does not show it again before a return. */
	public void releaseLoadingScreen() {
		if (this.menuUI != null) {
			this.menuUI.releaseLoadingScreen();
		}
	}

	public void onReturnFromGame(final boolean forceCampaignSelect) {
		onReturnFromGame(forceCampaignSelect, false);
	}

	/** See {@link MenuUI#onReturnFromGame(boolean, boolean)}. */
	public void onReturnFromGame(final boolean forceCampaignSelect, final boolean nextGameStarts) {
		this.viewer.restoreTextures();
		this.menuUI.onReturnFromGame(forceCampaignSelect, nextGameStarts);
	}

	public void showMapLoadError() {
		this.menuUI.showMapLoadError();
	}

	public void showMapLoadError(final String reason) {
		this.menuUI.showMapLoadError(reason);
	}

	public void showMapLoadError(final String reason, final MapIssue issue) {
		this.menuUI.showMapLoadError(reason, issue);
	}

	/** See {@link MenuUI#mapLoadErrorCount()}; 0 until the menu is built. */
	public int mapLoadErrorCount() {
		return this.menuUI == null ? 0 : this.menuUI.mapLoadErrorCount();
	}
}
