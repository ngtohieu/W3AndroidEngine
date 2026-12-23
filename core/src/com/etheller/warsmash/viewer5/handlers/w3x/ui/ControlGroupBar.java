package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.input.touch.TouchHudGeometry;
import com.etheller.warsmash.input.touch.TouchHudLayout;
import com.etheller.warsmash.input.touch.TouchHudLayout.Element;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.VirtualModifiers;
import com.etheller.warsmash.input.touch.VirtualModifiers.ShiftState;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.KeptTextLayout;

/**
 * Column of square buttons on the right screen edge above the console, under the right thumb next to the
 * command card: the used control groups from the top down in key order 1..9, 0, then a plus button that fills the next
 * free group. On screens wider than 4:3 it sits in the side margin of the 4:3 interface, clear of its frames. A
 * group shows its key, the icon of its strongest unit and how many units it holds. The touch Shift button is not part
 * of the column: it sits at the left, right of the idle worker button's slot, and looks pressed while it is held.
 * With a mouse and keyboard the column is the same without the Shift button, as the keyboard has one.
 */
final class ControlGroupBar {
	/** How high the art of the console stands over a stretch of the right edge, in design units, NaN for none. */
	interface ConsoleTop {
		float over(float fromX, float toX);
	}

	static final int SLOT_COUNT = 10;
	static final int SHIFT_SLOT = SLOT_COUNT;
	static final int PLUS_SLOT = SLOT_COUNT + 1;
	private static final float ICON_INSET = 0.12f;
	// Regions of the race's upper menu button texture, as upperbuttonbar.fdf cuts them: left, right, top, bottom.
	private static final float BUTTON_RIGHT = 0.6640625f;
	private static final float[] NORMAL = { 0.0f, 0.171875f };
	private static final float[] PUSHED = { 0.25f, 0.421875f };
	private static final float[] HIGHLIGHT = { 0.75f, 0.921875f };
	private static final Color TEXT = new Color(1.0f, 1.0f, 1.0f, 1.0f);
	private static final Color TEXT_HIGHLIGHT = new Color(1.0f, 0.83f, 0.07f, 1.0f);

	private final Viewport uiViewport;
	private final BooleanSupplier packageInterface;
	private final BooleanSupplier fromBottom;
	private final DoubleSupplier topLimit;
	private final ConsoleTop consoleTop;
	private final Vector2 temp = new Vector2();
	private final float[] screen = new float[HudScreen.SIZE];
	private final float[] usualRect = new float[4];
	// Where the layout puts the group column and the Shift button now, in the units of the viewport.
	private final float[] column = new float[4];
	private final float[] shift = new float[4];
	private boolean growsUp;
	/** The height from the bottom of a column that grows upward to the top bar. */
	private float roomToTopBar;
	private float groupScale = 1;
	private float shiftScale = 1;
	// The texts of the buttons as they were last laid out: a group's size and its number, each with a shadow.
	private final KeptTextLayout[] countLayouts = layouts();
	private final KeptTextLayout[] countShadows = layouts();
	private final KeptTextLayout[] numberLayouts = layouts();
	private final KeptTextLayout[] numberShadows = layouts();
	private final KeptTextLayout shiftLayout = new KeptTextLayout();
	private final String[] numberTexts = { "0", "1", "2", "3", "4", "5", "6", "7", "8", "9" };
	private final String[] countTexts = new String[SLOT_COUNT];
	private final int[] countsShown = new int[SLOT_COUNT];

	private final Texture buttonTexture;
	private final Texture plusIcon;
	private final BitmapFont shiftFont;
	// What each row showed in the last render; empty groups have no row, so taps resolve through this.
	private final int[] rowSlots = new int[SHIFT_SLOT];
	private int rowCount;
	private float rowSize;
	private int draggedSlot = -1;
	private boolean draggedOff;

	/**
	 * @param fromBottom whether the column stands on the console and grows upward, as in the Hero Arena scheme
	 * @param topLimit the lowest y in viewport units that the column must stay under then, NaN for none
	 * @param consoleTop how high the console's art stands at the right edge, where the column starts above it
	 */
	ControlGroupBar(final Viewport uiViewport, final BooleanSupplier packageInterface,
			final BooleanSupplier fromBottom, final DoubleSupplier topLimit, final ConsoleTop consoleTop,
			final Texture buttonTexture,
			final Texture plusIcon, final BitmapFont shiftFont) {
		this.uiViewport = uiViewport;
		this.packageInterface = packageInterface;
		this.fromBottom = fromBottom;
		this.topLimit = topLimit;
		this.consoleTop = consoleTop;
		this.buttonTexture = buttonTexture;
		this.plusIcon = plusIcon;
		this.shiftFont = shiftFont;
	}

	/** Puts the column and Shift where the touch layout has them; every question below reads the result. */
	private void measure() {
		HudScreen.bounds(this.uiViewport, this.packageInterface.getAsBoolean(), this.screen);
		final TouchHudLayout layout = TouchHudLayout.effective();
		this.growsUp = this.fromBottom.getAsBoolean();
		if (this.growsUp) {
			placeFromBottom();
		}
		else {
			place(layout, Element.GROUPS, this.column);
		}
		place(layout, Element.SHIFT, this.shift);
		this.groupScale = this.growsUp ? 1 : layout.scale(Element.GROUPS);
		this.shiftScale = layout.scale(Element.SHIFT);
	}

	/** The column on the console, fixed: the Hero Arena scheme does not let the player move it. */
	private void placeFromBottom() {
		final float usualTop = TouchHudGeometry.groupColumnTop(this.screen[2]);
		float top = usualTop;
		final float limit = (float) this.topLimit.getAsDouble();
		if (!Float.isNaN(limit)) {
			final float design = TouchHudGeometry.DESIGN_HEIGHT / ((ExtendViewport) this.uiViewport).getMinWorldHeight();
			top = Math.min(top, (limit * design) - TouchHudGeometry.GROUP_GAP);
		}
		float bottom = this.screen[3] + TouchHudGeometry.GROUP_GAP;
		TouchHudGeometry.groupsFromBottom(this.screen[8], bottom, top, usualTop, this.column);
		// The column stands above what the console has under it at the right edge: the strip of console art beside the
		// 4:3 console (vines included), or the round buttons of the Hero Arena console.
		final float art = this.consoleTop.over(this.column[0], this.screen[8]);
		if (!Float.isNaN(art) && ((art + TouchHudGeometry.GROUP_GAP) > bottom)) {
			bottom = art + TouchHudGeometry.GROUP_GAP;
			// The buttons keep their size; only the column starts higher.
			this.column[1] = bottom;
			this.column[3] = Math.max(this.column[2], top - bottom);
		}
		this.roomToTopBar = GameUI.convertY(this.uiViewport, usualTop - bottom);
		this.column[0] = GameUI.convertX(this.uiViewport, this.column[0]);
		this.column[1] = GameUI.convertY(this.uiViewport, this.column[1]);
		this.column[2] = GameUI.convertX(this.uiViewport, this.column[2]);
		this.column[3] = GameUI.convertY(this.uiViewport, this.column[3]);
	}

	private void place(final TouchHudLayout layout, final Element element, final float[] out) {
		TouchHudGeometry.usual(element, this.screen[7], this.screen[8], this.screen[2], this.usualRect);
		layout.place(element, this.usualRect, this.screen[7], this.screen[8], this.screen[3], this.screen[4], out);
		out[0] = GameUI.convertX(this.uiViewport, out[0]);
		out[1] = GameUI.convertY(this.uiViewport, out[1]);
		out[2] = GameUI.convertX(this.uiViewport, out[2]);
		out[3] = GameUI.convertY(this.uiViewport, out[3]);
	}

	private float columnTop() {
		return this.column[1] + this.column[3];
	}

	/** The size of a button as the rows of the last render needed it: smaller than the column is wide when they crowd. */
	private float rowHeight() {
		return this.rowSize > 0 ? this.rowSize : rowSize(SLOT_COUNT + 1);
	}

	private float rowSize(final int rows) {
		final float size = TouchHudGeometry.groupRowSize(this.column[2], this.column[3], rowGap(), rows);
		if (!this.growsUp) {
			return size;
		}
		// Above high round buttons even the smallest usual size may not fit: the top buttons would leave the screen.
		final float fits = (this.roomToTopBar - (rowGap() * (rows - 1))) / rows;
		return Math.max(Math.min(size, this.column[2] / 3), Math.min(size, fits));
	}

	/** The gap between buttons follows the size of the column, so a resized column keeps its proportions. */
	private float rowGap() {
		return TouchHudGeometry.GROUP_GAP * this.groupScale;
	}

	private float columnRight() {
		return this.column[0] + this.column[2];
	}

	/**
	 * Where frames beside the group buttons end on the right, the gap between them included; unbounded while the
	 * column has been moved to the left half of the screen.
	 */
	float columnLeft() {
		measure();
		final float middle = GameUI.convertX(this.uiViewport, (this.screen[0] + this.screen[1]) / 2);
		if ((this.column[0] + (this.column[2] / 2)) < middle) {
			return Float.MAX_VALUE;
		}
		return this.column[0] - GameUI.convertX(this.uiViewport, TouchHudGeometry.GROUP_GAP * this.groupScale);
	}

	/** Rows count from the top, or from the bottom when the column grows upward. */
	private float rowBottom(final int row) {
		if (this.growsUp) {
			return this.column[1] + (row * (rowHeight() + rowGap()));
		}
		return columnTop() - ((row + 1) * rowHeight()) - (row * rowGap());
	}

	private float shiftHeight() {
		return this.shift[3];
	}

	private float shiftWidth() {
		return this.shift[2];
	}

	private float shiftX() {
		return this.shift[0];
	}

	private float shiftBottom() {
		return this.shift[1];
	}

	/**
	 * @return the slot under the screen point: 0 to 9 for the groups in key order 1..9, 0, {@link #SHIFT_SLOT} for
	 *         Shift, {@link #PLUS_SLOT} for the plus button, -1 for none
	 */
	int slotAt(final int screenX, final int screenY) {
		measure();
		this.temp.set(screenX, screenY);
		this.uiViewport.unproject(this.temp);
		final float size = rowHeight();
		final float right = columnRight();
		final float shiftBottom = shiftBottom();
		final float shiftX = shiftX();
		if (TouchInputRouter.shiftShown() && (this.temp.x >= shiftX) && (this.temp.x <= (shiftX + shiftWidth()))
				&& (this.temp.y >= shiftBottom)
				&& (this.temp.y <= (shiftBottom + shiftHeight()))) {
			return SHIFT_SLOT;
		}
		if ((this.temp.x > right) || (this.temp.x < (right - size))) {
			return -1;
		}
		for (int row = 0; row < this.rowCount; row++) {
			final float bottom = rowBottom(row);
			if ((this.temp.y >= bottom) && (this.temp.y <= (bottom + size))) {
				return this.rowSlots[row];
			}
		}
		return -1;
	}

	/** Whether the screen point is in the column of group buttons, between its gaps and the plus button too. */
	boolean overColumn(final int screenX, final int screenY) {
		measure();
		this.temp.set(screenX, screenY);
		this.uiViewport.unproject(this.temp);
		final float right = columnRight();
		final float used = (this.rowCount * rowHeight()) + (Math.max(0, this.rowCount - 1) * rowGap());
		return (this.temp.x <= right) && (this.temp.x >= (right - rowHeight()))
				&& (this.growsUp ? (this.temp.y >= this.column[1]) && (this.temp.y <= (this.column[1] + used))
						: (this.temp.y >= (columnTop() - used)) && (this.temp.y <= columnTop()));
	}

	/** The button a finger drags, drawn faint while the finger is off the bar and dropping would clear its group. */
	void setDragged(final int slot, final boolean off) {
		this.draggedSlot = slot;
		this.draggedOff = off;
	}

	/** Group number used by the keyboard for a slot: slots 0..8 are keys 1..9, slot 9 is key 0. */
	static int groupOfSlot(final int slot) {
		return (slot + 1) % SLOT_COUNT;
	}

	void render(final SpriteBatch batch, final BitmapFont font, final int[] groupSizes, final Texture[] groupIcons) {
		measure();
		final float fontScaleX = font.getData().scaleX;
		final float fontScaleY = font.getData().scaleY;
		font.getData().setScale(fontScaleX * this.groupScale, fontScaleY * this.groupScale);
		try {
			renderColumn(batch, font, groupSizes, groupIcons);
		}
		finally {
			font.getData().setScale(fontScaleX, fontScaleY);
		}
		renderShift(batch, font);
	}

	private void renderColumn(final SpriteBatch batch, final BitmapFont font, final int[] groupSizes,
			final Texture[] groupIcons) {
		int used = 0;
		for (int group = 0; group < SLOT_COUNT; group++) {
			if (groupSizes[group] != 0) {
				used++;
			}
		}
		this.rowSize = rowSize(Math.min(SLOT_COUNT, used + 1));
		final float size = this.rowSize;
		final float x = columnRight() - size;
		final float inset = size * ICON_INSET;
		this.rowCount = 0;
		for (int slot = 0; slot < SLOT_COUNT; slot++) {
			final int group = groupOfSlot(slot);
			if (groupSizes[group] == 0) {
				continue;
			}
			final float bottom = rowBottom(this.rowCount);
			this.rowSlots[this.rowCount++] = slot;
			if (groupIcons[group] != null) {
				final boolean fading = this.draggedOff && (slot == this.draggedSlot);
				batch.setColor(1, 1, 1, fading ? 0.35f : 1);
				batch.draw(groupIcons[group], x, bottom, size, size);
				batch.setColor(1, 1, 1, 1);
			}
			if ((this.countTexts[group] == null) || (this.countsShown[group] != groupSizes[group])) {
				this.countsShown[group] = groupSizes[group];
				this.countTexts[group] = Integer.toString(groupSizes[group]);
			}
			font.setColor(TEXT);
			final GlyphLayout count = this.countLayouts[group].of(font, this.countTexts[group]);
			drawShadowed(batch, font, this.countTexts[group], this.countLayouts[group], this.countShadows[group],
					(x + size) - inset - count.width, bottom + inset + count.height);
			drawShadowed(batch, font, this.numberTexts[group], this.numberLayouts[group],
					this.numberShadows[group], x + inset, (bottom + size) - inset);
		}
		if (this.rowCount < SLOT_COUNT) {
			final float bottom = rowBottom(this.rowCount);
			this.rowSlots[this.rowCount++] = PLUS_SLOT;
			if (this.plusIcon != null) {
				batch.draw(this.plusIcon, x, bottom, size, size);
			}
		}
		font.setColor(Color.WHITE);
	}

	private void renderShift(final SpriteBatch batch, final BitmapFont font) {
		if (!TouchInputRouter.shiftShown()) {
			font.setColor(Color.WHITE);
			return;
		}
		final boolean shiftHeld = VirtualModifiers.getShiftState() == ShiftState.HELD;
		final float shiftBottom = shiftBottom();
		final float shiftWidth = shiftWidth();
		final float shiftHeight = shiftHeight();
		final float shiftX = shiftX();
		drawRegion(batch, shiftHeld ? PUSHED : NORMAL, shiftX, shiftBottom, shiftWidth, shiftHeight);
		if (shiftHeld) {
			batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
			drawRegion(batch, HIGHLIGHT, shiftX, shiftBottom, shiftWidth, shiftHeight);
			batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
		}
		final float shiftScaleX = this.shiftFont.getData().scaleX;
		final float shiftScaleY = this.shiftFont.getData().scaleY;
		this.shiftFont.getData().setScale(shiftScaleX * this.shiftScale, shiftScaleY * this.shiftScale);
		drawCentered(batch, this.shiftFont, "Shift", shiftHeld ? TEXT_HIGHLIGHT : TEXT, shiftX, shiftBottom, shiftWidth,
				shiftHeight);
		this.shiftFont.getData().setScale(shiftScaleX, shiftScaleY);
		this.shiftFont.setColor(Color.WHITE);
		font.setColor(Color.WHITE);
	}

	private static KeptTextLayout[] layouts() {
		final KeptTextLayout[] layouts = new KeptTextLayout[SLOT_COUNT];
		for (int i = 0; i < layouts.length; i++) {
			layouts[i] = new KeptTextLayout();
		}
		return layouts;
	}

	private void drawShadowed(final SpriteBatch batch, final BitmapFont font, final String text,
			final KeptTextLayout layout, final KeptTextLayout shadow, final float x, final float y) {
		font.setColor(Color.BLACK);
		font.draw(batch, shadow.of(font, text), x + 1, y - 1);
		font.setColor(TEXT);
		font.draw(batch, layout.of(font, text), x, y);
	}

	private void drawCentered(final SpriteBatch batch, final BitmapFont font, final String text, final Color color,
			final float x, final float y, final float width, final float height) {
		font.setColor(color);
		final GlyphLayout layout = this.shiftLayout.of(font, text);
		font.draw(batch, layout, x + ((width - layout.width) / 2), y + ((height + layout.height) / 2));
	}

	private void drawRegion(final SpriteBatch batch, final float[] region, final float x, final float y,
			final float width, final float height) {
		if (this.buttonTexture != null) {
			batch.draw(this.buttonTexture, x, y, width, height, 0, region[1], BUTTON_RIGHT, region[0]);
		}
	}
}
