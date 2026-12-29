package com.etheller.warsmash.android;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.LocalDate;
import java.util.Date;
import java.util.function.BiConsumer;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.util.Log;
import android.widget.Toast;

import com.etheller.warsmash.launcher.CustomContent;
import com.etheller.warsmash.launcher.DiskWork;
import com.etheller.warsmash.launcher.LauncherKeys;
import com.etheller.warsmash.launcher.LauncherLanguage;
import com.etheller.warsmash.launcher.LauncherText;
import com.etheller.warsmash.launcher.PlayerBackup;

/** The backup of the player's files and its restoring, to and from the place picked in the system's file picker. */
final class BackupActions {
	static final int REQUEST_SAVE = 7304;
	static final int REQUEST_RESTORE = 7305;
	private static final String TAG = LauncherActivity.TAG;

	private final LauncherActivity activity;

	BackupActions(final LauncherActivity activity) {
		this.activity = activity;
	}

	static PlayerBackup of(final Context context, final Profiles profiles) {
		return new PlayerBackup(ProfileStorageAndroid.saves(context).getParentFile(), profiles, SkinCache.iniFile(context),
				"android");
	}

	void chooseTarget() {
		choose(new Intent(Intent.ACTION_CREATE_DOCUMENT).putExtra(Intent.EXTRA_TITLE,
				PlayerBackup.fileName(LocalDate.now())), REQUEST_SAVE);
	}

	void chooseBackup() {
		if (mayRestore()) {
			choose(new Intent(Intent.ACTION_OPEN_DOCUMENT), REQUEST_RESTORE);
		}
	}

	private void choose(final Intent intent, final int request) {
		try {
			this.activity.startActivityForResult(
					intent.addCategory(Intent.CATEGORY_OPENABLE).setType(PlayerBackup.TYPE), request);
		}
		catch (final ActivityNotFoundException e) {
			Log.w(TAG, "No file picker", e);
			show(request == REQUEST_SAVE ? R.string.backup_not_saved : R.string.backup_not_restored, null);
		}
	}

	/** The launcher on the screen: Android can make it anew while the work goes on, which then ends in the new one. */
	private static LauncherActivity shown;
	/** What is being done, as the title of its dialog; zero for nothing. */
	private static int busy;

	void launcherOpened() {
		shown = this.activity;
		if (busy != 0) {
			showBusy(this.activity);
		}
	}

	void launcherClosed() {
		if (shown == this.activity) {
			shown = null;
		}
	}

	private void show(final int title, final String line) {
		this.activity.dialogs.showMessage(this.activity.getString(title), line);
	}

	/** Nothing else can be done until the work is; the dialog has no button and does not close by tapping beside it. */
	private static void showBusy(final LauncherActivity launcher) {
		// Behind another dialog it would wait its turn while the lock fell on that one.
		launcher.dialogs.closeDialog();
		launcher.dialogs.showQuestion(launcher.getString(busy), null, new CharSequence[0], new Runnable[0]);
		launcher.dialogs.dialogLocked = true;
	}

	/** @param done gets the launcher that is open then, and whatever the work answers */
	private <T> void work(final int title, final DiskWork.Work<T> work, final BiConsumer<LauncherActivity, T> done) {
		busy = title;
		showBusy(this.activity);
		LauncherDisk.WORK.run(work, answer -> {
			busy = 0;
			if (shown != null) {
				shown.dialogs.closeDialog();
				done.accept(shown, answer);
			}
		});
	}

	void save(final Uri target) {
		final Context context = this.activity.getApplicationContext();
		final PlayerBackup backup = of(context, this.activity.profiles);
		work(R.string.backup_saving, () -> {
			try (OutputStream out = context.getContentResolver().openOutputStream(target, "wt")) {
				if (out == null) {
					throw new FileNotFoundException(target.toString());
				}
				backup.write(out);
				return true;
			}
			catch (final IOException | RuntimeException e) {
				Log.e(TAG, "The backup cannot be written", e);
				try {
					DocumentsContract.deleteDocument(context.getContentResolver(), target);
				}
				catch (final IOException | RuntimeException e2) {
					Log.w(TAG, "The broken backup stays", e2);
				}
				return false;
			}
		}, (launcher, saved) -> launcher.backups
				.show(Boolean.TRUE.equals(saved) ? R.string.backup_saved : R.string.backup_not_saved, null));
	}

	/** Asked again when the file is chosen and when the question is answered: the launcher goes on meanwhile. */
	private boolean mayRestore() {
		final boolean may = PlayerBackup.mayRestore(AndroidLauncher.isGameOpen(), UpdatePrompt.mayInstall(),
				MapsPage.isDownloading() || UpdatePrompt.isDownloading());
		if (!may) {
			show(R.string.backup_not_restored, this.activity.getString(R.string.backup_not_now));
		}
		return may;
	}

	private static CustomContent.Source source(final Context context, final Uri from) {
		return () -> {
			final InputStream in = context.getContentResolver().openInputStream(from);
			if (in == null) {
				throw new FileNotFoundException(from.toString());
			}
			return in;
		};
	}

	void askRestore(final Uri from) {
		final Context context = this.activity.getApplicationContext();
		final PlayerBackup.Problem[] problem = new PlayerBackup.Problem[1];
		LauncherDisk.WORK.run(() -> {
			try {
				return PlayerBackup.made(source(context, from));
			}
			catch (final PlayerBackup.BackupException e) {
				Log.w(TAG, "The backup cannot be read", e);
				problem[0] = e.problem;
				return null;
			}
		}, made -> {
			if (shown == null) {
				return;
			}
			final BackupActions open = shown.backups;
			if (problem[0] != null) {
				open.show(R.string.backup_not_restored, LauncherText.get(problem[0].text));
			}
			else if (open.mayRestore()) {
				open.askRestore(from, made);
			}
		});
	}

	private void askRestore(final Uri from, final Date made) {
		// Destructive: No comes first and is the plain way out.
		this.activity.dialogs.showQuestion(PlayerBackup.question(made), this.activity.getString(R.string.backup_ask_line),
				new CharSequence[] { this.activity.dialogs.glueLabel("NO", this.activity.getString(R.string.game_no)),
					this.activity.dialogs.glueLabel("YES", this.activity.getString(R.string.game_yes)) },
				new Runnable[] { null, () -> {
					if (mayRestore()) {
						restore(from);
					}
				} });
	}

	private void restore(final Uri from) {
		final Context context = this.activity.getApplicationContext();
		final PlayerBackup backup = of(context, this.activity.profiles);
		work(R.string.backup_restoring, () -> {
			try {
				backup.restore(source(context, from));
				readAnew(context);
				return "";
			}
			catch (final PlayerBackup.BackupException e) {
				Log.w(TAG, "The backup is not restored", e);
				return e.problem.text;
			}
		}, (launcher, problem) -> {
			if ("".equals(problem)) {
				Toast.makeText(context, R.string.backup_restored, Toast.LENGTH_LONG).show();
				// Every page, the look and the language are read anew.
				launcher.recreate();
			}
			else {
				launcher.backups.show(R.string.backup_not_restored,
						LauncherText.get(problem != null ? problem : PlayerBackup.Problem.FAILED.text));
			}
		});
	}

	/** What the process read at its start of the files and settings that a backup has just replaced. */
	static void readAnew(final Context context) {
		ProfileStorageAndroid.init(context);
		LauncherLanguage.use(context.getSharedPreferences(LauncherKeys.PREFERENCES, Context.MODE_PRIVATE)
				.getString(LauncherLanguage.KEY, LauncherLanguage.ENGLISH));
	}
}
