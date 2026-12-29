package com.etheller.warsmash.android;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;

import com.etheller.warsmash.launcher.GlueText;
import com.etheller.warsmash.launcher.SkinArt;
import com.etheller.warsmash.launcher.TabGlow;

/**
 * Drawing pieces of the launcher: game frames, buttons and bars put together from the art that the preparation step
 * cached, each with a plain fallback for art the game data does not have.
 */
final class LauncherKit {
	static final int GOLD = SkinArt.Palette.of(false).gold;
	static final int TEXT = SkinArt.Palette.of(false).text;
	static final int TEXT2 = SkinArt.Palette.of(false).text2;
	static final int CAPTION = SkinArt.Palette.CAPTION;
	static final int DISABLED = SkinArt.Palette.DISABLED;
	static final int BRONZE = SkinArt.Palette.of(false).line;
	static final int OK = SkinArt.Palette.OK;
	static final int OFF = SkinArt.Palette.OFF;

	private LauncherKit() {
	}

	/**
	 * A backdrop as the glue screens draw it: the eight pieces of an edge file around a tiled or plain background. The
	 * pieces come as one 3 x 3 image whose middle is empty.
	 */
	static final class FrameDrawable extends Drawable {
		private final Bitmap nine;
		private final float border;
		private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
		private final Paint fill = new Paint();
		private final Paint fallback = new Paint(Paint.ANTI_ALIAS_FLAG);
		private final Rect source = new Rect();
		private final RectF target = new RectF();
		private Bitmap tile;
		private float tileSize;
		private int fillColor;
		private int fallbackFill;
		private int fallbackLine = BRONZE;
		private boolean centre;
		private float fillInset = -1;

		FrameDrawable(final Bitmap nine, final float border) {
			this.nine = nine;
			this.border = border;
		}

		/** Also draws the middle of the 3 x 3 image, for frames that are whole pictures (the Reforged ones). */
		FrameDrawable centre() {
			this.centre = true;
			return this;
		}

		FrameDrawable line(final int color) {
			this.fallbackLine = color;
			return this;
		}

		FrameDrawable tiled(final Bitmap tile, final float size) {
			this.tile = tile;
			this.tileSize = size;
			return this;
		}

		FrameDrawable filled(final int color) {
			this.fillColor = color;
			return this;
		}

		/**
		 * Starts the background this far in instead of at the edge pieces' inner side, as the glue backdrops' background
		 * insets do: the inner part of an edge piece is see-through and would show a gap.
		 */
		FrameDrawable fillInset(final float inset) {
			this.fillInset = inset;
			return this;
		}

		/** Drawn when the edge file is missing: a plain box in the launcher palette. */
		FrameDrawable fallback(final int color) {
			this.fallbackFill = color;
			return this;
		}

		@Override
		public void draw(final Canvas canvas) {
			final Rect bounds = getBounds();
			final float b = Math.min(this.border, Math.min(bounds.width(), bounds.height()) / 2f);
			final float f = this.fillInset >= 0 ? Math.min(this.fillInset, b) : b;
			final RectF inner = new RectF(bounds.left + f, bounds.top + f, bounds.right - f, bounds.bottom - f);
			if (this.fillColor != 0) {
				this.fill.setShader(null);
				this.fill.setColor(this.fillColor);
				canvas.drawRect(inner, this.fill);
			}
			if (this.tile != null) {
				final BitmapShader shader = new BitmapShader(this.tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
				final Matrix matrix = new Matrix();
				final float scale = this.tileSize / this.tile.getWidth();
				matrix.setScale(scale, scale);
				matrix.postTranslate(inner.left, inner.top);
				shader.setLocalMatrix(matrix);
				this.fill.setColor(Color.WHITE);
				this.fill.setShader(shader);
				this.fill.setFilterBitmap(true);
				canvas.drawRect(inner, this.fill);
			}
			if (this.nine == null) {
				if (this.fallbackFill != 0) {
					this.fallback.setStyle(Paint.Style.FILL);
					this.fallback.setColor(this.fallbackFill);
					canvas.drawRect(new RectF(bounds), this.fallback);
				}
				this.fallback.setStyle(Paint.Style.STROKE);
				this.fallback.setStrokeWidth(Math.max(2, b / 6));
				this.fallback.setColor(this.fallbackLine);
				final RectF edge = new RectF(bounds);
				edge.inset(b / 6, b / 6);
				canvas.drawRect(edge, this.fallback);
				return;
			}
			final int s = this.nine.getWidth() / 3;
			final float x0 = bounds.left;
			final float x1 = bounds.left + b;
			final float x2 = bounds.right - b;
			final float x3 = bounds.right;
			final float y0 = bounds.top;
			final float y1 = bounds.top + b;
			final float y2 = bounds.bottom - b;
			final float y3 = bounds.bottom;
			piece(canvas, 0, 0, s, x0, y0, x1, y1);
			piece(canvas, 1, 0, s, x1, y0, x2, y1);
			piece(canvas, 2, 0, s, x2, y0, x3, y1);
			piece(canvas, 0, 1, s, x0, y1, x1, y2);
			if (this.centre) {
				piece(canvas, 1, 1, s, x1, y1, x2, y2);
			}
			piece(canvas, 2, 1, s, x2, y1, x3, y2);
			piece(canvas, 0, 2, s, x0, y2, x1, y3);
			piece(canvas, 1, 2, s, x1, y2, x2, y3);
			piece(canvas, 2, 2, s, x2, y2, x3, y3);
		}

		private void piece(final Canvas canvas, final int column, final int row, final int s, final float left,
				final float top, final float right, final float bottom) {
			if ((right <= left) || (bottom <= top)) {
				return;
			}
			this.source.set(column * s, row * s, (column + 1) * s, (row + 1) * s);
			final float corner = Math.min(this.border, Math.min(getBounds().width(), getBounds().height()) / 2f);
			if ((column == 1) && SkinArt.middleCut(getBounds().width(), corner)) {
				this.source.set(s - 1, row * s, s, (row + 1) * s);
			}
			this.target.set(left, top, right, bottom);
			canvas.drawBitmap(this.nine, this.source, this.target, this.paint);
		}

		@Override
		public void setAlpha(final int alpha) {
			this.paint.setAlpha(alpha);
		}

		@Override
		public void setColorFilter(final ColorFilter colorFilter) {
			this.paint.setColorFilter(colorFilter);
		}

		@Override
		public int getOpacity() {
			return PixelFormat.TRANSLUCENT;
		}
	}

	/** An image scaled to cover its bounds, cropped around a horizontal focus point (0 = left edge, 1 = right). */
	static final class CoverDrawable extends Drawable {
		private final Bitmap bitmap;
		private final float focus;
		private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
		private final int scrim;

		CoverDrawable(final Bitmap bitmap, final float focus, final int scrim) {
			this.bitmap = bitmap;
			this.focus = focus;
			this.scrim = scrim;
		}

		@Override
		public void draw(final Canvas canvas) {
			final Rect bounds = getBounds();
			if (this.bitmap == null) {
				canvas.drawColor(Color.BLACK);
				return;
			}
			final float scale = Math.max(bounds.width() / (float) this.bitmap.getWidth(),
					bounds.height() / (float) this.bitmap.getHeight());
			final float visibleW = bounds.width() / scale;
			final float visibleH = bounds.height() / scale;
			final float left = (this.bitmap.getWidth() - visibleW) * this.focus;
			final float top = (this.bitmap.getHeight() - visibleH) / 2;
			final Rect source = new Rect(Math.round(left), Math.round(top), Math.round(left + visibleW),
					Math.round(top + visibleH));
			canvas.save();
			canvas.clipRect(bounds);
			canvas.drawBitmap(this.bitmap, source, bounds, this.paint);
			if (this.scrim != 0) {
				canvas.drawColor(this.scrim);
			}
			canvas.restore();
		}

		@Override
		public void setAlpha(final int alpha) {
			this.paint.setAlpha(alpha);
		}

		@Override
		public void setColorFilter(final ColorFilter colorFilter) {
			this.paint.setColorFilter(colorFilter);
		}

		@Override
		public int getOpacity() {
			return PixelFormat.OPAQUE;
		}
	}

	/** A scene's still where its placement puts it on the view. */
	static final class PlacedDrawable extends Drawable {
		private final Bitmap bitmap;
		private final RectF place;
		private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);

		/** @param place the picture's place on the view, in the view's pixels */
		PlacedDrawable(final Bitmap bitmap, final RectF place) {
			this.bitmap = bitmap;
			this.place = place;
		}

		@Override
		public void draw(final Canvas canvas) {
			final Rect bounds = getBounds();
			canvas.save();
			canvas.clipRect(bounds);
			canvas.drawColor(Color.BLACK);
			canvas.translate(bounds.left, bounds.top);
			canvas.drawBitmap(this.bitmap, null, this.place, this.paint);
			canvas.restore();
		}

		@Override
		public void setAlpha(final int alpha) {
			this.paint.setAlpha(alpha);
		}

		@Override
		public void setColorFilter(final ColorFilter colorFilter) {
			this.paint.setColorFilter(colorFilter);
		}

		@Override
		public int getOpacity() {
			return PixelFormat.OPAQUE;
		}
	}

	/** The glue click sounds: the big one for main actions, the mouse click for the rest. */
	interface Clicks {
		void play(boolean main);
	}

	static Clicks clicks;

	/**
	 * A blue glue screen button (GlueScreen-Button1): normal, pressed and disabled backdrops, gold text, and the text
	 * pushed down while pressed as ButtonPushedTextOffset does.
	 */
	static final class GlueButton extends TextView {
		/** A button that destroys (Delete) or confirms (the page's main action), as the design colours them. */
		static final int TONE_PLAIN = 0;
		static final int TONE_DANGER = 1;
		static final int TONE_CONFIRM = 2;
		/** Reforged's tab: dark at rest, bright when it is the page shown. */
		static final int TONE_TAB = 3;
		private static final int DANGER_TEXT = SkinArt.Palette.DANGER_TEXT;
		private final SkinCache.Art art;
		private float height;
		private float push;
		private float holderRim;
		private int gold;
		private boolean white;
		private boolean main;
		private int glyph;
		private int tone;
		private final Paint glyphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
		private final Path glyphPath = new Path();

		static final int GLYPH_NONE = 0;
		/** An X: the delete button at the end of a list row. */
		static final int GLYPH_CROSS = 1;
		/** The play triangle: the button that starts the game of the chosen map. */
		static final int GLYPH_PLAY = 2;
		/** A pencil: the button that edits (renames) what stands beside it. */
		static final int GLYPH_PENCIL = 3;
		/** A magnifying glass: the button that opens a list to search. */
		static final int GLYPH_SEARCH = 4;
		private Bitmap icon;
		private Bitmap glow;
		private final RectF glowTarget = new RectF();
		private final Paint glowPaint = new Paint(Paint.FILTER_BITMAP_FLAG);

		GlueButton(final Context context, final SkinCache.Art art, final float height, final float textSize) {
			super(context);
			this.art = art;
			this.height = height;
			setBackground(backdrop(art, height, TONE_PLAIN));
			this.gold = restText(art);
			setGravity(Gravity.CENTER);
			setMaxLines(1);
			setIncludeFontPadding(false);
			setTypeface(art.font());
			setTextSize(TypedValue.COMPLEX_UNIT_PX, textSize);
			setTextColor(this.gold);
			setShadowLayer(1, textSize * 0.06f, textSize * 0.06f, Color.BLACK);
			setPadding(0, 0, 0, 0);
			this.push = height * 0.03f;
		}

		/** The text of a button at rest: gold on the classic button, light parchment on the Reforged one. */
		static int restText(final SkinCache.Art art) {
			return art.palette().buttonText;
		}

		/**
		 * The glue button's backdrop: normal, pressed and disabled. The Reforged skin has red and green buttons; the
		 * classic one keeps the blue backdrop, its confirming button pressed down as the original's default one.
		 */
		static Drawable backdrop(final SkinCache.Art art, final float height, final int tone) {
			// The Reforged buttons are whole pictures with a wider rim.
			final float border = art.reforged() ? Math.max(8, height * 0.3f) : Math.max(4, height * 0.22f);
			final float tile = height * 0.6f;
			String normal = SkinArt.BUTTON_BORDER;
			String normalBackground = SkinArt.BUTTON_BACKGROUND;
			int normalFallback = Color.rgb(0x14, 0x23, 0x9A);
			String down = SkinArt.BUTTON_BORDER_DOWN;
			if (art.reforged() && (tone != TONE_PLAIN)) {
				final boolean red = tone == TONE_DANGER;
				if (art.has(red ? SkinArt.BUTTON_RED : SkinArt.BUTTON_GREEN)) {
					normal = red ? SkinArt.BUTTON_RED : SkinArt.BUTTON_GREEN;
					down = red ? SkinArt.BUTTON_RED_DOWN : SkinArt.BUTTON_GREEN_DOWN;
				}
				normalFallback = red ? Color.rgb(0x8A, 0x1E, 0x14) : Color.rgb(0x3C, 0x8A, 0x2E);
			}
			else if (!art.reforged() && (tone == TONE_CONFIRM)) {
				normal = SkinArt.BUTTON_BORDER_DOWN;
				normalBackground = SkinArt.BUTTON_BACKGROUND_DOWN;
				normalFallback = Color.rgb(0x00, 0x00, 0x39);
			}
			final StateListDrawable states = new StateListDrawable();
			if (art.reforged() && (tone == TONE_TAB)) {
				final Drawable dark = button(art, SkinArt.BUTTON_BORDER_DISABLED, SkinArt.BUTTON_BACKGROUND_DISABLED,
						border, tile, Color.rgb(0x0B, 0x0B, 0x0D));
				states.addState(new int[] { -android.R.attr.state_enabled }, dark);
				states.addState(new int[] { android.R.attr.state_selected }, button(art, SkinArt.BUTTON_BORDER,
						SkinArt.BUTTON_BACKGROUND, border, tile, normalFallback));
				states.addState(new int[] { android.R.attr.state_pressed }, button(art, SkinArt.BUTTON_BORDER_DOWN,
						SkinArt.BUTTON_BACKGROUND_DOWN, border, tile, Color.rgb(0x00, 0x00, 0x39)));
				states.addState(new int[0], button(art, SkinArt.BUTTON_BORDER_DISABLED,
						SkinArt.BUTTON_BACKGROUND_DISABLED, border, tile, Color.rgb(0x0B, 0x0B, 0x0D)));
				return states;
			}
			states.addState(new int[] { -android.R.attr.state_enabled }, button(art, SkinArt.BUTTON_BORDER_DISABLED,
					SkinArt.BUTTON_BACKGROUND_DISABLED, border, tile, Color.rgb(0x0B, 0x0B, 0x0D)));
			// A selected button (the page shown, the chosen tab) keeps the pressed look.
			for (final int state : new int[] { android.R.attr.state_pressed, android.R.attr.state_selected }) {
				states.addState(new int[] { state }, button(art, down, SkinArt.BUTTON_BACKGROUND_DOWN, border, tile,
						Color.rgb(0x00, 0x00, 0x39)));
			}
			states.addState(new int[0], button(art, normal, normalBackground, border, tile, normalFallback));
			return states;
		}

		/** Red for a destroying button, green for the confirming one (classic: its text colour and pressed look). */
		void setTone(final int tone) {
			this.tone = tone;
			applyBackdrop();
			this.gold = (tone == TONE_DANGER) && !this.art.reforged() ? DANGER_TEXT : restText(this.art);
			this.white = tone == TONE_CONFIRM;
			refreshDrawableState();
		}

		private void applyBackdrop() {
			final Drawable backdrop = backdrop(this.art, this.height, this.tone);
			if (this.holderRim > 0) {
				setBackground(new HolderDrawable(this.art.bitmap(SkinArt.HOLDER), backdrop, this.holderRim,
						this.holderRim / SkinArt.HOLDER_RIM));
			}
			else {
				setBackground(backdrop);
			}
			refreshDrawableState();
		}

		/**
		 * Sets the button in the classic skin's stone holder, as the original draws its menu buttons: the frame takes the
		 * view's whole place and the blue button its middle. The Reforged skin has no holder and is left as it is.
		 */
		void setHolder() {
			if (this.art.reforged() || (this.art.bitmap(SkinArt.HOLDER) == null)) {
				return;
			}
			this.holderRim = this.height * SkinArt.HOLDER_RIM;
			this.height -= 2 * this.holderRim;
			this.push = this.height * 0.03f;
			applyBackdrop();
		}

		/** The width of the holder's frame in pixels, 0 when the button has none. */
		float holderRim() {
			return this.holderRim;
		}

		/** A symbol drawn over the button's middle in the text's colour, for a button too small for a word. */
		void setGlyph(final int glyph) {
			this.glyph = glyph;
			invalidate();
		}

		/** The game's own picture drawn over the button's middle, in its own colours. */
		void setIcon(final Bitmap icon) {
			this.icon = icon;
			invalidate();
		}

		/** The classic skin's chosen tab: lit from inside while it is the selected one. */
		void setGlow(final boolean glow) {
			if (glow && (this.glow == null)) {
				this.glow = Bitmap.createBitmap(TabGlow.pixels(64, 16), 64, 16, Bitmap.Config.ARGB_8888);
			}
			else if (!glow) {
				this.glow = null;
			}
			invalidate();
		}

		/** The page's main action clicks with the big button sound. */
		void setMain(final boolean main) {
			this.main = main;
		}

		@Override
		public boolean performClick() {
			if (clicks != null) {
				clicks.play(this.main);
			}
			return super.performClick();
		}

		private static FrameDrawable button(final SkinCache.Art art, final String border, final String background,
				final float size, final float tile, final int fallback) {
			final FrameDrawable drawable = new FrameDrawable(art.bitmap(border), size)
					.tiled(art.bitmap(background), tile).fallback(fallback);
			return art.reforged() ? drawable.centre() : drawable;
		}

		@Override
		protected void drawableStateChanged() {
			super.drawableStateChanged();
			setTextColor(isEnabled() ? (isPressed() || isSelected() || this.white ? Color.WHITE : this.gold) : DISABLED);
			invalidate();
		}

		@Override
		protected void onDraw(final Canvas canvas) {
			if ((this.glow != null) && isSelected()) {
				final float inset = (Math.max(4, this.height * 0.22f) * 0.8f) + this.holderRim;
				this.glowTarget.set(inset, inset, getWidth() - inset, getHeight() - inset);
				canvas.drawBitmap(this.glow, null, this.glowTarget, this.glowPaint);
			}
			// Only the text moves; the backdrop is drawn before onDraw and stays.
			if (isPressed() || isSelected()) {
				canvas.save();
				canvas.translate(this.push * 0.7f, this.push);
				super.onDraw(canvas);
				drawGlyph(canvas);
				canvas.restore();
			}
			else {
				super.onDraw(canvas);
				drawGlyph(canvas);
			}
		}

		private void drawGlyph(final Canvas canvas) {
			final float w = getWidth();
			final float h = getHeight();
			if (this.icon != null) {
				final float side = (Math.min(w, h) - (2 * this.holderRim)) * 0.78f;
				final RectF target = new RectF((w - side) / 2, (h - side) / 2, (w + side) / 2, (h + side) / 2);
				canvas.drawBitmap(this.icon, null, target, this.glyphPaint);
				return;
			}
			if (this.glyph == GLYPH_NONE) {
				return;
			}
			final float size = Math.min(w, h) * 0.42f;
			final float cx = w / 2;
			final float cy = h / 2;
			this.glyphPaint.setColor(getCurrentTextColor());
			if (this.glyph == GLYPH_CROSS) {
				if ((this.tone == TONE_DANGER) && !this.art.reforged() && isEnabled()) {
					// The classic delete mark is the saturated red of the game's own cross.
					this.glyphPaint.setColor(0xFFE8221C);
				}
				this.glyphPaint.setStyle(Paint.Style.STROKE);
				this.glyphPaint.setStrokeCap(Paint.Cap.ROUND);
				this.glyphPaint.setStrokeWidth(Math.max(2, size * 0.28f));
				final float r = size * 0.5f;
				canvas.drawLine(cx - r, cy - r, cx + r, cy + r, this.glyphPaint);
				canvas.drawLine(cx - r, cy + r, cx + r, cy - r, this.glyphPaint);
			}
			else if (this.glyph == GLYPH_SEARCH) {
				drawSearch(canvas, cx, cy, size * 1.25f, this.glyphPaint);
			}
			else if (this.glyph == GLYPH_PENCIL) {
				// A pencil lying along the diagonal, its point at the lower left.
				this.glyphPaint.setStyle(Paint.Style.FILL);
				final float s = size * 1.1f;
				canvas.save();
				canvas.translate(cx, cy);
				canvas.rotate(-45);
				canvas.drawRoundRect(new RectF(-s * 0.35f, -s * 0.24f, s * 0.95f, s * 0.24f), s * 0.08f, s * 0.08f,
						this.glyphPaint);
				this.glyphPath.reset();
				this.glyphPath.moveTo(-s * 0.45f, -s * 0.24f);
				this.glyphPath.lineTo(-s * 0.98f, 0);
				this.glyphPath.lineTo(-s * 0.45f, s * 0.24f);
				this.glyphPath.close();
				canvas.drawPath(this.glyphPath, this.glyphPaint);
				canvas.restore();
			}
			else {
				this.glyphPaint.setStyle(Paint.Style.FILL);
				final float r = size * 0.62f;
				this.glyphPath.reset();
				// The triangle's centre of mass sits a little left of the box's middle, so that it looks centred.
				this.glyphPath.moveTo(cx - (r * 0.7f), cy - r);
				this.glyphPath.lineTo(cx + (r * 1.0f), cy);
				this.glyphPath.lineTo(cx - (r * 0.7f), cy + r);
				this.glyphPath.close();
				canvas.drawPath(this.glyphPath, this.glyphPaint);
			}
		}
	}

	/** The stone holder stretched round a button: its corners keep their shape, the sides and the middle stretch. */
	static final class HolderDrawable extends Drawable implements Drawable.Callback {
		private final Bitmap holder;
		private final Drawable inner;
		private final float rim;
		private final float fullHeight;
		private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
		private final Rect source = new Rect();
		private final RectF target = new RectF();

		HolderDrawable(final Bitmap holder, final Drawable inner, final float rim, final float fullHeight) {
			this.holder = holder;
			this.inner = inner;
			this.rim = rim;
			this.fullHeight = fullHeight;
			inner.setCallback(this);
		}

		@Override
		public void draw(final Canvas canvas) {
			final Rect bounds = getBounds();
			final int bw = this.holder.getWidth();
			final int bh = this.holder.getHeight();
			final int sc = Math.round(bh * SkinArt.HOLDER_CORNER);
			final float dc = Math.min(this.fullHeight * SkinArt.HOLDER_CORNER, Math.min(bounds.width(), bounds.height()) / 2f);
			final int[] sx = { 0, sc, bw - sc, bw };
			final int[] sy = { 0, sc, bh - sc, bh };
			final float[] dx = { bounds.left, bounds.left + dc, bounds.right - dc, bounds.right };
			final float[] dy = { bounds.top, bounds.top + dc, bounds.bottom - dc, bounds.bottom };
			for (int row = 0; row < 3; row++) {
				for (int column = 0; column < 3; column++) {
					this.source.set(sx[column], sy[row], sx[column + 1], sy[row + 1]);
					this.target.set(dx[column], dy[row], dx[column + 1], dy[row + 1]);
					canvas.drawBitmap(this.holder, this.source, this.target, this.paint);
				}
			}
			this.inner.draw(canvas);
		}

		@Override
		protected void onBoundsChange(final Rect bounds) {
			this.inner.setBounds(Math.round(bounds.left + this.rim), Math.round(bounds.top + this.rim),
					Math.round(bounds.right - this.rim), Math.round(bounds.bottom - this.rim));
		}

		@Override
		public boolean isStateful() {
			return true;
		}

		@Override
		protected boolean onStateChange(final int[] state) {
			return this.inner.setState(state);
		}

		@Override
		public void setAlpha(final int alpha) {
			this.paint.setAlpha(alpha);
			this.inner.setAlpha(alpha);
		}

		@Override
		public void setColorFilter(final android.graphics.ColorFilter filter) {
			this.paint.setColorFilter(filter);
		}

		@Override
		public int getOpacity() {
			return android.graphics.PixelFormat.TRANSLUCENT;
		}

		@Override
		public void invalidateDrawable(final Drawable who) {
			invalidateSelf();
		}

		@Override
		public void scheduleDrawable(final Drawable who, final Runnable what, final long when) {
		}

		@Override
		public void unscheduleDrawable(final Drawable who, final Runnable what) {
		}
	}

	/** A magnifying glass of the given width centred on a point, in the paint's colour. */
	static void drawSearch(final Canvas canvas, final float cx, final float cy, final float size, final Paint paint) {
		paint.setStyle(Paint.Style.STROKE);
		paint.setStrokeCap(Paint.Cap.ROUND);
		paint.setStrokeWidth(Math.max(2, size * 0.13f));
		final float r = size * 0.28f;
		final float lensX = cx - (size * 0.1f);
		final float lensY = cy - (size * 0.1f);
		canvas.drawCircle(lensX, lensY, r, paint);
		final float edge = r * 0.7071f;
		canvas.drawLine(lensX + edge, lensY + edge, cx + (size * 0.4f), cy + (size * 0.4f), paint);
	}

	/** The magnifying glass as a view, for where the game data has no picture of one. */
	static final class SearchMark extends View {
		private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

		SearchMark(final Context context, final int color) {
			super(context);
			this.paint.setColor(color);
		}

		@Override
		protected void onDraw(final Canvas canvas) {
			final float side = Math.min(getWidth(), getHeight());
			drawSearch(canvas, getWidth() / 2f, getHeight() / 2f, side * 0.9f, this.paint);
		}
	}

	/** A folder of a map list, drawn: closed, or open with its front flap tilted. */
	static final class FolderMark extends View {
		private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
		private final Path path = new Path();
		private final boolean open;

		FolderMark(final Context context, final boolean open) {
			super(context);
			this.open = open;
		}

		@Override
		protected void onDraw(final Canvas canvas) {
			final float w = getWidth();
			final float h = getHeight();
			this.path.reset();
			this.path.moveTo(0, h * 0.2f);
			this.path.lineTo(w * 0.38f, h * 0.2f);
			this.path.lineTo(w * 0.48f, h * 0.32f);
			this.path.lineTo(w, h * 0.32f);
			this.path.lineTo(w, h * 0.88f);
			this.path.lineTo(0, h * 0.88f);
			this.path.close();
			this.paint.setColor(0xFFB8860B);
			canvas.drawPath(this.path, this.paint);
			this.path.reset();
			if (this.open) {
				this.path.moveTo(w * 0.16f, h * 0.46f);
				this.path.lineTo(w, h * 0.46f);
				this.path.lineTo(w * 0.84f, h * 0.88f);
				this.path.lineTo(0, h * 0.88f);
			}
			else {
				this.path.moveTo(0, h * 0.4f);
				this.path.lineTo(w, h * 0.4f);
				this.path.lineTo(w, h * 0.88f);
				this.path.lineTo(0, h * 0.88f);
			}
			this.path.close();
			this.paint.setColor(0xFFF2C94C);
			canvas.drawPath(this.path, this.paint);
		}
	}

	/** The glue check box: its background, and the check over it when checked; plain drawn boxes without the art. */
	static final class CheckDrawable extends Drawable {
		private final Bitmap background;
		private final Bitmap check;
		private final int line;
		private final int mark;
		private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
		private boolean checked;

		CheckDrawable(final SkinCache.Art art) {
			this.background = art.bitmap(SkinArt.CHECKBOX);
			this.check = art.bitmap(SkinArt.CHECKBOX_CHECK);
			this.line = art.line();
			this.mark = art.gold();
		}

		void setChecked(final boolean checked) {
			this.checked = checked;
			invalidateSelf();
		}

		@Override
		public void draw(final Canvas canvas) {
			final RectF bounds = new RectF(getBounds());
			if (this.background != null) {
				canvas.drawBitmap(this.background, null, bounds, this.paint);
			}
			else {
				this.paint.setStyle(Paint.Style.FILL);
				this.paint.setColor(Color.rgb(0x05, 0x06, 0x0C));
				canvas.drawRect(bounds, this.paint);
				this.paint.setStyle(Paint.Style.STROKE);
				this.paint.setStrokeWidth(Math.max(2, bounds.width() / 16));
				this.paint.setColor(this.line);
				canvas.drawRect(bounds, this.paint);
			}
			if (!this.checked) {
				return;
			}
			if (this.check != null) {
				canvas.drawBitmap(this.check, null, bounds, this.paint);
			}
			else {
				this.paint.setStyle(Paint.Style.STROKE);
				this.paint.setStrokeWidth(Math.max(3, bounds.width() / 9));
				this.paint.setColor(this.mark);
				final float w = bounds.width();
				canvas.drawLine(bounds.left + (w * 0.22f), bounds.top + (w * 0.52f), bounds.left + (w * 0.42f),
						bounds.top + (w * 0.74f), this.paint);
				canvas.drawLine(bounds.left + (w * 0.42f), bounds.top + (w * 0.74f), bounds.left + (w * 0.8f),
						bounds.top + (w * 0.26f), this.paint);
			}
		}

		@Override
		public void setAlpha(final int alpha) {
			this.paint.setAlpha(alpha);
		}

		@Override
		public void setColorFilter(final ColorFilter colorFilter) {
			this.paint.setColorFilter(colorFilter);
		}

		@Override
		public int getOpacity() {
			return PixelFormat.TRANSLUCENT;
		}
	}

	/**
	 * The glue radio button. The Reforged interface has none of its own, so there, as without the art, it is a ring in
	 * the skin's line colour with a gold dot.
	 */
	static final class RadioDrawable extends Drawable {
		private final Bitmap background;
		private final Bitmap button;
		private final int line;
		private final int mark;
		private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
		private boolean checked;
		private boolean enabled = true;

		RadioDrawable(final SkinCache.Art art) {
			this.background = art.reforged() ? null : art.bitmap(SkinArt.RADIO);
			this.button = art.reforged() ? null : art.bitmap(SkinArt.RADIO_BUTTON);
			this.line = art.line();
			this.mark = art.gold();
		}

		void set(final boolean checked, final boolean enabled) {
			this.checked = checked;
			this.enabled = enabled;
			// The disabled glue controls are drawn greyed out and darker.
			if (enabled) {
				this.paint.setColorFilter(null);
			}
			else {
				final ColorMatrix grey = new ColorMatrix();
				grey.setSaturation(0);
				grey.postConcat(new ColorMatrix(new float[] { 0.6f, 0, 0, 0, 0, 0, 0.6f, 0, 0, 0, 0, 0,
					0.6f, 0, 0, 0, 0, 0, 1, 0 }));
				this.paint.setColorFilter(new ColorMatrixColorFilter(grey));
			}
			invalidateSelf();
		}

		@Override
		public void draw(final Canvas canvas) {
			final RectF bounds = new RectF(getBounds());
			if (this.background != null) {
				canvas.drawBitmap(this.background, null, bounds, this.paint);
				if (this.checked && (this.button != null)) {
					canvas.drawBitmap(this.button, null, bounds, this.paint);
				}
				return;
			}
			final float r = bounds.width() / 2;
			this.paint.setStyle(Paint.Style.FILL);
			this.paint.setColor(Color.argb(0x99, 0, 0, 0));
			canvas.drawCircle(bounds.centerX(), bounds.centerY(), r, this.paint);
			this.paint.setStyle(Paint.Style.STROKE);
			this.paint.setStrokeWidth(Math.max(3, r / 8));
			this.paint.setColor(this.enabled ? this.line : OFF);
			canvas.drawCircle(bounds.centerX(), bounds.centerY(), r - (r / 16), this.paint);
			if (this.checked) {
				this.paint.setStyle(Paint.Style.FILL);
				this.paint.setColor(this.enabled ? this.mark : DISABLED);
				canvas.drawCircle(bounds.centerX(), bounds.centerY(), r * 0.56f, this.paint);
			}
		}

		@Override
		public void setAlpha(final int alpha) {
			this.paint.setAlpha(alpha);
		}

		@Override
		public void setColorFilter(final ColorFilter colorFilter) {
			this.paint.setColorFilter(colorFilter);
		}

		@Override
		public int getOpacity() {
			return PixelFormat.TRANSLUCENT;
		}
	}

	/** The glue slider: its framed groove and the scroll bar knob, which a finger drags anywhere along the view. */
	static final class Slider extends View {
		interface Listener {
			void changed(int value, boolean done);
		}

		private final Drawable groove;
		private final Bitmap knob;
		private final int knobColor;
		private final float grooveHeight;
		private final float knobSize;
		private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
		private Listener listener;
		private int value;
		private int stops;
		private final int touchSlop;
		private float downX;
		private float downY;
		private boolean dragging;

		Slider(final Context context, final SkinCache.Art art, final float grooveHeight, final float knobSize) {
			super(context);
			this.touchSlop = android.view.ViewConfiguration.get(context).getScaledTouchSlop();
			final Bitmap border = art.reforged() ? null : art.bitmap(SkinArt.SLIDER_BORDER);
			this.groove = new FrameDrawable(border, Math.max(3, grooveHeight * 0.3f))
					.tiled(art.reforged() ? null : art.bitmap(SkinArt.SLIDER_BACKGROUND), grooveHeight)
					.fallback(Color.rgb(0x0B, 0x0A, 0x09)).line(art.line());
			this.knob = art.bitmap(SkinArt.KNOB);
			this.knobColor = art.gold();
			this.grooveHeight = grooveHeight;
			this.knobSize = knobSize;
			setClickable(true);
		}

		void setListener(final Listener listener) {
			this.listener = listener;
		}

		void setValue(final int value) {
			this.value = Math.max(0, Math.min(100, value));
			invalidate();
		}

		/** A slider of that many places the knob stands on, one after the other; 0 leaves it free. */
		void setStops(final int stops) {
			this.stops = stops;
		}

		private float travel() {
			return getWidth() - this.knobSize;
		}

		@Override
		protected void onDraw(final Canvas canvas) {
			final float top = (getHeight() - this.grooveHeight) / 2;
			this.groove.setBounds(Math.round(this.knobSize / 4), Math.round(top),
					Math.round(getWidth() - (this.knobSize / 4)), Math.round(top + this.grooveHeight));
			this.groove.draw(canvas);
			final float left = (travel() * this.value) / 100f;
			final RectF knob = new RectF(left, (getHeight() - this.knobSize) / 2, left + this.knobSize,
					(getHeight() + this.knobSize) / 2);
			if (this.knob != null) {
				// The Reforged knob is taller than wide; it keeps its shape inside the square.
				final float aspect = this.knob.getWidth() / (float) this.knob.getHeight();
				if (aspect < 0.95f) {
					final float w = knob.height() * aspect;
					knob.inset((knob.width() - w) / 2, 0);
				}
				canvas.drawBitmap(this.knob, null, knob, this.paint);
			}
			else {
				this.paint.setStyle(Paint.Style.FILL);
				this.paint.setColor(this.knobColor);
				canvas.drawRect(knob.left + (knob.width() * 0.3f), knob.top, knob.right - (knob.width() * 0.3f),
						knob.bottom, this.paint);
			}
		}

		@Override
		public boolean onTouchEvent(final MotionEvent event) {
			if (!isEnabled()) {
				return false;
			}
			switch (event.getActionMasked()) {
			case MotionEvent.ACTION_DOWN:
				// The knob waits for the finger to go sideways or lift, so that a swipe that scrolls the page and
				// starts on a slider does not move it.
				this.downX = event.getX();
				this.downY = event.getY();
				this.dragging = false;
				return true;
			case MotionEvent.ACTION_MOVE:
				if (!this.dragging) {
					final float dx = Math.abs(event.getX() - this.downX);
					if ((dx <= this.touchSlop) || (dx <= Math.abs(event.getY() - this.downY))) {
						return true;
					}
					this.dragging = true;
					getParent().requestDisallowInterceptTouchEvent(true);
				}
				//$FALL-THROUGH$
			case MotionEvent.ACTION_UP:
				if (!this.dragging && ((Math.abs(event.getX() - this.downX) > this.touchSlop)
						|| (Math.abs(event.getY() - this.downY) > this.touchSlop))) {
					// A swipe along the page that the page did not take: not meant for the knob.
					return true;
				}
				final float at = event.getX() - (this.knobSize / 2);
				int next = Math.round(Math.max(0, Math.min(1, at / Math.max(1, travel()))) * 100);
				if (this.stops > 1) {
					next = Math.round(Math.round((next / 100f) * (this.stops - 1)) * (100f / (this.stops - 1)));
				}
				final boolean done = event.getActionMasked() == MotionEvent.ACTION_UP;
				if (done) {
					this.dragging = false;
				}
				if ((next != this.value) || done) {
					setValue(next);
					if (this.listener != null) {
						this.listener.changed(next, done);
					}
				}
				return true;
			case MotionEvent.ACTION_CANCEL:
				if (this.dragging && (this.listener != null)) {
					this.listener.changed(this.value, true);
				}
				this.dragging = false;
				return true;
			default:
				return true;
			}
		}
	}

	/** A colour code's colour, opaque and, where it would vanish on the launcher's dark pages, lightened. */
	private static int legible(final int colour) {
		int r = Color.red(colour);
		int g = Color.green(colour);
		int b = Color.blue(colour);
		if (((0.2126f * r) + (0.7152f * g) + (0.0722f * b)) < 90) {
			r += (255 - r) * 0.6f;
			g += (255 - g) * 0.6f;
			b += (255 - b) * 0.6f;
		}
		return Color.rgb(r, g, b);
	}

	/**
	 * Glue strings mark the shortcut letter with a colour code ("|CffffffffC|Rampaign"); the codes become colour spans
	 * and the rest of the text keeps the view's colour.
	 */
	static CharSequence glueText(final String value) {
		final SpannableStringBuilder text = new SpannableStringBuilder();
		for (final GlueText.Run run : GlueText.runs(value)) {
			final int start = text.length();
			text.append(run.text);
			if (run.colour != 0) {
				text.setSpan(new ForegroundColorSpan(legible(run.colour)), start, text.length(),
						Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
			}
		}
		return text;
	}
}
