package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Disposable;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.launcher.LauncherNumbers;
import com.etheller.warsmash.parsers.fdf.datamodel.BackdropCornerFlags;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.Vector4Definition;
import com.etheller.warsmash.parsers.fdf.frames.BackdropFrame;
import com.etheller.warsmash.util.LineBreaks;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.ItemUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CPrimaryAttribute;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilityNeutralBuilding;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellItems;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/**
 * The shop and tavern window of the Hero Arena console. It opens when a shop or a tavern that is not the player's is
 * selected and shows what the selected building's command card sells: a shop as a grid of wares with the chosen one's
 * bonuses and recipe tree, a tavern as its heroes grouped by their primary attribute. Buying presses the command card
 * button of the ware, so the game gets the very order the classic console sends.
 */
final class ArenaShopWindow implements Disposable {
	static final String CLOSE = "ReplaceableTextures\\WorldEditUI\\Editor-Toolbar-TriggerDeleteVariable.blp";
	private static final String RING = "UI\\Widgets\\Glues\\GlueScreen-RadioButton-Background.blp";
	static final String MENU_BORDER = "UI\\Widgets\\EscMenu\\NightElf\\nightelf-options-menu-border.blp";
	static final String MENU_BACKGROUND = "UI\\Widgets\\EscMenu\\NightElf\\nightelf-options-menu-background.blp";
	static final String BUTTON_BORDER = "UI\\Widgets\\EscMenu\\Human\\human-options-button-border-up.blp";
	private static final String BUTTON_BORDER_DOWN = "UI\\Widgets\\EscMenu\\Human\\human-options-button-border-down.blp";
	private static final String BUTTON_BACKGROUND = "UI\\Widgets\\EscMenu\\NightElf\\nightelf-options-button-background.blp";
	private static final String GOLD_ICON = "UI\\Widgets\\ToolTips\\Human\\ToolTipGoldIcon.blp";
	private static final String CHECK = "UI\\Widgets\\Glues\\GlueScreen-Checkbox-Check.blp";
	private static final String RECIPE = "ReplaceableTextures\\CommandButtons\\BTNSnazzyScroll.blp";
	/** The hero info panel's attribute icons by skin field, each followed by the console's own as a fallback. */
	private static final String[] ATTRIBUTE_ICONS = { "InfoPanelIconHeroIconSTR",
			"UI\\Widgets\\Console\\Human\\human-attribute-str.blp", "InfoPanelIconHeroIconAGI",
			"UI\\Widgets\\Console\\Human\\human-attribute-agi.blp", "InfoPanelIconHeroIconINT",
			"UI\\Widgets\\Console\\Human\\human-attribute-int.blp" };
	private static final Pattern TIP_COST = Pattern.compile("-\\s*(\\d+)\\s*$");
	private static final int MAX_ENTRIES = 24;
	/** Heroes of all the team's taverns; DotA sells about 50 to a side. */
	private static final int MAX_HEROES = 160;
	private static final int MAX_NODES = 1 + 6 + 24;
	private static final int MAX_INTO = 8;
	private static final int SHOP_COLUMNS = 4;
	private static final float FRAME_ART_INSET = 3.5f;
	/** The widest the window of the tablet form gets against the screen's height: what a screen of 16:9 gives it. */
	private static final float MAX_WIDTH_OF_HEIGHT = 1.21f;
	/** The attributes the tavern sells heroes of, in Str, Agi, Int order; -1 past the last. */
	private final int[] groupAttribute = new int[3];
	private int groups;
	private static final Color GOLD = new Color(1f, 0.83f, 0.07f, 1f);
	private static final Color LINE = new Color(0.85f, 0.65f, 0.15f, 1f);
	private static final Color GREEN = new Color(0.25f, 0.95f, 0.35f, 1f);
	private static final Color RED = new Color(1f, 0.35f, 0.3f, 1f);
	/** Strength, agility and intelligence headers, in the hero info panel's colours. */
	private static final Color[] ATTRIBUTE_COLORS = { new Color(1f, 0.38f, 0.32f, 1f), new Color(0.45f, 0.9f, 0.35f, 1f),
			new Color(0.4f, 0.65f, 1f, 1f) };

	enum Mode {
		NONE, SHOP, TAVERN
	}

	enum Hit {
		NONE, OUTSIDE, CLOSE, ENTRY, NODE, INTO, BUY, ABILITY
	}

	/** A ware of the selected building, as its command card button has it. */
	static final class Entry {
		/** The command card button of a shop's ware; null for a hero of the tavern list, which is read from the game. */
		CommandCardIcon icon;
		Texture texture;
		String uberTip;
		/** For a hero: "proper name - title" and the first line of the lore, and both cut to the row's width. */
		String line;
		String lore;
		String lineCut;
		String loreCut;
		float cutWidth = -1;
		CUnit seller;
		CAbilitySellUnits sell;
		String sellerName;
		War3ID id;
		String name;
		String key;
		String costText;
		int cost;
		/** For a hero of a tavern: 0 strength, 1 agility, 2 intelligence. */
		int attribute;
		int column;
		int row;
	}

	/** Something sold anywhere on the map, for the recipe tree and its reverse ("builds into"). */
	static final class Ware {
		War3ID id;
		String name;
		String tip;
		String uberTip;
		Texture icon;
		int cost;
		String shop;
		List<ArenaRecipes.Part> parts;
		final List<Ware> into = new ArrayList<>();
	}

	/** A box of the recipe tree. */
	static final class Node {
		Ware ware;
		String name;
		int cost;
		int depth;
		int parent;
		boolean owned;
		String costText;
		final float[] rect = new float[4];
	}

	private final MeleeUI ui;
	private final HeroArenaHud hud;
	private final GlyphLayout glyphs = new GlyphLayout();
	private final Color color = new Color();
	private final float[] window = new float[4];
	private final float[] close = new float[3];
	private final float[] buy = new float[4];
	private final float[] detailIcon = new float[4];
	private final float[] rect = new float[4];
	private final float[] tree = new float[4];
	private final float[] intoRow = new float[4];
	private final Entry[] entries = new Entry[MAX_HEROES];
	private final Node[] nodes = new Node[MAX_NODES];
	private final float[][] intoRects = new float[MAX_INTO][4];
	private final float[][] abilityRects = new float[4][4];
	private final Texture[] abilityIcons = new Texture[4];
	private final String[] abilityTips = new String[4];
	private final Texture[] attributeIcons = new Texture[3];
	private final List<String> gives = new ArrayList<>();
	private final List<String> tavernLines = new ArrayList<>();
	private ArenaHudLayout layout;
	private Mode mode = Mode.NONE;
	private CUnit building;
	private CUnit closedFor;
	private int sellHandleId;
	private int entryCount;
	private int nodeCount;
	private int intoCount;
	private int builtCardVersion = -1;
	private int selected = -1;
	/** A box of the tree tapped to look at it; the ware may be sold elsewhere. */
	private Ware viewing;
	private String title = "";
	private String detailName = "";
	private String detailCost = "";
	private String buyText = "";
	private String buyCost = "";
	private int buyGold;
	private String soldElsewhere;
	private String noGoldText = "";
	private String noStockText = "";
	private int abilityCount;
	private boolean hasProperName;
	private int tavernCount;
	private final int[] perColumn = new int[3];
	private final String[] groupHeaders = new String[3];
	private float listScroll;
	private float scrollStart;
	private float downY = Float.NaN;
	private boolean scrolling;
	private long ownedSignature = Long.MIN_VALUE;
	private Map<String, Ware> catalog;
	private final Map<War3ID, String> itemKeys = new HashMap<>();
	private Hit downHit = Hit.NONE;
	private int downIndex = -1;
	private boolean loaded;
	private Texture closeIcon;
	private Texture ring;
	private Texture goldIcon;
	private Texture check;
	private Texture recipeIcon;
	private Backdrop menu;
	private Backdrop button;
	private Backdrop buttonDown;
	private Backdrop buttonDisabled;
	private float backdropDp;

	ArenaShopWindow(final MeleeUI ui, final HeroArenaHud hud) {
		this.ui = ui;
		this.hud = hud;
		for (int i = 0; i < this.entries.length; i++) {
			this.entries[i] = new Entry();
		}
		for (int i = 0; i < this.nodes.length; i++) {
			this.nodes[i] = new Node();
		}
	}

	/** The frame art of the game's menus, drawn at any place without a frame of its own. */
	static final class Backdrop extends BackdropFrame {
		Backdrop(final Texture background, final float cornerSize, final float backgroundSize, final float inset,
				final Texture edge, final boolean tile) {
			super("ArenaShopWindowBackdrop", null, false, tile, background, EnumSet.allOf(BackdropCornerFlags.class),
					cornerSize, backgroundSize, new Vector4Definition(inset, inset, inset, inset), edge, false);
		}

		void draw(final SpriteBatch batch, final float x, final float y, final float width, final float height) {
			this.renderBounds.set(x, y, width, height);
			internalRender(batch, null, null);
		}
	}

	private void load() {
		if (this.loaded) {
			return;
		}
		this.loaded = true;
		this.closeIcon = this.hud.texture(CLOSE);
		this.ring = this.hud.texture(RING);
		this.goldIcon = this.hud.texture(GOLD_ICON);
		this.check = this.hud.texture(CHECK);
		this.recipeIcon = this.hud.texture(RECIPE);
		for (int i = 0; i < this.attributeIcons.length; i++) {
			final String field = ATTRIBUTE_ICONS[i * 2];
			final String path = this.ui.rootFrame.trySkinField(field);
			this.attributeIcons[i] = this.hud.texture(field.equals(path) ? ATTRIBUTE_ICONS[(i * 2) + 1] : path);
		}
	}

	@Override
	public void dispose() {
	}

	boolean isOpen() {
		return (this.mode != Mode.NONE) && (this.layout != null);
	}

	/**
	 * Whether drawing the window reads the simulation this frame: only when the selection or the command card (its wares
	 * and stock) changed, or the hero's items did.
	 */
	boolean needsSimulation() {
		if (this.layout == null) {
			return false;
		}
		final CUnit unit = selectedUnit();
		if (unit != this.building) {
			return true;
		}
		if ((unit != null) && (unit != this.closedFor) && (this.builtCardVersion != this.hud.cardVersion())) {
			if (!this.hud.shownIsOwnOrDead(unit.getHandleId())) {
				return true;
			}
			// The player's own units show their commands on the round buttons: there is no window to look up.
			this.builtCardVersion = this.hud.cardVersion();
			this.mode = Mode.NONE;
			return false;
		}
		return isOpen() && (this.mode == Mode.SHOP) && (this.ownedSignature != this.hud.buyerItems());
	}

	/** A number that changes whenever the items the hero carries do; what {@link #updateOwned} checks against. */
	static long itemSignature(final CUnit hero) {
		final CAbilityInventory inventory = hero == null ? null : hero.getInventoryData();
		long signature = 17;
		if (inventory != null) {
			for (int i = 0; i < inventory.getItemCapacity(); i++) {
				final CItem item = inventory.getItemInSlot(i);
				signature = (signature * 31) + (item == null ? 0 : item.getHandleId());
			}
		}
		return signature;
	}

	/** On a phone the window takes the whole screen and the console under it waits. */
	boolean isModal() {
		return isOpen() && !this.layout.tablet;
	}

	Mode mode() {
		return this.mode;
	}

	// ---- layout

	void layout(final ArenaHudLayout layout) {
		this.layout = layout;
		load();
		final float dp = layout.dp;
		if (layout.tablet) {
			// Between the stick and the round buttons, over the inventory, as the design has it.
			this.window[1] = Math.max(layout.buffBottom + layout.buffSize + (8 * dp), layout.height - (708 * dp));
			this.window[0] = Math.max(layout.side + (8 * dp), Math.min(222 * dp, layout.width * 0.15f));
			final float stickRight = this.ui.arenaStickRightPixels(this.window[0], this.window[1]);
			if (!Float.isNaN(stickRight)) {
				this.window[0] = Math.max(this.window[0], stickRight + (4 * dp));
			}
			final float right = Math.min(layout.width - Math.min(308 * dp, layout.width * 0.21f),
					this.window[0] + (layout.height * MAX_WIDTH_OF_HEIGHT));
			this.window[2] = right - this.window[0];
			final float top = layout.height - (56 * dp);
			this.window[3] = top - this.window[1];
		}
		else {
			this.window[0] = layout.side + (8 * dp);
			this.window[1] = 8 * dp;
			// Room on the right for the close button, which sits on the corner.
			this.window[2] = layout.width - (2 * layout.side) - (8 * dp) - (26 * dp);
			this.window[3] = layout.height - (8 * dp) - (44 * dp);
		}
		final float closeRadius = (layout.tablet ? 22 : 20) * dp;
		// The border art's outer edge lies a little inside the window's box; the X sits on that drawn corner.
		this.close[0] = (this.window[0] + this.window[2]) - (FRAME_ART_INSET * dp);
		this.close[1] = (this.window[1] + this.window[3]) - (FRAME_ART_INSET * dp);
		this.close[2] = closeRadius;
		if (this.backdropDp != dp) {
			this.backdropDp = dp;
			final Texture menuBorder = this.hud.skinned("EscMenuBorder", MENU_BORDER);
			final Texture menuBackground = this.hud.skinned("EscMenuBackground", MENU_BACKGROUND);
			this.menu = new Backdrop(menuBackground, this.hud.worldW(24 * dp), this.hud.worldW(128 * dp),
					this.hud.worldW(6 * dp), menuBorder, true);
			this.button = skinnedButton(this.ui, this.hud, "ControlBackdrop", BUTTON_BORDER, dp);
			this.buttonDown = skinnedButton(this.ui, this.hud, "ControlPushedBackdrop", BUTTON_BORDER_DOWN, dp);
			this.buttonDisabled = skinnedButton(this.ui, this.hud, "ControlDisabledBackdrop", BUTTON_BORDER, dp);
			this.builtCardVersion = -1;
		}
	}

	/**
	 * A button backdrop as the game menus' button template has it for the player's race: the template names the skin
	 * fields of its backdrops, and the skin gives the race's files.
	 */
	static Backdrop skinnedButton(final MeleeUI ui, final HeroArenaHud hud, final String state,
			final String fallbackBorder, final float dp) {
		String background = BUTTON_BACKGROUND;
		String border = fallbackBorder;
		boolean tile = false;
		final FrameDefinition template = ui.rootFrame.getTemplates().getFrame("EscMenuButtonTemplate");
		final String name = template == null ? null : template.getString(state);
		if (name != null) {
			for (final FrameDefinition child : template.getInnerFrames()) {
				if (!name.equals(child.getName())) {
					continue;
				}
				final boolean decorate = child.has("DecorateFileNames") || template.has("DecorateFileNames");
				final String childBackground = child.getString("BackdropBackground");
				final String childBorder = child.getString("BackdropEdgeFile");
				if (childBackground != null) {
					background = decorate ? ui.rootFrame.trySkinField(childBackground) : childBackground;
				}
				if (childBorder != null) {
					border = decorate ? ui.rootFrame.trySkinField(childBorder) : childBorder;
				}
				tile = child.has("BackdropTileBackground");
				break;
			}
		}
		return new Backdrop(hud.texture(background), hud.worldW(8 * dp), tile ? hud.worldW(64 * dp) : 0,
				hud.worldW(3 * dp), hud.texture(border), tile);
	}

	private float dp(final float value) {
		return value * this.layout.dp;
	}

	private float pad() {
		return dp(this.layout.tablet ? 14 : 10);
	}

	private float titleHeight() {
		return dp(this.layout.tablet ? 34 : 28);
	}

	private float iconSize() {
		return dp(this.layout.tablet ? 70 : 52);
	}

	private float cellWidth() {
		return iconSize() + dp(this.layout.tablet ? 16 : 10);
	}

	private float cellHeight() {
		return iconSize() + dp(this.layout.tablet ? 26 : 20);
	}

	private float leftWidth() {
		if (this.mode == Mode.TAVERN) {
			// The hero list takes what the detail pane leaves.
			final float detail = dp(this.layout.tablet ? 300 : 250);
			return this.window[2] - (2 * pad()) - detail - dp(this.layout.tablet ? 20 : 12);
		}
		return SHOP_COLUMNS * cellWidth();
	}

	private float rowHeight() {
		return dp(this.layout.tablet ? 50 : 40);
	}

	private float headerHeight() {
		return dp(this.layout.tablet ? 30 : 24);
	}

	private float listTop() {
		return contentTop() - headerHeight() - dp(4);
	}

	private float listBottom() {
		return this.window[1] + pad();
	}

	private float maxScroll() {
		int rows = 0;
		for (int a = 0; a < this.perColumn.length; a++) {
			rows = Math.max(rows, this.perColumn[a]);
		}
		return Math.max(0, (rows * rowHeight()) - (listTop() - listBottom()));
	}

	private float rightLeft() {
		return this.window[0] + pad() + leftWidth() + dp(this.layout.tablet ? 20 : 12);
	}

	private float rightWidth() {
		return (this.window[0] + this.window[2]) - pad() - rightLeft();
	}

	private float contentTop() {
		return (this.window[1] + this.window[3]) - pad() - titleHeight();
	}

	// ---- what is open

	/**
	 * Follows the selection: a shop or a tavern that is not the player's opens the window, until it is closed with X;
	 * selecting something else and the building again opens it once more.
	 */
	private void follow() {
		final CUnit unit = selectedUnit();
		if (unit != this.building) {
			this.building = unit;
			if (unit != this.closedFor) {
				this.closedFor = null;
			}
			this.builtCardVersion = -1;
			this.selected = -1;
			this.viewing = null;
			this.listScroll = 0;
		}
		if ((unit == null) || (unit == this.closedFor)) {
			this.mode = Mode.NONE;
			return;
		}
		if (this.builtCardVersion == this.hud.cardVersion()) {
			return;
		}
		this.builtCardVersion = this.hud.cardVersion();
		this.mode = modeOf(unit);
		if (this.mode != Mode.NONE) {
			buildEntries(unit);
			if (this.entryCount == 0) {
				this.mode = Mode.NONE;
			}
		}
	}

	private CUnit selectedUnit() {
		final com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit selected = this.ui.getSelectedUnit();
		return selected == null ? null : selected.getSimulationUnit();
	}

	private Mode modeOf(final CUnit unit) {
		if ((unit.getPlayerIndex() == this.ui.localPlayer.getId()) || unit.isDead()) {
			// The player's own seller (a courier) shows its wares as commands on the round buttons.
			return Mode.NONE;
		}
		this.sellHandleId = 0;
		Mode found = Mode.NONE;
		for (final CAbility ability : unit.getAbilities()) {
			if (ability instanceof CAbilitySellUnits) {
				final CAbilitySellUnits sell = (CAbilitySellUnits) ability;
				boolean heroes = false;
				final CSimulation game = this.ui.war3MapViewer.simulation;
				for (final War3ID id : sell.getUnitsSold()) {
					final CUnitType type = game.getUnitData().getUnitType(id);
					if ((type != null) && type.isHero()) {
						heroes = true;
						break;
					}
				}
				this.sellHandleId = ability.getHandleId();
				return heroes ? Mode.TAVERN : Mode.SHOP;
			}
			if (ability instanceof CAbilitySellItems) {
				this.sellHandleId = ability.getHandleId();
				found = Mode.SHOP;
			}
		}
		return found;
	}

	private void buildEntries(final CUnit unit) {
		if (this.mode == Mode.TAVERN) {
			buildTaverns(unit);
			return;
		}
		final CSimulation game = this.ui.war3MapViewer.simulation;
		final War3ID keep = (this.selected >= 0) && (this.selected < this.entryCount) ? this.entries[this.selected].id
				: null;
		// A ware of the tree sold elsewhere stays shown while the card changes (stock, gold).
		final Ware keepWare = keep == null ? this.viewing : null;
		this.entryCount = 0;
		this.selected = -1;
		for (int row = 0; row < MeleeUI.COMMAND_CARD_HEIGHT; row++) {
			for (int column = 0; column < MeleeUI.COMMAND_CARD_WIDTH; column++) {
				final CommandCardIcon icon = this.ui.commandCard[row][column];
				if (!icon.isVisible() || icon.isMenuButton() || (icon.getTexture() == null)
						|| (icon.getAbilityHandleId() != this.sellHandleId) || (this.entryCount >= MAX_ENTRIES)) {
					continue;
				}
				final Entry entry = this.entries[this.entryCount++];
				entry.icon = icon;
				entry.id = new War3ID(icon.getOrderId());
				entry.name = ArenaRecipes.name(icon.getToolTip());
				entry.key = ArenaRecipes.key(entry.name);
				entry.cost = tipCost(icon.getToolTip());
				if (entry.cost < 0) {
					entry.cost = dataCost(game, entry.id);
				}
				entry.costText = entry.cost < 0 ? "" : Integer.toString(entry.cost);
				entry.attribute = 0;
				entry.seller = null;
				entry.sell = null;
				entry.column = (this.entryCount - 1) % SHOP_COLUMNS;
				entry.row = (this.entryCount - 1) / SHOP_COLUMNS;
				if ((keep != null) && keep.equals(entry.id)) {
					this.selected = this.entryCount - 1;
				}
			}
		}
		this.title = unit.getUnitType().getName();
		if (keepWare != null) {
			final Entry here = entryOf(keepWare);
			select(here != null ? indexOf(here) : -1, here != null ? null : keepWare);
			return;
		}
		if ((this.selected < 0) && (this.entryCount > 0)) {
			this.selected = 0;
		}
		select(this.selected, null);
	}

	/**
	 * One list of the heroes of every tavern the player can hire from now: the selected one, and each other tavern the
	 * sell ability itself would serve the player ({@link #sellsToPlayer}).
	 */
	private void buildTaverns(final CUnit clicked) {
		final CSimulation game = this.ui.war3MapViewer.simulation;
		final Entry kept = (this.selected >= 0) && (this.selected < this.entryCount) ? this.entries[this.selected] : null;
		final War3ID keepId = kept == null ? null : kept.id;
		final CUnit keepSeller = kept == null ? null : kept.seller;
		this.entryCount = 0;
		this.selected = -1;
		this.tavernCount = 0;
		Arrays.fill(this.perColumn, 0);
		final int player = this.ui.localPlayer.getId();
		final AbilityDataUI dataUI = this.ui.war3MapViewer.getAbilityDataUI();
		int firstOfClicked = -1;
		int sharedSide = -1;
		final List<String> forces = this.ui.war3MapViewer.forceNames();
		final int[] playing = forcesOfPlaying(game);
		final List<CAbilitySellUnits> sells = new ArrayList<>();
		for (final CUnit unit : heroSellers(game)) {
			final CAbilitySellUnits sell = heroSeller(game, unit);
			if (sell != null) {
				sells.add(sell);
			}
		}
		// A tavern is listed when the player can hire from it now and the map has not shut every one of its heroes to the
		// player (DotA sets the other side's heroes to none in its normal modes and lifts that in -ap).
		for (final CUnit unit : heroSellers(game)) {
			if ((unit != clicked) && (!sellsToPlayer(game, unit, player) || !offersToPlayer(game, unit))) {
				continue;
			}
			final CAbilitySellUnits sell = heroSeller(game, unit);
			if (sell == null) {
				continue;
			}
			this.tavernCount++;
			final int named = sideOfName(forces, unit.getUnitType().getName());
			final int side = named >= 0 ? named : sideOfOffers(game, playing, sells, sell);
			sharedSide = this.tavernCount == 1 ? side : (side == sharedSide ? side : -1);
			for (final War3ID id : sell.getUnitsSold()) {
				final CUnitType type = game.getUnitData().getUnitType(id);
				if ((type == null) || !type.isHero() || (this.entryCount >= this.entries.length)) {
					continue;
				}
				final IconUI iconUI = dataUI.getUnitUI(id);
				final Entry entry = this.entries[this.entryCount++];
				entry.icon = null;
				entry.id = id;
				entry.seller = unit;
				entry.sell = sell;
				entry.sellerName = unit.getUnitType().getName();
				entry.texture = iconUI == null ? null : iconUI.getIcon();
				entry.uberTip = iconUI == null ? null : iconUI.getUberTip();
				entry.name = iconUI == null ? type.getName() : ArenaRecipes.name(iconUI.getToolTip());
				entry.key = ArenaRecipes.key(entry.name);
				entry.cost = CAbilitySellUnits.getGoldCost(this.ui.localPlayer, type);
				entry.costText = Integer.toString(entry.cost);
				final List<String> proper = type.getHeroProperNames();
				final String properName = (proper == null) || proper.isEmpty() ? null : proper.get(0);
				entry.line = (properName == null) || properName.isEmpty() ? entry.name : properName + " - " + entry.name;
				entry.lore = ArenaRecipes.firstLine(entry.uberTip);
				entry.cutWidth = -1;
				final CPrimaryAttribute primary = type.getPrimaryAttribute();
				entry.attribute = primary == CPrimaryAttribute.AGILITY ? 1
						: primary == CPrimaryAttribute.INTELLIGENCE ? 2 : 0;
				entry.row = this.perColumn[entry.attribute]++;
				if ((firstOfClicked < 0) && (unit == clicked)) {
					firstOfClicked = this.entryCount - 1;
				}
				if (id.equals(keepId) && (unit == keepSeller)) {
					this.selected = this.entryCount - 1;
				}
			}
		}
		this.groups = 0;
		Arrays.fill(this.groupAttribute, -1);
		for (int a = 0; a < this.perColumn.length; a++) {
			if (this.perColumn[a] > 0) {
				this.groupHeaders[this.groups] = attributeName(a) + " (" + this.perColumn[a] + ")";
				this.groupAttribute[this.groups++] = a;
			}
		}
		for (int i = 0; i < this.entryCount; i++) {
			final Entry entry = this.entries[i];
			int group = 0;
			while (this.groupAttribute[group] != entry.attribute) {
				group++;
			}
			entry.column = group;
		}
		this.title = this.tavernCount > 1
				? this.ui.rootFrame.smashString("SMASH_HERO_ARENA_TAVERNS", "Taverns (%d)").replace("%d",
						Integer.toString(this.tavernCount))
				: clicked.getUnitType().getName();
		if ((sharedSide >= 0) && (this.tavernCount > 1)) {
			this.title = forces.get(sharedSide) + " - " + this.title;
		}
		this.listScroll = Math.min(this.listScroll, maxScroll());
		if (this.selected < 0) {
			this.selected = firstOfClicked >= 0 ? firstOfClicked : (this.entryCount > 0 ? 0 : -1);
		}
		select(this.selected, null);
	}

	private String attributeName(final int attribute) {
		switch (attribute) {
		case 1:
			return this.ui.rootFrame.smashString("SMASH_HERO_ARENA_AGILITY", "Agility");
		case 2:
			return this.ui.rootFrame.smashString("SMASH_HERO_ARENA_INTELLIGENCE", "Intelligence");
		default:
			return this.ui.rootFrame.smashString("SMASH_HERO_ARENA_STRENGTH", "Strength");
		}
	}

	/** The force each player of the game is of, -1 for one that does not play. */
	private int[] forcesOfPlaying(final CSimulation game) {
		final int[] forces = new int[game.getPlayers().size()];
		for (int i = 0; i < forces.length; i++) {
			forces[i] = game.getPlayer(i).getSlotState() == CPlayerSlotState.PLAYING
					? this.ui.war3MapViewer.forceOfPlayer(i) : -1;
		}
		return forces;
	}

	/**
	 * The only force whose players may hire at the tavern while the map keeps another force from all its heroes, -1 when
	 * the map does not part them so. A player who may hire no hero at all tells nothing: it has its hero, or only watches.
	 */
	static int sideOfOffers(final CSimulation game, final int[] forceOfPlayer, final List<CAbilitySellUnits> taverns,
			final CAbilitySellUnits tavern) {
		long served = 0;
		long asked = 0;
		for (int i = 0; i < forceOfPlayer.length; i++) {
			final CPlayer player = game.getPlayer(i);
			if (forceOfPlayer[i] < 0) {
				continue;
			}
			if (offersTo(game, tavern, player)) {
				served |= 1L << forceOfPlayer[i];
			}
			for (final CAbilitySellUnits other : taverns) {
				if (offersTo(game, other, player)) {
					asked |= 1L << forceOfPlayer[i];
					break;
				}
			}
		}
		return (Long.bitCount(served) == 1) && (asked != served) ? Long.numberOfTrailingZeros(served) : -1;
	}

	static int sideOfName(final List<String> forces, final String name) {
		if (name == null) {
			return -1;
		}
		final String lower = name.toLowerCase(Locale.ROOT);
		int found = -1;
		for (int i = 0; i < forces.size(); i++) {
			String force = forces.get(i).toLowerCase(Locale.ROOT);
			if (force.startsWith("the ")) {
				force = force.substring(4);
			}
			if (!force.isEmpty() && lower.contains(force)) {
				if (found >= 0) {
					return -1;
				}
				found = i;
			}
		}
		return found;
	}

	/** The building's sell ability when it sells heroes, else null. */
	private final List<CUnit> heroSellers = new ArrayList<>();
	private int heroSellersCreation = -1;
	private int heroSellersUnits = -1;

	/**
	 * The units that sell heroes, looked for among all the units only when units were made or lost since: the list of
	 * a tavern window is built each time the card of the tavern changes, and most of a map's units sell nothing.
	 */
	private List<CUnit> heroSellers(final CSimulation game) {
		final List<CUnit> units = game.getUnits();
		if ((this.heroSellersCreation != game.getUnitCreationCount()) || (this.heroSellersUnits != units.size())) {
			this.heroSellersCreation = game.getUnitCreationCount();
			this.heroSellersUnits = units.size();
			this.heroSellers.clear();
			for (final CUnit unit : units) {
				if (heroSeller(game, unit) != null) {
					this.heroSellers.add(unit);
				}
			}
		}
		return this.heroSellers;
	}

	private static CAbilitySellUnits heroSeller(final CSimulation game, final CUnit unit) {
		for (final CAbility ability : unit.getAbilities()) {
			if (ability instanceof CAbilitySellUnits) {
				for (final War3ID id : ((CAbilitySellUnits) ability).getUnitsSold()) {
					final CUnitType type = game.getUnitData().getUnitType(id);
					if ((type != null) && type.isHero()) {
						return (CAbilitySellUnits) ability;
					}
				}
			}
		}
		return null;
	}

	/**
	 * Whether the player can hire from this building now, by the rule the sell ability applies to the order: the
	 * player owns it, or one of the player's units is its patron (in its activation radius and of a kind it serves).
	 * A seller without the neutral building ability serves only its owner and the owner's allies.
	 */
	static boolean sellsToPlayer(final CSimulation game, final CUnit shop, final int player) {
		if (shop.isDead() || shop.isHidden()) {
			return false;
		}
		if (shop.getPlayerIndex() == player) {
			return true;
		}
		if (shop.getNeutralBuildingData() == null) {
			return shop.isUnitAlly(game.getPlayer(player));
		}
		return CAbilityNeutralBuilding.hasPatron(shop, player);
	}

	/** Whether the player may hire at least one of the heroes the building sells (the map's tech limits). */
	private boolean offersToPlayer(final CSimulation game, final CUnit shop) {
		final CAbilitySellUnits sell = heroSeller(game, shop);
		return (sell != null) && offersTo(game, sell, this.ui.localPlayer);
	}

	private static boolean offersTo(final CSimulation game, final CAbilitySellUnits sell, final CPlayer player) {
		for (final War3ID id : sell.getUnitsSold()) {
			final CUnitType type = game.getUnitData().getUnitType(id);
			if ((type != null) && type.isHero() && player.isTechtreeAllowedByMax(id)) {
				return true;
			}
		}
		return false;
	}

	static int tipCost(final String tip) {
		if (tip == null) {
			return -1;
		}
		final Matcher matcher = TIP_COST.matcher(ArenaRecipes.plain(tip).trim());
		return matcher.find() ? Integer.parseInt(matcher.group(1)) : -1;
	}

	private int dataCost(final CSimulation game, final War3ID id) {
		final CUnitType unitType = game.getUnitData().getUnitType(id);
		if (unitType != null) {
			return CAbilitySellUnits.getGoldCost(this.ui.localPlayer, unitType);
		}
		final CItemType itemType = game.getItemData().getItemType(id);
		return itemType == null ? -1 : itemType.getGoldCost();
	}

	// ---- the catalog of everything sold on the map

	private Map<String, Ware> catalog() {
		if (this.catalog != null) {
			return this.catalog;
		}
		final Map<String, Ware> byKey = new HashMap<>();
		final CSimulation game = this.ui.war3MapViewer.simulation;
		final AbilityDataUI dataUI = this.ui.war3MapViewer.getAbilityDataUI();
		for (final CUnit unit : game.getUnits()) {
			final String shop = unit.getUnitType().getName();
			for (final CAbility ability : unit.getAbilities()) {
				if (ability instanceof CAbilitySellItems) {
					for (final War3ID id : ((CAbilitySellItems) ability).getItemsSold()) {
						final ItemUI itemUI = dataUI.getItemUI(id);
						if (itemUI != null) {
							addWare(byKey, game, id, itemUI.getIconUI(), shop);
						}
					}
				}
				else if (ability instanceof CAbilitySellUnits) {
					for (final War3ID id : ((CAbilitySellUnits) ability).getUnitsSold()) {
						final CUnitType type = game.getUnitData().getUnitType(id);
						if ((type == null) || type.isHero()) {
							continue;
						}
						addWare(byKey, game, id, dataUI.getUnitUI(id), shop);
					}
				}
			}
		}
		for (final Ware ware : byKey.values()) {
			ware.parts = ArenaRecipes.parts(ware.uberTip);
			for (final ArenaRecipes.Part part : ware.parts) {
				for (final String name : part.names) {
					final Ware used = ArenaRecipes.find(byKey, name);
					if ((used != null) && (used != ware) && !used.into.contains(ware)) {
						used.into.add(ware);
					}
				}
			}
		}
		this.catalog = byKey;
		return byKey;
	}

	private void addWare(final Map<String, Ware> byKey, final CSimulation game, final War3ID id, final IconUI iconUI,
			final String shop) {
		if (iconUI == null) {
			return;
		}
		final String name = ArenaRecipes.name(iconUI.getToolTip());
		final String key = ArenaRecipes.key(name);
		if (key.isEmpty() || byKey.containsKey(key)) {
			return;
		}
		final Ware ware = new Ware();
		ware.id = id;
		ware.name = name;
		ware.tip = iconUI.getToolTip();
		ware.uberTip = iconUI.getUberTip();
		ware.icon = iconUI.getIcon();
		final int cost = tipCost(ware.tip);
		ware.cost = cost >= 0 ? cost : dataCost(game, id);
		ware.shop = shop;
		byKey.put(key, ware);
	}

	// ---- the chosen ware

	/** Shows an entry of this building, or a ware of the tree (sold here or elsewhere) when one is given. */
	private void select(final int index, final Ware ware) {
		this.selected = index;
		this.viewing = ware;
		this.gives.clear();
		this.tavernLines.clear();
		this.nodeCount = 0;
		this.intoCount = 0;
		this.abilityCount = 0;
		this.hasProperName = false;
		this.soldElsewhere = null;
		if ((index < 0) && (ware == null)) {
			return;
		}
		final Entry entry = index >= 0 ? this.entries[index] : null;
		if (this.mode == Mode.TAVERN) {
			selectHero(entry);
			return;
		}
		final Map<String, Ware> catalog = catalog();
		final Ware shown = ware != null ? ware : ArenaRecipes.find(catalog, entry.name);
		final String uberTip = ware != null ? ware.uberTip : entry.icon.getUberTip();
		this.detailName = ware != null ? ware.name : entry.name;
		final int cost = ware != null ? ware.cost : entry.cost;
		this.detailCost = cost < 0 ? "" : Integer.toString(cost);
		if ((ware != null) && (entry == null)) {
			this.soldElsewhere = this.ui.rootFrame.smashString("SMASH_HERO_ARENA_SOLD_AT", "Sold at %s").replace("%s",
					ware.shop);
		}
		this.gives.addAll(ArenaRecipes.gives(uberTip));
		if (this.gives.isEmpty()) {
			final String first = ArenaRecipes.firstLine(uberTip);
			if (first != null) {
				this.gives.add(first);
			}
		}
		buildTree(catalog, shown, this.detailName, cost, uberTip);
		if (shown != null) {
			for (final Ware into : shown.into) {
				if (this.intoCount >= MAX_INTO) {
					break;
				}
				this.intoWares[this.intoCount++] = into;
			}
		}
		final Entry buyable = entry != null ? entry : entryOf(ware);
		this.buyText = this.ui.rootFrame.smashString("SMASH_HERO_ARENA_BUY", "Buy");
		this.buyGold = buyable != null ? Math.max(0, dataCost(this.ui.war3MapViewer.simulation, buyable.id))
				: Math.max(0, cost);
		this.buyCost = (buyable == null) && (cost < 0) ? "" : Integer.toString(this.buyGold);
		this.noGoldText = this.ui.rootFrame.smashString("SMASH_HERO_ARENA_NO_GOLD", "Not enough gold");
		this.noStockText = this.ui.rootFrame.smashString("SMASH_HERO_ARENA_NO_STOCK", "Out of stock");
		this.ownedSignature = Long.MIN_VALUE;
	}

	private final Ware[] intoWares = new Ware[MAX_INTO];

	private Entry entryOf(final Ware ware) {
		if (ware == null) {
			return null;
		}
		for (int i = 0; i < this.entryCount; i++) {
			if (this.entries[i].id.equals(ware.id) || this.entries[i].key.equals(ArenaRecipes.key(ware.name))) {
				return this.entries[i];
			}
		}
		return null;
	}

	/** The entry the Buy button presses: the chosen one, or the box of the tree when this building sells it. */
	private Entry buyEntry() {
		if (this.viewing != null) {
			return entryOf(this.viewing);
		}
		return (this.selected >= 0) && (this.selected < this.entryCount) ? this.entries[this.selected] : null;
	}

	/** Why the shown ware can't be bought here now, or null when Buy works. */
	private String buyBlocked() {
		final Entry entry = buyEntry();
		if (entry == null) {
			// The "Sold at" line under the name already says why.
			return "";
		}
		if (entry.icon.getNumberOverlay() == 0) {
			return this.noStockText;
		}
		if (this.hud.gold() < this.buyGold) {
			return this.noGoldText;
		}
		return null;
	}

	private void buildTree(final Map<String, Ware> catalog, final Ware root, final String name, final int cost,
			final String uberTip) {
		final List<ArenaRecipes.Part> parts = root != null ? root.parts : ArenaRecipes.parts(uberTip);
		if ((parts == null) || parts.isEmpty()) {
			return;
		}
		final Node top = this.nodes[this.nodeCount++];
		set(top, root, name, cost, 0, -1);
		addParts(catalog, parts, 0, 1);
	}

	private void addParts(final Map<String, Ware> catalog, final List<ArenaRecipes.Part> parts, final int parent,
			final int depth) {
		final int first = this.nodeCount;
		for (final ArenaRecipes.Part part : parts) {
			for (int n = 0; n < Math.max(1, part.count); n++) {
				if (this.nodeCount >= this.nodes.length) {
					return;
				}
				// Of the alternatives ("A or B") the first that the map sells stands for the part.
				Ware ware = null;
				for (final String alternative : part.names) {
					ware = ArenaRecipes.find(catalog, alternative);
					if (ware != null) {
						break;
					}
				}
				final Node node = this.nodes[this.nodeCount++];
				set(node, ware, part.names[0], ware != null ? ware.cost : part.cost, depth, parent);
			}
		}
		if (depth >= 2) {
			return;
		}
		final int last = this.nodeCount;
		for (int i = first; i < last; i++) {
			final Ware ware = this.nodes[i].ware;
			if ((ware != null) && (ware.parts != null) && !ware.parts.isEmpty()) {
				addParts(catalog, ware.parts, i, depth + 1);
			}
		}
	}

	private static void set(final Node node, final Ware ware, final String name, final int cost, final int depth,
			final int parent) {
		node.ware = ware;
		node.name = name;
		node.cost = cost;
		node.costText = cost < 0 ? "" : Integer.toString(cost);
		node.depth = depth;
		node.parent = parent;
		node.owned = false;
	}

	/** What a hero starts with of an attribute and what a level adds: "22 + 2.7". */
	static String gain(final int start, final double perLevel) {
		return start + " + " + LauncherNumbers.decimals(perLevel, 1, GameLanguage.inGame());
	}

	private void selectHero(final Entry entry) {
		if (entry == null) {
			return;
		}
		final CSimulation game = this.ui.war3MapViewer.simulation;
		final CUnitType type = game.getUnitData().getUnitType(entry.id);
		this.detailName = entry.name;
		this.detailCost = entry.costText;
		this.buyText = this.ui.rootFrame.smashString("SMASH_HERO_ARENA_CHOOSE", "Choose");
		this.buyCost = entry.cost > 0 ? entry.costText : "";
		if (type == null) {
			return;
		}
		final List<String> names = type.getHeroProperNames();
		if ((names != null) && !names.isEmpty() && (names.get(0) != null) && !names.get(0).isEmpty()) {
			this.tavernLines.add(names.get(0));
			this.hasProperName = true;
		}
		this.tavernLines.add(gain(type.getStartingStrength(), type.getStrengthPerLevel()));
		this.tavernLines.add(gain(type.getStartingAgility(), type.getAgilityPerLevel()));
		this.tavernLines.add(gain(type.getStartingIntelligence(), type.getIntelligencePerLevel()));
		final List<CUnitAttack> attacks = type.getAttacks();
		if ((attacks != null) && !attacks.isEmpty()) {
			final CUnitAttack attack = attacks.get(0);
			this.tavernLines.add(this.ui.rootFrame.smashString("SMASH_HERO_ARENA_RANGE", "Range %d / %.2f s")
					.replace("%d", Integer.toString(attack.getRange()))
					.replace("%.2f", LauncherNumbers.decimals(attack.getCooldownTime(), 2, GameLanguage.inGame())));
		}
		if (this.tavernCount > 1) {
			this.tavernLines.add(this.ui.rootFrame.smashString("SMASH_HERO_ARENA_TAVERN", "Tavern: %s").replace("%s",
					entry.sellerName));
		}
		final String first = ArenaRecipes.firstLine(entry.uberTip);
		if (first != null) {
			this.gives.add(first);
		}
		final AbilityDataUI dataUI = this.ui.war3MapViewer.getAbilityDataUI();
		for (final War3ID skill : type.getHeroAbilityList()) {
			if (this.abilityCount >= this.abilityIcons.length) {
				break;
			}
			if (HeroArenaHud.isAttributeBonus(game.getAbilityData(), skill)) {
				continue;
			}
			final AbilityUI abilityUI = dataUI.getUI(skill);
			final IconUI learn = abilityUI == null ? null : abilityUI.getLearnIconUI();
			if (learn == null) {
				continue;
			}
			this.abilityIcons[this.abilityCount] = learn.getIcon();
			this.abilityTips[this.abilityCount] = learn.getUberTip();
			this.abilityCount++;
		}
	}

	/** Marks the boxes of the tree the hero already carries; checked again only when the inventory changes. */
	private void updateOwned() {
		final CUnit hero = this.ui.arenaHudBuyer();
		final CAbilityInventory inventory = hero == null ? null : hero.getInventoryData();
		final long signature = itemSignature(hero);
		if (signature == this.ownedSignature) {
			return;
		}
		this.ownedSignature = signature;
		for (int i = 0; i < this.nodeCount; i++) {
			this.nodes[i].owned = false;
		}
		if (inventory == null) {
			return;
		}
		for (int s = 0; s < inventory.getItemCapacity(); s++) {
			final CItem item = inventory.getItemInSlot(s);
			if (item == null) {
				continue;
			}
			final String key = itemKey(item.getTypeId());
			// One carried item ticks one box only.
			for (int i = 1; i < this.nodeCount; i++) {
				final Node node = this.nodes[i];
				if (!node.owned && key.equals(ArenaRecipes.key(node.name))) {
					node.owned = true;
					break;
				}
			}
		}
	}

	private String itemKey(final War3ID typeId) {
		String key = this.itemKeys.get(typeId);
		if (key == null) {
			final ItemUI itemUI = this.ui.war3MapViewer.getAbilityDataUI().getItemUI(typeId);
			key = itemUI == null ? "" : ArenaRecipes.key(ArenaRecipes.name(itemUI.getName()));
			this.itemKeys.put(typeId, key);
		}
		return key;
	}

	// ---- drawing

	/** Follows the selection and the hero's items; reads the simulation, so it runs while it is held. */
	void refresh() {
		if (this.layout == null) {
			return;
		}
		follow();
		if (isOpen() && (this.mode == Mode.SHOP)) {
			updateOwned();
		}
	}

	void render(final SpriteBatch batch, final long now) {
		if ((this.layout == null) || !isOpen()) {
			return;
		}
		final float[] w = this.window;
		if (isModal()) {
			batch.setColor(0, 0, 0, 0.55f);
			batch.draw(this.hud.white(), this.hud.worldX(0), this.hud.worldY(0), this.hud.worldW(this.layout.width),
					this.hud.worldH(this.layout.height));
			batch.setColor(Color.WHITE);
		}
		// The menu background and the gaps of its border art are see-through; nothing of the world (bars, messages)
		// may show through the window.
		batch.setColor(0.03f, 0.03f, 0.03f, 1f);
		batch.draw(this.hud.white(), this.hud.worldX(w[0]), this.hud.worldY(w[1]), this.hud.worldW(w[2]),
				this.hud.worldH(w[3]));
		batch.setColor(Color.WHITE);
		this.menu.draw(batch, this.hud.worldX(w[0]), this.hud.worldY(w[1]), this.hud.worldW(w[2]), this.hud.worldH(w[3]));
		final BitmapFont titleFont = this.hud.tipFont();
		this.rect[0] = w[0];
		this.rect[1] = (w[1] + w[3]) - pad() - titleHeight();
		this.rect[2] = w[2];
		this.rect[3] = titleHeight();
		textColored(batch, titleFont, this.title, this.rect, GOLD, Align.center);
		if (this.mode == Mode.TAVERN) {
			renderTavernList(batch);
		}
		else {
			renderStock(batch, now);
		}
		// The line between the list and the chosen ware.
		final float divider = rightLeft() - dp(this.layout.tablet ? 10 : 6);
		batch.setColor(LINE.r, LINE.g, LINE.b, 0.7f);
		batch.draw(this.hud.white(), this.hud.worldX(divider), this.hud.worldY(w[1] + pad()), this.hud.worldW(dp(1)),
				this.hud.worldH(contentTop() - w[1] - (2 * pad())));
		batch.setColor(Color.WHITE);
		if (this.mode == Mode.TAVERN) {
			renderHero(batch);
		}
		else {
			renderWare(batch);
		}
		renderClose(batch);
	}

	private void entryRect(final int index, final float[] out) {
		final Entry entry = this.entries[index];
		if (this.mode == Mode.TAVERN) {
			final float columnWidth = leftWidth() / Math.max(1, this.groups);
			out[0] = this.window[0] + pad() + (entry.column * columnWidth);
			out[1] = (listTop() - ((entry.row + 1) * rowHeight())) + this.listScroll + dp(2);
			out[2] = columnWidth - dp(8);
			out[3] = rowHeight() - dp(4);
			// Rows scrolled out of the list are neither drawn nor hit.
			if ((out[1] < (listBottom() - 0.5f)) || ((out[1] + out[3]) > (listTop() + 0.5f))) {
				out[2] = 0;
			}
			return;
		}
		final float size = iconSize();
		out[0] = this.window[0] + pad() + (entry.column * cellWidth()) + ((cellWidth() - size) / 2);
		out[1] = contentTop() - dp(6) - (entry.row * cellHeight()) - size;
		out[2] = size;
		out[3] = size;
	}

	private void renderStock(final SpriteBatch batch, final long now) {
		for (int i = 0; i < this.entryCount; i++) {
			final Entry entry = this.entries[i];
			entryRect(i, this.rect);
			icon(batch, entry.icon.getTexture(), this.rect, i == this.selected ? 1f : 0.9f);
			final float cooldown = entry.icon.cooldownLeft(now);
			if (cooldown > 0) {
				batch.setColor(0, 0, 0, 0.6f);
				batch.draw(this.hud.white(), this.hud.worldX(this.rect[0]), this.hud.worldY(this.rect[1]),
						this.hud.worldW(this.rect[2]), this.hud.worldH(this.rect[3] * cooldown));
				batch.setColor(Color.WHITE);
			}
			final int stock = entry.icon.getNumberOverlay();
			if (stock >= 0) {
				this.badge[0] = (this.rect[0] + this.rect[2]) - dp(20);
				this.badge[1] = this.rect[1];
				this.badge[2] = dp(20);
				this.badge[3] = dp(18);
				this.hud.fill(batch, this.badge, 0, 0, 0, 0.7f);
				this.hud.text(batch, this.hud.smallFont(), number(stock), this.badge, Color.WHITE);
			}
			this.hud.outline(batch, this.rect, i == this.selected ? GREEN : this.color.set(0, 0, 0, 1), dp(i == this.selected ? 2.5f : 1));
			cost(batch, entry.costText, this.rect[0] + (this.rect[2] / 2), this.rect[1] - dp(2));
		}
	}

	private final float[] badge = new float[4];
	private final String[] numbers = new String[100];

	private String number(final int value) {
		if ((value < 0) || (value >= this.numbers.length)) {
			return Integer.toString(value);
		}
		if (this.numbers[value] == null) {
			this.numbers[value] = Integer.toString(value);
		}
		return this.numbers[value];
	}

	private void renderTavernList(final SpriteBatch batch) {
		final float left = this.window[0] + pad();
		final float columnWidth = leftWidth() / Math.max(1, this.groups);
		final float header = headerHeight();
		final BitmapFont font = this.hud.smallFont();
		for (int g = 0; g < this.groups; g++) {
			final int attribute = this.groupAttribute[g];
			this.rect[0] = left + (g * columnWidth);
			this.rect[1] = contentTop() - header;
			this.rect[2] = header;
			this.rect[3] = header;
			icon(batch, this.attributeIcons[attribute], this.rect, 1f);
			this.rect[0] += header + dp(6);
			this.rect[2] = columnWidth - header - dp(6);
			// In a narrow column the count goes first, then the size of the name.
			final float room = this.hud.worldW(this.rect[2] - dp(4));
			String title = this.groupHeaders[g];
			BitmapFont titleFont = this.hud.tipFont();
			if (textWidth(titleFont, title) > room) {
				title = attributeName(attribute);
				if (textWidth(titleFont, title) > room) {
					titleFont = font;
					if (textWidth(titleFont, title) > room) {
						title = cut(titleFont, title, this.rect[2] - dp(4));
					}
				}
			}
			textColored(batch, titleFont, title, this.rect, ATTRIBUTE_COLORS[attribute], Align.left);
		}
		for (int i = 0; i < this.entryCount; i++) {
			final Entry entry = this.entries[i];
			entryRect(i, this.rect);
			if (this.rect[2] <= 0) {
				continue;
			}
			final float rowLeft = this.rect[0];
			final float rowBottom = this.rect[1];
			final float rowWidth = this.rect[2];
			final float rowHeight = this.rect[3];
			final boolean taken = entry.sell.getStock(entry.id) <= 0;
			if (i == this.selected) {
				this.hud.fill(batch, this.rect, 0.45f, 0.35f, 0.05f, 0.45f);
				this.hud.outline(batch, this.rect, GOLD, dp(1.5f));
			}
			this.rect[0] = rowLeft + dp(2);
			this.rect[1] = rowBottom + dp(2);
			this.rect[2] = rowHeight - dp(4);
			this.rect[3] = rowHeight - dp(4);
			icon(batch, entry.texture, this.rect, taken ? 0.35f : 1f);
			this.hud.outline(batch, this.rect, this.color.set(0, 0, 0, 1), dp(1));
			final float textLeft = rowLeft + rowHeight + dp(4);
			final float textWidth = (rowLeft + rowWidth) - textLeft - dp(2);
			if (entry.cutWidth != textWidth) {
				// Cut once per width, not every frame.
				entry.cutWidth = textWidth;
				entry.lineCut = cut(font, entry.line, textWidth);
				entry.loreCut = entry.lore == null ? null : cut(font, entry.lore, textWidth);
			}
			this.rect[0] = textLeft;
			this.rect[1] = rowBottom + (rowHeight / 2);
			this.rect[2] = textWidth;
			this.rect[3] = rowHeight / 2;
			textColored(batch, font, entry.lineCut, this.rect, taken ? Color.GRAY : GOLD, Align.left);
			this.rect[1] = rowBottom;
			textColored(batch, font, entry.loreCut, this.rect, taken ? Color.DARK_GRAY : Color.LIGHT_GRAY, Align.left);
		}
		final float max = maxScroll();
		if (max > 0) {
			// Where the list stands, a thin bar at its right edge.
			final float trackTop = listTop();
			final float track = trackTop - listBottom();
			final float bar = Math.max(dp(16), (track * track) / (track + max));
			this.rect[0] = (left + leftWidth()) - dp(3);
			this.rect[1] = trackTop - bar - ((track - bar) * (this.listScroll / max));
			this.rect[2] = dp(3);
			this.rect[3] = bar;
			this.hud.fill(batch, this.rect, LINE.r, LINE.g, LINE.b, 0.8f);
		}
	}

	/** The text cut with "..." to the width; allocates, so it is called only when the width changes. */
	private String cut(final BitmapFont font, final String text, final float width) {
		final String plain = text.indexOf('|') >= 0 ? ArenaRecipes.plain(text) : text;
		final float worldWidth = this.hud.worldW(width);
		this.glyphs.setText(font, plain);
		if (this.glyphs.width <= worldWidth) {
			return plain;
		}
		int end = plain.length();
		while (end > 0) {
			end--;
			this.glyphs.setText(font, plain.substring(0, end) + "...");
			if (this.glyphs.width <= worldWidth) {
				return plain.substring(0, end).trim() + "...";
			}
		}
		return "";
	}

	private void renderWare(final SpriteBatch batch) {
		if ((this.selected < 0) && (this.viewing == null)) {
			return;
		}
		final float left = rightLeft();
		final float width = rightWidth();
		final float top = contentTop();
		final float size = dp(this.layout.tablet ? 56 : 44);
		this.detailIcon[0] = left;
		this.detailIcon[1] = top - size;
		this.detailIcon[2] = size;
		this.detailIcon[3] = size;
		final Texture texture = this.viewing != null ? this.viewing.icon
				: this.entries[this.selected].icon.getTexture();
		icon(batch, texture, this.detailIcon, 1f);
		this.hud.outline(batch, this.detailIcon, this.color.set(0, 0, 0, 1), dp(1));
		final BitmapFont nameFont = this.hud.tipFont();
		this.rect[0] = left + size + dp(10);
		this.rect[1] = top - (size / 2);
		this.rect[2] = width - size - dp(10);
		this.rect[3] = size / 2;
		textColored(batch, nameFont, this.detailName, this.rect, GOLD, Align.left);
		this.rect[1] = top - size;
		cost(batch, this.detailCost, this.rect[0] + dp(30), this.rect[1] + (this.rect[3] * 0.85f));
		if (this.soldElsewhere != null) {
			// A ware of another shop says where it is sold, under its name after its price.
			final float after = (this.detailCost.isEmpty() ? this.rect[0] : (this.costRect[0] + this.costRect[2]))
					+ dp(14);
			this.rect[2] = (this.rect[0] + this.rect[2]) - after;
			this.rect[0] = after;
			textColored(batch, this.hud.smallFont(), this.soldElsewhere, this.rect, Color.LIGHT_GRAY, Align.left);
		}
		float y = top - size - dp(8);
		if (!this.gives.isEmpty()) {
			// The bonuses in two columns, as the tooltip lists them; a lone summary line takes the whole width.
			final BitmapFont font = this.hud.smallFont();
			final float lineHeight = dp(this.layout.tablet ? 18 : 17);
			final int shown = Math.min(this.gives.size(), 8);
			final int columns = shown > 1 ? 2 : 1;
			int rows = (shown + columns - 1) / columns;
			if ((shown == 1) && (textWidth(font, this.gives.get(0)) > this.hud.worldW(width))) {
				final List<String> lines = LineBreaks.wrap(ArenaRecipes.plain(this.gives.get(0)),
						this.hud.worldW(width), line -> textWidth(font, line));
				rows = lines.size();
				for (int i = 0; i < rows; i++) {
					this.rect[0] = left;
					this.rect[1] = y - ((i + 1) * lineHeight);
					this.rect[2] = width;
					this.rect[3] = lineHeight;
					textColored(batch, font, lines.get(i), this.rect, Color.WHITE, Align.left);
				}
			}
			else {
				for (int i = 0; i < shown; i++) {
					this.rect[0] = left + ((i / rows) * (width / columns));
					this.rect[1] = y - (((i % rows) + 1) * lineHeight);
					this.rect[2] = width / columns;
					this.rect[3] = lineHeight;
					textColored(batch, font, this.gives.get(i), this.rect, Color.WHITE, Align.left);
				}
			}
			y -= (rows * lineHeight) + dp(8);
		}
		final float buttonHeight = dp(this.layout.tablet ? 48 : 44);
		final float intoHeight = this.intoCount > 0 ? dp(this.layout.tablet ? 44 : 36) : 0;
		final float bottom = this.window[1] + pad() + intoHeight + buttonHeight + dp(10);
		this.tree[0] = left;
		this.tree[1] = bottom;
		this.tree[2] = width;
		this.tree[3] = Math.max(0, y - bottom);
		renderTree(batch);
		// Buy stands in the middle under the tree.
		final float buttonWidth = Math.min(width, dp(this.layout.tablet ? 240 : 200));
		this.buy[0] = (left + (width / 2)) - (buttonWidth / 2);
		this.buy[1] = this.window[1] + pad() + intoHeight;
		this.buy[2] = buttonWidth;
		this.buy[3] = buttonHeight;
		final String reason = buyBlocked();
		renderButton(batch, reason == null);
		if ((reason != null) && !reason.isEmpty()) {
			// Why Buy is dim, in the gap between the tree and the button.
			this.rect[0] = left;
			this.rect[1] = this.buy[1] + this.buy[3];
			this.rect[2] = width;
			this.rect[3] = dp(10);
			textColored(batch, this.hud.smallFont(), reason, this.rect, RED, Align.center);
		}
		renderInto(batch, left, width, intoHeight);
	}

	private void renderTree(final SpriteBatch batch) {
		if (this.nodeCount == 0) {
			return;
		}
		final float box = Math.min(dp(this.layout.tablet ? 56 : 40), this.tree[3] / 3.6f);
		if (box < dp(20)) {
			return;
		}
		// As many levels as the tree has, so a recipe of plain parts gets the room between them for prices and lines.
		final int levels = countDepth(2) > 0 ? 3 : 2;
		final float levelHeight = this.tree[3] / levels;
		final int ones = countDepth(1);
		for (int i = 0; i < this.nodeCount; i++) {
			final Node node = this.nodes[i];
			float middle;
			if (node.depth == 0) {
				middle = this.tree[0] + (this.tree[2] / 2);
			}
			else if (node.depth == 1) {
				final int place = indexAtDepth(i, 1);
				middle = this.tree[0] + (((place + 0.5f) * this.tree[2]) / Math.max(1, ones));
			}
			else {
				// The parts of a part spread under it, within its share of the width.
				final Node parent = this.nodes[node.parent];
				final float share = this.tree[2] / Math.max(1, ones);
				final int siblings = countChildren(node.parent);
				final int place = childIndex(i);
				final float parentMiddle = parent.rect[0] + (parent.rect[2] / 2);
				middle = (parentMiddle - (share / 2)) + (((place + 0.5f) * share) / Math.max(1, siblings));
			}
			final float boxSize = node.depth == 2 ? box * 0.8f : box;
			node.rect[0] = middle - (boxSize / 2);
			// Parts on top, the ware they make under them: the deepest level is the top row.
			node.rect[1] = ((this.tree[1] + this.tree[3]) - ((levels - 1 - node.depth) * levelHeight)) - boxSize;
			node.rect[2] = boxSize;
			node.rect[3] = boxSize;
		}
		// Lines first, the boxes over them.
		for (int i = 1; i < this.nodeCount; i++) {
			final Node node = this.nodes[i];
			final Node parent = this.nodes[node.parent];
			final float parentX = parent.rect[0] + (parent.rect[2] / 2);
			final float childX = node.rect[0] + (node.rect[2] / 2);
			// From under the part's price down to the top of the ware it goes into.
			final float priceBottom = node.rect[1] - dp(18);
			final float parentTop = parent.rect[1] + parent.rect[3];
			final float barY = Math.max(parentTop + dp(3), (priceBottom + parentTop) / 2);
			line(batch, childX, Math.max(barY, priceBottom), childX, barY);
			line(batch, Math.min(parentX, childX), barY, Math.max(parentX, childX), barY);
			line(batch, parentX, barY, parentX, parentTop);
		}
		for (int i = 0; i < this.nodeCount; i++) {
			final Node node = this.nodes[i];
			final Texture texture = node.ware != null ? node.ware.icon : this.recipeIcon;
			icon(batch, texture, node.rect, 1f);
			this.hud.outline(batch, node.rect, node.owned ? GREEN : this.color.set(0, 0, 0, 1), dp(node.owned ? 2.5f : 1));
			if (node.owned && (this.check != null)) {
				final float s = node.rect[2] * 0.45f;
				batch.setColor(Color.WHITE);
				batch.draw(this.check, this.hud.worldX((node.rect[0] + node.rect[2]) - (s * 0.7f)),
						this.hud.worldY((node.rect[1] + node.rect[3]) - (s * 0.7f)), this.hud.worldW(s), this.hud.worldH(s));
			}
			else {
				cost(batch, node.costText, node.rect[0] + (node.rect[2] / 2), node.rect[1] - dp(2));
			}
		}
	}

	private int countDepth(final int depth) {
		int count = 0;
		for (int i = 0; i < this.nodeCount; i++) {
			if (this.nodes[i].depth == depth) {
				count++;
			}
		}
		return count;
	}

	private int indexAtDepth(final int node, final int depth) {
		int index = 0;
		for (int i = 0; i < node; i++) {
			if (this.nodes[i].depth == depth) {
				index++;
			}
		}
		return index;
	}

	private int countChildren(final int parent) {
		int count = 0;
		for (int i = 0; i < this.nodeCount; i++) {
			if (this.nodes[i].parent == parent) {
				count++;
			}
		}
		return count;
	}

	private int childIndex(final int node) {
		final int parent = this.nodes[node].parent;
		int index = 0;
		for (int i = 0; i < node; i++) {
			if (this.nodes[i].parent == parent) {
				index++;
			}
		}
		return index;
	}

	private void renderInto(final SpriteBatch batch, final float left, final float width, final float height) {
		if (this.intoCount == 0) {
			return;
		}
		final float size = height - dp(6);
		final BitmapFont font = this.hud.smallFont();
		this.rect[0] = left;
		this.rect[1] = this.window[1] + pad();
		this.rect[2] = dp(90);
		this.rect[3] = size;
		textColored(batch, font, this.ui.rootFrame.smashString("SMASH_HERO_ARENA_BUILDS_INTO", "Builds into"), this.rect,
				Color.LIGHT_GRAY, Align.left);
		for (int i = 0; i < this.intoCount; i++) {
			final float[] r = this.intoRects[i];
			r[0] = left + dp(96) + (i * (size + dp(6)));
			r[1] = this.window[1] + pad();
			r[2] = size;
			r[3] = size;
			if ((r[0] + size) > (left + width)) {
				r[2] = 0;
				continue;
			}
			icon(batch, this.intoWares[i].icon, r, 1f);
			this.hud.outline(batch, r, this.color.set(0, 0, 0, 1), dp(1));
		}
	}

	private void renderHero(final SpriteBatch batch) {
		if (this.selected < 0) {
			return;
		}
		final Entry entry = this.entries[this.selected];
		final float left = rightLeft();
		final float width = rightWidth();
		final float top = contentTop();
		final float size = dp(this.layout.tablet ? 64 : 48);
		this.detailIcon[0] = left;
		this.detailIcon[1] = top - size;
		this.detailIcon[2] = size;
		this.detailIcon[3] = size;
		icon(batch, entry.texture, this.detailIcon, 1f);
		this.hud.outline(batch, this.detailIcon, this.color.set(0, 0, 0, 1), dp(1));
		this.rect[0] = left + size + dp(10);
		this.rect[1] = top - (size / 2);
		this.rect[2] = width - size - dp(10);
		this.rect[3] = size / 2;
		textColored(batch, this.hud.tipFont(), this.detailName, this.rect, GOLD, Align.left);
		final BitmapFont font = this.hud.smallFont();
		final float lineHeight = dp(this.layout.tablet ? 20 : 17);
		float y = top - size - dp(6);
		int line = 0;
		if (this.hasProperName) {
			// The proper name sits under the hero's title.
			this.rect[1] = top - size;
			textColored(batch, font, this.tavernLines.get(line++), this.rect, Color.LIGHT_GRAY, Align.left);
		}
		for (int a = 0; (a < 3) && (line < this.tavernLines.size()); a++, line++) {
			this.rect[0] = left + (a * (width / 3));
			this.rect[1] = y - lineHeight;
			this.rect[2] = lineHeight;
			this.rect[3] = lineHeight;
			icon(batch, this.attributeIcons[a], this.rect, 1f);
			this.rect[0] += lineHeight + dp(4);
			this.rect[2] = (width / 3) - lineHeight - dp(4);
			textColored(batch, font, this.tavernLines.get(line), this.rect,
					a == entry.attribute ? GOLD : Color.WHITE, Align.left);
		}
		y -= lineHeight + dp(4);
		for (; line < this.tavernLines.size(); line++) {
			this.rect[0] = left;
			this.rect[1] = y - lineHeight;
			this.rect[2] = width;
			this.rect[3] = lineHeight;
			textColored(batch, font, this.tavernLines.get(line), this.rect, Color.WHITE, Align.left);
			y -= lineHeight;
		}
		final float buttonHeight = dp(this.layout.tablet ? 48 : 44);
		final float abilitySize = dp(this.layout.tablet ? 48 : 40);
		final float abilitiesBottom = this.window[1] + pad() + buttonHeight + dp(10);
		if (!this.gives.isEmpty()) {
			final float textTop = y - dp(6);
			final float textBottom = abilitiesBottom + abilitySize + dp(8);
			if (textTop > textBottom) {
				LineBreaks.setWrapped(this.glyphs, font, ArenaRecipes.plain(this.gives.get(0)), Color.WHITE,
						this.hud.worldW(width), Align.left);
				if (this.glyphs.height <= this.hud.worldH(textTop - textBottom)) {
					font.draw(batch, this.glyphs, this.hud.worldX(left), this.hud.worldY(textTop));
				}
			}
		}
		for (int i = 0; i < this.abilityCount; i++) {
			final float[] r = this.abilityRects[i];
			r[0] = left + (i * (abilitySize + dp(8)));
			r[1] = abilitiesBottom;
			r[2] = abilitySize;
			r[3] = abilitySize;
			icon(batch, this.abilityIcons[i], r, 1f);
			this.hud.outline(batch, r, this.color.set(0, 0, 0, 1), dp(1));
		}
		final float buttonWidth = Math.min(width, dp(this.layout.tablet ? 240 : 200));
		this.buy[0] = (left + (width / 2)) - (buttonWidth / 2);
		this.buy[1] = this.window[1] + pad();
		this.buy[2] = buttonWidth;
		this.buy[3] = buttonHeight;
		renderButton(batch, entry.sell.getStock(entry.id) > 0);
	}

	private void renderButton(final SpriteBatch batch, final boolean enabled) {
		final boolean down = enabled && (this.downHit == Hit.BUY);
		// The skin's button art lets the window show through; under it lies the window's own dark.
		final float edge = dp(3);
		this.rect[0] = this.buy[0] + edge;
		this.rect[1] = this.buy[1] + edge;
		this.rect[2] = this.buy[2] - (2 * edge);
		this.rect[3] = this.buy[3] - (2 * edge);
		this.hud.fill(batch, this.rect, 0.02f, 0.02f, 0.02f, 1f);
		(!enabled ? this.buttonDisabled : down ? this.buttonDown : this.button).draw(batch, this.hud.worldX(this.buy[0]), this.hud.worldY(this.buy[1]),
				this.hud.worldW(this.buy[2]), this.hud.worldH(this.buy[3]));
		final BitmapFont font = this.hud.tipFont();
		final Color textColor = enabled ? GOLD : Color.GRAY;
		if (this.buyCost.isEmpty()) {
			textColored(batch, font, this.buyText, this.buy, textColor, Align.center);
			return;
		}
		// "Buy (gold) 300", the three in the middle of the button.
		this.glyphs.setText(font, this.buyText);
		final float textWidth = this.glyphs.width / Math.max(1e-6f, this.hud.worldW(1));
		this.glyphs.setText(font, this.buyCost);
		final float costWidth = this.glyphs.width / Math.max(1e-6f, this.hud.worldW(1));
		final float coin = this.buy[3] * 0.5f;
		final float total = textWidth + dp(8) + coin + dp(4) + costWidth;
		final float start = (this.buy[0] + (this.buy[2] / 2)) - (total / 2);
		this.rect[0] = start;
		this.rect[1] = this.buy[1];
		this.rect[2] = textWidth;
		this.rect[3] = this.buy[3];
		textColored(batch, font, this.buyText, this.rect, textColor, Align.left);
		this.rect[0] = start + textWidth + dp(8);
		this.rect[1] = (this.buy[1] + (this.buy[3] / 2)) - (coin / 2);
		this.rect[2] = coin;
		this.rect[3] = coin;
		icon(batch, this.goldIcon, this.rect, enabled ? 1f : 0.5f);
		this.rect[0] += coin + dp(4);
		this.rect[1] = this.buy[1];
		this.rect[2] = costWidth;
		this.rect[3] = this.buy[3];
		textColored(batch, font, this.buyCost, this.rect, textColor, Align.left);
	}

	/** The round red X, its middle on the window's top right corner. */
	private void renderClose(final SpriteBatch batch) {
		final float cx = this.hud.worldX(this.close[0]);
		final float cy = this.hud.worldY(this.close[1]);
		final float rx = this.hud.worldW(this.close[2]);
		final float ry = this.hud.worldH(this.close[2]);
		batch.setColor(0.04f, 0.04f, 0.04f, 1f);
		batch.draw(this.hud.disc(), cx - (rx * 0.82f), cy - (ry * 0.82f), 2 * rx * 0.82f, 2 * ry * 0.82f);
		batch.setColor(this.downHit == Hit.CLOSE ? this.color.set(0.7f, 0.7f, 0.7f, 1f) : Color.WHITE);
		if (this.ring != null) {
			batch.draw(this.ring, cx - rx, cy - ry, 2 * rx, 2 * ry);
		}
		if (this.closeIcon != null) {
			batch.draw(this.closeIcon, cx - (rx * 0.5f), cy - (ry * 0.5f), rx, ry);
		}
		batch.setColor(Color.WHITE);
	}

	private void line(final SpriteBatch batch, final float x0, final float y0, final float x1, final float y1) {
		final float thickness = dp(1.5f);
		batch.setColor(LINE);
		batch.draw(this.hud.white(), this.hud.worldX(Math.min(x0, x1) - (thickness / 2)),
				this.hud.worldY(Math.min(y0, y1) - (thickness / 2)), this.hud.worldW(Math.abs(x1 - x0) + thickness),
				this.hud.worldH(Math.abs(y1 - y0) + thickness));
		batch.setColor(Color.WHITE);
	}

	private void icon(final SpriteBatch batch, final Texture texture, final float[] r, final float brightness) {
		if (texture == null) {
			this.hud.fill(batch, r, 0.1f, 0.1f, 0.1f, 0.9f);
			return;
		}
		batch.setColor(brightness, brightness, brightness, 1f);
		batch.draw(texture, this.hud.worldX(r[0]), this.hud.worldY(r[1]), this.hud.worldW(r[2]), this.hud.worldH(r[3]));
		batch.setColor(Color.WHITE);
	}

	/** A gold coin and the price, centred under a box whose bottom is at y. */
	private void cost(final SpriteBatch batch, final String text, final float middle, final float y) {
		if ((text == null) || text.isEmpty()) {
			return;
		}
		final BitmapFont font = this.hud.smallFont();
		this.glyphs.setText(font, text);
		final float textWidth = this.glyphs.width / Math.max(1e-6f, this.hud.worldW(1));
		final float coin = dp(this.layout.tablet ? 16 : 13);
		final float total = coin + dp(2) + textWidth;
		this.costRect[0] = middle - (total / 2);
		this.costRect[1] = y - coin;
		this.costRect[2] = coin;
		this.costRect[3] = coin;
		icon(batch, this.goldIcon, this.costRect, 1f);
		this.costRect[0] += coin + dp(2);
		this.costRect[2] = textWidth;
		textColored(batch, font, text, this.costRect, Color.WHITE, Align.left);
	}

	private final float[] costRect = new float[4];

	private float textWidth(final BitmapFont font, final String value) {
		this.glyphs.setText(font, ArenaRecipes.plain(value));
		return this.glyphs.width;
	}

	private void textColored(final SpriteBatch batch, final BitmapFont font, final String value, final float[] r,
			final Color textColor, final int align) {
		if ((value == null) || (font == null)) {
			return;
		}
		final String plain = value.indexOf('|') >= 0 ? ArenaRecipes.plain(value) : value;
		this.glyphs.setText(font, plain);
		final float width = this.glyphs.width;
		final float x = align == Align.center ? this.hud.worldX(r[0]) + ((this.hud.worldW(r[2]) - width) / 2)
				: align == Align.right ? (this.hud.worldX(r[0] + r[2]) - width) : this.hud.worldX(r[0]);
		final float y = this.hud.worldY(r[1]) + ((this.hud.worldH(r[3]) + this.glyphs.height) / 2);
		font.setColor(0, 0, 0, 1);
		font.draw(batch, plain, x + this.hud.worldW(dp(1)), y - this.hud.worldH(dp(1)));
		font.setColor(textColor);
		font.draw(batch, plain, x, y);
		font.setColor(Color.WHITE);
	}

	// ---- fingers, in console pixels with y up

	boolean covers(final float x, final float y) {
		if (!isOpen()) {
			return false;
		}
		return isModal() || ArenaHudLayout.inside(this.window, x, y)
				|| ArenaHudLayout.insideCircle(this.close, x, y, dp(4));
	}

	private int hitIndex;

	Hit hit(final float x, final float y) {
		this.hitIndex = -1;
		if (!isOpen()) {
			return Hit.OUTSIDE;
		}
		if (ArenaHudLayout.insideCircle(this.close, x, y, dp(6))) {
			return Hit.CLOSE;
		}
		if (!ArenaHudLayout.inside(this.window, x, y)) {
			return isModal() ? Hit.NONE : Hit.OUTSIDE;
		}
		if (ArenaHudLayout.inside(this.buy, x, y)) {
			return Hit.BUY;
		}
		for (int i = 0; i < this.entryCount; i++) {
			entryRect(i, this.rect);
			if (ArenaHudLayout.inside(this.rect, x, y)) {
				this.hitIndex = i;
				return Hit.ENTRY;
			}
		}
		if (this.mode == Mode.SHOP) {
			for (int i = 0; i < this.nodeCount; i++) {
				if (ArenaHudLayout.inside(this.nodes[i].rect, x, y)) {
					this.hitIndex = i;
					return Hit.NODE;
				}
			}
			for (int i = 0; i < this.intoCount; i++) {
				if ((this.intoRects[i][2] > 0) && ArenaHudLayout.inside(this.intoRects[i], x, y)) {
					this.hitIndex = i;
					return Hit.INTO;
				}
			}
		}
		return Hit.NONE;
	}

	/** @return whether the window takes the finger */
	boolean down(final float x, final float y) {
		final Hit hit = hit(x, y);
		if (hit == Hit.OUTSIDE) {
			return false;
		}
		this.downHit = hit;
		this.downIndex = this.hitIndex;
		this.scrolling = false;
		this.downY = (this.mode == Mode.TAVERN) && (x < (this.window[0] + pad() + leftWidth())) && (y < listTop())
				? y
				: Float.NaN;
		this.scrollStart = this.listScroll;
		return true;
	}

	void drag(final float x, final float y) {
		if (!Float.isNaN(this.downY) && (this.scrolling || (Math.abs(y - this.downY) > dp(10)))) {
			// A finger moved over the hero list scrolls it and picks nothing.
			this.scrolling = true;
			this.downHit = Hit.NONE;
			this.listScroll = Math.max(0, Math.min(maxScroll(), this.scrollStart + (y - this.downY)));
			return;
		}
		if ((this.downHit != Hit.NONE) && ((hit(x, y) != this.downHit) || (this.hitIndex != this.downIndex))) {
			this.downHit = Hit.NONE;
		}
	}

	void up(final float x, final float y) {
		final Hit hit = this.downHit;
		final int index = this.downIndex;
		this.downHit = Hit.NONE;
		this.downIndex = -1;
		this.downY = Float.NaN;
		if (this.scrolling) {
			this.scrolling = false;
			return;
		}
		if ((hit == Hit.NONE) || (hit(x, y) != hit) || (this.hitIndex != index)) {
			return;
		}
		switch (hit) {
		case CLOSE:
			this.closedFor = this.building;
			this.mode = Mode.NONE;
			break;
		case ENTRY:
			select(index, null);
			break;
		case NODE: {
			final Ware ware = this.nodes[index].ware;
			if (ware != null) {
				final Entry here = entryOf(ware);
				if (here != null) {
					select(indexOf(here), null);
				}
				else {
					select(-1, ware);
				}
			}
			break;
		}
		case INTO: {
			final Ware ware = this.intoWares[index];
			final Entry here = entryOf(ware);
			select(here != null ? indexOf(here) : -1, here != null ? null : ware);
			break;
		}
		case BUY: {
			if (this.mode == Mode.TAVERN) {
				final Entry hero = (this.selected >= 0) ? this.entries[this.selected] : null;
				if ((hero != null) && (hero.sell.getStock(hero.id) > 0)) {
					// The order the tavern's own button sends, to the tavern that sells this hero.
					this.ui.unitOrderListener.issueImmediateOrder(hero.seller.getHandleId(), hero.sell.getHandleId(),
							hero.id.getValue(), false);
				}
				break;
			}
			final Entry entry = buyEntry();
			if ((entry != null) && entry.icon.isVisible()) {
				entry.icon.onClick(com.badlogic.gdx.Input.Buttons.LEFT);
			}
			break;
		}
		default:
			break;
		}
	}

	private int indexOf(final Entry entry) {
		for (int i = 0; i < this.entryCount; i++) {
			if (this.entries[i] == entry) {
				return i;
			}
		}
		return -1;
	}

	/** Lets the window open again for the building closed last, as a new selection of it does. */
	void reset() {
		this.closedFor = null;
		this.building = null;
		this.mode = Mode.NONE;
		this.downHit = Hit.NONE;
	}
}
