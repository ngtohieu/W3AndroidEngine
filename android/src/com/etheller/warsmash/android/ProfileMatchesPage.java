package com.etheller.warsmash.android;

import static com.etheller.warsmash.launcher.CustomGame.RACES;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;

import com.etheller.warsmash.launcher.ProfileData;
import com.etheller.warsmash.launcher.AccountXp;
import com.etheller.warsmash.launcher.CampaignChoice;
import com.etheller.warsmash.launcher.CampaignMastery;
import com.etheller.warsmash.launcher.GameResult;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.LauncherNumbers;
import com.etheller.warsmash.launcher.ProfileGame;
import com.etheller.warsmash.launcher.ProfileLogic;
import com.etheller.warsmash.launcher.SkinArt;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMission;

/** The Matches tab of the profile: the log of games with a filter and statistics, and the card of one game. */
final class ProfileMatchesPage extends ProfileViews {
	private static final int ALL = ProfileLogic.ALL;
	private static final int MELEE = ProfileLogic.MELEE;
	private static final int LAN = ProfileLogic.LAN;
	private static final int CUSTOM = ProfileLogic.CUSTOM;
	private static final int CAMPAIGN = ProfileLogic.CAMPAIGN;
	/** The games the list shows, the newest first. */
	private static final int LISTED = 200;

	private int filter = ALL;
	private ProfileData data;
	/** The replays found, or null while they are read; read once for the tab. */
	private List<com.etheller.warsmash.launcher.GameCatalog.ReplayEntry> replays;
	private boolean reading;

	ProfileMatchesPage(final LauncherActivity activity) {
		super(activity);
	}

	/** Binds the page to a profile's data, for the game lines the Summary borrows from it. */
	void bind(final ProfileData data) {
		this.data = data;
	}

	/**
	 * @param rebuild shows the tab again, after the filter changed
	 */
	void build(final FrameLayout content, final float top, final float fullH, final ProfileData data,
			final Runnable rebuild) {
		this.data = data;
		// The replays are read again when a card needs them: a game since may have written one.
		this.replays = null;
		final LauncherBoard b = this.activity.board;
		final int text = this.activity.art.text();
		final int text2 = this.activity.art.text2();
		final int gold = this.activity.art.gold();
		final float listW = d(1460, 770);
		final float gap = d(36, 23);
		final float panelH = fullH - top;
		final float inset = b.pageInset;

		final List<ProfileGame> shown = ProfileLogic.filtered(data.games, this.filter);

		final FrameLayout listPanel = framed(content, 0, top, listW, panelH);
		final String[] filters = { getString(R.string.profile_filter_all), getString(R.string.profile_mode_melee),
			getString(R.string.profile_mode_lan), getString(R.string.profile_mode_custom),
			getString(R.string.profile_mode_campaign) };
		final float headH = d(112, 52);
		place(listPanel, dropdown(filters, this.filter, true, headH, d(40, 22), choice -> {
			this.filter = choice;
			rebuild.run();
		}), inset, inset, d(860, 340), headH);
		label(listPanel, Integer.toString(shown.size()), d(44, 22), text2, listW - inset - d(240, 100) - d(8, 4),
				inset + (headH / 2), d(240, 100), RIGHT);

		final float listTop = headH + d(24, 10);
		final FrameLayout body = scrolled(listPanel, listW, panelH, listTop);
		final float inner = listW - (2 * inset);
		final float rowH = d(100, 44);
		final float pitch = d(112, 49);
		final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT);
		final String[] races = glueList(RACES, 0);
		final int shownCount = Math.min(LISTED, shown.size());
		if (shownCount == 0) {
			label(body, "–", d(44, 22), text2, d(24, 10), rowH / 2, inner, LEFT);
		}
		// None of its rows is ever chosen.
		final RowList list = new RowList(this.activity, (row, chosen) -> {
		});
		for (int i = 0; i < shownCount; i++) {
			final ProfileGame game = shown.get(i);
			final boolean newest = i == 0;
			// Every row begins where it would among all of them, however the heights are rounded.
			list.add(px((i + 1) * pitch) - px(i * pitch), () -> matchRow(game, newest, inner, dateFormat, races));
		}
		list.rowsAdded();
		place(body, list, 0, 0, inner, -1);
		endAt(body, (rowH / 2) + (Math.max(1, shownCount) * pitch) + d(20, 8));

		// The statistics by kind of game, which also pick the filter, and by race for the games the filter shows.
		final float rightX = listW + gap;
		final float rightW = b.contentW - rightX;
		final FrameLayout statsPanel = framed(content, rightX, top, rightW, panelH);
		final FrameLayout stats = scrolled(statsPanel, rightW, panelH);
		final float w = rightW - (2 * inset);
		sectionHeader(stats, getString(R.string.profile_statistics), 0, d(8, 2), w, d(70, 32), d(44, 20));
		final float colW = d(84, 50);
		final float headY = d(124, 52);
		final float size = d(32, 17);
		final String[] titles = { getString(R.string.profile_games), getString(R.string.profile_wins),
			getString(R.string.profile_win_percent) };
		final float pctW = colW * 1.5f;
		final float[] ends = { w - pctW - colW, w - pctW, w };
		final float[] widths = { colW, colW, pctW };
		for (int c = 0; c < titles.length; c++) {
			// The heading may reach over the empty room to its left, so that it is never cut.
			label(stats, titles[c], size, text2, ends[c] - (widths[c] * 1.5f), headY, widths[c] * 1.5f, RIGHT);
		}
		final String[] modes = { getString(R.string.profile_mode_melee_ai), getString(R.string.profile_mode_lan),
			getString(R.string.profile_mode_custom), getString(R.string.profile_mode_campaign) };
		final int[] kinds = { MELEE, LAN, CUSTOM, CAMPAIGN };
		final float statH = d(84, 38);
		final float statPitch = d(100, 44);
		float sy = headY + d(80, 36);
		for (int i = 0; i < modes.length; i++) {
			final int[] count = count(null, kinds[i]);
			if (this.filter == kinds[i]) {
				gold(stats, 0, sy - (statH / 2), w, statH);
			}
			final TextView nameView = label(stats, modes[i], d(38, 20), text, d(14, 6), sy,
					w - (3.5f * colW) - d(24, 8), LEFT);
			statRow(stats, count, w, colW, sy, d(38, 20), text, gold);
			final int kind = kinds[i];
			final View hit = new View(this.activity);
			onTap(hit, false, v -> {
				this.filter = this.filter == kind ? ALL : kind;
				rebuild.run();
			});
			if (count[2] > 0) {
				hint(hit, getString(R.string.profile_match_tie) + ": " + count[2]);
			}
			place(stats, hit, 0, sy - (statH / 2), w, statH);
			nameView.setContentDescription(modes[i]);
			sy += statPitch;
		}
		final View line = new View(this.activity);
		line.setBackgroundColor(android.graphics.Color.argb(0x33, 0xFF, 0xFF, 0xFF));
		place(stats, line, 0, sy - (statPitch / 2) + d(10, 4), w, 2);
		sy += d(30, 12);
		final int[] order = { 1, 2, 3, 4, 0 };
		final float icon = d(60, 28);
		for (final int race : order) {
			final int[] count = count(this.filter, race);
			place(stats, picture(SkinArt.raceIcon(race), ImageView.ScaleType.FIT_CENTER), d(14, 6), sy - (icon / 2), icon,
					icon);
			final float raceNameX = d(100, 44);
			final TextView raceName = label(stats, LauncherKit.glueText(races[race]), d(38, 20), text, raceNameX, sy,
					w - (3.5f * colW) - raceNameX - d(8, 4), LEFT);
			statRow(stats, count, w, colW, sy, d(38, 20), text, gold);
			if (count[2] > 0) {
				hint(raceName, getString(R.string.profile_match_tie) + ": " + count[2]);
			}
			sy += statPitch;
		}
		endAt(stats, sy + d(20, 8));
	}

	private View matchRow(final ProfileGame game, final boolean newest, final float inner,
			final SimpleDateFormat dateFormat, final String[] races) {
		final int text2 = this.activity.art.text2();
		final float rowH = d(100, 44);
		final float cy = rowH / 2;
		final FrameLayout row = new FrameLayout(this.activity);
		// The newest game, the first row, has the gold frame.
		rowBack(row, 0, 0, inner, rowH, newest);
		final View open = new View(this.activity);
		onTap(open, false, v -> showDetail(game));
		place(row, open, 0, 0, inner, rowH);

		final float mark = d(68, 32);
		place(row, resultMark(game.result, mark), d(20, 8), cy - (mark / 2), mark, mark);
		final float raceIcon = d(64, 30);
		if ((game.race >= 0) && (game.race < RACES.length)) {
			final ImageView race = picture(SkinArt.raceIcon(game.race), ImageView.ScaleType.FIT_CENTER);
			race.setContentDescription(LauncherKit.glueText(races[game.race]));
			place(row, race, d(112, 50), cy - (raceIcon / 2), raceIcon, raceIcon);
		}
		final float nameX = d(204, 88);
		final float modeX = d(660, 250);
		final TextView name = label(row, matchName(game), d(40, 20), this.activity.art.text(), nameX, cy,
				modeX - nameX - d(12, 4), LEFT);
		label(row, modeName(game), d(36, 19), text2, modeX, cy, d(200, 90), LEFT);
		final float dateX = d(880, 352);
		final TextView date = label(row, game.time > 0 ? dateFormat.format(new Date(game.time)) : "–", d(34, 18),
				text2, dateX, cy, d(330, 190), LEFT);
		onTap(date, false, v -> showDetail(game));
		if (game.time > 0) {
			hint(date, dateFormat.format(new Date(game.time)));
		}
		final float xpW = d(180, 86);
		final TextView xp = label(row, xpText(game), d(36, 19), game.xp > 0 ? this.activity.art.gold() : text2,
				inner - xpW - d(20, 8), cy, xpW, RIGHT);
		onTap(xp, false, v -> showDetail(game));
		final String why = xpTip(game);
		if (why != null) {
			hint(xp, why);
		}
		name.setContentDescription(name.getText());
		return row;
	}

	/** Games, wins and the share of wins of a row of the statistics, in three columns ending at {@code w}. */
	private void statRow(final FrameLayout body, final int[] count, final float w, final float colW, final float cy,
			final float size, final int text, final int gold) {
		final float pctW = colW * 1.5f;
		label(body, Integer.toString(count[0]), size, text, w - pctW - (2 * colW), cy, colW, RIGHT);
		label(body, Integer.toString(count[1]), size, gold, w - pctW - colW, cy, colW, RIGHT);
		final int decided = count[0] - count[2];
		label(body, decided > 0 ? Math.round((count[1] * 100f) / decided) + " %" : "–", size, text, w - pctW, cy, pctW,
				RIGHT);
	}

	/** Games and wins of the games a filter keeps, or of a race among the games the chosen filter keeps. */
	private int[] count(final Integer filter, final int kindOrRace) {
		return ProfileLogic.count(this.data.games, filter == null ? null : kindOrRace, filter == null ? kindOrRace : filter);
	}

	String modeName(final ProfileGame game) {
		if (game.campaign()) {
			return getString(R.string.profile_mode_campaign);
		}
		if (ProfileGame.SOURCE_LAN.equals(game.source)) {
			return getString(R.string.profile_mode_lan);
		}
		return getString(ProfileGame.KIND_CUSTOM.equals(game.kind) ? R.string.profile_mode_custom
				: R.string.profile_mode_melee);
	}

	/** The name a game is listed under: the mission of a campaign game, else the map's name, else its file. */
	CharSequence matchName(final ProfileGame game) {
		if (game.campaign()) {
			final CampaignMission mission = game.customCampaign
					? ProfileLogic.customMissionOf(this.activity.campaigns, game.mapKey)
					: missionOf(game.mapKey);
			if (mission != null) {
				return glueLabel(mission.getMissionName(), mission.getMissionName());
			}
		}
		if (!game.mapName.isEmpty()) {
			return LauncherKit.glueText(game.mapName);
		}
		if (game.campaign() || game.mapKey.isEmpty()) {
			return "–";
		}
		String file = game.mapKey.replace('\\', '/');
		file = file.substring(file.lastIndexOf('/') + 1);
		final int dot = file.lastIndexOf('.');
		return dot > 0 ? file.substring(0, dot) : file;
	}

	/** The mission a campaign game's key names, from the campaigns of the game data; null when it names none. */
	private CampaignMission missionOf(final String mapKey) {
		return ProfileLogic.missionOf(this.activity.campaigns == null ? null : this.activity.campaigns.catalog, mapKey);
	}

	String xpText(final ProfileGame game) {
		if (game.xp < 0) {
			return "–";
		}
		return game.xp > 0 ? getString(R.string.profile_xp_gain, (int) game.xp) : "0 XP";
	}

	/** Why a game gave no experience, as far as the log tells; null when it gave some or the reason is not told. */
	private String noXpReason(final ProfileGame game) {
		switch (ProfileLogic.noXpReason(game)) {
		case ProfileLogic.NO_XP_CHEAT:
			return getString(R.string.profile_tip_xp_cheat);
		case ProfileLogic.NO_XP_SHORT:
			return getString(R.string.profile_tip_xp_short);
		case ProfileLogic.NO_XP_AWAY:
			return getString(R.string.profile_tip_xp_away);
		default:
			return null;
		}
	}

	/** The tip of a game's experience: how it was made of the factors, or why it is none. */
	String xpTip(final ProfileGame game) {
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
			tip.append('\n').append(getString(R.string.profile_xp_mission, number(parts[0])));
			tip.append('\n').append(getString(R.string.profile_xp_difficulty, number(parts[1])));
			tip.append('\n').append(getString(R.string.profile_xp_performance, factor(parts[2])));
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
		tip.append('\n').append(getString(R.string.profile_xp_result, resultName(game), number(parts[0])));
		tip.append('\n').append(getString(R.string.profile_xp_length, factor(parts[1])));
		tip.append('\n').append(getString(R.string.profile_xp_opponents, factor(parts[2])));
		if (parts[3] != 1.0) {
			tip.append('\n').append(getString(R.string.profile_xp_custom, factor(parts[3])));
		}
		if (parts[4] != 1.0) {
			tip.append('\n').append(getString(R.string.profile_xp_daily, factor(parts[4])));
		}
		return tip.toString();
	}

	/** A factor with up to two decimals. */
	private static String factor(final double value) {
		return number(Math.round(value * 100) / 100.0);
	}

	private CharSequence resultName(final ProfileGame game) {
		switch (game.result) {
		case "victory":
			return glueLabel("VICTORY");
		case "defeat":
			return glueLabel("DEFEAT");
		case "tie":
			return getString(R.string.profile_match_tie);
		case "quit":
			return glueLabel("KEY_QUIT");
		default:
			return "–";
		}
	}

	// ---- the card of one game ----

	private void showDetail(final ProfileGame game) {
		final LauncherBoard b = this.activity.board;
		final float w = d(1900, 1180);
		// A game with the doing of its score screen has two more lines to show.
		final float h = game.heroesKilled >= 0 ? d(1580, 690) : d(1260, 660);
		final FrameLayout box = this.activity.dialogs.dialogBox(w, h);
		if (box == null) {
			return;
		}
		final int text = this.activity.art.text();
		final int text2 = this.activity.art.text2();
		final int gold = this.activity.art.gold();
		final float inset = d(64, 30);
		final float inner = w - (2 * inset);
		// The classic dialog background lets the page under it show through; the card's text needs a dark ground.
		final View ground = new View(this.activity);
		ground.setBackgroundColor(android.graphics.Color.argb(0xF2, 0x04, 0x05, 0x0A));
		final float edge = d(24, 14);
		place(box, ground, edge, edge, w - (2 * edge), h - (2 * edge));
		final float mark = d(130, 64);
		place(box, resultMark(game.result, mark), inset, inset, mark, mark);
		final float headX = inset + mark + d(34, 16);
		label(box, resultName(game), d(80, 38), gold, headX, inset + d(36, 18), inner - mark - d(300, 160), LEFT);
		final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT);
		final StringBuilder facts = new StringBuilder(matchName(game)).append(" · ").append(modeName(game));
		if (game.time > 0) {
			facts.append(" · ").append(dateFormat.format(new Date(game.time)));
		}
		label(box, facts, d(38, 19), text2, headX, inset + d(100, 48), w - headX - inset, LEFT);
		if (game.seconds >= 0) {
			label(box, CampaignChoice.elapsed(game.seconds), d(64, 32), text, w - inset - d(300, 150), inset + d(36, 18),
					d(300, 150), RIGHT);
		}

		final float bodyY = inset + mark + d(30, 12);
		final float buttonY = h - inset - actionH(b.buttonH);
		final float bodyH = buttonY - bodyY - d(24, 10);
		final ScrollView scroll = new LauncherScroll(this.activity);
		scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
		final FrameLayout body = new FrameLayout(this.activity);
		scroll.addView(body, new FrameLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT));
		place(box, scroll, inset, bodyY, inner, bodyH);

		final float rowSize = d(44, 22);
		final float pitch = d(84, 40);
		final float headH = d(70, 32);
		final String[] races = glueList(RACES, 0);
		float y = 0;
		if (!game.others.isEmpty()) {
			sectionHeader(body, glue("PLAYERS"), 0, y, inner, headH, d(44, 20));
			y += headH + (pitch / 2) + d(6, 2);
			final float icon = d(64, 30);
			final float raceX = inner * 0.62f;
			playerRow(body, game.race, this.data.name, races, y, icon, rowSize, inner, raceX, text, text2, game.color,
					pitch);
			if (game.team >= 0) {
				label(body, getString(R.string.profile_team, game.team + 1), rowSize * 0.85f, text2,
						inner - d(260, 120), y, d(260, 120), RIGHT);
			}
			y += pitch;
			for (final GameResult.Opponent other : game.others) {
				final String name = GameResult.Opponent.HUMAN.equals(other.controller) ? glue("PLAYER")
						: glue("easy".equals(GameResult.Opponent.difficultyName(other.difficulty)) ? "COMPUTER_NEWBIE"
								: "insane".equals(other.difficulty) ? "COMPUTER_INSANE" : "COMPUTER_NORMAL");
				playerRow(body, other.race, name, races, y, icon, rowSize, inner, raceX, text, text2, other.color, pitch);
				label(body, getString(R.string.profile_team, other.team + 1), rowSize * 0.85f, text2, inner - d(260, 120), y,
						d(260, 120), RIGHT);
				y += pitch;
			}
			y += (pitch / 2) - d(6, 2);
		}
		if (game.totalScore >= 0) {
			sectionHeader(body, glue("SCORE"), 0, y, inner, headH, d(44, 20));
			y += headH + (pitch / 2) + d(6, 2);
			final float valueW = d(300, 140);
			final String[] names = { glue("SCORE_TAB_HEROES"), glue("SCORE_TAB_UNITS"),
				getString(R.string.profile_match_resources), getString(R.string.profile_match_total) };
			final int[] values = { game.heroScore, game.unitScore, game.resourceScore, game.totalScore };
			// Killed / Razed and Built / Trained of each row, where the log has them (older games do not).
			final int[][] doing = { { game.heroesKilled, -1 }, { game.unitsKilled, game.unitsTrained },
				{ game.structuresRazed, game.structuresBuilt } };
			final boolean hasDoing = game.heroesKilled >= 0;
			final float colW = d(300, 130);
			final float killedX = inner * 0.62f + d(40, 10);
			final float builtX = killedX + colW + d(10, 4);
			if (hasDoing) {
				final float small = rowSize * 0.72f;
				label(body, glue("SCORE"), small, text2, inner * 0.62f - valueW, y, valueW, RIGHT);
				label(body, getString(R.string.profile_match_killed_razed), small, text2, killedX, y, colW, CENTRE);
				label(body, getString(R.string.profile_match_built_trained), small, text2, builtX, y, colW, CENTRE);
				y += pitch * 0.7f;
			}
			final int rows = hasDoing ? 5 : names.length;
			for (int row = 0; row < rows; row++) {
				// With the doing columns the rows are Heroes, Units, Structures, Resources, Total.
				final int i = !hasDoing ? row : row <= 1 ? row : row == 2 ? -1 : row - 1;
				if ((i >= 0) && (values[i] < 0)) {
					continue;
				}
				if (i < 0) {
					label(body, getString(R.string.profile_match_structures), rowSize, gold, d(14, 6), y,
							inner * 0.5f, LEFT);
					doingCells(body, doing[2], rowSize, text, killedX, builtX, colW, y);
					y += pitch * 0.82f;
					continue;
				}
				label(body, LauncherKit.glueText(names[i]), rowSize, gold, d(14, 6), y, inner * 0.5f, LEFT);
				label(body, LauncherNumbers.whole(values[i]), rowSize, text, inner * 0.62f - valueW, y, valueW, RIGHT);
				if (hasDoing && (i <= 1)) {
					doingCells(body, doing[i], rowSize, text, killedX, builtX, colW, y);
				}
				if ((i == names.length - 1) && (game.xp >= 0)) {
					final TextView xp = label(body, xpText(game), rowSize, game.xp > 0 ? gold : text2, inner - d(260, 120),
							y, d(260, 120), RIGHT);
					final String why = xpTip(game);
					if (why != null) {
						hint(xp, why);
					}
				}
				y += pitch * 0.82f;
			}
		}
		else if (game.xp >= 0) {
			final TextView xp = label(body, xpText(game), rowSize, game.xp > 0 ? gold : text2, 0, y + (pitch / 2), inner,
					RIGHT);
			final String why = xpTip(game);
			if (why != null) {
				hint(xp, why);
			}
			y += pitch;
		}
		endAt(body, y + d(10, 4));

		final float buttonW = d(520, 300);
		final LauncherKit.GlueButton view = actionButton(glueLabel("KEY_VIEW_REPLAY"), b.buttonH, b.buttonText, v -> {
			final com.etheller.warsmash.launcher.GameCatalog.ReplayEntry entry = replayOf(game);
			if (entry != null) {
				this.activity.dialogs.closeDialog();
				this.activity.replayPage.play(entry, LauncherActivity.PAGE_PROFILE_MATCHES);
			}
		});
		view.setEnabled(false);
		place(box, view, inset, buttonY, buttonW, actionH(b.buttonH));
		place(box, actionButton(glueLabel("OK", getString(R.string.game_ok)), b.buttonH, b.buttonText,
				v -> this.activity.dialogs.closeDialog()), w - inset - d(400, 240), buttonY, d(400, 240),
				actionH(b.buttonH));
		withReplays(() -> {
			final com.etheller.warsmash.launcher.GameCatalog.ReplayEntry entry = replayOf(game);
			view.setEnabled((entry != null) && (entry.playable() || entry.canTryAnyway()));
		}, view);
	}

	private void doingCells(final FrameLayout body, final int[] cells, final float size,
			final int text, final float killedX, final float builtX, final float colW, final float y) {
		if (cells[0] >= 0) {
			label(body, LauncherNumbers.whole(cells[0]), size, text, killedX, y, colW, CENTRE);
		}
		if (cells[1] >= 0) {
			label(body, LauncherNumbers.whole(cells[1]), size, text, builtX, y, colW, CENTRE);
		}
	}

	/** One player of the card: the race's picture, the name and the race. */
	private void playerRow(final FrameLayout body, final int race, final String name, final String[] races, final float y,
			final float icon, final float size, final float inner, final float raceX, final int text, final int text2,
			final int color, final float pitch) {
		if ((color >= 0) && (color < com.etheller.warsmash.launcher.CustomGame.PLAYER_COLORS.length)) {
			final View bar = new View(this.activity);
			bar.setBackgroundColor(com.etheller.warsmash.launcher.CustomGame.PLAYER_COLORS[color]);
			place(body, bar, 0, y - (pitch * 0.4f), d(10, 5), pitch * 0.8f);
		}
		if ((race >= 0) && (race < RACES.length)) {
			place(body, picture(SkinArt.raceIcon(race), ImageView.ScaleType.FIT_CENTER), d(14, 6), y - (icon / 2), icon,
					icon);
			label(body, LauncherKit.glueText(races[race]), size, text2, raceX, y, inner - raceX, LEFT);
		}
		label(body, LauncherKit.glueText(name), size, text, d(14, 6) + icon + d(24, 10), y, raceX - icon - d(48, 20),
				LEFT);
	}

	/**
	 * Reads the replays once (the card's View Replay needs them) and runs {@code done} when they are there, unless the
	 * view it belongs to is gone by then.
	 */
	private void withReplays(final Runnable done, final View owner) {
		if (this.replays != null) {
			done.run();
			return;
		}
		if (this.reading) {
			owner.postDelayed(() -> {
				if (owner.isAttachedToWindow()) {
					withReplays(done, owner);
				}
			}, 200);
			return;
		}
		this.reading = true;
		this.activity.catalog.replays(found -> {
			this.reading = false;
			this.replays = found == null ? new ArrayList<>() : found;
			if (owner.isAttachedToWindow()) {
				done.run();
			}
		});
	}

	/** The replay of a game, see {@link ProfileLogic#replayOf}. */
	private com.etheller.warsmash.launcher.GameCatalog.ReplayEntry replayOf(final ProfileGame game) {
		return ProfileLogic.replayOf(game, this.replays);
	}
}
