package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.input.touch.PointerEvent;
import com.etheller.warsmash.input.touch.TouchHudDivider;
import com.etheller.warsmash.input.touch.TouchHudEditor;
import com.etheller.warsmash.input.touch.TouchHudGeometry;
import com.etheller.warsmash.input.touch.TouchHudLayout;
import com.etheller.warsmash.input.touch.TouchHudLayout.Element;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.launcher.TouchHudLayoutStore;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.BackdropCornerFlags;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.Vector4Definition;
import com.etheller.warsmash.parsers.fdf.frames.BackdropFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;

/**
 * The editor of the touch buttons on the game's own interface: the buttons are dragged to where the player wants them
 * and resized at their corner, while the game stands still. Mirror swaps the sides, Reset puts everything back and
 * Done keeps the layout for this and the next games.
 */
final class HudLayoutEditor implements TouchInputRouter.Interceptor {
	/** A long word is written smaller, down to this part of its size. */
	private static final float SMALLEST_LABEL = 0.6f;

	interface Host {
		/** The layout in force has changed, so what is placed by it must be placed again. */
		void layoutChanged();

		/** The editor has closed; the game goes on. */
		void closed();

		/** Whether only the Hero Arena stick can be edited, as the touch scheme in force has no other editable button. */
		default boolean stickOnly() {
			return false;
		}

		/** The stick's usual rectangle: left, bottom, width and height in design units. */
		default void stickUsual(final float[] screen, final float[] out) {
		}

		/**
		 * The usual rectangle of the Hero Arena console's round buttons in design units, false when the scheme shows no
		 * such block.
		 */
		default boolean abilitiesUsual(final float[] screen, final float[] out) {
			return false;
		}

		/** Where those round buttons stop at the control groups. */
		default TouchHudDivider abilitiesDivider() {
			return null;
		}
	}

	private static final float BUTTON_WIDTH = 0.15f;
	private static final float BUTTON_HEIGHT = 0.05f;
	private static final float BUTTON_GAP = 0.012f;
	private static final int BUTTON_COUNT = 3;
	private static final float SLIDER_WIDTH = 0.3f;
	/** The height of the strip that takes a touch for the slider, a thumb's reach. */
	private static final float SLIDER_REACH = 0.05f;
	private static final int MIRROR = 0;
	private static final int RESET = 1;
	private static final int DONE = 2;
	private static final Color GOLD = new Color(1f, 0.83f, 0.07f, 1f);
	/** The dialogue box border of the Battle.net screens: eight tiles in a row, the same file in Classic and Reforged. */
	private static final String FRAME_EDGE = "ui/widgets/battlenet/bnet-dialoguebox-border.dds";
	private static final float FRAME_CORNER = 0.02f;
	/** The open hand of the Human cursor sheet, as fractions of the sheet, which is larger in Reforged. */
	private static final String GRAB_SHEET = "ui/cursor/humancursor.dds";
	private static final float GRAB_LEFT = 0.375f;
	private static final float GRAB_TOP = 0.75f;
	private static final float GRAB_WIDTH = 0.125f;
	private static final float GRAB_HEIGHT = 0.25f;

	private final GameUI rootFrame;
	private final Viewport uiViewport;
	private final Host host;
	private final BooleanSupplier packageInterface;
	private final Vector2 temp = new Vector2();
	private final GlyphLayout glyphLayout = new GlyphLayout();
	private final float[] screen = new float[HudScreen.SIZE];
	private final float[] handle = new float[2];
	private final String[] labels = new String[BUTTON_COUNT];
	private TouchHudEditor editor;
	private final int[] allButtons = { MIRROR, RESET, DONE };
	private final int[] stickButtons = { RESET, DONE };
	private int[] shown = this.allButtons;
	private final float[] stickRect = new float[4];
	private final float[] abilitiesRect = new float[4];
	private GlueTextButtonFrame[] buttons;
	private float placedWidth;
	private float placedHeight;
	private Texture white;
	private BackdropFrame sliderTrack;
	private Texture sliderThumb;
	private BackdropFrame frame;
	private Texture grab;
	private int pointer = -1;
	private int pressedButton = -1;
	private boolean sliderDragging;

	HudLayoutEditor(final GameUI rootFrame, final Viewport uiViewport, final BooleanSupplier packageInterface,
			final Host host) {
		this.packageInterface = packageInterface;
		this.rootFrame = rootFrame;
		this.uiViewport = uiViewport;
		this.host = host;
		this.labels[MIRROR] = rootFrame.smashString("SMASH_HUD_MIRROR", "Mirror");
		this.labels[RESET] = rootFrame.smashString("SMASH_HUD_RESET", "Reset");
		this.labels[DONE] = rootFrame.smashString("SMASH_HUD_DONE", "Done");
	}

	boolean isActive() {
		return this.editor != null;
	}

	void begin() {
		if (this.editor != null) {
			return;
		}
		HudScreen.bounds(this.uiViewport, this.packageInterface.getAsBoolean(), this.screen);
		this.editor = new TouchHudEditor(TouchHudLayout.installed(), this.screen[7], this.screen[8], this.screen[2],
				this.screen[3], this.screen[4]);
		final boolean stickOnly = this.host.stickOnly();
		this.shown = stickOnly ? this.stickButtons : this.allButtons;
		if (stickOnly) {
			this.host.stickUsual(this.screen, this.stickRect);
			this.editor.setUsual(Element.STICK, this.stickRect[0], this.stickRect[1], this.stickRect[2],
					this.stickRect[3]);
			if (this.host.abilitiesUsual(this.screen, this.abilitiesRect)) {
				this.editor.setUsual(Element.ABILITIES, this.abilitiesRect[0], this.abilitiesRect[1],
						this.abilitiesRect[2], this.abilitiesRect[3]);
				this.editor.setDivider(this.host.abilitiesDivider());
				this.editor.restrictTo(Element.STICK, Element.ABILITIES);
			}
			else {
				this.editor.restrictTo(Element.STICK);
			}
		}
		else {
			this.editor.restrictTo(Element.GROUPS, Element.SHIFT, Element.IDLE, Element.HEROES);
		}
		if (this.white == null) {
			final Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
			pixmap.setColor(Color.WHITE);
			pixmap.fill();
			this.white = new Texture(pixmap);
			pixmap.dispose();
		}
		if (this.frame == null) {
			final Texture edge = this.rootFrame.loadTexture(FRAME_EDGE, false);
			if (edge != null) {
				this.frame = new BackdropFrame("SmashHudEditorFrame", this.rootFrame, false, false, null,
						EnumSet.allOf(BackdropCornerFlags.class), GameUI.convertX(this.uiViewport, FRAME_CORNER), 0,
						new Vector4Definition(0, 0, 0, 0), edge, false);
			}
			this.grab = this.rootFrame.loadTexture(GRAB_SHEET, false);
		}
		if (this.sliderTrack == null) {
			// The track and the thumb of the Options menu's sliders, as the player's race skin names them.
			final Texture background = skinTexture("EscMenuSliderBackground");
			final Texture border = skinTexture("EscMenuSliderBorder");
			if ((background != null) && (border != null)) {
				this.sliderTrack = new BackdropFrame("SmashHudEditorSlider", this.rootFrame, false, true, background,
						EnumSet.allOf(BackdropCornerFlags.class), GameUI.convertX(this.uiViewport, 0.006f),
						GameUI.convertX(this.uiViewport, 0.006f),
						new Vector4Definition(GameUI.convertX(this.uiViewport, 0.0025f),
								GameUI.convertX(this.uiViewport, 0.0025f), GameUI.convertX(this.uiViewport, 0.0025f),
								GameUI.convertX(this.uiViewport, 0.0025f)),
						border, false);
			}
			this.sliderThumb = skinTexture("EscMenuSliderThumbButton");
		}
		if (this.buttons == null) {
			this.buttons = new GlueTextButtonFrame[BUTTON_COUNT];
			final SimpleFrame holder = new SimpleFrame("SmashHudEditorBar", this.rootFrame);
			for (int i = 0; i < BUTTON_COUNT; i++) {
				this.buttons[i] = MenuButtons.make(this.rootFrame, "SmashHudEditorButton" + i, this.labels[i], holder,
						BUTTON_WIDTH, BUTTON_HEIGHT, true);
			}
		}
		this.placedWidth = 0;
		this.pointer = -1;
		this.pressedButton = -1;
		TouchInputRouter.intercept(this);
	}

	/** Closes the editor and keeps the layout. */
	void end() {
		if (this.editor == null) {
			return;
		}
		final TouchHudLayout layout = this.editor.layout().copy();
		this.editor = null;
		TouchInputRouter.intercept(null);
		TouchHudLayout.install(layout);
		final TouchHudLayoutStore store = TouchHudLayoutStore.Holder.get();
		if (store != null) {
			store.save(layout);
		}
		this.host.layoutChanged();
		this.host.closed();
	}

	void dispose() {
		if (this.editor != null) {
			this.editor = null;
			TouchInputRouter.intercept(null);
		}
		if (this.white != null) {
			this.white.dispose();
			this.white = null;
		}
	}

	@Override
	public boolean pointer(final PointerEvent event) {
		if (this.editor == null) {
			return false;
		}
		switch (event.action) {
		case DOWN:
			if (this.pointer == -1) {
				this.pointer = event.pointerId;
				press(Math.round(event.x), Math.round(event.y));
			}
			break;
		case MOVE:
			if (event.pointerId == this.pointer) {
				drag(Math.round(event.x), Math.round(event.y));
			}
			break;
		case UP:
			if (event.pointerId == this.pointer) {
				this.pointer = -1;
				release(Math.round(event.x), Math.round(event.y), true);
			}
			break;
		case CANCEL:
			if (event.pointerId == this.pointer) {
				this.pointer = -1;
				release(Math.round(event.x), Math.round(event.y), false);
			}
			break;
		default:
			break;
		}
		return true;
	}

	/** A mouse press, drag or release, for a screen where the mouse is the pointer (the game sees it as libGDX input). */
	boolean mouse(final int action, final int screenX, final int screenY) {
		if (this.editor == null) {
			return false;
		}
		if (action == 0) {
			press(screenX, screenY);
		}
		else if (action == 1) {
			release(screenX, screenY, true);
		}
		else {
			drag(screenX, screenY);
		}
		return true;
	}

	private void toDesign(final int screenX, final int screenY) {
		this.temp.set(screenX, screenY);
		this.uiViewport.unproject(this.temp);
		final ExtendViewport extend = (ExtendViewport) this.uiViewport;
		this.temp.x = (this.temp.x / extend.getMinWorldWidth()) * TouchHudGeometry.DESIGN_WIDTH;
		this.temp.y = (this.temp.y / extend.getMinWorldHeight()) * TouchHudGeometry.DESIGN_HEIGHT;
	}

	private float buttonX(final int index) {
		final int count = this.shown.length;
		final float all = (count * BUTTON_WIDTH) + ((count - 1) * BUTTON_GAP);
		final float middle = (TouchHudGeometry.DESIGN_WIDTH / 2) - (all / 2);
		return middle + (index * (BUTTON_WIDTH + BUTTON_GAP));
	}

	private float buttonY() {
		// With only the stick to edit the buttons sit above the console, clear of the bar of heroes at the top.
		return this.shown == this.stickButtons ? this.screen[3] + (3 * BUTTON_GAP)
				: this.screen[2] - BUTTON_HEIGHT - BUTTON_GAP;
	}

	private int buttonAt(final float x, final float y) {
		if ((y < buttonY()) || (y > (buttonY() + BUTTON_HEIGHT))) {
			return -1;
		}
		for (int i = 0; i < this.shown.length; i++) {
			if ((x >= buttonX(i)) && (x <= (buttonX(i) + BUTTON_WIDTH))) {
				return this.shown[i];
			}
		}
		return -1;
	}

	/** Whether the spell spacing slider is shown: only with the Hero Arena console's round buttons in the editor. */
	private boolean sliderShown() {
		return this.editor.isEditable(Element.ABILITIES);
	}

	private float sliderX() {
		return (TouchHudGeometry.DESIGN_WIDTH - SLIDER_WIDTH) / 2;
	}

	private float sliderY() {
		return buttonY() + BUTTON_HEIGHT + (2 * BUTTON_GAP);
	}

	private boolean onSlider(final float x, final float y) {
		return sliderShown() && (x >= (sliderX() - (SLIDER_REACH / 2))) && (x <= (sliderX() + SLIDER_WIDTH + (SLIDER_REACH / 2)))
				&& (y >= (sliderY() - (SLIDER_REACH / 2))) && (y <= (sliderY() + (SLIDER_REACH / 2)));
	}

	private void setSlider(final float x) {
		final float share = Math.max(0, Math.min(1, (x - sliderX()) / SLIDER_WIDTH));
		final float gap = TouchHudLayout.SKILL_GAP_MIN + (share * (TouchHudLayout.SKILL_GAP_MAX - TouchHudLayout.SKILL_GAP_MIN));
		// The usual spacing is a notch the knob snaps to, so the default is easy to come back to.
		final float notch = (1 - TouchHudLayout.SKILL_GAP_MIN) / (TouchHudLayout.SKILL_GAP_MAX - TouchHudLayout.SKILL_GAP_MIN);
		this.editor.layout().setSkillGap(Math.abs(share - notch) < 0.03f ? 1f : gap);
		TouchHudLayout.install(this.editor.layout());
		this.host.layoutChanged();
	}

	private void press(final int screenX, final int screenY) {
		toDesign(screenX, screenY);
		if (onSlider(this.temp.x, this.temp.y)) {
			this.sliderDragging = true;
			setSlider(this.temp.x);
			return;
		}
		this.pressedButton = buttonAt(this.temp.x, this.temp.y);
		if ((this.pressedButton >= 0) && (this.buttons[this.pressedButton] != null)) {
			this.buttons[this.pressedButton].mouseDown(this.rootFrame, this.uiViewport);
		}
		if (this.pressedButton < 0) {
			this.editor.press(this.temp.x, this.temp.y);
		}
	}

	private void drag(final int screenX, final int screenY) {
		if (this.sliderDragging) {
			toDesign(screenX, screenY);
			setSlider(this.temp.x);
			return;
		}
		if ((this.pressedButton >= 0) || !this.editor.isDragging()) {
			return;
		}
		toDesign(screenX, screenY);
		this.editor.drag(this.temp.x, this.temp.y);
		TouchHudLayout.install(this.editor.layout());
		this.host.layoutChanged();
	}

	private void release(final int screenX, final int screenY, final boolean accepted) {
		if (this.sliderDragging) {
			this.sliderDragging = false;
			return;
		}
		final int pressed = this.pressedButton;
		this.pressedButton = -1;
		if ((pressed >= 0) && (this.buttons[pressed] != null)) {
			this.buttons[pressed].mouseUp(this.rootFrame, this.uiViewport);
		}
		this.editor.release();
		if (!accepted || (pressed < 0)) {
			return;
		}
		toDesign(screenX, screenY);
		if (buttonAt(this.temp.x, this.temp.y) != pressed) {
			return;
		}
		if (pressed == MIRROR) {
			this.editor.mirror();
		}
		else if (pressed == RESET) {
			this.editor.reset();
		}
		else {
			end();
			return;
		}
		TouchHudLayout.install(this.editor.layout());
		this.host.layoutChanged();
	}

	/** The Back key keeps the layout, as Done does. */
	boolean back() {
		if (this.editor == null) {
			return false;
		}
		end();
		return true;
	}

	void render(final SpriteBatch batch, final BitmapFont font) {
		if (this.editor == null) {
			return;
		}
		final float width = GameUI.convertX(this.uiViewport, this.screen[1] - this.screen[0]);
		final float left = GameUI.convertX(this.uiViewport, this.screen[0]);
		fill(batch, left, GameUI.convertY(this.uiViewport, this.screen[5]), width,
				GameUI.convertY(this.uiViewport, this.screen[6] - this.screen[5]), 0f, 0f, 0f, 0.45f);
		final Element selected = this.editor.selected();
		for (final Element element : Element.values()) {
			if (this.editor.isEditable(element)) {
				drawElement(batch, font, element, element == selected);
			}
		}
		placeButtons();
		if (sliderShown()) {
			drawSlider(batch, font);
		}
		for (final int id : this.shown) {
			if (this.buttons[id] != null) {
				this.buttons[id].render(batch, font, this.glyphLayout);
			}
		}
		batch.setColor(1, 1, 1, 1);
		font.setColor(Color.WHITE);
	}

	private Texture skinTexture(final String field) {
		final String path = this.rootFrame.trySkinField(field);
		return field.equals(path) ? null : this.rootFrame.loadTexture(path, false);
	}

	private void drawSlider(final SpriteBatch batch, final BitmapFont font) {
		final float x = GameUI.convertX(this.uiViewport, sliderX());
		final float y = GameUI.convertY(this.uiViewport, sliderY());
		final float w = GameUI.convertX(this.uiViewport, SLIDER_WIDTH);
		final float track = Math.max(3f, GameUI.convertY(this.uiViewport, 0.004f));
		final float share = (this.editor.layout().skillGap() - TouchHudLayout.SKILL_GAP_MIN)
				/ (TouchHudLayout.SKILL_GAP_MAX - TouchHudLayout.SKILL_GAP_MIN);
		final float notch = (1 - TouchHudLayout.SKILL_GAP_MIN) / (TouchHudLayout.SKILL_GAP_MAX - TouchHudLayout.SKILL_GAP_MIN);
		final float knob = GameUI.convertY(this.uiViewport, 0.026f);
		fill(batch, x - (knob / 2), y - (knob * 0.9f), w + knob, knob * 2.9f, 0f, 0f, 0f, 0.6f);
		if ((this.sliderTrack != null) && (this.sliderThumb != null)) {
			final float bar = GameUI.convertY(this.uiViewport, 0.012f);
			this.sliderTrack.setBounds(x, y - (bar / 2), w, bar);
			batch.setColor(1, 1, 1, 1);
			this.sliderTrack.render(batch, font, this.glyphLayout);
			batch.setColor(1, 1, 1, 1);
			fill(batch, x + (w * notch) - 1f, y - (bar * 0.9f), 2f, bar * 1.8f, 1f, 1f, 1f, 0.8f);
			batch.setColor(1, 1, 1, 1);
			batch.draw(this.sliderThumb, (x + (w * share)) - (knob / 2), y - (knob / 2), knob, knob);
		}
		else {
			fill(batch, x, y - (track / 2), w, track, 1f, 1f, 1f, 0.7f);
			fill(batch, x + (w * notch) - 1.5f, y - (knob * 0.4f), 3f, knob * 0.8f, 1f, 1f, 1f, 0.9f);
			fill(batch, x, y - (track / 2), w * share, track, GOLD.r, GOLD.g, GOLD.b, 1f);
			fill(batch, (x + (w * share)) - (knob / 2), y - (knob / 2), knob, knob, GOLD.r, GOLD.g, GOLD.b, 1f);
			outline(batch, (x + (w * share)) - (knob / 2), y - (knob / 2), knob, knob, Color.BLACK);
		}
		drawCentered(batch, font, this.rootFrame.smashString("SMASH_HUD_SKILL_GAP", "Skill spacing"), Color.WHITE, x,
				y + (knob * 0.6f), w, knob);
	}

	/** Puts the buttons at the top middle; laid out again only when the screen changes, as laying out resets their look. */
	private void placeButtons() {
		if ((this.placedWidth == this.uiViewport.getWorldWidth())
				&& (this.placedHeight == this.uiViewport.getWorldHeight())) {
			return;
		}
		this.placedWidth = this.uiViewport.getWorldWidth();
		this.placedHeight = this.uiViewport.getWorldHeight();
		for (int i = 0; i < this.shown.length; i++) {
			final GlueTextButtonFrame button = this.buttons[this.shown[i]];
			if (button == null) {
				continue;
			}
			button.clearFramePointAssignments();
			button.addSetPoint(new SetPoint(FramePoint.BOTTOMLEFT, this.rootFrame, FramePoint.BOTTOMLEFT,
					GameUI.convertX(this.uiViewport, buttonX(i)), GameUI.convertY(this.uiViewport, buttonY())));
			button.positionBounds(this.rootFrame, this.uiViewport);
		}
	}

	private void drawElement(final SpriteBatch batch, final BitmapFont font, final Element element,
			final boolean selected) {
		final float[] at = this.editor.rect(element);
		final float x = GameUI.convertX(this.uiViewport, at[0]);
		final float y = GameUI.convertY(this.uiViewport, at[1]);
		final float w = GameUI.convertX(this.uiViewport, at[2]);
		final float h = GameUI.convertY(this.uiViewport, at[3]);
		final Color color = selected ? GOLD : Color.WHITE;
		if (element != Element.STICK) {
			fill(batch, x, y, w, h, color.r, color.g, color.b, selected ? 0.22f : 0.12f);
		}
		if (this.frame != null) {
			this.frame.setBounds(x, y, w, h);
			batch.setColor(1, 1, 1, selected ? 1f : 0.7f);
			this.frame.render(batch, font, this.glyphLayout);
			batch.setColor(1, 1, 1, 1);
		}
		else {
			outline(batch, x, y, w, h, color);
		}
		switch (element) {
		case GROUPS: {
			// The column as the game draws it with every group in use: the buttons at their smallest, from the top down.
			final int rows = TouchHudGeometry.GROUP_SLOTS + 1;
			final float scale = at[3] / this.editor.usual(element)[3];
			final float gap = TouchHudGeometry.GROUP_GAP * scale;
			final float row = TouchHudGeometry.groupRowSize(at[2], at[3], gap, rows);
			for (int i = 0; i < rows; i++) {
				final float top = y + h - GameUI.convertY(this.uiViewport, i * (row + gap));
				outline(batch, x + w - GameUI.convertX(this.uiViewport, row), top - GameUI.convertY(this.uiViewport, row),
						GameUI.convertX(this.uiViewport, row), GameUI.convertY(this.uiViewport, row), color);
			}
			break;
		}
		case HEROES: {
			final float step = h / (((TouchHudGeometry.HERO_BAR_SIZE - 1) * TouchHudGeometry.HERO_BUTTON_STEP
					+ TouchHudGeometry.HERO_BUTTON_SIZE)) * TouchHudGeometry.HERO_BUTTON_STEP;
			final float button = w;
			for (int i = 0; i < TouchHudGeometry.HERO_BAR_SIZE; i++) {
				final float top = y + h - (i * step);
				outline(batch, x, top - button, w, button, color);
			}
			break;
		}
		case STICK:
			drawCentered(batch, font, this.rootFrame.smashString("SMASH_HUD_STICK", "Stick"), color, x, y, w, h);
			break;
		case ABILITIES:
			drawCentered(batch, font, this.rootFrame.smashString("SMASH_HUD_ABILITIES", "Abilities"), color, x, y, w, h);
			break;
		case SHIFT:
			drawCentered(batch, font, "Shift", color, x, y, w, h);
			break;
		default:
			drawCentered(batch, font, this.rootFrame.smashString("SMASH_HUD_IDLE", "Idle"), color, x, y, w, h);
			break;
		}
		this.editor.handle(element, this.handle);
		final float size = GameUI.convertX(this.uiViewport, TouchHudEditor.HANDLE_REACH);
		final float hx = GameUI.convertX(this.uiViewport, this.handle[0]) - (size / 2);
		final float hy = GameUI.convertY(this.uiViewport, this.handle[1]) - (size / 2);
		if (this.grab != null) {
			final int sheetWidth = this.grab.getWidth();
			final int sheetHeight = this.grab.getHeight();
			batch.draw(this.grab, hx, hy, size, size, Math.round(sheetWidth * GRAB_LEFT),
					Math.round(sheetHeight * GRAB_TOP), Math.round(sheetWidth * GRAB_WIDTH),
					Math.round(sheetHeight * GRAB_HEIGHT), false, false);
		}
		else {
			fill(batch, hx, hy, size, size, color.r, color.g, color.b, 0.9f);
			outline(batch, hx, hy, size, size, Color.BLACK);
		}
	}

	private void fill(final SpriteBatch batch, final float x, final float y, final float w, final float h,
			final float r, final float g, final float b, final float a) {
		batch.setColor(r, g, b, a);
		batch.draw(this.white, x, y, w, h);
		batch.setColor(1, 1, 1, 1);
	}

	private void outline(final SpriteBatch batch, final float x, final float y, final float w, final float h,
			final Color color) {
		final float line = Math.max(1.5f, GameUI.convertY(this.uiViewport, 0.002f));
		batch.setColor(color.r, color.g, color.b, 1);
		batch.draw(this.white, x, y, w, line);
		batch.draw(this.white, x, (y + h) - line, w, line);
		batch.draw(this.white, x, y, line, h);
		batch.draw(this.white, (x + w) - line, y, line, h);
		batch.setColor(1, 1, 1, 1);
	}

	private void drawCentered(final SpriteBatch batch, final BitmapFont font, final String text, final Color color,
			final float x, final float y, final float w, final float h) {
		font.setColor(color);
		this.glyphLayout.setText(font, text);
		final float scale = font.getScaleX();
		if (this.glyphLayout.width > w) {
			font.getData().setScale(scale * Math.max(SMALLEST_LABEL, w / this.glyphLayout.width));
			this.glyphLayout.setText(font, text);
		}
		font.draw(batch, text, x + ((w - this.glyphLayout.width) / 2), y + ((h + this.glyphLayout.height) / 2));
		font.getData().setScale(scale);
	}
}
