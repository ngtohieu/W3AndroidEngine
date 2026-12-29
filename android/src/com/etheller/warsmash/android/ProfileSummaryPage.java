package com.etheller.warsmash.android;

import static com.etheller.warsmash.launcher.CustomGame.RACES;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import com.etheller.warsmash.launcher.AchievementDefs;
import com.etheller.warsmash.launcher.FittedLine;
import com.etheller.warsmash.launcher.LauncherNumbers;
import com.etheller.warsmash.launcher.ProfileData;
import com.etheller.warsmash.launcher.ProfileLogic;
import com.etheller.warsmash.launcher.CampaignChoice;
import com.etheller.warsmash.launcher.CampaignMastery;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.ProfileGame;
import com.etheller.warsmash.launcher.SkinArt;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMission;

/** The profile of the current player: the tab bar, the Summary and the Campaign Mastery tab. */
final class ProfileSummaryPage extends ProfileViews {
	static final int TAB_SUMMARY = 0;
	static final int TAB_MASTERY = 1;
	static final int TAB_MATCHES = 2;
	static final int TAB_ACHIEVEMENTS = 3;
	static final int TAB_ICONS = 4;
	private static final int TABS = 5;
	/** The games the Summary lists. */
	private static final int RECENT_GAMES = 6;
	private static final String KEY_MASTERY_CHOSEN = "profile.mastery.chosen";

	/** The profile's data while the page shows; read when it opens. */
	private ProfileData data;
	private int tab;

	/** A campaign of the lists with its standing. */
	private static final class CampaignRow {
		final CampaignCatalog.Entry entry;
		final String key;
		final boolean frozen;
		final ProfileData.ProgressView view;

		CampaignRow(final CampaignCatalog.Entry entry, final boolean frozen, final ProfileData.ProgressView view) {
			this.entry = entry;
			this.key = entry.getProgressSection();
			this.frozen = frozen;
			this.view = view;
		}

		int tier() {
			return this.view == null ? 0 : this.view.tier;
		}
	}

	private final ProfileMatchesPage matches;
	private final ProfileAchievementsPage achievements;
	private final ProfileIconsPage icons;

	ProfileSummaryPage(final LauncherActivity activity) {
		super(activity);
		this.matches = new ProfileMatchesPage(activity);
		this.achievements = new ProfileAchievementsPage(activity);
		this.icons = new ProfileIconsPage(activity);
	}

	/** The data is read again the next time the page opens. */
	void forget() {
		this.data = null;
		this.icons.forget();
		this.achievements.forget();
	}

	int tab() {
		return this.tab;
	}

	/** Opens the profile page on a tab; the data of a freshly opened page is read first. */
	void show(final int tab) {
		this.tab = tab;
		final String name = this.activity.profiles.current();
		if ((this.data != null) && this.data.name.equals(name) && (this.activity.campaigns != null)) {
			build();
			return;
		}
		final int generation = loadingPage(LauncherActivity.RAIL_NONE, LauncherActivity.PAGE_PROFILE);
		final Runnable read = () -> {
			final Thread reader = new Thread(() -> {
				LauncherDisk.WORK.finish();
				final ProfileData loaded = ProfileData.load(this.activity.profiles, name, this.activity.campaigns,
						this.activity.catalog.achievementDefs());
				this.activity.runOnUiThread(() -> {
					if ((generation != this.activity.generation)
							|| (this.activity.shown != LauncherActivity.PAGE_PROFILE)) {
						return;
					}
					this.data = loaded;
					build();
				});
			}, "profile-data");
			reader.start();
		};
		if (this.activity.campaigns != null) {
			read.run();
			return;
		}
		this.activity.catalog.campaigns(found -> {
			if ((generation != this.activity.generation) || (this.activity.shown != LauncherActivity.PAGE_PROFILE)) {
				return;
			}
			this.activity.campaigns = found;
			read.run();
		});
	}

	private void build() {
		final LauncherBoard b = this.activity.board;
		final FrameLayout view = this.activity.homePage.shell(LauncherActivity.RAIL_NONE);
		// Without a bottom row the page reaches the bottom of the screen.
		final float fullH = b.contentH + b.fullExtra() + b.profileLift();
		final FrameLayout content = contentLifted(view, b.fullExtra());
		final float top = tabs(content);
		if (this.tab == TAB_MASTERY) {
			mastery(content, top, fullH);
		}
		else if (this.tab == TAB_MATCHES) {
			this.matches.build(content, top, fullH, this.data, () -> show(TAB_MATCHES));
		}
		else if (this.tab == TAB_ACHIEVEMENTS) {
			this.achievements.build(content, top, fullH, this.data, () -> show(TAB_ACHIEVEMENTS));
		}
		else if (this.tab == TAB_ICONS) {
			this.icons.build(content, top, fullH, this.data, () -> show(TAB_ICONS));
		}
		else {
			final FrameLayout panel = framed(content, 0, top, b.contentW, fullH - top);
			final FrameLayout body = scrolled(panel, b.contentW, fullH - top);
			this.summaryBottom = (fullH - top) - (2 * b.pageInset) - d(10, 5);
			summary(body);
		}
		this.activity.setPage(view, LauncherActivity.PAGE_PROFILE);
	}

	/** The tab bar and, square at its end, the button of the profile list; returns where the page under it starts. */
	private float tabs(final FrameLayout content) {
		final LauncherBoard b = this.activity.board;
		final int[] names = { R.string.profile_tab_summary, R.string.profile_tab_mastery, R.string.profile_tab_matches,
			R.string.profile_tab_achievements, R.string.profile_tab_icons };
		final float tabW = (b.contentW - b.tabH - (TABS * b.tabGap)) / TABS;
		final java.util.List<LauncherKit.GlueButton> buttons = new java.util.ArrayList<>();
		for (int i = 0; i < TABS; i++) {
			final int number = i;
			final LauncherKit.GlueButton button = button(getString(names[i]), b.tabH, b.tabText,
					v -> show(number));
			if (this.activity.art.reforged()) {
				button.setTone(LauncherKit.GlueButton.TONE_TAB);
			}
			else {
				button.setGlow(true);
			}
			button.setHolder();
			button.setSelected(i == this.tab);
			button.setHorizontallyScrolling(false);
			// The frame's rim stays free; the row shares one label size (below).
			final int rim = Math.round(((button.holderRim() > 0) ? 0 : b.tabH * 0.18f * this.activity.scale)
					+ button.holderRim());
			button.setPadding(rim, 0, rim, 0);
			button.setAutoSizeTextTypeWithDefaults(android.widget.TextView.AUTO_SIZE_TEXT_TYPE_NONE);
			buttons.add(button);
			place(content, button, i * (tabW + b.tabGap), 0, tabW, b.tabH);
			if ((i == TAB_ACHIEVEMENTS) && !this.data.progress.unseen.isEmpty()) {
				// Something new among the achievements rings their tab until each category with news was looked at.
				ring(content, i * (tabW + b.tabGap), 0, tabW, b.tabH);
			}
		}
		// The tabs of the row share the size that lets the longest label fit between the rims; the tabs' real width is
		// known once they are laid out.
		final boolean[] fitted = new boolean[1];
		final View.OnLayoutChangeListener fitter = (view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
			if (fitted[0] || (right <= left)) {
				return;
			}
			fitted[0] = true;
			float widest = 0;
			for (final LauncherKit.GlueButton tab : buttons) {
				widest = Math.max(widest, tab.getPaint().measureText(tab.getText().toString()));
			}
			final float room = (right - left) - view.getPaddingLeft() - view.getPaddingRight();
			final float fit = widest > room ? Math.max(0.45f, 0.96f * room / widest) : 1;
			view.post(() -> {
				for (final LauncherKit.GlueButton tab : buttons) {
					tab.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, tab.getTextSize() * fit);
				}
			});
		};
		for (final LauncherKit.GlueButton tab : buttons) {
			tab.addOnLayoutChangeListener(fitter);
		}
		final LauncherKit.GlueButton list = button("", b.tabH, 20,
				v -> this.activity.profilePage.showProfileList(this.activity.profiles.current()));
		if (this.activity.art.has(SkinArt.ICON_SEARCH)) {
			list.setIcon(this.activity.art.bitmap(SkinArt.ICON_SEARCH));
		}
		else {
			list.setGlyph(LauncherKit.GlueButton.GLYPH_SEARCH);
		}
		final String title = glue("PROFILE_LIST");
		if (this.activity.art.reforged()) {
			list.setTone(LauncherKit.GlueButton.TONE_TAB);
		}
		list.setHolder();
		list.setContentDescription(title);
		hint(list, title);
		place(content, list, b.contentW - b.tabH, 0, b.tabH, b.tabH);
		return b.tabH + (b.tablet ? 40 : 14);
	}

	// ---- Summary ----

	/** Where the Summary's last row may end, so that nothing of it is cut off by the panel. */
	private float summaryBottom;

	private void summary(final FrameLayout body) {
		final float identityEnd = identity(body);
		final float masteryEnd = masteryColumn(body);
		final float recentEnd = recentColumn(body);
		endAt(body, Math.max(Math.max(identityEnd, masteryEnd), recentEnd) + d(16, 8));
	}

	/** The newest games and achievements: what the Matches and Achievements tabs list first. */
	private float recentColumn(final FrameLayout body) {
		final LauncherBoard b = this.activity.board;
		final float x = d(1496, 802);
		final float w = (b.contentW - (2 * b.pageInset)) - x;
		final int text = this.activity.art.text();
		final int text2 = this.activity.art.text2();
		final int gold = this.activity.art.gold();
		sectionHeader(body, getString(R.string.profile_recent_matches), x, d(16, 14), w, d(62, 27), d(42, 19));
		this.matches.bind(this.data);
		this.achievements.bind(this.data);

		final List<ProfileGame> games = com.etheller.warsmash.launcher.ProfileLogic.filtered(this.data.games,
				com.etheller.warsmash.launcher.ProfileLogic.ALL);
		final float pitch = d(100, 49.3f);
		final float rowH = d(92, 46);
		final String[] races = glueList(RACES, 0);
		final int count = Math.min(RECENT_GAMES, games.size());
		float cy = d(141, 79);
		if (count == 0) {
			label(body, getString(R.string.profile_no_matches), d(40, 20), text2, x + d(24, 10), cy, w - d(24, 10), LEFT);
		}
		for (int i = 0; i < count; i++) {
			final ProfileGame game = games.get(i);
			final float mark = d(64, 30);
			place(body, resultMark(game.result, mark), x + d(10, 6), cy - (mark / 2), mark, mark);
			final float raceIcon = d(70, 33);
			if ((game.race >= 0) && (game.race < RACES.length)) {
				final ImageView race = picture(SkinArt.raceIcon(game.race), ImageView.ScaleType.FIT_CENTER);
				race.setContentDescription(LauncherKit.glueText(races[game.race]));
				place(body, race, x + d(100, 50), cy - (raceIcon / 2), raceIcon, raceIcon);
			}
			final float nameX = x + d(192, 91);
			final float xpW = d(170, 80);
			final CharSequence name = this.matches.matchName(game);
			final String kind = ProfileGame.SOURCE_LAN.equals(game.source)
					? " (" + getString(R.string.profile_mode_lan) + ")" : "";
			final float nameW = (x + w) - xpW - nameX - d(8, 4);
			final int kept = FittedLine.kept(this.activity.dialogs.measure, name.toString(), kind, nameW, d(36, 19));
			label(body, android.text.TextUtils.concat(name.subSequence(0, kept),
					kept < name.length() ? FittedLine.ELLIPSIS : "", kind), d(36, 19), text, nameX, cy, nameW, LEFT, 1);
			final TextView xp = label(body, this.matches.xpText(game), d(36, 19), game.xp > 0 ? gold : text2,
					(x + w) - xpW, cy, xpW, RIGHT);
			final View hit = new View(this.activity);
			onTap(hit, false, v -> show(TAB_MATCHES));
			final String why = this.matches.xpTip(game);
			if (why != null) {
				hint(hit, why);
			}
			place(body, hit, x, cy - (rowH / 2), w, rowH);
			cy += pitch;
		}

		final float headY = d(734, 368);
		final float headH = d(62, 27);
		sectionHeader(body, getString(R.string.profile_tab_achievements), x, headY, w, headH, d(42, 19));
		if (this.data.achievements == null) {
			label(body, getString(R.string.profile_ach_none), d(40, 20), text2, x + d(24, 10), headY + headH + d(60, 24),
					w - d(24, 10), LEFT, 0.5f);
			return headY + headH + d(100, 40);
		}
		final List<AchievementDefs.Def> newest = newestAchievements();
		int reached = 0;
		for (final AchievementDefs.Def def : newest) {
			reached += this.data.progress.isUnlocked(def.id) ? 1 : 0;
		}
		label(body, reached + " / " + newest.size(), d(36, 19), text2, (x + w) - d(220, 100) - d(16, 8), headY + (headH / 2),
				d(220, 100), RIGHT);
		final int columns = this.activity.board.tablet ? 3 : 4;
		final int slots = this.activity.board.tablet ? 9 : 8;
		final float pitchX = w / columns;
		final float[] reach = this.achievements.chipReach();
		final float[] grid = ProfileLogic.achievementGrid(d(909, 447.5f), pitchX, d(194, 85.3f), this.summaryBottom,
				(slots + columns - 1) / columns, reach[0], reach[1]);
		final float size = grid[0];
		final float rowPitch = grid[1];
		float lastY = headY + headH;
		for (int i = 0; i < Math.min(slots, newest.size()); i++) {
			final AchievementDefs.Def def = newest.get(i);
			final float cx = x + (pitchX * ((i % columns) + 0.5f));
			final float y = d(909, 447.5f) + ((i / columns) * rowPitch);
			final boolean open = this.data.progress.isUnlocked(def.id);
			place(body, iconTile(this.achievements.achievementArt(def), size, !open, true), cx - (size / 2),
					y - (size / 2), size, size);
			this.achievements.placeChip(body, def, cx - (size / 2), y - (size / 2), size, open);
			if (this.data.progress.unseen.contains(def.id)) {
				final float pad = size * 0.06f;
				ring(body, cx - (size / 2) - pad, y - (size / 2) - pad, size + (2 * pad), size + (2 * pad));
			}
			final View hit = new View(this.activity);
			hit.setContentDescription(this.achievements.nameOf(def));
			onTap(hit, false, v -> show(TAB_ACHIEVEMENTS));
			hint(hit, this.achievements.tipOf(def));
			place(body, hit, cx - (size / 2), y - (size / 2), size, size);
			lastY = y + Math.max(size / 2, (size * (reach[0] - 0.5f)) + reach[1]);
		}
		return lastY + d(6, 3);
	}

	/** The achievements the Summary shows: the unlocked ones, the newest first, then the locked ones nearest to done. */
	private List<AchievementDefs.Def> newestAchievements() {
		final List<AchievementDefs.Def> unlocked = new ArrayList<>();
		final List<AchievementDefs.Def> locked = new ArrayList<>();
		for (int c = 0; c < ProfileLogic.CATEGORIES; c++) {
			for (final AchievementDefs.Def def : ProfileLogic.inCategory(this.data, c)) {
				(this.data.progress.isUnlocked(def.id) ? unlocked : locked).add(def);
			}
		}
		unlocked.sort((a, c) -> Long.compare(this.data.progress.unlockTime(c.id), this.data.progress.unlockTime(a.id)));
		locked.sort((a, c) -> Double.compare(closeness(c), closeness(a)));
		final List<AchievementDefs.Def> all = new ArrayList<>(unlocked);
		all.addAll(locked);
		return all;
	}

	private double closeness(final AchievementDefs.Def def) {
		final double[] counter = this.data.progress.achievementCounter(def.id);
		return counter[1] > 0 ? counter[0] / counter[1] : 0;
	}

	/** The portrait and name, the level and its bar, the sums and the table of races. */
	private float identity(final FrameLayout body) {
		final String name = this.data.name;
		final int text = this.activity.art.text();
		final int text2 = this.activity.art.text2();
		final int gold = this.activity.art.gold();
		final float portrait = d(262, 133);
		final View picture = framedPicture(this.activity.profilePage.portraitBitmap(
				this.activity.profiles.portrait(name)), portrait);
		picture.setContentDescription(getString(R.string.profile_portrait));
		onTap(picture, false, v -> this.activity.profilePage.showChoosePortrait(name));
		place(body, picture, d(30, 20), d(10, 12), portrait, portrait);

		final float nameX = d(330, 171);
		final float columnEnd = d(660, 350);
		final TextView title = fitWidth(boldText(name.toUpperCase(Locale.ROOT), d(62, 30), text), 0.5f);
		title.setGravity(Gravity.CENTER_VERTICAL);
		place(body, title, nameX, d(70, 33) - (d(62, 30) * 0.75f), columnEnd + d(40, 0) - nameX, d(62, 30) * 1.5f);

		final int level = this.data.progress.level.level;
		final float levelSize = d(86, 40);
		final View levelIcon = playerIcon(this.data, levelSize);
		place(body, levelIcon, nameX + d(20, 0), d(171, 80) - (levelSize / 2), levelSize, levelSize);
		final float levelX = nameX + d(130, 50);
		final TextView levelText = label(body, glue("LEVEL") + " " + level, d(46, 24), gold, levelX, d(171, 80),
				columnEnd - levelX, LEFT);
		hint(levelIcon, getString(R.string.profile_tip_xp, this.data.progress.xp));
		hint(levelText, getString(R.string.profile_tip_xp, this.data.progress.xp));
		if (this.data.created > 0) {
			label(body, getString(R.string.profile_created_on,
					new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date(this.data.created))),
					d(30, 18), text2, nameX + d(20, 0), d(261, 121), columnEnd - nameX, LEFT);
		}

		final float left = d(18, 18);
		label(body, getString(R.string.profile_experience), d(32, 18), text2, left, d(372, 168), d(300, 160), LEFT);
		final com.etheller.warsmash.launcher.AccountXp.Level xp = this.data.progress.level;
		final String amounts = xp.needed > 0 ? LauncherNumbers.whole(xp.into) + " / " + LauncherNumbers.whole(xp.needed)
				: LauncherNumbers.whole(this.data.progress.xp);
		label(body, amounts, d(32, 18), text, columnEnd - d(320, 170), d(372, 168), d(320, 170), RIGHT);
		final float barH = d(46, 20);
		final View experience = bar(xp.needed > 0 ? (float) xp.into / xp.needed : 1);
		hint(experience, getString(R.string.profile_tip_xp, this.data.progress.xp));
		place(body, experience, left, d(429, 195) - (barH / 2), columnEnd - left - d(3, 0), barH);

		final float valueX = d(350, 192);
		final int games = this.data.wins + this.data.losses;
		final CharSequence[] names = { glueLabel("COLON_WINS"), glueLabel("COLON_LOSSES"),
			glueLabel("COLON_WIN_PERCENTAGE"), getString(R.string.profile_played) };
		final String[] values = { Integer.toString(this.data.wins), Integer.toString(this.data.losses),
			games > 0 ? Math.round((this.data.wins * 100f) / games) + " %" : "–",
			getString(R.string.profile_hours, Math.round(this.data.seconds / 3600f)) };
		final float rows = d(72, 32);
		for (int i = 0; i < names.length; i++) {
			final float cy = d(511, 233) + (i * rows);
			label(body, names[i], d(36, 20), text2, left, cy, valueX - left, LEFT);
			label(body, values[i], d(36, 20), text, valueX, cy, columnEnd - valueX, LEFT);
		}

		final float gamesX = d(348, 191);
		final float winsX = d(519, 285);
		label(body, getString(R.string.profile_games), d(30, 18), text2, gamesX, d(831, 369), d(160, 90), LEFT);
		label(body, getString(R.string.profile_wins), d(30, 18), text2, winsX, d(831, 369), d(140, 80), LEFT);
		final String[] races = glueList(RACES, 0);
		final int[] order = { 1, 2, 3, 4, 0 };
		final float raceIcon = d(56, 27);
		float cy = 0;
		for (int i = 0; i < order.length; i++) {
			final int race = order[i];
			cy = d(910, 399) + (i * d(112, 31.5f));
			final View row = new View(this.activity);
			place(body, row, 0, cy - d(50, 16), columnEnd, d(100, 33));
			final int decided = this.data.races[race][0] - this.data.raceTies[race];
			final int percent = decided > 0 ? Math.round((this.data.races[race][1] * 100f) / decided) : 0;
			hint(row, glue("COLON_WIN_PERCENTAGE") + " " + percent + " %");
			final ImageView mark = picture(SkinArt.raceIcon(race), ImageView.ScaleType.FIT_CENTER);
			place(body, mark, d(20, 18), cy - (raceIcon / 2), raceIcon, raceIcon);
			final float nameAt = d(112, 57);
			label(body, LauncherKit.glueText(races[race]), d(38, 20), text, nameAt, cy, gamesX - nameAt - 8, LEFT);
			label(body, Integer.toString(this.data.races[race][0]), d(38, 20), text, gamesX, cy, d(140, 80), LEFT);
			label(body, Integer.toString(this.data.races[race][1]), d(38, 20), gold, winsX, cy, d(140, 80), LEFT);
		}
		return cy + d(60, 24);
	}

	/** The overall standing and the campaigns with their tiers. */
	private float masteryColumn(final FrameLayout body) {
		final float x = d(748, 387);
		final float w = d(700, 383);
		final int text = this.activity.art.text();
		final int gold = this.activity.art.gold();
		sectionHeader(body, getString(R.string.profile_tab_mastery), x, d(16, 14), w, d(62, 27), d(42, 19));

		final float badge = d(250, 113);
		final View emblem = badge(this.data.tier, badge, false);
		place(body, emblem, x + d(6, 10), d(228, 125) - (badge / 2), badge, badge);
		hint(emblem, glue("HIGHEST_RANK_LABEL") + ": " + tierName(this.data.tier));
		final float textX = x + d(272, 146);
		final float barW = d(337, 194);
		label(body, tierName(this.data.tier), d(62, 28), gold, textX, d(161, 82), x + w - textX, LEFT);
		final boolean ranked = this.data.progress.missions.size() > 0;
		final TextView rating = label(body, ranked ? rating(this.data.rating) : "–", d(40, 20), text, textX,
				d(234, 117), barW, LEFT);
		hint(rating, getString(this.data.missionTotal == 1 ? R.string.profile_tip_points_one
				: R.string.profile_tip_points, rating(this.data.rating), this.data.missionTotal));
		final float barH = d(42, 19);
		place(body, bar(tierProgress(this.data.rating, this.data.tier)), textX, d(293, 149) - (barH / 2), barW, barH);
		if (this.data.tier < (CampaignMastery.TIERS - 1)) {
			final float next = d(66, 32);
			final View nextBadge = badge(this.data.tier + 1, next, true);
			place(body, nextBadge, textX + barW + d(14, 6), d(293, 149) - (next / 2), next, next);
			hint(nextBadge, nextTierTip(this.data.tier));
		}

		final List<CampaignRow> rows = campaignRows();
		final float pitch = d(97, 33.5f);
		float cy = d(430, 205);
		Boolean frozen = null;
		for (final CampaignRow row : rows) {
			if ((frozen == null) || (frozen != row.frozen)) {
				if (frozen != null) {
					cy += pitch;
				}
				frozen = row.frozen;
				label(body, getString(row.frozen ? R.string.profile_frozen : R.string.profile_reign), d(40, 19), gold,
						x, cy, w, LEFT);
				final View line = new View(this.activity);
				line.setBackgroundColor(Color.argb(0x33, 0xFF, 0xFF, 0xFF));
				place(body, line, x, cy + d(34, 14), w, 2);
				cy += d(80, 32);
			}
			else {
				cy += pitch;
			}
			campaignLine(body, row, x, w, cy);
		}
		return cy + d(60, 24);
	}

	/** One campaign of the Summary: its emblem, name, bar to the next tier and tier. */
	private void campaignLine(final FrameLayout body, final CampaignRow row, final float x, final float w,
			final float cy) {
		final int tier = row.tier();
		final float icon = d(74, 30);
		final View emblem = badge(tier, icon, false);
		place(body, emblem, x + d(8, 6), cy - (icon / 2), icon, icon);
		final float nameX = x + d(80, 40);
		final float barX = x + d(338, 200);
		final float barW = d(170, 90);
		final boolean played = row.view != null;
		final CharSequence name = CampaignChoice.shortCampaign(glueLabel(row.entry.getData().getHeader(),
				row.entry.getData().getHeader()));
		label(body, name, d(38, 20), played ? this.activity.art.text() : this.activity.art.text2(), nameX, cy,
				barX - nameX - 8, LEFT);
		final float barH = d(28, 14);
		place(body, bar(played ? tierProgress(row.view.rating, tier) : 0), barX, cy - (barH / 2), barW, barH);
		final float tierX = barX + barW + d(12, 2);
		label(body, tierName(tier), d(36, 19),
				played ? this.activity.art.gold() : this.activity.art.text2(), tierX, cy, x + w - tierX, RIGHT);
		final View hit = new View(this.activity);
		onTap(hit, false, v -> {
			chooseCampaign(row.key);
			show(TAB_MASTERY);
		});
		place(body, hit, x, cy - d(46, 17), w, d(92, 34));
		if (played) {
			hint(hit, glue("HIGHEST_RANK_LABEL") + ": " + tierName(tier) + "\n"
					+ getString(R.string.profile_tip_rating, rating(row.view.rating)));
		}
	}

	/** The campaigns of the catalog under the game they belong to, with what the profile reached in each. */
	private List<CampaignRow> campaignRows() {
		final List<CampaignRow> rows = new ArrayList<>();
		if (this.activity.campaigns == null) {
			return rows;
		}
		final CampaignCatalog catalog = this.activity.campaigns.catalog;
		// The combined list runs on from Reign of Chaos into The Frozen Throne at its first expansion campaign.
		boolean frozen = !catalog.isUnified() && !catalog.isClassicList();
		for (final CampaignCatalog.Entry entry : catalog.getEntries()) {
			if (entry.isCustom()) {
				continue;
			}
			frozen |= catalog.isUnified() && entry.getSection().toLowerCase(Locale.ROOT).endsWith("ex");
			rows.add(new CampaignRow(entry, frozen, this.data.campaign(entry)));
		}
		return rows;
	}

	private void chooseCampaign(final String key) {
		this.activity.preferences.edit().putString(KEY_MASTERY_CHOSEN, key).apply();
	}

	/** The campaign the Mastery tab shows: the one chosen last, else the one played last, else the first. */
	private CampaignRow chosenCampaign(final List<CampaignRow> rows) {
		final String chosen = this.activity.preferences.getString(KEY_MASTERY_CHOSEN, null);
		for (final CampaignRow row : rows) {
			if (row.key.equals(chosen)) {
				return row;
			}
		}
		for (int i = this.data.games.size() - 1; i >= 0; i--) {
			final ProfileGame game = this.data.games.get(i);
			if (game.campaign() && !game.customCampaign) {
				for (final CampaignRow row : rows) {
					if (row.key.equals(ProfileGame.sectionOf(game.mapKey))) {
						return row;
					}
				}
			}
		}
		return rows.isEmpty() ? null : rows.get(0);
	}

	// ---- Campaign Mastery ----

	private void mastery(final FrameLayout content, final float top, final float fullH) {
		final LauncherBoard b = this.activity.board;
		final List<CampaignRow> rows = campaignRows();
		final CampaignRow chosen = chosenCampaign(rows);
		final float listW = d(692, 363);
		final float gap = d(36, 23);
		final FrameLayout listPanel = framed(content, 0, top, listW, fullH - top);
		final FrameLayout list = scrolled(listPanel, listW, fullH - top);
		final float inner = listW - (2 * b.pageInset);
		final float pitch = d(140, 53.3f);
		final int gold = this.activity.art.gold();
		float cy = d(45, 23);
		Boolean frozen = null;
		for (final CampaignRow row : rows) {
			if ((frozen == null) || (frozen != row.frozen)) {
				if (frozen != null) {
					cy += pitch;
				}
				frozen = row.frozen;
				label(list, getString(row.frozen ? R.string.profile_frozen : R.string.profile_reign), d(40, 19), gold,
						d(4, 4), cy, inner, LEFT);
				cy += d(80, 41);
			}
			else {
				cy += pitch;
			}
			masteryListRow(list, row, row == chosen, inner, cy);
		}
		endAt(list, cy + d(70, 30));
		final float rightX = listW + gap;
		final float rightW = b.contentW - rightX;
		final FrameLayout rightPanel = framed(content, rightX, top, rightW, fullH - top);
		if (chosen != null) {
			final FrameLayout detail = scrolled(rightPanel, rightW, fullH - top);
			campaignDetail(detail, chosen, rightW - (2 * b.pageInset));
		}
	}

	private void masteryListRow(final FrameLayout list, final CampaignRow row, final boolean chosen, final float w,
			final float cy) {
		final float h = d(90, 43);
		if (chosen) {
			gold(list, 0, cy - (h / 2), w, h);
		}
		final int tier = row.tier();
		final float icon = d(85, 30);
		place(list, badge(tier, icon, false), d(10, 6), cy - (icon / 2), icon, icon);
		final float nameX = d(97, 40);
		final boolean played = row.view != null;
		final float tierW = d(220, 110);
		label(list, CampaignChoice.shortCampaign(glueLabel(row.entry.getData().getHeader(),
				row.entry.getData().getHeader())), d(40, 20), played ? this.activity.art.text() : this.activity.art.text2(),
				nameX, cy, w - nameX - tierW - d(30, 10), LEFT);
		label(list, tierName(tier), d(36, 19),
				played ? this.activity.art.gold() : this.activity.art.text2(), w - tierW - d(16, 8), cy, tierW, RIGHT);
		final View hit = new View(this.activity);
		onTap(hit, false, v -> {
			chooseCampaign(row.key);
			show(TAB_MASTERY);
		});
		place(list, hit, 0, cy - (h / 2), w, h);
	}

	/** The chosen campaign: emblem, tier, rating and bar, then a table of its missions. */
	private void campaignDetail(final FrameLayout body, final CampaignRow row, final float w) {
		final int text = this.activity.art.text();
		final int text2 = this.activity.art.text2();
		final int gold = this.activity.art.gold();
		final int tier = row.tier();
		final boolean played = row.view != null;
		final float badge = d(238, 100);
		final View emblem = badge(tier, badge, false);
		place(body, emblem, d(35, 14), d(228, 57) - (badge / 2), badge, badge);
		hint(emblem, glue("HIGHEST_RANK_LABEL") + ": " + tierName(tier));
		final float textX = d(322, 139);
		label(body, glueLabel(row.entry.getData().getHeader(), row.entry.getData().getHeader()), d(52, 24), text,
				textX, d(55, 21), w - textX, LEFT);
		label(body, tierName(tier), d(62, 30), gold, textX, d(134, 59), w - textX, LEFT);
		final TextView rating = label(body, played ? rating(row.view.rating) : "–", d(40, 20), text, textX, d(209, 99),
				d(110, 60), LEFT);
		final CampaignCatalog.Entry entry = row.entry;
		final boolean reforged = this.activity.campaigns.reforgedMaps(entry,
				this.activity.profiles.campaignMaps(this.data.name));
		final List<CampaignMission> missions = ProfileData.playable(entry, reforged);
		hint(rating, getString(missions.size() == 1 ? R.string.profile_tip_points_one
				: R.string.profile_tip_points, rating(played ? row.view.rating : 0), missions.size()));
		final float barX = d(434, 207);
		final float barW = d(555, 300);
		final float barH = d(38, 17);
		place(body, bar(played ? tierProgress(row.view.rating, tier) : 0), barX, d(209, 99) - (barH / 2), barW, barH);
		if (tier < (CampaignMastery.TIERS - 1)) {
			final float next = d(60, 37);
			final View nextBadge = badge(tier + 1, next, true);
			place(body, nextBadge, barX + barW + d(30, 16), d(209, 99) - (next / 2), next, next);
			hint(nextBadge, nextTierTip(tier));
		}

		if (this.activity.board.tablet) {
			sectionHeader(body, getString(R.string.profile_missions), 16, 457, w - 32, 61, 42);
		}
		final float headY = d(563, 149);
		final float size = d(32, 18);
		label(body, getString(R.string.profile_mission), size, text2, d(23, 10), headY, d(500, 200), LEFT);
		final float[] columns = { d(710, 431), d(869, 511), d(1028, 591) };
		final String[] difficulties = { "EASY", "NORMAL", "HARD" };
		final float columnW = d(150, 76);
		for (int i = 0; i < columns.length; i++) {
			label(body, glueLabel(difficulties[i]), size, text2, columns[i] - (columnW / 2), headY, columnW, CENTRE);
		}
		final float scoreRight = d(1259, 704);
		label(body, glueLabel("SCORE"), size, text2, scoreRight - d(150, 76), headY, d(150, 76), RIGHT);
		final float rowH = d(78, 38);
		final float pitch = d(96, 45.3f);
		float cy = d(652, 187);
		for (final CampaignMission mission : missions) {
			final ProfileData.MissionRow state = this.data.mission(entry, entry.getMissions(reforged).indexOf(mission),
					reforged);
			rowBack(body, d(16, 6), cy - (rowH / 2), w - (2 * d(16, 6)), rowH, false);
			final boolean won = (state != null) && state.state.won();
			label(body, glueLabel(mission.getMissionName(), mission.getMissionName()), d(36, 19),
					won ? text : text2, d(32, 12), cy, columns[0] - (columnW / 2) - d(32, 12) - 8, LEFT);
			for (int difficulty = 0; difficulty < columns.length; difficulty++) {
				final boolean at = won && state.state.wonAt(difficulty);
				final long percent = at ? Math.round(state.state.best[difficulty] * 100) : 0;
				label(body, at ? percent + " %" : "-", d(34, 18), !at ? text2 : percent >= 100 ? GREEN : text,
						columns[difficulty] - (columnW / 2), cy, columnW, CENTRE);
			}
			label(body, won ? Long.toString(Math.round(state.state.points)) : "-", d(36, 19), won ? gold : text2,
					scoreRight - d(150, 76), cy, d(150, 76), RIGHT);
			if (won && state.raised) {
				final float mark = d(30, 14);
				final View raised = new RaisedMark(this.activity);
				place(body, raised, scoreRight + d(28, 10), cy - (mark / 2), mark, mark);
				final View tip = new View(this.activity);
				hint(tip, "+" + state.gain);
				place(body, tip, scoreRight + d(8, 2), cy - (rowH / 2), d(70, 30), rowH);
			}
			cy += pitch;
		}
		endAt(body, cy + d(30, 10));
	}
}
