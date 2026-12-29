package com.etheller.warsmash.android;


import android.graphics.Bitmap;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.etheller.warsmash.launcher.ProfileData;
import com.etheller.warsmash.launcher.AchievementDefs;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.ProfileProgress;
import com.etheller.warsmash.launcher.ProgressDelta;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;

/**
 * The strips at the top of the screen that tell of a new tier of a campaign, a new level or an unlocked achievement:
 * one slides in, stays about three seconds and slides out, and the next follows. Nothing is asked of the player and the
 * page under a strip stays in use. The notices wait in the profile's progress file, so that those of a game that went
 * straight on to the next mission are shown on the next launcher screen.
 */
final class ProfileToasts extends ProfileViews {
	private static final long SLIDE_MILLIS = 250;
	private static final long HOLD_MILLIS = 3000;

	private final ProfileAchievementsPage achievementPage;
	private boolean running;
	/** Set when the profile's file may hold notices that were not looked at yet. */
	private boolean dirty = true;
	private boolean loadingCampaigns;
	private boolean waitingForGame;
	/** The notices of this run that were shown one by one. */
	private int shown;
	private View strip;

	ProfileToasts(final LauncherActivity activity) {
		super(activity);
		this.achievementPage = new ProfileAchievementsPage(activity);
	}

	/** The file of the profile's progress holds new notices. */
	void markDirty() {
		this.dirty = true;
	}

	/** Starts showing the waiting notices when there are any and the launcher is ready to show them. */
	void poke() {
		if (this.running || !this.dirty || (this.activity.art == null)
				|| (this.activity.shown == LauncherActivity.PAGE_PREP) || this.activity.goingOn) {
			return;
		}
		if (this.activity.campaigns == null) {
			// The campaigns tell which missions a campaign has, which the tier and the chapters' achievements need.
			if (!this.loadingCampaigns) {
				this.loadingCampaigns = true;
				this.activity.catalog.campaigns(found -> {
					this.loadingCampaigns = false;
					if (found == null) {
						return;
					}
					if (this.activity.campaigns == null) {
						this.activity.campaigns = found;
					}
					poke();
				});
			}
			return;
		}
		// Works the last game out first, which puts its notices in the file.
		if (this.activity.returnDeltaBusy()) {
			if (!this.waitingForGame) {
				this.waitingForGame = true;
				this.activity.returnDeltaThen(() -> {
					this.waitingForGame = false;
					poke();
				});
			}
			return;
		}
		final String name = this.activity.profiles.current();
		if ((name == null) || name.isEmpty()) {
			return;
		}
		this.dirty = false;
		this.running = true;
		final Thread reader = new Thread(() -> {
			LauncherDisk.WORK.finish();
			final ProfileData data = ProfileData.load(this.activity.profiles, name, this.activity.campaigns,
					this.activity.catalog.achievementDefs());
			this.activity.runOnUiThread(() -> {
				if (!name.equals(this.activity.profiles.current())) {
					// Another profile was chosen meanwhile; its own notices are looked for.
					this.running = false;
					this.dirty = true;
					poke();
					return;
				}
				if (data.progress.pending.isEmpty()) {
					this.running = false;
					return;
				}
				this.shown = 0;
				this.achievementPage.bind(data);
				next(data);
			});
		}, "profile-toasts");
		reader.start();
	}

	private void next(final ProfileData data) {
		final ProfileProgress progress = data.progress;
		ProgressDelta.Toast toast = null;
		while (!progress.pending.isEmpty() && (this.shown < ProgressDelta.SHOWN_SINGLY)
				&& ((toast = ProgressDelta.Toast.parse(progress.pending.get(0))) == null)) {
			progress.pending.remove(0);
		}
		final boolean summary = !progress.pending.isEmpty() && (this.shown >= ProgressDelta.SHOWN_SINGLY);
		if (progress.pending.isEmpty() || (!summary && (toast == null))) {
			save(data);
			this.running = false;
			return;
		}
		final int more;
		if (summary) {
			more = progress.pending.size();
			progress.pending.clear();
		}
		else {
			progress.pending.remove(0);
			more = progress.pending.size();
		}
		save(data);
		this.shown++;
		show(data, summary ? null : toast, more, summary);
	}

	private void save(final ProfileData data) {
		LauncherDisk.WORK.run(this.activity.profiles.progressWriter(data.name, data.progress));
	}

	private void show(final ProfileData data, final ProgressDelta.Toast toast, final int more, final boolean summary) {
		final LauncherBoard b = this.activity.board;
		final boolean reforged = this.activity.art.reforged();
		final float w = d(1000, 560);
		final float h = d(150, 84);
		final float x = (b.width - w) / 2;
		final float y = d(12, 8);
		final FrameLayout view = new FrameLayout(this.activity);
		view.setBackground(panelFrame(d(10, 6), reforged ? Color.argb(0xF2, 0x0C, 0x0C, 0x10) : Color.rgb(0x08, 0x08, 0x10)));
		if (!reforged) {
			// The classic frame is dark metal; a fine gold line inside it is the strip's edge, as Reforged's strip has.
			final float inset = d(10, 6) * 0.9f;
			place(view, lineFrame(true, Math.max(2, px(h * 0.03f)), 1f), inset, inset, w - (2 * inset), h - (2 * inset));
		}
		final float icon = h * 0.7f;
		final float iconX = h * 0.16f;
		final float textX = iconX + icon + (h * 0.18f);
		final float chipW = more > 0 ? h * 0.8f : 0;
		final float textW = w - textX - chipW - (h * 0.3f);
		View mark = null;
		CharSequence header = "";
		CharSequence name = "";
		String tip = null;
		int tab = ProfileSummaryPage.TAB_SUMMARY;
		if (summary) {
			header = reforged ? glueLabel("TOAST_REWARD_UNLOCKED", getString(R.string.profile_reward_unlocked))
					: getString(R.string.profile_achievement_unlocked);
			name = getString(R.string.profile_tab_achievements);
			tab = ProfileSummaryPage.TAB_ACHIEVEMENTS;
			mark = playerIcon(data, icon);
		}
		else if (toast.kind == ProgressDelta.Toast.ACHIEVEMENT) {
			final AchievementDefs.Def def = data.achievements == null ? null : data.achievements.get(toast.value);
			header = reforged ? glueLabel("TOAST_REWARD_UNLOCKED", getString(R.string.profile_reward_unlocked))
					: getString(R.string.profile_achievement_unlocked);
			name = def == null ? "" : this.achievementPage.noticeName(def);
			final Bitmap art = def == null ? null : this.achievementPage.noticeArt(def);
			// A Hard achievement has the gold frame; the others the plain one.
			final boolean hard = (def != null) && def.difficulties.contains("hard") && !def.difficulties.contains("any");
			mark = iconTile(art, icon, false, hard);
			tab = ProfileSummaryPage.TAB_ACHIEVEMENTS;
		}
		else if (toast.kind == ProgressDelta.Toast.LEVEL) {
			header = getString(R.string.profile_level_up);
			name = getString(R.string.profile_level_n, toast.value);
			mark = playerIcon(data, icon);
		}
		else {
			header = glueLabel("RANK_UP_TITLE", getString(R.string.profile_rank_up));
			final CampaignCatalog.Entry entry = this.activity.campaigns.catalog
					.entryOfProgressSection(com.etheller.warsmash.launcher.ProfileGame.sectionOf(toast.campaign));
			final CharSequence campaign = entry == null ? "" : glueLabel(entry.getData().getName(), entry.getData().getName());
			name = tierName(toast.value) + (campaign.length() > 0 ? " · " + campaign : "");
			mark = badge(toast.value, icon, false);
			tab = ProfileSummaryPage.TAB_MASTERY;
		}
		place(view, mark, iconX, (h - icon) / 2, icon, icon);
		final TextView top = text(header, h * 0.19f, this.activity.art.gold());
		place(view, top, textX, h * 0.17f, textW, h * 0.26f);
		final TextView line = text(name, h * 0.29f, Color.WHITE);
		fitWidth(line, 0.6f);
		place(view, line, textX, h * 0.44f, textW, h * 0.4f);
		if (more > 0) {
			final TextView chip = chip("+" + more, h * 0.2f, true);
			place(view, chip, w - chipW - (h * 0.16f), (h - (h * 0.36f)) / 2, chipW, h * 0.36f);
		}
		final int openTab = tab;
		final float away = -px(h + y);
		final float[] downY = new float[1];
		final boolean[] dragged = new boolean[1];
		final Runnable[] hold = new Runnable[1];
		view.setOnTouchListener((v, event) -> {
			switch (event.getActionMasked()) {
			case android.view.MotionEvent.ACTION_DOWN:
				downY[0] = event.getRawY();
				dragged[0] = false;
				view.animate().cancel();
				view.removeCallbacks(hold[0]);
				return true;
			case android.view.MotionEvent.ACTION_MOVE:
				final float moved = event.getRawY() - downY[0];
				if (Math.abs(moved) > px(h * 0.12f)) {
					dragged[0] = true;
				}
				view.setTranslationY(Math.min(0, moved));
				return true;
			case android.view.MotionEvent.ACTION_UP:
				if (dragged[0] && (view.getTranslationY() < -px(h * 0.3f))) {
					leave(view, data, away);
				}
				else if (dragged[0]) {
					// Not far enough up: it comes back and its time starts again.
					view.animate().translationY(0).setDuration(SLIDE_MILLIS).start();
					view.postDelayed(hold[0], HOLD_MILLIS);
				}
				else {
					if (LauncherKit.clicks != null) {
						LauncherKit.clicks.play(false);
					}
					dismiss();
					this.activity.profilePage.showTab(openTab);
				}
				return true;
			case android.view.MotionEvent.ACTION_CANCEL:
				view.animate().translationY(0).setDuration(SLIDE_MILLIS).start();
				view.postDelayed(hold[0], HOLD_MILLIS);
				return true;
			default:
				return true;
			}
		});
		this.strip = view;
		final FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(px(w), px(h));
		params.leftMargin = px(x);
		params.topMargin = px(y);
		view.setTranslationY(away);
		hold[0] = () -> leave(view, data, away);
		this.activity.root.addView(view, params);
		view.animate().translationY(0).setDuration(SLIDE_MILLIS).withEndAction(() -> view.postDelayed(hold[0], HOLD_MILLIS));
	}

	/** The strip slides up and out, then the next notice follows. */
	private void leave(final View view, final ProfileData data, final float away) {
		if (this.strip != view) {
			return;
		}
		view.animate().translationY(away).setDuration(SLIDE_MILLIS).withEndAction(() -> {
			if (this.strip == view) {
				this.activity.root.removeView(view);
				this.strip = null;
				next(data);
			}
		});
	}

	/** Takes the strip away; the notices still waiting are shown the next time a page opens. */
	private void dismiss() {
		final View view = this.strip;
		this.strip = null;
		if (view != null) {
			view.animate().cancel();
			((ViewGroup) view.getParent()).removeView(view);
		}
		this.running = false;
		this.dirty = true;
	}
}
