package com.etheller.warsmash.android;

import static com.etheller.warsmash.launcher.LauncherKeys.KEY_LAN_MAP_FOLDER;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_MAP;

import java.util.ArrayList;
import java.util.List;

import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.etheller.warsmash.launcher.CampaignChoice;
import com.etheller.warsmash.launcher.CustomGame;
import com.etheller.warsmash.launcher.LaunchGuard;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.SkinArt;
import com.etheller.warsmash.launcher.lan.LanLauncherModel;
import com.etheller.warsmash.launcher.lan.LanPortraitId;
import com.etheller.warsmash.launcher.LauncherText;
import com.etheller.warsmash.launcher.lan.LanText;

import net.warsmash.lan.protocol.LanProtocol;

/**
 * Local Area Network, the Join Game and Create Game pages with the Join by IP dialog: the tabs, the games found on the
 * network and the host's settings. The lobby is {@link LobbyPage}; both draw what {@link LanLauncherModel} knows.
 */
final class LanPage extends LauncherViews {
	private static final int RED = Color.rgb(0xFF, 0x60, 0x60);
	private static final int NOTIFICATION_REQUEST = 6112;
	private static boolean notificationsAsked;

	private List<GameCatalog.MapEntry> maps;
	private GameCatalog.MapDetails mapDetails;
	private int shownVersion = -1;
	private LinearLayout gameRows;
	private FrameLayout summary;
	/** The part of Create's map frame the map's picture and facts fill; the buttons stand beside it. */
	private FrameLayout summaryInfo;
	private LauncherKit.GlueButton joinButton;
	private LauncherKit.GlueButton createButton;
	private long selected;
	private int speed = 2;
	private int observers = LanProtocol.OBSERVERS_NONE;
	private final boolean[] options = { true, true, false, false };
	private String gameName = "";
	private boolean nameEdited;
	private boolean creating;

	LanPage(final LauncherActivity activity) {
		super(activity);
	}

	/** Android 13+: the session service's notification needs the permission; asked on the first visit only. */
	private void askNotificationsOnce() {
		if (!notificationsAsked) {
			notificationsAsked = true;
			LanSessionService.requestNotificationPermission(this.activity, NOTIFICATION_REQUEST);
		}
	}

	/** The rail's Local Area Network entry: the lobby while there is one, else the page last used. */
	void showLan() {
		final LanLauncherModel model = this.activity.lan();
		this.activity.askLanChecksum();
		askNotificationsOnce();
		model.pageShown();
		if (model.inSession()) {
			this.activity.lobbyPage.showLobby();
		}
		else if (model.mode() == LanLauncherModel.Mode.CREATE) {
			showCreate();
		}
		else {
			showJoin();
		}
	}

	boolean hasMapNamed(final String name) {
		if (this.maps == null) {
			return true;
		}
		for (final GameCatalog.MapEntry entry : this.maps) {
			final String path = entry.path.replace('\\', '/');
			if (path.substring(path.lastIndexOf('/') + 1).equalsIgnoreCase(name)) {
				return true;
			}
		}
		return false;
	}

	/** Called every 50 ms while the LAN page is shown: moves on to the lobby, redraws a list that changed. */
	void onTick() {
		final LanLauncherModel model = this.activity.lan();
		if (model.inSession() && (model.lobby() != null)) {
			this.activity.lobbyPage.showLobby();
			return;
		}
		if ((this.shownVersion != model.version()) && (model.mode() == LanLauncherModel.Mode.JOIN)
				&& (this.gameRows != null)) {
			fillGames();
		}
		final String error = model.takeError();
		if (error != null) {
			this.activity.dialogs.showMessage("LAN", error);
		}
	}

	private float tabsHeight() {
		return 96 + (this.activity.board.tablet ? 24 : 8);
	}

	/** The game list's width on both pages. */
	private float listW() {
		return this.activity.board.tablet ? 660 : 420;
	}

	/**
	 * The tablet's main action (Join Game, Create Game) stands in the row of the three buttons, at its right edge; the
	 * phone has it in the page's bottom row.
	 */
	private LauncherKit.GlueButton topAction(final FrameLayout content, final CharSequence label,
			final View.OnClickListener listener) {
		final float w = 520;
		return action(content, 2, this.activity.board.contentW - w, 0, w, 96, label, listener);
	}

	/** The three buttons of the LAN pages: Join and Host are the two pages, IP asks for an address. */
	private void tabs(final FrameLayout content, final boolean create, final float x, final float y,
			final float columnW) {
		final LauncherBoard b = this.activity.board;
		final boolean t = b.tablet;
		final float gap = t ? 16 : 8;
		// On the phone the three buttons share the width of their column.
		final float w = t ? 380 : (columnW - (2 * gap)) / 3;
		final boolean net = this.activity.lan().networkAvailable();
		final String[] labels = { LauncherText.get("lan_tab_join"), LauncherText.get("lan_tab_host"),
			LauncherText.get("lan_tab_ip") };
		for (int i = 0; i < 3; i++) {
			final int tab = i;
			final LauncherKit.GlueButton button = button(labels[i], 96, t ? 32 : 22, v -> {
				if (tab == 0) {
					showJoin();
				}
				else if (tab == 1) {
					showCreate();
				}
				else {
					showIpDialog();
				}
			});
			button.setSelected((i < 2) && (i == (create ? 1 : 0)));
			button.setEnabled(net);
			place(content, button, x + (i * (w + gap)), y, w, 96);
		}
	}

	// -------------------------------------------------------------------- join

	void showJoin() {
		this.activity.lobbyPage.hide();
		final LanLauncherModel model = this.activity.lan();
		model.showJoin();
		final LauncherBoard b = this.activity.board;
		final boolean t = b.tablet;
		final FrameLayout view = this.activity.homePage.shell(LauncherActivity.RAIL_LAN);
		final FrameLayout content = content(view, b.fullExtra());
		final float gap = t ? 36 : 10;
		final float listW = listW();
		// The phone's list reaches the bottom and the buttons stand at the top of the right side. The tablet's buttons
		// head the page, the list and the game's frame under them reach the bottom.
		final float h = b.contentH + b.fullExtra();
		final float top = t ? tabsHeight() : 0;
		final FrameLayout listPanel = framed(content, 0, top, listW, h - top);
		tabs(content, false, t ? 0 : listW + gap, 0, b.contentW - listW - gap);
		final float frame = b.pageInset;
		final boolean net = model.networkAvailable();
		this.gameRows = null;
		if (!net) {
			place(listPanel, text(LanText.noWifi(), t ? 44 : 26, this.activity.art.gold()), frame + 10, frame, listW - (2 * frame),
					-1);
			place(listPanel, lines(LanText.noWifiHelp(), t ? 28 : 17, this.activity.art.text2(), 4), frame + 10,
					frame + (t ? 90 : 60), listW - (2 * frame) - 20, -1);
		}
		else {
			this.gameRows = scrollList(listPanel, frame, frame, listW - (2 * frame), h - top - (2 * frame));
		}
		this.summary = new FrameLayout(this.activity);
		// One frame fills all the room under the buttons; on the phone it ends above the bottom row.
		final float tableH = t ? h - top : b.contentH - tabsHeight();
		place(content, this.summary, listW + gap, t ? top : b.contentH - tableH, b.contentW - listW - gap, tableH);
		this.joinButton = t ? topAction(content, LauncherText.get("lan_join_game"), v -> joinSelected())
				: action(view, 2, LauncherText.get("lan_join_game"), v -> joinSelected());
		this.joinButton.setEnabled(false);
		this.shownVersion = -1;
		this.activity.setPage(view, LauncherActivity.PAGE_LAN);
		if (net) {
			fillGames();
		}
	}

	private LanLauncherModel.GameRow chosen() {
		final List<LanLauncherModel.GameRow> games = this.activity.lan().games();
		LanLauncherModel.GameRow first = null;
		for (final LanLauncherModel.GameRow row : games) {
			if (row.id() == this.selected) {
				return row;
			}
			if (first == null) {
				first = row;
			}
		}
		return first;
	}

	private void joinSelected() {
		final LanLauncherModel.GameRow row = chosen();
		if ((row != null) && row.joinable()) {
			this.activity.lan().join(row);
		}
	}

	private void fillGames() {
		final LanLauncherModel model = this.activity.lan();
		this.shownVersion = model.version();
		final LauncherBoard b = this.activity.board;
		final boolean t = b.tablet;
		final float listW = listW();
		final float rowW = listW - (2 * b.pageInset);
		final float rowH = t ? 150 : 96;
		this.gameRows.removeAllViews();
		final LanLauncherModel.GameRow chosen = chosen();
		if (chosen != null) {
			this.selected = chosen.id();
		}
		final List<View> views = new ArrayList<>();
		for (final LanLauncherModel.GameRow row : model.games()) {
			final View view = gameRow(row, rowW, rowH);
			markRow(view, row == chosen);
			onTap(view, false, v -> {
				this.selected = row.id();
				for (int i = 0; i < views.size(); i++) {
					markRow(views.get(i), views.get(i) == v);
				}
				fillSummary(row);
				this.joinButton.setEnabled(row.joinable());
				this.joinButton.setText(row.rejoin ? LauncherText.get("lan_rejoin") : LauncherText.get("lan_join_game"));
			});
			views.add(view);
			this.gameRows.addView(view, new LinearLayout.LayoutParams(MATCH, px(rowH)));
		}
		final String line = model.browseError() != null ? model.browseError()
				: model.games().isEmpty() ? LanText.searching() : "";
		if (!line.isEmpty()) {
			final TextView note = text(line, t ? 26 : 15, this.activity.art.text2());
			note.setPadding(px(12), px(12), 0, 0);
			this.gameRows.addView(note, new LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT));
		}
		fillSummary(chosen);
		this.joinButton.setEnabled((chosen != null) && chosen.joinable() && !model.isConnecting());
		this.joinButton.setText(chosen != null && chosen.rejoin ? LauncherText.get("lan_rejoin") : LauncherText.get("lan_join_game"));
	}

	static View colorSquare(final LauncherActivity activity, final int argb, final String name, final float size) {
		final FrameLayout square = new FrameLayout(activity);
		square.setBackgroundColor(argb);
		final TextView initial = new TextView(activity);
		initial.setText(name == null || name.isEmpty() ? "" : name.substring(0, 1).toUpperCase());
		initial.setGravity(Gravity.CENTER);
		initial.setTextColor(Color.WHITE);
		initial.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, size * activity.scale * 0.5f);
		initial.setTypeface(activity.art != null ? activity.art.font() : null);
		square.addView(initial, new FrameLayout.LayoutParams(MATCH, MATCH));
		return square;
	}

	/**
	 * A participant's profile portrait framed in the player's color: the picture they chose, else its pair in this
	 * skin, else the colored initial.
	 */
	static View portraitSquare(final LauncherActivity activity, final String file, final int pair, final int argb,
			final String name, final float size) {
		final String shown = LanPortraitId.pick(file, pair, activity.art::has);
		final android.graphics.Bitmap image = shown == null ? null : activity.art.bitmap(shown);
		if (image == null) {
			return colorSquare(activity, argb, name, size);
		}
		final FrameLayout square = new FrameLayout(activity);
		square.setBackgroundColor(argb);
		final android.widget.ImageView picture = new android.widget.ImageView(activity);
		picture.setScaleType(android.widget.ImageView.ScaleType.FIT_XY);
		picture.setImageBitmap(image);
		final int frame = Math.max(2, Math.round(size * activity.scale * 0.05f));
		final FrameLayout.LayoutParams inset = new FrameLayout.LayoutParams(MATCH, MATCH);
		inset.setMargins(frame, frame, frame, frame);
		square.addView(picture, inset);
		return square;
	}

	/** A computer's portrait: the Random race picture inside the player's colour; the initial when the data has none. */
	static View computerPortrait(final LauncherActivity activity, final int argb, final float size) {
		final android.graphics.Bitmap full = activity.art.has(SkinArt.PORTRAIT_RANDOM)
				? activity.art.bitmap(SkinArt.PORTRAIT_RANDOM) : null;
		if (full == null) {
			return colorSquare(activity, argb, "C", size);
		}
		// The picture brings its own metal frame; the player's colour takes its place.
		final int cutX = Math.round(full.getWidth() * SkinArt.PORTRAIT_RANDOM_FRAME);
		final int cutY = Math.round(full.getHeight() * SkinArt.PORTRAIT_RANDOM_FRAME);
		final android.graphics.Bitmap image = android.graphics.Bitmap.createBitmap(full, cutX, cutY,
				full.getWidth() - (2 * cutX), full.getHeight() - (2 * cutY));
		final FrameLayout square = new FrameLayout(activity);
		square.setBackgroundColor(argb);
		final android.widget.ImageView picture = new android.widget.ImageView(activity);
		picture.setScaleType(android.widget.ImageView.ScaleType.FIT_XY);
		picture.setImageBitmap(image);
		final int frame = Math.max(2, Math.round(size * activity.scale * 0.05f));
		final FrameLayout.LayoutParams inset = new FrameLayout.LayoutParams(MATCH, MATCH);
		inset.setMargins(frame, frame, frame, frame);
		square.addView(picture, inset);
		return square;
	}

	private View gameRow(final LanLauncherModel.GameRow row, final float w, final float rowH) {
		final boolean t = this.activity.board.tablet;
		final LinearLayout view = new LinearLayout(this.activity);
		view.setGravity(Gravity.CENTER_VERTICAL);
		view.setPadding(px(12), 0, px(8), 0);
		final float p = rowH * 0.74f;
		final View portrait = portraitSquare(this.activity, row.portraitFile, row.portrait,
				CustomGame.PLAYER_COLORS[(int) Math.floorMod(row.id(), (long) CustomGame.PLAYER_COLORS.length)],
				row.found.info.hostName, p);
		portrait.setAlpha(row.otherVersion ? 0.5f : 1);
		view.addView(portrait, new LinearLayout.LayoutParams(px(p), px(p)));
		final LinearLayout texts = new LinearLayout(this.activity);
		texts.setOrientation(LinearLayout.VERTICAL);
		texts.addView(text(LauncherKit.glueText(row.name), rowH * 0.24f,
				row.otherVersion ? this.activity.art.text2() : this.activity.art.text()));
		texts.addView(text(row.line, rowH * 0.19f, this.activity.art.text2()));
		if (!row.tag.isEmpty()) {
			texts.addView(text(row.tag, rowH * 0.17f,
					row.rejoin || row.mapFromHost ? this.activity.art.gold() : this.activity.art.text2()));
		}
		final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
		params.leftMargin = px(t ? 22 : 10);
		view.addView(texts, params);
		view.setContentDescription(com.etheller.warsmash.launcher.GlueText.plain(row.name) + ", " + row.line + (row.tag.isEmpty() ? "" : ", " + row.tag));
		return view;
	}

	/** The picture of the chosen game's map, as the model has it and as it is drawn. */
	private com.etheller.warsmash.util.ArgbImage pictureShown;
	private android.graphics.Bitmap pictureBitmap;

	private void fillSummary(final LanLauncherModel.GameRow row) {
		this.summary.removeAllViews();
		final LauncherBoard b = this.activity.board;
		final boolean t = b.tablet;
		final float frame = b.pageInset;
		final float w = b.contentW - listW() - (t ? 36 : 10);
		final float ms = t ? 440 : 150;
		final float regionH = t ? b.contentH + b.fullExtra() - tabsHeight() : b.contentH - tabsHeight();
		final FrameLayout panel = framed(this.summary, 0, 0, w, regionH);
		if (row == null) {
			return;
		}
		final ImageView minimap = new ImageView(this.activity);
		minimap.setScaleType(ImageView.ScaleType.FIT_XY);
		minimap.setBackground(minimapFrame(t ? 8 : 4));
		final com.etheller.warsmash.util.ArgbImage picture = this.activity.lan().picture(row);
		if (picture != this.pictureShown) {
			this.pictureShown = picture;
			this.pictureBitmap = GameCatalog.bitmap(picture);
		}
		minimap.setImageBitmap(this.pictureBitmap != null ? this.pictureBitmap
				: this.activity.art.bitmap(SkinArt.MINIMAP_UNKNOWN));
		place(panel, minimap, frame + (t ? 8 : 2), frame + (t ? 8 : 2), ms, ms);
		final float ix = frame + (t ? 8 : 2) + ms + (t ? 36 : 14);
		final float iw = w - ix - frame;
		place(panel, text(LauncherKit.glueText(row.mapLabel), t ? 40 : 22, this.activity.art.text()), ix, frame, iw, -1);
		final float fs = t ? 32 : 17;
		final net.warsmash.lan.protocol.LanData.GameInfo info = row.found.info;
		final boolean sized = (info.mapWidth > 0) && (info.mapHeight > 0);
		final String[][] facts = { { LauncherText.get("lan_host"), info.hostName }, { LauncherText.get("lan_players"), info.players + " / " + info.maxPlayers },
			{ LauncherText.get("lan_game_speed_colon"), LanText.speed(info.speed) },
			{ LanText.mapSize(), sized ? info.mapWidth + " x " + info.mapHeight : "" } };
		for (int i = 0; i < (sized ? facts.length : facts.length - 1); i++) {
			fact(panel, facts[i][0], facts[i][1], ix, frame + (t ? 66 : 34) + (i * fs * 1.5f), iw, fs);
		}
		// The details stand in the one frame, under the map's facts.
		final FrameLayout more = panel;
		final float moreY = t ? ms + frame + 56 : ms + frame + 4;
		fact(more, LanText.observersLabel(), LanText.observers(info.observers), frame + (t ? 12 : 6), moreY + frame, w - (2 * frame) - (t ? 24 : 12),
				fs);
		place(more, text(LanText.advancedOptions(), fs, this.activity.art.gold()), frame + (t ? 12 : 6),
				moreY + frame + (fs * 1.6f), w - (2 * frame), -1);
		place(more, lines(LanText.advanced(info.lockTeams, info.teamsTogether, info.fullSharedControl,
				info.randomRaces), fs, this.activity.art.text(), 4), frame + (t ? 12 : 6), moreY + frame + (fs * 3.1f),
				w - (2 * frame) - 24, -1);
	}

	// ------------------------------------------------------------- change map

	private String changeChosen;

	/** The host picks another map for the lobby it made. */
	void showChangeMapDialog() {
		if (this.maps == null) {
			this.activity.catalog.maps(found -> {
				if (found != null) {
					this.maps = found;
					showChangeMapDialog();
				}
			});
			return;
		}
		final LauncherBoard b = this.activity.board;
		final boolean t = b.tablet;
		final float w = Math.min(b.width - 80, t ? 1500 : 1100);
		final float h = Math.min(b.height - 60, t ? 1100 : 700);
		final FrameLayout box = this.activity.dialogs.dialogBox(w, h);
		if (box == null) {
			return;
		}
		final float inset = t ? 60 : 36;
		place(box, text(LanText.changeMapTitle(), t ? 52 : 30, this.activity.art.gold()), inset, t ? 40 : 20, w, -1);
		final float buttonH = t ? 128 : 96;
		final float top = t ? 120 : 70;
		final float listTop = top + mapFilterHeight();
		final RowList rows = longList(
				scrollList(box, inset, listTop, w - (2 * inset), h - listTop - buttonH - (t ? 80 : 50)));
		this.changeChosen = null;
		final LauncherKit.GlueButton ok = button(glueLabel("OK", getString(R.string.game_ok)), buttonH, t ? 36 : 26,
				v -> changeMapTo(this.changeChosen));
		ok.setEnabled(false);
		fillChangeList(rows, ok, t ? 100 : 72);
		mapFilterBar(box, this.maps, inset, top, w - (2 * inset), () -> {
			fillChangeList(rows, ok, t ? 100 : 72);
			toTop(rows);
		});
		place(box, button(glueLabel("CANCEL"), buttonH, t ? 36 : 26, v -> this.activity.dialogs.closeDialog()), inset,
				h - buttonH - (t ? 40 : 26), t ? 420 : 300, buttonH);
		place(box, ok, w - inset - (t ? 420 : 300), h - buttonH - (t ? 40 : 26), t ? 420 : 300, buttonH);
	}

	private void fillChangeList(final RowList rows, final LauncherKit.GlueButton ok, final float rowH) {
		fillFolderList(rows, this.activity.catalog.mapFolders(), KEY_LAN_MAP_FOLDER, () -> this.changeChosen, rowH,
				entry -> mapRow(entry, rowH), entry -> {
					this.changeChosen = entry.path;
					ok.setEnabled(true);
				}, null);
	}

	private void changeMapTo(final String path) {
		if ((path == null) || this.creating) {
			return;
		}
		this.creating = true;
		this.activity.dialogs.closeDialog();
		this.activity.catalog.lanMap(path, LauncherActivity.lanIndex(this.activity), shared -> {
			this.creating = false;
			final String notShared = GameCatalog.LanMap.notShared(shared);
			if (notShared != null) {
				this.activity.dialogs.showMessage(LanText.changeMap(), notShared);
				return;
			}
			final LanLauncherModel.CreateSettings settings = new LanLauncherModel.CreateSettings();
			settings.mapFile = shared.file;
			settings.map = shared.info;
			settings.maxSlots = shared.playerSlots;
			settings.playerMask = shared.playerMask;
			settings.seats = shared.seats;
			settings.syncWarning = shared.usesSync;
			settings.issue = shared.issue;
			final String problem = this.activity.lan().changeMap(settings);
			if (problem != null) {
				this.activity.dialogs.showMessage(LanText.changeMap(), problem);
			}
		});
	}

	// ------------------------------------------------------------------ create

	void showCreate() {
		this.activity.lobbyPage.hide();
		final LanLauncherModel model = this.activity.lan();
		model.showCreate();
		if (this.maps == null) {
			final int generation = loadingPage(LauncherActivity.RAIL_LAN, LauncherActivity.PAGE_LAN);
			this.activity.catalog.maps(found -> {
				if (generation != this.activity.generation) {
					return;
				}
				if (found == null) {
					unreadable();
					return;
				}
				this.maps = found;
				showCreate();
			});
			return;
		}
		final LauncherBoard b = this.activity.board;
		final boolean t = b.tablet;
		final FrameLayout view = this.activity.homePage.shell(LauncherActivity.RAIL_LAN);
		final FrameLayout content = content(view, b.fullExtra());
		final float gap = t ? 36 : 10;
		final float listW = listW();
		// The tablet has the buttons above the list, Create Game at their right; the phone has the list at the full
		// height and them above the map.
		final float top = t ? tabsHeight() : 0;
		if (t) {
			tabs(content, true, 0, 0, 0);
			this.createButton = topAction(content, LauncherText.get("lan_create_game"), v -> create());
			this.createButton.setEnabled(false);
		}
		else {
			tabs(content, true, listW + gap, 0, b.contentW - listW - gap);
		}
		final float h = b.contentH + b.fullExtra() - top;
		final float frame = b.pageInset;
		final FrameLayout listPanel = framed(content, 0, top, listW, h);
		final float rowW = listW - (2 * frame);
		final float rowH = t ? 100 : 72;
		final float listTop = frame + mapFilterHeight();
		final LinearLayout rows = scrollList(listPanel, frame, listTop, rowW, h - frame - listTop);
		final String chosen = CampaignChoice.chosenMap(this.activity.preferences.getString(KEY_MAP, null), this.maps);
		final RowList list = longList(rows);
		list.reveal(fillCreateList(list, rowH));
		mapFilterBar(listPanel, this.maps, frame, frame, rowW, () -> {
			fillCreateList(list, rowH);
			toTop(list);
		});
		final float rx = listW + gap;
		final float rw = b.contentW - rx;
		final float ms = t ? 440 : 150;
		final float th = t ? ms + (2 * frame) + 24 : PHONE_MAP_H;
		final float rtop = t ? top : tabsHeight();
		this.summary = new FrameLayout(this.activity);
		place(content, this.summary, rx, rtop, rw, th);
		settings(content, rx, rtop + th + gap, rw, (b.contentH + b.fullExtra()) - rtop - th - gap);
		summaryFrame(rw, th);
		this.mapDetails = null;
		this.activity.setPage(view, LauncherActivity.PAGE_LAN);
		if (chosen != null) {
			loadMapDetails(chosen);
		}
	}

	private int fillCreateList(final RowList list, final float rowH) {
		return fillFolderList(list, this.activity.catalog.mapFolders(), KEY_LAN_MAP_FOLDER,
				() -> CampaignChoice.chosenMap(this.activity.preferences.getString(KEY_MAP, null), this.maps), rowH,
				entry -> mapRow(entry, rowH), entry -> {
					this.activity.preferences.edit().putString(KEY_MAP, entry.path).apply();
					loadMapDetails(entry.path);
				}, null);
	}

	private View mapRow(final GameCatalog.MapEntry entry, final float rowH) {
		final LinearLayout row = new LinearLayout(this.activity);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.setPadding(px(6), 0, px(8), 0);
		final float line = Math.min(rowH * 0.86f, 84);
		final float icon = line * 0.82f;
		final FrameLayout mark = new FrameLayout(this.activity);
		mark.addView(image(entry.melee ? SkinArt.ICON_MELEE : SkinArt.ICON_UMS, ImageView.ScaleType.FIT_CENTER),
				new FrameLayout.LayoutParams(MATCH, MATCH));
		final TextView players = text(Integer.toString(entry.players), icon * 0.5f, this.activity.art.gold());
		players.setGravity(Gravity.CENTER);
		mark.addView(players, new FrameLayout.LayoutParams(MATCH, MATCH));
		row.addView(mark, new LinearLayout.LayoutParams(px(icon), px(icon)));
		final CharSequence name = LauncherKit.glueText(entry.label);
		final TextView title = text(name, line * 0.56f, this.activity.art.text());
		final LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
		params.leftMargin = px(18);
		row.addView(title, params);
		row.setContentDescription(name);
		return row;
	}

	private void loadMapDetails(final String path) {
		this.mapDetails = null;
		this.createButton.setEnabled(false);
		final int generation = this.activity.generation;
		this.activity.catalog.mapDetails(path, details -> {
			if ((generation != this.activity.generation) || (details == null)) {
				return;
			}
			this.mapDetails = details;
			fillMapSummary(details);
			this.createButton.setEnabled(!this.creating && this.activity.lan().networkAvailable());
		});
	}

	private void fillMapSummary(final GameCatalog.MapDetails details) {
		this.summaryInfo.removeAllViews();
		final LauncherBoard b = this.activity.board;
		final boolean t = b.tablet;
		final float frame = b.pageInset;
		final float rw = b.contentW - listW() - (t ? 36 : 10);
		final float ms = t ? 440 : 150;
		final FrameLayout panel = this.summaryInfo;
		final ImageView minimap = new ImageView(this.activity);
		minimap.setScaleType(ImageView.ScaleType.FIT_XY);
		minimap.setBackground(minimapFrame(t ? 8 : 4));
		minimap.setImageBitmap(details.minimap != null ? GameCatalog.bitmap(details.minimap)
				: this.activity.art.bitmap(SkinArt.MINIMAP_UNKNOWN));
		if (!t) {
			// As in Custom Game: the picture at the left, name and facts after it, Play at the right.
			final float picture = PHONE_MAP_H - (2 * frame);
			final float factsX = frame + picture + 14;
			final float textW = rw - frame - phoneButtonsW() - 12 - factsX;
			place(panel, minimap, frame, frame, picture, picture);
			place(panel, fitWidth(text(LauncherKit.glueText(details.name), 28, this.activity.art.text()), 0.6f),
					factsX, frame - 2, textW, -1);
			final String line = details.facts(LauncherKit.glueText(details.suggested));
			place(panel, fitWidth(text(line, 20, this.activity.art.text()), 0.6f), factsX, frame + 44, textW, -1);
			return;
		}
		// The frame holds the map's data only: the picture, its facts and the description beside them.
		final float x0 = frame + 8;
		place(panel, minimap, x0, frame + 8, ms, ms);
		final float ix = x0 + ms + 36;
		final float iw = rw - frame - ix;
		place(panel, text(LauncherKit.glueText(details.name), 40, this.activity.art.text()), ix, frame, iw, -1);
		final float fs = 30;
		final String[][] facts = { { LauncherText.get("lan_players"), LauncherKit.glueText(details.suggested).toString() },
			{ LanText.mapSize(), details.size }, { LauncherText.get("lan_tileset"), details.tileset } };
		for (int i = 0; i < facts.length; i++) {
			fact(panel, facts[i][0], facts[i][1], ix, frame + 66 + (i * fs * 1.5f), iw, fs);
		}
		final float descY = frame + 66 + (facts.length * fs * 1.5f) + 36;
		place(panel, lines(LauncherKit.glueText(details.description), 28, this.activity.art.text2(), 6), ix, descY, iw,
				(frame + 8 + ms) - descY);
	}

	/** The phone's map frame height, as Custom Game's. */
	private static final float PHONE_MAP_H = 120;

	/** The phone's square Play button with the gap before it. */
	private float phoneButtonsW() {
		return 12 + (PHONE_MAP_H - (2 * this.activity.board.pageInset));
	}

	/**
	 * Create's map frame: the tablet's holds the map's picture and facts only (filled in once known), Create Game is in
	 * the button row; the phone has them as in Custom Game, a green square Play at the frame's right.
	 */
	private void summaryFrame(final float rw, final float th) {
		final LauncherBoard b = this.activity.board;
		final boolean t = b.tablet;
		final float frame = b.pageInset;
		final FrameLayout panel = framed(this.summary, 0, 0, rw, th);
		this.summaryInfo = new FrameLayout(this.activity);
		place(panel, this.summaryInfo, 0, 0, rw, th);
		if (!t) {
			final float play = th - (2 * frame);
			final float playX = rw - frame - play;
			this.createButton = button("", play, 22, v -> create());
			this.createButton.setTone(LauncherKit.GlueButton.TONE_CONFIRM);
			this.createButton.setGlyph(LauncherKit.GlueButton.GLYPH_PLAY);
			this.createButton.setMain(true);
			this.createButton.setEnabled(false);
			this.createButton.setContentDescription(LauncherText.get("lan_create_game"));
			place(panel, this.createButton, playX, frame, play, play);
		}
	}

	private void settings(final FrameLayout content, final float x, final float y, final float w, final float h) {
		final LauncherBoard b = this.activity.board;
		final boolean t = b.tablet;
		final float frame = b.pageInset;
		final FrameLayout panel = framed(content, x, y, w, h);
		final String profile = GameCatalog.currentProfile(this.activity);
		if (!this.nameEdited && this.gameName.isEmpty()) {
			this.gameName = LanText.defaultGameName(profile);
		}
		final EditText name = nameField(t ? 28 : 20);
		name.setHint(LanText.defaultGameName(profile));
		name.setText(this.gameName);
		name.setFilters(new android.text.InputFilter[] { new android.text.InputFilter.LengthFilter(LanProtocol.MAX_GAME_NAME) });
		afterTextChanged(name, () -> {
			this.gameName = name.getText().toString();
			this.nameEdited = true;
		});
		final String[] speeds = LanText.speeds();
		final String[] observerModes = LanText.observerModes();
		if (t) {
			// The rows spread over the frame's height.
			final float k = Math.min(1.5f, Math.max(1, (h - (2 * frame)) / 600f));
			place(panel, text(LauncherText.get("lan_game_settings"), 30, this.activity.art.gold()), frame + 8, frame - 4, 600, -1);
			final float fx = frame + 330;
			final float fw = w - (2 * frame) - 340;
			place(panel, fitWidth(text(LauncherText.get("lan_game_name"), 28, this.activity.art.text()), 0.6f), frame + 8, frame + (66 * k), 300, -1);
			place(panel, name, fx, frame + (48 * k), fw, 80);
			place(panel, fitWidth(text(LauncherText.get("lan_game_speed"), 28, this.activity.art.text()), 0.6f), frame + 8, frame + (166 * k), 300, -1);
			place(panel, dropdown(speeds, this.speed, true, 80, 28, c -> this.speed = c), fx, frame + (146 * k), 420, 80);
			place(panel, fitWidth(text(LauncherText.get("lan_observers"), 28, this.activity.art.text()), 0.6f), frame + 8, frame + (258 * k), 300, -1);
			place(panel, dropdown(observerModes, this.observers, true, 80, 28, c -> this.observers = c), fx,
					frame + (238 * k), 420, 80);
			place(panel, text(glueLabel("ADVANCED_OPTIONS"), 28, this.activity.art.gold()), frame + 8, frame + (340 * k), 600, -1);
			final String[] labels = { LauncherText.get("lan_option_lock_teams"), LauncherText.get("lan_option_teams_together"), LauncherText.get("lan_option_full_shared_control"), LauncherText.get("lan_option_random_races") };
			final float colw = (w - (2 * frame) - 16) / 2;
			for (int i = 0; i < labels.length; i++) {
				final int option = i;
				place(panel, checkLine(labels[i], this.options[i], colw - 10, 66, 26, on -> this.options[option] = on),
						frame + 8 + ((i % 2) * colw), frame + (392 * k) + ((i / 2) * 66 * k), colw - 10, 66);
			}
		}
		else {
			place(panel, fitWidth(text(LauncherText.get("lan_game_name"), 18, this.activity.art.gold()), 0.6f), frame + 6, frame + 4, 140, -1);
			place(panel, name, frame + 150, frame - 8, w - (2 * frame) - 160, 56);
			place(panel, fitWidth(text(LauncherText.get("lan_speed"), 18, this.activity.art.gold()), 0.6f), frame + 6, frame + 72, 140, -1);
			place(panel, dropdown(speeds, this.speed, true, 56, 20, c -> this.speed = c), frame + 150, frame + 54, 200, 56);
			place(panel, fitWidth(text(LauncherText.get("lan_observers"), 18, this.activity.art.gold()), 0.6f), frame + 372, frame + 72, 110, -1);
			place(panel, dropdown(observerModes, this.observers, true, 56, 20, c -> this.observers = c), frame + 480,
					frame + 54, w - (2 * frame) - 490, 56);
			place(panel, text(glueLabel("ADVANCED_OPTIONS"), 20, this.activity.art.gold()), frame + 6, frame + 130, 600, -1);
			final String[] labels = { LauncherText.get("lan_option_lock_teams"), LauncherText.get("lan_option_teams_together"), LauncherText.get("lan_option_full_shared_control"), LauncherText.get("lan_option_random_races") };
			final float colw = (w - (2 * frame) - 12) / 2;
			for (int i = 0; i < labels.length; i++) {
				final int option = i;
				place(panel, checkLine(labels[i], this.options[i], colw - 10, 56, 20, on -> this.options[option] = on),
						frame + 6 + ((i % 2) * colw), frame + 168 + ((i / 2) * 60), colw - 10, 56);
			}
		}
	}

	private void create() {
		final GameCatalog.MapDetails details = this.mapDetails;
		if ((details == null) || this.creating) {
			return;
		}
		this.creating = true;
		this.createButton.setEnabled(false);
		final LanLauncherModel model = this.activity.lan();
		this.activity.catalog.lanMap(details.path, LauncherActivity.lanIndex(this.activity), shared -> {
			this.creating = false;
			final String notShared = GameCatalog.LanMap.notShared(shared);
			if (notShared != null) {
				this.activity.dialogs.showMessage(LauncherText.get("lan_create_game"), notShared);
				return;
			}
			final LanLauncherModel.CreateSettings settings = new LanLauncherModel.CreateSettings();
			settings.mapFile = shared.file;
			settings.map = shared.info;
			settings.maxSlots = shared.playerSlots;
			settings.playerMask = shared.playerMask;
			settings.seats = shared.seats;
			settings.syncWarning = shared.usesSync;
			settings.issue = shared.issue;
			settings.gameName = this.gameName;
			settings.speed = this.speed;
			settings.observers = this.observers;
			settings.lockTeams = this.options[0];
			settings.teamsTogether = this.options[1];
			settings.fullSharedControl = this.options[2];
			settings.randomRaces = this.options[3];
			final String problem = model.create(settings);
			if (problem != null) {
				this.activity.dialogs.showMessage(LauncherText.get("lan_create_game"), problem);
			}
		});
	}

	// --------------------------------------------------------------- join by IP

	void showIpDialog() {
		final LanLauncherModel model = this.activity.lan();
		final LauncherBoard b = this.activity.board;
		final boolean t = b.tablet;
		final float w = t ? 1400 : 1080;
		final float buttonH = t ? 128 : 96;
		// On the phone the hints give way to the buttons while the keyboard is up.
		final float h = t ? 900 : 360;
		final FrameLayout box = this.activity.dialogs.dialogBox(w, h);
		if (box == null) {
			return;
		}
		final float inset = t ? 80 : 40;
		final float inner = w - (2 * inset);
		final TextView title = text(LanText.joinByIp(), t ? 52 : 30, this.activity.art.gold());
		title.setGravity(Gravity.CENTER);
		place(box, title, 0, t ? 40 : 12, w, -1);
		if (t) {
			place(box, text(LanText.joinByIpHint(), 30, this.activity.art.text2()), inset, 140, inner, -1);
		}
		final EditText field = nameField(t ? 40 : 26);
		field.setHint("192.168.1.40");
		field.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
		field.setFilters(new android.text.InputFilter[] { new android.text.InputFilter.LengthFilter(21) });
		place(box, field, inset, t ? 200 : 56, inner, t ? 120 : 80);
		final TextView problem = text("", t ? 30 : 19, RED);
		place(box, problem, inset, t ? 344 : 140, inner, -1);
		final float buttonY = h - (t ? 28 : 14) - buttonH - (t ? 40 : 14);
		if (t) {
			place(box, text(LanText.joinByIpPort(), 26, this.activity.art.text2()), inset, 400, inner, -1);
		}
		else {
			final FrameLayout hints = new FrameLayout(this.activity);
			place(box, hints, inset, 172, inner, buttonY - 172 - 8);
			place(hints, text(LanText.joinByIpHint(), 19, this.activity.art.text2()), 0, 0, inner, -1);
			place(hints, text(LanText.joinByIpPort(), 17, this.activity.art.text2()), 0, 34, inner, -1);
			this.activity.dialogs.dialogFold = hints;
			this.activity.dialogs.dialogFoldTop = 172;
		}
		final float buttonW = t ? 420 : 300;
		final LauncherKit.GlueButton cancel = button(glueLabel("CANCEL"), buttonH, t ? 36 : 26,
				v -> this.activity.dialogs.closeDialog());
		place(box, cancel, inset, buttonY, buttonW, buttonH);
		final LauncherKit.GlueButton connect = button(LauncherText.get("lan_connect"), buttonH, t ? 36 : 26, null);
		connect.setTone(LauncherKit.GlueButton.TONE_CONFIRM);
		connect.setOnClickListener(v -> {
			model.joinByIp(field.getText().toString());
			final String error = model.ipError();
			problem.setText(error == null ? "" : error);
			if (error == null) {
				connect.setEnabled(false);
				watchIp(box, problem, connect);
			}
		});
		place(box, connect, w - inset - buttonW, buttonY, buttonW, buttonH);
		doneTaps(field, connect);
		this.activity.dialogs.dialogButtons = new View[] { cancel, connect };
		this.activity.dialogs.typeInDialog(field);
		this.activity.dialogs.showKeyboard(field);
	}

	/** While the connection is made: the lobby opens (the page moves on), or the refusal shows in red. */
	private void watchIp(final View box, final TextView problem, final LauncherKit.GlueButton connect) {
		final LanLauncherModel model = this.activity.lan();
		box.postDelayed(new Runnable() {
			@Override
			public void run() {
				if (box.getParent() == null) {
					return;
				}
				if (model.inSession() && !model.isConnecting()) {
					LanPage.this.activity.dialogs.closeDialog();
					return;
				}
				final String error = model.ipError();
				if (!model.inSession() && (error != null)) {
					problem.setText(error);
					connect.setEnabled(true);
					return;
				}
				box.postDelayed(this, 150);
			}
		}, 150);
	}

	// ---------------------------------------------------------- exclusivity

	/** A game was refused because this device is in a LAN lobby; leaving the lobby goes on with {@code proceed}, the start that was asked for. */
	void showBlocked(final LaunchGuard.Blocked blocked, final Runnable proceed) {
		if (blocked.lanSession == null) {
			this.activity.dialogs.showMessage(getString(R.string.game_not_started), "");
			return;
		}
		final boolean hosting = blocked.hosting();
		this.activity.dialogs.showQuestion(LanText.blockTitle(), LanText.blockText(hosting),
				new CharSequence[] { glueLabel("CANCEL"), LauncherText.get("lan_leave_lobby"), LauncherText.get("lan_back_to_lobby") },
				new Runnable[] { null, () -> this.activity.lobbyPage.leave(proceed), () -> showLan() });
	}
}
