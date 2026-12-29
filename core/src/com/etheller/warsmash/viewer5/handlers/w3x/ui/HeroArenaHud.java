package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.Arrays;
import java.util.function.BooleanSupplier;
import java.util.List;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.TimeUtils;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.input.touch.PointerEvent;
import com.etheller.warsmash.input.touch.TouchHudDivider;
import com.etheller.warsmash.input.touch.TouchHudGeometry;
import com.etheller.warsmash.input.touch.TouchHudLayout;
import com.etheller.warsmash.input.touch.TouchHudLayout.Element;
import com.etheller.warsmash.input.touch.ArenaSetting;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.util.KeyMarks;
import com.etheller.warsmash.util.LineBreaks;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.TooltipText;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.UnitIconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.ArenaHudModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.units.GameObject;

/**
 * The console of the Hero Arena scheme, which takes the place of the classic one: the minimap in the bottom left
 * corner, the selected unit's portrait, bars, inventory and buffs at the bottom middle, and on the right a block of round
 * buttons for the thumb (Attack and the spells) that the player can move and resize. Everything a button does is what
 * the classic console's button does: the same command card and inventory buttons are clicked, so the game sees only
 * ordinary orders. The classic console stays made and is only hidden, so switching schemes is immediate.
 */
final class HeroArenaHud implements Disposable {
	private static final String RING = "UI\\Widgets\\Glues\\GlueScreen-RadioButton-Background.blp";
	private static final String GLOW = "UI\\Console\\Human\\GenericGlow2_32.blp";
	private static final String PORTRAIT_FRAME = "UI\\Console\\Reforged\\observer-portrait-background.blp";
	private static final String HP_FILL = "UI\\Feedback\\HpBarConsole\\human-healthbar-fill.blp";
	private static final String XP_FILL = "UI\\Feedback\\XPBar\\human-bigbar-fill.blp";
	/** The gold plate the bars of a hero stand on over its head in the world; it frames the console bars the same. */
	private static final String HERO_FRAME = "UI\\Feedback\\HeroFrame\\heroframe_background.blp";
	private static final String LAST_HIT_ICON = "ReplaceableTextures\\CommandButtons\\BTNChestOfGold.blp";
	private static final String HEROES_ON_ICON = "ReplaceableTextures\\CommandButtons\\BTNHeroPaladin.blp";
	private static final String HEROES_OFF_ICON = "ReplaceableTextures\\CommandButtonsDisabled\\DISBTNHeroPaladin.blp";
	/** The cursor sheet of the Human cursors, 8 by 4 cells: the target cursor marks the locked target and the aim. */
	private static final String CURSOR = "UI\\Cursor\\HumanCursor.dds";
	private static final int CURSOR_COLUMN = 1;
	private static final int CURSOR_ROW = 2;
	private static final int CURSOR_COLUMNS = 8;
	private static final int CURSOR_ROWS = 4;
	private static final String SLOT_FILLER = "UI\\Widgets\\Console\\NightElf\\nightelf-inventory-slotfiller.blp";
	/** The Reforged look: its brighter bar fills. */
	private static final String HP_FILL_REFORGED = "UI\\Feedback\\HpBarConsole\\human-healthbar-fill_Redux_v1.blp";
	/** The frame of one inventory slot: the console frame of one slot of a transport's cargo. */
	private static final String SLOT_BORDER = "UI\\Widgets\\Console\\Human\\human-transport-slot.blp";
	/** The left piece of the race's console, whose bezel round the minimap the classic console draws. */
	private static final String ATTACK_RING = "ReplaceableTextures\\Selection\\SelectionCircleLarge.dds";
	private static final String MINIMAP_TILE = "UI\\Console\\Human\\HumanUITile01.blp";
	private static final String CELL_TILE = "UI\\Console\\Human\\HumanUITile03.blp";
	/**
	 * Where the first inventory cell of the console's third tile lies in its 512 picture (the Reforged pictures are the
	 * same layout larger): left, top, and the side of the cell, in pixels. Every race's tile has it there.
	 */
	private static final float CELL_LEFT = 3f;
	private static final float CELL_TOP = 282f;
	private static final float CELL_SIDE = 73f;
	/** The rim of the cell's own frame, which the item's icon stands inside. */
	private static final float CELL_RIM = 4f;
	/** Where the minimap's black square lies in that picture, as shares of its width and height from the top left. */
	private static final float TILE_LEFT = 0.0366f;
	private static final float TILE_RIGHT = 0.581f;
	private static final float TILE_TOP = 0.4336f;
	private static final float TILE_BOTTOM = 0.973f;
	/** How much of the bezel round that square is used on each side, as shares of the picture. */
	private static final float BEZEL_LEFT = 0.021f;
	private static final float BEZEL_RIGHT = 0.014f;
	private static final float BEZEL_TOP = 0.030f;
	private static final float BEZEL_BOTTOM = 0.012f;
	private static final String NUMBER_OVERLAY = "UI\\Widgets\\Console\\Human\\CommandButton\\human-button-lvls-overlay.blp";
	private static final String ATTACK = "ReplaceableTextures\\CommandButtons\\BTNAttack.blp";
	private static final String CANCEL = "ReplaceableTextures\\CommandButtons\\BTNCancel.blp";
	private static final String MORE = "ReplaceableTextures\\CommandButtons\\BTNSpellBookBLS.blp";
	private static final String TIP_BACKGROUND = "UI\\Widgets\\ToolTips\\Human\\human-tooltip-background.blp";
	/** The ability code of the Attribute Bonus skill, which gets its own button right of the bars. */
	private static final String ATTRIBUTE_BONUS_CODE = "Aamk";
	/** The area of the portrait frame's picture (256 square) that holds the arch, as the Classic fallback frame draws it. */
	private static final float FRAME_U = 172f / 256f;
	private static final float FRAME_V = 204f / 256f;
	/** How far the 3D portrait reaches under the bezel on each side. */
	private static final float PORTRAIT_UNDER_DP = 1.5f;
	private static final float WINDOW_LEFT = 0f;
	private static final float WINDOW_RIGHT = 1f;
	private static final float WINDOW_TOP = 0f;
	private static final float WINDOW_BOTTOM = 1f;
	/** The ring picture's dark disc stops here; the icon is cut to that circle. */
	private static final float RING_INNER = 0.63f;
	/** The height of the seconds on a button that cools down, in radii of a round and in sides of a square one. */
	private static final float ROUND_COOLDOWN_NUMBER = 0.7f;
	private static final float SQUARE_COOLDOWN_NUMBER = 0.5f;
	/** The learn plus's size in radii of its button; {@link ArenaLearnTap} says where it stands and what a tap on it is. */
	private static final float PLUS_SIZE = 0.5f;
	/** The numbers {@link #learnTap} knows the skill buttons by: the arcs', the Attribute Bonus button, the fan's. */
	private static final int ATTRIBUTE_BUTTON = ArenaHudLayout.ABILITY_SLOTS;
	private static final int FIRST_FAN_BUTTON = ATTRIBUTE_BUTTON + 1;
	/** How much of the icon's picture the round cut takes, so that the icon's own border is left out. */
	private static final float ICON_USED = 0.44f;
	private static final int FAN_SEGMENTS = 32;
	/** How many buttons the more fan holds; a card has twelve places, so this is never reached. */
	private static final int FAN_MAX = 12;
	static final long ATTACK_FLASH_MILLIS = 450;
	private static final float SLOP_DP = 10;
	/** From the middle of the wheel of an aimed skill to its rim: the finger's way for the whole range. */
	private static final float WHEEL_DP = 62;
	private static final float WHEEL_TABLET_DP = 78;
	private static final Color GOLD = new Color(1f, 0.83f, 0.07f, 1f);
	private static final Color HP_COLOR = new Color(0.1f, 0.85f, 0.1f, 1f);
	private static final Color MANA_COLOR = new Color(0.2f, 0.45f, 1f, 1f);
	private static final Color XP_COLOR = new Color(0.55f, 0.25f, 0.85f, 1f);

	/** What a finger pressed on the console. */
	enum Part {
		NONE, ATTACK, DENY, LASTHIT, HEROES, ABILITY, ATTRIBUTE, ITEM, BUFF, PORTRAIT, WINDOW, GRID, ROW, MINION, FAN
	}

	/** One round button on the right: a spell of the hero, or a command of another unit. */
	static final class Slot {
		boolean shown;
		Texture texture;
		/** The skill as the hero's list has it, null for a command that is no skill. */
		War3ID skill;
		/** The button that opens the fan of the buttons that did not fit the arcs. */
		boolean more;
		int abilityHandleId;
		int orderId;
		int level;
		int maxLevel;
		boolean learnable;
		/** The button opens a menu (a spell book): the card then shows what is inside it. */
		boolean menu;
		/** Whether the button can be pressed to act: a spell learned and on the card, or a command. */
		boolean usable;
		boolean active;
		boolean autoCast;
		/** The order that turns the skill's autocast on, or off while it is on; 0 for a button without one. */
		int autoCastOrderId;
		boolean notEnoughMana;
		long cooldownEndMillis;
		float cooldownMax;
		/** The card's button the slot was made from, which a cooldown is followed by while it is still there. */
		CommandCardIcon source;
		final CooldownNumber cooldownNumber = new CooldownNumber();
		String tip;
		String uberTip;
		String learnTip;
		String learnUberTip;
		String levelText;

		void clear() {
			this.shown = false;
			this.texture = null;
			this.skill = null;
			this.more = false;
			this.abilityHandleId = 0;
			this.orderId = 0;
			this.level = 0;
			this.maxLevel = 0;
			this.learnable = false;
			this.menu = false;
			this.usable = false;
			this.active = false;
			this.autoCast = false;
			this.autoCastOrderId = 0;
			this.notEnoughMana = false;
			this.cooldownEndMillis = 0;
			this.cooldownMax = 0;
			this.source = null;
			this.tip = null;
			this.uberTip = null;
			this.learnTip = null;
			this.learnUberTip = null;
			this.levelText = null;
		}

		void copyFrom(final Slot other) {
			this.shown = other.shown;
			this.texture = other.texture;
			this.skill = other.skill;
			this.more = other.more;
			this.abilityHandleId = other.abilityHandleId;
			this.orderId = other.orderId;
			this.level = other.level;
			this.maxLevel = other.maxLevel;
			this.learnable = other.learnable;
			this.menu = other.menu;
			this.usable = other.usable;
			this.active = other.active;
			this.autoCast = other.autoCast;
			this.autoCastOrderId = other.autoCastOrderId;
			this.notEnoughMana = other.notEnoughMana;
			this.cooldownEndMillis = other.cooldownEndMillis;
			this.cooldownMax = other.cooldownMax;
			this.source = other.source;
			this.tip = other.tip;
			this.uberTip = other.uberTip;
			this.learnTip = other.learnTip;
			this.learnUberTip = other.learnUberTip;
			this.levelText = other.levelText;
		}

		/**
		 * Every frame: what is left is the button's own, which follows the game. While an aim has the card's place it
		 * runs on as fast as the game does.
		 */
		void followCooldown(final long before, final long now, final float gameSpeed) {
			if ((this.source != null) && this.source.isVisible()
					&& (this.source.getAbilityHandleId() == this.abilityHandleId)
					&& (this.source.getOrderId() == this.orderId)) {
				this.cooldownMax = this.source.getCooldownMax();
				this.cooldownEndMillis = now + (long) (this.source.cooldownSecondsLeft(now) * 1000);
			}
			else if (this.cooldownEndMillis > before) {
				this.cooldownEndMillis += (long) ((now - before) * (1 - gameSpeed));
			}
		}

		float cooldownLeft(final long now) {
			if ((this.cooldownEndMillis <= now) || (this.cooldownMax <= 0)) {
				return 0;
			}
			return Math.min(1, ((this.cooldownEndMillis - now) / 1000f) / this.cooldownMax);
		}
	}

	private final MeleeUI ui;
	private final ArenaHudLayout layout = new ArenaHudLayout();
	private final float[] screen = new float[HudScreen.SIZE];
	private final float[] usualDesign = new float[4];
	private final float[] placedDesign = new float[4];
	private final float[] placedPixels = new float[4];
	private final float[] groupColumn = new float[4];
	private final Slot attackSlot = new Slot();
	/** The small Deny button beside Attack, shown with the hero's Attack button. */
	private final Slot denySlot = new Slot();
	/** The optional Last Hit and heroes-only buttons between Attack and the spells. */
	private final Slot lastHitSlot = new Slot();
	private final Slot heroesSlot = new Slot();
	private Texture heroesOnIcon;
	private Texture heroesOffIcon;
	private final Slot attributeSlot = new Slot();
	private final Slot[] slots = new Slot[ArenaHudLayout.ABILITY_SLOTS];
	/** The buttons past the arcs, which the last arc button ("more") opens as a fan. */
	private final Slot[] fanSlots = new Slot[FAN_MAX];
	private final float[][] fanCircles = new float[FAN_MAX][3];
	private int fanCount;
	private boolean fanOpen;
	private Texture moreIcon;
	private final List<CommandCardIcon> skillIcons = new java.util.ArrayList<>();
	/** The buttons of minions no skill made, and the unit type each stands for. */
	private final Slot[] minionSlots = new Slot[ArenaHudLayout.MINION_SLOTS];
	private final War3ID[] minionTypes = new War3ID[ArenaHudLayout.MINION_SLOTS];
	private final float[] minionLife = new float[ArenaHudLayout.MINION_SLOTS];
	private final int[] minionCount = new int[ArenaHudLayout.MINION_SLOTS];
	/** While a finger dragged from a minion's button aims: the skill or the unit type of the group it orders. */
	private boolean minionAim;
	/** The chain gesture: a finger from a minion's button over a skill the minions share and on to the target. */
	private final ArenaChainGesture chain = new ArenaChainGesture();
	private final ArenaMinions.ChainSkill chainStatus = new ArenaMinions.ChainSkill();
	private final float[] chainArea = new float[ArenaHudLayout.ABILITY_SLOTS];
	private final float[] chainGround = new float[2];
	private final int[] chainKind = new int[1];
	/** Whether the gesture shows its skills: some skill of the hero is one the minions of the button have too. */
	private boolean chainOn;
	private long chainRefreshMillis;
	private ArenaChainGesture.Over chainOver = ArenaChainGesture.Over.SOURCE;
	private int chainOverSkill = -1;
	/** What the chosen skill found under the finger when it last moved: whether a unit, where it stands, how many take it. */
	private boolean chainUnitFound;
	private float chainUnitX;
	private float chainUnitY;
	private boolean chainUnitAllied;
	private int chainTaken;
	/** The skill button the chain gesture is over, drawn lit, and the one the minions cannot cast now, drawn grey. */
	private Slot chainHot;
	private Slot chainGrey;
	/** The minion button tapped last (a part and an index as one number) and when; -1 for none. */
	private int lastMinionTap = -1;
	private long lastMinionTapMillis;
	/** A tap on a minion button of a unit type that waits to see whether a second tap follows; -1 for none. */
	private int pendingSelect = -1;
	private War3ID aimSkill;
	private War3ID aimType;
	private final float[] fan = new float[FAN_SEGMENTS * 20];
	private final float[] radiusQuads = new float[RADIUS_SEGMENTS * 20];
	private final float[] ringQuad = new float[20];
	private final GlyphLayout glyphs = new GlyphLayout();
	private final Color color = new Color();
	private final Vector2 point = new Vector2();
	private final Vector3 worldPoint = new Vector3();
	private Texture white;
	private Texture disc;
	private Texture ring;
	private Texture glow;
	private Texture portraitFrame;
	private Texture hpFill;
	private Texture cursor;
	private final Texture[] raceEdge = new Texture[ArenaFrameRace.COUNT];
	private final Texture[] raceNine = new Texture[ArenaFrameRace.COUNT];
	private Texture xpFill;
	private Texture heroFrame;
	private Texture slotFiller;
	private Texture slotBorder;
	private Texture slotCell;
	private Texture minimapTile;
	private Texture attackRing;
	private HeroArenaRoster.Slot ownHero;
	private final String[] levelBadgeTexts = new String[HeroArenaRoster.MAX_LEVEL + 1];
	private final String[] clockTexts = new String[1000];
	private final float[] statusBox = new float[4];
	/** Whether the portrait scene shows a model now: a dead hero is then dimmed over it, not replaced by its icon. */
	private boolean portraitModelShown;
	private Texture deadIcon;
	private War3ID deadIconType;
	private final float[] slotInner = new float[4];
	/** The race of the last unit shown, whose frame the minimap wears. */
	private int minimapRace = ArenaFrameRace.HUMAN;
	private final float[] barsBox = new float[4];
	private final float[] plateBox = new float[4];
	private final ArenaAttackButton attackButton = new ArenaAttackButton();
	private final ArenaCastWheel wheel = new ArenaCastWheel();
	private final ArenaCastGuide cast;
	private final ArenaLearnTap learnTap = new ArenaLearnTap(FIRST_FAN_BUTTON + FAN_MAX);
	/** Where the aiming finger is, in console pixels, and what letting go there would do; null for nothing. */
	private float aimX;
	private float aimY;
	private ArenaAttackButton.Aim aim;
	/** Whether the finger on Attack came down as Attack, not as the Cancel of an aimed spell. */
	private boolean attackPress;
	private Texture numberOverlay;
	private Texture plus;
	private Texture attackIcon;
	private Texture cancelIcon;
	private Texture tipBackground;
	private BitmapFont smallFont;
	private BitmapFont barFont;
	private BitmapFont tipFont;
	private float fontDp;
	private boolean loaded;

	// What the slots were last built for; they are built again only when one of these changes.
	private int builtUnit;
	/** The handle of the hero's own ability that skills are learned through, as the last build saw it. */
	private int heroAbility;
	/** Where each skill's button stood on the card when its own ability was there, by raw code: a swap keeps the place. */
	private final java.util.Map<Integer, Integer> skillCardPlace = new java.util.HashMap<>();
	/** The order each skill's card button gave when its own ability was on the card: a form of the skill keeps it. */
	private final java.util.Map<Integer, Integer> skillCardOrder = new java.util.HashMap<>();
	private int skillCardPlaceUnit;
	/** What the frame being drawn says of the simulation; read on the render thread only. */
	private ArenaHudModel model;
	private int builtCardVersion = -1;
	private int builtSkillPoints = -1;
	private int builtHeroLevel = -1;
	private boolean builtTargeting;
	private boolean builtMenu;
	private int cardVersion;
	private boolean hasHero;
	/** Whether the unit is a building of the player's, whose commands stand in the grid instead of the round buttons. */
	private boolean gridMode;
	/** Where the row of a selection of several starts: the unit it shows first. */
	private int rowOffset;

	private int lastLife = -1;
	private int lastMaxLife = -1;
	private int lastMana = -1;
	private int lastMaxMana = -1;
	private String lifeText = "";
	private String manaText = "";

	private int pointerId = -1;
	private Part pressed = Part.NONE;
	private int pressedIndex = -1;
	private long downMillis;
	private float downX;
	private float downY;
	private boolean carrying;
	private boolean tipShown;
	/** The held finger has dragged: its tip is not drawn again, whatever the drag does, until the finger is lifted. */
	private boolean dragged;
	/** The held finger switched the autocast of its skill, which is all it does until it is lifted. */
	private boolean toggled;
	/** The finger was held long on a skill with autocast and minions: lifted on its button it switches the autocast. */
	private boolean togglesOnLift;
	private long attackFlashMillis;
	private boolean attackHeld;
	private final ArenaShopWindow window;

	HeroArenaHud(final MeleeUI ui) {
		this.ui = ui;
		for (int i = 0; i < this.slots.length; i++) {
			this.slots[i] = new Slot();
		}
		for (int i = 0; i < this.fanSlots.length; i++) {
			this.fanSlots[i] = new Slot();
		}
		for (int i = 0; i < this.minionSlots.length; i++) {
			this.minionSlots[i] = new Slot();
		}
		this.window = new ArenaShopWindow(ui, this);
		this.cast = new ArenaCastGuide(ui);
	}

	ArenaHudLayout hudLayout() {
		return this.layout;
	}

	ArenaShopWindow window() {
		return this.window;
	}

	/** The command card was filled again: the round buttons are built again on the next frame. */
	void commandCardChanged() {
		this.cardVersion++;
	}

	int cardVersion() {
		return this.cardVersion;
	}

	private void load() {
		if (this.loaded) {
			return;
		}
		this.loaded = true;
		final Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
		pixmap.setColor(Color.WHITE);
		pixmap.fill();
		this.white = new Texture(pixmap);
		pixmap.dispose();
		final Pixmap discMap = new Pixmap(128, 128, Pixmap.Format.RGBA8888);
		discMap.setColor(Color.WHITE);
		discMap.fillCircle(64, 64, 63);
		this.disc = new Texture(discMap);
		this.disc.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
		discMap.dispose();
		this.plus = plusTexture();
		this.denySlot.texture = prohibitionTexture();
		this.lastHitSlot.texture = texture(LAST_HIT_ICON);
		this.heroesOnIcon = texture(HEROES_ON_ICON);
		this.heroesOffIcon = texture(HEROES_OFF_ICON);
		this.ring = texture(RING);
		this.glow = texture(GLOW);
		this.portraitFrame = texture(PORTRAIT_FRAME);
		final boolean reforged = this.ui.war3MapViewer.isPackageInterface();
		this.hpFill = reforged ? ArenaSkin.firstLoaded(this::texture, HP_FILL_REFORGED, HP_FILL) : texture(HP_FILL);
		this.xpFill = texture(XP_FILL);
		this.heroFrame = skinned("HeroFrameBackground", HERO_FRAME);
		this.cursor = texture(CURSOR);
		for (int race = 0; race < ArenaFrameRace.COUNT; race++) {
			this.raceEdge[race] = texture(ArenaFrameRace.path(race, false));
			this.raceNine[race] = reforged ? cinematicFrame(race) : null;
		}
		// The Reforged console leaves an empty slot dark; the Classic one fills it with its race's art.
		this.slotFiller = reforged ? null : skinned("ConsoleInventoryNoCapacity", SLOT_FILLER);
		this.slotBorder = skinned("CargoBackdrop", SLOT_BORDER);
		this.slotCell = skinned("ConsoleTexture03", CELL_TILE);
		this.minimapTile = skinned("ConsoleTexture01", MINIMAP_TILE);
		this.attackRing = texture(ATTACK_RING);
		this.numberOverlay = texture(NUMBER_OVERLAY);
		this.attackIcon = texture(ATTACK);
		this.cancelIcon = texture(CANCEL);
		this.moreIcon = texture(MORE);
		this.tipBackground = texture(TIP_BACKGROUND);
	}

	/**
	 * The race's full frame picture of the Reforged data. The plain path gives the Classic strip of the older games
	 * where a Classic file of that name exists, so the graphics packages are asked first, by their folders.
	 */
	private Texture cinematicFrame(final int race) {
		for (final String folder : new String[] { "_hd.w3mod\\", "_de.w3mod\\", "" }) {
			final Texture picture = texture(folder + ArenaFrameRace.path(race, true));
			// A data set without the full picture gives the tile strip of the older games, which is no frame.
			if ((picture != null) && (picture.getWidth() == picture.getHeight())) {
				return picture;
			}
		}
		return null;
	}

	/**
	 * The learn plus: a gold cross with a dark rim on a clear ground. The plus of the stat-up icon keeps that icon's
	 * black square round it, which no crop or blend takes away.
	 */
	private static Texture plusTexture() {
		final int size = 64;
		final int arm = 22;
		final int rim = 4;
		final Pixmap map = new Pixmap(size, size, Pixmap.Format.RGBA8888);
		map.setBlending(Pixmap.Blending.None);
		map.setColor(0, 0, 0, 0);
		map.fill();
		final int low = (size - arm) / 2;
		map.setColor(0.22f, 0.13f, 0.02f, 1f);
		map.fillRectangle(low - rim, 0, arm + (2 * rim), size);
		map.fillRectangle(0, low - rim, size, arm + (2 * rim));
		for (int y = rim; y < (size - rim); y++) {
			// Lighter at the top, as the console's gold is.
			final float t = (float) (y - rim) / (size - (2 * rim));
			map.setColor(1f, 0.9f - (0.28f * t), 0.3f - (0.25f * t), 1f);
			if ((y >= low) && (y < (low + arm))) {
				map.fillRectangle(rim, y, size - (2 * rim), 1);
			}
			else {
				map.fillRectangle(low, y, arm, 1);
			}
		}
		final Texture texture = new Texture(map);
		texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
		map.dispose();
		return texture;
	}

	/**
	 * The Deny button's picture, drawn here: a red ring with a slash from the top left to the bottom right on a dark
	 * disc, edges smoothed by coverage. The fan shows the middle 88 % of it, so the ring stands inside that.
	 */
	private static Texture prohibitionTexture() {
		final int size = 128;
		final float middle = (size - 1) / 2f;
		final float outer = 50f;
		final float inner = 38f;
		final float half = 6.5f;
		final Pixmap map = new Pixmap(size, size, Pixmap.Format.RGBA8888);
		map.setBlending(Pixmap.Blending.None);
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				final float dx = x - middle;
				final float dy = y - middle;
				final float distance = (float) Math.sqrt((dx * dx) + (dy * dy));
				// The slash runs along dx = dy (down to the right on screen, as y grows downward).
				final float across = Math.abs(dx - dy) / (float) Math.sqrt(2);
				final float ring = Math.min(coverage(outer - distance), coverage(distance - inner));
				final float slash = Math.min(coverage(half - across), coverage(outer - distance + 1.5f));
				final float red = Math.max(ring, slash);
				final float disc = coverage(63f - distance);
				// Dark under the red, so the ring and slash read on any ground.
				final float r = (0.1f * (1 - red)) + (0.9f * red);
				final float g = (0.08f * (1 - red)) + (0.1f * red);
				final float b = (0.08f * (1 - red)) + (0.08f * red);
				map.setColor(r, g, b, disc);
				map.drawPixel(x, y);
			}
		}
		final Texture texture = new Texture(map);
		texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
		map.dispose();
		return texture;
	}

	/** How much of a pixel lies on the positive side of an edge this many pixels away from its middle. */
	private static float coverage(final float signedDistance) {
		return Math.max(0f, Math.min(1f, signedDistance + 0.5f));
	}

	Texture disc() {
		load();
		return this.disc;
	}

	Texture texture(final String path) {
		return this.ui.rootFrame.loadTexture(path, false);
	}

	/** The picture the skin of the console's race names in the field, or the fallback when it names none. */
	Texture skinned(final String field, final String fallback) {
		final String path = this.ui.rootFrame.trySkinField(field);
		final Texture texture = field.equals(path) ? null : texture(path);
		return texture != null ? texture : texture(fallback);
	}

	Texture white() {
		load();
		return this.white;
	}

	@Override
	public void dispose() {
		if (this.white != null) {
			this.white.dispose();
			this.disc.dispose();
			this.plus.dispose();
			if (this.denySlot.texture != null) {
				this.denySlot.texture.dispose();
			}
		}
		disposeFonts();
		this.window.dispose();
	}

	/** The interface's font generator keeps the fonts it made, so they are only let go of here, never disposed. */
	private void disposeFonts() {
		this.smallFont = null;
		this.barFont = null;
		this.tipFont = null;
		Arrays.fill(this.numberFonts, null);
	}

	/**
	 * Lays the console out for the screen now and puts the block of round buttons where the player's layout has it.
	 * Called once a frame while the console is shown; it allocates nothing.
	 */
	void layout() {
		load();
		if (isLaidOutAnew()) {
			place();
		}
		this.window.layout(this.layout);
	}

	/** Whether anything the places of the console come from is another than when it was laid out last. */
	private boolean isLaidOutAnew() {
		final ExtendViewport viewport = this.ui.uiViewport;
		final TouchHudLayout moved = TouchHudLayout.effective();
		final Boolean forced = ArenaHudLayout.barsFrameOverride();
		final boolean framed = this.raceNine[ArenaFrameRace.HUMAN] != null;
		// The groups end where the bar above them starts, and are placed in every frame.
		final ControlGroupBar groups = this.ui.groups.getControlGroupBar();
		final float topLimit = groups == null ? Float.NaN : groups.shownTopLimit();
		return comesFrom(0, viewport.getScreenWidth()) | comesFrom(1, viewport.getScreenHeight())
				| comesFrom(2, viewport.getWorldWidth()) | comesFrom(3, viewport.getWorldHeight())
				| comesFrom(4, viewport.getMinWorldWidth()) | comesFrom(5, viewport.getMinWorldHeight())
				| comesFrom(6, Gdx.graphics.getPpiY()) | comesFrom(7, Gdx.graphics.getDensity())
				| comesFrom(8, this.ui.war3MapViewer.isPackageInterface() ? 1 : 0) | comesFrom(9, framed ? 1 : 0)
				| comesFrom(10, (forced != null ? forced : framed) ? 1 : 0) | comesFrom(11, moved.skillGap())
				| comesFrom(12, moved.offsetX(Element.ABILITIES)) | comesFrom(13, moved.offsetY(Element.ABILITIES))
				| comesFrom(14, moved.scale(Element.ABILITIES)) | comesFrom(15, HudScreen.sideShare(viewport))
				| comesFrom(16, Float.isNaN(topLimit) ? -1 : topLimit)
				| comesFrom(17, TouchInputRouter.groupButtonScale()) | comesFrom(18, outerShown() ? 1 : 0)
				| isLaidOutWithAnother(moved);
	}

	/** The groups also go by the other buttons of the layout, and an installed one never changes. */
	private boolean isLaidOutWithAnother(final TouchHudLayout moved) {
		final boolean another = moved != this.laidOutWith;
		this.laidOutWith = moved;
		return another;
	}

	private boolean comesFrom(final int number, final float value) {
		if (this.laidOutFrom[number] == value) {
			return false;
		}
		this.laidOutFrom[number] = value;
		return true;
	}

	private void place() {
		final ExtendViewport viewport = this.ui.uiViewport;
		this.layout.setFrames(this.laidOutFrom[9] != 0);
		this.layout.layout(viewport.getScreenWidth(), viewport.getScreenHeight(), Gdx.graphics.getPpiY(),
				Gdx.graphics.getDensity(), TouchHudLayout.effective().skillGap(),
				HudScreen.sideShare(viewport) * viewport.getScreenWidth());
		blockUsualDesign(this.usualDesign);
		TouchHudLayout.effective().place(Element.ABILITIES, this.usualDesign, this.screen[7], this.screen[8],
				this.screen[3], this.screen[4], this.placedDesign);
		this.layout.divide(this.screen, this.usualDesign, this.divider);
		final ControlGroupBar groups = this.ui.groups.getControlGroupBar();
		if (groups != null) {
			groups.divide(this.divider);
			this.divider.fit(this.placedDesign);
		}
		toPixels(this.placedDesign, this.placedPixels);
		// The group buttons are wider on the stretched design than on the others.
		TouchHudGeometry.groupsFromBottom(this.screen[8], this.screen[3] + TouchHudGeometry.GROUP_GAP, this.screen[4],
				TouchHudGeometry.groupColumnTop(this.screen[2]), this.groupColumn);
		final float freeTop = ((this.screen[4] - this.screen[5]) * this.layout.height)
				/ (this.screen[6] - this.screen[5]);
		if (outerShown()) {
			this.layout.stopAtOuterSpells(this.placedPixels, freeTop);
		}
		this.layout.placeBlock(this.placedPixels,
				((this.groupColumn[0] - this.screen[0]) * this.layout.width) / (this.screen[1] - this.screen[0]),
				freeTop);
		showItems();
		if (this.fontDp != this.layout.dp) {
			this.fontDp = this.layout.dp;
			disposeFonts();
			final float perPixel = viewport.getWorldHeight() / Math.max(1, viewport.getScreenHeight());
			this.smallFont = this.ui.rootFrame.generateFontPixels(Math.round(dp(this.layout.tablet ? 12 : 11) * perPixel));
			this.barFont = this.ui.rootFrame.generateFontPixels(Math.round(dp(this.layout.tablet ? 14 : 12) * perPixel));
			this.tipFont = this.ui.rootFrame.generateFontPixels(Math.round(dp(this.layout.tablet ? 15 : 13) * perPixel));
		}
	}

	private void showItems() {
		this.layout.showItems((this.model == null) || hasInventory(this.model));
	}

	/** The block's usual rectangle in the interface's design units, as the layout and its editor keep it. */
	void blockUsualDesign(final float[] out) {
		HudScreen.bounds(this.ui.uiViewport, this.ui.war3MapViewer.isPackageInterface(), this.screen);
		HeroArenaPlaces.block(this.layout, this.screen, out);
	}

	/** The block's usual rectangle for the layout editor, which may open before the console was drawn once. */
	void editorBlockUsual(final float[] out) {
		this.laidOutWith = null;
		layout();
		blockUsualDesign(out);
	}

	/** Where the round buttons stop at the groups, for the layout editor; it follows the screen and the options. */
	TouchHudDivider divider() {
		return this.divider;
	}

	/** The left edge of the shown buttons on the right that reach above this height, in the interface's units, or NaN. */
	float buttonsLeft(final float bottom) {
		float left = Float.NaN;
		if (this.gridMode) {
			if (worldY(this.layout.block[1] + this.layout.block[3]) > bottom) {
				left = this.layout.block[0];
			}
		}
		else {
			for (int i = 0; i < this.slots.length; i++) {
				left = leftOver(this.slots[i], this.layout.abilities[i], bottom, left);
			}
			for (int i = 0; i < this.minionSlots.length; i++) {
				left = leftOver(this.minionSlots[i], minionCircle(i), bottom, left);
			}
		}
		return Float.isNaN(left) ? left : worldX(left);
	}

	private float leftOver(final Slot slot, final float[] circle, final float bottom, final float left) {
		if (!slot.shown || (worldY(circle[1] + circle[2]) <= bottom)) {
			return left;
		}
		final float own = circle[0] - circle[2];
		return Float.isNaN(left) ? own : Math.min(left, own);
	}

	private void toPixels(final float[] design, final float[] out) {
		final float perX = Math.max(1, this.layout.width) / Math.max(1e-6f, this.screen[1] - this.screen[0]);
		final float perY = Math.max(1, this.layout.height) / Math.max(1e-6f, this.screen[6] - this.screen[5]);
		out[0] = (design[0] - this.screen[0]) * perX;
		out[1] = (design[1] - this.screen[5]) * perY;
		out[2] = design[2] * perX;
		out[3] = design[3] * perY;
	}

	/**
	 * The top of the block, and of the round buttons that stand out of it, in design units over a stretch of x in design
	 * units; NaN where nothing is under it. It is the block as it usually stands: what the player does with it does not
	 * move the group buttons, it stops at them instead.
	 */
	float blockTopDesign(final float fromX, final float toX) {
		return this.layout.usualTopDesign(this.screen, fromX, toX);
	}

	/** The right and the top of the minimap's frame in design units, which the idle worker button stands clear of. */
	void minimapFrameDesign(final float[] out) {
		layout();
		final float[] m = this.layout.minimap;
		final float perY = (this.screen[6] - this.screen[5]) / Math.max(1, this.layout.height);
		final float perX = (this.screen[1] - this.screen[0]) / Math.max(1, this.layout.width);
		out[0] = this.screen[0] + ((m[0] + m[2] + dp(8)) * perX);
		out[1] = this.screen[5] + ((m[1] + m[3] + dp(8)) * perY);
	}

	float dp(final float value) {
		return value * this.layout.dp;
	}

	// ---- coordinates: pixels of the viewport with y up, and the interface's world units the batch draws in

	float worldX(final float px) {
		final ExtendViewport viewport = this.ui.uiViewport;
		return (viewport.getCamera().position.x - (viewport.getWorldWidth() / 2))
				+ ((px * viewport.getWorldWidth()) / Math.max(1, viewport.getScreenWidth()));
	}

	float worldY(final float py) {
		final ExtendViewport viewport = this.ui.uiViewport;
		return (viewport.getCamera().position.y - (viewport.getWorldHeight() / 2))
				+ ((py * viewport.getWorldHeight()) / Math.max(1, viewport.getScreenHeight()));
	}

	float worldW(final float px) {
		final ExtendViewport viewport = this.ui.uiViewport;
		return (px * viewport.getWorldWidth()) / Math.max(1, viewport.getScreenWidth());
	}

	float worldH(final float px) {
		final ExtendViewport viewport = this.ui.uiViewport;
		return (px * viewport.getWorldHeight()) / Math.max(1, viewport.getScreenHeight());
	}

	/** A pointer's window pixels (y down) as the console's pixels (y up from the viewport's bottom). */
	float localX(final float screenX) {
		return screenX - this.ui.uiViewport.getScreenX();
	}

	float localY(final float screenY) {
		return (Gdx.graphics.getHeight() - screenY) - this.ui.uiViewport.getScreenY();
	}

	/**
	 * The portrait's window, where the 3D portrait is drawn, in the interface's world units. It reaches a little under
	 * the bezel, which is drawn over it, so that no strip of the world shows between the picture and the frame.
	 */
	com.badlogic.gdx.math.Rectangle portraitBounds(final com.badlogic.gdx.math.Rectangle out) {
		final float[] p = this.layout.portrait;
		final float under = dp(PORTRAIT_UNDER_DP);
		final float left = p[0] + (p[2] * WINDOW_LEFT) - under;
		final float right = p[0] + (p[2] * WINDOW_RIGHT) + under;
		final float bottom = p[1] + (p[3] * (1 - WINDOW_BOTTOM)) - under;
		final float top = p[1] + (p[3] * (1 - WINDOW_TOP)) + under;
		return out.set(worldX(left), worldY(bottom), worldW(right - left), worldH(top - bottom));
	}

	/** The minimap's square in the interface's world units. */
	void minimapBounds(final float[] out) {
		final float[] m = this.layout.minimap;
		out[0] = worldX(m[0]);
		out[1] = worldY(m[1]);
		out[2] = worldW(m[2]);
		out[3] = worldH(m[3]);
	}

	// ---- building the buttons

	private void build(final ArenaHudModel unit, final long now) {
		final boolean targeting = this.ui.activeCommand != null;
		final boolean hero = (unit != null) && unit.hero;
		final int skillPoints = hero ? unit.skillPoints : -1;
		final int heroLevel = hero ? unit.heroLevel : -1;
		final boolean menu = inMenu();
		final int unitHandle = unit == null ? 0 : unit.unit;
		// The card shows only Cancel while a spell is aimed: the buttons keep what they showed before it.
		if ((unitHandle == this.builtUnit) && (skillPoints == this.builtSkillPoints) && (heroLevel == this.builtHeroLevel) && (menu == this.builtMenu)
				&& ((this.cardVersion == this.builtCardVersion) || targeting
						|| (this.builtTargeting && cardShowsOnlyCancel()))) {
			// The aim may end a frame or two before the unit's own card is back in place of Cancel.
			this.builtTargeting = targeting || (this.cardVersion != this.builtCardVersion);
			return;
		}
		this.builtUnit = unitHandle;
		this.builtCardVersion = this.cardVersion;
		this.builtSkillPoints = skillPoints;
		this.builtHeroLevel = heroLevel;
		this.builtMenu = menu;
		this.builtTargeting = targeting;
		buildSlots(unit, hero, menu, now);
		// the block stops earlier while the outer spells are shown
		layout();
	}

	private void buildSlots(final ArenaHudModel unit, final boolean hero, final boolean menu, final long now) {
		this.attackSlot.clear();
		this.attributeSlot.clear();
		for (final Slot slot : this.slots) {
			slot.clear();
		}
		for (final Slot slot : this.fanSlots) {
			slot.clear();
		}
		this.fanCount = 0;
		this.fanOpen = false;
		this.hasHero = false;
		this.gridMode = false;
		if ((unit == null) || !unit.owned) {
			return;
		}
		if (unit.building && !unit.hero) {
			this.gridMode = true;
			return;
		}
		final CommandCardIcon attack = cardIcon(0, OrderIds.attack);
		if (attack != null) {
			fromIcon(this.attackSlot, attack, now);
		}
		if (hero && !menu) {
			this.hasHero = true;
			buildHero(unit, now);
		}
		else {
			buildCommands(hero, now);
		}
	}

	/** Whether the card is the one of a spell being aimed, which holds the way out of it and nothing else. */
	private boolean cardShowsOnlyCancel() {
		boolean cancel = false;
		for (int row = 0; row < MeleeUI.COMMAND_CARD_HEIGHT; row++) {
			for (int column = 0; column < MeleeUI.COMMAND_CARD_WIDTH; column++) {
				final CommandCardIcon icon = this.ui.commandCard[row][column];
				if (!icon.isVisible()) {
					continue;
				}
				if (listed(icon) && !icon.isCancelOrderButton()) {
					return false;
				}
				cancel = true;
			}
		}
		return cancel;
	}

	private void buildHero(final ArenaHudModel unit, final long now) {
		this.heroAbility = unit.heroAbility;
		if (this.skillCardPlaceUnit != unit.unit) {
			this.skillCardPlaceUnit = unit.unit;
			this.skillCardPlace.clear();
			this.skillCardOrder.clear();
		}
		int next = 0;
		this.skillIcons.clear();
		for (int k = 0; k < unit.skillCount; k++) {
			final War3ID skill = unit.skill[k];
			final AbilityUI abilityUI = this.ui.war3MapViewer.getAbilityDataUI().getUI(skill);
			final boolean attribute = unit.skillAttribute[k];
			final Slot slot = attribute ? this.attributeSlot : cardSlot(next++);
			if (slot == null) {
				continue;
			}
			slot.shown = true;
			slot.skill = skill;
			slot.level = unit.skillLevel[k];
			slot.maxLevel = unit.skillMaxLevel[k];
			slot.learnable = unit.skillLearnable[k];
			final IconUI onIcon = abilityUI == null ? null : abilityUI.getOnIconUI(Math.max(0, slot.level - 1));
			final IconUI learnIcon = abilityUI == null ? null : abilityUI.getLearnIconUI();
			slot.texture = onIcon != null ? onIcon.getIcon() : learnIcon != null ? learnIcon.getIcon() : null;
			if (onIcon != null) {
				slot.tip = onIcon.getToolTip();
				slot.uberTip = onIcon.getUberTip();
			}
			if (learnIcon != null) {
				slot.learnTip = TooltipText.learnTip(learnIcon.getToolTip(), slot.level + 1);
				slot.learnUberTip = learnIcon.getUberTip();
			}
			slot.levelText = slot.level > 0 ? slot.level + "/" + slot.maxLevel : null;
			slot.abilityHandleId = unit.heroAbility;
			if (slot.level > 0) {
				CommandCardIcon icon = unit.skillAbility[k] == 0 ? null : cardIcon(unit.skillAbility[k], 0);
				if (icon != null) {
					this.skillCardPlace.put(skill.getValue(), cardPlace(icon));
					if (icon.getShownOrderId() != 0) {
						this.skillCardOrder.put(skill.getValue(), icon.getShownOrderId());
					}
				}
				else {
					// A spell that swaps itself for another (a channel then its throw, a form and its way back) leaves
					// the card's place to the new ability: the button follows it.
					icon = swappedIcon(unit, k);
					if (icon == null) {
						icon = sameOrderIcon(unit, k);
					}
					if (icon == null) {
						icon = sameArtIcon(unit, slot.texture, onIcon != null ? onIcon : learnIcon);
					}
					if ((icon == null) && !attribute) {
						icon = ownPlaceIcon(unit, onIcon);
					}
					if (icon == null) {
						icon = followUpIcon(unit, k);
					}
				}
				if (icon != null) {
					final Texture texture = slot.texture;
					final String tip = slot.tip;
					final String uberTip = slot.uberTip;
					fromIcon(slot, icon, now);
					this.skillIcons.add(icon);
					// The card's button is the spell's; the slot keeps the level's own icon when the card has none.
					if (slot.texture == null) {
						slot.texture = texture;
					}
					if (slot.tip == null) {
						slot.tip = tip;
						slot.uberTip = uberTip;
					}
				}
			}
			// A map that gives only its last level a name and a text leaves the learned levels blank: the skill's learn
			// text then describes it.
			if (slot.shown && ((slot.tip == null) || slot.tip.trim().isEmpty()) && (slot.learnTip != null)) {
				slot.tip = TooltipText.learnedTip(learnIcon.getToolTip(), slot.level);
				slot.uberTip = slot.learnUberTip;
			}
		}
		next = appendOtherCommands(unit, next, now);
		settleFan(next);
	}

	/** The slot of the nth button of the unit: the arcs first, then the fan; null past what the fan holds. */
	private Slot cardSlot(final int n) {
		final int last = ArenaHudLayout.ABILITY_SLOTS - 1;
		if (n < last) {
			return this.slots[n];
		}
		return (n - last) < FAN_MAX ? this.fanSlots[n - last] : null;
	}

	/**
	 * The unit has total buttons, the arcs hold ABILITY_SLOTS: with more, the last arc button becomes the "more" button
	 * and the fan holds every button from that place on; with exactly as many, the button stands in the arc.
	 */
	private void settleFan(final int total) {
		final int last = ArenaHudLayout.ABILITY_SLOTS - 1;
		this.fanCount = 0;
		if (total <= last) {
			this.fanOpen = false;
			return;
		}
		if (total == (last + 1)) {
			this.slots[last].copyFrom(this.fanSlots[0]);
			this.fanSlots[0].clear();
			this.fanOpen = false;
			return;
		}
		this.fanCount = Math.min(FAN_MAX, total - last);
		final Slot more = this.slots[last];
		more.clear();
		more.shown = true;
		more.more = true;
		more.texture = this.moreIcon;
		more.tip = this.ui.rootFrame.smashString("SMASH_ARENA_MORE", "More");
	}

	/** The fan's buttons in console pixels: arcs round Attack beyond the outer arc, the first above "more". */
	private void layoutFan() {
		final float[] attack = this.layout.attack;
		final float[] more = this.layout.abilities[ArenaHudLayout.ABILITY_SLOTS - 1];
		final float radius = more[2];
		final double base = Math.atan2(more[1] - attack[1], more[0] - attack[0]);
		final double end = Math.toRadians(190);
		float ring = (float) Math.hypot(more[0] - attack[0], more[1] - attack[1]);
		int placed = 0;
		for (int rings = 0; (placed < this.fanCount) && (rings < FAN_MAX); rings++) {
			ring += radius * 2.2f;
			final double step = 2 * Math.asin(Math.min(1, (radius * 1.15f) / ring));
			for (double angle = base; (angle <= (end + 1e-6)) && (placed < this.fanCount); angle += step) {
				final float[] circle = this.fanCircles[placed++];
				circle[0] = Math.max(this.layout.side + radius, Math.min(this.layout.width - this.layout.side - radius,
						attack[0] + (float) (Math.cos(angle) * ring)));
				circle[1] = Math.max(radius, Math.min(this.layout.height - radius,
						attack[1] + (float) (Math.sin(angle) * ring)));
				circle[2] = radius;
			}
		}
	}

	/**
	 * The card button with the order the skill's own button gave that no skill owns: the form a morph gives the skill
	 * is the same spell on another ability, whatever its art and its place on the card.
	 */
	private CommandCardIcon sameOrderIcon(final ArenaHudModel unit, final int skillIndex) {
		final Integer order = this.skillCardOrder.get(unit.skill[skillIndex].getValue());
		if (order == null) {
			return null;
		}
		for (int row = 0; row < MeleeUI.COMMAND_CARD_HEIGHT; row++) {
			for (int column = 0; column < MeleeUI.COMMAND_CARD_WIDTH; column++) {
				final CommandCardIcon icon = this.ui.commandCard[row][column];
				if (icon.isVisible() && !icon.isShownMenu() && (icon.getTexture() != null)
						&& (icon.getShownOrderId() == order) && !skippedCommand(order)
						&& !this.skillIcons.contains(icon)
						&& !ownedBySkill(unit, icon.getAbilityHandleId())) {
					return icon;
				}
			}
		}
		return null;
	}

	/** The last resort for a form no order ties to the skill: the unowned card button with the skill's art. */
	private CommandCardIcon sameArtIcon(final ArenaHudModel unit, final Texture texture, final IconUI art) {
		if (texture == null) {
			return null;
		}
		for (int row = 0; row < MeleeUI.COMMAND_CARD_HEIGHT; row++) {
			for (int column = 0; column < MeleeUI.COMMAND_CARD_WIDTH; column++) {
				final CommandCardIcon icon = this.ui.commandCard[row][column];
				if (icon.isVisible() && !icon.isShownMenu() && (icon.getShownOrderId() != 0)
						&& (icon.getTexture() == (icon.getOrderId() == 0 ? art.getIconDisabled() : texture))
						&& !skippedCommand(icon.getShownOrderId())
						&& !this.skillIcons.contains(icon) && !ownedBySkill(unit, icon.getAbilityHandleId())) {
					return icon;
				}
			}
		}
		return null;
	}

	/**
	 * A skill with no button of its own (a channel without the visible option): the unowned card button in the place
	 * the skill's data names, which the map gives to the spell that is cast for it.
	 */
	private CommandCardIcon ownPlaceIcon(final ArenaHudModel unit, final IconUI skillIcon) {
		if ((skillIcon == null) || (skillIcon.getButtonPositionX() < 0) || (skillIcon.getButtonPositionY() < 0)
				|| (skillIcon.getButtonPositionX() >= MeleeUI.COMMAND_CARD_WIDTH)
				|| (skillIcon.getButtonPositionY() >= MeleeUI.COMMAND_CARD_HEIGHT)) {
			return null;
		}
		final CommandCardIcon icon = this.ui.commandCard[skillIcon.getButtonPositionY()][skillIcon
				.getButtonPositionX()];
		return icon.isVisible() && !icon.isShownMenu() && (icon.getTexture() != null) && (icon.getShownOrderId() != 0)
				&& !skippedCommand(icon.getShownOrderId()) && !this.skillIcons.contains(icon)
				&& !ownedBySkill(unit, icon.getAbilityHandleId()) ? icon : null;
	}

	/**
	 * A spell the map swaps between several forms (one is on the card at a time, none of them the skill's own ability):
	 * the unowned card button of an ability the unit's list holds right after the skill's, before the next skill's.
	 */
	private CommandCardIcon followUpIcon(final ArenaHudModel unit, final int skillIndex) {
		if (unit.skillAbility[skillIndex] == 0) {
			return null;
		}
		for (int row = 0; row < MeleeUI.COMMAND_CARD_HEIGHT; row++) {
			for (int column = 0; column < MeleeUI.COMMAND_CARD_WIDTH; column++) {
				final CommandCardIcon icon = this.ui.commandCard[row][column];
				final int handle = icon.getAbilityHandleId();
				if (icon.isVisible() && !icon.isShownMenu() && (icon.getTexture() != null)
						&& unit.followsSkill(skillIndex, handle) && (icon.getShownOrderId() != 0)
						&& !skippedCommand(icon.getShownOrderId())
						&& !this.skillIcons.contains(icon) && !ownedBySkill(unit, handle)) {
					return icon;
				}
			}
		}
		return null;
	}

	/**
	 * The card's other buttons after the skills: spells a trigger or an item gave the hero and the ones a spell turned
	 * into, so every ability the hero can cast has a round button. A button a skill's slot already shows is left out.
	 */
	private int appendOtherCommands(final ArenaHudModel unit, final int first, final long now) {
		int next = first;
		for (int row = 0; row < MeleeUI.COMMAND_CARD_HEIGHT; row++) {
			for (int column = 0; column < MeleeUI.COMMAND_CARD_WIDTH; column++) {
				final CommandCardIcon icon = this.ui.commandCard[row][column];
				if (!icon.isVisible() || !listed(icon) || (icon.getTexture() == null)
						|| skippedCommand(icon.getShownOrderId()) || this.skillIcons.contains(icon)
						|| ownedBySkill(unit, icon.getAbilityHandleId())) {
					continue;
				}
				final Slot slot = cardSlot(next);
				if (slot == null) {
					return next;
				}
				next++;
				fromIcon(slot, icon, now);
				slot.shown = true;
			}
		}
		return next;
	}

	/** A card button the console gives a round button: a spell book's too, but not the way back out of a menu. */
	private static boolean listed(final CommandCardIcon icon) {
		return !icon.isMenuButton() || (icon.getAbilityHandleId() != 0);
	}

	/** Presses the open menu's way back, the card's menu button that belongs to no ability. */
	private void menuBack() {
		for (int row = 0; row < MeleeUI.COMMAND_CARD_HEIGHT; row++) {
			for (int column = 0; column < MeleeUI.COMMAND_CARD_WIDTH; column++) {
				final CommandCardIcon icon = this.ui.commandCard[row][column];
				if (icon.isVisible() && icon.isMenuButton() && (icon.getAbilityHandleId() == 0)) {
					icon.onClick(Input.Buttons.LEFT);
					return;
				}
			}
		}
		this.ui.commands.openMenu(0);
	}

	private boolean inMenu() {
		return this.ui.commands.getSubMenuOrderId() != 0;
	}

	private static boolean ownedBySkill(final ArenaHudModel unit, final int abilityHandleId) {
		if (abilityHandleId == 0) {
			return false;
		}
		if (abilityHandleId == unit.heroAbility) {
			return true;
		}
		for (int k = 0; k < unit.skillCount; k++) {
			if (unit.skillAbility[k] == abilityHandleId) {
				return true;
			}
		}
		return false;
	}

	private int cardPlace(final CommandCardIcon icon) {
		for (int row = 0; row < MeleeUI.COMMAND_CARD_HEIGHT; row++) {
			for (int column = 0; column < MeleeUI.COMMAND_CARD_WIDTH; column++) {
				if (this.ui.commandCard[row][column] == icon) {
					return (row * MeleeUI.COMMAND_CARD_WIDTH) + column;
				}
			}
		}
		return -1;
	}

	/**
	 * The card button now in the place the skill's own ability had, when that ability is gone from the card and the
	 * button belongs to no other skill of the hero.
	 */
	private CommandCardIcon swappedIcon(final ArenaHudModel unit, final int skillIndex) {
		final Integer place = this.skillCardPlace.get(unit.skill[skillIndex].getValue());
		if ((place == null) || (place < 0)) {
			return null;
		}
		final CommandCardIcon icon = this.ui.commandCard[place / MeleeUI.COMMAND_CARD_WIDTH][place
				% MeleeUI.COMMAND_CARD_WIDTH];
		if (!icon.isVisible() || icon.isShownMenu() || (icon.getTexture() == null) || (icon.getShownOrderId() == 0)
				|| (icon.getShownOrderId() == OrderIds.cancel) || skippedCommand(icon.getShownOrderId())) {
			return null;
		}
		for (int k = 0; k < unit.skillCount; k++) {
			if ((k != skillIndex) && (unit.skillAbility[k] != 0) && (unit.skillAbility[k] == icon.getAbilityHandleId())) {
				return null;
			}
		}
		return icon;
	}

	/** A unit that is no hero (a courier, a summon): its commands, without the ones the stick and the taps give. */
	private void buildCommands(final boolean hero, final long now) {
		int next = 0;
		for (int row = 0; row < MeleeUI.COMMAND_CARD_HEIGHT; row++) {
			for (int column = 0; column < MeleeUI.COMMAND_CARD_WIDTH; column++) {
				final CommandCardIcon icon = this.ui.commandCard[row][column];
				if (!icon.isVisible() || (icon.getTexture() == null)) {
					continue;
				}
				final int order = hero ? icon.getShownOrderId() : icon.getOrderId();
				if (skippedCommand(order) || !listed(icon)) {
					continue;
				}
				// A unit that cannot attack has its first command in the big slot, the rest on the arc.
				// An open menu has the way back in the big slot.
				final Slot slot = (!this.attackSlot.shown && !inMenu()) ? this.attackSlot : cardSlot(next++);
				if (slot == null) {
					settleFan(next);
					return;
				}
				fromIcon(slot, icon, now);
				slot.shown = true;
			}
		}
		settleFan(next);
	}

	/** Whether the big slot holds a command of the card, as for a unit that cannot attack, not the Attack button. */
	private boolean bigIsCommand() {
		return this.attackSlot.shown && (this.attackSlot.orderId != OrderIds.attack);
	}

	/** Commands the Hero Arena console has no button for: walking and stopping are the stick's, Attack is its own. */
	static boolean skippedCommand(final int orderId) {
		return (orderId == OrderIds.attack) || (orderId == OrderIds.move) || (orderId == OrderIds.stop)
				|| (orderId == OrderIds.holdposition) || (orderId == OrderIds.patrol) || (orderId == OrderIds.smart)
				|| (orderId == OrderIds.skillmenu) || (orderId == OrderIds.cancel) || (orderId == 0);
	}

	private void fromIcon(final Slot slot, final CommandCardIcon icon, final long now) {
		slot.shown = true;
		slot.usable = true;
		slot.texture = icon.getTexture();
		slot.abilityHandleId = icon.getAbilityHandleId();
		slot.orderId = icon.getOrderId();
		slot.menu = icon.isMenuButton();
		slot.active = icon.isActive();
		slot.autoCast = icon.isAutoCastActive();
		slot.autoCastOrderId = icon.getAutoCastOrderId();
		slot.notEnoughMana = icon.isNotEnoughMana();
		slot.source = icon;
		slot.cooldownMax = icon.getCooldownMax();
		final float left = icon.cooldownLeft(now);
		slot.cooldownEndMillis = now + (long) (left * slot.cooldownMax * 1000);
		slot.tip = icon.getToolTip();
		slot.uberTip = icon.getUberTip();
	}

	/** The visible card button of the ability (any order when 0), or of the order on any ability (when 0). */
	private CommandCardIcon cardIcon(final int abilityHandleId, final int orderId) {
		for (int row = 0; row < MeleeUI.COMMAND_CARD_HEIGHT; row++) {
			for (int column = 0; column < MeleeUI.COMMAND_CARD_WIDTH; column++) {
				final CommandCardIcon icon = this.ui.commandCard[row][column];
				if (!icon.isVisible() || icon.isMenuButton()) {
					continue;
				}
				if (((abilityHandleId == 0) || (icon.getAbilityHandleId() == abilityHandleId))
						&& ((orderId == 0) || (icon.getOrderId() == orderId))) {
					return icon;
				}
			}
		}
		return null;
	}

	/** Whether the skill is the Attribute Bonus kind: the object data's ability of code Aamk. */
	static boolean isAttributeBonus(final CAbilityData abilityData, final War3ID skill) {
		final GameObject data = abilityData.getEditorData(skill.asStringValue());
		return (data != null) && ATTRIBUTE_BONUS_CODE.equals(data.readSLKTag("code"));
	}

	// ---- drawing

	/** Under the 3D portrait and over the minimap: the portrait's frame and the minimap's border. */
	void renderLower(final SpriteBatch batch, final ArenaHudModel unit, final com.badlogic.gdx.math.Rectangle mapPicture) {
		if (this.window.isModal()) {
			return;
		}
		if (unit != null) {
			final float[] p = this.layout.portrait;
			this.minimapRace = unit.frameRace;
			if (this.minimapTile != null) {
				// A square window for the 3D portrait, which a dead hero leaves black: its dimmed icon covers that. The
				// race's bezel stands round the window.
				if (unit.dead && !this.portraitModelShown) {
					fill(batch, p, 0.06f, 0.06f, 0.08f, 1f);
					renderDeadPortrait(batch, unit.typeId, p);
				}
				if (!raceFrame(batch, unit.frameRace, p)) {
					renderBezel(batch, p, 0.7f * this.layout.minimap[2] / (TILE_RIGHT - TILE_LEFT));
				}
			}
			else if (this.portraitFrame != null) {
				batch.setColor(Color.WHITE);
				batch.draw(this.portraitFrame, worldX(p[0]), worldY(p[1]), worldW(p[2]), worldH(p[3]), 0, FRAME_V,
						FRAME_U, 0);
			}
			else {
				fill(batch, p, 0f, 0f, 0f, 0.6f);
				outline(batch, p, GOLD, dp(1.5f));
			}
		}
		final float[] m = this.layout.minimap;
		// A map that is not square leaves bare bands in the square, where the world would show.
		fillBands(batch, m, mapPicture);
		if (raceFrame(batch, this.minimapRace, m)) {
			// The race frame stands round the map.
		}
		else if (this.minimapTile != null) {
			renderBezel(batch, m, m[2] / (TILE_RIGHT - TILE_LEFT));
		}
		else {
			outline(batch, m, GOLD, dp(2));
		}
	}

	/** Black over the strips of the minimap's square that the map's picture, in interface units, leaves bare. */
	private void fillBands(final SpriteBatch batch, final float[] m, final com.badlogic.gdx.math.Rectangle picture) {
		final float x = worldX(m[0]);
		final float y = worldY(m[1]);
		final float w = worldW(m[2]);
		final float h = worldH(m[3]);
		batch.setColor(Color.BLACK);
		if ((picture == null) || (picture.width <= 0) || (picture.height <= 0)) {
			batch.draw(this.white, x, y, w, h);
		}
		else {
			batch.draw(this.white, x, y, w, Math.max(0, picture.y - y));
			batch.draw(this.white, x, picture.y + picture.height, w, Math.max(0, (y + h) - (picture.y + picture.height)));
			batch.draw(this.white, x, picture.y, Math.max(0, picture.x - x), picture.height);
			batch.draw(this.white, picture.x + picture.width, picture.y,
					Math.max(0, (x + w) - (picture.x + picture.width)), picture.height);
		}
		batch.setColor(Color.WHITE);
	}

	/**
	 * The bezel of the race's console round the minimap's square, cut from the console's own picture: the eight pieces
	 * of its frame stand outside the square, so the map stays whole. The Reforged data lay their larger picture of the
	 * same layout over the Classic one, so the same cut gives either look.
	 */
	private void renderBezel(final SpriteBatch batch, final float[] m, final float scale) {
		final float u0 = TILE_LEFT - BEZEL_LEFT;
		final float u1 = TILE_LEFT;
		final float u2 = TILE_RIGHT;
		final float u3 = TILE_RIGHT + BEZEL_RIGHT;
		final float v0 = TILE_TOP - BEZEL_TOP;
		final float v1 = TILE_TOP;
		final float v2 = TILE_BOTTOM;
		final float v3 = TILE_BOTTOM + BEZEL_BOTTOM;
		// The picture is square, so one scale fits both axes: pixels for one unit of the picture's width.
		final float left = (u1 - u0) * scale;
		final float right = (u3 - u2) * scale;
		final float top = (v1 - v0) * scale;
		final float bottom = (v3 - v2) * scale;
		final float x0 = m[0] - left;
		final float x1 = m[0];
		final float x2 = m[0] + m[2];
		final float x3 = x2 + right;
		final float y0 = m[1] - bottom;
		final float y1 = m[1];
		final float y2 = m[1] + m[3];
		final float y3 = y2 + top;
		// Black under the pieces, so that no clear texel of the picture lets the world through.
		final float[] band = this.plateBox;
		band[0] = x0;
		band[1] = y0;
		band[2] = x3 - x0;
		band[3] = y1 - y0;
		fill(batch, band, 0f, 0f, 0f, 1f);
		band[1] = y2;
		band[3] = y3 - y2;
		fill(batch, band, 0f, 0f, 0f, 1f);
		band[1] = y1;
		band[2] = x1 - x0;
		band[3] = y2 - y1;
		fill(batch, band, 0f, 0f, 0f, 1f);
		band[0] = x2;
		band[2] = x3 - x2;
		fill(batch, band, 0f, 0f, 0f, 1f);
		batch.setColor(Color.WHITE);
		// Rows from the bottom: the picture's v grows downward, so a piece takes its lower v first.
		bezelPiece(batch, x0, y0, x1, y1, u0, v3, u1, v2);
		bezelPiece(batch, x1, y0, x2, y1, u1, v3, u2, v2);
		bezelPiece(batch, x2, y0, x3, y1, u2, v3, u3, v2);
		bezelPiece(batch, x0, y1, x1, y2, u0, v2, u1, v1);
		bezelPiece(batch, x2, y1, x3, y2, u2, v2, u3, v1);
		bezelPiece(batch, x0, y2, x1, y3, u0, v1, u1, v0);
		bezelPiece(batch, x1, y2, x2, y3, u1, v1, u2, v0);
		bezelPiece(batch, x2, y2, x3, y3, u2, v1, u3, v0);
	}

	/**
	 * Draws the race's frame round a box, outside it by {@link ArenaHudLayout#frameRing}: the Reforged data's frame
	 * picture cut in nine by the border round its opening, the Classic data's options menu border as the game's
	 * backdrops draw an edge file. Edges are tiled by whole pieces, so no corner or edge is stretched out of proportion.
	 *
	 * @return false when the data has neither picture
	 */
	private boolean raceFrame(final SpriteBatch batch, final int race, final float[] box) {
		batch.setColor(Color.WHITE);
		final float ring = this.layout.frameRing;
		final Texture nine = this.raceNine[race];
		if (nine != null) {
			final int[] b = ArenaFrameRace.borders(race);
			final float side = ring / Math.max(Math.max(b[0], b[1]), Math.max(b[2], b[3]));
			final float size = ArenaFrameRace.PICTURE;
			final float l = b[0] * side;
			final float r = b[1] * side;
			final float t = b[2] * side;
			final float bo = b[3] * side;
			final float[] x = { box[0] - l, box[0], box[0] + box[2], box[0] + box[2] + r };
			final float[] y = { box[1] - bo, box[1], box[1] + box[3], box[1] + box[3] + t };
			final float[] u = { 0, b[0] / size, 1 - (b[1] / size), 1 };
			final float[] v = { 0, b[2] / size, 1 - (b[3] / size), 1 };
			// Corners, then the edges in whole tiles of the picture's own middle stretch.
			frameCell(batch, nine, x[0], y[2], x[1], y[3], u[0], v[1], u[1], v[0]);
			frameCell(batch, nine, x[2], y[2], x[3], y[3], u[2], v[1], u[3], v[0]);
			frameCell(batch, nine, x[0], y[0], x[1], y[1], u[0], v[3], u[1], v[2]);
			frameCell(batch, nine, x[2], y[0], x[3], y[1], u[2], v[3], u[3], v[2]);
			final float acrossTile = (u[2] - u[1]) * size * side;
			final int across = Math.max(1, Math.round(box[2] / acrossTile));
			for (int i = 0; i < across; i++) {
				final float x0 = x[1] + (box[2] * i / across);
				final float x1 = x[1] + (box[2] * (i + 1) / across);
				frameCell(batch, nine, x0, y[2], x1, y[3], u[1], v[1], u[2], v[0]);
				frameCell(batch, nine, x0, y[0], x1, y[1], u[1], v[3], u[2], v[2]);
			}
			final float upTile = (v[2] - v[1]) * size * side;
			final int up = Math.max(1, Math.round(box[3] / upTile));
			for (int i = 0; i < up; i++) {
				final float y0 = y[1] + (box[3] * i / up);
				final float y1 = y[1] + (box[3] * (i + 1) / up);
				frameCell(batch, nine, x[0], y0, x[1], y1, u[0], v[2], u[1], v[1]);
				frameCell(batch, nine, x[2], y0, x[3], y1, u[2], v[2], u[3], v[1]);
			}
			return true;
		}
		final Texture edge = this.raceEdge[race];
		if (edge == null) {
			return false;
		}
		// An edge file is eight square pieces: left, right, top, bottom, then the corners upper left, upper right,
		// lower left and lower right. A corner is twice the ring: the picture's line lies in its outer half.
		final float c = 2 * ring;
		final float tile = 1f / 8f;
		final float ox = box[0] - ring;
		final float oy = box[1] - ring;
		final float ow = box[2] + (2 * ring);
		final float oh = box[3] + (2 * ring);
		frameCell(batch, edge, ox, oy + oh - c, ox + c, oy + oh, tile * 4, 1, tile * 5, 0);
		frameCell(batch, edge, ox + ow - c, oy + oh - c, ox + ow, oy + oh, tile * 5, 1, tile * 6, 0);
		frameCell(batch, edge, ox, oy, ox + c, oy + c, tile * 6, 1, tile * 7, 0);
		frameCell(batch, edge, ox + ow - c, oy, ox + ow, oy + c, tile * 7, 1, tile * 8, 0);
		final float lengthH = ow - (2 * c);
		final int across = Math.max(1, Math.round(lengthH / c));
		for (int i = 0; i < across; i++) {
			final float x0 = ox + c + (lengthH * i / across);
			final float x1 = ox + c + (lengthH * (i + 1) / across);
			turnedEdge(batch, edge, x0, oy + oh - c, x1, oy + oh, 2);
			turnedEdge(batch, edge, x0, oy, x1, oy + c, 3);
		}
		final float lengthV = oh - (2 * c);
		final int up = Math.max(1, Math.round(lengthV / c));
		for (int i = 0; i < up; i++) {
			final float y0 = oy + c + (lengthV * i / up);
			final float y1 = oy + c + (lengthV * (i + 1) / up);
			frameCell(batch, edge, ox, y0, ox + c, y1, 0, 1, tile, 0);
			frameCell(batch, edge, ox + ow - c, y0, ox + ow, y1, tile, 1, tile * 2, 0);
		}
		return true;
	}

	/** One piece of a frame picture on the box, v from the piece's bottom to its top. */
	private void frameCell(final SpriteBatch batch, final Texture texture, final float x0, final float y0,
			final float x1, final float y1, final float u0, final float vBottom, final float u1, final float vTop) {
		batch.draw(texture, worldX(x0), worldY(y0), worldW(x1 - x0), worldH(y1 - y0), u0, vBottom, u1, vTop);
	}

	/** A horizontal piece of an edge file, whose top and bottom tiles lie turned a quarter in the picture. */
	private void turnedEdge(final SpriteBatch batch, final Texture edge, final float x0, final float y0,
			final float x1, final float y1, final int tileIndex) {
		final float length = x1 - x0;
		final float thick = y1 - y0;
		final float w = worldW(thick);
		final float h = worldW(length);
		final float cx = worldX((x0 + x1) / 2);
		final float cy = worldY((y0 + y1) / 2);
		final int tileWidth = edge.getWidth() / 8;
		batch.draw(edge, cx - (w / 2), cy - (h / 2), w / 2, h / 2, w, h, 1f, 1f, 270f, tileIndex * tileWidth, 0,
				tileWidth, edge.getHeight(), false, false);
	}


	/** The player's own hero as the team roster knows it: its level and, when dead, the time to its revival. */
	void setPortraitModelShown(final boolean shown) {
		this.portraitModelShown = shown;
	}

	void setOwnHero(final HeroArenaRoster.Slot slot) {
		this.ownHero = slot;
	}

	/**
	 * The hero's level in a badge at the portrait's lower right, and while it is dead the seconds to its revival over
	 * its dimmed icon, whether or not it is selected: the console keeps showing the dead hero's window.
	 */
	private void renderHeroStatus(final SpriteBatch batch, final ArenaHudModel unit, final long now) {
		final HeroArenaRoster.Slot mine = this.ownHero;
		final boolean shownHero = (unit != null) && unit.hero;
		final boolean fallen = (mine != null) && mine.known && mine.dead && (unit == null);
		if (!shownHero && !fallen) {
			return;
		}
		final float[] p = this.layout.portrait;
		final boolean dead = fallen || unit.dead;
		int level = shownHero ? unit.heroLevel : mine.level;
		if (dead && this.portraitModelShown) {
			// The model shows through; the dark layer keeps the seconds readable.
			fill(batch, p, 0f, 0f, 0f, 0.55f);
		}
		if (fallen) {
			if (this.minimapTile != null) {
				if (!this.portraitModelShown) {
					fill(batch, p, 0.06f, 0.06f, 0.08f, 1f);
					renderDeadPortrait(batch, mine.type, p);
				}
				if (!raceFrame(batch, this.minimapRace, p)) {
					renderBezel(batch, p, 0.7f * this.layout.minimap[2] / (TILE_RIGHT - TILE_LEFT));
				}
			}
		}
		if (dead && (mine != null) && (mine.reviveSeconds != HeroArenaRoster.NO_TIME) && (mine.reviveSeconds >= 0)) {
			// Whole seconds, centred in the portrait's opening; a time that ran out while the hero is still dead shows none.
			final BitmapFont font = this.barFont;
			if (font != null) {
				final float scale = font.getData().scaleX;
				font.getData().setScale(scale * 2.2f);
				text(batch, font, seconds(mine.reviveSeconds), p, (mine.reviveSeconds < 5) && ((now / 200) % 2 == 0)
						? Color.WHITE : GOLD);
				font.getData().setScale(scale);
			}
		}
		if (level > 0) {
			final float size = p[2] * 0.3f;
			final float[] badge = this.statusBox;
			badge[0] = p[0] + p[2] - size - (p[2] * 0.04f);
			badge[1] = p[1] + (p[2] * 0.04f);
			badge[2] = size;
			badge[3] = size * 0.72f;
			fill(batch, badge, 0f, 0f, 0f, 0.8f);
			if (this.slotBorder != null) {
				batch.setColor(Color.WHITE);
				batch.draw(this.slotBorder, worldX(badge[0]), worldY(badge[1]), worldW(badge[2]), worldH(badge[3]));
			}
			final int clamped = Math.min(HeroArenaRoster.MAX_LEVEL, level);
			if (this.levelBadgeTexts[clamped] == null) {
				this.levelBadgeTexts[clamped] = Integer.toString(clamped);
			}
			text(batch, this.barFont, this.levelBadgeTexts[clamped], badge, Color.WHITE);
		}
	}

	private String seconds(final int seconds) {
		final int s = Math.max(0, Math.min(this.clockTexts.length - 1, seconds));
		if (this.clockTexts[s] == null) {
			this.clockTexts[s] = Integer.toString(s);
		}
		return this.clockTexts[s];
	}

	/** What a dead hero's window shows in place of its portrait model: its icon, dimmed. */
	private void renderDeadPortrait(final SpriteBatch batch, final War3ID typeId, final float[] p) {
		if (!typeId.equals(this.deadIconType)) {
			this.deadIconType = typeId;
			this.deadIcon = null;
			final War3ID id = typeId;
			final GameObject type = this.ui.war3MapViewer.getAllObjectData().getUnits().get(id);
			if (type != null) {
				final String art = type.getFieldAsString("Art", 0);
				if ((art != null) && !art.isEmpty()) {
					this.deadIcon = texture(art);
				}
			}
		}
		if (this.deadIcon != null) {
			// The icon fills the opening, cropped to its shape, never stretched.
			final float ratio = p[2] / p[3];
			float u0 = 0;
			float u1 = 1;
			float v0 = 1;
			float v1 = 0;
			if (ratio < 1) {
				u0 = (1 - ratio) / 2;
				u1 = 1 - u0;
			}
			else {
				final float crop = (1 - (1 / ratio)) / 2;
				v0 = 1 - crop;
				v1 = crop;
			}
			batch.setColor(0.45f, 0.45f, 0.5f, 1f);
			batch.draw(this.deadIcon, worldX(p[0]), worldY(p[1]), worldW(p[2]), worldH(p[3]), u0, v0, u1, v1);
			batch.setColor(Color.WHITE);
		}
	}

	private void bezelPiece(final SpriteBatch batch, final float x0, final float y0, final float x1, final float y1,
			final float u0, final float vBottom, final float u1, final float vTop) {
		batch.draw(this.minimapTile, worldX(x0), worldY(y0), worldW(x1 - x0), worldH(y1 - y0), u0, vBottom, u1, vTop);
	}

	/**
	 * The shop window looks its wares up in the simulation when the selection or the command card changed or the hero's
	 * items did, with the steps held; it is drawn from what it found, and the gold it shows comes from the frame.
	 */
	private void renderWindow(final SpriteBatch batch, final long now) {
		if (this.window.needsSimulation()) {
			// Drawn inside the interface's pass, where no step may be waited for: the window looks again on the next
			// frame while one runs.
			this.ui.war3MapViewer.tryWhileSimulationHeld(PerfStats.Micro.HOLD_SHOP, PerfStats.Count.HOLDS_SHOP,
					this.window::refresh);
		}
		this.window.render(batch, now);
	}

	/** Whether the frame says the unit with the handle is the one the console shows and it is the player's own or dead. */
	boolean shownIsOwnOrDead(final int handle) {
		final ArenaHudModel frame = this.model;
		return (frame != null) && (frame.unit == handle) && (frame.owned || frame.dead);
	}

	/** The local player's gold as the frame says. */
	int gold() {
		return this.model == null ? this.lastGold : (this.lastGold = this.model.gold);
	}

	/** Which items the hero carries, as the frame says (a number that changes with them). */
	long buyerItems() {
		return this.model == null ? this.lastBuyerItems : (this.lastBuyerItems = this.model.buyerItems);
	}

	private int lastGold;
	private long lastBuyerItems = 17;

	private long followedMillis;

	private void followCooldowns(final long now) {
		final long before = this.followedMillis == 0 ? now : this.followedMillis;
		this.followedMillis = now;
		final War3MapViewer viewer = this.ui.war3MapViewer;
		final float gameSpeed = viewer.isGamePaused() ? 0 : viewer.getTimeScale() * viewer.getReplaySpeed();
		this.attackSlot.followCooldown(before, now, gameSpeed);
		this.attributeSlot.followCooldown(before, now, gameSpeed);
		for (final Slot slot : this.slots) {
			slot.followCooldown(before, now, gameSpeed);
		}
		for (final Slot slot : this.fanSlots) {
			slot.followCooldown(before, now, gameSpeed);
		}
	}

	void render(final SpriteBatch batch, final ArenaHudModel unit, final long now) {
		this.model = unit;
		showItems();
		build(unit, now);
		followCooldowns(now);
		if (this.window.isModal()) {
			// On a phone the open shop takes the screen; the console waits under it.
			renderWindow(batch, now);
			batch.setColor(Color.WHITE);
			return;
		}
		renderAttackRadius(batch, unit, now);
		renderHeroStatus(batch, unit, now);
		if (unit != null) {
			renderBars(batch, unit);
			renderInventory(batch, unit, now);
			renderBuffs(batch);
		}
		if (this.gridMode) {
			renderGrid(batch, now);
		}
		else if (this.attackSlot.shown || this.hasHero || anySlot()) {
			renderBlock(batch, now);
		}
		buildMinions();
		if (!this.gridMode) {
			renderMinions(batch, now);
			renderFan(batch, now);
		}
		if ((unit != null) && (this.ui.selectedUnits.size() > 1)) {
			renderRow(batch);
		}
		if (this.attributeSlot.shown && !(this.chainOn && this.chain.active())) {
			renderRound(batch, this.attributeSlot, this.layout.attribute, now, false);
		}
		if (this.chainOn && this.chain.active()) {
			refreshChain(now);
			renderChain(batch);
		}
		else if (this.attackButton.aiming() || this.minionAim) {
			renderAim(batch);
		}
		if (this.wheel.isArmed()) {
			renderWheel(batch);
		}
		renderWindow(batch, now);
		if (tipDrawn()) {
			renderTip(batch);
		}
		batch.setColor(Color.WHITE);
	}

	/**
	 * The mark under the aiming finger: a ring with four ticks, red over an enemy, green over an ally it would deny and
	 * gold over the ground it would attack-move to.
	 */
	private void renderAim(final SpriteBatch batch) {
		final Color color = this.aim == ArenaAttackButton.Aim.ENEMY ? this.color.set(1f, 0.2f, 0.15f, 1f)
				: this.aim == ArenaAttackButton.Aim.DENY ? this.color.set(0.3f, 1f, 0.3f, 1f)
						: this.aim == null ? this.color.set(0.6f, 0.6f, 0.6f, 0.8f) : this.color.set(GOLD);
		final float radius = dp(this.layout.tablet ? 30 : 24);
		final float thick = dp(2.5f);
		final float cx = this.aimX;
		final float cy = this.aimY + aimLift();
		final boolean ring = (this.cursor == null) || (this.aim == ArenaAttackButton.Aim.ENEMY)
				|| (this.aim == ArenaAttackButton.Aim.DENY);
		if (ring) {
			ellipseLine(worldX(cx), worldY(cy), worldW(radius), 0, 0, worldH(radius), worldH(thick), color.toFloatBits());
			batch.draw(this.white, this.radiusQuads, 0, this.radiusQuads.length);
		}
		if (this.cursor != null) {
			batch.setColor(Color.WHITE);
			batch.draw(this.cursor, worldX(cx - radius), worldY(cy - radius), worldW(2 * radius), worldH(2 * radius),
					CURSOR_COLUMN / (float) CURSOR_COLUMNS, (CURSOR_ROW + 1) / (float) CURSOR_ROWS,
					(CURSOR_COLUMN + 1) / (float) CURSOR_COLUMNS, CURSOR_ROW / (float) CURSOR_ROWS);
			return;
		}
		final float[] tick = this.badge;
		final float length = radius * 0.55f;
		for (int i = 0; i < 4; i++) {
			final boolean vertical = (i % 2) == 0;
			final float sign = i < 2 ? 1 : -1;
			tick[0] = vertical ? cx - (thick / 2) : (sign > 0 ? cx + radius - (length / 2) : cx - radius - (length / 2));
			tick[1] = vertical ? (sign > 0 ? cy + radius - (length / 2) : cy - radius - (length / 2)) : cy - (thick / 2);
			tick[2] = vertical ? thick : length;
			tick[3] = vertical ? length : thick;
			fill(batch, tick, color.r, color.g, color.b, color.a);
		}
		tick[0] = cx - thick;
		tick[1] = cy - thick;
		tick[2] = thick * 2;
		tick[3] = thick * 2;
		fill(batch, tick, color.r, color.g, color.b, color.a);
	}

	private boolean anySlot() {
		for (final Slot slot : this.slots) {
			if (slot.shown) {
				return true;
			}
		}
		return false;
	}

	private void renderBars(final SpriteBatch batch, final ArenaHudModel unit) {
		final int life = unit.life;
		final int maxLife = unit.maxLife;
		final int mana = unit.mana;
		final int maxMana = unit.maxMana;
		if ((life != this.lastLife) || (maxLife != this.lastMaxLife)) {
			this.lastLife = life;
			this.lastMaxLife = maxLife;
			this.lifeText = life + " / " + maxLife;
		}
		if ((mana != this.lastMana) || (maxMana != this.lastMaxMana)) {
			this.lastMana = mana;
			this.lastMaxMana = maxMana;
			this.manaText = mana + " / " + maxMana;
		}
		final boolean hero = unit.hero;
		final float[] first = hero ? this.layout.xp : this.layout.hp;
		final float[] last = maxMana > 0 ? this.layout.mana : this.layout.hp;
		this.barsBox[0] = first[0];
		this.barsBox[1] = last[1];
		this.barsBox[2] = first[2];
		this.barsBox[3] = (first[1] + first[3]) - last[1];
		if (this.layout.raceBars) {
			fill(batch, this.barsBox, 0f, 0f, 0f, 1f);
			// The frame's opening is a hair smaller than the block, so its art covers the black edge and meets the bars.
			final float[] opening = this.plateBox;
			final float cover = dp(1.5f);
			opening[0] = this.barsBox[0] + cover;
			opening[1] = this.barsBox[1] + cover;
			opening[2] = this.barsBox[2] - (2 * cover);
			opening[3] = this.barsBox[3] - (2 * cover);
			if (!raceFrame(batch, unit.frameRace, opening)) {
				plate(batch, this.barsBox, this.layout.barPad);
			}
		}
		else {
			plate(batch, this.barsBox, this.layout.barPad);
		}
		bar(batch, this.layout.hp, this.hpFill, HP_COLOR, maxLife <= 0 ? 0 : life / (float) maxLife, this.lifeText);
		if (maxMana > 0) {
			// The mana bar is the health bar's picture in the mana colour, with a gold line between the two.
			bar(batch, this.layout.mana, this.hpFill, MANA_COLOR, mana / (float) maxMana, this.manaText);
			final float[] line = this.plateBox;
			line[0] = this.layout.hp[0];
			line[2] = this.layout.hp[2];
			line[1] = this.layout.mana[1] + this.layout.mana[3];
			line[3] = this.layout.hp[1] - line[1];
			fill(batch, line, GOLD.r, GOLD.g, GOLD.b, 1f);
		}
		if (hero) {
			fill(batch, this.layout.xp, 0.2f, 0.07f, 0.34f, 1f);
			bar(batch, this.layout.xp, null, XP_COLOR, unit.xpRatio, null);
		}
	}

	/**
	 * The gold frame of a hero's bars over its head: the plate's picture, spread over the box and a pad round it, with
	 * the box black on it, which the bars then stand in.
	 */
	private void plate(final SpriteBatch batch, final float[] box, final float pad) {
		final float[] outer = this.plateBox;
		outer[0] = box[0] - pad;
		outer[1] = box[1] - pad;
		outer[2] = box[2] + (2 * pad);
		outer[3] = box[3] + (2 * pad);
		if (this.heroFrame != null) {
			batch.setColor(Color.WHITE);
			batch.draw(this.heroFrame, worldX(outer[0]), worldY(outer[1]), worldW(outer[2]), worldH(outer[3]));
		}
		else {
			fill(batch, outer, GOLD.r, GOLD.g, GOLD.b, 1f);
		}
		fill(batch, box, 0f, 0f, 0f, 1f);
	}

	/** One bar's fill, inside the black of the plate; the label stands over it. */
	private void bar(final SpriteBatch batch, final float[] rect, final Texture texture, final Color tint,
			final float ratio, final String label) {
		final float inset = 0;
		final float width = (rect[2] - (2 * inset)) * Math.max(0, Math.min(1, ratio));
		if (width > 0) {
			batch.setColor(tint);
			// The fill pictures are grey and take the bar's colour, as the classic bars tint them.
			batch.draw(texture != null ? texture : this.white, worldX(rect[0] + inset), worldY(rect[1] + inset),
					worldW(width), worldH(rect[3] - (2 * inset)));
		}
		if (label != null) {
			text(batch, rect[3] >= dp(this.layout.tablet ? 18 : 14) ? this.barFont : this.smallFont, label, rect,
					Color.WHITE);
		}
	}

	private static boolean hasInventory(final ArenaHudModel unit) {
		return (unit != null) && (unit.itemCapacity > 0);
	}

	/** The square of a command in the grid of a building: the slot's frame, the icon, its cooldown and its count. */
	private void renderGrid(final SpriteBatch batch, final long now) {
		for (int i = 0; i < this.layout.grid.length; i++) {
			final CommandCardIcon icon = gridIcon(i);
			if ((icon == null) || !icon.isVisible() || (icon.getTexture() == null)) {
				continue;
			}
			final float[] rect = this.layout.grid[i];
			final float rim = this.slotBorder != null ? dp(4) : 0;
			if (this.slotBorder != null) {
				batch.setColor(Color.WHITE);
				batch.draw(this.slotBorder, worldX(rect[0]), worldY(rect[1]), worldW(rect[2]), worldH(rect[3]));
			}
			final float[] inner = this.slotInner;
			inner[0] = rect[0] + rim;
			inner[1] = rect[1] + rim;
			inner[2] = rect[2] - (2 * rim);
			inner[3] = rect[3] - (2 * rim);
			final boolean pressedNow = (this.pointerId != -1) && (this.pressed == Part.GRID)
					&& (this.pressedIndex == i);
			final float shade = pressedNow ? 0.7f : 1f;
			batch.setColor(icon.isNotEnoughMana() ? this.color.set(0.3f * shade, 0.5f * shade, shade, 1f)
					: this.color.set(shade, shade, shade, 1f));
			batch.draw(icon.getTexture(), worldX(inner[0]), worldY(inner[1]), worldW(inner[2]), worldH(inner[3]));
			final float cooldown = icon.cooldownLeft(now);
			if (cooldown > 0) {
				fillSquareSweep(worldX(inner[0]), worldY(inner[1]), worldW(inner[2]), worldH(inner[3]), cooldown,
						this.color.set(0, 0, 0, 0.65f).toFloatBits());
				batch.draw(this.white, this.fan, 0, this.fan.length);
			}
			cooldownNumber(batch, icon.getCooldownNumber(), icon.cooldownSecondsLeft(now), inner[0] + (inner[2] / 2),
					inner[1] + (inner[3] / 2), inner[3] * SQUARE_COOLDOWN_NUMBER);
			if (icon.isActive() || icon.isAutoCastActive()) {
				outline(batch, inner, GOLD, dp(2));
			}
			final int number = icon.getNumberOverlay();
			if (number >= 0) {
				numberBadge(batch, number, inner[0] + inner[2], inner[1], rect[3] * 0.42f);
			}
		}
		batch.setColor(Color.WHITE);
	}

	/** The card's button the grid's square of this place shows, null where the card has none. */
	private CommandCardIcon gridIcon(final int index) {
		final int row = index / ArenaHudLayout.GRID_COLUMNS;
		final int column = index % ArenaHudLayout.GRID_COLUMNS;
		if ((row >= MeleeUI.COMMAND_CARD_HEIGHT) || (column >= MeleeUI.COMMAND_CARD_WIDTH)) {
			return null;
		}
		return this.ui.commandCard[row][column];
	}

	/** The units of a selection of several that the row shows from {@link #rowOffset}; the last square is "+N". */
	private int rowUnits(final int count) {
		return count <= ArenaHudLayout.ROW_SLOTS ? count : ArenaHudLayout.ROW_SLOTS - 1;
	}

	private void renderRow(final SpriteBatch batch) {
		final List<RenderUnit> selected = this.ui.selectedUnits;
		final int count = selected.size();
		final int shown = rowUnits(count);
		if (this.rowOffset >= count) {
			this.rowOffset = 0;
		}
		for (int i = 0; i < ArenaHudLayout.ROW_SLOTS; i++) {
			if ((i > shown) || ((i == shown) && (count <= shown))) {
				break;
			}
			final float[] rect = this.layout.row[i];
			final float rim = this.slotBorder != null ? dp(3) : 0;
			if (this.slotBorder != null) {
				batch.setColor(Color.WHITE);
				batch.draw(this.slotBorder, worldX(rect[0]), worldY(rect[1]), worldW(rect[2]), worldH(rect[3]));
			}
			final float[] inner = this.slotInner;
			inner[0] = rect[0] + rim;
			inner[1] = rect[1] + rim;
			inner[2] = rect[2] - (2 * rim);
			inner[3] = rect[3] - (2 * rim);
			if (i == shown) {
				if (count > shown) {
					fill(batch, inner, 0.03f, 0.03f, 0.03f, 0.9f);
					text(batch, this.barFont, "+" + (count - shown), inner, Color.WHITE);
				}
				continue;
			}
			final int at = (this.rowOffset + i) % count;
			final boolean known = (this.model != null) && (at < this.model.selectedCount);
			final UnitIconUI iconUI = !known ? null
					: this.ui.war3MapViewer.getAbilityDataUI().getUnitUI(this.model.selectedType[at]);
			final Texture icon = iconUI == null ? null : iconUI.getIcon();
			if (icon != null) {
				batch.setColor(Color.WHITE);
				batch.draw(icon, worldX(inner[0]), worldY(inner[1]), worldW(inner[2]), worldH(inner[3]));
			}
			else {
				fill(batch, inner, 0.03f, 0.03f, 0.03f, 0.9f);
			}
			final float share = known ? this.model.selectedShare[at] : 0;
			final float[] bar = this.badge;
			bar[0] = inner[0];
			bar[1] = inner[1];
			bar[2] = inner[2] * share;
			bar[3] = dp(3);
			fill(batch, bar, share > 0.5f ? 0.1f : 1f, share > 0.5f ? 0.85f : 0.3f, 0.1f, 1f);
			if (known && (this.model.selectedUnit[at] == this.builtUnit)) {
				outline(batch, inner, GOLD, dp(2));
			}
		}
		batch.setColor(Color.WHITE);
	}

	private void renderInventory(final SpriteBatch batch, final ArenaHudModel unit, final long now) {
		if (!hasInventory(unit)) {
			return;
		}
		final int width = this.ui.inventoryWidth;
		for (int i = 0; i < ArenaHudLayout.INVENTORY_SLOTS; i++) {
			final float[] rect = this.layout.inventory[i];
			final boolean exists = i < unit.itemCapacity;
			final boolean down = (this.pointerId != -1) && (this.pressed == Part.ITEM) && (this.pressedIndex == i);
			final float[] inner = this.slotInner;
			if (this.slotCell != null) {
				// The console's own cell: its backdrop with the empty-slot art, and the rim the item's icon stands in.
				final float size = 512f;
				batch.setColor(down ? this.color.set(0.7f, 0.7f, 0.7f, 1f) : Color.WHITE);
				batch.draw(this.slotCell, worldX(rect[0]), worldY(rect[1]), worldW(rect[2]), worldH(rect[3]),
						CELL_LEFT / size, (CELL_TOP + CELL_SIDE) / size, (CELL_LEFT + CELL_SIDE) / size, CELL_TOP / size);
				final float rim = rect[2] * CELL_RIM / CELL_SIDE;
				inner[0] = rect[0] + rim;
				inner[1] = rect[1] + rim;
				inner[2] = rect[2] - (2 * rim);
				inner[3] = rect[3] - (2 * rim);
				if (!exists) {
					// A slot the unit has not: the console's cover for it.
					if (this.slotFiller != null) {
						batch.setColor(Color.WHITE);
						batch.draw(this.slotFiller, worldX(inner[0]), worldY(inner[1]), worldW(inner[2]), worldH(inner[3]));
					}
					else {
						fill(batch, inner, 0f, 0f, 0f, 0.7f);
					}
				}
			}
			else {
				// The slot's frame is drawn first and the slot inside its rim: the frame's art is dark in the middle.
				final float rim = this.slotBorder != null ? dp(4) : 0;
				if (this.slotBorder != null) {
					batch.setColor(Color.WHITE);
					batch.draw(this.slotBorder, worldX(rect[0]), worldY(rect[1]), worldW(rect[2]), worldH(rect[3]));
				}
				inner[0] = rect[0] + rim;
				inner[1] = rect[1] + rim;
				inner[2] = rect[2] - (2 * rim);
				inner[3] = rect[3] - (2 * rim);
				if (this.slotFiller != null) {
					batch.setColor(exists ? Color.WHITE : this.color.set(0.45f, 0.45f, 0.45f, 0.8f));
					batch.draw(this.slotFiller, worldX(inner[0]), worldY(inner[1]), worldW(inner[2]), worldH(inner[3]));
				}
				else {
					final float shade = exists ? 0.03f : 0.25f;
					fill(batch, inner, shade, shade, shade, 0.9f);
				}
			}
			final CommandCardIcon icon = inventoryIcon(i, width);
			if (exists && (icon != null) && icon.isVisible() && (icon.getTexture() != null)
					&& !(this.carrying && (this.pressed == Part.ITEM) && (this.pressedIndex == i))) {
				batch.setColor(icon.isNotEnoughMana() ? this.color.set(0.3f, 0.5f, 1f, 1f) : Color.WHITE);
				batch.draw(icon.getTexture(), worldX(inner[0]), worldY(inner[1]), worldW(inner[2]), worldH(inner[3]));
				final float cooldown = icon.cooldownLeft(now);
				if (cooldown > 0) {
					fillSquareSweep(worldX(inner[0]), worldY(inner[1]), worldW(inner[2]), worldH(inner[3]), cooldown,
							this.color.set(0, 0, 0, 0.65f).toFloatBits());
					batch.draw(this.white, this.fan, 0, this.fan.length);
				}
				cooldownNumber(batch, icon.getCooldownNumber(), icon.cooldownSecondsLeft(now), inner[0] + (inner[2] / 2),
						inner[1] + (inner[3] / 2), inner[3] * SQUARE_COOLDOWN_NUMBER);
				final int number = icon.getNumberOverlay();
				if (number >= 0) {
					numberBadge(batch, number, inner[0] + inner[2], inner[1], rect[3] * 0.42f);
				}
			}
			if ((this.slotCell == null) && (this.slotBorder == null)) {
				outline(batch, rect, this.color.set(0, 0, 0, 0.9f), dp(1));
			}
		}
	}

	/**
	 * The cooldown of a square button: the share of the square still to wait, clockwise from the top, as the clock of
	 * the console's buttons sweeps it. The pie's rays end on the square's edge.
	 */
	private void fillSquareSweep(final float x, final float y, final float width, final float height,
			final float share, final float colorBits) {
		final float cx = x + (width / 2);
		final float cy = y + (height / 2);
		final int segments = this.fan.length / 20;
		final double sweep = 2 * Math.PI * share;
		for (int i = 0; i < segments; i++) {
			final double a0 = (Math.PI / 2) - ((sweep * i) / segments);
			final double a1 = (Math.PI / 2) - ((sweep * (i + 1)) / segments);
			int at = i * 20;
			at = vertex(at, cx, cy, colorBits);
			at = squareVertex(at, cx, cy, width / 2, height / 2, a0, colorBits);
			at = squareVertex(at, cx, cy, width / 2, height / 2, a1, colorBits);
			squareVertex(at, cx, cy, width / 2, height / 2, a1, colorBits);
		}
	}

	private int squareVertex(final int at, final float cx, final float cy, final float halfWidth,
			final float halfHeight, final double angle, final float colorBits) {
		final float c = (float) Math.cos(angle);
		final float sn = (float) Math.sin(angle);
		final float reach = 1f / Math.max(Math.abs(c), Math.abs(sn));
		return vertex(at, cx + (c * reach * halfWidth), cy + (sn * reach * halfHeight), colorBits);
	}

	private CommandCardIcon inventoryIcon(final int slot, final int width) {
		if (width <= 0) {
			return null;
		}
		final int row = slot / width;
		final int column = slot % width;
		if (row >= this.ui.inventoryIcons.length) {
			return null;
		}
		return this.ui.inventoryIcons[row][column];
	}

	private final String[] numbers = new String[100];

	private String number(final int value) {
		if ((value < 0) || (value >= this.numbers.length)) {
			return Integer.toString(value);
		}
		String text = this.numbers[value];
		if (text == null) {
			text = Integer.toString(value);
			this.numbers[value] = text;
		}
		return text;
	}

	/** A number in the bottom right corner of a button, on the game's small plate. */
	private void numberBadge(final SpriteBatch batch, final int value, final float right, final float bottom,
			final float size) {
		final float[] box = this.badge;
		box[0] = right - size;
		box[1] = bottom;
		box[2] = size;
		box[3] = size;
		if (this.numberOverlay != null) {
			batch.setColor(Color.WHITE);
			batch.draw(this.numberOverlay, worldX(box[0]), worldY(box[1]), worldW(box[2]), worldH(box[3]));
		}
		else {
			fill(batch, box, 0, 0, 0, 0.7f);
		}
		text(batch, this.smallFont, number(value), box, Color.WHITE);
	}

	private final float[] badge = new float[4];
	private final float[] buffRect = new float[4];

	/** The seconds a button cools down yet, in white with a shadow over its middle, with letters of the height. */
	private void cooldownNumber(final SpriteBatch batch, final CooldownNumber number, final float secondsLeft,
			final float x, final float y, final float height) {
		if (!GameOptions.get().isCooldownNumbers()) {
			return;
		}
		final String text = number.of(secondsLeft);
		if (text == null) {
			return;
		}
		// The button is wide enough for three digits.
		final BitmapFont font = numberFont(text.length() > 3 ? (height * 3) / text.length() : height);
		font.setColor(Color.BLACK);
		final GlyphLayout shadow = number.shadow.of(font, text);
		final float left = worldX(x) - (shadow.width / 2);
		final float top = worldY(y) + (shadow.height / 2);
		font.draw(batch, shadow, left + worldW(dp(1.5f)), top - worldH(dp(1.5f)));
		font.setColor(Color.WHITE);
		font.draw(batch, number.front.of(font, text), left, top);
	}

	private final BitmapFont[] numberFonts = new BitmapFont[4];
	private final int[] numberFontSizes = new int[4];
	private int numberFontNext;

	/** The font of a height, kept for the few sizes the buttons have at one time. */
	private BitmapFont numberFont(final float height) {
		final int size = Math.max(1, Math.round(worldH(height)));
		for (int i = 0; i < this.numberFonts.length; i++) {
			if ((this.numberFonts[i] != null) && (this.numberFontSizes[i] == size)) {
				return this.numberFonts[i];
			}
		}
		final BitmapFont font = this.ui.rootFrame.generateFontPixels(size);
		this.numberFonts[this.numberFontNext] = font;
		this.numberFontSizes[this.numberFontNext] = size;
		this.numberFontNext = (this.numberFontNext + 1) % this.numberFonts.length;
		return font;
	}

	private int buffCount() {
		int count = 0;
		for (final BuffBarIcon icon : this.ui.buffBarIcons) {
			if ((icon != null) && icon.isVisible() && (icon.getTexture() != null)) {
				count++;
			}
		}
		return count;
	}

	/** Where the buff of this place in the row is, in the shared rectangle; false past the row's end. */
	private boolean buffAt(final int index, final int count) {
		final float size = this.layout.buffSize;
		final float gap = this.layout.buffGap;
		final float rowWidth = (count * size) + ((count - 1) * gap);
		this.buffRect[0] = (this.layout.buffMiddle - (rowWidth / 2)) + (index * (size + gap));
		this.buffRect[1] = this.layout.shownBuffBottom;
		this.buffRect[2] = size;
		this.buffRect[3] = size;
		return index < count;
	}

	private void renderBuffs(final SpriteBatch batch) {
		final int count = buffCount();
		int index = 0;
		for (final BuffBarIcon icon : this.ui.buffBarIcons) {
			if ((icon == null) || !icon.isVisible() || (icon.getTexture() == null)) {
				continue;
			}
			buffAt(index++, count);
			batch.setColor(Color.WHITE);
			batch.draw(icon.getTexture(), worldX(this.buffRect[0]), worldY(this.buffRect[1]), worldW(this.buffRect[2]),
					worldH(this.buffRect[3]));
			outline(batch, this.buffRect, icon.isPositive() ? this.color.set(0.2f, 0.8f, 0.2f, 1f)
					: this.color.set(0.9f, 0.15f, 0.1f, 1f), dp(1));
		}
	}

	private void renderBlock(final SpriteBatch batch, final long now) {
		final boolean targeting = (this.ui.activeCommand != null) || inMenu();
		if (targeting || this.attackSlot.shown) {
			renderRound(batch, this.attackSlot, this.layout.attack, now, targeting);
		}
		if (denyShown()) {
			renderRound(batch, this.denySlot, this.layout.deny, now, false);
		}
		if (lastHitShown()) {
			renderRound(batch, this.lastHitSlot, this.layout.lastHit, now, false);
		}
		if (heroesShown()) {
			// The gold rim and the picture in colour say that only heroes are picked.
			this.heroesSlot.autoCast = this.ui.arenaExtras.heroesOnly(this.ui.arenaSettings());
			this.heroesSlot.texture = this.heroesSlot.autoCast ? this.heroesOnIcon : this.heroesOffIcon;
			renderRound(batch, this.heroesSlot, this.layout.heroes, now, false);
		}
		int last = -1;
		for (int i = 0; i < this.slots.length; i++) {
			if (this.slots[i].shown) {
				last = i;
			}
		}
		for (int i = 0; i <= last; i++) {
			// The outer arc shows only for a unit with more buttons than the inner one holds.
			if ((i >= ArenaHudLayout.INNER_SLOTS) && (last < ArenaHudLayout.INNER_SLOTS)) {
				break;
			}
			if (this.slots[i].shown) {
				final boolean chained = this.chainOn && this.chain.active();
				if (chained && !this.chain.offered(i) && !isChainSource(Part.ABILITY, i)) {
					// The ring shows only what the minions can cast, besides the button the finger came from.
					continue;
				}
				if (this.slots[i].more) {
					this.slots[i].autoCast = this.fanOpen;
				}
				this.chainHot = chained && ((this.chain.candidate() == i) || (this.chain.chosen() == i)) ? this.slots[i]
						: null;
				this.chainGrey = chained && this.chain.offered(i) && !this.chain.ready(i) ? this.slots[i] : null;
				renderRound(batch, this.slots[i], this.layout.abilities[i], now, false);
				this.chainHot = null;
				this.chainGrey = null;
				final int group = this.hasHero ? skillGroupOf(this.slots[i].skill) : -1;
				if (group >= 0) {
					// How many of the skill's minions live, at the top left: a long press and a drag orders them.
					final float[] circle = this.layout.abilities[i];
					final float size = circle[2] * 0.62f;
					numberBadge(batch, this.model.skillGroupCountOf[group], (circle[0] - (circle[2] * 0.45f)) + size,
							circle[1] + (circle[2] * 0.4f), size);
				}
			}
		}
	}

	/** The buttons of the opened more fan, on a dark ground so they stand out of the world. */
	private void renderFan(final SpriteBatch batch, final long now) {
		if (!this.fanOpen || (this.fanCount <= 0) || (this.ui.activeCommand != null)) {
			return;
		}
		layoutFan();
		for (int i = 0; i < this.fanCount; i++) {
			if (!this.fanSlots[i].shown) {
				continue;
			}
			final float[] circle = this.fanCircles[i];
			final float grow = circle[2] * 1.14f;
			batch.setColor(0f, 0f, 0f, 0.55f);
			batch.draw(this.disc, worldX(circle[0] - grow), worldY(circle[1] - grow), worldW(2 * grow), worldH(2 * grow));
		}
		for (int i = 0; i < this.fanCount; i++) {
			if (this.fanSlots[i].shown) {
				renderRound(batch, this.fanSlots[i], this.fanCircles[i], now, false);
			}
		}
	}

	/** Whether the outer arc of spells is shown, which the minion buttons then stand clear of. */
	private boolean outerShown() {
		for (int i = ArenaHudLayout.INNER_SLOTS; i < this.slots.length; i++) {
			if (this.slots[i].shown) {
				return true;
			}
		}
		return false;
	}

	private float[] minionCircle(final int index) {
		return outerShown() ? this.layout.minionsFar[index] : this.layout.minions[index];
	}

	/**
	 * The buttons of the minions no skill made: one a unit type, shown while one of the type lives and the console is
	 * the hero's or such a minion's own; beside the commands of another unit they would pass for its skills.
	 */
	private void buildMinions() {
		final ArenaHudModel frame = this.model;
		final boolean heroConsole = (frame != null) && frame.showsMinionButtons();
		for (int i = 0; i < this.minionSlots.length; i++) {
			final Slot slot = this.minionSlots[i];
			final boolean has = heroConsole && (i < frame.typeGroupCount) && (frame.typeGroupCountOf[i] > 0);
			if (!has || !this.ui.arenaHudOn()) {
				slot.clear();
				this.minionTypes[i] = null;
				continue;
			}
			final War3ID type = frame.typeGroupType[i];
			if (!type.equals(this.minionTypes[i]) || !slot.shown) {
				slot.clear();
				this.minionTypes[i] = type;
				final UnitIconUI iconUI = this.ui.war3MapViewer.getAbilityDataUI().getUnitUI(type);
				slot.texture = iconUI == null ? null : iconUI.getIcon();
				slot.tip = frame.typeGroupName[i];
			}
			slot.shown = true;
			slot.usable = true;
			this.minionLife[i] = frame.typeGroupLife[i];
			this.minionCount[i] = frame.typeGroupCountOf[i];
		}
	}

	/** The group of the skill's living minions in the frame being drawn, -1 for none. */
	private int skillGroupOf(final War3ID skill) {
		final ArenaHudModel frame = this.model;
		if (frame == null) {
			return -1;
		}
		final int group = frame.skillGroupOf(skill);
		return (group >= 0) && (frame.skillGroupCountOf[group] > 0) ? group : -1;
	}

	private void renderMinions(final SpriteBatch batch, final long now) {
		for (int i = 0; i < this.minionSlots.length; i++) {
			final Slot slot = this.minionSlots[i];
			if (!slot.shown) {
				continue;
			}
			final float[] circle = minionCircle(i);
			renderRound(batch, slot, circle, now, false);
			// The weakest unit's life, as a strip at the bottom inside the ring.
			final float[] box = this.badge;
			final float w = circle[2] * 1.0f;
			box[0] = circle[0] - (w / 2);
			box[1] = circle[1] - (circle[2] * RING_INNER);
			box[2] = w;
			box[3] = circle[2] * 0.16f;
			fill(batch, box, 0, 0, 0, 0.7f);
			box[2] = w * this.minionLife[i];
			fill(batch, box, HP_COLOR.r, HP_COLOR.g, HP_COLOR.b, 1f);
			if (this.minionCount[i] > 1) {
				final float size = circle[2] * 0.62f;
				numberBadge(batch, this.minionCount[i], circle[0] + (circle[2] * 0.9f), circle[1] + (circle[2] * 0.4f),
						size);
			}
		}
	}

	/** A round button: the ring, the icon inside it, its cooldown, its level at the bottom and the learn glow. */
	private void renderRound(final SpriteBatch batch, final Slot slot, final float[] circle, final long now,
			final boolean cancel) {
		final float cx = worldX(circle[0]);
		final float cy = worldY(circle[1]);
		final float rx = worldW(circle[2]);
		final float ry = worldH(circle[2]);
		final boolean aimed = (!cancel && slot.usable && (this.ui.activeCommand != null)
				&& (this.ui.activeCommand.getHandleId() == slot.abilityHandleId)
				&& (this.ui.activeCommandOrderId == slot.orderId)) || (slot == this.chainHot);
		final boolean pressedNow = (this.pointerId != -1) && (this.pressed != Part.NONE)
				&& (((this.pressed == Part.ATTACK) && (slot == this.attackSlot))
						|| ((this.pressed == Part.DENY) && (slot == this.denySlot))
						|| ((this.pressed == Part.LASTHIT) && (slot == this.lastHitSlot))
						|| ((this.pressed == Part.HEROES) && (slot == this.heroesSlot))
						|| ((this.pressed == Part.ATTRIBUTE) && (slot == this.attributeSlot))
						|| ((this.pressed == Part.ABILITY) && (this.pressedIndex >= 0)
								&& (this.slots[this.pressedIndex] == slot))
						|| ((this.pressed == Part.FAN) && (this.pressedIndex >= 0)
								&& (this.fanSlots[this.pressedIndex] == slot))
						|| ((this.pressed == Part.MINION) && (this.pressedIndex >= 0)
								&& (this.minionSlots[this.pressedIndex] == slot)));
		if (slot.learnable) {
			final float pulse = 0.65f + (0.35f * (float) Math.sin(now / 220.0));
			additive(batch, true);
			batch.setColor(this.color.set(GOLD).mul(1, 1, 1, pulse));
			final Texture halo = this.glow != null ? this.glow : this.disc;
			batch.draw(halo, cx - (rx * 1.6f), cy - (ry * 1.6f), rx * 3.2f, ry * 3.2f);
			batch.draw(halo, cx - (rx * 1.3f), cy - (ry * 1.3f), rx * 2.6f, ry * 2.6f);
			additive(batch, false);
		}
		if (this.ring != null) {
			batch.setColor(aimed || slot.autoCast || slot.learnable ? GOLD : Color.WHITE);
			batch.draw(this.ring, cx - rx, cy - ry, 2 * rx, 2 * ry);
		}
		else {
			batch.setColor(0.05f, 0.05f, 0.05f, 0.85f);
			batch.draw(this.disc, cx - rx, cy - ry, 2 * rx, 2 * ry);
		}
		final Texture texture = cancel ? this.cancelIcon
				: (slot == this.attackSlot) && (slot.texture == null) ? this.attackIcon : slot.texture;
		if (texture != null) {
			final float inner = ry * RING_INNER;
			final boolean dim = !cancel && (slot.skill != null) && (slot.level == 0) && !slot.learnable;
			final float shade = pressedNow ? 0.7f : 1f;
			final Color tint = dim || (slot == this.chainGrey) ? this.color.set(0.35f * shade, 0.35f * shade, 0.35f * shade, 1f)
					: slot.notEnoughMana ? this.color.set(0.3f * shade, 0.5f * shade, 1f * shade, 1f)
							: this.color.set(shade, shade, shade, 1f);
			ThumbRingView.fillFan(this.fan, cx, cy, inner, tint.toFloatBits(), ICON_USED);
			stretchFan(cx, cy, rx / ry);
			batch.draw(texture, this.fan, 0, this.fan.length);
			if (!cancel) {
				final float cooldown = slot.cooldownLeft(now);
				if (cooldown > 0) {
					fillPie(cx, cy, inner, rx / ry, cooldown, this.color.set(0, 0, 0, 0.65f).toFloatBits());
					batch.draw(this.white, this.fan, 0, this.fan.length);
					cooldownNumber(batch, slot.cooldownNumber, (slot.cooldownEndMillis - now) / 1000f, circle[0], circle[1],
							circle[2] * ROUND_COOLDOWN_NUMBER);
				}
			}
		}
		if (!cancel && (slot.levelText != null)) {
			// The level stands at the bottom inside the ring, on a dark strip.
			final float h = circle[2] * 0.36f;
			final float w = circle[2] * 1.0f;
			final float[] box = this.badge;
			box[0] = circle[0] - (w / 2);
			box[1] = circle[1] - (circle[2] * RING_INNER);
			box[2] = w;
			box[3] = h;
			fill(batch, box, 0, 0, 0, 0.6f);
			text(batch, this.smallFont, slot.levelText, box, slot.level >= slot.maxLevel ? GOLD : Color.WHITE);
		}
		if (slot.learnable) {
			final float size = circle[2] * PLUS_SIZE;
			final float px = circle[0] + (circle[2] * ArenaLearnTap.PLUS_CENTER) - (size / 2);
			final float py = circle[1] + (circle[2] * ArenaLearnTap.PLUS_CENTER) - (size / 2);
			batch.setColor(Color.WHITE);
			batch.draw(this.plus, worldX(px), worldY(py), worldW(size), worldH(size));
		}
		batch.setColor(Color.WHITE);
	}

	/** Makes a fan drawn round (cx, cy) wider by the factor, so circles stay round on a stretched interface. */
	private void stretchFan(final float cx, final float cy, final float factor) {
		if (Math.abs(factor - 1) < 1e-3f) {
			return;
		}
		for (int i = 0; i < this.fan.length; i += 5) {
			this.fan[i] = cx + ((this.fan[i] - cx) * factor);
		}
	}

	/** A pie of the share of a circle, clockwise from the top, as the fan of quads the batch draws. */
	private void fillPie(final float cx, final float cy, final float radius, final float stretch, final float share,
			final float colorBits) {
		final int segments = this.fan.length / 20;
		final double sweep = 2 * Math.PI * share;
		for (int i = 0; i < segments; i++) {
			final double a0 = (Math.PI / 2) - ((sweep * i) / segments);
			final double a1 = (Math.PI / 2) - ((sweep * (i + 1)) / segments);
			int at = i * 20;
			at = vertex(at, cx, cy, colorBits);
			at = vertex(at, cx + ((float) Math.cos(a0) * radius * stretch), cy + ((float) Math.sin(a0) * radius),
					colorBits);
			at = vertex(at, cx + ((float) Math.cos(a1) * radius * stretch), cy + ((float) Math.sin(a1) * radius),
					colorBits);
			vertex(at, cx + ((float) Math.cos(a1) * radius * stretch), cy + ((float) Math.sin(a1) * radius), colorBits);
		}
	}

	private int vertex(final int at, final float x, final float y, final float colorBits) {
		this.fan[at] = x;
		this.fan[at + 1] = y;
		this.fan[at + 2] = colorBits;
		this.fan[at + 3] = 0.5f;
		this.fan[at + 4] = 0.5f;
		return at + 5;
	}

	private void additive(final SpriteBatch batch, final boolean on) {
		if (on) {
			batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
		}
		else {
			batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
		}
	}

	private static final int RADIUS_SEGMENTS = 72;

	/**
	 * The circle Attack searches in, on the ground round the unit: shown while Attack is held and for a moment after a
	 * tap as a thin line like the stick's edge, as the camera sees the ground.
	 */
	private void renderAttackRadius(final SpriteBatch batch, final ArenaHudModel unit, final long now) {
		final boolean flash = (now - this.attackFlashMillis) < ATTACK_FLASH_MILLIS;
		if ((unit == null) || !(this.attackHeld || flash) || (this.white == null)) {
			return;
		}
		final float alpha = this.attackHeld ? 0.85f : 0.85f * (1 - ((now - this.attackFlashMillis) / (float) ATTACK_FLASH_MILLIS));
		final float radius = ArenaAttackPick.radius(unit.attackRange, this.ui.arenaSettings().attackReachScale());
		final float z = this.ui.war3MapViewer.terrain.getGroundHeight(unit.x, unit.y);
		final float cx = project(unit.x, unit.y, z, 0);
		final float cy = this.point.y;
		// The ring is drawn from three projected points, which holds only near the middle of the view; a hero off the
		// screen gets no ring rather than a stretched one.
		final Viewport viewport = this.ui.uiViewport;
		if ((cx < 0) || (cy < 0) || (cx > viewport.getWorldWidth()) || (cy > viewport.getWorldHeight())) {
			return;
		}
		final float ex = project(unit.x + radius, unit.y, z, 0);
		final float ey = this.point.y;
		project(unit.x, unit.y + radius, z, 0);
		final float nx = this.point.x;
		final float ny = this.point.y;
		if (this.attackRing != null) {
			// The game's own selection circle, its square laid on the ground parallelogram of the radius so the
			// round picture becomes the same ellipse the camera sees.
			final float ax = ex - cx;
			final float ay = ey - cy;
			final float bx = nx - cx;
			final float by = ny - cy;
			final float bits = this.color.set(GOLD).mul(1, 1, 1, alpha).toFloatBits();
			final float[] q = this.ringQuad;
			putRingVertex(q, 0, cx - ax - bx, cy - ay - by, bits, 0, 1);
			putRingVertex(q, 5, cx + ax - bx, cy + ay - by, bits, 1, 1);
			putRingVertex(q, 10, cx + ax + bx, cy + ay + by, bits, 1, 0);
			putRingVertex(q, 15, cx - ax + bx, cy - ay + by, bits, 0, 0);
			batch.draw(this.attackRing, q, 0, q.length);
			batch.setColor(Color.WHITE);
			return;
		}
		// A soft wide line under a sharp thin one, both of a constant width on the screen.
		final float soft = this.color.set(GOLD).mul(1, 1, 1, alpha * 0.3f).toFloatBits();
		ellipseLine(cx, cy, ex - cx, ey - cy, nx - cx, ny - cy, worldH(dp(6)), soft);
		batch.draw(this.white, this.radiusQuads, 0, this.radiusQuads.length);
		final float sharp = this.color.set(GOLD).mul(1, 1, 1, alpha).toFloatBits();
		ellipseLine(cx, cy, ex - cx, ey - cy, nx - cx, ny - cy, worldH(dp(2)), sharp);
		batch.draw(this.white, this.radiusQuads, 0, this.radiusQuads.length);
		batch.setColor(Color.WHITE);
	}

	private static void putRingVertex(final float[] out, final int at, final float x, final float y,
			final float colorBits, final float u, final float v) {
		out[at] = x;
		out[at + 1] = y;
		out[at + 2] = colorBits;
		out[at + 3] = u;
		out[at + 4] = v;
	}

	/**
	 * The quads of a line of this width along the ellipse round (cx, cy) whose half axes are the two vectors, the
	 * ground circle as the camera sees it.
	 */
	private void ellipseLine(final float cx, final float cy, final float ax, final float ay, final float bx,
			final float by, final float width, final float colorBits) {
		final float half = width / 2;
		for (int i = 0; i < RADIUS_SEGMENTS; i++) {
			final double a0 = (2 * Math.PI * i) / RADIUS_SEGMENTS;
			final double a1 = (2 * Math.PI * (i + 1)) / RADIUS_SEGMENTS;
			int at = i * 20;
			at = edgeVertex(at, cx, cy, ax, ay, bx, by, a0, -half, colorBits);
			at = edgeVertex(at, cx, cy, ax, ay, bx, by, a0, half, colorBits);
			at = edgeVertex(at, cx, cy, ax, ay, bx, by, a1, half, colorBits);
			edgeVertex(at, cx, cy, ax, ay, bx, by, a1, -half, colorBits);
		}
	}

	private int edgeVertex(final int at, final float cx, final float cy, final float ax, final float ay, final float bx,
			final float by, final double angle, final float offset, final float colorBits) {
		final float cos = (float) Math.cos(angle);
		final float sin = (float) Math.sin(angle);
		final float px = (ax * cos) + (bx * sin);
		final float py = (ay * cos) + (by * sin);
		// Out along the ellipse's normal, the tangent turned a quarter.
		final float tx = (-ax * sin) + (bx * cos);
		final float ty = (-ay * sin) + (by * cos);
		final float length = Math.max(1e-6f, (float) Math.hypot(tx, ty));
		final float[] out = this.radiusQuads;
		out[at] = cx + px + ((ty / length) * offset);
		out[at + 1] = cy + py - ((tx / length) * offset);
		out[at + 2] = colorBits;
		out[at + 3] = 0.5f;
		out[at + 4] = 0.5f;
		return at + 5;
	}

	/** The interface world point of a map point; the y stays in {@link #point}. */
	private float project(final float x, final float y, final float z, final int unused) {
		this.worldPoint.set(x, y, z);
		this.ui.war3MapViewer.worldScene.camera.worldToScreen(this.point, this.worldPoint);
		this.ui.uiViewport.unproject(this.point);
		return this.point.x;
	}

	private final float[] tipRect = new float[4];
	private float tipFitKey;
	private String tipFitTitle;
	private String tipFitBody;
	private float tipFitWidth;
	private float tipFitScale;
	private float tipFitHeight;
	private String tipTitle;
	private String tipBody;

	private void renderTip(final SpriteBatch batch) {
		if ((this.tipTitle == null) && (this.tipBody == null)) {
			return;
		}
		final String title = this.tipTitle == null ? "" : ArenaRecipes.plain(this.tipTitle);
		final String body = this.tipBody == null ? "" : ArenaRecipes.plain(this.tipBody);
		final float pad = dp(8);
		final float bottom = this.layout.buffBottom + this.layout.buffSize + dp(10);
		// The top bar's buttons and the resources stay clear; a long text first gets a wider box, then a smaller font.
		final float limit = this.layout.height - Math.max(dp(this.layout.tablet ? 44 : 40), 0.06f * this.layout.height);
		final float available = Math.max(dp(40), limit - bottom);
		final float baseWidth = dp(this.layout.tablet ? 360 : 300);
		final float maxWidth = Math.max(baseWidth, Math.min(baseWidth * 1.5f, this.layout.width - (2 * this.layout.side) - dp(16)));
		final float savedScale = this.tipFont.getData().scaleX;
		final float key = available + baseWidth + (savedScale * 7919f) + (this.layout.width * 3f);
		if ((this.tipFitKey != key) || !body.equals(this.tipFitBody) || !title.equals(this.tipFitTitle)) {
			float fitWidth = baseWidth;
			float fitScale = 1f;
			float fitHeight = measureTip(title, body, fitWidth, fitScale, pad);
			if (fitHeight > available) {
				fitWidth = maxWidth;
				fitHeight = measureTip(title, body, fitWidth, fitScale, pad);
				while ((fitHeight > available) && (fitScale > 0.25f)) {
					fitScale *= 0.92f;
					fitHeight = measureTip(title, body, fitWidth, fitScale, pad);
				}
			}
			this.tipFitKey = key;
			this.tipFitTitle = title;
			this.tipFitBody = body;
			this.tipFitWidth = fitWidth;
			this.tipFitScale = fitScale;
			this.tipFitHeight = fitHeight;
		}
		final float width = this.tipFitWidth;
		final float scale = this.tipFitScale;
		final float height = this.tipFitHeight;
		this.tipFont.getData().setScale(savedScale * scale);
		final float perPixel = Math.max(1e-6f, worldH(1));
		final float titleHeight = this.tipFont.getLineHeight() / perPixel;
		this.tipRect[0] = Math.min(this.layout.width - this.layout.side - width - dp(8),
				Math.max(this.layout.side + dp(8), (this.layout.width - width) / 2));
		this.tipRect[1] = bottom;
		this.tipRect[2] = width;
		this.tipRect[3] = height;
		if (this.tipBackground != null) {
			batch.setColor(0.6f, 0.6f, 0.6f, 0.95f);
			batch.draw(this.tipBackground, worldX(this.tipRect[0]), worldY(this.tipRect[1]), worldW(width),
					worldH(height));
		}
		else {
			fill(batch, this.tipRect, 0, 0, 0, 0.85f);
		}
		outline(batch, this.tipRect, GOLD, dp(1));
		this.tipFont.setColor(GOLD);
		this.tipFont.draw(batch, title, worldX(this.tipRect[0] + pad), worldY((this.tipRect[1] + height) - pad));
		this.tipFont.setColor(Color.WHITE);
		this.tipFont.draw(batch, body, worldX(this.tipRect[0] + pad),
				worldY((this.tipRect[1] + height) - pad - titleHeight - (pad / 2)), worldW(width - (2 * pad)),
				Align.left, true);
		this.tipFont.getData().setScale(savedScale);
	}

	/** The height of the tip box for a font scale: the title line, the wrapped body and the paddings. */
	private float measureTip(final String title, final String body, final float width, final float scale,
			final float pad) {
		final float savedScale = this.tipFont.getData().scaleX;
		this.tipFont.getData().setScale(savedScale * scale);
		LineBreaks.setWrapped(this.glyphs, this.tipFont, body, Color.WHITE, worldW(width - (2 * pad)), Align.left);
		final float perPixel = Math.max(1e-6f, worldH(1));
		final float height = (this.glyphs.height / perPixel) + (this.tipFont.getLineHeight() / perPixel) + (3 * pad);
		this.tipFont.getData().setScale(savedScale);
		return height;
	}

	void fill(final SpriteBatch batch, final float[] rect, final float r, final float g, final float b,
			final float a) {
		batch.setColor(r, g, b, a);
		batch.draw(this.white, worldX(rect[0]), worldY(rect[1]), worldW(rect[2]), worldH(rect[3]));
		batch.setColor(Color.WHITE);
	}

	void outline(final SpriteBatch batch, final float[] rect, final Color lineColor, final float thickness) {
		batch.setColor(lineColor);
		final float x = worldX(rect[0]);
		final float y = worldY(rect[1]);
		final float w = worldW(rect[2]);
		final float h = worldH(rect[3]);
		final float tx = worldW(thickness);
		final float ty = worldH(thickness);
		batch.draw(this.white, x, y, w, ty);
		batch.draw(this.white, x, (y + h) - ty, w, ty);
		batch.draw(this.white, x, y, tx, h);
		batch.draw(this.white, (x + w) - tx, y, tx, h);
		batch.setColor(Color.WHITE);
	}

	void text(final SpriteBatch batch, final BitmapFont font, final String value, final float[] rect,
			final Color textColor) {
		if ((value == null) || (font == null)) {
			return;
		}
		this.glyphs.setText(font, value);
		font.setColor(0, 0, 0, 1);
		final float x = worldX(rect[0]) + ((worldW(rect[2]) - this.glyphs.width) / 2);
		final float y = worldY(rect[1]) + ((worldH(rect[3]) + this.glyphs.height) / 2);
		font.draw(batch, value, x + worldW(dp(1)), y - worldH(dp(1)));
		font.setColor(textColor);
		font.draw(batch, value, x, y);
		font.setColor(Color.WHITE);
	}

	BitmapFont smallFont() {
		return this.smallFont;
	}

	BitmapFont barFont() {
		return this.barFont;
	}

	BitmapFont tipFont() {
		return this.tipFont;
	}

	// ---- fingers

	/** What of the console lies under the console pixel, with the index of the slot in {@link #hitIndex}. */
	Part partAt(final float x, final float y) {
		this.hitIndex = -1;
		final float slack = dp(4);
		if (!this.gridMode && (this.attackSlot.shown || (this.ui.activeCommand != null) || inMenu())
				&& ArenaHudLayout.insideCircle(this.layout.attack, x, y, slack)) {
			return Part.ATTACK;
		}
		if (denyShown() && ArenaHudLayout.insideCircle(this.layout.deny, x, y, slack)) {
			return Part.DENY;
		}
		if (lastHitShown() && ArenaHudLayout.insideCircle(this.layout.lastHit, x, y, slack)) {
			return Part.LASTHIT;
		}
		if (heroesShown() && ArenaHudLayout.insideCircle(this.layout.heroes, x, y, slack)) {
			return Part.HEROES;
		}
		if (this.gridMode) {
			for (int i = 0; i < this.layout.grid.length; i++) {
				final CommandCardIcon icon = gridIcon(i);
				if ((icon != null) && icon.isVisible() && (icon.getTexture() != null)
						&& ArenaHudLayout.inside(this.layout.grid[i], x, y)) {
					this.hitIndex = i;
					return Part.GRID;
				}
			}
		}
		if (this.fanOpen && (this.fanCount > 0) && !this.gridMode) {
			layoutFan();
			final int fanCore = plusAt(this.fanSlots, this.fanCircles, this.fanCount, FIRST_FAN_BUTTON, x, y, true);
			if (fanCore >= 0) {
				this.hitIndex = fanCore;
				return Part.FAN;
			}
			for (int i = 0; i < this.fanCount; i++) {
				if (this.fanSlots[i].shown && ArenaHudLayout.insideCircle(this.fanCircles[i], x, y, 0)) {
					this.hitIndex = i;
					return Part.FAN;
				}
			}
			final int fanPlus = plusAt(this.fanSlots, this.fanCircles, this.fanCount, FIRST_FAN_BUTTON, x, y, false);
			if (fanPlus >= 0) {
				this.hitIndex = fanPlus;
				return Part.FAN;
			}
			for (int i = 0; i < this.fanCount; i++) {
				if (this.fanSlots[i].shown && ArenaHudLayout.insideCircle(this.fanCircles[i], x, y, slack)) {
					this.hitIndex = i;
					return Part.FAN;
				}
			}
		}
		final int corePlus = plusAt(this.slots, this.layout.abilities, this.slots.length, 0, x, y, true);
		if (corePlus >= 0) {
			this.hitIndex = corePlus;
			return Part.ABILITY;
		}
		for (int i = 0; i < this.slots.length; i++) {
			if (this.slots[i].shown && ArenaHudLayout.insideCircle(this.layout.abilities[i], x, y, 0)) {
				this.hitIndex = i;
				return Part.ABILITY;
			}
		}
		// The plus stands partly outside its button, where it comes before the slack of the buttons beside it.
		final int plus = plusAt(this.slots, this.layout.abilities, this.slots.length, 0, x, y, false);
		if (plus >= 0) {
			this.hitIndex = plus;
			return Part.ABILITY;
		}
		for (int i = 0; i < this.slots.length; i++) {
			if (this.slots[i].shown && ArenaHudLayout.insideCircle(this.layout.abilities[i], x, y, slack)) {
				this.hitIndex = i;
				return Part.ABILITY;
			}
		}
		if (this.attributeSlot.shown && (ArenaHudLayout.insideCircle(this.layout.attribute, x, y, slack)
				|| (this.learnTap.plusTakes(ATTRIBUTE_BUTTON, this.attributeSlot.learnable, TimeUtils.millis())
						&& ArenaLearnTap.onPlus(this.layout.attribute, x, y)))) {
			return Part.ATTRIBUTE;
		}
		if (!this.gridMode) {
			for (int i = 0; i < this.minionSlots.length; i++) {
				if (this.minionSlots[i].shown && ArenaHudLayout.insideCircle(minionCircle(i), x, y, slack)) {
					this.hitIndex = i;
					return Part.MINION;
				}
			}
		}
		if (this.builtUnit == 0) {
			return Part.NONE;
		}
		for (int i = 0; (i < ArenaHudLayout.INVENTORY_SLOTS) && hasInventory(this.model); i++) {
			if (ArenaHudLayout.inside(this.layout.inventory[i], x, y)) {
				this.hitIndex = i;
				return Part.ITEM;
			}
		}
		final int selectedCount = this.ui.selectedUnits.size();
		if (selectedCount > 1) {
			final int slots = Math.min(selectedCount, ArenaHudLayout.ROW_SLOTS);
			for (int i = 0; i < slots; i++) {
				if (ArenaHudLayout.inside(this.layout.row[i], x, y)) {
					this.hitIndex = i;
					return Part.ROW;
				}
			}
		}
		final int count = buffCount();
		for (int i = 0; i < count; i++) {
			buffAt(i, count);
			if (ArenaHudLayout.inside(this.buffRect, x, y)) {
				this.hitIndex = i;
				return Part.BUFF;
			}
		}
		if (ArenaHudLayout.inside(this.layout.portrait, x, y) || ArenaHudLayout.inside(this.layout.hp, x, y)
				|| ArenaHudLayout.inside(this.layout.mana, x, y) || ArenaHudLayout.inside(this.layout.xp, x, y)) {
			return Part.PORTRAIT;
		}
		return Part.NONE;
	}

	private int hitIndex = -1;
	/** What the places were made from: the screen, the interface's size, the player's own layout, see {@link #layout}. */
	private final float[] laidOutFrom = new float[19];
	private TouchHudLayout laidOutWith;
	private final TouchHudDivider divider = new TouchHudDivider();

	/**
	 * The button whose learn plus lies under the point, -1 for none.
	 *
	 * @param core only the plus's own picture, which lies over a neighbouring button
	 */
	private int plusAt(final Slot[] shown, final float[][] circles, final int count, final int firstButton,
			final float x, final float y, final boolean core) {
		final long now = TimeUtils.millis();
		for (int i = 0; i < count; i++) {
			if (shown[i].shown && this.learnTap.plusTakes(firstButton + i, shown[i].learnable, now)
					&& (core ? ArenaLearnTap.onPlusCore(circles[i], x, y) : ArenaLearnTap.onPlus(circles[i], x, y))) {
				return i;
			}
		}
		return -1;
	}

	private Slot skillSlot(final Part part, final int index) {
		return part == Part.ATTRIBUTE ? this.attributeSlot : part == Part.FAN ? this.fanSlots[index] : this.slots[index];
	}

	private float[] skillCircle(final Part part, final int index) {
		return part == Part.ATTRIBUTE ? this.layout.attribute
				: part == Part.FAN ? this.fanCircles[index] : this.layout.abilities[index];
	}

	private static int skillButton(final Part part, final int index) {
		return part == Part.ATTRIBUTE ? ATTRIBUTE_BUTTON : part == Part.FAN ? FIRST_FAN_BUTTON + index : index;
	}

	private static boolean isSkillPart(final Part part) {
		return (part == Part.ABILITY) || (part == Part.ATTRIBUTE) || (part == Part.FAN);
	}

	/** Whether the console takes the point, in window pixels with y down; the world gets the others. */
	boolean covers(final int screenX, final int screenY) {
		final float x = localX(screenX);
		final float y = localY(screenY);
		return this.window.covers(x, y) || (partAt(x, y) != Part.NONE);
	}

	/**
	 * A finger's event in window pixels with y down.
	 *
	 * @return whether the console takes it (a press on one of its parts, and everything after of that finger)
	 */
	boolean pointer(final PointerEvent.Action action, final int pointer, final float screenX, final float screenY,
			final long time) {
		// A finger elsewhere on the screen and one that only moves are most of what comes here; a move holds the
		// simulation itself where it begins something.
		if ((action == PointerEvent.Action.MOVE) || !takes(action, pointer, localX(screenX), localY(screenY))) {
			return pointed(action, pointer, screenX, screenY, time);
		}
		return held(() -> pointed(action, pointer, screenX, screenY, time));
	}

	private boolean takes(final PointerEvent.Action action, final int pointer, final float x, final float y) {
		if (action != PointerEvent.Action.DOWN) {
			return pointer == this.pointerId;
		}
		return (this.pointerId == -1) && (this.window.isOpen() || (partAt(x, y) != Part.NONE));
	}

	private boolean held(final BooleanSupplier action) {
		final boolean[] result = new boolean[1];
		this.ui.war3MapViewer.whileSimulationHeld(PerfStats.Micro.HOLD_TOUCH, PerfStats.Count.HOLDS_TOUCH,
				() -> result[0] = action.getAsBoolean());
		return result[0];
	}

	private boolean pointed(final PointerEvent.Action action, final int pointer, final float screenX, final float screenY,
			final long time) {
		final float x = localX(screenX);
		final float y = localY(screenY);
		switch (action) {
		case DOWN: {
			if (this.pointerId != -1) {
				return false;
			}
			this.toggled = false;
			this.togglesOnLift = false;
			if (this.window.isOpen() && this.window.down(x, y)) {
				this.pointerId = pointer;
				this.pressed = Part.WINDOW;
				return true;
			}
			final Part part = partAt(x, y);
			if (this.fanOpen && (part != Part.FAN) && !((part == Part.ABILITY) && this.slots[this.hitIndex].more)) {
				this.fanOpen = false;
			}
			if (part == Part.NONE) {
				return false;
			}
			this.pointerId = pointer;
			if (isPressLost(part)) {
				// The console keeps the finger, so that the press does not reach the world behind it either.
				this.wheel.cancel();
				this.pressed = Part.NONE;
				this.pressedIndex = -1;
				this.attackPress = false;
				this.carrying = false;
				this.tipShown = false;
				return true;
			}
			this.pressed = part;
			this.pressedIndex = this.hitIndex;
			// The long-press timer runs on the frame clock; the event time of a finger has the platform's own base.
			this.downMillis = TimeUtils.millis() - TouchInputRouter.inputAgeMillis();
			this.downX = x;
			this.downY = y;
			this.carrying = false;
			this.tipShown = false;
			this.dragged = false;
			if (isSkillPart(part)) {
				final Slot slot = skillSlot(part, this.hitIndex);
				this.learnTap.down(skillButton(part, this.hitIndex), slot.learnable && (slot.skill != null), slot.usable,
						ArenaLearnTap.onPlus(skillCircle(part, this.hitIndex), x, y), this.downMillis);
			}
			armWheel(part, this.hitIndex, x, y);
			this.attackPress = (part == Part.ATTACK) && (this.ui.activeCommand == null) && !inMenu() && !bigIsCommand();
			if (this.attackPress) {
				this.aim = null;
				this.attackButton.setDoubleTapMillis(this.ui.arenaSettings().doubleTapMs());
				if (this.attackButton.down(time) == ArenaAttackButton.Act.STOP) {
					this.ui.arenaHudStop();
				}
				else {
					this.attackHeld = true;
				}
			}
			return true;
		}
		case MOVE:
			if (pointer != this.pointerId) {
				return false;
			}
			if (this.pressed == Part.WINDOW) {
				this.window.drag(x, y);
				return true;
			}
			this.dragged |= Math.hypot(x - this.downX, y - this.downY) > dp(SLOP_DP);
			if (this.toggled) {
				// As on the classic card, the long press was all this finger does.
				return true;
			}
			if (this.wheel.isArmed() && dragWheel(x, y)) {
				return true;
			}
			if (!this.minionAim && this.tipShown && !onPressed(x, y) && startMinionAim()) {
				this.tipShown = false;
				this.wheel.cancel();
			}
			if (this.minionAim) {
				this.aimX = x;
				this.aimY = y;
				if (this.chainOn) {
					chainMove(x, y, screenX, screenY);
					return true;
				}
				showMinionAim(Math.round(screenX), Math.round(screenY - aimLift()));
				return true;
			}
			if (this.attackPress) {
				this.attackButton.move(onAttack(x, y));
				if (this.attackButton.aiming()) {
					this.aimX = x;
					this.aimY = y;
					showAttackAim(Math.round(screenX), Math.round(screenY - aimLift()));
				}
				return true;
			}
			if ((this.pressed == Part.ITEM) && !isPressLost(Part.ITEM) && !this.carrying
					&& (Math.hypot(x - this.downX, y - this.downY) > dp(SLOP_DP))) {
				final CommandCardIcon icon = inventoryIcon(this.pressedIndex, this.ui.inventoryWidth);
				if ((icon != null) && icon.isVisible() && icon.isAutoCastCapable() && (this.ui.draggingItem == null)) {
					// A drag lifts the item, as a right click on the classic slot does.
					this.carrying = held(() -> {
						icon.onClick(com.badlogic.gdx.Input.Buttons.RIGHT);
						return this.ui.draggingItem != null;
					});
				}
			}
			return true;
		case UP:
		case CANCEL: {
			if (pointer != this.pointerId) {
				return false;
			}
			final Part part = this.pressed;
			final int index = this.pressedIndex;
			final boolean wasTip = this.tipShown;
			this.pointerId = -1;
			this.pressed = Part.NONE;
			this.pressedIndex = -1;
			this.tipShown = false;
			final boolean wheelAimed = this.cast.isAiming();
			this.wheel.move(x, y);
			if (wheelAimed) {
				this.learnTap.up(false);
				if (action == PointerEvent.Action.UP) {
					pointWheel(x, y);
					this.cast.release();
				}
				else {
					this.cast.cancel();
				}
				this.wheel.cancel();
				return true;
			}
			this.wheel.cancel();
			if (this.minionAim) {
				final War3ID skill = this.aimSkill;
				final War3ID type = this.aimType;
				final boolean chained = this.chainOn;
				this.minionAim = false;
				if (chained) {
					chainEnd(action == PointerEvent.Action.UP, skill, type, part, index, x, y, screenX, screenY);
					this.aimSkill = null;
					this.aimType = null;
					this.aim = null;
					return true;
				}
				this.aimSkill = null;
				this.aimType = null;
				this.aim = null;
				// Let go back on the button it came from, the drag is called off.
				if ((action == PointerEvent.Action.UP) && !((partAt(x, y) == part) && (this.hitIndex == index))) {
					this.ui.arenaMinionCommand(skill, type, Math.round(screenX), Math.round(screenY - aimLift()));
				}
				return true;
			}
			if ((part == Part.ATTACK) && this.attackPress) {
				this.attackHeld = false;
				this.attackFlashMillis = TimeUtils.millis();
			}
			if (this.attackPress) {
				this.attackPress = false;
				if (action == PointerEvent.Action.CANCEL) {
					this.attackButton.cancel();
					return true;
				}
				switch (this.attackButton.up(time, onAttack(x, y))) {
				case ATTACK:
					this.ui.arenaHudAttack();
					break;
				case AIM:
					this.ui.arenaHudAim(Math.round(screenX), Math.round(screenY - aimLift()));
					break;
				default:
					break;
				}
				this.aim = null;
				return true;
			}
			if (part == Part.WINDOW) {
				if (action == PointerEvent.Action.UP) {
					this.window.up(x, y);
				}
				return true;
			}
			if (action == PointerEvent.Action.CANCEL) {
				if (this.carrying) {
					this.carrying = false;
					this.ui.commands.cancelCarriedItem();
				}
				return true;
			}
			if (this.carrying) {
				this.carrying = false;
				if (this.ui.draggingItem == null) {
					// A selection that changed under the finger took the item out of it.
					return true;
				}
				final Part over = partAt(x, y);
				if (over == Part.ITEM) {
					final CommandCardIcon target = inventoryIcon(this.hitIndex, this.ui.inventoryWidth);
					if (target != null) {
						target.onClick(com.badlogic.gdx.Input.Buttons.RIGHT);
					}
				}
				else if ((over == Part.NONE) && !isSmallButtonPlace(x, y)) {
					this.ui.arenaHudDropCarried(Math.round(screenX), Math.round(screenY));
				}
				// The carry ends with the drag: an item that nothing took stays in its slot.
				this.ui.commands.cancelCarriedItem();
				return true;
			}
			final boolean stillOn = (partAt(x, y) == part) && (this.hitIndex == index);
			if (this.togglesOnLift && stillOn && !this.dragged && !isPressLost(part)) {
				toggleAutoCast(part, index);
			}
			if (wasTip || this.toggled) {
				return true;
			}
			if (stillOn && !isPressLost(part)) {
				tap(part, index);
			}
			return true;
		}
		default:
			return false;
		}
	}

	/**
	 * Whether a press on this part is lost: after a change of selection the console shows the old unit's items and
	 * commands for a moment, and their buttons would act on the new one.
	 */
	private boolean isPressLost(final Part part) {
		switch (part) {
		case ITEM:
		case GRID:
		case ABILITY:
		case ATTRIBUTE:
		case FAN:
			return this.ui.isPanelSetHeld();
		case ATTACK:
			return (this.ui.activeCommand == null) && (inMenu() || bigIsCommand()) && this.ui.isPanelSetHeld();
		default:
			return false;
		}
	}

	/** The aim mark stands this far above the finger, so the finger does not hide it; it aims there, not under it. */
	private float aimLift() {
		return dp(this.layout.tablet ? 56 : 44);
	}

	/** Whether the Deny button stands beside the hero's Attack button: not for other units, nor while a spell is aimed. */
	private boolean denyShown() {
		return besideAttack(ArenaSetting.DENY_BUTTON);
	}

	private boolean lastHitShown() {
		return besideAttack(ArenaSetting.LAST_HIT_BUTTON);
	}

	private boolean heroesShown() {
		return besideAttack(ArenaSetting.HEROES_ONLY_BUTTON);
	}

	private boolean besideAttack(final ArenaSetting button) {
		return this.hasHero && !this.gridMode && this.attackSlot.shown && !bigIsCommand()
				&& (this.ui.activeCommand == null) && this.ui.arenaSettings().on(button);
	}

	/** The small buttons' places, which stay part of the console while a drag has the buttons hidden. */
	private boolean isSmallButtonPlace(final float x, final float y) {
		return isPlace(ArenaSetting.DENY_BUTTON, this.layout.deny, x, y)
				|| isPlace(ArenaSetting.LAST_HIT_BUTTON, this.layout.lastHit, x, y)
				|| isPlace(ArenaSetting.HEROES_ONLY_BUTTON, this.layout.heroes, x, y);
	}

	private boolean isPlace(final ArenaSetting button, final float[] circle, final float x, final float y) {
		return this.hasHero && !this.gridMode && this.ui.arenaSettings().on(button)
				&& ArenaHudLayout.insideCircle(circle, x, y, dp(4));
	}

	private boolean onAttack(final float x, final float y) {
		return ArenaHudLayout.insideCircle(this.layout.attack, x, y, dp(4));
	}

	/** On every frame: a finger held long on a part shows its tip, and lets go of the press. */
	void update(final long now) {
		if ((this.pendingSelect >= 0) && ((now - this.lastMinionTapMillis) > this.ui.arenaSettings().doubleTapMs())) {
			final int index = this.pendingSelect;
			this.pendingSelect = -1;
			this.ui.arenaHudSelectGroup(typeGroupUnits(this.minionTypes[index]));
		}
		updateChainTarget(now);
		updateAim();
		if (this.cast.isAiming()) {
			if (this.cast.isWaiting()) {
				this.cast.update();
			}
			else {
				this.cast.stop();
				this.wheel.cancel();
				this.pressed = Part.NONE;
			}
			return;
		}
		if ((this.pointerId == -1) || this.tipShown || this.toggled || this.carrying || this.minionAim
				|| (this.pressed == Part.WINDOW) || ((this.pressed == Part.ATTACK) && this.attackPress)) {
			return;
		}
		if (holdToggles()) {
			if ((now - this.downMillis) < TouchInputRouter.longPressMs()) {
				return;
			}
			if ((this.pressed == Part.ABILITY) && this.hasHero
					&& (skillGroupOf(this.slots[this.pressedIndex].skill) >= 0)) {
				// A drag that begins with a rest sends the skill's minions, so the finger tells only as it lifts.
				this.togglesOnLift = true;
			}
			else {
				held(() -> toggleAutoCast(this.pressed, this.pressedIndex));
				this.toggled = true;
			}
			this.tipShown = tip(this.pressed, this.pressedIndex);
			return;
		}
		if ((now - this.downMillis) >= this.ui.arenaSettings().buttonHoldMs()) {
			this.tipShown = tip(this.pressed, this.pressedIndex);
		}
	}

	/** Whether the finger resting on its button switches an autocast; one on the learn plus or that slid away does not. */
	private boolean holdToggles() {
		return !this.dragged && (autoCastOrder(this.pressed, this.pressedIndex) != 0) && !isPressLost(this.pressed)
				&& (!isSkillPart(this.pressed) || (this.learnTap.pressed() == ArenaLearnTap.Intent.CAST));
	}

	/** The order that switches the autocast of the button's skill, 0 for a button without one. */
	private int autoCastOrder(final Part part, final int index) {
		if (part == Part.GRID) {
			final CommandCardIcon icon = gridIcon(index);
			return (icon != null) && icon.isVisible() ? icon.getAutoCastOrderId() : 0;
		}
		final Slot slot = commandSlot(part, index);
		return slot == null ? 0 : slot.autoCastOrderId;
	}

	/** The slot of a round button that acts as a button of the card, null for the others. */
	private Slot commandSlot(final Part part, final int index) {
		if (part == Part.ATTACK) {
			return (this.ui.activeCommand == null) && !inMenu() && bigIsCommand() ? this.attackSlot : null;
		}
		return isSkillPart(part) ? skillSlot(part, index) : null;
	}

	/** Does what a right click on the button of the card does. */
	private boolean toggleAutoCast(final Part part, final int index) {
		if (part == Part.GRID) {
			gridIcon(index).onClick(com.badlogic.gdx.Input.Buttons.RIGHT);
		}
		else {
			final Slot slot = commandSlot(part, index);
			this.ui.commands.onClick(slot.abilityHandleId, slot.autoCastOrderId, true);
		}
		return true;
	}

	/** A right click of a mouse, in window pixels with y down: switches the autocast of the skill under it. */
	void rightClick(final int screenX, final int screenY) {
		final float x = localX(screenX);
		final float y = localY(screenY);
		if ((this.pointerId != -1) || this.window.covers(x, y)) {
			return;
		}
		final Part part = partAt(x, y);
		final int index = this.hitIndex;
		if ((autoCastOrder(part, index) != 0) && !isPressLost(part)) {
			toggleAutoCast(part, index);
		}
	}

	private boolean tip(final Part part, final int index) {
		switch (part) {
		case ABILITY:
		case FAN:
		case ATTRIBUTE: {
			final Slot slot = part == Part.ATTRIBUTE ? this.attributeSlot
					: part == Part.FAN ? this.fanSlots[index] : this.slots[index];
			final boolean learn = slot.learnable || (slot.level == 0);
			this.tipTitle = KeyMarks.shown(learn && (slot.learnTip != null) ? slot.learnTip : slot.tip);
			this.tipBody = learn && (slot.learnUberTip != null) ? slot.learnUberTip : slot.uberTip;
			return true;
		}
		case ATTACK:
			this.tipTitle = KeyMarks.shown(this.attackSlot.tip);
			this.tipBody = this.attackSlot.uberTip;
			return this.tipTitle != null;
		case DENY:
			this.tipTitle = this.ui.rootFrame.smashString("SMASH_ARENA_DENY", "Deny");
			this.tipBody = this.ui.rootFrame.smashString("SMASH_ARENA_DENY_TIP",
					"Attacks the closest allied unit near the hero that is under half its life, so the enemy does not get the gold. A tower under half its life too.");
			return denyShown();
		case LASTHIT:
			this.tipTitle = this.ui.rootFrame.smashString("SMASH_ARENA_LASTHIT", "Last hit");
			this.tipBody = this.ui.rootFrame.smashString("SMASH_ARENA_LASTHIT_TIP",
					"Attacks the closest enemy unit near the hero that one hit kills. No heroes, no buildings.");
			return lastHitShown();
		case HEROES:
			this.tipTitle = this.ui.rootFrame.smashString("SMASH_ARENA_HEROES", "Heroes only");
			this.tipBody = this.ui.rootFrame.smashString("SMASH_ARENA_HEROES_TIP",
					"While on, the Attack button and aimed spells pick only heroes.");
			return heroesShown();
		case MINION:
			this.tipTitle = this.minionSlots[index].tip;
			this.tipBody = null;
			return this.minionSlots[index].shown;
		case GRID: {
			final CommandCardIcon icon = gridIcon(index);
			if ((icon == null) || !icon.isVisible()) {
				return false;
			}
			this.tipTitle = icon.getToolTip();
			this.tipBody = icon.getUberTip();
			return true;
		}
		case ITEM: {
			final CommandCardIcon icon = inventoryIcon(index, this.ui.inventoryWidth);
			if ((icon == null) || !icon.isVisible()) {
				return false;
			}
			this.tipTitle = icon.getToolTip();
			this.tipBody = icon.getUberTip();
			return true;
		}
		case BUFF: {
			int seen = 0;
			for (final BuffBarIcon icon : this.ui.buffBarIcons) {
				if ((icon == null) || !icon.isVisible() || (icon.getTexture() == null)) {
					continue;
				}
				if (seen++ == index) {
					this.tipTitle = icon.getToolTip();
					this.tipBody = icon.getUberTip();
					return true;
				}
			}
			return false;
		}
		default:
			return false;
		}
	}

	private void tap(final Part part, final int index) {
		switch (part) {
		case DENY:
			if (denyShown()) {
				this.ui.arenaHudDeny();
			}
			break;
		case LASTHIT:
			if (lastHitShown()) {
				this.ui.arenaHudLastHit();
			}
			break;
		case HEROES:
			if (heroesShown()) {
				this.ui.arenaExtras.toggleHeroes();
			}
			break;
		case ATTACK:
			if (this.ui.activeCommand != null) {
				// Aiming a spell, the big button is Cancel.
				this.ui.commands.openMenu(this.ui.commands.getSubMenuOrderId());
			}
			else if (inMenu()) {
				// Inside a spell book the big button is the card's way back.
				menuBack();
			}
			else if (bigIsCommand()) {
				cast(this.attackSlot);
			}
			break;
		case GRID: {
			final CommandCardIcon icon = gridIcon(index);
			if ((icon != null) && icon.isVisible()) {
				icon.onClick(com.badlogic.gdx.Input.Buttons.LEFT);
			}
			break;
		}
		case ROW: {
			final List<RenderUnit> selected = this.ui.selectedUnits;
			final int count = selected.size();
			if (index < rowUnits(count)) {
				this.ui.arenaHudSelectOnly(selected.get((this.rowOffset + index) % count).getSimulationUnit());
			}
			else if (count > rowUnits(count)) {
				// The "+N" square brings the next units into the row.
				this.rowOffset = (this.rowOffset + rowUnits(count)) % count;
			}
			break;
		}
		case FAN: {
			if (press(part, index) == ArenaLearnTap.Intent.CAST) {
				this.fanOpen = false;
			}
			break;
		}
		case ABILITY:
			if (this.slots[index].more) {
				this.fanOpen = !this.fanOpen;
				break;
			}
			if (isPassiveMinionButton(index)) {
				doubleTapped(Part.ABILITY, index);
				break;
			}
			press(part, index);
			break;
		case ATTRIBUTE:
			press(part, index);
			break;
		case MINION:
			if (doubleTapped(Part.MINION, index)) {
				this.pendingSelect = -1;
			}
			else {
				// The group is selected once no second tap came, so that a double tap only sends them back.
				this.pendingSelect = index;
			}
			break;
		case ITEM: {
			final CommandCardIcon icon = inventoryIcon(index, this.ui.inventoryWidth);
			if ((icon != null) && icon.isVisible()) {
				icon.onClick(com.badlogic.gdx.Input.Buttons.LEFT);
			}
			break;
		}
		case PORTRAIT:
			this.ui.arenaHudPortraitTapped();
			break;
		default:
			break;
		}
	}

	/**
	 * A tap on a round button: one that glows learns its skill (the order the learn menu's button gives), another acts
	 * as its card button does, which for a spell that needs a target starts aiming it. A skill already learned still
	 * casts while it glows; only its plus, at the top right, learns the next level. Which of the two it is was settled
	 * when the finger came down.
	 */
	private ArenaLearnTap.Intent press(final Part part, final int index) {
		final Slot slot = skillSlot(part, index);
		final ArenaLearnTap.Intent intent = this.learnTap.up(slot.learnable && (slot.skill != null));
		if (intent == ArenaLearnTap.Intent.CAST) {
			cast(slot);
		}
		else if ((intent == ArenaLearnTap.Intent.LEARN) && (this.heroAbility != 0)) {
			for (int i = 0; i < this.slots.length; i++) {
				this.learnTap.noteLearnable(i, this.slots[i].shown && this.slots[i].learnable);
			}
			this.learnTap.noteLearnable(ATTRIBUTE_BUTTON, this.attributeSlot.shown && this.attributeSlot.learnable);
			for (int i = 0; i < this.fanSlots.length; i++) {
				this.learnTap.noteLearnable(FIRST_FAN_BUTTON + i, this.fanSlots[i].shown && this.fanSlots[i].learnable);
			}
			this.learnTap.learned(skillButton(part, index), TimeUtils.millis());
			this.ui.commands.onClick(this.heroAbility, slot.skill.getValue(), false);
		}
		return intent;
	}

	/** Acts as the button's card button does. */
	private void cast(final Slot slot) {
		if (slot.usable && slot.menu) {
			this.ui.commands.openMenu(slot.orderId);
			return;
		}
		if (!slot.usable || (slot.orderId == 0)) {
			return;
		}
		this.ui.commands.onClick(slot.abilityHandleId, slot.orderId, false);
	}

	/** A skill button of a skill that has living minions and nothing a tap could cast: its tap is free for the minions. */
	private boolean isPassiveMinionButton(final int index) {
		return this.hasHero && (index >= 0) && (index < this.slots.length) && !this.slots[index].usable
				&& !this.slots[index].learnable && (skillGroupOf(this.slots[index].skill) >= 0);
	}

	/**
	 * Notes a tap on a minion button; the second one soon after the first on the same button sends its minions back
	 * to the hero.
	 *
	 * @return whether it was that second tap
	 */
	private boolean doubleTapped(final Part part, final int index) {
		final long now = TimeUtils.millis();
		final int key = (part.ordinal() * 64) + index;
		if ((key == this.lastMinionTap) && ((now - this.lastMinionTapMillis) <= this.ui.arenaSettings().doubleTapMs())) {
			this.lastMinionTap = -1;
			this.ui.arenaMinionsRecall(part == Part.ABILITY ? this.slots[index].skill : null,
					part == Part.ABILITY ? null : this.minionTypes[index]);
			return true;
		}
		this.lastMinionTap = key;
		this.lastMinionTapMillis = now;
		return false;
	}

	/** Whether the tip of the held button stands: a finger that holds still has it, one that drags does not. */
	boolean tipDrawn() {
		return this.tipShown && !this.dragged;
	}

	/** Whether a finger rests on the console. */
	boolean holdsFinger() {
		return this.pointerId != -1;
	}

	/** Lets go of a finger held on the console, as when the scheme is left. */
	void cancelPointer() {
		this.pointerId = -1;
		this.pressed = Part.NONE;
		this.pressedIndex = -1;
		this.tipShown = false;
		this.toggled = false;
		this.togglesOnLift = false;
		this.attackHeld = false;
		this.carrying = false;
		this.attackPress = false;
		this.attackButton.cancel();
		this.learnTap.reset();
		this.cast.cancel();
		this.wheel.cancel();
		this.aim = null;
		this.minionAim = false;
		this.aimSkill = null;
		this.aimType = null;
		this.chain.cancel();
		this.chainOn = false;
	}

	/** Whether the finger is still on the button it pressed. */
	private boolean onPressed(final float x, final float y) {
		final int index = this.pressedIndex;
		switch (this.pressed) {
		case ABILITY:
			return (index >= 0) && ArenaHudLayout.insideCircle(this.layout.abilities[index], x, y, dp(4));
		case FAN:
			return (index >= 0) && ArenaHudLayout.insideCircle(this.fanCircles[index], x, y, dp(4));
		case MINION:
			return (index >= 0) && ArenaHudLayout.insideCircle(minionCircle(index), x, y, dp(4));
		default:
			return true;
		}
	}

	/** A finger that came down on a skill or an item with a target gets the wheel round its button. */
	private void armWheel(final Part part, final int index, final float x, final float y) {
		this.wheel.cancel();
		if (!this.ui.arenaSettings().on(ArenaSetting.CAST_WHEEL) || (index < 0)) {
			return;
		}
		final float[] circle;
		if ((part == Part.ABILITY) || (part == Part.FAN)) {
			final Slot slot = skillSlot(part, index);
			if (!slot.usable || slot.menu || slot.more || (this.learnTap.pressed() != ArenaLearnTap.Intent.CAST)
					|| !this.cast.aims(slot.abilityHandleId, slot.orderId, false)) {
				return;
			}
			circle = skillCircle(part, index);
		}
		else if (part == Part.ITEM) {
			final CommandCardIcon icon = inventoryIcon(index, this.ui.inventoryWidth);
			if ((icon == null) || !icon.isVisible() || (this.ui.draggingItem != null)
					|| !this.cast.aims(icon.getAbilityHandleId(), icon.getOrderId(), true)) {
				return;
			}
			final float[] box = this.layout.inventory[index];
			this.itemCircle[0] = box[0] + (box[2] / 2);
			this.itemCircle[1] = box[1] + (box[3] / 2);
			this.itemCircle[2] = Math.min(box[2], box[3]) / 2;
			circle = this.itemCircle;
		}
		else {
			return;
		}
		final float margin = dp(4);
		final Viewport viewport = this.ui.uiViewport;
		this.wheel.screen(this.layout.side + margin, margin, viewport.getScreenWidth() - this.layout.side - margin,
				viewport.getScreenHeight() - margin);
		this.wheel.down(circle[0], circle[1], dp(this.layout.tablet ? WHEEL_TABLET_DP : WHEEL_DP), dp(SLOP_DP), x, y);
		this.wheel.cancelZone(ArenaExtras.cancelZone(this.ui.arenaSettings(), circle[2]));
	}

	private final float[] itemCircle = new float[3];

	/**
	 * The finger on a button with the wheel moved. Once it leaves the tap behind it presses the button as the tap
	 * would, and from then on it aims. A finger that rested long enough for the tip keeps what a drag from there did
	 * before: it aims the skill's minions, or lifts the item.
	 *
	 * @return whether the finger aims
	 */
	private boolean dragWheel(final float x, final float y) {
		if (this.cast.isAiming()) {
			this.wheel.move(x, y);
			pointWheel(x, y);
			return true;
		}
		if (this.tipShown && ((this.pressed == Part.ITEM)
				|| ((this.pressed == Part.ABILITY) && (skillGroupOf(this.slots[this.pressedIndex].skill) >= 0)))) {
			return false;
		}
		this.wheel.move(x, y);
		if (!this.wheel.isDragging()) {
			return this.pressed == Part.ITEM;
		}
		return held(() -> beginWheel(x, y));
	}

	private boolean beginWheel(final float x, final float y) {
		this.tipShown = false;
		if (isPressLost(this.pressed)) {
			this.wheel.cancel();
			this.pressed = Part.NONE;
			return true;
		}
		final int order;
		if (this.pressed == Part.ITEM) {
			final CommandCardIcon icon = inventoryIcon(this.pressedIndex, this.ui.inventoryWidth);
			if (!icon.isUsable()) {
				// The unit lost its item, or the console its unit, since the finger went down.
				this.wheel.cancel();
				this.pressed = Part.NONE;
				return true;
			}
			order = icon.getOrderId();
			if (!waitsFor(order)) {
				icon.onClick(com.badlogic.gdx.Input.Buttons.LEFT);
			}
		}
		else {
			final Slot slot = skillSlot(this.pressed, this.pressedIndex);
			order = slot.orderId;
			if (!waitsFor(order)) {
				cast(slot);
			}
		}
		if (!waitsFor(order) || !this.cast.begin()) {
			this.wheel.cancel();
			this.pressed = Part.NONE;
			return true;
		}
		this.fanOpen = false;
		pointWheel(x, y);
		return true;
	}

	/** Whether a command with this order is waiting for its target; pressing its button again would cast it on the hero. */
	private boolean waitsFor(final int orderId) {
		return (this.ui.activeCommand != null) && (this.ui.activeCommandOrderId == orderId)
				&& (this.ui.draggingItem == null);
	}

	private void pointWheel(final float x, final float y) {
		this.cast.point(this.wheel.pushX(), this.wheel.pushY(), dp(48),
				ArenaHudLayout.insideCircle(this.layout.attack, x, y, 0) || this.wheel.isBack());
	}

	/** The way from the hero to where the aimed skill would be cast, false when there is none. */
	boolean aimWay(final float[] way) {
		if (!this.cast.leadsSomewhere()) {
			return false;
		}
		way[0] = this.cast.groundX() - this.cast.heroX();
		way[1] = this.cast.groundY() - this.cast.heroY();
		return true;
	}

	/** Whether a finger aims a skill with the wheel: the marks on the ground are then the wheel's. */
	boolean aimsCast() {
		return this.cast.isAiming();
	}

	/**
	 * The wheel with its knob, in the pictures of the stick, and over the world what the skill would do there: the path
	 * of one that runs in a line, and the target cursor on the unit or the place it would be cast at.
	 */
	private void renderWheel(final SpriteBatch batch) {
		final boolean aiming = this.cast.isAiming();
		final boolean off = aiming && this.cast.isCalledOff();
		if (aiming && !off) {
			renderCastPath(batch);
			renderCastTarget(batch);
		}
		final ArenaSkin skin = this.ui.arenaSkin();
		final float radius = this.wheel.radius();
		final float cx = this.wheel.centerX();
		final float cy = this.wheel.centerY();
		final float shade = off ? 0.45f : 1f;
		batch.setColor(this.color.set(shade, shade, shade, 0.75f));
		if (skin.ring != null) {
			batch.draw(skin.ring, worldX(cx - radius), worldY(cy - radius), worldW(2 * radius), worldH(2 * radius));
		}
		final float knob = radius * 0.4f;
		final float kx = cx + (this.wheel.pushX() * radius * 0.7f);
		final float ky = cy + (this.wheel.pushY() * radius * 0.7f);
		batch.setColor(this.color.set(shade, shade, shade, 0.9f));
		if (aiming && (skin.knob != null)) {
			batch.draw(skin.knob, worldX(kx - knob), worldY(ky - knob), worldW(2 * knob), worldH(2 * knob));
		}
		batch.setColor(Color.WHITE);
		if (this.wheel.isBack() && (this.cancelIcon != null)) {
			// The finger is back on the button: the game's Cancel picture over it says what letting go does.
			final float wx = worldX(cx);
			final float wy = worldY(cy);
			final float rx = worldW(radius * 0.4f);
			final float ry = worldH(radius * 0.4f);
			ThumbRingView.fillFan(this.fan, wx, wy, ry, Color.WHITE.toFloatBits(), ICON_USED);
			stretchFan(wx, wy, rx / ry);
			batch.draw(this.cancelIcon, this.fan, 0, this.fan.length);
		}
	}

	private void renderCastTarget(final SpriteBatch batch) {
		final RenderWidget unit = this.cast.target();
		if ((this.cursor == null) || ((unit == null) && (this.cast.hasArea() || (this.cast.lineWidth() > 0)))) {
			return;
		}
		final float x = unit != null ? unit.getX() : this.cast.groundX();
		final float y = unit != null ? unit.getY() : this.cast.groundY();
		final float z = this.ui.war3MapViewer.terrain.getGroundHeight(x, y);
		final float cx = project(x, y, unit != null ? z + (unit.getSelectionScale() / 3) : z, 0);
		final float cy = this.point.y;
		final float half = dp(this.layout.tablet ? 30 : 24);
		batch.setColor(Color.WHITE);
		batch.draw(this.cursor, cx - worldW(half), cy - worldH(half), worldW(2 * half), worldH(2 * half),
				CURSOR_COLUMN / (float) CURSOR_COLUMNS, (CURSOR_ROW + 1) / (float) CURSOR_ROWS,
				(CURSOR_COLUMN + 1) / (float) CURSOR_COLUMNS, CURSOR_ROW / (float) CURSOR_ROWS);
	}

	/** The ground a skill that runs in a line covers, from the hero to its range, cut in lengths that follow the view. */
	private void renderCastPath(final SpriteBatch batch) {
		final float width = this.cast.lineWidth();
		if (!(width > 0)) {
			return;
		}
		if (!this.linePictureAsked) {
			this.linePictureAsked = true;
			final String field = "MlineRangeIndicator";
			final String path = this.ui.rootFrame.trySkinField(field);
			this.linePicture = (path == null) || field.equals(path) ? null : texture(path);
		}
		final float hx = this.cast.heroX();
		final float hy = this.cast.heroY();
		final float dx = this.cast.groundX() - hx;
		final float dy = this.cast.groundY() - hy;
		final float length = (float) Math.sqrt((dx * dx) + (dy * dy));
		if ((this.linePicture == null) || (length < 1f)) {
			return;
		}
		final float ux = dx / length;
		final float uy = dy / length;
		final float half = width / 2;
		final float bits = Color.WHITE.toFloatBits();
		final float range = this.cast.range();
		for (int i = 0; i < PATH_PARTS; i++) {
			final float near = i / (float) PATH_PARTS;
			final float far = (i + 1) / (float) PATH_PARTS;
			pathVertex(i * 20, hx, hy, ux, uy, near * range, -half, bits, 0, 1 - near);
			pathVertex((i * 20) + 5, hx, hy, ux, uy, near * range, half, bits, 1, 1 - near);
			pathVertex((i * 20) + 10, hx, hy, ux, uy, far * range, half, bits, 1, 1 - far);
			pathVertex((i * 20) + 15, hx, hy, ux, uy, far * range, -half, bits, 0, 1 - far);
		}
		batch.draw(this.linePicture, this.pathQuads, 0, this.pathQuads.length);
	}

	private void pathVertex(final int at, final float hx, final float hy, final float ux, final float uy,
			final float along, final float across, final float bits, final float u, final float v) {
		final float x = hx + (ux * along) + (uy * across);
		final float y = (hy + (uy * along)) - (ux * across);
		project(x, y, this.ui.war3MapViewer.terrain.getGroundHeight(x, y), 0);
		putRingVertex(this.pathQuads, at, this.point.x, this.point.y, bits, u, v);
	}

	private static final int PATH_PARTS = 12;
	private final float[] pathQuads = new float[PATH_PARTS * 20];
	private Texture linePicture;
	private boolean linePictureAsked;

	/**
	 * A finger held long on a skill that made living minions, or on a minion's button, then dragged off it: from now
	 * on it aims an order for those minions, which letting go gives.
	 */
	private boolean startMinionAim() {
		final int index = this.pressedIndex;
		if ((this.pressed == Part.ABILITY) && (index >= 0) && this.hasHero
				&& (skillGroupOf(this.slots[index].skill) >= 0)) {
			this.aimSkill = this.slots[index].skill;
			this.aimType = null;
		}
		else if ((this.pressed == Part.MINION) && (index >= 0) && (this.minionTypes[index] != null)) {
			this.aimSkill = null;
			this.aimType = this.minionTypes[index];
		}
		else {
			return false;
		}
		this.minionAim = true;
		startChain();
		return true;
	}

	/** The handles of the living units of the minions of a type, in the frame being drawn. */
	private int[] typeGroupUnits(final War3ID type) {
		final ArenaHudModel frame = this.model;
		final int group = frame == null ? -1 : frame.typeGroupOf(type);
		if ((group < 0) || (frame.typeGroupCountOf[group] <= 0)) {
			return new int[0];
		}
		return java.util.Arrays.copyOf(frame.typeGroupUnits[group],
				Math.min(frame.typeGroupCountOf[group], ArenaHudModel.MAX_GROUP_UNITS));
	}

	/** Whether the button of the part and index is the one the finger of the gesture came from. */
	private boolean isChainSource(final Part part, final int index) {
		return this.minionAim && (this.pressed == part) && (this.pressedIndex == index);
	}

	/**
	 * The gesture begins: of the hero's skills, the ones some minion of the button has an ability for are offered, and
	 * the ones none of them can cast now are greyed. With none to offer the drag is only the plain order.
	 */
	private void startChain() {
		this.chainOn = false;
		this.chainTargets = false;
		this.chainMoved = false;
		this.chainUnitFound = false;
		this.chainTaken = 0;
		this.chainOver = ArenaChainGesture.Over.SOURCE;
		this.chainOverSkill = -1;
		if (!this.hasHero) {
			this.chain.cancel();
			return;
		}
		this.chain.begin(this.slots.length);
		final int units = refreshChainSkills(true);
		if (units < 0) {
			this.chain.cancel();
			return;
		}
		this.chainOn = this.chain.anyOffered();
		final StringBuilder offered = new StringBuilder();
		for (int i = 0; i < this.slots.length; i++) {
			if (this.chain.offered(i)) {
				offered.append(' ').append(this.slots[i].skill).append(this.chain.ready(i) ? "" : "(busy)")
						.append(this.chain.instant(i) ? "(instant)" : "");
			}
		}
		TouchInputRouter.debug("arena chain: begin, " + units + " units, offered" + offered);
		if (!this.chainOn) {
			this.chain.cancel();
		}
		this.chainRefreshMillis = TimeUtils.millis();
	}

	/** The minions the drag orders, looked up again in the simulation, since the groups are rebuilt as the minions think. */
	private ArenaMinions.Group aimedGroup(final War3ID skill, final War3ID type) {
		final ArenaMinions minions = this.ui.arenaMinions();
		return skill != null ? minions.groupOf(skill) : minions.extraGroupOf(type);
	}

	/**
	 * Reads what the minions of the aimed button have of each skill of the hero, with the simulation held.
	 *
	 * @param wait false while drawing: a step that runs is not waited for and the last reading stays
	 * @return how many minions the button has, -1 when it has none
	 */
	private int refreshChainSkills(final boolean wait) {
		final War3ID skill = this.aimSkill;
		final War3ID type = this.aimType;
		final int[] units = { -1 };
		final Runnable read = () -> {
			final ArenaMinions.Group group = aimedGroup(skill, type);
			if (group == null) {
				return;
			}
			units[0] = group.units.size();
			final ArenaMinions minions = this.ui.arenaMinions();
			for (int i = 0; i < this.slots.length; i++) {
				final Slot slot = this.slots[i];
				this.chainArea[i] = Float.NaN;
				if (!slot.shown || (slot.skill == null) || (slot.level <= 0) || isChainSource(Part.ABILITY, i)) {
					this.chain.set(i, false, false, false);
					continue;
				}
				minions.chainSkill(group, slot.skill, this.chainStatus);
				this.chain.set(i, this.chainStatus.state != ArenaMinions.CHAIN_NONE,
						this.chainStatus.state == ArenaMinions.CHAIN_READY, this.chainStatus.instant);
				this.chainArea[i] = this.chainStatus.area;
			}
		};
		if (wait) {
			this.ui.war3MapViewer.whileSimulationHeld(read);
		}
		else {
			this.ui.war3MapViewer.tryWhileSimulationHeld(read);
		}
		return units[0];
	}

	/** Cooldowns and mana of the minions change while the finger is on its way. */
	private void refreshChain(final long now) {
		if ((now - this.chainRefreshMillis) < 200) {
			return;
		}
		this.chainRefreshMillis = now;
		refreshChainSkills(false);
	}

	/** What lies under the finger, for the gesture; the skill button is told through {@link #chainOverSkill}. */
	private ArenaChainGesture.Over chainOverAt(final float x, final float y, final Part source,
			final int sourceIndex) {
		this.chainOverSkill = -1;
		final Part part = partAt(x, y);
		if ((part == source) && (this.hitIndex == sourceIndex)) {
			return ArenaChainGesture.Over.SOURCE;
		}
		if ((part == Part.ABILITY) && this.chain.offered(this.hitIndex)) {
			this.chainOverSkill = this.hitIndex;
			return ArenaChainGesture.Over.SKILL;
		}
		return part == Part.NONE ? ArenaChainGesture.Over.WORLD : ArenaChainGesture.Over.HUD;
	}

	private War3ID chainSkillId(final int index) {
		return (index >= 0) && (index < this.slots.length) ? this.slots[index].skill : null;
	}

	private void chainMove(final float x, final float y, final float screenX, final float screenY) {
		final ArenaChainGesture.Over over = chainOverAt(x, y, this.pressed, this.pressedIndex);
		this.chainOver = over;
		final ArenaChainGesture.Stage before = this.chain.stage();
		this.chain.move(over, this.chainOverSkill, TimeUtils.millis());
		final boolean targets = (over == ArenaChainGesture.Over.WORLD)
				&& (this.chain.stage() == ArenaChainGesture.Stage.TARGET);
		if (!targets || (before != ArenaChainGesture.Stage.TARGET) || !this.chainTargets) {
			this.chainUnitFound = false;
			this.chainTaken = 0;
			this.aim = null;
			this.chainGate.reset();
		}
		this.chainTargets = targets;
		this.chainMoved = false;
		if (over != ArenaChainGesture.Over.WORLD) {
			return;
		}
		if (!targets) {
			// No skill chosen yet: the drag aims the plain order, as it does without the chain.
			showMinionAim(Math.round(screenX), Math.round(screenY - aimLift()));
			return;
		}
		this.chainPx = Math.round(screenX);
		this.chainPy = Math.round(screenY - aimLift());
		this.chainMoved = true;
	}

	private void showMinionAim(final int x, final int y) {
		this.aimPx = x;
		this.aimPy = y;
		this.aim = this.ui.arenaMinionAimShown(x, y, this.aim);
	}

	private void showAttackAim(final int x, final int y) {
		this.aimPx = x;
		this.aimPy = y;
		this.aim = this.ui.arenaHudAimShown(x, y, this.aim);
	}

	/** Every frame: a finger that rests on what no frame told of yet gets its mark with the frame that does. */
	private void updateAim() {
		final boolean attackAim = this.attackPress && this.attackButton.aiming();
		if (!this.minionAim && !attackAim) {
			if (this.aimed) {
				this.aimed = false;
				this.ui.arenaAimEnded();
			}
			return;
		}
		this.aimed = true;
		if (!this.ui.isArenaAimAwaited()) {
			return;
		}
		if (this.minionAim) {
			if (!this.chainOn || (!this.chainTargets && (this.chainOver == ArenaChainGesture.Over.WORLD))) {
				showMinionAim(this.aimPx, this.aimPy);
			}
		}
		else {
			showAttackAim(this.aimPx, this.aimPy);
		}
	}

	/** A finger aimed the Attack button or a minion button at the world since the frames were last told of its end. */
	private boolean aimed;
	private int aimPx;
	private int aimPy;
	private int chainPx;
	private int chainPy;
	/** The finger was over the world with a skill chosen at its last move. */
	private boolean chainTargets;
	/** The finger moved over the world since the target of the chosen skill was last looked for. */
	private boolean chainMoved;
	private final StepGate chainGate = new StepGate();

	/** Every frame: what the chosen skill of the minions would hit where the finger is. */
	private void updateChainTarget(final long now) {
		if (!this.chainMoved || !this.minionAim || !this.chainOn) {
			return;
		}
		final int tick = this.ui.war3MapViewer.getPresentedTick();
		if (this.chainGate.isDue(tick, now) && this.ui.war3MapViewer.tryWhileSimulationHeld(this::findChainTarget)) {
			this.chainGate.passed(tick, now);
			this.chainMoved = false;
		}
	}

	/** With the simulation held. */
	private void findChainTarget() {
		final War3ID skill = this.aimSkill;
		final War3ID type = this.aimType;
		final War3ID chosen = chainSkillId(this.chain.chosen());
		final ArenaMinions.Group group = aimedGroup(skill, type);
		final CWidget unit = this.ui.arenaChainPick(this.chainPx, this.chainPy, this.chainGround,
				this.ui.arenaMinions().chainFilter(group, chosen));
		this.chainTaken = this.ui.arenaMinions().chainCast(group, chosen, unit, this.chainGround[0],
				this.chainGround[1], false, this.chainKind);
		this.chainUnitFound = (unit != null) && (this.chainKind[0] == ArenaMinions.CHAIN_UNIT_TARGET);
		if (this.chainUnitFound) {
			this.chainUnitX = unit.getX();
			this.chainUnitY = unit.getY();
			this.chainUnitAllied = (unit instanceof CUnit) && this.ui.arenaAllied((CUnit) unit);
		}
		if (this.chainTaken <= 0) {
			this.aim = null;
		}
		else if (this.chainUnitFound) {
			this.aim = this.chainUnitAllied ? ArenaAttackButton.Aim.DENY : ArenaAttackButton.Aim.ENEMY;
		}
		else {
			this.aim = ArenaAttackButton.Aim.GROUND;
		}
	}

	/** The finger lets go: what the path says is done. */
	private void chainEnd(final boolean up, final War3ID aimedSkill, final War3ID aimedType, final Part source,
			final int sourceIndex, final float x, final float y, final float screenX, final float screenY) {
		if (!up) {
			this.chain.cancel();
			this.chainOn = false;
			return;
		}
		final ArenaChainGesture.Over over = chainOverAt(x, y, source, sourceIndex);
		final ArenaChainGesture.End end = this.chain.end(over, this.chainOverSkill);
		this.chainOn = false;
		final War3ID chosen = chainSkillId(this.chain.endSkill());
		final int px = Math.round(screenX);
		final int py = Math.round(screenY - aimLift());
		switch (end) {
		case INSTANT:
			this.ui.war3MapViewer.whileSimulationHeld(() -> TouchInputRouter.debug("arena chain: instant " + chosen + " by "
					+ this.ui.arenaMinions().chainCastInstant(aimedGroup(aimedSkill, aimedType), chosen)));
			break;
		case TARGETED:
			this.ui.war3MapViewer.whileSimulationHeld(() -> {
				final ArenaMinions.Group group = aimedGroup(aimedSkill, aimedType);
				final CWidget unit = this.ui.arenaChainPick(px, py, this.chainGround,
						this.ui.arenaMinions().chainFilter(group, chosen));
				final int taken = this.ui.arenaMinions().chainCast(group, chosen, unit, this.chainGround[0],
						this.chainGround[1], true, this.chainKind);
				TouchInputRouter.debug("arena chain: " + chosen + " at "
						+ (unit == null ? "ground" : "widget " + unit.getHandleId()) + " by " + taken);
			});
			break;
		case PLAIN:
			this.ui.arenaMinionCommand(aimedSkill, aimedType, px, py);
			break;
		default:
			break;
		}
		this.chainUnitFound = false;
	}

	/**
	 * The path of the gesture over the console, in the console's own gold: a line from the button the finger came from
	 * through the skill it chose to where the finger is, and, once a skill is chosen, its mark at the target with the
	 * ground the skill works on.
	 */
	private void renderChain(final SpriteBatch batch) {
		final float[] source = chainSourceCircle();
		if ((source == null) || (this.white == null)) {
			return;
		}
		final boolean cancel = this.chain.onSource();
		final boolean world = this.chainOver == ArenaChainGesture.Over.WORLD;
		final int skill = this.chain.chosen() >= 0 ? this.chain.chosen() : this.chain.candidate();
		final Color tone = cancel ? this.color.set(0.7f, 0.7f, 0.7f, 1f) : this.color.set(GOLD);
		final float r = tone.r;
		final float g = tone.g;
		final float b = tone.b;
		final float endX = this.aimX;
		final float endY = world ? this.aimY + aimLift() : this.aimY;
		float px = source[0];
		float py = source[1];
		traceDot(batch, px, py, dp(5), r, g, b);
		if (skill >= 0) {
			final float[] c = this.layout.abilities[skill];
			traceLine(batch, px, py, c[0], c[1], r, g, b);
			traceDot(batch, c[0], c[1], dp(5), r, g, b);
			px = c[0];
			py = c[1];
		}
		traceLine(batch, px, py, endX, endY, r, g, b);
		if (this.chain.stage() == ArenaChainGesture.Stage.TARGET) {
			renderChainTarget(batch);
		}
		if (world) {
			renderAim(batch);
		}
		else {
			traceDot(batch, endX, endY, dp(7), r, g, b);
		}
		batch.setColor(Color.WHITE);
	}

	/** The ground the chosen skill works on at the target, and its icon by the mark. */
	private void renderChainTarget(final SpriteBatch batch) {
		final int skill = this.chain.chosen();
		if ((skill < 0) || (this.chainOver != ArenaChainGesture.Over.WORLD)) {
			return;
		}
		final float area = this.chainArea[skill];
		if ((this.chainTaken > 0) && !Float.isNaN(area) && (area > 0)) {
			final float wx = this.chainUnitFound ? this.chainUnitX : this.chainGround[0];
			final float wy = this.chainUnitFound ? this.chainUnitY : this.chainGround[1];
			groundCircle(batch, wx, wy, area, this.aim == ArenaAttackButton.Aim.ENEMY ? 0 : 1);
		}
		final Texture icon = this.slots[skill].texture;
		if (icon != null) {
			final float size = dp(this.layout.tablet ? 30 : 24);
			final float cx = this.aimX + dp(this.layout.tablet ? 34 : 28);
			final float cy = this.aimY + aimLift() + dp(this.layout.tablet ? 34 : 28);
			batch.setColor(this.chainTaken > 0 ? Color.WHITE : this.color.set(0.4f, 0.4f, 0.4f, 1f));
			batch.draw(icon, worldX(cx - (size / 2)), worldY(cy - (size / 2)), worldW(size), worldH(size));
		}
	}

	/** The circle of the skill's area on the ground, as the camera sees it: a soft wide line under a sharp thin one. */
	private void groundCircle(final SpriteBatch batch, final float wx, final float wy, final float radius,
			final int tone) {
		final float z = this.ui.war3MapViewer.terrain.getGroundHeight(wx, wy);
		final float cx = project(wx, wy, z, 0);
		final float cy = this.point.y;
		final float ex = project(wx + radius, wy, z, 0);
		final float ey = this.point.y;
		project(wx, wy + radius, z, 0);
		final float nx = this.point.x;
		final float ny = this.point.y;
		final Color base = tone == 0 ? this.color.set(1f, 0.25f, 0.15f, 1f) : this.color.set(GOLD);
		final float soft = base.mul(1, 1, 1, 0.3f).toFloatBits();
		ellipseLine(cx, cy, ex - cx, ey - cy, nx - cx, ny - cy, worldH(dp(6)), soft);
		batch.draw(this.white, this.radiusQuads, 0, this.radiusQuads.length);
		final float sharp = base.mul(1, 1, 1, 1f / 0.3f).toFloatBits();
		ellipseLine(cx, cy, ex - cx, ey - cy, nx - cx, ny - cy, worldH(dp(2)), sharp);
		batch.draw(this.white, this.radiusQuads, 0, this.radiusQuads.length);
		batch.setColor(Color.WHITE);
	}

	/** The centre of the button the gesture came from, with its radius. */
	private float[] chainSourceCircle() {
		if ((this.pressed == Part.ABILITY) && (this.pressedIndex >= 0)) {
			return this.layout.abilities[this.pressedIndex];
		}
		if ((this.pressed == Part.MINION) && (this.pressedIndex >= 0)) {
			return minionCircle(this.pressedIndex);
		}
		return null;
	}

	/** A straight line of the path, console pixels, a soft wide one under a sharp thin one. */
	private void traceLine(final SpriteBatch batch, final float x0, final float y0, final float x1, final float y1,
			final float r, final float g, final float b) {
		traceQuad(batch, x0, y0, x1, y1, dp(6), this.color.set(r, g, b, 0.3f).toFloatBits());
		traceQuad(batch, x0, y0, x1, y1, dp(2.5f), this.color.set(r, g, b, 1f).toFloatBits());
	}

	private void traceQuad(final SpriteBatch batch, final float x0, final float y0, final float x1, final float y1,
			final float width, final float colorBits) {
		final float ax = worldX(x0);
		final float ay = worldY(y0);
		final float dx = worldX(x1) - ax;
		final float dy = worldY(y1) - ay;
		final float length = (float) Math.hypot(dx, dy);
		if (length < 1e-4f) {
			return;
		}
		final float half = worldH(width) / 2;
		final float ox = (-dy / length) * half;
		final float oy = (dx / length) * half;
		int at = 0;
		at = vertex(at, ax + ox, ay + oy, colorBits);
		at = vertex(at, ax - ox, ay - oy, colorBits);
		at = vertex(at, ax + dx - ox, ay + dy - oy, colorBits);
		vertex(at, ax + dx + ox, ay + dy + oy, colorBits);
		batch.draw(this.white, this.fan, 0, 20);
	}

	private void traceDot(final SpriteBatch batch, final float x, final float y, final float radius, final float r,
			final float g, final float b) {
		batch.setColor(r, g, b, 1f);
		batch.draw(this.disc != null ? this.disc : this.white, worldX(x - radius), worldY(y - radius), worldW(2 * radius),
				worldH(2 * radius));
	}

	/**
	 * Test input: the middle of a button or slot of the console in window pixels, y down; false when there is none
	 * such shown.
	 */
	boolean partScreenPoint(final String part, final int index, final float[] out) {
		float x;
		float y;
		switch (part) {
		case "attack":
			if (!this.attackSlot.shown && !inMenu() && (this.ui.activeCommand == null)) {
				return false;
			}
			x = this.layout.attack[0];
			y = this.layout.attack[1];
			break;
		case "lasthit":
			if (!lastHitShown()) {
				return false;
			}
			x = this.layout.lastHit[0];
			y = this.layout.lastHit[1];
			break;
		case "heroes":
			if (!heroesShown()) {
				return false;
			}
			x = this.layout.heroes[0];
			y = this.layout.heroes[1];
			break;
		case "deny":
			if (!denyShown()) {
				return false;
			}
			x = this.layout.deny[0];
			y = this.layout.deny[1];
			break;
		case "ability":
			if ((index < 0) || (index >= this.slots.length) || !this.slots[index].shown) {
				return false;
			}
			x = this.layout.abilities[index][0];
			y = this.layout.abilities[index][1];
			break;
		case "fan":
			if (!this.fanOpen || (index < 0) || (index >= this.fanCount) || !this.fanSlots[index].shown) {
				return false;
			}
			layoutFan();
			x = this.fanCircles[index][0];
			y = this.fanCircles[index][1];
			break;
		case "minion":
			if ((index < 0) || (index >= this.minionSlots.length) || !this.minionSlots[index].shown) {
				return false;
			}
			x = minionCircle(index)[0];
			y = minionCircle(index)[1];
			break;
		case "item":
			if ((index < 0) || (index >= ArenaHudLayout.INVENTORY_SLOTS) || !hasInventory(this.model)) {
				return false;
			}
			x = this.layout.inventory[index][0] + (this.layout.inventory[index][2] / 2);
			y = this.layout.inventory[index][1] + (this.layout.inventory[index][3] / 2);
			break;
		case "portrait":
			x = this.layout.portrait[0] + (this.layout.portrait[2] / 2);
			y = this.layout.portrait[1] + (this.layout.portrait[3] / 2);
			break;
		default:
			return false;
		}
		out[0] = x + this.ui.uiViewport.getScreenX();
		out[1] = Gdx.graphics.getHeight() - (y + this.ui.uiViewport.getScreenY());
		return true;
	}

	/** For tests and the layout editor: the slots as last built. */
	Slot slot(final int index) {
		return this.slots[index];
	}

	Slot attributeSlot() {
		return this.attributeSlot;
	}

	boolean attackHeld() {
		return this.attackHeld;
	}
}
