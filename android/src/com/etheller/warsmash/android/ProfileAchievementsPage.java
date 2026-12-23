package com.etheller.warsmash.android;

import static com.etheller.warsmash.launcher.CustomGame.RACES;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

import android.graphics.Bitmap;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.view.ViewGroup;

import com.etheller.warsmash.launcher.FrameGeometry;
import com.etheller.warsmash.launcher.ProfileData;
import com.etheller.warsmash.launcher.AchievementDefs;
import com.etheller.warsmash.launcher.AchievementText;
import com.etheller.warsmash.launcher.CampaignKeys;
import com.etheller.warsmash.launcher.CampaignMastery;
import com.etheller.warsmash.launcher.CampaignResult;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMission;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.PlayerIcons;
import com.etheller.warsmash.launcher.ProfileLogic;
import com.etheller.warsmash.launcher.SkinArt;

/**
 * The Achievements tab of the profile: the categories (the campaigns, the chapters, the wins of each race and the
 * multiplayer wins) with how many of each are reached, and the achievements of the chosen one with their dates and progress; what
 * an achievement asks is its tip.
 */
final class ProfileAchievementsPage extends ProfileViews {
	private static final int CAMPAIGN = ProfileLogic.CAT_CAMPAIGN;
	private static final int CHAPTERS = ProfileLogic.CAT_CHAPTERS;
	private static final int[] RACE_SERIES = ProfileLogic.RACE_SERIES;
	private static final int MULTIPLAYER = ProfileLogic.CAT_MULTIPLAYER;
	private static final int CATEGORIES = ProfileLogic.CATEGORIES;

	private static final String KEY_CATEGORY = "profile.achievements.category";

	private ProfileData data;
	/** The category shown, or -1 before the tab was opened: it opens on one with something new, else the last one looked at. */
	private int category = -1;

	ProfileAchievementsPage(final LauncherActivity activity) {
		super(activity);
	}

	/** The tab opens afresh the next time. */
	void forget() {
		this.category = -1;
	}

	/** Binds the page to a profile's data, for the pictures and names it gives the notices of unlocked achievements. */
	void bind(final ProfileData data) {
		this.data = data;
	}

	/** The picture of an achievement for a notice. */
	Bitmap noticeArt(final AchievementDefs.Def def) {
		return achievementArt(def);
	}

	/** The name of an achievement for a notice. */
	String noticeName(final AchievementDefs.Def def) {
		return nameOf(def);
	}

	private static int categoryOf(final AchievementDefs defs, final AchievementDefs.Def def) {
		return ProfileLogic.categoryOf(defs, def);
	}

	private List<AchievementDefs.Def> of(final int category) {
		return ProfileLogic.inCategory(this.data, category);
	}

	private int reached(final List<AchievementDefs.Def> list) {
		return ProfileLogic.reached(this.data, list);
	}

	private String categoryName(final int category) {
		if (category == CAMPAIGN) {
			return getString(R.string.profile_mode_campaign);
		}
		if (category == CHAPTERS) {
			return getString(R.string.profile_ach_chapters);
		}
		if (category == MULTIPLAYER) {
			return getString(R.string.profile_ach_multiplayer);
		}
		return LauncherKit.glueText(glueList(RACES, 0)[RACE_SERIES[category - 2]]).toString();
	}

	private Bitmap categoryArt(final int category) {
		return bitmapOf(ProfileLogic.categoryFile(category, this.activity.art.reforged(), this.activity.art::has));
	}

	private Bitmap bitmapOf(final String file) {
		return file == null ? null : this.activity.art.bitmap(file);
	}

	void build(final FrameLayout content, final float top, final float fullH, final ProfileData data,
			final Runnable rebuild) {
		this.data = data;
		final LauncherBoard b = this.activity.board;
		final float panelH = fullH - top;
		final float inset = b.pageInset;
		final float gap = d(36, 23);
		final float listW = d(640, 330);
		if (data.achievements == null) {
			final FrameLayout panel = framed(content, 0, top, b.contentW, panelH);
			// Without the game's list there is nothing to count, so the page says so in the middle of its frame.
			final float medal = d(300, 130);
			final float centre = panelH / 2;
			final View emblem = badge(0, medal, false);
			emblem.setAlpha(0.8f);
			place(panel, emblem, (b.contentW - medal) / 2, centre - medal - d(10, 4), medal, medal);
			label(panel, getString(R.string.profile_ach_none), d(44, 22), this.activity.art.text2(), inset,
					centre + d(70, 30), b.contentW - (2 * inset), Gravity.CENTER_HORIZONTAL);
			return;
		}
		final int text = this.activity.art.text();
		final int gold = this.activity.art.gold();
		// What is new is taken now; the category shown is marked as looked at once it is up.
		final Set<Integer> fresh = new TreeSet<>(data.progress.unseen);
		if (this.category < 0) {
			this.category = this.activity.preferences.getInt(KEY_CATEGORY, CAMPAIGN);
			for (int c = 0; c < CATEGORIES; c++) {
				if (hasFresh(of(c), fresh)) {
					this.category = c;
					break;
				}
			}
			this.category = Math.max(0, Math.min(CATEGORIES - 1, this.category));
		}

		final FrameLayout listPanel = framed(content, 0, top, listW, panelH);
		final FrameLayout list = scrolled(listPanel, listW, panelH);
		final float inner = listW - (2 * inset);
		final float rowH = d(112, 48);
		final float pitch = d(122, 52);
		final float icon = d(92, 40);
		float cy = pitch / 2;
		for (int c = 0; c < CATEGORIES; c++) {
			final int number = c;
			final List<AchievementDefs.Def> entries = of(c);
			if (c == this.category) {
				gold(list, 0, cy - (rowH / 2), inner, rowH);
			}
			place(list, iconTile(categoryArt(c), icon, false, false), d(12, 6), cy - (icon / 2), icon, icon);
			if ((c != this.category) && hasFresh(entries, fresh)) {
				final float pad = d(8, 4);
				ring(list, d(12, 6) - pad, cy - (icon / 2) - pad, icon + (2 * pad), icon + (2 * pad));
			}
			final float nameX = d(124, 56);
			final float countW = d(150, 70);
			label(list, categoryName(c), d(40, 20), text, nameX, cy, inner - nameX - countW - d(12, 4), LEFT);
			label(list, reached(entries) + " / " + entries.size(), d(36, 19), gold, inner - countW - d(12, 4), cy, countW,
					RIGHT);
			final View hit = new View(this.activity);
			hit.setContentDescription(categoryName(c));
			onTap(hit, false, v -> {
				this.category = number;
				this.activity.preferences.edit().putInt(KEY_CATEGORY, number).apply();
				rebuild.run();
			});
			place(list, hit, 0, cy - (rowH / 2), inner, rowH);
			cy += pitch;
		}
		endAt(list, cy + d(10, 4));

		final float rightX = listW + gap;
		final float rightW = b.contentW - rightX;
		final FrameLayout rightPanel = framed(content, rightX, top, rightW, panelH);
		final FrameLayout body = scrolled(rightPanel, rightW, panelH);
		final float w = rightW - (2 * inset);
		final List<AchievementDefs.Def> entries = of(this.category);
		label(body, categoryName(this.category), d(64, 30), gold, d(14, 6), d(50, 24), w * 0.7f, LEFT);
		label(body, reached(entries) + " / " + entries.size(), d(46, 24), this.activity.art.text2(), w - d(300, 130),
				d(50, 24), d(300, 130), RIGHT);

		final int columns = 5;
		final float pitchX = w / columns;
		final float size = Math.min(pitchX * 0.74f, d(200, 104));
		final float rowPitch = size + d(150, 72);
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
			place(body, iconTile(achievementArt(def), size, !open, true), x, y - (size / 2), size, size);
			if (fresh.contains(def.id)) {
				final float pad = size * 0.06f;
				ring(body, x - pad, y - (size / 2) - pad, size + (2 * pad), size + (2 * pad));
			}
			placeChip(body, def, x, y - (size / 2), size, open);
			final float underY = y + (size / 2) + d(52, 28);
			final double[] counter = this.data.progress.achievementCounter(def.id);
			if (open) {
				final long time = this.data.progress.unlockTime(def.id);
				if (time > 0) {
					label(body, dateFormat.format(new Date(time)), d(30, 15), this.activity.art.text2(), x - (pitchX - size) / 2,
							underY, pitchX, CENTRE);
				}
			}
			else if ((counter[1] > 0) && (counter[0] > 0)) {
				final float barW = pitchX * 0.78f;
				final float barH = d(26, 11);
				place(body, bar((float) (counter[0] / counter[1])), x + ((size - barW) / 2), underY - (barH / 2) - d(8, 2),
						barW, barH);
				label(body, number(counter[0]) + " / " + number(counter[1]), d(30, 15), text, x - (pitchX - size) / 2,
						underY + d(28, 14), pitchX, CENTRE);
			}
			final View hit = new View(this.activity);
			hit.setContentDescription(nameOf(def));
			final String tip = tipOf(def);
			onTap(hit, false, v -> showDetail(def));
			hint(hit, tip);
			place(body, hit, x, y - (size / 2), size, size);
		}
		endAt(body, y + rowPitch);
		markSeen(entries);
	}

	private static boolean hasFresh(final List<AchievementDefs.Def> list, final Set<Integer> fresh) {
		return ProfileLogic.hasFresh(list, fresh);
	}

	/** The achievements of the category shown are looked at: their marks go, here and in the profile's file. */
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
		this.activity.profiles.setUnseen(this.data.name, this.data.progress.unseen.size());
		LauncherDisk.WORK.run(this.activity.profiles.progressWriter(this.data.name, this.data.progress));
	}

	private List<ProfileLogic.MissionLine> missionsOf(final AchievementDefs.Def def) {
		return ProfileLogic.missionsOf(this.data, this.activity.campaigns == null ? null : this.activity.campaigns.catalog,
				def, this.activity.art.reforged());
	}

	/** The card of one achievement: what it asks, how far it has come, and for the campaigns the missions it counts. */
	private void showDetail(final AchievementDefs.Def def) {
		final LauncherBoard b = this.activity.board;
		final float w = d(1900, 1180);
		final float h = d(1260, 660);
		final FrameLayout box = this.activity.dialogs.dialogBox(w, h);
		if (box == null) {
			return;
		}
		final int text = this.activity.art.text();
		final int text2 = this.activity.art.text2();
		final int gold = this.activity.art.gold();
		final float inset = d(64, 30);
		final float inner = w - (2 * inset);
		final View ground = new View(this.activity);
		ground.setBackgroundColor(android.graphics.Color.argb(0xF2, 0x04, 0x05, 0x0A));
		final float edge = d(24, 14);
		place(box, ground, edge, edge, w - (2 * edge), h - (2 * edge));
		final boolean open = this.data.progress.isUnlocked(def.id);
		final float symbol = d(170, 78);
		place(box, iconTile(achievementArt(def), symbol, !open, true), inset, inset, symbol, symbol);
		final float headX = inset + symbol + d(34, 16);
		label(box, nameOf(def), d(70, 34), gold, headX, inset + d(44, 20), w - headX - inset, LEFT, 0.5f);
		final StringBuilder facts = new StringBuilder();
		final boolean hard = def.difficulties.contains("hard") && !def.difficulties.contains("any");
		facts.append(hard ? glueLabel("HARD") : getString(R.string.profile_ach_any_difficulty));
		final long time = open ? this.data.progress.unlockTime(def.id) : 0;
		if (time > 0) {
			facts.append(" · ").append(new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date(time)));
		}
		label(box, facts, d(40, 20), text2, headX, inset + d(118, 56), w - headX - inset, LEFT);

		final double[] counter = this.data.progress.achievementCounter(def.id);
		final float barY = inset + symbol + d(40, 18);
		final float barH = d(40, 18);
		final float countW = d(260, 120);
		if (counter[1] > 0) {
			place(box, bar((float) Math.min(1, counter[0] / counter[1])), inset, barY - (barH / 2), inner - countW - d(24, 10),
					barH);
			label(box, number(counter[0]) + " / " + number(counter[1]), d(48, 24), text, w - inset - countW, barY, countW,
					RIGHT);
		}

		final float listY = barY + d(50, 22);
		final float buttonY = h - inset - actionH(b.buttonH);
		final float listH = buttonY - listY - d(24, 10);
		final List<ProfileLogic.MissionLine> lines = missionsOf(def);
		if (!lines.isEmpty()) {
			final ScrollView scroll = new LauncherScroll(this.activity);
			scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
			// A list taller than the card keeps its scroll bar showing, so that the rest is known to be there.
			scroll.setVerticalScrollBarEnabled(true);
			scroll.setScrollbarFadingEnabled(false);
			final FrameLayout body = new FrameLayout(this.activity);
			scroll.addView(body, new FrameLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT));
			place(box, scroll, inset, listY, inner, listH);
			final int columns = this.activity.board.tablet && (lines.size() > 16) ? 3 : 2;
			final float colW = (inner - (d(40, 16) * (columns - 1))) / columns;
			final float pitch = d(74, 36);
			final float mark = d(48, 24);
			final float bestW = columns == 3 ? d(56, 36) : d(110, 52);
			final int rowsPerColumn = (lines.size() + columns - 1) / columns;
			for (int i = 0; i < lines.size(); i++) {
				final ProfileLogic.MissionLine line = lines.get(i);
				final int column = i / rowsPerColumn;
				final float x = column * (colW + d(40, 16));
				final float cy = ((i % rowsPerColumn) + 0.5f) * pitch;
				place(body, line.reached ? resultMark("victory", mark) : ResultMark.empty(this.activity), x, cy - (mark / 2),
						mark, mark);
				label(body, glueLabel(line.mission.getMissionName(), line.mission.getMissionName()), columns == 3 ? d(32, 19) : d(38, 19), line.reached ? text : text2, x + mark + d(16, 8), cy,
						colW - mark - bestW - d(24, 10), LEFT);
				final String[] difficulty = CampaignResult.difficulty(
						line.best < 0 ? null : CampaignMastery.nameOf(line.best));
				label(body, difficulty == null ? "–" : glueLabel(difficulty[1]), columns == 3 ? d(28, 17) : d(34, 17),
						line.best == CampaignMastery.HARD ? gold : text2, x + colW - bestW, cy, bestW, RIGHT);
			}
			endAt(body, (rowsPerColumn * pitch) + d(10, 4));
		}
		place(box, actionButton(glueLabel("OK", getString(R.string.game_ok)), b.buttonH, b.buttonText,
				v -> this.activity.dialogs.closeDialog()), w - inset - d(400, 240), buttonY, d(400, 240),
				actionH(b.buttonH));
	}

	/** Where on a tile its chip sits and how far the chip reaches above and below that line: {edgeY, half height}. */
	float[] chipReach() {
		final float chipSize = d(34, 16);
		final FrameGeometry frame = this.activity.art.reforged()
				? this.activity.art.geometry(SkinArt.PORTRAIT_FRAME) : FrameGeometry.WHOLE;
		return new float[] { frame == FrameGeometry.WHOLE ? 0.95f : frame.bottomEdgeY(), chipSize * 0.85f };
	}

	/** The corner chip of an achievement tile whose top left is at x, top: the wins a series asks for, or Hard. */
	void placeChip(final android.widget.FrameLayout body, final AchievementDefs.Def def, final float x, final float top,
			final float size, final boolean open) {
		final CharSequence mark = chipText(def);
		if (mark != null) {
			final float chipSize = d(34, 16);
			final float chipW = (mark.length() * chipSize * 0.62f) + (chipSize * 1.5f);
			// Centred on the frame's lower border, over it, wherever the skin's frame art puts that border.
			final FrameGeometry frame = this.activity.art.reforged()
					? this.activity.art.geometry(SkinArt.PORTRAIT_FRAME) : FrameGeometry.WHOLE;
			final float edgeX = frame == FrameGeometry.WHOLE ? 0.5f : frame.centreX();
			final float edgeY = frame == FrameGeometry.WHOLE ? 0.95f : frame.bottomEdgeY();
			place(body, chip(mark, chipSize, open), x + (size * edgeX) - (chipW / 2),
					top + (size * edgeY) - (chipSize * 0.85f), chipW, chipSize * 1.7f);
		}
	}

	/** The number on an achievement's corner: the wins a series asks for, or Hard for the campaigns won on Hard. */
	private CharSequence chipText(final AchievementDefs.Def def) {
		if (def.requiredWins > 0) {
			return Integer.toString(def.requiredWins);
		}
		if (def.difficulties.contains("hard") && !def.difficulties.contains("any")) {
			return glueLabel("HARD");
		}
		return null;
	}

	/** The picture of an achievement: its reward portrait (Reforged), else the nearest classic command button. */
	Bitmap achievementArt(final AchievementDefs.Def def) {
		return bitmapOf(ProfileLogic.achievementFile(this.data, def, this.activity.art.reforged(), this.activity.art::has));
	}

	String nameOf(final AchievementDefs.Def def) {
		return texts().name(def);
	}

	private AchievementText texts() {
		return new AchievementText(this.data.achievements, key -> this.activity.art.string(key, null));
	}

	/** What a long press shows: the name, what it asks, how far it has come and how the wins are counted. */
	String tipOf(final AchievementDefs.Def def) {
		return texts().tip(def, this.data.progress);
	}
}
