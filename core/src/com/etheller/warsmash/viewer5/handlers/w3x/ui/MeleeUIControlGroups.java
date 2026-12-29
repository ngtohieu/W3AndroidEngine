package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.LongMap;
import com.badlogic.gdx.utils.TimeUtils;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.etheller.warsmash.input.touch.TouchHudGeometry;
import com.etheller.warsmash.input.touch.TouchHudLayout;
import com.etheller.warsmash.input.touch.TouchHudLayout.Element;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.datamodel.Vector4Definition;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleStatusBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.SingleStringFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UnitDetailsModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.MultiSelectionIconListener;

/**
 * The shortcuts to the player's own units: control groups, the hero bar and the idle
 * worker button.
 */
final class MeleeUIControlGroups {
	// Hero buttons down the left edge of the console, below the upper button bar, in 4:3 interface units.
	private static final int HERO_BAR_SIZE = TouchHudGeometry.HERO_BAR_SIZE;
	/** F1 to F3 select the first three heroes of the bar. */
	static final int HERO_HOTKEYS = 3;
	private static final long IDLE_WORKER_HOLD_MILLIS = 500;
	// Measured on 1.29: the skill point badge shows 0.32 of the button wide (its art has a clear margin), in the
	// button's bottom right corner.
	private static final float HERO_POINTS_OVERLAY_RATIO = 0.44f;
	private static final float HERO_POINTS_FONT_RATIO = 0.36f;
	// Measured on 1.29: a hurt hero's button turns red three times, for half a second each second, and its minimap
	// mark flashes red five times, every 0.635 s; a hit while it flashes does not start it again.
	private static final long HERO_ALERT_MILLIS = 2900;
	private static final long HERO_ALERT_BUTTON_PERIOD = 1000;
	private static final long HERO_ALERT_BUTTON_START = 100;
	private static final long HERO_ALERT_BUTTON_END = 600;
	private static final long HERO_ALERT_MINIMAP_PERIOD = 635;
	private static final long HERO_ALERT_MINIMAP_SHOWN = 300;
	// The red button keeps its red channel and a quarter of the others.
	private static final float HERO_ALERT_TINT = 0.25f;
	/** When the alert of a hero began, by its handle and serial: a handle is given again to a later unit. */
	private final LongMap<Long> heroAlertStarts = new LongMap<>();
	private final HeroBarIcon[] heroBarIcons = new HeroBarIcon[HERO_BAR_SIZE];
	/** The unit of each hero bar slot, 0 for a slot kept but empty. */
	private final int[] heroBarHandles = new int[HERO_BAR_SIZE];
	private int heroBarCount;
	private int[] shownIdleWorkers = new int[0];
	// Calibration: the original's default count is not measured; three is the usual hero limit of a player.
	private int reservedLocalHeroButtons = 3;
	private int lastHeroBarPressed = -1;
	private int idleWorkerCycle;
	private long idleWorkerPressMillis;
	private long lastHeroBarPressMillis;
	private static final int CONTROL_GROUP_COUNT = 10;
	private static final long CONTROL_GROUP_DOUBLE_PRESS_MILLIS = 400;
	private int lastControlGroupPressed = -1;
	private ControlGroupBar controlGroupBar;
	private float heroBarScale = 1;
	/** How far the hero buttons stand lower than the layout has them, to keep under the Hero Arena bar. */
	private float heroBarArenaDrop;
	private static final float MIN_HERO_FIT = 0.6f;

	private int heroBarFirstShown = -1;
	/** The places of the column that heroes take: a larger interface has less height for them. */
	private int heroBarPlaces;
	private final float[] arenaScreen = new float[HudScreen.SIZE];
	private final float[] arenaUsual = new float[4];
	private final float[] arenaColumn = new float[4];
	private SimpleFrame idleWorkerHolder;
	private float idleWorkerScale = 1;
	private long lastControlGroupPressMillis;

	private int lastTownHallHandleId = -1;

	final MeleeUI ui;

	MeleeUIControlGroups(final MeleeUI ui) {
		this.ui = ui;
	}

	public void setReservedLocalHeroButtons(final int reserved) {
		this.reservedLocalHeroButtons = Math.max(0, reserved);
	}

	int reservedLocalHeroButtons() {
		return this.reservedLocalHeroButtons;
	}

	public void assignControlGroup(final int group, final boolean add) {
		SimThreadGuard.assertSim();
		while (this.ui.controlGroups.size() < CONTROL_GROUP_COUNT) {
			this.ui.controlGroups.add(new ArrayList<>());
		}
		final List<RenderUnit> members = this.ui.controlGroups.get(group);
		if (!add) {
			members.clear();
		}
		for (final RenderUnit unit : this.ui.selectedUnits) {
			if (!members.contains(unit)
					&& (unit.getSimulationUnit().getPlayerIndex() == this.ui.war3MapViewer.getLocalPlayerIndex())) {
				members.add(unit);
			}
		}
	}

	/** With a dialog on the screen the hero buttons darken like the world behind them. */
	void renderDialogDim(final SpriteBatch batch, final Texture black, final float alpha) {
		batch.setColor(1, 1, 1, alpha);
		for (final HeroBarIcon icon : this.heroBarIcons) {
			if ((icon != null) && icon.isVisible()) {
				final Rectangle bounds = icon.getRenderBounds();
				batch.draw(black, bounds.x, bounds.y, bounds.width, bounds.height);
			}
		}
		final HeroBarIcon idle = this.ui.idleWorkerIcon;
		if ((idle != null) && idle.isVisibleOnScreen()) {
			final Rectangle bounds = idle.getRenderBounds();
			batch.draw(black, bounds.x, bounds.y, bounds.width, bounds.height);
		}
		batch.setColor(1, 1, 1, 1);
	}

	/** @return the rectangle round the hero buttons on the screen, in {@code out}; null with none shown */
	Rectangle heroButtonsBounds(final Rectangle out) {
		boolean any = false;
		for (final HeroBarIcon icon : this.heroBarIcons) {
			if ((icon != null) && icon.isVisible()) {
				if (any) {
					out.merge(icon.getRenderBounds());
				}
				else {
					out.set(icon.getRenderBounds());
					any = true;
				}
			}
		}
		return any ? out : null;
	}

	/** The shown button of the hero, or null. */
	HeroBarIcon getHeroBarIconOf(final int handle) {
		for (int i = 0; i < HERO_BAR_SIZE; i++) {
			if ((this.heroBarHandles[i] == handle) && this.heroBarIcons[i].isVisible()) {
				return this.heroBarIcons[i];
			}
		}
		return null;
	}

	HeroBarIcon getHeroBarIcon(final int index) {
		return (index >= 0) && (index < HERO_BAR_SIZE) ? this.heroBarIcons[index] : null;
	}

	SimpleFrame getIdleWorkerHolder() {
		return this.idleWorkerHolder;
	}

	void createHeroBar() {
		final SimpleFrame heroBar = (SimpleFrame) this.ui.rootFrame.createSimpleFrame("SmashHeroBar", this.ui.rootFrame,
				0);
		this.ui.heroBar = heroBar;
		final MultiSelectionIconListener listener = new MultiSelectionIconListener() {
			@Override
			public void multiSelectIconClicked(final int index) {
				heroBarClicked(index);
			}

			@Override
			public void multiSelectIconPress(final int index) {
			}

			@Override
			public void multiSelectIconRelease(final int index) {
			}
		};
		final float size = GameUI.convertY(this.ui.uiViewport, TouchHudGeometry.HERO_BUTTON_SIZE);
		final BitmapFont pointsFont = this.ui.rootFrame.generateFont(TouchHudGeometry.HERO_BUTTON_SIZE * HERO_POINTS_FONT_RATIO);
		final String glowModel = this.ui.rootFrame.hasSkinField("HeroBarPointModel")
				? this.ui.rootFrame.getSkinField("HeroBarPointModel")
				: null;
		for (int i = 0; i < HERO_BAR_SIZE; i++) {
			final HeroBarIcon icon = new HeroBarIcon("SmashHeroButton", heroBar, listener, i);
			final TextureFrame iconTexture = new TextureFrame("SmashHeroButtonBackdrop", icon, false,
					new Vector4Definition(0, 1, 0, 1));
			final SimpleStatusBarFrame hpBar = new SimpleStatusBarFrame("SmashHeroHpBar" + i, heroBar, true, true,
					3.0f);
			hpBar.getBarFrame().setTexture("SimpleHpBarConsole", this.ui.rootFrame);
			hpBar.getBorderFrame().setTexture("Textures\\Black32.blp", this.ui.rootFrame);
			hpBar.setWidth(size);
			hpBar.setHeight(size * MultiSelectionIcon.HP_BAR_HEIGHT_RATIO);
			hpBar.addSetPoint(new SetPoint(FramePoint.TOP, iconTexture, FramePoint.BOTTOM, 0,
					-size * MultiSelectionIcon.HP_BAR_SPACING_RATIO));
			final SimpleStatusBarFrame manaBar = new SimpleStatusBarFrame("SmashHeroManaBar" + i, heroBar, true, true,
					3.0f);
			manaBar.getBarFrame().setTexture("SimpleManaBarConsole", this.ui.rootFrame);
			manaBar.getBorderFrame().setTexture("Textures\\Black32.blp", this.ui.rootFrame);
			manaBar.setWidth(size);
			manaBar.setHeight(size * MultiSelectionIcon.HP_BAR_HEIGHT_RATIO);
			manaBar.addSetPoint(new SetPoint(FramePoint.TOP, hpBar, FramePoint.BOTTOM, 0,
					-size * MultiSelectionIcon.HP_BAR_SPACING_RATIO));
			manaBar.getBarFrame().setColor(0f, 0f, 1f, 1f);
			icon.set(iconTexture, hpBar, manaBar);
			iconTexture.addSetPoint(new SetPoint(FramePoint.CENTER, icon, FramePoint.CENTER, 0, 0));
			icon.setWidth(size);
			icon.setHeight(size);
			iconTexture.setWidth(size);
			iconTexture.setHeight(size);
			final TextureFrame pointsOverlay = new TextureFrame("SmashHeroButtonNumberOverlay" + i, icon, true, null);
			pointsOverlay.addSetPoint(new SetPoint(FramePoint.BOTTOMRIGHT, iconTexture, FramePoint.BOTTOMRIGHT, 0, 0));
			pointsOverlay.setWidth(size * HERO_POINTS_OVERLAY_RATIO);
			pointsOverlay.setHeight(size * HERO_POINTS_OVERLAY_RATIO);
			pointsOverlay.setTexture("CommandButtonNumberOverlay", this.ui.rootFrame);
			final SingleStringFrame pointsText = new SingleStringFrame("SmashHeroButtonNumberOverlayText" + i,
					pointsOverlay, Color.WHITE, TextJustify.CENTER, TextJustify.MIDDLE, pointsFont);
			pointsText.setSetAllPoints(true);
			SpriteFrame pointsGlow = null;
			if (glowModel != null) {
				pointsGlow = (SpriteFrame) this.ui.rootFrame.createFrameByType("SPRITE", "SmashHeroButtonGlow" + i,
						heroBar, "", 0);
				pointsGlow.addSetPoint(new SetPoint(FramePoint.CENTER, iconTexture, FramePoint.CENTER, 0, 0));
				this.ui.rootFrame.setSpriteFrameModel(pointsGlow, glowModel);
				pointsGlow.setWidth(size);
				pointsGlow.setHeight(size);
				// Behind the 2D interface, as in the original: the button covers the inner half of the glow.
				pointsGlow.setZDepth(-1.0f);
				pointsGlow.setVisible(false);
			}
			icon.setSkillPointFrames(pointsOverlay, pointsText, pointsGlow);
			pointsOverlay.setVisible(false);
			pointsText.setVisible(false);
			heroBar.add(icon);
			if (pointsGlow != null) {
				heroBar.add(pointsGlow);
			}
			icon.setVisible(false);
			this.heroBarIcons[i] = icon;
		}
		// A script hides or moves the button by its holder, whatever the number of idle workers shows.
		this.idleWorkerHolder = new SimpleFrame("SmashIdleWorkerHolder", heroBar);
		this.idleWorkerHolder.setWidth(size);
		this.idleWorkerHolder.setHeight(size);
		heroBar.add(this.idleWorkerHolder);
		this.ui.idleWorkerIcon = createIdleWorkerButton(this.idleWorkerHolder, size, pointsFont);
		this.ui.idleWorkerIcon.addSetPoint(
				new SetPoint(FramePoint.BOTTOMLEFT, this.idleWorkerHolder, FramePoint.BOTTOMLEFT, 0, 0));
		anchorHeroBar();
	}

	private HeroBarIcon createIdleWorkerButton(final SimpleFrame parent, final float size,
			final BitmapFont countFont) {
		final MultiSelectionIconListener listener = new MultiSelectionIconListener() {
			@Override
			public void multiSelectIconClicked(final int index) {
				final long heldMillis = TimeUtils.millis() - MeleeUIControlGroups.this.idleWorkerPressMillis;
				idleWorkerClicked(heldMillis >= IDLE_WORKER_HOLD_MILLIS);
			}

			@Override
			public void multiSelectIconPress(final int index) {
				MeleeUIControlGroups.this.idleWorkerPressMillis = TimeUtils.millis();
			}

			@Override
			public void multiSelectIconRelease(final int index) {
			}
		};
		final HeroBarIcon icon = new HeroBarIcon("SmashIdleWorkerButton", parent, listener, 0);
		final TextureFrame iconTexture = new TextureFrame("SmashIdleWorkerBackdrop", icon, false,
				new Vector4Definition(0, 1, 0, 1));
		final SimpleStatusBarFrame hpBar = new SimpleStatusBarFrame("SmashIdleWorkerHpBar", parent, true, true, 3.0f);
		final SimpleStatusBarFrame manaBar = new SimpleStatusBarFrame("SmashIdleWorkerManaBar", parent, true, true,
				3.0f);
		hpBar.setVisible(false);
		manaBar.setVisible(false);
		icon.set(iconTexture, hpBar, manaBar);
		iconTexture.addSetPoint(new SetPoint(FramePoint.CENTER, icon, FramePoint.CENTER, 0, 0));
		icon.setWidth(size);
		icon.setHeight(size);
		iconTexture.setWidth(size);
		iconTexture.setHeight(size);
		iconTexture.setTexture(this.ui.rootFrame.loadTexture(this.ui.rootFrame.getSkinField("IdlePeon")));
		// The count of idle workers, on the number overlay of the hero buttons (1.29).
		final TextureFrame countOverlay = new TextureFrame("SmashIdleWorkerNumberOverlay", icon, true, null);
		countOverlay.addSetPoint(new SetPoint(FramePoint.BOTTOMRIGHT, iconTexture, FramePoint.BOTTOMRIGHT, 0, 0));
		countOverlay.setWidth(size * HERO_POINTS_OVERLAY_RATIO);
		countOverlay.setHeight(size * HERO_POINTS_OVERLAY_RATIO);
		countOverlay.setTexture("CommandButtonNumberOverlay", this.ui.rootFrame);
		final SingleStringFrame countText = new SingleStringFrame("SmashIdleWorkerNumberOverlayText", countOverlay,
				Color.WHITE, TextJustify.CENTER, TextJustify.MIDDLE, countFont);
		countText.setSetAllPoints(true);
		icon.setSkillPointFrames(countOverlay, countText, null);
		countOverlay.setVisible(false);
		countText.setVisible(false);
		icon.setToolTip(this.ui.rootFrame.getTemplates().getDecoratedString("IDLE_PEON"));
		icon.setInfoTip(this.ui.rootFrame.getTemplates().getDecoratedString("IDLE_PEON_DESC"));
		icon.setUberTip("");
		parent.add(icon);
		icon.setVisible(false);
		return icon;
	}

	/**
	 * Hero buttons and the idle worker button sit at the real left screen edge, as in the original game, not at the
	 * left edge of the centered 4:3 area the console is laid out in, unless the touch layout has moved or mirrored
	 * them; called again when the window is resized or the layout changes.
	 */
	void anchorHeroBar() {
		final float[] screen = new float[HudScreen.SIZE];
		HudScreen.bounds(this.ui.uiViewport, this.ui.war3MapViewer.isPackageInterface(), screen);
		final TouchHudLayout layout = TouchHudLayout.effective();
		final float[] usual = new float[4];
		final float[] bar = new float[4];
		TouchHudGeometry.usual(Element.HEROES, screen[7], screen[8], screen[2], usual);
		layout.place(Element.HEROES, usual, screen[7], screen[8], screen[3], screen[4], bar);
		final float[] idle = new float[4];
		TouchHudGeometry.usual(Element.IDLE, screen[7], screen[8], screen[2], usual);
		layout.place(Element.IDLE, usual, screen[7], screen[8], screen[3], screen[4], idle);
		final float[] frame = new float[2];
		if (this.ui.arenaMinimapFrame(frame) && (idle[0] < frame[0]) && (idle[1] < frame[1])) {
			// The Hero Arena console's minimap stands in the corner the button usually does.
			idle[1] = frame[1] + TouchHudGeometry.GROUP_GAP;
		}
		final float barScale = layout.scale(Element.HEROES)
				* fitOverIdleWorker(layout, bar[1] + bar[3], idle[1] + idle[3] + TouchHudGeometry.GROUP_GAP);
		final boolean resizeBar = barScale != this.heroBarScale;
		this.heroBarScale = barScale;
		final float step = TouchHudGeometry.HERO_BUTTON_STEP * barScale;
		this.heroBarArenaDrop = arenaDrop(bar[1] + bar[3], step);
		for (int i = 0; i < HERO_BAR_SIZE; i++) {
			final HeroBarIcon icon = this.heroBarIcons[i];
			if (icon == null) {
				continue;
			}
			if (resizeBar) {
				resizeButton(icon, GameUI.convertY(this.ui.uiViewport, TouchHudGeometry.HERO_BUTTON_SIZE * barScale));
			}
			icon.clearFramePointAssignments();
			icon.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.ui.consoleUI, FramePoint.TOPLEFT,
					GameUI.convertX(this.ui.uiViewport, bar[0]),
					-GameUI.convertY(this.ui.uiViewport,
							(screen[2] - (bar[1] + bar[3])) + (i * step) + this.heroBarArenaDrop)));
		}
		if (this.ui.idleWorkerIcon != null) {
			final float idleScale = layout.scale(Element.IDLE);
			if (idleScale != this.idleWorkerScale) {
				this.idleWorkerScale = idleScale;
				final float idleSize = GameUI.convertY(this.ui.uiViewport, TouchHudGeometry.HERO_BUTTON_SIZE * idleScale);
				resizeButton(this.ui.idleWorkerIcon, idleSize);
				this.idleWorkerHolder.setWidth(idleSize);
				this.idleWorkerHolder.setHeight(idleSize);
			}
			this.idleWorkerHolder.clearFramePointAssignments();
			this.idleWorkerHolder.addSetPoint(new SetPoint(FramePoint.BOTTOMLEFT, this.ui.consoleUI,
					FramePoint.BOTTOMLEFT, GameUI.convertX(this.ui.uiViewport, idle[0]),
					GameUI.convertY(this.ui.uiViewport, idle[1])));
		}
	}

	/**
	 * How much smaller the hero buttons are where there is no room for all of them above the idle worker button: from
	 * the seventh on, and with a larger interface earlier. A column or a button that the player has moved stays as it was put.
	 */
	private float fitOverIdleWorker(final TouchHudLayout layout, final float top, final float bottom) {
		if (!layout.isUsual(Element.HEROES) || !layout.isUsual(Element.IDLE)) {
			return 1;
		}
		final float fit = TouchHudGeometry.heroFit(top - bottom, this.heroBarPlaces);
		final float limit = this.heroBarFirstShown < 0 ? Float.NaN : arenaLimit();
		if (Float.isNaN(limit)) {
			return fit;
		}
		// The first shown button may hang under the Hero Arena bar instead of from its place in the column.
		final float underBar = Math.min(fit, fitUnder(designY(this.ui.arenaBarBottom()), bottom));
		// Under a very low board they overlap it rather than become too small to touch.
		return Math.max(Math.min(MIN_HERO_FIT, underBar), Math.min(fit, fitUnder(limit, bottom)));
	}

	private float fitUnder(final float limit, final float bottom) {
		return TouchHudGeometry.heroFit(limit - TouchHudGeometry.GROUP_GAP - bottom,
				this.heroBarPlaces - this.heroBarFirstShown);
	}

	/** Lays out the hero buttons and the idle worker button again after their frames were moved. */
	void positionHeroBar() {
		for (final HeroBarIcon icon : this.heroBarIcons) {
			if (icon != null) {
				icon.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
			}
		}
		if (this.ui.idleWorkerIcon != null) {
			this.idleWorkerHolder.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
		}
	}

	/** Gives a hero or idle worker button, its bars and its marks the size, so a resized button keeps its look. */
	private void resizeButton(final HeroBarIcon icon, final float size) {
		icon.setWidth(size);
		icon.setHeight(size);
		icon.getIconFrame().setWidth(size);
		icon.getIconFrame().setHeight(size);
		final SimpleStatusBarFrame hp = icon.getHpBarFrame();
		final SimpleStatusBarFrame mana = icon.getManaBarFrame();
		if ((hp != null) && (icon != this.ui.idleWorkerIcon)) {
			hp.setWidth(size);
			hp.setHeight(size * MultiSelectionIcon.HP_BAR_HEIGHT_RATIO);
			hp.clearFramePointAssignments();
			hp.addSetPoint(new SetPoint(FramePoint.TOP, icon.getIconFrame(), FramePoint.BOTTOM, 0,
					-size * MultiSelectionIcon.HP_BAR_SPACING_RATIO));
			mana.setWidth(size);
			mana.setHeight(size * MultiSelectionIcon.HP_BAR_HEIGHT_RATIO);
			mana.clearFramePointAssignments();
			mana.addSetPoint(new SetPoint(FramePoint.TOP, hp, FramePoint.BOTTOM, 0,
					-size * MultiSelectionIcon.HP_BAR_SPACING_RATIO));
		}
		final UIFrame overlay = icon.getPointsOverlay();
		if (overlay != null) {
			overlay.setWidth(size * HERO_POINTS_OVERLAY_RATIO);
			overlay.setHeight(size * HERO_POINTS_OVERLAY_RATIO);
		}
		final SpriteFrame glow = icon.getPointsGlow();
		if (glow != null) {
			glow.setWidth(size);
			glow.setHeight(size);
		}
	}

	/**
	 * An enemy hurt the unit: a hero of the bar starts its alert. Said where the simulation is, which is where the unit
	 * is read; the bar's own state is only changed by the interface.
	 */
	void unitAttacked(final CUnit unit, final CUnit attacker) {
		if (!unit.isHero() || unit.isIllusion() || (attacker == null) || (attacker.getPlayerIndex() == unit.getPlayerIndex())) {
			return;
		}
		final CPlayer owner = this.ui.war3MapViewer.simulation.getPlayer(unit.getPlayerIndex());
		final int localPlayerIndex = this.ui.localPlayer.getId();
		if (owner.hasAlliance(attacker.getPlayerIndex(), CAllianceType.PASSIVE)
				|| ((owner.getId() != localPlayerIndex)
						&& !owner.hasAlliance(localPlayerIndex, CAllianceType.SHARED_CONTROL))) {
			return;
		}
		final long hero = heroKey(unit.getHandleId(), unit.getCreationSerial());
		this.ui.afterSimulation(() -> startHeroAlert(hero, TimeUtils.millis()));
	}

	/** An alert under way goes on; the bar never asks again for the ones that are over of heroes it no longer shows. */
	void startHeroAlert(final long hero, final long now) {
		for (final LongMap.Values<Long> starts = this.heroAlertStarts.values(); starts.hasNext();) {
			if ((now - starts.next()) >= HERO_ALERT_MILLIS) {
				starts.remove();
			}
		}
		if (!this.heroAlertStarts.containsKey(hero)) {
			this.heroAlertStarts.put(hero, now);
		}
	}

	static long heroKey(final int handle, final int serial) {
		return ((long) handle << 32) | (serial & 0xFFFFFFFFL);
	}

	private long heroAlertTime(final long hero, final long now) {
		if (this.heroAlertStarts.isEmpty()) {
			return -1;
		}
		final Long start = this.heroAlertStarts.get(hero);
		if (start == null) {
			return -1;
		}
		final long elapsed = now - start;
		if ((elapsed >= HERO_ALERT_MILLIS) || isHeroDead(hero)) {
			this.heroAlertStarts.remove(hero);
			return -1;
		}
		return elapsed;
	}

	/** Whether the hero is dead in the frame; a hero the frame does not list counts as not dead. */
	private boolean isHeroDead(final long hero) {
		final UiFrameState state = this.ui.commands.frameState(false);
		for (int i = 0; i < state.heroCount; i++) {
			final UnitDetailsModel details = state.heroDetails[i];
			if ((state.heroes[i] != 0) && (heroKey(state.heroes[i], details.unitSerial) == hero)) {
				return details.dead;
			}
		}
		return false;
	}

	boolean isHeroAlertMinimapShown(final CUnit hero) {
		final long elapsed = heroAlertTime(heroKey(hero.getHandleId(), hero.getCreationSerial()), TimeUtils.millis());
		return (elapsed >= 0) && ((elapsed % HERO_ALERT_MINIMAP_PERIOD) < HERO_ALERT_MINIMAP_SHOWN);
	}

	private boolean isHeroAlertButtonShown(final long hero, final long now) {
		final long elapsed = heroAlertTime(hero, now);
		if (elapsed < 0) {
			return false;
		}
		final long phase = elapsed % HERO_ALERT_BUTTON_PERIOD;
		return (phase >= HERO_ALERT_BUTTON_START) && (phase < HERO_ALERT_BUTTON_END);
	}

	void updateHeroBar() {
		final UiFrameState state = this.ui.commands.frameState(false);
		this.heroBarCount = Math.min(state.heroCount, HERO_BAR_SIZE);
		final long now = TimeUtils.millis();
		// Under the Hero Arena scheme the hero the team bar shows for the player has its button there; the player's
		// other heroes keep theirs, so a second hero or the copies of one can be picked as well.
		final int onArenaBar = this.ui.arenaBarActive() ? this.ui.arenaBarOwnHero() : 0;
		final boolean barShown = this.ui.heroBar.isVisible();
		int firstShown = -1;
		int places = 0;
		for (int i = 0; i < HERO_BAR_SIZE; i++) {
			final HeroBarIcon icon = this.heroBarIcons[i];
			final boolean used = (i < this.heroBarCount) && (state.heroes[i] != 0) && (state.heroes[i] != onArenaBar);
			this.heroBarHandles[i] = used ? state.heroes[i] : 0;
			if (used && (firstShown < 0)) {
				firstShown = i;
			}
			if (used) {
				places = i + 1;
			}
			if (icon.isVisible() != used) {
				icon.setVisible(used);
			}
			if (used) {
				final UnitDetailsModel hero = state.heroDetails[i];
				icon.setTexture(hero.iconPath == null ? null
						: hero.dead ? this.ui.commands.iconDisabled(hero.iconPath) : this.ui.commands.icon(hero.iconPath));
				if (isHeroAlertButtonShown(heroKey(hero.unitHandle, hero.unitSerial), now)) {
					icon.setIconColor(1f, HERO_ALERT_TINT, HERO_ALERT_TINT, 1f);
				}
				else {
					icon.setIconColor(1f, 1f, 1f, 1f);
				}
				// Measured on 1.29: a dead hero's button shows no skill points.
				icon.setSkillPoints(hero.dead ? 0 : hero.skillPoints, barShown);
				icon.setHero(i, hero, this.ui.rootFrame.getTemplates());
				icon.setLifeRatioRemaining(hero.dead ? 0 : hero.hp / hero.maxHp);
				// Measured on 1.29: a dead hero's button has no bars.
				icon.setLifeBarVisible(!hero.dead);
				final boolean useManaBar = (hero.maxMana > 0) && !hero.dead;
				icon.setManaBarVisible(useManaBar);
				if (useManaBar) {
					icon.setManaRatioRemaining(hero.dead ? 0 : hero.mana / hero.maxMana);
				}
			}
			else {
				icon.setSkillPoints(0, barShown);
			}
		}
		if (places != this.heroBarPlaces) {
			// At the usual size all but the last place fit, and buttons a script has moved stay where it put them.
			final boolean sizeMayChange = this.ui.isLargerInterface() || (this.heroBarFirstShown >= 0)
					|| (Math.max(places, this.heroBarPlaces) >= HERO_BAR_SIZE);
			this.heroBarPlaces = places;
			if (sizeMayChange) {
				anchorHeroBar();
				positionHeroBar();
			}
		}
		final int arenaFirstShown = onArenaBar == 0 ? -1 : firstShown;
		if ((arenaFirstShown >= 0) || (this.heroBarArenaDrop != 0) || (arenaFirstShown != this.heroBarFirstShown)) {
			keepHeroBarUnderArena(arenaFirstShown);
		}
	}

	/** Moves the hero buttons again when the Hero Arena bar, or which of them is the first shown, changed. */
	private void keepHeroBarUnderArena(final int firstShown) {
		final float before = this.heroBarArenaDrop;
		this.heroBarFirstShown = firstShown;
		final float[] screen = this.arenaScreen;
		HudScreen.bounds(this.ui.uiViewport, this.ui.war3MapViewer.isPackageInterface(), screen);
		final TouchHudLayout layout = TouchHudLayout.effective();
		final float[] bar = this.arenaColumn;
		TouchHudGeometry.usual(Element.HEROES, screen[7], screen[8], screen[2], this.arenaUsual);
		layout.place(Element.HEROES, this.arenaUsual, screen[7], screen[8], screen[3], screen[4], bar);
		final float drop = arenaDrop(bar[1] + bar[3], TouchHudGeometry.HERO_BUTTON_STEP * this.heroBarScale);
		if (Math.abs(drop - before) > 0.0005f) {
			anchorHeroBar();
			positionHeroBar();
		}
	}

	private float arenaDrop(final float columnTop, final float step) {
		if (this.heroBarFirstShown < 0) {
			return 0;
		}
		final float limit = arenaLimit();
		if (Float.isNaN(limit)) {
			return 0;
		}
		return ArenaHeroPick.drop(columnTop, step, this.heroBarFirstShown, limit, TouchHudGeometry.GROUP_GAP);
	}

	/** What the Hero Arena scheme has the hero buttons stay under, in design units; NaN for nothing. */
	private float arenaLimit() {
		return designY((float) this.ui.arenaTopLimit());
	}

	private float designY(final float y) {
		return (y * TouchHudGeometry.DESIGN_HEIGHT)
				/ ((ExtendViewport) this.ui.uiViewport).getMinWorldHeight();
	}

	/**
	 * Idle workers: the local player's workers standing without an order, not inside a mine or burrow.
	 */
	void updateIdleWorkers() {
		final UiFrameState state = this.ui.commands.frameState(false);
		final int count = state.idleWorkerCount;
		boolean same = count == this.shownIdleWorkers.length;
		for (int i = 0; same && (i < count); i++) {
			same = state.idleWorkers[i] == this.shownIdleWorkers[i];
		}
		if (!same) {
			this.shownIdleWorkers = Arrays.copyOf(state.idleWorkers, count);
			this.ui.idleWorkers.clear();
			for (final int handle : this.shownIdleWorkers) {
				final RenderUnit worker = this.ui.commands.renderUnitOf(handle);
				if (worker != null) {
					this.ui.idleWorkers.add(worker.getSimulationUnit());
				}
			}
		}
		final boolean show = count > 0;
		if (this.ui.idleWorkerIcon.isVisible() != show) {
			this.ui.idleWorkerIcon.setVisible(show);
		}
		this.ui.idleWorkerIcon.setCount(count);
	}

	/**
	 * Selects the next idle worker in turn and centers the camera on it (button or F8); with Ctrl, or a held press on a
	 * touch screen, it selects all idle workers instead, as in the original game.
	 */
	void idleWorkerClicked(final boolean held) {
		if (this.ui.idleWorkers.isEmpty() || !this.ui.war3MapViewer.scriptUiState.isSelectionEnabled()) {
			return;
		}
		if (held || MeleeUIInput.isControlDown()) {
			final List<RenderWidget> all = new ArrayList<>();
			for (final CUnit worker : this.ui.idleWorkers) {
				final RenderUnit renderUnit = this.ui.war3MapViewer.getRenderPeer(worker);
				if (renderUnit != null) {
					all.add(renderUnit);
				}
			}
			this.ui.input.selectWidgets(all);
			this.ui.war3MapViewer.doSelectUnit(all);
			return;
		}
		this.idleWorkerCycle = (this.idleWorkerCycle + 1) % this.ui.idleWorkers.size();
		final CUnit worker = this.ui.idleWorkers.get(this.idleWorkerCycle);
		final RenderUnit renderUnit = this.ui.war3MapViewer.getRenderPeer(worker);
		if (renderUnit == null) {
			return;
		}
		final List<RenderWidget> selection = Arrays.asList(renderUnit);
		this.ui.input.selectWidgets(selection);
		this.ui.war3MapViewer.doSelectUnit(selection);
		this.ui.cameraManager.jumpTo(renderUnit.getX(), renderUnit.getY());
	}

	/** The hero's key works as its button: false when the bar has no living hero there. */
	boolean heroHotkeyPressed(final int index) {
		return heroBarClicked(index);
	}

	/** A hero button selects its hero, a second press soon after also centers the camera on it. */
	private boolean heroBarClicked(final int index) {
		if ((index >= this.heroBarCount) || (this.heroBarHandles[index] == 0)) {
			return false;
		}
		final UnitDetailsModel hero = this.ui.commands.frameState(false).heroDetails[index];
		return heroButtonPressed(index, this.heroBarHandles[index], hero.dead);
	}

	/**
	 * What a hero button does for its hero: a spell that waits for a target goes onto the hero, else the hero is
	 * selected and a second press soon after centers the camera on it; a dead hero does nothing. The hero is given by
	 * its handle and whether the frame on screen shows it dead, as the bar's buttons are; pressKey tells a second press
	 * on the same button.
	 */
	boolean heroButtonPressed(final int pressKey, final int handle, final boolean dead) {
		final int index = pressKey;
		final RenderUnit renderUnit = this.ui.commands.renderUnitOf(handle);
		if ((renderUnit == null) || dead) {
			return false;
		}
		if (this.ui.activeCommand != null) {
			this.ui.commands.useActiveCommandOnUnit(MeleeUIInput.isShiftDown(), renderUnit);
			return true;
		}
		if (!this.ui.war3MapViewer.scriptUiState.isSelectionEnabled()) {
			return true;
		}
		final long now = TimeUtils.millis() - TouchInputRouter.inputAgeMillis();
		final boolean doublePress = (index == this.lastHeroBarPressed)
				&& ((now - this.lastHeroBarPressMillis) < CONTROL_GROUP_DOUBLE_PRESS_MILLIS);
		this.lastHeroBarPressed = index;
		this.lastHeroBarPressMillis = now;
		final List<RenderWidget> selection = Arrays.asList(renderUnit);
		this.ui.input.selectWidgets(selection);
		this.ui.war3MapViewer.doSelectUnit(selection);
		this.ui.arenaHeroButtonPressed(handle);
		if (doublePress) {
			this.ui.cameraManager.jumpTo(renderUnit.getX(), renderUnit.getY());
		}
		return true;
	}

	/**
	 * Selects the units of a control group; pressing the same group again quickly also centers the camera on it,
	 * or in the Hero Arena scheme on the hero it holds.
	 */
	public boolean selectControlGroup(final int group) {
		SimThreadGuard.assertSim();
		if ((group >= this.ui.controlGroups.size()) || !this.ui.war3MapViewer.scriptUiState.isSelectionEnabled()) {
			return false;
		}
		final List<RenderUnit> members = this.ui.controlGroups.get(group);
		members.removeIf(unit -> !isLiving(unit.getSimulationUnit()));
		final List<RenderWidget> widgets = selectable(members);
		if (widgets.isEmpty()) {
			return false;
		}
		final long now = TimeUtils.millis() - TouchInputRouter.inputAgeMillis();
		final boolean doublePress = (group == this.lastControlGroupPressed)
				&& ((now - this.lastControlGroupPressMillis) < CONTROL_GROUP_DOUBLE_PRESS_MILLIS);
		this.lastControlGroupPressed = group;
		this.lastControlGroupPressMillis = now;
		this.ui.selectArenaQuietly(widgets);
		this.ui.war3MapViewer.doSelectUnit(widgets);
		if (doublePress && !this.ui.arenaCenterOnHeroOf(widgets)) {
			centerOnControlGroup(widgets);
		}
		return true;
	}

	/** Who is inside a transport stays in its group but is not selected with it: the simulation's selection refuses it. */
	static List<RenderWidget> selectable(final List<RenderUnit> members) {
		final List<RenderWidget> outside = new ArrayList<>();
		for (final RenderUnit member : members) {
			if (!member.getSimulationUnit().isLoaded()) {
				outside.add(member);
			}
		}
		return outside;
	}

	private void centerOnControlGroup(final List<RenderWidget> members) {
		float x = 0;
		float y = 0;
		for (final RenderWidget unit : members) {
			x += unit.getX();
			y += unit.getY();
		}
		this.ui.cameraManager.jumpTo(x / members.size(), y / members.size());
	}

	/** A unit that a script removed has not died, but it is as gone. */
	private static boolean isLiving(final CUnit unit) {
		return !unit.isDead() && !unit.isRemovedFromGame();
	}

	boolean hasLivingUnits(final int group) {
		return (group >= 0) && (group < this.ui.controlGroups.size()) && (livingCount(this.ui.controlGroups.get(group)) > 0);
	}

	/** The dead stay in a group until it is next selected, so the bar and the plus button count only the living. */
	int livingCount(final List<RenderUnit> members) {
		final UnitFrameView view = this.ui.unitView;
		int count = 0;
		for (int i = 0; i < members.size(); i++) {
			if (!members.get(i).getSimulationUnit().isRemovedFromGame()
					&& (!view.unit(members.get(i)) || !view.isDead())) {
				count++;
			}
		}
		return count;
	}

	/** The unit a group is shown by: a hero before other units, then the higher level, then the dearer one. */
	static CUnit strongestUnit(final List<RenderUnit> members) {
		CUnit best = null;
		for (final RenderUnit member : members) {
			final CUnit unit = member.getSimulationUnit();
			if (!isLiving(unit)) {
				continue;
			}
			if ((best == null) || (compareStrength(unit, best) > 0)) {
				best = unit;
			}
		}
		return best;
	}

	private static int compareStrength(final CUnit a, final CUnit b) {
		final boolean heroA = a.getHeroData() != null;
		final boolean heroB = b.getHeroData() != null;
		if (heroA != heroB) {
			return heroA ? 1 : -1;
		}
		final int levelA = heroA ? a.getHeroData().getHeroLevel() : a.getUnitType().getLevel();
		final int levelB = heroB ? b.getHeroData().getHeroLevel() : b.getUnitType().getLevel();
		if (levelA != levelB) {
			return Integer.compare(levelA, levelB);
		}
		return Integer.compare(a.getUnitType().getGoldCost() + a.getUnitType().getLumberCost(),
				b.getUnitType().getGoldCost() + b.getUnitType().getLumberCost());
	}

	/** The icon of the unit a control group is shown by, null for an empty group. */
	Texture controlGroupIcon(final int group) {
		final UiFrameState state = this.ui.commands.frameState(false);
		return (group < 0) || (group >= UiFrameState.CONTROL_GROUPS) ? null
				: this.ui.commands.icon(state.controlGroupLeaderIcon[group]);
	}

	public List<RenderUnit> getControlGroup(final int group) {
		if (group >= this.ui.controlGroups.size()) {
			return Collections.emptyList();
		}
		return Collections.unmodifiableList(this.ui.controlGroups.get(group));
	}

	ControlGroupBar getControlGroupBar() {
		if ((this.controlGroupBar == null) && (TouchInputRouter.installedRouter() != null)) {
			final String buttonTexture = this.ui.rootFrame.trySkinField("UpperMenuButtonTexture");
			this.controlGroupBar = new ControlGroupBar(this.ui.uiViewport, this.ui.war3MapViewer::isPackageInterface,
					this.ui::arenaSchemeOn, this.ui::arenaTopLimit, this.ui::consoleRightTop,
					buttonTexture == null ? null : this.ui.rootFrame.loadTexture(buttonTexture),
					this.ui.rootFrame.loadTexture("ReplaceableTextures\\CommandButtons\\BTNSkillz.blp"),
					this.ui.rootFrame.generateFont(0.01f));
		}
		return this.controlGroupBar;
	}

	public int touchOverlaySlotAt(final int screenX, final int screenY) {
		if (!this.ui.cinematics.isInterfacePressable()) {
			return -1;
		}
		final ControlGroupBar bar = getControlGroupBar();
		return bar == null ? -1 : bar.slotAt(screenX, screenY);
	}

	/** The bar's buttons confirm a registered tap with the interface click; the keyboard hotkeys stay silent. */
	public void selectControlGroupSlot(final int slot) {
		final boolean done = slot == ControlGroupBar.PLUS_SLOT ? assignFirstFreeControlGroup()
				: selectControlGroup(ControlGroupBar.groupOfSlot(slot));
		if (done) {
			playInterfaceClick();
		}
	}

	public void assignControlGroupSlot(final int slot, final boolean add) {
		if (slot == ControlGroupBar.PLUS_SLOT) {
			if (assignFirstFreeControlGroup()) {
				playInterfaceClick();
			}
			return;
		}
		assignControlGroup(ControlGroupBar.groupOfSlot(slot), add);
		playInterfaceClick();
	}

	/** A group button dragged off the bar is dropped to clear its group; it dims while that would happen. */
	public void dragControlGroupSlot(final int slot, final int screenX, final int screenY, final boolean drop) {
		final ControlGroupBar bar = getControlGroupBar();
		if (bar == null) {
			return;
		}
		// A cinematic that takes the bar away under the finger leaves the group as it is.
		final boolean off = (slot >= 0) && this.ui.cinematics.isInterfacePressable()
				&& !bar.overColumn(screenX, screenY);
		bar.setDragged(slot >= 0 && !drop ? slot : -1, off);
		if (drop && off) {
			final int group = ControlGroupBar.groupOfSlot(slot);
			if (group < this.ui.controlGroups.size()) {
				this.ui.controlGroups.get(group).clear();
				playInterfaceClick();
			}
		}
	}

	private void playInterfaceClick() {
		this.ui.war3MapViewer.getUiSounds().getSound("InterfaceClick").play(this.ui.uiScene.audioContext, 0, 0, 0);
	}

	/**
	 * Backspace centers the camera on a town hall of the local player, the next one on each press, in the order they
	 * were built. It selects nothing.
	 */
	boolean jumpToNextTownHall() {
		// a key press: the units are read between two steps, as the frame does not carry the town hall class
		final int[] handle = new int[1];
		final float[] position = new float[2];
		this.ui.war3MapViewer.whileSimulationHeld(() -> {
			CUnit first = null;
			CUnit next = null;
			for (final CUnit unit : this.ui.war3MapViewer.simulation.getUnits()) {
				if ((unit.getPlayerIndex() != this.ui.war3MapViewer.getLocalPlayerIndex()) || unit.isDead()
						|| unit.isHidden() || unit.isConstructing() || !unit.isUnitType(CUnitTypeJass.TOWNHALL)) {
					continue;
				}
				if ((first == null) || (unit.getHandleId() < first.getHandleId())) {
					first = unit;
				}
				if ((unit.getHandleId() > this.lastTownHallHandleId)
						&& ((next == null) || (unit.getHandleId() < next.getHandleId()))) {
					next = unit;
				}
			}
			final CUnit townHall = next != null ? next : first;
			if (townHall != null) {
				handle[0] = townHall.getHandleId();
				position[0] = townHall.getX();
				position[1] = townHall.getY();
			}
		});
		if (handle[0] == 0) {
			return false;
		}
		this.lastTownHallHandleId = handle[0];
		this.ui.cameraManager.jumpTo(position[0], position[1]);
		return true;
	}

	private boolean assignFirstFreeControlGroup() {
		for (int slot = 0; slot < ControlGroupBar.SLOT_COUNT; slot++) {
			final int group = ControlGroupBar.groupOfSlot(slot);
			if (livingCount(getControlGroup(group)) == 0) {
				assignControlGroup(group, false);
				return true;
			}
		}
		return false;
	}
}
