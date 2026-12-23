package com.etheller.warsmash.desktop.launcher;


import java.util.List;

import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Align;
import com.etheller.warsmash.launcher.FittedLine;
import com.etheller.warsmash.launcher.CampaignMastery;
import com.etheller.warsmash.launcher.CustomGame;
import com.etheller.warsmash.launcher.GlueText;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.LauncherNumbers;
import com.etheller.warsmash.launcher.PlayerIcons;
import com.etheller.warsmash.launcher.ProfileData;
import com.etheller.warsmash.launcher.ProfileLogic;
import com.etheller.warsmash.launcher.SkinArt;

/**
 * The pieces the profile pages are made of on the desktop: framed pictures, tier emblems, the experience bar, headings
 * and rows; the counterpart of the Android launcher's profile views, drawn in board units. Positions given to the
 * {@code label} and picture methods are from the corner of the scrolling body being drawn, see {@link #origin}.
 */
final class ProfileUi {
	static final int LEFT = Align.left;
	static final int RIGHT = Align.right;
	static final int CENTRE = Align.center;
	static final int GREEN = 0xFF5CD65C;
	static final int ERROR = 0xFFFF6A5A;
	private static final String[] TIER_KEYS = { "RANK_COMBATANT", "RANK_CHALLENGER", "RANK_RIVAL", "RANK_DUELIST",
		"RANK_ELITE", "RANK_GLADIATOR", "RANK_CHAMPION" };
	/** The Reforged portraits of the account's level icon: tier 1 to 5 of the Random line (p085 to p088, p110). */
	private static final int[] LEVEL_PORTRAITS = { 84, 85, 86, 87, 109 };

	final LauncherScreen s;
	final Gui g;
	/** Where the body being drawn has its corner, in board units; the scroll offset is already taken off. */
	float ox;
	float oy;

	ProfileUi(final LauncherScreen screen) {
		this.s = screen;
		this.g = screen.gui;
	}

	LauncherBoard b() {
		return this.s.board;
	}

	boolean reforged() {
		return this.s.art.reforged;
	}

	/** The value for a tablet board, or for a phone board. */
	float d(final float tablet, final float phone) {
		return b().tablet ? tablet : phone;
	}

	int text() {
		return this.g.palette.text;
	}

	int text2() {
		return this.g.palette.text2;
	}

	int gold() {
		return this.g.palette.gold;
	}

	/** Widget input over a place of the body; a tip shows while the mouse is on it. */
	int hit(final Object id, final float x, final float y, final float w, final float h, final String tip) {
		final int state = this.g.hit(id, this.ox + x, this.oy + y, w, h);
		if (((state & Gui.HOVER) != 0) && (tip != null)) {
			this.g.tip(tip);
		}
		return state;
	}

	void origin(final float x, final float y) {
		this.ox = x;
		this.oy = y;
	}

	// ---- text ----

	/** A text in a box centred on {@code cy}, so that rows line up whatever the font's height. */
	boolean label(final String value, final float size, final int color, final float x, final float cy, final float w,
			final int align) {
		final float h = size * 1.5f;
		return this.g.text(value, this.ox + x, (this.oy + cy) - (h / 2), w, h, size, color, align);
	}

	/** A label that shrinks to fit its width rather than being cut, down to 0.6 of its size. */
	void fitLabel(final String value, final float size, final int color, final float x, final float cy, final float w,
			final int align) {
		fitLabel(value, size, color, x, cy, w, align, 0.6f);
	}

	void fitLabel(final String value, final float size, final int color, final float x, final float cy, final float w,
			final int align, final float least) {
		label(value, FittedLine.size(this.g, value == null ? "" : value, w, size, least), color, x, cy, w, align);
	}

	/** A label with a tip when the mouse stays on it. */
	void tipLabel(final String value, final float size, final int color, final float x, final float cy, final float w,
			final int align, final String tip) {
		label(value, size, color, x, cy, w, align);
		if (tip != null) {
			tipArea(x, cy - ((size * 1.5f) / 2), w, size * 1.5f, tip);
		}
	}

	/** A tip over a place of the body. */
	void tipArea(final float x, final float y, final float w, final float h, final String tip) {
		if ((tip != null) && this.g.over(this.ox + x, this.oy + y, w, h)) {
			this.g.tip(tip);
		}
	}

	/** The name of a mastery tier: Unranked, then Combatant to Champion. */
	String tierName(final int tier) {
		return GlueText.plain(this.s.glue(tier <= 0 ? "UNRANKED" : TIER_KEYS[Math.min(tier, TIER_KEYS.length) - 1]));
	}

	static String number(final double value) {
		return LauncherNumbers.wins(value);
	}

	static String rating(final double rating) {
		return LauncherNumbers.decimals(rating, 2);
	}

	/** How far a rating is from the tier it is in to the next one; 1 at the highest tier. */
	static float tierProgress(final double rating, final int tier) {
		if (tier >= (CampaignMastery.TIERS - 1)) {
			return 1;
		}
		final double from = CampaignMastery.threshold(tier);
		final double to = CampaignMastery.threshold(tier + 1);
		return (float) Math.max(0, Math.min(1, (rating - from) / (to - from)));
	}

	/** What the next tier asks, as the tip of its emblem lists it. */
	String nextTierTip(final int tier) {
		final int next = tier + 1;
		final StringBuilder tip = new StringBuilder(tierName(next));
		tip.append('\n').append(this.s.s("profile_tip_rating").replace("%1$s", rating(CampaignMastery.threshold(next))));
		if (next == 5) {
			tip.append('\n').append(this.s.s("profile_tip_all_won"));
		}
		else if (next >= 6) {
			tip.append('\n').append(this.s.s("profile_tip_hard_won"));
		}
		if (next == 7) {
			tip.append('\n').append(this.s.s("profile_tip_hard_average").replace("%1$d",
					Long.toString(Math.round(CampaignMastery.CHAMPION_HARD_Q * 100))));
		}
		return tip.toString();
	}

	// ---- frames and pictures ----

	/** The skin's panel with the profile's frame. */
	void panel(final float x, final float y, final float w, final float h) {
		this.g.panel(this.ox + x, this.oy + y, w, h, b().pageFrame);
	}

	/** A picture inside its frame: the portrait frame of Reforged, the metal frame of the panels on the classic skin. */
	void framedAbs(final TextureRegion picture, final float x, final float y, final float size, final boolean cover,
			final boolean dim, final float[] edgeTint) {
		final boolean reforged = reforged();
		final float inset = size * (reforged ? 0.07f : 0.05f);
		if (picture != null) {
			final float shade = dim ? 0.5f : 1;
			if (cover) {
				this.g.batch.setColor(shade, shade, shade, 1);
				this.g.cover(picture, x + inset, y + inset, size - (2 * inset), size - (2 * inset), 0.5f);
				this.g.batch.setColor(1, 1, 1, 1);
			}
			else {
				this.g.tinted(picture, x + inset, y + inset, size - (2 * inset), size - (2 * inset), shade, shade, shade,
						1);
			}
		}
		else {
			this.g.fill(x + inset, y + inset, size - (2 * inset), size - (2 * inset), 0xCC08080C);
		}
		final TextureRegion frame = reforged ? this.s.art.image(SkinArt.PORTRAIT_FRAME) : null;
		if (frame != null) {
			if (edgeTint != null) {
				this.g.tinted(frame, x, y, size, size, edgeTint[0], edgeTint[1], edgeTint[2], 1);
			}
			else {
				this.g.image(frame, x, y, size, size);
			}
		}
		else {
			final LauncherArt.Frame art = this.s.art.frame(SkinArt.PANEL_BORDER);
			if (art != null) {
				this.g.nine(art, x, y, size, size, size * 0.1f);
			}
			else {
				this.g.outline(x, y, size, size, 2, this.g.palette.line);
			}
		}
	}

	/** A profile portrait in its frame. */
	void portrait(final int index, final float x, final float y, final float size) {
		final TextureRegion region = this.s.art.portrait(index);
		final boolean own = (region != null) || this.s.art.has(SkinArt.portraitFile(index));
		framedAbs(own ? region : this.s.art.portrait(0), this.ox + x, this.oy + y, size, true, false, null);
	}

	/** The classic gold or silver frame of the score screen's banners: its border line drawn along the four sides. */
	void lineAbs(final boolean gold, final float x, final float y, final float w, final float h, final float t,
			final float alpha) {
		final TextureRegion line = this.s.art.image(gold ? SkinArt.GOLD_LINE : SkinArt.SILVER_LINE);
		if (line == null) {
			return;
		}
		// The banner border's line lies at a fixed place of the 256 x 64 texture.
		final float unit = line.getRegionWidth() / 256f;
		final float sx = 20 * unit;
		final float sy = 12 * unit;
		final float sw = 160 * unit;
		final float sh = 5 * unit;
		this.g.part(line, sx, sy, sw, sh, x, y, w, t, alpha);
		this.g.part(line, sx, sy, sw, sh, x, (y + h) - t, w, t, alpha);
		this.g.partTurned(line, sx, sy, sw, sh, x, y, h, t, alpha);
		this.g.partTurned(line, sx, sy, sw, sh, (x + w) - t, y, h, t, alpha);
	}

	/** The emblem of a mastery tier; {@code dim} greys it, as the tier not reached yet is shown. */
	void badge(final int tier, final float x, final float y, final float size, final boolean dim) {
		final String name = SkinArt.badge(Math.max(0, Math.min(tier, 7)));
		final TextureRegion art = (tier <= 0) || dim ? this.s.art.muted(name) : this.s.art.image(name);
		if (reforged()) {
			this.g.contain(art, this.ox + x, this.oy + y, size, size, dim ? 0.8f : 1);
			return;
		}
		framedAbs(art, this.ox + x, this.oy + y, size, false, false, null);
		if (tier >= 3) {
			lineAbs(tier >= 5, this.ox + x, this.oy + y, size, size, Math.max(2, size * 0.05f), dim ? 0.5f : 1f);
		}
	}

	/** The account's level icon in its frame: the Random line of the Battle.net icons, by the tier the wins reach. */
	void levelIcon(final int iconTier, final float x, final float y, final float size) {
		framedAbs(this.s.art.image(levelFile(reforged(), iconTier)), this.ox + x, this.oy + y, size, false, false, null);
	}

	/** The picture of the account's level icon. */
	static String levelFile(final boolean reforged, final int iconTier) {
		final int tier = Math.max(1, Math.min(iconTier, LEVEL_PORTRAITS.length));
		return reforged ? SkinArt.portraitFile(LEVEL_PORTRAITS[tier - 1]) : SkinArt.badge(tier);
	}

	/** The name of the picture of a player icon in this skin, or null. */
	String iconFile(final PlayerIcons.Icon icon) {
		return ProfileLogic.iconFile(icon, reforged(), this.s.art::has);
	}

	/** The icons of a race in an edition this skin has a picture of. */
	List<PlayerIcons.Icon> shownIcons(final boolean expansion, final int race) {
		return ProfileLogic.shownIcons(expansion, race, reforged(), this.s.art::has);
	}

	/** The icon an edition's page opens on, or null. */
	PlayerIcons.Icon firstIcon(final boolean expansion) {
		return ProfileLogic.firstIcon(expansion, reforged(), this.s.art::has);
	}

	/** An icon in the frame all icons have; a locked one is grey and dimmed, the one in use has the gold frame. */
	void iconTile(final String file, final float x, final float y, final float size, final boolean locked,
			final boolean gold) {
		final TextureRegion art = file == null ? null : locked ? this.s.art.muted(file) : this.s.art.image(file);
		final boolean reforged = reforged();
		float[] tint = null;
		if (reforged && (gold || locked)) {
			final float dim = locked ? 0.7f : 1f;
			tint = new float[] { (gold ? 1.25f : 1f) * dim, (gold ? 0.95f : 1f) * dim, (gold ? 0.35f : 1f) * dim };
		}
		framedAbs(art, this.ox + x, this.oy + y, size, false, false, tint);
		if (!reforged && gold) {
			lineAbs(true, this.ox + x, this.oy + y, size, size, Math.max(2, size * 0.05f), locked ? 0.55f : 1f);
		}
	}

	/** The icon a profile shows beside its name: the one it chose, before that the account's level icon. */
	void playerIcon(final ProfileData data, final float x, final float y, final float size) {
		final String file = iconFile(data.chosenIcon());
		if ((file != null) && this.s.art.has(file)) {
			iconTile(file, x, y, size, false, false);
		}
		else {
			levelIcon(data.iconTier(), x, y, size);
		}
	}

	/** The small box on an icon's corner that tells its number (wins, or a difficulty): gold when reached, else grey. */
	void chip(final String value, final float size, final boolean reached, final float cx, final float cy, final float w,
			final float h) {
		final float x = this.ox + cx;
		final float y = this.oy + cy;
		final LauncherArt.Frame frame = this.s.art.frame(SkinArt.CHIP_FRAME);
		this.g.fill(x + (size * 0.18f), y + (size * 0.18f), w - (size * 0.36f), h - (size * 0.36f), 0xF00A0A0E);
		if (frame != null) {
			this.g.nine(frame, x, y, w, h, size * 0.42f);
		}
		else {
			this.g.outline(x, y, w, h, 2, this.g.palette.line);
		}
		this.g.text(value, x, y, w, h, size, reached ? gold() : text2(), Align.center);
	}

	/** A heading of a page's block: the skin's heading strip with the title in gold. */
	void sectionHeader(final String title, final float x, final float y, final float w, final float h,
			final float size) {
		this.g.image(this.s.art.image(SkinArt.SECTION_HEADER), this.ox + x, this.oy + y, w, h);
		float textX = x + (h * 0.5f);
		final TextureRegion ornament = reforged() ? this.s.art.image(SkinArt.HEADER_ORNAMENT) : null;
		if (ornament != null) {
			this.g.contain(ornament, this.ox + x + (h * 0.2f), this.oy + y + (h * 0.2f), h * 2.1f, h * 0.6f, 1);
			textX = x + (h * 2.4f);
		}
		fitLabel(title, size, gold(), textX, y + (h / 2), w - (textX - x), LEFT);
	}

	/** The skin's row background; a chosen row has the gold border. */
	void rowBack(final float x, final float y, final float w, final float h, final boolean chosen) {
		final TextureRegion back = this.s.art.image(SkinArt.ROW_BACK);
		if (back != null) {
			this.g.image(back, this.ox + x, this.oy + y, w, h);
		}
		else {
			this.g.fill(this.ox + x, this.oy + y, w, h, 0x66201E1A);
		}
		if (chosen) {
			goldBorder(x, y, w, h);
		}
	}

	/** A chosen row's border, the game's gold frame where Reforged has it, else a gold line. */
	void goldBorder(final float x, final float y, final float w, final float h) {
		final TextureRegion art = reforged() ? this.s.art.image(SkinArt.ROW_GOLD) : null;
		if (art != null) {
			this.g.image(art, this.ox + x, this.oy + y, w, h);
		}
		else {
			this.g.fill(this.ox + x, this.oy + y, w, h, 0x22E6B94A);
			lineAbs(true, this.ox + x, this.oy + y, w, h, Math.max(2, Math.min(h, w) * 0.06f), 1f);
		}
	}

	/** The thin line under a block's heading. */
	void rule(final float x, final float y, final float w) {
		this.g.fill(this.ox + x, this.oy + y, w, 2, 0x33FFFFFF);
	}

	// ---- bars ----

	void bar(final float x, final float y, final float w, final float h, final float fraction) {
		bar(x, y, w, h, fraction, 0);
	}

	/** The experience and mastery bar, with a green segment after {@code fraction}: what the last game added. */
	void bar(final float bx, final float by, final float w, final float h, final float fractionIn, final float gainIn) {
		final float x = this.ox + bx;
		final float y = this.oy + by;
		final float fraction = Math.max(0, Math.min(1, fractionIn));
		final float gain = Math.max(0, Math.min(1 - fraction, gainIn));
		final TextureRegion back = this.s.art.image(SkinArt.PBAR_BACK);
		final TextureRegion fill = this.s.art.image(SkinArt.PBAR_FILL);
		final TextureRegion cap = this.s.art.image(SkinArt.PBAR_CAP);
		final TextureRegion frame = this.s.art.image(SkinArt.PBAR_FRAME);
		if (reforged()) {
			if (back != null) {
				this.g.image(back, x, y, w, h);
			}
			else {
				this.g.fill(x, y, w, h, 0xE0040408);
			}
			final float filled = w * fraction;
			if ((fill == null) && (filled > 0)) {
				this.g.gradient(x, y + (h * 0.12f), Math.max(1, filled), h * 0.76f, 0xFFFFC850, 0xFFC07810, true);
			}
			if ((fill != null) && (filled > 0)) {
				this.g.pushClip(x, y, Math.max(1, filled), h);
				this.g.image(fill, x, y, w, h);
				this.g.popClip();
				if ((cap != null) && (fraction > 0.02f) && (fraction < 0.99f)) {
					final float capW = Math.max(4, h * 1.6f);
					this.g.image(cap, x + Math.max(0, filled - capW), y + (h * 0.12f), Math.min(capW, filled), h * 0.76f);
				}
			}
			drawGain(x, y + (h * 0.2f), w, h * 0.6f, fraction, gain);
			if (frame != null) {
				this.g.image(frame, x, y, w, h);
			}
			return;
		}
		final float ix = (h * 25) / 41;
		final float iy = (h * 7) / 41;
		final float innerX = x + ix;
		final float innerY = y + iy;
		final float innerW = w - ix - ((h * 23) / 41);
		final float innerH = h - (2 * iy);
		this.g.fill(innerX, innerY, innerW, innerH, 0xFF04040A);
		if (fraction > 0) {
			if (fill != null) {
				this.g.pushClip(innerX, innerY, innerW * fraction, innerH);
				this.g.image(fill, innerX, innerY, innerW, innerH);
				this.g.popClip();
			}
			else {
				this.g.gradient(innerX, innerY, innerW * fraction, innerH, 0xFF4090F0, 0xFF1040A0, true);
			}
		}
		drawGain(innerX, innerY, innerW, innerH, fraction, gain);
		if (frame != null) {
			// The border's visible part of its 256 x 64 picture, three pieces: both ends as they are, the middle stretched.
			final float unit = frame.getRegionWidth() / 256f;
			final float sx = 8 * unit;
			final float sy = 11 * unit;
			final float sw = 240 * unit;
			final float sh = 41 * unit;
			final float capSource = 30 * unit;
			final float capTarget = (30 * h) / 41;
			this.g.part(frame, sx, sy, capSource, sh, x, y, capTarget, h, 1);
			this.g.part(frame, sx + capSource, sy, sw - (2 * capSource), sh, x + capTarget, y, w - (2 * capTarget), h, 1);
			this.g.part(frame, (sx + sw) - capSource, sy, capSource, sh, (x + w) - capTarget, y, capTarget, h, 1);
		}
	}

	private void drawGain(final float x, final float y, final float w, final float h, final float fraction,
			final float gain) {
		if (gain <= 0) {
			return;
		}
		final float from = x + (w * fraction);
		final float to = x + (w * (fraction + gain));
		this.g.gradient(from, y, Math.max(1, to - from), h, 0xFFB4F28C, 0xFF2EA83A, true);
	}

	// ---- marks ----

	/**
	 * The mark of a game's result: Reforged's victory and defeat pictures, else a box with a check or a cross drawn in
	 * its colour; a tie or a quit game is grey.
	 */
	void resultMark(final String result, final float x, final float y, final float size) {
		final boolean victory = "victory".equals(result);
		final boolean defeat = "defeat".equals(result);
		final boolean tie = !victory && !defeat && !"quit".equals(result);
		final String art = victory || tie ? SkinArt.READY_YES : SkinArt.READY_NO;
		final TextureRegion picture = this.s.art.image(art);
		if (reforged() && (picture != null)) {
			if (!victory && !defeat) {
				this.g.tinted(picture, this.ox + x, this.oy + y, size, size, 0.6f, 0.6f, 0.6f, 1);
			}
			else {
				this.g.contain(picture, this.ox + x, this.oy + y, size, size, 1);
			}
			return;
		}
		box(x, y, size, victory ? 1 : defeat ? 2 : tie ? 3 : 5);
	}

	/** A box with a check (1), a cross (2, a game quit), a dash (3, a tie) or nothing (4, a mission not done yet). */
	void box(final float bx, final float by, final float size, final int kind) {
		final float x = this.ox + bx;
		final float y = this.oy + by;
		final int color = kind == 1 ? 0xFF3EC83E : kind == 2 ? 0xFFE02A2A : 0xFF9A9A9A;
		final float line = Math.max(2, size * 0.06f);
		this.g.fill(x + line, y + line, size - (2 * line), size - (2 * line), 0x9908080C);
		this.g.outline(x, y, size, size, line, color);
		final float t = line * 1.6f;
		if (kind == 1) {
			this.g.line(x + (size * 0.24f), y + (size * 0.54f), x + (size * 0.43f), y + (size * 0.72f), t, color);
			this.g.line(x + (size * 0.43f), y + (size * 0.72f), x + (size * 0.76f), y + (size * 0.30f), t, color);
		}
		else if (kind == 3) {
			this.g.line(x + (size * 0.28f), y + (size * 0.5f), x + (size * 0.72f), y + (size * 0.5f), t, color);
		}
		else if ((kind == 2) || (kind == 5)) {
			this.g.line(x + (size * 0.3f), y + (size * 0.3f), x + (size * 0.7f), y + (size * 0.7f), t, color);
			this.g.line(x + (size * 0.7f), y + (size * 0.3f), x + (size * 0.3f), y + (size * 0.7f), t, color);
		}
	}

	/** The green mark of a mission whose last win raised its result. */
	void raisedMark(final float bx, final float by, final float size) {
		final float x = this.ox + bx;
		final float y = this.oy + by;
		for (int i = 0; i < 8; i++) {
			// A triangle pointing up, drawn as rows that widen downwards.
			final float row = size / 8;
			final float width = size * ((i + 1) / 8f);
			this.g.fill(x + ((size - width) / 2), y + (i * row), width, row + 0.5f, GREEN);
		}
	}

	/**
	 * The mark of what is new: sparks that run round the edge of the place, the autocast ring of the game's buttons. It
	 * takes no input, so what it rings stays clickable. Coordinates are board units, not of the body.
	 */
	void ring(final float x, final float y, final float w, final float h) {
		final float radius = Math.max(1.2f, Math.min(2.4f / b().scale, Math.min(w, h) * 0.02f));
		final float pw = Math.max(1, w - (2 * radius));
		final float ph = Math.max(1, h - (2 * radius));
		final float perimeter = 2 * (pw + ph);
		final int sparks = Math.max(8, (int) (perimeter / (radius * 6)));
		final float phase = (System.currentTimeMillis() % 3600) / 3600f;
		this.g.additive(true);
		for (int i = 0; i < sparks; i++) {
			final float t = ((i / (float) sparks) + phase) % 1f;
			float d = t * perimeter;
			float px;
			float py;
			if (d < pw) {
				px = radius + d;
				py = radius;
			}
			else if ((d -= pw) < ph) {
				px = radius + pw;
				py = radius + d;
			}
			else if ((d -= ph) < pw) {
				px = (radius + pw) - d;
				py = radius + ph;
			}
			else {
				d -= pw;
				px = radius;
				py = (radius + ph) - d;
			}
			final float twinkle = 0.5f + (0.5f * (float) Math.sin(((i * 0.9f) + (phase * 6)) * Math.PI));
			final float size = radius * (0.55f + (0.45f * twinkle));
			this.g.fill((x + px) - (size * 1.7f), (y + py) - (size * 1.7f), size * 3.4f, size * 3.4f,
					((int) (40 + (50 * twinkle)) << 24) | 0xFFD050);
			this.g.fill((x + px) - size, (y + py) - size, size * 2, size * 2,
					((int) (150 + (105 * twinkle)) << 24) | 0xFFF4C0);
		}
		this.g.additive(false);
	}

	/** The races' own mark, as the statistics of both launchers show it. */
	void raceMark(final int race, final float x, final float y, final float size) {
		this.g.contain(this.s.art.image(SkinArt.raceIcon(race)), this.ox + x, this.oy + y, size, size, 1);
	}

	String[] races() {
		return this.s.glueList(CustomGame.RACES, 0);
	}
}
