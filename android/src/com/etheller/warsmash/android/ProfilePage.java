package com.etheller.warsmash.android;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.etheller.warsmash.launcher.AchievementDefs;
import com.etheller.warsmash.launcher.FrameGeometry;
import com.etheller.warsmash.launcher.GameCatalog;
import com.etheller.warsmash.launcher.ProfileData;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.PortraitLocks;
import com.etheller.warsmash.launcher.SkinArt;

/** Player Profile: the Summary tabs live in {@link ProfileSummaryPage}; here the profile list and its dialogs. */
final class ProfilePage extends ProfileViews {
	/** Choose Portrait was tapped and its window is not open yet: a second tap opens no second one. */
	private boolean readingPortraits;
	private final ProfileSummaryPage summary;
	/** The data of every profile while the list shows; read when it opens. */
	private java.util.Map<String, ProfileData> listData;

	/** The tab the page opens on the next time; the Summary but for a launcher that comes back where it was. */
	private int openTab = ProfileSummaryPage.TAB_SUMMARY;
	/** The generation of the page that shows the profile list. */
	private int listGeneration = -1;

	ProfilePage(final LauncherActivity activity) {
		super(activity);
		this.summary = new ProfileSummaryPage(activity);
	}

	/** A profile portrait of the skin; the first one stands in for one the game data lacks. */
	Bitmap portraitBitmap(final int index) {
		final Bitmap chosen = this.activity.art.bitmap(SkinArt.portraitFile(index));
		return chosen != null ? chosen : this.activity.art.bitmap(SkinArt.portraitFile(0));
	}

	/** Player Profile: the Summary of the current profile, which is read again each time the page is opened. */
	void showProfile() {
		this.summary.forget();
		this.summary.show(ProfileSummaryPage.TAB_SUMMARY);
	}

	/** The profile's page on one of its tabs. */
	void showTab(final int tab) {
		this.summary.forget();
		this.summary.show(tab);
	}

	void openTab(final int tab) {
		this.openTab = tab;
	}

	void showOpenTab() {
		final int tab = this.openTab;
		this.openTab = ProfileSummaryPage.TAB_SUMMARY;
		showTab(tab);
	}

	int shownTab() {
		return this.summary.tab();
	}

	/** Back from the profile list goes to the Summary under it, as its red X does; false when the list is not shown. */
	boolean leaveList() {
		if (this.listGeneration != this.activity.generation) {
			return false;
		}
		showProfile();
		return true;
	}

	/** Profile List: every profile; the one tapped shows what can be done with it. */
	void showProfileList(final String chosen) {
		final List<String> names = this.activity.profiles.names();
		final String current = this.activity.profiles.current();
		final String selected = (chosen != null) && names.contains(chosen) ? chosen : current;
		if ((this.listData == null) || !this.listData.keySet().containsAll(names) || (this.activity.campaigns == null)) {
			readList(names, selected);
			return;
		}
		final LauncherBoard b = this.activity.board;
		final boolean t = b.tablet;
		final FrameLayout view = this.activity.homePage.shell(LauncherActivity.RAIL_NONE);
		final float fullH = b.contentH + b.fullExtra() + b.profileLift();
		final FrameLayout content = contentLifted(view, b.fullExtra());
		final FrameLayout panel = framed(content, 0, 0, b.contentW, fullH);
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
		final LinearLayout rows = scrollList(panel, frame, rowsTop, rowW, listH);
		View selectedRow = null;
		for (final String name : names) {
			final View row = listRow(name, name.equals(selected), name.equals(current), rowW, rowH);
			rows.addView(row, new LinearLayout.LayoutParams(MATCH, px(rowH)));
			if (name.equals(selected)) {
				selectedRow = row;
			}
		}
		if (selectedRow != null) {
			reveal(selectedRow);
		}
		final EditText field = nameField(t ? 34 : 24);
		final float fieldW = b.contentW - (2 * fieldInset) - addW - gap;
		place(panel, field, fieldInset, fieldY + ((addOuter - fieldH) / 2), fieldW, fieldH);
		final LauncherKit.GlueButton add = actionButton(glueLabel("KEY_ADD"), fieldH, t ? 34 : 26, v -> {
			final String typed = field.getText().toString();
			if (this.activity.profiles.check(typed, null) == Profiles.NameProblem.NONE) {
				this.activity.profiles.create(typed,
						newPortraits(this.listData.get(names.get(0)).achievements).first(), false);
				this.activity.dialogs.hideKeyboard(field);
				this.listData = null;
				showProfileList(typed.trim());
			}
		});
		add.setEnabled(false);
		place(panel, add, fieldInset + fieldW + gap, fieldY, addW, addOuter);
		watchName(field, null, add, null);
		doneTaps(field, add);
		// The list closes with the red X in the corner; the Summary is under it.
		final float closeSize = d(72, 44);
		final LauncherKit.GlueButton close = rowDelete(closeSize, glueLabel("BACK"),
				v -> showProfile());
		place(panel, close, b.contentW - closeSize - d(40, 14), d(20, 8), closeSize, closeSize);
		this.activity.setPage(view, LauncherActivity.PAGE_PROFILE);
		this.listGeneration = this.activity.generation;
	}

	/** Reads the progress of every profile, then shows the list again. */
	private void readList(final List<String> names, final String selected) {
		final int generation = loadingPage(LauncherActivity.RAIL_NONE, LauncherActivity.PAGE_PROFILE);
		this.listGeneration = generation;
		final Runnable read = () -> {
			final Thread reader = new Thread(() -> {
				LauncherDisk.WORK.finish();
				final java.util.Map<String, ProfileData> found = new java.util.HashMap<>();
				final com.etheller.warsmash.launcher.AchievementDefs achievements = this.activity.catalog.achievementDefs();
				for (final String name : names) {
					found.put(name, ProfileData.load(this.activity.profiles, name, this.activity.campaigns, achievements));
				}
				this.activity.runOnUiThread(() -> {
					if ((generation != this.activity.generation) || (this.activity.shown != LauncherActivity.PAGE_PROFILE)) {
						return;
					}
					this.listData = found;
					showProfileList(selected);
				});
			}, "profile-list");
			reader.start();
		};
		if (this.activity.campaigns != null) {
			read.run();
			return;
		}
		this.activity.catalog.campaigns(found -> {
			if ((found != null) && (generation == this.activity.generation)
					&& (this.activity.shown == LauncherActivity.PAGE_PROFILE)) {
				this.activity.campaigns = found;
				read.run();
			}
		});
	}

	/** A profile of the list: portrait, name, level, tier and creation date; the chosen one has the actions instead. */
	private View listRow(final String name, final boolean chosen, final boolean current, final float w,
			final float h) {
		final ProfileData data = this.listData.get(name);
		final FrameLayout row = new FrameLayout(this.activity);
		final float margin = d(6, 4);
		rowBack(row, 0, margin, w, h - (2 * margin), chosen);
		final float portrait = h - d(40, 28);
		final float x = d(24, 12);
		place(row, framedPicture(portraitBitmap(this.activity.profiles.portrait(name)), portrait), x, (h - portrait) / 2,
				portrait, portrait);
		final float nameX = x + portrait + d(30, 18);
		final int gold = this.activity.art.gold();
		final float nameSize = d(46, 26);
		final float nameW = (w * 0.38f) - nameX - d(50, 30);
		final TextView title = fitWidth(text(name, nameSize, current ? gold : this.activity.art.text()), 0.6f);
		title.setGravity(Gravity.CENTER_VERTICAL);
		place(row, title, nameX, (h / 2) - d(52, 36), nameW, nameSize * 1.5f);
		if (current) {
			final float mark = d(40, 26);
			final ImageView crown = picture(SkinArt.ICON_LEADER, ImageView.ScaleType.FIT_CENTER);
			place(row, crown, nameX + Math.min(nameW, name.length() * nameSize * 0.6f) + d(12, 6),
					(h / 2) - d(46, 31), mark, mark);
			final View tap = new View(this.activity);
			hint(tap, getString(R.string.profile_current));
			place(row, tap, nameX + nameW, (h / 2) - d(52, 36), d(80, 40), d(60, 40));
		}
		final float levelSize = d(44, 28);
		place(row, playerIcon(data, levelSize), nameX, (h / 2) + d(6, 2), levelSize, levelSize);
		label(row, glue("LEVEL") + " " + data.progress.level.level, d(34, 20), this.activity.art.text2(),
				nameX + levelSize + d(14, 8), (h / 2) + d(6, 2) + (levelSize / 2), w * 0.3f, LEFT);
		final float badge = h * 0.78f;
		final float badgeX = w * 0.40f;
		place(row, badge(data.tier, badge, false), badgeX, (h - badge) / 2, badge, badge);
		label(row, tierName(data.tier), d(40, 22), data.tier > 0 ? gold : this.activity.art.text2(),
				badgeX + badge + d(20, 10), h / 2, w * 0.2f, LEFT);
		if (chosen) {
			rowActions(row, name, current, w, h);
		}
		else {
			final String date = this.activity.profiles.created(name) > 0
					? new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date(this.activity.profiles.created(name)))
					: "-";
			label(row, date, d(32, 20), this.activity.art.text2(), w - d(300, 150) - d(30, 14), h / 2, d(300, 150),
					RIGHT);
		}
		final View hit = new View(this.activity);
		onTap(hit, false, v -> showProfileList(name));
		row.addView(hit, 0, new FrameLayout.LayoutParams(MATCH, MATCH));
		row.setContentDescription(name);
		return row;
	}

	/** Rename, Delete and Select of the chosen row; the current profile is already selected. */
	private void rowActions(final FrameLayout row, final String name, final boolean current, final float w,
			final float h) {
		final float size = h * 0.6f;
		final float gap = d(20, 10);
		float x = w - d(30, 14) - size;
		if (!current) {
			final LauncherKit.GlueButton select = button("", size, 20, v -> {
				this.activity.profiles.select(name);
				profileChanged();
				this.activity.homePage.showHome();
			});
			select.setTone(LauncherKit.GlueButton.TONE_CONFIRM);
			select.setIcon(this.activity.art.bitmap(this.activity.art.has(SkinArt.READY_YES) ? SkinArt.READY_YES
					: SkinArt.CHECKBOX_CHECK));
			final String tip = LauncherKit.glueText(glue("KEY_SELECT")).toString();
			select.setContentDescription(tip);
			hint(select, tip);
			place(row, select, x, (h - size) / 2, size, size);
			x -= size + gap;
		}
		final LauncherKit.GlueButton delete = rowDelete(size, glueLabel("KEY_DELETE"), v -> askDeleteProfile(name));
		delete.setEnabled(this.activity.profiles.names().size() > 1);
		hint(delete, LauncherKit.glueText(glue("KEY_DELETE")).toString());
		place(row, delete, x, (h - size) / 2, size, size);
		x -= size + gap;
		final String rename = getString(R.string.profile_rename).replace("…", "");
		final LauncherKit.GlueButton edit = editButton(size, rename, v -> showRename(name));
		hint(edit, rename);
		place(row, edit, x, (h - size) / 2, size, size);
	}

	/** The campaign list follows the edition, so the progress read for the other one no longer fits. */
	void editionChanged() {
		this.listData = null;
		this.summary.forget();
	}

	/** The current profile changed: its progress and saves are read again. */
	private void profileChanged() {
		this.activity.campaigns = null;
		this.listData = null;
		this.summary.forget();
		this.activity.loadPage.saves = null;
	}

	/** The portraits a new profile may have: the ones that are no achievement's reward. */
	private PortraitLocks newPortraits(final AchievementDefs achievements) {
		return PortraitLocks.of(achievements, null, this.activity.art.reforged(), PortraitLocks.NO_PORTRAIT,
				this::hasPortrait);
	}

	private boolean hasPortrait(final int index) {
		return this.activity.art.has(SkinArt.portraitFile(index));
	}

	/** Keeps the confirming button enabled only for a usable name, and says why another one is not. */
	private void watchName(final EditText field, final String renaming, final View confirm, final TextView problem) {
		final Runnable check = () -> {
			final String typed = field.getText().toString();
			final Profiles.NameProblem found = this.activity.profiles.check(typed, renaming);
			confirm.setEnabled(found == Profiles.NameProblem.NONE);
			if (problem != null) {
				problem.setText(found == Profiles.NameProblem.EMPTY
						? glue("PROFILE_NEEDS_A_NAME", getString(R.string.profile_needs_name))
						: found == Profiles.NameProblem.TAKEN ? getString(R.string.profile_name_taken)
								: found == Profiles.NameProblem.CHARACTERS
										? getString(R.string.profile_name_characters)
										: "");
			}
		};
		afterTextChanged(field, check);
		check.run();
	}

	/**
	 * The portraits to pick from, a race under its name (one scrolling row on the phone's first profile); the chosen
	 * one glows and is scrolled into sight.
	 *
	 * @param tips what a long press on a locked portrait tells, or null to leave the locked ones out
	 */
	private View portraitGrid(final int[] chosen, final PortraitLocks locks,
			final Function<AchievementDefs.Def, String> tips, final int columns, final float cell, final float gap,
			final boolean oneRow) {
		final List<ImageView> glows = new ArrayList<>();
		final Map<ImageView, View[]> items = new HashMap<>();
		final LinearLayout lines = new LinearLayout(this.activity);
		lines.setOrientation(oneRow ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
		lines.setClipChildren(false);
		// The chosen portrait's frame reaches past its cell: room above the first row and below the last for it.
		final FrameGeometry reach = frameOfChosen();
		final int room = px(portraitRoom(cell));
		lines.setPadding(room, room, room, room);
		// The frame is drawn in that room, which the padding clip would cut off.
		lines.setClipToPadding(false);
		final View[] chosenItem = new View[1];
		int number = 0;
		for (final SkinArt.PortraitGroup group : this.activity.cache.portraitGroups()) {
			final List<Integer> found = new ArrayList<>();
			for (final int portrait : group.portraits) {
				if ((portrait >= 0) && hasPortrait(portrait) && ((tips != null) || !locks.isLocked(portrait))) {
					found.add(portrait);
				}
			}
			if (found.isEmpty()) {
				continue;
			}
			if (oneRow && (number > 0)) {
				lines.addView(new View(this.activity), new LinearLayout.LayoutParams(px(gap * 2), 1));
			}
			if (!oneRow && (group.key != null)) {
				final TextView header = text(glueLabel(group.key), Math.max(24, cell * 0.16f),
						this.activity.art.gold());
				final LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(MATCH,
						ViewGroup.LayoutParams.WRAP_CONTENT);
				headerParams.topMargin = number > 0 ? px(gap) : 0;
				headerParams.bottomMargin = px(gap / 2);
				lines.addView(header, headerParams);
			}
			LinearLayout line = null;
			for (int i = 0; i < found.size(); i++) {
				final int portrait = found.get(i);
				if (oneRow) {
					line = lines;
				}
				else if ((i % columns) == 0) {
					line = new LinearLayout(this.activity);
					final LinearLayout.LayoutParams lineParams = new LinearLayout.LayoutParams(MATCH, px(cell));
					lineParams.bottomMargin = px(gap);
					lines.addView(line, lineParams);
				}
				final FrameLayout item = new FrameLayout(this.activity);
				final ImageView picture = new ImageView(this.activity);
				picture.setScaleType(ImageView.ScaleType.FIT_XY);
				picture.setImageBitmap(portraitBitmap(portrait));
				item.addView(picture, new FrameLayout.LayoutParams(MATCH, MATCH));
				final ImageView glow = new FrameGlow(this.activity, reach);
				glow.setScaleType(ImageView.ScaleType.FIT_XY);
				glow.setImageBitmap(this.activity.art.bitmap(SkinArt.PORTRAIT_ACTIVE));
				if (!this.activity.art.reforged()) {
					// The command card draws its active glow additively.
					final android.graphics.Paint add = new android.graphics.Paint();
					add.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.ADD));
					glow.setLayerType(View.LAYER_TYPE_HARDWARE, add);
				}
				glow.setVisibility(portrait == chosen[0] ? View.VISIBLE : View.INVISIBLE);
				if (portrait == chosen[0]) {
					chosenItem[0] = oneRow ? item : line;
				}
				item.addView(glow, glowParams(cell));
				item.setClipChildren(false);
				line.setClipChildren(false);
				items.put(glow, new View[] { item, line });
				if (portrait == chosen[0]) {
					item.setTranslationZ(2);
					line.setTranslationZ(2);
				}
				glows.add(glow);
				number++;
				item.setContentDescription(getString(R.string.profile_portrait) + " " + number);
				final AchievementDefs.Def lockedBy = locks.lockedBy(portrait);
				if (lockedBy != null) {
					picture.setColorFilter(grey(0.45f));
					hint(item, tips.apply(lockedBy));
				}
				else {
					onTap(item, false, v -> {
						chosen[0] = portrait;
						for (final ImageView other : glows) {
							other.setVisibility(other == glow ? View.VISIBLE : View.INVISIBLE);
							// The frame lies over the neighbours it reaches, so its picture and row are drawn last.
							final View[] owners = items.get(other);
							owners[0].setTranslationZ(other == glow ? 2 : 0);
							owners[1].setTranslationZ(other == glow ? 2 : 0);
						}
					});
				}
				final LinearLayout.LayoutParams itemParams = new LinearLayout.LayoutParams(px(cell), px(cell));
				itemParams.rightMargin = px(gap);
				line.addView(item, itemParams);
			}
		}
		if (oneRow) {
			final HorizontalScrollView scroll = new HorizontalScrollView(this.activity);
			scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
			scroll.addView(lines);
			if (chosenItem[0] != null) {
				scroll.post(() -> scroll.scrollTo(Math.max(0, chosenItem[0].getLeft() - px(cell)), 0));
			}
			return scroll;
		}
		final ScrollView scroll = new LauncherScroll(this.activity);
		scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
		scroll.addView(lines);
		if (chosenItem[0] != null) {
			scroll.post(() -> scroll.scrollTo(0, Math.max(0, chosenItem[0].getTop() - px(cell / 2))));
		}
		return scroll;
	}

	private FrameGeometry frameOfChosen() {
		return this.activity.art.reforged() ? this.activity.art.geometry(SkinArt.PORTRAIT_ACTIVE) : FrameGeometry.WHOLE;
	}

	/** How far the chosen portrait's frame reaches past its cell on every side, in design units; none for a glow. */
	private float portraitRoom(final float cell) {
		return cell * (frameOfChosen().fitScale() - 1) / 2;
	}

	/** The frame is drawn only outside its opening, so that its soft inner shadow never lies on the portrait. */
	private static final class FrameGlow extends ImageView {
		private final FrameGeometry frame;

		FrameGlow(final Context context, final FrameGeometry frame) {
			super(context);
			this.frame = frame;
		}

		@Override
		protected void onDraw(final Canvas canvas) {
			if (this.frame == FrameGeometry.WHOLE) {
				super.onDraw(canvas);
				return;
			}
			canvas.save();
			canvas.clipOutRect(Math.round(getWidth() * this.frame.fitLeft), Math.round(getHeight() * this.frame.fitTop),
					Math.round(getWidth() * this.frame.fitRight), Math.round(getHeight() * this.frame.fitBottom));
			super.onDraw(canvas);
			canvas.restore();
		}
	}

	/**
	 * Where the chosen portrait's frame goes in its cell. Reforged's frame is drawn so large that its opening is the
	 * cell (fitted from the art's own edge, each way): it surrounds the portrait instead of lying on it. The classic glow is the cell's own size.
	 */
	private FrameLayout.LayoutParams glowParams(final float cell) {
		final FrameGeometry frame = this.activity.art.reforged() ? this.activity.art.geometry(SkinArt.PORTRAIT_ACTIVE)
				: FrameGeometry.WHOLE;
		if (frame == FrameGeometry.WHOLE) {
			return new FrameLayout.LayoutParams(MATCH, MATCH);
		}
		final float width = cell * frame.fitScaleX();
		final float height = cell * frame.fitScaleY();
		final FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(px(width), px(height));
		params.gravity = Gravity.TOP | Gravity.START;
		params.leftMargin = px((cell / 2) - (width * frame.fitCentreX()));
		params.topMargin = px((cell / 2) - (height * frame.fitCentreY()));
		return params;
	}

	/** No profile yet: New Profile over Home, which only Create or Skip close. */
	void showFirstProfile() {
		final LauncherBoard b = this.activity.board;
		final boolean t = b.tablet;
		final float w = t ? 2200 : 1568;
		final float h = t ? 1600 : 688;
		final FrameLayout box = this.activity.dialogs.dialogBox(w, h);
		if (box == null) {
			return;
		}
		this.activity.dialogs.dialogLocked = true;
		final float inset = t ? 80 : 40;
		final float inner = w - (2 * inset);
		final EditText field = nameField(t ? 36 : 26);
		final TextView problem = text("", t ? 26 : 18, ERROR);
		// The game data's list of achievements is read apart; until it is there the engine's own one stands in for it.
		final int[] first = { newPortraits(AchievementDefs.classic()).first() };
		final int[] portrait = { first[0] };
		final FrameLayout grid = new FrameLayout(this.activity);
		final Function<PortraitLocks, View> portraits;
		final float buttonY = h - (t ? 72 : 32) - actionH(b.buttonH);
		if (t) {
			place(box, text(glueLabel("NEW_PROFILE"), b.title, this.activity.art.gold()), inset, 64, inner,
					-1);
			place(box, lines(getString(R.string.profile_message), b.body, this.activity.art.text(), 2), inset, 140,
					inner, -1);
			place(box, field, inset, 210, inner, 120);
			place(box, problem, inset, 340, inner, -1);
			place(box, text(getString(R.string.profile_portrait), b.body, this.activity.art.gold()), inset, 392, inner,
					-1);
			final int columns = 8;
			final float cell = 220;
			final float gridW = (columns * (cell + 20)) - 20;
			portraits = locks -> portraitGrid(portrait, locks, null, columns, cell, 20, false);
			final float room = portraitRoom(cell);
			place(box, grid, inset + ((inner - gridW) / 2) - room, 446, gridW + (2 * room), buttonY - 446 - 32);
		}
		else {
			// On the phone the field is at the top, where the keyboard leaves it in sight.
			place(box, field, inset, 14, inner, 72);
			final float problemW = inner * 0.42f;
			place(box, fitWidth(problem, 0.6f), inset, 90, problemW, -1);
			place(box, fitWidth(text(getString(R.string.profile_message), 20, this.activity.art.text2()), 0.6f),
					inset + problemW + 16, 90, inner - problemW - 16, -1);
			portraits = locks -> portraitGrid(portrait, locks, null, 0, 176, 12, true);
			final float room = portraitRoom(176);
			place(box, grid, inset - room, 130 - room, inner + (2 * room), 176 + 12 + (2 * room));
			// The keyboard hides the portraits and the buttons take their place, right under the error line.
			this.activity.dialogs.dialogFoldTop = 118;
		}
		final float buttonW = t ? 440 : 360;
		final float buttonGap = t ? 32 : 24;
		final float rowX = (w - ((2 * buttonW) + buttonGap)) / 2;
		final LauncherKit.GlueButton skip = actionButton(getString(R.string.profile_skip), b.buttonH, b.buttonText, v -> {
			final String fallback = glue("PLAYER");
			if (this.activity.profiles.check(fallback, null) == Profiles.NameProblem.NONE) {
				this.activity.profiles.create(fallback, first[0], true);
			}
			else {
				this.activity.profiles.select(fallback);
			}
			this.activity.dialogs.closeDialog();
			profileChanged();
			this.activity.homePage.showHome();
		});
		place(box, skip, rowX, buttonY, buttonW, actionH(b.buttonH));
		final LauncherKit.GlueButton create = actionButton(getString(R.string.profile_create), b.buttonH, b.buttonText,
				v -> {
					this.activity.profiles.create(field.getText().toString(), portrait[0], true);
					this.activity.dialogs.closeDialog();
					profileChanged();
					this.activity.homePage.showHome();
				});
		create.setTone(LauncherKit.GlueButton.TONE_CONFIRM);
		place(box, create, rowX + buttonW + buttonGap, buttonY, buttonW, actionH(b.buttonH));
		watchName(field, null, create, problem);
		this.activity.dialogs.typeInDialog(field);
		this.activity.dialogs.dialogFold = grid;
		this.activity.dialogs.dialogButtons = new View[] { skip, create };
		problem.setText("");
		doneTaps(field, create);
		final GameCatalog catalog = this.activity.catalog;
		new Thread(() -> {
			final AchievementDefs achievements = catalog.achievementDefs();
			this.activity.runOnUiThread(() -> {
				final PortraitLocks locks = newPortraits(achievements);
				first[0] = locks.first();
				portrait[0] = first[0];
				grid.addView(portraits.apply(locks), new FrameLayout.LayoutParams(MATCH, MATCH));
			});
		}, "profile-portraits").start();
	}

	/** Choose Portrait: what the profile reached is read first, for the portraits that are still locked. */
	void showChoosePortrait(final String name) {
		if (this.readingPortraits) {
			return;
		}
		this.readingPortraits = true;
		final int generation = this.activity.generation;
		final GameCatalog.Campaigns campaigns = this.activity.campaigns;
		new Thread(() -> {
			LauncherDisk.WORK.finish();
			final ProfileData data = ProfileData.load(this.activity.profiles, name, campaigns,
					this.activity.catalog.achievementDefs());
			this.activity.runOnUiThread(() -> {
				this.readingPortraits = false;
				if ((generation == this.activity.generation) && (this.activity.shown == LauncherActivity.PAGE_PROFILE)) {
					choosePortrait(data);
				}
			});
		}, "profile-portraits").start();
	}

	/**
	 * Every portrait of the skin, the profile's own marked and the rewards of achievements it has not reached locked;
	 * OK keeps the one tapped.
	 */
	private void choosePortrait(final ProfileData data) {
		final String name = data.name;
		final LauncherBoard b = this.activity.board;
		final boolean t = b.tablet;
		final int columns = 8;
		final float cell = t ? 240 : 168;
		final float gap = t ? 24 : 12;
		final float w = t ? 2400 : 1568;
		final float gridY = t ? 140 : 84;
		final float h = t ? 1760 : 704;
		final FrameLayout box = this.activity.dialogs.dialogBox(w, h);
		if (box == null) {
			return;
		}
		final float inset = t ? 72 : 36;
		place(box, text(getString(R.string.profile_choose_portrait), b.title, this.activity.art.gold()), inset,
				t ? 56 : 28,
				w - (2 * inset), -1);
		final int[] portrait = { this.activity.profiles.portrait(name) };
		final PortraitLocks locks = PortraitLocks.of(data.achievements, data.progress, this.activity.art.reforged(),
				portrait[0], this::hasPortrait);
		final ProfileAchievementsPage achievements = new ProfileAchievementsPage(this.activity);
		achievements.bind(data);
		final float gridW = (columns * (cell + gap)) - gap;
		final float buttonY = h - (t ? 64 : 28) - actionH(b.buttonH);
		final float room = portraitRoom(cell);
		place(box, portraitGrid(portrait, locks, achievements::tipOf, columns, cell, gap, false),
				((w - gridW) / 2) - room, gridY, gridW + (2 * room), buttonY - gridY - (t ? 24 : 12));
		final float buttonW = t ? 400 : 320;
		place(box, actionButton(glueLabel("CANCEL"), b.buttonH, b.buttonText,
				v -> this.activity.dialogs.closeDialog()),
				w - inset - (2 * buttonW) - 24, buttonY, buttonW, actionH(b.buttonH));
		place(box, actionButton(glueLabel("OK", getString(R.string.game_ok)), b.buttonH, b.buttonText, v -> {
			this.activity.profiles.setPortrait(name, portrait[0]);
			this.activity.dialogs.closeDialog();
			this.listData = null;
			showProfile();
		}), w - inset - buttonW, buttonY, buttonW, actionH(b.buttonH));
	}

	/** Rename: the same name rules as a new profile; the folder with the saves moves along. */
	private void showRename(final String name) {
		final LauncherBoard b = this.activity.board;
		final boolean t = b.tablet;
		final float w = t ? 1400 : 1080;
		// Short on the phone, so that the title, the field and the buttons all stay above the keyboard: the title
		// and the field share a row, the error line stands beside the buttons.
		final float rowY = 12;
		final float rowH = 84;
		final float h = t ? 780 + (actionH(b.buttonH) - b.buttonH) : rowY + rowH + 8 + actionH(b.buttonH) + 12;
		final FrameLayout box = this.activity.dialogs.dialogBox(w, h);
		if (box == null) {
			return;
		}
		final float inset = t ? 80 : 40;
		final float inner = w - (2 * inset);
		// On the phone the title and the field share a row; a longer title takes a little of the field's room.
		final float titleW = Math.min(520, Math.max(360,
				this.activity.dialogs.measure.width(getString(R.string.profile_rename_title), b.title) + 4));
		if (t) {
			place(box, fitWidth(text(getString(R.string.profile_rename_title), b.title, this.activity.art.gold()), 0.6f), inset, 70,
					inner, -1);
		}
		else {
			place(box, fitWidth(text(getString(R.string.profile_rename_title), b.title, this.activity.art.gold()), 0.6f), inset,
					rowY + ((rowH - (b.title * 1.2f)) / 2), titleW, -1);
		}
		final EditText field = nameField(t ? 36 : 26);
		field.setText(name);
		field.setSelection(name.length());
		if (t) {
			place(box, field, inset, 180, inner, 120);
		}
		else {
			place(box, field, inset + titleW + 20, rowY, inner - titleW - 20, rowH);
		}
		final TextView problem = text("", t ? 26 : 18, ERROR);
		final float buttonY = h - (t ? 72 : 12) - actionH(b.buttonH);
		final float buttonW = t ? 400 : 320;
		if (t) {
			place(box, problem, inset, 316, inner, -1);
		}
		else {
			place(box, problem, inset, buttonY + ((actionH(b.buttonH) - 48) / 2),
					w - inset - (2 * buttonW) - 24 - 16 - inset, 48);
		}
		place(box, actionButton(glueLabel("CANCEL"), b.buttonH, b.buttonText,
				v -> this.activity.dialogs.closeDialog()),
				w - inset - (2 * buttonW) - 24, buttonY, buttonW, actionH(b.buttonH));
		final LauncherKit.GlueButton ok = actionButton(glueLabel("OK", getString(R.string.game_ok)), b.buttonH,
				b.buttonText, v -> {
					final String typed = field.getText().toString().trim();
					this.activity.dialogs.closeDialog();
					if (!typed.equals(name)) {
						this.activity.profiles.rename(name, typed, LauncherDisk.WORK, renamed -> {
							if (renamed) {
								this.listData = null;
								this.summary.forget();
								// The list may have been drawn again meanwhile, by a tap on another profile.
								if (this.listGeneration == this.activity.generation) {
									showProfileList(typed);
								}
							}
						});
					}
				});
		place(box, ok, w - inset - buttonW, buttonY, buttonW, actionH(b.buttonH));
		watchName(field, name, ok, problem);
		doneTaps(field, ok);
		this.activity.dialogs.typeInDialog(field);
		this.activity.dialogs.showKeyboard(field);
	}

	/** The original question, No first: the profile goes with its saves and campaign progress. */
	private void askDeleteProfile(final String name) {
		if (this.activity.profiles.names().size() <= 1) {
			return;
		}
		final String format = glue("DELETE_PROFILE_MESSAGE", getString(R.string.profile_delete_fallback));
		String question;
		try {
			question = String.format(Locale.ROOT, format, name);
		}
		catch (final RuntimeException e) {
			question = format;
		}
		this.activity.dialogs.showQuestion(question, getString(R.string.profile_delete_line),
				new CharSequence[] { glueLabel("NO", getString(R.string.game_no)),
					glueLabel("KEY_DELETE") },
				new Runnable[] { null, () -> {
					final boolean current = name.equals(this.activity.profiles.current());
					this.activity.profiles.delete(name, LauncherDisk.WORK, () -> {
					});
					if (current) {
						profileChanged();
					}
					this.listData = null;
					this.summary.forget();
					showProfileList(this.activity.profiles.current());
				} }, this.activity.art.bitmap(SkinArt.QUESTION));
	}
}
