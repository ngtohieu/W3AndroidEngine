package com.etheller.warsmash.android;

import static com.etheller.warsmash.launcher.CustomGame.COLOR_NAMES;
import static com.etheller.warsmash.launcher.CustomGame.OPTION_SHOWN;
import static com.etheller.warsmash.launcher.CustomGame.PLAYER_COLORS;
import static com.etheller.warsmash.launcher.CustomGame.RACES;
import static com.etheller.warsmash.launcher.CustomGame.SLOT_HIDDEN;
import static com.etheller.warsmash.launcher.CustomGame.SLOT_TYPES;
import static com.etheller.warsmash.launcher.CustomGame.SLOT_YOU;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_LAUNCH_RACE;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_MAP;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_MAP_FOLDER;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_OPTIONS;

import java.io.File;
import java.util.List;

import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.etheller.warsmash.launcher.CampaignChoice;
import com.etheller.warsmash.launcher.CustomContent;
import com.etheller.warsmash.launcher.CustomGame;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.MapFolders;
import com.etheller.warsmash.launcher.MapIssue;
import com.etheller.warsmash.launcher.MapListCache;
import com.etheller.warsmash.launcher.MapSections;
import com.etheller.warsmash.launcher.SkinArt;

/** Custom Game: the maps of the game data, the chosen map's slots and its advanced options. */
final class CustomGamePage extends LauncherViews {
	private List<GameCatalog.MapEntry> maps;
	private GameCatalog.MapDetails mapDetails;
	/** The custom game's choices for the shown map. */
	private final CustomGame lobby = new CustomGame();

	/** The player's content folder, whose imported maps can be deleted. */
	private File customFolder;

	/** The rows of the map list below the import row, made again when another folder is opened. */
	private RowList folderList;
	private float listRowW;
	private float listRowH;

	private FrameLayout customRight;
	/** The tablet's Start game; on the phone Play stands in the map's frame and is made with it. */
	private LauncherKit.GlueButton customStart;

	CustomGamePage(final LauncherActivity activity) {
		super(activity);
	}

	private String chosenMap() {
		return CampaignChoice.chosenMap(this.activity.preferences.getString(KEY_MAP, null), this.maps);
	}

	private boolean[] advancedOptions() {
		return CustomGame.advancedOptions(this.activity.preferences.getString(KEY_OPTIONS, null));
	}

	void showCustom() {
		if (this.maps == null) {
			final int generation = loadingPage(LauncherActivity.RAIL_CUSTOM, LauncherActivity.PAGE_CUSTOM);
			this.activity.catalog.maps(found -> {
				if (generation != this.activity.generation) {
					return;
				}
				if (found == null) {
					unreadable();
					return;
				}
				this.maps = found;
				showCustom();
			});
			return;
		}
		final LauncherBoard b = this.activity.board;
		final boolean t = b.tablet;
		this.lobby.advanced = advancedOptions();
		final FrameLayout view = this.activity.homePage.shell(LauncherActivity.RAIL_CUSTOM);
		// The list spans the whole free height; the tablet's right side keeps Start game's row below it.
		final float fullH = b.contentH + b.fullExtra();
		final FrameLayout content = content(view, b.fullExtra());
		final float listW = t ? 620 : 420;
		final float rowH = t ? 112 : 96;
		final float frame = b.pageInset;
		final FrameLayout listPanel = framed(content, 0, 0, listW, fullH);
		final float rowW = listW - (2 * frame);
		final float listTop = frame + mapFilterHeight();
		mapFilterBar(listPanel, this.maps, frame, frame, rowW, () -> {
			fillMapList();
			toTop(this.folderList);
		});
		final LinearLayout rows = scrollList(listPanel, frame, listTop, rowW, fullH - frame - listTop);
		final String chosen = chosenMap();
		this.customFolder = this.activity.customContent.folder();
		rows.addView(importRow(rowW, rowH), new LinearLayout.LayoutParams(MATCH, px(rowH)));
		rows.addView(getMapsRow(rowW, rowH), new LinearLayout.LayoutParams(MATCH, px(rowH)));
		final List<MapListCache.Skipped> skipped = this.activity.catalog.skippedMaps();
		this.folderList = longList(rows);
		this.listRowW = rowW;
		this.listRowH = rowH;
		fillMapList();
		if (this.maps.isEmpty() && skipped.isEmpty()) {
			// Under the rows that import and get maps, which an empty list has too.
			final TextView none = text(getString(R.string.game_no_maps), b.body, this.activity.art.text2());
			none.setSingleLine(false);
			none.setEllipsize(null);
			none.setPadding(px(8), px(rowH * 0.25f), px(8), 0);
			rows.addView(none, new LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT));
		}
		final float rightX = t ? 656 : 430;
		this.customRight = new FrameLayout(this.activity);
		place(content, this.customRight, rightX, 0, b.contentW - rightX, t ? b.contentH : fullH);
		if (t) {
			this.customStart = action(view, 2, glueLabel("KEY_START_GAME"), v -> startCustom());
			this.customStart.setEnabled(false);
		}
		else {
			this.customStart = null;
		}
		this.activity.setPage(view, LauncherActivity.PAGE_CUSTOM);
		if (chosen != null) {
			loadMapDetails(chosen);
		}
		refresh();
	}

	/**
	 * The open folder of the map list: the way down to it, the way up, its folders, its maps, then the files of it that
	 * are not maps. The folder is kept for the next visit.
	 */
	private void fillMapList() {
		this.folderList.reveal(fillFolderList(this.folderList, this.activity.catalog.mapFolders(), KEY_MAP_FOLDER,
				this::chosenMap, this.listRowH, entry -> mapRow(entry, this.listRowW, this.listRowH), entry -> {
					this.activity.preferences.edit().putString(KEY_MAP, entry.path).apply();
					loadMapDetails(entry.path);
				}, left -> skippedRow(left, this.listRowW, this.listRowH)));
	}

	/** The list is read again the next time the page is shown, as after a map was added. */
	void forget() {
		this.maps = null;
	}

	/** Draws the shown page again when the map files changed since it was drawn, with its folder and map kept. */
	void refresh() {
		if (this.maps == null) {
			return;
		}
		final int generation = this.activity.generation;
		this.activity.catalog.maps(found -> {
			// The catalog answers with the very same list while the files are the same.
			if ((generation != this.activity.generation) || this.activity.launching || (found == null)
					|| (found == this.maps)) {
				return;
			}
			this.maps = found;
			showCustom();
		});
	}

	/** The first row of the list: tapping it picks a map file to copy into the custom maps. */
	private View importRow(final float w, final float rowH) {
		final LinearLayout row = new LinearLayout(this.activity);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.setPadding(px(6), 0, px(8), 0);
		final float line = Math.min(rowH * 0.86f, 84);
		final String label = getString(R.string.game_import_map);
		final TextView title = fitWidth(text(label, line * 0.56f, this.activity.art.gold()), 0.6f);
		final LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0,
				ViewGroup.LayoutParams.WRAP_CONTENT, 1);
		titleParams.leftMargin = px(18);
		row.addView(title, titleParams);
		row.setContentDescription(label);
		onTap(row, false, v -> this.activity.customContent.chooseMap());
		return row;
	}

	/** The second row of the list: the way to the map sites. */
	private View getMapsRow(final float w, final float rowH) {
		final LinearLayout row = new LinearLayout(this.activity);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.setPadding(px(6), 0, px(8), 0);
		final float line = Math.min(rowH * 0.86f, 84);
		final String label = getString(R.string.game_get_maps);
		final TextView title = fitWidth(text(label, line * 0.56f, this.activity.art.gold()), 0.6f);
		final LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0,
				ViewGroup.LayoutParams.WRAP_CONTENT, 1);
		titleParams.leftMargin = px(18);
		row.addView(title, titleParams);
		row.setContentDescription(label);
		onTap(row, false, v -> this.activity.mapsPage.open());
		return row;
	}

	/** A file of the player's own map folders that is not listed: its name and why. */
	private View skippedRow(final MapListCache.Skipped left, final float w, final float rowH) {
		final LinearLayout row = new LinearLayout(this.activity);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.setPadding(px(6), 0, px(8), 0);
		final float line = Math.min(rowH * 0.86f, 84);
		final String file = MapSections.fileName(left.path);
		final String reason = getString(left.problem == MapListCache.Problem.UNREADABLE
				? R.string.game_map_problem_unreadable
				: R.string.game_map_problem_information);
		final float icon = line * 0.82f;
		// The "!" stands where a map's number of players is, as in the engine menu.
		final TextView mark = text("!", icon * 0.5f, this.activity.art.gold());
		mark.setGravity(Gravity.CENTER);
		row.addView(mark, new LinearLayout.LayoutParams(px(icon), px(icon)));
		addWithReason(row, file, reason, reason, line);
		row.setContentDescription(file + ", " + reason);
		return row;
	}

	/** The name and, on a line of its own, why the map cannot be played; a long press shows both whole. */
	private void addWithReason(final LinearLayout row, final CharSequence name, final String reason, final String whole,
			final float line) {
		final LinearLayout texts = new LinearLayout(this.activity);
		texts.setOrientation(LinearLayout.VERTICAL);
		texts.addView(fitWidth(text(name, line * 0.46f, this.activity.art.text2()), 0.7f),
				new LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT));
		texts.addView(fitWidth(text(reason, line * 0.32f, this.activity.art.text2()), 0.7f),
				new LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT));
		final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
		params.leftMargin = px(18);
		row.addView(texts, params);
		row.setOnLongClickListener(v -> {
			showHint(v, name + "\n" + whole);
			return true;
		});
	}

	/** A map of the list: its kind of map, the number of players and the name, cut to the list's width. */
	private View mapRow(final GameCatalog.MapEntry entry, final float w, final float rowH) {
		final boolean t = this.activity.board.tablet;
		final LinearLayout row = new LinearLayout(this.activity);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.setPadding(px(6), 0, px(8), 0);
		final float line = Math.min(rowH * 0.86f, 84);
		final float icon = line * 0.82f;
		// The number of players stands in the map icon, as the original list draws it.
		final FrameLayout mark = new FrameLayout(this.activity);
		mark.addView(image(entry.melee ? SkinArt.ICON_MELEE : SkinArt.ICON_UMS, ImageView.ScaleType.FIT_CENTER),
				new FrameLayout.LayoutParams(MATCH, MATCH));
		final TextView players = text(Integer.toString(entry.players), icon * 0.5f, this.activity.art.gold());
		players.setGravity(Gravity.CENTER);
		mark.addView(players, new FrameLayout.LayoutParams(MATCH, MATCH));
		row.addView(mark, new LinearLayout.LayoutParams(px(icon), px(icon)));
		final CharSequence name = LauncherKit.glueText(entry.label);
		final boolean playable = entry.issue == MapIssue.NONE;
		if (playable) {
			final TextView title = fitWidth(text(name, line * 0.56f, this.activity.art.text()), 0.7f);
			final LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0,
					ViewGroup.LayoutParams.WRAP_CONTENT, 1);
			titleParams.leftMargin = px(18);
			row.addView(title, titleParams);
		}
		else {
			// A map the engine cannot play stays in the list, greyed, with the reason under its name.
			addWithReason(row, name, issueText(entry.issue, true), issueText(entry.issue, false), line);
		}
		if (CustomContent.importedMap(this.customFolder, entry.path) != null) {
			final float deleteSize = rowH * (t ? 0.5f : 0.56f);
			final LinearLayout.LayoutParams deleteParams = new LinearLayout.LayoutParams(px(deleteSize), px(deleteSize));
			deleteParams.leftMargin = px(t ? 20 : 10);
			row.addView(rowDelete(deleteSize, glue("DELETE") + " " + name, v -> askDeleteMap(entry)), deleteParams);
		}
		row.setContentDescription(playable ? name : name + ", " + issueText(entry.issue, false));
		return row;
	}

	private void askDeleteMap(final GameCatalog.MapEntry entry) {
		final File file = CustomContent.importedMap(this.customFolder, entry.path);
		if (file == null) {
			refresh();
			return;
		}
		// Destructive: No comes first and is the plain way out.
		this.activity.dialogs.showQuestion(getString(R.string.game_delete_map, LauncherKit.glueText(entry.label)), null,
				new CharSequence[] { glueLabel("NO", getString(R.string.game_no)),
					glueLabel("YES", getString(R.string.game_yes)) },
				new Runnable[] { null, () -> {
					LauncherDisk.WORK.run(() -> {
						final boolean deleted = CustomContent.deleteMap(file);
						if (!deleted) {
							Log.w(LauncherActivity.TAG, "Unable to delete " + file);
						}
						return deleted;
					}, deleted -> {
						if (Boolean.TRUE.equals(deleted)) {
							mapDeleted(entry.path);
						}
						else {
							this.activity.dialogs.showMessage(getString(R.string.game_delete_failed, file.getName()), null);
						}
					});
				} });
	}

	private void mapDeleted(final String path) {
		this.activity.preferences.edit()
				.putString(KEY_MAP, this.maps == null ? null : MapFolders.chosenAfter(this.maps, path, chosenMap()))
				.putString(KEY_MAP_FOLDER, MapFolders.idOf(path)).remove(CustomGame.slotsKey(path)).apply();
		if (this.activity.shown == LauncherActivity.PAGE_CUSTOM) {
			refresh();
		}
	}

	/** The map chosen is not the file its page was read with: it is started as it is now, or told to be gone. */
	void launchAnew(final boolean gone) {
		if (gone) {
			forget();
			if (this.activity.shown == LauncherActivity.PAGE_CUSTOM) {
				showCustom();
			}
			this.activity.dialogs.showMessage(getString(R.string.game_not_started), issueText(MapIssue.MISSING, false));
		}
		else if (this.activity.shown == LauncherActivity.PAGE_CUSTOM) {
			loadMapDetails(chosenMap(), this::startCustom);
		}
	}

	private void loadMapDetails(final String path) {
		loadMapDetails(path, null);
	}

	/** @param read runs once the map's page is filled in; may be null */
	private void loadMapDetails(final String path, final Runnable read) {
		this.mapDetails = null;
		if (this.customStart != null) {
			this.customStart.setEnabled(false);
		}
		this.customRight.removeAllViews();
		place(this.customRight, text(getString(R.string.game_loading_list), this.activity.board.body,
				this.activity.art.text2()), 0, 0,
				-1, -1);
		final int generation = this.activity.generation;
		this.activity.catalog.mapDetails(path, details -> {
			if ((generation != this.activity.generation) || !path.equals(chosenMap())) {
				return;
			}
			this.customRight.removeAllViews();
			if (details == null) {
				final TextView failed = text(getString(R.string.game_unreadable), this.activity.board.body, ERROR);
				place(this.customRight, failed, 0, 0, -1, -1);
				// It may have gone since the list was read.
				refresh();
				return;
			}
			this.mapDetails = details;
			this.lobby.chooseSlots(details);
			this.lobby.restoreSlots(details,
					this.activity.preferences.getString(CustomGame.slotsKey(details.path), null));
			fillMapDetails(details);
			if (this.customStart != null) {
				this.customStart.setEnabled(true);
			}
			if (read != null) {
				read.run();
			}
		});
	}

	private void fillMapDetails(final GameCatalog.MapDetails details) {
		final LauncherBoard b = this.activity.board;
		final boolean t = b.tablet;
		final FrameLayout right = this.customRight;
		final float frame = b.pageInset;
		final float mapW = t ? 1008 : 738;
		final float mapH = t ? 620 : 120;
		final FrameLayout map = framed(right, 0, 0, mapW, mapH);
		final float picture = t ? 400 : mapH - (2 * frame);
		final ImageView minimap = new ImageView(this.activity);
		minimap.setScaleType(ImageView.ScaleType.FIT_XY);
		minimap.setBackground(minimapFrame(t ? 8 : 4));
		final int rim = px(t ? 8 : 4);
		minimap.setPadding(rim, rim, rim, rim);
		minimap.setImageBitmap(details.minimap != null ? GameCatalog.bitmap(details.minimap)
				: this.activity.art.bitmap(SkinArt.MINIMAP_UNKNOWN));
		minimap.setContentDescription(LauncherKit.glueText(details.name).toString());
		place(map, minimap, frame, frame, picture, picture);
		final float factsX = frame + picture + (t ? 36 : 14);
		final float factsW = mapW - factsX - frame;
		final CharSequence suggested = glueLabel("COLON_SUGGESTED_PLAYERS");
		final CharSequence size = glueLabel("COLON_MAP_SIZE");
		final CharSequence tileset = glueLabel("COLON_TILESET");
		if (t) {
			place(map, text(mapTitle(details), 42, this.activity.art.text()), factsX, frame, factsW, -1);
			final CharSequence[][] facts = { { suggested, LauncherKit.glueText(details.suggested) },
				{ size, details.size }, { tileset, details.tileset } };
			final float labelW = 270;
			for (int i = 0; i < facts.length; i++) {
				final float y = frame + 76 + (i * 46);
				place(map, text(facts[i][0], 30, this.activity.art.gold()), factsX, y, labelW, -1);
				place(map, fitWidth(text(facts[i][1], 30, this.activity.art.text()), 0.7f), factsX + labelW + 10, y,
						factsW - labelW - 10, -1);
			}
			final float descriptionY = frame + 76 + (3 * 46) + 20;
			final TextView description = lines(LauncherKit.glueText(details.description), 27, this.activity.art.text2(),
					6);
			place(map, description, factsX, descriptionY, factsW, mapH - frame - descriptionY);
			addAdvanced(right, 1044, 0, 500, 620);
		}
		else {
			// Advanced and Play stand at the frame's right, where the texts leave room: Play is a green square.
			final float play = picture;
			final float playX = mapW - frame - play;
			final float advancedW = 170;
			final float advancedX = playX - 12 - advancedW;
			final float textW = advancedX - 12 - factsX;
			place(map, fitWidth(text(mapTitle(details), 28, this.activity.art.text()), 0.6f), factsX, frame - 2, textW,
					-1);
			final String line = details.facts(LauncherKit.glueText(details.suggested));
			place(map, fitWidth(text(line, 20, this.activity.art.text()), 0.6f), factsX, frame + 44, textW, -1);
			final float advancedH = 56;
			final LauncherKit.GlueButton advanced = button(getString(R.string.game_advanced), advancedH, 22,
					v -> showAdvancedSheet());
			place(map, advanced, advancedX, frame + ((picture - advancedH) / 2), advancedW, advancedH);
			final LauncherKit.GlueButton start = button("", play, 22, v -> startCustom());
			start.setTone(LauncherKit.GlueButton.TONE_CONFIRM);
			start.setGlyph(LauncherKit.GlueButton.GLYPH_PLAY);
			start.setMain(true);
			start.setContentDescription(LauncherKit.glueText(glue("KEY_START_GAME")).toString());
			place(map, start, playX, frame, play, play);
		}
		final float slotsY = t ? 656 : 130;
		final float slotsW = t ? 1544 : 738;
		final float slotsH = (t ? b.contentH : b.contentH + b.fullExtra()) - slotsY;
		final FrameLayout slots = framed(right, 0, slotsY, slotsW, slotsH);
		final float rowW = slotsW - (2 * frame);
		final float headerH = t ? 56 : 0;
		if (t) {
			final float[] columns = slotColumns(rowW, details);
			final String[] headers = { glue("PLAYER"), glue("COLON_RACE"), glue("TEAM"),
				glue("COLOR") };
			for (int i = 0; i < headers.length; i++) {
				place(slots, text(LauncherKit.glueText(headers[i]).toString().replace(":", ""), 28,
						this.activity.art.gold()),
						frame + columns[2 * i] + 8, frame - 4, columns[(2 * i) + 1], -1);
			}
		}
		final LinearLayout rows = scrollList(slots, frame, frame + headerH, rowW, slotsH - (2 * frame) - headerH);
		for (int i = 0; i < details.slots.size(); i++) {
			if (this.lobby.slotTypes[i] != SLOT_HIDDEN) {
				rows.addView(slotRow(details, i, rowW), new LinearLayout.LayoutParams(MATCH, px(slotRowH())));
			}
		}
	}

	/** The map's name after its number of players, as the original list shows it. */
	private CharSequence mapTitle(final GameCatalog.MapDetails details) {
		final android.text.SpannableStringBuilder title = new android.text.SpannableStringBuilder();
		final int players = CampaignChoice.players(details);
		if (players > 0) {
			title.append(Integer.toString(players),
					new android.text.style.ForegroundColorSpan(this.activity.art.gold()),
					android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE).append(' ');
		}
		return title.append(LauncherKit.glueText(details.name));
	}

	private float slotRowH() {
		return this.activity.board.tablet ? 154 : 96;
	}

	/** Where the slot columns start and how wide they are: player, race, team and colour; a force name needs the room. */
	private float[] slotColumns(final float w, final GameCatalog.MapDetails details) {
		final boolean t = this.activity.board.tablet;
		final float gap = t ? 16 : 6;
		float player = w * (t ? 0.34f : 0.34f);
		float race = w * (t ? 0.22f : 0.26f);
		final float baseTeam = w * (t ? 0.24f : 0.21f);
		float team = baseTeam;
		int longest = 0;
		for (final String name : teamNames(details)) {
			longest = Math.max(longest, name.length());
		}
		// The team's box keeps its name whole at a readable size; the other two columns give up the room it needs.
		final float menuH = t ? 130 : 88;
		final float rim = this.activity.art.reforged() ? Math.max(8, menuH * 0.3f) : Math.max(4, menuH * 0.22f);
		final float room = (rim + 4) + Math.max(rim + 4, Math.min(menuH, 72) * 0.8f);
		final float needed = room + (longest * 0.42f * (t ? 38 : 22));
		team = Math.min(Math.max(team, needed), w * 0.36f);
		player -= (team - baseTeam) / 2;
		race -= (team - baseTeam) / 2;
		// The colour is a square button as high as the menus; what that frees goes to the name, race and team.
		final float color = menuH;
		final float spare = w - player - race - team - (3 * gap) - color;
		player += spare * 0.45f;
		race += spare * 0.3f;
		team += spare * 0.25f;
		return new float[] { 0, player, player + gap, race, player + race + (2 * gap), team,
			player + race + team + (3 * gap), color };
	}

	/** A player slot: who plays it, the race, the team and the colour; fixed settings cannot change. */
	private View slotRow(final GameCatalog.MapDetails details, final int index, final float w) {
		final boolean t = this.activity.board.tablet;
		final GameCatalog.Slot slot = details.slots.get(index);
		final float rowH = slotRowH();
		final float menuH = t ? 130 : 88;
		final float textSize = t ? 38 : 22;
		final float[] columns = slotColumns(w, details);
		final FrameLayout row = new FrameLayout(this.activity);
		final float menuY = t ? 0 : (rowH - menuH) / 2;
		final boolean editable = !CustomGame.fixedSlots(details);
		if (this.lobby.slotTypes[index] == SLOT_YOU) {
			// The player's own slot shows the profile's name; it cannot be changed.
			place(row, dropdown(new String[] { GameCatalog.currentProfile(this.activity) }, 0, true, menuH, textSize,
					null),
					columns[0], menuY, columns[1], menuH);
		}
		else {
			// A user slot also offers the player's own name: choosing it moves the player to this slot (and its team).
			final boolean take = this.lobby.canTake(details, index);
			final String[] types = glueList(SLOT_TYPES, 1);
			final String[] items = take ? java.util.Arrays.copyOf(types, types.length + 1) : types;
			if (take) {
				items[types.length] = GameCatalog.currentProfile(this.activity);
			}
			place(row, dropdown(items, this.lobby.slotTypes[index], CustomGame.typeEditable(details, index), menuH,
					textSize, choice -> {
						if (choice >= types.length) {
							this.lobby.take(details, index);
							this.customRight.removeAllViews();
							fillMapDetails(details);
						}
						else if (this.lobby.setType(details, index, choice)) {
							// The slot's colour was another slot's: it shows the free one it got.
							this.customRight.removeAllViews();
							fillMapDetails(details);
						}
					}), columns[0], menuY, columns[1], menuH);
		}
		place(row, dropdown(glueList(RACES, 0), this.lobby.slotRaces[index],
				CustomGame.raceEditable(details, index), menuH, textSize,
				choice -> this.lobby.slotRaces[index] = choice), columns[2], menuY, columns[3], menuH);
		final String[] teams = teamNames(details);
		final int team = this.lobby.slotTeams[index] >= 0 ? this.lobby.slotTeams[index]
				: CustomGame.defaultTeam(details, index);
		place(row, dropdown(teams, Math.min(team, teams.length - 1), editable, menuH,
				textSize, choice -> this.lobby.slotTeams[index] = choice), columns[4], menuY, columns[5], menuH);
		final String[] colors = glueList(COLOR_NAMES, 0);
		final int color = this.lobby.colorOf(details, index);
		place(row, dropdown(colors, color, editable, menuH, textSize, choice -> this.lobby.slotColors[index] = choice,
				PLAYER_COLORS, () -> this.lobby.takenColors(details, index)), columns[6], menuY, columns[7], menuH);
		return row;
	}

	/** The teams a slot can join: the map's forces when it sets them, else one team per slot of the lobby. */
	private String[] teamNames(final GameCatalog.MapDetails details) {
		if (details.customForces && !details.forces.isEmpty()) {
			final String[] names = new String[details.forces.size()];
			for (int i = 0; i < names.length; i++) {
				names[i] = LauncherKit.glueText(details.forces.get(i)).toString();
			}
			return names;
		}
		final String[] names = new String[details.slots.size()];
		for (int i = 0; i < names.length; i++) {
			names[i] = Integer.toString(i + 1);
		}
		return names;
	}

	private CharSequence[] optionLabels() {
		return new CharSequence[] { glueLabel("LOCK_TEAMS"),
			glueLabel("FULL_SHARED_UNIT_CONTROL", getString(R.string.game_shared_control)),
			glueLabel("RANDOM_RACES"), glueLabel("RANDOM_HERO") };
	}

	/**
	 * The tablet's Advanced Options beside the map: the title, a check box per option and the Observers menu, which
	 * a single player game keeps at none as the original does.
	 */
	private void addAdvanced(final FrameLayout parent, final float x, final float y, final float w, final float h) {
		final float frame = this.activity.board.pageInset;
		final FrameLayout panel = framed(parent, x, y, w, h);
		place(panel, fitWidth(text(glueLabel("ADVANCED_OPTIONS"), 34, this.activity.art.gold()), 0.6f), frame,
				frame - 4,
				w - (2 * frame), -1);
		final CharSequence[] labels = optionLabels();
		final float step = 82;
		// Check boxes of 56 px every 82 px, as the design has them; the row is the larger touch target.
		final float top = frame + 37;
		for (int i = 0; i < labels.length; i++) {
			final int option = OPTION_SHOWN[i];
			place(panel, checkLine(labels[i], this.lobby.advanced[option], w - (2 * frame), 94, 27,
					on -> setOption(option, on)), frame,
					top + (i * step), w - (2 * frame), 94);
		}
		final float observersY = top + 19 + (labels.length * step) + 6;
		place(panel, text(glueLabel("COLON_OBSERVERS"), 27, this.activity.art.gold()), frame, observersY,
				w - (2 * frame), -1);
		place(panel, dropdown(new String[] { glue("NONE") }, 0, true, 80, 33, null), frame,
				observersY + 40, w - (2 * frame), 80);
	}

	private void setOption(final int option, final boolean on) {
		this.activity.preferences.edit().putString(KEY_OPTIONS, this.lobby.setOption(option, on)).apply();
	}

	/** The phone's Advanced Options: a sheet over the page, two columns of full height rows. */
	private void showAdvancedSheet() {
		final FrameLayout box = this.activity.dialogs.dialogBox(1120, 600);
		if (box == null) {
			return;
		}
		final float edge = 32;
		place(box, text(glueLabel("ADVANCED_OPTIONS"), 30, this.activity.art.gold()), edge + 16,
				edge + 8,
				1120 - (2 * edge) - 32, -1);
		final CharSequence[] labels = optionLabels();
		final float columnW = (1120 - (2 * edge) - 48) / 2;
		for (int i = 0; i < labels.length; i++) {
			final int option = i;
			place(box, checkLine(labels[i], this.lobby.advanced[OPTION_SHOWN[i]], columnW, 96, 24,
					on -> setOption(OPTION_SHOWN[option], on)),
					edge + 16 + ((i % 2) * (columnW + 16)), edge + 70 + ((i / 2) * 96), columnW, 96);
		}
		place(box, button(glueLabel("OK", getString(R.string.game_ok)), 96, 30,
				v -> this.activity.dialogs.closeDialog()), 1120 - edge - 320,
				600 - edge - 96, 320, 96);
	}

	private void startCustom() {
		final GameCatalog.MapDetails details = this.mapDetails;
		if (details == null) {
			return;
		}
		if (details.issue != MapIssue.NONE) {
			this.activity.dialogs.showMessage(getString(R.string.game_not_started), issueText(details.issue, false));
			return;
		}
		this.activity.preferences.edit().putInt(KEY_LAUNCH_RACE, this.lobby.playerRace())
				.putString(CustomGame.slotsKey(details.path), this.lobby.slotsState()).apply();
		this.activity.launchGame(this.lobby.request(details), LauncherActivity.PAGE_CUSTOM);
	}
}
