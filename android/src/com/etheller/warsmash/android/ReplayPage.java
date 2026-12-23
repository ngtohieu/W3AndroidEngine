package com.etheller.warsmash.android;

import static com.etheller.warsmash.launcher.CustomGame.PLAYER_COLORS;
import static com.etheller.warsmash.launcher.CustomGame.RACES;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_REPLAY;
import static com.etheller.warsmash.launcher.LauncherKeys.KEY_REPLAY_FOLDER;

import java.io.File;
import java.text.DateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.etheller.warsmash.launcher.CampaignChoice;
import com.etheller.warsmash.launcher.FileFolders;
import com.etheller.warsmash.launcher.LaunchRequest;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.LauncherDates;
import com.etheller.warsmash.launcher.SkinArt;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;

/** View Replay: the replays, the facts and players of the one chosen, renaming and deleting them. */
final class ReplayPage extends LauncherViews {
	private List<GameCatalog.ReplayEntry> replays;
	private FrameLayout replayInfo;
	private LauncherKit.GlueButton viewReplayButton;
	private static final float EDIT_SIZE = 56;

	ReplayPage(final LauncherActivity activity) {
		super(activity);
	}

	/** View Replay: laid out as Load Saved Game, as the original's two screens are alike. */
	void showReplays() {
		final LauncherBoard b = this.activity.board;
		final boolean t = b.tablet;
		final FrameLayout view = this.activity.homePage.shell(LauncherActivity.RAIL_REPLAY);
		// On the phone the list reaches the bottom, where the other layout has its buttons.
		final float extra = t ? 0 : b.fullExtra();
		final FrameLayout content = content(view, extra);
		final float listW = t ? 1300 : 700;
		final FrameLayout listPanel = framed(content, 0, 0, listW, b.contentH + extra);
		final float infoX = t ? 1340 : 716;
		this.replayInfo = framed(content, infoX, 0, b.contentW - infoX, b.contentH);
		final float frame = b.pageInset;
		final TextView note = text(getString(R.string.game_loading_list), b.body, this.activity.art.text2());
		place(listPanel, note, frame, frame, listW - (2 * frame), -1);
		final CharSequence watch = this.activity.art.reforged() ? glueLabel("WATCH_REPLAY") : glueLabel("KEY_VIEW_REPLAY");
		// On the phone the main button is as wide as the frame above it, as Load is.
		this.viewReplayButton = t ? action(view, 2, watch, v -> startReplay())
				: action(view, 2, b.contentX + infoX, b.contentW - infoX, watch, v -> startReplay());
		this.viewReplayButton.setTone(LauncherKit.GlueButton.TONE_CONFIRM);
		this.viewReplayButton.setEnabled(false);
		this.activity.setPage(view, LauncherActivity.PAGE_REPLAY);
		final int generation = this.activity.generation;
		this.activity.catalog.replays(found -> {
			if (generation != this.activity.generation) {
				return;
			}
			if (found == null) {
				note.setTextColor(ERROR);
				note.setText(R.string.game_unreadable);
				return;
			}
			this.replays = found;
			if (found.isEmpty()) {
				note.setText(R.string.replay_none);
				return;
			}
			listPanel.removeView(note);
			fillReplays(listPanel, listW - (2 * frame));
		});
	}

	private GameCatalog.ReplayEntry chosenReplay() {
		final String name = this.activity.preferences.getString(KEY_REPLAY, null);
		for (final GameCatalog.ReplayEntry entry : this.replays) {
			if (entry.isChosen(name)) {
				return entry;
			}
		}
		return this.replays.isEmpty() ? null : this.replays.get(0);
	}

	private String raceName(final GameCatalog.ReplayPlayer player) {
		return glue(RACES[player.raceIndex()][0]);
	}

	/** Races as the list's second line names them: "Orc vs Human", or the number of players. */
	private String replayRaces(final GameCatalog.ReplayEntry entry) {
		if (entry.players.size() == 1) {
			return raceName(entry.players.get(0));
		}
		if (entry.players.size() == 2) {
			return raceName(entry.players.get(0)) + " vs " + raceName(entry.players.get(1));
		}
		return entry.players.size() + " " + glue("PLAYERS").toLowerCase(Locale.ROOT);
	}

	private void fillReplays(final FrameLayout listPanel, final float rowW) {
		final LauncherBoard b = this.activity.board;
		final boolean t = b.tablet;
		final float frame = b.pageInset;
		final float rowH = t ? 150 : 96;
		final RowList rows = longList(scrollList(listPanel, frame, frame + (t ? 8 : 4), rowW,
				b.contentH + (t ? 0 : b.fullExtra()) - (2 * frame) - (t ? 8 : 4)));
		final int chosenRow = fillReplays(rows, new FileFolders<>(this.replays, entry -> entry.folder), rowH,
				LauncherDates.brief());
		if (chosenRow >= 0) {
			rows.reveal(chosenRow);
		}
		showReplayInfo(chosenReplay());
	}

	/** The rows of the open folder and of its replays; answers the row of the chosen one, -1 when it is not there. */
	private int fillReplays(final RowList rows, final FileFolders<GameCatalog.ReplayEntry> folders, final float rowH,
			final DateFormat format) {
		final GameCatalog.ReplayEntry chosen = chosenReplay();
		final String open = folders.open(this.activity.preferences.getString(KEY_REPLAY_FOLDER, null), chosen.folder);
		rows.clear();
		int chosenRow = -1;
		for (final FileFolders.Row<GameCatalog.ReplayEntry> line : folders.view(open)) {
			if (line.folder != null) {
				addFolderRow(rows, line.folder, open, KEY_REPLAY_FOLDER, rowH,
						() -> fillReplays(rows, folders, rowH, format));
				continue;
			}
			final int place = rows.count();
			if (line.item == chosen) {
				chosenRow = place;
			}
			rows.add(px(rowH), () -> replayRow(line.item, rowH, format, () -> rows.choose(place)));
		}
		rows.rowsAdded();
		rows.choose(chosenRow);
		return chosenRow;
	}

	private View replayRow(final GameCatalog.ReplayEntry entry, final float rowH, final DateFormat format,
			final Runnable mark) {
		final boolean t = this.activity.board.tablet;
		final boolean playable = entry.playable();
		final LinearLayout row = new LinearLayout(this.activity);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.setPadding(px(t ? 16 : 10), 0, px(t ? 24 : 8), 0);
		final float icon = rowH * (t ? 0.55f : 0.7f);
		final ImageView file = image(entry.melee == null ? SkinArt.ICON_FILE
				: entry.melee ? SkinArt.ICON_MELEE : SkinArt.ICON_UMS, ImageView.ScaleType.FIT_CENTER);
		file.setAlpha(playable ? 1f : 0.4f);
		row.addView(file, new LinearLayout.LayoutParams(px(icon), px(icon)));
		final LinearLayout texts = new LinearLayout(this.activity);
		texts.setOrientation(LinearLayout.VERTICAL);
		final TextView name = text(entry.name, t ? 46 : 28,
				playable ? this.activity.art.text() : LauncherKit.DISABLED);
		name.setSingleLine(true);
		name.setEllipsize(TextUtils.TruncateAt.END);
		texts.addView(name);
		final String second = entry.damaged
				? entry.problemText(glue("REPLAY_CONFIRM_DESC", getString(R.string.replay_other_version)))
				: t ? entry.mapName() + " · " + replayRaces(entry) + " · " + CampaignChoice.elapsed(entry.length)
						+ " · " + entry.version
						: entry.mapName() + " · " + entry.version;
		final TextView detail = fitWidth(text(second, t ? 30 : 19,
				playable ? this.activity.art.text2() : LauncherKit.DISABLED), 0.6f);
		// The version at the end stays, the map's name before it is cut.
		detail.setEllipsize(TextUtils.TruncateAt.MIDDLE);
		texts.addView(detail);
		if (entry.unsupported) {
			texts.addView(fitWidth(text(getString(R.string.replay_not_supported, entry.version), t ? 26 : 17,
					ERROR), 0.6f));
		}
		final LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(0,
				ViewGroup.LayoutParams.WRAP_CONTENT, 1);
		textParams.leftMargin = px(16);
		textParams.rightMargin = px(t ? 0 : 14);
		row.addView(texts, textParams);
		final TextView when = text(t ? format.format(new Date(entry.recorded)) : CampaignChoice.elapsed(entry.length),
				t ? 30 : 19, playable ? this.activity.art.text2() : LauncherKit.DISABLED);
		final LinearLayout.LayoutParams whenParams = new LinearLayout.LayoutParams(
				ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
		whenParams.leftMargin = px(12);
		row.addView(when, whenParams);
		final float deleteSize = rowH * (t ? 0.4f : 0.56f);
		final LinearLayout.LayoutParams deleteParams = new LinearLayout.LayoutParams(px(deleteSize), px(deleteSize));
		deleteParams.leftMargin = px(20);
		row.addView(rowDelete(deleteSize, glue("DELETE") + " " + entry.name, v -> askDeleteReplay(entry)),
				deleteParams);
		row.setContentDescription(entry.unsupported
				? entry.name + ", " + getString(R.string.replay_not_supported, entry.version)
				: entry.name);
		onTap(row, false, v -> {
			mark.run();
			this.activity.preferences.edit().putString(KEY_REPLAY, entry.choice(entry.file.getName())).apply();
			showReplayInfo(entry);
		});
		return row;
	}

	/**
	 * Map Info: the replay's name, the map's minimap, the facts and the players; a replay this engine cannot play says
	 * why instead (the original's Incompatible Replay).
	 */
	private void showReplayInfo(final GameCatalog.ReplayEntry entry) {
		final LauncherBoard b = this.activity.board;
		final boolean t = b.tablet;
		final FrameLayout info = this.replayInfo;
		info.removeAllViews();
		final boolean playable = entry.playable();
		this.viewReplayButton.setEnabled(playable || entry.canTryAnyway());
		final float frame = b.pageInset;
		final float w = b.contentW - (t ? 1340 : 716);
		final float inner = w - (2 * frame);
		final TextView title = text(entry.name, t ? 44 : 28, this.activity.art.text());
		title.setGravity(t ? Gravity.CENTER_HORIZONTAL : Gravity.START);
		title.setSingleLine(true);
		title.setEllipsize(TextUtils.TruncateAt.END);
		if (t) {
			place(info, title, frame, frame, inner, -1);
		}
		else {
			// On the phone the blue edit button stands after the name and renames the replay.
			title.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
			place(info, title, frame, frame, inner - EDIT_SIZE - 10, EDIT_SIZE);
			place(info, editButton(EDIT_SIZE, getString(R.string.replay_rename), v -> showRenameReplay(entry)),
					(frame + inner) - EDIT_SIZE, frame, EDIT_SIZE, EDIT_SIZE);
		}
		final float picture = t ? 400 : 150;
		final ImageView minimap = new ImageView(this.activity);
		minimap.setScaleType(ImageView.ScaleType.FIT_XY);
		minimap.setBackground(minimapFrame(t ? 10 : 6));
		final int rim = px(t ? 10 : 6);
		minimap.setPadding(rim, rim, rim, rim);
		minimap.setImageBitmap(this.activity.art.bitmap(SkinArt.MINIMAP_UNKNOWN));
		if (!playable) {
			minimap.setAlpha(0.5f);
		}
		final float pictureY = frame + (t ? 76 : EDIT_SIZE + 6);
		place(info, minimap, t ? (w - picture) / 2 : frame, pictureY, picture, picture);
		final float factsX = t ? frame + 12 : frame + picture + 14;
		final float factsY = t ? pictureY + picture + 32 : pictureY;
		final float factsW = t ? inner - 24 : inner - picture - 14;
		final float size = t ? 30 : 19;
		final float step = size * 1.6f;
		float y = factsY;
		if (entry.damaged) {
			final TextView reason = lines(
					entry.problemText(glue("REPLAY_CONFIRM_DESC", getString(R.string.replay_other_version))), size, ERROR, 3);
			place(info, reason, factsX, y, factsW, -1);
			return;
		}
		if (t) {
			fact(info, getString(R.string.replay_map), entry.mapName(), factsX, y, factsW, size);
			y += step;
		}
		fact(info, getString(R.string.replay_length), CampaignChoice.elapsed(entry.length), factsX, y, factsW, size);
		y += step;
		fact(info, getString(R.string.replay_recorded),
				LauncherDates.full().format(new Date(entry.recorded)),
				factsX, y, factsW, size);
		y += step;
		final TextView version = fact(info, getString(R.string.replay_version), entry.version, factsX, y, factsW,
				size);
		y += step;
		if (!playable) {
			version.setTextColor(ERROR);
			final String why = entry.problemText(glue("REPLAY_CONFIRM_DESC", getString(R.string.replay_other_version)));
			final TextView reason = lines(entry.unsupported ? why : glue("REPLAY_CONFIRM") + "\n" + why, size, ERROR,
					Integer.MAX_VALUE);
			place(info, reason, factsX, y + (step * 0.3f), factsW, -1);
			// The players start below the lines the reason really takes.
			reason.measure(View.MeasureSpec.makeMeasureSpec(px(factsW), View.MeasureSpec.EXACTLY),
					View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
			y += Math.max(step * 3.5f, (step * 0.6f) + (reason.getMeasuredHeight() * 100f / px(100)));
		}
		else {
			y = Math.max(y, pictureY + picture) + (step * 0.3f);
		}
		final float playersX = t ? factsX : frame;
		final float playersW = t ? factsW : inner;
		final float square = size * 0.8f;
		for (final GameCatalog.ReplayPlayer player : entry.players) {
			if ((y + step) > (b.contentH - frame - (t ? 120 : 4))) {
				break;
			}
			final View color = new View(this.activity);
			color.setBackgroundColor(PLAYER_COLORS[Math.abs(player.color) % PLAYER_COLORS.length]);
			place(info, color, playersX, y + ((step - square) / 2) - (size * 0.15f), square, square);
			final String name = player.name != null ? player.name
					: getString(R.string.replay_computer) + " (" + glue("PLAYER") + " " + (player.slot + 1)
							+ ")";
			final TextView shown = text(name, size, this.activity.art.text());
			shown.setSingleLine(true);
			shown.setEllipsize(TextUtils.TruncateAt.END);
			final boolean symbol = player.raceIndex() > 0;
			place(info, shown, playersX + square + 14, y, (playersW * 0.6f) - (symbol ? size * 1.5f : 0), -1);
			if (symbol) {
				final float mark = size * 1.3f;
				place(info, image(SkinArt.RACE_SYMBOLS[player.raceIndex() - 1], ImageView.ScaleType.FIT_CENTER),
						playersX + (playersW * 0.6f) - (size * 1.4f), y - (size * 0.15f), mark, mark);
			}
			final TextView race = text(raceName(player), size, this.activity.art.text2());
			race.setGravity(Gravity.END);
			place(info, race, playersX + (playersW * 0.6f), y, playersW * 0.4f, -1);
			y += step;
		}
		if (t) {
			final float renameW = 320;
			final float renameH = 112;
			final LauncherKit.GlueButton rename = button(getString(R.string.replay_rename), renameH, b.buttonText,
					v -> showRenameReplay(entry));
			place(info, rename, w - frame - renameW, b.contentH - frame - renameH, renameW, renameH);
		}
		if (entry.mapFile == null) {
			return;
		}
		final int generation = this.activity.generation;
		this.activity.catalog.mapDetails(entry.mapFile, details -> {
			if ((generation != this.activity.generation) || (details == null) || (details.minimap == null)
					|| (chosenReplay() != entry)) {
				return;
			}
			minimap.setImageBitmap(GameCatalog.bitmap(details.minimap));
		});
	}

	private void askDeleteReplay(final GameCatalog.ReplayEntry entry) {
		if (entry == null) {
			return;
		}
		// Destructive: No comes first and is the plain way out.
		this.activity.dialogs.showQuestion(getString(R.string.replay_delete, entry.name), null,
				new CharSequence[] { glueLabel("NO", getString(R.string.game_no)),
					glueLabel("YES", getString(R.string.game_yes)) },
				new Runnable[] { null, () -> {
					LauncherDisk.WORK.run(() -> {
						if (!entry.file.delete()) {
							Log.w(LauncherActivity.TAG, "Unable to delete " + entry.file);
						}
						return null;
					}, nothing -> listAgain());
				} });
	}

	/** Draws the shown list again when its files changed since it was read. */
	void refresh() {
		final List<GameCatalog.ReplayEntry> read = this.replays;
		final int generation = this.activity.generation;
		if (read == null) {
			return;
		}
		this.activity.catalog.replays(found -> {
			if ((generation == this.activity.generation) && !this.activity.launching && (found != null)
					&& (read == this.replays) && !GameCatalog.sameReplays(read, found)) {
				showReplays();
			}
		});
	}

	/** The list as it is on the disk now, unless another page was opened meanwhile. */
	private void listAgain() {
		if (this.activity.shown == LauncherActivity.PAGE_REPLAY) {
			showReplays();
		}
	}

	/** The replay chosen is not the file the list was read with: it is played as it is now, or told to be gone. */
	void launchAnew(final String file, final int returnPage) {
		final int generation = this.activity.generation;
		this.activity.catalog.replays(found -> {
			if (generation != this.activity.generation) {
				return;
			}
			final GameCatalog.ReplayEntry entry = GameCatalog.replayOf(found, file);
			if ((entry != null) && !entry.damaged) {
				play(entry, returnPage);
				return;
			}
			listAgain();
			this.activity.dialogs.showMessage(getString(R.string.game_not_started), getString(R.string.replay_damaged));
		});
	}

	private void startReplay() {
		final GameCatalog.ReplayEntry entry = this.replays == null ? null : chosenReplay();
		if (entry != null) {
			play(entry, LauncherActivity.PAGE_REPLAY);
		}
	}

	/** Plays a replay of the list, as its page does; the launcher is on {@code returnPage} again when it is over. */
	void play(final GameCatalog.ReplayEntry entry, final int returnPage) {
		if (entry.playable()) {
			this.activity.launchGame(LaunchRequest.replay(entry), returnPage);
		}
		else if (entry.canTryAnyway()) {
			// The original asks before it plays a replay of another version, ignoring the recorded checksums.
			this.activity.dialogs.showQuestion(glue("REPLAY_CONFIRM"),
					entry.problemText(glue("REPLAY_CONFIRM_DESC", getString(R.string.replay_other_version))),
					new CharSequence[] { glueLabel("NO", getString(R.string.game_no)),
						glueLabel("YES", getString(R.string.game_yes)) },
					new Runnable[] { null, () -> this.activity.launchGame(LaunchRequest.replay(entry, true),
							returnPage) });
		}
	}

	/** Rename Replay: in the top half on the phone, so that it shows above the keyboard. */
	private void showRenameReplay(final GameCatalog.ReplayEntry entry) {
		final LauncherBoard b = this.activity.board;
		final boolean t = b.tablet;
		final float w = t ? 1400 : 1080;
		// The title and the field share a row on the phone, so that everything stays above the keyboard.
		final float rowH = 84;
		final float h = t ? 780 : 12 + rowH + 6 + 24 + 6 + b.buttonH + 12;
		final FrameLayout box = this.activity.dialogs.dialogBox(w, h);
		if (box == null) {
			return;
		}
		final float inset = t ? 80 : 40;
		final float inner = w - (2 * inset);
		// On the phone the title and the field share a row; a longer title takes a little of the field's room.
		final float titleW = Math.min(520, Math.max(360,
				this.activity.dialogs.measure.width(getString(R.string.replay_rename_title), b.title) + 4));
		place(box, fitWidth(text(getString(R.string.replay_rename_title), b.title, this.activity.art.gold()), 0.6f), inset,
				t ? 70 : 12 + ((rowH - (b.title * 1.2f)) / 2), t ? inner : titleW, -1);
		final EditText field = nameField(t ? 36 : 26);
		field.setText(entry.name);
		field.setSelection(entry.name.length());
		if (t) {
			place(box, field, inset, 180, inner, 120);
		}
		else {
			place(box, field, inset + titleW + 20, 12, inner - titleW - 20, rowH);
		}
		final TextView path = text("", t ? 26 : 18, this.activity.art.text2());
		path.setSingleLine(true);
		path.setEllipsize(TextUtils.TruncateAt.START);
		place(box, path, inset, t ? 316 : 12 + rowH + 6, inner, -1);
		final float buttonY = h - (t ? 72 : 12) - b.buttonH;
		final float buttonW = t ? 400 : 320;
		place(box, button(glueLabel("CANCEL"), b.buttonH, b.buttonText,
				v -> this.activity.dialogs.closeDialog()),
				w - inset - (2 * buttonW) - 24, buttonY, buttonW, b.buttonH);
		final LauncherKit.GlueButton ok = button(glueLabel("OK", getString(R.string.game_ok)), b.buttonH,
				b.buttonText, v -> {
					final String typed = field.getText().toString().trim();
					this.activity.dialogs.closeDialog();
					final File target = GameCatalog.replayFile(entry, typed);
					if (target.equals(entry.file)) {
						return;
					}
					final Runnable rename = () -> LauncherDisk.WORK.run(() -> GameCatalog.renameReplay(entry, typed),
							renamed -> {
								if ((renamed != null)
										&& entry.isChosen(this.activity.preferences.getString(KEY_REPLAY, null))) {
									this.activity.preferences.edit()
											.putString(KEY_REPLAY, entry.choice(renamed.getName())).apply();
								}
								listAgain();
								if ((renamed == null) && (this.activity.shown == LauncherActivity.PAGE_REPLAY)) {
									this.activity.dialogs.showMessage(entry.name, getString(R.string.replay_damaged));
								}
							});
					LauncherDisk.WORK.run(() -> GameCatalog.replacesReplay(entry, typed), taken -> {
						if (!Boolean.TRUE.equals(taken)) {
							rename.run();
							return;
						}
						if (this.activity.shown != LauncherActivity.PAGE_REPLAY) {
							return;
						}
						this.activity.dialogs.showQuestion(glue("OVERWRITE_REPLAY_MESSAGE",
								getString(R.string.replay_overwrite)), null,
								new CharSequence[] { glueLabel("NO", getString(R.string.game_no)),
									glueLabel("YES", getString(R.string.game_yes)) },
								new Runnable[] { null, rename });
					});
				});
		place(box, ok, w - inset - buttonW, buttonY, buttonW, b.buttonH);
		final Runnable check = () -> {
			final String typed = field.getText().toString().trim();
			final boolean usable = !CSaveStorage.safeName(typed).isEmpty() && (typed.length() <= 64);
			ok.setEnabled(usable);
			path.setText(usable ? GameReplays.FOLDER + "/"
					+ entry.choice(GameCatalog.replayFile(entry, typed).getName()) : "");
		};
		afterTextChanged(field, check);
		check.run();
		doneTaps(field, ok);
		this.activity.dialogs.typeInDialog(field);
		this.activity.dialogs.showKeyboard(field);
	}
}
