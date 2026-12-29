package com.etheller.warsmash.android;


import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.NoSuchFileException;

import android.animation.ValueAnimator;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.etheller.warsmash.launcher.DataContentCheck;
import com.etheller.warsmash.launcher.DataFolderCheck;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.SetupWindow;
import com.etheller.warsmash.launcher.SkinArt;
import com.etheller.warsmash.units.DataTable;

/** Prep: the art of the skin is prepared from the game data once, with its progress shown. */
final class PrepPage extends LauncherViews {
	private static final long FADE_MILLIS = 250;
	private boolean prepDrawnWithArt;
	private boolean prepBarDrawnWithArt;
	private TextView prepDetail;
	private SetupBars.Row prepRow;
	private View prepButtons;
	private View prepRetry;
	private View prepOther;
	private View prepImport;
	private float prepInner;
	private float prepButtonW;
	int prepDone;
	int prepTotal;

	PrepPage(final LauncherActivity activity) {
		super(activity);
	}

	void showPrep() {
		buildPrep();
		startPrep();
	}

	private void buildPrep() {
		this.activity.art = new SkinCache.Art(this.activity.cache);
		this.prepDrawnWithArt = this.activity.art.has(SkinArt.FONT);
		this.prepBarDrawnWithArt = barArtReady();
		final LauncherBoard b = this.activity.board;
		final FrameLayout prep = new FrameLayout(this.activity);
		final Bitmap background = this.activity.art.pageBackground();
		if (background != null) {
			prep.setBackground(new LauncherKit.CoverDrawable(background, 0.5f, Color.argb(0x59, 0, 0, 0)));
		}
		else {
			final GradientDrawable plain = new GradientDrawable();
			plain.setGradientType(GradientDrawable.RADIAL_GRADIENT);
			plain.setColors(new int[] { Color.rgb(0x12, 0x1A, 0x3A), Color.rgb(0x07, 0x0A, 0x18),
				Color.rgb(0x03, 0x04, 0x09) });
			plain.setGradientRadius(px(b.width) * 0.75f);
			plain.setGradientCenter(0.5f, 0.3f);
			prep.setBackground(plain);
		}
		final float x = (b.width - b.panelW) / 2;
		// The steps before this one are done: this is the same window the game's setup showed, one step further.
		final float extra = b.tablet ? 90 : 80;
		final float icon = b.tablet ? 110 : 76;
		final float headerY = b.tablet ? 40 : 24;
		final float doneY = headerY + icon + (b.tablet ? 24 : 14);
		final float rowGap = SetupBars.unit(b.tablet) * 0.45f;
		final float detailY = doneY + (3 * SetupBars.rowHeight(b.tablet)) + (4 * rowGap);
		final float detailH = b.body * 0.85f * 1.25f * 3;
		final float panelH = Math.max(b.panelH + extra,
				detailY + detailH + b.buttonH + (2 * b.panelFrame) + (b.tablet ? 16 : 8));
		final float y = (b.height - panelH) / 2;
		final FrameLayout panel = new FrameLayout(this.activity);
		panel.setBackground(panelFrame(b.panelFrame, Color.argb(0xCC, 0, 0, 0)));
		place(prep, panel, x, y, b.panelW, panelH);

		final ImageView mark = new ImageView(this.activity);
		mark.setImageResource(R.mipmap.ic_launcher);
		place(panel, mark, b.barInset, headerY, icon, icon);
		final float titleX = b.barInset + icon + (b.tablet ? 28 : 18);
		final TextView title = text(getString(R.string.setup_title), b.title, this.activity.art.gold());
		place(panel, title, titleX, headerY + ((icon - (b.title * 1.3f)) / 2), b.panelW - titleX - b.barInset, -1);
		final float inner = b.panelW - (2 * b.barInset);
		final LinearLayout rows = new LinearLayout(this.activity);
		rows.setOrientation(LinearLayout.VERTICAL);
		final SetupWindow.Step[] steps = { step(getString(R.string.setup_step_looking), 1),
			step(getString(R.string.setup_step_check), 1), step(getString(R.string.setup_step_art), 0) };
		for (int i = 0; i < steps.length; i++) {
			final SetupBars.Row row = new SetupBars.Row(this.activity, this.activity.art, steps[i],
					this.activity.art.text(), this.activity.art.text2(), this.activity.art.font(),
					SetupBars.smallSize(b.tablet) * this.activity.scale, px(SetupBars.barHeight(b.tablet)),
					px(SetupBars.unit(b.tablet)));
			final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.WRAP_CONTENT);
			params.topMargin = i == 0 ? 0 : px(rowGap);
			rows.addView(row, params);
			this.prepRow = row;
		}
		this.prepDetail = text("", b.body * 0.85f, this.activity.art.text2());
		final LinearLayout.LayoutParams detailParams = new LinearLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		detailParams.topMargin = px(rowGap * 1.5f);
		rows.addView(this.prepDetail, detailParams);
		place(panel, rows, b.barInset, doneY, inner, -1);

		final FrameLayout buttons = new FrameLayout(this.activity);
		final float buttonW = (inner - (b.tablet ? 32 : 24)) / 2;
		this.prepInner = inner;
		this.prepButtonW = buttonW;
		this.prepOther = button(getString(R.string.launcher_other_source), b.buttonH, b.buttonText,
				view -> this.activity.openGameData());
		place(buttons, this.prepOther, 0, 0, buttonW, b.buttonH);
		this.prepRetry = button(getString(R.string.data_folder_retry), b.buttonH, b.buttonText, view -> startPrep());
		place(buttons, this.prepRetry, inner - buttonW, 0, buttonW, b.buttonH);
		this.prepImport = button(getString(R.string.data_folder_import_file), b.buttonH, b.buttonText,
				view -> this.activity.openGameData(true));
		place(buttons, this.prepImport, inner - buttonW, 0, buttonW, b.buttonH);
		this.prepImport.setVisibility(View.GONE);
		buttons.setVisibility(View.GONE);
		place(panel, buttons, b.barInset, panelH - b.panelFrame - b.buttonH - (b.tablet ? 8 : 4), inner,
				b.buttonH);
		this.prepButtons = buttons;

		this.activity.setPage(prep, LauncherActivity.PAGE_PREP);
		showStep(this.prepDone, this.prepTotal, null);
	}

	private void startPrep() {
		this.prepButtons.setVisibility(View.GONE);
		this.prepDetail.setTextColor(this.activity.art.text2());
		this.prepDetail.setText(R.string.launcher_reading);
		this.prepDetail.setSingleLine(true);
		this.prepDetail.setOnLongClickListener(null);
		this.prepDetail.setLongClickable(false);
		final DataTable ini = this.activity.ini;
		if (!DataFolderCheck.hasGameData(ini.get("DataSources"))) {
			// Trying again cannot find a folder that moved or lost files, so only the choice of a source is offered.
			prepFailed(new NoSuchFileException(sourceProblem(ini)));
			return;
		}
		final SkinCache cache = this.activity.cache;
		final boolean[] cancelled = this.activity.cancelled;
		new Thread(() -> {
			try {
				// Listing a large folder can take seconds, so this is not done on the interface thread.
				final String lacking = lackingFile(ini);
				if (lacking != null) {
					throw new NoSuchFileException(lacking);
				}
				cache.prepare(ini, (done, total, name) -> this.activity.runOnUiThread(() -> {
					if (!this.activity.isFinishing() && (cache == this.activity.cache)) {
						showStep(done, total, name);
					}
				}), cancelled);
				this.activity.runOnUiThread(() -> {
					if (!cancelled[0] && !this.activity.isFinishing() && (cache == this.activity.cache)) {
						prepared();
					}
				});
			}
			catch (final IOException | RuntimeException e) {
				Log.e(LauncherActivity.TAG, "Unable to prepare the launcher art", e);
				this.activity.runOnUiThread(() -> {
					if (!this.activity.isFinishing() && (cache == this.activity.cache)) {
						prepFailed(e);
					}
				});
			}
		}, "LauncherPrep").start();
	}

	/** One step of the setup as the setup windows show it: its name, the part done and that part as a percent. */
	private SetupWindow.Step step(final String label, final double fraction) {
		return new SetupWindow("", SetupWindow.Art.INSTALLED)
				.step(label, fraction, getString(R.string.import_percent, (int) Math.round(fraction * 100))).steps().get(0);
	}

	/** The classic frame of the bars is made after the backdrop and font; the bars are drawn again once it exists. */
	private boolean barArtReady() {
		return this.activity.cache.reforged() || this.activity.cache.file(SkinArt.SLIDER_BORDER).isFile();
	}

	private void showStep(final int done, final int total, final String name) {
		this.prepDone = done;
		this.prepTotal = total;
		final int all = Math.max(total, this.activity.cache.total());
		this.prepRow.set(step(getString(R.string.setup_step_art), all == 0 ? 0 : Math.min(1, done / (float) all)));
		if (name != null) {
			this.prepDetail.setText(name);
		}
		// The backdrop, panel, bar and font are the first files made; from then on the screen draws with them.
		if ((!this.prepDrawnWithArt && this.activity.cache.file(SkinArt.FONT).isFile())
				|| (!this.prepBarDrawnWithArt && barArtReady())) {
			buildPrep();
		}
	}

	private void prepFailed(final Throwable error) {
		boolean missing = false;
		for (Throwable cause = error; (cause != null) && !missing; cause = cause.getCause()) {
			missing = (cause instanceof NoSuchFileException) || (cause instanceof FileNotFoundException);
		}
		String message = error.getMessage() != null ? error.getMessage() : error.getClass().getSimpleName();
		if (missing) {
			message = getString(R.string.launcher_source_missing, message);
		}
		else {
			message = getString(R.string.launcher_failed, message);
		}
		this.prepDetail.setTextColor(ERROR);
		this.prepDetail.setSingleLine(false);
		this.prepDetail.setEllipsize(null);
		this.prepDetail.setMaxLines(6);
		this.prepDetail.setText(message);
		final String copied = message;
		this.prepDetail.setOnLongClickListener(view -> {
			final ClipboardManager clipboard = (ClipboardManager) this.activity.getSystemService(Context.CLIPBOARD_SERVICE);
			if (clipboard != null) {
				clipboard.setPrimaryClip(ClipData.newPlainText("", copied));
				Toast.makeText(this.activity, R.string.launcher_copied, Toast.LENGTH_SHORT).show();
			}
			return true;
		});
		// Another try reads the same missing file, so a package to import takes its place beside the other folder.
		this.prepRetry.setVisibility(missing ? View.GONE : View.VISIBLE);
		this.prepImport.setVisibility(missing ? View.VISIBLE : View.GONE);
		this.prepButtons.setVisibility(View.VISIBLE);
	}

	private static String sourcePath(final DataTable ini) {
		String path = ini.get("DataSources").getField("Path00");
		if ((path.length() > 1) && path.startsWith("\"") && path.endsWith("\"")) {
			path = path.substring(1, path.length() - 1);
		}
		return path;
	}

	/** A file that an extracted folder lacks and the launcher or the game cannot do without; null when none. */
	private static String lackingFile(final DataTable ini) {
		if (!"Folder".equalsIgnoreCase(ini.get("DataSources").getField("Type00"))) {
			return null;
		}
		final File folder = new File(sourcePath(ini));
		final String lacking = DataContentCheck.missingRequiredFile(DataFolderCheck.detect(folder), folder);
		return lacking == null ? null : new File(folder, lacking.replace('\\', '/')).getPath();
	}

	/** The file of the configured source that the engine would open first and cannot find. */
	private static String sourceProblem(final DataTable ini) {
		final String path = sourcePath(ini);
		final File folder = new File(path);
		final boolean casc = "CASC".equalsIgnoreCase(ini.get("DataSources").getField("Type00"));
		final String missing = casc && folder.isDirectory() ? DataFolderCheck.missingCascFile(folder) : null;
		return missing == null ? path : new File(folder, missing).getPath();
	}

	/** The one transition of the launcher: Prep darkens to black and the next page lights up from it. */
	private void prepared() {
		// The first preparation of new data runs with the classic art and finds out what the data holds; the skin is
		// then the one the player chose as far as the data can draw it, else the one that goes with the data. The
		// stored choice is kept, for data that can draw it again.
		final String chosen = this.activity.chosenSkin();
		if (!this.activity.cache.skin().equals(chosen)) {
			this.activity.cache = SkinCache.forConfiguration(this.activity, this.activity.ini, chosen);
			if (!this.activity.cache.isCurrent()) {
				this.prepDone = 0;
				this.prepTotal = 0;
				showPrep();
				return;
			}
		}
		if (!ValueAnimator.areAnimatorsEnabled()) {
			this.activity.showAfterPrep();
			return;
		}
		final View curtain = new View(this.activity);
		curtain.setBackgroundColor(Color.BLACK);
		curtain.setAlpha(0);
		curtain.setClickable(true);
		this.activity.root.addView(curtain, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT));
		curtain.animate().alpha(1).setDuration(FADE_MILLIS).withEndAction(() -> {
			this.activity.showAfterPrep();
			curtain.bringToFront();
			curtain.animate().alpha(0).setDuration(FADE_MILLIS)
					.withEndAction(() -> this.activity.root.removeView(curtain));
		});
	}
}
