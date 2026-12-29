package com.etheller.warsmash.android;

import static com.etheller.warsmash.launcher.LauncherKeys.KEY_PROFILES_SHARED;
import static com.etheller.warsmash.launcher.LauncherKeys.PREFERENCES;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Environment;
import android.util.Log;

import com.etheller.warsmash.launcher.CustomKeys;
import com.etheller.warsmash.launcher.ProfileMirror;
import com.etheller.warsmash.launcher.ProfileStorage;
import com.etheller.warsmash.launcher.StorageRoot;
import com.etheller.warsmash.parsers.jass.PreloadFiles;

/**
 * Where the profiles are on Android: in WC3-Android/Profiles of the shared storage, which an uninstall leaves, when
 * the player wants that (the default) and the app has all files access; else in the private files, as before. Decided
 * once when the process starts, because the launcher and the engine hold the folders they were given.
 */
final class ProfileStorageAndroid {
	private static final String TAG = "ProfileStorage";
	/** Set when the private Save and Replay have been copied to the shared folder; cleared when the choice changes. */
	private static final String KEY_MOVED_IN = "profilesMovedIn";
	/** Set when the shared folder has been copied to the private files after the player turned the choice off. */
	private static final String KEY_MOVED_OUT = "profilesMovedOut";

	/** Set when the background copy is done; the next start copies once more what was saved since, then sets MOVED_IN. */
	private static final String KEY_MOVE_PENDING = "profilesMovePending";
	/** Set when the private CustomMapData of an earlier version has been copied to the shared folder. */
	private static final String KEY_PRELOAD_MOVED = "profilesPreloadMoved";
	/** Set when the private CustomKeys.txt of an earlier version has been copied to the shared folder. */
	private static final String KEY_KEYS_MOVED = "profilesKeysMoved";
	/** Set when the choice is turned on again after the private files were in use: their keys are the latest. */
	private static final String KEY_KEYS_PRIVATE = "profilesKeysPrivate";

	private static File active;
	private static boolean moving;
	private static String state = "";

	private ProfileStorageAndroid() {
	}

	/** Called by the application before anything reads or writes a profile. A failure leaves the private storage. */
	static synchronized void init(final Context context) {
		choose(context);
		if (active == null) {
			// Profiles whose folders are here but whose names a restored or cut-off preferences file lost come back.
			try {
				final SharedPreferences preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
				final int added = ProfileMirror.restore(new Profiles(context, preferences), context.getFilesDir());
				if (added > 0) {
					Log.w(TAG, "Brought " + added + " profile(s) back into the list from their folders");
				}
			}
			catch (final RuntimeException e) {
				Log.e(TAG, "Unable to rebuild the profile list from the folders", e);
			}
		}
	}

	private static void choose(final Context context) {
		final SharedPreferences preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
		final boolean wanted = preferences.getBoolean(KEY_PROFILES_SHARED, true);
		final File folder = ProfileStorage.sharedFolder(Environment.getExternalStorageDirectory());
		active = null;
		StorageRoot.set(null);
		CustomKeys.setEarlierFile(null);
		CustomKeys.setTwinFile(null);
		try {
			final boolean access = allFilesAccess(context);
			if (!wanted) {
				state = "private";
				if (access && !preferences.getBoolean(KEY_MOVED_OUT, false)) {
					background(() -> moveOut(context, preferences, folder));
				}
				return;
			}
			if (!access || !ProfileStorage.writable(folder)) {
				state = access ? "unwritable" : "noaccess";
				return;
			}
			if (!preferences.getBoolean(KEY_MOVED_IN, false)) {
				final File privateRoot = context.getFilesDir();
				if (!preferences.getBoolean(KEY_MOVE_PENDING, false) && !ProfileStorage.hasFiles(privateRoot)) {
					// Nothing to copy, so the shared folder is used at once.
					preferences.edit().putBoolean(KEY_MOVED_IN, true).commit();
				}
				else if (!preferences.getBoolean(KEY_MOVE_PENDING, false)) {
					// The copy can take long, so it runs off the main thread while the private storage stays in use;
					// what is saved meanwhile is copied by the incremental pass of the next start, before the switch.
					state = "private";
					if (!moving) {
						moving = true;
						background(() -> moveIn(context, preferences, folder));
					}
					return;
				}
				else if (copyFolders(privateRoot, folder)) {
					preferences.edit().putBoolean(KEY_MOVED_IN, true).putBoolean(KEY_MOVE_PENDING, false).commit();
				}
				else {
					state = "private";
					return;
				}
			}
			movePreloadFiles(context, preferences, folder);
			moveCustomKeys(context, preferences, folder);
			ProfileStorage.pruneEmpty(new File(folder, ProfileStorage.CONFLICTS));
			active = folder;
			StorageRoot.set(folder);
			state = "shared";
			final Profiles profiles = new Profiles(context, preferences);
			ProfileMirror.restore(profiles, folder);
			ProfileMirror.write(profiles, folder);
		}
		catch (final RuntimeException e) {
			Log.e(TAG, "Profiles stay in the private storage", e);
			active = null;
			StorageRoot.set(null);
			state = "failed";
		}
	}

	/**
	 * Looks again for the shared folder when it was out of reach at the start (access was not allowed yet) and is
	 * usable now. Called while the launcher is not open yet, so that no one holds the private folders.
	 */
	static synchronized void recheck(final Context context) {
		if (("noaccess".equals(state) || "unwritable".equals(state)) && allFilesAccess(context)) {
			init(context);
		}
	}

	private static void background(final Runnable work) {
		final Thread thread = new Thread(() -> {
			try {
				work.run();
			}
			catch (final RuntimeException e) {
				Log.e(TAG, "Moving the profiles failed", e);
			}
		}, "ProfileMove");
		thread.setDaemon(true);
		thread.start();
	}

	/** Private Save and Replay into the shared folder; nothing is overwritten or deleted. */
	private static boolean moveIn(final Context context, final SharedPreferences preferences, final File folder) {
		try {
			if (!copyFolders(context.getFilesDir(), folder)) {
				return false;
			}
			preferences.edit().putBoolean(KEY_MOVE_PENDING, true).commit();
			return true;
		}
		finally {
			moving = false;
		}
	}

	/** The shared folder into the private storage, for a player who turned the choice off; the shared copy stays. */
	private static void moveOut(final Context context, final SharedPreferences preferences, final File folder) {
		if (!folder.isDirectory()) {
			preferences.edit().putBoolean(KEY_MOVED_OUT, true).commit();
			return;
		}
		final File shared = new File(folder, CustomKeys.FILE);
		final File own = new File(context.getFilesDir(), CustomKeys.FILE);
		final File conflicts = new File(folder, ProfileStorage.CONFLICTS);
		if (copyFolders(folder, context.getFilesDir()) && (preferences.getBoolean(KEY_KEYS_MOVED, false)
				? CustomKeys.takeOver(shared, own, stamped(conflicts)) : copyKeys(shared, own, conflicts))) {
			final Profiles profiles = new Profiles(context, preferences);
			ProfileMirror.restore(profiles, folder);
			preferences.edit().putBoolean(KEY_MOVED_OUT, true).commit();
		}
	}

	/**
	 * The save codes that maps wrote to the private storage before they went to the shared folder, copied once; the
	 * profiles had been moved by then, so the move flags do not cover them.
	 */
	private static void movePreloadFiles(final Context context, final SharedPreferences preferences, final File folder) {
		if (preferences.getBoolean(KEY_PRELOAD_MOVED, false)) {
			return;
		}
		final File conflicts = new File(new File(folder, ProfileStorage.CONFLICTS),
				new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()));
		final ProfileStorage.Result result = ProfileStorage.copyTree(new File(context.getFilesDir(), PreloadFiles.FOLDER),
				new File(folder, PreloadFiles.FOLDER), new File(conflicts, PreloadFiles.FOLDER));
		Log.i(TAG, PreloadFiles.FOLDER + " private -> " + folder + ": copied " + result.copied + ", same "
				+ result.skipped + ", kept apart " + result.conflicts + ", failed " + result.failed.size());
		if (result.ok()) {
			preferences.edit().putBoolean(KEY_PRELOAD_MOVED, true).commit();
		}
	}

	/**
	 * The player's keys that the hotkey editor kept in the private storage, copied once to the shared folder, where the
	 * player sees them and an uninstall leaves them. From then on the private file follows the shared one, a reset
	 * included, so that it never brings older keys back. When the copy fails, the engine and the editor read the private
	 * file until it works.
	 */
	private static void moveCustomKeys(final Context context, final SharedPreferences preferences, final File folder) {
		final File own = new File(context.getFilesDir(), CustomKeys.FILE);
		final File shared = new File(folder, CustomKeys.FILE);
		final File conflicts = new File(folder, ProfileStorage.CONFLICTS);
		if (preferences.getBoolean(KEY_KEYS_PRIVATE, false)) {
			if (!CustomKeys.takeOver(own, shared, stamped(conflicts))) {
				CustomKeys.setEarlierFile(own);
				return;
			}
			preferences.edit().putBoolean(KEY_KEYS_PRIVATE, false).putBoolean(KEY_KEYS_MOVED, true).commit();
		}
		else if (!preferences.getBoolean(KEY_KEYS_MOVED, false)) {
			if (!copyKeys(own, shared, conflicts)) {
				CustomKeys.setEarlierFile(own);
				return;
			}
			preferences.edit().putBoolean(KEY_KEYS_MOVED, true).commit();
		}
		CustomKeys.takeOver(shared, own, stamped(conflicts));
		CustomKeys.setTwinFile(own);
	}

	private static File stamped(final File conflicts) {
		return new File(conflicts, new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()));
	}

	/** The keys and the layout file that sits beside them. */
	private static boolean copyKeys(final File from, final File to, final File conflicts) {
		final File apart = new File(conflicts, new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()));
		boolean ok = copyOneLogged(from, to, new File(apart, CustomKeys.FILE));
		ok &= copyOneLogged(CustomKeys.layoutFile(from), CustomKeys.layoutFile(to),
				new File(apart, CustomKeys.LAYOUT_FILE));
		return ok;
	}

	private static boolean copyOneLogged(final File from, final File to, final File conflict) {
		final ProfileStorage.Result result = ProfileStorage.copyOne(from, to, conflict);
		Log.i(TAG, from.getName() + " " + from + " -> " + to + ": copied " + result.copied + ", same "
				+ result.skipped + ", kept apart " + result.conflicts + ", failed " + result.failed.size());
		return result.ok();
	}

	private static boolean copyFolders(final File from, final File to) {
		final File conflicts = new File(new File(to, ProfileStorage.CONFLICTS),
				new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()));
		boolean ok = true;
		for (final String name : ProfileStorage.FOLDERS) {
			final ProfileStorage.Result result = ProfileStorage.copyTree(new File(from, name), new File(to, name),
					new File(conflicts, name));
			Log.i(TAG, name + " " + from + " -> " + to + ": copied " + result.copied + ", same " + result.skipped
					+ ", kept apart " + result.conflicts + ", failed " + result.failed.size() + ", unverified "
					+ result.unverified.size());
			ok &= result.ok();
		}
		return ok;
	}

	static boolean allFilesAccess(final Context context) {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
			return Environment.isExternalStorageManager();
		}
		return context.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
	}

	/** Save in the folder the profiles are kept in. */
	static File saves(final Context context) {
		return new File(active != null ? active : context.getFilesDir(), "Save");
	}

	/** The shared folder the profiles are in now, or null while they are in the private storage. */
	static File active() {
		return active;
	}

	/** Why the profiles are where they are: shared, private (the player's choice), noaccess, unwritable or failed. */
	static String state() {
		return state;
	}

	/** The player's choice, which takes effect when the app starts next. */
	static boolean wanted(final Context context) {
		return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getBoolean(KEY_PROFILES_SHARED, true);
	}

	static void setWanted(final Context context, final boolean wanted) {
		final SharedPreferences preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
		final boolean keysPrivate = wanted && preferences.getBoolean(KEY_MOVED_OUT, false);
		preferences.edit().putBoolean(KEY_KEYS_PRIVATE, keysPrivate).putBoolean(KEY_PROFILES_SHARED, wanted)
				.putBoolean(KEY_MOVED_IN, false).putBoolean(KEY_MOVE_PENDING, false).putBoolean(KEY_MOVED_OUT, false).commit();
	}

	/** Writes the copy of the profile list beside the profiles (after a change, and for what the engine's menu did). */
	static void mirror(final Profiles profiles) {
		final File folder = active;
		if ((folder != null) && (profiles != null)) {
			ProfileMirror.write(profiles, folder);
		}
	}
}
