package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

import com.etheller.warsmash.util.PerfStats;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.etheller.warsmash.input.touch.PointerEvent;
import com.etheller.warsmash.util.LineBreaks;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderItem;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.ItemUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.ItemPickupModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;

/**
 * Under the touch schemes, a round button over each item lying on the ground that one of the player's living units
 * with an inventory can take: the item's picture in a gold ring. A press sends the unit that suits the item to pick
 * it up, by the ordinary order a tap on the item gives; any hero goes before a unit that is not one. A longer hold
 * shows the item's name instead, and letting go after that sends nobody. The simulation names the items in its
 * frames a few times a second; they are looked through as often, and each frame only places what that left and
 * draws it.
 */
final class ItemPickupHud implements Disposable {
	/** The ring of the area spells, drawn in the gold of an item. */
	static final String RING = "ReplaceableTextures\\Selection\\SpellAreaOfEffect_Basic.blp";
	private static final Color GOLD = new Color(1f, 0.84f, 0.35f, 1f);
	/** The dark disc under the picture stops here, and the picture is cut to a circle of the next, in diameters. */
	private static final float DISC = 0.44f;
	private static final float ICON = 0.40f;
	/** How much of the icon's picture the round cut takes, so that the icon's own border is left out. */
	private static final float ICON_USED = 0.44f;
	private static final int FAN_SEGMENTS = 20;
	static final int MAX_BUTTONS = 5;
	private static final int MAX_ITEMS = 12;
	private static final int MAX_UNITS = 16;
	/** Items on the screen that are weighed by their nearness to its middle; the nearest few of them get a button. */
	private static final int SCAN_MAX = 64;
	private static final long SCAN_MILLIS = 150;
	/** Of the unit's bars: how high over its feet they hang, in map units (a hero's composed bar stands well over the head). */
	private static final float UNIT_HEIGHT = 190f;
	private static final float HIT_SCALE = 1.2f;

	private final MeleeUI ui;
	private final ItemPickupLayout layout = new ItemPickupLayout(MAX_BUTTONS);
	private boolean loaded;
	private Texture ring;
	private Texture disc;
	private BitmapFont font;
	private BitmapFont nameFont;
	private final GlyphLayout glyphs = new GlyphLayout();
	private final float[] fan = new float[FAN_SEGMENTS * 20];
	private final float[] fanCos = new float[FAN_SEGMENTS + 1];
	private final float[] fanSin = new float[FAN_SEGMENTS + 1];
	private final float[] bounds = new float[4];
	private final float[] ringBox = new float[3];
	private final Vector2 point = new Vector2();
	private final Vector3 world = new Vector3();

	// What the last look at the game found.
	private final int[] itemHandle = new int[MAX_ITEMS];
	private final int[] itemSerial = new int[MAX_ITEMS];
	private final float[] itemX = new float[MAX_ITEMS];
	private final float[] itemY = new float[MAX_ITEMS];
	private final float[] itemZ = new float[MAX_ITEMS];
	private final Texture[] itemIcon = new Texture[MAX_ITEMS];
	private final War3ID[] itemType = new War3ID[MAX_ITEMS];
	private final String[] itemName = new String[MAX_ITEMS];
	private int itemCount;
	private final float[] unitX = new float[MAX_UNITS];
	private final float[] unitY = new float[MAX_UNITS];
	private final float[] unitZ = new float[MAX_UNITS];
	private int unitCount;
	private long lastScan;
	private int scannedVersion;
	private final Map<War3ID, Texture> icons = new HashMap<>();

	// The frame's own working places.
	private final float[] itemScreenX = new float[MAX_ITEMS];
	private final float[] itemScreenY = new float[MAX_ITEMS];
	private final float[] unitScreenX = new float[MAX_UNITS];
	private final float[] unitScreenTop = new float[MAX_UNITS];
	private final float[] scanDistance = new float[SCAN_MAX];
	private final int[] scanItems = new int[SCAN_MAX];
	private float diameter;
	private static final int REPLACE_FRAMES = 8;
	private double placedSignature;
	private int placedScans = -1;
	private int placedFrame;
	/** How many looks at the game were made; the places of the buttons are made again after each. */
	private int scans;
	private final float[] buttonX = new float[MAX_BUTTONS];
	private final float[] buttonY = new float[MAX_BUTTONS];
	private final float[] buttonShade = new float[MAX_BUTTONS];
	private static final float PRESSED_SHADE = 0.7f;
	private static final int CELL = 12;
	private static final int CACHE = 512;
	private static final int CACHE_FRAMES = 30;
	private final long[] cacheKey = new long[CACHE];
	private final int[] cacheFrame = new int[CACHE];
	private final boolean[] cacheValue = new boolean[CACHE];
	private int frame;
	private final ItemPickupLayout.Blocker blocker = this::blocked;

	private int pointerId = -1;
	private int pressedHandle;
	private boolean pressCancelled;
	/** When the frame first saw the finger down, or 0 before that. */
	private long pressedSince;
	/** The name on the screen while the finger stays, or null: a finger that has seen it takes nothing. */
	private String heldName;
	private final float[] nameBox = new float[2];

	ItemPickupHud(final MeleeUI ui) {
		this.ui = ui;
		for (int i = 0; i <= FAN_SEGMENTS; i++) {
			final double angle = (2 * Math.PI * i) / FAN_SEGMENTS;
			this.fanCos[i] = (float) Math.cos(angle);
			this.fanSin[i] = (float) Math.sin(angle);
		}
	}

	private void load() {
		if (this.loaded) {
			return;
		}
		this.loaded = true;
		final Pixmap discMap = new Pixmap(128, 128, Pixmap.Format.RGBA8888);
		discMap.setColor(Color.WHITE);
		discMap.fillCircle(64, 64, 63);
		this.disc = new Texture(discMap);
		this.disc.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
		discMap.dispose();
		this.ring = this.ui.rootFrame.loadTexture(RING, false);
		this.font = this.ui.rootFrame.generateFont(0.011f);
		this.nameFont = this.ui.rootFrame.generateFont(0.013f);
	}

	@Override
	public void dispose() {
		if (this.disc != null) {
			this.disc.dispose();
			this.disc = null;
		}
		this.loaded = false;
	}

	// ---- looking at the game

	/** Looks at the game now and then, while the buttons are shown; clears them while they are not. */
	void update(final long now, final boolean shown) {
		if (!shown) {
			this.itemCount = 0;
			this.layout.size = 0;
			this.scans++;
			this.lastScan = 0;
			cancelPress();
			return;
		}
		hold(now, this.ui.arenaSettings().buttonHoldMs());
		final ItemPickupModel model = this.ui.commands.frames().current().itemPickup;
		if ((model.version == this.scannedVersion) && ((now - this.lastScan) < SCAN_MILLIS)) {
			return;
		}
		this.lastScan = now;
		this.scannedVersion = model.version;
		scan(model);
	}

	/** Once the finger has stayed on the button this long, the item's name comes up. */
	void hold(final long now, final long holdMillis) {
		if ((this.pointerId == -1) || this.pressCancelled || (this.heldName != null)) {
			return;
		}
		if (this.pressedSince == 0) {
			this.pressedSince = now;
		}
		else if ((now - this.pressedSince) >= holdMillis) {
			final int button = pressedButton();
			if (button != -1) {
				this.heldName = nameOf(this.layout.lead[button]);
			}
		}
	}

	private String nameOf(final int item) {
		if (this.itemName[item] != null) {
			return ArenaRecipes.plain(this.itemName[item]);
		}
		final ItemUI itemUI = this.ui.war3MapViewer.getAbilityDataUI().getItemUI(this.itemType[item]);
		return itemUI == null ? null : ArenaRecipes.plain(itemUI.getName());
	}

	/** The button of the item the finger came down on, or -1 when it has none any more. */
	private int pressedButton() {
		for (int b = 0; b < this.layout.size; b++) {
			if (this.itemHandle[this.layout.lead[b]] == this.pressedHandle) {
				return b;
			}
		}
		return -1;
	}

	private void scan(final ItemPickupModel model) {
		this.scans++;
		this.itemCount = 0;
		this.unitCount = 0;
		if ((model.itemCount == 0) || !this.ui.touchScrollBounds(this.bounds)) {
			return;
		}
		final float reach = Math.max(this.diameter, Gdx.graphics.getHeight() * 0.1f);
		final CSimulation simulation = this.ui.war3MapViewer.simulation;
		final CPlayerFogOfWar fog = this.ui.war3MapViewer.getFogOfWar();
		int found = 0;
		for (int i = 0; (i < model.itemCount) && (found < this.scanItems.length); i++) {
			final float x = model.itemPlace[i * 3];
			final float y = model.itemPlace[(i * 3) + 1];
			if (!fog.isVisible(simulation, simulation.getPathingGrid(), x, y)) {
				continue;
			}
			project(x, y, heightOf(model.itemPlace, i));
			final float sx = this.point.x;
			final float sy = this.point.y;
			if ((sx < (this.bounds[0] - reach)) || (sx > (this.bounds[2] + reach)) || (sy < this.bounds[1])
					|| (sy > this.bounds[3])) {
				continue;
			}
			final float cx = (this.bounds[0] + this.bounds[2]) / 2;
			final float cy = (this.bounds[1] + this.bounds[3]) / 2;
			final float d = ((sx - cx) * (sx - cx)) + ((sy - cy) * (sy - cy));
			int at = found++;
			while ((at > 0) && (this.scanDistance[at - 1] > d)) {
				this.scanDistance[at] = this.scanDistance[at - 1];
				this.scanItems[at] = this.scanItems[at - 1];
				at--;
			}
			this.scanDistance[at] = d;
			this.scanItems[at] = i;
		}
		this.itemCount = Math.min(found, MAX_ITEMS);
		for (int at = 0; at < this.itemCount; at++) {
			final int item = this.scanItems[at];
			this.itemHandle[at] = model.itemHandle[item];
			this.itemSerial[at] = model.itemSerial[item];
			this.itemX[at] = model.itemPlace[item * 3];
			this.itemY[at] = model.itemPlace[(item * 3) + 1];
			this.itemZ[at] = heightOf(model.itemPlace, item);
			this.itemIcon[at] = iconOf(model.itemType[item]);
			this.itemType[at] = model.itemType[item];
			this.itemName[at] = model.itemName[item];
		}
		if (this.itemCount == 0) {
			return;
		}
		for (int unit = 0; (unit < model.unitCount) && (this.unitCount < MAX_UNITS); unit++) {
			final float x = model.unitPlace[unit * 3];
			final float y = model.unitPlace[(unit * 3) + 1];
			for (int i = 0; i < this.itemCount; i++) {
				final float dx = x - this.itemX[i];
				final float dy = y - this.itemY[i];
				if (((dx * dx) + (dy * dy)) < (ItemPickupModel.UNIT_NEAR * ItemPickupModel.UNIT_NEAR)) {
					final int at = this.unitCount++;
					this.unitX[at] = x;
					this.unitY[at] = y;
					this.unitZ[at] = heightOf(model.unitPlace, unit);
					break;
				}
			}
		}
	}

	private float heightOf(final float[] places, final int index) {
		return this.ui.war3MapViewer.getFlyHeightBase(false, places[index * 3], places[(index * 3) + 1])
				+ places[(index * 3) + 2];
	}

	private Texture iconOf(final War3ID typeId) {
		if (this.icons.containsKey(typeId)) {
			return this.icons.get(typeId);
		}
		final ItemUI itemUI = this.ui.war3MapViewer.getAbilityDataUI().getItemUI(typeId);
		final Texture icon = (itemUI == null) || (itemUI.getIconUI() == null) ? null : itemUI.getIconUI().getIcon();
		this.icons.put(typeId, icon);
		return icon;
	}

	private void project(final float x, final float y, final float z) {
		this.world.set(x, y, z);
		this.ui.war3MapViewer.worldScene.camera.worldToScreen(this.point, this.world);
	}

	// ---- the frame

	/** The diameter of a button, in screen pixels. */
	private float diameterFor(final float screenHeight) {
		return Math.max(56f, Math.min(150f, screenHeight * 0.1f)) * this.ui.chosenSize();
	}

	/** Places the buttons for this frame; false when there is none to show. */
	private boolean place() {
		if ((this.itemCount == 0) || !this.ui.touchScrollBounds(this.bounds)) {
			this.layout.size = 0;
			this.placedScans = -1;
			return false;
		}
		this.diameter = diameterFor(Gdx.graphics.getHeight());
		for (int i = 0; i < this.itemCount; i++) {
			project(this.itemX[i], this.itemY[i], this.itemZ[i]);
			this.itemScreenX[i] = this.point.x;
			this.itemScreenY[i] = this.point.y;
		}
		// Nothing on screen moved since the last frame's places: they stand, with a look again every few frames.
		double signature = this.diameter + this.bounds[0] + this.bounds[1] + this.bounds[2] + this.bounds[3];
		for (int i = 0; i < this.itemCount; i++) {
			signature = (signature * 1.000003) + this.itemScreenX[i] + (3 * this.itemScreenY[i]);
		}
		if ((signature == this.placedSignature) && (this.scans == this.placedScans)
				&& ((this.frame - this.placedFrame) < REPLACE_FRAMES)) {
			return this.layout.size > 0;
		}
		// The bars of the units are looked at only when the places are made: a unit that walks a little does not move a
		// button.
		for (int i = 0; i < this.unitCount; i++) {
			project(this.unitX[i], this.unitY[i], this.unitZ[i] + UNIT_HEIGHT);
			this.unitScreenX[i] = this.point.x;
			this.unitScreenTop[i] = this.point.y;
		}
		this.placedSignature = signature;
		this.placedScans = this.scans;
		this.placedFrame = this.frame;
		// Under the top bars of the interface, which the bars of the units also keep out of.
		final float top = this.bounds[1] + (Gdx.graphics.getHeight() * 0.06f);
		final float side = HudScreen.sideShare(this.ui.uiViewport) * this.ui.uiViewport.getScreenWidth();
		this.layout.place(this.itemScreenX, this.itemScreenY, this.itemCount, this.diameter, this.bounds[0] + side, top,
				this.bounds[2] - side, this.bounds[3], (this.bounds[0] + this.bounds[2]) / 2,
				(this.bounds[1] + this.bounds[3]) / 2, this.blocker);
		return this.layout.size > 0;
	}

	/** Whether a button of this size at the point would sit on the interface, on the stick or on a unit's bar. */
	private boolean blocked(final float cx, final float cy, final float radius) {
		for (int i = 0; i < this.unitCount; i++) {
			final float halfWidth = this.diameter * 0.75f;
			final float barTop = this.unitScreenTop[i] - (this.diameter * 0.7f);
			final float barBottom = this.unitScreenTop[i] + (this.diameter * 0.25f);
			final float nearX = Math.max(this.unitScreenX[i] - halfWidth, Math.min(cx, this.unitScreenX[i] + halfWidth));
			final float nearY = Math.max(barTop, Math.min(cy, barBottom));
			final float dx = cx - nearX;
			final float dy = cy - nearY;
			if (((dx * dx) + (dy * dy)) < (radius * radius)) {
				return true;
			}
		}
		if (this.ui.touchRing(this.ringBox)) {
			final float dx = cx - this.ringBox[0];
			final float dy = cy - this.ringBox[1];
			final float reach = this.ringBox[2] + radius;
			if (((dx * dx) + (dy * dy)) < (reach * reach)) {
				return true;
			}
		}
		final float edge = radius * 0.8f;
		return overInterface(cx, cy) || overInterface(cx - edge, cy) || overInterface(cx + edge, cy)
				|| overInterface(cx, cy - edge) || overInterface(cx, cy + edge);
	}

	/**
	 * Whether the point is on the interface. The answer walks the interface's frames, so it is kept for the cell of the
	 * screen that holds the point and for a short while: the interface does not move under the buttons.
	 */
	private boolean overInterface(final float x, final float y) {
		final int cellX = (int) Math.floor(x / CELL);
		final int cellY = (int) Math.floor(y / CELL);
		final int slot = ((cellX * 73856093) ^ (cellY * 19349663)) & (CACHE - 1);
		final long key = (((long) cellX) << 32) ^ (cellY & 0xffffffffL);
		if ((this.cacheKey[slot] == key) && ((this.frame - this.cacheFrame[slot]) < CACHE_FRAMES)) {
			return this.cacheValue[slot];
		}
		final int px = Math.round((cellX + 0.5f) * CELL);
		final int py = Math.round((cellY + 0.5f) * CELL);
		final boolean over = this.ui.isOverInterface(px, py) || this.ui.isOverArena(px, py);
		this.cacheKey[slot] = key;
		this.cacheFrame[slot] = this.frame;
		this.cacheValue[slot] = over;
		return over;
	}

	void render(final SpriteBatch batch) {
		load();
		this.frame++;
		if (!place()) {
			return;
		}
		final ExtendViewport viewport = this.ui.uiViewport;
		final float stretch = (float) viewport.getWorldWidth() / Math.max(1, viewport.getScreenWidth());
		final float pixel = (float) viewport.getWorldHeight() / Math.max(1, viewport.getScreenHeight());
		final float rx = this.diameter * 0.5f * stretch;
		final float ry = this.diameter * 0.5f * pixel;
		final int size = this.layout.size;
		for (int b = 0; b < size; b++) {
			this.point.set(this.layout.x[b], this.layout.y[b]);
			viewport.unproject(this.point);
			this.buttonX[b] = this.point.x;
			this.buttonY[b] = this.point.y;
			final int item = this.layout.lead[b];
			final boolean pressed = (this.pointerId != -1) && !this.pressCancelled
					&& (this.itemHandle[item] == this.pressedHandle);
			this.buttonShade[b] = pressed ? PRESSED_SHADE : 1f;
		}
		// One kind of picture at a time: every change of texture ends a batch.
		for (int b = 0; b < size; b++) {
			final float cx = this.buttonX[b];
			final float cy = this.buttonY[b];
			batch.setColor(0f, 0f, 0f, 0.8f * this.buttonShade[b]);
			batch.draw(this.disc, cx - (rx * 2 * DISC), cy - (ry * 2 * DISC), rx * 4 * DISC, ry * 4 * DISC);
		}
		for (int b = 0; b < size; b++) {
			final Texture icon = this.itemIcon[this.layout.lead[b]];
			if (icon == null) {
				continue;
			}
			final float shade = this.buttonShade[b];
			fillIconFan(this.buttonX[b], this.buttonY[b], rx * 2 * ICON, ry * 2 * ICON,
					Color.toFloatBits(shade, shade, shade, 1f));
			batch.draw(icon, this.fan, 0, this.fan.length);
		}
		if (this.ring != null) {
			for (int b = 0; b < size; b++) {
				final float shade = this.buttonShade[b];
				batch.setColor(GOLD.r * shade, GOLD.g * shade, GOLD.b * shade, 1f);
				// The picture is half see-through: twice over it holds its gold on grass and on dark ground alike.
				batch.draw(this.ring, this.buttonX[b] - rx, this.buttonY[b] - ry, 2 * rx, 2 * ry);
				batch.draw(this.ring, this.buttonX[b] - rx, this.buttonY[b] - ry, 2 * rx, 2 * ry);
			}
		}
		for (int b = 0; b < size; b++) {
			if (this.layout.count[b] > 1) {
				drawCount(batch, this.buttonX[b], this.buttonY[b], rx, ry, stretch / pixel, this.layout.count[b]);
			}
		}
		if ((this.heldName != null) && !this.pressCancelled) {
			final int button = pressedButton();
			if (button != -1) {
				drawName(batch, button, stretch, pixel);
			}
		}
		batch.setColor(Color.WHITE);
	}

	/** The held item's name on a dark ground by its button, whole on the screen. */
	private void drawName(final SpriteBatch batch, final int button, final float stretch, final float pixel) {
		final float side = HudScreen.sideShare(this.ui.uiViewport) * this.ui.uiViewport.getScreenWidth();
		final float left = this.bounds[0] + side;
		final float right = this.bounds[2] - side;
		final float pad = this.nameFont.getLineHeight() * 0.4f;
		this.glyphs.setText(this.nameFont, this.heldName);
		final float widest = ((right - left) * stretch) - (2 * pad);
		if (this.glyphs.width > widest) {
			LineBreaks.setWrapped(this.glyphs, this.nameFont, this.heldName, Color.WHITE, widest, Align.left);
		}
		final float width = Math.min(widest, this.glyphs.width) + (2 * pad);
		final float height = this.glyphs.height + (2 * pad);
		placeName(this.nameBox, this.layout.x[button], this.layout.y[button], this.diameter / 2, width / stretch,
				height / pixel, left, this.bounds[1], right);
		this.point.set(this.nameBox[0], this.nameBox[1]);
		this.ui.uiViewport.unproject(this.point);
		batch.setColor(0f, 0f, 0f, 0.85f);
		// The middle of the disc is plain white.
		batch.draw(this.disc, this.point.x, this.point.y - height, width, height, 0.4f, 0.4f, 0.6f, 0.6f);
		this.nameFont.setColor(Color.WHITE);
		this.nameFont.draw(batch, this.glyphs, this.point.x + pad, this.point.y - pad);
	}

	/**
	 * The upper left corner of a name of this size, in screen pixels with y down: over the button where the finger does
	 * not cover it, under it where the screen ends above, and never past a side.
	 */
	static void placeName(final float[] out, final float buttonX, final float buttonY, final float radius,
			final float width, final float height, final float left, final float top, final float right) {
		final float gap = radius * 0.3f;
		out[0] = Math.max(left, Math.min(right - width, buttonX - (width / 2)));
		final float above = buttonY - radius - gap - height;
		out[1] = above >= top ? above : buttonY + radius + gap;
	}

	/** The icon's picture cut to a circle of the radii: a fan of quads whose last two corners meet. */
	private void fillIconFan(final float cx, final float cy, final float radiusX, final float radiusY,
			final float colorBits) {
		for (int i = 0; i < FAN_SEGMENTS; i++) {
			int at = i * 20;
			at = fanVertex(at, cx, cy, colorBits, 0.5f, 0.5f);
			at = fanVertex(at, cx + (this.fanCos[i] * radiusX), cy + (this.fanSin[i] * radiusY), colorBits,
					0.5f + (this.fanCos[i] * ICON_USED), 0.5f - (this.fanSin[i] * ICON_USED));
			at = fanVertex(at, cx + (this.fanCos[i + 1] * radiusX), cy + (this.fanSin[i + 1] * radiusY), colorBits,
					0.5f + (this.fanCos[i + 1] * ICON_USED), 0.5f - (this.fanSin[i + 1] * ICON_USED));
			fanVertex(at, cx + (this.fanCos[i + 1] * radiusX), cy + (this.fanSin[i + 1] * radiusY), colorBits,
					0.5f + (this.fanCos[i + 1] * ICON_USED), 0.5f - (this.fanSin[i + 1] * ICON_USED));
		}
	}

	private int fanVertex(final int at, final float x, final float y, final float colorBits, final float u,
			final float v) {
		this.fan[at] = x;
		this.fan[at + 1] = y;
		this.fan[at + 2] = colorBits;
		this.fan[at + 3] = u;
		this.fan[at + 4] = v;
		return at + 5;
	}

	/** How many items share the button: a small dark disc at its lower right edge with the number in gold. */
	private void drawCount(final SpriteBatch batch, final float cx, final float cy, final float rx, final float ry,
			final float widen, final int count) {
		final float badge = ry * 0.9f;
		final float bx = cx + (rx * 0.62f);
		final float by = cy - (ry * 0.95f);
		batch.setColor(0f, 0f, 0f, 0.85f);
		batch.draw(this.disc, bx - (badge / 2 * widen), by, badge * widen, badge);
		if (this.font != null) {
			this.glyphs.setText(this.font, Integer.toString(count), GOLD, 0, 1, false);
			this.font.draw(batch, this.glyphs, bx - (this.glyphs.width / 2), by + (badge / 2) + (this.glyphs.height / 2));
		}
	}


	// ---- the finger

	/**
	 * A finger in window pixels with y down.
	 *
	 * @return whether a button takes it: a press on one, and every event of that finger after
	 */
	boolean pointer(final PointerEvent.Action action, final int pointer, final float x, final float y) {
		switch (action) {
		case DOWN: {
			if ((this.pointerId != -1) || (this.layout.size == 0) || (this.diameter <= 0)) {
				return false;
			}
			final int button = this.layout.buttonAt(x, y, this.diameter * HIT_SCALE);
			if (button < 0) {
				return false;
			}
			this.pointerId = pointer;
			this.pressedHandle = this.itemHandle[this.layout.lead[button]];
			this.pressCancelled = false;
			this.pressedSince = 0;
			this.heldName = null;
			return true;
		}
		case MOVE: {
			if (pointer != this.pointerId) {
				return false;
			}
			final int button = this.layout.buttonAt(x, y, this.diameter * HIT_SCALE * 1.4f);
			if ((button < 0) || (this.itemHandle[this.layout.lead[button]] != this.pressedHandle)) {
				this.pressCancelled = true;
			}
			return true;
		}
		case UP: {
			if (pointer != this.pointerId) {
				return false;
			}
			final boolean pick = !this.pressCancelled && (this.heldName == null);
			final int handle = this.pressedHandle;
			cancelPress();
			if (pick) {
				this.ui.war3MapViewer.whileSimulationHeld(PerfStats.Micro.HOLD_TOUCH, PerfStats.Count.HOLDS_TOUCH,
						() -> pickUp(handle));
			}
			return true;
		}
		case CANCEL: {
			if (pointer != this.pointerId) {
				return false;
			}
			cancelPress();
			return true;
		}
		default:
			return false;
		}
	}

	private void cancelPress() {
		this.pointerId = -1;
		this.pressCancelled = false;
		this.heldName = null;
	}

	/** Sends the unit that suits the item to pick it up; the simulation is held. */
	private void pickUp(final int itemHandle) {
		final CSimulation simulation = this.ui.war3MapViewer.simulation;
		CItem item = null;
		for (int i = 0; i < this.itemCount; i++) {
			if (this.itemHandle[i] == itemHandle) {
				final CWidget widget = simulation.getWidget(itemHandle);
				// a handle is given again to a later widget
				if ((widget instanceof CItem) && (widget.getCreationSerial() == this.itemSerial[i])) {
					item = (CItem) widget;
				}
				break;
			}
		}
		if ((item == null) || item.isDead() || item.isRemoved() || item.isHidden() || (this.ui.unitOrderListener == null)) {
			return;
		}
		final int playerIndex = this.ui.localPlayer.getId();
		final List<CUnit> livingTakers = new ArrayList<>(4);
		ItemPickupModel.addLivingTakers(simulation, playerIndex, livingTakers);
		final List<CUnit> takers = new ArrayList<>(4);
		final List<CAbilityInventory> inventories = new ArrayList<>(4);
		final List<ItemPickupChooser.Candidate> candidates = new ArrayList<>(4);
		for (final CUnit taker : livingTakers) {
			final CAbilityInventory inventory = ItemPickupChooser.takingInventory(simulation, taker, playerIndex, item);
			if (inventory != null) {
				takers.add(taker);
				inventories.add(inventory);
				candidates.add(ItemPickupChooser.candidate(simulation, taker, inventory, item));
			}
		}
		final int chosen = ItemPickupChooser.choose(ItemPickupChooser.itemStats(simulation, item), candidates);
		if (chosen == -1) {
			return;
		}
		this.ui.unitOrderListener.issueTargetOrder(takers.get(chosen).getHandleId(),
				inventories.get(chosen).getHandleId(), OrderIds.smart, item.getHandleId(), false);
		final RenderItem peer = this.ui.war3MapViewer.getRenderPeer(item);
		if (peer != null) {
			this.ui.war3MapViewer.showTargetFeedback(peer);
		}
		final RenderUnit taker = this.ui.war3MapViewer.getRenderPeer(takers.get(chosen));
		if (taker != null) {
			answer(taker, this.ui.getSelectedUnit(), unit -> unit.soundset.yes
					.playUnitResponse(this.ui.war3MapViewer.worldScene.audioContext, unit), unit -> {
						this.ui.portraitTalk(unit.soundset.yes);
						this.ui.selectedSoundCount = 0;
					});
		}
	}

	/** The unit sent answers the order; the portrait speaks with it only when it shows that unit. */
	static <U> void answer(final U taker, final U shown, final Predicate<U> voice, final Consumer<U> portrait) {
		if (voice.test(taker) && (taker == shown)) {
			portrait.accept(taker);
		}
	}
}
