package com.etheller.warsmash.android;

import static com.etheller.warsmash.launcher.CustomGame.RACES;

import java.util.ArrayList;
import java.util.List;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import com.etheller.warsmash.launcher.ProfileData;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.PlayerIcons;
import com.etheller.warsmash.launcher.SkinArt;

/**
 * The Icons tab of the profile: the tier icons of each race in the first game and the expansion, the weighted wins that
 * unlock each, and the choice of the icon the profile shows.
 */
final class ProfileIconsPage extends ProfileViews {
	private static final int SELECTION = Color.rgb(0x3C, 0x8C, 0xFF);
	/** The rows of the grid: the races in the order of the Summary's table, then the tournament icons. */
	private static final int[] ORDER = { 1, 2, 3, 4, 0, PlayerIcons.TOURNEY };

	private ProfileData data;
	private boolean expansion;
	/** The icon whose information the right side shows. */
	private PlayerIcons.Icon selected;
	private boolean editionChosen;

	ProfileIconsPage(final LauncherActivity activity) {
		super(activity);
	}

	/** The tab shows the edition of the icon in use first. */
	void forget() {
		this.editionChosen = false;
		this.selected = null;
	}

	/**
	 * @param rebuild shows the tab again, after the edition or the icon in use changed
	 */
	void build(final FrameLayout content, final float top, final float fullH, final ProfileData data,
			final Runnable rebuild) {
		this.data = data;
		final LauncherBoard b = this.activity.board;
		final PlayerIcons.Icon current = data.chosenIcon();
		if (!this.editionChosen) {
			this.expansion = (current != null) && current.expansion;
			this.editionChosen = true;
		}
		if ((this.selected == null) || (this.selected.expansion != this.expansion)) {
			this.selected = (current != null) && (current.expansion == this.expansion)
					&& shownIcons(this.expansion, current.race).contains(current) ? current
							: firstIcon(this.expansion);
		}
		final float panelH = fullH - top;
		final float inset = b.pageInset;
		final float gap = d(36, 23);
		final float listW = d(1580, 770);
		final float rightX = listW + gap;
		final float rightW = b.contentW - rightX;

		final FrameLayout listPanel = framed(content, 0, top, listW, panelH);
		final float headH = d(112, 52);
		final String[] editions = { getString(R.string.profile_reign), getString(R.string.profile_frozen) };
		place(listPanel, dropdown(editions, this.expansion ? 1 : 0, true, headH, d(40, 22), choice -> {
			this.expansion = choice == 1;
			this.selected = null;
			rebuild.run();
		}), inset, inset, d(860, 340), headH);

		final float gridTop = headH + d(24, 10);
		final FrameLayout body = scrolled(listPanel, listW, panelH, gridTop);
		final float inner = listW - (2 * inset);
		final float labelW = d(140, 64);
		final float pitch = (inner - labelW) / 5;
		final float size = Math.min(pitch * 0.84f, d(220, 104));
		final float rowPitch = size + d(34, 14);
		final double[] wins = data.progress.seriesWins;
		final int mastery = data.highestTier();
		final List<View> marks = new ArrayList<>();
		final List<PlayerIcons.Icon> marked = new ArrayList<>();
		final float[] cy = { rowPitch / 2 };
		final FrameLayout detail = framed(content, rightX, top, rightW, panelH);
		for (final int race : ORDER) {
			final List<PlayerIcons.Icon> row = shownIcons(this.expansion, race);
			if (row.isEmpty()) {
				continue;
			}
			final float markSize = d(76, 36);
			if (race == PlayerIcons.TOURNEY) {
				place(body, badge(7, markSize, false), d(18, 8), cy[0] - (markSize / 2), markSize, markSize);
			}
			else {
				place(body, picture(SkinArt.raceIcon(race), ImageView.ScaleType.FIT_CENTER), d(18, 8),
						cy[0] - (markSize / 2), markSize, markSize);
			}
			for (final PlayerIcons.Icon icon : row) {
				final int column = this.expansion ? icon.tier - 2 : icon.tier - 1;
				final float x = labelW + (column * pitch) + ((pitch - size) / 2);
				final boolean open = icon.unlocked(wins, mastery);
				final boolean inUse = (current != null) && current.key.equals(icon.key);
				final FrameLayout tile = iconTile(iconArt(icon), size, !open, inUse);
				final View mark = new View(this.activity);
				final GradientDrawable stroke = new GradientDrawable();
				stroke.setColor(Color.TRANSPARENT);
				stroke.setStroke(Math.max(3, px(size * 0.03f)), SELECTION);
				mark.setBackground(stroke);
				mark.setVisibility(icon.key.equals(this.selected.key) ? View.VISIBLE : View.INVISIBLE);
				final float pad = size * 0.04f;
				place(body, mark, x - pad, cy[0] - (size / 2) - pad, size + (2 * pad), size + (2 * pad));
				place(body, tile, x, cy[0] - (size / 2), size, size);
				marks.add(mark);
				marked.add(icon);
				final View hit = new View(this.activity);
				hit.setContentDescription(nameOf(icon));
				onTap(hit, false, v -> {
					this.selected = icon;
					for (int i = 0; i < marks.size(); i++) {
						marks.get(i).setVisibility(marked.get(i).key.equals(icon.key) ? View.VISIBLE : View.INVISIBLE);
					}
					fillDetail(detail, rightW, panelH, rebuild);
				});
				hint(hit, tip(icon));
				place(body, hit, x, cy[0] - (size / 2), size, size);
			}
			cy[0] += rowPitch;
		}
		endAt(body, cy[0] + d(10, 4));
		if (this.selected != null) {
			fillDetail(detail, rightW, panelH, rebuild);
		}
	}

	private String nameOf(final PlayerIcons.Icon icon) {
		if (icon.race == PlayerIcons.TOURNEY) {
			return getString(R.string.profile_icon_tourney);
		}
		return LauncherKit.glueText(glueList(RACES, 0)[icon.race]).toString();
	}

	/** The weighted wins of the series of an icon, or the mastery tier a tournament icon asks for, as the tip says. */
	private String tip(final PlayerIcons.Icon icon) {
		final StringBuilder tip = new StringBuilder(nameOf(icon));
		if (icon.race == PlayerIcons.TOURNEY) {
			tip.append('\n').append(getString(R.string.profile_icon_mastery, tierName(icon.masteryNeeded())));
			return tip.toString();
		}
		final double have = this.data.progress.seriesWins[icon.race];
		if (icon.winsNeeded() > 0) {
			tip.append('\n').append(winsNeeded(icon));
			if (!icon.unlocked(this.data.progress.seriesWins, this.data.highestTier())) {
				tip.append('\n').append(number(have)).append(" / ").append(number(icon.winsNeeded()));
			}
		}
		return tip.toString();
	}

	/** "Wins Needed: N" as the game words it, without its colour codes. */
	private String winsNeeded(final PlayerIcons.Icon icon) {
		String line;
		try {
			line = String.format(java.util.Locale.ROOT, glue("BNET_ICON_TIP2"), (long) Math.round(icon.winsNeeded()));
		}
		catch (final RuntimeException e) {
			line = glue("BNET_ICON_TIP2");
		}
		return LauncherKit.glueText(line).toString();
	}

	/** The right side: the chosen icon large, what it needs, the icon in use and Select Icon. */
	private void fillDetail(final FrameLayout detail, final float w, final float h, final Runnable rebuild) {
		detail.removeAllViews();
		final LauncherBoard b = this.activity.board;
		final PlayerIcons.Icon icon = this.selected;
		final PlayerIcons.Icon current = this.data.chosenIcon();
		final int text = this.activity.art.text();
		final int gold = this.activity.art.gold();
		final double[] wins = this.data.progress.seriesWins;
		final boolean open = icon.unlocked(wins, this.data.highestTier());
		final float inset = b.pageInset;
		final float inner = w - (2 * inset);
		final float big = d(300, 128);
		place(detail, iconTile(iconArt(icon), big, !open, (current != null) && current.key.equals(icon.key)),
				(w - big) / 2, d(60, 14), big, big);
		float y = d(60, 14) + big + d(70, 26);
		label(detail, nameOf(icon), d(56, 28), text, inset, y, inner, CENTRE);
		y += d(66, 32);
		if (icon.race == PlayerIcons.TOURNEY) {
			if (!open) {
				label(detail, getString(R.string.profile_icon_mastery, tierName(icon.masteryNeeded())), d(40, 20), gold,
						inset, y, inner, CENTRE);
			}
		}
		else if (!open) {
			label(detail, winsNeeded(icon), d(44, 22), gold, inset, y, inner, CENTRE);
			y += d(64, 30);
			final double need = icon.winsNeeded();
			final double have = Math.min(wins[icon.race], need);
			final float barH = d(38, 17);
			place(detail, bar(need > 0 ? (float) (have / need) : 1), inset, y - (barH / 2), inner, barH);
			y += d(52, 24);
			label(detail, number(have) + " / " + number(need), d(38, 20), text, inset, y, inner, CENTRE);
		}
		final float buttonH = b.buttonH;
		final float buttonY = h - inset - actionH(buttonH) - d(8, 0);
		final float rowY = buttonY - d(100, 44);
		label(detail, glueLabel("COLON_CURRENT_ICON"), d(36, 20), this.activity.art.text2(), inset, rowY, inner * 0.6f, LEFT);
		final float small = d(100, 46);
		final Bitmap currentArt = iconArt(current);
		final View shown = currentArt != null ? iconTile(currentArt, small, false, true) : playerIcon(this.data, small);
		place(detail, shown, w - inset - small, rowY - (small / 2), small, small);
		// The icon in use is tapped again to go back to the one the profile's wins give.
		final boolean inUse = (current != null) && current.key.equals(icon.key);
		final LauncherKit.GlueButton select = actionButton(
				inUse ? getString(R.string.profile_icon_automatic) : glueLabel("KEY_SELECT_ICON"), buttonH, b.buttonText,
				v -> {
					final String key = inUse ? "" : icon.key;
					this.activity.profiles.setIcon(this.data.name, key);
					this.data.icon = key;
					rebuild.run();
				});
		select.setEnabled(inUse || open);
		place(detail, select, inset, buttonY, inner, actionH(buttonH));
	}
}
