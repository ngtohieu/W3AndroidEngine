package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;

import com.badlogic.gdx.graphics.Color;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABBuffSlow;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.LongMap;
import com.badlogic.gdx.math.Vector2;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.HandleIdSource;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.RemovableTriggerEvent;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedAddedFields;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedFormerly;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.interpreter.ast.scope.variableevent.CLimitOp;
import com.etheller.interpreter.ast.scope.variableevent.VariableEvent;
import com.etheller.interpreter.ast.util.JassProfiler;
import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.TextTag;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.RemovablePathingMapInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityGenericDoNothing;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemSightBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.channel.CAbilityChannelPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.channel.CAbilityChannelUnitOrPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.channel.ChannelAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellItems;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.listeners.CUnitSpellEffectListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CBuffEnsnare;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.handler.RandomTypeHandler;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.cargohold.CargoGround;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CImage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CMultiboard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CPlatformData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCommandEvents;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CTrackable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackInstant;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitAttackSettings;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAbilityCollisionProjectileListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAbilityProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAbilityProjectileListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAttackProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAttackProjectileMissile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CCollisionProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CJassProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CPseudoProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CSpellArtProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CStolenBuffProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.CBasePlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.CPlayerAPI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigStartLoc;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.AbilityRequirementData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CDestructableData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CPathingTextures;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CItemData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUpgradeData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search.TwoStagePathing;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapFlag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerColor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CFrameEventHandler;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandHost;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandLog;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRace;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.state.CGameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRaceManagerEntry;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRacePreference;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CFogModifierJassSingle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CFogModifierPass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CSightHeights;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CUnitVisionFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CQuestLog;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.state.FalseTimeOfDay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerJassBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerFacing;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerFlyHeight;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerSleepAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CUnitClock;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.AskedScriptLog;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentLightning;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.TextTagConfigType;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;

public class CSimulation implements CPlayerAPI, CFogMaskSettings, HandleIdSource, SavedAddedFields {
	private boolean scriptOrder;
	private boolean scriptTargetOrder;
	private boolean scriptPointOrder;
	private War3MapConfig mapConfig;
	private final CAbilityData abilityData;
	private final CUnitData unitData;
	private final CDestructableData destructableData;
	private final CItemData itemData;
	private final CUpgradeData upgradeData;
	private final List<CUnit> units;
	private final List<CUnit> newUnits;
	private static final int MAP_START_TICKS = 3;
	private boolean started;
	private int startUnitCount;
	private CUnitSlots unitSlots = new CUnitSlots();
	private final Map<War3ID, int[]> startTypeLastIndices = new HashMap<>();
	private final List<CUnit> removedUnits;
	private final List<CDestructable> destructables;
	private final List<CDestructable> removedDestructables;
	@SavedTransient
	private transient final CDestructableChanges destructableChanges = new CDestructableChanges();
	private final List<TextTag> scriptTextTags = new ArrayList<>();
	private final List<CImage> scriptImages = new ArrayList<>();
	private final List<CTrackable> trackables = new ArrayList<>();
	private final CCommandEvents commandEvents = new CCommandEvents();
	/** The multiboard drawn: the one shown last. */
	private volatile CMultiboard shownMultiboard;
	private volatile boolean multiboardsSuppressed;
	private final List<CItem> items;
	private final List<CPlayer> players;
	private final List<CPlayerUnitOrderExecutor> defaultPlayerUnitOrderExecutors;
	private final List<CEffect> projectiles;
	private final List<CEffect> newProjectiles;
	private final List<CUnitSpellEffectListener> spellEffectListeners = new ArrayList<>();
	private final HandleIdAllocator handleIdAllocator;
	@SavedTransient
	private transient final SimulationRenderController simulationRenderController;
	@SavedTransient
	private transient StepEndListener stepEndListener;
	private int gameTurnTick = 0;
	private boolean scriptStartPending = false;
	private int lastFogModifierPlace;
	private int buildOrders;
	private final PathingGrid pathingGrid;
	private final CTerrainData terrainData;
	@SavedTransient
	private CSightHeights sightHeights;
	private final CWorldCollision worldCollision;
	private final CPathfindingProcessor[] pathfindingProcessors;
	private CPathfindingProcessor.SharedGraph pathfindingGraph;
	/** Null unless the two-stage search is switched on (see TwoStagePathing). */
	private TwoStagePathing twoStagePathing;
	private final int mapVersion;
	/** The game the map is played in: 0 Reign of Chaos, 1 The Frozen Throne. */
	private final int mapGameVersion;
	private final GameDataConstants gameData;
	private final CGameplayConstants gameplayConstants;
	private final Random seededRandom;
	private final CHarmfulAreas harmfulAreas = new CHarmfulAreas();
	private final CComputerCasting computerCasting = new CComputerCasting();
	/** Null in a save from before they were kept, until its first step. */
	private CCreepCamps creepCamps = new CCreepCamps();
	/** Null in a save from before they were kept, until its first step. */
	private CWayGates wayGates = new CWayGates();
	/**
	 * Measured on 1.29: attack damage dice and the first swing's wait come from a random stream of their own, which
	 * SetRandomSeed sets as well, so the script's GetRandomInt calls and critters' wandering do not change them. Null
	 * in a save from before it was kept.
	 */
	private Random combatRandom;
	/**
	 * When the game started by the wall clock, in seconds since 1970 (UTC), and how far its local time was ahead of
	 * UTC: see {@link CGameStartTime}. A save from before they were kept goes on from the loading game's start.
	 */
	private long startTimeSeconds = CGameStartTime.BEFORE_KEPT.getSeconds();
	private int startTimeZoneOffset;
	private float currentGameDayTimeElapsed;
	private final Map<Integer, CUnit> handleIdToUnit = new HashMap<>();
	private final Map<Integer, CDestructable> handleIdToDestructable = new HashMap<>();
	private final Map<Integer, CItem> handleIdToItem = new HashMap<>();
	private final Map<Integer, CAbility> handleIdToAbility = new HashMap<>();
	/** By order id: whether the first Channel ability a unit got that answers to the order takes a point. */
	private Map<Integer, Boolean> channelOrderTakesPoint = new HashMap<>();
	/** The units that have or had an autocast ability, listed when first asked for. */
	@SavedTransient
	private transient Set<CUnit> autocasters;
	/** The game time the tick of the drawn facings was last worked out for, and that tick: every unit asks each step. */
	@SavedTransient
	private transient double drawnFacingTime;
	@SavedTransient
	private transient int drawnFacingTick;
	private CTimerQueue timerQueue = new CTimerQueue();
	@SavedTransient
	private transient CUnitClock unitClock;
	@SavedTransient
	private transient CListenerWalk listenerWalk;
	@SavedTransient
	private boolean inOrderlessCast;
	private CStructureLooks structureLooks;
	/** Where the transports and the units they carry can go, the water first. */
	@SavedTransient
	private transient CargoGround[] cargoGrounds;
	/** What the interface reads of script timers that revive heroes; a loaded game starts it again. */
	@SavedTransient
	private transient HeroRevivalWatch revivalWatch;
	@SavedTransient
	private transient HeroRevivalWatch.Probe revivalProbe;
	/** What the checksum keeps hashed of objects that seldom change; the game never reads it. */
	@SavedTransient
	transient SimulationChecksum.GameLines checksumLines;
	/** The queue as games saved before {@link #timerQueue} kept it, a sorted list; moved into that one when used. */
	private LinkedList<CTimer> activeTimers;
	private final List<CTimer> addedTimers = new ArrayList<>();
	private boolean firingTimers;
	private final List<Trigger> addedOnTickTriggers = new ArrayList<>();
	private final List<Trigger> removedOnTickTriggers = new ArrayList<>();
	private final LinkedList<Trigger> onTickTriggers = new LinkedList<>();
	@SavedTransient
	private transient CommandErrorListener commandErrorListener;
	private transient CPlayerCommandLog playerCommandLog;
	@SavedTransient
	private transient CPlayerCommandHost playerCommandHost;
	@SavedTransient
	private transient CFrameEventHandler frameEventHandler;
	private final CRegionManager regionManager;
	private final List<com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitInRangeEvent> unitInRangeEvents = new ArrayList<>();
	private final LongMap<com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CUnitVisionFogModifier> sharedVisions = new LongMap<>();
	/** How far, in hours, a clock that is set may be from an "equal to" limit it passes. */
	private static final float TIME_OF_DAY_TOLERANCE = 0.001f;
	/** Seconds after the exact moment at which a trigger runs, so that the time of day it reads is not before it. */
	private static final double TIME_OF_DAY_PAST_LIMIT = 1e-4;
	private final List<TimeOfDayEvent> timeOfDayVariableEvents = new ArrayList<>();
	private final List<GameStateVariableEvent> gameStateVariableEvents = new ArrayList<>();
	private final Map<CUnit, CTimerFlyHeight> flyHeightChanges = new HashMap<>();
	private final Map<CUnit, CTimerFacing> facingTurns = new HashMap<>();
	private final EnumMap<JassGameEventsWar3, List<CGlobalEvent>> eventTypeToEvents = new EnumMap<>(
			JassGameEventsWar3.class);
	private boolean timeOfDaySuspended;
	/** EnableDawnDusk; the dawn and dusk sounds it switches are not played here. */
	@SavedDefault("true")
	private boolean dawnDuskEnabled = true;
	private int divineInterventionGameState;
	private int disconnectedGameState;
	private float timeOfDayScale = 1.0f;
	private int allItemTypeSlots = -1;
	private int allUnitTypeSlots = -1;
	private FalseTimeOfDay falseTimeOfDay = null;
	private boolean daytime;
	private final Set<CDestructable> ownedTreeSet = new HashSet<>();
	private GlobalScope globalScope;
	@SavedTransient
	private boolean atWork;
	@SavedTransient
	private AskedScriptLog askedScriptLog;
	private Rectangle playableMapArea;
	private Rectangle entireMapBounds;
	private float[] defaultCameraBounds;
	private static final long COMBAT_SEED_SALT = 0x2545F4914F6CDD1DL;
	private static final String MISSILE_SPEED = "Missilespeed";
	private static final double SPELL_MISSILE_AT_ONCE_FLIGHT = 0.0995;
	private static final String MISSILE_HOMING = "MissileHoming";
	// read by the interface's thread for the minimap
	private volatile boolean fogMaskEnabled = true;
	private volatile boolean fogEnabled = true;
	private volatile boolean cheatRevealMap = false;
	private float cheatBuildSpeed = 1.0f;
	private boolean cheatUsed;
	private boolean saveLoaded;
	private final List<Runnable> postUpdateCallbacks = new ArrayList<>();
	private final Map<Integer, Runnable> queuedRequirementUpdates = new HashMap<>();
	private final List<Runnable> runningPostUpdateCallbacks = new ArrayList<>();
	private final CQuestLog questLog = new CQuestLog();
	private final CPlatformData platformData = new CPlatformData();
	private final CTerrainDeformations terrainDeformations = new CTerrainDeformations();
	private final CTerrainTypeChanges terrainTypeChanges = new CTerrainTypeChanges();
	private final EnumMap<JassGameEventsWar3, List<Trigger>> gameEventTriggers = new EnumMap<>(
			JassGameEventsWar3.class);
	private String saveBasicFilename = "";
	private RandomTypeHandler randomTypes;
	private final List<String> queuedCinematics = new ArrayList<>();
	/** The fog modifiers scripts have made that have not shown their state yet, in the order made; null for none. */
	private List<CFogModifierJassSingle> fogModifiersToShow;
	/** The expiry time of the exact timer whose callback runs now; NaN outside of one. */
	@SavedDefault("NaN")
	private double timerFiringExactTime = Double.NaN;
	private static final double STEP_REST_ROUNDING = 1e-3;
	/** Counts timer starts; orders timers due at the same time. */
	private long timerStarts;

	public CSimulation(final War3MapConfig config, final int mapVersion, final int mapGameVersion,
			final GameDataConstants gameData,
			final DataTable miscData,
			final ObjectData parsedUnitData, final ObjectData parsedItemData, final ObjectData parsedDestructableData,
			final ObjectData parsedAbilityData, final ObjectData parsedUpgradeData,
			final DataTable standardUpgradeEffectMeta, final SimulationRenderController simulationRenderController,
			final CPathingTextures pathingTextures, final PathingGrid pathingGrid, final CTerrainData terrainData, final Rectangle entireMapBounds,
			final Random seededRandom,
			final CommandErrorListener commandErrorListener) {
		this.mapVersion = mapVersion;
		this.mapGameVersion = mapGameVersion;
		this.gameData = gameData;
		this.gameplayConstants = new CGameplayConstants(miscData);
		this.simulationRenderController = simulationRenderController;
		this.pathingGrid = pathingGrid;
		this.abilityData = new CAbilityData(AbilityRequirementData.of(parsedAbilityData, this.gameplayConstants),
				mapGameVersion, gameData.getAbilityCompatibility());
		this.upgradeData = new CUpgradeData(this.gameplayConstants, parsedUpgradeData, standardUpgradeEffectMeta,
				mapGameVersion);
		this.itemData = new CItemData(parsedItemData, mapGameVersion);
		this.unitData = new CUnitData(this.gameplayConstants, parsedUnitData, this.abilityData, this.upgradeData,
				pathingTextures, mapGameVersion, gameData.getGameVersion());
		this.unitData.setTechEquivalents(this.itemData.getTechEquivalents());
		this.unitData.setTechEquivalentNames(this.itemData.getTechEquivalentNames());
		this.unitData.setItemData(this.itemData);
		this.destructableData = new CDestructableData(parsedDestructableData, pathingTextures);
		this.units = new ArrayList<>();
		this.newUnits = new ArrayList<>();
		this.removedUnits = new ArrayList<>();
		this.destructables = new ArrayList<>();
		this.removedDestructables = new ArrayList<>();
		this.items = new ArrayList<>();
		this.projectiles = new ArrayList<>();
		this.newProjectiles = new ArrayList<>();
		this.handleIdAllocator = new HandleIdAllocator();
		this.terrainData = terrainData;
		this.entireMapBounds = entireMapBounds;
		this.worldCollision = new CWorldCollision(entireMapBounds, this.gameplayConstants.getMaxCollisionRadius());
		this.regionManager = new CRegionManager(entireMapBounds, pathingGrid);
		// Created on first use; all of them share one node grid.
		this.pathfindingProcessors = new CPathfindingProcessor[this.gameData.getMaxPlayers()];
		this.seededRandom = seededRandom;
		this.combatRandom = new Random(combatSeed(seededRandom));
		this.players = new ArrayList<>();
		this.defaultPlayerUnitOrderExecutors = new ArrayList<>();
		final List<CPlayer> neutralPlayers = new ArrayList<>();
		// 1.29 gives Player(0) the id 0x100008: the game makes eight handles before the players. A player's handle
		// is made when the script first asks for it: the players the map's config asked for come first, in that
		// order, before the preplaced objects; the rest get theirs from Player() in the game.
		this.handleIdAllocator.skipHandleIds(8);
		final List<CBasePlayer> configAskedPlayers = new ArrayList<>();
		for (int i = 0; i < this.gameData.getMaxPlayers(); i++) {
			final CBasePlayer configPlayer = config.getPlayer(i);
			final War3MapConfigStartLoc startLoc = config.findStartLoc(configPlayer.getStartLocationIndex());
			CRace defaultRace = null;
			final boolean randomRace = configPlayer.isRacePrefSet(this.gameData.getRaceManager().getRandomRacePreference())
					|| (config.isMapFlagSet(CMapFlag.MAP_RANDOM_RACES) && configPlayer.isRaceSelectable());
			if (randomRace) {
				final CRaceManagerEntry raceEntry = this.gameData.getRaceManager()
						.get(seededRandom.nextInt(this.gameData.getRaceManager().getEntryCount()));
				defaultRace = this.gameData.getRaceManager().getRace(raceEntry.getRaceId());
			} else {
				for (int j = 0; j < this.gameData.getRaceManager().getEntryCount(); j++) {
					final CRaceManagerEntry entry = this.gameData.getRaceManager().get(j);
					final CRace race = this.gameData.getRaceManager().getRace(entry.getRaceId());
					final CRacePreference racePreference = this.gameData.getRaceManager()
							.getRacePreferenceById(entry.getRacePrefId());
					if (configPlayer.isRacePrefSet(racePreference)) {
						defaultRace = race;
						break;
					}
				}
			}
			if ((defaultRace == null) && (i < (this.gameData.getMaxPlayers() - 4))) {
				// Measured: the original gives a slot without a race a random one.
				final CRaceManagerEntry raceEntry = this.gameData.getRaceManager()
						.get(seededRandom.nextInt(this.gameData.getRaceManager().getEntryCount()));
				defaultRace = this.gameData.getRaceManager().getRace(raceEntry.getRaceId());
			}
			final CPlayer newPlayer = new CPlayer(defaultRace, new float[] { (startLoc == null) ? 0 : startLoc.getX(), (startLoc == null) ? 0 : startLoc.getY() },
					configPlayer, new CPlayerFogOfWar(pathingGrid));
			newPlayer.setAIDifficulty(configPlayer.getAIDifficulty());
			// Measured: only the players who take part start with the map's food ceiling, the rest keep 100.
			if (((newPlayer.getController() == CMapControl.USER) || (newPlayer.getController() == CMapControl.COMPUTER))
					&& !configPlayer.getConfigPlayerStates().containsKey(CPlayerState.FOOD_CAP_CEILING)) {
				newPlayer.initFoodCapCeiling(this.gameplayConstants.getFoodCeiling());
			}
			if (configPlayer.getHandleId() != 0) {
				configAskedPlayers.add(configPlayer);
			}
			this.players.add(newPlayer);
			this.defaultPlayerUnitOrderExecutors.add(new CPlayerUnitOrderExecutor(this, i));
			if (((newPlayer.getController() == CMapControl.NEUTRAL)
					|| (newPlayer.getController() == CMapControl.RESCUABLE))
					&& (i < (this.gameData.getMaxPlayers() - 4))) {
				neutralPlayers.add(newPlayer);
			}
		}
		configAskedPlayers.sort((a, b) -> Integer.compare(a.getHandleId(), b.getHandleId()));
		for (final CBasePlayer configPlayer : configAskedPlayers) {
			this.players.get(configPlayer.getId()).setHandleId(this.handleIdAllocator.createHandleId());
		}
		final CPlayer neutralAggressive = this.players.get(this.players.size() - 4);
		neutralAggressive.setNameOfGame(miscData.getLocalizedString("WESTRING_PLAYER_NA"));
		neutralAggressive.setPlayerState(this, CPlayerState.GIVES_BOUNTY, 1);
		this.players.get(this.players.size() - 3).setNameOfGame(miscData.getLocalizedString("WESTRING_PLAYER_NV"));
		final CPlayer neutralExtra = this.players.get(this.players.size() - 2);
		neutralExtra.setNameOfGame(miscData.getLocalizedString("WESTRING_PLAYER_NE"));
		// Measured on 1.29: Neutral Extra and Neutral Passive give bounty too, only Neutral Victim does not.
		neutralExtra.setPlayerState(this, CPlayerState.GIVES_BOUNTY, 1);
		final CPlayer neutralPassive = this.players.get(this.players.size() - 1);
		neutralPassive.setNameOfGame(miscData.getLocalizedString("WESTRING_PLAYER_NP"));
		neutralPassive.setPlayerState(this, CPlayerState.GIVES_BOUNTY, 1);

		for (int i = 0; i < this.gameData.getMaxPlayers(); i++) {
			final CPlayer cPlayer = this.players.get(i);
			cPlayer.setAlliance(neutralPassive, CAllianceType.PASSIVE, true);
			neutralPassive.setAlliance(cPlayer, CAllianceType.PASSIVE, true);
			// Neutral and rescuable slots are passive only with the slots the map uses and with Neutral Passive,
			// not with unused slots nor Neutral Hostile, Victim or Extra.
			if ((cPlayer != neutralPassive) && ((i >= (this.gameData.getMaxPlayers() - 4))
					|| (cPlayer.getController() == CMapControl.NONE))) {
				continue;
			}
			for (final CPlayer otherNeutral : neutralPlayers) {
				cPlayer.setAlliance(otherNeutral, CAllianceType.PASSIVE, true);
				otherNeutral.setAlliance(cPlayer, CAllianceType.PASSIVE, true);
			}
		}

		if (config.isLobbyTeams()) {
			// Team mates chosen in game setup start allied with shared vision and allied victory, as in the original.
			for (int i = 0; i < this.gameData.getMaxPlayers(); i++) {
				final CBasePlayer configPlayer = config.getPlayer(i);
				if (configPlayer.getSlotState() != CPlayerSlotState.PLAYING) {
					continue;
				}
				for (int j = 0; j < this.gameData.getMaxPlayers(); j++) {
					final CBasePlayer otherPlayer = config.getPlayer(j);
					if ((i != j) && (otherPlayer.getSlotState() == CPlayerSlotState.PLAYING)
							&& (otherPlayer.getTeam() == configPlayer.getTeam())) {
						final CPlayer player = this.players.get(i);
						final CPlayer teamMate = this.players.get(j);
						player.setAlliance(teamMate, CAllianceType.PASSIVE, true);
						player.setAlliance(teamMate, CAllianceType.HELP_REQUEST, true);
						player.setAlliance(teamMate, CAllianceType.HELP_RESPONSE, true);
						player.setAlliance(teamMate, CAllianceType.SHARED_XP, true);
						player.setAlliance(teamMate, CAllianceType.SHARED_SPELLS, true);
						player.setAlliance(teamMate, CAllianceType.SHARED_VISION, true);
						player.setPlayerState(this, CPlayerState.ALLIED_VICTORY, 1);
					}
				}
			}
		}
		for (final CPlayer player : this.players) {
			// No unit is made yet; each is asked when it is.
			player.takeVisionSharingChanged();
		}
		this.mapConfig = config;
		if (config.isMapFlagSet(CMapFlag.MAP_SHARED_ADVANCED_CONTROL)) {
			for (int i = 0; i < this.gameData.getMaxPlayers(); i++) {
				final CBasePlayer configPlayer = config.getPlayer(i);
				if (configPlayer.getSlotState() != CPlayerSlotState.PLAYING) {
					continue;
				}
				for (int j = 0; j < this.gameData.getMaxPlayers(); j++) {
					final CBasePlayer otherPlayer = config.getPlayer(j);
					if ((i != j) && (otherPlayer.getSlotState() == CPlayerSlotState.PLAYING)
							&& (otherPlayer.getTeam() == configPlayer.getTeam())) {
						this.players.get(i).setAlliance(this.players.get(j), CAllianceType.SHARED_CONTROL, true);
						this.players.get(i).setAlliance(this.players.get(j), CAllianceType.SHARED_ADVANCED_CONTROL,
								true);
					}
				}
			}
		}
		if (config.isMapFlagSet(CMapFlag.MAP_FOG_ALWAYS_VISIBLE)) {
			this.fogEnabled = false;
			this.fogMaskEnabled = false;
		}
		else if (config.isMapFlagSet(CMapFlag.MAP_FOG_MAP_EXPLORED)) {
			this.fogMaskEnabled = false;
		}

		this.commandErrorListener = commandErrorListener;

		final CTimer fogUpdateTimer = new FogUpdateTimer();
		fogUpdateTimer.setRepeats(true);
		fogUpdateTimer.setTimeoutTime(CFogModifier.FOG_UPDATE_TIME);
		fogUpdateTimer.start(this);
		// The levels of the whole terrain are read here, while the map loads, rather than in the first fog update.
		renewSightHeights();
		this.stepEndListener = SimFrameWriter.installFromProperties(this);
	}
	
	public char getTileset() {
		return this.terrainData.getTileset();
	}

	public CTerrainData getTerrainData() {
		return this.terrainData;
	}

	public CUnitData getUnitData() {
		return this.unitData;
	}

	public CUpgradeData getUpgradeData() {
		return this.upgradeData;
	}

	public CAbilityData getAbilityData() {
		return this.abilityData;
	}

	public CDestructableData getDestructableData() {
		return this.destructableData;
	}

	public CItemData getItemData() {
		return this.itemData;
	}

	/**
	 * Also the units created during the current step, which join the unit list only at the next step.
	 */
	public List<CUnit> getUnitsIncludingNew() {
		final List<CUnit> all = new ArrayList<>(this.units);
		all.addAll(this.newUnits);
		return all;
	}

	/**
	 * The list getUnitsIncludingNew copies, without the copy: a view of the units and the new ones as they are now,
	 * which a unit created later in the walk does not join. Only for a walk during which the unit lists change by
	 * nothing but units being created (a filter or a callback of a script), as removal and joining wait for the end
	 * of the step.
	 */
	public List<CUnit> viewUnitsIncludingNew() {
		return new com.etheller.warsmash.util.JoinedListView<>(this.units, this.newUnits);
	}

	/** The place of a unit that is gone goes to the next unit made. */
	void freeUnitSlot(final CUnit unit) {
		this.unitSlots.free(unit.getSlot());
	}

	/** How many units the game has made so far; a number that moves on whenever one is made. */
	public int getUnitCreationCount() {
		return this.unitCreationCount;
	}

	/** The number of a build order that is begun: which of two begun in one step was given later. */
	public int countBuildOrder() {
		return ++this.buildOrders;
	}

	public List<CUnit> getUnits() {
		SimThreadGuard.assertSim();
		return this.units;
	}

	/** The units, also new ones, that have an ability with an autocast, on or off; some may have lost it since. */
	Collection<CUnit> getAutocasters() {
		if (this.autocasters == null) {
			this.autocasters = new LinkedHashSet<>();
			for (final CUnit unit : viewUnitsIncludingNew()) {
				if (hasAutocast(unit)) {
					this.autocasters.add(unit);
				}
			}
		}
		return this.autocasters;
	}

	private static boolean hasAutocast(final CUnit unit) {
		final List<CAbility> abilities = unit.getAbilities();
		for (int i = 0, n = abilities.size(); i < n; i++) {
			if (abilities.get(i) instanceof CAutocastAbility) {
				return true;
			}
		}
		return false;
	}

	/** Units made since the unit list was last joined by the new ones (during the step, after the unit update). */
	public List<CUnit> getPendingNewUnits() {
		return this.newUnits;
	}

	public SimulationRenderController getSimulationRenderController() {
		return this.simulationRenderController;
	}

	public List<CItem> getItems() {
		SimThreadGuard.assertSim();
		return this.items;
	}

	public CDestructable getDestructable(final int handleId) {
		SimThreadGuard.assertSim();
		return this.handleIdToDestructable.get(handleId);
	}

	public List<CDestructable> getDestructables() {
		return this.destructables;
	}

	public CDestructableChanges getDestructableChanges() {
		return this.destructableChanges;
	}

	/** A saved game was read into this one; the list of an older one still holds what was removed before it was saved. */
	public void destructablesRestored() {
		// A removed one was read into the later one that got its id, which is in such a list twice.
		final Set<CDestructable> inOrder = new LinkedHashSet<>(this.destructables);
		this.destructables.clear();
		this.destructables.addAll(inOrder);
		dropRemovedDestructables();
		this.destructableChanges.restart();
	}

	private void dropRemovedDestructables() {
		this.destructables.removeIf(destructable -> {
			if (!destructable.isRemovedFromGame()) {
				return false;
			}
			this.destructableChanges.addRemoved(destructable);
			return true;
		});
	}

	public static final byte TIMER_NOT_QUEUED = 0;
	public static final byte TIMER_ADDED = 1;
	public static final byte TIMER_ACTIVE = 2;

	// A timer knows which of the two lists holds it, so one that is in neither is not searched for in them.
	private void removeFromQueues(final CTimer timer) {
		final byte state = timer.getQueueState();
		if (state == TIMER_ADDED) {
			this.addedTimers.remove(timer);
		}
		else if (state == TIMER_ACTIVE) {
			timers().remove(timer);
		}
		timer.setQueueState(TIMER_NOT_QUEUED);
	}

	public void registerTimer(final CTimer timer) {
		if (this.firingTimers && (timer.getEngineFireTick() <= this.gameTurnTick) && timer.canFireInCurrentTick()) {
			internalRegisterTimer(timer);
			return;
		}
		removeFromQueues(timer);
		this.addedTimers.add(timer);
		timer.setQueueState(TIMER_ADDED);
	}

	/** A new timeout for a timer, counted from when it was started; a running one is queued again under it. */
	public void changeTimerTimeout(final CTimer timer, final float timeout) {
		timer.resetTimeoutTime(timeout);
		if (timer.isRunning()) {
			registerTimer(timer);
		}
	}

	public void unregisterTimer(final CTimer timer) {
		// Removed at once: a timer paused by another timer's callback must not fire later in the same tick (1.29).
		removeFromQueues(timer);
	}

	/** Whether the program is the script of a computer player that is paused. */
	public boolean isPausedComputerScript(final GlobalScope scope) {
		if (scope == this.globalScope) {
			return false;
		}
		for (final CPlayer player : this.players) {
			final JassAIEnvironment aiScript = player.getAiScript();
			if ((aiScript != null) && (aiScript.getGlobalScope() == scope)) {
				return aiScript.isPaused();
			}
		}
		return false;
	}

	/** Drops the wake-ups of threads that sleep in a script program no longer run. */
	public void unregisterSleepTimersOf(final GlobalScope scope) {
		final Predicate<CTimer> ofScope = timer -> (timer instanceof CTimerSleepAction)
				&& (((CTimerSleepAction) timer).getSleepingThread().globalScope == scope);
		final Predicate<CTimer> dropped = timer -> {
			if (ofScope.test(timer)) {
				timer.setQueueState(TIMER_NOT_QUEUED);
				return true;
			}
			return false;
		};
		this.addedTimers.removeIf(dropped);
		timers().removeIf(dropped);
	}

	private void internalRegisterTimer(final CTimer timer) {
		removeFromQueues(timer);
		timer.setQueueState(TIMER_ACTIVE);
		timers().add(timer);
	}

	/**
	 * The timer part of a step: timers started since the last one join the queue, then every timer due by this step
	 * fires in order of its tick and, within a tick, of its time (start order for the same time).
	 */
	void fireDueTimers() {
		for (final CTimer timer : this.addedTimers) {
			// the list is cleared below, so the timer must not be searched for in it
			timer.setQueueState(TIMER_NOT_QUEUED);
			internalRegisterTimer(timer);
		}
		this.addedTimers.clear();
		this.firingTimers = true;
		try {
			final CTimerQueue queue = timers();
			while (!queue.isEmpty() && (queue.peek().getEngineFireTick() <= this.gameTurnTick)) {
				final CTimer due = queue.poll();
				due.setQueueState(TIMER_NOT_QUEUED);
				due.fire(this);
			}
		}
		finally {
			this.firingTimers = false;
		}
	}

	public CUnit internalCreateUnit(final War3ID typeId, final int playerIndex, final float x, final float y,
			final float facing, final ArgbImage buildingPathingPixelMap, int editorConfigHitPointPercent,
			int editorConfigManaAmount) {
		final CUnit unit = this.unitData.create(this, playerIndex, typeId, x, y, facing, buildingPathingPixelMap,
				this.handleIdAllocator, editorConfigHitPointPercent, editorConfigManaAmount);
		this.newUnits.add(unit);
		CUnitStats.startNewUnitRegen(unit, this);
		this.handleIdToUnit.put(unit.getHandleId(), unit);
		if (!this.started) {
			final int[] typeLast = this.startTypeLastIndices.computeIfAbsent(typeId, id -> new int[1]);
			typeLast[0] = this.startUnitCount;
			unit.setStartCreation(this.startUnitCount++, typeLast);
		}
		unit.setSlot(this.unitSlots.take(!this.started));
		return unit;
	}

	public CDestructable internalCreateDestructable(final War3ID typeId, final float x, final float y,
			final RemovablePathingMapInstance pathingInstance, final RemovablePathingMapInstance pathingInstanceDeath) {
		final CDestructable dest = this.destructableData.create(this, typeId, x, y, this.handleIdAllocator,
				pathingInstance, pathingInstanceDeath);
		this.handleIdToDestructable.put(dest.getHandleId(), dest);
		this.worldCollision.addDestructable(dest);
		this.destructables.add(dest);
		dest.setBlighted(this, dest.checkIsOnBlight(this));
		return dest;
	}

	public CItem internalCreateItem(final War3ID alias, final float unitX, final float unitY) {
		final CItem item = this.itemData.create(this, alias, unitX, unitY, this.handleIdAllocator.createHandleId());
		// Measured on 1.29: an item takes one image pool number, a destructable none.
		item.setShadowPoolIds(new int[] { this.handleIdAllocator.createImageId() });
		this.handleIdToItem.put(item.getHandleId(), item);
		this.items.add(item);
		this.worldCollision.addItem(item);
		return item;
	}

	/**
	 * A living unit's shadow takes image pool numbers; measured on 1.29, a unit gives them back when it dies (a corpse
	 * has no shadow), so they take them again when they come back to life.
	 */
	public void takeShadowPoolIds(final CUnit unit) {
		final int imageCount = this.unitData.getShadowImageCount(unit.getTypeId());
		if ((imageCount == 0) || unit.hasShadowPoolIds()) {
			return;
		}
		final int[] imageIds = new int[imageCount];
		for (int i = 0; i < imageCount; i++) {
			imageIds[i] = this.handleIdAllocator.createImageId();
		}
		unit.setShadowPoolIds(imageIds);
	}

	public CItem createItem(final War3ID alias, final float unitX, final float unitY) {
		if (this.itemData.getItemType(alias) == null) {
			return null;
		}
		float x = unitX;
		float y = unitY;
		if (this.pathingGrid.contains(x, y) && !this.pathingGrid.isPathable(x, y, PathingGrid.PathingType.WALKABLE)) {
			final Vector2 spot = findItemSpot(unitX, unitY,
					(cx, cy) -> this.pathingGrid.isPathable(cx, cy, PathingGrid.PathingType.WALKABLE));
			if (spot != null) {
				x = spot.x;
				y = spot.y;
			}
		}
		final CItem item = this.simulationRenderController.createItem(this, alias, x, y);
		if (item != null) {
			item.setCreatedTick(this.gameTurnTick);
		}
		return item;
	}

	private static final int ITEM_SPOT_RINGS = 31;

	/**
	 * Where an item goes whose point is not free: the centre of a free cell, on the cliff level of the point, on the
	 * nearest square ring of cells round it, or null. Measured on 1.29: within a ring the first free cell wins, walking
	 * the ring from its second cell on the low-y side towards +x, then up the +x side, back along the high-y side and
	 * down the -x side.
	 */
	Vector2 findItemSpot(final float x, final float y, final ItemSpotTest free) {
		final int level = this.terrainData.getNearestLayerHeight(x, y);
		for (int ring = 1; ring <= ITEM_SPOT_RINGS; ring++) {
			final int steps = ring * 8;
			for (int n = 0; n < steps; n++) {
				final int k = (n + 1) % steps;
				final int side = k / (ring * 2);
				final int along = k % (ring * 2);
				final int i;
				final int j;
				switch (side) {
				case 0:
					i = -ring + along;
					j = -ring;
					break;
				case 1:
					i = ring;
					j = -ring + along;
					break;
				case 2:
					i = ring - along;
					j = ring;
					break;
				default:
					i = -ring;
					j = ring - along;
					break;
				}
				final float spotX = x + (i * 32);
				final float spotY = y + (j * 32);
				if (!this.pathingGrid.contains(spotX, spotY) || !free.isFree(spotX, spotY)) {
					continue;
				}
				final float centerX = this.pathingGrid.getWorldX(this.pathingGrid.getCellX(spotX));
				final float centerY = this.pathingGrid.getWorldY(this.pathingGrid.getCellY(spotY));
				if (this.terrainData.getNearestLayerHeight(centerX, centerY) == level) {
					return new Vector2(centerX, centerY);
				}
			}
		}
		return null;
	}

	interface ItemSpotTest {
		boolean isFree(float x, float y);
	}

	public void updateItemModel(CItem item) {
		this.simulationRenderController.updateItemModel(item);
	}

	public CUnit createUnit(final War3ID typeId, final int playerIndex, final float x, final float y,
			final float facing) {
		return this.createUnit(typeId, playerIndex, x, y, facing, false);
	}

	public CUnit createUnit(final War3ID typeId, final int playerIndex, final float x, final float y,
			final float facing, final boolean constructing) {
		if (this.unitData.getUnitType(typeId) == null) {
			return null;
		}
		final CUnit createdUnit = this.simulationRenderController.createUnit(this, typeId, playerIndex, x, y, facing);
		if (createdUnit != null) {
			createdUnit.setCreationOrder(++this.unitCreationCount);
			createdUnit.initSightCap(this);
			takeShadowPoolIds(createdUnit);
			if (this.unitData.hasUberSplat(typeId)) {
				createdUnit.setUbersplatPoolIds(this.handleIdAllocator.createImageId(),
						this.handleIdAllocator.createUbersplatId());
			}
			createdUnit.setConstructing(constructing);
			setupCreatedUnit(createdUnit);
			// Measured on 1.29: making a unit that can attack takes one number from the combat random stream.
			if (!createdUnit.getCurrentAttacks().isEmpty()) {
				getCombatRandom().nextInt();
			}
			final float handicap = getPlayer(playerIndex).getHandicap();
			if (handicap != 1f) {
				createdUnit.setHandicap(handicap);
			}
			if (isNeutralAggressive(playerIndex) && !createdUnit.isBuilding()) {
				createdUnit.setGuardPosition(x, y);
			}
			if (createdUnit.getCollisionRectangle() == null) {
				this.worldCollision.addUnit(createdUnit);
			} // else the unit was probably injected into collision before default behaviors
			if (createdUnit.isGuarding()) {
				createdUnit.joinCreepCamp(this);
			}
			joinCreepCamps(createdUnit);
			createdUnit.performDefaultBehavior(this);
			// Fog is recomputed once a second; without this a script could not order a unit it just made against
			// anything, because the new unit would not yet see its target.
			if (!this.deferNewUnitFog) {
				updateFogOfWarOfNewUnit(createdUnit);
			}
			createdUnit.onCreatedNightSleep(this);
			createdUnit.startSightGlides();
			if (createdUnit.isHero()) {
				heroCreateEvent(createdUnit);
			}
			if (!constructing) {
				createdUnit.fireOrderEventsOfFirstAutocast(this);
			}
		}
		return createdUnit;
	}

	private void updateFogOfWarOfNewUnit(final CUnit unit) {
		unit.updateFogOfWar(this);
		// Players the owner shares its vision with see the new unit at once too (measured on 1.29).
		final CPlayer owner = getPlayer(unit.getPlayerIndex());
		for (final CPlayer receiver : this.players) {
			if ((receiver != owner) && sharesVision(owner, receiver)) {
				unit.updateFogOfWar(this, receiver.getFogOfWar());
			}
		}
	}

	private Vector2 findBuildingPlace(final CUnitType unitType, final int playerIndex, final float x, final float y) {
		final Vector2 onMap = placeOutsidePlayableArea(unitType, x, y, true, new boolean[1]);
		return CBuildingPlaceSearch.find(this, unitType, playerIndex, onMap.x, onMap.y);
	}

	public void setPlayableMapArea(final Rectangle playableMapArea) {
		this.playableMapArea = playableMapArea;
	}

	/** The map's playable area, fixed once the map has loaded; scripts read it here, not from the terrain. */
	public Rectangle getPlayableMapArea() {
		return this.playableMapArea;
	}

	/** Whether the terrain at the point can be walked on, as the script native reads it; units and trees do not count. */
	public boolean isTerrainWalkable(final float x, final float y) {
		return this.playableMapArea.contains(x, y) && !PathingGrid.PathingFlags
				.isPathingFlag(this.pathingGrid.getTerrainPathing(x, y), PathingGrid.PathingFlags.UNWALKABLE);
	}

	public Rectangle getEntireMapBounds() {
		return this.entireMapBounds;
	}

	/** The camera bounds the map file names (minX, minY, maxX, maxY ...); null when none were given. */
	public void setDefaultCameraBounds(final float[] bounds) {
		this.defaultCameraBounds = bounds == null ? null : bounds.clone();
	}

	public float[] getDefaultCameraBounds() {
		return this.defaultCameraBounds;
	}

	/**
	 * Measured: a point outside the playable area is first cut back into the map's 32 cell grid. A building is then
	 * only clamped to the map (on its 64 grid, its far edge one cell in). A flyer goes to the nearest playable cell and,
	 * when it was out on one side only, slides along that edge by the number of cells it was out (33 past the right
	 * edge ends one cell up, 64 past two); out on two sides it is just clamped, and past the top of the map it is only
	 * clamped to the map. A land unit is only clamped to the map and then pushed off unwalkable ground as usual.
	 */
	private Vector2 placeOutsidePlayableArea(final CUnitType unitType, final float x, final float y,
			final boolean building, final boolean[] exact) {
		final PathingGrid grid = this.pathingGrid;
		final int width = grid.getWidth();
		final int height = grid.getHeight();
		final float worldX = grid.getWorldXFromCorner(0);
		final float worldY = grid.getWorldYFromCorner(0);
		if (building) {
			return new Vector2(Math.max(worldX, Math.min(worldX + (width * 32f) - 64f, x)),
					Math.max(worldY, Math.min(worldY + (height * 32f) - 64f, y)));
		}
		final int cellX = Math.max(0, Math.min(width - 1, (int) Math.floor((x - worldX) / 32f)));
		final int cellY = Math.max(0, Math.min(height - 1, (int) Math.floor((y - worldY) / 32f)));
		final int minX = Math.round((this.playableMapArea.x - worldX) / 32f);
		final int minY = Math.round((this.playableMapArea.y - worldY) / 32f);
		final int maxX = Math.round((this.playableMapArea.x + this.playableMapArea.width - worldX) / 32f) - 1;
		final int maxY = Math.round((this.playableMapArea.y + this.playableMapArea.height - worldY) / 32f) - 1;
		final float originX = worldX + (cellX * 32f);
		final float originY = worldY + (cellY * 32f);
		if (unitType.getMovementType() != PathingGrid.MovementType.FLY) {
			// A land unit only loses what lies beyond the map; the unit nudge then looks for a free cell within its
			// own search range and leaves the unit where it is when there is none.
			return new Vector2(Math.max(worldX, Math.min(worldX + (width * 32f) - 32f, x)),
					Math.max(worldY, Math.min(worldY + (height * 32f) - 32f, y)));
		}
		if (y >= (worldY + (height * 32f))) {
			exact[0] = true;
			return new Vector2(originX, originY);
		}
		exact[0] = true;
		final int clampX = Math.max(minX, Math.min(maxX, cellX));
		final int clampY = Math.max(minY, Math.min(maxY, cellY));
		float placeX = worldX + (clampX * 32f);
		float placeY = worldY + (clampY * 32f);
		final boolean outX = cellX != clampX;
		final boolean outY = cellY != clampY;
		if (outX && !outY) {
			final int slide = cellX < minX ? minX - cellX : cellX - maxX;
			placeY += (cellX < minX ? -slide : slide) * 32f;
		}
		else if (outY && !outX) {
			final int slide = cellY < minY ? minY - cellY : cellY - (maxY + 1);
			placeX += (cellY < minY ? slide : -slide) * 32f;
		}
		return new Vector2(placeX, placeY);
	}

	private boolean deferNewUnitFog;
	private int unitCreationCount;
	private int orderCount;
	private transient boolean lateCreationRegionEvents;

	int nextOrderNumber() {
		return ++this.orderCount;
	}

	/**
	 * Measured on Reforged 3.0.1 (Lua maps) and on 1.29: the enter-region events of a created unit are delivered after the
	 * script that created it has finished, to the triggers that were registered when the unit was created, the latest
	 * registered first.
	 */
	public void setLateCreationRegionEvents(final boolean late) {
		this.lateCreationRegionEvents = late;
		installLateEventHook();
	}

	private void installLateEventHook() {
		if (this.lateCreationRegionEvents && (this.globalScope != null)) {
			this.globalScope.setThreadEndHook(() -> {
				for (final CUnit unit : this.regionManager.takeLateUnits()) {
					CUnitUpdate.deliverRegionEvents(unit, this);
				}
			});
		}
	}

	/** A unit a spell or an item calls, or a script restores from a game cache; it plays its birth. */
	public CUnit createUnitSimple(final War3ID typeId, final int playerIndex, final float x, final float y,
			final float facing) {
		return createUnitSimple(typeId, playerIndex, x, y, facing, true);
	}

	/** Measured on 1.29: a unit a script creates stands at once, without the birth of its model. */
	public CUnit createUnitByScript(final War3ID typeId, final int playerIndex, final float x, final float y,
			final float facing) {
		return createUnitSimple(typeId, playerIndex, x, y, facing, false);
	}

	private CUnit createUnitSimple(final War3ID typeId, final int playerIndex, float x, float y,
			final float facing, final boolean playBirth) {
		final CUnitType unitType = this.unitData.getUnitType(typeId);
		boolean keepPlace = false;
		if ((unitType != null) && (unitType.getBuildingPathingPixelMap() != null)
				&& (!unitType.isCanBeBuiltOnThem() || !playBirth)) {
			// Measured: a Haunted Gold Mine a script creates (without birth) looks for a place like any other building.
			// Measured: a hidden structure does not stand in the way of a new one (ReplaceUnitBJ hides the old one
			// and creates the replacement at its place).
			final List<PathingGrid.RemovablePathingMapInstance> hiddenFootprints = new ArrayList<>();
			for (final CUnit other : getUnitsIncludingNew()) {
				if (other.isBuilding() && other.isHidden()) {
					final PathingGrid.RemovablePathingMapInstance footprint = other.suspendHiddenFootprint();
					if (footprint != null) {
						hiddenFootprints.add(footprint);
					}
				}
			}
			final Vector2 place;
			try {
				place = findBuildingPlace(unitType, playerIndex, x, y);
			}
			finally {
				for (final PathingGrid.RemovablePathingMapInstance footprint : hiddenFootprints) {
					footprint.add();
				}
			}
			x = place.x;
			y = place.y;
			// Measured: when the search finds nothing the building stays on the rounded point; it is not pushed
			// out again by the unit nudge below.
			keepPlace = true;
		}
		else if ((unitType != null) && (this.playableMapArea != null) && !this.playableMapArea.contains(x, y)) {
			final boolean[] exact = new boolean[1];
			final Vector2 place = placeOutsidePlayableArea(unitType, x, y, false, exact);
			x = place.x;
			y = place.y;
			keepPlace = exact[0];
		}
		// A unit that is nudged sees only from the spot it ends on; the spot it was asked for leaves no fogged cells (1.29).
		this.deferNewUnitFog = !keepPlace;
		final CUnit newUnit;
		try {
			newUnit = createUnit(typeId, playerIndex, x, y, facing);
		}
		finally {
			this.deferNewUnitFog = false;
		}
		if (newUnit != null) {
			final CPlayer player = getPlayer(playerIndex);
			final CUnitType newUnitType = newUnit.getUnitType();
			countFood(newUnit);
			player.addTechtreeUnlocked(this, typeId);
			newUnit.unlockUpgradedFromTypes(this, player);
			player.scoreUnitGained(newUnitType);
			placeCreatedUnit(newUnit, x, y, keepPlace);
			if (newUnit.isGuarding()) {
				newUnit.setGuardPosition(newUnit.getX(), newUnit.getY());
			}
			if (!newUnit.isBuilding()) {
				if (playBirth) {
					newUnit.getUnitAnimationListener().playAnimation(false, PrimaryTag.BIRTH, SequenceUtils.EMPTY, 1.0f,
							true);
					newUnit.getUnitAnimationListener().queueAnimation(PrimaryTag.STAND, SequenceUtils.EMPTY, true);
				}
				else {
					newUnit.getUnitAnimationListener().playAnimation(false, PrimaryTag.STAND, SequenceUtils.EMPTY, 1.0f,
							true);
				}
			}
		}
		return newUnit;
	}

	/**
	 * Counts the food of a unit that is new or back. Each count runs events of the player, in which a script may give the
	 * unit away or end it.
	 */
	public void countFood(final CUnit unit) {
		if (!unit.isRemovalPending()) {
			getPlayer(unit.getPlayerIndex()).setUnitFoodUsed(unit, unit.getUnitType().getFoodUsed());
		}
		if (!unit.isDead() && !unit.isRemovalPending()) {
			getPlayer(unit.getPlayerIndex()).setUnitFoodMade(unit, unit.getUnitType().getFoodMade());
		}
	}

	/** Puts a unit just made at its place (nudged unless kept) and lets it enter the regions there. */
	private void placeCreatedUnit(final CUnit newUnit, final float x, final float y, final boolean keepPlace) {
		final boolean silentEnter = this.regionManager.isRunningEnterTriggers();
		// Another trigger that hears of this unit may make a unit of its own meanwhile.
		final CUnit outerSilentUnit = this.regionManager.getSilentEnterUnit();
		if (silentEnter) {
			this.regionManager.setSilentEnterUnit(newUnit);
		}
		final boolean lateEnter = this.lateCreationRegionEvents && !silentEnter;
		// Measured on 1.29: the enter-region events of a created unit fire at the next game step, not inside the
		// script that created it.
		final boolean nextStepEnter = !this.lateCreationRegionEvents && !silentEnter;
		if (lateEnter) {
			newUnit.setRegionEventsLate(true);
		}
		else if (nextStepEnter) {
			newUnit.setRegionEventsSnapshot(true);
		}
		if (keepPlace) {
			newUnit.setPoint(x, y, this.worldCollision, this.regionManager);
			unitRepositioned(newUnit);
		}
		else {
			newUnit.setPointAndCheckUnstuck(x, y, this);
			// The unit sees from the spot it was nudged to, so a script can order it against what stands there.
			updateFogOfWarOfNewUnit(newUnit);
		}
		if (lateEnter) {
			newUnit.setRegionEventsLate(false);
		}
		else if (nextStepEnter) {
			newUnit.setRegionEventsSnapshot(false);
		}
		if (silentEnter) {
			this.regionManager.setSilentEnterUnit(outerSilentUnit);
		}
	}

	/**
	 * Makes a corpse without a death: no death events, bounty or experience. Measured on 1.29 (CreateCorpse): it lies
	 * where it is asked, as corpses do not stand in the way, starts at the flesh decay and enters the regions there like
	 * a created unit.
	 */
	public CUnit createCorpse(final War3ID typeId, final int playerIndex, final float x, final float y,
			final float facing) {
		final CUnit corpse = createUnit(typeId, playerIndex, x, y, facing);
		if (corpse != null) {
			corpse.becomeCorpse(this, true, false);
			placeCreatedUnit(corpse, x, y, true);
		}
		return corpse;
	}

	/**
	 * Makes a Graveyard's corpse. Measured on 1.29: it belongs to Neutral Passive, always faces the same way and does not
	 * decay while its Graveyard keeps it. Where the living unit could not stand it lies on the next free place.
	 */
	public CUnit createLastingCorpse(final War3ID typeId, final float x, final float y) {
		final CUnit corpse = createUnit(typeId, getNeutralPassivePlayerIndex(), x, y, 0f);
		if (corpse != null) {
			final float[] place = corpse.findFreePoint(x, y, this);
			corpse.becomeCorpse(this, true, true);
			placeCreatedUnit(corpse, place[0], place[1], true);
		}
		return corpse;
	}

	public CDestructable createDestructable(final War3ID typeId, final float x, final float y, final float facing,
			final float scale, final int variation) {
		if (!this.destructableData.hasType(typeId)) {
			return null;
		}
		return this.simulationRenderController.createDestructable(typeId, x, y, facing, scale, variation);
	}

	public CDestructable createDestructableZ(final War3ID typeId, final float x, final float y, final float z,
			final float facing, final float scale, final int variation) {
		if (!this.destructableData.hasType(typeId)) {
			return null;
		}
		return this.simulationRenderController.createDestructableZ(typeId, x, y, z, facing, scale, variation);
	}

	public CUnit getUnit(final int handleId) {
		SimThreadGuard.assertSim();
		return this.handleIdToUnit.get(handleId);
	}

	@Override
	public int handleIdOf(final Object handle) {
		return this.handleIdAllocator.handleIdOf(handle);
	}

	/**
	 * An integer a script reads as a handle names whatever holds that id now, as in the original game, also when the
	 * script got the number from an earlier holder of the id. The handle comes back as it is when its kind is not the
	 * one the script asks for (a timer read as a unit stays the timer); natives that cannot use it treat it as none.
	 */
	@Override
	public Object handleOfId(final int handleId, final String typeName) {
		return holderOfId(handleId, typeName);
	}

	private Object holderOfId(final int handleId, final String typeName) {
		final Object handle = this.handleIdAllocator.handleOfId(handleId, typeName);
		if ((handle != null) || (handleId < HandleIdAllocator.FIRST_HANDLE_ID)) {
			return handle;
		}
		final CUnit unit = this.handleIdToUnit.get(handleId);
		if (unit != null) {
			return unit;
		}
		final CItem item = this.handleIdToItem.get(handleId);
		if (item != null) {
			return item;
		}
		final CDestructable destructable = this.handleIdToDestructable.get(handleId);
		if (destructable != null) {
			return destructable;
		}
		for (final CPlayer player : this.players) {
			if (player.getHandleId() == handleId) {
				return player;
			}
		}
		return null;
	}

	public CAbility getAbility(final int handleId) {
		return this.handleIdToAbility.get(handleId);
	}

	/** A save from before the sight bonus had an ability of its own holds one without effect in its place. */
	public void giveSightBonusesEffect(final List<CUnit> units) {
		for (final CUnit unit : units) {
			for (final CAbility ability : new ArrayList<>(unit.getAbilities())) {
				if (ability instanceof CAbilityGenericDoNothing) {
					final CAbility known = this.abilityData.createAbility(ability.getAlias(), ability.getHandleId());
					if (known instanceof CAbilityItemSightBonus) {
						((CAbilityItemSightBonus) known).continueAs((CAbilityGenericDoNothing) ability);
						this.handleIdToAbility.replace(ability.getHandleId(), ability, known);
						unit.replaceAbility(this, ability, known);
					}
				}
			}
		}
	}

	protected void onAbilityAddedToUnit(final CUnit unit, final CAbility ability) {
		this.handleIdToAbility.put(ability.getHandleId(), ability);
		unit.showItemAbilityArt(this, ability);
		if ((this.autocasters != null) && (ability instanceof CAutocastAbility)) {
			this.autocasters.add(unit);
		}
		if (ability instanceof ChannelAbility) {
			this.channelOrderTakesPoint.putIfAbsent(((ChannelAbility) ability).getChannelSpell().getBaseOrderId(),
					(ability instanceof CAbilityChannelPointTarget)
							|| (ability instanceof CAbilityChannelUnitOrPointTarget));
		}
	}

	/**
	 * Measured on 1.29: the first Channel ability any unit of the game got that answers to an order gives the order its
	 * target type, and while that is no target or a unit the script cannot give the order to a point, whatever ability
	 * of the unit answers to it. The player's own orders are taken all the same.
	 */
	public boolean isChannelPointOrderRefused(final int baseOrderId) {
		return (this.scriptPointOrder || this.scriptTargetOrder)
				&& Boolean.FALSE.equals(this.channelOrderTakesPoint.get(baseOrderId));
	}

	protected void onAbilityRemovedFromUnit(final CUnit unit, final CAbility ability) {
		this.handleIdToAbility.remove(ability.getHandleId());
		unit.hideItemAbilityArt(ability);
	}

	public CAttackProjectile createProjectile(final CUnit source, final float launchX, final float launchY,
			final float launchFacing, final CUnitAttackMissile attack, final AbilityTarget target, final float damage,
			final int bounceIndex, final CUnitAttackListener attackListener, final CUnitAttackSettings settings) {
		final CAttackProjectile projectile = new CAttackProjectileMissile(
				projectileLaunchX(source, launchX, launchFacing), projectileLaunchY(source, launchY, launchFacing),
				settings.getProjectileSpeed(), target, source, damage, attack, bounceIndex, attackListener, settings);
		this.simulationRenderController.spawnProjectileArt(projectile, source, settings, bounceIndex);
		leadMidStepLaunch(projectile);
		this.newProjectiles.add(projectile);
		return projectile;
	}

	/**
	 * Where a unit's missiles start: its launch offsets, which the unit data gives forward and sideways, turned to
	 * the launch facing (radians).
	 */
	private float projectileLaunchX(final CUnit source, final float launchX, final float launchFacing) {
		final War3ID typeId = source.getTypeId();
		final float offsetX = this.unitData.getProjectileLaunchX(typeId);
		final float offsetY = this.unitData.getProjectileLaunchY(typeId);
		return launchX + (offsetY * (float) StrictMath.cos(launchFacing)) + (offsetX * (float) StrictMath.sin(launchFacing));
	}

	private float projectileLaunchY(final CUnit source, final float launchY, final float launchFacing) {
		final War3ID typeId = source.getTypeId();
		final float offsetX = this.unitData.getProjectileLaunchX(typeId);
		final float offsetY = this.unitData.getProjectileLaunchY(typeId);
		return (launchY + (offsetY * (float) StrictMath.sin(launchFacing))) - (offsetX * (float) StrictMath.cos(launchFacing));
	}

	/** Missile speed of the ability's data (Missilespeed). */
	private float abilityMissileSpeed(final War3ID spellAlias) {
		final GameObject abilityEditorData = missileData(spellAlias);
		return abilityEditorData == null ? 0 : abilityEditorData.getFieldAsFloat(MISSILE_SPEED, 0);
	}

	/** Whether the ability's missiles follow their target (MissileHoming). */
	private boolean abilityMissileHoming(final War3ID spellAlias) {
		final GameObject abilityEditorData = missileData(spellAlias);
		return (abilityEditorData != null) && abilityEditorData.getFieldAsBoolean(MISSILE_HOMING, 0);
	}

	/** A custom map's ability may name no effect to take the missile from. */
	private GameObject missileData(final War3ID spellAlias) {
		return spellAlias == null ? null : this.abilityData.getEditorData(spellAlias.asStringValue());
	}

	public CAbilityProjectile createProjectile(final CUnit source, final War3ID spellAlias, final float launchX,
			final float launchY, final float launchFacing, final Float speed, final Boolean homing,
			final AbilityTarget target, final CAbilityProjectileListener projectileListener) {
		return createProjectile(source, spellAlias, launchX, launchY, launchFacing, speed, homing, target,
				projectileListener, 0);
	}

	/**
	 * A spell missile that lands only on the beat of a clock that runs from its launch (hitQuantum seconds apart),
	 * on the last beat before it arrives.
	 */
	public CAbilityProjectile createProjectile(final CUnit source, final War3ID spellAlias, final float launchX,
			final float launchY, final float launchFacing, final Float speed, final Boolean homing,
			final AbilityTarget target, final CAbilityProjectileListener projectileListener,
			final double hitQuantum) {
		return createProjectile(source, spellAlias, launchX, launchY, launchFacing, speed, homing, target,
				projectileListener, hitQuantum, 1);
	}

	/**
	 * As above, for a spell whose missile raises {@code spellHitEvents} damaged events on the enemy it lands on
	 * (Ensnare and Web raise two).
	 */
	public CAbilityProjectile createProjectile(final CUnit source, final War3ID spellAlias, final float launchX,
			final float launchY, final float launchFacing, final Float speed, final Boolean homing,
			final AbilityTarget target, final CAbilityProjectileListener projectileListener,
			final double hitQuantum, final int spellHitEvents) {
		final CAbilityProjectile projectile = new CAbilityProjectile(projectileLaunchX(source, launchX, launchFacing),
				projectileLaunchY(source, launchY, launchFacing),
				speed == null ? abilityMissileSpeed(spellAlias) : speed, target,
				homing == null ? abilityMissileHoming(spellAlias) : homing, source, projectileListener);
		projectile.setHitQuantum(hitQuantum);
		projectile.setSpellMissile(true);
		projectile.setSpellHitEvents(spellHitEvents);
		projectile.setSpellAlias(spellAlias);
		this.simulationRenderController.spawnProjectileArt(projectile, source, spellAlias);
		leadMidStepLaunch(projectile);
		projectile.setOfOrderlessCast(this.inOrderlessCast);
		this.newProjectiles.add(projectile);
		projectileListener.onLaunch(this, projectile, target);
		projectile.startMissileClock(CTimer.currentTime(this));
		hitAtLaunchIfNear(projectile);
		return projectile;
	}

	public CAbilityProjectile createProjectile(final CUnit source, final CUnitAttackSettings settings,
			final float launchX, final float launchY, final float launchFacing, final AbilityTarget target,
			final CAbilityProjectileListener projectileListener) {
		final CAbilityProjectile projectile = new CAbilityProjectile(projectileLaunchX(source, launchX, launchFacing),
				projectileLaunchY(source, launchY, launchFacing), settings.getProjectileSpeed(), target,
				settings.isProjectileHomingEnabled(), source, projectileListener);
		this.simulationRenderController.spawnProjectileArt(projectile, source, settings, 0);
		leadMidStepLaunch(projectile);
		projectile.setOfOrderlessCast(this.inOrderlessCast);
		this.newProjectiles.add(projectile);
		projectileListener.onLaunch(this, projectile, target);
		return projectile;
	}

	public CJassProjectile createProjectile(final CUnit source, final War3ID spellAlias, final float launchX,
			final float launchY, final float launchFacing, final Float speed, final Boolean homing,
			final AbilityTarget target) {
		final CJassProjectile projectile = new CJassProjectile(projectileLaunchX(source, launchX, launchFacing),
				projectileLaunchY(source, launchY, launchFacing), speed, target, homing, source);
		this.simulationRenderController.spawnProjectileArt(projectile, source, spellAlias);
		leadMidStepLaunch(projectile);
		projectile.setOfOrderlessCast(this.inOrderlessCast);
		this.newProjectiles.add(projectile);
		return projectile;
	}

	/** A missile of the ability's art, speed and homing that only shows on its way to the target. */
	public CSpellArtProjectile createSpellArtProjectile(final CUnit source, final War3ID spellAlias,
			final AbilityTarget target) {
		final float launchFacing = (float) StrictMath.atan2(target.getY() - source.getY(),
				target.getX() - source.getX());
		final CSpellArtProjectile projectile = new CSpellArtProjectile(
				projectileLaunchX(source, source.getX(), launchFacing),
				projectileLaunchY(source, source.getY(), launchFacing), abilityMissileSpeed(spellAlias), target,
				abilityMissileHoming(spellAlias), source);
		this.simulationRenderController.spawnProjectileArt(projectile, source, spellAlias);
		leadMidStepLaunch(projectile);
		projectile.setOfOrderlessCast(this.inOrderlessCast);
		this.newProjectiles.add(projectile);
		return projectile;
	}

	/** Whether a missile that brings the buff to another unit is on its way. */
	public boolean isBuffBeingStolen(final CBuff buff) {
		return isBroughtBy(this.projectiles, buff) || isBroughtBy(this.newProjectiles, buff);
	}

	private static boolean isBroughtBy(final List<CEffect> effects, final CBuff buff) {
		for (final CEffect effect : effects) {
			if ((effect instanceof CStolenBuffProjectile) && ((CStolenBuffProjectile) effect).brings(buff)) {
				return true;
			}
		}
		return false;
	}

	/** Sends the ability's missile that brings a stolen buff from its owner to the receiver; at once without a speed. */
	public void createStolenBuffProjectile(final CUnit source, final War3ID spellAlias, final CUnit recipient,
			final CBuff buff) {
		final float launchFacing = (float) StrictMath.atan2(recipient.getY() - source.getY(),
				recipient.getX() - source.getX());
		final CStolenBuffProjectile projectile = new CStolenBuffProjectile(
				projectileLaunchX(source, source.getX(), launchFacing),
				projectileLaunchY(source, source.getY(), launchFacing), abilityMissileSpeed(spellAlias), recipient,
				abilityMissileHoming(spellAlias), source, buff, spellAlias);
		this.simulationRenderController.spawnProjectileArt(projectile, source, spellAlias);
		leadMidStepLaunch(projectile);
		projectile.setOfOrderlessCast(this.inOrderlessCast);
		this.newProjectiles.add(projectile);
		projectile.startMissileClock(CTimer.currentTime(this));
		hitAtLaunchIfNear(projectile);
	}

	public CCollisionProjectile createCollisionProjectile(final CUnit source, final War3ID spellAlias,
			final float launchX, final float launchY, final float launchFacing, final Float speed, final Boolean homing,
			final AbilityTarget target, final int maxHits, final int hitsPerTarget, final float startingRadius,
			final float finalRadius, final float collisionInterval,
			final CAbilityCollisionProjectileListener projectileListener, final boolean provideCounts) {
		final CCollisionProjectile projectile = new CCollisionProjectile(
				projectileLaunchX(source, launchX, launchFacing), projectileLaunchY(source, launchY, launchFacing),
				speed == null ? abilityMissileSpeed(spellAlias) : speed, target,
				homing == null ? abilityMissileHoming(spellAlias) : homing, source, maxHits, hitsPerTarget,
				startingRadius, finalRadius, collisionInterval, projectileListener, provideCounts);
		this.simulationRenderController.spawnProjectileArt(projectile, source, spellAlias);
		projectile.setOfOrderlessCast(this.inOrderlessCast);
		this.newProjectiles.add(projectile);
		projectileListener.onLaunch(this, projectile, target);
		return projectile;
	}

	public CPseudoProjectile createPseudoProjectile(final CUnit source, final War3ID spellAlias,
			final CEffectType effectType, final int effectArtIndex, final float launchX, final float launchY,
			final float launchFacing, final float speed, final float projectileStepInterval,
			final int projectileArtSkip, final boolean homing, final AbilityTarget target, final int maxHits,
			final int hitsPerTarget, final float startingRadius, final float finalRadius,
			final CAbilityCollisionProjectileListener projectileListener, final boolean provideCounts) {
		final CPseudoProjectile projectile = new CPseudoProjectile(projectileLaunchX(source, launchX, launchFacing),
				projectileLaunchY(source, launchY, launchFacing), speed, projectileStepInterval, projectileArtSkip,
				target, homing, source, spellAlias, effectType, effectArtIndex, maxHits, hitsPerTarget, startingRadius,
				finalRadius, projectileListener, provideCounts);
		projectile.setOfOrderlessCast(this.inOrderlessCast);
		this.newProjectiles.add(projectile);
		projectileListener.onLaunch(this, projectile, target);
		return projectile;
	}

	/**
	 * Inside an exact timer's callback the step has already moved on to the timer's step end, so a missile launched
	 * there is given the flight between its exact launch time and that step end.
	 */
	private void leadMidStepLaunch(final CProjectile projectile) {
		if (!Double.isNaN(this.timerFiringExactTime)) {
			final double lead = (this.gameTurnTick * (double) WarsmashConstants.SIMULATION_STEP_TIME)
					- this.timerFiringExactTime;
			if (lead > 0) {
				projectile.setLaunchLead((float) lead);
			}
		}
	}

	/**
	 * Measured on 1.29: a spell missile whose flight would take under 0.1 s hits as it is launched (Storm Bolt 80 and
	 * 99 away and Death Coil 160 away hit at once, Storm Bolt 100 away and Death Coil 170 away fly).
	 */
	private void hitAtLaunchIfNear(final CProjectile projectile) {
		final double distance = StrictMath.hypot(projectile.getTargetX() - projectile.getX(),
				projectile.getTargetY() - projectile.getY());
		if (distance < (projectile.getSpeed() * SPELL_MISSILE_AT_ONCE_FLIGHT)) {
			projectile.hitAtLaunch(this);
		}
	}

	public void registerEffect(final CEffect effect) {
		this.newProjectiles.add(effect);
	}

	public SimulationRenderComponentLightning createLightning(final CUnit source, final String lightningId,
			final CUnit target) {
		return this.simulationRenderController.createLightning(this, lightningId, source, target);
	}

	public SimulationRenderComponentLightning createLightning(final CUnit source, final String lightningId,
			final CUnit target, final Float duration) {
		return this.simulationRenderController.createLightning(this, lightningId, source, target, duration);
	}

	public SimulationRenderComponentLightning createAbilityLightning(final CUnit source, final War3ID lightningId,
			final int lightningIndex, final CUnit target) {
		return this.simulationRenderController.createAbilityLightning(this, lightningId, source, target,
				lightningIndex);
	}

	public SimulationRenderComponentLightning createAbilityLightning(final CUnit source, final War3ID lightningId,
			final int lightningIndex, final CUnit target, final Float duration) {
		return this.simulationRenderController.createAbilityLightning(this, lightningId, source, target, lightningIndex,
				duration);
	}

	public SimulationRenderComponent createStaticUberSplat(float x, float y, War3ID id) {
		return this.simulationRenderController.createStaticUberSplat(x, y, id);
	}

	public void createInstantAttackEffect(final CUnit source, final CUnitAttackInstant attack, final CWidget target) {
		this.simulationRenderController.createInstantAttackEffect(this, source, attack, target);
	}

	/** The last ground looked over for a ship, or for a unit that is none; it is looked over again where it does not fit. */
	public CargoGround getCargoGround(final PathingGrid.MovementType movementType) {
		if (this.cargoGrounds == null) {
			this.cargoGrounds = new CargoGround[] { new CargoGround(), new CargoGround() };
		}
		return this.cargoGrounds[movementType == PathingGrid.MovementType.FLOAT ? 0 : 1];
	}

	public PathingGrid getPathingGrid() {
		return this.pathingGrid;
	}

	public void findNaiveSlowPath(final CUnit ignoreIntersectionsWithThisUnit,
			final CUnit ignoreIntersectionsWithThisSecondUnit, final float startX, final float startY,
			final CPathPoint goal, final PathingGrid.MovementType movementType, final float collisionSize,
			final boolean allowSmoothing, final CBehaviorMove queueItem) {
		if (TwoStagePathing.isEnabled() && (this.twoStagePathing == null)) {
			this.twoStagePathing = new TwoStagePathing(this.pathingGrid, this.worldCollision,
					this.pathfindingProcessors.length);
		}
		if ((this.twoStagePathing != null) && this.twoStagePathing.request(this, ignoreIntersectionsWithThisSecondUnit,
				goal, movementType, collisionSize, allowSmoothing, queueItem)) {
			return;
		}
		findPathOnCells(ignoreIntersectionsWithThisUnit, ignoreIntersectionsWithThisSecondUnit, startX, startY, goal,
				movementType, collisionSize, allowSmoothing, queueItem);
	}

	/** Whether units on the ground walk with the two-stage search, and by the rules that belong to it. */
	public boolean usesTwoStagePathing() {
		return (this.twoStagePathing != null) || TwoStagePathing.isEnabled();
	}

	/** Leaves a search to the CPathfindingProcessor of the unit's player. */
	public void findPathOnCells(final CUnit ignoreIntersectionsWithThisUnit,
			final CUnit ignoreIntersectionsWithThisSecondUnit, final float startX, final float startY,
			final CPathPoint goal, final PathingGrid.MovementType movementType, final float collisionSize,
			final boolean allowSmoothing, final CBehaviorMove queueItem) {
		final int playerIndex = queueItem.getUnit().getPlayerIndex();
		CPathfindingProcessor pathfindingProcessor = this.pathfindingProcessors[playerIndex];
		if (pathfindingProcessor == null) {
			if (this.pathfindingGraph == null) {
				this.pathfindingGraph = new CPathfindingProcessor.SharedGraph();
			}
			pathfindingProcessor = new CPathfindingProcessor(this.pathingGrid, this.worldCollision,
					this.pathfindingGraph);
			this.pathfindingProcessors[playerIndex] = pathfindingProcessor;
		}
		pathfindingProcessor.findNaiveSlowPath(ignoreIntersectionsWithThisUnit, ignoreIntersectionsWithThisSecondUnit,
				startX, startY, goal, movementType, collisionSize, allowSmoothing, queueItem,
				getPlayer(playerIndex).getController() == CMapControl.USER);
	}

	/** Makes the path search data a unit of a type needs for its first search, while the game is still loading. */
	public void prewarmPathing(final CUnitType unitType) {
		if (this.pathfindingGraph == null) {
			this.pathfindingGraph = new CPathfindingProcessor.SharedGraph();
		}
		this.pathfindingGraph.prewarm(this.pathingGrid, this.worldCollision, unitType.getMovementType(),
				unitType.getCollisionSize());
	}

	/** Leaves the parts of the map the prewarm finds to {@link #prewarmPathingParts}, after the game's first steps. */
	public void deferPathingParts() {
		if (this.pathfindingGraph == null) {
			this.pathfindingGraph = new CPathfindingProcessor.SharedGraph();
		}
		this.pathfindingGraph.deferParts();
	}

	/** Finds the parts of the map a unit of a type walks between, as the first search of its size would. */
	public void prewarmPathingParts(final CUnitType unitType) {
		if (this.pathfindingGraph == null) {
			this.pathfindingGraph = new CPathfindingProcessor.SharedGraph();
		}
		this.pathfindingGraph.prewarmParts(this.pathingGrid, unitType.getMovementType(), unitType.getCollisionSize());
	}

	/** Whether a unit at a point can walk to within a reach of another point, ignoring other units. */
	public boolean canWalkNear(final CUnit unit, final float toX, final float toY, final float reach) {
		if (this.pathfindingGraph == null) {
			this.pathfindingGraph = new CPathfindingProcessor.SharedGraph();
		}
		return this.pathfindingGraph.canReach(this.pathingGrid, unit.getMovementType(),
				unit.getUnitType().getCollisionSize(), unit.getX(), unit.getY(), toX, toY, reach);
	}

	CStructureLooks getStructureLooks() {
		if (this.structureLooks == null) {
			this.structureLooks = new CStructureLooks();
		}
		return this.structureLooks;
	}

	/** Whether the unit could walk from one point to another, wherever it stands now, ignoring other units. */
	public boolean canWalkBetween(final CUnit unit, final float fromX, final float fromY, final float toX,
			final float toY) {
		if (this.pathfindingGraph == null) {
			this.pathfindingGraph = new CPathfindingProcessor.SharedGraph();
		}
		return this.pathfindingGraph.canReach(this.pathingGrid, unit.getMovementType(),
				unit.getUnitType().getCollisionSize(), fromX, fromY, toX, toY, 0);
	}

	/** Path search nodes that only earlier searches used are made again when needed; a save leaves them out. */
	public void beginSave() {
		if (this.pathfindingGraph != null) {
			this.pathfindingGraph.beginSave();
		}
	}

	public void endSave() {
		if (this.pathfindingGraph != null) {
			this.pathfindingGraph.endSave();
		}
	}

	/** How many path searches of the player are queued and not answered yet. */
	public int getPathfindingQueueLength(final int playerIndex) {
		final CPathfindingProcessor pathfindingProcessor = this.pathfindingProcessors[playerIndex];
		final int queued = pathfindingProcessor == null ? 0 : pathfindingProcessor.queueLength();
		return this.twoStagePathing == null ? queued : queued + this.twoStagePathing.getQueueLength(playerIndex);
	}

	public void removeFromPathfindingQueue(final CBehaviorMove behaviorMove) {
		final int playerIndex = behaviorMove.getUnit().getPlayerIndex();
		final CPathfindingProcessor own = this.pathfindingProcessors[playerIndex];
		if ((own == null) || !own.removeFromPathfindingQueue(behaviorMove)) {
			// asked for by an owner the unit had before
			for (final CPathfindingProcessor pathfindingProcessor : this.pathfindingProcessors) {
				if ((pathfindingProcessor != null) && (pathfindingProcessor != own)
						&& pathfindingProcessor.removeFromPathfindingQueue(behaviorMove)) {
					break;
				}
			}
		}
		if (this.twoStagePathing != null) {
			this.twoStagePathing.withdraw(behaviorMove);
		}
	}

	/** The place of a new fog modifier: behind all others. */
	public int nextFogModifierPlace() {
		return ++this.lastFogModifierPlace;
	}

	/** Takes a fog modifier from the player who has it, which need not be the owner of the unit it came from any more. */
	public void removeFogModifier(final CFogModifier fogModifier) {
		for (final CPlayer player : this.players) {
			if (player.getFogModifiers(false).contains(fogModifier)
					|| player.getFogModifiers(true).contains(fogModifier)) {
				player.removeFogModifer(this, fogModifier);
				return;
			}
		}
	}

	public void showAtNextStep(final CFogModifierJassSingle modifier) {
		if (this.fogModifiersToShow == null) {
			this.fogModifiersToShow = new ArrayList<>();
		}
		this.fogModifiersToShow.add(modifier);
	}

	public void forgetFogModifierToShow(final CFogModifierJassSingle modifier) {
		if (this.fogModifiersToShow != null) {
			this.fogModifiersToShow.remove(modifier);
		}
	}

	private void dropShownFogModifiers() {
		while ((this.fogModifiersToShow != null) && !this.fogModifiersToShow.isEmpty()
				&& (this.fogModifiersToShow.get(0).getMadeTick() < this.gameTurnTick)) {
			this.fogModifiersToShow.remove(0);
		}
		if ((this.fogModifiersToShow != null) && this.fogModifiersToShow.isEmpty()) {
			this.fogModifiersToShow = null;
		}
	}

	private void showMadeFogModifiers() {
		if (this.fogModifiersToShow == null) {
			return;
		}
		for (int i = 0; i < this.fogModifiersToShow.size(); i++) {
			final CFogModifierJassSingle modifier = this.fogModifiersToShow.get(i);
			if (modifier.getMadeTick() < this.gameTurnTick) {
				modifier.applyNow(this);
			}
		}
	}

	public void updateFogOfWar() {
		final long fogStart = System.nanoTime();
		for (final CPlayer player : this.players) {
			player.getFogOfWar().beginUpdate();
		}
		updateSightCaps();
		CFogModifierPass.run(this, this.players, false);
		for (final CUnit unit : this.units) {
			unit.updateFogOfWar(this);
		}
		// Units a timer created earlier in this step join the unit list only at the next step; leaving them out
		// would fog what they see for a whole second.
		for (final CUnit unit : this.newUnits) {
			unit.updateFogOfWar(this);
		}
		shareVision();
		CFogModifierPass.run(this, this.players, true);
		final long[] visionOfOwner = getVisionOfOwners();
		for (final CUnit unit : this.units) {
			unit.updateSeenBy(this, this.players.size(), visionOfOwner[unit.getPlayerIndex()]);
		}
		PerfStats.addStep(PerfStats.Step.FOG, System.nanoTime() - fogStart);
	}

	/**
	 * A player sharing vision (ALLIANCE_SHARED_VISION from giver to receiver) adds what it sees to the receiver's fog
	 * at the fog update, not at once (measured on 1.29), and only one way.
	 */
	private void shareVision() {
		boolean anyShared = false;
		for (final CPlayer giver : this.players) {
			for (final CPlayer receiver : this.players) {
				if ((giver != receiver) && sharesVision(giver, receiver)) {
					if (!anyShared) {
						anyShared = true;
						// Only a giver's own cells are read later: a slot nobody shares from would hold a copy of its
						// whole fog for nothing (on a big map, 28 of them).
						for (final CPlayer player : this.players) {
							if (givesVision(player)) {
								player.getFogOfWar().keepOwnVision();
							}
						}
					}
					receiver.getFogOfWar().addOwnVisionOf(giver.getFogOfWar());
				}
			}
		}
	}

	/** Whether a human player owns the unit, gets its owner's vision or has the unit's own vision shared with him. */
	boolean isSeenWithByHuman(final CUnit unit) {
		final CPlayer owner = getPlayer(unit.getPlayerIndex());
		for (final CPlayer viewer : this.players) {
			if ((viewer.getController() == CMapControl.USER)
					&& ((viewer == owner) || sharesVision(owner, viewer) || isUnitVisionShared(unit, viewer))) {
				return true;
			}
		}
		return false;
	}

	private void updateSightCaps() {
		for (final CPlayer player : this.players) {
			if (player.takeVisionSharingChanged()) {
				initSightCapsOf(player, this.units);
				initSightCapsOf(player, this.newUnits);
			}
		}
	}

	private void initSightCapsOf(final CPlayer owner, final List<CUnit> units) {
		for (final CUnit unit : units) {
			if (unit.getPlayerIndex() == owner.getId()) {
				unit.initSightCap(this);
			}
		}
	}

	/** For each player a bit for every one who sees that player's units without asking the fog of war. */
	private long[] getVisionOfOwners() {
		final long[] visionOfOwner = new long[this.players.size()];
		for (int owner = 0; owner < visionOfOwner.length; owner++) {
			for (int viewer = 0; viewer < visionOfOwner.length; viewer++) {
				if ((viewer == owner) || isNeutralPlayer(viewer)
						|| sharesVision(this.players.get(owner), this.players.get(viewer))) {
					visionOfOwner[owner] |= 1L << viewer;
				}
			}
		}
		return visionOfOwner;
	}

	private boolean givesVision(final CPlayer giver) {
		for (final CPlayer receiver : this.players) {
			if ((giver != receiver) && sharesVision(giver, receiver)) {
				return true;
			}
		}
		return false;
	}

	private static boolean sharesVision(final CPlayer giver, final CPlayer receiver) {
		return giver.hasAlliance(receiver.getId(), CAllianceType.SHARED_VISION)
				|| giver.hasAlliance(receiver.getId(), CAllianceType.SHARED_VISION_FORCED);
	}

	public void addUnitInRangeEvent(final com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitInRangeEvent event) {
		this.unitInRangeEvents.add(event);
	}

	public void removeUnitInRangeEvent(final com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitInRangeEvent event) {
		this.unitInRangeEvents.remove(event);
	}

	/** Whether the event is still registered. */
	public boolean hasUnitInRangeEvent(final com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitInRangeEvent event) {
		return this.unitInRangeEvents.contains(event);
	}

	public void unitSummoned(final CUnit summoner, final CUnit summoned) {
		summoner.fireSummonEvents(this);
		getPlayer(summoner.getPlayerIndex()).fireUnitSummonEvents(summoner, summoned);
	}

	/** Measured on 1.29: a unit raised from the dead is a summoned one for scripts, and gives itself undefend. */
	public void unitRaised(final CUnit raiser, final CUnit raised) {
		unitSummoned(raiser, raised);
		if (!raised.isDead() && !raised.isRemovedFromGame()) {
			CUnitStats.orderAbilitiesOff(raised, this);
		}
	}

	/**
	 * UnitShareVision: while shared the viewer sees what the unit sees, like an ally's unit; measured on 1.29.
	 */
	public void setUnitSharedVision(final CUnit unit, final CPlayer viewer, final boolean share) {
		if (unit.isRemovedFromGame()) {
			// its id may be another unit's by now
			return;
		}
		final long key = (((long) unit.getHandleId()) << 8) | viewer.getId();
		final com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CUnitVisionFogModifier existing = this.sharedVisions.remove(key);
		if (existing != null) {
			viewer.removeFogModifer(this, existing);
		}
		if (share) {
			final com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CUnitVisionFogModifier modifier = new com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CUnitVisionFogModifier(
					unit, false);
			viewer.addFogModifer(this, modifier, false);
			this.sharedVisions.put(key, modifier);
		}
		unit.initSightCap(this);
	}

	/** Neutral Aggressive, Victim, Extra and Passive: the last four player slots. */
	public boolean isNeutralPlayer(final int playerIndex) {
		return playerIndex >= (this.players.size() - 4);
	}

	public boolean isUnitVisionShared(final CUnit unit, final CPlayer viewer) {
		return !this.sharedVisions.isEmpty()
				&& this.sharedVisions.containsKey((((long) unit.getHandleId()) << 8) | viewer.getId())
				&& !unit.isRemovedFromGame();
	}

	/**
	 * The map script's main thread is queued and runs at the start of the first step, on game time 0 (1.29 starts the
	 * script on its first step; the unit and timer clocks count from there).
	 */
	public void startScriptOnFirstStep() {
		this.scriptStartPending = true;
	}

	public void update() {
		final boolean before = setAtWork(true);
		try {
			makeStep();
		}
		finally {
			setAtWork(before);
		}
	}

	/**
	 * Whether the game itself is at work: a step, or a player's command. What asks an ability otherwise is the
	 * interface of this machine. Returns what it was.
	 */
	public boolean setAtWork(final boolean atWork) {
		final boolean before = this.atWork;
		this.atWork = atWork;
		return before;
	}

	/** What to watch scripts with that answer now; null while the game itself asks. */
	public AskedScriptLog getAskedScriptLog() {
		if (this.atWork) {
			return null;
		}
		if (this.askedScriptLog == null) {
			this.askedScriptLog = new AskedScriptLog(this.handleIdAllocator);
		}
		return this.askedScriptLog;
	}

	private void makeStep() {
		if (JassProfiler.ENABLED) {
			JassProfiler.setTick(this.gameTurnTick);
		}
		PerfStats.stepMark();
		if (this.scriptStartPending) {
			this.scriptStartPending = false;
			this.globalScope.runThreads();
		}
		if (this.creepCamps == null) {
			this.creepCamps = CCreepCamps.of(this);
		}
		updateSelections();
		for (int i = this.unitInRangeEvents.size() - 1; i >= 0; i--) {
			// An event's trigger may remove other events (a group's worth) while it runs.
			if (i < this.unitInRangeEvents.size()) {
				this.unitInRangeEvents.get(i).update(this);
			}
		}
		getStructureLooks().update(this);
		final Iterator<CUnit> unitIterator = this.units.iterator();
		while (unitIterator.hasNext()) {
			final CUnit unit = unitIterator.next();
			if (unit.update(this)) {
				CUnitProduction.cancelRevival(unit, this, false);
				unitIterator.remove();
				for (final CAbility ability : unit.getAbilities()) {
					this.handleIdToAbility.remove(ability.getHandleId());
				}
				this.handleIdToUnit.remove(unit.getHandleId());
				this.simulationRenderController.removeUnit(unit);
				getPlayerHeroes(unit.getPlayerIndex()).remove(unit);
				unit.onRemove(this);
				freeUnitHandleId(unit);
			}
		}
		// The list grows if a state event of one of them makes another unit.
		for (int i = 0; i < this.newUnits.size(); i++) {
			CUnitUpdate.regenerateNewUnit(this.newUnits.get(i), this);
		}
		finishAddingNewUnits();
		for (int i = 0; i < this.units.size(); i++) {
			this.units.get(i).checkRescue(this);
		}
		PerfStats.stepEnd(PerfStats.Step.UNITS);
		if (!this.removedDestructables.isEmpty()) {
			for (final CDestructable destructable : this.removedDestructables) {
				this.worldCollision.removeDestructable(destructable);
				this.simulationRenderController.removeDestructable(destructable);
				destructable.onRemove(this);
				// Measured on 1.29: the id of a removed destructable is given again, like a removed unit's.
				this.handleIdToDestructable.remove(destructable.getHandleId(), destructable);
				destructable.dropEvents();
				this.handleIdAllocator.release(destructable);
			}
			this.removedDestructables.clear();
			dropRemovedDestructables();
		}
		// Missiles launched since the last move (a cast point inside the last step, a script) fly from this step on.
		this.projectiles.addAll(this.newProjectiles);
		this.newProjectiles.clear();
		final Iterator<CEffect> projectileIterator = this.projectiles.iterator();
		while (projectileIterator.hasNext()) {
			final CEffect projectile = projectileIterator.next();
			if (projectile.update(this)) {
				projectileIterator.remove();
			}
		}
		this.projectiles.addAll(this.newProjectiles);
		this.newProjectiles.clear();
		PerfStats.stepEnd(PerfStats.Step.PROJECTILES);
		CPathfindingProcessor.updateAll(this.pathfindingProcessors, this);
		if (this.twoStagePathing != null) {
			this.twoStagePathing.update(this);
		}
		PerfStats.stepEnd(PerfStats.Step.PATHING);
		if (MovementTrace.ENABLED) {
			MovementTrace.afterStep(this);
		}
		this.gameTurnTick++;
		final float timeOfDayBefore = getGameTimeOfDay();
		final boolean falseTimeOfDayBefore = this.falseTimeOfDay != null;
		if (this.falseTimeOfDay != null) {
			if (!this.falseTimeOfDay.tick()) {
				this.falseTimeOfDay = null;
			}
		} else if (!this.timeOfDaySuspended) {
			final float elapsedBefore = this.currentGameDayTimeElapsed;
			final float elapsedAfter = elapsedBefore
					+ (WarsmashConstants.SIMULATION_STEP_TIME * this.timeOfDayScale);
			this.currentGameDayTimeElapsed = elapsedAfter % this.gameplayConstants.getGameDayLength();
			scheduleTimeOfDayEvents(elapsedBefore, elapsedAfter,
					(this.gameTurnTick - 1) * (double) WarsmashConstants.SIMULATION_STEP_TIME);
		}
		final float timeOfDayAfter = getGameTimeOfDay();
		setDaytime((timeOfDayAfter >= this.gameplayConstants.getDawnTimeGameHours())
				&& (timeOfDayAfter < this.gameplayConstants.getDuskTimeGameHours()));
		showMadeFogModifiers();
		fireDueTimers();
		dropShownFogModifiers();
		checkTimeOfDayEvents(timeOfDayBefore, timeOfDayAfter);
		if (falseTimeOfDayBefore) {
			fireTimeOfDayJump(dayTimeElapsedAt(timeOfDayBefore), dayTimeElapsedAt(timeOfDayAfter));
		}
		PerfStats.stepEnd(PerfStats.Step.TIMERS);
		fireOnTickTriggers();

		// The map's own units are made by the script that runs in the first step; a script that is still going after 
		// a few steps does not count as the start of the map any more.
		final boolean scriptsDone = this.globalScope.runThreads();
		if (scriptsDone || (this.gameTurnTick >= MAP_START_TICKS)) {
			this.started = true;
		}
		PerfStats.stepEnd(PerfStats.Step.JASS);
		for (int i = 0; i < this.players.size(); i++) {
			final JassAIEnvironment aiScript = this.players.get(i).getAiScript();
			if (aiScript != null) {
				aiScript.update();
			}
		}
		this.computerCasting.update(this);

		PerfStats.stepEnd(PerfStats.Step.AI);
		if (!this.postUpdateCallbacks.isEmpty()) {
			this.runningPostUpdateCallbacks.clear();
			this.runningPostUpdateCallbacks.addAll(this.postUpdateCallbacks);
			this.postUpdateCallbacks.clear();
			for (final Runnable runnable : this.runningPostUpdateCallbacks) {
				runnable.run();
			}
		}
		// Callbacks that already ran would otherwise stay until the next step, and in a save made between the two.
		this.runningPostUpdateCallbacks.clear();
		PerfStats.stepEnd(PerfStats.Step.POST);
		this.terrainDeformations.flushStopped(this);
		expireScriptTextTags();
		this.handleIdAllocator.endStep();
		SimulationChecksum.afterStep(this);
		final StepEndListener stepEnd = this.stepEndListener;
		if (stepEnd != null) {
			stepEnd.onStepEnd(this);
		}
		PerfStats.stepEnd(PerfStats.Step.TAIL);
	}

	private void fireOnTickTriggers() {
		if (!this.addedOnTickTriggers.isEmpty()) {
			this.onTickTriggers.addAll(this.addedOnTickTriggers);
			this.addedOnTickTriggers.clear();
		}
		if (!this.onTickTriggers.isEmpty()) {
			for (final Trigger trigger : this.onTickTriggers) {
				if (!trigger.isEnabled()) {
					continue;
				}
				final TriggerExecutionScope triggerScope = trigger.getTriggerExecutionScope();
				trigger.fire(this.globalScope, triggerScope, triggerScope);
			}
		}
		if (!this.removedOnTickTriggers.isEmpty()) {
			this.onTickTriggers.removeAll(this.removedOnTickTriggers);
			this.removedOnTickTriggers.clear();
		}
	}

	void updateSelections() {
		for (int i = 0; i < this.players.size(); i++) {
			final CPlayer player = this.players.get(i);
			if (player.getSelection().isIdle()) {
				continue;
			}
			final int playerIndex = player.getId();
			player.getSelection().update(
					unit -> !unit.isPaused() && controls(playerIndex, unit),
					unit -> controls(playerIndex, unit) || unit.isVisible(this, playerIndex),
					(unit, selected) -> unit.fireSelectionEvents(this, player, selected));
		}
	}

	private boolean controls(final int playerIndex, final CUnit unit) {
		return (unit.getPlayerIndex() == playerIndex)
				|| getPlayer(unit.getPlayerIndex()).hasAlliance(playerIndex, CAllianceType.SHARED_CONTROL);
	}

	/**
	 * ShowUnit(false): the unit leaves every player's selection at the next step.
	 */
	public void unitHiddenByScript(final CUnit unit) {
		for (final CPlayer player : this.players) {
			player.getSelection().unitHidden(unit);
		}
	}

	/**
	 * A player's selection command, applied in the step it is scheduled for on every machine.
	 */
	public void selectUnits(final int playerIndex, final int[] deselectedUnitHandleIds,
			final int[] selectedUnitHandleIds) {
		final CPlayer player = getPlayer(playerIndex);
		player.getSelection().apply(unitsOf(deselectedUnitHandleIds), unitsOf(selectedUnitHandleIds),
				(unit, selected) -> unit.fireSelectionEvents(this, player, selected));
	}

	private List<CUnit> unitsOf(final int[] handleIds) {
		final List<CUnit> units = new ArrayList<>(handleIds.length);
		for (final int handleId : handleIds) {
			final CUnit unit = getUnit(handleId);
			if (unit != null) {
				units.add(unit);
			}
		}
		return units;
	}

	public void removeUnit(final CUnit unit) {
		removeUnit(unit, true);
	}

	/** Measured: a corpse that a spell uses up is not hidden, it is there until it is gone. */
	public void removeUnitUsedUp(final CUnit unit) {
		removeUnit(unit, !unit.isDead());
	}

	private void removeUnit(final CUnit unit, final boolean hide) {
		// A second removal (RemoveUnit twice, or on a handle already gone) must not run onRemove again: the
		// techtree count would drop twice and the stale handle id, maybe given to a new unit, would be unmapped.
		if (unit.isRemovedFromGame() || unit.isRemovalPending()) {
			return;
		}
		if (hide) {
			unit.setHidden(true);
		}
		unit.setRemovalPending(true);
		// The ground it stood on is free at once, so a script can build there in the same step.
		unit.killPathingInstance();
		this.worldCollision.removeUnit(unit);
		this.removedUnits.add(unit);
		CUnitProduction.cancelRevival(unit, this, false);
		CUnitDeath.stopReincarnation(unit, this);
		// Measured on 1.29: the price of a building it has not begun is back at once, its own food and what a building has
		// in its queue only when the unit itself is gone. Last, as scripts wait for the player's gold and food.
		unit.refundUnbuilt(this);
	}

	/** The handles a script destroyed whose ids were not given back yet, what is still to be removed among them. */
	public void forEachUnreturnedHandle(final java.util.function.Consumer<Object> action) {
		this.removedUnits.forEach(action);
		this.removedDestructables.forEach(action);
		this.handleIdAllocator.forEachUnreturnedHandle(action);
	}

	/** The units a script removed that the end of the step has not taken away yet. */
	List<CUnit> getUnitsPendingRemoval() {
		return this.removedUnits;
	}

	/** True between RemoveUnit and the end of the step that carries it out. */
	public boolean isRemovalPending(final CUnit unit) {
		return unit.isRemovalPending();
	}

	private void finishAddingNewUnits() {
		if (!this.newUnits.isEmpty()) {
			for (final CUnit unit : this.newUnits) {
				CUnitStats.endNewUnitRegen(unit);
			}
			this.units.addAll(this.newUnits);
			this.newUnits.clear();
		}
		finishRemovals();
	}

	/** Takes away the units a script removed, as the end of every step does. */
	public void finishRemovals() {
		if (this.removedUnits.isEmpty()) {
			return;
		}
		// The list grows if the end of one of them removes another (the corpse a ghoul was eating), or a script of the
		// food events does.
		for (int i = 0; i < this.removedUnits.size(); i++) {
			final CUnit unit = this.removedUnits.get(i);
			CUnitProduction.refundQueue(unit, this);
			// Measured on 1.29: the food a removed unit uses and makes counts until the unit itself is gone.
			if (unit.getFoodUsed() != 0) {
				getPlayer(unit.getPlayerIndex()).setUnitFoodUsed(unit, 0);
			}
			if (unit.getFoodMade() != 0) {
				getPlayer(unit.getPlayerIndex()).setUnitFoodMade(unit, 0);
			}
			unit.setRemovalPending(false);
			if (unit.isRemovedFromGame()) {
				// Its update already ended it in this step.
				continue;
			}
			this.units.remove(unit);
			for (final CAbility ability : unit.getAbilities()) {
				this.handleIdToAbility.remove(ability.getHandleId());
			}
			this.handleIdToUnit.remove(unit.getHandleId());
			this.simulationRenderController.removeUnit(unit);
			getPlayerHeroes(unit.getPlayerIndex()).remove(unit);
			unit.onRemove(this);
			freeUnitHandleId(unit);
		}
		this.removedUnits.clear();
	}

	/** A unit gone from the game gives its id back; nothing keyed by the id may stay for the next owner of it. */
	private void freeUnitHandleId(final CUnit unit) {
		if (!this.sharedVisions.isEmpty()) {
			for (final CPlayer viewer : this.players) {
				final long key = (((long) unit.getHandleId()) << 8) | viewer.getId();
				final CUnitVisionFogModifier existing = this.sharedVisions.remove(key);
				if (existing != null) {
					viewer.removeFogModifer(this, existing);
				}
			}
		}
		if (this.autocasters != null) {
			this.autocasters.remove(unit);
		}
		// A unit removed while it attacks still shows itself to the player it attacks; one that dies as that player's own
		// has kept it from before.
		getPlayer(unit.attackFogMod.getPlayerIndex()).removeFogModifer(this, unit.attackFogMod);
		unit.dropEvents();
		// A slow change a script began ends with the unit: its timer stops when it finds another one or none in force.
		this.flyHeightChanges.remove(unit);
		this.facingTurns.remove(unit);
		if (!this.unitInRangeEvents.isEmpty()) {
			this.unitInRangeEvents.removeIf(event -> {
				if (event.getCenter() != unit) {
					return false;
				}
				event.centerGone();
				return true;
			});
		}
		this.handleIdAllocator.release(unit);
		// Measured on 1.29: a dying unit keeps its pool numbers until it is gone.
		unit.freePoolIds(this.handleIdAllocator);
	}

	public float getGameTimeOfDay() {
		SimThreadGuard.assertSim();
		if ((this.falseTimeOfDay != null) && this.falseTimeOfDay.isInitialized()) {
			return this.falseTimeOfDay.getTimeOfDay();
		}
		return (this.currentGameDayTimeElapsed / this.gameplayConstants.getGameDayLength())
				* this.gameplayConstants.getGameDayHours();
	}

	/**
	 * The time of day a script reads: inside a timer that expires within a step, the time at that expiry rather than
	 * at the step's end (1.29: a timer 0.01 s after another reads a time of day 0.0005 hours later).
	 */
	public float getScriptTimeOfDay() {
		if ((this.falseTimeOfDay != null) && this.falseTimeOfDay.isInitialized()) {
			return this.falseTimeOfDay.getTimeOfDay();
		}
		final float dayLength = this.gameplayConstants.getGameDayLength();
		float elapsed = getScriptDayTimeElapsed();
		if (elapsed < 0) {
			elapsed += dayLength;
		}
		return (elapsed / dayLength) * this.gameplayConstants.getGameDayHours();
	}

	private float getScriptDayTimeElapsed() {
		final float elapsed = this.currentGameDayTimeElapsed - timeOfDayAheadOfScript();
		return ((elapsed < 0) && (this.timeOfDayScale > 0)) ? elapsed + this.gameplayConstants.getGameDayLength()
				: elapsed;
	}

	/** Seconds from the exact time of the timer now firing to the end of the step. */
	private double secondsLeftInStep() {
		if (Double.isNaN(this.timerFiringExactTime)) {
			return 0;
		}
		return Math.max(0, (this.gameTurnTick * (double) WarsmashConstants.SIMULATION_STEP_TIME)
				- this.timerFiringExactTime);
	}

	/** Game day seconds the step's clock has run past the exact time of the timer now firing. */
	private float timeOfDayAheadOfScript() {
		if ((this.falseTimeOfDay != null) || this.timeOfDaySuspended) {
			return 0;
		}
		return (float) (secondsLeftInStep() * this.timeOfDayScale);
	}

	/** Game day seconds at the end of the step, counted on from the script's: more than a day's if the day ends before. */
	private float dayTimeAtStepEnd(final float elapsed) {
		return ((this.timeOfDayScale > 0) && (this.currentGameDayTimeElapsed < elapsed))
				? this.currentGameDayTimeElapsed + this.gameplayConstants.getGameDayLength()
				: this.currentGameDayTimeElapsed;
	}

	/** Lets the clock run from the given value to the end of the step, after a change inside of the step. */
	private void continueDayTime(final float elapsed) {
		final float elapsedAtStepEnd = elapsed + timeOfDayAheadOfScript();
		this.currentGameDayTimeElapsed = (elapsedAtStepEnd == elapsed) ? elapsed
				: elapsedAtStepEnd % this.gameplayConstants.getGameDayLength();
		scheduleTimeOfDayEvents(elapsed, elapsedAtStepEnd, this.timerFiringExactTime);
	}

	private float dayTimeElapsedAt(final float hours) {
		return (hours / this.gameplayConstants.getGameDayHours()) * this.gameplayConstants.getGameDayLength();
	}

	public void setGameTimeOfDay(final float value) {
		final float timeOfDayBefore = getGameTimeOfDay();
		final float scriptTimeOfDayBefore = getScriptTimeOfDay();
		final float elapsedBefore = isFalseTimeOfDay() ? dayTimeElapsedAt(timeOfDayBefore) : getScriptDayTimeElapsed();
		float elapsedAfter = elapsedBefore;
		if (this.falseTimeOfDay != null) {
			this.falseTimeOfDay.setTimeOfDay(value);
			if (isFalseTimeOfDay()) {
				elapsedAfter = dayTimeElapsedAt(getGameTimeOfDay());
			}
		}
		else if (value != scriptTimeOfDayBefore) {
			elapsedAfter = dayTimeElapsedAt(value);
			cancelTimeOfDayEvents(elapsedBefore, true);
			continueDayTime(elapsedAfter);
		}
		final float timeOfDayAfter = getGameTimeOfDay();
		setDaytime((timeOfDayAfter >= this.gameplayConstants.getDawnTimeGameHours())
				&& (timeOfDayAfter < this.gameplayConstants.getDuskTimeGameHours()));
		checkTimeOfDayEvents(timeOfDayBefore, timeOfDayAfter);
		fireTimeOfDayJump(elapsedBefore, elapsedAfter);
	}

	public float getTimeOfDayScale() {
		return this.timeOfDayScale;
	}

	public void setTimeOfDayScale(final float timeOfDayScale) {
		if (timeOfDayScale == this.timeOfDayScale) {
			return;
		}
		final boolean insideStep = (secondsLeftInStep() > 0) && (this.falseTimeOfDay == null);
		final float elapsed = getScriptDayTimeElapsed();
		if (insideStep) {
			cancelTimeOfDayEvents(elapsed, false);
		}
		this.timeOfDayScale = timeOfDayScale;
		if (insideStep) {
			continueDayTime(elapsed);
		}
	}

	/** The events of abilities, which are active for a part of the day; those of triggers have a moment. */
	private void checkTimeOfDayEvents(final float timeOfDayBefore, final float timeOfDayAfter) {
		for (final TimeOfDayEvent timeOfDayEvent : CEventLists.firing(this.timeOfDayVariableEvents)) {
			if (!(timeOfDayEvent instanceof TimeOfDayVariableEvent) && !timeOfDayEvent.isMatching(timeOfDayBefore)
					&& timeOfDayEvent.isMatching(timeOfDayAfter)) {
				timeOfDayEvent.fire();
			}
		}
	}

	/** The clock was set, given in game day seconds: the triggers whose limit it was set to or passed run at once. */
	private void fireTimeOfDayJump(final float from, final float to) {
		if (from == to) {
			return;
		}
		for (final TimeOfDayEvent timeOfDayEvent : CEventLists.firing(this.timeOfDayVariableEvents)) {
			if (timeOfDayEvent instanceof TimeOfDayVariableEvent) {
				final TimeOfDayVariableEvent event = (TimeOfDayVariableEvent) timeOfDayEvent;
				if (event.isReachedByJump(from, to, dayTimeElapsedAt((float) event.getDoubleValue()),
						dayTimeElapsedAt(TIME_OF_DAY_TOLERANCE))) {
					event.fire();
				}
			}
		}
	}

	/** Drops the moments the clock, now at the given game day seconds, has not come to yet in this step. */
	private void cancelTimeOfDayEvents(final float elapsed, final boolean clockSet) {
		final float elapsedAtStepEnd = dayTimeAtStepEnd(elapsed);
		for (final TimeOfDayEvent timeOfDayEvent : this.timeOfDayVariableEvents) {
			if (timeOfDayEvent instanceof TimeOfDayVariableEvent) {
				final TimeOfDayVariableEvent event = (TimeOfDayVariableEvent) timeOfDayEvent;
				if ((event.crossing != null) && (event.registeredOnLimit ? clockSet
						: !Float.isNaN(dayTimeReached(event, elapsed, elapsedAtStepEnd)))) {
					event.cancel(this);
				}
			}
		}
	}

	/**
	 * Starts a timer for every trigger whose limit the clock reaches in this step, for the exact moment it does.
	 *
	 * @param from game day seconds at the start time
	 * @param to   game day seconds at the end of the step, more than a day's if the day ends before
	 */
	private void scheduleTimeOfDayEvents(final float from, final float to, final double startTime) {
		// Nearly every limit lies far from the bit of the day a step covers; at the day's end each one is looked at.
		final float hoursPerSecond = this.gameplayConstants.getGameDayHours() / this.gameplayConstants.getGameDayLength();
		final boolean dayEnds = to >= this.gameplayConstants.getGameDayLength();
		final double lowest = (Math.min(from, to) * hoursPerSecond) - TIME_OF_DAY_TOLERANCE;
		final double highest = (Math.max(from, to) * hoursPerSecond) + TIME_OF_DAY_TOLERANCE;
		for (int i = 0; i < this.timeOfDayVariableEvents.size(); i++) {
			final TimeOfDayEvent timeOfDayEvent = this.timeOfDayVariableEvents.get(i);
			if (timeOfDayEvent instanceof TimeOfDayVariableEvent) {
				final TimeOfDayVariableEvent event = (TimeOfDayVariableEvent) timeOfDayEvent;
				final double limit = event.getDoubleValue();
				if (dayEnds || ((limit >= lowest) && (limit <= highest))) {
					scheduleTimeOfDayEvent(event, from, to, startTime);
				}
			}
		}
	}

	private void scheduleTimeOfDayEvent(final TimeOfDayVariableEvent event, final float from, final float to,
			final double startTime) {
		if (event.crossing != null) {
			return;
		}
		final float reachedAt = dayTimeReached(event, from, to);
		if (Float.isNaN(reachedAt)) {
			return;
		}
		final double stepEnd = this.gameTurnTick * (double) WarsmashConstants.SIMULATION_STEP_TIME;
		final double time = startTime + (((double) reachedAt - from) / this.timeOfDayScale)
				+ (TIME_OF_DAY_PAST_LIMIT / Math.min(1, Math.abs(this.timeOfDayScale)));
		event.crossing = new TimeOfDayTimer(event);
		// The step's clock runs before its timers do, so the wait counts from the time the clock ran from.
		final double outerTime = this.timerFiringExactTime;
		this.timerFiringExactTime = startTime;
		event.crossing.startAt(this, Math.min(stepEnd, time));
		this.timerFiringExactTime = outerTime;
	}

	/** The game day seconds at which a clock running from one value to the other reaches the limit, or NaN. */
	private float dayTimeReached(final TimeOfDayVariableEvent event, final float from, final float to) {
		if (from == to) {
			return Float.NaN;
		}
		final float limit = dayTimeElapsedAt((float) event.getDoubleValue());
		final float dayEnd = Math.max(from, this.gameplayConstants.getGameDayLength());
		if (event.isReachedByRunning(from, Math.min(to, dayEnd), limit)) {
			return limit;
		}
		if (to < dayEnd) {
			return Float.NaN;
		}
		final float dayStart = dayEnd % this.gameplayConstants.getGameDayLength();
		if (event.isReachedByJump(dayEnd, dayStart, limit, dayTimeElapsedAt(TIME_OF_DAY_TOLERANCE))) {
			return dayEnd;
		}
		return event.isReachedByRunning(dayStart, dayStart + (to - dayEnd), limit) ? dayEnd + (limit - dayStart)
				: Float.NaN;
	}

	public void addFalseTimeOfDay(final int hour, final int minute, final float duration) {
		final float timeOfDayBefore = getGameTimeOfDay();
		this.falseTimeOfDay = new FalseTimeOfDay(hour, minute,
				CTimer.wholeSteps(duration));
		checkTimeOfDayEvents(timeOfDayBefore, getGameTimeOfDay());
	}

	public boolean isFalseTimeOfDay() {
		return ((this.falseTimeOfDay != null) && this.falseTimeOfDay.isInitialized());
	}

	int getDrawnFacingTick() {
		final double time = CTimer.currentTime(this);
		if (time != this.drawnFacingTime) {
			this.drawnFacingTime = time;
			this.drawnFacingTick = CUnitUpdate.drawnFacingTick(time);
		}
		return this.drawnFacingTick;
	}

	public int getGameTurnTick() {
		SimThreadGuard.assertSim();
		return this.gameTurnTick;
	}

	public CWorldCollision getWorldCollision() {
		return this.worldCollision;
	}

	public CRegionManager getRegionManager() {
		return this.regionManager;
	}

	public CGameplayConstants getGameplayConstants() {
		return this.gameplayConstants;
	}

	public Random getSeededRandom() {
		return this.seededRandom;
	}

	/** See {@link #combatRandom}. */
	public Random getCombatRandom() {
		if (this.combatRandom == null) {
			this.combatRandom = new Random(combatSeed(this.seededRandom));
		}
		return this.combatRandom;
	}

	/**
	 * The loading game is read in place, so a field the save lacks holds what the new game made of it. Where that is
	 * not what the old game had, it is worked out again from what the save did bring.
	 */
	@Override
	public void initAddedFields(final Set<String> fieldNames) {
		if (fieldNames.contains("combatRandom")) {
			// The new game seeded a stream of its own; the save's game had none, and takes it from its main stream.
			this.combatRandom = null;
		}
		if (fieldNames.contains("channelOrderTakesPoint")) {
			this.channelOrderTakesPoint = new HashMap<>();
		}
		if (fieldNames.contains("creepCamps")) {
			// The new game's are empty here; the save's are found again from its creeps.
			this.creepCamps = null;
		}
		if (fieldNames.contains("wayGates")) {
			this.wayGates = null;
		}
		if (fieldNames.contains("timerQueue")) {
			// The save keeps its timers in the list it was made with; the new game's own are not the save's.
			this.timerQueue = new CTimerQueue();
		}
		if (fieldNames.contains("unitSlots")) {
			// The places its units would have taken with none given again: in the order they were made.
			this.unitSlots = new CUnitSlots();
			final List<CUnit> made = getUnitsIncludingNew();
			made.sort(Comparator.comparingInt(CUnit::getCreationOrder).thenComparingInt(CUnit::getHandleId));
			for (final CUnit unit : made) {
				unit.setSlot(this.unitSlots.take(unit.isMadeBeforeStart()));
			}
		}
		if (fieldNames.contains("platformData")) {
			// Saves from before this field had lost who waits for food as well.
			for (final CUnit unit : this.units) {
				CUnitProduction.waitAgainForFood(unit, this);
			}
		}
		if (fieldNames.contains("started") && (this.gameTurnTick >= MAP_START_TICKS)) {
			// The map's own units are made in the first steps only, which the loaded game is past.
			this.started = true;
		}
	}

	/** The combat stream as it is, null while a loaded old save has not used it yet. */
	Random getCombatRandomIfMade() {
		return this.combatRandom;
	}

	/** The map information's melee flag. */
	private boolean meleeMap;

	public void setMeleeMap(final boolean meleeMap) {
		this.meleeMap = meleeMap;
	}

	public boolean isMeleeMap() {
		return this.meleeMap;
	}

	/** Set before the map's script runs, from the game setup, a replay or a LAN game's start. */
	public void setStartTime(final CGameStartTime startTime) {
		this.startTimeSeconds = startTime.getSeconds();
		this.startTimeZoneOffset = startTime.getZoneOffsetSeconds();
	}

	public CPlatformData getPlatformData() {
		return this.platformData;
	}

	public CGameStartTime getStartTime() {
		return new CGameStartTime(this.startTimeSeconds, this.startTimeZoneOffset);
	}

	public long getStartTimeSeconds() {
		return this.startTimeSeconds;
	}

	public int getStartTimeZoneOffset() {
		return this.startTimeZoneOffset;
	}

	/** SetRandomSeed: every random stream of the game starts again from the seed. */
	public void setRandomSeed(final int seed) {
		this.seededRandom.setSeed(seed);
		this.combatRandom = new Random(combatSeed(this.seededRandom));
	}

	/**
	 * The combat stream's seed follows from the main stream's state without drawing from it: java.util.Random keeps
	 * its seed private, so a copy made through its serialized form draws instead.
	 */
	private static long combatSeed(final Random random) {
		try {
			final ByteArrayOutputStream bytes = new ByteArrayOutputStream(128);
			try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
				out.writeObject(random);
			}
			try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
				return ((Random) in.readObject()).nextLong() ^ COMBAT_SEED_SALT;
			}
		}
		catch (final IOException | ClassNotFoundException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Built on first use from this game's data and tileset; a loaded save from before it was kept builds it again. */
	public RandomTypeHandler getRandomTypes() {
		if (this.randomTypes == null) {
			this.randomTypes = new RandomTypeHandler();
		}
		return this.randomTypes;
	}

	/** The part of the last step (0 to 1) that lies after the expiry of the timer whose callback runs; 0 outside of one. */
	public float getStepRest() {
		final double time = this.timerFiringExactTime;
		if (Double.isNaN(time)) {
			return 0;
		}
		final double rest = this.gameTurnTick - (time / WarsmashConstants.SIMULATION_STEP_TIME);
		// a timer that expires with the step itself is only a rounding away from it
		return rest < STEP_REST_ROUNDING ? 0 : (float) Math.min(1, rest);
	}

	public double getTimerFiringExactTime() {
		return this.timerFiringExactTime;
	}

	public void setTimerFiringExactTime(final double time) {
		this.timerFiringExactTime = time;
	}

	/** Whether a unit is casting without an order right now, or a missile of such a cast hits. */
	public boolean isInOrderlessCast() {
		return this.inOrderlessCast;
	}

	/** Returns what it was. */
	public boolean setInOrderlessCast(final boolean inOrderlessCast) {
		final boolean before = this.inOrderlessCast;
		this.inOrderlessCast = inOrderlessCast;
		return before;
	}

	public CListenerWalk getListenerWalk() {
		if (this.listenerWalk == null) {
			this.listenerWalk = new CListenerWalk();
		}
		return this.listenerWalk;
	}

	/** The unit ticks of this game, counted as the original game counts them. */
	public CUnitClock getUnitClock() {
		if (this.unitClock == null) {
			this.unitClock = new CUnitClock();
		}
		return this.unitClock;
	}

	public HeroRevivalWatch getRevivalWatch() {
		if (this.revivalWatch == null) {
			this.revivalWatch = new HeroRevivalWatch();
		}
		return this.revivalWatch;
	}

	/** Reads a script timer for {@link HeroRevivalWatch}. */
	public HeroRevivalWatch.Probe getRevivalProbe() {
		if (this.revivalProbe == null) {
			this.revivalProbe = new HeroRevivalWatch.Probe() {
				@Override
				public boolean running(final Object timer) {
					return ((CTimer) timer).isRunning();
				}

				@Override
				public boolean repeats(final Object timer) {
					return ((CTimer) timer).isRepeats();
				}

				@Override
				public float remaining(final Object timer) {
					return ((CTimer) timer).getRemaining(CSimulation.this);
				}

				@Override
				public int startTick(final Object timer) {
					return (int) Math.round(((CTimer) timer).getScheduleTime() / WarsmashConstants.SIMULATION_STEP_TIME);
				}

				@Override
				public double startTime(final Object timer) {
					return ((CTimer) timer).getScheduleTime();
				}

				@Override
				public float timeout(final Object timer) {
					return ((CTimer) timer).getTimeoutTime();
				}

				@Override
				public Object handlerKey(final Object timer) {
					return timer instanceof CTimerJassBase ? ((CTimerJassBase) timer).getHandlerKey() : null;
				}
			};
		}
		return this.revivalProbe;
	}

	public long nextTimerSequence() {
		return ++this.timerStarts;
	}

	public void unitDamageEvent(final CUnit damagedUnit, final String weaponSound, final String armorType) {
		this.simulationRenderController.spawnDamageSound(damagedUnit, weaponSound, armorType);
	}

	public void destructableDamageEvent(final CDestructable damagedDestructable, final String weaponSound,
			final String armorType) {
		this.simulationRenderController.spawnDamageSound(damagedDestructable, weaponSound, armorType);
	}

	public void itemDamageEvent(final CItem damageItem, final String weaponSound, final String armorType) {
		this.simulationRenderController.spawnDamageSound(damageItem, weaponSound, armorType);
	}

	public void unitConstructedEvent(final CUnit constructingUnit, final CUnit constructedStructure) {
		this.simulationRenderController.spawnUnitConstructionSound(constructingUnit, constructedStructure);
		getPlayer(constructedStructure.getPlayerIndex()).firePlayerUnitEvents(constructedStructure,
				CommonTriggerExecutionScope::unitConstructStartScope, JassGameEventsWar3.EVENT_PLAYER_UNIT_CONSTRUCT_START);
	}

	public void unitUpgradingEvent(final CUnit cUnit, final War3ID upgradeIdType) {
		this.simulationRenderController.unitUpgradingEvent(cUnit, upgradeIdType);
	}

	public void unitCancelUpgradingEvent(final CUnit cUnit, final War3ID upgradeIdType) {
		this.simulationRenderController.unitCancelUpgradingEvent(cUnit, upgradeIdType);
	}

	public boolean isNeutralAggressive(final int playerIndex) {
		return playerIndex == (this.players.size() - 4);
	}

	/**
	 * Measured on 1.29: units of Neutral Hostile and of a computer player that runs no AI script cast their spells by
	 * themselves while they fight (a scripted Blademaster casts Mirror Image as soon as an enemy comes at him). The
	 * heroes of a campaign AI player do the same (Thunder Clap, Storm Bolt, Blizzard, Flame Strike, Banish, Holy Light
	 * and the others) although the script only sends the wave.
	 */
	public boolean castsSpellsByItself(final int playerIndex) {
		if (isNeutralAggressive(playerIndex)) {
			return true;
		}
		final CPlayer player = getPlayer(playerIndex);
		if ((player == null) || (player.getController() != CMapControl.COMPUTER)) {
			return false;
		}
		return !isMeleeAiPlayer(player);
	}

	/** Whether the player runs a campaign AI script; its heroes cast a wider set of spells than creeps do. */
	public boolean isCampaignAiPlayer(final int playerIndex) {
		final CPlayer player = getPlayer(playerIndex);
		return (player != null) && (player.getController() == CMapControl.COMPUTER) && (player.getAiScript() != null)
				&& player.getAiScript().getController().isCampaign();
	}

	private static boolean isMeleeAiPlayer(final CPlayer player) {
		final JassAIEnvironment aiScript = player.getAiScript();
		return (aiScript != null) && !aiScript.getController().isCampaign();
	}

	/**
	 * Whether the spells of the player's units come from the creep rules: Neutral Hostile, and the heroes of a
	 * campaign AI player.
	 */
	public boolean castsCreepSpells(final int playerIndex) {
		if (isNeutralAggressive(playerIndex)) {
			return true;
		}
		final CPlayer player = getPlayer(playerIndex);
		return (player != null) && (player.getController() == CMapControl.COMPUTER) && (player.getAiScript() != null)
				&& player.getAiScript().getController().isCampaign();
	}

	/**
	 * Measured on 1.29: the units of a computer player that runs a melee AI script, or no script at all, use their
	 * spells by the same rules (answers to hits, the player's queue of target spells).
	 */
	boolean usesComputerCasting(final int playerIndex) {
		final CPlayer player = getPlayer(playerIndex);
		return (player != null) && (player.getController() == CMapControl.COMPUTER)
				&& ((player.getAiScript() == null) || !player.getAiScript().getController().isCampaign());
	}

	/** The camps of creeps the computer players know. */
	public CCreepCamps creepCamps() {
		return (this.creepCamps != null) ? this.creepCamps : CCreepCamps.of(this);
	}

	public CWayGates getWayGates() {
		if (this.wayGates == null) {
			// a save from before the list
			this.wayGates = CWayGates.of(this);
		}
		return this.wayGates;
	}

	void joinCreepCamps(final CUnit unit) {
		if (isNeutralAggressive(unit.getPlayerIndex())) {
			this.creepCamps = creepCamps();
			this.creepCamps.join(this, unit);
		}
	}

	void leaveCreepCamps(final CUnit unit) {
		if (isNeutralAggressive(unit.getPlayerIndex()) && (this.creepCamps != null)) {
			this.creepCamps.leave(unit);
		}
	}

	CComputerCasting getComputerCasting() {
		return this.computerCasting;
	}

	/** The computer player has ordered the unit to attack the target, which is an occasion for its spells too. */
	public void onSentAgainst(final CUnit unit, final CUnit target) {
		this.computerCasting.onSent(this, unit, target);
	}

	/**
	 * Sends a computer player's hero home with Mass Teleport or a Scroll of Town Portal.
	 *
	 * @return true when he is on his way
	 */
	public boolean teleportHome(final CUnit hero, final CUnit hall) {
		return this.computerCasting.teleportHome(this, hero, hall);
	}

	public CHarmfulAreas getHarmfulAreas() {
		return this.harmfulAreas;
	}

	public boolean isNeutralPassive(final int playerIndex) {
		return playerIndex == (this.players.size() - 1);
	}

	public int getNeutralPassivePlayerIndex() {
		return this.players.size() - 1;
	}

	public void setScriptOrder(final boolean scriptOrder) {
		this.scriptOrder = scriptOrder;
	}

	public boolean isScriptOrder() {
		return this.scriptOrder;
	}

	public void setScriptTargetOrder(final boolean scriptTargetOrder) {
		this.scriptTargetOrder = scriptTargetOrder;
	}

	public boolean isScriptTargetOrder() {
		return this.scriptTargetOrder;
	}

	public void setScriptPointOrder(final boolean scriptPointOrder) {
		this.scriptPointOrder = scriptPointOrder;
	}

	public boolean isScriptPointOrder() {
		return this.scriptPointOrder;
	}

	public CQuestLog getQuestLog() {
		return this.questLog;
	}

	public CTerrainTypeChanges getTerrainTypeChanges() {
		return this.terrainTypeChanges;
	}

	public CTerrainDeformations getTerrainDeformations() {
		return this.terrainDeformations;
	}

	public boolean isAllianceChangesLocked() {
		return this.mapConfig.isMapFlagSet(CMapFlag.MAP_LOCK_ALLIANCE_CHANGES);
	}

	/** After loading a saved game: the scripts and the interface keep the map settings they were made with. */
	public void keepLoadedSettingsIn(final War3MapConfig config) {
		config.restore(this.mapConfig);
		this.mapConfig = config;
	}

	public boolean isSharedAdvancedControl() {
		return this.mapConfig.isMapFlagSet(CMapFlag.MAP_SHARED_ADVANCED_CONTROL);
	}

	public boolean isResourceTradingLocked() {
		return this.mapConfig.isMapFlagSet(CMapFlag.MAP_LOCK_RESOURCE_TRADING);
	}

	public boolean isResourceTradingAlliesOnly() {
		return this.mapConfig.isMapFlagSet(CMapFlag.MAP_RESOURCE_TRADING_ALLIES_ONLY);
	}

	@Override
	public CPlayer getPlayer(final int index) {
		SimThreadGuard.assertSim();
		return this.players.get(index);
	}

	public CPlayerUnitOrderExecutor getDefaultPlayerUnitOrderExecutor(final int index) {
		return this.defaultPlayerUnitOrderExecutors.get(index);
	}

	public CPlayerCommandLog getPlayerCommandLog() {
		if (this.playerCommandLog == null) {
			this.playerCommandLog = new CPlayerCommandLog();
		}
		return this.playerCommandLog;
	}

	public CPlayerCommandHost getPlayerCommandHost() {
		return this.playerCommandHost == null ? CPlayerCommandHost.NONE : this.playerCommandHost;
	}

	public void setPlayerCommandHost(final CPlayerCommandHost playerCommandHost) {
		this.playerCommandHost = playerCommandHost;
	}

	/** The script frames of the game's interface, which turn a frame command back into the triggers of its event. */
	public void setFrameEventHandler(final CFrameEventHandler frameEventHandler) {
		this.frameEventHandler = frameEventHandler;
	}

	public CFrameEventHandler getFrameEventHandler() {
		return this.frameEventHandler;
	}

	public CommandErrorListener getCommandErrorListener() {
		return this.commandErrorListener;
	}

	public void unitConstructFinishEvent(final CUnit constructedStructure) {
		this.simulationRenderController.spawnUnitConstructionFinishSound(constructedStructure);
		showStructureComplete(constructedStructure);
		noteAlertPosition(constructedStructure);
	}

	public void unitUpgradeFinishEvent(final CUnit constructedStructure) {
		this.simulationRenderController.spawnUnitUpgradeFinishSound(constructedStructure);
		showStructureComplete(constructedStructure);
		noteAlertPosition(constructedStructure);
	}

	private void showStructureComplete(final CUnit structure) {
		if (this.commandErrorListener != null) {
			this.commandErrorListener.showStructureCompleteAlert(structure.getPlayerIndex(), structure.getTypeId());
		}
	}

	public void unitAttackedEvent(final CUnit unit, final CUnit attacker) {
		if (this.commandErrorListener != null) {
			this.commandErrorListener.unitAttacked(unit, attacker);
		}
	}

	private void noteAlertPosition(final CUnit unit) {
		if (this.commandErrorListener != null) {
			this.commandErrorListener.noteAlertPosition(unit.getPlayerIndex(), unit.getX(), unit.getY());
		}
	}

	public void createDeathExplodeEffect(final CUnit cUnit, final War3ID explodesOnDeathBuffId) {
		this.simulationRenderController.spawnDeathExplodeEffect(cUnit, explodesOnDeathBuffId);
	}

	public HandleIdAllocator getHandleIdAllocator() {
		return this.handleIdAllocator;
	}

	public List<CPlayer> getPlayers() {
		return this.players;
	}

	public List<CEffect> getProjectiles() {
		return this.projectiles;
	}

	/** Missiles launched since the last move, which join the projectile list at the next step. */
	public List<CEffect> getPendingProjectiles() {
		return this.newProjectiles;
	}

	/**
	 * Called at the very end of every step, on the thread that runs steps, after the checksum. It may only read the
	 * simulation.
	 */
	public interface StepEndListener {
		void onStepEnd(CSimulation simulation);
	}

	public void setStepEndListener(final StepEndListener listener) {
		this.stepEndListener = listener;
	}

	public StepEndListener getStepEndListener() {
		return this.stepEndListener;
	}

	/** The queued timers in the order they fire (a copy). */
	public List<CTimer> getActiveTimers() {
		return timers().inOrder();
	}

	private CTimerQueue timers() {
		final LinkedList<CTimer> saved = this.activeTimers;
		if (saved != null) {
			// Read once every object of the save has its added fields, so the timers' keys are complete.
			this.activeTimers = null;
			this.timerQueue.addInOrder(saved);
		}
		return this.timerQueue;
	}

	public List<CTimer> getAddedTimers() {
		return this.addedTimers;
	}

	/** By player index; a player that never moved a unit has none. */
	public CPathfindingProcessor[] getPathfindingProcessors() {
		return this.pathfindingProcessors;
	}

	public CPathfindingProcessor.SharedGraph getPathfindingGraph() {
		return this.pathfindingGraph;
	}

	public void unitTrainedEvent(final CUnit trainingUnit, final CUnit trainedUnit) {
		this.simulationRenderController.spawnUnitReadySound(trainedUnit);
		noteAlertPosition(trainedUnit);
	}

	public void researchFinishEvent(final CUnit cUnit, final War3ID queuedRawcode, final int level) {
		getCommandErrorListener().showUpgradeCompleteAlert(cUnit.getPlayerIndex(), queuedRawcode, level);
		noteAlertPosition(cUnit);
	}

	public void heroReviveEvent(final CUnit trainingUnit, final CUnit trainedUnit) {
		this.simulationRenderController.heroRevived(trainedUnit, true);
		this.simulationRenderController.spawnUnitReadySound(trainedUnit);
		noteAlertPosition(trainedUnit);
	}

	public void heroScriptReviveEvent(final CUnit hero, final boolean doEyecandy) {
		this.simulationRenderController.heroRevived(hero, doEyecandy);
	}

	public void unitRepositioned(final CUnit cUnit) {
		if (cUnit.getMoveBehavior() != null) {
			cUnit.getMoveBehavior().onPlacedElsewhere();
		}
		this.simulationRenderController.unitRepositioned(cUnit);
	}

	public void unitGainResourceEvent(final CUnit unit, final int playerIndex, final ResourceType resourceType,
			final int amount) {
		switch (resourceType) {
		case GOLD: {
			spawnTextTag(unit, playerIndex, TextTagConfigType.GOLD, amount);
			break;
		}
		case LUMBER: {
			spawnTextTag(unit, playerIndex, TextTagConfigType.LUMBER, amount);
			break;
		}
		}
	}

	public void spawnBountyEffect(final CUnit unit, final int playerIndex) {
		this.simulationRenderController.spawnBountyEffect(unit.getX(), unit.getY(), playerIndex);
	}

	public TextTag spawnTextTag(final CUnit unit, final int playerIndex, final TextTagConfigType type,
			final int amount) {
		return forReceiver(this.simulationRenderController.spawnTextTag(unit, type, amount), playerIndex, type);
	}

	public TextTag spawnTextTag(final CUnit unit, final int playerIndex, final TextTagConfigType type,
			final String message) {
		return forReceiver(this.simulationRenderController.spawnTextTag(unit, type, message), playerIndex, type);
	}

	private static TextTag forReceiver(final TextTag textTag, final int playerIndex, final TextTagConfigType type) {
		if ((textTag != null) && (type != null) && type.isShownToReceiverOnly()) {
			textTag.setReceivingPlayer(playerIndex);
		}
		return textTag;
	}

	public TextTag createTextTag() {
		final TextTag textTag = this.simulationRenderController.createTextTag();
		textTag.setHandleId(this.handleIdAllocator.createTextTagId());
		this.scriptTextTags.add(textTag);
		return textTag;
	}

	/** A text tag that is gone already, by the script or at the end of its life, may share its id with a later one. */
	public void destroyTextTag(final TextTag textTag) {
		if (!this.scriptTextTags.remove(textTag)) {
			return;
		}
		final TextTag drawn = textTag.drawn();
		if (drawn != null) {
			this.simulationRenderController.destroyTextTag(drawn);
		}
		this.handleIdAllocator.freeTextTagId(textTag.getHandleId());
	}

	/** The text tags scripts made that are not destroyed yet. */
	public List<TextTag> getScriptTextTags() {
		return this.scriptTextTags;
	}

	/** The image takes the next number of the image pool. */
	public void addImage(final CImage image) {
		image.setHandleId(this.handleIdAllocator.createImageId());
		this.scriptImages.add(image);
	}

	public void destroyImage(final CImage image) {
		if (image.isValid() && !image.isDestroyed()) {
			image.destroy();
			this.scriptImages.remove(image);
			this.handleIdAllocator.freeImageId(image.getHandleId());
		}
	}

	public List<CImage> getScriptImages() {
		return this.scriptImages;
	}

	public void addTrackable(final CTrackable trackable) {
		this.trackables.add(trackable);
	}

	public CCommandEvents getCommandEvents() {
		return this.commandEvents;
	}

	public List<CTrackable> getTrackables() {
		return this.trackables;
	}

	public CMultiboard getShownMultiboard() {
		return this.multiboardsSuppressed ? null : this.shownMultiboard;
	}

	public void setShownMultiboard(final CMultiboard shownMultiboard) {
		this.shownMultiboard = shownMultiboard;
	}

	public boolean isShownMultiboard(final CMultiboard board) {
		return this.shownMultiboard == board;
	}

	public void setMultiboardsSuppressed(final boolean multiboardsSuppressed) {
		this.multiboardsSuppressed = multiboardsSuppressed;
	}

	/** Measured on 1.29: a script text tag that runs out of life gives its id back like a destroyed one. */
	private void expireScriptTextTags() {
		for (int i = this.scriptTextTags.size() - 1; i >= 0; i--) {
			final TextTag textTag = this.scriptTextTags.get(i);
			if (textTag.advanceGameAge(WarsmashConstants.SIMULATION_STEP_TIME)) {
				destroyTextTag(textTag);
			}
		}
	}

	public void unitGainLevelEvent(final CUnit unit, final boolean showEffect) {
		unit.fireHeroLevelEvents(this);
		if (showEffect) {
			this.simulationRenderController.spawnGainLevelEffect(unit);
		}
	}

	public void heroCreateEvent(final CUnit hero) {
		getPlayerHeroes(hero.getPlayerIndex()).add(hero);
	}

	public void unitPickUpItemEvent(final CUnit cUnit, final CItem item) {
		this.simulationRenderController.spawnUIUnitGetItemSound(cUnit, item);
	}

	public void unitDropItemEvent(final CUnit cUnit, final CItem item) {
		this.simulationRenderController.spawnUIUnitDropItemSound(cUnit, item);
	}

	public List<CUnit> getPlayerHeroes(final int playerIndex) {
		return this.players.get(playerIndex).getHeroes();
	}

	public void unitsLoaded() {
		// called on startup after the system loads the map's units layer, but not any
		// custom scripts yet
		finishAddingNewUnits();
		for (final CUnit unit : this.units) {
			final CPlayer player = this.players.get(unit.getPlayerIndex());
			player.setUnitFoodUsed(unit, unit.getUnitType().getFoodUsed());
			player.setUnitFoodMade(unit, unit.getUnitType().getFoodMade());
			player.addTechtreeUnlocked(this, unit.getTypeId());
			unit.unlockUpgradedFromTypes(this, player);
			player.scoreUnitGained(unit.getUnitType());
		}
	}

	public CWidget getWidget(final int handleId) {
		SimThreadGuard.assertSim();
		final CUnit unit = this.handleIdToUnit.get(handleId);
		if (unit != null) {
			return unit;
		}
		final CDestructable destructable = this.handleIdToDestructable.get(handleId);
		if (destructable != null) {
			return destructable;
		}
		final CItem item = this.handleIdToItem.get(handleId);
		if (item != null) {
			return item;
		}
		return null;
	}

	public void createTemporarySpellEffectOnUnit(final CUnit unit, final War3ID alias, final CEffectType effectType) {
		this.simulationRenderController.spawnTemporarySpellEffectOnUnit(unit, alias, effectType);
	}

	public SimulationRenderComponentModel createPersistentSpellEffectOnUnit(final CUnit unit, final War3ID alias,
			final CEffectType effectType) {
		return this.simulationRenderController.spawnPersistentSpellEffectOnUnit(unit, alias, effectType);
	}

	public SimulationRenderComponentModel createPersistentSpellEffectOnUnit(final CUnit unit, final War3ID alias,
			final CEffectType effectType, final int index) {
		return this.simulationRenderController.spawnPersistentSpellEffectOnUnit(unit, alias, effectType, index);
	}

	public SimulationRenderComponent unitSoundEffectEvent(final CUnit caster, final War3ID alias) {
		return this.simulationRenderController.spawnAbilitySoundEffect(caster, alias);
	}

	public SimulationRenderComponent unitLoopSoundEffectEvent(final CUnit caster, final War3ID alias) {
		return this.simulationRenderController.loopAbilitySoundEffect(caster, alias);
	}

	public void unitStopSoundEffectEvent(final CUnit caster, final War3ID alias) {
		this.simulationRenderController.stopAbilitySoundEffect(caster, alias);
	}

	public SimulationRenderComponent locationSoundEffectEvent(final float x, final float y, final War3ID alias, final boolean looping) {
		return this.simulationRenderController.spawnAbilitySoundEffect(x, y, alias, looping);
	}

	public void unitPreferredSelectionReplacement(final CUnit unit, final CUnit newUnit) {
		for (final CPlayer player : this.players) {
			player.getSelection().unitReplaced(unit, newUnit);
		}
		this.simulationRenderController.unitPreferredSelectionReplacement(unit, newUnit);
	}

	public void registerTimeOfDayEvent(final TimeOfDayEvent timeOfDayEvent) {
		this.timeOfDayVariableEvents.add(timeOfDayEvent);
	}

	public boolean isTimeOfDayEventRegistered(final TimeOfDayEvent timeOfDayEvent) {
		return this.timeOfDayVariableEvents.contains(timeOfDayEvent);
	}

	public void unregisterTimeOfDayEvent(final TimeOfDayEvent timeOfDayEvent) {
		this.timeOfDayVariableEvents.remove(timeOfDayEvent);
	}

	public void registerOnTickEvent(final Trigger trigger) {
		this.addedOnTickTriggers.add(trigger);
	}

	public void unregisterOnTickEvent(final Trigger trigger) {
		this.removedOnTickTriggers.add(trigger);
	}

	public RemovableTriggerEvent registerTimeOfDayEvent(final GlobalScope globalScope, final Trigger trigger,
			final CLimitOp opcode, final double doubleValue) {
		final TimeOfDayVariableEvent timeOfDayVariableEvent = new TimeOfDayVariableEvent(trigger, opcode, doubleValue,
				globalScope);
		this.timeOfDayVariableEvents.add(timeOfDayVariableEvent);
		if (!this.timeOfDaySuspended && (this.falseTimeOfDay == null) && (opcode != CLimitOp.NOT_EQUAL)) {
			final float elapsed = getScriptDayTimeElapsed();
			if (elapsed == dayTimeElapsedAt((float) doubleValue)) {
				timeOfDayVariableEvent.registeredOnLimit = true;
				timeOfDayVariableEvent.crossing = new TimeOfDayTimer(timeOfDayVariableEvent);
				timeOfDayVariableEvent.crossing.start(this);
			}
			else if (secondsLeftInStep() > 0) {
				scheduleTimeOfDayEvent(timeOfDayVariableEvent, elapsed, dayTimeAtStepEnd(elapsed),
						this.timerFiringExactTime);
			}
		}
		return new TimeOfDayEventRegistration(this, trigger, timeOfDayVariableEvent);
	}

	static final class FogUpdateTimer extends CTimer {
		@Override
		public void onFire(final CSimulation simulation) {
			simulation.updateFogOfWar();
			// Those due in this very step are not lost to the update.
			simulation.showMadeFogModifiers();
		}
	}

	/** Runs a trigger at the moment the time of day reaches its limit. */
	private static final class TimeOfDayTimer extends CTimer {
		private final TimeOfDayVariableEvent event;

		private TimeOfDayTimer(final TimeOfDayVariableEvent event) {
			this.event = event;
		}

		@Override
		protected boolean isExactTiming() {
			return true;
		}

		@Override
		public void onFire(final CSimulation simulation) {
			this.event.crossing = null;
			this.event.registeredOnLimit = false;
			this.event.fire();
		}
	}

	private static final class TimeOfDayEventRegistration extends RemovableTriggerEvent {
		@SavedFormerly("this$0")
		private final CSimulation simulation;
		@SavedFormerly("val$timeOfDayVariableEvent")
		private final TimeOfDayVariableEvent event;

		private TimeOfDayEventRegistration(final CSimulation simulation, final Trigger trigger,
				final TimeOfDayVariableEvent event) {
			super(trigger);
			this.simulation = simulation;
			this.event = event;
		}

		@Override
		public void remove() {
			this.simulation.timeOfDayVariableEvents.remove(this.event);
			this.event.cancel(this.simulation);
		}
	}

	public RemovableTriggerEvent registerGameEvent(final GlobalScope globalScope, final Trigger trigger,
			final JassGameEventsWar3 gameEvent) {
		final List<Trigger> triggers = this.gameEventTriggers.computeIfAbsent(gameEvent, key -> new ArrayList<>());
		if ((gameEvent != JassGameEventsWar3.EVENT_GAME_LOADED) && (gameEvent != JassGameEventsWar3.EVENT_GAME_SAVE)
				&& (gameEvent != JassGameEventsWar3.EVENT_GAME_SHOW_SKILL)
				&& (gameEvent != JassGameEventsWar3.EVENT_GAME_BUILD_SUBMENU)) {
			Log.warn("Game event not yet implemented: " + gameEvent);
		}
		triggers.add(trigger);
		return new GameEventRegistration(trigger, triggers);
	}

	private static final class GameEventRegistration extends RemovableTriggerEvent {
		private final Trigger trigger;
		private final List<Trigger> triggers;

		private GameEventRegistration(final Trigger trigger, final List<Trigger> triggers) {
			super(trigger);
			this.trigger = trigger;
			this.triggers = triggers;
		}

		@Override
		public void remove() {
			this.triggers.remove(this.trigger);
		}
	}

	public void fireGameEvent(final JassGameEventsWar3 gameEvent) {
		final List<Trigger> triggers = this.gameEventTriggers.get(gameEvent);
		if (triggers != null) {
			for (final Trigger trigger : CEventLists.firing(triggers)) {
				if (!trigger.isEnabled()) {
					continue;
				}
				final CommonTriggerExecutionScope scope = CommonTriggerExecutionScope.gameEventScope(gameEvent,
						trigger);
				trigger.fire(this.globalScope, scope, scope);
			}
		}
	}

	public String getSaveBasicFilename() {
		return this.saveBasicFilename;
	}

	public void setSaveBasicFilename(final String saveBasicFilename) {
		this.saveBasicFilename = saveBasicFilename;
	}

	private List<CGlobalEvent> getOrCreateEventList(final JassGameEventsWar3 eventType) {
		List<CGlobalEvent> eventList = this.eventTypeToEvents.get(eventType);
		if (eventList == null) {
			eventList = new ArrayList<>();
			this.eventTypeToEvents.put(eventType, eventList);
		}
		return eventList;
	}

	protected List<CGlobalEvent> getEventList(final JassGameEventsWar3 eventType) {
		return this.eventTypeToEvents.get(eventType);
	}

	public void removeGlobalEvent(final CGlobalEvent globalEvent) {
		final List<CGlobalEvent> eventList = getEventList(globalEvent.getEventType());
		if (eventList != null) {
			eventList.remove(globalEvent);
		}
	}

	public void fireSpellEventsNoTarget(final JassGameEventsWar3 eventId, final CAbility spellAbility,
			final CUnit spellAbilityUnit) {
		final List<CGlobalEvent> eventList = getEventList(eventId);
		if (eventList != null) {
			for (final CGlobalEvent event : CEventLists.firing(eventList)) {
				event.fire(spellAbilityUnit, CommonTriggerExecutionScope.unitSpellNoTargetScope(eventId,
						event.getTrigger(), spellAbility, spellAbilityUnit, spellAbility.getAlias()));
			}
		}
	}

	public void fireSpellEventsPointTarget(final JassGameEventsWar3 eventId, final CAbility spellAbility,
			final CUnit spellAbilityUnit, final AbilityPointTarget abilityPointTarget) {
		final List<CGlobalEvent> eventList = getEventList(eventId);
		if (eventList != null) {
			for (final CGlobalEvent event : CEventLists.firing(eventList)) {
				event.fire(spellAbilityUnit,
						CommonTriggerExecutionScope.unitSpellPointScope(eventId, event.getTrigger(), spellAbility,
								spellAbilityUnit, abilityPointTarget, spellAbility.getAlias()));
			}
		}
	}

	public void fireSpellEventsUnitTarget(final JassGameEventsWar3 eventId, final CAbility spellAbility,
			final CUnit spellAbilityUnit, final CUnit unitTarget) {
		final List<CGlobalEvent> eventList = getEventList(eventId);
		if (eventList != null) {
			for (final CGlobalEvent event : CEventLists.firing(eventList)) {
				event.fire(spellAbilityUnit, CommonTriggerExecutionScope.unitSpellTargetUnitScope(eventId,
						event.getTrigger(), spellAbility, spellAbilityUnit, unitTarget, spellAbility.getAlias()));
			}
		}
	}

	public void fireSpellEventsItemTarget(final JassGameEventsWar3 eventId, final CAbility spellAbility,
			final CUnit spellAbilityUnit, final CItem itemTarget) {
		final List<CGlobalEvent> eventList = getEventList(eventId);
		if (eventList != null) {
			for (final CGlobalEvent event : CEventLists.firing(eventList)) {
				event.fire(spellAbilityUnit, CommonTriggerExecutionScope.unitSpellTargetItemScope(eventId,
						event.getTrigger(), spellAbility, spellAbilityUnit, itemTarget, spellAbility.getAlias()));
			}
		}
	}

	public void fireSpellEventsDestructableTarget(final JassGameEventsWar3 eventId, final CAbility spellAbility,
			final CUnit spellAbilityUnit, final CDestructable destTarget) {
		final List<CGlobalEvent> eventList = getEventList(eventId);
		if (eventList != null) {
			for (final CGlobalEvent event : CEventLists.firing(eventList)) {
				event.fire(spellAbilityUnit, CommonTriggerExecutionScope.unitSpellTargetDestructableScope(eventId,
						event.getTrigger(), spellAbility, spellAbilityUnit, destTarget, spellAbility.getAlias()));
			}
		}
	}

	public void addSpellEffectListener(final CUnitSpellEffectListener listener) {
		this.spellEffectListeners.add(listener);
	}

	public void removeSpellEffectListener(final CUnitSpellEffectListener listener) {
		this.spellEffectListeners.remove(listener);
	}

	public void spellEffectEvent(final CUnit caster, final CAbility ability) {
		for (final CUnitSpellEffectListener listener : CEventLists.firingNewestFirst(this.spellEffectListeners)) {
			listener.onSpellEffect(this, caster, ability);
		}
	}

	public void heroDeathEvent(final CUnit cUnit) {
		this.simulationRenderController.heroDeathEvent(cUnit);
	}

	public void heroKilledEvent(final CUnit hero) {
		if (hero.isIllusion()) {
			return;
		}
		if (this.commandErrorListener != null) {
			this.commandErrorListener.heroDied(hero);
		}
	}

	public void heroDissipateEvent(final CUnit cUnit) {
		getPlayer(cUnit.getPlayerIndex()).onHeroDeath(cUnit);
		cUnit.fireHeroRevivableEvents(this);
	}

	public void removeItem(final CItem cItem) {
		cItem.forceDropIfHeld(this);
		cItem.setHidden(true); // TODO fix
		cItem.setRemoved();
		cItem.setLife(this, 0);
		this.worldCollision.removeItem(cItem);
		// Measured on 1.29: the id of a removed item is given again.
		if (this.handleIdToItem.remove(cItem.getHandleId(), cItem)) {
			cItem.dropEvents();
			this.handleIdAllocator.release(cItem);
			cItem.freePoolIds(this.handleIdAllocator);
			// A removed item is gone for enumerations and checksums too; its id may already belong to a new item.
			this.items.remove(cItem);
			this.simulationRenderController.removeItem(cItem);
		}
	}

	public void removeDestructable(final CDestructable dest) {
		// A removed destructable is gone for enumerations too; a script that removes it again (a campaign cleanup
		// enumerating a rect it already cleared) must not remove its model twice.
		if (dest.isRemovedFromGame() || !dest.beginRemoval()) {
			return;
		}
		if (dest.isDead()) {
			// Measured on 1.29: removing a destructable that is already dead fires its death event again.
			dest.fireDeathEvents(this);
		}
		else {
			dest.setLife(this, 0);
		}
		dest.queueRemoval();
		this.removedDestructables.add(dest);
	}

	public SimulationRenderComponentModel createSpellEffectOverDestructable(final CUnit source,
			final CDestructable target, final War3ID alias, final float artAttachmentHeight) {
		return this.simulationRenderController.createSpellEffectOverDestructable(source, target, alias,
				artAttachmentHeight);
	}

	public SimulationRenderComponentModel spawnSpellEffectOnPoint(final float x, final float y, final float facing,
			final War3ID alias, final CEffectType effectType, final int index) {
		return this.simulationRenderController.spawnSpellEffectOnPoint(x, y, facing, alias, effectType, index);
	}

	public void spawnTemporarySpellEffectOnPoint(final float x, final float y, final float facing, final War3ID alias,
			final CEffectType effectType, final int index) {
		this.simulationRenderController.spawnTemporarySpellEffectOnPoint(x, y, facing, alias, effectType, index);
	}

	public void tagTreeOwned(final CDestructable target) {
		this.ownedTreeSet.add(target);
	}

	public void untagTreeOwned(final CDestructable target) {
		this.ownedTreeSet.remove(target);
	}

	public boolean isTreeOwned(final CDestructable tree) {
		return this.ownedTreeSet.contains(tree);
	}

	public static interface TimeOfDayEvent {
		public void fire();

		public boolean isMatching(double timeOfDayBefore);
	}

	private static final class TimeOfDayVariableEvent extends VariableEvent implements TimeOfDayEvent {
		private final GlobalScope globalScope;
		/** Set while the moment is due: within a step, or right after the event was registered. */
		private CTimer crossing;
		/** The clock stood on the limit when the event was registered, which counts as reaching it. */
		private boolean registeredOnLimit;

		public TimeOfDayVariableEvent(final Trigger trigger, final CLimitOp limitOp, final double doubleValue,
				final GlobalScope globalScope) {
			super(trigger, limitOp, doubleValue);
			this.globalScope = globalScope;
		}

		private boolean waitsForRise() {
			return (getLimitOp() == CLimitOp.GREATER_THAN) || (getLimitOp() == CLimitOp.GREATER_THAN_OR_EQUAL)
					|| (getLimitOp() == CLimitOp.EQUAL);
		}

		private boolean waitsForFall() {
			return (getLimitOp() == CLimitOp.LESS_THAN) || (getLimitOp() == CLimitOp.LESS_THAN_OR_EQUAL)
					|| (getLimitOp() == CLimitOp.EQUAL);
		}

		/** Whether a value that runs from one to the other reaches the limit; a strict limit is the same. */
		private boolean isReachedByRunning(final float from, final float to, final float limit) {
			return (waitsForRise() && (from < limit) && (limit <= to))
					|| (waitsForFall() && (from > limit) && (limit >= to));
		}

		private boolean isReachedByJump(final float from, final float to, final float limit, final float tolerance) {
			if (to == limit) {
				// A trigger that sets the clock to its own limit when it runs there, just past it, must not run again.
				return waitsForRise() ? (from < limit) || ((from - limit) > tolerance)
						: waitsForFall() && ((from > limit) || ((limit - from) > tolerance));
			}
			return isReachedByRunning(from, to, limit)
					&& ((getLimitOp() != CLimitOp.EQUAL) || (Math.abs(to - limit) <= tolerance));
		}

		private void cancel(final CSimulation simulation) {
			if (this.crossing != null) {
				this.crossing.kill(simulation);
				this.crossing = null;
				this.registeredOnLimit = false;
			}
		}

		@Override
		public void fire() {
			final CommonTriggerExecutionScope scope = CommonTriggerExecutionScope.gameStateLimitScope(getTrigger(),
					CGameState.TIME_OF_DAY);
			this.globalScope.queueTrigger(null, null, getTrigger(), scope, scope);
		}
	}

	/** A trigger on an integer game state: divine intervention or disconnected. */
	private static final class GameStateVariableEvent extends VariableEvent {
		private final GlobalScope globalScope;
		private final CGameState gameState;

		private GameStateVariableEvent(final Trigger trigger, final CGameState gameState, final CLimitOp limitOp,
				final double doubleValue, final GlobalScope globalScope) {
			super(trigger, limitOp, doubleValue);
			this.gameState = gameState;
			this.globalScope = globalScope;
		}

		private void fire() {
			final CommonTriggerExecutionScope scope = CommonTriggerExecutionScope.gameStateLimitScope(getTrigger(),
					this.gameState);
			getTrigger().fire(this.globalScope, scope, scope);
		}
	}

	private static final class GameStateEventRegistration extends RemovableTriggerEvent {
		private final CSimulation simulation;
		private final GameStateVariableEvent event;

		private GameStateEventRegistration(final CSimulation simulation, final GameStateVariableEvent event) {
			super(event.getTrigger());
			this.simulation = simulation;
			this.event = event;
		}

		@Override
		public void remove() {
			this.simulation.gameStateVariableEvents.remove(this.event);
		}
	}

	public RemovableTriggerEvent registerGameStateEvent(final GlobalScope globalScope, final Trigger trigger,
			final CGameState gameState, final CLimitOp opcode, final double value) {
		if (gameState == CGameState.TIME_OF_DAY) {
			return registerTimeOfDayEvent(globalScope, trigger, opcode, value);
		}
		final GameStateVariableEvent event = new GameStateVariableEvent(trigger, gameState, opcode, value,
				globalScope);
		this.gameStateVariableEvents.add(event);
		return new GameStateEventRegistration(this, event);
	}

	/**
	 * Measured on 1.29: an integer game state's events fire at once each time the state is set to another value they
	 * match, also when it matched before; setting the value it has fires nothing. The triggers that are enabled when
	 * it is set all run, also one that an earlier trigger destroys or disables meanwhile, and one registered meanwhile
	 * waits for the next change.
	 */
	private void fireGameStateEvents(final CGameState gameState, final int value) {
		List<GameStateVariableEvent> due = null;
		for (final GameStateVariableEvent event : this.gameStateVariableEvents) {
			if ((event.gameState == gameState) && event.isMatching(value) && event.getTrigger().isEnabled()) {
				if (due == null) {
					due = new ArrayList<>();
				}
				due.add(event);
			}
		}
		if (due != null) {
			for (final GameStateVariableEvent event : due) {
				event.fire();
			}
		}
	}

	private static final float MIN_SCRIPT_HEIGHT = 0.01f;

	/**
	 * A script's SetUnitFlyHeight: at a positive rate the height moves toward the target that many units per second,
	 * replacing a change still under way; otherwise it is set at once.
	 */
	public void setUnitFlyHeight(final CUnit unit, float height, final float rate) {
		// Measured on 1.29: a script cannot take a unit below the type's minimum height ("Movement - Height Minimum"),
		// and never to the ground or below it: even 0 reads back as a hundredth.
		height = Math.max(height, Math.max(unit.getUnitType().getMoveFloor(), MIN_SCRIPT_HEIGHT));
		dropFlyHeightChanges(unit);
		if ((rate <= 0) || (unit.getFlyHeight() == height)) {
			unit.setFlyHeight(height);
			return;
		}
		final CTimerFlyHeight change = new CTimerFlyHeight(unit, height, rate);
		this.flyHeightChanges.put(unit, change);
		change.start(this);
	}

	/** The unit stays at the height it has, whatever a script or a change of form was moving it to. */
	public void dropFlyHeightChanges(final CUnit unit) {
		final CTimerFlyHeight running = this.flyHeightChanges.remove(unit);
		if (running != null) {
			running.setRepeats(false);
		}
		unit.dropFormHeightChange(this);
	}

	/**
	 * Measured on 1.29: a script reads the height last set, by a script or a change of form, at once, while the unit
	 * still rises or sinks to it.
	 */
	public float getFlyHeightGoal(final CUnit unit) {
		final CBuffEnsnare snare = CBuffEnsnare.getFlyingSnare(unit);
		if (snare != null) {
			return snare.getScriptFlyHeight();
		}
		final CTimerFlyHeight change = this.flyHeightChanges.get(unit);
		return change != null ? change.getTargetHeight() : unit.getScriptFlyHeight();
	}

	public CTimerFlyHeight getFlyHeightChange(final CUnit unit) {
		return this.flyHeightChanges.get(unit);
	}

	public void endFlyHeightChange(final CTimerFlyHeight change) {
		if (this.flyHeightChanges.get(change.getUnit()) == change) {
			this.flyHeightChanges.remove(change.getUnit());
		}
	}

	/**
	 * A script's SetUnitFacingTimed; a duration of a tenth of a second or less turns the unit as SetUnitFacing does, and a
	 * turn whose step per tick is smaller than the game's epsilon is not made at all.
	 */
	public void setUnitFacingTimed(final CUnit unit, final float facing, final float duration) {
		this.facingTurns.remove(unit);
		if (duration <= 0.1f) {
			unit.updateDrawnFacing(this);
			unit.setFacing(facing);
			return;
		}
		if (CTimerFacing.stepBelowEpsilon(unit, facing, duration)) {
			return;
		}
		final CTimerFacing turn = new CTimerFacing(unit, facing, duration);
		this.facingTurns.put(unit, turn);
		turn.start(this);
	}

	public CTimerFacing getFacingTurn(final CUnit unit) {
		return this.facingTurns.get(unit);
	}

	public void endFacingTurn(final CTimerFacing turn) {
		if (this.facingTurns.get(turn.getUnit()) == turn) {
			this.facingTurns.remove(turn.getUnit());
		}
	}

	public void setAllItemTypeSlots(final int slots) {
		this.allItemTypeSlots = slots;
		for (final CUnit unit : getUnitsIncludingNew()) {
			final CAbilitySellItems sellItems = getItemStock(unit, false);
			if (sellItems != null) {
				sellItems.setItemTypeSlots(slots);
			}
		}
	}

	public void setAllUnitTypeSlots(final int slots) {
		this.allUnitTypeSlots = slots;
		for (final CUnit unit : getUnitsIncludingNew()) {
			final CAbilitySellUnits sellUnits = getUnitStock(unit, false);
			if (sellUnits != null) {
				sellUnits.setUnitTypeSlots(slots);
			}
		}
	}

	/**
	 * The item stock of a shop (not the items it makes); with create, a shop without one gets an empty stock for
	 * scripts to fill, as the marketplace does.
	 */
	public CAbilitySellItems getItemStock(final CUnit unit, final boolean create) {
		for (final CAbility ability : unit.getAbilities()) {
			if ((ability instanceof CAbilitySellItems) && !((CAbilitySellItems) ability).isMakeItems()) {
				return (CAbilitySellItems) ability;
			}
		}
		if (!create) {
			return null;
		}
		final CAbilitySellItems sellItems = new CAbilitySellItems(this.handleIdAllocator.createId(),
				Collections.emptyList(), false);
		sellItems.setItemTypeSlots(this.allItemTypeSlots);
		unit.add(this, sellItems);
		return sellItems;
	}

	public CAbilitySellUnits getUnitStock(final CUnit unit, final boolean create) {
		final CAbilitySellUnits existing = unit.getFirstAbilityOfType(CAbilitySellUnits.class);
		if ((existing != null) || !create) {
			return existing;
		}
		final CAbilitySellUnits sellUnits = new CAbilitySellUnits(this.handleIdAllocator.createId(),
				Collections.emptyList());
		sellUnits.setUnitTypeSlots(this.allUnitTypeSlots);
		unit.add(this, sellUnits);
		return sellUnits;
	}

	/**
	 * The shops that scripts stock for all (AddItemToAllStock, AddUnitToAllStock) are those with the Sell Items or
	 * Sell Units ability in their data, such as the marketplace.
	 */
	public List<CUnit> getScriptStockedShops(final War3ID sellAbilityId) {
		final List<CUnit> shops = new ArrayList<>();
		for (final CUnit unit : getUnitsIncludingNew()) {
			if (!unit.isDead() && unit.getUnitType().getAbilityList().contains(sellAbilityId)) {
				shops.add(unit);
			}
		}
		return shops;
	}

	public int getDivineInterventionGameState() {
		return this.divineInterventionGameState;
	}

	public void setDivineInterventionGameState(final int value) {
		final boolean changed = this.divineInterventionGameState != value;
		this.divineInterventionGameState = value;
		if (changed) {
			fireGameStateEvents(CGameState.DIVINE_INTERVENTION, value);
		}
	}

	public int getDisconnectedGameState() {
		return this.disconnectedGameState;
	}

	public void setDisconnectedGameState(final int value) {
		final boolean changed = this.disconnectedGameState != value;
		this.disconnectedGameState = value;
		if (changed) {
			fireGameStateEvents(CGameState.DISCONNECTED, value);
		}
	}

	public void setTimeOfDaySuspended(final boolean flag) {
		if (flag == this.timeOfDaySuspended) {
			return;
		}
		final boolean insideStep = (secondsLeftInStep() > 0) && (this.falseTimeOfDay == null);
		final float elapsed = getScriptDayTimeElapsed();
		if (insideStep) {
			cancelTimeOfDayEvents(elapsed, false);
		}
		this.timeOfDaySuspended = flag;
		if (insideStep) {
			continueDayTime(elapsed);
		}
	}

	public boolean isDawnDuskEnabled() {
		return this.dawnDuskEnabled;
	}

	public void setDawnDuskEnabled(final boolean enabled) {
		this.dawnDuskEnabled = enabled;
	}

	public boolean isTimeOfDaySuspended() {
		return this.timeOfDaySuspended;
	}

	private void setDaytime(final boolean daytime) {
		if (daytime == this.daytime) {
			return;
		}
		glideSights(this.units, daytime);
		glideSights(this.newUnits, daytime);
		this.daytime = daytime;
	}

	private void glideSights(final List<CUnit> changed, final boolean daytime) {
		for (final CUnit unit : changed) {
			final boolean before = this.daytime;
			final float targetBefore = CUnitVisibility.getSightTarget(unit, this);
			this.daytime = daytime;
			unit.glideSightFrom(this, targetBefore);
			this.daytime = before;
		}
	}

	public boolean isDay() {
		return this.daytime;
	}

	public boolean isNight() {
		return !this.daytime;
	}

	public void setBlight(final float x, final float y, final float radius, final boolean blighted) {
		CBlight.set(this, x, y, radius, false, blighted);
	}

	public void setBlightPoint(final float x, final float y, final boolean blighted) {
		CBlight.setPoint(this, x, y, blighted);
	}

	public void setBlightRect(final Rectangle rect, final boolean blighted) {
		CBlight.setRect(this, rect, blighted);
	}

	public void setBlightSquare(final float x, final float y, final float halfSize, final boolean blighted) {
		CBlight.set(this, x, y, halfSize, true, blighted);
	}

	public void unitUpdatedType(final CUnit unit, final War3ID typeId, final boolean updatePortrait) {
		// Measured on 1.29: the new look keeps the red, green and blue a script gave the unit and is opaque again,
		// whatever alpha the old one had; without a script color it has its own type's tint.
		final float[] typeTint = this.unitData.getTintingColor(typeId);
		float[] color = typeTint.clone();
		final float[] script = unit.getScriptColor();
		if (script != null) {
			System.arraycopy(script, 0, color, 0, script.length);
		}
		final float[] base = color;
		for (final CAbility ability : unit.getAbilities()) {
			if (ability instanceof ABBuffSlow) {
				color = ((ABBuffSlow) ability).tintAgain(base, typeTint);
			}
		}
		unit.setVertexColor(color);
		this.simulationRenderController.unitUpdatedType(unit, typeId, updatePortrait);
		redrawUnitColor(unit);
	}

	private void setupCreatedUnit(final CUnit unit) {
		final CUnitType unitTypeInstance = unit.getUnitType();
		final int manaInitial = unitTypeInstance.getManaInitial();
		final int speed = unitTypeInstance.getSpeed();
		this.unitData.addDefaultAbilitiesToUnit(this, this.handleIdAllocator, unitTypeInstance, true, manaInitial,
				speed, unit);
		this.unitData.applyPlayerUpgradesToUnit(this, unit.getPlayerIndex(), unitTypeInstance, unit);
		if (unitTypeInstance.isHero()) {
			// A new hero also starts with the mana its intelligence gives, as in the original game.
			unit.setMana(Math.min(unit.getMaximumMana(),
					manaInitial + (unit.getMaximumMana() - unitTypeInstance.getManaMaximum())));
		}
		final ArgbImage buildingPathingPixelMap = unitTypeInstance.getBuildingPathingPixelMap();
		if (buildingPathingPixelMap != null) {
			unit.regeneratePathingInstance(this, buildingPathingPixelMap);
		}
	}

	public void changeUnitScale(final CUnit unit, final float scale, boolean multiplier) {
		this.simulationRenderController.changeUnitScale(unit, scale, multiplier);
	}

	public void changeUnitColor(final CUnit unit, final int playerIndex) {
		unit.setTeamColorOverride(-1);
		this.simulationRenderController.changeUnitColor(unit, playerIndex);
	}

	/** SetUnitColor: the unit shows this team color until it goes to another owner with that one's color. */
	public void setUnitTeamColor(final CUnit unit, final int color) {
		unit.setTeamColorOverride(color);
		this.simulationRenderController.setUnitTeamColor(unit, color);
	}

	public void changeUnitVertexColor(final CUnit unit, final Color color) {
		changeUnitVertexColor(unit, color.r, color.g, color.b, color.a);
	}

	public void changeUnitVertexColor(final CUnit unit, final float r, final float g, final float b) {
		changeUnitVertexColor(unit, r, g, b, 1);
	}

	public void changeUnitVertexColor(final CUnit unit, final float r, final float g, final float b, final float a) {
		unit.setVertexColor(new float[] { r, g, b, a });
		redrawUnitColor(unit);
	}

	/** SetUnitVertexColor and its likes: a color change that stays through a change of type. */
	public void setUnitScriptColor(final CUnit unit, final float r, final float g, final float b, final float a) {
		unit.setScriptColor(new float[] { r, g, b });
		changeUnitVertexColor(unit, r, g, b, a);
	}

	/**
	 * Measured on 1.29: a unit that turns invisible, or is seen again, loses the alpha it had and keeps its color. The
	 * part a spell holds back stays.
	 */
	void resetUnitAlpha(final CUnit unit) {
		final float[] color = unit.getVertexColor();
		if ((color != null) && (color[3] != 1)) {
			changeUnitVertexColor(unit, color[0], color[1], color[2], 1);
		}
	}

	/** A spell's part of the unit's opacity, which changes of color and type leave alone. */
	public void holdUnitAlpha(final CUnit unit, final float factor) {
		if (unit.getVertexColor() == null) {
			unit.setVertexColor(getUnitVertexColor(unit));
		}
		unit.holdSpellAlpha(factor);
		redrawUnitColor(unit);
	}

	public void releaseUnitAlpha(final CUnit unit, final float factor) {
		if (unit.releaseSpellAlpha(factor)) {
			redrawUnitColor(unit);
			return;
		}
		final float[] color = getUnitVertexColor(unit);
		if ((factor > 0) && (color[3] <= factor)) {
			changeUnitVertexColor(unit, color[0], color[1], color[2], color[3] / factor);
		}
	}

	void setUnitEtherealTint(final CUnit unit, final boolean ethereal) {
		float[] color = getUnitVertexColor(unit);
		final Color tint = RenderUnit.ETHEREAL;
		// A game saved while the tint still replaced the color has it there.
		if (!unit.isEtherealTint() && (color[0] == tint.r) && (color[1] == tint.g) && (color[2] == tint.b)
				&& (color[3] == tint.a)) {
			color = this.unitData.getTintingColor(unit.getTypeId());
		}
		unit.setVertexColor(color);
		unit.setEtherealTint(ethereal);
		redrawUnitColor(unit);
	}

	public void redrawUnitColor(final CUnit unit) {
		final float[] color = unit.getShownVertexColor();
		if (color != null) {
			this.simulationRenderController.changeUnitVertexColor(unit, color[0], color[1], color[2], color[3]);
		}
	}

	/** The unit's vertex color {r, g, b, a}, a copy the caller may change. */
	public float[] getUnitVertexColor(final CUnit unit) {
		final float[] vertexColor = unit.getVertexColor();
		return vertexColor != null ? vertexColor.clone() : this.unitData.getTintingColor(unit.getTypeId());
	}

	public void setGlobalScope(final GlobalScope globalScope) {
		this.globalScope = globalScope;
		globalScope.setCallbackTiming(() -> PerfStats.ENABLED);
		installLateEventHook();
	}

	public GlobalScope getGlobalScope() {
		return this.globalScope;
	}

	public int[] getTerrainModBufferSize(float x, float y, float width, float height) {
		return this.terrainData.getTerrainModBufferSize(x, y, width, height);
	}

	public int[] getTerrainModBufferSize(float centerX, float centerY, float radius) {
		return this.terrainData.getTerrainModBufferSize(centerX, centerY, radius);
	}

	public void adjustTerrain(int[] rect, float[] modBuffer) {
		this.terrainData.adjustGround(rect, modBuffer);
		this.simulationRenderController.adjustTerrain(rect, modBuffer);
	}

	public void adjustTerrain(float x, float y, float i) {
		this.terrainData.adjustGround(x, y, i);
		this.simulationRenderController.adjustTerrain(x, y, i);
	}

	public float getTerrainSpaceX(final float x) {
		return this.terrainData.getTerrainSpaceX(x);
	}

	public float getTerrainSpaceY(final float y) {
		return this.terrainData.getTerrainSpaceY(y);
	}

	/** How high the ground, the trees and the buildings stand in the way of sight. */
	public CSightHeights getSightHeights() {
		if (this.sightHeights == null) {
			this.sightHeights = new CSightHeights(this.pathingGrid, this.terrainData);
		}
		return this.sightHeights;
	}

	/** For a loaded game: puts right what older versions saved otherwise. */
	public void renewUpgradeAttackSpeed() {
		for (final CUnit unit : getUnitsIncludingNew()) {
			unit.renewUpgradeAttackSpeed(this);
		}
	}

	/** For a loaded game: the sight blockers are the save's, not the ones the heights were worked out from. */
	public void renewSightHeights() {
		this.sightHeights = new CSightHeights(this.pathingGrid, this.terrainData);
	}

	public int getTerrainHeight(final float x, final float y) {
		return this.terrainData.getLayerHeight(x, y);
	}

	/** PlayCinematic: the movie plays when the game that asked for it ends, in the order they were asked for. */
	public void queueCinematic(final String name) {
		if ((name != null) && !name.isEmpty()) {
			this.queuedCinematics.add(name);
		}
	}

	/** @return the movies asked for since the last call, oldest first */
	public List<String> takeQueuedCinematics() {
		final List<String> taken = new ArrayList<>(this.queuedCinematics);
		this.queuedCinematics.clear();
		return taken;
	}

	public GameDataConstants getGameData() {
		return this.gameData;
	}

	public int getMapGameVersion() {
		return this.mapGameVersion;
	}

	/** The format of the map's information file, which tells the editor generation that wrote the map. */
	public int getMapVersion() {
		return this.mapVersion;
	}

	/**
	 * A map is a Reign of Chaos map by its file format or by the game data it plays with: the campaign maps of the
	 * current game data are saved in the newest format but ask for the Reign of Chaos data set.
	 */
	public boolean isMapReignOfChaos() {
		return WarsmashConstants.isReignOfChaosMap(this.mapVersion, this.mapGameVersion);
	}

	public void setFogMaskEnabled(final boolean enable) {
		this.fogMaskEnabled = enable;
	}

	@Override
	public boolean isFogMaskEnabled() {
		return this.fogMaskEnabled;
	}

	public void setFogEnabled(final boolean fogEnabled) {
		this.fogEnabled = fogEnabled;
	}

	@Override
	public boolean isFogEnabled() {
		return this.fogEnabled;
	}

	/** iseedeadpeople: measured on 1.29, every place is visible to every player. */
	public void toggleCheatRevealMap() {
		this.cheatRevealMap = !this.cheatRevealMap;
	}

	public boolean isCheatRevealMap() {
		return this.cheatRevealMap;
	}

	/** warpten: measured on 1.29, train, research and build run 16 times faster. */
	public void toggleCheatBuildSpeed() {
		this.cheatBuildSpeed = this.cheatBuildSpeed == 1.0f ? 16.0f : 1.0f;
	}

	public float getCheatBuildSpeed() {
		return this.cheatBuildSpeed;
	}

	/**
	 * A chat cheat took effect at some time in the game. Nothing in the game reads this: it is the profile's record
	 * of the game, kept in saves so a game continued from one still has it.
	 */
	public void markCheatUsed() {
		this.cheatUsed = true;
	}

	public boolean isCheatUsed() {
		return this.cheatUsed;
	}

	/** The game was continued from a save the player loaded; like {@link #markCheatUsed()}, read by nothing in it. */
	public void markSaveLoaded() {
		this.saveLoaded = true;
	}

	public boolean isSaveLoaded() {
		return this.saveLoaded;
	}

	@Override
	public byte getFogStateFromSettings(final byte mask) {
		if (this.cheatRevealMap) {
			return CFogState.VISIBLE.getMask();
		}
		final CFogState state = CFogState.getByMask(mask);
		switch (state) {
		case MASKED:
			if (this.fogMaskEnabled) {
				if (this.fogEnabled) {
					return CFogState.MASKED.getMask();
				} else {
					return CFogState.MASKED.getMask();
				}
			} else if (this.fogEnabled) {
				return CFogState.FOGGED.getMask();
			} else {
				return CFogState.VISIBLE.getMask();
			}
		case FOGGED:
			if (this.fogMaskEnabled) {
				if (this.fogEnabled) {
					return CFogState.FOGGED.getMask();
				} else {
					return CFogState.VISIBLE.getMask();
				}
			} else if (this.fogEnabled) {
				return CFogState.FOGGED.getMask();
			} else {
				return CFogState.VISIBLE.getMask();
			}
		case VISIBLE:
			return state.getMask();
		}
		return 0;
	}

	/**
	 * Only units made from now on get the new color: scripts that want it on the ones there are give it to each of them.
	 * Those keep the color they show, so that one lent to the player for a scene is not seen on its other units.
	 */
	@Override
	public void setColor(final CPlayerJass player, final CPlayerColor color) {
		final int previousColor = player.getColor();
		final int newColor = color.ordinal();
		if (newColor == previousColor) {
			return;
		}
		player.setColor(newColor);
		keepShownColors(this.units, player.getId(), previousColor);
		keepShownColors(this.newUnits, player.getId(), previousColor);
	}

	private static void keepShownColors(final List<CUnit> units, final int owner, final int color) {
		for (final CUnit unit : units) {
			if ((unit.getPlayerIndex() == owner) && (unit.getTeamColorOverride() == -1)) {
				unit.setTeamColorOverride(color);
			}
		}
	}

	/** Runs the callback at the end of the current step, after every script and unit update of it. */
	public void runAfterStep(final Runnable callback) {
		this.postUpdateCallbacks.add(callback);
	}

	// Deaths and trained units each ask for this, so a fight queued it many times a step; a second run in the same
	// step changes nothing.
	public void fireRequirementUpdateForAbilities(final CPlayer player, final boolean disable) {
		final Integer key = (player.getId() * 2) + (disable ? 1 : 0);
		if (this.queuedRequirementUpdates.containsKey(key)) {
			return;
		}
		final Runnable update = new RequirementUpdate(this, key, player, disable);
		this.queuedRequirementUpdates.put(key, update);
		this.postUpdateCallbacks.add(update);
	}

	/**
	 * Named, as an anonymous class here would be called CSimulation$2, the name under which saved games of older
	 * engines keep the time of day event.
	 */
	private static final class RequirementUpdate implements Runnable {
		private final CSimulation simulation;
		private final Integer key;
		private final CPlayer player;
		private final boolean disable;

		private RequirementUpdate(final CSimulation simulation, final Integer key, final CPlayer player,
				final boolean disable) {
			this.simulation = simulation;
			this.key = key;
			this.player = player;
			this.disable = disable;
		}

		@Override
		public void run() {
			this.simulation.queuedRequirementUpdates.remove(this.key);
			for (final CUnit unit : this.simulation.getUnits()) {
				if (unit.getPlayerIndex() == this.player.getId()) {
					unit.checkDisabledAbilities(this.simulation, this.disable);
				}
			}
			// A unit made this tick (a trained unit that unlocks its own requirement, such as the first
			// Hippogryph for Pick up Archer) only joins the unit list on the next update.
			for (final CUnit unit : this.simulation.newUnits) {
				if (unit.getPlayerIndex() == this.player.getId()) {
					unit.checkDisabledAbilities(this.simulation, this.disable);
				}
			}
		}
	}

	/**
	 * A script that changes what a player has researched or may use is answered by the very next order it issues, so
	 * the pending requirement updates are applied at once instead of at the end of the step.
	 */
	public void flushRequirementUpdates() {
		if (this.queuedRequirementUpdates.isEmpty()) {
			return;
		}
		for (final Runnable update : new ArrayList<>(this.queuedRequirementUpdates.values())) {
			this.postUpdateCallbacks.remove(update);
			update.run();
		}
	}

}
