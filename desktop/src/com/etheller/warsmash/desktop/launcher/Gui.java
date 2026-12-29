package com.etheller.warsmash.desktop.launcher;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.IntConsumer;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.Align;
import com.etheller.warsmash.launcher.FittedLine;
import com.etheller.warsmash.launcher.GlueText;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.QuestionLayout;
import com.etheller.warsmash.launcher.SkinArt;
import com.etheller.warsmash.launcher.TabGlow;
import com.etheller.warsmash.launcher.SmallCaps;

/**
 * An immediate mode toolkit drawing the launcher's widgets with the skin's art in board coordinates (design pixels,
 * y down). Widgets are drawn and asked for their input in one call each frame.
 */
final class Gui implements QuestionLayout.Measure {
	static final int TONE_NORMAL = 0;
	static final int TONE_DOWN = 1;
	static final int TONE_CONFIRM = 2;
	static final int TONE_DANGER = 3;
	static final int TONE_OFF = 4;
	/** A tab that is the page shown: lit (classic) or bright (Reforged). */
	static final int TONE_CHOSEN = 5;
	/** A tab that is not the page shown: Reforged's dark button, the classic one as it is. */
	static final int TONE_TAB = 6;

	static final int HOVER = 1;
	static final int HELD = 2;
	static final int CLICK = 4;
	static final int RIGHT = 8;
	static final int DOUBLE = 16;

	private static final float TOOLTIP_SECONDS = 0.5f;

	final SpriteBatch batch = new SpriteBatch();
	private final Texture white;
	private final TextureRegion whiteRegion;
	private Texture glow;
	private LauncherArt.Frame holder;
	private Texture holderTexture;
	private final GlyphLayout layout = new GlyphLayout();
	private final Matrix4 projection = new Matrix4();
	private final Color color = new Color();
	/** Whether text is drawn in the bold face; see {@link #bold}. */
	private boolean bold;
	private final float[] vertices = new float[20];

	LauncherArt art;
	LauncherBoard b;
	SkinArt.Palette palette;
	int screenW;
	int screenH;

	float mouseX = -1;
	float mouseY = -1;
	boolean justPressed;
	boolean justReleased;
	boolean rightReleased;
	boolean mouseDown;
	int wheel;
	private Object pressedId;
	private Object hoverId;
	private Object lastHoverId;
	private float hoverTime;
	private long lastClickTime;
	private Object lastClickId;

	/** Widgets drawn on a lower layer than the top one take no input (a dialog or an open menu covers them). */
	int layer;
	int topLayer;
	private final Deque<float[]> clips = new ArrayDeque<>();
	private String tooltip;

	/** The menu that is open: its items and where its button is. */
	private Object menuId;
	private String[] menuItems;
	private int[] menuColours;
	private int menuSelected;
	private float[] menuAt;
	private float menuText;
	private IntConsumer menuChosen;
	private int menuScroll;
	/** The open menu was opened by the input of this frame. */
	private boolean menuOpenedNow;

	/** The text field that takes the keys. */
	Object focus;
	final StringBuilder typed = new StringBuilder();
	final List<Integer> keys = new ArrayList<>();
	private final Map<Object, Float> scrolls = new HashMap<>();
	private Object dragged;
	/** Where the caret of each text field is, and the field whose whole text is selected. */
	private final Map<Object, Integer> carets = new HashMap<>();
	private Object selectedAll;

	/** Text field edits in {@link #typed}, besides the characters typed: control characters as on a terminal. */
	static final char EDIT_BACKSPACE = '\b';
	static final char EDIT_DELETE = 127;
	static final char EDIT_SELECT_ALL = 1;
	static final char EDIT_COPY = 3;
	static final char EDIT_CUT = 24;
	static final char EDIT_LEFT = 17;
	static final char EDIT_RIGHT = 18;
	static final char EDIT_HOME = 19;
	static final char EDIT_END = 20;

	/** The widget the keyboard is on (Tab and the arrows move it, Enter and Space press it). */
	private Object keyFocus;
	private boolean keyFocusShown;
	private boolean keyPress;
	private int navigation;
	private boolean navigationBack;
	private final List<float[]> focusPlaces = new ArrayList<>();
	private final List<Object> focusIds = new ArrayList<>();
	private float[] focusRing;
	/** The text field the keyboard is on, as the last frame showed it. */
	private Object fieldUnderKeys;
	private int menuCursor = -1;
	private Object keyStepped;
	private final Deque<Object> listIds = new ArrayDeque<>();
	private Object listId;
	private boolean menuContext;
	private boolean[] menuEnabled;

	Gui() {
		final Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
		pixmap.setColor(Color.WHITE);
		pixmap.fill();
		this.white = new Texture(pixmap);
		pixmap.dispose();
		this.whiteRegion = new TextureRegion(this.white);
	}

	void begin(final LauncherArt art, final LauncherBoard board, final int screenW, final int screenH) {
		this.art = art;
		this.b = board;
		this.palette = SkinArt.Palette.of(art != null && art.reforged, art != null && art.forsaken);
		this.screenW = screenW;
		this.screenH = screenH;
		this.projection.setToOrtho(0, board.width, board.height, 0, -1, 1);
		this.batch.setProjectionMatrix(this.projection);
		this.batch.enableBlending();
		this.batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
		this.batch.begin();
		this.layer = 0;
		this.hoverId = null;
		this.tooltip = null;
		this.topLayer = this.menuId != null ? 99 : this.topLayer;
		this.focusPlaces.clear();
		this.focusIds.clear();
		this.focusRing = null;
		this.fieldUnderKeys = null;
	}

	void end() {
		end(() -> {
		});
	}

	/** @param cover draws what lies over everything, also over the open menu and the tooltip */
	void end(final Runnable cover) {
		if (this.focusRing != null) {
			drawFocusRing(this.focusRing);
		}
		drawMenu();
		this.menuOpenedNow = false;
		moveKeyFocus();
		if ((this.hoverId != null) && Objects.equals(this.hoverId, this.lastHoverId)) {
			this.hoverTime += Gdx.graphics.getDeltaTime();
		}
		else {
			this.hoverTime = 0;
		}
		this.lastHoverId = this.hoverId;
		if ((this.tooltip != null) && (this.hoverTime >= TOOLTIP_SECONDS)) {
			drawTooltip(this.tooltip);
		}
		cover.run();
		this.batch.end();
		if (this.justReleased && (this.dragged != null)) {
			this.dragged = null;
		}
		if (this.justReleased) {
			this.pressedId = null;
		}
		this.justPressed = false;
		this.justReleased = false;
		this.rightReleased = false;
		this.wheel = 0;
		this.typed.setLength(0);
		this.keys.clear();
		this.keyPress = false;
		this.navigation = 0;
		this.keyStepped = null;
	}

	// ---------------------------------------------------------------- keyboard focus

	/** Tab (back with Shift) or an arrow: the keyboard moves to the next widget, shown with a ring. */
	void navigate(final int keycode, final boolean back) {
		if ((this.menuId != null) && ((keycode == Input.Keys.UP) || (keycode == Input.Keys.DOWN))) {
			moveMenuCursor(keycode == Input.Keys.UP ? -1 : 1);
			return;
		}
		this.navigation = keycode;
		this.navigationBack = back;
	}

	/**
	 * The keyboard is on a widget that is shown, so Enter and Space press it rather than the page's main action. A widget
	 * under a dialog is not: the keys are the dialog's.
	 */
	boolean keyFocusShown() {
		return (this.keyFocusShown && this.focusIds.contains(this.keyFocus)) || (this.menuId != null);
	}

	/** The text field the keyboard is on takes the letters from now on; false when it is on no field. */
	boolean typeWhereKeysAre() {
		if ((this.fieldUnderKeys == null) || (this.menuId != null)) {
			return false;
		}
		this.focus = this.fieldUnderKeys;
		this.selectedAll = null;
		return true;
	}

	/** Enter or Space on the widget the keyboard is on, or on the open menu's item. */
	void keyPress() {
		this.keyPress = true;
	}

	/** The mouse moved: the ring goes until the keyboard is used again. */
	void hideKeyFocus() {
		this.keyFocusShown = false;
	}

	/** An arrow the focused widget uses itself, as a slider does; it does not move the keyboard. */
	int takeArrow(final Object id) {
		if ((this.navigation == 0) || !this.keyFocusShown || !Objects.equals(this.keyFocus, id)) {
			return 0;
		}
		if (this.navigation == Input.Keys.LEFT) {
			this.navigation = 0;
			return -1;
		}
		if (this.navigation == Input.Keys.RIGHT) {
			this.navigation = 0;
			return 1;
		}
		return 0;
	}

	/** The keyboard is on this widget, with its ring shown. */
	boolean keyOn(final Object id) {
		return this.keyFocusShown && Objects.equals(this.keyFocus, id);
	}

	private void moveKeyFocus() {
		final int key = this.navigation;
		if ((key == 0) || (this.menuId != null)) {
			return;
		}
		final List<Object> ids = this.focusIds;
		if (ids.isEmpty()) {
			return;
		}
		final int at = ids.indexOf(this.keyFocus);
		if (!this.keyFocusShown || (at < 0)) {
			if (at < 0) {
				this.keyFocus = ids.get(this.navigationBack ? ids.size() - 1 : 0);
			}
		}
		else if (key == Input.Keys.TAB) {
			this.keyFocus = ids.get(Math.floorMod(at + (this.navigationBack ? -1 : 1), ids.size()));
		}
		else {
			final float[] from = this.focusPlaces.get(at);
			final float fx = from[0] + (from[2] / 2);
			final float fy = from[1] + (from[3] / 2);
			float best = Float.MAX_VALUE;
			Object found = null;
			for (int i = 0; i < ids.size(); i++) {
				if (i == at) {
					continue;
				}
				final float[] to = this.focusPlaces.get(i);
				final float dx = (to[0] + (to[2] / 2)) - fx;
				final float dy = (to[1] + (to[3] / 2)) - fy;
				final float along;
				final float across;
				switch (key) {
				case Input.Keys.UP:
					along = -dy;
					across = dx;
					break;
				case Input.Keys.DOWN:
					along = dy;
					across = dx;
					break;
				case Input.Keys.LEFT:
					along = -dx;
					across = dy;
					break;
				default:
					along = dx;
					across = dy;
					break;
				}
				if (along <= 1) {
					continue;
				}
				final float score = along + (2.5f * Math.abs(across));
				if (score < best) {
					best = score;
					found = ids.get(i);
				}
			}
			if (found != null) {
				this.keyFocus = found;
			}
		}
		this.keyFocusShown = true;
	}

	private void drawFocusRing(final float[] place) {
		final float line = Math.max(3, 4 / Math.max(0.1f, this.b.scale));
		outline(place[0] - line, place[1] - line, place[2] + (2 * line), place[3] + (2 * line), line,
				this.palette.gold | 0xFF000000);
	}

	void dispose() {
		this.batch.dispose();
		this.white.dispose();
		if (this.disc != null) {
			this.disc.dispose();
			this.ring.dispose();
		}
		if (this.glow != null) {
			this.glow.dispose();
		}
	}

	// ---------------------------------------------------------------- input

	void mouseMoved(final int screenX, final int screenY) {
		this.mouseX = screenX / this.b.scale;
		this.mouseY = screenY / this.b.scale;
	}

	void mousePressed(final int screenX, final int screenY, final int button) {
		mouseMoved(screenX, screenY);
		if (button == Input.Buttons.LEFT) {
			this.justPressed = true;
			this.mouseDown = true;
		}
	}

	void mouseReleased(final int screenX, final int screenY, final int button) {
		mouseMoved(screenX, screenY);
		if (button == Input.Buttons.LEFT) {
			this.justReleased = true;
			this.mouseDown = false;
		}
		else if (button == Input.Buttons.RIGHT) {
			this.rightReleased = true;
		}
	}

	/** Widget input: HOVER, HELD, CLICK, RIGHT and DOUBLE as flags. */
	int hit(final Object id, final float x, final float y, final float w, final float h) {
		if (this.layer < this.topLayer) {
			return 0;
		}
		final boolean keyed = focusable(id, x, y, w, h);
		if (keyed && this.keyPress && (this.menuId == null)) {
			this.keyPress = false;
			return HOVER | CLICK;
		}
		if (!inside(this.mouseX, this.mouseY, x, y, w, h) || !inClip()) {
			return keyed ? HOVER : 0;
		}
		this.hoverId = id;
		int state = HOVER;
		if (this.justPressed) {
			this.pressedId = id;
		}
		if (this.mouseDown && Objects.equals(this.pressedId, id)) {
			state |= HELD;
		}
		if (this.justReleased && Objects.equals(this.pressedId, id)) {
			state |= CLICK;
			final long now = System.currentTimeMillis();
			if (Objects.equals(this.lastClickId, id) && ((now - this.lastClickTime) < 400)) {
				state |= DOUBLE;
				this.lastClickId = null;
			}
			else {
				this.lastClickId = id;
				this.lastClickTime = now;
			}
		}
		if (this.rightReleased) {
			state |= RIGHT;
		}
		return state;
	}

	/**
	 * Notes a widget the keyboard can reach, in drawing order; true when the keyboard is on it. A row scrolled out of
	 * its list is reachable too, and the list scrolls to it when the keyboard gets there.
	 */
	private boolean focusable(final Object id, final float x, final float y, final float w, final float h) {
		final float[] clip = this.clips.peek();
		this.focusIds.add(id);
		this.focusPlaces.add(new float[] { x, y, w, h });
		if (!this.keyFocusShown || !Objects.equals(id, this.keyFocus)) {
			return false;
		}
		if ((clip != null) && (this.listId != null) && ((y < clip[1]) || ((y + h) > (clip[1] + clip[3])))) {
			// The row is out of its list's view: scroll so that it shows from the next frame.
			final float offset = this.scrolls.getOrDefault(this.listId, 0f);
			final float rowTop = (y - clip[1]) + offset;
			this.scrolls.put(this.listId, y < clip[1] ? rowTop : (rowTop + h) - clip[3]);
		}
		this.focusRing = new float[] { x, y, w, h };
		return true;
	}

	/**
	 * Whether a row of the open list is to be drawn: a list of thousands of rows draws and names only those in view.
	 * While {@link #keysUsed} the others tell the keyboard of their place with {@link #outOfView}.
	 */
	boolean inView(final float y, final float h) {
		if (this.keyPress) {
			return true;
		}
		final float[] clip = this.clips.peek();
		return ((y + h) > clip[1]) && (y < (clip[1] + clip[3]));
	}

	/** The keyboard is on a widget or moves to one, so that it has to know the rows out of view too. */
	boolean keysUsed() {
		return this.keyFocusShown || (this.navigation != 0);
	}

	/** A row of a list that is not drawn, which the keyboard can reach all the same. */
	void outOfView(final Object id, final float x, final float y, final float w, final float h) {
		if (this.layer >= this.topLayer) {
			focusable(id, x, y, w, h);
		}
	}

	/** The mouse is over this place and the place takes input. */
	boolean over(final float x, final float y, final float w, final float h) {
		return (this.layer >= this.topLayer) && inside(this.mouseX, this.mouseY, x, y, w, h) && inClip();
	}

	private static boolean inside(final float px, final float py, final float x, final float y, final float w,
			final float h) {
		return (px >= x) && (py >= y) && (px < (x + w)) && (py < (y + h));
	}

	private boolean inClip() {
		final float[] clip = this.clips.peek();
		return (clip == null) || inside(this.mouseX, this.mouseY, clip[0], clip[1], clip[2], clip[3]);
	}

	/**
	 * The tooltip of the place the mouse is over. A place without a control has no hover of its own, so the tip names
	 * it, which is also what restarts the wait when the mouse moves to another such place.
	 */
	void tip(final String text) {
		this.tooltip = text;
		if ((text != null) && (this.hoverId == null)) {
			this.hoverId = text;
		}
	}

	// ---------------------------------------------------------------- clipping

	void pushClip(final float x, final float y, final float w, final float h) {
		final float[] outer = this.clips.peek();
		float x0 = x;
		float y0 = y;
		float x1 = x + w;
		float y1 = y + h;
		if (outer != null) {
			x0 = Math.max(x0, outer[0]);
			y0 = Math.max(y0, outer[1]);
			x1 = Math.min(x1, outer[0] + outer[2]);
			y1 = Math.min(y1, outer[1] + outer[3]);
		}
		final float[] clip = { x0, y0, Math.max(0, x1 - x0), Math.max(0, y1 - y0) };
		this.clips.push(clip);
		scissor(clip);
	}

	void popClip() {
		this.clips.pop();
		final float[] clip = this.clips.peek();
		if (clip == null) {
			this.batch.flush();
			Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST);
		}
		else {
			scissor(clip);
		}
	}

	private void scissor(final float[] clip) {
		this.batch.flush();
		final float s = this.b.scale;
		Gdx.gl.glEnable(GL20.GL_SCISSOR_TEST);
		final int x = Math.round(clip[0] * s);
		final int top = Math.round(clip[1] * s);
		final int w = Math.round(clip[2] * s);
		final int h = Math.round(clip[3] * s);
		Gdx.gl.glScissor(x, this.screenH - top - h, Math.max(0, w), Math.max(0, h));
	}

	// ---------------------------------------------------------------- drawing

	void fill(final float x, final float y, final float w, final float h, final int argb) {
		setColor(argb, 1);
		this.batch.draw(this.whiteRegion, x, y, w, h);
		this.batch.setColor(Color.WHITE);
	}

	/** A folder of a map list, drawn from boxes: closed, or open with its front flap tilted. */
	void folderMark(final float x, final float y, final float size, final boolean open) {
		fill(x, y + (size * 0.2f), size * 0.38f, size * 0.13f, 0xFFB8860B);
		fill(x, y + (size * 0.32f), size, size * 0.56f, 0xFFB8860B);
		if (!open) {
			fill(x, y + (size * 0.4f), size, size * 0.48f, 0xFFF2C94C);
			return;
		}
		final int strips = 6;
		final float top = size * 0.46f;
		final float step = (size * 0.88f - top) / strips;
		for (int i = 0; i < strips; i++) {
			final float shift = size * 0.16f * (1 - ((i + 0.5f) / strips));
			fill(x + shift, y + top + (i * step), size * 0.84f, step + 0.5f, 0xFFF2C94C);
		}
	}

	/** A gradient from one colour to another, down or to the right. */
	void gradient(final float x, final float y, final float w, final float h, final int from, final int to,
			final boolean down) {
		final float c0 = packed(from);
		final float c1 = packed(to);
		final float[] v = this.vertices;
		final float u0 = this.whiteRegion.getU();
		final float v0 = this.whiteRegion.getV();
		put(v, 0, x, y, down ? c0 : c0, u0, v0);
		put(v, 5, x, y + h, down ? c1 : c0, u0, v0);
		put(v, 10, x + w, y + h, down ? c1 : c1, u0, v0);
		put(v, 15, x + w, y, down ? c0 : c1, u0, v0);
		this.batch.draw(this.white, v, 0, 20);
	}

	private static void put(final float[] v, final int at, final float x, final float y, final float colour,
			final float u, final float vv) {
		v[at] = x;
		v[at + 1] = y;
		v[at + 2] = colour;
		v[at + 3] = u;
		v[at + 4] = vv;
	}

	/** A colour without its hue, darkened and half seen, for what cannot be chosen yet. */
	static int muted(final int argb) {
		final int grey = Math.round(((((argb >> 16) & 0xFF) * 0.299f) + (((argb >> 8) & 0xFF) * 0.587f)
				+ ((argb & 0xFF) * 0.114f)) * 0.8f);
		return ((((argb >>> 24) & 0xFF) / 2) << 24) | (grey << 16) | (grey << 8) | grey;
	}

	private float packed(final int argb) {
		this.color.set(((argb >> 16) & 0xFF) / 255f, ((argb >> 8) & 0xFF) / 255f, (argb & 0xFF) / 255f,
				((argb >>> 24) & 0xFF) / 255f);
		return this.color.toFloatBits();
	}

	private void setColor(final int argb, final float alpha) {
		this.batch.setColor(((argb >> 16) & 0xFF) / 255f, ((argb >> 8) & 0xFF) / 255f, (argb & 0xFF) / 255f,
				(((argb >>> 24) & 0xFF) / 255f) * alpha);
	}

	void image(final TextureRegion region, final float x, final float y, final float w, final float h) {
		image(region, x, y, w, h, 1);
	}

	void image(final TextureRegion region, final float x, final float y, final float w, final float h,
			final float alpha) {
		if (region == null) {
			return;
		}
		this.batch.setColor(1, 1, 1, alpha);
		this.batch.draw(region, x, y, w, h);
		this.batch.setColor(Color.WHITE);
	}

	void image(final String name, final float x, final float y, final float w, final float h) {
		image(this.art.image(name), x, y, w, h, 1);
	}

	/**
	 * A picture of a frame drawn only outside its opening, which is given as fractions of the picture (left, top, right,
	 * bottom): four bands round it, so that the frame's soft inner shadow never lies on what is framed.
	 */
	void imageOutside(final TextureRegion region, final float x, final float y, final float w, final float h,
			final float openLeft, final float openTop, final float openRight, final float openBottom) {
		if (region == null) {
			return;
		}
		band(region, x, y, w, h, 0, 0, 1, openTop);
		band(region, x, y, w, h, 0, openBottom, 1, 1);
		band(region, x, y, w, h, 0, openTop, openLeft, openBottom);
		band(region, x, y, w, h, openRight, openTop, 1, openBottom);
	}

	/** The part of a picture between two fractions of it, drawn in the same part of the place. */
	private void band(final TextureRegion region, final float x, final float y, final float w, final float h,
			final float fx0, final float fy0, final float fx1, final float fy1) {
		if ((fx1 <= fx0) || (fy1 <= fy0)) {
			return;
		}
		// The launcher's regions are flipped: the top of the picture is V2.
		final float u0 = region.getU() + ((region.getU2() - region.getU()) * fx0);
		final float u1 = region.getU() + ((region.getU2() - region.getU()) * fx1);
		final float v0 = region.getV2() + ((region.getV() - region.getV2()) * fy0);
		final float v1 = region.getV2() + ((region.getV() - region.getV2()) * fy1);
		this.batch.draw(region.getTexture(), x + (w * fx0), y + (h * fy0), w * (fx1 - fx0), h * (fy1 - fy0), u0, v0, u1,
				v1);
	}

	void image(final String name, final float x, final float y, final float w, final float h, final float alpha) {
		image(this.art.image(name), x, y, w, h, alpha);
	}

	/** A picture filling the place, cropped around a horizontal focus (0 left, 1 right). */
	void cover(final TextureRegion region, final float x, final float y, final float w, final float h,
			final float focus) {
		if (region == null) {
			return;
		}
		final float imageW = region.getRegionWidth();
		final float imageH = region.getRegionHeight();
		final float scale = Math.max(w / imageW, h / imageH);
		final float shownW = w / scale;
		final float shownH = h / scale;
		final float left = (imageW - shownW) * focus;
		final float top = (imageH - shownH) / 2;
		// The launcher's regions are flipped, so their own x and y are of the far corner.
		final float originX = Math.min(region.getU(), region.getU2()) * region.getTexture().getWidth();
		final float originY = Math.min(region.getV(), region.getV2()) * region.getTexture().getHeight();
		final TextureRegion part = new TextureRegion(region.getTexture(), Math.round(originX + left),
				Math.round(originY + top), Math.round(shownW), Math.round(shownH));
		part.flip(false, true);
		this.batch.draw(part, x, y, w, h);
	}

	/** A picture drawn through a colour, which darkens it or tints it. */
	void tinted(final TextureRegion region, final float x, final float y, final float w, final float h,
			final float red, final float green, final float blue, final float alpha) {
		if (region == null) {
			return;
		}
		this.batch.setColor(Math.min(1, red), Math.min(1, green), Math.min(1, blue), alpha);
		this.batch.draw(region, x, y, w, h);
		this.batch.setColor(Color.WHITE);
	}

	/** A part of a picture, in the picture's own pixels, drawn into a place. */
	void part(final TextureRegion region, final float sx, final float sy, final float sw, final float sh,
			final float x, final float y, final float w, final float h, final float alpha) {
		if ((region == null) || (sw < 1) || (sh < 1)) {
			return;
		}
		// The launcher's regions are flipped, so their own x and y are of the far corner.
		final float originX = Math.min(region.getU(), region.getU2()) * region.getTexture().getWidth();
		final float originY = Math.min(region.getV(), region.getV2()) * region.getTexture().getHeight();
		final TextureRegion piece = new TextureRegion(region.getTexture(), Math.round(originX + sx),
				Math.round(originY + sy), Math.round(sw), Math.round(sh));
		piece.flip(false, true);
		this.batch.setColor(1, 1, 1, alpha);
		this.batch.draw(piece, x, y, w, h);
		this.batch.setColor(Color.WHITE);
	}

	/** A part of a picture drawn turned a quarter, so that a strip of a frame runs down a side. */
	void partTurned(final TextureRegion region, final float sx, final float sy, final float sw, final float sh,
			final float x, final float y, final float length, final float thickness, final float alpha) {
		if ((region == null) || (sw < 1) || (sh < 1)) {
			return;
		}
		final float originX = Math.min(region.getU(), region.getU2()) * region.getTexture().getWidth();
		final float originY = Math.min(region.getV(), region.getV2()) * region.getTexture().getHeight();
		final TextureRegion piece = new TextureRegion(region.getTexture(), Math.round(originX + sx),
				Math.round(originY + sy), Math.round(sw), Math.round(sh));
		piece.flip(false, true);
		this.batch.setColor(1, 1, 1, alpha);
		// The strip is laid along the top, then turned about the place's corner so that it runs down.
		this.batch.draw(piece, x + thickness, y, 0, 0, length, thickness, 1, 1, 90);
		this.batch.setColor(Color.WHITE);
	}

	/** A straight line of a thickness. */
	void line(final float x1, final float y1, final float x2, final float y2, final float thickness, final int argb) {
		final float dx = x2 - x1;
		final float dy = y2 - y1;
		final float length = (float) Math.sqrt((dx * dx) + (dy * dy));
		setColor(argb, 1);
		this.batch.draw(this.whiteRegion, x1, y1 - (thickness / 2), 0, thickness / 2, length, thickness, 1, 1,
				(float) Math.toDegrees(Math.atan2(dy, dx)));
		this.batch.setColor(Color.WHITE);
	}

	/** How tall wrapped text is, as {@link #lines} sets it. */
	float linesHeight(final String value, final float w, final float size) {
		if ((value == null) || value.isEmpty()) {
			return 0;
		}
		final String plain = GlueText.plain(value);
		final BitmapFont font = sized(size, plain);
		this.layout.setText(font, plain, Color.WHITE, w, Align.left, true);
		return this.layout.height;
	}

	/** A picture as large as fits, centred. */
	void contain(final TextureRegion region, final float x, final float y, final float w, final float h,
			final float alpha) {
		if (region == null) {
			return;
		}
		final float scale = Math.min(w / region.getRegionWidth(), h / region.getRegionHeight());
		final float shownW = region.getRegionWidth() * scale;
		final float shownH = region.getRegionHeight() * scale;
		image(region, x + ((w - shownW) / 2), y + ((h - shownH) / 2), shownW, shownH, alpha);
	}

	/** A picture repeated in tiles of a size. */
	void tiled(final TextureRegion region, final float x, final float y, final float w, final float h,
			final float tileW, final float tileH) {
		if (region == null) {
			return;
		}
		final Texture texture = region.getTexture();
		texture.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat);
		this.batch.draw(texture, x, y, w, h, 0, 0, w / tileW, h / tileH);
	}

	private final TextureRegion cutPart = new TextureRegion();

	/** A frame of nine parts with corners of a size; the middle is stretched unless the frame has none. */
	void nine(final LauncherArt.Frame frame, final float x, final float y, final float w, final float h,
			final float border) {
		nine(frame, x, y, w, h, border, 1);
	}

	void nine(final LauncherArt.Frame frame, final float x, final float y, final float w, final float h,
			final float border, final float alpha) {
		if (frame == null) {
			return;
		}
		final float e = Math.min(border, Math.min(w, h) / 2);
		final float[] xs = { x, x + e, (x + w) - e, x + w };
		final float[] ys = { y, y + e, (y + h) - e, y + h };
		this.batch.setColor(1, 1, 1, alpha);
		for (int row = 0; row < 3; row++) {
			for (int column = 0; column < 3; column++) {
				if ((row == 1) && (column == 1) && !frame.centre) {
					continue;
				}
				final float partW = xs[column + 1] - xs[column];
				final float partH = ys[row + 1] - ys[row];
				final TextureRegion part = (column == 1) && SkinArt.middleCut(w, e)
						? lastColumn(frame.parts[row * 3])
						: frame.parts[(row * 3) + column];
				this.batch.draw(part, xs[column], ys[row], partW, partH);
			}
		}
		this.batch.setColor(Color.WHITE);
	}

	/** The column of texels at a part's right side, sampled at its middle so that no other column bleeds in. */
	private TextureRegion lastColumn(final TextureRegion part) {
		final float u = part.getU2() - (0.5f / part.getTexture().getWidth());
		this.cutPart.setTexture(part.getTexture());
		this.cutPart.setRegion(u, part.getV(), u, part.getV2());
		return this.cutPart;
	}

	/** A plain frame line when the skin lacks its frame art. */
	void outline(final float x, final float y, final float w, final float h, final float line, final int argb) {
		fill(x, y, w, line, argb);
		fill(x, (y + h) - line, w, line, argb);
		fill(x, y, line, h, argb);
		fill((x + w) - line, y, line, h, argb);
	}

	/** Additive drawing, for highlights. */
	void additive(final boolean on) {
		this.batch.setBlendFunction(GL20.GL_SRC_ALPHA, on ? GL20.GL_ONE : GL20.GL_ONE_MINUS_SRC_ALPHA);
	}

	// ---------------------------------------------------------------- text

	/**
	 * Sets the face the text is drawn in from here on: MasterFontBold of the Reforged interface for headings and
	 * names, else the skin's text font.
	 */
	void bold(final boolean on) {
		this.bold = on;
	}

	private BitmapFont sized(final float size) {
		return sized(size, null);
	}

	private BitmapFont sized(final float size, final String text) {
		final int pixels = Math.max(6, Math.round(size * this.b.scale));
		final BitmapFont font = this.art.font(pixels, this.bold, text);
		font.getData().setScale(1f / this.b.scale);
		return font;
	}

	/**
	 * A line in small capitals, as the Reforged style sheets set them: the small letters are capitals of
	 * {@link SmallCaps#SCALE} of the size, standing on the same line. Placed as {@link #text}, but never cut: a run
	 * measured alone comes out a little narrower than it is laid out with the space before it.
	 */
	void smallCaps(final String value, final float x, final float y, final float w, final float h,
			final float size, final int argb, final int align) {
		if ((value == null) || value.isEmpty()) {
			return;
		}
		final List<SmallCaps.Run> runs = SmallCaps.runs(GlueText.plain(value));
		final float smaller = size * SmallCaps.SCALE;
		final float[] widths = new float[runs.size()];
		final float total = smallCapsWidths(runs, size, widths);
		final float lift = (sized(size).getCapHeight() - sized(smaller).getCapHeight()) / 2;
		float left = align == Align.center ? x + ((w - total) / 2) : align == Align.right ? (x + w) - total : x;
		for (int i = 0; i < widths.length; i++) {
			final SmallCaps.Run run = runs.get(i);
			text(run.text, left, run.small ? y + lift : y, widths[i] + size, h, run.small ? smaller : size, argb, Align.left);
			left += widths[i];
		}
	}

	/** The width of a text in small capitals in design pixels; each run's own width goes in the array. */
	private float smallCapsWidths(final List<SmallCaps.Run> runs, final float size, final float[] widths) {
		final float smaller = size * SmallCaps.SCALE;
		float total = 0;
		for (int i = 0; i < widths.length; i++) {
			final float at = runs.get(i).small ? smaller : size;
			widths[i] = runWidth(runs.get(i).text, at);
			total += widths[i];
		}
		return total;
	}

	/**
	 * The width of a run with the spaces at its ends, which a laid out line drops. The letters are measured as they
	 * stand, not between signs, which the font kerns against them.
	 */
	private float runWidth(final String run, final float size) {
		int start = 0;
		int end = run.length();
		while ((start < end) && (run.charAt(start) == ' ')) {
			start++;
		}
		while ((end > start) && (run.charAt(end - 1) == ' ')) {
			end--;
		}
		final int spaces = run.length() - (end - start);
		final float space = spaces == 0 ? 0 : width("I I", size) - (2 * width("I", size));
		return (end > start ? width(run.substring(start, end), size) : 0) + (spaces * space);
	}

	/** The width of a text set in small capitals. */
	float smallCapsWidth(final String value, final float size) {
		final List<SmallCaps.Run> runs = SmallCaps.runs(GlueText.plain(value));
		return smallCapsWidths(runs, size, new float[runs.size()]);
	}

	/** The width of a text in design pixels. */
	@Override
	public float width(final String text, final float size) {
		final String plain = GlueText.plain(text);
		this.layout.setText(sized(size, plain), plain);
		return this.layout.width;
	}

	@Override
	public float height(final String text, final float width, final float size) {
		// The measured height ends at the last baseline: the room below it is the descenders.
		return linesHeight(text, width, size) + (size * 0.5f);
	}

	/**
	 * A line of glue text in its colours, vertically centred in the height, aligned left, centre or right, cut with
	 * an ellipsis when it is too wide; true when it was cut.
	 */
	boolean text(final String value, final float x, final float y, final float w, final float h, final float size,
			final int argb, final int align) {
		if ((value == null) || value.isEmpty()) {
			return false;
		}
		final String plain = GlueText.plain(value);
		final BitmapFont font = sized(size, plain);
		this.layout.setText(font, plain);
		final boolean cut = this.layout.width > (w + 0.5f);
		final float top = y + ((h - font.getCapHeight()) / 2) - (font.getAscent() * 0.15f);
		if (cut) {
			this.color.set(argbColor(argb));
			drawShadowed(font, plain, x, top, w, align, true, argb);
			return true;
		}
		final List<GlueText.Run> runs = GlueText.runs(value);
		float left = x;
		if (align != Align.left) {
			left = align == Align.center ? x + ((w - this.layout.width) / 2) : (x + w) - this.layout.width;
		}
		if (runs.size() == 1) {
			drawShadowed(font, plain, left, top, 0, Align.left, false,
					runs.get(0).colour != 0 ? runs.get(0).colour : argb);
			return false;
		}
		// Coloured runs are drawn as one markup line, so that the letters keep their spacing across the colours.
		final StringBuilder marked = new StringBuilder();
		for (final GlueText.Run run : runs) {
			final int colour = run.colour != 0 ? run.colour : argb;
			marked.append(String.format(java.util.Locale.ROOT, "[#%06X%02X]", colour & 0xFFFFFF, (colour >>> 24) & 0xFF))
					.append(run.text.replace("[", "[[")).append("[]");
		}
		final float shadow = Math.max(1 / this.b.scale, font.getCapHeight() * 0.1f);
		font.setColor(0, 0, 0, ((argb >>> 24) & 0xFF) / 255f * 0.9f);
		font.draw(this.batch, plain, left + shadow, top + shadow);
		font.setColor(Color.WHITE);
		font.getData().markupEnabled = true;
		try {
			font.draw(this.batch, marked, left, top);
		}
		finally {
			font.getData().markupEnabled = false;
		}
		return false;
	}

	/**
	 * A line of the launcher's own words, vertically centred in the height: smaller or on two lines when the language's
	 * words are longer than the place; true when it was cut nevertheless.
	 */
	boolean fittedText(final String value, final float x, final float y, final float w, final float h, final float size,
			final int argb, final int align) {
		if ((value == null) || value.isEmpty()) {
			return false;
		}
		final FittedLine fitted = FittedLine.lines(this, value, w, h, size);
		if (!fitted.wrapped) {
			return text(value, x, y, w, h, fitted.size, argb, align);
		}
		twoLines(value, x, y, w, h, fitted.size, argb, align);
		return false;
	}

	/** The letters are centred as a single line's are, the room for their descenders stands under them. */
	private void twoLines(final String value, final float x, final float y, final float w, final float h,
			final float size, final int argb, final int align) {
		final float letters = linesHeight(value, w, size);
		lines(value, x, y + ((h - letters) / 2), w, letters + (size * 0.5f), size, argb, align);
	}

	/** One line that gets smaller before it is cut; true when it was cut nevertheless. */
	boolean fittedLine(final String value, final float x, final float y, final float w, final float h, final float size,
			final int argb, final int align) {
		return (value != null) && text(value, x, y, w, h, FittedLine.line(this, value, w, size).size, argb, align);
	}

	/** A player's name may be fifteen of the widest letters: it gets smaller than a label may. */
	static final float NAME_LEAST = 0.5f;

	static float nameSize(final QuestionLayout.Measure measure, final String name, final float w, final float size) {
		return FittedLine.size(measure, name, w, size, NAME_LEAST);
	}

	/** A player's name on one line, smaller where it is too wide; cut nevertheless, the whole of it is its tip. */
	void name(final String name, final float x, final float y, final float w, final float h, final float size,
			final int argb, final int align) {
		if ((name != null) && text(name, x, y, w, h, nameSize(this, name, w, size), argb, align) && over(x, y, w, h)) {
			tip(GlueText.plain(name));
		}
	}

	/**
	 * A line whose last words, after a dot, stay readable when the ones before them are cut; true when a part of it was
	 * cut.
	 */
	boolean textEnding(final String value, final String ending, final float x, final float y, final float w,
			final float h, final float size, final int argb) {
		final String last = "\u00b7 " + ending;
		final float gap = runWidth(" ", size);
		final float lastW = FittedLine.ending(width(last, size), w - gap);
		final float valueW = w - gap - lastW;
		final boolean cut = text(value, x, y, valueW, h, size, argb, Align.left);
		return fittedLine(last, x + Math.min(width(value, size), valueW) + gap, y, lastW, h, size, argb, Align.left)
				|| cut;
	}

	private void drawShadowed(final BitmapFont font, final String text, final float x, final float y, final float w,
			final int align, final boolean truncate, final int argb) {
		final float shadow = Math.max(1 / this.b.scale, font.getCapHeight() * 0.1f);
		font.setColor(0, 0, 0, ((argb >>> 24) & 0xFF) / 255f * 0.9f);
		if (truncate) {
			font.draw(this.batch, text, x + shadow, y + shadow, 0, text.length(), w, align, false, "\u2026");
		}
		else {
			font.draw(this.batch, text, x + shadow, y + shadow);
		}
		font.setColor(argbColor(argb));
		if (truncate) {
			font.draw(this.batch, text, x, y, 0, text.length(), w, align, false, "\u2026");
		}
		else {
			font.draw(this.batch, text, x, y);
		}
		font.setColor(Color.WHITE);
	}

	private Color argbColor(final int argb) {
		return this.color.set(((argb >> 16) & 0xFF) / 255f, ((argb >> 8) & 0xFF) / 255f, (argb & 0xFF) / 255f,
				((argb >>> 24) & 0xFF) / 255f);
	}

	/** Wrapped text from the top of the place, at most as many lines as fit. */
	void lines(final String value, final float x, final float y, final float w, final float h, final float size,
			final int argb, final int align) {
		if ((value == null) || value.isEmpty()) {
			return;
		}
		final String plain = GlueText.plain(value);
		final BitmapFont font = sized(size, plain);
		pushClip(x - size, y, w + (2 * size), h);
		font.setColor(0, 0, 0, 0.9f);
		final float shadow = Math.max(1 / this.b.scale, size * 0.06f);
		font.draw(this.batch, plain, x + shadow, y + shadow, w, align, true);
		font.setColor(argbColor(argb));
		font.draw(this.batch, plain, x, y, w, align, true);
		font.setColor(Color.WHITE);
		popClip();
	}

	// ---------------------------------------------------------------- widgets

	/** A glue button: the skin's frame, its background and the label; true when clicked. */
	boolean button(final Object id, final String label, final float x, final float y, final float w, final float h,
			final float size, final int tone) {
		final boolean off = tone == TONE_OFF;
		final int state = off ? 0 : hit(id, x, y, w, h);
		final boolean held = (state & HELD) != 0;
		drawButton(x, y, w, h, held ? TONE_DOWN : tone);
		if ((tone == TONE_CHOSEN) && !this.art.reforged) {
			drawGlow(x, y, w, h);
		}
		if ((state & HOVER) != 0) {
			additive(true);
			// The pressed look and the colored buttons are dark: their light has to be stronger to show.
			drawButton(x, y, w, h, held ? TONE_DOWN : tone, (tone == TONE_NORMAL) || (tone == TONE_TAB) ? 0.22f : 0.5f);
			additive(false);
		}
		final int textColour = off ? SkinArt.Palette.DISABLED
				: (tone == TONE_DOWN) || (tone == TONE_CHOSEN) || held || (tone == TONE_CONFIRM) || (tone == TONE_DANGER) ? 0xFFFFFFFF
						: this.palette.buttonText;
		final float dy = held ? h * 0.03f : 0;
		// A longer label shrinks to stay inside the button's rim, as on Android.
		final float labelW = w - (h * 0.4f);
		final boolean cut = text(label, x + (h * 0.2f), y + dy, labelW, h,
				label == null ? size : FittedLine.line(this, label, labelW, size).size, textColour, Align.center);
		if (cut && ((state & HOVER) != 0)) {
			tip(GlueText.plain(label));
		}
		return (state & CLICK) != 0;
	}

	/**
	 * The widths of a row of tabs with these labels, see {@link FittedLine#tabs}.
	 *
	 * @param rims what a tab keeps free at both sides of its label
	 */
	float[] tabWidths(final String[] labels, final float rims, final float size, final float total) {
		final float[] needs = new float[labels.length];
		for (int i = 0; i < needs.length; i++) {
			needs[i] = width(labels[i], size) + rims + 2;
		}
		return FittedLine.tabs(needs, total);
	}

	/**
	 * A glue button in the classic skin's stone holder, as the original draws its menu buttons: the frame stretched to the
	 * place and the blue button in its middle. The Reforged skin has no holder; the button fills the place.
	 */
	boolean framedButton(final Object id, final String label, final float x, final float y, final float w,
			final float h, final float size, final int tone) {
		final TextureRegion region = this.art.reforged ? null : this.art.image(SkinArt.HOLDER);
		if (region == null) {
			return button(id, label, x, y, w, h, size, tone);
		}
		if (this.holderTexture != region.getTexture()) {
			this.holderTexture = region.getTexture();
			final int corner = Math.round(this.holderTexture.getHeight() * SkinArt.HOLDER_CORNER);
			this.holder = new LauncherArt.Frame(this.holderTexture, corner, true);
		}
		nine(this.holder, x, y, w, h, h * SkinArt.HOLDER_CORNER);
		final float rim = h * SkinArt.HOLDER_RIM;
		return button(id, label, x + rim, y + rim, w - (2 * rim), h - (2 * rim), size, tone);
	}

	/**
	 * A text link: the label underlined in the colour, brighter while the mouse is over it or holds it; true when
	 * clicked. The box is the touch target, the label is centred in it.
	 */
	boolean link(final Object id, final String label, final float x, final float y, final float w, final float h,
			final float size, final int argb) {
		final int state = hit(id, x, y, w, h);
		final int colour = (state & (HOVER | HELD)) != 0 ? brightened(argb) : argb;
		final float fitted = FittedLine.line(this, label, w, size).size;
		text(label, x, y, w, h, fitted, colour, Align.center);
		final float textWidth = Math.min(w, width(label, fitted));
		final float thick = Math.max(2, fitted * 0.06f);
		fill(x + ((w - textWidth) / 2), y + (h / 2) + (fitted * 0.5f), textWidth, thick, colour);
		return (state & CLICK) != 0;
	}

	/** The colour with two fifths of the way to white added, its alpha kept. */
	static int brightened(final int argb) {
		final int r = (argb >> 16) & 0xFF;
		final int g = (argb >> 8) & 0xFF;
		final int b = argb & 0xFF;
		return (argb & 0xFF000000) | ((r + (((255 - r) * 2) / 5)) << 16) | ((g + (((255 - g) * 2) / 5)) << 8)
				| (b + (((255 - b) * 2) / 5));
	}

	void drawButton(final float x, final float y, final float w, final float h, final int tone) {
		drawButton(x, y, w, h, tone, 1);
	}

	/** The light inside the classic skin's chosen tab. */
	private void drawGlow(final float x, final float y, final float w, final float h) {
		if (this.glow == null) {
			final int width = 64;
			final int height = 16;
			final int[] pixels = TabGlow.pixels(width, height);
			final Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
			for (int i = 0; i < pixels.length; i++) {
				final int argb = pixels[i];
				pixmap.drawPixel(i % width, i / width, ((argb & 0x00FFFFFF) << 8) | 0xFF);
			}
			this.glow = new Texture(pixmap);
			this.glow.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
			pixmap.dispose();
		}
		final float inset = Math.max(4, h * 0.22f) * 0.8f;
		this.batch.setColor(Color.WHITE);
		this.batch.draw(this.glow, x + inset, y + inset, w - (2 * inset), h - (2 * inset));
	}

	void drawButton(final float x, final float y, final float w, final float h, final int shown,
			final float alpha) {
		final int tone = (shown == TONE_CHOSEN) ? (this.art.reforged ? TONE_NORMAL : TONE_DOWN)
				: (shown == TONE_TAB) ? (this.art.reforged ? TONE_OFF : TONE_NORMAL) : shown;
		if (this.art.reforged) {
			final String name;
			switch (tone) {
			case TONE_DOWN:
				name = SkinArt.BUTTON_BORDER_DOWN;
				break;
			case TONE_OFF:
				name = SkinArt.BUTTON_BORDER_DISABLED;
				break;
			case TONE_CONFIRM:
				name = SkinArt.BUTTON_GREEN;
				break;
			case TONE_DANGER:
				name = SkinArt.BUTTON_RED;
				break;
			default:
				name = SkinArt.BUTTON_BORDER;
				break;
			}
			nine(this.art.frame(name), x, y, w, h, Math.max(8, h * 0.3f), alpha);
			return;
		}
		final String suffix = tone == TONE_OFF ? "disabled" : (tone == TONE_NORMAL) ? "" : "down";
		final float border = Math.max(4, h * 0.22f);
		final TextureRegion background = this.art.image(suffix.isEmpty() ? SkinArt.BUTTON_BACKGROUND
				: suffix.equals("down") ? SkinArt.BUTTON_BACKGROUND_DOWN : SkinArt.BUTTON_BACKGROUND_DISABLED);
		this.batch.setColor(1, 1, 1, alpha);
		final float inset = border * 0.35f;
		tiled(background, x + inset, y + inset, w - (2 * inset), h - (2 * inset), h * 0.6f, h * 0.6f);
		this.batch.setColor(Color.WHITE);
		nine(this.art.frame(suffix.isEmpty() ? SkinArt.BUTTON_BORDER
				: suffix.equals("down") ? SkinArt.BUTTON_BORDER_DOWN : SkinArt.BUTTON_BORDER_DISABLED), x, y, w, h,
				border, alpha);
	}

	/** A panel: the skin's panel frame on a dark fill. */
	void panel(final float x, final float y, final float w, final float h, final float frame) {
		final float inset = frame * 0.35f;
		fill(x + inset, y + inset, w - (2 * inset), h - (2 * inset),
				this.art.forsaken ? 0xDB07100D : this.art.reforged ? 0xDB0E0C0A : 0xC7000000);
		final LauncherArt.Frame art = this.art.frame(SkinArt.PANEL_BORDER);
		if (art != null) {
			nine(art, x, y, w, h, frame);
		}
		else {
			outline(x, y, w, h, 3, this.palette.line);
		}
	}

	/** An edit box frame, the frame of the campaign boxes and of text fields. */
	void edit(final float x, final float y, final float w, final float h, final float edge, final int fill) {
		if (this.art.reforged) {
			if (fill != 0) {
				fill(x + (edge * 0.4f), y + (edge * 0.4f), w - (edge * 0.8f), h - (edge * 0.8f), fill);
			}
			nine(this.art.frame(SkinArt.EDIT_BORDER), x, y, w, h, edge);
			return;
		}
		final float inset = edge * 0.4f;
		if (fill != 0) {
			fill(x + inset, y + inset, w - (2 * inset), h - (2 * inset), fill);
		}
		else {
			final float tile = this.b.tablet ? 110 : 60;
			tiled(this.art.image(SkinArt.EDIT_BACKGROUND), x + inset, y + inset, w - (2 * inset), h - (2 * inset),
					tile, tile);
		}
		nine(this.art.frame(SkinArt.EDIT_BORDER), x, y, w, h, edge);
	}

	/** A dialog frame on its background. */
	void dialog(final float x, final float y, final float w, final float h) {
		final float edge = this.b.tablet ? 48 : 32;
		final float inset = edge * 0.4f;
		fill(x + inset, y + inset, w - (2 * inset), h - (2 * inset), 0xFF03040A);
		final float tile = this.b.tablet ? 256 : 128;
		final TextureRegion background = this.art.image(SkinArt.DIALOG_BACKGROUND);
		if (background != null) {
			tiled(background, x + inset, y + inset, w - (2 * inset), h - (2 * inset), tile,
					(tile * background.getRegionHeight()) / Math.max(1, background.getRegionWidth()));
		}
		nine(this.art.frame(SkinArt.DIALOG_BORDER), x, y, w, h, edge);
	}

	/** A check box; true when clicked. */
	boolean check(final Object id, final float x, final float y, final float s, final boolean on) {
		final int state = hit(id, x, y, s, s);
		image(SkinArt.CHECKBOX, x, y, s, s);
		if (on) {
			image(SkinArt.CHECKBOX_CHECK, x, y, s, s);
		}
		if ((state & HOVER) != 0) {
			fill(x, y, s, s, 0x22FFFFFF);
		}
		return (state & CLICK) != 0;
	}

	/** A check box that cannot be changed: drawn dimmed, takes no clicks. */
	void checkOff(final float x, final float y, final float s, final boolean on) {
		image(SkinArt.CHECKBOX, x, y, s, s, 0.4f);
		if (on) {
			image(SkinArt.CHECKBOX_CHECK, x, y, s, s, 0.4f);
		}
	}

	private Texture disc;
	private Texture ring;

	/** A filled circle, or the ring of one, in the square at x, y of side s. */
	void circle(final boolean outline, final float x, final float y, final float s, final int argb) {
		if (this.disc == null) {
			this.disc = circleTexture(false);
			this.ring = circleTexture(true);
		}
		setColor(argb, 1);
		this.batch.draw(outline ? this.ring : this.disc, x, y, s, s);
		this.batch.setColor(Color.WHITE);
	}

	/** A white anti-aliased disc, or a ring a sixteenth of the diameter wide, for a colour to tint. */
	private static Texture circleTexture(final boolean outline) {
		final int size = 128;
		final float r = size / 2f;
		final Pixmap pixmap = new Pixmap(size, size, Pixmap.Format.RGBA8888);
		for (int py = 0; py < size; py++) {
			for (int px = 0; px < size; px++) {
				final float d = (float) Math.hypot((px + 0.5f) - r, (py + 0.5f) - r);
				float a = Math.max(0, Math.min(1, r - d + 0.5f));
				if (outline) {
					a *= Math.max(0, Math.min(1, d - (r - (size / 16f)) + 0.5f));
				}
				pixmap.setColor(1, 1, 1, a);
				pixmap.drawPixel(px, py);
			}
		}
		final Texture texture = new Texture(pixmap);
		texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
		pixmap.dispose();
		return texture;
	}

	/** A radio button; true when clicked. */
	boolean radio(final Object id, final float x, final float y, final float s, final boolean on, final float hitW) {
		final int state = hit(id, x, y, hitW, s);
		if (this.art.reforged) {
			final float r = s / 2;
			circle(false, x, y, s, 0x99000000);
			circle(true, x, y, s, this.palette.line);
			if (on) {
				circle(false, (x + r) - (r * 0.56f), (y + r) - (r * 0.56f), r * 1.12f, this.palette.gold);
			}
		}
		else {
			image(SkinArt.RADIO, x, y, s, s);
			if (on) {
				image(SkinArt.RADIO_BUTTON, x, y, s, s);
			}
		}
		return (state & CLICK) != 0;
	}

	/** A slider over 0..100; gives the value, changed while it is dragged. */
	int slider(final Object id, final float x, final float y, final float w, final float control, final int value) {
		final int state = hit(id, x, y, w, control);
		if (((state & HELD) != 0) && this.justPressed) {
			this.dragged = id;
		}
		int next = value;
		if (Objects.equals(this.dragged, id) && this.mouseDown) {
			next = Math.round(Math.max(0, Math.min(1, (this.mouseX - x) / w)) * 100);
		}
		final int step = takeArrow(id);
		if (step != 0) {
			next = Math.max(0, Math.min(100, value + (step * 5)));
			this.keyStepped = id;
		}
		drawSlider(x, y, w, control, next);
		return next;
	}

	/** A slider that cannot be changed: drawn dimmed, takes no input. */
	void sliderOff(final float x, final float y, final float w, final float control, final int value) {
		drawSlider(x, y, w, control, value);
		fill(x, y, w, control, 0x88000000);
	}

	private void drawSlider(final float x, final float y, final float w, final float control, final int value) {
		final float grooveH = control * 0.5f;
		final float grooveY = y + ((control - grooveH) / 2);
		final float v = value / 100f;
		if (this.art.reforged) {
			fill(x, grooveY, w, grooveH, 0xFF0A0908);
			outline(x, grooveY, w, grooveH, 2, 0xFF3A3631);
			final float knobH = control * 0.8f;
			final float knobW = (knobH * 98) / 106;
			image(SkinArt.KNOB, (x + (grooveH / 4) + ((w - (grooveH / 2)) * v)) - (knobW / 2),
					y + ((control - knobH) / 2), knobW, knobH);
		}
		else {
			final float inset = grooveH * 0.2f;
			tiled(this.art.image(SkinArt.SLIDER_BACKGROUND), x + inset, grooveY + inset, w - (2 * inset),
					grooveH - (2 * inset), grooveH * 0.4f, grooveH * 0.4f);
			nine(this.art.frame(SkinArt.SLIDER_BORDER), x, grooveY, w, grooveH, grooveH * 0.35f);
			final float knobW = control * 0.55f;
			image(SkinArt.KNOB, x + ((w - knobW) * v), y + ((control - knobW) / 2), knobW, knobW);
		}
	}

	/** The slider being dragged was let go this frame. */
	boolean released(final Object id) {
		return (this.justReleased && Objects.equals(this.dragged, id)) || Objects.equals(this.keyStepped, id);
	}

	/**
	 * A drop-down menu: the glue button, the chosen item and the pull-down arrow; a click opens the list. The wheel
	 * over a closed menu does not change it.
	 */
	void dropdown(final Object id, final String[] items, final int selected, final float x, final float y,
			final float w, final float h, final float size, final boolean enabled, final int[] swatches,
			final IntConsumer chosen) {
		final int state = enabled ? hit(id, x, y, w, h) : 0;
		final boolean open = Objects.equals(this.menuId, id);
		drawButton(x, y, w, h, !enabled ? TONE_OFF : open ? TONE_DOWN : TONE_NORMAL);
		if ((state & HOVER) != 0) {
			additive(true);
			drawButton(x, y, w, h, TONE_NORMAL, 0.2f);
			additive(false);
		}
		final float rim = dropdownRim(h, this.art.reforged);
		final float arrow = dropdownArrow(h);
		if ((swatches != null) && (selected >= 0) && (selected < swatches.length)) {
			final float sw = w * 0.6f;
			final float sh = Math.max(8, (h - (2 * rim)) * 0.55f);
			fill(x + ((w - sw) / 2) - (arrow / 2), y + ((h - sh) / 2), sw, sh, swatches[selected]);
		}
		else if ((selected >= 0) && (selected < items.length)) {
			// A longer item shrinks to the button or goes on two lines rather than being cut (Computer (Insane) in a
			// narrow slot).
			final float room = dropdownRoom(this, items[selected], w, h, size, this.art.reforged);
			final FittedLine fitted = FittedLine.lineOrTwo(this, items[selected], room, h, size, DROPDOWN_LEAST);
			final int tone = !enabled ? SkinArt.Palette.DISABLED
					: this.art.reforged ? this.palette.text : this.palette.gold;
			final boolean cut = !fitted.wrapped
					&& text(items[selected], x + rim + 4, y, room, h, fitted.size, tone, Align.left);
			if (fitted.wrapped) {
				twoLines(items[selected], x + rim + 4, y, room, h, fitted.size, tone, Align.left);
			}
			if (cut && ((state & HOVER) != 0)) {
				tip(GlueText.plain(items[selected]));
			}
		}
		// The Reforged menu has its own gold chevron, with a disabled picture instead of a faded one.
		final boolean chevron = this.art.reforged && this.art.has(SkinArt.CHEVRON_DOWN);
		image(this.art.image(!chevron ? SkinArt.PULLDOWN_ARROW
				: enabled || !this.art.has(SkinArt.CHEVRON_DOWN_DISABLED) ? SkinArt.CHEVRON_DOWN
					: SkinArt.CHEVRON_DOWN_DISABLED),
			(x + w) - rim - (arrow * 1.25f), y + ((h - arrow) / 2), arrow, arrow, enabled || chevron ? 1 : 0.5f);
		if ((state & CLICK) != 0) {
			if (open) {
				this.menuId = null;
			}
			else {
				this.menuId = id;
				this.menuOpenedNow = true;
				this.menuItems = items;
				this.menuColours = swatches;
				this.menuSelected = selected;
				this.menuAt = new float[] { x, y, swatches != null ? w : menuWidth(this, items, size, w, menuEdge()), h };
				this.menuText = size;
				this.menuChosen = chosen;
				this.menuScroll = 0;
				this.menuCursor = selected;
				this.menuContext = false;
				this.menuEnabled = null;
			}
		}
	}

	private static final float MENU_PADS = 24;
	/** The part of its size a drop-down button's text gets down to. */
	static final float DROPDOWN_LEAST = 0.65f;

	private static float dropdownRim(final float h, final boolean reforged) {
		return reforged ? Math.max(8, h * 0.3f) : Math.max(4, h * 0.22f);
	}

	private static float dropdownArrow(final float h) {
		return Math.min(h, 72) * 0.42f;
	}

	/**
	 * The width a drop-down button leaves its text, between its rim and its arrow. A text that would be cut has the
	 * usual gap before the arrow as well, down to a small one.
	 */
	static float dropdownRoom(final QuestionLayout.Measure measure, final String text, final float w, final float h,
			final float size, final boolean reforged) {
		final float inner = w - (2 * dropdownRim(h, reforged));
		final float room = inner - (dropdownArrow(h) * 2.2f);
		if (room > 0) {
			final FittedLine fitted = FittedLine.lineOrTwo(measure, text, room, h, size, DROPDOWN_LEAST);
			if (fitted.wrapped || (measure.width(text, fitted.size) <= room)) {
				return room;
			}
		}
		return Math.max(room, inner - (dropdownArrow(h) * 1.25f) - 8);
	}

	private float menuEdge() {
		return this.b.tablet ? 14 : 8;
	}

	/** The list of a drop-down button is as wide as the button, or as its longest item needs: no choice is cut short. */
	static float menuWidth(final QuestionLayout.Measure measure, final String[] items, final float size,
			final float buttonW, final float edge) {
		float w = buttonW;
		for (final String item : items) {
			w = Math.max(w, measure.width(item, size) + (2 * edge) + MENU_PADS);
		}
		return w;
	}

	/**
	 * A context menu at the mouse: its items, those that can be chosen (null for all), and what a choice does. It
	 * closes like a drop-down menu: a choice, a click elsewhere or Escape.
	 */
	void contextMenu(final Object id, final String[] items, final boolean[] enabled, final IntConsumer chosen) {
		final float size = this.b.tablet ? 34 : 24;
		float widest = 0;
		for (final String item : items) {
			widest = Math.max(widest, width(item, size));
		}
		final float edge = this.b.tablet ? 14 : 8;
		this.menuId = id;
		this.menuOpenedNow = true;
		this.menuItems = items;
		this.menuColours = null;
		this.menuSelected = -1;
		this.menuEnabled = enabled;
		this.menuContext = true;
		this.menuAt = new float[] { this.mouseX, this.mouseY, widest + (2 * edge) + 72, this.b.tablet ? 80 : 60 };
		this.menuText = size;
		this.menuChosen = chosen;
		this.menuScroll = 0;
		this.menuCursor = -1;
		this.topLayer = 99;
	}

	private boolean menuItemOpen(final int i) {
		return (this.menuEnabled == null) || ((i < this.menuEnabled.length) && this.menuEnabled[i]);
	}

	private void moveMenuCursor(final int delta) {
		final int count = this.menuItems.length;
		int at = this.menuCursor;
		for (int tries = 0; tries < count; tries++) {
			at = at < 0 ? (delta > 0 ? 0 : count - 1) : Math.max(0, Math.min(count - 1, at + delta));
			if (menuItemOpen(at)) {
				this.menuCursor = at;
				return;
			}
			if (((at == 0) && (delta < 0)) || ((at == (count - 1)) && (delta > 0))) {
				return;
			}
		}
	}

	boolean menuOpen() {
		return this.menuId != null;
	}

	void closeMenu() {
		this.menuId = null;
	}

	/** The release that opened a menu lies on its button, outside the list: it is not a click elsewhere. */
	static boolean closesMenu(final boolean openedNow, final boolean clickedInside, final boolean released,
			final boolean overList) {
		return !openedNow && !clickedInside && released && !overList;
	}

	static int rowsThatFit(final int rows, final float room, final float itemH, final float edge) {
		return Math.max(1, Math.min(rows, (int) ((room - (2 * edge)) / itemH)));
	}

	/** The open menu's list, over everything: below its button, or above it when it would leave the board. */
	private void drawMenu() {
		if (this.menuId == null) {
			return;
		}
		this.layer = 99;
		this.topLayer = 99;
		float x = this.menuAt[0];
		final float w = this.menuAt[2];
		final float h = this.menuAt[3];
		final float itemH = this.menuContext ? h : Math.max(this.b.tablet ? 88 : 60, h * 0.8f);
		final float edge = menuEdge();
		int shown = Math.min(this.menuItems.length, Math.max(1, (int) ((this.b.height * 0.6f) / itemH)));
		float y;
		x = Math.max(4, Math.min(x, this.b.width - w - 4));
		if (this.menuContext) {
			y = this.menuAt[1];
			if ((y + (shown * itemH) + (2 * edge)) > (this.b.height - 8)) {
				y = Math.max(4, y - (shown * itemH) - (2 * edge));
			}
		}
		else {
			// Below the button, else on the side with more room, with as many rows as that side holds.
			final float below = this.b.height - 8 - (this.menuAt[1] + h + 4);
			final float above = this.menuAt[1] - 8;
			final boolean down = (((shown * itemH) + (2 * edge)) <= below) || (below >= above);
			shown = rowsThatFit(shown, down ? below : above, itemH, edge);
			y = down ? this.menuAt[1] + h + 4 : this.menuAt[1] - 4 - (shown * itemH) - (2 * edge);
		}
		final float listH = (shown * itemH) + (2 * edge);
		edit(x, y, w, listH, edge, 0xF2000000);
		// Forsaken Kingdom opens its drop-down lists on a teal tile.
		final TextureRegion tile = this.art.forsaken ? this.art.image(SkinArt.DROPDOWN) : null;
		if (tile != null) {
			image(tile, x + (edge * 0.4f), y + (edge * 0.4f), w - (edge * 0.8f), listH - (edge * 0.8f), 1);
		}
		if (over(x, y, w, listH) && (this.wheel != 0)) {
			this.menuScroll = Math.max(0, Math.min(this.menuItems.length - shown, this.menuScroll + this.wheel));
		}
		if (this.menuCursor >= 0) {
			this.menuScroll = Math.max(Math.min(this.menuScroll, this.menuCursor), this.menuCursor - shown + 1);
		}
		boolean clickedInside = false;
		int chosenItem = -1;
		for (int row = 0; row < shown; row++) {
			final int i = row + this.menuScroll;
			final float iy = y + edge + (row * itemH);
			final boolean open = menuItemOpen(i);
			final int state = open ? hit("menu" + i, x + edge, iy, w - (2 * edge), itemH) : 0;
			if ((state & HOVER) != 0) {
				this.menuCursor = -1;
			}
			final boolean lit = ((state & HOVER) != 0) || (i == this.menuCursor);
			if (lit || (i == this.menuSelected)) {
				image(this.art.image(SkinArt.ROW_HIGHLIGHT), x + edge, iy, w - (2 * edge), itemH, lit ? 1 : 0.6f);
			}
			if (this.menuColours != null) {
				fill(x + edge + 16, iy + (itemH * 0.25f), w - (2 * edge) - 32, itemH * 0.5f, this.menuColours[i]);
			}
			else {
				text(this.menuItems[i], x + edge + 16, iy, w - (2 * edge) - MENU_PADS, itemH, this.menuText,
						!open ? SkinArt.Palette.DISABLED : i == this.menuSelected ? this.palette.gold : this.palette.text,
						Align.left);
			}
			if ((state & CLICK) != 0) {
				clickedInside = true;
				chosenItem = i;
			}
		}
		if (this.keyPress && (this.menuCursor >= 0) && menuItemOpen(this.menuCursor)) {
			chosenItem = this.menuCursor;
			this.keyPress = false;
		}
		if (chosenItem >= 0) {
			final IntConsumer chosen = this.menuChosen;
			this.menuId = null;
			chosen.accept(chosenItem);
		}
		else if (closesMenu(this.menuOpenedNow, clickedInside, this.justReleased || this.rightReleased,
				inside(this.mouseX, this.mouseY, x, y, w, listH))) {
			this.menuId = null;
		}
		this.layer = 0;
	}

	/**
	 * A scrolled list's place: the wheel scrolls it and the original scroll bar shows when it is longer than the
	 * place. Gives the scroll offset; draw the rows below it moved up by that and close with {@link #endList}.
	 */
	float beginList(final Object id, final float x, final float y, final float w, final float h,
			final float contentH) {
		float offset = this.scrolls.getOrDefault(id, 0f);
		final float most = Math.max(0, contentH - h);
		if (over(x, y, w, h) && (this.wheel != 0)) {
			offset += this.wheel * (this.b.tablet ? 120 : 60);
		}
		offset = Math.max(0, Math.min(most, offset));
		this.scrolls.put(id, offset);
		if (most > 0) {
			final float barW = this.b.tablet ? 14 : 8;
			final float barX = (x + w) - barW;
			fill(barX, y, barW, h, 0x66000000);
			final float knobH = Math.max(barW * 3, (h * h) / contentH);
			final float knobY = y + (((h - knobH) * offset) / most);
			fill(barX + 2, knobY, barW - 4, knobH, this.palette.line | 0xFF000000);
			fill(barX + 2, knobY, barW - 4, 2, this.palette.gold);
		}
		pushClip(x, y, w, h);
		this.listIds.push(id);
		this.listId = id;
		return offset;
	}

	void endList() {
		popClip();
		this.listIds.pop();
		this.listId = this.listIds.peek();
	}

	/** Scrolls a list back to its first row, as after other rows were put in it. */
	void toTop(final Object id) {
		this.scrolls.put(id, 0f);
	}

	/** Scrolls a list so that a row is in view. */
	void reveal(final Object id, final float rowY, final float rowH, final float listH) {
		final float offset = this.scrolls.getOrDefault(id, 0f);
		if (rowY < offset) {
			this.scrolls.put(id, rowY);
		}
		else if ((rowY + rowH) > (offset + listH)) {
			this.scrolls.put(id, (rowY + rowH) - listH);
		}
	}

	/**
	 * A one line text field with a caret: typing, Backspace and Delete, the arrows, Home and End, Ctrl+A (all), Ctrl+C,
	 * Ctrl+X and Ctrl+V; Enter and Escape are left to the caller in {@link #keys}.
	 */
	void field(final Object id, final StringBuilder text, final float x, final float y, final float w, final float h,
			final float size, final int maxLength, final String placeholder) {
		final int state = hit(id, x, y, w, h);
		if (keyOn(id)) {
			this.fieldUnderKeys = id;
		}
		final float pad = this.b.tablet ? 22 : 12;
		int caret = Math.max(0, Math.min(text.length(), this.carets.getOrDefault(id, text.length())));
		if ((state & CLICK) != 0) {
			if (!Objects.equals(this.focus, id)) {
				this.selectedAll = null;
			}
			this.focus = id;
			if (inside(this.mouseX, this.mouseY, x, y, w, h)) {
				caret = caretAt(text, this.mouseX - x - pad, size);
				this.selectedAll = (state & DOUBLE) != 0 ? id : null;
			}
		}
		final boolean focused = Objects.equals(this.focus, id);
		if (focused) {
			caret = applyEdits(id, text, caret, maxLength);
		}
		this.carets.put(id, caret);
		edit(x, y, w, h, this.b.tablet ? 14 : 8, 0xD9000000);
		final boolean all = focused && Objects.equals(this.selectedAll, id) && (text.length() > 0);
		if (all) {
			fill(x + pad, y + (h * 0.18f), Math.min(w - (2 * pad), width(text.toString(), size)), h * 0.64f,
					0xAA3A5A8C);
		}
		if (text.length() == 0) {
			text(placeholder, x + pad, y, w - (2 * pad), h, size, this.palette.text2, Align.left);
		}
		else {
			text(text.toString(), x + pad, y, w - (2 * pad), h, size, this.palette.text, Align.left);
		}
		if (focused && !all && (((System.currentTimeMillis() / 530) % 2) == 0)) {
			final float caretX = x + pad + Math.min(w - (2 * pad), caret == 0 ? 0 : width(text.substring(0, caret), size));
			fill(caretX + 2, y + (h * 0.2f), Math.max(2, size * 0.08f), h * 0.6f, this.palette.text);
		}
	}

	/** The edits typed this frame applied to a field's text; gives the caret. */
	private int applyEdits(final Object id, final StringBuilder text, final int from, final int maxLength) {
		int caret = from;
		for (int i = 0; i < this.typed.length(); i++) {
			final char c = this.typed.charAt(i);
			final boolean all = Objects.equals(this.selectedAll, id);
			switch (c) {
			case EDIT_SELECT_ALL:
				this.selectedAll = id;
				continue;
			case EDIT_COPY:
				if (all) {
					Gdx.app.getClipboard().setContents(text.toString());
				}
				continue;
			case EDIT_CUT:
				if (all) {
					Gdx.app.getClipboard().setContents(text.toString());
					text.setLength(0);
					caret = 0;
					this.selectedAll = null;
				}
				continue;
			case EDIT_LEFT:
				caret = all ? 0 : Math.max(0, caret - 1);
				break;
			case EDIT_RIGHT:
				caret = all ? text.length() : Math.min(text.length(), caret + 1);
				break;
			case EDIT_HOME:
				caret = 0;
				break;
			case EDIT_END:
				caret = text.length();
				break;
			case EDIT_BACKSPACE:
			case EDIT_DELETE:
				if (all) {
					text.setLength(0);
					caret = 0;
				}
				else if ((c == EDIT_BACKSPACE) && (caret > 0)) {
					text.deleteCharAt(--caret);
				}
				else if ((c == EDIT_DELETE) && (caret < text.length())) {
					text.deleteCharAt(caret);
				}
				break;
			default:
				if ((c < ' ') || (c == 127)) {
					continue;
				}
				if (all) {
					text.setLength(0);
					caret = 0;
				}
				if (text.length() < maxLength) {
					text.insert(caret++, c);
				}
				break;
			}
			this.selectedAll = null;
		}
		return caret;
	}

	/** The caret's place nearest to a point of the text, from its left. */
	private int caretAt(final StringBuilder text, final float at, final float size) {
		int best = text.length();
		float bestDistance = Float.MAX_VALUE;
		for (int i = 0; i <= text.length(); i++) {
			final float distance = Math.abs((i == 0 ? 0 : width(text.substring(0, i), size)) - at);
			if (distance < bestDistance) {
				bestDistance = distance;
				best = i;
			}
		}
		return best;
	}

	/** A tip's line broken at spaces into lines no wider than the limit, so that a narrow window shows all of it. */
	private void wrapTip(final String line, final float size, final float limit, final List<String> into) {
		if (width(line, size) <= limit) {
			into.add(line);
			return;
		}
		final StringBuilder current = new StringBuilder();
		for (final String word : line.split(" ")) {
			final String joined = current.length() == 0 ? word : current + " " + word;
			if ((current.length() > 0) && (width(joined, size) > limit)) {
				into.add(current.toString());
				current.setLength(0);
				current.append(word);
			}
			else {
				current.setLength(0);
				current.append(joined);
			}
		}
		if (current.length() > 0) {
			into.add(current.toString());
		}
	}

	private void drawTooltip(final String text) {
		final float size = this.b.tablet ? 30 : 22;
		final float pad = size * 0.5f;
		// A tip of several lines, such as what each gesture of a control scheme does, keeps one line per line.
		final float limit = (this.b.width * 0.75f) - (2 * pad);
		final List<String> wrapped = new ArrayList<>();
		for (final String line : text.split("\n")) {
			wrapTip(line, size, limit, wrapped);
		}
		final String[] lines = wrapped.toArray(new String[0]);
		float widest = 0;
		for (final String line : lines) {
			widest = Math.max(widest, width(line, size));
		}
		final float lineH = size * 1.4f;
		final float w = Math.min(this.b.width * 0.75f, widest + (2 * pad));
		final float h = lines.length == 1 ? size * 1.8f : (lines.length * lineH) + (2 * pad);
		float x = this.mouseX + (size * 0.8f);
		float y = this.mouseY + (size * 1.2f);
		if ((x + w) > this.b.width) {
			x = this.b.width - w - 4;
		}
		if ((y + h) > this.b.height) {
			y = this.mouseY - h - 4;
		}
		fill(x, y, w, h, 0xF0000000);
		outline(x, y, w, h, 2, this.palette.line | 0xFF000000);
		if (lines.length == 1) {
			text(text, x + pad, y, w - (2 * pad), h, size, this.palette.text, Align.left);
			return;
		}
		for (int i = 0; i < lines.length; i++) {
			text(lines[i], x + pad, y + pad + (i * lineH), w - (2 * pad), lineH, size, this.palette.text, Align.left);
		}
	}
}
