package com.etheller.warsmash.android;

import static com.etheller.warsmash.launcher.LauncherKeys.KEY_ANIMATED;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_MUSIC;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_SKIN;

import com.etheller.warsmash.launcher.LauncherKeys;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_UNLOCK_ASKED;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_UPDATE_CHECK;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_UPDATE_SKIPPED;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntConsumer;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Point;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.GraphicsSettings;
import com.etheller.warsmash.input.touch.ArenaSetting;
import com.etheller.warsmash.input.touch.ArenaSettings;
import com.etheller.warsmash.input.touch.CapturedMouse;
import com.etheller.warsmash.input.touch.MouseDirection;
import com.etheller.warsmash.input.touch.ControlScheme;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.TouchHudEditor;
import com.etheller.warsmash.input.touch.TouchHudLayout.Element;
import com.etheller.warsmash.input.touch.TouchHudGeometry;
import com.etheller.warsmash.input.touch.TouchHudPicture;
import com.etheller.warsmash.input.touch.TouchSettings;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.launcher.ArenaOptions;
import com.etheller.warsmash.launcher.ControlTips;
import com.etheller.warsmash.launcher.DataFolderCheck;
import com.etheller.warsmash.launcher.DataManifest;
import com.etheller.warsmash.launcher.GameCatalog;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.LauncherLanguage;
import com.etheller.warsmash.launcher.LauncherOptions;
import com.etheller.warsmash.launcher.NamedPlaces;
import com.etheller.warsmash.launcher.ProblemReport;
import com.etheller.warsmash.launcher.SkinArt;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.HeroArenaPlaces;

/** The launcher's own Options: its tabs of settings, most of them the engine's, in rows of grouped cells. */
final class OptionsPage extends LauncherViews {
	static final int TAB_GENERAL = 0;
	private static final int TAB_GAMEPLAY = 1;
	private static final int TAB_GRAPHICS = 2;
	private static final int TAB_SOUNDS = 3;
	private static final int TAB_CONTROLS = 4;
	private static final int TAB_ACCESSIBILITY = 5;
	static final int TAB_DEV = 6;

	int optionsTab = TAB_GENERAL;
	/** The campaigns the Dev tab lists, handed over by the read that asked for the page to be shown again. */
	private List<GameCatalog.UnlockEntry> unlockEntries;
	private boolean makingReport;
	final HotkeyEditorPage hotkeys;
	/** The list of the page shown, so that laying the same tab out again keeps its place. */
	private ScrollView scroll;

	private final AtomicBoolean readabilityWalking = new AtomicBoolean();
	private volatile TextView readabilityRow;
	private volatile File readabilityFolder;
	private volatile String readabilityFiles;

	OptionsPage(final LauncherActivity activity) {
		super(activity);
		this.hotkeys = new HotkeyEditorPage(activity, this);
	}

	void showOptions(final int tab) {
		final int kept = (this.scroll != null) && (tab == this.optionsTab)
				&& (this.activity.shown == LauncherActivity.PAGE_OPTIONS) ? this.scroll.getScrollY() : 0;
		this.optionsTab = tab;
		final LauncherBoard b = this.activity.board;
		final FrameLayout view = this.activity.homePage.shell(LauncherActivity.RAIL_OPTIONS);
		// Without a Back button the page reaches the bottom of the screen.
		final float fullH = b.contentH + b.fullExtra();
		final FrameLayout content = content(view, b.fullExtra());
		final LauncherOptions.Tab[] tabs = LauncherOptions.Tab.values();
		final int[] labels = new int[tabs.length];
		for (int i = 0; i < tabs.length; i++) {
			labels[i] = stringId(tabs[i].label);
		}
		final float top = addTabs(content, labels, tab, this::showOptions);
		final FrameLayout panel = framed(content, 0, top, b.contentW, fullH - top);
		final ScrollView scroll = new LauncherScroll(this.activity);
		this.scroll = scroll;
		scroll.setVerticalScrollBarEnabled(true);
		scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
		final LinearLayout rows = new LinearLayout(this.activity);
		rows.setOrientation(LinearLayout.VERTICAL);
		scroll.addView(rows, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.WRAP_CONTENT));
		place(panel, scroll, b.pageFrame, b.pageFrame, b.contentW - (2 * b.pageFrame),
				fullH - top - (2 * b.pageFrame));
		final EngineSettings engine = new EngineSettings(this.activity);
		if (!SkinCache.hasGraphics(this.activity, engine.graphicsSet())) {
			engine.setGraphicsSet(GraphicsSet.CLASSIC);
		}
		switch (tab) {
		case TAB_GAMEPLAY:
			gameplayRows(rows, engine);
			break;
		case TAB_GRAPHICS:
			graphicsRows(rows, engine);
			break;
		case TAB_SOUNDS:
			soundRows(rows, engine);
			break;
		case TAB_CONTROLS:
			controlRows(rows, engine);
			break;
		case TAB_ACCESSIBILITY:
			accessibilityRows(rows, engine);
			break;
		case TAB_DEV:
			devRows(rows, engine);
			break;
		default:
			generalRows(rows, engine);
			break;
		}
		if (b.tablet) {
			// The tablet's panel is as high as its rows, as the design draws it; a longer tab scrolls.
			int rowsH = 0;
			for (int i = 0; i < rows.getChildCount(); i++) {
				final int h = rows.getChildAt(i).getLayoutParams().height;
				rowsH = (h < 0) || (rowsH < 0) ? -1 : rowsH + h;
			}
			if (rowsH >= 0) {
				final int panelH = Math.min(px(fullH - top), rowsH + px(2 * b.pageFrame));
				panel.getLayoutParams().height = panelH;
				scroll.getLayoutParams().height = panelH - px(2 * b.pageFrame);
			}
		}
		this.activity.setPage(view, LauncherActivity.PAGE_OPTIONS);
		if (kept > 0) {
			scroll.post(() -> scroll.scrollTo(0, kept));
		}
	}

	/** A group row of the panel: its title on the line that sets it off, and its tip on the mark after it (null for none). */
	OptionRow group(final LinearLayout rows, final String label, final String tip) {
		final LauncherBoard b = this.activity.board;
		return new OptionRow(this, rows, label, tip, b.contentW - (2 * b.pageFrame), b.rowH);
	}

	private OptionRow group(final LinearLayout rows, final int label, final String tip) {
		return group(rows, getString(label), tip);
	}

	private OptionRow group(final LinearLayout rows, final int label) {
		return group(rows, getString(label), null);
	}

	/** A cell of a setting of the shared table: a check, a radio group or a slider from Low to High. */
	private void engineCell(final OptionRow row, final LauncherOptions.Row setting, final EngineSettings engine,
			final int tab) {
		if (!setting.shown(engine)) {
			return;
		}
		switch (setting.kind) {
		case CHECK:
			row.check(getString(stringId(setting.label)), setting.value(engine) != 0, on -> {
				setting.set(engine, on ? 1 : 0);
				if (setting.governs()) {
					showOptions(tab);
				}
				return true;
			});
			break;
		case RADIO:
			engineChoice(row, setting, engine, tab, true);
			break;
		default:
			row.slider(getString(stringId(setting.label)), setting.value(engine),
					getString(stringId(setting.choices.get(0))), getString(stringId(setting.choices.get(1))), null,
					(value, done) -> {
						if (done) {
							setting.set(engine, value);
						}
					}, true);
			break;
		}
	}

	/** A setting of several values as a dropdown, with its name before it unless the group's title already says it. */
	private void engineChoice(final OptionRow row, final LauncherOptions.Row setting, final EngineSettings engine,
			final int tab, final boolean named) {
		if (!setting.shown(engine)) {
			return;
		}
		final String[] choices = new String[setting.choices.size()];
		for (int i = 0; i < choices.length; i++) {
			choices[i] = getString(stringId(setting.choices.get(i)));
		}
		final IntConsumer changed = choice -> {
			setting.set(engine, choice);
			if (setting.governs()) {
				showOptions(tab);
			}
		};
		if (named) {
			row.line(getString(stringId(setting.label)), choices, setting.value(engine), changed);
		}
		else {
			row.choice(null, choices, setting.value(engine), changed);
		}
	}

	/** The tip of a cell that says when its setting takes effect, null for a cell that has no tip. */
	private String appliesTip(final LauncherOptions.Applies applies) {
		return applies.tip == null ? null : getString(stringId(applies.tip));
	}

	int stringId(final String name) {
		return this.activity.getResources().getIdentifier(name, "string", this.activity.getPackageName());
	}

	// ---------------------------------------------------------------- General

	private void generalRows(final LinearLayout rows, final EngineSettings engine) {
		final boolean reforgedHere = SkinCache.hasReforged(this.activity);
		// Forsaken Kingdom is only listed where the game data can draw it.
		final boolean forsakenHere = reforgedHere && SkinCache.hasForsaken(this.activity);
		final String[] skins = forsakenHere ? new String[] { SkinArt.CLASSIC_SKIN, SkinArt.REFORGED_SKIN,
			SkinArt.FORSAKEN_SKIN } : new String[] { SkinArt.CLASSIC_SKIN, SkinArt.REFORGED_SKIN };
		final List<String> names = new ArrayList<>();
		names.add(getString(R.string.launcher_classic));
		names.add(getString(reforgedHere ? R.string.launcher_reforged : R.string.options_reforged_locked));
		if (forsakenHere) {
			names.add(getString(R.string.launcher_forsaken));
		}
		final boolean[] offered = new boolean[skins.length];
		Arrays.fill(offered, true);
		offered[1] = reforgedHere;
		group(rows, R.string.options_interface)
				.radio(names.toArray(new String[0]), offered,
						Math.max(0, Arrays.asList(skins).indexOf(this.activity.cache.skin())),
						choice -> chooseSkin(skins[choice]), NamedPlaces.needsReforged(), null)
				.check(getString(R.string.options_animated), this.activity.preferences.getBoolean(KEY_ANIMATED, true),
						on -> {
							this.activity.preferences.edit().putBoolean(KEY_ANIMATED, on).apply();
							return true;
						})
				.done();
		languageRow(rows, engine);
		profileStorageRow(rows);
		final float backupW = this.activity.board.tablet ? 340 : 240;
		group(rows, R.string.options_group_backup, getString(R.string.options_group_backup_tip))
				.button(getString(R.string.backup_save), backupW, true, v -> this.activity.backups.chooseTarget())
				.button(getString(R.string.backup_restore), backupW, true, v -> this.activity.backups.chooseBackup())
				.done();
		final OptionRow updates = group(rows, R.string.options_group_updates).check(
				getString(R.string.options_check_updates), this.activity.preferences.getBoolean(KEY_UPDATE_CHECK, true),
				on -> {
					this.activity.preferences.edit().putBoolean(KEY_UPDATE_CHECK, on).apply();
					return true;
				});
		final String skipped = this.activity.preferences.getString(KEY_UPDATE_SKIPPED, "");
		if (!skipped.isEmpty()) {
			updates.caption(getString(R.string.options_cell_skipped, skipped)).button(
					getString(R.string.options_skipped_update_clear), this.activity.board.tablet ? 320 : 220, true, v -> {
						this.activity.preferences.edit().remove(KEY_UPDATE_SKIPPED).apply();
						showOptions(TAB_GENERAL);
					});
		}
		updates.done();
	}

	/**
	 * The launcher's own language, and the game's: the game is played in a language its data holds, so it is a choice
	 * only when the data holds several.
	 */
	private void languageRow(final LinearLayout rows, final EngineSettings engine) {
		final LauncherBoard b = this.activity.board;
		final OptionRow row = group(rows, R.string.options_group_language,
				getString(R.string.options_launcher_language_tip) + "\n" + getString(R.string.options_language_note));
		row.caption(getString(R.string.options_cell_launcher)).dropdown(LauncherLanguage.names(),
				LauncherLanguage.index(LauncherLanguage.current()), true, b.tablet ? 420 : 300,
				choice -> chooseLauncherLanguage(LauncherLanguage.codes()[choice]));
		final String played = DataFolderCheck.playedLanguage(this.activity.ini);
		final List<String> languages = DataFolderCheck.playableLanguages(this.activity.ini);
		row.caption(getString(R.string.options_cell_game));
		if (languages.size() > 1) {
			final String[] names = new String[languages.size()];
			for (int i = 0; i < names.length; i++) {
				names[i] = GameLanguage.displayName(languages.get(i));
			}
			row.dropdown(names, Math.max(0, languages.indexOf(played)), true, b.tablet ? 420 : 300,
					choice -> chooseLanguage(engine, languages.get(choice)));
		}
		else {
			row.info(played.isEmpty() ? getString(R.string.options_not_stated) : played, false);
		}
		row.done();
	}

	/** The pages are made again in the chosen language, starting with this one. */
	private void chooseLauncherLanguage(final String code) {
		this.activity.preferences.edit().putString(LauncherLanguage.KEY, code).apply();
		LauncherLanguage.use(code);
		showOptions(TAB_GENERAL);
	}

	/**
	 * Whether the profiles are kept in the shared storage (where an uninstall leaves them), and where they are now.
	 * The choice takes effect when the app starts next.
	 */
	private void profileStorageRow(final LinearLayout rows) {
		final boolean wanted = ProfileStorageAndroid.wanted(this.activity);
		final OptionRow row = group(rows, R.string.options_group_profiles).check(
				getString(R.string.options_cell_keep_profiles), wanted, on -> {
					ProfileStorageAndroid.setWanted(this.activity, on);
					showOptions(TAB_GENERAL);
					return true;
				});
		final String state = ProfileStorageAndroid.state();
		final File shared = ProfileStorageAndroid.active();
		final boolean blocked = "noaccess".equals(state) || "unwritable".equals(state) || "failed".equals(state);
		final String where;
		if (shared != null) {
			where = shared.getAbsolutePath();
		}
		else if ("noaccess".equals(state)) {
			where = getString(R.string.options_profiles_noaccess);
		}
		else if ("unwritable".equals(state)) {
			where = getString(R.string.options_profiles_unwritable);
		}
		else if ("failed".equals(state)) {
			where = getString(R.string.options_profiles_failed);
		}
		else {
			where = getString(R.string.options_profiles_private);
		}
		final TextView shown = row.info((wanted == (shared != null)) || blocked ? where
				: getString(R.string.options_profiles_restart, where), shared != null);
		row.done();
		if ("noaccess".equals(state) && (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)) {
			onTap(shown, false, v -> this.activity.startActivity(
					new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
							Uri.parse("package:" + this.activity.getPackageName()))));
			shown.setContentDescription(shown.getText());
		}
	}

	// ---------------------------------------------------------------- Gameplay

	private void gameplayRows(final LinearLayout rows, final EngineSettings engine) {
		final LauncherOptions.Row drag = LauncherOptions.DRAG_SCROLL;
		final OptionRow list = group(rows, null, null);
		list.slider(getString(R.string.options_cell_drag_speed), drag.value(engine), getString(R.string.options_slow),
				getString(R.string.options_fast), null, (value, done) -> {
					if (done) {
						drag.set(engine, value);
					}
				}, true);
		for (final LauncherOptions.Row row : new LauncherOptions.Row[] { LauncherOptions.FORMATION,
			LauncherOptions.TOOLTIPS, LauncherOptions.HERO_BARS, LauncherOptions.HEALTH_BARS,
			LauncherOptions.TEAM_HEALTH_BARS, LauncherOptions.GOLDMINE_COUNTER,
			LauncherOptions.COOLDOWN_NUMBERS }) {
			engineCell(list, row, engine, TAB_GAMEPLAY);
			list.alone();
		}
		list.done();
		final OptionRow heroColors = group(rows, R.string.options_hero_dots, getString(R.string.options_hero_dots_tip));
		engineChoice(heroColors, LauncherOptions.HERO_MINIMAP_COLORS, engine, TAB_GAMEPLAY, false);
		heroColors.done();
	}

	// ---------------------------------------------------------------- Graphics

	private void graphicsRows(final LinearLayout rows, final EngineSettings engine) {
		final LauncherBoard b = this.activity.board;
		final GraphicsSet[] sets = GraphicsSet.values();
		final String[] setNames = new String[sets.length];
		final boolean[] setsHere = new boolean[sets.length];
		for (int i = 0; i < sets.length; i++) {
			setsHere[i] = SkinCache.hasGraphics(this.activity, sets[i]);
			setNames[i] = getString(stringId(LauncherOptions.GRAPHICS_SETS[i][setsHere[i] ? 0 : 1]));
		}
		// The game falls back to Classic when the data lacks the chosen package, and so does the row.
		final int setChoice = GraphicsSet.fromIniName(engine.graphics(GraphicsSettings.KEY_SET, "")).ordinal();
		final GraphicsSet shownSet = sets[setsHere[setChoice] ? setChoice : 0];
		group(rows, R.string.options_ingame_graphics, appliesTip(LauncherOptions.Applies.NEXT_GAME))
				.radio(setNames, setsHere, setsHere[setChoice] ? setChoice : 0, choice -> {
					engine.setGraphics(GraphicsSettings.KEY_SET, sets[choice].getIniName());
					// The shadows row shows what the graphics set decides until the player chooses a mode, and the
					// HDR box is only open to the sets that have it.
					if ((engine.number("unitShadowMode", -1) < 0)
							|| ((sets[choice] == GraphicsSet.CLASSIC) != (shownSet == GraphicsSet.CLASSIC))) {
						showOptions(TAB_GRAPHICS);
					}
				}, NamedPlaces.needsHdGraphics(), null)
				.done();

		final String[] scaleNames = new String[LauncherOptions.RENDER_SCALES.length];
		for (int i = 0; i < scaleNames.length; i++) {
			scaleNames[i] = getString(stringId(LauncherOptions.RENDER_SCALES[i]));
		}
		int scalePercent;
		try {
			scalePercent = Integer
					.parseInt(engine.graphics(GraphicsSettings.KEY_RENDER_SCALE, "100").replace("%", "").trim());
		}
		catch (final NumberFormatException e) {
			scalePercent = 100;
		}
		// Sharpening is offered only below the full size, so it follows the scale as it changes.
		final boolean sharpenOpen = scalePercent < 100;
		final boolean hdrOpen = shownSet != GraphicsSet.CLASSIC;
		final String live = appliesTip(LauncherOptions.Applies.LIVE);
		final boolean heatHere = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q;
		final OptionRow display = group(rows, R.string.options_group_display,
				getString(R.string.options_render_scale) + ", " + getString(R.string.options_brightness) + ", "
						+ getString(R.string.options_frame_cap) + ", " + getString(R.string.options_perf_indicator) + ": "
						+ live + "\n" + getString(R.string.options_hdr) + ": "
						+ (hdrOpen ? appliesTip(LauncherOptions.Applies.NEXT_GAME) : getString(R.string.options_hdr_locked))
						+ (sharpenOpen ? "\n" + getString(R.string.options_sharpening_tip) : "")
						+ "\n" + getString(R.string.options_show_clock) + ": " + getString(R.string.options_show_clock_tip)
						+ "\n" + getString(R.string.options_show_apm) + ": " + getString(R.string.options_show_apm_tip)
						+ (heatHere ? "\n" + getString(R.string.options_heat) + ": " + getString(R.string.options_heat_tip)
								: ""));
		display.stops(getString(R.string.options_render_scale), scaleNames,
				GraphicsSettings.renderScaleChoice(scalePercent), choice -> {
					engine.setGraphics(GraphicsSettings.KEY_RENDER_SCALE,
							Integer.toString(GraphicsSettings.RENDER_SCALES[choice]));
					if ((GraphicsSettings.RENDER_SCALES[choice] < 100) != sharpenOpen) {
						showOptions(TAB_GRAPHICS);
					}
				}, true);
		display.check(getString(R.string.options_hdr),
				hdrOpen && GraphicsSettings.hdr(engine.graphics(GraphicsSettings.KEY_HDR, "")), on -> {
					engine.setGraphics(GraphicsSettings.KEY_HDR, on ? "1" : "0");
					return true;
				}, hdrOpen);
		// Its number, not Low and High, stands after the track, so that the tracks of the group start and end alike.
		final LauncherOptions.Row brightness = LauncherOptions.GAMMA;
		final TextView brightnessShown = text(Integer.toString(brightness.value(engine)), b.small, this.activity.art.text());
		display.slider(getString(R.string.options_brightness), brightness.value(engine), null, null, brightnessShown,
				(value, done) -> {
					brightnessShown.setText(Integer.toString(value));
					if (done) {
						brightness.set(engine, value);
					}
				}, true);
		if (sharpenOpen) {
			final String[] sharpenNames = new String[LauncherOptions.SHARPENING_NAMES.length];
			for (int i = 0; i < sharpenNames.length; i++) {
				sharpenNames[i] = getString(stringId(LauncherOptions.SHARPENING_NAMES[i]));
			}
			display.stops(getString(R.string.options_sharpening), sharpenNames,
					GraphicsSettings.sharpening(engine.graphics(GraphicsSettings.KEY_SHARPENING, ""), true),
					choice -> engine.setGraphics(GraphicsSettings.KEY_SHARPENING,
							GraphicsSettings.SHARPENING_LEVELS[choice]),
					true);
		}
		// Android always syncs to the screen, so the way to spare the device is to draw fewer frames.
		final String[] capNames = new String[LauncherOptions.FRAME_CAP_NAMES.length];
		for (int i = 0; i < capNames.length; i++) {
			capNames[i] = getString(stringId(LauncherOptions.FRAME_CAP_NAMES[i]));
		}
		display.stops(getString(R.string.options_frame_cap), capNames,
				LauncherOptions.frameCapChoice(engine.number(LauncherOptions.KEY_FRAME_CAP, 0)),
				choice -> engine.setNumber(LauncherOptions.KEY_FRAME_CAP, LauncherOptions.FRAME_CAPS[choice]), true);
		if (heatHere) {
			engineCell(display, LauncherOptions.HEAT_RELIEF, engine, TAB_GRAPHICS);
		}
		final LauncherOptions.Row perf = LauncherOptions.PERF_INDICATOR;
		final String[] perfNames = new String[perf.choices.size()];
		for (int i = 0; i < perfNames.length; i++) {
			perfNames[i] = getString(stringId(perf.choices.get(i)));
		}
		display.caption(getString(R.string.options_perf_indicator)).radio(perfNames, perf.value(engine),
				choice -> perf.set(engine, choice));
		engineCell(display, LauncherOptions.SHOW_CLOCK, engine, TAB_GRAPHICS);
		engineCell(display, LauncherOptions.SHOW_ACTIONS, engine, TAB_GRAPHICS);
		display.done();

		// Sizes the device's memory cannot hold are left out; one already stored is lowered while playing.
		int textureSize;
		try {
			textureSize = Integer.parseInt(engine.graphics(GraphicsSettings.KEY_TEXTURE_SIZE, ""));
		}
		catch (final NumberFormatException e) {
			textureSize = AndroidLauncher.defaultTextureSize(this.activity);
		}
		final int cap = GraphicsSettings.textureCap(AndroidLauncher.totalMemoryMb(this.activity), GraphicsSettings
				.compressionWanted(engine.graphics(GraphicsSettings.KEY_TEXTURE_COMPRESSION, ""), true));
		final List<Integer> sizeChoices = new java.util.ArrayList<>();
		final List<String> sizeNames = new java.util.ArrayList<>();
		for (int i = 0; i < GraphicsSettings.TEXTURE_SIZES.length; i++) {
			if ((cap <= 0) || (GraphicsSettings.limitToCap(GraphicsSettings.TEXTURE_SIZES[i],
					cap) == GraphicsSettings.TEXTURE_SIZES[i])) {
				sizeChoices.add(i);
				sizeNames.add(getString(stringId(LauncherOptions.TEXTURE_SIZES[i])));
			}
		}
		// What the game will use is the one shown as chosen.
		final int sizeIndex = LauncherOptions.textureSizeChoice(GraphicsSettings.limitToCap(textureSize, cap));
		final String textureTip = (cap > 0) && (GraphicsSettings.limitToCap(textureSize, cap) != textureSize)
				? getString(R.string.options_texture_limited,
						textureSize == 0 ? getString(R.string.options_texture_full) : Integer.toString(textureSize), cap)
				: (cap > 0 ? getString(R.string.options_texture_capped, cap) : null);
		final String next = appliesTip(LauncherOptions.Applies.NEXT_GAME);
		final OptionRow detail = group(rows, R.string.options_group_detail,
				(textureTip == null ? "" : textureTip + "\n") + getString(R.string.options_cell_textures) + ", "
						+ getString(R.string.options_shadow_quality) + ": " + next + "\n"
						+ getString(R.string.options_shadow_quality_tip) + "\n" + getString(R.string.options_fire_quality)
						+ ": " + getString(R.string.options_fire_quality_tip));
		detail.line(getString(R.string.options_cell_textures), sizeNames.toArray(new String[0]),
				Math.max(0, sizeChoices.indexOf(sizeIndex)),
				choice -> engine.setGraphics(GraphicsSettings.KEY_TEXTURE_SIZE,
						Integer.toString(GraphicsSettings.TEXTURE_SIZES[sizeChoices.get(choice)])));
		engineCell(detail, LauncherOptions.PARTICLES, engine, TAB_GRAPHICS);
		engineCell(detail, LauncherOptions.FIRE_QUALITY, engine, TAB_GRAPHICS);
		engineCell(detail, LauncherOptions.SHADOW_QUALITY, engine, TAB_GRAPHICS);
		detail.done();
	}

	// ---------------------------------------------------------------- Sounds

	/** The engine's sound settings; their defaults are the engine's (music at 40, as Warcraft III has it). */
	private void soundRows(final LinearLayout rows, final EngineSettings engine) {
		final OptionRow list = group(rows, null, null);
		volumeCell(list, LauncherOptions.SOUND_EFFECTS, LauncherOptions.SOUND_VOLUME, engine);
		volumeCell(list, LauncherOptions.MUSIC, LauncherOptions.MUSIC_VOLUME, engine);
		for (final LauncherOptions.Row row : new LauncherOptions.Row[] { LauncherOptions.AMBIENT_SOUNDS,
			LauncherOptions.MOVEMENT_SOUNDS, LauncherOptions.UNIT_SOUNDS }) {
			engineCell(list, row, engine, TAB_SOUNDS);
			list.alone();
		}
		list.check(getString(R.string.options_menu_music), this.activity.preferences.getBoolean(KEY_MUSIC, true), on -> {
			this.activity.preferences.edit().putBoolean(KEY_MUSIC, on).apply();
			this.activity.updateMusic();
			return true;
		});
		list.done();
	}

	/** A sound's box and its volume after it, greyed while the sound is off. */
	private void volumeCell(final OptionRow row, final LauncherOptions.Row sound, final LauncherOptions.Row level,
			final EngineSettings engine) {
		final boolean on = sound.value(engine) != 0;
		row.check(getString(stringId(sound.label)), on, next -> {
			sound.set(engine, next ? 1 : 0);
			showOptions(TAB_SOUNDS);
			return true;
		}).glued();
		final TextView shown = text(Integer.toString(level.value(engine)), this.activity.board.small,
				this.activity.art.text());
		row.slider(null, level.value(engine), null, null, shown, (value, done) -> {
			shown.setText(Integer.toString(value));
			if (done) {
				level.set(engine, value);
			}
		}, on);
	}

	// ---------------------------------------------------------------- Controls

	/** The control scheme, then what belongs to it: the mouse and its hotkeys, or the touch layout and its settings. */
	private void controlRows(final LinearLayout rows, final EngineSettings engine) {
		final LauncherBoard b = this.activity.board;
		final boolean mouseScheme = engine.controlScheme(ControlScheme.TOUCH) == ControlScheme.MOUSE_KEYBOARD;
		final String[] schemeTips = new String[ControlScheme.values().length];
		for (final ControlScheme scheme : ControlScheme.values()) {
			schemeTips[scheme.ordinal()] = ControlTips.tip(scheme, engine.touchLayout(), this::stringNamed);
		}
		// The chosen scheme's tip follows the group's, and each choice has its own on a long press.
		final String schemeTip = schemeTips[engine.controlScheme(ControlScheme.TOUCH).ordinal()];
		group(rows, R.string.options_control_scheme, getString(R.string.options_control_scheme_tip)
				+ (schemeTip == null ? "" : "\n" + schemeTip))
				.radio(new String[] { getString(R.string.options_scheme_mouse), getString(R.string.options_scheme_touch) },
						null, engine.controlScheme(ControlScheme.TOUCH).ordinal(), choice -> {
							engine.setControlScheme(ControlScheme.values()[choice]);
							final TouchInputRouter router = TouchInputRouter.installedRouter();
							if (router != null) {
								router.setScheme(ControlScheme.values()[choice]);
							}
							com.etheller.warsmash.lan.LanSessions.onControlSchemeChanged(ControlScheme.values()[choice]);
							showOptions(TAB_CONTROLS);
						}, null, schemeTips)
				.done();
		if (mouseScheme) {
			final String[] steps = new String[CapturedMouse.SENSITIVITY_STEPS];
			for (int i = 0; i < steps.length; i++) {
				steps[i] = Integer.toString(i + 1);
			}
			final OptionRow mouse = group(rows, R.string.options_group_mouse,
					getString(R.string.options_mouse_sensitivity_tip));
			mouse.stops(getString(R.string.options_cell_sensitivity), steps,
					CapturedMouse.parseSensitivityStep(engine.touch("MouseSensitivity", "")) - 1, choice -> {
						engine.setTouch("MouseSensitivity", Integer.toString(choice + 1));
						CapturedMouse.setSensitivityStep(choice + 1);
					}, true);
			engineCell(mouse, LauncherOptions.KEY_SCROLL, engine, TAB_CONTROLS);
			engineCell(mouse, LauncherOptions.EDGE_SCROLL, engine, TAB_CONTROLS);
			mouse.done();
			final MouseDirection[] directions = MouseDirection.values();
			final String[] directionNames = new String[directions.length];
			for (int i = 0; i < directions.length; i++) {
				directionNames[i] = getString(stringId(directions[i].label));
			}
			final OptionRow way = group(rows, R.string.options_mouse_direction,
					getString(R.string.options_mouse_direction_tip));
			way.choice(null, directionNames, MouseDirection.parse(engine.touch(MouseDirection.KEY, "")).ordinal(),
							choice -> {
								engine.setMouseDirection(directions[choice]);
								final TouchInputRouter router = TouchInputRouter.installedRouter();
								if (router != null) {
									router.setMouseDirection(directions[choice]);
								}
							});
			way.check(getString(R.string.options_mouse_invert_x), engine.mouseInvertedX(), on -> {
				engine.setMouseInverted(on, engine.mouseInvertedY());
				CapturedMouse.setInverted(on, engine.mouseInvertedY());
				return true;
			});
			way.check(getString(R.string.options_mouse_invert_y), engine.mouseInvertedY(), on -> {
				engine.setMouseInverted(engine.mouseInvertedX(), on);
				CapturedMouse.setInverted(engine.mouseInvertedX(), on);
				return true;
			});
			way.done();
		}
		else {
			// Fingers are a mouse under the mouse and keyboard scheme and the pen too, so no layout applies there.
			final TouchLayout[] layouts = TouchLayout.selectable(engine.experimentalControls());
			final String layoutTip = layoutTexts(layouts, "_tip")[TouchLayout.indexOf(layouts, engine.touchLayout())];
			group(rows, R.string.options_touch_layout, getString(R.string.options_touch_layout_tip)
					+ (layoutTip == null ? "" : "\n" + layoutTip))
					.radio(layoutTexts(layouts, ""), null, TouchLayout.indexOf(layouts, engine.touchLayout()), choice -> {
						final TouchLayout layout = layouts[choice];
						engine.setTouchLayout(layout);
						final TouchInputRouter router = TouchInputRouter.installedRouter();
						if (router != null) {
							router.setTouchLayout(layout);
						}
						// The Hero Arena settings and the box hold time belong to some layouts only.
						showOptions(TAB_CONTROLS);
					}, null, layoutTexts(layouts, "_tip"))
					.done();
			if (engine.experimentalControls() && (engine.touchLayout() == TouchLayout.HERO_ARENA)) {
				arenaBlock(rows, engine);
			}
		}
		final OptionRow area = group(rows, R.string.options_group_tap_area, getString(R.string.options_group_tap_area_tip)
				+ "\n" + getString(R.string.options_touch_point) + ": " + getString(R.string.options_touch_point_tip));
		touchCell(area, R.string.options_cell_tolerance, engine, "TapSlopDp", 10, 4, 24, R.string.options_dp);
		touchCell(area, R.string.options_cell_building_reach, engine, "GhostTapRadiusDp", 48, 16, 96,
				R.string.options_dp);
		if (!mouseScheme) {
			area.steps(getString(R.string.options_cell_magnet), engine.magnetTapDp(), 0, TouchSettings.MAX_MAGNET_TAP_DP,
					1, R.string.options_dp, engine::setMagnetTapDp, true);
		}
		engineCell(area, LauncherOptions.TOUCH_POINT, engine, TAB_CONTROLS);
		area.done();
		final boolean palm = !"Off".equalsIgnoreCase(engine.touch("PalmRejection", ""));
		final OptionRow pen = group(rows, R.string.options_group_pen, getString(R.string.options_group_pen_tip));
		pen.check(getString(R.string.options_cell_palm), palm, on -> {
			engine.setTouch("PalmRejection", on ? "Auto" : "Off");
			showOptions(TAB_CONTROLS);
			return true;
		});
		if (palm) {
			touchCell(pen, R.string.options_cell_palm_size, engine, "PalmTouchMajorDp", 96, 20, 400, R.string.options_dp);
		}
		pen.check(getString(R.string.options_cell_pen_fingers),
				"Allow".equalsIgnoreCase(engine.touch("PenFingerPolicy", "")), on -> {
					engine.setTouch("PenFingerPolicy", on ? "Allow" : "Ignore");
					return true;
				});
		pen.done();
		if (mouseScheme) {
			this.hotkeys.addTo(rows);
		}
	}

	/** The names (or tips) of every touch scheme, in the order of {@link TouchLayout#selectable}, so a new scheme appears here by itself. */
	private String[] layoutTexts(final TouchLayout[] all, final String suffix) {
		final String[] texts = new String[all.length];
		for (int i = 0; i < all.length; i++) {
			texts[i] = stringNamed("options_layout_" + all[i].textKey + suffix);
		}
		return texts;
	}

	/**
	 * The Hero Arena settings inline under the touch layout: indented, on a darker fill with a gold rule, one sub-row
	 * per group of the shared table. A change is kept and put in force in a running game at once.
	 */
	private void arenaBlock(final LinearLayout rows, final EngineSettings engine) {
		final LauncherBoard b = this.activity.board;
		final float indent = b.tablet ? 24 : 12;
		final float right = b.tablet ? 24 : 12;
		final float width = b.contentW - (2 * b.pageFrame) - indent - right;
		final float rule = b.tablet ? 4 : 3;
		final FrameLayout block = new FrameLayout(this.activity);
		block.setBackgroundColor(Color.argb(0x59, 0, 0, 0));
		final View gold = new View(this.activity);
		gold.setBackgroundColor(this.activity.art.forsaken() ? Color.rgb(0x2F, 0x6B, 0x3A)
				: this.activity.art.reforged() ? Color.rgb(0x6D, 0x55, 0x22) : Color.rgb(0x8F, 0x74, 0x20));
		block.addView(gold, new FrameLayout.LayoutParams(px(rule), ViewGroup.LayoutParams.MATCH_PARENT));
		final LinearLayout inner = new LinearLayout(this.activity);
		inner.setOrientation(LinearLayout.VERTICAL);
		final FrameLayout.LayoutParams innerParams = new FrameLayout.LayoutParams(px(width - rule),
				ViewGroup.LayoutParams.WRAP_CONTENT);
		innerParams.leftMargin = px(rule);
		block.addView(inner, innerParams);
		final TextView title = text(getString(R.string.options_arena_title), b.body, this.activity.art.gold());
		title.setGravity(Gravity.CENTER);
		title.setSingleLine(true);
		inner.addView(title, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				px(OptionRow.lineHeight(b))));
		final ArenaSettings settings = engine.arenaSettings();
		final float subH = b.tablet ? 140 : 96;
		for (final ArenaOptions group : ArenaOptions.values()) {
			final OptionRow row = new OptionRow(this, inner, getString(stringId(group.label)),
					getString(stringId(group.tip())), width - rule, subH);
			for (int i = 0; i < group.size(); i++) {
				final ArenaSetting setting = group.cell(i);
				if (!ArenaOptions.shown(setting, settings)) {
					continue;
				}
				final String name = getString(stringId(setting.label()));
				if (setting.check) {
					row.check(name, settings.on(setting), on -> {
						setArena(engine, setting, on ? 1 : 0);
						if (ArenaOptions.governs(setting)) {
							showOptions(TAB_CONTROLS);
						}
						return true;
					});
				}
				else {
					row.steps(name, settings.value(setting), setting.min, setting.max, setting.step,
							stringId(ArenaOptions.unit(setting)),
							value -> setArena(engine, setting, value), true);
				}
			}
			if (group == ArenaOptions.SCREEN) {
				row.button(getString(R.string.options_arena_stick_edit), b.tablet ? 400 : 280, true,
						v -> showTouchButtonsEditor(engine, Element.STICK, Element.ABILITIES));
			}
			row.done();
		}
		int height = 0;
		for (int i = 0; i < inner.getChildCount(); i++) {
			height += inner.getChildAt(i).getLayoutParams().height;
		}
		final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(px(width), height + px(b.tablet ? 18 : 12));
		params.leftMargin = px(indent);
		block.setPadding(0, 0, 0, px(b.tablet ? 18 : 12));
		rows.addView(block, params);
	}

	private static void setArena(final EngineSettings engine, final ArenaSetting setting, final int value) {
		engine.setArena(setting, value);
		final TouchInputRouter router = TouchInputRouter.installedRouter();
		if (router != null) {
			router.setArenaSettings(engine.arenaSettings());
		}
	}

	/** A slider of a [Touch] value with the engine's default and a sensible range around it. */
	private void touchCell(final OptionRow row, final int caption, final EngineSettings engine, final String key,
			final int fallback, final int min, final int max, final int unit) {
		int current;
		try {
			current = Math.round(Float.parseFloat(engine.touch(key, Integer.toString(fallback))));
		}
		catch (final NumberFormatException e) {
			current = fallback;
		}
		row.steps(getString(caption), current, min, max, 1, unit,
				value -> engine.setTouch(key, Integer.toString(value)), true);
	}

	// ---------------------------------------------------------------- Accessibility

	private void accessibilityRows(final LinearLayout rows, final EngineSettings engine) {
		final LauncherBoard b = this.activity.board;
		// It ends at the largest size this screen can show, and has nothing to choose on one no wider than 4:3.
		final Point window = this.activity.windowSize();
		final float aspect = window.x / (float) window.y;
		final int largest = TouchHudGeometry.largestPercent(aspect);
		group(rows, R.string.options_group_interface_size,
				(TouchHudGeometry.endsEarly(aspect) ? getString(R.string.options_hud_scale_end_tip) + "\n" : "")
						+ appliesTip(LauncherOptions.Applies.NEXT_GAME))
				.steps(getString(R.string.options_cell_game_hud), engine.hudScalePercent(), TouchSettings.MIN_HUD_PERCENT,
						largest, TouchSettings.HUD_STEP_PERCENT,
						R.string.options_percent, percent -> TouchHudGeometry.shownPercent(aspect, percent), picked -> {
							final int percent = TouchHudGeometry.keptPercent(aspect, engine.hudScalePercent(), picked);
							engine.setHudScalePercent(percent);
							final TouchInputRouter router = TouchInputRouter.installedRouter();
							if (router != null) {
								router.setHudScale(percent / 100f);
							}
						}, largest > TouchSettings.MIN_HUD_PERCENT)
				.steps(getString(R.string.options_cell_group_buttons), engine.groupButtonPercent(), 100,
						Math.round(TouchSettings.MAX_GROUP_BUTTON_SCALE * 100), TouchSettings.GROUP_BUTTON_STEP_PERCENT,
						R.string.options_percent, percent -> {
							engine.setGroupButtonPercent(percent);
							final TouchInputRouter router = TouchInputRouter.installedRouter();
							if (router != null) {
								router.setGroupButtonScale(percent / 100f);
							}
						}, true)
				.done();
		final OptionRow timing = group(rows, R.string.options_group_timing, getString(R.string.options_group_timing_tip));
		touchCell(timing, R.string.options_cell_long_press, engine, "LongPressMs", 300, 200, 800, R.string.options_ms);
		final boolean touchScheme = engine.controlScheme(ControlScheme.TOUCH) == ControlScheme.TOUCH;
		if (touchScheme && engine.touchLayout().oneFingerCamera()) {
			final int[] steps = ControlTips.boxHoldSteps();
			final int boxIndex = ControlTips.boxHoldIndex(engine.boxHoldMs());
			final TextView boxShown = text(getString(R.string.options_ms, steps[boxIndex]), b.small,
					this.activity.art.text());
			timing.slider(getString(R.string.options_box_hold), Math.round((boxIndex * 100f) / (steps.length - 1)), null,
					null, boxShown, (value, done) -> {
						final int next = Math.round((value * (steps.length - 1)) / 100f);
						boxShown.setText(getString(R.string.options_ms, steps[next]));
						if (done) {
							engine.setTouch("BoxHoldMs", Integer.toString(steps[next]));
							final TouchInputRouter router = TouchInputRouter.installedRouter();
							if (router != null) {
								router.setBoxHoldMs(steps[next]);
							}
						}
					}, true);
		}
		timing.done();
		final OptionRow cinematics = group(rows, R.string.options_group_cinematics);
		engineCell(cinematics, LauncherOptions.SUBTITLES, engine, TAB_ACCESSIBILITY);
		engineCell(cinematics, LauncherOptions.CINE_PORTRAITS, engine, TAB_ACCESSIBILITY);
		cinematics.done();
	}

	// ---------------------------------------------------------------- Dev

	/**
	 * Keep session logs, then Report a Bug, which needs the logs: one zip for a GitHub issue, copied where the player
	 * finds it. Turning the logs on asks first; turning them off deletes them. Then the experiments, the game data and
	 * what the launcher is.
	 */
	private void devRows(final LinearLayout rows, final EngineSettings engine) {
		final LauncherBoard b = this.activity.board;
		final boolean logsOn = AndroidSessionLog.enabled(this.activity);
		final OptionRow debugging = group(rows, R.string.options_debugging,
				getString(R.string.options_session_logs_tip) + "\n"
						+ getString(R.string.options_report_tip, CrashLogs.reportLocation(this.activity)));
		debugging.check(getString(R.string.options_session_logs), logsOn, on -> {
			if (!on) {
				AndroidSessionLog.setEnabled(this.activity, false);
				showOptions(TAB_DEV);
				return false;
			}
			this.activity.dialogs.showQuestion(getString(R.string.session_logs_title),
					NamedPlaces.sessionLogQuestion(NamedPlaces.captureButton(this::glue)),
					new CharSequence[] { glueLabel("CANCEL", getString(R.string.crash_logs_cancel)),
						getString(R.string.crash_logs_turn_on) },
					new Runnable[] { () -> showOptions(TAB_DEV), () -> {
						AndroidSessionLog.setEnabled(this.activity, true);
						showOptions(TAB_DEV);
					} }, null);
			return false;
		});
		final TextView reportName = debugging.info(getString(R.string.options_report), false,
				logsOn ? this.activity.art.text() : LauncherKit.DISABLED);
		reportName.setContentDescription(getString(R.string.options_report));
		debugging.button(getString(this.makingReport ? R.string.options_report_making : R.string.options_report_make),
				b.tablet ? 260 : 180, logsOn && !this.makingReport, v -> makeReport());
		final TextView marks = text("", b.body, this.activity.art.text());
		marks.setGravity(Gravity.CENTER_VERTICAL);
		debugging.add(marks, b.tablet ? 120 : 80, OptionRow.lineHeight(b));
		showMarkedMoments(marks);
		debugging.done();

		group(rows, R.string.options_group_experimental, getString(R.string.options_experimental_controls_tip))
				.check(getString(R.string.options_experimental_controls), engine.experimentalControls(), on -> {
					engine.setExperimentalControls(on);
					final TouchInputRouter router = TouchInputRouter.installedRouter();
					if (router != null) {
						router.setTouchLayout(engine.touchLayout());
					}
					return true;
				}).done();

		group(rows, R.string.options_delete_imported)
				.button(getString(R.string.options_delete_imported_button), b.tablet ? 260 : 180, true,
						v -> this.activity.customContent.askDeleteImported())
				.done();

		unlockRow(rows);
		gameDataRow(rows);
		customContentRow(rows);
		aboutRow(rows);
	}

	private void gameDataRow(final LinearLayout rows) {
		final LauncherBoard b = this.activity.board;
		// A package made from an old game's MPQ files has no Reforged extraction and no menu recordings to report.
		final DataManifest manifest = this.activity.homePage.installedGame() ? null
				: DataManifest.read(new File(this.activity.homePage.dataFolder()));
		final boolean mpq = (manifest != null) && "mpq".equals(manifest.source);
		final List<String[]> facts = new java.util.ArrayList<>();
		facts.add(new String[] { getString(R.string.options_source),
			mpq ? getString(R.string.options_source_mpq, manifest.gameVersion)
					: getString(this.activity.homePage.installedGame() ? R.string.options_source_casc
							: R.string.options_source_folder) });
		facts.add(new String[] { getString(R.string.options_folder), this.activity.homePage.dataFolder() });
		final String version = this.activity.homePage.dataVersion();
		facts.add(new String[] { getString(R.string.options_version), version.isEmpty()
				? getString(R.string.options_version_unknown)
				: version.trim().replace("(", "").replace(")", "") });
		final DataFolderCheck.Kind kind = this.activity.homePage.installedGame() ? DataFolderCheck.Kind.CASC
				: DataFolderCheck.Kind.FOLDER;
		final File folder = new File(this.activity.homePage.dataFolder());
		int filesAt = -1;
		String files = null;
		if (!this.activity.homePage.installedGame()) {
			files = DataFolderCheck.describe(kind, folder);
			filesAt = facts.size();
			facts.add(new String[] { getString(R.string.options_files), files });
			if (!mpq) {
				final String packer = DataFolderCheck.packerTool(folder);
				facts.add(new String[] { getString(R.string.options_packer),
					packer.isEmpty() ? getString(R.string.options_not_stated) : packer });
			}
		}
		facts.add(new String[] { getString(R.string.options_reforged_ui),
			getString(SkinCache.hasReforged(this.activity) ? R.string.options_found : R.string.options_missing) });
		facts.add(new String[] { getString(R.string.options_hd_graphics),
			getString(SkinCache.hasGraphics(this.activity, GraphicsSet.REFORGED) ? R.string.options_found
					: R.string.options_missing_classic) });
		facts.add(new String[] { getString(R.string.options_de_graphics),
			getString(SkinCache.hasGraphics(this.activity, GraphicsSet.DE) ? R.string.options_found
					: R.string.options_missing_classic) });
		if (!mpq) {
			final int recordings = this.activity.art.recordings();
			facts.add(new String[] { getString(R.string.options_backgrounds),
				recordings == 0 ? getString(R.string.options_backgrounds_missing)
						: getString(R.string.options_backgrounds_count, recordings, SkinArt.SCENES.length) });
		}
		final OptionRow row = group(rows, R.string.options_group_game_data);
		final List<TextView> values = row.facts(facts.toArray(new String[0][]));
		values.get(1).setEllipsize(TextUtils.TruncateAt.START);
		if (filesAt >= 0) {
			final TextView shown = values.get(filesAt);
			final DataFolderCheck.Readability known = DataFolderCheck.lastReadability(folder);
			if (known != null) {
				shown.setText(filesText(files, known));
			}
			else {
				walkReadability(shown, folder, files);
			}
		}
		row.alone();
		final float buttonW = b.tablet ? 320 : 220;
		row.button(getString(R.string.options_change), buttonW, true, v -> this.activity.openGameData());
		row.button(getString(R.string.options_recheck), buttonW, true, v -> recheck());
		row.done();
	}

	/** The player's content folder: where it is and the buttons that choose or leave it. */
	private void customContentRow(final LinearLayout rows) {
		final LauncherBoard b = this.activity.board;
		final File custom = this.activity.customContent.folder();
		final OptionRow row = group(rows, R.string.options_custom_folder);
		row.info(custom == null ? getString(R.string.options_custom_none) : custom.getAbsolutePath(), custom != null);
		row.alone();
		row.button(getString(R.string.options_custom_choose), b.tablet ? 640 : 420, true,
				v -> this.activity.customContent.chooseFolder());
		if (custom != null) {
			row.button(getString(R.string.options_custom_clear), b.tablet ? 320 : 220, true,
					v -> this.activity.customContent.clear());
		}
		row.done();
	}

	private void aboutRow(final LinearLayout rows) {
		final OptionRow row = group(rows, R.string.options_about);
		final List<TextView> values = row.facts(new String[][] {
			{ getString(R.string.options_launcher), this.activity.homePage.buildLine() },
			{ getString(R.string.options_engine), getString(R.string.options_engine_value) },
			{ getString(R.string.options_license), getString(R.string.options_license_value) },
			{ getString(R.string.options_source_code), ProjectLink.shortUrl() },
			{ getString(R.string.options_art), getString(R.string.options_art_value) } });
		row.done();
		final TextView source = values.get(3);
		source.setContentDescription(getString(R.string.options_source_code));
		onTap(source, false, v -> {
			try {
				this.activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(ProjectLink.url())));
			}
			catch (final RuntimeException e) {
				// No browser on the device; the address stays readable in the row.
			}
		});
	}

	/**
	 * Campaigns the player opens by hand when the progress got stuck: one switch per campaign of the game data. Only a
	 * separate flag is kept, so the progress and the saves are the player's own whether the switch is on or off.
	 */
	private void unlockRow(final LinearLayout rows) {
		final OptionRow row = group(rows, R.string.options_unlock_campaigns, getString(R.string.options_unlock_note));
		// Showing the page makes it a new one, so the answer is for the generation that follows this build.
		final int generation = this.activity.generation + 1;
		final List<GameCatalog.UnlockEntry> listed = this.unlockEntries;
		this.unlockEntries = null;
		if ((listed == null) || listed.isEmpty()) {
			row.info(getString(R.string.options_unlock_none), false, LauncherKit.DISABLED);
		}
		if (listed == null) {
			row.done();
			this.activity.catalog.unlockEntries(found -> {
				if ((found == null) || (generation != this.activity.generation)
						|| (this.activity.shown != LauncherActivity.PAGE_OPTIONS) || (this.optionsTab != TAB_DEV)) {
					return;
				}
				this.unlockEntries = found;
				showOptions(TAB_DEV);
			});
			return;
		}
		for (final GameCatalog.UnlockEntry entry : listed) {
			row.check(glueLabel(entry.name, entry.name).toString(), entry.unlocked, on -> {
				if (!on || this.activity.preferences.getBoolean(KEY_UNLOCK_ASKED, false)) {
					setUnlocked(entry, on);
					return false;
				}
				this.activity.dialogs.showQuestion(getString(R.string.unlock_title), getString(R.string.unlock_line),
						new CharSequence[] { glueLabel("CANCEL", getString(R.string.unlock_cancel)),
							getString(R.string.unlock_turn_on) },
						new Runnable[] { () -> showOptions(TAB_DEV), () -> {
							this.activity.preferences.edit().putBoolean(KEY_UNLOCK_ASKED, true).apply();
							setUnlocked(entry, true);
						} }, null);
				return false;
			}).alone();
		}
		row.done();
	}

	/**
	 * The launcher reads its texts and the campaign lists in the game language, so the choice is read again from the
	 * configuration, with the glue strings made again when the language changed.
	 */
	private void chooseLanguage(final EngineSettings engine, final String language) {
		if (language.equals(engine.language())) {
			return;
		}
		engine.setLanguage(language);
		this.activity.reloadContent();
		this.activity.cache = SkinCache.forConfiguration(this.activity, this.activity.ini, this.activity.cache.skin());
		this.optionsTab = TAB_GENERAL;
		if (this.activity.cache.isCurrent()) {
			showOptions(TAB_GENERAL);
		}
		else {
			this.activity.afterPrep = LauncherActivity.PAGE_OPTIONS;
			this.activity.prepPage.showPrep();
		}
	}

	/** The moments marked with Capture a Bug in the latest game, as [n] with the number in red; nothing when none. */
	private void showMarkedMoments(final TextView shown) {
		this.activity.catalog.markedMoments(count -> {
			if ((count != null) && (count > 0)) {
				shown.setText(LauncherKit.glueText("[|cFFFF3B30" + count + "|r]"));
			}
		});
	}

	/** The phone's part is read off the main thread, the catalog adds the game's part, then the copy is made. */
	private void makeReport() {
		if (this.makingReport) {
			return;
		}
		this.makingReport = true;
		showOptions(TAB_DEV);
		new Thread(() -> {
			final ProblemReport.Request request;
			try {
				request = CrashLogs.reportRequest(this.activity);
			}
			catch (final RuntimeException e) {
				this.activity.runOnUiThread(() -> reportMade(null, null));
				return;
			}
			this.activity.runOnUiThread(() -> this.activity.catalog.problemReport(request,
					CrashLogs.privateFolder(this.activity), java.time.ZoneId.systemDefault(), this::reportWritten));
		}, "problem-report").start();
	}

	/** The zip is copied where the player finds it, off the main thread. */
	private void reportWritten(final ProblemReport.Result result) {
		if (result == null) {
			reportMade(null, null);
			return;
		}
		new Thread(() -> {
			String copy;
			try {
				copy = CrashLogs.publish(this.activity, result.file);
			}
			catch (final IOException | RuntimeException e) {
				android.util.Log.e("Warsmash", "Unable to copy the report for the player", e);
				copy = null;
			}
			final String shown = copy;
			this.activity.runOnUiThread(() -> reportMade(result, shown));
		}, "problem-report-copy").start();
	}

	/** @param copy where the player finds the report, or null when it could not be copied there */
	private void reportMade(final ProblemReport.Result result, final String copy) {
		this.makingReport = false;
		if (this.activity.shown == LauncherActivity.PAGE_OPTIONS && (this.optionsTab == TAB_DEV)) {
			showOptions(TAB_DEV);
		}
		if (result == null) {
			this.activity.dialogs.showMessage(getString(R.string.options_report),
					getString(R.string.options_report_failed));
			return;
		}
		final String size = com.etheller.warsmash.launcher.LauncherNumbers.decimals(result.size / (double) (1 << 20), 1) + " MB";
		String line = copy != null ? getString(R.string.options_report_done, copy, size)
				: getString(R.string.options_report_not_copied, CrashLogs.reportLocation(this.activity));
		if (!result.leftOut.isEmpty()) {
			line += "\n" + getString(R.string.options_report_left_out, String.join("; ", result.leftOut));
		}
		final Runnable share = () -> {
			try {
				CrashLogs.share(this.activity, result.file, "Warsmash bug report");
			}
			catch (final RuntimeException e) {
				this.activity.dialogs.showMessage(getString(R.string.options_report),
						getString(R.string.options_report_failed));
			}
		};
		final Runnable copyText = () -> {
			final android.content.ClipboardManager clipboard = (android.content.ClipboardManager) this.activity
					.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
			if (clipboard != null) {
				clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Warsmash bug report", result.issueText));
				android.widget.Toast.makeText(this.activity, R.string.options_report_copied,
						android.widget.Toast.LENGTH_SHORT).show();
			}
		};
		this.activity.dialogs.showQuestion(getString(R.string.options_report), line,
				new CharSequence[] { glueLabel("OK", getString(R.string.options_report_ok)),
					getString(R.string.options_report_copy), getString(R.string.options_report_share) },
				new Runnable[] { () -> {
				}, copyText, share }, null);
	}

	/** Keeps the choice beside the profile, then lists again; the campaign pages read the progress anew. */
	private void setUnlocked(final GameCatalog.UnlockEntry entry, final boolean on) {
		final int generation = this.activity.generation;
		this.activity.catalog.setCampaignUnlocked(entry.section, on, kept -> {
			this.activity.campaigns = null;
			if ((generation == this.activity.generation) && (this.activity.shown == LauncherActivity.PAGE_OPTIONS)) {
				showOptions(TAB_DEV);
			}
		});
	}

	/** An option row: the gold label on the left, a line above every row but the first. */
	FrameLayout row(final LinearLayout rows) {
		final LauncherBoard b = this.activity.board;
		final FrameLayout row = new FrameLayout(this.activity);
		rows.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(b.rowH)));
		return row;
	}

	/**
	 * Opening the page again while a walk runs must not start another; the row shown last gets the answer. When the
	 * folder changed meanwhile, the running walk ends and one for the new folder follows.
	 */
	private void walkReadability(final TextView row, final File folder, final String files) {
		this.readabilityRow = row;
		this.readabilityFolder = folder;
		this.readabilityFiles = files;
		if (!this.readabilityWalking.compareAndSet(false, true)) {
			return;
		}
		new Thread(() -> {
			try {
				File walked;
				do {
					walked = this.readabilityFolder;
					DataFolderCheck.Readability walkResult;
					try {
						walkResult = DataFolderCheck.readability(walked, Integer.MAX_VALUE, 0);
					}
					catch (final RuntimeException e) {
						// The row keeps the plain file count when the folder cannot be walked.
						walkResult = null;
					}
					final DataFolderCheck.Readability found = walkResult;
					final File done = walked;
					this.activity.runOnUiThread(() -> {
						if (done.equals(this.readabilityFolder)) {
							this.readabilityRow.setText(
									found == null ? this.readabilityFiles : filesText(this.readabilityFiles, found));
						}
					});
				}
				while (!walked.equals(this.readabilityFolder));
			}
			finally {
				this.readabilityWalking.set(false);
			}
		}, "DataFolderReadability").start();
	}

	private String filesText(final String files, final DataFolderCheck.Readability readability) {
		return readability.unreadable == 0 ? files
				: getString(R.string.options_files_unreadable, files, readability.unreadable);
	}

	/**
	 * The editor in a dialog: the picture of the screen with Mirror, Reset and Done under it; every change is kept at
	 * once. Only the given buttons can be moved.
	 */
	private void showTouchButtonsEditor(final EngineSettings engine, final Element... editable) {
		final LauncherBoard b = this.activity.board;
		final float w = b.width - (b.tablet ? 160 : 60);
		final float h = b.height - (b.tablet ? 120 : 40);
		final FrameLayout box = this.activity.dialogs.dialogBox(w, h);
		if (box == null) {
			return;
		}
		final float edge = b.tablet ? 56 : 36;
		final float buttonH = b.tablet ? 104 : 76;
		final float gap = b.tablet ? 28 : 18;
		final Point window = this.activity.windowSize();
		final GraphicsSet set = GraphicsSet.fromIniName(engine.graphics(GraphicsSettings.KEY_SET, ""));
		final boolean reforged = (set != GraphicsSet.CLASSIC) && SkinCache.hasGraphics(this.activity, set);
		final TouchHudPicture picture = new TouchHudPicture(window.x / (float) window.y, engine.hudScalePercent() / 100f,
				reforged);
		final TouchHudEditor editor = picture.editor(engine.touchHudLayout());
		final DisplayMetrics metrics = new DisplayMetrics();
		this.activity.getWindowManager().getDefaultDisplay().getMetrics(metrics);
		final HeroArenaPlaces arena = new HeroArenaPlaces(picture, editor, window.x, window.y, metrics.ydpi,
				metrics.density, reforged);
		editor.restrictTo(editable);
		final TouchLayoutView view = new TouchLayoutView(this.activity, editor, picture, arena, this.activity.art.gold(),
				this.activity.art.text(), layout -> engine.setTouchHudLayout(layout));
		place(box, view, edge, edge, w - (2 * edge), h - (2 * edge) - buttonH - gap);
		final float buttonW = Math.min(b.tablet ? 460 : 320, (w - (2 * edge) - (2 * gap)) / 3);
		final int buttons = editor.canMirror() ? 3 : 2;
		final float rowW = (buttons * buttonW) + ((buttons - 1) * gap);
		final float y = h - edge - buttonH;
		final float x = (w - rowW) / 2;
		if (editor.canMirror()) {
			place(box, button(getString(R.string.options_touch_mirror), buttonH, b.tablet ? 36 : 26,
					v -> view.mirror()), x, y, buttonW, buttonH);
		}
		final float resetX = x + ((buttons - 2) * (buttonW + gap));
		place(box, button(getString(R.string.options_touch_reset), buttonH, b.tablet ? 36 : 26, v -> view.reset()),
				resetX, y, buttonW, buttonH);
		place(box, button(getString(R.string.options_touch_done), buttonH, b.tablet ? 36 : 26,
				v -> this.activity.dialogs.closeDialog()), resetX + buttonW + gap, y, buttonW, buttonH);
	}

	private void chooseSkin(final String skin) {
		// A newly chosen look starts on its own menu picture.
		this.activity.preferences.edit().putString(KEY_SKIN, skin).remove(LauncherKeys.KEY_FORSAKEN_SCENE).apply();
		this.activity.cache = SkinCache.forConfiguration(this.activity, this.activity.ini, skin);
		if (this.activity.cache.isCurrent()) {
			showOptions(TAB_GENERAL);
		}
		else {
			this.activity.afterPrep = LauncherActivity.PAGE_OPTIONS;
			this.activity.prepPage.showPrep();
		}
	}

	/** Re-check: the art is prepared again from the game data, as after a change of data. */
	private void recheck() {
		DataFolderCheck.forget(new File(this.activity.homePage.dataFolder()));
		this.activity.cache.invalidate();
		this.activity.afterPrep = LauncherActivity.PAGE_OPTIONS;
		this.optionsTab = TAB_DEV;
		this.activity.prepPage.showPrep();
	}}
