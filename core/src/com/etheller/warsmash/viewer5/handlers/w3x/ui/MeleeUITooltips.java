package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.scenes.scene2d.utils.ScissorStack;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.input.touch.ArenaSetting;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.VirtualCursor;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.AnchorDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SingleStringFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleStatusBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.util.KeyMarks;
import com.etheller.warsmash.viewer5.Bounds;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.handlers.mdx.Geoset;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.ModelTop;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderItem;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.TooltipModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.ClickableActionFrame;

/**
 * The console's tool tips, the hover tips over the world and the health and mana bars drawn
 * over units.
 */
final class MeleeUITooltips {
	private StringFrame tooltipText;
	private StringFrame tooltipUberTipText;
	private StringFrame tooltipInfoText;
	private SetPoint uberTipBelowInfoSetPoint;
	private UIFrame[] tooltipResourceFrames;
	private TextureFrame[] tooltipResourceIconFrames;
	private StringFrame[] tooltipResourceTextFrames;
	private SetPoint uberTipNoResourcesSetPoint;
	private SetPoint uberTipWithResourcesSetPoint;
	private static final float BAR_HEIGHT = 16;
	private static final float HERO_FRAME_PAD = 3;
	private static final float HERO_FRAME_HEIGHT_RATIO = 0.156f;
	private static final float BAR_GAP = 4;
	/** The box with a gold mine's workers: its height and its text's as shares of the height of the design. */
	private static final float MINE_BOX_HEIGHT_RATIO = 0.028f;
	private static final float MINE_TEXT_HEIGHT_RATIO = 0.019f;
	private static final float MINE_BOX_RIM = 1.5f;
	/** How far down the selection circle the box of a gold mine's workers begins, as the original places it. */
	private static final float MINE_BOX_DOWN = 0.5f;
	/** The width of the box in heights, and what a further digit adds. */
	private static final float MINE_BOX_WIDTH = 1.7f;
	private static final float MINE_BOX_DIGIT = 0.4f;
	/** As many workers as a mine has work for: five keep an ordinary mine busy, the other two kinds hold no more. */
	private static final String MINE_FULL = "/5";
	/** Levels from this one on share the font of a three digit number. */
	private static final int LEVEL_CACHED = 100;
	/** The size of the font the digits of the face are measured on; a large one, for the glyphs' whole pixels. */
	private static final int LEVEL_PROBE_PIXELS = 64;
	private static final int LEVEL_FIT_PASSES = 4;
	/** The share of its box a hero's level number fills, in height, and the most of its width a wider number may fill. */
	private static final float LEVEL_HEIGHT_FILL = 0.92f;
	private static final float LEVEL_WIDTH_FILL = 0.98f;
	private final java.util.Map<MdxModel, Float> modelTops = new java.util.WeakHashMap<>();
	private final Vector3 topPoint = new Vector3();
	private final Vector2 topScreen = new Vector2();
	private Boolean heroBarTextures;
	private final java.util.List<HeroBar> heroBars = new java.util.ArrayList<>();
	private final BitmapFont[][] levelFonts = new BitmapFont[2][LEVEL_CACHED + 1];
	private WorldBarLayer worldBarLayer;
	private final TeamBarColors teamBarColors;
	/** The boxes with the workers of each gold mine, as many as were ever shown at once. */
	private final java.util.List<MineCounter> mineCounters = new java.util.ArrayList<>();
	private int mineCounterIndex;
	private BitmapFont mineFont;
	/** Where in the interface the bars of the unit last asked about hang. */
	private final Vector2 barsPlace = new Vector2();
	private final Rectangle barsTemp = new Rectangle();
	private ArenaLockMarker lockMarker;
	private com.badlogic.gdx.graphics.Texture lockCursor;
	private final Vector2 lockCenter = new Vector2();
	private boolean lockMarked;
	private final java.util.Map<UIFrame, String[]> frameTooltips = new java.util.HashMap<>();

	private static final int RESOURCE_GOLD = 0;
	private static final int RESOURCE_LUMBER = 1;
	private static final int RESOURCE_SUPPLY = 2;
	private static final int RESOURCE_UPKEEP = 3;
	private static final int TIME_OF_DAY = 4;
	private static final int ATTACK_ONE = 5;
	private static final int ATTACK_TWO = 6;
	private static final int ARMOR = 7;
	private static final int HERO_ATTRIBUTES = 8;
	private static final int RANK = 9;
	private static final int FOOD = 10;
	/** The gold key mark the game puts after a name, "(|cfffed312F8|r)". */
	private static final Pattern HOTKEY_MARK = Pattern.compile("(?i)\\s*\\(\\|cfffed312[^|]*\\|r\\)");
	private static final float RESOURCE_BAR_ICON_WIDTH = 0.01640625f;
	/** The clock dial at the top middle of the console; the sprite frame itself has no size. */
	private static final float CLOCK_WIDTH = 0.047f;
	private static final float CLOCK_HEIGHT = 0.045f;
	/*
	 * The console tool tip as 1.29 draws it: a box of fixed width over the command card's right edge whose name
	 * widens it when longer; the costs follow the name, each after the number before it. The
	 * border is drawn inside the frame, so the frame is a little larger than the box seen.
	 */
	private static final float TOOLTIP_WIDTH = 0.2204f;
	private static final float TOOLTIP_BOTTOM = 0.1626f;
	private static final float TOOLTIP_RIGHT = 0.0005f;
	private static final float TOOLTIP_INSET = 0.0058f;
	private static final float TEXT_WRAP_WIDTH = 0.210f;
	private static final float TEXT_TOP = 0.0059f;
	private static final float TEXT_BOTTOM = 0.0027f;
	private static final float GAP_BELOW_NAME = 0.0050f;
	private static final float GAP_BELOW_INFO = 0.0037f;
	private static final float COSTS_ROW = 0.0131f;
	private static final float COSTS_BELOW_NAME = 0.0076f;
	private static final float COST_SPACING = 0.007f;
	private static final float GAP_BELOW_COSTS = COSTS_ROW + GAP_BELOW_NAME;
	/*
	 * Without the enhanced tool tips 1.29 draws a box just around the name, the costs, the gray lines and the
	 * requirements, right of the pointer and on the part pointed at; the resource bar then has none.
	 */
	private static final float SIMPLE_TIP_RIGHT_OF_POINTER = 0.021f;
	private static final float SIMPLE_TIP_OVER_FRAME = 0.001f;
	private static final float SIMPLE_TEXT_WRAP_WIDTH = 0.200f;

	final MeleeUI ui;
	/** Where the pointer was when the tool tip came up, for the box without the enhanced tool tips. */
	private float pointerX;

	MeleeUITooltips(final MeleeUI ui) {
		this.teamBarColors = new TeamBarColors(index -> ui.rootFrame.teamColor(index));
		this.ui = ui;
	}

	void createTooltips() {
		this.ui.tooltipFrame = this.ui.rootFrame.createFrame("SmashToolTip", this.ui.rootFrame, 0, 0);
		this.ui.tooltipFrame.setWidth(GameUI.convertX(this.ui.uiViewport, TOOLTIP_WIDTH));
		this.tooltipText = (StringFrame) this.ui.rootFrame.getFrameByName("SmashToolTipText", 0);
		// The name wraps only where the screen ends: a longer one widens the box instead.
		this.tooltipText.addAnchor(new AnchorDefinition(FramePoint.TOPLEFT,
				GameUI.convertX(this.ui.uiViewport, TOOLTIP_INSET), GameUI.convertY(this.ui.uiViewport, -TEXT_TOP)));
		this.ui.tooltipFrame.setVisible(false);

		this.ui.hovertipFrame = this.ui.rootFrame.createFrame("SmashHoverTip", this.ui.rootFrame, 0, 0);
		this.ui.hovertipText = (StringFrame) this.ui.rootFrame.getFrameByName("SmashHoverTipText", 0);
		this.ui.hovertipText.setWidth(GameUI.convertX(this.ui.uiViewport, 0.274f));
		this.ui.hovertipText.addAnchor(new AnchorDefinition(FramePoint.TOPLEFT,
				GameUI.convertX(this.ui.uiViewport, 0.006f), GameUI.convertY(this.ui.uiViewport, -0.006f)));
		this.ui.hovertipFrame.setVisible(false);

		this.tooltipUberTipText = (StringFrame) this.ui.rootFrame.getFrameByName("SmashUberTipText", 0);
		this.tooltipUberTipText.setWidth(GameUI.convertX(this.ui.uiViewport, TEXT_WRAP_WIDTH));
		this.uberTipNoResourcesSetPoint = new SetPoint(FramePoint.TOPLEFT, this.tooltipText, FramePoint.BOTTOMLEFT, 0,
				GameUI.convertY(this.ui.uiViewport, -GAP_BELOW_NAME));
		this.uberTipWithResourcesSetPoint = new SetPoint(FramePoint.TOPLEFT, this.tooltipText, FramePoint.BOTTOMLEFT, 0,
				GameUI.convertY(this.ui.uiViewport, -GAP_BELOW_COSTS));
		this.tooltipUberTipText.addSetPoint(this.uberTipNoResourcesSetPoint);
		this.tooltipInfoText = (StringFrame) this.ui.rootFrame.getFrameByName("SmashToolTipInfoText", 0);
		this.tooltipInfoText.setWidth(GameUI.convertX(this.ui.uiViewport, TEXT_WRAP_WIDTH));
		this.tooltipInfoText.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.tooltipText, FramePoint.BOTTOMLEFT, 0,
				GameUI.convertY(this.ui.uiViewport, -GAP_BELOW_NAME)));
		this.uberTipBelowInfoSetPoint = new SetPoint(FramePoint.TOPLEFT, this.tooltipInfoText, FramePoint.BOTTOMLEFT, 0,
				GameUI.convertY(this.ui.uiViewport, -GAP_BELOW_INFO));
		this.tooltipResourceFrames = new UIFrame[ResourceType.VALUES.length];
		this.tooltipResourceIconFrames = new TextureFrame[ResourceType.VALUES.length];
		this.tooltipResourceTextFrames = new StringFrame[ResourceType.VALUES.length];
		for (int i = 0; i < this.tooltipResourceFrames.length; i++) {
			this.tooltipResourceFrames[i] = this.ui.rootFrame.createFrame("SmashToolTipIconResource",
					this.ui.tooltipFrame, 0, i);
			this.tooltipResourceIconFrames[i] = (TextureFrame) this.ui.rootFrame
					.getFrameByName("SmashToolTipIconResourceBackdrop", i);
			this.tooltipResourceTextFrames[i] = (StringFrame) this.ui.rootFrame
					.getFrameByName("SmashToolTipIconResourceLabel", i);
			// Each cost follows the number before it, so a longer number pushes the next one along.
			if (i == 0) {
				this.tooltipResourceFrames[i].addSetPoint(new SetPoint(FramePoint.LEFT, this.tooltipText,
						FramePoint.BOTTOMLEFT, 0, GameUI.convertY(this.ui.uiViewport, -COSTS_BELOW_NAME)));
			}
			else {
				this.tooltipResourceFrames[i].addSetPoint(new SetPoint(FramePoint.LEFT,
						this.tooltipResourceTextFrames[i - 1], FramePoint.RIGHT,
						GameUI.convertX(this.ui.uiViewport, COST_SPACING), 0));
			}
			// have we really no better API than the below???
			((AbstractUIFrame) this.ui.tooltipFrame).add(this.tooltipResourceFrames[i]);
			this.ui.rootFrame.remove(this.tooltipResourceFrames[i]);
		}
	}

	/** The text over the widget under the pointer (a unit, an item, a tree); null when it shows none. */
	String getWorldFrameHoverTipText(final CSimulation game, final RenderWidget whichUnit) {
		if (whichUnit == null) {
			return null;
		}
		final UiFrameState state = this.ui.commands.frameState(false);
		if (state.hoverHandle != whichUnit.getSimulationWidget().getHandleId()) {
			return null;
		}
		// The new hero bar already carries the level in its box: the tip then names the hero only.
		return (state.hoverTipNameOnly != null) && newHeroBars() ? state.hoverTipNameOnly : state.hoverTip;
	}

	/**
	 * Draws the bars of the units in view: every unit when {@code all}, otherwise only the heroes, whose health, mana and
	 * level are always shown. What the mouse is over or a drag selection previews is drawn by its own code.
	 */
	void showStatusBars(final boolean all) {
		final UnitFrameView view = this.ui.unitView;
		final Camera camera = this.ui.war3MapViewer.worldScene.camera;
		final int screenHeight = Gdx.graphics.getHeight();
		final boolean newHeroBars = newHeroBars();
		final boolean mineCounter = GameOptions.get().isGoldmineCounter();
		final RenderUnit arenaLocked = this.ui.arenaLockedUnit();
		// Every unit of the map passes here each frame, most of them off the screen, so the cheap tests come first and
		// the one that reads the fog (selectable by the local player) last.
		final List<RenderUnit> units = this.ui.war3MapViewer.units;
		for (int i = 0, n = units.size(); i < n; i++) {
			final RenderUnit unit = units.get(i);
			if (!view.unit(unit) || view.isDead() || view.isHidden()) {
				continue;
			}
			if (mineCounter && (view.mineWorkers() > 0)) {
				showMineCounter(unit, view.mineWorkers());
			}
			if (view.isInvulnerable()) {
				continue;
			}
			final boolean hero = newHeroBars && view.isHeroForBar();
			if ((!all && !hero && (unit != arenaLocked))
					|| ((unit == this.ui.mouseOverUnit) && (this.ui.mouseOverBarsShown || !hero))
					|| this.ui.dragSelectPreviewUnits.contains(unit)) {
				continue;
			}
			MeleeUI.clickLocationTemp.set(unit.getX(), unit.getY(), unit.getZ());
			camera.worldToScreen(MeleeUI.screenCoordsVector, MeleeUI.clickLocationTemp);
			if (!WorldViewRect.contains(camera.rect, screenHeight, MeleeUI.screenCoordsVector.x,
					MeleeUI.screenCoordsVector.y) || !view.isSelectableByLocal()) {
				continue;
			}
			positionUnitBars(unit);
		}
	}

	/** The top of the box, for a mine drawn at a height whose selection circle reaches this far down. */
	static float mineCounterTop(final float mineY, final float circleBelow) {
		return mineY - (circleBelow * MINE_BOX_DOWN);
	}

	/** The number of the local player's workers under a gold mine, in the lower part of its selection circle. */
	private void showMineCounter(final RenderUnit mine, final int workers) {
		if (!this.ui.unitView.isSelectableByLocal()) {
			return;
		}
		final Camera camera = this.ui.war3MapViewer.worldScene.camera;
		final int screenHeight = Gdx.graphics.getHeight();
		final Vector2 screen = MeleeUI.screenCoordsVector;
		MeleeUI.clickLocationTemp.set(mine.getX(), mine.getY(), mine.getZ());
		camera.worldToScreen(screen, MeleeUI.clickLocationTemp);
		if (!WorldViewRect.contains(camera.rect, screenHeight, screen.x, screen.y)) {
			return;
		}
		final Vector2 center = this.ui.uiViewport.unproject(screen);
		final float x = center.x;
		final float y = center.y;
		// The distance is taken from the point towards the bottom of the map, and kept when the camera is turned.
		MeleeUI.clickLocationTemp.set(mine.getX(), mine.getY() - (mine.getSelectionScale() / 2), mine.getZ());
		camera.worldToScreen(screen, MeleeUI.clickLocationTemp);
		final float below = this.ui.uiViewport.unproject(screen).dst(x, y);
		if (this.mineCounterIndex >= this.mineCounters.size()) {
			this.mineCounters.add(new MineCounter(this.mineCounters.size()));
		}
		this.mineCounters.get(this.mineCounterIndex++).show(x, mineCounterTop(y, below), workers);
	}

	/** Hides the boxes no gold mine took this frame, and makes all of them free for the next one. */
	void hideUnusedMineCounters() {
		for (int i = this.mineCounterIndex; i < this.mineCounters.size(); i++) {
			this.mineCounters.get(i).frame.setVisible(false);
		}
		this.mineCounterIndex = 0;
	}

	/** Makes the font and the box of the first gold mine, for the first worker sent to one not to hold up a frame. */
	void prepareMineCounters() {
		if (this.mineCounters.isEmpty()) {
			this.mineCounters.add(new MineCounter(0));
			hideUnusedMineCounters();
		}
	}

	/** A dark box with a thin gold rim and "workers/5" in it. */
	private final class MineCounter {
		final SimpleFrame frame;
		final TextureFrame rim;
		final SingleStringFrame text;
		final SetPoint place;
		final float height;
		float placedX = Float.NaN;
		float placedY;
		int workers;

		MineCounter(final int n) {
			final GameUI root = MeleeUITooltips.this.ui.rootFrame;
			final float design = MeleeUITooltips.this.ui.uiViewport.getMinWorldHeight();
			if (MeleeUITooltips.this.mineFont == null) {
				MeleeUITooltips.this.mineFont = root.generateFontPixels(Math.round(design * MINE_TEXT_HEIGHT_RATIO));
			}
			this.height = design * MINE_BOX_HEIGHT_RATIO;
			this.frame = new SimpleFrame("SmashMineCounter" + n, worldBarLayer());
			this.rim = new TextureFrame("SmashMineCounterBack" + n, this.frame, false, null);
			this.rim.setTexture("Textures\\white.blp", root);
			this.rim.setColor(0.07f, 0.07f, 0.1f, 0.65f);
			this.rim.setHeight(this.height);
			this.place = new SetPoint(FramePoint.TOP, root, FramePoint.BOTTOMLEFT, 0, 0);
			this.rim.addSetPoint(this.place);
			this.frame.add(this.rim);
			addRim(n, "Top", FramePoint.TOPLEFT, FramePoint.TOPRIGHT, false);
			addRim(n, "Bottom", FramePoint.BOTTOMLEFT, FramePoint.BOTTOMRIGHT, false);
			addRim(n, "Left", FramePoint.TOPLEFT, FramePoint.BOTTOMLEFT, true);
			addRim(n, "Right", FramePoint.TOPRIGHT, FramePoint.BOTTOMRIGHT, true);
			this.text = new SingleStringFrame("SmashMineCounterText" + n, this.frame, Color.WHITE, TextJustify.CENTER,
					TextJustify.MIDDLE, MeleeUITooltips.this.mineFont);
			this.text.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.rim, FramePoint.TOPLEFT, 0, 0));
			this.text.addSetPoint(new SetPoint(FramePoint.BOTTOMRIGHT, this.rim, FramePoint.BOTTOMRIGHT, 0, 0));
			this.frame.add(this.text);
			worldBarLayer().add(this.frame);
		}

		/** A strip along one side of the box. */
		private void addRim(final int n, final String side, final FramePoint from, final FramePoint to,
				final boolean upright) {
			final TextureFrame strip = new TextureFrame("SmashMineCounterRim" + side + n, this.frame, false, null);
			strip.setTexture("Textures\\white.blp", MeleeUITooltips.this.ui.rootFrame);
			strip.setColor(0.82f, 0.64f, 0.16f, 1f);
			if (upright) {
				strip.setWidth(MINE_BOX_RIM);
			}
			else {
				strip.setHeight(MINE_BOX_RIM);
			}
			strip.addSetPoint(new SetPoint(from, this.rim, from, 0, 0));
			strip.addSetPoint(new SetPoint(to, this.rim, to, 0, 0));
			this.frame.add(strip);
		}

		void show(final float x, final float y, final int count) {
			final GameUI root = MeleeUITooltips.this.ui.rootFrame;
			this.frame.setVisible(true);
			final boolean otherCount = this.workers != count;
			if (otherCount) {
				this.workers = count;
				this.text.setText(count + MINE_FULL);
				this.rim.setWidth(this.height * (MINE_BOX_WIDTH + (count > 9 ? MINE_BOX_DIGIT : 0)));
			}
			final float left = root.getFramePointX(FramePoint.BOTTOMLEFT) + x;
			if (otherCount || (this.placedX != left) || (this.placedY != y)) {
				this.placedX = left;
				this.placedY = y;
				this.place.moveTo(x, y);
				this.frame.positionBounds(root, MeleeUITooltips.this.ui.uiViewport);
			}
			if (MeleeUITooltips.this.ui.worldBarUnderTopHud(this.rim.getRenderBounds())) {
				this.frame.setVisible(false);
			}
		}
	}

	/** A hero shown with the composed bar; with the option off a hero has the plain bars every unit has. */
	private boolean composedHero(final UnitFrameView view) {
		return view.isHeroForBar() && newHeroBars();
	}

	/**
	 * The new hero bars are the option on, and the frame and level box textures they are made of in the game data; the
	 * data of the older game versions has neither, and its heroes keep the plain bars.
	 */
	private boolean newHeroBars() {
		if (!GameOptions.get().isNewHeroBars()) {
			return false;
		}
		if (this.heroBarTextures == null) {
			final GameUI root = this.ui.rootFrame;
			this.heroBarTextures = root.hasSkinField("HeroFrameBackground") && root.hasSkinField("HeroFrameLevelBackground")
					&& (root.loadTexture(root.trySkinField("HeroFrameBackground"), false) != null)
					&& (root.loadTexture(root.trySkinField("HeroFrameLevelBackground"), false) != null);
		}
		return this.heroBarTextures;
	}

	/**
	 * Shows the bars of a unit: a hero's single composed bar, or a unit's health bar and its mana bar if it has any.
	 * Returns the health bar.
	 */
	SimpleStatusBarFrame positionUnitBars(final RenderUnit unit) {
		final UnitFrameView view = this.ui.unitView;
		if (view.unit(unit) && composedHero(view)) {
			return positionHeroBar(unit);
		}
		final SimpleStatusBarFrame healthBar = getHpBar();
		positionHealthBar(healthBar, unit, 1.0f);
		SimpleStatusBarFrame lowest = healthBar;
		if (view.unit(unit) && view.hasMana()) {
			lowest = getHpBar();
			positionManaBar(lowest, unit, 1.0f);
		}
		if (hideUnderTopHud(healthBar, lowest)) {
			return healthBar;
		}
		markArenaLock(unit, healthBar, lowest, healthBar);
		return healthBar;
	}

	/**
	 * Hides the bars of one unit, whole, when they would reach into the interface at the top of the screen.
	 *
	 * @param top the upper bar
	 * @param bottom the lower bar, or the same one
	 * @return whether they were hidden
	 */
	boolean hideUnderTopHud(final UIFrame top, final UIFrame bottom) {
		if (!top.isVisible()) {
			return false;
		}
		final Rectangle upper = ((AbstractRenderableFrame) top).getRenderBounds();
		final Rectangle lower = ((AbstractRenderableFrame) bottom).getRenderBounds();
		this.barsTemp.set(upper.x, lower.y, upper.width, (upper.y + upper.height) - lower.y);
		if (!this.ui.worldBarUnderTopHud(this.barsTemp)) {
			return false;
		}
		top.setVisible(false);
		bottom.setVisible(false);
		return true;
	}

	/** The Hero Arena scheme's locked target gets its mark on the bar it was just given. */
	private void markArenaLock(final RenderUnit unit, final UIFrame top, final UIFrame bottom, final UIFrame shown) {
		if ((unit != this.ui.arenaLockedUnit()) || !shown.isVisible() || this.lockMarked
				|| !this.ui.arenaSettings().on(ArenaSetting.TARGET_MARKER)) {
			return;
		}
		if (this.lockMarker == null) {
			this.lockMarker = new ArenaLockMarker(worldBarLayer());
			worldBarLayer().add(this.lockMarker);
		}
		if (this.lockCursor == null) {
			this.lockCursor = this.ui.rootFrame.loadTexture(ArenaLockMarker.CURSOR_PATH, false);
		}
		if (this.lockCursor != null) {
			// Over the middle of the unit's model, a little under 8 % of the screen's height across.
			MeleeUI.clickLocationTemp.set(unit.getX(), unit.getY(), unit.getZ());
			this.ui.war3MapViewer.worldScene.camera.worldToScreen(this.topScreen, MeleeUI.clickLocationTemp);
			final float x = this.topScreen.x;
			final float y = (this.topScreen.y + screenTop(unit)) / 2;
			final float halfPixels = Gdx.graphics.getHeight() * 0.055f;
			final Vector2 center = this.ui.uiViewport.unproject(this.lockCenter.set(x, y));
			final float centerX = center.x;
			final float centerY = center.y;
			final float half = this.ui.uiViewport.unproject(this.lockCenter.set(x + halfPixels, y)).x - centerX;
			this.lockMarker.markCursor((AbstractRenderableFrame) top, (AbstractRenderableFrame) bottom, shown,
					this.lockCursor, centerX, centerY, half);
		}
		else {
			this.lockMarker.mark((AbstractRenderableFrame) top, (AbstractRenderableFrame) bottom, shown);
		}
		this.lockMarker.setBright(
				this.ui.arenaSettings().on(ArenaSetting.BRIGHT_MARKER));
		// The outline is drawn in the place of its own bar in the layer, so the bars drawn after it cover it as they
		// cover that bar, instead of it showing through them from the top.
		final List<UIFrame> children = worldBarLayer().getChildFrames();
		children.remove(this.lockMarker);
		final int at = Math.max(children.indexOf(shown), children.indexOf(bottom));
		children.add(at >= 0 ? at + 1 : children.size(), this.lockMarker);
		this.lockMarked = true;
	}

	/** Hides the lock mark when no bar took it this frame, and makes it free for the next one. */
	void hideUnusedLockMarker() {
		if (!this.lockMarked && (this.lockMarker != null)) {
			this.lockMarker.setVisible(false);
		}
		this.lockMarked = false;
	}

	/**
	 * One hero's bar: the level in a dark box, the health and mana bars and a gold frame around them, as a single frame
	 * with its own bars, so that nothing of it can be left bound to another unit. Every point is given by the health
	 * bar, which is placed first.
	 */
	SimpleStatusBarFrame positionHeroBar(final RenderUnit unit) {
		final GameUI root = this.ui.rootFrame;
		if (this.ui.heroBarIndex >= this.heroBars.size()) {
			this.heroBars.add(new HeroBar(this.heroBars.size()));
		}
		final HeroBar bar = this.heroBars.get(this.ui.heroBarIndex++);
		final UnitFrameView view = this.ui.unitView;
		if (!view.unit(unit)) {
			bar.frame.setVisible(false);
			return bar.health;
		}
		final boolean mana = view.hasMana();
		final int heroLevel = view.heroLevel();
		final float side = BAR_HEIGHT * (mana ? 2 : 1);
		bar.frame.setVisible(true);
		positionHealthBar(bar.health, unit, 1.0f);
		bar.mana.setVisible(mana);
		if (mana) {
			positionManaBar(bar.mana, unit, 1.0f);
		}
		final boolean otherSize = (bar.level < 0) || (bar.withMana != mana);
		if (otherSize) {
			bar.withMana = mana;
			bar.back.setWidth(side);
			bar.back.setHeight(side);
			bar.goldTopLeft.moveTo(-side - HERO_FRAME_PAD, HERO_FRAME_PAD);
			bar.goldBottomRight.moveTo(HERO_FRAME_PAD, -(mana ? BAR_HEIGHT : 0) - HERO_FRAME_PAD);
		}
		if (otherSize || (bar.level != heroLevel)) {
			bar.level = heroLevel;
			bar.text.setFont(levelFont(mana, heroLevel));
			bar.text.setText(Integer.toString(heroLevel));
		}
		if (otherSize || !bar.placedBy.equals(bar.health.getRenderBounds())) {
			bar.placedBy.set(bar.health.getRenderBounds());
			bar.frame.positionBounds(root, this.ui.uiViewport);
		}
		if (this.ui.worldBarUnderTopHud(bar.gold.getRenderBounds())) {
			bar.frame.setVisible(false);
			return bar.health;
		}
		markArenaLock(unit, bar.gold, bar.gold, bar.frame);
		return bar.health;
	}

	/** Makes the fonts of the level numbers a hero can have, several of which are tried until one fits its box. */
	void prepareLevelFonts(final int maxHeroLevel) {
		for (int level = 1; level <= Math.min(LEVEL_CACHED, maxHeroLevel); level++) {
			levelFont(false, level);
			levelFont(true, level);
		}
	}

	/**
	 * The font of a hero's level number: the digits as tall as their box, or, for a number too wide for it, as wide as
	 * the box. A font is made once for each box size and level; later frames only look it up.
	 */
	private BitmapFont levelFont(final boolean mana, final int level) {
		final int key = Math.max(0, Math.min(LEVEL_CACHED, level));
		final BitmapFont[] fonts = this.levelFonts[mana ? 1 : 0];
		BitmapFont font = fonts[key];
		if (font == null) {
			final GameUI root = this.ui.rootFrame;
			final float side = BAR_HEIGHT * (mana ? 2 : 1);
			final BitmapGlyphs glyphs = new BitmapGlyphs();
			// The first guess comes from a large font; small sizes are hinted to whole pixels and are not in scale
			// with it, so the guess is corrected on the sizes themselves.
			int pixels = LEVEL_PROBE_PIXELS;
			font = root.generateFontPixels(pixels);
			for (int pass = 0; pass < LEVEL_FIT_PASSES; pass++) {
				final int fitted = levelFontPixels(pixels, font.getCapHeight(), glyphs.widthOf(font, key), side);
				if (fitted == pixels) {
					break;
				}
				pixels = fitted;
				font = root.generateFontPixels(pixels);
			}
			while ((pixels > 1) && (glyphs.widthOf(font, key) > (side * LEVEL_WIDTH_FILL))) {
				font = root.generateFontPixels(--pixels);
			}
			fonts[key] = font;
		}
		return font;
	}

	/**
	 * The pixel size at which a number stands as tall as {@link #LEVEL_HEIGHT_FILL} of a square box, and no wider than
	 * {@link #LEVEL_WIDTH_FILL} of it, from the digit height and the width of the number on a font of probePixels.
	 */
	static int levelFontPixels(final int probePixels, final float probeDigitHeight, final float probeNumberWidth,
			final float side) {
		if ((probeDigitHeight <= 0) || (probeNumberWidth <= 0)) {
			return Math.max(1, Math.round(side * 0.7f));
		}
		final float byHeight = (side * LEVEL_HEIGHT_FILL) / probeDigitHeight;
		final float byWidth = (side * LEVEL_WIDTH_FILL) / probeNumberWidth;
		return Math.max(1, Math.round(probePixels * Math.min(byHeight, byWidth)));
	}

	/** Measures the numbers of a font. */
	private static final class BitmapGlyphs {
		private final GlyphLayout layout = new GlyphLayout();
		private final StringBuilder number = new StringBuilder();

		/** The width of the number as the text is drawn: from the left of its first digit to the right of its last. */
		float widthOf(final BitmapFont font, final int level) {
			this.number.setLength(0);
			this.number.append(level);
			this.layout.setText(font, this.number);
			return this.layout.width;
		}
	}

	/** Hides the hero bars no hero took this frame. */
	void hideUnusedHeroBars() {
		for (int i = this.ui.heroBarIndex; i < this.heroBars.size(); i++) {
			this.heroBars.get(i).frame.setVisible(false);
		}
	}

	private final class HeroBar {
		final SimpleFrame frame;
		final TextureFrame gold;
		final TextureFrame back;
		final SimpleStatusBarFrame health;
		final SimpleStatusBarFrame mana;
		final SingleStringFrame text;
		/** What the frames round the bars were last placed for; no level before the first time. */
		final Rectangle placedBy = new Rectangle();
		boolean withMana;
		/** The gold frame's corners from the health bar's; how far depends on whether there is a mana bar. */
		final SetPoint goldTopLeft;
		final SetPoint goldBottomRight;
		int level = -1;

		HeroBar(final int n) {
			final GameUI root = MeleeUITooltips.this.ui.rootFrame;
			this.frame = new SimpleFrame("SmashHeroBar" + n, worldBarLayer());
			this.gold = new TextureFrame("SmashHeroBarFrame" + n, this.frame, true, null);
			this.gold.setTexture("HeroFrameBackground", root);
			this.back = new TextureFrame("SmashHeroBarLevelBack" + n, this.frame, true, null);
			this.back.setTexture("HeroFrameLevelBackground", root);
			this.health = new SimpleStatusBarFrame("SmashHeroHp" + n, this.frame, true, true, 3.0f);
			this.mana = new SimpleStatusBarFrame("SmashHeroMana" + n, this.frame, true, true, 3.0f);
			this.text = new SingleStringFrame("SmashHeroLevelText" + n, this.frame, Color.WHITE, TextJustify.CENTER,
					TextJustify.MIDDLE, levelFont(false, 1));
			this.text.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.back, FramePoint.TOPLEFT, 0, 0));
			this.text.addSetPoint(new SetPoint(FramePoint.BOTTOMRIGHT, this.back, FramePoint.BOTTOMRIGHT, 0, 0));
			this.back.addSetPoint(new SetPoint(FramePoint.TOPRIGHT, this.health, FramePoint.TOPLEFT, 0, 0));
			this.goldTopLeft = new SetPoint(FramePoint.TOPLEFT, this.health, FramePoint.TOPLEFT, 0, 0);
			this.goldBottomRight = new SetPoint(FramePoint.BOTTOMRIGHT, this.health, FramePoint.BOTTOMRIGHT, 0, 0);
			this.gold.addSetPoint(this.goldTopLeft);
			this.gold.addSetPoint(this.goldBottomRight);
			setBarTextures(this.health);
			setBarTextures(this.mana);
			this.frame.add(this.gold);
			this.frame.add(this.back);
			this.frame.add(this.health);
			this.frame.add(this.mana);
			this.frame.add(this.text);
			worldBarLayer().add(this.frame);
		}
	}

	/** The parts of the area that no window stands on. */
	static List<Rectangle> outside(final Rectangle area, final List<Rectangle> windows) {
		List<Rectangle> parts = new ArrayList<>();
		parts.add(area);
		for (final Rectangle window : windows) {
			final List<Rectangle> left = new ArrayList<>();
			for (final Rectangle part : parts) {
				if (!part.overlaps(window)) {
					left.add(part);
					continue;
				}
				final float bottom = Math.max(part.y, window.y);
				final float top = Math.min(part.y + part.height, window.y + window.height);
				addPart(left, part.x, part.y, part.width, bottom - part.y);
				addPart(left, part.x, top, part.width, (part.y + part.height) - top);
				addPart(left, part.x, bottom, window.x - part.x, top - bottom);
				addPart(left, window.x + window.width, bottom, (part.x + part.width) - window.x - window.width,
						top - bottom);
			}
			parts = left;
		}
		return parts;
	}

	private static void addPart(final List<Rectangle> parts, final float x, final float y, final float width,
			final float height) {
		if ((width > 0) && (height > 0)) {
			parts.add(new Rectangle(x, y, width, height));
		}
	}

	/**
	 * The layer holding every world bar. It lies under the interface and clips its bars to the strip of the screen
	 * the world is seen in, so that no bar covers the console, the top bar or the clock. A dialog is drawn over this
	 * layer, but its art lets the bars show through: they are not drawn where one stands, as in the original.
	 */
	private final class WorldBarLayer extends SimpleFrame {
		private final Rectangle clip = new Rectangle();
		private final Rectangle scissor = new Rectangle();
		private final Rectangle besideLeft = new Rectangle();
		private final Rectangle besideRight = new Rectangle();
		private final IntBuffer sceneScissor = BufferUtils.newIntBuffer(16);
		private final List<Rectangle> windows = new ArrayList<>();

		WorldBarLayer(final GameUI root) {
			super("SmashWorldBars", root);
		}

		@Override
		protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont,
				final GlyphLayout glyphLayout) {
			final boolean clipped = MeleeUITooltips.this.ui.worldBarClip(this.clip);
			this.windows.clear();
			MeleeUITooltips.this.ui.addOpenWindows(this.windows);
			if (!clipped && this.windows.isEmpty()) {
				super.internalRender(batch, baseFont, glyphLayout);
				return;
			}
			batch.flush();
			// Popping the last scissor only switches the test off and leaves the box at the bars' strip, which the
			// interface's models drawn after this layer (the autocast sparkles of the command card) would then be cut by.
			Gdx.gl.glGetIntegerv(GL20.GL_SCISSOR_BOX, this.sceneScissor);
			final Viewport viewport = MeleeUITooltips.this.ui.uiViewport;
			if (!clipped) {
				MeleeUITooltips.this.ui.screenArea(this.clip);
			}
			renderOutsideWindows(this.clip, viewport, batch, baseFont, glyphLayout);
			if (clipped && MeleeUITooltips.this.ui.besideConsole(this.clip.y, this.besideLeft, this.besideRight)) {
				renderOutsideWindows(this.besideLeft, viewport, batch, baseFont, glyphLayout);
				renderOutsideWindows(this.besideRight, viewport, batch, baseFont, glyphLayout);
			}
			Gdx.gl.glScissor(this.sceneScissor.get(0), this.sceneScissor.get(1), this.sceneScissor.get(2),
					this.sceneScissor.get(3));
		}

		private void renderOutsideWindows(final Rectangle area, final Viewport viewport, final SpriteBatch batch,
				final BitmapFont baseFont, final GlyphLayout glyphLayout) {
			if (this.windows.isEmpty()) {
				renderIn(area, viewport, batch, baseFont, glyphLayout);
				return;
			}
			for (final Rectangle part : outside(area, this.windows)) {
				renderIn(part, viewport, batch, baseFont, glyphLayout);
			}
		}

		private void renderIn(final Rectangle area, final Viewport viewport, final SpriteBatch batch,
				final BitmapFont baseFont, final GlyphLayout glyphLayout) {
			if ((area.width <= 0) || (area.height <= 0)) {
				return;
			}
			ScissorStack.calculateScissors(viewport.getCamera(), viewport.getScreenX(), viewport.getScreenY(),
					viewport.getScreenWidth(), viewport.getScreenHeight(), batch.getTransformMatrix(), area,
					this.scissor);
			if (ScissorStack.pushScissors(this.scissor)) {
				super.internalRender(batch, baseFont, glyphLayout);
				batch.flush();
				ScissorStack.popScissors();
			}
		}
	}

	private WorldBarLayer worldBarLayer() {
		if (this.worldBarLayer == null) {
			final GameUI root = this.ui.rootFrame;
			this.worldBarLayer = new WorldBarLayer(root);
			final int console = root.getChildFrames().indexOf(this.ui.consoleUI);
			if (console >= 0) {
				root.add(console, this.worldBarLayer);
			}
			else {
				root.add(this.worldBarLayer);
			}
		}
		return this.worldBarLayer;
	}

	private void setBarTextures(final SimpleStatusBarFrame bar) {
		bar.getBarFrame().setTexture("SimpleHpBarConsole", this.ui.rootFrame);
		bar.getBorderFrame().setTexture("Textures\\Black32.blp", this.ui.rootFrame);
	}

	void positionHealthBar(final SimpleStatusBarFrame simpleStatusBarFrame, final RenderWidget unit,
			final float alpha) {
		if (!this.ui.unitView.widget(unit)) {
			simpleStatusBarFrame.setVisible(false);
			return;
		}
		final float lifeRatioRemaining = this.ui.unitView.lifeRatio();
		placeBarsOf(unit);
		if ((unit instanceof RenderUnit) && GameOptions.get().isTeamColoredHealthBars()) {
			final float[] team = this.teamBarColors.get(((RenderUnit) unit).getShownTeamColor());
			positionStatusBar(simpleStatusBarFrame, unit, alpha, lifeRatioRemaining, team[0], team[1], team[2], 0);
			return;
		}
		positionStatusBar(simpleStatusBarFrame, unit, alpha, lifeRatioRemaining,
				Math.min(1.0f, 2.0f - (lifeRatioRemaining * 2)), Math.min(1.0f, lifeRatioRemaining * 2), 0, 0);
	}

	/** Under the health bar, which is placed just before for the same unit. */
	void positionManaBar(final SimpleStatusBarFrame simpleStatusBarFrame, final RenderUnit unit,
			final float alpha) {
		if (!this.ui.unitView.unit(unit)) {
			simpleStatusBarFrame.setVisible(false);
			return;
		}
		positionStatusBar(simpleStatusBarFrame, unit, alpha, this.ui.unitView.manaRatio(), 0,
				olderHeroBar(unit) ? 0 : 0.68f, 1, BAR_HEIGHT);
	}

	/**
	 * Works out where the bars of a unit hang: above the middle of the unit, over the top of the model on the screen.
	 * Perspective leans the top of a tall building away from the screen's centre, so only the height is taken from the
	 * top.
	 */
	private void placeBarsOf(final RenderWidget unit) {
		MeleeUI.clickLocationTemp.set(unit.getX(), unit.getY(), unit.getZ());
		this.ui.war3MapViewer.worldScene.camera.worldToScreen(MeleeUI.screenCoordsVector, MeleeUI.clickLocationTemp);
		MeleeUI.screenCoordsVector.y = screenTop(unit);
		this.barsPlace.set(this.ui.uiViewport.unproject(MeleeUI.screenCoordsVector));
	}

	private void positionStatusBar(final SimpleStatusBarFrame simpleStatusBarFrame, final RenderWidget unit,
			final float alpha, final float ratio, final float red, final float green, final float blue,
			final float offsetY) {
		simpleStatusBarFrame.setVisible(true);
		final boolean older = olderHeroBar(unit);
		simpleStatusBarFrame.getBorderFrame().setColor(0f, 0f, 0f, alpha);
		simpleStatusBarFrame.getBarFrame().setColor(red, green, blue, alpha);
		// A building's bar is as wide as its selection circle; a unit's is wider than its circle.
		final UnitFrameView view = this.ui.unitView;
		final boolean isUnit = (unit instanceof RenderUnit) && view.unit((RenderUnit) unit);
		final boolean building = isUnit && view.isBuilding();
		final float widthPerSelectionScale = building ? 1.2f : 1.5f;
		final boolean heroBar = isUnit && view.isHeroForBar() && !older;
		final float width = heroBar ? heroBarWidth(this.ui.uiViewport.getMinWorldHeight()) : older ? olderHeroBarWidth()
				: worldBarWidth(unit.getSelectionScale() * widthPerSelectionScale,
						this.ui.uiViewport.getMinWorldHeight());
		// The bars stand on the top of the model with a small gap, the mana bar under the health bar; a hero's gold
		// frame reaches a pad further down.
		final boolean mana = isUnit && view.hasMana();
		final float lift = BAR_GAP + (BAR_HEIGHT / 2) + (heroBar ? HERO_FRAME_PAD : 0) + (mana ? BAR_HEIGHT : 0);
		simpleStatusBarFrame.place(this.ui.rootFrame, this.barsPlace.x, this.barsPlace.y - offsetY + lift, width,
				BAR_HEIGHT, ratio, this.ui.rootFrame, this.ui.uiViewport);
	}

	/** With the new hero bars off, a hero gets the plain health and mana bars, as wide as a Footman's, above its model. */
	private boolean olderHeroBar(final RenderWidget unit) {
		final UnitFrameView view = this.ui.unitView;
		return (unit instanceof RenderUnit) && view.unit((RenderUnit) unit) && view.isHeroForBar()
				&& !newHeroBars();
	}

	/**
	 * The screen height of the top of the unit's model: of the points that bound its standing pose, placed like the
	 * model, or else of its highest bind-pose vertex or its extent over the unit's position.
	 */
	private float screenTop(final RenderWidget unit) {
		final MdxComplexInstance instance = unit.getInstance();
		final MdxModel model = (MdxModel) instance.model;
		final Camera camera = this.ui.war3MapViewer.worldScene.camera;
		final float[] points = ModelTop.standingPoints(model, instance.sequence);
		if (points != null) {
			float top = Float.POSITIVE_INFINITY;
			for (int i = 0; i < points.length; i += 3) {
				this.topPoint.set(points[i], points[i + 1], points[i + 2]).mul(instance.worldMatrix);
				camera.worldToScreen(this.topScreen, this.topPoint);
				top = Math.min(top, this.topScreen.y);
			}
			return top;
		}
		this.topPoint.set(unit.getX(), unit.getY(), unit.getZ() + (bindTop(instance) * instance.worldScale.z));
		return camera.worldToScreen(this.topScreen, this.topPoint).y;
	}

	private float bindTop(final MdxComplexInstance instance) {
		final MdxModel model = (MdxModel) instance.model;
		Float top = this.modelTops.get(model);
		if (top == null) {
			float max = Float.NaN;
			for (final Geoset geoset : model.geosets) {
				final FloatBuffer vertices = geoset.pickVertices;
				if (vertices != null) {
					for (int i = 2; i < vertices.limit(); i += 3) {
						if (!(vertices.get(i) <= max)) {
							max = vertices.get(i);
						}
					}
				}
			}
			if (Float.isNaN(max)) {
				final Bounds bounds = instance.getBounds();
				if ((bounds == null) || (bounds.getBoundingBox() == null)) {
					return 0;
				}
				return bounds.getBoundingBox().max.z;
			}
			top = max;
			this.modelTops.put(model, top);
		}
		return top;
	}

	/** The plain hero bar is as wide as a Footman's bar, which is its selection circle scaled once, not by the hero's. */
	private float olderHeroBarWidth() {
		return worldBarWidth(this.ui.war3MapViewer.getSelectionCircleScaleFactor() * 1.5f,
				this.ui.uiViewport.getMinWorldHeight());
	}

	/**
	 * The width of a bar that stands over something in the world, in units of the interface. A unit of the interface is
	 * stretched with the window's height, as the world is, so a width that depends on the height the interface was
	 * designed for, and not on the window of the moment, keeps the bar's size against the unit in a window of any shape.
	 *
	 * @param size the width where the design is 1440 high
	 */
	static float worldBarWidth(final float size, final float designHeight) {
		return (size * designHeight) / 1440;
	}

	/** Every hero's bar is the same size: its whole frame, level box included, is a fixed share of the screen height. */
	static float heroBarWidth(final float designHeight) {
		return (designHeight * HERO_FRAME_HEIGHT_RATIO) - (2 * BAR_HEIGHT) - (2 * HERO_FRAME_PAD);
	}

	SimpleStatusBarFrame getHpBar() {
		final SimpleStatusBarFrame simpleStatusBarFrame;
		if (this.ui.hpBarFrameIndex >= this.ui.hpBarFrames.size()) {
			simpleStatusBarFrame = new SimpleStatusBarFrame("SmashHpBar" + this.ui.hpBarFrameIndex, worldBarLayer(),
					true, true, 3.0f);
			setBarTextures(simpleStatusBarFrame);
			worldBarLayer().add(simpleStatusBarFrame);
			this.ui.hpBarFrames.add(simpleStatusBarFrame);
		}
		else {
			simpleStatusBarFrame = this.ui.hpBarFrames.get(this.ui.hpBarFrameIndex);
		}
		this.ui.hpBarFrameIndex++;
		return simpleStatusBarFrame;
	}

	void setFrameTooltip(final UIFrame frame, final String key) {
		if (frame != null) {
			this.frameTooltips.put(frame, new String[] { key, key + "_UBER" });
		}
	}

	void setPointer(final float x) {
		this.pointerX = x;
	}

	void loadTooltip(final ClickableActionFrame mousedUIFrame) {
		showTooltip(mousedUIFrame.getToolTip(), mousedUIFrame.getInfoTip(), mousedUIFrame.getUberTip(),
				mousedUIFrame.getToolTipGoldCost(), mousedUIFrame.getToolTipLumberCost(),
				mousedUIFrame.getToolTipFoodCost(), mousedUIFrame.getToolTipManaCost(), mousedUIFrame);
	}

	/** The button under a resting mouse shows something else now, or is gone. */
	void reloadHoveredTooltip() {
		if (this.ui.mouseOverUIFrame instanceof ClickableActionFrame) {
			if (this.ui.mouseOverUIFrame.isVisibleOnScreen()) {
				loadTooltip((ClickableActionFrame) this.ui.mouseOverUIFrame);
			}
			else {
				this.ui.tooltipFrame.setVisible(false);
			}
		}
	}

	void loadFrameTooltip(final UIFrame frame) {
		final String[] keys = this.frameTooltips.get(frame);
		if (keys == null) {
			this.ui.tooltipFrame.setVisible(false);
			return;
		}
		showTooltip(KeyMarks.shown(decorated(keys[0])), null, decorated(keys[1]), 0, 0, 0, 0, frame);
	}

	/**
	 * The part of the console under the point that shows a tool tip without being a button: a resource of the
	 * resource bar (its text and, left of gold, lumber and food, the icon), the clock, and the damage, armor and
	 * hero attribute icons of the selected unit.
	 */
	int panelTipAt(final float x, final float y) {
		if ((this.ui.consoleUI == null) || !this.ui.consoleUI.isVisible()) {
			return -1;
		}
		if ((this.ui.resourceBar != null) && this.ui.resourceBar.isVisible()) {
			final StringFrame[] texts = { this.ui.resourceBarGoldText, this.ui.resourceBarLumberText,
					this.ui.resourceBarSupplyText, this.ui.resourceBarUpkeepText };
			for (int i = 0; i < texts.length; i++) {
				final Rectangle bounds = texts[i].getRenderBounds();
				final float left = bounds.x - (i == RESOURCE_UPKEEP ? 0
						: GameUI.convertX(this.ui.uiViewport, RESOURCE_BAR_ICON_WIDTH));
				if ((x >= left) && (x <= (bounds.x + bounds.width)) && (y >= bounds.y)
						&& (y <= (bounds.y + bounds.height))) {
					return i;
				}
			}
		}
		if (overClock(x, y)) {
			return TIME_OF_DAY;
		}
		if (this.ui.selectedUnit == null) {
			return -1;
		}
		if (contains(this.ui.attack1Icon, x, y)) {
			return ATTACK_ONE;
		}
		if (contains(this.ui.attack2Icon, x, y)) {
			return ATTACK_TWO;
		}
		if (contains(this.ui.armorIcon, x, y)) {
			return ARMOR;
		}
		if (contains(this.ui.heroInfoPanel, x, y)) {
			return HERO_ATTRIBUTES;
		}
		if (contains(this.ui.rankIcon, x, y)) {
			return RANK;
		}
		if (contains(this.ui.foodIcon, x, y)) {
			return FOOD;
		}
		return -1;
	}

	private boolean overClock(final float x, final float y) {
		if ((this.ui.timeIndicator == null) || !this.ui.timeIndicator.isVisibleOnScreen()
				|| !(this.ui.consoleUI instanceof AbstractRenderableFrame)) {
			return false;
		}
		final Rectangle console = ((AbstractRenderableFrame) this.ui.consoleUI).getRenderBounds();
		final float top = console.y + console.height;
		return (Math.abs(x - (console.x + (console.width / 2))) <= (GameUI.convertX(this.ui.uiViewport, CLOCK_WIDTH) / 2))
				&& (y <= top) && (y >= (top - GameUI.convertY(this.ui.uiViewport, CLOCK_HEIGHT)));
	}

	private static boolean contains(final UIFrame frame, final float x, final float y) {
		return (frame instanceof AbstractRenderableFrame) && frame.isVisibleOnScreen()
				&& ((AbstractRenderableFrame) frame).getRenderBounds()
						.contains(AbstractRenderableFrame.fromHudX(frame, x), AbstractRenderableFrame.fromHudY(frame, y));
	}

	/** Shows the tool tip of a part found by {@link #panelTipAt}; false when it has none now. */
	boolean loadPanelTip(final int tip) {
		final UiFrameSource source = this.ui.commands.frames();
		source.writer().setHoveredPanelTip(tip);
		source.inputsChanged();
		final UiFrameState state = this.ui.commands.frameState(false);
		if (!state.panelTipShown || (state.panelTipIndex != tip)) {
			return false;
		}
		UIFrame frame = null;
		if ((tip >= ATTACK_ONE) && (tip <= FOOD)) {
			final UIFrame[] frames = { this.ui.attack1Icon, this.ui.attack2Icon, this.ui.armorIcon,
					this.ui.heroInfoPanel, this.ui.rankIcon, this.ui.foodIcon };
			// The selection may have changed since the mouse came here, and its panel with it.
			frame = frames[tip - ATTACK_ONE];
			if ((this.ui.selectedUnit == null) || (frame == null) || !frame.isVisibleOnScreen()) {
				return false;
			}
		}
		final TooltipModel model = state.panelTip;
		showTooltip(model.title, model.extra, model.body, frame);
		return true;
	}

	private String decorated(final String key) {
		return this.ui.rootFrame.getTemplates().getDecoratedString(key);
	}

	private void showTooltip(final String toolTip, final String info, final String uberTip) {
		showTooltip(toolTip, info, uberTip, 0, 0, 0, 0, null);
	}

	private void showTooltip(final String toolTip, final String info, final String uberTip, final UIFrame frame) {
		showTooltip(toolTip, info, uberTip, 0, 0, 0, 0, frame);
	}

	/**
	 * Shows the console tool tip. The frame is the part pointed at: without the enhanced tool tips the box goes on
	 * it, and a tip with no frame then shows nothing.
	 */
	private void showTooltip(final String toolTip, final String info, final String uberTip, final int goldCost,
			final int lumberCost, final int foodCost, final int manaCost, final UIFrame frame) {
		final boolean enhanced = GameOptions.get().isEnhancedTooltips();
		// A finger carrying an item passes over buttons on its way; their tips would only cover the drop point.
		final boolean fingerCarriesItem = VirtualCursor.isFingerInput() && (this.ui.draggingItem != null);
		if ((toolTip == null) || (uberTip == null) || (!enhanced && !(frame instanceof AbstractRenderableFrame))
				|| fingerCarriesItem) {
			this.ui.tooltipFrame.setVisible(false);
			return;
		}
		final String shownUberTip = enhanced ? uberTip : requirementLines(uberTip);
		final float wrapWidth = GameUI.convertX(this.ui.uiViewport, enhanced ? TEXT_WRAP_WIDTH : SIMPLE_TEXT_WRAP_WIDTH);
		this.tooltipInfoText.setWidth(wrapWidth);
		this.tooltipUberTipText.setWidth(wrapWidth);
		this.ui.rootFrame.setText(this.tooltipUberTipText, shownUberTip);
		int resourceIndex = 0;
		if (goldCost != 0) {
			this.tooltipResourceFrames[resourceIndex].setVisible(true);
			this.tooltipResourceIconFrames[resourceIndex].setTexture("ToolTipGoldIcon", this.ui.rootFrame);
			this.ui.rootFrame.setText(this.tooltipResourceTextFrames[resourceIndex], Integer.toString(goldCost));
			resourceIndex++;
		}
		if (lumberCost != 0) {
			this.tooltipResourceFrames[resourceIndex].setVisible(true);
			this.tooltipResourceIconFrames[resourceIndex].setTexture("ToolTipLumberIcon", this.ui.rootFrame);
			this.ui.rootFrame.setText(this.tooltipResourceTextFrames[resourceIndex], Integer.toString(lumberCost));
			resourceIndex++;
		}
		if (foodCost != 0) {
			this.tooltipResourceFrames[resourceIndex].setVisible(true);
			this.tooltipResourceIconFrames[resourceIndex].setTexture("ToolTipSupplyIcon", this.ui.rootFrame);
			this.ui.rootFrame.setText(this.tooltipResourceTextFrames[resourceIndex], Integer.toString(foodCost));
			resourceIndex++;
		}
		if (manaCost != 0) {
			this.tooltipResourceFrames[resourceIndex].setVisible(true);
			this.tooltipResourceIconFrames[resourceIndex].setTexture("ToolTipManaIcon", this.ui.rootFrame);
			this.ui.rootFrame.setText(this.tooltipResourceTextFrames[resourceIndex], Integer.toString(manaCost));
			resourceIndex++;
		}
		for (int i = resourceIndex; i < this.tooltipResourceFrames.length; i++) {
			this.tooltipResourceFrames[i].setVisible(false);
		}
		final boolean hasInfo = (info != null) && !info.isEmpty() && (resourceIndex == 0);
		final boolean hasUberTip = !shownUberTip.isEmpty();
		this.ui.rootFrame.setText(this.tooltipInfoText, hasInfo ? info : "");
		this.tooltipInfoText.setVisible(hasInfo);
		this.tooltipUberTipText.setVisible(hasUberTip);
		float gapsHeight;
		if (hasInfo) {
			this.tooltipUberTipText.addSetPoint(this.uberTipBelowInfoSetPoint);
			gapsHeight = GAP_BELOW_NAME + (hasUberTip ? GAP_BELOW_INFO : 0);
		}
		else if (resourceIndex != 0) {
			this.tooltipUberTipText.addSetPoint(this.uberTipWithResourcesSetPoint);
			gapsHeight = COSTS_ROW + (hasUberTip ? GAP_BELOW_NAME : 0);
		}
		else {
			this.tooltipUberTipText.addSetPoint(this.uberTipNoResourcesSetPoint);
			gapsHeight = hasUberTip ? GAP_BELOW_NAME : 0;
		}
		// A touch screen has no keyboard: the gold key marks of the names go.
		this.tooltipText.setWidth(0);
		this.ui.rootFrame.setText(this.tooltipText,
				TouchInputRouter.isActive() ? HOTKEY_MARK.matcher(toolTip).replaceAll("") : toolTip);
		final float insets = 2 * GameUI.convertX(this.ui.uiViewport, TOOLTIP_INSET);
		final float widestName = roomBesideConsole() - insets;
		if (this.tooltipText.getPredictedViewportWidth() > widestName) {
			this.tooltipText.setWidth(widestName);
			this.tooltipText.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
		}
		this.ui.tooltipFrame.setHeight(this.tooltipText.getPredictedViewportHeight()
				+ (hasInfo ? this.tooltipInfoText.getPredictedViewportHeight() : 0)
				+ (hasUberTip ? this.tooltipUberTipText.getPredictedViewportHeight() : 0)
				+ GameUI.convertY(this.ui.uiViewport, TEXT_TOP + gapsHeight + TEXT_BOTTOM));
		float width = this.tooltipText.getPredictedViewportWidth() + insets;
		if (enhanced) {
			width = Math.max(width, GameUI.convertX(this.ui.uiViewport, TOOLTIP_WIDTH));
		}
		else {
			if (hasInfo) {
				width = Math.max(width, this.tooltipInfoText.getPredictedViewportWidth() + insets);
			}
			if (hasUberTip) {
				width = Math.max(width, this.tooltipUberTipText.getPredictedViewportWidth() + insets);
			}
		}
		final AbstractRenderableFrame box = (AbstractRenderableFrame) this.ui.tooltipFrame;
		box.setWidth(width);
		box.clearFramePointAssignments();
		box.addAnchor(new AnchorDefinition(FramePoint.BOTTOMRIGHT, GameUI.convertX(this.ui.uiViewport, TOOLTIP_RIGHT),
				bottomFor(box.getAssignedHeight(), GameUI.convertY(this.ui.uiViewport, TOOLTIP_BOTTOM))));
		box.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
		if (!enhanced) {
			if (resourceIndex != 0) {
				final Rectangle lastCost = this.tooltipResourceTextFrames[resourceIndex - 1].getRenderBounds();
				width = Math.max(width, (lastCost.x + lastCost.width) - this.tooltipText.getRenderBounds().x + insets);
				box.setWidth(width);
			}
			final Rectangle console = this.ui.rootFrame.getRenderBounds();
			final Rectangle over = ((AbstractRenderableFrame) frame).getRenderBounds();
			final float left = Math.min(this.pointerX + GameUI.convertX(this.ui.uiViewport, SIMPLE_TIP_RIGHT_OF_POINTER),
					(console.x + console.width) - width);
			box.clearFramePointAssignments();
			final float bottom = (over.y + over.height + GameUI.convertY(this.ui.uiViewport, SIMPLE_TIP_OVER_FRAME))
					- console.y;
			box.addAnchor(new AnchorDefinition(FramePoint.BOTTOMLEFT, left - console.x,
					bottomFor(box.getAssignedHeight(), bottom)));
			box.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
		}
		this.ui.tooltipFrame.setVisible(true);
	}

	/** From the left edge of the screen to the right end of the console, where the box ends. */
	private float roomBesideConsole() {
		final Rectangle console = this.ui.rootFrame.getRenderBounds();
		final float screenLeft = (this.ui.uiViewport.getMinWorldWidth() - this.ui.uiViewport.getWorldWidth()) / 2;
		return (console.x + console.width) - screenLeft;
	}

	/** The box stands at its usual height, and one too high for the room above it goes lower. */
	private float bottomFor(final float height, final float usual) {
		final float world = this.ui.uiViewport.getWorldHeight();
		// A screen narrower than the design shows some more over and under it.
		final float top = (Math.min(this.ui.uiViewport.getMinWorldHeight(), world) + world) / 2;
		return Math.max(0, Math.min(usual, top - height));
	}

	/** The requirement lines the command card puts before a description; they stay without the enhanced tool tips. */
	private String requirementLines(final String uberTip) {
		final int end = uberTip.indexOf("|n|r");
		if ((end < 0) || !uberTip.startsWith(decorated("REQUIRESTOOLTIP"))) {
			return "";
		}
		return uberTip.substring(0, end);
	}
}
