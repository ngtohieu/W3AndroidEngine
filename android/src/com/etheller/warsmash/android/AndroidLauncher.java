package com.etheller.warsmash.android;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.hardware.input.InputManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.backends.android.AndroidApplication;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;
import com.badlogic.gdx.backends.android.AndroidInput;
import com.badlogic.gdx.backends.android.DisabledAndroidAudio;
import com.badlogic.gdx.backends.android.keyboardheight.KeyboardHeightObserver;
import com.badlogic.gdx.backends.android.keyboardheight.KeyboardHeightProvider;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.etheller.warsmash.util.KeptFile;
import com.etheller.warsmash.util.ProgramLock;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadMode;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnitTypeData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCampaignProgress;
import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.WarsmashGdxMenuScreen;
import com.etheller.warsmash.WarsmashGdxMultiScreenGame;
import com.etheller.warsmash.datasources.GraphicsSettings;
import com.etheller.warsmash.input.AndroidKeys;
import com.etheller.warsmash.input.KeyRoute;
import com.etheller.warsmash.input.touch.CapturedMouse;
import com.etheller.warsmash.input.touch.MouseDirection;
import com.etheller.warsmash.input.touch.ControlScheme;
import com.etheller.warsmash.input.touch.OnscreenKeyboard;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.TouchSettings;
import com.etheller.warsmash.lan.LanHeadless;
import com.etheller.warsmash.lan.LanProperties;
import com.etheller.warsmash.lan.LanSession;
import com.etheller.warsmash.lan.LanSessions;
import com.etheller.warsmash.launcher.CustomContent;
import com.etheller.warsmash.launcher.DataFolderCheck;
import com.etheller.warsmash.launcher.GameResult;
import com.etheller.warsmash.launcher.LaunchRequest;
import com.etheller.warsmash.launcher.LauncherKeys;
import com.etheller.warsmash.launcher.SkinArt;
import com.etheller.warsmash.launcher.SkinChoice;
import com.etheller.warsmash.launcher.MapListCache;
import com.etheller.warsmash.launcher.RenderScaleStore;
import com.etheller.warsmash.launcher.TouchHudLayoutStore;
import com.etheller.warsmash.movie.Movies;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.datasources.IndependentStream;
import com.etheller.warsmash.util.AtomicFileWrite;
import com.etheller.warsmash.util.DebugPaths;
import com.etheller.warsmash.util.DataSourceFileHandle;
import com.etheller.warsmash.util.InputLatencyProbe;
import com.etheller.warsmash.util.DisplayRateHint;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.AudioContext;
import com.etheller.warsmash.viewer5.AudioContext.Listener;
import com.etheller.warsmash.viewer5.AudioDestination;
import com.etheller.warsmash.viewer5.gl.ANGLEInstancedArrays;
import com.etheller.warsmash.viewer5.gl.AudioExtension;
import com.etheller.warsmash.viewer5.gl.DynamicShadowExtension;
import com.etheller.warsmash.viewer5.gl.Extensions;
import com.etheller.warsmash.viewer5.gl.WireframeExtension;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.WavPcm;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.PerfIndicator;

public class AndroidLauncher extends AndroidApplication {
	private volatile int frameCapHint;
	private final DisplayRateHint displayRateHint = this::showFrameCap;
	private LowMemoryPoll lowMemoryPoll;
	private int appliedFrameCapHint;
	private boolean hintOnThisSurface;
	private static final String TAG = "Warsmash";
	static final String INI_FILE_NAME = "warsmash.ini";

	/** The texture size limit of this device when the player chose none: by screen size and memory. */
	static int defaultTextureSize(final Context context) {
		final Display display = ((WindowManager) context.getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay();
		final DisplayMetrics metrics = new DisplayMetrics();
		display.getRealMetrics(metrics);
		final Display.Mode panel = display.getMode();
		final boolean tablet = GraphicsSettings.isTablet(panel.getPhysicalWidth(), panel.getPhysicalHeight(),
				metrics.xdpi, metrics.ydpi, DisplayMetrics.DENSITY_DEVICE_STABLE);
		return GraphicsSettings.defaultTextureSize(true, tablet, GraphicsSettings
				.tierMemoryMb(System.getProperty(GraphicsSettings.MEMORY_TIER_PROPERTY), totalMemoryMb(context)));
	}

	static long totalMemoryMb(final Context context) {
		final ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
		((ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(memory);
		return memory.totalMem >> 20;
	}
	/**
	 * Map to start right away, like the desktop -loadfile argument.
	 */
	static final String EXTRA_LOAD_FILE = "loadfile";
	/** Fixed random seed for test runs, like the desktop -Dwarsmash.seed. */
	static final String EXTRA_SEED = "seed";
	/** Profile of a test run started with a map, like the desktop -Dwarsmash.profile; never stored as current. */
	static final String EXTRA_TEST_PROFILE = "testprofile";
	/** Memory tier a run started with a map plays as ("low", "medium", "high"), like the desktop -Dwarsmash.memtier. */
	static final String EXTRA_MEMORY_TIER = "memtier";
	static final String EXTRA_SIM_THREAD = "simthread";
	/** Test runs: any value turns the pathing profile on ("coarse" for the cheap clock), reports in the files folder. */
	static final String EXTRA_PATH_PROFILE = "pathprof";
	/** Test runs: any value turns the script profile on, report in the files folder. */
	static final String EXTRA_JASS_PROFILE = "jassprofile";
	private AndroidPointerSource pointerSource;
	private AndroidMouseCapture mouseCapture;
	private final KeyRoute keyRoute = new KeyRoute();
	/** Started by the launcher: the game begins at once and the launcher comes back when it ends. */
	private boolean fromLauncher;
	private volatile boolean resultWritten;
	private boolean initialized;
	private boolean loadingNoted;
	/** The game started from the launcher that is running, for the crash handler. */
	private static volatile AndroidLauncher launched;
	/** The game activity that is running by any start path, for the crash log. */
	private static volatile AndroidLauncher crashSource;
	private static boolean crashHandlerSet;
	private static final int REQUEST_MOVIES = 1;
	/** The game saved when the GL context was lost, in the app's own files; not one of the player's saves. */
	/** Goes on with the game once the movies it asked for have played. */
	private Runnable afterMovies;
	private GameAudioFocus audioFocus;
	private Movies.Player moviePlayer;
	private WarsmashGdxMultiScreenGame game;
	private final Handler loadWatch = new Handler(Looper.getMainLooper());
	private final Handler barsWatch = new Handler(Looper.getMainLooper());
	private final Runnable hideBars = this::hideSystemBars;
	private InputManager inputDevices;
	private final InputManager.InputDeviceListener keyboardWatch = new InputManager.InputDeviceListener() {
		@Override
		public void onInputDeviceAdded(final int deviceId) {
			keyboardsChanged();
		}

		@Override
		public void onInputDeviceRemoved(final int deviceId) {
			keyboardsChanged();
		}

		@Override
		public void onInputDeviceChanged(final int deviceId) {
			keyboardsChanged();
		}
	};
	private final Runnable loadWatcher = this::watchLoading;
	/** Touches this soon after the app comes back are the ones that woke the screen. */
	private static final long RESUME_TOUCH_GUARD_MILLIS = 1000;
	private long resumedAtMillis;
	private boolean ignoreGesture;

	/**
	 * Settings files written before version 2 were made with music off by default, when music could not play yet; they
	 * get the new default once.
	 */
	private static void migrateIni(final File iniFile) throws IOException {
		try (ProgramLock lock = KeptFile.lock(iniFile)) {
			migrateLockedIni(iniFile);
		}
	}

	private static void migrateLockedIni(final File iniFile) throws IOException {
		// One character for each byte: a path in another character set stays as it is.
		final List<String> lines = new ArrayList<>(Arrays.asList(
				new String(KeptFile.readEditedText(iniFile), StandardCharsets.ISO_8859_1).split("\r\n|\r|\n")));
		boolean inEmulator = false;
		int emulatorHeader = -1;
		for (int i = 0; i < lines.size(); i++) {
			final String line = lines.get(i).trim();
			if (line.startsWith("[")) {
				inEmulator = "[Emulator]".equalsIgnoreCase(line);
				if (inEmulator) {
					emulatorHeader = i;
				}
			}
			else if (inEmulator && line.startsWith("SettingsVersion=")) {
				return;
			}
		}
		if (emulatorHeader < 0) {
			return;
		}
		for (int i = emulatorHeader + 1; (i < lines.size()) && !lines.get(i).trim().startsWith("["); i++) {
			if (lines.get(i).trim().equals("EnableMusic=0")) {
				lines.set(i, "EnableMusic=1");
			}
		}
		lines.add(emulatorHeader + 1, "SettingsVersion=2");
		KeptFile.writeEditedText(iniFile, (String.join("\n", lines) + "\n").getBytes(StandardCharsets.ISO_8859_1));
	}

	@Override
	protected void onCreate(final Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		if (GlesSupport.redirect(this)) {
			return;
		}
		final String token = getIntent().getStringExtra(LaunchContract.EXTRA_TOKEN);
		if (token != null) {
			// Android restores a closed game activity with its old extras; that must not start the game again.
			if (showRunningGame(this)) {
				// One game at a time: the engine's state is shared by the whole process.
				Log.w(TAG, "A game is already running; the second start is dropped");
				this.resultWritten = true;
				finish();
				return;
			}
			if ((savedInstanceState != null) || !LaunchContract.consumeToken(this, token)) {
				Log.w(TAG, "Launch without a valid token, back to the launcher");
				this.resultWritten = true;
				startActivity(new Intent(this, LauncherActivity.class));
				finish();
				return;
			}
			this.fromLauncher = true;
			launched = this;
			CrashLogs.crashIfAsked(this);
		}
		// Every start path, also a map started from outside the launcher, leaves a crash log.
		crashSource = this;
		leaveCrashResult();
		MemoryState.noteAsync(this, "game activity created");
		ExitLogs.recordPreviousExit(this);
		final File iniFile = new File(EngineResources.appFolder(this), INI_FILE_NAME);
		if (!iniFile.isFile()) {
			final Intent intent = new Intent(this, DataFolderActivity.class);
			if (getIntent().getExtras() != null) {
				intent.putExtras(getIntent().getExtras());
			}
			startActivity(intent);
			finish();
			return;
		}
		final DataTable warsmashIni;
		try {
			EngineResources.ensureCurrent(this);
			migrateIni(iniFile);
			warsmashIni = loadWarsmashIni(iniFile);
		}
		catch (final IOException e) {
			Log.e(TAG, "Unable to read " + iniFile, e);
			if (this.fromLauncher) {
				// The launcher waits for this game's result; without one the player is left on the home screen.
				final GameResult failed = withoutGame("error");
				failed.map = getIntent().getStringExtra(LaunchContract.EXTRA_MAP_FILE);
				failed.reason = GameResult.describeFailure(e);
				gameEnded(failed);
				return;
			}
			finish();
			return;
		}
		// A data folder that was removed or lost its access would fail deep inside the engine start.
		if (!DataFolderCheck.hasGameData(warsmashIni.get("DataSources"))) {
			Log.e(TAG, "No game data in the configured data folder");
			final Intent intent = new Intent(this, DataFolderActivity.class);
			intent.putExtra(DataFolderActivity.EXTRA_OPEN, true);
			startActivity(intent);
			finish();
			return;
		}
		final String missingFile = DataFolderCheck.missingGameFile(warsmashIni.get("DataSources"));
		if (missingFile != null) {
			Log.e(TAG, "The configured game data lacks " + missingFile);
			if (this.fromLauncher) {
				final GameResult failed = withoutGame("error");
				failed.map = getIntent().getStringExtra(LaunchContract.EXTRA_MAP_FILE);
				failed.reason = "FileNotFoundException: " + missingFile + " (not in the game data)";
				gameEnded(failed);
				return;
			}
			final Intent intent = new Intent(this, DataFolderActivity.class);
			intent.putExtra(DataFolderActivity.EXTRA_OPEN, true);
			startActivity(intent);
			finish();
			return;
		}
		MapListCache.setShared(GameCatalog.mapListFile(this));
		// The stores outlive this activity until the next game installs its own; made in a static context, they hold
		// only the application, not this activity and through its listener the finished game.
		RenderScaleStore.Holder.install(renderScaleStore(getApplicationContext()));
		TouchHudLayoutStore.Holder.install(touchHudLayoutStore(getApplicationContext()));
		PerfIndicator.installProbe(new AndroidPerfProbe(this));
		DisplayRateHint.Holder.install(this.displayRateHint);
		WarsmashConstants.loadConstants(warsmashIni.get("Emulator"), warsmashIni);
		// The warsmash.lan.* test settings of the ini are for runs started with a map, not for the launcher's games,
		// and only a test (debuggable) build takes them.
		final boolean testBuild = (getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0;
		LanProperties.apply(this.fromLauncher || !testBuild ? null : warsmashIni.get("Emulator"));
		CCampaignProgress.setAllMissionsOpen(testBuild);
		if (testBuild) {
			DebugPaths.makeAvailable();
		}
		// The process outlives the run, so a later game must not inherit a test run's tier.
		final String memoryTier = this.fromLauncher || !testBuild ? null : getIntent().getStringExtra(EXTRA_MEMORY_TIER);
		if (memoryTier != null) {
			System.setProperty(GraphicsSettings.MEMORY_TIER_PROPERTY, memoryTier);
		}
		else {
			System.clearProperty(GraphicsSettings.MEMORY_TIER_PROPERTY);
		}
		// Same for the simulation scheduling (off / serial / on): a test run names it, every other game takes the default,
		// the simulation thread, unless the system property says otherwise.
		final String simThread = this.fromLauncher || !testBuild ? null : getIntent().getStringExtra(EXTRA_SIM_THREAD);
		SimThreadMode.set(SimThreadMode.parse(simThread != null ? simThread : System.getProperty(SimThreadMode.PROPERTY, "on")));
		// The profilers read their switches when first used, so a test run turns them on here: the reports go to the
		// app's files folder (pathprof.g<N>.txt, jassprofile.txt).
		if (!this.fromLauncher && testBuild) {
			final String pathProfile = getIntent().getStringExtra(EXTRA_PATH_PROFILE);
			if (pathProfile != null) {
				System.setProperty("warsmash.pathprof", new File(getFilesDir(), "pathprof").getPath());
				if ("coarse".equals(pathProfile)) {
					System.setProperty("warsmash.pathprof.mode", "coarse");
				}
			}
			if (getIntent().getStringExtra(EXTRA_JASS_PROFILE) != null) {
				System.setProperty("warsmash.jassprofile", new File(getFilesDir(), "jassprofile.txt").getPath());
			}
		}
		GraphicsSettings.applyDefaultTextureSize(warsmashIni, defaultTextureSize(this));
		GraphicsSettings.setDeviceMemoryMb(totalMemoryMb(this));
		final Element touchSettings = warsmashIni.get("Touch");
		final TouchInputRouter router = new TouchInputRouter(
				TouchSettings.fromIni(touchSettings, getResources().getDisplayMetrics().density,
						ControlScheme.TOUCH),
				SystemClock::uptimeMillis, (touchSettings != null) && (touchSettings.getFieldValue("ShowTouchDebug") != 0));
		CapturedMouse.setSensitivityStep(CapturedMouse.parseSensitivityStep(touchSettings == null ? null : touchSettings.getField("MouseSensitivity")));
		router.setDisplayDensity(getResources().getDisplayMetrics().density);
		final String direction = touchSettings == null ? null : touchSettings.getField(MouseDirection.KEY);
		CapturedMouse.setInverted(
				MouseDirection.inverted(touchSettings == null ? null : touchSettings.getField(MouseDirection.INVERT_X_KEY),
						direction),
				MouseDirection.inverted(touchSettings == null ? null : touchSettings.getField(MouseDirection.INVERT_Y_KEY),
						direction));
		router.setMouseDirection(MouseDirection.parse(touchSettings == null ? null : touchSettings.getField(MouseDirection.KEY)));
		router.setPenCapable(AndroidPointerSource.hasStylus());
		router.setMouseAttached(false);
		TouchInputRouter.install(router);
		this.pointerSource = new AndroidPointerSource(router,
				AndroidPointerSource.touchMajorScale(getResources().getDisplayMetrics().widthPixels,
						getResources().getDisplayMetrics().heightPixels),
				ViewConfiguration.get(this).getScaledVerticalScrollFactor());
		loadExtensions(new File(getCacheDir(), "sounds"));
		this.moviePlayer = (movies, done) -> runOnUiThread(() -> {
			if (isFinishing() || isDestroyed() || (this.afterMovies != null)) {
				done.run();
				return;
			}
			this.afterMovies = done;
			startActivityForResult(MovieActivity.intent(this, movies), REQUEST_MOVIES);
			overridePendingTransition(0, 0);
		});
		Movies.setPlayer(this.moviePlayer);

		final AndroidApplicationConfiguration config = new AndroidApplicationConfiguration();
		config.useGL30 = true;
		config.useImmersiveMode = true;
		final String fileToLoad = getIntent().getStringExtra(EXTRA_LOAD_FILE);
		// Only a test build takes a seed or the model switch from the intent; the process outlives the run, so a later
		// game must not inherit them.
		final String seed = this.fromLauncher || !testBuild ? null : getIntent().getStringExtra(EXTRA_SEED);
		if (seed != null) {
			System.setProperty("warsmash.seed", seed);
		}
		else {
			System.clearProperty("warsmash.seed");
		}
		InputLatencyProbe.setEnabled(!this.fromLauncher && testBuild && getIntent().getBooleanExtra("inputlatency", false));
		// A map started from outside the launcher (automated runs) may name its own profile, as the desktop
		// -Dwarsmash.profile does, so its saves and caches stay out of the player's. The process outlives the run, so
		// a later game must not inherit it.
		// Automated runs may keep the models of unit types that are no longer shown, to measure what letting them go saves.
		if (!this.fromLauncher && testBuild && getIntent().getBooleanExtra("keepmodels", false)) {
			System.setProperty(RenderUnitTypeData.KEEP_MODELS_PROPERTY, "true");
		}
		else {
			System.clearProperty(RenderUnitTypeData.KEEP_MODELS_PROPERTY);
		}
		final String testProfile = this.fromLauncher ? null : getIntent().getStringExtra(EXTRA_TEST_PROFILE);
		if ((fileToLoad != null) && (testProfile != null) && !testProfile.isEmpty()) {
			System.setProperty("warsmash.profile", testProfile);
		}
		else {
			System.clearProperty("warsmash.profile");
		}
		final WarsmashGdxMultiScreenGame game = new WarsmashGdxMultiScreenGame();
		initialize(GlContextWatch.watch(game, () -> contextLost(game, warsmashIni, fileToLoad)), config);
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
			// The world and the console go on beside a cut-out; the interface keeps clear of it by itself.
			getWindow().getAttributes().layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
					? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
					: WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
		}
		keepSystemBarsHidden();
		this.initialized = true;
		// Cutscenes and replays are watched without touching the screen, which must not go dark under them; the
		// launcher activity keeps the system's own timeout.
		getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
		// Outside a text box the game window takes no input method: a key on a physical keyboard then goes straight
		// to the game, and the system's keyboard has no reason to show itself and bring its bars in.
		getWindow().addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
		OnscreenKeyboard.setTextFieldFocusListener(() -> runOnUiThread(this::updateImeTarget));
		this.game = game;
		BackCallbacks.register(this, this::goBack);
		// An unhandled Escape comes back from Android as Back and would close the game; a keyboard's Escape works as
		// on a PC instead (ends a cinematic, closes menus and dialogs).
		Gdx.input.setCatchKey(Input.Keys.ESCAPE, true);
		GlContextWatch.dropContextOnPauseIfAsked(this, this.graphics.getView());
		trackOnscreenKeyboard();
		this.mouseCapture = new AndroidMouseCapture(this.graphics.getView(), this::regainSound);
		this.mouseCapture.setSharedScreen(isInMultiWindowMode());
		this.pointerSource.setMouseCapture(this.mouseCapture);
		Gdx.app.postRunnable(() -> {
			// The launcher's Options page may have changed the file since an earlier game in this process read it.
			GameOptions.reload();
			startEngine(game, warsmashIni, fileToLoad, null);
		});
	}

	/**
	 * The skin of the loading screens when the engine is started without the launcher: the one the extras name, else
	 * the one the launcher was left on.
	 */
	private String chosenSkin() {
		final String skin = getIntent().getStringExtra(LaunchContract.EXTRA_SKIN);
		return skin != null ? skin
				: SkinArt.gameSkin(SkinChoice.resolve(
						getSharedPreferences(LauncherKeys.PREFERENCES, MODE_PRIVATE).getString(LauncherKeys.KEY_SKIN, null),
						SkinCache.hasReforged(this), SkinCache.hasForsaken(this)));
	}

	/** @param continued a saved game to go on with in place of the game asked for, or null */
	private void startEngine(final WarsmashGdxMultiScreenGame game, final DataTable warsmashIni,
			final String fileToLoad, final FileHandle continued) {
		final WarsmashGdxMenuScreen menuScreen = new WarsmashGdxMenuScreen(warsmashIni, game);
		String continuedMap = null;
		if (continued != null) {
			CSaveStorage.finishBackgroundWrites();
			try {
				continuedMap = SavedGame.readHeader(continued).mapFile;
			}
			catch (final IOException e) {
				Log.e(TAG, "Unable to read the saved game " + continued, e);
			}
		}
		final FileHandle save = continuedMap != null ? continued : null;
		if (this.fromLauncher) {
			final LaunchRequest launch = LaunchContract.request(getIntent());
			launch.prepare(menuScreen);
			if (save != null) {
				menuScreen.setStartupMap(continuedMap);
				menuScreen.setStartupSave(save);
			}
			menuScreen.setGameEndListener(new WarsmashGdxMenuScreen.GameEndListener() {
				@Override
				public void gameEnded(final GameResult result) {
					AndroidLauncher.this.gameEnded(result);
				}

				@Override
				public void gameLeft(final GameResult result) {
					describeForLauncher(result);
					final android.content.SharedPreferences preferences = getSharedPreferences(LauncherKeys.PREFERENCES,
							MODE_PRIVATE);
					if (!new Profiles(AndroidLauncher.this, preferences).recordGame(result,
							preferences.getInt(LauncherKeys.KEY_LAUNCH_RACE, 0), null)) {
						LaunchContract.unlogged(AndroidLauncher.this).add(result);
					}
				}

				@Override
				public void startupFailed(final Throwable error, final GameResult result) {
					final Thread thread = Thread.currentThread();
					new Thread(() -> CrashLogs.write(AndroidLauncher.this, thread, error), "startup-failure-log").start();
					AndroidLauncher.this.gameEnded(result);
				}
			});
			menuScreen.whenLoaded(menu -> {
				final boolean started;
				if (save != null) {
					menu.useProfile(launch.profile);
					started = menu.startSavedGame(save);
				}
				else {
					started = launch.start(menu);
				}
				if (!started) {
					Log.e(TAG, "The launcher asked for a game the engine cannot start: " + launch);
					final GameResult failed = withoutGame("error");
					failed.map = launch.mapFile;
					failed.reason = menu.mapLoadFailureReason();
					failed.issue = menu.mapLoadFailureIssue();
					gameEnded(failed);
				}
			});
		}
		else if (save != null) {
			menuScreen.setStartupMap(continuedMap);
			menuScreen.setStartupSave(save);
			menuScreen.whenLoaded(menu -> {
				if (!menu.startSavedGame(save)) {
					menu.showMapLoadError();
				}
			});
		}
		if (!this.fromLauncher) {
			menuScreen.setReforgedLoadingScreens(LaunchRequest.SKIN_REFORGED.equals(chosenSkin()));
		}
		game.setScreen(menuScreen);
		if (!this.fromLauncher && (save == null) && (fileToLoad != null)) {
			if (LanHeadless.requested()) {
				// A LAN test run: the ini names the role, as the desktop's system properties do.
				// After a lost GL context the session is still there: the game is rejoined, not begun a second time.
				if (LanHeadless.isActive()) {
					menuScreen.whenLoaded(LanHeadless::resume);
				}
				else {
					menuScreen.whenLoaded(
							menu -> LanHeadless.begin(menu, fileToLoad, System.getProperty("warsmash.lan.computer")));
				}
			}
			else {
				menuScreen.startMap(fileToLoad);
			}
		}
	}

	/**
	 * Everything the screens drew with went with the GL context, so they are made again: a single player game goes on
	 * from a save, a network game or a finished one ends, and the menu or a loading game starts over.
	 */
	private void contextLost(final WarsmashGdxMultiScreenGame game, final DataTable warsmashIni,
			final String fileToLoad) {
		final WarsmashGdxMapScreen running = game.getRunningMapScreen();
		final LanSession lan = LanSessions.current();
		if (this.fromLauncher && (running != null) && (lan != null) && (lan.client() != null)
				&& lan.client().isInGame() && !running.getViewer().isGameEnded()) {
			// A network game cannot be saved; the host has every turn of it, so it is played through again from there.
			final GameResult result = running.gameResult(running.localPlayerResult());
			game.disposeLostScreens();
			lan.rejoinInPlace(() -> startEngine(game, warsmashIni, fileToLoad, null), () -> gameEnded(result));
			return;
		}
		final FileHandle save = Gdx.files.local(CSaveStorage.CONTINUATION_SAVE);
		final boolean saved = (running != null) && running.saveAfterContextLoss(save);
		final GameResult result = (running != null) && !saved ? running.gameResult(running.localPlayerResult())
				: null;
		if (saved) {
			Log.i(TAG, "The game goes on from a save made at step " + running.getViewer().simulation.getGameTurnTick());
		}
		game.disposeLostScreens();
		if ((result != null) && this.fromLauncher) {
			gameEnded(result);
			return;
		}
		startEngine(game, warsmashIni, fileToLoad, saved ? save : null);
	}

	/** Whether a game started from the launcher has not ended. */
	static boolean isGameOpen() {
		final AndroidLauncher running = launched;
		return (running != null) && !running.isFinishing() && !running.isDestroyed();
	}

	/**
	 * A game started from the launcher that has not ended (left in the background, say) is brought back instead of
	 * the launcher or a second game opening beside it in the same process.
	 *
	 * @return whether there was such a game
	 */
	static boolean showRunningGame(final Activity from) {
		if (!isGameOpen() || (launched == from)) {
			return false;
		}
		final Intent intent = new Intent(from, AndroidLauncher.class);
		intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
		from.startActivity(intent);
		return true;
	}

	private static RenderScaleStore renderScaleStore(final Context settingsContext) {
		return new RenderScaleStore() {
			@Override
			public int percent() {
				return GraphicsSettings
						.renderScalePercent(new EngineSettings(settingsContext).graphics(GraphicsSettings.KEY_RENDER_SCALE, ""));
			}

			@Override
			public void set(final int percent) {
				new EngineSettings(settingsContext).setGraphics(GraphicsSettings.KEY_RENDER_SCALE,
						Integer.toString(percent));
			}
		};
	}

	private static TouchHudLayoutStore touchHudLayoutStore(final Context settingsContext) {
		return new TouchHudLayoutStore() {
			@Override
			public void save(final com.etheller.warsmash.input.touch.TouchHudLayout layout) {
				new EngineSettings(settingsContext).setTouchHudLayout(layout);
			}

			@Override
			public void saveTouchLayout(final com.etheller.warsmash.input.touch.TouchLayout layout) {
				new EngineSettings(settingsContext).setTouchLayout(layout);
			}

			@Override
			public void saveGroupButtons(final int percent) {
				new EngineSettings(settingsContext).setGroupButtonPercent(percent);
			}

			@Override
			public void saveMouseInverted(final boolean x, final boolean y) {
				new EngineSettings(settingsContext).setMouseInverted(x, y);
			}

			@Override
			public boolean arenaMultiboard() {
				return new EngineSettings(settingsContext).arenaMultiboard();
			}

			@Override
			public void saveArenaMultiboard(final boolean shown) {
				new EngineSettings(settingsContext).setArenaMultiboard(shown);
			}

			@Override
			public boolean experimentalControls() {
				return new EngineSettings(settingsContext).experimentalControls();
			}

			@Override
			public com.etheller.warsmash.input.touch.ArenaSettings arenaSettings() {
				return new EngineSettings(settingsContext).arenaSettings();
			}

			@Override
			public void saveArena(final com.etheller.warsmash.input.touch.ArenaSetting setting, final int value) {
				new EngineSettings(settingsContext).setArena(setting, value);
			}
		};
	}

	/** Leaves the result for the launcher and gives the screen back to it. */
	private void gameEnded(final GameResult result) {
		writeResult(result);
		endLanSession();
		runOnUiThread(() -> {
			final Intent intent = new Intent(this, LauncherActivity.class);
			intent.putExtra(LaunchContract.EXTRA_RETURNED, true);
			startActivity(intent);
			finish();
			overridePendingTransition(0, 0);
		});
	}

	/** A LAN session lasts until the game is left for the launcher; closing it waits for its threads, so not here. */
	static void endLanSession() {
		final LanSession session = LanSessions.current();
		if (session != null) {
			new Thread(() -> LanSessions.end(session), "lan-end").start();
		}
	}

	private void writeResult(final GameResult written) {
		if (this.resultWritten) {
			return;
		}
		this.resultWritten = true;
		describeForLauncher(written);
		LaunchContract.writeResult(this, written);
	}

	/** What the engine leaves to the launcher to say of a result. */
	private void describeForLauncher(final GameResult written) {
		written.source = LaunchContract.request(getIntent()).source(written);
		if (written.map == null) {
			written.map = "";
		}
		written.profile = GameCatalog.currentProfile(this);
		written.finished = System.currentTimeMillis();
	}

	/** A result without the game's own: one that could not start, a crash or the program closed. */
	private static GameResult withoutGame(final String result) {
		final GameResult failed = new GameResult();
		failed.result = result;
		return failed;
	}

	/** The map of the game on the screen, or the one it was asked to start while it loads; for the crash log. */
	String currentMapFile() {
		final WarsmashGdxMultiScreenGame current = this.game;
		final WarsmashGdxMapScreen running = current == null ? null : current.getRunningMapScreen();
		if ((running != null) && (running.getViewer() != null)) {
			return running.getViewer().getMapFileName();
		}
		return LaunchContract.request(getIntent()).mapFile;
	}

	/** An exception that ends the program leaves a crash result, so the launcher can tell a crash from a force stop. */
	private static synchronized void leaveCrashResult() {
		if (crashHandlerSet) {
			return;
		}
		crashHandlerSet = true;
		CrashLogs.prepare();
		final Thread.UncaughtExceptionHandler system = Thread.getDefaultUncaughtExceptionHandler();
		Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
			final AndroidLauncher game = crashSource;
			if (game != null) {
				if (game.fromLauncher) {
					try {
						game.writeResult(withoutGame("crash"));
					}
					catch (final Throwable e) {
						Log.e(TAG, "Unable to leave the crash result", e);
					}
				}
				CrashLogs.write(game, thread, error);
			}
			if (system != null) {
				system.uncaughtException(thread, error);
			}
		});
	}

	@Override
	protected void onActivityResult(final int requestCode, final int resultCode, final Intent data) {
		super.onActivityResult(requestCode, resultCode, data);
		if (requestCode == REQUEST_MOVIES) {
			final Runnable done = this.afterMovies;
			this.afterMovies = null;
			if (done != null) {
				done.run();
			}
		}
	}

	/** The system is short of memory while the game is on the screen: the textures it has not drawn for a while go. */
	@Override
	public void onTrimMemory(final int level) {
		super.onTrimMemory(level);
		final WarsmashGdxMultiScreenGame current = this.game;
		if ((current != null) && (Gdx.app != null) && ((level == TRIM_MEMORY_RUNNING_LOW)
				|| (level == TRIM_MEMORY_RUNNING_CRITICAL))) {
			Gdx.app.postRunnable(() -> {
				final WarsmashGdxMapScreen running = current.getRunningMapScreen();
				if (running != null) {
					running.trimTextures();
				}
			});
		}
	}

	/** Does what the system's own warning did before Android 14: it went to the application and to its activities. */
	private void giveMemoryBack() {
		runOnUiThread(() -> {
			getApplication().onTrimMemory(TRIM_MEMORY_RUNNING_CRITICAL);
			onTrimMemory(TRIM_MEMORY_RUNNING_CRITICAL);
		});
	}

	@Override
	protected void onPause() {
		MemoryState.noteAsync(this, "game paused");
		if (this.lowMemoryPoll != null) {
			this.lowMemoryPoll.stop();
		}
		// The backend pauses only the music and sounds it made itself.
		PreparedMusic.pauseAll();
		PooledSounds.pauseAll();
		if (this.audioFocus != null) {
			this.audioFocus.release();
		}
		this.loadWatch.removeCallbacks(this.loadWatcher);
		// Told before the game screen pauses: a device that goes to sleep keeps what the game has drawn in memory.
		final PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
		if (this.game != null) {
			this.game.setDeviceAsleep((power != null) && !power.isInteractive());
		}
		super.onPause();
		// The game cannot draw or step while the app is away; the session service keeps the connection, and the
		// host and the others are told why this player stands still.
		LanSessions.appState(true);
	}

	/**
	 * Tells the screen what the game is capped at, where it can change its refresh rate (Android 11 and later), so it
	 * runs at a rate the cap fits. Without a cap the screen is left as it was.
	 */
	private void showFrameCap(final int fps) {
		this.frameCapHint = fps;
		runOnUiThread(this::applyFrameCapHint);
	}

	private void applyFrameCapHint() {
		if ((Build.VERSION.SDK_INT < Build.VERSION_CODES.R) || (this.graphics == null)
				|| !(this.graphics.getView() instanceof SurfaceView)) {
			return;
		}
		final int fps = this.frameCapHint;
		if ((fps == this.appliedFrameCapHint) && ((fps == 0) || this.hintOnThisSurface)) {
			return;
		}
		final Surface surface = ((SurfaceView) this.graphics.getView()).getHolder().getSurface();
		if (!surface.isValid()) {
			return;
		}
		surface.setFrameRate(fps, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT);
		this.appliedFrameCapHint = fps;
		this.hintOnThisSurface = true;
	}

	@Override
	protected void onResume() {
		if (this.game != null) {
			this.game.setDeviceAsleep(false);
		}
		super.onResume();
		this.resumedAtMillis = SystemClock.uptimeMillis();
		// The surface is made anew when the app comes back, and the hint went with the old one.
		this.hintOnThisSurface = false;
		applyFrameCapHint();
		this.loadWatch.post(this.loadWatcher);
		LanSessions.appState(false);
		if (this.audioFocus == null) {
			this.audioFocus = new GameAudioFocus(this);
		}
		this.audioFocus.acquire();
		if (this.audioFocus.isLost()) {
			PreparedMusic.pauseAll();
			PooledSounds.pauseAll();
		}
		else {
			PreparedMusic.resumeAll();
			PooledSounds.resumeAll();
		}
		if (LowMemoryPoll.isNeeded()) {
			if (this.lowMemoryPoll == null) {
				this.lowMemoryPoll = new LowMemoryPoll(this, this::giveMemoryBack);
			}
			this.lowMemoryPoll.start();
		}
	}

	/** Notes the memory as a map starts and finishes loading, with the highest total in between. */
	private void noteLoading(final boolean loading) {
		if (loading) {
			if (!this.loadingNoted) {
				this.loadingNoted = true;
				MemoryState.resetPeak();
				MemoryState.noteAsync(this, "load start");
			}
			MemoryState.samplePeakAsync();
		}
		else if (this.loadingNoted) {
			this.loadingNoted = false;
			MemoryState.noteAsync(this, "load end (peak pss " + (MemoryState.peakPssKb() >> 10) + "MB)");
		}
	}

	/** Notes the start and end of a map load for the memory log. */
	private void watchLoading() {
		final WarsmashGdxMultiScreenGame current = this.game;
		noteLoading((current == null) || current.isLoadingMap());
		// A game screen that went away with a text box focused leaves the state behind; this puts the window right.
		updateImeTarget();
		this.loadWatch.postDelayed(this.loadWatcher, 1000);
	}

	/**
	 * Back from Android 13 on, where the system does not send it as a key: a running game gets it as its Back key
	 * (game menu, step back in menus); while a map loads it does nothing; anywhere else it closes the activity.
	 */
	private void goBack() {
		final WarsmashGdxMultiScreenGame current = this.game;
		if ((current == null) || current.isLoadingMap()) {
			// Leaving in the middle of loading would drop the player from a game the others are still starting.
			return;
		}
		final WarsmashGdxMapScreen running = current.getRunningMapScreen();
		if (running == null) {
			if (current.getScreen() instanceof WarsmashGdxMenuScreen) {
				// A campaign mission that is a model plays on the menu's screen; Back skips it.
				final WarsmashGdxMenuScreen menu = (WarsmashGdxMenuScreen) current.getScreen();
				Gdx.app.postRunnable(menu::skipModelMission);
				if (menu.isPlayingModelMission()) {
					return;
				}
			}
			finishAfterTransition();
			return;
		}
		Gdx.app.postRunnable(() -> {
			if (!running.isDisposed()) {
				running.backPressed();
			}
		});
	}

	/** Back before Android 13, which the game screen catches itself; while a map loads it is ignored too. */
	@Override
	public void onBackPressed() {
		final WarsmashGdxMultiScreenGame current = this.game;
		if ((current == null) || current.isLoadingMap()) {
			return;
		}
		super.onBackPressed();
	}

	@Override
	protected void onDestroy() {
		if (launched == this) {
			launched = null;
		}
		if (crashSource == this) {
			crashSource = null;
		}
		Movies.removePlayer(this.moviePlayer);
		DisplayRateHint.Holder.uninstall(this.displayRateHint);
		if (this.audioFocus != null) {
			this.audioFocus.release();
			this.audioFocus = null;
		}
		// Exit Program in the game menu closes the program; the launcher hears that it was no crash.
		if (this.fromLauncher && isFinishing()) {
			writeResult(withoutGame("exit"));
		}
		// A start dropped for a game already running (or without a valid token) must not end that game's session.
		if (isFinishing() && (this.fromLauncher || this.initialized)) {
			endLanSession();
		}
		if (!this.initialized) {
			skipKeyboardHeightClose(this);
		}
		this.barsWatch.removeCallbacks(this.hideBars);
		if (this.inputDevices != null) {
			this.inputDevices.unregisterInputDeviceListener(this.keyboardWatch);
		}
		super.onDestroy();
		// libGDX keeps the application object in Gdx.app until the next game starts, and in it the runnables of its
		// last frame, which an ended game never draws past: the last one holds the game's screen, and with it all of
		// the game, for as long as the launcher shows.
		final com.badlogic.gdx.utils.Array<Runnable> pending = getRunnables();
		synchronized (pending) {
			pending.clear();
		}
		getExecutedRunnables().clear();
		// libGDX keeps the application object in Gdx.app until the next game starts; it must not keep the game.
		this.game = null;
		this.pointerSource = null;
		this.mouseCapture = null;
	}

	/**
	 * The backend closes its keyboard height provider on destroy without checking that initialize made one, so an
	 * activity that finished before starting the engine (no data folder, say) would fail there.
	 */
	static void skipKeyboardHeightClose(final AndroidApplication application) {
		try {
			final Field field = AndroidApplication.class.getDeclaredField("keyboardHeightProvider");
			field.setAccessible(true);
			if (field.get(application) == null) {
				field.set(application, new KeyboardHeightProvider() {
					@Override
					public void start() {
					}

					@Override
					public void close() {
					}

					@Override
					public void setKeyboardHeightObserver(final KeyboardHeightObserver observer) {
					}

					@Override
					public int getKeyboardLandscapeHeight() {
						return 0;
					}

					@Override
					public int getKeyboardPortraitHeight() {
						return 0;
					}
				});
			}
		}
		catch (final ReflectiveOperationException e) {
			Log.w(TAG, "Unable to stand in for the keyboard height provider", e);
		}
	}

	/**
	 * The keyboard covers the full screen game surface rather than resizing or panning it, so the engine is told how
	 * much of the screen's bottom it hides.
	 */
	private void trackOnscreenKeyboard() {
		final View decor = getWindow().getDecorView();
		// One listener serves both: a second setOnApplyWindowInsetsListener replaces the first, and the bars that a
		// keyboard brings in would never be hidden again.
		decor.setOnApplyWindowInsetsListener((view, insets) -> {
			updateOnscreenKeyboard(view, insets);
			SystemBars.publishScreenEdges(view, insets);
			final WindowInsets applied = view.onApplyWindowInsets(insets);
			this.barsWatch.removeCallbacks(this.hideBars);
			this.barsWatch.postDelayed(this.hideBars, 1500);
			return applied;
		});
		decor.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
			updateOnscreenKeyboard(decor, null);
			SystemBars.publishScreenEdges(decor, decor.getRootWindowInsets());
		});
		SystemBars.publishPhysicalKeyboard();
		this.inputDevices = (InputManager) getSystemService(Context.INPUT_SERVICE);
		this.inputDevices.registerInputDeviceListener(this.keyboardWatch, this.barsWatch);
	}

	/**
	 * The window takes the input method only while a text box of the game has the focus (the keyboard of a touch
	 * device, composing text in another script); the on-screen keyboard is asked for once the window can have it.
	 */
	private void updateImeTarget() {
		final boolean wanted = OnscreenKeyboard.isTextFieldFocused();
		final boolean blocked = (getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM) != 0;
		if (wanted == !blocked) {
			return;
		}
		if (wanted) {
			getWindow().clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
			this.barsWatch.postDelayed(() -> {
				if (OnscreenKeyboard.isTextFieldFocused() && TouchInputRouter.isActive()
						&& !OnscreenKeyboard.isPhysicalKeyboard() && (Gdx.input != null)) {
					Gdx.input.setOnscreenKeyboardVisible(true);
				}
			}, 150);
		}
		else {
			getWindow().addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
		}
	}

	/**
	 * A keyboard or a mouse was plugged in or taken away. Without one the system opens its on-screen keyboard for a focused text
	 * box by itself and no key press would close it again; with one, or with no text box focused, it is closed.
	 */
	private void keyboardsChanged() {
		SystemBars.publishPhysicalKeyboard();
		if (this.pointerSource != null) {
			this.pointerSource.devicesChanged();
		}
		if ((Gdx.input != null) && (OnscreenKeyboard.isPhysicalKeyboard() || !OnscreenKeyboard.isTextFieldFocused())) {
			Gdx.input.setOnscreenKeyboardVisible(false);
		}
		this.barsWatch.removeCallbacks(this.hideBars);
		this.barsWatch.postDelayed(this.hideBars, 400);
	}

	/**
	 * A physical keyboard types into the game's text boxes by itself; the on-screen keyboard the touch controls open
	 * for them would bring the system's navigation bar in for as long as it shows.
	 */
	private void noticeKeyboard(final InputDevice device) {
		if ((device != null) && SystemBars.isPhysicalKeyboard(device) && !OnscreenKeyboard.isPhysicalKeyboard()) {
			OnscreenKeyboard.setPhysicalKeyboard(true);
			Gdx.input.setOnscreenKeyboardVisible(false);
		}
	}

	@SuppressWarnings("deprecation")
	private static void updateOnscreenKeyboard(final View decor, final WindowInsets applied) {
		final WindowInsets insets = applied != null ? applied : decor.getRootWindowInsets();
		if (insets == null) {
			return;
		}
		final int covered;
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
			covered = insets.isVisible(WindowInsets.Type.ime()) ? insets.getInsets(WindowInsets.Type.ime()).bottom
					: 0;
		}
		else {
			final Rect visible = new Rect();
			decor.getWindowVisibleDisplayFrame(visible);
			final int[] at = new int[2];
			decor.getLocationOnScreen(at);
			// The stable insets are those of the bars alone; the keyboard is never in them.
			covered = OnscreenKeyboard.coveredHeight(at[1], decor.getHeight(), visible.bottom,
					insets.getStableInsetBottom());
		}
		OnscreenKeyboard.setCoveredHeightPixels(covered);
	}

	/** Another display, or the display size setting: a finger covers another number of pixels from now on. */
	@Override
	public void onConfigurationChanged(final Configuration config) {
		super.onConfigurationChanged(config);
		final TouchInputRouter router = TouchInputRouter.installedRouter();
		if ((router == null) || (this.pointerSource == null)) {
			return;
		}
		final DisplayMetrics metrics = getResources().getDisplayMetrics();
		router.setDisplayDensity(metrics.density);
		this.pointerSource.setTouchMajorScale(
				AndroidPointerSource.touchMajorScale(metrics.widthPixels, metrics.heightPixels));
	}

	@Override
	public void onWindowFocusChanged(final boolean hasFocus) {
		super.onWindowFocusChanged(hasFocus);
		if (hasFocus) {
			hideSystemBars();
			if (this.mouseCapture != null) {
				this.mouseCapture.request();
			}
		}
	}

	@Override
	public void onMultiWindowModeChanged(final boolean multiWindow, final Configuration configuration) {
		super.onMultiWindowModeChanged(multiWindow, configuration);
		if (this.mouseCapture != null) {
			this.mouseCapture.setSharedScreen(multiWindow);
		}
	}

	@Override
	public void onPointerCaptureChanged(final boolean hasCapture) {
		super.onPointerCaptureChanged(hasCapture);
		if (this.pointerSource != null) {
			this.pointerSource.mouseReleased();
		}
		if (this.mouseCapture != null) {
			this.mouseCapture.captureChanged(hasCapture);
		}
	}

	/**
	 * A mouse pushed against a screen edge asks the system for its bars like a swipe does, and some devices then keep
	 * them out; they are hidden again shortly after they appear, which leaves the system's own handling alone.
	 */
	private void keepSystemBarsHidden() {
		getWindow().getDecorView().setOnSystemUiVisibilityChangeListener(visibility -> {
			if ((visibility & View.SYSTEM_UI_FLAG_HIDE_NAVIGATION) == 0) {
				this.barsWatch.removeCallbacks(this.hideBars);
				this.barsWatch.postDelayed(this.hideBars, 1500);
			}
		});
	}

	private void hideSystemBars() {
		SystemBars.hide(getWindow().getDecorView());
	}

	/**
	 * Typing on a keyboard makes the system bring its bars back on some tablets; they go again right after. Held keys
	 * repeat and must not push that back, or the bars would stay for as long as the key is held.
	 */
	@Override
	public boolean dispatchKeyEvent(final android.view.KeyEvent event) {
		if ((event.getAction() == android.view.KeyEvent.ACTION_DOWN) && (event.getRepeatCount() == 0)) {
			noticeKeyboard(event.getDevice());
			if (isKeyboardKey(event)) {
				regainSound();
			}
			this.barsWatch.removeCallbacks(this.hideBars);
			this.barsWatch.post(this.hideBars);
			this.barsWatch.postDelayed(this.hideBars, 400);
		}
		final boolean handled = super.dispatchKeyEvent(libGdxKeyEvent(event));
		return handled || isKeyboardKey(event);
	}

	@Override
	public AndroidInput createInput(final com.badlogic.gdx.Application activity, final Context context,
			final Object view, final AndroidApplicationConfiguration config) {
		return new AndroidKeyInput(activity, context, (View) view, config);
	}

	/** The view of the game, in one that sees the keys before the input method does. */
	@Override
	public void setContentView(final View view, final ViewGroup.LayoutParams params) {
		final FrameLayout keys = new FrameLayout(this) {
			@Override
			public boolean dispatchKeyEventPreIme(final android.view.KeyEvent event) {
				if (isKeyboardKey(event) && AndroidLauncher.this.keyRoute.isForGame(event.getKeyCode(),
						event.getAction() == android.view.KeyEvent.ACTION_DOWN, event.getRepeatCount() > 0,
						OnscreenKeyboard.isTextFieldFocused())) {
					return AndroidLauncher.this.dispatchKeyEvent(event);
				}
				return super.dispatchKeyEventPreIme(event);
			}
		};
		keys.addView(view, params);
		super.setContentView(keys, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT));
	}

	/**
	 * A key of a keyboard belongs to the game once libGDX has it: left unhandled it goes on to the window's own key
	 * handling and focus navigation, which some systems answer by bringing their bars in. The system keys (Back,
	 * volume, media, Home) stay with the system.
	 */
	private static boolean isKeyboardKey(final android.view.KeyEvent event) {
		return ((event.getSource() & android.view.InputDevice.SOURCE_KEYBOARD) == android.view.InputDevice.SOURCE_KEYBOARD)
				&& !event.isSystem();
	}

	/**
	 * libGDX hands Android's key codes to the game as they are, but its Control key codes are its own (129 and 130,
	 * the desktop ones) and no Android key has them; a physical Control key arrives as 113 and 114 and the game sees
	 * an unknown key. The event is made over with the code the game asks for.
	 */
	private static android.view.KeyEvent libGdxKeyEvent(final android.view.KeyEvent event) {
		final int code = AndroidKeys.toGdx(event.getKeyCode());
		if (code == event.getKeyCode()) {
			return event;
		}
		return new android.view.KeyEvent(event.getDownTime(), event.getEventTime(), event.getAction(), code,
				event.getRepeatCount(), event.getMetaState(), event.getDeviceId(), event.getScanCode(),
				event.getFlags(), event.getSource());
	}

	/**
	 * The player plays with the sound gone: another player took it for good, or an interruption ended without giving
	 * it back.
	 */
	private void regainSound() {
		if ((this.audioFocus != null) && this.audioFocus.isLost()) {
			this.audioFocus.regain();
		}
	}

	@Override
	public boolean dispatchTouchEvent(final MotionEvent event) {
		// The touch that wakes the screen or brings the app back is held long enough to count as the long press
		// that skips a cutscene; the whole gesture is dropped.
		final int touchAction = event.getActionMasked();
		if (touchAction == MotionEvent.ACTION_DOWN) {
			this.ignoreGesture = (SystemClock.uptimeMillis() - this.resumedAtMillis) < RESUME_TOUCH_GUARD_MILLIS;
			regainSound();
		}
		if (this.ignoreGesture) {
			if ((touchAction == MotionEvent.ACTION_UP) || (touchAction == MotionEvent.ACTION_CANCEL)) {
				this.ignoreGesture = false;
			}
			return true;
		}
		if ((this.pointerSource != null) && this.pointerSource.onTouchEvent(event)) {
			return true;
		}
		return super.dispatchTouchEvent(event);
	}

	@Override
	public boolean dispatchGenericMotionEvent(final MotionEvent event) {
		if ((this.pointerSource != null) && this.pointerSource.onGenericMotionEvent(event)) {
			return true;
		}
		return super.dispatchGenericMotionEvent(event);
	}

	static DataTable loadWarsmashIni(final File iniFile) throws IOException {
		final DataTable warsmashIni = new DataTable(StringBundle.EMPTY);
		try (InputStream stream = EngineSettings.open(iniFile)) {
			warsmashIni.readTXT(stream, true);
		}
		CustomContent.apply(warsmashIni);
		return warsmashIni;
	}

	static void loadExtensions(final File soundCache) {
		SoundCache.trimInBackground(soundCache);
		Extensions.angleInstancedArrays = new ANGLEInstancedArrays() {
			@Override
			public void glVertexAttribDivisorANGLE(final int index, final int divisor) {
				Gdx.gl30.glVertexAttribDivisor(index, divisor);
			}

			@Override
			public void glDrawElementsInstancedANGLE(final int mode, final int count, final int type,
					final int indicesOffset, final int instanceCount) {
				Gdx.gl30.glDrawElementsInstanced(mode, count, type, indicesOffset, instanceCount);
			}

			@Override
			public void glDrawArraysInstancedANGLE(final int mode, final int first, final int count,
					final int instanceCount) {
				Gdx.gl30.glDrawArraysInstanced(mode, first, count, instanceCount);
			}
		};
		Extensions.dynamicShadowExtension = new DynamicShadowExtension() {
			private final IntBuffer drawBuffers = BufferUtils.newIntBuffer(1);

			// OpenGL ES 3.0 has no glFramebufferTexture, the shadow map is a 2D texture.
			@Override
			public void glFramebufferTexture(final int target, final int attachment, final int texture,
					final int level) {
				Gdx.gl30.glFramebufferTexture2D(target, attachment, GL20.GL_TEXTURE_2D, texture, level);
			}

			@Override
			public void glDrawBuffer(final int mode) {
				this.drawBuffers.clear();
				this.drawBuffers.put(mode);
				this.drawBuffers.flip();
				Gdx.gl30.glDrawBuffers(1, this.drawBuffers);
			}
		};
		// OpenGL ES has no polygon mode, so the debug wireframe view is unavailable.
		Extensions.wireframeExtension = new WireframeExtension() {
			@Override
			public void glPolygonMode(final int face, final int mode) {
			}
		};
		Extensions.audio = new AudioExtension() {
			@Override
			public long play(final Sound buffer, final float volume, final float pitch, final float x, final float y,
					final float z, final boolean is3dSound, final float maxDistance, final float refDistance,
					final boolean looping) {
				if (buffer == null) {
					return -1;
				}
				return looping ? buffer.loop(volume, pitch, 0) : buffer.play(volume, pitch, 0);
			}

			// A SoundPool cannot seek, so only streamed sounds (the long loops) tell a length and carry on in time.
			@Override
			public float duration(final Sound buffer) {
				return buffer instanceof StreamedSound ? ((StreamedSound) buffer).seconds() : 0;
			}

			@Override
			public void seek(final Sound buffer, final long id, final float seconds) {
				if (buffer instanceof StreamedSound) {
					((StreamedSound) buffer).seek(id, seconds);
				}
			}

			@Override
			public long playPanned(final Sound buffer, final float volume, final float pitch, final float pan,
					final boolean looping) {
				if (buffer == null) {
					return -1;
				}
				return looping ? buffer.loop(volume, pitch, pan) : buffer.play(volume, pitch, pan);
			}

			@Override
			public AudioContext createContext(final boolean world) {
				return new AudioContext(Listener.DO_NOTHING, new AudioDestination() {
				});
			}

			// Sounds the loading screen asked for, already decoding in the pool, by data path.
			private final Map<String, Sound> prefetched = new HashMap<>();

			// The Android backend plays sounds from real files only, so they are copied out of the
			// game data once.
			@Override
			public Sound newSound(final FileHandle file) {
				final Sound prefetchedSound = this.prefetched.remove(DataSourceFileHandle.storageKey(file));
				if (prefetchedSound != null) {
					return prefetchedSound;
				}
				final FileHandle copy = cachedCopy(soundCache, file);
				// The launcher's scenes run without sound.
				if (Gdx.audio instanceof DisabledAndroidAudio) {
					return Gdx.audio.newSound(copy);
				}
				return PooledSounds.get().newSound(copy.file().getPath());
			}

			// The pool decodes only from the newSound on, and the first game step then waited for the decoding of
			// every answer it preloads; started from the loading screen, that decoding is done by then.
			@Override
			public void prefetchSound(final FileHandle file) {
				if ((file == null) || (Gdx.audio instanceof DisabledAndroidAudio)
						|| this.prefetched.containsKey(DataSourceFileHandle.storageKey(file))) {
					return;
				}
				try {
					this.prefetched.put(DataSourceFileHandle.storageKey(file),
							PooledSounds.get().newSound(cachedCopy(soundCache, file).file().getPath()));
				}
				catch (final RuntimeException e) {
					// Left to newSound, which reports it.
				}
			}

			// A sound whose copy is not made yet is copied out of the game data, and handed to the pool, on a helper
			// thread; the game data is read there only where it can be (a file its data source opens on any thread).
			@Override
			public boolean newSoundLater(final FileHandle file, final Consumer<Sound> ready) {
				final IndependentStream.Opener opener = helperOpener(file, this.prefetched);
				if (opener == null) {
					return false;
				}
				SOUND_PREPARER.execute(() -> {
					Sound made = null;
					try {
						made = PooledSounds.get()
								.newSound(cachedCopy(soundCache, file, opener).file().getPath());
					}
					catch (final RuntimeException e) {
						Log.w(TAG, "Unable to prepare " + file.path(), e);
					}
					final Sound result = made;
					Gdx.app.postRunnable(() -> ready.accept(result));
				});
				return true;
			}

			@Override
			public Sound newSoundIfReady(final FileHandle file) {
				return helperOpener(file, this.prefetched) != null ? null : newSound(file);
			}

			/** @return how a helper thread reads the file, null when the sound is made on the calling thread */
			private IndependentStream.Opener helperOpener(final FileHandle file, final Map<String, Sound> prefetched) {
				if (!(file instanceof DataSourceFileHandle) || (Gdx.audio instanceof DisabledAndroidAudio)
						|| prefetched.containsKey(DataSourceFileHandle.storageKey(file)) || hasCopy(soundCache, file)) {
					return null;
				}
				try {
					return ((DataSourceFileHandle) file).opener();
				}
				catch (final RuntimeException e) {
					return null;
				}
			}

			@Override
			public java.util.function.Supplier<com.etheller.warsmash.parsers.facefx.SpeechEnvelope> speechEnvelope(
					final FileHandle file) {
				if (Gdx.audio instanceof DisabledAndroidAudio) {
					return null;
				}
				final IndependentStream.Opener opener;
				try {
					opener = (file instanceof DataSourceFileHandle) ? ((DataSourceFileHandle) file).opener() : null;
				}
				catch (final RuntimeException e) {
					return null;
				}
				return () -> {
					try {
						return SpeechDecoder.envelope(cachedCopy(soundCache, file, opener).file().getPath());
					}
					catch (final RuntimeException e) {
						return null;
					}
				};
			}

			@Override
			public boolean awaitLoading(final long maxMillis) {
				return PooledSounds.get().awaitLoading(maxMillis);
			}

			@Override
			public void finishLoading(final long maxMillis) {
				PooledSounds.get().finishLoading(maxMillis);
				// Nothing the game asked for is still to come from the loading screen's list.
				for (final Sound sound : this.prefetched.values()) {
					sound.dispose();
				}
				this.prefetched.clear();
			}

			@Override
			public Music newMusic(final FileHandle file) {
				// Only the copy out of the game data, made once per track, stays on this thread.
				return new PreparedMusic(cachedCopy(soundCache, file).file().getPath());
			}
		};
	}

	private static final ExecutorService SOUND_PREPARER = Executors.newFixedThreadPool(2, runnable -> {
		final Thread thread = new Thread(runnable, "SoundPrepare");
		thread.setDaemon(true);
		return thread;
	});
	// One copy is made by one thread at a time: the game thread asking for a sound a helper is copying waits for it.
	private static final Map<String, Object> COPY_LOCKS = new ConcurrentHashMap<>();

	private static boolean hasCopy(final File cacheFolder, final FileHandle file) {
		final File copy = new File(cacheFolder, SoundCache.copyName(DataSourceFileHandle.storageKey(file)));
		return copy.isFile() && (copy.length() > 0);
	}

	private static FileHandle cachedCopy(final File cacheFolder, final FileHandle file) {
		return cachedCopy(cacheFolder, file, null);
	}

	/** @param opener reads the file when it is not read by the file's own handle, which is bound to its thread */
	private static FileHandle cachedCopy(final File cacheFolder, final FileHandle file,
			final IndependentStream.Opener opener) {
		final File copy = new File(cacheFolder, SoundCache.copyName(DataSourceFileHandle.storageKey(file)));
		SoundCache.use(copy);
		synchronized (COPY_LOCKS.computeIfAbsent(copy.getName(), name -> new Object())) {
			if (copy.isFile() && (copy.length() > 0)) {
				SoundCache.touch(copy);
			}
			else {
				makeCopy(cacheFolder, file, opener, copy);
			}
		}
		return Gdx.files.absolute(copy.getAbsolutePath());
	}

	private static void makeCopy(final File cacheFolder, final FileHandle file, final IndependentStream.Opener opener,
			final File copy) {
		cacheFolder.mkdirs();
		// What a stopped process leaves of these the trimming of the cache removes.
		final File partial = AtomicFileWrite.temporary(copy, ".part");
		try (InputStream in = opener != null ? opener.open() : file.read();
				OutputStream out = new FileOutputStream(partial)) {
			if (in == null) {
				throw new IOException("The file is gone from its data source");
			}
			final byte[] buffer = new byte[16384];
			if (file.extension().equalsIgnoreCase("wav")) {
				// The device's decoders play only some of the encodings a wav can hold (not ADPCM, A-law or
				// 8 bit on every device), so the copy is made 16 bit PCM.
				final ByteArrayOutputStream whole = new ByteArrayOutputStream();
				int read;
				while ((read = in.read(buffer)) != -1) {
					whole.write(buffer, 0, read);
				}
				byte[] bytes = whole.toByteArray();
				final byte[] mpeg = WavPcm.mpegPayload(bytes);
				if (mpeg != null) {
					// The device's decoders find an MP3 stream by its content but do not open one inside a WAV.
					bytes = mpeg;
				}
				else if ((bytes.length >= 4) && (bytes[0] == 'R') && (bytes[1] == 'I') && (bytes[2] == 'F')
						&& (bytes[3] == 'F')) {
					try {
						bytes = WavPcm.toPcm16(bytes);
					}
					catch (final IOException | RuntimeException e) {
						Log.w("Warsmash", "Unable to convert " + file.path() + ": " + e);
					}
				}
				// Any other content under a .wav name (an MP3 or Ogg stream) is played by what it holds.
				out.write(bytes);
			}
			else {
				int read;
				while ((read = in.read(buffer)) != -1) {
					out.write(buffer, 0, read);
				}
			}
		}
		catch (final IOException | RuntimeException e) {
			partial.delete();
			throw new GdxRuntimeException("Unable to copy " + file.path(), e);
		}
		if (!partial.renameTo(copy)) {
			partial.delete();
			throw new GdxRuntimeException("Unable to store " + copy);
		}
		SoundCache.copied(cacheFolder, copy.length());
	}
}
