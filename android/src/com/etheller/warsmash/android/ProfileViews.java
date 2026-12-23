package com.etheller.warsmash.android;


import java.util.List;

import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;

import com.etheller.warsmash.launcher.ProfileData;
import com.etheller.warsmash.launcher.CampaignMastery;
import com.etheller.warsmash.launcher.LauncherNumbers;
import com.etheller.warsmash.launcher.PlayerIcons;
import com.etheller.warsmash.launcher.ProfileLogic;
import com.etheller.warsmash.launcher.SkinArt;

/** The pieces the profile pages are made of: framed pictures, tier emblems, the experience bar, headings and rows. */
abstract class ProfileViews extends LauncherViews {
	static final int LEFT = Gravity.START;
	static final int RIGHT = Gravity.END;
	static final int CENTRE = Gravity.CENTER_HORIZONTAL;
	private static final String[] TIER_KEYS = { "RANK_COMBATANT", "RANK_CHALLENGER", "RANK_RIVAL", "RANK_DUELIST",
		"RANK_ELITE", "RANK_GLADIATOR", "RANK_CHAMPION" };
	/** The Reforged portraits of the account's level icon: tier 1 to 5 of the Random line (p085 to p088, p110). */
	private static final int[] LEVEL_PORTRAITS = { 84, 85, 86, 87, 109 };
	static final int GREEN = Color.rgb(0x5C, 0xD6, 0x5C);

	ProfileViews(final LauncherActivity activity) {
		super(activity);
	}

	/** The value for a tablet, or for a phone. */
	final float d(final float tablet, final float phone) {
		return this.activity.board.tablet ? tablet : phone;
	}

	/**
	 * A text in a box centred on {@code centreY}, so that rows line up whatever the font's height. A longer word of a
	 * language shrinks to the box.
	 */
	final TextView label(final FrameLayout parent, final CharSequence value, final float size, final int color,
			final float x, final float centreY, final float w, final int gravity) {
		return label(parent, value, size, color, x, centreY, w, gravity, 0.6f);
	}

	/** @param smallest the part of its size a longer text may shrink to before it is cut */
	final TextView label(final FrameLayout parent, final CharSequence value, final float size, final int color,
			final float x, final float centreY, final float w, final int gravity, final float smallest) {
		final TextView view = fitWidth(text(value, size, color), smallest);
		view.setGravity(gravity | Gravity.CENTER_VERTICAL);
		final float h = size * 1.5f;
		place(parent, view, x, centreY - (h / 2), w, h);
		return view;
	}

	/** A scrolling body inside a framed panel; the children are placed in design pixels from its corner. */
	final FrameLayout scrolled(final FrameLayout panel, final float panelW, final float panelH) {
		return scrolled(panel, panelW, panelH, 0);
	}

	/** The same with the first {@code top} design pixels of the panel left to what stands above the body. */
	final FrameLayout scrolled(final FrameLayout panel, final float panelW, final float panelH, final float top) {
		final float inset = this.activity.board.pageInset;
		final ScrollView scroll = new LauncherScroll(this.activity);
		scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
		final FrameLayout body = new FrameLayout(this.activity);
		scroll.addView(body, new FrameLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT));
		place(panel, scroll, inset, inset + top, panelW - (2 * inset), panelH - (2 * inset) - top);
		return body;
	}

	/** The end of a scrolling body, so that it is as tall as what it holds. */
	final void endAt(final FrameLayout body, final float y) {
		place(body, new View(this.activity), 0, y, 1, 1);
	}

	/**
	 * The mark of a game's result: Reforged's victory and defeat pictures, else a box with a check or a cross drawn in
	 * its colour; a tie or a quit game is grey.
	 */
	final View resultMark(final String result, final float size) {
		final boolean victory = "victory".equals(result);
		final boolean defeat = "defeat".equals(result);
		final boolean tie = !victory && !defeat && !"quit".equals(result);
		final String art = victory || tie ? SkinArt.READY_YES : SkinArt.READY_NO;
		if (this.activity.art.reforged() && this.activity.art.has(art)) {
			final ImageView view = new ImageView(this.activity);
			view.setScaleType(ImageView.ScaleType.FIT_CENTER);
			view.setImageBitmap(this.activity.art.bitmap(art));
			if (!victory && !defeat) {
				view.setColorFilter(grey(0.7f));
			}
			return view;
		}
		return new ResultMark(this.activity, victory ? 1 : defeat ? 2 : 0, tie);
	}

	/** A box with a check (victory), a cross (defeat or a game quit) or a dash (a tie), in green, red or grey. */
	static final class ResultMark extends View {
		private final int kind;
		private final int color;
		private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

		/** An empty box, grey: a mission not done yet. */
		static ResultMark empty(final LauncherActivity activity) {
			return new ResultMark(activity, 4, false);
		}

		ResultMark(final LauncherActivity activity, final int kind, final boolean tie) {
			super(activity);
			this.kind = tie ? 3 : kind;
			this.color = kind == 1 ? Color.rgb(0x3E, 0xC8, 0x3E) : kind == 2 ? Color.rgb(0xE0, 0x2A, 0x2A)
					: Color.rgb(0x9A, 0x9A, 0x9A);
		}

		@Override
		protected void onDraw(final Canvas canvas) {
			final float w = getWidth();
			final float h = getHeight();
			final float line = Math.max(2, Math.min(w, h) * 0.06f);
			this.paint.setStyle(Paint.Style.FILL);
			this.paint.setColor(Color.argb(0x99, 0x08, 0x08, 0x0C));
			canvas.drawRect(line, line, w - line, h - line, this.paint);
			this.paint.setStyle(Paint.Style.STROKE);
			this.paint.setStrokeWidth(line);
			this.paint.setColor(this.color);
			canvas.drawRect(line / 2, line / 2, w - (line / 2), h - (line / 2), this.paint);
			this.paint.setStrokeWidth(line * 1.6f);
			this.paint.setStrokeCap(Paint.Cap.ROUND);
			this.paint.setStrokeJoin(Paint.Join.ROUND);
			if (this.kind == 4) {
				return;
			}
			if (this.kind == 1) {
				final Path path = new Path();
				path.moveTo(w * 0.24f, h * 0.54f);
				path.lineTo(w * 0.43f, h * 0.72f);
				path.lineTo(w * 0.76f, h * 0.30f);
				canvas.drawPath(path, this.paint);
			}
			else if (this.kind == 3) {
				canvas.drawLine(w * 0.28f, h * 0.5f, w * 0.72f, h * 0.5f, this.paint);
			}
			else {
				canvas.drawLine(w * 0.3f, h * 0.3f, w * 0.7f, h * 0.7f, this.paint);
				canvas.drawLine(w * 0.7f, h * 0.3f, w * 0.3f, h * 0.7f, this.paint);
			}
		}
	}

	/**
	 * The mark of what is new: sparks that run round the edge of the view under it, the autocast ring of the game's
	 * buttons. It takes no touch, so what it rings stays tappable.
	 */
	static final class AutocastRing extends View {
		/** The distance between two sparks, in sparks' radii. */
		private static final float SPACING = 6f;
		private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
		private ValueAnimator animator;
		private float phase;

		AutocastRing(final LauncherActivity activity) {
			super(activity);
			setClickable(false);
			setFocusable(false);
		}

		@Override
		protected void onAttachedToWindow() {
			super.onAttachedToWindow();
			if (ValueAnimator.areAnimatorsEnabled()) {
				this.animator = ValueAnimator.ofFloat(0, 1);
				this.animator.setDuration(3600);
				this.animator.setRepeatCount(ValueAnimator.INFINITE);
				this.animator.setInterpolator(new LinearInterpolator());
				this.animator.addUpdateListener(a -> {
					this.phase = (Float) a.getAnimatedValue();
					invalidate();
				});
				this.animator.start();
			}
		}

		@Override
		protected void onDetachedFromWindow() {
			if (this.animator != null) {
				this.animator.cancel();
				this.animator = null;
			}
			super.onDetachedFromWindow();
		}

		@Override
		protected void onDraw(final Canvas canvas) {
			final float w = getWidth();
			final float h = getHeight();
			// Fine points on the very edge of the button, a few pixels each whatever its size, so that they stay off the
			// picture under the ring.
			final float radius = Math.max(1.2f, Math.min(2.4f * getResources().getDisplayMetrics().density, Math.min(w, h) * 0.02f));
			final float pw = Math.max(1, w - (2 * radius));
			final float ph = Math.max(1, h - (2 * radius));
			final float perimeter = 2 * (pw + ph);
			final int sparks = Math.max(8, (int) (perimeter / (radius * SPACING)));
			for (int i = 0; i < sparks; i++) {
				final float t = ((i / (float) sparks) + this.phase) % 1f;
				float d = t * perimeter;
				float x;
				float y;
				if (d < pw) {
					x = radius + d;
					y = radius;
				}
				else if ((d -= pw) < ph) {
					x = radius + pw;
					y = radius + d;
				}
				else if ((d -= ph) < pw) {
					x = radius + pw - d;
					y = radius + ph;
				}
				else {
					d -= pw;
					x = radius;
					y = radius + ph - d;
				}
				// Each point twinkles on its own, so that the ring glitters along its length.
				final float twinkle = 0.5f + (0.5f * (float) Math.sin(((i * 0.9f) + (this.phase * 6)) * Math.PI));
				final float size = radius * (0.55f + (0.45f * twinkle));
				this.paint.setColor(Color.argb((int) (40 + (50 * twinkle)), 0xFF, 0xD0, 0x50));
				canvas.drawCircle(x, y, size * 1.7f, this.paint);
				this.paint.setColor(Color.argb((int) (150 + (105 * twinkle)), 0xFF, 0xF4, 0xC0));
				canvas.drawCircle(x, y, size, this.paint);
			}
		}
	}

	/** The classic gold or silver frame of the score screen's banners: its border line drawn along the four sides. */
	final View lineFrame(final boolean gold, final int thickness, final float alpha) {
		return new LineFrame(this.activity, this.activity.art.bitmap(gold ? SkinArt.GOLD_LINE : SkinArt.SILVER_LINE),
				thickness, alpha);
	}

	static final class LineFrame extends View {
		private final Bitmap line;
		private final Rect source = new Rect();
		private final RectF target = new RectF();
		private final int thickness;
		private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);

		LineFrame(final LauncherActivity activity, final Bitmap line, final int thickness, final float alpha) {
			super(activity);
			this.line = line;
			this.thickness = thickness;
			this.paint.setAlpha(Math.round(255 * alpha));
			setClickable(false);
			if (line != null) {
				// The banner border's line lies at a fixed place of the 256 x 64 texture.
				final float unit = line.getWidth() / 256f;
				this.source.set(Math.round(20 * unit), Math.round(12 * unit), Math.round(180 * unit), Math.round(17 * unit));
			}
		}

		@Override
		protected void onDraw(final Canvas canvas) {
			if (this.line == null) {
				return;
			}
			final float w = getWidth();
			final float h = getHeight();
			final float t = this.thickness;
			this.target.set(0, 0, w, t);
			canvas.drawBitmap(this.line, this.source, this.target, this.paint);
			this.target.set(0, h - t, w, h);
			canvas.drawBitmap(this.line, this.source, this.target, this.paint);
			this.target.set(0, 0, h, t);
			canvas.save();
			canvas.translate(t, 0);
			canvas.rotate(90);
			canvas.drawBitmap(this.line, this.source, this.target, this.paint);
			canvas.restore();
			canvas.save();
			canvas.translate(w, 0);
			canvas.rotate(90);
			canvas.drawBitmap(this.line, this.source, this.target, this.paint);
			canvas.restore();
		}
	}

	/** The ring of what is new over the area given. */
	final void ring(final FrameLayout parent, final float x, final float y, final float w, final float h) {
		place(parent, new AutocastRing(this.activity), x, y, w, h);
	}

	/** A short tip that a long press shows. */
	final void hint(final View view, final CharSequence note) {
		view.setOnLongClickListener(v -> {
			showHint(v, note.toString());
			return true;
		});
	}

	/** The name of a mastery tier: Unranked, then Combatant to Champion. */
	final CharSequence tierName(final int tier) {
		return glueLabel(tier <= 0 ? "UNRANKED" : TIER_KEYS[Math.min(tier, TIER_KEYS.length) - 1]).toString();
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
	final String nextTierTip(final int tier) {
		final int next = tier + 1;
		final StringBuilder tip = new StringBuilder(tierName(next).toString());
		tip.append('\n').append(getString(R.string.profile_tip_rating, rating(CampaignMastery.threshold(next))));
		if (next == 5) {
			tip.append('\n').append(getString(R.string.profile_tip_all_won));
		}
		else if (next >= 6) {
			tip.append('\n').append(getString(R.string.profile_tip_hard_won));
		}
		if (next == 7) {
			tip.append('\n').append(getString(R.string.profile_tip_hard_average,
					Math.round(CampaignMastery.CHAMPION_HARD_Q * 100)));
		}
		return tip.toString();
	}

	static ColorFilter grey(final float brightness) {
		final ColorMatrix matrix = new ColorMatrix();
		matrix.setSaturation(0);
		final ColorMatrix scale = new ColorMatrix();
		scale.setScale(brightness, brightness, brightness, 1);
		matrix.postConcat(scale);
		return new ColorMatrixColorFilter(matrix);
	}

	/** A picture inside its frame: the portrait frame of Reforged, the metal frame of the panels on the classic skin. */
	final FrameLayout framedPicture(final Bitmap picture, final float size) {
		final FrameLayout box = new FrameLayout(this.activity);
		final boolean reforged = this.activity.art.reforged();
		final int inset = px(size * (reforged ? 0.07f : 0.05f));
		final ImageView image = new ImageView(this.activity);
		image.setScaleType(ImageView.ScaleType.FIT_XY);
		if (picture != null) {
			image.setImageBitmap(picture);
		}
		else {
			image.setImageBitmap(FallbackArt.placeholder(this.activity.art.line()));
		}
		final FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(px(size) - (2 * inset),
				px(size) - (2 * inset));
		params.gravity = Gravity.CENTER;
		box.addView(image, params);
		final Bitmap frame = reforged ? this.activity.art.bitmap(SkinArt.PORTRAIT_FRAME) : null;
		final View edge;
		if (frame != null) {
			final ImageView view = new ImageView(this.activity);
			view.setScaleType(ImageView.ScaleType.FIT_XY);
			view.setImageBitmap(frame);
			edge = view;
		}
		else {
			edge = new View(this.activity);
			edge.setBackground(new LauncherKit.FrameDrawable(this.activity.art.bitmap(SkinArt.PANEL_BORDER),
					px(size * 0.1f)).fallback(0).line(this.activity.art.line()));
		}
		box.addView(edge, new FrameLayout.LayoutParams(MATCH, MATCH));
		return box;
	}

	/** The emblem of a mastery tier; {@code dim} greys it, as the tier not reached yet is shown. */
	final View badge(final int tier, final float size, final boolean dim) {
		final Bitmap art = this.activity.art.bitmap(SkinArt.badge(Math.max(0, Math.min(tier, 7))));
		if (this.activity.art.reforged()) {
			final ImageView view = new ImageView(this.activity);
			view.setScaleType(ImageView.ScaleType.FIT_CENTER);
			view.setImageBitmap(art);
			if (dim) {
				view.setColorFilter(grey(0.55f));
			}
			return view;
		}
		final FrameLayout box = framedPicture(art, size);
		if ((tier <= 0) || dim) {
			((ImageView) box.getChildAt(0)).setColorFilter(grey(tier <= 0 ? 0.6f : 0.55f));
		}
		if (tier >= 3) {
			box.addView(lineFrame(tier >= 5, Math.max(2, px(size * 0.05f)), dim ? 0.5f : 1f),
					new FrameLayout.LayoutParams(MATCH, MATCH));
		}
		return box;
	}

	/** The account's level icon in its frame: the Random line of the Battle.net icons, by the tier the wins reach. */
	final View levelIcon(final int iconTier, final float size) {
		final int tier = Math.max(1, Math.min(iconTier, LEVEL_PORTRAITS.length));
		final Bitmap art = this.activity.art.reforged()
				? this.activity.art.bitmap(SkinArt.portraitFile(LEVEL_PORTRAITS[tier - 1]))
				: this.activity.art.bitmap(SkinArt.badge(tier));
		return framedPicture(art, size);
	}

	/** The picture of a player icon in this skin; null when the game data has none of it. */
	final Bitmap iconArt(final PlayerIcons.Icon icon) {
		final String file = ProfileLogic.iconFile(icon, this.activity.art.reforged(), this.activity.art::has);
		return file == null ? null : this.activity.art.bitmap(file);
	}

	/** The icons of a race in an edition this skin has a picture of. */
	final List<PlayerIcons.Icon> shownIcons(final boolean expansion, final int race) {
		return ProfileLogic.shownIcons(expansion, race, this.activity.art.reforged(), this.activity.art::has);
	}

	/** The icon an edition's page opens on, or null. */
	final PlayerIcons.Icon firstIcon(final boolean expansion) {
		return ProfileLogic.firstIcon(expansion, this.activity.art.reforged(), this.activity.art::has);
	}

	/** The picture of a command button (the categories of the achievements) in this skin, or null. */
	final Bitmap buttonArt(final String button) {
		return this.activity.art.has(SkinArt.buttonFile(button)) ? this.activity.art.bitmap(SkinArt.buttonFile(button))
				: null;
	}

	/**
	 * An icon in the frame all icons have; a locked one is grey and dimmed, the one in use has the gold frame.
	 */
	final FrameLayout iconTile(final Bitmap art, final float size, final boolean locked, final boolean gold) {
		final FrameLayout box = framedPicture(art, size);
		final ImageView picture = (ImageView) box.getChildAt(0);
		if (locked) {
			picture.setColorFilter(grey(0.45f));
		}
		final boolean reforged = this.activity.art.reforged();
		final View edge = box.getChildAt(1);
		if (reforged && (edge instanceof ImageView)) {
			final ColorMatrix tint = new ColorMatrix(new float[] { gold ? 1.25f : 1f, 0, 0, 0, 0, 0, gold ? 0.95f : 1f, 0,
				0, 0, 0, 0, gold ? 0.35f : 1f, 0, 0, 0, 0, 0, 1, 0 });
			if (locked) {
				final ColorMatrix dim = new ColorMatrix();
				dim.setScale(0.7f, 0.7f, 0.7f, 1);
				tint.postConcat(dim);
			}
			((ImageView) edge).setColorFilter(new ColorMatrixColorFilter(tint));
		}
		else if (!reforged && gold) {
			box.addView(lineFrame(true, Math.max(2, px(size * 0.05f)), locked ? 0.55f : 1f),
					new FrameLayout.LayoutParams(MATCH, MATCH));
		}
		return box;
	}

	/** The small box on an icon's corner that tells its number (wins, or a difficulty): gold when reached, else grey. */
	final TextView chip(final CharSequence value, final float size, final boolean reached) {
		final TextView view = text(value, size, reached ? this.activity.art.gold() : this.activity.art.text2());
		view.setGravity(Gravity.CENTER);
		view.setPadding(px(size * 0.4f), 0, px(size * 0.4f), 0);
		view.setBackground(new LauncherKit.FrameDrawable(this.activity.art.bitmap(SkinArt.CHIP_FRAME), px(size * 0.42f))
				.filled(Color.argb(0xF0, 0x0A, 0x0A, 0x0E)).fillInset(px(size * 0.18f))
				.fallback(Color.argb(0xF0, 0x0A, 0x0A, 0x0E)).line(this.activity.art.line()));
		return view;
	}

	/** The icon a profile shows beside its name: the one it chose, before that the account's level icon. */
	final View playerIcon(final ProfileData data, final float size) {
		final PlayerIcons.Icon chosen = data.chosenIcon();
		final Bitmap art = iconArt(chosen);
		return art != null ? iconTile(art, size, false, false) : levelIcon(data.iconTier(), size);
	}

	/** A heading of a page's block: the skin's heading strip with the title in gold. */
	final void sectionHeader(final FrameLayout parent, final CharSequence title, final float x, final float y,
			final float w, final float h, final float size) {
		final ImageView strip = new ImageView(this.activity);
		strip.setScaleType(ImageView.ScaleType.FIT_XY);
		final Bitmap stripArt = this.activity.art.bitmap(SkinArt.SECTION_HEADER);
		if (stripArt != null) {
			strip.setImageBitmap(stripArt);
		}
		else {
			strip.setImageDrawable(new HeaderStrip(this.activity.art.line(), this.activity.art.gold()));
		}
		place(parent, strip, x, y, w, h);
		float textX = x + (h * 0.5f);
		final Bitmap ornament = this.activity.art.reforged() ? this.activity.art.bitmap(SkinArt.HEADER_ORNAMENT) : null;
		if (ornament != null) {
			final ImageView mark = new ImageView(this.activity);
			mark.setScaleType(ImageView.ScaleType.FIT_CENTER);
			mark.setImageBitmap(ornament);
			place(parent, mark, x + (h * 0.2f), y + (h * 0.2f), h * 2.1f, h * 0.6f);
			textX = x + (h * 2.4f);
		}
		label(parent, title, size, this.activity.art.gold(), textX, y + (h / 2), w - (textX - x), LEFT);
	}

	/** The skin's row background; a chosen row has the gold border. */
	final void rowBack(final FrameLayout parent, final float x, final float y, final float w, final float h,
			final boolean chosen) {
		final ImageView back = new ImageView(this.activity);
		back.setScaleType(ImageView.ScaleType.FIT_XY);
		back.setImageBitmap(this.activity.art.bitmap(SkinArt.ROW_BACK));
		if (back.getDrawable() == null) {
			back.setBackgroundColor(Color.argb(0x66, 0x20, 0x1E, 0x1A));
		}
		place(parent, back, x, y, w, h);
		if (chosen) {
			gold(parent, x, y, w, h);
		}
	}

	/** A chosen row's border, the game's gold frame where Reforged has it, else a gold line. */
	final void gold(final FrameLayout parent, final float x, final float y, final float w, final float h) {
		final Bitmap art = this.activity.art.reforged() ? this.activity.art.bitmap(SkinArt.ROW_GOLD) : null;
		final View border;
		if (art != null) {
			final ImageView view = new ImageView(this.activity);
			view.setScaleType(ImageView.ScaleType.FIT_XY);
			view.setImageBitmap(art);
			border = view;
		}
		else {
			final FrameLayout box = new FrameLayout(this.activity);
			box.setBackgroundColor(Color.argb(0x22, 0xE6, 0xB9, 0x4A));
			box.addView(lineFrame(true, Math.max(2, px(Math.min(h, w) * 0.06f)), 1f),
					new FrameLayout.LayoutParams(MATCH, MATCH));
			border = box;
		}
		place(parent, border, x, y, w, h);
	}

	final BarView bar(final float fraction) {
		return new BarView(this.activity, this.activity.art, fraction, 0);
	}

	/** The bar with a green segment after {@code fraction}: what the last game added. */
	final BarView bar(final float fraction, final float gain) {
		return new BarView(this.activity, this.activity.art, fraction, gain);
	}

	/** The experience and mastery bar: Reforged's ranked bar, the classic profile level bar. */
	static final class BarView extends View {
		private final Bitmap back;
		private final Bitmap fill;
		private final Bitmap cap;
		private final Bitmap frame;
		private final boolean reforged;
		private final int line;
		private final float fraction;
		private final float gain;
		private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);

		BarView(final LauncherActivity activity, final SkinCache.Art art, final float fraction, final float gain) {
			super(activity);
			this.back = art.bitmap(SkinArt.PBAR_BACK);
			this.fill = art.bitmap(SkinArt.PBAR_FILL);
			this.cap = art.bitmap(SkinArt.PBAR_CAP);
			this.frame = art.bitmap(SkinArt.PBAR_FRAME);
			this.reforged = art.reforged();
			this.line = art.line();
			this.fraction = Math.max(0, Math.min(1, fraction));
			this.gain = Math.max(0, Math.min(1 - this.fraction, gain));
		}

		/** The segment the last game added, in the green of a gain. */
		private void drawGain(final Canvas canvas, final float left, final float top, final float right,
				final float bottom) {
			if (this.gain <= 0) {
				return;
			}
			final float from = left + ((right - left) * this.fraction);
			final float to = left + ((right - left) * (this.fraction + this.gain));
			this.paint.setShader(new LinearGradient(0, top, 0, bottom, Color.rgb(0xB4, 0xF2, 0x8C),
					Color.rgb(0x2E, 0xA8, 0x3A), Shader.TileMode.CLAMP));
			canvas.drawRect(from, top, Math.max(from + 1, to), bottom, this.paint);
			this.paint.setShader(null);
		}

		@Override
		protected void onDraw(final Canvas canvas) {
			final float w = getWidth();
			final float h = getHeight();
			if (this.reforged) {
				drawReforged(canvas, w, h);
			}
			else {
				drawClassic(canvas, w, h);
			}
		}

		private void drawReforged(final Canvas canvas, final float w, final float h) {
			final RectF all = new RectF(0, 0, w, h);
			if (this.back != null) {
				canvas.drawBitmap(this.back, null, all, this.paint);
			}
			else {
				this.paint.setColor(Color.argb(0xE0, 4, 4, 8));
				canvas.drawRoundRect(all, h * 0.3f, h * 0.3f, this.paint);
			}
			final float filled = w * this.fraction;
			if ((this.fill == null) && (filled > 0)) {
				// Without the ranked bar's art the bar is still read: a plain gold fill.
				this.paint.setShader(new LinearGradient(0, 0, 0, h, Color.rgb(0xFF, 0xC8, 0x50),
						Color.rgb(0xC0, 0x78, 0x10), Shader.TileMode.CLAMP));
				canvas.drawRect(0, h * 0.12f, Math.max(1, filled), h * 0.88f, this.paint);
				this.paint.setShader(null);
			}
			if ((this.fill != null) && (filled > 0)) {
				canvas.save();
				canvas.clipRect(0, 0, Math.max(1, filled), h);
				canvas.drawBitmap(this.fill, null, all, this.paint);
				canvas.restore();
				if ((this.cap != null) && (this.fraction > 0.02f) && (this.fraction < 0.99f)) {
					final float capW = Math.max(4, h * 1.6f);
					canvas.drawBitmap(this.cap, null, new RectF(Math.max(0, filled - capW), h * 0.12f, filled, h * 0.88f),
							this.paint);
				}
			}
			drawGain(canvas, 0, h * 0.2f, w, h * 0.8f);
			if (this.frame != null) {
				canvas.drawBitmap(this.frame, null, all, this.paint);
			}
			else {
				this.paint.setStyle(Paint.Style.STROKE);
				this.paint.setStrokeWidth(Math.max(2, h * 0.08f));
				this.paint.setColor(this.line);
				canvas.drawRoundRect(new RectF(h * 0.04f, h * 0.04f, w - (h * 0.04f), h - (h * 0.04f)), h * 0.3f,
						h * 0.3f, this.paint);
				this.paint.setStyle(Paint.Style.FILL);
			}
		}

		private void drawClassic(final Canvas canvas, final float w, final float h) {
			final float ix = h * 25 / 41;
			final float iy = h * 7 / 41;
			final RectF inner = new RectF(ix, iy, w - (h * 23 / 41), h - iy);
			this.paint.setColor(Color.argb(0xFF, 4, 4, 10));
			canvas.drawRect(inner, this.paint);
			if ((this.fill != null) && (this.fraction > 0)) {
				canvas.save();
				canvas.clipRect(inner.left, inner.top, inner.left + (inner.width() * this.fraction), inner.bottom);
				canvas.drawBitmap(this.fill, null, inner, this.paint);
				canvas.restore();
			}
			if ((this.fill == null) && (this.fraction > 0)) {
				this.paint.setShader(new LinearGradient(0, inner.top, 0, inner.bottom, Color.rgb(0x40, 0x90, 0xF0),
						Color.rgb(0x10, 0x40, 0xA0), Shader.TileMode.CLAMP));
				canvas.drawRect(inner.left, inner.top, inner.left + (inner.width() * this.fraction), inner.bottom,
						this.paint);
				this.paint.setShader(null);
			}
			drawGain(canvas, inner.left, inner.top, inner.right, inner.bottom);
			if (this.frame != null) {
				// The border's visible part of its 256 x 64 picture, three pieces: both ends as they are, the middle stretched.
				final float unit = this.frame.getWidth() / 256f;
				final Rect source = new Rect(Math.round(8 * unit), Math.round(11 * unit), Math.round(248 * unit),
						Math.round(52 * unit));
				final int capSource = Math.round(30 * unit);
				final float capTarget = 30 * h / 41;
				canvas.drawBitmap(this.frame, new Rect(source.left, source.top, source.left + capSource, source.bottom),
						new RectF(0, 0, capTarget, h), this.paint);
				canvas.drawBitmap(this.frame,
						new Rect(source.left + capSource, source.top, source.right - capSource, source.bottom),
						new RectF(capTarget, 0, w - capTarget, h), this.paint);
				canvas.drawBitmap(this.frame, new Rect(source.right - capSource, source.top, source.right, source.bottom),
						new RectF(w - capTarget, 0, w, h), this.paint);
			}
		}
	}

	/** The heading strip drawn when the data lacks the skin's own: a faint band with a line under it. */
	private static final class HeaderStrip extends android.graphics.drawable.Drawable {
		private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
		private final int line;
		private final int gold;

		HeaderStrip(final int line, final int gold) {
			this.line = line;
			this.gold = gold;
		}

		@Override
		public void draw(final Canvas canvas) {
			final Rect bounds = getBounds();
			this.paint.setShader(new LinearGradient(bounds.left, 0, bounds.right, 0, Color.argb(0x70, 0x30, 0x2C, 0x24),
					Color.argb(0x00, 0x30, 0x2C, 0x24), Shader.TileMode.CLAMP));
			canvas.drawRect(bounds, this.paint);
			this.paint.setShader(new LinearGradient(bounds.left, 0, bounds.right, 0, this.gold, this.line,
					Shader.TileMode.CLAMP));
			canvas.drawRect(bounds.left, bounds.bottom - Math.max(2, bounds.height() * 0.06f), bounds.right,
					bounds.bottom, this.paint);
			this.paint.setShader(null);
		}

		@Override
		public void setAlpha(final int alpha) {
		}

		@Override
		public void setColorFilter(final android.graphics.ColorFilter filter) {
		}

		@Override
		public int getOpacity() {
			return android.graphics.PixelFormat.TRANSLUCENT;
		}
	}

	/** The green mark of a mission whose last win raised its result. */
	static final class RaisedMark extends View {
		private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
		private final Path path = new Path();

		RaisedMark(final LauncherActivity activity) {
			super(activity);
			this.paint.setColor(GREEN);
		}

		@Override
		protected void onDraw(final Canvas canvas) {
			final float w = getWidth();
			final float h = getHeight();
			this.path.reset();
			this.path.moveTo(w / 2, 0);
			this.path.lineTo(w, h);
			this.path.lineTo(0, h);
			this.path.close();
			canvas.drawPath(this.path, this.paint);
		}
	}

	/** A view as the picture of an image of the skin. */
	final ImageView picture(final String name, final ImageView.ScaleType scale) {
		final ImageView view = image(name, scale);
		view.setLayoutParams(new ViewGroup.LayoutParams(MATCH, MATCH));
		return view;
	}
}
