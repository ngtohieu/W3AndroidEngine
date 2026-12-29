package com.etheller.warsmash.desktop.launcher;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Align;
import com.etheller.warsmash.launcher.AccountXp;
import com.etheller.warsmash.launcher.AchievementDefs;
import com.etheller.warsmash.launcher.AchievementText;
import com.etheller.warsmash.launcher.CampaignChoice;
import com.etheller.warsmash.launcher.CampaignMastery;
import com.etheller.warsmash.launcher.CampaignResult;
import com.etheller.warsmash.launcher.CustomGame;
import com.etheller.warsmash.launcher.FittedLine;
import com.etheller.warsmash.launcher.FrameGeometry;
import com.etheller.warsmash.launcher.GameCatalog;
import com.etheller.warsmash.launcher.GameResult;
import com.etheller.warsmash.launcher.GlueText;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.LauncherNumbers;
import com.etheller.warsmash.launcher.LauncherText;
import com.etheller.warsmash.launcher.PlayerIcons;
import com.etheller.warsmash.launcher.PortraitLocks;
import com.etheller.warsmash.launcher.ProfileData;
import com.etheller.warsmash.launcher.ProfileGame;
import com.etheller.warsmash.launcher.ProfileLogic;
import com.etheller.warsmash.launcher.ProfileProgress;
import com.etheller.warsmash.launcher.Profiles;
import com.etheller.warsmash.launcher.ProgressDelta;
import com.etheller.warsmash.launcher.SkinArt;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMission;

/**
 * The Player Profile on the desktop: the tab bar with the Summary, Campaign Mastery, Matches, Achievements and Icons
 * pages, the profile list, the cards of one game and of one achievement, and the strips that tell of new rewards. It
 * draws what the Android launcher's profile pages show, from the same {@link ProfileData} and {@link ProfileLogic}.
 */
final class ProfilePages {
	static final int TAB_SUMMARY = 0;
	static final int TAB_MASTERY = 1;
	static final int TAB_MATCHES = 2;
	static final int TAB_ACHIEVEMENTS = 3;
	static final int TAB_ICONS = 4;
	private static final int TABS = 5;
	private static final String KEY_MASTERY_CHOSEN = "profile.mastery.chosen";
	private static final String KEY_CATEGORY = "profile.achievements.category";
	/** The games the Matches list shows, the newest first. */
	private static final int LISTED = 200;
	private static final int SELECTION = 0xFF3C8CFF;
	/** The rows of the Icons grid: the races in the order of the Summary's table, then the tournament icons. */
	private static final int[] ORDER = { 1, 2, 3, 4, 0, PlayerIcons.TOURNEY };

	private final LauncherScreen s;
	private final Gui g;
	private final ProfileUi u;

	private int tab;
	private boolean listMode;
	private ProfileData data;
	/** The portraits locked to the profile while Choose Portrait is open, and the data they were taken from. */
	private PortraitLocks portraitLocks;
	private ProfileData portraitData;
	private boolean reading;
	private String listSelected;
	private Map<String, ProfileData> listData;
	private boolean readingList;
	/** The number of the reading that counts; one begun before the data was dropped answers too late. */
	private int reads;

	private int filter = ProfileLogic.ALL;
	private List<GameCatalog.ReplayEntry> replays;
	private boolean readingReplays;
	private ProfileGame matchCard;
	/** The replay of the card's game, looked for once among the replays read. */
	private GameCatalog.ReplayEntry cardReplay;
	private ProfileGame cardReplayOf;
	private List<GameCatalog.ReplayEntry> cardReplayIn;
	private AchievementDefs.Def achievementCard;
	private int category = -1;
	private boolean expansion;
	private PlayerIcons.Icon selected;
	private boolean editionChosen;

	private final Toasts toasts = new Toasts();

	ProfilePages(final LauncherScreen screen) {
		this.s = screen;
		this.g = screen.gui;
		this.u = new ProfileUi(screen);
	}

	// ---------------------------------------------------------------- opening and data

	/** Opens the profile page on a tab; the data is read again. */
	void open(final int tabToShow) {
		forget();
		this.tab = tabToShow;
		this.listMode = false;
	}

	/** The data is read again the next time the page shows. */
	void forget() {
		this.data = null;
		this.listData = null;
		this.reads++;
		this.reading = false;
		this.readingList = false;
		this.category = -1;
		this.editionChosen = false;
		this.selected = null;
		this.matchCard = null;
		this.achievementCard = null;
		this.replays = null;
		this.summaryEnd = 0;
		this.seenFresh = null;
	}

	void openList() {
		this.listMode = true;
		this.listSelected = this.s.profiles.current();
		dropList();
	}

	private void dropList() {
		this.listData = null;
		this.reads++;
		this.reading = false;
		this.readingList = false;
	}

	/** A profile has another name now; its row stays the chosen one. */
	void renamed(final String old, final String name) {
		forget();
		if (old.equals(this.listSelected)) {
			this.listSelected = name;
		}
	}

	/** The ring of what is new, over a place of the screen. */
	void ring(final float x, final float y, final float w, final float h) {
		this.u.ring(x, y, w, h);
	}

	/** The icon of the Home chip: the one the profile chose, before that the account's level icon. */
	void chipIcon(final PlayerIcons.Icon chosen, final int iconTier, final float x, final float y, final float size) {
		this.u.origin(0, 0);
		final String file = this.u.iconFile(chosen);
		if ((file != null) && this.s.art.has(file)) {
			this.u.iconTile(file, x, y, size, false, false);
		}
		else {
			this.u.levelIcon(iconTier, x, y, size);
		}
		this.u.origin(this.s.board.contentX, pageTop());
	}

	boolean modalOpen() {
		return (this.matchCard != null) || (this.achievementCard != null);
	}

	void closeModal() {
		this.matchCard = null;
		this.achievementCard = null;
	}

	/** Esc on the page: closes the card, else the list goes back to the Summary. Returns whether it did something. */
	boolean back() {
		if (modalOpen()) {
			closeModal();
			return true;
		}
		if (this.listMode) {
			this.listMode = false;
			return true;
		}
		return false;
	}

	private boolean ensureData() {
		final String name = this.s.profiles.current();
		if ((this.data != null) && this.data.name.equals(name)) {
			return true;
		}
		this.data = null;
		if ((this.s.campaigns == null) || this.reading) {
			return false;
		}
		this.reading = true;
		final GameCatalog.Campaigns known = this.s.campaigns;
		final Profiles profiles = this.s.profiles;
		final GameCatalog catalog = this.s.catalog;
		final int number = ++this.reads;
		final Thread reader = new Thread(() -> {
			ProfileData loaded = null;
			try {
				this.s.disk.finish();
				loaded = ProfileData.load(profiles, name, known, catalog.achievementDefs());
			}
			catch (final RuntimeException e) {
				com.etheller.warsmash.launcher.LauncherLog.w("Unable to read the profile", e);
			}
			final ProfileData result = loaded;
			Gdx.app.postRunnable(() -> {
				if (number != this.reads) {
					return;
				}
				this.reading = false;
				if ((result != null) && result.name.equals(this.s.profiles.current())) {
					this.data = result;
				}
			});
		}, "profile-data");
		reader.setDaemon(true);
		reader.start();
		return false;
	}

	// ---------------------------------------------------------------- the page

	/** The height of a card's action button with its holder: the blue button keeps the size the skin gives it. */
	private float actionH(final float inner) {
		return this.s.art.reforged || !this.s.art.has(SkinArt.HOLDER) ? inner
				: inner / (1 - (2 * SkinArt.HOLDER_RIM));
	}

	/** A card's action button, in the stone holder of the Classic skin; the place is the holder's. */
	private boolean action(final Object id, final String label, final float x, final float y, final float w,
			final float inner, final int tone) {
		return this.g.framedButton(id, label, x, y, w, actionH(inner), this.s.board.buttonText, tone);
	}

	private float pageTop() {
		return this.s.board.tablet ? 40 : 12;
	}

	private float pageH() {
		final float bottom = this.s.board.tablet ? 40 : 12;
		return this.s.board.height - pageTop() - bottom;
	}

	void draw() {
		final LauncherBoard b = this.s.board;
		this.u.origin(b.contentX, pageTop());
		if (this.listMode) {
			drawList();
			return;
		}
		if (!ensureData()) {
			this.g.text(this.s.s("game_loading_list"), b.contentX, pageTop(), b.contentW, pageH(), b.body,
					this.g.palette.text2, Align.center);
			drawTabs();
			return;
		}
		final float top = drawTabs();
		switch (this.tab) {
		case TAB_MASTERY:
			mastery(top);
			break;
		case TAB_MATCHES:
			matches(top);
			break;
		case TAB_ACHIEVEMENTS:
			achievements(top);
			break;
		case TAB_ICONS:
			icons(top);
			break;
		default:
			summaryPage(top);
			break;
		}
	}

	/** The tab bar and, square at its end, the button of the profile list; returns where the page under it starts. */
	private float drawTabs() {
		final LauncherBoard b = this.s.board;
		final String[] names = { this.s.s("profile_tab_summary"), this.s.s("profile_tab_mastery"),
			this.s.s("profile_tab_matches"), this.s.s("profile_tab_achievements"), this.s.s("profile_tab_icons") };
		final float holder = this.s.art.reforged ? 0 : 2 * b.tabH * SkinArt.HOLDER_RIM;
		final float[] widths = this.g.tabWidths(names, holder + ((b.tabH - holder) * 0.4f), b.tabText, b.contentW - b.tabH - (TABS * b.tabGap));
		float next = b.contentX;
		for (int i = 0; i < TABS; i++) {
			final float x = next;
			final float tabW = widths[i];
			next += tabW + b.tabGap;
			if (this.g.framedButton("ptab" + i, names[i], x, pageTop(), tabW, b.tabH, b.tabText,
					i == this.tab ? Gui.TONE_CHOSEN : Gui.TONE_TAB)) {
				this.s.playClick();
				this.tab = i;
				this.matchCard = null;
				this.achievementCard = null;
			}
			if ((i == TAB_ACHIEVEMENTS) && (this.data != null) && !this.data.progress.unseen.isEmpty()) {
				// Something new among the achievements rings their tab until each category with news was looked at.
				this.u.ring(x, pageTop(), tabW, b.tabH);
			}
		}
		final float listX = (b.contentX + b.contentW) - b.tabH;
		if (this.g.framedButton("plist", "", listX, pageTop(), b.tabH, b.tabH, 20, Gui.TONE_TAB)) {
			this.s.playClick();
			openList();
		}
		final float pad = b.tabH * (this.s.art.reforged ? 0.22f : 0.275f);
		this.g.contain(this.s.art.image(SkinArt.ICON_SEARCH), listX + pad, pageTop() + pad, b.tabH - (2 * pad),
				b.tabH - (2 * pad), 1);
		if (this.g.over(listX, pageTop(), b.tabH, b.tabH)) {
			this.g.tip(GlueText.plain(this.s.glue("PROFILE_LIST")));
		}
		return b.tabH + (b.tablet ? 40 : 14);
	}

	/** A framed panel and, inside it, a scrolling body whose corner is the origin of the drawing that follows. */
	private void scrollBegin(final String id, final float px, final float py, final float pw, final float ph,
			final float topExtra, final float contentH) {
		final LauncherBoard b = this.s.board;
		final float inset = b.pageInset;
		final float rx = b.contentX + px + inset;
		final float ry = pageTop() + py + inset + topExtra;
		final float offset = this.g.beginList(id, rx, ry, pw - (2 * inset), ph - (2 * inset) - topExtra, contentH);
		this.u.origin(rx, ry - offset);
	}

	private void scrollEnd() {
		this.g.endList();
		this.u.origin(this.s.board.contentX, pageTop());
	}

	private void panel(final float x, final float y, final float w, final float h) {
		this.u.panel(x, y, w, h);
	}

	private float d(final float tablet, final float phone) {
		return this.u.d(tablet, phone);
	}

	private String fmt(final String key, final Object... args) {
		return this.s.s(key, args);
	}

	// ---------------------------------------------------------------- Summary

	private void summaryPage(final float top) {
		final LauncherBoard b = this.s.board;
		final float fullH = pageH();
		panel(0, top, b.contentW, fullH - top);
		this.summaryBottom = (fullH - top) - (2 * b.pageInset) - d(10, 5);
		// The body is as tall as its columns were last frame.
		scrollBegin("psummary", 0, top, b.contentW, fullH - top, 0, this.summaryEnd > 0 ? this.summaryEnd : d(1500, 700));
		final float identityEnd = identity();
		final float masteryEnd = masteryColumn();
		final float recentEnd = recentColumn();
		scrollEnd();
		this.summaryEnd = Math.max(Math.max(identityEnd, masteryEnd), recentEnd) + d(16, 8);
	}

	/** The games the Summary lists. */
	private static final int RECENT_GAMES = 6;

	/** The newest games and achievements: what the Matches and Achievements tabs list first. */
	private float recentColumn() {
		final LauncherBoard b = this.s.board;
		final float x = d(1496, 802);
		final float w = (b.contentW - (2 * b.pageInset)) - x;
		final int text = this.u.text();
		final int text2 = this.u.text2();
		final int gold = this.u.gold();
		this.u.sectionHeader(this.s.s("profile_recent_matches"), x, d(16, 14), w, d(62, 27), d(42, 19));

		final List<ProfileGame> games = this.data.listed(ProfileLogic.ALL);
		final float pitch = d(100, 49.3f);
		final float rowH = d(92, 46);
		final String[] races = this.u.races();
		final int count = Math.min(RECENT_GAMES, games.size());
		float cy = d(141, 79);
		if (count == 0) {
			this.u.fitLabel(this.s.s("profile_no_matches"), d(40, 20), text2, x + d(24, 10), cy, w - d(24, 10), ProfileUi.LEFT);
		}
		for (int i = 0; i < count; i++) {
			final ProfileGame game = games.get(i);
			final float mark = d(64, 30);
			this.u.resultMark(game.result, x + d(10, 6), cy - (mark / 2), mark);
			final float raceIcon = d(70, 33);
			if ((game.race >= 0) && (game.race < CustomGame.RACES.length)) {
				this.u.raceMark(game.race, x + d(100, 50), cy - (raceIcon / 2), raceIcon);
				this.u.tipArea(x + d(100, 50), cy - (raceIcon / 2), raceIcon, raceIcon, races[game.race]);
			}
			final float nameX = x + d(192, 91);
			final float xpW = d(170, 80);
			final String name = matchName(game);
			final String kind = ProfileGame.SOURCE_LAN.equals(game.source) ? " (" + this.s.s("profile_mode_lan") + ")" : "";
			final float nameW = (x + w) - xpW - nameX - d(8, 4);
			final int kept = FittedLine.kept(this.u.g, name, kind, nameW, d(36, 19));
			this.u.label((kept < name.length() ? name.substring(0, kept) + FittedLine.ELLIPSIS : name) + kind, d(36, 19),
					text, nameX, cy, nameW, ProfileUi.LEFT);
			this.u.label(xpText(game), d(36, 19), game.xp > 0 ? gold : text2, (x + w) - xpW, cy, xpW, ProfileUi.RIGHT);
			if ((this.u.hit("srecent" + i, x, cy - (rowH / 2), w, rowH, xpTip(game)) & Gui.CLICK) != 0) {
				this.s.playClick();
				this.tab = TAB_MATCHES;
			}
			cy += pitch;
		}

		final float headY = d(734, 368);
		final float headH = d(62, 27);
		this.u.sectionHeader(this.s.s("profile_tab_achievements"), x, headY, w, headH, d(42, 19));
		if (this.data.achievements == null) {
			this.u.fitLabel(this.s.s("profile_ach_none"), d(40, 20), text2, x + d(24, 10), headY + headH + d(60, 24),
					w - d(24, 10), ProfileUi.LEFT);
			return headY + headH + d(100, 40);
		}
		final List<AchievementDefs.Def> unlocked = new ArrayList<>();
		final List<AchievementDefs.Def> locked = new ArrayList<>();
		for (int c = 0; c < ProfileLogic.CATEGORIES; c++) {
			for (final AchievementDefs.Def def : ProfileLogic.inCategory(this.data, c)) {
				(this.data.progress.isUnlocked(def.id) ? unlocked : locked).add(def);
			}
		}
		unlocked.sort((a, c) -> Long.compare(this.data.progress.unlockTime(c.id), this.data.progress.unlockTime(a.id)));
		locked.sort((a, c) -> Double.compare(closeness(c), closeness(a)));
		final List<AchievementDefs.Def> newest = new ArrayList<>(unlocked);
		newest.addAll(locked);
		this.u.label(unlocked.size() + " / " + newest.size(), d(36, 19), text2, (x + w) - d(220, 100) - d(16, 8),
				headY + (headH / 2), d(220, 100), ProfileUi.RIGHT);
		final int columns = this.s.board.tablet ? 3 : 4;
		final int slots = this.s.board.tablet ? 9 : 8;
		final float pitchX = w / columns;
		final float[] reach = chipReach();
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
			this.u.iconTile(achievementFile(this.data, def), cx - (size / 2), y - (size / 2), size, !open, true);
			if (this.data.progress.unseen.contains(def.id)) {
				final float pad = size * 0.06f;
				this.u.ring((this.u.ox + cx) - (size / 2) - pad, (this.u.oy + y) - (size / 2) - pad, size + (2 * pad),
						size + (2 * pad));
			}
			placeChip(def, cx - (size / 2), y - (size / 2), size, open);
			if ((this.u.hit("srecentach" + def.id, cx - (size / 2), y - (size / 2), size, size,
					achievementTip(this.data, def)) & Gui.CLICK) != 0) {
				this.s.playClick();
				this.tab = TAB_ACHIEVEMENTS;
			}
			lastY = y + Math.max(size / 2, (size * (reach[0] - 0.5f)) + reach[1]);
		}
		return lastY + d(6, 3);
	}

	private double closeness(final AchievementDefs.Def def) {
		final double[] counter = this.data.progress.achievementCounter(def.id);
		return counter[1] > 0 ? counter[0] / counter[1] : 0;
	}

	private float summaryEnd;

	/** Where the Summary's last row may end, so that nothing of it is cut off by the panel. */
	private float summaryBottom;

	/** The name's letters are the largest of the page, so that they may get smaller than others. */
	private static final float SUMMARY_NAME_LEAST = 0.36f;

	/** The portrait and name, the level and its bar, the sums and the table of races. */
	private float identity() {
		final String name = this.data.name;
		final int text = this.u.text();
		final int text2 = this.u.text2();
		final int gold = this.u.gold();
		final float portrait = d(262, 133);
		final float px = d(30, 20);
		final float py = d(10, 12);
		this.u.portrait(this.s.portrait(name), px, py, portrait);
		if ((this.u.hit("sumPortrait", px, py, portrait, portrait, this.s.s("profile_change_portrait")) & Gui.CLICK) != 0) {
			this.s.playClick();
			this.portraitData = this.data;
			this.portraitLocks = PortraitLocks.of(this.data.achievements, this.data.progress, this.s.art.reforged,
					this.s.profiles.portrait(name), this::hasPortrait);
			this.s.openPortraitDialog(name);
		}
		final float nameX = d(330, 171);
		final float columnEnd = d(660, 350);
		this.g.bold(true);
		this.u.fitLabel(name.toUpperCase(Locale.ROOT), d(62, 30), text, nameX, d(70, 33),
				(columnEnd + d(40, 0)) - nameX, ProfileUi.LEFT, SUMMARY_NAME_LEAST);
		this.g.bold(false);

		final int level = this.data.progress.level.level;
		final float levelSize = d(86, 40);
		this.u.playerIcon(this.data, nameX + d(20, 0), d(171, 80) - (levelSize / 2), levelSize);
		final float levelX = nameX + d(130, 50);
		this.u.label(this.s.glue("LEVEL") + " " + level, d(46, 24), gold, levelX, d(171, 80), columnEnd - levelX,
				ProfileUi.LEFT);
		this.u.tipArea(nameX + d(20, 0), d(171, 80) - (levelSize / 2), columnEnd - nameX, levelSize,
				fmt("profile_tip_xp", this.data.progress.xp));
		if (this.data.created > 0) {
			this.u.label(fmt("profile_created_on", new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date(this.data.created))),
					d(30, 18), text2, nameX + d(20, 0), d(261, 121), columnEnd - nameX, ProfileUi.LEFT);
		}

		final float left = d(18, 18);
		this.u.label(this.s.s("profile_experience"), d(32, 18), text2, left, d(372, 168), d(300, 160), ProfileUi.LEFT);
		final AccountXp.Level xp = this.data.progress.level;
		final String amounts = xp.needed > 0 ? LauncherNumbers.whole(xp.into) + " / " + LauncherNumbers.whole(xp.needed)
				: LauncherNumbers.whole(this.data.progress.xp);
		this.u.label(amounts, d(32, 18), text, columnEnd - d(320, 170), d(372, 168), d(320, 170), ProfileUi.RIGHT);
		final float barH = d(46, 20);
		this.u.bar(left, d(429, 195) - (barH / 2), columnEnd - left - d(3, 0), barH, xp.needed > 0 ? (float) xp.into / xp.needed : 1);
		this.u.tipArea(left, d(429, 195) - (barH / 2), columnEnd - left, barH, fmt("profile_tip_xp", this.data.progress.xp));

		final float valueX = d(350, 192);
		final int games = this.data.wins + this.data.losses;
		final String[] names = { this.s.glue("COLON_WINS"), this.s.glue("COLON_LOSSES"),
			this.s.glue("COLON_WIN_PERCENTAGE"), this.s.s("profile_played") };
		final String[] values = { Integer.toString(this.data.wins), Integer.toString(this.data.losses),
			games > 0 ? Math.round((this.data.wins * 100f) / games) + " %" : "–",
			fmt("profile_hours", Math.round(this.data.seconds / 3600f)) };
		final float rows = d(72, 32);
		for (int i = 0; i < names.length; i++) {
			final float cy = d(511, 233) + (i * rows);
			this.u.label(names[i], d(36, 20), text2, left, cy, valueX - left, ProfileUi.LEFT);
			this.u.label(values[i], d(36, 20), text, valueX, cy, columnEnd - valueX, ProfileUi.LEFT);
		}

		final float gamesX = d(348, 191);
		final float winsX = d(519, 285);
		this.u.label(this.s.s("profile_games"), d(30, 18), text2, gamesX, d(831, 369), d(160, 90), ProfileUi.LEFT);
		this.u.fitLabel(this.s.s("profile_wins"), d(30, 18), text2, winsX, d(831, 369), d(140, 80), ProfileUi.LEFT);
		final String[] races = this.u.races();
		final int[] order = { 1, 2, 3, 4, 0 };
		final float raceIcon = d(56, 27);
		float cy = 0;
		for (int i = 0; i < order.length; i++) {
			final int race = order[i];
			cy = d(910, 399) + (i * d(112, 31.5f));
			final int decided = this.data.races[race][0] - this.data.raceTies[race];
			final int percent = decided > 0 ? Math.round((this.data.races[race][1] * 100f) / decided) : 0;
			this.u.tipArea(0, cy - d(50, 16), columnEnd, d(100, 33), this.s.glue("COLON_WIN_PERCENTAGE") + " " + percent + " %");
			this.u.raceMark(race, d(20, 18), cy - (raceIcon / 2), raceIcon);
			final float nameAt = d(112, 57);
			this.u.label(races[race], d(38, 20), text, nameAt, cy, gamesX - nameAt - 8, ProfileUi.LEFT);
			this.u.label(Integer.toString(this.data.races[race][0]), d(38, 20), text, gamesX, cy, d(140, 80), ProfileUi.LEFT);
			this.u.label(Integer.toString(this.data.races[race][1]), d(38, 20), gold, winsX, cy, d(140, 80), ProfileUi.LEFT);
		}
		return cy + d(60, 24);
	}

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

	private String campaignName(final CampaignRow row) {
		final String header = row.entry.getData().getHeader();
		return CampaignChoice.shortCampaign(GlueText.plain(this.s.glue(header, header)));
	}

	/** The campaigns of the catalog under the game they belong to, with what the profile reached in each. */
	private List<CampaignRow> campaignRows() {
		final List<CampaignRow> rows = new ArrayList<>();
		if (this.s.campaigns == null) {
			return rows;
		}
		final CampaignCatalog catalog = this.s.campaigns.catalog;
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
		this.s.preferences.edit().putString(KEY_MASTERY_CHOSEN, key).apply();
	}

	/** The campaign the Mastery tab shows: the one chosen last, else the one played last, else the first. */
	private CampaignRow chosenCampaign(final List<CampaignRow> rows) {
		final String chosen = this.s.preferences.getString(KEY_MASTERY_CHOSEN, null);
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

	/** The overall standing and the campaigns with their tiers. */
	private float masteryColumn() {
		final float x = d(748, 387);
		final float w = d(700, 383);
		final int text = this.u.text();
		final int gold = this.u.gold();
		this.u.sectionHeader(this.s.s("profile_tab_mastery"), x, d(16, 14), w, d(62, 27), d(42, 19));

		final float badge = d(250, 113);
		this.u.badge(this.data.tier, x + d(6, 10), d(228, 125) - (badge / 2), badge, false);
		this.u.tipArea(x + d(6, 10), d(228, 125) - (badge / 2), badge, badge,
				this.s.glue("HIGHEST_RANK_LABEL") + ": " + this.u.tierName(this.data.tier));
		final float textX = x + d(272, 146);
		final float barW = d(337, 194);
		this.u.label(this.u.tierName(this.data.tier), d(62, 28), gold, textX, d(161, 82), (x + w) - textX, ProfileUi.LEFT);
		final boolean ranked = this.data.progress.missions.size() > 0;
		this.u.tipLabel(ranked ? ProfileUi.rating(this.data.rating) : "–", d(40, 20), text, textX, d(234, 117), barW,
				ProfileUi.LEFT, fmt(LauncherText.counted("profile_tip_points", this.data.missionTotal),
						ProfileUi.rating(this.data.rating), this.data.missionTotal));
		final float barH = d(42, 19);
		this.u.bar(textX, d(293, 149) - (barH / 2), barW, barH, ProfileUi.tierProgress(this.data.rating, this.data.tier));
		if (this.data.tier < (CampaignMastery.TIERS - 1)) {
			final float next = d(66, 32);
			this.u.badge(this.data.tier + 1, textX + barW + d(14, 6), d(293, 149) - (next / 2), next, true);
			this.u.tipArea(textX + barW + d(14, 6), d(293, 149) - (next / 2), next, next,
					this.u.nextTierTip(this.data.tier));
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
				this.u.label(this.s.s(row.frozen ? "profile_frozen" : "profile_reign"), d(40, 19), gold, x, cy, w,
						ProfileUi.LEFT);
				this.u.rule(x, cy + d(34, 14), w);
				cy += d(80, 32);
			}
			else {
				cy += pitch;
			}
			campaignLine(row, x, w, cy);
		}
		return cy + d(60, 24);
	}

	/** One campaign of the Summary: its emblem, name, bar to the next tier and tier. */
	private void campaignLine(final CampaignRow row, final float x, final float w, final float cy) {
		final int tier = row.tier();
		final float icon = d(74, 30);
		this.u.badge(tier, x + d(8, 6), cy - (icon / 2), icon, false);
		final float nameX = x + d(80, 40);
		final float barX = x + d(338, 200);
		final float barW = d(170, 90);
		final boolean played = row.view != null;
		this.u.label(campaignName(row), d(38, 20), played ? this.u.text() : this.u.text2(), nameX, cy, barX - nameX - 8,
				ProfileUi.LEFT);
		final float barH = d(28, 14);
		this.u.bar(barX, cy - (barH / 2), barW, barH, played ? ProfileUi.tierProgress(row.view.rating, tier) : 0);
		final float tierX = barX + barW + d(12, 2);
		this.u.fitLabel(this.u.tierName(tier), d(36, 19), played ? this.u.gold() : this.u.text2(), tierX, cy,
				(x + w) - tierX, ProfileUi.RIGHT);
		final String tip = played ? this.s.glue("HIGHEST_RANK_LABEL") + ": " + this.u.tierName(tier) + "\n"
				+ fmt("profile_tip_rating", ProfileUi.rating(row.view.rating)) : null;
		if ((this.u.hit("camp" + row.key, x, cy - d(46, 17), w, d(92, 34), tip) & Gui.CLICK) != 0) {
			this.s.playClick();
			chooseCampaign(row.key);
			this.tab = TAB_MASTERY;
		}
	}

	// ---------------------------------------------------------------- Campaign Mastery

	private void mastery(final float top) {
		final LauncherBoard b = this.s.board;
		final float fullH = pageH();
		final List<CampaignRow> rows = campaignRows();
		final CampaignRow chosen = chosenCampaign(rows);
		final float listW = d(692, 363);
		final float gap = d(36, 23);
		panel(0, top, listW, fullH - top);
		final float pitch = d(140, 53.3f);
		final float inner = listW - (2 * b.pageInset);
		// The list's height is that of its rows.
		float height = d(45, 23);
		Boolean frozenSeen = null;
		for (final CampaignRow row : rows) {
			if ((frozenSeen == null) || (frozenSeen != row.frozen)) {
				if (frozenSeen != null) {
					height += pitch;
				}
				frozenSeen = row.frozen;
				height += d(80, 41);
			}
			else {
				height += pitch;
			}
		}
		scrollBegin("pmasterylist", 0, top, listW, fullH - top, 0, height + d(70, 30));
		float cy = d(45, 23);
		Boolean frozen = null;
		for (final CampaignRow row : rows) {
			if ((frozen == null) || (frozen != row.frozen)) {
				if (frozen != null) {
					cy += pitch;
				}
				frozen = row.frozen;
				this.u.label(this.s.s(row.frozen ? "profile_frozen" : "profile_reign"), d(40, 19), this.u.gold(), d(4, 4),
						cy, inner, ProfileUi.LEFT);
				cy += d(80, 41);
			}
			else {
				cy += pitch;
			}
			masteryListRow(row, row == chosen, inner, cy);
		}
		scrollEnd();
		final float rightX = listW + gap;
		final float rightW = b.contentW - rightX;
		panel(rightX, top, rightW, fullH - top);
		if (chosen != null) {
			final CampaignCatalog.Entry entry = chosen.entry;
			final boolean reforged = this.s.campaigns.reforgedMaps(entry, this.s.profiles.campaignMaps(this.data.name));
			final List<CampaignMission> missions = ProfileData.playable(entry, reforged);
			final float detailH = d(652, 187) + (missions.size() * d(96, 45.3f)) + d(30, 10);
			scrollBegin("pmasterydetail", rightX, top, rightW, fullH - top, 0, detailH);
			campaignDetail(chosen, rightW - (2 * b.pageInset), missions, reforged);
			scrollEnd();
		}
	}

	private void masteryListRow(final CampaignRow row, final boolean chosen, final float w, final float cy) {
		final float h = d(90, 43);
		if (chosen) {
			this.u.goldBorder(0, cy - (h / 2), w, h);
		}
		final int tier = row.tier();
		final float icon = d(85, 30);
		this.u.badge(tier, d(10, 6), cy - (icon / 2), icon, false);
		final float nameX = d(97, 40);
		final boolean played = row.view != null;
		final float tierW = d(220, 110);
		this.u.label(campaignName(row), d(40, 20), played ? this.u.text() : this.u.text2(), nameX, cy,
				w - nameX - tierW - d(30, 10), ProfileUi.LEFT);
		this.u.fitLabel(this.u.tierName(tier), d(36, 19), played ? this.u.gold() : this.u.text2(), w - tierW - d(16, 8),
				cy, tierW, ProfileUi.RIGHT);
		if ((this.u.hit("mrow" + row.key, 0, cy - (h / 2), w, h, null) & Gui.CLICK) != 0) {
			this.s.playClick();
			chooseCampaign(row.key);
		}
	}

	/** The chosen campaign: emblem, tier, rating and bar, then a table of its missions. */
	private void campaignDetail(final CampaignRow row, final float w, final List<CampaignMission> missions,
			final boolean reforged) {
		final int text = this.u.text();
		final int text2 = this.u.text2();
		final int gold = this.u.gold();
		final int tier = row.tier();
		final boolean played = row.view != null;
		final float badge = d(238, 100);
		this.u.badge(tier, d(35, 14), d(228, 57) - (badge / 2), badge, false);
		this.u.tipArea(d(35, 14), d(228, 57) - (badge / 2), badge, badge,
				this.s.glue("HIGHEST_RANK_LABEL") + ": " + this.u.tierName(tier));
		final float textX = d(322, 139);
		final String header = row.entry.getData().getHeader();
		this.u.label(GlueText.plain(this.s.glue(header, header)), d(52, 24), text, textX, d(55, 21), w - textX,
				ProfileUi.LEFT);
		this.u.label(this.u.tierName(tier), d(62, 30), gold, textX, d(134, 59), w - textX, ProfileUi.LEFT);
		final CampaignCatalog.Entry entry = row.entry;
		this.u.tipLabel(played ? ProfileUi.rating(row.view.rating) : "–", d(40, 20), text, textX, d(209, 99),
				d(110, 60), ProfileUi.LEFT,
				fmt(LauncherText.counted("profile_tip_points", missions.size()),
						ProfileUi.rating(played ? row.view.rating : 0), missions.size()));
		final float barX = d(434, 207);
		final float barW = d(555, 300);
		final float barH = d(38, 17);
		this.u.bar(barX, d(209, 99) - (barH / 2), barW, barH, played ? ProfileUi.tierProgress(row.view.rating, tier) : 0);
		if (tier < (CampaignMastery.TIERS - 1)) {
			final float next = d(60, 37);
			this.u.badge(tier + 1, barX + barW + d(30, 16), d(209, 99) - (next / 2), next, true);
			this.u.tipArea(barX + barW + d(30, 16), d(209, 99) - (next / 2), next, next, this.u.nextTierTip(tier));
		}
		if (this.s.board.tablet) {
			this.u.sectionHeader(this.s.s("profile_missions"), 16, 457, w - 32, 61, 42);
		}
		final float headY = d(563, 149);
		final float size = d(32, 18);
		this.u.label(this.s.s("profile_mission"), size, text2, d(23, 10), headY, d(500, 200), ProfileUi.LEFT);
		final float[] columns = { d(710, 431), d(869, 511), d(1028, 591) };
		final String[] difficulties = { "EASY", "NORMAL", "HARD" };
		final float columnW = d(150, 76);
		for (int i = 0; i < columns.length; i++) {
			this.u.label(this.s.glue(difficulties[i]), size, text2, columns[i] - (columnW / 2), headY, columnW,
					ProfileUi.CENTRE);
		}
		final float scoreRight = d(1259, 704);
		this.u.label(this.s.glue("SCORE"), size, text2, scoreRight - d(150, 76), headY, d(150, 76), ProfileUi.RIGHT);
		final float rowH = d(78, 38);
		final float pitch = d(96, 45.3f);
		float cy = d(652, 187);
		final List<CampaignMission> all = entry.getMissions(reforged);
		for (final CampaignMission mission : missions) {
			final ProfileData.MissionRow state = this.data.mission(entry, all.indexOf(mission), reforged);
			this.u.rowBack(d(16, 6), cy - (rowH / 2), w - (2 * d(16, 6)), rowH, false);
			final boolean won = (state != null) && state.state.won();
			final String name = GlueText.plain(this.s.glue(mission.getMissionName(), mission.getMissionName()));
			this.u.label(name, d(36, 19), won ? text : text2, d(32, 12), cy,
					columns[0] - (columnW / 2) - d(32, 12) - 8, ProfileUi.LEFT);
			for (int difficulty = 0; difficulty < columns.length; difficulty++) {
				final boolean at = won && state.state.wonAt(difficulty);
				final long percent = at ? Math.round(state.state.best[difficulty] * 100) : 0;
				this.u.label(at ? percent + " %" : "-", d(34, 18), !at ? text2 : percent >= 100 ? ProfileUi.GREEN : text,
						columns[difficulty] - (columnW / 2), cy, columnW, ProfileUi.CENTRE);
			}
			this.u.label(won ? Long.toString(Math.round(state.state.points)) : "-", d(36, 19), won ? gold : text2,
					scoreRight - d(150, 76), cy, d(150, 76), ProfileUi.RIGHT);
			if (won && state.raised) {
				final float mark = d(30, 14);
				this.u.raisedMark(scoreRight + d(28, 10), cy - (mark / 2), mark);
				this.u.tipArea(scoreRight + d(8, 2), cy - (rowH / 2), d(70, 30), rowH, "+" + state.gain);
			}
			cy += pitch;
		}
	}

	// ---------------------------------------------------------------- Matches

	private static String hhmm(final long time) {
		return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(new Date(time));
	}

	private void matches(final float top) {
		final LauncherBoard b = this.s.board;
		final float fullH = pageH();
		final int text = this.u.text();
		final int text2 = this.u.text2();
		final int gold = this.u.gold();
		final float listW = d(1460, 770);
		final float gap = d(36, 23);
		final float panelH = fullH - top;
		final float inset = b.pageInset;
		final List<ProfileGame> shown = this.data.listed(this.filter);

		panel(0, top, listW, panelH);
		final String[] filters = { this.s.s("profile_filter_all"), this.s.s("profile_mode_melee"),
			this.s.s("profile_mode_lan"), this.s.s("profile_mode_custom"), this.s.s("profile_mode_campaign") };
		final float headH = d(112, 52);
		this.u.origin(b.contentX, pageTop());
		this.g.dropdown("pfilter", filters, this.filter, b.contentX + inset, pageTop() + top + inset, d(860, 340), headH,
				d(40, 22), true, null, choice -> this.filter = choice);
		this.u.label(Integer.toString(shown.size()), d(44, 22), text2, listW - inset - d(240, 100) - d(8, 4),
				top + inset + (headH / 2), d(240, 100), ProfileUi.RIGHT);

		final float listTop = headH + d(24, 10);
		final float rowH = d(100, 44);
		final float pitch = d(112, 49);
		final int shownCount = Math.min(LISTED, shown.size());
		final float contentH = (Math.max(1, shownCount) * pitch) + d(20, 8);
		scrollBegin("pmatches", 0, top, listW, panelH, listTop, contentH);
		final float inner = listW - (2 * inset);
		final String[] races = this.u.races();
		float cy = rowH / 2;
		if (shownCount == 0) {
			this.u.label("–", d(44, 22), text2, d(24, 10), cy, inner, ProfileUi.LEFT);
		}
		for (int i = 0; i < shownCount; i++) {
			final ProfileGame game = shown.get(i);
			// The newest game, the first row, has the gold frame.
			this.u.rowBack(0, cy - (rowH / 2), inner, rowH, i == 0);
			final float mark = d(68, 32);
			this.u.resultMark(game.result, d(20, 8), cy - (mark / 2), mark);
			final float raceIcon = d(64, 30);
			if ((game.race >= 0) && (game.race < CustomGame.RACES.length)) {
				this.u.raceMark(game.race, d(112, 50), cy - (raceIcon / 2), raceIcon);
				this.u.tipArea(d(112, 50), cy - (raceIcon / 2), raceIcon, raceIcon, races[game.race]);
			}
			final float nameX = d(204, 88);
			final float modeX = d(660, 250);
			this.u.fitLabel(matchName(game), d(40, 20), text, nameX, cy, modeX - nameX - d(12, 4), ProfileUi.LEFT);
			this.u.fitLabel(modeName(game), d(36, 19), text2, modeX, cy, d(200, 90), ProfileUi.LEFT);
			final float dateX = d(880, 352);
			this.u.label(game.time > 0 ? hhmm(game.time) : "–", d(34, 18), text2, dateX, cy, d(330, 190),
					ProfileUi.LEFT);
			final float xpW = d(180, 86);
			this.u.label(xpText(game), d(36, 19), game.xp > 0 ? gold : text2, inner - xpW - d(20, 8), cy, xpW,
					ProfileUi.RIGHT);
			if ((this.u.hit("mrowg" + i, 0, cy - (rowH / 2), inner, rowH, xpTip(game)) & Gui.CLICK) != 0) {
				this.s.playClick();
				openMatchCard(game);
			}
			cy += pitch;
		}
		scrollEnd();

		// The statistics by kind of game, which also pick the filter, and by race for the games the filter shows.
		final float rightX = listW + gap;
		final float rightW = b.contentW - rightX;
		panel(rightX, top, rightW, panelH);
		final float w = rightW - (2 * inset);
		final float statH = d(84, 38);
		final float statPitch = d(100, 44);
		final float headY = d(124, 52);
		final float statsHeight = headY + d(80, 36) + (9 * statPitch) + d(30, 12) + d(20, 8);
		scrollBegin("pmatchstats", rightX, top, rightW, panelH, 0, statsHeight);
		this.u.sectionHeader(this.s.s("profile_statistics"), 0, d(8, 2), w, d(70, 32), d(44, 20));
		final float colW = d(84, 50);
		final float size = d(32, 17);
		final String[] titles = { this.s.s("profile_games"), this.s.s("profile_wins"), this.s.s("profile_win_percent") };
		final float pctW = colW * 1.5f;
		final float[] ends = { w - pctW - colW, w - pctW, w };
		final float[] widths = { colW, colW, pctW };
		for (int c = 0; c < titles.length; c++) {
			// The heading may reach over the empty room to its left, so that it is never cut.
			this.u.fitLabel(titles[c], size, text2, ends[c] - (widths[c] * 1.5f), headY, widths[c] * 1.5f, ProfileUi.RIGHT);
		}
		final String[] modes = { this.s.s("profile_mode_melee_ai"), this.s.s("profile_mode_lan"),
			this.s.s("profile_mode_custom"), this.s.s("profile_mode_campaign") };
		final int[] kinds = { ProfileLogic.MELEE, ProfileLogic.LAN, ProfileLogic.CUSTOM, ProfileLogic.CAMPAIGN };
		float sy = headY + d(80, 36);
		for (int i = 0; i < modes.length; i++) {
			final int[] count = this.data.counted(null, kinds[i]);
			if (this.filter == kinds[i]) {
				this.u.goldBorder(0, sy - (statH / 2), w, statH);
			}
			this.u.fitLabel(modes[i], d(38, 20), text, d(14, 6), sy, w - (3.5f * colW) - d(24, 8), ProfileUi.LEFT);
			statRow(count, w, colW, sy, d(38, 20), text, gold);
			final String tip = count[2] > 0 ? this.s.s("profile_match_tie") + ": " + count[2] : null;
			if ((this.u.hit("mkind" + i, 0, sy - (statH / 2), w, statH, tip) & Gui.CLICK) != 0) {
				this.s.playClick();
				this.filter = this.filter == kinds[i] ? ProfileLogic.ALL : kinds[i];
			}
			sy += statPitch;
		}
		this.u.rule(0, (sy - (statPitch / 2)) + d(10, 4), w);
		sy += d(30, 12);
		final int[] order = { 1, 2, 3, 4, 0 };
		final float icon = d(60, 28);
		for (final int race : order) {
			final int[] count = this.data.counted(race, this.filter);
			this.u.raceMark(race, d(14, 6), sy - (icon / 2), icon);
			final float raceNameX = d(100, 44);
			this.u.fitLabel(races[race], d(38, 20), text, raceNameX, sy, w - (3.5f * colW) - raceNameX - d(8, 4),
					ProfileUi.LEFT);
			statRow(count, w, colW, sy, d(38, 20), text, gold);
			if (count[2] > 0) {
				this.u.tipArea(0, sy - (statPitch / 2), w, statPitch, this.s.s("profile_match_tie") + ": " + count[2]);
			}
			sy += statPitch;
		}
		scrollEnd();
	}

	/** Games, wins and the share of wins of a row of the statistics, in three columns ending at {@code w}. */
	private void statRow(final int[] count, final float w, final float colW, final float cy, final float size,
			final int text, final int gold) {
		final float pctW = colW * 1.5f;
		this.u.label(Integer.toString(count[0]), size, text, w - pctW - (2 * colW), cy, colW, ProfileUi.RIGHT);
		this.u.label(Integer.toString(count[1]), size, gold, w - pctW - colW, cy, colW, ProfileUi.RIGHT);
		final int decided = count[0] - count[2];
		this.u.label(decided > 0 ? Math.round((count[1] * 100f) / decided) + " %" : "–", size, text, w - pctW, cy,
				pctW, ProfileUi.RIGHT);
	}

	private String modeName(final ProfileGame game) {
		if (game.campaign()) {
			return this.s.s("profile_mode_campaign");
		}
		if (ProfileGame.SOURCE_LAN.equals(game.source)) {
			return this.s.s("profile_mode_lan");
		}
		return this.s.s(ProfileGame.KIND_CUSTOM.equals(game.kind) ? "profile_mode_custom" : "profile_mode_melee");
	}

	/** The name a game is listed under: the mission of a campaign game, else the map's name, else its file. */
	private String matchName(final ProfileGame game) {
		if (game.campaign()) {
			final CampaignMission mission = game.customCampaign
					? ProfileLogic.customMissionOf(this.s.campaigns, game.mapKey)
					: ProfileLogic.missionOf(this.s.campaigns == null ? null : this.s.campaigns.catalog, game.mapKey);
			if (mission != null) {
				return GlueText.plain(this.s.glue(mission.getMissionName(), mission.getMissionName()));
			}
		}
		if (!game.mapName.isEmpty()) {
			return GlueText.plain(game.mapName);
		}
		if (game.campaign() || game.mapKey.isEmpty()) {
			return "–";
		}
		String file = game.mapKey.replace('\\', '/');
		file = file.substring(file.lastIndexOf('/') + 1);
		final int dot = file.lastIndexOf('.');
		return dot > 0 ? file.substring(0, dot) : file;
	}

	private String xpText(final ProfileGame game) {
		if (game.xp < 0) {
			return "–";
		}
		return game.xp > 0 ? fmt("profile_xp_gain", (int) game.xp) : "0 XP";
	}

	/** Why a game gave no experience, as far as the log tells; null when it gave some or the reason is not told. */
	private String noXpReason(final ProfileGame game) {
		switch (ProfileLogic.noXpReason(game)) {
		case ProfileLogic.NO_XP_CHEAT:
			return this.s.s("profile_tip_xp_cheat");
		case ProfileLogic.NO_XP_SHORT:
			return this.s.s("profile_tip_xp_short");
		case ProfileLogic.NO_XP_AWAY:
			return this.s.s("profile_tip_xp_away");
		default:
			return null;
		}
	}

	/** A factor with up to two decimals. */
	private static String factor(final double value) {
		return ProfileUi.number(Math.round(value * 100) / 100.0);
	}

	private String resultName(final ProfileGame game) {
		switch (game.result) {
		case "victory":
			return GlueText.plain(this.s.glue("VICTORY"));
		case "defeat":
			return GlueText.plain(this.s.glue("DEFEAT"));
		case "tie":
			return this.s.s("profile_match_tie");
		case "quit":
			return GlueText.plain(this.s.glue("KEY_QUIT"));
		default:
			return "–";
		}
	}

	/** The tip of a game's experience: how it was made of the factors, or why it is none. */
	private String xpTip(final ProfileGame game) {
		if (game.xp == 0) {
			return noXpReason(game);
		}
		if ((game.xp < 0) || game.legacy) {
			return null;
		}
		final StringBuilder tip = new StringBuilder(xpText(game));
		if (game.campaign()) {
			final double[] parts = AccountXp.campaignBreakdown(
					CampaignMastery.factor(CampaignMastery.difficultyOf(game.difficulty)), game.xp);
			if (parts == null) {
				return null;
			}
			tip.append('\n').append(fmt("profile_xp_mission", ProfileUi.number(parts[0])));
			tip.append('\n').append(fmt("profile_xp_difficulty", ProfileUi.number(parts[1])));
			tip.append('\n').append(fmt("profile_xp_performance", factor(parts[2])));
			return tip.toString();
		}
		if (game.seconds < 0) {
			return null;
		}
		final double[] parts = AccountXp.matchBreakdown(game.result, game.seconds / 60.0, game.opponents,
				ProfileGame.KIND_CUSTOM.equals(game.kind), game.xp);
		if (parts == null) {
			return null;
		}
		tip.append('\n').append(fmt("profile_xp_result", resultName(game), ProfileUi.number(parts[0])));
		tip.append('\n').append(fmt("profile_xp_length", factor(parts[1])));
		tip.append('\n').append(fmt("profile_xp_opponents", factor(parts[2])));
		if (parts[3] != 1.0) {
			tip.append('\n').append(fmt("profile_xp_custom", factor(parts[3])));
		}
		if (parts[4] != 1.0) {
			tip.append('\n').append(fmt("profile_xp_daily", factor(parts[4])));
		}
		return tip.toString();
	}

	private void openMatchCard(final ProfileGame game) {
		this.matchCard = game;
		this.achievementCard = null;
		if ((this.replays == null) && !this.readingReplays) {
			// The replays are read when a card needs them: a game since may have written one.
			this.readingReplays = true;
			this.s.catalog.replays(found -> {
				this.readingReplays = false;
				this.replays = found == null ? new ArrayList<>() : found;
			});
		}
	}

	// ---------------------------------------------------------------- the cards

	private void drawMatchCard() {
		final LauncherBoard b = this.s.board;
		final ProfileGame game = this.matchCard;
		final float w = Math.min(b.width - 60, d(1900, 1180));
		final float h = Math.min(b.height - 60, game.heroesKilled >= 0 ? d(1580, 690) : d(1260, 660));
		final float x = (b.width - w) / 2;
		final float y = (b.height - h) / 2;
		final int text = this.u.text();
		final int text2 = this.u.text2();
		final int gold = this.u.gold();
		this.g.dialog(x, y, w, h);
		final float inset = d(64, 30);
		final float inner = w - (2 * inset);
		this.u.origin(x, y);
		final float mark = d(130, 64);
		this.u.resultMark(game.result, inset, inset, mark);
		final float headX = inset + mark + d(34, 16);
		this.u.label(resultName(game), d(80, 38), gold, headX, inset + d(36, 18), inner - mark - d(300, 160),
				ProfileUi.LEFT);
		final StringBuilder facts = new StringBuilder(matchName(game)).append(" · ").append(modeName(game));
		if (game.time > 0) {
			facts.append(" · ").append(hhmm(game.time));
		}
		this.u.fitLabel(facts.toString(), d(38, 19), text2, headX, inset + d(100, 48), w - headX - inset, ProfileUi.LEFT);
		if (game.seconds >= 0) {
			this.u.label(CampaignChoice.elapsed(game.seconds), d(64, 32), text, w - inset - d(300, 150),
					inset + d(36, 18), d(300, 150), ProfileUi.RIGHT);
		}

		final float bodyY = inset + mark + d(30, 12);
		final float buttonY = h - inset - actionH(b.buttonH);
		final float bodyH = buttonY - bodyY - d(24, 10);
		final float rowSize = d(44, 22);
		final float pitch = d(84, 40);
		final float headH = d(70, 32);
		final boolean hasDoing = game.heroesKilled >= 0;
		// The body's height: what it will hold, worked out the way it is drawn below.
		float total = 0;
		if (!game.others.isEmpty()) {
			total += headH + (pitch / 2) + d(6, 2) + (pitch * (1 + game.others.size())) + (pitch / 2) - d(6, 2);
		}
		if (game.totalScore >= 0) {
			total += headH + (pitch / 2) + d(6, 2) + (hasDoing ? pitch * 0.7f + (pitch * 0.82f * 5) : pitch * 0.82f * 4);
		}
		else if (game.xp >= 0) {
			total += pitch;
		}
		final float offset = this.g.beginList("pmatchcard", x + inset, y + bodyY, inner, bodyH, total + d(10, 4));
		this.u.origin(x + inset, (y + bodyY) - offset);
		float row = 0;
		final String[] races = this.u.races();
		if (!game.others.isEmpty()) {
			this.u.sectionHeader(GlueText.plain(this.s.glue("PLAYERS")), 0, row, inner, headH, d(44, 20));
			row += headH + (pitch / 2) + d(6, 2);
			final float icon = d(64, 30);
			final float raceX = inner * 0.62f;
			playerRow(game.race, this.data.name, races, row, icon, rowSize, inner, raceX, text, text2, game.color, pitch);
			if (game.team >= 0) {
				this.u.label(fmt("profile_team", game.team + 1), rowSize * 0.85f, text2, inner - d(260, 120), row,
						d(260, 120), ProfileUi.RIGHT);
			}
			row += pitch;
			for (final GameResult.Opponent other : game.others) {
				final String name = GameResult.Opponent.HUMAN.equals(other.controller) ? this.s.glue("PLAYER")
						: this.s.glue("easy".equals(GameResult.Opponent.difficultyName(other.difficulty)) ? "COMPUTER_NEWBIE"
								: "insane".equals(other.difficulty) ? "COMPUTER_INSANE" : "COMPUTER_NORMAL");
				playerRow(other.race, name, races, row, icon, rowSize, inner, raceX, text, text2, other.color, pitch);
				this.u.label(fmt("profile_team", other.team + 1), rowSize * 0.85f, text2, inner - d(260, 120), row,
						d(260, 120), ProfileUi.RIGHT);
				row += pitch;
			}
			row += (pitch / 2) - d(6, 2);
		}
		if (game.totalScore >= 0) {
			this.u.sectionHeader(GlueText.plain(this.s.glue("SCORE")), 0, row, inner, headH, d(44, 20));
			row += headH + (pitch / 2) + d(6, 2);
			final float valueW = d(300, 140);
			final String[] names = { this.s.glue("SCORE_TAB_HEROES"), this.s.glue("SCORE_TAB_UNITS"),
				this.s.s("profile_match_resources"), this.s.s("profile_match_total") };
			final int[] values = { game.heroScore, game.unitScore, game.resourceScore, game.totalScore };
			// Killed / Razed and Built / Trained of each row, where the log has them (older games do not).
			final int[][] doing = { { game.heroesKilled, -1 }, { game.unitsKilled, game.unitsTrained },
				{ game.structuresRazed, game.structuresBuilt } };
			final float colW = d(300, 130);
			final float killedX = (inner * 0.62f) + d(40, 10);
			final float builtX = killedX + colW + d(10, 4);
			if (hasDoing) {
				final float small = rowSize * 0.72f;
				this.u.label(this.s.glue("SCORE"), small, text2, (inner * 0.62f) - valueW, row, valueW, ProfileUi.RIGHT);
				this.u.fitLabel(this.s.s("profile_match_killed_razed"), small, text2, killedX, row, colW, ProfileUi.CENTRE);
				this.u.fitLabel(this.s.s("profile_match_built_trained"), small, text2, builtX, row, colW, ProfileUi.CENTRE);
				row += pitch * 0.7f;
			}
			final int rows = hasDoing ? 5 : names.length;
			for (int r = 0; r < rows; r++) {
				// With the doing columns the rows are Heroes, Units, Structures, Resources, Total.
				final int i = !hasDoing ? r : r <= 1 ? r : r == 2 ? -1 : r - 1;
				if ((i >= 0) && (values[i] < 0)) {
					continue;
				}
				if (i < 0) {
					this.u.label(this.s.s("profile_match_structures"), rowSize, gold, d(14, 6), row, inner * 0.5f,
							ProfileUi.LEFT);
					doingCells(doing[2], rowSize, text, killedX, builtX, colW, row);
					row += pitch * 0.82f;
					continue;
				}
				this.u.label(GlueText.plain(names[i]), rowSize, gold, d(14, 6), row, inner * 0.5f, ProfileUi.LEFT);
				this.u.label(LauncherNumbers.whole(values[i]), rowSize, text, (inner * 0.62f) - valueW, row, valueW,
						ProfileUi.RIGHT);
				if (hasDoing && (i <= 1)) {
					doingCells(doing[i], rowSize, text, killedX, builtX, colW, row);
				}
				if ((i == (names.length - 1)) && (game.xp >= 0)) {
					this.u.tipLabel(xpText(game), rowSize, game.xp > 0 ? gold : text2, inner - d(260, 120), row,
							d(260, 120), ProfileUi.RIGHT, xpTip(game));
				}
				row += pitch * 0.82f;
			}
		}
		else if (game.xp >= 0) {
			this.u.tipLabel(xpText(game), rowSize, game.xp > 0 ? gold : text2, 0, row + (pitch / 2), inner,
					ProfileUi.RIGHT, xpTip(game));
		}
		this.g.endList();

		this.u.origin(x, y);
		final float buttonW = d(520, 300);
		if ((this.cardReplayOf != game) || (this.cardReplayIn != this.replays)) {
			this.cardReplayOf = game;
			this.cardReplayIn = this.replays;
			this.cardReplay = ProfileLogic.replayOf(game, this.replays);
		}
		final GameCatalog.ReplayEntry entry = this.cardReplay;
		final boolean playable = (entry != null) && (entry.playable() || entry.canTryAnyway());
		if (action("mcardReplay", GlueText.plain(this.s.glue("KEY_VIEW_REPLAY")), x + inset, y + buttonY, buttonW,
				b.buttonH, playable ? Gui.TONE_NORMAL : Gui.TONE_OFF)) {
			this.s.playClick();
			this.matchCard = null;
			this.s.playReplay(entry);
		}
		if (action("mcardOk", this.s.s("game_ok"), (x + w) - inset - d(400, 240), y + buttonY, d(400, 240),
				b.buttonH, Gui.TONE_NORMAL)) {
			this.s.playClick();
			this.matchCard = null;
		}
	}

	private void doingCells(final int[] cells, final float size, final int text,
			final float killedX, final float builtX, final float colW, final float y) {
		if (cells[0] >= 0) {
			this.u.label(LauncherNumbers.whole(cells[0]), size, text, killedX, y, colW, ProfileUi.CENTRE);
		}
		if (cells[1] >= 0) {
			this.u.label(LauncherNumbers.whole(cells[1]), size, text, builtX, y, colW, ProfileUi.CENTRE);
		}
	}

	/** One player of the card: the race's picture, the name and the race. */
	private void playerRow(final int race, final String name, final String[] races, final float y, final float icon,
			final float size, final float inner, final float raceX, final int text, final int text2, final int color,
			final float pitch) {
		if ((color >= 0) && (color < CustomGame.PLAYER_COLORS.length)) {
			this.g.fill(this.u.ox, (this.u.oy + y) - (pitch * 0.4f), d(10, 5), pitch * 0.8f,
					CustomGame.PLAYER_COLORS[color] | 0xFF000000);
		}
		if ((race >= 0) && (race < CustomGame.RACES.length)) {
			this.u.raceMark(race, d(14, 6), y - (icon / 2), icon);
			this.u.label(races[race], size, text2, raceX, y, inner - raceX, ProfileUi.LEFT);
		}
		this.u.fitLabel(GlueText.plain(name), size, text, d(14, 6) + icon + d(24, 10), y, raceX - icon - d(48, 20),
				ProfileUi.LEFT, Gui.NAME_LEAST);
	}

	// ---------------------------------------------------------------- Achievements

	private String categoryName(final int category) {
		if (category == ProfileLogic.CAT_CAMPAIGN) {
			return this.s.s("profile_mode_campaign");
		}
		if (category == ProfileLogic.CAT_CHAPTERS) {
			return this.s.s("profile_ach_chapters");
		}
		if (category == ProfileLogic.CAT_MULTIPLAYER) {
			return this.s.s("profile_ach_multiplayer");
		}
		return this.u.races()[ProfileLogic.RACE_SERIES[category - 2]];
	}

	private String categoryFile(final int category) {
		return ProfileLogic.categoryFile(category, this.s.art.reforged, this.s.art::has);
	}

	private String achievementFile(final ProfileData of, final AchievementDefs.Def def) {
		return ProfileLogic.achievementFile(of, def, this.s.art.reforged, this.s.art::has);
	}

	private void achievements(final float top) {
		final LauncherBoard b = this.s.board;
		final float panelH = pageH() - top;
		final float inset = b.pageInset;
		final float gap = d(36, 23);
		final float listW = d(640, 330);
		if (this.data.achievements == null) {
			panel(0, top, b.contentW, panelH);
			this.u.fitLabel(this.s.s("profile_ach_none"), d(44, 22), this.u.text2(), inset + d(10, 4), top + inset + d(40, 20),
					b.contentW - (2 * inset), ProfileUi.LEFT);
			return;
		}
		final int text = this.u.text();
		final int gold = this.u.gold();
		// What is new is taken now; the category shown is marked as looked at once it is up.
		final Set<Integer> fresh = new TreeSet<>(this.data.progress.unseen);
		if (this.category < 0) {
			this.category = this.s.preferences.getInt(KEY_CATEGORY, ProfileLogic.CAT_CAMPAIGN);
			for (int c = 0; c < ProfileLogic.CATEGORIES; c++) {
				if (ProfileLogic.hasFresh(ProfileLogic.inCategory(this.data, c), fresh)) {
					this.category = c;
					break;
				}
			}
			this.category = Math.max(0, Math.min(ProfileLogic.CATEGORIES - 1, this.category));
			this.seenFresh = fresh;
		}
		final Set<Integer> news = this.seenFresh != null ? this.seenFresh : fresh;

		panel(0, top, listW, panelH);
		final float inner = listW - (2 * inset);
		final float rowH = d(112, 48);
		final float pitch = d(122, 52);
		final float icon = d(92, 40);
		scrollBegin("pachlist", 0, top, listW, panelH, 0, (ProfileLogic.CATEGORIES * pitch) + d(10, 4));
		float cy = pitch / 2;
		for (int c = 0; c < ProfileLogic.CATEGORIES; c++) {
			final List<AchievementDefs.Def> entries = ProfileLogic.inCategory(this.data, c);
			if (c == this.category) {
				this.u.goldBorder(0, cy - (rowH / 2), inner, rowH);
			}
			this.u.iconTile(categoryFile(c), d(12, 6), cy - (icon / 2), icon, false, false);
			if ((c != this.category) && ProfileLogic.hasFresh(entries, news)) {
				final float pad = d(8, 4);
				this.u.ring(this.u.ox + d(12, 6) - pad, this.u.oy + cy - (icon / 2) - pad, icon + (2 * pad), icon + (2 * pad));
			}
			final float nameX = d(124, 56);
			final float countW = d(150, 70);
			this.u.fitLabel(categoryName(c), d(40, 20), text, nameX, cy, inner - nameX - countW - d(12, 4), ProfileUi.LEFT);
			this.u.label(ProfileLogic.reached(this.data, entries) + " / " + entries.size(), d(36, 19), gold,
					inner - countW - d(12, 4), cy, countW, ProfileUi.RIGHT);
			if ((this.u.hit("acat" + c, 0, cy - (rowH / 2), inner, rowH, null) & Gui.CLICK) != 0) {
				this.s.playClick();
				this.category = c;
				this.s.preferences.edit().putInt(KEY_CATEGORY, c).apply();
			}
			cy += pitch;
		}
		scrollEnd();

		final float rightX = listW + gap;
		final float rightW = b.contentW - rightX;
		panel(rightX, top, rightW, panelH);
		final float w = rightW - (2 * inset);
		final List<AchievementDefs.Def> entries = ProfileLogic.inCategory(this.data, this.category);
		final int columns = 5;
		final float pitchX = w / columns;
		final float size = Math.min(pitchX * 0.74f, d(200, 104));
		final float rowPitch = size + d(150, 72);
		final int rowCount = (entries.size() + columns - 1) / columns;
		final float bodyH = d(150, 70) + (size / 2) + (Math.max(0, rowCount - 1) * rowPitch) + rowPitch;
		scrollBegin("pachbody", rightX, top, rightW, panelH, 0, bodyH);
		this.u.label(categoryName(this.category), d(64, 30), gold, d(14, 6), d(50, 24), w * 0.7f, ProfileUi.LEFT);
		this.u.label(ProfileLogic.reached(this.data, entries) + " / " + entries.size(), d(46, 24), this.u.text2(),
				w - d(300, 130), d(50, 24), d(300, 130), ProfileUi.RIGHT);
		final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
		float y = d(150, 70) + (size / 2);
		for (int i = 0; i < entries.size(); i++) {
			final AchievementDefs.Def def = entries.get(i);
			final int column = i % columns;
			if ((column == 0) && (i > 0)) {
				y += rowPitch;
			}
			final float x = (column * pitchX) + ((pitchX - size) / 2);
			final boolean open = this.data.progress.isUnlocked(def.id);
			this.u.iconTile(achievementFile(this.data, def), x, y - (size / 2), size, !open, true);
			if (news.contains(def.id)) {
				final float pad = size * 0.06f;
				this.u.ring((this.u.ox + x) - pad, (this.u.oy + y) - (size / 2) - pad, size + (2 * pad), size + (2 * pad));
			}
			placeChip(def, x, y - (size / 2), size, open);
			final float underY = y + (size / 2) + d(52, 28);
			final double[] counter = this.data.progress.achievementCounter(def.id);
			if (open) {
				final long time = this.data.progress.unlockTime(def.id);
				if (time > 0) {
					this.u.label(dateFormat.format(new Date(time)), d(30, 15), this.u.text2(), x - ((pitchX - size) / 2),
							underY, pitchX, ProfileUi.CENTRE);
				}
			}
			else if ((counter[1] > 0) && (counter[0] > 0)) {
				final float barW = pitchX * 0.78f;
				final float barH = d(26, 11);
				this.u.bar(x + ((size - barW) / 2), underY - (barH / 2) - d(8, 2), barW, barH,
						(float) (counter[0] / counter[1]));
				this.u.label(ProfileUi.number(counter[0]) + " / " + ProfileUi.number(counter[1]), d(30, 15), text,
						x - ((pitchX - size) / 2), underY + d(28, 14), pitchX, ProfileUi.CENTRE);
			}
			if ((this.u.hit("ach" + def.id, x, y - (size / 2), size, size, achievementTip(this.data, def)) & Gui.CLICK) != 0) {
				this.s.playClick();
				this.achievementCard = def;
				this.matchCard = null;
			}
		}
		scrollEnd();
		markSeen(entries);
	}

	/** What was new when the tab opened, which the rings keep showing while the page is up. */
	private Set<Integer> seenFresh;

	/** The achievements of the category shown are looked at: their marks go in the profile's file, the rings stay for now. */
	private void markSeen(final List<AchievementDefs.Def> shown) {
		final List<Integer> ids = new ArrayList<>();
		for (final AchievementDefs.Def def : shown) {
			if (this.data.progress.unseen.contains(def.id)) {
				ids.add(def.id);
			}
		}
		if (ids.isEmpty()) {
			return;
		}
		this.data.progress.markSeen(ids);
		this.s.profiles.setUnseen(this.data.name, this.data.progress.unseen.size());
		this.s.disk.run(this.s.profiles.progressWriter(this.data.name, this.data.progress));
	}

	/** Where on a tile its chip sits and how far the chip reaches above and below that line: {edgeY, half height}. */
	private float[] chipReach() {
		final FrameGeometry frame = this.s.art.reforged ? this.s.art.geometry(SkinArt.PORTRAIT_FRAME)
				: FrameGeometry.WHOLE;
		return new float[] { frame == FrameGeometry.WHOLE ? 0.95f : frame.bottomEdgeY(), d(34, 16) * 0.85f };
	}

	private void placeChip(final AchievementDefs.Def def, final float x, final float top, final float size,
			final boolean open) {
		final String mark = chipText(def);
		if (mark == null) {
			return;
		}
		final float chipSize = d(34, 16);
		final float chipW = (mark.length() * chipSize * 0.62f) + (chipSize * 1.5f);
		final FrameGeometry frame = this.s.art.reforged ? this.s.art.geometry(SkinArt.PORTRAIT_FRAME)
				: FrameGeometry.WHOLE;
		final float edgeX = frame == FrameGeometry.WHOLE ? 0.5f : frame.centreX();
		final float edgeY = chipReach()[0];
		// Centred on the frame's lower border, over it, wherever the skin's frame art puts that border.
		this.u.chip(mark, chipSize, open, x + (size * edgeX) - (chipW / 2), top + (size * edgeY) - (chipSize * 0.85f),
				chipW, chipSize * 1.7f);
	}

	/** The number on an achievement's corner: the wins a series asks for, or Hard for the campaigns won on Hard. */
	private String chipText(final AchievementDefs.Def def) {
		if (def.requiredWins > 0) {
			return Integer.toString(def.requiredWins);
		}
		if (ProfileLogic.hardOnly(def)) {
			return GlueText.plain(this.s.glue("HARD"));
		}
		return null;
	}

	private String achievementName(final ProfileData of, final AchievementDefs.Def def) {
		return texts(of).name(def);
	}

	private AchievementText texts(final ProfileData of) {
		return new AchievementText(of.achievements, this.s::dataGlue);
	}

	private boolean hasPortrait(final int index) {
		return this.s.art.has(SkinArt.portraitFile(index));
	}

	boolean portraitLocked(final int portrait) {
		return this.portraitLocks.isLocked(portrait);
	}

	/** What a hover over a locked portrait of Choose Portrait shows. */
	String portraitTip(final int portrait) {
		return achievementTip(this.portraitData, this.portraitLocks.lockedBy(portrait));
	}

	/** What a hover shows: the name, what it asks, how far it has come and how the wins are counted. */
	private String achievementTip(final ProfileData of, final AchievementDefs.Def def) {
		return texts(of).tip(def, of.progress);
	}

	/** The card of one achievement: what it asks, how far it has come, and for the campaigns the missions it counts. */
	private void drawAchievementCard() {
		final LauncherBoard b = this.s.board;
		final AchievementDefs.Def def = this.achievementCard;
		final float w = Math.min(b.width - 60, d(1900, 1180));
		final float h = Math.min(b.height - 60, d(1260, 660));
		final float x = (b.width - w) / 2;
		final float y = (b.height - h) / 2;
		final int text = this.u.text();
		final int text2 = this.u.text2();
		final int gold = this.u.gold();
		this.g.dialog(x, y, w, h);
		final float inset = d(64, 30);
		final float inner = w - (2 * inset);
		this.u.origin(x, y);
		final boolean open = this.data.progress.isUnlocked(def.id);
		final float symbol = d(170, 78);
		this.u.iconTile(achievementFile(this.data, def), inset, inset, symbol, !open, true);
		final float headX = inset + symbol + d(34, 16);
		this.u.fitLabel(achievementName(this.data, def), d(70, 34), gold, headX, inset + d(44, 20), w - headX - inset,
				ProfileUi.LEFT, 0.5f);
		final StringBuilder facts = new StringBuilder();
		facts.append(ProfileLogic.hardOnly(def) ? GlueText.plain(this.s.glue("HARD")) : this.s.s("profile_ach_any_difficulty"));
		final long time = open ? this.data.progress.unlockTime(def.id) : 0;
		if (time > 0) {
			facts.append(" · ").append(new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date(time)));
		}
		this.u.label(facts.toString(), d(40, 20), text2, headX, inset + d(118, 56), w - headX - inset, ProfileUi.LEFT);

		final double[] counter = this.data.progress.achievementCounter(def.id);
		final float barY = inset + symbol + d(40, 18);
		final float barH = d(40, 18);
		final float countW = d(260, 120);
		if (counter[1] > 0) {
			this.u.bar(inset, barY - (barH / 2), inner - countW - d(24, 10), barH, (float) Math.min(1, counter[0] / counter[1]));
			this.u.label(ProfileUi.number(counter[0]) + " / " + ProfileUi.number(counter[1]), d(48, 24), text,
					w - inset - countW, barY, countW, ProfileUi.RIGHT);
		}
		final float listY = barY + d(50, 22);
		final float buttonY = h - inset - actionH(b.buttonH);
		final float listH = buttonY - listY - d(24, 10);
		final List<ProfileLogic.MissionLine> lines = ProfileLogic.missionsOf(this.data,
				this.s.campaigns == null ? null : this.s.campaigns.catalog, def, this.s.art.reforged);
		if (!lines.isEmpty()) {
			final int columns = b.tablet && (lines.size() > 16) ? 3 : 2;
			final float colW = (inner - (d(40, 16) * (columns - 1))) / columns;
			final float pitch = d(74, 36);
			final float mark = d(48, 24);
			final float bestW = columns == 3 ? d(56, 36) : d(110, 52);
			final int rowsPerColumn = (lines.size() + columns - 1) / columns;
			final float offset = this.g.beginList("pachcard", x + inset, y + listY, inner, listH,
					(rowsPerColumn * pitch) + d(10, 4));
			this.u.origin(x + inset, (y + listY) - offset);
			for (int i = 0; i < lines.size(); i++) {
				final ProfileLogic.MissionLine line = lines.get(i);
				final int column = i / rowsPerColumn;
				final float lx = column * (colW + d(40, 16));
				final float cy = ((i % rowsPerColumn) + 0.5f) * pitch;
				if (line.reached) {
					this.u.resultMark("victory", lx, cy - (mark / 2), mark);
				}
				else {
					this.u.box(lx, cy - (mark / 2), mark, 4);
				}
				final String mission = line.mission.getMissionName();
				this.u.fitLabel(GlueText.plain(this.s.glue(mission, mission)), columns == 3 ? d(32, 19) : d(38, 19),
						line.reached ? text : text2, lx + mark + d(16, 8), cy, colW - mark - bestW - d(24, 10),
						ProfileUi.LEFT);
				final String[] difficulty = CampaignResult.difficulty(line.best < 0 ? null : CampaignMastery.nameOf(line.best));
				this.u.fitLabel(difficulty == null ? "–" : GlueText.plain(this.s.glue(difficulty[1])),
						columns == 3 ? d(28, 17) : d(34, 17), line.best == CampaignMastery.HARD ? gold : text2,
						(lx + colW) - bestW, cy, bestW, ProfileUi.RIGHT);
			}
			this.g.endList();
		}
		this.u.origin(x, y);
		if (action("acardOk", this.s.s("game_ok"), (x + w) - inset - d(400, 240), y + buttonY, d(400, 240),
				b.buttonH, Gui.TONE_NORMAL)) {
			this.s.playClick();
			this.achievementCard = null;
		}
	}

	// ---------------------------------------------------------------- Icons

	private String iconName(final PlayerIcons.Icon icon) {
		if (icon.race == PlayerIcons.TOURNEY) {
			return this.s.s("profile_icon_tourney");
		}
		return this.u.races()[icon.race];
	}

	/** "Wins Needed: N" as the game words it, without its colour codes. */
	private String winsNeeded(final PlayerIcons.Icon icon) {
		String line;
		try {
			line = String.format(Locale.ROOT, this.s.glue("BNET_ICON_TIP2"), (long) Math.round(icon.winsNeeded()));
		}
		catch (final RuntimeException e) {
			line = this.s.glue("BNET_ICON_TIP2");
		}
		return GlueText.plain(line);
	}

	/** The weighted wins of the series of an icon, or the mastery tier a tournament icon asks for, as the tip says. */
	private String iconTip(final PlayerIcons.Icon icon) {
		final StringBuilder tip = new StringBuilder(iconName(icon));
		if (icon.race == PlayerIcons.TOURNEY) {
			tip.append('\n').append(fmt("profile_icon_mastery", this.u.tierName(icon.masteryNeeded())));
			return tip.toString();
		}
		final double have = this.data.progress.seriesWins[icon.race];
		if (icon.winsNeeded() > 0) {
			tip.append('\n').append(winsNeeded(icon));
			if (!icon.unlocked(this.data.progress.seriesWins, this.data.highestTier())) {
				tip.append('\n').append(ProfileUi.number(have)).append(" / ").append(ProfileUi.number(icon.winsNeeded()));
			}
		}
		return tip.toString();
	}

	private void icons(final float top) {
		final LauncherBoard b = this.s.board;
		final PlayerIcons.Icon current = this.data.chosenIcon();
		if (!this.editionChosen) {
			this.expansion = (current != null) && current.expansion;
			this.editionChosen = true;
		}
		if ((this.selected == null) || (this.selected.expansion != this.expansion)) {
			this.selected = (current != null) && (current.expansion == this.expansion)
					&& this.u.shownIcons(this.expansion, current.race).contains(current) ? current
							: this.u.firstIcon(this.expansion);
		}
		final float panelH = pageH() - top;
		final float inset = b.pageInset;
		final float gap = d(36, 23);
		final float listW = d(1580, 770);
		final float rightX = listW + gap;
		final float rightW = b.contentW - rightX;

		panel(0, top, listW, panelH);
		final float headH = d(112, 52);
		final String[] editions = { this.s.s("profile_reign"), this.s.s("profile_frozen") };
		this.g.dropdown("pedition", editions, this.expansion ? 1 : 0, b.contentX + inset, pageTop() + top + inset,
				d(860, 340), headH, d(40, 22), true, null, choice -> {
					this.expansion = choice == 1;
					this.selected = null;
				});
		final float gridTop = headH + d(24, 10);
		final float inner = listW - (2 * inset);
		final float labelW = d(140, 64);
		final float pitch = (inner - labelW) / 5;
		final float size = Math.min(pitch * 0.84f, d(220, 104));
		final float rowPitch = size + d(34, 14);
		final double[] wins = this.data.progress.seriesWins;
		final int mastery = this.data.highestTier();
		int rows = 0;
		for (final int race : ORDER) {
			if (!this.u.shownIcons(this.expansion, race).isEmpty()) {
				rows++;
			}
		}
		scrollBegin("piconsgrid", 0, top, listW, panelH, gridTop, (rows * rowPitch) + d(10, 4));
		float cy = rowPitch / 2;
		for (final int race : ORDER) {
			final List<PlayerIcons.Icon> row = this.u.shownIcons(this.expansion, race);
			if (row.isEmpty()) {
				continue;
			}
			final float markSize = d(76, 36);
			if (race == PlayerIcons.TOURNEY) {
				this.u.badge(7, d(18, 8), cy - (markSize / 2), markSize, false);
			}
			else {
				this.u.raceMark(race, d(18, 8), cy - (markSize / 2), markSize);
			}
			for (final PlayerIcons.Icon icon : row) {
				final int column = this.expansion ? icon.tier - 2 : icon.tier - 1;
				final float x = labelW + (column * pitch) + ((pitch - size) / 2);
				final boolean open = icon.unlocked(wins, mastery);
				final boolean inUse = (current != null) && current.key.equals(icon.key);
				if (icon.key.equals(this.selected.key)) {
					final float pad = size * 0.04f;
					this.g.outline(this.u.ox + x - pad, this.u.oy + cy - (size / 2) - pad, size + (2 * pad),
							size + (2 * pad), Math.max(3, size * 0.03f), SELECTION);
				}
				this.u.iconTile(this.u.iconFile(icon), x, cy - (size / 2), size, !open, inUse);
				if ((this.u.hit("icon" + icon.key, x, cy - (size / 2), size, size, iconTip(icon)) & Gui.CLICK) != 0) {
					this.s.playClick();
					this.selected = icon;
				}
			}
			cy += rowPitch;
		}
		scrollEnd();

		panel(rightX, top, rightW, panelH);
		if (this.selected != null) {
			iconDetail(rightX, top, rightW, panelH);
		}
	}

	/** The right side: the chosen icon large, what it needs, the icon in use and Select Icon. */
	private void iconDetail(final float px, final float py, final float w, final float h) {
		final LauncherBoard b = this.s.board;
		final PlayerIcons.Icon icon = this.selected;
		final PlayerIcons.Icon current = this.data.chosenIcon();
		final int text = this.u.text();
		final int gold = this.u.gold();
		final double[] wins = this.data.progress.seriesWins;
		final boolean open = icon.unlocked(wins, this.data.highestTier());
		final float inset = b.pageInset;
		final float inner = w - (2 * inset);
		this.u.origin(b.contentX + px, pageTop() + py);
		final float big = d(300, 128);
		this.u.iconTile(this.u.iconFile(icon), (w - big) / 2, d(60, 14), big, !open,
				(current != null) && current.key.equals(icon.key));
		float y = d(60, 14) + big + d(70, 26);
		this.u.label(iconName(icon), d(56, 28), text, inset, y, inner, ProfileUi.CENTRE);
		y += d(66, 32);
		if (icon.race == PlayerIcons.TOURNEY) {
			if (!open) {
				this.u.label(fmt("profile_icon_mastery", this.u.tierName(icon.masteryNeeded())), d(40, 20), gold, inset, y,
						inner, ProfileUi.CENTRE);
			}
		}
		else if (!open) {
			this.u.label(winsNeeded(icon), d(44, 22), gold, inset, y, inner, ProfileUi.CENTRE);
			y += d(64, 30);
			final double need = icon.winsNeeded();
			final double have = Math.min(wins[icon.race], need);
			final float barH = d(38, 17);
			this.u.bar(inset, y - (barH / 2), inner, barH, need > 0 ? (float) (have / need) : 1);
			y += d(52, 24);
			this.u.label(ProfileUi.number(have) + " / " + ProfileUi.number(need), d(38, 20), text, inset, y, inner,
					ProfileUi.CENTRE);
		}
		final float buttonH = b.buttonH;
		final float buttonY = h - inset - actionH(buttonH) - d(8, 0);
		final float rowY = buttonY - d(100, 44);
		this.u.label(GlueText.plain(this.s.glue("COLON_CURRENT_ICON")), d(36, 20), this.u.text2(), inset, rowY, inner * 0.6f,
				ProfileUi.LEFT);
		final float small = d(100, 46);
		final String currentFile = this.u.iconFile(current);
		if (currentFile != null) {
			this.u.iconTile(currentFile, w - inset - small, rowY - (small / 2), small, false, true);
		}
		else {
			this.u.playerIcon(this.data, w - inset - small, rowY - (small / 2), small);
		}
		// The icon in use is clicked again to go back to the one the profile's wins give.
		final boolean inUse = (current != null) && current.key.equals(icon.key);
		final String label = inUse ? this.s.s("profile_icon_automatic") : GlueText.plain(this.s.glue("KEY_SELECT_ICON"));
		if (action("iconSelect", label, this.u.ox + inset, this.u.oy + buttonY, inner, buttonH,
				inUse || open ? Gui.TONE_NORMAL : Gui.TONE_OFF)) {
			this.s.playClick();
			final String key = inUse ? "" : icon.key;
			this.s.profiles.setIcon(this.data.name, key);
			this.data.icon = key;
		}
		this.u.origin(b.contentX, pageTop());
	}

	// ---------------------------------------------------------------- the profile list

	private void drawList() {
		final LauncherBoard b = this.s.board;
		final List<String> names = this.s.profiles.names();
		final String current = this.s.profiles.current();
		if ((this.listSelected == null) || !names.contains(this.listSelected)) {
			this.listSelected = current;
		}
		if ((this.listData == null) || !this.listData.keySet().containsAll(names)) {
			readList(names);
			this.g.text(this.s.s("game_loading_list"), b.contentX, pageTop(), b.contentW, pageH(), b.body,
					this.g.palette.text2, Align.center);
			return;
		}
		final boolean t = b.tablet;
		final float fullH = pageH();
		panel(0, 0, b.contentW, fullH);
		final float frame = b.pageInset;
		final float rowW = b.contentW - (2 * frame);
		final float rowH = d(150, 108);
		final float fieldH = t ? 112 : 96;
		final float addW = t ? 260 : 180;
		final float gap = t ? 20 : 10;
		final float fieldInset = t ? 40 : 14;
		final float addOuter = actionH(fieldH);
		final float fieldY = fullH - fieldInset - addOuter;
		final float rowsTop = frame + d(96, 40);
		final float listH = fieldY - gap - rowsTop;
		final float offset = this.g.beginList("pprofiles", b.contentX + frame, pageTop() + rowsTop, rowW, listH,
				names.size() * rowH);
		this.u.origin(b.contentX + frame, pageTop() + rowsTop - offset);
		float y = 0;
		for (final String name : names) {
			listRow(name, name.equals(this.listSelected), name.equals(current), y, rowW, rowH);
			y += rowH;
		}
		this.g.endList();
		this.u.origin(b.contentX, pageTop());
		final float fieldW = b.contentW - (2 * fieldInset) - addW - gap;
		this.g.field("newName", this.s.nameField(), b.contentX + fieldInset, pageTop() + fieldY + ((addOuter - fieldH) / 2), fieldW, fieldH,
				t ? 34 : 24, Profiles.MAX_NAME, this.s.s("profile_name"));
		final Profiles.NameProblem problem = this.s.profiles.check(this.s.nameField().toString(), null);
		if (this.g.framedButton("addProfile", GlueText.plain(this.s.glue("KEY_ADD")),
				b.contentX + fieldInset + fieldW + gap, pageTop() + fieldY, addW, addOuter, t ? 34 : 26,
				problem == Profiles.NameProblem.NONE ? Gui.TONE_NORMAL : Gui.TONE_OFF)
				|| ((problem == Profiles.NameProblem.NONE) && "newName".equals(this.g.focus)
						&& this.g.keys.contains(com.badlogic.gdx.Input.Keys.ENTER))) {
			this.s.playClick();
			final String typed = this.s.nameField().toString().trim();
			this.s.profiles.create(typed, PortraitLocks.of(this.listData.get(names.get(0)).achievements, null,
					this.s.art.reforged, PortraitLocks.NO_PORTRAIT, this::hasPortrait).first(), false);
			this.s.nameField().setLength(0);
			dropList();
			this.listSelected = typed;
		}
		// The list closes with the X in the corner; the Summary is under it.
		final float close = d(72, 44);
		if (this.g.button("plistClose", "", (b.contentX + b.contentW) - close - d(40, 14), pageTop() + d(20, 8), close, close,
				20, this.s.art.reforged ? Gui.TONE_DANGER : Gui.TONE_NORMAL)) {
			this.s.playClick();
			this.listMode = false;
		}
		cross((b.contentX + b.contentW) - close - d(40, 14), pageTop() + d(20, 8), close, 0xFFFFFFFF);
	}

	/** A cross of two strokes inside a button's square. */
	private void cross(final float x, final float y, final float size, final int color) {
		final float t = Math.max(3, size * 0.1f);
		this.g.line(x + (size * 0.3f), y + (size * 0.3f), x + (size * 0.7f), y + (size * 0.7f), t, color);
		this.g.line(x + (size * 0.7f), y + (size * 0.3f), x + (size * 0.3f), y + (size * 0.7f), t, color);
	}

	private void readList(final List<String> names) {
		if (this.readingList || (this.s.campaigns == null)) {
			return;
		}
		this.readingList = true;
		final GameCatalog.Campaigns known = this.s.campaigns;
		final Profiles profiles = this.s.profiles;
		final GameCatalog catalog = this.s.catalog;
		final List<String> asked = new ArrayList<>(names);
		final int number = ++this.reads;
		final Thread reader = new Thread(() -> {
			this.s.disk.finish();
			final Map<String, ProfileData> found = new HashMap<>();
			final AchievementDefs defs = catalog.achievementDefs();
			for (final String name : asked) {
				try {
					found.put(name, ProfileData.load(profiles, name, known, defs));
				}
				catch (final RuntimeException e) {
					com.etheller.warsmash.launcher.LauncherLog.w("Unable to read a profile", e);
				}
			}
			Gdx.app.postRunnable(() -> {
				if (number == this.reads) {
					this.readingList = false;
					this.listData = found;
				}
			});
		}, "profile-list");
		reader.setDaemon(true);
		reader.start();
	}

	/** A profile of the list: portrait, name, level, tier and creation date; the chosen one has the actions instead. */
	private void listRow(final String name, final boolean chosen, final boolean current, final float y, final float w,
			final float h) {
		final ProfileData row = this.listData.get(name);
		final float margin = d(6, 4);
		this.u.rowBack(0, y + margin, w, h - (2 * margin), chosen);
		final float portrait = h - d(40, 28);
		final float x = d(24, 12);
		this.u.portrait(this.s.portrait(name), x, y + ((h - portrait) / 2), portrait);
		final float nameX = x + portrait + d(30, 18);
		final int gold = this.u.gold();
		final float nameSize = d(46, 26);
		final float nameW = (w * 0.38f) - nameX - d(50, 30);
		this.u.fitLabel(name, nameSize, current ? gold : this.u.text(), nameX, y + (h / 2) - d(22, 14), nameW, ProfileUi.LEFT);
		if (current) {
			final float mark = d(40, 26);
			final float crownX = nameX + Math.min(nameW, this.g.width(name, nameSize)) + d(12, 6);
			this.g.contain(this.s.art.image(SkinArt.ICON_LEADER), this.u.ox + crownX, this.u.oy + y + (h / 2) - d(46, 31),
					mark, mark, 1);
			this.u.tipArea(crownX, y + (h / 2) - d(46, 31), mark, mark, this.s.s("profile_current"));
		}
		if (row != null) {
			final float levelSize = d(44, 28);
			this.u.playerIcon(row, nameX, y + (h / 2) + d(6, 2), levelSize);
			this.u.label(this.s.glue("LEVEL") + " " + row.progress.level.level, d(34, 20), this.u.text2(),
					nameX + levelSize + d(14, 8), y + (h / 2) + d(6, 2) + (levelSize / 2), w * 0.3f, ProfileUi.LEFT);
			final float badge = h * 0.78f;
			final float badgeX = w * 0.40f;
			this.u.badge(row.tier, badgeX, y + ((h - badge) / 2), badge, false);
			this.u.label(this.u.tierName(row.tier), d(40, 22), row.tier > 0 ? gold : this.u.text2(), badgeX + badge + d(20, 10),
					y + (h / 2), w * 0.2f, ProfileUi.LEFT);
		}
		if (chosen) {
			rowActions(name, current, y, w, h);
		}
		else {
			final long created = this.s.profiles.created(name);
			final String date = created > 0 ? new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date(created)) : "-";
			this.u.label(date, d(32, 20), this.u.text2(), w - d(300, 150) - d(30, 14), y + (h / 2), d(300, 150), ProfileUi.RIGHT);
		}
		if ((this.u.hit("prow" + name, 0, y, w, h, null) & (Gui.CLICK | Gui.RIGHT)) != 0) {
			this.s.playClick();
			this.listSelected = name;
		}
	}

	/** Rename, Delete and Select of the chosen row; the current profile is already selected. */
	private void rowActions(final String name, final boolean current, final float y, final float w, final float h) {
		final float size = h * 0.6f;
		final float gap = d(20, 10);
		float x = w - d(30, 14) - size;
		final float by = y + ((h - size) / 2);
		if (!current) {
			if (this.g.button("psel" + name, "", this.u.ox + x, this.u.oy + by, size, size, 20, Gui.TONE_CONFIRM)) {
				this.s.selectProfile(name);
				return;
			}
			this.g.contain(this.s.art.image(this.s.art.has(SkinArt.READY_YES) ? SkinArt.READY_YES : SkinArt.CHECKBOX_CHECK),
					this.u.ox + x + (size * 0.2f), this.u.oy + by + (size * 0.2f), size * 0.6f, size * 0.6f, 1);
			this.u.tipArea(x, by, size, size, GlueText.plain(this.s.glue("KEY_SELECT")));
			x -= size + gap;
		}
		final boolean canDelete = this.s.profiles.names().size() > 1;
		if (this.g.button("pdel" + name, "", this.u.ox + x, this.u.oy + by, size, size, 20,
				!canDelete ? Gui.TONE_OFF : this.s.art.reforged ? Gui.TONE_DANGER : Gui.TONE_NORMAL)) {
			this.s.askDeleteProfile(name);
		}
		cross(this.u.ox + x, this.u.oy + by, size, canDelete ? 0xFFFFFFFF : 0xFF808080);
		this.u.tipArea(x, by, size, size, GlueText.plain(this.s.glue("KEY_DELETE")));
		x -= size + gap;
		if (this.g.button("pren" + name, "", this.u.ox + x, this.u.oy + by, size, size, size * 0.5f, Gui.TONE_NORMAL)) {
			this.s.askRenameProfile(name);
		}
		// A pencil: its body slanting up to the right, with the tip at the lower left.
		final float px = this.u.ox + x;
		final float py = this.u.oy + by;
		this.g.line(px + (size * 0.3f), py + (size * 0.7f), px + (size * 0.7f), py + (size * 0.3f), size * 0.13f, 0xFFF2EBDD);
		this.g.line(px + (size * 0.26f), py + (size * 0.74f), px + (size * 0.34f), py + (size * 0.66f), size * 0.1f, 0xFFE6B94A);
		this.u.tipArea(x, by, size, size, this.s.s("profile_rename").replace("…", ""));
	}

	// ---------------------------------------------------------------- modal cards and toasts

	/** The cards over the page, drawn above the rail as well. */
	void drawModal() {
		if (!modalOpen()) {
			return;
		}
		final LauncherBoard b = this.s.board;
		this.g.layer = 1;
		this.g.fill(0, 0, b.width, b.height, 0xAB000000);
		if (this.matchCard != null) {
			drawMatchCard();
		}
		else if (this.achievementCard != null) {
			drawAchievementCard();
		}
		this.g.layer = 0;
		this.u.origin(b.contentX, pageTop());
	}

	/** A game came back: its gains are worked out for the profile and told by strips on the next screens. */
	void gameReturned(final String profile) {
		this.toasts.deltaOf = profile;
		this.toasts.dirty = true;
		forget();
	}

	/** Starts the strips of the waiting notices when there are any; draws the one showing. */
	void drawToasts() {
		this.toasts.update();
	}

	/** The strips at the top of the screen that tell of a new tier, a new level or an unlocked achievement. */
	private final class Toasts {
		private static final long SLIDE_MILLIS = 250;
		private static final long HOLD_MILLIS = 3000;
		boolean dirty = true;
		String deltaOf;
		private boolean running;
		private boolean working;
		private ProfileData shownData;
		private int shown;
		private ProgressDelta.Toast toast;
		private boolean showing;
		private boolean summary;
		private int more;
		private long since;

		void update() {
			if (this.showing) {
				draw();
				return;
			}
			if (this.running && (this.shownData != null)) {
				next();
				return;
			}
			if (this.running || this.working || !this.dirty || (ProfilePages.this.s.art == null)
					|| (ProfilePages.this.s.campaigns == null)) {
				return;
			}
			final String name = ProfilePages.this.s.profiles.current();
			if ((name == null) || name.isEmpty()) {
				return;
			}
			this.dirty = false;
			this.working = true;
			final String of = this.deltaOf;
			this.deltaOf = null;
			final GameCatalog.Campaigns known = ProfilePages.this.s.campaigns;
			final Profiles profiles = ProfilePages.this.s.profiles;
			final GameCatalog catalog = ProfilePages.this.s.catalog;
			final Thread worker = new Thread(() -> {
				ProfileData loaded = null;
				try {
					ProfilePages.this.s.disk.finish();
					final AchievementDefs defs = catalog.achievementDefs();
					if (of != null) {
						// Works the last game out first, which puts its notices in the profile's file.
						final ProfileData game = ProfileData.load(profiles, of, known, defs);
						final ProgressDelta delta = game.lastGameDelta();
						if (delta != null) {
							for (final ProgressDelta.Toast made : delta.toasts()) {
								game.progress.pending.add(made.encode());
							}
							profiles.progressWriter(of, game.progress).run();
						}
					}
					loaded = ProfileData.load(profiles, name, known, defs);
				}
				catch (final RuntimeException e) {
					com.etheller.warsmash.launcher.LauncherLog.w("Unable to work out the profile's notices", e);
				}
				final ProfileData result = loaded;
				Gdx.app.postRunnable(() -> {
					this.working = false;
					if (!name.equals(ProfilePages.this.s.profiles.current())) {
						// Another profile was chosen meanwhile; its own notices are looked for.
						this.dirty = true;
						return;
					}
					if ((result == null) || result.progress.pending.isEmpty()) {
						return;
					}
					this.shownData = result;
					this.shown = 0;
					this.running = true;
				});
			}, "profile-toasts");
			worker.setDaemon(true);
			worker.start();
		}

		private void save() {
			ProfilePages.this.s.disk.run(
					ProfilePages.this.s.profiles.progressWriter(this.shownData.name, this.shownData.progress));
		}

		private void next() {
			final ProfileProgress progress = this.shownData.progress;
			ProgressDelta.Toast found = null;
			while (!progress.pending.isEmpty() && (this.shown < ProgressDelta.SHOWN_SINGLY)
					&& ((found = ProgressDelta.Toast.parse(progress.pending.get(0))) == null)) {
				progress.pending.remove(0);
			}
			final boolean all = !progress.pending.isEmpty() && (this.shown >= ProgressDelta.SHOWN_SINGLY);
			if (progress.pending.isEmpty() || (!all && (found == null))) {
				save();
				this.running = false;
				this.shownData = null;
				return;
			}
			if (all) {
				this.more = progress.pending.size();
				progress.pending.clear();
			}
			else {
				progress.pending.remove(0);
				this.more = progress.pending.size();
			}
			save();
			this.shown++;
			this.summary = all;
			this.toast = found;
			this.showing = true;
			this.since = System.currentTimeMillis();
		}

		private void leave() {
			this.showing = false;
			this.toast = null;
			if ((this.shownData == null) || this.shownData.progress.pending.isEmpty()) {
				this.running = false;
				this.shownData = null;
			}
		}

		private void draw() {
			final LauncherBoard b = ProfilePages.this.s.board;
			final Gui g = ProfilePages.this.g;
			final ProfileUi u = ProfilePages.this.u;
			final boolean reforged = ProfilePages.this.s.art.reforged;
			final float w = Math.min(b.width - 20, ProfilePages.this.d(1000, 560));
			final float h = ProfilePages.this.d(150, 84);
			final float x = (b.width - w) / 2;
			final float y = ProfilePages.this.d(12, 8);
			final long age = System.currentTimeMillis() - this.since;
			float slide = 1;
			if (age < SLIDE_MILLIS) {
				slide = age / (float) SLIDE_MILLIS;
			}
			else if (age > (SLIDE_MILLIS + HOLD_MILLIS)) {
				slide = 1 - ((age - SLIDE_MILLIS - HOLD_MILLIS) / (float) SLIDE_MILLIS);
			}
			if (age > (SLIDE_MILLIS + HOLD_MILLIS + SLIDE_MILLIS)) {
				leave();
				return;
			}
			final float top = y - ((h + y) * (1 - Math.max(0, Math.min(1, slide))));
			g.layer = 100;
			g.panel(x, top, w, h, ProfilePages.this.d(10, 6));
			g.fill(x + (h * 0.05f), top + (h * 0.05f), w - (h * 0.1f), h - (h * 0.1f), reforged ? 0xF20C0C10 : 0xFF080810);
			if (!reforged) {
				// The classic frame is dark metal; a fine gold line inside it is the strip's edge, as Reforged's strip has.
				final float inset = ProfilePages.this.d(10, 6) * 0.9f;
				u.lineAbs(true, x + inset, top + inset, w - (2 * inset), h - (2 * inset), Math.max(2, h * 0.03f), 1f);
			}
			final float icon = h * 0.7f;
			final float iconX = x + (h * 0.16f);
			final float iconY = top + ((h - icon) / 2);
			final float textX = iconX + icon + (h * 0.18f);
			final float chipW = this.more > 0 ? h * 0.8f : 0;
			final float textW = (x + w) - textX - chipW - (h * 0.3f);
			final ProfileData data = this.shownData != null ? this.shownData : ProfilePages.this.data;
			String header = "";
			String name = "";
			int openTab = TAB_SUMMARY;
			u.origin(0, 0);
			if (this.summary) {
				header = reforged ? GlueText.plain(ProfilePages.this.s.glue("TOAST_REWARD_UNLOCKED",
						ProfilePages.this.s.s("profile_reward_unlocked"))) : ProfilePages.this.s.s("profile_achievement_unlocked");
				name = ProfilePages.this.s.s("profile_tab_achievements");
				openTab = TAB_ACHIEVEMENTS;
				if (data != null) {
					u.playerIcon(data, iconX, iconY, icon);
				}
			}
			else if (this.toast.kind == ProgressDelta.Toast.ACHIEVEMENT) {
				final AchievementDefs.Def def = data == null || data.achievements == null ? null
						: data.achievements.get(this.toast.value);
				header = reforged ? GlueText.plain(ProfilePages.this.s.glue("TOAST_REWARD_UNLOCKED",
						ProfilePages.this.s.s("profile_reward_unlocked"))) : ProfilePages.this.s.s("profile_achievement_unlocked");
				name = def == null ? "" : ProfilePages.this.achievementName(data, def);
				// A Hard achievement has the gold frame; the others the plain one.
				final boolean hard = (def != null) && ProfileLogic.hardOnly(def);
				u.iconTile(def == null ? null : ProfilePages.this.achievementFile(data, def), iconX, iconY, icon, false, hard);
				openTab = TAB_ACHIEVEMENTS;
			}
			else if (this.toast.kind == ProgressDelta.Toast.LEVEL) {
				header = ProfilePages.this.s.s("profile_level_up");
				name = ProfilePages.this.fmt("profile_level_n", this.toast.value);
				if (data != null) {
					u.playerIcon(data, iconX, iconY, icon);
				}
			}
			else {
				header = GlueText.plain(ProfilePages.this.s.glue("RANK_UP_TITLE", ProfilePages.this.s.s("profile_rank_up")));
				final CampaignCatalog.Entry entry = ProfilePages.this.s.campaigns.catalog
						.entryOfProgressSection(ProfileGame.sectionOf(this.toast.campaign));
				final String campaign = entry == null ? ""
						: GlueText.plain(ProfilePages.this.s.glue(entry.getData().getName(), entry.getData().getName()));
				name = u.tierName(this.toast.value) + (campaign.isEmpty() ? "" : " · " + campaign);
				u.badge(this.toast.value, iconX, iconY, icon, false);
				openTab = TAB_MASTERY;
			}
			g.text(header, textX, top + (h * 0.17f), textW, h * 0.26f, h * 0.19f, ProfilePages.this.u.gold(), Align.left);
			float size = h * 0.29f;
			final float natural = g.width(name, size);
			if ((natural > textW) && (textW > 0)) {
				size = Math.max(size * 0.6f, (size * textW) / natural);
			}
			g.text(name, textX, top + (h * 0.44f), textW, h * 0.4f, size, 0xFFFFFFFF, Align.left);
			if (this.more > 0) {
				u.origin(0, 0);
				u.chip("+" + this.more, h * 0.2f, true, (x + w) - chipW - (h * 0.16f), top + ((h - (h * 0.36f)) / 2), chipW,
						h * 0.36f);
			}
			final int state = g.hit("toast", x, top, w, h);
			g.layer = 0;
			u.origin(b.contentX, ProfilePages.this.pageTop());
			if ((state & Gui.CLICK) != 0) {
				ProfilePages.this.s.playClick();
				this.showing = false;
				this.toast = null;
				this.running = false;
				this.shownData = null;
				this.dirty = true;
				ProfilePages.this.s.openProfile(openTab);
			}
		}
	}
}
