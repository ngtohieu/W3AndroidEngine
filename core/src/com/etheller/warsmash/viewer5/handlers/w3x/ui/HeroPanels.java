package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.LongSupplier;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.input.touch.TouchHudGeometry;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.AnchorDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.BackdropCornerFlags;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.datamodel.Vector4Definition;
import com.etheller.warsmash.parsers.fdf.frames.BackdropFrame;
import com.etheller.warsmash.parsers.fdf.frames.FilterModeTextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SingleStringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.HeroSystemsModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLayer.FilterMode;

/**
 * The windows of the selected hero, its talents, its equipment and its backpack, and the buttons beside its hero button that open them. A hero without
 * them has no button. What is shown is the frame's {@link HeroSystemsModel}; what is chosen or moved goes to the game
 * as an order.
 */
final class HeroPanels {
	enum Kind {
		TALENTS, EQUIPMENT, BACKPACK
	}

	private final Kind[] kinds = Kind.values();
	/** What the platform asks of anything a finger presses, and a little for the rounding of the frames. */
	private static final float FINGER_DP = 41;
	private static final float GAP = 0.004f;
	private static final float PAD = 0.016f;
	private static final float TITLE_WIDTH = 0.12f;
	/** Right and top of the usual console's minimap in design units. */
	private static final float MINIMAP_RIGHT = 0.15f;
	private static final float MINIMAP_TOP = 0.146f;
	private static final float DARK = 0.35f;
	private static final float DIM = 0.65f;
	private static final Color GOLD = new Color(0.99f, 0.827f, 0.0705f, 1);
	/** In the interface's units: less than a pixel. */
	private static final float SLACK = 0.1f;
	/** The least room of a place that has its name in it. */
	private static final float NAME_WIDTH = 0.062f;
	private static final long DOUBLE_TAP_NANOS = 400_000_000L;
	/** Column and row of each loadout slot around the hero, by the slots' numbers. */
	private final int[] aroundColumn = { 1, 2, 0, 1, 0, 2, 0, 2, 1 };
	private final int[] aroundRow = { 0, 0, 0, 2, 2, 2, 1, 1, 3 };
	private static final int BACKPACK_COLUMNS = 10;
	private static final int HERO = -4;
	private static final int CLOSE = -1;
	private static final int PREVIOUS = -2;
	private static final int NEXT = -3;

	private final MeleeUI ui;
	private final HeroPanelIcon[] buttons = new HeroPanelIcon[this.kinds.length];
	private boolean buttonsShown;
	private BackdropFrame window;
	private SingleStringFrame title;
	private SingleStringFrame info;
	private HeroPanelIcon close;
	private HeroPanelIcon previous;
	private HeroPanelIcon next;
	private final List<HeroPanelIcon> places = new ArrayList<>();
	private final List<HeroPanelIcon> labels = new ArrayList<>();
	private ArenaShopWindow.Backdrop art;
	private BitmapFont font;
	private BitmapFont smallFont;
	private HeroPanelIcon carriedPicture;
	/** The item that goes to the place that is tapped next, 0 for none. */
	private int carried;
	private int lastTapped;
	private long lastTap;
	private boolean dragging;
	private LongSupplier clock = System::nanoTime;
	private IntConsumer itemUser;
	private Kind open;
	private int page;
	private int pages;
	private int usedPlaces;
	private int usedLabels;
	private boolean tipsChanged;
	/** The number the line under the title tells, -1 for none yet. */
	private int infoNumber;
	private String lockedText;
	private String[] slotNames;
	private final float[] screen = new float[HudScreen.SIZE];
	private final float[] minimap = new float[2];
	private final float[] stick = new float[3];
	private final Vector2 stickEnd = new Vector2();
	/** Where the window may stand and what it is laid out for. */
	private final Rectangle room = new Rectangle();
	private final float[] laidOutFor = new float[8];
	private final float[] layout = new float[8];
	/** How many entries each row of the talents was laid out with. */
	private int[] laidOutEntries = new int[0];
	/** The hero the open window shows. */
	private int shownUnit;

	private final HeroPanelIcon.Listener listener = new HeroPanelIcon.Listener() {
		@Override
		public void clicked(final HeroPanelIcon icon, final int button) {
			HeroPanels.this.clicked(icon, button);
		}

		@Override
		public void dragged(final HeroPanelIcon icon, final float x, final float y) {
			HeroPanels.this.dragged(icon, x, y);
		}
	};

	HeroPanels(final MeleeUI ui) {
		this.ui = ui;
		this.itemUser = slot -> ui.commands.useItem(slot);
	}

	void create() {
		final GameUI root = this.ui.rootFrame;
		this.font = root.generateFont(0.013f);
		this.smallFont = root.generateFont(0.0095f);
		this.art = new ArenaShopWindow.Backdrop(skinned("ToolTipBackground", ArenaShopWindow.MENU_BACKGROUND), x(0.006f),
				x(0.036f), x(0.002f), skinned("ToolTipBorder", ArenaShopWindow.MENU_BORDER), true);
		final float inset = x(0.006f);
		this.window = new BackdropFrame("SmashHeroPanel", root, false, true,
				skinned("EscMenuBackground", ArenaShopWindow.MENU_BACKGROUND), EnumSet.allOf(BackdropCornerFlags.class),
				x(0.024f), x(0.128f), new Vector4Definition(inset, inset, inset, inset),
				skinned("EscMenuBorder", ArenaShopWindow.MENU_BORDER), false);
		root.add(this.window);
		this.title = line("SmashHeroPanelTitle", GOLD);
		this.info = line("SmashHeroPanelInfo", Color.WHITE);
		this.close = icon("SmashHeroPanelClose", this.window, this.art, CLOSE);
		final Texture cross = root.loadTexture(ArenaShopWindow.CLOSE, false);
		this.close.setPicture(cross, 1);
		this.close.setLabel(cross == null ? "X" : null);
		this.previous = icon("SmashHeroPanelPrevious", this.window, this.art, PREVIOUS);
		this.previous.setLabel("<");
		this.next = icon("SmashHeroPanelNext", this.window, this.art, NEXT);
		this.next.setLabel(">");
		for (final HeroPanelIcon control : new HeroPanelIcon[] { this.close, this.previous, this.next }) {
			this.window.add(control);
		}
		this.carriedPicture = icon("SmashHeroPanelCarried", this.window, null, 0);
		this.carriedPicture.setVisible(false);
		readSlotNames();
		this.window.setVisible(false);
		for (final Kind kind : this.kinds) {
			final HeroPanelIcon button = icon("SmashHeroPanelButton" + kind.ordinal(), this.ui.heroBar, this.art,
					kind.ordinal());
			button.setTip(titleOf(kind), "");
			button.setVisible(false);
			this.ui.heroBar.add(button);
			this.buttons[kind.ordinal()] = button;
		}
	}

	private Texture skinned(final String field, final String fallback) {
		final Texture texture = this.ui.rootFrame.loadTexture(this.ui.rootFrame.trySkinField(field), false);
		return texture != null ? texture : this.ui.rootFrame.loadTexture(fallback, false);
	}

	private SingleStringFrame line(final String name, final Color color) {
		final SingleStringFrame text = new SingleStringFrame(name, this.window, color, TextJustify.LEFT,
				TextJustify.MIDDLE, this.font);
		this.window.add(text);
		return text;
	}

	private HeroPanelIcon icon(final String name, final UIFrame parent, final ArenaShopWindow.Backdrop art,
			final int place) {
		return icon(name, parent, art, place, this.font);
	}

	private HeroPanelIcon icon(final String name, final UIFrame parent, final ArenaShopWindow.Backdrop art,
			final int place, final BitmapFont labelFont) {
		final GameUI root = this.ui.rootFrame;
		final FilterModeTextureFrame highlight = new FilterModeTextureFrame(name + "Highlight", root, true, null);
		highlight.setFilterMode(FilterMode.ADDALPHA);
		highlight.setTexture("CommandButtonActiveHighlight", root);
		final TextureFrame numberBack = new TextureFrame(name + "NumberOverlay", root, true, null);
		numberBack.setTexture("CommandButtonNumberOverlay", root);
		final HeroPanelIcon icon = new HeroPanelIcon(name, parent, this.listener, art, highlight, numberBack,
				new SingleStringFrame(name + "Number", root, Color.WHITE, TextJustify.CENTER, TextJustify.MIDDLE,
						this.font),
				new SingleStringFrame(name + "Label", root, new Color(GOLD), TextJustify.CENTER, TextJustify.MIDDLE,
						labelFont));
		icon.place = place;
		return icon;
	}

	private String titleOf(final Kind kind) {
		final GameUI root = this.ui.rootFrame;
		return kind == Kind.TALENTS ? root.smashString("SMASH_HERO_TALENTS", "Talents")
				: kind == Kind.EQUIPMENT ? root.smashString("SMASH_HERO_EQUIPMENT", "Equipment")
						: root.smashString("SMASH_HERO_BACKPACK", "Backpack");
	}

	UIFrame getFrame() {
		return this.window;
	}

	boolean isVisible() {
		return this.open != null;
	}

	boolean contains(final float uiX, final float uiY) {
		return isVisible() && this.window.getRenderBounds().contains(uiX, uiY);
	}

	void close() {
		this.open = null;
		putDown();
		this.window.setVisible(false);
		this.ui.input.endTouchHover();
	}

	/** Turns the pages as the wheel turns, positive for later ones; false when the point is not on the window. */
	boolean scroll(final float uiX, final float uiY, final int rows) {
		if (!contains(uiX, uiY)) {
			return false;
		}
		turn(Integer.signum(rows));
		return true;
	}

	private void turn(final int by) {
		this.page = Math.max(0, Math.min(this.pages - 1, this.page + by));
		show(model());
	}

	private HeroSystemsModel model() {
		return this.ui.commands.frameState(false).heroSystems;
	}

	private static boolean has(final HeroSystemsModel model, final Kind kind) {
		return kind == Kind.TALENTS ? model.talentTiers > 0
				: kind == Kind.EQUIPMENT ? model.equipmentPlaces > 0 : model.backpackPlaces > 0;
	}

	/** Every frame of the interface. */
	void update() {
		final HeroSystemsModel model = model();
		final boolean any = (model.unit != 0) && (model.unit == this.ui.shownHandle());
		if (any) {
			this.buttonsShown = true;
			placeButtons(model);
		}
		else if (this.buttonsShown) {
			this.buttonsShown = false;
			for (final HeroPanelIcon button : this.buttons) {
				button.setVisible(false);
			}
		}
		if ((this.open != null) && (!any || !has(model, this.open))) {
			close();
		}
		if (isVisible()) {
			if (model.unit != this.shownUnit) {
				beginWith(model);
			}
			show(model);
		}
	}

	/** Shows the hero from the page that matters, with nothing of another one taken up. */
	private void beginWith(final HeroSystemsModel model) {
		this.shownUnit = model.unit;
		this.page = -1;
		putDown();
	}

	// ---- places

	private float x(final float design) {
		return GameUI.convertX(this.ui.uiViewport, design);
	}

	private float y(final float design) {
		return GameUI.convertY(this.ui.uiViewport, design);
	}

	/** The side of everything that is pressed: a hero button's, or what a finger needs where that is more. */
	private float iconSize() {
		final Viewport viewport = this.ui.uiViewport;
		return Math.max(y(TouchHudGeometry.HERO_BUTTON_SIZE),
				(FINGER_DP * Gdx.graphics.getDensity() * viewport.getWorldHeight()) / Gdx.graphics.getHeight());
	}

	private void placeButtons(final HeroSystemsModel model) {
		HudScreen.bounds(this.ui.uiViewport, this.ui.war3MapViewer.isPackageInterface(), this.screen);
		final HeroBarIcon hero = this.ui.groups.getHeroBarIconOf(model.unit);
		final float size = iconSize();
		float at;
		float top;
		final boolean fromRight;
		if (hero != null) {
			final Rectangle place = hero.getRenderBounds();
			fromRight = place.x > x((this.screen[7] + this.screen[8]) / 2);
			at = fromRight ? place.x - x(GAP) - size : place.x + place.width + x(GAP);
			top = place.y + place.height;
		}
		else {
			// The bar of the teams shows this hero instead; its buttons hang under that, beside the other heroes'.
			fromRight = false;
			at = x(this.screen[7] + GAP) + y(TouchHudGeometry.HERO_BUTTON_SIZE);
			final float limit = (float) this.ui.arenaTopLimit();
			top = Float.isNaN(limit) ? y(this.screen[4]) : Math.min(y(this.screen[4]), limit - y(GAP));
			if (this.ui.touchRing(this.stick)) {
				this.stickEnd.set(this.stick[0] + this.stick[2], this.stick[1] - this.stick[2]);
				this.ui.uiViewport.unproject(this.stickEnd);
				if ((top - size) < this.stickEnd.y) {
					at = Math.max(at, this.stickEnd.x + x(GAP));
				}
			}
		}
		for (final Kind kind : this.kinds) {
			final HeroPanelIcon button = this.buttons[kind.ordinal()];
			final boolean shown = has(model, kind);
			if (button.isVisible() != shown) {
				button.setVisible(shown);
			}
			if (!shown) {
				continue;
			}
			button.setPicture(
					this.ui.commands.icon(kind == Kind.TALENTS ? model.talentIcon
							: kind == Kind.EQUIPMENT ? model.equipmentIcon : model.backpackIcon),
					1);
			button.setNumber(kind == Kind.TALENTS ? model.talentPoints : 0);
			final Rectangle bounds = button.getRenderBounds();
			if ((Math.abs(bounds.x - at) > SLACK) || (Math.abs((bounds.y + bounds.height) - top) > SLACK)
					|| (Math.abs(bounds.width - size) > SLACK)) {
				button.setSize(size, size);
				button.clearFramePointAssignments();
				button.addSetPoint(new SetPoint(FramePoint.BOTTOMLEFT, this.ui.rootFrame, FramePoint.BOTTOMLEFT,
						at - rootLeft(), (top - size) - rootBottom()));
				button.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
			}
			at += fromRight ? -(size + x(GAP)) : size + x(GAP);
		}
	}

	private float rootLeft() {
		return this.ui.rootFrame.getRenderBounds().x;
	}

	private float rootBottom() {
		return this.ui.rootFrame.getRenderBounds().y;
	}

	/** The room for a window of the height: over the minimap, or beside it where there is not enough of it. */
	private void findRoom(final float height) {
		HudScreen.bounds(this.ui.uiViewport, this.ui.war3MapViewer.isPackageInterface(), this.screen);
		if (!this.ui.arenaMinimapFrame(this.minimap)) {
			this.minimap[0] = MINIMAP_RIGHT;
			this.minimap[1] = MINIMAP_TOP;
		}
		final float left = x(this.screen[7] + GAP);
		final float right = x(this.screen[8] - GAP);
		final float top = y(this.screen[6] - GAP);
		final float overMinimap = y(this.minimap[1] + GAP);
		this.room.set(left, overMinimap, right - left, top - overMinimap);
		final float under = y(this.screen[5] + GAP);
		if ((this.room.height < height) && ((top - under) > this.room.height)) {
			final float beside = x(this.minimap[0] + GAP);
			this.room.set(beside, under, right - beside, top - under);
		}
	}

	/** Puts the window of this size in the middle of its room, the title and the controls at its top. */
	private void placeWindow(final float width, final float height, final float size) {
		final float left = Math.max(this.room.x,
				Math.min((this.room.x + this.room.width) - width, x(TouchHudGeometry.DESIGN_WIDTH / 2) - (width / 2)));
		final float bottom = this.room.y + ((this.room.height - height) / 2);
		this.window.setWidth(width);
		this.window.setHeight(height);
		this.window.clearFramePointAssignments();
		this.window.addAnchor(new AnchorDefinition(FramePoint.BOTTOMLEFT, left - rootLeft(), bottom - rootBottom()));
		float right = width - x(PAD) - size;
		put(this.close, right, y(PAD), size, size);
		this.previous.setVisible(this.pages > 1);
		this.next.setVisible(this.pages > 1);
		if (this.pages > 1) {
			right -= size + x(GAP);
			put(this.next, right, y(PAD), size, size);
			right -= size + x(GAP);
			put(this.previous, right, y(PAD), size, size);
			this.previous.setHighlighted(false);
		}
		for (final SingleStringFrame text : new SingleStringFrame[] { this.title, this.info }) {
			text.setWidth(right - x(PAD));
			text.setHeight(size / 2);
			text.clearFramePointAssignments();
			text.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.window, FramePoint.TOPLEFT, x(PAD),
					-(y(PAD) + (text == this.info ? size / 2 : 0))));
		}
	}

	/** Puts the button at a place in the window counted from its top left corner. */
	private void put(final HeroPanelIcon icon, final float left, final float top, final float width,
			final float height) {
		icon.setSize(width, height);
		icon.clearFramePointAssignments();
		icon.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.window, FramePoint.TOPLEFT, left, -top));
	}

	private HeroPanelIcon place(final int place, final Texture picture, final float light, final String name,
			final String tip) {
		if (this.usedPlaces == this.places.size()) {
			final HeroPanelIcon added = icon("SmashHeroPanelPlace" + this.usedPlaces, this.window, this.art, place, this.smallFont);
			this.places.add(added);
			this.window.add(added);
		}
		final HeroPanelIcon icon = this.places.get(this.usedPlaces++);
		icon.place = place;
		icon.setPicture(picture, light);
		icon.setVisible(true);
		this.tipsChanged |= icon.setTip(name, tip) && (this.ui.mouseOverUIFrame == icon);
		return icon;
	}

	private HeroPanelIcon label(final int number) {
		if (this.usedLabels == this.labels.size()) {
			final HeroPanelIcon added = icon("SmashHeroPanelLabel" + this.usedLabels, this.window, null, 0);
			this.labels.add(added);
			this.window.add(added);
		}
		final HeroPanelIcon icon = this.labels.get(this.usedLabels++);
		if (icon.place != number) {
			icon.place = number;
			icon.setLabel(Integer.toString(number));
		}
		icon.setVisible(true);
		return icon;
	}

	// ---- what the windows show

	private void show(final HeroSystemsModel model) {
		final int placesBefore = this.usedPlaces;
		final int labelsBefore = this.usedLabels;
		this.usedPlaces = 0;
		this.usedLabels = 0;
		this.tipsChanged = false;
		if (this.open == Kind.TALENTS) {
			showTalents(model);
		}
		else {
			if ((this.carried != 0) && (model.placeOf(this.carried) < 0)) {
				putDown();
			}
			if (this.open == Kind.EQUIPMENT) {
				showEquipment(model);
			}
			else {
				showBackpack(model);
			}
		}
		for (int i = this.usedPlaces; i < placesBefore; i++) {
			this.places.get(i).setVisible(false);
		}
		for (int i = this.usedLabels; i < labelsBefore; i++) {
			this.labels.get(i).setVisible(false);
		}
		if (this.tipsChanged) {
			this.ui.tooltips.reloadHoveredTooltip();
		}
	}

	/** Whether the window has to be laid out again for these numbers: the screen, its size and what it holds. */
	private boolean isLaidOutAnew(final float size, final int columns, final int rows) {
		final Viewport viewport = this.ui.uiViewport;
		this.ui.arenaMinimapFrame(this.minimap);
		this.layout[0] = this.open.ordinal();
		this.layout[1] = this.page;
		this.layout[2] = size;
		this.layout[3] = columns;
		this.layout[4] = rows;
		this.layout[5] = viewport.getWorldWidth();
		this.layout[6] = viewport.getWorldHeight();
		this.layout[7] = this.minimap[1];
		if (Arrays.equals(this.layout, this.laidOutFor)) {
			return false;
		}
		System.arraycopy(this.layout, 0, this.laidOutFor, 0, this.layout.length);
		return true;
	}

	private boolean hasRowsAsLaidOut(final HeroSystemsModel model) {
		boolean same = this.laidOutEntries.length == model.talentTiers;
		for (int tier = 0; same && (tier < model.talentTiers); tier++) {
			same = this.laidOutEntries[tier] == model.talentEntries[tier];
		}
		return same;
	}

	/** One row for each tier. */
	private void showTalents(final HeroSystemsModel model) {
		final float size = iconSize();
		final float step = size + y(GAP);
		final float number = size / 2;
		int columns = 1;
		for (int tier = 0; tier < model.talentTiers; tier++) {
			columns = Math.max(columns, model.talentEntries[tier]);
		}
		final float around = (2 * y(PAD)) + step;
		findRoom(around + (model.talentTiers * step));
		final int rows = Math.max(1, Math.min(model.talentTiers, (int) ((this.room.height - around) / step)));
		this.pages = ((model.talentTiers + rows) - 1) / rows;
		if (this.page < 0) {
			this.page = Math.min(model.talentOpenTier, model.talentTiers - 1) / rows;
		}
		this.page = Math.min(this.page, this.pages - 1);
		if (!hasRowsAsLaidOut(model)) {
			this.laidOutEntries = Arrays.copyOf(model.talentEntries, model.talentTiers);
			this.laidOutFor[0] = -1;
		}
		final boolean anew = isLaidOutAnew(size, columns, model.talentTiers);
		if (anew) {
			final float controls = (this.pages > 1 ? 3 : 1) * step;
			placeWindow((2 * x(PAD)) + Math.max(number + (columns * step), x(TITLE_WIDTH) + controls),
					around + (rows * step), size);
		}
		if (this.infoNumber != model.talentPoints) {
			this.infoNumber = model.talentPoints;
			this.info.setText(String.format(
					this.ui.rootFrame.smashString("SMASH_HERO_TALENT_POINTS", "Points: %d"), model.talentPoints));
		}
		for (int row = 0; row < rows; row++) {
			final int tier = (this.page * rows) + row;
			if (tier >= model.talentTiers) {
				break;
			}
			final float top = y(PAD) + ((row + 1) * step);
			final HeroPanelIcon tierLabel = label(tier + 1);
			if (anew) {
				put(tierLabel, x(PAD), top, number, size);
			}
			for (int entry = 0; entry < model.talentEntries[tier]; entry++) {
				final int at = (tier * HeroSystemsModel.TALENT_ENTRIES) + entry;
				final boolean chosen = model.talentChoice[tier] == entry;
				final HeroPanelIcon icon = place(at, this.ui.commands.icon(model.talentIcons[at]),
						chosen || model.mayChooseTalent(tier, entry) ? 1 : tier == model.talentOpenTier ? DIM : DARK,
						model.talentNames[at], model.talentTips[at]);
				icon.setNumber(0);
				icon.setLabel(null);
				icon.setHighlighted(chosen);
				if (anew) {
					put(icon, x(PAD) + number + (entry * step), top, size, size);
				}
			}
		}
		if (anew) {
			this.window.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
		}
	}

	/** The hero in the middle of what it wears, and beside that the numbered slots. */
	private void showEquipment(final HeroSystemsModel model) {
		final float size = iconSize();
		final float step = size + y(GAP);
		final float across = Math.max(step, x(NAME_WIDTH));
		final int rows = model.equipmentPlaces == HeroSystemsModel.STOWED - HeroSystemsModel.WORN ? 4 : 3;
		final int slotColumns = ((model.slots + 2) / 3);
		final float height = (2 * y(PAD)) + ((rows + 1) * step);
		findRoom(height);
		this.pages = 1;
		this.page = 0;
		final boolean anew = isLaidOutAnew(size, model.slots, model.equipmentPlaces);
		if (anew) {
			placeWindow((2 * x(PAD)) + (3 * across) + (step / 2) + (Math.max(2, slotColumns) * step), height, size);
		}
		if (this.infoNumber != model.equipmentLockedUntil) {
			this.infoNumber = model.equipmentLockedUntil;
			this.lockedText = String.format(
					this.ui.rootFrame.smashString("SMASH_HERO_LOCKED", "Locked until level %d"), this.infoNumber);
			this.info.setText(this.infoNumber == 0 ? "" : this.lockedText);
		}
		final float top = y(PAD) + step;
		final float inColumn = (across - size) / 2;
		final HeroPanelIcon hero = place(HERO, this.ui.commands.icon(model.heroIcon), 1, model.heroName, null);
		hero.setNumber(0);
		hero.setLabel(null);
		hero.setHighlighted(false);
		if (anew) {
			put(hero, x(PAD) + across + inColumn, top + step, size, size);
		}
		for (int slot = 0; slot < model.equipmentPlaces; slot++) {
			final HeroPanelIcon icon = itemPlace(model, HeroSystemsModel.WORN + slot);
			if (anew) {
				put(icon, x(PAD) + (this.aroundColumn[slot] * across) + inColumn, top + (this.aroundRow[slot] * step), size, size);
			}
		}
		final float slotsLeft = x(PAD) + (3 * across) + (step / 2);
		for (int slot = 0; slot < model.slots; slot++) {
			final HeroPanelIcon icon = itemPlace(model, slot);
			if (anew) {
				put(icon, slotsLeft + ((slot % slotColumns) * step), top + ((slot / slotColumns) * step), size, size);
			}
		}
		if (anew) {
			this.window.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
		}
	}

	/** The places in rows as wide as the screen has room for, and under them the numbered slots. */
	private void showBackpack(final HeroSystemsModel model) {
		final float size = iconSize();
		final float step = size + y(GAP);
		final int places = model.backpackPlaces;
		final float around = (2 * y(PAD)) + (2.5f * step);
		findRoom(around + step);
		final int fit = (int) ((this.room.width - (2 * x(PAD))) / step);
		final int columns = Math.max(model.slots, Math.min(BACKPACK_COLUMNS, fit));
		final int all = ((places + columns) - 1) / columns;
		final int rows = Math.max(1, Math.min(all, (int) ((this.room.height - around) / step)));
		this.pages = ((all + rows) - 1) / rows;
		this.page = Math.max(0, Math.min(this.page, this.pages - 1));
		final boolean anew = isLaidOutAnew(size, model.slots, places);
		if (anew) {
			placeWindow((2 * x(PAD)) + (columns * step), around + (rows * step), size);
			this.info.setText("");
		}
		for (int i = 0; i < (rows * columns); i++) {
			final int stowed = (this.page * rows * columns) + i;
			if (stowed >= places) {
				break;
			}
			final HeroPanelIcon icon = itemPlace(model, HeroSystemsModel.STOWED + stowed);
			if (anew) {
				put(icon, x(PAD) + ((i % columns) * step), y(PAD) + (((i / columns) + 1) * step), size, size);
			}
		}
		for (int slot = 0; slot < model.slots; slot++) {
			final HeroPanelIcon icon = itemPlace(model, slot);
			if (anew) {
				put(icon, x(PAD) + (slot * step), y(PAD) + ((rows + 1.5f) * step), size, size);
			}
		}
		if (anew) {
			this.window.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
		}
	}

	private HeroPanelIcon itemPlace(final HeroSystemsModel model, final int place) {
		final int item = model.itemHandle[place];
		final int from = model.placeOf(this.carried);
		final int loadoutSlot = place - HeroSystemsModel.WORN;
		final boolean isWorn = (loadoutSlot >= 0) && (place < HeroSystemsModel.STOWED);
		final HeroPanelIcon icon;
		if (item != 0) {
			icon = place(place, this.ui.commands.icon(model.itemIcon[place]), item == this.carried ? DARK : 1,
					model.itemName[place], model.itemTip[place]);
		}
		else if (isWorn) {
			icon = place(place, null, 1, this.slotNames[loadoutSlot],
					model.isOpen(loadoutSlot) ? null : this.lockedText);
		}
		else {
			icon = place(place, null, 1, null, null);
		}
		icon.setNumber(item == 0 ? 0 : model.itemCharges[place]);
		icon.setLabel((item == 0) && isWorn ? this.slotNames[loadoutSlot] : null);
		icon.setHighlighted((from >= 0) && model.mayMove(from, place));
		return icon;
	}

	private void readSlotNames() {
		final GameUI root = this.ui.rootFrame;
		final String ring = root.smashString("SMASH_HERO_RING", "Ring");
		this.slotNames = new String[] { root.smashString("SMASH_HERO_HEAD", "Head"),
				root.smashString("SMASH_HERO_CHEST", "Chest"), root.smashString("SMASH_HERO_GLOVES", "Gloves"),
				root.smashString("SMASH_HERO_BOOTS", "Boots"), ring, ring,
				root.smashString("SMASH_HERO_PRIMARY", "Main hand"), root.smashString("SMASH_HERO_OFFHAND", "Off hand"),
				root.smashString("SMASH_HERO_TRINKET", "Trinket") };
	}

	// ---- what is pressed

	private void clicked(final HeroPanelIcon icon, final int button) {
		if (icon.getParent() == this.ui.heroBar) {
			toggle(this.kinds[icon.place]);
		}
		else if (icon == this.close) {
			close();
		}
		else if ((icon == this.previous) || (icon == this.next)) {
			turn(icon == this.next ? 1 : -1);
		}
		else if (!this.ui.war3MapViewer.isReplayPlayback()) {
			if (this.open == Kind.TALENTS) {
				chooseTalent(model(), icon.place);
			}
			else {
				itemTapped(model(), icon.place, button == Input.Buttons.RIGHT);
				if (isVisible()) {
					show(model());
				}
			}
		}
	}

	/** The first tap takes an item up and the next puts it where that is; two at once on it use, wear or take it off. */
	private void itemTapped(final HeroSystemsModel model, final int place, final boolean right) {
		final int item = place < 0 ? 0 : model.itemHandle[place];
		final long now = this.clock.getAsLong();
		final boolean again = (item != 0) && (item == this.lastTapped) && ((now - this.lastTap) < DOUBLE_TAP_NANOS);
		this.lastTapped = 0;
		if ((item != 0) && (right || again)) {
			putDown();
			useItem(model, place);
			return;
		}
		if (this.carried == 0) {
			this.carried = item;
			this.lastTapped = item;
			this.lastTap = now;
			return;
		}
		if (place >= 0) {
			move(model, model.placeOf(this.carried), place);
		}
		putDown();
	}

	private void useItem(final HeroSystemsModel model, final int place) {
		final int other = model.otherPlace(place);
		if (other >= 0) {
			move(model, place, other);
		}
		else if ((place < HeroSystemsModel.WORN) && model.itemUsable[place]) {
			this.itemUser.accept(place);
			if (this.ui.activeCommand != null) {
				// The item waits for its target, which is under the window.
				close();
			}
		}
	}

	private void move(final HeroSystemsModel model, final int from, final int to) {
		if ((from >= 0) && model.mayMove(from, to)) {
			this.ui.unitOrderListener.issueTargetOrder(model.unit, model.inventoryAbility, orderTo(to),
					model.itemHandle[from], false);
		}
	}

	private int orderTo(final int place) {
		return place < HeroSystemsModel.WORN
				? OrderIds.itemDragFirst(this.ui.war3MapViewer.getGameData().isUseNineItemInventory()) + place
				: place < HeroSystemsModel.STOWED ? OrderIds.equipItem(place - HeroSystemsModel.WORN)
						: OrderIds.stowItem(place - HeroSystemsModel.STOWED);
	}

	/** The item that was taken up stays where it is. */
	void putDown() {
		this.carried = 0;
		this.dragging = false;
		this.carriedPicture.setVisible(false);
	}

	private void dragged(final HeroPanelIcon icon, final float x, final float y) {
		final HeroSystemsModel model = model();
		if ((this.open == null) || (this.open == Kind.TALENTS) || this.ui.war3MapViewer.isReplayPlayback()) {
			return;
		}
		if (!this.dragging) {
			if ((icon.getParent() != this.window) || (icon.place < 0) || (model.itemHandle[icon.place] == 0)
					|| icon.getRenderBounds().contains(x, y)) {
				return;
			}
			this.dragging = true;
			this.lastTapped = 0;
			this.carried = model.itemHandle[icon.place];
			this.carriedPicture.setPicture(icon.getPicture(), 1);
			this.carriedPicture.setVisible(true);
			// over the places, of which there may be new ones
			this.window.remove(this.carriedPicture);
			this.window.add(this.carriedPicture);
		}
		final float size = icon.getRenderBounds().width;
		final Rectangle frame = this.window.getRenderBounds();
		put(this.carriedPicture, x - (size / 2) - frame.x, (frame.y + frame.height) - (y + (size / 2)), size, size);
		this.carriedPicture.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
	}

	/** The pointer that held a button is let go over the frame: whether it had an item, which is then no press. */
	boolean drop(final UIFrame over) {
		if (!this.dragging) {
			return false;
		}
		final HeroSystemsModel model = model();
		if ((over instanceof HeroPanelIcon) && (over.getParent() == this.window) && (((HeroPanelIcon) over).place >= 0)) {
			move(model, model.placeOf(this.carried), ((HeroPanelIcon) over).place);
		}
		putDown();
		return true;
	}

	private void toggle(final Kind kind) {
		if (this.open == kind) {
			close();
			return;
		}
		this.open = kind;
		beginWith(model());
		this.window.setVisible(true);
		this.title.setText(titleOf(kind));
		this.infoNumber = -1;
		this.laidOutFor[0] = -1;
		show(model());
	}

	private void chooseTalent(final HeroSystemsModel model, final int at) {
		final int tier = at / HeroSystemsModel.TALENT_ENTRIES;
		final int entry = at % HeroSystemsModel.TALENT_ENTRIES;
		if (model.mayChooseTalent(tier, entry)) {
			this.ui.unitOrderListener.issueImmediateOrder(model.unit, model.talentAbility,
					OrderIds.talentChoice(tier, entry), false);
		}
	}
}
