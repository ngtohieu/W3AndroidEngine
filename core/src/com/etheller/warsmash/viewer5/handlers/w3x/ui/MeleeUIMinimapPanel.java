package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.LocalUiLink;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEvent;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.TimeUtils;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.SafeParse;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.handlers.mdx.ReplaceableIds;
import com.etheller.warsmash.viewer5.handlers.tga.TgaFile;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.SkippedMoments;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedInterfaceState;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedMinimapPing;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PresentationClock;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UnitFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/**
 * The minimap with its buttons, signals, pings, creep camps and the attack alerts that
 * ping it.
 */
final class MeleeUIMinimapPanel {
	private final List<MinimapPing> minimapPings = new ArrayList<>();
	private Scene pingScene;
	private final ArrayDeque<SpriteFrame> freeMinimapPings = new ArrayDeque<>();
	/** The pings with extra effects, whose rings reach over the interface around the minimap. */
	private Scene widePingScene;
	private final ArrayDeque<SpriteFrame> freeWidePings = new ArrayDeque<>();
	private Runnable minimapTerrainRedraw = () -> {
	};
	private Runnable minimapCreepRedraw = () -> {
	};
	private Runnable formationRedraw = () -> {
	};
	private final List<SpriteFrame> creepCampFrames = new ArrayList<>();
	private final List<String> creepCampModels = new ArrayList<>();
	/** The creep camps as the local player last saw them. */
	private final CreepCamps creepCamps = new CreepCamps();
	private boolean creepCampsStarted;
	private long creepCampsRefreshMillis;
	/** The minimap's place the marks of the camps were last laid out for. */
	private final Rectangle creepCampsArea = new Rectangle();

	private final Vector2 cornerPoint = new Vector2();
	private final float[] cornerRay = new float[6];

	/** Time, x and y of the last alert of each kind. */
	private final Map<Integer, float[]> lastAttackAlerts = new HashMap<>();
	private float attackNotifyDelay = -1;

	// Measured on 1.29: the ring spans about a sixth of the minimap's width.
	private static final float MINIMAP_PING_SCALE = 1f;
	private static final float MINIMAP_CREEP_CAMP_SCALE = 1f;
	// Minimap-Ping sequences: Birth, Stand, Death, then the same three for "AllyPing".
	private static final int MINIMAP_PING_BIRTH = 0;
	private static final int MINIMAP_PING_STAND = 1;
	private static final int MINIMAP_PING_DEATH = 2;
	private static final int MINIMAP_ALLY_PING_BIRTH = 3;
	private static final int MINIMAP_ALLY_PING_STAND = 4;
	private static final int MINIMAP_ALLY_PING_DEATH = 5;
	/** The blight's color is the mean of its picture, for which a small one is enough. */
	private static final int BLIGHT_COLOR_PICTURE_SIZE = 32;
	// Measured on 1.29: the signal is gone about 5 s after the click, its death included.
	private static final float MINIMAP_SIGNAL_SECONDS = 4.6f;
	private static final float ATTACK_PING_SECONDS = 4.6f;
	// Measured on 1.29: with AttackNotifyDelay 30 the next alert of a player comes 13.7 to 13.9 s after the last, for a
	// fight elsewhere (800 or 4800 away), and 18 s after it, for an ally 36 s, where the last one was (300 away is still
	// there).
	private static final float ATTACK_NOTIFY_DELAY_SCALE = 0.4583f;
	private static final float ATTACK_NOTIFY_SAME_PLACE_SCALE = 0.6f;
	private static final float ATTACK_NOTIFY_SAME_PLACE_RANGE = 500;
	/** Measured on 1.29: no alert for what is nearer than this to the middle of the view, even just off the screen. */
	private static final float ATTACK_NOTIFY_VIEW_RANGE = 1000;
	private static final long CREEP_CAMPS_REFRESH_MILLIS = 1000;

	final MeleeUI ui;

	MeleeUIMinimapPanel(final MeleeUI ui) {
		this.ui = ui;
	}

	/** The picture the map has for its minimap; null when it has none or one that does not read. */
	static Texture mapPicture(final DataSource data) {
		final String path = data.has("war3mapMap.tga") ? "war3mapMap.tga" : "war3mapMap.blp";
		try (InputStream stream = data.getResourceAsStream(path)) {
			if (stream == null) {
				return null;
			}
			return path.endsWith(".blp") ? ImageUtils.getAnyExtensionTexture(data, path)
					: ImageUtils.getTextureNoColorCorrection(TgaFile.readTGAPixels(path, stream));
		}
		catch (final IOException e) {
			Log.error("Could not load the minimap file " + path);
			Log.error(e);
			return null;
		}
	}

	MeleeUIMinimap createMinimap(final War3MapViewer war3MapViewer) {
		final Rectangle minimapDisplayArea = new Rectangle(18.75f * this.ui.widthRatioCorrection,
				13.75f * this.ui.heightRatioCorrection, 278.75f * this.ui.widthRatioCorrection,
				276.25f * this.ui.heightRatioCorrection);
		final Texture minimapTexture = mapPicture(war3MapViewer.dataSource);
		final Texture[] teamColors = new Texture[Math.max(this.ui.war3MapViewer.getGameData().getMaxPlayers(), 28)];
		for (int i = 0; i < teamColors.length; i++) {
			teamColors[i] = ImageUtils.getAnyExtensionTexture(war3MapViewer.dataSource,
					ReplaceableIds.getTeamTexturePath(war3MapViewer.dataSource, 1, i));
		}
		final Texture[] specialIcons = new Texture[6];
		specialIcons[0] = ImageUtils.getAnyExtensionTexture(war3MapViewer.mapMpq, "UI\\MiniMap\\minimap-gold.blp");
		specialIcons[1] = ImageUtils.getAnyExtensionTexture(war3MapViewer.mapMpq,
				"UI\\MiniMap\\minimap-neutralbuilding.blp");
		specialIcons[2] = ImageUtils.getAnyExtensionTexture(war3MapViewer.mapMpq, "UI\\MiniMap\\minimap-hero.blp");
		specialIcons[3] = ImageUtils.getAnyExtensionTexture(war3MapViewer.mapMpq,
				"UI\\MiniMap\\minimap-gold-entangled.blp");
		specialIcons[4] = ImageUtils.getAnyExtensionTexture(war3MapViewer.mapMpq,
				"UI\\MiniMap\\minimap-gold-haunted.blp");
		specialIcons[5] = ImageUtils.getAnyExtensionTexture(war3MapViewer.mapMpq, "Textures\\white.blp");

		final Rectangle playableMapArea = war3MapViewer.terrain.getPlayableMapArea();
		final MeleeUIMinimap minimap = new MeleeUIMinimap(minimapDisplayArea, playableMapArea, minimapTexture, teamColors,
				specialIcons);
		minimap.setInterfaceUnit(GameUI.convertX(this.ui.uiViewport, 1f), GameUI.convertY(this.ui.uiViewport, 1f));
		minimap.setBorderColor(minimapBorderColor(war3MapViewer.miscData,
				war3MapViewer.isReforgedGraphics()));
		minimap.setBlight(war3MapViewer.terrain, blightColor(war3MapViewer));
		minimap.setMaskedAreasPartiallyVisible(war3MapViewer.isMaskedAreasPartiallyVisible());
		minimap.setFrameSource(war3MapViewer::getPresentation, war3MapViewer::uiFrameSource);
		final Element fogOfWar = war3MapViewer.miscData == null ? null : war3MapViewer.miscData.get("FogOfWar");
		if (fogOfWar != null) {
			minimap.setCreepColors(rgb(fogOfWar, "FogColorCreepNormal", 50), rgb(fogOfWar, "FogColorCreepAllied", 50));
		}
		return minimap;
	}

	/** What the blight's ground picture looks like from far away; null where it does not read. */
	private static float[] blightColor(final War3MapViewer war3MapViewer) {
		final String path = war3MapViewer.terrain.getBlightTexturePath();
		try {
			final ImageUtils.RgbaImage picture = ImageUtils.getAnyExtensionRgbaImage(war3MapViewer.dataSource, path,
					path, false, BLIGHT_COLOR_PICTURE_SIZE);
			return ImageUtils.meanColor(picture.getPixels(), picture.getWidth() * picture.getHeight());
		}
		catch (final IOException e) {
			Log.error("Could not read the blight's color from " + path);
			Log.error(e);
			return null;
		}
	}

	/**
	 * The line beside a map that is not square, from the data alone: without the entry there is none. The Reforged
	 * graphics have the entry too but draw no line.
	 */
	static Color minimapBorderColor(final DataTable miscData, final boolean reforgedGraphics) {
		if (reforgedGraphics) {
			return null;
		}
		for (final String section : new String[] { "Minimap", "FogOfWar" }) {
			final Color color = miscData == null ? null
					: minimapColor(miscData.get(section), "MinimapColorBorder", null);
			if (color != null) {
				return color;
			}
		}
		return null;
	}

	/** An "a,r,g,b" MiscData color as red, green and blue; a missing entry is the 1.29 and Reforged dark navy. */
	private static float[] rgb(final Element element, final String field, final int defaultBlue) {
		if (!element.hasField(field)) {
			return new float[] { 0, 0, defaultBlue / 255f };
		}
		return new float[] { element.getFieldValue(field, 1) / 255f, element.getFieldValue(field, 2) / 255f,
				element.getFieldValue(field, 3) / 255f };
	}

	void createMinimapButtons() {
		this.ui.minimapButtonBar = this.ui.rootFrame.createSimpleFrame("MinimapButtonBar", this.ui.consoleUI, 0);
		final SimpleButtonFrame signalButton = (SimpleButtonFrame) this.ui.rootFrame
				.getFrameByName("MinimapSignalButton", 0);
		if (signalButton != null) {
			signalButton.setOnClick(this::beginMinimapSignal);
			this.ui.tooltips.setFrameTooltip(signalButton, "MINIMAPSIGNALTOOLTIP");
		}
		final GameOptions options = GameOptions.get();
		setupMinimapToggle("MiniMapTerrainButton", () -> options.isMinimapTerrain() ? 0 : 1,
				(state) -> setMinimapTerrain(state == 0), (listener) -> this.minimapTerrainRedraw = listener,
				"MiniMapTerrainButtonActive", "MiniMapTerrainButtonInactive");
		final AllyColorFilter allyColorFilter = this.ui.war3MapViewer.getAllyColorFilter();
		setupMinimapToggle("MiniMapAllyButton", allyColorFilter::getState,
				this::setAllyColorFilterByPlayer, allyColorFilter::addListener,
				"MiniMapAllyButtonOff", "MiniMapAllyButtonInactive", "MiniMapAllyButtonActive");
		setupMinimapToggle("MiniMapCreepButton", () -> isCreepCampsOn() ? 0 : 1,
				(state) -> setMinimapCreeps(state == 0), (listener) -> this.minimapCreepRedraw = listener,
				"MiniMapCreepButtonActive", "MiniMapCreepButtonInactive");
		setupMinimapToggle("FormationButton", () -> options.isFormationMovement() ? 0 : 1,
				(state) -> setFormationMovement(state == 0), (listener) -> this.formationRedraw = listener,
				"MiniMapFormationOnButton", "MiniMapFormationOffButton");
		this.ui.tooltips.setFrameTooltip(this.ui.rootFrame.getFrameByName("MiniMapTerrainButton", 0),
				"MINIMAPTERRAINTOOLTIP");
		this.ui.tooltips.setFrameTooltip(this.ui.rootFrame.getFrameByName("MiniMapAllyButton", 0),
				"MINIMAPALLYCOLORTOOLTIP");
		this.ui.tooltips.setFrameTooltip(this.ui.rootFrame.getFrameByName("MiniMapCreepButton", 0),
				"MINIMAPCREEPCOLORTOOLTIP");
		this.ui.tooltips.setFrameTooltip(this.ui.rootFrame.getFrameByName("FormationButton", 0), "FORMATION_TOOLTIP");
		applyFilterButtonsEnabled();
	}

	void beginMinimapSignal() {
		if (this.ui.activeCommand != null) {
			this.ui.activeCommandUnit = null;
			this.ui.activeCommand = null;
			this.ui.activeCommandOrderId = -1;
			if (this.ui.draggingItem != null) {
				this.ui.commands.setDraggingItem(null);
			}
			this.ui.commands.clearAndRepopulateCommandCard();
		}
		this.ui.minimapSignalTargeting = true;
	}

	/**
	 * The signal shows on the minimaps of the sender and of the sender's allies: the sender's at once, the allies' when
	 * the signal reaches them as the sender's command. Measured on 1.29: the signal is the ping model's "AllyPing"
	 * exclamation mark in the sender's player colour.
	 */
	void sendMinimapSignal(final float x, final float y) {
		this.ui.minimapSignalTargeting = false;
		showMinimapSignal(this.ui.war3MapViewer.getLocalPlayerIndex(), x, y);
		this.ui.unitOrderListener.minimapSignal(x, y);
	}

	void showMinimapSignal(final int playerIndex, final float x, final float y) {
		final UiFrameState players = presentedPlayers();
		final int rgba = MeleeChat.playerTextColorRgba((players != null) && (playerIndex >= 0)
				&& (playerIndex < UiFrameState.PLAYER_SLOTS) && (players.playerColor[playerIndex] >= 0)
				? players.playerColor[playerIndex]
				: this.ui.war3MapViewer.simulation.getPlayer(playerIndex).getColor());
		pingMinimap(x, y, MINIMAP_SIGNAL_SECONDS, (rgba >>> 24) & 0xFF, (rgba >>> 16) & 0xFF, (rgba >>> 8) & 0xFF,
				MINIMAP_ALLY_PING_BIRTH, MINIMAP_ALLY_PING_STAND, MINIMAP_ALLY_PING_DEATH, false);
		this.ui.war3MapViewer.getUiSounds().getSound("MapPing").play(this.ui.uiScene.audioContext, 0, 0, 0);
	}

	/**
	 * The players' relations and colours of the frame on screen, null where the game is not shown from frames (the
	 * live simulation is read then) or before one has arrived.
	 */
	private UiFrameState presentedPlayers() {
		if (this.ui.war3MapViewer.getPresentation() == null) {
			return null;
		}
		final UiFrameSource source = this.ui.war3MapViewer.uiFrameSource();
		if ((source == null) || !source.isPresented()) {
			return null;
		}
		final UiFrameState state = source.current();
		return state.playersWritten ? state : null;
	}

	void setMinimapTerrain(final boolean shown) {
		GameOptions.get().setMinimapTerrain(shown);
		GameOptions.get().save();
		this.ui.meleeUIMinimap.setTerrainVisible(shown);
		this.minimapTerrainRedraw.run();
	}

	/** Measured on 1.29: the mode the player picks is kept for the next games (allyFilter). */
	void setAllyColorFilterByPlayer(final int state) {
		final int mode = state % AllyColorFilter.MODE_COUNT;
		GameOptions.get().setAllyFilter(mode);
		GameOptions.get().save();
		this.ui.war3MapViewer.getAllyColorFilter().setState(mode);
	}

	boolean allyFilterEnabled = true;
	boolean creepFilterEnabled = true;

	/** EnableMinimapFilterButtons: the ally and creep buttons grey out and their Alt keys stop working. */
	void enableFilterButtons(final boolean ally, final boolean creep) {
		this.allyFilterEnabled = ally;
		this.creepFilterEnabled = creep;
		applyFilterButtonsEnabled();
	}

	void captureFilters(final SavedInterfaceState state) {
		state.allyFilterButtonEnabled = this.allyFilterEnabled;
		state.creepFilterButtonEnabled = this.creepFilterEnabled;
		state.creepCampsByScript = this.creepCampsByScript;
	}

	void restoreFilters(final SavedInterfaceState state) {
		enableFilterButtons(state.allyFilterButtonEnabled, state.creepFilterButtonEnabled);
		if (state.creepCampsByScript != null) {
			setCreepCampFilterState(state.creepCampsByScript);
		}
	}

	void applyFilterButtonsEnabled() {
		setButtonEnabled("MiniMapAllyButton", this.allyFilterEnabled);
		setButtonEnabled("MiniMapCreepButton", this.creepFilterEnabled);
	}

	private void setButtonEnabled(final String name, final boolean enabled) {
		final UIFrame button = this.ui.rootFrame.getFrameByName(name, 0);
		if (button instanceof SimpleButtonFrame) {
			((SimpleButtonFrame) button).setEnabled(enabled);
		}
	}

	/** The state a script gave the creep button in this game; null while it is the player's own choice. */
	private Boolean creepCampsByScript;

	boolean isCreepCampsOn() {
		return this.creepCampsByScript == null ? GameOptions.get().isMinimapCreeps() : this.creepCampsByScript;
	}

	/** SetCreepCampFilterState: the creep button's state, without keeping it as the player's own choice. */
	void setCreepCampFilterState(final boolean shown) {
		this.creepCampsByScript = shown;
		this.creepCampsRefreshMillis = 0;
		this.minimapCreepRedraw.run();
	}

	void setMinimapCreeps(final boolean shown) {
		this.creepCampsByScript = null;
		GameOptions.get().setMinimapCreeps(shown);
		GameOptions.get().save();
		this.creepCampsRefreshMillis = 0;
		this.minimapCreepRedraw.run();
	}

	void setFormationMovement(final boolean on) {
		GameOptions.get().setFormationMovement(on);
		GameOptions.get().save();
		this.formationRedraw.run();
	}

	/** The formation preference for an order given now: Alt inverts it unless the player turned that off. */
	boolean isFormationOrder() {
		final GameOptions options = GameOptions.get();
		return options.isFormationMovement() != (options.isFormationToggle() && MeleeUIInput.isAltDown());
	}

	/**
	 * Creep camps on the minimap: neutral hostile units within CreepCampPathingCellDistance pathing cells of each
	 * other form camps, drawn where the first of them stood and sized and colored by the camp's total level.
	 */
	void updateCreepCamps(final long currentMillis) {
		// Measured on 1.29: melee maps show creep camps; on campaign maps the minimap has none, even for creeps in
		// sight. A custom map with masked areas partially visible but not marked as a melee map shows none either
		// (Reforged, a custom RPG whose script makes all its creeps).
		final boolean shown = isCreepCampsOn() && this.ui.meleeUIMinimap.isVisible()
				&& !this.ui.scoreScreen.isVisible() && this.ui.war3MapViewer.isMeleeMap()
				&& this.ui.war3MapViewer.isMaskedAreasPartiallyVisible();
		if (!shown) {
			for (int i = 0; i < this.creepCampFrames.size(); i++) {
				this.creepCampFrames.get(i).setVisible(false);
			}
			return;
		}
		final Rectangle area = this.ui.meleeUIMinimap.getDisplayArea();
		if ((currentMillis < this.creepCampsRefreshMillis) && area.equals(this.creepCampsArea)) {
			for (int i = 0; i < this.creepCampFrames.size(); i++) {
				final SpriteFrame frame = this.creepCampFrames.get(i);
				if (frame.isVisible() && frame.isSequenceEnded()) {
					frame.setSequence(0);
				}
			}
			return;
		}
		if (this.ui.meleeUIMinimap.getFogOfWar() == null) {
			// The fog comes from what the minimap was last drawn with, which is the viewer's, read once a frame by the
			// interface; the first frame has none yet.
			return;
		}
		final CSimulation simulation = this.ui.war3MapViewer.simulation;
		// Where the game is shown from frames the creeps are those of the frame on screen.
		final PresentationClock clock = this.ui.war3MapViewer.getPresentation();
		final SimFrame simFrame = clock == null ? null : clock.frameBefore();
		if ((clock != null) && (simFrame == null)) {
			return;
		}
		if (!this.creepCampsStarted && ((simFrame != null ? simFrame.tick : simulation.getGameTurnTick()) == 0)) {
			// The map's script has not placed its creeps yet.
			return;
		}
		this.creepCampsRefreshMillis = currentMillis + CREEP_CAMPS_REFRESH_MILLIS;
		this.creepCampsArea.set(area);
		final Element misc = this.ui.war3MapViewer.miscData.get("Misc");
		final Element minimap = this.ui.war3MapViewer.miscData.get("Minimap");
		final float linkDistance = (misc != null) && misc.hasField("CreepCampPathingCellDistance")
				? misc.getFieldFloatValue("CreepCampPathingCellDistance") * 32
				: 26 * 32;
		final List<CreepCamps.Creep> creeps = new ArrayList<>();
		if (simFrame != null) {
			final UnitFrameState units = simFrame.units;
			for (int row = 0; row < units.count; row++) {
				final int flags = units.flags[row];
				if (((flags & (UnitFrameState.DEAD | UnitFrameState.BUILDING)) == 0)
						&& ((flags & UnitFrameState.CREEP) != 0)) {
					creeps.add(new CreepCamps.Creep(units.handle[row], units.serial[row], units.x[row], units.y[row],
							units.level[row], (flags & UnitFrameState.HIDDEN) != 0));
				}
			}
		}
		else {
			for (final CUnit unit : simulation.getUnits()) {
				if (!unit.isDead() && !unit.isBuilding() && simulation.isNeutralAggressive(unit.getPlayerIndex())) {
					creeps.add(new CreepCamps.Creep(unit.getHandleId(), unit.getCreationSerial(), unit.getX(),
							unit.getY(), unit.getUnitType().getLevel(), unit.isHidden()));
				}
			}
		}
		final float middleThreshold = minimapField(minimap, "MinimapMiddleCampThreshold", 10);
		final float toughThreshold = minimapField(minimap, "MinimapToughCampThreshold", 20);
		final float pulseSpeed = creepCampPulseSpeed(minimap);
		final float middleScale = minimapField(minimap, "MinimapMiddleCampScale", 1.3f);
		final Color weakColor = minimapColor(minimap, "MinimapWeakCampColor", new Color(0, 200 / 255f, 0, 1));
		final Color middleColor = minimapColor(minimap, "MinimapMiddleCampColor",
				new Color(1, 128 / 255f, 0, 1));
		final Color toughColor = minimapColor(minimap, "MinimapToughCampColor", new Color(220 / 255f, 0, 0, 1));
		// Measured on 1.29: the camps on the minimap at the start are those the map placed, also the ones the melee
		// setup removes at the start locations, so that the minimap does not tell which start locations are taken.
		// After that a known camp keeps its place and level whatever happens to its creeps (creeps killed in the fog
		// or the mask, seen killed, or made into it), and creeps made where no camp is known show as a new camp at
		// once, always as a weak one whatever their levels. That a camp is forgotten once its place is visible and
		// empty is measured too; that empty means none of its own creeps lives, wherever they are, is not measured,
		// it is how the game is written, like the twelve creeps of a camp and the mark at its first creep.
		if (!this.creepCampsStarted) {
			this.creepCampsStarted = true;
			final List<CreepCamps.Creep> initialCreeps = this.ui.war3MapViewer.takeInitialCreeps();
			// A loaded game has no record of the placed creeps: its camps start from the creeps there are.
			this.creepCamps.start(initialCreeps.isEmpty() ? creeps : initialCreeps, linkDistance);
		}
		// Creeps that chase or wander away from their camp must not show as a new camp: the player would see
		// movement in the fog.
		this.creepCamps.update(creeps, linkDistance);
		final CPlayerFogOfWar fogOfWar = this.ui.meleeUIMinimap.getFogOfWar();
		final PathingGrid pathingGrid = simulation.getPathingGrid();
		this.creepCamps.forgetEmpty((camp) -> CFogState.VISIBLE.equals(fogOfWar.getFogState(simulation,
				pathingGrid.getFogOfWarIndexX(camp.x), pathingGrid.getFogOfWarIndexY(camp.y))));
		int c = 0;
		for (final CreepCamps.Camp camp : this.creepCamps.getCamps()) {
			if (!this.ui.meleeUIMinimap.showsPoint(camp.x, camp.y)) {
				continue;
			}
			final int levels = camp.getLevels();
			while (this.creepCampFrames.size() <= c) {
				final SpriteFrame frame = (SpriteFrame) this.ui.rootFrame.createFrameByType("SPRITE",
						"SmashMinimapCreepCamp", this.ui.rootFrame, "", 0);
				frame.setZDepth(0.5f);
				this.creepCampFrames.add(frame);
				this.creepCampModels.add(null);
			}
			final SpriteFrame frame = this.creepCampFrames.get(c);
			final boolean tough = levels >= toughThreshold;
			final String model = this.ui.rootFrame.getSkinField(tough ? "MinimapCreepCampTough" : "MinimapCreepCamp");
			if (!model.equals(this.creepCampModels.get(c))) {
				this.ui.rootFrame.setSpriteFrameModel(frame, model);
				startPulse(frame, pulseSpeed);
				this.creepCampModels.set(c, model);
			}
			final boolean middle = !tough && (levels >= middleThreshold);
			frame.setModelScale(MINIMAP_CREEP_CAMP_SCALE * (middle ? middleScale : 1));
			frame.setVertexColor(tough ? toughColor : (middle ? middleColor : weakColor));
			frame.setFramePointX(FramePoint.LEFT, this.ui.meleeUIMinimap.toMinimapX(camp.x));
			frame.setFramePointY(FramePoint.BOTTOM, this.ui.meleeUIMinimap.toMinimapY(camp.y));
			if (!frame.isVisible()) {
				frame.setSequence(0);
				frame.setVisible(true);
			}
			c++;
		}
		for (; c < this.creepCampFrames.size(); c++) {
			this.creepCampFrames.get(c).setVisible(false);
		}
	}

	/** A new model stands still at its own speed, also in a frame that is shown already. */
	static void startPulse(final SpriteFrame frame, final float speed) {
		frame.setAnimationSpeed(speed);
		frame.setSequence(0);
	}

	/** The marks of the camps pulse by their model's animation, slowed down or sped up by the data. */
	static float creepCampPulseSpeed(final Element minimap) {
		return Math.max(0, Math.min(2, minimapField(minimap, "MinimapCampPulseScale", 0.5f)));
	}

	private static float minimapField(final Element minimap, final String field, final float fallback) {
		return (minimap != null) && minimap.hasField(field) ? minimap.getFieldFloatValue(field) : fallback;
	}

	private static Color minimapColor(final Element minimap, final String field, final Color fallback) {
		if ((minimap == null) || !minimap.hasField(field)) {
			return fallback;
		}
		final String[] argb = minimap.getField(field).split(",");
		if (argb.length != 4) {
			return fallback;
		}
		return new Color(SafeParse.parseInt(argb[1]) / 255f, SafeParse.parseInt(argb[2]) / 255f,
				SafeParse.parseInt(argb[3]) / 255f, SafeParse.parseInt(argb[0]) / 255f);
	}

	/** A minimap bar button whose state lives elsewhere: a click advances it, a change from elsewhere redraws it. */
	private void setupMinimapToggle(final String buttonName, final java.util.function.IntSupplier getState,
			final java.util.function.IntConsumer setState,
			final java.util.function.Consumer<Runnable> onStateChanged, final String... statePrefixes) {
		final SimpleButtonFrame button = (SimpleButtonFrame) this.ui.rootFrame.getFrameByName(buttonName, 0);
		if (button == null) {
			return;
		}
		final Runnable applyState = () -> {
			final int current = getState.getAsInt();
			final String prefix = statePrefixes[Math.max(0, Math.min(current, statePrefixes.length - 1))];
			final boolean formation = prefix.startsWith("MiniMapFormation");
			button.setControlBackdrop(createMinimapButtonTexture(button, prefix + "Enabled"));
			button.setControlPushedBackdrop(
					createMinimapButtonTexture(button, prefix + (formation ? "EnabledPushed" : "Pushed")));
			button.setControlDisabledBackdrop(createMinimapButtonTexture(button, prefix + "Disabled"));
		};
		final Runnable redraw = () -> {
			applyState.run();
			button.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
		};
		applyState.run();
		onStateChanged.accept(redraw);
		button.setOnClick(() -> {
			setState.accept((Math.max(0, getState.getAsInt()) + 1) % statePrefixes.length);
			redraw.run();
		});
	}

	private UIFrame createMinimapButtonTexture(final SimpleButtonFrame button, final String skinKey) {
		// Not createTextureFrame: it also adds the frame to the root, which draws it whether or not the button is shown.
		final TextureFrame texture = new TextureFrame(button.getName() + skinKey, button, false,
				TextureFrame.DEFAULT_TEX_COORDS);
		texture.setTexture(this.ui.rootFrame.getSkinField(skinKey), this.ui.rootFrame);
		texture.setSetAllPoints(true);
		return texture;
	}

	void updateMinimapCameraFrame() {
		final ExtendViewport viewport = this.ui.uiViewport;
		this.ui.meleeUIMinimap.setScreenPixel(viewport.getWorldWidth() / viewport.getScreenWidth(),
				viewport.getWorldHeight() / viewport.getScreenHeight());
		this.ui.meleeUIMinimap.setCameraBounds(this.ui.cameraManager.getCameraBounds());
		frameView(this.ui.meleeUIMinimap, this.ui.war3MapViewer.worldScene.camera,
				this.ui.cameraManager.getShownTarget(), this.cornerPoint, this.cornerRay);
	}

	/**
	 * Measured on 1.29 at 1280x720: the frame is that of a view with a half width of the tangent of half the field of
	 * view and 2.2 times as wide as high, which is this part of the picture between the top bar and the console.
	 */
	private static final float FRAMED_PART = 0.95f;

	/**
	 * The minimap frames the ground the camera sees at the height of its target: an upright box round the target, as
	 * wide and high as the corners of the framed part of the view lie apart there.
	 */
	static void frameView(final MeleeUIMinimap minimap, final Camera camera, final Vector3 target, final Vector2 corner,
			final float[] ray) {
		float minX = Float.MAX_VALUE;
		float minY = Float.MAX_VALUE;
		float maxX = -Float.MAX_VALUE;
		float maxY = -Float.MAX_VALUE;
		// The world that is drawn beside the console, under the picture, does not count.
		final Rectangle view = camera.rect;
		final float halfWidth = view.width / 2;
		final float halfHeight = (view.height - camera.getBelow()) / 2;
		final float middleX = view.x + halfWidth;
		final float middleY = view.y + camera.getBelow() + halfHeight;
		for (int i = 0; i < 4; i++) {
			corner.set(middleX + ((i & 1) == 0 ? -halfWidth * FRAMED_PART : halfWidth * FRAMED_PART),
					middleY + ((i & 2) == 0 ? -halfHeight * FRAMED_PART : halfHeight * FRAMED_PART));
			camera.screenToWorldRay(ray, corner);
			// The edge of the view ends at its far corner where it does not reach that height before.
			final float fall = ray[5] - ray[2];
			final float along = fall == 0 ? 1 : (target.z - ray[2]) / fall;
			final float cut = (along >= 0) && (along <= 1) ? along : 1;
			final float x = ray[0] + (cut * (ray[3] - ray[0]));
			final float y = ray[1] + (cut * (ray[4] - ray[1]));
			minX = Math.min(minX, x);
			minY = Math.min(minY, y);
			maxX = Math.max(maxX, x);
			maxY = Math.max(maxY, y);
		}
		minimap.setCameraFrame(target.x, target.y, (maxX - minX) / 2, (maxY - minY) / 2);
	}

	/** Space goes to where the last alert of the local player happened (unit ready, building or research done). */
	public void noteAlertPosition(final int playerIndex, final float x, final float y) {
		if (playerIndex == this.ui.war3MapViewer.getLocalPlayerIndex()) {
			this.ui.getCameraManager().setQuickPosition(x, y);
		}
	}

	/**
	 * The "under attack" alert, as on 1.29: when an enemy hurts a unit the local player controls (its own, or one of a
	 * player sharing control with it) or a unit of an allied human player out of view, a sound by the local race (town
	 * or unit), a red minimap ping and Space jumping there; for the human ally also a message naming it. Allied
	 * computer and campaign players without shared control raise no alert at all. Not again for the same player within
	 * the alert delay of its last alert of the kind (building or unit), wherever that happened, and then Space keeps the last alert's place too.
	 */
	public void unitAttacked(final CUnit unit, final CUnit attacker) {
		final PresentationClock clock = this.ui.war3MapViewer.getPresentation();
		if (clock != null) {
			// The alert is judged on what the frames of the game say (the unit's place and owner, the players'
			// relations); the live objects are only named by their handles. Said where the simulation is, the
			// judging is the interface's.
			final int unitHandle = unit.getHandleId();
			final int unitSerial = unit.getCreationSerial();
			final int attackerHandle = attacker.getHandleId();
			final int attackerSerial = attacker.getCreationSerial();
			final LocalUiLink link = this.ui.isSimulationThreadCall() ? this.ui.war3MapViewer.localUiLink() : null;
			if (link == null) {
				this.ui.afterSimulation(
						() -> unitAttackedFromFrame(clock, unitHandle, unitSerial, attackerHandle, attackerSerial));
			}
			else {
				// an alert only draws and sounds; the step does not wait for it
				link.send(RenderEvent.FRAME_COMMAND,
						() -> unitAttackedFromFrame(clock, unitHandle, unitSerial, attackerHandle, attackerSerial));
			}
			return;
		}
		final CSimulation simulation = this.ui.war3MapViewer.simulation;
		final int localPlayerIndex = this.ui.war3MapViewer.getLocalPlayerIndex();
		final int owner = unit.getPlayerIndex();
		final CPlayer ownerPlayer = simulation.getPlayer(owner);
		if ((attacker.getPlayerIndex() == owner)
				|| ownerPlayer.hasAlliance(attacker.getPlayerIndex(), CAllianceType.PASSIVE)) {
			return;
		}
		final boolean own = (owner == localPlayerIndex)
				|| ownerPlayer.hasAlliance(localPlayerIndex, CAllianceType.SHARED_CONTROL);
		if (!own && !((ownerPlayer.getController() == CMapControl.USER)
				&& (ownerPlayer.getSlotState() == CPlayerSlotState.PLAYING)
				&& ownerPlayer.hasAlliance(localPlayerIndex, CAllianceType.PASSIVE)
				&& simulation.getPlayer(localPlayerIndex).hasAlliance(owner, CAllianceType.PASSIVE))) {
			return;
		}
		if (unit.isBuilding() && !unit.isAlarmActive()) {
			return;
		}
		raiseAttackAlert(owner, ownerPlayer.getName(), own, unit.isBuilding(), unit.getX(), unit.getY(),
				simulation.getGameTurnTick());
	}

	private void unitAttackedFromFrame(final PresentationClock clock, final int unitHandle, final int unitSerial,
			final int attackerHandle, final int attackerSerial) {
		final UiFrameState players = presentedPlayers();
		// The frame after the one on screen is the closest to the moment of the event; a unit made since has a row
		// only there.
		final SimFrame after = clock.frameAfter();
		final SimFrame before = clock.frameBefore();
		final SimFrame frame = (after != null) && (after.units.indexOf(unitHandle, unitSerial) >= 0) ? after : before;
		final int row = frame == null ? -1 : frame.units.indexOf(unitHandle, unitSerial);
		if ((row < 0) || (players == null)) {
			return;
		}
		final UnitFrameState units = frame.units;
		final int localPlayerIndex = this.ui.war3MapViewer.getLocalPlayerIndex();
		final int owner = units.owner[row];
		// An attacker the frames no longer have (it died or left in the meantime) cannot be told from an enemy.
		int attackerRow = units.indexOf(attackerHandle, attackerSerial);
		int attackerOwner = attackerRow < 0 ? -1 : units.owner[attackerRow];
		if (attackerRow < 0) {
			final SimFrame other = frame == after ? before : after;
			attackerRow = other == null ? -1 : other.units.indexOf(attackerHandle, attackerSerial);
			attackerOwner = attackerRow < 0 ? -1 : other.units.owner[attackerRow];
		}
		if ((attackerOwner >= 0) && ((attackerOwner == owner)
				|| (((players.alliancePassive[owner] >>> attackerOwner) & 1) != 0))) {
			return;
		}
		final boolean own = (owner == localPlayerIndex)
				|| (((players.allianceSharedControl[owner] >>> localPlayerIndex) & 1) != 0);
		if (!own && !((((players.userPlayingMask >>> owner) & 1) != 0)
				&& (((players.alliancePassive[owner] >>> localPlayerIndex) & 1) != 0)
				&& (((players.alliancePassive[localPlayerIndex] >>> owner) & 1) != 0))) {
			return;
		}
		final int flags = units.flags[row];
		final boolean building = (flags & UnitFrameState.BUILDING) != 0;
		if (building && ((flags & UnitFrameState.ALARM) == 0)) {
			return;
		}
		raiseAttackAlert(owner, players.playerName[owner], own, building, units.x[row], units.y[row], frame.tick);
	}

	private void raiseAttackAlert(final int owner, final String ownerName, final boolean own, final boolean town,
			final float x, final float y, final int tick) {
		if (isNearView(x, y) || isOnScreen(x, y)) {
			return;
		}
		if (this.attackNotifyDelay < 0) {
			readAttackNotifySettings();
		}
		final float now = tick * WarsmashConstants.SIMULATION_STEP_TIME;
		final int timer = (owner << 1) | (town ? 1 : 0);
		final float[] last = this.lastAttackAlerts.get(timer);
		if (last == null) {
			this.lastAttackAlerts.put(timer, new float[] { now, x, y });
		}
		else {
			if (!isAlertDue(now - last[0], x - last[1], y - last[2], this.attackNotifyDelay, own)) {
				return;
			}
			last[0] = now;
			last[1] = x;
			last[2] = y;
		}
		final String soundKey;
		if (own) {
			soundKey = town ? "TownAttackSound" : "UnderAttackSound";
		}
		else {
			soundKey = town ? "AllyTownUnderAttackSound" : "AllyUnderAttackSound";
			final String format = this.ui.rootFrame.getErrorString(town ? "Allytownattack" : "Allyunderattack");
			if ((format != null) && !format.isEmpty()) {
				this.ui.messages.showGameMessage(format.replace("%s", ownerName),
						MeleeUI.CHAT_MESSAGE_SECONDS);
			}
		}
		if (this.ui.rootFrame.hasSkinField(soundKey)) {
			final UnitSound sound = this.ui.war3MapViewer.getUiSounds()
					.getSound(this.ui.rootFrame.getSkinField(soundKey));
			if (sound != null) {
				sound.play(this.ui.uiScene.audioContext, 0, 0, 0);
			}
		}
		final int[] color = attackPingColor();
		pingMinimap(x, y, ATTACK_PING_SECONDS, color[0], color[1], color[2], MINIMAP_PING_BIRTH,
				MINIMAP_PING_STAND, MINIMAP_PING_DEATH, false);
		this.ui.getCameraManager().setQuickPosition(x, y);
	}

	/** Whether an alert may follow the last one of its kind, that long after it and that far from it. */
	static boolean isAlertDue(final float since, final float dx, final float dy, final float notifyDelay,
			final boolean own) {
		final boolean samePlace = ((dx * dx) + (dy * dy)) < (ATTACK_NOTIFY_SAME_PLACE_RANGE
				* ATTACK_NOTIFY_SAME_PLACE_RANGE);
		if (samePlace) {
			return since >= (notifyDelay * ATTACK_NOTIFY_SAME_PLACE_SCALE * (own ? 1 : 2));
		}
		return since >= (notifyDelay * ATTACK_NOTIFY_DELAY_SCALE);
	}

	private boolean isNearView(final float x, final float y) {
		final Vector3 middle = this.ui.getCameraManager().target;
		final float dx = x - middle.x;
		final float dy = y - middle.y;
		return ((dx * dx) + (dy * dy)) < (ATTACK_NOTIFY_VIEW_RANGE * ATTACK_NOTIFY_VIEW_RANGE);
	}

	private boolean isOnScreen(final float x, final float y) {
		MeleeUI.clickLocationTemp.set(x, y, this.ui.war3MapViewer.terrain.getGroundHeight(x, y));
		final Camera camera = this.ui.war3MapViewer.worldScene.camera;
		camera.worldToScreen(MeleeUI.screenCoordsVector, MeleeUI.clickLocationTemp);
		return WorldViewRect.contains(camera.rect, Gdx.graphics.getHeight(), MeleeUI.screenCoordsVector.x,
				MeleeUI.screenCoordsVector.y);
	}

	private void readAttackNotifySettings() {
		final CGameplayConstants constants = this.ui.war3MapViewer.simulation.getGameplayConstants();
		this.attackNotifyDelay = constants.getAttackNotifyDelay();
	}

	private int[] pingColor() {
		return pingColor("PingColor", 0, 255, 0);
	}

	private int[] attackPingColor() {
		return pingColor("PingAttackColor", 255, 0, 0);
	}

	private int[] pingColor(final String field, final int red, final int green, final int blue) {
		final Element pingColor = this.ui.war3MapViewer.miscData.get("PingColor");
		final int[] color = { red, green, blue };
		if ((pingColor != null) && pingColor.hasField(field)) {
			final String[] argb = pingColor.getField(field).split(",");
			if (argb.length == 4) {
				for (int i = 0; i < 3; i++) {
					color[i] = SafeParse.parseInt(argb[i + 1], color[i]);
				}
			}
		}
		return color;
	}

	/**
	 * Measured on 1.29: PingMinimap shows the model's stand, the ring with its arrows drawn in as notches, in the ping
	 * colour; PingMinimapEx keeps the arrows orbiting wide around the ring, as its birth does.
	 */
	public void pingMinimap(final float x, final float y, final float duration) {
		final int[] color = pingColor();
		pingMinimap(x, y, duration, color[0], color[1], color[2], MINIMAP_PING_STAND, MINIMAP_PING_STAND,
				MINIMAP_PING_DEATH, false);
	}

	public void pingMinimap(final float x, final float y, final float duration, final int red, final int green,
			final int blue, final boolean extraEffects) {
		pingMinimap(x, y, duration, red, green, blue, MINIMAP_PING_BIRTH, MINIMAP_PING_BIRTH, MINIMAP_PING_DEATH,
				extraEffects);
	}

	private void pingMinimap(final float x, final float y, final float duration, final int red, final int green,
			final int blue, final int firstSequence, final int sequence, final int deathSequence,
			final boolean wide) {
		if (Gdx.app.getType() == Application.ApplicationType.HeadlessDesktop) {
			// Nothing draws or animates the ping there, so it would never end and be given back.
			return;
		}
		final War3MapViewer viewer = this.ui.war3MapViewer;
		if (viewer.isFastForwarding()) {
			final int start = viewer.getSkipTick();
			viewer.getSkippedMoments().hold(new Object(), new SkippedMoments.Moment() {
				private float left(final int tick) {
					return duration - ((tick - start) * WarsmashConstants.SIMULATION_STEP_TIME);
				}

				@Override
				public boolean isOver(final int tick) {
					return left(tick) <= 0;
				}

				@Override
				public void show(final int tick) {
					pingMinimap(x, y, left(tick), red, green, blue, sequence, sequence, deathSequence, wide);
				}
			}, start);
			return;
		}
		SpriteFrame frame = freePings(wide).pollFirst();
		if (frame == null) {
			frame = (SpriteFrame) this.ui.rootFrame.createFrameByType("SPRITE", "SmashMinimapPing", this.ui.rootFrame,
					"", 0);
			frame.setScene(wide ? widePingScene() : pingScene());
			this.ui.rootFrame.setSpriteFrameModel(frame, this.ui.rootFrame.getSkinField("MinimapIndicator"));
			frame.setZDepth(0.5f);
			frame.setModelScale(MINIMAP_PING_SCALE);
		}
		frame.setVertexColor(new Color(red / 255f, green / 255f, blue / 255f, 1f));
		frame.setSequence(firstSequence);
		frame.setVisible(true);
		final MinimapPing ping = new MinimapPing();
		ping.frame = frame;
		ping.wide = wide;
		ping.x = x;
		ping.y = y;
		placePing(ping);
		ping.red = red;
		ping.green = green;
		ping.blue = blue;
		ping.sequence = sequence;
		ping.deathSequence = deathSequence;
		ping.expireMillis = TimeUtils.millis() + (long) (duration * 1000);
		this.minimapPings.add(ping);
	}

	/**
	 * The scene the pings are drawn in: the interface's own, cut to the minimap, as a ping's glow and arrows reach past
	 * the ring and a ping at the edge of the map must not be drawn over the world.
	 */
	private Scene pingScene() {
		if (this.pingScene == null) {
			this.pingScene = this.ui.war3MapViewer.addSimpleScene();
			this.pingScene.alpha = true;
			this.pingScene.clip = new Rectangle();
			placePingScene();
		}
		return this.pingScene;
	}

	private Scene widePingScene() {
		if (this.widePingScene == null) {
			this.widePingScene = this.ui.war3MapViewer.addSimpleScene();
			this.widePingScene.alpha = true;
		}
		return this.widePingScene;
	}

	private ArrayDeque<SpriteFrame> freePings(final boolean wide) {
		return wide ? this.freeWidePings : this.freeMinimapPings;
	}

	/** Puts the ping scene over the interface's and cuts it to the minimap's pixels. */
	private void placePingScene() {
		final Scene interfaceScene = this.ui.uiScene;
		final MeleeUIMinimap minimap = this.ui.meleeUIMinimap;
		// The pings go on while a cinematic has the minimap off the screen, and show again with it.
		this.pingScene.show = interfaceScene.show && ((minimap == null) || (minimap.pressedArea() != null));
		this.pingScene.camera.copyProjection(interfaceScene.camera);
		if (minimap == null) {
			return;
		}
		final Rectangle area = minimap.getDisplayArea();
		final ExtendViewport viewport = this.ui.uiViewport;
		final Rectangle screen = interfaceScene.camera.rect;
		// The interface scene shows 0.8 x 0.6 interface model units, more when the screen is wider or taller.
		final float width = 0.8f * (viewport.getWorldWidth() / viewport.getMinWorldWidth());
		final float height = 0.6f * (viewport.getWorldHeight() / viewport.getMinWorldHeight());
		final float left = (0.8f - width) / 2;
		// As the interface scene: a larger interface shows the bottom of the design, not its middle.
		final float bottom = height < 0.6f ? 0 : (0.6f - height) / 2;
		final float x0 = screen.x + (((GameUI.unconvertX(viewport, area.x) - left) / width) * screen.width);
		final float y0 = screen.y + (((GameUI.unconvertY(viewport, area.y) - bottom) / height) * screen.height);
		final float x1 = screen.x
				+ (((GameUI.unconvertX(viewport, area.x + area.width) - left) / width) * screen.width);
		final float y1 = screen.y
				+ (((GameUI.unconvertY(viewport, area.y + area.height) - bottom) / height) * screen.height);
		this.pingScene.clip.set(x0, y0, x1 - x0, y1 - y0);
	}

	List<SavedMinimapPing> capturePings() {
		final List<SavedMinimapPing> pings = new ArrayList<>();
		final long now = TimeUtils.millis();
		for (final MinimapPing ping : this.minimapPings) {
			if (!ping.dying && (now < ping.expireMillis)) {
				final SavedMinimapPing saved = new SavedMinimapPing();
				saved.x = ping.x;
				saved.y = ping.y;
				saved.secondsLeft = (ping.expireMillis - now) / 1000f;
				saved.red = ping.red;
				saved.green = ping.green;
				saved.blue = ping.blue;
				saved.sequence = ping.sequence;
				saved.deathSequence = ping.deathSequence;
				pings.add(saved);
			}
		}
		return pings;
	}

	void restorePings(final List<SavedMinimapPing> pings) {
		for (final SavedMinimapPing ping : pings) {
			pingMinimap(ping.x, ping.y, ping.secondsLeft, ping.red, ping.green, ping.blue, ping.sequence, ping.sequence,
					ping.deathSequence, false);
		}
	}

	void updateMinimapPings(final long currentMillis) {
		if (this.pingScene != null) {
			placePingScene();
		}
		if (this.widePingScene != null) {
			this.widePingScene.show = this.ui.uiScene.show;
			this.widePingScene.camera.copyProjection(this.ui.uiScene.camera);
		}
		for (int i = 0; i < this.minimapPings.size(); i++) {
			final MinimapPing ping = this.minimapPings.get(i);
			// A new layout of the interface moves the minimap, and takes a frame without points to its corner.
			placePing(ping);
			if (ping.dying) {
				if (ping.frame.isSequenceEnded()) {
					ping.frame.setVisible(false);
					freePings(ping.wide).add(ping.frame);
					this.minimapPings.remove(i--);
				}
			}
			else if (currentMillis >= ping.expireMillis) {
				ping.dying = true;
				ping.frame.setSequence(ping.deathSequence);
			}
			else if (ping.frame.isSequenceEnded()) {
				ping.frame.setSequence(ping.sequence);
			}
		}
	}

	private void placePing(final MinimapPing ping) {
		ping.frame.setFramePointX(FramePoint.LEFT, this.ui.meleeUIMinimap.toMinimapX(ping.x));
		ping.frame.setFramePointY(FramePoint.BOTTOM, this.ui.meleeUIMinimap.toMinimapY(ping.y));
	}

	private static final class MinimapPing {
		private SpriteFrame frame;
		private boolean wide;
		private float x;
		private float y;
		private int red;
		private int green;
		private int blue;
		private long expireMillis;
		private int sequence;
		private int deathSequence;
		private boolean dying;
	}
}
