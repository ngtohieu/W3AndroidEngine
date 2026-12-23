package com.etheller.warsmash.android;

import java.util.ArrayList;
import java.util.List;

import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.etheller.warsmash.launcher.LauncherNumbers;
import com.etheller.warsmash.launcher.ProfileData;
import com.etheller.warsmash.launcher.ProgressDelta;

/**
 * What a campaign mission added to the profile, drawn straight on the art of the result page in the zone the page
 * leaves free: the level icon and its level, the experience bar with this mission's share in green, the gain in
 * experience and mastery points, and the experience into the level.
 */
final class ResultGainBar extends ProfileViews {
	private static final int GOLD_TEXT = Color.rgb(0xFF, 0xD4, 0x28);

	ResultGainBar(final LauncherActivity activity) {
		super(activity);
	}

	/**
	 * Adds the bar to the page.
	 *
	 * @param tip what a long press tells: the mission, its difficulty and the time
	 * @return the views, for the page's fade-in
	 */
	List<View> add(final FrameLayout page, final ProgressDelta delta, final ProfileData data, final float x,
			final float y, final float w, final float h, final String tip) {
		final List<View> views = new ArrayList<>();
		final float icon = h * 0.9f;
		final float iconY = y + ((h - icon) / 2);
		final View level = playerIcon(data, icon);
		place(page, level, x, iconY, icon, icon);
		views.add(level);
		final float barX = x + icon + (h * 0.14f);
		final float barW = w - (barX - x);
		final float textSize = Math.max(h * 0.22f, 15);
		final int gold = this.activity.art.gold();
		final TextView levelText = labelAt(page, getString(R.string.profile_level_n, delta.levelAfter), textSize, gold,
				barX, y + (h * 0.17f), barW * 0.4f, LEFT);
		views.add(levelText);
		final boolean gained = delta.xpGain > 0;
		final TextView xp = labelAt(page, getString(R.string.profile_xp_gain, delta.xpGain), textSize,
				gained ? GREEN : GOLD_TEXT, barX + (barW * 0.7f), y + (h * 0.17f), barW * 0.3f, RIGHT);
		views.add(xp);
		if (delta.masteryGain > 0) {
			views.add(labelAt(page, getString(R.string.profile_mastery_gain, delta.masteryGain), textSize, GOLD_TEXT,
					barX + (barW * 0.38f), y + (h * 0.17f), barW * 0.32f - (textSize * 0.6f), RIGHT));
		}
		final float barH = Math.max(h * 0.24f, 14);
		final View bar = bar(delta.barBase(), delta.barGain());
		place(page, bar, barX, y + (h * 0.5f) - (barH / 2), barW, barH);
		views.add(bar);
		final String counted = delta.neededAfter > 0
				? getString(R.string.profile_xp_into, LauncherNumbers.whole(delta.intoAfter),
						LauncherNumbers.whole(delta.neededAfter))
				: getString(R.string.profile_xp_max);
		final TextView into = labelAt(page, counted, textSize * 0.92f, Color.WHITE, barX, y + (h * 0.84f), barW, CENTRE);
		views.add(into);
		if ((tip != null) && !tip.isEmpty()) {
			hint(bar, tip);
			hint(levelText, tip);
		}
		return views;
	}

	private TextView labelAt(final FrameLayout page, final CharSequence value, final float size, final int color,
			final float x, final float centreY, final float w, final int gravity) {
		final TextView view = label(page, value, size, color, x, centreY, w, gravity);
		view.setShadowLayer(3, size * this.activity.scale * 0.05f, size * this.activity.scale * 0.05f, Color.BLACK);
		view.setGravity(gravity | Gravity.CENTER_VERTICAL);
		// The shadow and the last letter's overhang would be cut at the box's edge.
		view.setPadding(0, 0, px(size * 0.2f), 0);
		return view;
	}
}
