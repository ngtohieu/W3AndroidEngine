package com.etheller.warsmash.android;

import static com.etheller.warsmash.launcher.CustomGame.RACES;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_ANIMATED;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_CAMPAIGN;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_CUSTOM_CAMPAIGN;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_EDITION;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_LAUNCHED;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_LAUNCH_RACE;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_MISSION;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_MUSIC;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_RETURN_PAGE;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_SESSION_LOG_NOTICE;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_SKIN;
import static com.etheller.warsmash.launcher.LauncherKeys.PREFERENCES;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.SoundPool;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.badlogic.gdx.backends.android.AndroidApplication;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.launcher.MenuScene;
import com.etheller.warsmash.launcher.ProfileData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCampaignProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;
import com.etheller.warsmash.GlueBackdropRenderer;
import com.etheller.warsmash.launcher.BackdropMotion;
import com.etheller.warsmash.launcher.CampaignChoice;
import com.etheller.warsmash.launcher.DataFolderCheck;
import com.etheller.warsmash.launcher.DataPackage;
import com.etheller.warsmash.launcher.CampaignResult;
import com.etheller.warsmash.launcher.GameResult;
import com.etheller.warsmash.launcher.LaunchGuard;
import com.etheller.warsmash.launcher.MapFilter;
import com.etheller.warsmash.launcher.MapIssue;
import com.etheller.warsmash.launcher.LaunchRequest;
import com.etheller.warsmash.launcher.lan.LanLauncherModel;
import net.warsmash.lan.maps.LanMapIndex;
import com.etheller.warsmash.input.touch.FirstFinger;
import com.etheller.warsmash.input.touch.PointerEvent;
import com.etheller.warsmash.input.touch.ScreenEdges;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.LauncherKeys;
import com.etheller.warsmash.launcher.LauncherLanguage;
import com.etheller.warsmash.launcher.LauncherPages;
import com.etheller.warsmash.launcher.NamedPlaces;
import com.etheller.warsmash.launcher.ProfileProgress;
import com.etheller.warsmash.launcher.ProgressDelta;
import com.etheller.warsmash.launcher.ScenePlacement;
import com.etheller.warsmash.launcher.SkinArt;
import com.etheller.warsmash.launcher.SkinChoice;
import com.etheller.warsmash.launcher.UnloggedGames;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.viewer5.FogSettings;

/**
 * The launcher after the game data is chosen: prepares its art from the game data once (Prep), then shows the main
 * menu (Home), the Campaign, Custom Campaigns, Missions, Custom Game and Load pages that start a game directly in the
 * engine, and its own Options page and the player profiles. The entries it has no page for yet open the engine's own menu.
 * Behind its pages it plays the original 3D glue scenes with the engine's viewer, or their recordings when the game
 * data has them.
 */
public class LauncherActivity extends AndroidApplication {
	static final String TAG = "Warsmash";
	private static final long PAGE_FADE_MILLIS = 150;

	/** Home rail in its original order: the glue string and the text used when the game data lacks it. */
	static final String[] RAIL = { "KEY_CAMPAIGN", "KEY_LOAD_SAVED_GAME", "KEY_VIEW_REPLAY", "KEY_CUSTOM_GAME",
		"KEY_CUSTOM_CAMPAIGNS", "KEY_LOCAL_AREA_NETWORK", "KEY_OPTIONS" };
	static final int RAIL_CAMPAIGN = 0;
	static final int RAIL_LOAD = 1;
	static final int RAIL_REPLAY = 2;
	static final int RAIL_CUSTOM = 3;
	static final int RAIL_CUSTOM_CAMPAIGNS = 4;
	static final int RAIL_LAN = 5;
	static final int RAIL_OPTIONS = 6;
	/** No rail entry is pressed (the profile page). */
	static final int RAIL_NONE = RAIL.length;

	private static final String STATE_PAGE = "page";
	private static final String STATE_OPTIONS_TAB = "optionsTab";
	private static final String STATE_PROFILE_TAB = "profileTab";

	static final int PAGE_PREP = LauncherPages.PREP;
	static final int PAGE_HOME = LauncherPages.HOME;
	static final int PAGE_OPTIONS = LauncherPages.OPTIONS;
	static final int PAGE_CUSTOM_CAMPAIGNS = LauncherPages.CUSTOM_CAMPAIGNS;
	static final int PAGE_CAMPAIGN = LauncherPages.CAMPAIGN;
	static final int PAGE_MISSIONS = LauncherPages.MISSIONS;
	static final int PAGE_CUSTOM = LauncherPages.CUSTOM;
	static final int PAGE_LOAD = LauncherPages.LOAD;
	static final int PAGE_PROFILE = LauncherPages.PROFILE;
	static final int PAGE_REPLAY = LauncherPages.REPLAY;
	static final int PAGE_LAN = LauncherPages.LAN;
	static final int PAGE_PROFILE_MATCHES = LauncherPages.PROFILE_MATCHES;
	static final int PAGE_MAPS = LauncherPages.MAPS;

	/** The layer of the live scene: the page's backdrop. */
	static final int LAYER_PAGE = 0;

	LauncherBoard board;
	private Point displaySize;
	private final FirstFinger firstFinger = new FirstFinger();
	float scale;
	FrameLayout root;
	LauncherPointer pointer;
	private FrameLayout page;
	DataTable ini;
	SkinCache cache;
	SkinCache.Art art;
	SharedPreferences preferences;
	final boolean[] cancelled = new boolean[1];
	int shown = PAGE_PREP;
	int afterPrep = PAGE_HOME;
	List<BackdropView> backdrops = new ArrayList<>();
	List<BackdropView> building = new ArrayList<>();
	boolean resumed;
	/** Grows with every page shown; an answer of the catalog for an earlier page is dropped. */
	int generation;
	GameCatalog catalog;
	GameCatalog.Campaigns campaigns;
	private GameResult returned;
	/** The campaign mission's result the Missions page shows instead of the chapters, until Continue or Back. */
	GameResult campaignResult;
	/** The next mission is being started straight after a cinematic: the screen stays black instead of showing a page. */
	boolean goingOn;
	private boolean returnedUnexpectedly;
	/** When the game that closed unexpectedly was started: a save made since then is its autosave. */
	private long returnedLaunched;
	Profiles profiles;
	GlueBackdropRenderer renderer;
	private View sceneView;
	private long sceneRequests;
	final GlueBackdropRenderer.Request[] buildingScenes = new GlueBackdropRenderer.Request[GlueBackdropRenderer.LAYERS];
	final BackdropView[] buildingSceneViews = new BackdropView[GlueBackdropRenderer.LAYERS];
	private final long[] shownScenes = new long[GlueBackdropRenderer.LAYERS];
	private final BackdropView[] sceneViews = new BackdropView[GlueBackdropRenderer.LAYERS];
	private MediaPlayer music;
	private SoundPool clicks;
	private int click;
	private int bigClick;
	private File musicTrack;
	/** A game is being started; the launcher takes no more taps. */
	boolean launching;
	private boolean checkingMap;
	TextView pageNote;

	final PrepPage prepPage = new PrepPage(this);
	final HomePage homePage = new HomePage(this);
	final OptionsPage optionsPage = new OptionsPage(this);
	final CampaignPage campaignPage = new CampaignPage(this);
	final CustomGamePage customPage = new CustomGamePage(this);
	final MapsPage mapsPage = new MapsPage(this);
	/** What the map lists are narrowed to; the lists of a custom game and of a LAN game share it, as they do the map. */
	final MapFilter mapFilter = new MapFilter();
	final CustomContentActions customContent = new CustomContentActions(this);
	final BackupActions backups = new BackupActions(this);
	final LoadPage loadPage = new LoadPage(this);
	final ReplayPage replayPage = new ReplayPage(this);
	final ProfilePage profilePage = new ProfilePage(this);
	final ProfileToasts toasts = new ProfileToasts(this);
	/** The profile whose newest game is not yet worked out for the notices of what it added; null when there is none. */
	private String returnDeltaOf;
	/** What the game that returned added to its profile, and the profile's data with it; null when nothing is known. */
	private ProgressDelta returnDelta;
	private ProfileData returnData;
	final LanPage lanPage = new LanPage(this);
	final LobbyPage lobbyPage = new LobbyPage(this);
	final LauncherDialogs dialogs = new LauncherDialogs(this);

	private static LanLauncherModel lanModel;
	private static AndroidLanEnv lanEnv;
	private static LauncherActivity currentActivity;
	private final Handler lanClock = new Handler(Looper.getMainLooper());
	private long lanTickAt;
	private final Runnable lanTick = new Runnable() {
		@Override
		public void run() {
			final long now = SystemClock.uptimeMillis();
			final float delta = Math.min(0.5f, (now - LauncherActivity.this.lanTickAt) / 1000f);
			LauncherActivity.this.lanTickAt = now;
			final LanLauncherModel model = lan();
			model.update(delta);
			LauncherActivity.this.homePage.setLanAttention(model.attention().isLit(), model.attention().hasChatDot());
			if (LauncherActivity.this.shown == PAGE_LAN) {
				if (LauncherActivity.this.lobbyPage.isShown()) {
					LauncherActivity.this.lobbyPage.onTick();
				}
				else {
					LauncherActivity.this.lanPage.onTick();
				}
			}
			if (LauncherActivity.this.resumed) {
				LauncherActivity.this.lanClock.postDelayed(this, 50);
			}
		}
	};

	/** The process and its LAN session outlive the activity, so the lobby is left first. */
	void leaveLauncher() {
		if (lanModel != null) {
			lanModel.launcherClosed();
		}
		finish();
	}

	/** The LAN pages' model: one for the process, as the LAN session is. */
	LanLauncherModel lan() {
		synchronized (LauncherActivity.class) {
			if (lanModel == null) {
				lanEnv = new AndroidLanEnv(getApplicationContext());
				lanModel = new LanLauncherModel(lanEnv);
			}
			lanModel.attention().setReducedMotion(!ValueAnimator.areAnimatorsEnabled());
			return lanModel;
		}
	}

	/** The app was swiped away: the lobby or game of the LAN pages ends, and they must not show it when opened again. */
	static void taskRemoved() {
		synchronized (LauncherActivity.class) {
			if (lanModel != null) {
				lanModel.gameEnded();
			}
		}
	}

	/** The launcher's activity on screen, or null. */
	static LauncherActivity current() {
		return currentActivity;
	}

	/** The index of the maps this device has, which the LAN pages share. */
	static LanMapIndex lanIndex(final Context context) {
		synchronized (LauncherActivity.class) {
			if (lanEnv == null) {
				lanEnv = new AndroidLanEnv(context.getApplicationContext());
			}
			return lanEnv.mapIndex();
		}
	}

	boolean lanChecksumAsked;

	/** The game data's checksum the players of a LAN game compare, read once from the catalog. */
	void askLanChecksum() {
		if (!this.lanChecksumAsked && (this.catalog != null)) {
			this.lanChecksumAsked = true;
			lan();
			this.catalog.dataChecksum(sum -> lanEnv.setDataChecksum(sum));
			lanEnv.mapIndex().setVirtualMaps(this.catalog.virtualMaps());
		}
	}

	private final LanguageResources languageResources = new LanguageResources();

	/** The launcher's own texts are in the language chosen for it in Options, never the system's. */
	@Override
	public Resources getResources() {
		final Resources plain = super.getResources();
		return getBaseContext() == null ? plain : this.languageResources.get(this, plain);
	}

	/** The launcher's own text for a glue string the game data lacks, in the launcher's language. */
	String glueFallback(final String key) {
		final int id = getResources().getIdentifier("glue_" + key.toLowerCase(Locale.ROOT), "string", getPackageName());
		return id != 0 ? getString(id) : key;
	}

	@Override
	protected void onCreate(final Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		if (GlesSupport.redirect(this)) {
			return;
		}
		MemoryState.noteAsync(this, "launcher created");
		ExitLogs.recordPreviousExit(this);
		DataFolderActivity.useFolderCache(this);
		CCampaignProgress.setAllMissionsOpen(
				(getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0);
		BackCallbacks.register(this, this::goBack);
		if (AndroidLauncher.showRunningGame(this)) {
			finish();
			return;
		}
		this.preferences = getSharedPreferences(PREFERENCES, MODE_PRIVATE);
		this.profiles = new Profiles(this, this.preferences);
		if (BackupActions.of(this, this.profiles).recover()) {
			BackupActions.readAnew(this);
		}
		LauncherDisk.WORK.run(this.profiles::look);
		new Thread(() -> CrashLogs.clearLegacyCopies(getApplicationContext(), this.preferences), "crash-copies").start();
		DataPackage.recover(new File(EngineResources.appFolder(this), "data"));
		final File iniFile = SkinCache.iniFile(this);
		try {
			this.ini = iniFile.isFile() ? AndroidLauncher.loadWarsmashIni(iniFile) : null;
			LauncherLanguage.useData(this.ini);
		}
		catch (final IOException e) {
			Log.e(TAG, "Unable to read " + iniFile, e);
			this.ini = null;
		}
		this.cache = this.ini == null ? null : SkinCache.forConfiguration(this, this.ini, chosenSkin());
		if ((this.cache == null) || !DataFolderCheck.hasGameData(this.ini.get("DataSources"))) {
			openGameData();
			return;
		}
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
			getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
		}
		hideSystemBars();
		final DisplayMetrics metrics = new DisplayMetrics();
		getWindowManager().getDefaultDisplay().getRealMetrics(metrics);
		final float screenW = Math.max(metrics.widthPixels, metrics.heightPixels);
		final float screenH = Math.min(metrics.widthPixels, metrics.heightPixels);
		this.displaySize = new Point((int) screenW, (int) screenH);
		this.board = LauncherBoard.device(screenW, screenH);
		this.scale = this.board.scale;
		final FrameLayout outer = new FrameLayout(this);
		outer.setBackgroundColor(Color.BLACK);
		this.root = new FrameLayout(this);
		outer.addView(this.root, new FrameLayout.LayoutParams(px(this.board.width), px(this.board.height),
				Gravity.CENTER));
		this.pointer = new LauncherPointer(outer, (int) screenH);
		addSceneView();
		setContentView(outer);
		this.dialogs.trackOnscreenKeyboard();
		this.catalog = newCatalog();
		if (savedInstanceState != null) {
			// The system closed the launcher in the background: it opens where it was.
			this.afterPrep = LauncherPages.restored(savedInstanceState.getInt(STATE_PAGE, PAGE_HOME));
			this.optionsPage.optionsTab = savedInstanceState.getInt(STATE_OPTIONS_TAB, OptionsPage.TAB_GENERAL);
			this.profilePage.openTab(savedInstanceState.getInt(STATE_PROFILE_TAB, ProfileSummaryPage.TAB_SUMMARY));
		}
		takeReturn();
		if (this.cache.isCurrent()) {
			showAfterPrep();
		}
		else {
			this.prepPage.showPrep();
		}
		this.backups.launcherOpened();
	}

	@Override
	protected void onSaveInstanceState(final Bundle state) {
		super.onSaveInstanceState(state);
		state.putInt(STATE_PAGE, LauncherPages.kept(this.shown, this.afterPrep));
		state.putInt(STATE_OPTIONS_TAB, this.optionsPage.optionsTab);
		state.putInt(STATE_PROFILE_TAB, this.profilePage.shownTab());
	}

	/**
	 * The surface the live 3D scenes are drawn on, behind every page; the pages leave it visible where a scene is
	 * shown. The libGDX application of the launcher only draws these scenes; the game itself is its own activity.
	 */
	private void addSceneView() {
		AndroidLauncher.loadExtensions(new File(getCacheDir(), "sounds"));
		this.renderer = new GlueBackdropRenderer(this.ini, new GlueBackdropRenderer.Listener() {
			@Override
			public void shown(final int layer, final long request) {
				runOnUiThread(() -> {
					if ((LauncherActivity.this.shownScenes[layer] == request)
							&& (LauncherActivity.this.sceneViews[layer] != null)) {
						LauncherActivity.this.sceneViews[layer].reveal();
					}
				});
			}

			@Override
			public void failed(final int layer, final long request) {
				Log.w(TAG, "The 3D scene of layer " + layer + " cannot be shown");
			}
		});
		final AndroidApplicationConfiguration config = new AndroidApplicationConfiguration();
		config.useGL30 = true;
		config.disableAudio = true;
		config.useImmersiveMode = true;
		config.useAccelerometer = false;
		config.useCompass = false;
		config.useGyroscope = false;
		config.useRotationVectorSensor = false;
		config.a = 0;
		config.depth = 16;
		final GlueBackdropRenderer scenes = this.renderer;
		this.sceneView = initializeForView(GlContextWatch.watch(scenes, scenes::contextLost), config);
		GlContextWatch.dropContextOnPauseIfAsked(this, this.sceneView);
		this.root.addView(this.sceneView, 0, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT));
	}

	/** The catalog of the game data, whose campaigns follow the edition the launcher is in. */
	private GameCatalog newCatalog() {
		final GameCatalog opened = new GameCatalog(this, this.ini, GameCatalog.dataKey(this.ini));
		opened.setEdition(this.preferences.getString(KEY_EDITION, LauncherKeys.EDITION_TFT));
		return opened;
	}

	/** Puts the games in the match log that are not there yet: the one just over, and one a stopped program left. */
	private void logGames() {
		final int chosen = this.preferences.getInt(KEY_LAUNCH_RACE, 0);
		final CampaignCatalog catalog = this.campaigns == null ? null : this.campaigns.catalog;
		final UnloggedGames unlogged = LaunchContract.unlogged(this);
		LauncherDisk.WORK.run(() -> {
			for (final GameResult result : unlogged.games()) {
				if (this.profiles.recordGame(result, chosen, catalog)) {
					unlogged.logged(result);
				}
			}
		});
	}

	/**
	 * After a game started from here: the page it was started from comes back, and a game that crashed closed
	 * unexpectedly. A game without a result was stopped from outside unless Android says it crashed.
	 */
	private void takeReturn() {
		final long launched = this.preferences.getLong(KEY_LAUNCHED, 0);
		if (launched == 0) {
			LaunchContract.dropResult(this);
			logGames();
			return;
		}
		this.returned = LaunchContract.takeResult(this);
		this.returnedUnexpectedly = this.returned == null ? LaunchContract.crashedSince(this, launched)
				: this.returned.crashed();
		this.returnedLaunched = launched;
		if ((this.returned != null) || this.returnedUnexpectedly) {
			// Late enough for the game's activity to be gone, so that what is still held is held by mistake.
			new Handler(Looper.getMainLooper()).postDelayed(() -> new Thread(() -> {
				System.gc();
				final Runtime runtime = Runtime.getRuntime();
				AndroidSessionLog.line(com.etheller.warsmash.launcher.ReportNotes.heapLine(
						runtime.totalMemory() - runtime.freeMemory(), runtime.maxMemory(),
						android.os.Debug.getNativeHeapAllocatedSize()));
			}, "heap-after-return").start(), 5000);
		}
		if ((this.returned != null) && this.returned.crashed()) {
			this.returned = null;
		}
		this.afterPrep = this.preferences.getInt(KEY_RETURN_PAGE, PAGE_HOME);
		if (this.afterPrep == PAGE_LAN) {
			// The game of the lobby is over: the session closes and the Join Game page shows.
			lan().gameEnded();
		}
		if ((this.returned != null) && "exit".equals(this.returned.result)) {
			this.afterPrep = PAGE_HOME;
		}
		else if ((this.returned == null) && !this.returnedUnexpectedly) {
			// A game stopped from outside brought no result: this is a fresh start of the launcher, not a return.
			this.afterPrep = PAGE_HOME;
		}
		this.campaignResult = null;
		if (CampaignResult.returnsToCampaign(this.returned)) {
			// As the Reforged campaign screen does, the mission's result comes first, over its campaign; both skins
			// share the flow and differ only in its look.
			this.campaignResult = this.returned;
			this.afterPrep = PAGE_MISSIONS;
		}
		final GameResult result = this.returned;
		logGames();
		this.returnDelta = null;
		this.returnData = null;
		this.returnDeltaOf = com.etheller.warsmash.launcher.Profiles.logs(result) ? result.profile : null;
		this.toasts.markDirty();
		final SharedPreferences.Editor editor = this.preferences.edit();
		if (!LaunchContract.hasResult(this)) {
			// A result the disk did not give or put aside is taken at the next start.
			editor.remove(KEY_LAUNCHED);
		}
		if (CampaignResult.returnsToCampaign(this.returned) && (this.returned.campaign >= 0)
				&& (this.preferences.getInt(KEY_CAMPAIGN, -1) != this.returned.campaign)) {
			// The result is of the campaign the game played, which a save loaded in the game may have changed.
			editor.putInt(KEY_CAMPAIGN, this.returned.campaign).remove(KEY_MISSION);
		}
		if (CampaignResult.returnsToCampaign(this.returned) && (this.returned.customCampaign != null)) {
			editor.putString(KEY_CUSTOM_CAMPAIGN, this.returned.customCampaign);
		}
		if ((this.returned != null) && "victory".equals(this.returned.result)
				&& LaunchRequest.SOURCE_CAMPAIGN.equals(this.returned.source)) {
			// The mission the victory opened is the one shown chosen.
			editor.remove(KEY_MISSION);
		}
		editor.apply();
	}

	/**
	 * What the game that just returned added to its profile, worked out once, when the campaigns are known. Its notices
	 * (a new tier, a new level, achievements) are put in the profile's file, where {@link ProfileToasts} takes them
	 * from. Null when the game gave nothing to tell of or the campaigns are not known yet.
	 */
	ProgressDelta returnDelta() {
		if ((this.returnDeltaOf != null) && (this.campaigns != null)) {
			final String name = this.returnDeltaOf;
			this.returnDeltaOf = null;
			final ProfileData data = ProfileData.load(this.profiles, name, this.campaigns, this.catalog.achievementDefs());
			final ProgressDelta delta = data.lastGameDelta();
			this.returnData = data;
			this.returnDelta = delta;
			if (delta != null) {
				for (final ProgressDelta.Toast toast : delta.toasts()) {
					data.progress.pending.add(toast.encode());
				}
				this.profiles.progressWriter(name, data.progress).run();
				this.toasts.markDirty();
			}
		}
		return this.returnDelta;
	}

	private boolean deltaRunning;
	private final java.util.List<Runnable> deltaWaiters = new java.util.ArrayList<>();

	/** Whether a returned game's gains are still to be worked out (or are being) before {@link #returnDelta()} is known. */
	boolean returnDeltaBusy() {
		return this.deltaRunning || ((this.returnDeltaOf != null) && (this.campaigns != null));
	}

	/**
	 * Works the returned game out on a background thread, as the profile's log may be long, then runs {@code then} on
	 * the interface thread; at once when there is nothing to work out.
	 */
	void returnDeltaThen(final Runnable then) {
		if (this.deltaRunning) {
			this.deltaWaiters.add(then);
			return;
		}
		if ((this.returnDeltaOf == null) || (this.campaigns == null)) {
			then.run();
			return;
		}
		final String name = this.returnDeltaOf;
		this.returnDeltaOf = null;
		this.deltaRunning = true;
		this.deltaWaiters.add(then);
		final GameCatalog.Campaigns known = this.campaigns;
		final com.etheller.warsmash.launcher.GameCatalog gameCatalog = this.catalog;
		new Thread(() -> {
			LauncherDisk.WORK.finish();
			// Waits for the catalog's worker, which may still be reading the campaigns: not for the interface thread.
			final com.etheller.warsmash.launcher.AchievementDefs defs = gameCatalog.achievementDefs();
			final ProfileData data = ProfileData.load(this.profiles, name, known, defs);
			final ProgressDelta delta = data.lastGameDelta();
			if (delta != null) {
				for (final ProgressDelta.Toast toast : delta.toasts()) {
					data.progress.pending.add(toast.encode());
				}
				this.profiles.progressWriter(name, data.progress).run();
			}
			runOnUiThread(() -> {
				this.returnData = data;
				this.returnDelta = delta;
				this.deltaRunning = false;
				if (delta != null) {
					this.toasts.markDirty();
				}
				final java.util.List<Runnable> waiting = new java.util.ArrayList<>(this.deltaWaiters);
				this.deltaWaiters.clear();
				for (final Runnable waiter : waiting) {
					waiter.run();
				}
			});
		}, "profile-delta").start();
	}

	/** The data of the profile whose game returned, as {@link #returnDelta()} read it. */
	ProfileData returnData() {
		return this.returnData;
	}

	/** The dialog a return brings, once the page it returns to is shown. */
	private void showReturnDialog() {
		final GameResult result = this.returned;
		final boolean unexpectedly = this.returnedUnexpectedly;
		this.returned = null;
		this.returnedUnexpectedly = false;
		if (unexpectedly) {
			final long launched = this.returnedLaunched;
			if (this.catalog == null) {
				this.dialogs.showMessage(getString(R.string.game_closed_title), getString(R.string.game_closed_plain));
			}
			else {
				// Only a game that saved has an autosave to point to; a melee game does not.
				this.catalog.saves(saves -> {
					boolean saved = false;
					if (saves != null) {
						for (final com.etheller.warsmash.launcher.GameCatalog.SaveEntry entry : saves) {
							saved |= entry.saved >= launched;
						}
					}
					this.dialogs.showMessage(getString(R.string.game_closed_title),
							getString(saved ? R.string.game_closed_line : R.string.game_closed_plain));
				});
			}
		}
		else if ((result != null) && (result.loadFailure != null)) {
			this.dialogs.showMessage(getString(R.string.game_cannot_load),
					this.loadPage.loadFailureText(result.loadFailure));
		}
		else if ((result != null) && result.failed()) {
			if ((result.issue != MapIssue.NONE) && (result.issue != MapIssue.MISSING)) {
				this.dialogs.showMessage(getString(R.string.game_not_started),
						this.customPage.issueText(result.issue, false));
			}
			else {
				// Said in plain words with what to do, the technical line below it, and the bug report offered.
				final String plain = result.dataFilesProblem()
						? NamedPlaces.gameFilesNotFound(this.homePage.glue("KEY_OPTIONS")) : NamedPlaces.gameNotStarted();
				this.dialogs.showQuestion(getString(R.string.game_not_started), plain + "\n\n" + result.failureText(),
						new CharSequence[] { this.dialogs.glueLabel("OK", getString(R.string.game_ok)),
							getString(R.string.options_report) },
						new Runnable[] { null, () -> this.optionsPage.showOptions(OptionsPage.TAB_DEV) }, null);
			}
		}
	}

	/**
	 * The skin the player chose, else the one that goes with the game data; Reforged only while the game data has its
	 * interface. A classic cache that Android cleared cannot tell, so the classic skin is used until the preparation
	 * finds out again.
	 */
	String chosenSkin() {
		return SkinChoice.resolve(this.preferences.getString(KEY_SKIN, null), SkinCache.hasReforged(this),
				SkinCache.hasForsaken(this));
	}

	@Override
	public void onWindowFocusChanged(final boolean hasFocus) {
		super.onWindowFocusChanged(hasFocus);
		if (hasFocus) {
			hideSystemBars();
		}
	}

	/** The window in pixels, which the game gets too; the board only has the shape of the design it was drawn on. */
	Point windowSize() {
		final View decor = getWindow().getDecorView();
		return (decor.getWidth() > 0) && (decor.getHeight() > 0) ? new Point(decor.getWidth(), decor.getHeight())
				: this.displaySize;
	}

	/** Where a view stands on the board. */
	Rect placeOf(final View view) {
		final Rect place = new Rect(0, 0, view.getWidth(), view.getHeight());
		this.root.offsetDescendantRectToMyCoords(view, place);
		return place;
	}

	/** The board is shown as large as the cut-outs and the corners of the screen leave room for, in both turns. */
	void fitScreenEdges(final View decor, final WindowInsets insets) {
		SystemBars.publishScreenEdges(decor, insets);
		final Point window = windowSize();
		final float height = Math.max(1, window.y);
		// The rail's captions and the portrait stay clear; the pages' rims may lie under a camera or a corner.
		final float size = ScreenEdges.current().pageSize(window.x / height, px(this.board.width) / height,
				px(this.board.height) / height, px(66) / height, px(30) / height, px(6) / height,
				px(18) / height);
		this.root.setScaleX(size);
		this.root.setScaleY(size);
	}

	private void hideSystemBars() {
		SystemBars.hide(getWindow().getDecorView());
	}

	@Override
	protected void onResume() {
		super.onResume();
		this.resumed = true;
		currentActivity = this;
		ProfileStorageAndroid.mirror(this.profiles);
		this.lanTickAt = SystemClock.uptimeMillis();
		this.lanClock.removeCallbacks(this.lanTick);
		this.lanClock.post(this.lanTick);
		for (final BackdropView backdrop : this.backdrops) {
			backdrop.play();
		}
		updateMusic();
		logMenuState();
		if (!this.launching && !this.checkingMap) {
			switch (this.shown) {
			case PAGE_CUSTOM:
				this.customPage.refresh();
				break;
			case PAGE_LOAD:
				this.loadPage.refresh();
				break;
			case PAGE_REPLAY:
				this.replayPage.refresh();
				break;
			case PAGE_CUSTOM_CAMPAIGNS:
				this.campaignPage.refresh();
				break;
			default:
				break;
			}
		}
	}

	/** What decides whether the menu moves and plays music, so that a bug report tells why one of them is missing. */
	private void logMenuState() {
		final File track = menuMusic();
		Log.i(TAG, "Menu: animated background option=" + this.preferences.getBoolean(KEY_ANIMATED, true)
				+ " system animations=" + systemAnimatorsEnabled() + " battery saver=" + powerSaving() + " scene renderer="
				+ (this.renderer != null) + "; music option=" + this.preferences.getBoolean(KEY_MUSIC, true)
				+ " track=" + (track == null ? "none in the skin cache" : track.getName()) + " playing="
				+ (this.music != null) + " page=" + this.shown);
	}

	@Override
	protected void onPause() {
		endTransition();
		this.resumed = false;
		this.lanClock.removeCallbacks(this.lanTick);
		if (currentActivity == this) {
			currentActivity = null;
		}
		for (final BackdropView backdrop : this.backdrops) {
			backdrop.stop();
		}
		stopMusic();
		super.onPause();
	}

	/** The original menu music plays while the launcher shows a page and the Menu music box is on (Prep is silent). */
	void updateMusic() {
		final File track = menuMusic();
		final boolean wanted = this.resumed && (this.shown != PAGE_PREP) && !this.goingOn && (track != null)
				&& this.preferences.getBoolean(KEY_MUSIC, true);
		if (!wanted) {
			stopMusic();
			return;
		}
		if (this.music != null) {
			if (track.equals(this.musicTrack)) {
				return;
			}
			stopMusic();
		}
		final MediaPlayer player = new MediaPlayer();
		this.music = player;
		this.musicTrack = track;
		try {
			player.setDataSource(track.getAbsolutePath());
			player.setLooping(true);
			// The engine's music volume (40 of 100 unless the player changed it).
			final float volume = Math.max(0, Math.min(100, new EngineSettings(this).number("musicVolume", 40))) / 100f;
			player.setVolume(volume, volume);
			player.setOnPreparedListener(prepared -> {
				if (this.music == prepared) {
					prepared.start();
				}
			});
			player.setOnErrorListener((failed, what, extra) -> {
				Log.w(TAG, "The menu music cannot play: " + what + "/" + extra);
				stopMusic();
				return true;
			});
			player.prepareAsync();
		}
		catch (final IOException | RuntimeException e) {
			Log.w(TAG, "The menu music cannot play", e);
			stopMusic();
		}
	}

	/** Reign of Chaos has its own main screen music; without it the expansion's plays. */
	private File menuMusic() {
		if (this.cache == null) {
			return null;
		}
		final File roc = this.cache.file(SkinArt.MUSIC_ROC);
		if ("roc".equals(this.preferences.getString(KEY_EDITION, "tft")) && roc.isFile()) {
			return roc;
		}
		final File tft = this.cache.file(SkinArt.MUSIC);
		return tft.isFile() ? tft : null;
	}

	private void stopMusic() {
		if (this.music != null) {
			try {
				this.music.release();
			}
			catch (final RuntimeException e) {
				Log.w(TAG, "Unable to release the menu music", e);
			}
			this.music = null;
		}
	}

	@Override
	protected void onDestroy() {
		this.backups.launcherClosed();
		stopMusic();
		if (this.clicks != null) {
			this.clicks.release();
			this.clicks = null;
			LauncherKit.clicks = null;
		}
		this.cancelled[0] = true;
		if (this.catalog != null) {
			this.catalog.close();
		}
		super.onDestroy();
	}

	@Override
	public boolean dispatchKeyEvent(final android.view.KeyEvent event) {
		return this.optionsPage.hotkeys.handleKey(event) || super.dispatchKeyEvent(event);
	}

	@Override
	@SuppressWarnings("deprecation")
	public void onBackPressed() {
		goBack();
	}

	private void goBack() {
		if (this.launching || (this.goingOn && this.checkingMap)) {
			return;
		}
		if (this.dialogs.dialog != null) {
			this.dialogs.goBack();
		}
		else if (this.shown == PAGE_MAPS) {
			this.mapsPage.back();
		}
		else if ((this.shown == PAGE_MISSIONS) && (this.campaignResult != null)) {
			this.campaignResult = null;
			this.campaignPage.showMissions();
		}
		else if (this.shown == PAGE_MISSIONS) {
			this.campaignPage.showCampaignList();
		}
		else if ((this.shown == PAGE_LAN) && lan().inSession()) {
			// A lobby is left with its own button, which asks a host once more.
			this.lobbyPage.leave();
		}
		else if ((this.shown == PAGE_PROFILE) && this.profilePage.leaveList()) {
			return;
		}
		else if (LauncherPages.back(this.shown) != LauncherPages.NONE) {
			showPage(LauncherPages.back(this.shown));
		}
		else if (this.shown == PAGE_HOME) {
			this.dialogs.showExit();
		}
		else {
			finishAfterTransition();
		}
	}

	@Override
	public boolean dispatchTouchEvent(final MotionEvent event) {
		if (this.launching) {
			return true;
		}
		final int action = event.getActionMasked();
		final PointerEvent.Action told;
		switch (action) {
		case MotionEvent.ACTION_DOWN:
		case MotionEvent.ACTION_POINTER_DOWN:
			told = PointerEvent.Action.DOWN;
			break;
		case MotionEvent.ACTION_UP:
		case MotionEvent.ACTION_POINTER_UP:
			// A hand the system has found out about since.
			told = (event.getFlags() & MotionEvent.FLAG_CANCELED) != 0 ? PointerEvent.Action.CANCEL
					: PointerEvent.Action.UP;
			break;
		case MotionEvent.ACTION_MOVE:
			told = PointerEvent.Action.MOVE;
			break;
		case MotionEvent.ACTION_CANCEL:
			told = PointerEvent.Action.CANCEL;
			break;
		default:
			return super.dispatchTouchEvent(event);
		}
		// The system ends the gesture of all fingers at once.
		final int finger = action == MotionEvent.ACTION_CANCEL ? this.firstFinger.first()
				: event.getPointerId(event.getActionIndex());
		switch (this.firstFinger.take(told, finger, action == MotionEvent.ACTION_DOWN)) {
		case FIRST: {
			final int index = event.findPointerIndex(this.firstFinger.first());
			return (index < 0) || dispatchAs(event, MotionEvent.ACTION_MOVE, index);
		}
		case CANCEL:
			return dispatchAs(event, MotionEvent.ACTION_CANCEL, event.getActionIndex());
		case NOTHING:
			return true;
		default:
			return super.dispatchTouchEvent(event);
		}
	}

	/** Passes on what one finger of the event does, as the only one there is. */
	private boolean dispatchAs(final MotionEvent event, final int action, final int index) {
		final MotionEvent one = MotionEvent.obtain(event.getDownTime(), event.getEventTime(), action, event.getX(index),
				event.getY(index), event.getMetaState());
		one.setSource(event.getSource());
		final boolean taken = super.dispatchTouchEvent(one);
		one.recycle();
		return taken;
	}

	/** The glue click sounds of the skin's art, loaded once the art is prepared. */
	private void loadClicks() {
		if ((this.clicks != null) || (this.cache == null) || !this.cache.file(SkinArt.CLICK).isFile()) {
			return;
		}
		this.clicks = new SoundPool.Builder().setMaxStreams(2)
				.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
						.setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
				.build();
		this.click = this.clicks.load(this.cache.file(SkinArt.CLICK).getAbsolutePath(), 1);
		this.bigClick = this.cache.file(SkinArt.CLICK_BIG).isFile()
				? this.clicks.load(this.cache.file(SkinArt.CLICK_BIG).getAbsolutePath(), 1)
				: this.click;
		LauncherKit.clicks = main -> {
			if (this.clicks != null) {
				this.clicks.play(main ? this.bigClick : this.click, 1, 1, 1, 0, 1);
			}
		};
	}

	int px(final float design) {
		return Math.round(design * this.scale);
	}

	static final String HINT_TAG = "launcher-hint";

	void setPage(final FrameLayout view, final int kind) {
		setPage(view, kind, false);
	}

	/**
	 * A black screen in place of the missions page while a mission's result is made ready, or while the mission after a
	 * cinematic is started.
	 */
	void showBlack(final boolean nextMission) {
		// The other pages read the skin's art with their rail, which this one has not.
		this.art = new SkinCache.Art(this.cache);
		final FrameLayout black = new FrameLayout(this);
		black.setBackgroundColor(Color.BLACK);
		setPage(black, PAGE_MISSIONS, nextMission);
	}

	/** The mission after a cinematic cannot start: its campaign's page shows, for the message that tells why. */
	void stopGoingOn() {
		if (this.goingOn) {
			this.goingOn = false;
			this.campaignResult = null;
			this.campaignPage.showMissions();
		}
	}

	private void setPage(final FrameLayout view, final int kind, final boolean nextMission) {
		this.goingOn = nextMission;
		for (final BackdropView backdrop : this.backdrops) {
			backdrop.stop();
		}
		this.backdrops = this.building;
		this.building = new ArrayList<>();
		final View previous = this.page;
		this.page = view;
		if ((this.shown == PAGE_LAN) && (kind != PAGE_LAN) && (lanModel != null)) {
			lanModel.pageHidden();
		}
		this.shown = kind;
		if (kind != PAGE_MAPS) {
			this.mapsPage.release();
		}
		// Preparing the skin comes before the page a game returns to, and keeps its result for it.
		if ((kind != PAGE_MISSIONS) && (kind != PAGE_PREP)) {
			this.campaignResult = null;
		}
		this.generation++;
		// A tip belongs to the page it was shown on.
		for (int i = this.root.getChildCount() - 1; i >= 0; i--) {
			if (HINT_TAG.equals(this.root.getChildAt(i).getTag())) {
				this.root.removeViewAt(i);
			}
		}
		final int at = previous != null ? this.root.indexOfChild(previous) + 1 : this.sceneView != null ? 1 : 0;
		this.root.addView(view, at, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT));
		if (previous != null) {
			if (ValueAnimator.areAnimatorsEnabled()) {
				view.setAlpha(0);
				view.animate().alpha(1).setDuration(PAGE_FADE_MILLIS).withEndAction(() -> this.root.removeView(previous));
			}
			else {
				this.root.removeView(previous);
			}
		}
		loadClicks();
		this.toasts.poke();
		if (this.resumed) {
			for (final BackdropView backdrop : this.backdrops) {
				backdrop.play();
			}
		}
		for (int i = 0; i < GlueBackdropRenderer.LAYERS; i++) {
			showScene(i, this.buildingScenes[i], this.buildingSceneViews[i]);
			this.buildingScenes[i] = null;
			this.buildingSceneViews[i] = null;
		}
		updateMusic();
	}

	/** Asks the renderer for a layer's scene; the view's still gives way when the scene is drawn. */
	void showScene(final int layer, final GlueBackdropRenderer.Request request, final BackdropView view) {
		this.shownScenes[layer] = request != null ? request.id() : 0;
		this.sceneViews[layer] = view;
		if (this.renderer != null) {
			this.renderer.show(layer, request);
		}
	}

	void showAfterPrep() {
		final int next = this.afterPrep;
		this.afterPrep = PAGE_HOME;
		this.prepPage.prepDone = 0;
		this.prepPage.prepTotal = 0;
		showPage(next);
		if (this.returnedUnexpectedly || (this.returned != null)) {
			showReturnDialog();
		}
		showSessionLogNotice();
	}

	/** Once: the session logs are on by default, so the player is told what they keep and where to turn them off. */
	private void showSessionLogNotice() {
		if (this.goingOn || this.preferences.getBoolean(KEY_SESSION_LOG_NOTICE, false)) {
			return;
		}
		this.preferences.edit().putBoolean(KEY_SESSION_LOG_NOTICE, true).apply();
		if (AndroidSessionLog.enabled(this)) {
			this.dialogs.showQuestion(getString(R.string.session_logs_notice_title),
					NamedPlaces.sessionLogNotice(this.homePage.glue("KEY_OPTIONS")),
					new CharSequence[] { this.dialogs.glueLabel("OK", getString(R.string.game_ok)) },
					new Runnable[] { null }, null);
		}
	}

	void showPage(final int kind) {
		switch (kind) {
		case PAGE_OPTIONS:
			this.optionsPage.showOptions(this.optionsPage.optionsTab);
			break;
		case PAGE_CAMPAIGN:
			this.campaignPage.showCampaign();
			break;
		case PAGE_CUSTOM_CAMPAIGNS:
			this.campaignPage.showCustomCampaigns();
			break;
		case PAGE_MISSIONS:
			this.campaignPage.showMissions();
			break;
		case PAGE_CUSTOM:
			this.customPage.showCustom();
			break;
		case PAGE_MAPS:
			this.mapsPage.open();
			break;
		case PAGE_LOAD:
			this.loadPage.showLoad();
			break;
		case PAGE_REPLAY:
			this.replayPage.showReplays();
			break;
		case PAGE_PROFILE:
			this.profilePage.showOpenTab();
			break;
		case PAGE_PROFILE_MATCHES:
			this.profilePage.showTab(ProfileSummaryPage.TAB_MATCHES);
			break;
		case PAGE_LAN:
			this.lanPage.showLan();
			break;
		default:
			this.homePage.showHome();
			break;
		}
	}

	boolean animated() {
		return this.preferences.getBoolean(KEY_ANIMATED, true) && backdropMayMove();
	}

	/**
	 * The recordings and the live scene behind the pages are no animators. Battery Saver switches the animators off for
	 * the whole system, which must not freeze the background of a player who kept the option on; only the player's own
	 * "remove animations" (an animator scale of 0) keeps it still.
	 */
	private boolean backdropMayMove() {
		return BackdropMotion.mayMove(systemAnimatorsEnabled(), powerSaving(), animatorScale());
	}

	boolean systemAnimatorsEnabled() {
		return ValueAnimator.areAnimatorsEnabled();
	}

	boolean powerSaving() {
		final PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
		return (power != null) && power.isPowerSaveMode();
	}

	private float animatorScale() {
		return Settings.Global.getFloat(getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
	}

	/**
	 * A page's original scene over the whole board, its picture placed so that its subject stands in the free area
	 * right of the rail: its recording when the game data has one and animations are on, else the live 3D scene drawn
	 * behind the page once it is loaded, with the first frame (or the stand-in) until then.
	 */
	BackdropView sceneBackdrop(final String scene, final Drawable stand, final int layer, final String skinField,
			final String fallbackField, final FogSettings fog, final int fogVersion) {
		return sceneBackdrop(scene, stand, layer, skinField, fallbackField, fog, fogVersion, null);
	}

	/** @param campaign the custom campaign whose files hold the scene's model, or null for a model of the game data */
	BackdropView sceneBackdrop(final String scene, final Drawable stand, final int layer, final String skinField,
			final String fallbackField, final FogSettings fog, final int fogVersion, final File campaign) {
		final LauncherBoard b = this.board;
		final String recorded = this.art.sceneName(scene);
		final Bitmap still = this.art.poster(scene);
		final float aspect = still != null ? still.getWidth() / (float) still.getHeight()
				: CampaignChoice.RECORDING_ASPECT;
		final ScenePlacement placed = ScenePlacement.onBoard(recorded, b, aspect);
		final RectF place = new RectF(px(placed.x), px(placed.y), px(placed.x + placed.w), px(placed.y + placed.h));
		final Drawable shown = still != null ? new LauncherKit.PlacedDrawable(still, place) : stand;
		final BackdropView view = new BackdropView(this, shown, animated() ? this.art.recording(scene) : null, place);
		this.building.add(view);
		if (!view.hasRecording() && animated() && (this.renderer != null)) {
			// The live scene is placed as its recording would be.
			final ScenePlacement live = ScenePlacement.onBoard(recorded, b, CampaignChoice.RECORDING_ASPECT);
			final Rectangle clip = glRect(0, 0, b.width, b.height);
			this.buildingScenes[layer] = new GlueBackdropRenderer.Request(++this.sceneRequests, skinField,
					fallbackField, fog, fogVersion, this.art.reforged(), glRect(live.x, live.y, live.w, live.h), clip)
							.inCampaign(campaign);
			this.buildingSceneViews[layer] = view;
		}
		return view;
	}

	/** A page backdrop that has only a recording: its first frame stays where it cannot move. */
	BackdropView recordedBackdrop(final String scene, final Drawable stand) {
		final LauncherBoard b = this.board;
		final Bitmap still = this.art.poster(scene);
		final float aspect = still != null ? still.getWidth() / (float) still.getHeight()
				: CampaignChoice.RECORDING_ASPECT;
		final ScenePlacement placed = ScenePlacement.onBoard(this.art.sceneName(scene), b, aspect);
		final RectF place = new RectF(px(placed.x), px(placed.y), px(placed.x + placed.w), px(placed.y + placed.h));
		final BackdropView view = new BackdropView(this,
				still != null ? new LauncherKit.PlacedDrawable(still, place) : stand,
				animated() ? this.art.recording(scene) : null, place);
		this.building.add(view);
		return view;
	}

	/** The art in the look the next page is drawn with, read before a change of the menu picture began. */
	private SkinCache.Art readyArt;
	/** Whether that art is being read; a second tap meanwhile does nothing. */
	private boolean readingArt;

	/** The art for a page: the one read ahead where it has the look asked for. */
	SkinCache.Art newArt() {
		final SkinCache.Art made = new SkinCache.Art(this.cache);
		final SkinCache.Art ready = this.readyArt;
		if ((ready != null) && ready.of(this.cache, made.forsaken())) {
			this.readyArt = null;
			return ready;
		}
		return made;
	}

	/** The game's recorded change to a main menu picture, over whatever page is shown; only one at a time. */
	private BackdropTransition transition;

	/**
	 * @param swap changes the picture; run once the recording covers the screen, or at once where there is no
	 *             recording to play (classic skin, data without it, movement off)
	 */
	void changeScene(final MenuScene to, final String[] pictures, final Runnable swap) {
		if (this.readingArt) {
			return;
		}
		if (this.transition != null) {
			this.transition.skip();
			return;
		}
		final File recording = this.cache.file(SkinArt.transitionFile(to));
		if (!this.art.reforged() || !animated() || !recording.isFile()) {
			swap.run();
			return;
		}
		final boolean toForsaken = this.art.offersForsaken() && (to == MenuScene.FORSAKEN);
		if (toForsaken == this.art.forsaken()) {
			startTransition(recording, to, swap);
			return;
		}
		// The other look's pictures are large: reading them while the change plays or at its swap would stall it.
		final SkinCache.Art next = new SkinCache.Art(this.cache, toForsaken);
		final java.util.Collection<String> drawn = this.art.drawn();
		final int generation = this.generation;
		this.readingArt = true;
		new Thread(() -> {
			next.preload(drawn, pictures);
			runOnUiThread(() -> {
				this.readingArt = false;
				// Left or rebuilt meanwhile: nothing changes.
				if ((generation == this.generation) && !isFinishing() && !isDestroyed()) {
					this.readyArt = next;
					startTransition(recording, to, swap);
				}
			});
		}, "launcher-look").start();
	}

	private void startTransition(final File recording, final MenuScene to, final Runnable swap) {
		this.transition = new BackdropTransition(this, recording, to, swap, () -> {
			this.transition = null;
			this.readyArt = null;
		});
		this.transition.start(this.root);
	}

	/** Ends a running change at once: its picture is changed and nothing of it stays. */
	private void endTransition() {
		if (this.transition != null) {
			this.transition.skip();
		}
	}

	/** A campaign's background model skin field in the edition the campaign list is shown for. */
	String backdropField(final String background) {
		return CampaignChoice.backdropField(background,
				this.preferences.getString(KEY_EDITION, LauncherKeys.EDITION_TFT));
	}

	/** A place of the board in the scene surface's pixels, counted from its bottom as GL counts. */
	private Rectangle glRect(final float x, final float y, final float w, final float h) {
		return new Rectangle(px(x), px(this.board.height) - px(y + h), px(w), px(h));
	}

	void openEntry(final int entry) {
		if (entry == RAIL_OPTIONS) {
			this.optionsPage
					.showOptions(this.shown == PAGE_OPTIONS ? this.optionsPage.optionsTab : OptionsPage.TAB_GENERAL);
		}
		else if (entry == RAIL_CAMPAIGN) {
			this.campaignPage.showCampaign();
		}
		else if (entry == RAIL_CUSTOM_CAMPAIGNS) {
			this.campaignPage.showCustomCampaigns();
		}
		else if (entry == RAIL_LOAD) {
			this.loadPage.showLoad();
		}
		else if (entry == RAIL_REPLAY) {
			this.replayPage.showReplays();
		}
		else if (entry == RAIL_LAN) {
			this.lanPage.showLan();
		}
		else if (entry == RAIL_CUSTOM) {
			// Maps added to the folders since the list was read are found by reading it again.
			this.customPage.forget();
			this.customPage.showCustom();
		}
	}

	/**
	 * Starts a game in the engine; the launcher comes back when it ends, on the page given. A map the engine cannot
	 * play is refused here, before the engine is started.
	 */
	void launchGame(final LaunchRequest request, final int returnPage) {
		// Only one game runs at a time: this is where every page's start action ends up.
		final LaunchGuard.Blocked blocked = LaunchGuard.check(request);
		if (blocked != null) {
			stopGoingOn();
			this.lanPage.showBlocked(blocked, () -> launchGame(request, returnPage));
			return;
		}
		if (this.launching || this.checkingMap || isFinishing()) {
			return;
		}
		final GameCatalog asked = this.catalog;
		if (!request.needsCheck() || (asked == null)) {
			beginLaunch(request, returnPage);
			return;
		}
		this.checkingMap = true;
		asked.launchCheck(request, check -> {
			this.checkingMap = false;
			if (isFinishing()) {
				return;
			}
			if (check == null) {
				// the catalog was closed during the check: the lobby must not wait for a game that never starts
				if (request.lan) {
					lan().launchFailed();
				}
				stopGoingOn();
			}
			else if (check.ready()) {
				beginLaunch(request, returnPage);
			}
			else if (request.lan) {
				lan().launchRefused(check.issue);
			}
			else if (check.gone || check.changed) {
				stopGoingOn();
				launchAnew(request, returnPage, check.gone);
			}
			else {
				stopGoingOn();
				this.dialogs.showMessage(getString(R.string.game_not_started),
						this.customPage.issueText(check.issue, false));
			}
		});
	}

	/**
	 * The file of a list's entry is gone or another one since the list was read: the list is read again, and what was
	 * started is started as the list has it now, or the reason told why it cannot be.
	 */
	private void launchAnew(final LaunchRequest request, final int returnPage, final boolean gone) {
		if (request.saveFile != null) {
			this.loadPage.launchAnew(request.saveFile);
		}
		else if (request.replayFile != null) {
			this.replayPage.launchAnew(request.replayFile, returnPage);
		}
		else if (request.customMap != null) {
			this.customPage.launchAnew(gone);
		}
		else {
			this.campaigns = null;
			if (this.shown == PAGE_MISSIONS) {
				this.campaignPage.showMissions();
			}
			this.dialogs.showMessage(getString(R.string.game_not_started),
					this.customPage.issueText(MapIssue.MISSING, false));
		}
	}

	private void beginLaunch(final LaunchRequest request, final int returnPage) {
		final LaunchGuard.Blocked blocked = LaunchGuard.check(request);
		if (blocked != null) {
			stopGoingOn();
			this.lanPage.showBlocked(blocked, () -> launchGame(request, returnPage));
			return;
		}
		// A second tap while the first one starts the game would start another game in the same process.
		if (this.launching || isFinishing()) {
			return;
		}
		this.launching = true;
		stopMusic();
		request.profile = this.profiles.current();
		request.edition = this.preferences.getString(KEY_EDITION, LauncherKeys.EDITION_TFT);
		request.skin = SkinArt.gameSkin(chosenSkin());
		if (SkinArt.REFORGED_SKIN.equals(request.skin)) {
			request.portrait = this.profiles.portrait(request.profile) + 1;
		}
		final Intent intent = new Intent(this, AndroidLauncher.class);
		LaunchContract.put(intent, request);
		final SharedPreferences.Editor editor = this.preferences.edit().putInt(KEY_RETURN_PAGE, returnPage);
		if ((request.saveFile != null) && (request.campaign >= 0)) {
			// A campaign mission's save ends on its campaign's result, over that campaign as a mission started from
			// its list does.
			editor.putInt(KEY_CAMPAIGN, request.campaign);
			if (request.customCampaign != null) {
				editor.putString(KEY_CUSTOM_CAMPAIGN, request.customCampaign);
			}
			if (request.mission >= 0) {
				editor.putInt(KEY_MISSION, request.mission);
			}
			else {
				editor.remove(KEY_MISSION);
			}
		}
		editor.apply();
		// What was pressed before is in the files before the game starts, which may end by a crash.
		LauncherDisk.WORK.run(() -> {
			// One that could not be put aside when the last game returned is not lost to the next game's.
			LaunchContract.takeResult(this);
			intent.putExtra(LaunchContract.EXTRA_TOKEN, LaunchContract.newToken(this));
			AndroidStore.written(getSharedPreferences(Profiles.ENGINE_PREFERENCES, MODE_PRIVATE));
			AndroidStore.written(this.preferences);
			return null;
		}, nothing -> {
			if (isFinishing() || isDestroyed()) {
				return;
			}
			// Only now: a launcher left before this has started no game that could have crashed.
			this.preferences.edit().putLong(KEY_LAUNCHED, System.currentTimeMillis()).apply();
			startActivity(intent);
			finish();
			cutTo();
		});
	}

	/**
	 * The engine's loading screen takes the whole screen at once: the window animation would slide it in over the
	 * launcher's menu, which then shows beside the loading art.
	 */
	private void cutTo() {
		overridePendingTransition(0, 0);
	}

	@Override
	protected void onActivityResult(final int requestCode, final int resultCode, final Intent data) {
		super.onActivityResult(requestCode, resultCode, data);
		if ((resultCode != RESULT_OK) || (data == null) || (data.getData() == null)) {
			return;
		}
		if (requestCode == CustomContentActions.REQUEST_FOLDER) {
			this.customContent.folderChosen(data);
		}
		else if (requestCode == CustomContentActions.REQUEST_MAP) {
			this.customContent.mapChosen(data.getData());
		}
		else if (requestCode == BackupActions.REQUEST_SAVE) {
			this.backups.save(data.getData());
		}
		else if (requestCode == BackupActions.REQUEST_RESTORE) {
			this.backups.askRestore(data.getData());
		}
	}

	@Override
	public void onRequestPermissionsResult(final int requestCode, final String[] permissions,
			final int[] grantResults) {
		super.onRequestPermissionsResult(requestCode, permissions, grantResults);
		if (requestCode == CustomContentActions.REQUEST_STORAGE) {
			this.customContent.storageAnswered();
		}
	}

	/** The engine configuration was changed by the launcher (the content folder): it is read again with the catalog. */
	void reloadContent() {
		if (isDestroyed()) {
			// onDestroy closed the catalog; a new one would keep its thread and the game data open
			return;
		}
		final File iniFile = SkinCache.iniFile(this);
		try {
			this.ini = AndroidLauncher.loadWarsmashIni(iniFile);
			LauncherLanguage.useData(this.ini);
		}
		catch (final IOException e) {
			Log.e(TAG, "Unable to read " + iniFile, e);
			return;
		}
		this.lanChecksumAsked = false;
		final GameCatalog old = this.catalog;
		this.catalog = newCatalog();
		if (old != null) {
			old.close();
		}
		this.customPage.forget();
		this.campaigns = null;
	}

	void openGameData() {
		openGameData(false);
	}

	/** @param importFile the data window asks for a package to import at once */
	void openGameData(final boolean importFile) {
		if (isFinishing()) {
			// A second tap before this window is gone would open the data folder window twice.
			return;
		}
		final Intent intent = new Intent(this, DataFolderActivity.class);
		intent.putExtra(DataFolderActivity.EXTRA_OPEN, true);
		intent.putExtra(DataFolderActivity.EXTRA_IMPORT_FILE, importFile);
		startActivity(intent);
		finish();
	}
}
