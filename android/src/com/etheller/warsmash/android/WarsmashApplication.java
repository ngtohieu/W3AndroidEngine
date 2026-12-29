package com.etheller.warsmash.android;

import java.io.ByteArrayOutputStream;
import java.security.MessageDigest;
import java.util.Locale;

import android.app.Application;
import android.content.ComponentCallbacks2;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.os.Build;

import com.etheller.interpreter.ast.util.JassLog;
import com.etheller.warsmash.BuildInfo;
import com.etheller.warsmash.launcher.BuildOrigin;
import com.etheller.warsmash.launcher.LauncherKeys;
import com.etheller.warsmash.launcher.LauncherLanguage;
import com.etheller.warsmash.launcher.LauncherText;
import com.etheller.warsmash.launcher.MapDownloads;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.BugShot;

/** Tells the engine which certificate this APK is signed with, so that it knows whether it is an official build. */
public class WarsmashApplication extends Application {
	private static volatile String signer = "";
	private final LanguageResources languageResources = new LanguageResources();

	@Override
	public void onCreate() {
		super.onCreate();
		PrefsRepair.run(this);
		MapDownloads.discard(MapsPage.downloadFile(this));
		AndroidSessionLog.start(this);
		JassLog.setFolder(CrashLogs.scriptLogFolder(this));
		BugShot.setEncoder(WarsmashApplication::jpeg);
		LauncherLanguage.use(getSharedPreferences(LauncherKeys.PREFERENCES, MODE_PRIVATE)
				.getString(LauncherLanguage.KEY, LauncherLanguage.ENGLISH));
		signer = signingCertificateSha256();
		BuildInfo.setSigningCertificate(signer);
		ProfileStorageAndroid.init(this);
		DataFolderActivity.useFolderCache(this);
		EngineResources.prepareInBackground(this);
		com.etheller.warsmash.movie.Movies.setOldVideoSupport(MovieActivity::decodesOldVideo);
		com.etheller.warsmash.lan.LanSessions.setNetwork(new AndroidLanNetwork(this));
		LauncherText.use((name, arguments) -> text(getResources(), name, arguments));
		LauncherText.useLanguages(language -> {
			final Configuration configuration = new Configuration(super.getResources().getConfiguration());
			configuration.setLocale(LauncherLanguage.locale(language));
			final Resources words = createConfigurationContext(configuration).getResources();
			return (name, arguments) -> text(words, name, arguments);
		});
	}

	/** The text by its resource name, the name itself for one that is not there. */
	private String text(final Resources words, final String name, final Object... arguments) {
		final int id = words.getIdentifier(name, "string", getPackageName());
		if (id == 0) {
			return name;
		}
		return arguments.length == 0 ? words.getString(id) : words.getString(id, arguments);
	}

	/** Capture a Bug's screenshot. */
	private static byte[] jpeg(final int[] argb, final int width, final int height, final int quality) {
		final Bitmap bitmap = Bitmap.createBitmap(argb, width, height, Bitmap.Config.ARGB_8888);
		try {
			final ByteArrayOutputStream out = new ByteArrayOutputStream(256 << 10);
			bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out);
			return out.toByteArray();
		}
		finally {
			bitmap.recycle();
		}
	}

	/** At the levels where the system takes cached processes (the app is hidden) or runs low, the caches go. */
	@Override
	public void onTrimMemory(final int level) {
		super.onTrimMemory(level);
		if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN || level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
				|| level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
			MemoryState.release(this, "trim " + MemoryState.levelName(level));
		}
		else {
			MemoryState.noteAsync(this, "trim " + MemoryState.levelName(level));
		}
	}

	@Override
	public void onLowMemory() {
		super.onLowMemory();
		MemoryState.release(this, "low memory");
	}

	/** The launcher's texts, which any page, notification and the game itself ask for, are in its language. */
	@Override
	public Resources getResources() {
		final Resources plain = super.getResources();
		return getBaseContext() == null ? plain : this.languageResources.get(this, plain);
	}

	/** The not-official notice or "Debug build" when this APK is not signed with the project's key, else an empty text. */
	static String originLabel(final Context context) {
		return BuildOrigin.label((context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0, signer);
	}

	/** The SHA-256 of the certificate the APK is signed with (the signer, not an earlier one it rotated from). */
	private String signingCertificateSha256() {
		try {
			final PackageManager manager = getPackageManager();
			Signature[] signatures;
			if (Build.VERSION.SDK_INT >= 28) {
				final PackageInfo info = manager.getPackageInfo(getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
				signatures = (info.signingInfo == null) ? null : info.signingInfo.getApkContentsSigners();
			}
			else {
				@SuppressWarnings("deprecation")
				final PackageInfo info = manager.getPackageInfo(getPackageName(), PackageManager.GET_SIGNATURES);
				@SuppressWarnings("deprecation")
				final Signature[] legacy = info.signatures;
				signatures = legacy;
			}
			// An APK signed by several keys is not signed by the project alone.
			if ((signatures == null) || (signatures.length != 1)) {
				return "";
			}
			final byte[] digest = MessageDigest.getInstance("SHA-256").digest(signatures[0].toByteArray());
			final StringBuilder hex = new StringBuilder();
			for (final byte b : digest) {
				hex.append(String.format(Locale.ROOT, "%02x", b & 0xFF));
			}
			return hex.toString();
		}
		catch (final Exception e) {
			return "";
		}
	}
}
