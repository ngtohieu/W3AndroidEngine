package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.launcher.CustomGame;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.util.War3ID;

/**
 * The heroes of both teams along the top of the screen in the Hero Arena scheme: the left team to the left of the
 * clock, the right team to the right, and the heroes each team killed under the clock. It only shows, and a finger
 * on a hero shows its tip, so it has no control of its own. A dead hero is grey with the seconds to its revival when
 * the game tells them (with a tilde when they are a guess), and an enemy not seen yet is a question mark.
 */
final class HeroArenaBar implements Disposable {
	/** What the tips say, in the language of the game's texts. */
	interface Texts {
		String backIn(String time);

		String dead();

		String unknownHero();

		String levelOf(int level);
	}

	/** The icon of a hero, its disabled form when it is dead. */
	interface Icons {
		Texture icon(War3ID type, boolean dead);
	}

	static final int SIDE_STRIDE = HeroArenaRoster.MAX_SLOTS;
	private static final float ICON = 0.036f;
	private static final float MIN_ICON = 0.022f;
	private static final float GAP = 0.003f;
	private static final float PAD = 0.003f;
	/** The gap under the top bar, whose buttons reach a little below the line that the layout names. */
	private static final float BELOW_TOP_BAR = 0.014f;
	/** The space kept between the bottom of the top bar's frames and the heroes. */
	private static final float BELOW_BAR_FRAME = 0.003f;
	private static final float CLOCK_HALF = 0.036f;
	private static final float EDGE = 0.01f;
	/** The line of the score under the clock, how far each number stays from the middle, and the room each has. */
	private static final float SCORE_HEIGHT = 0.011f;
	private static final float SCORE_GAP = 0.005f;
	private static final float SCORE_WIDTH = CLOCK_HALF - SCORE_GAP - 0.003f;
	private static final float LIFE_HEIGHT = 0.004f;
	private static final float MIN_ICON_MM = 7f;
	private static final int TIME_CACHE = 3600;
	private static final Color PANEL = new Color(0.04f, 0.07f, 0.04f, 0.62f);
	private static final Color GOLD = new Color(1.0f, 0.83f, 0.07f, 1.0f);
	private static final Color DIM = new Color(0.62f, 0.62f, 0.66f, 1f);

	private final Viewport uiViewport;
	private final BooleanSupplier packageInterface;
	private final DoubleSupplier topBarBottom;
	private final BitmapFont font;
	private final Texts texts;
	private final Texture white;
	private final GlyphLayout glyphLayout = new GlyphLayout();
	private final Vector2 temp = new Vector2();
	private final float[] screen = new float[HudScreen.SIZE];
	private final Color color = new Color();
	private final String[] timeTexts = new String[TIME_CACHE];
	private final String[] approximateTexts = new String[TIME_CACHE];
	private final String[] pointTexts = new String[HeroArenaRoster.MAX_LEVEL + 1];
	private final String[] levelTexts = new String[HeroArenaRoster.MAX_LEVEL + 1];
	private int allyScore;
	private int enemyScore;
	private String allyScoreText = "0";
	private String enemyScoreText = "0";
	// What the last measure() gave, in the units of the viewport.
	private float icon;
	private float centerX;
	private float topY;
	private float allyLeft;
	private float enemyLeft;
	private float wingHeight;
	private float scoreTop;
	private float scoreHeight;
	private int allyCount;
	private int enemyCount;

	private final Texture unseen;

	HeroArenaBar(final Viewport uiViewport, final BooleanSupplier packageInterface,
			final DoubleSupplier topBarBottom, final BitmapFont font, final Texts texts, final ArenaSkin skin) {
		this.topBarBottom = topBarBottom;
		this.unseen = skin.unseen;
		this.uiViewport = uiViewport;
		this.packageInterface = packageInterface;
		this.font = font;
		this.texts = texts;
		final Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
		pixmap.setColor(Color.WHITE);
		pixmap.fill();
		this.white = new Texture(pixmap);
		pixmap.dispose();
	}

	@Override
	public void dispose() {
		this.white.dispose();
	}

	private float wide(final float design) {
		return GameUI.convertX(this.uiViewport, design);
	}

	private float high(final float design) {
		return GameUI.convertY(this.uiViewport, design);
	}

	/** Puts the wings where the screen has room for them under the top bar, round the clock. */
	private void measure(final HeroArenaRoster roster) {
		HudScreen.bounds(this.uiViewport, this.packageInterface.getAsBoolean(), this.screen);
		this.allyCount = roster.allyCount();
		this.enemyCount = roster.enemyCount();
		final float middle = (this.screen[0] + this.screen[1]) / 2;
		this.centerX = wide(middle);
		this.topY = topEdge(high(this.screen[4]) - high(BELOW_TOP_BAR), (float) this.topBarBottom.getAsDouble(),
				high(BELOW_BAR_FRAME));
		final float room = wide(((this.screen[8] - this.screen[7]) / 2) - CLOCK_HALF - EDGE);
		final int most = Math.max(1, Math.max(this.allyCount, this.enemyCount));
		float size = wide(ICON);
		size = Math.min(size, (room / most) - wide(GAP));
		size = Math.max(size, wide(MIN_ICON));
		final float perPixel = this.uiViewport.getWorldHeight() / Math.max(1, this.uiViewport.getScreenHeight());
		final float minSize = (MIN_ICON_MM / 25.4f) * Gdx.graphics.getPpiY() * perPixel;
		this.icon = Math.max(size, Math.min(minSize, wide(ICON * 1.25f)));
		this.wingHeight = this.icon + high(LIFE_HEIGHT) + (2 * high(PAD)) + high(GAP);
		final float clockHalf = wide(CLOCK_HALF);
		this.allyLeft = this.centerX - clockHalf - wingWidth(this.allyCount);
		this.enemyLeft = this.centerX + clockHalf;
		this.scoreTop = Math.min(this.topY, high(this.screen[2] - MeleeUI.CLOCK_HEIGHT - BELOW_BAR_FRAME));
		this.scoreHeight = high(SCORE_HEIGHT) * scoreScale();
	}

	/** The score is as large as the other texts of the bar, but not smaller where many heroes have little room. */
	private float scoreScale() {
		return Math.max(1, this.icon / wide(ICON));
	}

	private float bottomEdge() {
		return Math.min(this.topY - this.wingHeight, this.scoreTop - this.scoreHeight);
	}

	/**
	 * @param usual where the wings start from the layout's own line under the top bar
	 * @param frameBottom the bottom of the top bar's frames as they are drawn, NaN when there are none
	 * @return the top of the wings: the usual line, or lower when the frames of the active interface reach below it
	 */
	static float topEdge(final float usual, final float frameBottom, final float gap) {
		return Float.isNaN(frameBottom) ? usual : Math.min(usual, frameBottom - gap);
	}

	private float wingWidth(final int count) {
		return (count * (this.icon + wide(GAP))) + (2 * wide(PAD));
	}

	private float slotX(final boolean enemy, final int index) {
		return (enemy ? this.enemyLeft : this.allyLeft) + wide(PAD) + (index * (this.icon + wide(GAP)));
	}

	private float slotY() {
		return this.topY - this.wingHeight + high(PAD) + high(LIFE_HEIGHT) + high(GAP);
	}

	/** The bottom of the bar in the viewport's units: what hangs under it at the top right goes lower. */
	float bottom(final HeroArenaRoster roster) {
		measure(roster);
		return bottomEdge();
	}

	/** The top of the wings in the viewport's units. */
	float top(final HeroArenaRoster roster) {
		measure(roster);
		return this.topY;
	}

	/** The right edge of the enemy wing in the viewport's units: the room to its right is for the board. */
	float enemyRight(final HeroArenaRoster roster) {
		measure(roster);
		return this.enemyLeft + wingWidth(this.enemyCount);
	}

	/** @return where the screen point lies: a place of the bar as side * SIDE_STRIDE + index, -1 for none */
	int slotAt(final HeroArenaRoster roster, final int screenX, final int screenY) {
		measure(roster);
		this.temp.set(screenX, screenY);
		this.uiViewport.unproject(this.temp);
		final float y = slotY();
		if ((this.temp.y < (y - high(LIFE_HEIGHT))) || (this.temp.y > (y + this.icon))) {
			return -1;
		}
		for (int side = 0; side < 2; side++) {
			final int count = side == 0 ? this.allyCount : this.enemyCount;
			for (int i = 0; i < count; i++) {
				final float x = slotX(side == 1, i);
				if ((this.temp.x >= x) && (this.temp.x <= (x + this.icon))) {
					return (side * SIDE_STRIDE) + i;
				}
			}
		}
		return -1;
	}

	/** Whether the point is on the bar's panels, which no tap there may turn into an order. */
	boolean contains(final HeroArenaRoster roster, final int screenX, final int screenY) {
		measure(roster);
		this.temp.set(screenX, screenY);
		this.uiViewport.unproject(this.temp);
		final float bottom = this.topY - this.wingHeight;
		if ((this.temp.y >= bottom) && (this.temp.y <= this.topY)) {
			if ((this.allyCount > 0) && (this.temp.x >= this.allyLeft)
					&& (this.temp.x <= (this.allyLeft + wingWidth(this.allyCount)))) {
				return true;
			}
			if ((this.enemyCount > 0) && (this.temp.x >= this.enemyLeft)
					&& (this.temp.x <= (this.enemyLeft + wingWidth(this.enemyCount)))) {
				return true;
			}
		}
		return false;
	}

	void render(final SpriteBatch batch, final HeroArenaRoster roster, final Icons icons,
			final long nowMs, final int heldSlot) {
		measure(roster);
		final float fontX = this.font.getData().scaleX;
		final float fontY = this.font.getData().scaleY;
		final float textScale = this.icon / wide(ICON);
		this.font.getData().setScale(fontX * textScale, fontY * textScale);
		try {
			renderWing(batch, roster, false, icons, nowMs);
			renderWing(batch, roster, true, icons, nowMs);
			this.font.getData().setScale(fontX * scoreScale(), fontY * scoreScale());
			renderScore(batch, roster);
			this.font.getData().setScale(fontX * textScale, fontY * textScale);
			if (heldSlot >= 0) {
				renderTip(batch, roster, heldSlot, nowMs);
			}
		}
		finally {
			this.font.getData().setScale(fontX, fontY);
			this.font.setColor(Color.WHITE);
			batch.setColor(Color.WHITE);
		}
	}

	private void renderWing(final SpriteBatch batch, final HeroArenaRoster roster, final boolean enemy,
			final Icons icons, final long nowMs) {
		final int count = enemy ? this.enemyCount : this.allyCount;
		if (count == 0) {
			return;
		}
		final float left = enemy ? this.enemyLeft : this.allyLeft;
		final float y = slotY();
		for (int i = 0; i < count; i++) {
			final HeroArenaRoster.Slot slot = enemy ? roster.enemy(i) : roster.ally(i);
			renderSlot(batch, slot, icons, slotX(enemy, i), y, nowMs);
		}
	}

	/** The heroes killed by the team on the left and by the one on the right; nothing before the first of them. */
	private void renderScore(final SpriteBatch batch, final HeroArenaRoster roster) {
		if (!roster.isArena() || ((roster.allyKills() == 0) && (roster.enemyKills() == 0))) {
			return;
		}
		if (this.allyScore != roster.allyKills()) {
			this.allyScore = roster.allyKills();
			this.allyScoreText = Integer.toString(this.allyScore);
		}
		if (this.enemyScore != roster.enemyKills()) {
			this.enemyScore = roster.enemyKills();
			this.enemyScoreText = Integer.toString(this.enemyScore);
		}
		final BitmapFont.BitmapFontData data = this.font.getData();
		this.glyphLayout.setText(this.font, this.allyScoreText);
		float allyWidth = this.glyphLayout.width;
		this.glyphLayout.setText(this.font, this.enemyScoreText);
		final float widest = Math.max(allyWidth, this.glyphLayout.width);
		final float room = wide(SCORE_WIDTH);
		if (widest > room) {
			final float fit = room / widest;
			data.setScale(data.scaleX * fit, data.scaleY * fit);
			allyWidth *= fit;
			this.glyphLayout.setText(this.font, this.enemyScoreText);
		}
		final float y = this.scoreTop - ((this.scoreHeight - this.glyphLayout.height) / 2);
		// the colours of a full and of a low life
		drawShadowed(batch, this.allyScoreText, this.centerX - wide(SCORE_GAP) - allyWidth, y,
				this.color.set(0.2f, 0.85f, 0.15f, 1f));
		drawShadowed(batch, this.enemyScoreText, this.centerX + wide(SCORE_GAP), y,
				this.color.set(0.95f, 0.2f, 0.15f, 1f));
	}

	private void renderSlot(final SpriteBatch batch, final HeroArenaRoster.Slot slot,
			final Icons icons, final float x, final float y, final long nowMs) {
		final float size = this.icon;
		final Texture iconTexture = slot.known && (slot.type != null) ? icons.icon(slot.type, slot.dead) : null;
		if (iconTexture != null) {
			batch.setColor(slot.enemy && !slot.visibleNow && !slot.dead ? DIM : Color.WHITE);
			batch.draw(iconTexture, x, y, size, size);
		}
		else if (!slot.known && (this.unseen != null)) {
			// The strike-through icon says "not seen" on its own; a question mark over it would not be readable.
			batch.setColor(Color.WHITE);
			batch.draw(this.unseen, x, y, size, size);
		}
		else {
			fill(batch, this.color.set(0.12f, 0.12f, 0.14f, 0.9f), x, y, size, size);
			if (!slot.known) {
				drawCentered(batch, "?", Color.LIGHT_GRAY, x, y, size, size);
			}
		}
		if (slot.dead) {
			fill(batch, this.color.set(0f, 0f, 0f, 0.35f), x, y, size, size);
			renderRevival(batch, slot, x, y, size, nowMs);
		}
		else if (slot.known && slot.enemy && !slot.visibleNow) {
			fill(batch, this.color.set(0f, 0f, 0f, 0.35f), x, y, size, size);
		}
		if (slot.known && !slot.dead && (!slot.enemy || slot.visibleNow)) {
			renderLife(batch, slot, x, y - high(LIFE_HEIGHT) - high(0.001f), size);
			if (slot.level > 0) {
				drawShadowed(batch, levelText(slot.level), x + (size * 0.08f), y + (size * 0.34f), Color.WHITE);
			}
			if (slot.mine && (slot.skillPoints > 0)) {
				// As on the hero button: the skill points the hero can still spend.
				drawShadowed(batch, pointsText(slot.skillPoints), x + (size * 0.52f), y + (size * 0.34f), GOLD);
			}
		}
	}

	private void renderRevival(final SpriteBatch batch, final HeroArenaRoster.Slot slot, final float x, final float y,
			final float size, final long nowMs) {
		if (slot.reviveSeconds == HeroArenaRoster.NO_TIME) {
			drawCentered(batch, "x", Color.LIGHT_GRAY, x, y, size, size);
			return;
		}
		final boolean soon = slot.reviveSeconds < 5;
		final Color tint = soon ? this.color.set(GOLD).mul(1, 1, 1, 0.65f + (0.35f * (float) Math.abs(Math.sin(nowMs / 160.0))))
				: Color.WHITE;
		drawCentered(batch, timeText(slot.reviveSeconds, slot.approximate), tint, x, y, size, size);
	}

	private void renderLife(final SpriteBatch batch, final HeroArenaRoster.Slot slot, final float x, final float y,
			final float size) {
		final float height = high(LIFE_HEIGHT);
		fill(batch, this.color.set(0f, 0f, 0f, 0.7f), x, y, size, height);
		final float life = slot.life;
		this.color.set(life > 0.5f ? 0.2f : 0.95f, life > 0.25f ? 0.85f : 0.2f, 0.15f, 1f);
		fill(batch, this.color, x, y, size * life, height);
	}

	private void renderTip(final SpriteBatch batch, final HeroArenaRoster roster, final int held, final long nowMs) {
		final boolean enemy = held >= SIDE_STRIDE;
		final int index = held % SIDE_STRIDE;
		if (index >= (enemy ? this.enemyCount : this.allyCount)) {
			return;
		}
		final HeroArenaRoster.Slot slot = enemy ? roster.enemy(index) : roster.ally(index);
		final String name = slot.known && (slot.heroName != null) ? slot.heroName : this.texts.unknownHero();
		final String line = !slot.known || (slot.playerName == null) ? name
				: name + " - " + slot.playerName + ", " + this.texts.levelOf(slot.level);
		final String second = !slot.dead ? null
				: slot.reviveSeconds == HeroArenaRoster.NO_TIME ? this.texts.dead()
						: this.texts.backIn(timeText(slot.reviveSeconds, slot.approximate));
		this.glyphLayout.setText(this.font, line == null ? "" : line);
		float width = this.glyphLayout.width;
		float height = this.glyphLayout.height;
		if (second != null) {
			this.glyphLayout.setText(this.font, second);
			width = Math.max(width, this.glyphLayout.width);
			height += this.glyphLayout.height + (this.icon * 0.25f);
		}
		final float pad = this.icon * 0.2f;
		final float boxWidth = width + (2 * pad);
		final float boxHeight = height + (2 * pad);
		float boxX = slotX(enemy, index) + (this.icon / 2) - (boxWidth / 2);
		final float limit = this.centerX + wide(this.screen[8] - this.screen[7]) / 2 - boxWidth;
		boxX = Math.max(this.centerX - (wide(this.screen[8] - this.screen[7]) / 2), Math.min(boxX, limit));
		final float boxY = bottomEdge() - boxHeight - high(0.004f);
		fill(batch, this.color.set(0.02f, 0.03f, 0.02f, 0.92f), boxX, boxY, boxWidth, boxHeight);
		outline(batch, GOLD, boxX, boxY, boxWidth, boxHeight, 1f);
		float textY = boxY + boxHeight - pad;
		this.font.setColor(Color.WHITE);
		this.font.draw(batch, line == null ? "" : line, boxX + pad, textY);
		if (second != null) {
			this.glyphLayout.setText(this.font, line == null ? "" : line);
			textY -= this.glyphLayout.height + (this.icon * 0.25f);
			this.font.setColor(GOLD);
			this.font.draw(batch, second, boxX + pad, textY);
		}
	}

	private String timeText(final int seconds, final boolean approximate) {
		final int clamped = Math.max(0, Math.min(TIME_CACHE - 1, seconds));
		final String[] cache = approximate ? this.approximateTexts : this.timeTexts;
		String text = cache[clamped];
		if (text == null) {
			final String clock = (clamped / 60) + ":" + (clamped % 60 < 10 ? "0" : "") + (clamped % 60);
			text = approximate ? "~" + clock : clock;
			cache[clamped] = text;
		}
		return text;
	}

	private String pointsText(final int points) {
		final int clamped = Math.max(0, Math.min(HeroArenaRoster.MAX_LEVEL, points));
		if (this.pointTexts[clamped] == null) {
			this.pointTexts[clamped] = "+" + clamped;
		}
		return this.pointTexts[clamped];
	}

	private String levelText(final int level) {
		final int clamped = Math.max(0, Math.min(HeroArenaRoster.MAX_LEVEL, level));
		if (this.levelTexts[clamped] == null) {
			this.levelTexts[clamped] = Integer.toString(clamped);
		}
		return this.levelTexts[clamped];
	}

	private void drawCentered(final SpriteBatch batch, final String text, final Color tint, final float x,
			final float y, final float width, final float height) {
		this.glyphLayout.setText(this.font, text);
		drawShadowed(batch, text, x + ((width - this.glyphLayout.width) / 2),
				y + ((height + this.glyphLayout.height) / 2), tint);
	}

	private void drawShadowed(final SpriteBatch batch, final String text, final float x, final float y,
			final Color tint) {
		this.font.setColor(Color.BLACK);
		this.font.draw(batch, text, x + 1, y - 1);
		this.font.draw(batch, text, x - 1, y - 1);
		this.font.draw(batch, text, x + 1, y + 1);
		this.font.draw(batch, text, x - 1, y + 1);
		this.font.setColor(tint);
		this.font.draw(batch, text, x, y);
	}

	private void fill(final SpriteBatch batch, final Color tint, final float x, final float y, final float width,
			final float height) {
		batch.setColor(tint);
		batch.draw(this.white, x, y, width, height);
		batch.setColor(Color.WHITE);
	}

	private void outline(final SpriteBatch batch, final Color tint, final float x, final float y, final float width,
			final float height, final float edge) {
		batch.setColor(tint);
		batch.draw(this.white, x, y, width, edge);
		batch.draw(this.white, x, (y + height) - edge, width, edge);
		batch.draw(this.white, x, y, edge, height);
		batch.draw(this.white, (x + width) - edge, y, edge, height);
		batch.setColor(Color.WHITE);
	}
}
