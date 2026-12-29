package com.etheller.warsmash.android;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.UriPermission;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.format.Formatter;
import android.text.style.ForegroundColorSpan;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.etheller.warsmash.datasources.FolderIndexStore;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.launcher.DataContentCheck;
import com.etheller.warsmash.launcher.DataFolderCheck;
import com.etheller.warsmash.launcher.DataManifest;
import com.etheller.warsmash.launcher.DataPackage;
import com.etheller.warsmash.launcher.GameArtSource;
import com.etheller.warsmash.launcher.GameImport;
import com.etheller.warsmash.launcher.GameImportRunner;
import com.etheller.warsmash.launcher.GamePointer;
import com.etheller.warsmash.launcher.GameSetup;
import com.etheller.warsmash.launcher.GameSetupText;
import com.etheller.warsmash.launcher.PackerSetup;
import com.etheller.warsmash.launcher.LauncherKeys;
import com.etheller.warsmash.launcher.LauncherSettingsMirror;
import com.etheller.warsmash.launcher.SetupClock;
import com.etheller.warsmash.launcher.SetupWindow;
import com.etheller.warsmash.launcher.SetupWindows;
import com.etheller.warsmash.launcher.SkinArt;
import com.etheller.warsmash.launcher.SkinChoice;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.launcher.StorageTree;

/**
 * Lets the player choose the folder with the game data before the engine starts, and writes the engine configuration
 * for it. Once a saved folder holds valid data the window is skipped and the launcher opens at once; the "Game data"
 * app shortcut (or the {@link #EXTRA_OPEN} extra) opens it again.
 */
public class DataFolderActivity extends Activity {
	static final String EXTRA_OPEN = "openLauncher";
	/** With {@link #EXTRA_OPEN}: the window opens the choice of a package to import. */
	static final String EXTRA_IMPORT_FILE = "importFile";
	private static final String TAG = "Warsmash";
	private static final String PREFERENCES = "launcher";
	private static final String KEY_DATA_FOLDER = "dataFolder";
	private static final String INI_TEMPLATE = "warsmash-template.ini";
	private static final int REQUEST_FOLDER = 1;
	private static final int REQUEST_ZIP = 2;
	private static final int REQUEST_STORAGE = 3;
	private static final int REQUEST_NOTIFICATIONS = 4;
	/** The unreadable files named in the status; the count is always whole. */
	private static final int UNREADABLE_NAMES = 3;
	/** A chosen folder as large as a whole storage is not walked to its end. */
	private static final int MAX_WALKED_FILES = 200_000;
	private static final long PROGRESS_MILLIS = 250;

	static final int GOLD = Color.rgb(0xE8, 0xC7, 0x6A);
	static final int BRONZE = Color.rgb(0x73, 0x59, 0x0A);
	static final int BRONZE_INNER = Color.rgb(0x46, 0x41, 0x2D);
	static final int TEXT = Color.rgb(0xEC, 0xE3, 0xCF);
	static final int TEXT_DIM = Color.rgb(0xA9, 0xA1, 0x90);
	private static final int DISABLED = Color.rgb(0x5C, 0x5A, 0x52);
	static final int GREEN = Color.rgb(0x8F, 0xD4, 0x9E);
	static final int RED = Color.rgb(0xE2, 0x9A, 0x9A);

	private enum Status {
		WAITING, RESTORE_ACCESS, CHECKING, FOUND, FOUND_UNREADABLE, FOUND_INCOMPLETE, MISSING, NEEDS_ACCESS, GONE, UNREADABLE, WRITE_FAILED, IMPORTING,
		IMPORT_FAILED, PICK_FAILED, MOVED,
		/** An older game (its MPQ archives), which the game data is made from on this device. */
		OLD_GAME
	}

	enum Look {
		NEXT, NORMAL, DISABLED, IN_USE
	}

	/**
	 * Gate layout in design pixels: the tablet board is 2960 x 1848, the phone board 1600 x 720; the panel keeps these
	 * proportions on any screen.
	 */
	static final class Board {
		final boolean tablet;
		final float width, height;
		final float panelW, panelH, inner;
		final float logo, logoY, titleGap, title;
		final float fieldY, fieldH, path;
		final float halfY, buttonH, half, gap, buttonText;
		final float statusY, statusH, statusPad, icon, iconGap, statusTitle, statusDetail, action;
		final float bottomY;

		Board(final boolean tablet) {
			this.tablet = tablet;
			if (tablet) {
				this.width = 2960;
				this.height = 1848;
				this.panelW = 1840;
				this.panelH = 1120;
				this.inner = 96;
				this.logo = 120;
				this.logoY = 64;
				this.titleGap = 40;
				this.title = 60;
				this.fieldY = 256;
				this.fieldH = 104;
				this.path = 34;
				this.halfY = 392;
				this.buttonH = 112;
				this.half = 808;
				this.gap = 32;
				this.buttonText = 36;
				this.statusY = 544;
				this.statusH = 232;
				this.statusPad = 38;
				this.icon = 88;
				this.iconGap = 36;
				this.statusTitle = 40;
				this.statusDetail = 28;
				this.action = 560;
				this.bottomY = 944;
			}
			else {
				this.width = 1600;
				this.height = 720;
				this.panelW = 1568;
				this.panelH = 688;
				this.inner = 40;
				this.logo = 64;
				this.logoY = 28;
				this.titleGap = 24;
				this.title = 40;
				this.fieldY = 140;
				this.fieldH = 80;
				this.path = 24;
				this.halfY = 236;
				this.buttonH = 96;
				this.half = 732;
				this.gap = 24;
				this.buttonText = 28;
				this.statusY = 348;
				this.statusH = 156;
				this.statusPad = 22;
				this.icon = 60;
				this.iconGap = 20;
				this.statusTitle = 28;
				this.statusDetail = 19;
				this.action = 420;
				this.bottomY = 568;
			}
		}
	}

	/**
	 * An import of a data package into the app folder. It runs on its own thread and outlives the window, which Android
	 * makes again when the screen turns over; the window that shows reads its progress.
	 */
	private static final class ImportJob implements DataPackage.Progress {
		final String name;
		volatile long bytes;
		volatile long totalBytes;
		volatile int files;
		volatile int totalFiles;
		volatile boolean opened;
		volatile boolean cancelled;
		volatile boolean finished;
		volatile DataPackage.ImportException failure;
		/** What the package says of itself, once it is read. */
		volatile String summary;
		/** The folder the package went into, which is the one in use for a graphics set or a language pack. */
		volatile File target;

		ImportJob(final String name) {
			this.name = name;
		}

		@Override
		public void update(final long bytes, final long totalBytes, final int files, final int totalFiles) {
			this.bytes = bytes;
			this.totalBytes = totalBytes;
			this.files = files;
			this.totalFiles = totalFiles;
		}
	}

	/** The package is read through a source; a picked document is opened again on the import's thread. */
	private interface PackageSource {
		DataPackage open() throws IOException;
	}

	private static volatile ImportJob importJob;

	/** Whether a data package is being written into the game data. */
	static boolean importingPackage() {
		final ImportJob job = importJob;
		return (job != null) && !job.finished;
	}

	private final Handler handler = new Handler(Looper.getMainLooper());
	private final Runnable importWatch = this::watchImport;
	private UpdatePrompt updatePrompt;
	/** The bar of the gate's stages that nothing measures: looking through the device, opening a package. */
	private final SetupClock stageClock = new SetupClock();
	/** The first window's work on a CASC game: describe it, check a sample, write the pointer. */
	private final GameSetup gameSetup = new GameSetup(new PackerSetup(line -> {
		Log.i(TAG, line);
		final GameImportRunner building = GameImportService.existing();
		if (building != null) {
			building.flow.log(line);
		}
	}));
	private final Runnable setupWatch = this::watchSetup;
	/** 0 when idle; 1 while the folder is described; 2 while the pointer is made. */
	private int setupStage;
	/** A folder the player just chose: when it holds a game, the window that shows it opens by itself. */
	private boolean setupPending;
	/** The art of the installed game the windows draw with, and whether it was looked for. */
	private SkinCache.Art installedArt;
	private boolean installedArtLooked;
	/** The art of the game that was found, made from it in the background while the first windows show. */
	private SkinCache foundCache;
	private SkinCache.Art foundArt;
	private String foundArtKey = "";
	private File dataFolder;
	private File chosenFolder;
	private boolean writeFailed;
	private float scale;
	private Board board;
	/** The windows of the import, over the gate while a game is looked at, checked or built. */
	private SetupPanel setupPanel;
	/** The older game the chosen folder holds, and its archives, or null. */
	private File oldGame;
	private List<File> oldGameArchives = Collections.emptyList();
	private DataFolderCheck.Kind kind = DataFolderCheck.Kind.NONE;
	private int checks;
	private boolean appHasData;
	private String zip;
	/** A data package lying in the chosen folder, which Import ZIP takes without asking. */
	private File packageZip;
	private boolean unreadable;
	/** The files of the chosen folder the game cannot read, when it could be walked. */
	private DataFolderCheck.Readability readability;
	private String description;
	/** What the found data lacks of scripts and maps; empty for complete data. */
	private List<DataContentCheck.Problem> contentProblems = Collections.emptyList();
	/** The state the first check is in while the folder is searched. */
	private Status gateChecking;
	/** 0 when the saved game is where it was; 1 when the pointer says it moved; 2 when its files cannot be read. */
	private int movedState;
	/** The game data in a folder of the player's was usable when the window opened. */
	private boolean savedUsable;
	/** A package was just imported: the window says the game data is ready. */
	private boolean importDone;
	/** Why the last import stopped, shown until the next choice. */
	private String importProblem;
	/** Why the last picked folder was not taken, shown until the next choice. */
	private String pickProblem;
	/** The player refused the storage permission (Android 6 to 10) since the window opened. */
	private boolean storageDenied;
	/** A picked folder that waits for the storage permission to be placed. */
	private Uri pendingTree;
	/** A picked game file that waits for the storage permission to be placed. */
	private Uri pendingGameFile;
	/** The picked folder could not be placed because "All files access" is off (Android 11 and newer). */
	private Uri failedTree;
	/** A copy of the data folder from before a reinstall lies in the shared storage, closed until access is allowed. */
	private boolean restoreWaiting;

	private final LanguageResources languageResources = new LanguageResources();

	/** The texts are in the launcher's language, as the launcher's are. */
	@Override
	public Resources getResources() {
		final Resources plain = super.getResources();
		return getBaseContext() == null ? plain : this.languageResources.get(this, plain);
	}

	@Override
	protected void onCreate(final Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		if (GlesSupport.refuse(this)) {
			return;
		}
		if (AndroidLauncher.showRunningGame(this)) {
			finish();
			return;
		}
		// The window of a map asked for by name or opened from the launcher goes on without the release check.
		final boolean direct = getIntent().getBooleanExtra(EXTRA_OPEN, false)
				|| getIntent().hasExtra(AndroidLauncher.EXTRA_LOAD_FILE);
		if (!direct && UpdatePrompt.pending(this)) {
			this.updatePrompt = new UpdatePrompt(this, this::proceed);
			this.updatePrompt.show();
			return;
		}
		proceed();
		if (getIntent().getBooleanExtra(EXTRA_IMPORT_FILE, false)) {
			getIntent().removeExtra(EXTRA_IMPORT_FILE);
			getWindow().getDecorView().post(this::chooseZip);
		}
	}

	/**
	 * Keeps what the walks of the game data folder find in the app's own files, so that neither the first check nor
	 * the start of a game after the app starts walks a folder of tens of thousands of files over the shared storage
	 * again. An update of the app keeps them: they are read again only when the checks themselves changed, or the
	 * folder did.
	 */
	static void useFolderCache(final Context context) {
		DataFolderCheck.useCache(new File(context.getFilesDir(), "folder-check.txt"));
		FolderIndexStore.use(new File(context.getFilesDir(), "folder-index"));
	}

	private void proceed() {
		useFolderCache(this);
		if ("noaccess".equals(ProfileStorageAndroid.state()) && !lacksStorageAccess()) {
			// The profiles were looked for when the process started, before access was allowed; nothing holds them yet.
			ProfileStorageAndroid.init(this);
		}
		final File appData = appDataFolder();
		DataPackage.recover(appData);
		// A removal of an old package's files that the system cut short goes on from the list it kept; a build that is
		// under way is asked again when the removal gets its turn, not only now.
		DataManifest.resumePackageRemovalInBackground(appData, line -> Log.i(TAG, line), () -> {
			final GameImportRunner building = GameImportService.existing();
			return (building != null) && building.flow.active();
		});
		this.restoreWaiting = false;
		String saved = getSharedPreferences(PREFERENCES, MODE_PRIVATE).getString(KEY_DATA_FOLDER, null);
		if (saved == null) {
			saved = restoredDataFolder();
		}
		this.dataFolder = saved != null ? new File(saved) : appData;
		if (!appData.equals(this.dataFolder)) {
			// A graphics set or a language pack goes into the folder in use, wherever it is.
			DataPackage.recover(this.dataFolder);
		}
		String interrupted = null;
		if (importJob == null) {
			interrupted = DataPackage.interruptedImport(appData);
			if ((interrupted == null) && !appData.equals(this.dataFolder)) {
				interrupted = DataPackage.interruptedImport(this.dataFolder);
			}
		}
		if (interrupted != null) {
			this.importProblem = getString(R.string.data_folder_import_interrupted, interrupted);
		}
		if ((saved == null) && (DataFolderCheck.detect(appData) == DataFolderCheck.Kind.NONE)) {
			this.dataFolder = null;
		}
		final GamePointer.State pointer = GamePointer.check(appData);
		boolean pointerUpdated = false;
		if ((pointer == GamePointer.State.UPDATED) && appData.equals(this.dataFolder)) {
			pointerUpdated = true;
		}
		else if (((pointer == GamePointer.State.MOVED) || (pointer == GamePointer.State.BROKEN))
				&& appData.equals(this.dataFolder)) {
			// The game the pointer names is gone: back to choosing it.
			this.dataFolder = null;
			this.movedState = pointer == GamePointer.State.MOVED ? 1 : 2;
		}
		this.chosenFolder = this.dataFolder;
		this.appHasData = DataFolderCheck.detect(appData) != DataFolderCheck.Kind.NONE;
		this.savedUsable = (saved != null) && (this.dataFolder != null)
				&& (DataFolderCheck.detect(this.dataFolder) != DataFolderCheck.Kind.NONE);
		final boolean open = getIntent().getBooleanExtra(EXTRA_OPEN, false);
		final File stopped = GameImport.stoppedBuild(appData);
		final String stoppedTree = GameImport.stoppedBuildReference(appData);
		final GameImportRunner running = GameImportService.existing();
		final boolean gameImport = (stopped != null) || (stoppedTree != null)
				|| ((running != null) && running.flow.busy());
		if (!open && (importJob == null) && (interrupted == null) && !gameImport && !pointerUpdated
				&& (this.dataFolder != null) && (saved != null)) {
			this.kind = DataFolderCheck.detect(this.dataFolder);
			if ((this.kind != DataFolderCheck.Kind.NONE) && start()) {
				return;
			}
		}
		setContentView(buildLayout());
		refresh();
		if (pointerUpdated) {
			this.kind = DataFolderCheck.detect(this.dataFolder);
			checkPointerAgain();
		}
		else if ((running != null) && (running.flow.phase() != GameImport.Phase.IDLE)) {
			watchSetup();
		}
		else if (stopped != null) {
			planGameImport(stopped);
		}
		else if (stoppedTree != null) {
			planStoppedTree(appData, Uri.parse(stoppedTree));
		}
	}

	/** Goes on with a build of a picked game tree that the system stopped, if the permission to read the tree is still held. */
	private void planStoppedTree(final File appData, final Uri tree) {
		DocumentTreeAccess access = null;
		for (final UriPermission permission : getContentResolver().getPersistedUriPermissions()) {
			if (permission.isReadPermission() && permission.getUri().equals(tree)) {
				try {
					access = DocumentTreeAccess.of(this, tree);
				}
				catch (final IllegalArgumentException e) {
					Log.w(TAG, "Not a tree: " + tree, e);
				}
				break;
			}
		}
		if (access == null) {
			// The player took the permission back: the game has to be picked again, which finds what was written.
			Log.w(TAG, "No permission left for the stopped build of " + tree);
			GameImport.forget(appData, false);
			return;
		}
		planGameImport(tree, access);
	}

	/** Asks for the permission to read the tree to outlast the process; the tree's address, or null when it cannot. */
	private String keepTree(final Uri tree) {
		try {
			getContentResolver().takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION);
			return tree.toString();
		}
		catch (final SecurityException | UnsupportedOperationException e) {
			// Some pickers offer no lasting permission; the build then has to be started again after a kill.
			Log.w(TAG, "No lasting permission for " + tree, e);
			return null;
		}
	}

	/**
	 * The data folder the launcher had before the app was reinstalled, which the shared storage kept; null when there is
	 * none or the copy cannot be read yet (then restoreWaiting tells that allowing access is the next step).
	 */
	private String restoredDataFolder() {
		final File copy = LauncherSettingsMirror.file(Environment.getExternalStorageDirectory());
		if (lacksStorageAccess()) {
			this.restoreWaiting = copy.exists();
			return null;
		}
		return LauncherSettingsMirror.readDataFolder(copy);
	}

	@Override
	protected void onResume() {
		super.onResume();
		if ((this.updatePrompt != null) && this.updatePrompt.closeInstalling()) {
			return;
		}
		ProfileStorageAndroid.recheck(this);
		if (this.restoreWaiting && (importJob == null) && !lacksStorageAccess()) {
			proceed();
			return;
		}
		if ((this.failedTree != null) && !lacksStorageAccess()) {
			final Uri tree = this.failedTree;
			this.failedTree = null;
			useTree(tree);
			return;
		}
		if (this.setupPanel != null) {
			if (importJob != null) {
				watchImport();
			}
			else {
				refresh();
			}
			watchSetup();
		}
	}

	@Override
	protected void onDestroy() {
		super.onDestroy();
		if (this.updatePrompt != null) {
			this.updatePrompt.detach();
		}
	}

	@Override
	protected void onPause() {
		super.onPause();
		if (this.updatePrompt != null) {
			this.updatePrompt.leaving();
		}
		this.handler.removeCallbacks(this.importWatch);
		this.handler.removeCallbacks(this.setupWatch);
	}

	@Override
	public void onWindowFocusChanged(final boolean hasFocus) {
		super.onWindowFocusChanged(hasFocus);
		if (hasFocus && (this.setupPanel != null)) {
			hideSystemBars();
		}
	}

	private void hideSystemBars() {
		SystemBars.hide(getWindow().getDecorView());
	}

	float scale() {
		return this.scale;
	}

	int px(final float design) {
		return Math.round(design * this.scale);
	}

	int line(final float design) {
		return Math.max(1, px(design));
	}

	static GradientDrawable box(final int fill, final int stroke, final int strokeWidth) {
		final GradientDrawable drawable = new GradientDrawable();
		drawable.setColor(fill);
		drawable.setStroke(strokeWidth, stroke);
		return drawable;
	}

	TextView text(final String value, final float size, final int color, final Typeface face) {
		final TextView view = new TextView(this);
		view.setText(value);
		view.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * this.scale);
		view.setTextColor(color);
		view.setTypeface(face);
		view.setIncludeFontPadding(false);
		return view;
	}

	Button button(final float size, final View.OnClickListener listener) {
		final Button button = new Button(this);
		button.setAllCaps(false);
		button.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * this.scale);
		button.setTypeface(Typeface.create(Typeface.SERIF, Typeface.BOLD));
		button.setLetterSpacing(0.04f);
		button.setStateListAnimator(null);
		button.setPadding(0, 0, 0, 0);
		button.setOnClickListener(listener);
		return button;
	}

	/** One blue button is always the next step; the others keep their place and only change colour. */
	void look(final Button button, final Look look) {
		button.setEnabled((look == Look.NEXT) || (look == Look.NORMAL));
		switch (look) {
		case NEXT:
			final GradientDrawable blue = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
					new int[] { Color.rgb(0x14, 0x23, 0x9A), Color.rgb(0x00, 0x00, 0x39) });
			blue.setStroke(line(3), Color.rgb(0x2B, 0x3F, 0xBF));
			button.setBackground(blue);
			button.setTextColor(GOLD);
			break;
		case NORMAL:
			button.setBackground(box(Color.rgb(0x05, 0x06, 0x0C), BRONZE, line(3)));
			button.setTextColor(GOLD);
			break;
		case IN_USE:
			button.setBackground(box(Color.rgb(0x10, 0x24, 0x16), Color.rgb(0x2F, 0x5A, 0x3A), line(3)));
			button.setTextColor(GREEN);
			break;
		default:
			button.setBackground(box(Color.rgb(0x0A, 0x0B, 0x10), Color.rgb(0x2C, 0x2B, 0x27), line(3)));
			button.setTextColor(DISABLED);
			break;
		}
	}

	void place(final FrameLayout parent, final View view, final float x, final float y, final float w,
			final float h) {
		final FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
				w < 0 ? ViewGroup.LayoutParams.WRAP_CONTENT : px(w), h < 0 ? ViewGroup.LayoutParams.WRAP_CONTENT : px(h));
		params.leftMargin = px(x);
		params.topMargin = px(y);
		parent.addView(view, params);
	}

	private View buildLayout() {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
			getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
		}
		hideSystemBars();
		// The navigation bar is hidden, so the panel is sized for the whole screen as the launcher's pages are.
		final DisplayMetrics metrics = new DisplayMetrics();
		getWindowManager().getDefaultDisplay().getRealMetrics(metrics);
		final float screenW = Math.max(metrics.widthPixels, metrics.heightPixels);
		final float screenH = Math.min(metrics.widthPixels, metrics.heightPixels);
		// Phones are much wider than they are high; tablets come close to 16:10.
		final Board board = new Board((screenW / screenH) < 1.9f);
		this.board = board;
		this.scale = Math.min(screenW / board.width, screenH / board.height);

		final FrameLayout root = new FrameLayout(this);
		final GradientDrawable background = new GradientDrawable();
		background.setGradientType(GradientDrawable.RADIAL_GRADIENT);
		background.setColors(new int[] { Color.rgb(0x12, 0x1A, 0x3A), Color.rgb(0x07, 0x0A, 0x18),
			Color.rgb(0x03, 0x04, 0x09) });
		background.setGradientRadius(screenW * 0.75f);
		background.setGradientCenter(0.5f, 0.3f);
		root.setBackground(background);

		this.setupPanel = new SetupPanel(this, board.tablet, board.width, this::setupAct);
		root.addView(this.setupPanel.view,
				new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
		return root;
	}

	/** Searches the folder off the main thread; a large folder would otherwise freeze the window. */
	private void refresh() {
		final int generation = ++this.checks;
		final File folder = this.dataFolder;
		// Without access the files are hidden, and searching thousands of their folders only stalls the window.
		final boolean search = (folder != null) && folder.isDirectory()
				&& (!lacksStorageAccess() || isInAppFolder(folder));
		if (search) {
			show(Status.CHECKING);
		}
		new Thread(() -> {
			try {
				check(generation, folder, search);
			}
			catch (final RuntimeException e) {
				Log.e(TAG, "Checking " + folder + " failed", e);
				runOnUiThread(() -> {
				if ((generation == this.checks) && !isFinishing()) {
							show(null);
						}
				});
			}
		}, "DataFolderCheck").start();
	}

	private void check(final int generation, final File folder, final boolean search) {
		{
			File found = folder;
			if (search) {
				final File located = DataFolderCheck.locate(folder);
				if (located != null) {
					found = located;
				}
			}
			final DataFolderCheck.Kind foundKind = found == null ? DataFolderCheck.Kind.NONE
					: DataFolderCheck.detect(found);
			final boolean appHasData = DataFolderCheck.detect(appDataFolder()) != DataFolderCheck.Kind.NONE;
			final String zip = foundKind == DataFolderCheck.Kind.NONE ? DataFolderCheck.zipName(found) : null;
			final List<File> packages = zip != null ? DataPackage.packagesIn(found) : null;
			final boolean unreadable = (foundKind == DataFolderCheck.Kind.NONE) && isUnreadable(found);
			final File oldGame = (foundKind == DataFolderCheck.Kind.NONE) && !unreadable && (found != null)
					&& (!lacksStorageAccess() || isInAppFolder(found)) ? GameImport.findOldGame(found) : null;
			final List<File> archives = oldGame == null ? Collections.emptyList()
					: GameImport.originals(oldGame, appDataFolder());
			// Without access every file of another folder looks unreadable; that case has its own status. A folder
			// walked whole before, in this run or an earlier one, is not walked again while its folders look the same.
			final DataFolderCheck.Readability known = found == null ? null : DataFolderCheck.current(found);
			final DataFolderCheck.Readability readability = known != null ? known
					: (found != null) && found.isDirectory() && !unreadable
							&& (!lacksStorageAccess() || isInAppFolder(found))
									? DataFolderCheck.readability(found, MAX_WALKED_FILES, UNREADABLE_NAMES)
									: null;
			final boolean incomplete = (foundKind == DataFolderCheck.Kind.NONE) && !unreadable && (found != null)
					&& DataFolderCheck.lacksFirstArchive(found);
			final List<DataContentCheck.Problem> problems = foundKind == DataFolderCheck.Kind.NONE
					? Collections.emptyList()
					: DataContentCheck.check(foundKind, found);
			String description = null;
			if (foundKind != DataFolderCheck.Kind.NONE) {
				description = DataFolderCheck.describe(foundKind, found);
				if (foundKind != DataFolderCheck.Kind.CASC) {
					final String version = DataFolderCheck.folderGameVersion(found);
					if (!version.isEmpty()) {
						description += " · " + version;
					}
				}
				// The edition, as the window of a found game names it; a folder that does not say shows none.
				final DataManifest manifest = foundKind == DataFolderCheck.Kind.CASC ? null : DataManifest.read(found);
				if ((manifest != null) && !manifest.edition.isEmpty()) {
					description += " · " + getString(DataManifest.EDITION_ROC.equals(manifest.edition)
							? R.string.setup_edition_roc : R.string.setup_edition_tft);
				}
				final String locale = DataFolderCheck.locale(foundKind, found);
				final List<String> languages = DataFolderCheck.locales(foundKind, found);
				if (languages.size() > 1) {
					final StringBuilder names = new StringBuilder();
					for (final String language : languages) {
						names.append(names.length() == 0 ? "" : ", ").append(GameLanguage.displayName(language));
					}
					description += " · " + names;
				}
				else if (!locale.isEmpty()) {
					description += " · " + locale;
				}
			}
			final File result = found;
			final String details = description;
			runOnUiThread(() -> {
				if ((generation != this.checks) || isFinishing()) {
					return;
				}
					this.dataFolder = result;
					this.kind = foundKind;
					if (this.appHasData != appHasData) {
						this.installedArtLooked = false;
					}
					this.appHasData = appHasData;
				this.zip = zip;
				this.packageZip = (packages != null) && !packages.isEmpty() ? packages.get(0) : null;
				this.unreadable = unreadable;
				this.readability = readability;
				this.description = details;
				this.contentProblems = problems;
				this.oldGame = oldGame;
				this.oldGameArchives = archives;
				show(null);
				if (importJob == null) {
					// A folder with a game in it, chosen or saved: the window that shows the game opens.
					if ((oldGame != null) && (this.setupPending || setupWindowIdle())) {
						this.setupPending = false;
						beginSetup(oldGame);
					}
					else if (((foundKind == DataFolderCheck.Kind.CASC) || incomplete) && (GamePointer.location(result) == null)
							&& !isInAppFolder(result) && (this.setupPending || setupWindowIdle())) {
						// A game used where it is has no pointer yet: its own window checks it and writes the pointer,
						// so the plain page of the folder never stands before it asking the same thing twice.
						this.setupPending = false;
						beginSetup(result);
					}
				}
			});
		}
	}

	/** No setup window is on its way: nothing is being inspected, checked, imported or reported. */
	private boolean setupWindowIdle() {
		final GameImportRunner runner = GameImportService.existing();
		return (this.gameSetup.phase() == GameSetup.Phase.IDLE) && (this.setupStage == 0) && !this.importDone
				&& (this.importProblem == null) && (this.pickProblem == null) && !this.writeFailed
				&& ((runner == null) || (runner.flow.phase() == GameImport.Phase.IDLE));
	}

	private String problemText(final DataContentCheck.Problem problem) {
		return getString(getResources().getIdentifier(problem.message, "string", getPackageName()));
	}

	/** The problems after the first, which the status line names. */
	private String incompleteMore() {
		final StringBuilder more = new StringBuilder();
		for (int i = 1; i < this.contentProblems.size(); i++) {
			more.append(" · ").append(problemText(this.contentProblems.get(i)));
		}
		return more.toString();
	}

	/** The state of the window: the check that runs, or what the folder and the last choice came to. */
	private void show(final Status checking) {
		this.gateChecking = checking;
		watchSetup();
	}

	private Status gateStatus() {
		if (importJob != null) {
			return Status.IMPORTING;
		}
		if (this.gateChecking != null) {
			return this.gateChecking;
		}
		if (this.importProblem != null) {
			return Status.IMPORT_FAILED;
		}
		if (this.pickProblem != null) {
			return Status.PICK_FAILED;
		}
		if (this.dataFolder == null) {
			return this.restoreWaiting ? Status.RESTORE_ACCESS : this.movedState != 0 ? Status.MOVED : Status.WAITING;
		}
		if (this.writeFailed) {
			return Status.WRITE_FAILED;
		}
		if (this.kind != DataFolderCheck.Kind.NONE) {
			return hasUnreadableFiles() ? Status.FOUND_UNREADABLE
					: onlyMissingMeleeMaps() ? Status.FOUND : Status.FOUND_INCOMPLETE;
		}
		if (lacksStorageAccess() && !isInAppFolder(this.dataFolder)) {
			return Status.NEEDS_ACCESS;
		}
		if (!this.dataFolder.exists()) {
			return Status.GONE;
		}
		if (this.unreadable || hasUnreadableFiles()) {
			return Status.UNREADABLE;
		}
		return this.oldGame != null ? Status.OLD_GAME : Status.MISSING;
	}

	/**
	 * Missing melee maps alone do not stop the folder being used (the campaigns and custom maps play without them),
	 * so the window does not ask about them; the Options page still lists them.
	 */
	private boolean onlyMissingMeleeMaps() {
		for (final DataContentCheck.Problem problem : this.contentProblems) {
			if (problem != DataContentCheck.Problem.NO_MELEE_MAPS) {
				return false;
			}
		}
		return true;
	}

	/** Something of the player's is installed to go back to: the launcher's own look and a Cancel belong to the windows. */
	private boolean installed() {
		return this.appHasData || this.savedUsable;
	}

	private String importFileTip() {
		return getString(R.string.data_folder_import_file_tip);
	}

	/** The way to a package of the game data, beside the choice of a folder. */
	private SetupWindow withFile(final SetupWindow window) {
		return window.left(SetupWindow.Act.IMPORT_FILE, getString(R.string.data_folder_import_file), importFileTip());
	}

	/** The game data in the app's own folder, when the window is not already there. */
	private SetupWindow withAppFolder(final SetupWindow window) {
		if (this.appHasData && ((this.dataFolder == null) || !isInAppFolder(this.dataFolder))) {
			window.left(SetupWindow.Act.USE_APP_FOLDER, getString(R.string.data_folder_use_app));
		}
		return window;
	}

	private SetupWindow problemWindow(final String title, final String text, final boolean file,
			final boolean choose) {
		final SetupWindow window = new SetupWindow(title, SetupWindow.Art.INSTALLED).icon()
				.line(SetupWindow.Row.TEXT, text);
		if (installed()) {
			window.left(SetupWindow.Act.CANCEL, getString(R.string.data_folder_import_cancel));
		}
		if (file) {
			withFile(window);
		}
		if (choose) {
			window.right(SetupWindow.Act.CHOOSE_FOLDER, getString(R.string.setup_choose_other));
		}
		return window;
	}

	/** The window of the folder the player chose, from what the check found. */
	private SetupWindow gateWindow() {
		final GameSetupText.Texts texts = setupTexts();
		final boolean installed = installed();
		final Status status = gateStatus();
		if ((status != Status.CHECKING) && (status != Status.IMPORTING)) {
			this.stageClock.reset();
		}
		switch (status) {
		case IMPORTING:
			return importWindow(importJob);
		case CHECKING:
			return SetupWindows.searching(texts, installed, this.stageClock.fraction("search", -1, 0.9, 5));
		case FOUND: {
			if (this.importDone) {
				return new SetupWindow(getString(R.string.setup_title), SetupWindow.Art.INSTALLED)
						.game(this.description == null ? "" : this.description)
						.step(getString(R.string.setup_step_looking), 1, SetupWindows.percent(1, texts))
						.line(SetupWindow.Row.STATUS, getString(R.string.import_done))
						.right(SetupWindow.Act.PLAY, getString(R.string.import_play));
			}
			return foundWindow(getString(this.kind == DataFolderCheck.Kind.CASC ? R.string.data_folder_casc
					: R.string.data_folder_extracted), this.description, false);
		}
		case FOUND_UNREADABLE:
			return foundWindow(getString(this.readability.unreadable == 1 ? R.string.data_folder_found_unreadable_one
					: R.string.data_folder_found_unreadable, this.readability.unreadable),
					getString(R.string.data_folder_found_unreadable_detail, this.description,
							this.readability.firstNames()), true);
		case FOUND_INCOMPLETE:
			if ((this.kind != DataFolderCheck.Kind.CASC) && DataContentCheck.blocksLauncher(this.contentProblems)) {
				return blockedWindow(problemText(this.contentProblems.get(0)),
						getString(R.string.data_folder_blocked_detail, this.description + incompleteMore()));
			}
			return foundWindow(problemText(this.contentProblems.get(0)),
					getString(this.contentProblems.get(0) == DataContentCheck.Problem.UNSUPPORTED_VERSION
							? R.string.data_folder_old_version_detail : R.string.data_folder_incomplete_detail,
							this.description + incompleteMore()), true);
		case IMPORT_FAILED: {
			final SetupWindow window = new SetupWindow(getString(R.string.data_folder_import_failed),
					SetupWindow.Art.INSTALLED).icon().line(SetupWindow.Row.TEXT, this.importProblem);
			if (this.kind != DataFolderCheck.Kind.NONE) {
				window.left(SetupWindow.Act.CONTINUE, getString(R.string.data_folder_continue));
			}
			return window.link(SetupWindow.Act.CHOOSE_FOLDER, getString(R.string.setup_choose_other))
					.right(SetupWindow.Act.IMPORT_FILE, getString(R.string.data_folder_import_file), importFileTip());
		}
		case PICK_FAILED:
		{
			final SetupWindow window = withFile(
					problemWindow(getString(R.string.data_folder_pick_failed), this.pickProblem, false, true));
			return this.failedTree != null ? window.link(SetupWindow.Act.ALLOW_ACCESS, getString(R.string.data_folder_allow))
					: window;
		}
		case RESTORE_ACCESS:
		case NEEDS_ACCESS: {
			final boolean old = Build.VERSION.SDK_INT < Build.VERSION_CODES.R;
			final String title = getString(old ? R.string.data_folder_needs_storage : R.string.data_folder_needs_access);
			final String text = status == Status.RESTORE_ACCESS ? getString(R.string.data_folder_restore_detail)
					: !old ? getString(R.string.data_folder_needs_access_detail)
							: this.storageDenied
									? getString(R.string.data_folder_storage_denied, getString(R.string.data_folder_allow))
									: getString(R.string.data_folder_needs_storage_detail);
			final SetupWindow window = new SetupWindow(title, SetupWindow.Art.INSTALLED).icon()
					.line(SetupWindow.Row.TEXT, text);
			if (installed) {
				window.left(SetupWindow.Act.CANCEL, getString(R.string.data_folder_import_cancel));
			}
			return window.right(SetupWindow.Act.ALLOW_ACCESS, getString(R.string.data_folder_allow));
		}
		case MISSING:
			if (this.packageZip != null) {
				return problemWindow(getString(R.string.data_folder_missing),
						getString(R.string.data_folder_zip_package, this.packageZip.getName()), false, false)
								.link(SetupWindow.Act.CHOOSE_FOLDER, getString(R.string.setup_choose_other))
								.right(SetupWindow.Act.IMPORT_FILE, getString(R.string.data_folder_import_file),
										importFileTip());
			}
			if (this.zip != null) {
				return withFile(problemWindow(getString(R.string.data_folder_missing),
						getString(R.string.data_folder_zip, this.zip), false, true));
			}
			return withFile(SetupWindows.noFiles(texts, placeOf(this.dataFolder)));
		case OLD_GAME:
			return new SetupWindow(getString(R.string.data_folder_old_game), SetupWindow.Art.INSTALLED)
					.line(SetupWindow.Row.DETAIL, getString(R.string.data_folder_old_game_detail,
							this.oldGameArchives.size(),
							Formatter.formatShortFileSize(this, GameImport.bytesOf(this.oldGameArchives))))
					.link(SetupWindow.Act.ANOTHER_FOLDER, getString(R.string.setup_another))
					.right(SetupWindow.Act.IMPORT, getString(R.string.setup_import),
							getString(R.string.data_folder_import_game_tip));
		case GONE:
			return withAppFolder(withFile(SetupWindows.moved(texts, false)));
		case MOVED:
			return withAppFolder(withFile(SetupWindows.moved(texts, this.movedState == 2)));
		case UNREADABLE:
			if (hasUnreadableFiles()) {
				return problemWindow(getString(this.readability.partial ? R.string.data_folder_unreadable_files_more
						: this.readability.unreadable == 1 ? R.string.data_folder_unreadable_files_one
								: R.string.data_folder_unreadable_files, this.readability.unreadable),
						getString(R.string.data_folder_unreadable_files_detail, this.readability.firstNames()), false,
						false).link(SetupWindow.Act.CHOOSE_FOLDER, getString(R.string.setup_choose_other))
								.right(SetupWindow.Act.IMPORT_FILE, getString(R.string.data_folder_import_file),
										importFileTip());
			}
			return problemWindow(getString(R.string.data_folder_unreadable),
					getString(R.string.data_folder_unreadable_detail), false, false)
							.link(SetupWindow.Act.CHOOSE_FOLDER, getString(R.string.setup_choose_other))
							.right(SetupWindow.Act.IMPORT_FILE, getString(R.string.data_folder_import_file),
									importFileTip());
		case WRITE_FAILED:
			return new SetupWindow(getString(R.string.data_folder_write_failed), SetupWindow.Art.INSTALLED).icon()
					.line(SetupWindow.Row.TEXT, getString(R.string.data_folder_write_failed_detail))
					.right(SetupWindow.Act.RETRY, getString(R.string.data_folder_retry));
		default:
			return withAppFolder(withFile(SetupWindows.absent(texts, installed)));
		}
	}

	/** Game data of the player's own folder that is there to use: its kind and what the check read of it. */
	private SetupWindow foundWindow(final String title, final String detail, final boolean importNext) {
		final SetupWindow window = new SetupWindow(getString(R.string.setup_title), SetupWindow.Art.INSTALLED)
				.game(title).step(getString(R.string.setup_step_looking), 1, SetupWindows.percent(1, setupTexts()))
				.line(SetupWindow.Row.DETAIL, detail == null ? "" : detail)
				.line(SetupWindow.Row.DETAIL, placeOf(this.dataFolder));
		window.link(SetupWindow.Act.ANOTHER_FOLDER, getString(R.string.setup_another));
		if (importNext) {
			withFile(window);
		}
		return window.right(SetupWindow.Act.CONTINUE, getString(R.string.setup_continue));
	}

	/** Data that lacks files the launcher cannot start without: no Continue, only another folder or a full package. */
	private SetupWindow blockedWindow(final String title, final String detail) {
		return new SetupWindow(getString(R.string.setup_title), SetupWindow.Art.INSTALLED).game(title)
				.step(getString(R.string.setup_step_looking), 1, SetupWindows.percent(1, setupTexts()))
				.line(SetupWindow.Row.DETAIL, detail).line(SetupWindow.Row.DETAIL, placeOf(this.dataFolder))
				.link(SetupWindow.Act.CHOOSE_FOLDER, getString(R.string.setup_choose_other))
				.right(SetupWindow.Act.IMPORT_FILE, getString(R.string.data_folder_import_file), importFileTip());
	}

	/** A package unpacked into the game data folder: what it is, and how far it has got. */
	private SetupWindow importWindow(final ImportJob job) {
		final boolean checking = job.opened && (job.totalFiles > 0) && (job.files >= job.totalFiles);
		final GameSetupText.Texts texts = setupTexts();
		final SetupWindow window = new SetupWindow(getString(R.string.setup_title), SetupWindow.Art.INSTALLED)
				.step(getString(R.string.setup_step_looking), 1, SetupWindows.percent(1, texts));
		if (job.summary != null) {
			window.game(job.summary);
		}
		if (!job.opened) {
			final double fraction = this.stageClock.fraction("open", -1, 0.9, 6);
			window.step(getString(R.string.import_notification_title), fraction, SetupWindows.percent(fraction, texts))
					.notes(getString(R.string.data_folder_importing_open), "");
		}
		else {
			final double fraction = checking ? 1 : job.totalBytes > 0 ? Math.min(1, (double) job.bytes / job.totalBytes) : 0;
			window.step(getString(R.string.import_notification_title), fraction, SetupWindows.percent(fraction, texts));
			if (checking) {
				final double processing = this.stageClock.fraction("commit", -1, 0.9, 4);
				window.step(getString(R.string.import_committing), processing, SetupWindows.percent(processing, texts));
			}
			window.notes(job.cancelled ? getString(R.string.data_folder_import_cancelling)
					: getString(R.string.import_files, job.files, job.totalFiles,
							Formatter.formatShortFileSize(this, job.bytes),
							Formatter.formatShortFileSize(this, job.totalBytes)),
					"");
		}
		return checking ? window : window.end(SetupWindow.Act.CANCEL, getString(R.string.data_folder_import_cancel));
	}

	private boolean hasUnreadableFiles() {
		return (this.readability != null) && (this.readability.unreadable > 0);
	}

	private void chooseZip() {
		final Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
		intent.addCategory(Intent.CATEGORY_OPENABLE);
		intent.setType("*/*");
		// File managers name zips with any of these.
		intent.putExtra(Intent.EXTRA_MIME_TYPES,
				new String[] { "application/zip", "application/x-zip-compressed", "application/octet-stream" });
		startActivityForResult(intent, REQUEST_ZIP);
	}

	private String displayName(final Uri uri) {
		try (Cursor cursor = getContentResolver().query(uri, new String[] { OpenableColumns.DISPLAY_NAME }, null,
				null, null)) {
			if ((cursor != null) && cursor.moveToFirst() && !cursor.isNull(0)) {
				return cursor.getString(0);
			}
		}
		catch (final RuntimeException e) {
			Log.w(TAG, "No name for " + uri, e);
		}
		return uri.getLastPathSegment();
	}

	/**
	 * The zip is read in place through the picked document; its file table lies at its end, so the document must be a
	 * file that can be read at any position, which a file in the device storage is.
	 */
	private void importDocument(final Uri uri) {
		final String name = displayName(uri);
		final Context app = getApplicationContext();
		startImport(name, () -> {
			final ParcelFileDescriptor descriptor = app.getContentResolver().openFileDescriptor(uri, "r");
			if (descriptor == null) {
				throw new DataPackage.ImportException(DataPackage.Problem.IO, name);
			}
			if (descriptor.getStatSize() < 0) {
				descriptor.close();
				throw new UnseekableException();
			}
			final FileChannel channel = new ParcelFileDescriptor.AutoCloseInputStream(descriptor).getChannel();
			return DataPackage.open(channel);
		});
	}

	/** A picked document that is a stream rather than a file (a cloud drive's, for one). */
	private static final class UnseekableException extends IOException {
		private static final long serialVersionUID = 1L;
	}

	private void startImport(final String name, final PackageSource source) {
		if (importJob != null) {
			return;
		}
		final ImportJob job = new ImportJob(name);
		importJob = job;
		final File appTarget = appDataFolder();
		// A graphics set or a language pack joins the Classic data in use, wherever the player keeps it.
		final File current = (this.kind == DataFolderCheck.Kind.FOLDER) || (this.kind == DataFolderCheck.Kind.LOCAL_FILES)
				? this.dataFolder : null;
		// The thread outlives this window; it keeps only the application.
		final Context app = getApplicationContext();
		new Thread(() -> {
			try (DataPackage dataPackage = source.open()) {
				job.summary = !dataPackage.language.isEmpty()
						? app.getString(R.string.data_folder_import_language, name,
								GameLanguage.displayName(dataPackage.language), dataPackage.fileCount(),
								Formatter.formatShortFileSize(app, dataPackage.totalBytes))
						: dataPackage.graphicsSet != null
						? app.getString(R.string.data_folder_import_set, name, dataPackage.setName(),
								dataPackage.fileCount(), Formatter.formatShortFileSize(app, dataPackage.totalBytes))
						: DataPackage.withoutEmptyParts(app.getString(R.string.data_folder_import_package, name,
								dataPackage.shownVersion, dataPackage.fileCount(),
								Formatter.formatShortFileSize(app, dataPackage.totalBytes)));
				final File target = dataPackage.addsToClassic() && (current != null) ? current : appTarget;
				job.target = target;
				DataPackage.noteImport(target, name);
				job.update(0, dataPackage.totalBytes, 0, dataPackage.fileCount());
				job.opened = true;
				dataPackage.importInto(target, job, () -> job.cancelled);
				SkinCache.invalidateAll(app);
				Log.i(TAG, "Game data imported from " + name + ": " + dataPackage.fileCount() + " files");
			}
			catch (final DataPackage.ImportException e) {
				Log.w(TAG, "Game data import from " + name + " stopped", e);
				job.failure = e;
			}
			catch (final UnseekableException e) {
				job.failure = new DataPackage.ImportException(DataPackage.Problem.IO, "", e);
			}
			catch (final IOException | RuntimeException e) {
				Log.w(TAG, "Game data import from " + name + " failed", e);
				job.failure = new DataPackage.ImportException(DataPackage.Problem.NOT_ZIP, "", e);
			}
			finally {
				if (job.target != null) {
					DataPackage.forgetImport(job.target);
				}
				job.finished = true;
			}
		}, "DataImport").start();
		watchImport();
	}

	/** Shows the import's progress while it runs and its outcome once it ends. */
	private void watchImport() {
		this.handler.removeCallbacks(this.importWatch);
		final ImportJob job = importJob;
		if ((job == null) || (this.setupPanel == null)) {
			return;
		}
		if (!job.finished) {
			getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
			show(null);
			this.handler.postDelayed(this.importWatch, PROGRESS_MILLIS);
			return;
		}
		importJob = null;
		getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
		this.importProblem = job.failure == null ? null : problemText(job.name, job.failure);
		if (job.failure == null) {
			this.dataFolder = job.target != null ? job.target : appDataFolder();
			this.chosenFolder = this.dataFolder;
			this.writeFailed = false;
			this.importDone = true;
			this.movedState = 0;
			this.installedArtLooked = false;
		}
		refresh();
	}

	private String problemText(final String name, final DataPackage.ImportException failure) {
		switch (failure.problem) {
		case NO_MARKER:
			return getString(R.string.data_folder_import_no_marker, name);
		case INCOMPLETE:
			return getString(R.string.data_folder_import_incomplete, name, failure.file);
		case UNSAFE_PATH:
			return getString(R.string.data_folder_import_unsafe, name, failure.file);
		case UNSUPPORTED:
			return getString(R.string.data_folder_import_unsupported, name, failure.file);
		case NO_SPACE: {
			final String[] sizes = failure.file.split(" / ");
			if (sizes.length == 2) {
				return getString(R.string.data_folder_import_no_space,
						Formatter.formatShortFileSize(this, Long.parseLong(sizes[1])),
						Formatter.formatShortFileSize(this, Long.parseLong(sizes[0])));
			}
			return getString(R.string.data_folder_import_io, name, failure.file);
		}
		case DAMAGED:
			return getString(R.string.data_folder_import_damaged, name, failure.file);
		case NO_GAME_DATA:
			return getString(R.string.data_folder_import_no_game_data, name);
		case NO_CLASSIC:
			return getString(R.string.data_folder_import_no_classic, name, failure.file);
		case NO_CLASSIC_LANGUAGE:
			return getString(R.string.data_folder_import_no_classic_language, name,
					GameLanguage.displayName(failure.file));
		case NOT_WRITABLE:
			return getString(R.string.data_folder_import_not_writable, name);
		case CANCELLED:
			return getString(R.string.data_folder_import_cancelled);
		case IO:
			if (failure.getCause() instanceof UnseekableException) {
				return getString(R.string.data_folder_import_unseekable, name);
			}
			return getString(R.string.data_folder_import_io, name, failure.file.isEmpty() ? name : failure.file);
		default:
			return getString(R.string.data_folder_import_not_zip, name);
		}
	}

	/**
	 * Files that another user (adb, a computer, another app) unpacked into the app's folder keep that user as owner
	 * and are shared only with the storage group, which the app's process is not in; such a folder is there but cannot
	 * be listed or read.
	 */
	static boolean isUnreadable(final File folder) {
		return (folder != null) && folder.isDirectory() && (!folder.canRead() || (folder.list() == null));
	}

	private File appDataFolder() {
		return new File(EngineResources.appFolder(this), "data");
	}

	/** The app's own folder is readable without "All files access". */
	private boolean isInAppFolder(final File folder) {
		final String appFolder = EngineResources.appFolder(this).getAbsolutePath();
		final String path = folder.getAbsolutePath();
		return path.equals(appFolder) || path.startsWith(appFolder + File.separator);
	}

	/**
	 * Whether the files outside the app's own folder are still hidden from the game: Android 11 and newer ask for
	 * "All files access", Android 6 to 10 for the storage permission (older ones grant it at install).
	 */
	private boolean lacksStorageAccess() {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
			return !Environment.isExternalStorageManager();
		}
		return (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
				&& (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED);
	}

	private void requestAllFilesAccess() {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
			final Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
					Uri.parse("package:" + getPackageName()));
			startActivity(intent);
			return;
		}
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
			// After "don't ask again" the system shows no dialog any more; the app's settings are the only way.
			if (this.storageDenied && !shouldShowRequestPermissionRationale(Manifest.permission.READ_EXTERNAL_STORAGE)) {
				startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
						Uri.parse("package:" + getPackageName())));
				return;
			}
			requestPermissions(new String[] { Manifest.permission.READ_EXTERNAL_STORAGE,
				Manifest.permission.WRITE_EXTERNAL_STORAGE }, REQUEST_STORAGE);
		}
	}

	@Override
	public void onRequestPermissionsResult(final int requestCode, final String[] permissions,
			final int[] grantResults) {
		super.onRequestPermissionsResult(requestCode, permissions, grantResults);
		if (requestCode == REQUEST_NOTIFICATIONS) {
			return;
		}
		if (requestCode != REQUEST_STORAGE) {
			return;
		}
		this.storageDenied = lacksStorageAccess();
		final Uri tree = this.pendingTree;
		this.pendingTree = null;
		if (tree != null) {
			useTree(tree);
			return;
		}
		final Uri gameFile = this.pendingGameFile;
		this.pendingGameFile = null;
		if (gameFile != null) {
			useGameFile(gameFile);
			return;
		}
		ProfileStorageAndroid.recheck(this);
		if (this.setupPanel != null) {
			refresh();
		}
	}

	private void chooseFolder() {
		this.failedTree = null;
		final Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
		// A game read through the picked tree is still read after the system ended the process in the middle of the build.
		intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
				| Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
		// Pickers of Android 8 to 10 keep the internal storage out of the list unless asked.
		intent.putExtra("android.content.extra.SHOW_ADVANCED", true);
		intent.putExtra("android.provider.extra.SHOW_ADVANCED", true);
		startActivityForResult(intent, REQUEST_FOLDER);
	}

	@Override
	protected void onActivityResult(final int requestCode, final int resultCode, final Intent data) {
		super.onActivityResult(requestCode, resultCode, data);
		if ((resultCode != RESULT_OK) || (data == null) || (data.getData() == null)) {
			return;
		}
		if (requestCode == REQUEST_ZIP) {
			if (displayName(data.getData()).toLowerCase(java.util.Locale.ROOT).endsWith(".mpq")) {
				if (needsStoragePermissionToPlace(data.getData(), false)) {
					this.pendingGameFile = data.getData();
					requestAllFilesAccess();
					return;
				}
				useGameFile(data.getData());
				return;
			}
			importDocument(data.getData());
			return;
		}
		if (requestCode != REQUEST_FOLDER) {
			return;
		}
		final Uri tree = data.getData();
		if (needsStoragePermissionToPlace(tree, true)) {
			// Android 10 tells where a Downloads folder is only to an app that may read the storage.
			this.pendingTree = tree;
			requestAllFilesAccess();
			return;
		}
		useTree(tree);
	}

	private boolean needsStoragePermissionToPlace(final Uri picked, final boolean tree) {
		if ((Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
				|| !lacksStorageAccess()
				|| (this.storageDenied && !shouldShowRequestPermissionRationale(Manifest.permission.READ_EXTERNAL_STORAGE))) {
			return false;
		}
		try {
			return isDownloadsRow(picked, tree);
		}
		catch (final IllegalArgumentException e) {
			return false;
		}
	}

	/** A Downloads folder or file that Android 10 names by its MediaStore row. */
	private static boolean isDownloadsRow(final Uri picked, final boolean tree) {
		if (!StorageTree.AUTHORITY_DOWNLOADS.equals(picked.getAuthority())) {
			return false;
		}
		final String id = tree ? DocumentsContract.getTreeDocumentId(picked) : DocumentsContract.getDocumentId(picked);
		return id.startsWith("msd:") || id.startsWith("msf:");
	}

	private void useTree(final Uri tree) {
		this.failedTree = null;
		final StorageTree.Result result = resolveTree(this, tree);
		// Without access to the storage's files an old game is still read through the picked tree.
		if (lacksStorageAccess() || !result.ok()) {
			DocumentTreeAccess access = null;
			try {
				access = DocumentTreeAccess.of(this, tree);
			}
			catch (final IllegalArgumentException e) {
				Log.w(TAG, "Not a tree: " + tree, e);
			}
			if ((access != null) && access.holdsOldGame()) {
				this.pickProblem = null;
				this.importProblem = null;
				planGameImport(tree, access);
				return;
			}
		}
		// A card that was taken out, or a provider that names a place the device does not have, gives a path with nothing there.
		// Before the storage permission is given the folder cannot be seen on Android 6 to 10, so it is checked only then.
		if (!result.ok() || ((!lacksStorageAccess() || isInAppFolder(result.folder)) && !result.folder.isDirectory())) {
			final StorageTree.Problem problem = result.ok() ? StorageTree.Problem.INVALID : result.problem;
			Log.w(TAG, "Folder not usable: " + tree + " " + problem);
			this.pickProblem = result.ok() ? invalidFolderText(result.folder)
					: treeProblemText(this, problem, tree, true);
			if ((problem == StorageTree.Problem.NO_PATH) && (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
					&& lacksStorageAccess() && isDownloadsRow(tree, true)) {
				this.failedTree = tree;
			}
			this.importProblem = null;
			show(null);
			return;
		}
		final File folder = result.folder;
		this.dataFolder = folder;
		this.chosenFolder = folder;
		this.writeFailed = false;
		this.importProblem = null;
		this.pickProblem = null;
		this.storageDenied = false;
		this.setupPending = true;
		this.movedState = 0;
		this.importDone = false;
		refresh();
		if ((Build.VERSION.SDK_INT < Build.VERSION_CODES.R) && lacksStorageAccess() && !isInAppFolder(folder)) {
			requestAllFilesAccess();
		}
	}

	/**
	 * The engine reads its data through plain files, so a picked tree is turned back into the path it stands for:
	 * "primary:Games/WC3" is internal storage, "1234-ABCD:WC3" a removable card, a Downloads "raw:" id its own path.
	 */
	static StorageTree.Result resolveTree(final Context context, final Uri treeUri) {
		String documentId = null;
		try {
			documentId = DocumentsContract.getTreeDocumentId(treeUri);
		}
		catch (final IllegalArgumentException e) {
			Log.w(TAG, "Not a tree: " + treeUri, e);
		}
		return StorageTree.resolve(treeUri.getAuthority(), documentId, Environment.getExternalStorageDirectory(),
				Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
				row -> downloadsLocation(context, row));
	}

	/**
	 * Android 10's Downloads provider names a folder or file by its MediaStore row ("msd:12", "msf:12"); the row tells where the folder is,
	 * but only to an app that has the storage permission.
	 */
	private static StorageTree.Location downloadsLocation(final Context context, final String documentId) {
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
			return null;
		}
		final long row;
		try {
			row = Long.parseLong(documentId.substring(documentId.indexOf(':') + 1));
		}
		catch (final NumberFormatException e) {
			return null;
		}
		final Uri files = android.provider.MediaStore.Files.getContentUri("external", row);
		try (Cursor cursor = context.getContentResolver().query(files,
				new String[] { android.provider.MediaStore.MediaColumns.RELATIVE_PATH,
					android.provider.MediaStore.MediaColumns.DISPLAY_NAME },
				null, null, null)) {
			if ((cursor != null) && cursor.moveToFirst()) {
				return new StorageTree.Location(cursor.getString(0), cursor.getString(1));
			}
		}
		catch (final SecurityException e) {
			Log.w(TAG, "The Downloads folder " + documentId + " cannot be read without the storage permission", e);
		}
		return null;
	}

	/** The folder of a picked tree, or null when it stands for no path of the device storage. */
	static File folderOfTree(final Context context, final Uri treeUri) {
		return resolveTree(context, treeUri).folder;
	}

	/**
	 * As {@link #treeProblemText(Context, StorageTree.Problem)}; a Downloads folder that Android 10 names only by a
	 * number is placed once the storage permission is given, so without it the permission is what to ask for.
	 */
	static String treeProblemText(final Context context, final StorageTree.Problem problem, final Uri picked,
			final boolean tree) {
		if ((problem == StorageTree.Problem.NO_PATH) && (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
				&& !Environment.isExternalStorageManager()) {
			try {
				if (isDownloadsRow(picked, tree)) {
					return context.getString(R.string.data_folder_pick_downloads_all_files,
							context.getString(R.string.data_folder_allow));
				}
			}
			catch (final IllegalArgumentException e) {
				Log.w(TAG, "Not a picked document: " + picked, e);
			}
		}
		if ((problem == StorageTree.Problem.NO_PATH) && (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q)
				&& (context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
						!= PackageManager.PERMISSION_GRANTED)) {
			try {
				if (isDownloadsRow(picked, tree)) {
					return context.getString(R.string.data_folder_pick_downloads_access);
				}
			}
			catch (final IllegalArgumentException e) {
				Log.w(TAG, "Not a picked document: " + picked, e);
			}
		}
		return treeProblemText(context, problem);
	}

	/** What the provider named and whether anything is there, so a card, a second user space or an OTG drive can be told. */
	private String invalidFolderText(final File folder) {
		return getString(folder.exists() ? R.string.data_folder_pick_invalid_file : R.string.data_folder_pick_invalid_missing,
				folder.getPath());
	}

	/** Tells the player why a picked folder cannot be used and what to pick instead. */
	static String treeProblemText(final Context context, final StorageTree.Problem problem) {
		switch (problem) {
		case UNKNOWN_PROVIDER:
			return context.getString(R.string.data_folder_pick_provider);
		case NO_PATH:
			return context.getString(R.string.data_folder_pick_no_path);
		default:
			return context.getString(R.string.data_folder_pick_invalid);
		}
	}

	// ---------------------------------------------------------------- import your game

	private GameSetupText.Texts setupTexts() {
		return (name, arguments) -> {
			final int id = getResources().getIdentifier(name, "string", getPackageName());
			if (id == 0) {
				throw new IllegalArgumentException(name);
			}
			return arguments.length == 0 ? getString(id) : getString(id, arguments);
		};
	}

	/** A game was found in the folder: the window shows it, and the player goes on or chooses another folder. */
	private void beginSetup(final File folder) {
		this.setupStage = 1;
		this.gameSetup.inspect(folder);
		watchSetup();
	}

	/** After the game's launcher updated the game: checks it again, writes the pointer again, then goes on. */
	private void checkPointerAgain() {
		this.setupStage = 2;
		this.gameSetup.checkAgain(appDataFolder());
		watchSetup();
	}

	/** The window the import shows now, or null when the gate below is the one to show. */
	private SetupWindow setupWindow(final GameImportRunner runner) {
		final GameSetupText.Texts texts = setupTexts();
		if ((runner != null) && (runner.flow.phase() != GameImport.Phase.IDLE)) {
			final GameImport flow = runner.flow;
			if (flow.phase() == GameImport.Phase.CANCELLED) {
				// Stopped by the player: what was written is kept, and the window of the game shows again.
				final File source = flow.source();
				runner.close();
				flow.reset();
				if (source != null) {
					this.setupStage = 1;
					this.gameSetup.inspect(source);
				}
				return setupWindow(null);
			}
			runner.tick();
			if (runner.startIfClear()) {
				// The build goes on in the service when this window is left; the player is not asked anything.
				startBuildService(runner);
			}
			if (flow.phase() == GameImport.Phase.DONE) {
				final List<File> originals = GameImport.originals(flow.source(), runner.target());
				// The bytes first: the window reads them once the count says there are archives.
				runner.state.originalsBytes = GameImport.bytesOf(originals);
				runner.state.originalsCount = originals.size();
			}
			return SetupWindows.importing(flow, runner.state, texts);
		}
		final GameSetup.Found found = this.gameSetup.found();
		switch (this.gameSetup.phase()) {
		case INSPECTING:
			return SetupWindows.searching(texts, installed(), this.gameSetup.inspectFraction());
		case CHECKING:
			return SetupWindows.checking(found, texts, this.gameSetup.checkFraction());
		case FOUND:
			return SetupWindows.found(found, placeOf(found.folder), texts);
		case BLOCKED:
			return SetupWindows.blocked(found, this.gameSetup.problems(), texts);
		case FAILED:
			return SetupWindows.failed(this.gameSetup, placeOf(this.dataFolder), texts);
		default:
			return null;
		}
	}

	/** "Internal storage > Games > Warcraft III": where a folder is, as the player knows the storage. */
	private String placeOf(final File folder) {
		if (folder == null) {
			return "";
		}
		final String root = Environment.getExternalStorageDirectory().getAbsolutePath();
		final String path = folder.getAbsolutePath();
		final String below = path.startsWith(root) ? path.substring(root.length()) : path;
		final StringBuilder place = new StringBuilder(path.startsWith(root) ? getString(R.string.data_folder_internal_storage) : "");
		for (final String part : below.split("/")) {
			if (!part.isEmpty()) {
				place.append(place.length() == 0 ? "" : " › ").append(part);
			}
		}
		return place.toString();
	}

	/** Redraws the window from the flow while one shows; the gate is shown again when none does. */
	private void watchSetup() {
		this.handler.removeCallbacks(this.setupWatch);
		if (this.setupPanel == null) {
			return;
		}
		final GameImportRunner runner = GameImportService.existing();
		final boolean importing = (runner != null) && (runner.flow.phase() != GameImport.Phase.IDLE);
		if (!importing && (this.gameSetup.phase() == GameSetup.Phase.READY)) {
			this.setupStage = 0;
			this.gameSetup.reset();
			// The data folder is now the pointer, which stands for the game wherever it is.
			this.dataFolder = appDataFolder();
			this.chosenFolder = this.dataFolder;
			this.kind = DataFolderCheck.detect(this.dataFolder);
			this.movedState = 0;
			if (this.kind == DataFolderCheck.Kind.NONE) {
				refresh();
			}
			else {
				start();
			}
			return;
		}
		SetupWindow window = setupWindow(runner);
		if (window == null) {
			window = gateWindow();
		}
		this.setupPanel.show(window, setupArt(window, runner));
		if (((runner != null) && runner.flow.busy()) || (importJob != null)) {
			getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
		}
		else {
			getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
		}
		this.handler.postDelayed(this.setupWatch, PROGRESS_MILLIS);
	}

	// ---------------------------------------------------------------- the art of the windows

	/**
	 * The art a window is drawn with: the installed game's skin, else (for the windows that show the game found) the
	 * pictures made from that game, else null for the plain look.
	 */
	private SkinCache.Art setupArt(final SetupWindow window, final GameImportRunner runner) {
		final SkinCache.Art installed = installedArt();
		if (installed != null) {
			return installed;
		}
		return window.art == SetupWindow.Art.FOUND ? foundArt(runner) : null;
	}

	private SharedPreferences launcherPreferences() {
		return getSharedPreferences(LauncherKeys.PREFERENCES, MODE_PRIVATE);
	}

	private SkinCache.Art installedArt() {
		if (!this.installedArtLooked) {
			this.installedArtLooked = true;
			final File iniFile = SkinCache.iniFile(this);
			if (this.appHasData && iniFile.isFile()) {
				try {
					final DataTable ini = AndroidLauncher.loadWarsmashIni(iniFile);
					final SkinCache cache = SkinCache.forConfiguration(this, ini, SkinChoice
							.resolve(launcherPreferences().getString(LauncherKeys.KEY_SKIN, null),
									SkinCache.hasReforged(this), SkinCache.hasForsaken(this)));
					if ((cache != null) && cache.isCurrent()) {
						this.installedArt = new SkinCache.Art(cache);
					}
				}
				catch (final IOException | RuntimeException e) {
					Log.w(TAG, "The installed game's art could not be read", e);
				}
			}
		}
		return this.installedArt;
	}

	/** The pictures of the game that is being looked at, once they are made; they are made in the background. */
	private SkinCache.Art foundArt(final GameImportRunner runner) {
		final GameSetup.Found found = this.gameSetup.found();
		final File folder;
		final boolean casc;
		final String locale;
		boolean reforged = false;
		if ((runner != null) && (runner.flow.phase() != GameImport.Phase.IDLE)) {
			folder = runner.flow.source();
			casc = false;
			locale = runner.flow.plan() == null ? "" : runner.flow.plan().locale;
		}
		else if (found != null) {
			folder = found.folder;
			casc = !found.needsImport();
			locale = found.locale;
			reforged = found.graphicsNames().contains("HD") || found.graphicsNames().contains("DE");
		}
		else {
			return null;
		}
		final String key = folder + "|" + casc;
		if (!key.equals(this.foundArtKey)) {
			this.foundArtKey = key;
			this.foundArt = null;
			this.foundCache = null;
			final String section = GameArtSource.dataSources(folder, casc);
			if (section != null) {
				final String skin = SkinChoice.resolve(launcherPreferences().getString(LauncherKeys.KEY_SKIN, null),
						reforged);
				try {
					final DataTable ini = new DataTable(com.etheller.warsmash.util.StringBundle.EMPTY);
					ini.readTXT(new java.io.ByteArrayInputStream(section.getBytes(StandardCharsets.UTF_8)), true);
					final SkinCache cache = SkinCache.forSetup(this, ini, skin);
					if (cache != null) {
						this.foundCache = cache;
						new Thread(() -> {
							try {
								cache.prepareSetup(ini, locale, new boolean[1]);
							}
							catch (final IOException | RuntimeException | LinkageError e) {
								Log.w(TAG, "The found game's art could not be made", e);
							}
							runOnUiThread(() -> {
								// A window made again after a turn of the screen makes its own pictures.
								if (!isDestroyed() && key.equals(this.foundArtKey) && cache.setupReady()) {
									this.foundArt = new SkinCache.Art(cache);
									watchSetup();
								}
							});
						}, "SetupArt").start();
					}
				}
				catch (final IOException | RuntimeException e) {
					Log.w(TAG, "The found game's art could not be read", e);
				}
			}
		}
		return this.foundArt;
	}

	// ---------------------------------------------------------------- import your game

	/** What the buttons of the windows do. */
	private void setupAct(final SetupWindow.Act act) {
		final GameImportRunner runner = GameImportService.existing();
		final boolean importing = (runner != null) && (runner.flow.phase() != GameImport.Phase.IDLE);
		switch (act) {
		case CANCEL:
			setupCancel(runner, importing);
			return;
		case CHOOSE_FOLDER:
		case ANOTHER_FOLDER:
			if (importing) {
				runner.close();
				runner.flow.reset();
			}
			this.gameSetup.reset();
			this.setupStage = 0;
			this.importDone = false;
			watchSetup();
			chooseFolder();
			return;
		case CONTINUE:
			if (this.gameSetup.phase() == GameSetup.Phase.FOUND) {
				this.setupStage = 2;
				this.gameSetup.useWhereItIs(appDataFolder());
				break;
			}
			gateContinue();
			return;
		case IMPORT_FILE:
			this.importProblem = null;
			this.importDone = false;
			if ((this.packageZip != null) && this.packageZip.canRead() && (this.gateStatus() == Status.MISSING)) {
				final File zipFile = this.packageZip;
				startImport(zipFile.getName(), () -> DataPackage.open(zipFile));
			}
			else {
				chooseZip();
			}
			return;
		case ALLOW_ACCESS:
			requestAllFilesAccess();
			return;
		case USE_APP_FOLDER:
			this.dataFolder = appDataFolder();
			this.chosenFolder = this.dataFolder;
			this.writeFailed = false;
			this.importProblem = null;
			this.pickProblem = null;
			this.movedState = 0;
			refresh();
			return;
		case IMPORT: {
			final GameSetup.Found found = this.gameSetup.found();
			if (found != null) {
				final File folder = found.folder;
				this.gameSetup.reset();
				this.setupStage = 0;
				planGameImport(folder);
			}
			else if (this.oldGame != null) {
				planGameImport(this.oldGame);
			}
			return;
		}
		case RETRY:
			if (!importing) {
				this.writeFailed = false;
				gateContinue();
				return;
			}
			if (importing) {
				final File source = runner.flow.source();
				if (source != null) {
					runner.plan(source);
				}
			}
			break;
		case CLOSE:
			if (importing) {
				final File source = runner.flow.source();
				runner.close();
				runner.flow.reset();
				if (source != null) {
					beginSetup(source);
					return;
				}
			}
			break;
		case REPORT:
			if (importing) {
				makeImportReport(runner);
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
				startBuildService(runner);
				runner.build();
			}
			break;
		case PLAY:
			if (!importing) {
				gateContinue();
				return;
			}
			if (importing) {
				runner.flow.reset();
				this.dataFolder = appDataFolder();
				this.chosenFolder = this.dataFolder;
				this.writeFailed = false;
				this.importProblem = null;
				this.pickProblem = null;
				refresh();
				return;
			}
			break;
		case ASK_DELETE_ORIGINALS:
			if (runner != null) {
				runner.state.askingDelete = true;
			}
			break;
		case KEEP_ORIGINALS:
			if (runner != null) {
				runner.state.askingDelete = false;
			}
			break;
		case DELETE_ORIGINALS:
			if (importing) {
				deleteOriginals(runner);
			}
			break;
		default:
			break;
		}
		watchSetup();
	}

	/**
	 * Cancel goes back to where the player came from: a build is stopped (what it wrote is kept) and the window of the
	 * game shows again; any other window leaves the import, for the launcher when the window was opened from it, and
	 * for the gate otherwise.
	 */
	private void setupCancel(final GameImportRunner runner, final boolean importing) {
		final ImportJob job = importJob;
		if (job != null) {
			job.cancelled = true;
			watchImport();
			return;
		}
final GameImport.Phase phase = importing ? runner.flow.phase() : GameImport.Phase.IDLE;
		if ((phase == GameImport.Phase.PLANNING) || (phase == GameImport.Phase.RUNNING)
				|| (phase == GameImport.Phase.PAUSED)) {
			runner.cancel();
			watchSetup();
			return;
		}
		final boolean tftRefused = importing && (runner.flow.failure() == GameImport.Failure.TFT_REQUIRED);
		final File source = importing ? runner.flow.source() : null;
		if (importing) {
			runner.close();
			runner.flow.reset();
		}
		this.gameSetup.reset();
		this.setupStage = 0;
		this.setupPending = false;
		if (!tftRefused && (source != null) && !this.appHasData) {
			beginSetup(source);
			return;
		}
		leaveWindow();
	}

	/**
	 * Back from a window that asked for something: to the launcher when a game is installed (the window was opened from
	 * it, or the game data in use is the one to go on with), else to the first window.
	 */
	private void leaveWindow() {
		this.checks++;
		this.gateChecking = null;
		this.importDone = false;
		if (installed()) {
			if (getIntent().getBooleanExtra(EXTRA_OPEN, false)) {
				finish();
				return;
			}
			final String saved = getSharedPreferences(PREFERENCES, MODE_PRIVATE).getString(KEY_DATA_FOLDER, null);
			this.dataFolder = (saved != null) && this.savedUsable ? new File(saved) : appDataFolder();
			this.chosenFolder = this.dataFolder;
			this.kind = DataFolderCheck.detect(this.dataFolder);
			if ((this.kind != DataFolderCheck.Kind.NONE) && start()) {
				return;
			}
		}
		this.dataFolder = null;
		this.chosenFolder = null;
		this.kind = DataFolderCheck.Kind.NONE;
		this.importProblem = null;
		this.pickProblem = null;
		this.contentProblems = Collections.emptyList();
		this.oldGame = null;
		this.packageZip = null;
		this.zip = null;
		watchSetup();
	}

	/** The folder in the window is the game data to use: the launcher opens (a CASC game first gets its pointer). */
	private void gateContinue() {
		// A second tap before the window is gone would open the launcher twice.
		if (isFinishing() || (!this.writeFailed && (this.kind == DataFolderCheck.Kind.NONE))) {
			return;
		}
		this.writeFailed = false;
		if ((this.kind == DataFolderCheck.Kind.CASC) && (this.setupStage == 0)
				&& (GamePointer.location(this.dataFolder) == null)) {
			beginSetup(this.dataFolder);
		}
		else {
			start();
		}
	}

	/** Reads the game in the folder; its build starts by itself once the plan allows it. */
	private void planGameImport(final File game) {
		final GameImportRunner runner = GameImportService.runner(this);
		if (runner.flow.busy()) {
			watchSetup();
			return;
		}
		runner.state.askingDelete = false;
		runner.state.freedBytes = -1;
		runner.plan(game);
		watchSetup();
	}

	/** The same for a game of a picked document tree, which has no file path: it is read through the provider. */
	private void planGameImport(final Uri tree, final DocumentTreeAccess access) {
		final GameImportRunner runner = GameImportService.runner(this);
		if (runner.flow.busy()) {
			watchSetup();
			return;
		}
		runner.state.askingDelete = false;
		runner.state.freedBytes = -1;
		// The picked folder may have changed since the access listed it for the check that found the game.
		access.invalidate();
		runner.plan(new File(String.valueOf(tree.getLastPathSegment())), access, keepTree(tree));
		watchSetup();
	}

	/** The service keeps the build going away from this window; without it the build runs while the window is open. */
	private void startBuildService(final GameImportRunner runner) {
		if (!LanSessionService.notificationsAllowed(this)) {
			LanSessionService.requestNotificationPermission(this, REQUEST_NOTIFICATIONS);
		}
		try {
			GameImportService.start(this);
		}
		catch (final RuntimeException e) {
			Log.w(TAG, "The import service did not start", e);
			runner.flow.log("service " + e);
		}
	}

	/** Only when the player says so, and only the archives the build read. */
	private void deleteOriginals(final GameImportRunner runner) {
		final List<File> originals = GameImport.originals(runner.flow.source(), runner.target());
		runner.state.askingDelete = false;
		new Thread(() -> {
			final long freed = GameImport.deleteOriginals(originals);
			runner.flow.log("originals deleted " + freed);
			// The state is the build's, so a window made again meanwhile reads the result by itself.
			runner.state.freedBytes = freed;
			runOnUiThread(() -> {
				if (!isDestroyed()) {
					watchSetup();
				}
			});
		}, "GameImportDelete").start();
	}

	/** The build's log beside the phone's part of a problem report; the share sheet hands it on. */
	private void makeImportReport(final GameImportRunner runner) {
		final Context app = getApplicationContext();
		final List<String> log = runner.flow.logLines();
		new Thread(() -> {
			try {
				final File folder = CrashLogs.privateFolder(app);
				folder.mkdirs();
				final File logFile = new File(folder, "import-log.txt");
				final StringBuilder text = new StringBuilder("Game data import\n");
				for (final String line : log) {
					text.append(line).append('\n');
				}
				java.nio.file.Files.write(logFile.toPath(), text.toString().getBytes(StandardCharsets.UTF_8));
				final com.etheller.warsmash.launcher.ProblemReport.Request request = CrashLogs.reportRequest(app);
				request.facts.put("Game data import", runner.flow.failure() + " " + runner.flow.failedFile());
				request.sessionLogs.add(0, logFile);
				final com.etheller.warsmash.launcher.ProblemReport.Result result = com.etheller.warsmash.launcher.ProblemReport
						.write(request, folder, java.time.ZoneId.systemDefault());
				runOnUiThread(() -> {
					if (!isDestroyed()) {
						CrashLogs.share(this, result.file, "Warsmash game data import");
					}
				});
			}
			catch (final IOException | RuntimeException e) {
				Log.e(TAG, "The import report could not be made", e);
				runOnUiThread(() -> android.widget.Toast
						.makeText(app, R.string.import_report_failed, android.widget.Toast.LENGTH_LONG).show());
			}
		}, "GameImportReport").start();
	}

	/** A picked file of a game (war3.mpq): its folder is taken as the chosen one, which then offers the import. */
	private void useGameFile(final Uri document) {
		String documentId = null;
		try {
			documentId = DocumentsContract.getDocumentId(document);
		}
		catch (final IllegalArgumentException e) {
			Log.w(TAG, "Not a document: " + document, e);
		}
		final StorageTree.Result result = StorageTree.resolve(document.getAuthority(), documentId,
				Environment.getExternalStorageDirectory(),
				Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
				row -> downloadsLocation(this, row));
		final File folder = result.ok() ? result.folder.getParentFile() : null;
		if (folder == null) {
			this.pickProblem = treeProblemText(this, result.ok() ? StorageTree.Problem.INVALID : result.problem,
					document, false);
			this.importProblem = null;
			show(null);
			return;
		}
		this.dataFolder = folder;
		this.chosenFolder = folder;
		this.writeFailed = false;
		this.importProblem = null;
		this.pickProblem = null;
		this.setupPending = true;
		this.movedState = 0;
		this.importDone = false;
		refresh();
		if (lacksStorageAccess() && !isInAppFolder(folder)) {
			requestAllFilesAccess();
		}
	}

	private boolean start() {
		final File appFolder = EngineResources.appFolder(this);
		try {
			EngineResources.ensureCurrent(this);
			// The engine folder is listed as a data source only if it exists; scripts and maps are placed there later.
			new File(appFolder, "engine").mkdirs();
			writeIni(new File(appFolder, AndroidLauncher.INI_FILE_NAME), DataFolderCheck.dataSourcesSection(this.kind,
					this.dataFolder, EngineResources.folder(this), new File(appFolder, "engine")));
		}
		catch (final IOException e) {
			Log.e(TAG, "Unable to write the engine configuration", e);
			this.writeFailed = true;
			if (this.setupPanel != null) {
				refresh();
			}
			return false;
		}
		final SharedPreferences.Editor editor = getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit();
		editor.putString(KEY_DATA_FOLDER, this.dataFolder.getAbsolutePath());
		editor.apply();
		mirrorDataFolder();
		ProfileStorageAndroid.recheck(this);

		final Bundle extras = getIntent().getExtras();
		// A map asked for by name starts at once; otherwise the launcher opens.
		final boolean map = (extras != null) && extras.containsKey(AndroidLauncher.EXTRA_LOAD_FILE);
		final Intent intent = new Intent(this, map ? AndroidLauncher.class : LauncherActivity.class);
		if (extras != null) {
			intent.putExtras(extras);
			intent.removeExtra(EXTRA_OPEN);
		}
		startActivity(intent);
		finish();
		return true;
	}

	/** Keeps the data folder beside the profiles, where a reinstall finds it; a folder of the app itself is lost anyway. */
	private void mirrorDataFolder() {
		if (!ProfileStorageAndroid.wanted(this) || lacksStorageAccess() || isInAppFolder(this.dataFolder)) {
			return;
		}
		LauncherSettingsMirror.writeDataFolder(LauncherSettingsMirror.file(Environment.getExternalStorageDirectory()),
				this.dataFolder.getAbsolutePath());
	}

	private void writeIni(final File iniFile, final String dataSources) throws IOException {
		final ByteArrayOutputStream configuration = new ByteArrayOutputStream();
		configuration.write(dataSources.getBytes(StandardCharsets.UTF_8));
		configuration.write('\n');
		try (InputStream template = getAssets().open(INI_TEMPLATE)) {
			final byte[] buffer = new byte[4096];
			int read;
			while ((read = template.read(buffer)) != -1) {
				configuration.write(buffer, 0, read);
			}
		}
		// The touch thresholds and the in-game graphics are the player's own (Options) and outlive a change of game data.
		EngineSettings.replaceConfiguration(iniFile, configuration.toString("UTF-8"));
	}
}
